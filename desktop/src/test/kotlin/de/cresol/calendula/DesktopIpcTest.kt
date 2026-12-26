package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class DesktopIpcTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `parseLaunchArgs handles date, new event, event UID, sync, background, and quit flags`() {
        val parsed =
            parseLaunchArgs(
                arrayOf("--new", "--date", "2026-12-03", "--event=uid-42@radicale", "--sync"),
            )
        assertEquals(LocalDate.of(2026, 12, 3), parsed.date)
        assertTrue(parsed.newEvent)
        assertEquals("uid-42@radicale", parsed.eventUid)
        assertTrue(parsed.sync)
        assertTrue(parsed.focus)
        assertFalse(parsed.background)
        assertFalse(parsed.quit)

        val bg = parseLaunchArgs(arrayOf("--background"))
        assertTrue(bg.background)
        assertFalse(bg.focus)

        val quit = parseLaunchArgs(arrayOf("--quit"))
        assertTrue(quit.quit)
        assertFalse(quit.focus)
    }

    @Test
    fun `parseLaunchArgs accepts an ics file path or file uri as an open action`() {
        val path = parseLaunchArgs(arrayOf("/tmp/team event.ics"))
        assertEquals("/tmp/team event.ics", path.openIcsPath)
        assertTrue(path.hasAction())
        assertTrue(path.focus)

        val uri = parseLaunchArgs(arrayOf("--background", "file:///tmp/My%20Event.ics"))
        assertEquals("/tmp/My Event.ics", uri.openIcsPath)
        assertTrue(uri.background)
        assertFalse(uri.focus)

        val vcs = parseLaunchArgs(arrayOf("--ics=/tmp/legacy.vcs"))
        assertEquals("/tmp/legacy.vcs", vcs.openIcsPath)

        val notIcs = parseLaunchArgs(arrayOf("--date", "2026-12-03"))
        assertEquals(null, notIcs.openIcsPath)
    }

    @Test
    fun `ics launch command round trips through single-instance ipc`() {
        val socketPath = tempDir.resolve("ics.sock")
        val received = AtomicReference<CalendulaLaunchCommand>()
        val latch = CountDownLatch(1)
        val server =
            DesktopIpc.startServer(socketPath) { cmd ->
                received.set(cmd)
                latch.countDown()
            }
        requireNotNull(server)
        try {
            val expected = CalendulaLaunchCommand(openIcsPath = "/tmp/Team Meeting.ics", focus = true)
            assertTrue(DesktopIpc.trySendToRunningInstance(expected, socketPath))
            assertTrue(latch.await(3, TimeUnit.SECONDS))
            assertEquals(expected, received.get())
        } finally {
            server.close()
        }
    }

    @Test
    fun `desktop entry registers ics mime types and forwards file uris`() {
        val entry =
            generateSequence(
                java.nio.file.Path
                    .of("")
                    .toAbsolutePath(),
            ) { it.parent }
                .map { dir -> dir.resolve("desktop/calendula-desktop.desktop") }
                .filter {
                    java.nio.file.Files
                        .isRegularFile(it)
                }.firstOrNull()
                ?: error("desktop/calendula-desktop.desktop not found")
        val content =
            java.nio.file.Files
                .readString(entry)
        assertTrue(content.lineSequence().any { it.startsWith("Exec=") && it.contains("%U") }, content)
        val mime = content.lineSequence().first { it.startsWith("MimeType=") }
        assertTrue(mime.contains("text/calendar"), mime)
        assertTrue(mime.contains("text/x-vcalendar"), mime)
        assertTrue(mime.contains("application/ics"), mime)
    }

    @Test
    fun `window size helpers support fractional compose scale cleanly`() {
        assertEquals(1.6f, parseRequestedUiScale(" 1.6 "))
        assertEquals(null, parseRequestedUiScale("abc"))
        assertEquals(null, parseRequestedUiScale("9.0"))
        assertEquals(
            2304 to 1440,
            computeInitialWindowSizePx(
                screenWidth = 2560,
                screenHeight = 1600,
                awtDensity = 1.0f,
                requestedUiScale = 1.6f,
            ),
        )
        assertEquals(
            1152 to 720,
            computeInitialWindowSizePx(
                screenWidth = 1280,
                screenHeight = 800,
                awtDensity = 2.0f,
                requestedUiScale = null,
            ),
        )
    }

    @Test
    fun `stripNixLdLibraryPath removes nix-ld entries while preserving others`() {
        assertEquals(
            "/custom/lib:/more/lib",
            stripNixLdLibraryPath(
                "/nix/store/abc-ld-library-path/share/nix-ld/lib:/custom/lib:/more/lib",
            ),
        )
        assertEquals(
            null,
            stripNixLdLibraryPath("/nix/store/abc-ld-library-path/share/nix-ld/lib"),
        )
        assertEquals(null, stripNixLdLibraryPath(null))
    }

    @Test
    fun `single-instance unix socket delivers launch command to running server`() {
        val socketPath = tempDir.resolve("cal.sock")
        assertFalse(DesktopIpc.trySendToRunningInstance(CalendulaLaunchCommand(), socketPath))

        val received = AtomicReference<CalendulaLaunchCommand>()
        val latch = CountDownLatch(1)
        val server =
            DesktopIpc.startServer(socketPath) { cmd ->
                received.set(cmd)
                latch.countDown()
            }
        requireNotNull(server)

        try {
            val expected =
                CalendulaLaunchCommand(
                    date = LocalDate.of(2026, 11, 28),
                    newEvent = true,
                    eventUid = "ev@test",
                    sync = true,
                    focus = true,
                )
            assertTrue(DesktopIpc.trySendToRunningInstance(expected, socketPath))
            assertTrue(latch.await(3, TimeUnit.SECONDS))
            assertEquals(expected, received.get())
        } finally {
            server.close()
        }
    }
}
