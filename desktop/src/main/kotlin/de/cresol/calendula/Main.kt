package de.cresol.calendula

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import de.cresol.calendula.core.contacts.SpecialDateType
import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventDateTime
import de.cresol.calendula.core.domain.EventSchedule
import de.cresol.calendula.core.domain.RecurrenceEditScope
import de.cresol.calendula.core.domain.RecurrenceExpander
import de.cresol.calendula.core.ical.IcalendarCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.WeekFields
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.imageio.ImageIO
import kotlin.math.roundToInt

internal enum class CalendarView {
    DAY,
    WEEK,
    MULTI_DAY,
    MONTH,
    AGENDA,
}

internal fun CalendarView.label(multiDayViewDays: Int = 3): String =
    when (this) {
        CalendarView.DAY -> "Day"
        CalendarView.WEEK -> "Week"
        CalendarView.MULTI_DAY -> "$multiDayViewDays days"
        CalendarView.MONTH -> "Month"
        CalendarView.AGENDA -> "Agenda"
    }

internal data class CalendarItem(
    val id: String,
    val name: String,
    val color: Color,
    val owner: String,
    val mutable: Boolean = true,
    var visible: Boolean = true,
    val description: String = "",
    val isLocal: Boolean = false,
)

internal data class CalendarEntry(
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
    val colorOverride: Color? = null,
    val useNewEventDefaults: Boolean = false,
    val occurrenceStart: EventDateTime? = null,
)

private fun CalendarEntry.isRecurringEntry(): Boolean {
    val domain = domainEvent ?: return false
    return domain.recurrenceRule != null ||
        domain.recurrenceId != null ||
        domain.exceptionDates.isNotEmpty()
}

private data class PendingRecurringReschedule(
    val entry: CalendarEntry,
    val updated: CalendarEntry,
)

private fun sampleCalendars() =
    listOf(
        CalendarItem("birthdays", "Birthdays", CalendulaCalendarPalette.Pink, "jane@posteo.de"),
        CalendarItem("family", "Family", CalendulaCalendarPalette.Orange, "jane@posteo.de"),
        CalendarItem("personal", "Personal", CalendulaCalendarPalette.Green, "jane@posteo.de"),
        CalendarItem("fitness", "Fitness", CalendulaCalendarPalette.Purple, "Kalend"),
        CalendarItem("work", "Work", CalendulaCalendarPalette.Blue, "Kalend"),
        CalendarItem("holidays", "Holidays", CalendulaCalendarPalette.Teal, "Kalend"),
    )

private fun sampleEvents(
    today: LocalDate,
    locale: Locale,
): List<CalendarEntry> {
    val firstDayOfWeek = WeekFields.of(locale).firstDayOfWeek
    val leadingDays = (today.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
    val sun = today.minusDays(leadingDays.toLong())

    fun d(offset: Long): LocalDate = sun.plusDays(offset)

    val events = mutableListOf<CalendarEntry>()

    // Current active week events (matching F-Droid store screenshots)
    // Sunday (d0)
    events +=
        CalendarEntry(
            id = "w_sun_brunch",
            title = "Brunch with Mia",
            date = d(0),
            start = LocalTime.of(11, 0),
            end = LocalTime.of(13, 0),
            calendarId = "personal",
            location = "The Garden Cafe",
            description = "Weekend catch-up over brunch.",
        )
    events +=
        CalendarEntry(
            id = "w_sun_gym",
            title = "Gym",
            date = d(0),
            start = LocalTime.of(18, 0),
            end = LocalTime.of(19, 0),
            calendarId = "fitness",
        )

    // Monday (d1)
    events +=
        CalendarEntry(
            id = "w_mon_birthday",
            title = "Anna's birthday",
            date = d(1),
            start = LocalTime.MIDNIGHT,
            end = LocalTime.MIDNIGHT,
            calendarId = "birthdays",
            isAllDay = true,
        )
    events +=
        CalendarEntry(
            id = "w_mon_standup",
            title = "Team standup",
            date = d(1),
            start = LocalTime.of(9, 30),
            end = LocalTime.of(10, 0),
            calendarId = "work",
        )
    events +=
        CalendarEntry(
            id = "w_mon_sprint",
            title = "Sprint planning",
            date = d(1),
            start = LocalTime.of(10, 0),
            end = LocalTime.of(11, 30),
            calendarId = "work",
            description = "Sprint backlog grooming and sprint goal review.",
        )
    events +=
        CalendarEntry(
            id = "w_mon_dentist",
            title = "Dentist",
            date = d(1),
            start = LocalTime.of(14, 30),
            end = LocalTime.of(15, 15),
            calendarId = "personal",
        )
    events +=
        CalendarEntry(
            id = "w_mon_piano",
            title = "Piano",
            date = d(1),
            start = LocalTime.of(17, 0),
            end = LocalTime.of(18, 0),
            calendarId = "personal",
        )

    // Tuesday (d2)
    events +=
        CalendarEntry(
            id = "w_tue_standup",
            title = "Team standup",
            date = d(2),
            start = LocalTime.of(9, 30),
            end = LocalTime.of(10, 0),
            calendarId = "work",
            location = "Zoom",
            description = "Daily sync on the current sprint and blockers.",
        )
    events +=
        CalendarEntry(
            id = "w_tue_review",
            title = "Design review",
            date = d(2),
            start = LocalTime.of(13, 0),
            end = LocalTime.of(14, 30),
            calendarId = "work",
            description = "Walk through the new event cards and motion specs. Figma link in the chat.",
        )
    events +=
        CalendarEntry(
            id = "w_tue_piano",
            title = "Piano",
            date = d(2),
            start = LocalTime.of(17, 0),
            end = LocalTime.of(18, 0),
            calendarId = "personal",
        )

    // Wednesday (d3)
    events +=
        CalendarEntry(
            id = "w_wed_standup",
            title = "Team standup",
            date = d(3),
            start = LocalTime.of(9, 30),
            end = LocalTime.of(10, 0),
            calendarId = "work",
        )
    events +=
        CalendarEntry(
            id = "w_wed_demo",
            title = "Demo day",
            date = d(3),
            start = LocalTime.of(11, 0),
            end = LocalTime.of(12, 0),
            calendarId = "work",
            location = "Room 4.02",
            description = "Walk through the new onboarding flow. Bring the release notes and the test build.",
        )
    events +=
        CalendarEntry(
            id = "w_wed_lunch",
            title = "Lunch with Alex",
            date = d(3),
            start = LocalTime.of(12, 30),
            end = LocalTime.of(13, 30),
            calendarId = "personal",
            location = "Cafe Central",
        )
    events +=
        CalendarEntry(
            id = "w_wed_sync",
            title = "Sync with Lena",
            date = d(3),
            start = LocalTime.of(15, 30),
            end = LocalTime.of(16, 0),
            calendarId = "work",
        )
    events +=
        CalendarEntry(
            id = "w_wed_gym",
            title = "Gym",
            date = d(3),
            start = LocalTime.of(18, 0),
            end = LocalTime.of(19, 0),
            calendarId = "fitness",
        )

    // Thursday (d4)
    events +=
        CalendarEntry(
            id = "w_thu_standup",
            title = "Team standup",
            date = d(4),
            start = LocalTime.of(9, 30),
            end = LocalTime.of(10, 0),
            calendarId = "work",
        )
    events +=
        CalendarEntry(
            id = "w_thu_client",
            title = "Client call",
            date = d(4),
            start = LocalTime.of(10, 30),
            end = LocalTime.of(11, 30),
            calendarId = "work",
            description = "Review integration timelines and deliverables.",
        )
    events +=
        CalendarEntry(
            id = "w_thu_coffee",
            title = "Coffee with Sam",
            date = d(4),
            start = LocalTime.of(15, 30),
            end = LocalTime.of(16, 15),
            calendarId = "personal",
        )
    events +=
        CalendarEntry(
            id = "w_thu_movie",
            title = "Movie night",
            date = d(4),
            start = LocalTime.of(17, 30),
            end = LocalTime.of(20, 0),
            calendarId = "family",
        )

    // Friday (d5)
    events +=
        CalendarEntry(
            id = "w_fri_standup",
            title = "Team standup",
            date = d(5),
            start = LocalTime.of(9, 30),
            end = LocalTime.of(10, 0),
            calendarId = "work",
        )
    events +=
        CalendarEntry(
            id = "w_fri_retro",
            title = "Release retro",
            date = d(5),
            start = LocalTime.of(14, 0),
            end = LocalTime.of(15, 0),
            calendarId = "work",
            description = "Sprint retrospective and action items.",
        )

    // Saturday (d6)
    events +=
        CalendarEntry(
            id = "w_sat_holiday",
            title = "Day of German Unity",
            date = d(6),
            start = LocalTime.MIDNIGHT,
            end = LocalTime.MIDNIGHT,
            calendarId = "holidays",
            isAllDay = true,
        )
    events +=
        CalendarEntry(
            id = "w_sat_yoga",
            title = "Yoga",
            date = d(6),
            start = LocalTime.of(10, 0),
            end = LocalTime.of(11, 0),
            calendarId = "fitness",
        )
    events +=
        CalendarEntry(
            id = "w_sat_market",
            title = "Farmers market",
            date = d(6),
            start = LocalTime.of(11, 0),
            end = LocalTime.of(12, 0),
            calendarId = "personal",
        )
    events +=
        CalendarEntry(
            id = "w_sat_party",
            title = "Leo's party",
            date = d(6),
            start = LocalTime.of(15, 0),
            end = LocalTime.of(18, 0),
            calendarId = "family",
            location = "City Park",
        )

    // Month events spread across the current month (matching F-Droid Month screen)
    val monthStart = today.withDayOfMonth(1)
    val monthLength = today.lengthOfMonth()
    for (dayNum in 1..monthLength) {
        val date = monthStart.plusDays((dayNum - 1).toLong())
        // Avoid duplicating if already in active week
        if (date in d(0)..d(6)) continue

        val dow = date.dayOfWeek
        // Mon-Fri standup
        if (dow.value in 1..5) {
            events +=
                CalendarEntry(
                    id = "m_${dayNum}_standup",
                    title = "Team standup",
                    date = date,
                    start = LocalTime.of(9, 30),
                    end = LocalTime.of(10, 0),
                    calendarId = "work",
                )
        }
        // Gym on Mon, Tue, Thu
        if (dow.value in listOf(1, 2, 4)) {
            events +=
                CalendarEntry(
                    id = "m_${dayNum}_gym",
                    title = "Gym",
                    date = date,
                    start = LocalTime.of(18, 0),
                    end = LocalTime.of(19, 0),
                    calendarId = "fitness",
                )
        }
    }

    // Key showcase events for specific days of month
    fun addIfOutsideWeek(
        id: String,
        dayOfMonth: Int,
        entryFactory: (LocalDate) -> CalendarEntry,
    ) {
        if (dayOfMonth <= monthLength) {
            val date = monthStart.plusDays((dayOfMonth - 1).toLong())
            if (date !in d(0)..d(6)) {
                events += entryFactory(date)
            }
        }
    }

    addIfOutsideWeek("m_bookclub", 3) {
        CalendarEntry("m_bookclub", "Book club", it, LocalTime.of(19, 0), LocalTime.of(20, 30), "personal")
    }
    addIfOutsideWeek("m_dads_bday", 9) {
        CalendarEntry("m_dads_bday", "Dad's birthday", it, LocalTime.MIDNIGHT, LocalTime.MIDNIGHT, "birthdays", isAllDay = true)
    }
    addIfOutsideWeek("m_wedding", 12) {
        CalendarEntry("m_wedding", "Tom & Julia's wedding", it, LocalTime.MIDNIGHT, LocalTime.MIDNIGHT, "family", isAllDay = true)
    }
    addIfOutsideWeek("m_quarterly", 15) {
        CalendarEntry("m_quarterly", "Quarterly planning", it, LocalTime.of(9, 0), LocalTime.of(10, 30), "work")
    }
    addIfOutsideWeek("m_concert", 18) {
        CalendarEntry("m_concert", "Ólafur Arnalds concert", it, LocalTime.of(20, 0), LocalTime.of(22, 0), "personal")
    }
    addIfOutsideWeek("m_zoo", 20) {
        CalendarEntry("m_zoo", "Zoo trip", it, LocalTime.of(10, 0), LocalTime.of(13, 0), "family")
    }
    addIfOutsideWeek("m_car", 22) {
        CalendarEntry("m_car", "Car service", it, LocalTime.of(8, 0), LocalTime.of(9, 0), "personal")
    }

    return events
}

private fun Color.toCalendarHex(): String = "#%06X".format(toArgb() and 0xFFFFFF)

private fun parseRadicaleColor(colorHex: String?): Color? {
    val cleaned = colorHex?.trim()?.removePrefix("#") ?: return null
    if (cleaned.length != 6 && cleaned.length != 8) return null
    val rgbHex = cleaned.take(6)
    val rgb = rgbHex.toLongOrNull(16) ?: return null
    return Color(0xFF000000L or rgb)
}

private fun EventSchedule.startAsOccurrence(): EventDateTime =
    when (this) {
        is EventSchedule.AllDay -> EventDateTime.Date(startDate)
        is EventSchedule.Floating -> EventDateTime.Floating(start)
        is EventSchedule.Timed -> EventDateTime.Zoned(start)
    }

internal fun CalendarEvent.toCalendarEntry(
    isPendingCreate: Boolean = false,
    overrideSchedule: EventSchedule? = null,
    occurrenceKey: String? = null,
): CalendarEntry {
    val date: LocalDate
    val endDate: LocalDate
    val start: LocalTime
    val end: LocalTime
    val allDay: Boolean
    when (val eventSchedule = overrideSchedule ?: schedule) {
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
    val entryId =
        if (occurrenceKey != null) {
            "$uid|$recurrenceIdentity|occ:$occurrenceKey"
        } else {
            "$uid|$recurrenceIdentity"
        }
    return CalendarEntry(
        id = entryId,
        title = displayTitleForOccurrence(date),
        date = date,
        start = start,
        end = end,
        calendarId = calendarId,
        description = description,
        location = location,
        reminder = formatReminderSummary(reminderMinutes.orEmpty()),
        isAllDay = allDay,
        domainEvent = this,
        isPendingCreate = isPendingCreate,
        endDate = endDate,
        colorOverride = colorArgb?.let(::Color),
        occurrenceStart = recurrenceId ?: overrideSchedule?.startAsOccurrence()?.takeIf { occurrenceKey != null },
    )
}

private fun CalendarEntry.scheduleForEntry(template: EventSchedule? = null): EventSchedule =
    when (template) {
        is EventSchedule.Floating -> EventSchedule.Floating(LocalDateTime.of(date, start), LocalDateTime.of(endDate, end))
        is EventSchedule.Timed ->
            EventSchedule.Timed(
                ZonedDateTime.of(date, start, template.start.zone),
                ZonedDateTime.of(endDate, end, template.start.zone),
            )
        is EventSchedule.AllDay, null ->
            if (isAllDay) {
                EventSchedule.AllDay(date, endDate.plusDays(1))
            } else {
                EventSchedule.Timed(
                    ZonedDateTime.of(date, start, ZoneId.systemDefault()),
                    ZonedDateTime.of(endDate, end, ZoneId.systemDefault()),
                )
            }
    }

private fun CalendarEntry.editorTemplate(): CalendarEvent {
    val existing = domainEvent
    if (existing == null) {
        return CalendarEvent(
            uid = "$id@local.calendula.desktop",
            calendarId = calendarId,
            title = title,
            schedule = scheduleForEntry(),
            description = description,
            location = location,
        )
    }
    if (existing.recurrenceId == null && occurrenceStart != null) {
        return existing.copy(schedule = scheduleForEntry(existing.schedule))
    }
    return existing
}

internal fun CalendarEntry.editorDraft(): EventEditorDraft = EventEditorDraft.from(editorTemplate())

internal fun EventEditorDraft.toCalendarEntry(
    base: CalendarEntry,
    scheduleEditable: Boolean,
    calendarEditable: Boolean,
    recurrenceEditable: Boolean = false,
): CalendarEntry {
    val updatedEvent =
        toEvent(
            template = base.editorTemplate(),
            scheduleEditable = scheduleEditable,
            calendarEditable = calendarEditable,
            recurrenceEditable = recurrenceEditable,
        )
    return updatedEvent
        .toCalendarEntry(isPendingCreate = base.isPendingCreate)
        .copy(
            id = base.id,
            reminder =
                if (base.domainEvent != null) {
                    formatReminderSummary(updatedEvent.reminderMinutes.orEmpty())
                } else {
                    base.reminder
                },
            domainEvent = updatedEvent.takeIf { base.domainEvent != null },
            isUnsavedDraft = false,
            occurrenceStart = base.occurrenceStart,
        )
}

internal fun CalendarEvent.uiIdentity(): String {
    val recurrence =
        when (val value = recurrenceId) {
            null -> "master"
            is EventDateTime.Date -> "date:${value.value}"
            is EventDateTime.Floating -> "floating:${value.value}"
            is EventDateTime.Zoned -> "zoned:${value.value.toInstant()}[${value.value.zone.id}]"
        }
    return "$uid|$recurrence"
}

private fun CalendarSessionSnapshot.toExpandedEntries(
    centerDate: LocalDate,
    today: LocalDate,
): List<CalendarEntry> {
    val windowStart = minOf(centerDate, today).minusMonths(6).withDayOfMonth(1)
    val windowEnd = maxOf(centerDate, today).plusMonths(12)
    return RecurrenceExpander.expandOccurrences(events, windowStart, windowEnd).map { expanded ->
        expanded.master.toCalendarEntry(
            isPendingCreate = expanded.master.uiIdentity() in pendingCreateIds,
            overrideSchedule = expanded.schedule,
            occurrenceKey = expanded.occurrenceKey,
        )
    }
}

private fun CalendarSessionSnapshot.toCalendarItems(
    previous: List<CalendarItem> = emptyList(),
    calDavOwner: String = "CalDAV",
): List<CalendarItem> =
    calendars.mapIndexed { index, calendar ->
        val old = previous.firstOrNull { it.id == calendar.id }
        val serverColor = parseRadicaleColor(calendar.colorHex)
        CalendarItem(
            id = calendar.id,
            name =
                calendar.displayName?.takeIf(String::isNotBlank)
                    ?: calendar.href.encodedPathSegments.lastOrNull(String::isNotBlank)
                    ?: "Calendar ${index + 1}",
            color = serverColor ?: old?.color ?: CalendulaCalendarPalette.all[index % CalendulaCalendarPalette.all.size],
            owner = if (calendar.isLocal) "Local" else calDavOwner,
            mutable = calendar.id in writableCalendarIds,
            visible = old?.visible ?: true,
            description = calendar.description.orEmpty(),
            isLocal = calendar.isLocal,
        )
    }

private sealed interface ScreenDestination {
    data class Create(
        val draftId: String,
    ) : ScreenDestination

    data class Inspect(
        val eventId: String,
        val startEditing: Boolean,
    ) : ScreenDestination

    data object Search : ScreenDestination

    data object Settings : ScreenDestination

    data object AgendaRangePicker : ScreenDestination

    data object Calendar : ScreenDestination
}

internal fun parseRequestedUiScale(raw: String?): Float? =
    raw
        ?.trim()
        ?.toFloatOrNull()
        ?.takeIf { it.isFinite() && it in 0.5f..4.0f }

private const val MINIMUM_WINDOW_WIDTH_DP = 360f
private const val MINIMUM_WINDOW_HEIGHT_DP = 320f

internal fun computeWindowScaleRatio(
    awtDensity: Float,
    requestedUiScale: Float?,
): Float = ((requestedUiScale ?: awtDensity) / awtDensity.coerceAtLeast(0.5f)).coerceIn(0.5f, 4.0f)

internal fun computeInitialWindowSizePx(
    screenWidth: Int?,
    screenHeight: Int?,
    awtDensity: Float,
    requestedUiScale: Float?,
): Pair<Int, Int> {
    val ratio = computeWindowScaleRatio(awtDensity, requestedUiScale)
    val targetWidth = (1440f * ratio).roundToInt()
    val targetHeight = (900f * ratio).roundToInt()
    if (screenWidth != null && screenHeight != null && (screenWidth <= targetWidth || screenHeight <= targetHeight)) {
        return minOf(targetWidth, (screenWidth * 0.90).toInt()) to
            minOf(targetHeight, (screenHeight * 0.90).toInt())
    }
    return targetWidth to targetHeight
}

private data class StartupPreload(
    val preferencesStore: DesktopPreferencesStore,
    val preferences: CalendulaPreferences,
    val systemTheme: SystemThemeSnapshot?,
    val detectedUiScale: Float?,
    val accountSettings: CalDavAccountSettings,
    val accountConfiguration: CalDavAccountConfiguration,
    val session: DesktopCalendarSession,
    val cachedSnapshot: CalendarSessionSnapshot?,
)

fun main(args: Array<String>) {
    CrashReporter.install()
    val pendingCrashReport = CrashReporter.promptReport()
    val initialCommand = parseLaunchArgs(args)
    if (DesktopIpc.trySendToRunningInstance(initialCommand) || initialCommand.quit) {
        return
    }
    if (GraphicsEnvironment.isHeadless()) {
        System.err.println("Kalend requires an X11/XWayland DISPLAY to start.")
        return
    }
    val initialAwtDensity =
        runCatching {
            GraphicsEnvironment
                .getLocalGraphicsEnvironment()
                .defaultScreenDevice
                .defaultConfiguration
                .defaultTransform
                .scaleX
                .toFloat()
        }.getOrDefault(1f)
    val initialScreenMetrics =
        runCatching {
            val toolkit = java.awt.Toolkit.getDefaultToolkit()
            Triple(toolkit.screenSize.width, toolkit.screenSize.height, toolkit.screenResolution)
        }.getOrNull()
    val preloadFuture =
        CompletableFuture.supplyAsync {
            val preferencesFuture =
                CompletableFuture.supplyAsync {
                    val store = DesktopPreferencesStore()
                    store to store.load()
                }
            val themeFuture =
                CompletableFuture.supplyAsync {
                    runCatching { GtkThemeDetector.detect() }.getOrNull()
                }
            val scaleFuture =
                CompletableFuture.supplyAsync {
                    runCatching {
                        DisplayScaleDetector.detect(
                            awtDensity = initialAwtDensity,
                            screenWidthPx = initialScreenMetrics?.first,
                            screenHeightPx = initialScreenMetrics?.second,
                            screenDpi = initialScreenMetrics?.third,
                        )
                    }.getOrNull()
                }
            val sessionFuture =
                CompletableFuture.supplyAsync {
                    val accountSettings = CalDavAccountSettings()
                    val accountConfiguration = accountSettings.load()
                    val session =
                        DesktopCalendarSession(
                            account = accountConfiguration,
                            credentialProvider = { accountSettings.credentials(accountConfiguration) },
                        )
                    val cachedSnapshot = runCatching { session.cachedSnapshot() }.getOrNull()
                    Triple(accountSettings, accountConfiguration, session to cachedSnapshot)
                }

            val (preferencesStore, preferences) = preferencesFuture.join()
            val (accountSettings, accountConfiguration, sessionAndSnapshot) = sessionFuture.join()
            StartupPreload(
                preferencesStore = preferencesStore,
                preferences = preferences,
                systemTheme = themeFuture.join(),
                detectedUiScale = scaleFuture.join(),
                accountSettings = accountSettings,
                accountConfiguration = accountConfiguration,
                session = sessionAndSnapshot.first,
                cachedSnapshot = sessionAndSnapshot.second,
            )
        }
    val requestedUiScale =
        parseRequestedUiScale(
            System.getProperty("calendula.uiScale") ?: System.getenv("CALENDULA_UI_SCALE"),
        )
    application {
        // Compose the window before the preload finishes: the future runs on a
        // worker thread while Skiko initialises, and the real content replaces
        // the empty first frame once the session is ready.
        var preloadState by remember { mutableStateOf<StartupPreload?>(null) }
        LaunchedEffect(Unit) {
            preloadState = withContext(Dispatchers.IO) { preloadFuture.get() }
        }
        val preloadConsumed = remember { AtomicBoolean(false) }
        val awtDensity = initialAwtDensity
        val effectiveStartupScale =
            resolveEffectiveUiScale(
                explicitOverride = requestedUiScale,
                preference = preloadState?.preferences?.displayScale ?: DisplayScaleOption.AUTO,
                detectedScale = preloadState?.detectedUiScale,
                awtDensity = awtDensity,
            )
        val initialWindowSize =
            remember(awtDensity, effectiveStartupScale) {
                val (width, height) =
                    computeInitialWindowSizePx(
                        screenWidth = initialScreenMetrics?.first,
                        screenHeight = initialScreenMetrics?.second,
                        awtDensity = awtDensity,
                        requestedUiScale = effectiveStartupScale,
                    )
                width.dp to height.dp
            }
        val minimumDimension =
            remember(awtDensity, effectiveStartupScale) {
                val ratio = computeWindowScaleRatio(awtDensity, effectiveStartupScale)
                Dimension(
                    (MINIMUM_WINDOW_WIDTH_DP * ratio).roundToInt(),
                    (MINIMUM_WINDOW_HEIGHT_DP * ratio).roundToInt(),
                )
            }
        val windowState =
            rememberWindowState(
                width = initialWindowSize.first,
                height = initialWindowSize.second,
            )
        val residentMode = initialCommand.background
        var windowVisible by remember {
            mutableStateOf(!initialCommand.background)
        }
        var applicationStopping by remember { mutableStateOf(false) }
        val rawCommandChannel = remember { Channel<CalendulaLaunchCommand>(Channel.UNLIMITED) }
        val appCommandChannel = remember { Channel<CalendulaLaunchCommand>(Channel.UNLIMITED) }
        val appCommandFlow = remember(appCommandChannel) { appCommandChannel.receiveAsFlow() }
        val serverRef = remember { AtomicReference<AutoCloseable?>(null) }
        val activeSessionRef = remember { AtomicReference<DesktopCalendarSession?>(null) }
        val activeWindowRef = remember { AtomicReference<java.awt.Window?>(null) }

        fun shutdownCleanly() {
            // Leave the window composed: removing it disposes the Skiko scene while
            // the render thread is live, which aborts the VM ("pure virtual method
            // called"). Exit abruptly instead, closing IPC and SQLite off the EDT.
            val shutdown =
                Thread {
                    runCatching { serverRef.getAndSet(null)?.close() }
                    runCatching { activeSessionRef.getAndSet(null)?.close() }
                    Runtime.getRuntime().halt(0)
                }
            shutdown.isDaemon = true
            shutdown.name = "calendula-shutdown"
            shutdown.start()
        }
        DisposableEffect(Unit) {
            val server =
                DesktopIpc.startServer { command ->
                    if (command.quit) {
                        javax.swing.SwingUtilities.invokeLater { shutdownCleanly() }
                    } else {
                        rawCommandChannel.trySend(command)
                    }
                }
            serverRef.set(server)
            onDispose {
                serverRef.getAndSet(null)?.close()
            }
        }
        LaunchedEffect(rawCommandChannel) {
            for (command in rawCommandChannel) {
                if (command.quit) {
                    shutdownCleanly()
                }
                if (command.focus) {
                    windowVisible = true
                }
                appCommandChannel.trySend(command)
            }
        }
        val windowIcon by
            produceState<BitmapPainter?>(initialValue = null) {
                value =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            CalendarView::class.java.classLoader
                                .getResourceAsStream("kalend.png")
                                ?.use { ImageIO.read(it) }
                                ?.toComposeImageBitmap()
                                ?.let(::BitmapPainter)
                        }.getOrNull()
                    }
            }
        val previewKeyHandler = remember { AtomicReference<(KeyEvent) -> Boolean>({ false }) }
        if (!applicationStopping) {
            Window(
                // Stay hidden until the preload lands so the first thing on
                // screen is the finished window, never an empty frame.
                visible = windowVisible && preloadState != null,
                onCloseRequest = {
                    if (residentMode) {
                        windowVisible = false
                    } else {
                        shutdownCleanly()
                    }
                },
                title = "Kalend",
                icon = windowIcon,
                state = windowState,
                onKeyEvent = { previewKeyHandler.get()(it) },
            ) {
                DisposableEffect(window) {
                    activeWindowRef.set(window)
                    onDispose { activeWindowRef.compareAndSet(window, null) }
                }
                LaunchedEffect(window, minimumDimension) {
                    window.minimumSize = minimumDimension
                }
                LaunchedEffect(window, windowVisible, preloadState != null) {
                    if (windowVisible && preloadState != null) {
                        DesktopIpc.bringWindowToFront(window)
                    }
                }
                val preload = preloadState
                if (preload == null) {
                    // The window stays hidden until the preload lands; this
                    // branch only keeps the size and window state settled.
                    Box(Modifier.fillMaxSize())
                } else {
                    CalendulaWindowContent(
                        preload = preload,
                        awtDensity = awtDensity,
                        requestedUiScale = requestedUiScale,
                        initialCommand = initialCommand,
                        initialCrashReport = pendingCrashReport,
                        appCommandFlow = appCommandFlow,
                        previewKeyHandler = previewKeyHandler,
                        preloadConsumed = preloadConsumed,
                        onFocusWindow = { DesktopIpc.bringWindowToFront(window) },
                        onSessionChanged = { activeSessionRef.set(it) },
                        onOpenReminder = { date, eventId ->
                            windowVisible = true
                            rawCommandChannel.trySend(
                                CalendulaLaunchCommand(
                                    date = date,
                                    eventUid = eventId,
                                    focus = true,
                                ),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendulaWindowContent(
    preload: StartupPreload,
    awtDensity: Float,
    requestedUiScale: Float?,
    initialCommand: CalendulaLaunchCommand,
    initialCrashReport: String?,
    appCommandFlow: Flow<CalendulaLaunchCommand>,
    previewKeyHandler: AtomicReference<(KeyEvent) -> Boolean>,
    preloadConsumed: AtomicBoolean,
    onFocusWindow: () -> Unit,
    onSessionChanged: (DesktopCalendarSession) -> Unit,
    onOpenReminder: (LocalDate?, String?) -> Unit,
) {
    val preferencesStore = preload.preferencesStore
    val accountSettings = preload.accountSettings
    var preferences by remember { mutableStateOf(preload.preferences) }
    var accountConfiguration by remember { mutableStateOf(preload.accountConfiguration) }
    val systemTheme by
        produceState(initialValue = preload.systemTheme) {
            GtkThemeDetector.watchThemeChanges().collect { snapshot ->
                value = snapshot
            }
        }
    val pureBlack = preferences.appearanceMode == AppearanceMode.BLACK
    val darkTheme =
        when (preferences.appearanceMode) {
            AppearanceMode.SYSTEM ->
                systemTheme?.prefersDark
                    ?: (preload.preferences.appearanceMode == AppearanceMode.DARK)
            AppearanceMode.LIGHT -> false
            AppearanceMode.DARK, AppearanceMode.BLACK -> true
        }
    val activeGtkPalette =
        if (preferences.appearanceMode == AppearanceMode.SYSTEM && preferences.followGtkPalette) {
            systemTheme?.palette
        } else {
            null
        }
    val effectiveUiScale =
        resolveEffectiveUiScale(
            explicitOverride = requestedUiScale,
            preference = preferences.displayScale,
            detectedScale = preload.detectedUiScale,
            awtDensity = awtDensity,
        )
    CalendulaTheme(
        darkTheme = darkTheme,
        pureBlack = pureBlack,
        uiScale = effectiveUiScale,
        gtkPalette = activeGtkPalette,
        headingFont = preferences.headingFont,
        bodyFont = preferences.bodyFont,
        headingFontStamp = preferences.headingFontStamp,
        bodyFontStamp = preferences.bodyFontStamp,
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            CalendulaApp(
                preferences = preferences,
                onPreferencesChange = { updated ->
                    preferences = updated
                    preferencesStore.save(updated)
                },
                accountConfiguration = accountConfiguration,
                accountSettings = accountSettings,
                onAccountConfigurationChange = { accountConfiguration = it },
                previewKeyHandler = previewKeyHandler,
                initialCommand = initialCommand,
                initialCrashReport = initialCrashReport,
                commands = appCommandFlow,
                onFocusWindow = onFocusWindow,
                onSessionChanged = onSessionChanged,
                onOpenReminder = onOpenReminder,
                detectedUiScale = preload.detectedUiScale,
                consumeInitialPreload = {
                    if (preloadConsumed.compareAndSet(false, true)) {
                        preload.session to preload.cachedSnapshot
                    } else {
                        null
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CalendulaApp(
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    accountConfiguration: CalDavAccountConfiguration,
    accountSettings: CalDavAccountSettings,
    onAccountConfigurationChange: (CalDavAccountConfiguration) -> Unit,
    previewKeyHandler: AtomicReference<(KeyEvent) -> Boolean>,
    initialCommand: CalendulaLaunchCommand = CalendulaLaunchCommand(),
    initialCrashReport: String? = null,
    commands: Flow<CalendulaLaunchCommand>? = null,
    onFocusWindow: () -> Unit = {},
    onSessionChanged: (DesktopCalendarSession) -> Unit = {},
    onOpenReminder: (LocalDate?, String?) -> Unit = { _, _ -> },
    detectedUiScale: Float? = null,
    consumeInitialPreload: () -> Pair<DesktopCalendarSession, CalendarSessionSnapshot?>? = { null },
) {
    val formatLocale = remember { detectedFormatLocale() }
    val initialPreload = remember(accountConfiguration) { consumeInitialPreload() }
    val session =
        remember(accountConfiguration) {
            (
                initialPreload?.first
                    ?: DesktopCalendarSession(
                        account = accountConfiguration,
                        credentialProvider = { accountSettings.credentials(accountConfiguration) },
                    )
            ).also(onSessionChanged)
        }
    DisposableEffect(session) {
        onDispose { session.close() }
    }
    val today by
        produceState(LocalDate.now()) {
            while (true) {
                val now = ZonedDateTime.now()
                val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
                val millisUntilMidnight =
                    Duration.between(now, nextMidnight).toMillis().coerceAtLeast(1_000L)
                delay(millisUntilMidnight.coerceAtMost(60_000L))
                value = LocalDate.now()
            }
        }
    val currentDateTime by
        produceState(LocalDateTime.now()) {
            while (true) {
                delay(60_000L)
                value = LocalDateTime.now()
            }
        }
    val cachedSnapshot =
        remember(session) {
            if (initialPreload?.first === session) {
                initialPreload.second
            } else {
                runCatching { session.cachedSnapshot() }.getOrNull()
            }
        }
    val hasCachedCalendars = cachedSnapshot?.calendars?.isNotEmpty() == true
    val calDavOwner = formatCalDavOwner(accountConfiguration)
    val initialCalendars =
        if (hasCachedCalendars) {
            cachedSnapshot.toCalendarItems(calDavOwner = calDavOwner)
        } else {
            sampleCalendars()
        }
    val initialEvents =
        if (hasCachedCalendars) {
            cachedSnapshot.toExpandedEntries(today, today)
        } else {
            sampleEvents(today, formatLocale)
        }
    var selectedDate by remember { mutableStateOf(today) }
    var selectedView by remember { mutableStateOf(preferences.defaultView) }
    var lastDefaultView by remember { mutableStateOf(preferences.defaultView) }
    if (lastDefaultView != preferences.defaultView) {
        lastDefaultView = preferences.defaultView
        selectedView = preferences.defaultView
    }
    var selectedEventId by remember(session) { mutableStateOf<String?>(null) }
    var showInspector by remember(session) { mutableStateOf(false) }
    var editOnOpen by remember(session) { mutableStateOf(false) }
    var showSearch by remember(session) { mutableStateOf(false) }
    var showSettings by remember(session) { mutableStateOf(false) }
    var showShortcuts by remember(session) { mutableStateOf(false) }
    var showAgendaRangePicker by remember(session) { mutableStateOf(false) }
    var sessionAgendaRange by remember(session) { mutableStateOf<AgendaRange?>(null) }
    var lastSavedAgendaRange by remember { mutableStateOf(preferences.agendaRange) }
    if (lastSavedAgendaRange != preferences.agendaRange) {
        lastSavedAgendaRange = preferences.agendaRange
        sessionAgendaRange = null
    }
    var settingsInitialSection by remember(session) { mutableStateOf<SettingsSection?>(null) }
    var blockedRescheduleMessage by remember(session) { mutableStateOf<String?>(null) }
    var pendingRecurringReschedule by remember(session) { mutableStateOf<PendingRecurringReschedule?>(null) }
    var creationDraft by remember(session) { mutableStateOf<CalendarEntry?>(null) }
    var pendingCreationTemplateId by remember(session) { mutableStateOf<String?>(null) }
    var fabTemplatesOpen by remember(session) { mutableStateOf(false) }
    var quickAddOpen by remember(session) { mutableStateOf(false) }
    var quickAddText by remember(session) { mutableStateOf("") }
    var query by remember(session) { mutableStateOf("") }
    var showAccountSettings by remember(session) { mutableStateOf(false) }
    var autoCheckAccountOnOpen by remember(session) { mutableStateOf(false) }
    var crashReport by remember(initialCrashReport) { mutableStateOf(initialCrashReport) }
    var latestSnapshot by remember(session) { mutableStateOf(cachedSnapshot) }
    val calendars = remember(session) { mutableStateListOf(*initialCalendars.toTypedArray()) }
    val events = remember(session) { mutableStateListOf(*initialEvents.toTypedArray()) }
    var hasRemoteCalendars by remember(session) { mutableStateOf(hasCachedCalendars) }
    var writableCalendarId by remember(session) { mutableStateOf(cachedSnapshot?.writableCalendarId) }
    var writableCalendarIds by remember(session) {
        mutableStateOf(cachedSnapshot?.writableCalendarIds.orEmpty())
    }
    var pendingEventUid by remember { mutableStateOf<String?>(null) }
    var pendingIcsImport by remember { mutableStateOf<ParsedIcsImport?>(null) }
    var icsImportTargetId by remember { mutableStateOf<String?>(null) }
    var icsImportBusy by remember { mutableStateOf(false) }
    var accountSyncNonce by remember { mutableStateOf(0) }
    var syncing by remember { mutableStateOf(false) }
    var lastSyncMillis by remember { mutableStateOf(0L) }
    var changeBackupNonce by remember { mutableStateOf(0) }
    var connectionStatus by remember {
        mutableStateOf(
            when {
                hasCachedCalendars && initialCalendars.any { !it.isLocal } -> "Offline cache · sync ready"
                hasCachedCalendars -> "Local calendars"
                accountConfiguration.hasSavedPassword -> "Connecting to Radicale…"
                else -> "Demo events · configure CalDAV"
            },
        )
    }
    val scope = rememberCoroutineScope()

    val reminderScheduler =
        remember {
            runCatching {
                val stateFile = reminderStateFile()
                stateFile.parent?.let { Files.createDirectories(it) }
                ReminderScheduler(stateFile)
            }.getOrNull()
        }
    val linuxNotifications =
        remember {
            runCatching { LinuxNotifications() }.getOrNull()
        }
    DisposableEffect(linuxNotifications) {
        onDispose {
            runCatching { linuxNotifications?.close() }
        }
    }
    val reminderSignals = remember { Channel<Unit>(Channel.CONFLATED) }
    val latestReminderSnapshot = rememberUpdatedState(latestSnapshot)
    val latestReminderPreferences = rememberUpdatedState(preferences)
    val latestReminderToday = rememberUpdatedState(today)
    LaunchedEffect(
        latestSnapshot,
        preferences.remindersEnabled,
        preferences.snoozeMinutes,
        preferences.allDayReminderTimeMinutes,
        today,
    ) {
        reminderSignals.trySend(Unit)
    }
    LaunchedEffect(session, reminderScheduler, linuxNotifications) {
        if (reminderScheduler == null) return@LaunchedEffect
        var expandedSnapshot: CalendarSessionSnapshot? = null
        var expandedToday: LocalDate? = null
        var expandedEntries: List<CalendarEntry>? = null
        while (true) {
            val snapshot = latestReminderSnapshot.value
            val currentToday = latestReminderToday.value
            if (snapshot != null) {
                try {
                    var entries = expandedEntries
                    if (
                        entries == null ||
                        snapshot !== expandedSnapshot ||
                        currentToday != expandedToday
                    ) {
                        entries =
                            withContext(Dispatchers.IO) {
                                reminderEntries(snapshot, currentToday)
                            }
                        expandedSnapshot = snapshot
                        expandedToday = currentToday
                        expandedEntries = entries
                    }
                    val currentEntries = entries ?: emptyList()
                    val currentPreferences = latestReminderPreferences.value
                    withContext(Dispatchers.IO) {
                        reminderScheduler.reconcile(
                            events = currentEntries,
                            preferences = currentPreferences,
                            deliver = { alert ->
                                val notifications = linuxNotifications
                                if (notifications == null) {
                                    false
                                } else {
                                    notifications.deliver(
                                        alert = alert,
                                        onOpen = {
                                            scope.launch {
                                                onOpenReminder(alert.date, alert.eventId)
                                                withContext(Dispatchers.IO) {
                                                    runCatching { reminderScheduler.dismiss(alert) }
                                                }
                                            }
                                        },
                                        onSnooze = {
                                            scope.launch {
                                                val snoozeMinutes =
                                                    latestReminderPreferences.value.snoozeMinutes
                                                withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        reminderScheduler.snooze(
                                                            alert,
                                                            snoozeMinutes,
                                                        )
                                                    }
                                                }
                                                reminderSignals.trySend(Unit)
                                            }
                                        },
                                        onDismiss = {
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    runCatching { reminderScheduler.dismiss(alert) }
                                                }
                                                reminderSignals.trySend(Unit)
                                            }
                                        },
                                    )
                                }
                            },
                        )
                    }
                } catch (cancellation: kotlin.coroutines.cancellation.CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    // Reminder delivery must never take down the calendar; retry on the next tick.
                }
            }
            withTimeoutOrNull(REMINDER_RECONCILE_INTERVAL_MILLIS) {
                reminderSignals.receive()
            }
        }
    }

    val selectedEvent = events.firstOrNull { it.id == selectedEventId }
    var lastCreationDraft by remember(session) { mutableStateOf<CalendarEntry?>(null) }
    var lastInspectedEvent by remember(session) { mutableStateOf<CalendarEntry?>(null) }
    if (creationDraft != null) lastCreationDraft = creationDraft
    if (selectedEvent != null) lastInspectedEvent = selectedEvent

    fun step(direction: Long) {
        selectedDate =
            when (selectedView) {
                CalendarView.DAY -> selectedDate.plusDays(direction)
                CalendarView.WEEK -> selectedDate.plusWeeks(direction)
                CalendarView.MULTI_DAY -> selectedDate.plusDays(preferences.multiDayViewDays * direction)
                CalendarView.MONTH -> selectedDate.plusMonths(direction)
                CalendarView.AGENDA -> selectedDate.plusMonths(direction)
            }
    }

    fun findEntryByUid(
        uid: String,
        preferredDate: LocalDate = selectedDate,
    ): CalendarEntry? {
        val matches =
            events.filter {
                it.domainEvent?.uid == uid || it.id == uid || it.id.startsWith("$uid|")
            }
        return matches.firstOrNull { !it.endDate.isBefore(preferredDate) } ?: matches.firstOrNull()
    }

    fun applySnapshot(snapshot: CalendarSessionSnapshot) {
        val previousCalendars = calendars.toList()
        val newCalendars =
            snapshot.toCalendarItems(
                previous = previousCalendars,
                calDavOwner = formatCalDavOwner(accountConfiguration),
            )
        val newEvents = snapshot.toExpandedEntries(selectedDate, today)
        latestSnapshot = snapshot
        calendars.clear()
        calendars.addAll(newCalendars)
        events.clear()
        events.addAll(newEvents)
        if (preferences.autoBackupEnabled && preferences.autoBackupAfterChanges) {
            changeBackupNonce++
        }
        hasRemoteCalendars = snapshot.calendars.isNotEmpty()
        writableCalendarId = snapshot.writableCalendarId
        writableCalendarIds = snapshot.writableCalendarIds
        val uidToOpen = pendingEventUid
        if (uidToOpen != null) {
            findEntryByUid(uidToOpen)?.let { matched ->
                pendingEventUid = null
                selectedDate = matched.date
                selectedEventId = matched.id
                creationDraft = null
                showSearch = false
                editOnOpen = false
                showInspector = true
            }
        } else if (selectedEventId != null && newEvents.none { it.id == selectedEventId }) {
            selectedEventId = null
        }
    }

    fun createLocalCalendarWithResult(
        name: String,
        color: Color,
        description: String,
        onResult: (Boolean) -> Unit,
    ) {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    session.createLocalCalendar(name, color.toCalendarHex(), description)
                    session.cachedSnapshot()
                }
            }.onSuccess { snapshot ->
                applySnapshot(snapshot)
                onResult(true)
            }.onFailure { failure ->
                connectionStatus = failure.message ?: "Could not create the local calendar"
                onResult(false)
            }
        }
    }

    fun createLocalCalendar(
        name: String,
        color: Color,
        description: String,
    ) {
        createLocalCalendarWithResult(name, color, description) {}
    }

    fun updateLocalCalendar(
        calendarId: String,
        name: String,
        color: Color,
        description: String,
    ) {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    session.updateLocalCalendar(calendarId, name, color.toCalendarHex(), description)
                    session.cachedSnapshot()
                }
            }.onSuccess { snapshot ->
                applySnapshot(snapshot)
            }.onFailure { failure ->
                connectionStatus = failure.message ?: "Could not update the local calendar"
            }
        }
    }

    fun deleteLocalCalendar(calendarId: String) {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    session.deleteLocalCalendar(calendarId)
                    session.cachedSnapshot()
                }
            }.onSuccess { snapshot ->
                applySnapshot(snapshot)
            }.onFailure { failure ->
                connectionStatus = failure.message ?: "Could not delete the local calendar"
            }
        }
    }

    suspend fun createServerCalendar(
        name: String,
        color: Color,
        description: String,
    ) {
        val snapshot =
            withContext(Dispatchers.IO) {
                session.createServerCalendar(
                    displayName = name,
                    colorHex = color.toCalendarHex(),
                    description = description,
                )
                session.cachedSnapshot()
            }
        applySnapshot(snapshot)
    }

    suspend fun updateServerCalendar(
        calendarId: String,
        name: String,
        color: Color,
        description: String,
    ) {
        val snapshot =
            withContext(Dispatchers.IO) {
                session.updateServerCalendar(
                    calendarId = calendarId,
                    displayName = name,
                    colorHex = color.toCalendarHex(),
                    description = description,
                )
                session.cachedSnapshot()
            }
        applySnapshot(snapshot)
    }

    suspend fun deleteServerCalendar(calendarId: String) {
        val snapshot =
            withContext(Dispatchers.IO) {
                session.deleteServerCalendar(calendarId)
                session.cachedSnapshot()
            }
        applySnapshot(snapshot)
    }

    val specialDatesEngine = remember(session) { SpecialDatesSyncEngine(session) }

    fun syncSpecialDates(updated: CalendulaPreferences) {
        scope.launch {
            val outcome = withContext(Dispatchers.IO) { specialDatesEngine.sync(updated) }
            applySnapshot(outcome.snapshot)
            onPreferencesChange(outcome.preferences)
        }
    }

    fun applySpecialDateReminders(
        type: SpecialDateType,
        minutes: List<Int>,
    ) {
        scope.launch {
            val outcome =
                withContext(Dispatchers.IO) {
                    specialDatesEngine.applyReminders(type, minutes, preferences)
                }
            applySnapshot(outcome.snapshot)
            onPreferencesChange(outcome.preferences)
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
                lastSyncMillis = System.currentTimeMillis()
                val report = result.syncReport
                connectionStatus =
                    when {
                        result.snapshot.calendars.isEmpty() -> "Connected · no calendars found"
                        result.snapshot.writableCalendarIds.isEmpty() -> "Connected · read-only"
                        report == null -> "Synced · ${result.snapshot.calendars.size} calendar(s)"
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

    fun syncAfterMutation() {
        val hasSyncedCalendars = latestSnapshot?.calendars?.any { !it.isLocal } == true
        if (!hasSyncedCalendars && !accountConfiguration.hasSavedPassword) return
        scope.launch {
            runCatching {
                val pushed = withContext(Dispatchers.IO) { session.pushPending() }
                applySnapshot(pushed.snapshot)
            }
            syncNow()
        }
    }

    suspend fun saveEntry(
        original: CalendarEntry,
        updated: CalendarEntry,
        editScope: RecurrenceEditScope = RecurrenceEditScope.ENTIRE_SERIES,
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
                syncAfterMutation()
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
                        when {
                            updatedEvent.calendarId != originalEvent.calendarId ->
                                session.moveEvent(originalEvent, updatedEvent)

                            original.isRecurringEntry() -> {
                                when (editScope) {
                                    RecurrenceEditScope.THIS_OCCURRENCE -> {
                                        val occurrence =
                                            original.occurrenceStart
                                                ?: originalEvent.recurrenceId
                                                ?: throw IllegalStateException("The occurrence is no longer available.")
                                        session.updateOccurrence(originalEvent, occurrence, updatedEvent)
                                    }

                                    RecurrenceEditScope.THIS_AND_FOLLOWING -> {
                                        val occurrence =
                                            original.occurrenceStart
                                                ?: originalEvent.recurrenceId
                                                ?: throw IllegalStateException("The occurrence is no longer available.")
                                        session.updateFromOccurrence(originalEvent, occurrence, updatedEvent)
                                    }

                                    RecurrenceEditScope.ENTIRE_SERIES ->
                                        session.updateSeries(originalEvent, original.occurrenceStart, updatedEvent)
                                }
                            }

                            else -> session.updateEvent(originalEvent, updatedEvent)
                        }
                        session.cachedSnapshot()
                    }
                applySnapshot(snapshot)
                syncAfterMutation()
            }
        }
        if (original.isUnsavedDraft) creationDraft = null
    }

    suspend fun deleteEntry(
        id: String,
        editScope: RecurrenceEditScope = RecurrenceEditScope.THIS_OCCURRENCE,
    ) {
        val entry = events.firstOrNull { it.id == id }
        if (entry == null) {
            if (creationDraft?.id == id) creationDraft = null
            return
        }

        val domainEvent = entry.domainEvent
        if (entry.isUnsavedDraft || domainEvent == null) {
            events.removeAll { it.id == id }
            if (selectedEventId == id) selectedEventId = null
        } else {
            val snapshot =
                withContext(Dispatchers.IO) {
                    session.deleteEvent(domainEvent, entry.occurrenceStart, editScope)
                    session.cachedSnapshot()
                }
            applySnapshot(snapshot)
            syncAfterMutation()
        }
    }

    fun duplicateEntry(id: String) {
        val source = events.firstOrNull { it.id == id } ?: return
        creationDraft =
            if (hasRemoteCalendars) {
                val targetCalendarId =
                    source.calendarId.takeIf { it in writableCalendarIds }
                        ?: writableCalendarId
                        ?: return
                val schedule =
                    when (val existing = source.domainEvent?.schedule) {
                        is EventSchedule.AllDay,
                        is EventSchedule.Floating,
                        is EventSchedule.Timed,
                        -> existing
                        null ->
                            if (source.isAllDay) {
                                EventSchedule.AllDay(source.date, source.endDate.plusDays(1))
                            } else {
                                EventSchedule.Timed(
                                    ZonedDateTime.of(source.date, source.start, ZoneId.systemDefault()),
                                    ZonedDateTime.of(source.endDate, source.end, ZoneId.systemDefault()),
                                )
                            }
                    }
                val srcDomain = source.domainEvent
                CalendarEvent(
                    uid = "${UUID.randomUUID()}@calendula.desktop",
                    calendarId = targetCalendarId,
                    title = source.title,
                    schedule = schedule,
                    description = source.description,
                    location = source.location,
                    reminderMinutes = srcDomain?.reminderMinutes,
                    availability = srcDomain?.availability,
                    status = srcDomain?.status,
                    visibility = srcDomain?.visibility,
                    colorArgb = srcDomain?.colorArgb,
                    guests = srcDomain?.guests,
                ).toCalendarEntry().copy(isUnsavedDraft = true)
            } else {
                val targetCalendarId =
                    source.calendarId.takeIf { calId ->
                        calendars.any { it.id == calId && it.mutable }
                    }
                        ?: calendars.firstOrNull { it.mutable && it.visible }?.id
                        ?: calendars.firstOrNull { it.visible }?.id
                        ?: calendars.firstOrNull { it.mutable }?.id
                        ?: "personal"
                source.copy(
                    id = "draft-${UUID.randomUUID()}",
                    calendarId = targetCalendarId,
                    domainEvent = null,
                    isPendingCreate = false,
                    isUnsavedDraft = true,
                )
            }
        showSettings = false
        showSearch = false
        showInspector = false
        editOnOpen = false
    }

    fun shareEntryAsIcs(entry: CalendarEntry) {
        val domainEvent = entry.editorTemplate()
        val encoded = runCatching { IcalendarCodec().encode(domainEvent) }.getOrNull() ?: return
        val safeName =
            entry.title
                .replace(Regex("[^A-Za-z0-9._-]+"), "-")
                .trim('-')
                .ifBlank { "event" }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val chosenPath =
                        XdgFilePortal.saveFile(
                            title = "Export event (.ics)",
                            suggestedFileName = "$safeName.ics",
                            initialDirectory = Path.of(System.getProperty("user.home")),
                        )
                    if (chosenPath != null) {
                        Files.writeString(chosenPath, encoded)
                    }
                    chosenPath
                }
            }.onSuccess { savedPath ->
                if (savedPath != null) {
                    connectionStatus = "Exported ${savedPath.fileName}"
                }
            }.onFailure { failure ->
                connectionStatus = failure.message?.take(72) ?: "Could not export .ics"
            }
        }
    }

    suspend fun exportCalendarsBackup(): String? {
        val snapshot = withContext(Dispatchers.IO) { session.cachedSnapshot() }
        return withContext(Dispatchers.IO) {
            val chosenPath =
                XdgFilePortal.saveFile(
                    title = "Export backup (.ics)",
                    suggestedFileName = manualBackupFileName(),
                    initialDirectory = Path.of(System.getProperty("user.home")),
                ) ?: return@withContext null
            val count = CalendarBackup.writeBackup(chosenPath, snapshot.events)
            "Exported $count event${if (count == 1) "" else "s"} to ${chosenPath.fileName}."
        }
    }

    suspend fun copyCalendarEvents(
        sourceCalendarId: String,
        targetCalendarId: String,
        onProgress: (Int, Int) -> Unit,
    ): CalendarCopyResult {
        val (result, updatedSnapshot) =
            withContext(Dispatchers.IO) {
                val snapshot = session.cachedSnapshot()
                val copied =
                    runCalendarCopy(
                        events = snapshot.events,
                        sourceCalendarId = sourceCalendarId,
                        targetCalendarId = targetCalendarId,
                        existing = snapshot.events,
                        onProgress = { done, total ->
                            scope.launch(Dispatchers.Main.immediate) { onProgress(done, total) }
                        },
                    ) { events ->
                        session.createEventGroup(events)
                    }
                copied to session.cachedSnapshot()
            }
        if (result.imported > 0) {
            applySnapshot(updatedSnapshot)
            syncAfterMutation()
        }
        return result
    }

    suspend fun importCalendarBackup(
        incoming: List<CalendarEvent>,
        targetCalendarId: String,
    ): BackupRestoreResult {
        val (result, updatedSnapshot) =
            withContext(Dispatchers.IO) {
                val snapshot = session.cachedSnapshot()
                val existing = snapshot.events.filter { it.calendarId == targetCalendarId }
                val restored =
                    CalendarBackup.restoreEvents(
                        incoming = incoming,
                        existing = existing,
                        targetCalendarId = targetCalendarId,
                    ) { events ->
                        session.createEventGroup(events)
                    }
                restored to session.cachedSnapshot()
            }
        if (result.imported > 0) {
            applySnapshot(updatedSnapshot)
            syncAfterMutation()
        }
        return result
    }

    fun openIcsFile(rawPath: String) {
        scope.launch {
            val loaded =
                runCatching {
                    withContext(Dispatchers.IO) {
                        val path = Path.of(rawPath)
                        if (!Files.isRegularFile(path)) error("Couldn't open that .ics file.")
                        ParsedIcsImport(
                            fileName = path.fileName?.toString()?.takeIf(String::isNotBlank) ?: "calendar.ics",
                            events = CalendarBackup.parseBackupFile(path),
                        )
                    }
                }
            loaded
                .onSuccess { parsed ->
                    if (parsed.events.isEmpty()) {
                        connectionStatus = "No events found in this file."
                    } else {
                        pendingIcsImport = parsed
                        val writable = calendars.filter { it.mutable }
                        icsImportTargetId =
                            preferences.defaultCalendarId?.takeIf { id -> writable.any { it.id == id } }
                                ?: writable.firstOrNull()?.id
                        if (writable.isEmpty()) syncNow()
                    }
                }.onFailure { failure ->
                    connectionStatus = failure.message?.take(120) ?: "Couldn't read this file."
                }
        }
    }

    fun newEventDraft(
        date: LocalDate,
        startTime: LocalTime?,
        quickEvent: QuickEvent?,
    ): CalendarEntry? {
        val eventDate = quickEvent?.date ?: date
        val eventStart = quickEvent?.start ?: startTime
        val start =
            if (eventStart == null && eventDate == today) {
                ZonedDateTime
                    .now()
                    .withMinute(0)
                    .withSecond(0)
                    .withNano(0)
                    .plusHours(1)
            } else {
                ZonedDateTime.of(
                    eventDate,
                    eventStart ?: LocalTime.of(9, 0),
                    ZoneId.systemDefault(),
                )
            }

        fun writable(calendarId: String): Boolean =
            if (hasRemoteCalendars) {
                calendarId in writableCalendarIds
            } else {
                calendars.any { it.id == calendarId && it.mutable }
            }
        val preferredCalendarId =
            quickEvent?.calendarId?.takeIf(::writable)
                ?: preferences.defaultCalendarId?.takeIf(::writable)
        val base =
            if (hasRemoteCalendars) {
                val targetCalendarId = preferredCalendarId ?: writableCalendarId ?: return null
                val end = start.plusMinutes(preferences.durationFor(targetCalendarId))
                CalendarEvent(
                    uid = "${UUID.randomUUID()}@calendula.desktop",
                    calendarId = targetCalendarId,
                    title = "",
                    schedule = EventSchedule.Timed(start, end),
                    reminderMinutes = preferences.reminderFor(targetCalendarId, allDay = false),
                ).toCalendarEntry().copy(isUnsavedDraft = true, useNewEventDefaults = true)
            } else {
                val targetCalendarId =
                    preferredCalendarId
                        ?: calendars.firstOrNull { it.visible && it.mutable }?.id
                        ?: calendars.firstOrNull { it.visible }?.id
                        ?: "personal"
                val end = start.plusMinutes(preferences.durationFor(targetCalendarId))
                CalendarEntry(
                    id = "draft-${UUID.randomUUID()}",
                    title = "",
                    date = start.toLocalDate(),
                    start = start.toLocalTime(),
                    end = end.toLocalTime(),
                    endDate = end.toLocalDate(),
                    calendarId = targetCalendarId,
                    reminder =
                        formatReminderSummary(
                            preferences.reminderFor(targetCalendarId, allDay = false),
                        ),
                    isUnsavedDraft = true,
                    useNewEventDefaults = true,
                )
            }
        if (quickEvent == null) return base
        val applied =
            base
                .editorDraft()
                .withQuickEvent(quickEvent, preferences, calendars)
                .toCalendarEntry(base, scheduleEditable = true, calendarEditable = true)
                .copy(isUnsavedDraft = true, useNewEventDefaults = true)
        return applied.copy(
            reminder =
                formatReminderSummary(
                    preferences.reminderFor(applied.calendarId, allDay = applied.isAllDay),
                ),
        )
    }

    fun createEventDraft(
        date: LocalDate = selectedDate,
        startTime: LocalTime? = null,
        templateId: String? = null,
        quickEvent: QuickEvent? = null,
    ) {
        creationDraft = newEventDraft(date, startTime, quickEvent) ?: return
        pendingCreationTemplateId = templateId
        if (templateId != null && preferences.eventTemplates.any { it.id == templateId }) {
            onPreferencesChange(
                preferences.copy(
                    recentTemplateIds = preferences.recentTemplateIds.withRecentTemplate(templateId),
                ),
            )
        }
        showSettings = false
        showSearch = false
        showInspector = false
        editOnOpen = false
    }

    fun commitReschedule(
        pending: PendingRecurringReschedule,
        editScope: RecurrenceEditScope,
    ) {
        scope.launch {
            runCatching {
                saveEntry(pending.entry, pending.updated, editScope)
            }.onFailure { failure ->
                connectionStatus =
                    failure.message?.take(72)?.ifBlank { null } ?: "Could not reschedule event"
            }
        }
    }

    fun rescheduleEntry(
        entry: CalendarEntry,
        targetDate: LocalDate,
        newStart: LocalTime,
    ) {
        val originalEvent = entry.domainEvent ?: return
        val updatedSchedule =
            when (val existing = originalEvent.schedule) {
                is EventSchedule.Timed -> {
                    val duration = Duration.between(existing.start, existing.end)
                    val start = ZonedDateTime.of(targetDate, newStart, existing.start.zone)
                    EventSchedule.Timed(start = start, end = start.plus(duration))
                }
                is EventSchedule.Floating -> {
                    val duration = Duration.between(existing.start, existing.end)
                    val start = LocalDateTime.of(targetDate, newStart)
                    EventSchedule.Floating(start = start, end = start.plus(duration))
                }
                is EventSchedule.AllDay -> return
            }
        val updatedEvent = originalEvent.copy(schedule = updatedSchedule)
        val updatedEntry =
            updatedEvent
                .toCalendarEntry(isPendingCreate = entry.isPendingCreate)
                .copy(
                    id = entry.id,
                    reminder = entry.reminder,
                    occurrenceStart = entry.occurrenceStart,
                )
        val pending = PendingRecurringReschedule(entry = entry, updated = updatedEntry)
        if (entry.isRecurringEntry() || entry.occurrenceStart != null) {
            pendingRecurringReschedule = pending
        } else {
            commitReschedule(pending, RecurrenceEditScope.ENTIRE_SERIES)
        }
    }

    LaunchedEffect(
        session,
        preferences.specialDatesEnabled,
        preferences.specialDatesTypes,
        preferences.specialDatesTitleTemplates,
        preferences.specialDatesShowYear,
        preferences.specialDatesVcardPaths,
    ) {
        if (!preferences.specialDatesEnabled) return@LaunchedEffect
        val outcome = withContext(Dispatchers.IO) { specialDatesEngine.sync(preferences) }
        applySnapshot(outcome.snapshot)
        if (outcome.preferences != preferences) onPreferencesChange(outcome.preferences)
    }

    LaunchedEffect(latestSnapshot, hasRemoteCalendars, selectedDate.year, selectedDate.monthValue, today) {
        val snapshot = latestSnapshot ?: return@LaunchedEffect
        if (hasRemoteCalendars) {
            val expanded = snapshot.toExpandedEntries(selectedDate, today)
            events.clear()
            events.addAll(expanded)
        }
    }

    LaunchedEffect(session, accountSyncNonce, preferences.autoSyncInterval) {
        if (accountSyncNonce > 0 ||
            latestSnapshot?.calendars?.any { !it.isLocal } == true ||
            accountConfiguration.hasSavedPassword
        ) {
            syncNow()
        }
        val intervalSeconds = preferences.autoSyncInterval.seconds ?: return@LaunchedEffect
        while (true) {
            delay(intervalSeconds * 1_000L)
            if (!syncing &&
                (
                    latestSnapshot?.calendars?.any { !it.isLocal } == true ||
                        accountConfiguration.hasSavedPassword
                )
            ) {
                syncNow()
            }
        }
    }

    val latestPreferences by rememberUpdatedState(preferences)
    val latestOnPreferencesChange by rememberUpdatedState(onPreferencesChange)
    LaunchedEffect(
        session,
        preferences.autoBackupEnabled,
        preferences.autoBackupFolder,
        preferences.autoBackupIntervalMinutes,
    ) {
        val folder = preferences.autoBackupFolder?.takeIf(String::isNotBlank)
        if (!preferences.autoBackupEnabled || folder == null) return@LaunchedEffect
        val intervalMillis =
            preferences.autoBackupIntervalMinutes.coerceIn(
                MIN_AUTO_BACKUP_INTERVAL_MINUTES,
                MAX_AUTO_BACKUP_INTERVAL_MINUTES,
            ) * 60_000L
        var lastCompletedRun = latestPreferences.autoBackupLastRunMillis
        while (true) {
            val now = System.currentTimeMillis()
            val dueAt = if (lastCompletedRun <= 0L) now else lastCompletedRun + intervalMillis
            if (dueAt > now) {
                delay(dueAt - now)
                continue
            }
            val result =
                runCatching {
                    withContext(Dispatchers.IO) {
                        val snapshot = session.cachedSnapshot()
                        val currentPrefs = latestPreferences
                        CalendarBackup.writeAutomaticBackup(
                            folder = Path.of(folder),
                            events = snapshot.events,
                            calendarNamesById =
                                snapshot.calendars.associate { cal ->
                                    cal.id to (cal.displayName?.takeIf(String::isNotBlank) ?: cal.id)
                                },
                            selectedCalendarIds = currentPrefs.autoBackupCalendarIds,
                            singleFile = currentPrefs.autoBackupSingleFile,
                            keepCount = currentPrefs.autoBackupKeepCount,
                        )
                    }
                }
            val finishedAt = System.currentTimeMillis()
            lastCompletedRun = finishedAt
            val current = latestPreferences
            latestOnPreferencesChange(
                current.copy(
                    autoBackupLastRunMillis = finishedAt,
                    autoBackupLastSuccess = result.isSuccess,
                    autoBackupConsecutiveFailures =
                        if (result.isSuccess) {
                            0
                        } else {
                            current.autoBackupConsecutiveFailures + 1
                        },
                ),
            )
        }
    }

    LaunchedEffect(
        session,
        changeBackupNonce,
        preferences.autoBackupEnabled,
        preferences.autoBackupAfterChanges,
        preferences.autoBackupFolder,
    ) {
        val folder = preferences.autoBackupFolder?.takeIf(String::isNotBlank)
        if (changeBackupNonce <= 0 || !preferences.autoBackupEnabled || !preferences.autoBackupAfterChanges || folder == null) {
            return@LaunchedEffect
        }
        delay(5_000L)
        val result =
            runCatching {
                withContext(Dispatchers.IO) {
                    val snapshot = session.cachedSnapshot()
                    val currentPrefs = latestPreferences
                    CalendarBackup.writeAutomaticBackup(
                        folder = Path.of(folder),
                        events = snapshot.events,
                        calendarNamesById =
                            snapshot.calendars.associate { cal ->
                                cal.id to (cal.displayName?.takeIf(String::isNotBlank) ?: cal.id)
                            },
                        selectedCalendarIds = currentPrefs.autoBackupCalendarIds,
                        singleFile = currentPrefs.autoBackupSingleFile,
                        keepCount = currentPrefs.autoBackupKeepCount,
                    )
                }
            }
        val finishedAt = System.currentTimeMillis()
        val current = latestPreferences
        latestOnPreferencesChange(
            current.copy(
                autoBackupLastRunMillis = finishedAt,
                autoBackupLastSuccess = result.isSuccess,
                autoBackupConsecutiveFailures =
                    if (result.isSuccess) 0 else current.autoBackupConsecutiveFailures + 1,
            ),
        )
    }

    fun applyLaunchCommand(command: CalendulaLaunchCommand) {
        val targetDate = command.date ?: selectedDate
        if (command.date != null) {
            selectedDate = command.date
        }
        if (command.hasAction()) {
            showSettings = false
            showAgendaRangePicker = false
        }
        when {
            command.openIcsPath != null -> openIcsFile(command.openIcsPath)
            command.newEvent -> createEventDraft(date = targetDate)
            command.eventUid != null -> {
                val uid = command.eventUid
                val matched = findEntryByUid(uid, targetDate)
                if (matched != null) {
                    pendingEventUid = null
                    selectedDate = matched.date
                    selectedEventId = matched.id
                    creationDraft = null
                    showSearch = false
                    editOnOpen = false
                    showInspector = true
                } else {
                    pendingEventUid = uid
                    syncNow()
                }
            }
            command.sync -> syncNow()
        }
    }

    LaunchedEffect(initialCommand) {
        if (initialCommand.hasAction()) {
            applyLaunchCommand(initialCommand)
        }
    }

    val overlayDismissStack = remember { mutableStateListOf<() -> Unit>() }

    val activeAgendaRange = sessionAgendaRange ?: preferences.agendaRange

    var onboardingCalendarsLatched by remember { mutableStateOf(false) }
    val onboardingCalendarsApply = onboardingCalendarsLatched || writableCalendarIds.isEmpty()
    val onboardingBackupApplies =
        calendars.any { it.mutable && it.isLocal } && calendars.none { it.mutable && !it.isLocal }
    val onboardingHiddenCalendarsApply = calendars.any { !it.visible }
    val onboarding =
        onboardingPlan(
            answered = preferences.onboardingAnswers,
            doneShown = preferences.onboardingDoneShown,
            calendarsApplies = onboardingCalendarsApply,
            backupApplies = onboardingBackupApplies,
            syncOfferApplies = true,
            welcomeApplies = true,
            hiddenCalendarsApplies = onboardingHiddenCalendarsApply,
        )
    LaunchedEffect(onboarding.current) {
        if (onboarding.current == OnboardingStep.CALENDARS) {
            onboardingCalendarsLatched = true
        }
    }

    fun onboardingBack() {
        val previous = onboarding.previous ?: return
        if (previous != OnboardingStep.DONE) {
            onPreferencesChange(
                preferences.copy(onboardingAnswers = preferences.onboardingAnswers - previous),
            )
        }
    }

    CompositionLocalProvider(
        LocalOverlayDismissStack provides overlayDismissStack,
        LocalFormatLocale provides formatLocale,
        LocalUse24HourFormat provides preferences.use24HourFormat(formatLocale),
        LocalWeekStart provides preferences.weekStart.dayOfWeek,
        LocalAgendaRange provides activeAgendaRange,
        LocalCalendulaPreferences provides preferences,
        LocalCalendulaNow provides currentDateTime,
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        ) {
            val drawerState = rememberDrawerState(DrawerValue.Closed)
            val showCalendar =
                creationDraft == null &&
                    !(showInspector && selectedEvent != null) &&
                    !showSearch &&
                    !showSettings &&
                    !showAgendaRangePicker

            LaunchedEffect(commands) {
                commands?.collect { command ->
                    onFocusWindow()
                    if (drawerState.isOpen) {
                        scope.launch { drawerState.close() }
                    }
                    applyLaunchCommand(command)
                }
            }

            SideEffect {
                previewKeyHandler.set { keyEvent ->
                    if (onboarding.current != null) {
                        if (keyEvent.type == KeyEventType.KeyDown &&
                            keyEvent.key == Key.Escape &&
                            onboarding.canGoBack
                        ) {
                            onboardingBack()
                            true
                        } else {
                            false
                        }
                    } else if (keyEvent.type != KeyEventType.KeyDown) {
                        false
                    } else if (
                        keyEvent.isCtrlPressed &&
                        !keyEvent.isAltPressed &&
                        keyEvent.key == Key.Slash
                    ) {
                        showShortcuts = !showShortcuts
                        true
                    } else if (showShortcuts && keyEvent.key == Key.Escape) {
                        showShortcuts = false
                        true
                    } else if (overlayDismissStack.isNotEmpty() || showAccountSettings) {
                        if (keyEvent.key == Key.Escape) {
                            val topDismiss = overlayDismissStack.lastOrNull()
                            if (topDismiss != null) {
                                topDismiss()
                                true
                            } else {
                                false
                            }
                        } else {
                            false
                        }
                    } else {
                        when {
                            keyEvent.key == Key.Escape ->
                                when {
                                    drawerState.isOpen -> {
                                        scope.launch { drawerState.close() }
                                        true
                                    }
                                    showSearch -> {
                                        query = ""
                                        showSearch = false
                                        true
                                    }
                                    showSettings -> {
                                        showSettings = false
                                        settingsInitialSection = null
                                        true
                                    }
                                    showAgendaRangePicker -> {
                                        showAgendaRangePicker = false
                                        true
                                    }
                                    creationDraft != null -> {
                                        creationDraft = null
                                        true
                                    }
                                    showInspector && selectedEvent != null -> {
                                        showInspector = false
                                        editOnOpen = false
                                        true
                                    }
                                    else -> false
                                }

                            !drawerState.isOpen && showCalendar ->
                                when {
                                    (keyEvent.isAltPressed && keyEvent.key == Key.DirectionLeft) ||
                                        (
                                            !keyEvent.isAltPressed &&
                                                !keyEvent.isCtrlPressed &&
                                                keyEvent.key == Key.PageUp
                                        ) -> {
                                        step(-1)
                                        true
                                    }
                                    (keyEvent.isAltPressed && keyEvent.key == Key.DirectionRight) ||
                                        (
                                            !keyEvent.isAltPressed &&
                                                !keyEvent.isCtrlPressed &&
                                                keyEvent.key == Key.PageDown
                                        ) -> {
                                        step(1)
                                        true
                                    }
                                    keyEvent.isCtrlPressed && !keyEvent.isAltPressed && keyEvent.key == Key.F -> {
                                        showSearch = true
                                        true
                                    }
                                    keyEvent.isCtrlPressed && !keyEvent.isAltPressed && keyEvent.key == Key.N -> {
                                        if (!hasRemoteCalendars || writableCalendarId != null) {
                                            createEventDraft()
                                        }
                                        true
                                    }
                                    keyEvent.isCtrlPressed && !keyEvent.isAltPressed && keyEvent.key == Key.Comma -> {
                                        settingsInitialSection = null
                                        showSettings = true
                                        true
                                    }
                                    keyEvent.isCtrlPressed && !keyEvent.isAltPressed && keyEvent.key == Key.T -> {
                                        selectedDate = LocalDate.now()
                                        true
                                    }
                                    keyEvent.isCtrlPressed && !keyEvent.isAltPressed && keyEvent.key == Key.S -> {
                                        syncNow()
                                        true
                                    }
                                    keyEvent.isCtrlPressed && !keyEvent.isAltPressed && keyEvent.key == Key.One -> {
                                        selectedView = CalendarView.MONTH
                                        true
                                    }
                                    keyEvent.isCtrlPressed && !keyEvent.isAltPressed && keyEvent.key == Key.Two -> {
                                        selectedView = CalendarView.WEEK
                                        true
                                    }
                                    keyEvent.isCtrlPressed && !keyEvent.isAltPressed && keyEvent.key == Key.Three -> {
                                        selectedView = CalendarView.MULTI_DAY
                                        true
                                    }
                                    keyEvent.isCtrlPressed && !keyEvent.isAltPressed && keyEvent.key == Key.Four -> {
                                        selectedView = CalendarView.DAY
                                        true
                                    }
                                    keyEvent.isCtrlPressed && !keyEvent.isAltPressed && keyEvent.key == Key.Five -> {
                                        selectedView = CalendarView.AGENDA
                                        true
                                    }
                                    else -> false
                                }

                            else -> false
                        }
                    }
                }
            }
            DisposableEffect(previewKeyHandler) {
                onDispose { previewKeyHandler.set { false } }
            }

            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = showCalendar,
                drawerContent = {
                    ModalDrawerSheet(
                        modifier = Modifier.width(CalendulaTokens.DrawerWidth),
                        drawerShape =
                            RoundedCornerShape(
                                topEnd = CalendulaTokens.DrawerCorner,
                                bottomEnd = CalendulaTokens.DrawerCorner,
                            ),
                    ) {
                        CalendarDrawer(
                            selectedDate = selectedDate,
                            selectedView = selectedView,
                            calendars = calendars,
                            hiddenMonthCalendarIds = preferences.hiddenMonthCalendarIds,
                            onSelectDate = {
                                selectedDate = it
                                scope.launch { drawerState.close() }
                            },
                            onSelectView = {
                                selectedView = it
                                scope.launch { drawerState.close() }
                            },
                            onOpenSettings = {
                                scope.launch { drawerState.close() }
                                settingsInitialSection = null
                                showSettings = true
                            },
                            onToggleCalendar = { id ->
                                calendars.firstOrNull { it.id == id }?.let { item ->
                                    val index = calendars.indexOf(item)
                                    calendars[index] = item.copy(visible = !item.visible)
                                }
                            },
                            onToggleMonthCalendar = { id ->
                                val hidden = preferences.hiddenMonthCalendarIds
                                onPreferencesChange(
                                    preferences.copy(
                                        hiddenMonthCalendarIds =
                                            if (id in hidden) hidden - id else hidden + id,
                                    ),
                                )
                            },
                            calendarGroups = preferences.calendarGroups,
                            onSetCalendarsVisible = { ids, visible ->
                                val targetIds = ids.toSet()
                                calendars.indices.forEach { index ->
                                    val calendar = calendars[index]
                                    if (calendar.id in targetIds && calendar.visible != visible) {
                                        calendars[index] = calendar.copy(visible = visible)
                                    }
                                }
                            },
                            onManageGroups = {
                                scope.launch { drawerState.close() }
                                settingsInitialSection = SettingsSection.CALENDARS
                                showSettings = true
                            },
                            canSync = hasRemoteCalendars || accountConfiguration.hasSavedPassword,
                            syncing = syncing,
                            syncStatus = connectionStatus,
                            onSync = { syncNow() },
                        )
                    }
                },
            ) {
                val activeDraft = creationDraft
                val activeEvent = selectedEvent
                val destination =
                    when {
                        activeDraft != null -> ScreenDestination.Create(activeDraft.id)
                        showInspector && activeEvent != null ->
                            ScreenDestination.Inspect(activeEvent.id, editOnOpen)
                        showSearch -> ScreenDestination.Search
                        showSettings -> ScreenDestination.Settings
                        showAgendaRangePicker -> ScreenDestination.AgendaRangePicker
                        else -> ScreenDestination.Calendar
                    }
                val slideSpec = rememberCalendarSlideSpec()
                val effectsSpec = rememberCalendarFadeSpec()
                val fabScaleSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()

                fun destinationDepth(dest: ScreenDestination): Int =
                    when (dest) {
                        ScreenDestination.Calendar -> 0
                        ScreenDestination.Search,
                        ScreenDestination.Settings,
                        ScreenDestination.AgendaRangePicker,
                        is ScreenDestination.Inspect,
                        -> 1
                        is ScreenDestination.Create -> 2
                    }
                AnimatedContent(
                    targetState = destination,
                    transitionSpec = {
                        val initialDepth = destinationDepth(initialState)
                        val targetDepth = destinationDepth(targetState)
                        when {
                            targetDepth > initialDepth ->
                                directionalSlideTransition(
                                    forward = true,
                                    slideSpec = slideSpec,
                                    fadeSpec = effectsSpec,
                                    travelFraction = 5,
                                )
                            targetDepth < initialDepth ->
                                directionalSlideTransition(
                                    forward = false,
                                    slideSpec = slideSpec,
                                    fadeSpec = effectsSpec,
                                    travelFraction = 5,
                                )
                            else -> fadeThroughTransition(effectsSpec)
                        }
                    },
                    label = "app-screen",
                ) { currentDestination ->
                    when (currentDestination) {
                        is ScreenDestination.Create ->
                            Inspector(
                                event = creationDraft ?: lastCreationDraft,
                                calendars = calendars,
                                onClose = { creationDraft = null },
                                onSave = { original, updated, scope -> saveEntry(original, updated, scope) },
                                onDelete = { id, scope -> deleteEntry(id, scope) },
                                startEditing = true,
                                initialTemplateId = pendingCreationTemplateId,
                                onPreferencesChange = onPreferencesChange,
                                onOpenCalendarsSettings = {
                                    creationDraft = null
                                    settingsInitialSection = SettingsSection.CALENDARS
                                    showSettings = true
                                },
                                selfEmail = accountConfiguration.username.takeIf { it.contains('@') },
                            )

                        is ScreenDestination.Inspect ->
                            Inspector(
                                event = events.firstOrNull { it.id == currentDestination.eventId } ?: lastInspectedEvent,
                                calendars = calendars,
                                onClose = {
                                    showInspector = false
                                    editOnOpen = false
                                },
                                onSave = { original, updated, scope -> saveEntry(original, updated, scope) },
                                onDelete = { id, scope -> deleteEntry(id, scope) },
                                startEditing = currentDestination.startEditing,
                                onDuplicate = ::duplicateEntry,
                                canDuplicate = !hasRemoteCalendars || writableCalendarIds.isNotEmpty(),
                                onShareIcs = ::shareEntryAsIcs,
                                onOpenCalendarsSettings = {
                                    showInspector = false
                                    editOnOpen = false
                                    settingsInitialSection = SettingsSection.CALENDARS
                                    showSettings = true
                                },
                                selfEmail = accountConfiguration.username.takeIf { it.contains('@') },
                                onPreferencesChange = onPreferencesChange,
                            )

                        ScreenDestination.Search ->
                            SearchScreen(
                                query = query,
                                onQueryChange = { query = it },
                                events = events,
                                calendars = calendars,
                                onSelectEvent = { id ->
                                    selectedEventId = id
                                    query = ""
                                    showSearch = false
                                    editOnOpen = preferences.tapOpensEditor
                                    showInspector = true
                                },
                                onClose = {
                                    query = ""
                                    showSearch = false
                                },
                            )

                        ScreenDestination.Settings ->
                            SettingsScreen(
                                preferences = preferences,
                                onPreferencesChange = onPreferencesChange,
                                calendars = calendars,
                                connectionStatus = connectionStatus,
                                syncing = syncing,
                                onSync = ::syncNow,
                                onOpenAccountSettings = {
                                    autoCheckAccountOnOpen = false
                                    showAccountSettings = true
                                },
                                onCheckSyncConfig = {
                                    autoCheckAccountOnOpen = true
                                    showAccountSettings = true
                                },
                                onToggleCalendar = { id ->
                                    calendars.firstOrNull { it.id == id }?.let { item ->
                                        val index = calendars.indexOf(item)
                                        calendars[index] = item.copy(visible = !item.visible)
                                    }
                                },
                                onSetCalendarsVisible = { ids, visible ->
                                    val targetIds = ids.toSet()
                                    calendars.indices.forEach { index ->
                                        val calendar = calendars[index]
                                        if (calendar.id in targetIds && calendar.visible != visible) {
                                            calendars[index] = calendar.copy(visible = visible)
                                        }
                                    }
                                },
                                onCalendarCreate = ::createLocalCalendar,
                                onCalendarUpdate = ::updateLocalCalendar,
                                onCalendarDelete = ::deleteLocalCalendar,
                                onServerCalendarCreate = { name, color, description ->
                                    createServerCalendar(name, color, description)
                                },
                                onServerCalendarUpdate = { id, name, color, description ->
                                    updateServerCalendar(id, name, color, description)
                                },
                                onServerCalendarDelete = { id -> deleteServerCalendar(id) },
                                writableCalendarId = writableCalendarId,
                                onExportBackup = { exportCalendarsBackup() },
                                onImportBackup = { events, targetCalendarId ->
                                    importCalendarBackup(events, targetCalendarId)
                                },
                                onCopyEvents = { sourceId, targetId, onProgress ->
                                    copyCalendarEvents(sourceId, targetId, onProgress)
                                },
                                onClose = {
                                    showSettings = false
                                    settingsInitialSection = null
                                },
                                initialSection = settingsInitialSection,
                                detectedUiScale = detectedUiScale,
                                accountConfiguration = accountConfiguration,
                                lastSyncMillis = lastSyncMillis,
                                onOpenShortcuts = { showShortcuts = true },
                                onSyncSpecialDates = ::syncSpecialDates,
                                onSpecialDateRemindersChange = ::applySpecialDateReminders,
                            )

                        ScreenDestination.AgendaRangePicker ->
                            AgendaRangePickerScreen(
                                selected = activeAgendaRange,
                                weekStart = preferences.weekStartDay(formatLocale),
                                onSelect = { chosen -> sessionAgendaRange = chosen },
                                onDismiss = { showAgendaRangePicker = false },
                            )

                        ScreenDestination.Calendar -> {
                            // Week-shaped views jump by a whole group, so name
                            // the action after what it actually reveals.
                            val jumpsByWeek =
                                selectedView == CalendarView.WEEK ||
                                    selectedView == CalendarView.MULTI_DAY
                            val awayFromToday =
                                isAwayFromToday(
                                    selectedView = selectedView,
                                    selectedDate = selectedDate,
                                    today = today,
                                    weekStart = LocalWeekStart.current,
                                    multiDayViewDays = preferences.multiDayViewDays,
                                    locale = formatLocale,
                                )
                            Box(Modifier.fillMaxSize()) {
                                Column(Modifier.fillMaxSize()) {
                                    TopBar(
                                        selectedDate = selectedDate,
                                        selectedView = selectedView,
                                        onOpenNavigation = { scope.launch { drawerState.open() } },
                                        onSelectDate = { selectedDate = it },
                                        onViewSelected = { selectedView = it },
                                        onSearch = { showSearch = true },
                                    )
                                    Box(
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .fillMaxWidth()
                                                .then(
                                                    if (selectedView ==
                                                        CalendarView.MONTH
                                                    ) {
                                                        Modifier.padding(horizontal = MonthHorizontalPadding).padding(top = 4.dp)
                                                    } else {
                                                        Modifier
                                                    },
                                                ),
                                    ) {
                                        CalendarCanvas(
                                            date = selectedDate,
                                            view = selectedView,
                                            events = events,
                                            calendars = calendars,
                                            selectedEventId = selectedEventId,
                                            onSelectEvent = {
                                                selectedEventId = it
                                                editOnOpen = preferences.tapOpensEditor
                                                showInspector = true
                                            },
                                            onSelectDate = { selectedDate = it },
                                            onOpenDay = { day ->
                                                selectedDate = day
                                                selectedView = CalendarView.DAY
                                            },
                                            onEditEvent = { id ->
                                                selectedEventId = id
                                                editOnOpen = true
                                                showInspector = true
                                            },
                                            onDuplicateEvent = ::duplicateEntry,
                                            onDeleteEvent = { id -> scope.launch { deleteEntry(id) } },
                                            onCreateEventOn = { date, startTime -> createEventDraft(date, startTime) },
                                            canMutateCalendar = { calendarId ->
                                                !hasRemoteCalendars || calendarId in writableCalendarIds
                                            },
                                            canDuplicate = !hasRemoteCalendars || writableCalendarIds.isNotEmpty(),
                                            dragToReschedule = preferences.dragToReschedule,
                                            onRescheduleEvent = ::rescheduleEntry,
                                            onBlockedReschedule = { _, reason ->
                                                blockedRescheduleMessage = reason
                                            },
                                            agendaRange = activeAgendaRange,
                                            onOpenAgendaRangePicker = { showAgendaRangePicker = true },
                                            monthDayPanelWidthDp = preferences.monthDayPanelWidthDp,
                                            hiddenMonthCalendarIds = preferences.hiddenMonthCalendarIds,
                                            onPageBy = { direction -> step(direction.toLong()) },
                                            onTimelineScaleChange = { scale ->
                                                onPreferencesChange(preferences.copy(timelineScale = scale))
                                            },
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    AnimatedVisibility(
                                        visible = awayFromToday && !preferences.toolbarToday,
                                        enter = scaleIn(fabScaleSpec) + fadeIn(effectsSpec),
                                        exit = scaleOut(fabScaleSpec) + fadeOut(effectsSpec),
                                    ) {
                                        ExtendedFloatingActionButton(
                                            onClick = { selectedDate = today },
                                            icon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                                            text = { Text(if (jumpsByWeek) "This week" else "Today") },
                                        )
                                    }
                                    AnimatedVisibility(
                                        visible = !hasRemoteCalendars || writableCalendarIds.isNotEmpty(),
                                        enter = scaleIn(fabScaleSpec) + fadeIn(effectsSpec),
                                        exit = scaleOut(fabScaleSpec) + fadeOut(effectsSpec),
                                    ) {
                                        val menuTemplates =
                                            if (preferences.templatePickerOnNewEvent) {
                                                preferences.eventTemplates.forMenu(preferences.recentTemplateIds)
                                            } else {
                                                emptyList()
                                            }
                                        Box {
                                            FloatingActionButton(
                                                onClick = {
                                                    if (preferences.quickAddBar) {
                                                        quickAddOpen = true
                                                    } else if (menuTemplates.isEmpty()) {
                                                        createEventDraft()
                                                    } else {
                                                        fabTemplatesOpen = true
                                                    }
                                                },
                                            ) {
                                                Icon(
                                                    Icons.Default.Add,
                                                    contentDescription = "New event",
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = fabTemplatesOpen && menuTemplates.isNotEmpty(),
                                                onDismissRequest = { fabTemplatesOpen = false },
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("New event") },
                                                    leadingIcon = {
                                                        Icon(Icons.Default.Add, contentDescription = null)
                                                    },
                                                    onClick = {
                                                        fabTemplatesOpen = false
                                                        createEventDraft()
                                                    },
                                                )
                                                menuTemplates.forEach { template ->
                                                    DropdownMenuItem(
                                                        text = {
                                                            Column {
                                                                Text(template.name)
                                                                Text(
                                                                    templateFieldsLine(template),
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                )
                                                            }
                                                        },
                                                        leadingIcon = {
                                                            TemplateLeading(
                                                                template,
                                                                calendars,
                                                                Modifier.size(28.dp),
                                                            )
                                                        },
                                                        onClick = {
                                                            fabTemplatesOpen = false
                                                            createEventDraft(templateId = template.id)
                                                        },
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
        if (quickAddOpen && preferences.quickAddBar) {
            RegisterOverlayDismiss(true) { quickAddOpen = false }
            val formatLocale = LocalFormatLocale.current
            val parsedQuickAdd =
                parseQuickEvent(
                    input = quickAddText,
                    targets = calendars.quickAddTargets(),
                    today = today,
                    now = LocalTime.now(),
                    weekStart = preferences.weekStartDay(formatLocale),
                    locale = formatLocale,
                )
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.32f))
                        .pointerInput(Unit) {
                            detectTapGestures { quickAddOpen = false }
                        },
                )
                QuickAddBar(
                    text = quickAddText,
                    parse = parsedQuickAdd,
                    defaultDate = selectedDate,
                    onTextChange = { quickAddText = it },
                    onSubmit = { parsed ->
                        val event = parsed.toQuickEvent(selectedDate)
                        quickAddOpen = false
                        quickAddText = ""
                        val draft =
                            newEventDraft(event.date, event.start, event)
                                ?: return@QuickAddBar
                        scope.launch {
                            runCatching { saveEntry(draft, draft) }.onFailure { failure ->
                                connectionStatus =
                                    failure.message?.take(120) ?: "Could not add event"
                            }
                        }
                    },
                    onExpand = { parsed ->
                        val event = parsed.toQuickEvent(selectedDate)
                        quickAddOpen = false
                        quickAddText = ""
                        createEventDraft(event.date, event.start, quickEvent = event)
                    },
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 20.dp),
                )
            }
        }
        val conflict = latestSnapshot?.conflicts.orEmpty().firstOrNull()
        if (conflict != null) {
            RegisterOverlayDismiss(true) {}
            val resolving = remember(conflict.id) { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Event changed elsewhere") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "While you were editing, this event was changed — by sync or another app. " +
                                "What should happen to your changes?",
                        )
                        Text(
                            "Save my changes: Only fields you edited overwrite the outside change",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            "Discard my changes: The event stays as it is now",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !resolving.value,
                        onClick = {
                            resolving.value = true
                            scope.launch {
                                runCatching {
                                    withContext(Dispatchers.IO) {
                                        session.resolveConflictKeepMine(conflict.id)
                                        session.cachedSnapshot()
                                    }
                                }.onSuccess { snapshot ->
                                    applySnapshot(snapshot)
                                    syncAfterMutation()
                                }
                                resolving.value = false
                            }
                        },
                    ) {
                        Text("Save my changes")
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !resolving.value,
                        onClick = {
                            resolving.value = true
                            scope.launch {
                                runCatching {
                                    withContext(Dispatchers.IO) {
                                        session.resolveConflictDiscardMine(conflict.id)
                                        session.cachedSnapshot()
                                    }
                                }.onSuccess { snapshot -> applySnapshot(snapshot) }
                                resolving.value = false
                            }
                        },
                    ) {
                        Text("Discard my changes")
                    }
                },
            )
        }
        pendingRecurringReschedule?.let { pending ->
            RegisterOverlayDismiss(true) { pendingRecurringReschedule = null }
            RecurringScopeDialog(
                title = "Move recurring event",
                onSelect = { chosen ->
                    pendingRecurringReschedule = null
                    commitReschedule(pending, chosen)
                },
                onDismiss = { pendingRecurringReschedule = null },
            )
        }
        val icsWritableIds = calendars.filter { it.mutable }.map { it.id }
        LaunchedEffect(pendingIcsImport, icsWritableIds) {
            if (pendingIcsImport != null) {
                if (icsImportTargetId == null || icsImportTargetId !in icsWritableIds) {
                    icsImportTargetId =
                        preferences.defaultCalendarId?.takeIf { it in icsWritableIds }
                            ?: icsWritableIds.firstOrNull()
                }
            }
        }
        pendingIcsImport?.let { pending ->
            RegisterOverlayDismiss(true) { if (!icsImportBusy) pendingIcsImport = null }
            IcsImportTargetDialog(
                title = "Import .ics file",
                pending = pending,
                writableCalendars = calendars.filter { it.mutable },
                selectedTargetId = icsImportTargetId,
                busy = icsImportBusy,
                onSelectTarget = { icsImportTargetId = it },
                onDismiss = { if (!icsImportBusy) pendingIcsImport = null },
                onConfirm = {
                    val targetId = icsImportTargetId ?: return@IcsImportTargetDialog
                    if (icsImportBusy) return@IcsImportTargetDialog
                    scope.launch {
                        icsImportBusy = true
                        val result = runCatching { importCalendarBackup(pending.events, targetId) }
                        icsImportBusy = false
                        pendingIcsImport = null
                        result
                            .onSuccess { connectionStatus = backupRestoreSummary(it) }
                            .onFailure { connectionStatus = it.message?.take(120) ?: "Couldn't import this file." }
                    }
                },
            )
        }
        blockedRescheduleMessage?.let { message ->
            RegisterOverlayDismiss(true) { blockedRescheduleMessage = null }
            AlertDialog(
                onDismissRequest = { blockedRescheduleMessage = null },
                title = { Text("Recurring event") },
                text = { Text(message) },
                confirmButton = {
                    TextButton(onClick = { blockedRescheduleMessage = null }) {
                        Text("OK")
                    }
                },
            )
        }
        if (showShortcuts) {
            KeyboardShortcutsDialog(onDismiss = { showShortcuts = false })
        }
        if (showAccountSettings) {
            CalDavAccountDialog(
                configuration = accountConfiguration,
                initialCheckOnOpen = autoCheckAccountOnOpen,
                onDismiss = {
                    autoCheckAccountOnOpen = false
                    showAccountSettings = false
                },
                onCheckConfig = { serviceUrl, username, password ->
                    checkCalDavSyncConfig(accountSettings, serviceUrl, username, password)
                },
                onSave = { serviceUrl, username, password ->
                    val updated =
                        withContext(Dispatchers.IO) {
                            accountSettings.save(serviceUrl, username, password)
                        }
                    autoCheckAccountOnOpen = false
                    onAccountConfigurationChange(updated)
                    connectionStatus = "Connecting to CalDAV server…"
                    accountSyncNonce++
                    if (onboarding.current != null) {
                        onboardingCalendarsLatched = false
                        onPreferencesChange(
                            preferences.copy(
                                onboardingAnswers =
                                    preferences.onboardingAnswers +
                                        OnboardingStep.SYNC_OFFER +
                                        OnboardingStep.CALENDARS,
                            ),
                        )
                    }
                },
            )
        }
        crashReport?.let { report ->
            CrashReportDialog(
                report = report,
                onReport = {
                    CrashReporter.dismissPrompt()
                    crashReport = null
                    openExternalUrl(DesktopProject.REPORT)
                },
                onDismiss = {
                    CrashReporter.dismissPrompt()
                    crashReport = null
                },
            )
        }
        if (onboarding.current != null) {
            OnboardingScreen(
                plan = onboarding,
                preferences = preferences,
                onPreferencesChange = onPreferencesChange,
                onCreateCalendar = { name, color, description, onResult ->
                    createLocalCalendarWithResult(name, color, description, onResult)
                },
                onOpenCalDavSettings = {
                    autoCheckAccountOnOpen = false
                    showAccountSettings = true
                },
                onConnectAccount = {
                    autoCheckAccountOnOpen = false
                    showAccountSettings = true
                },
            )
        }
    }
}
