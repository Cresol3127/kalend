package de.cresol.calendula

import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.prefs.Preferences

internal enum class AppearanceMode(
    val label: String,
) {
    SYSTEM("System (GTK)"),
    LIGHT("Light"),
    DARK("Dark"),
}

internal class AppearanceModeSettings(
    private val preferences: Preferences =
        Preferences.userRoot().node("de/cresol/calendula/desktop"),
) {
    fun load(): AppearanceMode =
        runCatching {
            preferences
                .get(KEY, AppearanceMode.SYSTEM.name)
                .let(AppearanceMode::valueOf)
        }.getOrDefault(AppearanceMode.SYSTEM)

    fun save(mode: AppearanceMode) {
        runCatching {
            preferences.put(KEY, mode.name)
            preferences.flush()
        }
    }

    private companion object {
        const val KEY = "appearance-mode"
    }
}

/**
 * Detects the desktop's GTK color preference without requiring GNOME. An
 * explicit GTK_THEME is honored first, followed by portal and GNOME settings,
 * and GTK's settings.ini files.
 */
internal object GtkThemeDetector {
    fun prefersDark(
        environment: Map<String, String> = System.getenv(),
        configHome: Path = configHome(environment),
        settingReader: (String) -> String? = ::readDesktopSetting,
    ): Boolean {
        parseThemeVariant(environment["GTK_THEME"])?.let { return it }

        parseColorScheme(settingReader(PORTAL_COLOR_SCHEME))?.let { return it }
        parseColorScheme(settingReader(GNOME_COLOR_SCHEME))?.let { return it }
        parseThemeVariant(settingReader(GTK_THEME))?.let { return it }
        return readGtkSettings(configHome) ?: false
    }

    internal fun parseColorScheme(value: String?): Boolean? {
        val normalized =
            value
                ?.trim()
                ?.trim('\'', '"')
                ?.lowercase(Locale.ROOT)
                ?: return null
        if (normalized.endsWith("prefer-dark")) return true
        if (normalized.endsWith("prefer-light")) return false
        val numericValue =
            COLOR_SCHEME_VALUE
                .find(normalized)
                ?.groupValues
                ?.get(1)
                ?.toIntOrNull() ?: return null
        return when (numericValue) {
            PORTAL_DARK -> true
            PORTAL_LIGHT -> false
            else -> null
        }
    }

    private fun parseThemeVariant(value: String?): Boolean? {
        val normalized =
            value
                ?.trim()
                ?.trim('\'', '"')
                ?.lowercase(Locale.ROOT)
                ?.takeIf(String::isNotEmpty)
                ?: return null
        val words = normalized.split(Regex("[^a-z0-9]+"))
        return when {
            "dark" in words -> true
            "light" in words -> false
            else -> null
        }
    }

    private fun readGtkSettings(configHome: Path): Boolean? {
        for (toolkitVersion in listOf("gtk-4.0", "gtk-3.0")) {
            val settingsFile = configHome.resolve(toolkitVersion).resolve("settings.ini")
            val value =
                runCatching {
                    if (!Files.isRegularFile(settingsFile) || Files.size(settingsFile) > MAX_SETTINGS_BYTES) {
                        return@runCatching null
                    }
                    var inSettings = false
                    Files.readAllLines(settingsFile).firstNotNullOfOrNull { line ->
                        val trimmed = line.trim()
                        when {
                            trimmed.startsWith("[") && trimmed.endsWith("]") ->
                                (trimmed == "[Settings]").also { inSettings = it }.let { null }

                            inSettings && '=' in trimmed -> {
                                val key = trimmed.substringBefore('=').trim()
                                val value = trimmed.substringAfter('=').trim()
                                when (key) {
                                    "gtk-application-prefer-dark-theme" ->
                                        when {
                                            value.equals("true", ignoreCase = true) -> true
                                            value.equals("false", ignoreCase = true) -> false
                                            else -> value.toIntOrNull()?.let { it != 0 }
                                        }

                                    "gtk-theme-name" -> parseThemeVariant(value)
                                    else -> null
                                }
                            }

                            else -> null
                        }
                    }
                }.getOrNull()
            if (value != null) return value
        }
        return null
    }

    private fun readDesktopSetting(setting: String): String? =
        when (setting) {
            PORTAL_COLOR_SCHEME ->
                runCommand(
                    "busctl",
                    "--user",
                    "call",
                    "org.freedesktop.portal.Desktop",
                    "/org/freedesktop/portal/desktop",
                    "org.freedesktop.portal.Settings",
                    "Read",
                    "ss",
                    "org.freedesktop.appearance",
                    "color-scheme",
                ) ?: runCommand(
                    "gdbus",
                    "call",
                    "--session",
                    "--dest",
                    "org.freedesktop.portal.Desktop",
                    "--object-path",
                    "/org/freedesktop/portal/desktop",
                    "--method",
                    "org.freedesktop.portal.Settings.Read",
                    "org.freedesktop.appearance",
                    "color-scheme",
                )

            GNOME_COLOR_SCHEME ->
                runCommand(
                    "gsettings",
                    "get",
                    "org.gnome.desktop.interface",
                    "color-scheme",
                )

            GTK_THEME ->
                runCommand(
                    "gsettings",
                    "get",
                    "org.gnome.desktop.interface",
                    "gtk-theme",
                )

            else -> null
        }

    private fun runCommand(vararg command: String): String? =
        runCatching {
            val process = ProcessBuilder(*command).redirectErrorStream(true).start()
            if (!process.waitFor(COMMAND_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly()
                return@runCatching null
            }
            if (process.exitValue() != 0) return@runCatching null
            process.inputStream.bufferedReader().use { reader ->
                reader.readText().take(MAX_COMMAND_OUTPUT_CHARS)
            }
        }.getOrNull()

    private fun configHome(environment: Map<String, String>): Path {
        val configured = environment["XDG_CONFIG_HOME"]
        return if (configured.isNullOrBlank()) {
            Path.of(System.getProperty("user.home"), ".config")
        } else {
            Path.of(configured)
        }
    }

    private const val PORTAL_COLOR_SCHEME = "portal-color-scheme"
    private const val GNOME_COLOR_SCHEME = "gnome-color-scheme"
    private const val GTK_THEME = "gtk-theme"
    private const val PORTAL_DARK = 1
    private const val PORTAL_LIGHT = 2
    private val COLOR_SCHEME_VALUE = Regex("""(?<![a-z0-9])([012])(?![0-9])""")
    private const val MAX_SETTINGS_BYTES = 64 * 1024L
    private const val MAX_COMMAND_OUTPUT_CHARS = 256
    private const val COMMAND_TIMEOUT_MILLIS = 1000L
}
