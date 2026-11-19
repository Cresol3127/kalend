package de.cresol.calendula.core.caldav

import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.ical.IcalendarCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.w3c.dom.Element
import org.w3c.dom.NodeList
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

data class CalDavCalendar(
    val href: HttpUrl,
    val displayName: String?,
    val description: String?,
) {
    val id: String
        get() = href.toString()
}

data class CalDavDiscovery(
    val principalUrl: HttpUrl,
    val calendarHomeUrl: HttpUrl,
    val calendars: List<CalDavCalendar>,
)

data class CalDavObject(
    val href: HttpUrl,
    val etag: String?,
    val calendarData: String,
)

data class CalDavWriteResult(
    val href: HttpUrl,
    val etag: String?,
    val calendarData: String,
)

/**
 * Writes are disabled unless a caller opts into one explicitly provisioned
 * `calendula-test` collection. This is intentionally not a generic writable
 * CalDAV client.
 */
sealed interface CalDavWritePolicy {
    data object ReadOnly : CalDavWritePolicy

    data class TestCollectionOnly(
        val collectionUrl: HttpUrl,
    ) : CalDavWritePolicy
}

class CalDavClient(
    serviceUrl: HttpUrl,
    private val httpClient: OkHttpClient = OkHttpClient(),
    private val writePolicy: CalDavWritePolicy = CalDavWritePolicy.ReadOnly,
    private val icalendarCodec: IcalendarCodec = IcalendarCodec(),
    private val credentials: CalDavCredentials? = null,
) {
    private val serviceRoot = serviceUrl
    private val networkClient =
        httpClient
            .newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .apply {
                if (credentials != null) {
                    authenticator { _, response ->
                        var priorResponse = response.priorResponse
                        var responseCount = 1
                        while (priorResponse != null) {
                            responseCount++
                            priorResponse = priorResponse.priorResponse
                        }
                        if (responseCount > 1 ||
                            response.request.header("Authorization") != null ||
                            response.challenges().none { it.scheme.equals("Basic", ignoreCase = true) }
                        ) {
                            null
                        } else {
                            response.request
                                .newBuilder()
                                .header(
                                    "Authorization",
                                    Credentials.basic(credentials.username, credentials.password, StandardCharsets.UTF_8),
                                ).build()
                        }
                    }
                }
            }.build()

    init {
        validateEndpoint(serviceRoot)
        require(serviceRoot.encodedPath == "/") {
            "Configure the CalDAV server origin, not a path-specific resource URL."
        }
        if (writePolicy is CalDavWritePolicy.TestCollectionOnly) {
            validateEndpoint(writePolicy.collectionUrl)
            require(sameOrigin(serviceRoot, writePolicy.collectionUrl)) {
                "The writable test collection must be on the configured CalDAV origin."
            }
            require(isExactTestCollection(writePolicy.collectionUrl)) {
                "Writes are only permitted to the exact calendula-test collection."
            }
        }
    }

    suspend fun discover(): CalDavDiscovery {
        val wellKnown =
            serviceRoot
                .newBuilder()
                .encodedPath("/.well-known/caldav")
                .build()
        val principalResponse =
            propfind(
                url = wellKnown,
                depth = "0",
                body =
                    """
                    <d:propfind xmlns:d="$DAV">
                      <d:prop>
                        <d:current-user-principal/>
                        <d:principal-URL/>
                      </d:prop>
                    </d:propfind>
                    """.trimIndent(),
            )
        val principalProperty =
            principalResponse.document.firstElement(DAV, "current-user-principal")
                ?: principalResponse.document.firstElement(DAV, "principal-URL")
                ?: throw CalDavProtocolException("Server did not advertise a current-user principal.")
        val principalHref =
            principalProperty.firstElement(DAV, "href")?.textContent?.trim()
                ?: throw CalDavProtocolException("Principal response did not contain an href.")
        val principalUrl = resolveHref(principalResponse.url, principalHref)

        val homeResponse =
            propfind(
                url = principalUrl,
                depth = "0",
                body =
                    """
                    <d:propfind xmlns:d="$DAV" xmlns:c="$CALDAV">
                      <d:prop><c:calendar-home-set/></d:prop>
                    </d:propfind>
                    """.trimIndent(),
            )
        val homeProperty =
            homeResponse.document.firstElement(CALDAV, "calendar-home-set")
                ?: throw CalDavProtocolException("Principal did not advertise a calendar home.")
        val homeHref =
            homeProperty.firstElement(DAV, "href")?.textContent?.trim()
                ?: throw CalDavProtocolException("Calendar home response did not contain an href.")
        val calendarHome = resolveHref(homeResponse.url, homeHref)

        val calendars = listCalendars(calendarHome)
        return CalDavDiscovery(principalUrl, calendarHome, calendars)
    }

    suspend fun listCalendars(calendarHomeUrl: HttpUrl): List<CalDavCalendar> {
        val response =
            propfind(
                url = calendarHomeUrl,
                depth = "1",
                body =
                    """
                    <d:propfind xmlns:d="$DAV" xmlns:c="$CALDAV">
                      <d:prop>
                        <d:resourcetype/>
                        <d:displayname/>
                        <c:calendar-description/>
                      </d:prop>
                    </d:propfind>
                    """.trimIndent(),
            )

        return response.document.elements(DAV, "response").mapNotNull { resource ->
            val href = resource.firstElement(DAV, "href")?.textContent?.trim() ?: return@mapNotNull null
            val properties = resource.allElements(DAV, "prop")
            val calendarProperty =
                properties.firstOrNull { prop ->
                    prop
                        .firstElement(DAV, "resourcetype")
                        ?.allElements(CALDAV, "calendar")
                        ?.isNotEmpty() == true
                } ?: return@mapNotNull null
            CalDavCalendar(
                href = normalizeCollectionUrl(resolveHref(response.url, href)),
                displayName =
                    calendarProperty
                        .firstElement(DAV, "displayname")
                        ?.textContent
                        ?.trim()
                        ?.ifEmpty { null },
                description =
                    calendarProperty
                        .firstElement(CALDAV, "calendar-description")
                        ?.textContent
                        ?.trim()
                        ?.ifEmpty { null },
            )
        }
    }

    suspend fun listObjects(calendar: CalDavCalendar): List<CalDavObject> {
        val response =
            request(
                url = calendar.href,
                method = "REPORT",
                headers = Headers.headersOf("Depth", "1"),
                body =
                    """
                    <c:calendar-query xmlns:d="$DAV" xmlns:c="$CALDAV">
                      <d:prop><d:getetag/><c:calendar-data/></d:prop>
                      <c:filter>
                        <c:comp-filter name="VCALENDAR">
                          <c:comp-filter name="VEVENT"/>
                        </c:comp-filter>
                      </c:filter>
                    </c:calendar-query>
                    """.trimIndent(),
            )
        requireSuccessful(response, "REPORT", calendar.href)
        val document = parseXml(response.body)

        return document.elements(DAV, "response").mapNotNull { resource ->
            val href = resource.firstElement(DAV, "href")?.textContent?.trim() ?: return@mapNotNull null
            val properties = resource.allElements(DAV, "prop")
            val data =
                properties
                    .firstNotNullOfOrNull { it.firstElement(CALDAV, "calendar-data") }
                    ?.textContent
                    ?.trim()
                    ?.takeIf(String::isNotEmpty)
                    ?: return@mapNotNull null
            val etag =
                properties
                    .firstNotNullOfOrNull { it.firstElement(DAV, "getetag") }
                    ?.textContent
                    ?.trim()
                    ?.ifEmpty { null }
            CalDavObject(
                href = resolveHref(response.url, href),
                etag = etag,
                calendarData = data,
            )
        }
    }

    suspend fun listEvents(calendar: CalDavCalendar): List<CalendarEvent> =
        listObjects(calendar).flatMap { resource ->
            icalendarCodec.decode(
                calendarData = resource.calendarData,
                calendarId = calendar.id,
                etag = resource.etag,
            )
        }

    suspend fun createEvent(
        calendar: CalDavCalendar,
        event: CalendarEvent,
    ): CalDavWriteResult {
        require(event.calendarId == calendar.id) {
            "Event calendar ID does not match the destination calendar."
        }
        val target = eventUrl(calendar, event.uid)
        assertWritable(calendar, target)
        val calendarData = icalendarCodec.encode(event)
        val response =
            request(
                url = target,
                method = "PUT",
                headers = Headers.headersOf("If-None-Match", "*"),
                body = calendarData,
                allowRedirects = false,
            )
        if (response.code == 412) {
            throw CalDavConflictException("The event already exists on the server.")
        }
        requireSuccessful(response, "PUT", target)
        return CalDavWriteResult(target, response.headers["ETag"], calendarData)
    }

    suspend fun updateEvent(
        calendar: CalDavCalendar,
        resource: CalDavObject,
        event: CalendarEvent,
    ): CalDavWriteResult {
        require(event.calendarId == calendar.id) {
            "Event calendar ID does not match the destination calendar."
        }
        val etag =
            resource.etag
                ?: throw IllegalArgumentException("Updating an event requires its current ETag.")
        require(etag.isNotBlank()) { "Updating an event requires its current ETag." }
        assertWritable(calendar, resource.href)
        val updatedResource = icalendarCodec.updateResource(resource.calendarData, event)
        val response =
            request(
                url = resource.href,
                method = "PUT",
                headers = Headers.headersOf("If-Match", etag),
                body = updatedResource,
                allowRedirects = false,
            )
        if (response.code == 412) {
            throw CalDavConflictException("The event changed on the server; refresh before retrying.")
        }
        requireSuccessful(response, "PUT", resource.href)
        return CalDavWriteResult(resource.href, response.headers["ETag"], updatedResource)
    }

    suspend fun deleteObject(
        calendar: CalDavCalendar,
        objectUrl: HttpUrl,
        etag: String,
    ) {
        require(etag.isNotBlank()) { "Deleting an event requires its current ETag." }
        assertWritable(calendar, objectUrl)
        val response =
            request(
                url = objectUrl,
                method = "DELETE",
                headers = Headers.headersOf("If-Match", etag),
                allowRedirects = false,
            )
        if (response.code == 412) {
            throw CalDavConflictException("The event changed on the server; refresh before deleting.")
        }
        requireSuccessful(response, "DELETE", objectUrl)
    }

    private suspend fun propfind(
        url: HttpUrl,
        depth: String,
        body: String,
    ): XmlResponse {
        val response =
            request(
                url = url,
                method = "PROPFIND",
                headers = Headers.headersOf("Depth", depth),
                body = body,
            )
        requireSuccessful(response, "PROPFIND", url)
        return XmlResponse(parseXml(response.body), response.url)
    }

    private suspend fun request(
        url: HttpUrl,
        method: String,
        headers: Headers = Headers.headersOf(),
        body: String? = null,
        allowRedirects: Boolean = true,
    ): HttpResponse {
        validateEndpoint(url)
        requireSameOrigin(serviceRoot, url)
        var request =
            Request
                .Builder()
                .url(url)
                .headers(headers)
                .method(
                    method,
                    body?.toRequestBody(
                        when (method) {
                            "PUT" -> ICALENDAR_MEDIA_TYPE
                            else -> XML_MEDIA_TYPE
                        },
                    ),
                ).build()

        repeat(MAX_REDIRECTS + 1) { redirectCount ->
            val response =
                withContext(Dispatchers.IO) {
                    networkClient.newCall(request).execute()
                }
            val location = response.header("Location")
            if (response.code in REDIRECT_CODES && location != null) {
                val redirectUrl = response.request.url.resolve(location)
                response.close()
                if (!allowRedirects) {
                    throw CalDavProtocolException("$method to $url was redirected; write redirects are refused.")
                }
                if (redirectCount == MAX_REDIRECTS || redirectUrl == null) {
                    throw CalDavProtocolException("CalDAV redirect limit exceeded or invalid Location header.")
                }
                requireSameOrigin(serviceRoot, redirectUrl)
                validateEndpoint(redirectUrl)
                request = request.newBuilder().url(redirectUrl).build()
                return@repeat
            }
            return response.use {
                HttpResponse(
                    code = it.code,
                    headers = it.headers,
                    url = it.request.url,
                    body = readBounded(it, MAX_RESPONSE_BYTES),
                )
            }
        }
        throw CalDavProtocolException("CalDAV redirect limit exceeded.")
    }

    private fun assertWritable(
        calendar: CalDavCalendar,
        objectUrl: HttpUrl,
    ) {
        val policy = writePolicy
        require(policy is CalDavWritePolicy.TestCollectionOnly) {
            "This CalDAV client is read-only. Explicit calendula-test write permission is required."
        }
        validateEndpoint(policy.collectionUrl)
        validateEndpoint(calendar.href)
        validateEndpoint(objectUrl)
        val allowedCollection = normalizeCollectionUrl(policy.collectionUrl)
        val requestedCollection = normalizeCollectionUrl(calendar.href)
        require(requestedCollection == allowedCollection && isExactTestCollection(requestedCollection)) {
            "Refusing write outside the explicitly configured calendula-test collection."
        }
        require(sameOrigin(allowedCollection, objectUrl)) {
            "Refusing write to a different CalDAV origin."
        }
        val objectParent = normalizeCollectionUrl(objectUrl.resolve(".") ?: objectUrl)
        require(objectParent == allowedCollection) {
            "Refusing write to an object outside the configured test collection."
        }
        require(objectUrl.encodedPathSegments.lastOrNull()?.endsWith(".ics") == true) {
            "CalDAV event resource URL must end in .ics."
        }
    }

    private fun eventUrl(
        calendar: CalDavCalendar,
        uid: String,
    ): HttpUrl {
        require(uid.isNotBlank()) { "Event UID must not be blank." }
        val digest =
            java.security.MessageDigest
                .getInstance("SHA-256")
                .digest(uid.toByteArray(StandardCharsets.UTF_8))
        val name =
            java.util.Base64
                .getUrlEncoder()
                .withoutPadding()
                .encodeToString(digest) + ".ics"
        return normalizeCollectionUrl(calendar.href).newBuilder().addPathSegment(name).build()
    }

    private fun resolveHref(
        base: HttpUrl,
        href: String,
    ): HttpUrl {
        val resolved =
            base.resolve(href)
                ?: throw CalDavProtocolException("Server returned an invalid DAV href.")
        validateEndpoint(resolved)
        requireSameOrigin(serviceRoot, resolved)
        return resolved
    }

    private fun parseXml(bytes: ByteArray): org.w3c.dom.Document {
        if (bytes.isEmpty()) {
            throw CalDavProtocolException("CalDAV server returned an empty XML response.")
        }
        try {
            val factory = DocumentBuilderFactory.newInstance()
            factory.isNamespaceAware = true
            factory.isExpandEntityReferences = false
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false)
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
            return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        } catch (exception: Exception) {
            throw CalDavProtocolException("Could not parse CalDAV XML response.", exception)
        }
    }

    private fun readBounded(
        response: Response,
        maxBytes: Int,
    ): ByteArray {
        val body = response.body
        val bytes =
            body.byteStream().use { stream ->
                stream.readNBytes(maxBytes + 1)
            }
        if (bytes.size > maxBytes) {
            throw CalDavProtocolException("CalDAV response exceeded the supported size limit.")
        }
        return bytes
    }

    private fun requireSuccessful(
        response: HttpResponse,
        method: String,
        url: HttpUrl,
    ) {
        if (response.code !in 200..299) {
            throw CalDavHttpException(method, url, response.code)
        }
    }

    private fun validateEndpoint(url: HttpUrl) {
        require(url.scheme == "https" || url.scheme == "http") {
            "CalDAV endpoint must use HTTP or HTTPS."
        }
        require(url.username.isEmpty() && url.password.isEmpty()) {
            "Do not put credentials in a CalDAV URL."
        }
        require(url.query == null && url.fragment == null) {
            "CalDAV endpoint must not include a query or fragment."
        }
        if (url.scheme == "http") {
            val loopback = url.host == "localhost" || url.host == "127.0.0.1" || url.host == "::1"
            require(loopback) {
                "Unencrypted CalDAV is permitted only on a loopback interface."
            }
        }
    }

    private fun isExactTestCollection(url: HttpUrl): Boolean = normalizeCollectionUrl(url).encodedPath == TEST_COLLECTION_PATH

    private fun normalizeCollectionUrl(url: HttpUrl): HttpUrl {
        val path = url.encodedPath.trimEnd('/').ifEmpty { "/" }
        return url
            .newBuilder()
            .encodedPath(if (path == "/") path else "$path/")
            .query(null)
            .fragment(null)
            .build()
    }

    private fun sameOrigin(
        left: HttpUrl,
        right: HttpUrl,
    ): Boolean =
        left.scheme == right.scheme &&
            left.host == right.host &&
            left.port == right.port

    private fun requireSameOrigin(
        expected: HttpUrl,
        actual: HttpUrl,
    ) {
        require(sameOrigin(expected, actual)) {
            "Refusing cross-origin CalDAV URL '${actual.host}'."
        }
    }

    companion object {
        private const val DAV = "DAV:"
        private const val CALDAV = "urn:ietf:params:xml:ns:caldav"
        private const val TEST_COLLECTION_PATH = "/collection-root/cresol/calendula-test/"
        private const val MAX_RESPONSE_BYTES = 5 * 1024 * 1024
        private const val MAX_REDIRECTS = 5
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        private val XML_MEDIA_TYPE = "application/xml; charset=utf-8".toMediaType()
        private val ICALENDAR_MEDIA_TYPE = "text/calendar; charset=utf-8".toMediaType()
    }
}

class CalDavProtocolException(
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)

class CalDavHttpException(
    val method: String,
    val url: HttpUrl,
    val statusCode: Int,
) : IllegalStateException("$method $url failed with HTTP $statusCode.")

class CalDavConflictException(
    message: String,
) : IllegalStateException(message)

/**
 * HTTP Basic credentials for one configured CalDAV account.
 *
 * The value is deliberately not a data class: its default `toString()` must
 * never expose the password if a caller includes credentials in diagnostics.
 */
class CalDavCredentials(
    val username: String,
    val password: String,
) {
    init {
        require(username.isNotBlank()) { "CalDAV username must not be blank." }
        require(':' !in username) { "CalDAV username must not contain a colon." }
    }

    override fun toString(): String = "CalDavCredentials(username=$username, password=<redacted>)"
}

private data class XmlResponse(
    val document: org.w3c.dom.Document,
    val url: HttpUrl,
)

private data class HttpResponse(
    val code: Int,
    val headers: Headers,
    val url: HttpUrl,
    val body: ByteArray,
)

private fun org.w3c.dom.Document.elements(
    namespace: String,
    localName: String,
): List<Element> {
    val nodes = getElementsByTagNameNS(namespace, localName)
    return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
}

private fun org.w3c.dom.Document.firstElement(
    namespace: String,
    localName: String,
): Element? = getElementsByTagNameNS(namespace, localName).item(0) as? Element

private fun Element.firstElement(
    namespace: String,
    localName: String,
): Element? = children(namespace, localName).firstOrNull()

private fun Element.elements(
    namespace: String,
    localName: String,
): List<Element> {
    val nodes: NodeList = getElementsByTagNameNS(namespace, localName)
    return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
}

private fun Element.allElements(
    namespace: String,
    localName: String,
): List<Element> = elements(namespace, localName)

private fun Element.children(
    namespace: String,
    localName: String,
): List<Element> =
    (0 until childNodes.length)
        .mapNotNull { childNodes.item(it) }
        .filterIsInstance<Element>()
        .filter { it.namespaceURI == namespace && it.localName == localName }
