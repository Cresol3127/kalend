package de.cresol.calendula.core.caldav

import com.sun.net.httpserver.HttpServer
import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventDateTime
import de.cresol.calendula.core.domain.EventSchedule
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList

class CalDavClientTest {
    @Test
    fun `discovery follows principal and calendar home links`() =
        withServer { baseUrl, requests, respond ->
            respond { request ->
                when (request.path) {
                    "/.well-known/caldav" ->
                        xmlResponse(
                            """
                            <d:multistatus xmlns:d="DAV:">
                              <d:response><d:propstat><d:prop>
                                <d:current-user-principal><d:href>/principals/cresol/</d:href></d:current-user-principal>
                              </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
                            </d:multistatus>
                            """,
                        )

                    "/principals/cresol/" ->
                        xmlResponse(
                            """
                            <d:multistatus xmlns:d="DAV:" xmlns:c="$CALDAV">
                              <d:response><d:propstat><d:prop>
                                <c:calendar-home-set><d:href>/calendars/cresol/</d:href></c:calendar-home-set>
                              </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
                            </d:multistatus>
                            """,
                        )

                    "/calendars/cresol/" ->
                        xmlResponse(
                            """
                            <d:multistatus xmlns:d="DAV:" xmlns:c="$CALDAV">
                              <d:response>
                                <d:href>/calendars/cresol/team/</d:href>
                                <d:propstat><d:prop>
                                  <d:resourcetype><d:collection/><c:calendar/></d:resourcetype>
                                  <d:displayname>Team</d:displayname>
                                  <c:calendar-description>Shared planning</c:calendar-description>
                                </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
                              </d:response>
                            </d:multistatus>
                            """,
                        )

                    else -> FakeResponse(404)
                }
            }

            val discovery = runBlocking { CalDavClient(baseUrl).discover() }

            assertEquals("/principals/cresol/", discovery.principalUrl.encodedPath)
            assertEquals("/calendars/cresol/", discovery.calendarHomeUrl.encodedPath)
            assertEquals(1, discovery.calendars.size)
            assertEquals("Team", discovery.calendars.single().displayName)
            assertEquals("Shared planning", discovery.calendars.single().description)
            assertEquals(listOf("PROPFIND", "PROPFIND", "PROPFIND"), requests.map { it.method })
            assertEquals(listOf("0", "0", "1"), requests.map { it.depth })
        }

    @Test
    fun `basic credentials are sent only after a same-origin challenge`() =
        withServer { baseUrl, requests, respond ->
            respond { request ->
                if (request.authorization == null) {
                    FakeResponse(
                        code = 401,
                        headers = mapOf("WWW-Authenticate" to "Basic realm=\"Calendula test\""),
                    )
                } else {
                    xmlResponse("""<d:multistatus xmlns:d="DAV:" xmlns:c="$CALDAV"/>""")
                }
            }

            val credentials = CalDavCredentials("cresol", "test-only-password")
            val home = baseUrl.newBuilder().addPathSegment("home").build()
            val calendars =
                runBlocking {
                    CalDavClient(baseUrl, credentials = credentials).listCalendars(home)
                }

            assertTrue(calendars.isEmpty())
            assertEquals(2, requests.size)
            assertEquals(null, requests.first().authorization)
            assertEquals(
                "Basic " +
                    java.util.Base64.getEncoder().encodeToString(
                        "cresol:test-only-password".toByteArray(StandardCharsets.UTF_8),
                    ),
                requests.last().authorization,
            )
            assertTrue(credentials.toString().contains("password=<redacted>"))
            assertTrue(!credentials.toString().contains("test-only-password"))
        }

    @Test
    fun `basic credentials do not answer a non-basic challenge`() =
        withServer { baseUrl, requests, respond ->
            respond {
                FakeResponse(
                    code = 401,
                    headers = mapOf("WWW-Authenticate" to "Digest realm=\"Calendula test\""),
                )
            }

            assertThrows(CalDavHttpException::class.java) {
                runBlocking {
                    val home = baseUrl.newBuilder().addPathSegment("home").build()
                    CalDavClient(
                        baseUrl,
                        credentials = CalDavCredentials("cresol", "test-only-password"),
                    ).listCalendars(home)
                }
            }
            assertEquals(1, requests.size)
            assertEquals(null, requests.single().authorization)
        }

    @Test
    fun `calendar query maps resources and event ETags`() =
        withServer { baseUrl, requests, respond ->
            val eventData =
                """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//Calendula Desktop//EN
                BEGIN:VEVENT
                UID:from-server
                DTSTART;VALUE=DATE:20261117
                DTEND;VALUE=DATE:20261118
                SUMMARY:Server event
                END:VEVENT
                END:VCALENDAR
                """.trimIndent()
            respond { request ->
                if (request.method == "REPORT") {
                    assertTrue(request.body.contains("<c:comp-filter name=\"VEVENT\"/>"))
                    assertEquals("1", request.depth)
                    xmlResponse(
                        """
                        <d:multistatus xmlns:d="DAV:" xmlns:c="$CALDAV">
                          <d:response>
                            <d:href>/calendars/cresol/team/event.ics</d:href>
                            <d:propstat><d:prop>
                              <d:getetag>"revision-7"</d:getetag>
                              <c:calendar-data><![CDATA[$eventData]]></c:calendar-data>
                            </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
                          </d:response>
                        </d:multistatus>
                        """,
                    )
                } else {
                    FakeResponse(404)
                }
            }

            val client = CalDavClient(baseUrl)
            val calendar =
                CalDavCalendar(
                    href = url(baseUrl, "/calendars/cresol/team/"),
                    displayName = "Team",
                    description = null,
                )
            val events = runBlocking { client.listEvents(calendar) }

            assertEquals(1, events.size)
            assertEquals("from-server", events.single().uid)
            assertEquals("\"revision-7\"", events.single().etag)
            assertEquals("Server event", events.single().title)
            assertEquals(1, requests.size)
        }

    @Test
    fun `create writes only to explicitly permitted test collection`() =
        withServer { baseUrl, requests, respond ->
            respond { request ->
                assertEquals("PUT", request.method)
                assertEquals("*", request.ifNoneMatch)
                assertTrue(request.contentType.startsWith("text/calendar"))
                assertTrue(request.body.contains("UID:allowed-event"))
                FakeResponse(201, headers = mapOf("ETag" to "\"created-1\""))
            }

            val calendar = testCalendar(baseUrl)
            val client =
                testWritableClient(
                    baseUrl = baseUrl,
                    collectionUrl = calendar.href,
                )
            val result =
                runBlocking {
                    client.createEvent(calendar, sampleEvent(calendar.id, "allowed-event"))
                }

            assertEquals("\"created-1\"", result.etag)
            assertTrue(result.calendarData.contains("UID:allowed-event"))
            assertTrue(result.href.encodedPath.startsWith(calendar.href.encodedPath))
            assertEquals(1, requests.size)
        }

    @Test
    fun `createEventGroup writes a master and override in one resource`() =
        withServer { baseUrl, requests, respond ->
            respond { request ->
                assertEquals("PUT", request.method)
                assertEquals("*", request.ifNoneMatch)
                assertEquals(2, Regex("BEGIN:VEVENT").findAll(request.body).count())
                assertTrue(request.body.contains("UID:series-event"))
                assertTrue(request.body.contains("RECURRENCE-ID"))
                FakeResponse(201, headers = mapOf("ETag" to "\"group-1\""))
            }

            val calendar = testCalendar(baseUrl)
            val client = testWritableClient(baseUrl, calendar.href)
            val master = sampleEvent(calendar.id, "series-event")
            val override =
                master.copy(
                    title = "Moved occurrence",
                    recurrenceId = EventDateTime.Date(LocalDate.parse("2026-11-18")),
                )

            val result =
                runBlocking {
                    client.createEventGroup(calendar, listOf(master, override))
                }

            assertEquals("\"group-1\"", result.etag)
            assertEquals(2, Regex("BEGIN:VEVENT").findAll(result.calendarData).count())
            assertEquals(1, requests.size)
        }

    @Test
    fun `default client is read-only and sends no write request`() =
        withServer { baseUrl, requests, _ ->
            val calendar = testCalendar(baseUrl)
            val client = CalDavClient(baseUrl)

            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { client.createEvent(calendar, sampleEvent(calendar.id)) }
            }
            assertTrue(requests.isEmpty())
        }

    @Test
    fun `non-test collection cannot be configured as writable`() =
        withServer { baseUrl, _, _ ->
            val unsafeCollection = url(baseUrl, "/calendars/cresol/personal/")

            assertThrows(IllegalArgumentException::class.java) {
                testWritableClient(baseUrl, unsafeCollection)
            }
        }

    @Test
    fun `updates use If-Match and convert HTTP 412 into a conflict`() =
        withServer { baseUrl, requests, respond ->
            respond { request ->
                assertTrue(request.body.contains("X-CALENDULA-KEEP:keep-this"))
                assertTrue(request.body.contains("BEGIN:VALARM"))
                assertTrue(request.body.contains("SUMMARY:Updated title"))
                FakeResponse(412)
            }
            val calendar = testCalendar(baseUrl)
            val client = testWritableClient(baseUrl, calendar.href)
            val objectUrl = url(baseUrl, "/collection-root/cresol/calendula-test/existing.ics")
            val resourceData =
                """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//Example//Test//EN
                BEGIN:VEVENT
                UID:allowed-event
                DTSTART;VALUE=DATE:20261117
                DTEND;VALUE=DATE:20261118
                SUMMARY:Original title
                X-CALENDULA-KEEP:keep-this
                BEGIN:VALARM
                ACTION:DISPLAY
                TRIGGER:-PT10M
                DESCRIPTION:Reminder
                END:VALARM
                END:VEVENT
                END:VCALENDAR
                """.trimIndent()
            val resource =
                CalDavObject(
                    href = objectUrl,
                    etag = "\"old-revision\"",
                    calendarData = resourceData,
                )

            assertThrows(CalDavConflictException::class.java) {
                runBlocking {
                    client.updateEvent(
                        calendar = calendar,
                        resource = resource,
                        event = sampleEvent(calendar.id).copy(title = "Updated title"),
                    )
                }
            }

            assertEquals("\"old-revision\"", requests.single().ifMatch)
            assertEquals("PUT", requests.single().method)
        }

    @Test
    fun `delete requires a conditional request and remains collection-scoped`() =
        withServer { baseUrl, requests, respond ->
            respond { request ->
                assertEquals("DELETE", request.method)
                assertEquals("\"delete-revision\"", request.ifMatch)
                FakeResponse(204)
            }
            val calendar = testCalendar(baseUrl)
            val client = testWritableClient(baseUrl, calendar.href)
            val objectUrl = url(baseUrl, "/collection-root/cresol/calendula-test/to-delete.ics")

            runBlocking { client.deleteObject(calendar, objectUrl, "\"delete-revision\"") }

            assertEquals(1, requests.size)
        }

    @Test
    fun `plain HTTP remote endpoint and cross-origin DAV href are rejected`() =
        withServer { baseUrl, _, respond ->
            assertThrows(IllegalArgumentException::class.java) {
                CalDavClient("http://example.test/".toHttpUrl())
            }

            respond {
                xmlResponse(
                    """
                    <d:multistatus xmlns:d="DAV:">
                      <d:response><d:propstat><d:prop>
                        <d:current-user-principal><d:href>https://example.test/principal/</d:href></d:current-user-principal>
                      </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
                    </d:multistatus>
                    """,
                )
            }
            val client = CalDavClient(baseUrl)

            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { client.discover() }
            }
        }

    @Test
    fun `service and writable collection endpoints must match exact safe paths`() =
        withServer { baseUrl, _, _ ->
            assertThrows(IllegalArgumentException::class.java) {
                CalDavClient(url(baseUrl, "/radicale/"))
            }
            assertThrows(IllegalArgumentException::class.java) {
                CalDavClient(baseUrl.newBuilder().addQueryParameter("redirect", "elsewhere").build())
            }
            assertThrows(IllegalArgumentException::class.java) {
                testWritableClient(
                    baseUrl,
                    url(baseUrl, "/other-root/cresol/calendula-test/"),
                )
            }
            assertThrows(IllegalArgumentException::class.java) {
                testWritableClient(
                    baseUrl,
                    url(baseUrl, "/collection-root/cresol/calendula-test/")
                        .newBuilder()
                        .addQueryParameter("unsafe", "1")
                        .build(),
                )
            }
        }

    @Test
    fun `write resource URL with query is rejected before network access`() =
        withServer { baseUrl, requests, _ ->
            val calendar = testCalendar(baseUrl)
            val client = testWritableClient(baseUrl, calendar.href)
            val objectUrl =
                url(baseUrl, "/collection-root/cresol/calendula-test/event.ics")
                    .newBuilder()
                    .addQueryParameter("unsafe", "1")
                    .build()

            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { client.deleteObject(calendar, objectUrl, "\"etag\"") }
            }
            assertTrue(requests.isEmpty())
        }

    @Test
    fun `discover reads calendar colors and read-only privilege sets while CollectionOnly permits non-test collections`() {
        withServer { baseUrl, requests, setResponder ->
            setResponder { request ->
                when {
                    request.path == "/.well-known/caldav" ->
                        FakeResponse(
                            207,
                            """<d:multistatus xmlns:d="DAV:"><d:response><d:propstat><d:prop><d:current-user-principal><d:href>/principals/cresol/</d:href></d:current-user-principal></d:prop></d:propstat></d:response></d:multistatus>""",
                        )
                    request.path == "/principals/cresol/" ->
                        FakeResponse(
                            207,
                            """<d:multistatus xmlns:d="DAV:"><d:response><d:propstat><d:prop><c:calendar-home-set xmlns:c="$CALDAV"><d:href>/cresol/</d:href></c:calendar-home-set></d:prop></d:propstat></d:response></d:multistatus>""",
                        )
                    request.path == "/cresol/" ->
                        FakeResponse(
                            207,
                            """
                            <d:multistatus xmlns:d="DAV:" xmlns:c="$CALDAV" xmlns:ai="http://apple.com/ns/ical/">
                              <d:response>
                                <d:href>/cresol/official/</d:href>
                                <d:propstat>
                                  <d:prop>
                                    <d:resourcetype><d:collection/><c:calendar/></d:resourcetype>
                                    <d:displayname>Official</d:displayname>
                                    <ai:calendar-color>#c89217ff</ai:calendar-color>
                                    <d:current-user-privilege-set><d:privilege><d:write/></d:privilege></d:current-user-privilege-set>
                                  </d:prop>
                                </d:propstat>
                              </d:response>
                              <d:response>
                                <d:href>/cresol/readonly/</d:href>
                                <d:propstat>
                                  <d:prop>
                                    <d:resourcetype><d:collection/><c:calendar/></d:resourcetype>
                                    <d:displayname>Readonly</d:displayname>
                                    <d:current-user-privilege-set><d:privilege><d:read/></d:privilege></d:current-user-privilege-set>
                                  </d:prop>
                                </d:propstat>
                              </d:response>
                            </d:multistatus>
                            """.trimIndent(),
                        )
                    request.method == "PUT" -> FakeResponse(201, headers = mapOf("ETag" to "\"new-etag\""))
                    else -> FakeResponse(404)
                }
            }
            val client = CalDavClient(baseUrl)
            val discovery = runBlocking { client.discover() }
            assertEquals(2, discovery.calendars.size)
            val official = discovery.calendars.first { it.displayName == "Official" }
            val readonly = discovery.calendars.first { it.displayName == "Readonly" }
            assertEquals("#C89217FF", official.colorHex)
            assertTrue(official.writable)
            assertEquals(false, readonly.writable)

            val writableClient =
                CalDavClient(
                    serviceUrl = baseUrl,
                    writePolicy = CalDavWritePolicy.CollectionOnly(official.href),
                )
            val created = runBlocking { writableClient.createEvent(official, sampleEvent(official.id)) }
            assertEquals("\"new-etag\"", created.etag)
            assertTrue(requests.any { it.method == "PUT" && it.path.startsWith("/cresol/official/") })
        }
    }

    @Test
    fun `createCalendar sends MKCALENDAR with displayname, color, and description`() =
        withServer { baseUrl, requests, respond ->
            respond { request ->
                assertEquals("MKCALENDAR", request.method)
                assertEquals("/calendars/cresol/personal-projects/", request.path)
                assertTrue(request.body.contains("<d:displayname>Personal Projects</d:displayname>"))
                assertTrue(request.body.contains("<a:calendar-color>#226F6B</a:calendar-color>"))
                assertTrue(request.body.contains("<c:calendar-description>Side quests</c:calendar-description>"))
                FakeResponse(201)
            }

            val client = CalDavClient(baseUrl)
            val home = url(baseUrl, "/calendars/cresol/")
            val created =
                runBlocking {
                    client.createCalendar(
                        calendarHomeUrl = home,
                        slug = "personal-projects",
                        displayName = "Personal Projects",
                        colorHex = "#226f6b",
                        description = "Side quests",
                    )
                }

            assertEquals("/calendars/cresol/personal-projects/", created.href.encodedPath)
            assertEquals("Personal Projects", created.displayName)
            assertEquals("#226F6B", created.colorHex)
            assertEquals("Side quests", created.description)
            assertTrue(created.writable)
            assertEquals(1, requests.size)
        }

    @Test
    fun `updateCalendarProperties sends PROPPATCH and deleteCalendar sends DELETE`() =
        withServer { baseUrl, requests, respond ->
            respond { request ->
                when (request.method) {
                    "PROPPATCH" -> {
                        assertEquals("/calendars/cresol/work/", request.path)
                        assertTrue(request.body.contains("<d:displayname>Work Renamed</d:displayname>"))
                        assertTrue(request.body.contains("<a:calendar-color>#D97706</a:calendar-color>"))
                        FakeResponse(207, """<d:multistatus xmlns:d="DAV:"/>""")
                    }

                    "DELETE" -> {
                        assertEquals("/calendars/cresol/work/", request.path)
                        FakeResponse(204)
                    }

                    else -> FakeResponse(405)
                }
            }

            val client = CalDavClient(baseUrl)
            val calUrl = url(baseUrl, "/calendars/cresol/work/")
            runBlocking {
                client.updateCalendarProperties(
                    calendarUrl = calUrl,
                    displayName = "Work Renamed",
                    colorHex = "#D97706",
                    description = "Updated",
                )
                client.deleteCalendar(calUrl)
            }

            assertEquals(listOf("PROPPATCH", "DELETE"), requests.map { it.method })
        }

    private fun testWritableClient(
        baseUrl: HttpUrl,
        collectionUrl: HttpUrl,
    ) = CalDavClient(
        serviceUrl = baseUrl,
        writePolicy = CalDavWritePolicy.TestCollectionOnly(collectionUrl),
    )

    private fun testCalendar(baseUrl: HttpUrl) =
        CalDavCalendar(
            href = url(baseUrl, "/collection-root/cresol/calendula-test/"),
            displayName = "Integration test collection",
            description = null,
        )

    private fun url(
        baseUrl: HttpUrl,
        path: String,
    ): HttpUrl = baseUrl.newBuilder().encodedPath(path).build()

    private fun sampleEvent(
        calendarId: String,
        uid: String = "allowed-event",
    ) = CalendarEvent(
        uid = uid,
        calendarId = calendarId,
        title = "Write guard test",
        schedule =
            EventSchedule.AllDay(
                LocalDate.parse("2026-11-17"),
                LocalDate.parse("2026-11-18"),
            ),
    )

    private fun xmlResponse(
        xml: String,
        headers: Map<String, String> = emptyMap(),
    ) = FakeResponse(207, xml.trimIndent(), headers)

    private fun withServer(
        block: (
            HttpUrl,
            List<RecordedRequest>,
            (((RecordedRequest) -> FakeResponse) -> Unit),
        ) -> Unit,
    ) {
        val requests = CopyOnWriteArrayList<RecordedRequest>()
        var responder: (RecordedRequest) -> FakeResponse = { FakeResponse(404) }
        val server =
            HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                createContext("/") { exchange ->
                    val body = exchange.requestBody.readAllBytes().toString(StandardCharsets.UTF_8)
                    val recorded =
                        RecordedRequest(
                            method = exchange.requestMethod,
                            path = exchange.requestURI.rawPath,
                            depth = exchange.requestHeaders.getFirst("Depth"),
                            ifMatch = exchange.requestHeaders.getFirst("If-Match"),
                            ifNoneMatch = exchange.requestHeaders.getFirst("If-None-Match"),
                            contentType = exchange.requestHeaders.getFirst("Content-Type").orEmpty(),
                            authorization = exchange.requestHeaders.getFirst("Authorization"),
                            body = body,
                        )
                    requests += recorded
                    val response = responder(recorded)
                    response.headers.forEach { (name, value) -> exchange.responseHeaders.add(name, value) }
                    val responseBytes = response.body.toByteArray(StandardCharsets.UTF_8)
                    if (response.code == 204) {
                        exchange.sendResponseHeaders(response.code, -1)
                    } else {
                        exchange.sendResponseHeaders(response.code, responseBytes.size.toLong())
                        exchange.responseBody.use { it.write(responseBytes) }
                    }
                    exchange.close()
                }
                start()
            }
        val setResponder: ((RecordedRequest) -> FakeResponse) -> Unit = {
            responder = it
        }
        try {
            block("http://127.0.0.1:${server.address.port}/".toHttpUrl(), requests, setResponder)
        } finally {
            server.stop(0)
        }
    }

    private data class RecordedRequest(
        val method: String,
        val path: String,
        val depth: String?,
        val ifMatch: String?,
        val ifNoneMatch: String?,
        val contentType: String,
        val authorization: String?,
        val body: String,
    )

    private data class FakeResponse(
        val code: Int,
        val body: String = "",
        val headers: Map<String, String> = emptyMap(),
    )

    companion object {
        private const val CALDAV = "urn:ietf:params:xml:ns:caldav"
    }
}
