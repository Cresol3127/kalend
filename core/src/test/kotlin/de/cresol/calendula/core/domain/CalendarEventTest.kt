package de.cresol.calendula.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class CalendarEventTest {
    @Test
    fun `all-day events use an exclusive end and preserve duration`() {
        val event =
            EventSchedule.AllDay(
                startDate = LocalDate.parse("2026-11-17"),
                endDateExclusive = LocalDate.parse("2026-11-20"),
            )

        assertEquals(3, event.numberOfDays)
    }

    @Test
    fun `all-day event rejects zero-length intervals`() {
        val date = LocalDate.parse("2026-11-17")

        assertThrows<IllegalArgumentException> {
            EventSchedule.AllDay(date, date)
        }
    }

    @Test
    fun `timed schedule retains timezone across daylight saving transition`() {
        val zone = ZoneId.of("Europe/Berlin")
        val start = ZonedDateTime.of(2026, 3, 29, 1, 30, 0, 0, zone)
        val end = ZonedDateTime.of(2026, 3, 29, 3, 30, 0, 0, zone)
        val schedule = EventSchedule.Timed(start, end)

        assertEquals(zone, schedule.start.zone)
        assertEquals(
            1,
            java.time.Duration
                .between(schedule.start, schedule.end)
                .toHours(),
        )
    }

    @Test
    fun `timed schedule rejects non-positive duration`() {
        val instant = ZonedDateTime.parse("2026-11-17T10:00:00+01:00[Europe/Berlin]")

        assertThrows<IllegalArgumentException> {
            EventSchedule.Timed(instant, instant)
        }
    }

    @Test
    fun `edit snapshot detects ETag changes`() {
        val event =
            CalendarEvent(
                uid = "event-1",
                calendarId = "personal",
                title = "Review",
                schedule =
                    EventSchedule.AllDay(
                        LocalDate.parse("2026-11-17"),
                        LocalDate.parse("2026-11-18"),
                    ),
                etag = "\"v1\"",
            )
        val snapshot = EventEditSnapshot.from(event)

        assertTrue(snapshot.matchesCurrent(event))
        assertFalse(snapshot.matchesCurrent(event.copy(etag = "\"v2\"")))
        assertFalse(snapshot.matchesCurrent(event.copy(description = "changed")))
        assertFalse(snapshot.matchesCurrent(event.copy(location = "changed")))
    }

    @Test
    fun `event title may be empty`() {
        // Untitled events are legal: the desktop UI shows "(No title)" and
        // iCalendar treats SUMMARY as optional.
        val event =
            CalendarEvent(
                uid = "event-1",
                calendarId = "personal",
                title = "",
                schedule =
                    EventSchedule.AllDay(
                        LocalDate.parse("2026-11-17"),
                        LocalDate.parse("2026-11-18"),
                    ),
            )
        assertEquals("", event.title)
    }
}
