package de.cresol.calendula.core.storage

import de.cresol.calendula.core.caldav.CalDavCalendar
import de.cresol.calendula.core.caldav.CalDavObject
import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventDateTime
import de.cresol.calendula.core.domain.RecurrenceRuleEditing
import de.cresol.calendula.core.ical.IcalendarCodec
import de.cresol.calendula.core.ical.IcalendarFormatException
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import java.time.Clock
import java.time.Instant

/**
 * SQLite-backed calendar cache and durable sync outbox.
 *
 * The original iCalendar body is retained per CalDAV resource. Event rows are
 * a convenient decoded cache; pending updates retain the exact base resource
 * and ETag they were created against for conditional writes and conflict
 * reporting.
 */
class SqliteCalendarStore(
    databasePath: Path,
    private val codec: IcalendarCodec = IcalendarCodec(),
    private val clock: Clock = Clock.systemUTC(),
) : CalendarStore {
    private val connection: Connection

    init {
        val absolutePath = databasePath.toAbsolutePath()
        absolutePath.parent?.let(Files::createDirectories)
        Class.forName("org.sqlite.JDBC")
        connection = DriverManager.getConnection("jdbc:sqlite:$absolutePath")
        connection.createStatement().use { statement ->
            statement.execute("PRAGMA foreign_keys = ON")
            statement.execute("PRAGMA busy_timeout = 5000")
            statement.execute("PRAGMA journal_mode = WAL")
        }
        migrate()
    }

    @Synchronized
    override fun saveCalendar(calendar: CalDavCalendar) {
        validateCollectionUrl(calendar.href)
        connection
            .prepareStatement(
                """
                INSERT INTO calendars(id, href, display_name, description, color_hex, writable, is_local)
                VALUES(?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET
                    href = excluded.href,
                    display_name = excluded.display_name,
                    description = excluded.description,
                    color_hex = excluded.color_hex,
                    writable = excluded.writable,
                    is_local = excluded.is_local
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, calendar.id)
                statement.setString(2, calendar.href.toString())
                statement.setString(3, calendar.displayName)
                statement.setString(4, calendar.description)
                statement.setString(5, calendar.colorHex)
                statement.setInt(6, if (calendar.writable) 1 else 0)
                statement.setInt(7, if (calendar.isLocal) 1 else 0)
                statement.executeUpdate()
            }
    }

    @Synchronized
    override fun calendars(): List<CalDavCalendar> =
        connection
            .prepareStatement(
                """
                SELECT id, href, display_name, description, color_hex, writable, is_local
                FROM calendars
                ORDER BY display_name, href
                """.trimIndent(),
            ).use { statement ->
                statement.executeQuery().use { result ->
                    buildList {
                        while (result.next()) {
                            add(
                                CalDavCalendar(
                                    href = result.getString("href").toHttpUrl(),
                                    displayName = result.getString("display_name"),
                                    description = result.getString("description"),
                                    colorHex = result.getString("color_hex"),
                                    writable = result.getInt("writable") != 0,
                                    isLocal = result.getInt("is_local") != 0,
                                ),
                            )
                        }
                    }
                }
            }

    @Synchronized
    override fun removeUnusedCalendars(activeCalendarIds: Set<String>) {
        val currentCalendars = calendars()
        val staleIds =
            currentCalendars
                .filterNot { calendar -> calendar.isLocal || calendar.id in activeCalendarIds }
                .map { it.id }
        if (staleIds.isEmpty()) return
        val busyIds = allOutbox().mapTo(hashSetOf()) { it.command.event.calendarId }
        transaction {
            connection
                .prepareStatement("DELETE FROM calendars WHERE id = ?")
                .use { statement ->
                    staleIds
                        .filterNot { it in busyIds }
                        .forEach { staleId ->
                            statement.setString(1, staleId)
                            statement.executeUpdate()
                        }
                }
        }
    }

    @Synchronized
    override fun deleteLocalCalendar(calendarId: String) {
        val calendar = requireCalendar(calendarId)
        require(calendar.isLocal) { "Only local calendars can be deleted directly." }
        transaction {
            connection
                .prepareStatement("DELETE FROM calendars WHERE id = ? AND is_local = 1")
                .use { statement ->
                    statement.setString(1, calendarId)
                    statement.executeUpdate()
                }
        }
    }

    @Synchronized
    override fun deleteCalendar(calendarId: String) {
        transaction {
            connection
                .prepareStatement("DELETE FROM calendars WHERE id = ?")
                .use { statement ->
                    statement.setString(1, calendarId)
                    statement.executeUpdate()
                }
        }
    }

    @Synchronized
    override fun saveLocalResource(
        calendarId: String,
        resource: CalDavObject,
    ) {
        val calendar = requireCalendar(calendarId)
        require(calendar.isLocal) { "Local resources can only be saved to a local calendar." }
        assertResourceInCalendar(calendar.href, resource.href)
        val decodedEvents = codec.decode(resource.calendarData, calendarId, resource.etag)
        requireUniqueEventIds(decodedEvents)
        requireNoEventIdentityCollision(calendarId, resource.href.toString(), decodedEvents)
        transaction {
            saveResourceAndEvents(calendarId, resource, decodedEvents)
        }
    }

    @Synchronized
    override fun removeLocalResource(
        calendarId: String,
        href: String,
    ) {
        val calendar = requireCalendar(calendarId)
        require(calendar.isLocal) { "Local resources can only be removed from a local calendar." }
        val resourceUrl = href.toHttpUrl()
        assertResourceInCalendar(calendar.href, resourceUrl)
        transaction {
            connection
                .prepareStatement("DELETE FROM resources WHERE calendar_id = ? AND href = ?")
                .use { statement ->
                    statement.setString(1, calendarId)
                    statement.setString(2, resourceUrl.toString())
                    statement.executeUpdate()
                }
        }
    }

    @Synchronized
    override fun saveRemoteResource(
        calendarId: String,
        resource: CalDavObject,
    ) {
        val calendar = requireRemoteCalendar(calendarId)
        assertResourceInCalendar(calendar.href, resource.href)
        val decodedEvents = codec.decode(resource.calendarData, calendarId, resource.etag)
        requireUniqueEventIds(decodedEvents)
        transaction {
            saveResourceAndEvents(calendarId, resource, decodedEvents)
        }
    }

    @Synchronized
    override fun replaceRemoteSnapshot(
        calendarId: String,
        resources: List<CalDavObject>,
    ) {
        val calendar = requireRemoteCalendar(calendarId)
        val hrefs = resources.map { it.href.toString() }
        require(hrefs.distinct().size == hrefs.size) {
            "A remote snapshot contains duplicate resource URLs."
        }
        val previousResources = this.resources(calendarId)
        val previousByHref = previousResources.associateBy { it.href.toString() }
        val decoded =
            buildList {
                resources.forEach { resource ->
                    assertResourceInCalendar(calendar.href, resource.href)
                    try {
                        add(resource to codec.decode(resource.calendarData, calendarId, resource.etag))
                    } catch (_: IcalendarFormatException) {
                        // Keep a previously cached copy so one corrupt resource
                        // cannot abort a refresh or wipe what was already known.
                        // A new corrupt resource is ignored until it becomes valid.
                        if (resource.href.toString() !in previousByHref) return@forEach
                    }
                }
            }
        val allEventIds =
            decoded.flatMap { (_, events) ->
                events.map { it.uid to recurrenceKey(it.recurrenceId) }
            }
        require(allEventIds.distinct().size == allEventIds.size) {
            "A remote snapshot contains duplicate UID and RECURRENCE-ID pairs."
        }
        decoded.forEach { (_, events) -> requireUniqueEventIds(events) }
        val hrefSet = hrefs.toSet()

        transaction {
            previousResources
                .filterNot { it.href.toString() in hrefSet }
                .forEach { removeResource(calendarId, it.href.toString()) }
            decoded.forEach { (resource, events) ->
                saveResourceAndEvents(calendarId, resource, events)
            }
        }
    }

    @Synchronized
    override fun applyRemoteChanges(
        calendarId: String,
        upsertedResources: List<CalDavObject>,
        removedHrefs: Set<String>,
    ) {
        val calendar = requireRemoteCalendar(calendarId)
        val hrefs = upsertedResources.map { it.href.toString() }
        require(hrefs.distinct().size == hrefs.size) {
            "An incremental refresh contains duplicate resource URLs."
        }
        val decoded =
            buildList {
                upsertedResources.forEach { resource ->
                    assertResourceInCalendar(calendar.href, resource.href)
                    try {
                        add(resource to codec.decode(resource.calendarData, calendarId, resource.etag))
                    } catch (_: IcalendarFormatException) {
                        // Keep the previously cached copy for this href.
                    }
                }
            }
        val allEventIds =
            decoded.flatMap { (_, events) ->
                events.map { it.uid to recurrenceKey(it.recurrenceId) }
            }
        require(allEventIds.distinct().size == allEventIds.size) {
            "An incremental refresh contains duplicate UID and RECURRENCE-ID pairs."
        }
        decoded.forEach { (_, events) -> requireUniqueEventIds(events) }
        transaction {
            removedHrefs.forEach { href ->
                assertResourceInCalendar(calendar.href, href.toHttpUrl())
                removeResource(calendarId, href)
            }
            decoded.forEach { (resource, events) ->
                saveResourceAndEvents(calendarId, resource, events)
            }
        }
    }

    @Synchronized
    override fun resources(calendarId: String): List<CalDavObject> {
        requireCalendar(calendarId)
        return connection
            .prepareStatement(
                """
                SELECT href, etag, calendar_data
                FROM resources
                WHERE calendar_id = ?
                ORDER BY href
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, calendarId)
                statement.executeQuery().use { result ->
                    buildList {
                        while (result.next()) {
                            add(
                                CalDavObject(
                                    href = result.getString("href").toHttpUrl(),
                                    etag = result.getString("etag"),
                                    calendarData = result.getString("calendar_data"),
                                ),
                            )
                        }
                    }
                }
            }
    }

    @Synchronized
    override fun events(calendarId: String): List<CalendarEvent> {
        requireCalendar(calendarId)
        val visibleEvents =
            connection
                .prepareStatement(
                    """
                    SELECT event_data, etag
                    FROM events
                    WHERE calendar_id = ?
                    ORDER BY uid, recurrence_id
                    """.trimIndent(),
                ).use { statement ->
                    statement.setString(1, calendarId)
                    statement.executeQuery().use { result ->
                        buildList {
                            while (result.next()) {
                                add(
                                    decodeOneEvent(
                                        eventData = result.getString("event_data"),
                                        calendarId = calendarId,
                                        etag = result.getString("etag"),
                                    ),
                                )
                            }
                        }
                    }
                }.associateByTo(linkedMapOf()) { it.uid to recurrenceKey(it.recurrenceId) }

        val pendingEntries =
            queryOutbox(
                where = "WHERE calendar_id = ? AND status = ? ORDER BY created_at, id",
                parameters = listOf(calendarId, OutboxStatus.PENDING.name),
            )
        pendingEntries.forEach { entry ->
            val key = entry.command.event.uid to recurrenceKey(entry.command.event.recurrenceId)
            when (val command = entry.command) {
                is OutboxCommand.Create,
                is OutboxCommand.Update,
                -> visibleEvents[key] = command.event

                is OutboxCommand.Delete -> visibleEvents.keys.removeAll { it.first == command.event.uid }
            }
        }
        // A pending master update that adds EXDATEs also hides any cached
        // override for those excluded occurrences, and an edited recurrence
        // rule hides overrides the rule no longer generates.
        pendingEntries.forEach { entry ->
            val command = entry.command as? OutboxCommand.Update ?: return@forEach
            val master = command.event
            if (master.recurrenceId != null) return@forEach
            if (master.exceptionDates.isNotEmpty()) {
                val excludedKeys = master.exceptionDates.map { recurrenceKey(it) }.toSet()
                visibleEvents.keys.removeAll { key ->
                    key.first == master.uid && key.second in excludedKeys
                }
            }
            visibleEvents.entries.removeAll { (key, event) ->
                val recurrenceId = event.recurrenceId
                key.first == master.uid &&
                    key.second.isNotEmpty() &&
                    recurrenceId != null &&
                    (
                        master.recurrenceRule == null ||
                            !RecurrenceRuleEditing.matchesRule(master, recurrenceId)
                    )
            }
        }
        return visibleEvents.values.sortedWith(
            compareBy<CalendarEvent> { it.uid }
                .thenBy { recurrenceKey(it.recurrenceId) },
        )
    }

    @Synchronized
    override fun removeRemoteResource(
        calendarId: String,
        href: String,
    ) {
        val calendar = requireRemoteCalendar(calendarId)
        val resourceUrl = href.toHttpUrl()
        assertResourceInCalendar(calendar.href, resourceUrl)
        transaction {
            connection
                .prepareStatement("DELETE FROM resources WHERE calendar_id = ? AND href = ?")
                .use { statement ->
                    statement.setString(1, calendarId)
                    statement.setString(2, resourceUrl.toString())
                    statement.executeUpdate()
                }
        }
    }

    @Synchronized
    override fun enqueue(command: OutboxCommand): Long {
        val event = command.event
        requireRemoteCalendar(event.calendarId)
        validateCommand(command)

        val operation: String
        val resource: CalDavObject?
        when (command) {
            is OutboxCommand.Create -> {
                require(!hasEvent(event.calendarId, event.uid, recurrenceKey(event.recurrenceId))) {
                    "A local or remote event with this UID and recurrence ID already exists."
                }
                operation = OPERATION_CREATE
                resource = null
            }

            is OutboxCommand.Update -> {
                operation = OPERATION_UPDATE
                resource = command.baseResource
            }

            is OutboxCommand.Delete -> {
                operation = OPERATION_DELETE
                resource = command.baseResource
            }
        }

        return transaction {
            connection
                .prepareStatement(
                    """
                    INSERT INTO outbox(
                        operation, calendar_id, uid, recurrence_id, event_data, event_etag,
                        base_resource_href, base_etag, base_resource_data,
                        status, retry_count, last_error, created_at
                    ) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, NULL, ?)
                    """.trimIndent(),
                    java.sql.Statement.RETURN_GENERATED_KEYS,
                ).use { statement ->
                    statement.setString(1, operation)
                    statement.setString(2, event.calendarId)
                    statement.setString(3, event.uid)
                    statement.setString(4, recurrenceKey(event.recurrenceId))
                    statement.setString(5, codec.encode(event))
                    statement.setString(6, event.etag)
                    statement.setString(7, resource?.href?.toString())
                    statement.setString(8, resource?.etag)
                    statement.setString(9, resource?.calendarData)
                    statement.setString(10, OutboxStatus.PENDING.name)
                    statement.setLong(11, clock.millis())
                    statement.executeUpdate()
                    statement.generatedKeys.use { keys ->
                        check(keys.next()) { "SQLite did not return an outbox ID." }
                        keys.getLong(1)
                    }
                }
        }
    }

    @Synchronized
    override fun revisePendingEvent(event: CalendarEvent): Boolean {
        requireRemoteCalendar(event.calendarId)
        val pending = findLatestPendingMutation(event) ?: return false
        when (pending.operation) {
            OPERATION_CREATE -> Unit
            OPERATION_UPDATE -> {
                require(event.etag == pending.baseEtag) {
                    "Event snapshot ETag must match the queued update's base ETag."
                }
                codec.updateResource(requireNotNull(pending.baseResourceData), event)
            }

            else -> return false
        }
        connection
            .prepareStatement(
                """
                UPDATE outbox SET event_data = ?, event_etag = ?
                WHERE id = ? AND status = ?
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, codec.encode(event))
                statement.setString(2, event.etag)
                statement.setLong(3, pending.id)
                statement.setString(4, OutboxStatus.PENDING.name)
                return statement.executeUpdate() == 1
            }
    }

    @Synchronized
    override fun deletePendingChange(event: CalendarEvent): Boolean {
        requireRemoteCalendar(event.calendarId)
        val pending = findLatestPendingMutation(event) ?: return false
        return when (pending.operation) {
            OPERATION_CREATE -> {
                connection
                    .prepareStatement(
                        "DELETE FROM outbox WHERE id = ? AND status = ?",
                    ).use { statement ->
                        statement.setLong(1, pending.id)
                        statement.setString(2, OutboxStatus.PENDING.name)
                        statement.executeUpdate() == 1
                    }
            }

            OPERATION_UPDATE -> {
                require(event.etag == pending.baseEtag) {
                    "Event snapshot ETag must match the queued update's base ETag."
                }
                connection
                    .prepareStatement(
                        """
                        UPDATE outbox
                        SET operation = ?, event_data = ?, event_etag = ?
                        WHERE id = ? AND status = ?
                        """.trimIndent(),
                    ).use { statement ->
                        statement.setString(1, OPERATION_DELETE)
                        statement.setString(2, codec.encode(event))
                        statement.setString(3, event.etag)
                        statement.setLong(4, pending.id)
                        statement.setString(5, OutboxStatus.PENDING.name)
                        statement.executeUpdate() == 1
                    }
            }

            OPERATION_DELETE -> true
            else -> false
        }
    }

    @Synchronized
    override fun pendingOutbox(
        calendarId: String?,
        limit: Int,
    ): List<OutboxEntry> {
        require(limit in 1..MAX_OUTBOX_PAGE_SIZE) {
            "Outbox page size must be between 1 and $MAX_OUTBOX_PAGE_SIZE."
        }
        if (calendarId != null) requireCalendar(calendarId)
        val where =
            if (calendarId == null) {
                "WHERE status = ? ORDER BY created_at, id LIMIT ?"
            } else {
                "WHERE status = ? AND calendar_id = ? ORDER BY created_at, id LIMIT ?"
            }
        val parameters =
            if (calendarId == null) {
                listOf(OutboxStatus.PENDING.name, limit)
            } else {
                listOf(OutboxStatus.PENDING.name, calendarId, limit)
            }
        return queryOutbox(
            where = where,
            parameters = parameters,
        )
    }

    @Synchronized
    override fun allOutbox(): List<OutboxEntry> = queryOutbox(where = "ORDER BY created_at, id", parameters = emptyList())

    @Synchronized
    override fun recordRetry(
        id: Long,
        message: String,
    ) {
        val safeMessage = validateMessage(message)
        val updated =
            connection
                .prepareStatement(
                    """
                    UPDATE outbox
                    SET retry_count = retry_count + 1, last_error = ?
                    WHERE id = ? AND status = ?
                    """.trimIndent(),
                ).use { statement ->
                    statement.setString(1, safeMessage)
                    statement.setLong(2, id)
                    statement.setString(3, OutboxStatus.PENDING.name)
                    statement.executeUpdate()
                }
        check(updated == 1) { "Pending outbox entry $id does not exist." }
    }

    @Synchronized
    override fun markConflict(
        id: Long,
        message: String,
    ) {
        val safeMessage = validateMessage(message)
        val updated =
            connection
                .prepareStatement(
                    """
                    UPDATE outbox
                    SET status = ?, last_error = ?
                    WHERE id = ?
                    """.trimIndent(),
                ).use { statement ->
                    statement.setString(1, OutboxStatus.CONFLICT.name)
                    statement.setString(2, safeMessage)
                    statement.setLong(3, id)
                    statement.executeUpdate()
                }
        check(updated == 1) { "Outbox entry $id does not exist." }
    }

    @Synchronized
    override fun requeueConflict(id: Long) {
        val updated =
            connection
                .prepareStatement(
                    """
                    UPDATE outbox
                    SET status = ?, last_error = NULL
                    WHERE id = ? AND status = ?
                    """.trimIndent(),
                ).use { statement ->
                    statement.setString(1, OutboxStatus.PENDING.name)
                    statement.setLong(2, id)
                    statement.setString(3, OutboxStatus.CONFLICT.name)
                    statement.executeUpdate()
                }
        check(updated == 1) { "Conflict outbox entry $id does not exist." }
    }

    @Synchronized
    override fun resolveConflict(
        id: Long,
        replacement: OutboxCommand?,
    ) {
        transaction {
            val entry = queryOutboxById(id) ?: throw IllegalArgumentException("Outbox entry $id does not exist.")
            check(entry.status == OutboxStatus.CONFLICT) { "Outbox entry $id is not conflicted." }
            if (replacement == null) {
                connection.prepareStatement("DELETE FROM outbox WHERE id = ?").use { statement ->
                    statement.setLong(1, id)
                    check(statement.executeUpdate() == 1) { "Conflict entry $id disappeared during resolution." }
                }
                return@transaction
            }
            validateCommand(replacement)
            val event = replacement.event
            val resource =
                when (replacement) {
                    is OutboxCommand.Create -> null
                    is OutboxCommand.Update -> replacement.baseResource
                    is OutboxCommand.Delete -> replacement.baseResource
                }
            val operation =
                when (replacement) {
                    is OutboxCommand.Create -> OPERATION_CREATE
                    is OutboxCommand.Update -> OPERATION_UPDATE
                    is OutboxCommand.Delete -> OPERATION_DELETE
                }
            connection
                .prepareStatement(
                    """
                    UPDATE outbox
                    SET operation = ?, calendar_id = ?, uid = ?, recurrence_id = ?,
                        event_data = ?, event_etag = ?,
                        base_resource_href = ?, base_etag = ?, base_resource_data = ?,
                        status = ?, retry_count = 0, last_error = NULL
                    WHERE id = ? AND status = ?
                    """.trimIndent(),
                ).use { statement ->
                    statement.setString(1, operation)
                    statement.setString(2, event.calendarId)
                    statement.setString(3, event.uid)
                    statement.setString(4, recurrenceKey(event.recurrenceId))
                    statement.setString(5, codec.encode(event))
                    statement.setString(6, event.etag)
                    statement.setString(7, resource?.href?.toString())
                    statement.setString(8, resource?.etag)
                    statement.setString(9, resource?.calendarData)
                    statement.setString(10, OutboxStatus.PENDING.name)
                    statement.setLong(11, id)
                    statement.setString(12, OutboxStatus.CONFLICT.name)
                    check(statement.executeUpdate() == 1) { "Conflict entry $id disappeared during resolution." }
                }
        }
    }

    @Synchronized
    override fun acknowledge(
        id: Long,
        resultingResource: CalDavObject?,
    ) {
        transaction {
            val entry = queryOutboxById(id) ?: throw IllegalArgumentException("Outbox entry $id does not exist.")
            when (val command = entry.command) {
                is OutboxCommand.Create,
                is OutboxCommand.Update,
                -> {
                    requireNotNull(resultingResource) {
                        "A successful create or update must include its resulting server resource."
                    }
                    val calendar = requireRemoteCalendar(command.event.calendarId)
                    assertResourceInCalendar(calendar.href, resultingResource.href)
                    if (command is OutboxCommand.Update) {
                        require(resultingResource.href == command.baseResource.href) {
                            "An update acknowledgement must refer to the original resource URL."
                        }
                    }
                    val decoded = codec.decode(resultingResource.calendarData, command.event.calendarId, resultingResource.etag)
                    require(decoded.any { sameEventIdentity(it, command.event) }) {
                        "Acknowledged resource does not contain the outbox event."
                    }
                    requireUniqueEventIds(decoded)
                    saveResourceAndEvents(command.event.calendarId, resultingResource, decoded)
                }

                is OutboxCommand.Delete -> {
                    require(resultingResource == null) {
                        "A successful delete cannot include a resulting resource."
                    }
                    removeResource(command.event.calendarId, command.baseResource.href.toString())
                }
            }
            connection.prepareStatement("DELETE FROM outbox WHERE id = ?").use { statement ->
                statement.setLong(1, id)
                check(statement.executeUpdate() == 1) { "Outbox entry $id disappeared during acknowledgement." }
            }
        }
    }

    @Synchronized
    override fun close() {
        connection.close()
    }

    private fun validateCommand(command: OutboxCommand) {
        when (command) {
            is OutboxCommand.Create -> Unit

            is OutboxCommand.Update -> {
                validateBaseResource(command.event, command.baseResource)
                codec.updateResource(command.baseResource.calendarData, command.event)
            }

            is OutboxCommand.Delete -> {
                validateBaseResource(command.event, command.baseResource)
                val baseEvents =
                    codec.decode(
                        command.baseResource.calendarData,
                        command.event.calendarId,
                        command.baseResource.etag,
                    )
                require(baseEvents.any { sameEventIdentity(it, command.event) }) {
                    "Delete base resource does not contain the requested event."
                }
            }
        }
    }

    private fun validateBaseResource(
        event: CalendarEvent,
        resource: CalDavObject,
    ) {
        requireNotNull(resource.etag) { "Updating or deleting requires the resource's current ETag." }
        require(resource.etag.isNotBlank()) { "Resource ETag must not be blank." }
        require(event.etag == resource.etag) {
            "Event snapshot ETag must match the base resource ETag."
        }
        val calendar = requireRemoteCalendar(event.calendarId)
        assertResourceInCalendar(calendar.href, resource.href)
    }

    private fun saveResourceAndEvents(
        calendarId: String,
        resource: CalDavObject,
        events: List<CalendarEvent>,
    ) {
        connection
            .prepareStatement(
                """
                INSERT INTO resources(href, calendar_id, etag, calendar_data, updated_at)
                VALUES(?, ?, ?, ?, ?)
                ON CONFLICT(href) DO UPDATE SET
                    calendar_id = excluded.calendar_id,
                    etag = excluded.etag,
                    calendar_data = excluded.calendar_data,
                    updated_at = excluded.updated_at
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, resource.href.toString())
                statement.setString(2, calendarId)
                statement.setString(3, resource.etag)
                statement.setString(4, resource.calendarData)
                statement.setLong(5, clock.millis())
                statement.executeUpdate()
            }

        connection
            .prepareStatement("DELETE FROM events WHERE resource_href = ?")
            .use { statement ->
                statement.setString(1, resource.href.toString())
                statement.executeUpdate()
            }

        events.forEach { event -> saveEvent(resource.href.toString(), event) }
    }

    private fun saveEvent(
        resourceHref: String,
        event: CalendarEvent,
    ) {
        connection
            .prepareStatement(
                """
                INSERT INTO events(
                    calendar_id, uid, recurrence_id, resource_href, etag, event_data
                ) VALUES(?, ?, ?, ?, ?, ?)
                ON CONFLICT(calendar_id, uid, recurrence_id) DO UPDATE SET
                    resource_href = excluded.resource_href,
                    etag = excluded.etag,
                    event_data = excluded.event_data
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, event.calendarId)
                statement.setString(2, event.uid)
                statement.setString(3, recurrenceKey(event.recurrenceId))
                statement.setString(4, resourceHref)
                statement.setString(5, event.etag)
                statement.setString(6, codec.encode(event))
                statement.executeUpdate()
            }
    }

    private fun removeResource(
        calendarId: String,
        href: String,
    ) {
        connection
            .prepareStatement("DELETE FROM resources WHERE calendar_id = ? AND href = ?")
            .use { statement ->
                statement.setString(1, calendarId)
                statement.setString(2, href)
                statement.executeUpdate()
            }
    }

    private fun queryOutbox(
        where: String,
        parameters: List<Any>,
    ): List<OutboxEntry> {
        val sql =
            """
            SELECT id, operation, calendar_id, uid, event_data, event_etag,
                   base_resource_href, base_etag, base_resource_data,
                   status, retry_count, last_error, created_at
            FROM outbox
            $where
            """.trimIndent()
        return connection.prepareStatement(sql).use { statement ->
            parameters.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
            statement.executeQuery().use { result ->
                buildList {
                    while (result.next()) add(result.toOutboxEntry())
                }
            }
        }
    }

    private fun queryOutboxById(id: Long): OutboxEntry? =
        queryOutbox(
            where = "WHERE id = ?",
            parameters = listOf(id),
        ).singleOrNull()

    private fun ResultSet.toOutboxEntry(): OutboxEntry {
        val calendarId = getString("calendar_id")
        val event =
            decodeOneEvent(
                eventData = getString("event_data"),
                calendarId = calendarId,
                etag = getString("event_etag"),
            )
        val resourceHref = getString("base_resource_href")
        val command =
            when (getString("operation")) {
                OPERATION_CREATE -> OutboxCommand.Create(event)
                OPERATION_UPDATE ->
                    OutboxCommand.Update(
                        event = event,
                        baseResource =
                            CalDavObject(
                                href = requireNotNull(resourceHref).toHttpUrl(),
                                etag = getString("base_etag"),
                                calendarData = getString("base_resource_data"),
                            ),
                    )

                OPERATION_DELETE ->
                    OutboxCommand.Delete(
                        event = event,
                        baseResource =
                            CalDavObject(
                                href = requireNotNull(resourceHref).toHttpUrl(),
                                etag = getString("base_etag"),
                                calendarData = getString("base_resource_data"),
                            ),
                    )

                else -> error("Unknown operation in SQLite outbox.")
            }
        return OutboxEntry(
            id = getLong("id"),
            command = command,
            status = OutboxStatus.valueOf(getString("status")),
            retryCount = getInt("retry_count"),
            lastError = getString("last_error"),
            createdAt = Instant.ofEpochMilli(getLong("created_at")),
        )
    }

    private fun decodeOneEvent(
        eventData: String,
        calendarId: String,
        etag: String?,
    ): CalendarEvent {
        val events = codec.decode(eventData, calendarId, etag)
        check(events.size == 1) { "Stored event payload must contain exactly one VEVENT." }
        return events.single()
    }

    private fun requireCalendar(calendarId: String): StoredCalendar {
        connection
            .prepareStatement(
                "SELECT href, display_name, description, is_local FROM calendars WHERE id = ?",
            ).use { statement ->
                statement.setString(1, calendarId)
                statement.executeQuery().use { result ->
                    check(result.next()) { "Calendar '$calendarId' is not present in the local store." }
                    return StoredCalendar(
                        href = result.getString("href").toHttpUrl(),
                        displayName = result.getString("display_name"),
                        description = result.getString("description"),
                        isLocal = result.getInt("is_local") != 0,
                    )
                }
            }
    }

    private fun requireRemoteCalendar(calendarId: String): StoredCalendar {
        val calendar = requireCalendar(calendarId)
        require(!calendar.isLocal) { "Local calendars do not use CalDAV sync." }
        return calendar
    }

    private fun requireNoEventIdentityCollision(
        calendarId: String,
        resourceHref: String,
        events: List<CalendarEvent>,
    ) {
        events.forEach { event ->
            val collision =
                connection
                    .prepareStatement(
                        """
                        SELECT 1 FROM events
                        WHERE calendar_id = ? AND uid = ? AND recurrence_id = ? AND resource_href <> ?
                        LIMIT 1
                        """.trimIndent(),
                    ).use { statement ->
                        statement.setString(1, calendarId)
                        statement.setString(2, event.uid)
                        statement.setString(3, recurrenceKey(event.recurrenceId))
                        statement.setString(4, resourceHref)
                        statement.executeQuery().use(ResultSet::next)
                    }
            require(!collision) { "A local calendar already contains this UID and recurrence ID." }
        }
    }

    private fun hasEvent(
        calendarId: String,
        uid: String,
        recurrenceId: String,
    ): Boolean =
        connection
            .prepareStatement(
                """
                SELECT 1 FROM events
                WHERE calendar_id = ? AND uid = ? AND recurrence_id = ?
                UNION ALL
                SELECT 1 FROM outbox
                WHERE calendar_id = ? AND uid = ? AND recurrence_id = ?
                LIMIT 1
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, calendarId)
                statement.setString(2, uid)
                statement.setString(3, recurrenceId)
                statement.setString(4, calendarId)
                statement.setString(5, uid)
                statement.setString(6, recurrenceId)
                statement.executeQuery().use(ResultSet::next)
            }

    private fun findLatestPendingMutation(event: CalendarEvent): PendingMutation? =
        connection
            .prepareStatement(
                """
                SELECT id, operation, base_etag, base_resource_data
                FROM outbox
                WHERE calendar_id = ? AND uid = ? AND recurrence_id = ? AND status = ?
                ORDER BY id DESC
                LIMIT 1
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, event.calendarId)
                statement.setString(2, event.uid)
                statement.setString(3, recurrenceKey(event.recurrenceId))
                statement.setString(4, OutboxStatus.PENDING.name)
                statement.executeQuery().use { result ->
                    if (!result.next()) {
                        null
                    } else {
                        PendingMutation(
                            id = result.getLong("id"),
                            operation = result.getString("operation"),
                            baseEtag = result.getString("base_etag"),
                            baseResourceData = result.getString("base_resource_data"),
                        )
                    }
                }
            }

    private fun requireUniqueEventIds(events: List<CalendarEvent>) {
        val identities = events.map { it.uid to recurrenceKey(it.recurrenceId) }
        require(identities.distinct().size == identities.size) {
            "A CalDAV resource contains duplicate UID and RECURRENCE-ID pairs."
        }
    }

    private fun sameEventIdentity(
        left: CalendarEvent,
        right: CalendarEvent,
    ): Boolean =
        left.uid == right.uid &&
            left.calendarId == right.calendarId &&
            recurrenceKey(left.recurrenceId) == recurrenceKey(right.recurrenceId)

    private fun recurrenceKey(value: EventDateTime?): String =
        when (value) {
            null -> ""
            is EventDateTime.Date -> "D:${value.value}"
            is EventDateTime.Floating -> "F:${value.value}"
            is EventDateTime.Zoned -> "Z:${value.value.toInstant()}[${value.value.zone.id}]"
        }

    private fun validateMessage(message: String): String {
        require(message.isNotBlank()) { "Outbox status message must not be blank." }
        require(message.length <= MAX_STATUS_MESSAGE_LENGTH) {
            "Outbox status message exceeds $MAX_STATUS_MESSAGE_LENGTH characters."
        }
        return message
    }

    private fun validateCollectionUrl(url: HttpUrl) {
        require(url.scheme == "https" || url.scheme == "http") {
            "Calendar URL must use HTTP or HTTPS."
        }
        require(url.username.isEmpty() && url.password.isEmpty()) {
            "Calendar URL must not contain user information."
        }
        require(url.query == null && url.fragment == null) {
            "Calendar URL must not contain a query or fragment."
        }
        require(url.encodedPath.endsWith('/')) { "Calendar collection URL must end with '/'." }
        if (url.scheme == "http") {
            require(url.host == "localhost" || url.host == "127.0.0.1" || url.host == "::1") {
                "Unencrypted calendar URLs are permitted only on loopback."
            }
        }
    }

    private fun assertResourceInCalendar(
        collection: HttpUrl,
        resource: HttpUrl,
    ) {
        validateCollectionUrl(collection)
        require(resource.scheme == collection.scheme && resource.host == collection.host && resource.port == collection.port) {
            "Calendar resource URL must use the calendar's origin."
        }
        require(resource.username.isEmpty() && resource.password.isEmpty()) {
            "Calendar resource URL must not contain user information."
        }
        require(resource.query == null && resource.fragment == null) {
            "Calendar resource URL must not contain a query or fragment."
        }
        val parentPath = resource.encodedPath.substringBeforeLast('/', "").let { "$it/" }
        require(parentPath == collection.encodedPath) {
            "Calendar resource must be a direct child of its collection."
        }
        require(resource.encodedPathSegments.lastOrNull()?.endsWith(".ics") == true) {
            "Calendar resource URL must end in .ics."
        }
    }

    private fun <T> transaction(block: () -> T): T {
        val previousAutoCommit = connection.autoCommit
        connection.autoCommit = false
        try {
            val result = block()
            connection.commit()
            return result
        } catch (failure: Throwable) {
            connection.rollback()
            throw failure
        } finally {
            connection.autoCommit = previousAutoCommit
        }
    }

    private fun migrate() {
        val currentVersion =
            connection.createStatement().use { statement ->
                statement.executeQuery("PRAGMA user_version").use { result ->
                    check(result.next()) { "Could not read SQLite schema version." }
                    result.getInt(1)
                }
            }
        require(currentVersion <= DATABASE_VERSION) {
            "Database schema version $currentVersion is newer than this application supports."
        }
        if (currentVersion == DATABASE_VERSION) return
        if (currentVersion > 0) {
            transaction {
                connection.createStatement().use { statement ->
                    if (currentVersion < 2) {
                        statement.execute("ALTER TABLE calendars ADD COLUMN color_hex TEXT")
                        statement.execute("ALTER TABLE calendars ADD COLUMN writable INTEGER NOT NULL DEFAULT 1")
                    }
                    if (currentVersion < 3) {
                        statement.execute("ALTER TABLE calendars ADD COLUMN is_local INTEGER NOT NULL DEFAULT 0")
                    }
                    statement.execute("PRAGMA user_version = $DATABASE_VERSION")
                }
            }
            return
        }

        transaction {
            connection.createStatement().use { statement ->
                statement.execute(
                    """
                    CREATE TABLE calendars(
                        id TEXT PRIMARY KEY NOT NULL,
                        href TEXT NOT NULL UNIQUE,
                        display_name TEXT,
                        description TEXT,
                        color_hex TEXT,
                        writable INTEGER NOT NULL DEFAULT 1,
                        is_local INTEGER NOT NULL DEFAULT 0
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
                statement.execute("PRAGMA user_version = $DATABASE_VERSION")
            }
        }
    }

    private data class StoredCalendar(
        val href: HttpUrl,
        val displayName: String?,
        val description: String?,
        val isLocal: Boolean,
    )

    private data class PendingMutation(
        val id: Long,
        val operation: String,
        val baseEtag: String?,
        val baseResourceData: String?,
    )

    companion object {
        private const val DATABASE_VERSION = 3
        private const val OPERATION_CREATE = "CREATE"
        private const val OPERATION_UPDATE = "UPDATE"
        private const val OPERATION_DELETE = "DELETE"
        private const val MAX_OUTBOX_PAGE_SIZE = 1000
        private const val MAX_STATUS_MESSAGE_LENGTH = 2000
    }
}
