package de.cresol.calendula

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.awt.Cursor
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

internal const val MONTH_MIN_PILL_TEXT_FIT_RATIO = 0.35f
private val MonthPanelHandleThickness = 24.dp
private val MonthNarrowHandleHeight = 24.dp
private val SplitWeekHeight = 48.dp
private val MonthCellGap = 4.dp
private val MonthHeaderHeight = 24.dp
private const val SPLIT_DOT_COUNT = 3
private val monthOrder =
    compareByDescending<CalendarEntry> { it.endDate.toEpochDay() - it.date.toEpochDay() }
        .thenBy { it.date }
        .thenBy { !it.isAllDay }
        .thenBy { it.start }
        .thenBy { it.title }
private val MonthDayPanelMinHeight = 240.dp
private val MonthDayPanelMinWidth = 320.dp
private const val PORTRAIT_DAY_PANEL_HEIGHT_FRACTION = 0.45f

internal fun continuousMonthRange(
    date: LocalDate,
    radius: Int,
): List<YearMonth> {
    val center = YearMonth.from(date)
    return (-radius..radius).map { center.plusMonths(it.toLong()) }
}

internal fun monthBlockDates(
    month: YearMonth,
    weekStart: DayOfWeek?,
    locale: Locale,
): List<List<LocalDate>> {
    val first = month.atDay(1)
    val firstWeek = weekDates(first, weekStart, locale)
    val leading = firstWeek.indexOf(first)
    val weekCount = (leading + month.lengthOfMonth() + 6) / 7
    val start = firstWeek.first()
    return List(weekCount) { week -> List(7) { col -> start.plusDays((week * 7 + col).toLong()) } }
}

internal fun denseWeekStarts(
    date: LocalDate,
    weekStart: DayOfWeek?,
    locale: Locale,
    radiusMonths: Int,
): List<LocalDate> {
    val center = YearMonth.from(date)
    val first = center.minusMonths(radiusMonths.toLong()).atDay(1)
    val last = center.plusMonths(radiusMonths.toLong()).atEndOfMonth()
    val firstWeek = weekDates(first, weekStart, locale).first()
    val lastWeek = weekDates(last, weekStart, locale).first()
    return generateSequence(firstWeek) { it.plusDays(7) }.takeWhile { !it.isAfter(lastWeek) }.toList()
}

private const val CONTINUOUS_RADIUS_MONTHS = 12
private val MonthBlockRowHeight = 112.dp
private val MonthBlockGap = 20.dp

internal val MonthHorizontalPadding = 8.dp

internal enum class MonthPanelPlacement { RIGHT, BELOW, HIDDEN }

internal fun monthPanelPlacement(
    availableWidth: Dp,
    heightBelowGrid: Dp,
): MonthPanelPlacement =
    when {
        availableWidth >= 1120.dp -> MonthPanelPlacement.RIGHT
        availableWidth >= MonthDayPanelMinWidth && heightBelowGrid >= MonthDayPanelMinHeight -> MonthPanelPlacement.BELOW
        else -> MonthPanelPlacement.HIDDEN
    }

internal fun rightMonthDayPanelWidth(
    availableWidth: Dp,
    preferredWidthDp: Float,
): Dp {
    val responsiveWidth = availableWidth * 0.27f
    val base = maxOf(preferredWidthDp.dp, responsiveWidth)
    val maxAllowed = (availableWidth - 740.dp).coerceAtLeast(340.dp)
    return base.coerceIn(340.dp, minOf(480.dp, maxAllowed))
}

internal fun portraitMonthDayPanelHeight(
    availableHeight: Dp,
    gridHeight: Dp,
    handleHeight: Dp,
    minPanelHeight: Dp,
): Dp {
    val maxHeight = (availableHeight - handleHeight - gridHeight).coerceAtLeast(0.dp)
    if (maxHeight < minPanelHeight) return maxHeight
    val targetHeight = availableHeight * PORTRAIT_DAY_PANEL_HEIGHT_FRACTION
    return targetHeight.coerceIn(minPanelHeight, maxHeight)
}

internal fun shouldCollapseMonthPillsToDots(
    pillTextWidthPx: Float,
    fullTextWidthsPx: List<Float>,
    cellHeightPx: Float,
    minCellHeightForPillsPx: Float,
): Boolean {
    if (cellHeightPx < minCellHeightForPillsPx || pillTextWidthPx <= 0f) {
        return true
    }
    val nonEmptyWidths = fullTextWidthsPx.filter { it > 0f }
    if (nonEmptyWidths.isEmpty()) {
        return pillTextWidthPx < 36f
    }
    val failingCount =
        nonEmptyWidths.count { fullWidth ->
            (pillTextWidthPx / fullWidth) < MONTH_MIN_PILL_TEXT_FIT_RATIO
        }
    return failingCount * 2 >= nonEmptyWidths.size
}

@Composable
internal fun MonthSchedule(
    date: LocalDate,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onOpenDay: (LocalDate) -> Unit = {},
    onEditEvent: (String) -> Unit = {},
    onDuplicateEvent: (String) -> Unit = {},
    onDeleteEvent: (String) -> Unit = {},
    onCreateEventOn: (LocalDate) -> Unit = {},
    canMutateCalendar: (String) -> Boolean = { true },
    canDuplicate: Boolean = true,
    panelWidthDp: Float = 320f,
    initialPopupDay: LocalDate? = null,
    onPageBy: (Int) -> Unit = {},
) {
    val preferences = LocalCalendulaPreferences.current
    val locale = LocalFormatLocale.current
    val month = YearMonth.from(date)
    val first = month.atDay(1)
    val firstWeek = weekDates(first, LocalWeekStart.current, locale)
    val start = firstWeek.first()
    val leading = firstWeek.indexOf(first)
    val weekDays = firstWeek.map(LocalDate::getDayOfWeek)
    val weekCount = (leading + month.lengthOfMonth() + 6) / 7
    val gridEnd = start.plusDays((weekCount * 7 - 1).toLong())

    var gridShowsDotsOnly by remember { mutableStateOf(false) }
    var popupDay by remember(month) { mutableStateOf(initialPopupDay) }
    val today = LocalDate.now()
    // Clicking a date filters the panel down to that day; the chip clears it.
    // The month opens with today already picked so the tile is outlined and the
    // panel lists today's events. Navigating to another month drops a filter
    // that no longer belongs here.
    var dayFilter by remember { mutableStateOf<LocalDate?>(today) }
    var panelCollapsed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(month) {
        val filtered = dayFilter
        if (filtered != null && YearMonth.from(filtered) != month) {
            dayFilter = null
        }
    }

    val monthAgendaDays =
        remember(events, month, today) {
            val monthStart = month.atDay(1)
            val monthEnd = month.atEndOfMonth()
            val days = mutableListOf<Pair<LocalDate, List<CalendarEntry>>>()
            var cursor = monthStart
            while (!cursor.isAfter(monthEnd)) {
                val dayEvents =
                    events
                        .filter { it.covers(cursor) }
                        .sortedWith(monthOrder)
                // Every day with events, plus today so its empty state is visible.
                if (dayEvents.isNotEmpty() || cursor == today) {
                    days += cursor to dayEvents
                }
                cursor = cursor.plusDays(1)
            }
            if (days.isEmpty()) {
                days += monthStart to emptyList()
            }
            days
        }
    val monthSampleTitles =
        remember(events, start, gridEnd) {
            events
                .asSequence()
                .filter { !it.endDate.isBefore(start) && !it.date.isAfter(gridEnd) }
                .map(CalendarEntry::title)
                .filter(String::isNotBlank)
                .distinct()
                .take(32)
                .toList()
        }

    val panelSizeSpec = rememberCalendarSizeSpec()
    val panelSlideSpec = rememberCalendarSlideSpec()
    val panelFadeSpec = rememberCalendarFadeSpec()
    Surface(color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val gridHeight = MonthHeaderHeight + (SplitWeekHeight + CalendulaTokens.GroupedGap) * weekCount + 2.dp
            val narrowPanelHeight =
                portraitMonthDayPanelHeight(
                    availableHeight = maxHeight,
                    gridHeight = gridHeight,
                    handleHeight = MonthNarrowHandleHeight,
                    minPanelHeight = MonthDayPanelMinHeight,
                )
            val placement = monthPanelPlacement(maxWidth, narrowPanelHeight)
            val panelHasRoom = placement != MonthPanelPlacement.HIDDEN
            val panelExpanded = !panelCollapsed && panelHasRoom
            if (preferences.monthViewStyle == MonthViewStyle.PAGES) {
                MonthGridPane(
                    month = month,
                    start = start,
                    weekDays = weekDays,
                    weekCount = weekCount,
                    selectedDay = date,
                    events = events,
                    sampleTitles = monthSampleTitles,
                    calendars = calendars,
                    selectedEventId = selectedEventId,
                    onSelectEvent = onSelectEvent,
                    onSelectDate = onSelectDate,
                    onEditEvent = onEditEvent,
                    onDuplicateEvent = onDuplicateEvent,
                    onDeleteEvent = onDeleteEvent,
                    onCreateEventOn = onCreateEventOn,
                    canMutateCalendar = canMutateCalendar,
                    canDuplicate = canDuplicate,
                    onDotsOnlyChange = { gridShowsDotsOnly = it },
                    showWeekNumbers = preferences.showWeekNumbers,
                    showStartTimes = preferences.showMonthStartTimes,
                    modifier = Modifier.fillMaxSize().gridPaging(onPageBy = onPageBy, allowVerticalScroll = true),
                )
            } else if (preferences.monthViewStyle == MonthViewStyle.CONTINUOUS) {
                ContinuousMonthPane(
                    date = date,
                    today = today,
                    weekStart = LocalWeekStart.current,
                    events = events,
                    calendars = calendars,
                    selectedEventId = selectedEventId,
                    onSelectEvent = onSelectEvent,
                    onSelectDate = onSelectDate,
                    onEditEvent = onEditEvent,
                    onDuplicateEvent = onDuplicateEvent,
                    onDeleteEvent = onDeleteEvent,
                    onCreateEventOn = onCreateEventOn,
                    canMutateCalendar = canMutateCalendar,
                    canDuplicate = canDuplicate,
                    showWeekNumbers = preferences.showWeekNumbers,
                    showStartTimes = preferences.showMonthStartTimes,
                    modifier = Modifier.fillMaxSize().gridPaging(onPageBy = onPageBy, allowVerticalScroll = false),
                )
            } else if (preferences.monthViewStyle == MonthViewStyle.DENSE) {
                DenseMonthPane(
                    date = date,
                    today = today,
                    weekStart = LocalWeekStart.current,
                    events = events,
                    calendars = calendars,
                    selectedEventId = selectedEventId,
                    onSelectEvent = onSelectEvent,
                    onSelectDate = onSelectDate,
                    onEditEvent = onEditEvent,
                    onDuplicateEvent = onDuplicateEvent,
                    onDeleteEvent = onDeleteEvent,
                    onCreateEventOn = onCreateEventOn,
                    canMutateCalendar = canMutateCalendar,
                    canDuplicate = canDuplicate,
                    showWeekNumbers = preferences.showWeekNumbers,
                    showStartTimes = preferences.showMonthStartTimes,
                    modifier = Modifier.fillMaxSize().gridPaging(onPageBy = onPageBy, allowVerticalScroll = false),
                )
            } else if (preferences.monthViewStyle == MonthViewStyle.POPUP) {
                Box(Modifier.fillMaxSize()) {
                    MonthGridPane(
                        month = month,
                        start = start,
                        weekDays = weekDays,
                        weekCount = weekCount,
                        selectedDay = popupDay ?: date,
                        events = events,
                        sampleTitles = monthSampleTitles,
                        calendars = calendars,
                        selectedEventId = selectedEventId,
                        onSelectEvent = onSelectEvent,
                        onSelectDate = { day ->
                            popupDay = day
                            onSelectDate(day)
                        },
                        onEditEvent = onEditEvent,
                        onDuplicateEvent = onDuplicateEvent,
                        onDeleteEvent = onDeleteEvent,
                        onCreateEventOn = onCreateEventOn,
                        canMutateCalendar = canMutateCalendar,
                        canDuplicate = canDuplicate,
                        onDotsOnlyChange = { gridShowsDotsOnly = it },
                        showWeekNumbers = preferences.showWeekNumbers,
                        showStartTimes = preferences.showMonthStartTimes,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .gridPaging(onPageBy = onPageBy, allowVerticalScroll = popupDay == null),
                    )
                    val shownDay = popupDay
                    if (shownDay != null) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { popupDay = null },
                        )
                        MonthDayPopup(
                            day = shownDay,
                            today = today,
                            events = events.filter { it.covers(shownDay) }.sortedWith(monthOrder),
                            calendars = calendars,
                            selectedEventId = selectedEventId,
                            canMutateCalendar = canMutateCalendar,
                            canDuplicate = canDuplicate,
                            onSelectEvent = {
                                popupDay = null
                                onSelectEvent(it)
                            },
                            onEditEvent = {
                                popupDay = null
                                onEditEvent(it)
                            },
                            onDuplicateEvent = {
                                popupDay = null
                                onDuplicateEvent(it)
                            },
                            onDeleteEvent = {
                                popupDay = null
                                onDeleteEvent(it)
                            },
                            onCreateEvent = {
                                popupDay = null
                                onCreateEventOn(shownDay)
                            },
                            onDismiss = { popupDay = null },
                            modifier =
                                Modifier
                                    .align(Alignment.Center)
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp)
                                    .widthIn(max = 420.dp),
                        )
                    }
                }
            } else if (placement == MonthPanelPlacement.RIGHT) {
                val resolvedPanelWidth = rightMonthDayPanelWidth(maxWidth, panelWidthDp)
                Row(Modifier.fillMaxSize()) {
                    MonthGridPane(
                        month = month,
                        start = start,
                        weekDays = weekDays,
                        weekCount = weekCount,
                        selectedDay = if (panelExpanded) dayFilter else null,
                        events = events,
                        sampleTitles = monthSampleTitles,
                        calendars = calendars,
                        selectedEventId = selectedEventId,
                        onSelectEvent = onSelectEvent,
                        onSelectDate = { day ->
                            // Tapping the filtered day again closes the chip.
                            dayFilter = if (dayFilter == day) null else day
                            onSelectDate(day)
                        },
                        onEditEvent = onEditEvent,
                        onDuplicateEvent = onDuplicateEvent,
                        onDeleteEvent = onDeleteEvent,
                        onCreateEventOn = onCreateEventOn,
                        canMutateCalendar = canMutateCalendar,
                        canDuplicate = canDuplicate,
                        onDotsOnlyChange = { gridShowsDotsOnly = it },
                        showWeekNumbers = preferences.showWeekNumbers,
                        showStartTimes = preferences.showMonthStartTimes,
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .gridPaging(onPageBy = onPageBy, allowVerticalScroll = true),
                    )
                    MonthPanelCollapseHandle(
                        expanded = panelExpanded,
                        horizontal = true,
                        onToggle = { panelCollapsed = !panelCollapsed },
                    )
                    AnimatedVisibility(
                        visible = panelExpanded,
                        enter =
                            expandHorizontally(
                                animationSpec = panelSizeSpec,
                                expandFrom = Alignment.End,
                            ) +
                                slideInHorizontally(animationSpec = panelSlideSpec) { it / 3 } +
                                fadeIn(animationSpec = panelFadeSpec),
                        exit =
                            shrinkHorizontally(
                                animationSpec = panelSizeSpec,
                                shrinkTowards = Alignment.End,
                            ) +
                                slideOutHorizontally(animationSpec = panelSlideSpec) { it / 3 } +
                                fadeOut(animationSpec = panelFadeSpec),
                    ) {
                        Box(Modifier.width(resolvedPanelWidth).fillMaxHeight()) {
                            MonthDayPanel(
                                date = date,
                                today = today,
                                monthAgendaDays = monthAgendaDays,
                                filterDay = dayFilter,
                                onClearDayFilter = { dayFilter = null },
                                onOpenDay = onOpenDay,
                                onCreateEventOn = onCreateEventOn,
                                calendars = calendars,
                                selectedEventId = selectedEventId,
                                panelOwnsEventMorph = gridShowsDotsOnly,
                                onSelectEvent = onSelectEvent,
                                onEditEvent = onEditEvent,
                                onDuplicateEvent = onDuplicateEvent,
                                onDeleteEvent = onDeleteEvent,
                                canMutateCalendar = canMutateCalendar,
                                canDuplicate = canDuplicate,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    MonthGridPane(
                        month = month,
                        start = start,
                        weekDays = weekDays,
                        weekCount = weekCount,
                        selectedDay = if (panelExpanded) dayFilter else null,
                        events = events,
                        sampleTitles = monthSampleTitles,
                        calendars = calendars,
                        selectedEventId = selectedEventId,
                        onSelectEvent = onSelectEvent,
                        onSelectDate = { day ->
                            // Tapping the filtered day again closes the chip.
                            dayFilter = if (dayFilter == day) null else day
                            onSelectDate(day)
                        },
                        onEditEvent = onEditEvent,
                        onDuplicateEvent = onDuplicateEvent,
                        onDeleteEvent = onDeleteEvent,
                        onCreateEventOn = onCreateEventOn,
                        canMutateCalendar = canMutateCalendar,
                        canDuplicate = canDuplicate,
                        onDotsOnlyChange = { gridShowsDotsOnly = it },
                        showWeekNumbers = preferences.showWeekNumbers,
                        showStartTimes = preferences.showMonthStartTimes,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .gridPaging(onPageBy = onPageBy, allowVerticalScroll = true),
                    )
                    MonthPanelCollapseHandle(
                        expanded = panelExpanded,
                        horizontal = false,
                        enabled = panelHasRoom,
                        onToggle = { panelCollapsed = !panelCollapsed },
                    )
                    AnimatedVisibility(
                        visible = panelExpanded,
                        enter =
                            expandVertically(
                                animationSpec = panelSizeSpec,
                                expandFrom = Alignment.Bottom,
                            ) +
                                slideInVertically(animationSpec = panelSlideSpec) { it / 3 } +
                                fadeIn(animationSpec = panelFadeSpec),
                        exit =
                            shrinkVertically(
                                animationSpec = panelSizeSpec,
                                shrinkTowards = Alignment.Bottom,
                            ) +
                                slideOutVertically(animationSpec = panelSlideSpec) { it / 3 } +
                                fadeOut(animationSpec = panelFadeSpec),
                    ) {
                        MonthDayPanel(
                            date = date,
                            today = today,
                            monthAgendaDays = monthAgendaDays,
                            filterDay = dayFilter,
                            onClearDayFilter = { dayFilter = null },
                            onOpenDay = onOpenDay,
                            onCreateEventOn = onCreateEventOn,
                            calendars = calendars,
                            selectedEventId = selectedEventId,
                            panelOwnsEventMorph = gridShowsDotsOnly,
                            onSelectEvent = onSelectEvent,
                            onEditEvent = onEditEvent,
                            onDuplicateEvent = onDuplicateEvent,
                            onDeleteEvent = onDeleteEvent,
                            canMutateCalendar = canMutateCalendar,
                            canDuplicate = canDuplicate,
                            modifier = Modifier.fillMaxWidth().height(narrowPanelHeight),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthWeekdayHeader(
    weekDays: List<DayOfWeek>,
    showWeekNumbers: Boolean,
    modifier: Modifier = Modifier,
) {
    val locale = LocalFormatLocale.current
    val gap = MonthCellGap
    val weekdayFontSize = MaterialTheme.typography.labelMedium.fontSize
    Row(
        modifier = modifier.fillMaxWidth().height(MonthHeaderHeight).padding(horizontal = gap / 2),
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        if (showWeekNumbers) {
            Text(
                "Wk",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall,
                fontSize = weekdayFontSize,
                color = MutedInk,
                textAlign = TextAlign.Center,
            )
        }
        weekDays.forEach { day ->
            val isWeekend = day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY
            Text(
                formatWeekdayShort(day, locale),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                fontSize = weekdayFontSize,
                color =
                    if (isWeekend) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ContinuousMonthPane(
    date: LocalDate,
    today: LocalDate,
    weekStart: DayOfWeek?,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onEditEvent: (String) -> Unit,
    onDuplicateEvent: (String) -> Unit,
    onDeleteEvent: (String) -> Unit,
    onCreateEventOn: (LocalDate) -> Unit,
    canMutateCalendar: (String) -> Boolean,
    canDuplicate: Boolean,
    showWeekNumbers: Boolean,
    showStartTimes: Boolean,
    modifier: Modifier = Modifier,
) {
    val locale = LocalFormatLocale.current
    val weekDays = weekDates(date, weekStart, locale).map(LocalDate::getDayOfWeek)
    val months = remember(date) { continuousMonthRange(date, CONTINUOUS_RADIUS_MONTHS) }
    val selectedMonth = YearMonth.from(date)
    val selectedIndex = months.indexOf(selectedMonth).coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
    val nowMonth = remember { YearMonth.now() }
    LaunchedEffect(selectedMonth) {
        listState.scrollToItem(selectedIndex)
    }
    val dayNumberFontSize = MaterialTheme.typography.labelMedium.fontSize
    Column(modifier) {
        MonthWeekdayHeader(weekDays = weekDays, showWeekNumbers = showWeekNumbers)
        Box(Modifier.fillMaxWidth().weight(1f)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(months, key = { it.toString() }) { shownMonth ->
                    val weeks =
                        remember(shownMonth, weekStart, locale) {
                            monthBlockDates(shownMonth, weekStart, locale)
                        }
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = MonthCellGap / 2),
                    ) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 18.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                formatMonthYear(shownMonth, locale),
                                style = MaterialTheme.typography.titleMedium,
                                color =
                                    if (shownMonth == nowMonth) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        Ink
                                    },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(MonthCellGap)) {
                            weeks.forEach { week ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().height(MonthBlockRowHeight),
                                    horizontalArrangement = Arrangement.spacedBy(MonthCellGap),
                                ) {
                                    if (showWeekNumbers) {
                                        Box(
                                            modifier = Modifier.weight(1f).fillMaxHeight(),
                                            contentAlignment = Alignment.TopCenter,
                                        ) {
                                            Text(
                                                week.first().weekBadgeNumber().toString(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MutedInk,
                                                modifier = Modifier.padding(top = 8.dp),
                                            )
                                        }
                                    }
                                    week.forEach { day ->
                                        if (YearMonth.from(day) == shownMonth) {
                                            MonthCell(
                                                day = day,
                                                month = shownMonth,
                                                selected = day == date,
                                                dotsOnly = false,
                                                events = events.filter { it.covers(day) },
                                                calendars = calendars,
                                                selectedEventId = selectedEventId,
                                                onSelectEvent = onSelectEvent,
                                                onSelectDate = onSelectDate,
                                                onEditEvent = onEditEvent,
                                                onDuplicateEvent = onDuplicateEvent,
                                                onDeleteEvent = onDeleteEvent,
                                                onCreateEventOn = onCreateEventOn,
                                                canMutateCalendar = canMutateCalendar,
                                                canDuplicate = canDuplicate,
                                                showStartTimes = showStartTimes,
                                                dayNumberFontSize = dayNumberFontSize,
                                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                            )
                                        } else {
                                            Spacer(Modifier.weight(1f).fillMaxHeight())
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(MonthBlockGap))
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

@Composable
private fun DenseMonthPane(
    date: LocalDate,
    today: LocalDate,
    weekStart: DayOfWeek?,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onEditEvent: (String) -> Unit,
    onDuplicateEvent: (String) -> Unit,
    onDeleteEvent: (String) -> Unit,
    onCreateEventOn: (LocalDate) -> Unit,
    canMutateCalendar: (String) -> Boolean,
    canDuplicate: Boolean,
    showWeekNumbers: Boolean,
    showStartTimes: Boolean,
    modifier: Modifier = Modifier,
) {
    val locale = LocalFormatLocale.current
    val weekDays = weekDates(date, weekStart, locale).map(LocalDate::getDayOfWeek)
    val weeks = remember(date, weekStart, locale) { denseWeekStarts(date, weekStart, locale, CONTINUOUS_RADIUS_MONTHS) }
    val selectedWeek = weekDates(date, weekStart, locale).first()
    val selectedIndex = weeks.indexOf(selectedWeek).coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
    LaunchedEffect(selectedWeek) {
        listState.scrollToItem(selectedIndex)
    }
    val dayNumberFontSize = MaterialTheme.typography.labelMedium.fontSize
    Column(modifier) {
        MonthWeekdayHeader(weekDays = weekDays, showWeekNumbers = showWeekNumbers)
        Box(Modifier.fillMaxWidth().weight(1f)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(MonthCellGap),
            ) {
                itemsIndexed(weeks, key = { _, week -> week.toString() }) { _, weekStartDate ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = MonthCellGap / 2).height(MonthBlockRowHeight),
                        horizontalArrangement = Arrangement.spacedBy(MonthCellGap),
                    ) {
                        if (showWeekNumbers) {
                            Box(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                Text(
                                    weekStartDate.weekBadgeNumber().toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedInk,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                        }
                        repeat(7) { col ->
                            val day = weekStartDate.plusDays(col.toLong())
                            MonthCell(
                                day = day,
                                month = YearMonth.from(day),
                                selected = day == date,
                                dotsOnly = false,
                                events = events.filter { it.covers(day) },
                                calendars = calendars,
                                selectedEventId = selectedEventId,
                                onSelectEvent = onSelectEvent,
                                onSelectDate = onSelectDate,
                                onEditEvent = onEditEvent,
                                onDuplicateEvent = onDuplicateEvent,
                                onDeleteEvent = onDeleteEvent,
                                onCreateEventOn = onCreateEventOn,
                                canMutateCalendar = canMutateCalendar,
                                canDuplicate = canDuplicate,
                                showStartTimes = showStartTimes,
                                dayNumberFontSize = dayNumberFontSize,
                                monthLabel =
                                    if (day.dayOfMonth == 1) {
                                        day.month.getDisplayName(TextStyle.SHORT, locale)
                                    } else {
                                        null
                                    },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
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

@Composable
private fun MonthDayPopup(
    day: LocalDate,
    today: LocalDate,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    canMutateCalendar: (String) -> Boolean,
    canDuplicate: Boolean,
    onSelectEvent: (String) -> Unit,
    onEditEvent: (String) -> Unit,
    onDuplicateEvent: (String) -> Unit,
    onDeleteEvent: (String) -> Unit,
    onCreateEvent: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalFormatLocale.current
    val use24Hour = LocalUse24HourFormat.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        modifier =
            modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    formatWeekdayMonthDayYear(day, locale),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (day == today) MaterialTheme.colorScheme.primary else Ink,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close day events")
                }
            }
            if (events.isEmpty()) {
                EmptyScheduleCard(
                    text = "Nothing scheduled",
                    onClick = onCreateEvent,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(events, key = { _, event -> event.id }) { index, event ->
                        MonthPanelEventCard(
                            day = day,
                            event = event,
                            index = index,
                            totalCount = events.size,
                            calendars = calendars,
                            selected = event.id == selectedEventId,
                            use24Hour = use24Hour,
                            canMutateCalendar = canMutateCalendar,
                            canDuplicate = canDuplicate,
                            onSelectEvent = onSelectEvent,
                            onEditEvent = onEditEvent,
                            onDuplicateEvent = onDuplicateEvent,
                            onDeleteEvent = onDeleteEvent,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            FilledTonalButton(
                onClick = onCreateEvent,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("New event")
            }
        }
    }
}

@Composable
private fun MonthPanelCollapseHandle(
    expanded: Boolean,
    horizontal: Boolean,
    enabled: Boolean = true,
    onToggle: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val active = hovered && enabled
    val threshold = with(LocalDensity.current) { 48.dp.toPx() }
    var distance by remember { mutableFloatStateOf(0f) }
    val pillThickness by animateDpAsState(if (active) 6.dp else 4.dp, label = "month-handle-pill")
    val surroundAlpha by animateFloatAsState(if (active) 1f else 0f, label = "month-handle-surround")
    val label =
        when {
            expanded -> "Collapse day panel"
            enabled -> "Expand day panel"
            else -> "Day panel hidden; enlarge the window to show it"
        }
    val sizeModifier =
        if (horizontal) {
            Modifier.fillMaxHeight().width(MonthPanelHandleThickness)
        } else {
            Modifier.fillMaxWidth().height(MonthNarrowHandleHeight)
        }
    Box(
        modifier =
            sizeModifier
                .pointerHoverIcon(
                    PointerIcon(
                        Cursor(if (enabled) Cursor.HAND_CURSOR else Cursor.DEFAULT_CURSOR),
                    ),
                ).hoverable(interactionSource, enabled = enabled)
                .draggable(
                    state = rememberDraggableState { distance += it },
                    orientation = if (horizontal) Orientation.Horizontal else Orientation.Vertical,
                    enabled = enabled,
                    onDragStarted = { distance = 0f },
                    onDragStopped = {
                        if (if (expanded) distance >= threshold else distance <= -threshold) onToggle()
                    },
                ).clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClickLabel = if (enabled) label else null,
                ) { onToggle() }
                .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        // Light surround that only shows while the handle is hovered.
        Box(
            Modifier
                .then(
                    if (horizontal) {
                        Modifier.width(14.dp).height(72.dp)
                    } else {
                        Modifier.width(72.dp).height(14.dp)
                    },
                ).clip(RoundedCornerShape(7.dp))
                .background(
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f * surroundAlpha),
                ),
        )
        Box(
            Modifier
                .then(
                    if (horizontal) {
                        Modifier.width(pillThickness).height(40.dp)
                    } else {
                        Modifier.width(32.dp).height(pillThickness)
                    },
                ).clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)),
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun MonthGridPane(
    month: YearMonth,
    start: LocalDate,
    weekDays: List<DayOfWeek>,
    weekCount: Int,
    selectedDay: LocalDate?,
    events: List<CalendarEntry>,
    sampleTitles: List<String>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onEditEvent: (String) -> Unit,
    onDuplicateEvent: (String) -> Unit,
    onDeleteEvent: (String) -> Unit,
    onCreateEventOn: (LocalDate) -> Unit,
    canMutateCalendar: (String) -> Boolean,
    canDuplicate: Boolean,
    onDotsOnlyChange: (Boolean) -> Unit,
    showWeekNumbers: Boolean,
    showStartTimes: Boolean,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val locale = LocalFormatLocale.current
    val pillTextStyle = MaterialTheme.typography.labelSmall.trimmedLines()
    val density = LocalDensity.current
    val slideSpec = rememberCalendarSlideSpec()
    val fadeSpec = rememberCalendarFadeSpec()
    val monthMorphBoundsTransform = rememberViewMorphBoundsTransform(long = false)
    val outerViewMorph = LocalViewMorph.current
    val fullTitleWidthsPx =
        remember(sampleTitles, pillTextStyle) {
            sampleTitles.map { title ->
                textMeasurer
                    .measure(title, style = pillTextStyle)
                    .size.width
                    .toFloat()
            }
        }

    BoxWithConstraints(modifier) {
        val columnCount = if (showWeekNumbers) 8f else 7f
        val gap = MonthCellGap
        val cellWidth =
            (maxWidth / columnCount - gap).coerceAtLeast(20.dp)
        val weekdayFontSize = MaterialTheme.typography.labelMedium.fontSize
        val dayNumberFontSize = weekdayFontSize
        val dayBadgeSize = CalendulaTokens.MonthDayNumberHeight
        Column(Modifier.fillMaxSize().padding(horizontal = gap / 2)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(MonthHeaderHeight),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                if (showWeekNumbers) {
                    Text(
                        "Wk",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = weekdayFontSize,
                        color = MutedInk,
                        textAlign = TextAlign.Center,
                    )
                }
                weekDays.forEach { day ->
                    val isWeekend = day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY
                    Text(
                        formatWeekdayShort(day, locale),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = weekdayFontSize,
                        color =
                            if (isWeekend) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        textAlign = TextAlign.Center,
                    )
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(top = 1.dp, bottom = 5.dp)) {
                val cellHeight =
                    ((maxHeight - gap * (weekCount - 1)) / weekCount).coerceAtLeast(20.dp)
                Box(Modifier.fillMaxSize()) {
                    val cellWidthPx = with(density) { cellWidth.toPx() }
                    val cellHeightPx = with(density) { cellHeight.toPx() }
                    val pillChromePx = with(density) { 14.dp.toPx() }
                    val minCellHeightForPillsPx =
                        with(density) {
                            (dayBadgeSize + CalendulaTokens.MonthEventRowHeight + 16.dp).toPx()
                        }
                    val dotsOnly =
                        cellHeight <= SplitWeekHeight ||
                            shouldCollapseMonthPillsToDots(
                                pillTextWidthPx = (cellWidthPx - pillChromePx).coerceAtLeast(0f),
                                fullTextWidthsPx = fullTitleWidthsPx,
                                cellHeightPx = cellHeightPx,
                                minCellHeightForPillsPx = minCellHeightForPillsPx,
                            )
                    LaunchedEffect(dotsOnly) { onDotsOnlyChange(dotsOnly) }

                    val weekStartSetting = LocalWeekStart.current
                    AnimatedContent(
                        targetState = month,
                        transitionSpec = {
                            directionalSlideTransition(
                                forward = targetState.isAfter(initialState),
                                slideSpec = slideSpec,
                                fadeSpec = fadeSpec,
                                travelFraction = 6,
                            )
                        },
                        modifier = Modifier.fillMaxSize(),
                        label = "month-page",
                    ) { shownMonth ->
                        val shownFirst = shownMonth.atDay(1)
                        val shownFirstWeek = weekDates(shownFirst, weekStartSetting, locale)
                        val shownStart = shownFirstWeek.first()
                        val shownLeading = shownFirstWeek.indexOf(shownFirst)
                        val shownWeekCount = (shownLeading + shownMonth.lengthOfMonth() + 6) / 7
                        val pageTransition = transition
                        AnimatedContent(
                            targetState = dotsOnly,
                            transitionSpec = { fadeIn(fadeSpec) togetherWith fadeOut(fadeSpec) },
                            modifier = Modifier.fillMaxSize(),
                            label = "month-dots-morph",
                        ) { showDotsOnly ->
                            val dotsTransition = transition
                            val shared = outerViewMorph?.shared
                            val faceViewMorph =
                                remember(outerViewMorph, pageTransition, dotsTransition) {
                                    outerViewMorph?.gated {
                                        pageTransition.targetState == EnterExitState.Visible &&
                                            dotsTransition.currentState == EnterExitState.Visible
                                    }
                                }
                            val monthMorph =
                                remember(shared, monthMorphBoundsTransform, this) {
                                    shared?.let { MonthMorphScope(it, this, monthMorphBoundsTransform) }
                                }
                            CompositionLocalProvider(
                                LocalViewMorph provides faceViewMorph,
                                LocalMonthMorph provides monthMorph,
                            ) {
                                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
                                    repeat(shownWeekCount) { week ->
                                        Row(
                                            modifier = Modifier.weight(1f).fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(gap),
                                        ) {
                                            if (showWeekNumbers) {
                                                val firstDayOfWeek = shownStart.plusDays((week * 7).toLong())
                                                Box(
                                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                                    contentAlignment = Alignment.TopCenter,
                                                ) {
                                                    Text(
                                                        firstDayOfWeek.weekBadgeNumber().toString(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MutedInk,
                                                        modifier = Modifier.padding(top = 8.dp),
                                                    )
                                                }
                                            }
                                            repeat(7) { col ->
                                                val day = shownStart.plusDays((week * 7 + col).toLong())
                                                MonthCell(
                                                    day = day,
                                                    month = shownMonth,
                                                    selected = day == selectedDay,
                                                    dotsOnly = showDotsOnly,
                                                    events = events.filter { it.covers(day) },
                                                    calendars = calendars,
                                                    selectedEventId = selectedEventId,
                                                    onSelectEvent = onSelectEvent,
                                                    onSelectDate = onSelectDate,
                                                    onEditEvent = onEditEvent,
                                                    onDuplicateEvent = onDuplicateEvent,
                                                    onDeleteEvent = onDeleteEvent,
                                                    onCreateEventOn = onCreateEventOn,
                                                    canMutateCalendar = canMutateCalendar,
                                                    canDuplicate = canDuplicate,
                                                    showStartTimes = showStartTimes,
                                                    dayNumberFontSize = dayNumberFontSize,
                                                    dayBadgeSize = dayBadgeSize,
                                                    compactCell = cellHeight < 40.dp,
                                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MonthDayPanel(
    date: LocalDate,
    today: LocalDate,
    monthAgendaDays: List<Pair<LocalDate, List<CalendarEntry>>>,
    filterDay: LocalDate?,
    onClearDayFilter: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onCreateEventOn: (LocalDate) -> Unit,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    panelOwnsEventMorph: Boolean,
    onSelectEvent: (String) -> Unit,
    onEditEvent: (String) -> Unit,
    onDuplicateEvent: (String) -> Unit,
    onDeleteEvent: (String) -> Unit,
    canMutateCalendar: (String) -> Boolean,
    canDuplicate: Boolean,
    modifier: Modifier = Modifier,
) {
    val locale = LocalFormatLocale.current
    val use24Hour = LocalUse24HourFormat.current
    val outerMorph = LocalViewMorph.current
    val listState = rememberLazyListState()
    var initialScrollDone by remember { mutableStateOf(false) }
    val days =
        remember(monthAgendaDays, filterDay) {
            filterDay?.let { day ->
                listOf(day to (monthAgendaDays.firstOrNull { it.first == day }?.second ?: emptyList()))
            } ?: monthAgendaDays
        }
    val totalItems = days.sumOf { 1 + maxOf(1, it.second.size) }
    val singleEmptyDay = days.singleOrNull()?.takeIf { it.second.isEmpty() }

    // Without a filter the panel lists the focused month; selecting a day scrolls
    // to that section with an animation. Clearing the chip animates back to the
    // day that was filtered.
    LaunchedEffect(date, monthAgendaDays, filterDay) {
        if (filterDay != null) {
            // The chip already names the day; start the shortened list at its top
            // and remember that the next month-mode scroll should animate.
            initialScrollDone = true
            listState.scrollToItem(0)
            return@LaunchedEffect
        }
        val index = monthAgendaIndex(monthAgendaDays, date)
        if (index >= 0 && totalItems > 0) {
            val target = index.coerceAtMost(totalItems - 1)
            if (initialScrollDone) {
                listState.animateScrollToItem(target)
            } else {
                // A short month cannot scroll its sections to the top edge; in
                // that case start at the beginning of the month instead of
                // leaving the tail of a card cut off at the top.
                listState.scrollToItem(target)
                withFrameNanos { }
                if (listState.firstVisibleItemIndex != target) {
                    listState.scrollToItem(0)
                }
                initialScrollDone = true
            }
        }
    }

    WithViewMorph(outerMorph) {
        Box(modifier.padding(horizontal = 8.dp)) {
            Column(Modifier.fillMaxSize()) {
                if (filterDay != null) {
                    DayFilterChip(
                        label = monthDayLabel(filterDay, today, locale),
                        onClear = onClearDayFilter,
                    )
                }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    if (singleEmptyDay != null) {
                        val (day, _) = singleEmptyDay
                        Column(Modifier.fillMaxSize()) {
                            MonthDayHeader(
                                label = monthDayLabel(day, today, locale),
                                isToday = day == today,
                                onClick = { onOpenDay(day) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            EmptyScheduleCard(
                                text = "Nothing scheduled",
                                onClick = { onCreateEventOn(day) },
                                fillHeight = true,
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .padding(bottom = 4.dp),
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            // Leave room for the floating Today/New event stack so the last
                            // card can be scrolled clear of it.
                            contentPadding = PaddingValues(bottom = 144.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            days.forEach { (day, dayEvents) ->
                                item(key = "header-$day") {
                                    MonthDayHeader(
                                        label = monthDayLabel(day, today, locale),
                                        isToday = day == today,
                                        onClick = { onOpenDay(day) },
                                        modifier = Modifier.animateItem().fillMaxWidth().height(42.dp),
                                    )
                                }
                                if (dayEvents.isEmpty()) {
                                    item(key = "empty-$day") {
                                        EmptyScheduleCard(
                                            text = "Nothing scheduled",
                                            onClick = { onCreateEventOn(day) },
                                            modifier =
                                                Modifier
                                                    .animateItem()
                                                    .fillMaxWidth()
                                                    .padding(bottom = 6.dp),
                                        )
                                    }
                                } else {
                                    itemsIndexed(dayEvents, key = { _, it -> "${day}_${it.id}" }) { index, event ->
                                        MonthPanelEventCard(
                                            day = day,
                                            event = event,
                                            index = index,
                                            totalCount = dayEvents.size,
                                            calendars = calendars,
                                            selected = event.id == selectedEventId,
                                            use24Hour = use24Hour,
                                            canMutateCalendar = canMutateCalendar,
                                            canDuplicate = canDuplicate,
                                            onSelectEvent = onSelectEvent,
                                            onEditEvent = onEditEvent,
                                            onDuplicateEvent = onDuplicateEvent,
                                            onDeleteEvent = onDeleteEvent,
                                            modifier =
                                                Modifier
                                                    .animateItem()
                                                    .morphEvent(event.id, day, enabled = panelOwnsEventMorph)
                                                    .let { base ->
                                                        if (index == dayEvents.lastIndex) {
                                                            base.padding(bottom = 6.dp)
                                                        } else {
                                                            base
                                                        }
                                                    },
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
    }
}

@Composable
private fun MonthDayHeader(
    label: String,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = Color.Transparent,
        modifier = modifier,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = if (isToday) Ink else MutedInk,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        )
    }
}

private fun monthAgendaIndex(
    days: List<Pair<LocalDate, List<CalendarEntry>>>,
    focus: LocalDate,
): Int {
    var index = 0
    for ((day, dayEvents) in days) {
        if (!day.isBefore(focus)) return index
        index += 1 + maxOf(1, dayEvents.size)
    }
    return -1
}

@Composable
private fun MonthPanelEventCard(
    day: LocalDate,
    event: CalendarEntry,
    index: Int,
    totalCount: Int,
    calendars: List<CalendarItem>,
    selected: Boolean,
    use24Hour: Boolean,
    canMutateCalendar: (String) -> Boolean,
    canDuplicate: Boolean,
    onSelectEvent: (String) -> Unit,
    onEditEvent: (String) -> Unit,
    onDuplicateEvent: (String) -> Unit,
    onDeleteEvent: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val baseColor =
        event.colorOverride
            ?: calendars.firstOrNull { it.id == event.calendarId }?.color
            ?: Lavender
    val accent =
        calendarAccentColor(
            baseColor,
            isDarkPalette,
            LocalCalendulaPreferences.current.harmoniseCalendarColors,
        )
    val dimmed =
        LocalCalendulaPreferences.current.dimCompletedEvents &&
            event.hasEnded(LocalCalendulaNow.current)
    var menuAnchor by remember(event.id, day) { mutableStateOf<Offset?>(null) }
    val locale = LocalFormatLocale.current
    val timeText =
        when {
            event.isAllDay -> "All day"
            event.date == day && event.endDate.isAfter(day) ->
                "Starts ${formatClockTime(event.start, use24Hour, locale)}"
            event.endDate == day && event.date.isBefore(day) ->
                "Ends ${formatClockTime(event.end, use24Hour, locale)}"
            event.date != event.endDate -> "All day"
            else -> "${formatClockTime(event.start, use24Hour, locale)} – ${formatClockTime(event.end, use24Hour, locale)}"
        }
    val subtitle =
        if (event.location.isNotBlank()) {
            "$timeText · ${event.location}"
        } else {
            timeText
        }
    Box(modifier.alpha(if (dimmed) 0.5f else 1f)) {
        val containerColor =
            if (selected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            }
        MorphPressSurface(
            onClick = { onSelectEvent(event.id) },
            shape = groupedRowShape(index, totalCount),
            containerColor = containerColor,
            pressedContainerColor = if (selected) containerColor else MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .onSecondaryClick { menuAnchor = it },
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = CalendulaTokens.AgendaRowMinHeight)
                        .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CalendulaTokens.GroupedInset),
            ) {
                Box(
                    Modifier
                        .width(6.dp)
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        displayEventTitle(event.title),
                        style =
                            MaterialTheme.typography.bodyLarge.copy(
                                fontSize = CalendulaTokens.EventListTitleSize,
                            ),
                        color = Ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        subtitle,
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
            expanded = menuAnchor != null,
            onDismiss = { menuAnchor = null },
            canEdit = canMutateCalendar(event.calendarId),
            canDuplicate = canDuplicate,
            onView = {
                menuAnchor = null
                onSelectEvent(event.id)
            },
            onEdit = {
                menuAnchor = null
                onEditEvent(event.id)
            },
            onDuplicate = {
                menuAnchor = null
                onDuplicateEvent(event.id)
            },
            onDelete = {
                menuAnchor = null
                onDeleteEvent(event.id)
            },
            anchorOffset = menuAnchor ?: Offset.Zero,
        )
    }
}

private fun monthDayLabel(
    day: LocalDate,
    today: LocalDate,
    locale: Locale,
): String {
    val formatted = formatWeekdayMonthDayYear(day, locale)
    val relative =
        when (day) {
            today -> "Today"
            today.plusDays(1) -> "Tomorrow"
            today.minusDays(1) -> "Yesterday"
            else -> null
        }
    return if (relative != null) "$relative · $formatted" else formatted
}

@Composable
private fun DayFilterChip(
    label: String,
    onClear: () -> Unit,
) {
    Surface(
        onClick = onClear,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.padding(top = 8.dp, bottom = 8.dp).height(32.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Show full month agenda",
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun MonthCell(
    day: LocalDate,
    month: YearMonth,
    selected: Boolean,
    dotsOnly: Boolean,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onEditEvent: (String) -> Unit = {},
    onDuplicateEvent: (String) -> Unit = {},
    onDeleteEvent: (String) -> Unit = {},
    onCreateEventOn: (LocalDate) -> Unit = {},
    canMutateCalendar: (String) -> Boolean = { true },
    canDuplicate: Boolean = true,
    showStartTimes: Boolean = true,
    dayNumberFontSize: TextUnit = 12.sp,
    dayBadgeSize: Dp = CalendulaTokens.MonthDayNumberHeight,
    compactCell: Boolean = false,
    monthLabel: String? = null,
    modifier: Modifier = Modifier,
) {
    val today = day == LocalDate.now()
    val inMonth = day.month == month.month
    val shape = RoundedCornerShape(CalendulaTokens.MonthCellCorner)
    val ordered = events.sortedWith(monthOrder)
    val selectionBorderColor by
        animateColorAsState(
            targetValue =
                if (selected) {
                    // Match the circle drawn behind today's date number so the
                    // selection outline reads as part of the same accent.
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.Transparent
                },
            label = "month-cell-selection",
        )
    var cellMenuAnchor by remember(day) { mutableStateOf<Offset?>(null) }
    val morphInFlight = monthMorphInFlight()
    Surface(
        onClick = { onSelectDate(day) },
        modifier = modifier.morphMonthElement(MonthMorphKey.Cell(day)),
        shape = shape,
        color =
            when {
                today && inMonth ->
                    MaterialTheme.colorScheme.primaryContainer
                        .copy(alpha = 0.45f)
                        .compositeOver(MaterialTheme.colorScheme.surfaceContainer)
                inMonth -> MaterialTheme.colorScheme.surfaceContainer
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            },
        border =
            if (selectionBorderColor.alpha > 0f) {
                BorderStroke(1.5.dp, selectionBorderColor)
            } else {
                null
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (morphInFlight) Modifier else Modifier.clipToBounds())
                .onSecondaryClick { cellMenuAnchor = it },
        ) {
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 1.dp, vertical = if (compactCell) 1.dp else 4.dp),
            ) {
                if (compactCell) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        DayNumberBadge(
                            day = day,
                            today = today,
                            inMonth = inMonth,
                            fontSize = 10.sp,
                            badgeSize = 16.dp,
                        )
                    }
                } else if (dotsOnly) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        DayNumberBadge(
                            day = day,
                            today = today,
                            inMonth = inMonth,
                            fontSize = dayNumberFontSize,
                            badgeSize = dayBadgeSize,
                        )
                        if (ordered.isNotEmpty()) {
                            val dotEvents = ordered.take(SPLIT_DOT_COUNT)
                            val overflow = ordered.size - dotEvents.size
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                dotEvents.forEach { event ->
                                    val eventColor =
                                        event.colorOverride
                                            ?: calendars.firstOrNull { it.id == event.calendarId }?.color
                                            ?: Lavender
                                    val accent =
                                        calendarAccentColor(
                                            eventColor,
                                            isDarkPalette,
                                            LocalCalendulaPreferences.current.harmoniseCalendarColors,
                                        )
                                    Box(
                                        modifier =
                                            Modifier
                                                .morphMonthBounds(MonthMorphKey.Event(day, event.id))
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(accent),
                                    )
                                }
                                if (overflow > 0) {
                                    Text(
                                        "+$overflow",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.morphMonthElement(MonthMorphKey.Overflow(day)),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val rowStep = CalendulaTokens.MonthEventRowHeight + CalendulaTokens.GroupedGap
                    val availableHeight =
                        (maxHeight - dayBadgeSize - 2.dp).coerceAtLeast(0.dp)
                    val fullPills = (availableHeight / rowStep).toInt().coerceIn(0, 5)
                    val maxPills =
                        if (ordered.size > fullPills) {
                            val withDotsOnly =
                                ((availableHeight - 10.dp - 2.dp).coerceAtLeast(0.dp) / rowStep)
                                    .toInt()
                                    .coerceIn(0, 5)
                            val tentativeHidden = ordered.drop(withDotsOnly)
                            val tentativeDots = tentativeHidden.distinctBy { it.calendarId }.take(3)
                            if (tentativeHidden.size > tentativeDots.size) {
                                ((availableHeight - 16.dp - 2.dp).coerceAtLeast(0.dp) / rowStep)
                                    .toInt()
                                    .coerceIn(0, 5)
                            } else {
                                withDotsOnly
                            }
                        } else {
                            fullPills
                        }
                    val visible = ordered.take(maxPills)
                    val hidden = ordered.drop(maxPills)
                    Column(Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DayNumberBadge(
                                day = day,
                                today = today,
                                inMonth = inMonth,
                                fontSize = dayNumberFontSize,
                                badgeSize = dayBadgeSize,
                            )
                            if (monthLabel != null) {
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    monthLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedInk,
                                    maxLines = 1,
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            visible.forEach { event ->
                                MonthEventPill(
                                    event = event,
                                    day = day,
                                    color =
                                        event.colorOverride
                                            ?: calendars.firstOrNull { it.id == event.calendarId }?.color
                                            ?: Lavender,
                                    selected = event.id == selectedEventId,
                                    onClick = { onSelectEvent(event.id) },
                                    canEdit = canMutateCalendar(event.calendarId),
                                    canDuplicate = canDuplicate,
                                    showStartTime = showStartTimes,
                                    onEdit = { onEditEvent(event.id) },
                                    onDuplicate = { onDuplicateEvent(event.id) },
                                    onDelete = { onDeleteEvent(event.id) },
                                    modifier =
                                        Modifier
                                            .morphMonthBounds(MonthMorphKey.Event(day, event.id))
                                            .morphEvent(event.id, day),
                                )
                            }
                            if (hidden.isNotEmpty()) {
                                val dotEvents = hidden.distinctBy { it.calendarId }.take(3)
                                Row(
                                    modifier =
                                        Modifier
                                            .morphMonthElement(MonthMorphKey.Overflow(day))
                                            .heightIn(min = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    dotEvents.forEach { event ->
                                        val eventColor =
                                            event.colorOverride
                                                ?: calendars.firstOrNull { it.id == event.calendarId }?.color
                                                ?: Lavender
                                        val accent =
                                            calendarAccentColor(
                                                eventColor,
                                                isDarkPalette,
                                                LocalCalendulaPreferences.current.harmoniseCalendarColors,
                                            )
                                        Box(
                                            modifier =
                                                Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(accent),
                                        )
                                    }
                                    if (hidden.size > dotEvents.size) {
                                        Text(
                                            "+${hidden.size - dotEvents.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            NewEventContextMenu(
                expanded = cellMenuAnchor != null,
                onDismiss = { cellMenuAnchor = null },
                onCreateEvent = { onCreateEventOn(day) },
                anchorOffset = cellMenuAnchor ?: Offset.Zero,
            )
        }
    }
}

@Composable
private fun DayNumberBadge(
    day: LocalDate,
    today: Boolean,
    inMonth: Boolean,
    fontSize: TextUnit = 12.sp,
    badgeSize: Dp = CalendulaTokens.MonthDayNumberHeight,
) {
    Box(
        modifier =
            Modifier
                .morphMonthElement(MonthMorphKey.DayNumber(day))
                .morphDay(day)
                .size(badgeSize)
                .clip(CircleShape)
                .background(
                    if (today) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Transparent
                    },
                ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            day.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontSize = fontSize,
            fontWeight = if (today) FontWeight.Bold else FontWeight.Medium,
            color =
                when {
                    today -> MaterialTheme.colorScheme.onPrimary
                    inMonth -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                },
        )
    }
}

@Composable
private fun MonthEventPill(
    event: CalendarEntry,
    day: LocalDate,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    showStartTime: Boolean = true,
    canEdit: Boolean = true,
    canDuplicate: Boolean = true,
    onEdit: () -> Unit = {},
    onDuplicate: () -> Unit = {},
    onDelete: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val use24Hour = LocalUse24HourFormat.current
    val locale = LocalFormatLocale.current
    val eventColors =
        calendarEventColors(
            color,
            isDarkPalette,
            LocalCalendulaPreferences.current.harmoniseCalendarColors,
        )
    val dimmed =
        LocalCalendulaPreferences.current.dimCompletedEvents &&
            event.hasEnded(LocalCalendulaNow.current)
    val continuesLeft = day.isAfter(event.date)
    val continuesRight = day.isBefore(event.endDate)
    val shape =
        monthBarShape(
            continuesLeft = continuesLeft,
            continuesRight = continuesRight,
        )
    var menuAnchor by remember(event.id, day) { mutableStateOf<Offset?>(null) }
    Box(modifier.alpha(if (dimmed) 0.5f else 1f)) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(CalendulaTokens.MonthEventRowHeight)
                    .clip(shape)
                    .background(eventColors.container)
                    .eventSelectionStroke(
                        selected = selected,
                        color = MaterialTheme.colorScheme.onSurface,
                        continuesStart = continuesLeft,
                        continuesEnd = continuesRight,
                    ).clickable(onClick = onClick)
                    .onSecondaryClick { menuAnchor = it }
                    .padding(horizontal = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterStart,
            ) {
                val showTime = showStartTime && !event.isAllDay && !continuesLeft && maxWidth >= 96.dp
                Text(
                    eventChipLabel(
                        title = displayEventTitle(event.title),
                        time = if (showTime) formatClockTime(event.start, use24Hour, locale) else null,
                        ink = eventColors.onContainer,
                    ),
                    style = MaterialTheme.typography.labelSmall.trimmedLines(),
                    color = eventColors.onContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            }
        }
        EventContextMenu(
            expanded = menuAnchor != null,
            onDismiss = { menuAnchor = null },
            canEdit = canEdit,
            canDuplicate = canDuplicate,
            onView = {
                menuAnchor = null
                onClick()
            },
            onEdit = {
                menuAnchor = null
                onEdit()
            },
            onDuplicate = {
                menuAnchor = null
                onDuplicate()
            },
            onDelete = {
                menuAnchor = null
                onDelete()
            },
            anchorOffset = menuAnchor ?: Offset.Zero,
        )
    }
}
