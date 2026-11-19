package de.cresol.calendula.core.sync

import de.cresol.calendula.core.caldav.CalDavCalendar
import de.cresol.calendula.core.caldav.CalDavClient
import de.cresol.calendula.core.caldav.CalDavConflictException
import de.cresol.calendula.core.caldav.CalDavHttpException
import de.cresol.calendula.core.caldav.CalDavObject
import de.cresol.calendula.core.storage.CalendarStore
import de.cresol.calendula.core.storage.OutboxCommand
import java.io.IOException

data class SyncReport(
    val acknowledged: Int,
    val conflicts: Int,
    val retryableFailures: Int,
)

/**
 * Flushes one calendar's durable outbox in FIFO order.
 *
 * This is an explicit one-shot operation, not a background scheduler. Only
 * network failures, HTTP failures, and precondition conflicts are converted
 * to durable outbox state; local programming/configuration errors are allowed
 * to fail loudly without discarding the queued command.
 */
class CalDavSyncEngine(
    private val client: CalDavClient,
    private val store: CalendarStore,
    private val calendar: CalDavCalendar,
) {
    suspend fun syncPending(limit: Int = DEFAULT_BATCH_SIZE): SyncReport {
        val entries = store.pendingOutbox(calendarId = calendar.id, limit = limit)
        var acknowledged = 0
        var conflicts = 0
        var retryableFailures = 0

        for (entry in entries) {
            try {
                when (val command = entry.command) {
                    is OutboxCommand.Create -> {
                        val result = client.createEvent(calendar, command.event)
                        store.acknowledge(
                            entry.id,
                            CalDavObject(
                                href = result.href,
                                etag = result.etag,
                                calendarData = result.calendarData,
                            ),
                        )
                    }

                    is OutboxCommand.Update -> {
                        val result = client.updateEvent(calendar, command.baseResource, command.event)
                        store.acknowledge(
                            entry.id,
                            CalDavObject(
                                href = result.href,
                                etag = result.etag,
                                calendarData = result.calendarData,
                            ),
                        )
                    }

                    is OutboxCommand.Delete -> {
                        val etag =
                            command.baseResource.etag
                                ?: throw IllegalStateException("Pending delete has no base ETag.")
                        client.deleteObject(calendar, command.baseResource.href, etag)
                        store.acknowledge(entry.id)
                    }
                }
                acknowledged++
            } catch (conflict: CalDavConflictException) {
                store.markConflict(entry.id, storedMessage(conflict.message, DEFAULT_CONFLICT_MESSAGE))
                conflicts++
            } catch (failure: IOException) {
                store.recordRetry(entry.id, storedMessage(failure.message, DEFAULT_NETWORK_FAILURE_MESSAGE))
                retryableFailures++
            } catch (failure: CalDavHttpException) {
                store.recordRetry(entry.id, storedMessage(failure.message, DEFAULT_HTTP_FAILURE_MESSAGE))
                retryableFailures++
            }
        }

        return SyncReport(acknowledged, conflicts, retryableFailures)
    }

    private fun storedMessage(
        message: String?,
        fallback: String,
    ): String = message?.trim()?.takeIf(String::isNotEmpty)?.take(MAX_STORED_ERROR_LENGTH) ?: fallback

    companion object {
        private const val DEFAULT_BATCH_SIZE = 100
        private const val DEFAULT_CONFLICT_MESSAGE = "The server version changed."
        private const val DEFAULT_NETWORK_FAILURE_MESSAGE = "CalDAV network request failed."
        private const val DEFAULT_HTTP_FAILURE_MESSAGE = "CalDAV server returned an HTTP error."
        private const val MAX_STORED_ERROR_LENGTH = 2000
    }
}
