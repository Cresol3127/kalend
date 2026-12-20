package de.cresol.calendula

import java.awt.Window
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.Channels
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

internal data class CalendulaLaunchCommand(
    val date: LocalDate? = null,
    val newEvent: Boolean = false,
    val eventUid: String? = null,
    val sync: Boolean = false,
    val focus: Boolean = true,
    val background: Boolean = false,
    val quit: Boolean = false,
) {
    fun hasAction(): Boolean = date != null || newEvent || eventUid != null || sync
}

internal fun parseLaunchArgs(args: Array<String>): CalendulaLaunchCommand {
    var date: LocalDate? = null
    var newEvent = false
    var eventUid: String? = null
    var sync = false
    var background = false
    var quit = false
    var i = 0
    while (i < args.size) {
        val token = args[i].trim()
        when {
            token == "--new" || token == "add" -> newEvent = true
            token == "--sync" -> sync = true
            token == "--background" || token == "--bg" -> background = true
            token == "--quit" || token == "--exit" -> quit = true
            token == "--date" && i + 1 < args.size -> {
                date = runCatching { LocalDate.parse(args[++i].trim()) }.getOrNull() ?: date
            }
            token.startsWith("--date=") -> {
                date = runCatching { LocalDate.parse(token.substringAfter('=').trim()) }.getOrNull() ?: date
            }
            (token == "--event" || token == "--uid") && i + 1 < args.size -> {
                eventUid = args[++i].trim().ifBlank { null } ?: eventUid
            }
            token.startsWith("--event=") -> {
                eventUid = token.substringAfter('=').trim().ifBlank { null } ?: eventUid
            }
            token.startsWith("--uid=") -> {
                eventUid = token.substringAfter('=').trim().ifBlank { null } ?: eventUid
            }
        }
        i++
    }
    return CalendulaLaunchCommand(
        date = date,
        newEvent = newEvent,
        eventUid = eventUid,
        sync = sync,
        focus = !background && !quit,
        background = background,
        quit = quit,
    )
}

internal fun stripNixLdLibraryPath(ldLibraryPath: String?): String? =
    ldLibraryPath
        ?.split(':')
        ?.filterNot { it.contains("nix-ld") }
        ?.filter(String::isNotBlank)
        ?.joinToString(":")
        ?.takeIf(String::isNotEmpty)

internal fun hostCommandProcessBuilder(vararg command: String): ProcessBuilder =
    ProcessBuilder(*command).apply {
        val cleaned = stripNixLdLibraryPath(environment()["LD_LIBRARY_PATH"])
        if (cleaned == null) {
            environment().remove("LD_LIBRARY_PATH")
        } else {
            environment()["LD_LIBRARY_PATH"] = cleaned
        }
    }

internal object DesktopIpc {
    fun defaultSocketPath(): Path {
        val runtimeDir =
            System.getenv("XDG_RUNTIME_DIR")?.takeIf(String::isNotBlank)
                ?: System.getProperty("java.io.tmpdir")
        return Path.of(runtimeDir, "calendula-desktop.sock")
    }

    internal fun encodeCommand(command: CalendulaLaunchCommand): String =
        buildString {
            command.date?.let { append("date=").append(it).append('\n') }
            if (command.newEvent) append("new=true\n")
            command.eventUid?.let { uid ->
                val clean = uid.replace('\n', ' ').replace('\r', ' ').trim()
                if (clean.isNotEmpty()) append("event=").append(clean).append('\n')
            }
            if (command.sync) append("sync=true\n")
            if (command.focus) append("focus=true\n")
            if (command.background) append("background=true\n")
            if (command.quit) append("quit=true\n")
            append("END\n")
        }

    internal fun decodeCommand(lines: List<String>): CalendulaLaunchCommand {
        var date: LocalDate? = null
        var newEvent = false
        var eventUid: String? = null
        var sync = false
        var focus = false
        var background = false
        var quit = false
        lines.forEach { raw ->
            val key = raw.substringBefore('=')
            val value = raw.substringAfter('=', "")
            when (key) {
                "date" -> date = runCatching { LocalDate.parse(value.trim()) }.getOrNull()
                "new" -> newEvent = value == "true"
                "event" -> eventUid = value.trim().ifBlank { null }
                "sync" -> sync = value == "true"
                "focus" -> focus = value == "true"
                "background" -> background = value == "true"
                "quit" -> quit = value == "true"
            }
        }
        return CalendulaLaunchCommand(
            date = date,
            newEvent = newEvent,
            eventUid = eventUid,
            sync = sync,
            focus = focus,
            background = background,
            quit = quit,
        )
    }

    fun trySendToRunningInstance(
        command: CalendulaLaunchCommand,
        socketPath: Path = defaultSocketPath(),
    ): Boolean {
        if (!Files.exists(socketPath)) return false
        return try {
            SocketChannel.open(StandardProtocolFamily.UNIX).use { channel ->
                channel.connect(UnixDomainSocketAddress.of(socketPath))
                val writer = BufferedWriter(OutputStreamWriter(Channels.newOutputStream(channel), StandardCharsets.UTF_8))
                writer.write(encodeCommand(command))
                writer.flush()
                val reader = BufferedReader(InputStreamReader(Channels.newInputStream(channel), StandardCharsets.UTF_8))
                reader.readLine()
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun startServer(
        socketPath: Path = defaultSocketPath(),
        onCommand: (CalendulaLaunchCommand) -> Unit,
    ): AutoCloseable? =
        try {
            socketPath.parent?.let(Files::createDirectories)
            Files.deleteIfExists(socketPath)
            val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)
            server.bind(UnixDomainSocketAddress.of(socketPath))
            runCatching {
                Files.setPosixFilePermissions(socketPath, PosixFilePermissions.fromString("rw-------"))
            }
            val worker =
                thread(isDaemon = true, name = "calendula-ipc") {
                    while (server.isOpen) {
                        val client =
                            try {
                                server.accept()
                            } catch (_: Exception) {
                                break
                            }
                        try {
                            client.use { channel ->
                                val reader =
                                    BufferedReader(
                                        InputStreamReader(Channels.newInputStream(channel), StandardCharsets.UTF_8),
                                    )
                                val lines = mutableListOf<String>()
                                while (lines.size < 32) {
                                    val line = reader.readLine() ?: break
                                    if (line == "END") break
                                    lines.add(line)
                                }
                                onCommand(decodeCommand(lines))
                                val writer =
                                    BufferedWriter(
                                        OutputStreamWriter(Channels.newOutputStream(channel), StandardCharsets.UTF_8),
                                    )
                                writer.write("OK\n")
                                writer.flush()
                            }
                        } catch (_: Exception) {
                            // Ignore malformed or aborted local IPC client connections.
                        }
                    }
                }
            AutoCloseable {
                runCatching { server.close() }
                runCatching { Files.deleteIfExists(socketPath) }
                worker.interrupt()
            }
        } catch (_: Exception) {
            null
        }

    /** Asks the Quickshell Notification Center calendar service to refresh after CalDAV changes. */
    fun notifyQuickshellCalendarChanged() {
        val shellPath = Path.of(System.getProperty("user.home"), ".config", "quickshell", "shell.qml")
        if (!Files.exists(shellPath)) return
        try {
            val process =
                hostCommandProcessBuilder(
                    "qs",
                    "ipc",
                    "--any-display",
                    "--path",
                    shellPath.toString(),
                    "call",
                    "calendar",
                    "refresh",
                ).redirectErrorStream(true).start()
            process.waitFor(3, TimeUnit.SECONDS)
        } catch (_: Exception) {
            // Quickshell is optional (e.g. unit tests or non-Quickshell environments).
        }
    }

    /** Raises the active desktop window when activated via IPC / Notification Center. */
    fun bringWindowToFront(window: Window) {
        if (window is java.awt.Frame) {
            window.extendedState = window.extendedState and
                java.awt.Frame.ICONIFIED
                    .inv()
        }
        window.toFront()
        window.requestFocus()
        if (!System.getenv("HYPRLAND_INSTANCE_SIGNATURE").isNullOrBlank()) {
            thread(isDaemon = true, name = "calendula-hypr-focus") {
                try {
                    val process =
                        hostCommandProcessBuilder(
                            "hyprctl",
                            "dispatch",
                            "focuswindow",
                            "class:de-cresol-calendula-MainKt",
                        ).redirectErrorStream(true).start()
                    process.waitFor(2, TimeUnit.SECONDS)
                } catch (_: Exception) {
                }
            }
        }
    }
}
