package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Locale

class NotificationSettingsTest {
    @Test
    fun `reminder lead labels match Android wording`() {
        assertEquals("At time of event", reminderLeadTimeLabel(0))
        assertEquals("10 minutes before", reminderLeadTimeLabel(10))
        assertEquals("1 hour before", reminderLeadTimeLabel(60))
        assertEquals("3 hours before", reminderLeadTimeLabel(180))
        assertEquals("1 day before", reminderLeadTimeLabel(1440))
        assertEquals("2 days before", reminderLeadTimeLabel(2880))
        assertEquals("1 week before", reminderLeadTimeLabel(10080))
        assertEquals("2 weeks before", reminderLeadTimeLabel(20160))
        assertEquals("10 minutes after", reminderLeadTimeLabel(-10))
        assertEquals("1 hour after", reminderLeadTimeLabel(-60))
    }

    @Test
    fun `choice labels join multiple reminders and empty means none`() {
        assertEquals("None", reminderChoiceLabel(emptyList()))
        assertEquals("30 minutes before", reminderChoiceLabel(listOf(30)))
        assertEquals(
            "At time of event, 10 minutes before, 1 day before",
            reminderChoiceLabel(listOf(0, 10, 1440)),
        )
        assertEquals("5 minutes", reminderDurationLabel(5))
        assertEquals("1 hour", reminderDurationLabel(60))
        assertEquals("1 hour 30 minutes", reminderDurationLabel(90))
        assertEquals("3 hours", reminderDurationLabel(180))
    }

    @Test
    fun `override summary distinguishes inherit none and multiple reminders`() {
        assertEquals(
            "Default (10 minutes before, 1 hour before)",
            reminderOverrideSummary(emptyMap(), "cal", listOf(10, 60)),
        )
        assertEquals("Default (None)", reminderOverrideSummary(emptyMap(), "cal", emptyList()))
        assertEquals("None", reminderOverrideSummary(mapOf("cal" to emptyList()), "cal", listOf(10)))
        assertEquals(
            "1 hour before, 1 day before",
            reminderOverrideSummary(mapOf("cal" to listOf(60, 1440)), "cal", listOf(10)),
        )
        assertEquals(
            "Default (1 hour before)",
            reminderOverrideSummary(mapOf("other" to emptyList()), "cal", listOf(60)),
        )
    }

    @Test
    fun `override map keeps inherit none and explicit multi-selection distinct`() {
        var overrides = emptyMap<String, List<Int>>()
        assertEquals(ReminderPickerSelection.Inherit, reminderSelectionOf(overrides, "cal"))

        overrides =
            reminderOverridesWithSelection(
                overrides,
                "cal",
                ReminderPickerSelection.Explicit(listOf(10, 30)),
            )
        assertEquals(mapOf("cal" to listOf(10, 30)), overrides)
        assertEquals(
            ReminderPickerSelection.Explicit(listOf(10, 30)),
            reminderSelectionOf(overrides, "cal"),
        )

        overrides =
            reminderOverridesWithSelection(
                overrides,
                "cal",
                ReminderPickerSelection.Explicit(listOf(30)),
            )
        assertEquals(mapOf("cal" to listOf(30)), overrides)

        overrides =
            reminderOverridesWithSelection(
                overrides,
                "cal",
                ReminderPickerSelection.Explicit(emptyList()),
            )
        assertTrue("cal" in overrides)
        assertEquals(emptyList<Int>(), overrides["cal"])
        assertEquals(
            ReminderPickerSelection.Explicit(emptyList()),
            reminderSelectionOf(overrides, "cal"),
        )

        overrides =
            reminderOverridesWithSelection(
                overrides,
                "cal",
                ReminderPickerSelection.Inherit,
            )
        assertFalse("cal" in overrides)
        assertEquals(ReminderPickerSelection.Inherit, reminderSelectionOf(overrides, "cal"))
    }

    @Test
    fun `multi-select toggle accumulates and an explicit empty selection is none`() {
        var selected = reminderMinutesToggled(emptyList(), 10)
        assertEquals(listOf(10), selected)
        selected = reminderMinutesToggled(selected, 60)
        assertEquals(listOf(10, 60), selected)
        selected = reminderMinutesToggled(selected, 10)
        assertEquals(listOf(60), selected)
        selected = reminderMinutesToggled(selected, 60)
        assertEquals(emptyList<Int>(), selected)
        assertEquals("None", reminderChoiceLabel(selected))
    }

    @Test
    fun `custom reminder fields validate amount and convert units`() {
        assertNull(customReminderMinutes("", ReminderUnit.MINUTES))
        assertNull(customReminderMinutes("0", ReminderUnit.MINUTES))
        assertNull(customReminderMinutes("1000", ReminderUnit.MINUTES))
        assertEquals(45, customReminderMinutes("45", ReminderUnit.MINUTES))
        assertEquals(120, customReminderMinutes("2", ReminderUnit.HOURS))
        assertEquals(2880, customReminderMinutes("2", ReminderUnit.DAYS))
        assertEquals(30240, customReminderMinutes("3", ReminderUnit.WEEKS))
    }

    @Test
    fun `all day time labels follow clock preference`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals("9:00 AM", reminderTimeOfDayLabel(540, use24Hour = false))
            assertEquals("09:00", reminderTimeOfDayLabel(540, use24Hour = true))
            assertEquals("Notifies at 9:00 AM", allDayReminderFiringSummary(540, use24Hour = false))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun `reliable delivery uses desktop background start copy and has failure text`() {
        assertFalse(RELIABLE_DELIVERY_SUMMARY.contains("Android"))
        assertFalse(RELIABLE_DELIVERY_SUMMARY.contains("battery"))
        assertTrue(RELIABLE_DELIVERY_SUMMARY.contains("background"))
        assertTrue(RELIABLE_DELIVERY_ERROR.isNotBlank())
    }
}
