package de.cresol.calendula

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal sealed interface AgendaRange {
    data object Day : AgendaRange

    data object ThisWeek : AgendaRange

    data object ThisMonth : AgendaRange

    data object Week : AgendaRange

    data object Month : AgendaRange

    data class Custom(
        val days: Int,
    ) : AgendaRange

    companion object {
        const val MIN_CUSTOM_DAYS = 1
        const val MAX_CUSTOM_DAYS = 365
    }
}

internal fun AgendaRange.dayCount(
    anchor: LocalDate,
    weekStart: DayOfWeek,
): Int =
    when (this) {
        AgendaRange.Day -> 1
        AgendaRange.Week -> 7
        AgendaRange.Month -> 30
        AgendaRange.ThisWeek -> {
            val sinceWeekStart = (anchor.dayOfWeek.value - weekStart.value + 7) % 7
            7 - sinceWeekStart
        }
        AgendaRange.ThisMonth -> anchor.lengthOfMonth() - anchor.dayOfMonth + 1
        is AgendaRange.Custom -> days.coerceIn(AgendaRange.MIN_CUSTOM_DAYS, AgendaRange.MAX_CUSTOM_DAYS)
    }

internal fun AgendaRange.label(): String =
    when (this) {
        AgendaRange.Day -> "Today"
        AgendaRange.ThisWeek -> "This week"
        AgendaRange.ThisMonth -> "This month"
        AgendaRange.Week -> "Next 7 days"
        AgendaRange.Month -> "Next 30 days"
        is AgendaRange.Custom -> if (days == 1) "1 day" else "$days days"
    }

internal fun AgendaRange.storageValue(): String =
    when (this) {
        AgendaRange.Day -> "DAY"
        AgendaRange.ThisWeek -> "THIS_WEEK"
        AgendaRange.ThisMonth -> "THIS_MONTH"
        AgendaRange.Week -> "WEEK"
        AgendaRange.Month -> "MONTH"
        is AgendaRange.Custom -> "CUSTOM:${days.coerceIn(AgendaRange.MIN_CUSTOM_DAYS, AgendaRange.MAX_CUSTOM_DAYS)}"
    }

internal fun parseAgendaRange(
    stored: String?,
    legacyRangeDays: Int? = null,
    default: AgendaRange = AgendaRange.Month,
): AgendaRange {
    when {
        stored == "DAY" -> return AgendaRange.Day
        stored == "THIS_WEEK" -> return AgendaRange.ThisWeek
        stored == "THIS_MONTH" -> return AgendaRange.ThisMonth
        stored == "WEEK" -> return AgendaRange.Week
        stored == "MONTH" -> return AgendaRange.Month
        stored != null && stored.startsWith("CUSTOM:") -> {
            val days = stored.removePrefix("CUSTOM:").toIntOrNull()
            if (days != null) {
                return AgendaRange.Custom(days.coerceIn(AgendaRange.MIN_CUSTOM_DAYS, AgendaRange.MAX_CUSTOM_DAYS))
            }
        }
    }
    if (legacyRangeDays != null) {
        return when (legacyRangeDays) {
            0 -> AgendaRange.Day
            6 -> AgendaRange.Week
            29 -> AgendaRange.Month
            else ->
                AgendaRange.Custom(
                    (legacyRangeDays + 1).coerceIn(AgendaRange.MIN_CUSTOM_DAYS, AgendaRange.MAX_CUSTOM_DAYS),
                )
        }
    }
    return default
}

internal fun agendaRangeSpanSummary(
    range: AgendaRange,
    start: LocalDate,
    end: LocalDate,
    locale: Locale = Locale.getDefault(),
): String {
    val fullFmt = DateTimeFormatter.ofPattern("MMM d, yyyy", locale)
    val sameYearFmt = DateTimeFormatter.ofPattern("MMM d", locale)
    if (range == AgendaRange.Day || start == end) {
        return start.format(fullFmt)
    }
    val startStr = if (start.year == end.year) start.format(sameYearFmt) else start.format(fullFmt)
    return "$startStr – ${end.format(fullFmt)}"
}

@Composable
internal fun AgendaRangePickerScreen(
    title: String = "Agenda range",
    description: String = "Just for now — resets to your saved range when you reopen Calendula Desktop.",
    selected: AgendaRange,
    weekStart: DayOfWeek,
    onSelect: (AgendaRange) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RegisterOverlayDismiss(visible = true, onDismiss = onDismiss)
    val today = remember { LocalDate.now() }
    val locale = Locale.getDefault()
    val calendarAligned = listOf(AgendaRange.Day, AgendaRange.ThisWeek, AgendaRange.ThisMonth)
    val rolling = listOf(AgendaRange.Week, AgendaRange.Month)
    val customSelected = selected is AgendaRange.Custom

    var customExpanded by remember { mutableStateOf(customSelected) }
    var amountText by remember {
        mutableStateOf((selected as? AgendaRange.Custom)?.days?.toString() ?: "30")
    }

    fun summaryFor(option: AgendaRange): String {
        val count = option.dayCount(today, weekStart)
        val end = today.plusDays((count - 1).toLong())
        return agendaRangeSpanSummary(option, today, end, locale)
    }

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
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedInk,
                            modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                        )

                        calendarAligned.forEachIndexed { index, option ->
                            AgendaRangeOptionRow(
                                title = option.label(),
                                summary = summaryFor(option),
                                selected = option == selected,
                                shape = groupedRowShape(index, calendarAligned.size),
                                onClick = {
                                    onSelect(option)
                                    onDismiss()
                                },
                            )
                        }

                        Spacer(Modifier.height(8.dp))

                        val rollingTotalRows = rolling.size + 1 + if (customExpanded) 1 else 0
                        rolling.forEachIndexed { index, option ->
                            AgendaRangeOptionRow(
                                title = option.label(),
                                summary = summaryFor(option),
                                selected = option == selected,
                                shape = groupedRowShape(index, rollingTotalRows),
                                onClick = {
                                    onSelect(option)
                                    onDismiss()
                                },
                            )
                        }

                        val customRowShape = groupedRowShape(rolling.size, rollingTotalRows)
                        AgendaRangeOptionRow(
                            title = if (customSelected) "Custom (${selected.label()})" else "Custom…",
                            summary = if (customSelected) summaryFor(selected) else null,
                            selected = customSelected,
                            shape = customRowShape,
                            onClick = { customExpanded = !customExpanded },
                        )

                        AnimatedVisibility(
                            visible = customExpanded,
                            enter = rememberExpandEnter(),
                            exit = rememberCollapseExit(),
                        ) {
                            val parsedDays =
                                amountText
                                    .trim()
                                    .toIntOrNull()
                                    ?.takeIf { it in AgendaRange.MIN_CUSTOM_DAYS..AgendaRange.MAX_CUSTOM_DAYS }
                            Surface(
                                shape = groupedRowShape(rollingTotalRows - 1, rollingTotalRows),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    OutlinedTextField(
                                        value = amountText,
                                        onValueChange = { raw ->
                                            amountText = raw.filter(Char::isDigit).take(3)
                                        },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.titleMedium,
                                        placeholder = { Text("30", style = MaterialTheme.typography.titleMedium) },
                                        modifier = Modifier.width(88.dp),
                                    )
                                    Text(
                                        if (parsedDays == 1) "Day" else "Days",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = Ink,
                                    )
                                    Spacer(Modifier.weight(1f))
                                    FilledTonalButton(
                                        onClick = {
                                            parsedDays?.let { days ->
                                                onSelect(AgendaRange.Custom(days))
                                                onDismiss()
                                            }
                                        },
                                        enabled = parsedDays != null,
                                        shape = MaterialTheme.shapes.large,
                                        colors =
                                            ButtonDefaults.filledTonalButtonColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                contentColor = Ink,
                                            ),
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                                    ) {
                                        Text("Set")
                                    }
                                }
                            }
                        }
                    }
                }
                CalendulaVerticalScrollbar(
                    adapter = rememberScrollbarAdapter(scrollState),
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun AgendaRangeOptionRow(
    title: String,
    summary: String?,
    selected: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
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
                    .heightIn(min = CalendulaTokens.AgendaRowMinHeight)
                    .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (selected) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
