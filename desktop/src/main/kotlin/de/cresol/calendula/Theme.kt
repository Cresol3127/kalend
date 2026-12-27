package de.cresol.calendula

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

// Calendula's static schemes override Material surface & container roles cleanly so
// Compose's default baseline purple never leaks into chips or grouped settings cards.
internal val LightCalendulaScheme =
    lightColorScheme(
        primary = Color(0xFF3B5364),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFCBE6FA),
        onPrimaryContainer = Color(0xFF001E2E),
        secondary = Color(0xFF526070),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD6E4F0),
        onSecondaryContainer = Color(0xFF101D2A),
        tertiary = Color(0xFF635A70),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFE9DFF8),
        onTertiaryContainer = Color(0xFF1F182B),
        background = Color(0xFFFBFCFE),
        onBackground = Color(0xFF191C1F),
        surface = Color(0xFFFBFCFE),
        onSurface = Color(0xFF191C1F),
        surfaceVariant = Color(0xFFDEE3EA),
        onSurfaceVariant = Color(0xFF42474E),
        outline = Color(0xFF72787F),
        outlineVariant = Color(0xFFC2C7CE),
        surfaceDim = Color(0xFFDBDDE0),
        surfaceBright = Color(0xFFFBFCFE),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF4F6F9),
        surfaceContainer = Color(0xFFEEF1F4),
        surfaceContainerHigh = Color(0xFFE8EBEF),
        surfaceContainerHighest = Color(0xFFE2E5E9),
    )

internal val DarkCalendulaScheme =
    darkColorScheme(
        primary = Color(0xFFA3CBE2),
        onPrimary = Color(0xFF003348),
        primaryContainer = Color(0xFF21495F),
        onPrimaryContainer = Color(0xFFCBE6FA),
        secondary = Color(0xFFB9C8DA),
        onSecondary = Color(0xFF243240),
        secondaryContainer = Color(0xFF344555),
        onSecondaryContainer = Color(0xFFD6E4F0),
        tertiary = Color(0xFFCDC2DB),
        onTertiary = Color(0xFF342C41),
        tertiaryContainer = Color(0xFF4B4258),
        onTertiaryContainer = Color(0xFFE9DFF8),
        background = Color(0xFF101316),
        onBackground = Color(0xFFE1E3E6),
        surface = Color(0xFF101316),
        onSurface = Color(0xFFE1E3E6),
        surfaceVariant = Color(0xFF41474D),
        onSurfaceVariant = Color(0xFFC1C7CE),
        outline = Color(0xFF8B9198),
        outlineVariant = Color(0xFF41474D),
        surfaceDim = Color(0xFF101316),
        surfaceBright = Color(0xFF36393C),
        surfaceContainerLowest = Color(0xFF0B0E11),
        surfaceContainerLow = Color(0xFF171B1E),
        surfaceContainer = Color(0xFF1B2024),
        surfaceContainerHigh = Color(0xFF252A2F),
        surfaceContainerHighest = Color(0xFF30353B),
    )

internal val PureBlackCalendulaScheme =
    DarkCalendulaScheme.copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0C0E10),
        surfaceContainer = Color(0xFF121518),
        surfaceContainerHigh = Color(0xFF191D21),
        surfaceContainerHighest = Color(0xFF22272C),
    )

internal fun gtkColorScheme(
    darkTheme: Boolean,
    palette: GtkThemePalette,
): ColorScheme {
    val fallbackBackdrop = if (darkTheme) Color(0xFF1D2021) else Color(0xFFFAFAFA)
    val windowBg = palette.windowBg.toOpaqueOver(fallbackBackdrop)
    val paletteIsDark = relativeLuminance(windowBg) < 0.5f
    val windowFg = palette.windowFg.toOpaqueOver(windowBg)
    val cardBg = palette.cardBg.toOpaqueOver(windowBg)
    val popoverBg = palette.popoverBg.toOpaqueOver(windowBg)
    val primary = palette.accent.toOpaqueOver(windowBg)
    val onPrimary = palette.accentFg.toOpaqueOver(primary)
    val primaryContainer = lerp(windowBg, primary, if (paletteIsDark) 0.26f else 0.18f)
    val onPrimaryContainer = bestContrastOn(primaryContainer, listOf(windowFg, windowBg))

    val secondary = deriveSecondary(primary, paletteIsDark)
    val onSecondary = bestContrastOn(secondary, listOf(onPrimary, windowFg, windowBg))
    val secondaryContainer = lerp(windowBg, secondary, if (paletteIsDark) 0.25f else 0.16f)
    val onSecondaryContainer = bestContrastOn(secondaryContainer, listOf(windowFg, windowBg))

    val tertiary = deriveTertiary(primary, paletteIsDark)
    val onTertiary = bestContrastOn(tertiary, listOf(onPrimary, windowFg, windowBg))
    val tertiaryContainer = lerp(windowBg, tertiary, if (paletteIsDark) 0.24f else 0.16f)
    val onTertiaryContainer = bestContrastOn(tertiaryContainer, listOf(windowFg, windowBg))

    val error = palette.error.toOpaqueOver(windowBg)
    val onError = bestContrastBlackOrWhite(error)
    val errorContainer = lerp(windowBg, error, 0.22f)
    val onErrorContainer = bestContrastOn(errorContainer, listOf(windowFg, windowBg))

    val onSurfaceVariant = windowFg.copy(alpha = 0.72f).compositeOver(windowBg)
    val compositedBorder = palette.border?.toOpaqueOver(windowBg)
    val outline =
        if (compositedBorder != null && contrastRatio(compositedBorder, windowBg) >= 2.0f) {
            compositedBorder
        } else {
            windowFg.copy(alpha = 0.35f).compositeOver(windowBg)
        }
    val outlineVariant = windowFg.copy(alpha = 0.18f).compositeOver(windowBg)

    // Material 3 Expressive tonal surface ladder grounded in the GTK theme's windowBg
    // so warm palettes like Gruvbox maintain cohesive, distinct elevation steps.
    val windowLum = relativeLuminance(windowBg)
    val cardLum = relativeLuminance(cardBg)

    val surfaceContainerLowest =
        if (paletteIsDark) {
            lerp(windowBg, Color.Black, 0.14f)
        } else {
            lerp(windowBg, Color.White, 0.72f)
        }
    val elevatedBase =
        if (paletteIsDark) {
            if (cardLum > windowLum + 0.004f) cardBg else lerp(windowBg, windowFg, 0.055f)
        } else {
            if (abs(cardLum - windowLum) > 0.01f) cardBg else lerp(windowBg, Color.Black, 0.045f)
        }
    val surfaceContainerLow =
        if (paletteIsDark) {
            lerp(windowBg, elevatedBase, 0.52f)
        } else {
            lerp(windowBg, elevatedBase, 0.45f)
        }
    val surfaceContainer = elevatedBase
    val surfaceContainerHigh =
        if (popoverBg != cardBg) {
            popoverBg
        } else if (paletteIsDark) {
            lerp(elevatedBase, windowFg, 0.048f)
        } else {
            lerp(elevatedBase, Color.Black, 0.038f)
        }
    val surfaceContainerHighest =
        if (paletteIsDark) {
            lerp(surfaceContainerHigh, windowFg, 0.06f)
        } else {
            lerp(surfaceContainerHigh, Color.Black, 0.045f)
        }

    val surfaceDim = lerp(windowBg, Color.Black, if (paletteIsDark) 0.18f else 0.10f)
    val surfaceBright =
        lerp(
            windowBg,
            if (paletteIsDark) windowFg else Color.White,
            if (paletteIsDark) 0.14f else 0.35f,
        )

    val inverseSurface = windowFg
    val inverseOnSurface = windowBg
    val inversePrimary =
        if (paletteIsDark) {
            lerp(primary, windowBg, 0.45f)
        } else {
            lerp(primary, Color.White, 0.45f)
        }

    return if (paletteIsDark) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            error = error,
            onError = onError,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
            background = windowBg,
            onBackground = windowFg,
            surface = windowBg,
            onSurface = windowFg,
            surfaceVariant = cardBg,
            onSurfaceVariant = onSurfaceVariant,
            surfaceTint = primary,
            outline = outline,
            outlineVariant = outlineVariant,
            inverseSurface = inverseSurface,
            inverseOnSurface = inverseOnSurface,
            inversePrimary = inversePrimary,
            scrim = Color.Black,
            surfaceDim = surfaceDim,
            surfaceBright = surfaceBright,
            surfaceContainerLowest = surfaceContainerLowest,
            surfaceContainerLow = surfaceContainerLow,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHighest,
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            error = error,
            onError = onError,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
            background = windowBg,
            onBackground = windowFg,
            surface = windowBg,
            onSurface = windowFg,
            surfaceVariant = cardBg,
            onSurfaceVariant = onSurfaceVariant,
            surfaceTint = primary,
            outline = outline,
            outlineVariant = outlineVariant,
            inverseSurface = inverseSurface,
            inverseOnSurface = inverseOnSurface,
            inversePrimary = inversePrimary,
            scrim = Color.Black,
            surfaceDim = surfaceDim,
            surfaceBright = surfaceBright,
            surfaceContainerLowest = surfaceContainerLowest,
            surfaceContainerLow = surfaceContainerLow,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHighest,
        )
    }
}

private fun Color.toOpaqueOver(backdrop: Color): Color = if (alpha >= 0.999f) this else compositeOver(backdrop)

private fun deriveSecondary(
    accent: Color,
    paletteIsDark: Boolean,
): Color {
    val (hue, saturation, lightness) = rgbToHsl(accent)
    val adjustedSaturation = (saturation * 0.68f).coerceIn(0f, 1f)
    val adjustedLightness =
        if (paletteIsDark) {
            (lightness * 0.94f).coerceIn(0.32f, 0.80f)
        } else {
            (lightness * 0.96f).coerceIn(0.22f, 0.64f)
        }
    return hslToColor(hue, adjustedSaturation, adjustedLightness)
}

private fun deriveTertiary(
    accent: Color,
    paletteIsDark: Boolean,
): Color {
    val (hue, saturation, lightness) = rgbToHsl(accent)
    val shiftedHue = (hue + 42f) % 360f
    val adjustedSaturation =
        if (saturation < 0.03f) {
            saturation
        } else {
            (saturation * 0.88f).coerceIn(0.16f, 0.85f)
        }
    val adjustedLightness =
        if (paletteIsDark) {
            lightness.coerceIn(0.36f, 0.80f)
        } else {
            lightness.coerceIn(0.24f, 0.62f)
        }
    return hslToColor(shiftedHue, adjustedSaturation, adjustedLightness)
}

private fun rgbToHsl(color: Color): Triple<Float, Float, Float> {
    val r = color.red.coerceIn(0f, 1f)
    val g = color.green.coerceIn(0f, 1f)
    val b = color.blue.coerceIn(0f, 1f)
    val maxChannel = max(r, max(g, b))
    val minChannel = min(r, min(g, b))
    val delta = maxChannel - minChannel
    val lightness = (maxChannel + minChannel) / 2f
    if (delta < 1e-5f) {
        return Triple(0f, 0f, lightness)
    }
    val saturation =
        if (lightness > 0.5f) {
            delta / (2f - maxChannel - minChannel)
        } else {
            delta / (maxChannel + minChannel)
        }
    val hue =
        when (maxChannel) {
            r -> ((g - b) / delta + if (g < b) 6f else 0f) * 60f
            g -> ((b - r) / delta + 2f) * 60f
            else -> ((r - g) / delta + 4f) * 60f
        }
    return Triple(((hue % 360f) + 360f) % 360f, saturation.coerceIn(0f, 1f), lightness.coerceIn(0f, 1f))
}

private fun hslToColor(
    hue: Float,
    saturation: Float,
    lightness: Float,
): Color {
    val h = ((hue % 360f) + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val l = lightness.coerceIn(0f, 1f)
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val (r1, g1, b1) =
        when ((h / 60f).toInt()) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f,
    )
}

private fun bestContrastBlackOrWhite(background: Color): Color =
    if (contrastRatio(Color.White, background) >= contrastRatio(Color.Black, background)) {
        Color.White
    } else {
        Color.Black
    }

private fun bestContrastOn(
    background: Color,
    preferredCandidates: List<Color>,
): Color {
    for (candidate in preferredCandidates) {
        val opaque = candidate.toOpaqueOver(background)
        if (contrastRatio(opaque, background) >= 4.5f) {
            return opaque
        }
    }
    val allCandidates =
        preferredCandidates.map { it.toOpaqueOver(background) } + listOf(Color.Black, Color.White)
    return allCandidates.maxBy { contrastRatio(it, background) }
}

private fun contrastRatio(
    foreground: Color,
    background: Color,
): Float {
    val l1 = relativeLuminance(foreground)
    val l2 = relativeLuminance(background)
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}

private fun relativeLuminance(color: Color): Float {
    fun linearize(channel: Float): Float =
        if (channel <= 0.04045f) {
            channel / 12.92f
        } else {
            ((channel + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
        }
    return 0.2126f * linearize(color.red) +
        0.7152f * linearize(color.green) +
        0.0722f * linearize(color.blue)
}

@get:Composable
internal val Ink: Color
    get() = MaterialTheme.colorScheme.onSurface

@get:Composable
internal val MutedInk: Color
    get() = MaterialTheme.colorScheme.onSurfaceVariant

@get:Composable
internal val Lavender: Color
    get() = MaterialTheme.colorScheme.primary

internal val LocalCalendulaDarkTheme = compositionLocalOf { false }

@get:Composable
internal val isDarkPalette: Boolean
    get() = LocalCalendulaDarkTheme.current

@Composable
internal fun CalendulaTheme(
    darkTheme: Boolean,
    pureBlack: Boolean = false,
    uiScale: Float? = null,
    gtkPalette: GtkThemePalette? = null,
    headingFont: AppFont = AppFont.SYSTEM,
    bodyFont: AppFont = AppFont.SYSTEM,
    headingFontStamp: Int = 0,
    bodyFontStamp: Int = 0,
    content: @Composable () -> Unit,
) {
    val currentDensity = LocalDensity.current
    val baseDensity =
        if (uiScale != null && abs(uiScale - currentDensity.density) > 0.01f) {
            uiScale
        } else {
            currentDensity.density
        }
    val effectiveDensity =
        if (baseDensity != currentDensity.density) {
            Density(
                density = baseDensity,
                fontScale = currentDensity.fontScale,
            )
        } else {
            currentDensity
        }
    val headingCustomFamily =
        remember(headingFont, headingFontStamp) {
            if (headingFont == AppFont.CUSTOM) customFontFamily(FontRole.BRAND) else null
        }
    val bodyCustomFamily =
        remember(bodyFont, bodyFontStamp) {
            if (bodyFont == AppFont.CUSTOM) customFontFamily(FontRole.PLAIN) else null
        }
    val typography =
        remember(headingFont, bodyFont, headingCustomFamily, bodyCustomFamily) {
            calendulaTypography(headingFont, bodyFont, headingCustomFamily, bodyCustomFamily)
        }
    val colorScheme =
        when {
            gtkPalette != null -> gtkColorScheme(darkTheme, gtkPalette)
            pureBlack -> PureBlackCalendulaScheme
            darkTheme -> DarkCalendulaScheme
            else -> LightCalendulaScheme
        }
    val effectiveDarkTheme =
        if (gtkPalette != null) {
            val backdrop = if (darkTheme) Color(0xFF1D2021) else Color(0xFFFAFAFA)
            relativeLuminance(gtkPalette.windowBg.toOpaqueOver(backdrop)) < 0.5f
        } else {
            darkTheme || pureBlack
        }
    CompositionLocalProvider(
        LocalCalendulaDarkTheme provides effectiveDarkTheme,
        LocalDensity provides effectiveDensity,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.standard(),
            typography = typography,
            content = content,
        )
    }
}
