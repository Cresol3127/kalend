package de.cresol.calendula

import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventAvailability
import de.cresol.calendula.core.domain.EventGuest
import de.cresol.calendula.core.domain.EventSchedule
import de.cresol.calendula.core.domain.EventStatus
import de.cresol.calendula.core.domain.EventVisibility
import de.cresol.calendula.core.domain.parseSimpleRecurrence
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

internal enum class EventTimeKind {
    ZONED,
    FLOATING,
}

internal fun CalendulaPreferences.durationFor(calendar: String) =
    (perCalendarEventDuration[calendar] ?: defaultEventDurationMinutes).toLong()

internal fun EventEditorDraft.selectCalendar(
    calendar: String,
    preferences: CalendulaPreferences,
    newEvent: Boolean,
): EventEditorDraft {
    val changed = copy(calendarId = calendar)
    if (!newEvent || isAllDay || calendar == calendarId) return changed
    val start = runCatching { LocalDateTime.parse("${startDate}T$startTime") }.getOrNull() ?: return changed
    val end = runCatching { LocalDateTime.parse("${endDate}T$endTime") }.getOrNull() ?: return changed
    if (end != start.plusMinutes(preferences.durationFor(calendarId))) return changed
    val adjusted = start.plusMinutes(preferences.durationFor(calendar))
    return changed.copy(endDate = adjusted.toLocalDate().toString(), endTime = adjusted.toLocalTime().toString())
}

/** Applies a new recurrence rule, moving the start onto a monthly weekday position. */
internal fun EventEditorDraft.applyRecurrenceRule(
    rule: String?,
    zone: ZoneId = ZoneId.systemDefault(),
): EventEditorDraft {
    val previous = recurrenceRule?.let { runCatching { parseSimpleRecurrence(it, zone) }.getOrNull() }?.monthlyWeekday
    val next = rule?.let { runCatching { parseSimpleRecurrence(it, zone) }.getOrNull() }?.monthlyWeekday
    val updated = copy(recurrenceRule = rule)
    if (next == null || next == previous) return updated
    val start = runCatching { LocalDate.parse(startDate.trim()) }.getOrNull() ?: return updated
    val delta = ChronoUnit.DAYS.between(start, next.firstOnOrAfter(start))
    if (delta == 0L) return updated
    val end = runCatching { LocalDate.parse(endDate.trim()) }.getOrNull()
    return updated.copy(
        startDate = start.plusDays(delta).toString(),
        endDate = end?.plusDays(delta)?.toString() ?: endDate,
    )
}

/**
 * Editable values stay as text so an incomplete date/time never mutates the
 * event model. Parsing and interval validation happen only when saving.
 */
internal data class EventEditorDraft(
    val title: String,
    val startDate: String,
    val endDate: String,
    val startTime: String,
    val endTime: String,
    val isAllDay: Boolean,
    val calendarId: String,
    val location: String,
    val description: String,
    val timeKind: EventTimeKind,
    val timeZoneId: String?,
    val recurrenceRule: String? = null,
    val reminderMinutes: List<Int> = emptyList(),
    val availability: EventAvailability? = null,
    val status: EventStatus? = null,
    val visibility: EventVisibility? = null,
    val colorArgb: Int? = null,
    val guests: List<EventGuest> = emptyList(),
) {
    fun validationError(scheduleEditable: Boolean): String? {
        // An empty title is allowed: the UI shows "(No title)" instead.
        if (calendarId.isBlank()) return "Choose a calendar."
        if (!scheduleEditable) return null

        return try {
            val start = LocalDate.parse(startDate.trim())
            val end = LocalDate.parse(endDate.trim())
            if (isAllDay) {
                require(!end.isBefore(start)) { "The end date cannot be before the start date." }
                end.plusDays(1)
            } else {
                val startAt = LocalDateTime.of(start, LocalTime.parse(startTime.trim()))
                val endAt = LocalDateTime.of(end, LocalTime.parse(endTime.trim()))
                require(endAt.isAfter(startAt)) { "The end must be after the start." }
                toTimedSchedule(startAt, endAt)
            }
            null
        } catch (failure: IllegalArgumentException) {
            failure.message?.takeIf { it.startsWith("The ") } ?: FORMAT_ERROR
        } catch (_: Exception) {
            FORMAT_ERROR
        }
    }

    fun toEvent(
        template: CalendarEvent,
        scheduleEditable: Boolean,
        calendarEditable: Boolean,
        recurrenceEditable: Boolean = false,
    ): CalendarEvent {
        val error = validationError(scheduleEditable)
        require(error == null) { error ?: "Invalid event." }
        val updatedSchedule =
            if (scheduleEditable && hasScheduleChanges(template)) {
                buildSchedule()
            } else {
                template.schedule
            }
        val updatedCalendarId = if (calendarEditable) calendarId.trim() else template.calendarId
        val updatedRecurrenceRule =
            if (recurrenceEditable && scheduleEditable) {
                recurrenceRule?.trim()?.takeIf(String::isNotEmpty)
            } else {
                template.recurrenceRule
            }
        val updatedReminders =
            if (template.reminderMinutes == null && reminderMinutes.isEmpty()) {
                null
            } else {
                reminderMinutes.filter { it >= 0 }.distinct().sorted()
            }
        val cleanedGuests =
            guests
                .mapNotNull { guest ->
                    val email = guest.email.trim().takeIf(String::isNotEmpty) ?: return@mapNotNull null
                    guest.copy(
                        email = email,
                        name = guest.name?.trim()?.takeIf(String::isNotEmpty),
                    )
                }.distinctBy { it.email.lowercase() }
        val updatedGuests =
            if (template.guests == null && cleanedGuests.isEmpty()) {
                null
            } else {
                cleanedGuests
            }
        val changed =
            title.trim() != template.title ||
                updatedSchedule != template.schedule ||
                updatedCalendarId != template.calendarId ||
                location.trim() != template.location ||
                description != template.description ||
                updatedRecurrenceRule != template.recurrenceRule ||
                updatedReminders != template.reminderMinutes ||
                availability != template.availability ||
                status != template.status ||
                visibility != template.visibility ||
                colorArgb != template.colorArgb ||
                updatedGuests != template.guests
        return template.copy(
            calendarId = updatedCalendarId,
            title = title.trim(),
            schedule = updatedSchedule,
            location = location.trim(),
            description = description,
            recurrenceRule = updatedRecurrenceRule,
            reminderMinutes = updatedReminders,
            availability = availability,
            status = status,
            visibility = visibility,
            colorArgb = colorArgb,
            guests = updatedGuests,
            sequence = if (changed && template.etag != null) template.sequence + 1 else template.sequence,
        )
    }

    private fun hasScheduleChanges(template: CalendarEvent): Boolean {
        val original = from(template)
        return startDate.trim() != original.startDate ||
            endDate.trim() != original.endDate ||
            startTime.trim() != original.startTime ||
            endTime.trim() != original.endTime ||
            isAllDay != original.isAllDay ||
            timeKind != original.timeKind ||
            timeZoneId != original.timeZoneId
    }

    private fun buildSchedule(): EventSchedule {
        val startDateValue = LocalDate.parse(startDate.trim())
        val endDateValue = LocalDate.parse(endDate.trim())
        if (isAllDay) {
            return EventSchedule.AllDay(startDateValue, endDateValue.plusDays(1))
        }

        val start = LocalDateTime.of(startDateValue, LocalTime.parse(startTime.trim()))
        val end = LocalDateTime.of(endDateValue, LocalTime.parse(endTime.trim()))
        return when (timeKind) {
            EventTimeKind.FLOATING -> EventSchedule.Floating(start, end)
            EventTimeKind.ZONED -> toTimedSchedule(start, end)
        }
    }

    private fun toTimedSchedule(
        start: LocalDateTime,
        end: LocalDateTime,
    ): EventSchedule.Timed {
        val zone = timeZoneId?.let(ZoneId::of) ?: ZoneId.systemDefault()

        fun zoned(value: LocalDateTime): ZonedDateTime {
            val offset =
                zone.rules.getValidOffsets(value).firstOrNull()
                    ?: throw IllegalArgumentException("The local time does not exist in $zone because of a clock change.")
            return ZonedDateTime.ofLocal(value, zone, offset)
        }

        return EventSchedule.Timed(zoned(start), zoned(end))
    }

    companion object {
        private const val FORMAT_ERROR = "Use dates like 2026-11-18 and times like 09:30."

        fun from(event: CalendarEvent): EventEditorDraft {
            val schedule = event.schedule
            val allDay = schedule is EventSchedule.AllDay
            val kind =
                when (schedule) {
                    is EventSchedule.AllDay, is EventSchedule.Timed -> EventTimeKind.ZONED
                    is EventSchedule.Floating -> EventTimeKind.FLOATING
                }
            val zoneId =
                when (schedule) {
                    is EventSchedule.AllDay -> ZoneId.systemDefault().id
                    is EventSchedule.Floating -> null
                    is EventSchedule.Timed -> schedule.start.zone.id
                }
            val startDate =
                when (schedule) {
                    is EventSchedule.AllDay -> schedule.startDate
                    is EventSchedule.Floating -> schedule.start.toLocalDate()
                    is EventSchedule.Timed -> schedule.start.toLocalDate()
                }
            val endDate =
                when (schedule) {
                    is EventSchedule.AllDay -> schedule.endDateExclusive.minusDays(1)
                    is EventSchedule.Floating -> schedule.end.toLocalDate()
                    is EventSchedule.Timed -> schedule.end.toLocalDate()
                }
            val startTime =
                when (schedule) {
                    is EventSchedule.AllDay -> LocalTime.of(9, 0)
                    is EventSchedule.Floating -> schedule.start.toLocalTime()
                    is EventSchedule.Timed -> schedule.start.toLocalTime()
                }
            val endTime =
                when (schedule) {
                    is EventSchedule.AllDay -> LocalTime.of(10, 0)
                    is EventSchedule.Floating -> schedule.end.toLocalTime()
                    is EventSchedule.Timed -> schedule.end.toLocalTime()
                }
            return EventEditorDraft(
                title = event.title,
                startDate = startDate.toString(),
                endDate = endDate.toString(),
                startTime = startTime.toString(),
                endTime = endTime.toString(),
                isAllDay = allDay,
                calendarId = event.calendarId,
                location = event.location,
                description = event.description,
                timeKind = kind,
                timeZoneId = zoneId,
                recurrenceRule = event.recurrenceRule,
                reminderMinutes = event.reminderMinutes.orEmpty(),
                availability = event.availability,
                status = event.status,
                visibility = event.visibility,
                colorArgb = event.colorArgb,
                guests = event.guests.orEmpty(),
            )
        }
    }
}
