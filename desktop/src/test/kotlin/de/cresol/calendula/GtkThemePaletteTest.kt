package de.cresol.calendula

import androidx.compose.ui.graphics.Color
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class GtkThemePaletteTest {
    @TempDir
    lateinit var tempDirectory: Path

    @Test
    fun `parseCssColor handles hex rgb rgba transparent and invalid values`() {
        assertEquals(Color(0xFF7DAEA3), GtkThemeDetector.parseCssColor("#7daea3"))
        assertEquals(Color(0x801D2021), GtkThemeDetector.parseCssColor("#1d202180"))
        assertEquals(Color(0xFFEEEEEE), GtkThemeDetector.parseCssColor("#EEE"))
        assertEquals(Color(0xFF1D2021), GtkThemeDetector.parseCssColor("rgb(29, 32, 33)"))
        assertEquals(
            Color(29 / 255f, 32 / 255f, 33 / 255f, 0.87f),
            GtkThemeDetector.parseCssColor("rgba(29, 32, 33, 0.87)"),
        )
        assertEquals(Color.Transparent, GtkThemeDetector.parseCssColor("transparent"))
        assertEquals(Color.Black, GtkThemeDetector.parseCssColor("black"))
        assertEquals(Color.White, GtkThemeDetector.parseCssColor("white"))
        assertEquals(Color(0.5f, 0.5f, 0.5f, 1f), GtkThemeDetector.parseCssColor("mix(#fff, #000, 0.5)"))
        assertEquals(Color(1f, 1f, 1f, 0.5f), GtkThemeDetector.parseCssColor("alpha(#ffffff, 0.5)"))
        assertNotNull(GtkThemeDetector.parseCssColor("shade(#7daea3, 1.1)"))
        assertNotNull(GtkThemeDetector.parseCssColor("lighter(#7daea3)"))
        assertNotNull(GtkThemeDetector.parseCssColor("darker(#7daea3)"))

        assertNull(GtkThemeDetector.parseCssColor(""))
        assertNull(GtkThemeDetector.parseCssColor("#12345"))
        assertNull(GtkThemeDetector.parseCssColor("#GGGGGG"))
        assertNull(GtkThemeDetector.parseCssColor("rgb(1, 2)"))
        assertNull(GtkThemeDetector.parseCssColor("alpha(@window_fg_color, 0.5)"))
        assertNull(GtkThemeDetector.parseCssColor("linear-gradient(#000, #fff)"))
        assertNull(GtkThemeDetector.parseCssColor("@some_alias"))
    }

    @Test
    fun `parseDefineColors resolves aliases functions and ignores cycles and unsupported expressions`() {
        val css =
            """
            /* @define-color ignored_comment #000000; */
            @define-color base_bg #1d2021;
            @define-color window_bg_color @base_bg;
            @define-color alias_chain @window_bg_color;
            @define-color cycle_a @cycle_b;
            @define-color cycle_b @cycle_a;
            @define-color mixed mix(#ffffff, #000000, 0.5);
            @define-color alpha_expr alpha(@base_bg, 0.5);
            @define-color shaded_expr shade(@base_bg, 1.2);
            @define-color unsupported linear-gradient(#000, #fff);
            @define-color accent_color rgba(125, 174, 163, 1.0);
            """.trimIndent()

        val tokens = GtkThemeDetector.parseDefineColors(css)

        assertEquals(Color(0xFF1D2021), tokens["base_bg"])
        assertEquals(Color(0xFF1D2021), tokens["window_bg_color"])
        assertEquals(Color(0xFF1D2021), tokens["alias_chain"])
        assertEquals(Color(0xFF7DAEA3), tokens["accent_color"])
        assertEquals(Color(0.5f, 0.5f, 0.5f, 1f), tokens["mixed"])
        assertEquals(Color(0xFF1D2021).copy(alpha = 0.5f), tokens["alpha_expr"])
        assertNotNull(tokens["shaded_expr"])
        assertNull(tokens["ignored_comment"])
        assertNull(tokens["cycle_a"])
        assertNull(tokens["cycle_b"])
        assertNull(tokens["unsupported"])
    }

    @Test
    fun `detect parses Gruvbox gtk-4_0 css into expected palette and dark flag`() {
        val gtk4Dir = Files.createDirectories(tempDirectory.resolve("gtk-4.0"))
        Files.writeString(
            gtk4Dir.resolve("gtk.css"),
            """
            @define-color accent_bg_color #7daea3;
            @define-color accent_fg_color rgba(29, 32, 33, 0.87);
            @define-color accent_color #7daea3;
            @define-color destructive_bg_color #c14a4a;
            @define-color success_bg_color #6c782e;
            @define-color warning_bg_color #b47109;
            @define-color error_bg_color #c14a4a;
            @define-color window_bg_color #1d2021;
            @define-color window_fg_color #fbf1c7;
            @define-color view_bg_color #282524;
            @define-color card_bg_color #282524;
            @define-color popover_bg_color #242220;
            @define-color borders rgba(251, 241, 199, 0.12);
            """.trimIndent(),
        )

        val snapshot =
            GtkThemeDetector.detect(
                environment = emptyMap(),
                configHome = tempDirectory,
                settingReader = { setting ->
                    if (setting == "dconf-gtk-theme") "'Gruvbox-Dark'" else null
                },
            )

        assertTrue(snapshot.prefersDark)
        val palette = snapshot.palette
        assertNotNull(palette)
        assertEquals(Color(0xFF1D2021), palette!!.windowBg)
        assertEquals(Color(0xFFFBF1C7), palette.windowFg)
        assertEquals(Color(0xFF282524), palette.viewBg)
        assertEquals(Color(0xFF282524), palette.cardBg)
        assertEquals(Color(0xFF242220), palette.popoverBg)
        assertEquals(Color(0xFF7DAEA3), palette.accent)
        assertEquals(Color(29 / 255f, 32 / 255f, 33 / 255f, 0.87f), palette.accentFg)
        assertEquals(Color(0xFFC14A4A), palette.error)
        assertEquals(Color(0xFFB47109), palette.warning)
        assertEquals(Color(0xFF6C782E), palette.success)
        assertEquals(Color(251 / 255f, 241 / 255f, 199 / 255f, 0.12f), palette.border)
    }

    @Test
    fun `gtkColorScheme maps palette tokens into opaque non-grayscale ColorScheme`() {
        val palette =
            GtkThemePalette(
                windowBg = Color(0xFF1D2021),
                windowFg = Color(0xFFFBF1C7),
                viewBg = Color(0xFF282524),
                cardBg = Color(0xFF282524),
                popoverBg = Color(0xFF242220),
                accent = Color(0xFF7DAEA3),
                accentFg = Color(29 / 255f, 32 / 255f, 33 / 255f, 0.87f),
                error = Color(0xFFC14A4A),
                warning = Color(0xFFB47109),
                success = Color(0xFF6C782E),
                border = Color(251 / 255f, 241 / 255f, 199 / 255f, 0.12f),
            )

        val scheme = gtkColorScheme(darkTheme = false, palette = palette)

        assertEquals(palette.windowBg, scheme.background)
        assertEquals(palette.windowFg, scheme.onSurface)
        assertEquals(palette.windowFg, scheme.onBackground)
        assertEquals(palette.accent, scheme.primary)
        assertEquals(palette.cardBg, scheme.surfaceContainer)
        assertEquals(palette.popoverBg, scheme.surfaceContainerHigh)
        assertEquals(palette.error, scheme.error)
        assertEquals(Color.White, scheme.onError)

        assertTrue(scheme.primary.red != scheme.primary.green || scheme.primary.green != scheme.primary.blue)
        assertTrue(scheme.tertiary.red != scheme.tertiary.green || scheme.tertiary.green != scheme.tertiary.blue)
        assertNotEquals(scheme.primary, scheme.secondary)
        assertNotEquals(scheme.primary, scheme.tertiary)

        val schemeColors =
            listOf(
                scheme.primary,
                scheme.onPrimary,
                scheme.primaryContainer,
                scheme.onPrimaryContainer,
                scheme.secondary,
                scheme.onSecondary,
                scheme.secondaryContainer,
                scheme.onSecondaryContainer,
                scheme.tertiary,
                scheme.onTertiary,
                scheme.tertiaryContainer,
                scheme.onTertiaryContainer,
                scheme.error,
                scheme.onError,
                scheme.errorContainer,
                scheme.onErrorContainer,
                scheme.background,
                scheme.onBackground,
                scheme.surface,
                scheme.onSurface,
                scheme.surfaceVariant,
                scheme.onSurfaceVariant,
                scheme.outline,
                scheme.outlineVariant,
                scheme.inverseSurface,
                scheme.inverseOnSurface,
                scheme.inversePrimary,
                scheme.surfaceDim,
                scheme.surfaceBright,
                scheme.surfaceContainerLowest,
                scheme.surfaceContainerLow,
                scheme.surfaceContainer,
                scheme.surfaceContainerHigh,
                scheme.surfaceContainerHighest,
            )
        assertTrue(schemeColors.all { it.alpha == 1f })
    }

    @Test
    fun `detect infers dark preference from dark gtk-4_0 css when desktop settings are absent`() {
        val fakeHome = Files.createDirectories(tempDirectory.resolve("home"))
        val fakeConfig = Files.createDirectories(tempDirectory.resolve("config"))
        val gtk4Dir = Files.createDirectories(fakeConfig.resolve("gtk-4.0"))
        Files.writeString(
            gtk4Dir.resolve("gtk.css"),
            """
            @define-color window_bg_color #1d2021;
            @define-color window_fg_color #fbf1c7;
            @define-color accent_bg_color #7daea3;
            """.trimIndent(),
        )

        val snapshot =
            GtkThemeDetector.detect(
                environment = mapOf("HOME" to fakeHome.toString()),
                configHome = fakeConfig,
                settingReader = { null },
            )

        assertTrue(snapshot.prefersDark)
        assertEquals(Color(0xFF1D2021), snapshot.palette?.windowBg)
        assertEquals(Color(0xFF7DAEA3), snapshot.palette?.accent)
    }

    @Test
    fun `detect resolves GTK_THEME before configHome and falls back to XDG_DATA_DIRS`() {
        val fakeHome = Files.createDirectories(tempDirectory.resolve("home"))
        val fakeConfig = Files.createDirectories(tempDirectory.resolve("config"))
        val configGtk4 = Files.createDirectories(fakeConfig.resolve("gtk-4.0"))
        Files.writeString(
            configGtk4.resolve("gtk.css"),
            "@define-color window_bg_color #222222;",
        )

        val envThemeDir = Files.createDirectories(fakeHome.resolve(".themes/CustomTheme/gtk-4.0"))
        Files.writeString(
            envThemeDir.resolve("gtk.css"),
            "@define-color window_bg_color #112233;",
        )

        val envSnapshot =
            GtkThemeDetector.detect(
                environment =
                    mapOf(
                        "HOME" to fakeHome.toString(),
                        "GTK_THEME" to "CustomTheme:dark",
                    ),
                configHome = fakeConfig,
                settingReader = { null },
            )
        assertTrue(envSnapshot.prefersDark)
        assertEquals(Color(0xFF112233), envSnapshot.palette?.windowBg)

        val xdgDataDir = Files.createDirectories(tempDirectory.resolve("xdg-data"))
        val emptyConfig = Files.createDirectories(tempDirectory.resolve("empty-config"))
        val xdgThemeDir = Files.createDirectories(xdgDataDir.resolve("themes/Gruvbox-Dark/gtk-4.0"))
        Files.writeString(
            xdgThemeDir.resolve("gtk.css"),
            "@define-color window_bg_color #1d2021;",
        )

        val xdgSnapshot =
            GtkThemeDetector.detect(
                environment =
                    mapOf(
                        "HOME" to fakeHome.toString(),
                        "XDG_DATA_DIRS" to xdgDataDir.toString(),
                    ),
                configHome = emptyConfig,
                settingReader = { setting ->
                    if (setting == "dconf-gtk-theme") "'Gruvbox-Dark'" else null
                },
            )
        assertTrue(xdgSnapshot.prefersDark)
        assertEquals(Color(0xFF1D2021), xdgSnapshot.palette?.windowBg)
    }
}
