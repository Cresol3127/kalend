package de.cresol.calendula

import androidx.compose.ui.graphics.Color
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import java.util.prefs.Preferences

class SystemAppearanceTest {
    @TempDir
    lateinit var tempDirectory: Path

    @Test
    fun `explicit GTK_THEME variant takes precedence`() {
        val result =
            GtkThemeDetector.prefersDark(
                environment = mapOf("GTK_THEME" to "Adwaita:dark"),
                configHome = tempDirectory,
                settingReader = { "prefer-light" },
            )

        assertTrue(result)
    }

    @Test
    fun `portal dark preference is detected before desktop theme name`() {
        val result =
            GtkThemeDetector.prefersDark(
                environment = emptyMap(),
                configHome = tempDirectory,
                settingReader = { setting ->
                    when (setting) {
                        "portal-color-scheme" -> "v v u 1"
                        "gnome-color-scheme" -> "'prefer-light'"
                        else -> null
                    }
                },
            )

        assertTrue(result)
    }

    @Test
    fun `portal light preference is detected`() {
        val result =
            GtkThemeDetector.prefersDark(
                environment = emptyMap(),
                configHome = tempDirectory,
                settingReader = { setting ->
                    if (setting == "portal-color-scheme") "(<uint32 2>,)" else null
                },
            )

        assertFalse(result)
    }

    @Test
    fun `color scheme values support portal and GNOME formats`() {
        assertTrue(GtkThemeDetector.parseColorScheme("1") == true)
        assertTrue(GtkThemeDetector.parseColorScheme("v v u 1") == true)
        assertTrue(GtkThemeDetector.parseColorScheme("(<uint32 1>,)") == true)
        assertTrue(GtkThemeDetector.parseColorScheme("'prefer-dark'") == true)
        assertFalse(GtkThemeDetector.parseColorScheme("2") == true)
        assertFalse(GtkThemeDetector.parseColorScheme("'prefer-light'") == true)
        assertNull(GtkThemeDetector.parseColorScheme("unknown"))
    }

    @Test
    fun `GTK settings ini detects dark preference and dark theme name`() {
        val settingsDirectory = Files.createDirectories(tempDirectory.resolve("gtk-4.0"))
        Files.writeString(
            settingsDirectory.resolve("settings.ini"),
            """
            [Settings]
            gtk-application-prefer-dark-theme=1
            """.trimIndent(),
        )

        assertTrue(
            GtkThemeDetector.prefersDark(
                environment = emptyMap(),
                configHome = tempDirectory,
                settingReader = { null },
            ),
        )

        Files.writeString(
            settingsDirectory.resolve("settings.ini"),
            """
            [Settings]
            gtk-theme-name=Adwaita-dark
            """.trimIndent(),
        )

        assertTrue(
            GtkThemeDetector.prefersDark(
                environment = emptyMap(),
                configHome = tempDirectory,
                settingReader = { null },
            ),
        )
    }

    @Test
    fun `missing preference defaults to light`() {
        assertFalse(
            GtkThemeDetector.prefersDark(
                environment = emptyMap(),
                configHome = tempDirectory,
                settingReader = { null },
            ),
        )
    }

    @Test
    fun `quoted desktop gtk-theme detects dark variant`() {
        assertTrue(
            GtkThemeDetector.prefersDark(
                environment = emptyMap(),
                configHome = tempDirectory,
                settingReader = { setting ->
                    if (setting == "gtk-theme") "'Gruvbox-Dark'" else null
                },
            ),
        )
    }

    @Test
    fun `dconf gtk theme fallback detects dark preference when gsettings is empty`() {
        val result =
            GtkThemeDetector.prefersDark(
                environment = emptyMap(),
                configHome = tempDirectory,
                settingReader = { setting ->
                    when (setting) {
                        "gtk-theme" -> "''"
                        "dconf-gtk-theme" -> "'Gruvbox-Dark'"
                        else -> null
                    }
                },
            )

        assertTrue(result)
    }

    @Test
    fun `detect resolves GTK_THEME css directory before configHome and skips files without tokens`() {
        val homeDir = Files.createDirectories(tempDirectory.resolve("home"))
        val configDir = Files.createDirectories(tempDirectory.resolve("config"))

        val envThemeDir = Files.createDirectories(homeDir.resolve(".themes/Gruvbox-Dark/gtk-4.0"))
        Files.writeString(envThemeDir.resolve("gtk.css"), "/* no define-color tokens here */")

        val envGtk3Dir = Files.createDirectories(homeDir.resolve(".themes/Gruvbox-Dark/gtk-3.0"))
        Files.writeString(envGtk3Dir.resolve("gtk.css"), "@define-color window_bg_color #112233;")

        val configGtk4Dir = Files.createDirectories(configDir.resolve("gtk-4.0"))
        Files.writeString(configGtk4Dir.resolve("gtk.css"), "@define-color window_bg_color #445566;")

        val snapshot =
            GtkThemeDetector.detect(
                environment =
                    mapOf(
                        "HOME" to homeDir.toString(),
                        "GTK_THEME" to "Gruvbox-Dark:dark",
                    ),
                configHome = configDir,
                settingReader = { null },
            )

        assertTrue(snapshot.prefersDark)
        assertNotNull(snapshot.palette)
        assertEquals(Color(0xFF112233), snapshot.palette!!.windowBg)
    }

    @Test
    fun `detect resolves theme css via settings ini and XDG_DATA_DIRS`() {
        val homeDir = Files.createDirectories(tempDirectory.resolve("home"))
        val configDir = Files.createDirectories(tempDirectory.resolve("config"))
        val dataDir = Files.createDirectories(tempDirectory.resolve("xdg-data"))

        val gtk3ConfigDir = Files.createDirectories(configDir.resolve("gtk-3.0"))
        Files.writeString(
            gtk3ConfigDir.resolve("settings.ini"),
            """
            [Settings]
            gtk-application-prefer-dark-theme=true
            gtk-theme-name=CustomTestDark
            """.trimIndent(),
        )

        val themeCssDir = Files.createDirectories(dataDir.resolve("themes/CustomTestDark/gtk-4.0"))
        Files.writeString(
            themeCssDir.resolve("gtk.css"),
            """
            @define-color window_bg_color #1D2021;
            @define-color window_fg_color #FBF1C7;
            @define-color accent_bg_color #7DAEA3;
            """.trimIndent(),
        )

        val snapshot =
            GtkThemeDetector.detect(
                environment =
                    mapOf(
                        "HOME" to homeDir.toString(),
                        "XDG_DATA_DIRS" to dataDir.toString(),
                    ),
                configHome = configDir,
                settingReader = { null },
            )

        assertTrue(snapshot.prefersDark)
        assertEquals(Color(0xFF1D2021), snapshot.palette?.windowBg)
        assertEquals(Color(0xFF7DAEA3), snapshot.palette?.accent)
    }

    @Test
    fun `detect prefers gtk-dark css for dark variants and reads XDG_DATA_HOME and imports`() {
        val homeDir = Files.createDirectories(tempDirectory.resolve("home"))
        val configDir = Files.createDirectories(tempDirectory.resolve("config"))
        val dataHome = Files.createDirectories(tempDirectory.resolve("data-home"))

        val exampleDir = Files.createDirectories(homeDir.resolve(".themes/Example/gtk-4.0"))
        Files.writeString(exampleDir.resolve("gtk.css"), "@define-color window_bg_color #FFF1DD;")
        Files.writeString(exampleDir.resolve("gtk-dark.css"), "@define-color window_bg_color #262024;")

        val lightSnapshot =
            GtkThemeDetector.detect(
                environment = mapOf("HOME" to homeDir.toString()),
                configHome = configDir,
                settingReader = { key ->
                    when (key) {
                        "dconf-gtk-theme" -> "'Example'"
                        "portal-color-scheme" -> "v v u 2"
                        else -> null
                    }
                },
            )
        assertFalse(lightSnapshot.prefersDark)
        assertEquals(Color(0xFFFFF1DD), lightSnapshot.palette?.windowBg)

        val darkSnapshot =
            GtkThemeDetector.detect(
                environment = mapOf("HOME" to homeDir.toString()),
                configHome = configDir,
                settingReader = { key ->
                    when (key) {
                        "dconf-gtk-theme" -> "'Example'"
                        "portal-color-scheme" -> "v v u 1"
                        else -> null
                    }
                },
            )
        assertTrue(darkSnapshot.prefersDark)
        assertEquals(Color(0xFF262024), darkSnapshot.palette?.windowBg)

        val envDarkSnapshot =
            GtkThemeDetector.detect(
                environment = mapOf("HOME" to homeDir.toString(), "GTK_THEME" to "Example:dark"),
                configHome = configDir,
                settingReader = { null },
            )
        assertTrue(envDarkSnapshot.prefersDark)
        assertEquals(Color(0xFF262024), envDarkSnapshot.palette?.windowBg)

        val jadeDir = Files.createDirectories(dataHome.resolve("themes/Jade/gtk-4.0"))
        Files.writeString(jadeDir.resolve("gtk.css"), "@define-color window_bg_color #154738;")
        val dataHomeSnapshot =
            GtkThemeDetector.detect(
                environment = mapOf("HOME" to homeDir.toString(), "XDG_DATA_HOME" to dataHome.toString()),
                configHome = configDir,
                settingReader = { key ->
                    when (key) {
                        "dconf-gtk-theme" -> "'Jade'"
                        "portal-color-scheme" -> "v v u 1"
                        else -> null
                    }
                },
            )
        assertTrue(dataHomeSnapshot.prefersDark)
        assertEquals(Color(0xFF154738), dataHomeSnapshot.palette?.windowBg)

        val confGtk4 = Files.createDirectories(configDir.resolve("gtk-4.0"))
        Files.writeString(confGtk4.resolve("colors.css"), "@define-color window_bg_color #413539;")
        Files.writeString(confGtk4.resolve("gtk.css"), """@import url("colors.css");""")
        val importSnapshot =
            GtkThemeDetector.detect(
                environment = mapOf("HOME" to homeDir.toString()),
                configHome = configDir,
                settingReader = { key -> if (key == "portal-color-scheme") "v v u 1" else null },
            )
        assertTrue(importSnapshot.prefersDark)
        assertEquals(Color(0xFF413539), importSnapshot.palette?.windowBg)

        val mismatchLight =
            GtkThemeDetector.detect(
                environment = mapOf("HOME" to homeDir.toString()),
                configHome = configDir,
                settingReader = { key -> if (key == "portal-color-scheme") "v v u 2" else null },
            )
        assertFalse(mismatchLight.prefersDark)
        assertNull(mismatchLight.palette)
    }

    @Test
    fun `settings ini theme name from nwg-look overrides stale configHome gtk css and dconf`() {
        val homeDir = Files.createDirectories(tempDirectory.resolve("home"))
        val configDir = Files.createDirectories(tempDirectory.resolve("config"))

        // Stale ~/.config/gtk-4.0/gtk.css from a previous theme
        val staleGtk4Dir = Files.createDirectories(configDir.resolve("gtk-4.0"))
        Files.writeString(
            staleGtk4Dir.resolve("gtk.css"),
            "@define-color window_bg_color #1D2021;\n@define-color accent_bg_color #7DAEA3;",
        )

        // nwg-look writes the newly selected theme to gtk-3.0/settings.ini
        val gtk3ConfigDir = Files.createDirectories(configDir.resolve("gtk-3.0"))
        Files.writeString(
            gtk3ConfigDir.resolve("settings.ini"),
            """
            [Settings]
            gtk-theme-name=Catppuccin-Mocha
            gtk-application-prefer-dark-theme=true
            """.trimIndent(),
        )

        // Installed theme CSS
        val catppuccinDir = Files.createDirectories(homeDir.resolve(".themes/Catppuccin-Mocha/gtk-3.0"))
        Files.writeString(
            catppuccinDir.resolve("gtk.css"),
            """
            @define-color theme_bg_color #1E1E2E;
            @define-color theme_fg_color #CDD6F4;
            @define-color theme_selected_bg_color #CBA6F7;
            """.trimIndent(),
        )

        val snapshot =
            GtkThemeDetector.detect(
                environment = mapOf("HOME" to homeDir.toString()),
                configHome = configDir,
                settingReader = { key ->
                    if (key == "dconf-gtk-theme") "'Adwaita-dark'" else null
                },
            )

        assertTrue(snapshot.prefersDark)
        assertEquals(Color(0xFF1E1E2E), snapshot.palette?.windowBg)
        assertEquals(Color(0xFFCBA6F7), snapshot.palette?.accent)
    }

    @Test
    fun `built-in Adwaita-dark and Adwaita in settings ini override stale Gruvbox gtk-4 css`() {
        val homeDir = Files.createDirectories(tempDirectory.resolve("home"))
        val configDir = Files.createDirectories(tempDirectory.resolve("config"))

        val staleGtk4Dir = Files.createDirectories(configDir.resolve("gtk-4.0"))
        Files.writeString(
            staleGtk4Dir.resolve("gtk.css"),
            "@define-color window_bg_color #1D2021;\n@define-color accent_bg_color #7DAEA3;",
        )

        val gtk3ConfigDir = Files.createDirectories(configDir.resolve("gtk-3.0"))
        Files.writeString(
            gtk3ConfigDir.resolve("settings.ini"),
            """
            [Settings]
            gtk-theme-name=Adwaita-dark
            gtk-application-prefer-dark-theme=true
            """.trimIndent(),
        )

        val darkSnapshot =
            GtkThemeDetector.detect(
                environment = mapOf("HOME" to homeDir.toString()),
                configHome = configDir,
                settingReader = { null },
            )
        assertTrue(darkSnapshot.prefersDark)
        assertEquals(Color(0xFF242424), darkSnapshot.palette?.windowBg)
        assertEquals(Color(0xFF3584E4), darkSnapshot.palette?.accent)

        Files.writeString(
            gtk3ConfigDir.resolve("settings.ini"),
            """
            [Settings]
            gtk-theme-name=Adwaita
            gtk-application-prefer-dark-theme=false
            """.trimIndent(),
        )

        val lightSnapshot =
            GtkThemeDetector.detect(
                environment = mapOf("HOME" to homeDir.toString()),
                configHome = configDir,
                settingReader = { null },
            )
        assertFalse(lightSnapshot.prefersDark)
        assertEquals(Color(0xFFFAFAFA), lightSnapshot.palette?.windowBg)
        assertEquals(Color(0xFF3584E4), lightSnapshot.palette?.accent)
    }

    @Test
    fun `gtkColorScheme builds distinct MD3E tonal surface steps for Gruvbox palette`() {
        val gruvboxPalette =
            GtkThemePalette(
                windowBg = Color(0xFF1D2021),
                windowFg = Color(0xFFFBF1C7),
                viewBg = Color(0xFF282524),
                cardBg = Color(0xFF282524),
                popoverBg = Color(0xFF282524),
                accent = Color(0xFF7DAEA3),
                accentFg = Color(0xFFFBF1C7),
                error = Color(0xFFC14A4A),
            )

        val scheme = gtkColorScheme(darkTheme = true, palette = gruvboxPalette)

        assertEquals(Color(0xFF1D2021), scheme.background)
        assertTrue(scheme.surfaceContainerLow != scheme.background)
        assertTrue(scheme.surfaceContainer != scheme.surfaceContainerLow)
        assertTrue(scheme.surfaceContainerHigh != scheme.surfaceContainer)
        assertTrue(scheme.surfaceContainerHighest != scheme.surfaceContainerHigh)
    }

    @Test
    fun `cross-file import alias and dconf color-scheme and portal accent work together`() {
        val homeDir = Files.createDirectories(tempDirectory.resolve("home"))
        val configDir = Files.createDirectories(tempDirectory.resolve("config"))
        val themeDir = Files.createDirectories(homeDir.resolve(".themes/ImportTheme/gtk-4.0"))
        Files.writeString(
            themeDir.resolve("colors.css"),
            """
            @define-color palette_bg #1D2021;
            @define-color palette_fg #FBF1C7;
            """.trimIndent(),
        )
        Files.writeString(
            themeDir.resolve("gtk-dark.css"),
            """
            @import url("colors.css");
            @define-color window_bg_color @palette_bg;
            @define-color window_fg_color @palette_fg;
            @define-color borders alpha(@palette_fg, 0.15);
            """.trimIndent(),
        )

        val snapshot =
            GtkThemeDetector.detect(
                environment = mapOf("HOME" to homeDir.toString()),
                configHome = configDir,
                settingReader = { key ->
                    when (key) {
                        "dconf-gtk-theme" -> "'ImportTheme'"
                        "dconf-color-scheme" -> "'prefer-dark'"
                        "portal-accent-color" -> "v (ddd) 0.5 0.75 0.25"
                        else -> null
                    }
                },
            )

        assertTrue(snapshot.prefersDark)
        assertEquals(Color(0xFF1D2021), snapshot.palette?.windowBg)
        assertEquals(Color(0xFFFBF1C7), snapshot.palette?.windowFg)
        assertEquals(Color(0.5f, 0.75f, 0.25f, 1f), snapshot.palette?.accent)
        assertEquals(Color(0xFFFBF1C7).copy(alpha = 0.15f), snapshot.palette?.border)
    }

    @Test
    fun `newer gtk-4_0 settings ini does not inherit stale dark preference from older gtk-3_0 settings ini`() {
        val homeDir = Files.createDirectories(tempDirectory.resolve("home"))
        val configDir = Files.createDirectories(tempDirectory.resolve("config"))

        val gtk3Dir = Files.createDirectories(configDir.resolve("gtk-3.0"))
        val gtk3File = gtk3Dir.resolve("settings.ini")
        Files.writeString(
            gtk3File,
            """
            [Settings]
            gtk-theme-name=Gruvbox-Dark
            gtk-application-prefer-dark-theme=true
            """.trimIndent(),
        )
        Files.setLastModifiedTime(
            gtk3File,
            java.nio.file.attribute.FileTime
                .fromMillis(1_000_000L),
        )

        val gtk4Dir = Files.createDirectories(configDir.resolve("gtk-4.0"))
        val gtk4File = gtk4Dir.resolve("settings.ini")
        Files.writeString(
            gtk4File,
            """
            [Settings]
            gtk-theme-name=Adwaita
            """.trimIndent(),
        )
        Files.setLastModifiedTime(
            gtk4File,
            java.nio.file.attribute.FileTime
                .fromMillis(2_000_000L),
        )

        val snapshot =
            GtkThemeDetector.detect(
                environment = mapOf("HOME" to homeDir.toString()),
                configHome = configDir,
                settingReader = { key ->
                    if (key == "dconf-color-scheme") "'prefer-light'" else null
                },
            )

        assertFalse(snapshot.prefersDark)
        assertEquals(Color(0xFFFAFAFA), snapshot.palette?.windowBg)
    }

    @Test
    fun `appearance mode preference is persisted`() {
        val preferences =
            Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            val settings = AppearanceModeSettings(preferences)

            assertEquals(AppearanceMode.SYSTEM, settings.load())
            settings.save(AppearanceMode.DARK)
            assertEquals(AppearanceMode.DARK, settings.load())
            settings.save(AppearanceMode.BLACK)
            assertEquals(AppearanceMode.BLACK, settings.load())
        } finally {
            preferences.removeNode()
            preferences.flush()
        }
    }
}
