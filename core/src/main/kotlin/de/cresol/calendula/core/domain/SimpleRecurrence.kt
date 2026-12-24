package de.cresol.calendula.core.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

/**
 * The recurrence shapes the simple picker can author. Rules that use parts
 * outside this model (multiple ordinal days, BYMONTHDAY, BYSETPOS, …) return
 * null from [parseSimpleRecurrence] and are left untouched by the UI.
 */
data class SimpleRecurrence(
    val freq: RecurrenceFreq,
    val interval: Int = 1,
    val end: RecurrenceEnd = RecurrenceEnd.Never,
    /** Weekly only: selected weekdays. Empty lets DTSTART decide. */
    val byDays: Set<DayOfWeek> = emptySet(),
    /** Monthly only: repeat on the n-th (or last) weekday of the month. */
    val monthlyWeekday: MonthlyWeekday? = null,
) {
    init {
        require(interval >= 1)
    }
}

enum class RecurrenceFreq {
    Daily,
    Weekly,
    Monthly,
    Yearly,
}

sealed interface RecurrenceEnd {
    data object Never : RecurrenceEnd

    /** Last day an occurrence may fall on, inclusive. */
    data class Until(
        val date: LocalDate,
    ) : RecurrenceEnd

    /** Total occurrences, counting the first. */
    data class Count(
        val times: Int,
    ) : RecurrenceEnd
}

/** "The [ordinal]-th [day] of the month", with -1 meaning the last one. */
data class MonthlyWeekday(
    val ordinal: Int,
    val day: DayOfWeek,
) {
    init {
        require(ordinal in 1..MAX_ORDINAL || ordinal == LAST) { "ordinal $ordinal" }
    }

    val token: String get() = "$ordinal${rruleDayCode(day)}"

    fun firstOnOrAfter(date: LocalDate): LocalDate {
        var month = date.withDayOfMonth(1)
        while (true) {
            dateIn(month.year, month.monthValue)?.takeIf { !it.isBefore(date) }?.let { return it }
            month = month.plusMonths(1)
        }
    }

    fun dateIn(
        year: Int,
        month: Int,
    ): LocalDate? {
        val first = LocalDate.of(year, month, 1)
        val offset = (day.value - first.dayOfWeek.value + 7) % 7
        val firstMatch = 1 + offset
        val lastDay = first.with(TemporalAdjusters.lastDayOfMonth()).dayOfMonth
        val dayOfMonth =
            if (ordinal == LAST) {
                firstMatch + (lastDay - firstMatch) / 7 * 7
            } else {
                firstMatch + (ordinal - 1) * 7
            }
        return if (dayOfMonth <= lastDay) LocalDate.of(year, month, dayOfMonth) else null
    }

    companion object {
        const val LAST = -1
        const val MAX_ORDINAL = 5

        private val tokenPattern = Regex("""([+-]?\d)(MO|TU|WE|TH|FR|SA|SU)""")

        fun parse(token: String): MonthlyWeekday? {
            val match = tokenPattern.matchEntire(token.trim().uppercase()) ?: return null
            val ordinal = match.groupValues[1].removePrefix("+").toIntOrNull() ?: return null
            if (ordinal !in 1..MAX_ORDINAL && ordinal != LAST) return null
            val day = parseRruleDay(match.groupValues[2]) ?: return null
            return MonthlyWeekday(ordinal, day)
        }

        fun of(date: LocalDate): MonthlyWeekday = MonthlyWeekday((date.dayOfMonth - 1) / 7 + 1, date.dayOfWeek)

        fun suggestedFor(date: LocalDate): MonthlyWeekday = of(date).let { if (it.ordinal == MAX_ORDINAL) it.copy(ordinal = LAST) else it }
    }
}

private val weekdayCodes =
    mapOf(
        DayOfWeek.MONDAY to "MO",
        DayOfWeek.TUESDAY to "TU",
        DayOfWeek.WEDNESDAY to "WE",
        DayOfWeek.THURSDAY to "TH",
        DayOfWeek.FRIDAY to "FR",
        DayOfWeek.SATURDAY to "SA",
        DayOfWeek.SUNDAY to "SU",
    )

private fun rruleDayCode(day: DayOfWeek): String = weekdayCodes.getValue(day)

private fun parseRruleDay(token: String): DayOfWeek? = weekdayCodes.entries.firstOrNull { it.value == token.uppercase() }?.key

internal class RecurrenceRulePart(
    val raw: String,
) {
    private val equals = raw.indexOf('=')
    val key: String? = if (equals > 0) raw.substring(0, equals).uppercase() else null
    val value: String = if (equals > 0) raw.substring(equals + 1) else ""
}

internal fun recurrenceRuleParts(rule: String): List<RecurrenceRulePart> =
    rule
        .removePrefix("RRULE:")
        .split(';')
        .filter { it.isNotBlank() }
        .map(::RecurrenceRulePart)

/**
 * Parses [rrule] into the picker's simple model, or returns null when the rule
 * uses features the picker cannot represent. An optional "RRULE:" prefix and a
 * WKST part are accepted and ignored.
 */
fun parseSimpleRecurrence(
    rrule: String,
    zone: ZoneId = ZoneId.systemDefault(),
): SimpleRecurrence? {
    val parts = mutableMapOf<String, String>()
    for (part in recurrenceRuleParts(rrule)) {
        val key = part.key ?: return null
        if (key !in supportedKeys) return null
        if (parts.put(key, part.value) != null) return null
    }
    val freq =
        RecurrenceFreq.entries.firstOrNull {
            it.name.equals(parts["FREQ"], ignoreCase = true)
        } ?: return null
    val interval =
        parts["INTERVAL"]?.let {
            it.toIntOrNull()?.takeIf { value -> value >= 1 } ?: return null
        } ?: 1

    var byDays = emptySet<DayOfWeek>()
    var monthlyWeekday: MonthlyWeekday? = null
    parts["BYDAY"]?.let { raw ->
        when (freq) {
            RecurrenceFreq.Weekly ->
                byDays =
                    raw
                        .split(',')
                        .map { token ->
                            parseRruleDay(token.trim()) ?: return null
                        }.toSet()

            RecurrenceFreq.Monthly ->
                monthlyWeekday = MonthlyWeekday.parse(raw) ?: return null

            else -> return null
        }
    }

    val until = parts["UNTIL"]
    val count = parts["COUNT"]
    if (until != null && count != null) return null
    val end =
        when {
            until != null -> RecurrenceEnd.Until(parseUntilDate(until, zone) ?: return null)
            count != null ->
                RecurrenceEnd.Count(
                    count.toIntOrNull()?.takeIf { value -> value >= 1 } ?: return null,
                )

            else -> RecurrenceEnd.Never
        }
    return SimpleRecurrence(freq, interval, end, byDays, monthlyWeekday)
}

private val supportedKeys =
    setOf("FREQ", "INTERVAL", "UNTIL", "COUNT", "WKST", "BYDAY")

private val basicDateFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
private val utcDateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmssX")

private fun parseUntilDate(
    raw: String,
    zone: ZoneId,
): LocalDate? =
    if (raw.length >= 15 && raw[8] == 'T') {
        runCatching {
            LocalDateTime
                .parse(raw, utcDateTimeFormatter)
                .atZone(java.time.ZoneOffset.UTC)
                .withZoneSameInstant(zone)
                .toLocalDate()
        }.getOrNull()
    } else {
        runCatching { LocalDate.parse(raw, basicDateFormatter) }.getOrNull()
    }

/**
 * Renders the bare RRULE value (no "RRULE:" prefix). UNTIL is written as the
 * end of the selected day in [zone], converted to UTC.
 */
fun SimpleRecurrence.toRRule(zone: ZoneId = ZoneId.systemDefault()): String =
    buildString {
        append("FREQ=")
        append(freq.name.uppercase())
        if (interval > 1) append(";INTERVAL=$interval")
        if (freq == RecurrenceFreq.Weekly && byDays.isNotEmpty()) {
            append(";BYDAY=")
            append(
                byDays.sortedBy { it.value }.joinToString(",") { rruleDayCode(it) },
            )
        }
        if (freq == RecurrenceFreq.Monthly && monthlyWeekday != null) {
            append(";BYDAY=")
            append(monthlyWeekday.token)
        }
        when (val recurrenceEnd = end) {
            RecurrenceEnd.Never -> Unit
            is RecurrenceEnd.Until -> {
                val utc =
                    LocalDateTime
                        .of(recurrenceEnd.date, java.time.LocalTime.of(23, 59, 59))
                        .atZone(zone)
                        .withZoneSameInstant(java.time.ZoneOffset.UTC)
                append(";UNTIL=")
                append(utc.format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")))
            }

            is RecurrenceEnd.Count -> append(";COUNT=${recurrenceEnd.times}")
        }
    }

/**
 * First few dates this rule generates starting at [start] (DTSTART itself is
 * always the first occurrence). Used by the picker preview and summaries.
 */
fun SimpleRecurrence.upcomingOccurrences(
    start: LocalDate,
    limit: Int,
): List<LocalDate> {
    if (limit <= 0) return emptyList()
    val until = (end as? RecurrenceEnd.Until)?.date
    if (until != null && until.isBefore(start)) return emptyList()
    val wanted = minOf(limit, (end as? RecurrenceEnd.Count)?.times ?: limit)
    val result = mutableListOf(start)
    if (wanted == 1) return result
    val searchLimit = 2000
    for (period in 0..searchLimit) {
        val candidates: List<LocalDate> =
            when (freq) {
                RecurrenceFreq.Daily -> listOf(start.plusDays(period.toLong() * interval))
                RecurrenceFreq.Weekly -> {
                    if (byDays.isEmpty()) {
                        listOf(start.plusWeeks(period.toLong() * interval))
                    } else {
                        val weekStart =
                            start
                                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                                .plusWeeks(period.toLong() * interval)
                        byDays.sortedBy { it.value }.map { day ->
                            weekStart.plusDays((day.value - 1).toLong())
                        }
                    }
                }

                RecurrenceFreq.Monthly -> {
                    val month = start.withDayOfMonth(1).plusMonths(period.toLong() * interval)
                    if (monthlyWeekday != null) {
                        listOfNotNull(monthlyWeekday.dateIn(month.year, month.monthValue))
                    } else if (start.dayOfMonth <= month.lengthOfMonth()) {
                        listOf(month.withDayOfMonth(start.dayOfMonth))
                    } else {
                        emptyList()
                    }
                }

                RecurrenceFreq.Yearly ->
                    runCatching {
                        LocalDate.of(start.year + period * interval, start.monthValue, start.dayOfMonth)
                    }.getOrNull()?.let(::listOf) ?: emptyList()
            }
        for (candidate in candidates) {
            if (!candidate.isAfter(start) || result.contains(candidate)) continue
            if (until != null && candidate.isAfter(until)) return result
            result += candidate
            if (result.size >= wanted) return result
        }
    }
    return result
}

fun occurrencesSpanYears(
    dates: List<LocalDate>,
    start: LocalDate,
): Boolean = dates.any { it.year != start.year } || dates.map { it.year }.distinct().size > 1
