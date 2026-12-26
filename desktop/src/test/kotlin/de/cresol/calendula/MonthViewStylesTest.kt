package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

class MonthViewStylesTest {
    @Test
    fun `month view styles match the Android set and wording`() {
        assertEquals(
            listOf("PAGES", "CONTINUOUS", "DENSE", "SPLIT", "POPUP"),
            MonthViewStyle.entries.map { it.name },
        )
        assertEquals(
            listOf("Pages", "Scrolling months", "Seamless weeks", "Split", "Pop-up"),
            MonthViewStyle.entries.map { it.label },
        )
        assertEquals(
            "Each month sits under its own heading, with a little space setting it apart from the next.",
            MonthViewStyle.CONTINUOUS.summary,
        )
        assertEquals(
            "The weeks run on without a break, each month flowing straight into the next with no gap between them.",
            MonthViewStyle.DENSE.summary,
        )
        assertEquals(
            "One month fills the screen. Tap a day to see all of its events in a small window over the month.",
            MonthViewStyle.POPUP.summary,
        )
    }

    @Test
    fun `split summary describes both desktop panel positions`() {
        assertEquals(
            "Select a day to see its events to the right of the grid or, in narrower windows, below it.",
            MonthViewStyle.SPLIT.summary,
        )
    }

    @Test
    fun `continuous window centres on the selected month`() {
        assertEquals(
            listOf(
                YearMonth.of(2026, 11),
                YearMonth.of(2026, 12),
                YearMonth.of(2027, 1),
            ),
            continuousMonthRange(LocalDate.of(2026, 12, 15), radius = 1),
        )
    }

    @Test
    fun `month blocks align to the configured week start`() {
        val weeks = monthBlockDates(YearMonth.of(2026, 2), DayOfWeek.MONDAY, Locale.US)

        assertEquals(5, weeks.size)
        assertEquals(LocalDate.of(2026, 1, 26), weeks.first().first())
        assertEquals(LocalDate.of(2026, 2, 1), weeks.first().last())
        assertEquals(LocalDate.of(2026, 3, 1), weeks.last().last())
    }

    @Test
    fun `dense weeks run without gaps and include the selected date`() {
        val selected = LocalDate.of(2026, 12, 15)
        val weeks = denseWeekStarts(selected, DayOfWeek.MONDAY, Locale.US, radiusMonths = 1)

        assertEquals(LocalDate.of(2026, 10, 26), weeks.first())
        val followed = weeks.zipWithNext().first { it.first == LocalDate.of(2026, 12, 7) }
        assertEquals(
            7L,
            java.time.temporal.ChronoUnit.DAYS
                .between(followed.first, followed.second),
        )
        assertEquals(
            true,
            weeks.any { week -> !selected.isBefore(week) && selected.isBefore(week.plusDays(7)) },
        )
    }
}
