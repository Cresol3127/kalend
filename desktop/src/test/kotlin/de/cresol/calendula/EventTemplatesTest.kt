package de.cresol.calendula

import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventAvailability
import de.cresol.calendula.core.domain.EventGuest
import de.cresol.calendula.core.domain.EventSchedule
import de.cresol.calendula.core.domain.EventVisibility
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.UUID
import java.util.prefs.Preferences

class EventTemplatesTest {
    private val calendars =
        listOf(
            CalendarItem("home", "Home", CalendulaCalendarPalette.Green, "Local", isLocal = true),
            CalendarItem("work", "Work", CalendulaCalendarPalette.Blue, "Radicale"),
        )

    private fun sampleEvent() =
        CalendarEvent(
            uid = "meeting@example.test",
            calendarId = "work",
            title = "Planning meeting",
            schedule =
                EventSchedule.Timed(
                    ZonedDateTime.parse("2026-11-18T09:00:00+01:00[Europe/Berlin]"),
                    ZonedDateTime.parse("2026-11-18T10:00:00+01:00[Europe/Berlin]"),
                ),
        )

    private fun draft() =
        EventEditorDraft(
            title = "Standup",
            startDate = "2026-12-28",
            endDate = "2026-12-28",
            startTime = "09:15",
            endTime = "09:45",
            isAllDay = false,
            calendarId = "work",
            location = "Kitchen",
            description = "Daily sync",
            timeKind = EventTimeKind.ZONED,
            timeZoneId = "UTC",
            recurrenceRule = "FREQ=WEEKLY",
            reminderMinutes = listOf(10, 0),
            availability = EventAvailability.FREE,
            visibility = EventVisibility.PRIVATE,
            colorArgb = 0xFF112233.toInt(),
            guests = listOf(EventGuest("alice@example.test", "Alice")),
        )

    @Test
    fun `suggested fields hold populated values without time or length`() {
        val fields = draft().suggestedTemplateFields()
        assertEquals(
            setOf(
                TemplateField.TITLE,
                TemplateField.CALENDAR,
                TemplateField.LOCATION,
                TemplateField.DESCRIPTION,
                TemplateField.REMINDERS,
                TemplateField.RECURRENCE,
                TemplateField.AVAILABILITY,
                TemplateField.VISIBILITY,
                TemplateField.COLOR,
                TemplateField.GUESTS,
            ),
            fields,
        )
        assertFalse(TemplateField.TIME in fields)
        assertFalse(TemplateField.DURATION in fields)
    }

    @Test
    fun `template captures form values and applies selected fields`() {
        val template =
            draft().toTemplate(
                id = "t1",
                name = " Work ",
                fields = TemplateField.entries.toSet(),
                calendars = calendars,
            )
        assertEquals("Work", template.name)
        assertEquals(TemplateCalendarRef("work", "Work"), template.calendar)
        assertEquals(30, template.durationMinutes)
        assertEquals(LocalTime.of(9, 15), template.startTime)
        assertFalse(template.pinned)

        val target =
            draft().copy(
                title = "Old",
                calendarId = "home",
                startDate = "2027-01-04",
                endDate = "2027-01-04",
                startTime = "13:00",
                endTime = "14:00",
                location = "Elsewhere",
                description = "",
                reminderMinutes = listOf(60),
                recurrenceRule = null,
                availability = null,
                visibility = null,
                colorArgb = 0xFF445566.toInt(),
                guests = emptyList(),
            )
        val applied =
            target.withTemplate(
                template,
                calendars,
                locked = setOf(TemplateField.DURATION, TemplateField.RECURRENCE),
            )
        assertEquals("Standup", applied.title)
        assertEquals("work", applied.calendarId)
        assertEquals("2027-01-04", applied.startDate)
        assertEquals("09:15", applied.startTime)
        assertEquals("10:15", applied.endTime)
        assertEquals("Kitchen", applied.location)
        assertEquals("Daily sync", applied.description)
        assertEquals(listOf(0, 10), applied.reminderMinutes)
        assertNull(applied.recurrenceRule)
        assertEquals(EventAvailability.FREE, applied.availability)
        assertEquals(EventVisibility.PRIVATE, applied.visibility)
        assertEquals(0xFF112233.toInt(), applied.colorArgb)
        assertEquals("alice@example.test", applied.guests.single().email)

        val unselected =
            target.withTemplate(
                template.copy(fields = setOf(TemplateField.TITLE)),
                calendars,
            )
        assertEquals(target.copy(title = "Standup"), unselected)
    }

    @Test
    fun `all-day templates count whole days and timed duration updates the end`() {
        val allDay =
            EventEditorDraft
                .from(sampleEvent())
                .copy(
                    startDate = "2027-02-01",
                    endDate = "2027-02-03",
                    isAllDay = true,
                    calendarId = "home",
                )
        val template =
            allDay.toTemplate(
                id = "days",
                name = "Three days",
                fields = setOf(TemplateField.TIME, TemplateField.DURATION),
                calendars = calendars,
            )
        assertTrue(template.allDay)
        assertEquals(3 * 24 * 60, template.durationMinutes)

        val timedTarget =
            EventEditorDraft
                .from(sampleEvent())
                .copy(
                    startDate = "2027-03-10",
                    endDate = "2027-03-10",
                    startTime = "08:00",
                    endTime = "08:30",
                    isAllDay = false,
                )
        val appliedAllDay = timedTarget.withTemplate(template, calendars)
        assertTrue(appliedAllDay.isAllDay)
        assertEquals("2027-03-10", appliedAllDay.startDate)
        assertEquals("2027-03-12", appliedAllDay.endDate)

        val timed =
            template.copy(
                fields = setOf(TemplateField.TIME, TemplateField.DURATION),
                allDay = false,
                startTime = LocalTime.of(14, 0),
                durationMinutes = 90,
            )
        val appliedTimed = appliedAllDay.withTemplate(timed, calendars)
        assertFalse(appliedTimed.isAllDay)
        assertEquals("14:00", appliedTimed.startTime)
        assertEquals("2027-03-10", appliedTimed.endDate)
        assertEquals("15:30", appliedTimed.endTime)
    }

    @Test
    fun `template codec round trips and skips corrupt entries`() {
        val original =
            draft()
                .toTemplate(
                    id = "t1",
                    name = "Line\n\"quoted\"",
                    fields = TemplateField.entries.toSet(),
                    calendars = calendars,
                ).copy(pinned = true)
        val encoded = encodeEventTemplates(listOf(original))
        assertEquals(listOf(original), decodeEventTemplates(encoded))
        assertNull(encodeEventTemplates(emptyList()))
        assertEquals(emptyList<EventTemplate>(), decodeEventTemplates("not json"))

        val corruptEntry = """{"id":"broken","name":"Broken","fields":{}}"""
        val mixed = """[$corruptEntry,${encoded!!.removePrefix("[")}"""
        assertEquals(listOf(original), decodeEventTemplates(mixed))
        assertEquals(emptyList<EventTemplate>(), decodeEventTemplates("""[{"id":"only-id"}]"""))
    }

    @Test
    fun `normalization drops values of fields not carried`() {
        val template =
            EventTemplate(
                id = "t",
                name = "Name",
                fields = setOf(TemplateField.TITLE),
                title = "Keep",
                location = "Drop",
                reminders = listOf(10),
                colorArgb = 12,
                pinned = true,
            ).normalized()
        assertEquals("Keep", template.title)
        assertEquals("", template.location)
        assertEquals(emptyList<Int>(), template.reminders)
        assertNull(template.colorArgb)
        assertTrue(template.pinned)
    }

    @Test
    fun `menu lists pinned templates first or recent unpinned ones`() {
        val templates =
            listOf("a", "b", "c", "d").map { id ->
                EventTemplate(id, id.uppercase(), setOf(TemplateField.TITLE), title = id)
            }
        val recent = listOf("b", "d", "a")
        assertEquals(listOf("a", "d", "b"), templates.forMenu(recent).map { it.id })
        val pinned = templates.withPinned("a", true).withPinned("c", true)
        assertEquals(listOf("a", "c"), pinned.forMenu(recent).map { it.id })
        val full = pinned.withPinned("d", true).withPinned("b", true)
        assertEquals(3, full.count { it.pinned })
        assertEquals(listOf("a", "c", "d"), full.forMenu(recent).map { it.id })
        assertEquals(full, full.withPinned("b", true))
        assertEquals("B", full.named(" b ")?.id?.uppercase())
    }

    @Test
    fun `templates and recent ids round trip through preferences`() {
        val node = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            val template =
                draft().toTemplate(
                    id = "t1",
                    name = "Standup",
                    fields = TemplateField.entries.toSet(),
                    calendars = calendars,
                )
            val expected =
                CalendulaPreferences(
                    eventTemplates = listOf(template),
                    recentTemplateIds = listOf("t1"),
                )
            val store = DesktopPreferencesStore(node)
            store.save(expected)
            assertEquals(expected, store.load())
            store.save(CalendulaPreferences())
            assertTrue(store.load().eventTemplates.isEmpty())
        } finally {
            node.removeNode()
            node.flush()
        }
    }
}
