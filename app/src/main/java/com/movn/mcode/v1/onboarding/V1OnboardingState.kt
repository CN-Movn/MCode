package com.movn.mcode.v1.onboarding

import com.yugahashimoto.andcode.core.api.ProviderAuthMethod
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeMetadata

/** Ordered steps of the first-run setup flow and the re-enterable setup guide. */
enum class V1OnboardingStep(
    val key: String,
) {
    WELCOME("welcome"),
    PERMISSIONS("permissions"),
    AGENTS("agents"),
    AUTH("auth"),
    MODEL("model"),
    SUMMARY("summary"),
    ;

    val number: Int get() = ordinal + 1

    fun next(): V1OnboardingStep? = entries.getOrNull(ordinal + 1)

    fun previous(): V1OnboardingStep? = entries.getOrNull(ordinal - 1)

    companion object {
        val total: Int get() = entries.size

        /**
         * Persisted keys from earlier builds whose standalone steps were folded into the current
         * six-step flow. Old progress migrates to the nearest meaningful surviving step instead of
         * being dropped or crashing on a missing enum entry.
         */
        private val legacyKeys: Map<String, V1OnboardingStep> =
            mapOf(
                "environment" to PERMISSIONS,
                "runtime" to AGENTS,
            )

        fun fromKey(key: String?): V1OnboardingStep =
            entries.firstOrNull { it.key == key }
                ?: legacyKeys[key]
                ?: WELCOME

        /** Canonical persisted key after migrating legacy step keys. */
        fun canonicalKey(key: String?): String = fromKey(key).key
    }
}

/**
 * Durable progress of the v1 onboarding flow.
 *
 * Only the user decisions and recovery hints live here. Live runtime, installer, authentication
 * and catalog state are always read from the existing business layer, never faked or duplicated.
 */
data class V1OnboardingProgress(
    val started: Boolean = false,
    val completed: Boolean = false,
    val currentStepKey: String = V1OnboardingStep.WELCOME.key,
    val selectedAgentIds: Set<String> = setOf(LocalAgent.OPEN_CODE.id),
    val authSkippedAgentIds: Set<String> = emptySet(),
    /** "granted", "skipped", or null when not answered yet. */
    val permissionOutcome: String? = null,
    val installPendingAgentIds: Set<String> = emptySet(),
    val installFailedAgentIds: Set<String> = emptySet(),
    val installErrors: Map<String, String> = emptyMap(),
    val installInterrupted: Boolean = false,
    val updatedAtMillis: Long = 0L,
) {
    val currentStep: V1OnboardingStep get() = V1OnboardingStep.fromKey(currentStepKey)

    val selectedAgents: Set<LocalAgent>
        get() = selectedAgentIds.mapNotNull(LocalAgent::fromId).toSet()

    val authSkippedAgents: Set<LocalAgent>
        get() = authSkippedAgentIds.mapNotNull(LocalAgent::fromId).toSet()

    val installPendingAgents: Set<LocalAgent>
        get() = installPendingAgentIds.mapNotNull(LocalAgent::fromId).toSet()

    val installFailedAgents: Set<LocalAgent>
        get() = installFailedAgentIds.mapNotNull(LocalAgent::fromId).toSet()

    fun errorFor(agent: LocalAgent): String? = installErrors[agent.id]?.takeIf(String::isNotBlank)

    fun isAuthSkipped(agent: LocalAgent): Boolean = agent.id in authSkippedAgentIds

    fun isInstalledFailure(agent: LocalAgent): Boolean = agent.id in installFailedAgentIds
}

/** ABIs the on-device PRoot runtime can actually execute. Mirrors LocalRuntimeManager. */
val V1_LOCAL_RUNTIME_ABIS: Set<String> = setOf("arm64-v8a", "x86_64")

/**
 * Whether this device can run the local runtime. [LocalRuntimeStatus.UnsupportedAbi] from the real
 * runtime manager is authoritative; the build ABI list is the preflight check.
 */
fun isLocalRuntimeAbiSupported(
    supportedAbis: List<String>,
    runtimeStatus: LocalRuntimeStatus,
): Boolean {
    if (runtimeStatus is LocalRuntimeStatus.UnsupportedAbi) return false
    if (supportedAbis.isEmpty()) return false
    return supportedAbis.any { it in V1_LOCAL_RUNTIME_ABIS }
}

/** Installed agent IDs encoded in the real runtime metadata, if any. */
fun installedAgentIds(metadata: LocalRuntimeMetadata?): Set<String> =
    metadata?.components.orEmpty().filter { LocalAgent.fromId(it) != null }.toSet()

/**
 * Agents currently present on the device, from the real runtime status/metadata and the agent
 * controllers. OpenCode only counts when its runtime is actually usable; Codex/Antigravity count
 * when either their controller or the installed metadata records them.
 */
fun effectiveInstalledAgents(
    metadata: LocalRuntimeMetadata?,
    runtimeStatus: LocalRuntimeStatus,
    codexInstalled: Boolean,
    antigravityInstalled: Boolean,
): Set<LocalAgent> =
    buildSet {
        if (runtimeStatus is LocalRuntimeStatus.Ready || runtimeStatus is LocalRuntimeStatus.Updating) {
            add(LocalAgent.OPEN_CODE)
        }
        if (codexInstalled || metadata?.has(LocalAgent.CODEX) == true) {
            add(LocalAgent.CODEX)
        }
        if (antigravityInstalled || metadata?.has(LocalAgent.ANTIGRAVITY) == true) {
            add(LocalAgent.ANTIGRAVITY)
        }
    }

/** Which step the route opens on for first-run/resume or re-entry setup guide mode. */
fun resolveInitialOnboardingStep(
    startInSetupMode: Boolean,
    progress: V1OnboardingProgress,
): V1OnboardingStep =
    when {
        startInSetupMode -> V1OnboardingStep.AGENTS
        progress.completed -> V1OnboardingStep.SUMMARY
        !progress.started -> V1OnboardingStep.WELCOME
        else -> V1OnboardingStep.fromKey(progress.currentStepKey)
    }

/**
 * Selects the auth method OpenCode Go should use straight away when the user taps its single
 * sign-in action in onboarding.
 *
 * OpenCode's official runtime can expose either an OAuth/browser method or an API key method (the
 * local runtime currently reports API key). OAuth is preferred when present; otherwise the API key
 * method is selected. When the method list is not loaded yet, index 0 matches the API-key fallback
 * that `SettingsViewModel.openProviderAuth` builds, so the user never sees a provider chooser.
 */
fun preferredOpenCodeGoAuthMethodIndex(methods: List<ProviderAuthMethod>): Int {
    if (methods.isEmpty()) return 0
    val browserOAuthIndex =
        methods.indexOfFirst { method ->
            method.type.equals("oauth", ignoreCase = true) &&
                (method.label.contains("browser", ignoreCase = true) || method.label.contains("浏览器"))
        }
    if (browserOAuthIndex >= 0) return browserOAuthIndex
    val oauthIndex = methods.indexOfFirst { it.type.equals("oauth", ignoreCase = true) }
    if (oauthIndex >= 0) return oauthIndex
    val apiIndex = methods.indexOfFirst { it.type.equals("api", ignoreCase = true) }
    if (apiIndex >= 0) return apiIndex
    return 0
}

/**
 * Reconciles a persisted pending install with the real runtime state, for example after the app was
 * force-stopped in the middle of a download.
 *
 * - While anything is really installing, progress is left untouched.
 * - If every pending agent is now installed, the pending/failure marks are cleared.
 * - If the runtime/controller reports a failure, the missing agents get that failure reason.
 * - Otherwise the attempt is marked interrupted so the UI can offer a safe Retry.
 */
fun resolvePendingInstall(
    progress: V1OnboardingProgress,
    installedAgentIds: Set<String>,
    isInstalling: Boolean,
    failureMessages: Map<String, String> = emptyMap(),
    runtimeTerminalError: String? = null,
): V1OnboardingProgress {
    val pending = progress.installPendingAgents
    if (pending.isEmpty() || isInstalling) return progress
    if (pending.all { it.id in installedAgentIds }) {
        return progress.copy(
            installPendingAgentIds = emptySet(),
            installFailedAgentIds = emptySet(),
            installErrors = emptyMap(),
            installInterrupted = false,
        )
    }
    val failedIds = pending.filter { it.id !in installedAgentIds }.map { it.id }.toSet()
    val explicitMessages = failureMessages.filterKeys { it in failedIds && it.isNotBlank() }
    if (explicitMessages.isNotEmpty() || !runtimeTerminalError.isNullOrBlank()) {
        val fallback = runtimeTerminalError?.takeIf(String::isNotBlank)
        return progress.copy(
            installPendingAgentIds = emptySet(),
            installFailedAgentIds = failedIds,
            installErrors = failedIds.associateWith { id -> explicitMessages[id] ?: fallback ?: "" },
            installInterrupted = false,
        )
    }
    return progress.copy(
        installPendingAgentIds = emptySet(),
        installFailedAgentIds = failedIds,
        installErrors = emptyMap(),
        installInterrupted = true,
    )
}

/** Auth is skippable per agent; the next step is always reachable. */
fun markAuthSkipped(
    progress: V1OnboardingProgress,
    agents: Set<LocalAgent>,
): V1OnboardingProgress =
    progress.copy(
        authSkippedAgentIds = progress.authSkippedAgentIds + agents.map { it.id },
    )

fun clearAuthSkipped(
    progress: V1OnboardingProgress,
    agents: Set<LocalAgent>,
): V1OnboardingProgress =
    progress.copy(
        authSkippedAgentIds = progress.authSkippedAgentIds - agents.map { it.id }.toSet(),
    )
