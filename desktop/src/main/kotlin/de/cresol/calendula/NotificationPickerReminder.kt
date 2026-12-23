package de.cresol.calendula

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun NotificationReminderPickerScreen(
    title: String,
    presets: List<Int>,
    selected: ReminderPickerSelection,
    allowInherit: Boolean,
    onSelect: (ReminderPickerSelection) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    allDayReminderTimeMinutes: Int? = null,
) {
    val use24Hour = LocalUse24HourFormat.current
    val locale = LocalFormatLocale.current
    val allDaySummary =
        allDayReminderTimeMinutes?.let { allDayReminderFiringSummary(it, use24Hour, locale) }

    // The picker stays open across edits, so it owns the live selection and
    // reports each toggle immediately. The returned selection is always the
    // complete new value, never a stale delta.
    var current by remember { mutableStateOf(selected) }
    var seenCustom by remember {
        mutableStateOf(selected.minutesOrEmpty().filter { it !in presets }.toSet())
    }
    var customExpanded by remember { mutableStateOf(false) }
    var amountText by remember { mutableStateOf("") }
    var selectedUnit by remember { mutableStateOf(ReminderUnit.MINUTES) }

    val inherits = current == ReminderPickerSelection.Inherit
    val explicitMinutes = (current as? ReminderPickerSelection.Explicit)?.minutes
    val selectedMinutes = explicitMinutes.orEmpty()
    val isNone = explicitMinutes != null && explicitMinutes.isEmpty()
    val rows = presets + seenCustom.filter { it !in presets }.sorted()
    val totalRows = rows.size + 1
    val customMinutes = customReminderMinutes(amountText, selectedUnit)

    fun apply(selection: ReminderPickerSelection) {
        current = selection
        onSelect(selection)
    }

    fun toggle(minute: Int) {
        val base = (current as? ReminderPickerSelection.Explicit)?.minutes.orEmpty()
        apply(ReminderPickerSelection.Explicit(reminderMinutesToggled(base, minute)))
    }

    NotificationPickerScaffold(title = title, onDismiss = onDismiss, modifier = modifier) {
        if (allowInherit) {
            NotificationPickerRow(
                title = "Use default reminder",
                selected = inherits,
                shape = groupedRowShape(0, 2),
                onClick = { apply(ReminderPickerSelection.Inherit) },
                trailing = { NotificationPickerCheckTrailing(inherits) },
            )
            NotificationPickerRow(
                title = "None",
                selected = isNone,
                shape = groupedRowShape(1, 2),
                onClick = { apply(ReminderPickerSelection.Explicit(emptyList())) },
                trailing = { NotificationPickerCheckTrailing(isNone) },
            )
        } else {
            NotificationPickerRow(
                title = "None",
                selected = isNone,
                shape = groupedRowShape(0, 1),
                onClick = { apply(ReminderPickerSelection.Explicit(emptyList())) },
                trailing = { NotificationPickerCheckTrailing(isNone) },
            )
        }

        Spacer(Modifier.height(24.dp))

        rows.forEachIndexed { index, minutes ->
            val rowSelected = minutes in selectedMinutes
            NotificationPickerRow(
                title = reminderLeadTimeLabel(minutes),
                summary = allDaySummary,
                selected = rowSelected,
                shape = groupedRowShape(index, totalRows),
                onClick = { toggle(minutes) },
                trailing = {
                    Checkbox(
                        checked = rowSelected,
                        onCheckedChange = { toggle(minutes) },
                    )
                },
            )
        }

        NotificationPickerRow(
            title = "Custom",
            selected = false,
            shape = groupedRowShape(rows.size, totalRows),
            onClick = { customExpanded = !customExpanded },
            trailing = { NotificationPickerExpandTrailing(customExpanded) },
        )

        AnimatedVisibility(
            visible = customExpanded,
            enter = rememberExpandEnter(),
            exit = rememberCollapseExit(),
        ) {
            NotificationCustomDurationEditor(
                shape = groupedRowShape(totalRows - 1, totalRows),
                amountText = amountText,
                onAmountChange = { raw -> amountText = raw.filter(Char::isDigit).take(3) },
                units = ReminderUnit.entries,
                selectedUnit = selectedUnit,
                onUnitChange = { selectedUnit = it },
                preview = customMinutes?.let(::reminderLeadTimeLabel),
                confirmEnabled = customMinutes != null,
                onConfirm = {
                    val minutes = customMinutes ?: return@NotificationCustomDurationEditor
                    val base = current.minutesOrEmpty()
                    seenCustom = seenCustom + minutes
                    apply(
                        ReminderPickerSelection.Explicit(
                            if (minutes in base) base else base + minutes,
                        ),
                    )
                    amountText = ""
                    customExpanded = false
                },
            )
        }
    }
}
