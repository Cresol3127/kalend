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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.cresol.calendula.core.domain.CalendarEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.file.Path

private data class ParsedRestore(
    val fileName: String,
    val events: List<CalendarEvent>,
)

private val intervalUnitMinutes = listOf(1L, 60L, 1_440L, 10_080L)
private val intervalUnitLabels = listOf("Minutes", "Hours", "Days", "Weeks")

@Composable
internal fun BackupScreen(
    writableCalendars: List<CalendarItem>,
    defaultTargetCalendarId: String?,
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    onExportBackup: suspend () -> String?,
    onImportBackup: suspend (List<CalendarEvent>, String) -> BackupRestoreResult,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollState = rememberScrollState()
    var busy by remember { mutableStateOf(false) }
    var showIntervalDialog by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<ParsedRestore?>(null) }
    var selectedTargetId by remember { mutableStateOf<String?>(null) }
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

    RegisterOverlayDismiss(
        visible = pendingRestore == null && !showIntervalDialog,
        onDismiss = onBack,
    )

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(bottom = 96.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier =
                        Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(64.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Ink,
                            )
                        }
                    }
                    Text(
                        "Backup & restore",
                        modifier = Modifier.padding(horizontal = 8.dp),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Normal,
                        color = Ink,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Synced calendars live on your CalDAV server, so export them to an .ics file to keep a local copy.",
                        modifier = Modifier.padding(horizontal = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedInk,
                    )
                    Spacer(Modifier.height(16.dp))

                    val autoEnabled = preferences.autoBackupEnabled
                    val totalRows = if (autoEnabled) 5 else 3
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        BackupRow(
                            title = "Export as .ics file",
                            shape = groupedRowShape(0, totalRows),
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
                            shape = groupedRowShape(1, totalRows),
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
                                                ParsedRestore(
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
                        BackupRow(
                            title = "Automatic backup",
                            subtitle = "Periodically export your synced calendars to a folder as an .ics file.",
                            shape = groupedRowShape(2, totalRows),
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
                                shape = groupedRowShape(3, totalRows),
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
                                shape = groupedRowShape(4, totalRows),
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
        RestoreTargetDialog(
            pending = pending,
            writableCalendars = writableCalendars,
            selectedTargetId = selectedTargetId,
            busy = busy,
            onSelectTarget = { selectedTargetId = it },
            onDismiss = { if (!busy) pendingRestore = null },
            onConfirm = {
                val targetId = selectedTargetId ?: return@RestoreTargetDialog
                if (busy) return@RestoreTargetDialog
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
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .alpha(if (enabled) 1f else 0.55f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (leading != null) leading()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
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
private fun RestoreTargetDialog(
    pending: ParsedRestore,
    writableCalendars: List<CalendarItem>,
    selectedTargetId: String?,
    busy: Boolean,
    onSelectTarget: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restore from .ics file") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "${pending.fileName} · ${pending.events.size} event${if (pending.events.size == 1) "" else "s"}. " +
                        "Choose a calendar to import into. Existing events are skipped.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedInk,
                )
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
                            style = MaterialTheme.typography.titleMedium,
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
                        placeholder = { Text("1") },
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
                            Text(intervalUnitLabels[unitIndex])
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
