package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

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
}
