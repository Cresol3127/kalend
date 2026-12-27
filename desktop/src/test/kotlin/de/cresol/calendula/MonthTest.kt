package de.cresol.calendula

import androidx.compose.ui.unit.dp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MonthTest {
    @Test
    fun `wide split month keeps the day panel on the right even when it fits below`() {
        assertEquals(MonthPanelPlacement.RIGHT, monthPanelPlacement(1440.dp, 450.dp))
        assertEquals(MonthPanelPlacement.RIGHT, monthPanelPlacement(1120.dp, 240.dp))
        assertEquals(MonthPanelPlacement.RIGHT, monthPanelPlacement(1120.dp, 100.dp))
    }

    @Test
    fun `narrow split month puts the panel below only when both minimums fit`() {
        assertEquals(MonthPanelPlacement.BELOW, monthPanelPlacement(1119.dp, 450.dp))
        assertEquals(MonthPanelPlacement.BELOW, monthPanelPlacement(320.dp, 240.dp))
        assertEquals(MonthPanelPlacement.HIDDEN, monthPanelPlacement(319.dp, 450.dp))
        assertEquals(MonthPanelPlacement.HIDDEN, monthPanelPlacement(1119.dp, 239.dp))
    }

    @Test
    fun `portrait day panel targets 45 percent of the available height`() {
        assertEquals(
            450.dp,
            portraitMonthDayPanelHeight(
                availableHeight = 1000.dp,
                gridHeight = 326.dp,
                handleHeight = 24.dp,
                minPanelHeight = 240.dp,
            ),
        )
    }

    @Test
    fun `portrait day panel keeps its minimum height on shorter windows`() {
        assertEquals(
            240.dp,
            portraitMonthDayPanelHeight(
                availableHeight = 500.dp,
                gridHeight = 100.dp,
                handleHeight = 24.dp,
                minPanelHeight = 240.dp,
            ),
        )
    }

    @Test
    fun `portrait day panel stays within remaining height when the window cannot fit both`() {
        assertEquals(
            150.dp,
            portraitMonthDayPanelHeight(
                availableHeight = 500.dp,
                gridHeight = 326.dp,
                handleHeight = 24.dp,
                minPanelHeight = 240.dp,
            ),
        )
    }

    @Test
    fun `portrait day panel caps at the height left after the natural month grid`() {
        assertEquals(
            250.dp,
            portraitMonthDayPanelHeight(
                availableHeight = 600.dp,
                gridHeight = 326.dp,
                handleHeight = 24.dp,
                minPanelHeight = 240.dp,
            ),
        )
    }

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

    @Test
    fun `right day panel scales up on wide windows while keeping grid room`() {
        assertEquals(460.89f, rightMonthDayPanelWidth(1707.dp, 380f).value, 0.5f)
        assertEquals(380.dp, rightMonthDayPanelWidth(1280.dp, 380f))
        assertEquals(380.dp, rightMonthDayPanelWidth(1120.dp, 380f))
        assertEquals(480.dp, rightMonthDayPanelWidth(2200.dp, 380f))
    }
}
