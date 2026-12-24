package de.cresol.calendula.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class RecurrenceRuleEditingTest {
    private fun master(
        schedule: EventSchedule,
        rule: String,
    ) = CalendarEvent(
        uid = "series@example.test",
        calendarId = "calendar",
        title = "Standup",
        schedule = schedule,
        recurrenceRule = rule,
    )

    @Test
    fun `truncation keeps other rule parts and matches dtstart value types`() {
        val zoned =
            master(
                EventSchedule.Timed(
                    ZonedDateTime.of(2026, 11, 2, 9, 0, 0, 0, ZoneId.of("Europe/Berlin")),
                    ZonedDateTime.of(2026, 11, 2, 9, 30, 0, 0, ZoneId.of("Europe/Berlin")),
                ),
                "FREQ=WEEKLY;INTERVAL=2;BYDAY=MO;COUNT=8",
            )
        val cutoff =
            EventDateTime.Zoned(
                ZonedDateTime.of(2026, 11, 9, 9, 0, 0, 0, ZoneId.of("Europe/Berlin")),
            )

        assertEquals(
            "FREQ=WEEKLY;INTERVAL=2;BYDAY=MO;UNTIL=20261109T075959Z",
            RecurrenceRuleEditing.truncateBefore(zoned, cutoff),
        )

        val allDay =
            master(
                EventSchedule.AllDay(LocalDate.parse("2026-11-02"), LocalDate.parse("2026-11-03")),
                "FREQ=DAILY;COUNT=10",
            )
        assertEquals(
            "FREQ=DAILY;UNTIL=20261108",
            RecurrenceRuleEditing.truncateBefore(
                allDay,
                EventDateTime.Date(LocalDate.parse("2026-11-09")),
            ),
        )

        val floating =
            master(
                EventSchedule.Floating(
                    LocalDateTime.parse("2026-11-02T09:00:00"),
                    LocalDateTime.parse("2026-11-02T09:30:00"),
                ),
                "FREQ=DAILY",
            )
        assertEquals(
            "FREQ=DAILY;UNTIL=20261109T085959",
            RecurrenceRuleEditing.truncateBefore(
                floating,
                EventDateTime.Floating(LocalDateTime.parse("2026-11-09T09:00:00")),
            ),
        )
    }

    @Test
    fun `rule matching recognises generated occurrences and rejects excluded ones`() {
        val series =
            master(
                EventSchedule.Timed(
                    ZonedDateTime.parse("2026-11-02T09:00:00Z"),
                    ZonedDateTime.parse("2026-11-02T09:30:00Z"),
                ),
                "FREQ=WEEKLY;COUNT=4",
            )

        assertTrue(
            RecurrenceRuleEditing.matchesRule(
                series,
                EventDateTime.Zoned(ZonedDateTime.parse("2026-11-09T09:00:00Z")),
            ),
        )
        assertFalse(
            RecurrenceRuleEditing.matchesRule(
                series,
                EventDateTime.Zoned(ZonedDateTime.parse("2026-11-10T09:00:00Z")),
            ),
        )
        assertFalse(
            RecurrenceRuleEditing.matchesRule(
                series,
                EventDateTime.Zoned(ZonedDateTime.parse("2026-12-07T09:00:00Z")),
            ),
        )
    }
}
