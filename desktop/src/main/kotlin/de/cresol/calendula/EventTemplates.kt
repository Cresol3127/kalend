package de.cresol.calendula

import de.cresol.calendula.core.domain.EventAvailability
import de.cresol.calendula.core.domain.EventGuest
import de.cresol.calendula.core.domain.EventVisibility
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** The parts of an event a template can carry, in the order the chooser lists them. */
internal enum class TemplateField {
    TITLE,
    CALENDAR,
    TIME,
    DURATION,
    LOCATION,
    DESCRIPTION,
    REMINDERS,
    RECURRENCE,
    AVAILABILITY,
    VISIBILITY,
    COLOR,
    GUESTS,
}

internal data class TemplateCalendarRef(
    val id: String,
    val name: String,
)

/** A named set of event fields that the editor can apply to an event. */
internal data class EventTemplate(
    val id: String,
    val name: String,
    val fields: Set<TemplateField>,
    val title: String = "",
    val calendar: TemplateCalendarRef? = null,
    val allDay: Boolean = false,
    /** Time of day for a timed event; all-day templates ignore it. */
    val startTime: LocalTime = LocalTime.of(9, 0),
    /** Length in minutes; an all-day event counts whole days of 1,440 minutes. */
    val durationMinutes: Int = 60,
    val location: String = "",
    val description: String = "",
    val reminders: List<Int> = emptyList(),
    val recurrenceRule: String? = null,
    val availability: EventAvailability? = null,
    val visibility: EventVisibility? = null,
    val colorArgb: Int? = null,
    val guests: List<EventGuest> = emptyList(),
    /** Pinned to the + menu, which then lists the pinned templates instead of recent ones. */
    val pinned: Boolean = false,
)

/** How many templates the + menu lists itself; the rest stay in Settings. */
internal const val MAX_MENU_TEMPLATES = 3

private const val MINUTES_PER_DAY = 24 * 60

/**
 * The fields of this draft worth carrying when it is saved as a template:
 * the ones holding something, with time and length left for the user to set.
 */
internal fun EventEditorDraft.suggestedTemplateFields(): Set<TemplateField> =
    buildSet {
        if (title.isNotBlank()) add(TemplateField.TITLE)
        add(TemplateField.CALENDAR)
        if (location.isNotBlank()) add(TemplateField.LOCATION)
        if (description.isNotBlank()) add(TemplateField.DESCRIPTION)
        if (reminderMinutes.isNotEmpty()) add(TemplateField.REMINDERS)
        if (!recurrenceRule.isNullOrBlank()) add(TemplateField.RECURRENCE)
        if (availability != null) add(TemplateField.AVAILABILITY)
        if (visibility != null) add(TemplateField.VISIBILITY)
        if (colorArgb != null) add(TemplateField.COLOR)
        if (guests.isNotEmpty()) add(TemplateField.GUESTS)
    }

/** This draft as a template named [name]; [calendars] resolves the selected calendar. */
internal fun EventEditorDraft.toTemplate(
    id: String,
    name: String,
    fields: Set<TemplateField>,
    calendars: List<CalendarItem>,
): EventTemplate {
    val duration =
        if (isAllDay) {
            val start = runCatching { LocalDate.parse(startDate.trim()) }.getOrNull()
            val end = runCatching { LocalDate.parse(endDate.trim()) }.getOrNull()
            val days =
                if (start != null && end != null && !end.isBefore(start)) {
                    ChronoUnit.DAYS.between(start, end).toInt() + 1
                } else {
                    1
                }
            days.coerceAtLeast(1) * MINUTES_PER_DAY
        } else {
            val start = runCatching { LocalDateTime.parse("${startDate.trim()}T${startTime.trim()}") }.getOrNull()
            val end = runCatching { LocalDateTime.parse("${endDate.trim()}T${endTime.trim()}") }.getOrNull()
            if (start != null && end != null && end.isAfter(start)) {
                Duration
                    .between(start, end)
                    .toMinutes()
                    .toInt()
                    .coerceAtLeast(1)
            } else {
                60
            }
        }
    val withDays =
        if (isAllDay && TemplateField.DURATION in fields) {
            fields + TemplateField.TIME
        } else {
            fields
        }
    val calendar = calendars.firstOrNull { it.id == calendarId }
    val kept = if (calendar == null) withDays - TemplateField.CALENDAR else withDays
    return EventTemplate(
        id = id,
        name = name,
        fields = kept,
        title = title,
        calendar = calendar?.let { TemplateCalendarRef(it.id, it.name) },
        allDay = isAllDay,
        startTime =
            runCatching { LocalTime.parse(startTime.trim()) }.getOrElse { LocalTime.of(9, 0) },
        durationMinutes = duration,
        location = location,
        description = description,
        reminders = reminderMinutes,
        recurrenceRule = recurrenceRule,
        availability = availability,
        visibility = visibility,
        colorArgb = colorArgb,
        guests = guests,
    ).normalized()
}

/** The template with every field it does not carry reset, so equal templates compare equal. */
internal fun EventTemplate.normalized(): EventTemplate {
    val defaults = EventTemplate(id = id, name = name.trim(), fields = fields, pinned = pinned)

    fun has(field: TemplateField) = field in fields
    return defaults.copy(
        title = if (has(TemplateField.TITLE)) title else defaults.title,
        calendar = if (has(TemplateField.CALENDAR)) calendar else defaults.calendar,
        allDay = if (has(TemplateField.TIME)) allDay else defaults.allDay,
        startTime =
            if (has(TemplateField.TIME) && !allDay) startTime else defaults.startTime,
        durationMinutes =
            if (has(TemplateField.DURATION)) durationMinutes.coerceAtLeast(0) else defaults.durationMinutes,
        location = if (has(TemplateField.LOCATION)) location else defaults.location,
        description = if (has(TemplateField.DESCRIPTION)) description else defaults.description,
        reminders =
            if (has(TemplateField.REMINDERS)) {
                reminders.filter { it >= 0 }.distinct().sorted()
            } else {
                defaults.reminders
            },
        recurrenceRule =
            if (has(TemplateField.RECURRENCE)) {
                recurrenceRule?.trim()?.takeIf(String::isNotEmpty)
            } else {
                defaults.recurrenceRule
            },
        availability = if (has(TemplateField.AVAILABILITY)) availability else defaults.availability,
        visibility = if (has(TemplateField.VISIBILITY)) visibility else defaults.visibility,
        colorArgb = if (has(TemplateField.COLOR)) colorArgb else defaults.colorArgb,
        guests =
            if (has(TemplateField.GUESTS)) {
                guests
                    .mapNotNull { guest ->
                        val email = guest.email.trim().takeIf(String::isNotEmpty) ?: return@mapNotNull null
                        guest.copy(
                            email = email,
                            name = guest.name?.trim()?.takeIf(String::isNotEmpty),
                            status = guest.status?.trim()?.takeIf(String::isNotEmpty),
                            role = guest.role?.trim()?.takeIf(String::isNotEmpty),
                        )
                    }.distinctBy { it.email.lowercase() }
            } else {
                defaults.guests
            },
    )
}

/**
 * This draft with [template]'s fields written over it; every other field stays.
 * [locked] fields are left alone. A calendar change clears the draft's colour
 * unless the template sets one.
 */
internal fun EventEditorDraft.withTemplate(
    template: EventTemplate,
    calendars: List<CalendarItem>,
    locked: Set<TemplateField> = emptySet(),
): EventEditorDraft {
    val fields = template.fields - locked
    var updated = this
    if (TemplateField.TITLE in fields) {
        updated = updated.copy(title = template.title)
    }
    if (TemplateField.CALENDAR in fields) {
        val target = template.calendar?.id?.takeIf { id -> calendars.any { it.id == id } }
        if (target != null && target != updated.calendarId) {
            updated = updated.copy(calendarId = target, colorArgb = null)
        }
    }
    if (TemplateField.TIME in fields) {
        updated =
            if (template.allDay) {
                updated.copy(isAllDay = true)
            } else {
                val startDateValue =
                    runCatching { LocalDate.parse(updated.startDate.trim()) }.getOrNull()
                val endDateValue =
                    runCatching { LocalDate.parse(updated.endDate.trim()) }.getOrNull()
                val startTimeValue =
                    runCatching { LocalTime.parse(updated.startTime.trim()) }.getOrNull()
                val endTimeValue =
                    runCatching { LocalTime.parse(updated.endTime.trim()) }.getOrNull()
                val existingDuration =
                    if (
                        startDateValue != null &&
                        endDateValue != null &&
                        startTimeValue != null &&
                        endTimeValue != null
                    ) {
                        Duration
                            .between(
                                LocalDateTime.of(startDateValue, startTimeValue),
                                LocalDateTime.of(endDateValue, endTimeValue),
                            ).takeIf { !it.isNegative && !it.isZero }
                    } else {
                        null
                    } ?: Duration.ofMinutes(updated.let { draftDurationFallback(it) }.toLong())
                if (startDateValue == null) {
                    updated.copy(isAllDay = false, startTime = template.startTime.toString())
                } else {
                    val newStart = LocalDateTime.of(startDateValue, template.startTime)
                    val newEnd = newStart.plus(existingDuration)
                    updated.copy(
                        isAllDay = false,
                        startTime = template.startTime.toString(),
                        endDate = newEnd.toLocalDate().toString(),
                        endTime = newEnd.toLocalTime().toString(),
                    )
                }
            }
    }
    if (TemplateField.DURATION in fields) {
        updated =
            if (updated.isAllDay) {
                val start = runCatching { LocalDate.parse(updated.startDate.trim()) }.getOrNull()
                if (start == null) {
                    updated
                } else {
                    val days = (template.durationMinutes / MINUTES_PER_DAY).coerceAtLeast(1)
                    updated.copy(endDate = start.plusDays((days - 1).toLong()).toString())
                }
            } else {
                val startDateValue =
                    runCatching { LocalDate.parse(updated.startDate.trim()) }.getOrNull()
                val startTimeValue =
                    runCatching { LocalTime.parse(updated.startTime.trim()) }.getOrNull()
                if (startDateValue == null || startTimeValue == null) {
                    updated
                } else {
                    val end =
                        LocalDateTime
                            .of(startDateValue, startTimeValue)
                            .plusMinutes(template.durationMinutes.coerceAtLeast(0).toLong())
                    updated.copy(
                        endDate = end.toLocalDate().toString(),
                        endTime = end.toLocalTime().toString(),
                    )
                }
            }
    }
    if (TemplateField.LOCATION in fields) updated = updated.copy(location = template.location)
    if (TemplateField.DESCRIPTION in fields) updated = updated.copy(description = template.description)
    if (TemplateField.REMINDERS in fields) updated = updated.copy(reminderMinutes = template.reminders)
    if (TemplateField.RECURRENCE in fields) updated = updated.copy(recurrenceRule = template.recurrenceRule)
    if (TemplateField.AVAILABILITY in fields) updated = updated.copy(availability = template.availability)
    if (TemplateField.VISIBILITY in fields) updated = updated.copy(visibility = template.visibility)
    if (TemplateField.COLOR in fields) updated = updated.copy(colorArgb = template.colorArgb)
    if (TemplateField.GUESTS in fields) updated = updated.copy(guests = template.guests)
    return updated
}

private fun draftDurationFallback(draft: EventEditorDraft): Int {
    val startDate = runCatching { LocalDate.parse(draft.startDate.trim()) }.getOrNull() ?: return 60
    val endDate = runCatching { LocalDate.parse(draft.endDate.trim()) }.getOrNull() ?: return 60
    val startTime = runCatching { LocalTime.parse(draft.startTime.trim()) }.getOrNull() ?: return 60
    val endTime = runCatching { LocalTime.parse(draft.endTime.trim()) }.getOrNull() ?: return 60
    val minutes =
        Duration
            .between(LocalDateTime.of(startDate, startTime), LocalDateTime.of(endDate, endTime))
            .toMinutes()
    return if (minutes > 0) minutes.toInt() else 60
}

/** These templates with [template] replacing the one with its id, or appended when new. */
internal fun List<EventTemplate>.withTemplate(template: EventTemplate): List<EventTemplate> =
    if (any { it.id == template.id }) {
        map { if (it.id == template.id) template.normalized() else it }
    } else {
        this + template.normalized()
    }

/** These templates with [recentIds] (most recent first) ahead of the rest, which keep their order. */
internal fun List<EventTemplate>.byRecentUse(recentIds: List<String>): List<EventTemplate> {
    val byId = associateBy { it.id }
    val recent = recentIds.distinct().mapNotNull { byId[it] }
    val recentSet = recent.toSet()
    return recent + filterNot { it in recentSet }
}

/**
 * The templates a menu lists, top to bottom: the pinned ones in the user's
 * order, or while none are pinned the most recently used ones, with the
 * latest nearest the button.
 */
internal fun List<EventTemplate>.forMenu(recentIds: List<String>): List<EventTemplate> {
    val pinned = filter { it.pinned }.take(MAX_MENU_TEMPLATES)
    return pinned.ifEmpty { byRecentUse(recentIds).take(MAX_MENU_TEMPLATES).asReversed() }
}

/** These templates with [id] pinned or unpinned; pinning past [MAX_MENU_TEMPLATES] does nothing. */
internal fun List<EventTemplate>.withPinned(
    id: String,
    pinned: Boolean,
): List<EventTemplate> {
    if (pinned && count { it.pinned && it.id != id } >= MAX_MENU_TEMPLATES) return this
    return map { if (it.id == id) it.copy(pinned = pinned) else it }
}

/** The template already named [name], ignoring case and surrounding blanks. */
internal fun List<EventTemplate>.named(name: String): EventTemplate? = firstOrNull { it.name.trim().equals(name.trim(), ignoreCase = true) }

/** Adds [id] to the front of the recent list, keeping existing order otherwise. */
internal fun List<String>.withRecentTemplate(id: String): List<String> = (listOf(id) + filterNot { it == id }).take(12)

/** [templates] as stored; null when there are none. */
internal fun encodeEventTemplates(templates: List<EventTemplate>): String? {
    if (templates.isEmpty()) return null
    return templates.joinToString(prefix = "[", postfix = "]", separator = ",") { it.toJson() }
}

/** The stored templates; an unreadable value reads as none, an unreadable entry is skipped. */
internal fun decodeEventTemplates(stored: String?): List<EventTemplate> {
    if (stored.isNullOrBlank()) return emptyList()
    val array = JsonReader(stored).parse() as? JsonArray ?: return emptyList()
    return array.values.mapNotNull { entry -> (entry as? JsonObject)?.toTemplate() }.distinctBy { it.id }
}

private fun EventTemplate.toJson(): String =
    buildString {
        append('{')
        appendJsonField("id", id)
        comma()
        appendJsonField("name", name)
        if (pinned) {
            comma()
            append("\"pinned\":true")
        }
        for (field in TemplateField.entries) {
            if (field !in fields) continue
            when (field) {
                TemplateField.TITLE -> putString("title", title)
                TemplateField.CALENDAR ->
                    calendar?.let { ref ->
                        comma()
                        append("\"calendar\":{\"id\":")
                        appendJsonString(ref.id)
                        append(",\"name\":")
                        appendJsonString(ref.name)
                        append('}')
                    }
                TemplateField.TIME -> {
                    putBoolean("all_day", allDay)
                    if (!allDay) putInt("start_minutes", startTime.hour * 60 + startTime.minute)
                }
                TemplateField.DURATION -> putInt("duration_minutes", durationMinutes)
                TemplateField.LOCATION -> putString("location", location)
                TemplateField.DESCRIPTION -> putString("description", description)
                TemplateField.REMINDERS ->
                    putRaw(
                        "reminders",
                        reminders.joinToString(prefix = "[", postfix = "]", separator = ",") { it.toString() },
                    )
                TemplateField.RECURRENCE -> recurrenceRule?.let { putString("rrule", it) }
                TemplateField.AVAILABILITY ->
                    availability?.let { putString("availability", it.name) }
                TemplateField.VISIBILITY -> visibility?.let { putString("visibility", it.name) }
                TemplateField.COLOR -> colorArgb?.let { putInt("color", it) }
                TemplateField.GUESTS -> {
                    comma()
                    append("\"guests\":[")
                    guests.forEachIndexed { index, guest ->
                        if (index > 0) append(',')
                        append('{')
                        append("\"email\":")
                        appendJsonString(guest.email)
                        guest.name?.let {
                            append(",\"name\":")
                            appendJsonString(it)
                        }
                        guest.status?.let {
                            append(",\"status\":")
                            appendJsonString(it)
                        }
                        guest.role?.let {
                            append(",\"role\":")
                            appendJsonString(it)
                        }
                        append('}')
                    }
                    append(']')
                }
            }
        }
        append('}')
    }

private fun StringBuilder.comma() {
    if (lastOrNull() != '{') append(',')
}

private fun StringBuilder.putString(
    key: String,
    value: String,
) {
    comma()
    appendJsonString(key)
    append(':')
    appendJsonString(value)
}

private fun StringBuilder.putBoolean(
    key: String,
    value: Boolean,
) {
    comma()
    appendJsonString(key)
    append(':')
    append(if (value) "true" else "false")
}

private fun StringBuilder.putInt(
    key: String,
    value: Int,
) {
    comma()
    appendJsonString(key)
    append(':')
    append(value)
}

private fun StringBuilder.putRaw(
    key: String,
    raw: String,
) {
    comma()
    appendJsonString(key)
    append(':')
    append(raw)
}

private fun StringBuilder.appendJsonField(
    key: String,
    value: String,
) {
    appendJsonString(key)
    append(':')
    appendJsonString(value)
}

private fun StringBuilder.appendJsonString(value: String) {
    append('"')
    for (character in value) {
        when (character) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            '\b' -> append("\\b")
            '\u000C' -> append("\\f")
            else ->
                if (character.code < 0x20) {
                    append("\\u")
                    append(character.code.toString(16).padStart(4, '0'))
                } else {
                    append(character)
                }
        }
    }
    append('"')
}

private sealed interface JsonValue

private data class JsonObject(
    val values: Map<String, JsonValue>,
) : JsonValue {
    operator fun get(key: String): JsonValue? = values[key]
}

private data class JsonArray(
    val values: List<JsonValue>,
) : JsonValue

private data class JsonString(
    val value: String,
) : JsonValue

private data class JsonNumber(
    val value: Long,
) : JsonValue

private data class JsonBoolean(
    val value: Boolean,
) : JsonValue

private data object JsonNull : JsonValue

private fun JsonValue?.asString(): String? = (this as? JsonString)?.value

private fun JsonValue?.asLong(): Long? =
    when (this) {
        is JsonNumber -> value
        is JsonString -> value.trim().toLongOrNull()
        else -> null
    }

private fun JsonValue?.asBoolean(): Boolean? = (this as? JsonBoolean)?.value

private fun JsonValue?.asArray(): List<JsonValue>? = (this as? JsonArray)?.values

private fun JsonObject.toTemplate(): EventTemplate? {
    val id = this["id"].asString()?.takeIf(String::isNotBlank) ?: return null
    val name = this["name"].asString()?.takeIf(String::isNotBlank) ?: return null
    val fields = mutableSetOf<TemplateField>()
    val title: String
    if (hasKey("title")) {
        fields += TemplateField.TITLE
        title = this["title"].asString().orEmpty()
    } else {
        title = ""
    }
    val calendar: TemplateCalendarRef?
    if (hasKey("calendar")) {
        fields += TemplateField.CALENDAR
        calendar =
            when (val value = this["calendar"]) {
                is JsonObject -> {
                    val calendarId = value["id"].asString()?.takeIf(String::isNotBlank)
                    val calendarName = value["name"].asString()?.takeIf(String::isNotBlank)
                    if (calendarId != null) {
                        TemplateCalendarRef(calendarId, calendarName ?: calendarId)
                    } else {
                        null
                    }
                }
                is JsonString ->
                    value.value.takeIf(String::isNotBlank)?.let { TemplateCalendarRef(it, it) }
                else -> null
            }
        if (calendar == null) fields -= TemplateField.CALENDAR
    } else {
        calendar = null
    }
    val allDay: Boolean
    val startTime: LocalTime
    if (hasKey("all_day") || hasKey("start_minutes")) {
        fields += TemplateField.TIME
        allDay = this["all_day"].asBoolean() ?: false
        val minutes = this["start_minutes"].asLong()?.toInt()?.coerceIn(0, MINUTES_PER_DAY - 1)
        startTime =
            if (allDay || minutes == null) {
                LocalTime.of(9, 0)
            } else {
                LocalTime.of(minutes / 60, minutes % 60)
            }
    } else {
        allDay = false
        startTime = LocalTime.of(9, 0)
    }
    val durationMinutes: Int
    if (hasKey("duration_minutes")) {
        fields += TemplateField.DURATION
        durationMinutes = this["duration_minutes"].asLong()?.toInt()?.coerceAtLeast(0) ?: 60
    } else {
        durationMinutes = 60
    }
    val location: String
    if (hasKey("location")) {
        fields += TemplateField.LOCATION
        location = this["location"].asString().orEmpty()
    } else {
        location = ""
    }
    val description: String
    if (hasKey("description")) {
        fields += TemplateField.DESCRIPTION
        description = this["description"].asString().orEmpty()
    } else {
        description = ""
    }
    val reminders: List<Int>
    if (hasKey("reminders")) {
        fields += TemplateField.REMINDERS
        reminders =
            this["reminders"]
                .asArray()
                .orEmpty()
                .mapNotNull { it.asLong()?.toInt()?.takeIf { minutes -> minutes >= 0 } }
    } else {
        reminders = emptyList()
    }
    val recurrenceRule: String?
    if (hasKey("rrule")) {
        fields += TemplateField.RECURRENCE
        recurrenceRule = this["rrule"].asString()?.trim()?.takeIf(String::isNotEmpty)
        if (recurrenceRule == null) fields -= TemplateField.RECURRENCE
    } else {
        recurrenceRule = null
    }
    val availability: EventAvailability?
    if (hasKey("availability")) {
        fields += TemplateField.AVAILABILITY
        availability =
            this["availability"].asString()?.let { raw ->
                EventAvailability.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
            }
        if (availability == null) fields -= TemplateField.AVAILABILITY
    } else {
        availability = null
    }
    val visibility: EventVisibility?
    if (hasKey("visibility")) {
        fields += TemplateField.VISIBILITY
        visibility =
            this["visibility"].asString()?.let { raw ->
                EventVisibility.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
            }
        if (visibility == null) fields -= TemplateField.VISIBILITY
    } else {
        visibility = null
    }
    val colorArgb: Int?
    if (hasKey("color")) {
        fields += TemplateField.COLOR
        colorArgb = this["color"].asLong()?.toInt()
        if (colorArgb == null) fields -= TemplateField.COLOR
    } else {
        colorArgb = null
    }
    val guests: List<EventGuest>
    if (hasKey("guests")) {
        fields += TemplateField.GUESTS
        guests =
            this["guests"]
                .asArray()
                .orEmpty()
                .mapNotNull { value ->
                    val guest = value as? JsonObject ?: return@mapNotNull null
                    val email = guest["email"].asString()?.trim()?.takeIf(String::isNotEmpty) ?: return@mapNotNull null
                    EventGuest(
                        email = email,
                        name = guest["name"].asString()?.trim()?.takeIf(String::isNotEmpty),
                        status = guest["status"].asString()?.trim()?.takeIf(String::isNotEmpty),
                        role = guest["role"].asString()?.trim()?.takeIf(String::isNotEmpty),
                    )
                }
    } else {
        guests = emptyList()
    }
    if (fields.isEmpty()) return null
    return EventTemplate(
        id = id,
        name = name,
        fields = fields,
        title = title,
        calendar = calendar,
        allDay = allDay,
        startTime = startTime,
        durationMinutes = durationMinutes,
        location = location,
        description = description,
        reminders = reminders,
        recurrenceRule = recurrenceRule,
        availability = availability,
        visibility = visibility,
        colorArgb = colorArgb,
        guests = guests,
        pinned = this["pinned"].asBoolean() ?: false,
    ).normalized()
}

private fun JsonObject.hasKey(key: String): Boolean = values.containsKey(key)

private class JsonReader(
    private val source: String,
) {
    private var index = 0

    fun parse(): JsonValue? {
        index = 0
        return try {
            skipWhitespace()
            val value = readValue()
            skipWhitespace()
            if (index == source.length) value else null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun readValue(): JsonValue {
        skipWhitespace()
        require(index < source.length) { "Unexpected end of JSON." }
        return when (val character = source[index]) {
            '{' -> readObject()
            '[' -> readArray()
            '"' -> JsonString(readString())
            't' -> {
                expect("true")
                JsonBoolean(true)
            }
            'f' -> {
                expect("false")
                JsonBoolean(false)
            }
            'n' -> {
                expect("null")
                JsonNull
            }
            '-', in '0'..'9' -> readNumber()
            else -> throw IllegalArgumentException("Unexpected character $character.")
        }
    }

    private fun readObject(): JsonObject {
        require(source[index++] == '{')
        skipWhitespace()
        val values = linkedMapOf<String, JsonValue>()
        if (peek() == '}') {
            index++
            return JsonObject(values)
        }
        while (true) {
            skipWhitespace()
            require(source[index] == '"') { "Expected object key." }
            val key = readString()
            skipWhitespace()
            require(source[index] == ':') { "Expected colon." }
            index++
            values[key] = readValue()
            skipWhitespace()
            when (source.getOrNull(index)) {
                ',' -> index++
                '}' -> {
                    index++
                    return JsonObject(values)
                }
                else -> throw IllegalArgumentException("Expected comma or closing brace.")
            }
        }
    }

    private fun readArray(): JsonArray {
        require(source[index++] == '[')
        skipWhitespace()
        val values = mutableListOf<JsonValue>()
        if (peek() == ']') {
            index++
            return JsonArray(values)
        }
        while (true) {
            values += readValue()
            skipWhitespace()
            when (source.getOrNull(index)) {
                ',' -> index++
                ']' -> {
                    index++
                    return JsonArray(values)
                }
                else -> throw IllegalArgumentException("Expected comma or closing bracket.")
            }
        }
    }

    private fun readString(): String {
        require(source[index++] == '"')
        val result = StringBuilder()
        while (index < source.length) {
            val character = source[index++]
            when (character) {
                '"' -> return result.toString()
                '\\' -> {
                    require(index < source.length) { "Incomplete escape." }
                    when (val escaped = source[index++]) {
                        '"' -> result.append('"')
                        '\\' -> result.append('\\')
                        '/' -> result.append('/')
                        'b' -> result.append('\b')
                        'f' -> result.append('\u000C')
                        'n' -> result.append('\n')
                        'r' -> result.append('\r')
                        't' -> result.append('\t')
                        'u' -> {
                            require(index + 4 <= source.length) { "Incomplete unicode escape." }
                            val code = source.substring(index, index + 4).toIntOrNull(16)
                            require(code != null) { "Invalid unicode escape." }
                            result.append(code.toChar())
                            index += 4
                        }
                        else -> throw IllegalArgumentException("Invalid escape $escaped.")
                    }
                }
                else -> result.append(character)
            }
        }
        throw IllegalArgumentException("Unterminated string.")
    }

    private fun readNumber(): JsonNumber {
        val start = index
        if (peek() == '-') index++
        while (source.getOrNull(index)?.isDigit() == true) index++
        if (peek() == '.') {
            index++
            while (source.getOrNull(index)?.isDigit() == true) index++
        }
        if (peek() == 'e' || peek() == 'E') {
            index++
            if (peek() == '+' || peek() == '-') index++
            while (source.getOrNull(index)?.isDigit() == true) index++
        }
        val raw = source.substring(start, index)
        val number =
            raw.toLongOrNull()
                ?: raw.toDoubleOrNull()?.let { value ->
                    if (value.isFinite()) value.toLong() else null
                }
                ?: throw IllegalArgumentException("Invalid number.")
        return JsonNumber(number)
    }

    private fun expect(token: String) {
        require(source.startsWith(token, index)) { "Expected $token." }
        index += token.length
    }

    private fun peek(): Char? = source.getOrNull(index)

    private fun skipWhitespace() {
        while (source.getOrNull(index)?.isWhitespace() == true) index++
    }
}
