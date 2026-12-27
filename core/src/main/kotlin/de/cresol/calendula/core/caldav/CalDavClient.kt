package de.cresol.calendula.core.caldav

import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.ical.IcalendarCodec
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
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
import java.io.IOException
import java.nio.charset.StandardCharsets
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class CalDavCalendar(
    val href: HttpUrl,
    val displayName: String?,
    val description: String?,
    val colorHex: String? = null,
    val writable: Boolean = true,
    val isLocal: Boolean = false,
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

data class CalDavResourceState(
    val href: HttpUrl,
    val etag: String?,
)

data class CalDavWriteResult(
    val href: HttpUrl,
    val etag: String?,
    val calendarData: String,
)

/**
 * Write policy for a CalDAV client.
 *
 * Defaults to [ReadOnly]. Production desktop sessions use [CollectionOnly] for
 * user-selected writable collections, while integration/unit tests lock writes
 * down with [TestCollectionOnly].
 */
sealed interface CalDavWritePolicy {
    data object ReadOnly : CalDavWritePolicy

    data class CollectionOnly(
        val collectionUrl: HttpUrl,
    ) : CalDavWritePolicy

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
        when (val policy = writePolicy) {
            CalDavWritePolicy.ReadOnly -> Unit
            is CalDavWritePolicy.CollectionOnly -> {
                validateEndpoint(policy.collectionUrl)
                require(sameOrigin(serviceRoot, policy.collectionUrl)) {
                    "The writable collection must be on the configured CalDAV origin."
                }
                require(normalizeCollectionUrl(policy.collectionUrl).encodedPath != "/") {
                    "The writable collection URL must identify a calendar collection, not the origin root."
                }
            }
            is CalDavWritePolicy.TestCollectionOnly -> {
                validateEndpoint(policy.collectionUrl)
                require(sameOrigin(serviceRoot, policy.collectionUrl)) {
                    "The writable test collection must be on the configured CalDAV origin."
                }
                require(isExactTestCollection(policy.collectionUrl)) {
                    "Writes are only permitted to the exact calendula-test collection."
                }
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
                    <d:propfind xmlns:d="$DAV" xmlns:c="$CALDAV" xmlns:ai="$ICAL_NS">
                      <d:prop>
                        <d:resourcetype/>
                        <d:displayname/>
                        <c:calendar-description/>
                        <ai:calendar-color/>
                        <d:current-user-privilege-set/>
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
            val privilegeSet =
                properties.firstNotNullOfOrNull { it.firstElement(DAV, "current-user-privilege-set") }
            val privilegeNames =
                privilegeSet
                    ?.allElements(DAV, "privilege")
                    ?.flatMap { privilege ->
                        (0 until privilege.childNodes.length)
                            .mapNotNull { privilege.childNodes.item(it) as? Element }
                            .mapNotNull { it.localName }
                    }.orEmpty()
            val writable =
                if (privilegeSet == null || privilegeNames.isEmpty()) {
                    true
                } else {
                    privilegeNames.any { it in WRITABLE_PRIVILEGES }
                }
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
                colorHex =
                    normalizeColorHex(
                        properties
                            .firstNotNullOfOrNull { it.firstElement(ICAL_NS, "calendar-color") }
                            ?.textContent,
                    ),
                writable = writable,
            )
        }
    }

    /**
     * Lists only resource hrefs and ETags. Used for incremental refresh so
     * unchanged event bodies are not downloaded again.
     */
    suspend fun listResourceStates(calendar: CalDavCalendar): List<CalDavResourceState> {
        val response =
            request(
                url = calendar.href,
                method = "REPORT",
                headers = Headers.headersOf("Depth", "1"),
                body =
                    """
                    <c:calendar-query xmlns:d="$DAV" xmlns:c="$CALDAV">
                      <d:prop><d:getetag/></d:prop>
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
            val etag =
                resource
                    .allElements(DAV, "prop")
                    .firstNotNullOfOrNull { it.firstElement(DAV, "getetag") }
                    ?.textContent
                    ?.trim()
                    ?.ifEmpty { null }
            CalDavResourceState(
                href = resolveHref(response.url, href),
                etag = etag,
            )
        }
    }

    /**
     * Fetches the bodies of selected resources in a single REPORT. Servers
     * that support CalDAV calendar-multiget return each href that still exists.
     */
    suspend fun multigetObjects(
        calendar: CalDavCalendar,
        hrefs: List<HttpUrl>,
    ): List<CalDavObject> {
        if (hrefs.isEmpty()) return emptyList()
        return hrefs.chunked(MULTIGET_BATCH_SIZE).flatMap { batch ->
            val response =
                request(
                    url = calendar.href,
                    method = "REPORT",
                    headers = Headers.headersOf("Depth", "1"),
                    body =
                        buildString {
                            append("<c:calendar-multiget xmlns:d=\"$DAV\" xmlns:c=\"$CALDAV\">")
                            append("<d:prop><d:getetag/><c:calendar-data/></d:prop>")
                            batch.forEach { href ->
                                append("<d:href>")
                                append(escapeXml(href.toString()))
                                append("</d:href>")
                            }
                            append("</c:calendar-multiget>")
                        },
                )
            requireSuccessful(response, "REPORT", calendar.href)
            parseObjects(parseXml(response.body), response.url)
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
        return parseObjects(parseXml(response.body), response.url)
    }

    private fun parseObjects(
        document: org.w3c.dom.Document,
        responseUrl: HttpUrl,
    ): List<CalDavObject> =
        document.elements(DAV, "response").mapNotNull { resource ->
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
                href = resolveHref(responseUrl, href),
                etag = etag,
                calendarData = data,
            )
        }

    private fun escapeXml(value: String): String =
        value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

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
    ): CalDavWriteResult = createEventGroup(calendar, listOf(event))

    /**
     * Creates one CalDAV resource containing a recurring master and its
     * overrides. A recurrence set must stay in a single resource so the server
     * can keep the master and RECURRENCE-ID components together.
     */
    suspend fun createEventGroup(
        calendar: CalDavCalendar,
        events: List<CalendarEvent>,
        baseCalendarData: String? = null,
    ): CalDavWriteResult {
        require(events.isNotEmpty()) { "At least one event is required." }
        val uid = events.first().uid
        require(events.all { it.uid == uid }) {
            "A CalDAV resource must contain events with the same UID."
        }
        require(events.all { it.calendarId == calendar.id }) {
            "Event calendar ID does not match the destination calendar."
        }
        require(events.map { it.recurrenceId }.distinct().size == events.size) {
            "A CalDAV resource cannot contain duplicate recurrence IDs."
        }
        val target = eventUrl(calendar, uid)
        assertWritable(calendar, target)
        val calendarData =
            if (baseCalendarData != null) {
                icalendarCodec.updateResourceGroup(baseCalendarData, events)
            } else {
                icalendarCodec.encodeCalendar(events)
            }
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

    /** Creates a new VEVENT calendar collection on the server via RFC 4791 MKCALENDAR. */
    suspend fun createCalendar(
        calendarHomeUrl: HttpUrl,
        slug: String,
        displayName: String,
        colorHex: String? = null,
        description: String? = null,
    ): CalDavCalendar {
        val cleanName = displayName.trim()
        require(cleanName.isNotEmpty()) { "Calendar name must not be blank." }
        val cleanSlug = slug.trim().trim('/')
        require(cleanSlug.isNotEmpty() && '/' !in cleanSlug) { "Calendar path segment must be a single non-empty segment." }
        validateEndpoint(calendarHomeUrl)
        requireSameOrigin(serviceRoot, calendarHomeUrl)
        val homeNormalized = normalizeCollectionUrl(calendarHomeUrl)
        val targetUrl =
            homeNormalized
                .newBuilder()
                .addPathSegment(cleanSlug)
                .addPathSegment("")
                .build()
        val normalizedColor = normalizeColorHex(colorHex)
        val cleanDescription = description?.trim()?.takeIf(String::isNotEmpty)
        val body =
            buildString {
                append("""<?xml version="1.0" encoding="utf-8"?>""")
                append("""<c:mkcalendar xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav" xmlns:a="http://apple.com/ns/ical/">""")
                append("<d:set><d:prop>")
                append("<d:displayname>${escapeXml(cleanName)}</d:displayname>")
                append("""<c:supported-calendar-component-set><c:comp name="VEVENT"/></c:supported-calendar-component-set>""")
                if (normalizedColor != null) {
                    append("<a:calendar-color>${escapeXml(normalizedColor)}</a:calendar-color>")
                }
                if (cleanDescription != null) {
                    append("<c:calendar-description>${escapeXml(cleanDescription)}</c:calendar-description>")
                }
                append("</d:prop></d:set></c:mkcalendar>")
            }
        val response =
            request(
                url = targetUrl,
                method = "MKCALENDAR",
                body = body,
                allowRedirects = false,
            )
        requireSuccessful(response, "MKCALENDAR", targetUrl)
        return CalDavCalendar(
            href = targetUrl,
            displayName = cleanName,
            description = cleanDescription,
            colorHex = normalizedColor,
            writable = true,
            isLocal = false,
        )
    }

    /** Updates a CalDAV calendar's display name, color, and/or description via RFC 4918 PROPPATCH. */
    suspend fun updateCalendarProperties(
        calendarUrl: HttpUrl,
        displayName: String,
        colorHex: String? = null,
        description: String? = null,
    ) {
        val cleanName = displayName.trim()
        require(cleanName.isNotEmpty()) { "Calendar name must not be blank." }
        validateEndpoint(calendarUrl)
        requireSameOrigin(serviceRoot, calendarUrl)
        val targetUrl = normalizeCollectionUrl(calendarUrl)
        require(targetUrl.encodedPath != "/") { "Refusing to modify the CalDAV server root." }
        val normalizedColor = normalizeColorHex(colorHex)
        val cleanDescription = description?.trim()
        val body =
            buildString {
                append("""<?xml version="1.0" encoding="utf-8"?>""")
                append("""<d:propertyupdate xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav" xmlns:a="http://apple.com/ns/ical/">""")
                append("<d:set><d:prop>")
                append("<d:displayname>${escapeXml(cleanName)}</d:displayname>")
                if (normalizedColor != null) {
                    append("<a:calendar-color>${escapeXml(normalizedColor)}</a:calendar-color>")
                }
                if (cleanDescription != null) {
                    append("<c:calendar-description>${escapeXml(cleanDescription)}</c:calendar-description>")
                }
                append("</d:prop></d:set></d:propertyupdate>")
            }
        val response =
            request(
                url = targetUrl,
                method = "PROPPATCH",
                body = body,
                allowRedirects = false,
            )
        requireSuccessful(response, "PROPPATCH", targetUrl)
    }

    /** Deletes a CalDAV calendar collection on the server. */
    suspend fun deleteCalendar(calendarUrl: HttpUrl) {
        validateEndpoint(calendarUrl)
        requireSameOrigin(serviceRoot, calendarUrl)
        val targetUrl = normalizeCollectionUrl(calendarUrl)
        require(targetUrl.encodedPath != "/") { "Refusing to delete the CalDAV server root." }
        val response =
            request(
                url = targetUrl,
                method = "DELETE",
                allowRedirects = false,
            )
        requireSuccessful(response, "DELETE", targetUrl)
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
            when (val outcome = executeCancellable(request, allowRedirects)) {
                is CallOutcome.Redirect -> {
                    if (redirectCount == MAX_REDIRECTS || outcome.locationUrl == null) {
                        throw CalDavProtocolException("CalDAV redirect limit exceeded or invalid Location header.")
                    }
                    requireSameOrigin(serviceRoot, outcome.locationUrl)
                    validateEndpoint(outcome.locationUrl)
                    request = request.newBuilder().url(outcome.locationUrl).build()
                }
                is CallOutcome.Completed -> return outcome.response
            }
        }
        throw CalDavProtocolException("CalDAV redirect limit exceeded.")
    }

    private suspend fun executeCancellable(
        callRequest: Request,
        allowRedirects: Boolean,
    ): CallOutcome =
        suspendCancellableCoroutine { continuation ->
            val call = networkClient.newCall(callRequest)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(e)
                        }
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        try {
                            response.use { res ->
                                val location = res.header("Location")
                                val result =
                                    if (res.code in REDIRECT_CODES && location != null) {
                                        if (!allowRedirects) {
                                            throw CalDavProtocolException(
                                                "${callRequest.method} to ${callRequest.url} was redirected; " +
                                                    "write redirects are refused.",
                                            )
                                        }
                                        CallOutcome.Redirect(res.request.url.resolve(location))
                                    } else {
                                        CallOutcome.Completed(
                                            HttpResponse(
                                                code = res.code,
                                                headers = res.headers,
                                                url = res.request.url,
                                                body = readBounded(res, MAX_RESPONSE_BYTES),
                                            ),
                                        )
                                    }
                                if (continuation.isActive) {
                                    continuation.resume(result)
                                }
                            }
                        } catch (error: Throwable) {
                            if (continuation.isActive) {
                                continuation.resumeWithException(error)
                            }
                        }
                    }
                },
            )
        }

    private fun assertWritable(
        calendar: CalDavCalendar,
        objectUrl: HttpUrl,
    ) {
        val rawAllowed =
            when (val policy = writePolicy) {
                CalDavWritePolicy.ReadOnly ->
                    throw IllegalArgumentException(
                        "This CalDAV client is read-only. Explicit write permission is required.",
                    )
                is CalDavWritePolicy.CollectionOnly -> policy.collectionUrl
                is CalDavWritePolicy.TestCollectionOnly -> policy.collectionUrl
            }
        validateEndpoint(rawAllowed)
        validateEndpoint(calendar.href)
        validateEndpoint(objectUrl)
        val allowedCollection = normalizeCollectionUrl(rawAllowed)
        val requestedCollection = normalizeCollectionUrl(calendar.href)
        if (writePolicy is CalDavWritePolicy.TestCollectionOnly) {
            require(requestedCollection == allowedCollection && isExactTestCollection(requestedCollection)) {
                "Refusing write outside the explicitly configured calendula-test collection."
            }
        } else {
            require(requestedCollection == allowedCollection && allowedCollection.encodedPath != "/") {
                "Refusing write outside the authorized CalDAV collection."
            }
        }
        require(sameOrigin(allowedCollection, objectUrl)) {
            "Refusing write to a different CalDAV origin."
        }
        val objectParent = normalizeCollectionUrl(objectUrl.resolve(".") ?: objectUrl)
        require(objectParent == allowedCollection) {
            "Refusing write to an object outside the authorized CalDAV collection."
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

    private fun normalizeColorHex(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf(String::isNotEmpty) ?: return null
        return if (COLOR_HEX_PATTERN.matches(trimmed)) trimmed.uppercase() else null
    }

    companion object {
        private const val DAV = "DAV:"
        private const val CALDAV = "urn:ietf:params:xml:ns:caldav"
        private const val ICAL_NS = "http://apple.com/ns/ical/"
        private const val TEST_COLLECTION_PATH = "/collection-root/cresol/calendula-test/"
        private const val MAX_RESPONSE_BYTES = 5 * 1024 * 1024
        private const val MULTIGET_BATCH_SIZE = 25
        private const val MAX_REDIRECTS = 5
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        private val WRITABLE_PRIVILEGES = setOf("write", "write-content", "bind", "all")
        private val COLOR_HEX_PATTERN = Regex("^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$")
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

private sealed interface CallOutcome {
    data class Redirect(
        val locationUrl: HttpUrl?,
    ) : CallOutcome

    data class Completed(
        val response: HttpResponse,
    ) : CallOutcome
}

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
