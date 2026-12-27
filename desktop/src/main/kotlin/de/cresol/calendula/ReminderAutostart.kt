package de.cresol.calendula

import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Manages an opt-in XDG autostart desktop entry for background reminders. */
internal object ReminderAutostart {
    internal const val FILE_NAME: String = "calendula-desktop-reminders.desktop"
    private const val MANAGED_MARKER = "X-Calendula-Managed=true"
    private const val MAIN_CLASS = "de.cresol.calendula.MainKt"
    private const val BACKGROUND_ARG = "--background"
    private const val LAUNCHER_NAME = "calendula-desktop"
    private const val MAX_PACKAGE_PARENT_DEPTH = 4

    fun isEnabled(): Boolean =
        runCatching {
            isEnabled(entryPath(System.getenv(), userHome()))
        }.getOrDefault(false)

    fun setEnabled(enabled: Boolean): Boolean =
        runCatching {
            val environment = System.getenv()
            val entry = entryPath(environment, userHome())
            if (!enabled) return@runCatching setEnabled(entry, false, null)
            val command =
                resolveLaunchCommand(
                    environment = environment,
                    appImage = environment["APPIMAGE"],
                    jpackageAppPath = System.getProperty("jpackage.app-path"),
                    codeSourcePath = codeSourcePath(),
                    javaCommand =
                        ProcessHandle
                            .current()
                            .info()
                            .command()
                            .orElse(null),
                    javaHome = System.getProperty("java.home"),
                    home = userHome(),
                    classpath = System.getProperty("java.class.path"),
                ) ?: return@runCatching false
            setEnabled(entry, true, command)
        }.getOrDefault(false)

    internal fun entryPath(
        environment: Map<String, String>,
        home: Path,
    ): Path {
        val xdgConfig =
            environment["XDG_CONFIG_HOME"]
                ?.takeIf(String::isNotBlank)
                ?.let { raw -> runCatching { Path.of(raw) }.getOrNull() }
                ?.takeIf { it.isAbsolute }
        val configHome = xdgConfig ?: home.resolve(".config")
        return configHome.resolve("autostart").resolve(FILE_NAME)
    }

    internal fun isEnabled(entryPath: Path): Boolean =
        runCatching {
            if (!Files.isRegularFile(entryPath, LinkOption.NOFOLLOW_LINKS)) return@runCatching false
            val text = Files.readString(entryPath, StandardCharsets.UTF_8)
            if (!isManagedContent(text)) return@runCatching false
            val lines = text.lineSequence().map(String::trim).toSet()
            "Hidden=true" !in lines && "X-GNOME-Autostart-enabled=false" !in lines
        }.getOrDefault(false)

    internal fun setEnabled(
        entryPath: Path,
        enabled: Boolean,
        command: List<String>?,
    ): Boolean =
        runCatching {
            if (!enabled) {
                if (!Files.exists(entryPath, LinkOption.NOFOLLOW_LINKS)) return@runCatching true
                if (!isManagedEntry(entryPath)) return@runCatching false
                val deleted = runCatching { Files.delete(entryPath) }.isSuccess
                return@runCatching deleted
            }
            if (command.isNullOrEmpty()) return@runCatching false
            val args =
                if (command.lastOrNull() == BACKGROUND_ARG) {
                    command
                } else {
                    command + BACKGROUND_ARG
                }
            val content = renderDesktopEntry(args) ?: return@runCatching false
            val parent = entryPath.parent ?: return@runCatching false
            if (Files.exists(entryPath, LinkOption.NOFOLLOW_LINKS) && !isManagedEntry(entryPath)) {
                return@runCatching false
            }
            Files.createDirectories(parent)
            var temp: Path? = null
            try {
                temp = Files.createTempFile(parent, ".calendula-reminders-", ".tmp")
                Files.writeString(temp, content, StandardCharsets.UTF_8)
                try {
                    Files.move(
                        temp,
                        entryPath,
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING,
                    )
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(temp, entryPath, StandardCopyOption.REPLACE_EXISTING)
                }
                temp = null
                true
            } catch (_: Exception) {
                false
            } finally {
                temp?.let { leftover -> runCatching { Files.deleteIfExists(leftover) } }
            }
        }.getOrDefault(false)

    internal fun renderDesktopEntry(command: List<String>): String? {
        if (command.isEmpty()) return null
        val args = mutableListOf<String>()
        for (arg in command) {
            val quoted = quoteExecArgument(arg) ?: return null
            args.add(quoted)
        }
        return buildString {
            appendLine("[Desktop Entry]")
            appendLine("Type=Application")
            appendLine("Version=1.0")
            appendLine("Name=Kalend Reminders")
            appendLine("Comment=Start Kalend in the background for reminders and synchronization")
            appendLine("Exec=${args.joinToString(" ")}")
            appendLine("Icon=kalend")
            appendLine("Terminal=false")
            appendLine("StartupNotify=false")
            appendLine("X-GNOME-Autostart-enabled=true")
            appendLine(MANAGED_MARKER)
        }
    }

    internal fun resolveLaunchCommand(
        environment: Map<String, String>,
        appImage: String?,
        jpackageAppPath: String?,
        codeSourcePath: Path?,
        javaCommand: String?,
        javaHome: String?,
        home: Path,
        classpath: String?,
    ): List<String>? {
        for (candidate in listOf(appImage, jpackageAppPath)) {
            val path = candidate?.takeIf(String::isNotBlank)?.let(::toPathOrNull) ?: continue
            if (isExecutableFile(path)) return listOf(path.toString())
        }
        val managed =
            listOfNotNull(
                environment["CALENDULA_LAUNCHER"]?.takeIf(String::isNotBlank)?.let(::toPathOrNull),
            ).firstOrNull(::isExecutableFile)
        if (managed != null) return listOf(managed.toString())
        val installedLaunchers =
            listOf("kalend", LAUNCHER_NAME).map { name ->
                home.resolve(".local").resolve("bin").resolve(name) to
                    home.resolve(".local").resolve("opt").resolve(name)
            }
        installedLaunchers
            .firstOrNull { (launcher, optRoot) ->
                isUnderDirectory(codeSourcePath, optRoot) && isExecutableFile(launcher)
            }?.let { (launcher, _) -> return listOf(launcher.toString()) }
        packagedLauncherFrom(codeSourcePath)?.let { return listOf(it.toString()) }
        installedLaunchers
            .firstOrNull { (launcher, _) ->
                isExecutableFile(launcher)
            }?.let { (launcher, _) -> return listOf(launcher.toString()) }
        val java =
            listOfNotNull(
                javaCommand?.takeIf(String::isNotBlank),
                javaHome
                    ?.takeIf(String::isNotBlank)
                    ?.let { raw -> toPathOrNull(raw)?.resolve("bin")?.resolve("java")?.toString() },
                "java",
            ).firstOrNull { candidate ->
                candidate == "java" || toPathOrNull(candidate)?.let(::isExecutableFile) == true
            } ?: return null
        return buildList {
            add(java)
            classpath?.takeIf(String::isNotBlank)?.let { value ->
                add("-cp")
                add(value)
            }
            add(MAIN_CLASS)
        }
    }

    private fun packagedLauncherFrom(codeSourcePath: Path?): Path? {
        val source = codeSourcePath ?: return null
        var directory =
            runCatching {
                if (Files.isDirectory(source)) source else source.parent
            }.getOrNull() ?: return null
        repeat(MAX_PACKAGE_PARENT_DEPTH + 1) {
            for (name in listOf("kalend", LAUNCHER_NAME)) {
                val launcher = directory.resolve("bin").resolve(name)
                if (isExecutableFile(launcher)) return launcher
            }
            directory = directory.parent ?: return null
        }
        return null
    }

    private fun isUnderDirectory(
        path: Path?,
        directory: Path,
    ): Boolean {
        if (path == null) return false
        return runCatching {
            path.toAbsolutePath().normalize().startsWith(directory.toAbsolutePath().normalize())
        }.getOrDefault(false)
    }

    internal fun quoteExecArgument(arg: String): String? {
        if (arg.any { it.code < 0x20 || it.code == 0x7f }) return null
        // Desktop Entry strings are unescaped before the Exec quoting pass, so
        // backslashes in the Exec value must themselves be escaped in the file.
        return buildString {
            append('"')
            for (ch in arg) {
                when (ch) {
                    '\\' -> append("\\\\\\\\")
                    '"' -> append("\\\\\"")
                    '`' -> append("\\\\`")
                    '$' -> append("\\\\\$")
                    '%' -> append("%%")
                    else -> append(ch)
                }
            }
            append('"')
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

    private fun isExecutableFile(path: Path): Boolean =
        runCatching {
            Files.isRegularFile(path) && Files.isExecutable(path)
        }.getOrDefault(false)

    private fun toPathOrNull(raw: String): Path? = runCatching { Path.of(raw) }.getOrNull()

    internal fun codeSourcePath(): Path? =
        runCatching {
            ReminderAutostart::class.java.protectionDomain
                ?.codeSource
                ?.location
                ?.toURI()
        }.getOrNull()?.let { uri -> runCatching { Path.of(uri) }.getOrNull() }

    internal fun userHome(): Path {
        val configured =
            System.getProperty("user.home")?.takeIf(String::isNotBlank)
                ?: System.getenv("HOME")?.takeIf(String::isNotBlank)
                ?: "/"
        return Path.of(configured)
    }
}
