package com.movn.mcode.v1.onboarding

import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.hasUsableRuntimeSetup
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeMetadata

/**
 * Facts about an already initialized installation (legacy or current) used to skip first-run
 * onboarding without erasing anything the user configured.
 */
data class V1LegacySetupFacts(
    val legacyOnboardingCompleted: Boolean = false,
    val localRuntimeStatus: LocalRuntimeStatus = LocalRuntimeStatus.NotInstalled,
    val hasRemoteConnection: Boolean = false,
    val hasOtherLocalAgent: Boolean = false,
    val hasExistingCredentials: Boolean = false,
    val hasExistingModelSelection: Boolean = false,
) {
    val runtimeUsable: Boolean
        get() = hasUsableRuntimeSetup(localRuntimeStatus, hasRemoteConnection, hasOtherLocalAgent)

    val initialized: Boolean
        get() = legacyOnboardingCompleted || runtimeUsable || hasExistingCredentials || hasExistingModelSelection
}

/**
 * Pure onboarding gate.
 *
 * An explicit v1 completion always wins. An in-progress v1 draft always wins over the legacy
 * auto-detected flag, because RuntimeAutoStartInitializer may have seen a partial install at some
 * point; the persisted draft is the user's real progress. With no v1 draft at all, any existing
 * initialization (legacy completed flag, usable runtime/remote/other agent, credentials or saved
 * model selection) inherits setup and skips onboarding.
 */
fun shouldShowV1Onboarding(
    progress: V1OnboardingProgress,
    legacy: V1LegacySetupFacts,
): Boolean {
    if (progress.completed) return false
    if (progress.started) return true
    return !legacy.initialized
}

fun v1LegacySetupFacts(app: AndCodeApplication): V1LegacySetupFacts {
    val localRuntimeStatus = app.localRuntimeManager.state.value
    val connections =
        runCatching { app.settings.connections().isNotEmpty() }.getOrDefault(false)
    val metadata: LocalRuntimeMetadata? =
        runCatching { app.localRuntimeInstaller.installedMetadataSnapshot() }.getOrNull()
    val hasOtherLocalAgent =
        metadata?.let { meta ->
            listOf(LocalAgent.ANTIGRAVITY, LocalAgent.CODEX).any(meta::has)
        } == true
    val providerCredential =
        runCatching {
            app.providerCredentials.credentials().isNotEmpty() ||
                app.providerCredentials.managedProviderIds().isNotEmpty()
        }.getOrDefault(false)
    val customProviders =
        runCatching { app.customProviders.definitions().isNotEmpty() }.getOrDefault(false)
    val github = runCatching { !app.settings.githubToken.isNullOrBlank() }.getOrDefault(false)
    val modelSelection =
        runCatching {
            !app.settings.selectedProviderId.isNullOrBlank() &&
                !app.settings.selectedModelId.isNullOrBlank()
        }.getOrDefault(false)
    return V1LegacySetupFacts(
        legacyOnboardingCompleted =
            runCatching { app.settings.onboardingCompleted }.getOrDefault(false),
        localRuntimeStatus = localRuntimeStatus,
        hasRemoteConnection = connections,
        hasOtherLocalAgent = hasOtherLocalAgent,
        hasExistingCredentials = providerCredential || customProviders || github,
        hasExistingModelSelection = modelSelection,
    )
}

/** Read-only gate used by the root app to decide whether first-run onboarding is needed. */
fun shouldShowV1Onboarding(app: AndCodeApplication): Boolean {
    val progress = V1OnboardingStore(app).read()
    return shouldShowV1Onboarding(progress, v1LegacySetupFacts(app))
}

/**
 * Persists inherited completion for an existing/legacy installation so later runtime breakage does
 * not send the user back through first-run onboarding. Returns true when inherited.
 */
fun inheritLegacyV1OnboardingIfNeeded(app: AndCodeApplication): Boolean {
    val store = V1OnboardingStore(app)
    val progress = store.read()
    if (progress.started || progress.completed) return false
    val facts = v1LegacySetupFacts(app)
    if (!facts.initialized) return false
    val metadata =
        runCatching { app.localRuntimeInstaller.installedMetadataSnapshot() }.getOrNull()
    val installedIds =
        installedAgentIds(metadata).ifEmpty {
            if (facts.runtimeUsable && facts.localRuntimeStatus is LocalRuntimeStatus.Ready) {
                setOf(LocalAgent.OPEN_CODE.id)
            } else {
                emptySet()
            }
        }
    store.update { current ->
        current.copy(
            started = true,
            completed = true,
            currentStepKey = V1OnboardingStep.SUMMARY.key,
            selectedAgentIds = installedIds.ifEmpty { current.selectedAgentIds },
        )
    }
    return true
}
