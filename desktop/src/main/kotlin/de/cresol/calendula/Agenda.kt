package de.cresol.calendula

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale

@Composable
internal fun AgendaSchedule(
    date: LocalDate,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
    onCreateEventOn: (LocalDate) -> Unit = {},
    rangeDays: Int = 29,
    rangeHeading: String = "Showing all upcoming events for",
    rangeLabel: String = "Next 30 days",
    onEditEvent: (String) -> Unit = {},
    onDuplicateEvent: (String) -> Unit = {},
    onDeleteEvent: (String) -> Unit = {},
    canMutateCalendar: (String) -> Boolean = { true },
    canDuplicate: Boolean = true,
    agendaRange: AgendaRange = LocalAgendaRange.current,
    onOpenRangePicker: (() -> Unit)? = null,
) {
    val locale = Locale.getDefault()
    val preferences = LocalCalendulaPreferences.current
    val weekStart = LocalWeekStart.current ?: WeekFields.of(locale).firstDayOfWeek
    val effectiveRangeDays =
        if (onOpenRangePicker != null) {
            (agendaRange.dayCount(date, weekStart) - 1).coerceAtLeast(0)
        } else {
            rangeDays
        }
    val activeRangeLabel =
        if (onOpenRangePicker != null) {
            agendaRange.label()
        } else {
            rangeLabel
        }

    val today = LocalDate.now()
    val now = LocalCalendulaNow.current
    val endDate = date.plusDays(effectiveRangeDays.toLong())
    val rangeStartFormatter = remember(locale) { DateTimeFormatter.ofPattern("MMM d", locale) }
    val rangeEndFormatter = remember(locale) { DateTimeFormatter.ofPattern("MMM d, yyyy", locale) }
    val dayHeaderFormatter = remember(locale) { DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", locale) }
    val use24Hour = LocalUse24HourFormat.current
    val rangeText =
        if (date == endDate) {
            date.format(rangeEndFormatter)
        } else {
            "${date.format(rangeStartFormatter)} – ${endDate.format(rangeEndFormatter)}"
        }

    val eventSnapshot = events.toList()
    val grouped =
        remember(eventSnapshot, date, endDate, preferences.pastEventDisplay, now) {
            buildMap<LocalDate, MutableList<CalendarEntry>> {
                for (event in eventSnapshot) {
                    if (!event.endDate.isBefore(date) && !event.date.isAfter(endDate)) {
                        val firstDay = maxOf(event.date, date)
                        val lastDay = minOf(maxOf(event.endDate, event.date), endDate)
                        var cursor = firstDay
                        while (!cursor.isAfter(lastDay)) {
                            getOrPut(cursor) { mutableListOf() }.add(event)
                            cursor = cursor.plusDays(1)
                        }
                    }
                }
            }.toSortedMap()
                .mapValues { (_, dayEvents) ->
                    dayEvents
                        .filterNot { event ->
                            preferences.pastEventDisplay == PastEventDisplay.HIDE &&
                                event.hasEnded(now)
                        }.sortedWith(
                            compareByDescending<CalendarEntry>(CalendarEntry::isAllDay)
                                .thenBy(CalendarEntry::start)
                                .thenBy(CalendarEntry::title),
                        )
                }.filterValues(List<CalendarEntry>::isNotEmpty)
        }
    val listState = rememberLazyListState()

    Surface(color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            if (grouped.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = CalendulaTokens.GroupedInset),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AgendaRangeHeader(
                        rangeHeading = rangeHeading,
                        rangeText = rangeText,
                        activeRangeLabel = activeRangeLabel,
                        onOpenRangePicker = onOpenRangePicker,
                    )
                    val relativeDay =
                        when (date) {
                            today -> "Today"
                            today.plusDays(1) -> "Tomorrow"
                            today.minusDays(1) -> "Yesterday"
                            else -> null
                        }
                    Text(
                        listOfNotNull(relativeDay, date.format(dayHeaderFormatter)).joinToString(" · "),
                        color = if (date == today) Lavender else MutedInk,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        modifier =
                            Modifier
                                .widthIn(max = 840.dp)
                                .fillMaxWidth()
                                .padding(start = 12.dp, top = 16.dp, bottom = 12.dp),
                    )
                    EmptyScheduleCard(
                        text = if (date == today) "No more events today" else "No events in this range.",
                        onClick = { onCreateEventOn(date) },
                        modifier =
                            Modifier
                                .widthIn(max = 840.dp)
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(horizontal = CalendulaTokens.GroupedInset),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    item(key = "range-header") {
                        AgendaRangeHeader(
                            rangeHeading = rangeHeading,
                            rangeText = rangeText,
                            activeRangeLabel = activeRangeLabel,
                            onOpenRangePicker = onOpenRangePicker,
                        )
                    }
                    grouped.forEach { (day, dayEvents) ->
                        item(key = "day-$day") {
                            Surface(
                                color = MaterialTheme.colorScheme.background,
                                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth().animateItem(),
                            ) {
                                val relativeDay =
                                    when (day) {
                                        today -> "Today"
                                        today.plusDays(1) -> "Tomorrow"
                                        else -> null
                                    }
                                Text(
                                    listOfNotNull(relativeDay, day.format(dayHeaderFormatter)).joinToString(" · "),
                                    color = if (day == today) Lavender else MutedInk,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 16.dp, bottom = 12.dp),
                                )
                            }
                        }
                        itemsIndexed(dayEvents, key = { _, e -> "$day-${e.id}" }) { index, event ->
                            val color =
                                event.colorOverride
                                    ?: calendars.firstOrNull { it.id == event.calendarId }?.color
                                    ?: Lavender
                            val accent =
                                calendarAccentColor(
                                    color,
                                    isDarkPalette,
                                    preferences.harmoniseCalendarColors,
                                )
                            val containerColor by
                                animateColorAsState(
                                    targetValue =
                                        if (event.id == selectedEventId) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                    animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                                    label = "agenda-row-container",
                                )
                            var contextMenuExpanded by remember(day, event.id) { mutableStateOf(false) }
                            var contextMenuOffset by remember(day, event.id) { mutableStateOf(Offset.Zero) }
                            val canEdit = canMutateCalendar(event.calendarId)
                            val summary = agendaTimeSummary(event, day, use24Hour)
                            val pastAndDimmed =
                                preferences.pastEventDisplay == PastEventDisplay.DIM &&
                                    event.hasEnded(now)

                            Box(
                                modifier =
                                    Modifier
                                        .widthIn(max = 840.dp)
                                        .fillMaxWidth()
                                        .alpha(if (pastAndDimmed) 0.5f else 1f)
                                        .animateItem()
                                        .morphEvent(event.id, day),
                            ) {
                                MorphPressSurface(
                                    onClick = { onSelectEvent(event.id) },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = CalendulaTokens.AgendaRowMinHeight)
                                            .onSecondaryClick {
                                                contextMenuOffset = it
                                                contextMenuExpanded = true
                                            },
                                    shape = groupedRowShape(index, dayEvents.size),
                                    containerColor = containerColor,
                                    pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = CalendulaTokens.GroupedInset, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(CalendulaTokens.GroupedInset),
                                    ) {
                                        Box(
                                            Modifier
                                                .width(6.dp)
                                                .height(36.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(accent),
                                        )
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                displayEventTitle(event.title),
                                                style =
                                                    MaterialTheme.typography.bodyLarge.copy(
                                                        fontSize = CalendulaTokens.EventListTitleSize,
                                                    ),
                                                fontWeight = FontWeight.Normal,
                                                color = Ink,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                summary,
                                                style =
                                                    MaterialTheme.typography.bodyMedium.copy(
                                                        fontSize = CalendulaTokens.EventListSubtitleSize,
                                                    ),
                                                color = MutedInk,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                EventContextMenu(
                                    expanded = contextMenuExpanded,
                                    onDismiss = { contextMenuExpanded = false },
                                    canEdit = canEdit,
                                    canDuplicate = canDuplicate,
                                    onView = { onSelectEvent(event.id) },
                                    onEdit = { onEditEvent(event.id) },
                                    onDuplicate = { onDuplicateEvent(event.id) },
                                    onDelete = { onDeleteEvent(event.id) },
                                    anchorOffset = contextMenuOffset,
                                )
                            }
                        }
                    }
                }
                CalendulaVerticalScrollbar(
                    adapter = rememberScrollbarAdapter(listState),
                    modifier =
                        Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(end = 2.dp, top = 4.dp, bottom = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun AgendaRangeHeader(
    rangeHeading: String,
    rangeText: String,
    activeRangeLabel: String,
    onOpenRangePicker: (() -> Unit)?,
) {
    if (!LocalCalendulaPreferences.current.agendaRangeBar) return
    Row(
        modifier =
            Modifier
                .widthIn(max = 840.dp)
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                rangeHeading,
                style = MaterialTheme.typography.labelMedium,
                color = MutedInk,
            )
            Text(
                rangeText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = Ink,
            )
        }
        if (onOpenRangePicker != null) {
            FilledTonalButton(
                onClick = onOpenRangePicker,
                colors =
                    ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MutedInk,
                    ),
            ) {
                Text(
                    activeRangeLabel,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        } else {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    activeRangeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MutedInk,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}

private fun agendaTimeSummary(
    event: CalendarEntry,
    day: LocalDate,
    use24Hour: Boolean,
): String {
    val time =
        when {
            event.isAllDay -> "All day"
            event.endDate.isAfter(event.date) ->
                when (day) {
                    event.date -> "Starts ${formatClockTime(event.start, use24Hour)}"
                    event.endDate -> "Ends ${formatClockTime(event.end, use24Hour)}"
                    else -> "All day"
                }
            else -> "${formatClockTime(event.start, use24Hour)} – ${formatClockTime(event.end, use24Hour)}"
        }
    return listOfNotNull(time, event.location.takeIf(String::isNotBlank)).joinToString(" · ")
}
