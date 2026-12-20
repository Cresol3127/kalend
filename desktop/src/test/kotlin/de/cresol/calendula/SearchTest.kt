package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalTime

class SearchTest {
    @Test
    fun `search groups occurrences but keeps exceptions and distinct calendars`() {
        val first = CalendarEntry("uid|master|occ:1", "Review", LocalDate.of(2027, 2, 3), LocalTime.NOON, LocalTime.of(13, 0), "blue")
        val second = first.copy(id = "uid|master|occ:2", date = first.date.plusWeeks(1))
        val other = first.copy(calendarId = "red")
        val exception = second.copy(id = "uid|date:2027-02-10|occ:2")
        assertEquals(listOf(first, other, exception), listOf(second, first, other, exception).searchBySeries())
    }
}
