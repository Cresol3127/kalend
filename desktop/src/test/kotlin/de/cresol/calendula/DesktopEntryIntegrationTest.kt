package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class DesktopEntryIntegrationTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `entryPath and iconPath respect XDG_DATA_HOME with local share fallback`() {
        val home = tempDir.resolve("home")
        val fallbackEntry = DesktopEntryIntegration.entryPath(emptyMap(), home)
        val fallbackIcon = DesktopEntryIntegration.iconPath(emptyMap(), home)
        assertEquals(home.resolve(".local/share/applications/kalend.desktop"), fallbackEntry)
        assertEquals(home.resolve(".local/share/icons/hicolor/256x256/apps/kalend.png"), fallbackIcon)

        val customData = tempDir.resolve("custom-data")
        val customEntry =
            DesktopEntryIntegration.entryPath(
                mapOf("XDG_DATA_HOME" to customData.toString()),
                home,
            )
        assertEquals(customData.resolve("applications/kalend.desktop"), customEntry)
    }

    @Test
    fun `renderDesktopEntry quotes executable path and registers ics mime types`() {
        val rendered =
            DesktopEntryIntegration.renderDesktopEntry(
                listOf("/home/cresol/My Apps/Kalend.AppImage"),
            )
        assertNotNull(rendered)
        val text = rendered!!
        assertTrue(text.contains("Name=Kalend"))
        assertTrue(text.contains("Exec=\"/home/cresol/My Apps/Kalend.AppImage\" %U"))
        assertTrue(text.contains("Icon=kalend"))
        assertTrue(text.contains("MimeType=text/calendar;text/x-vcalendar;application/ics;"))
        assertTrue(text.contains("X-Calendula-Managed=true"))
    }

    @Test
    fun `setInstalled writes and removes managed desktop entry and icon without touching unmanaged files`() {
        val entry = tempDir.resolve("applications/kalend.desktop")
        val icon = tempDir.resolve("icons/hicolor/256x256/apps/kalend.png")
        val fakePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)

        assertFalse(DesktopEntryIntegration.isInstalled(entry))
        assertTrue(
            DesktopEntryIntegration.setInstalled(
                entryPath = entry,
                iconPath = icon,
                installed = true,
                command = listOf("/usr/local/bin/kalend"),
                iconBytes = fakePng,
            ),
        )
        assertTrue(DesktopEntryIntegration.isInstalled(entry))
        assertTrue(Files.isRegularFile(icon))

        assertTrue(
            DesktopEntryIntegration.setInstalled(
                entryPath = entry,
                iconPath = icon,
                installed = false,
                command = null,
                iconBytes = null,
            ),
        )
        assertFalse(DesktopEntryIntegration.isInstalled(entry))
        assertFalse(Files.exists(entry))
        assertFalse(Files.exists(icon))

        // Unmanaged user file must never be overwritten or deleted
        Files.createDirectories(entry.parent)
        Files.writeString(entry, "[Desktop Entry]\nName=Custom Kalend\n")
        assertFalse(DesktopEntryIntegration.isInstalled(entry))
        assertFalse(
            DesktopEntryIntegration.setInstalled(
                entryPath = entry,
                iconPath = icon,
                installed = true,
                command = listOf("/usr/local/bin/kalend"),
                iconBytes = fakePng,
            ),
        )
        assertFalse(
            DesktopEntryIntegration.setInstalled(
                entryPath = entry,
                iconPath = icon,
                installed = false,
                command = null,
                iconBytes = null,
            ),
        )
        assertTrue(Files.isRegularFile(entry))
    }
}
