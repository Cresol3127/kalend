package de.cresol.calendula

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TypographyTest {
    @Test
    fun `font choices preserve the weight hierarchy`() {
        for (heading in AppFont.entries) {
            for (body in AppFont.entries) {
                val type = calendulaTypography(heading, body)
                assertEquals(heading.fontFamily(), type.headlineMedium.fontFamily)
                assertEquals(body.fontFamily(), type.bodyLarge.fontFamily)
                assertEquals(FontWeight.Normal, type.headlineMedium.fontWeight)
                assertEquals(FontWeight.Normal, type.titleLarge.fontWeight)
                assertEquals(FontWeight.Normal, type.bodyLarge.fontWeight)
                assertEquals(body.fontFamily(), type.pickerOption.fontFamily)
                assertEquals(FontWeight.Normal, type.pickerOption.fontWeight)
                assertEquals(16.sp, type.pickerOption.fontSize)
                assertEquals(FontWeight.Medium, type.labelLarge.fontWeight)
                assertEquals(FontWeight.Medium, type.titleMedium.fontWeight)
                assertEquals(FontWeight.Medium, type.labelSmall.fontWeight)
                val time = type.labelSmall.eventTime()
                assertEquals(FontWeight.Normal, time.fontWeight)
                assertEquals(0.sp, time.letterSpacing)
                assertEquals(body.fontFamily(), time.fontFamily)
                assertEquals(type.labelSmall.fontSize, time.fontSize)
            }
        }
    }

    @Test
    fun `month chips only lighten the time prefix`() {
        val label = eventChipLabel("Coffee", "9:30 AM", Color.Black)
        assertEquals("9:30 AM Coffee", label.text)
        val span = label.spanStyles.single()
        assertEquals(0, span.start)
        assertEquals(7, span.end)
        assertEquals(FontWeight.Normal, span.item.fontWeight)
        assertEquals(0.sp, span.item.letterSpacing)
        assertEquals(Color.Black.copy(alpha = 0.8f), span.item.color)
        val untimed = eventChipLabel("Workshop", null, Color.Black)
        assertEquals("Workshop", untimed.text)
        assertTrue(untimed.spanStyles.isEmpty())
    }

    @Test
    fun `custom font roles use supplied families for headings and body`() {
        val type =
            calendulaTypography(
                headingFont = AppFont.CUSTOM,
                bodyFont = AppFont.CUSTOM,
                headingCustomFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                bodyCustomFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            )
        assertEquals(androidx.compose.ui.text.font.FontFamily.Serif, type.headlineMedium.fontFamily)
        assertEquals(androidx.compose.ui.text.font.FontFamily.Monospace, type.bodyLarge.fontFamily)
        assertEquals(androidx.compose.ui.text.font.FontFamily.Monospace, type.pickerOption.fontFamily)
    }
}
