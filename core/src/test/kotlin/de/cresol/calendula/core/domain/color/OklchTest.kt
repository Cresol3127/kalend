package de.cresol.calendula.core.domain.color

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OklchTest {
    @Test
    fun `conversion matches Oklab published anchors`() {
        assertEquals(1f, oklchOf(0xFFFFFFFF.toInt()).lightness, 0.001f)
        assertEquals(0f, oklchOf(0xFF000000.toInt()).lightness, 0.001f)
        assertEquals(0.6280f, oklchOf(0xFFFF0000.toInt()).lightness, 0.001f)
    }

    @Test
    fun `neutral colors have no chroma`() {
        assertEquals(0f, oklchOf(0xFFFFFFFF.toInt()).chroma, 0.001f)
        assertEquals(0f, oklchOf(0xFF000000.toInt()).chroma, 0.001f)
        assertEquals(0f, oklchOf(0xFF808080.toInt()).chroma, 0.001f)
    }

    @Test
    fun `conversion round trips representative colors`() {
        for (argb in listOf(0xFFF4511E, 0xFF039BE5, 0xFF0B8043, 0xFF8E24AA, 0xFFFBD75B)) {
            val original = oklchOf(argb.toInt())
            val roundTripped = oklchOf(original.toArgb())

            assertEquals(original.lightness, roundTripped.lightness, 0.01f)
            assertEquals(original.chroma, roundTripped.chroma, 0.01f)
            assertEquals(original.hue, roundTripped.hue, 1f)
        }
    }

    @Test
    fun `out of gamut color preserves lightness and reduces chroma`() {
        val requested = Oklch(0.45f, 0.35f, 150f)
        val actual = oklchOf(requested.toArgb())

        assertEquals(requested.lightness, actual.lightness, 0.02f)
        assertTrue(actual.chroma < requested.chroma)
    }
}
