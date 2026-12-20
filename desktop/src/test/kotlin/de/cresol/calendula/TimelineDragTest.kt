package de.cresol.calendula

import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventDateTime
import de.cresol.calendula.core.domain.EventSchedule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime

class TimelineDragTest {
    @Test
    fun `snapDragMinutes rounds to nearest 15 minute step up and down`() {
        assertEquals(0, snapDragMinutes(0f))
        assertEquals(0, snapDragMinutes(7f))
        assertEquals(15, snapDragMinutes(8f))
        assertEquals(15, snapDragMinutes(22f))
        assertEquals(30, snapDragMinutes(23f))
        assertEquals(0, snapDragMinutes(-7f))
        assertEquals(-15, snapDragMinutes(-8f))
        assertEquals(-15, snapDragMinutes(-22f))
        assertEquals(-30, snapDragMinutes(-23f))
        assertEquals(0, snapDragMinutes(Float.NaN))
    }

    @Test
    fun `clampDragStart clamps at 00_00 and 24_00 while preserving duration`() {
        assertEquals(0, clampDragStart(startMinute = -30, durationMinutes = 60))
        assertEquals(600, clampDragStart(startMinute = 600, durationMinutes = 45))
        assertEquals(1380, clampDragStart(startMinute = 1380, durationMinutes = 60))
        assertEquals(1380, clampDragStart(startMinute = 1410, durationMinutes = 60))
        assertEquals(1395, clampDragStart(startMinute = 1410, durationMinutes = 45))
        assertEquals(1365, clampDragStart(startMinute = 1500, durationMinutes = 75))
    }

    @Test
    fun `dragTargetDayIndex maps across week columns including gaps and clamps edges`() {
        val contentStartX = 48f
        val columnWidthPx = 100f
        val columnGapPx = 4f
        val dayCount = 7

        assertEquals(
            0,
            dragTargetDayIndex(
                pointerX = 10f,
                contentStartX = contentStartX,
                columnWidthPx = columnWidthPx,
                columnGapPx = columnGapPx,
                dayCount = dayCount,
            ),
        )
        assertEquals(
            0,
            dragTargetDayIndex(
                pointerX = 148f,
                contentStartX = contentStartX,
                columnWidthPx = columnWidthPx,
                columnGapPx = columnGapPx,
                dayCount = dayCount,
            ),
        )
        assertEquals(
            1,
            dragTargetDayIndex(
                pointerX = 151f,
                contentStartX = contentStartX,
                columnWidthPx = columnWidthPx,
                columnGapPx = columnGapPx,
                dayCount = dayCount,
            ),
        )
        assertEquals(
            3,
            dragTargetDayIndex(
                pointerX = contentStartX + 3 * (columnWidthPx + columnGapPx) + 50f,
                contentStartX = contentStartX,
                columnWidthPx = columnWidthPx,
                columnGapPx = columnGapPx,
                dayCount = dayCount,
            ),
        )
        assertEquals(
            6,
            dragTargetDayIndex(
                pointerX = 2000f,
                contentStartX = contentStartX,
                columnWidthPx = columnWidthPx,
                columnGapPx = columnGapPx,
                dayCount = dayCount,
            ),
        )
        assertEquals(
            0,
            dragTargetDayIndex(
                pointerX = 500f,
                contentStartX = contentStartX,
                columnWidthPx = columnWidthPx,
                columnGapPx = columnGapPx,
                dayCount = 1,
            ),
        )
    }

    @Test
    fun `dragTargetMinutes converts deltaY and includes scrollDeltaPx while preserving duration`() {
        val duration = 75
        // 1 px per minute
        assertEquals(
            570,
            dragTargetMinutes(
                originStartMinute = 540,
                deltaY = 23f,
                scrollDeltaPx = 0f,
                minuteHeightPx = 1f,
                durationMinutes = duration,
            ),
        )
        assertEquals(
            525,
            dragTargetMinutes(
                originStartMinute = 540,
                deltaY = -22f,
                scrollDeltaPx = 0f,
                minuteHeightPx = 1f,
                durationMinutes = duration,
            ),
        )
        // Stationary pointer while auto-scroll scrolls downward (+60px)
        assertEquals(
            600,
            dragTargetMinutes(
                originStartMinute = 540,
                deltaY = 0f,
                scrollDeltaPx = 60f,
                minuteHeightPx = 1f,
                durationMinutes = duration,
            ),
        )
        // Combined pointer delta and upward scroll delta
        assertEquals(
            450,
            dragTargetMinutes(
                originStartMinute = 540,
                deltaY = -30f,
                scrollDeltaPx = -60f,
                minuteHeightPx = 1f,
                durationMinutes = duration,
            ),
        )
        // Clamped at 00:00 and 24:00 (1440 - 75 = 1365)
        assertEquals(
            0,
            dragTargetMinutes(
                originStartMinute = 30,
                deltaY = -45f,
                scrollDeltaPx = -45f,
                minuteHeightPx = 1f,
                durationMinutes = duration,
            ),
        )
        assertEquals(
            1365,
            dragTargetMinutes(
                originStartMinute = 1320,
                deltaY = 90f,
                scrollDeltaPx = 60f,
                minuteHeightPx = 1f,
                durationMinutes = duration,
            ),
        )
        // Non-15-min origin stays exact on zero movement and moves in 15-min steps
        assertEquals(
            547,
            dragTargetMinutes(
                originStartMinute = 547,
                deltaY = 0f,
                scrollDeltaPx = 0f,
                minuteHeightPx = 1f,
                durationMinutes = 45,
            ),
        )
        assertEquals(
            562,
            dragTargetMinutes(
                originStartMinute = 547,
                deltaY = 15f,
                scrollDeltaPx = 0f,
                minuteHeightPx = 1f,
                durationMinutes = 45,
            ),
        )
        // Non-unit minuteHeightPx scaling (2 px per minute: 30px + 30px = +30 min)
        assertEquals(
            570,
            dragTargetMinutes(
                originStartMinute = 540,
                deltaY = 30f,
                scrollDeltaPx = 30f,
                minuteHeightPx = 2f,
                durationMinutes = duration,
            ),
        )
    }

    @Test
    fun `isRecurringOccurrence detects recurrenceRule recurrenceId and exceptionDates`() {
        val date = LocalDate.of(2026, 11, 26)
        val plain = sampleEntry(date = date, domainEvent = sampleDomainEvent(date = date))
        val sampleOnly = sampleEntry(date = date, domainEvent = null)
        val withRule =
            sampleEntry(
                date = date,
                domainEvent = sampleDomainEvent(date = date, recurrenceRule = "FREQ=WEEKLY"),
            )
        val withRecurrenceId =
            sampleEntry(
                date = date,
                domainEvent = sampleDomainEvent(date = date, recurrenceId = EventDateTime.Date(date)),
            )
        val withExceptions =
            sampleEntry(
                date = date,
                domainEvent = sampleDomainEvent(date = date, exceptionDates = listOf(EventDateTime.Date(date))),
            )

        assertFalse(isRecurringOccurrence(plain))
        assertFalse(isRecurringOccurrence(sampleOnly))
        assertTrue(isRecurringOccurrence(withRule))
        assertTrue(isRecurringOccurrence(withRecurrenceId))
        assertTrue(isRecurringOccurrence(withExceptions))
    }

    @Test
    fun `canDragEntry enforces timed single day domain event writable calendar and preference`() {
        val date = LocalDate.of(2026, 11, 26)
        val domain = sampleDomainEvent(date = date)
        val eligible = sampleEntry(date = date, domainEvent = domain)

        assertTrue(canDragEntry(eligible, canMutateCalendar = true, dragToReschedule = true))
        assertFalse(canDragEntry(eligible, canMutateCalendar = false, dragToReschedule = true))
        assertFalse(canDragEntry(eligible, canMutateCalendar = true, dragToReschedule = false))
        assertFalse(
            canDragEntry(
                eligible.copy(isAllDay = true),
                canMutateCalendar = true,
                dragToReschedule = true,
            ),
        )
        assertFalse(
            canDragEntry(
                eligible.copy(endDate = date.plusDays(1)),
                canMutateCalendar = true,
                dragToReschedule = true,
            ),
        )
        assertFalse(
            canDragEntry(
                eligible.copy(domainEvent = null),
                canMutateCalendar = true,
                dragToReschedule = true,
            ),
        )
        assertFalse(
            canDragEntry(
                eligible.copy(isUnsavedDraft = true),
                canMutateCalendar = true,
                dragToReschedule = true,
            ),
        )
    }

    @Test
    fun `autoScrollStepPx scales proportionally inside top and bottom edge zones`() {
        assertEquals(
            0f,
            autoScrollStepPx(
                pointerY = 300f,
                viewportTop = 100f,
                viewportBottom = 500f,
                edgePx = 48f,
                maxStepPx = 12f,
            ),
        )
        assertEquals(
            -6f,
            autoScrollStepPx(
                pointerY = 124f,
                viewportTop = 100f,
                viewportBottom = 500f,
                edgePx = 48f,
                maxStepPx = 12f,
            ),
        )
        assertEquals(
            -12f,
            autoScrollStepPx(
                pointerY = 90f,
                viewportTop = 100f,
                viewportBottom = 500f,
                edgePx = 48f,
                maxStepPx = 12f,
            ),
        )
        assertEquals(
            6f,
            autoScrollStepPx(
                pointerY = 476f,
                viewportTop = 100f,
                viewportBottom = 500f,
                edgePx = 48f,
                maxStepPx = 12f,
            ),
        )
        assertEquals(
            12f,
            autoScrollStepPx(
                pointerY = 510f,
                viewportTop = 100f,
                viewportBottom = 500f,
                edgePx = 48f,
                maxStepPx = 12f,
            ),
        )
    }

    private fun sampleDomainEvent(
        date: LocalDate,
        recurrenceRule: String? = null,
        recurrenceId: EventDateTime? = null,
        exceptionDates: List<EventDateTime> = emptyList(),
    ): CalendarEvent {
        val start = ZonedDateTime.of(date, LocalTime.of(9, 0), ZoneOffset.UTC)
        val end = start.plusHours(1)
        return CalendarEvent(
            uid = "event-1@calendula.desktop",
            calendarId = "work",
            title = "Standup",
            schedule = EventSchedule.Timed(start, end),
            recurrenceRule = recurrenceRule,
            recurrenceId = recurrenceId,
            exceptionDates = exceptionDates,
        )
    }

    private fun sampleEntry(
        date: LocalDate,
        domainEvent: CalendarEvent?,
    ): CalendarEntry =
        CalendarEntry(
            id = "event-1",
            title = "Standup",
            date = date,
            start = LocalTime.of(9, 0),
            end = LocalTime.of(10, 0),
            calendarId = "work",
            domainEvent = domainEvent,
            endDate = date,
        )
}
