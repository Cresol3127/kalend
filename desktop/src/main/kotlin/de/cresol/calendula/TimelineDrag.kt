package de.cresol.calendula

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.floor
import kotlin.math.roundToInt

internal const val TIMELINE_MINUTES_PER_DAY = 24 * 60
internal const val DRAG_SNAP_MINUTES = 15
internal const val DRAG_HOLD_TIMEOUT_MILLIS = 250L
internal const val TIMELINE_DRAG_GHOST_ALPHA = 0.35f
internal const val BLOCKED_RECURRING_RESCHEDULE_REASON =
    "Moving a single occurrence of a recurring event isn't supported yet."

private val DragPickupTolerance = 6.dp
private val DragAutoScrollEdge = 48.dp
private val DragAutoScrollStep = 14.dp
private val DragAutoScrollMoveThreshold = 2.dp

internal enum class TimelinePickUpResult {
    None,
    Drag,
    BlockedHold,
}

internal data class TimelineDragSession(
    val token: Any = Any(),
    val event: CalendarEntry,
    val originDate: LocalDate,
    val originStartMinute: Int,
    val durationMinutes: Int,
    val targetDate: LocalDate,
    val targetDayIndex: Int,
    val targetStartMinute: Int,
) {
    val targetEndMinute: Int
        get() = targetStartMinute + durationMinutes
}

internal fun snapDragMinutes(
    rawMinutes: Float,
    snapMinutes: Int = DRAG_SNAP_MINUTES,
): Int {
    if (!rawMinutes.isFinite()) return 0
    if (snapMinutes <= 0) return rawMinutes.roundToInt()
    return (rawMinutes / snapMinutes.toFloat()).roundToInt() * snapMinutes
}

internal fun clampDragStart(
    startMinute: Int,
    durationMinutes: Int,
    dayStartMinute: Int = 0,
    dayEndMinute: Int = TIMELINE_MINUTES_PER_DAY,
): Int {
    val safeDuration = durationMinutes.coerceAtLeast(0)
    val maxStart = (dayEndMinute - safeDuration).coerceAtLeast(dayStartMinute)
    return startMinute.coerceIn(dayStartMinute, maxStart)
}

internal fun dragTargetDayIndex(
    pointerX: Float,
    contentStartX: Float,
    columnWidthPx: Float,
    columnGapPx: Float,
    dayCount: Int,
): Int {
    if (dayCount <= 1 || columnWidthPx <= 0f) return 0
    val safeGap = columnGapPx.coerceAtLeast(0f)
    val pitch = (columnWidthPx + safeGap).coerceAtLeast(1f)
    val localX = pointerX - contentStartX
    return floor((localX + safeGap / 2f) / pitch).toInt().coerceIn(0, dayCount - 1)
}

internal fun dragTargetMinutes(
    originStartMinute: Int,
    deltaY: Float,
    scrollDeltaPx: Float,
    minuteHeightPx: Float,
    durationMinutes: Int,
): Int {
    if (minuteHeightPx <= 0f) return clampDragStart(originStartMinute, durationMinutes)
    val deltaMinutes = (deltaY + scrollDeltaPx) / minuteHeightPx
    val snappedDelta = snapDragMinutes(deltaMinutes)
    return clampDragStart(originStartMinute + snappedDelta, durationMinutes)
}

internal fun isRecurringOccurrence(event: CalendarEntry): Boolean {
    val domainEvent = event.domainEvent ?: return false
    return domainEvent.recurrenceRule != null ||
        domainEvent.recurrenceId != null ||
        domainEvent.exceptionDates.isNotEmpty()
}

internal fun canDragEntry(
    event: CalendarEntry,
    canMutateCalendar: Boolean,
    dragToReschedule: Boolean,
): Boolean =
    dragToReschedule &&
        !event.isAllDay &&
        event.date == event.endDate &&
        !event.isUnsavedDraft &&
        event.domainEvent != null &&
        canMutateCalendar

internal fun autoScrollStepPx(
    pointerY: Float,
    viewportTop: Float,
    viewportBottom: Float,
    edgePx: Float,
    maxStepPx: Float,
): Float {
    if (edgePx <= 0f || maxStepPx <= 0f || viewportBottom <= viewportTop) return 0f
    val fromTop = pointerY - viewportTop
    val fromBottom = viewportBottom - pointerY
    return when {
        fromTop < edgePx && fromTop <= fromBottom ->
            -((edgePx - fromTop) / edgePx).coerceIn(0f, 1f) * maxStepPx
        fromBottom < edgePx ->
            ((edgePx - fromBottom) / edgePx).coerceIn(0f, 1f) * maxStepPx
        else -> 0f
    }
}

@Stable
internal class TimelineDragController {
    var session: TimelineDragSession? by mutableStateOf(null)
        private set

    var pointerMoved: Boolean by mutableStateOf(false)
        private set

    var days: List<LocalDate> = emptyList()
    var scrollState: ScrollState? = null
    var viewportCoordinates: LayoutCoordinates? = null
    var gridCoordinates: LayoutCoordinates? = null
    var minuteHeightPx: Float = 0f
    var columnGapPx: Float = 0f
    var autoScrollEdgePx: Float = 0f
    var autoScrollMaxStepPx: Float = 0f
    var autoScrollMoveThresholdPx: Float = 0f

    private var pickupPointerInRoot: Offset = Offset.Zero
    private var currentPointerInRoot: Offset = Offset.Zero
    private var pickupScrollPx: Float = 0f

    fun begin(
        event: CalendarEntry,
        pointerInRoot: Offset,
    ): TimelineDragSession? {
        val activeDays = days
        if (activeDays.isEmpty()) return null
        val originStartMinute = event.start.hour * 60 + event.start.minute
        val originEndMinute = event.end.hour * 60 + event.end.minute
        val durationMinutes = (originEndMinute - originStartMinute).coerceAtLeast(0)
        val clampedOriginStart = clampDragStart(originStartMinute, durationMinutes)
        val originDayIndex = activeDays.indexOf(event.date).takeIf { it >= 0 } ?: 0

        pickupPointerInRoot = pointerInRoot
        currentPointerInRoot = pointerInRoot
        pickupScrollPx = scrollState?.value?.toFloat() ?: 0f
        pointerMoved = false

        val created =
            TimelineDragSession(
                token = Any(),
                event = event,
                originDate = event.date,
                originStartMinute = clampedOriginStart,
                durationMinutes = durationMinutes,
                targetDate = activeDays[originDayIndex],
                targetDayIndex = originDayIndex,
                targetStartMinute = clampedOriginStart,
            )
        session = created
        recompute()
        return session
    }

    fun move(
        expected: TimelineDragSession,
        pointerInRoot: Offset,
    ) {
        if (session?.token !== expected.token) return
        currentPointerInRoot = pointerInRoot
        if (!pointerMoved &&
            (pointerInRoot - pickupPointerInRoot).getDistance() > autoScrollMoveThresholdPx
        ) {
            pointerMoved = true
        }
        recompute()
    }

    fun finish(expected: TimelineDragSession): Triple<CalendarEntry, LocalDate, LocalTime>? {
        val active = session?.takeIf { it.token === expected.token } ?: return null
        cancel()
        if (active.targetDate == active.originDate &&
            active.targetStartMinute == active.originStartMinute
        ) {
            return null
        }
        val clampedStart = active.targetStartMinute.coerceIn(0, TIMELINE_MINUTES_PER_DAY - 1)
        val newStartTime = LocalTime.of(clampedStart / 60, clampedStart % 60)
        return Triple(active.event, active.targetDate, newStartTime)
    }

    fun cancel() {
        session = null
        pointerMoved = false
    }

    fun recompute() {
        val current = session ?: return
        val activeDays = days
        if (activeDays.isEmpty()) return

        val currentScrollPx = scrollState?.value?.toFloat() ?: pickupScrollPx
        val scrollDeltaPx = currentScrollPx - pickupScrollPx
        val deltaY = currentPointerInRoot.y - pickupPointerInRoot.y
        val targetStartMinute =
            dragTargetMinutes(
                originStartMinute = current.originStartMinute,
                deltaY = deltaY,
                scrollDeltaPx = scrollDeltaPx,
                minuteHeightPx = minuteHeightPx,
                durationMinutes = current.durationMinutes,
            )

        val targetDayIndex =
            if (activeDays.size <= 1) {
                0
            } else {
                val grid = gridCoordinates?.takeIf { it.isAttached }
                if (grid == null) {
                    current.targetDayIndex
                } else {
                    val contentWidthPx = grid.size.width.toFloat()
                    val gapTotal = columnGapPx * (activeDays.size - 1)
                    val columnWidthPx = (contentWidthPx - gapTotal) / activeDays.size.toFloat()
                    dragTargetDayIndex(
                        pointerX = currentPointerInRoot.x,
                        contentStartX = grid.positionInRoot().x,
                        columnWidthPx = columnWidthPx,
                        columnGapPx = columnGapPx,
                        dayCount = activeDays.size,
                    )
                }
            }
        val targetDate = activeDays[targetDayIndex]
        if (targetStartMinute != current.targetStartMinute ||
            targetDayIndex != current.targetDayIndex ||
            targetDate != current.targetDate
        ) {
            session =
                current.copy(
                    targetDate = targetDate,
                    targetDayIndex = targetDayIndex,
                    targetStartMinute = targetStartMinute,
                )
        }
    }

    suspend fun runAutoScroll() {
        val scroll = scrollState ?: return
        while (session != null && pointerMoved) {
            val initialStep = withFrameNanos { edgeScrollStep() }
            if (initialStep == 0f) continue
            scroll.scroll(MutatePriority.UserInput) {
                while (session != null && pointerMoved) {
                    val step = edgeScrollStep()
                    if (step == 0f) break
                    val consumed = scrollBy(step)
                    if (consumed != 0f) {
                        recompute()
                    }
                    withFrameNanos { }
                }
            }
        }
    }

    private fun edgeScrollStep(): Float {
        val viewport = viewportCoordinates?.takeIf { it.isAttached } ?: return 0f
        val bounds = viewport.boundsInRoot()
        return autoScrollStepPx(
            pointerY = currentPointerInRoot.y,
            viewportTop = bounds.top,
            viewportBottom = bounds.bottom,
            edgePx = autoScrollEdgePx,
            maxStepPx = autoScrollMaxStepPx,
        )
    }
}

@Composable
internal fun rememberTimelineDragController(
    scrollState: ScrollState,
    days: List<LocalDate>,
    minuteHeightPx: Float,
    columnGapPx: Float,
): TimelineDragController {
    val controller = remember { TimelineDragController() }
    val density = LocalDensity.current
    val edgePx = with(density) { DragAutoScrollEdge.toPx() }
    val maxStepPx = with(density) { DragAutoScrollStep.toPx() }
    val moveThresholdPx = with(density) { DragAutoScrollMoveThreshold.toPx() }
    SideEffect {
        controller.scrollState = scrollState
        controller.days = days
        controller.minuteHeightPx = minuteHeightPx
        controller.columnGapPx = columnGapPx
        controller.autoScrollEdgePx = edgePx
        controller.autoScrollMaxStepPx = maxStepPx
        controller.autoScrollMoveThresholdPx = moveThresholdPx
        if (controller.session != null) {
            controller.recompute()
        }
    }
    return controller
}

@Composable
internal fun TimelineAutoScrollEffect(dragController: TimelineDragController) {
    val activeToken = dragController.session?.token
    val moved = dragController.pointerMoved
    LaunchedEffect(activeToken, moved) {
        if (activeToken != null && moved) {
            dragController.runAutoScroll()
        }
    }
    LaunchedEffect(activeToken, dragController.scrollState) {
        val scroll = dragController.scrollState ?: return@LaunchedEffect
        if (activeToken != null) {
            snapshotFlow { scroll.value }.collect {
                dragController.recompute()
            }
        }
    }
}

@Composable
internal fun Modifier.timelineDragSource(
    enabled: Boolean,
    key: Any?,
    onPickUp: (pointerInRoot: Offset) -> TimelinePickUpResult,
    onMove: (pointerInRoot: Offset) -> Unit,
    onDrop: () -> Unit,
    onCancel: () -> Unit,
    isActiveSession: () -> Boolean,
): Modifier {
    if (!enabled) return this
    val tolerancePx = with(LocalDensity.current) { DragPickupTolerance.toPx() }
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val currentPickUp by rememberUpdatedState(onPickUp)
    val currentMove by rememberUpdatedState(onMove)
    val currentDrop by rememberUpdatedState(onDrop)
    val currentCancel by rememberUpdatedState(onCancel)
    val currentIsActive by rememberUpdatedState(isActiveSession)

    return this
        .onGloballyPositioned { coordinates[0] = it }
        .pointerInput(key) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val downButtons = currentEvent.buttons
                if (downButtons.isSecondaryPressed || downButtons.isTertiaryPressed) {
                    return@awaitEachGesture
                }
                if (down.type == PointerType.Mouse && !downButtons.isPrimaryPressed) {
                    return@awaitEachGesture
                }

                val origin = down.position
                val initialLayout = coordinates[0]?.takeIf { it.isAttached } ?: return@awaitEachGesture
                var latestPointerInRoot = initialLayout.localToRoot(origin)

                val aborted =
                    withTimeoutOrNull(DRAG_HOLD_TIMEOUT_MILLIS) {
                        var done = false
                        while (!done) {
                            val main = awaitPointerEvent()
                            val change = main.changes.firstOrNull { it.id == down.id }
                            val distance = change?.let { (it.position - origin).getDistance() } ?: 0f
                            val buttons = main.buttons
                            if (change == null ||
                                !change.pressed ||
                                main.changes.count { it.pressed } > 1 ||
                                buttons.isSecondaryPressed ||
                                buttons.isTertiaryPressed ||
                                distance > tolerancePx
                            ) {
                                done = true
                            } else {
                                coordinates[0]?.takeIf { it.isAttached }?.let {
                                    latestPointerInRoot = it.localToRoot(change.position)
                                }
                                if (awaitPointerEvent(PointerEventPass.Final).changes.any { it.isConsumed }) {
                                    done = true
                                }
                            }
                        }
                        true
                    }
                if (aborted == true) return@awaitEachGesture

                val pickUp = currentPickUp(latestPointerInRoot)
                if (pickUp == TimelinePickUpResult.None) return@awaitEachGesture

                var dropped = false
                var cancelledExternally = false
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed) break

                        if (event.buttons.isSecondaryPressed) {
                            event.changes.forEach { it.consume() }
                            if (!cancelledExternally && pickUp == TimelinePickUpResult.Drag) {
                                currentCancel()
                                cancelledExternally = true
                            }
                            if (!change.pressed) break
                            continue
                        }

                        if (!change.pressed) {
                            change.consume()
                            if (pickUp == TimelinePickUpResult.Drag &&
                                !cancelledExternally &&
                                currentIsActive()
                            ) {
                                dropped = true
                            }
                            break
                        }

                        if (event.changes.count { it.pressed } > 1) {
                            event.changes.forEach { it.consume() }
                            break
                        }

                        change.consume()
                        if (pickUp == TimelinePickUpResult.BlockedHold || cancelledExternally) {
                            continue
                        }

                        if (!currentIsActive()) {
                            cancelledExternally = true
                            continue
                        }

                        coordinates[0]?.takeIf { it.isAttached }?.let {
                            currentMove(it.localToRoot(change.position))
                        }
                    }
                } finally {
                    if (pickUp == TimelinePickUpResult.Drag && !cancelledExternally) {
                        if (dropped) {
                            currentDrop()
                        } else {
                            currentCancel()
                        }
                    }
                }
            }
        }
}
