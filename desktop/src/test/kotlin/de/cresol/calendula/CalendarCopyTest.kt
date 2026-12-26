package de.cresol.calendula

import androidx.compose.ui.graphics.Color
import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventDateTime
import de.cresol.calendula.core.domain.EventSchedule
import de.cresol.calendula.core.domain.EventStatus
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class CalendarCopyTest {
    private fun event(
        uid: String,
        calendarId: String = "source",
        status: EventStatus = EventStatus.CONFIRMED,
        recurrenceId: LocalDateTime? = null,
    ) = CalendarEvent(
        uid = uid,
        calendarId = calendarId,
        title = uid,
        schedule =
            EventSchedule.Floating(
                start = LocalDateTime.of(2026, 1, 5, 9, 0),
                end = LocalDateTime.of(2026, 1, 5, 10, 0),
            ),
        recurrenceRule = if (recurrenceId == null) "FREQ=WEEKLY" else null,
        recurrenceId = recurrenceId?.let { EventDateTime.Floating(it) },
        status = status,
    )

    @Test
    fun `plan keeps recurrence groups and drops cancelled series and occurrences`() {
        val events =
            listOf(
                event("series"),
                event("series", recurrenceId = LocalDateTime.of(2026, 1, 12, 9, 0)),
                event("cancelled-series", status = EventStatus.CANCELLED),
                event("cancelled-series", recurrenceId = LocalDateTime.of(2026, 1, 12, 9, 0)),
                event("single", status = EventStatus.CANCELLED),
                event("other-calendar", calendarId = "other"),
                event("live", recurrenceRuleValue = null),
            )
        val plan = planCalendarCopy(events, "source")
        assertEquals(listOf("series", "live"), plan.groups.map { it.uid })
        assertEquals(
            2,
            plan.groups
                .first()
                .events.size,
        )
        assertEquals(3, plan.skippedCancelled)
    }

    @Test
    fun `cancelled override is dropped while live series stays`() {
        val events =
            listOf(
                event("series"),
                event("series", recurrenceId = LocalDateTime.of(2026, 1, 12, 9, 0), status = EventStatus.CANCELLED),
            )
        val plan = planCalendarCopy(events, "source")
        assertEquals(
            1,
            plan.groups
                .single()
                .events.size,
        )
        assertEquals(1, plan.skippedCancelled)
    }

    @Test
    fun `copy skips existing uids and reports progress`() =
        runBlocking {
            val events = listOf(event("new"), event("existing"))
            val written = mutableListOf<List<CalendarEvent>>()
            val progress = mutableListOf<Pair<Int, Int>>()
            val result =
                runCalendarCopy(
                    events = events,
                    sourceCalendarId = "source",
                    targetCalendarId = "target",
                    existing = listOf(event("existing", calendarId = "target")),
                    onProgress = { done, total -> progress += done to total },
                ) { group ->
                    written += group
                }
            assertEquals(CalendarCopyResult(imported = 1, skipped = 1), result)
            assertEquals(listOf("new"), written.single().map { it.uid })
            assertEquals("target", written.single().single().calendarId)
            assertEquals(listOf(0 to 2, 1 to 2, 2 to 2), progress)
        }

    @Test
    fun `copy failure counts events and security failure stops remaining groups`() =
        runBlocking {
            val events = listOf(event("a"), event("b"), event("c"))
            var calls = 0
            val result =
                runCalendarCopy(events, "source", "target", emptyList()) {
                    calls++
                    if (calls == 1) throw IllegalStateException("bad")
                    throw SecurityException("denied")
                }
            assertEquals(CalendarCopyResult(failed = 2, notAttempted = 1), result)
            assertEquals(2, calls)
        }

    @Test
    fun `copy sources and targets exclude the sole target and source`() {
        val calendars =
            listOf(
                CalendarItem("a", "A", Color.Red, "owner"),
                CalendarItem("b", "B", Color.Blue, "owner"),
            )
        assertEquals(listOf("a", "b"), copySources(calendars).map { it.id })
        assertTrue(copySources(calendars.filter { it.mutable }).size == 2)
        assertFalse(copySources(listOf(CalendarItem("only", "Only", Color.Red, "owner"))).any { it.id == "only" })
        assertEquals(emptyList<String>(), copySources(calendars.map { it.copy(mutable = false) }).map { it.id })
        assertEquals(listOf("b"), copyTargets(calendars, "a").map { it.id })
        assertEquals(emptyList<String>(), copyTargets(calendars, "missing").filter { !it.mutable }.map { it.id })
    }
}

private fun event(
    uid: String,
    calendarId: String = "source",
    status: EventStatus = EventStatus.CONFIRMED,
    recurrenceId: LocalDateTime? = null,
    recurrenceRuleValue: String? = "FREQ=WEEKLY",
) = CalendarEvent(
    uid = uid,
    calendarId = calendarId,
    title = uid,
    schedule =
        EventSchedule.Floating(
            start = LocalDateTime.of(2026, 1, 5, 9, 0),
            end = LocalDateTime.of(2026, 1, 5, 10, 0),
        ),
    recurrenceRule = recurrenceRuleValue,
    recurrenceId = recurrenceId?.let { EventDateTime.Floating(it) },
    status = status,
)
