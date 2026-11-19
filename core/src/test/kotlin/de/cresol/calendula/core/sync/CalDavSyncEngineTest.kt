package de.cresol.calendula.core.sync

import com.sun.net.httpserver.HttpServer
import de.cresol.calendula.core.caldav.CalDavCalendar
import de.cresol.calendula.core.caldav.CalDavClient
import de.cresol.calendula.core.caldav.CalDavObject
import de.cresol.calendula.core.caldav.CalDavWritePolicy
import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventSchedule
import de.cresol.calendula.core.storage.OutboxCommand
import de.cresol.calendula.core.storage.OutboxStatus
import de.cresol.calendula.core.storage.SqliteCalendarStore
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList

class CalDavSyncEngineTest {
    @TempDir
    lateinit var temporaryDirectory: Path

    @Test
    fun `one-shot sync acknowledges create atomically with server ETag`() {
        withServer { baseUrl, requests, respond ->
            respond { request ->
                assertEquals("PUT", request.method)
                assertEquals("*", request.ifNoneMatch)
                FakeResponse(201, headers = mapOf("ETag" to "\"created-1\""))
            }
            val calendar = testCalendar(baseUrl)
            val client = testWritableClient(baseUrl, calendar.href)

            SqliteCalendarStore(temporaryDirectory.resolve("sync-create.sqlite")).use { store ->
                store.saveCalendar(calendar)
                val event = sampleEvent(calendar.id)
                store.enqueue(OutboxCommand.Create(event))

                val report = runBlocking { CalDavSyncEngine(client, store, calendar).syncPending() }

                assertEquals(SyncReport(acknowledged = 1, conflicts = 0, retryableFailures = 0), report)
                assertTrue(store.allOutbox().isEmpty())
                assertEquals("\"created-1\"", store.events(calendar.id).single().etag)
                assertEquals(1, store.resources(calendar.id).size)
                assertTrue(requests.single().path.startsWith(calendar.href.encodedPath))
            }
        }
    }

    @Test
    fun `HTTP 412 remains a visible local edit and is persisted as conflict`() {
        withServer { baseUrl, requests, respond ->
            respond { request ->
                assertEquals("PUT", request.method)
                assertEquals("\"revision-1\"", request.ifMatch)
                assertTrue(request.body.contains("X-KEEP-ME:vendor-value"))
                assertTrue(request.body.contains("BEGIN:VALARM"))
                assertTrue(request.body.contains("SUMMARY:Locally edited title"))
                FakeResponse(412)
            }
            val calendar = testCalendar(baseUrl)
            val client = testWritableClient(baseUrl, calendar.href)
            val href =
                calendar.href
                    .newBuilder()
                    .addPathSegment("event.ics")
                    .build()
            val resourceData =
                """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//Example//Test//EN
                BEGIN:VEVENT
                UID:sync-conflict@example.test
                DTSTART;VALUE=DATE:20261117
                DTEND;VALUE=DATE:20261118
                SUMMARY:Server title
                X-KEEP-ME:vendor-value
                BEGIN:VALARM
                ACTION:DISPLAY
                TRIGGER:-PT10M
                DESCRIPTION:Reminder
                END:VALARM
                END:VEVENT
                END:VCALENDAR
                """.trimIndent()

            SqliteCalendarStore(temporaryDirectory.resolve("sync-conflict.sqlite")).use { store ->
                store.saveCalendar(calendar)
                val baseResource = CalDavObject(href, "\"revision-1\"", resourceData)
                store.saveRemoteResource(calendar.id, baseResource)
                val update =
                    store
                        .events(calendar.id)
                        .single()
                        .copy(title = "Locally edited title")
                store.enqueue(OutboxCommand.Update(update, baseResource))

                val report = runBlocking { CalDavSyncEngine(client, store, calendar).syncPending() }

                assertEquals(SyncReport(acknowledged = 0, conflicts = 1, retryableFailures = 0), report)
                assertEquals(OutboxStatus.CONFLICT, store.allOutbox().single().status)
                assertEquals("Locally edited title", store.events(calendar.id).single().title)
                assertEquals("\"revision-1\"", store.resources(calendar.id).single().etag)
                assertEquals(1, requests.size)
            }
        }
    }

    @Test
    fun `HTTP server failure increments durable retry state without losing the edit`() {
        withServer { baseUrl, _, respond ->
            respond { FakeResponse(503) }
            val calendar = testCalendar(baseUrl)
            val client = testWritableClient(baseUrl, calendar.href)

            SqliteCalendarStore(temporaryDirectory.resolve("sync-retry.sqlite")).use { store ->
                store.saveCalendar(calendar)
                val event = sampleEvent(calendar.id)
                val outboxId = store.enqueue(OutboxCommand.Create(event))

                val report = runBlocking { CalDavSyncEngine(client, store, calendar).syncPending() }

                assertEquals(SyncReport(acknowledged = 0, conflicts = 0, retryableFailures = 1), report)
                val retry = store.pendingOutbox(calendar.id).single()
                assertEquals(outboxId, retry.id)
                assertEquals(1, retry.retryCount)
                assertTrue(retry.lastError.orEmpty().contains("503"))
                assertEquals(listOf(event), store.events(calendar.id))
            }
        }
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

    private fun sampleEvent(calendarId: String) =
        CalendarEvent(
            uid = "sync-create@example.test",
            calendarId = calendarId,
            title = "Sync outbox test",
            schedule =
                EventSchedule.AllDay(
                    startDate = LocalDate.parse("2026-11-17"),
                    endDateExclusive = LocalDate.parse("2026-11-18"),
                ),
        )

    private fun url(
        baseUrl: HttpUrl,
        path: String,
    ): HttpUrl = baseUrl.newBuilder().encodedPath(path).build()

    private fun withServer(
        block: (
            HttpUrl,
            List<RecordedRequest>,
            ((RecordedRequest) -> FakeResponse) -> Unit,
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
                            ifMatch = exchange.requestHeaders.getFirst("If-Match"),
                            ifNoneMatch = exchange.requestHeaders.getFirst("If-None-Match"),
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
                        if (responseBytes.isNotEmpty()) {
                            exchange.responseBody.use { it.write(responseBytes) }
                        }
                    }
                    exchange.close()
                }
                start()
            }
        val setResponder: ((RecordedRequest) -> FakeResponse) -> Unit = { responder = it }
        try {
            block("http://127.0.0.1:${server.address.port}/".toHttpUrl(), requests, setResponder)
        } finally {
            server.stop(0)
        }
    }

    private data class RecordedRequest(
        val method: String,
        val path: String,
        val ifMatch: String?,
        val ifNoneMatch: String?,
        val body: String,
    )

    private data class FakeResponse(
        val code: Int,
        val body: String = "",
        val headers: Map<String, String> = emptyMap(),
    )
}
