package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.net.URI

class DesktopProjectTest {
    @Test
    fun `desktop actions open the public project and its default branch documents`() {
        val destinations = mutableListOf<URI>()
        listOf(DesktopProject.SOURCE, DesktopProject.LICENSE, DesktopProject.CONTRIBUTE).forEach {
            openExternalUrl(it, destinations::add)
        }
        val root = "https://github.com/Cresol3127/calendula-desktop"
        assertEquals(
            listOf(root, "$root/blob/HEAD/LICENSE", "$root/blob/HEAD/CONTRIBUTING.md"),
            destinations.map(URI::toString),
        )
    }

    @Test
    fun `report opens the desktop bug form without attaching any data`() {
        val opened = mutableListOf<URI>()
        openExternalUrl(DesktopProject.REPORT, opened::add)
        assertEquals(
            URI("https://github.com/Cresol3127/calendula-desktop/issues/new?template=bug.yml"),
            opened.single(),
        )
    }
}
