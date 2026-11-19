package de.cresol.calendula.core.domain.color

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EventToneTest {
    @Test
    fun `warm event fills use light ink and retain distinct hues`() {
        val hues = (0 until 360 step 15).map { Oklch(0.65f, 0.2f, it.toFloat()).toArgb() }
        val tones = hues.map { eventTone(it, dark = true, harmonise = true) }

        assertTrue(tones.all { it.onContainer == 0xFFFFFFFF.toInt() })
        assertEquals(hues.size, tones.map(EventTone::container).toSet().size)
    }

    @Test
    fun `pale calendar colors remain pale with dark ink`() {
        for (pale in listOf(0xFFF6BF26, 0xFFFFF8DC, 0xFFF0E68C, 0xFFFFFFFF)) {
            val tone = eventTone(pale.toInt(), dark = false, harmonise = true)

            assertTrue(oklchOf(tone.container).lightness > 0.8f)
            assertEquals(0xFF000000.toInt(), tone.onContainer)
        }
    }

    @Test
    fun `warm mid colors use white ink`() {
        for (warm in listOf(0xFFF4511E, 0xFFE67C73, 0xFFD50000, 0xFFE65100)) {
            val tone = eventTone(warm.toInt(), dark = false, harmonise = true)

            assertTrue(oklchOf(tone.container).lightness < 0.6f)
            assertEquals(0xFFFFFFFF.toInt(), tone.onContainer)
        }
    }

    @Test
    fun `grey stays grey and raw mode preserves provider colors`() {
        val grey = eventTone(0xFF808080.toInt(), dark = true, harmonise = true)
        val raw = 0xFFF4511E.toInt()
        val unharmonised = eventTone(raw, dark = false, harmonise = false)

        assertTrue(oklchOf(grey.container).chroma < 0.01f)
        assertEquals(raw, unharmonised.container)
        assertEquals(raw, unharmonised.accent)
    }
}
