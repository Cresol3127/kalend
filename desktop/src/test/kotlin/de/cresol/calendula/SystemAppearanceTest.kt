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
    fun `appearance mode preference is persisted`() {
        val preferences =
            Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            val settings = AppearanceModeSettings(preferences)

            assertEquals(AppearanceMode.SYSTEM, settings.load())
            settings.save(AppearanceMode.DARK)

            assertEquals(AppearanceMode.DARK, settings.load())
        } finally {
            preferences.removeNode()
            preferences.flush()
        }
    }
}
