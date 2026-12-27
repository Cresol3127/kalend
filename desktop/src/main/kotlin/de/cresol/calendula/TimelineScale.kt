package de.cresol.calendula

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt

internal const val FIT_DAY_MIN_HOUR_HEIGHT_DP = 24f
internal const val FIT_DAY_MAX_HOUR_HEIGHT_DP = 96f
internal const val MAX_TIMELINE_HOUR_HEIGHT_DP = 240f
internal const val MIN_TIMELINE_CUSTOM_HOUR_HEIGHT_DP = 1f
internal const val TIMELINE_HOURS_MIN_SPAN = 2
internal const val TIMELINE_HOURS_DEFAULT_START = 7
internal const val TIMELINE_HOURS_DEFAULT_END = 22
internal const val PAGE_SWIPE_THRESHOLD_PX = 64f
internal const val TRACKPAD_PAGE_THRESHOLD_PX = 80f
internal const val SCROLL_PAGE_THRESHOLD_UNITS = 1.2f
internal const val DISCRETE_WHEEL_STEP_UNITS = 0.95f
internal const val SCROLL_PAGE_COOLDOWN_MS = 320L
internal const val SCROLL_IDLE_RESET_MS = 400L

internal sealed interface TimelineScale {
    val label: String
    val summary: String

    data object FitDay : TimelineScale {
        override val label = "Fit whole day"
        override val summary = "All 24 hours on one screen, no scrolling"
    }

    data object Compact : TimelineScale {
        override val label = "Compact"
        override val summary = "More hours per screen, smaller blocks"
    }

    data object Regular : TimelineScale {
        override val label = "Regular"
        override val summary = "The standard spacing"
    }

    data object Comfortable : TimelineScale {
        override val label = "Comfortable"
        override val summary = "Roomier blocks, more scrolling"
    }

    data class Custom(
        val hourHeight: Dp,
    ) : TimelineScale {
        override val label = "Custom"
        override val summary = "The height you pinched the timeline to"
    }

    data class FitHours(
        val startHour: Int,
        val endHour: Int,
    ) : TimelineScale {
        override val label = "Visible hours"
        override val summary = "Fit a range of hours to the screen when week, multi-day or day view opens"
    }

    companion object {
        val presets: List<TimelineScale> = listOf(FitDay, Compact, Regular, Comfortable)

        fun custom(hourHeight: Dp): Custom =
            Custom(
                hourHeight.coerceIn(
                    MIN_TIMELINE_CUSTOM_HOUR_HEIGHT_DP.dp,
                    MAX_TIMELINE_HOUR_HEIGHT_DP.dp,
                ),
            )
    }
}

internal fun fillHourHeight(viewportHeight: Dp): Dp = viewportHeight / 24f

internal fun TimelineScale.hourHeight(viewportHeight: Dp): Dp {
    val fill = fillHourHeight(viewportHeight)
    return when (this) {
        TimelineScale.FitDay ->
            (viewportHeight / 24f).coerceIn(FIT_DAY_MIN_HOUR_HEIGHT_DP.dp, FIT_DAY_MAX_HOUR_HEIGHT_DP.dp)
        TimelineScale.Compact -> 40.dp
        TimelineScale.Regular -> 56.dp
        TimelineScale.Comfortable -> 80.dp
        is TimelineScale.Custom ->
            hourHeight.coerceAtMost(MAX_TIMELINE_HOUR_HEIGHT_DP.dp).coerceAtLeast(fill)
        is TimelineScale.FitHours -> {
            val span = (endHour - startHour).coerceIn(1, 24)
            (viewportHeight / span.toFloat())
                .coerceAtMost(MAX_TIMELINE_HOUR_HEIGHT_DP.dp)
                .coerceAtLeast(fill)
        }
    }
}

internal fun TimelineScale.storageValue(): String =
    when (this) {
        TimelineScale.FitDay -> "FitDay"
        TimelineScale.Compact -> "Compact"
        TimelineScale.Regular -> "Regular"
        TimelineScale.Comfortable -> "Comfortable"
        is TimelineScale.Custom -> "custom:${hourHeight.value}"
        is TimelineScale.FitHours -> "hours:$startHour-$endHour"
    }

internal fun parseTimelineScale(stored: String?): TimelineScale? {
    val value = stored?.trim().orEmpty()
    if (value.isEmpty()) return null
    return when {
        value.equals("FitDay", ignoreCase = true) -> TimelineScale.FitDay
        value.equals("Compact", ignoreCase = true) -> TimelineScale.Compact
        value.equals("Regular", ignoreCase = true) -> TimelineScale.Regular
        value.equals("Comfortable", ignoreCase = true) -> TimelineScale.Comfortable
        value.startsWith("custom:", ignoreCase = true) -> {
            val dp = value.substringAfter(':').toFloatOrNull() ?: return null
            if (!dp.isFinite() || dp <= 0f) return null
            TimelineScale.custom(dp.dp)
        }
        value.startsWith("hours:", ignoreCase = true) -> {
            val range = value.substringAfter(':').split('-')
            if (range.size != 2) return null
            val start = range[0].toIntOrNull() ?: return null
            val end = range[1].toIntOrNull() ?: return null
            val hours = TimelineHours.of(enabled = true, startHour = start, endHour = end)
            TimelineScale.FitHours(hours.startHour, hours.endHour)
        }
        else -> null
    }
}

internal data class TimelineHours(
    val enabled: Boolean = false,
    val startHour: Int = TIMELINE_HOURS_DEFAULT_START,
    val endHour: Int = TIMELINE_HOURS_DEFAULT_END,
) {
    companion object {
        fun of(
            enabled: Boolean,
            startHour: Int,
            endHour: Int,
        ): TimelineHours {
            val safeEnd = endHour.coerceIn(TIMELINE_HOURS_MIN_SPAN, 24)
            val safeStart = startHour.coerceIn(0, safeEnd - TIMELINE_HOURS_MIN_SPAN)
            return TimelineHours(enabled, safeStart, safeEnd)
        }

        fun startOptions(endHour: Int): List<Int> {
            val safeEnd = endHour.coerceIn(TIMELINE_HOURS_MIN_SPAN, 24)
            return (0..safeEnd - TIMELINE_HOURS_MIN_SPAN).toList()
        }

        fun endOptions(startHour: Int): List<Int> {
            val safeStart = startHour.coerceIn(0, 22)
            return (safeStart + TIMELINE_HOURS_MIN_SPAN..24).toList()
        }
    }
}

internal fun startHourScroll(
    maxValue: Int,
    viewportPx: Float,
    startHour: Int,
    hourPx: Float,
    clearancePx: Float = 0f,
): Int? {
    if (viewportPx <= 0f || maxValue < 0 || maxValue == Int.MAX_VALUE) return null
    val laidOutHourPx = (maxValue + viewportPx - clearancePx) / 24f
    if (abs(laidOutHourPx - hourPx) > 1f) return null
    return (startHour * laidOutHourPx).roundToInt().coerceIn(0, maxValue)
}

internal fun pinchedHourHeightPx(
    targetPx: Float,
    fillPx: Float,
    maxPx: Float,
): Float =
    targetPx
        .roundToInt()
        .toFloat()
        .coerceAtMost(floor(maxPx))
        .coerceAtLeast(fillPx)

internal fun anchoredScroll(
    scroll: Float,
    centroidY: Float,
    oldHourPx: Float,
    newHourPx: Float,
): Float {
    if (oldHourPx <= 0f) return scroll
    return ((scroll + centroidY) / oldHourPx) * newHourPx - centroidY
}

internal fun zoomFactorForWheel(scrollDeltaY: Float): Float {
    if (!scrollDeltaY.isFinite() || scrollDeltaY == 0f) return 1f
    return exp((-scrollDeltaY).coerceIn(-10f, 10f) * 0.12f)
}

internal fun zoomedHourHeightPx(
    currentHourPx: Float,
    scrollDeltaY: Float,
    fillPx: Float,
    maxPx: Float,
): Float =
    pinchedHourHeightPx(
        targetPx = currentHourPx * zoomFactorForWheel(scrollDeltaY),
        fillPx = fillPx,
        maxPx = maxPx,
    )

internal fun accumulatePageSwipe(
    accumulatedPx: Float,
    deltaPx: Float,
    thresholdPx: Float,
): Pair<Float, Int> {
    if (!deltaPx.isFinite() || thresholdPx <= 0f) return accumulatedPx to 0
    val total = accumulatedPx + deltaPx
    return when {
        total <= -thresholdPx -> 0f to 1
        total >= thresholdPx -> 0f to -1
        else -> total to 0
    }
}

/**
 * Picks the scroll delta axis that should drive horizontal page navigation.
 * Requires horizontal dominance (`|x| >= |y| * 1.15`) so diagonal vertical
 * scrolling on timelines never hijacks page flipping.
 */
internal fun resolveGridScrollDelta(
    scrollX: Float,
    scrollY: Float,
    shiftPressed: Boolean,
    allowVerticalScroll: Boolean,
): Float? =
    when {
        abs(scrollX) > 0.001f && abs(scrollX) >= abs(scrollY) * 1.15f -> scrollX
        shiftPressed && abs(scrollY) > 0.001f -> scrollY
        allowVerticalScroll && abs(scrollY) > 0.001f -> scrollY
        else -> null
    }

/**
 * Accumulates Compose Desktop scroll-wheel / trackpad `scrollDelta` units into a
 * single page step (`+1` for next, `-1` for previous, `0` if not yet past threshold).
 * A discrete mouse wheel notch (`|delta| >= 0.95`) triggers immediately; smooth
 * trackpad deltas accumulate until reaching [thresholdUnits].
 */
internal fun accumulateScrollPage(
    accumulatedUnits: Float,
    deltaUnits: Float,
    thresholdUnits: Float = SCROLL_PAGE_THRESHOLD_UNITS,
    discreteStepUnits: Float = DISCRETE_WHEEL_STEP_UNITS,
): Pair<Float, Int> {
    if (!deltaUnits.isFinite() || deltaUnits == 0f || thresholdUnits <= 0f) {
        return accumulatedUnits to 0
    }
    if (abs(deltaUnits) >= discreteStepUnits) {
        return 0f to if (deltaUnits > 0f) 1 else -1
    }
    val reset =
        if ((accumulatedUnits > 0f && deltaUnits < 0f) || (accumulatedUnits < 0f && deltaUnits > 0f)) {
            0f
        } else {
            accumulatedUnits
        }
    val total = reset + deltaUnits
    return when {
        total >= thresholdUnits -> 0f to 1
        total <= -thresholdUnits -> 0f to -1
        else -> total to 0
    }
}

@androidx.compose.runtime.Stable
internal class TimelineZoomState(
    initialScale: TimelineScale,
    initialHours: TimelineHours,
) {
    private var storedScale = initialScale
    var hours by mutableStateOf(initialHours)
        private set
    var scale by
        mutableStateOf(
            if (initialHours.enabled) {
                TimelineScale.FitHours(initialHours.startHour, initialHours.endHour)
            } else {
                initialScale
            },
        )
        private set

    fun adoptStored(stored: TimelineScale) {
        storedScale = stored
        if (!hours.enabled && scale != stored) scale = stored
    }

    fun adoptHours(updated: TimelineHours) {
        val wasEnabled = hours.enabled
        hours = updated
        scale =
            when {
                updated.enabled ->
                    TimelineScale.FitHours(updated.startHour, updated.endHour)
                wasEnabled || scale is TimelineScale.FitHours -> storedScale
                else -> scale
            }
    }

    fun setCustom(hourHeight: Dp): TimelineScale {
        val next = TimelineScale.custom(hourHeight)
        scale = next
        return next
    }
}
