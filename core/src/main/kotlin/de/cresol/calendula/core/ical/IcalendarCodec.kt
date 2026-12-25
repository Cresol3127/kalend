package de.cresol.calendula.core.ical

import biweekly.Biweekly
import biweekly.ICalendar
import biweekly.component.VAlarm
import biweekly.component.VEvent
import biweekly.parameter.ParticipationStatus
import biweekly.parameter.Related
import biweekly.property.Attendee
import biweekly.property.Classification
import biweekly.property.Color
import biweekly.property.DateEnd
import biweekly.property.DateStart
import biweekly.property.DurationProperty
import biweekly.property.ExceptionDates
import biweekly.property.RawProperty
import biweekly.property.RecurrenceId
import biweekly.property.RecurrenceRule
import biweekly.property.Status
import biweekly.property.Transparency
import biweekly.property.Trigger
import biweekly.util.DateTimeComponents
import biweekly.util.ICalDate
import de.cresol.calendula.core.contacts.AGE_TITLE_PROPERTY
import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventAvailability
import de.cresol.calendula.core.domain.EventDateTime
import de.cresol.calendula.core.domain.EventGuest
import de.cresol.calendula.core.domain.EventSchedule
import de.cresol.calendula.core.domain.EventStatus
import de.cresol.calendula.core.domain.EventVisibility
import de.cresol.calendula.core.domain.RecurrenceRuleEditing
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

    fun encode(event: CalendarEvent): String = encodeCalendar(listOf(event))

    /**
     * Encodes multiple events into a single VCALENDAR resource, preserving all
     * supported fields and recurrence relationships. Used for full `.ics`
     * backup files and multi-component imports.
     */
    fun encodeCalendar(events: List<CalendarEvent>): String {
        val calendar = ICalendar()
        events.forEach { event ->
            calendar.addEvent(buildEventComponent(calendar, event))
        }
        return calendar.write()
    }

    private fun buildEventComponent(
        calendar: ICalendar,
        event: CalendarEvent,
    ): VEvent {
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

        writeOptionalFields(component, event, preserveUnchanged = false)
        return component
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
        require(matches.size <= 1) {
            "Expected at most one VEVENT matching UID and RECURRENCE-ID."
        }
        val component =
            if (matches.size == 1) {
                matches.single()
            } else {
                require(event.recurrenceId != null) {
                    "Expected exactly one VEVENT matching UID and RECURRENCE-ID."
                }
                require(
                    calendar.events.any { candidate ->
                        candidate.uid?.value == event.uid && candidate.recurrenceId == null
                    },
                ) {
                    "A RECURRENCE-ID override needs a matching master VEVENT."
                }
                buildEventComponent(calendar, event.copy(recurrenceRule = null)).also { added ->
                    calendar.addEvent(added)
                }
            }
        val previousRecurrenceRule = component.recurrenceRule?.toRfc5545Value()
        val previousSchedule =
            if (event.recurrenceId == null && matches.size == 1) {
                runCatching { component.toDomain(calendar, event.calendarId, null).schedule }.getOrNull()
            } else {
                null
            }

        writeSchedule(calendar, component, event.schedule)

        component.setSummary(event.title)
        component.setDescription(event.description.takeIf(String::isNotEmpty))
        component.setLocation(event.location.takeIf(String::isNotEmpty))
        component.setSequence(event.sequence)

        component.removeProperties(RecurrenceRule::class.java)
        event.recurrenceRule?.let { rule ->
            component.recurrenceRule = parseRecurrenceRule(rule)
        }
        val scheduleDelta =
            if (event.recurrenceId == null &&
                previousSchedule != null &&
                previousSchedule::class == event.schedule::class
            ) {
                RecurrenceRuleEditing.scheduleShift(previousSchedule, event.schedule)
            } else {
                null
            }
        val shiftedOverrideIds = java.util.IdentityHashMap<VEvent, EventDateTime>()
        if (
            event.recurrenceId == null &&
            scheduleDelta != null &&
            (scheduleDelta.first != 0L || scheduleDelta.second != 0L)
        ) {
            val (days, seconds) = scheduleDelta
            calendar.events
                .filter { candidate ->
                    candidate.uid?.value == event.uid &&
                        candidate.recurrenceId != null &&
                        candidate !== component
                }.forEach { candidate ->
                    val override = candidate.toDomain(calendar, event.calendarId, null)
                    override.recurrenceId?.let { recurrenceId ->
                        val shifted = RecurrenceRuleEditing.shiftOccurrence(recurrenceId, days, seconds)
                        shiftedOverrideIds[candidate] = shifted
                        candidate.recurrenceId?.let { removeTimezone(calendar, it) }
                        val property = RecurrenceId(shifted.toICalDate())
                        candidate.recurrenceId = property
                        configureTimezone(calendar, property, shifted)
                    }
                    writeSchedule(
                        calendar,
                        candidate,
                        RecurrenceRuleEditing.shiftSchedule(override.schedule, days, seconds),
                    )
                }
        }
        if (event.recurrenceId == null && (previousRecurrenceRule != event.recurrenceRule || scheduleDelta != null)) {
            if (event.recurrenceRule == null) {
                calendar.events.removeAll { candidate ->
                    candidate.uid?.value == event.uid && candidate.recurrenceId != null
                }
            } else {
                calendar.events.removeAll { candidate ->
                    val recurrenceProperty = candidate.recurrenceId ?: return@removeAll false
                    val recurrenceId =
                        shiftedOverrideIds[candidate]
                            ?: recurrenceProperty.value.toDomainDateTime(calendar, recurrenceProperty)
                    candidate.uid?.value == event.uid &&
                        !RecurrenceRuleEditing.matchesRule(event, recurrenceId)
                }
            }
        }

        component.exceptionDates.forEach { removeTimezone(calendar, it) }
        component.removeProperties(ExceptionDates::class.java)
        event.exceptionDates.forEach { exceptionDate ->
            val property = ExceptionDates()
            property.values.add(exceptionDate.toICalDate())
            component.addExceptionDates(property)
            configureTimezone(calendar, property, exceptionDate)
        }

        // Adding an EXDATE excludes that occurrence, so a matching standalone
        // override is obsolete and must not remain in the resource.
        if (event.recurrenceId == null && event.exceptionDates.isNotEmpty()) {
            calendar.events.removeAll { candidate ->
                val recurrenceId = candidate.recurrenceId ?: return@removeAll false
                val candidateId = recurrenceId.value.toDomainDateTime(calendar, recurrenceId)
                event.exceptionDates.any { sameExceptionDate(it, candidateId) }
            }
        }

        writeOptionalFields(component, event, preserveUnchanged = true)

        return calendar.write()
    }

    private fun writeSchedule(
        calendar: ICalendar,
        component: VEvent,
        schedule: EventSchedule,
    ) {
        component.dateStart?.let { removeTimezone(calendar, it) }
        component.dateEnd?.let { removeTimezone(calendar, it) }
        component.removeProperties(DurationProperty::class.java)

        when (schedule) {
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
    }

    /**
     * Updates every supplied event in one shared resource while keeping the
     * resource's unmodelled properties and subcomponents intact. Used when a
     * recurrence set moves to another calendar or a group is rewritten.
     */
    fun updateResourceGroup(
        calendarData: String,
        events: List<CalendarEvent>,
    ): String {
        require(events.isNotEmpty()) { "At least one event is required." }
        require(events.map { it.uid }.distinct().size == 1) {
            "A CalDAV resource can only contain events with one UID."
        }
        return events.fold(calendarData) { data, event -> updateResource(data, event) }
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
        // SUMMARY is optional in iCalendar; keep it blank so the UI can apply
        // its own "(No title)" label without baking that text into the event.
        val title = summary?.value?.trim().orEmpty()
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
            reminderMinutes = decodeReminderMinutes().takeIf { it.isNotEmpty() },
            availability = decodeAvailability(),
            status = decodeStatus(),
            visibility = decodeVisibility(),
            colorArgb = decodeColorArgb(),
            guests = decodeGuests().takeIf { it.isNotEmpty() },
            ageTitle = decodeAgeTitle(),
        )
    }

    private fun writeOptionalFields(
        component: VEvent,
        event: CalendarEvent,
        preserveUnchanged: Boolean,
    ) {
        if (!preserveUnchanged || component.decodeAvailability() != event.availability) {
            component.removeProperties(Transparency::class.java)
            when (event.availability) {
                EventAvailability.BUSY -> component.transparency = Transparency.opaque()
                EventAvailability.FREE -> component.transparency = Transparency.transparent()
                null -> Unit
            }
        }
        if (!preserveUnchanged || component.decodeStatus() != event.status) {
            component.removeProperties(Status::class.java)
            when (event.status) {
                EventStatus.CONFIRMED -> component.status = Status.confirmed()
                EventStatus.TENTATIVE -> component.status = Status.tentative()
                EventStatus.CANCELLED -> component.status = Status.cancelled()
                null -> Unit
            }
        }
        if (!preserveUnchanged || component.decodeVisibility() != event.visibility) {
            component.removeProperties(Classification::class.java)
            when (event.visibility) {
                EventVisibility.PUBLIC -> component.classification = Classification.public_()
                EventVisibility.PRIVATE -> component.classification = Classification.private_()
                EventVisibility.CONFIDENTIAL -> component.classification = Classification.confidential()
                null -> Unit
            }
        }
        if (!preserveUnchanged || component.decodeColorArgb() != event.colorArgb) {
            component.removeProperties(Color::class.java)
            event.colorArgb?.let { argb ->
                val hex = "#%06X".format(argb and 0xFFFFFF)
                component.setColor(hex)
            }
        }
        val targetReminders = event.reminderMinutes
        if (targetReminders != null && (!preserveUnchanged || component.decodeReminderMinutes() != targetReminders)) {
            component.removeComponents(VAlarm::class.java)
            targetReminders
                .filter { it >= 0 }
                .distinct()
                .sorted()
                .forEach { totalMinutes ->
                    val days = totalMinutes / (24 * 60)
                    val hours = (totalMinutes % (24 * 60)) / 60
                    val minutes = totalMinutes % 60
                    val builder = ICalendarDuration.builder().prior(totalMinutes > 0)
                    if (days > 0) builder.days(days)
                    if (hours > 0) builder.hours(hours)
                    if (minutes > 0 || (days == 0 && hours == 0)) builder.minutes(minutes)
                    val trigger = Trigger(builder.build(), Related.START)
                    component.addAlarm(VAlarm.display(trigger, event.title))
                }
        }
        if (!preserveUnchanged || component.decodeAgeTitle() != event.ageTitle) {
            component
                .getProperties(RawProperty::class.java)
                .filter { it.name.equals(AGE_TITLE_PROPERTY, ignoreCase = true) }
                .forEach { component.removeProperty(it) }
            event.ageTitle?.let { value ->
                require('\r' !in value && '\n' !in value) {
                    "Age title property must be a single line."
                }
                component.addProperty(RawProperty(AGE_TITLE_PROPERTY, value))
            }
        }
        val targetGuests = event.guests
        if (targetGuests != null && (!preserveUnchanged || component.decodeGuests() != targetGuests)) {
            val existingAttendees =
                component.attendees
                    .mapNotNull { attendee ->
                        val email = attendee.attendeeEmail() ?: return@mapNotNull null
                        email.lowercase() to attendee
                    }.toMap()
            component.removeProperties(Attendee::class.java)
            targetGuests
                .filter { it.email.isNotBlank() }
                .distinctBy { it.email.trim().lowercase() }
                .forEach { guest ->
                    val email = guest.email.trim()
                    val existing = existingAttendees[email.lowercase()]
                    val attendee =
                        if (existing != null) {
                            Attendee(existing).also { component.addProperty(it) }
                        } else {
                            component.addAttendee(email)
                        }
                    attendee.commonName = guest.name?.trim()?.takeIf(String::isNotEmpty)
                    attendee.participationStatus =
                        when (
                            guest.status
                                ?.trim()
                                ?.takeIf(String::isNotEmpty)
                                ?.uppercase()
                        ) {
                            null -> null
                            "ACCEPTED" -> ParticipationStatus.ACCEPTED
                            "DECLINED" -> ParticipationStatus.DECLINED
                            "TENTATIVE" -> ParticipationStatus.TENTATIVE
                            "NEEDS-ACTION" -> ParticipationStatus.NEEDS_ACTION
                            else -> {
                                attendee.setParameter("PARTSTAT", guest.status.trim().uppercase())
                                null
                            }
                        }
                    attendee.role =
                        guest.role
                            ?.trim()
                            ?.takeIf(String::isNotEmpty)
                            ?.let { role -> biweekly.parameter.Role.get(role.uppercase()) }
                    if (guest.role?.isNotBlank() == true) {
                        attendee.participationLevel = null
                    }
                }
        }
    }

    private fun VEvent.decodeAvailability(): EventAvailability? =
        transparency?.let {
            if (it.isTransparent) EventAvailability.FREE else EventAvailability.BUSY
        }

    private fun VEvent.decodeStatus(): EventStatus? =
        when (status?.value?.trim()?.uppercase()) {
            "CONFIRMED" -> EventStatus.CONFIRMED
            "TENTATIVE" -> EventStatus.TENTATIVE
            "CANCELLED" -> EventStatus.CANCELLED
            else -> null
        }

    private fun VEvent.decodeVisibility(): EventVisibility? =
        when (classification?.value?.trim()?.uppercase()) {
            "PUBLIC" -> EventVisibility.PUBLIC
            "PRIVATE" -> EventVisibility.PRIVATE
            "CONFIDENTIAL" -> EventVisibility.CONFIDENTIAL
            else -> null
        }

    private fun VEvent.decodeColorArgb(): Int? {
        val raw = color?.value?.trim()?.takeIf(String::isNotEmpty) ?: return null
        if (!raw.startsWith("#")) return null
        val hex = raw.removePrefix("#")
        return when (hex.length) {
            6 -> hex.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() }
            8 -> hex.toLongOrNull(16)?.let { (0xFF000000L or (it ushr 8)).toInt() }
            else -> null
        }
    }

    private fun VEvent.decodeAgeTitle(): String? =
        getProperties(RawProperty::class.java)
            .firstOrNull { it.name.equals(AGE_TITLE_PROPERTY, ignoreCase = true) }
            ?.value
            ?.takeIf(String::isNotBlank)

    private fun VEvent.decodeReminderMinutes(): List<Int> =
        alarms
            .mapNotNull { alarm ->
                val trigger = alarm.trigger ?: return@mapNotNull null
                val duration = trigger.duration ?: return@mapNotNull null
                if (trigger.related != null && trigger.related != Related.START) return@mapNotNull null
                val totalMinutes =
                    (duration.weeks ?: 0) * 7 * 24 * 60 +
                        (duration.days ?: 0) * 24 * 60 +
                        (duration.hours ?: 0) * 60 +
                        (duration.minutes ?: 0)
                if (!duration.isPrior && totalMinutes != 0) return@mapNotNull null
                totalMinutes.takeIf { it >= 0 }
            }.distinct()
            .sorted()

    private fun Attendee.attendeeEmail(): String? =
        email?.trim()?.takeIf(String::isNotEmpty)
            ?: uri
                ?.trim()
                ?.removePrefix("mailto:")
                ?.removePrefix("MAILTO:")
                ?.takeIf(String::isNotEmpty)

    private fun VEvent.decodeGuests(): List<EventGuest> =
        attendees.mapNotNull { attendee ->
            val rawEmail = attendee.attendeeEmail() ?: return@mapNotNull null
            EventGuest(
                email = rawEmail,
                name = attendee.commonName?.trim()?.takeIf(String::isNotEmpty),
                status =
                    attendee.participationStatus
                        ?.value
                        ?.trim()
                        ?.takeIf(String::isNotEmpty)
                        ?: attendee.getParameter("PARTSTAT")?.trim()?.takeIf(String::isNotEmpty),
                role =
                    attendee.participationLevel
                        ?.toString()
                        ?.trim()
                        ?.takeIf(String::isNotEmpty)
                        ?: attendee.role
                            ?.value
                            ?.trim()
                            ?.takeIf(String::isNotEmpty)
                        ?: attendee.getParameter("ROLE")?.trim()?.takeIf(String::isNotEmpty),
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

    private fun sameExceptionDate(
        left: EventDateTime,
        right: EventDateTime,
    ): Boolean =
        when {
            left is EventDateTime.Date && right is EventDateTime.Date -> left.value == right.value
            left is EventDateTime.Floating && right is EventDateTime.Floating -> left.value == right.value
            left is EventDateTime.Zoned && right is EventDateTime.Zoned ->
                left.value.toInstant() == right.value.toInstant()
            else -> left == right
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
