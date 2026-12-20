package com.movn.mcode.v1.onboarding

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V1OnboardingGateTest {
    @Test
    fun freshInstallationShowsOnboarding() {
        assertTrue(shouldShowV1Onboarding(V1OnboardingProgress()))
    }

    @Test
    fun completedOnboardingIsNeverShownAgain() {
        assertFalse(shouldShowV1Onboarding(V1OnboardingProgress(started = true, completed = true)))
    }

    @Test
    fun startedDraftResumes() {
        assertTrue(
            shouldShowV1Onboarding(
                V1OnboardingProgress(
                    started = true,
                    completed = false,
                    currentStepKey = V1OnboardingStep.AGENTS.key,
                ),
            ),
        )
    }
}
