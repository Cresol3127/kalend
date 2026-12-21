package de.cresol.calendula

import androidx.compose.runtime.compositionLocalOf
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale
import java.util.prefs.Preferences

internal enum class WeekStartOption(
    val label: String,
    val dayOfWeek: DayOfWeek?,
) {
    SYSTEM("Automatic", null),
    MONDAY("Monday", DayOfWeek.MONDAY),
    TUESDAY("Tuesday", DayOfWeek.TUESDAY),
    WEDNESDAY("Wednesday", DayOfWeek.WEDNESDAY),
    THURSDAY("Thursday", DayOfWeek.THURSDAY),
    FRIDAY("Friday", DayOfWeek.FRIDAY),
    SATURDAY("Saturday", DayOfWeek.SATURDAY),
    SUNDAY("Sunday", DayOfWeek.SUNDAY),
}

internal enum class TimeFormatOption(
    val label: String,
    val use24Hour: Boolean?,
) {
    SYSTEM("Automatic", null),
    TWELVE_HOUR("12-hour (2:00 PM)", false),
    TWENTY_FOUR_HOUR("24-hour (14:00)", true),
}

internal enum class AutoSyncInterval(
    val label: String,
    val seconds: Long?,
) {
    MANUAL("Manual", null),
    THIRTY_SECONDS("Every 30 seconds", 30),
    ONE_MINUTE("Every minute", 60),
    FIVE_MINUTES("Every 5 minutes", 300),
}

internal enum class MonthViewStyle(
    val label: String,
) {
    PAGES("Pages"),
    SPLIT("Split"),
}

internal enum class PastEventDisplay(
    val label: String,
) {
    SHOW("Show"),
    DIM("Dim"),
    HIDE("Hide"),
}

internal enum class TimelineScale(
    val label: String,
    val hourHeight: Int,
) {
    COMPACT("Compact", 40),
    REGULAR("Regular", 56),
    COMFORTABLE("Comfortable", 80),
}

internal enum class AppFont(
    val label: String,
) {
    SYSTEM("System default"),
    ATKINSON("Atkinson Hyperlegible"),
    LORA("Lora"),
    JETBRAINS_MONO("JetBrains Mono"),
}

internal const val MIN_AUTO_BACKUP_INTERVAL_MINUTES = 30L
internal const val DEFAULT_AUTO_BACKUP_INTERVAL_MINUTES = 1_440L
internal const val MAX_AUTO_BACKUP_INTERVAL_MINUTES = 525_600L
internal const val MIN_EVENT_DURATION_MINUTES = 15
internal const val MAX_EVENT_DURATION_MINUTES = 480

private fun encodePerCalendarDurations(durations: Map<String, Int>): String =
    durations.entries
        .filter { (id, minutes) -> id.isNotBlank() && minutes in MIN_EVENT_DURATION_MINUTES..MAX_EVENT_DURATION_MINUTES }
        .sortedBy { it.key }
        .joinToString("\n") { (id, minutes) ->
            "${URLEncoder.encode(id, StandardCharsets.UTF_8)}=$minutes"
        }

private fun decodePerCalendarDurations(raw: String?): Map<String, Int> =
    raw
        .orEmpty()
        .lineSequence()
        .mapNotNull { line ->
            val separator = line.indexOf('=')
            if (separator <= 0) return@mapNotNull null
            val id =
                runCatching {
                    URLDecoder.decode(line.substring(0, separator), StandardCharsets.UTF_8)
                }.getOrNull()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val minutes =
                line
                    .substring(separator + 1)
                    .trim()
                    .toIntOrNull()
                    ?.takeIf { it in MIN_EVENT_DURATION_MINUTES..MAX_EVENT_DURATION_MINUTES }
                    ?: return@mapNotNull null
            id to minutes
        }.toMap()

/** App-wide time formatting, provided once from the user's preferences. */
internal val LocalUse24HourFormat = compositionLocalOf { false }

/** App-wide first day of the week; `null` means the system locale's choice. */
internal val LocalWeekStart = compositionLocalOf<DayOfWeek?> { null }

/** Default agenda range, provided from preferences. */
internal val LocalAgendaRange = compositionLocalOf<AgendaRange> { AgendaRange.Month }

/** Settings shared by calendar, event editor, and app chrome. */
internal val LocalCalendulaPreferences = compositionLocalOf { CalendulaPreferences() }

/** Current local time, refreshed by the app so completed-event options stay live. */
internal val LocalCalendulaNow = compositionLocalOf { LocalDateTime.now() }

internal fun systemUses24HourFormat(): Boolean =
    runCatching {
        val formatter = DateFormat.getTimeInstance(DateFormat.SHORT) as? SimpleDateFormat
        val pattern = formatter?.toPattern().orEmpty()
        pattern.contains('H') || pattern.contains('k')
    }.getOrDefault(false)

internal fun CalendulaPreferences.use24HourFormat(): Boolean = timeFormat.use24Hour ?: systemUses24HourFormat()

internal fun CalendulaPreferences.weekStartDay(): DayOfWeek = weekStart.dayOfWeek ?: WeekFields.of(Locale.getDefault()).firstDayOfWeek

/** Calendula labels a row by the ISO week of its first visible day. */
internal fun LocalDate.weekBadgeNumber(): Int = get(WeekFields.ISO.weekOfWeekBasedYear())

/** The seven dates of the week containing [date], starting at [weekStart]. */
internal fun weekDates(
    date: LocalDate,
    weekStart: DayOfWeek? = null,
): List<LocalDate> {
    val firstDay = weekStart ?: WeekFields.of(Locale.getDefault()).firstDayOfWeek
    val leadingDays = (date.dayOfWeek.value - firstDay.value + 7) % 7
    val start = date.minusDays(leadingDays.toLong())
    return (0..6).map { start.plusDays(it.toLong()) }
}

internal fun formatClockTime(
    time: LocalTime,
    use24Hour: Boolean,
): String =
    time.format(
        DateTimeFormatter.ofPattern(
            if (use24Hour) "HH:mm" else "h:mm a",
            Locale.getDefault(),
        ),
    )

internal fun formatClockHour(
    hour: Int,
    use24Hour: Boolean,
): String =
    LocalTime
        .of(hour % 24, 0)
        .format(
            DateTimeFormatter.ofPattern(
                if (use24Hour) "HH:mm" else "h a",
                Locale.getDefault(),
            ),
        )

internal fun formatMinuteOfDayRange(
    startMinute: Int,
    endMinute: Int,
    use24Hour: Boolean,
): String {
    val start = LocalTime.of((startMinute / 60) % 24, startMinute % 60)
    val end = LocalTime.of((endMinute / 60) % 24, endMinute % 60)
    return formatClockRange(start, end, use24Hour)
}

internal fun formatClockRange(
    start: LocalTime,
    end: LocalTime,
    use24Hour: Boolean,
): String {
    if (use24Hour) {
        return "${formatClockTime(start, true)} – ${formatClockTime(end, true)}"
    }
    val startPeriod = start.format(DateTimeFormatter.ofPattern("a", Locale.getDefault()))
    val endPeriod = end.format(DateTimeFormatter.ofPattern("a", Locale.getDefault()))
    return if (startPeriod == endPeriod) {
        val startClock = start.format(DateTimeFormatter.ofPattern("h:mm", Locale.getDefault()))
        "$startClock – ${formatClockTime(end, false)}"
    } else {
        "${formatClockTime(start, false)} – ${formatClockTime(end, false)}"
    }
}

internal data class CalendulaPreferences(
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    val followGtkPalette: Boolean = true,
    val headingFont: AppFont = AppFont.SYSTEM,
    val bodyFont: AppFont = AppFont.SYSTEM,
    val defaultView: CalendarView = CalendarView.WEEK,
    val weekStart: WeekStartOption = WeekStartOption.SYSTEM,
    val timeFormat: TimeFormatOption = TimeFormatOption.SYSTEM,
    val dragToReschedule: Boolean = true,
    val defaultEventDurationMinutes: Int = 60,
    val perCalendarEventDuration: Map<String, Int> = emptyMap(),
    val defaultCalendarId: String? = null,
    val allowColorOnUnsupportedCalendars: Boolean = false,
    val hiddenMonthCalendarIds: Set<String> = emptySet(),
    val monthViewStyle: MonthViewStyle = MonthViewStyle.SPLIT,
    val showWeekNumbers: Boolean = false,
    val showMonthStartTimes: Boolean = true,
    val toolbarToday: Boolean = false,
    val agendaRangeBar: Boolean = true,
    val showLocation: Boolean = true,
    val showDescription: Boolean = true,
    val defaultReminder: Int? = null,
    val dimCompletedEvents: Boolean = false,
    val tapOpensEditor: Boolean = false,
    val pastEventDisplay: PastEventDisplay = PastEventDisplay.SHOW,
    val timelineScale: TimelineScale = TimelineScale.REGULAR,
    val showHourGrid: Boolean = false,
    val multiDayViewDays: Int = 3,
    val harmoniseCalendarColors: Boolean = false,
    val autofocusEventTitle: Boolean = true,
    val defaultFormFields: Set<MoreFieldKind> = emptySet(),
    val agendaRange: AgendaRange = AgendaRange.Month,
    val autoSyncInterval: AutoSyncInterval = AutoSyncInterval.THIRTY_SECONDS,
    val notifyQuickshell: Boolean = true,
    val monthDayPanelWidthDp: Float = 320f,
    val autoBackupEnabled: Boolean = false,
    val autoBackupFolder: String? = null,
    val autoBackupIntervalMinutes: Long = DEFAULT_AUTO_BACKUP_INTERVAL_MINUTES,
    val autoBackupLastRunMillis: Long = 0L,
    val autoBackupLastSuccess: Boolean = false,
    val autoBackupConsecutiveFailures: Int = 0,
)

internal class DesktopPreferencesStore(
    private val preferences: Preferences =
        Preferences.userRoot().node("de/cresol/calendula/desktop"),
) {
    fun load(): CalendulaPreferences {
        val defaults = CalendulaPreferences()
        return CalendulaPreferences(
            appearanceMode =
                enumValue(
                    preferences.get(KEY_APPEARANCE_MODE, null),
                    defaults.appearanceMode,
                ),
            followGtkPalette = preferences.getBoolean(KEY_FOLLOW_GTK_PALETTE, defaults.followGtkPalette),
            headingFont =
                enumValue(
                    preferences.get(KEY_HEADING_FONT, null),
                    defaults.headingFont,
                ),
            bodyFont =
                enumValue(
                    preferences.get(KEY_BODY_FONT, null),
                    defaults.bodyFont,
                ),
            defaultView =
                enumValue(
                    preferences.get(KEY_DEFAULT_VIEW, null),
                    defaults.defaultView,
                ),
            weekStart =
                enumValue(
                    preferences.get(KEY_WEEK_START, null),
                    defaults.weekStart,
                ),
            timeFormat =
                enumValue(
                    preferences.get(KEY_TIME_FORMAT, null),
                    defaults.timeFormat,
                ),
            dragToReschedule =
                preferences.getBoolean(
                    KEY_DRAG_TO_RESCHEDULE,
                    defaults.dragToReschedule,
                ),
            defaultEventDurationMinutes =
                preferences
                    .getInt(
                        KEY_DEFAULT_EVENT_DURATION,
                        defaults.defaultEventDurationMinutes,
                    ).coerceIn(MIN_EVENT_DURATION_MINUTES, MAX_EVENT_DURATION_MINUTES),
            perCalendarEventDuration =
                decodePerCalendarDurations(preferences.get(KEY_PER_CALENDAR_EVENT_DURATION, "")),
            defaultCalendarId =
                preferences
                    .get(KEY_DEFAULT_CALENDAR, null)
                    ?.takeIf(String::isNotBlank),
            allowColorOnUnsupportedCalendars =
                preferences.getBoolean(
                    KEY_ALLOW_COLOR_UNSUPPORTED_CALENDARS,
                    defaults.allowColorOnUnsupportedCalendars,
                ),
            hiddenMonthCalendarIds =
                preferences
                    .get(KEY_HIDDEN_MONTH_CALENDARS, "")
                    .lineSequence()
                    .map(String::trim)
                    .filter(String::isNotEmpty)
                    .toSet(),
            monthViewStyle =
                enumValue(
                    preferences.get(KEY_MONTH_VIEW_STYLE, null),
                    defaults.monthViewStyle,
                ),
            showWeekNumbers =
                preferences.getBoolean(
                    KEY_SHOW_WEEK_NUMBERS,
                    defaults.showWeekNumbers,
                ),
            toolbarToday = preferences.getBoolean(KEY_TOOLBAR_TODAY, defaults.toolbarToday),
            agendaRangeBar = preferences.getBoolean(KEY_AGENDA_RANGE_BAR, defaults.agendaRangeBar),
            showLocation = preferences.getBoolean(KEY_LOCATION, defaults.showLocation),
            showDescription = preferences.getBoolean(KEY_DESCRIPTION, defaults.showDescription),
            defaultReminder = preferences.getInt(KEY_DEFAULT_REMINDER, -1).takeIf { it >= 0 },
            showMonthStartTimes =
                preferences.getBoolean(
                    KEY_SHOW_MONTH_START_TIMES,
                    defaults.showMonthStartTimes,
                ),
            dimCompletedEvents =
                preferences.getBoolean(
                    KEY_DIM_COMPLETED_EVENTS,
                    defaults.dimCompletedEvents,
                ),
            tapOpensEditor =
                preferences.getBoolean(
                    KEY_TAP_OPENS_EDITOR,
                    defaults.tapOpensEditor,
                ),
            pastEventDisplay =
                enumValue(
                    preferences.get(KEY_PAST_EVENT_DISPLAY, null),
                    defaults.pastEventDisplay,
                ),
            timelineScale =
                enumValue(
                    preferences.get(KEY_TIMELINE_SCALE, null),
                    defaults.timelineScale,
                ),
            showHourGrid =
                preferences.getBoolean(
                    KEY_SHOW_HOUR_GRID,
                    defaults.showHourGrid,
                ),
            multiDayViewDays =
                preferences
                    .getInt(KEY_MULTI_DAY_VIEW_DAYS, defaults.multiDayViewDays)
                    .coerceIn(MIN_MULTI_DAY_VIEW_DAYS, MAX_MULTI_DAY_VIEW_DAYS),
            harmoniseCalendarColors =
                preferences.getBoolean(
                    KEY_HARMONISE_CALENDAR_COLORS,
                    defaults.harmoniseCalendarColors,
                ),
            autofocusEventTitle =
                preferences.getBoolean(
                    KEY_AUTOFOCUS_EVENT_TITLE,
                    defaults.autofocusEventTitle,
                ),
            defaultFormFields =
                preferences
                    .get(KEY_DEFAULT_FORM_FIELDS, "")
                    .split(',')
                    .mapNotNull { field -> runCatching { MoreFieldKind.valueOf(field) }.getOrNull() }
                    .toSet(),
            agendaRange =
                parseAgendaRange(
                    stored = preferences.get(KEY_AGENDA_RANGE, null),
                    legacyRangeDays =
                        preferences
                            .get(KEY_AGENDA_RANGE_DAYS, null)
                            ?.toIntOrNull(),
                    default = defaults.agendaRange,
                ),
            autoSyncInterval =
                enumValue(
                    preferences.get(KEY_AUTO_SYNC_INTERVAL, null),
                    defaults.autoSyncInterval,
                ),
            notifyQuickshell =
                preferences.getBoolean(
                    KEY_NOTIFY_QUICKSHELL,
                    defaults.notifyQuickshell,
                ),
            monthDayPanelWidthDp =
                preferences
                    .getFloat(
                        KEY_MONTH_DAY_PANEL_WIDTH_DP,
                        defaults.monthDayPanelWidthDp,
                    ).coerceIn(240f, 520f),
            autoBackupEnabled =
                preferences.getBoolean(
                    KEY_AUTO_BACKUP_ENABLED,
                    defaults.autoBackupEnabled,
                ),
            autoBackupFolder =
                preferences
                    .get(KEY_AUTO_BACKUP_FOLDER, null)
                    ?.trim()
                    ?.takeIf(String::isNotEmpty),
            autoBackupIntervalMinutes =
                preferences
                    .getLong(
                        KEY_AUTO_BACKUP_INTERVAL_MINUTES,
                        defaults.autoBackupIntervalMinutes,
                    ).coerceIn(
                        MIN_AUTO_BACKUP_INTERVAL_MINUTES,
                        MAX_AUTO_BACKUP_INTERVAL_MINUTES,
                    ),
            autoBackupLastRunMillis =
                preferences
                    .getLong(
                        KEY_AUTO_BACKUP_LAST_RUN_MILLIS,
                        defaults.autoBackupLastRunMillis,
                    ).coerceAtLeast(0L),
            autoBackupLastSuccess =
                preferences.getBoolean(
                    KEY_AUTO_BACKUP_LAST_SUCCESS,
                    defaults.autoBackupLastSuccess,
                ),
            autoBackupConsecutiveFailures =
                preferences
                    .getInt(
                        KEY_AUTO_BACKUP_CONSECUTIVE_FAILURES,
                        defaults.autoBackupConsecutiveFailures,
                    ).coerceAtLeast(0),
        )
    }

    fun save(value: CalendulaPreferences) {
        runCatching {
            preferences.put(KEY_APPEARANCE_MODE, value.appearanceMode.name)
            preferences.putBoolean(KEY_FOLLOW_GTK_PALETTE, value.followGtkPalette)
            preferences.put(KEY_HEADING_FONT, value.headingFont.name)
            preferences.put(KEY_BODY_FONT, value.bodyFont.name)
            preferences.put(KEY_DEFAULT_VIEW, value.defaultView.name)
            preferences.put(KEY_WEEK_START, value.weekStart.name)
            preferences.put(KEY_TIME_FORMAT, value.timeFormat.name)
            preferences.put(KEY_DRAG_TO_RESCHEDULE, value.dragToReschedule.toString())
            preferences.put(
                KEY_DEFAULT_EVENT_DURATION,
                value.defaultEventDurationMinutes
                    .coerceIn(MIN_EVENT_DURATION_MINUTES, MAX_EVENT_DURATION_MINUTES)
                    .toString(),
            )
            val encodedDurations = encodePerCalendarDurations(value.perCalendarEventDuration)
            if (encodedDurations.isEmpty()) {
                preferences.remove(KEY_PER_CALENDAR_EVENT_DURATION)
            } else {
                preferences.put(KEY_PER_CALENDAR_EVENT_DURATION, encodedDurations)
            }
            if (value.defaultCalendarId == null) {
                preferences.remove(KEY_DEFAULT_CALENDAR)
            } else {
                preferences.put(KEY_DEFAULT_CALENDAR, value.defaultCalendarId)
            }
            preferences.putBoolean(
                KEY_ALLOW_COLOR_UNSUPPORTED_CALENDARS,
                value.allowColorOnUnsupportedCalendars,
            )
            preferences.put(KEY_HIDDEN_MONTH_CALENDARS, value.hiddenMonthCalendarIds.sorted().joinToString("\n"))
            preferences.put(KEY_MONTH_VIEW_STYLE, value.monthViewStyle.name)
            preferences.putBoolean(KEY_SHOW_WEEK_NUMBERS, value.showWeekNumbers)
            preferences.putBoolean(KEY_SHOW_MONTH_START_TIMES, value.showMonthStartTimes)
            preferences.putBoolean(KEY_TOOLBAR_TODAY, value.toolbarToday)
            preferences.putBoolean(KEY_AGENDA_RANGE_BAR, value.agendaRangeBar)
            preferences.putBoolean(KEY_LOCATION, value.showLocation)
            preferences.putBoolean(KEY_DESCRIPTION, value.showDescription)
            preferences.putInt(KEY_DEFAULT_REMINDER, value.defaultReminder ?: -1)
            preferences.putBoolean(KEY_DIM_COMPLETED_EVENTS, value.dimCompletedEvents)
            preferences.putBoolean(KEY_TAP_OPENS_EDITOR, value.tapOpensEditor)
            preferences.put(KEY_PAST_EVENT_DISPLAY, value.pastEventDisplay.name)
            preferences.put(KEY_TIMELINE_SCALE, value.timelineScale.name)
            preferences.putBoolean(KEY_SHOW_HOUR_GRID, value.showHourGrid)
            preferences.putInt(
                KEY_MULTI_DAY_VIEW_DAYS,
                value.multiDayViewDays.coerceIn(MIN_MULTI_DAY_VIEW_DAYS, MAX_MULTI_DAY_VIEW_DAYS),
            )
            preferences.putBoolean(KEY_HARMONISE_CALENDAR_COLORS, value.harmoniseCalendarColors)
            preferences.putBoolean(KEY_AUTOFOCUS_EVENT_TITLE, value.autofocusEventTitle)
            preferences.put(
                KEY_DEFAULT_FORM_FIELDS,
                value.defaultFormFields
                    .map(MoreFieldKind::name)
                    .sorted()
                    .joinToString(","),
            )
            preferences.put(KEY_AGENDA_RANGE, value.agendaRange.storageValue())
            preferences.put(KEY_AUTO_SYNC_INTERVAL, value.autoSyncInterval.name)
            preferences.put(KEY_NOTIFY_QUICKSHELL, value.notifyQuickshell.toString())
            preferences.putFloat(
                KEY_MONTH_DAY_PANEL_WIDTH_DP,
                value.monthDayPanelWidthDp.coerceIn(240f, 520f),
            )
            preferences.putBoolean(KEY_AUTO_BACKUP_ENABLED, value.autoBackupEnabled)
            if (value.autoBackupFolder.isNullOrBlank()) {
                preferences.remove(KEY_AUTO_BACKUP_FOLDER)
            } else {
                preferences.put(KEY_AUTO_BACKUP_FOLDER, value.autoBackupFolder)
            }
            preferences.putLong(
                KEY_AUTO_BACKUP_INTERVAL_MINUTES,
                value.autoBackupIntervalMinutes.coerceIn(
                    MIN_AUTO_BACKUP_INTERVAL_MINUTES,
                    MAX_AUTO_BACKUP_INTERVAL_MINUTES,
                ),
            )
            preferences.putLong(
                KEY_AUTO_BACKUP_LAST_RUN_MILLIS,
                value.autoBackupLastRunMillis.coerceAtLeast(0L),
            )
            preferences.putBoolean(KEY_AUTO_BACKUP_LAST_SUCCESS, value.autoBackupLastSuccess)
            preferences.putInt(
                KEY_AUTO_BACKUP_CONSECUTIVE_FAILURES,
                value.autoBackupConsecutiveFailures.coerceAtLeast(0),
            )
            preferences.flush()
        }
    }

    private inline fun <reified T : Enum<T>> enumValue(
        raw: String?,
        fallback: T,
    ): T =
        raw
            ?.let { runCatching { enumValueOf<T>(it) }.getOrNull() }
            ?: fallback

    private companion object {
        const val MIN_MULTI_DAY_VIEW_DAYS = 2
        const val MAX_MULTI_DAY_VIEW_DAYS = 7
        const val KEY_APPEARANCE_MODE = "appearance-mode"
        const val KEY_FOLLOW_GTK_PALETTE = "follow-gtk-palette"
        const val KEY_HEADING_FONT = "heading-font"
        const val KEY_BODY_FONT = "body-font"
        const val KEY_DEFAULT_VIEW = "default-view"
        const val KEY_WEEK_START = "week-start"
        const val KEY_TIME_FORMAT = "time-format"
        const val KEY_DRAG_TO_RESCHEDULE = "drag-to-reschedule"
        const val KEY_DEFAULT_EVENT_DURATION = "default-event-duration-minutes"
        const val KEY_PER_CALENDAR_EVENT_DURATION = "per-calendar-event-duration-minutes"
        const val KEY_DEFAULT_CALENDAR = "default-calendar-id"
        const val KEY_ALLOW_COLOR_UNSUPPORTED_CALENDARS = "allow-color-unsupported-calendars"
        const val KEY_HIDDEN_MONTH_CALENDARS = "hidden-month-calendar-ids"
        const val KEY_MONTH_VIEW_STYLE = "month-view-style"
        const val KEY_SHOW_WEEK_NUMBERS = "show-week-numbers"
        const val KEY_SHOW_MONTH_START_TIMES = "show-month-start-times"
        const val KEY_TOOLBAR_TODAY = "toolbar-today"
        const val KEY_AGENDA_RANGE_BAR = "agenda-range-bar"
        const val KEY_LOCATION = "show-location"
        const val KEY_DESCRIPTION = "show-description"
        const val KEY_DEFAULT_REMINDER = "default-reminder-minutes"
        const val KEY_DIM_COMPLETED_EVENTS = "dim-completed-events"
        const val KEY_TAP_OPENS_EDITOR = "tap-opens-editor"
        const val KEY_PAST_EVENT_DISPLAY = "past-event-display"
        const val KEY_TIMELINE_SCALE = "timeline-scale"
        const val KEY_SHOW_HOUR_GRID = "show-hour-grid"
        const val KEY_MULTI_DAY_VIEW_DAYS = "multi-day-view-days"
        const val KEY_HARMONISE_CALENDAR_COLORS = "harmonise-calendar-colors"
        const val KEY_AUTOFOCUS_EVENT_TITLE = "autofocus-event-title"
        const val KEY_DEFAULT_FORM_FIELDS = "default-form-fields"
        const val KEY_AGENDA_RANGE = "agenda-range"
        const val KEY_AGENDA_RANGE_DAYS = "agenda-range-days"
        const val KEY_AUTO_SYNC_INTERVAL = "auto-sync-interval"
        const val KEY_NOTIFY_QUICKSHELL = "notify-quickshell"
        const val KEY_MONTH_DAY_PANEL_WIDTH_DP = "month-day-panel-width-dp"
        const val KEY_AUTO_BACKUP_ENABLED = "auto-backup-enabled"
        const val KEY_AUTO_BACKUP_FOLDER = "auto-backup-folder"
        const val KEY_AUTO_BACKUP_INTERVAL_MINUTES = "auto-backup-interval-minutes"
        const val KEY_AUTO_BACKUP_LAST_RUN_MILLIS = "auto-backup-last-run-millis"
        const val KEY_AUTO_BACKUP_LAST_SUCCESS = "auto-backup-last-success"
        const val KEY_AUTO_BACKUP_CONSECUTIVE_FAILURES = "auto-backup-consecutive-failures"
    }
}
