package de.cresol.calendula

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.cresol.calendula.core.domain.CalendarEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.file.Path

internal data class ParsedIcsImport(
    val fileName: String,
    val events: List<CalendarEvent>,
)

private val intervalUnitMinutes = listOf(1L, 60L, 1_440L, 10_080L)
private val intervalUnitLabels = listOf("Minutes", "Hours", "Days", "Weeks")

@Composable
internal fun BackupSettingsSection(
    allCalendars: List<CalendarItem>,
    writableCalendars: List<CalendarItem>,
    defaultTargetCalendarId: String?,
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    onExportBackup: suspend () -> String?,
    onImportBackup: suspend (List<CalendarEvent>, String) -> BackupRestoreResult,
    onCopyEvents: suspend (String, String, (Int, Int) -> Unit) -> CalendarCopyResult,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showIntervalDialog by remember { mutableStateOf(false) }
    var showBackupCalendarsDialog by remember { mutableStateOf(false) }
    var showKeepCountDialog by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<ParsedIcsImport?>(null) }
    var selectedTargetId by remember { mutableStateOf<String?>(null) }
    var showCopyEvents by remember { mutableStateOf(false) }
    val nowMillis by
        produceState(initialValue = System.currentTimeMillis()) {
            while (true) {
                delay(30_000L)
                value = System.currentTimeMillis()
            }
        }

    fun notify(text: String) {
        statusMessage = text
    }

    if (showCopyEvents) {
        CopyEventsDialog(
            calendars = allCalendars,
            onCopyEvents = onCopyEvents,
            onDismiss = { showCopyEvents = false },
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            "Export your synced calendars to an .ics file, restore from a backup, or schedule automatic exports.",
            modifier = Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MutedInk,
        )
        statusMessage?.let { message ->
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        message,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    TextButton(onClick = { statusMessage = null }) {
                        Text("Dismiss")
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        val autoEnabled = preferences.autoBackupEnabled
        val canCopy = copySources(allCalendars).isNotEmpty()
        val totalRows = 3 + (if (canCopy) 1 else 0) + (if (autoEnabled) 6 else 0)
        var nextRow = 0
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BackupRow(
                title = "Export as .ics file",
                shape = groupedRowShape(nextRow++, totalRows),
                enabled = !busy,
                leading = { BackupIcon(Icons.Default.FileDownload) },
                onClick = {
                    if (busy) return@BackupRow
                    scope.launch {
                        busy = true
                        val result = runCatching { onExportBackup() }
                        busy = false
                        result
                            .onSuccess { message -> if (message != null) notify(message) }
                            .onFailure { failure ->
                                notify(failure.message?.take(120) ?: "Couldn't export the backup.")
                            }
                    }
                },
            )
            BackupRow(
                title = "Restore from .ics file",
                subtitle = "Import events from a backup or another calendar app.",
                shape = groupedRowShape(nextRow++, totalRows),
                enabled = !busy,
                leading = { BackupIcon(Icons.Default.FileUpload) },
                onClick = {
                    if (busy) return@BackupRow
                    if (writableCalendars.isEmpty()) {
                        notify("No writable calendar can receive the imported events.")
                        return@BackupRow
                    }
                    scope.launch {
                        busy = true
                        val result =
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    val path =
                                        XdgFilePortal.openFile(
                                            title = "Restore backup (.ics)",
                                            initialDirectory = Path.of(System.getProperty("user.home")),
                                        ) ?: return@withContext null
                                    ParsedIcsImport(
                                        fileName = path.fileName?.toString() ?: "backup.ics",
                                        events = CalendarBackup.parseBackupFile(path),
                                    )
                                }
                            }
                        busy = false
                        result
                            .onSuccess { parsed ->
                                when {
                                    parsed == null -> Unit
                                    parsed.events.isEmpty() -> notify("No events found in this file.")
                                    else -> {
                                        val target =
                                            defaultTargetCalendarId?.takeIf { id ->
                                                writableCalendars.any { it.id == id }
                                            } ?: writableCalendars.firstOrNull()?.id
                                        if (target == null) {
                                            notify("No writable calendar can receive the imported events.")
                                        } else {
                                            pendingRestore = parsed
                                            selectedTargetId = target
                                        }
                                    }
                                }
                            }.onFailure { failure ->
                                notify(failure.message?.take(120) ?: "Couldn't read this file.")
                            }
                    }
                },
            )
            if (canCopy) {
                BackupRow(
                    title = "Copy events",
                    subtitle = "Copy events from one calendar into another",
                    shape = groupedRowShape(nextRow++, totalRows),
                    enabled = !busy,
                    leading = { BackupIcon(Icons.Default.ContentCopy) },
                    onClick = {
                        if (!busy && pendingRestore == null) showCopyEvents = true
                    },
                )
            }
            BackupRow(
                title = "Automatic backup",
                subtitle = "Periodically export your synced calendars to a folder as an .ics file.",
                shape = groupedRowShape(nextRow++, totalRows),
                enabled = !busy,
                leading = { BackupIcon(Icons.Default.Schedule) },
                trailing = {
                    Switch(
                        checked = autoEnabled,
                        onCheckedChange = { checked ->
                            onPreferencesChange(preferences.copy(autoBackupEnabled = checked))
                        },
                        enabled = !busy,
                    )
                },
                onClick = {
                    if (!busy) {
                        onPreferencesChange(preferences.copy(autoBackupEnabled = !autoEnabled))
                    }
                },
            )
            if (autoEnabled) {
                val folder = preferences.autoBackupFolder
                BackupRow(
                    title = "Backup folder",
                    subtitle = folder ?: "Choose a folder",
                    shape = groupedRowShape(nextRow++, totalRows),
                    enabled = !busy,
                    onClick = {
                        if (busy || pendingRestore != null || showIntervalDialog) return@BackupRow
                        scope.launch {
                            busy = true
                            val chosen =
                                runCatching {
                                    withContext(Dispatchers.IO) {
                                        XdgFilePortal.chooseFolder(
                                            title = "Choose backup folder",
                                            initialDirectory =
                                                folder
                                                    ?.let { runCatching { Path.of(it) }.getOrNull() }
                                                    ?.takeIf {
                                                        java.nio.file.Files
                                                            .isDirectory(it)
                                                    }
                                                    ?: Path.of(System.getProperty("user.home")),
                                        )
                                    }
                                }
                            busy = false
                            chosen
                                .onSuccess { path ->
                                    if (path != null) {
                                        onPreferencesChange(
                                            preferences.copy(autoBackupFolder = path.toAbsolutePath().toString()),
                                        )
                                    }
                                }.onFailure { failure ->
                                    notify(failure.message?.take(120) ?: "Couldn't choose that folder.")
                                }
                        }
                    },
                )
                BackupRow(
                    title = "Interval",
                    subtitle = backupIntervalLabel(preferences.autoBackupIntervalMinutes),
                    shape = groupedRowShape(nextRow++, totalRows),
                    enabled = !busy,
                    onClick = { if (!busy) showIntervalDialog = true },
                )
                BackupRow(
                    title = "Also back up after changes",
                    subtitle = "Back up automatically a moment after you add, edit, or delete an event",
                    shape = groupedRowShape(nextRow++, totalRows),
                    enabled = !busy,
                    trailing = {
                        Switch(
                            checked = preferences.autoBackupAfterChanges,
                            onCheckedChange = { checked ->
                                onPreferencesChange(preferences.copy(autoBackupAfterChanges = checked))
                            },
                            enabled = !busy,
                        )
                    },
                    onClick = {
                        if (!busy) {
                            onPreferencesChange(
                                preferences.copy(autoBackupAfterChanges = !preferences.autoBackupAfterChanges),
                            )
                        }
                    },
                )
                val selectedBackupCalendars =
                    allCalendars.filter { it.id in preferences.autoBackupCalendarIds }
                val backupCalendarsSummary =
                    when {
                        preferences.autoBackupCalendarIds.isEmpty() ||
                            selectedBackupCalendars.size == allCalendars.size -> "All calendars"
                        selectedBackupCalendars.size == 1 -> selectedBackupCalendars.first().name
                        else -> "${selectedBackupCalendars.size} of ${allCalendars.size} calendars"
                    }
                BackupRow(
                    title = "Calendars",
                    subtitle = backupCalendarsSummary,
                    shape = groupedRowShape(nextRow++, totalRows),
                    enabled = !busy && allCalendars.isNotEmpty(),
                    onClick = { if (!busy) showBackupCalendarsDialog = true },
                )
                BackupRow(
                    title = "Single file",
                    subtitle = "Export all selected calendars into one .ics file instead of one per calendar",
                    shape = groupedRowShape(nextRow++, totalRows),
                    enabled = !busy,
                    trailing = {
                        Switch(
                            checked = preferences.autoBackupSingleFile,
                            onCheckedChange = { checked ->
                                onPreferencesChange(preferences.copy(autoBackupSingleFile = checked))
                            },
                            enabled = !busy,
                        )
                    },
                    onClick = {
                        if (!busy) {
                            onPreferencesChange(
                                preferences.copy(autoBackupSingleFile = !preferences.autoBackupSingleFile),
                            )
                        }
                    },
                )
                BackupRow(
                    title = "Backups to keep",
                    subtitle = autoBackupKeepLabel(preferences.autoBackupKeepCount),
                    shape = groupedRowShape(nextRow++, totalRows),
                    enabled = !busy,
                    onClick = { if (!busy) showKeepCountDialog = true },
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (folder.isNullOrBlank()) {
                        "Choose a folder to start automatic backups."
                    } else {
                        autoBackupStatusText(
                            lastRunMillis = preferences.autoBackupLastRunMillis,
                            lastSuccess = preferences.autoBackupLastSuccess,
                            nowMillis = nowMillis,
                        )
                    },
                    modifier = Modifier.padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedInk,
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("Settings")
        Text(
            "Back up your preferences, calendar groups, and event templates as a .json file. Account passwords are not included.",
            modifier = Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MutedInk,
        )
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BackupRow(
                title = "Export settings",
                subtitle = "Save app preferences to a .json file",
                shape = groupedRowShape(0, 2),
                enabled = !busy,
                leading = { BackupIcon(Icons.Default.FileDownload) },
                onClick = {
                    if (busy) return@BackupRow
                    scope.launch {
                        busy = true
                        val result =
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    val path =
                                        XdgFilePortal.saveFile(
                                            title = "Export settings (.json)",
                                            suggestedFileName = settingsBackupFileName(),
                                            initialDirectory = Path.of(System.getProperty("user.home")),
                                        ) ?: return@withContext null
                                    SettingsBackup.writeToFile(path, preferences)
                                    "Saved settings to ${path.fileName ?: path}."
                                }
                            }
                        busy = false
                        result
                            .onSuccess { message -> if (message != null) notify(message) }
                            .onFailure { failure ->
                                notify(failure.message?.take(120) ?: "Couldn't export settings.")
                            }
                    }
                },
            )
            BackupRow(
                title = "Import settings",
                subtitle = "Restore preferences from a .json file",
                shape = groupedRowShape(1, 2),
                enabled = !busy,
                leading = { BackupIcon(Icons.Default.FileUpload) },
                onClick = {
                    if (busy) return@BackupRow
                    scope.launch {
                        busy = true
                        val result =
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    val path =
                                        XdgFilePortal.openFile(
                                            title = "Import settings (.json)",
                                            initialDirectory = Path.of(System.getProperty("user.home")),
                                        ) ?: return@withContext null
                                    val imported = SettingsBackup.readFromFile(path, preferences)
                                    imported to (path.fileName?.toString() ?: "settings.json")
                                }
                            }
                        busy = false
                        result
                            .onSuccess { pair ->
                                if (pair != null) {
                                    onPreferencesChange(pair.first)
                                    notify("Imported settings from ${pair.second}.")
                                }
                            }.onFailure { failure ->
                                notify(failure.message?.take(120) ?: "Couldn't read that settings file.")
                            }
                    }
                },
            )
        }
    }

    if (showIntervalDialog) {
        BackupIntervalDialog(
            currentMinutes = preferences.autoBackupIntervalMinutes,
            onConfirm = { minutes ->
                onPreferencesChange(preferences.copy(autoBackupIntervalMinutes = minutes))
            },
            onDismiss = { showIntervalDialog = false },
        )
    }

    if (showBackupCalendarsDialog) {
        AutoBackupCalendarsDialog(
            calendars = allCalendars,
            selectedIds = preferences.autoBackupCalendarIds,
            onConfirm = { ids ->
                onPreferencesChange(preferences.copy(autoBackupCalendarIds = ids))
                showBackupCalendarsDialog = false
            },
            onDismiss = { showBackupCalendarsDialog = false },
        )
    }

    if (showKeepCountDialog) {
        AutoBackupKeepCountDialog(
            currentCount = preferences.autoBackupKeepCount,
            onConfirm = { count ->
                onPreferencesChange(preferences.copy(autoBackupKeepCount = count))
                showKeepCountDialog = false
            },
            onDismiss = { showKeepCountDialog = false },
        )
    }

    pendingRestore?.let { pending ->
        IcsImportTargetDialog(
            title = "Restore from .ics file",
            pending = pending,
            writableCalendars = writableCalendars,
            selectedTargetId = selectedTargetId,
            busy = busy,
            onSelectTarget = { selectedTargetId = it },
            onDismiss = { if (!busy) pendingRestore = null },
            onConfirm = {
                val targetId = selectedTargetId ?: return@IcsImportTargetDialog
                if (busy) return@IcsImportTargetDialog
                scope.launch {
                    busy = true
                    val result = runCatching { onImportBackup(pending.events, targetId) }
                    busy = false
                    pendingRestore = null
                    result
                        .onSuccess { restoreResult -> notify(backupRestoreSummary(restoreResult)) }
                        .onFailure { failure ->
                            notify(failure.message?.take(120) ?: "Couldn't import this backup.")
                        }
                }
            },
        )
    }
}

@Composable
private fun CopyEventsDialog(
    calendars: List<CalendarItem>,
    onCopyEvents: suspend (String, String, (Int, Int) -> Unit) -> CalendarCopyResult,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Box(Modifier.heightIn(min = 320.dp, max = 560.dp).fillMaxWidth()) {
                CopyEventsScreen(
                    calendars = calendars,
                    onCopyEvents = onCopyEvents,
                    onBack = onDismiss,
                )
            }
        },
        confirmButton = {},
    )
}

@Composable
internal fun BackupScreen(
    allCalendars: List<CalendarItem>,
    writableCalendars: List<CalendarItem>,
    defaultTargetCalendarId: String?,
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    onExportBackup: suspend () -> String?,
    onImportBackup: suspend (List<CalendarEvent>, String) -> BackupRestoreResult,
    onCopyEvents: suspend (String, String, (Int, Int) -> Unit) -> CalendarCopyResult,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var busy by remember { mutableStateOf(false) }
    var showIntervalDialog by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<ParsedIcsImport?>(null) }
    var selectedTargetId by remember { mutableStateOf<String?>(null) }
    var showCopyEvents by remember { mutableStateOf(false) }
    val nowMillis by
        produceState(initialValue = System.currentTimeMillis()) {
            while (true) {
                delay(30_000L)
                value = System.currentTimeMillis()
            }
        }

    fun notify(text: String) {
        scope.launch { snackbarHostState.showSnackbar(text) }
    }

    if (showCopyEvents) {
        CopyEventsScreen(
            calendars = allCalendars,
            onCopyEvents = onCopyEvents,
            onBack = { showCopyEvents = false },
            modifier = modifier,
        )
        return
    }

    RegisterOverlayDismiss(
        visible = pendingRestore == null && !showIntervalDialog,
        onDismiss = onBack,
    )

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(Modifier.fillMaxSize()) {
            SettingsPageScaffold(title = "Backup & restore", onBack = onBack) {
                Text(
                    "Export your synced calendars to an .ics file.",
                    modifier = Modifier.padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedInk,
                )
                Spacer(Modifier.height(20.dp))

                val autoEnabled = preferences.autoBackupEnabled
                val canCopy = copySources(allCalendars).isNotEmpty()
                val totalRows = 3 + (if (canCopy) 1 else 0) + (if (autoEnabled) 2 else 0)
                var nextRow = 0
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    BackupRow(
                        title = "Export as .ics file",
                        shape = groupedRowShape(nextRow++, totalRows),
                        enabled = !busy,
                        leading = { BackupIcon(Icons.Default.FileDownload) },
                        onClick = {
                            if (busy) return@BackupRow
                            scope.launch {
                                busy = true
                                val result = runCatching { onExportBackup() }
                                busy = false
                                result
                                    .onSuccess { message -> if (message != null) notify(message) }
                                    .onFailure { failure ->
                                        notify(failure.message?.take(120) ?: "Couldn't export the backup.")
                                    }
                            }
                        },
                    )
                    BackupRow(
                        title = "Restore from .ics file",
                        subtitle = "Import events from a backup or another calendar app.",
                        shape = groupedRowShape(nextRow++, totalRows),
                        enabled = !busy,
                        leading = { BackupIcon(Icons.Default.FileUpload) },
                        onClick = {
                            if (busy) return@BackupRow
                            if (writableCalendars.isEmpty()) {
                                notify("No writable calendar can receive the imported events.")
                                return@BackupRow
                            }
                            scope.launch {
                                busy = true
                                val result =
                                    runCatching {
                                        withContext(Dispatchers.IO) {
                                            val path =
                                                XdgFilePortal.openFile(
                                                    title = "Restore backup (.ics)",
                                                    initialDirectory = Path.of(System.getProperty("user.home")),
                                                ) ?: return@withContext null
                                            ParsedIcsImport(
                                                fileName = path.fileName?.toString() ?: "backup.ics",
                                                events = CalendarBackup.parseBackupFile(path),
                                            )
                                        }
                                    }
                                busy = false
                                result
                                    .onSuccess { parsed ->
                                        when {
                                            parsed == null -> Unit
                                            parsed.events.isEmpty() -> notify("No events found in this file.")
                                            else -> {
                                                val target =
                                                    defaultTargetCalendarId?.takeIf { id ->
                                                        writableCalendars.any { it.id == id }
                                                    } ?: writableCalendars.firstOrNull()?.id
                                                if (target == null) {
                                                    notify("No writable calendar can receive the imported events.")
                                                } else {
                                                    pendingRestore = parsed
                                                    selectedTargetId = target
                                                }
                                            }
                                        }
                                    }.onFailure { failure ->
                                        notify(failure.message?.take(120) ?: "Couldn't read this file.")
                                    }
                            }
                        },
                    )
                    if (canCopy) {
                        BackupRow(
                            title = "Copy events",
                            subtitle = "Copy events from one calendar into another",
                            shape = groupedRowShape(nextRow++, totalRows),
                            enabled = !busy,
                            leading = { BackupIcon(Icons.Default.ContentCopy) },
                            onClick = {
                                if (!busy && pendingRestore == null) showCopyEvents = true
                            },
                        )
                    }
                    BackupRow(
                        title = "Automatic backup",
                        subtitle = "Periodically export your synced calendars to a folder as an .ics file.",
                        shape = groupedRowShape(nextRow++, totalRows),
                        enabled = !busy,
                        leading = { BackupIcon(Icons.Default.Schedule) },
                        trailing = {
                            Switch(
                                checked = autoEnabled,
                                onCheckedChange = { checked ->
                                    onPreferencesChange(preferences.copy(autoBackupEnabled = checked))
                                },
                                enabled = !busy,
                            )
                        },
                        onClick = {
                            if (!busy) {
                                onPreferencesChange(preferences.copy(autoBackupEnabled = !autoEnabled))
                            }
                        },
                    )
                    if (autoEnabled) {
                        val folder = preferences.autoBackupFolder
                        BackupRow(
                            title = "Backup folder",
                            subtitle = folder ?: "Choose a folder",
                            shape = groupedRowShape(nextRow++, totalRows),
                            enabled = !busy,
                            onClick = {
                                if (busy || pendingRestore != null || showIntervalDialog) return@BackupRow
                                scope.launch {
                                    busy = true
                                    val chosen =
                                        runCatching {
                                            withContext(Dispatchers.IO) {
                                                XdgFilePortal.chooseFolder(
                                                    title = "Choose backup folder",
                                                    initialDirectory =
                                                        folder
                                                            ?.let { runCatching { Path.of(it) }.getOrNull() }
                                                            ?.takeIf {
                                                                java.nio.file.Files
                                                                    .isDirectory(it)
                                                            }
                                                            ?: Path.of(System.getProperty("user.home")),
                                                )
                                            }
                                        }
                                    busy = false
                                    chosen
                                        .onSuccess { path ->
                                            if (path != null) {
                                                onPreferencesChange(
                                                    preferences.copy(autoBackupFolder = path.toAbsolutePath().toString()),
                                                )
                                            }
                                        }.onFailure { failure ->
                                            notify(failure.message?.take(120) ?: "Couldn't choose that folder.")
                                        }
                                }
                            },
                        )
                        BackupRow(
                            title = "Interval",
                            subtitle = backupIntervalLabel(preferences.autoBackupIntervalMinutes),
                            shape = groupedRowShape(nextRow++, totalRows),
                            enabled = !busy,
                            onClick = { if (!busy) showIntervalDialog = true },
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (folder.isNullOrBlank()) {
                                "Choose a folder to start automatic backups."
                            } else {
                                autoBackupStatusText(
                                    lastRunMillis = preferences.autoBackupLastRunMillis,
                                    lastSuccess = preferences.autoBackupLastSuccess,
                                    nowMillis = nowMillis,
                                )
                            },
                            modifier = Modifier.padding(horizontal = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedInk,
                        )
                    }
                }
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
            )
        }
    }

    if (showIntervalDialog) {
        BackupIntervalDialog(
            currentMinutes = preferences.autoBackupIntervalMinutes,
            onConfirm = { minutes ->
                onPreferencesChange(preferences.copy(autoBackupIntervalMinutes = minutes))
            },
            onDismiss = { showIntervalDialog = false },
        )
    }

    pendingRestore?.let { pending ->
        IcsImportTargetDialog(
            title = "Restore from .ics file",
            pending = pending,
            writableCalendars = writableCalendars,
            selectedTargetId = selectedTargetId,
            busy = busy,
            onSelectTarget = { selectedTargetId = it },
            onDismiss = { if (!busy) pendingRestore = null },
            onConfirm = {
                val targetId = selectedTargetId ?: return@IcsImportTargetDialog
                if (busy) return@IcsImportTargetDialog
                scope.launch {
                    busy = true
                    val result = runCatching { onImportBackup(pending.events, targetId) }
                    busy = false
                    pendingRestore = null
                    result
                        .onSuccess { restoreResult -> notify(backupRestoreSummary(restoreResult)) }
                        .onFailure { failure ->
                            notify(failure.message?.take(120) ?: "Couldn't import this backup.")
                        }
                }
            },
        )
    }
}

@Composable
private fun BackupIcon(icon: ImageVector) {
    Box(
        modifier =
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun BackupRow(
    title: String,
    subtitle: String? = null,
    shape: Shape,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    MorphPressSurface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = CalendulaTokens.ListRowMinHeight)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .alpha(if (enabled) 1f else 0.55f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (leading != null) leading()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) trailing()
        }
    }
}

@Composable
internal fun IcsImportTargetDialog(
    title: String,
    pending: ParsedIcsImport,
    writableCalendars: List<CalendarItem>,
    selectedTargetId: String?,
    busy: Boolean,
    onSelectTarget: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "${pending.fileName} · ${pending.events.size} event${if (pending.events.size == 1) "" else "s"}. " +
                        "Choose a calendar to import into. Existing events are skipped.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedInk,
                )
                if (writableCalendars.isEmpty()) {
                    Text(
                        "No writable calendar can receive the imported events.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                writableCalendars.forEach { calendar ->
                    val selected = calendar.id == selectedTargetId
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .then(
                                    if (busy) {
                                        Modifier
                                    } else {
                                        Modifier.clickable { onSelectTarget(calendar.id) }
                                    },
                                ).padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelectTarget(calendar.id) },
                            enabled = !busy,
                        )
                        CalendarColorChip(
                            color = calendar.color,
                            size = CalendulaTokens.CalendarChipSize,
                            glyphSize = CalendulaTokens.CalendarGlyphSize,
                        )
                        Text(
                            calendar.name,
                            style = MaterialTheme.typography.pickerOption,
                            color = Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !busy && selectedTargetId != null,
            ) {
                Text(if (busy) "Importing…" else "Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun BackupIntervalDialog(
    currentMinutes: Long,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val safeMinutes = currentMinutes.coerceAtLeast(MIN_AUTO_BACKUP_INTERVAL_MINUTES)
    val initialUnit = intervalUnitMinutes.indexOfLast { safeMinutes % it == 0L }.coerceAtLeast(0)
    var amount by remember(safeMinutes) { mutableStateOf((safeMinutes / intervalUnitMinutes[initialUnit]).toString()) }
    var unitIndex by remember(safeMinutes) { mutableStateOf(initialUnit) }
    var unitMenuExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Automatic backup interval") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { updated ->
                            if (updated.length <= 5 && updated.all(Char::isDigit)) amount = updated
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleMedium,
                        placeholder = { Text("1", style = MaterialTheme.typography.titleMedium) },
                        modifier = Modifier.width(96.dp),
                    )
                    Box {
                        FilledTonalButton(
                            onClick = { unitMenuExpanded = true },
                            shape = RoundedCornerShape(16.dp),
                            colors =
                                ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = Ink,
                                ),
                        ) {
                            Text(intervalUnitLabels[unitIndex], style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        CalendulaDropdownMenu(
                            expanded = unitMenuExpanded,
                            onDismissRequest = { unitMenuExpanded = false },
                        ) {
                            intervalUnitLabels.forEachIndexed { index, label ->
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        unitIndex = index
                                        unitMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }
                Text(
                    "Minimum 30 minutes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedInk,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val value = amount.toLongOrNull()?.coerceAtLeast(1L) ?: 1L
                    val minutes =
                        (value * intervalUnitMinutes[unitIndex])
                            .coerceAtLeast(MIN_AUTO_BACKUP_INTERVAL_MINUTES)
                            .coerceAtMost(MAX_AUTO_BACKUP_INTERVAL_MINUTES)
                    onConfirm(minutes)
                    onDismiss()
                },
            ) {
                Text("Set")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun AutoBackupCalendarsDialog(
    calendars: List<CalendarItem>,
    selectedIds: Set<String>,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val allIds = calendars.mapTo(linkedSetOf()) { it.id }
    var checkedIds by remember(calendars, selectedIds) {
        mutableStateOf(
            if (selectedIds.isEmpty()) allIds else selectedIds.intersect(allIds),
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Calendars to back up") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Choose which calendars are included in automatic backups.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedInk,
                )
                calendars.forEach { calendar ->
                    val checked = calendar.id in checkedIds
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    checkedIds =
                                        if (checked) {
                                            checkedIds - calendar.id
                                        } else {
                                            checkedIds + calendar.id
                                        }
                                }.padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = null,
                        )
                        CalendarColorChip(
                            color = calendar.color,
                            size = CalendulaTokens.CalendarChipSize,
                            glyphSize = CalendulaTokens.CalendarGlyphSize,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                calendar.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                calendar.owner,
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = checkedIds.isNotEmpty(),
                onClick = {
                    val normalized = if (checkedIds.size == allIds.size) emptySet() else checkedIds
                    onConfirm(normalized)
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun AutoBackupKeepCountDialog(
    currentCount: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Backups to keep") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AUTO_BACKUP_KEEP_OPTIONS.forEach { option ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onConfirm(option) }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        RadioButton(
                            selected = option == currentCount,
                            onClick = { onConfirm(option) },
                        )
                        Text(
                            autoBackupKeepLabel(option),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Ink,
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
