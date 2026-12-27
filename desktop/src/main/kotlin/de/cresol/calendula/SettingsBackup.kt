package de.cresol.calendula

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate

internal fun settingsBackupFileName(date: LocalDate = LocalDate.now()): String = "kalend-settings-$date.json"

internal fun autoBackupKeepLabel(keepCount: Int): String =
    when {
        keepCount <= 0 -> "Keep all"
        keepCount == 1 -> "Keep 1 backup"
        else -> "Keep $keepCount backups"
    }

/**
 * Dependency-free JSON export & import for [CalendulaPreferences].
 * Never exports credentials, keyring passwords, or runtime sync state.
 */
internal object SettingsBackup {
    private const val FORMAT_VERSION = 1

    fun exportToJson(preferences: CalendulaPreferences): String {
        val fields = linkedMapOf<String, String>()
        fields["formatVersion"] = FORMAT_VERSION.toString()
        fields["appearanceMode"] = quote(preferences.appearanceMode.name)
        fields["followGtkPalette"] = preferences.followGtkPalette.toString()
        fields["displayScale"] = quote(preferences.displayScale.name)
        fields["headingFont"] = quote(preferences.headingFont.name)
        fields["bodyFont"] = quote(preferences.bodyFont.name)
        fields["defaultView"] = quote(preferences.defaultView.name)
        fields["weekStart"] = quote(preferences.weekStart.name)
        fields["timeFormat"] = quote(preferences.timeFormat.name)
        fields["dragToReschedule"] = preferences.dragToReschedule.toString()
        fields["defaultEventDurationMinutes"] = preferences.defaultEventDurationMinutes.toString()
        fields["defaultCalendarId"] = preferences.defaultCalendarId?.let(::quote) ?: "null"
        fields["allowColorOnUnsupportedCalendars"] = preferences.allowColorOnUnsupportedCalendars.toString()
        fields["hiddenMonthCalendarIds"] = quoteStringArray(preferences.hiddenMonthCalendarIds.sorted())
        fields["monthViewStyle"] = quote(preferences.monthViewStyle.name)
        fields["showWeekNumbers"] = preferences.showWeekNumbers.toString()
        fields["showMonthStartTimes"] = preferences.showMonthStartTimes.toString()
        fields["toolbarToday"] = preferences.toolbarToday.toString()
        fields["agendaRangeBar"] = preferences.agendaRangeBar.toString()
        fields["showLocation"] = preferences.showLocation.toString()
        fields["showDescription"] = preferences.showDescription.toString()
        fields["defaultReminder"] = quoteIntArray(preferences.defaultReminder)
        fields["remindersEnabled"] = preferences.remindersEnabled.toString()
        fields["defaultAllDayReminder"] = quoteIntArray(preferences.defaultAllDayReminder)
        fields["allDayReminderTimeMinutes"] = preferences.allDayReminderTimeMinutes.toString()
        fields["snoozeMinutes"] = preferences.snoozeMinutes.toString()
        fields["dimCompletedEvents"] = preferences.dimCompletedEvents.toString()
        fields["tapOpensEditor"] = preferences.tapOpensEditor.toString()
        fields["pastEventDisplay"] = quote(preferences.pastEventDisplay.name)
        fields["timelineScale"] = quote(preferences.timelineScale.storageValue())
        fields["timelineHoursEnabled"] = preferences.timelineHours.enabled.toString()
        fields["timelineHoursStart"] = preferences.timelineHours.startHour.toString()
        fields["timelineHoursEnd"] = preferences.timelineHours.endHour.toString()
        fields["showHourGrid"] = preferences.showHourGrid.toString()
        fields["multiDayViewDays"] = preferences.multiDayViewDays.toString()
        fields["harmoniseCalendarColors"] = preferences.harmoniseCalendarColors.toString()
        fields["autofocusEventTitle"] = preferences.autofocusEventTitle.toString()
        fields["defaultFormFields"] = quoteStringArray(preferences.defaultFormFields.map(MoreFieldKind::name).sorted())
        fields["agendaRange"] = quote(preferences.agendaRange.storageValue())
        fields["autoSyncInterval"] = quote(preferences.autoSyncInterval.name)
        fields["autoBackupEnabled"] = preferences.autoBackupEnabled.toString()
        fields["autoBackupIntervalMinutes"] = preferences.autoBackupIntervalMinutes.toString()
        fields["autoBackupAfterChanges"] = preferences.autoBackupAfterChanges.toString()
        fields["autoBackupCalendarIds"] = quoteStringArray(preferences.autoBackupCalendarIds.sorted())
        fields["autoBackupSingleFile"] = preferences.autoBackupSingleFile.toString()
        fields["autoBackupKeepCount"] = preferences.autoBackupKeepCount.toString()
        fields["templatePickerOnNewEvent"] = preferences.templatePickerOnNewEvent.toString()
        fields["quickAddBar"] = preferences.quickAddBar.toString()
        encodeCalendarGroups(preferences.calendarGroups)?.let { encoded ->
            fields["calendarGroupsEncoded"] = quote(encoded)
        }
        encodeEventTemplates(preferences.eventTemplates)?.let { encoded ->
            fields["eventTemplatesEncoded"] = quote(encoded)
        }
        return buildString {
            append("{\n")
            val entries = fields.entries.toList()
            entries.forEachIndexed { index, (key, value) ->
                append("  ").append(quote(key)).append(": ").append(value)
                if (index < entries.lastIndex) append(",")
                append("\n")
            }
            append("}\n")
        }
    }

    fun importFromJson(
        rawJson: String,
        base: CalendulaPreferences = CalendulaPreferences(),
    ): CalendulaPreferences {
        val parsed = parseFlatJsonObject(rawJson)
        require(parsed.isNotEmpty()) { "This file doesn't contain valid Kalend settings." }

        fun str(key: String): String? = parsed[key] as? String

        fun bool(
            key: String,
            fallback: Boolean,
        ): Boolean = (parsed[key] as? Boolean) ?: fallback

        fun int(
            key: String,
            fallback: Int,
        ): Int = (parsed[key] as? Number)?.toInt() ?: fallback

        fun long(
            key: String,
            fallback: Long,
        ): Long = (parsed[key] as? Number)?.toLong() ?: fallback

        fun stringList(key: String): List<String>? = (parsed[key] as? List<*>)?.mapNotNull { it as? String }

        fun intList(key: String): List<Int>? = (parsed[key] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }

        fun <T : Enum<T>> enumVal(
            key: String,
            fallback: T,
        ): T {
            val raw = str(key) ?: return fallback
            return fallback.declaringJavaClass.enumConstants?.firstOrNull { it.name == raw } ?: fallback
        }

        val updatedTimelineHours =
            TimelineHours.of(
                enabled = bool("timelineHoursEnabled", base.timelineHours.enabled),
                startHour = int("timelineHoursStart", base.timelineHours.startHour),
                endHour = int("timelineHoursEnd", base.timelineHours.endHour),
            )

        return base.copy(
            appearanceMode = enumVal("appearanceMode", base.appearanceMode),
            followGtkPalette = bool("followGtkPalette", base.followGtkPalette),
            displayScale = enumVal("displayScale", base.displayScale),
            headingFont = enumVal("headingFont", base.headingFont),
            bodyFont = enumVal("bodyFont", base.bodyFont),
            defaultView = enumVal("defaultView", base.defaultView),
            weekStart = enumVal("weekStart", base.weekStart),
            timeFormat = enumVal("timeFormat", base.timeFormat),
            dragToReschedule = bool("dragToReschedule", base.dragToReschedule),
            defaultEventDurationMinutes =
                int("defaultEventDurationMinutes", base.defaultEventDurationMinutes)
                    .coerceIn(MIN_EVENT_DURATION_MINUTES, MAX_EVENT_DURATION_MINUTES),
            defaultCalendarId =
                if (parsed.containsKey("defaultCalendarId")) {
                    str("defaultCalendarId")?.takeIf(String::isNotBlank)
                } else {
                    base.defaultCalendarId
                },
            allowColorOnUnsupportedCalendars =
                bool("allowColorOnUnsupportedCalendars", base.allowColorOnUnsupportedCalendars),
            hiddenMonthCalendarIds =
                stringList("hiddenMonthCalendarIds")?.toSet() ?: base.hiddenMonthCalendarIds,
            monthViewStyle = enumVal("monthViewStyle", base.monthViewStyle),
            showWeekNumbers = bool("showWeekNumbers", base.showWeekNumbers),
            showMonthStartTimes = bool("showMonthStartTimes", base.showMonthStartTimes),
            toolbarToday = bool("toolbarToday", base.toolbarToday),
            agendaRangeBar = bool("agendaRangeBar", base.agendaRangeBar),
            showLocation = bool("showLocation", base.showLocation),
            showDescription = bool("showDescription", base.showDescription),
            defaultReminder = intList("defaultReminder")?.filter { it >= 0 }?.distinct()?.sorted() ?: base.defaultReminder,
            remindersEnabled = bool("remindersEnabled", base.remindersEnabled),
            defaultAllDayReminder =
                intList("defaultAllDayReminder")?.filter { it >= 0 }?.distinct()?.sorted()
                    ?: base.defaultAllDayReminder,
            allDayReminderTimeMinutes =
                int("allDayReminderTimeMinutes", base.allDayReminderTimeMinutes).coerceIn(0, 1439),
            snoozeMinutes = int("snoozeMinutes", base.snoozeMinutes).coerceAtLeast(1),
            dimCompletedEvents = bool("dimCompletedEvents", base.dimCompletedEvents),
            tapOpensEditor = bool("tapOpensEditor", base.tapOpensEditor),
            pastEventDisplay = enumVal("pastEventDisplay", base.pastEventDisplay),
            timelineScale = str("timelineScale")?.let(::parseTimelineScale) ?: base.timelineScale,
            timelineHours = updatedTimelineHours,
            showHourGrid = bool("showHourGrid", base.showHourGrid),
            multiDayViewDays = int("multiDayViewDays", base.multiDayViewDays).coerceIn(2, 7),
            harmoniseCalendarColors = bool("harmoniseCalendarColors", base.harmoniseCalendarColors),
            autofocusEventTitle = bool("autofocusEventTitle", base.autofocusEventTitle),
            defaultFormFields =
                stringList("defaultFormFields")
                    ?.mapNotNull { runCatching { MoreFieldKind.valueOf(it) }.getOrNull() }
                    ?.toSet()
                    ?: base.defaultFormFields,
            agendaRange =
                str("agendaRange")?.let { parseAgendaRange(it, null, base.agendaRange) }
                    ?: base.agendaRange,
            autoSyncInterval = enumVal("autoSyncInterval", base.autoSyncInterval),
            autoBackupEnabled = bool("autoBackupEnabled", base.autoBackupEnabled),
            autoBackupIntervalMinutes =
                long("autoBackupIntervalMinutes", base.autoBackupIntervalMinutes)
                    .coerceIn(MIN_AUTO_BACKUP_INTERVAL_MINUTES, MAX_AUTO_BACKUP_INTERVAL_MINUTES),
            autoBackupAfterChanges = bool("autoBackupAfterChanges", base.autoBackupAfterChanges),
            autoBackupCalendarIds =
                stringList("autoBackupCalendarIds")?.toSet() ?: base.autoBackupCalendarIds,
            autoBackupSingleFile = bool("autoBackupSingleFile", base.autoBackupSingleFile),
            autoBackupKeepCount = int("autoBackupKeepCount", base.autoBackupKeepCount).coerceAtLeast(0),
            templatePickerOnNewEvent = bool("templatePickerOnNewEvent", base.templatePickerOnNewEvent),
            quickAddBar = bool("quickAddBar", base.quickAddBar),
            calendarGroups =
                str("calendarGroupsEncoded")?.let(::decodeCalendarGroups) ?: base.calendarGroups,
            eventTemplates =
                str("eventTemplatesEncoded")?.let(::decodeEventTemplates) ?: base.eventTemplates,
        )
    }

    fun writeToFile(
        file: Path,
        preferences: CalendulaPreferences,
    ) {
        Files.writeString(file, exportToJson(preferences), StandardCharsets.UTF_8)
    }

    fun readFromFile(
        file: Path,
        base: CalendulaPreferences,
    ): CalendulaPreferences = importFromJson(Files.readString(file, StandardCharsets.UTF_8), base)

    private fun quote(value: String): String =
        buildString(value.length + 2) {
            append('"')
            for (ch in value) {
                when (ch) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else ->
                        if (ch.code < 0x20) {
                            append("\\u%04x".format(ch.code))
                        } else {
                            append(ch)
                        }
                }
            }
            append('"')
        }

    private fun quoteStringArray(values: List<String>): String =
        values.joinToString(prefix = "[", postfix = "]", separator = ", ", transform = ::quote)

    private fun quoteIntArray(values: List<Int>): String = values.joinToString(prefix = "[", postfix = "]", separator = ", ")

    private fun parseFlatJsonObject(raw: String): Map<String, Any?> {
        val parser = SimpleJsonParser(raw)
        val root = parser.parseValue()
        return (root as? Map<*, *>)
            ?.entries
            ?.mapNotNull { (k, v) -> (k as? String)?.let { it to v } }
            ?.toMap()
            ?: emptyMap()
    }
}

private class SimpleJsonParser(
    private val input: String,
) {
    private var pos = 0

    fun parseValue(): Any? {
        skipWhitespace()
        if (pos >= input.length) return null
        return when (input[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> expectLiteral("true", true)
            'f' -> expectLiteral("false", false)
            'n' -> expectLiteral("null", null)
            else -> parseNumber()
        }
    }

    private fun parseObject(): Map<String, Any?> {
        pos++ // '{'
        val result = LinkedHashMap<String, Any?>()
        skipWhitespace()
        if (pos < input.length && input[pos] == '}') {
            pos++
            return result
        }
        while (pos < input.length) {
            skipWhitespace()
            val key = parseString()
            skipWhitespace()
            if (pos >= input.length || input[pos] != ':') throw IllegalArgumentException("Expected ':' in JSON")
            pos++
            val value = parseValue()
            result[key] = value
            skipWhitespace()
            if (pos < input.length && input[pos] == ',') {
                pos++
            } else if (pos < input.length && input[pos] == '}') {
                pos++
                return result
            } else {
                throw IllegalArgumentException("Malformed JSON object")
            }
        }
        throw IllegalArgumentException("Unterminated JSON object")
    }

    private fun parseArray(): List<Any?> {
        pos++ // '['
        val list = mutableListOf<Any?>()
        skipWhitespace()
        if (pos < input.length && input[pos] == ']') {
            pos++
            return list
        }
        while (pos < input.length) {
            list += parseValue()
            skipWhitespace()
            if (pos < input.length && input[pos] == ',') {
                pos++
            } else if (pos < input.length && input[pos] == ']') {
                pos++
                return list
            } else {
                throw IllegalArgumentException("Malformed JSON array")
            }
        }
        throw IllegalArgumentException("Unterminated JSON array")
    }

    private fun parseString(): String {
        if (pos >= input.length || input[pos] != '"') throw IllegalArgumentException("Expected string in JSON")
        pos++
        val sb = StringBuilder()
        while (pos < input.length) {
            val ch = input[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= input.length) throw IllegalArgumentException("Unterminated escape in JSON")
                    when (val esc = input[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'u' -> {
                            val hex = input.substring(pos, (pos + 4).coerceAtMost(input.length))
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(ch)
            }
        }
        throw IllegalArgumentException("Unterminated string in JSON")
    }

    private fun parseNumber(): Number {
        val start = pos
        if (pos < input.length && input[pos] == '-') pos++
        while (pos < input.length &&
            (input[pos].isDigit() || input[pos] == '.' || input[pos] == 'e' || input[pos] == 'E' || input[pos] == '+' || input[pos] == '-')
        ) {
            if ((input[pos] == '+' || input[pos] == '-') && pos > start && input[pos - 1] != 'e' && input[pos - 1] != 'E') {
                break
            }
            pos++
        }
        val token = input.substring(start, pos)
        return token.toLongOrNull() ?: token.toDoubleOrNull()
            ?: throw IllegalArgumentException("Invalid JSON number: $token")
    }

    private fun <T> expectLiteral(
        literal: String,
        value: T,
    ): T {
        if (!input.startsWith(literal, pos)) {
            throw IllegalArgumentException("Unexpected JSON token at $pos")
        }
        pos += literal.length
        return value
    }

    private fun skipWhitespace() {
        while (pos < input.length && input[pos].isWhitespace()) pos++
    }
}
