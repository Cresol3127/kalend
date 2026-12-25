package de.cresol.calendula

import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventAvailability
import de.cresol.calendula.core.domain.EventDateTime
import de.cresol.calendula.core.domain.EventGuest
import de.cresol.calendula.core.domain.EventSchedule
import de.cresol.calendula.core.domain.EventStatus
import de.cresol.calendula.core.domain.EventVisibility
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
    fun `changing calendar adjusts only the default length of new timed drafts`() {
        val preferences = CalendulaPreferences(perCalendarEventDuration = mapOf("shift" to 480))
        val draft =
            EventEditorDraft
                .from(
                    sampleEvent(),
                ).copy(
                    calendarId = "home",
                    startDate = "2027-02-10",
                    endDate = "2027-02-10",
                    startTime = "21:00",
                    endTime = "22:00",
                    isAllDay = false,
                )
        val changed = draft.selectCalendar("shift", preferences, true)
        assertEquals("2027-02-11", changed.endDate)
        assertEquals("05:00", changed.endTime)
        assertEquals(draft, changed.selectCalendar("home", preferences, true))
        assertEquals("22:00", draft.selectCalendar("shift", preferences, false).endTime)
        assertEquals("23:00", draft.copy(endTime = "23:00").selectCalendar("shift", preferences, true).endTime)
        assertEquals("22:00", draft.copy(isAllDay = true).selectCalendar("shift", preferences, true).endTime)
    }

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

    @Test
    fun `more fields propagate to event while recurrence requires recurrenceEditable`() {
        val source = sampleEvent().copy(etag = "\"rev-1\"")
        val draft =
            EventEditorDraft
                .from(source)
                .copy(
                    timeZoneId = "UTC",
                    recurrenceRule = "FREQ=WEEKLY",
                    reminderMinutes = listOf(30, 10, 10),
                    availability = EventAvailability.FREE,
                    status = EventStatus.TENTATIVE,
                    visibility = EventVisibility.CONFIDENTIAL,
                    colorArgb = 0xFF19938C.toInt(),
                    guests =
                        listOf(
                            EventGuest(
                                email = " alice@example.test ",
                                name = " Alice ",
                                status = "TENTATIVE",
                                role = "OPT-PARTICIPANT",
                            ),
                        ),
                )

        val edited = draft.toEvent(source, scheduleEditable = true, calendarEditable = false, recurrenceEditable = false)
        assertNull(edited.recurrenceRule)
        assertEquals(listOf(10, 30), edited.reminderMinutes)
        assertEquals(EventAvailability.FREE, edited.availability)
        assertEquals(EventStatus.TENTATIVE, edited.status)
        assertEquals(EventVisibility.CONFIDENTIAL, edited.visibility)
        assertEquals(0xFF19938C.toInt(), edited.colorArgb)
        assertEquals(
            listOf(
                EventGuest(
                    email = "alice@example.test",
                    name = "Alice",
                    status = "TENTATIVE",
                    role = "OPT-PARTICIPANT",
                ),
            ),
            edited.guests,
        )
        assertEquals(1, edited.sequence)

        val created = draft.toEvent(source.copy(etag = null), scheduleEditable = true, calendarEditable = true, recurrenceEditable = true)
        assertEquals("FREQ=WEEKLY", created.recurrenceRule)
    }

    @Test
    fun `editing an expanded recurring occurrence starts from that occurrence schedule`() {
        val zone = ZoneId.of("Europe/Berlin")
        val master =
            sampleEvent().copy(
                etag = "\"revision-1\"",
                schedule =
                    EventSchedule.Timed(
                        ZonedDateTime.of(2026, 11, 2, 9, 0, 0, 0, zone),
                        ZonedDateTime.of(2026, 11, 2, 10, 0, 0, 0, zone),
                    ),
                recurrenceRule = "FREQ=WEEKLY;COUNT=3",
            )
        val occurrenceSchedule =
            EventSchedule.Timed(
                ZonedDateTime.of(2026, 11, 9, 9, 0, 0, 0, zone),
                ZonedDateTime.of(2026, 11, 9, 10, 0, 0, 0, zone),
            )
        val occurrenceEntry =
            master.toCalendarEntry(
                overrideSchedule = occurrenceSchedule,
                occurrenceKey = "2026-11-09T08:00:00Z",
            )

        val draft = occurrenceEntry.editorDraft()
        assertEquals("2026-11-09", draft.startDate)
        assertEquals("09:00", draft.startTime)
        assertEquals("10:00", draft.endTime)

        val updated =
            draft
                .copy(title = "Only this", startTime = "10:00", endTime = "11:00")
                .toCalendarEntry(
                    base = occurrenceEntry,
                    scheduleEditable = true,
                    calendarEditable = true,
                    recurrenceEditable = true,
                )

        assertEquals(EventDateTime.Zoned(occurrenceSchedule.start), updated.occurrenceStart)
        assertEquals("FREQ=WEEKLY;COUNT=3", updated.domainEvent?.recurrenceRule)
        assertEquals(
            EventSchedule.Timed(
                ZonedDateTime.of(2026, 11, 9, 10, 0, 0, 0, zone),
                ZonedDateTime.of(2026, 11, 9, 11, 0, 0, 0, zone),
            ),
            updated.domainEvent?.schedule,
        )
    }

    @Test
    fun `choosing a monthly weekday rule moves the start onto its first matching day`() {
        val draft =
            EventEditorDraft.from(sampleEvent()).copy(
                startDate = "2026-11-18",
                endDate = "2026-11-18",
                recurrenceRule = null,
            )

        val aligned =
            draft.applyRecurrenceRule(
                "FREQ=MONTHLY;BYDAY=2TU",
                ZoneId.of("Europe/Berlin"),
            )

        assertEquals("2026-12-08", aligned.startDate)
        assertEquals("2026-12-08", aligned.endDate)
        assertEquals("FREQ=MONTHLY;BYDAY=2TU", aligned.recurrenceRule)
        assertEquals(
            aligned,
            aligned.applyRecurrenceRule(
                "FREQ=MONTHLY;BYDAY=2TU",
                ZoneId.of("Europe/Berlin"),
            ),
        )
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
