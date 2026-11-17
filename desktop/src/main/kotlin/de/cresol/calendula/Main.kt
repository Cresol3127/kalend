package de.cresol.calendula

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val Ink = Color(0xFF292637)
private val MutedInk = Color(0xFF777386)
private val Canvas = Color(0xFFF7F5FB)
private val SurfaceTint = Color(0xFFEDE9F5)
private val Lavender = Color(0xFF6750A4)
private val Lilac = Color(0xFFE7DFFF)
private val Mint = Color(0xFFD6F2E4)
private val Coral = Color(0xFFFFE0D6)
private val Sky = Color(0xFFDCEBFF)
private val Lemon = Color(0xFFF7EFBE)
private val Line = Color(0xFFE8E4EE)

private val CalendulaScheme =
    lightColorScheme(
        primary = Lavender,
        onPrimary = Color.White,
        primaryContainer = Lilac,
        onPrimaryContainer = Ink,
        secondary = Color(0xFF5B6C63),
        secondaryContainer = Mint,
        tertiary = Color(0xFFB45F54),
        tertiaryContainer = Coral,
        background = Canvas,
        surface = Color.White,
        surfaceVariant = SurfaceTint,
        onSurface = Ink,
        onSurfaceVariant = MutedInk,
        outlineVariant = Line,
    )

private enum class CalendarView(
    val label: String,
) {
    DAY("Day"),
    WEEK("Week"),
    MONTH("Month"),
    AGENDA("Agenda"),
}

private data class CalendarItem(
    val id: String,
    val name: String,
    val color: Color,
    val owner: String,
    val mutable: Boolean = true,
    var visible: Boolean = true,
)

private data class CalendarEntry(
    val id: String,
    val title: String,
    val date: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
    val calendarId: String,
    val description: String = "",
    val location: String = "",
    val reminder: String = "10 minutes before",
)

private fun sampleCalendars() =
    listOf(
        CalendarItem("personal", "Personal", Color(0xFF8C72D6), "cresol"),
        CalendarItem("work", "Work", Color(0xFF4D9B7A), "cresol"),
        CalendarItem("family", "Family", Color(0xFFD87968), "cresol"),
    )

private fun sampleEvents(today: LocalDate): List<CalendarEntry> =
    listOf(
        CalendarEntry(
            "e1",
            "Morning pages",
            today,
            LocalTime.of(8, 30),
            LocalTime.of(9, 0),
            "personal",
            "A little space to think before the day gets busy.",
        ),
        CalendarEntry(
            "e2",
            "Product design sync",
            today,
            LocalTime.of(10, 0),
            LocalTime.of(11, 0),
            "work",
            "Review the new desktop calendar direction and agree on next steps.",
            "Studio room · Meet",
        ),
        CalendarEntry(
            "e3",
            "Lunch with Mira",
            today,
            LocalTime.of(12, 30),
            LocalTime.of(13, 30),
            "family",
            "Catch up over lunch.",
            "Moss & Maple",
        ),
        CalendarEntry(
            "e4",
            "Focus time",
            today,
            LocalTime.of(14, 0),
            LocalTime.of(15, 30),
            "work",
            "Protected time for deep work. Notifications are paused.",
        ),
        CalendarEntry("e5", "Pick up groceries", today, LocalTime.of(17, 30), LocalTime.of(18, 0), "personal"),
        CalendarEntry("e6", "Project check-in", today.plusDays(1), LocalTime.of(11, 0), LocalTime.of(11, 45), "work"),
        CalendarEntry("e7", "Dinner", today.plusDays(2), LocalTime.of(18, 0), LocalTime.of(19, 0), "family"),
    )

fun main() =
    application {
        val windowState = rememberWindowState(width = 1440.dp, height = 900.dp)
        Window(
            onCloseRequest = ::exitApplication,
            title = "Calendula",
            state = windowState,
        ) {
            MaterialExpressiveTheme(
                colorScheme = CalendulaScheme,
                motionScheme = MotionScheme.expressive(),
            ) {
                CalendulaApp()
            }
        }
    }

@Composable
private fun CalendulaApp() {
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var selectedView by remember { mutableStateOf(CalendarView.WEEK) }
    var selectedEventId by remember { mutableStateOf("e2") }
    var showInspector by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    val calendars = remember { mutableStateListOf(*sampleCalendars().toTypedArray()) }
    val events = remember { mutableStateListOf(*sampleEvents(selectedDate).toTypedArray()) }

    val selectedEvent = events.firstOrNull { it.id == selectedEventId }
    Row(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Sidebar(
            selectedDate = selectedDate,
            calendars = calendars,
            query = query,
            onQueryChange = { query = it },
            onSelectDate = { selectedDate = it },
            onToggleCalendar = { id ->
                calendars.firstOrNull { it.id == id }?.let { item ->
                    val index = calendars.indexOf(item)
                    calendars[index] = item.copy(visible = !item.visible)
                }
            },
            modifier = Modifier.width(248.dp).fillMaxHeight(),
        )
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TopBar(
                selectedDate = selectedDate,
                selectedView = selectedView,
                showInspector = showInspector,
                onPrevious = { selectedDate = selectedDate.minusDays(if (selectedView == CalendarView.WEEK) 7 else 1) },
                onNext = { selectedDate = selectedDate.plusDays(if (selectedView == CalendarView.WEEK) 7 else 1) },
                onToday = { selectedDate = LocalDate.now() },
                onViewSelected = { selectedView = it },
                onToggleInspector = { showInspector = !showInspector },
                onCreate = {
                    val newId = "e${(events.size + 1)}"
                    events.add(
                        CalendarEntry(
                            newId,
                            "New event",
                            selectedDate,
                            LocalTime.of(16, 0),
                            LocalTime.of(17, 0),
                            calendars.firstOrNull { it.visible }?.id ?: "personal",
                        ),
                    )
                    selectedEventId = newId
                    showInspector = true
                },
            )
            AnimatedContent(
                targetState = selectedView,
                transitionSpec = {
                    (
                        fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                            scaleIn(initialScale = 0.985f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
                    ).togetherWith(fadeOut())
                },
                label = "calendar-view",
                modifier = Modifier.weight(1f),
            ) { view ->
                when (view) {
                    CalendarView.WEEK ->
                        WeekSchedule(
                            date = selectedDate,
                            events = events.filter { event -> calendars.firstOrNull { it.id == event.calendarId }?.visible == true },
                            calendars = calendars,
                            selectedEventId = selectedEventId,
                            onSelectEvent = {
                                selectedEventId = it
                                showInspector = true
                            },
                        )
                    CalendarView.DAY ->
                        DaySchedule(
                            date = selectedDate,
                            events =
                                events.filter {
                                    it.date == selectedDate &&
                                        calendars.firstOrNull { c -> c.id == it.calendarId }?.visible == true
                                },
                            calendars = calendars,
                            selectedEventId = selectedEventId,
                            onSelectEvent = {
                                selectedEventId = it
                                showInspector = true
                            },
                        )
                    CalendarView.MONTH ->
                        MonthSchedule(
                            date = selectedDate,
                            events = events.filter { calendars.firstOrNull { c -> c.id == it.calendarId }?.visible == true },
                            calendars = calendars,
                            selectedEventId = selectedEventId,
                            onSelectEvent = {
                                selectedEventId = it
                                showInspector = true
                            },
                            onSelectDate = { selectedDate = it },
                        )
                    CalendarView.AGENDA ->
                        AgendaSchedule(
                            date = selectedDate,
                            events =
                                events.filter {
                                    !it.date.isBefore(selectedDate) &&
                                        calendars.firstOrNull { c -> c.id == it.calendarId }?.visible == true
                                },
                            calendars = calendars,
                            selectedEventId = selectedEventId,
                            onSelectEvent = {
                                selectedEventId = it
                                showInspector = true
                            },
                        )
                }
            }
        }
        AnimatedVisibility(
            visible = showInspector,
            enter =
                fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                    androidx.compose.animation.slideInHorizontally(
                        initialOffsetX = { it / 5 },
                        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                    ),
            exit = fadeOut() + androidx.compose.animation.slideOutHorizontally(targetOffsetX = { it / 5 }),
            label = "event-inspector",
        ) {
            Inspector(
                event = selectedEvent,
                calendars = calendars,
                onClose = { showInspector = false },
                onRename = { id, title ->
                    val index = events.indexOfFirst { it.id == id }
                    if (index >= 0) events[index] = events[index].copy(title = title)
                },
                modifier = Modifier.width(282.dp).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun Sidebar(
    selectedDate: LocalDate,
    calendars: List<CalendarItem>,
    query: String,
    onQueryChange: (String) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onToggleCalendar: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(28.dp),
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(15.dp)).background(Lilac),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("✿", color = Lavender, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                }
                Column {
                    Text("Calendula", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Make room for your day", style = MaterialTheme.typography.labelSmall, color = MutedInk)
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                singleLine = true,
                placeholder = { Text("Search", style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(19.dp)) },
                shape = RoundedCornerShape(18.dp),
            )

            MiniMonth(selectedDate = selectedDate, onSelectDate = onSelectDate)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "MY CALENDARS",
                        style = MaterialTheme.typography.labelMedium,
                        color = MutedInk,
                        letterSpacing = 1.sp,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = {}) { Icon(Icons.Default.MoreHoriz, "More calendar actions", tint = MutedInk) }
                }
                calendars.forEach { calendar ->
                    CalendarRow(calendar = calendar, onClick = { onToggleCalendar(calendar.id) })
                }
            }

            Spacer(Modifier.weight(1f))
            HorizontalDivider(color = Line)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { }
                        .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(Mint), contentAlignment = Alignment.Center) {
                    Text("C", color = Color(0xFF326F55), fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    Text("cresol", style = MaterialTheme.typography.labelLarge)
                    Text("Radicale · synced just now", style = MaterialTheme.typography.labelSmall, color = MutedInk, maxLines = 1)
                }
                Icon(Icons.Default.Settings, contentDescription = "Account settings", tint = MutedInk, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun MiniMonth(
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
) {
    var month by remember(selectedDate.year, selectedDate.month) { mutableStateOf(YearMonth.from(selectedDate)) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = { month = month.minusMonths(1) }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.ChevronLeft, "Previous month", modifier = Modifier.size(18.dp), tint = MutedInk)
            }
            IconButton(onClick = { month = month.plusMonths(1) }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.ChevronRight, "Next month", modifier = Modifier.size(18.dp), tint = MutedInk)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(
                    it,
                    modifier = Modifier.width(28.dp),
                    color = MutedInk,
                    fontSize = 11.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        val firstDay = month.atDay(1)
        val leading = firstDay.dayOfWeek.value - DayOfWeek.MONDAY.value
        val gridStart = firstDay.minusDays(leading.toLong())
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(6) { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    repeat(7) { day ->
                        val date = gridStart.plusDays((week * 7 + day).toLong())
                        val selected = date == selectedDate
                        val inMonth = date.month == month.month
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(if (selected) Lavender else Color.Transparent)
                                .clickable { onSelectDate(date) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                date.dayOfMonth.toString(),
                                color =
                                    when {
                                        selected -> Color.White
                                        inMonth -> Ink
                                        else -> Color(0xFFB8B4C1)
                                    },
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarRow(
    calendar: CalendarItem,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(15.dp))
                .clickable(onClick = onClick)
                .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
                .padding(horizontal = 4.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = calendar.visible,
            onCheckedChange = { onClick() },
            modifier = Modifier.size(38.dp),
        )
        Box(Modifier.size(10.dp).clip(CircleShape).background(calendar.color))
        Text(calendar.name, modifier = Modifier.weight(1f).padding(start = 9.dp), style = MaterialTheme.typography.bodyMedium)
        Text("⋯", color = MutedInk, fontSize = 20.sp)
    }
}

@Composable
private fun TopBar(
    selectedDate: LocalDate,
    selectedView: CalendarView,
    showInspector: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
    onViewSelected: (CalendarView) -> Unit,
    onToggleInspector: () -> Unit,
    onCreate: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                selectedDate.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onPrevious) { Icon(Icons.Default.ChevronLeft, "Previous") }
            IconButton(onClick = onNext) { Icon(Icons.Default.ChevronRight, "Next") }
            OutlinedButton(onClick = onToday, shape = RoundedCornerShape(16.dp), contentPadding = ButtonDefaults.ContentPadding) {
                Icon(Icons.Default.Today, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text("Today")
            }
            Button(onClick = onCreate, shape = RoundedCornerShape(17.dp), contentPadding = ButtonDefaults.ContentPadding) {
                Icon(Icons.Default.Add, null, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(6.dp))
                Text("New event")
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Default.KeyboardArrowDown, null, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = onToggleInspector,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (showInspector) Lilac else Color.Transparent),
            ) {
                Icon(Icons.Default.Event, "Toggle event details", tint = if (showInspector) Lavender else MutedInk)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                selectedDate.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                color = MutedInk,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier.clip(RoundedCornerShape(17.dp)).background(SurfaceTint).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                CalendarView.entries.forEach { view ->
                    val selected = selectedView == view
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(13.dp))
                            .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent)
                            .clickable { onViewSelected(view) }
                            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
                            .padding(horizontal = 15.dp, vertical = 8.dp),
                    ) {
                        Text(
                            view.label,
                            color = if (selected) Lavender else MutedInk,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekSchedule(
    date: LocalDate,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
) {
    val weekStart = date.with(DayOfWeek.MONDAY)
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(26.dp), tonalElevation = 1.dp) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            Row(Modifier.fillMaxWidth().height(60.dp)) {
                Box(Modifier.width(48.dp))
                repeat(7) { index ->
                    val day = weekStart.plusDays(index.toLong())
                    val today = day == LocalDate.now()
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).uppercase(),
                            color = MutedInk,
                            fontSize = 10.sp,
                            letterSpacing = 1.sp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier.size(31.dp).clip(CircleShape).background(if (today) Lavender else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${day.dayOfMonth}", color = if (today) Color.White else Ink, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            HorizontalDivider(color = Line)
            Row(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.width(48.dp).fillMaxHeight()) {
                    (8..19).forEach { hour ->
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopStart) {
                            Text(
                                if (hour ==
                                    12
                                ) {
                                    "12 PM"
                                } else if (hour < 12) {
                                    "$hour AM"
                                } else {
                                    "${hour - 12} PM"
                                },
                                color = MutedInk,
                                fontSize = 9.sp,
                            )
                        }
                    }
                }
                repeat(7) { dayIndex ->
                    val day = weekStart.plusDays(dayIndex.toLong())
                    val dayEvents = events.filter { it.date == day }
                    Column(
                        Modifier.weight(1f).fillMaxHeight().border(width = 0.5.dp, color = Line),
                    ) {
                        (8..19).forEach { hour ->
                            Box(
                                Modifier.weight(1f).fillMaxWidth().border(width = 0.4.dp, color = Line.copy(alpha = 0.75f)),
                            ) {
                                dayEvents.filter { it.start.hour == hour }.forEach { event ->
                                    val color = calendars.firstOrNull { it.id == event.calendarId }?.color ?: Lavender
                                    EventCard(
                                        event = event,
                                        color = color,
                                        selected = event.id == selectedEventId,
                                        onClick = { onSelectEvent(event.id) },
                                        modifier =
                                            Modifier.fillMaxWidth().padding(2.dp).fillMaxHeight(
                                                if (event.end.hour - event.start.hour >=
                                                    1
                                                ) {
                                                    0.96f
                                                } else {
                                                    0.82f
                                                },
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.padding(start = 55.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LegendItem("Personal", Color(0xFF8C72D6))
                LegendItem("Work", Color(0xFF4D9B7A))
                LegendItem("Family", Color(0xFFD87968))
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
) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(26.dp), tonalElevation = 1.dp) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text(
                date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(12.dp))
            (8..19).forEach { hour ->
                Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Text(
                        if (hour <
                            12
                        ) {
                            "$hour AM"
                        } else if (hour ==
                            12
                        ) {
                            "12 PM"
                        } else {
                            "${hour - 12} PM"
                        },
                        modifier = Modifier.width(56.dp),
                        color = MutedInk,
                        fontSize = 11.sp,
                    )
                    Column(Modifier.weight(1f).fillMaxHeight().border(width = 0.5.dp, color = Line)) {
                        events.filter { it.start.hour == hour }.forEach { event ->
                            EventCard(
                                event,
                                calendars.firstOrNull { it.id == event.calendarId }?.color ?: Lavender,
                                event.id == selectedEventId,
                                { onSelectEvent(event.id) },
                                Modifier.fillMaxWidth().padding(4.dp).height(58.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EventCard(
    event: CalendarEntry,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = color.copy(alpha = if (selected) 0.28f else 0.18f)
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(12.dp))
                .background(container)
                .then(if (selected) Modifier.border(1.3.dp, color, RoundedCornerShape(12.dp)) else Modifier)
                .clickable(onClick = onClick)
                .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
                .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .width(3.dp)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(color),
        )
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                event.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
            )
            Text(event.start.format(DateTimeFormatter.ofPattern("h:mm")), color = MutedInk, fontSize = 9.sp)
        }
    }
}

@Composable
private fun MonthSchedule(
    date: LocalDate,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
) {
    val month = YearMonth.from(date)
    val first = month.atDay(1)
    val start = first.minusDays((first.dayOfWeek.value - 1).toLong())
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(26.dp), tonalElevation = 1.dp) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN").forEach {
                    Text(it, Modifier.weight(1f), color = MutedInk, fontSize = 10.sp, letterSpacing = 1.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(6) { week ->
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(7) { col ->
                            val day = start.plusDays((week * 7 + col).toLong())
                            val dayEvents = events.filter { it.date == day }
                            Column(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (day == date) Lilac.copy(alpha = 0.42f) else Canvas.copy(alpha = 0.65f))
                                    .clickable { onSelectDate(day) }
                                    .padding(7.dp),
                            ) {
                                Text(
                                    "${day.dayOfMonth}",
                                    color =
                                        if (day.month ==
                                            month.month
                                        ) {
                                            Ink
                                        } else {
                                            MutedInk.copy(alpha = 0.55f)
                                        },
                                    fontWeight =
                                        if (day ==
                                            date
                                        ) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Normal
                                        },
                                    fontSize = 12.sp,
                                )
                                dayEvents.take(3).forEach { event ->
                                    val color = calendars.firstOrNull { it.id == event.calendarId }?.color ?: Lavender
                                    Text(
                                        event.title,
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                top = 4.dp,
                                            ).clip(RoundedCornerShape(5.dp))
                                            .background(color.copy(alpha = 0.2f))
                                            .clickable { onSelectEvent(event.id) }
                                            .padding(horizontal = 4.dp, vertical = 3.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 9.sp,
                                        color = Ink,
                                        fontWeight = if (event.id == selectedEventId) FontWeight.Bold else FontWeight.Normal,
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
private fun AgendaSchedule(
    date: LocalDate,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
) {
    val grouped = events.sortedWith(compareBy(CalendarEntry::date, CalendarEntry::start)).groupBy(CalendarEntry::date)
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(26.dp), tonalElevation = 1.dp) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text("Coming up", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("A clear look at what’s next.", color = MutedInk, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
            }
            grouped.forEach { (day, dayEvents) ->
                item {
                    Text(
                        day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                        color = Lavender,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
                items(dayEvents, key = { it.id }) { event ->
                    val color = calendars.firstOrNull { it.id == event.calendarId }?.color ?: Lavender
                    Card(
                        onClick = { onSelectEvent(event.id) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors =
                            CardDefaults.cardColors(
                                containerColor =
                                    if (event.id ==
                                        selectedEventId
                                    ) {
                                        Lilac.copy(alpha = 0.6f)
                                    } else {
                                        Canvas
                                    },
                            ),
                    ) {
                        Row(
                            Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                Modifier
                                    .width(4.dp)
                                    .height(40.dp)
                                    .clip(CircleShape)
                                    .background(color),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(event.title, fontWeight = FontWeight.SemiBold)
                                Text(
                                    event.location.ifBlank { "Calendar event" },
                                    color = MutedInk,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Text(
                                "${event.start.format(
                                    DateTimeFormatter.ofPattern("h:mm"),
                                )} – ${event.end.format(DateTimeFormatter.ofPattern("h:mm a"))}",
                                color = MutedInk,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendItem(
    label: String,
    color: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, color = MutedInk, fontSize = 10.sp)
    }
}

@Composable
private fun Inspector(
    event: CalendarEntry?,
    calendars: List<CalendarItem>,
    onClose: () -> Unit,
    onRename: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(26.dp),
        tonalElevation = 1.dp,
    ) {
        if (event == null) {
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Nothing selected", style = MaterialTheme.typography.titleMedium)
                Text("Select an event to see its details here.", color = MutedInk)
            }
        } else {
            val calendar = calendars.firstOrNull { it.id == event.calendarId }
            var title by remember(event.id, event.title) { mutableStateOf(event.title) }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Event details",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close event details", tint = MutedInk) }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(116.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background((calendar?.color ?: Lavender).copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Default.Event, null, tint = calendar?.color ?: Lavender, modifier = Modifier.size(28.dp))
                        Text("A moment in your day", color = MutedInk, style = MaterialTheme.typography.labelMedium)
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        onRename(event.id, it)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Title") },
                    leadingIcon = { Icon(Icons.Default.Edit, null, modifier = Modifier.size(18.dp)) },
                    shape = RoundedCornerShape(16.dp),
                    textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    singleLine = true,
                )
                HorizontalDivider(color = Line)
                DetailRow(Icons.Default.DateRange, event.date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")))
                DetailRow(
                    Icons.Default.Today,
                    "${event.start.format(
                        DateTimeFormatter.ofPattern("h:mm a"),
                    )} – ${event.end.format(DateTimeFormatter.ofPattern("h:mm a"))}",
                )
                if (event.location.isNotBlank()) DetailRow(Icons.Default.Event, event.location)
                DetailRow(Icons.Default.Notifications, event.reminder)
                HorizontalDivider(color = Line)
                Text("Calendar", style = MaterialTheme.typography.labelMedium, color = MutedInk)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Box(Modifier.size(11.dp).clip(CircleShape).background(calendar?.color ?: Lavender))
                    Text(calendar?.name ?: "Personal", fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Default.Check, null, tint = Color(0xFF4D9B7A), modifier = Modifier.size(17.dp))
                }
                if (event.description.isNotBlank()) {
                    HorizontalDivider(color = Line)
                    Text("Notes", style = MaterialTheme.typography.labelMedium, color = MutedInk)
                    Text(event.description, color = Ink, style = MaterialTheme.typography.bodyMedium, lineHeight = 20.sp)
                }
                Spacer(Modifier.height(2.dp))
                TextButton(onClick = {}) { Text("Delete event", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun DetailRow(
    icon: ImageVector,
    text: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(SurfaceTint), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Lavender, modifier = Modifier.size(17.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Ink)
    }
}
