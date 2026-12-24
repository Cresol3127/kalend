package de.cresol.calendula

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.cresol.calendula.core.domain.MonthlyWeekday
import de.cresol.calendula.core.domain.RecurrenceEnd
import de.cresol.calendula.core.domain.RecurrenceFreq
import de.cresol.calendula.core.domain.SimpleRecurrence
import de.cresol.calendula.core.domain.parseSimpleRecurrence
import de.cresol.calendula.core.domain.toRRule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

private enum class RecurrenceEndMode {
    Never,
    Until,
    Count,
}

/**
 * Two-step recurrence picker matching the mobile dialog: a list of presets
 * plus "Custom", followed by a small builder for interval, weekdays, monthly
 * position and end condition. Selecting a row returns the RRULE to the form.
 */
@Composable
internal fun RecurrencePickerPane(
    currentRule: String?,
    startDate: LocalDate,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = LocalFormatLocale.current
    val zone = ZoneId.systemDefault()
    val trimmedRule = currentRule?.trim()?.takeIf(String::isNotEmpty)
    val parsed =
        remember(trimmedRule, zone) {
            trimmedRule?.let { runCatching { parseSimpleRecurrence(it, zone) }.getOrNull() }
        }
    val plainPreset =
        parsed != null &&
            parsed.interval == 1 &&
            parsed.end == RecurrenceEnd.Never &&
            parsed.byDays.isEmpty() &&
            parsed.monthlyWeekday == null
    var customMode by remember(trimmedRule, startDate) { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!customMode) {
                val presets =
                    listOf(
                        "Does not repeat" to null,
                        "Every day" to "FREQ=DAILY",
                        "Every week" to "FREQ=WEEKLY",
                        "Every month" to "FREQ=MONTHLY",
                        "Every year" to "FREQ=YEARLY",
                    )
                val rowCount = presets.size + 1
                presets.forEachIndexed { index, (label, rule) ->
                    val selected =
                        if (rule == null) {
                            trimmedRule == null
                        } else {
                            plainPreset && parsed?.freq == recurrenceFrequency(rule)
                        }
                    val summary =
                        when {
                            rule != null ->
                                nextOccurrencesText(
                                    SimpleRecurrence(recurrenceFrequency(rule)),
                                    startDate,
                                    locale,
                                )
                            else -> null
                        }
                    NotificationPickerRow(
                        title = label,
                        selected = selected,
                        shape = groupedRowShape(index, rowCount),
                        onClick = { onSelect(rule) },
                        summary = summary,
                        trailing = { NotificationPickerCheckTrailing(selected) },
                    )
                }
                val customSelected = trimmedRule != null && !plainPreset
                NotificationPickerRow(
                    title = "Custom",
                    selected = customSelected,
                    shape = groupedRowShape(presets.size, rowCount),
                    onClick = { customMode = true },
                    summary = if (customSelected) describeRecurrence(trimmedRule, locale, zone) else null,
                    trailing = { NotificationPickerCheckTrailing(customSelected) },
                )
            } else {
                CustomRecurrenceEditor(
                    parsed = parsed,
                    startDate = startDate,
                    locale = locale,
                    zone = zone,
                    onDismiss = onDismiss,
                    onSelect = onSelect,
                )
            }
        }
        CalendulaVerticalScrollbar(
            adapter = rememberScrollbarAdapter(scrollState),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 2.dp),
        )
    }
}

private fun recurrenceFrequency(rule: String): RecurrenceFreq =
    when (rule) {
        "FREQ=DAILY" -> RecurrenceFreq.Daily
        "FREQ=WEEKLY" -> RecurrenceFreq.Weekly
        "FREQ=MONTHLY" -> RecurrenceFreq.Monthly
        else -> RecurrenceFreq.Yearly
    }

@Composable
private fun CustomRecurrenceEditor(
    parsed: SimpleRecurrence?,
    startDate: LocalDate,
    locale: Locale,
    zone: ZoneId,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    val preferences = LocalCalendulaPreferences.current
    val firstDay = preferences.weekStartDay(locale)
    var freq by remember(parsed) { mutableStateOf(parsed?.freq ?: RecurrenceFreq.Weekly) }
    var intervalText by remember(parsed) { mutableStateOf(parsed?.interval?.toString() ?: "1") }
    var selectedDays by remember(parsed, startDate) {
        mutableStateOf(parsed?.byDays?.takeIf { it.isNotEmpty() } ?: setOf(startDate.dayOfWeek))
    }
    var byWeekday by remember(parsed) { mutableStateOf(parsed?.monthlyWeekday != null) }
    val suggestedWeekday = MonthlyWeekday.suggestedFor(startDate)
    var weekdayPosition by remember(parsed) {
        mutableStateOf(parsed?.monthlyWeekday?.ordinal ?: suggestedWeekday.ordinal)
    }
    var weekdayDay by remember(parsed) {
        mutableStateOf(parsed?.monthlyWeekday?.day ?: suggestedWeekday.day)
    }
    var endMode by remember(parsed) {
        mutableStateOf(
            when (parsed?.end) {
                is RecurrenceEnd.Until -> RecurrenceEndMode.Until
                is RecurrenceEnd.Count -> RecurrenceEndMode.Count
                else -> RecurrenceEndMode.Never
            },
        )
    }
    var untilIso by remember(parsed) {
        mutableStateOf((parsed?.end as? RecurrenceEnd.Until)?.date?.toString())
    }
    var countText by remember(parsed) {
        mutableStateOf(((parsed?.end as? RecurrenceEnd.Count)?.times ?: 10).toString())
    }
    var pickingPosition by remember { mutableStateOf(false) }
    var pickingWeekday by remember { mutableStateOf(false) }
    var pickingUntil by remember { mutableStateOf(false) }

    val interval =
        intervalText.trim().let {
            if (it.isEmpty()) 1 else it.toIntOrNull()?.takeIf { value -> value in 1..999 }
        }
    val count =
        countText.trim().let {
            if (it.isEmpty()) 10 else it.toIntOrNull()?.takeIf { value -> value in 1..999 }
        }
    val untilDate = untilIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val recurrenceEnd =
        when (endMode) {
            RecurrenceEndMode.Never -> RecurrenceEnd.Never
            RecurrenceEndMode.Until -> untilDate?.let(RecurrenceEnd::Until)
            RecurrenceEndMode.Count -> count?.let(RecurrenceEnd::Count)
        }
    val monthlyWeekday =
        if (freq == RecurrenceFreq.Monthly && byWeekday) {
            MonthlyWeekday(weekdayPosition, weekdayDay)
        } else {
            null
        }
    val customResult =
        if (interval != null && recurrenceEnd != null) {
            SimpleRecurrence(
                freq = freq,
                interval = interval,
                end = recurrenceEnd,
                byDays = if (freq == RecurrenceFreq.Weekly) selectedDays else emptySet(),
                monthlyWeekday = monthlyWeekday,
            )
        } else {
            null
        }
    val previewStart = monthlyWeekday?.firstOnOrAfter(startDate) ?: startDate

    Surface(
        shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                customResult?.let { describeRecurrence(it.toRRule(zone), locale, zone) }
                    ?: "Enter a number from 1 to 999",
                style = MaterialTheme.typography.titleMedium,
                color = if (customResult == null) MaterialTheme.colorScheme.error else Ink,
            )
            if (customResult != null) {
                Text(
                    nextOccurrencesText(customResult, previewStart, locale),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedInk,
                )
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Every", style = MaterialTheme.typography.titleMedium, color = Ink)
                OutlinedTextField(
                    value = intervalText,
                    onValueChange = { value ->
                        if (value.length <= 4 && value.all(Char::isDigit)) intervalText = value
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium,
                    placeholder = { Text("1", style = MaterialTheme.typography.titleMedium) },
                    modifier = Modifier.width(92.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val units =
                    listOf(
                        RecurrenceFreq.Daily to "Days",
                        RecurrenceFreq.Weekly to "Weeks",
                        RecurrenceFreq.Monthly to "Months",
                        RecurrenceFreq.Yearly to "Years",
                    )
                units.forEach { (unit, label) ->
                    val selected = freq == unit
                    FilledTonalButton(
                        onClick = { freq = unit },
                        shape = MaterialTheme.shapes.large,
                        colors =
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor =
                                    if (selected) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    },
                                contentColor =
                                    if (selected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        Ink
                                    },
                            ),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(label, maxLines = 1, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }

    if (freq == RecurrenceFreq.Weekly) {
        Surface(
            shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                weekdayOrder(firstDay).forEach { day ->
                    val selected = day in selectedDays
                    FilledTonalButton(
                        onClick = {
                            selectedDays =
                                if (selected) {
                                    selectedDays - day
                                } else {
                                    selectedDays + day
                                }
                        },
                        shape = CircleShape,
                        colors =
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor =
                                    if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    },
                                contentColor =
                                    if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        Ink
                                    },
                            ),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(40.dp),
                    ) {
                        Text(
                            day.getDisplayName(TextStyle.NARROW, locale),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
        }
    }

    if (freq == RecurrenceFreq.Monthly) {
        val ordinalLabel =
            MonthlyWeekday(weekdayPosition, weekdayDay).let { weekday ->
                "On the ${positionName(weekday.ordinal)} " +
                    weekday.day.getDisplayName(TextStyle.FULL, locale)
            }
        NotificationPickerRow(
            title = "On day ${startDate.dayOfMonth}",
            selected = !byWeekday,
            shape = groupedRowShape(0, 2),
            onClick = { byWeekday = false },
            trailing = { NotificationPickerCheckTrailing(!byWeekday) },
        )
        NotificationPickerRow(
            title = ordinalLabel,
            selected = byWeekday,
            shape = groupedRowShape(1, 2),
            onClick = { byWeekday = true },
            trailing = { NotificationPickerCheckTrailing(byWeekday) },
        )
        if (byWeekday) {
            NotificationPickerRow(
                title = "Position",
                selected = false,
                shape = groupedRowShape(0, 2),
                onClick = { pickingPosition = true },
                summary = positionName(weekdayPosition),
                trailing = { NotificationPickerExpandTrailing(false) },
            )
            NotificationPickerRow(
                title = "Weekday",
                selected = false,
                shape = groupedRowShape(1, 2),
                onClick = { pickingWeekday = true },
                summary = weekdayDay.getDisplayName(TextStyle.FULL, locale),
                trailing = { NotificationPickerExpandTrailing(false) },
            )
        }
    }

    Text(
        "Ends",
        style = MaterialTheme.typography.titleMedium,
        color = Ink,
        modifier = Modifier.padding(top = 4.dp),
    )
    NotificationPickerRow(
        title = "Never",
        selected = endMode == RecurrenceEndMode.Never,
        shape = groupedRowShape(0, 3),
        onClick = { endMode = RecurrenceEndMode.Never },
        trailing = { NotificationPickerCheckTrailing(endMode == RecurrenceEndMode.Never) },
    )
    NotificationPickerRow(
        title = "On a date",
        selected = endMode == RecurrenceEndMode.Until,
        shape = groupedRowShape(1, 3),
        onClick = {
            endMode = RecurrenceEndMode.Until
            pickingUntil = true
        },
        summary = untilDate?.let { formatPickerDate(it, locale) } ?: "Choose a date",
        trailing = { NotificationPickerCheckTrailing(endMode == RecurrenceEndMode.Until) },
    )
    NotificationPickerRow(
        title = "After a number of times",
        selected = endMode == RecurrenceEndMode.Count,
        shape = groupedRowShape(2, 3),
        onClick = { endMode = RecurrenceEndMode.Count },
        trailing = { NotificationPickerCheckTrailing(endMode == RecurrenceEndMode.Count) },
    )
    if (endMode == RecurrenceEndMode.Count) {
        Surface(
            shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = countText,
                    onValueChange = { value ->
                        if (value.length <= 4 && value.all(Char::isDigit)) countText = value
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium,
                    placeholder = { Text("10", style = MaterialTheme.typography.titleMedium) },
                    modifier = Modifier.width(92.dp),
                )
                Text("times", style = MaterialTheme.typography.titleMedium, color = Ink)
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onDismiss) { Text("Cancel") }
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = { customResult?.let { onSelect(it.toRRule(zone)) } },
            enabled = customResult != null,
            shape = MaterialTheme.shapes.large,
        ) {
            Text("OK")
        }
    }

    if (pickingPosition) {
        RecurrenceOptionDialog(
            title = "Position",
            options =
                (1..5).map { it to positionName(it) } +
                    (-1 to positionName(-1)),
            selectedIndex = (1..5).indexOf(weekdayPosition).takeIf { it >= 0 } ?: 5,
            onPick = { index ->
                weekdayPosition = if (index == 5) -1 else index + 1
                pickingPosition = false
            },
            onDismiss = { pickingPosition = false },
        )
    }
    if (pickingWeekday) {
        val orderedDays = weekdayOrder(firstDay)
        RecurrenceOptionDialog(
            title = "Weekday",
            options = orderedDays.map { it to it.getDisplayName(TextStyle.FULL, locale) },
            selectedIndex = orderedDays.indexOf(weekdayDay),
            onPick = { index ->
                weekdayDay = orderedDays[index]
                pickingWeekday = false
            },
            onDismiss = { pickingWeekday = false },
        )
    }
    if (pickingUntil) {
        CalendarDatePickerDialog(
            initial = untilDate ?: LocalDate.now(),
            onConfirm = { chosen ->
                untilIso = chosen.toString()
                endMode = RecurrenceEndMode.Until
                pickingUntil = false
            },
            onDismiss = {
                pickingUntil = false
                if (untilIso == null) endMode = RecurrenceEndMode.Never
            },
        )
    }
}

@Composable
private fun RecurrenceOptionDialog(
    title: String,
    options: List<Pair<Any, String>>,
    selectedIndex: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    RegisterOverlayDismiss(true, onDismiss)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                options.forEachIndexed { index, (_, label) ->
                    val selected = index == selectedIndex
                    Surface(
                        onClick = { onPick(index) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color =
                            if (selected) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = selected, onClick = null)
                            Text(
                                label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun weekdayOrder(firstDay: DayOfWeek): List<DayOfWeek> = (0L..6L).map { firstDay.plus(it) }

private fun positionName(ordinal: Int): String =
    when (ordinal) {
        1 -> "first"
        2 -> "second"
        3 -> "third"
        4 -> "fourth"
        5 -> "fifth"
        else -> "last"
    }

private fun formatPickerDate(
    date: LocalDate,
    locale: Locale,
): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(date)
