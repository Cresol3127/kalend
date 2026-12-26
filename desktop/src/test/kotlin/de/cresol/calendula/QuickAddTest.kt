package de.cresol.calendula

import androidx.compose.ui.graphics.toArgb
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import java.util.UUID
import java.util.prefs.Preferences

class QuickAddTest {
    private val calendars =
        listOf(
            CalendarItem("home", "Home", CalendulaCalendarPalette.Green, "Local", isLocal = true),
            CalendarItem("work", "Work", CalendulaCalendarPalette.Blue, "Radicale"),
            CalendarItem(
                "readonly",
                "Holidays",
                CalendulaCalendarPalette.Red,
                "Radicale",
                mutable = false,
            ),
        )

    private val draft =
        EventEditorDraft(
            title = "",
            startDate = "2026-12-28",
            endDate = "2026-12-28",
            startTime = "09:00",
            endTime = "10:00",
            isAllDay = false,
            calendarId = "home",
            location = "",
            description = "",
            timeKind = EventTimeKind.ZONED,
            timeZoneId = "UTC",
        )

    @Test
    fun `targets hold only writable calendars and fall back to unnamed label`() {
        val targets =
            (calendars + CalendarItem("blank", "  ", CalendulaCalendarPalette.Orange, "Radicale"))
                .quickAddTargets()
        assertEquals(listOf("home", "work", "blank"), targets.map { it.calendarId })
        assertEquals("Unnamed calendar", targets.last().name)
        assertEquals(calendars[1].color.toArgb(), targets[1].colorArgb)
    }

    @Test
    fun `typed quick event reads title day range and calendar`() {
        val targets = calendars.quickAddTargets()
        val today = LocalDate.of(2026, 12, 28)
        val parse =
            parseQuickEvent(
                input = "Standup @tomorrow@14:00-15:30 +Work",
                targets = targets,
                today = today,
                now = LocalTime.of(8, 0),
                weekStart = DayOfWeek.MONDAY,
                locale = Locale.US,
            )
        val event = parse.toQuickEvent(today)
        assertEquals("Standup", event.title)
        assertEquals(LocalDate.of(2026, 12, 29), event.date)
        assertEquals(LocalTime.of(14, 0), event.start)
        assertEquals(LocalTime.of(15, 30), event.end)
        assertEquals("work", event.calendarId)
    }

    @Test
    fun `quick parsing defaults to selected date and locale short dates`() {
        val targets = calendars.quickAddTargets()
        val today = LocalDate.of(2026, 12, 28)
        val plain =
            parseQuickEvent(
                input = "Dentist",
                targets = targets,
                today = today,
                now = LocalTime.NOON,
                weekStart = DayOfWeek.MONDAY,
                locale = Locale.US,
            ).toQuickEvent(LocalDate.of(2026, 12, 30))
        assertEquals(LocalDate.of(2026, 12, 30), plain.date)
        assertNull(plain.start)
        assertNull(plain.calendarId)

        val usDate =
            parseQuickEvent(
                input = "Trip @12/31 +Home",
                targets = targets,
                today = today,
                now = LocalTime.NOON,
                weekStart = DayOfWeek.MONDAY,
                locale = Locale.US,
            ).toQuickEvent(today)
        assertEquals(LocalDate.of(2026, 12, 31), usDate.date)
        assertEquals("home", usDate.calendarId)
        assertNull(usDate.start)
    }

    @Test
    fun `applying quick event sets times and wraps overnight end`() {
        val preferences =
            CalendulaPreferences(
                perCalendarEventDuration = mapOf("home" to 60, "work" to 90),
            )
        val timed =
            draft.withQuickEvent(
                QuickEvent(
                    title = "Deploy",
                    date = LocalDate.of(2027, 1, 4),
                    start = LocalTime.of(14, 0),
                    end = LocalTime.of(15, 0),
                    calendarId = "work",
                ),
                preferences,
                calendars,
            )
        assertEquals("Deploy", timed.title)
        assertEquals("work", timed.calendarId)
        assertEquals("2027-01-04", timed.startDate)
        assertEquals("2027-01-04", timed.endDate)
        assertEquals("14:00", timed.startTime)
        assertEquals("15:00", timed.endTime)
        assertFalse(timed.isAllDay)

        val overnight =
            draft.withQuickEvent(
                QuickEvent(
                    title = "Night shift",
                    date = LocalDate.of(2027, 1, 4),
                    start = LocalTime.of(23, 0),
                    end = LocalTime.of(1, 0),
                ),
                preferences,
                calendars,
            )
        assertEquals("2027-01-04", overnight.startDate)
        assertEquals("2027-01-05", overnight.endDate)
        assertEquals("23:00", overnight.startTime)
        assertEquals("01:00", overnight.endTime)
        assertEquals("home", overnight.calendarId)
    }

    @Test
    fun `quick event without time keeps default schedule and updates duration`() {
        val preferences =
            CalendulaPreferences(
                perCalendarEventDuration = mapOf("work" to 90),
            )
        val allDay = draft.copy(isAllDay = true)
        val changed =
            draft.withQuickEvent(
                QuickEvent("Plan", LocalDate.of(2027, 2, 1), calendarId = "work"),
                preferences,
                calendars,
            )
        assertEquals("Plan", changed.title)
        assertEquals("work", changed.calendarId)
        assertEquals("2027-02-01", changed.startDate)
        assertEquals("2027-02-01", changed.endDate)
        assertEquals("09:00", changed.startTime)
        assertEquals("10:30", changed.endTime)
        assertFalse(changed.isAllDay)

        val preservedAllDay =
            allDay.withQuickEvent(
                QuickEvent("Holiday", LocalDate.of(2027, 2, 1)),
                preferences,
                calendars,
            )
        assertTrue(preservedAllDay.isAllDay)
        assertEquals("2027-02-01", preservedAllDay.startDate)
    }

    @Test
    fun `unknown or read-only calendar falls back to the draft calendar`() {
        val changed =
            draft.withQuickEvent(
                QuickEvent("Call", LocalDate.of(2027, 1, 4), calendarId = "readonly"),
                CalendulaPreferences(),
                calendars,
            )
        assertEquals("home", changed.calendarId)
    }

    @Test
    fun `quick add bar preference round trips`() {
        val node = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            val store = DesktopPreferencesStore(node)
            assertFalse(store.load().quickAddBar)
            store.save(CalendulaPreferences(quickAddBar = true))
            assertTrue(store.load().quickAddBar)
        } finally {
            node.removeNode()
            node.flush()
        }
    }
}
