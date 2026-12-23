package de.cresol.calendula

import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventSchedule
import de.cresol.calendula.core.domain.EventStatus
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderSchedulerTest {
    @TempDir
    lateinit var temporaryDirectory: Path

    private val berlin = ZoneId.of("Europe/Berlin")
    private val preferences = CalendulaPreferences(remindersEnabled = true, allDayReminderTimeMinutes = 9 * 60)

    private fun scheduler(
        now: () -> Instant,
        zone: ZoneId = berlin,
        catchUpWindowMillis: Long = 24L * 60 * 60 * 1000,
    ): ReminderScheduler =
        ReminderScheduler(
            stateFile = temporaryDirectory.resolve("reminders.state"),
            now = now,
            zone = { zone },
            catchUpWindowMillis = catchUpWindowMillis,
        )

    private fun timedEntry(
        uid: String,
        date: LocalDate,
        start: LocalTime,
        end: LocalTime,
        reminders: List<Int>?,
        entryId: String = "$uid|master",
        title: String = "Event $uid",
        location: String = "",
        description: String = "",
        zone: ZoneId = berlin,
    ): CalendarEntry {
        val event =
            CalendarEvent(
                uid = uid,
                calendarId = "cal",
                title = title,
                schedule =
                    EventSchedule.Timed(
                        ZonedDateTime.of(date, start, zone),
                        ZonedDateTime.of(date, end, zone),
                    ),
                description = description,
                location = location,
                reminderMinutes = reminders,
            )
        return CalendarEntry(
            id = entryId,
            title = title,
            date = date,
            start = start,
            end = end,
            calendarId = "cal",
            description = description,
            location = location,
            isAllDay = false,
            domainEvent = event,
        )
    }

    private fun allDayEntry(
        uid: String,
        date: LocalDate,
        reminders: List<Int>?,
        endDate: LocalDate = date,
        title: String = "All day $uid",
    ): CalendarEntry {
        val event =
            CalendarEvent(
                uid = uid,
                calendarId = "cal",
                title = title,
                schedule = EventSchedule.AllDay(date, endDate.plusDays(1)),
                reminderMinutes = reminders,
            )
        return CalendarEntry(
            id = "$uid|master",
            title = title,
            date = date,
            start = LocalTime.MIDNIGHT,
            end = LocalTime.MIDNIGHT,
            calendarId = "cal",
            isAllDay = true,
            domainEvent = event,
            endDate = endDate,
        )
    }

    private suspend fun ReminderScheduler.collect(
        events: List<CalendarEntry>,
        prefs: CalendulaPreferences,
        result: Boolean = true,
    ): List<ReminderAlert> {
        val alerts = mutableListOf<ReminderAlert>()
        reconcile(events, prefs) { alert ->
            alerts.add(alert)
            result
        }
        return alerts
    }

    @Test
    fun `timed reminder fires once when due and does not refire after restart`() =
        runBlocking {
            var now = Instant.parse("2026-06-10T08:00:00Z")
            val event =
                timedEntry(
                    uid = "meeting",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(10, 15),
                    end = LocalTime.of(11, 0),
                    reminders = listOf(10),
                    title = "Standup",
                    location = "Room 4",
                )

            val first = scheduler(now = { now })
            assertTrue(first.collect(listOf(event), preferences).isEmpty())

            now = Instant.parse("2026-06-10T08:04:59Z")
            assertTrue(first.collect(listOf(event), preferences).isEmpty())

            now = Instant.parse("2026-06-10T08:05:00Z")
            val alerts = first.collect(listOf(event), preferences)
            assertEquals(1, alerts.size)
            val alert = alerts.single()
            assertEquals(event.id, alert.eventId)
            assertEquals("Standup", alert.title)
            assertEquals(LocalDate.of(2026, 6, 10), alert.date)
            assertEquals(10, alert.minutesBefore)
            assertEquals(LocalTime.of(10, 15), alert.start)
            assertTrue(alert.body.contains("10:15–11:00"))
            assertTrue(alert.body.contains("Room 4"))
            assertTrue(alert.key.isNotBlank())

            now = Instant.parse("2026-06-10T08:06:00Z")
            assertTrue(first.collect(listOf(event), preferences).isEmpty())

            val restarted = scheduler(now = { now })
            now = Instant.parse("2026-06-10T08:30:00Z")
            assertTrue(restarted.collect(listOf(event), preferences).isEmpty())
        }

    @Test
    fun `zero offset reminder is honoured and each offset gets its own key`() =
        runBlocking {
            var now = Instant.parse("2026-06-10T08:00:00Z")
            val event =
                timedEntry(
                    uid = "meeting",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(10, 15),
                    end = LocalTime.of(11, 0),
                    reminders = listOf(10, 0),
                )
            val scheduler = scheduler(now = { now })

            assertTrue(scheduler.collect(listOf(event), preferences).isEmpty())

            now = Instant.parse("2026-06-10T08:16:00Z")
            val alerts = scheduler.collect(listOf(event), preferences)
            assertEquals(2, alerts.size)
            assertEquals(listOf(10, 0), alerts.map { it.minutesBefore })
            assertNotEquals(alerts[0].key, alerts[1].key)

            now = Instant.parse("2026-06-10T08:17:00Z")
            assertTrue(scheduler.collect(listOf(event), preferences).isEmpty())
        }

    @Test
    fun `all-day reminders use the local preferred time and whole lead days`() =
        runBlocking {
            var now = Instant.parse("2026-06-09T06:00:00Z")
            val event =
                allDayEntry(
                    uid = "holiday",
                    date = LocalDate.of(2026, 6, 10),
                    reminders = listOf(1_440, 0),
                )
            val scheduler = scheduler(now = { now })

            assertTrue(scheduler.collect(listOf(event), preferences).isEmpty())

            // June 9, 09:00 CEST = 07:00Z: one day before the June 10 all-day event.
            now = Instant.parse("2026-06-09T07:00:00Z")
            val dayBefore = scheduler.collect(listOf(event), preferences)
            assertEquals(1, dayBefore.size)
            val first = dayBefore.single()
            assertTrue(first.isAllDay)
            assertEquals(1_440, first.minutesBefore)
            assertEquals(LocalDate.of(2026, 6, 10), first.date)
            assertEquals("All day", first.body)

            // June 10, 09:00 CEST = 07:00Z: on the event day at the preferred time.
            now = Instant.parse("2026-06-10T07:00:00Z")
            val onDay = scheduler.collect(listOf(event), preferences)
            assertEquals(1, onDay.size)
            assertEquals(0, onDay.single().minutesBefore)
            assertNotEquals(first.key, onDay.single().key)
        }

    @Test
    fun `all-day reminders follow the local wall clock across DST changes`() =
        runBlocking {
            var now = Instant.parse("2026-03-27T12:00:00Z")
            val springEvent =
                allDayEntry(
                    uid = "spring",
                    date = LocalDate.of(2026, 3, 29),
                    reminders = listOf(1_440),
                )
            val scheduler = scheduler(now = { now })
            assertTrue(scheduler.collect(listOf(springEvent), preferences).isEmpty())

            // March 28 09:00 CET (UTC+1) = 08:00Z, before the DST jump.
            now = Instant.parse("2026-03-28T07:59:00Z")
            assertTrue(scheduler.collect(listOf(springEvent), preferences).isEmpty())
            now = Instant.parse("2026-03-28T08:00:00Z")
            assertEquals(1, scheduler.collect(listOf(springEvent), preferences).size)

            var autumnNow = Instant.parse("2026-10-23T12:00:00Z")
            val autumnScheduler = scheduler(now = { autumnNow })
            val autumnEvent =
                allDayEntry(
                    uid = "autumn",
                    date = LocalDate.of(2026, 10, 25),
                    reminders = listOf(1_440),
                )
            assertTrue(autumnScheduler.collect(listOf(autumnEvent), preferences).isEmpty())

            // October 24 09:00 CEST (UTC+2) = 07:00Z, before the clocks fall back.
            autumnNow = Instant.parse("2026-10-24T06:59:00Z")
            assertTrue(autumnScheduler.collect(listOf(autumnEvent), preferences).isEmpty())
            autumnNow = Instant.parse("2026-10-24T07:00:00Z")
            assertEquals(1, autumnScheduler.collect(listOf(autumnEvent), preferences).size)
        }

    @Test
    fun `recurring occurrences keep separate keys and fire at local time across DST`() =
        runBlocking {
            var now = Instant.parse("2026-03-28T06:00:00Z")
            val firstOccurrence =
                timedEntry(
                    uid = "daily",
                    date = LocalDate.of(2026, 3, 28),
                    start = LocalTime.of(9, 0),
                    end = LocalTime.of(9, 30),
                    reminders = listOf(30),
                    entryId = "daily|master|occ:2026-03-28T09:00+01:00[Europe/Berlin]",
                )
            val secondOccurrence =
                timedEntry(
                    uid = "daily",
                    date = LocalDate.of(2026, 3, 29),
                    start = LocalTime.of(9, 0),
                    end = LocalTime.of(9, 30),
                    reminders = listOf(30),
                    entryId = "daily|master|occ:2026-03-29T09:00+02:00[Europe/Berlin]",
                )
            val events = listOf(firstOccurrence, secondOccurrence)
            val scheduler = scheduler(now = { now })

            assertTrue(scheduler.collect(events, preferences).isEmpty())

            // Mar 28 09:00 CET = 08:00Z, reminder 30 min earlier = 07:30Z.
            now = Instant.parse("2026-03-28T07:30:00Z")
            val first = scheduler.collect(events, preferences).single()
            assertEquals(firstOccurrence.id, first.eventId)
            assertEquals(LocalDate.of(2026, 3, 28), first.date)

            // Mar 29 09:00 CEST = 07:00Z, reminder 30 min earlier = 06:30Z.
            now = Instant.parse("2026-03-29T06:30:00Z")
            val second = scheduler.collect(events, preferences).single()
            assertEquals(secondOccurrence.id, second.eventId)
            assertEquals(LocalDate.of(2026, 3, 29), second.date)
            assertNotEquals(first.key, second.key)
        }

    @Test
    fun `disabled reminders deliver nothing and do not replay after re-enabling`() =
        runBlocking {
            var now = Instant.parse("2026-06-10T08:00:00Z")
            val event =
                timedEntry(
                    uid = "meeting",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(10, 15),
                    end = LocalTime.of(11, 0),
                    reminders = listOf(10),
                )
            val scheduler = scheduler(now = { now })

            assertTrue(scheduler.collect(listOf(event), preferences).isEmpty())

            now = Instant.parse("2026-06-10T08:06:00Z")
            val disabled = preferences.copy(remindersEnabled = false)
            assertTrue(scheduler.collect(listOf(event), disabled).isEmpty())

            now = Instant.parse("2026-06-10T08:07:00Z")
            assertTrue(scheduler.collect(listOf(event), preferences).isEmpty())
        }

    @Test
    fun `snooze survives restart and re-shows the same alert once`() =
        runBlocking {
            var now = Instant.parse("2026-06-10T08:00:00Z")
            val event =
                timedEntry(
                    uid = "meeting",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(10, 15),
                    end = LocalTime.of(11, 0),
                    reminders = listOf(10),
                )
            val scheduler = scheduler(now = { now })
            assertTrue(scheduler.collect(listOf(event), preferences).isEmpty())

            now = Instant.parse("2026-06-10T08:06:00Z")
            val alert = scheduler.collect(listOf(event), preferences).single()
            scheduler.snooze(alert, minutes = 10)

            val restarted = scheduler(now = { now })
            now = Instant.parse("2026-06-10T08:15:59Z")
            assertTrue(restarted.collect(listOf(event), preferences).isEmpty())

            now = Instant.parse("2026-06-10T08:16:00Z")
            val snoozed = restarted.collect(listOf(event), preferences)
            assertEquals(listOf(alert), snoozed)

            now = Instant.parse("2026-06-10T08:17:00Z")
            assertTrue(restarted.collect(listOf(event), preferences).isEmpty())
        }

    @Test
    fun `dismiss suppresses the reminder across reconciles and restarts`() =
        runBlocking {
            var now = Instant.parse("2026-06-10T08:00:00Z")
            val event =
                timedEntry(
                    uid = "meeting",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(10, 15),
                    end = LocalTime.of(11, 0),
                    reminders = listOf(10),
                )
            val scheduler = scheduler(now = { now })
            assertTrue(scheduler.collect(listOf(event), preferences).isEmpty())

            now = Instant.parse("2026-06-10T08:06:00Z")
            val alert = scheduler.collect(listOf(event), preferences).single()
            scheduler.dismiss(alert)

            now = Instant.parse("2026-06-10T08:10:00Z")
            assertTrue(scheduler.collect(listOf(event), preferences).isEmpty())
            val restarted = scheduler(now = { now })
            assertTrue(restarted.collect(listOf(event), preferences).isEmpty())
        }

    @Test
    fun `cancel or change drops a pending snooze and keeps dedup`() =
        runBlocking {
            var now = Instant.parse("2026-06-10T08:00:00Z")
            val event =
                timedEntry(
                    uid = "meeting",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(10, 15),
                    end = LocalTime.of(11, 0),
                    reminders = listOf(10),
                )
            val scheduler = scheduler(now = { now })
            assertTrue(scheduler.collect(listOf(event), preferences).isEmpty())

            now = Instant.parse("2026-06-10T08:06:00Z")
            val alert = scheduler.collect(listOf(event), preferences).single()
            scheduler.snooze(alert, minutes = 10)

            // Event disappears (cancelled): its snooze should be pruned.
            now = Instant.parse("2026-06-10T08:07:00Z")
            assertTrue(scheduler.collect(emptyList(), preferences).isEmpty())

            now = Instant.parse("2026-06-10T08:20:00Z")
            assertTrue(scheduler.collect(listOf(event), preferences).isEmpty())

            // A changed occurrence gets a new key and can fire independently.
            val moved =
                event.copy(
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(11, 15),
                    end = LocalTime.of(12, 0),
                )
            val movedEvent =
                event.domainEvent!!.copy(
                    schedule =
                        EventSchedule.Timed(
                            ZonedDateTime.of(LocalDate.of(2026, 6, 10), LocalTime.of(11, 15), berlin),
                            ZonedDateTime.of(LocalDate.of(2026, 6, 10), LocalTime.of(12, 0), berlin),
                        ),
                )
            val movedEntry = moved.copy(domainEvent = movedEvent)
            assertTrue(scheduler.collect(listOf(movedEntry), preferences).isEmpty())
            now = Instant.parse("2026-06-10T09:06:00Z")
            val movedAlert = scheduler.collect(listOf(movedEntry), preferences).single()
            assertEquals(LocalTime.of(11, 15), movedAlert.start)
            assertNotEquals(alert.key, movedAlert.key)
        }

    @Test
    fun `missed reminders catch up only within the window and only for live events`() =
        runBlocking {
            var now = Instant.parse("2026-06-09T08:00:00Z")
            val missed =
                timedEntry(
                    uid = "missed",
                    date = LocalDate.of(2026, 6, 9),
                    start = LocalTime.of(10, 15),
                    end = LocalTime.of(11, 0),
                    reminders = listOf(10),
                )
            val recent =
                timedEntry(
                    uid = "recent",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(10, 15),
                    end = LocalTime.of(11, 0),
                    reminders = listOf(10),
                )
            val ended =
                timedEntry(
                    uid = "ended",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(9, 45),
                    end = LocalTime.of(10, 0),
                    reminders = listOf(10),
                )
            val scheduler = scheduler(now = { now })
            assertTrue(scheduler.collect(listOf(missed, recent, ended), preferences).isEmpty())

            // Resume over 24 hours later.
            now = Instant.parse("2026-06-10T08:06:00Z")
            val alerts = scheduler.collect(listOf(missed, recent, ended), preferences)
            assertEquals(listOf(recent.id), alerts.map { it.eventId })

            // Reminders older than a shorter injectable window are skipped too.
            val narrowState = temporaryDirectory.resolve("narrow.state")
            var later = Instant.parse("2026-06-11T07:50:00Z")
            val narrow =
                ReminderScheduler(
                    stateFile = narrowState,
                    now = { later },
                    zone = { berlin },
                    catchUpWindowMillis = 60_000L,
                )
            assertTrue(narrow.collect(emptyList(), preferences).isEmpty())
            val dueOnEleventh =
                timedEntry(
                    uid = "narrow",
                    date = LocalDate.of(2026, 6, 11),
                    start = LocalTime.of(10, 6),
                    end = LocalTime.of(11, 0),
                    reminders = listOf(10),
                )
            later = Instant.parse("2026-06-11T08:06:00Z")
            assertTrue(narrow.collect(listOf(dueOnEleventh), preferences).isEmpty())
        }

    @Test
    fun `failed delivery backs off across restarts and eventually retries successfully`() =
        runBlocking {
            var now = Instant.parse("2026-06-10T08:00:00Z")
            val event =
                timedEntry(
                    uid = "meeting",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(10, 15),
                    end = LocalTime.of(11, 0),
                    reminders = listOf(10),
                )
            val attempts = mutableListOf<Instant>()
            var succeed = false

            suspend fun attempt(scheduler: ReminderScheduler) {
                scheduler.reconcile(listOf(event), preferences) {
                    attempts.add(now)
                    succeed
                }
            }

            val initial = scheduler(now = { now })
            assertTrue(initial.collect(listOf(event), preferences).isEmpty())

            // 08:05 is due; 08:06 first failed attempt, next retry no earlier than 08:07.
            now = Instant.parse("2026-06-10T08:06:00Z")
            attempt(initial)
            assertEquals(1, attempts.size)
            assertFalse(succeed)

            now = Instant.parse("2026-06-10T08:06:30Z")
            val restarted = scheduler(now = { now })
            attempt(restarted)
            assertEquals(1, attempts.size)

            // 08:07:01 is just past the one-minute backoff; second failure backs off two minutes.
            now = Instant.parse("2026-06-10T08:07:01Z")
            attempt(restarted)
            assertEquals(2, attempts.size)
            now = Instant.parse("2026-06-10T08:08:30Z")
            attempt(restarted)
            assertEquals(2, attempts.size)

            // 08:09:02 is past the two-minute backoff; this attempt succeeds.
            now = Instant.parse("2026-06-10T08:09:02Z")
            succeed = true
            attempt(restarted)
            assertEquals(3, attempts.size)

            now = Instant.parse("2026-06-10T08:10:00Z")
            attempt(restarted)
            assertEquals(3, attempts.size)
            assertEquals(
                listOf(
                    Instant.parse("2026-06-10T08:06:00Z"),
                    Instant.parse("2026-06-10T08:07:01Z"),
                    Instant.parse("2026-06-10T08:09:02Z"),
                ),
                attempts,
            )
        }

    @Test
    fun `cancelled events are ignored including pending snoozes`() =
        runBlocking {
            var now = Instant.parse("2026-06-10T08:00:00Z")
            val cancelledEarly =
                timedEntry(
                    uid = "cancelled-early",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(10, 15),
                    end = LocalTime.of(11, 0),
                    reminders = listOf(10),
                ).let { entry ->
                    entry.copy(domainEvent = entry.domainEvent!!.copy(status = EventStatus.CANCELLED))
                }
            val live =
                timedEntry(
                    uid = "live",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(10, 17),
                    end = LocalTime.of(11, 0),
                    reminders = listOf(10),
                )
            val scheduler = scheduler(now = { now })
            assertTrue(scheduler.collect(listOf(cancelledEarly, live), preferences).isEmpty())

            // The live reminder fires at 08:07Z; the cancelled one never does.
            now = Instant.parse("2026-06-10T08:07:00Z")
            val alert = scheduler.collect(listOf(cancelledEarly, live), preferences).single()
            assertEquals(live.id, alert.eventId)
            scheduler.snooze(alert, minutes = 10)

            // Once the event is cancelled, its pending snooze is dropped.
            val cancelledLive =
                live.copy(
                    domainEvent = live.domainEvent!!.copy(status = EventStatus.CANCELLED),
                )
            now = Instant.parse("2026-06-10T08:08:00Z")
            assertTrue(scheduler.collect(listOf(cancelledEarly, cancelledLive), preferences).isEmpty())
            now = Instant.parse("2026-06-10T08:18:00Z")
            assertTrue(scheduler.collect(listOf(cancelledEarly, cancelledLive), preferences).isEmpty())
        }

    @Test
    fun `pending snooze is cancelled when its event disappears`() =
        runBlocking {
            var now = Instant.parse("2026-06-10T08:00:00Z")
            val event =
                timedEntry(
                    uid = "cancel-snooze",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(10, 15),
                    end = LocalTime.of(11, 0),
                    reminders = listOf(10),
                )
            val scheduler = scheduler(now = { now })
            assertTrue(scheduler.collect(listOf(event), preferences).isEmpty())
            now = Instant.parse("2026-06-10T08:06:00Z")
            val alert = scheduler.collect(listOf(event), preferences).single()
            scheduler.snooze(alert, minutes = 10)
            val cancelled =
                event.copy(domainEvent = event.domainEvent!!.copy(status = EventStatus.CANCELLED))
            now = Instant.parse("2026-06-10T08:16:00Z")
            assertTrue(scheduler.collect(listOf(cancelled), preferences).isEmpty())
        }

    @Test
    fun `snooze persists only key and due time and delivers fresh event details`() =
        runBlocking {
            var now = Instant.parse("2026-06-10T08:00:00Z")
            val original =
                timedEntry(
                    uid = "meeting",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(10, 15),
                    end = LocalTime.of(11, 0),
                    reminders = listOf(10),
                    title = "Old title",
                    location = "Old room",
                    description = "Secret old notes",
                )
            val scheduler = scheduler(now = { now })
            assertTrue(scheduler.collect(listOf(original), preferences).isEmpty())
            now = Instant.parse("2026-06-10T08:06:00Z")
            val alert = scheduler.collect(listOf(original), preferences).single()
            assertEquals("Old title", alert.title)
            assertTrue(alert.body.contains("Old room"))
            assertFalse(alert.body.contains("Secret old notes"))
            scheduler.snooze(alert, minutes = 10)

            val stateBytes = Files.readAllBytes(temporaryDirectory.resolve("reminders.state"))
            val stateText = String(stateBytes, StandardCharsets.UTF_8)
            assertFalse(stateText.contains("Old title"))
            assertFalse(stateText.contains("Old room"))
            assertFalse(stateText.contains("Secret old notes"))

            val updated =
                original.copy(
                    title = "Fresh title",
                    location = "New room",
                    description = "Fresh notes",
                    domainEvent =
                        original.domainEvent!!.copy(
                            title = "Fresh title",
                            location = "New room",
                            description = "Fresh notes",
                        ),
                )
            now = Instant.parse("2026-06-10T08:16:00Z")
            val refreshed = scheduler(now = { now }).collect(listOf(updated), preferences).single()
            assertEquals(alert.key, refreshed.key)
            assertEquals("Fresh title", refreshed.title)
            assertTrue(refreshed.body.contains("New room"))
            assertFalse(refreshed.body.contains("Old room"))
            assertFalse(refreshed.body.contains("Fresh notes"))
        }

    @Test
    fun `first reconcile delivers due exactly now but not earlier alarms`() =
        runBlocking {
            var now = Instant.parse("2026-06-10T08:05:00Z")
            val historical =
                timedEntry(
                    uid = "historical",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(10, 5),
                    end = LocalTime.of(11, 0),
                    reminders = listOf(10),
                )
            val dueNow =
                timedEntry(
                    uid = "due-now",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(10, 15),
                    end = LocalTime.of(11, 0),
                    reminders = listOf(10),
                )
            val scheduler = scheduler(now = { now })
            val alerts = scheduler.collect(listOf(historical, dueNow), preferences)
            assertEquals(listOf(dueNow.id), alerts.map { it.eventId })
            now = Instant.parse("2026-06-10T08:06:00Z")
            assertTrue(scheduler.collect(listOf(historical, dueNow), preferences).isEmpty())
        }

    @Test
    fun `existing events without reminders never get invented alarms`() =
        runBlocking {
            var now = Instant.parse("2026-06-10T08:00:00Z")
            val noReminders =
                timedEntry(
                    uid = "plain",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(10, 15),
                    end = LocalTime.of(11, 0),
                    reminders = null,
                )
            val emptyReminders =
                timedEntry(
                    uid = "empty",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(10, 15),
                    end = LocalTime.of(11, 0),
                    reminders = emptyList(),
                )
            val draft =
                timedEntry(
                    uid = "draft",
                    date = LocalDate.of(2026, 6, 10),
                    start = LocalTime.of(10, 15),
                    end = LocalTime.of(11, 0),
                    reminders = listOf(0),
                ).copy(isUnsavedDraft = true)
            val prefsWithDefault = preferences.copy(defaultReminder = listOf(0))
            val scheduler = scheduler(now = { now })

            assertTrue(scheduler.collect(listOf(noReminders, emptyReminders, draft), prefsWithDefault).isEmpty())
            now = Instant.parse("2026-06-10T08:30:00Z")
            assertTrue(scheduler.collect(listOf(noReminders, emptyReminders, draft), prefsWithDefault).isEmpty())
        }
}
