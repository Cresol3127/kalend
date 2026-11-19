package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TimedEventPlacementTest {
    @Test
    fun `overlapping events occupy separate lanes`() {
        val placements =
            layoutTimedEvents(
                listOf(
                    TimedEventRange("standup", 9 * 60, 10 * 60),
                    TimedEventRange("client call", 9 * 60 + 30, 11 * 60),
                ),
            )

        assertEquals(
            listOf(
                TimedEventPlacement("standup", 9 * 60, 10 * 60, lane = 0, laneCount = 2),
                TimedEventPlacement("client call", 9 * 60 + 30, 11 * 60, lane = 1, laneCount = 2),
            ),
            placements,
        )
    }

    @Test
    fun `adjacent events reuse a lane`() {
        val placements =
            layoutTimedEvents(
                listOf(
                    TimedEventRange("first", 9 * 60, 10 * 60),
                    TimedEventRange("second", 10 * 60, 11 * 60),
                ),
            )

        assertEquals(listOf(0, 0), placements.map { it.lane })
        assertEquals(listOf(1, 1), placements.map { it.laneCount })
    }

    @Test
    fun `lane count is local to a chained overlap cluster`() {
        val placements =
            layoutTimedEvents(
                listOf(
                    TimedEventRange("first", 9 * 60, 10 * 60),
                    TimedEventRange("overlap", 9 * 60 + 30, 10 * 60 + 30),
                    TimedEventRange("later", 11 * 60, 12 * 60),
                ),
            )

        assertEquals(listOf(2, 2, 1), placements.map { it.laneCount })
        assertEquals(listOf(0, 1, 0), placements.map { it.lane })
    }

    @Test
    fun `instant events get a visible interval and invalid ranges are ignored`() {
        val placements =
            layoutTimedEvents(
                listOf(
                    TimedEventRange("instant", 10 * 60, 10 * 60),
                    TimedEventRange("invalid", 12 * 60, 11 * 60),
                ),
            )

        assertEquals(1, placements.size)
        assertEquals(10 * 60 + 15, placements.single().endMinute)
    }
}
