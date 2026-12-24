package de.cresol.calendula.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

class SimpleRecurrenceTest {
    @Test
    fun `parses the picker shapes and rejects rules with unmodelled parts`() {
        val weekly =
            parseSimpleRecurrence(
                "RRULE:FREQ=WEEKLY;INTERVAL=2;BYDAY=TU,TH;COUNT=5",
                ZoneId.of("Europe/Berlin"),
            )
        assertEquals(
            SimpleRecurrence(
                freq = RecurrenceFreq.Weekly,
                interval = 2,
                end = RecurrenceEnd.Count(5),
                byDays = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY),
            ),
            weekly,
        )
        val monthly =
            parseSimpleRecurrence(
                "FREQ=MONTHLY;BYDAY=2TU;UNTIL=20261231T225959Z",
                ZoneId.of("Europe/Berlin"),
            )
        assertEquals(
            SimpleRecurrence(
                freq = RecurrenceFreq.Monthly,
                end = RecurrenceEnd.Until(LocalDate.of(2026, 12, 31)),
                monthlyWeekday = MonthlyWeekday(2, DayOfWeek.TUESDAY),
            ),
            monthly,
        )

        assertNull(parseSimpleRecurrence("FREQ=WEEKLY;BYDAY=MO,WE;BYMONTHDAY=1"))
        assertNull(parseSimpleRecurrence("FREQ=MONTHLY;BYDAY=2TU,4TH"))
        assertNull(parseSimpleRecurrence("FREQ=DAILY;COUNT=3;UNTIL=20261231"))
        assertNull(parseSimpleRecurrence("FREQ=YEARLY;BYMONTH=3"))
    }

    @Test
    fun `renders rules and writes until at the end of the local day in utc`() {
        val rule =
            SimpleRecurrence(
                freq = RecurrenceFreq.Monthly,
                interval = 3,
                end = RecurrenceEnd.Until(LocalDate.of(2026, 12, 31)),
                monthlyWeekday = MonthlyWeekday(-1, DayOfWeek.FRIDAY),
            )

        assertEquals(
            "FREQ=MONTHLY;INTERVAL=3;BYDAY=-1FR;UNTIL=20261231T225959Z",
            rule.toRRule(ZoneId.of("Europe/Berlin")),
        )
        assertEquals(
            "FREQ=WEEKLY;BYDAY=MO,TH;COUNT=4",
            SimpleRecurrence(
                RecurrenceFreq.Weekly,
                end = RecurrenceEnd.Count(4),
                byDays = setOf(DayOfWeek.THURSDAY, DayOfWeek.MONDAY),
            ).toRRule(),
        )
    }

    @Test
    fun `previews occurrences using start as first and skipping missing days`() {
        val start = LocalDate.of(2026, 1, 31)
        val monthly =
            SimpleRecurrence(
                RecurrenceFreq.Monthly,
                end = RecurrenceEnd.Count(4),
            )
        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 31),
                LocalDate.of(2026, 3, 31),
                LocalDate.of(2026, 5, 31),
                LocalDate.of(2026, 7, 31),
            ),
            monthly.upcomingOccurrences(start, limit = 10),
        )

        val weekly =
            SimpleRecurrence(
                RecurrenceFreq.Weekly,
                end = RecurrenceEnd.Count(4),
                byDays = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY),
            )
        assertEquals(
            listOf(
                LocalDate.of(2026, 11, 3),
                LocalDate.of(2026, 11, 5),
                LocalDate.of(2026, 11, 10),
                LocalDate.of(2026, 11, 12),
            ),
            weekly.upcomingOccurrences(LocalDate.of(2026, 11, 3), limit = 10),
        )

        val fifthFriday = MonthlyWeekday(5, DayOfWeek.FRIDAY)
        assertTrue(fifthFriday.firstOnOrAfter(LocalDate.of(2026, 11, 1)).let { it.year > 2026 || it.monthValue > 11 })
        assertTrue(
            occurrencesSpanYears(
                listOf(LocalDate.of(2026, 12, 31)),
                LocalDate.of(2027, 1, 1),
            ),
        )
    }
}
