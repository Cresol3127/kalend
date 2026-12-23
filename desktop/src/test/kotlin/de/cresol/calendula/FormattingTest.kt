package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.Locale

class FormattingTest {
    private val date = LocalDate.of(2026, 11, 26)
    private val month = YearMonth.of(2026, 11)
    private val czech = Locale.forLanguageTag("cs-CZ")
    private val uk = Locale.forLanguageTag("en-GB")

    @Test
    fun `month and weekday names use the passed locale`() {
        assertEquals("Nov", formatMonthName(month, Locale.US, abbreviated = true))
        assertEquals("November", formatMonthName(month, Locale.US))
        assertEquals("Nov.", formatMonthName(month, Locale.GERMANY, abbreviated = true))
        assertEquals("November", formatMonthName(month, Locale.GERMANY))
        assertEquals("lis", formatMonthName(month, czech, abbreviated = true))
        assertEquals("listopadu", formatMonthName(month, czech))
        assertEquals("Nov", formatMonthName(month, uk, abbreviated = true))
        assertEquals("November", formatMonthName(month, uk))

        assertEquals("Thu", formatWeekdayShort(DayOfWeek.THURSDAY, Locale.US))
        assertEquals("Do.", formatWeekdayShort(DayOfWeek.THURSDAY, Locale.GERMANY))
        assertEquals("čt", formatWeekdayShort(DayOfWeek.THURSDAY, czech))
        assertEquals("Thu", formatWeekdayShort(DayOfWeek.THURSDAY, uk))
    }

    @Test
    fun `short dates follow locale month and day order and abbreviate month names`() {
        // Month-first for US, day-first for Germany, Czechia, and the UK.
        assertEquals("Nov 26, 2026", formatMonthDayYear(date, Locale.US))
        assertEquals("26. Nov. 2026", formatMonthDayYear(date, Locale.GERMANY))
        assertEquals("26. lis 2026", formatMonthDayYear(date, czech))
        assertEquals("26 Nov 2026", formatMonthDayYear(date, uk))

        assertEquals("Nov 26", formatMonthDay(date, Locale.US))
        assertEquals("26. Nov.", formatMonthDay(date, Locale.GERMANY))
        assertEquals("26. lis", formatMonthDay(date, czech))
        assertEquals("26 Nov", formatMonthDay(date, uk))
    }

    @Test
    fun `weekday dates and long dates follow the passed locale`() {
        assertEquals("Thu, Nov 26", formatWeekdayMonthDay(date, Locale.US))
        assertEquals("Do., 26. Nov.", formatWeekdayMonthDay(date, Locale.GERMANY))
        assertEquals("čt 26. lis", formatWeekdayMonthDay(date, czech))
        assertEquals("Thu, 26 Nov", formatWeekdayMonthDay(date, uk))

        assertEquals("Thu, Nov 26, 2026", formatWeekdayMonthDayYear(date, Locale.US))
        assertEquals("Do., 26. Nov. 2026", formatWeekdayMonthDayYear(date, Locale.GERMANY))
        assertEquals("čt 26. lis 2026", formatWeekdayMonthDayYear(date, czech))
        assertEquals("Thu, 26 Nov 2026", formatWeekdayMonthDayYear(date, uk))

        assertEquals("Thursday, November 26, 2026", formatLongDate(date, Locale.US))
        assertEquals("Donnerstag, 26. November 2026", formatLongDate(date, Locale.GERMANY))
        assertEquals("čtvrtek 26. listopadu 2026", formatLongDate(date, czech))
        assertEquals("Thursday, 26 November 2026", formatLongDate(date, uk))
    }

    @Test
    fun `month year labels keep locale order and abbreviations`() {
        assertEquals("November 2026", formatMonthYear(month, Locale.US))
        assertEquals("Nov 2026", formatMonthYear(month, Locale.US, abbreviated = true))
        assertEquals("November 2026", formatMonthYear(month, Locale.GERMANY))
        assertEquals("Nov. 2026", formatMonthYear(month, Locale.GERMANY, abbreviated = true))
        assertEquals("listopadu 2026", formatMonthYear(month, czech))
        assertEquals("lis 2026", formatMonthYear(month, czech, abbreviated = true))
        assertEquals("November 2026", formatMonthYear(month, uk))
        assertEquals("Nov 2026", formatMonthYear(month, uk, abbreviated = true))
    }

    @Test
    fun `first day of week follows system locale`() {
        val systemWeekStart = CalendulaPreferences(weekStart = WeekStartOption.SYSTEM)

        assertEquals(DayOfWeek.SUNDAY, systemWeekStart.weekStartDay(Locale.US))
        assertEquals(DayOfWeek.MONDAY, systemWeekStart.weekStartDay(Locale.GERMANY))
        assertEquals(DayOfWeek.MONDAY, systemWeekStart.weekStartDay(czech))
        assertEquals(DayOfWeek.MONDAY, systemWeekStart.weekStartDay(uk))

        assertEquals(LocalDate.of(2026, 11, 22), weekDates(date, null, Locale.US).first())
        assertEquals(LocalDate.of(2026, 11, 23), weekDates(date, null, Locale.GERMANY).first())
        assertEquals(LocalDate.of(2026, 11, 23), weekDates(date, null, czech).first())
        assertEquals(LocalDate.of(2026, 11, 23), weekDates(date, null, uk).first())
    }

    @Test
    fun `12 or 24 hour fallback and clock labels follow the passed locale`() {
        val systemClock = CalendulaPreferences(timeFormat = TimeFormatOption.SYSTEM)

        assertFalse(systemUses24HourFormat(Locale.US))
        assertTrue(systemUses24HourFormat(Locale.GERMANY))
        assertTrue(systemUses24HourFormat(czech))
        assertTrue(systemUses24HourFormat(uk))
        assertFalse(systemClock.use24HourFormat(Locale.US))
        assertTrue(systemClock.use24HourFormat(Locale.GERMANY))
        assertFalse(
            CalendulaPreferences(timeFormat = TimeFormatOption.TWELVE_HOUR)
                .use24HourFormat(Locale.GERMANY),
        )
        assertTrue(
            CalendulaPreferences(timeFormat = TimeFormatOption.TWENTY_FOUR_HOUR)
                .use24HourFormat(Locale.US),
        )

        val time = LocalTime.of(13, 5)
        assertEquals("1:05 PM", formatClockTime(time, false, Locale.US))
        assertEquals("1:05 PM", formatClockTime(time, false, Locale.GERMANY))
        assertEquals("1:05 pm", formatClockTime(time, false, uk))
        assertEquals("1:05 odp.", formatClockTime(time, false, czech))
        assertEquals("13:05", formatClockTime(time, true, Locale.US))
    }

    @Test
    fun `settings format locale label uses the passed locale`() {
        assertEquals("English (United States) · en-US", formatLocaleLabel(Locale.US))
        assertEquals("Deutsch (Deutschland) · de-DE", formatLocaleLabel(Locale.GERMANY))
        assertEquals("Čeština (Česko) · cs-CZ", formatLocaleLabel(czech))
        assertEquals("English (United Kingdom) · en-GB", formatLocaleLabel(uk))
    }
}
