package de.cresol.calendula

import androidx.compose.ui.graphics.Color
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.prefs.Preferences
import kotlin.math.pow

internal enum class AppearanceMode(
    val label: String,
) {
    SYSTEM("System (GTK)"),
    LIGHT("Light"),
    DARK("Dark"),
    BLACK("Black"),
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

internal data class GtkThemePalette(
    val windowBg: Color,
    val windowFg: Color,
    val viewBg: Color,
    val cardBg: Color,
    val popoverBg: Color,
    val accent: Color,
    val accentFg: Color,
    val error: Color,
    val warning: Color? = null,
    val success: Color? = null,
    val border: Color? = null,
)

internal data class SystemThemeSnapshot(
    val prefersDark: Boolean,
    val palette: GtkThemePalette?,
)

/**
 * Detects the desktop's GTK color preference and theme palette without requiring GNOME.
 * An explicit GTK_THEME is honored first, followed by portal and GNOME settings,
 * dconf/gsettings gtk-theme, and GTK's settings.ini and gtk.css files.
 */
internal object GtkThemeDetector {
    fun detect(
        environment: Map<String, String> = System.getenv(),
        configHome: Path = configHome(environment),
        settingReader: (String) -> String? = ::readDesktopSetting,
    ): SystemThemeSnapshot =
        runCatching {
            val envGtkTheme = normalizeSettingValue(environment["GTK_THEME"])
            val settingsIni = readGtkSettingsInfo(configHome)

            var desktopThemeLoaded = false
            var cachedDesktopTheme: String? = null

            fun desktopGtkTheme(): String? {
                if (!desktopThemeLoaded) {
                    desktopThemeLoaded = true
                    cachedDesktopTheme =
                        normalizeSettingValue(runCatching { settingReader(GTK_THEME) }.getOrNull())
                            ?: normalizeSettingValue(
                                runCatching { settingReader(DCONF_GTK_THEME) }.getOrNull(),
                            )
                }
                return cachedDesktopTheme
            }

            val explicitDark =
                parseThemeVariant(envGtkTheme)
                    ?: settingsIni.darkPreference.takeIf { settingsIni.themeName != null }
                    ?: parseColorScheme(runCatching { settingReader(PORTAL_COLOR_SCHEME) }.getOrNull())
                    ?: parseColorScheme(runCatching { settingReader(GNOME_COLOR_SCHEME) }.getOrNull())
                    ?: parseThemeVariant(desktopGtkTheme())
                    ?: settingsIni.darkPreference

            val tokens =
                resolveThemeCssTokens(
                    environment = environment,
                    configHome = configHome,
                    desktopGtkThemeProvider = ::desktopGtkTheme,
                    settingsIniThemeName = settingsIni.themeName,
                    settingsIniLastModifiedMillis = settingsIni.lastModifiedMillis,
                    explicitDark = explicitDark,
                )

            val prefersDark =
                explicitDark
                    ?: inferDarkFromTokens(tokens)
                    ?: false

            val palette =
                if (tokens.isEmpty()) {
                    null
                } else {
                    mapTokensToPalette(tokens = tokens, dark = prefersDark)
                }

            SystemThemeSnapshot(
                prefersDark = prefersDark,
                palette = palette,
            )
        }.getOrElse {
            SystemThemeSnapshot(prefersDark = false, palette = null)
        }

    fun prefersDark(
        environment: Map<String, String> = System.getenv(),
        configHome: Path = configHome(environment),
        settingReader: (String) -> String? = ::readDesktopSetting,
    ): Boolean = detect(environment, configHome, settingReader).prefersDark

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

    internal fun parseDefineColors(css: String): Map<String, Color> {
        val strippedCss = CSS_COMMENT_REGEX.replace(css, " ")
        val rawDefinitions = LinkedHashMap<String, String>()
        for (match in DEFINE_COLOR_REGEX.findAll(strippedCss)) {
            val name = match.groupValues[1].trim()
            val rawValue = match.groupValues[2].trim()
            if (name.isNotEmpty() && rawValue.isNotEmpty()) {
                rawDefinitions[name] = rawValue
            }
        }
        if (rawDefinitions.isEmpty()) return emptyMap()

        val resolvedCache = HashMap<String, Color?>()
        val visiting = HashSet<String>()

        fun resolveToken(name: String): Color? {
            if (name in resolvedCache) return resolvedCache[name]
            val rawValue = rawDefinitions[name] ?: return null
            if (!visiting.add(name)) return null
            val color =
                try {
                    if (rawValue.startsWith("@")) {
                        val target = rawValue.substring(1).trim()
                        if (target.isEmpty() || target.any(Char::isWhitespace)) {
                            null
                        } else {
                            resolveToken(target)
                        }
                    } else {
                        parseCssColor(rawValue)
                    }
                } finally {
                    visiting.remove(name)
                }
            resolvedCache[name] = color
            return color
        }

        val result = LinkedHashMap<String, Color>()
        for (name in rawDefinitions.keys) {
            resolveToken(name)?.let { result[name] = it }
        }
        return result
    }

    internal fun parseCssColor(raw: String): Color? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.equals("transparent", ignoreCase = true)) {
            return Color.Transparent
        }
        if (trimmed.startsWith("#")) {
            return parseHexColor(trimmed.substring(1))
        }
        val lower = trimmed.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("rgb(") && trimmed.endsWith(")") ->
                parseRgbFunction(trimmed.substring(4, trimmed.length - 1), hasAlpha = false)

            lower.startsWith("rgba(") && trimmed.endsWith(")") ->
                parseRgbFunction(trimmed.substring(5, trimmed.length - 1), hasAlpha = true)

            else -> null
        }
    }

    private fun parseHexColor(hex: String): Color? {
        if (hex.any { !it.isHexDigit() }) return null
        return when (hex.length) {
            3 -> {
                val r = hex[0].toString().repeat(2).toInt(16)
                val g = hex[1].toString().repeat(2).toInt(16)
                val b = hex[2].toString().repeat(2).toInt(16)
                argbColor(red = r, green = g, blue = b, alpha = 255)
            }

            4 -> {
                val r = hex[0].toString().repeat(2).toInt(16)
                val g = hex[1].toString().repeat(2).toInt(16)
                val b = hex[2].toString().repeat(2).toInt(16)
                val a = hex[3].toString().repeat(2).toInt(16)
                argbColor(red = r, green = g, blue = b, alpha = a)
            }

            6 -> {
                val r = hex.substring(0, 2).toInt(16)
                val g = hex.substring(2, 4).toInt(16)
                val b = hex.substring(4, 6).toInt(16)
                argbColor(red = r, green = g, blue = b, alpha = 255)
            }

            8 -> {
                val r = hex.substring(0, 2).toInt(16)
                val g = hex.substring(2, 4).toInt(16)
                val b = hex.substring(4, 6).toInt(16)
                val a = hex.substring(6, 8).toInt(16)
                argbColor(red = r, green = g, blue = b, alpha = a)
            }

            else -> null
        }
    }

    private fun parseRgbFunction(
        argsText: String,
        hasAlpha: Boolean,
    ): Color? {
        val parts = argsText.split(',').map(String::trim)
        val expectedCount = if (hasAlpha) 4 else 3
        if (parts.size != expectedCount) return null

        val red = parts[0].toIntOrNull()?.coerceIn(0, 255) ?: return null
        val green = parts[1].toIntOrNull()?.coerceIn(0, 255) ?: return null
        val blue = parts[2].toIntOrNull()?.coerceIn(0, 255) ?: return null
        if (!hasAlpha) {
            return argbColor(red = red, green = green, blue = blue, alpha = 255)
        }
        val parsedAlpha = parts[3].toFloatOrNull()?.takeIf(Float::isFinite) ?: return null
        return Color(
            red = red / 255f,
            green = green / 255f,
            blue = blue / 255f,
            alpha = parsedAlpha.coerceIn(0f, 1f),
        )
    }

    private fun argbColor(
        red: Int,
        green: Int,
        blue: Int,
        alpha: Int,
    ): Color {
        val argb =
            ((alpha.toLong() and 0xFFL) shl 24) or
                ((red.toLong() and 0xFFL) shl 16) or
                ((green.toLong() and 0xFFL) shl 8) or
                (blue.toLong() and 0xFFL)
        return Color(argb)
    }

    private fun Char.isHexDigit(): Boolean = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

    private fun mapTokensToPalette(
        tokens: Map<String, Color>,
        dark: Boolean,
    ): GtkThemePalette {
        val windowBg =
            tokens.firstOf(
                "window_bg_color",
                "theme_bg_color",
                "theme_base_color",
            ) ?: if (dark) DEFAULT_DARK_WINDOW_BG else DEFAULT_LIGHT_WINDOW_BG

        val windowFg =
            tokens.firstOf(
                "window_fg_color",
                "theme_fg_color",
                "theme_text_color",
            ) ?: if (dark) DEFAULT_DARK_WINDOW_FG else DEFAULT_LIGHT_WINDOW_FG

        val viewBg =
            tokens.firstOf(
                "view_bg_color",
                "theme_base_color",
            ) ?: windowBg

        val cardBg =
            tokens.firstOf(
                "card_bg_color",
                "dialog_bg_color",
            ) ?: viewBg

        val popoverBg =
            tokens.firstOf("popover_bg_color") ?: cardBg

        val accent =
            tokens.firstOf(
                "accent_bg_color",
                "accent_color",
                "theme_selected_bg_color",
            ) ?: DEFAULT_ACCENT

        val accentFg =
            tokens.firstOf(
                "accent_fg_color",
                "theme_selected_fg_color",
            ) ?: windowFg

        val error =
            tokens.firstOf(
                "error_bg_color",
                "error_color",
                "destructive_bg_color",
            ) ?: DEFAULT_ERROR

        val warning =
            tokens.firstOf(
                "warning_bg_color",
                "warning_color",
            )

        val success =
            tokens.firstOf(
                "success_bg_color",
                "success_color",
            )

        val border =
            tokens.firstOf(
                "borders",
                "shade_color",
                "scrollbar_outline_color",
            )

        return GtkThemePalette(
            windowBg = windowBg,
            windowFg = windowFg,
            viewBg = viewBg,
            cardBg = cardBg,
            popoverBg = popoverBg,
            accent = accent,
            accentFg = accentFg,
            error = error,
            warning = warning,
            success = success,
            border = border,
        )
    }

    private fun Map<String, Color>.firstOf(vararg keys: String): Color? = keys.firstNotNullOfOrNull { key -> this[key] }

    private fun inferDarkFromTokens(tokens: Map<String, Color>): Boolean? {
        val bg =
            tokens.firstOf(
                "window_bg_color",
                "theme_bg_color",
                "theme_base_color",
                "view_bg_color",
            ) ?: return null
        return relativeLuminance(bg) < 0.5f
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

    private fun resolveThemeCssTokens(
        environment: Map<String, String>,
        configHome: Path,
        desktopGtkThemeProvider: () -> String?,
        settingsIniThemeName: String?,
        settingsIniLastModifiedMillis: Long,
        explicitDark: Boolean?,
    ): Map<String, Color> {
        val homeDir = resolveHomeDirectory(environment)
        val stylesheetNames =
            if (explicitDark == true) {
                listOf("gtk-dark.css", "gtk.css")
            } else {
                listOf("gtk.css")
            }

        fun matchesPolarity(tokens: Map<String, Color>): Boolean {
            if (tokens.isEmpty()) return false
            if (explicitDark == null) return true
            val inferred = inferDarkFromTokens(tokens)
            return inferred == null || inferred == explicitDark
        }

        val themeRoots = buildThemeRoots(environment, homeDir)

        fun resolveNamedThemes(names: List<String>): Map<String, Color> {
            if (names.isEmpty()) return emptyMap()
            val candidates = mutableListOf<Path>()
            for (themeName in names) {
                for (toolkit in TOOLKIT_VERSIONS) {
                    for (root in themeRoots) {
                        for (sheet in stylesheetNames) {
                            candidates.add(root.resolve(themeName).resolve(toolkit).resolve(sheet))
                        }
                    }
                }
            }
            for (cssPath in candidates.distinct()) {
                val tokens = readCssTokens(cssPath)
                if (matchesPolarity(tokens)) {
                    return tokens
                }
            }
            return emptyMap()
        }

        fun resolveNamedOrBuiltIn(themeName: String?): Map<String, Color> {
            val cleaned = stripThemeVariantSuffix(themeName) ?: return emptyMap()
            val fromCss = resolveNamedThemes(listOf(cleaned))
            if (fromCss.isNotEmpty()) return fromCss
            val builtIn = builtInGtkThemeTokens(cleaned, explicitDark)
            if (builtIn.isNotEmpty()) return builtIn
            return emptyMap()
        }

        // 1. Explicit GTK_THEME env var takes highest priority.
        val envTheme = normalizeSettingValue(environment["GTK_THEME"])
        if (envTheme != null) {
            val envTokens = resolveNamedOrBuiltIn(envTheme)
            if (envTokens.isNotEmpty()) return envTokens
        }

        // 2. Named theme in GTK settings.ini (written by nwg-look, lxappearance, etc.)
        //    takes precedence over static ~/.config/gtk-4.0/gtk.css and stale dconf entries.
        val iniThemeName = stripThemeVariantSuffix(settingsIniThemeName)
        if (iniThemeName != null) {
            val iniTokens = resolveNamedOrBuiltIn(iniThemeName)
            if (iniTokens.isNotEmpty()) return iniTokens
        }

        // 3. Direct user overrides in ~/.config/gtk-4.0/gtk.css or gtk-3.0/gtk.css.
        //    When settings.ini names a theme, only honor gtk.css if it was modified
        //    after settings.ini so stale theme CSS doesn't hijack nwg-look switches.
        val configCssCandidates = mutableListOf<Path>()
        for (toolkit in TOOLKIT_VERSIONS) {
            for (sheet in stylesheetNames) {
                configCssCandidates.add(configHome.resolve(toolkit).resolve(sheet))
            }
        }
        for (cssPath in configCssCandidates.distinct()) {
            if (iniThemeName != null && settingsIniLastModifiedMillis > 0L) {
                val cssModified = fileLastModifiedMillis(cssPath)
                if (cssModified in 1L..settingsIniLastModifiedMillis) continue
            }
            val tokens = readCssTokens(cssPath)
            if (matchesPolarity(tokens)) {
                return tokens
            }
        }

        // 4. Desktop gsettings / dconf gtk-theme fallback.
        val desktopThemeName = desktopGtkThemeProvider()?.let(::stripThemeVariantSuffix)
        if (desktopThemeName != null && desktopThemeName != iniThemeName) {
            val desktopTokens = resolveNamedOrBuiltIn(desktopThemeName)
            if (desktopTokens.isNotEmpty()) return desktopTokens
        }

        return emptyMap()
    }

    internal fun builtInGtkThemeTokens(
        themeName: String,
        explicitDark: Boolean?,
    ): Map<String, Color> {
        val normalized = themeName.trim().lowercase(Locale.ROOT)
        return when (normalized) {
            "adwaita-dark" -> ADWAITA_DARK_TOKENS
            "adwaita" -> if (explicitDark == true) ADWAITA_DARK_TOKENS else ADWAITA_LIGHT_TOKENS
            "highcontrastinverse" -> HIGH_CONTRAST_DARK_TOKENS
            "highcontrast" -> if (explicitDark == true) HIGH_CONTRAST_DARK_TOKENS else HIGH_CONTRAST_LIGHT_TOKENS
            else -> emptyMap()
        }
    }

    private fun fileLastModifiedMillis(path: Path): Long =
        runCatching {
            if (Files.isRegularFile(path)) Files.getLastModifiedTime(path).toMillis() else 0L
        }.getOrDefault(0L)

    private fun buildThemeRoots(
        environment: Map<String, String>,
        homeDir: Path?,
    ): List<Path> {
        val roots = mutableListOf<Path>()
        if (homeDir != null) {
            roots.add(homeDir.resolve(".themes"))
        }
        environment["XDG_DATA_HOME"]
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?.let { runCatching { Path.of(it).resolve("themes") }.getOrNull() }
            ?.let(roots::add)
        if (homeDir != null) {
            roots.add(homeDir.resolve(".local").resolve("share").resolve("themes"))
        }
        roots.add(Path.of("/usr/share/themes"))
        environment["XDG_DATA_DIRS"]
            ?.split(':')
            ?.asSequence()
            ?.map(String::trim)
            ?.filter(String::isNotEmpty)
            ?.forEach { dataDir ->
                runCatching { Path.of(dataDir).resolve("themes") }.getOrNull()?.let(roots::add)
            }
        return roots.distinct()
    }

    private fun readCssTokens(
        cssFile: Path,
        visited: MutableSet<Path> = HashSet(),
        depth: Int = 0,
    ): Map<String, Color> =
        runCatching {
            if (depth > MAX_CSS_IMPORT_DEPTH) return@runCatching emptyMap()
            val normalized = cssFile.toAbsolutePath().normalize()
            if (!visited.add(normalized)) return@runCatching emptyMap()
            if (!Files.isRegularFile(normalized)) return@runCatching emptyMap()
            val size = Files.size(normalized)
            if (size <= 0L || size > MAX_CSS_BYTES) return@runCatching emptyMap()
            val rawCss = Files.readString(normalized)
            val stripped = CSS_COMMENT_REGEX.replace(rawCss, " ")
            val merged = LinkedHashMap<String, Color>()
            val parent = normalized.parent
            if (parent != null) {
                for (match in CSS_IMPORT_REGEX.findAll(stripped)) {
                    val target = (match.groupValues[1].ifEmpty { match.groupValues[2] }).trim()
                    if (target.isEmpty() || "://" in target || target.startsWith("resource:")) continue
                    val imported = runCatching { parent.resolve(target).normalize() }.getOrNull() ?: continue
                    merged.putAll(readCssTokens(imported, visited, depth + 1))
                }
            }
            merged.putAll(parseDefineColors(rawCss))
            merged
        }.getOrDefault(emptyMap())

    private fun resolveHomeDirectory(environment: Map<String, String>): Path? =
        runCatching {
            val envHome = environment["HOME"]?.trim()?.takeIf(String::isNotEmpty)
            if (envHome != null) {
                Path.of(envHome)
            } else {
                System.getProperty("user.home")?.takeIf(String::isNotBlank)?.let(Path::of)
            }
        }.getOrNull()

    private fun normalizeSettingValue(value: String?): String? =
        value
            ?.trim()
            ?.trim('\'', '"')
            ?.trim()
            ?.takeIf(String::isNotEmpty)

    private fun stripThemeVariantSuffix(themeName: String?): String? =
        themeName
            ?.replace(THEME_VARIANT_SUFFIX, "")
            ?.trim()
            ?.takeIf(String::isNotEmpty)

    private fun parseThemeVariant(value: String?): Boolean? {
        val normalized =
            normalizeSettingValue(value)
                ?.lowercase(Locale.ROOT)
                ?: return null
        val words = normalized.split(Regex("[^a-z0-9]+"))
        return when {
            "dark" in words -> true
            "light" in words -> false
            else -> null
        }
    }

    private data class GtkSettingsIni(
        val darkPreference: Boolean? = null,
        val themeName: String? = null,
        val lastModifiedMillis: Long = 0L,
    )

    private fun readGtkSettingsInfo(configHome: Path): GtkSettingsIni {
        var darkPreference: Boolean? = null
        var themeName: String? = null
        var latestModifiedMillis = 0L
        val orderedFiles =
            TOOLKIT_VERSIONS
                .map { configHome.resolve(it).resolve("settings.ini") }
                .sortedByDescending { fileLastModifiedMillis(it) }
        for (settingsFile in orderedFiles) {
            runCatching {
                if (!Files.isRegularFile(settingsFile) || Files.size(settingsFile) > MAX_SETTINGS_BYTES) {
                    return@runCatching
                }
                val modified = fileLastModifiedMillis(settingsFile)
                if (modified > latestModifiedMillis) latestModifiedMillis = modified
                var inSettings = false
                for (line in Files.readAllLines(settingsFile)) {
                    val trimmed = line.trim()
                    when {
                        trimmed.startsWith("[") && trimmed.endsWith("]") -> {
                            inSettings = trimmed == "[Settings]"
                        }

                        inSettings && '=' in trimmed -> {
                            val key = trimmed.substringBefore('=').trim()
                            val value = trimmed.substringAfter('=').trim()
                            when (key) {
                                "gtk-application-prefer-dark-theme" -> {
                                    if (darkPreference == null) {
                                        darkPreference =
                                            when {
                                                value.equals("true", ignoreCase = true) -> true
                                                value.equals("false", ignoreCase = true) -> false
                                                else -> value.toIntOrNull()?.let { it != 0 }
                                            }
                                    }
                                }

                                "gtk-theme-name" -> {
                                    if (themeName == null) {
                                        themeName = normalizeSettingValue(value)
                                    }
                                    if (darkPreference == null) {
                                        darkPreference = parseThemeVariant(value)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return GtkSettingsIni(
            darkPreference = darkPreference,
            themeName = themeName,
            lastModifiedMillis = latestModifiedMillis,
        )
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

            DCONF_GTK_THEME ->
                runCommand(
                    "dconf",
                    "read",
                    "/org/gnome/desktop/interface/gtk-theme",
                )

            else -> null
        }

    private fun runCommand(vararg command: String): String? =
        runCatching {
            val process = hostCommandProcessBuilder(*command).redirectErrorStream(true).start()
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

    private val TOOLKIT_VERSIONS = listOf("gtk-4.0", "gtk-3.0")
    private const val PORTAL_COLOR_SCHEME = "portal-color-scheme"
    private const val GNOME_COLOR_SCHEME = "gnome-color-scheme"
    private const val GTK_THEME = "gtk-theme"
    private const val DCONF_GTK_THEME = "dconf-gtk-theme"
    private const val PORTAL_DARK = 1
    private const val PORTAL_LIGHT = 2
    private val COLOR_SCHEME_VALUE = Regex("""(?<![a-z0-9])([012])(?![0-9])""")
    private val THEME_VARIANT_SUFFIX = Regex(""":(dark|light)$""", RegexOption.IGNORE_CASE)
    private val CSS_COMMENT_REGEX = Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL)
    private val CSS_IMPORT_REGEX = Regex("""@import\s+(?:url\(\s*['"]?([^'"\)]+)['"]?\s*\)|['"]([^'"]+)['"])\s*;""")
    private val DEFINE_COLOR_REGEX = Regex("""@define-color\s+([A-Za-z0-9_-]+)\s+([^;]+?)\s*;""")
    private const val MAX_CSS_IMPORT_DEPTH = 5
    private const val MAX_SETTINGS_BYTES = 64 * 1024L
    private const val MAX_CSS_BYTES = 4 * 1024 * 1024L
    private const val MAX_COMMAND_OUTPUT_CHARS = 256
    private const val COMMAND_TIMEOUT_MILLIS = 300L

    private val DEFAULT_DARK_WINDOW_BG = Color(0xFF1D2021)
    private val DEFAULT_LIGHT_WINDOW_BG = Color(0xFFFAFAFA)
    private val DEFAULT_DARK_WINDOW_FG = Color(0xFFFBF1C7)
    private val DEFAULT_LIGHT_WINDOW_FG = Color(0xFF171717)
    private val DEFAULT_ACCENT = Color(0xFF7DAEA3)
    private val DEFAULT_ERROR = Color(0xFFC14A4A)

    private val ADWAITA_DARK_TOKENS =
        mapOf(
            "window_bg_color" to Color(0xFF242424),
            "window_fg_color" to Color(0xFFFFFFFF),
            "view_bg_color" to Color(0xFF1E1E1E),
            "card_bg_color" to Color(0xFF303030),
            "popover_bg_color" to Color(0xFF383838),
            "accent_bg_color" to Color(0xFF3584E4),
            "accent_fg_color" to Color(0xFFFFFFFF),
            "error_bg_color" to Color(0xFFC01C28),
            "warning_bg_color" to Color(0xFFCD9309),
            "success_bg_color" to Color(0xFF26A269),
            "borders" to Color(0xFF3F3F3F),
        )

    private val ADWAITA_LIGHT_TOKENS =
        mapOf(
            "window_bg_color" to Color(0xFFFAFAFA),
            "window_fg_color" to Color(0xFF2E3436),
            "view_bg_color" to Color(0xFFFFFFFF),
            "card_bg_color" to Color(0xFFFFFFFF),
            "popover_bg_color" to Color(0xFFFFFFFF),
            "accent_bg_color" to Color(0xFF3584E4),
            "accent_fg_color" to Color(0xFFFFFFFF),
            "error_bg_color" to Color(0xFFE01B24),
            "warning_bg_color" to Color(0xFFE5A50A),
            "success_bg_color" to Color(0xFF2EC27E),
            "borders" to Color(0xFFDCDCDC),
        )

    private val HIGH_CONTRAST_DARK_TOKENS =
        mapOf(
            "window_bg_color" to Color(0xFF000000),
            "window_fg_color" to Color(0xFFFFFFFF),
            "view_bg_color" to Color(0xFF0A0A0A),
            "card_bg_color" to Color(0xFF1C1C1C),
            "popover_bg_color" to Color(0xFF242424),
            "accent_bg_color" to Color(0xFF78AEED),
            "accent_fg_color" to Color(0xFF000000),
            "error_bg_color" to Color(0xFFFF7B63),
            "borders" to Color(0xFF888888),
        )

    private val HIGH_CONTRAST_LIGHT_TOKENS =
        mapOf(
            "window_bg_color" to Color(0xFFFFFFFF),
            "window_fg_color" to Color(0xFF000000),
            "view_bg_color" to Color(0xFFFFFFFF),
            "card_bg_color" to Color(0xFFF2F2F2),
            "popover_bg_color" to Color(0xFFFFFFFF),
            "accent_bg_color" to Color(0xFF1C71D8),
            "accent_fg_color" to Color(0xFFFFFFFF),
            "error_bg_color" to Color(0xFFA51D2D),
            "borders" to Color(0xFF5E5C64),
        )
}
