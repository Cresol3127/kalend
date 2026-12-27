package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SettingsBackupTest {
    @Test
    fun `settings export and import round trips preferences including auto backup options`() {
        val original =
            CalendulaPreferences(
                appearanceMode = AppearanceMode.BLACK,
                followGtkPalette = false,
                displayScale = DisplayScaleOption.SCALE_125,
                defaultView = CalendarView.MONTH,
                weekStart = WeekStartOption.MONDAY,
                timeFormat = TimeFormatOption.TWENTY_FOUR_HOUR,
                defaultEventDurationMinutes = 90,
                allowColorOnUnsupportedCalendars = true,
                showWeekNumbers = true,
                autoSyncInterval = AutoSyncInterval.FIVE_MINUTES,
                autoBackupEnabled = true,
                autoBackupIntervalMinutes = 720L,
                autoBackupAfterChanges = true,
                autoBackupCalendarIds = setOf("cal-a", "cal-b"),
                autoBackupSingleFile = false,
                autoBackupKeepCount = 10,
                defaultFormFields = setOf(MoreFieldKind.REMINDERS, MoreFieldKind.COLOR),
                quickAddBar = true,
            )

        val json = SettingsBackup.exportToJson(original)
        val restored = SettingsBackup.importFromJson(json, CalendulaPreferences())

        assertEquals(original.appearanceMode, restored.appearanceMode)
        assertEquals(original.followGtkPalette, restored.followGtkPalette)
        assertEquals(original.displayScale, restored.displayScale)
        assertEquals(original.defaultView, restored.defaultView)
        assertEquals(original.weekStart, restored.weekStart)
        assertEquals(original.timeFormat, restored.timeFormat)
        assertEquals(original.defaultEventDurationMinutes, restored.defaultEventDurationMinutes)
        assertEquals(original.allowColorOnUnsupportedCalendars, restored.allowColorOnUnsupportedCalendars)
        assertEquals(original.showWeekNumbers, restored.showWeekNumbers)
        assertEquals(original.autoSyncInterval, restored.autoSyncInterval)
        assertEquals(original.autoBackupEnabled, restored.autoBackupEnabled)
        assertEquals(original.autoBackupIntervalMinutes, restored.autoBackupIntervalMinutes)
        assertEquals(original.autoBackupAfterChanges, restored.autoBackupAfterChanges)
        assertEquals(original.autoBackupCalendarIds, restored.autoBackupCalendarIds)
        assertEquals(original.autoBackupSingleFile, restored.autoBackupSingleFile)
        assertEquals(original.autoBackupKeepCount, restored.autoBackupKeepCount)
        assertEquals(original.defaultFormFields, restored.defaultFormFields)
        assertEquals(original.quickAddBar, restored.quickAddBar)
        assertTrue(!json.contains("password", ignoreCase = true))
    }

    @Test
    fun `formatCalDavOwner includes user host and non-default port`() {
        val withPort =
            CalDavAccountConfiguration(
                serviceUrl = "https://raspi.tailda9e14.ts.net:8443/cresol/",
                username = "cresol",
                hasSavedPassword = true,
            )
        assertEquals("cresol@raspi.tailda9e14.ts.net:8443", formatCalDavOwner(withPort))
        assertEquals("raspi.tailda9e14.ts.net", formatCalDavHost(withPort.serviceUrl))

        val defaultHttps =
            CalDavAccountConfiguration(
                serviceUrl = "https://cal.example.com:443/dav/",
                username = "alice",
                hasSavedPassword = true,
            )
        assertEquals("alice@cal.example.com", formatCalDavOwner(defaultHttps))
    }
}
