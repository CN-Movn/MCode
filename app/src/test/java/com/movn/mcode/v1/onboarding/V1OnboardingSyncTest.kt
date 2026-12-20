package com.movn.mcode.v1.onboarding

import org.junit.Assert.assertEquals
import org.junit.Test

class V1OnboardingSyncTest {
    @Test
    fun activeV1DraftIsNeverMarkedCompleteByPartialInstall() {
        assertEquals(
            V1LegacyOnboardingSyncAction.KEEP,
            legacyOnboardingSyncAction(
                currentLegacyFlag = false,
                setupConfigured = true,
                v1Started = true,
                v1Completed = false,
            ),
        )
    }

    @Test
    fun activeV1DraftClearsAnAccidentallyPromotedLegacyFlag() {
        assertEquals(
            V1LegacyOnboardingSyncAction.SET_INCOMPLETE,
            legacyOnboardingSyncAction(
                currentLegacyFlag = true,
                setupConfigured = true,
                v1Started = true,
                v1Completed = false,
            ),
        )
    }

    @Test
    fun completedV1OnboardingPromotesLegacyFlag() {
        assertEquals(
            V1LegacyOnboardingSyncAction.SET_COMPLETED,
            legacyOnboardingSyncAction(
                currentLegacyFlag = false,
                setupConfigured = false,
                v1Started = true,
                v1Completed = true,
            ),
        )
    }

    @Test
    fun legacySetupIsPromotedWhenNoV1DraftExists() {
        assertEquals(
            V1LegacyOnboardingSyncAction.SET_COMPLETED,
            legacyOnboardingSyncAction(
                currentLegacyFlag = false,
                setupConfigured = true,
                v1Started = false,
                v1Completed = false,
            ),
        )
    }

    @Test
    fun legacyCompletionIsNotClobberedWhenRuntimeIsAbsent() {
        assertEquals(
            V1LegacyOnboardingSyncAction.KEEP,
            legacyOnboardingSyncAction(
                currentLegacyFlag = true,
                setupConfigured = false,
                v1Started = false,
                v1Completed = false,
            ),
        )
    }

    @Test
    fun freshInstallWithNoSetupStaysIncomplete() {
        assertEquals(
            V1LegacyOnboardingSyncAction.KEEP,
            legacyOnboardingSyncAction(
                currentLegacyFlag = false,
                setupConfigured = false,
                v1Started = false,
                v1Completed = false,
            ),
        )
    }
}
