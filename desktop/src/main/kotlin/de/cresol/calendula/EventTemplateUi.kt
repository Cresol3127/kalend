package de.cresol.calendula

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.cresol.calendula.core.domain.EventAvailability

/** The icon templates go by, as upstream: a clipboard for a saved preset. */
internal val TemplateIcon: ImageVector
    get() = Icons.AutoMirrored.Outlined.Assignment

internal fun templateFieldLabel(field: TemplateField): String =
    when (field) {
        TemplateField.TITLE -> "Title"
        TemplateField.CALENDAR -> "Calendar"
        TemplateField.TIME -> "Start time"
        TemplateField.DURATION -> "Duration"
        TemplateField.LOCATION -> "Location"
        TemplateField.DESCRIPTION -> "Description"
        TemplateField.REMINDERS -> "Reminders"
        TemplateField.RECURRENCE -> "Recurrence"
        TemplateField.AVAILABILITY -> "Availability"
        TemplateField.VISIBILITY -> "Visibility"
        TemplateField.COLOR -> "Color"
        TemplateField.GUESTS -> "Guests"
    }

/** The names of the fields [template] sets, for a list row. */
internal fun templateFieldsLine(template: EventTemplate): String =
    TemplateField.entries
        .filter { it in template.fields }
        .joinToString(", ") { templateFieldLabel(it) }

/** What [field] of [template] sets, in one line; null when there is nothing to show. */
@Composable
internal fun templateFieldSummary(
    field: TemplateField,
    template: EventTemplate,
    calendars: List<CalendarItem>,
): String? =
    when (field) {
        TemplateField.TITLE -> template.title.takeIf { it.isNotBlank() }
        TemplateField.CALENDAR ->
            template.calendar?.let { ref ->
                calendars.firstOrNull { it.id == ref.id }?.name ?: ref.name
            }
        TemplateField.TIME ->
            if (template.allDay) {
                "All day"
            } else {
                formatClockTime(
                    template.startTime,
                    LocalUse24HourFormat.current,
                    LocalFormatLocale.current,
                )
            }
        TemplateField.DURATION -> {
            val minutes = template.durationMinutes
            if (minutes >= 1440 && minutes % 1440 == 0) {
                val days = minutes / 1440
                if (days == 1) "1 day" else "$days days"
            } else {
                formatDurationLabel(minutes)
            }
        }
        TemplateField.LOCATION -> template.location.takeIf { it.isNotBlank() }
        TemplateField.DESCRIPTION ->
            template.description.lineSequence().firstOrNull { it.isNotBlank() }
        TemplateField.REMINDERS ->
            formatReminderSummary(template.reminders).ifBlank { "No reminder" }
        TemplateField.RECURRENCE ->
            template.recurrenceRule?.let(::formatRecurrenceLabel) ?: "Does not repeat"
        TemplateField.AVAILABILITY ->
            (template.availability ?: EventAvailability.BUSY).label
        TemplateField.VISIBILITY ->
            template.visibility?.label ?: "Default"
        TemplateField.COLOR ->
            if (template.colorArgb == null) "Default color" else "Own color"
        TemplateField.GUESTS ->
            if (template.guests.size == 1) "1 guest" else "${template.guests.size} guests"
    }

@Composable
internal fun TemplateLeading(
    template: EventTemplate,
    calendars: List<CalendarItem>,
    modifier: Modifier = Modifier,
) {
    val calendar =
        template.calendar
            ?.takeIf { TemplateField.CALENDAR in template.fields }
            ?.let { ref -> calendars.firstOrNull { it.id == ref.id } }
    if (calendar != null) {
        CalendarColorChip(
            color = calendar.color,
            modifier = modifier,
        )
    } else {
        Box(
            modifier =
                Modifier
                    .then(modifier)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                TemplateIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * The templates to apply, in the user's order; choosing one applies it and
 * closes. "Save this" in the title bar keeps the open event as a new template.
 */
@Composable
internal fun TemplatePickerDialog(
    templates: List<EventTemplate>,
    calendars: List<CalendarItem>,
    onApply: (EventTemplate) -> Unit,
    onSaveThis: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        "Templates",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                    )
                    if (onSaveThis != null) {
                        TextButton(onClick = onSaveThis) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save this")
                        }
                    }
                }
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (templates.isEmpty()) {
                            Text(
                                if (onSaveThis != null) {
                                    "No templates yet. Tap Save this to keep this event's details and start the next one from them."
                                } else {
                                    "No templates yet. Fill in this event, then save it here to start the next one from it."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                        templates.forEach { template ->
                            Surface(
                                onClick = { onApply(template) },
                                shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = CalendulaTokens.ListRowMinHeight)
                                            .padding(
                                                horizontal = CalendulaTokens.GroupedInset,
                                                vertical = 12.dp,
                                            ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    TemplateLeading(template, calendars)
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            template.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            templateFieldsLine(template),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Name a template and pick its fields. [offered] are the fields to choose
 * from, with what [values] holds for each; saving from the event editor offers
 * every field of the event, editing one in Settings the fields it has.
 */
@Composable
internal fun TemplateEditorDialog(
    values: EventTemplate,
    offered: List<TemplateField>,
    initialName: String,
    initialFields: Set<TemplateField>,
    calendars: List<CalendarItem>,
    existing: List<EventTemplate>,
    onSave: (name: String, fields: Set<TemplateField>) -> Unit,
    onClose: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var name by remember(values.id) { mutableStateOf(initialName) }
    var fields by remember(values.id) { mutableStateOf(initialFields) }
    var confirmDelete by remember { mutableStateOf(false) }
    val trimmedName = name.trim()
    val valid = trimmedName.isNotEmpty() && fields.isNotEmpty()
    val replaces =
        existing.firstOrNull {
            it.id != values.id && it.name.trim().equals(trimmedName, ignoreCase = true)
        }
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        if (initialName.isBlank() && onDelete == null) "Save as template" else "Edit template",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                    )
                    Button(
                        onClick = { if (valid) onSave(trimmedName, fields) },
                        enabled = valid,
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Text("Save")
                    }
                }
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        GroupedCard(contentPadding = CalendulaTokens.GroupedInset) {
                            Text(
                                "Name",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                            InlineTextField(
                                value = name,
                                onValueChange = { name = it },
                                placeholder = "Template name",
                                textStyle = MaterialTheme.typography.titleMedium,
                            )
                            if (replaces != null) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Replaces the template “${replaces.name}”.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Text(
                            "Fields it fills in",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        if (offered.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                offered.forEachIndexed { index, field ->
                                    SettingsSwitchRow(
                                        title = templateFieldLabel(field),
                                        subtitle = templateFieldSummary(field, values, calendars),
                                        checked = field in fields,
                                        shape = groupedRowShape(index, offered.size),
                                        onCheckedChange = { checked ->
                                            fields =
                                                if (checked) fields + field else fields - field
                                        },
                                    )
                                }
                            }
                        }
                        if (onDelete != null) {
                            Surface(
                                onClick = { confirmDelete = true },
                                shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            ) {
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = CalendulaTokens.ListRowMinHeight)
                                            .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                    Text(
                                        "Delete template",
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete template?") },
            text = {
                Text("“${values.name}” will be deleted. Events made from it stay as they are.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            },
        )
    }
}

/** A list row for one saved template, used by Settings and the + menu. */
@Composable
internal fun TemplateMenuRow(
    template: EventTemplate,
    calendars: List<CalendarItem>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = CalendulaTokens.ListRowMinHeight)
                    .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TemplateLeading(template, calendars, Modifier.size(32.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    template.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    templateFieldsLine(template),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Visual check mark used by the template menu when needed. */
@Composable
internal fun TemplateCheckMark(modifier: Modifier = Modifier) {
    Icon(
        Icons.Default.Check,
        contentDescription = null,
        modifier = modifier.size(18.dp),
    )
}
