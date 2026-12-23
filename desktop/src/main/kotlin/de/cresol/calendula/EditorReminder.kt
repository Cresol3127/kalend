package de.cresol.calendula

internal fun CalendulaPreferences.editorDefaultReminderMinutes(
    calendarId: String,
    allDay: Boolean,
): List<Int> = reminderFor(calendarId, allDay)

internal fun normalizeEditorReminderMinutes(minutes: List<Int>): List<Int> = minutes.filter { it >= 0 }.distinct().sorted()

internal fun EventEditorDraft.withEditorDefaultReminder(
    preferences: CalendulaPreferences,
    calendarId: String = this.calendarId,
    allDay: Boolean = isAllDay,
): EventEditorDraft =
    copy(
        reminderMinutes =
            preferences.editorDefaultReminderMinutes(
                calendarId = calendarId,
                allDay = allDay,
            ),
    )

internal fun EventEditorDraft.withInitialEditorReminder(
    event: CalendarEntry,
    preferences: CalendulaPreferences,
): EventEditorDraft = if (event.isFreshNewEventDraft()) withEditorDefaultReminder(preferences) else this

internal fun CalendarEntry.isFreshNewEventDraft(): Boolean = isUnsavedDraft && useNewEventDefaults

internal fun shouldApplyEditorDefaultReminder(
    isFreshNewEvent: Boolean,
    remindersTouched: Boolean,
    currentReminderMinutes: List<Int>,
    previousCalendarId: String,
    previousAllDay: Boolean,
    preferences: CalendulaPreferences,
): Boolean =
    isFreshNewEvent &&
        !remindersTouched &&
        normalizeEditorReminderMinutes(currentReminderMinutes) ==
        normalizeEditorReminderMinutes(
            preferences.editorDefaultReminderMinutes(
                calendarId = previousCalendarId,
                allDay = previousAllDay,
            ),
        )
