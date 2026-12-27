package de.cresol.calendula

import de.cresol.calendula.core.caldav.CalDavCalendar
import de.cresol.calendula.core.caldav.CalDavClient
import de.cresol.calendula.core.caldav.CalDavCredentials
import de.cresol.calendula.core.caldav.CalDavObject
import de.cresol.calendula.core.caldav.CalDavWritePolicy
import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventDateTime
import de.cresol.calendula.core.domain.EventEditSnapshot
import de.cresol.calendula.core.domain.EventSchedule
import de.cresol.calendula.core.domain.RecurrenceEditScope
import de.cresol.calendula.core.domain.RecurrenceRuleEditing
import de.cresol.calendula.core.ical.IcalendarCodec
import de.cresol.calendula.core.storage.CalendarStore
import de.cresol.calendula.core.storage.OutboxCommand
import de.cresol.calendula.core.storage.OutboxEntry
import de.cresol.calendula.core.storage.OutboxStatus
import de.cresol.calendula.core.storage.SqliteCalendarStore
import de.cresol.calendula.core.sync.CalDavSyncEngine
import de.cresol.calendula.core.sync.SyncReport
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.nio.file.Path
import java.util.UUID

internal data class CalendarSessionSnapshot(
    val calendars: List<CalDavCalendar>,
    val events: List<CalendarEvent>,
    val writableCalendarId: String?,
    val pendingCreateIds: Set<String>,
    val writableCalendarIds: Set<String> = emptySet(),
    val conflicts: List<OutboxEntry> = emptyList(),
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
            refreshCalendar(reader, calendar)
        }
        store.removeUnusedCalendars(discovered.calendars.mapTo(hashSetOf()) { it.id })

        val postSyncReport = flushPending(discovered.calendars, credentials)
        val combinedReport = combineReports(preSyncReport, postSyncReport)
        return CalendarRefreshResult(snapshot(), combinedReport)
    }

    /**
     * Refresh compares the server's href/ETag listing against the cached
     * resources, downloads only new or changed bodies through multiget, and
     * removes cached resources the server no longer lists.
     */
    private suspend fun refreshCalendar(
        reader: CalDavClient,
        calendar: CalDavCalendar,
    ) {
        val cachedByHref = store.resources(calendar.id).associateBy { it.href.toString() }
        val states = reader.listResourceStates(calendar)
        val remoteHrefs = states.mapTo(hashSetOf()) { it.href.toString() }
        val changedStates =
            states.filter { state ->
                val cached = cachedByHref[state.href.toString()]
                cached == null || state.etag == null || cached.etag != state.etag
            }
        val fetchedByHref =
            reader
                .multigetObjects(calendar, changedStates.map { it.href })
                .associateBy { it.href.toString() }
        val upserted =
            changedStates.mapNotNull { state ->
                fetchedByHref[state.href.toString()]?.let { resource ->
                    if (resource.etag == null) resource.copy(etag = state.etag) else resource
                }
            }
        val removedHrefs = cachedByHref.keys - remoteHrefs
        store.applyRemoteChanges(calendar.id, upserted, removedHrefs)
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
            if (calendar.isLocal || !isWritableCalendar(calendar)) continue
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
        val calendar = requireCalendar(event.calendarId)
        if (calendar.isLocal) {
            storeLocalEventGroup(calendar, listOf(event), baseCalendarData = null)
            return
        }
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
        val calendar = requireCalendar(calendarId)
        if (calendar.isLocal) {
            storeLocalEventGroup(calendar, events, baseCalendarData)
            return
        }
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
        if (requireCalendar(original.calendarId).isLocal) {
            val resource = requireResourceFor(original)
            require(resource.etag != null && resource.etag == original.etag) {
                "The event has no current ETag. Refresh it before saving changes."
            }
            saveLocalUpdatedResource(original.calendarId, resource, update)
            return
        }
        if (store.revisePendingEvent(update)) return

        val resource = requireResourceFor(original)
        require(resource.etag != null && resource.etag == original.etag) {
            "The event has no current ETag. Refresh it before saving changes."
        }
        store.enqueue(OutboxCommand.Update(update, resource))
    }

    /**
     * Applies an edit to one occurrence. When the occurrence is a generated
     * instance of a recurring master, the change is stored as a
     * RECURRENCE-ID override inside the same resource, preserving the master
     * and all unmodelled data.
     */
    fun updateOccurrence(
        original: CalendarEvent,
        occurrence: EventDateTime,
        updated: CalendarEvent,
    ) {
        requireWritableCalendar(original.calendarId)
        val master =
            if (original.recurrenceId != null) {
                store
                    .events(original.calendarId)
                    .firstOrNull {
                        it.uid == original.uid && it.recurrenceId == original.recurrenceId
                    } ?: throw IllegalStateException("The event is no longer in the calendar cache.")
            } else {
                original
            }
        if (master.recurrenceRule == null) {
            updateEvent(original, updated)
            return
        }
        val current =
            store
                .events(original.calendarId)
                .firstOrNull { sameIdentity(it, master) }
                ?: throw IllegalStateException("The event is no longer in the calendar cache.")
        check(EventEditSnapshot.from(master).matchesCurrent(current)) {
            "The event changed while it was being edited. Refresh and review the latest version."
        }
        val overrideEvent =
            updated.copy(
                uid = master.uid,
                calendarId = master.calendarId,
                recurrenceId = original.recurrenceId ?: occurrence,
                recurrenceRule = null,
                exceptionDates = emptyList(),
                sequence = master.sequence,
                etag = master.etag,
            )
        val resource = requireResourceFor(master)
        require(resource.etag != null && resource.etag == master.etag) {
            "The event has no current ETag. Refresh it before saving changes."
        }
        if (requireCalendar(master.calendarId).isLocal) {
            saveLocalUpdatedResource(master.calendarId, resource, overrideEvent)
            return
        }
        store.enqueue(OutboxCommand.Update(overrideEvent, resource))
    }

    /**
     * Applies an edit to the whole series, optionally started from a single
     * occurrence. A schedule change is interpreted relative to that
     * occurrence so the master's original dates and time zone remain intact.
     */
    fun updateSeries(
        original: CalendarEvent,
        occurrence: EventDateTime?,
        updated: CalendarEvent,
    ) {
        requireWritableCalendar(original.calendarId)
        val master =
            if (original.recurrenceId != null) {
                store
                    .events(original.calendarId)
                    .firstOrNull { it.uid == original.uid && it.recurrenceId == null }
                    ?: throw IllegalStateException("The recurring series master is no longer cached.")
            } else {
                original
            }
        val recurring = master.recurrenceRule != null || master.exceptionDates.isNotEmpty()
        if (!recurring) {
            updateEvent(master, updated)
            return
        }
        val baseOccurrenceSchedule =
            if (original.recurrenceId != null) {
                original.schedule
            } else if (occurrence != null) {
                scheduleAtOccurrence(master.schedule, occurrence)
            } else {
                original.schedule
            }
        val (days, seconds) = RecurrenceRuleEditing.scheduleShift(baseOccurrenceSchedule, updated.schedule)
        val shiftedMasterSchedule = RecurrenceRuleEditing.shiftSchedule(master.schedule, days, seconds)
        val rule = updated.recurrenceRule ?: master.recurrenceRule
        val next =
            seriesUpdate(
                master,
                updated.copy(schedule = shiftedMasterSchedule, calendarId = master.calendarId),
                rule,
            )
        updateEvent(master, next)
    }

    /**
     * Applies an edit to the selected occurrence and every later occurrence.
     * At the first occurrence this is a whole-series edit; otherwise the
     * original resource is truncated with UNTIL while a new series resource
     * carries the edited tail and any later overrides/exclusions.
     */
    suspend fun updateFromOccurrence(
        original: CalendarEvent,
        occurrence: EventDateTime,
        updated: CalendarEvent,
    ) {
        requireWritableCalendar(original.calendarId)
        val master =
            if (original.recurrenceId != null) {
                store
                    .events(original.calendarId)
                    .firstOrNull {
                        it.uid == original.uid && it.recurrenceId == null
                    } ?: throw IllegalStateException("The recurring series master is no longer cached.")
            } else {
                original
            }
        val rule = updated.recurrenceRule?.takeIf(String::isNotBlank) ?: master.recurrenceRule
        if (master.recurrenceRule == null) {
            updateEvent(original, updated)
            return
        }
        val cutoff = original.recurrenceId ?: occurrence
        val first = RecurrenceRuleEditing.firstOccurrence(master)
        if (RecurrenceRuleEditing.compareOccurrences(cutoff, first) <= 0) {
            updateEvent(master, seriesUpdate(master, updated, rule))
            return
        }
        val current =
            store
                .events(original.calendarId)
                .firstOrNull { sameIdentity(it, master) }
                ?: throw IllegalStateException("The event is no longer in the calendar cache.")
        check(EventEditSnapshot.from(master).matchesCurrent(current)) {
            "The event changed while it was being edited. Refresh and review the latest version."
        }
        val oldOccurrenceSchedule =
            if (original.recurrenceId != null) {
                original.schedule
            } else {
                scheduleAtOccurrence(master.schedule, cutoff)
            }
        val (days, seconds) = RecurrenceRuleEditing.scheduleShift(oldOccurrenceSchedule, updated.schedule)
        val truncatedMaster =
            master.copy(
                recurrenceRule = RecurrenceRuleEditing.truncateBefore(master, cutoff),
                exceptionDates =
                    master.exceptionDates.filter {
                        RecurrenceRuleEditing.compareOccurrences(it, cutoff) < 0
                    },
            )
        val newUid = "${UUID.randomUUID()}@calendula.desktop"
        val carriedExceptions =
            master.exceptionDates
                .filter {
                    RecurrenceRuleEditing.compareOccurrences(it, cutoff) >= 0 &&
                        RecurrenceRuleEditing.compareOccurrences(it, cutoff) != 0
                }.map { RecurrenceRuleEditing.shiftOccurrence(it, days, seconds) }
        val newMaster =
            seriesUpdate(master, updated, rule).copy(
                uid = newUid,
                etag = null,
                recurrenceId = null,
                exceptionDates = carriedExceptions,
                sequence = 0,
            )
        val laterOverrides =
            store
                .events(master.calendarId)
                .filter { event ->
                    val recurrenceId = event.recurrenceId
                    event.uid == master.uid &&
                        recurrenceId != null &&
                        RecurrenceRuleEditing.compareOccurrences(recurrenceId, cutoff) > 0
                }.map { override ->
                    override.copy(
                        uid = newUid,
                        etag = null,
                        recurrenceId = RecurrenceRuleEditing.shiftOccurrence(requireNotNull(override.recurrenceId), days, seconds),
                        schedule = RecurrenceRuleEditing.shiftSchedule(override.schedule, days, seconds),
                        sequence = 0,
                    )
                }
        writeEventGroup(listOf(newMaster) + laterOverrides, baseCalendarData = null)
        updateEvent(master, truncatedMaster)
    }

    /**
     * Deletes according to the requested recurrence scope. Deleting a single
     * occurrence adds an EXDATE to the master; deleting this and following
     * truncates the rule; deleting the series removes the whole resource.
     */
    fun deleteEvent(
        event: CalendarEvent,
        occurrence: EventDateTime?,
        scope: RecurrenceEditScope,
    ) {
        requireWritableCalendar(event.calendarId)
        val master =
            if (event.recurrenceId != null) {
                store
                    .events(event.calendarId)
                    .firstOrNull { it.uid == event.uid && it.recurrenceId == null }
                    ?: throw IllegalStateException("The recurring series master is no longer cached.")
            } else {
                event
            }
        val recurring = master.recurrenceRule != null || master.exceptionDates.isNotEmpty()
        if (!recurring) {
            deleteEvent(master)
            return
        }
        val cutoff = event.recurrenceId ?: occurrence
        when (scope) {
            RecurrenceEditScope.THIS_OCCURRENCE -> {
                if (cutoff == null) {
                    deleteEvent(master)
                } else {
                    deleteOccurrence(event, cutoff)
                }
            }

            RecurrenceEditScope.THIS_AND_FOLLOWING -> {
                if (cutoff == null) {
                    deleteEvent(master)
                    return
                }
                val first = RecurrenceRuleEditing.firstOccurrence(master)
                if (master.recurrenceRule == null ||
                    RecurrenceRuleEditing.compareOccurrences(cutoff, first) <= 0
                ) {
                    deleteEvent(master)
                } else {
                    updateEvent(
                        master,
                        master.copy(
                            recurrenceRule = RecurrenceRuleEditing.truncateBefore(master, cutoff),
                            exceptionDates =
                                master.exceptionDates.filter {
                                    RecurrenceRuleEditing.compareOccurrences(it, cutoff) < 0
                                },
                        ),
                    )
                }
            }

            RecurrenceEditScope.ENTIRE_SERIES -> deleteEvent(master)
        }
    }

    private fun seriesUpdate(
        master: CalendarEvent,
        updated: CalendarEvent,
        rule: String?,
    ): CalendarEvent =
        updated.copy(
            uid = master.uid,
            calendarId = master.calendarId,
            etag = master.etag,
            sequence = if (updated.sequence == master.sequence) master.sequence + 1 else updated.sequence,
            recurrenceRule = rule,
            recurrenceId = null,
            exceptionDates = master.exceptionDates,
        )

    private fun scheduleAtOccurrence(
        template: EventSchedule,
        occurrence: EventDateTime,
    ): EventSchedule =
        when (template) {
            is EventSchedule.AllDay -> {
                val start =
                    when (occurrence) {
                        is EventDateTime.Date -> occurrence.value
                        is EventDateTime.Floating -> occurrence.value.toLocalDate()
                        is EventDateTime.Zoned -> occurrence.value.toLocalDate()
                    }
                val span = template.numberOfDays
                EventSchedule.AllDay(start, start.plusDays(span))
            }

            is EventSchedule.Floating -> {
                val start =
                    when (occurrence) {
                        is EventDateTime.Floating -> occurrence.value
                        is EventDateTime.Date -> occurrence.value.atStartOfDay()
                        is EventDateTime.Zoned -> occurrence.value.toLocalDateTime()
                    }
                val duration = java.time.Duration.between(template.start, template.end)
                EventSchedule.Floating(start, start.plus(duration))
            }

            is EventSchedule.Timed -> {
                val zone = template.start.zone
                val start =
                    when (occurrence) {
                        is EventDateTime.Zoned -> occurrence.value.withZoneSameInstant(zone)
                        is EventDateTime.Date -> occurrence.value.atStartOfDay(zone)
                        is EventDateTime.Floating -> occurrence.value.atZone(zone)
                    }
                val duration = java.time.Duration.between(template.start, template.end)
                EventSchedule.Timed(start, start.plus(duration))
            }
        }

    private fun requireResourceFor(event: CalendarEvent): de.cresol.calendula.core.caldav.CalDavObject =
        store
            .resources(event.calendarId)
            .firstOrNull { resource ->
                codec
                    .decode(resource.calendarData, event.calendarId, resource.etag)
                    .any { sameIdentity(it, event) || (event.recurrenceId != null && it.uid == event.uid && it.recurrenceId == null) }
            } ?: throw IllegalStateException("The event's original CalDAV resource is no longer cached.")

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
        if (requireCalendar(event.calendarId).isLocal) {
            val resource =
                store
                    .resources(event.calendarId)
                    .firstOrNull { resource ->
                        codec
                            .decode(resource.calendarData, event.calendarId, resource.etag)
                            .any { sameIdentity(it, event) }
                    } ?: throw IllegalStateException("The event's original resource is no longer cached.")
            store.removeLocalResource(event.calendarId, resource.href.toString())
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

    /**
     * Rebases the local side of a conflict onto the latest cached server
     * resource. Only fields that differ from the original base are taken from
     * the local edit, matching upstream's "Save my changes" behaviour.
     */
    fun resolveConflictKeepMine(id: Long) {
        val entry =
            store.allOutbox().firstOrNull { it.id == id && it.status == OutboxStatus.CONFLICT }
                ?: throw IllegalStateException("The conflict is no longer pending.")
        val local = entry.command.event
        val baseResource =
            when (val command = entry.command) {
                is OutboxCommand.Update -> command.baseResource
                is OutboxCommand.Delete -> command.baseResource
                is OutboxCommand.Create -> null
            }
        val currentResource =
            store.resources(local.calendarId).firstOrNull { resource ->
                (baseResource != null && resource.href == baseResource.href) ||
                    codec
                        .decode(resource.calendarData, local.calendarId, resource.etag)
                        .any { it.uid == local.uid && sameIdentityOrMaster(it, local) }
            }
        val currentEvent =
            currentResource?.let { resource ->
                codec
                    .decode(resource.calendarData, local.calendarId, resource.etag)
                    .firstOrNull { it.uid == local.uid && sameIdentityOrMaster(it, local) }
            }
        if (currentResource == null || currentEvent == null) {
            if (entry.command is OutboxCommand.Create) {
                store.resolveConflict(id, OutboxCommand.Create(local.copy(etag = null)))
                return
            }
            throw IllegalStateException("The event was deleted elsewhere. Discard the local changes.")
        }
        val replacement =
            if (entry.command is OutboxCommand.Delete) {
                OutboxCommand.Delete(
                    currentEvent.copy(etag = currentResource.etag),
                    currentResource,
                )
            } else {
                val baseEvent =
                    baseResource?.let { resource ->
                        codec
                            .decode(resource.calendarData, local.calendarId, resource.etag)
                            .firstOrNull { sameIdentity(it, local) }
                    }
                val merged =
                    if (baseEvent == null) {
                        local.copy(etag = currentResource.etag)
                    } else {
                        mergeEditedFields(baseEvent, local, currentEvent).copy(etag = currentResource.etag)
                    }
                OutboxCommand.Update(merged, currentResource)
            }
        store.resolveConflict(id, replacement)
    }

    fun resolveConflictDiscardMine(id: Long) {
        store.resolveConflict(id, null)
    }

    private fun sameIdentityOrMaster(
        left: CalendarEvent,
        right: CalendarEvent,
    ): Boolean = sameIdentity(left, right) || (left.uid == right.uid && left.recurrenceId == null)

    private fun mergeEditedFields(
        base: CalendarEvent,
        local: CalendarEvent,
        server: CalendarEvent,
    ): CalendarEvent {
        fun <T> choose(
            baseValue: T,
            localValue: T,
            serverValue: T,
        ): T = if (localValue != baseValue) localValue else serverValue

        return server.copy(
            title = choose(base.title, local.title, server.title),
            schedule = choose(base.schedule, local.schedule, server.schedule),
            description = choose(base.description, local.description, server.description),
            location = choose(base.location, local.location, server.location),
            sequence = choose(base.sequence, local.sequence, server.sequence),
            recurrenceRule = choose(base.recurrenceRule, local.recurrenceRule, server.recurrenceRule),
            recurrenceId = choose(base.recurrenceId, local.recurrenceId, server.recurrenceId),
            exceptionDates = choose(base.exceptionDates, local.exceptionDates, server.exceptionDates),
            reminderMinutes = choose(base.reminderMinutes, local.reminderMinutes, server.reminderMinutes),
            availability = choose(base.availability, local.availability, server.availability),
            status = choose(base.status, local.status, server.status),
            visibility = choose(base.visibility, local.visibility, server.visibility),
            colorArgb = choose(base.colorArgb, local.colorArgb, server.colorArgb),
            guests = choose(base.guests, local.guests, server.guests),
        )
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
            conflicts = store.allOutbox().filter { it.status == OutboxStatus.CONFLICT },
        )
    }

    private fun requireWritableCalendar(calendarId: String) {
        require(calendarId in snapshot().writableCalendarIds) {
            "This calendar is read-only and cannot be modified."
        }
    }

    private fun isWritableCalendar(calendar: CalDavCalendar): Boolean =
        calendar.isLocal ||
            (
                calendar.writable &&
                    calendar.href.scheme == serviceUrl.scheme &&
                    calendar.href.host == serviceUrl.host &&
                    calendar.href.port == serviceUrl.port
            )

    fun createLocalCalendar(
        displayName: String,
        colorHex: String? = null,
        description: String? = null,
    ): CalDavCalendar {
        val name = displayName.trim()
        require(name.isNotEmpty()) { "Calendar name must not be blank." }
        val calendar =
            CalDavCalendar(
                href = "https://calendula.local/local-calendars/${UUID.randomUUID()}/".toHttpUrl(),
                displayName = name,
                description = description?.trim()?.takeIf(String::isNotEmpty),
                colorHex = normalizeCalendarColor(colorHex),
                writable = true,
                isLocal = true,
            )
        store.saveCalendar(calendar)
        return calendar
    }

    fun updateLocalCalendar(
        calendarId: String,
        displayName: String,
        colorHex: String?,
        description: String?,
    ): CalDavCalendar {
        val existing = requireCalendar(calendarId)
        require(existing.isLocal) { "Only local calendars can be edited." }
        val name = displayName.trim()
        require(name.isNotEmpty()) { "Calendar name must not be blank." }
        val updated =
            existing.copy(
                displayName = name,
                description = description?.trim()?.takeIf(String::isNotEmpty),
                colorHex = normalizeCalendarColor(colorHex),
            )
        store.saveCalendar(updated)
        return updated
    }

    fun deleteLocalCalendar(calendarId: String) {
        val existing = requireCalendar(calendarId)
        require(existing.isLocal) { "Only local calendars can be deleted." }
        store.deleteLocalCalendar(calendarId)
    }

    /** Creates a new calendar on the connected CalDAV server, then caches it locally. */
    suspend fun createServerCalendar(
        displayName: String,
        colorHex: String? = null,
        description: String? = null,
    ): CalDavCalendar {
        val client = CalDavClient(serviceUrl, credentials = credentialProvider())
        val discovery = client.discover()
        val created =
            client.createCalendar(
                calendarHomeUrl = discovery.calendarHomeUrl,
                slug = UUID.randomUUID().toString(),
                displayName = displayName,
                colorHex = normalizeCalendarColor(colorHex),
                description = description,
            )
        store.saveCalendar(created)
        return created
    }

    /** Renames/recolours a writable CalDAV calendar on the server first, then updates local cache. */
    suspend fun updateServerCalendar(
        calendarId: String,
        displayName: String,
        colorHex: String? = null,
        description: String? = null,
    ): CalDavCalendar {
        val existing = requireCalendar(calendarId)
        require(!existing.isLocal) { "Use updateLocalCalendar for local calendars." }
        require(isWritableCalendar(existing)) { "This calendar is read-only." }
        val normalizedColor = normalizeCalendarColor(colorHex)
        val cleanName = displayName.trim()
        val cleanDescription = description?.trim()?.takeIf(String::isNotEmpty)
        val client = CalDavClient(serviceUrl, credentials = credentialProvider())
        client.updateCalendarProperties(
            calendarUrl = existing.href,
            displayName = cleanName,
            colorHex = normalizedColor,
            description = description?.trim(),
        )
        val updated =
            existing.copy(
                displayName = cleanName,
                colorHex = normalizedColor ?: existing.colorHex,
                description = cleanDescription,
            )
        store.saveCalendar(updated)
        return updated
    }

    /** Deletes a writable CalDAV calendar on the server first, then removes its local cache. */
    suspend fun deleteServerCalendar(calendarId: String) {
        val existing = requireCalendar(calendarId)
        require(!existing.isLocal) { "Use deleteLocalCalendar for local calendars." }
        require(isWritableCalendar(existing)) { "This calendar is read-only." }
        val client = CalDavClient(serviceUrl, credentials = credentialProvider())
        client.deleteCalendar(existing.href)
        store.deleteCalendar(calendarId)
    }

    private fun requireCalendar(calendarId: String): CalDavCalendar =
        store.calendars().firstOrNull { it.id == calendarId }
            ?: throw IllegalStateException("The target calendar is no longer available.")

    private fun storeLocalEventGroup(
        calendar: CalDavCalendar,
        events: List<CalendarEvent>,
        baseCalendarData: String?,
    ) {
        val existing = store.events(calendar.id)
        events.forEach { candidate ->
            require(existing.none { sameIdentity(it, candidate) }) {
                "This local calendar already contains that event."
            }
        }
        val calendarData =
            baseCalendarData?.let { codec.updateResourceGroup(it, events) }
                ?: codec.encodeCalendar(events)
        val etag = nextLocalEtag()
        val decoded = codec.decode(calendarData, calendar.id, etag)
        events.forEach { candidate ->
            require(decoded.any { sameIdentity(it, candidate) }) {
                "The encoded local resource did not contain the event."
            }
        }
        val resource =
            CalDavObject(
                href =
                    calendar.href
                        .newBuilder()
                        .addPathSegment("${UUID.randomUUID()}.ics")
                        .build(),
                etag = etag,
                calendarData = calendarData,
            )
        store.saveLocalResource(calendar.id, resource)
    }

    private fun saveLocalUpdatedResource(
        calendarId: String,
        baseResource: CalDavObject,
        event: CalendarEvent,
    ) {
        val updatedData = codec.updateResource(baseResource.calendarData, event)
        val resource =
            CalDavObject(
                href = baseResource.href,
                etag = nextLocalEtag(),
                calendarData = updatedData,
            )
        store.saveLocalResource(calendarId, resource)
    }

    private fun nextLocalEtag(): String = "\"local-${UUID.randomUUID()}\""

    private fun normalizeCalendarColor(colorHex: String?): String? {
        val raw = colorHex?.trim()?.takeIf(String::isNotEmpty) ?: return null
        val hex = raw.removePrefix("#").uppercase()
        require(hex.length == 6 || hex.length == 8) { "Calendar colour must be a 6- or 8-digit hex value." }
        require(hex.all { it in '0'..'9' || it in 'A'..'F' }) { "Calendar colour must be a hex value." }
        return "#$hex"
    }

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
