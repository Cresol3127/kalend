package de.cresol.calendula

/** One screen of the first-launch setup wizard, in the order it is shown. */
internal enum class OnboardingStep {
    WELCOME,
    SYNC_OFFER,
    CALENDARS,
    REMINDERS,
    BACKUP,
    VIEW,
    MONTH_STYLE,
    HIDDEN_CALENDARS,
    DONE,
}

/** Which steps this install still owes and where the wizard has got to. */
internal data class OnboardingPlan(
    val steps: List<OnboardingStep>,
    val current: OnboardingStep?,
) {
    /** 1-based position of [current], or 0 once there is nothing left to ask. */
    val index: Int get() = steps.indexOf(current) + 1

    val total: Int get() = steps.size

    /** A one-step flow has nothing to count down. */
    val showsProgress: Boolean get() = total > 1

    /** The step before [current], or null at the start and once finished. */
    val previous: OnboardingStep?
        get() = steps.getOrNull(index - 2).takeIf { current != null }

    val canGoBack: Boolean get() = previous != null
}

/**
 * Works out the wizard steps for this install. Once closing has been shown the
 * flow is over. [calendarsApplies] keeps the calendar offer up while there is
 * nowhere writable to put an event (and while a newly created one is being
 * confirmed); [backupApplies] offers automatic backups when events live only on
 * this computer.
 */
internal fun onboardingPlan(
    answered: Set<OnboardingStep>,
    doneShown: Boolean,
    calendarsApplies: Boolean,
    backupApplies: Boolean,
    syncOfferApplies: Boolean = false,
    welcomeApplies: Boolean = false,
    hiddenCalendarsApplies: Boolean = false,
): OnboardingPlan {
    if (doneShown) return OnboardingPlan(emptyList(), null)
    val steps =
        buildList {
            if (welcomeApplies || OnboardingStep.WELCOME in answered) add(OnboardingStep.WELCOME)
            if (syncOfferApplies || OnboardingStep.SYNC_OFFER in answered) add(OnboardingStep.SYNC_OFFER)
            if (calendarsApplies || OnboardingStep.CALENDARS in answered) add(OnboardingStep.CALENDARS)
            add(OnboardingStep.REMINDERS)
            if (backupApplies || OnboardingStep.BACKUP in answered) add(OnboardingStep.BACKUP)
            add(OnboardingStep.VIEW)
            add(OnboardingStep.MONTH_STYLE)
            if (hiddenCalendarsApplies || OnboardingStep.HIDDEN_CALENDARS in answered) {
                add(OnboardingStep.HIDDEN_CALENDARS)
            }
            add(OnboardingStep.DONE)
        }
    val current =
        steps.firstOrNull { step ->
            if (step == OnboardingStep.DONE) !doneShown else step !in answered
        }
    return OnboardingPlan(steps, current)
}
