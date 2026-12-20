package de.cresol.calendula

import de.cresol.calendula.core.caldav.CalDavCalendar
import de.cresol.calendula.core.caldav.CalDavObject
import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventSchedule
import de.cresol.calendula.core.ical.IcalendarCodec
import de.cresol.calendula.core.storage.OutboxCommand
import de.cresol.calendula.core.storage.SqliteCalendarStore
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.ZoneId
import java.time.ZonedDateTime

class DesktopCalendarSessionTest {
    @TempDir
    lateinit var temporaryDirectory: Path

    private val codec = IcalendarCodec()

    @Test
    fun `complete event edits are queued against the original ETag`() {
        val calendar = testCalendar()
        val resource = testResource(calendar, "\"revision-1\"", originalEvent(calendar.id))
        val store = SqliteCalendarStore(temporaryDirectory.resolve("calendar.sqlite"))
        store.saveCalendar(calendar)
        store.saveRemoteResource(calendar.id, resource)
        val session = testSession(store)

        try {
            val original = session.cachedSnapshot().events.single()
            val updated =
                original.copy(
                    title = "Updated meeting",
                    description = "Updated notes",
                    location = "Library",
                    schedule =
                        EventSchedule.Timed(
                            ZonedDateTime.parse("2026-11-18T11:00:00+01:00[Europe/Berlin]"),
                            ZonedDateTime.parse("2026-11-18T12:00:00+01:00[Europe/Berlin]"),
                        ),
                    sequence = original.sequence + 1,
                )

            session.updateEvent(original, updated)

            val pending = store.pendingOutbox().single()
            val command = pending.command as OutboxCommand.Update
            assertEquals(updated, command.event)
            assertEquals("\"revision-1\"", command.baseResource.etag)
            assertEquals(resource.href, command.baseResource.href)
        } finally {
            session.close()
        }
    }

    @Test
    fun `stale editor snapshot is rejected after cache refresh`() {
        val calendar = testCalendar()
        val firstResource = testResource(calendar, "\"revision-1\"", originalEvent(calendar.id))
        val store = SqliteCalendarStore(temporaryDirectory.resolve("stale.sqlite"))
        store.saveCalendar(calendar)
        store.saveRemoteResource(calendar.id, firstResource)
        val session = testSession(store)

        try {
            val original = session.cachedSnapshot().events.single()
            val latestResource =
                testResource(
                    calendar,
                    "\"revision-2\"",
                    originalEvent(calendar.id).copy(title = "Changed on server"),
                )
            store.replaceRemoteSnapshot(calendar.id, listOf(latestResource))

            assertThrows(IllegalStateException::class.java) {
                session.updateEvent(original, original.copy(title = "My edit"))
            }
            assertTrue(store.pendingOutbox().isEmpty())
        } finally {
            session.close()
        }
    }

    @Test
    fun `writable user calendars prefer Official as default while read-only collections reject writes`() {
        val official =
            CalDavCalendar(
                href = "http://127.0.0.1:5232/collection-root/cresol/official/".toHttpUrl(),
                displayName = "Official",
                description = null,
                colorHex = "#C89217FF",
                writable = true,
            )
        val formula1 =
            CalDavCalendar(
                href = "http://127.0.0.1:5232/collection-root/cresol/f1/".toHttpUrl(),
                displayName = "Formula 1",
                description = null,
                colorHex = "#CF263FFF",
                writable = true,
            )
        val subscribed =
            CalDavCalendar(
                href = "http://127.0.0.1:5232/collection-root/cresol/holidays/".toHttpUrl(),
                displayName = "Holidays",
                description = null,
                writable = false,
            )
        val store = SqliteCalendarStore(temporaryDirectory.resolve("multi-cal.sqlite"))
        store.saveCalendar(formula1)
        store.saveCalendar(official)
        store.saveCalendar(subscribed)
        val session = testSession(store)

        try {
            val snapshot = session.cachedSnapshot()
            assertEquals(official.id, snapshot.writableCalendarId)
            assertEquals(setOf(official.id, formula1.id), snapshot.writableCalendarIds)
            assertThrows(IllegalArgumentException::class.java) {
                session.createEvent(originalEvent(subscribed.id))
            }
        } finally {
            session.close()
        }
    }

    private fun testSession(store: SqliteCalendarStore) =
        DesktopCalendarSession(
            account =
                CalDavAccountConfiguration(
                    serviceUrl = "http://127.0.0.1:5232/",
                    username = "",
                    hasSavedPassword = false,
                ),
            credentialProvider = { null },
            store = store,
            codec = codec,
        )

    private fun testCalendar() =
        CalDavCalendar(
            href = "http://127.0.0.1:5232/collection-root/cresol/calendula-test/".toHttpUrl(),
            displayName = "Test calendar",
            description = null,
        )

    private fun originalEvent(calendarId: String) =
        CalendarEvent(
            uid = "meeting@example.test",
            calendarId = calendarId,
            title = "Planning meeting",
            schedule =
                EventSchedule.Timed(
                    ZonedDateTime.of(2026, 11, 18, 9, 0, 0, 0, ZoneId.of("Europe/Berlin")),
                    ZonedDateTime.of(2026, 11, 18, 10, 0, 0, 0, ZoneId.of("Europe/Berlin")),
                ),
        )

    private fun testResource(
        calendar: CalDavCalendar,
        etag: String,
        event: CalendarEvent,
    ) = CalDavObject(
        href =
            calendar.href
                .newBuilder()
                .addPathSegment("meeting.ics")
                .build(),
        etag = etag,
        calendarData = codec.encode(event),
    )
}
