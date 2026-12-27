package de.cresol.calendula

import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Manages an opt-in XDG application menu desktop entry and hicolor icon for Kalend. */
internal object DesktopEntryIntegration {
    internal const val FILE_NAME: String = "kalend.desktop"
    internal const val ICON_FILE_NAME: String = "kalend.png"
    private const val MANAGED_MARKER = "X-Calendula-Managed=true"
    private const val ICON_RESOURCE = "kalend.png"

    fun isInstalled(): Boolean =
        runCatching {
            isInstalled(entryPath(System.getenv(), ReminderAutostart.userHome()))
        }.getOrDefault(false)

    fun setInstalled(installed: Boolean): Boolean =
        runCatching {
            val environment = System.getenv()
            val home = ReminderAutostart.userHome()
            val entry = entryPath(environment, home)
            val icon = iconPath(environment, home)
            if (!installed) {
                val removed = setInstalled(entry, icon, installed = false, command = null, iconBytes = null)
                if (removed) refreshDesktopCaches(entry.parent, dataHome(environment, home).resolve("icons/hicolor"))
                return@runCatching removed
            }
            val command =
                ReminderAutostart.resolveLaunchCommand(
                    environment = environment,
                    appImage = environment["APPIMAGE"],
                    jpackageAppPath = System.getProperty("jpackage.app-path"),
                    codeSourcePath = ReminderAutostart.codeSourcePath(),
                    javaCommand =
                        ProcessHandle
                            .current()
                            .info()
                            .command()
                            .orElse(null),
                    javaHome = System.getProperty("java.home"),
                    home = home,
                    classpath = System.getProperty("java.class.path"),
                ) ?: return@runCatching false
            val iconBytes = loadBundledIconBytes()
            val written = setInstalled(entry, icon, installed = true, command = command, iconBytes = iconBytes)
            if (written) refreshDesktopCaches(entry.parent, dataHome(environment, home).resolve("icons/hicolor"))
            written
        }.getOrDefault(false)

    internal fun dataHome(
        environment: Map<String, String>,
        home: Path,
    ): Path {
        val xdgData =
            environment["XDG_DATA_HOME"]
                ?.takeIf(String::isNotBlank)
                ?.let { raw -> runCatching { Path.of(raw) }.getOrNull() }
                ?.takeIf { it.isAbsolute }
        return xdgData ?: home.resolve(".local").resolve("share")
    }

    internal fun entryPath(
        environment: Map<String, String>,
        home: Path,
    ): Path = dataHome(environment, home).resolve("applications").resolve(FILE_NAME)

    internal fun iconPath(
        environment: Map<String, String>,
        home: Path,
    ): Path =
        dataHome(environment, home)
            .resolve("icons")
            .resolve("hicolor")
            .resolve("256x256")
            .resolve("apps")
            .resolve(ICON_FILE_NAME)

    internal fun isInstalled(entryPath: Path): Boolean =
        runCatching {
            if (!Files.isRegularFile(entryPath, LinkOption.NOFOLLOW_LINKS)) return@runCatching false
            val text = Files.readString(entryPath, StandardCharsets.UTF_8)
            isManagedContent(text)
        }.getOrDefault(false)

    internal fun setInstalled(
        entryPath: Path,
        iconPath: Path,
        installed: Boolean,
        command: List<String>?,
        iconBytes: ByteArray?,
    ): Boolean =
        runCatching {
            if (!installed) {
                if (!Files.exists(entryPath, LinkOption.NOFOLLOW_LINKS)) return@runCatching true
                if (!isManagedEntry(entryPath)) return@runCatching false
                val deleted = runCatching { Files.delete(entryPath) }.isSuccess
                if (deleted) {
                    runCatching { Files.deleteIfExists(iconPath) }
                }
                return@runCatching deleted
            }
            if (command.isNullOrEmpty()) return@runCatching false
            val content = renderDesktopEntry(command) ?: return@runCatching false
            val parent = entryPath.parent ?: return@runCatching false
            if (Files.exists(entryPath, LinkOption.NOFOLLOW_LINKS) && !isManagedEntry(entryPath)) {
                return@runCatching false
            }
            if (iconBytes != null && iconBytes.isNotEmpty()) {
                val iconParent = iconPath.parent
                if (iconParent != null) {
                    Files.createDirectories(iconParent)
                    writeAtomic(iconPath, iconBytes)
                }
            }
            Files.createDirectories(parent)
            writeAtomic(entryPath, content.toByteArray(StandardCharsets.UTF_8))
        }.getOrDefault(false)

    internal fun renderDesktopEntry(command: List<String>): String? {
        if (command.isEmpty()) return null
        val args = mutableListOf<String>()
        for (arg in command) {
            val quoted = ReminderAutostart.quoteExecArgument(arg) ?: return null
            args.add(quoted)
        }
        return buildString {
            appendLine("[Desktop Entry]")
            appendLine("Type=Application")
            appendLine("Version=1.0")
            appendLine("Name=Kalend")
            appendLine("GenericName=Calendar")
            appendLine("Comment=An unofficial Material 3 Expressive calendar for the Linux desktop, based on Calendula")
            appendLine("Exec=${args.joinToString(" ")} %U")
            appendLine("Icon=kalend")
            appendLine("Terminal=false")
            appendLine("Categories=Office;Calendar;")
            appendLine("MimeType=text/calendar;text/x-vcalendar;application/ics;")
            appendLine("Keywords=calendar;caldav;events;agenda;schedule;kalend;")
            appendLine("StartupNotify=true")
            appendLine("StartupWMClass=de-cresol-calendula-MainKt")
            appendLine(MANAGED_MARKER)
        }
    }

    private fun writeAtomic(
        target: Path,
        bytes: ByteArray,
    ): Boolean {
        val parent = target.parent ?: return false
        var temp: Path? = null
        return try {
            temp = Files.createTempFile(parent, ".kalend-desktop-", ".tmp")
            Files.write(temp, bytes)
            try {
                Files.move(
                    temp,
                    target,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
            }
            temp = null
            true
        } catch (_: Exception) {
            false
        } finally {
            temp?.let { leftover -> runCatching { Files.deleteIfExists(leftover) } }
        }
    }

    private fun isManagedEntry(entryPath: Path): Boolean =
        runCatching {
            if (!Files.isRegularFile(entryPath, LinkOption.NOFOLLOW_LINKS)) return@runCatching false
            isManagedContent(Files.readString(entryPath, StandardCharsets.UTF_8))
        }.getOrDefault(false)

    private fun isManagedContent(content: String): Boolean {
        val lines = content.lineSequence().map(String::trim).toSet()
        return "[Desktop Entry]" in lines && MANAGED_MARKER in lines
    }

    private fun loadBundledIconBytes(): ByteArray? =
        runCatching {
            DesktopEntryIntegration::class.java.classLoader
                ?.getResourceAsStream(ICON_RESOURCE)
                ?.use { it.readBytes() }
        }.getOrNull()

    private fun refreshDesktopCaches(
        applicationsDir: Path?,
        hicolorDir: Path?,
    ) {
        if (applicationsDir != null) {
            runCatching {
                ProcessBuilder("update-desktop-database", applicationsDir.toString())
                    .redirectErrorStream(true)
                    .start()
            }
        }
        if (hicolorDir != null) {
            runCatching {
                ProcessBuilder("gtk-update-icon-cache", "-q", "-t", hicolorDir.toString())
                    .redirectErrorStream(true)
                    .start()
            }
        }
    }
}
