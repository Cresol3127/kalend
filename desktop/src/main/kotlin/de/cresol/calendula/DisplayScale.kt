package de.cresol.calendula

import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

internal enum class DisplayScaleOption(
    val label: String,
    val scale: Float?,
) {
    AUTO("Automatic", null),
    SCALE_100("100%", 1.0f),
    SCALE_125("125%", 1.25f),
    SCALE_150("150%", 1.5f),
    SCALE_175("175%", 1.75f),
    SCALE_200("200%", 2.0f),
}

internal fun formatScalePercent(scale: Float): String = "${(scale * 100f).roundToInt()}%"

internal fun resolveEffectiveUiScale(
    explicitOverride: Float?,
    preference: DisplayScaleOption,
    detectedScale: Float?,
    awtDensity: Float,
): Float? =
    explicitOverride
        ?: preference.scale
        ?: detectedScale?.takeIf { awtDensity <= 1.05f && it > 1.05f }

/**
 * Detects the Linux desktop HiDPI scale factor when JDK AWT runs under XWayland
 * or an unscaled X11 session and reports 1.0x density on a high-DPI monitor.
 */
internal object DisplayScaleDetector {
    private val hyprMonitorBlockRegex = Regex("""\{[^{}]*"scale"\s*:\s*([0-9]+(?:\.[0-9]+)?)[^{}]*\}""")
    private val swayOutputBlockRegex = Regex("""\{[^{}]*"scale"\s*:\s*([0-9]+(?:\.[0-9]+)?)[^{}]*\}""")
    private val xftDpiRegex = Regex("""(?im)^\s*Xft\.dpi\s*:\s*([0-9]+(?:\.[0-9]+)?)""")
    private val kdeScaleRegex = Regex("""(?im)^\s*ScaleFactor\s*=\s*([0-9]+(?:\.[0-9]+)?)""")

    fun detect(
        awtDensity: Float,
        screenWidthPx: Int?,
        screenHeightPx: Int?,
        screenDpi: Int?,
        environment: Map<String, String> = System.getenv(),
        commandRunner: (List<String>) -> String? = ::runQuickCommand,
        fileReader: (Path) -> String? = ::readTextOrNull,
    ): Float? {
        if (awtDensity > 1.05f) return null

        parseEnvScale(environment)?.let { return it }

        if (!environment["HYPRLAND_INSTANCE_SIGNATURE"].isNullOrBlank()) {
            val hyprJson = commandRunner(listOf("hyprctl", "monitors", "-j"))
            if (hyprJson != null && hyprMonitorBlockRegex.containsMatchIn(hyprJson)) {
                return parseHyprlandMonitorScale(hyprJson)
            }
        }

        if (!environment["SWAYSOCK"].isNullOrBlank()) {
            val swayJson = commandRunner(listOf("swaymsg", "-t", "get_outputs"))
            if (swayJson != null && swayOutputBlockRegex.containsMatchIn(swayJson)) {
                return parseSwayOutputScale(swayJson)
            }
        }

        if (!environment["DISPLAY"].isNullOrBlank()) {
            commandRunner(listOf("xrdb", "-query"))
                ?.let(::parseXftDpiScale)
                ?.let { return it }
        }

        val desktopEnv =
            (environment["XDG_CURRENT_DESKTOP"].orEmpty() + " " + environment["DESKTOP_SESSION"].orEmpty())
                .lowercase()
        val isGnomeLike =
            desktopEnv.isBlank() ||
                "gnome" in desktopEnv ||
                "cinnamon" in desktopEnv ||
                "mate" in desktopEnv ||
                "budgie" in desktopEnv ||
                "pantheon" in desktopEnv ||
                "unity" in desktopEnv
        if (isGnomeLike) {
            val gnomeScaling = commandRunner(listOf("gsettings", "get", "org.gnome.desktop.interface", "scaling-factor"))
            val gnomeTextScaling =
                commandRunner(listOf("gsettings", "get", "org.gnome.desktop.interface", "text-scaling-factor"))
            parseGnomeScale(gnomeScaling, gnomeTextScaling)?.let { return it }
        }

        val configHome =
            environment["XDG_CONFIG_HOME"]
                ?.takeIf(String::isNotBlank)
                ?.let { Path.of(it) }
                ?: Path.of(environment["HOME"] ?: System.getProperty("user.home"), ".config")
        fileReader(configHome.resolve("kdeglobals"))
            ?.let(::parseKdeScaleFactor)
            ?.let { return it }

        return inferScaleFromDisplayMetrics(
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            screenDpi = screenDpi,
        )
    }

    internal fun parseEnvScale(environment: Map<String, String>): Float? {
        listOf("GDK_SCALE", "QT_SCALE_FACTOR", "ELM_SCALE").forEach { key ->
            parseScaleValue(environment[key])?.takeIf { it > 1.02f }?.let { return it }
        }
        val screenFactors = environment["QT_SCREEN_SCALE_FACTORS"]?.trim().orEmpty()
        if (screenFactors.isNotEmpty()) {
            screenFactors
                .split(';')
                .asSequence()
                .map { entry -> entry.substringAfter('=', entry).trim() }
                .mapNotNull(::parseScaleValue)
                .firstOrNull { it > 1.02f }
                ?.let { return it }
        }
        return null
    }

    internal fun parseHyprlandMonitorScale(json: String): Float? {
        val matches = hyprMonitorBlockRegex.findAll(json).toList()
        if (matches.isEmpty()) return null
        val focused = matches.firstOrNull { it.value.contains("\"focused\": true") || it.value.contains("\"focused\":true") }
        val chosen = focused ?: matches.first()
        return parseScaleValue(chosen.groupValues[1])?.takeIf { it > 1.02f }
    }

    internal fun parseSwayOutputScale(json: String): Float? {
        val matches = swayOutputBlockRegex.findAll(json).toList()
        if (matches.isEmpty()) return null
        val focused =
            matches.firstOrNull { it.value.contains("\"focused\": true") || it.value.contains("\"focused\":true") }
                ?: matches.firstOrNull { it.value.contains("\"active\": true") || it.value.contains("\"active\":true") }
                ?: matches.first()
        return parseScaleValue(focused.groupValues[1])?.takeIf { it > 1.02f }
    }

    internal fun parseXftDpiScale(xrdbOutput: String): Float? {
        val dpi =
            xftDpiRegex
                .find(xrdbOutput)
                ?.groupValues
                ?.get(1)
                ?.toFloatOrNull() ?: return null
        if (!dpi.isFinite() || dpi <= 100f) return null
        val raw = (dpi / 96f).coerceIn(1.0f, 3.0f)
        val snapped = (raw * 20f).roundToInt() / 20f
        return snapped.takeIf { it > 1.02f }
    }

    internal fun parseGnomeScale(
        scalingFactorRaw: String?,
        textScalingFactorRaw: String?,
    ): Float? {
        val intScale =
            scalingFactorRaw
                ?.trim()
                ?.substringAfterLast(' ')
                ?.toIntOrNull()
                ?.takeIf { it in 2..4 }
                ?.toFloat()
                ?: 1f
        val textScale =
            textScalingFactorRaw
                ?.trim()
                ?.substringAfterLast(' ')
                ?.toFloatOrNull()
                ?.takeIf { it.isFinite() && it in 0.75f..3.0f }
                ?: 1f
        val combined = (intScale * textScale).coerceIn(1.0f, 3.0f)
        return combined.takeIf { it > 1.05f }
    }

    internal fun parseKdeScaleFactor(kdeglobals: String): Float? =
        kdeScaleRegex
            .find(kdeglobals)
            ?.groupValues
            ?.get(1)
            ?.let(::parseScaleValue)
            ?.takeIf { it > 1.02f }

    internal fun inferScaleFromDisplayMetrics(
        screenWidthPx: Int?,
        screenHeightPx: Int?,
        screenDpi: Int?,
    ): Float? {
        if (screenDpi != null && screenDpi >= 115) {
            val quarterSteps = ((screenDpi / 96f) * 4f).roundToInt() / 4f
            return quarterSteps.coerceIn(1.25f, 3.0f)
        }
        if (screenWidthPx != null && screenHeightPx != null) {
            val maxDim = maxOf(screenWidthPx, screenHeightPx)
            val minDim = minOf(screenWidthPx, screenHeightPx)
            return when {
                maxDim >= 3400 && minDim >= 1900 -> 2.0f
                maxDim >= 2400 && minDim >= 1400 -> 1.5f
                else -> null
            }
        }
        return null
    }

    private fun parseScaleValue(raw: String?): Float? =
        raw
            ?.trim()
            ?.toFloatOrNull()
            ?.takeIf { it.isFinite() && it in 0.5f..4.0f }

    private fun runQuickCommand(command: List<String>): String? =
        runCatching {
            val process =
                ProcessBuilder(command)
                    .redirectErrorStream(false)
                    .start()
            val finished = process.waitFor(250, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
                return null
            }
            if (process.exitValue() != 0) return null
            process.inputStream.bufferedReader().use { it.readText() }
        }.getOrNull()

    private fun readTextOrNull(path: Path): String? =
        runCatching {
            if (Files.isRegularFile(path)) Files.readString(path) else null
        }.getOrNull()
}
