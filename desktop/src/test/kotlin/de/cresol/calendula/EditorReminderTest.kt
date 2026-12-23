package de.cresol.calendula

import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventSchedule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class EditorReminderTest {
    private val preferences =
        CalendulaPreferences(
            defaultReminder = listOf(10),
            defaultAllDayReminder = listOf(1440),
            perCalendarReminderOverride =
                mapOf("work" to listOf(15), "multi" to listOf(5, 15), "silent" to emptyList()),
            perCalendarAllDayReminderOverride =
                mapOf("work" to listOf(60), "multi" to listOf(60, 1440), "silent" to emptyList()),
        )

    @Test
    fun `default reminders honor global per-calendar and explicit-none overrides`() {
        assertEquals(listOf(10), preferences.editorDefaultReminderMinutes("personal", false))
        assertEquals(listOf(15), preferences.editorDefaultReminderMinutes("work", false))
        assertEquals(emptyList<Int>(), preferences.editorDefaultReminderMinutes("silent", false))
        assertEquals(listOf(1440), preferences.editorDefaultReminderMinutes("personal", true))
        assertEquals(listOf(60), preferences.editorDefaultReminderMinutes("work", true))
        assertEquals(listOf(5, 15), preferences.editorDefaultReminderMinutes("multi", false))
        assertEquals(listOf(60, 1440), preferences.editorDefaultReminderMinutes("multi", true))
        assertEquals(emptyList<Int>(), preferences.editorDefaultReminderMinutes("silent", true))
    }

    @Test
    fun `fresh untouched drafts reapply defaults on calendar and all-day changes`() {
        val draft = EventEditorDraft.from(sampleEvent()).copy(calendarId = "personal", reminderMinutes = listOf(10))

        assertTrue(shouldApplyEditorDefaultReminder(true, false, draft.reminderMinutes, "personal", false, preferences))
        assertEquals(
            listOf(15),
            draft.withEditorDefaultReminder(preferences, calendarId = "work", allDay = false).reminderMinutes,
        )
        assertEquals(
            listOf(1440),
            draft.withEditorDefaultReminder(preferences, calendarId = "personal", allDay = true).reminderMinutes,
        )
        assertFalse(shouldApplyEditorDefaultReminder(true, true, draft.reminderMinutes, "personal", false, preferences))
        assertFalse(shouldApplyEditorDefaultReminder(true, false, listOf(30), "personal", false, preferences))
        assertFalse(shouldApplyEditorDefaultReminder(false, false, draft.reminderMinutes, "personal", false, preferences))
    }

    @Test
    fun `fresh local draft seeds defaults while blank duplicate is preserved`() {
        val draft =
            EventEditorDraft
                .from(sampleEvent())
                .copy(calendarId = "work", reminderMinutes = emptyList())
        val fresh =
            CalendarEntry(
                id = "draft-1",
                title = "",
                date = LocalDate.parse("2026-11-18"),
                start = LocalTime.of(9, 0),
                end = LocalTime.of(10, 0),
                calendarId = "work",
                reminder = "15 minutes before",
                isUnsavedDraft = true,
                useNewEventDefaults = true,
            )
        val blankDuplicate = fresh.copy(useNewEventDefaults = false, reminder = "30 minutes before")

        assertEquals(
            listOf(15),
            draft.withInitialEditorReminder(fresh, preferences).reminderMinutes,
        )
        assertEquals(
            emptyList<Int>(),
            draft.withInitialEditorReminder(blankDuplicate, preferences).reminderMinutes,
        )
        assertEquals(
            listOf(30),
            draft
                .copy(reminderMinutes = listOf(30))
                .withInitialEditorReminder(blankDuplicate, preferences)
                .reminderMinutes,
        )
    }

    @Test
    fun `fresh draft detection uses the explicit marker only`() {
        val fresh =
            CalendarEntry(
                id = "draft-1",
                title = "",
                date = LocalDate.parse("2026-11-18"),
                start = LocalTime.of(9, 0),
                end = LocalTime.of(10, 0),
                calendarId = "work",
                reminder = "",
                isUnsavedDraft = true,
                useNewEventDefaults = true,
            )

        assertTrue(fresh.isFreshNewEventDraft())
        assertFalse(fresh.copy(isUnsavedDraft = false).isFreshNewEventDraft())
        assertFalse(fresh.copy(useNewEventDefaults = false).isFreshNewEventDraft())
        assertFalse(fresh.copy(title = "Copied event", useNewEventDefaults = false).isFreshNewEventDraft())
    }

    private fun sampleEvent() =
        CalendarEvent(
            uid = "meeting@example.test",
            calendarId = "personal",
            title = "Planning meeting",
            schedule =
                EventSchedule.Timed(
                    ZonedDateTime.of(2026, 11, 18, 9, 0, 0, 0, ZoneId.of("Europe/Berlin")),
                    ZonedDateTime.of(2026, 11, 18, 10, 0, 0, 0, ZoneId.of("Europe/Berlin")),
                ),
        )
}
