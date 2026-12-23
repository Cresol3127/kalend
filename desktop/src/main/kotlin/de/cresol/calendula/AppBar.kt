package de.cresol.calendula

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** True when the range currently shown does not contain today. */
internal fun isAwayFromToday(
    selectedView: CalendarView,
    selectedDate: LocalDate,
    today: LocalDate,
    weekStart: DayOfWeek?,
    multiDayViewDays: Int,
    locale: Locale,
): Boolean =
    when (selectedView) {
        CalendarView.DAY -> selectedDate != today
        CalendarView.WEEK -> {
            val weekRange = weekDates(selectedDate, weekStart, locale)
            today !in weekRange.first()..weekRange.last()
        }
        CalendarView.MULTI_DAY ->
            today !in selectedDate..selectedDate.plusDays((multiDayViewDays - 1).toLong())
        CalendarView.MONTH -> {
            // The month grid can spill into the neighbouring months, so today
            // counts as visible when any rendered cell holds it.
            val month = YearMonth.from(selectedDate)
            val first = month.atDay(1)
            val week = weekDates(first, weekStart, locale)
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
    val locale = LocalFormatLocale.current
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
        Box(Modifier.fillMaxWidth()) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .padding(start = 4.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onOpenNavigation) {
                    Icon(Icons.Default.Menu, contentDescription = "Open menu")
                }
                BoxWithConstraints(Modifier.weight(1f)) {
                    val style = MaterialTheme.typography.titleLarge
                    val measurer = rememberTextMeasurer()
                    val title = titleFor(selectedView, selectedDate, locale)
                    val shortened =
                        measurer.measure(title, style).size.width >
                            constraints.maxWidth - with(androidx.compose.ui.platform.LocalDensity.current) { 48.dp.roundToPx() }
                    Row(
                        modifier =
                            Modifier
                                .heightIn(min = 48.dp)
                                .clip(MaterialTheme.shapes.large)
                                .clickable(enabled = selectedView != CalendarView.AGENDA) {
                                    showDatePicker = true
                                }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnimatedContent(
                            targetState = if (shortened) titleFor(selectedView, selectedDate, locale, abbreviated = true) else title,
                            transitionSpec = {
                                (fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec))
                                    .using(SizeTransform(clip = false))
                            },
                            contentAlignment = Alignment.CenterStart,
                            label = "topbar-title",
                            modifier = Modifier.weight(1f, fill = false),
                        ) { shown ->
                            Text(
                                shown,
                                style = style,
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
                }
                if (preferences.toolbarToday) {
                    IconButton(onClick = { onSelectDate(LocalDate.now()) }) {
                        Icon(Icons.Default.Today, contentDescription = "Today", tint = MutedInk)
                    }
                }
                IconButton(onClick = onSearch) {
                    Icon(Icons.Default.Search, contentDescription = "Search", tint = MutedInk)
                }
                FilledTonalButton(
                    onClick = { onViewSelected(nextView) },
                    shape = MaterialTheme.shapes.large,
                ) {
                    AnimatedContent(
                        targetState = selectedView.label(preferences.multiDayViewDays),
                        transitionSpec = {
                            (fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec))
                                .using(SizeTransform(clip = false))
                        },
                        label = "view-pill",
                    ) { label ->
                        Text(label)
                    }
                }
            }
        }
    }
    if (showDatePicker) {
        CalendarDatePickerDialog(
            initial = if (selectedView == CalendarView.MONTH) selectedDate.withDayOfMonth(1) else selectedDate,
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
    locale: Locale,
    abbreviated: Boolean = false,
): String {
    val includeYear = date.year != LocalDate.now().year
    return when (view) {
        CalendarView.DAY ->
            when {
                abbreviated && includeYear -> formatMonthDayYear(date, locale)
                abbreviated -> formatMonthDay(date, locale)
                includeYear -> formatWeekdayMonthDayYear(date, locale)
                else -> formatWeekdayMonthDay(date, locale)
            }

        CalendarView.AGENDA -> "Agenda"
        CalendarView.WEEK,
        CalendarView.MULTI_DAY,
        CalendarView.MONTH,
        ->
            if (includeYear) {
                formatMonthYear(date, locale, abbreviated)
            } else {
                formatMonthName(YearMonth.from(date), locale, abbreviated)
            }
    }
}

/**
 * Full-screen search, matching the Android search screen: a back arrow, an
 * always-focused field, and grouped result rows.
 */
internal fun List<CalendarEntry>.searchBySeries() =
    sortedWith(compareBy(CalendarEntry::date, CalendarEntry::start))
        .distinctBy { it.calendarId to it.id.substringBefore("|occ:") }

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
    val locale = LocalFormatLocale.current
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
                    }.searchBySeries()
            }
        }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = Ink),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { field ->
                        Box {
                            if (query.isEmpty()) {
                                Text(
                                    "Search events",
                                    color = Ink.copy(alpha = 0.38f),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            field()
                        }
                    },
                )
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear", tint = MutedInk)
                    }
                }
            }
            if (results.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (query.isBlank()) "Search your events by title, location or notes." else "No events found",
                        style = MaterialTheme.typography.bodyMedium,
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
                        contentPadding = PaddingValues(horizontal = CalendulaTokens.GroupedInset, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        results.groupBy { YearMonth.from(it.date) }.forEach { (month, entries) ->
                            item(key = "month-$month") {
                                Text(
                                    formatMonthYear(month, locale),
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, top = 16.dp, bottom = 6.dp),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MutedInk,
                                )
                            }
                            itemsIndexed(entries, key = { _, it -> it.id }) { index, event ->
                                SearchResultRow(
                                    event = event,
                                    query = query.trim(),
                                    calendar = calendarSnapshot.firstOrNull { it.id == event.calendarId },
                                    onClick = { onSelectEvent(event.id) },
                                    shape = groupedRowShape(index, entries.size),
                                    modifier = Modifier.animateItem(),
                                )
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
}

@Composable
private fun SearchResultRow(
    event: CalendarEntry,
    query: String,
    calendar: CalendarItem?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
) {
    val use24Hour = LocalUse24HourFormat.current
    val locale = LocalFormatLocale.current
    val accent =
        calendarAccentColor(
            event.colorOverride ?: calendar?.color ?: Lavender,
            isDarkPalette,
            LocalCalendulaPreferences.current.harmoniseCalendarColors,
        )
    val match = SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)

    fun highlight(text: String) =
        buildAnnotatedString {
            append(text)
            if (query.isNotEmpty()) {
                var index = text.indexOf(query, ignoreCase = true)
                while (index >= 0) {
                    addStyle(match, index, index + query.length)
                    index = text.indexOf(query, index + query.length, ignoreCase = true)
                }
            }
        }
    MorphPressSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(
            modifier =
                Modifier
                    .heightIn(
                        min = CalendulaTokens.AgendaRowMinHeight,
                    ).padding(horizontal = CalendulaTokens.GroupedInset, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CalendulaTokens.GroupedInset),
        ) {
            Box(Modifier.width(6.dp).height(36.dp).background(accent, RoundedCornerShape(3.dp)))
            Column(Modifier.weight(1f)) {
                Text(
                    highlight(displayEventTitle(event.title)),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    highlight(searchSubtitle(event, use24Hour, locale)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (event.description.contains(query, ignoreCase = true)) {
                    Text(
                        highlight(event.description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun searchSubtitle(
    event: CalendarEntry,
    use24Hour: Boolean,
    locale: Locale,
): String {
    val date = formatMonthDayYear(event.date, locale)
    val time =
        if (event.isAllDay) {
            "All day"
        } else {
            formatClockTime(event.start, use24Hour, locale)
        }
    return "$date · $time" +
        event.location
            .takeIf(String::isNotBlank)
            ?.let { " · $it" }
            .orEmpty()
}
