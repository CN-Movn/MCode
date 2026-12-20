package com.movn.mcode.v1.onboarding

import com.yugahashimoto.andcode.data.security.InMemorySharedPreferences
import com.yugahashimoto.andcode.runtime.LocalAgent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V1OnboardingStoreTest {
    @Test
    fun defaultsAreFreshWithOpenCodeSelected() {
        val store = V1OnboardingStore(InMemorySharedPreferences())
        val progress = store.read()
        assertFalse(progress.started)
        assertFalse(progress.completed)
        assertEquals(V1OnboardingStep.WELCOME.key, progress.currentStepKey)
        assertEquals(setOf(LocalAgent.OPEN_CODE.id), progress.selectedAgentIds)
        assertTrue(progress.installPendingAgentIds.isEmpty())
    }

    @Test
    fun roundTripPersistsEveryResumableField() {
        val store = V1OnboardingStore(InMemorySharedPreferences())
        val written =
            store.write(
                V1OnboardingProgress(
                    started = true,
                    currentStepKey = V1OnboardingStep.AUTH.key,
                    selectedAgentIds = setOf(LocalAgent.CODEX.id, LocalAgent.ANTIGRAVITY.id),
                    authSkippedAgentIds = setOf(LocalAgent.ANTIGRAVITY.id),
                    permissionOutcome = "skipped",
                    installPendingAgentIds = setOf(LocalAgent.CODEX.id),
                    installFailedAgentIds = setOf(LocalAgent.ANTIGRAVITY.id),
                    installErrors = mapOf(LocalAgent.ANTIGRAVITY.id to "download failed"),
                    installInterrupted = true,
                ),
            )
        val read = store.read()
        assertEquals(V1OnboardingStep.AUTH.key, read.currentStepKey)
        assertEquals(setOf(LocalAgent.CODEX.id, LocalAgent.ANTIGRAVITY.id), read.selectedAgentIds)
        assertEquals(setOf(LocalAgent.ANTIGRAVITY.id), read.authSkippedAgentIds)
        assertEquals("skipped", read.permissionOutcome)
        assertEquals(setOf(LocalAgent.CODEX.id), read.installPendingAgentIds)
        assertEquals(setOf(LocalAgent.ANTIGRAVITY.id), read.installFailedAgentIds)
        assertEquals("download failed", read.installErrors[LocalAgent.ANTIGRAVITY.id])
        assertTrue(read.installInterrupted)
        assertTrue(written.updatedAtMillis > 0L)
        assertEquals(written.updatedAtMillis, read.updatedAtMillis)
    }

    @Test
    fun explicitEmptySelectionIsPreservedAcrossRestart() {
        val store = V1OnboardingStore(InMemorySharedPreferences())
        store.update { it.copy(selectedAgentIds = emptySet(), started = true) }
        val read = store.read()
        assertTrue(read.selectedAgentIds.isEmpty())
        assertTrue(read.selectedAgents.isEmpty())
    }

    @Test
    fun completionUpdateClearsPendingAndErrors() {
        val store = V1OnboardingStore(InMemorySharedPreferences())
        store.write(
            V1OnboardingProgress(
                started = true,
                installPendingAgentIds = setOf(LocalAgent.CODEX.id),
                installFailedAgentIds = setOf(LocalAgent.CODEX.id),
                installErrors = mapOf(LocalAgent.CODEX.id to "interrupted"),
                installInterrupted = true,
            ),
        )
        store.update { current ->
            current.copy(
                completed = true,
                currentStepKey = V1OnboardingStep.SUMMARY.key,
                installPendingAgentIds = emptySet(),
                installFailedAgentIds = emptySet(),
                installErrors = emptyMap(),
                installInterrupted = false,
            )
        }
        val read = store.read()
        assertTrue(read.completed)
        assertEquals(V1OnboardingStep.SUMMARY.key, read.currentStepKey)
        assertTrue(read.installPendingAgentIds.isEmpty())
        assertTrue(read.installErrors.isEmpty())
        assertFalse(read.installInterrupted)
    }

    @Test
    fun unknownIdsAreDroppedOnRead() {
        val prefs = InMemorySharedPreferences()
        prefs.edit()
            .putString("selected_agents", "codex,removed-agent")
            .commit()
        val store = V1OnboardingStore(prefs)
        assertEquals(setOf(LocalAgent.CODEX.id), store.read().selectedAgentIds)
    }

    @Test
    fun legacyStepKeysAreMigratedWithoutLosingProgress() {
        val prefs = InMemorySharedPreferences()
        prefs.edit()
            .putBoolean("started", true)
            .putString("current_step", "environment")
            .putBoolean("install_interrupted", true)
            .putString("install_pending_agents", LocalAgent.CODEX.id)
            .putString("permission_outcome", "skipped")
            .commit()
        val store = V1OnboardingStore(prefs)
        val migratedEnvironment = store.read()
        assertEquals(V1OnboardingStep.PERMISSIONS.key, migratedEnvironment.currentStepKey)
        assertTrue(migratedEnvironment.started)
        assertTrue(migratedEnvironment.installInterrupted)
        assertEquals(setOf(LocalAgent.CODEX.id), migratedEnvironment.installPendingAgentIds)
        assertEquals("skipped", migratedEnvironment.permissionOutcome)

        prefs.edit().putString("current_step", "runtime").commit()
        assertEquals(V1OnboardingStep.AGENTS.key, store.read().currentStepKey)
    }

    @Test
    fun writingALegacyStepKeyPersistsTheCanonicalStep() {
        val store = V1OnboardingStore(InMemorySharedPreferences())
        val written = store.write(V1OnboardingProgress(started = true, currentStepKey = "runtime"))
        assertEquals(V1OnboardingStep.AGENTS.key, written.currentStepKey)
        assertEquals(V1OnboardingStep.AGENTS.key, store.read().currentStepKey)
    }
}
