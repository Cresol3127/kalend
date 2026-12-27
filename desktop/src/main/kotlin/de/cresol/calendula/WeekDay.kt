package de.cresol.calendula

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TIMELINE_START_HOUR = 0
private const val TIMELINE_END_HOUR = 24
private const val TIMELINE_START_MINUTE = TIMELINE_START_HOUR * 60
private const val TIMELINE_END_MINUTE = TIMELINE_END_HOUR * 60
private const val TIMELINE_HOUR_COUNT = TIMELINE_END_HOUR - TIMELINE_START_HOUR
private const val TIMELINE_MINUTE_SPAN = TIMELINE_END_MINUTE - TIMELINE_START_MINUTE

private val TimelineGutterWidth = 48.dp
private val TimelineGutterInset = 8.dp
private val TimelineColumnGap = 2.dp

internal fun Modifier.timelinePaging(onPageBy: (Int) -> Unit): Modifier = gridPaging(onPageBy = onPageBy, allowVerticalScroll = false)

internal fun Modifier.gridPaging(
    onPageBy: (Int) -> Unit,
    allowVerticalScroll: Boolean = false,
): Modifier =
    pointerInput(onPageBy, allowVerticalScroll) {
        val swipeThreshold = PAGE_SWIPE_THRESHOLD_PX * density
        coroutineScope {
            launch {
                awaitPointerEventScope {
                    var accumulated = 0f
                    var lastPageAt = 0L
                    var lastScrollAt = 0L
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type != PointerEventType.Scroll) continue
                        if (event.keyboardModifiers.isCtrlPressed) continue
                        val scrollX =
                            event.changes.sumOf { change -> change.scrollDelta.x.toDouble() }.toFloat()
                        val scrollY =
                            event.changes.sumOf { change -> change.scrollDelta.y.toDouble() }.toFloat()
                        val delta =
                            resolveGridScrollDelta(
                                scrollX = scrollX,
                                scrollY = scrollY,
                                shiftPressed = event.keyboardModifiers.isShiftPressed,
                                allowVerticalScroll = allowVerticalScroll,
                            ) ?: continue
                        val now = System.currentTimeMillis()
                        if (now - lastScrollAt > SCROLL_IDLE_RESET_MS) {
                            accumulated = 0f
                        }
                        lastScrollAt = now
                        if (now - lastPageAt < SCROLL_PAGE_COOLDOWN_MS) {
                            accumulated = 0f
                            event.changes.forEach { it.consume() }
                            continue
                        }
                        val (remaining, direction) =
                            accumulateScrollPage(
                                accumulatedUnits = accumulated,
                                deltaUnits = delta,
                            )
                        accumulated = remaining
                        if (direction != 0) {
                            lastPageAt = now
                            event.changes.forEach { it.consume() }
                            onPageBy(direction)
                        }
                    }
                }
            }
            launch {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val buttons = currentEvent.buttons
                    if (buttons.isSecondaryPressed || buttons.isTertiaryPressed) {
                        return@awaitEachGesture
                    }
                    var totalX = 0f
                    var totalY = 0f
                    var handled = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        totalX += change.position.x - change.previousPosition.x
                        totalY += change.position.y - change.previousPosition.y
                        if (!handled &&
                            abs(totalX) > swipeThreshold &&
                            abs(totalX) > abs(totalY) * 2f
                        ) {
                            val direction = if (totalX < 0f) 1 else -1
                            event.changes.forEach { it.consume() }
                            onPageBy(direction)
                            handled = true
                        }
                    }
                }
            }
        }
    }

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalSharedTransitionApi::class)
@Composable
internal fun CalendarCanvas(
    date: LocalDate,
    view: CalendarView,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    onOpenDay: (LocalDate) -> Unit = {},
    onEditEvent: (String) -> Unit = {},
    onDuplicateEvent: (String) -> Unit = {},
    onDeleteEvent: (String) -> Unit = {},
    onCreateEventOn: (LocalDate, LocalTime?) -> Unit = { _, _ -> },
    canMutateCalendar: (String) -> Boolean = { true },
    canDuplicate: Boolean = true,
    dragToReschedule: Boolean = true,
    onRescheduleEvent: (CalendarEntry, LocalDate, LocalTime) -> Unit = { _, _, _ -> },
    onBlockedReschedule: (CalendarEntry, String) -> Unit = { _, _ -> },
    agendaRange: AgendaRange = AgendaRange.Month,
    onOpenAgendaRangePicker: () -> Unit = {},
    monthDayPanelWidthDp: Float = 320f,
    hiddenMonthCalendarIds: Set<String> = emptySet(),
    onPageBy: (Int) -> Unit = {},
    onTimelineScaleChange: (TimelineScale) -> Unit = {},
) {
    val visibleEvents = events.filter { event -> calendars.firstOrNull { it.id == event.calendarId }?.visible == true }
    val fadeSpec = rememberCalendarFadeSpec()
    val standardBoundsTransform = rememberViewMorphBoundsTransform(long = false)
    val longBoundsTransform = rememberViewMorphBoundsTransform(long = true)
    val morphClip = remember { BelowTopBarClip() }
    Box(modifier) {
        SharedTransitionLayout(Modifier.fillMaxSize().clipToBounds()) {
            val sharedScope = this@SharedTransitionLayout
            val viewTransition = updateTransition(view, label = "calendar-view-transition")
            viewTransition.AnimatedContent(
                transitionSpec = {
                    fadeThroughTransition(fadeSpec)
                },
                modifier = Modifier.fillMaxSize(),
            ) { selectedView ->
                val visibilityScope = this@AnimatedContent
                val isLongSwitch =
                    (viewTransition.currentState == CalendarView.DAY && viewTransition.targetState == CalendarView.WEEK) ||
                        (viewTransition.currentState == CalendarView.WEEK && viewTransition.targetState == CalendarView.DAY) ||
                        (viewTransition.currentState == CalendarView.DAY && viewTransition.targetState == CalendarView.MONTH) ||
                        (viewTransition.currentState == CalendarView.MONTH && viewTransition.targetState == CalendarView.DAY)
                val activeBoundsTransform = if (isLongSwitch) longBoundsTransform else standardBoundsTransform
                val viewMorph =
                    remember(sharedScope, visibilityScope, activeBoundsTransform, fadeSpec, morphClip) {
                        ViewMorphScope(
                            shared = sharedScope,
                            visibility = visibilityScope,
                            boundsTransform = activeBoundsTransform,
                            fadeSpec = fadeSpec,
                            clip = morphClip,
                        )
                    }
                WithViewMorph(viewMorph) {
                    when (selectedView) {
                        CalendarView.WEEK -> {
                            WeekSchedule(
                                date = date,
                                events = visibleEvents,
                                calendars = calendars,
                                selectedEventId = selectedEventId,
                                onSelectEvent = onSelectEvent,
                                onEditEvent = onEditEvent,
                                onDuplicateEvent = onDuplicateEvent,
                                onDeleteEvent = onDeleteEvent,
                                onCreateEventOn = onCreateEventOn,
                                canMutateCalendar = canMutateCalendar,
                                canDuplicate = canDuplicate,
                                dragToReschedule = dragToReschedule,
                                onRescheduleEvent = onRescheduleEvent,
                                onBlockedReschedule = onBlockedReschedule,
                                onPageBy = onPageBy,
                                onTimelineScaleChange = onTimelineScaleChange,
                            )
                        }

                        CalendarView.MULTI_DAY ->
                            WeekSchedule(
                                date = date,
                                events = visibleEvents,
                                calendars = calendars,
                                selectedEventId = selectedEventId,
                                onSelectEvent = onSelectEvent,
                                onEditEvent = onEditEvent,
                                onDuplicateEvent = onDuplicateEvent,
                                onDeleteEvent = onDeleteEvent,
                                onCreateEventOn = onCreateEventOn,
                                canMutateCalendar = canMutateCalendar,
                                canDuplicate = canDuplicate,
                                dragToReschedule = dragToReschedule,
                                onRescheduleEvent = onRescheduleEvent,
                                onBlockedReschedule = onBlockedReschedule,
                                displayedDayCount = LocalCalendulaPreferences.current.multiDayViewDays,
                                onPageBy = onPageBy,
                                onTimelineScaleChange = onTimelineScaleChange,
                            )

                        CalendarView.DAY ->
                            DaySchedule(
                                date = date,
                                events = visibleEvents,
                                calendars = calendars,
                                selectedEventId = selectedEventId,
                                onSelectEvent = onSelectEvent,
                                onEditEvent = onEditEvent,
                                onDuplicateEvent = onDuplicateEvent,
                                onDeleteEvent = onDeleteEvent,
                                onCreateEventOn = onCreateEventOn,
                                canMutateCalendar = canMutateCalendar,
                                canDuplicate = canDuplicate,
                                dragToReschedule = dragToReschedule,
                                onRescheduleEvent = onRescheduleEvent,
                                onBlockedReschedule = onBlockedReschedule,
                                onPageBy = onPageBy,
                                onTimelineScaleChange = onTimelineScaleChange,
                            )

                        CalendarView.MONTH ->
                            MonthSchedule(
                                date = date,
                                events = visibleEvents.filter { it.calendarId !in hiddenMonthCalendarIds },
                                calendars = calendars,
                                selectedEventId = selectedEventId,
                                onSelectEvent = onSelectEvent,
                                onSelectDate = onSelectDate,
                                onOpenDay = onOpenDay,
                                onEditEvent = onEditEvent,
                                onDuplicateEvent = onDuplicateEvent,
                                onDeleteEvent = onDeleteEvent,
                                onCreateEventOn = { clickedDate -> onCreateEventOn(clickedDate, null) },
                                canMutateCalendar = canMutateCalendar,
                                canDuplicate = canDuplicate,
                                panelWidthDp = monthDayPanelWidthDp,
                                onPageBy = onPageBy,
                            )

                        CalendarView.AGENDA ->
                            AgendaSchedule(
                                date = date,
                                events = visibleEvents,
                                calendars = calendars,
                                selectedEventId = selectedEventId,
                                onSelectEvent = onSelectEvent,
                                onCreateEventOn = { day -> onCreateEventOn(day, null) },
                                onEditEvent = onEditEvent,
                                onDuplicateEvent = onDuplicateEvent,
                                onDeleteEvent = onDeleteEvent,
                                canMutateCalendar = canMutateCalendar,
                                canDuplicate = canDuplicate,
                                agendaRange = agendaRange,
                                onOpenRangePicker = onOpenAgendaRangePicker,
                            )
                    }
                }
            }
        }
    }
}

@Composable
internal fun WeekSchedule(
    date: LocalDate,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
    onEditEvent: (String) -> Unit = {},
    onDuplicateEvent: (String) -> Unit = {},
    onDeleteEvent: (String) -> Unit = {},
    onCreateEventOn: (LocalDate, LocalTime?) -> Unit = { _, _ -> },
    canMutateCalendar: (String) -> Boolean = { true },
    canDuplicate: Boolean = true,
    dragToReschedule: Boolean = true,
    onRescheduleEvent: (CalendarEntry, LocalDate, LocalTime) -> Unit = { _, _, _ -> },
    onBlockedReschedule: (CalendarEntry, String) -> Unit = { _, _ -> },
    displayedDayCount: Int = 7,
    onPageBy: (Int) -> Unit = {},
    onTimelineScaleChange: (TimelineScale) -> Unit = {},
) {
    val weekStartMode = LocalWeekStart.current
    val locale = LocalFormatLocale.current
    val pageAnchor =
        if (displayedDayCount == 7) {
            weekDates(date, weekStartMode, locale).first()
        } else {
            date
        }
    val today = LocalDate.now()
    val slideSpec = rememberCalendarSlideSpec()
    val fadeSpec = rememberCalendarFadeSpec()
    val outerMorph = LocalViewMorph.current
    Surface(color = MaterialTheme.colorScheme.background) {
        AnimatedContent(
            targetState = pageAnchor,
            transitionSpec = {
                directionalSlideTransition(
                    forward = targetState.isAfter(initialState),
                    slideSpec = slideSpec,
                    fadeSpec = fadeSpec,
                    travelFraction = 6,
                )
            },
            label = "week-page",
        ) { pageWeekStart ->
            val days =
                remember(pageWeekStart, weekStartMode, locale, displayedDayCount) {
                    if (displayedDayCount == 7) {
                        weekDates(pageWeekStart, weekStartMode, locale)
                    } else {
                        (0 until displayedDayCount.coerceIn(2, 7))
                            .map { pageWeekStart.plusDays(it.toLong()) }
                    }
                }
            val pageTransition = transition
            val pageMorph =
                remember(outerMorph, pageTransition) {
                    outerMorph?.gated { pageTransition.targetState == EnterExitState.Visible }
                }
            WithViewMorph(pageMorph) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(end = 8.dp)
                        .timelinePaging(onPageBy = onPageBy),
                ) {
                    WeekHeader(days = days, today = today, showWeekNumber = displayedDayCount == 7)
                    AllDayStrip(
                        days = days,
                        events = events.filter(CalendarEntry::isAllDay),
                        calendars = calendars,
                        selectedEventId = selectedEventId,
                        onSelectEvent = onSelectEvent,
                        onEditEvent = onEditEvent,
                        onDuplicateEvent = onDuplicateEvent,
                        onDeleteEvent = onDeleteEvent,
                        canMutateCalendar = canMutateCalendar,
                        canDuplicate = canDuplicate,
                    )
                    TimelineGrid(
                        days = days,
                        events = events,
                        calendars = calendars,
                        selectedEventId = selectedEventId,
                        onSelectEvent = onSelectEvent,
                        onEditEvent = onEditEvent,
                        onDuplicateEvent = onDuplicateEvent,
                        onDeleteEvent = onDeleteEvent,
                        onCreateEventOn = onCreateEventOn,
                        canMutateCalendar = canMutateCalendar,
                        canDuplicate = canDuplicate,
                        dragToReschedule = dragToReschedule,
                        onRescheduleEvent = onRescheduleEvent,
                        onBlockedReschedule = onBlockedReschedule,
                        onTimelineScaleChange = onTimelineScaleChange,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun WeekHeader(
    days: List<LocalDate>,
    today: LocalDate,
    showWeekNumber: Boolean = true,
) {
    val locale = LocalFormatLocale.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Box(
            modifier = Modifier.width(TimelineGutterWidth).height(CalendulaTokens.DateSlotSize).padding(start = TimelineGutterInset),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (showWeekNumber) {
                val weekNumber = days.first().weekBadgeNumber()
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Text(
                        weekNumber.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(TimelineColumnGap),
        ) {
            days.forEach { day ->
                val isToday = day == today
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        formatWeekdayShort(day.dayOfWeek, locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                    Spacer(Modifier.height(2.dp))
                    Box(
                        modifier = Modifier.size(CalendulaTokens.DateSlotSize),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isToday) {
                            Box(
                                modifier =
                                    Modifier
                                        .morphDay(day)
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    day.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        } else {
                            Text(
                                day.dayOfMonth.toString(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Normal,
                                color = Ink,
                                modifier = Modifier.morphDay(day),
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class AllDayLayoutBar(
    val event: CalendarEntry,
    val startColumn: Int,
    val endColumn: Int,
    val lane: Int,
)

@Composable
private fun AllDayStrip(
    days: List<LocalDate>,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
    onEditEvent: (String) -> Unit = {},
    onDuplicateEvent: (String) -> Unit = {},
    onDeleteEvent: (String) -> Unit = {},
    canMutateCalendar: (String) -> Boolean = { true },
    canDuplicate: Boolean = true,
    maxRows: Int = 2,
) {
    if (days.isEmpty()) return
    val spans =
        remember(days, events) {
            data class Raw(
                val event: CalendarEntry,
                val startColumn: Int,
                val endColumn: Int,
            )
            val raw =
                events
                    .mapNotNull { event ->
                        val startColumn = days.indexOfFirst { event.covers(it) }
                        if (startColumn == -1) {
                            null
                        } else {
                            Raw(event, startColumn, days.indexOfLast { event.covers(it) })
                        }
                    }.sortedWith(
                        compareBy<Raw> { it.startColumn }
                            .thenByDescending { it.endColumn }
                            .thenBy { it.event.date }
                            .thenBy { it.event.start }
                            .thenBy { it.event.endDate }
                            .thenBy { it.event.title }
                            .thenBy { it.event.id },
                    )
            val laneColumns = ArrayList<MutableList<IntRange>>()
            raw.map { item ->
                val columns = item.startColumn..item.endColumn
                var lane =
                    laneColumns.indexOfFirst { seated ->
                        seated.none { occupied ->
                            occupied.first <= columns.last && columns.first <= occupied.last
                        }
                    }
                if (lane == -1) {
                    laneColumns.add(mutableListOf(columns))
                    lane = laneColumns.lastIndex
                } else {
                    laneColumns[lane].add(columns)
                }
                AllDayLayoutBar(item.event, item.startColumn, item.endColumn, lane)
            }
        }
    val laneCount = spans.maxOfOrNull { it.lane + 1 } ?: 0
    val visibleRows = laneCount.coerceAtMost(maxRows)
    if (visibleRows == 0) return
    val rowPitch = CalendulaTokens.AllDayRowHeight
    val overflowByColumn =
        remember(days, spans, maxRows) {
            days.map { day ->
                spans.count { bar -> bar.lane >= maxRows && bar.event.covers(day) }
            }
        }
    val hasOverflow = overflowByColumn.any { it > 0 }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(TimelineGutterWidth))
            Column(Modifier.weight(1f)) {
                BoxWithConstraints(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(rowPitch * visibleRows),
                ) {
                    val totalGap = TimelineColumnGap * (days.size - 1)
                    val columnWidth = (maxWidth - totalGap) / days.size.toFloat()
                    spans.filter { it.lane < maxRows }.forEach { bar ->
                        val spanColumns = bar.endColumn - bar.startColumn + 1
                        val spanWidth = (columnWidth * spanColumns) + (TimelineColumnGap * (spanColumns - 1))
                        val firstDay = days[bar.startColumn]
                        val lastDay = days[bar.endColumn]
                        key(bar.event.id, bar.startColumn) {
                            AllDayBar(
                                event = bar.event,
                                color =
                                    bar.event.colorOverride
                                        ?: calendars.firstOrNull { it.id == bar.event.calendarId }?.color
                                        ?: Lavender,
                                selected = bar.event.id == selectedEventId,
                                continuesLeft = firstDay.isAfter(bar.event.date),
                                continuesRight = lastDay.isBefore(bar.event.endDate),
                                onClick = { onSelectEvent(bar.event.id) },
                                canEdit = canMutateCalendar(bar.event.calendarId),
                                canDuplicate = canDuplicate,
                                onEdit = { onEditEvent(bar.event.id) },
                                onDuplicate = { onDuplicateEvent(bar.event.id) },
                                onDelete = { onDeleteEvent(bar.event.id) },
                                modifier =
                                    Modifier
                                        .offset(
                                            x = (columnWidth + TimelineColumnGap) * bar.startColumn,
                                            y = rowPitch * bar.lane,
                                        ).width(spanWidth)
                                        .morphEvent(bar.event.id, maxOf(bar.event.date, days.first())),
                            )
                        }
                    }
                }
                if (hasOverflow) {
                    Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                        days.forEachIndexed { index, _ ->
                            Box(Modifier.weight(1f)) {
                                val hidden = overflowByColumn[index]
                                if (hidden > 0) {
                                    Text(
                                        "+$hidden",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MutedInk,
                                        modifier = Modifier.padding(start = 4.dp),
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

@Composable
private fun AllDayBar(
    event: CalendarEntry,
    color: Color,
    selected: Boolean,
    continuesLeft: Boolean,
    continuesRight: Boolean,
    onClick: () -> Unit,
    canEdit: Boolean = true,
    canDuplicate: Boolean = true,
    onEdit: () -> Unit = {},
    onDuplicate: () -> Unit = {},
    onDelete: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val preferences = LocalCalendulaPreferences.current
    val eventColors =
        calendarEventColors(
            color,
            isDarkPalette,
            preferences.harmoniseCalendarColors,
        )
    val shape = monthBarShape(continuesLeft, continuesRight)
    val dimmed = preferences.dimCompletedEvents && event.hasEnded(LocalCalendulaNow.current)
    var menuAnchor by remember(event.id) { mutableStateOf<Offset?>(null) }
    Box(
        modifier =
            modifier
                .height(CalendulaTokens.AllDayRowHeight)
                .padding(1.dp)
                .alpha(if (dimmed) 0.5f else 1f),
    ) {
        Box(Modifier.fillMaxWidth()) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(CalendulaTokens.AllDayRowHeight)
                        .clip(shape)
                        .background(eventColors.container)
                        .eventSelectionStroke(
                            selected = selected,
                            color = MaterialTheme.colorScheme.onSurface,
                            continuesStart = continuesLeft,
                            continuesEnd = continuesRight,
                        ).clickable(onClick = onClick)
                        .onSecondaryClick { menuAnchor = it }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    displayEventTitle(event.title),
                    style = MaterialTheme.typography.labelSmall.trimmedLines(),
                    color = eventColors.onContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
}

@Composable
private fun TimelineGrid(
    days: List<LocalDate>,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
    onEditEvent: (String) -> Unit = {},
    onDuplicateEvent: (String) -> Unit = {},
    onDeleteEvent: (String) -> Unit = {},
    onCreateEventOn: (LocalDate, LocalTime?) -> Unit = { _, _ -> },
    canMutateCalendar: (String) -> Boolean = { true },
    canDuplicate: Boolean = true,
    dragToReschedule: Boolean = true,
    onRescheduleEvent: (CalendarEntry, LocalDate, LocalTime) -> Unit = { _, _, _ -> },
    onBlockedReschedule: (CalendarEntry, String) -> Unit = { _, _ -> },
    onTimelineScaleChange: (TimelineScale) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val preferences = LocalCalendulaPreferences.current
    val hourGridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
    val latestOnScaleChange by rememberUpdatedState(onTimelineScaleChange)
    val zoomState = remember { TimelineZoomState(preferences.timelineScale, preferences.timelineHours) }
    LaunchedEffect(preferences.timelineScale) {
        zoomState.adoptStored(preferences.timelineScale)
    }
    LaunchedEffect(preferences.timelineHours) {
        zoomState.adoptHours(preferences.timelineHours)
    }
    var zoomGeneration by remember { mutableIntStateOf(0) }
    var zoomTargetScroll by remember { mutableStateOf<Int?>(null) }
    var ctrlZooming by remember { mutableStateOf(false) }
    LaunchedEffect(zoomGeneration) {
        if (zoomGeneration == 0) return@LaunchedEffect
        val target = zoomTargetScroll
        withFrameNanos { }
        withFrameNanos { }
        if (target != null) {
            scrollState.scrollTo(target.coerceIn(0, scrollState.maxValue))
        }
        delay(250)
        ctrlZooming = false
    }
    BoxWithConstraints(modifier.padding(top = 8.dp)) {
        val viewportHeight = maxHeight
        val scale = zoomState.scale
        val hours = zoomState.hours
        val hourHeight = scale.hourHeight(viewportHeight)
        val totalHeight = hourHeight * TIMELINE_HOUR_COUNT
        val minuteHeightPx = with(density) { (hourHeight / 60f).toPx() }
        val hourHeightPx = with(density) { hourHeight.toPx() }
        val viewportHeightPx = with(density) { viewportHeight.toPx() }
        val fillHourPx = with(density) { fillHourHeight(viewportHeight).toPx() }
        val maxHourPx = with(density) { MAX_TIMELINE_HOUR_HEIGHT_DP.dp.toPx() }
        val columnGapPx = with(density) { TimelineColumnGap.toPx() }
        val dragController =
            rememberTimelineDragController(
                scrollState = scrollState,
                days = days,
                minuteHeightPx = minuteHeightPx,
                columnGapPx = columnGapPx,
            )
        LaunchedEffect(days, dragToReschedule) {
            dragController.cancel()
        }
        DisposableEffect(dragController) {
            onDispose { dragController.cancel() }
        }
        RegisterOverlayDismiss(visible = dragController.session != null) {
            dragController.cancel()
        }
        TimelineAutoScrollEffect(dragController = dragController)
        LaunchedEffect(days, scale, hours.enabled, hours.startHour, hours.endHour) {
            if (ctrlZooming) return@LaunchedEffect
            withFrameNanos { }
            val fitHours = scale as? TimelineScale.FitHours
            when {
                fitHours != null -> {
                    var target: Int? = null
                    var attempts = 0
                    while (target == null && attempts < 8) {
                        target =
                            startHourScroll(
                                maxValue = scrollState.maxValue,
                                viewportPx = viewportHeightPx,
                                startHour = fitHours.startHour,
                                hourPx = hourHeightPx,
                            )
                        if (target == null) {
                            withFrameNanos { }
                            attempts++
                        }
                    }
                    if (target != null) scrollState.scrollTo(target)
                }
                scale is TimelineScale.FitDay -> scrollState.scrollTo(0)
                else -> scrollState.scrollTo(scrollState.maxValue / 2)
            }
        }
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.Top,
        ) {
            TimeGutter(
                hourHeight = hourHeight,
                modifier = Modifier.fillMaxHeight().verticalScroll(scrollState),
            )
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(CalendulaTokens.TimelineCorner))
                        .background(MaterialTheme.colorScheme.background)
                        .onGloballyPositioned { dragController.viewportCoordinates = it }
                        .pointerInput(viewportHeight, fillHourPx, maxHourPx) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.type != PointerEventType.Scroll) continue
                                    if (!event.keyboardModifiers.isCtrlPressed) continue
                                    val change = event.changes.firstOrNull() ?: continue
                                    val deltaY = change.scrollDelta.y
                                    if (deltaY == 0f) continue
                                    event.changes.forEach { it.consume() }
                                    val oldHourPx =
                                        with(density) { zoomState.scale.hourHeight(viewportHeight).toPx() }
                                    val newPx =
                                        zoomedHourHeightPx(
                                            currentHourPx = oldHourPx,
                                            scrollDeltaY = deltaY,
                                            fillPx = fillHourPx,
                                            maxPx = maxHourPx,
                                        )
                                    val target =
                                        anchoredScroll(
                                            scroll = scrollState.value.toFloat(),
                                            centroidY = change.position.y,
                                            oldHourPx = oldHourPx,
                                            newHourPx = newPx,
                                        )
                                    ctrlZooming = true
                                    zoomTargetScroll = target.roundToInt().coerceAtLeast(0)
                                    val newScale = zoomState.setCustom(with(density) { newPx.toDp() })
                                    if (!zoomState.hours.enabled) latestOnScaleChange(newScale)
                                    zoomGeneration++
                                }
                            }
                        }.verticalScroll(scrollState),
            ) {
                BoxWithConstraints(
                    modifier =
                        Modifier.fillMaxWidth().height(totalHeight),
                ) {
                    val minuteHeight = maxHeight / TIMELINE_MINUTE_SPAN.toFloat()
                    val columnGapTotal = TimelineColumnGap * (days.size - 1).coerceAtLeast(0)
                    val columnWidth =
                        (maxWidth - columnGapTotal) / days.size.coerceAtLeast(1).toFloat()
                    Row(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .onGloballyPositioned { dragController.gridCoordinates = it },
                        verticalAlignment = Alignment.Top,
                    ) {
                        days.forEachIndexed { index, day ->
                            if (index > 0) {
                                Box(
                                    Modifier
                                        .width(TimelineColumnGap)
                                        .fillMaxHeight()
                                        .background(MaterialTheme.colorScheme.background),
                                )
                            }
                            DayColumn(
                                day = day,
                                events = events,
                                calendars = calendars,
                                selectedEventId = selectedEventId,
                                onSelectEvent = onSelectEvent,
                                hourHeight = hourHeight,
                                onEditEvent = onEditEvent,
                                onDuplicateEvent = onDuplicateEvent,
                                onDeleteEvent = onDeleteEvent,
                                onCreateEventOn = onCreateEventOn,
                                canMutateCalendar = canMutateCalendar,
                                canDuplicate = canDuplicate,
                                dragToReschedule = dragToReschedule,
                                dragController = dragController,
                                onRescheduleEvent = onRescheduleEvent,
                                onBlockedReschedule = onBlockedReschedule,
                                showHourGrid = preferences.showHourGrid,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }
                    dragController.session?.let { activeSession ->
                        TimelineDragPreview(
                            session = activeSession,
                            calendars = calendars,
                            columnWidth = columnWidth,
                            minuteHeight = minuteHeight,
                            totalHeight = totalHeight,
                        )
                    }
                }
            }
        }
        CalendulaVerticalScrollbar(
            adapter = rememberScrollbarAdapter(scrollState),
            modifier =
                Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(vertical = 8.dp, horizontal = 2.dp),
        )
    }
}

@Composable
private fun TimelineDragPreview(
    session: TimelineDragSession,
    calendars: List<CalendarItem>,
    columnWidth: Dp,
    minuteHeight: Dp,
    totalHeight: Dp,
) {
    val color =
        session.event.colorOverride
            ?: calendars.firstOrNull { it.id == session.event.calendarId }?.color
            ?: Lavender
    val eventColors =
        calendarEventColors(
            color,
            isDarkPalette,
            LocalCalendulaPreferences.current.harmoniseCalendarColors,
        )
    val shape = timedBlockShape(continuesBefore = false, continuesAfter = false)
    val use24Hour = LocalUse24HourFormat.current
    val locale = LocalFormatLocale.current
    val timeLabel =
        formatMinuteOfDayRange(
            startMinute = session.targetStartMinute,
            endMinute = session.targetStartMinute + session.durationMinutes,
            use24Hour = use24Hour,
            locale = locale,
        )
    val xOffset = (columnWidth + TimelineColumnGap) * session.targetDayIndex.toFloat()
    val yOffset = minuteHeight * session.targetStartMinute.toFloat()
    val availableHeight = (totalHeight - yOffset).coerceAtLeast(0.dp)
    val blockHeight =
        (minuteHeight * session.durationMinutes.coerceAtLeast(DRAG_SNAP_MINUTES).toFloat())
            .coerceAtLeast(20.dp)
            .coerceAtMost(availableHeight)
    val compactPreview = (blockHeight - 2.dp) < 30.dp || (columnWidth - 2.dp) < 56.dp
    var lifted by remember(session.token) { mutableStateOf(false) }
    LaunchedEffect(session.token) { lifted = true }
    val liftSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val liftDpSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Dp>()
    val liftScale by
        animateFloatAsState(
            targetValue = if (lifted) 1.02f else 1.0f,
            animationSpec = liftSpec,
            label = "drag-lift-scale",
        )
    val liftElevation by
        animateDpAsState(
            targetValue = if (lifted) 8.dp else 1.dp,
            animationSpec = liftDpSpec,
            label = "drag-lift-elevation",
        )
    Box(
        modifier =
            Modifier
                .offset(x = xOffset, y = yOffset)
                .width(columnWidth)
                .height(blockHeight)
                .padding(horizontal = 1.dp, vertical = 1.dp),
    ) {
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        scaleX = liftScale
                        scaleY = liftScale
                        shadowElevation = liftElevation.toPx()
                        this.shape = shape
                        clip = false
                    }.clip(shape)
                    .background(eventColors.container)
                    .eventSelectionStroke(
                        selected = true,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
        ) {
            val blockMaxHeight = maxHeight
            val blockMaxWidth = maxWidth
            val showTimeInside = blockMaxHeight >= 30.dp && blockMaxWidth >= 56.dp
            val titleLines = if (blockMaxHeight < 48.dp) 1 else 2
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                Text(
                    displayEventTitle(session.event.title),
                    maxLines = titleLines,
                    overflow = TextOverflow.Clip,
                    style = MaterialTheme.typography.labelMedium.trimmedLines(),
                    color = eventColors.onContainer,
                )
                if (showTimeInside) {
                    Text(
                        timeLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        style =
                            MaterialTheme.typography.labelSmall
                                .eventTime()
                                .trimmedLines(),
                        color = eventColors.onContainer.eventTimeInk(),
                    )
                }
            }
        }
        if (compactPreview) {
            val pillOffsetY = if (yOffset >= 24.dp) -22.dp else blockHeight + 2.dp
            val alignRight = session.targetDayIndex >= 5
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 4.dp,
                modifier =
                    Modifier
                        .align(if (alignRight) Alignment.TopEnd else Alignment.TopStart)
                        .offset(y = pillOffsetY)
                        .wrapContentWidth(
                            align = if (alignRight) Alignment.End else Alignment.Start,
                            unbounded = true,
                        ),
            ) {
                Text(
                    timeLabel,
                    style =
                        MaterialTheme.typography.labelSmall
                            .eventTime()
                            .trimmedLines(),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun TimeGutter(
    hourHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val labelStyle = MaterialTheme.typography.labelSmall
    val use24Hour = LocalUse24HourFormat.current
    val locale = LocalFormatLocale.current
    val labelLift =
        with(LocalDensity.current) {
            (labelStyle.lineHeight.takeIf { it.isSp } ?: labelStyle.fontSize).toDp()
        } / 2
    Box(modifier.width(TimelineGutterWidth).padding(start = TimelineGutterInset)) {
        Column(Modifier.fillMaxWidth().height(hourHeight * TIMELINE_HOUR_COUNT)) {
            repeat(TIMELINE_HOUR_COUNT) { hour ->
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    if (hour > 0) {
                        Text(
                            formatClockHour(hour, use24Hour, locale),
                            style = labelStyle,
                            color = MutedInk,
                            modifier =
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .offset(y = -labelLift),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

private fun timelineTimeAt(
    y: Float,
    hourPx: Float,
): LocalTime {
    val minutes =
        if (hourPx > 0f) {
            ((y / hourPx) * 60f).toInt().coerceIn(0, 23 * 60 + 45)
        } else {
            16 * 60
        }
    val snapped = (minutes / 15) * 15
    return LocalTime.of(snapped / 60, snapped % 60)
}

private fun Modifier.onPrimaryTap(onTap: (Offset) -> Unit): Modifier =
    pointerInput(onTap) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!currentEvent.buttons.isPrimaryPressed) {
                waitForUpOrCancellation()
                return@awaitEachGesture
            }
            down.consume()
            val up = waitForUpOrCancellation() ?: return@awaitEachGesture
            up.consume()
            onTap(down.position)
        }
    }

@Composable
private fun DayColumn(
    day: LocalDate,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
    hourHeight: Dp,
    onEditEvent: (String) -> Unit = {},
    onDuplicateEvent: (String) -> Unit = {},
    onDeleteEvent: (String) -> Unit = {},
    onCreateEventOn: (LocalDate, LocalTime?) -> Unit = { _, _ -> },
    canMutateCalendar: (String) -> Boolean = { true },
    canDuplicate: Boolean = true,
    dragToReschedule: Boolean = true,
    dragController: TimelineDragController? = null,
    onRescheduleEvent: (CalendarEntry, LocalDate, LocalTime) -> Unit = { _, _, _ -> },
    onBlockedReschedule: (CalendarEntry, String) -> Unit = { _, _ -> },
    showHourGrid: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val hourPx = with(LocalDensity.current) { hourHeight.toPx() }
    val hourGridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
    var newEventMenuAnchor by remember(day) { mutableStateOf<Offset?>(null) }
    var newEventTime by remember(day) { mutableStateOf<LocalTime?>(null) }
    Box(
        modifier =
            modifier
                .clipToBounds()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .drawBehind {
                    if (showHourGrid) {
                        val hourHeightPx = hourHeight.toPx()
                        val strokeWidth = 1.dp.toPx()
                        for (hour in 1 until TIMELINE_HOUR_COUNT) {
                            val y = hourHeightPx * hour
                            drawLine(
                                color = hourGridColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = strokeWidth,
                            )
                        }
                    }
                }.onSecondaryClick { offset ->
                    newEventTime = timelineTimeAt(offset.y, hourPx)
                    newEventMenuAnchor = offset
                },
    ) {
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .onPrimaryTap { offset ->
                        onCreateEventOn(day, timelineTimeAt(offset.y, hourPx))
                    },
        )
        TimedEventsGrid(
            day = day,
            events = events,
            calendars = calendars,
            selectedEventId = selectedEventId,
            onSelectEvent = onSelectEvent,
            onEditEvent = onEditEvent,
            onDuplicateEvent = onDuplicateEvent,
            onDeleteEvent = onDeleteEvent,
            canMutateCalendar = canMutateCalendar,
            canDuplicate = canDuplicate,
            dragToReschedule = dragToReschedule,
            dragController = dragController,
            onRescheduleEvent = onRescheduleEvent,
            onBlockedReschedule = onBlockedReschedule,
            modifier = Modifier.fillMaxSize(),
        )
        if (day == LocalDate.now()) {
            NowLine(
                hourHeight = hourHeight,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        NewEventContextMenu(
            expanded = newEventMenuAnchor != null,
            onDismiss = { newEventMenuAnchor = null },
            onCreateEvent = { onCreateEventOn(day, newEventTime) },
            anchorOffset = newEventMenuAnchor ?: Offset.Zero,
        )
    }
}

@Composable
private fun DayHeader(
    day: LocalDate,
    today: LocalDate,
) {
    val isToday = day == today
    val locale = LocalFormatLocale.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Spacer(Modifier.width(TimelineGutterWidth))
        Column(
            modifier = Modifier.padding(start = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                formatWeekdayShort(day.dayOfWeek, locale),
                style = MaterialTheme.typography.labelSmall,
                color = MutedInk,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier.size(CalendulaTokens.DateSlotSize),
                contentAlignment = Alignment.Center,
            ) {
                if (isToday) {
                    Box(
                        modifier =
                            Modifier
                                .morphDay(day)
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            day.dayOfMonth.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                } else {
                    Text(
                        day.dayOfMonth.toString(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Normal,
                        color = Ink,
                        modifier = Modifier.morphDay(day),
                    )
                }
            }
        }
    }
}

@Composable
private fun DaySchedule(
    date: LocalDate,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
    onEditEvent: (String) -> Unit = {},
    onDuplicateEvent: (String) -> Unit = {},
    onDeleteEvent: (String) -> Unit = {},
    onCreateEventOn: (LocalDate, LocalTime?) -> Unit = { _, _ -> },
    canMutateCalendar: (String) -> Boolean = { true },
    canDuplicate: Boolean = true,
    dragToReschedule: Boolean = true,
    onRescheduleEvent: (CalendarEntry, LocalDate, LocalTime) -> Unit = { _, _, _ -> },
    onBlockedReschedule: (CalendarEntry, String) -> Unit = { _, _ -> },
    onPageBy: (Int) -> Unit = {},
    onTimelineScaleChange: (TimelineScale) -> Unit = {},
) {
    val today = LocalDate.now()
    val slideSpec = rememberCalendarSlideSpec()
    val fadeSpec = rememberCalendarFadeSpec()
    val outerMorph = LocalViewMorph.current
    Surface(color = MaterialTheme.colorScheme.background) {
        AnimatedContent(
            targetState = date,
            transitionSpec = {
                directionalSlideTransition(
                    forward = targetState.isAfter(initialState),
                    slideSpec = slideSpec,
                    fadeSpec = fadeSpec,
                    travelFraction = 6,
                )
            },
            label = "day-page",
        ) { shownDate ->
            val dayEvents = remember(events, shownDate) { events.filter { it.covers(shownDate) } }
            val dayTransition = transition
            val pageMorph =
                remember(outerMorph, dayTransition) {
                    outerMorph?.gated { dayTransition.targetState == EnterExitState.Visible }
                }
            WithViewMorph(pageMorph) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(end = 8.dp)
                        .timelinePaging(onPageBy = onPageBy),
                ) {
                    DayHeader(day = shownDate, today = today)
                    AllDayStrip(
                        days = listOf(shownDate),
                        events = dayEvents.filter(CalendarEntry::isAllDay),
                        calendars = calendars,
                        selectedEventId = selectedEventId,
                        onSelectEvent = onSelectEvent,
                        onEditEvent = onEditEvent,
                        onDuplicateEvent = onDuplicateEvent,
                        onDeleteEvent = onDeleteEvent,
                        canMutateCalendar = canMutateCalendar,
                        canDuplicate = canDuplicate,
                        maxRows = 4,
                    )
                    TimelineGrid(
                        days = listOf(shownDate),
                        events = dayEvents,
                        calendars = calendars,
                        selectedEventId = selectedEventId,
                        onSelectEvent = onSelectEvent,
                        onEditEvent = onEditEvent,
                        onDuplicateEvent = onDuplicateEvent,
                        onDeleteEvent = onDeleteEvent,
                        onCreateEventOn = onCreateEventOn,
                        canMutateCalendar = canMutateCalendar,
                        canDuplicate = canDuplicate,
                        dragToReschedule = dragToReschedule,
                        onRescheduleEvent = onRescheduleEvent,
                        onBlockedReschedule = onBlockedReschedule,
                        onTimelineScaleChange = onTimelineScaleChange,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun TimedEventsGrid(
    day: LocalDate,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
    onEditEvent: (String) -> Unit = {},
    onDuplicateEvent: (String) -> Unit = {},
    onDeleteEvent: (String) -> Unit = {},
    canMutateCalendar: (String) -> Boolean = { true },
    canDuplicate: Boolean = true,
    dragToReschedule: Boolean = true,
    dragController: TimelineDragController? = null,
    onRescheduleEvent: (CalendarEntry, LocalDate, LocalTime) -> Unit = { _, _, _ -> },
    onBlockedReschedule: (CalendarEntry, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val dayRanges = events.mapNotNull { it.timedRangeOn(day) }
    val placements = remember(dayRanges) { layoutTimedEvents(dayRanges) }
    val use24Hour = LocalUse24HourFormat.current
    val locale = LocalFormatLocale.current
    val activeSession = dragController?.session
    BoxWithConstraints(modifier) {
        val minuteHeight = maxHeight / TIMELINE_MINUTE_SPAN.toFloat()
        placements.forEach { placement ->
            val laneWidth = maxWidth / placement.laneCount.toFloat()
            val top = minuteHeight * placement.startMinute.toFloat()
            val availableHeight = maxHeight - top
            val blockHeight =
                (minuteHeight * (placement.endMinute - placement.startMinute).toFloat())
                    .coerceAtLeast(20.dp)
                    .coerceAtMost(availableHeight)
            val event = placement.value
            key(event.id, day) {
                val canEdit = canMutateCalendar(event.calendarId)
                val isBeingDragged =
                    activeSession != null &&
                        activeSession.event.id == event.id &&
                        activeSession.originDate == day
                val dragEnabled =
                    dragController != null &&
                        canDragEntry(
                            event = event,
                            canMutateCalendar = canEdit,
                            dragToReschedule = dragToReschedule,
                        )
                EventCard(
                    event = event,
                    color =
                        event.colorOverride
                            ?: calendars.firstOrNull { it.id == event.calendarId }?.color
                            ?: Lavender,
                    selected = event.id == selectedEventId,
                    onClick = { onSelectEvent(event.id) },
                    timeLabel =
                        if (placement.laneCount > 1) {
                            null
                        } else {
                            formatMinuteOfDayRange(
                                startMinute = placement.startMinute,
                                endMinute = placement.endMinute,
                                use24Hour = use24Hour,
                                locale = locale,
                            )
                        },
                    continuesBefore = day.isAfter(event.date),
                    continuesAfter = day.isBefore(event.endDate),
                    canEdit = canEdit,
                    canDuplicate = canDuplicate,
                    onEdit = { onEditEvent(event.id) },
                    onDuplicate = { onDuplicateEvent(event.id) },
                    onDelete = { onDeleteEvent(event.id) },
                    dragEnabled = dragEnabled,
                    isBeingDragged = isBeingDragged,
                    dragController = dragController,
                    onRescheduleEvent = onRescheduleEvent,
                    onBlockedReschedule = onBlockedReschedule,
                    modifier =
                        Modifier
                            .offset(x = laneWidth * placement.lane, y = top)
                            .morphEvent(event.id, day)
                            .width(laneWidth)
                            .height(blockHeight)
                            .padding(horizontal = 1.dp, vertical = 1.dp),
                )
            }
        }
    }
}

private fun CalendarEntry.timedRangeOn(day: LocalDate): TimedEventRange<CalendarEntry>? {
    if (isAllDay || day.isBefore(date) || day.isAfter(endDate)) return null
    val startMinute =
        if (day == date) {
            start.hour * 60 + start.minute
        } else {
            TIMELINE_START_MINUTE
        }
    val endMinute =
        if (day == endDate) {
            end.hour * 60 + end.minute
        } else {
            TIMELINE_END_MINUTE
        }
    if (day.isAfter(date) && day == endDate && endMinute == 0) return null
    if (endMinute < startMinute) return null
    return TimedEventRange(
        this,
        startMinute.coerceIn(TIMELINE_START_MINUTE, TIMELINE_END_MINUTE),
        endMinute.coerceIn(TIMELINE_START_MINUTE, TIMELINE_END_MINUTE),
    )
}

internal fun CalendarEntry.covers(day: LocalDate): Boolean = !day.isBefore(date) && !day.isAfter(endDate)

internal fun CalendarEntry.hasEnded(now: LocalDateTime = LocalDateTime.now()): Boolean {
    val today = now.toLocalDate()
    return if (isAllDay) {
        endDate.isBefore(today)
    } else {
        endDate.isBefore(today) ||
            (endDate == today && !end.isAfter(now.toLocalTime()))
    }
}

@Composable
private fun EventCard(
    event: CalendarEntry,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    timeLabel: String? = null,
    continuesBefore: Boolean = false,
    continuesAfter: Boolean = false,
    canEdit: Boolean = true,
    canDuplicate: Boolean = true,
    onEdit: () -> Unit = {},
    onDuplicate: () -> Unit = {},
    onDelete: () -> Unit = {},
    dragEnabled: Boolean = false,
    isBeingDragged: Boolean = false,
    dragController: TimelineDragController? = null,
    onRescheduleEvent: (CalendarEntry, LocalDate, LocalTime) -> Unit = { _, _, _ -> },
    onBlockedReschedule: (CalendarEntry, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val preferences = LocalCalendulaPreferences.current
    val eventColors =
        calendarEventColors(
            color,
            isDarkPalette,
            preferences.harmoniseCalendarColors,
        )
    val dimmed = preferences.dimCompletedEvents && event.hasEnded(LocalCalendulaNow.current)
    val shape = timedBlockShape(continuesBefore = continuesBefore, continuesAfter = continuesAfter)
    var menuAnchor by remember(event.id) { mutableStateOf<Offset?>(null) }
    val heldSession = remember(event.id) { arrayOfNulls<TimelineDragSession>(1) }
    val dragModifier =
        Modifier.timelineDragSource(
            enabled = dragEnabled && dragController != null,
            key = Triple(event.id, event.date, event.start),
            onPickUp = { pointerInRoot ->
                val session = dragController?.begin(event, pointerInRoot)
                heldSession[0] = session
                if (session != null) TimelinePickUpResult.Drag else TimelinePickUpResult.None
            },
            onMove = { pointerInRoot ->
                val session = heldSession[0] ?: return@timelineDragSource
                dragController?.move(session, pointerInRoot)
            },
            onDrop = {
                val session = heldSession[0]
                heldSession[0] = null
                val result = session?.let { dragController?.finish(it) }
                if (result != null) {
                    onRescheduleEvent(result.first, result.second, result.third)
                }
            },
            onCancel = {
                val session = heldSession[0]
                heldSession[0] = null
                if (session != null && dragController?.session?.token === session.token) {
                    dragController.cancel()
                }
            },
            isActiveSession = {
                val session = heldSession[0]
                session != null && dragController?.session?.token === session.token
            },
        )
    Box(
        modifier =
            modifier
                .then(
                    if (isBeingDragged) {
                        Modifier.alpha(TIMELINE_DRAG_GHOST_ALPHA)
                    } else {
                        Modifier
                    },
                ).alpha(if (dimmed) 0.5f else 1f),
    ) {
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(eventColors.container)
                    .eventSelectionStroke(
                        selected = selected,
                        color = MaterialTheme.colorScheme.onSurface,
                        continuesTop = continuesBefore,
                        continuesBottom = continuesAfter,
                    ).then(dragModifier)
                    .clickable(onClick = onClick)
                    .onSecondaryClick { menuAnchor = it },
        ) {
            val blockMaxHeight = maxHeight
            val showTime = blockMaxHeight >= 32.dp && timeLabel != null
            val titleLines = ((blockMaxHeight - 4.dp) / 16.dp).toInt().minus(if (showTime) 1 else 0).coerceAtLeast(1)
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                Text(
                    displayEventTitle(event.title),
                    maxLines = titleLines,
                    overflow = TextOverflow.Clip,
                    style = MaterialTheme.typography.labelMedium.trimmedLines(),
                    color = eventColors.onContainer,
                )
                if (showTime) {
                    Text(
                        timeLabel.orEmpty(),
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        style =
                            MaterialTheme.typography.labelSmall
                                .eventTime()
                                .trimmedLines(),
                        color = eventColors.onContainer.eventTimeInk(),
                    )
                }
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

/**
 * Draws a crisp selection border inside the chip's clip on non-cut edges only,
 * bleeding cut edges past the clip so continuations stay open.
 */
internal fun Modifier.eventSelectionStroke(
    selected: Boolean,
    color: Color,
    continuesStart: Boolean = false,
    continuesEnd: Boolean = false,
    continuesTop: Boolean = false,
    continuesBottom: Boolean = false,
    strokeWidth: Dp = 2.dp,
): Modifier =
    if (!selected) {
        this
    } else {
        drawWithContent {
            drawContent()
            val strokePx = strokeWidth.toPx()
            val radiusPx = CalendulaTokens.EventChipCorner.toPx()
            val bleed = radiusPx + strokePx
            val rtl = layoutDirection == LayoutDirection.Rtl
            val cutLeft = if (rtl) continuesEnd else continuesStart
            val cutRight = if (rtl) continuesStart else continuesEnd
            val left = if (cutLeft) -bleed else strokePx / 2f
            val top = if (continuesTop) -bleed else strokePx / 2f
            val right = if (cutRight) size.width + bleed else size.width - strokePx / 2f
            val bottom = if (continuesBottom) size.height + bleed else size.height - strokePx / 2f
            val innerRadius = (radiusPx - strokePx / 2f).coerceAtLeast(0f)
            if (right > left && bottom > top) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, top),
                    size = Size(right - left, bottom - top),
                    cornerRadius = CornerRadius(innerRadius),
                    style = Stroke(width = strokePx),
                )
            }
        }
    }
