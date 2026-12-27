package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.URI

class OpenSourceLicensesTest {
    @Test
    fun `notices cover major runtime dependency families and use secure links`() {
        val notices = DesktopOpenSourceLicenses.all.associateBy { it.name }

        assertTrue("AndroidX runtime components" in notices)
        assertTrue("Skiko graphics backend" in notices)
        assertTrue("SQLite" in notices)
        assertTrue("SQLite JDBC" in notices)
        assertTrue("Jackson Core" in notices)
        assertEquals("FreeBSD License (BSD-2-Clause)", notices.getValue("Biweekly").license)
        assertEquals("MIT", notices.getValue("Vinnie").license)

        assertTrue(
            DesktopOpenSourceLicenses.all.all { notice ->
                notice.sourceUrl.startsWith("https://") &&
                    notice.licenseUrl.startsWith("https://")
            },
        )
    }

    @Test
    fun `subtitles use compact copyright and license formatting`() {
        val notices = DesktopOpenSourceLicenses.all.associateBy { it.name }

        assertEquals(
            "© JetBrains s.r.o. · Apache-2.0",
            notices.getValue("Skiko graphics backend").subtitle(),
        )
        assertEquals(
            "© 2015 Google Inc. · Apache-2.0",
            notices.getValue("Roboto").subtitle(),
        )
    }

    @Test
    fun `copy describes source links and adapted attributions accurately`() {
        assertTrue(OPEN_SOURCE_LICENSES_INTRO.contains("Select any entry to open its source code"))
        assertTrue(OPEN_SOURCE_LICENSES_FOOTER.contains("adapted"))
        assertTrue(DesktopOpenSourceLicenses.all.any { "Calendula by Jean-Luc Makiola" in it.name })
    }

    @Test
    fun `external url helper only opens secure links`() {
        val opened = mutableListOf<URI>()
        openExternalUrl("https://example.test/source", opened::add)
        assertEquals(listOf(URI("https://example.test/source")), opened)
        opened.clear()
        openExternalUrl("http://example.test/source", opened::add)
        openExternalUrl("file:///etc/passwd", opened::add)
        assertTrue(opened.isEmpty())
    }
}
