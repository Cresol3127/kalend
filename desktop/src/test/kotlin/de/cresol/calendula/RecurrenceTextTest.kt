package de.cresol.calendula

import de.cresol.calendula.core.domain.RecurrenceEnd
import de.cresol.calendula.core.domain.RecurrenceFreq
import de.cresol.calendula.core.domain.SimpleRecurrence
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class RecurrenceTextTest {
    private val us = Locale.US

    @Test
    fun `describes simple and custom rules in the passed locale`() {
        assertEquals("Does not repeat", describeRecurrence(null, us))
        assertEquals("Every day", describeRecurrence("FREQ=DAILY", us))
        assertEquals(
            "Every 2 weeks on Tue and Thu, 5 times",
            describeRecurrence("FREQ=WEEKLY;INTERVAL=2;BYDAY=TU,TH;COUNT=5", us),
        )
        assertEquals(
            "Every month on the second Tuesday until Dec 30, 2026",
            describeRecurrence(
                "FREQ=MONTHLY;BYDAY=2TU;UNTIL=20261231T045959Z",
                us,
                ZoneId.of("America/Los_Angeles"),
            ),
        )
        assertEquals(
            "Every year",
            describeRecurrence("FREQ=YEARLY", us),
        )
        assertEquals(
            "Repeating event",
            describeRecurrence("BYDAY=MO", us),
        )
    }

    @Test
    fun `previews the next dates and mentions the year only when needed`() {
        assertEquals(
            "Next: Nov 3, Nov 5 and Nov 10",
            nextOccurrencesText(
                SimpleRecurrence(
                    RecurrenceFreq.Weekly,
                    end = RecurrenceEnd.Count(3),
                    byDays = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY),
                ),
                LocalDate.of(2026, 11, 3),
                us,
            ),
        )
        assertEquals(
            "Next: Nov 3, 2027, Nov 3, 2028 and Nov 3, 2029",
            nextOccurrencesText(
                SimpleRecurrence(RecurrenceFreq.Yearly, end = RecurrenceEnd.Count(3)),
                LocalDate.of(2027, 11, 3),
                us,
            ),
        )
        assertEquals(
            "This rule never repeats",
            nextOccurrencesText(
                SimpleRecurrence(
                    RecurrenceFreq.Daily,
                    end = RecurrenceEnd.Until(LocalDate.of(2026, 1, 1)),
                ),
                LocalDate.of(2026, 11, 3),
                us,
            ),
        )
    }
}
