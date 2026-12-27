package de.cresol.calendula

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import java.time.LocalTime

internal const val RELIABLE_DELIVERY_SUMMARY =
    "Start Kalend in the background when you sign in so reminders can arrive while the window is closed."

internal const val RELIABLE_DELIVERY_ERROR = "Could not update background start setting."

@Composable
internal fun NotificationSettings(
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    calendars: List<CalendarItem>,
    onShowPicker: ((@Composable () -> Unit)?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val use24Hour = LocalUse24HourFormat.current
    val locale = LocalFormatLocale.current
    val latestPreferences = rememberUpdatedState(preferences)
    var autostartEnabled by remember { mutableStateOf(ReminderAutostart.isEnabled()) }
    var autostartError by remember { mutableStateOf<String?>(null) }
    var perCalendarExpanded by remember { mutableStateOf(false) }
    var expandedCalendarIds by remember { mutableStateOf(emptySet<String>()) }
    var showAllDayReminderTime by remember { mutableStateOf(false) }
    val writableCalendars = calendars.filter { it.mutable }

    Column(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            NotificationSettingsSwitchRow(
                title = "Event reminders",
                subtitle = "Seeing reminders twice? Another calendar app is posting them too — turn them off in one of the two.",
                checked = preferences.remindersEnabled,
                onCheckedChange = { checked ->
                    val current = latestPreferences.value
                    onPreferencesChange(current.copy(remindersEnabled = checked))
                },
                shape = groupedRowShape(0, 4),
            )
            NotificationSettingsActionRow(
                title = "Default reminder",
                subtitle = reminderChoiceLabel(preferences.defaultReminder),
                shape = groupedRowShape(1, 4),
                onClick = {
                    val selected =
                        ReminderPickerSelection.Explicit(
                            latestPreferences.value.defaultReminder,
                        )
                    onShowPicker {
                        NotificationReminderPickerScreen(
                            title = "Default reminder",
                            presets = REMINDER_PRESETS,
                            selected = selected,
                            allowInherit = false,
                            onSelect = { choice ->
                                val current = latestPreferences.value
                                onPreferencesChange(current.copy(defaultReminder = choice.minutesOrEmpty()))
                            },
                            onDismiss = { onShowPicker(null) },
                        )
                    }
                },
            )
            NotificationSettingsActionRow(
                title = "All-day events",
                subtitle = reminderChoiceLabel(preferences.defaultAllDayReminder),
                shape = groupedRowShape(2, 4),
                onClick = {
                    val selected =
                        ReminderPickerSelection.Explicit(
                            latestPreferences.value.defaultAllDayReminder,
                        )
                    onShowPicker {
                        NotificationReminderPickerScreen(
                            title = "All-day events",
                            presets = ALL_DAY_REMINDER_PRESETS,
                            selected = selected,
                            allowInherit = false,
                            allDayReminderTimeMinutes = latestPreferences.value.allDayReminderTimeMinutes,
                            onSelect = { choice ->
                                val current = latestPreferences.value
                                onPreferencesChange(
                                    current.copy(defaultAllDayReminder = choice.minutesOrEmpty()),
                                )
                            },
                            onDismiss = { onShowPicker(null) },
                        )
                    }
                },
            )
            NotificationSettingsActionRow(
                title = "All-day reminder time",
                subtitle =
                    "Reminders for all-day events fire at ${
                        reminderTimeOfDayLabel(preferences.allDayReminderTimeMinutes, use24Hour, locale)
                    }",
                shape = groupedRowShape(3, 4),
                onClick = { showAllDayReminderTime = true },
            )
        }

        Spacer(Modifier.height(24.dp))

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            NotificationSettingsSwitchRow(
                title = "Reliable delivery",
                subtitle = RELIABLE_DELIVERY_SUMMARY,
                checked = autostartEnabled,
                onCheckedChange = { enabled ->
                    if (ReminderAutostart.setEnabled(enabled)) {
                        autostartEnabled = enabled
                        autostartError = null
                    } else {
                        autostartError = RELIABLE_DELIVERY_ERROR
                    }
                },
                shape = groupedRowShape(0, 2),
                error = autostartError,
            )
            NotificationSettingsActionRow(
                title = "Snooze duration",
                subtitle = reminderDurationLabel(preferences.snoozeMinutes),
                shape = groupedRowShape(1, 2),
                onClick = {
                    val selected = latestPreferences.value.snoozeMinutes
                    onShowPicker {
                        NotificationSnoozePickerScreen(
                            selectedMinutes = selected,
                            onSelect = { minutes ->
                                val current = latestPreferences.value
                                onPreferencesChange(current.copy(snoozeMinutes = minutes))
                            },
                            onDismiss = { onShowPicker(null) },
                        )
                    }
                },
            )
        }

        if (writableCalendars.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            NotificationSettingsActionRow(
                title = "Per-calendar reminders",
                subtitle =
                    "Override the default per calendar — separately for timed and all-day events. " +
                        "A calendar can keep the default, drop it, or set its own.",
                shape = groupedRowShape(0, 1),
                expanded = perCalendarExpanded,
                onClick = { perCalendarExpanded = !perCalendarExpanded },
            )
            if (perCalendarExpanded) {
                writableCalendars.groupBy(CalendarItem::owner).forEach { (owner, ownerCalendars) ->
                    Spacer(Modifier.height(16.dp))
                    Text(
                        owner,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val flatRowCount =
                            ownerCalendars.sumOf { cal -> if (cal.id in expandedCalendarIds) 3 else 1 }
                        var rowIndex = 0
                        ownerCalendars.forEach { calendar ->
                            val calendarExpanded = calendar.id in expandedCalendarIds
                            NotificationSettingsActionRow(
                                title = calendar.name.ifBlank { "(No name)" },
                                shape = groupedRowShape(rowIndex++, flatRowCount),
                                expanded = calendarExpanded,
                                leading = {
                                    CalendarColorChip(color = calendar.color)
                                },
                                onClick = {
                                    expandedCalendarIds =
                                        if (calendarExpanded) {
                                            expandedCalendarIds - calendar.id
                                        } else {
                                            expandedCalendarIds + calendar.id
                                        }
                                },
                            )
                            val defaultRowShape =
                                if (calendarExpanded) groupedRowShape(rowIndex++, flatRowCount) else groupedRowShape(0, 1)
                            val allDayRowShape =
                                if (calendarExpanded) groupedRowShape(rowIndex++, flatRowCount) else groupedRowShape(0, 1)
                            AnimatedVisibility(
                                visible = calendarExpanded,
                                enter = rememberExpandEnter(),
                                exit = rememberCollapseExit(),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    NotificationSettingsActionRow(
                                        title = "Default reminder",
                                        subtitle =
                                            reminderOverrideSummary(
                                                overrides = preferences.perCalendarReminderOverride,
                                                calendarId = calendar.id,
                                                globalDefault = preferences.defaultReminder,
                                            ),
                                        shape = defaultRowShape,
                                        onClick = {
                                            val selection =
                                                reminderSelectionOf(
                                                    latestPreferences.value.perCalendarReminderOverride,
                                                    calendar.id,
                                                )
                                            onShowPicker {
                                                NotificationReminderPickerScreen(
                                                    title = "Default reminder",
                                                    presets = REMINDER_PRESETS,
                                                    selected = selection,
                                                    allowInherit = true,
                                                    onSelect = { choice ->
                                                        val current = latestPreferences.value
                                                        onPreferencesChange(
                                                            current.copy(
                                                                perCalendarReminderOverride =
                                                                    reminderOverridesWithSelection(
                                                                        current.perCalendarReminderOverride,
                                                                        calendar.id,
                                                                        choice,
                                                                    ),
                                                            ),
                                                        )
                                                    },
                                                    onDismiss = { onShowPicker(null) },
                                                )
                                            }
                                        },
                                    )
                                    NotificationSettingsActionRow(
                                        title = "All-day events",
                                        subtitle =
                                            reminderOverrideSummary(
                                                overrides = preferences.perCalendarAllDayReminderOverride,
                                                calendarId = calendar.id,
                                                globalDefault = preferences.defaultAllDayReminder,
                                            ),
                                        shape = allDayRowShape,
                                        onClick = {
                                            val selection =
                                                reminderSelectionOf(
                                                    latestPreferences.value.perCalendarAllDayReminderOverride,
                                                    calendar.id,
                                                )
                                            onShowPicker {
                                                NotificationReminderPickerScreen(
                                                    title = "All-day events",
                                                    presets = ALL_DAY_REMINDER_PRESETS,
                                                    selected = selection,
                                                    allowInherit = true,
                                                    allDayReminderTimeMinutes =
                                                        latestPreferences.value.allDayReminderTimeMinutes,
                                                    onSelect = { choice ->
                                                        val current = latestPreferences.value
                                                        onPreferencesChange(
                                                            current.copy(
                                                                perCalendarAllDayReminderOverride =
                                                                    reminderOverridesWithSelection(
                                                                        current.perCalendarAllDayReminderOverride,
                                                                        calendar.id,
                                                                        choice,
                                                                    ),
                                                            ),
                                                        )
                                                    },
                                                    onDismiss = { onShowPicker(null) },
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAllDayReminderTime) {
        val initialMinutes = latestPreferences.value.allDayReminderTimeMinutes
        TimePickerAlert(
            initial =
                LocalTime.of(
                    (initialMinutes / 60) % 24,
                    Math.floorMod(initialMinutes, 60),
                ),
            onConfirm = { time ->
                val current = latestPreferences.value
                onPreferencesChange(
                    current.copy(allDayReminderTimeMinutes = time.hour * 60 + time.minute),
                )
                showAllDayReminderTime = false
            },
            onDismiss = { showAllDayReminderTime = false },
        )
    }
}

@Composable
private fun NotificationSettingsSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    shape: Shape,
    error: String? = null,
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = CalendulaTokens.ListRowMinHeight)
                    .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Ink,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedInk,
                    )
                }
                if (!error.isNullOrBlank()) {
                    Text(
                        error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
            )
        }
    }
}

@Composable
private fun NotificationSettingsActionRow(
    title: String,
    subtitle: String? = null,
    shape: Shape,
    expanded: Boolean? = null,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    MorphPressSurface(
        onClick = onClick,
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
                    .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (leading != null) {
                leading()
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Ink,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedInk,
                    )
                }
            }
            if (expanded != null) {
                NotificationPickerExpandTrailing(expanded)
            }
        }
    }
}
