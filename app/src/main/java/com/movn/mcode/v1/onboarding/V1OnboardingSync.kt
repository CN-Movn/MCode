package com.movn.mcode.v1.onboarding

/** What RuntimeAutoStartInitializer should do with the legacy onboardingCompleted flag. */
enum class V1LegacyOnboardingSyncAction {
    KEEP,
    SET_COMPLETED,
    SET_INCOMPLETE,
}

/**
 * Keeps the legacy onboardingCompleted flag coherent with the v1 onboarding draft.
 *
 * - A completed v1 setup promotes the legacy flag to true.
 * - An in-progress v1 draft keeps it false so a partial install cannot mark onboarding complete.
 * - Without any v1 draft, setup detection only promotes false -> true and never demotes an existing
 *   completion (legacy upgrades keep their setup).
 *
 * Step-key migration from the removed environment/runtime steps happens before this sync reads the
 * draft, in [V1OnboardingStore] and [V1OnboardingStep.canonicalKey]; this helper only reconciles
 * the legacy completion flag.
 */
fun legacyOnboardingSyncAction(
    currentLegacyFlag: Boolean,
    setupConfigured: Boolean,
    v1Started: Boolean,
    v1Completed: Boolean,
): V1LegacyOnboardingSyncAction =
    when {
        v1Completed -> if (currentLegacyFlag) V1LegacyOnboardingSyncAction.KEEP else V1LegacyOnboardingSyncAction.SET_COMPLETED
        v1Started -> if (currentLegacyFlag) V1LegacyOnboardingSyncAction.SET_INCOMPLETE else V1LegacyOnboardingSyncAction.KEEP
        setupConfigured -> if (currentLegacyFlag) V1LegacyOnboardingSyncAction.KEEP else V1LegacyOnboardingSyncAction.SET_COMPLETED
        else -> V1LegacyOnboardingSyncAction.KEEP
    }
