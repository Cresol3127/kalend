package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class CustomFontsTest {
    private fun bundledFontBytes(name: String): ByteArray =
        checkNotNull(javaClass.classLoader.getResourceAsStream("fonts/$name")).use { it.readBytes() }

    @Test
    fun `import copies a valid font into role storage and clear removes it`(
        @TempDir dir: Path,
    ) {
        val source = dir.resolve("chosen.ttf")
        val bytes = bundledFontBytes("AtkinsonHyperlegible-Regular.ttf")
        Files.write(source, bytes)

        assertTrue(CustomFontStore.import(FontRole.BRAND, source, dir.resolve("fonts")))
        val stored = CustomFontStore.file(FontRole.BRAND, dir.resolve("fonts"))
        assertTrue(CustomFontStore.exists(FontRole.BRAND, dir.resolve("fonts")))
        assertArrayEquals(bytes, Files.readAllBytes(stored))
        assertNull(CustomFontStore.file(FontRole.PLAIN, dir.resolve("fonts")).takeIf(Files::exists))
        assertNotNull(customFontFamily(FontRole.BRAND, dir.resolve("fonts")))

        CustomFontStore.clear(FontRole.BRAND, dir.resolve("fonts"))
        assertFalse(CustomFontStore.exists(FontRole.BRAND, dir.resolve("fonts")))
        assertNull(customFontFamily(FontRole.BRAND, dir.resolve("fonts")))
    }

    @Test
    fun `invalid import keeps the previous font and reports failure`(
        @TempDir dir: Path,
    ) {
        val fonts = dir.resolve("fonts")
        val source = dir.resolve("chosen.ttf")
        Files.write(source, bundledFontBytes("AtkinsonHyperlegible-Regular.ttf"))
        assertTrue(CustomFontStore.import(FontRole.PLAIN, source, fonts))
        val previous = Files.readAllBytes(CustomFontStore.file(FontRole.PLAIN, fonts))

        val garbage = dir.resolve("garbage.ttf")
        Files.writeString(garbage, "not a font")
        assertFalse(CustomFontStore.import(FontRole.PLAIN, garbage, fonts))
        assertArrayEquals(previous, Files.readAllBytes(CustomFontStore.file(FontRole.PLAIN, fonts)))

        assertFalse(CustomFontStore.import(FontRole.PLAIN, dir.resolve("missing.ttf"), fonts))
        assertArrayEquals(previous, Files.readAllBytes(CustomFontStore.file(FontRole.PLAIN, fonts)))
    }

    @Test
    fun `custom font token resolves to the role file and falls back to system when absent`(
        @TempDir dir: Path,
    ) {
        val fonts = dir.resolve("fonts")
        val source = dir.resolve("chosen.ttf")
        Files.write(source, bundledFontBytes("Lora.ttf"))
        assertTrue(CustomFontStore.import(FontRole.BRAND, source, fonts))

        val resolved = resolveFontFamily(AppFont.CUSTOM, FontRole.BRAND, fonts)
        assertEquals(CalendulaFontFamily, resolveFontFamily(AppFont.CUSTOM, FontRole.PLAIN, fonts))
        assertNotNull(resolved)
        assertTrue(resolved != CalendulaFontFamily)
        assertEquals(AppFont.LORA.fontFamily(), resolveFontFamily(AppFont.LORA, FontRole.BRAND, fonts))
    }
}
