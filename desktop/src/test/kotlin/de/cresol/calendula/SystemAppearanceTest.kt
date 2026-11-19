package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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
