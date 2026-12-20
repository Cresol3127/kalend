package de.cresol.calendula

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarViewDay
import androidx.compose.material.icons.filled.CalendarViewWeek
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.imageio.ImageIO

/**
 * The Android drawer: view list, jump-to-date, settings entry, and calendars
 * grouped by account.
 */
@Composable
internal fun CalendarDrawer(
    selectedDate: LocalDate,
    selectedView: CalendarView,
    calendars: List<CalendarItem>,
    onSelectDate: (LocalDate) -> Unit,
    onSelectView: (CalendarView) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleCalendar: (String) -> Unit,
    hiddenMonthCalendarIds: Set<String>,
    onToggleMonthCalendar: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val preferences = LocalCalendulaPreferences.current
    var showDatePicker by remember { mutableStateOf(false) }
    var showMonthCalendarPicker by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(scrollState).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            DrawerHeader()
            Text(
                "View",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            drawerViews.forEachIndexed { index, entry ->
                DrawerNavigationRow(
                    onClick = { onSelectView(entry.view) },
                    shape = groupedRowShape(index, drawerViews.size),
                    selected = selectedView == entry.view,
                    modifier = Modifier.padding(horizontal = 8.dp),
                    icon = { Icon(entry.icon, contentDescription = null) },
                    label = {
                        Text(
                            entry.view.label(preferences.multiDayViewDays),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Normal,
                        )
                    },
                )
            }
            Spacer(Modifier.size(12.dp))
            DrawerNavigationRow(
                onClick = { showDatePicker = true },
                shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
                modifier = Modifier.padding(horizontal = 8.dp),
                icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                label = {
                    Text(
                        "Jump to date",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Normal,
                    )
                },
            )

            Text(
                "Calendars",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            calendars.groupBy(CalendarItem::owner).forEach { (owner, items) ->
                Text(
                    owner,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Normal,
                    color = MutedInk,
                    modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 2.dp),
                )
                items.forEachIndexed { index, calendar ->
                    CalendarRow(
                        calendar = calendar,
                        onClick = { onToggleCalendar(calendar.id) },
                        shape = groupedRowShape(index, items.size),
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }

            Spacer(Modifier.size(16.dp))
            Text(
                "Month view",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            DrawerNavigationRow(
                onClick = { showMonthCalendarPicker = true },
                shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
                modifier = Modifier.padding(horizontal = 8.dp),
                icon = { Icon(Icons.Default.FilterList, contentDescription = null) },
                label = {
                    Column {
                        Text(
                            "Hide in “Month” view",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Normal,
                        )
                        Text(
                            "Leave calendars out of Month view only",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedInk,
                        )
                    }
                },
            )

            Spacer(Modifier.size(16.dp))
            DrawerNavigationRow(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
                modifier = Modifier.padding(horizontal = 8.dp),
                icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                label = {
                    Text(
                        "Settings",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Normal,
                    )
                },
            )
        }
        CalendulaVerticalScrollbar(
            adapter = rememberScrollbarAdapter(scrollState),
            modifier =
                Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(end = 2.dp, top = 4.dp, bottom = 4.dp),
        )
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

    if (showMonthCalendarPicker) {
        AlertDialog(
            onDismissRequest = { showMonthCalendarPicker = false },
            title = { Text("Hide in “Month” view") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Checked calendars stay out of Month view only. Other views and search still include them.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedInk,
                    )
                    calendars.groupBy(CalendarItem::owner).forEach { (owner, items) ->
                        Text(
                            owner,
                            style = MaterialTheme.typography.labelLarge,
                            color = MutedInk,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        items.forEachIndexed { index, calendar ->
                            CalendarRow(
                                calendar = calendar,
                                checked = calendar.id in hiddenMonthCalendarIds,
                                onClick = { onToggleMonthCalendar(calendar.id) },
                                shape = groupedRowShape(index, items.size),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMonthCalendarPicker = false }) {
                    Text("Done")
                }
            },
        )
    }
}

@Composable
private fun DrawerNavigationRow(
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    icon: @Composable () -> Unit,
    label: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (selected) scheme.secondaryContainer else scheme.surfaceContainer
    val content = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant
    MorphPressSurface(
        onClick = onClick,
        shape = shape,
        containerColor = container,
        pressedContainerColor = if (selected) container else scheme.surfaceContainerHighest,
        contentColor = content,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { icon() }
            Box(Modifier.weight(1f)) { label() }
        }
    }
}

@Composable
private fun DrawerHeader() {
    val iconPainter by
        produceState<BitmapPainter?>(initialValue = null) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching {
                        CalendarView::class.java.classLoader
                            .getResourceAsStream("calendula.png")
                            ?.use { ImageIO.read(it) }
                            ?.toComposeImageBitmap()
                            ?.let(::BitmapPainter)
                    }.getOrNull()
                }
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF5C6B7A)),
            contentAlignment = Alignment.Center,
        ) {
            val painter = iconPainter
            if (painter != null) {
                Image(
                    painter = painter,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = Color(0xFFFAF6F0),
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = "Calendula Desktop",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Normal,
            color = Ink,
        )
    }
}

private data class DrawerView(
    val view: CalendarView,
    val icon: ImageVector,
)

private val drawerViews =
    listOf(
        DrawerView(CalendarView.MONTH, Icons.Default.CalendarMonth),
        DrawerView(CalendarView.WEEK, Icons.Default.CalendarViewWeek),
        DrawerView(CalendarView.MULTI_DAY, Icons.Default.DateRange),
        DrawerView(CalendarView.DAY, Icons.Default.CalendarViewDay),
        DrawerView(CalendarView.AGENDA, Icons.Default.ViewAgenda),
    )
