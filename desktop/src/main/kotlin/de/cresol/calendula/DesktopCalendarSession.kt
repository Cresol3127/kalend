package de.cresol.calendula

import de.cresol.calendula.core.caldav.CalDavCalendar
import de.cresol.calendula.core.caldav.CalDavClient
import de.cresol.calendula.core.caldav.CalDavCredentials
import de.cresol.calendula.core.caldav.CalDavWritePolicy
import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventEditSnapshot
import de.cresol.calendula.core.ical.IcalendarCodec
import de.cresol.calendula.core.storage.CalendarStore
import de.cresol.calendula.core.storage.OutboxCommand
import de.cresol.calendula.core.storage.OutboxStatus
import de.cresol.calendula.core.storage.SqliteCalendarStore
import de.cresol.calendula.core.sync.CalDavSyncEngine
import de.cresol.calendula.core.sync.SyncReport
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.nio.file.Path

internal data class CalendarSessionSnapshot(
    val calendars: List<CalDavCalendar>,
    val events: List<CalendarEvent>,
    val writableCalendarId: String?,
    val pendingCreateIds: Set<String>,
)

internal data class CalendarRefreshResult(
    val snapshot: CalendarSessionSnapshot,
    val syncReport: SyncReport?,
)

/**
 * Desktop-facing orchestration for the SQLite cache, CalDAV reader, outbox,
 * and one-shot sync engine. The configured endpoint is read-only by default;
 * only the exact development collection can be used for writes.
 */
internal class DesktopCalendarSession(
    private val account: CalDavAccountConfiguration = CalDavAccountSettings().load(),
    private val credentialProvider: () -> CalDavCredentials? = {
        CalDavAccountSettings().credentials(account)
    },
    private val store: CalendarStore = SqliteCalendarStore(defaultDatabasePath(account)),
    private val codec: IcalendarCodec = IcalendarCodec(),
) : AutoCloseable {
    private val serviceUrl: HttpUrl = account.serviceUrl.toHttpUrl()

    fun cachedSnapshot(): CalendarSessionSnapshot = snapshot()

    suspend fun refreshAndSync(): CalendarRefreshResult {
        val credentials = credentialProvider()
        val reader = CalDavClient(serviceUrl, credentials = credentials)
        val discovered = reader.discover()
        discovered.calendars.forEach { calendar ->
            store.saveCalendar(calendar)
            val resources = reader.listObjects(calendar)
            store.replaceRemoteSnapshot(calendar.id, resources)
        }

        val writableCalendar =
            discovered.calendars.firstOrNull(::isWritableTestCollection)
        val syncReport =
            writableCalendar?.let { calendar ->
                val writer =
                    CalDavClient(
                        serviceUrl = serviceUrl,
                        writePolicy = CalDavWritePolicy.TestCollectionOnly(calendar.href),
                        credentials = credentials,
                    )
                CalDavSyncEngine(writer, store, calendar).syncPending()
            }
        return CalendarRefreshResult(snapshot(), syncReport)
    }

    fun createEvent(event: CalendarEvent) {
        requireWritableCalendar(event.calendarId)
        store.enqueue(OutboxCommand.Create(event))
    }

    fun updateEvent(
        original: CalendarEvent,
        updated: CalendarEvent,
    ) {
        requireWritableCalendar(original.calendarId)
        require(updated.uid == original.uid && updated.recurrenceId == original.recurrenceId) {
            "An event edit cannot change its identity."
        }
        require(updated.calendarId == original.calendarId) {
            "Moving an event to another calendar is not supported yet."
        }
        require(
            updated.recurrenceRule == original.recurrenceRule &&
                updated.exceptionDates == original.exceptionDates,
        ) {
            "Recurrence editing is not supported yet."
        }
        require(updated.title.isNotBlank()) { "Event title must not be blank." }

        val current =
            store
                .events(original.calendarId)
                .firstOrNull { sameIdentity(it, original) }
                ?: throw IllegalStateException("The event is no longer in the calendar cache.")
        check(EventEditSnapshot.from(original).matchesCurrent(current)) {
            "The event changed while it was being edited. Refresh and review the latest version."
        }
        val update = updated.copy(etag = original.etag)
        if (store.revisePendingEvent(update)) return

        val resource =
            store
                .resources(original.calendarId)
                .firstOrNull { resource ->
                    codec
                        .decode(resource.calendarData, original.calendarId, resource.etag)
                        .any { sameIdentity(it, original) }
                } ?: throw IllegalStateException("The event's original CalDAV resource is no longer cached.")
        require(resource.etag != null && resource.etag == original.etag) {
            "The event has no current ETag. Refresh it before saving changes."
        }
        store.enqueue(OutboxCommand.Update(update, resource))
    }

    fun updateTitle(
        event: CalendarEvent,
        title: String,
    ) {
        updateEvent(event, event.copy(title = title))
    }

    fun deleteEvent(event: CalendarEvent) {
        requireWritableCalendar(event.calendarId)
        if (store.deletePendingChange(event)) return
        val resource =
            store
                .resources(event.calendarId)
                .firstOrNull { resource ->
                    codec
                        .decode(resource.calendarData, event.calendarId, resource.etag)
                        .any { sameIdentity(it, event) }
                } ?: throw IllegalStateException("The event's original CalDAV resource is no longer cached.")
        store.enqueue(OutboxCommand.Delete(event, resource))
    }

    override fun close() {
        store.close()
    }

    private fun snapshot(): CalendarSessionSnapshot {
        val calendars = store.calendars()
        val events = calendars.flatMap { calendar -> store.events(calendar.id) }
        val pendingCreateIds =
            store
                .pendingOutbox()
                .filter { it.status == OutboxStatus.PENDING && it.command is OutboxCommand.Create }
                .map { it.command.event.uiIdentity() }
                .toSet()
        val writableCalendarId =
            calendars
                .firstOrNull(::isWritableTestCollection)
                ?.id
        return CalendarSessionSnapshot(calendars, events, writableCalendarId, pendingCreateIds)
    }

    private fun requireWritableCalendar(calendarId: String) {
        require(snapshot().writableCalendarId == calendarId) {
            "Only the explicit calendula-test collection can be edited."
        }
    }

    private fun isWritableTestCollection(calendar: CalDavCalendar): Boolean =
        calendar.href.encodedPath == TEST_COLLECTION_PATH &&
            calendar.href.scheme == serviceUrl.scheme &&
            calendar.href.host == serviceUrl.host &&
            calendar.href.port == serviceUrl.port

    private fun sameIdentity(
        left: CalendarEvent,
        right: CalendarEvent,
    ): Boolean = left.uid == right.uid && left.recurrenceId == right.recurrenceId

    private fun CalendarEvent.uiIdentity(): String {
        val recurrence =
            when (val value = recurrenceId) {
                null -> "master"
                is de.cresol.calendula.core.domain.EventDateTime.Date -> "date:${value.value}"
                is de.cresol.calendula.core.domain.EventDateTime.Floating -> "floating:${value.value}"
                is de.cresol.calendula.core.domain.EventDateTime.Zoned ->
                    "zoned:${value.value.toInstant()}[${value.value.zone.id}]"
            }
        return "$uid|$recurrence"
    }

    companion object {
        private const val TEST_COLLECTION_PATH = "/collection-root/cresol/calendula-test/"
        private const val DEFAULT_SERVICE_URL = "http://127.0.0.1:5232/"

        private fun defaultDatabasePath(account: CalDavAccountConfiguration): Path {
            val configuredDataHome = System.getenv("XDG_DATA_HOME")
            val dataHome =
                if (configuredDataHome.isNullOrBlank()) {
                    Path.of(System.getProperty("user.home"), ".local", "share")
                } else {
                    Path.of(configuredDataHome)
                }
            val accountDirectory = dataHome.resolve("calendula-desktop")
            if (account.serviceUrl == DEFAULT_SERVICE_URL && account.username.isBlank()) {
                return accountDirectory.resolve("calendar.sqlite")
            }
            val accountKey = "${account.serviceUrl}\n${account.username}".toByteArray()
            val digest =
                java.security.MessageDigest
                    .getInstance("SHA-256")
                    .digest(accountKey)
                    .take(12)
                    .joinToString("") { byte -> "%02x".format(byte) }
            return accountDirectory.resolve("accounts").resolve("$digest.sqlite")
        }
    }
}
