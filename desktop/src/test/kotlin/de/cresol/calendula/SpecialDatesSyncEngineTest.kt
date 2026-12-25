package de.cresol.calendula

import de.cresol.calendula.core.contacts.SpecialDateType
import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventSchedule
import de.cresol.calendula.core.ical.IcalendarCodec
import de.cresol.calendula.core.storage.SqliteCalendarStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate

class SpecialDatesSyncEngineTest {
    @TempDir
    lateinit var temporaryDirectory: Path

    private val codec = IcalendarCodec()

    @Test
    fun `sync creates one local calendar per type with yearly managed events`() {
        val source = writeVCard("friends.vcf", sampleVCard())
        val before = Files.readAllBytes(source)
        val (session, store) = newSession()
        try {
            val prefs =
                CalendulaPreferences(
                    specialDatesEnabled = true,
                    specialDatesVcardPaths = listOf(source.toString()),
                )
            val engine = SpecialDatesSyncEngine(session)
            val outcome = engine.sync(prefs, nowMillis = 1_700_000_000_000L)

            assertNull(outcome.error)
            assertEquals(1_700_000_000_000L, outcome.preferences.specialDatesLastRunMillis)
            assertNull(outcome.preferences.specialDatesLastStatus)
            assertTrue(outcome.syncedCount >= 4)
            val calendars = outcome.snapshot.calendars.filter { it.isLocal }
            assertEquals(3, calendars.size)
            val birthdayCalendar = calendars.single { it.displayName == "Birthdays" }
            assertEquals("#9455B8", birthdayCalendar.colorHex)
            assertEquals(
                birthdayCalendar.id,
                outcome.preferences.specialDatesCalendarIds[SpecialDateType.Birthday],
            )
            assertEquals(
                listOf(0, 10_080),
                outcome.preferences.perCalendarAllDayReminderOverride[birthdayCalendar.id],
            )

            val janeBirthday =
                outcome.snapshot.events.single {
                    it.uid == "contact-birthday:contact-jane@calendula"
                }
            assertEquals("Jane Doe's birthday (1990)", janeBirthday.title)
            assertEquals(
                EventSchedule.AllDay(LocalDate.of(1990, 5, 3), LocalDate.of(1990, 5, 4)),
                janeBirthday.schedule,
            )
            assertEquals("FREQ=YEARLY", janeBirthday.recurrenceRule)
            assertEquals(listOf(0, 10_080), janeBirthday.reminderMinutes)
            assertNull(janeBirthday.ageTitle)
            assertEquals(
                de.cresol.calendula.core.domain.EventAvailability.FREE,
                janeBirthday.availability,
            )
            assertEquals(
                "Jane Doe's birthday (1990)",
                janeBirthday.displayTitleForOccurrence(LocalDate.of(2026, 5, 3)),
            )

            val anniversary =
                outcome.snapshot.events.single {
                    it.uid == "contact-anniversary:contact-jane@calendula"
                }
            assertEquals("Jane Doe's anniversary", anniversary.title)
            assertNull(anniversary.ageTitle)
            assertEquals(LocalDate.of(1972, 6, 1), (anniversary.schedule as EventSchedule.AllDay).startDate)

            val leap =
                outcome.snapshot.events.single {
                    it.uid == "contact-birthday:contact-lea@calendula"
                }
            assertEquals(
                EventSchedule.AllDay(LocalDate.of(1972, 2, 29), LocalDate.of(1972, 3, 1)),
                leap.schedule,
            )
            assertTrue(Files.readAllBytes(source).contentEquals(before))
            assertTrue(outcome.snapshot.events.all { it.calendarId in calendars.map { c -> c.id } })
            // No remote outbox entries are created for the mirror.
            assertTrue(store.pendingOutbox().isEmpty())
        } finally {
            session.close()
        }
    }

    @Test
    fun `second sync is idempotent and keeps user edits and unknown properties`() {
        val source = writeVCard("friends.vcf", sampleVCard())
        val (session, store) = newSession()
        try {
            val prefs =
                CalendulaPreferences(
                    specialDatesEnabled = true,
                    specialDatesVcardPaths = listOf(source.toString()),
                )
            val engine = SpecialDatesSyncEngine(session)
            val first = engine.sync(prefs, nowMillis = 100L)
            val jane =
                first.snapshot.events.single {
                    it.uid == "contact-birthday:contact-jane@calendula"
                }
            val resourceBefore =
                store.resources(jane.calendarId).single { resource ->
                    codec
                        .decode(resource.calendarData, jane.calendarId, resource.etag)
                        .any { it.uid == jane.uid }
                }
            val taggedResource =
                resourceBefore.copy(
                    etag = "\"local-tagged\"",
                    calendarData =
                        resourceBefore.calendarData.replace(
                            "END:VEVENT",
                            "X-KEEP-ME:keep\r\nEND:VEVENT",
                        ),
                )
            store.saveLocalResource(jane.calendarId, taggedResource)
            val tagged =
                session
                    .cachedSnapshot()
                    .events
                    .single { it.uid == jane.uid }
            session.updateEvent(
                tagged,
                tagged.copy(
                    description = "Bring cake",
                    location = "Home",
                    reminderMinutes = listOf(60),
                ),
            )

            val second = engine.sync(first.preferences, nowMillis = 200L)
            assertEquals(0, second.syncedCount)
            val after =
                second.snapshot.events.single {
                    it.uid == "contact-birthday:contact-jane@calendula"
                }
            assertEquals("Bring cake", after.description)
            assertEquals("Home", after.location)
            assertEquals(listOf(60), after.reminderMinutes)
            val resourceAfter =
                store.resources(after.calendarId).single { resource ->
                    codec
                        .decode(resource.calendarData, after.calendarId, resource.etag)
                        .any { it.uid == after.uid }
                }
            assertTrue(resourceAfter.calendarData.contains("X-KEEP-ME:keep"))
            assertFalse(resourceAfter.calendarData == resourceBefore.calendarData)
        } finally {
            session.close()
        }
    }

    @Test
    fun `renamed contact updates managed fields while preserving custom template and unknown data`() {
        val source = writeVCard("friends.vcf", sampleVCard())
        val (session, store) = newSession()
        try {
            val prefs =
                CalendulaPreferences(
                    specialDatesEnabled = true,
                    specialDatesTypes = setOf(SpecialDateType.Custom),
                    specialDatesTitleTemplates =
                        mapOf(SpecialDateType.Custom to "{name} – {label} ({age})"),
                    specialDatesVcardPaths = listOf(source.toString()),
                )
            val engine = SpecialDatesSyncEngine(session)
            val first = engine.sync(prefs)
            val graduation =
                first.snapshot.events.single {
                    it.uid == "contact-custom:contact-jane:graduation@calendula"
                }
            assertEquals("Jane Doe – Graduation", graduation.title)
            assertNull(graduation.ageTitle)
            // Graduation is yearless in the sample; switch it to a dated custom event for age.
            writeVCard(
                "friends.vcf",
                sampleVCard()
                    .replace(
                        "item2.X-ABDATE;VALUE=DATE:--09-20",
                        "item2.X-ABDATE;VALUE=DATE:2020-09-20",
                    ).replace("FN:Jane Doe", "FN:Jane Smith"),
            )
            val second = engine.sync(first.preferences)
            val updated =
                second.snapshot.events.single {
                    it.uid == "contact-custom:contact-jane:graduation@calendula"
                }
            assertEquals("Jane Smith – Graduation", updated.title)
            assertEquals("2020:Jane Smith – Graduation ({age})", updated.ageTitle)
            assertEquals(
                "Jane Smith – Graduation (6)",
                updated.displayTitleForOccurrence(LocalDate.of(2026, 9, 20)),
            )
        } finally {
            session.close()
        }
    }

    @Test
    fun `removing contact dates deletes only managed events and disabled types delete their calendars`() {
        val source = writeVCard("friends.vcf", sampleVCard())
        val (session, store) = newSession()
        try {
            val engine = SpecialDatesSyncEngine(session)
            val prefs =
                CalendulaPreferences(
                    specialDatesEnabled = true,
                    specialDatesVcardPaths = listOf(source.toString()),
                )
            val first = engine.sync(prefs)
            val birthdayCalendarId = first.preferences.specialDatesCalendarIds.getValue(SpecialDateType.Birthday)
            session.createEvent(
                CalendarEvent(
                    uid = "user-event@calendula",
                    calendarId = birthdayCalendarId,
                    title = "My own event",
                    schedule = EventSchedule.AllDay(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2)),
                ),
            )
            writeVCard(
                "friends.vcf",
                """
                BEGIN:VCARD
                VERSION:4.0
                UID:contact-jane
                FN:Jane Doe
                BDAY:1990-05-03
                END:VCARD
                """.trimIndent(),
            )
            val reduced = engine.sync(first.preferences)
            assertEquals(
                setOf("contact-birthday:contact-jane@calendula", "user-event@calendula"),
                reduced.snapshot.events
                    .filter { it.calendarId == birthdayCalendarId }
                    .map { it.uid }
                    .toSet(),
            )
            assertEquals(0, reduced.snapshot.events.count { it.uid.startsWith("contact-anniversary:") })
            assertEquals(0, reduced.snapshot.events.count { it.uid.startsWith("contact-custom:") })

            val disabled =
                engine.sync(
                    reduced.preferences.copy(
                        specialDatesTypes = setOf(SpecialDateType.Birthday),
                    ),
                )
            assertTrue(disabled.snapshot.calendars.none { it.displayName == "Anniversaries" })
            assertTrue(disabled.snapshot.calendars.none { it.displayName == "Special dates" })
            assertNull(disabled.preferences.specialDatesCalendarIds[SpecialDateType.Anniversary])
            assertNotNull(
                disabled.snapshot.calendars.singleOrNull { it.id == birthdayCalendarId },
            )
            // Turning the feature off tears down managed calendars and their events.
            val off = engine.sync(disabled.preferences.copy(specialDatesEnabled = false))
            assertTrue(off.preferences.specialDatesCalendarIds.isEmpty())
            assertTrue(off.snapshot.calendars.isEmpty())
        } finally {
            session.close()
        }
    }

    @Test
    fun `missing vCard source is reported without failing the sync`() {
        val (session, _) = newSession()
        try {
            val missing = temporaryDirectory.resolve("missing.vcf").toString()
            val engine = SpecialDatesSyncEngine(session)
            val outcome =
                engine.sync(
                    CalendulaPreferences(
                        specialDatesEnabled = true,
                        specialDatesVcardPaths = listOf(missing),
                    ),
                )
            assertEquals("Could not read missing.vcf", outcome.error)
            assertEquals(outcome.error, outcome.preferences.specialDatesLastStatus)
            assertEquals(3, outcome.snapshot.calendars.size)
            assertTrue(outcome.snapshot.events.isEmpty())
        } finally {
            session.close()
        }
    }

    @Test
    fun `show year off hides years and ages and reminders apply to existing managed events`() {
        val source = writeVCard("friends.vcf", sampleVCard())
        val (session, _) = newSession()
        try {
            val engine = SpecialDatesSyncEngine(session)
            val first =
                engine.sync(
                    CalendulaPreferences(
                        specialDatesEnabled = true,
                        specialDatesShowYear = false,
                        specialDatesVcardPaths = listOf(source.toString()),
                    ),
                )
            val jane =
                first.snapshot.events.single {
                    it.uid == "contact-birthday:contact-jane@calendula"
                }
            assertEquals("Jane Doe's birthday", jane.title)
            assertNull(jane.ageTitle)

            val reminded =
                engine.applyReminders(
                    SpecialDateType.Birthday,
                    listOf(0, 1440),
                    first.preferences,
                )
            val after =
                reminded.snapshot.events.single {
                    it.uid == "contact-birthday:contact-jane@calendula"
                }
            assertEquals(listOf(0, 1440), after.reminderMinutes)
            assertEquals(
                listOf(0, 1440),
                reminded.preferences.perCalendarAllDayReminderOverride[
                    first.preferences.specialDatesCalendarIds.getValue(SpecialDateType.Birthday),
                ],
            )
        } finally {
            session.close()
        }
    }

    private fun sampleVCard(): String =
        """
        BEGIN:VCARD
        VERSION:4.0
        UID:contact-jane
        FN:Jane Doe
        BDAY:1990-05-03
        ANNIVERSARY:--06-01
        item1.X-ABDATE;VALUE=DATE:--07-04
        item1.X-ABLABEL:_${'$'}!<Wedding>!${'$'}_
        item2.X-ABDATE;VALUE=DATE:--09-20
        item2.X-ABLABEL:Graduation
        END:VCARD
        BEGIN:VCARD
        VERSION:4.0
        UID:contact-lea
        FN:Lea
        BDAY:--02-29
        END:VCARD
        """.trimIndent()

    private fun writeVCard(
        name: String,
        content: String,
    ): Path {
        val path = temporaryDirectory.resolve(name)
        Files.writeString(path, content)
        return path
    }

    private fun newSession(): Pair<DesktopCalendarSession, SqliteCalendarStore> {
        val store = SqliteCalendarStore(temporaryDirectory.resolve("special-dates.sqlite"))
        val session =
            DesktopCalendarSession(
                account =
                    CalDavAccountConfiguration(
                        serviceUrl = "http://127.0.0.1:5232/",
                        username = "",
                        hasSavedPassword = false,
                    ),
                credentialProvider = { null },
                store = store,
                codec = codec,
            )
        return session to store
    }
}
