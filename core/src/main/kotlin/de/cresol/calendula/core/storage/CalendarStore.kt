package de.cresol.calendula.core.storage

import de.cresol.calendula.core.caldav.CalDavCalendar
import de.cresol.calendula.core.caldav.CalDavObject
import de.cresol.calendula.core.domain.CalendarEvent
import java.time.Instant

/**
 * Local cache and durable mutation queue.
 *
 * Implementations must keep remote resource data and outbox transitions
 * transactional so a restart cannot lose an edit or its conflict state.
 */
interface CalendarStore : AutoCloseable {
    fun saveCalendar(calendar: CalDavCalendar)

    fun calendars(): List<CalDavCalendar>

    fun removeUnusedCalendars(activeCalendarIds: Set<String>)

    /** Removes an app-owned local calendar and its resources/events. */
    fun deleteLocalCalendar(calendarId: String)

    /** Removes a calendar (local or synced) and its cached resources/events. */
    fun deleteCalendar(calendarId: String)

    /** Stores a resource written by the app itself, without using the remote outbox. */
    fun saveLocalResource(
        calendarId: String,
        resource: CalDavObject,
    )

    /** Removes a resource from an app-owned local calendar. */
    fun removeLocalResource(
        calendarId: String,
        href: String,
    )

    fun saveRemoteResource(
        calendarId: String,
        resource: CalDavObject,
    )

    fun replaceRemoteSnapshot(
        calendarId: String,
        resources: List<CalDavObject>,
    )

    /**
     * Applies an incremental ETag refresh: decodes and stores only the
     * upserted resources and removes resources the server no longer lists.
     */
    fun applyRemoteChanges(
        calendarId: String,
        upsertedResources: List<CalDavObject>,
        removedHrefs: Set<String>,
    )

    fun resources(calendarId: String): List<CalDavObject>

    fun events(calendarId: String): List<CalendarEvent>

    fun removeRemoteResource(
        calendarId: String,
        href: String,
    )

    fun enqueue(command: OutboxCommand): Long

    /** Replaces the latest pending create/update for this event, if present. */
    fun revisePendingEvent(event: CalendarEvent): Boolean

    /**
     * Cancels a pending create or converts a pending update to a delete.
     * Returns false when a remote-resource delete must be enqueued instead.
     */
    fun deletePendingChange(event: CalendarEvent): Boolean

    fun pendingOutbox(
        calendarId: String? = null,
        limit: Int = 100,
    ): List<OutboxEntry>

    fun allOutbox(): List<OutboxEntry>

    fun recordRetry(
        id: Long,
        message: String,
    )

    fun markConflict(
        id: Long,
        message: String,
    )

    fun requeueConflict(id: Long)

    /**
     * Resolves a conflicted outbox entry. Passing null discards the local
     * change and keeps the current server resource; passing a replacement
     * command rebases it onto the current server ETag atomically.
     */
    fun resolveConflict(
        id: Long,
        replacement: OutboxCommand?,
    )

    /**
     * Atomically stores the server's resulting resource and removes a
     * successful create/update from the outbox. A successful delete passes
     * null and removes the cached resource.
     */
    fun acknowledge(
        id: Long,
        resultingResource: CalDavObject? = null,
    )

    override fun close()
}

sealed interface OutboxCommand {
    val event: CalendarEvent

    data class Create(
        override val event: CalendarEvent,
    ) : OutboxCommand

    data class Update(
        override val event: CalendarEvent,
        val baseResource: CalDavObject,
    ) : OutboxCommand

    data class Delete(
        override val event: CalendarEvent,
        val baseResource: CalDavObject,
    ) : OutboxCommand
}

enum class OutboxStatus {
    PENDING,
    CONFLICT,
}

data class OutboxEntry(
    val id: Long,
    val command: OutboxCommand,
    val status: OutboxStatus,
    val retryCount: Int,
    val lastError: String?,
    val createdAt: Instant,
)
