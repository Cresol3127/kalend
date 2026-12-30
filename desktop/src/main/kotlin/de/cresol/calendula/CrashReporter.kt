package de.cresol.calendula

import java.io.PrintWriter
import java.io.StringWriter
import java.nio.file.Files
import java.nio.file.Path
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Captures uncaught exceptions into a pending technical report and offers it on
 * the next launch. Nothing is transmitted automatically.
 */
internal object CrashReporter {
    private const val APP_LABEL = "Kalend"
    private const val REPORT_FILE_NAME = "pending-crash.txt"
    private const val DISMISSED_FILE_NAME = "pending-crash.dismissed"

    @Volatile
    private var installed = false

    /** Installs the process-wide handler once, preserving the previous one. */
    fun install() {
        if (installed) return
        installed = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (isReportableCrash(throwable)) {
                runCatching { writePendingReport(buildCrashReport(throwable)) }
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            } else {
                throwable.printStackTrace()
            }
        }
    }

    internal fun isReportableCrash(throwable: Throwable): Boolean {
        var current: Throwable? = throwable
        while (current != null) {
            if (current is java.awt.HeadlessException) return false
            current = current.cause
        }
        return true
    }

    /** The report that should prompt on launch, if its prompt wasn't dismissed. */
    fun promptReport(): String? = pendingReport()?.takeIf { !Files.exists(dismissedFile()) }

    /** A saved report, even after its launch prompt was dismissed. */
    fun pendingReport(): String? =
        runCatching {
            val file = reportFile()
            if (!Files.isRegularFile(file)) return@runCatching null
            Files.readString(file).takeIf { it.isNotBlank() }
        }.getOrNull()

    /** Keeps the report available without prompting on every launch. */
    fun dismissPrompt() {
        runCatching {
            val file = dismissedFile()
            Files.createDirectories(file.parent)
            Files.writeString(file, "")
        }
    }

    fun clearReport() {
        runCatching { Files.deleteIfExists(reportFile()) }
        runCatching { Files.deleteIfExists(dismissedFile()) }
    }

    internal fun buildCrashReport(
        throwable: Throwable,
        now: ZonedDateTime = ZonedDateTime.now(),
    ): String {
        val version = DesktopProject.version
        val osName = System.getProperty("os.name") ?: "Linux"
        val osVersion = System.getProperty("os.version") ?: "unknown"
        val osArch = System.getProperty("os.arch") ?: "unknown"
        val javaVersion = System.getProperty("java.version") ?: "unknown"
        val locale = Locale.getDefault(Locale.Category.FORMAT).toLanguageTag()
        val time = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(now)
        val stackTrace = sanitizePaths(stackTraceOf(throwable))
        return buildString {
            appendLine("$APP_LABEL crash report")
            appendLine("App version: $version")
            appendLine("OS: $osName $osVersion ($osArch)")
            appendLine("Java: $javaVersion")
            appendLine("Locale: $locale")
            appendLine("Time: $time")
            appendLine()
            appendLine("Stack trace:")
            append(stackTrace)
        }
    }

    private fun writePendingReport(report: String) {
        val file = reportFile()
        Files.createDirectories(file.parent)
        Files.writeString(file, report)
        Files.deleteIfExists(dismissedFile())
    }

    private fun stackTraceOf(throwable: Throwable): String =
        StringWriter().also { writer -> throwable.printStackTrace(PrintWriter(writer)) }.toString()

    private fun sanitizePaths(text: String): String {
        val home = System.getProperty("user.home")
        return if (home.isNullOrBlank()) text else text.replace(home, "~")
    }

    private fun appStateDirectory(): Path {
        val stateHome = System.getenv("XDG_STATE_HOME")?.takeIf { it.isNotBlank() }
        val root =
            if (stateHome != null) {
                Path.of(stateHome)
            } else {
                Path.of(System.getProperty("user.home") ?: ".", ".local", "state")
            }
        return root.resolve("calendula-desktop")
    }

    private fun reportFile(): Path = appStateDirectory().resolve(REPORT_FILE_NAME)

    private fun dismissedFile(): Path = appStateDirectory().resolve(DISMISSED_FILE_NAME)
}
