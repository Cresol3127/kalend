package de.cresol.calendula

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import de.cresol.calendula.core.contacts.SpecialDateType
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
    val summary: String,
) {
    PAGES(
        "Pages",
        "One month fills the screen. Swipe left or right to change month, or swipe up to show the month agenda.",
    ),
    CONTINUOUS(
        "Scrolling months",
        "Each month sits under its own heading, with a little space setting it apart from the next.",
    ),
    DENSE(
        "Seamless weeks",
        "The weeks run on without a break, each month flowing straight into the next with no gap between them.",
    ),
    SPLIT(
        "Split",
        "Select a day to see its events to the right of the grid or, in narrower windows, below it.",
    ),
    POPUP(
        "Pop-up",
        "One month fills the screen. Tap a day to see all of its events in a small window over the month.",
    ),
}

internal enum class PastEventDisplay(
    val label: String,
) {
    SHOW("Show"),
    DIM("Dim"),
    HIDE("Hide"),
}

internal enum class AppFont(
    val label: String,
) {
    SYSTEM("System default"),
    ATKINSON("Atkinson Hyperlegible"),
    LORA("Lora"),
    JETBRAINS_MONO("JetBrains Mono"),
    CUSTOM("Custom font"),
}

internal const val MIN_AUTO_BACKUP_INTERVAL_MINUTES = 30L
internal const val DEFAULT_AUTO_BACKUP_INTERVAL_MINUTES = 1_440L
internal const val MAX_AUTO_BACKUP_INTERVAL_MINUTES = 525_600L
internal const val DEFAULT_AUTO_BACKUP_KEEP_COUNT = 5
internal val AUTO_BACKUP_KEEP_OPTIONS = listOf(1, 3, 5, 10, 20, 0)
internal const val MIN_EVENT_DURATION_MINUTES = 15
internal const val MAX_EVENT_DURATION_MINUTES = 480
internal const val DEFAULT_ALL_DAY_REMINDER_TIME_MINUTES = 540
internal const val DEFAULT_SNOOZE_MINUTES = 10
private const val MINUTES_PER_DAY = 1_440
private const val NO_REMINDER_OVERRIDE = "none"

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

private fun normalizeReminderMinutes(minutes: Iterable<Int>): List<Int> = minutes.filter { it >= 0 }.distinct().sorted()

private fun encodeReminderList(minutes: Iterable<Int>): String {
    val normalized = normalizeReminderMinutes(minutes)
    return if (normalized.isEmpty()) {
        NO_REMINDER_OVERRIDE
    } else {
        normalized.joinToString(",")
    }
}

/** Parse a default list, migrating the original scalar (`30` or `-1` for none). */
private fun decodeReminderList(raw: String?): List<Int> {
    val value = raw?.trim().orEmpty()
    if (value.isEmpty() || value.equals(NO_REMINDER_OVERRIDE, ignoreCase = true)) {
        return emptyList()
    }
    return normalizeReminderMinutes(value.split(',').mapNotNull { it.trim().toIntOrNull() })
}

/** Parse one override value; null means malformed so the calendar inherits. */
private fun decodeReminderOverrideList(raw: String): List<Int>? {
    val value = raw.trim()
    if (value.equals(NO_REMINDER_OVERRIDE, ignoreCase = true)) return emptyList()
    val parsed = value.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it >= 0 }
    return parsed.takeIf { it.isNotEmpty() }?.let(::normalizeReminderMinutes)
}

private fun encodeReminderOverrides(overrides: Map<String, List<Int>>): String =
    overrides.entries
        .filter { (id, _) -> id.isNotBlank() }
        .sortedBy { it.key }
        .joinToString("\n") { (id, minutes) ->
            val encodedId = URLEncoder.encode(id, StandardCharsets.UTF_8)
            "$encodedId=${encodeReminderList(minutes)}"
        }

private fun decodeReminderOverrides(raw: String?): Map<String, List<Int>> =
    raw
        .orEmpty()
        .split('\n', ';')
        .mapNotNull { line ->
            val separator = line.indexOf('=')
            if (separator <= 0) return@mapNotNull null
            val id =
                runCatching {
                    URLDecoder.decode(line.substring(0, separator).trim(), StandardCharsets.UTF_8)
                }.getOrNull()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val minutes =
                decodeReminderOverrideList(line.substring(separator + 1))
                    ?: return@mapNotNull null
            id to minutes
        }.toMap()

private fun encodeSpecialDateMap(values: Map<SpecialDateType, String>): String =
    values.entries
        .filter { (_, value) -> value.isNotBlank() }
        .sortedBy { it.key.name }
        .joinToString("\n") { (type, value) ->
            "${type.name}=${URLEncoder.encode(value, StandardCharsets.UTF_8)}"
        }

private fun decodeSpecialDateMap(raw: String?): Map<SpecialDateType, String> =
    raw
        .orEmpty()
        .lineSequence()
        .mapNotNull { line ->
            val separator = line.indexOf('=')
            if (separator <= 0) return@mapNotNull null
            val type =
                SpecialDateType.entries.firstOrNull {
                    it.name.equals(line.substring(0, separator).trim(), ignoreCase = true)
                } ?: return@mapNotNull null
            val value =
                runCatching {
                    URLDecoder.decode(line.substring(separator + 1), StandardCharsets.UTF_8)
                }.getOrNull()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            type to value
        }.toMap()

private fun encodeSpecialDatePaths(paths: List<String>): String =
    paths
        .map(String::trim)
        .filter(String::isNotEmpty)
        .distinct()
        .joinToString("\n") { URLEncoder.encode(it, StandardCharsets.UTF_8) }

private fun decodeSpecialDatePaths(raw: String?): List<String> =
    raw
        .orEmpty()
        .lineSequence()
        .mapNotNull { line ->
            val encoded = line.trim().takeIf(String::isNotEmpty) ?: return@mapNotNull null
            runCatching {
                URLDecoder.decode(encoded, StandardCharsets.UTF_8)
            }.getOrNull()?.takeIf(String::isNotBlank)
        }.distinct()
        .toList()

private fun encodeSpecialDateTypes(types: Set<SpecialDateType>): String = types.map(SpecialDateType::name).sorted().joinToString(",")

private fun decodeSpecialDateTypes(raw: String?): Set<SpecialDateType> =
    if (raw == null) {
        SpecialDateType.entries.toSet()
    } else {
        raw
            .split(',')
            .mapNotNull { name ->
                SpecialDateType.entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
            }.toSet()
    }

/**
 * Locale used for date/time formatting, week starts, and automatic hour-cycle
 * detection. Read once at the app boundary; an OS locale change takes effect
 * on the next launch.
 */
internal fun detectedFormatLocale(): Locale = Locale.getDefault(Locale.Category.FORMAT)

/** Formatting locale supplied once by the app boundary. */
internal val LocalFormatLocale = staticCompositionLocalOf { detectedFormatLocale() }

/** App-wide time formatting, provided once from the user's preferences. */
internal val LocalUse24HourFormat = compositionLocalOf { false }

/** App-wide first day of the week; `null` means the system locale's choice. */
internal val LocalWeekStart = compositionLocalOf<DayOfWeek?> { null }

/** Default agenda range, provided from preferences. */
internal val LocalAgendaRange = compositionLocalOf<AgendaRange> { AgendaRange.Month }

/** Settings shared by calendar, event editor, and app chrome. */
internal val LocalCalendulaPreferences = compositionLocalOf { CalendulaPreferences() }

/**
 * Resolve the default reminder lead time (in minutes) for a new event.
 * A matching per-calendar entry wins; `null` there means explicitly no
 * reminder, while an absent entry inherits the global default. All-day
 * defaults use Calendula's Android day-scale convention (for example 1_440 is
 * one day before, fired at [CalendulaPreferences.allDayReminderTimeMinutes]).
 */
internal fun CalendulaPreferences.reminderFor(
    calendarId: String,
    allDay: Boolean,
): List<Int> {
    val overrides =
        if (allDay) perCalendarAllDayReminderOverride else perCalendarReminderOverride
    val global = if (allDay) defaultAllDayReminder else defaultReminder
    val resolved =
        if (calendarId.isNotBlank() && overrides.containsKey(calendarId)) {
            overrides.getValue(calendarId)
        } else {
            global
        }
    return normalizeReminderMinutes(resolved)
}

/** Current local time, refreshed by the app so completed-event options stay live. */
internal val LocalCalendulaNow = compositionLocalOf { LocalDateTime.now() }

internal fun systemUses24HourFormat(locale: Locale): Boolean =
    runCatching {
        val formatter = DateFormat.getTimeInstance(DateFormat.SHORT, locale) as? SimpleDateFormat
        val pattern = formatter?.toPattern().orEmpty()
        pattern.contains('H') || pattern.contains('k')
    }.getOrDefault(false)

internal fun CalendulaPreferences.use24HourFormat(locale: Locale): Boolean = timeFormat.use24Hour ?: systemUses24HourFormat(locale)

internal fun CalendulaPreferences.weekStartDay(locale: Locale): DayOfWeek = weekStart.dayOfWeek ?: WeekFields.of(locale).firstDayOfWeek

/** Calendula labels a row by the ISO week of its first visible day. */
internal fun LocalDate.weekBadgeNumber(): Int = get(WeekFields.ISO.weekOfWeekBasedYear())

/** The seven dates of the week containing [date], starting at [weekStart]. */
internal fun weekDates(
    date: LocalDate,
    weekStart: DayOfWeek?,
    locale: Locale,
): List<LocalDate> {
    val firstDay = weekStart ?: WeekFields.of(locale).firstDayOfWeek
    val leadingDays = (date.dayOfWeek.value - firstDay.value + 7) % 7
    val start = date.minusDays(leadingDays.toLong())
    return (0..6).map { start.plusDays(it.toLong()) }
}

internal fun formatClockTime(
    time: LocalTime,
    use24Hour: Boolean,
    locale: Locale,
): String =
    time.format(
        DateTimeFormatter.ofPattern(
            if (use24Hour) "HH:mm" else "h:mm a",
            locale,
        ),
    )

internal fun formatClockHour(
    hour: Int,
    use24Hour: Boolean,
    locale: Locale,
): String =
    LocalTime
        .of(hour % 24, 0)
        .format(
            DateTimeFormatter.ofPattern(
                if (use24Hour) "HH:mm" else "h a",
                locale,
            ),
        )

internal fun formatMinuteOfDayRange(
    startMinute: Int,
    endMinute: Int,
    use24Hour: Boolean,
    locale: Locale,
): String {
    val start = LocalTime.of((startMinute / 60) % 24, startMinute % 60)
    val end = LocalTime.of((endMinute / 60) % 24, endMinute % 60)
    return formatClockRange(start, end, use24Hour, locale)
}

internal fun formatClockRange(
    start: LocalTime,
    end: LocalTime,
    use24Hour: Boolean,
    locale: Locale,
): String {
    if (use24Hour) {
        return "${formatClockTime(start, true, locale)} – ${formatClockTime(end, true, locale)}"
    }
    val startPeriod = start.format(DateTimeFormatter.ofPattern("a", locale))
    val endPeriod = end.format(DateTimeFormatter.ofPattern("a", locale))
    return if (startPeriod == endPeriod) {
        val startClock = start.format(DateTimeFormatter.ofPattern("h:mm", locale))
        "$startClock – ${formatClockTime(end, false, locale)}"
    } else {
        "${formatClockTime(start, false, locale)} – ${formatClockTime(end, false, locale)}"
    }
}

internal data class CalendulaPreferences(
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    val followGtkPalette: Boolean = true,
    val displayScale: DisplayScaleOption = DisplayScaleOption.AUTO,
    val headingFont: AppFont = AppFont.SYSTEM,
    val bodyFont: AppFont = AppFont.SYSTEM,
    val headingFontStamp: Int = 0,
    val bodyFontStamp: Int = 0,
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
    val defaultReminder: List<Int> = emptyList(),
    val remindersEnabled: Boolean = true,
    val defaultAllDayReminder: List<Int> = emptyList(),
    val allDayReminderTimeMinutes: Int = DEFAULT_ALL_DAY_REMINDER_TIME_MINUTES,
    val snoozeMinutes: Int = DEFAULT_SNOOZE_MINUTES,
    val perCalendarReminderOverride: Map<String, List<Int>> = emptyMap(),
    val perCalendarAllDayReminderOverride: Map<String, List<Int>> = emptyMap(),
    val dimCompletedEvents: Boolean = false,
    val tapOpensEditor: Boolean = false,
    val pastEventDisplay: PastEventDisplay = PastEventDisplay.SHOW,
    val timelineScale: TimelineScale = TimelineScale.Regular,
    val timelineHours: TimelineHours = TimelineHours(),
    val showHourGrid: Boolean = false,
    val multiDayViewDays: Int = 3,
    val harmoniseCalendarColors: Boolean = false,
    val autofocusEventTitle: Boolean = true,
    val defaultFormFields: Set<MoreFieldKind> = emptySet(),
    val agendaRange: AgendaRange = AgendaRange.Month,
    val autoSyncInterval: AutoSyncInterval = AutoSyncInterval.THIRTY_SECONDS,
    val monthDayPanelWidthDp: Float = 320f,
    val autoBackupEnabled: Boolean = false,
    val autoBackupFolder: String? = null,
    val autoBackupIntervalMinutes: Long = DEFAULT_AUTO_BACKUP_INTERVAL_MINUTES,
    val autoBackupAfterChanges: Boolean = false,
    val autoBackupCalendarIds: Set<String> = emptySet(),
    val autoBackupSingleFile: Boolean = true,
    val autoBackupKeepCount: Int = DEFAULT_AUTO_BACKUP_KEEP_COUNT,
    val autoBackupLastRunMillis: Long = 0L,
    val autoBackupLastSuccess: Boolean = false,
    val autoBackupConsecutiveFailures: Int = 0,
    val specialDatesEnabled: Boolean = false,
    val specialDatesTypes: Set<SpecialDateType> = SpecialDateType.entries.toSet(),
    val specialDatesCalendarIds: Map<SpecialDateType, String> = emptyMap(),
    val specialDatesTitleTemplates: Map<SpecialDateType, String> = emptyMap(),
    val specialDatesShowYear: Boolean = true,
    val specialDatesVcardPaths: List<String> = emptyList(),
    val specialDatesLastRunMillis: Long = 0L,
    val specialDatesLastStatus: String? = null,
    val calendarGroups: List<CalendarGroup> = emptyList(),
    val eventTemplates: List<EventTemplate> = emptyList(),
    val recentTemplateIds: List<String> = emptyList(),
    val templatePickerOnNewEvent: Boolean = false,
    val quickAddBar: Boolean = false,
    val onboardingAnswers: Set<OnboardingStep> = emptySet(),
    val onboardingDoneShown: Boolean = false,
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
            displayScale =
                enumValue(
                    preferences.get(KEY_DISPLAY_SCALE, null),
                    defaults.displayScale,
                ),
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
            headingFontStamp =
                preferences
                    .getInt(KEY_HEADING_FONT_STAMP, defaults.headingFontStamp)
                    .coerceAtLeast(0),
            bodyFontStamp =
                preferences
                    .getInt(KEY_BODY_FONT_STAMP, defaults.bodyFontStamp)
                    .coerceAtLeast(0),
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
            defaultReminder =
                decodeReminderList(preferences.get(KEY_DEFAULT_REMINDER, null)),
            remindersEnabled =
                preferences.storedBoolean(
                    KEY_REMINDERS_ENABLED,
                    defaults.remindersEnabled,
                ),
            defaultAllDayReminder =
                decodeReminderList(preferences.get(KEY_DEFAULT_ALL_DAY_REMINDER, null)),
            allDayReminderTimeMinutes =
                (
                    preferences.storedInt(KEY_ALL_DAY_REMINDER_TIME_MINUTES)
                        ?: defaults.allDayReminderTimeMinutes
                ).coerceIn(0, MINUTES_PER_DAY - 1),
            snoozeMinutes =
                (preferences.storedInt(KEY_SNOOZE_MINUTES) ?: defaults.snoozeMinutes)
                    .coerceAtLeast(1),
            perCalendarReminderOverride =
                decodeReminderOverrides(preferences.get(KEY_PER_CALENDAR_REMINDER_OVERRIDE, null)),
            perCalendarAllDayReminderOverride =
                decodeReminderOverrides(
                    preferences.get(KEY_PER_CALENDAR_ALL_DAY_REMINDER_OVERRIDE, null),
                ),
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
                parseTimelineScale(preferences.get(KEY_TIMELINE_SCALE, null))
                    ?: defaults.timelineScale,
            timelineHours =
                TimelineHours.of(
                    enabled =
                        preferences.getBoolean(
                            KEY_TIMELINE_HOURS_ENABLED,
                            defaults.timelineHours.enabled,
                        ),
                    startHour =
                        preferences.getInt(
                            KEY_TIMELINE_HOURS_START,
                            defaults.timelineHours.startHour,
                        ),
                    endHour =
                        preferences.getInt(
                            KEY_TIMELINE_HOURS_END,
                            defaults.timelineHours.endHour,
                        ),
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
            autoBackupAfterChanges =
                preferences.getBoolean(
                    KEY_AUTO_BACKUP_AFTER_CHANGES,
                    defaults.autoBackupAfterChanges,
                ),
            autoBackupCalendarIds =
                preferences
                    .get(KEY_AUTO_BACKUP_CALENDAR_IDS, "")
                    .lineSequence()
                    .map(String::trim)
                    .filter(String::isNotEmpty)
                    .toSet(),
            autoBackupSingleFile =
                preferences.getBoolean(
                    KEY_AUTO_BACKUP_SINGLE_FILE,
                    defaults.autoBackupSingleFile,
                ),
            autoBackupKeepCount =
                preferences
                    .getInt(KEY_AUTO_BACKUP_KEEP_COUNT, defaults.autoBackupKeepCount)
                    .coerceAtLeast(0),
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
            specialDatesEnabled =
                preferences.getBoolean(
                    KEY_SPECIAL_DATES_ENABLED,
                    defaults.specialDatesEnabled,
                ),
            specialDatesTypes =
                decodeSpecialDateTypes(preferences.get(KEY_SPECIAL_DATES_TYPES, null)),
            specialDatesCalendarIds =
                decodeSpecialDateMap(preferences.get(KEY_SPECIAL_DATES_CALENDAR_IDS, null)),
            specialDatesTitleTemplates =
                decodeSpecialDateMap(preferences.get(KEY_SPECIAL_DATES_TITLE_TEMPLATES, null)),
            specialDatesShowYear =
                preferences.getBoolean(
                    KEY_SPECIAL_DATES_SHOW_YEAR,
                    defaults.specialDatesShowYear,
                ),
            specialDatesVcardPaths =
                decodeSpecialDatePaths(preferences.get(KEY_SPECIAL_DATES_VCARD_PATHS, null)),
            specialDatesLastRunMillis =
                preferences
                    .getLong(
                        KEY_SPECIAL_DATES_LAST_RUN_MILLIS,
                        defaults.specialDatesLastRunMillis,
                    ).coerceAtLeast(0L),
            specialDatesLastStatus =
                preferences
                    .get(KEY_SPECIAL_DATES_LAST_STATUS, null)
                    ?.trim()
                    ?.takeIf(String::isNotEmpty),
            calendarGroups = decodeCalendarGroups(preferences.get(KEY_CALENDAR_GROUPS, null)),
            eventTemplates = decodeEventTemplates(preferences.get(KEY_EVENT_TEMPLATES, null)),
            onboardingAnswers =
                preferences
                    .get(KEY_ONBOARDING_ANSWERS, "")
                    .split(',')
                    .map(String::trim)
                    .filter(String::isNotEmpty)
                    .mapNotNull { raw ->
                        OnboardingStep.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                    }.toSet(),
            onboardingDoneShown = preferences.getBoolean(KEY_ONBOARDING_DONE_SHOWN, false),
            recentTemplateIds =
                preferences
                    .get(KEY_RECENT_TEMPLATE_IDS, "")
                    .lineSequence()
                    .map(String::trim)
                    .filter(String::isNotEmpty)
                    .distinct()
                    .toList(),
            templatePickerOnNewEvent =
                preferences.getBoolean(
                    KEY_TEMPLATE_PICKER_ON_NEW_EVENT,
                    defaults.templatePickerOnNewEvent,
                ),
            quickAddBar = preferences.getBoolean(KEY_QUICK_ADD_BAR, defaults.quickAddBar),
        )
    }

    fun save(value: CalendulaPreferences) {
        runCatching {
            preferences.put(KEY_APPEARANCE_MODE, value.appearanceMode.name)
            preferences.putBoolean(KEY_FOLLOW_GTK_PALETTE, value.followGtkPalette)
            preferences.put(KEY_DISPLAY_SCALE, value.displayScale.name)
            preferences.put(KEY_HEADING_FONT, value.headingFont.name)
            preferences.put(KEY_BODY_FONT, value.bodyFont.name)
            preferences.putInt(KEY_HEADING_FONT_STAMP, value.headingFontStamp.coerceAtLeast(0))
            preferences.putInt(KEY_BODY_FONT_STAMP, value.bodyFontStamp.coerceAtLeast(0))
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
            preferences.put(KEY_DEFAULT_REMINDER, encodeReminderList(value.defaultReminder))
            preferences.putBoolean(KEY_REMINDERS_ENABLED, value.remindersEnabled)
            preferences.put(
                KEY_DEFAULT_ALL_DAY_REMINDER,
                encodeReminderList(value.defaultAllDayReminder),
            )
            preferences.putInt(
                KEY_ALL_DAY_REMINDER_TIME_MINUTES,
                value.allDayReminderTimeMinutes.coerceIn(0, MINUTES_PER_DAY - 1),
            )
            preferences.putInt(KEY_SNOOZE_MINUTES, value.snoozeMinutes.coerceAtLeast(1))
            val encodedReminderOverrides = encodeReminderOverrides(value.perCalendarReminderOverride)
            if (encodedReminderOverrides.isEmpty()) {
                preferences.remove(KEY_PER_CALENDAR_REMINDER_OVERRIDE)
            } else {
                preferences.put(KEY_PER_CALENDAR_REMINDER_OVERRIDE, encodedReminderOverrides)
            }
            val encodedAllDayReminderOverrides =
                encodeReminderOverrides(value.perCalendarAllDayReminderOverride)
            if (encodedAllDayReminderOverrides.isEmpty()) {
                preferences.remove(KEY_PER_CALENDAR_ALL_DAY_REMINDER_OVERRIDE)
            } else {
                preferences.put(
                    KEY_PER_CALENDAR_ALL_DAY_REMINDER_OVERRIDE,
                    encodedAllDayReminderOverrides,
                )
            }
            preferences.putBoolean(KEY_DIM_COMPLETED_EVENTS, value.dimCompletedEvents)
            preferences.putBoolean(KEY_TAP_OPENS_EDITOR, value.tapOpensEditor)
            preferences.put(KEY_PAST_EVENT_DISPLAY, value.pastEventDisplay.name)
            preferences.put(KEY_TIMELINE_SCALE, value.timelineScale.storageValue())
            preferences.putBoolean(KEY_TIMELINE_HOURS_ENABLED, value.timelineHours.enabled)
            preferences.putInt(KEY_TIMELINE_HOURS_START, value.timelineHours.startHour)
            preferences.putInt(KEY_TIMELINE_HOURS_END, value.timelineHours.endHour)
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
            preferences.putBoolean(KEY_AUTO_BACKUP_AFTER_CHANGES, value.autoBackupAfterChanges)
            val encodedAutoBackupIds = value.autoBackupCalendarIds.sorted().joinToString("\n")
            if (encodedAutoBackupIds.isEmpty()) {
                preferences.remove(KEY_AUTO_BACKUP_CALENDAR_IDS)
            } else {
                preferences.put(KEY_AUTO_BACKUP_CALENDAR_IDS, encodedAutoBackupIds)
            }
            preferences.putBoolean(KEY_AUTO_BACKUP_SINGLE_FILE, value.autoBackupSingleFile)
            preferences.putInt(KEY_AUTO_BACKUP_KEEP_COUNT, value.autoBackupKeepCount.coerceAtLeast(0))
            preferences.putLong(
                KEY_AUTO_BACKUP_LAST_RUN_MILLIS,
                value.autoBackupLastRunMillis.coerceAtLeast(0L),
            )
            preferences.putBoolean(KEY_AUTO_BACKUP_LAST_SUCCESS, value.autoBackupLastSuccess)
            preferences.putInt(
                KEY_AUTO_BACKUP_CONSECUTIVE_FAILURES,
                value.autoBackupConsecutiveFailures.coerceAtLeast(0),
            )
            preferences.putBoolean(KEY_SPECIAL_DATES_ENABLED, value.specialDatesEnabled)
            preferences.put(KEY_SPECIAL_DATES_TYPES, encodeSpecialDateTypes(value.specialDatesTypes))
            val encodedSpecialDateIds = encodeSpecialDateMap(value.specialDatesCalendarIds)
            if (encodedSpecialDateIds.isEmpty()) {
                preferences.remove(KEY_SPECIAL_DATES_CALENDAR_IDS)
            } else {
                preferences.put(KEY_SPECIAL_DATES_CALENDAR_IDS, encodedSpecialDateIds)
            }
            val encodedSpecialDateTemplates = encodeSpecialDateMap(value.specialDatesTitleTemplates)
            if (encodedSpecialDateTemplates.isEmpty()) {
                preferences.remove(KEY_SPECIAL_DATES_TITLE_TEMPLATES)
            } else {
                preferences.put(KEY_SPECIAL_DATES_TITLE_TEMPLATES, encodedSpecialDateTemplates)
            }
            preferences.putBoolean(KEY_SPECIAL_DATES_SHOW_YEAR, value.specialDatesShowYear)
            val encodedSpecialDatePaths = encodeSpecialDatePaths(value.specialDatesVcardPaths)
            if (encodedSpecialDatePaths.isEmpty()) {
                preferences.remove(KEY_SPECIAL_DATES_VCARD_PATHS)
            } else {
                preferences.put(KEY_SPECIAL_DATES_VCARD_PATHS, encodedSpecialDatePaths)
            }
            preferences.putLong(
                KEY_SPECIAL_DATES_LAST_RUN_MILLIS,
                value.specialDatesLastRunMillis.coerceAtLeast(0L),
            )
            if (value.specialDatesLastStatus == null) {
                preferences.remove(KEY_SPECIAL_DATES_LAST_STATUS)
            } else {
                preferences.put(KEY_SPECIAL_DATES_LAST_STATUS, value.specialDatesLastStatus)
            }
            if (value.onboardingAnswers.isEmpty()) {
                preferences.remove(KEY_ONBOARDING_ANSWERS)
            } else {
                preferences.put(
                    KEY_ONBOARDING_ANSWERS,
                    value.onboardingAnswers.joinToString(",") { it.name },
                )
            }
            preferences.putBoolean(KEY_ONBOARDING_DONE_SHOWN, value.onboardingDoneShown)
            val encodedGroups = encodeCalendarGroups(value.calendarGroups)
            if (encodedGroups == null) {
                preferences.remove(KEY_CALENDAR_GROUPS)
            } else {
                preferences.put(KEY_CALENDAR_GROUPS, encodedGroups)
            }
            val encodedTemplates = encodeEventTemplates(value.eventTemplates)
            if (encodedTemplates == null) {
                preferences.remove(KEY_EVENT_TEMPLATES)
            } else {
                preferences.put(KEY_EVENT_TEMPLATES, encodedTemplates)
            }
            val encodedRecentTemplates = value.recentTemplateIds.distinct().joinToString("\n")
            if (encodedRecentTemplates.isEmpty()) {
                preferences.remove(KEY_RECENT_TEMPLATE_IDS)
            } else {
                preferences.put(KEY_RECENT_TEMPLATE_IDS, encodedRecentTemplates)
            }
            preferences.putBoolean(
                KEY_TEMPLATE_PICKER_ON_NEW_EVENT,
                value.templatePickerOnNewEvent,
            )
            preferences.putBoolean(KEY_QUICK_ADD_BAR, value.quickAddBar)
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

    private fun Preferences.storedInt(key: String): Int? = runCatching { get(key, null)?.trim()?.toIntOrNull() }.getOrNull()

    private fun Preferences.storedBoolean(
        key: String,
        fallback: Boolean,
    ): Boolean =
        when (runCatching { get(key, null)?.trim() }.getOrNull()?.lowercase(Locale.ROOT)) {
            "true" -> true
            "false" -> false
            else -> fallback
        }

    private companion object {
        const val MIN_MULTI_DAY_VIEW_DAYS = 2
        const val MAX_MULTI_DAY_VIEW_DAYS = 7
        const val KEY_APPEARANCE_MODE = "appearance-mode"
        const val KEY_FOLLOW_GTK_PALETTE = "follow-gtk-palette"
        const val KEY_DISPLAY_SCALE = "display-scale"
        const val KEY_HEADING_FONT = "heading-font"
        const val KEY_BODY_FONT = "body-font"
        const val KEY_HEADING_FONT_STAMP = "heading-font-stamp"
        const val KEY_BODY_FONT_STAMP = "body-font-stamp"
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
        const val KEY_REMINDERS_ENABLED = "reminders-enabled"
        const val KEY_DEFAULT_ALL_DAY_REMINDER = "default-all-day-reminder-minutes"
        const val KEY_ALL_DAY_REMINDER_TIME_MINUTES = "all-day-reminder-time-minutes"
        const val KEY_SNOOZE_MINUTES = "snooze-minutes"
        const val KEY_PER_CALENDAR_REMINDER_OVERRIDE = "per-calendar-reminder-override"
        const val KEY_PER_CALENDAR_ALL_DAY_REMINDER_OVERRIDE =
            "per-calendar-all-day-reminder-override"
        const val KEY_DIM_COMPLETED_EVENTS = "dim-completed-events"
        const val KEY_TAP_OPENS_EDITOR = "tap-opens-editor"
        const val KEY_PAST_EVENT_DISPLAY = "past-event-display"
        const val KEY_TIMELINE_SCALE = "timeline-scale"
        const val KEY_TIMELINE_HOURS_ENABLED = "timeline-hours-enabled"
        const val KEY_TIMELINE_HOURS_START = "timeline-hours-start"
        const val KEY_TIMELINE_HOURS_END = "timeline-hours-end"
        const val KEY_SHOW_HOUR_GRID = "show-hour-grid"
        const val KEY_MULTI_DAY_VIEW_DAYS = "multi-day-view-days"
        const val KEY_HARMONISE_CALENDAR_COLORS = "harmonise-calendar-colors"
        const val KEY_AUTOFOCUS_EVENT_TITLE = "autofocus-event-title"
        const val KEY_DEFAULT_FORM_FIELDS = "default-form-fields"
        const val KEY_AGENDA_RANGE = "agenda-range"
        const val KEY_AGENDA_RANGE_DAYS = "agenda-range-days"
        const val KEY_AUTO_SYNC_INTERVAL = "auto-sync-interval"
        const val KEY_MONTH_DAY_PANEL_WIDTH_DP = "month-day-panel-width-dp"
        const val KEY_AUTO_BACKUP_ENABLED = "auto-backup-enabled"
        const val KEY_AUTO_BACKUP_FOLDER = "auto-backup-folder"
        const val KEY_AUTO_BACKUP_INTERVAL_MINUTES = "auto-backup-interval-minutes"
        const val KEY_AUTO_BACKUP_AFTER_CHANGES = "auto-backup-after-changes"
        const val KEY_AUTO_BACKUP_CALENDAR_IDS = "auto-backup-calendar-ids"
        const val KEY_AUTO_BACKUP_SINGLE_FILE = "auto-backup-single-file"
        const val KEY_AUTO_BACKUP_KEEP_COUNT = "auto-backup-keep-count"
        const val KEY_AUTO_BACKUP_LAST_RUN_MILLIS = "auto-backup-last-run-millis"
        const val KEY_AUTO_BACKUP_LAST_SUCCESS = "auto-backup-last-success"
        const val KEY_AUTO_BACKUP_CONSECUTIVE_FAILURES = "auto-backup-consecutive-failures"
        const val KEY_SPECIAL_DATES_ENABLED = "special-dates-enabled"
        const val KEY_SPECIAL_DATES_TYPES = "special-dates-types"
        const val KEY_SPECIAL_DATES_CALENDAR_IDS = "special-dates-calendar-ids"
        const val KEY_SPECIAL_DATES_TITLE_TEMPLATES = "special-dates-title-templates"
        const val KEY_SPECIAL_DATES_SHOW_YEAR = "special-dates-show-year"
        const val KEY_SPECIAL_DATES_VCARD_PATHS = "special-dates-vcard-paths"
        const val KEY_SPECIAL_DATES_LAST_RUN_MILLIS = "special-dates-last-run-millis"
        const val KEY_SPECIAL_DATES_LAST_STATUS = "special-dates-last-status"
        const val KEY_CALENDAR_GROUPS = "calendar-groups"
        const val KEY_EVENT_TEMPLATES = "event-templates"
        const val KEY_RECENT_TEMPLATE_IDS = "recent-template-ids"
        const val KEY_TEMPLATE_PICKER_ON_NEW_EVENT = "template-picker-on-new-event"
        const val KEY_QUICK_ADD_BAR = "quick-add-bar"
        const val KEY_ONBOARDING_ANSWERS = "onboarding-answers"
        const val KEY_ONBOARDING_DONE_SHOWN = "onboarding-done-shown"
    }
}
