package de.cresol.calendula.core.storage

import de.cresol.calendula.core.caldav.CalDavCalendar
import de.cresol.calendula.core.caldav.CalDavObject
import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventSchedule
import de.cresol.calendula.core.ical.IcalendarCodec
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.sql.DriverManager
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SqliteCalendarStoreTest {
    @TempDir
    lateinit var temporaryDirectory: Path

    private val codec = IcalendarCodec()

    @Test
    fun `calendar and remote event resources survive reopening the database`() {
        val database = temporaryDirectory.resolve("calendar.sqlite")
        val calendar = sampleCalendar()
        val event = sampleEvent(calendar.id).copy(etag = "\"remote-1\"")
        val resource = resource(calendar, "remote.ics", "\"remote-1\"", codec.encode(event))

        SqliteCalendarStore(database, clock = fixedClock()).use { store ->
            store.saveCalendar(calendar)
            store.saveRemoteResource(calendar.id, resource)
        }

        SqliteCalendarStore(database, clock = fixedClock()).use { reopened ->
            assertEquals(listOf(calendar), reopened.calendars())
            assertEquals(listOf(resource), reopened.resources(calendar.id))
            assertEquals(listOf(event), reopened.events(calendar.id))
        }
    }

    @Test
    fun `outbox retries and conflicts persist and conflict retry is explicit`() {
        val database = temporaryDirectory.resolve("outbox.sqlite")
        val calendar = sampleCalendar()
        val event = sampleEvent(calendar.id)
        var createId = 0L

        SqliteCalendarStore(database, clock = fixedClock()).use { store ->
            store.saveCalendar(calendar)
            createId = store.enqueue(OutboxCommand.Create(event))
            store.recordRetry(createId, "Network unavailable")
        }

        SqliteCalendarStore(database, clock = fixedClock()).use { reopened ->
            val pending = reopened.pendingOutbox().single()
            assertEquals(createId, pending.id)
            assertEquals(OutboxCommand.Create(event), pending.command)
            assertEquals(1, pending.retryCount)
            assertEquals("Network unavailable", pending.lastError)
            assertEquals(Instant.parse("2026-11-17T20:00:00Z"), pending.createdAt)
            assertEquals(listOf(event), reopened.events(calendar.id))

            reopened.markConflict(createId, "Server version changed")
            assertTrue(reopened.pendingOutbox().isEmpty())
            assertTrue(reopened.events(calendar.id).isEmpty())
        }

        SqliteCalendarStore(database, clock = fixedClock()).use { reopened ->
            val conflict = reopened.allOutbox().single()
            assertEquals(OutboxStatus.CONFLICT, conflict.status)
            assertEquals("Server version changed", conflict.lastError)

            reopened.requeueConflict(createId)

            assertEquals(OutboxStatus.PENDING, reopened.pendingOutbox().single().status)
            assertEquals(null, reopened.pendingOutbox().single().lastError)
        }
    }

    @Test
    fun `acknowledged update preserves raw resource and delete removes cached data`() {
        val database = temporaryDirectory.resolve("acknowledge.sqlite")
        val calendar = sampleCalendar()
        val href =
            calendar.href
                .newBuilder()
                .addPathSegment("meeting.ics")
                .build()
        val originalData =
            """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Example//Test//EN
            BEGIN:VEVENT
            UID:meeting@example.test
            DTSTART;VALUE=DATE:20261117
            DTEND;VALUE=DATE:20261118
            SUMMARY:Original title
            X-KEEP-ME:vendor-value
            BEGIN:VALARM
            ACTION:DISPLAY
            TRIGGER:-PT10M
            DESCRIPTION:Reminder
            END:VALARM
            END:VEVENT
            END:VCALENDAR
            """.trimIndent()
        val baseResource = CalDavObject(href, "\"revision-1\"", originalData)
        lateinit var updatedEvent: CalendarEvent

        SqliteCalendarStore(database, clock = fixedClock()).use { store ->
            store.saveCalendar(calendar)
            store.saveRemoteResource(calendar.id, baseResource)
            val remoteEvent = store.events(calendar.id).single()
            updatedEvent = remoteEvent.copy(title = "Updated title")
            val updateId =
                store.enqueue(
                    OutboxCommand.Update(
                        event = updatedEvent,
                        baseResource = baseResource,
                    ),
                )
            val updatedResource =
                CalDavObject(
                    href = href,
                    etag = "\"revision-2\"",
                    calendarData = codec.updateResource(originalData, updatedEvent),
                )

            assertEquals("Updated title", store.events(calendar.id).single().title)
            assertThrows(IllegalArgumentException::class.java) {
                store.acknowledge(
                    updateId,
                    CalDavObject(
                        href = href,
                        etag = "\"bad-ack\"",
                        calendarData = codec.encode(updatedEvent.copy(uid = "wrong@example.test")),
                    ),
                )
            }
            assertEquals(1, store.allOutbox().size)
            assertEquals("\"revision-1\"", store.resources(calendar.id).single().etag)

            store.acknowledge(updateId, updatedResource)

            assertTrue(store.pendingOutbox().isEmpty())
            assertEquals("Updated title", store.events(calendar.id).single().title)
            assertEquals("\"revision-2\"", store.events(calendar.id).single().etag)
            assertTrue(
                store
                    .resources(calendar.id)
                    .single()
                    .calendarData
                    .contains("X-KEEP-ME:vendor-value"),
            )
            assertTrue(
                store
                    .resources(calendar.id)
                    .single()
                    .calendarData
                    .contains("BEGIN:VALARM"),
            )

            val deleteEvent = store.events(calendar.id).single()
            val deleteResource = store.resources(calendar.id).single()
            val deleteId = store.enqueue(OutboxCommand.Delete(deleteEvent, deleteResource))
            assertTrue(store.events(calendar.id).isEmpty())
            store.acknowledge(deleteId)

            assertTrue(store.resources(calendar.id).isEmpty())
            assertTrue(store.events(calendar.id).isEmpty())
            assertTrue(store.allOutbox().isEmpty())
        }
    }

    @Test
    fun `create acknowledgement stores the server ETag and decoded event`() {
        val database = temporaryDirectory.resolve("create-ack.sqlite")
        val calendar = sampleCalendar()
        val event = sampleEvent(calendar.id)
        val createdHref =
            calendar.href
                .newBuilder()
                .addPathSegment("created.ics")
                .build()

        SqliteCalendarStore(database, clock = fixedClock()).use { store ->
            store.saveCalendar(calendar)
            val outboxId = store.enqueue(OutboxCommand.Create(event))

            store.acknowledge(
                outboxId,
                CalDavObject(
                    href = createdHref,
                    etag = "\"created-1\"",
                    calendarData = codec.encode(event),
                ),
            )

            assertEquals("\"created-1\"", store.events(calendar.id).single().etag)
            assertEquals(createdHref, store.resources(calendar.id).single().href)
            assertTrue(store.allOutbox().isEmpty())
        }
    }

    @Test
    fun `update requires matching ETag and cannot enqueue an incomplete resource`() {
        val database = temporaryDirectory.resolve("invalid-update.sqlite")
        val calendar = sampleCalendar()
        val event = sampleEvent(calendar.id).copy(etag = "\"event-etag\"")
        val href =
            calendar.href
                .newBuilder()
                .addPathSegment("event.ics")
                .build()
        val resource =
            CalDavObject(
                href = href,
                etag = "\"resource-etag\"",
                calendarData = codec.encode(event),
            )

        SqliteCalendarStore(database).use { store ->
            store.saveCalendar(calendar)
            assertThrows(IllegalArgumentException::class.java) {
                store.enqueue(OutboxCommand.Update(event, resource))
            }
            assertTrue(store.allOutbox().isEmpty())
        }
    }

    @Test
    fun `resource URL must be a direct child of its stored calendar`() {
        val database = temporaryDirectory.resolve("resource-scope.sqlite")
        val calendar = sampleCalendar()
        val event = sampleEvent(calendar.id)
        val outsideCalendar =
            CalDavObject(
                href = "http://127.0.0.1:5232/collection-root/cresol/elsewhere/event.ics".toHttpUrl(),
                etag = "\"etag\"",
                calendarData = codec.encode(event),
            )

        SqliteCalendarStore(database).use { store ->
            store.saveCalendar(calendar)
            assertThrows(IllegalArgumentException::class.java) {
                store.saveRemoteResource(calendar.id, outsideCalendar)
            }
            assertFalse(store.resources(calendar.id).isNotEmpty())
        }
    }

    @Test
    fun `editing or cancelling a local create coalesces the pending outbox row`() {
        val database = temporaryDirectory.resolve("coalesce-create.sqlite")
        val calendar = sampleCalendar()

        SqliteCalendarStore(database).use { store ->
            store.saveCalendar(calendar)
            val original = sampleEvent(calendar.id)
            val id = store.enqueue(OutboxCommand.Create(original))
            val edited = original.copy(title = "Edited before sync")

            assertTrue(store.revisePendingEvent(edited))
            assertEquals(id, store.allOutbox().single().id)
            assertEquals(edited, store.events(calendar.id).single())

            assertTrue(store.deletePendingChange(edited))
            assertTrue(store.allOutbox().isEmpty())
            assertTrue(store.events(calendar.id).isEmpty())
        }
    }

    @Test
    fun `pending update can be revised and converted to one conditional delete`() {
        val database = temporaryDirectory.resolve("coalesce-update.sqlite")
        val calendar = sampleCalendar()
        val href =
            calendar.href
                .newBuilder()
                .addPathSegment("meeting.ics")
                .build()
        val originalData = codec.encode(sampleEvent(calendar.id).copy(etag = "\"base-1\""))
        val baseResource = CalDavObject(href, "\"base-1\"", originalData)

        SqliteCalendarStore(database).use { store ->
            store.saveCalendar(calendar)
            store.saveRemoteResource(calendar.id, baseResource)
            val remoteEvent = store.events(calendar.id).single()
            val firstEdit = remoteEvent.copy(title = "First local edit")
            val id = store.enqueue(OutboxCommand.Update(firstEdit, baseResource))
            val finalEdit = firstEdit.copy(title = "Final local edit")

            assertTrue(store.revisePendingEvent(finalEdit))
            assertEquals(id, store.allOutbox().single().id)
            assertEquals("Final local edit", store.events(calendar.id).single().title)

            assertTrue(store.deletePendingChange(finalEdit))
            val pending = store.allOutbox().single()
            assertTrue(pending.command is OutboxCommand.Delete)
            assertEquals(baseResource, (pending.command as OutboxCommand.Delete).baseResource)
            assertTrue(store.events(calendar.id).isEmpty())
        }
    }

    @Test
    fun `replacing a remote snapshot prunes stale resources and events atomically`() {
        val database = temporaryDirectory.resolve("replace-snapshot.sqlite")
        val calendar = sampleCalendar()
        val retainedEvent = sampleEvent(calendar.id)
        val staleEvent = retainedEvent.copy(uid = "stale@example.test", title = "Stale")
        val retained =
            resource(
                calendar,
                "retained.ics",
                "\"retained\"",
                codec.encode(retainedEvent),
            )
        val stale =
            resource(
                calendar,
                "stale.ics",
                "\"stale\"",
                codec.encode(staleEvent),
            )

        SqliteCalendarStore(database).use { store ->
            store.saveCalendar(calendar)
            store.replaceRemoteSnapshot(calendar.id, listOf(retained, stale))
            assertEquals(2, store.events(calendar.id).size)

            store.replaceRemoteSnapshot(calendar.id, listOf(retained))

            assertEquals(listOf(retained), store.resources(calendar.id))
            assertEquals(listOf(retainedEvent.copy(etag = "\"retained\"")), store.events(calendar.id))

            store.replaceRemoteSnapshot(calendar.id, emptyList())
            assertTrue(store.resources(calendar.id).isEmpty())
            assertTrue(store.events(calendar.id).isEmpty())
        }
    }

    @Test
    fun `calendar color writable flags and unused calendar pruning persist cleanly`() {
        val database = temporaryDirectory.resolve("prune.sqlite")
        val keep =
            CalDavCalendar(
                href = "http://127.0.0.1:5232/collection-root/cresol/official/".toHttpUrl(),
                displayName = "Official",
                description = null,
                colorHex = "#C89217FF",
                writable = true,
            )
        val stale =
            CalDavCalendar(
                href = "http://127.0.0.1:5232/collection-root/cresol/old/".toHttpUrl(),
                displayName = "Old",
                description = null,
                colorHex = "#CF263FFF",
                writable = false,
            )
        SqliteCalendarStore(database).use { store ->
            store.saveCalendar(keep)
            store.saveCalendar(stale)
            store.removeUnusedCalendars(setOf(keep.id))
        }
        SqliteCalendarStore(database).use { reopened ->
            assertEquals(listOf(keep), reopened.calendars())
        }
    }

    @Test
    fun `conflict resolution discards or rebases local changes over current server data`() {
        val database = temporaryDirectory.resolve("conflict-resolve.sqlite")
        val calendar = sampleCalendar()
        val href =
            calendar.href
                .newBuilder()
                .addPathSegment("meeting.ics")
                .build()
        val base = sampleEvent(calendar.id).copy(etag = "\"rev-1\"")
        val baseResource = CalDavObject(href, "\"rev-1\"", codec.encode(base))
        val server = base.copy(title = "Server title", description = "Server notes", etag = "\"rev-2\"")
        val serverResource = CalDavObject(href, "\"rev-2\"", codec.encode(server))

        SqliteCalendarStore(database, clock = fixedClock()).use { store ->
            store.saveCalendar(calendar)
            store.saveRemoteResource(calendar.id, baseResource)
            val local = base.copy(title = "Local title")
            val conflictId = store.enqueue(OutboxCommand.Update(local, baseResource))
            store.replaceRemoteSnapshot(calendar.id, listOf(serverResource))
            store.markConflict(conflictId, "Server version changed")

            assertEquals("Server title", store.events(calendar.id).single().title)
            val merged =
                server.copy(
                    title = local.title,
                    etag = server.etag,
                )
            store.resolveConflict(
                conflictId,
                OutboxCommand.Update(event = merged, baseResource = serverResource),
            )
            assertEquals(OutboxStatus.PENDING, store.allOutbox().single().status)
            assertEquals(listOf(merged), store.events(calendar.id))

            // Marking the rebased update conflicted and discarding keeps the
            // latest server resource untouched.
            store.markConflict(conflictId, "Server version changed")
            store.resolveConflict(conflictId, null)
            assertTrue(store.allOutbox().isEmpty())
            assertEquals("Server title", store.events(calendar.id).single().title)
        }
    }

    @Test
    fun `refresh snapshot keeps cached copy of an undecodable resource and updates valid ones`() {
        val database = temporaryDirectory.resolve("corrupt-resource.sqlite")
        val calendar = sampleCalendar()
        val valid = sampleEvent(calendar.id).copy(uid = "valid@example.test", title = "Valid old", etag = "\"v1\"")
        val corruptCached =
            sampleEvent(calendar.id).copy(uid = "corrupt@example.test", title = "Cached title", etag = "\"c1\"")
        val validResource = resource(calendar, "valid.ics", "\"v1\"", codec.encode(valid))
        val corruptResource = resource(calendar, "corrupt.ics", "\"c1\"", codec.encode(corruptCached))

        SqliteCalendarStore(database, clock = fixedClock()).use { store ->
            store.saveCalendar(calendar)
            store.replaceRemoteSnapshot(calendar.id, listOf(validResource, corruptResource))
            val updatedValid = valid.copy(title = "Valid new", etag = "\"v2\"")
            val brokenResource = resource(calendar, "corrupt.ics", "\"c2\"", "BEGIN:VCALENDAR\nBEGIN:VEVENT\nBROKEN\n")
            val newBrokenResource = resource(calendar, "new-broken.ics", "\"n1\"", "not an ics")

            store.replaceRemoteSnapshot(
                calendar.id,
                listOf(
                    resource(calendar, "valid.ics", "\"v2\"", codec.encode(updatedValid)),
                    brokenResource,
                    newBrokenResource,
                ),
            )

            assertEquals(
                setOf("Valid new", "Cached title"),
                store.events(calendar.id).map { it.title }.toSet(),
            )
            assertEquals(
                setOf(validResource.href.toString(), corruptResource.href.toString()),
                store.resources(calendar.id).map { it.href.toString() }.toSet(),
            )
            assertEquals(corruptResource, store.resources(calendar.id).first { it.href == corruptResource.href })
        }
    }

    @Test
    fun `version 2 databases migrate to local calendars without losing remote data`() {
        val database = temporaryDirectory.resolve("migrate-v2.sqlite")
        createVersionedDatabase(database, version = 2)
        val remote =
            CalDavCalendar(
                href = "http://127.0.0.1:5232/collection-root/cresol/old/".toHttpUrl(),
                displayName = "Old remote",
                description = "Kept",
                colorHex = null,
                writable = true,
            )
        val local =
            CalDavCalendar(
                href = "https://calendula.local/local-calendars/local-1/".toHttpUrl(),
                displayName = "Local",
                description = null,
                colorHex = "#35A06A",
                writable = true,
                isLocal = true,
            )

        SqliteCalendarStore(database).use { store ->
            assertEquals(listOf(remote), store.calendars())
            store.saveCalendar(local)
            assertEquals(setOf(remote, local), store.calendars().toSet())
            store.removeUnusedCalendars(setOf(remote.id))
            assertEquals(setOf(remote, local), store.calendars().toSet())
        }

        SqliteCalendarStore(database).use { reopened ->
            assertEquals(setOf(remote, local), reopened.calendars().toSet())
        }
    }

    @Test
    fun `version 1 databases add writable color and local columns`() {
        val database = temporaryDirectory.resolve("migrate-v1.sqlite")
        createVersionedDatabase(database, version = 1)
        SqliteCalendarStore(database).use { store ->
            val remote = store.calendars().single()
            assertEquals("Old remote", remote.displayName)
            assertEquals(null, remote.colorHex)
            assertTrue(remote.writable)
            assertFalse(remote.isLocal)
            store.saveCalendar(
                CalDavCalendar(
                    href = "https://calendula.local/local-calendars/local-1/".toHttpUrl(),
                    displayName = "Local",
                    description = null,
                    isLocal = true,
                ),
            )
            assertEquals(2, store.calendars().size)
        }
    }

    @Test
    fun `local calendars store events directly and cascade on delete`() {
        val database = temporaryDirectory.resolve("local.sqlite")
        val local =
            CalDavCalendar(
                href = "https://calendula.local/local-calendars/local-1/".toHttpUrl(),
                displayName = "Personal",
                description = "Only here",
                colorHex = "#35A06A",
                writable = true,
                isLocal = true,
            )
        val event = sampleEvent(local.id).copy(etag = "\"local-1\"")
        val resource =
            CalDavObject(
                href =
                    local.href
                        .newBuilder()
                        .addPathSegment("event.ics")
                        .build(),
                etag = "\"local-1\"",
                calendarData = codec.encode(event),
            )

        SqliteCalendarStore(database).use { store ->
            store.saveCalendar(local)
            store.saveLocalResource(local.id, resource)
            assertEquals(listOf(event), store.events(local.id))
            assertEquals(listOf(resource), store.resources(local.id))
            assertTrue(store.allOutbox().isEmpty())
            store.removeLocalResource(local.id, resource.href.toString())
            assertTrue(store.events(local.id).isEmpty())

            store.saveLocalResource(local.id, resource)
            store.deleteLocalCalendar(local.id)
            assertTrue(store.calendars().isEmpty())
            assertThrows(IllegalStateException::class.java) { store.resources(local.id) }
            assertThrows(IllegalStateException::class.java) { store.events(local.id) }
        }
    }

    @Test
    fun `local and remote write APIs reject each other`() {
        val database = temporaryDirectory.resolve("local-scope.sqlite")
        val remote = sampleCalendar()
        val local =
            CalDavCalendar(
                href = "https://calendula.local/local-calendars/local-1/".toHttpUrl(),
                displayName = "Personal",
                description = null,
                isLocal = true,
            )
        val localResource =
            CalDavObject(
                href =
                    local.href
                        .newBuilder()
                        .addPathSegment("event.ics")
                        .build(),
                etag = "\"local-1\"",
                calendarData = codec.encode(sampleEvent(local.id)),
            )
        val remoteResource =
            CalDavObject(
                href =
                    remote.href
                        .newBuilder()
                        .addPathSegment("event.ics")
                        .build(),
                etag = "\"remote-1\"",
                calendarData = codec.encode(sampleEvent(remote.id)),
            )

        SqliteCalendarStore(database).use { store ->
            store.saveCalendar(remote)
            store.saveCalendar(local)
            assertThrows(IllegalArgumentException::class.java) {
                store.saveRemoteResource(local.id, localResource)
            }
            assertThrows(IllegalArgumentException::class.java) {
                store.enqueue(OutboxCommand.Create(sampleEvent(local.id)))
            }
            assertThrows(IllegalArgumentException::class.java) {
                store.saveLocalResource(remote.id, remoteResource)
            }
            assertThrows(IllegalArgumentException::class.java) {
                store.deleteLocalCalendar(remote.id)
            }
        }
    }

    @Test
    fun `local calendar rejects duplicate event identities across resources`() {
        val database = temporaryDirectory.resolve("local-duplicate.sqlite")
        val local =
            CalDavCalendar(
                href = "https://calendula.local/local-calendars/local-1/".toHttpUrl(),
                displayName = "Personal",
                description = null,
                isLocal = true,
            )
        val event = sampleEvent(local.id)

        fun resource(name: String) =
            CalDavObject(
                href =
                    local.href
                        .newBuilder()
                        .addPathSegment("$name.ics")
                        .build(),
                etag = "\"$name\"",
                calendarData = codec.encode(event.copy(etag = "\"$name\"")),
            )

        SqliteCalendarStore(database).use { store ->
            store.saveCalendar(local)
            store.saveLocalResource(local.id, resource("one"))
            assertThrows(IllegalArgumentException::class.java) {
                store.saveLocalResource(local.id, resource("two"))
            }
        }
    }

    private fun createVersionedDatabase(
        database: Path,
        version: Int,
    ) {
        DriverManager.getConnection("jdbc:sqlite:${database.toAbsolutePath()}").use { connection ->
            connection.createStatement().use { statement ->
                val colorAndWritable =
                    if (version >= 2) {
                        """
                        ,
                        color_hex TEXT,
                        writable INTEGER NOT NULL DEFAULT 1
                        """.trimIndent()
                    } else {
                        ""
                    }
                statement.execute(
                    """
                    CREATE TABLE calendars(
                        id TEXT PRIMARY KEY NOT NULL,
                        href TEXT NOT NULL UNIQUE,
                        display_name TEXT,
                        description TEXT$colorAndWritable
                    )
                    """.trimIndent(),
                )
                statement.execute(
                    """
                    CREATE TABLE resources(
                        href TEXT PRIMARY KEY NOT NULL,
                        calendar_id TEXT NOT NULL REFERENCES calendars(id) ON DELETE CASCADE,
                        etag TEXT,
                        calendar_data TEXT NOT NULL,
                        updated_at INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                statement.execute(
                    """
                    CREATE TABLE events(
                        calendar_id TEXT NOT NULL REFERENCES calendars(id) ON DELETE CASCADE,
                        uid TEXT NOT NULL,
                        recurrence_id TEXT NOT NULL,
                        resource_href TEXT NOT NULL REFERENCES resources(href) ON DELETE CASCADE,
                        etag TEXT,
                        event_data TEXT NOT NULL,
                        PRIMARY KEY(calendar_id, uid, recurrence_id)
                    )
                    """.trimIndent(),
                )
                statement.execute(
                    """
                    CREATE TABLE outbox(
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        operation TEXT NOT NULL CHECK(operation IN ('CREATE', 'UPDATE', 'DELETE')),
                        calendar_id TEXT NOT NULL REFERENCES calendars(id) ON DELETE CASCADE,
                        uid TEXT NOT NULL,
                        recurrence_id TEXT NOT NULL,
                        event_data TEXT NOT NULL,
                        event_etag TEXT,
                        base_resource_href TEXT,
                        base_etag TEXT,
                        base_resource_data TEXT,
                        status TEXT NOT NULL CHECK(status IN ('PENDING', 'CONFLICT')),
                        retry_count INTEGER NOT NULL DEFAULT 0 CHECK(retry_count >= 0),
                        last_error TEXT,
                        created_at INTEGER NOT NULL,
                        CHECK(
                            (operation = 'CREATE' AND base_resource_href IS NULL AND base_etag IS NULL AND base_resource_data IS NULL)
                            OR
                            (operation IN ('UPDATE', 'DELETE') AND base_resource_href IS NOT NULL AND base_etag IS NOT NULL AND base_resource_data IS NOT NULL)
                        )
                    )
                    """.trimIndent(),
                )
                statement.execute("CREATE INDEX events_by_resource ON events(resource_href)")
                statement.execute("CREATE INDEX outbox_by_status_created ON outbox(status, created_at, id)")
                statement.execute(
                    """
                    INSERT INTO calendars(id, href, display_name, description)
                    VALUES('http://127.0.0.1:5232/collection-root/cresol/old/', 'http://127.0.0.1:5232/collection-root/cresol/old/', 'Old remote', 'Kept')
                    """.trimIndent(),
                )
                statement.execute("PRAGMA user_version = $version")
            }
        }
    }

    private fun sampleCalendar() =
        CalDavCalendar(
            href = "http://127.0.0.1:5232/collection-root/cresol/calendula-test/".toHttpUrl(),
            displayName = "Integration test collection",
            description = "Only permitted test collection",
        )

    private fun sampleEvent(calendarId: String) =
        CalendarEvent(
            uid = "meeting@example.test",
            calendarId = calendarId,
            title = "Planning meeting",
            schedule =
                EventSchedule.AllDay(
                    startDate = LocalDate.parse("2026-11-17"),
                    endDateExclusive = LocalDate.parse("2026-11-18"),
                ),
        )

    private fun resource(
        calendar: CalDavCalendar,
        name: String,
        etag: String?,
        data: String,
    ) = CalDavObject(
        href =
            calendar.href
                .newBuilder()
                .addPathSegment(name)
                .build(),
        etag = etag,
        calendarData = data,
    )

    private fun fixedClock(): Clock = Clock.fixed(Instant.parse("2026-11-17T20:00:00Z"), ZoneId.of("UTC"))
}
