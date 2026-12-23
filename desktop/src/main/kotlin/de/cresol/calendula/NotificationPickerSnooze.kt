package de.cresol.calendula

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

@Composable
internal fun NotificationSnoozePickerScreen(
    selectedMinutes: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    presets: List<Int> = SNOOZE_PRESETS,
) {
    val selectedIsCustom = selectedMinutes !in presets
    val initialUnit =
        if (selectedIsCustom && selectedMinutes % 60 == 0) ReminderUnit.HOURS else ReminderUnit.MINUTES
    val initialAmount =
        if (selectedIsCustom) {
            (if (initialUnit == ReminderUnit.HOURS) selectedMinutes / 60 else selectedMinutes).toString()
        } else {
            ""
        }
    val totalRows = presets.size + 1

    var customExpanded by remember { mutableStateOf(false) }
    var amountText by remember { mutableStateOf(initialAmount) }
    var selectedUnit by remember { mutableStateOf(initialUnit) }
    val customMinutes = customReminderMinutes(amountText, selectedUnit)

    NotificationPickerScaffold(title = "Snooze duration", onDismiss = onDismiss, modifier = modifier) {
        presets.forEachIndexed { index, minutes ->
            val rowSelected = selectedMinutes == minutes
            NotificationPickerRow(
                title = reminderDurationLabel(minutes),
                selected = rowSelected,
                shape = groupedRowShape(index, totalRows),
                onClick = {
                    onSelect(minutes)
                    onDismiss()
                },
                trailing = {
                    Checkbox(
                        checked = rowSelected,
                        onCheckedChange = null,
                    )
                },
            )
        }

        NotificationPickerRow(
            title = if (selectedIsCustom) reminderDurationLabel(selectedMinutes) else "Custom",
            selected = selectedIsCustom,
            shape = groupedRowShape(presets.size, totalRows),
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
                units = listOf(ReminderUnit.MINUTES, ReminderUnit.HOURS),
                selectedUnit = selectedUnit,
                onUnitChange = { selectedUnit = it },
                preview = customMinutes?.let(::reminderDurationLabel),
                confirmEnabled = customMinutes != null,
                onConfirm = {
                    val minutes = customMinutes ?: return@NotificationCustomDurationEditor
                    onSelect(minutes)
                    onDismiss()
                },
            )
        }
    }
}
