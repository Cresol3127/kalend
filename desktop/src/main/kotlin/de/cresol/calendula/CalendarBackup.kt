package de.cresol.calendula

import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.ical.IcalendarCodec
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.time.LocalDate

internal const val AUTO_BACKUP_FILE_NAME = "calendula-desktop-backup.ics"
private const val MINUTES_PER_HOUR = 60L
private const val MINUTES_PER_DAY = 1_440L
private const val MINUTES_PER_WEEK = 10_080L
private const val MINUTE_MILLIS = 60_000L
private const val HOUR_MILLIS = 60 * MINUTE_MILLIS
private const val DAY_MILLIS = 24 * HOUR_MILLIS

internal data class BackupRestoreResult(
    val imported: Int,
    val skipped: Int,
    val failed: Int,
)

internal fun manualBackupFileName(date: LocalDate = LocalDate.now()): String = "calendula-desktop-backup-$date.ics"

internal fun backupIntervalLabel(minutes: Long): String {
    val safeMinutes = minutes.coerceAtLeast(MIN_AUTO_BACKUP_INTERVAL_MINUTES)
    val (amount, unit) =
        when {
            safeMinutes % MINUTES_PER_WEEK == 0L -> safeMinutes / MINUTES_PER_WEEK to "week"
            safeMinutes % MINUTES_PER_DAY == 0L -> safeMinutes / MINUTES_PER_DAY to "day"
            safeMinutes % MINUTES_PER_HOUR == 0L -> safeMinutes / MINUTES_PER_HOUR to "hour"
            else -> safeMinutes to "minute"
        }
    return "Every $amount $unit${if (amount == 1L) "" else "s"}"
}

internal fun autoBackupStatusText(
    lastRunMillis: Long,
    lastSuccess: Boolean,
    nowMillis: Long = System.currentTimeMillis(),
): String {
    if (lastRunMillis <= 0L) return "No automatic backup yet"
    val elapsed = (nowMillis - lastRunMillis).coerceAtLeast(0L)
    val relative =
        when {
            elapsed < MINUTE_MILLIS -> "just now"
            elapsed < HOUR_MILLIS -> {
                val minutes = elapsed / MINUTE_MILLIS
                "$minutes minute${if (minutes == 1L) "" else "s"} ago"
            }
            elapsed < DAY_MILLIS -> {
                val hours = elapsed / HOUR_MILLIS
                "$hours hour${if (hours == 1L) "" else "s"} ago"
            }
            else -> {
                val days = elapsed / DAY_MILLIS
                "$days day${if (days == 1L) "" else "s"} ago"
            }
        }
    return if (lastSuccess) "Last backup: $relative" else "Last backup failed: $relative"
}

internal fun backupRestoreSummary(result: BackupRestoreResult): String {
    val importedLabel = "Imported ${result.imported} event${if (result.imported == 1) "" else "s"}"
    val details =
        buildList {
            if (result.skipped > 0) add("skipped ${result.skipped} duplicate${if (result.skipped == 1) "" else "s"}")
            if (result.failed > 0) add("${result.failed} failed")
        }
    return if (details.isEmpty()) "$importedLabel." else "$importedLabel (${details.joinToString(", ")})."
}

internal object CalendarBackup {
    private val codec = IcalendarCodec()

    fun encode(events: List<CalendarEvent>): String = codec.encodeCalendar(events)

    fun writeBackup(
        file: Path,
        events: List<CalendarEvent>,
    ): Int {
        val absolute = file.toAbsolutePath()
        val parent =
            absolute.parent
                ?: throw IllegalArgumentException("Backup file has no parent folder.")
        require(Files.isDirectory(parent)) {
            "Backup folder is not available: ${parent.fileName ?: parent}"
        }
        val encoded = encode(events)
        val temporary =
            Files.createTempFile(parent, ".calendula-desktop-backup-", ".tmp")
        try {
            Files.writeString(
                temporary,
                encoded,
                StandardCharsets.UTF_8,
                StandardOpenOption.TRUNCATE_EXISTING,
            )
            try {
                Files.move(
                    temporary,
                    absolute,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, absolute, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
        return events.size
    }

    fun writeAutomaticBackup(
        folder: Path,
        events: List<CalendarEvent>,
        calendarNamesById: Map<String, String> = emptyMap(),
        selectedCalendarIds: Set<String> = emptySet(),
        singleFile: Boolean = true,
        keepCount: Int = DEFAULT_AUTO_BACKUP_KEEP_COUNT,
        timestampSuffix: String =
            java.time.LocalDateTime
                .now()
                .format(
                    java.time.format.DateTimeFormatter
                        .ofPattern("yyyyMMdd-HHmmss"),
                ),
    ): Int {
        val filtered =
            if (selectedCalendarIds.isEmpty()) {
                events
            } else {
                events.filter { it.calendarId in selectedCalendarIds }
            }
        if (singleFile) {
            if (keepCount == 1) {
                return writeBackup(folder.resolve(AUTO_BACKUP_FILE_NAME), filtered)
            }
            val fileName = "kalend-backup-$timestampSuffix.ics"
            val count = writeBackup(folder.resolve(fileName), filtered)
            if (keepCount > 1) {
                pruneOldBackups(folder, prefix = "kalend-backup-", suffix = ".ics", keepCount = keepCount)
            }
            return count
        }
        val grouped = filtered.groupBy { it.calendarId }
        var total = 0
        grouped.forEach { (calendarId, calendarEvents) ->
            val safeName =
                (calendarNamesById[calendarId] ?: calendarId)
                    .lowercase()
                    .replace(Regex("[^a-z0-9]+"), "-")
                    .trim('-')
                    .ifBlank { "calendar" }
                    .take(40)
            val fileName =
                if (keepCount == 1) {
                    "kalend-backup-$safeName.ics"
                } else {
                    "kalend-backup-$safeName-$timestampSuffix.ics"
                }
            total += writeBackup(folder.resolve(fileName), calendarEvents)
            if (keepCount > 1) {
                pruneOldBackups(folder, prefix = "kalend-backup-$safeName-", suffix = ".ics", keepCount = keepCount)
            }
        }
        return total
    }

    private fun pruneOldBackups(
        folder: Path,
        prefix: String,
        suffix: String,
        keepCount: Int,
    ) {
        if (keepCount <= 0) return
        runCatching {
            Files.list(folder).use { stream ->
                val matching =
                    stream
                        .filter { Files.isRegularFile(it) }
                        .filter {
                            val name = it.fileName?.toString().orEmpty()
                            name.startsWith(prefix) && name.endsWith(suffix)
                        }.sorted(
                            Comparator
                                .comparingLong<Path> {
                                    runCatching { Files.getLastModifiedTime(it).toMillis() }.getOrDefault(0L)
                                }.reversed(),
                        ).toList()
                matching.drop(keepCount).forEach { old -> Files.deleteIfExists(old) }
            }
        }
    }

    fun parseBackup(calendarData: String): List<CalendarEvent> = codec.decode(calendarData, RESTORE_CALENDAR_ID)

    fun parseBackupFile(file: Path): List<CalendarEvent> = parseBackup(Files.readString(file, StandardCharsets.UTF_8))

    suspend fun restoreEvents(
        incoming: List<CalendarEvent>,
        existing: List<CalendarEvent>,
        targetCalendarId: String,
        createGroup: suspend (List<CalendarEvent>) -> Unit,
    ): BackupRestoreResult {
        require(targetCalendarId.isNotBlank()) { "Target calendar must not be blank." }
        val existingUids = existing.mapTo(hashSetOf()) { it.uid }
        val seen = hashSetOf<Pair<String, Any?>>()
        val groups = linkedMapOf<String, MutableList<CalendarEvent>>()
        var skipped = 0
        incoming.forEach { event ->
            if (event.uid in existingUids || !seen.add(event.identityKey())) {
                skipped++
                return@forEach
            }
            groups.getOrPut(event.uid) { mutableListOf() }.add(event)
        }
        var imported = 0
        var failed = 0
        groups.values.forEach { group ->
            val candidates =
                group.map { event ->
                    event.copy(calendarId = targetCalendarId, etag = null)
                }
            try {
                createGroup(candidates)
                imported += candidates.size
            } catch (_: Exception) {
                failed += candidates.size
            }
        }
        return BackupRestoreResult(imported = imported, skipped = skipped, failed = failed)
    }

    private fun CalendarEvent.identityKey(): Pair<String, Any?> = uid to recurrenceId

    private const val RESTORE_CALENDAR_ID = "restore"
}
