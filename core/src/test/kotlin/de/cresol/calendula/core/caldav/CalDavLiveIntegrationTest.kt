package de.cresol.calendula.core.caldav

import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventSchedule
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

/**
 * Opt-in end-to-end check against a real CalDAV server. It is skipped unless
 * CALDAV_LIVE_URL points at a loopback server that exposes the exact
 * calendula-test collection and CALDAV_LIVE_USER/CALDAV_LIVE_PASSWORD hold
 * credentials for it.
 */
class CalDavLiveIntegrationTest {
    private val serverUrl = System.getenv("CALDAV_LIVE_URL")
    private val username = System.getenv("CALDAV_LIVE_USER")
    private val password = System.getenv("CALDAV_LIVE_PASSWORD")

    @Test
    fun `discovery create update conflict and delete round trip`() =
        runBlocking {
            assumeTrue(serverUrl != null && username != null && password != null, "Live CalDAV env not configured")
            val origin = requireNotNull(serverUrl).toHttpUrl()
            val collectionUrl = origin.resolve("/collection-root/cresol/calendula-test/")!!
            val calendar = CalDavCalendar(href = collectionUrl, displayName = "calendula-test", description = null)
            val client =
                CalDavClient(
                    serviceUrl = origin,
                    writePolicy = CalDavWritePolicy.TestCollectionOnly(collectionUrl),
                    credentials = CalDavCredentials(requireNotNull(username), requireNotNull(password)),
                )

            val discovery = client.discover()
            assertTrue(discovery.principalUrl.toString().isNotBlank())
            assertTrue(discovery.calendarHomeUrl.toString().isNotBlank())

            // Fail closed instead of deleting data a previous run or a person left here.
            assertEquals(
                0,
                client.listObjects(calendar).size,
                "Live check needs an empty calendula-test collection; it never clears existing data.",
            )

            val uid = "live-${System.nanoTime()}@calendula.desktop"
            val start = ZonedDateTime.of(2026, 12, 1, 9, 30, 0, 0, ZoneOffset.UTC)
            val drafted =
                CalendarEvent(
                    uid = uid,
                    calendarId = calendar.id,
                    title = "Live validation",
                    schedule = EventSchedule.Timed(start, start.plusMinutes(45)),
                    description = "Created by CalDavLiveIntegrationTest",
                    location = "Loopback",
                )

            val created = client.createEvent(calendar, drafted)
            assertTrue(created.etag?.isNotBlank() == true, "Create must return an ETag")

            val listed = client.listObjects(calendar)
            val stored = listed.single { it.calendarData.contains(uid) }
            assertNotNull(stored.etag)
            assertTrue(stored.calendarData.contains("Live validation"))

            val updatedEvent = drafted.copy(title = "Live validation updated")
            val updated = client.updateEvent(calendar, stored, updatedEvent)
            assertTrue(updated.etag?.isNotBlank() == true, "Update must return a fresh ETag")

            val differing =
                assertThrows(CalDavConflictException::class.java) {
                    runBlocking { client.updateEvent(calendar, stored, drafted.copy(title = "Stale")) }
                }
            assertTrue(differing.message?.isNotBlank() == true)

            client.deleteObject(calendar, updated.href, requireNotNull(updated.etag))
            val remaining = client.listObjects(calendar)
            assertTrue(remaining.none { it.calendarData.contains(uid) })
            assertEquals(0, remaining.size)
        }
}
