package de.cresol.calendula

import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.RecurrenceExpander
import java.nio.file.Path
import java.time.LocalDate

internal const val REMINDER_STATE_FILE_NAME = "reminders.bin"
internal const val REMINDER_RECONCILE_INTERVAL_MILLIS = 30_000L
private const val REMINDER_PAST_WINDOW_DAYS = 2L
private const val REMINDER_FUTURE_WINDOW_DAYS = 8L
private const val MINUTES_PER_DAY = 1_440L

internal fun reminderStateFile(
    environment: Map<String, String> = System.getenv(),
    userHome: String? = System.getProperty("user.home"),
): Path {
    val stateHome =
        environment["XDG_STATE_HOME"]
            ?.takeIf(String::isNotBlank)
            ?.let { raw -> runCatching { Path.of(raw) }.getOrNull() }
            ?.takeIf(Path::isAbsolute)
    val base =
        stateHome
            ?: Path.of(userHome?.takeIf(String::isNotBlank) ?: ".", ".local", "state")
    return base.resolve("calendula-desktop").resolve(REMINDER_STATE_FILE_NAME)
}

/**
 * Expands the real stored occurrences around [today], independent of the month
 * or view currently open in the UI. Demo/sample entries have no snapshot
 * calendars and must never produce reminders.
 *
 * Each recurrence family gets a window extended by the longest reminder offset
 * configured on that family, so lead times beyond the base horizon (for example
 * two weeks before a recurring event) still surface the occurrence that is due.
 */
internal fun reminderEntries(
    snapshot: CalendarSessionSnapshot?,
    today: LocalDate,
): List<CalendarEntry> {
    if (snapshot == null || snapshot.calendars.isEmpty()) return emptyList()
    val windowStart = today.minusDays(REMINDER_PAST_WINDOW_DAYS)
    val families = snapshot.events.groupBy { it.calendarId to it.uid }
    return families.values
        .groupBy { family -> windowEndFor(family, today) }
        .flatMap { (windowEnd, familyGroups) ->
            RecurrenceExpander.expandOccurrences(
                events = familyGroups.flatten(),
                windowStart = windowStart,
                windowEnd = windowEnd,
            )
        }.map { expanded ->
            expanded.master.toCalendarEntry(
                isPendingCreate = expanded.master.uiIdentity() in snapshot.pendingCreateIds,
                overrideSchedule = expanded.schedule,
                occurrenceKey = expanded.occurrenceKey,
            )
        }.distinctBy { it.calendarId to it.id }
}

private fun windowEndFor(
    family: List<CalendarEvent>,
    today: LocalDate,
): LocalDate {
    val maxOffsetMinutes =
        family
            .flatMap { it.reminderMinutes.orEmpty() }
            .filter { it > 0 }
            .maxOrNull()
            ?.toLong()
            ?: 0L
    val offsetDays = (maxOffsetMinutes + MINUTES_PER_DAY - 1L) / MINUTES_PER_DAY
    return today.plusDays(REMINDER_FUTURE_WINDOW_DAYS + offsetDays)
}
