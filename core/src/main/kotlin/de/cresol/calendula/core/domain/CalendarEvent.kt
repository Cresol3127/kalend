package de.cresol.calendula.core.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime

/**
 * A point in calendar time. Floating date-times deliberately have no zone;
 * date-only values are never represented as midnight in the system zone.
 */
sealed interface EventDateTime {
    data class Zoned(
        val value: ZonedDateTime,
    ) : EventDateTime

    data class Floating(
        val value: LocalDateTime,
    ) : EventDateTime

    data class Date(
        val value: LocalDate,
    ) : EventDateTime
}

/**
 * A calendar event's temporal shape. All-day intervals are date-based and
 * half-open: [startDate, endDateExclusive). Timed events retain their zone.
 */
sealed interface EventSchedule {
    data class Timed(
        val start: ZonedDateTime,
        val end: ZonedDateTime,
    ) : EventSchedule {
        init {
            require(end.isAfter(start)) { "Timed event end must be after start." }
        }
    }

    data class Floating(
        val start: LocalDateTime,
        val end: LocalDateTime,
    ) : EventSchedule {
        init {
            require(end.isAfter(start)) { "Floating event end must be after start." }
        }
    }

    data class AllDay(
        val startDate: LocalDate,
        val endDateExclusive: LocalDate,
    ) : EventSchedule {
        init {
            require(endDateExclusive.isAfter(startDate)) {
                "All-day event end date is exclusive and must be after start date."
            }
        }

        val numberOfDays: Long
            get() = endDateExclusive.toEpochDay() - startDate.toEpochDay()
    }
}

data class CalendarEvent(
    val uid: String,
    val calendarId: String,
    val title: String,
    val schedule: EventSchedule,
    val description: String = "",
    val location: String = "",
    val etag: String? = null,
    val sequence: Int = 0,
    val recurrenceRule: String? = null,
    val recurrenceId: EventDateTime? = null,
    val exceptionDates: List<EventDateTime> = emptyList(),
) {
    init {
        require(uid.isNotBlank()) { "Event UID must not be blank." }
        require(calendarId.isNotBlank()) { "Calendar ID must not be blank." }
        require(title.isNotBlank()) { "Event title must not be blank." }
        require(sequence >= 0) { "Event sequence must not be negative." }
    }
}

enum class RecurrenceEditScope {
    THIS_OCCURRENCE,
    THIS_AND_FOLLOWING,
    ENTIRE_SERIES,
}

/**
 * Captures the values the editor originally read. A fresh ETag is compared
 * before writing so a remote edit is never silently overwritten.
 */
data class EventEditSnapshot(
    val uid: String,
    val calendarId: String,
    val etag: String?,
    val sequence: Int,
    val title: String,
    val schedule: EventSchedule,
    val description: String,
    val location: String,
    val recurrenceRule: String?,
    val recurrenceId: EventDateTime?,
    val exceptionDates: List<EventDateTime>,
) {
    companion object {
        fun from(event: CalendarEvent) =
            EventEditSnapshot(
                uid = event.uid,
                calendarId = event.calendarId,
                etag = event.etag,
                sequence = event.sequence,
                title = event.title,
                schedule = event.schedule,
                description = event.description,
                location = event.location,
                recurrenceRule = event.recurrenceRule,
                recurrenceId = event.recurrenceId,
                exceptionDates = event.exceptionDates,
            )
    }

    fun matchesCurrent(current: CalendarEvent): Boolean =
        uid == current.uid &&
            calendarId == current.calendarId &&
            etag == current.etag &&
            sequence == current.sequence &&
            title == current.title &&
            schedule == current.schedule &&
            description == current.description &&
            location == current.location &&
            recurrenceRule == current.recurrenceRule &&
            recurrenceId == current.recurrenceId &&
            exceptionDates == current.exceptionDates
}
