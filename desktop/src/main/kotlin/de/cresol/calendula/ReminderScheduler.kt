package de.cresol.calendula

import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventSchedule
import de.cresol.calendula.core.domain.EventStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * One reminder as the desktop notification layer needs it.
 *
 * [key] is the durable identity of an occurrence paired with one reminder
 * offset. It stays the same across restarts, rescans and title edits, and it
 * changes when the occurrence moves or when that reminder offset is removed.
 */
internal data class ReminderAlert(
    val key: String,
    val eventId: String,
    val title: String,
    val body: String,
    val date: LocalDate,
    val isAllDay: Boolean = false,
    val start: LocalTime? = null,
    val minutesBefore: Int = 0,
)

/**
 * Native Linux reminder scheduler.
 *
 * [reconcile] is idempotent and meant to be called periodically with the real
 * expanded [CalendarEntry] list. It delivers each due reminder once, persists
 * its dedup/snooze/retry state in [stateFile], catches up only within a bounded
 * window, and backs off failed deliveries instead of retrying on every pass.
 */
internal class ReminderScheduler(
    private val stateFile: Path,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val catchUpWindowMillis: Long = DEFAULT_CATCH_UP_WINDOW_MILLIS,
    private val retryBaseMillis: Long = DEFAULT_RETRY_BASE_MILLIS,
    private val retryMaxMillis: Long = DEFAULT_RETRY_MAX_MILLIS,
    private val deliveredRetentionMillis: Long = DEFAULT_DELIVERED_RETENTION_MILLIS,
) {
    init {
        require(catchUpWindowMillis >= 0L) { "Catch-up window must not be negative." }
        require(retryBaseMillis >= 0L) { "Retry base must not be negative." }
        require(retryMaxMillis >= 0L) { "Retry maximum must not be negative." }
        require(deliveredRetentionMillis >= 0L) { "Delivered retention must not be negative." }
    }

    private data class Retry(
        val nextAttemptMillis: Long,
        val attempts: Int,
    )

    private data class SchedulerState(
        var watermarkMillis: Long? = null,
        val delivered: MutableMap<String, Long> = LinkedHashMap(),
        val snoozes: MutableMap<String, Long> = LinkedHashMap(),
        val failures: MutableMap<String, Retry> = LinkedHashMap(),
    )

    private data class Candidate(
        val alert: ReminderAlert,
        val fireAtMillis: Long,
        val endAtMillis: Long,
    )

    private data class Delivery(
        val alert: ReminderAlert,
        val fireAtMillis: Long,
        val snooze: Boolean,
    )

    private val stateLock = Any()
    private val reconcileLock = Mutex()
    private val state: SchedulerState = loadState()

    /**
     * Reconcile the supplied occurrences against persisted delivery state.
     * [deliver] returns true when the alert was shown. A false result (or an
     * exception other than cancellation) is remembered with exponential
     * backoff, so repeated reconciles do not storm the notification service.
     */
    suspend fun reconcile(
        events: List<CalendarEntry>,
        preferences: CalendulaPreferences,
        deliver: suspend (ReminderAlert) -> Boolean,
    ) {
        reconcileLock.withLock {
            val currentMillis = now().toEpochMilli()
            val currentZone = zone()
            val enabled = preferences.remindersEnabled
            val allDayTimeMinutes = preferences.allDayReminderTimeMinutes.coerceIn(0, MINUTES_PER_DAY - 1)

            val candidates =
                buildCandidates(
                    events = events,
                    allDayTimeMinutes = allDayTimeMinutes,
                    zone = currentZone,
                )

            val pending: List<Delivery>
            synchronized(stateLock) {
                val activeKeys = candidates.keys
                state.snoozes.keys.retainAll(activeKeys)
                state.failures.keys.retainAll(activeKeys)

                val windowStart = currentMillis - catchUpWindowMillis
                state.snoozes.entries.removeAll { (_, triggerAtMillis) ->
                    triggerAtMillis <= currentMillis && triggerAtMillis < windowStart
                }

                if (!enabled) {
                    // Switching reminders off drops pending snoozes and moves the
                    // watermark, so switching them back on cannot replay a backlog.
                    state.snoozes.clear()
                    state.failures.clear()
                    state.watermarkMillis = currentMillis
                    pruneDeliveredLocked(currentMillis)
                    persistLocked()
                    return
                }

                val initialized = state.watermarkMillis != null
                val previousWatermark = state.watermarkMillis?.coerceAtMost(currentMillis) ?: currentMillis

                val due = mutableListOf<Delivery>()
                candidates.values.forEach { candidate ->
                    val key = candidate.alert.key
                    if (key in state.delivered || key in state.snoozes) return@forEach
                    if (candidate.endAtMillis < currentMillis) {
                        state.failures.remove(key)
                        return@forEach
                    }
                    val retry = state.failures[key]
                    val isDue =
                        if (retry != null) {
                            candidate.fireAtMillis <= currentMillis &&
                                currentMillis >= retry.nextAttemptMillis
                        } else if (initialized) {
                            candidate.fireAtMillis <= currentMillis &&
                                candidate.fireAtMillis > previousWatermark &&
                                candidate.fireAtMillis >= windowStart
                        } else {
                            // First boot claims the present without replaying
                            // history, but still delivers a reminder due right now.
                            candidate.fireAtMillis == currentMillis
                        }
                    if (isDue) {
                        due.add(
                            Delivery(
                                alert = candidate.alert,
                                fireAtMillis = candidate.fireAtMillis,
                                snooze = false,
                            ),
                        )
                    }
                }

                state.snoozes.forEach { (key, triggerAtMillis) ->
                    if (triggerAtMillis > currentMillis || triggerAtMillis < windowStart) {
                        return@forEach
                    }
                    val retry = state.failures[key]
                    if (retry != null && currentMillis < retry.nextAttemptMillis) return@forEach
                    val candidate = candidates[key] ?: return@forEach
                    due.add(
                        Delivery(
                            alert = candidate.alert,
                            fireAtMillis = triggerAtMillis,
                            snooze = true,
                        ),
                    )
                }

                pending =
                    due
                        .sortedWith(compareBy({ it.fireAtMillis }, { it.alert.key }))
                        .distinctBy { it.alert.key }
            }

            for (delivery in pending) {
                val delivered =
                    try {
                        deliver(delivery.alert)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        false
                    }
                synchronized(stateLock) {
                    applyDeliveryResultLocked(delivery, delivered, currentMillis)
                    persistLocked()
                }
            }

            synchronized(stateLock) {
                state.watermarkMillis = currentMillis
                pruneDeliveredLocked(currentMillis)
                persistLocked()
            }
        }
    }

    /** Re-show [alert] after [minutes], replacing any earlier snooze for it. */
    fun snooze(
        alert: ReminderAlert,
        minutes: Int,
    ) {
        require(minutes > 0) { "Snooze minutes must be positive." }
        val currentMillis = now().toEpochMilli()
        val triggerAt = currentMillis + minutes.toLong() * MILLIS_PER_MINUTE
        synchronized(stateLock) {
            state.snoozes[alert.key] = triggerAt
            state.failures.remove(alert.key)
            state.delivered[alert.key] = currentMillis
            pruneDeliveredLocked(currentMillis)
            persistLocked()
        }
    }

    /** Permanently dismiss [alert] for this occurrence and offset. */
    fun dismiss(alert: ReminderAlert) {
        val currentMillis = now().toEpochMilli()
        synchronized(stateLock) {
            state.snoozes.remove(alert.key)
            state.failures.remove(alert.key)
            state.delivered[alert.key] = currentMillis
            pruneDeliveredLocked(currentMillis)
            persistLocked()
        }
    }

    private fun applyDeliveryResultLocked(
        delivery: Delivery,
        delivered: Boolean,
        currentMillis: Long,
    ) {
        val key = delivery.alert.key
        if (delivered) {
            state.failures.remove(key)
            state.delivered[key] = currentMillis
            if (delivery.snooze && state.snoozes[key] == delivery.fireAtMillis) {
                state.snoozes.remove(key)
            }
            return
        }

        // Ignore a failure if the user dismissed or re-snoozed this alert while
        // delivery was in flight, or replaced the snooze being retried.
        if (delivery.snooze) {
            if (state.snoozes[key] != delivery.fireAtMillis) return
        } else if (key in state.delivered) {
            return
        }
        val attempts = (state.failures[key]?.attempts ?: 0) + 1
        state.failures[key] =
            Retry(
                nextAttemptMillis = currentMillis + retryDelayMillis(attempts),
                attempts = attempts,
            )
    }

    private fun retryDelayMillis(attempts: Int): Long {
        if (retryBaseMillis == 0L || retryMaxMillis == 0L) return 0L
        val exponent = (attempts - 1).coerceIn(0, 30)
        val multiplier = 1L shl exponent
        val delay =
            if (retryBaseMillis > retryMaxMillis / multiplier) {
                retryMaxMillis
            } else {
                retryBaseMillis * multiplier
            }
        return delay.coerceAtMost(retryMaxMillis)
    }

    private fun buildCandidates(
        events: List<CalendarEntry>,
        allDayTimeMinutes: Int,
        zone: ZoneId,
    ): Map<String, Candidate> {
        val result = LinkedHashMap<String, Candidate>()
        events.forEach { entry ->
            if (entry.isUnsavedDraft) return@forEach
            val event = entry.domainEvent ?: return@forEach
            if (event.status == EventStatus.CANCELLED) return@forEach
            val minutesList =
                event.reminderMinutes
                    .orEmpty()
                    .filter { it >= 0 }
                    .distinct()
                    .sorted()
            if (minutesList.isEmpty()) return@forEach
            val entryZone = zoneFor(entry, event, zone)
            val endAtMillis = endInstantMillis(entry, entryZone)
            minutesList.forEach { minutes ->
                val fireAtMillis =
                    if (entry.isAllDay) {
                        allDayFireInstant(entry.date, minutes, allDayTimeMinutes, entryZone).toEpochMilli()
                    } else {
                        occurrenceStartInstant(entry, entryZone).toEpochMilli() - minutes * MILLIS_PER_MINUTE
                    }
                val key = reminderKey(entry, entry.isAllDay, minutes)
                if (key !in result) {
                    result[key] =
                        Candidate(
                            alert = buildAlert(entry, minutes, key),
                            fireAtMillis = fireAtMillis,
                            endAtMillis = endAtMillis,
                        )
                }
            }
        }
        return result
    }

    private fun reminderKey(
        entry: CalendarEntry,
        allDay: Boolean,
        minutes: Int,
    ): String =
        if (allDay) {
            "${entry.calendarId}|${entry.id}|all-day|${entry.date}|$minutes"
        } else {
            "${entry.calendarId}|${entry.id}|${entry.date}|${entry.start}|$minutes"
        }

    private fun buildAlert(
        entry: CalendarEntry,
        minutes: Int,
        key: String,
    ): ReminderAlert {
        val timeText =
            if (entry.isAllDay) {
                "All day"
            } else {
                "${TIME_FORMATTER.format(entry.start)}–${TIME_FORMATTER.format(entry.end)}"
            }
        val location = entry.location.trim()
        val body = if (location.isEmpty()) timeText else "$timeText · $location"
        return ReminderAlert(
            key = key,
            eventId = entry.id,
            title = entry.title,
            body = body,
            date = entry.date,
            isAllDay = entry.isAllDay,
            start = if (entry.isAllDay) null else entry.start,
            minutesBefore = minutes,
        )
    }

    private fun zoneFor(
        entry: CalendarEntry,
        event: CalendarEvent,
        fallback: ZoneId,
    ): ZoneId =
        if (entry.isAllDay) {
            fallback
        } else {
            when (val schedule = event.schedule) {
                is EventSchedule.Timed -> schedule.start.zone
                is EventSchedule.Floating -> fallback
                is EventSchedule.AllDay -> fallback
            }
        }

    private fun occurrenceStartInstant(
        entry: CalendarEntry,
        zone: ZoneId,
    ): Instant =
        runCatching {
            entry.date
                .atTime(entry.start)
                .atZone(zone)
                .toInstant()
        }.getOrElse { entry.date.atStartOfDay(zone).toInstant() }

    private fun endInstantMillis(
        entry: CalendarEntry,
        zone: ZoneId,
    ): Long {
        if (entry.isAllDay) {
            val lastDay = if (entry.endDate.isBefore(entry.date)) entry.date else entry.endDate
            return lastDay
                .plusDays(1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()
        }
        val end =
            runCatching {
                entry.endDate
                    .atTime(entry.end)
                    .atZone(zone)
                    .toInstant()
            }.getOrNull()
        if (end != null) return end.toEpochMilli()
        return occurrenceStartInstant(entry, zone).toEpochMilli()
    }

    private fun allDayFireInstant(
        occurrenceDate: LocalDate,
        minutes: Int,
        allDayTimeMinutes: Int,
        zone: ZoneId,
    ): Instant {
        val leadDays = (minutes / MINUTES_PER_DAY).toLong()
        val fireDate = occurrenceDate.minusDays(leadDays)
        val fireTime = LocalTime.of(allDayTimeMinutes / 60, allDayTimeMinutes % 60)
        return try {
            fireDate.atTime(fireTime).atZone(zone).toInstant()
        } catch (_: DateTimeException) {
            // A zone whose transition removes the chosen wall time: java.time
            // already shifts gaps forward; this only guards extreme zone data.
            fireDate.atStartOfDay(zone).toInstant()
        }
    }

    private fun pruneDeliveredLocked(currentMillis: Long) {
        val cutoff = currentMillis - deliveredRetentionMillis
        state.delivered.entries.removeAll { (_, deliveredAt) -> deliveredAt < cutoff }
        if (state.delivered.size <= MAX_DELIVERED_KEYS) return
        val oldestFirst = state.delivered.entries.sortedBy { it.value }
        oldestFirst.take(state.delivered.size - MAX_DELIVERED_KEYS).forEach { (key, _) ->
            state.delivered.remove(key)
        }
    }

    private fun loadState(): SchedulerState {
        if (!Files.isRegularFile(stateFile)) return SchedulerState()
        return try {
            DataInputStream(BufferedInputStream(Files.newInputStream(stateFile))).use { input ->
                if (input.readInt() != STATE_MAGIC) return SchedulerState()
                if (input.readInt() != STATE_VERSION) return SchedulerState()
                val loaded = SchedulerState()
                loaded.watermarkMillis = if (input.readBoolean()) input.readLong() else null

                val deliveredCount = input.readBoundedCount()
                repeat(deliveredCount) {
                    loaded.delivered[input.readStringValue()] = input.readLong()
                }

                val snoozeCount = input.readBoundedCount()
                repeat(snoozeCount) {
                    val key = input.readStringValue()
                    loaded.snoozes[key] = input.readLong()
                }

                val failureCount = input.readBoundedCount()
                repeat(failureCount) {
                    val key = input.readStringValue()
                    val nextAttempt = input.readLong()
                    val attempts = input.readInt()
                    loaded.failures[key] = Retry(nextAttempt, attempts.coerceAtLeast(1))
                }
                loaded
            }
        } catch (_: Exception) {
            SchedulerState()
        }
    }

    private fun persistLocked() {
        val absolute = stateFile.toAbsolutePath()
        val parent = absolute.parent
        var temporary: Path? = null
        try {
            if (parent != null) Files.createDirectories(parent)
            temporary = Files.createTempFile(parent, ".${absolute.fileName}.", ".tmp")
            DataOutputStream(BufferedOutputStream(Files.newOutputStream(temporary))).use { output ->
                output.writeInt(STATE_MAGIC)
                output.writeInt(STATE_VERSION)
                output.writeBoolean(state.watermarkMillis != null)
                state.watermarkMillis?.let(output::writeLong)

                output.writeInt(state.delivered.size)
                state.delivered.forEach { (key, deliveredAt) ->
                    output.writeStringValue(key)
                    output.writeLong(deliveredAt)
                }

                output.writeInt(state.snoozes.size)
                state.snoozes.forEach { (key, triggerAtMillis) ->
                    output.writeStringValue(key)
                    output.writeLong(triggerAtMillis)
                }

                output.writeInt(state.failures.size)
                state.failures.forEach { (key, retry) ->
                    output.writeStringValue(key)
                    output.writeLong(retry.nextAttemptMillis)
                    output.writeInt(retry.attempts)
                }
            }
            try {
                Files.move(
                    temporary,
                    absolute,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, absolute, StandardCopyOption.REPLACE_EXISTING)
            }
            temporary = null
        } catch (_: Exception) {
            // Persistence failure must not break delivery or UI actions; the
            // in-memory state still protects this process from duplicate storms.
        } finally {
            if (temporary != null) {
                runCatching { Files.deleteIfExists(temporary) }
            }
        }
    }

    private fun DataInputStream.readBoundedCount(): Int {
        val count = readInt()
        if (count !in 0..MAX_RECORDS) throw EOFException("Corrupt reminder state record count: $count")
        return count
    }

    private fun DataInputStream.readStringValue(): String {
        val length = readInt()
        if (length !in 0..MAX_STRING_BYTES) throw EOFException("Corrupt reminder state string length: $length")
        val bytes = ByteArray(length)
        readFully(bytes)
        return String(bytes, StandardCharsets.UTF_8)
    }

    private fun DataOutputStream.writeStringValue(value: String) {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        writeInt(bytes.size)
        write(bytes)
    }

    private companion object {
        const val MILLIS_PER_MINUTE = 60_000L
        const val MINUTES_PER_DAY = 1_440

        const val DEFAULT_CATCH_UP_WINDOW_MILLIS = 24L * 60 * 60 * 1000
        const val DEFAULT_RETRY_BASE_MILLIS = 60_000L
        const val DEFAULT_RETRY_MAX_MILLIS = 60L * 60 * 1000
        const val DEFAULT_DELIVERED_RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000
        const val MAX_DELIVERED_KEYS = 4_096

        const val STATE_MAGIC = 0x43414C52
        const val STATE_VERSION = 2
        const val MAX_RECORDS = 1_000_000
        const val MAX_STRING_BYTES = 16 * 1024 * 1024

        val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    }
}
