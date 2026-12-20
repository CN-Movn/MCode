package com.movn.mcode.v1.onboarding

import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V1OnboardingGateTest {
    @Test
    fun freshInstallationShowsOnboarding() {
        assertTrue(
            shouldShowV1Onboarding(
                progress = V1OnboardingProgress(),
                legacy = V1LegacySetupFacts(),
            ),
        )
    }

    @Test
    fun completedV1OnboardingIsNeverShownAgain() {
        assertFalse(
            shouldShowV1Onboarding(
                progress = V1OnboardingProgress(started = true, completed = true),
                legacy = V1LegacySetupFacts(),
            ),
        )
    }

    @Test
    fun startedV1DraftResumesEvenAfterPartialInstallSetLegacyFlag() {
        assertTrue(
            shouldShowV1Onboarding(
                progress =
                    V1OnboardingProgress(
                        started = true,
                        completed = false,
                        currentStepKey = V1OnboardingStep.AGENTS.key,
                    ),
                legacy =
                    V1LegacySetupFacts(
                        legacyOnboardingCompleted = true,
                        localRuntimeStatus = LocalRuntimeStatus.Ready("1.0.0"),
                    ),
            ),
        )
    }

    @Test
    fun legacyOnboardingCompletedSkipsOnboarding() {
        assertFalse(
            shouldShowV1Onboarding(
                progress = V1OnboardingProgress(),
                legacy = V1LegacySetupFacts(legacyOnboardingCompleted = true),
            ),
        )
    }

    @Test
    fun existingRuntimeSkipsOnboarding() {
        assertFalse(
            shouldShowV1Onboarding(
                progress = V1OnboardingProgress(),
                legacy = V1LegacySetupFacts(localRuntimeStatus = LocalRuntimeStatus.Ready("1.0.0")),
            ),
        )
    }

    @Test
    fun existingRemoteConnectionSkipsOnboarding() {
        assertFalse(
            shouldShowV1Onboarding(
                progress = V1OnboardingProgress(),
                legacy =
                    V1LegacySetupFacts(
                        hasRemoteConnection = true,
                    ),
            ),
        )
    }

    @Test
    fun existingOtherLocalAgentSkipsOnboarding() {
        assertFalse(
            shouldShowV1Onboarding(
                progress = V1OnboardingProgress(),
                legacy = V1LegacySetupFacts(hasOtherLocalAgent = true),
            ),
        )
    }

    @Test
    fun existingCredentialsSkipOnboarding() {
        assertFalse(
            shouldShowV1Onboarding(
                progress = V1OnboardingProgress(),
                legacy = V1LegacySetupFacts(hasExistingCredentials = true),
            ),
        )
    }

    @Test
    fun existingModelSelectionSkipsOnboarding() {
        assertFalse(
            shouldShowV1Onboarding(
                progress = V1OnboardingProgress(),
                legacy = V1LegacySetupFacts(hasExistingModelSelection = true),
            ),
        )
    }

    @Test
    fun brokenRuntimeAloneIsNotInitializedAndStillShowsOnboarding() {
        assertTrue(
            shouldShowV1Onboarding(
                progress = V1OnboardingProgress(),
                legacy = V1LegacySetupFacts(localRuntimeStatus = LocalRuntimeStatus.Broken("missing files")),
            ),
        )
    }
}
