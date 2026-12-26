package de.cresol.calendula

import androidx.compose.ui.unit.dp
import de.cresol.calendula.core.contacts.SpecialDateType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale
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
                    headingFontStamp = 3,
                    bodyFontStamp = 7,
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
                    timelineScale = TimelineScale.Comfortable,
                    timelineHours = TimelineHours(enabled = true, startHour = 8, endHour = 20),
                    showHourGrid = true,
                    multiDayViewDays = 5,
                    harmoniseCalendarColors = true,
                    autofocusEventTitle = false,
                    defaultFormFields = setOf(MoreFieldKind.TIME_ZONE, MoreFieldKind.RECURRENCE),
                    toolbarToday = true,
                    agendaRangeBar = false,
                    showLocation = false,
                    showDescription = false,
                    defaultReminder = listOf(0, 30),
                    remindersEnabled = false,
                    defaultAllDayReminder = listOf(0, 1_440, 10_080),
                    allDayReminderTimeMinutes = 510,
                    snoozeMinutes = 15,
                    perCalendarReminderOverride =
                        mapOf(
                            "work" to listOf(10, 30),
                            "quiet/calendar + = ö" to emptyList(),
                        ),
                    perCalendarAllDayReminderOverride =
                        mapOf(
                            "family" to listOf(1_440, 2_880),
                            "birthdays" to emptyList(),
                        ),
                    agendaRange = AgendaRange.Custom(14),
                    autoSyncInterval = AutoSyncInterval.MANUAL,
                    monthDayPanelWidthDp = 410f,
                    autoBackupEnabled = true,
                    autoBackupFolder = "/home/cresol/Backups",
                    autoBackupIntervalMinutes = 360L,
                    autoBackupLastRunMillis = 1_700_000_000_000L,
                    autoBackupLastSuccess = true,
                    autoBackupConsecutiveFailures = 2,
                    specialDatesEnabled = true,
                    specialDatesTypes = setOf(SpecialDateType.Birthday, SpecialDateType.Custom),
                    specialDatesCalendarIds =
                        mapOf(
                            SpecialDateType.Birthday to "https://calendula.local/local-calendars/b/",
                            SpecialDateType.Custom to "id with = and ö",
                        ),
                    specialDatesTitleTemplates =
                        mapOf(SpecialDateType.Birthday to "{name} ({year}) – {age}"),
                    specialDatesShowYear = false,
                    specialDatesVcardPaths =
                        listOf("/home/cresol/Contacts/friends.vcf", "/tmp/work contacts.vcf"),
                    specialDatesLastRunMillis = 1_700_000_100_000L,
                    specialDatesLastStatus = "ok",
                )

            store.save(expected)

            assertEquals(expected, store.load())
        } finally {
            node.removeNode()
            node.flush()
        }
    }

    @Test
    fun `every month view style round trips through preferences`() {
        val node = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            val store = DesktopPreferencesStore(node)
            MonthViewStyle.entries.forEach { style ->
                store.save(CalendulaPreferences(monthViewStyle = style))
                assertEquals(style, store.load().monthViewStyle)
            }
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
    fun `timeline scale and visible hours round trip`() {
        val node = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            val store = DesktopPreferencesStore(node)
            val scales =
                listOf(
                    TimelineScale.FitDay,
                    TimelineScale.Compact,
                    TimelineScale.Regular,
                    TimelineScale.Comfortable,
                    TimelineScale.Custom(73.5f.dp),
                    TimelineScale.FitHours(8, 19),
                )
            scales.forEach { scale ->
                store.save(CalendulaPreferences(timelineScale = scale))
                assertEquals(scale, store.load().timelineScale)
            }
            val hours = TimelineHours(enabled = true, startHour = 6, endHour = 21)
            store.save(CalendulaPreferences(timelineHours = hours))
            assertEquals(hours, store.load().timelineHours)
        } finally {
            node.removeNode()
            node.flush()
        }
    }

    @Test
    fun `legacy uppercase timeline scale names still load`() {
        val node = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            node.put("timeline-scale", "COMFORTABLE")
            assertEquals(TimelineScale.Comfortable, DesktopPreferencesStore(node).load().timelineScale)
            node.put("timeline-scale", "UNKNOWN")
            assertEquals(TimelineScale.Regular, DesktopPreferencesStore(node).load().timelineScale)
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

        val mondayWeek = weekDates(thursday, DayOfWeek.MONDAY, Locale.US)
        assertEquals(LocalDate.of(2026, 11, 23), mondayWeek.first())
        assertEquals(LocalDate.of(2026, 11, 29), mondayWeek.last())

        val sundayWeek = weekDates(thursday, DayOfWeek.SUNDAY, Locale.US)
        assertEquals(LocalDate.of(2026, 11, 22), sundayWeek.first())
        assertEquals(LocalDate.of(2026, 11, 28), sundayWeek.last())
    }

    @Test
    fun `badge shows the ISO week of the displayed start even across New Year`() {
        val date = LocalDate.of(2027, 2, 10)
        assertEquals(5, weekDates(date, DayOfWeek.SUNDAY, Locale.US).first().weekBadgeNumber())
        assertEquals(6, weekDates(date, DayOfWeek.MONDAY, Locale.US).first().weekBadgeNumber())
        assertEquals(53, LocalDate.of(2027, 1, 3).weekBadgeNumber())
    }

    @Test
    fun `clock formatting supports 12 and 24 hour`() {
        assertEquals("13:05", formatClockTime(java.time.LocalTime.of(13, 5), true, Locale.US))
        assertEquals("1:05 PM", formatClockTime(java.time.LocalTime.of(13, 5), false, Locale.US))
        assertEquals("00:00", formatClockHour(0, true, Locale.US))
        assertEquals("1 PM", formatClockHour(13, false, Locale.US))
        assertEquals(
            "9:30 – 10:30 AM",
            formatMinuteOfDayRange(9 * 60 + 30, 10 * 60 + 30, false, Locale.US),
        )
        assertEquals(
            "09:30 – 10:30",
            formatMinuteOfDayRange(9 * 60 + 30, 10 * 60 + 30, true, Locale.US),
        )
    }

    @Test
    fun `preference helpers resolve system fallbacks`() {
        val preferences =
            CalendulaPreferences(
                weekStart = WeekStartOption.SYSTEM,
                timeFormat = TimeFormatOption.SYSTEM,
            )

        assertTrue(preferences.use24HourFormat(Locale.GERMANY))
        assertFalse(preferences.use24HourFormat(Locale.US))
        assertTrue(
            CalendulaPreferences(timeFormat = TimeFormatOption.TWENTY_FOUR_HOUR)
                .use24HourFormat(Locale.US),
        )
        assertFalse(
            CalendulaPreferences(timeFormat = TimeFormatOption.TWELVE_HOUR)
                .use24HourFormat(Locale.GERMANY),
        )
        assertEquals(
            WeekStartOption.MONDAY.dayOfWeek,
            CalendulaPreferences(weekStart = WeekStartOption.MONDAY).weekStartDay(Locale.US),
        )
    }

    @Test
    fun `notification settings default to Android behavior`() {
        val node = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            val loaded = DesktopPreferencesStore(node).load()

            assertEquals(CalendulaPreferences(), loaded)
            assertEquals(emptyList<Int>(), loaded.defaultReminder)
            assertTrue(loaded.remindersEnabled)
            assertEquals(emptyList<Int>(), loaded.defaultAllDayReminder)
            assertEquals(540, loaded.allDayReminderTimeMinutes)
            assertEquals(10, loaded.snoozeMinutes)
            assertTrue(loaded.perCalendarReminderOverride.isEmpty())
            assertTrue(loaded.perCalendarAllDayReminderOverride.isEmpty())
        } finally {
            node.removeNode()
            node.flush()
        }
    }

    @Test
    fun `legacy reminder pref is retained and old quickshell pref is ignored`() {
        val node = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            node.put("default-reminder-minutes", "45")
            node.put("notify-quickshell", "false")
            val store = DesktopPreferencesStore(node)

            val loaded = store.load()

            assertEquals(CalendulaPreferences(defaultReminder = listOf(45)), loaded)
            node.remove("notify-quickshell")
            store.save(loaded)
            assertEquals(null, node.get("notify-quickshell", null))
        } finally {
            node.removeNode()
            node.flush()
        }
    }

    @Test
    fun `notification settings normalize corrupt and out of range values`() {
        val node = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            node.put("reminders-enabled", "not-a-boolean")
            node.put("default-reminder-minutes", "garbage")
            node.put("default-all-day-reminder-minutes", "-30")
            node.put("all-day-reminder-time-minutes", "5000")
            node.put("snooze-minutes", "0")
            val store = DesktopPreferencesStore(node)

            val loaded = store.load()

            assertTrue(loaded.remindersEnabled)
            assertEquals(emptyList<Int>(), loaded.defaultReminder)
            assertEquals(emptyList<Int>(), loaded.defaultAllDayReminder)
            assertEquals(1_439, loaded.allDayReminderTimeMinutes)
            assertEquals(1, loaded.snoozeMinutes)

            node.put("reminders-enabled", "false")
            node.put("default-reminder-minutes", "-1")
            node.put("default-all-day-reminder-minutes", "60")
            node.put("all-day-reminder-time-minutes", "-5")
            val reloaded = store.load()

            assertFalse(reloaded.remindersEnabled)
            assertEquals(emptyList<Int>(), reloaded.defaultReminder)
            assertEquals(listOf(60), reloaded.defaultAllDayReminder)
            assertEquals(0, reloaded.allDayReminderTimeMinutes)
        } finally {
            node.removeNode()
            node.flush()
        }
    }

    @Test
    fun `saving notification settings normalizes lists and clamps values`() {
        val node = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            val store = DesktopPreferencesStore(node)
            store.save(
                CalendulaPreferences(
                    defaultReminder = listOf(30, 10, 30, -5),
                    defaultAllDayReminder = listOf(-20),
                    allDayReminderTimeMinutes = -5,
                    snoozeMinutes = -5,
                    perCalendarReminderOverride =
                        mapOf("ok" to listOf(30, 10, -2, 30), "bad" to listOf(-1), " " to listOf(10)),
                    perCalendarAllDayReminderOverride = mapOf("none" to emptyList()),
                ),
            )

            val loaded = store.load()

            assertEquals(listOf(10, 30), loaded.defaultReminder)
            assertEquals(emptyList<Int>(), loaded.defaultAllDayReminder)
            assertEquals(0, loaded.allDayReminderTimeMinutes)
            assertEquals(1, loaded.snoozeMinutes)
            assertEquals(
                mapOf("ok" to listOf(10, 30), "bad" to emptyList()),
                loaded.perCalendarReminderOverride,
            )
            assertEquals(
                mapOf("none" to emptyList<Int>()),
                loaded.perCalendarAllDayReminderOverride,
            )
        } finally {
            node.removeNode()
            node.flush()
        }
    }

    @Test
    fun `legacy scalar and multiple reminder lists migrate and normalize`() {
        val node = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            node.putInt("default-reminder-minutes", -1)
            node.put("default-all-day-reminder-minutes", "2880,1440,2880,-5,abc,0")
            val store = DesktopPreferencesStore(node)

            val loaded = store.load()

            assertEquals(emptyList<Int>(), loaded.defaultReminder)
            assertEquals(listOf(0, 1_440, 2_880), loaded.defaultAllDayReminder)

            store.save(loaded)
            assertEquals("none", node.get("default-reminder-minutes", null))
            assertEquals("0,1440,2880", node.get("default-all-day-reminder-minutes", null))
        } finally {
            node.removeNode()
            node.flush()
        }
    }

    @Test
    fun `corrupt per calendar reminder overrides drop only invalid entries`() {
        val node = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            node.put(
                "per-calendar-reminder-override",
                listOf(
                    "alice=none",
                    "bob=15",
                    "charlie=soon",
                    "dave=-5",
                    "eve=",
                    "=10",
                    "no-separator",
                    "%ZZ=20",
                    "team%2Fspace+%2B+%3D+%C3%B6=NONE",
                    "multi=30,10,30,-5,abc,0",
                ).joinToString("\n"),
            )
            node.put(
                "per-calendar-all-day-reminder-override",
                "old=1440;new=2880,1440,1440;cleared=none;junk=abc",
            )

            val loaded = DesktopPreferencesStore(node).load()

            assertEquals(
                mapOf(
                    "alice" to emptyList<Int>(),
                    "bob" to listOf(15),
                    "team/space + = ö" to emptyList<Int>(),
                    "multi" to listOf(0, 10, 30),
                ),
                loaded.perCalendarReminderOverride,
            )
            assertEquals(
                mapOf(
                    "old" to listOf(1_440),
                    "new" to listOf(1_440, 2_880),
                    "cleared" to emptyList<Int>(),
                ),
                loaded.perCalendarAllDayReminderOverride,
            )
        } finally {
            node.removeNode()
            node.flush()
        }
    }

    @Test
    fun `removing per calendar reminder overrides persists removal and keeps explicit none`() {
        val node = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            val store = DesktopPreferencesStore(node)
            val initial =
                CalendulaPreferences(
                    perCalendarReminderOverride =
                        mapOf("work" to listOf(15), "none-cal" to emptyList()),
                    perCalendarAllDayReminderOverride =
                        mapOf("family" to listOf(2_880), "birthdays" to emptyList()),
                )
            store.save(initial)
            assertEquals(initial, store.load())

            store.save(
                initial.copy(
                    perCalendarReminderOverride = mapOf("none-cal" to emptyList()),
                    perCalendarAllDayReminderOverride = emptyMap(),
                ),
            )
            val afterRemoval = store.load()
            assertEquals(
                mapOf("none-cal" to emptyList<Int>()),
                afterRemoval.perCalendarReminderOverride,
            )
            assertTrue(afterRemoval.perCalendarAllDayReminderOverride.isEmpty())
            assertEquals(null, node.get("per-calendar-all-day-reminder-override", null))

            store.save(
                initial.copy(
                    perCalendarReminderOverride = emptyMap(),
                    perCalendarAllDayReminderOverride = emptyMap(),
                ),
            )
            assertEquals(null, node.get("per-calendar-reminder-override", null))
            assertEquals(null, node.get("per-calendar-all-day-reminder-override", null))
        } finally {
            node.removeNode()
            node.flush()
        }
    }

    @Test
    fun `reminder resolution distinguishes inherit none and values per event kind`() {
        val preferences =
            CalendulaPreferences(
                defaultReminder = listOf(30),
                defaultAllDayReminder = listOf(1_440),
                allDayReminderTimeMinutes = 540,
                perCalendarReminderOverride =
                    mapOf("work" to listOf(15), "muted" to emptyList()),
                perCalendarAllDayReminderOverride =
                    mapOf("work" to listOf(2_880), "muted" to emptyList()),
            )

        assertEquals(listOf(15), preferences.reminderFor("work", allDay = false))
        assertEquals(emptyList<Int>(), preferences.reminderFor("muted", allDay = false))
        assertEquals(listOf(30), preferences.reminderFor("personal", allDay = false))
        assertEquals(listOf(30), preferences.reminderFor("", allDay = false))
        assertEquals(listOf(30), preferences.reminderFor("primary", allDay = false))

        // All-day values stay day-scale lead minutes; firing time is separate.
        assertEquals(listOf(2_880), preferences.reminderFor("work", allDay = true))
        assertEquals(emptyList<Int>(), preferences.reminderFor("muted", allDay = true))
        assertEquals(listOf(1_440), preferences.reminderFor("personal", allDay = true))
        assertEquals(listOf(1_440), preferences.reminderFor("", allDay = true))

        val timedOnly =
            CalendulaPreferences(
                defaultReminder = listOf(10),
                defaultAllDayReminder = emptyList(),
                perCalendarReminderOverride = mapOf("work" to listOf(5)),
            )
        assertEquals(listOf(5), timedOnly.reminderFor("work", allDay = false))
        assertEquals(listOf(10), timedOnly.reminderFor("other", allDay = false))
        assertEquals(emptyList<Int>(), timedOnly.reminderFor("work", allDay = true))

        val allDayOnly =
            CalendulaPreferences(
                defaultReminder = emptyList(),
                defaultAllDayReminder = listOf(0),
                perCalendarAllDayReminderOverride = mapOf("work" to listOf(1_440)),
            )
        assertEquals(emptyList<Int>(), allDayOnly.reminderFor("work", allDay = false))
        assertEquals(listOf(1_440), allDayOnly.reminderFor("work", allDay = true))
        assertEquals(listOf(0), allDayOnly.reminderFor("other", allDay = true))

        assertEquals(emptyList<Int>(), CalendulaPreferences().reminderFor("anything", allDay = false))
        assertEquals(emptyList<Int>(), CalendulaPreferences().reminderFor("anything", allDay = true))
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
