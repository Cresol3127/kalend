package de.cresol.calendula.core.ical

import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventAvailability
import de.cresol.calendula.core.domain.EventDateTime
import de.cresol.calendula.core.domain.EventGuest
import de.cresol.calendula.core.domain.EventSchedule
import de.cresol.calendula.core.domain.EventStatus
import de.cresol.calendula.core.domain.EventVisibility
import de.cresol.calendula.core.domain.GuestResponse
import de.cresol.calendula.core.domain.applyGuestResponse
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class IcalendarCodecTest {
    private val codec = IcalendarCodec()

    @Test
    fun `all-day dates round trip without depending on machine timezone`() {
        val event =
            sampleEvent(
                schedule =
                    EventSchedule.AllDay(
                        LocalDate.parse("2026-11-17"),
                        LocalDate.parse("2026-11-20"),
                    ),
            )

        val encoded = codec.encode(event)
        val decoded = codec.decode(encoded, event.calendarId).single()

        assertEquals(event, decoded)
        assertTrue(encoded.contains("DTSTART;VALUE=DATE:20261117"))
        assertTrue(encoded.contains("DTEND;VALUE=DATE:20261120"))
    }

    @Test
    fun `floating date-times remain floating on round trip`() {
        val event =
            sampleEvent(
                schedule =
                    EventSchedule.Floating(
                        LocalDateTime.parse("2026-11-17T09:15:00"),
                        LocalDateTime.parse("2026-11-17T10:00:00"),
                    ),
            )

        val decoded = codec.decode(codec.encode(event), event.calendarId).single()

        assertEquals(event.schedule, decoded.schedule)
        assertTrue(decoded.schedule is EventSchedule.Floating)
    }

    @Test
    fun `zoned date-times preserve IANA timezone and daylight transition`() {
        val zone = ZoneId.of("Europe/Berlin")
        val event =
            sampleEvent(
                schedule =
                    EventSchedule.Timed(
                        ZonedDateTime.of(2026, 3, 29, 1, 30, 0, 0, zone),
                        ZonedDateTime.of(2026, 3, 29, 3, 30, 0, 0, zone),
                    ),
            )

        val encoded = codec.encode(event)
        val decoded = codec.decode(encoded, event.calendarId).single()

        assertEquals(event.schedule, decoded.schedule)
        assertTrue(encoded.contains("TZID=/Europe/Berlin"))
    }

    @Test
    fun `recurrence rules IDs and exception dates are preserved`() {
        val zone = ZoneId.of("America/New_York")
        val event =
            sampleEvent(
                schedule =
                    EventSchedule.Timed(
                        ZonedDateTime.of(2026, 11, 2, 9, 0, 0, 0, zone),
                        ZonedDateTime.of(2026, 11, 2, 10, 0, 0, 0, zone),
                    ),
            ).copy(
                recurrenceRule = "FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE",
                recurrenceId =
                    EventDateTime.Zoned(
                        ZonedDateTime.of(2026, 11, 9, 9, 0, 0, 0, zone),
                    ),
                exceptionDates =
                    listOf(
                        EventDateTime.Zoned(
                            ZonedDateTime.of(2026, 11, 11, 9, 0, 0, 0, zone),
                        ),
                    ),
            )

        val decoded = codec.decode(codec.encode(event), event.calendarId).single()

        assertEquals(event.recurrenceRule, decoded.recurrenceRule)
        assertEquals(event.recurrenceId, decoded.recurrenceId)
        assertEquals(event.exceptionDates, decoded.exceptionDates)
    }

    @Test
    fun `UTC date-times remain UTC`() {
        val event =
            sampleEvent(
                schedule =
                    EventSchedule.Timed(
                        ZonedDateTime.of(2026, 11, 17, 9, 0, 0, 0, ZoneOffset.UTC),
                        ZonedDateTime.of(2026, 11, 17, 10, 0, 0, 0, ZoneOffset.UTC),
                    ),
            )

        val decoded = codec.decode(codec.encode(event), event.calendarId).single()

        assertEquals(event.schedule, decoded.schedule)
    }

    @Test
    fun `duration-only event is decoded`() {
        val data =
            """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Calendula Desktop//EN
            BEGIN:VEVENT
            UID:duration-event
            DTSTART:20261117T090000Z
            DURATION:PT90M
            SUMMARY:Duration
            END:VEVENT
            END:VCALENDAR
            """.trimIndent()

        val decoded = codec.decode(data, "calendar").single()

        assertEquals(
            EventSchedule.Timed(
                ZonedDateTime.of(2026, 11, 17, 9, 0, 0, 0, ZoneOffset.UTC),
                ZonedDateTime.of(2026, 11, 17, 10, 30, 0, 0, ZoneOffset.UTC),
            ),
            decoded.schedule,
        )
    }

    @Test
    fun `missing timed end is rejected rather than guessed`() {
        val data =
            """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Calendula Desktop//EN
            BEGIN:VEVENT
            UID:no-end
            DTSTART:20261117T090000Z
            SUMMARY:No end
            END:VEVENT
            END:VCALENDAR
            """.trimIndent()

        assertThrows(IcalendarFormatException::class.java) {
            codec.decode(data, "calendar")
        }
    }

    @Test
    fun `missing calendar and missing UID are rejected`() {
        assertThrows(IcalendarFormatException::class.java) {
            codec.decode("not an iCalendar resource", "calendar")
        }

        val noUid =
            """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Calendula Desktop//EN
            BEGIN:VEVENT
            DTSTART;VALUE=DATE:20261117
            DTEND;VALUE=DATE:20261118
            SUMMARY:No UID
            END:VEVENT
            END:VCALENDAR
            """.trimIndent()
        assertThrows(IcalendarFormatException::class.java) {
            codec.decode(noUid, "calendar")
        }
    }

    @Test
    fun `optional more-fields properties round trip and preserve unchanged properties`() {
        val zone = ZoneId.of("Europe/Berlin")
        val event =
            sampleEvent(
                schedule =
                    EventSchedule.Timed(
                        ZonedDateTime.of(2026, 11, 26, 16, 30, 0, 0, zone),
                        ZonedDateTime.of(2026, 11, 26, 17, 0, 0, 0, zone),
                    ),
            ).copy(
                reminderMinutes = listOf(0, 15, 1440),
                availability = EventAvailability.FREE,
                status = EventStatus.TENTATIVE,
                visibility = EventVisibility.PRIVATE,
                colorArgb = 0xFF3C74C8.toInt(),
                guests =
                    listOf(
                        EventGuest(
                            email = "alex@example.test",
                            name = "Alex",
                            status = "ACCEPTED",
                            role = "REQ-PARTICIPANT",
                        ),
                        EventGuest(
                            email = "sam@example.test",
                            status = "NEEDS-ACTION",
                            role = "OPT-PARTICIPANT",
                        ),
                    ),
            )

        val encoded = codec.encode(event)
        val decoded = codec.decode(encoded, event.calendarId).single()

        assertEquals(listOf(0, 15, 1440), decoded.reminderMinutes)
        assertEquals(EventAvailability.FREE, decoded.availability)
        assertEquals(EventStatus.TENTATIVE, decoded.status)
        assertEquals(EventVisibility.PRIVATE, decoded.visibility)
        assertEquals(0xFF3C74C8.toInt(), decoded.colorArgb)
        assertEquals(event.guests, decoded.guests)

        val updatedResource =
            codec.updateResource(
                encoded,
                decoded.copy(title = "Updated title"),
            )
        val reDecoded = codec.decode(updatedResource, event.calendarId).single()
        assertEquals("Updated title", reDecoded.title)
        assertEquals(decoded.reminderMinutes, reDecoded.reminderMinutes)
        assertEquals(decoded.guests, reDecoded.guests)
    }

    @Test
    fun `guest response status and role round trip and update without touching other attendees`() {
        val event =
            sampleEvent(
                schedule =
                    EventSchedule.Timed(
                        ZonedDateTime.of(2026, 11, 26, 16, 30, 0, 0, ZoneId.of("Europe/Berlin")),
                        ZonedDateTime.of(2026, 11, 26, 17, 0, 0, 0, ZoneId.of("Europe/Berlin")),
                    ),
            ).copy(
                guests =
                    listOf(
                        EventGuest("alex@example.test", "Alex", status = "NEEDS-ACTION", role = "REQ-PARTICIPANT"),
                        EventGuest("sam@example.test", status = "ACCEPTED", role = "OPT-PARTICIPANT"),
                    ),
            )
        val encoded = codec.encode(event)
        val decoded = codec.decode(encoded, event.calendarId).single()
        assertEquals(event.guests, decoded.guests)

        val replied =
            decoded.copy(
                guests =
                    decoded.guests.orEmpty().applyGuestResponse(
                        "alex@example.test",
                        GuestResponse.TENTATIVE,
                    ),
            )
        val updated = codec.updateResource(encoded, replied)
        val reDecoded = codec.decode(updated, event.calendarId).single()
        assertEquals("TENTATIVE", reDecoded.guests?.first { it.email == "alex@example.test" }?.status)
        assertEquals("REQ-PARTICIPANT", reDecoded.guests?.first { it.email == "alex@example.test" }?.role)
        assertEquals("ACCEPTED", reDecoded.guests?.first { it.email == "sam@example.test" }?.status)
        assertEquals("OPT-PARTICIPANT", reDecoded.guests?.first { it.email == "sam@example.test" }?.role)
    }

    @Test
    fun `guest response update preserves unmodelled attendee parameters`() {
        val resource =
            """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Calendula//Test//EN
            BEGIN:VEVENT
            UID:invite-1@example.test
            DTSTAMP:20260101T100000Z
            DTSTART:20260102T100000Z
            DTEND:20260102T110000Z
            SUMMARY:Team sync
            ATTENDEE;CN=Alex;ROLE=REQ-PARTICIPANT;PARTSTAT=NEEDS-ACTION;RSVP=TRUE;CUTYPE=INDIVIDUAL;MEMBER="mailto:team@example.test":mailto:alex@example.test
            ATTENDEE;CN=Sam;ROLE=OPT-PARTICIPANT;PARTSTAT=ACCEPTED:mailto:sam@example.test
            END:VEVENT
            END:VCALENDAR
            """.trimIndent()
        val decoded = codec.decode(resource, "calendar").single()
        assertEquals(
            listOf(
                EventGuest(
                    email = "alex@example.test",
                    name = "Alex",
                    status = "NEEDS-ACTION",
                    role = "REQ-PARTICIPANT",
                ),
                EventGuest(
                    email = "sam@example.test",
                    name = "Sam",
                    status = "ACCEPTED",
                    role = "OPT-PARTICIPANT",
                ),
            ),
            decoded.guests,
        )

        val replied =
            decoded.copy(
                guests =
                    decoded.guests.orEmpty().applyGuestResponse(
                        "ALEX@example.test",
                        GuestResponse.TENTATIVE,
                    ),
            )
        val encoded = codec.updateResource(resource, replied)
        val unfolded = encoded.replace("\r\n ", "").replace("\n ", "")
        assertTrue(unfolded.contains("PARTSTAT=TENTATIVE"), unfolded)
        assertTrue(unfolded.contains("RSVP=TRUE"), unfolded)
        assertTrue(unfolded.contains("CUTYPE=INDIVIDUAL"), unfolded)
        assertTrue(unfolded.contains("MEMBER=\"mailto:team@example.test\""), unfolded)
        assertTrue(unfolded.contains("ROLE=REQ-PARTICIPANT"), unfolded)
        val reDecoded = codec.decode(encoded, "calendar").single()
        assertEquals("TENTATIVE", reDecoded.guests?.first { it.email == "alex@example.test" }?.status)
        assertEquals("REQ-PARTICIPANT", reDecoded.guests?.first { it.email == "alex@example.test" }?.role)
        assertEquals("ACCEPTED", reDecoded.guests?.first { it.email == "sam@example.test" }?.status)
    }

    @Test
    fun `multi-event calendar round trips a recurrence set`() {
        val zone = ZoneId.of("Europe/Berlin")
        val master =
            sampleEvent(
                schedule =
                    EventSchedule.Timed(
                        ZonedDateTime.of(2026, 12, 1, 9, 0, 0, 0, zone),
                        ZonedDateTime.of(2026, 12, 1, 10, 0, 0, 0, zone),
                    ),
            ).copy(
                uid = "series@example.test",
                recurrenceRule = "FREQ=DAILY;COUNT=3",
            )
        val override =
            master.copy(
                title = "Design review (moved)",
                recurrenceId =
                    EventDateTime.Zoned(
                        ZonedDateTime.of(2026, 12, 2, 11, 0, 0, 0, zone),
                    ),
                schedule =
                    EventSchedule.Timed(
                        ZonedDateTime.of(2026, 12, 2, 11, 0, 0, 0, zone),
                        ZonedDateTime.of(2026, 12, 2, 12, 0, 0, 0, zone),
                    ),
            )

        val encoded = codec.encodeCalendar(listOf(master, override))
        val decoded = codec.decode(encoded, "calendar")

        assertEquals(2, Regex("BEGIN:VEVENT").findAll(encoded).count())
        assertEquals(listOf(master, override), decoded)
    }

    @Test
    fun `empty backup is a valid empty calendar`() {
        val encoded = codec.encodeCalendar(emptyList())

        assertTrue(encoded.contains("BEGIN:VCALENDAR"))
        assertTrue(codec.decode(encoded, "calendar").isEmpty())
    }

    @Test
    fun `updating one occurrence adds an override while keeping the master untouched`() {
        val data =
            """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Example//Test//EN
            BEGIN:VEVENT
            UID:series@example.test
            DTSTART:20261102T090000Z
            DTEND:20261102T093000Z
            RRULE:FREQ=WEEKLY;COUNT=4
            SUMMARY:Standup
            X-KEEP-ME:vendor-value
            END:VEVENT
            END:VCALENDAR
            """.trimIndent()
        val master = codec.decode(data, "calendar").single()
        val occurrence = EventDateTime.Zoned(ZonedDateTime.parse("2026-11-09T09:00:00Z"))
        val updated =
            master.copy(
                title = "Moved standup",
                recurrenceId = occurrence,
                recurrenceRule = null,
                schedule =
                    EventSchedule.Timed(
                        ZonedDateTime.parse("2026-11-09T10:00:00Z"),
                        ZonedDateTime.parse("2026-11-09T10:30:00Z"),
                    ),
                sequence = master.sequence + 1,
            )

        val updatedData = codec.updateResource(data, updated)
        val decoded = codec.decode(updatedData, "calendar")

        assertEquals(2, decoded.size)
        assertEquals("Standup", decoded.single { it.recurrenceId == null }.title)
        assertEquals("Moved standup", decoded.single { it.recurrenceId != null }.title)
        assertTrue(updatedData.contains("RRULE:FREQ=WEEKLY;COUNT=4"))
        assertTrue(updatedData.contains("X-KEEP-ME:vendor-value"))
    }

    @Test
    fun `shifting the whole series also shifts recurrence ids and override schedules`() {
        val data =
            """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Example//Test//EN
            BEGIN:VEVENT
            UID:series@example.test
            DTSTART:20261102T090000Z
            DTEND:20261102T093000Z
            RRULE:FREQ=WEEKLY;COUNT=4
            SUMMARY:Standup
            X-KEEP-ME:vendor-value
            END:VEVENT
            BEGIN:VEVENT
            UID:series@example.test
            RECURRENCE-ID:20261109T090000Z
            DTSTART:20261109T100000Z
            DTEND:20261109T103000Z
            SUMMARY:Moved standup
            END:VEVENT
            END:VCALENDAR
            """.trimIndent()
        val master = codec.decode(data, "calendar").single { it.recurrenceId == null }
        val shifted =
            master.copy(
                schedule =
                    EventSchedule.Timed(
                        ZonedDateTime.parse("2026-11-02T10:00:00Z"),
                        ZonedDateTime.parse("2026-11-02T10:30:00Z"),
                    ),
            )

        val updatedData = codec.updateResource(data, shifted)
        val decoded = codec.decode(updatedData, "calendar")

        assertEquals(2, decoded.size)
        assertEquals(
            EventDateTime.Zoned(ZonedDateTime.parse("2026-11-09T10:00:00Z")),
            decoded.single { it.recurrenceId != null }.recurrenceId,
        )
        assertEquals(
            EventSchedule.Timed(
                ZonedDateTime.parse("2026-11-09T11:00:00Z"),
                ZonedDateTime.parse("2026-11-09T11:30:00Z"),
            ),
            decoded.single { it.recurrenceId != null }.schedule,
        )
        assertTrue(updatedData.contains("X-KEEP-ME:vendor-value"))
    }

    @Test
    fun `editing the series rule prunes overrides the new rule no longer generates`() {
        val data =
            """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Example//Test//EN
            BEGIN:VEVENT
            UID:series@example.test
            DTSTART:20261102T090000Z
            DTEND:20261102T093000Z
            RRULE:FREQ=WEEKLY;COUNT=4
            SUMMARY:Standup
            X-KEEP-ME:vendor-value
            END:VEVENT
            BEGIN:VEVENT
            UID:series@example.test
            RECURRENCE-ID:20261109T090000Z
            DTSTART:20261109T100000Z
            DTEND:20261109T103000Z
            SUMMARY:Moved standup
            END:VEVENT
            END:VCALENDAR
            """.trimIndent()
        val master = codec.decode(data, "calendar").single { it.recurrenceId == null }

        val updatedData =
            codec.updateResource(
                data,
                master.copy(recurrenceRule = "FREQ=DAILY;COUNT=1"),
            )
        val decoded = codec.decode(updatedData, "calendar")

        assertEquals(1, decoded.size)
        assertEquals("FREQ=DAILY;COUNT=1", decoded.single().recurrenceRule)
        assertTrue(updatedData.contains("X-KEEP-ME:vendor-value"))
    }

    @Test
    fun `age title property round trips and updates while preserving unknown properties`() {
        val data =
            """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Example//Test//EN
            BEGIN:VEVENT
            UID:contact-birthday:jane@calendula
            DTSTART;VALUE=DATE:19900503
            DTEND;VALUE=DATE:19900504
            RRULE:FREQ=YEARLY
            SUMMARY:Jane's birthday (1990)
            X-KEEP-ME:vendor-value
            END:VEVENT
            END:VCALENDAR
            """.trimIndent()
        val original = codec.decode(data, "calendar").single()
        assertEquals(null, original.ageTitle)

        val withAge = original.copy(ageTitle = "1990:Jane's birthday (1990, {age})")
        val encoded = codec.updateResource(data, withAge)
        val decoded = codec.decode(encoded, "calendar").single()

        assertEquals("1990:Jane's birthday (1990, {age})", decoded.ageTitle)
        assertTrue(encoded.contains("X-KEEP-ME:vendor-value"))
        assertTrue(encoded.contains("X-CALENDULA-AGE-TITLE"))

        val cleared = codec.updateResource(encoded, decoded.copy(ageTitle = null))
        val decodedCleared = codec.decode(cleared, "calendar").single()
        assertEquals(null, decodedCleared.ageTitle)
        assertTrue(cleared.contains("X-KEEP-ME:vendor-value"))
    }

    private fun sampleEvent(schedule: EventSchedule) =
        CalendarEvent(
            uid = "event-123@example.test",
            calendarId = "calendar",
            title = "Design review",
            schedule = schedule,
            description = "Bring the latest mockups.",
            location = "Studio",
        )
}
