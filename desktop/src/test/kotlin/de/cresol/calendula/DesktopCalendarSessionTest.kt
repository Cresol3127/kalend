package de.cresol.calendula

import de.cresol.calendula.core.caldav.CalDavCalendar
import de.cresol.calendula.core.caldav.CalDavObject
import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventDateTime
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

    @Test
    fun `deleting an override keeps the recurring master and unmodelled data`() {
        val calendar = testCalendar()
        val recurringData =
            """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Example//Test//EN
            BEGIN:VEVENT
            UID:series@example.test
            DTSTART:20261102T090000Z
            DTEND:20261102T093000Z
            RRULE:FREQ=WEEKLY;COUNT=4
            SUMMARY:Standup
            X-KEEP-ME:vendor-value
            END:VEVENT
            BEGIN:VEVENT
            UID:series@example.test
            RECURRENCE-ID:20261109T090000Z
            DTSTART:20261109T100000Z
            DTEND:20261109T103000Z
            SUMMARY:Moved standup
            END:VEVENT
            END:VCALENDAR
            """.trimIndent()
        val resource =
            CalDavObject(
                href =
                    calendar.href
                        .newBuilder()
                        .addPathSegment("series.ics")
                        .build(),
                etag = "\"revision-1\"",
                calendarData = recurringData,
            )
        val store = SqliteCalendarStore(temporaryDirectory.resolve("delete-override.sqlite"))
        store.saveCalendar(calendar)
        store.saveRemoteResource(calendar.id, resource)
        val session = testSession(store)
        try {
            val override = session.cachedSnapshot().events.single { it.recurrenceId != null }
            session.deleteEvent(override)

            val pending = store.pendingOutbox().single()
            assertTrue(pending.command is OutboxCommand.Update)
            val command = pending.command as OutboxCommand.Update
            assertEquals(resource, command.baseResource)
            assertTrue(command.event.exceptionDates.any { it == override.recurrenceId })
            val updatedData = codec.updateResource(resource.calendarData, command.event)
            assertTrue(updatedData.contains("X-KEEP-ME:vendor-value"))
            assertTrue(updatedData.contains("RRULE:FREQ=WEEKLY;COUNT=4"))
            assertTrue(updatedData.contains("EXDATE"))
            val remaining = codec.decode(updatedData, calendar.id)
            assertEquals(listOf("Standup"), remaining.map { it.title })
            assertEquals(listOf("Standup"), session.cachedSnapshot().events.map { it.title })
        } finally {
            session.close()
        }
    }

    @Test
    fun `deleting a single occurrence adds an EXDATE instead of removing the series`() {
        val calendar = testCalendar()
        val recurringData =
            """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Example//Test//EN
            BEGIN:VEVENT
            UID:series@example.test
            DTSTART:20261102T090000Z
            DTEND:20261102T093000Z
            RRULE:FREQ=WEEKLY;COUNT=4
            SUMMARY:Standup
            X-KEEP-ME:vendor-value
            END:VEVENT
            END:VCALENDAR
            """.trimIndent()
        val resource =
            CalDavObject(
                href =
                    calendar.href
                        .newBuilder()
                        .addPathSegment("series.ics")
                        .build(),
                etag = "\"revision-1\"",
                calendarData = recurringData,
            )
        val store = SqliteCalendarStore(temporaryDirectory.resolve("delete-occurrence.sqlite"))
        store.saveCalendar(calendar)
        store.saveRemoteResource(calendar.id, resource)
        val session = testSession(store)
        try {
            val master = session.cachedSnapshot().events.single()
            val occurrence =
                EventDateTime.Zoned(ZonedDateTime.parse("2026-11-09T09:00:00Z"))
            session.deleteOccurrence(master, occurrence)

            val pending = store.pendingOutbox().single()
            assertTrue(pending.command is OutboxCommand.Update)
            val command = pending.command as OutboxCommand.Update
            assertTrue(occurrence in command.event.exceptionDates)
            val updatedData = codec.updateResource(resource.calendarData, command.event)
            assertTrue(updatedData.contains("X-KEEP-ME:vendor-value"))
            assertTrue(updatedData.contains("RRULE:FREQ=WEEKLY;COUNT=4"))
            val remaining = codec.decode(updatedData, calendar.id)
            assertTrue(remaining.single().exceptionDates.contains(occurrence))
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
