package de.cresol.calendula

import androidx.compose.ui.unit.dp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

class TimelineScaleTest {
    @Test
    fun `hour height resolves presets fit day custom and visible hours`() {
        val viewport = 600.dp
        assertEquals(40.dp, TimelineScale.Compact.hourHeight(viewport))
        assertEquals(56.dp, TimelineScale.Regular.hourHeight(viewport))
        assertEquals(80.dp, TimelineScale.Comfortable.hourHeight(viewport))
        assertEquals(25.dp, TimelineScale.FitDay.hourHeight(viewport))
        assertEquals(24.dp, TimelineScale.FitDay.hourHeight(300.dp))
        assertEquals(96.dp, TimelineScale.FitDay.hourHeight(4000.dp))

        val minimum = fillHourHeight(viewport)
        assertEquals(minimum, TimelineScale.Custom(10.dp).hourHeight(viewport))
        assertEquals(144.dp, TimelineScale.Custom(144.dp).hourHeight(viewport))
        assertEquals(240.dp, TimelineScale.Custom(500.dp).hourHeight(viewport))

        assertEquals(120.dp, TimelineScale.FitHours(7, 12).hourHeight(viewport))
        assertEquals(240.dp, TimelineScale.FitHours(7, 9).hourHeight(1200.dp))
        assertEquals(25.dp, TimelineScale.FitHours(0, 24).hourHeight(viewport))
    }

    @Test
    fun `storage values round trip and accept legacy enum names`() {
        assertEquals(TimelineScale.Regular, parseTimelineScale("REGULAR"))
        assertEquals(TimelineScale.Comfortable, parseTimelineScale("COMFORTABLE"))
        assertEquals(TimelineScale.FitDay, parseTimelineScale("FitDay"))
        assertEquals(TimelineScale.Custom(88.dp), parseTimelineScale("custom:88.0"))
        assertEquals(TimelineScale.FitHours(7, 22), parseTimelineScale("hours:7-22"))
        assertNull(parseTimelineScale("nonsense"))
        assertNull(parseTimelineScale(null))
        assertEquals("custom:88.0", TimelineScale.Custom(88.dp).storageValue())
        assertEquals("hours:9-17", TimelineScale.FitHours(9, 17).storageValue())
    }

    @Test
    fun `visible hours clamp its range and offer valid options`() {
        assertEquals(TimelineHours.of(true, 7, 22), TimelineHours(true, 7, 22))
        assertEquals(TimelineHours(true, 0, 2), TimelineHours.of(true, -4, 1))
        assertEquals(TimelineHours(true, 22, 24), TimelineHours.of(true, 23, 99))
        assertEquals((0..20).toList(), TimelineHours.startOptions(22))
        assertEquals((9..24).toList(), TimelineHours.endOptions(7))
    }

    @Test
    fun `zoom clamps to viewport fill and max height while preserving the pointer anchor`() {
        assertEquals(600f, pinchedHourHeightPx(100f, 600f, 2000f))
        assertEquals(1000f, pinchedHourHeightPx(1500f, 25f, 1000.4f))
        assertEquals(120f, pinchedHourHeightPx(120.4f, 25f, 1000f))

        assertEquals(420f, anchoredScroll(240f, 120f, 40f, 60f))
        assertEquals(100f, anchoredScroll(100f, 100f, 0f, 80f))
        assertTrue(zoomFactorForWheel(-1f) > 1f)
        assertTrue(zoomFactorForWheel(1f) < 1f)
        assertEquals(1f, zoomFactorForWheel(0f))
        assertEquals(332f, zoomedHourHeightPx(100f, -100f, 25f, 2000f))
        assertEquals(25f, zoomedHourHeightPx(10f, 100f, 25f, 2000f))
        val zoomed = zoomedHourHeightPx(80f, -2f, 25f, 240f)
        assertTrue(abs(zoomed - 80f * zoomFactorForWheel(-2f)) < 1f)
    }

    @Test
    fun `start hour scroll maps into the laid out range`() {
        assertNull(startHourScroll(0, 0f, 7, 25f))
        assertNull(startHourScroll(Int.MAX_VALUE, 600f, 7, 25f))
        assertNull(startHourScroll(1200, 600f, 7, 50f))
        assertEquals(175, startHourScroll(300, 300f, 7, 25f))
        assertEquals(300, startHourScroll(300, 300f, 23, 25f))
    }

    @Test
    fun `page swipe accumulates until the threshold and reports direction`() {
        assertEquals(-30f to 0, accumulatePageSwipe(0f, -30f, PAGE_SWIPE_THRESHOLD_PX))
        assertEquals(-60f to 0, accumulatePageSwipe(-30f, -30f, PAGE_SWIPE_THRESHOLD_PX))
        assertEquals(0f to 1, accumulatePageSwipe(-60f, -10f, PAGE_SWIPE_THRESHOLD_PX))
        assertEquals(70f to 0, accumulatePageSwipe(50f, 20f, TRACKPAD_PAGE_THRESHOLD_PX))
        assertEquals(0f to -1, accumulatePageSwipe(70f, 20f, TRACKPAD_PAGE_THRESHOLD_PX))
        assertEquals(20f to 0, accumulatePageSwipe(-40f, 60f, PAGE_SWIPE_THRESHOLD_PX))
    }
}
