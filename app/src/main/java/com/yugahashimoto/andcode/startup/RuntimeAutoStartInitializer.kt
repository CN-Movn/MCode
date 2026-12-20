package com.yugahashimoto.andcode.startup

import android.content.Context
import androidx.startup.Initializer
import com.movn.mcode.v1.onboarding.V1LegacyOnboardingSyncAction
import com.movn.mcode.v1.onboarding.V1OnboardingStep
import com.movn.mcode.v1.onboarding.V1OnboardingStore
import com.movn.mcode.v1.onboarding.installedAgentIds
import com.movn.mcode.v1.onboarding.legacyOnboardingSyncAction
import com.movn.mcode.v1.onboarding.v1LegacySetupFacts
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.core.api.hasConnectedModels
import com.yugahashimoto.andcode.data.repository.RuntimeCatalogRepository
import com.yugahashimoto.andcode.hasUsableRuntimeSetup
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.RuntimeRegistry
import com.yugahashimoto.andcode.runtime.local.AdbConnectionState
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeMetadata
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Runs once per process, via [androidx.startup.AppInitializer], to sync the onboarding-completed
 * flag, select the local OpenCode runtime once it is [Ready][LocalRuntimeStatus.Ready] if nothing
 * else was chosen, restore the wireless-debugging link, and warm the provider catalog.
 *
 * Local OpenCode no longer runs a persistent `opencode serve` daemon, so nothing here starts a
 * background server process.
 */
class RuntimeAutoStartInitializer : Initializer<RuntimeAutoStartInitializer.Result> {
    class Result internal constructor(internal val warmupJob: Job?)

    override fun create(context: Context): Result {
        val app = context.applicationContext as AndCodeApplication
        syncOnboardingCompleted(app)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        var warmupJob: Job? = null
        scope.launch {
            app.localRuntimeManager.state.collect { status ->
                if (status is LocalRuntimeStatus.Ready) {
                    app.runtimeRegistry.selectIfUnset(LOCAL_RUNTIME_ID)
                    if (app.adbConnectionManager.state.value !is AdbConnectionState.Connected) {
                        scope.launch { app.adbConnectionManager.restoreAndReconnect() }
                    }
                    if (app.runtimeRegistry.selected.value?.id != LOCAL_RUNTIME_ID) return@collect
                    warmupJob?.cancel()
                    warmupJob =
                        scope.launch {
                            repeat(CATALOG_WARMUP_ATTEMPTS) {
                                app.catalogRepository.refresh()
                                delay(CATALOG_WARMUP_DELAY_MS)
                                // A restarting local server can return a populated `all` with an
                                // empty `connected` set. Keep warming up until a connected provider
                                // actually offers a model the chat picker can show.
                                if (app.catalogRepository.state.value.providers.hasConnectedModels()) return@launch
                            }
                        }
                }
            }
        }

        return Result(warmupJob)
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()

    companion object {
        internal fun syncOnboardingCompleted(
            app: AndCodeApplication,
            installedMetadata: () -> LocalRuntimeMetadata? = app.localRuntimeInstaller::installedMetadataSnapshot,
        ) {
            val localRuntimeStatus = app.localRuntimeManager.status()
            val hasRemoteConnection = app.settings.connections().isNotEmpty()
            val metadata = runCatching { installedMetadata() }.getOrNull()
            val hasOtherLocalAgent =
                metadata?.let { value ->
                    listOf(LocalAgent.ANTIGRAVITY, LocalAgent.CODEX).any(value::has)
                } == true
            val setupConfigured =
                hasUsableRuntimeSetup(localRuntimeStatus, hasRemoteConnection) ||
                    hasUsableRuntimeSetup(
                        localRuntimeStatus,
                        hasRemoteConnection,
                        hasOtherLocalAgent = hasOtherLocalAgent,
                    )
            val store = V1OnboardingStore(app)
            var progress = store.read()
            // Existing/legacy installations inherit setup completion and are never sent through
            // first-run onboarding again. Active v1 drafts are left alone.
            if (!progress.started && !progress.completed) {
                val facts =
                    v1LegacySetupFacts(app).copy(
                        localRuntimeStatus = localRuntimeStatus,
                        hasRemoteConnection = hasRemoteConnection,
                        hasOtherLocalAgent = hasOtherLocalAgent,
                    )
                if (facts.initialized) {
                    val inheritedAgents = installedAgentIds(metadata)
                    progress =
                        store.update { current ->
                            current.copy(
                                started = true,
                                completed = true,
                                currentStepKey = V1OnboardingStep.SUMMARY.key,
                                selectedAgentIds =
                                    inheritedAgents.ifEmpty { current.selectedAgentIds },
                            )
                        }
                }
            }
            val action =
                legacyOnboardingSyncAction(
                    currentLegacyFlag = app.settings.onboardingCompleted,
                    setupConfigured = setupConfigured,
                    v1Started = progress.started,
                    v1Completed = progress.completed,
                )
            when (action) {
                V1LegacyOnboardingSyncAction.SET_COMPLETED -> app.settings.onboardingCompleted = true
                V1LegacyOnboardingSyncAction.SET_INCOMPLETE -> app.settings.onboardingCompleted = false
                V1LegacyOnboardingSyncAction.KEEP -> Unit
            }
        }

        private const val CATALOG_WARMUP_ATTEMPTS = 4
        private const val CATALOG_WARMUP_DELAY_MS = 2500L
    }
}

/**
 * Applies an explicit user runtime selection.
 */
internal fun selectRuntimeExplicitly(
    id: String,
    registry: RuntimeRegistry,
    catalog: RuntimeCatalogRepository,
    localStatus: LocalRuntimeStatus,
) {
    val alreadySelected = registry.selected.value?.id == id
    registry.select(id)
    if (id == LOCAL_RUNTIME_ID && alreadySelected && localStatus is LocalRuntimeStatus.Ready) {
        catalog.refresh()
    }
}

internal const val LOCAL_RUNTIME_ID = "local-android"
