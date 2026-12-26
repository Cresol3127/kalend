package de.cresol.calendula

import androidx.compose.ui.graphics.toArgb
import de.cresol.calendula.core.quickadd.QuickAddContext
import de.cresol.calendula.core.quickadd.QuickAddKeywords
import de.cresol.calendula.core.quickadd.QuickAddList
import de.cresol.calendula.core.quickadd.QuickAddParse
import de.cresol.calendula.core.quickadd.QuickAddSyntax
import de.cresol.calendula.core.quickadd.ShortDateFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.Locale

/** A writable calendar a `+calendar` token can name in the quick-add bar. */
internal data class QuickAddTarget(
    val calendarId: String,
    override val name: String,
    val colorArgb: Int,
) : QuickAddList

/** An event typed into the quick-add bar: its title, day, times and the calendar `+name` picked. */
internal data class QuickEvent(
    val title: String,
    val date: LocalDate,
    val start: LocalTime? = null,
    val end: LocalTime? = null,
    val calendarId: String? = null,
)

internal fun List<CalendarItem>.quickAddTargets(): List<QuickAddTarget> =
    filter { it.mutable }.map { calendar ->
        QuickAddTarget(calendar.id, calendar.name.ifBlank { "Unnamed calendar" }, calendar.color.toArgb())
    }

/** What the bar typed, as an event on [defaultDate] unless `@date` named another day. */
internal fun QuickAddParse<QuickAddTarget>.toQuickEvent(defaultDate: LocalDate): QuickEvent =
    QuickEvent(
        title = title,
        date = due?.date ?: defaultDate,
        start = due?.time,
        end = due?.endTime,
        calendarId = list?.calendarId,
    )

/**
 * Reads [input] against [today] and [now], the configured week start, the
 * language's date order and [targets], matching what pressing + will create.
 */
internal fun parseQuickEvent(
    input: String,
    targets: List<QuickAddTarget>,
    today: LocalDate,
    now: LocalTime,
    weekStart: DayOfWeek,
    locale: Locale,
): QuickAddParse<QuickAddTarget> =
    QuickAddSyntax.parse(
        input,
        QuickAddContext(
            today = today,
            weekStart = weekStart,
            keywords = QuickAddKeywords.English,
            shortDate = ShortDateFormat.of(locale),
            lists = targets,
            now = now,
        ),
    )

/**
 * Applies a typed [event] to this new-event draft: title, day, typed times as
 * a range (wrapping past midnight when needed) and chosen calendar. Without a
 * typed time the draft keeps the editor's default start and length.
 */
internal fun EventEditorDraft.withQuickEvent(
    event: QuickEvent,
    preferences: CalendulaPreferences,
    calendars: List<CalendarItem>,
): EventEditorDraft {
    val selectedCalendar =
        event.calendarId?.takeIf { target -> calendars.any { it.id == target && it.mutable } }
            ?: calendarId
    val changedCalendar =
        selectCalendar(
            calendar = selectedCalendar,
            preferences = preferences,
            newEvent = true,
        )
    val start = event.start
    val end = event.end
    if (start == null) {
        val oldStart = runCatching { LocalDate.parse(changedCalendar.startDate.trim()) }.getOrNull()
        val oldEnd = runCatching { LocalDate.parse(changedCalendar.endDate.trim()) }.getOrNull()
        val spanDays =
            if (oldStart != null && oldEnd != null && !oldEnd.isBefore(oldStart)) {
                ChronoUnit.DAYS.between(oldStart, oldEnd)
            } else {
                0L
            }
        return changedCalendar.copy(
            title = event.title,
            startDate = event.date.toString(),
            endDate = event.date.plusDays(spanDays).toString(),
        )
    }
    val resolvedEnd = end ?: start.plusMinutes(preferences.durationFor(selectedCalendar))
    val endDate = if (resolvedEnd.isAfter(start)) event.date else event.date.plusDays(1)
    return changedCalendar.copy(
        title = event.title,
        startDate = event.date.toString(),
        endDate = endDate.toString(),
        startTime = start.toString(),
        endTime = resolvedEnd.toString(),
        isAllDay = false,
    )
}
