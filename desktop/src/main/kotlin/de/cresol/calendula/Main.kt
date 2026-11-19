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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventDateTime
import de.cresol.calendula.core.domain.EventSchedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import java.util.UUID

// Fallback schemes mirror Calendula for Android's seed-derived schemes.
private val LightCalendulaScheme =
    lightColorScheme(
        primary = Color(0xFF3B5364),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFCBE6FA),
        onPrimaryContainer = Color(0xFF001E2E),
        secondary = Color(0xFF526070),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFDCE4EC),
        onSecondaryContainer = Color(0xFF17212B),
        tertiary = Color(0xFF566879),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFDCE5ED),
        onTertiaryContainer = Color(0xFF18232D),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFFBFCFE),
        onBackground = Color(0xFF191C1F),
        surface = Color(0xFFFBFCFE),
        onSurface = Color(0xFF191C1F),
        surfaceVariant = Color(0xFFE3E8ED),
        onSurfaceVariant = Color(0xFF424A52),
        outline = Color(0xFF727A82),
        outlineVariant = Color(0xFFC5CDD4),
        inverseSurface = Color(0xFF2E3135),
        inverseOnSurface = Color(0xFFF0F1F3),
        inversePrimary = Color(0xFFB1D7EC),
        surfaceDim = Color(0xFFD8DDE2),
        surfaceBright = Color(0xFFFBFCFE),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF6F8FA),
        surfaceContainer = Color(0xFFF0F3F6),
        surfaceContainerHigh = Color(0xFFE9EEF2),
        surfaceContainerHighest = Color(0xFFE2E8ED),
    )

private val DarkCalendulaScheme =
    darkColorScheme(
        primary = Color(0xFFA3CBE2),
        onPrimary = Color(0xFF003348),
        primaryContainer = Color(0xFF21495F),
        onPrimaryContainer = Color(0xFFCBE6FA),
        secondary = Color(0xFFB9C8DA),
        onSecondary = Color(0xFF243240),
        secondaryContainer = Color(0xFF394754),
        onSecondaryContainer = Color(0xFFD5E1EF),
        tertiary = Color(0xFFC0CAD4),
        onTertiary = Color(0xFF26313B),
        tertiaryContainer = Color(0xFF3C4853),
        onTertiaryContainer = Color(0xFFDCE5ED),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF101316),
        onBackground = Color(0xFFE1E3E6),
        surface = Color(0xFF101316),
        onSurface = Color(0xFFE1E3E6),
        surfaceVariant = Color(0xFF42474D),
        onSurfaceVariant = Color(0xFFC0C6CC),
        outline = Color(0xFF8A929A),
        outlineVariant = Color(0xFF40474E),
        inverseSurface = Color(0xFFE1E3E6),
        inverseOnSurface = Color(0xFF2C3136),
        inversePrimary = Color(0xFF3B5364),
        surfaceDim = Color(0xFF101316),
        surfaceBright = Color(0xFF363B40),
        surfaceContainerLowest = Color(0xFF0B0E11),
        surfaceContainerLow = Color(0xFF15191D),
        surfaceContainer = Color(0xFF1A1F24),
        surfaceContainerHigh = Color(0xFF22272D),
        surfaceContainerHighest = Color(0xFF2B3137),
    )

@get:Composable
private val Ink: Color
    get() = MaterialTheme.colorScheme.onSurface

@get:Composable
private val MutedInk: Color
    get() = MaterialTheme.colorScheme.onSurfaceVariant

@get:Composable
private val SurfaceTint: Color
    get() = MaterialTheme.colorScheme.surfaceVariant

@get:Composable
private val Lavender: Color
    get() = MaterialTheme.colorScheme.primary

@get:Composable
private val Lilac: Color
    get() = MaterialTheme.colorScheme.primaryContainer

@get:Composable
private val Mint: Color
    get() = MaterialTheme.colorScheme.secondaryContainer

@get:Composable
private val Line: Color
    get() = MaterialTheme.colorScheme.outlineVariant

@get:Composable
private val isDarkPalette: Boolean
    get() = MaterialTheme.colorScheme.background.red < 0.5f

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
    val isAllDay: Boolean = false,
    val domainEvent: CalendarEvent? = null,
    val isPendingCreate: Boolean = false,
    val endDate: LocalDate = date,
    val isUnsavedDraft: Boolean = false,
)

private fun sampleCalendars() =
    listOf(
        CalendarItem("personal", "Personal", CalendulaCalendarPalette.Green, "cresol"),
        CalendarItem("work", "Work", CalendulaCalendarPalette.Blue, "cresol"),
        CalendarItem("family", "Family", CalendulaCalendarPalette.Orange, "cresol"),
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
            "e8",
            "Client call",
            today,
            LocalTime.of(10, 30),
            LocalTime.of(11, 30),
            "personal",
            "A short overlap to demonstrate Calendula's side-by-side event layout.",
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

private fun CalendarEvent.toCalendarEntry(isPendingCreate: Boolean = false): CalendarEntry {
    val date: LocalDate
    val endDate: LocalDate
    val start: LocalTime
    val end: LocalTime
    val allDay: Boolean
    when (val eventSchedule = schedule) {
        is EventSchedule.AllDay -> {
            date = eventSchedule.startDate
            endDate = eventSchedule.endDateExclusive.minusDays(1)
            start = LocalTime.MIDNIGHT
            end = LocalTime.MIDNIGHT
            allDay = true
        }

        is EventSchedule.Floating -> {
            date = eventSchedule.start.toLocalDate()
            endDate = eventSchedule.end.toLocalDate()
            start = eventSchedule.start.toLocalTime()
            end = eventSchedule.end.toLocalTime()
            allDay = false
        }

        is EventSchedule.Timed -> {
            date = eventSchedule.start.toLocalDate()
            endDate = eventSchedule.end.toLocalDate()
            start = eventSchedule.start.toLocalTime()
            end = eventSchedule.end.toLocalTime()
            allDay = false
        }
    }
    val recurrenceIdentity =
        when (val recurrence = recurrenceId) {
            null -> "master"
            is EventDateTime.Date -> "date:${recurrence.value}"
            is EventDateTime.Floating -> "floating:${recurrence.value}"
            is EventDateTime.Zoned -> "zoned:${recurrence.value.toInstant()}[${recurrence.value.zone.id}]"
        }
    return CalendarEntry(
        id = "$uid|$recurrenceIdentity",
        title = title,
        date = date,
        start = start,
        end = end,
        calendarId = calendarId,
        description = description,
        location = location,
        isAllDay = allDay,
        domainEvent = this,
        isPendingCreate = isPendingCreate,
        endDate = endDate,
    )
}

private fun CalendarEntry.editorTemplate(): CalendarEvent =
    domainEvent
        ?: CalendarEvent(
            uid = "$id@local.calendula.desktop",
            calendarId = calendarId,
            title = title,
            schedule =
                if (isAllDay) {
                    EventSchedule.AllDay(date, endDate.plusDays(1))
                } else {
                    EventSchedule.Timed(
                        ZonedDateTime.of(date, start, ZoneId.systemDefault()),
                        ZonedDateTime.of(endDate, end, ZoneId.systemDefault()),
                    )
                },
            description = description,
            location = location,
        )

private fun CalendarEntry.editorDraft(): EventEditorDraft = EventEditorDraft.from(editorTemplate())

private fun EventEditorDraft.toCalendarEntry(
    base: CalendarEntry,
    scheduleEditable: Boolean,
    calendarEditable: Boolean,
): CalendarEntry {
    val updatedEvent = toEvent(base.editorTemplate(), scheduleEditable, calendarEditable)
    return updatedEvent
        .toCalendarEntry(isPendingCreate = base.isPendingCreate)
        .copy(
            id = base.id,
            reminder = base.reminder,
            domainEvent = updatedEvent.takeIf { base.domainEvent != null },
            isUnsavedDraft = false,
        )
}

private fun CalendarEvent.uiIdentity(): String {
    val recurrence =
        when (val value = recurrenceId) {
            null -> "master"
            is EventDateTime.Date -> "date:${value.value}"
            is EventDateTime.Floating -> "floating:${value.value}"
            is EventDateTime.Zoned -> "zoned:${value.value.toInstant()}[${value.value.zone.id}]"
        }
    return "$uid|$recurrence"
}

private fun CalendarSessionSnapshot.toCalendarItems(previous: List<CalendarItem> = emptyList()): List<CalendarItem> =
    calendars.mapIndexed { index, calendar ->
        val old = previous.firstOrNull { it.id == calendar.id }
        CalendarItem(
            id = calendar.id,
            name =
                calendar.displayName?.takeIf(String::isNotBlank)
                    ?: calendar.href.encodedPathSegments.lastOrNull(String::isNotBlank)
                    ?: "Calendar ${index + 1}",
            color = old?.color ?: CalendulaCalendarPalette.all[index % CalendulaCalendarPalette.all.size],
            owner = "Radicale",
            mutable = calendar.id == writableCalendarId,
            visible = old?.visible ?: true,
        )
    }

fun main() =
    application {
        val windowState = rememberWindowState(width = 1440.dp, height = 900.dp)
        val appearanceSettings = remember { AppearanceModeSettings() }
        val accountSettings = remember { CalDavAccountSettings() }
        var appearanceMode by remember { mutableStateOf(appearanceSettings.load()) }
        var accountConfiguration by remember { mutableStateOf(accountSettings.load()) }
        val systemPrefersDark by
            produceState(initialValue = false) {
                while (true) {
                    value = withContext(Dispatchers.IO) { GtkThemeDetector.prefersDark() }
                    delay(3000)
                }
            }
        val darkTheme =
            when (appearanceMode) {
                AppearanceMode.SYSTEM -> systemPrefersDark
                AppearanceMode.LIGHT -> false
                AppearanceMode.DARK -> true
            }
        Window(
            onCloseRequest = ::exitApplication,
            title = "Calendula",
            state = windowState,
        ) {
            MaterialExpressiveTheme(
                colorScheme = if (darkTheme) DarkCalendulaScheme else LightCalendulaScheme,
                motionScheme = MotionScheme.expressive(),
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    CalendulaApp(
                        appearanceMode = appearanceMode,
                        onAppearanceModeChange = { mode ->
                            appearanceMode = mode
                            appearanceSettings.save(mode)
                        },
                        accountConfiguration = accountConfiguration,
                        accountSettings = accountSettings,
                        onAccountConfigurationChange = { accountConfiguration = it },
                    )
                }
            }
        }
    }

@Composable
private fun CalendulaApp(
    appearanceMode: AppearanceMode,
    onAppearanceModeChange: (AppearanceMode) -> Unit,
    accountConfiguration: CalDavAccountConfiguration,
    accountSettings: CalDavAccountSettings,
    onAccountConfigurationChange: (CalDavAccountConfiguration) -> Unit,
) {
    val session =
        remember(accountConfiguration) {
            DesktopCalendarSession(
                account = accountConfiguration,
                credentialProvider = { accountSettings.credentials(accountConfiguration) },
            )
        }
    DisposableEffect(session) {
        onDispose { session.close() }
    }
    val today = remember { LocalDate.now() }
    val cachedSnapshot = remember(session) { runCatching { session.cachedSnapshot() }.getOrNull() }
    val hasCachedCalendars = cachedSnapshot?.calendars?.isNotEmpty() == true
    val initialCalendars =
        if (hasCachedCalendars) {
            cachedSnapshot.toCalendarItems()
        } else {
            sampleCalendars()
        }
    val initialEvents =
        if (hasCachedCalendars) {
            cachedSnapshot.events.map { event ->
                event.toCalendarEntry(event.uiIdentity() in cachedSnapshot.pendingCreateIds)
            }
        } else {
            sampleEvents(today)
        }
    var selectedDate by remember { mutableStateOf(today) }
    var selectedView by remember { mutableStateOf(CalendarView.WEEK) }
    var selectedEventId by remember(session) { mutableStateOf<String?>(initialEvents.firstOrNull()?.id ?: "e2") }
    var showInspector by remember { mutableStateOf(true) }
    var inspectorOpenedByUser by remember { mutableStateOf(false) }
    var creationDraft by remember { mutableStateOf<CalendarEntry?>(null) }
    var query by remember { mutableStateOf("") }
    var showAccountSettings by remember { mutableStateOf(false) }
    val calendars = remember(session) { mutableStateListOf(*initialCalendars.toTypedArray()) }
    val events = remember(session) { mutableStateListOf(*initialEvents.toTypedArray()) }
    var hasRemoteCalendars by remember(session) { mutableStateOf(hasCachedCalendars) }
    var writableCalendarId by remember(session) { mutableStateOf(cachedSnapshot?.writableCalendarId) }
    var syncing by remember { mutableStateOf(false) }
    var connectionStatus by remember {
        mutableStateOf(if (hasCachedCalendars) "Offline cache · tap to sync" else "Demo events · not connected")
    }
    val scope = rememberCoroutineScope()

    val selectedEvent = events.firstOrNull { it.id == selectedEventId }

    fun applySnapshot(snapshot: CalendarSessionSnapshot) {
        val previousCalendars = calendars.toList()
        val newCalendars = snapshot.toCalendarItems(previousCalendars)
        val newEvents =
            snapshot.events.map { event ->
                event.toCalendarEntry(event.uiIdentity() in snapshot.pendingCreateIds)
            }
        calendars.clear()
        calendars.addAll(newCalendars)
        events.clear()
        events.addAll(newEvents)
        hasRemoteCalendars = snapshot.calendars.isNotEmpty()
        writableCalendarId = snapshot.writableCalendarId
        if (newEvents.none { it.id == selectedEventId }) {
            selectedEventId = newEvents.firstOrNull()?.id
        }
    }

    fun syncNow() {
        if (syncing) return
        scope.launch {
            syncing = true
            connectionStatus = "Connecting to Radicale…"
            try {
                val result = withContext(Dispatchers.IO) { session.refreshAndSync() }
                applySnapshot(result.snapshot)
                val report = result.syncReport
                connectionStatus =
                    when {
                        result.snapshot.calendars.isEmpty() -> "Connected · no calendars found"
                        result.snapshot.writableCalendarId == null -> "Connected · read-only"
                        report == null -> "Connected · ready to sync"
                        report.conflicts > 0 -> "Synced · ${report.conflicts} conflict(s)"
                        report.retryableFailures > 0 -> "Synced · ${report.retryableFailures} retry(s) pending"
                        else -> "Synced · up to date"
                    }
            } catch (failure: Exception) {
                val brief = failure.message?.take(72)?.ifBlank { null } ?: "connection unavailable"
                connectionStatus = if (hasRemoteCalendars) "Offline cache · $brief" else "Offline · $brief"
            } finally {
                syncing = false
            }
        }
    }

    suspend fun saveEntry(
        original: CalendarEntry,
        updated: CalendarEntry,
    ) {
        when {
            original.isUnsavedDraft && hasRemoteCalendars -> {
                val newEvent =
                    requireNotNull(updated.domainEvent) {
                        "A new CalDAV event must retain its calendar event data."
                    }
                val snapshot =
                    withContext(Dispatchers.IO) {
                        session.createEvent(newEvent)
                        session.cachedSnapshot()
                    }
                applySnapshot(snapshot)
                selectedEventId = updated.id
            }

            original.isUnsavedDraft -> {
                events.add(updated.copy(isUnsavedDraft = false))
                selectedEventId = updated.id
            }

            original.domainEvent == null -> {
                val index = events.indexOfFirst { it.id == original.id }
                if (index >= 0) events[index] = updated
            }

            else -> {
                val originalEvent = original.domainEvent
                val updatedEvent =
                    requireNotNull(updated.domainEvent) {
                        "The edited event is missing its CalDAV data."
                    }
                val snapshot =
                    withContext(Dispatchers.IO) {
                        session.updateEvent(originalEvent, updatedEvent)
                        session.cachedSnapshot()
                    }
                applySnapshot(snapshot)
            }
        }
        if (original.isUnsavedDraft) creationDraft = null
    }

    suspend fun deleteEntry(id: String) {
        val entry = events.firstOrNull { it.id == id }
        if (entry == null) {
            if (creationDraft?.id == id) creationDraft = null
            return
        }

        val domainEvent = entry.domainEvent
        if (entry.isUnsavedDraft || domainEvent == null) {
            events.removeAll { it.id == id }
            if (selectedEventId == id) selectedEventId = events.firstOrNull()?.id
        } else {
            val snapshot =
                withContext(Dispatchers.IO) {
                    session.deleteEvent(domainEvent)
                    session.cachedSnapshot()
                }
            applySnapshot(snapshot)
        }
    }

    fun createEventDraft() {
        val start = ZonedDateTime.of(selectedDate, LocalTime.of(16, 0), ZoneId.systemDefault())
        creationDraft =
            if (hasRemoteCalendars) {
                val targetCalendarId = writableCalendarId ?: return
                CalendarEvent(
                    uid = "${UUID.randomUUID()}@calendula.desktop",
                    calendarId = targetCalendarId,
                    title = "New event",
                    schedule = EventSchedule.Timed(start, start.plusHours(1)),
                ).toCalendarEntry().copy(isUnsavedDraft = true)
            } else {
                CalendarEntry(
                    id = "draft-${UUID.randomUUID()}",
                    title = "New event",
                    date = selectedDate,
                    start = LocalTime.of(16, 0),
                    end = LocalTime.of(17, 0),
                    calendarId = calendars.firstOrNull { it.visible }?.id ?: "personal",
                    isUnsavedDraft = true,
                )
            }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
        val compactLayout = maxWidth < 1120.dp
        val drawerState = rememberDrawerState(DrawerValue.Closed)
        if (compactLayout) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet {
                        Sidebar(
                            selectedDate = selectedDate,
                            calendars = calendars,
                            query = query,
                            onQueryChange = { query = it },
                            onSelectDate = {
                                selectedDate = it
                                scope.launch { drawerState.close() }
                            },
                            connectionStatus = connectionStatus,
                            syncing = syncing,
                            appearanceMode = appearanceMode,
                            onAppearanceModeChange = onAppearanceModeChange,
                            onSync = {
                                scope.launch { drawerState.close() }
                                syncNow()
                            },
                            onOpenAccountSettings = {
                                scope.launch { drawerState.close() }
                                showAccountSettings = true
                            },
                            onToggleCalendar = { id ->
                                calendars.firstOrNull { it.id == id }?.let { item ->
                                    val index = calendars.indexOf(item)
                                    calendars[index] = item.copy(visible = !item.visible)
                                }
                            },
                            modifier = Modifier.width(280.dp).fillMaxHeight(),
                        )
                    }
                },
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TopBar(
                        selectedDate = selectedDate,
                        selectedView = selectedView,
                        showInspector = showInspector && inspectorOpenedByUser,
                        compact = true,
                        onOpenNavigation = { scope.launch { drawerState.open() } },
                        onPrevious = {
                            selectedDate = selectedDate.minusDays(if (selectedView == CalendarView.WEEK) 7 else 1)
                        },
                        onNext = {
                            selectedDate = selectedDate.plusDays(if (selectedView == CalendarView.WEEK) 7 else 1)
                        },
                        onToday = { selectedDate = LocalDate.now() },
                        onViewSelected = { selectedView = it },
                        onToggleInspector = {
                            showInspector = !showInspector
                            inspectorOpenedByUser = true
                        },
                        createEnabled = !hasRemoteCalendars || writableCalendarId != null,
                        onCreate = ::createEventDraft,
                    )
                    if (showInspector && inspectorOpenedByUser) {
                        Inspector(
                            event = selectedEvent,
                            calendars = calendars,
                            onClose = {
                                showInspector = false
                                inspectorOpenedByUser = false
                            },
                            onSave = ::saveEntry,
                            onDelete = ::deleteEntry,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )
                    } else {
                        CalendarCanvas(
                            date = selectedDate,
                            view = selectedView,
                            events = events,
                            calendars = calendars,
                            selectedEventId = selectedEventId,
                            compact = true,
                            onSelectEvent = {
                                selectedEventId = it
                                showInspector = true
                                inspectorOpenedByUser = true
                            },
                            onSelectDate = { selectedDate = it },
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Sidebar(
                    selectedDate = selectedDate,
                    calendars = calendars,
                    query = query,
                    onQueryChange = { query = it },
                    onSelectDate = { selectedDate = it },
                    connectionStatus = connectionStatus,
                    syncing = syncing,
                    appearanceMode = appearanceMode,
                    onAppearanceModeChange = onAppearanceModeChange,
                    onSync = ::syncNow,
                    onOpenAccountSettings = { showAccountSettings = true },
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
                        compact = false,
                        onOpenNavigation = {},
                        onPrevious = {
                            selectedDate = selectedDate.minusDays(if (selectedView == CalendarView.WEEK) 7 else 1)
                        },
                        onNext = {
                            selectedDate = selectedDate.plusDays(if (selectedView == CalendarView.WEEK) 7 else 1)
                        },
                        onToday = { selectedDate = LocalDate.now() },
                        onViewSelected = { selectedView = it },
                        onToggleInspector = {
                            showInspector = !showInspector
                            inspectorOpenedByUser = true
                        },
                        createEnabled = !hasRemoteCalendars || writableCalendarId != null,
                        onCreate = ::createEventDraft,
                    )
                    CalendarCanvas(
                        date = selectedDate,
                        view = selectedView,
                        events = events,
                        calendars = calendars,
                        selectedEventId = selectedEventId,
                        compact = false,
                        onSelectEvent = {
                            selectedEventId = it
                            showInspector = true
                            inspectorOpenedByUser = true
                        },
                        onSelectDate = { selectedDate = it },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
                AnimatedVisibility(
                    visible = showInspector,
                    enter =
                        fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                            androidx.compose.animation.slideInHorizontally(
                                initialOffsetX = { it / 5 },
                                animationSpec =
                                    spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                            ),
                    exit = fadeOut() + androidx.compose.animation.slideOutHorizontally(targetOffsetX = { it / 5 }),
                    label = "event-inspector",
                ) {
                    Inspector(
                        event = selectedEvent,
                        calendars = calendars,
                        onClose = {
                            showInspector = false
                            inspectorOpenedByUser = false
                        },
                        onSave = ::saveEntry,
                        onDelete = ::deleteEntry,
                        modifier = Modifier.width(344.dp).fillMaxHeight(),
                    )
                }
            }
        }
        creationDraft?.let { draft ->
            EventEditorDialog(
                event = draft,
                calendars = calendars,
                onDismiss = { creationDraft = null },
                onSave = ::saveEntry,
                onDelete = ::deleteEntry,
            )
        }
    }
    if (showAccountSettings) {
        CalDavAccountDialog(
            configuration = accountConfiguration,
            onDismiss = { showAccountSettings = false },
            onSave = { serviceUrl, username, password ->
                val updated =
                    withContext(Dispatchers.IO) {
                        accountSettings.save(serviceUrl, username, password)
                    }
                onAccountConfigurationChange(updated)
                connectionStatus = "Account saved · tap to sync"
            },
        )
    }
}

@Composable
private fun Sidebar(
    selectedDate: LocalDate,
    calendars: List<CalendarItem>,
    query: String,
    connectionStatus: String,
    syncing: Boolean,
    appearanceMode: AppearanceMode,
    onAppearanceModeChange: (AppearanceMode) -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onSync: () -> Unit,
    onOpenAccountSettings: () -> Unit,
    onToggleCalendar: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var appearanceMenuExpanded by remember { mutableStateOf(false) }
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
                Image(
                    painter = painterResource("calendula.png"),
                    contentDescription = null,
                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)),
                )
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Appearance", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                Box {
                    TextButton(onClick = { appearanceMenuExpanded = true }) {
                        Text(appearanceMode.label, style = MaterialTheme.typography.labelMedium)
                        Icon(Icons.Default.KeyboardArrowDown, null, modifier = Modifier.size(16.dp))
                    }
                    DropdownMenu(
                        expanded = appearanceMenuExpanded,
                        onDismissRequest = { appearanceMenuExpanded = false },
                    ) {
                        AppearanceMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(mode.label) },
                                onClick = {
                                    appearanceMenuExpanded = false
                                    onAppearanceModeChange(mode)
                                },
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = Line)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(Mint), contentAlignment = Alignment.Center) {
                    Text("C", color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    Text("CalDAV", style = MaterialTheme.typography.labelLarge)
                    Text(
                        connectionStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onOpenAccountSettings,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = "Configure CalDAV account",
                        tint = MutedInk,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = onSync,
                    enabled = !syncing,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        Icons.Default.Sync,
                        contentDescription = if (syncing) "Syncing calendars" else "Sync calendars now",
                        tint = if (syncing) Lavender else MutedInk,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CalDavAccountDialog(
    configuration: CalDavAccountConfiguration,
    onDismiss: () -> Unit,
    onSave: suspend (serviceUrl: String, username: String, password: String) -> Unit,
) {
    var serviceUrl by remember(configuration.serviceUrl) { mutableStateOf(configuration.serviceUrl) }
    var username by remember(configuration.username) { mutableStateOf(configuration.username) }
    val passwordState =
        androidx.compose.foundation.text.input
            .rememberTextFieldState()
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("CalDAV account") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Connect to your calendar server. Use its origin, not a calendar collection URL.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedInk,
                )
                OutlinedTextField(
                    value = serviceUrl,
                    onValueChange = { serviceUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Server URL") },
                    placeholder = { Text("http://127.0.0.1:5232/") },
                    singleLine = true,
                    enabled = !saving,
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Username") },
                    singleLine = true,
                    enabled = !saving,
                )
                OutlinedSecureTextField(
                    state = passwordState,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Password") },
                    enabled = !saving,
                )
                if (configuration.hasSavedPassword &&
                    serviceUrl.trimEnd('/') == configuration.serviceUrl.trimEnd('/') &&
                    username == configuration.username
                ) {
                    Text(
                        "A password is already saved in the desktop keyring. Leave this blank to keep it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedInk,
                    )
                }
                Text(
                    "Passwords use the Linux Secret Service. Writes remain restricted to the " +
                        "calendula-test collection.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedInk,
                )
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !saving,
                onClick = {
                    scope.launch {
                        saving = true
                        error = null
                        try {
                            onSave(serviceUrl, username, passwordState.text.toString())
                            onDismiss()
                        } catch (failure: Exception) {
                            error = failure.message ?: "Could not save the CalDAV account."
                        } finally {
                            saving = false
                        }
                    }
                },
            ) {
                Text(if (saving) "Saving…" else "Save")
            }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun MiniMonth(
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
) {
    var month by remember(selectedDate.year, selectedDate.month) { mutableStateOf(YearMonth.from(selectedDate)) }
    val firstDayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    val weekDays = (0..6).map { firstDayOfWeek.plus(it.toLong()) }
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
            weekDays.forEach { day ->
                Text(
                    day.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    modifier = Modifier.width(28.dp),
                    color = MutedInk,
                    fontSize = 11.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        val firstDay = month.atDay(1)
        val leading = (firstDay.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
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
                                        else -> MutedInk.copy(alpha = 0.55f)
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
        val accent = calendarEventColors(calendar.color, isDarkPalette).accent
        Checkbox(
            checked = calendar.visible,
            onCheckedChange = { onClick() },
            modifier = Modifier.size(38.dp),
        )
        Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
        Text(calendar.name, modifier = Modifier.weight(1f).padding(start = 9.dp), style = MaterialTheme.typography.bodyMedium)
        Text("⋯", color = MutedInk, fontSize = 20.sp)
    }
}

@Composable
private fun TopBar(
    selectedDate: LocalDate,
    selectedView: CalendarView,
    showInspector: Boolean,
    compact: Boolean,
    onOpenNavigation: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
    onViewSelected: (CalendarView) -> Unit,
    onToggleInspector: () -> Unit,
    createEnabled: Boolean,
    onCreate: () -> Unit,
) {
    var viewMenuExpanded by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compactControls = compact || maxWidth < 760.dp
        val narrowControls = maxWidth < 500.dp
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compactControls) 4.dp else 10.dp),
            ) {
                if (compact) {
                    IconButton(onClick = onOpenNavigation) {
                        Icon(Icons.Default.Menu, "Open calendars and settings")
                    }
                }
                if (compactControls) {
                    Spacer(Modifier.weight(1f))
                } else {
                    Text(
                        selectedDate.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onPrevious) { Icon(Icons.Default.ChevronLeft, "Previous") }
                IconButton(onClick = onNext) { Icon(Icons.Default.ChevronRight, "Next") }
                if (!compactControls) {
                    OutlinedButton(
                        onClick = onToday,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = ButtonDefaults.ContentPadding,
                    ) {
                        Icon(Icons.Default.Today, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Today")
                    }
                }
                Button(
                    onClick = onCreate,
                    enabled = createEnabled,
                    shape = RoundedCornerShape(17.dp),
                    contentPadding = ButtonDefaults.ContentPadding,
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (narrowControls) "New" else "New event")
                }
                if (compactControls) {
                    if (compact && showInspector) {
                        IconButton(onClick = onToggleInspector) {
                            Icon(Icons.Default.ChevronLeft, "Back to calendar")
                        }
                    }
                } else {
                    IconButton(
                        onClick = onToggleInspector,
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (showInspector) Lilac else Color.Transparent),
                    ) {
                        Icon(Icons.Default.Event, "Toggle event details", tint = if (showInspector) Lavender else MutedInk)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    selectedDate.format(
                        DateTimeFormatter.ofPattern(
                            if (compactControls) "EEE, MMM d yyyy" else "EEEE, d MMMM",
                            Locale.getDefault(),
                        ),
                    ),
                    color = MutedInk,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (narrowControls) {
                    Box {
                        OutlinedButton(
                            onClick = { viewMenuExpanded = true },
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text(selectedView.label)
                            Icon(Icons.Default.KeyboardArrowDown, null, modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(
                            expanded = viewMenuExpanded,
                            onDismissRequest = { viewMenuExpanded = false },
                        ) {
                            CalendarView.entries.forEach { view ->
                                DropdownMenuItem(
                                    text = { Text(view.label) },
                                    onClick = {
                                        onViewSelected(view)
                                        viewMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                } else {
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
    }
}

@Composable
private fun CalendarCanvas(
    date: LocalDate,
    view: CalendarView,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    compact: Boolean,
    onSelectEvent: (String) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibleEvents = events.filter { event -> calendars.firstOrNull { it.id == event.calendarId }?.visible == true }
    BoxWithConstraints(modifier) {
        AnimatedContent(
            targetState = view,
            transitionSpec = {
                (
                    fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                        scaleIn(initialScale = 0.985f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
                ).togetherWith(fadeOut())
            },
            label = "calendar-view",
            modifier = Modifier.fillMaxSize(),
        ) { selectedView ->
            when (selectedView) {
                CalendarView.WEEK -> {
                    if (compact && maxWidth < 640.dp) {
                        val firstDayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek
                        val leadingDays = (date.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
                        AgendaSchedule(
                            date = date.minusDays(leadingDays.toLong()),
                            events = visibleEvents,
                            calendars = calendars,
                            selectedEventId = selectedEventId,
                            onSelectEvent = onSelectEvent,
                            rangeDays = 6,
                            rangeHeading = "Events this week",
                            rangeLabel = "7 days",
                        )
                    } else {
                        WeekSchedule(
                            date = date,
                            events = visibleEvents,
                            calendars = calendars,
                            selectedEventId = selectedEventId,
                            onSelectEvent = onSelectEvent,
                        )
                    }
                }

                CalendarView.DAY ->
                    DaySchedule(
                        date = date,
                        events = visibleEvents.filter { it.date == date },
                        calendars = calendars,
                        selectedEventId = selectedEventId,
                        onSelectEvent = onSelectEvent,
                    )

                CalendarView.MONTH ->
                    MonthSchedule(
                        date = date,
                        events = visibleEvents,
                        calendars = calendars,
                        selectedEventId = selectedEventId,
                        onSelectEvent = onSelectEvent,
                        onSelectDate = onSelectDate,
                    )

                CalendarView.AGENDA ->
                    AgendaSchedule(
                        date = date,
                        events = visibleEvents,
                        calendars = calendars,
                        selectedEventId = selectedEventId,
                        onSelectEvent = onSelectEvent,
                    )
            }
        }
    }
}

private const val TIMELINE_START_HOUR = 8
private const val TIMELINE_END_HOUR = 20
private const val TIMELINE_START_MINUTE = TIMELINE_START_HOUR * 60
private const val TIMELINE_END_MINUTE = TIMELINE_END_HOUR * 60
private const val TIMELINE_HOUR_COUNT = TIMELINE_END_HOUR - TIMELINE_START_HOUR
private const val TIMELINE_MINUTE_SPAN = TIMELINE_END_MINUTE - TIMELINE_START_MINUTE

@Composable
private fun WeekSchedule(
    date: LocalDate,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
) {
    val firstDayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    val leadingDays = (date.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
    val weekStart = date.minusDays(leadingDays.toLong())
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            Row(Modifier.fillMaxWidth().height(60.dp)) {
                Box(Modifier.width(54.dp))
                repeat(7) { index ->
                    val day = weekStart.plusDays(index.toLong())
                    val today = day == LocalDate.now()
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).uppercase(),
                            color = MutedInk,
                            fontSize = 10.sp,
                            letterSpacing = 1.sp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier
                                .size(31.dp)
                                .clip(CircleShape)
                                .background(
                                    if (today) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${day.dayOfMonth}",
                                color =
                                    if (today) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        Ink
                                    },
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = Line.copy(alpha = 0.7f))
            val allDayDays = weekStart.datesInWeek()
            val hasAllDayEvents =
                allDayDays.any { day ->
                    events.any { event -> event.isAllDay && !day.isBefore(event.date) && !day.isAfter(event.endDate) }
                }
            if (hasAllDayEvents) {
                Row(Modifier.fillMaxWidth().height(40.dp)) {
                    Box(Modifier.width(54.dp))
                    allDayDays.forEach { day ->
                        val allDayEvents =
                            events.filter { event ->
                                event.isAllDay && !day.isBefore(event.date) && !day.isAfter(event.endDate)
                            }
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .border(width = 0.5.dp, color = Line.copy(alpha = 0.55f)),
                        ) {
                            allDayEvents.firstOrNull()?.let { event ->
                                EventCard(
                                    event = event,
                                    color = calendars.firstOrNull { it.id == event.calendarId }?.color ?: Lavender,
                                    selected = event.id == selectedEventId,
                                    onClick = { onSelectEvent(event.id) },
                                    modifier = Modifier.fillMaxWidth().padding(1.dp).height(36.dp),
                                )
                            }
                            if (allDayEvents.size > 1) {
                                Text(
                                    "+${allDayEvents.size - 1}",
                                    color = MutedInk,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
            Row(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.width(54.dp).fillMaxHeight()) {
                    repeat(TIMELINE_HOUR_COUNT) { index ->
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopStart) {
                            Text(
                                formatTimelineHour(TIMELINE_START_HOUR + index),
                                color = MutedInk,
                                fontSize = 10.sp,
                            )
                        }
                    }
                }
                allDayDays.forEach { day ->
                    TimedEventsGrid(
                        day = day,
                        events = events,
                        calendars = calendars,
                        selectedEventId = selectedEventId,
                        onSelectEvent = onSelectEvent,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
            Row(Modifier.padding(start = 60.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                calendars.filter { it.visible }.forEach { calendar ->
                    LegendItem(
                        calendar.name,
                        calendarEventColors(calendar.color, isDarkPalette).accent,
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
) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            val allDayEvents =
                events.filter {
                    it.isAllDay && !date.isBefore(it.date) && !date.isAfter(it.endDate)
                }
            if (allDayEvents.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    allDayEvents.forEach { event ->
                        EventCard(
                            event = event,
                            color = calendars.firstOrNull { it.id == event.calendarId }?.color ?: Lavender,
                            selected = event.id == selectedEventId,
                            onClick = { onSelectEvent(event.id) },
                            timeLabel = "All day",
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        )
                    }
                }
            }
            Row(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.width(58.dp).fillMaxHeight()) {
                    repeat(TIMELINE_HOUR_COUNT) { index ->
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopStart) {
                            Text(
                                formatTimelineHour(TIMELINE_START_HOUR + index),
                                color = MutedInk,
                                fontSize = 10.sp,
                            )
                        }
                    }
                }
                TimedEventsGrid(
                    day = date,
                    events = events,
                    calendars = calendars,
                    selectedEventId = selectedEventId,
                    onSelectEvent = onSelectEvent,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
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
    modifier: Modifier = Modifier,
) {
    val dayRanges = events.mapNotNull { it.timedRangeOn(day) }
    val placements = remember(dayRanges) { layoutTimedEvents(dayRanges) }
    val hourLineColor = Line.copy(alpha = if (isDarkPalette) 0.32f else 0.5f)
    BoxWithConstraints(
        modifier =
            modifier
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .border(0.5.dp, Line.copy(alpha = 0.55f)),
    ) {
        val minuteHeight = maxHeight / TIMELINE_MINUTE_SPAN.toFloat()
        Canvas(Modifier.fillMaxSize()) {
            val hourHeight = size.height / TIMELINE_HOUR_COUNT
            val strokeWidth = 0.5.dp.toPx()
            (1 until TIMELINE_HOUR_COUNT).forEach { hour ->
                val y = hourHeight * hour
                drawLine(
                    color = hourLineColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = strokeWidth,
                )
            }
        }
        placements.forEach { placement ->
            val laneWidth = maxWidth / placement.laneCount.toFloat()
            val top = minuteHeight * (placement.startMinute - TIMELINE_START_MINUTE)
            val availableHeight = maxHeight - top
            val blockHeight =
                (minuteHeight * (placement.endMinute - placement.startMinute))
                    .coerceAtLeast(24.dp)
                    .coerceAtMost(availableHeight)
            val event = placement.value
            EventCard(
                event = event,
                color = calendars.firstOrNull { it.id == event.calendarId }?.color ?: Lavender,
                selected = event.id == selectedEventId,
                onClick = { onSelectEvent(event.id) },
                timeLabel = formatEventTimeRange(placement.startMinute, placement.endMinute),
                modifier =
                    Modifier
                        .offset(
                            x = laneWidth * placement.lane,
                            y = top,
                        ).width(laneWidth)
                        .height(blockHeight)
                        .padding(horizontal = 1.dp, vertical = 1.dp),
            )
        }
    }
}

private fun CalendarEntry.timedRangeOn(day: LocalDate): TimedEventRange<CalendarEntry>? {
    if (isAllDay || day.isBefore(date) || day.isAfter(endDate)) return null
    val startMinute =
        if (day == date) {
            start.hour * 60 + start.minute
        } else {
            0
        }
    val endMinute =
        if (day == endDate) {
            end.hour * 60 + end.minute
        } else {
            24 * 60
        }
    if (day.isAfter(date) && day == endDate && endMinute == 0) return null
    if (endMinute < startMinute) return null

    val visibleStart = maxOf(startMinute, TIMELINE_START_MINUTE)
    val visibleEnd = minOf(endMinute, TIMELINE_END_MINUTE)
    if (visibleStart >= TIMELINE_END_MINUTE) return null
    if (visibleEnd < visibleStart || (visibleEnd == visibleStart && startMinute != endMinute)) return null
    return TimedEventRange(this, visibleStart, visibleEnd)
}

private fun formatTimelineHour(hour: Int): String =
    LocalTime.of(hour % 24, 0).format(DateTimeFormatter.ofPattern("h a", Locale.getDefault()))

private fun formatEventTimeRange(
    startMinute: Int,
    endMinute: Int,
): String {
    val start =
        LocalTime.of(
            (startMinute / 60).coerceIn(0, 23),
            (startMinute % 60).coerceIn(0, 59),
        )
    val end =
        LocalTime.of(
            (endMinute / 60).mod(24),
            (endMinute % 60).coerceIn(0, 59),
        )
    val startClock = start.format(DateTimeFormatter.ofPattern("h:mm", Locale.getDefault()))
    val startPeriod = start.format(DateTimeFormatter.ofPattern("a", Locale.getDefault()))
    val endClockAndPeriod = end.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
    return if (startPeriod == end.format(DateTimeFormatter.ofPattern("a", Locale.getDefault()))) {
        "$startClock–$endClockAndPeriod"
    } else {
        "$startClock $startPeriod–$endClockAndPeriod"
    }
}

private fun LocalDate.datesInWeek(): List<LocalDate> = (0..6).map { plusDays(it.toLong()) }

@Composable
private fun EventCard(
    event: CalendarEntry,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    timeLabel: String? = null,
    modifier: Modifier = Modifier,
) {
    val eventColors = calendarEventColors(color, isDarkPalette)
    val shape = RoundedCornerShape(7.dp)
    BoxWithConstraints(
        modifier =
            modifier
                .clip(shape)
                .background(eventColors.container)
                .then(
                    if (selected) {
                        Modifier.border(1.2.dp, MaterialTheme.colorScheme.primary, shape)
                    } else {
                        Modifier
                    },
                ).clickable(onClick = onClick)
                .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
    ) {
        val blockMaxHeight = maxHeight
        val blockMaxWidth = maxWidth
        val narrowLane = blockMaxWidth < 104.dp
        val veryNarrowLane = blockMaxWidth < 64.dp
        val titleSize =
            when {
                veryNarrowLane -> 9.5.sp
                narrowLane -> 11.sp
                else -> 14.sp
            }
        val titleLineHeight =
            when {
                veryNarrowLane -> 11.sp
                narrowLane -> 13.sp
                else -> 16.sp
            }
        val showTime = blockMaxHeight >= 44.dp && blockMaxWidth >= 68.dp && timeLabel != null
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = if (narrowLane) 4.dp else 5.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                event.title,
                maxLines = if (blockMaxHeight < 34.dp) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                softWrap = true,
                style =
                    MaterialTheme.typography.labelLarge.copy(
                        fontSize = titleSize,
                        lineHeight = titleLineHeight,
                        fontWeight = FontWeight.SemiBold,
                    ),
                color = eventColors.onContainer,
            )
            if (showTime) {
                Text(
                    timeLabel,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = true,
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (narrowLane) 10.sp else 11.sp,
                            lineHeight = if (narrowLane) 12.sp else 14.sp,
                        ),
                    color = eventColors.onContainer.copy(alpha = 0.88f),
                )
            }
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
    val firstDayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    val leading = (first.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
    val start = first.minusDays(leading.toLong())
    val weekDays = (0..6).map { firstDayOfWeek.plus(it.toLong()) }
    val weekCount = (leading + month.lengthOfMonth() + 6) / 7
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(26.dp), tonalElevation = 1.dp) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                weekDays.forEach { day ->
                    Text(
                        day.getDisplayName(TextStyle.SHORT, Locale.getDefault()).uppercase(),
                        Modifier.weight(1f),
                        color = MutedInk,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(weekCount) { week ->
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(7) { col ->
                            val day = start.plusDays((week * 7 + col).toLong())
                            val dayEvents = events.filter { it.date == day }
                            val selected = day == date
                            val shape = RoundedCornerShape(14.dp)
                            Column(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(shape)
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLow
                                        },
                                    ).then(
                                        if (selected) {
                                            Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape)
                                        } else {
                                            Modifier
                                        },
                                    ).clickable { onSelectDate(day) }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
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
                                        if (selected) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Normal
                                        },
                                    fontSize = 12.sp,
                                )
                                Spacer(Modifier.height(5.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    dayEvents.take(4).forEach { event ->
                                        val calendarColor =
                                            calendars.firstOrNull { it.id == event.calendarId }?.color ?: Lavender
                                        val accent = calendarEventColors(calendarColor, isDarkPalette).accent
                                        Box(
                                            Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(accent)
                                                .clickable { onSelectEvent(event.id) },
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
private fun AgendaSchedule(
    date: LocalDate,
    events: List<CalendarEntry>,
    calendars: List<CalendarItem>,
    selectedEventId: String?,
    onSelectEvent: (String) -> Unit,
    rangeDays: Int = 29,
    rangeHeading: String = "Showing all upcoming events for",
    rangeLabel: String = "Next 30 days",
) {
    val endDate = date.plusDays(rangeDays.toLong())
    val rangeStartFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
    val rangeEndFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
    val dayHeaderFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.getDefault())
    val grouped =
        events
            .filter { !it.date.isBefore(date) && !it.date.isAfter(endDate) }
            .sortedWith(compareBy(CalendarEntry::date, CalendarEntry::isAllDay, CalendarEntry::start))
            .groupBy(CalendarEntry::date)
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(26.dp), tonalElevation = 1.dp) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            rangeHeading,
                            style = MaterialTheme.typography.labelLarge,
                            color = MutedInk,
                        )
                        Text(
                            "${date.format(rangeStartFormatter)} – ${endDate.format(rangeEndFormatter)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = Ink,
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        Text(
                            rangeLabel,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = MutedInk,
                        )
                    }
                }
            }
            grouped.forEach { (day, dayEvents) ->
                item {
                    val relativeDay =
                        when (day) {
                            date -> "Today"
                            date.plusDays(1) -> "Tomorrow"
                            else -> null
                        }
                    Text(
                        listOfNotNull(relativeDay, day.format(dayHeaderFormatter)).joinToString(" · "),
                        color = if (relativeDay == "Today") Lavender else MutedInk,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
                items(dayEvents, key = { it.id }) { event ->
                    val color = calendars.firstOrNull { it.id == event.calendarId }?.color ?: Lavender
                    val eventColors = calendarEventColors(color, isDarkPalette)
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
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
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
                                    .width(6.dp)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(eventColors.accent),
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
                                if (event.isAllDay) {
                                    "All day"
                                } else {
                                    "${event.start.format(
                                        DateTimeFormatter.ofPattern("h:mm"),
                                    )} – ${event.end.format(DateTimeFormatter.ofPattern("h:mm a"))}"
                                },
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
private fun EventEditorDialog(
    event: CalendarEntry,
    calendars: List<CalendarItem>,
    onDismiss: () -> Unit,
    onSave: suspend (original: CalendarEntry, updated: CalendarEntry) -> Unit,
    onDelete: suspend (String) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnClickOutside = false,
            ),
    ) {
        Inspector(
            event = event,
            calendars = calendars,
            onClose = onDismiss,
            onSave = onSave,
            onDelete = onDelete,
            modifier =
                Modifier
                    .widthIn(max = 620.dp)
                    .heightIn(max = 760.dp)
                    .fillMaxWidth(),
        )
    }
}

@Composable
private fun Inspector(
    event: CalendarEntry?,
    calendars: List<CalendarItem>,
    onClose: () -> Unit,
    onSave: suspend (original: CalendarEntry, updated: CalendarEntry) -> Unit,
    onDelete: suspend (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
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
            val canEdit =
                event.isUnsavedDraft ||
                    event.domainEvent == null ||
                    calendar?.mutable == true &&
                    (event.domainEvent.etag != null || event.isPendingCreate)
            val scheduleEditable =
                event.domainEvent?.let { domainEvent ->
                    domainEvent.recurrenceRule == null &&
                        domainEvent.recurrenceId == null &&
                        domainEvent.exceptionDates.isEmpty()
                } ?: true
            val calendarEditable = event.domainEvent == null || event.isUnsavedDraft
            var editing by remember(event.id) { mutableStateOf(event.isUnsavedDraft) }
            var editingBase by remember(event.id) {
                mutableStateOf(if (event.isUnsavedDraft) event else null)
            }
            var draft by remember(event.id) { mutableStateOf(event.editorDraft()) }
            var saving by remember(event.id) { mutableStateOf(false) }
            var saveError by remember(event.id) { mutableStateOf<String?>(null) }
            var calendarMenuExpanded by remember(event.id) { mutableStateOf(false) }
            var confirmDeleteEvent by remember(event.id) { mutableStateOf(false) }
            val draftError = draft.validationError(scheduleEditable)
            val scheduleError =
                draftError?.takeUnless {
                    it == "Add an event title." || it == "Choose a calendar."
                }
            val displayedCalendar =
                calendars.firstOrNull { it.id == if (editing) draft.calendarId else event.calendarId } ?: calendar

            fun saveDraft() {
                if (saving || draftError != null) return
                val original = editingBase ?: event
                val updated =
                    try {
                        draft.toCalendarEntry(original, scheduleEditable, calendarEditable)
                    } catch (failure: Exception) {
                        saveError = failure.message ?: "Could not validate this event."
                        return
                    }
                if (updated == original) {
                    editing = false
                    editingBase = null
                    return
                }
                scope.launch {
                    saving = true
                    saveError = null
                    try {
                        onSave(original, updated)
                        editing = false
                        editingBase = null
                    } catch (failure: Exception) {
                        saveError = failure.message?.take(140) ?: "Could not save this event."
                    } finally {
                        saving = false
                    }
                }
            }

            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (editing) {
                            if (event.isUnsavedDraft) "New event" else "Edit event"
                        } else {
                            "Event details"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            if (editing) {
                                if (!event.isUnsavedDraft) {
                                    editing = false
                                    editingBase = null
                                    draft = event.editorDraft()
                                    saveError = null
                                } else {
                                    onClose()
                                }
                            } else {
                                onClose()
                            }
                        },
                        enabled = !saving,
                    ) {
                        Icon(
                            Icons.Default.Close,
                            if (editing) "Cancel editing" else "Close event details",
                            tint = MutedInk,
                        )
                    }
                }
                val calendarColors =
                    displayedCalendar?.let { calendarEventColors(it.color, isDarkPalette) }
                if (!editing) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(116.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                Icons.Default.Event,
                                null,
                                tint = calendarColors?.accent ?: Lavender,
                                modifier = Modifier.size(28.dp),
                            )
                            Text("A moment in your day", color = MutedInk, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                if (editing) {
                    OutlinedTextField(
                        value = draft.title,
                        onValueChange = { draft = draft.copy(title = it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Title") },
                        leadingIcon = { Icon(Icons.Default.Edit, null, modifier = Modifier.size(18.dp)) },
                        shape = RoundedCornerShape(16.dp),
                        textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        singleLine = true,
                        enabled = !saving,
                        isError = draft.title.isBlank(),
                        supportingText =
                            if (draft.title.isBlank()) {
                                { Text("Add an event title.") }
                            } else {
                                null
                            },
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("All day", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = draft.isAllDay,
                            onCheckedChange = { draft = draft.copy(isAllDay = it) },
                            modifier = Modifier.semantics { contentDescription = "All-day event" },
                            enabled = !saving && scheduleEditable,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = draft.startDate,
                            onValueChange = { draft = draft.copy(startDate = it) },
                            modifier = Modifier.weight(1f),
                            label = { Text("Start date") },
                            placeholder = { Text("YYYY-MM-DD") },
                            shape = RoundedCornerShape(14.dp),
                            singleLine = true,
                            enabled = !saving && scheduleEditable,
                            isError = scheduleEditable && draftError != null,
                        )
                        OutlinedTextField(
                            value = draft.endDate,
                            onValueChange = { draft = draft.copy(endDate = it) },
                            modifier = Modifier.weight(1f),
                            label = { Text("End date") },
                            placeholder = { Text("YYYY-MM-DD") },
                            shape = RoundedCornerShape(14.dp),
                            singleLine = true,
                            enabled = !saving && scheduleEditable,
                            isError = scheduleEditable && draftError != null,
                        )
                    }
                    if (!draft.isAllDay) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = draft.startTime,
                                onValueChange = { draft = draft.copy(startTime = it) },
                                modifier = Modifier.weight(1f),
                                label = { Text("Starts") },
                                placeholder = { Text("09:30") },
                                shape = RoundedCornerShape(14.dp),
                                singleLine = true,
                                enabled = !saving && scheduleEditable,
                                isError = scheduleEditable && draftError != null,
                            )
                            OutlinedTextField(
                                value = draft.endTime,
                                onValueChange = { draft = draft.copy(endTime = it) },
                                modifier = Modifier.weight(1f),
                                label = { Text("Ends") },
                                placeholder = { Text("10:30") },
                                shape = RoundedCornerShape(14.dp),
                                singleLine = true,
                                enabled = !saving && scheduleEditable,
                                isError = scheduleEditable && draftError != null,
                            )
                        }
                        Text(
                            when (draft.timeKind) {
                                EventTimeKind.FLOATING -> "Floating time · no timezone"
                                EventTimeKind.ZONED -> "Times use ${draft.timeZoneId ?: "the system timezone"}"
                            },
                            color = MutedInk,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (!scheduleEditable) {
                        Text(
                            "This recurring event’s schedule is preserved. Recurrence editing is not available yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedInk,
                        )
                    }
                    scheduleError?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (calendarEditable) {
                        Text("Calendar", style = MaterialTheme.typography.labelMedium, color = MutedInk)
                        Box {
                            OutlinedButton(
                                onClick = { calendarMenuExpanded = true },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !saving,
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Box(
                                    Modifier.size(10.dp).clip(CircleShape).background(calendarColors?.accent ?: Lavender),
                                )
                                Text(displayedCalendar?.name ?: "Choose calendar", modifier = Modifier.weight(1f))
                                Icon(Icons.Default.KeyboardArrowDown, null)
                            }
                            DropdownMenu(
                                expanded = calendarMenuExpanded,
                                onDismissRequest = { calendarMenuExpanded = false },
                            ) {
                                calendars.filter { it.mutable }.forEach { choice ->
                                    DropdownMenuItem(
                                        text = { Text(choice.name) },
                                        onClick = {
                                            draft = draft.copy(calendarId = choice.id)
                                            calendarMenuExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                    } else {
                        Text("Calendar", style = MaterialTheme.typography.labelMedium, color = MutedInk)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(calendarColors?.accent ?: Lavender),
                            )
                            Text(calendar?.name ?: "Personal", fontWeight = FontWeight.Medium)
                        }
                    }
                    OutlinedTextField(
                        value = draft.location,
                        onValueChange = { draft = draft.copy(location = it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Location") },
                        shape = RoundedCornerShape(14.dp),
                        singleLine = true,
                        enabled = !saving,
                    )
                    OutlinedTextField(
                        value = draft.description,
                        onValueChange = { draft = draft.copy(description = it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Notes") },
                        shape = RoundedCornerShape(14.dp),
                        minLines = 3,
                        enabled = !saving,
                    )
                    saveError?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = { confirmDeleteEvent = true },
                            enabled = !saving,
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = ::saveDraft,
                            enabled = !saving && draftError == null && canEdit,
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(if (saving) "Saving…" else "Save")
                        }
                    }
                } else {
                    HorizontalDivider(color = Line)
                    Text(event.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    DetailRow(Icons.Default.DateRange, event.date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")))
                    DetailRow(
                        Icons.Default.Today,
                        if (event.isAllDay) {
                            "All day"
                        } else {
                            "${event.start.format(
                                DateTimeFormatter.ofPattern("h:mm a"),
                            )} – ${event.end.format(DateTimeFormatter.ofPattern("h:mm a"))}"
                        },
                    )
                    if (event.location.isNotBlank()) DetailRow(Icons.Default.Event, event.location)
                    DetailRow(Icons.Default.Notifications, event.reminder)
                    HorizontalDivider(color = Line)
                    Text("Calendar", style = MaterialTheme.typography.labelMedium, color = MutedInk)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Box(
                            Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(calendarColors?.accent ?: Lavender),
                        )
                        Text(calendar?.name ?: "Personal", fontWeight = FontWeight.Medium)
                        Spacer(Modifier.weight(1f))
                        Text(
                            when {
                                event.domainEvent == null -> "Demo"
                                calendar?.mutable == true -> "Test collection"
                                else -> "Read-only"
                            },
                            color = MutedInk,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    if (event.description.isNotBlank()) {
                        HorizontalDivider(color = Line)
                        Text("Notes", style = MaterialTheme.typography.labelMedium, color = MutedInk)
                        Text(event.description, color = Ink, style = MaterialTheme.typography.bodyMedium, lineHeight = 20.sp)
                    }
                    if (canEdit) {
                        OutlinedButton(
                            onClick = {
                                editingBase = event
                                draft = event.editorDraft()
                                editing = true
                                saveError = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Default.Edit, null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Edit event")
                        }
                    }
                    TextButton(
                        onClick = { confirmDeleteEvent = true },
                        enabled = canEdit,
                        modifier = Modifier.align(Alignment.Start),
                    ) {
                        Text("Delete event", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            if (confirmDeleteEvent) {
                AlertDialog(
                    onDismissRequest = { if (!saving) confirmDeleteEvent = false },
                    title = { Text(if (event.isUnsavedDraft) "Delete this draft?" else "Delete event?") },
                    text = {
                        Text(
                            if (event.isUnsavedDraft) {
                                "This new event has not been saved."
                            } else {
                                "This will queue the event for deletion from its calendar."
                            },
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                scope.launch {
                                    saving = true
                                    saveError = null
                                    try {
                                        onDelete(event.id)
                                        confirmDeleteEvent = false
                                        onClose()
                                    } catch (failure: Exception) {
                                        saveError = failure.message?.take(140) ?: "Could not delete this event."
                                        confirmDeleteEvent = false
                                    } finally {
                                        saving = false
                                    }
                                }
                            },
                            enabled = !saving,
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError,
                                ),
                        ) {
                            Icon(Icons.Default.Delete, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delete")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { confirmDeleteEvent = false },
                            enabled = !saving,
                        ) {
                            Text("Keep event")
                        }
                    },
                )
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
