package de.cresol.calendula

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

internal fun formatWeekdayShort(
    dayOfWeek: DayOfWeek,
    locale: Locale,
): String = dayOfWeek.getDisplayName(TextStyle.SHORT, locale)

internal fun formatMonthName(
    month: YearMonth,
    locale: Locale,
    abbreviated: Boolean = false,
): String =
    month.format(
        DateTimeFormatter.ofPattern(
            if (abbreviated) "MMM" else "MMMM",
            locale,
        ),
    )

/** Human-readable native locale name plus its language tag, for diagnostics in Settings. */
internal fun formatLocaleLabel(locale: Locale): String {
    val name = locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
    return "$name · ${locale.toLanguageTag()}"
}

internal fun monthDayFormatter(locale: Locale): DateTimeFormatter =
    localizedDateFormatter(
        locale = locale,
        style = FormatStyle.LONG,
        abbreviateNames = true,
        includeYear = false,
    )

internal fun monthDayYearFormatter(locale: Locale): DateTimeFormatter =
    localizedDateFormatter(
        locale = locale,
        style = FormatStyle.LONG,
        abbreviateNames = true,
        includeYear = true,
    )

internal fun weekdayMonthDayFormatter(locale: Locale): DateTimeFormatter =
    localizedDateFormatter(
        locale = locale,
        style = FormatStyle.FULL,
        abbreviateNames = true,
        includeYear = false,
    )

internal fun weekdayMonthDayYearFormatter(locale: Locale): DateTimeFormatter =
    localizedDateFormatter(
        locale = locale,
        style = FormatStyle.FULL,
        abbreviateNames = true,
        includeYear = true,
    )

internal fun formatMonthDay(
    date: LocalDate,
    locale: Locale,
): String = date.format(monthDayFormatter(locale))

internal fun formatMonthDayYear(
    date: LocalDate,
    locale: Locale,
): String = date.format(monthDayYearFormatter(locale))

internal fun formatWeekdayMonthDay(
    date: LocalDate,
    locale: Locale,
): String = date.format(weekdayMonthDayFormatter(locale))

internal fun formatWeekdayMonthDayYear(
    date: LocalDate,
    locale: Locale,
): String = date.format(weekdayMonthDayYearFormatter(locale))

internal fun formatLongDate(
    date: LocalDate,
    locale: Locale,
): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))

internal fun formatMonthYear(
    month: YearMonth,
    locale: Locale,
    abbreviated: Boolean = false,
): String = month.format(monthYearFormatter(locale, abbreviated))

internal fun formatMonthYear(
    date: LocalDate,
    locale: Locale,
    abbreviated: Boolean = false,
): String = formatMonthYear(YearMonth.from(date), locale, abbreviated)

internal fun monthYearFormatter(
    locale: Locale,
    abbreviated: Boolean = false,
): DateTimeFormatter {
    val tokens = parseDatePattern(localizedDatePattern(locale, FormatStyle.LONG))
    val yearIndex = tokens.indexOfFirst { it is DatePatternToken.Field && it.letter == 'y' }
    val monthIndex = tokens.indexOfFirst { it is DatePatternToken.Field && it.letter in MONTH_LETTERS }
    if (yearIndex < 0 || monthIndex < 0) {
        return DateTimeFormatter.ofPattern(if (abbreviated) "MMM y" else "MMMM y", locale)
    }
    val monthBeforeYear = monthIndex < yearIndex
    val patternTokens =
        if (monthBeforeYear) {
            listOf(tokens[monthIndex], DatePatternToken.Literal(" "), tokens[yearIndex])
        } else {
            buildList {
                addAll(tokens.subList(yearIndex, monthIndex + 1))
                val afterMonth = tokens.getOrNull(monthIndex + 1)
                if (
                    afterMonth is DatePatternToken.Literal &&
                    afterMonth.text.isNotEmpty() &&
                    afterMonth.text.none(Char::isWhitespace) &&
                    afterMonth.text.any { it.isLetter() && !it.isAscii() }
                ) {
                    add(afterMonth)
                }
            }
        }
    val rendered = renderDatePattern(if (abbreviated) abbreviateNameFields(patternTokens) else patternTokens)
    return DateTimeFormatter.ofPattern(rendered, locale)
}

private val MONTH_LETTERS = setOf('M', 'L')
private val NAME_FIELD_LETTERS = setOf('M', 'L', 'E')

private fun localizedDateFormatter(
    locale: Locale,
    style: FormatStyle,
    abbreviateNames: Boolean,
    includeYear: Boolean,
): DateTimeFormatter {
    var tokens = parseDatePattern(localizedDatePattern(locale, style))
    if (abbreviateNames) tokens = abbreviateNameFields(tokens)
    if (!includeYear) tokens = removeYearField(tokens)
    return DateTimeFormatter.ofPattern(renderDatePattern(tokens), locale)
}

private fun localizedDatePattern(
    locale: Locale,
    style: FormatStyle,
): String =
    DateTimeFormatterBuilder.getLocalizedDateTimePattern(
        style,
        null,
        IsoChronology.INSTANCE,
        locale,
    )

private fun abbreviateNameFields(tokens: List<DatePatternToken>): List<DatePatternToken> =
    tokens.map { token ->
        if (token is DatePatternToken.Field && token.letter in NAME_FIELD_LETTERS && token.width == 4) {
            token.copy(width = 3)
        } else {
            token
        }
    }

private fun removeYearField(tokens: List<DatePatternToken>): List<DatePatternToken> {
    val yearIndex = tokens.indexOfFirst { it is DatePatternToken.Field && it.letter == 'y' }
    if (yearIndex < 0) return tokens
    val hasFieldBefore = tokens.take(yearIndex).any { it is DatePatternToken.Field }
    val hasFieldAfter = tokens.drop(yearIndex + 1).any { it is DatePatternToken.Field }
    val removed = mutableSetOf(yearIndex)
    when {
        !hasFieldBefore -> {
            if (tokens.getOrNull(yearIndex + 1) is DatePatternToken.Literal) removed += yearIndex + 1
        }
        !hasFieldAfter -> {
            if (tokens.getOrNull(yearIndex - 1) is DatePatternToken.Literal) removed += yearIndex - 1
            for (index in yearIndex + 1 until tokens.size) {
                if (tokens[index] is DatePatternToken.Literal) removed += index
            }
        }
        else -> {
            if (tokens.getOrNull(yearIndex + 1) is DatePatternToken.Literal) {
                removed += yearIndex + 1
            } else if (tokens.getOrNull(yearIndex - 1) is DatePatternToken.Literal) {
                removed += yearIndex - 1
            }
        }
    }
    return tokens.filterIndexed { index, _ -> index !in removed }
}

private sealed interface DatePatternToken {
    data class Field(
        val letter: Char,
        val width: Int,
    ) : DatePatternToken

    data class Literal(
        val text: String,
    ) : DatePatternToken
}

private fun parseDatePattern(pattern: String): List<DatePatternToken> {
    val tokens = mutableListOf<DatePatternToken>()

    fun addLiteral(text: String) {
        if (text.isEmpty()) return
        val previous = tokens.lastOrNull()
        if (previous is DatePatternToken.Literal) {
            tokens[tokens.lastIndex] = DatePatternToken.Literal(previous.text + text)
        } else {
            tokens += DatePatternToken.Literal(text)
        }
    }

    var index = 0
    while (index < pattern.length) {
        val character = pattern[index]
        when {
            character == '\'' -> {
                index += 1
                val literal = StringBuilder()
                while (index < pattern.length) {
                    if (pattern[index] == '\'') {
                        if (index + 1 < pattern.length && pattern[index + 1] == '\'') {
                            literal.append('\'')
                            index += 2
                        } else {
                            index += 1
                            break
                        }
                    } else {
                        literal.append(pattern[index])
                        index += 1
                    }
                }
                addLiteral(literal.toString())
            }

            character in 'A'..'Z' || character in 'a'..'z' -> {
                var end = index + 1
                while (end < pattern.length && pattern[end] == character) end += 1
                tokens += DatePatternToken.Field(character, end - index)
                index = end
            }

            else -> {
                var end = index + 1
                while (
                    end < pattern.length &&
                    pattern[end] != '\'' &&
                    pattern[end] !in 'A'..'Z' &&
                    pattern[end] !in 'a'..'z'
                ) {
                    end += 1
                }
                addLiteral(pattern.substring(index, end))
                index = end
            }
        }
    }
    return tokens
}

private fun renderDatePattern(tokens: List<DatePatternToken>): String =
    buildString {
        for (token in tokens) {
            when (token) {
                is DatePatternToken.Field -> append(token.letter.toString().repeat(token.width))
                is DatePatternToken.Literal -> {
                    val needsQuotes =
                        token.text.any { it in 'A'..'Z' || it in 'a'..'z' || it == '\'' }
                    if (!needsQuotes) {
                        append(token.text)
                    } else {
                        append('\'')
                        for (character in token.text) {
                            if (character == '\'') append("''") else append(character)
                        }
                        append('\'')
                    }
                }
            }
        }
    }

private fun Char.isAscii(): Boolean = code < 128
