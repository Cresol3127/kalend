package de.cresol.calendula

import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventDateTime
import de.cresol.calendula.core.domain.EventSchedule
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate

class CalendarBackupTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `manual backup names include the export date`() {
        assertEquals(
            "calendula-desktop-backup-2026-12-20.ics",
            manualBackupFileName(LocalDate.of(2026, 12, 20)),
        )
    }

    @Test
    fun `interval labels use the largest whole unit`() {
        assertEquals("Every 30 minutes", backupIntervalLabel(30))
        assertEquals("Every 1 hour", backupIntervalLabel(60))
        assertEquals("Every 90 minutes", backupIntervalLabel(90))
        assertEquals("Every 1 day", backupIntervalLabel(1_440))
        assertEquals("Every 1 week", backupIntervalLabel(10_080))
        assertEquals("Every 2 weeks", backupIntervalLabel(20_160))
        assertEquals("Every 30 minutes", backupIntervalLabel(0))
    }

    @Test
    fun `status text reports success failure and missing runs`() {
        val now = 1_700_000_000_000L
        assertEquals(
            "No automatic backup yet",
            autoBackupStatusText(lastRunMillis = 0L, lastSuccess = false, nowMillis = now),
        )
        assertEquals(
            "Last backup: just now",
            autoBackupStatusText(lastRunMillis = now - 10_000L, lastSuccess = true, nowMillis = now),
        )
        assertEquals(
            "Last backup failed: 2 hours ago",
            autoBackupStatusText(
                lastRunMillis = now - 2 * 60 * 60_000L,
                lastSuccess = false,
                nowMillis = now,
            ),
        )
        assertEquals(
            "Last backup: 3 days ago",
            autoBackupStatusText(
                lastRunMillis = now - 3 * 24 * 60 * 60_000L,
                lastSuccess = true,
                nowMillis = now,
            ),
        )
    }

    @Test
    fun `restore summary includes only relevant details`() {
        assertEquals(
            "Imported 2 events (skipped 1 duplicate, 3 failed).",
            backupRestoreSummary(BackupRestoreResult(imported = 2, skipped = 1, failed = 3)),
        )
        assertEquals(
            "Imported 1 event.",
            backupRestoreSummary(BackupRestoreResult(imported = 1, skipped = 0, failed = 0)),
        )
    }

    @Test
    fun `backup file round trips all events`() {
        val master = sampleEvent(uid = "series@example.test", title = "Standup")
        val override =
            master.copy(
                title = "Standup (moved)",
                recurrenceId = EventDateTime.Date(LocalDate.parse("2026-12-22")),
                schedule =
                    EventSchedule.AllDay(
                        LocalDate.parse("2026-12-22"),
                        LocalDate.parse("2026-12-23"),
                    ),
            )
        val second = sampleEvent(uid = "single@example.test", title = "Lunch")
        val file = tempDir.resolve("backup.ics")

        val written = CalendarBackup.writeBackup(file, listOf(master, override, second))
        val restored = CalendarBackup.parseBackupFile(file)

        assertEquals(3, written)
        assertTrue(Files.exists(file))
        assertTrue(Files.list(tempDir).use { paths -> paths.noneMatch { it.fileName.toString().endsWith(".tmp") } })
        assertEquals(
            listOf(master, override, second).map { it.copy(calendarId = "restore") },
            restored,
        )
    }

    @Test
    fun `backup requires an existing folder`() {
        val file = tempDir.resolve("missing").resolve("backup.ics")

        assertThrows(IllegalArgumentException::class.java) {
            CalendarBackup.writeBackup(file, emptyList())
        }
    }

    @Test
    fun `restore keeps a recurrence set in one group and skips existing UIDs`() =
        runBlocking {
            val master = sampleEvent(uid = "series@example.test", title = "Standup")
            val override =
                master.copy(
                    title = "Standup (moved)",
                    recurrenceId = EventDateTime.Date(LocalDate.parse("2026-12-22")),
                )
            val existing = sampleEvent(uid = "already-there", title = "Existing")
            val duplicate = master.copy(title = "Duplicate")
            val groups = mutableListOf<List<CalendarEvent>>()

            val result =
                CalendarBackup.restoreEvents(
                    incoming = listOf(master, override, duplicate, existing),
                    existing = listOf(existing),
                    targetCalendarId = "target",
                ) { events ->
                    groups += events
                }

            assertEquals(1, groups.size)
            assertEquals(2, groups.single().size)
            assertTrue(groups.single().all { it.calendarId == "target" && it.etag == null })
            assertEquals(BackupRestoreResult(imported = 2, skipped = 2, failed = 0), result)
        }

    @Test
    fun `restore counts every event in a failed group`() =
        runBlocking {
            val master = sampleEvent(uid = "series@example.test", title = "Standup")
            val override =
                master.copy(
                    title = "Standup (moved)",
                    recurrenceId = EventDateTime.Date(LocalDate.parse("2026-12-22")),
                )

            val result =
                CalendarBackup.restoreEvents(
                    incoming = listOf(master, override),
                    existing = emptyList(),
                    targetCalendarId = "target",
                ) {
                    error("Server rejected the group")
                }

            assertEquals(BackupRestoreResult(imported = 0, skipped = 0, failed = 2), result)
        }

    @Test
    fun `restore rejects a blank target calendar`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                CalendarBackup.restoreEvents(
                    incoming = emptyList(),
                    existing = emptyList(),
                    targetCalendarId = " ",
                ) {}
            }
        }
    }

    @Test
    fun `auto backup file name is stable`() {
        assertEquals("calendula-desktop-backup.ics", AUTO_BACKUP_FILE_NAME)
        assertFalse(AUTO_BACKUP_FILE_NAME.contains(LocalDate.now().toString()))
    }

    private fun sampleEvent(
        uid: String,
        title: String,
    ) = CalendarEvent(
        uid = uid,
        calendarId = "source",
        title = title,
        schedule =
            EventSchedule.AllDay(
                LocalDate.parse("2026-12-21"),
                LocalDate.parse("2026-12-22"),
            ),
    )
}
