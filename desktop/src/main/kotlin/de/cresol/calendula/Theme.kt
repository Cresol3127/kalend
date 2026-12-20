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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

// Pure achromatic grayscale palettes (shades between white and black).
internal val LightCalendulaScheme =
    lightColorScheme(
        primary = Color(0xFF1A1A1A),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD8D8D8),
        onPrimaryContainer = Color(0xFF111111),
        secondary = Color(0xFF454545),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE3E3E3),
        onSecondaryContainer = Color(0xFF1B1B1B),
        tertiary = Color(0xFF5C5C5C),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFE8E8E8),
        onTertiaryContainer = Color(0xFF1A1A1A),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFFAFAFA),
        onBackground = Color(0xFF171717),
        surface = Color(0xFFFAFAFA),
        onSurface = Color(0xFF171717),
        surfaceVariant = Color(0xFFE2E2E2),
        onSurfaceVariant = Color(0xFF595959),
        outline = Color(0xFF737373),
        outlineVariant = Color(0xFFC9C9C9),
        inverseSurface = Color(0xFF212121),
        inverseOnSurface = Color(0xFFF3F3F3),
        inversePrimary = Color(0xFFC4C4C4),
        surfaceDim = Color(0xFFDCDCDC),
        surfaceBright = Color(0xFFFAFAFA),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF4F4F4),
        surfaceContainer = Color(0xFFEEEEEE),
        surfaceContainerHigh = Color(0xFFE6E6E6),
        surfaceContainerHighest = Color(0xFFDDDDDD),
    )

internal val DarkCalendulaScheme =
    darkColorScheme(
        primary = Color(0xFFEAEAEA),
        onPrimary = Color(0xFF101010),
        primaryContainer = Color(0xFF363636),
        onPrimaryContainer = Color(0xFFF4F4F4),
        secondary = Color(0xFFD0D0D0),
        onSecondary = Color(0xFF161616),
        secondaryContainer = Color(0xFF2B2B2B),
        onSecondaryContainer = Color(0xFFECECEC),
        tertiary = Color(0xFFB5B5B5),
        onTertiary = Color(0xFF181818),
        tertiaryContainer = Color(0xFF242424),
        onTertiaryContainer = Color(0xFFDFDFDF),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF5C1B1B),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF0A0A0A),
        onBackground = Color(0xFFE8E8E8),
        surface = Color(0xFF0A0A0A),
        onSurface = Color(0xFFE8E8E8),
        surfaceVariant = Color(0xFF333333),
        onSurfaceVariant = Color(0xFFB3B3B3),
        outline = Color(0xFF737373),
        outlineVariant = Color(0xFF2C2C2C),
        inverseSurface = Color(0xFFE8E8E8),
        inverseOnSurface = Color(0xFF181818),
        inversePrimary = Color(0xFF383838),
        surfaceDim = Color(0xFF070707),
        surfaceBright = Color(0xFF303030),
        surfaceContainerLowest = Color(0xFF040404),
        surfaceContainerLow = Color(0xFF101010),
        surfaceContainer = Color(0xFF161616),
        surfaceContainerHigh = Color(0xFF202020),
        surfaceContainerHighest = Color(0xFF2A2A2A),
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
    val primaryContainer = lerp(windowBg, primary, 0.24f)
    val onPrimaryContainer = bestContrastOn(primaryContainer, listOf(windowFg, windowBg))

    val secondary = deriveSecondary(primary, paletteIsDark)
    val onSecondary = bestContrastOn(secondary, listOf(onPrimary, windowFg, windowBg))
    val secondaryContainer = lerp(windowBg, secondary, 0.22f)
    val onSecondaryContainer = bestContrastOn(secondaryContainer, listOf(windowFg, windowBg))

    val tertiary = deriveTertiary(primary, paletteIsDark)
    val onTertiary = bestContrastOn(tertiary, listOf(onPrimary, windowFg, windowBg))
    val tertiaryContainer = lerp(windowBg, tertiary, 0.22f)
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

    val surfaceContainerLowest =
        if (paletteIsDark) {
            lerp(windowBg, Color.Black, 0.28f)
        } else {
            lerp(windowBg, Color.White, 0.65f)
        }
    val surfaceContainerLow = lerp(windowBg, cardBg, 0.5f)
    val surfaceContainer = cardBg
    val surfaceContainerHigh = popoverBg
    val surfaceContainerHighest = lerp(cardBg, windowFg, 0.06f)

    val surfaceDim = lerp(windowBg, Color.Black, if (paletteIsDark) 0.24f else 0.12f)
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
    uiScale: Float? = null,
    gtkPalette: GtkThemePalette? = null,
    headingFont: AppFont = AppFont.SYSTEM,
    bodyFont: AppFont = AppFont.SYSTEM,
    content: @Composable () -> Unit,
) {
    val currentDensity = LocalDensity.current
    val baseDensity =
        if (uiScale != null && currentDensity.density <= 1.05f && abs(uiScale - currentDensity.density) > 0.01f) {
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
    val colorScheme =
        when {
            gtkPalette != null -> gtkColorScheme(darkTheme, gtkPalette)
            darkTheme -> DarkCalendulaScheme
            else -> LightCalendulaScheme
        }
    CompositionLocalProvider(
        LocalCalendulaDarkTheme provides darkTheme,
        LocalDensity provides effectiveDensity,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.standard(),
            typography = calendulaTypography(headingFont, bodyFont),
            content = content,
        )
    }
}
