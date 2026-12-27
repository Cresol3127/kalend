package de.cresol.calendula

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.UUID

/** Calendar-group rows in Settings with editing and deletion. */
@Composable
internal fun CalendarGroupsSection(
    groups: List<CalendarGroup>,
    calendars: List<CalendarItem>,
    onSave: (id: String, name: String, members: List<CalendarItem>) -> Unit,
    onDelete: (id: String) -> Unit,
) {
    var editorGroup by remember { mutableStateOf<CalendarGroup?>(null) }
    var creating by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (groups.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                groups.forEachIndexed { index, group ->
                    val count = group.resolve(calendars).size
                    SettingsActionRow(
                        title = group.name,
                        subtitle =
                            when (count) {
                                0 -> "No calendars in this group"
                                1 -> "1 calendar"
                                else -> "$count calendars"
                            },
                        shape = groupedRowShape(index, groups.size + 1),
                        leading = { SettingsGroupIcon(Icons.Default.Layers) },
                        onClick = { editorGroup = group },
                    )
                }
                SettingsActionRow(
                    title = "New group",
                    subtitle = "Name a set of calendars shown or hidden together",
                    shape = groupedRowShape(groups.size, groups.size + 1),
                    leading = { SettingsGroupIcon(Icons.Default.Add) },
                    onClick = { creating = true },
                )
            }
        } else {
            MorphPressSurface(
                onClick = { creating = true },
                shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = CalendulaTokens.ListRowMinHeight)
                            .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    SettingsGroupIcon(Icons.Default.Add)
                    Text(
                        "New group",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Ink,
                    )
                }
            }
        }
    }

    if (creating || editorGroup != null) {
        val editing = editorGroup
        CalendarGroupEditorDialog(
            group = editing,
            calendars = calendars,
            onDismiss = {
                creating = false
                editorGroup = null
            },
            onSave = { name, members ->
                onSave(editing?.id ?: UUID.randomUUID().toString(), name, members)
                creating = false
                editorGroup = null
            },
            onDelete =
                editing?.let { group ->
                    {
                        onDelete(group.id)
                        editorGroup = null
                    }
                },
        )
    }
}

@Composable
private fun SettingsGroupIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    androidx.compose.foundation.layout.Box(
        modifier =
            Modifier
                .padding(0.dp)
                .then(Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

@Composable
internal fun CalendarGroupEditorDialog(
    group: CalendarGroup?,
    calendars: List<CalendarItem>,
    onDismiss: () -> Unit,
    onSave: (name: String, members: List<CalendarItem>) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var name by remember(group?.id) { mutableStateOf(group?.name.orEmpty()) }
    var selected by remember(group?.id) {
        mutableStateOf(group?.resolve(calendars)?.mapTo(mutableSetOf()) { it.id }.orEmpty())
    }
    var confirmDelete by remember { mutableStateOf(false) }
    val canSave = name.isNotBlank()
    AlertDialog(
        onDismissRequest = { if (!confirmDelete) onDismiss() },
        title = { Text(if (group == null) "New calendar group" else "Edit calendar group") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Group name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (calendars.isEmpty()) {
                    Text(
                        "Create a calendar first to add it to a group.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedInk,
                    )
                }
                calendars.groupBy(CalendarItem::owner).forEach { (owner, items) ->
                    Text(
                        owner,
                        style = MaterialTheme.typography.labelMedium,
                        color = MutedInk,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    items.forEach { calendar ->
                        val checked = calendar.id in selected
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selected =
                                            if (checked) {
                                                selected - calendar.id
                                            } else {
                                                selected + calendar.id
                                            }
                                    }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Text(
                                calendar.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (group != null && onDelete != null) {
                    TextButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        Text("Delete group", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (canSave) {
                        onSave(name.trim(), calendars.filter { it.id in selected })
                    }
                },
                enabled = canSave,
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

    if (confirmDelete && group != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete group?") },
            text = { Text("\"${group.name}\" will be removed. Your calendars and their events stay as they are.") },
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
                TextButton(onClick = { confirmDelete = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
