package de.cresol.calendula.core.ical

import biweekly.Biweekly
import biweekly.ICalendar
import biweekly.component.VEvent
import biweekly.property.DateEnd
import biweekly.property.DateStart
import biweekly.property.DurationProperty
import biweekly.property.ExceptionDates
import biweekly.property.RawProperty
import biweekly.property.RecurrenceId
import biweekly.property.RecurrenceRule
import biweekly.util.DateTimeComponents
import biweekly.util.ICalDate
import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventDateTime
import de.cresol.calendula.core.domain.EventSchedule
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Date
import java.util.TimeZone
import biweekly.util.Duration as ICalendarDuration

/**
 * Reads and writes RFC 5545 calendar resources.
 *
 * The domain model intentionally rejects date-times whose TZID cannot be
 * represented by the JVM's IANA timezone database. Silently interpreting a
 * custom VTIMEZONE using the machine's timezone would shift the event.
 */
class IcalendarCodec {
    fun decode(
        calendarData: String,
        calendarId: String,
        etag: String? = null,
    ): List<CalendarEvent> {
        require(calendarData.toByteArray(Charsets.UTF_8).size <= MAX_RESOURCE_BYTES) {
            "iCalendar resource exceeds the supported size limit."
        }
        require(calendarId.isNotBlank()) { "Calendar ID must not be blank." }

        val calendars =
            try {
                Biweekly.parse(calendarData).all()
            } catch (exception: RuntimeException) {
                throw IcalendarFormatException("Could not parse iCalendar resource.", exception)
            }
        if (calendars.isEmpty()) {
            throw IcalendarFormatException("Resource does not contain a VCALENDAR.")
        }

        return calendars.flatMap { calendar ->
            calendar.events.map { component -> component.toDomain(calendar, calendarId, etag) }
        }
    }

    fun encode(event: CalendarEvent): String {
        val calendar = ICalendar()
        val component = VEvent()
        component.setUid(event.uid)
        component.setSummary(event.title)
        component.setDescription(event.description.takeIf(String::isNotEmpty))
        component.setLocation(event.location.takeIf(String::isNotEmpty))
        component.setSequence(event.sequence)

        when (val schedule = event.schedule) {
            is EventSchedule.AllDay -> {
                component.dateStart = DateStart(schedule.startDate.toICalDate())
                component.dateEnd = DateEnd(schedule.endDateExclusive.toICalDate())
            }

            is EventSchedule.Floating -> {
                val start = schedule.start.toICalDate()
                val end = schedule.end.toICalDate()
                component.dateStart = DateStart(start)
                component.dateEnd = DateEnd(end)
                calendar.timezoneInfo.setFloating(component.dateStart, true)
                calendar.timezoneInfo.setFloating(component.dateEnd, true)
            }

            is EventSchedule.Timed -> {
                val start = schedule.start.toDate()
                val end = schedule.end.toDate()
                component.setDateStart(start)
                component.setDateEnd(end)
                setTimezone(calendar, component.dateStart, schedule.start.zone)
                setTimezone(calendar, component.dateEnd, schedule.end.zone)
            }
        }

        event.recurrenceRule?.let { rawRule ->
            val rule = rawRule.removePrefix("RRULE:").trim()
            require(rule.isNotEmpty() && '\r' !in rule && '\n' !in rule) {
                "Recurrence rule must be a single non-empty RFC 5545 value."
            }
            component.addProperty(RawProperty("RRULE", rule))
        }

        event.recurrenceId?.let { recurrenceId ->
            val property = RecurrenceId(recurrenceId.toICalDate())
            component.recurrenceId = property
            configureTimezone(calendar, property, recurrenceId)
        }

        event.exceptionDates.forEach { exceptionDate ->
            val property = ExceptionDates()
            property.values.add(exceptionDate.toICalDate())
            component.addExceptionDates(property)
            configureTimezone(calendar, property, exceptionDate)
        }

        calendar.addEvent(component)
        return calendar.write()
    }

    /**
     * Updates the supported fields of one VEVENT while retaining the parsed
     * calendar resource and all properties/components not modeled by the UI
     * (for example VALARM, attendees, and vendor extensions).
     */
    fun updateResource(
        calendarData: String,
        event: CalendarEvent,
    ): String {
        val calendars = parseCalendars(calendarData)
        require(calendars.size == 1) {
            "A CalDAV object must contain exactly one VCALENDAR."
        }
        val calendar = calendars.single()
        val matches =
            calendar.events.filter { component ->
                component.uid?.value == event.uid &&
                    component.toDomain(calendar, event.calendarId, event.etag).recurrenceId == event.recurrenceId
            }
        require(matches.size == 1) {
            "Expected exactly one VEVENT matching UID and RECURRENCE-ID."
        }
        val component = matches.single()

        component.dateStart?.let { removeTimezone(calendar, it) }
        component.dateEnd?.let { removeTimezone(calendar, it) }
        component.removeProperties(DurationProperty::class.java)

        when (val schedule = event.schedule) {
            is EventSchedule.AllDay -> {
                component.dateStart = DateStart(schedule.startDate.toICalDate())
                component.dateEnd = DateEnd(schedule.endDateExclusive.toICalDate())
            }

            is EventSchedule.Floating -> {
                val start = DateStart(schedule.start.toICalDate())
                val end = DateEnd(schedule.end.toICalDate())
                component.dateStart = start
                component.dateEnd = end
                calendar.timezoneInfo.setFloating(start, true)
                calendar.timezoneInfo.setFloating(end, true)
            }

            is EventSchedule.Timed -> {
                val start = DateStart(schedule.start.toDate())
                val end = DateEnd(schedule.end.toDate())
                component.dateStart = start
                component.dateEnd = end
                setTimezone(calendar, start, schedule.start.zone)
                setTimezone(calendar, end, schedule.end.zone)
            }
        }

        component.setSummary(event.title)
        component.setDescription(event.description.takeIf(String::isNotEmpty))
        component.setLocation(event.location.takeIf(String::isNotEmpty))
        component.setSequence(event.sequence)

        component.removeProperties(RecurrenceRule::class.java)
        event.recurrenceRule?.let { rule ->
            component.recurrenceRule = parseRecurrenceRule(rule)
        }

        component.exceptionDates.forEach { removeTimezone(calendar, it) }
        component.removeProperties(ExceptionDates::class.java)
        event.exceptionDates.forEach { exceptionDate ->
            val property = ExceptionDates()
            property.values.add(exceptionDate.toICalDate())
            component.addExceptionDates(property)
            configureTimezone(calendar, property, exceptionDate)
        }

        return calendar.write()
    }

    private fun VEvent.toDomain(
        calendar: ICalendar,
        calendarId: String,
        etag: String?,
    ): CalendarEvent {
        val startProperty =
            dateStart ?: throw IcalendarFormatException("VEVENT is missing DTSTART.")
        val start = startProperty.value.toDomainDateTime(calendar, startProperty)
        val end =
            dateEnd?.value?.toDomainDateTime(calendar, dateEnd)
                ?: duration?.value?.let { start.plus(it) }
                ?: (start as? EventDateTime.Date)?.let { EventDateTime.Date(it.value.plusDays(1)) }
                ?: throw IcalendarFormatException("Timed VEVENT is missing DTEND or DURATION.")

        val schedule =
            when {
                start is EventDateTime.Date && end is EventDateTime.Date ->
                    EventSchedule.AllDay(start.value, end.value)

                start is EventDateTime.Zoned && end is EventDateTime.Zoned ->
                    EventSchedule.Timed(start.value, end.value)

                start is EventDateTime.Floating && end is EventDateTime.Floating ->
                    EventSchedule.Floating(start.value, end.value)

                else ->
                    throw IcalendarFormatException(
                        "DTSTART and DTEND/DURATION use incompatible value types or timezones.",
                    )
            }

        val uid =
            uid?.value?.takeIf(String::isNotBlank)
                ?: throw IcalendarFormatException("VEVENT is missing UID.")
        val title = summary?.value?.takeIf(String::isNotBlank) ?: "Untitled event"
        val exceptionDates =
            exceptionDates.flatMap { property ->
                property.values.map { value -> value.toDomainDateTime(calendar, property) }
            }

        return CalendarEvent(
            uid = uid,
            calendarId = calendarId,
            title = title,
            schedule = schedule,
            description = description?.value.orEmpty(),
            location = location?.value.orEmpty(),
            etag = etag,
            sequence = sequence?.value ?: 0,
            recurrenceRule = recurrenceRule?.toRfc5545Value(),
            recurrenceId =
                recurrenceId?.let { property ->
                    property.value.toDomainDateTime(calendar, property)
                },
            exceptionDates = exceptionDates,
        )
    }

    private fun RecurrenceRule.toRfc5545Value(): String {
        val temporaryCalendar = ICalendar()
        val temporaryEvent = VEvent()
        temporaryEvent.recurrenceRule = this
        temporaryCalendar.addEvent(temporaryEvent)
        return unfold(temporaryCalendar.write())
            .firstOrNull { it.startsWith("RRULE:", ignoreCase = true) }
            ?.substringAfter(':')
            ?: throw IcalendarFormatException("Could not serialize recurrence rule.")
    }

    private fun parseRecurrenceRule(value: String): RecurrenceRule {
        val rule = value.removePrefix("RRULE:").trim()
        require(rule.isNotEmpty() && '\r' !in rule && '\n' !in rule) {
            "Recurrence rule must be a single non-empty RFC 5545 value."
        }
        val sample =
            """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Calendula Desktop//EN
            BEGIN:VEVENT
            UID:rrule-parser
            DTSTART:20261117T090000Z
            DTEND:20261117T100000Z
            RRULE:$rule
            END:VEVENT
            END:VCALENDAR
            """.trimIndent()
        val parsed =
            runCatching {
                parseCalendars(sample)
                    .single()
                    .events
                    .single()
                    .recurrenceRule
            }.getOrNull()
                ?: throw IcalendarFormatException("Invalid RFC 5545 recurrence rule.")
        return parsed
    }

    private fun parseCalendars(calendarData: String): List<ICalendar> {
        require(calendarData.toByteArray(Charsets.UTF_8).size <= MAX_RESOURCE_BYTES) {
            "iCalendar resource exceeds the supported size limit."
        }
        return try {
            Biweekly.parse(calendarData).all()
        } catch (exception: RuntimeException) {
            throw IcalendarFormatException("Could not parse iCalendar resource.", exception)
        }
    }

    private fun EventDateTime.plus(duration: ICalendarDuration): EventDateTime {
        require(!duration.isPrior) { "VEVENT duration must not be negative." }
        val days = (duration.weeks ?: 0).toLong() * 7 + (duration.days ?: 0).toLong()
        val hours = (duration.hours ?: 0).toLong()
        val minutes = (duration.minutes ?: 0).toLong()
        val seconds = (duration.seconds ?: 0).toLong()
        return when (this) {
            is EventDateTime.Date -> {
                require(!duration.hasTime()) { "DATE DTSTART cannot have a time-based DURATION." }
                EventDateTime.Date(value.plusDays(days))
            }

            is EventDateTime.Floating ->
                EventDateTime.Floating(
                    value
                        .plusDays(days)
                        .plusHours(hours)
                        .plusMinutes(minutes)
                        .plusSeconds(seconds),
                )

            is EventDateTime.Zoned ->
                EventDateTime.Zoned(
                    value
                        .plusDays(days)
                        .plusHours(hours)
                        .plusMinutes(minutes)
                        .plusSeconds(seconds),
                )
        }
    }

    private fun ICalDate.toDomainDateTime(
        calendar: ICalendar,
        property: biweekly.property.ICalProperty,
    ): EventDateTime {
        val components =
            rawComponents ?: throw IcalendarFormatException("Date property has no parsed date components.")
        val date = LocalDate.of(components.year, components.month, components.date)
        if (!hasTime()) {
            return EventDateTime.Date(date)
        }
        val localDateTime =
            LocalDateTime.of(
                components.year,
                components.month,
                components.date,
                components.hour,
                components.minute,
                components.second,
            )
        if (components.isUtc) {
            return EventDateTime.Zoned(localDateTime.atZone(ZoneOffset.UTC))
        }

        val timezoneId =
            property.parameters.timezoneId
                ?: calendar.timezoneInfo
                    .getTimezone(property)
                    ?.timeZone
                    ?.id
        if (timezoneId.isNullOrBlank() || calendar.timezoneInfo.isFloating(property)) {
            return EventDateTime.Floating(localDateTime)
        }

        val zone =
            try {
                ZoneId.of(timezoneId)
            } catch (exception: Exception) {
                throw IcalendarFormatException(
                    "TZID '$timezoneId' is not supported by the local timezone database.",
                    exception,
                )
            }
        return EventDateTime.Zoned(ZonedDateTime.ofLocal(localDateTime, zone, null))
    }

    private fun configureTimezone(
        calendar: ICalendar,
        property: biweekly.property.ICalProperty,
        dateTime: EventDateTime,
    ) {
        when (dateTime) {
            is EventDateTime.Date -> Unit
            is EventDateTime.Floating -> calendar.timezoneInfo.setFloating(property, true)
            is EventDateTime.Zoned -> setTimezone(calendar, property, dateTime.value.zone)
        }
    }

    private fun removeTimezone(
        calendar: ICalendar,
        property: biweekly.property.ICalProperty,
    ) {
        calendar.timezoneInfo.setTimezone(property, null)
        calendar.timezoneInfo.setFloating(property, false)
    }

    private fun setTimezone(
        calendar: ICalendar,
        property: biweekly.property.ICalProperty,
        zone: ZoneId,
    ) {
        if (zone == ZoneOffset.UTC) {
            return
        }
        val timezone = TimeZone.getTimeZone(zone)
        require(timezone.id != "GMT" || zone.id == "GMT") {
            "Timezone '${zone.id}' is not supported for iCalendar serialization."
        }
        calendar.timezoneInfo.setTimezone(property, biweekly.io.TimezoneAssignment(timezone, zone.id))
    }

    private fun EventDateTime.toICalDate(): ICalDate =
        when (this) {
            is EventDateTime.Date -> value.toICalDate()
            is EventDateTime.Floating -> value.toICalDate()
            is EventDateTime.Zoned -> ICalDate(Date.from(value.toInstant()))
        }

    private fun LocalDate.toICalDate(): ICalDate = ICalDate(DateTimeComponents(year, monthValue, dayOfMonth), false)

    private fun LocalDateTime.toICalDate(): ICalDate =
        ICalDate(
            DateTimeComponents(
                year,
                monthValue,
                dayOfMonth,
                hour,
                minute,
                second,
                false,
            ),
            true,
        )

    private fun ZonedDateTime.toDate(): Date = Date.from(toInstant())

    private fun unfold(icalendar: String): List<String> {
        val lines = mutableListOf<String>()
        icalendar.lineSequence().forEach { line ->
            if ((line.startsWith(' ') || line.startsWith('\t')) && lines.isNotEmpty()) {
                lines[lines.lastIndex] += line.substring(1)
            } else {
                lines += line
            }
        }
        return lines
    }

    companion object {
        private const val MAX_RESOURCE_BYTES = 5 * 1024 * 1024
    }
}

class IcalendarFormatException(
    message: String,
    cause: Throwable? = null,
) : IllegalArgumentException(message, cause)
