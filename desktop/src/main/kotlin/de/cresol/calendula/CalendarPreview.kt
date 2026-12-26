package de.cresol.calendula

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

// Measure the calendar at desktop size before scaling it to fit its preview.
// The width limits keep labels readable and the height fits a six-week month.
internal fun calendarPreviewSize(windowWidth: Dp): DpSize =
    DpSize((windowWidth - MonthHorizontalPadding * 2).coerceIn(720.dp, 1200.dp), 720.dp)

private val previewCalendars =
    listOf(
        CalendarItem("work", "Work", CalendulaCalendarPalette.Blue, ""),
        CalendarItem("personal", "Personal", CalendulaCalendarPalette.Green, ""),
        CalendarItem("friends", "Friends", CalendulaCalendarPalette.Orange, ""),
    )

private fun previewEntries(today: LocalDate) =
    buildList {
        for (offset in -31..31) {
            val day = today.plusDays(offset.toLong())

            fun event(
                title: String,
                hour: Int,
                calendar: String,
            ) {
                val start = LocalTime.of(hour, 0)
                add(CalendarEntry("$calendar-$day", title, day, start, start.plusHours(1), calendar))
            }
            if (offset % 2 == 0) event("Planning", 9, "work")
            if (offset % 3 == 0) event("Lunch", 12, "friends")
            if (offset % 5 == 0) event("Walk", 15, "personal")
        }
    }

@Composable
internal fun CalendarPreview(
    view: CalendarView,
    preferences: CalendulaPreferences,
    weekStart: DayOfWeek,
    windowWidth: Dp,
) {
    val size = calendarPreviewSize(windowWidth)
    val ratio = size.width / size.height
    val heightLimit = if (useSetupColumns(windowWidth)) 420.dp else 300.dp
    val today = remember { LocalDate.now() }
    val entries = remember(today) { previewEntries(today) }
    val previewPreferences =
        preferences.copy(
            pastEventDisplay = PastEventDisplay.SHOW,
            timelineScale = TimelineScale.FitHours(8, 17),
            timelineHours = TimelineHours(),
        )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.widthIn(max = heightLimit * ratio + 20.dp).fillMaxWidth(),
    ) {
        BoxWithConstraints(
            modifier =
                Modifier
                    .padding(10.dp)
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .clipToBounds()
                    .clearAndSetSemantics {}
                    .focusProperties { canFocus = false },
            contentAlignment = Alignment.Center,
        ) {
            val scale = minOf(maxWidth / size.width, maxHeight / size.height)
            CompositionLocalProvider(
                LocalCalendulaPreferences provides previewPreferences,
                LocalWeekStart provides weekStart,
            ) {
                key(view, preferences.monthViewStyle) {
                    Box(Modifier.requiredSize(size).scale(scale)) {
                        if (view == CalendarView.MONTH) {
                            MonthSchedule(
                                date = today,
                                events = entries,
                                calendars = previewCalendars,
                                selectedEventId = null,
                                onSelectEvent = {},
                                onSelectDate = {},
                                panelWidthDp = preferences.monthDayPanelWidthDp,
                                initialPopupDay = today.takeIf { preferences.monthViewStyle == MonthViewStyle.POPUP },
                            )
                        } else {
                            CalendarCanvas(
                                date = today,
                                view = view,
                                events = entries,
                                calendars = previewCalendars,
                                selectedEventId = null,
                                onSelectDate = {},
                                onSelectEvent = {},
                                dragToReschedule = false,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
            // Keep pointer input out of the miniature while allowing the page to scroll.
            Box(Modifier.matchParentSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } })
        }
    }
}
