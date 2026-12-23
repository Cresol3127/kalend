package de.cresol.calendula

import de.cresol.calendula.core.caldav.CalDavCalendar
import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventSchedule
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Path
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderDeliveryTest {
    @Test
    fun `reminder state file follows absolute XDG state home`() {
        val path =
            reminderStateFile(
                environment = mapOf("XDG_STATE_HOME" to "/tmp/xdg-state"),
                userHome = "/home/user",
            )
        assertEquals(Path.of("/tmp/xdg-state/calendula-desktop/reminders.bin"), path)

        val relative =
            reminderStateFile(
                environment = mapOf("XDG_STATE_HOME" to "relative/state"),
                userHome = "/home/user",
            )
        assertEquals(Path.of("/home/user/.local/state/calendula-desktop/reminders.bin"), relative)

        val fallback = reminderStateFile(environment = emptyMap(), userHome = "/home/user")
        assertEquals(Path.of("/home/user/.local/state/calendula-desktop/reminders.bin"), fallback)
    }

    @Test
    fun `demo mode produces no reminder occurrences`() {
        val snapshot =
            CalendarSessionSnapshot(
                calendars = emptyList(),
                events = emptyList(),
                writableCalendarId = null,
                pendingCreateIds = emptySet(),
            )
        assertTrue(reminderEntries(snapshot, LocalDate.of(2026, 12, 22)).isEmpty())
        assertTrue(reminderEntries(null, LocalDate.of(2026, 12, 22)).isEmpty())
    }

    @Test
    fun `recurring event with fourteen day reminder expands occurrence due two weeks out`() {
        val today = LocalDate.of(2026, 12, 22)
        val calendar =
            CalDavCalendar(
                href = "https://example.test/calendars/work/".toHttpUrl(),
                displayName = "Work",
                description = null,
            )
        val start = ZonedDateTime.of(today, LocalTime.of(9, 0), ZoneId.of("UTC"))
        val event =
            CalendarEvent(
                uid = "daily-standup@test",
                calendarId = calendar.id,
                title = "Daily standup",
                schedule = EventSchedule.Timed(start, start.plusMinutes(30)),
                recurrenceRule = "FREQ=DAILY",
                reminderMinutes = listOf(14 * 24 * 60),
            )
        val snapshot =
            CalendarSessionSnapshot(
                calendars = listOf(calendar),
                events = listOf(event),
                writableCalendarId = calendar.id,
                pendingCreateIds = emptySet(),
            )

        val entries = reminderEntries(snapshot, today)

        assertTrue(
            entries.any { it.title == "Daily standup" && it.date == today.plusDays(14) },
            "Expected the occurrence two weeks out to be expanded for its 14-day reminder",
        )
        assertFalse(entries.any { it.date == today.plusDays(24) })
    }
}
