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
    val writableCalendarIds: Set<String> = emptySet(),
)

internal data class CalendarRefreshResult(
    val snapshot: CalendarSessionSnapshot,
    val syncReport: SyncReport?,
)

/**
 * Desktop-facing orchestration for the SQLite cache, CalDAV reader/writer,
 * outbox, and sync engine.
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
        val preSyncReport = flushPending(store.calendars(), credentials)

        val reader = CalDavClient(serviceUrl, credentials = credentials)
        val discovered = reader.discover()
        discovered.calendars.forEach { calendar ->
            store.saveCalendar(calendar)
            val resources = reader.listObjects(calendar)
            store.replaceRemoteSnapshot(calendar.id, resources)
        }
        store.removeUnusedCalendars(discovered.calendars.mapTo(hashSetOf()) { it.id })

        val postSyncReport = flushPending(discovered.calendars, credentials)
        val combinedReport = combineReports(preSyncReport, postSyncReport)
        return CalendarRefreshResult(snapshot(), combinedReport)
    }

    suspend fun pushPending(): CalendarRefreshResult {
        val credentials = credentialProvider()
        val report = flushPending(store.calendars(), credentials)
        return CalendarRefreshResult(snapshot(), report)
    }

    private suspend fun flushPending(
        calendars: List<CalDavCalendar>,
        credentials: CalDavCredentials?,
    ): SyncReport? {
        var acknowledged = 0
        var conflicts = 0
        var retryableFailures = 0
        var ranAny = false
        for (calendar in calendars) {
            if (!isWritableCalendar(calendar)) continue
            if (store.pendingOutbox(calendarId = calendar.id).isEmpty()) continue
            val writer =
                CalDavClient(
                    serviceUrl = serviceUrl,
                    writePolicy = CalDavWritePolicy.CollectionOnly(calendar.href),
                    credentials = credentials,
                )
            val report = CalDavSyncEngine(writer, store, calendar).syncPending()
            ranAny = true
            acknowledged += report.acknowledged
            conflicts += report.conflicts
            retryableFailures += report.retryableFailures
        }
        return if (ranAny) SyncReport(acknowledged, conflicts, retryableFailures) else null
    }

    private fun combineReports(
        first: SyncReport?,
        second: SyncReport?,
    ): SyncReport? =
        when {
            first == null -> second
            second == null -> first
            else ->
                SyncReport(
                    acknowledged = first.acknowledged + second.acknowledged,
                    conflicts = first.conflicts + second.conflicts,
                    retryableFailures = first.retryableFailures + second.retryableFailures,
                )
        }

    fun createEvent(event: CalendarEvent) {
        requireWritableCalendar(event.calendarId)
        store.enqueue(OutboxCommand.Create(event))
    }

    /**
     * Creates a recurrence set in one CalDAV resource. Restored backups can
     * contain a master plus RECURRENCE-ID overrides, which must be written
     * together instead of as separate creates for the same UID.
     */
    suspend fun createEventGroup(events: List<CalendarEvent>) {
        writeEventGroup(events, baseCalendarData = null)
    }

    private suspend fun writeEventGroup(
        events: List<CalendarEvent>,
        baseCalendarData: String?,
    ) {
        require(events.isNotEmpty()) { "At least one event is required." }
        val calendarId = events.first().calendarId
        require(events.all { it.calendarId == calendarId }) {
            "All events in a group must target the same calendar."
        }
        require(events.all { it.uid == events.first().uid }) {
            "All events in a group must share a UID."
        }
        requireWritableCalendar(calendarId)
        require(events.map { it.uid to it.recurrenceId }.distinct().size == events.size) {
            "An event group cannot contain duplicate identities."
        }
        val calendar =
            store.calendars().firstOrNull { it.id == calendarId }
                ?: throw IllegalStateException("The target calendar is no longer available.")
        val outboxId = store.enqueue(OutboxCommand.Create(events.first()))
        try {
            val writer =
                CalDavClient(
                    serviceUrl = serviceUrl,
                    writePolicy = CalDavWritePolicy.CollectionOnly(calendar.href),
                    credentials = credentialProvider(),
                )
            val result = writer.createEventGroup(calendar, events, baseCalendarData)
            store.acknowledge(
                outboxId,
                de.cresol.calendula.core.caldav.CalDavObject(
                    href = result.href,
                    etag = result.etag,
                    calendarData = result.calendarData,
                ),
            )
        } catch (failure: Exception) {
            store.deletePendingChange(events.first())
            throw failure
        }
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

    /**
     * Re-files a recurrence set into another calendar. The target resource is
     * written first, preserving overrides and unmodelled properties from the
     * source resource; only after that succeeds is the source deletion queued.
     * A failed create therefore leaves the source untouched.
     */
    suspend fun moveEvent(
        original: CalendarEvent,
        updated: CalendarEvent,
    ) {
        require(updated.calendarId != original.calendarId) {
            "moveEvent needs a different target calendar."
        }
        require(updated.uid == original.uid && updated.recurrenceId == original.recurrenceId) {
            "An event move cannot change its identity."
        }
        requireWritableCalendar(original.calendarId)
        requireWritableCalendar(updated.calendarId)
        val sourceResource =
            store
                .resources(original.calendarId)
                .firstOrNull { resource ->
                    codec
                        .decode(resource.calendarData, original.calendarId, resource.etag)
                        .any { sameIdentity(it, original) }
                } ?: throw IllegalStateException("The event's original CalDAV resource is no longer cached.")
        val family =
            store
                .events(original.calendarId)
                .filter { it.uid == original.uid }
                .map { event ->
                    val moved = if (sameIdentity(event, original)) updated else event
                    moved.copy(calendarId = updated.calendarId, etag = null)
                }
        writeEventGroup(family, baseCalendarData = sourceResource.calendarData)
        deleteEvent(original)
    }

    fun updateTitle(
        event: CalendarEvent,
        title: String,
    ) {
        updateEvent(event, event.copy(title = title))
    }

    fun deleteEvent(event: CalendarEvent) {
        requireWritableCalendar(event.calendarId)
        // A RECURRENCE-ID override is one component of a shared series resource.
        // Deleting it must exclude that occurrence without dropping the master.
        val recurrenceId = event.recurrenceId
        if (recurrenceId != null) {
            deleteOccurrence(event, recurrenceId)
            return
        }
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

    /**
     * Excludes one occurrence of a recurring series by adding an EXDATE to its
     * master. Any matching override is removed by the codec when the resource
     * is updated, so the rest of the series and its unmodelled data survive.
     */
    fun deleteOccurrence(
        event: CalendarEvent,
        occurrence: de.cresol.calendula.core.domain.EventDateTime,
    ) {
        requireWritableCalendar(event.calendarId)
        val master =
            if (event.recurrenceId == null) {
                event
            } else {
                store
                    .events(event.calendarId)
                    .firstOrNull { it.uid == event.uid && it.recurrenceId == null }
                    ?: throw IllegalStateException("The recurring series master is no longer cached.")
            }
        require(master.recurrenceRule != null || master.exceptionDates.isNotEmpty()) {
            "Only recurring events can have a single occurrence deleted."
        }
        if (sameOccurrence(master.exceptionDates, occurrence)) return
        updateEvent(master, master.copy(exceptionDates = master.exceptionDates + occurrence))
    }

    private fun sameOccurrence(
        existing: List<de.cresol.calendula.core.domain.EventDateTime>,
        target: de.cresol.calendula.core.domain.EventDateTime,
    ): Boolean =
        existing.any { value ->
            when {
                value is de.cresol.calendula.core.domain.EventDateTime.Date &&
                    target is de.cresol.calendula.core.domain.EventDateTime.Date ->
                    value.value == target.value
                value is de.cresol.calendula.core.domain.EventDateTime.Floating &&
                    target is de.cresol.calendula.core.domain.EventDateTime.Floating ->
                    value.value == target.value
                value is de.cresol.calendula.core.domain.EventDateTime.Zoned &&
                    target is de.cresol.calendula.core.domain.EventDateTime.Zoned ->
                    value.value.toInstant() == target.value.toInstant()
                else -> value == target
            }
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
        val writableCalendars = calendars.filter(::isWritableCalendar)
        val writableCalendarIds = writableCalendars.mapTo(hashSetOf()) { it.id }
        val writableCalendarId =
            (
                writableCalendars.firstOrNull {
                    it.displayName.equals(DEFAULT_WRITABLE_CALENDAR_NAME, ignoreCase = true)
                } ?: writableCalendars.firstOrNull()
            )?.id
        return CalendarSessionSnapshot(
            calendars = calendars,
            events = events,
            writableCalendarId = writableCalendarId,
            pendingCreateIds = pendingCreateIds,
            writableCalendarIds = writableCalendarIds,
        )
    }

    private fun requireWritableCalendar(calendarId: String) {
        require(calendarId in snapshot().writableCalendarIds) {
            "This calendar is read-only and cannot be modified."
        }
    }

    private fun isWritableCalendar(calendar: CalDavCalendar): Boolean =
        calendar.writable &&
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
        private const val DEFAULT_WRITABLE_CALENDAR_NAME = "Official"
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
