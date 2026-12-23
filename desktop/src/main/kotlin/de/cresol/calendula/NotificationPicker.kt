package de.cresol.calendula

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal val REMINDER_PRESETS: List<Int> = listOf(0, 10, 30, 60, 1440)
internal val ALL_DAY_REMINDER_PRESETS: List<Int> = listOf(0, 1440, 2880, 10080)
internal val SNOOZE_PRESETS: List<Int> = listOf(5, 10, 15, 30, 60)

internal enum class ReminderUnit(
    val minutes: Int,
    val label: String,
) {
    MINUTES(1, "minutes"),
    HOURS(60, "hours"),
    DAYS(1440, "days"),
    WEEKS(10080, "weeks"),
}

internal sealed interface ReminderPickerSelection {
    data object Inherit : ReminderPickerSelection

    data class Explicit(
        val minutes: List<Int>,
    ) : ReminderPickerSelection
}

private fun reminderPlural(
    value: Int,
    unit: String,
): String = if (value == 1) "$value $unit" else "$value ${unit}s"

internal fun ReminderPickerSelection.minutesOrEmpty(): List<Int> =
    when (this) {
        ReminderPickerSelection.Inherit -> emptyList()
        is ReminderPickerSelection.Explicit -> minutes
    }

internal fun reminderLeadTimeLabel(minutes: Int): String =
    when {
        minutes == 0 -> "At time of event"
        minutes < 0 -> "${reminderDurationLabel(-minutes)} after"
        minutes % 10080 == 0 -> "${reminderPlural(minutes / 10080, "week")} before"
        minutes % 1440 == 0 -> "${reminderPlural(minutes / 1440, "day")} before"
        minutes % 60 == 0 -> "${reminderPlural(minutes / 60, "hour")} before"
        else -> "${reminderPlural(minutes, "minute")} before"
    }

internal fun reminderChoiceLabel(minutes: List<Int>): String =
    if (minutes.isEmpty()) "None" else minutes.map(::reminderLeadTimeLabel).joinToString(", ")

internal fun reminderMinutesToggled(
    selected: List<Int>,
    minute: Int,
): List<Int> = if (minute in selected) selected - minute else selected + minute

internal fun customReminderMinutes(
    amountText: String,
    unit: ReminderUnit,
): Int? = amountText.toIntOrNull()?.takeIf { it in 1..999 }?.let { it * unit.minutes }

internal fun reminderOverrideSummary(
    overrides: Map<String, List<Int>>,
    calendarId: String,
    globalDefault: List<Int>,
): String =
    if (calendarId in overrides) {
        reminderChoiceLabel(overrides[calendarId].orEmpty())
    } else {
        "Default (${reminderChoiceLabel(globalDefault)})"
    }

internal fun reminderSelectionOf(
    overrides: Map<String, List<Int>>,
    calendarId: String,
): ReminderPickerSelection =
    if (calendarId !in overrides) {
        ReminderPickerSelection.Inherit
    } else {
        ReminderPickerSelection.Explicit(overrides[calendarId].orEmpty())
    }

internal fun reminderOverridesWithSelection(
    overrides: Map<String, List<Int>>,
    calendarId: String,
    selection: ReminderPickerSelection,
): Map<String, List<Int>> =
    when (selection) {
        ReminderPickerSelection.Inherit -> overrides - calendarId
        is ReminderPickerSelection.Explicit -> overrides + (calendarId to selection.minutes)
    }

internal fun reminderDurationLabel(minutes: Int): String {
    val hours = minutes / 60
    val rest = minutes % 60
    val hoursPart = reminderPlural(hours, "hour")
    val minutesPart = reminderPlural(rest, "minute")
    return when {
        hours == 0 -> minutesPart
        rest == 0 -> hoursPart
        else -> "$hoursPart $minutesPart"
    }
}

internal fun reminderTimeOfDayLabel(
    minutesOfDay: Int,
    use24Hour: Boolean,
    locale: java.util.Locale,
): String =
    formatClockTime(
        java.time.LocalTime.of((minutesOfDay / 60) % 24, minutesOfDay % 60),
        use24Hour,
        locale,
    )

internal fun allDayReminderFiringSummary(
    minutesOfDay: Int,
    use24Hour: Boolean,
    locale: java.util.Locale,
): String = "Notifies at ${reminderTimeOfDayLabel(minutesOfDay, use24Hour, locale)}"

@Composable
internal fun NotificationPickerScaffold(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    RegisterOverlayDismiss(visible = true, onDismiss = onDismiss)
    val scrollState = rememberScrollState()
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    content = content,
                )
                CalendulaVerticalScrollbar(
                    adapter = rememberScrollbarAdapter(scrollState),
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 2.dp),
                )
            }
        }
    }
}

@Composable
internal fun NotificationPickerRow(
    title: String,
    selected: Boolean,
    shape: Shape,
    onClick: () -> Unit,
    summary: String? = null,
    trailing: @Composable () -> Unit,
) {
    val containerColor =
        if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    MorphPressSurface(
        onClick = onClick,
        shape = shape,
        containerColor = containerColor,
        pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = CalendulaTokens.ListRowMinHeight)
                    .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!summary.isNullOrBlank()) {
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            trailing()
        }
    }
}

@Composable
internal fun NotificationPickerCheckTrailing(selected: Boolean) {
    if (selected) {
        Icon(
            Icons.Default.Check,
            contentDescription = "Selected",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun NotificationPickerExpandTrailing(expanded: Boolean) {
    Icon(
        Icons.Default.KeyboardArrowDown,
        contentDescription = null,
        tint = MutedInk,
        modifier = Modifier.size(20.dp).rotate(if (expanded) 180f else 0f),
    )
}

@Composable
internal fun NotificationCustomDurationEditor(
    shape: Shape,
    amountText: String,
    onAmountChange: (String) -> Unit,
    units: List<ReminderUnit>,
    selectedUnit: ReminderUnit,
    onUnitChange: (ReminderUnit) -> Unit,
    preview: String?,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = onAmountChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium,
                    placeholder = { Text("Amount", style = MaterialTheme.typography.titleMedium) },
                    modifier = Modifier.width(104.dp),
                )
                Spacer(Modifier.weight(1f))
                FilledTonalButton(
                    onClick = onConfirm,
                    enabled = confirmEnabled,
                    shape = MaterialTheme.shapes.large,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    Text("Set")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                units.forEach { unit ->
                    val unitSelected = unit == selectedUnit
                    FilledTonalButton(
                        onClick = { onUnitChange(unit) },
                        shape = MaterialTheme.shapes.large,
                        colors =
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor =
                                    if (unitSelected) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    },
                                contentColor =
                                    if (unitSelected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        Ink
                                    },
                            ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(unit.label)
                    }
                }
            }
            if (!preview.isNullOrBlank()) {
                Text(
                    preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedInk,
                )
            }
        }
    }
}
