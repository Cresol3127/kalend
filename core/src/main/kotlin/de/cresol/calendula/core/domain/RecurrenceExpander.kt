package de.cresol.calendula.core.domain

import org.dmfs.rfc5545.DateTime
import org.dmfs.rfc5545.recur.RecurrenceRule
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.TimeZone

data class ExpandedCalendarEvent(
    val master: CalendarEvent,
    val schedule: EventSchedule,
    val occurrenceKey: String?,
)

/**
 * Expands RFC 5545 recurring events into concrete occurrences inside
 * `[windowStart, windowEnd]`, honoring `EXDATE` exclusions and standalone
 * `RECURRENCE-ID` overrides.
 */
object RecurrenceExpander {
    fun expandOccurrences(
        events: List<CalendarEvent>,
        windowStart: LocalDate,
        windowEnd: LocalDate,
        maxOccurrencesPerEvent: Int = MAX_OCCURRENCES_PER_EVENT,
    ): List<ExpandedCalendarEvent> {
        require(!windowEnd.isBefore(windowStart)) { "Recurrence expansion window end must not precede start." }
        val grouped = events.groupBy { it.calendarId to it.uid }
        return buildList {
            grouped.values.forEach { family ->
                val overrides = family.filter { it.recurrenceId != null }
                val overrideInstants = overrides.mapNotNull { it.recurrenceId?.toInstantOrNull() }.toSet()
                val overrideDates = overrides.mapNotNull { it.recurrenceId?.toDateOnlyOrNull() }.toSet()

                overrides.forEach { add(ExpandedCalendarEvent(it, it.schedule, null)) }

                family
                    .filter { it.recurrenceId == null }
                    .forEach { master ->
                        val rule = master.recurrenceRule
                        if (rule.isNullOrBlank()) {
                            add(ExpandedCalendarEvent(master, master.schedule, null))
                        } else {
                            addAll(
                                expandMaster(
                                    master = master,
                                    rawRule = rule,
                                    windowStart = windowStart,
                                    windowEnd = windowEnd,
                                    overrideInstants = overrideInstants,
                                    overrideDates = overrideDates,
                                    maxOccurrences = maxOccurrencesPerEvent,
                                ),
                            )
                        }
                    }
            }
        }
    }

    private fun expandMaster(
        master: CalendarEvent,
        rawRule: String,
        windowStart: LocalDate,
        windowEnd: LocalDate,
        overrideInstants: Set<Instant>,
        overrideDates: Set<LocalDate>,
        maxOccurrences: Int,
    ): List<ExpandedCalendarEvent> {
        val parsedRule =
            runCatching { RecurrenceRule(rawRule.removePrefix("RRULE:").trim()) }.getOrNull()
                ?: return listOf(ExpandedCalendarEvent(master, master.schedule, null))

        val exDatesOnly = master.exceptionDates.mapNotNull { it.toDateOnlyOrNull() }.toSet()
        val exInstants = master.exceptionDates.mapNotNull { it.toInstantOrNull() }.toSet()

        val startDateTime = master.schedule.toRfcStartDateTime()
        val iterator = parsedRule.iterator(startDateTime)
        val generated = mutableListOf<ExpandedCalendarEvent>()
        var emittedTotal = 0

        while (iterator.hasNext() && emittedTotal < maxOccurrences) {
            val next = iterator.nextDateTime()
            emittedTotal++
            val occSchedule = next.toOccurrenceSchedule(master.schedule)
            val occStartDate = occSchedule.startDate()
            val occEndDate = occSchedule.endDateInclusive()
            if (occStartDate.isAfter(windowEnd)) break
            if (occEndDate.isBefore(windowStart)) continue

            val excluded =
                when (occSchedule) {
                    is EventSchedule.AllDay ->
                        occStartDate in exDatesOnly || occStartDate in overrideDates
                    is EventSchedule.Floating ->
                        LocalDateTime
                            .of(next.year, next.month + 1, next.dayOfMonth, next.hours, next.minutes, next.seconds)
                            .let { ldt ->
                                EventDateTime.Floating(ldt) in master.exceptionDates ||
                                    occStartDate in exDatesOnly ||
                                    occStartDate in overrideDates
                            }
                    is EventSchedule.Timed ->
                        occSchedule.start.toInstant() in exInstants ||
                            occSchedule.start.toInstant() in overrideInstants ||
                            occStartDate in exDatesOnly ||
                            occStartDate in overrideDates
                }
            if (!excluded) {
                val key =
                    when (occSchedule) {
                        is EventSchedule.AllDay -> occSchedule.startDate.toString()
                        is EventSchedule.Floating -> occSchedule.start.toString()
                        is EventSchedule.Timed -> occSchedule.start.toInstant().toString()
                    }
                generated.add(
                    ExpandedCalendarEvent(
                        master = master,
                        schedule = occSchedule,
                        occurrenceKey = key,
                    ),
                )
            }
        }
        return generated
    }

    private fun EventSchedule.toRfcStartDateTime(): DateTime =
        when (this) {
            is EventSchedule.AllDay ->
                DateTime(startDate.year, startDate.monthValue - 1, startDate.dayOfMonth)
            is EventSchedule.Floating ->
                DateTime(start.year, start.monthValue - 1, start.dayOfMonth, start.hour, start.minute, start.second)
            is EventSchedule.Timed ->
                DateTime(
                    TimeZone.getTimeZone(start.zone.id),
                    start.year,
                    start.monthValue - 1,
                    start.dayOfMonth,
                    start.hour,
                    start.minute,
                    start.second,
                )
        }

    private fun DateTime.toOccurrenceSchedule(template: EventSchedule): EventSchedule =
        when (template) {
            is EventSchedule.AllDay -> {
                val spanDays = ChronoUnit.DAYS.between(template.startDate, template.endDateExclusive).coerceAtLeast(1)
                val occStart = LocalDate.of(year, month + 1, dayOfMonth)
                EventSchedule.AllDay(occStart, occStart.plusDays(spanDays))
            }
            is EventSchedule.Floating -> {
                val duration = Duration.between(template.start, template.end)
                val occStart = LocalDateTime.of(year, month + 1, dayOfMonth, hours, minutes, seconds)
                EventSchedule.Floating(occStart, occStart.plus(duration))
            }
            is EventSchedule.Timed -> {
                val zone = template.start.zone
                val duration = Duration.between(template.start, template.end)
                val occStart = ZonedDateTime.of(year, month + 1, dayOfMonth, hours, minutes, seconds, 0, zone)
                EventSchedule.Timed(occStart, occStart.plus(duration))
            }
        }

    private fun EventSchedule.startDate(): LocalDate =
        when (this) {
            is EventSchedule.AllDay -> startDate
            is EventSchedule.Floating -> start.toLocalDate()
            is EventSchedule.Timed -> start.toLocalDate()
        }

    private fun EventSchedule.endDateInclusive(): LocalDate =
        when (this) {
            is EventSchedule.AllDay -> endDateExclusive.minusDays(1)
            is EventSchedule.Floating -> end.toLocalDate()
            is EventSchedule.Timed -> end.toLocalDate()
        }

    private fun EventDateTime.toDateOnlyOrNull(): LocalDate? =
        when (this) {
            is EventDateTime.Date -> value
            is EventDateTime.Floating -> value.toLocalDate()
            is EventDateTime.Zoned -> value.toLocalDate()
        }

    private fun EventDateTime.toInstantOrNull(): Instant? =
        when (this) {
            is EventDateTime.Date -> null
            is EventDateTime.Floating -> null
            is EventDateTime.Zoned -> value.toInstant()
        }

    private const val MAX_OCCURRENCES_PER_EVENT = 2000
}
