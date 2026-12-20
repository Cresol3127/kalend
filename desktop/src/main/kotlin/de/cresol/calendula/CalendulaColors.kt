package de.cresol.calendula

import androidx.compose.ui.graphics.Color
import de.cresol.calendula.core.domain.color.eventTone

/**
 * Calendula's calendar swatches, mirrored from the Android app's
 * `CalendarColorPalette`. The source submodule and MIT attribution are in
 * `upstream/calendula` and `NOTICE`.
 */
internal object CalendulaCalendarPalette {
    val Mauve = Color(0xFF7A5C6B)
    val Red = Color(0xFFD7484A)
    val Orange = Color(0xFFE8743B)
    val Amber = Color(0xFFE0A32E)
    val Olive = Color(0xFF7CA83E)
    val Green = Color(0xFF35A06A)
    val Teal = Color(0xFF19938C)
    val Cyan = Color(0xFF2A9BC4)
    val Blue = Color(0xFF3C74C8)
    val Indigo = Color(0xFF6A5CC0)
    val Purple = Color(0xFF9455B8)
    val Pink = Color(0xFFC94F8E)

    val all =
        listOf(
            Mauve,
            Red,
            Orange,
            Amber,
            Olive,
            Green,
            Teal,
            Cyan,
            Blue,
            Indigo,
            Purple,
            Pink,
        )
}

internal data class CalendarEventColors(
    val container: Color,
    val onContainer: Color,
    val accent: Color,
)

/**
 * Paints a published Calendula hue through the upstream event-tone helper.
 * The F-Droid build keeps the raw, vibrant containers with crisp white text,
 * so harmonisation is disabled for containers while dark-mode surface accents
 * raise lightness for contrast.
 */
internal fun calendarEventColors(
    color: Color,
    dark: Boolean,
    harmonise: Boolean = false,
): CalendarEventColors {
    val tone = eventTone(color.toArgbInt(), dark, harmonise = harmonise)
    return CalendarEventColors(
        container = colorFromArgb(tone.container),
        onContainer = colorFromArgb(tone.onContainer),
        accent = calendarAccentColor(color, dark, harmonise),
    )
}

/** Resolves a calendar's surface accent color, lifting dark-mode lightness for contrast. */
internal fun calendarAccentColor(
    color: Color,
    dark: Boolean,
    harmonise: Boolean = false,
): Color = colorFromArgb(eventTone(color.toArgbInt(), dark, harmonise = dark || harmonise).accent)

private fun Color.toArgbInt(): Int =
    (alpha * 255f).toInt().coerceIn(0, 255).shl(24) or
        ((red * 255f).toInt().coerceIn(0, 255).shl(16)) or
        ((green * 255f).toInt().coerceIn(0, 255).shl(8)) or
        (blue * 255f).toInt().coerceIn(0, 255)

private fun colorFromArgb(argb: Int): Color =
    Color(
        red = ((argb shr 16) and 0xFF) / 255f,
        green = ((argb shr 8) and 0xFF) / 255f,
        blue = (argb and 0xFF) / 255f,
        alpha = ((argb shr 24) and 0xFF) / 255f,
    )
