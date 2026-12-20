package com.movn.mcode.v1.onboarding

import com.yugahashimoto.andcode.core.api.ProviderAuthMethod
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V1OnboardingStateTest {
    @Test
    fun arm64AndX86AreSupported() {
        assertTrue(isLocalRuntimeAbiSupported(listOf("arm64-v8a"), LocalRuntimeStatus.NotInstalled))
        assertTrue(isLocalRuntimeAbiSupported(listOf("x86_64", "arm64-v8a"), LocalRuntimeStatus.NotInstalled))
    }

    @Test
    fun unsupportedAbisAndRuntimeStatusAreHonest() {
        assertFalse(isLocalRuntimeAbiSupported(listOf("armeabi-v7a", "armeabi"), LocalRuntimeStatus.NotInstalled))
        assertFalse(isLocalRuntimeAbiSupported(emptyList(), LocalRuntimeStatus.NotInstalled))
        assertFalse(
            isLocalRuntimeAbiSupported(
                listOf("arm64-v8a"),
                LocalRuntimeStatus.UnsupportedAbi("arm64-v8a"),
            ),
        )
    }

    @Test
    fun sixStepOrderNumbersAndNavigation() {
        val expected =
            listOf(
                V1OnboardingStep.WELCOME,
                V1OnboardingStep.PERMISSIONS,
                V1OnboardingStep.AGENTS,
                V1OnboardingStep.AUTH,
                V1OnboardingStep.MODEL,
                V1OnboardingStep.SUMMARY,
            )
        assertEquals(expected, V1OnboardingStep.entries)
        assertEquals(6, V1OnboardingStep.total)
        expected.forEachIndexed { index, step ->
            assertEquals(index + 1, step.number)
            assertEquals(expected.getOrNull(index + 1), step.next())
            assertEquals(expected.getOrNull(index - 1), step.previous())
        }
        assertNull(V1OnboardingStep.SUMMARY.next())
        assertNull(V1OnboardingStep.WELCOME.previous())
    }

    @Test
    fun legacyStepKeysMigrateToSurvivingSteps() {
        assertEquals(V1OnboardingStep.PERMISSIONS, V1OnboardingStep.fromKey("environment"))
        assertEquals(V1OnboardingStep.AGENTS, V1OnboardingStep.fromKey("runtime"))
        assertEquals(V1OnboardingStep.PERMISSIONS.key, V1OnboardingStep.canonicalKey("environment"))
        assertEquals(V1OnboardingStep.AGENTS.key, V1OnboardingStep.canonicalKey("runtime"))
        assertEquals(V1OnboardingStep.WELCOME, V1OnboardingStep.fromKey("removed-step"))
        assertEquals(V1OnboardingStep.AUTH, V1OnboardingStep.fromKey(V1OnboardingStep.AUTH.key))
        assertEquals(
            V1OnboardingStep.PERMISSIONS,
            resolveInitialOnboardingStep(
                false,
                V1OnboardingProgress(started = true, currentStepKey = "environment"),
            ),
        )
        assertEquals(
            V1OnboardingStep.AGENTS,
            resolveInitialOnboardingStep(
                false,
                V1OnboardingProgress(started = true, currentStepKey = "runtime"),
            ),
        )
    }

    @Test
    fun initialStepResumeAndSetupMode() {
        assertEquals(
            V1OnboardingStep.WELCOME,
            resolveInitialOnboardingStep(false, V1OnboardingProgress()),
        )
        assertEquals(
            V1OnboardingStep.AGENTS,
            resolveInitialOnboardingStep(
                false,
                V1OnboardingProgress(started = true, currentStepKey = V1OnboardingStep.AGENTS.key),
            ),
        )
        assertEquals(
            V1OnboardingStep.SUMMARY,
            resolveInitialOnboardingStep(
                false,
                V1OnboardingProgress(started = true, completed = true),
            ),
        )
        assertEquals(
            V1OnboardingStep.AGENTS,
            resolveInitialOnboardingStep(
                true,
                V1OnboardingProgress(started = true, currentStepKey = V1OnboardingStep.AUTH.key),
            ),
        )
    }

    @Test
    fun openCodeGoPrefersBrowserOAuthMethodOverApiKey() {
        val api = ProviderAuthMethod(type = "api", label = "API key")
        val oauthCode = ProviderAuthMethod(type = "oauth", label = "Code sign-in")
        val browser = ProviderAuthMethod(type = "oauth", label = "Browser sign-in")

        assertEquals(1, preferredOpenCodeGoAuthMethodIndex(listOf(api, oauthCode)))
        assertEquals(0, preferredOpenCodeGoAuthMethodIndex(listOf(oauthCode, api)))
        assertEquals(2, preferredOpenCodeGoAuthMethodIndex(listOf(api, oauthCode, browser)))
        assertEquals(0, preferredOpenCodeGoAuthMethodIndex(listOf(oauthCode)))
        assertEquals(0, preferredOpenCodeGoAuthMethodIndex(listOf(api)))
        assertEquals(1, preferredOpenCodeGoAuthMethodIndex(listOf(ProviderAuthMethod("other", "Other"), api)))
        // No loaded methods falls back to index 0, matching SettingsViewModel's API-key fallback.
        assertEquals(0, preferredOpenCodeGoAuthMethodIndex(emptyList()))
    }

    @Test
    fun pendingInstallSuccessClearsProgress() {
        val progress =
            V1OnboardingProgress(
                started = true,
                selectedAgentIds = setOf(LocalAgent.OPEN_CODE.id, LocalAgent.CODEX.id),
                installPendingAgentIds = setOf(LocalAgent.OPEN_CODE.id, LocalAgent.CODEX.id),
                installFailedAgentIds = setOf(LocalAgent.CODEX.id),
                installErrors = mapOf(LocalAgent.CODEX.id to "old"),
                installInterrupted = true,
            )
        val resolved =
            resolvePendingInstall(
                progress = progress,
                installedAgentIds = setOf(LocalAgent.OPEN_CODE.id, LocalAgent.CODEX.id),
                isInstalling = false,
            )
        assertTrue(resolved.installPendingAgentIds.isEmpty())
        assertTrue(resolved.installFailedAgentIds.isEmpty())
        assertTrue(resolved.installErrors.isEmpty())
        assertFalse(resolved.installInterrupted)
    }

    @Test
    fun pendingInstallFailureKeepsOnlyMissingAgentsWithReason() {
        val progress =
            V1OnboardingProgress(
                started = true,
                installPendingAgentIds = setOf(LocalAgent.OPEN_CODE.id, LocalAgent.CODEX.id),
            )
        val resolved =
            resolvePendingInstall(
                progress = progress,
                installedAgentIds = setOf(LocalAgent.OPEN_CODE.id),
                isInstalling = false,
                runtimeTerminalError = "network error",
            )
        assertTrue(resolved.installPendingAgentIds.isEmpty())
        assertEquals(setOf(LocalAgent.CODEX.id), resolved.installFailedAgentIds)
        assertEquals("network error", resolved.installErrors[LocalAgent.CODEX.id])
        assertFalse(resolved.installInterrupted)
    }

    @Test
    fun pendingInstallWithoutFailureIsMarkedInterrupted() {
        val progress =
            V1OnboardingProgress(
                started = true,
                installPendingAgentIds = setOf(LocalAgent.CODEX.id),
            )
        val resolved =
            resolvePendingInstall(
                progress = progress,
                installedAgentIds = emptySet(),
                isInstalling = false,
            )
        assertTrue(resolved.installPendingAgentIds.isEmpty())
        assertEquals(setOf(LocalAgent.CODEX.id), resolved.installFailedAgentIds)
        assertTrue(resolved.installInterrupted)
    }

    @Test
    fun pendingInstallWhileInstallingIsUntouched() {
        val progress =
            V1OnboardingProgress(
                started = true,
                installPendingAgentIds = setOf(LocalAgent.CODEX.id),
            )
        val resolved =
            resolvePendingInstall(
                progress = progress,
                installedAgentIds = emptySet(),
                isInstalling = true,
            )
        assertEquals(progress, resolved)
    }

    @Test
    fun authSkipIsPerAgentAndReversible() {
        val progress = V1OnboardingProgress(started = true)
        val skipped = markAuthSkipped(progress, setOf(LocalAgent.CODEX))
        assertTrue(skipped.isAuthSkipped(LocalAgent.CODEX))
        assertFalse(skipped.isAuthSkipped(LocalAgent.OPEN_CODE))
        val cleared = clearAuthSkipped(skipped, setOf(LocalAgent.CODEX))
        assertFalse(cleared.isAuthSkipped(LocalAgent.CODEX))
    }

    @Test
    fun installedAgentsComeFromRealRuntimeStateAndMetadata() {
        val metadata =
            LocalRuntimeMetadata(
                version = "1.0.0",
                installedAt = 1L,
                components = setOf(LocalAgent.CODEX.id, LocalAgent.ANTIGRAVITY.id),
            )
        val installed =
            effectiveInstalledAgents(
                metadata = metadata,
                runtimeStatus = LocalRuntimeStatus.Ready("1.0.0"),
                codexInstalled = false,
                antigravityInstalled = false,
            )
        assertEquals(
            setOf(LocalAgent.OPEN_CODE, LocalAgent.CODEX, LocalAgent.ANTIGRAVITY),
            installed,
        )
        val brokenOpenCode =
            effectiveInstalledAgents(
                metadata = metadata,
                runtimeStatus = LocalRuntimeStatus.Broken("missing files"),
                codexInstalled = false,
                antigravityInstalled = false,
            )
        assertEquals(setOf(LocalAgent.CODEX, LocalAgent.ANTIGRAVITY), brokenOpenCode)
    }
}
