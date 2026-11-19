package de.cresol.calendula.core.domain.color

/**
 * The theme-resolved colors for one calendar identity. This follows Calendula
 * for Android's EventTone implementation; see [upstream/calendula] and [NOTICE].
 */
data class EventTone(
    val container: Int,
    val onContainer: Int,
    val accent: Int,
)

/**
 * Resolves a calendar color into a text-bearing [container] and a surface
 * [accent], keeping hue while setting lightness for legibility in each role.
 */
fun eventTone(
    rawArgb: Int,
    dark: Boolean,
    harmonise: Boolean,
): EventTone {
    val opaque = rawArgb or 0xFF000000.toInt()
    val raw = oklchOf(opaque)
    if (!harmonise) {
        return EventTone(
            container = opaque,
            onContainer = inkFor(raw.lightness),
            accent = opaque,
        )
    }

    val chroma = if (raw.chroma < GREY_CHROMA) 0f else raw.chroma.coerceIn(MIN_CHROMA, MAX_CHROMA)
    val staysLight = raw.lightness >= LIGHT_POLE_THRESHOLD
    val containerLightness =
        when {
            staysLight && dark -> LIGHT_CONTAINER_LIGHTNESS_DARK
            staysLight -> LIGHT_CONTAINER_LIGHTNESS_LIGHT
            dark -> CONTAINER_LIGHTNESS_DARK
            else -> CONTAINER_LIGHTNESS_LIGHT
        }
    val accentLightness = if (dark) ACCENT_LIGHTNESS_DARK else ACCENT_LIGHTNESS_LIGHT
    return EventTone(
        container = Oklch(containerLightness, chroma, raw.hue).toArgb(),
        onContainer = inkFor(containerLightness),
        accent = Oklch(accentLightness, chroma, raw.hue).toArgb(),
    )
}

fun inkFor(lightness: Float): Int =
    if (lightness < INK_FLIP_LIGHTNESS) {
        0xFFFFFFFF.toInt()
    } else {
        0xFF000000.toInt()
    }

const val INK_FLIP_LIGHTNESS = 0.62f
const val LIGHT_POLE_THRESHOLD = 0.72f
const val CONTAINER_LIGHTNESS_LIGHT = 0.45f
const val CONTAINER_LIGHTNESS_DARK = 0.48f
const val LIGHT_CONTAINER_LIGHTNESS_LIGHT = 0.88f
const val LIGHT_CONTAINER_LIGHTNESS_DARK = 0.84f
const val ACCENT_LIGHTNESS_LIGHT = 0.55f
const val ACCENT_LIGHTNESS_DARK = 0.78f
const val GREY_CHROMA = 0.02f
const val MIN_CHROMA = 0.07f
const val MAX_CHROMA = 0.16f
