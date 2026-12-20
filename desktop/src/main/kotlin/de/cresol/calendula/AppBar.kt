package de.cresol.calendula

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** True when the range currently shown does not contain today. */
internal fun isAwayFromToday(
    selectedView: CalendarView,
    selectedDate: LocalDate,
    today: LocalDate,
    weekStart: DayOfWeek?,
    multiDayViewDays: Int,
): Boolean =
    when (selectedView) {
        CalendarView.DAY -> selectedDate != today
        CalendarView.WEEK -> {
            val weekRange = weekDates(selectedDate, weekStart)
            today !in weekRange.first()..weekRange.last()
        }
        CalendarView.MULTI_DAY ->
            today !in selectedDate..selectedDate.plusDays((multiDayViewDays - 1).toLong())
        CalendarView.MONTH -> {
            // The month grid can spill into the neighbouring months, so today
            // counts as visible when any rendered cell holds it.
            val month = YearMonth.from(selectedDate)
            val first = month.atDay(1)
            val week = weekDates(first, weekStart)
            val gridStart = week.first()
            val weekCount = (week.indexOf(first) + month.lengthOfMonth() + 6) / 7
            today !in gridStart..gridStart.plusDays((weekCount * 7 - 1).toLong())
        }
        CalendarView.AGENDA -> selectedDate != today
    }

/**
 * The Android app's flat top bar: hamburger, a title that opens a date picker,
 * search, and the tonal view pill. Today and creation live on the FABs instead.
 */
@Composable
internal fun TopBar(
    selectedDate: LocalDate,
    selectedView: CalendarView,
    onOpenNavigation: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onViewSelected: (CalendarView) -> Unit,
    onSearch: () -> Unit,
) {
    var showDatePicker by remember { mutableStateOf(false) }
    val preferences = LocalCalendulaPreferences.current
    val quickSwitchViews =
        listOf(
            CalendarView.MONTH,
            CalendarView.WEEK,
            CalendarView.MULTI_DAY,
            CalendarView.DAY,
            CalendarView.AGENDA,
        )
    val nextView = quickSwitchViews[(quickSwitchViews.indexOf(selectedView) + 1) % quickSwitchViews.size]
    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()

    Surface(color = MaterialTheme.colorScheme.surface) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val narrow = maxWidth < 720.dp
            val compact = maxWidth < 520.dp
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .padding(horizontal = if (compact) 8.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onOpenNavigation) {
                    Icon(Icons.Default.Menu, contentDescription = "Open navigation")
                }
                Row(
                    modifier =
                        Modifier
                            .clip(MaterialTheme.shapes.large)
                            .clickable(enabled = selectedView != CalendarView.AGENDA) {
                                showDatePicker = true
                            }.padding(horizontal = if (compact) 6.dp else 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedContent(
                        targetState = titleFor(selectedView, selectedDate),
                        transitionSpec = {
                            (fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec))
                                .using(SizeTransform(clip = false))
                        },
                        contentAlignment = Alignment.CenterStart,
                        label = "topbar-title",
                        modifier = Modifier.weight(1f, fill = false),
                    ) { title ->
                        Text(
                            title,
                            style =
                                if (compact) {
                                    MaterialTheme.typography.titleMedium
                                } else {
                                    MaterialTheme.typography.titleLarge
                                },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    AnimatedVisibility(
                        visible = selectedView != CalendarView.AGENDA,
                        enter = fadeIn(effectsSpec) + expandHorizontally(spatialSpec),
                        exit = fadeOut(effectsSpec) + shrinkHorizontally(spatialSpec),
                    ) {
                        Icon(
                            Icons.Default.ArrowDropDown,
                            contentDescription = null,
                            tint = MutedInk,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onSearch) {
                    Icon(Icons.Default.Search, contentDescription = "Search events")
                }
                FilledTonalButton(
                    onClick = { onViewSelected(nextView) },
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.heightIn(min = 44.dp),
                    contentPadding =
                        PaddingValues(
                            horizontal =
                                when {
                                    compact -> 20.dp
                                    narrow -> 24.dp
                                    else -> 30.dp
                                },
                            vertical = 8.dp,
                        ),
                ) {
                    AnimatedContent(
                        targetState = selectedView.label(preferences.multiDayViewDays),
                        transitionSpec = {
                            (fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec))
                                .using(SizeTransform(clip = false))
                        },
                        label = "view-pill",
                    ) { label ->
                        Text(
                            label,
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp),
                        )
                    }
                }
            }
        }
    }
    if (showDatePicker) {
        CalendarDatePickerDialog(
            initial = selectedDate,
            onConfirm = { picked ->
                onSelectDate(picked)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }
}

private fun titleFor(
    view: CalendarView,
    date: LocalDate,
): String {
    val includeYear = date.year != LocalDate.now().year
    val locale = Locale.getDefault()
    return when (view) {
        CalendarView.DAY -> {
            val pattern = if (includeYear) "EEEE, d MMMM yyyy" else "EEEE, d MMMM"
            date.format(DateTimeFormatter.ofPattern(pattern, locale))
        }

        CalendarView.AGENDA -> "Agenda"
        CalendarView.WEEK,
        CalendarView.MULTI_DAY,
        CalendarView.MONTH,
        -> date.format(DateTimeFormatter.ofPattern("MMMM", locale))
    }
}

/**
 * Full-screen search, matching the Android search screen: a back arrow, an
 * always-focused field, and grouped result rows.
 */
@Composable
internal fun SearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    onSelectEvent: (String) -> Unit,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val eventSnapshot = events.toList()
    val calendarSnapshot = calendars.toList()
    val results =
        remember(eventSnapshot, calendarSnapshot, query) {
            if (query.isBlank()) {
                emptyList()
            } else {
                val needle = query.trim()
                eventSnapshot
                    .filter { entry ->
                        val visible = calendarSnapshot.firstOrNull { it.id == entry.calendarId }?.visible != false
                        visible &&
                            (
                                entry.title.contains(needle, ignoreCase = true) ||
                                    entry.location.contains(needle, ignoreCase = true) ||
                                    entry.description.contains(needle, ignoreCase = true)
                            )
                    }.sortedWith(compareBy(CalendarEntry::date, CalendarEntry::start))
            }
        }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                TextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                    singleLine = true,
                    placeholder = { Text("Search events") },
                    leadingIcon = {
                        Icon(Icons.Default.Search, null, modifier = Modifier.size(20.dp))
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    shape = RoundedCornerShape(28.dp),
                    colors =
                        TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                        ),
                )
            }
            if (results.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (query.isBlank()) "Search your calendar" else "No events found",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MutedInk,
                    )
                }
            } else {
                val listState = rememberLazyListState()
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        itemsIndexed(results, key = { _, it -> it.id }) { index, event ->
                            SearchResultRow(
                                event = event,
                                calendar = calendarSnapshot.firstOrNull { it.id == event.calendarId },
                                onClick = { onSelectEvent(event.id) },
                                shape = groupedRowShape(index, results.size),
                                modifier = Modifier.widthIn(max = 840.dp).animateItem(),
                            )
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
}

@Composable
private fun SearchResultRow(
    event: CalendarEntry,
    calendar: CalendarItem?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
) {
    val use24Hour = LocalUse24HourFormat.current
    MorphPressSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CalendarColorChip(
                color = calendar?.color ?: Lavender,
                size = 40.dp,
                glyphSize = 22.dp,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    displayEventTitle(event.title),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    searchSubtitle(event, use24Hour),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun searchSubtitle(
    event: CalendarEntry,
    use24Hour: Boolean,
): String {
    val date = event.date.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()))
    val time =
        if (event.isAllDay) {
            "All day"
        } else {
            formatClockRange(event.start, event.end, use24Hour)
        }
    return "$date · $time" +
        event.location
            .takeIf(String::isNotBlank)
            ?.let { " · $it" }
            .orEmpty()
}
