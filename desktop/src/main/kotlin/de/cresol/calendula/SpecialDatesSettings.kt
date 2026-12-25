package de.cresol.calendula

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.cresol.calendula.core.contacts.SpecialDateType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.file.Path
import java.text.DateFormat
import java.util.Date

@Composable
internal fun SpecialDatesSettingsSection(
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    onSyncSpecialDates: (CalendulaPreferences) -> Unit,
    onRemindersChange: (SpecialDateType, List<Int>) -> Unit,
) {
    val formatLocale = LocalFormatLocale.current
    val scope = rememberCoroutineScope()
    var confirmDisableAll by remember { mutableStateOf(false) }
    var confirmDisableType by remember { mutableStateOf<SpecialDateType?>(null) }
    var editTemplate by remember { mutableStateOf<SpecialDateType?>(null) }
    var reminderPickerType by remember { mutableStateOf<SpecialDateType?>(null) }
    var addingFile by remember { mutableStateOf(false) }

    fun applyAndSync(updated: CalendulaPreferences) {
        onPreferencesChange(updated)
        onSyncSpecialDates(updated)
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsSwitchRow(
            title = "Show contact dates",
            subtitle =
                "Mirror your contacts' birthdays and other dates into local calendars. " +
                    "Reads contacts on this device only — nothing is uploaded, and your contacts are never changed.",
            checked = preferences.specialDatesEnabled,
            shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
            onCheckedChange = { want ->
                if (want) {
                    applyAndSync(preferences.copy(specialDatesEnabled = true))
                } else {
                    confirmDisableAll = true
                }
            },
        )

        if (preferences.specialDatesEnabled) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionLabel("Contact files")
                Text(
                    "Calendula Desktop reads these vCard (.vcf) files and never writes to them. " +
                        "Add one file or several; dates are merged across them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedInk,
                )
            }
            if (preferences.specialDatesVcardPaths.isEmpty()) {
                Text(
                    "No vCard files added yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedInk,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    preferences.specialDatesVcardPaths.forEachIndexed { index, rawPath ->
                        SpecialDatesFileRow(
                            path = rawPath,
                            shape = groupedRowShape(index, preferences.specialDatesVcardPaths.size),
                            onRemove = {
                                val updated =
                                    preferences.copy(
                                        specialDatesVcardPaths =
                                            preferences.specialDatesVcardPaths.filterNot { it == rawPath },
                                    )
                                applyAndSync(updated)
                            },
                        )
                    }
                }
            }
            SettingsActionRow(
                title = if (addingFile) "Choosing file…" else "Add vCard file",
                subtitle = "Pick a .vcf file from this device",
                enabled = !addingFile,
                shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
                onClick = {
                    if (addingFile) return@SettingsActionRow
                    scope.launch {
                        addingFile = true
                        val path =
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    XdgFilePortal.openFile(
                                        title = "Choose vCard file",
                                        initialDirectory = Path.of(System.getProperty("user.home")),
                                    )
                                }
                            }.getOrNull()
                        addingFile = false
                        if (path != null) {
                            val updated =
                                preferences.copy(
                                    specialDatesVcardPaths =
                                        (preferences.specialDatesVcardPaths + path.toString()).distinct(),
                                )
                            applyAndSync(updated)
                        }
                    }
                },
            )

            SpecialDateType.entries.forEach { type ->
                val enabled = type in preferences.specialDatesTypes
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SettingsSwitchRow(
                        title = specialDateTypeSettingLabel(type),
                        checked = enabled,
                        shape =
                            if (enabled) {
                                groupedRowShape(0, 3)
                            } else {
                                RoundedCornerShape(CalendulaTokens.GroupedCorner)
                            },
                        onCheckedChange = { want ->
                            if (want) {
                                applyAndSync(
                                    preferences.copy(
                                        specialDatesTypes = preferences.specialDatesTypes + type,
                                    ),
                                )
                            } else {
                                confirmDisableType = type
                            }
                        },
                    )
                    if (enabled) {
                        SettingsActionRow(
                            title = "Title format",
                            subtitle = resolveSpecialDateTitleTemplate(type, preferences.specialDatesTitleTemplates),
                            shape = groupedRowShape(1, 3),
                            onClick = { editTemplate = type },
                        )
                        val calendarId = preferences.specialDatesCalendarIds[type]
                        val reminderMinutes =
                            calendarId?.let { preferences.perCalendarAllDayReminderOverride[it] }
                                ?: preferences.defaultAllDayReminder
                        SettingsActionRow(
                            title = "Reminders",
                            subtitle = reminderChoiceLabel(reminderMinutes),
                            shape = groupedRowShape(2, 3),
                            onClick = { reminderPickerType = type },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsSwitchRow(
                    title = "Show year",
                    subtitle = "Include {year} and {age} in titles when the year is known",
                    checked = preferences.specialDatesShowYear,
                    shape = groupedRowShape(0, 2),
                    onCheckedChange = { checked ->
                        applyAndSync(preferences.copy(specialDatesShowYear = checked))
                    },
                )
                SettingsActionRow(
                    title = "Sync now",
                    subtitle = specialDatesLastRunLabel(preferences, formatLocale),
                    shape = groupedRowShape(1, 2),
                    onClick = { onSyncSpecialDates(preferences) },
                )
            }

            Text(
                "Set each calendar's colour and visibility in Calendars settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MutedInk,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    if (confirmDisableAll) {
        SpecialDatesDisableDialog(
            message =
                "This deletes the contact-date calendars and their events. " +
                    "Any reminders or notes you added to them will be lost.",
            onConfirm = {
                confirmDisableAll = false
                applyAndSync(preferences.copy(specialDatesEnabled = false))
            },
            onDismiss = { confirmDisableAll = false },
        )
    }
    confirmDisableType?.let { type ->
        SpecialDatesDisableDialog(
            message =
                "This deletes the “${specialDateTypeSettingLabel(type)}” calendar and its events. " +
                    "Any reminders or notes you added to them will be lost.",
            onConfirm = {
                confirmDisableType = null
                applyAndSync(
                    preferences.copy(
                        specialDatesTypes = preferences.specialDatesTypes - type,
                    ),
                )
            },
            onDismiss = { confirmDisableType = null },
        )
    }
    editTemplate?.let { type ->
        SpecialDatesTemplateDialog(
            initial = resolveSpecialDateTitleTemplate(type, preferences.specialDatesTitleTemplates),
            onConfirm = { value ->
                editTemplate = null
                applyAndSync(
                    preferences.copy(
                        specialDatesTitleTemplates =
                            preferences.specialDatesTitleTemplates + (type to value.trim()),
                    ),
                )
            },
            onDismiss = { editTemplate = null },
        )
    }
    reminderPickerType?.let { type ->
        val calendarId = preferences.specialDatesCalendarIds[type]
        val initial =
            calendarId?.let { preferences.perCalendarAllDayReminderOverride[it] }
                ?: preferences.defaultAllDayReminder
        SpecialDatesReminderDialog(
            initial = initial,
            onConfirm = { minutes ->
                reminderPickerType = null
                onRemindersChange(type, minutes)
            },
            onDismiss = { reminderPickerType = null },
        )
    }
}

private fun specialDatesLastRunLabel(
    preferences: CalendulaPreferences,
    locale: java.util.Locale,
): String {
    val lastRun = preferences.specialDatesLastRunMillis
    val base =
        if (lastRun <= 0L) {
            "Not synced yet"
        } else {
            val formatter = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
            "Last synced ${formatter.format(Date(lastRun))}"
        }
    val error = preferences.specialDatesLastStatus?.takeIf(String::isNotBlank)
    return if (error == null) base else "$base · $error"
}

@Composable
private fun SpecialDatesFileRow(
    path: String,
    shape: androidx.compose.ui.graphics.Shape,
    onRemove: () -> Unit,
) {
    val fileName = remember(path) { runCatching { Path.of(path).fileName?.toString() }.getOrNull() ?: path }
    MorphPressSurface(
        onClick = onRemove,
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
                    .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    fileName,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    path,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Remove $fileName",
                    tint = MutedInk,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun SpecialDatesDisableDialog(
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Turn off contact dates?") },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Turn off") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun SpecialDatesTemplateDialog(
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Title format") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Use {name} for the contact, {label} for the date's label (or its type), " +
                        "{year} for the year (the birth year, or an anniversary's start year) and " +
                        "{age} for the age or years since. {year} and {age} are hidden when the year " +
                        "is unknown; {age} shows in Calendula only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedInk,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text) },
                enabled = text.isNotBlank(),
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun SpecialDatesReminderDialog(
    initial: List<Int>,
    onConfirm: (List<Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reminders") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ALL_DAY_REMINDER_PRESETS.forEachIndexed { index, minutes ->
                    NotificationPickerRow(
                        title = reminderLeadTimeLabel(minutes),
                        selected = minutes in selected,
                        shape = groupedRowShape(index, ALL_DAY_REMINDER_PRESETS.size),
                        onClick = {
                            selected = reminderMinutesToggled(selected, minutes).sorted()
                        },
                        trailing = {
                            NotificationPickerCheckTrailing(selected = minutes in selected)
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
