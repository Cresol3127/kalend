package de.cresol.calendula

import com.sun.net.httpserver.HttpServer
import de.cresol.calendula.core.caldav.CalDavCalendar
import de.cresol.calendula.core.caldav.CalDavObject
import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventDateTime
import de.cresol.calendula.core.domain.EventSchedule
import de.cresol.calendula.core.domain.RecurrenceEditScope
import de.cresol.calendula.core.ical.IcalendarCodec
import de.cresol.calendula.core.storage.OutboxCommand
import de.cresol.calendula.core.storage.SqliteCalendarStore
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DesktopCalendarSessionTest {
    @TempDir
    lateinit var temporaryDirectory: Path

    private val codec = IcalendarCodec()

    @Test
    fun `complete event edits are queued against the original ETag`() {
        val calendar = testCalendar()
        val resource = testResource(calendar, "\"revision-1\"", originalEvent(calendar.id))
        val store = SqliteCalendarStore(temporaryDirectory.resolve("calendar.sqlite"))
        store.saveCalendar(calendar)
        store.saveRemoteResource(calendar.id, resource)
        val session = testSession(store)

        try {
            val original = session.cachedSnapshot().events.single()
            val updated =
                original.copy(
                    title = "Updated meeting",
                    description = "Updated notes",
                    location = "Library",
                    schedule =
                        EventSchedule.Timed(
                            ZonedDateTime.parse("2026-11-18T11:00:00+01:00[Europe/Berlin]"),
                            ZonedDateTime.parse("2026-11-18T12:00:00+01:00[Europe/Berlin]"),
                        ),
                    sequence = original.sequence + 1,
                )

            session.updateEvent(original, updated)

            val pending = store.pendingOutbox().single()
            val command = pending.command as OutboxCommand.Update
            assertEquals(updated, command.event)
            assertEquals("\"revision-1\"", command.baseResource.etag)
            assertEquals(resource.href, command.baseResource.href)
        } finally {
            session.close()
        }
    }

    @Test
    fun `stale editor snapshot is rejected after cache refresh`() {
        val calendar = testCalendar()
        val firstResource = testResource(calendar, "\"revision-1\"", originalEvent(calendar.id))
        val store = SqliteCalendarStore(temporaryDirectory.resolve("stale.sqlite"))
        store.saveCalendar(calendar)
        store.saveRemoteResource(calendar.id, firstResource)
        val session = testSession(store)

        try {
            val original = session.cachedSnapshot().events.single()
            val latestResource =
                testResource(
                    calendar,
                    "\"revision-2\"",
                    originalEvent(calendar.id).copy(title = "Changed on server"),
                )
            store.replaceRemoteSnapshot(calendar.id, listOf(latestResource))

            assertThrows(IllegalStateException::class.java) {
                session.updateEvent(original, original.copy(title = "My edit"))
            }
            assertTrue(store.pendingOutbox().isEmpty())
        } finally {
            session.close()
        }
    }

    @Test
    fun `writable user calendars prefer Official as default while read-only collections reject writes`() {
        val official =
            CalDavCalendar(
                href = "http://127.0.0.1:5232/collection-root/cresol/official/".toHttpUrl(),
                displayName = "Official",
                description = null,
                colorHex = "#C89217FF",
                writable = true,
            )
        val formula1 =
            CalDavCalendar(
                href = "http://127.0.0.1:5232/collection-root/cresol/f1/".toHttpUrl(),
                displayName = "Formula 1",
                description = null,
                colorHex = "#CF263FFF",
                writable = true,
            )
        val subscribed =
            CalDavCalendar(
                href = "http://127.0.0.1:5232/collection-root/cresol/holidays/".toHttpUrl(),
                displayName = "Holidays",
                description = null,
                writable = false,
            )
        val store = SqliteCalendarStore(temporaryDirectory.resolve("multi-cal.sqlite"))
        store.saveCalendar(formula1)
        store.saveCalendar(official)
        store.saveCalendar(subscribed)
        val session = testSession(store)

        try {
            val snapshot = session.cachedSnapshot()
            assertEquals(official.id, snapshot.writableCalendarId)
            assertEquals(setOf(official.id, formula1.id), snapshot.writableCalendarIds)
            assertThrows(IllegalArgumentException::class.java) {
                session.createEvent(originalEvent(subscribed.id))
            }
        } finally {
            session.close()
        }
    }

    @Test
    fun `deleting an override keeps the recurring master and unmodelled data`() {
        val calendar = testCalendar()
        val recurringData =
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
        val resource =
            CalDavObject(
                href =
                    calendar.href
                        .newBuilder()
                        .addPathSegment("series.ics")
                        .build(),
                etag = "\"revision-1\"",
                calendarData = recurringData,
            )
        val store = SqliteCalendarStore(temporaryDirectory.resolve("delete-override.sqlite"))
        store.saveCalendar(calendar)
        store.saveRemoteResource(calendar.id, resource)
        val session = testSession(store)
        try {
            val override = session.cachedSnapshot().events.single { it.recurrenceId != null }
            session.deleteEvent(override)

            val pending = store.pendingOutbox().single()
            assertTrue(pending.command is OutboxCommand.Update)
            val command = pending.command as OutboxCommand.Update
            assertEquals(resource, command.baseResource)
            assertTrue(command.event.exceptionDates.any { it == override.recurrenceId })
            val updatedData = codec.updateResource(resource.calendarData, command.event)
            assertTrue(updatedData.contains("X-KEEP-ME:vendor-value"))
            assertTrue(updatedData.contains("RRULE:FREQ=WEEKLY;COUNT=4"))
            assertTrue(updatedData.contains("EXDATE"))
            val remaining = codec.decode(updatedData, calendar.id)
            assertEquals(listOf("Standup"), remaining.map { it.title })
            assertEquals(listOf("Standup"), session.cachedSnapshot().events.map { it.title })
        } finally {
            session.close()
        }
    }

    @Test
    fun `deleting a single occurrence adds an EXDATE instead of removing the series`() {
        val calendar = testCalendar()
        val recurringData =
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
        val resource =
            CalDavObject(
                href =
                    calendar.href
                        .newBuilder()
                        .addPathSegment("series.ics")
                        .build(),
                etag = "\"revision-1\"",
                calendarData = recurringData,
            )
        val store = SqliteCalendarStore(temporaryDirectory.resolve("delete-occurrence.sqlite"))
        store.saveCalendar(calendar)
        store.saveRemoteResource(calendar.id, resource)
        val session = testSession(store)
        try {
            val master = session.cachedSnapshot().events.single()
            val occurrence =
                EventDateTime.Zoned(ZonedDateTime.parse("2026-11-09T09:00:00Z"))
            session.deleteOccurrence(master, occurrence)

            val pending = store.pendingOutbox().single()
            assertTrue(pending.command is OutboxCommand.Update)
            val command = pending.command as OutboxCommand.Update
            assertTrue(occurrence in command.event.exceptionDates)
            val updatedData = codec.updateResource(resource.calendarData, command.event)
            assertTrue(updatedData.contains("X-KEEP-ME:vendor-value"))
            assertTrue(updatedData.contains("RRULE:FREQ=WEEKLY;COUNT=4"))
            val remaining = codec.decode(updatedData, calendar.id)
            assertTrue(remaining.single().exceptionDates.contains(occurrence))
        } finally {
            session.close()
        }
    }

    @Test
    fun `editing one occurrence queues an override that preserves the master resource`() {
        val calendar = testCalendar()
        val recurringData =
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
        val resource =
            CalDavObject(
                href =
                    calendar.href
                        .newBuilder()
                        .addPathSegment("series.ics")
                        .build(),
                etag = "\"revision-1\"",
                calendarData = recurringData,
            )
        val store = SqliteCalendarStore(temporaryDirectory.resolve("edit-occurrence.sqlite"))
        store.saveCalendar(calendar)
        store.saveRemoteResource(calendar.id, resource)
        val session = testSession(store)
        try {
            val master = session.cachedSnapshot().events.single()
            val occurrence = EventDateTime.Zoned(ZonedDateTime.parse("2026-11-09T09:00:00Z"))
            val updated =
                master.copy(
                    title = "Moved standup",
                    schedule =
                        EventSchedule.Timed(
                            ZonedDateTime.parse("2026-11-09T10:00:00Z"),
                            ZonedDateTime.parse("2026-11-09T10:30:00Z"),
                        ),
                    sequence = master.sequence + 1,
                )

            session.updateOccurrence(master, occurrence, updated)

            val command = store.pendingOutbox().single().command as OutboxCommand.Update
            assertEquals(resource, command.baseResource)
            assertEquals(occurrence, command.event.recurrenceId)
            assertEquals(null, command.event.recurrenceRule)
            val updatedData = codec.updateResource(resource.calendarData, command.event)
            assertTrue(updatedData.contains("X-KEEP-ME:vendor-value"))
            assertTrue(updatedData.contains("RRULE:FREQ=WEEKLY;COUNT=4"))
            val decoded = codec.decode(updatedData, calendar.id)
            assertEquals(setOf("Standup", "Moved standup"), decoded.map { it.title }.toSet())
            val cached = session.cachedSnapshot().events
            assertEquals(setOf("Standup", "Moved standup"), cached.map { it.title }.toSet())
            assertEquals(
                occurrence,
                cached.single { it.title == "Moved standup" }.recurrenceId,
            )
        } finally {
            session.close()
        }
    }

    @Test
    fun `deleting this and following truncates the rule in the existing resource`() {
        val calendar = testCalendar()
        val recurringData =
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
        val resource =
            CalDavObject(
                href =
                    calendar.href
                        .newBuilder()
                        .addPathSegment("series.ics")
                        .build(),
                etag = "\"revision-1\"",
                calendarData = recurringData,
            )
        val store = SqliteCalendarStore(temporaryDirectory.resolve("delete-following.sqlite"))
        store.saveCalendar(calendar)
        store.saveRemoteResource(calendar.id, resource)
        val session = testSession(store)
        try {
            val master = session.cachedSnapshot().events.single()
            val cutoff = EventDateTime.Zoned(ZonedDateTime.parse("2026-11-09T09:00:00Z"))

            session.deleteEvent(master, cutoff, RecurrenceEditScope.THIS_AND_FOLLOWING)

            val command = store.pendingOutbox().single().command as OutboxCommand.Update
            assertEquals("FREQ=WEEKLY;UNTIL=20261109T085959Z", command.event.recurrenceRule)
            val updatedData = codec.updateResource(resource.calendarData, command.event)
            assertTrue(updatedData.contains("RRULE:FREQ=WEEKLY;UNTIL=20261109T085959Z"))
            assertTrue(updatedData.contains("X-KEEP-ME:vendor-value"))
            val remaining = codec.decode(updatedData, calendar.id).single()
            assertEquals("Standup", remaining.title)
        } finally {
            session.close()
        }
    }

    @Test
    fun `deleting the entire recurring series queues one conditional delete`() {
        val calendar = testCalendar()
        val master =
            originalEvent(calendar.id).copy(
                uid = "series@example.test",
                recurrenceRule = "FREQ=DAILY;COUNT=3",
            )
        val resource = testResource(calendar, "\"revision-1\"", master)
        val store = SqliteCalendarStore(temporaryDirectory.resolve("delete-series.sqlite"))
        store.saveCalendar(calendar)
        store.saveRemoteResource(calendar.id, resource)
        val session = testSession(store)
        try {
            val cached = session.cachedSnapshot().events.single()
            session.deleteEvent(
                cached,
                EventDateTime.Zoned(ZonedDateTime.parse("2026-11-19T08:00:00Z")),
                RecurrenceEditScope.ENTIRE_SERIES,
            )

            val command = store.pendingOutbox().single().command as OutboxCommand.Delete
            assertEquals(resource, command.baseResource)
            assertEquals(cached.uid, command.event.uid)
        } finally {
            session.close()
        }
    }

    @Test
    fun `editing the whole series from one occurrence shifts the master schedule`() {
        val calendar = testCalendar()
        val recurringData =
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
        val resource =
            CalDavObject(
                href =
                    calendar.href
                        .newBuilder()
                        .addPathSegment("series.ics")
                        .build(),
                etag = "\"revision-1\"",
                calendarData = recurringData,
            )
        val store = SqliteCalendarStore(temporaryDirectory.resolve("edit-series.sqlite"))
        store.saveCalendar(calendar)
        store.saveRemoteResource(calendar.id, resource)
        val session = testSession(store)
        try {
            val master = session.cachedSnapshot().events.single()
            val occurrence = EventDateTime.Zoned(ZonedDateTime.parse("2026-11-09T09:00:00Z"))
            val updated =
                master.copy(
                    title = "Renamed series",
                    schedule =
                        EventSchedule.Timed(
                            ZonedDateTime.parse("2026-11-09T10:00:00Z"),
                            ZonedDateTime.parse("2026-11-09T10:30:00Z"),
                        ),
                    sequence = master.sequence + 1,
                )

            session.updateSeries(master, occurrence, updated)

            val command = store.pendingOutbox().single().command as OutboxCommand.Update
            assertEquals(resource, command.baseResource)
            assertEquals("Renamed series", command.event.title)
            assertEquals("FREQ=WEEKLY;COUNT=4", command.event.recurrenceRule)
            assertEquals(
                EventSchedule.Timed(
                    ZonedDateTime.parse("2026-11-02T10:00:00Z"),
                    ZonedDateTime.parse("2026-11-02T10:30:00Z"),
                ),
                command.event.schedule,
            )
        } finally {
            session.close()
        }
    }

    @Test
    fun `editing this and following splits the series and shifts later overrides`() {
        withServer { baseUrl, requests, respond ->
            respond { request ->
                if (request.method == "PUT") {
                    TestResponse(201, headers = mapOf("ETag" to "\"new-series-1\""))
                } else {
                    TestResponse(404)
                }
            }
            val calendar =
                testCalendar().copy(
                    href =
                        baseUrl
                            .newBuilder()
                            .encodedPath("/collection-root/cresol/split/")
                            .build(),
                    displayName = "Split",
                )
            val recurringData =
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
                RECURRENCE-ID:20261116T090000Z
                DTSTART:20261116T100000Z
                DTEND:20261116T103000Z
                SUMMARY:Override later
                END:VEVENT
                END:VCALENDAR
                """.trimIndent()
            val resource =
                CalDavObject(
                    href =
                        calendar.href
                            .newBuilder()
                            .addPathSegment("series.ics")
                            .build(),
                    etag = "\"revision-1\"",
                    calendarData = recurringData,
                )
            val store = SqliteCalendarStore(temporaryDirectory.resolve("split-series.sqlite"))
            store.saveCalendar(calendar)
            store.saveRemoteResource(calendar.id, resource)
            val session =
                DesktopCalendarSession(
                    account =
                        CalDavAccountConfiguration(
                            serviceUrl = baseUrl.toString(),
                            username = "",
                            hasSavedPassword = false,
                        ),
                    credentialProvider = { null },
                    store = store,
                    codec = codec,
                )
            try {
                val master = session.cachedSnapshot().events.single { it.recurrenceId == null }
                val cutoff = EventDateTime.Zoned(ZonedDateTime.parse("2026-11-09T09:00:00Z"))
                val updated =
                    master.copy(
                        title = "New tail",
                        schedule =
                            EventSchedule.Timed(
                                ZonedDateTime.parse("2026-11-09T10:00:00Z"),
                                ZonedDateTime.parse("2026-11-09T10:30:00Z"),
                            ),
                        recurrenceRule = "FREQ=WEEKLY;COUNT=2",
                        sequence = master.sequence + 1,
                    )

                runBlocking { session.updateFromOccurrence(master, cutoff, updated) }

                val put = requests.single()
                assertEquals("PUT", put.method)
                assertTrue(put.body.contains("SUMMARY:New tail"))
                assertTrue(put.body.contains("SUMMARY:Override later"))
                assertTrue(put.body.contains("RRULE:FREQ=WEEKLY;COUNT=2"))
                assertTrue(put.body.contains("RECURRENCE-ID:20261116T100000Z"))
                assertTrue(put.body.contains("DTSTART:20261116T110000Z"))
                val pending = store.pendingOutbox().single().command as OutboxCommand.Update
                assertEquals(resource, pending.baseResource)
                assertEquals(
                    "FREQ=WEEKLY;UNTIL=20261109T085959Z",
                    pending.event.recurrenceRule,
                )
                val oldData = codec.updateResource(resource.calendarData, pending.event)
                assertEquals(listOf("Standup"), codec.decode(oldData, calendar.id).map { it.title })
                assertTrue(oldData.contains("X-KEEP-ME:vendor-value"))
                val events = session.cachedSnapshot().events
                assertEquals(
                    setOf("Standup", "New tail", "Override later"),
                    events.map { it.title }.toSet(),
                )
            } finally {
                session.close()
            }
        }
    }

    @Test
    fun `moving a recurring event preserves overrides and unmodelled data`() {
        withServer { baseUrl, requests, respond ->
            respond { request ->
                if (request.method == "PUT") {
                    TestResponse(201, headers = mapOf("ETag" to "\"moved-1\""))
                } else {
                    TestResponse(404)
                }
            }
            val source =
                testCalendar().copy(
                    href =
                        baseUrl
                            .newBuilder()
                            .encodedPath("/collection-root/cresol/source/")
                            .build(),
                    displayName = "Source",
                )
            val target =
                testCalendar().copy(
                    href =
                        baseUrl
                            .newBuilder()
                            .encodedPath("/collection-root/cresol/target/")
                            .build(),
                    displayName = "Target",
                )
            val recurringData =
                """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//Example//Test//EN
                BEGIN:VEVENT
                UID:move-series@example.test
                DTSTART:20261102T090000Z
                DTEND:20261102T093000Z
                RRULE:FREQ=WEEKLY;COUNT=4
                SUMMARY:Standup
                X-KEEP-ME:vendor-value
                END:VEVENT
                BEGIN:VEVENT
                UID:move-series@example.test
                RECURRENCE-ID:20261109T090000Z
                DTSTART:20261109T100000Z
                DTEND:20261109T103000Z
                SUMMARY:Moved standup
                END:VEVENT
                END:VCALENDAR
                """.trimIndent()
            val sourceResource =
                CalDavObject(
                    href =
                        source.href
                            .newBuilder()
                            .addPathSegment("series.ics")
                            .build(),
                    etag = "\"source-1\"",
                    calendarData = recurringData,
                )
            val store = SqliteCalendarStore(temporaryDirectory.resolve("move-preserve.sqlite"))
            store.saveCalendar(source)
            store.saveCalendar(target)
            store.saveRemoteResource(source.id, sourceResource)
            val session =
                DesktopCalendarSession(
                    account =
                        CalDavAccountConfiguration(
                            serviceUrl = baseUrl.toString(),
                            username = "",
                            hasSavedPassword = false,
                        ),
                    credentialProvider = { null },
                    store = store,
                    codec = codec,
                )
            try {
                val master =
                    session
                        .cachedSnapshot()
                        .events
                        .single { it.calendarId == source.id && it.recurrenceId == null }
                runBlocking {
                    session.moveEvent(master, master.copy(calendarId = target.id, title = "Renamed standup"))
                }

                val put = requests.single()
                assertEquals("PUT", put.method)
                assertTrue(put.path.startsWith(target.href.encodedPath))
                assertTrue(put.body.contains("X-KEEP-ME:vendor-value"))
                assertTrue(put.body.contains("RECURRENCE-ID:20261109T090000Z"))
                assertTrue(put.body.contains("SUMMARY:Renamed standup"))
                assertTrue(put.body.contains("SUMMARY:Moved standup"))
                val snapshot = session.cachedSnapshot()
                assertEquals(
                    setOf("Renamed standup", "Moved standup"),
                    snapshot.events
                        .filter { it.calendarId == target.id }
                        .map { it.title }
                        .toSet(),
                )
                assertTrue(snapshot.events.none { it.calendarId == source.id })
                assertTrue(store.allOutbox().single().command is OutboxCommand.Delete)
            } finally {
                session.close()
            }
        }
    }

    @Test
    fun `failed move create keeps the source event and queues no delete`() {
        withServer { baseUrl, _, respond ->
            respond { TestResponse(500) }
            val source =
                testCalendar().copy(
                    href =
                        baseUrl
                            .newBuilder()
                            .encodedPath("/collection-root/cresol/source/")
                            .build(),
                    displayName = "Source",
                )
            val target =
                testCalendar().copy(
                    href =
                        baseUrl
                            .newBuilder()
                            .encodedPath("/collection-root/cresol/target/")
                            .build(),
                    displayName = "Target",
                )
            val original = originalEvent(source.id)
            val resource =
                CalDavObject(
                    href =
                        source.href
                            .newBuilder()
                            .addPathSegment("meeting.ics")
                            .build(),
                    etag = resourcesEtag,
                    calendarData = codec.encode(original),
                )
            val store = SqliteCalendarStore(temporaryDirectory.resolve("move-failure.sqlite"))
            store.saveCalendar(source)
            store.saveCalendar(target)
            store.saveRemoteResource(source.id, resource)
            val session =
                DesktopCalendarSession(
                    account =
                        CalDavAccountConfiguration(
                            serviceUrl = baseUrl.toString(),
                            username = "",
                            hasSavedPassword = false,
                        ),
                    credentialProvider = { null },
                    store = store,
                    codec = codec,
                )
            try {
                val cached = session.cachedSnapshot().events.single()
                assertThrows(IllegalStateException::class.java) {
                    runBlocking {
                        session.moveEvent(cached, cached.copy(calendarId = target.id))
                    }
                }
                assertTrue(store.allOutbox().isEmpty())
                assertEquals(listOf(original.copy(etag = resourcesEtag)), store.events(source.id))
                assertEquals(listOf(resource), store.resources(source.id))
                assertTrue(store.events(target.id).isEmpty())
            } finally {
                session.close()
            }
        }
    }

    @Test
    fun `resolving a conflict keeps only locally edited fields over the server version`() {
        val calendar = testCalendar()
        val base = originalEvent(calendar.id).copy(etag = "\"revision-1\"")
        val resource =
            CalDavObject(
                href =
                    calendar.href
                        .newBuilder()
                        .addPathSegment("meeting.ics")
                        .build(),
                etag = "\"revision-1\"",
                calendarData = codec.encode(base),
            )
        val store = SqliteCalendarStore(temporaryDirectory.resolve("conflict-merge.sqlite"))
        store.saveCalendar(calendar)
        store.saveRemoteResource(calendar.id, resource)
        val session = testSession(store)
        try {
            val local = base.copy(title = "Local title")
            val conflictId = store.enqueue(OutboxCommand.Update(local, resource))
            val serverEvent =
                base.copy(
                    title = "Server title",
                    description = "Server notes",
                    location = "Server room",
                    etag = "\"revision-2\"",
                )
            val serverResource = CalDavObject(resource.href, "\"revision-2\"", codec.encode(serverEvent))
            store.replaceRemoteSnapshot(calendar.id, listOf(serverResource))
            store.markConflict(conflictId, "Server version changed")

            assertEquals(
                "Server title",
                session
                    .cachedSnapshot()
                    .events
                    .single()
                    .title,
            )
            assertEquals(1, session.cachedSnapshot().conflicts.size)

            session.resolveConflictKeepMine(conflictId)

            val pending = store.pendingOutbox().single()
            val command = pending.command as OutboxCommand.Update
            assertEquals("Local title", command.event.title)
            assertEquals("Server notes", command.event.description)
            assertEquals("Server room", command.event.location)
            assertEquals(serverResource, command.baseResource)
            assertEquals(
                "Local title",
                session
                    .cachedSnapshot()
                    .events
                    .single()
                    .title,
            )

            val rebasedId = store.allOutbox().single().id
            store.markConflict(rebasedId, "Server version changed again")
            session.resolveConflictDiscardMine(rebasedId)
            assertTrue(store.allOutbox().isEmpty())
        } finally {
            session.close()
        }
    }

    @Test
    fun `refresh uses etag states and fetches only new or changed resources`() {
        withServer { baseUrl, requests, respond ->
            val calendarHref = "/collection-root/cresol/test/"
            val eventData = { uid: String, title: String, etag: String ->
                codec.encode(
                    CalendarEvent(
                        uid = uid,
                        calendarId = baseUrl.toString().trimEnd('/') + calendarHref,
                        title = title,
                        schedule =
                            EventSchedule.AllDay(
                                LocalDate.parse("2026-11-17"),
                                LocalDate.parse("2026-11-18"),
                            ),
                    ).copy(etag = etag),
                )
            }
            respond { request ->
                when {
                    request.path == "/.well-known/caldav" ->
                        TestResponse(
                            207,
                            """
                            <d:multistatus xmlns:d="DAV:">
                              <d:response><d:propstat><d:prop>
                                <d:current-user-principal><d:href>/principals/test/</d:href></d:current-user-principal>
                              </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
                            </d:multistatus>
                            """.trimIndent(),
                        )

                    request.path == "/principals/test/" ->
                        TestResponse(
                            207,
                            """
                            <d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
                              <d:response><d:propstat><d:prop>
                                <c:calendar-home-set><d:href>/collection-root/cresol/</d:href></c:calendar-home-set>
                              </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
                            </d:multistatus>
                            """.trimIndent(),
                        )

                    request.path == "/collection-root/cresol/" ->
                        TestResponse(
                            207,
                            """
                            <d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
                              <d:response>
                                <d:href>$calendarHref</d:href>
                                <d:propstat><d:prop>
                                  <d:resourcetype><d:collection/><c:calendar/></d:resourcetype>
                                  <d:displayname>Test</d:displayname>
                                </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
                              </d:response>
                            </d:multistatus>
                            """.trimIndent(),
                        )

                    request.method == "REPORT" && request.path == calendarHref && request.body.contains("calendar-multiget") ->
                        TestResponse(
                            207,
                            buildString {
                                append("<d:multistatus xmlns:d=\"DAV:\" xmlns:c=\"urn:ietf:params:xml:ns:caldav\">")
                                append(
                                    """
                                    <d:response><d:href>${calendarHref}changed.ics</d:href>
                                    <d:propstat><d:prop><d:getetag>"c2"</d:getetag>
                                    <c:calendar-data><![CDATA[${eventData(
                                        "changed@example.test",
                                        "Changed updated",
                                        "\"c2\"",
                                    )}]]></c:calendar-data>
                                    </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
                                    """.trimIndent(),
                                )
                                append(
                                    """
                                    <d:response><d:href>${calendarHref}new.ics</d:href>
                                    <d:propstat><d:prop><d:getetag>"n1"</d:getetag>
                                    <c:calendar-data><![CDATA[${eventData("new@example.test", "New event", "\"n1\"")}]]></c:calendar-data>
                                    </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
                                    """.trimIndent(),
                                )
                                append("</d:multistatus>")
                            },
                        )

                    request.method == "REPORT" && request.path == calendarHref ->
                        TestResponse(
                            207,
                            """
                            <d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
                              <d:response><d:href>${calendarHref}unchanged.ics</d:href>
                                <d:propstat><d:prop><d:getetag>"u1"</d:getetag></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
                              </d:response>
                              <d:response><d:href>${calendarHref}changed.ics</d:href>
                                <d:propstat><d:prop><d:getetag>"c2"</d:getetag></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
                              </d:response>
                              <d:response><d:href>${calendarHref}new.ics</d:href>
                                <d:propstat><d:prop><d:getetag>"n1"</d:getetag></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
                              </d:response>
                            </d:multistatus>
                            """.trimIndent(),
                        )

                    else -> TestResponse(404)
                }
            }

            val calendar =
                CalDavCalendar(
                    href = baseUrl.newBuilder().encodedPath(calendarHref).build(),
                    displayName = "Test",
                    description = null,
                )
            val store = SqliteCalendarStore(temporaryDirectory.resolve("incremental.sqlite"))
            store.saveCalendar(calendar)

            fun cached(
                uid: String,
                title: String,
                etag: String,
            ) = CalDavObject(
                href =
                    calendar.href
                        .newBuilder()
                        .addPathSegment("$uid.ics")
                        .build(),
                etag = etag,
                calendarData =
                    codec.encode(
                        CalendarEvent(
                            uid = "$uid@example.test",
                            calendarId = calendar.id,
                            title = title,
                            schedule =
                                EventSchedule.AllDay(
                                    LocalDate.parse("2026-11-17"),
                                    LocalDate.parse("2026-11-18"),
                                ),
                        ).copy(etag = etag),
                    ),
            )
            store.replaceRemoteSnapshot(
                calendar.id,
                listOf(
                    CalDavObject(
                        href =
                            calendar.href
                                .newBuilder()
                                .addPathSegment("unchanged.ics")
                                .build(),
                        etag = "\"u1\"",
                        calendarData =
                            codec.encode(
                                CalendarEvent(
                                    uid = "unchanged@example.test",
                                    calendarId = calendar.id,
                                    title = "Unchanged",
                                    schedule =
                                        EventSchedule.AllDay(
                                            LocalDate.parse("2026-11-17"),
                                            LocalDate.parse("2026-11-18"),
                                        ),
                                ).copy(etag = "\"u1\""),
                            ),
                    ),
                    cached("changed", "Changed old", "\"c1\""),
                    CalDavObject(
                        href =
                            calendar.href
                                .newBuilder()
                                .addPathSegment("removed.ics")
                                .build(),
                        etag = "\"r1\"",
                        calendarData =
                            codec.encode(
                                CalendarEvent(
                                    uid = "removed@example.test",
                                    calendarId = calendar.id,
                                    title = "Removed",
                                    schedule =
                                        EventSchedule.AllDay(
                                            LocalDate.parse("2026-11-17"),
                                            LocalDate.parse("2026-11-18"),
                                        ),
                                ).copy(etag = "\"r1\""),
                            ),
                    ),
                ),
            )
            val session =
                DesktopCalendarSession(
                    account =
                        CalDavAccountConfiguration(
                            serviceUrl = baseUrl.toString(),
                            username = "",
                            hasSavedPassword = false,
                        ),
                    credentialProvider = { null },
                    store = store,
                    codec = codec,
                )
            val titles =
                try {
                    runBlocking { session.refreshAndSync() }
                    store.events(calendar.id).map { it.title }.toSet()
                } finally {
                    session.close()
                }

            assertEquals(
                setOf("Unchanged", "Changed updated", "New event"),
                titles,
            )
            val stateReport = requests.first { it.method == "REPORT" && !it.body.contains("calendar-multiget") }
            assertTrue(!stateReport.body.contains("calendar-data"))
            val multiget = requests.single { it.body.contains("calendar-multiget") }
            assertTrue(multiget.body.contains("/unchanged.ics").not())
            assertTrue(multiget.body.contains("/changed.ics"))
            assertTrue(multiget.body.contains("/new.ics"))
        }
    }

    @Test
    fun `local calendars can be created edited and deleted without an account`() {
        val store = SqliteCalendarStore(temporaryDirectory.resolve("local-calendars.sqlite"))
        val session = testSession(store)
        try {
            val created =
                session.createLocalCalendar(
                    displayName = "  Personal  ",
                    colorHex = "#35a06a",
                    description = "  Private notes  ",
                )
            assertTrue(created.isLocal)
            assertTrue(created.writable)
            assertEquals("Personal", created.displayName)
            assertEquals("#35A06A", created.colorHex)
            assertEquals("Private notes", created.description)
            assertTrue(session.cachedSnapshot().calendars.contains(created))
            assertEquals(created.id, session.cachedSnapshot().writableCalendarId)
            assertEquals(setOf(created.id), session.cachedSnapshot().writableCalendarIds)

            val updated =
                session.updateLocalCalendar(
                    calendarId = created.id,
                    displayName = "Home",
                    colorHex = "#E8743B",
                    description = "",
                )
            assertEquals("Home", updated.displayName)
            assertEquals("#E8743B", updated.colorHex)
            assertEquals(null, updated.description)
            assertEquals(updated, session.cachedSnapshot().calendars.single())

            assertThrows(IllegalArgumentException::class.java) {
                session.updateLocalCalendar(created.id, "   ", "#E8743B", null)
            }
            session.deleteLocalCalendar(created.id)
            assertTrue(session.cachedSnapshot().calendars.isEmpty())
        } finally {
            session.close()
        }
    }

    @Test
    fun `local calendar events update and delete without touching the outbox`() {
        val database = temporaryDirectory.resolve("local-events.sqlite")
        val store = SqliteCalendarStore(database)
        val session = testSession(store)
        lateinit var calendarId: String
        lateinit var createdUid: String
        try {
            val calendar = session.createLocalCalendar("Personal", "#35A06A", null)
            calendarId = calendar.id
            val draft = originalEvent(calendarId).copy(uid = "local-meeting@example.test")
            session.createEvent(draft)
            val created = session.cachedSnapshot().events.single()
            createdUid = created.uid
            assertTrue(store.allOutbox().isEmpty())
            assertTrue(created.etag != null)

            session.updateEvent(created, created.copy(title = "Changed locally"))
            val updated = session.cachedSnapshot().events.single()
            assertEquals("Changed locally", updated.title)
            assertTrue(updated.etag != created.etag)
            assertTrue(store.allOutbox().isEmpty())

            session.deleteEvent(updated)
            assertTrue(session.cachedSnapshot().events.isEmpty())
            assertTrue(store.resources(calendarId).isEmpty())
            assertTrue(store.allOutbox().isEmpty())
        } finally {
            session.close()
        }
        SqliteCalendarStore(database).use { reopened ->
            assertEquals(calendarId, reopened.calendars().single().id)
            assertTrue(reopened.events(calendarId).isEmpty())
        }
    }

    @Test
    fun `local recurring edits preserve unmodelled properties and unknown calendar data`() {
        val store = SqliteCalendarStore(temporaryDirectory.resolve("local-recurring.sqlite"))
        val session = testSession(store)
        try {
            val calendar = session.createLocalCalendar("Personal", "#35A06A", null)
            val resourceData =
                """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//Example//Test//EN
                X-WR-CALNAME:Personal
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
            val resource =
                CalDavObject(
                    href =
                        calendar.href
                            .newBuilder()
                            .addPathSegment("series.ics")
                            .build(),
                    etag = "\"local-seed\"",
                    calendarData = resourceData,
                )
            store.saveLocalResource(calendar.id, resource)
            val master = session.cachedSnapshot().events.single()
            val occurrence =
                EventDateTime.Zoned(ZonedDateTime.parse("2026-11-09T09:00:00Z"))

            session.updateOccurrence(
                master,
                occurrence,
                master.copy(title = "Moved standup"),
            )
            val withOverride = session.cachedSnapshot().events
            assertEquals(2, withOverride.size)
            val dataAfterOverride = store.resources(calendar.id).single().calendarData
            assertTrue(dataAfterOverride.contains("X-KEEP-ME:vendor-value"))
            assertTrue(dataAfterOverride.contains("X-WR-CALNAME:Personal"))
            assertTrue(dataAfterOverride.contains("Moved standup"))
            assertTrue(store.allOutbox().isEmpty())

            val refreshedMaster =
                session
                    .cachedSnapshot()
                    .events
                    .single { it.recurrenceId == null }
            session.deleteOccurrence(refreshedMaster, occurrence)
            val afterDelete = store.resources(calendar.id).single().calendarData
            assertTrue(afterDelete.contains("X-KEEP-ME:vendor-value"))
            assertTrue(afterDelete.contains("EXDATE"))
            assertTrue(session.cachedSnapshot().events.none { it.title == "Moved standup" })
            assertTrue(store.allOutbox().isEmpty())
        } finally {
            session.close()
        }
    }

    @Test
    fun `moving a local event between local calendars writes target then removes source`() {
        val store = SqliteCalendarStore(temporaryDirectory.resolve("local-move.sqlite"))
        val session = testSession(store)
        try {
            val source = session.createLocalCalendar("Source", "#35A06A", null)
            val target = session.createLocalCalendar("Target", "#3C74C8", null)
            val draft = originalEvent(source.id).copy(uid = "move-me@example.test")
            session.createEvent(draft)
            val original = session.cachedSnapshot().events.single()
            runBlocking {
                session.moveEvent(
                    original,
                    original.copy(calendarId = target.id, title = "Moved event"),
                )
            }
            val events = session.cachedSnapshot().events
            assertEquals(listOf("Moved event"), events.map { it.title })
            assertEquals(target.id, events.single().calendarId)
            assertTrue(store.events(source.id).isEmpty())
            assertTrue(store.resources(source.id).isEmpty())
            assertTrue(store.allOutbox().isEmpty())
        } finally {
            session.close()
        }
    }

    @Test
    fun `refresh keeps local calendars while replacing discovered remote calendars`() {
        withServer { baseUrl, _, respond ->
            val remoteHref = "/collection-root/cresol/remote/"
            respond { request ->
                when {
                    request.path == "/.well-known/caldav" ->
                        TestResponse(
                            207,
                            """
                            <d:multistatus xmlns:d="DAV:">
                              <d:response><d:propstat><d:prop>
                                <d:current-user-principal><d:href>/principals/test/</d:href></d:current-user-principal>
                              </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
                            </d:multistatus>
                            """.trimIndent(),
                        )

                    request.path == "/principals/test/" ->
                        TestResponse(
                            207,
                            """
                            <d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
                              <d:response><d:propstat><d:prop>
                                <c:calendar-home-set><d:href>/collection-root/cresol/</d:href></c:calendar-home-set>
                              </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
                            </d:multistatus>
                            """.trimIndent(),
                        )

                    request.path == "/collection-root/cresol/" ->
                        TestResponse(
                            207,
                            """
                            <d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
                              <d:response>
                                <d:href>$remoteHref</d:href>
                                <d:propstat><d:prop>
                                  <d:resourcetype><d:collection/><c:calendar/></d:resourcetype>
                                  <d:displayname>Remote</d:displayname>
                                </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
                              </d:response>
                            </d:multistatus>
                            """.trimIndent(),
                        )

                    request.method == "REPORT" && request.path == remoteHref ->
                        TestResponse(
                            207,
                            """
                            <d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav"/>
                            """.trimIndent(),
                        )

                    else -> TestResponse(404)
                }
            }
            val store = SqliteCalendarStore(temporaryDirectory.resolve("local-refresh.sqlite"))
            val session =
                DesktopCalendarSession(
                    account = CalDavAccountConfiguration(baseUrl.toString(), "", false),
                    credentialProvider = { null },
                    store = store,
                    codec = codec,
                )
            try {
                val local = session.createLocalCalendar("Local", "#35A06A", null)
                val result = runBlocking { session.refreshAndSync() }
                assertEquals(
                    setOf(local.id, baseUrl.toString().trimEnd('/') + remoteHref),
                    result.snapshot.calendars
                        .map { it.id }
                        .toSet(),
                )
                assertTrue(result.snapshot.calendars.any { it.isLocal && it.id == local.id })
                assertFalse(
                    result.snapshot.calendars
                        .single { !it.isLocal }
                        .isLocal,
                )
            } finally {
                session.close()
            }
        }
    }

    @Test
    fun `backup restore writes and exports events in a local calendar`() =
        runBlocking {
            val store = SqliteCalendarStore(temporaryDirectory.resolve("local-backup.sqlite"))
            val session = testSession(store)
            try {
                val local = session.createLocalCalendar("Personal", "#35A06A", "Local notes")
                val incoming =
                    originalEvent(local.id).copy(
                        uid = "restored@example.test",
                        title = "Restored locally",
                        etag = null,
                    )
                val result =
                    CalendarBackup.restoreEvents(
                        incoming = listOf(incoming),
                        existing = emptyList(),
                        targetCalendarId = local.id,
                    ) { events ->
                        session.createEventGroup(events)
                    }
                assertEquals(BackupRestoreResult(imported = 1, skipped = 0, failed = 0), result)
                val events = session.cachedSnapshot().events
                assertEquals(listOf("Restored locally"), events.map { it.title })
                assertEquals(local.id, events.single().calendarId)
                assertTrue(store.allOutbox().isEmpty())

                val backupFile = temporaryDirectory.resolve("local-backup.ics")
                assertEquals(1, CalendarBackup.writeBackup(backupFile, events))
                val parsed = CalendarBackup.parseBackupFile(backupFile)
                assertEquals(listOf("Restored locally"), parsed.map { it.title })
            } finally {
                session.close()
            }
        }

    private fun testSession(store: SqliteCalendarStore) =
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

    private fun testCalendar() =
        CalDavCalendar(
            href = "http://127.0.0.1:5232/collection-root/cresol/calendula-test/".toHttpUrl(),
            displayName = "Test calendar",
            description = null,
        )

    private fun originalEvent(calendarId: String) =
        CalendarEvent(
            uid = "meeting@example.test",
            calendarId = calendarId,
            title = "Planning meeting",
            schedule =
                EventSchedule.Timed(
                    ZonedDateTime.of(2026, 11, 18, 9, 0, 0, 0, ZoneId.of("Europe/Berlin")),
                    ZonedDateTime.of(2026, 11, 18, 10, 0, 0, 0, ZoneId.of("Europe/Berlin")),
                ),
        )

    private fun testResource(
        calendar: CalDavCalendar,
        etag: String,
        event: CalendarEvent,
    ) = CalDavObject(
        href =
            calendar.href
                .newBuilder()
                .addPathSegment("meeting.ics")
                .build(),
        etag = etag,
        calendarData = codec.encode(event),
    )

    private val resourcesEtag = "\"source-1\""

    private fun withServer(
        block: (
            okhttp3.HttpUrl,
            List<RecordedRequest>,
            ((RecordedRequest) -> TestResponse) -> Unit,
        ) -> Unit,
    ) {
        val requests = java.util.concurrent.CopyOnWriteArrayList<RecordedRequest>()
        var responder: (RecordedRequest) -> TestResponse = { TestResponse(404) }
        val server =
            HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                createContext("/") { exchange ->
                    val body = exchange.requestBody.readAllBytes().toString(StandardCharsets.UTF_8)
                    val recorded =
                        RecordedRequest(
                            method = exchange.requestMethod,
                            path = exchange.requestURI.rawPath,
                            body = body,
                        )
                    requests += recorded
                    val response = responder(recorded)
                    response.headers.forEach { (name, value) -> exchange.responseHeaders.add(name, value) }
                    val bytes = response.body.toByteArray(StandardCharsets.UTF_8)
                    if (bytes.isEmpty()) {
                        exchange.sendResponseHeaders(response.code, -1)
                    } else {
                        exchange.sendResponseHeaders(response.code, bytes.size.toLong())
                        exchange.responseBody.use { it.write(bytes) }
                    }
                    exchange.close()
                }
                start()
            }
        val setResponder: ((RecordedRequest) -> TestResponse) -> Unit = { responder = it }
        try {
            block("http://127.0.0.1:${server.address.port}/".toHttpUrl(), requests, setResponder)
        } finally {
            server.stop(0)
        }
    }

    private data class RecordedRequest(
        val method: String,
        val path: String,
        val body: String,
    )

    private data class TestResponse(
        val code: Int,
        val body: String = "",
        val headers: Map<String, String> = emptyMap(),
    )
}
