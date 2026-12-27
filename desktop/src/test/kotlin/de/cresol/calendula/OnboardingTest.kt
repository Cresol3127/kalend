package de.cresol.calendula

import androidx.compose.ui.unit.dp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID
import java.util.prefs.Preferences

class OnboardingTest {
    @Test
    fun `setup fits two columns on laptops and stacks them on small windows`() {
        assertFalse(useSetupColumns(412.dp))
        assertFalse(useSetupColumns(899.dp))
        assertTrue(useSetupColumns(900.dp))
        assertTrue(useSetupColumns(1440.dp))
    }

    @Test
    fun `split preview follows the calendar breakpoint even inside a smaller setup column`() {
        for (width in listOf(412, 900, 1135, 1136, 1440, 2560)) {
            val preview = calendarPreviewSize(width.dp)
            val actual = monthPanelPlacement((width - 16).dp, 300.dp)
            assertEquals(actual, monthPanelPlacement(preview.width, preview.height - 362.dp), "Window: $width")
        }
    }

    @Test
    fun `fresh install with no calendars or local data starts with calendar offer`() {
        val plan = onboardingPlan(emptySet(), doneShown = false, calendarsApplies = true, backupApplies = false)
        assertEquals(
            listOf(
                OnboardingStep.CALENDARS,
                OnboardingStep.REMINDERS,
                OnboardingStep.VIEW,
                OnboardingStep.MONTH_STYLE,
                OnboardingStep.DONE,
            ),
            plan.steps,
        )
        assertEquals(OnboardingStep.CALENDARS, plan.current)
        assertEquals(1, plan.index)
        assertEquals(5, plan.total)
        assertTrue(plan.showsProgress)
        assertNull(plan.previous)
        assertFalse(plan.canGoBack)
    }

    @Test
    fun `installs with writable calendars and local-only data offer reminders and backup`() {
        val plan = onboardingPlan(emptySet(), doneShown = false, calendarsApplies = false, backupApplies = true)
        assertEquals(
            listOf(
                OnboardingStep.REMINDERS,
                OnboardingStep.BACKUP,
                OnboardingStep.VIEW,
                OnboardingStep.MONTH_STYLE,
                OnboardingStep.DONE,
            ),
            plan.steps,
        )
        assertEquals(OnboardingStep.REMINDERS, plan.current)
        assertFalse(plan.canGoBack)
    }

    @Test
    fun `synced install without calendars skips backup`() {
        val plan = onboardingPlan(emptySet(), doneShown = false, calendarsApplies = false, backupApplies = false)
        assertEquals(
            listOf(OnboardingStep.REMINDERS, OnboardingStep.VIEW, OnboardingStep.MONTH_STYLE, OnboardingStep.DONE),
            plan.steps,
        )
    }

    @Test
    fun `answers advance the plan and back exposes the previous step`() {
        val steps =
            listOf(
                OnboardingStep.CALENDARS,
                OnboardingStep.REMINDERS,
                OnboardingStep.BACKUP,
                OnboardingStep.VIEW,
                OnboardingStep.MONTH_STYLE,
                OnboardingStep.DONE,
            )
        val answered = mutableSetOf<OnboardingStep>()
        for ((offset, expected) in steps.dropLast(1).withIndex()) {
            val plan = onboardingPlan(answered, false, calendarsApplies = true, backupApplies = true)
            assertEquals(expected, plan.current)
            assertEquals(offset + 1, plan.index)
            assertEquals(steps.size, plan.total)
            if (offset == 0) {
                assertFalse(plan.canGoBack)
            } else {
                assertEquals(steps[offset - 1], plan.previous)
                assertTrue(plan.canGoBack)
            }
            answered += expected
        }
        val done = onboardingPlan(answered, false, calendarsApplies = true, backupApplies = true)
        assertEquals(OnboardingStep.DONE, done.current)
        assertEquals(OnboardingStep.MONTH_STYLE, done.previous)
        assertTrue(done.canGoBack)
    }

    @Test
    fun `finished plan has no current step and answered optional step keeps its place`() {
        val finished = onboardingPlan(emptySet(), true, calendarsApplies = true, backupApplies = true)
        assertTrue(finished.steps.isEmpty())
        assertNull(finished.current)
        assertEquals(0, finished.index)
        assertFalse(finished.canGoBack)
        assertFalse(finished.showsProgress)

        val skippedCalendar =
            onboardingPlan(
                setOf(OnboardingStep.CALENDARS),
                false,
                calendarsApplies = false,
                backupApplies = false,
            )
        assertEquals(OnboardingStep.CALENDARS, skippedCalendar.steps.first())
        assertEquals(OnboardingStep.REMINDERS, skippedCalendar.current)
        assertEquals(OnboardingStep.CALENDARS, skippedCalendar.previous)
    }

    @Test
    fun `sync offer appears first when enabled and advances into calendars`() {
        val plan =
            onboardingPlan(
                answered = emptySet(),
                doneShown = false,
                calendarsApplies = true,
                backupApplies = false,
                syncOfferApplies = true,
            )
        assertEquals(OnboardingStep.SYNC_OFFER, plan.steps.first())
        assertEquals(OnboardingStep.SYNC_OFFER, plan.current)
        assertEquals(1, plan.index)
        assertEquals(6, plan.total)
        assertFalse(plan.canGoBack)

        val afterSync =
            onboardingPlan(
                answered = setOf(OnboardingStep.SYNC_OFFER),
                doneShown = false,
                calendarsApplies = true,
                backupApplies = false,
                syncOfferApplies = true,
            )
        assertEquals(OnboardingStep.CALENDARS, afterSync.current)
        assertEquals(OnboardingStep.SYNC_OFFER, afterSync.previous)
        assertTrue(afterSync.canGoBack)
    }

    @Test
    fun `welcome and hidden calendars steps bracket the wizard when enabled`() {
        val plan =
            onboardingPlan(
                answered = emptySet(),
                doneShown = false,
                calendarsApplies = false,
                backupApplies = false,
                syncOfferApplies = true,
                welcomeApplies = true,
                hiddenCalendarsApplies = true,
            )
        assertEquals(
            listOf(
                OnboardingStep.WELCOME,
                OnboardingStep.SYNC_OFFER,
                OnboardingStep.REMINDERS,
                OnboardingStep.VIEW,
                OnboardingStep.MONTH_STYLE,
                OnboardingStep.HIDDEN_CALENDARS,
                OnboardingStep.DONE,
            ),
            plan.steps,
        )
        assertEquals(OnboardingStep.WELCOME, plan.current)
        assertEquals(1, plan.index)
        assertEquals(7, plan.total)
    }

    @Test
    fun `onboarding answers round trip through preferences and old prefs start the wizard`() {
        val node = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            val store = DesktopPreferencesStore(node)
            assertEquals(emptySet<OnboardingStep>(), store.load().onboardingAnswers)
            assertFalse(store.load().onboardingDoneShown)
            val expected =
                CalendulaPreferences(
                    onboardingAnswers =
                        setOf(
                            OnboardingStep.CALENDARS,
                            OnboardingStep.REMINDERS,
                            OnboardingStep.BACKUP,
                        ),
                    onboardingDoneShown = true,
                )
            store.save(expected)
            assertEquals(expected, store.load())
        } finally {
            node.removeNode()
            node.flush()
        }
    }
}
