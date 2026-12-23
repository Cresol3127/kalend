package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions

class ReminderAutostartTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `entry path uses absolute XDG_CONFIG_HOME and falls back to home config`() {
        val home = tempDir.resolve("home")
        assertEquals(
            tempDir.resolve("xdg/autostart/${ReminderAutostart.FILE_NAME}"),
            ReminderAutostart.entryPath(mapOf("XDG_CONFIG_HOME" to tempDir.resolve("xdg").toString()), home),
        )
        assertEquals(
            home.resolve(".config/autostart/${ReminderAutostart.FILE_NAME}"),
            ReminderAutostart.entryPath(mapOf("XDG_CONFIG_HOME" to "relative/path"), home),
        )
        assertEquals(
            home.resolve(".config/autostart/${ReminderAutostart.FILE_NAME}"),
            ReminderAutostart.entryPath(emptyMap(), home),
        )
    }

    @Test
    fun `desktop entry quotes and escapes arguments safely`() {
        val raw = "/tmp/a b/\\" + '$' + "HOME\"`%c"
        val rendered = ReminderAutostart.renderDesktopEntry(listOf(raw, "--background"))
        assertNotNull(rendered)
        val execLine = rendered!!.lineSequence().first { it.startsWith("Exec=") }
        val twoBackslashes = "\\\\"
        val sixBackslashes = "\\\\\\\\\\\\"
        val expectedExec =
            "Exec=\"/tmp/a b/" + sixBackslashes + "\$HOME" + twoBackslashes + "\"" +
                twoBackslashes + "`%%c\" \"--background\""
        assertEquals(expectedExec, execLine)
        assertTrue(rendered.contains("X-Calendula-Managed=true"))
        assertNull(ReminderAutostart.renderDesktopEntry(listOf("/tmp/app\n--background")))
        assertNull(ReminderAutostart.renderDesktopEntry(emptyList()))
    }

    @Test
    fun `setEnabled writes managed background entry and disable removes only it`() {
        val entry = tempDir.resolve("config/autostart/${ReminderAutostart.FILE_NAME}")
        assertFalse(ReminderAutostart.isEnabled(entry))
        assertTrue(ReminderAutostart.setEnabled(entry, false, null))
        assertFalse(Files.exists(entry))

        assertTrue(ReminderAutostart.setEnabled(entry, true, listOf("/opt/My App/calendula")))
        assertTrue(ReminderAutostart.isEnabled(entry))
        val content = Files.readString(entry, StandardCharsets.UTF_8)
        assertTrue(content.contains("Exec=\"/opt/My App/calendula\" \"--background\""))
        assertTrue(content.contains("X-Calendula-Managed=true"))

        assertTrue(ReminderAutostart.setEnabled(entry, false, null))
        assertFalse(Files.exists(entry))
        assertFalse(ReminderAutostart.isEnabled(entry))
    }

    @Test
    fun `unrelated desktop files and symlinks are never overwritten or removed`() {
        val autostart = tempDir.resolve("autostart")
        Files.createDirectories(autostart)
        val entry = autostart.resolve(ReminderAutostart.FILE_NAME)
        val original = "[Desktop Entry]\nType=Application\nName=Someone Else\nExec=/usr/bin/other\n"
        Files.writeString(entry, original, StandardCharsets.UTF_8)

        assertFalse(ReminderAutostart.isEnabled(entry))
        assertFalse(ReminderAutostart.setEnabled(entry, true, listOf("/opt/calendula")))
        assertFalse(ReminderAutostart.setEnabled(entry, false, null))
        assertEquals(original, Files.readString(entry, StandardCharsets.UTF_8))

        Files.delete(entry)
        val target = tempDir.resolve("target.desktop")
        Files.writeString(target, original, StandardCharsets.UTF_8)
        Files.createSymbolicLink(entry, target)
        assertFalse(ReminderAutostart.isEnabled(entry))
        assertFalse(ReminderAutostart.setEnabled(entry, true, listOf("/opt/calendula")))
        assertFalse(ReminderAutostart.setEnabled(entry, false, null))
        assertTrue(Files.isSymbolicLink(entry))
        assertEquals(original, Files.readString(target, StandardCharsets.UTF_8))
    }

    @Test
    fun `setEnabled reports failure when autostart directory cannot be created`() {
        val blocked = tempDir.resolve("blocked")
        Files.writeString(blocked, "not a directory", StandardCharsets.UTF_8)
        val entry = blocked.resolve("autostart/${ReminderAutostart.FILE_NAME}")
        assertFalse(ReminderAutostart.setEnabled(entry, true, listOf("/opt/calendula")))
    }

    @Test
    fun `launch command resolution prefers AppImage then packaged then installed then dev`() {
        val home = tempDir.resolve("home-${System.nanoTime()}")
        val appImage = writeExecutable(tempDir.resolve("apps/Calendula.AppImage"))
        val appPath = writeExecutable(tempDir.resolve("jpackage/bin/calendula-desktop"))
        val packagedRoot = tempDir.resolve("packaged-${System.nanoTime()}")
        val packagedLauncher = writeExecutable(packagedRoot.resolve("bin/calendula-desktop"))
        val packagedJar = packagedRoot.resolve("lib/app/app.jar")
        Files.createDirectories(packagedJar.parent)
        Files.writeString(packagedJar, "", StandardCharsets.UTF_8)
        val installedLauncher = writeExecutable(home.resolve(".local/bin/calendula-desktop"))
        val java = writeExecutable(tempDir.resolve("jdk/bin/java"))

        assertEquals(
            listOf(appImage.toString()),
            ReminderAutostart.resolveLaunchCommand(
                environment = emptyMap(),
                appImage = appImage.toString(),
                jpackageAppPath = appPath.toString(),
                codeSourcePath = packagedJar,
                javaCommand = java.toString(),
                javaHome = tempDir.resolve("jdk").toString(),
                home = home,
                classpath = "app.jar",
            ),
        )
        assertEquals(
            listOf(appPath.toString()),
            ReminderAutostart.resolveLaunchCommand(
                environment = mapOf("CALENDULA_LAUNCHER" to installedLauncher.toString()),
                appImage = tempDir.resolve("missing.AppImage").toString(),
                jpackageAppPath = appPath.toString(),
                codeSourcePath = packagedJar,
                javaCommand = java.toString(),
                javaHome = tempDir.resolve("jdk").toString(),
                home = home,
                classpath = "app.jar",
            ),
        )
        assertEquals(
            listOf(installedLauncher.toString()),
            ReminderAutostart.resolveLaunchCommand(
                environment = mapOf("CALENDULA_LAUNCHER" to installedLauncher.toString()),
                appImage = null,
                jpackageAppPath = null,
                codeSourcePath = packagedJar,
                javaCommand = java.toString(),
                javaHome = tempDir.resolve("jdk").toString(),
                home = home,
                classpath = "app.jar",
            ),
        )
        assertEquals(
            listOf(packagedLauncher.toString()),
            ReminderAutostart.resolveLaunchCommand(
                environment = emptyMap(),
                appImage = null,
                jpackageAppPath = null,
                codeSourcePath = packagedJar,
                javaCommand = java.toString(),
                javaHome = tempDir.resolve("jdk").toString(),
                home = home,
                classpath = "app.jar",
            ),
        )
        val nixHome = tempDir.resolve("nix-home-${System.nanoTime()}")
        val nixRoot = nixHome.resolve(".local/opt/calendula-desktop")
        writeExecutable(nixRoot.resolve("bin/calendula-desktop"))
        val nixJar = nixRoot.resolve("lib/app/app.jar")
        Files.createDirectories(nixJar.parent)
        Files.writeString(nixJar, "", StandardCharsets.UTF_8)
        val nixLauncher = writeExecutable(nixHome.resolve(".local/bin/calendula-desktop"))
        assertEquals(
            listOf(nixLauncher.toString()),
            ReminderAutostart.resolveLaunchCommand(
                environment = emptyMap(),
                appImage = null,
                jpackageAppPath = null,
                codeSourcePath = nixJar,
                javaCommand = java.toString(),
                javaHome = tempDir.resolve("jdk").toString(),
                home = nixHome,
                classpath = "app.jar",
            ),
        )
        assertEquals(
            listOf(installedLauncher.toString()),
            ReminderAutostart.resolveLaunchCommand(
                environment = emptyMap(),
                appImage = null,
                jpackageAppPath = null,
                codeSourcePath = null,
                javaCommand = java.toString(),
                javaHome = tempDir.resolve("jdk").toString(),
                home = home,
                classpath = "app.jar",
            ),
        )
        assertEquals(
            listOf(java.toString(), "-cp", "app.jar", "de.cresol.calendula.MainKt"),
            ReminderAutostart.resolveLaunchCommand(
                environment = emptyMap(),
                appImage = null,
                jpackageAppPath = null,
                codeSourcePath = null,
                javaCommand = java.toString(),
                javaHome = tempDir.resolve("jdk").toString(),
                home = tempDir.resolve("empty-home-${System.nanoTime()}"),
                classpath = "app.jar",
            ),
        )
    }

    private fun writeExecutable(path: Path): Path {
        Files.createDirectories(path.parent)
        Files.writeString(path, "#!/bin/sh\nexit 0\n", StandardCharsets.UTF_8)
        Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rwxr-xr-x"))
        return path
    }
}
