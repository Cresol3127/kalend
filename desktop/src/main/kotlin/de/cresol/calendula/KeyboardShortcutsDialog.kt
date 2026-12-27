package de.cresol.calendula

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal data class ShortcutItem(
    val keys: List<String>,
    val description: String,
)

internal data class ShortcutGroup(
    val title: String,
    val items: List<ShortcutItem>,
)

internal val kalendShortcutGroups: List<ShortcutGroup> =
    listOf(
        ShortcutGroup(
            title = "General",
            items =
                listOf(
                    ShortcutItem(listOf("Ctrl", "/"), "Show or hide keyboard shortcuts"),
                    ShortcutItem(listOf("Ctrl", "N"), "Create a new event"),
                    ShortcutItem(listOf("Ctrl", "F"), "Search events"),
                    ShortcutItem(listOf("Ctrl", ","), "Open Settings"),
                    ShortcutItem(listOf("Ctrl", "R"), "Sync calendars now"),
                    ShortcutItem(listOf("Esc"), "Close dialog, search, drawer, or settings"),
                ),
        ),
        ShortcutGroup(
            title = "Navigation & gestures",
            items =
                listOf(
                    ShortcutItem(listOf("Ctrl", "T"), "Jump to today"),
                    ShortcutItem(listOf("Alt", "←"), "Previous month, week, or day"),
                    ShortcutItem(listOf("Alt", "→"), "Next month, week, or day"),
                    ShortcutItem(listOf("Page Up / Down"), "Step backward or forward"),
                    ShortcutItem(listOf("Scroll / Sideways"), "Move through Month, Week, and Day grids"),
                    ShortcutItem(listOf("Shift", "Scroll"), "Horizontal paging with a regular mouse wheel"),
                ),
        ),
        ShortcutGroup(
            title = "Views",
            items =
                listOf(
                    ShortcutItem(listOf("Ctrl", "1"), "Month view"),
                    ShortcutItem(listOf("Ctrl", "2"), "Week view"),
                    ShortcutItem(listOf("Ctrl", "3"), "Multi-day view"),
                    ShortcutItem(listOf("Ctrl", "4"), "Day view"),
                    ShortcutItem(listOf("Ctrl", "5"), "Agenda view"),
                ),
        ),
        ShortcutGroup(
            title = "Timeline",
            items =
                listOf(
                    ShortcutItem(listOf("Ctrl", "Scroll"), "Zoom timeline hour height"),
                ),
        ),
    )

@Composable
internal fun KeyboardShortcutsDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "Keyboard shortcuts",
                style = MaterialTheme.typography.headlineSmall,
                color = Ink,
            )
        },
        text = {
            Column(
                modifier =
                    Modifier
                        .widthIn(min = 380.dp, max = 560.dp)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                kalendShortcutGroups.forEach { group ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            group.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        group.items.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    item.description,
                                    modifier = Modifier.weight(1f).padding(end = 16.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Ink,
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    item.keys.forEachIndexed { idx, key ->
                                        if (idx > 0) {
                                            Text(
                                                "+",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MutedInk,
                                            )
                                        }
                                        KeycapBadge(key)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun KeycapBadge(label: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            color = Ink,
        )
    }
}
