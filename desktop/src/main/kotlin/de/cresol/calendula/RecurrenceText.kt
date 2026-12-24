package de.cresol.calendula

import de.cresol.calendula.core.domain.MonthlyWeekday
import de.cresol.calendula.core.domain.SimpleRecurrence
import de.cresol.calendula.core.domain.occurrencesSpanYears
import de.cresol.calendula.core.domain.upcomingOccurrences
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/**
 * Humanises an RFC 5545 RRULE into a localized phrase, e.g.
 * "Every week on Tue and Thu until Dec 31, 2026".
 */
internal fun describeRecurrence(
    rrule: String?,
    locale: Locale,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    if (rrule.isNullOrBlank()) return "Does not repeat"
    val parts =
        rrule
            .removePrefix("RRULE:")
            .split(';')
            .filter { it.isNotBlank() }
            .mapNotNull { part ->
                val equals = part.indexOf('=')
                if (equals > 0) {
                    part.substring(0, equals).uppercase() to part.substring(equals + 1)
                } else {
                    null
                }
            }.toMap()
    val frequency = parts["FREQ"]?.uppercase()
    val interval = parts["INTERVAL"]?.toIntOrNull() ?: 1
    val base =
        when (frequency) {
            "DAILY" -> if (interval == 1) "Every day" else "Every $interval days"
            "WEEKLY" -> if (interval == 1) "Every week" else "Every $interval weeks"
            "MONTHLY" -> if (interval == 1) "Every month" else "Every $interval months"
            "YEARLY" -> if (interval == 1) "Every year" else "Every $interval years"
            else -> return "Repeating event"
        }

    val byDay = parts["BYDAY"]
    val monthlyWeekday = if (frequency == "MONTHLY") byDay?.let(MonthlyWeekday::parse) else null
    val main =
        if (monthlyWeekday != null) {
            val name = monthlyWeekday.day.getDisplayName(TextStyle.FULL, locale)
            val position =
                when (monthlyWeekday.ordinal) {
                    1 -> "first"
                    2 -> "second"
                    3 -> "third"
                    4 -> "fourth"
                    5 -> "fifth"
                    else -> "last"
                }
            "$base on the $position $name"
        } else if (frequency == "WEEKLY" && !byDay.isNullOrBlank()) {
            val days =
                byDay.split(',').mapNotNull { token ->
                    rruleDayName(token.trim(), locale)
                }
            if (days.isNotEmpty()) {
                "$base on ${joinList(days)}"
            } else {
                base
            }
        } else {
            base
        }

    val until = parts["UNTIL"]?.let { untilLocalDate(it, zone) }
    val count = parts["COUNT"]?.toIntOrNull()
    return when {
        until != null ->
            "$main until ${DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(until)}"

        count != null -> "$main, $count times"
        else -> main
    }
}

/** Next few dates as one line, e.g. "Next: Nov 3, Nov 5, Nov 10". */
internal fun nextOccurrencesText(
    rule: SimpleRecurrence,
    start: LocalDate,
    locale: Locale,
): String {
    val dates = rule.upcomingOccurrences(start, limit = 3)
    if (dates.isEmpty()) return "This rule never repeats"
    val includeYear = occurrencesSpanYears(dates, start)
    val formatted =
        dates.map { date ->
            if (includeYear) formatMonthDayYear(date, locale) else formatMonthDay(date, locale)
        }
    return "Next: ${joinList(formatted)}"
}

private fun joinList(items: List<String>): String =
    when (items.size) {
        0 -> ""
        1 -> items.single()
        2 -> "${items[0]} and ${items[1]}"
        else -> "${items.dropLast(1).joinToString(", ")} and ${items.last()}"
    }

private fun rruleDayName(
    token: String,
    locale: Locale,
): String? {
    val day =
        when (token.takeLast(2).uppercase()) {
            "MO" -> DayOfWeek.MONDAY
            "TU" -> DayOfWeek.TUESDAY
            "WE" -> DayOfWeek.WEDNESDAY
            "TH" -> DayOfWeek.THURSDAY
            "FR" -> DayOfWeek.FRIDAY
            "SA" -> DayOfWeek.SATURDAY
            "SU" -> DayOfWeek.SUNDAY
            else -> return null
        }
    return day.getDisplayName(TextStyle.SHORT, locale)
}

private val untilUtcFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT)
private val untilDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyyMMdd", Locale.ROOT)

/**
 * The local calendar day an UNTIL value denotes. UTC datetimes are converted
 * back into [zone] before the date is read; date-only values pass through.
 */
internal fun untilLocalDate(
    raw: String,
    zone: ZoneId = ZoneId.systemDefault(),
): LocalDate? {
    val value = raw.trim()
    return runCatching {
        LocalDateTime
            .parse(value, untilUtcFormatter)
            .atOffset(ZoneOffset.UTC)
            .atZoneSameInstant(zone)
            .toLocalDate()
    }.getOrNull() ?: runCatching {
        LocalDate.parse(value.takeWhile { it.isDigit() }, untilDateFormatter)
    }.getOrNull()
}
