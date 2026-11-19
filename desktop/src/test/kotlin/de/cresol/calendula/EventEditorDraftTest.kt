package de.cresol.calendula

import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventSchedule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class EventEditorDraftTest {
    @Test
    fun `date and time edits preserve other properties and increment remote sequence`() {
        val source =
            sampleEvent().copy(
                etag = "\"revision-1\"",
                description = "Keep the notes",
                location = "Studio",
            )
        val draft =
            EventEditorDraft.from(source).copy(
                title = "Updated meeting",
                startDate = "2026-11-19",
                endDate = "2026-11-19",
                startTime = "11:00",
                endTime = "12:30",
                location = "Library",
            )

        val updated = draft.toEvent(source, scheduleEditable = true, calendarEditable = false)

        assertEquals("Updated meeting", updated.title)
        assertEquals("Keep the notes", updated.description)
        assertEquals("Library", updated.location)
        assertEquals("\"revision-1\"", updated.etag)
        assertEquals(1, updated.sequence)
        assertEquals(
            EventSchedule.Timed(
                ZonedDateTime.of(2026, 11, 19, 11, 0, 0, 0, ZoneId.of("Europe/Berlin")),
                ZonedDateTime.of(2026, 11, 19, 12, 30, 0, 0, ZoneId.of("Europe/Berlin")),
            ),
            updated.schedule,
        )
    }

    @Test
    fun `all-day end date shown to the user maps to an exclusive end`() {
        val source = sampleEvent()
        val draft =
            EventEditorDraft.from(source).copy(
                isAllDay = true,
                startDate = "2026-11-18",
                endDate = "2026-11-20",
            )

        val updated = draft.toEvent(source, scheduleEditable = true, calendarEditable = false)

        assertEquals(
            EventSchedule.AllDay(LocalDate.parse("2026-11-18"), LocalDate.parse("2026-11-21")),
            updated.schedule,
        )
        assertNull(draft.validationError(scheduleEditable = true))
    }

    @Test
    fun `floating events remain floating when their schedule is edited`() {
        val source =
            sampleEvent().copy(
                schedule =
                    EventSchedule.Floating(
                        LocalDateTime.parse("2026-11-18T09:00"),
                        LocalDateTime.parse("2026-11-18T10:00"),
                    ),
            )
        val updated =
            EventEditorDraft
                .from(source)
                .copy(startTime = "09:30", endTime = "10:30")
                .toEvent(source, scheduleEditable = true, calendarEditable = false)

        assertEquals(
            EventSchedule.Floating(
                LocalDateTime.parse("2026-11-18T09:30"),
                LocalDateTime.parse("2026-11-18T10:30"),
            ),
            updated.schedule,
        )
    }

    @Test
    fun `editor rejects invalid dates and non-positive intervals`() {
        val draft = EventEditorDraft.from(sampleEvent())

        assertTrue(draft.copy(startDate = "not-a-date").validationError(scheduleEditable = true) != null)
        assertTrue(draft.copy(startTime = "10:30").validationError(scheduleEditable = true) != null)
        assertTrue(draft.copy(endDate = "2026-11-17").validationError(scheduleEditable = true) != null)
        assertNull(draft.validationError(scheduleEditable = false))
    }

    @Test
    fun `editor rejects local times skipped by a daylight-saving transition`() {
        val draft =
            EventEditorDraft
                .from(sampleEvent())
                .copy(
                    startDate = "2026-03-29",
                    endDate = "2026-03-29",
                    startTime = "02:30",
                    endTime = "04:00",
                )

        assertEquals(
            "The local time does not exist in Europe/Berlin because of a clock change.",
            draft.validationError(scheduleEditable = true),
        )
    }

    @Test
    fun `unchanged schedule preserves its exact source representation`() {
        val source = sampleEvent()
        val updated =
            EventEditorDraft
                .from(source)
                .copy(title = "Only title changed")
                .toEvent(source, scheduleEditable = true, calendarEditable = false)

        assertEquals(source.schedule, updated.schedule)
        assertEquals(0, updated.sequence)
        assertFalse(updated.title == source.title)
    }

    private fun sampleEvent() =
        CalendarEvent(
            uid = "meeting@example.test",
            calendarId = "http://127.0.0.1:5232/collection-root/cresol/calendula-test/",
            title = "Planning meeting",
            schedule =
                EventSchedule.Timed(
                    ZonedDateTime.parse("2026-11-18T09:00:00+01:00[Europe/Berlin]"),
                    ZonedDateTime.parse("2026-11-18T10:00:00+01:00[Europe/Berlin]"),
                ),
        )
}
