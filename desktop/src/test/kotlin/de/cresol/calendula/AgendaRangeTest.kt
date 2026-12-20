package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

class AgendaRangeTest {
    @Test
    fun `dayCount computes calendar aligned and rolling spans accurately`() {
        val thursday = LocalDate.of(2026, 11, 26)

        assertEquals(1, AgendaRange.Day.dayCount(thursday, DayOfWeek.SUNDAY))
        assertEquals(7, AgendaRange.Week.dayCount(thursday, DayOfWeek.SUNDAY))
        assertEquals(30, AgendaRange.Month.dayCount(thursday, DayOfWeek.SUNDAY))
        // Thu..Sat when week starts Sunday = 3 days (Nov 26..28)
        assertEquals(3, AgendaRange.ThisWeek.dayCount(thursday, DayOfWeek.SUNDAY))
        // Thu..Sun when week starts Monday = 4 days (Nov 26..29)
        assertEquals(4, AgendaRange.ThisWeek.dayCount(thursday, DayOfWeek.MONDAY))
        // Nov 26..30 = 5 days
        assertEquals(5, AgendaRange.ThisMonth.dayCount(thursday, DayOfWeek.SUNDAY))
        assertEquals(14, AgendaRange.Custom(14).dayCount(thursday, DayOfWeek.SUNDAY))
        assertEquals(365, AgendaRange.Custom(999).dayCount(thursday, DayOfWeek.SUNDAY))
    }

    @Test
    fun `storageValue and parseAgendaRange round trip and migrate legacy days`() {
        listOf(
            AgendaRange.Day,
            AgendaRange.ThisWeek,
            AgendaRange.ThisMonth,
            AgendaRange.Week,
            AgendaRange.Month,
            AgendaRange.Custom(45),
        ).forEach { range ->
            assertEquals(range, parseAgendaRange(range.storageValue()))
        }
        assertEquals(AgendaRange.Week, parseAgendaRange(null, legacyRangeDays = 6))
        assertEquals(AgendaRange.Month, parseAgendaRange(null, legacyRangeDays = 29))
        assertEquals(AgendaRange.Custom(14), parseAgendaRange(null, legacyRangeDays = 13))
    }

    @Test
    fun `agendaRangeSpanSummary formats single day and multi day spans`() {
        val start = LocalDate.of(2026, 11, 26)
        assertEquals(
            "Nov 26, 2026",
            agendaRangeSpanSummary(AgendaRange.Day, start, start, Locale.US),
        )
        assertEquals(
            "Nov 26 – Nov 28, 2026",
            agendaRangeSpanSummary(AgendaRange.ThisWeek, start, LocalDate.of(2026, 11, 28), Locale.US),
        )
        assertEquals(
            "Nov 26 – Dec 25, 2026",
            agendaRangeSpanSummary(AgendaRange.Month, start, LocalDate.of(2026, 12, 25), Locale.US),
        )
    }
}
