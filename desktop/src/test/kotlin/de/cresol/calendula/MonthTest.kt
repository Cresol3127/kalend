package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MonthTest {
    @Test
    fun `month cells stay as pills when at least 35 percent of title text fits`() {
        assertFalse(
            shouldCollapseMonthPillsToDots(
                pillTextWidthPx = 40f,
                fullTextWidthsPx = listOf(100f, 90f, 110f),
                cellHeightPx = 90f,
                minCellHeightForPillsPx = 58f,
            ),
        )
    }

    @Test
    fun `month cells collapse to dots when less than 35 percent of title text fits`() {
        assertTrue(
            shouldCollapseMonthPillsToDots(
                pillTextWidthPx = 30f,
                fullTextWidthsPx = listOf(100f, 120f),
                cellHeightPx = 90f,
                minCellHeightForPillsPx = 58f,
            ),
        )
    }

    @Test
    fun `month cells collapse to dots when cell height cannot fit a pill row`() {
        assertTrue(
            shouldCollapseMonthPillsToDots(
                pillTextWidthPx = 140f,
                fullTextWidthsPx = listOf(100f),
                cellHeightPx = 48f,
                minCellHeightForPillsPx = 58f,
            ),
        )
    }
}
