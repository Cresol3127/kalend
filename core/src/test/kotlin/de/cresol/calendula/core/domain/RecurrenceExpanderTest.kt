package de.cresol.calendula.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class RecurrenceExpanderTest {
    @Test
    fun `weekly recurrence expands within window while honoring exdates and recurrence-id overrides`() {
        val zone = ZoneId.of("Europe/Berlin")
        val master =
            CalendarEvent(
                uid = "standup@example.test",
                calendarId = "cal",
                title = "Team standup",
                schedule =
                    EventSchedule.Timed(
                        ZonedDateTime.of(2026, 11, 2, 9, 0, 0, 0, zone),
                        ZonedDateTime.of(2026, 11, 2, 9, 30, 0, 0, zone),
                    ),
                recurrenceRule = "FREQ=WEEKLY;COUNT=4",
                exceptionDates = listOf(EventDateTime.Zoned(ZonedDateTime.of(2026, 11, 9, 9, 0, 0, 0, zone))),
            )
        val movedThird =
            CalendarEvent(
                uid = "standup@example.test",
                calendarId = "cal",
                title = "Team standup (moved)",
                schedule =
                    EventSchedule.Timed(
                        ZonedDateTime.of(2026, 11, 17, 10, 0, 0, 0, zone),
                        ZonedDateTime.of(2026, 11, 17, 10, 30, 0, 0, zone),
                    ),
                recurrenceId = EventDateTime.Zoned(ZonedDateTime.of(2026, 11, 16, 9, 0, 0, 0, zone)),
            )

        val expanded =
            RecurrenceExpander.expandOccurrences(
                events = listOf(master, movedThird),
                windowStart = LocalDate.of(2026, 11, 1),
                windowEnd = LocalDate.of(2026, 11, 30),
            )

        assertEquals(3, expanded.size)
        val dates =
            expanded.map {
                (it.schedule as EventSchedule.Timed).start.toLocalDate() to it.master.title
            }
        assertEquals(
            setOf(
                LocalDate.of(2026, 11, 2) to "Team standup",
                LocalDate.of(2026, 11, 17) to "Team standup (moved)",
                LocalDate.of(2026, 11, 23) to "Team standup",
            ),
            dates.toSet(),
        )
    }

    @Test
    fun `yearly all-day recurrence shifts across year boundary within window`() {
        val birthday =
            CalendarEvent(
                uid = "bday@example.test",
                calendarId = "cal",
                title = "Annual milestone",
                schedule = EventSchedule.AllDay(LocalDate.of(2025, 11, 25), LocalDate.of(2025, 11, 26)),
                recurrenceRule = "FREQ=YEARLY",
            )

        val expanded =
            RecurrenceExpander.expandOccurrences(
                events = listOf(birthday),
                windowStart = LocalDate.of(2026, 11, 1),
                windowEnd = LocalDate.of(2026, 12, 31),
            )

        assertEquals(1, expanded.size)
        assertEquals(
            EventSchedule.AllDay(LocalDate.of(2026, 11, 25), LocalDate.of(2026, 11, 26)),
            expanded.single().schedule,
        )
    }

    @Test
    fun `occurrence cap applies within the requested window rather than from series start`() {
        val dailySince2000 =
            CalendarEvent(
                uid = "daily@example.test",
                calendarId = "cal",
                title = "Daily check-in",
                schedule = EventSchedule.AllDay(LocalDate.of(2000, 1, 1), LocalDate.of(2000, 1, 2)),
                recurrenceRule = "FREQ=DAILY",
            )

        val expanded =
            RecurrenceExpander.expandOccurrences(
                events = listOf(dailySince2000),
                windowStart = LocalDate.of(2026, 11, 1),
                windowEnd = LocalDate.of(2026, 11, 30),
                maxOccurrencesPerEvent = 5,
            )

        assertEquals(5, expanded.size)
        assertEquals(LocalDate.of(2026, 11, 1), (expanded.first().schedule as EventSchedule.AllDay).startDate)
        assertEquals(LocalDate.of(2026, 11, 5), (expanded.last().schedule as EventSchedule.AllDay).startDate)
    }
}
