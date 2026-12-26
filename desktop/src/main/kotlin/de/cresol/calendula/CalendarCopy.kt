package de.cresol.calendula

import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventStatus
import kotlinx.coroutines.CancellationException

internal data class CalendarCopyGroup(
    val uid: String,
    val events: List<CalendarEvent>,
)

internal data class CalendarCopyPlan(
    val groups: List<CalendarCopyGroup>,
    val skippedCancelled: Int,
)

internal data class CalendarCopyResult(
    val imported: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val notAttempted: Int = 0,
)

/**
 * Plans a copy of one source calendar's events. A recurrence set stays together
 * as one group; cancelled series and cancelled single occurrences are left out.
 */
internal fun planCalendarCopy(
    events: List<CalendarEvent>,
    sourceCalendarId: String,
): CalendarCopyPlan {
    val source = events.filter { it.calendarId == sourceCalendarId }
    val grouped = linkedMapOf<String, MutableList<CalendarEvent>>()
    source.forEach { event -> grouped.getOrPut(event.uid) { mutableListOf() }.add(event) }
    val groups = mutableListOf<CalendarCopyGroup>()
    var skipped = 0
    grouped.forEach { (uid, family) ->
        val seriesCancelled = family.any { it.recurrenceId == null && it.status == EventStatus.CANCELLED }
        if (seriesCancelled) {
            skipped += family.size
            return@forEach
        }
        val kept = family.filterNot { it.status == EventStatus.CANCELLED }
        skipped += family.size - kept.size
        if (kept.isNotEmpty()) {
            groups += CalendarCopyGroup(uid, kept)
        }
    }
    return CalendarCopyPlan(groups, skipped)
}

internal fun copySources(calendars: List<CalendarItem>): List<CalendarItem> {
    val targets = calendars.filter { it.mutable }
    val onlyTarget = targets.singleOrNull()?.id
    if (targets.isEmpty()) return emptyList()
    return calendars.filter { it.id != onlyTarget }
}

internal fun copyTargets(
    calendars: List<CalendarItem>,
    sourceId: String?,
): List<CalendarItem> = calendars.filter { it.mutable && it.id != sourceId }

internal fun calendarCopySummary(result: CalendarCopyResult): String {
    val imported = "Copied ${result.imported} event${if (result.imported == 1) "" else "s"}"
    val details =
        buildList {
            if (result.skipped > 0) add("skipped ${result.skipped} already there or cancelled")
            if (result.failed > 0) add("${result.failed} failed")
            if (result.notAttempted > 0) add("${result.notAttempted} not attempted")
        }
    return if (details.isEmpty()) "$imported." else "$imported (${details.joinToString(", ")})."
}

internal suspend fun runCalendarCopy(
    events: List<CalendarEvent>,
    sourceCalendarId: String,
    targetCalendarId: String,
    existing: List<CalendarEvent>,
    onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    createGroup: suspend (List<CalendarEvent>) -> Unit,
): CalendarCopyResult {
    require(sourceCalendarId != targetCalendarId) { "Choose a different calendar to copy into." }
    val plan = planCalendarCopy(events, sourceCalendarId)
    val existingUids = existing.filter { it.calendarId == targetCalendarId }.mapTo(hashSetOf()) { it.uid }
    var done = 0
    var imported = 0
    var skipped = plan.skippedCancelled
    var failed = 0
    var notAttempted = 0
    var stopped = false
    val total = plan.groups.sumOf { it.events.size }
    onProgress(0, total)
    plan.groups.forEach { group ->
        val count = group.events.size
        if (stopped) {
            notAttempted += count
            done += count
            onProgress(done, total)
            return@forEach
        }
        if (group.uid in existingUids) {
            skipped += count
            done += count
            onProgress(done, total)
            return@forEach
        }
        val candidates = group.events.map { it.copy(calendarId = targetCalendarId, etag = null) }
        try {
            createGroup(candidates)
            imported += count
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            failed += count
            if (failure is SecurityException) stopped = true
        }
        done += count
        onProgress(done, total)
    }
    return CalendarCopyResult(imported, skipped, failed, notAttempted)
}

internal data class CopyEventsUiPlan(
    val sources: List<CalendarItem>,
    val canCopy: Boolean,
)
