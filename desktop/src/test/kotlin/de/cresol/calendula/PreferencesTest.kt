package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID
import java.util.prefs.Preferences

class PreferencesTest {
    @Test
    fun `desktop preferences round trip`() {
        val node = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            val store = DesktopPreferencesStore(node)
            val expected =
                CalendulaPreferences(
                    appearanceMode = AppearanceMode.DARK,
                    followGtkPalette = false,
                    headingFont = AppFont.LORA,
                    bodyFont = AppFont.ATKINSON,
                    defaultView = CalendarView.MULTI_DAY,
                    weekStart = WeekStartOption.MONDAY,
                    timeFormat = TimeFormatOption.TWENTY_FOUR_HOUR,
                    dragToReschedule = false,
                    defaultEventDurationMinutes = 90,
                    perCalendarEventDuration = mapOf("work" to 480, "team/space + = ö" to 15),
                    defaultCalendarId = "work",
                    hiddenMonthCalendarIds = setOf("birthdays", "shared/calendar"),
                    monthViewStyle = MonthViewStyle.PAGES,
                    showWeekNumbers = true,
                    showMonthStartTimes = false,
                    dimCompletedEvents = true,
                    tapOpensEditor = true,
                    pastEventDisplay = PastEventDisplay.DIM,
                    timelineScale = TimelineScale.COMFORTABLE,
                    showHourGrid = true,
                    multiDayViewDays = 5,
                    harmoniseCalendarColors = true,
                    autofocusEventTitle = false,
                    defaultFormFields = setOf(MoreFieldKind.TIME_ZONE, MoreFieldKind.RECURRENCE),
                    toolbarToday = true,
                    agendaRangeBar = false,
                    showLocation = false,
                    showDescription = false,
                    defaultReminder = 0,
                    agendaRange = AgendaRange.Custom(14),
                    autoSyncInterval = AutoSyncInterval.MANUAL,
                    notifyQuickshell = false,
                    monthDayPanelWidthDp = 410f,
                    autoBackupEnabled = true,
                    autoBackupFolder = "/home/cresol/Backups",
                    autoBackupIntervalMinutes = 360L,
                    autoBackupLastRunMillis = 1_700_000_000_000L,
                    autoBackupLastSuccess = true,
                    autoBackupConsecutiveFailures = 2,
                )

            store.save(expected)

            assertEquals(expected, store.load())
        } finally {
            node.removeNode()
            node.flush()
        }
    }

    @Test
    fun `invalid view preferences are safely normalized`() {
        val node = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            node.putInt("multi-day-view-days", 99)
            node.put("past-event-display", "NOT_A_MODE")
            node.put("default-form-fields", "TIME_ZONE,INVALID,RECURRENCE")

            val loaded = DesktopPreferencesStore(node).load()

            assertEquals(7, loaded.multiDayViewDays)
            assertEquals(PastEventDisplay.SHOW, loaded.pastEventDisplay)
            assertEquals(
                setOf(MoreFieldKind.TIME_ZONE, MoreFieldKind.RECURRENCE),
                loaded.defaultFormFields,
            )
        } finally {
            node.removeNode()
            node.flush()
        }
    }

    @Test
    fun `desktop preferences fall back to defaults`() {
        val node = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            val loaded = DesktopPreferencesStore(node).load()

            assertEquals(CalendulaPreferences(), loaded)
        } finally {
            node.removeNode()
            node.flush()
        }
    }

    @Test
    fun `week dates honor configured first day`() {
        val thursday = LocalDate.of(2026, 11, 26)

        val mondayWeek = weekDates(thursday, DayOfWeek.MONDAY)
        assertEquals(LocalDate.of(2026, 11, 23), mondayWeek.first())
        assertEquals(LocalDate.of(2026, 11, 29), mondayWeek.last())

        val sundayWeek = weekDates(thursday, DayOfWeek.SUNDAY)
        assertEquals(LocalDate.of(2026, 11, 22), sundayWeek.first())
        assertEquals(LocalDate.of(2026, 11, 28), sundayWeek.last())
    }

    @Test
    fun `badge shows the ISO week of the displayed start even across New Year`() {
        val date = LocalDate.of(2027, 2, 10)
        assertEquals(5, weekDates(date, DayOfWeek.SUNDAY).first().weekBadgeNumber())
        assertEquals(6, weekDates(date, DayOfWeek.MONDAY).first().weekBadgeNumber())
        assertEquals(53, LocalDate.of(2027, 1, 3).weekBadgeNumber())
    }

    @Test
    fun `clock formatting supports 12 and 24 hour`() {
        assertEquals("13:05", formatClockTime(java.time.LocalTime.of(13, 5), true))
        assertEquals("1:05 PM", formatClockTime(java.time.LocalTime.of(13, 5), false))
        assertEquals("00:00", formatClockHour(0, true))
        assertEquals("1 PM", formatClockHour(13, false))
        assertEquals(
            "9:30 – 10:30 AM",
            formatMinuteOfDayRange(9 * 60 + 30, 10 * 60 + 30, false),
        )
        assertEquals(
            "09:30 – 10:30",
            formatMinuteOfDayRange(9 * 60 + 30, 10 * 60 + 30, true),
        )
    }

    @Test
    fun `preference helpers resolve system fallbacks`() {
        val preferences =
            CalendulaPreferences(
                weekStart = WeekStartOption.SYSTEM,
                timeFormat = TimeFormatOption.TWENTY_FOUR_HOUR,
            )

        assertTrue(preferences.use24HourFormat())
        assertFalse(
            CalendulaPreferences(timeFormat = TimeFormatOption.TWELVE_HOUR)
                .use24HourFormat(),
        )
        assertEquals(
            WeekStartOption.MONDAY.dayOfWeek,
            CalendulaPreferences(weekStart = WeekStartOption.MONDAY).weekStartDay(),
        )
    }

    @Test
    fun `completed event checks honor timed and all day boundaries`() {
        val today = LocalDate.of(2026, 12, 6)
        val timed =
            CalendarEntry(
                id = "timed",
                title = "Timed",
                date = today,
                start = LocalTime.of(9, 0),
                end = LocalTime.of(10, 0),
                calendarId = "work",
            )
        val allDay =
            CalendarEntry(
                id = "all-day",
                title = "All day",
                date = today,
                start = LocalTime.MIDNIGHT,
                end = LocalTime.MIDNIGHT,
                calendarId = "work",
                isAllDay = true,
            )

        assertFalse(timed.hasEnded(LocalDateTime.of(today, LocalTime.of(9, 59))))
        assertTrue(timed.hasEnded(LocalDateTime.of(today, LocalTime.of(10, 0))))
        assertFalse(allDay.hasEnded(LocalDateTime.of(today, LocalTime.of(23, 59))))
        assertTrue(allDay.hasEnded(LocalDateTime.of(today.plusDays(1), LocalTime.MIDNIGHT)))
    }
}
