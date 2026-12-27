package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DisplayScaleAndScrollTest {
    @Test
    fun `parses Hyprland focused monitor scale`() {
        val json =
            """
            [
              {"id": 0, "name": "HDMI-A-1", "scale": 1.00, "focused": false},
              {"id": 1, "name": "eDP-1", "scale": 1.50, "focused": true}
            ]
            """.trimIndent()
        assertEquals(1.5f, DisplayScaleDetector.parseHyprlandMonitorScale(json))
    }

    @Test
    fun `parses Sway focused output scale`() {
        val json = """[{"name":"eDP-1","active":true,"focused":true,"scale":1.75}]"""
        assertEquals(1.75f, DisplayScaleDetector.parseSwayOutputScale(json))
    }

    @Test
    fun `parses Xft dpi scale`() {
        assertEquals(1.5f, DisplayScaleDetector.parseXftDpiScale("Xft.dpi:\t144\n"))
        assertNull(DisplayScaleDetector.parseXftDpiScale("Xft.dpi: 96\n"))
    }

    @Test
    fun `parses GNOME and KDE scale factors`() {
        assertEquals(2.0f, DisplayScaleDetector.parseGnomeScale("uint32 2", "1.0"))
        assertEquals(1.25f, DisplayScaleDetector.parseGnomeScale("uint32 0", "1.25"))
        assertEquals(1.5f, DisplayScaleDetector.parseKdeScaleFactor("[KScreen]\nScaleFactor=1.5\n"))
    }

    @Test
    fun `infers HiDPI scale from display metrics when compositor scale is unavailable`() {
        assertEquals(1.5f, DisplayScaleDetector.inferScaleFromDisplayMetrics(2560, 1600, 96))
        assertEquals(2.0f, DisplayScaleDetector.inferScaleFromDisplayMetrics(3840, 2160, 96))
        assertNull(DisplayScaleDetector.inferScaleFromDisplayMetrics(1920, 1080, 96))
        assertEquals(1.5f, DisplayScaleDetector.inferScaleFromDisplayMetrics(1920, 1080, 144))
    }

    @Test
    fun `resolves effective UI scale with explicit override and preference precedence`() {
        assertEquals(
            1.75f,
            resolveEffectiveUiScale(
                explicitOverride = 1.75f,
                preference = DisplayScaleOption.SCALE_125,
                detectedScale = 1.5f,
                awtDensity = 1.0f,
            ),
        )
        assertEquals(
            1.25f,
            resolveEffectiveUiScale(
                explicitOverride = null,
                preference = DisplayScaleOption.SCALE_125,
                detectedScale = 1.5f,
                awtDensity = 1.0f,
            ),
        )
        assertEquals(
            1.5f,
            resolveEffectiveUiScale(
                explicitOverride = null,
                preference = DisplayScaleOption.AUTO,
                detectedScale = 1.5f,
                awtDensity = 1.0f,
            ),
        )
        assertNull(
            resolveEffectiveUiScale(
                explicitOverride = null,
                preference = DisplayScaleOption.AUTO,
                detectedScale = 1.5f,
                awtDensity = 2.0f,
            ),
        )
    }

    @Test
    fun `discrete mouse wheel scroll flips one page immediately`() {
        assertEquals(0f to 1, accumulateScrollPage(0f, 1.0f))
        assertEquals(0f to -1, accumulateScrollPage(0f, -1.0f))
    }

    @Test
    fun `smooth trackpad scroll accumulates to threshold and resets on direction reversal`() {
        val (acc1, dir1) = accumulateScrollPage(0f, 0.6f)
        assertEquals(0, dir1)
        assertEquals(0.6f, acc1)

        val (acc2, dir2) = accumulateScrollPage(acc1, 0.6f)
        assertEquals(0, dir2)
        assertEquals(1.2f, acc2, 0.001f)

        val (acc3, dir3) = accumulateScrollPage(acc2, 0.4f)
        assertEquals(1, dir3)
        assertEquals(0f, acc3)

        val (accRev, dirRev) = accumulateScrollPage(1.1f, -0.5f)
        assertEquals(0, dirRev)
        assertEquals(-0.5f, accRev, 0.001f)
    }

    @Test
    fun `shortcut list documents Ctrl plus Slash`() {
        val allShortcuts = kalendShortcutGroups.flatMap { it.items }
        assertTrue(allShortcuts.any { it.keys == listOf("Ctrl", "/") })
    }
}
