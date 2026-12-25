package de.cresol.calendula

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private data class PreviewEvent(
    val title: String,
    val color: Color,
)

private fun previewEvents(day: LocalDate): List<PreviewEvent> {
    val seed = day.dayOfMonth
    return buildList {
        if (seed % 2 == 0 || day == LocalDate.now()) {
            add(PreviewEvent("Standup", CalendulaCalendarPalette.Green))
        }
        if (seed % 3 == 0 || day == LocalDate.now()) {
            add(PreviewEvent("Lunch", CalendulaCalendarPalette.Orange))
        }
        if (seed % 5 == 0) {
            add(PreviewEvent("Planning", CalendulaCalendarPalette.Blue))
        }
    }
}

@Composable
internal fun MonthStylePreview(
    style: MonthViewStyle,
    weekStart: DayOfWeek,
    showStartTimes: Boolean,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val locale = LocalFormatLocale.current
    val today = remember { LocalDate.now() }
    val month = YearMonth.from(today)
    val weeks = remember(month, weekStart, locale) { monthBlockDates(month, weekStart, locale) }
    val weekDays = remember(weekStart, locale) { weekDates(today, weekStart, locale).map(LocalDate::getDayOfWeek) }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.height(height),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(Modifier.fillMaxWidth()) {
                weekDays.forEach { day ->
                    Text(
                        day.getDisplayName(TextStyle.NARROW, locale),
                        modifier = Modifier.weight(1f),
                        fontSize = 7.sp,
                        color = MutedInk,
                        maxLines = 1,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when (style) {
                    MonthViewStyle.PAGES ->
                        MiniMonthGrid(
                            weeks = weeks,
                            month = month,
                            today = today,
                            showStartTimes = showStartTimes,
                            showMonthLabel = false,
                        )

                    MonthViewStyle.CONTINUOUS -> {
                        val nextMonth = month.plusMonths(1)
                        val nextWeeks =
                            remember(nextMonth, weekStart, locale) {
                                monthBlockDates(nextMonth, weekStart, locale)
                            }
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                formatMonthYear(month, locale),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            MiniMonthGrid(
                                weeks = weeks.take(3),
                                month = month,
                                today = today,
                                showStartTimes = showStartTimes,
                                showMonthLabel = false,
                                modifier = Modifier.fillMaxWidth().weight(1f),
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                formatMonthYear(nextMonth, locale),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Ink,
                            )
                            MiniMonthGrid(
                                weeks = nextWeeks.take(2),
                                month = nextMonth,
                                today = today,
                                showStartTimes = showStartTimes,
                                showMonthLabel = false,
                                modifier = Modifier.fillMaxWidth().weight(1f),
                            )
                        }
                    }

                    MonthViewStyle.DENSE -> {
                        val denseWeeks =
                            remember(month, weekStart, locale) {
                                denseWeekStarts(today, weekStart, locale, radiusMonths = 0)
                                    .take(6)
                                    .map { start -> List(7) { start.plusDays(it.toLong()) } }
                            }
                        MiniDenseGrid(
                            weeks = denseWeeks,
                            today = today,
                            showStartTimes = showStartTimes,
                        )
                    }

                    MonthViewStyle.SPLIT ->
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MiniMonthGrid(
                                weeks = weeks,
                                month = month,
                                today = today,
                                showStartTimes = false,
                                showMonthLabel = false,
                                dotsOnly = true,
                                modifier = Modifier.fillMaxWidth().weight(0.55f),
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth().weight(0.45f),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        formatMonthDay(today, locale),
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Ink,
                                    )
                                    previewEvents(today).forEach { event ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Box(
                                                Modifier
                                                    .size(5.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(event.color),
                                            )
                                            Text(
                                                event.title,
                                                fontSize = 7.sp,
                                                color = MutedInk,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                    MonthViewStyle.POPUP ->
                        Box(Modifier.fillMaxSize()) {
                            MiniMonthGrid(
                                weeks = weeks,
                                month = month,
                                today = today,
                                showStartTimes = showStartTimes,
                                showMonthLabel = false,
                            )
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.3f)),
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shadowElevation = 3.dp,
                                modifier =
                                    Modifier
                                        .align(Alignment.Center)
                                        .padding(horizontal = 16.dp)
                                        .fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        formatMonthDay(today, locale),
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Ink,
                                    )
                                    previewEvents(today).forEach { event ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Box(
                                                Modifier
                                                    .size(5.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(event.color),
                                            )
                                            Text(
                                                event.title,
                                                fontSize = 7.sp,
                                                color = MutedInk,
                                                maxLines = 1,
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

@Composable
private fun MiniMonthGrid(
    weeks: List<List<LocalDate>>,
    month: YearMonth,
    today: LocalDate,
    showStartTimes: Boolean,
    showMonthLabel: Boolean,
    modifier: Modifier = Modifier,
    dotsOnly: Boolean = false,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        weeks.forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                week.forEach { day ->
                    val inMonth = YearMonth.from(day) == month
                    val isToday = day == today
                    val events = previewEvents(day)
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    when {
                                        isToday -> MaterialTheme.colorScheme.primaryContainer
                                        inMonth -> MaterialTheme.colorScheme.surfaceContainer
                                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                ).padding(2.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                Text(
                                    day.dayOfMonth.toString(),
                                    fontSize = 7.sp,
                                    color = if (inMonth) Ink else MutedInk.copy(alpha = 0.55f),
                                    maxLines = 1,
                                )
                                if (showMonthLabel && day.dayOfMonth == 1) {
                                    Text(
                                        day.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                                        fontSize = 6.sp,
                                        color = MutedInk,
                                        maxLines = 1,
                                    )
                                }
                            }
                            if (events.isNotEmpty()) {
                                if (dotsOnly) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                                        events.take(3).forEach { event ->
                                            Box(
                                                Modifier
                                                    .size(3.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(event.color),
                                            )
                                        }
                                    }
                                } else {
                                    events.take(2).forEachIndexed { index, event ->
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(event.color.copy(alpha = if (inMonth) 0.85f else 0.35f)),
                                        )
                                        if (showStartTimes && index == 0) {
                                            // The preview bars stand in for timed event pills.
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

@Composable
private fun MiniDenseGrid(
    weeks: List<List<LocalDate>>,
    today: LocalDate,
    showStartTimes: Boolean,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        weeks.forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                week.forEach { day ->
                    val isToday = day == today
                    val events = previewEvents(day)
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    if (isToday) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    },
                                ).padding(2.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                Text(
                                    day.dayOfMonth.toString(),
                                    fontSize = 7.sp,
                                    color = Ink,
                                    maxLines = 1,
                                )
                                if (day.dayOfMonth == 1) {
                                    Text(
                                        day.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                                        fontSize = 6.sp,
                                        color = MutedInk,
                                        maxLines = 1,
                                    )
                                }
                            }
                            events.take(if (showStartTimes) 2 else 1).forEach { event ->
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(event.color.copy(alpha = 0.85f)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MonthStylePickerScreen(
    selected: MonthViewStyle,
    weekStart: DayOfWeek,
    showStartTimes: Boolean,
    onSelect: (MonthViewStyle) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RegisterOverlayDismiss(visible = true, onDismiss = onDismiss)
    val scrollState = rememberScrollState()
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        "Month view style",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            MonthStylePreview(
                                style = selected,
                                weekStart = weekStart,
                                showStartTimes = showStartTimes,
                                height = 280.dp,
                                modifier = Modifier.fillMaxWidth().padding(8.dp),
                            )
                        }
                        Text(
                            selected.summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedInk,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            MonthViewStyle.entries.forEachIndexed { index, style ->
                                val isSelected = style == selected
                                MorphPressSurface(
                                    onClick = { onSelect(style) },
                                    shape = groupedRowShape(index, MonthViewStyle.entries.size),
                                    containerColor =
                                        if (isSelected) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                    pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .height(56.dp)
                                                .padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            style.label,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color =
                                                if (isSelected) {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                } else {
                                                    Ink
                                                },
                                            modifier = Modifier.weight(1f),
                                        )
                                        NotificationPickerCheckTrailing(selected = isSelected)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}
