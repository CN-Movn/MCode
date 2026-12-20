package com.movn.mcode.v1.onboarding

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movn.mcode.v1.onboarding.V1OnboardingStep.SUMMARY
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.local.AntigravityControllerState
import com.yugahashimoto.andcode.runtime.local.AntigravityInstallStatus
import com.yugahashimoto.andcode.runtime.local.CodexInstallStatus
import com.yugahashimoto.andcode.runtime.local.CodexUiState
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Owns durable onboarding progress and drives the real runtime/agent installers.
 *
 * Authentication and model selection stay in the existing SettingsViewModel / CodexSignInViewModel
 * / AntigravityController / RuntimeCatalogRepository flows and are wired directly from the route.
 */
class V1OnboardingViewModel(
    private val app: AndCodeApplication,
    private val store: V1OnboardingStore = V1OnboardingStore(app),
) : ViewModel() {
    private val mutableProgress = MutableStateFlow(store.read())
    val progress: StateFlow<V1OnboardingProgress> = mutableProgress.asStateFlow()

    private val mutableMetadata = MutableStateFlow<LocalRuntimeMetadata?>(null)
    val metadata: StateFlow<LocalRuntimeMetadata?> = mutableMetadata.asStateFlow()

    private val mutableMetadataLoaded = MutableStateFlow(false)
    val metadataLoaded: StateFlow<Boolean> = mutableMetadataLoaded.asStateFlow()

    private val mutableInstallStarting = MutableStateFlow(false)
    val installStarting: StateFlow<Boolean> = mutableInstallStarting.asStateFlow()

    private val mutableEnvironmentRefreshing = MutableStateFlow(false)
    val environmentRefreshing: StateFlow<Boolean> = mutableEnvironmentRefreshing.asStateFlow()

    private var reconcileInFlight = false

    init {
        viewModelScope.launch {
            refreshMetadataNow()
            withContext(Dispatchers.IO) {
                runCatching { app.localRuntimeManager.recoverInterruptedUpdate() }
                runCatching { app.localRuntimeManager.status() }
            }
            app.codexController.refresh()
            app.antigravityController.refresh()
            refreshMetadataNow()
        }
        viewModelScope.launch {
            delay(2_000L)
            refreshMetadataNow()
            reconcilePendingInstall()
        }
        // Observe real install state and settle any persisted pending install that finished (or was
        // interrupted) while the route was not composed / the process was dead.
        viewModelScope.launch {
            combine(
                app.localRuntimeManager.state,
                app.codexController.state,
                app.antigravityController.state,
            ) { runtime, codex, antigravity -> Triple(runtime, codex, antigravity) }
                .collectLatest { (runtime, codex, antigravity) ->
                    val installing = isInstalling(runtime, codex, antigravity)
                    if (!installing &&
                        !mutableInstallStarting.value &&
                        _progress().installPendingAgentIds.isNotEmpty()
                    ) {
                        delay(350)
                        refreshMetadataNow()
                        reconcilePendingInstall()
                    }
                }
        }
    }

    private fun _progress(): V1OnboardingProgress = mutableProgress.value

    private fun applyProgress(next: V1OnboardingProgress) {
        val written = store.write(next)
        mutableProgress.value = written
    }

    private fun updateProgress(transform: (V1OnboardingProgress) -> V1OnboardingProgress) {
        applyProgress(transform(mutableProgress.value))
    }

    private suspend fun refreshMetadataNow() {
        val metadata =
            withContext(Dispatchers.IO) {
                runCatching { app.localRuntimeInstaller.installedMetadataSnapshot() }.getOrNull()
            }
        mutableMetadata.value = metadata
        mutableMetadataLoaded.value = true
    }

    fun refreshMetadata() {
        viewModelScope.launch { refreshMetadataNow() }
    }

    fun markStarted() {
        updateProgress { current ->
            if (current.started) current else current.copy(started = true)
        }
    }

    fun saveStep(step: V1OnboardingStep) {
        updateProgress { current ->
            if (current.currentStepKey == step.key) current else current.copy(currentStepKey = step.key)
        }
    }

    fun setPermissionOutcome(outcome: String) {
        updateProgress { current -> current.copy(permissionOutcome = outcome) }
    }

    fun toggleAgent(agent: LocalAgent) {
        if (mutableInstallStarting.value || isAnyInstallRunning()) return
        updateProgress { current ->
            val next = current.selectedAgents.toMutableSet()
            if (!next.add(agent)) next.remove(agent)
            current.copy(
                selectedAgentIds = next.map { it.id }.toSet(),
                installInterrupted = false,
            )
        }
    }

    fun selectAgentsForSetup(installed: Set<LocalAgent>) {
        if (installed.isEmpty()) return
        updateProgress { current ->
            val ids = installed.map { it.id }.toSet()
            if (current.selectedAgentIds == ids) current else current.copy(selectedAgentIds = ids)
        }
    }

    fun markAuthSkipped(agent: LocalAgent) {
        updateProgress { current -> markAuthSkipped(current, setOf(agent)) }
    }

    fun clearAuthSkipped(agent: LocalAgent) {
        updateProgress { current -> clearAuthSkipped(current, setOf(agent)) }
    }

    fun skipUnfinishedAuth(agents: Set<LocalAgent>) {
        if (agents.isEmpty()) return
        updateProgress { current -> markAuthSkipped(current, agents) }
    }

    fun onAgentAuthenticated(agent: LocalAgent) {
        if (!_progress().isAuthSkipped(agent)) return
        updateProgress { current -> clearAuthSkipped(current, setOf(agent)) }
    }

    fun refreshEnvironment() {
        if (mutableEnvironmentRefreshing.value) return
        mutableEnvironmentRefreshing.value = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    runCatching { app.localRuntimeManager.recoverInterruptedUpdate() }
                    runCatching { app.localRuntimeManager.status() }
                }
                app.codexController.refresh()
                app.antigravityController.refresh()
                refreshMetadataNow()
            } finally {
                mutableEnvironmentRefreshing.value = false
            }
        }
    }

    fun restartLocalRuntime() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { app.localRuntimeManager.restart() } }
            refreshMetadataNow()
        }
    }

    /** Starts the real installer for [agents], choosing the same entry points as the legacy guide. */
    fun startInstall(agents: Set<LocalAgent>) {
        if (agents.isEmpty() || mutableInstallStarting.value || isAnyInstallRunning()) return
        if (!isLocalRuntimeAbiSupported(Build.SUPPORTED_ABIS.toList(), app.localRuntimeManager.state.value)) {
            // The ABI blocker lives on the Agents step now; never start an installer that cannot run.
            finishInstallFailure(
                agents = agents,
                installed = currentInstalledAgents(),
                reason = app.getString(R.string.v1_onboarding_install_error_unsupported),
            )
            return
        }
        mutableInstallStarting.value = true
        updateProgress { current ->
            current.copy(
                selectedAgentIds = agents.map { it.id }.toSet(),
                installPendingAgentIds = agents.map { it.id }.toSet(),
                installFailedAgentIds = emptySet(),
                installErrors = emptyMap(),
                installInterrupted = false,
            )
        }
        viewModelScope.launch {
            try {
                when {
                    LocalAgent.OPEN_CODE in agents ->
                        runServiceInstall(agents)
                    LocalAgent.ANTIGRAVITY in agents ->
                        runAntigravityInstall(agents)
                    LocalAgent.CODEX in agents ->
                        runCodexInstall(agents)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Throwable) {
                val installed = currentInstalledAgents()
                finishInstallFailure(agents, installed, error.message)
            } finally {
                mutableInstallStarting.value = false
                refreshMetadata()
            }
        }
    }

    private suspend fun runServiceInstall(agents: Set<LocalAgent>) {
        val stateFlow = app.localRuntimeManager.state
        val initial = stateFlow.value
        val startedService = runCatching { app.localRuntimeController.installAndStart(agents) }
        if (startedService.isFailure) {
            finishInstallFailure(agents, currentInstalledAgents(), startedService.exceptionOrNull()?.message)
            return
        }
        val firstTransition =
            withTimeoutOrNull(INSTALL_START_TIMEOUT_MS) {
                stateFlow.first { current ->
                    current is LocalRuntimeStatus.Installing || current != initial
                }
            }
        if (firstTransition == null) {
            finishInstallFailure(
                agents,
                currentInstalledAgents(),
                app.getString(R.string.v1_onboarding_install_error_start_timeout),
            )
            return
        }
        val terminal =
            if (firstTransition is LocalRuntimeStatus.Installing) {
                stateFlow.first { current ->
                    current is LocalRuntimeStatus.Ready ||
                        current is LocalRuntimeStatus.Broken ||
                        current is LocalRuntimeStatus.UnsupportedAbi ||
                        current is LocalRuntimeStatus.NotInstalled
                }
            } else {
                firstTransition
            }
        val resolvedStatus =
            withContext(Dispatchers.IO) {
                runCatching { app.localRuntimeManager.status() }.getOrDefault(terminal)
            }
        refreshMetadataNow()
        val codex = app.codexController.state.value
        val antigravity = app.antigravityController.state.value
        app.codexController.refresh()
        app.antigravityController.refresh()
        val installed =
            effectiveInstalledAgents(
                metadata = mutableMetadata.value,
                runtimeStatus = resolvedStatus,
                codexInstalled = codex.installed,
                antigravityInstalled = antigravity.installed,
            )
        val failureReason =
            when (terminal) {
                is LocalRuntimeStatus.Broken -> terminal.reason
                is LocalRuntimeStatus.UnsupportedAbi ->
                    app.getString(R.string.v1_onboarding_env_unsupported_abi_status, terminal.abi)
                else -> null
            }
        finishInstallOutcome(agents, installed, failureReason)
    }

    private suspend fun runAntigravityInstall(agents: Set<LocalAgent>) {
        val stateFlow = app.antigravityController.state
        app.antigravityController.install(agents)
        val started =
            withTimeoutOrNull(INSTALL_START_TIMEOUT_MS) {
                stateFlow.first {
                    it.install is AntigravityInstallStatus.Installing ||
                        it.install is AntigravityInstallStatus.Failed
                }
            }
        if (started == null) {
            finishInstallFailure(
                agents,
                currentInstalledAgents(),
                app.getString(R.string.v1_onboarding_install_error_start_timeout),
            )
            return
        }
        val terminal =
            if (started.install is AntigravityInstallStatus.Installing) {
                stateFlow.first {
                    it.install is AntigravityInstallStatus.Failed ||
                        it.install is AntigravityInstallStatus.Ready ||
                        (it.install is AntigravityInstallStatus.Idle && it.installed)
                }
            } else {
                started
            }
        app.codexController.refresh()
        app.antigravityController.refresh()
        withContext(Dispatchers.IO) { runCatching { app.localRuntimeManager.status() } }
        val installed = waitForInstalledAgents(agents)
        val failureReason = (terminal.install as? AntigravityInstallStatus.Failed)?.message
        finishInstallOutcome(agents, installed, failureReason)
    }

    private suspend fun runCodexInstall(agents: Set<LocalAgent>) {
        val stateFlow = app.codexController.state
        app.codexController.install(agents)
        val started =
            withTimeoutOrNull(INSTALL_START_TIMEOUT_MS) {
                stateFlow.first {
                    it.install is CodexInstallStatus.Installing ||
                        it.install is CodexInstallStatus.Failed
                }
            }
        if (started == null) {
            finishInstallFailure(
                agents,
                currentInstalledAgents(),
                app.getString(R.string.v1_onboarding_install_error_start_timeout),
            )
            return
        }
        val terminal =
            if (started.install is CodexInstallStatus.Installing) {
                stateFlow.first {
                    it.install is CodexInstallStatus.Failed ||
                        it.install is CodexInstallStatus.Idle
                }
            } else {
                started
            }
        app.antigravityController.refresh()
        app.codexController.refresh()
        withContext(Dispatchers.IO) { runCatching { app.localRuntimeManager.status() } }
        val installed = waitForInstalledAgents(agents)
        val failureReason = (terminal.install as? CodexInstallStatus.Failed)?.message
        finishInstallOutcome(agents, installed, failureReason)
    }

    private suspend fun waitForInstalledAgents(agents: Set<LocalAgent>): Set<LocalAgent> {
        repeat(METADATA_SETTLE_ATTEMPTS) { attempt ->
            refreshMetadataNow()
            val installed = currentInstalledAgents()
            if (agents.all { it in installed }) return installed
            if (attempt < METADATA_SETTLE_ATTEMPTS - 1) delay(METADATA_SETTLE_DELAY_MS)
        }
        return currentInstalledAgents()
    }

    private fun currentInstalledAgents(): Set<LocalAgent> {
        val runtime = app.localRuntimeManager.state.value
        val codex = app.codexController.state.value
        val antigravity = app.antigravityController.state.value
        return effectiveInstalledAgents(
            metadata = mutableMetadata.value,
            runtimeStatus = runtime,
            codexInstalled = codex.installed,
            antigravityInstalled = antigravity.installed,
        )
    }

    private suspend fun finishInstallOutcome(
        agents: Set<LocalAgent>,
        installed: Set<LocalAgent>,
        failureReason: String?,
    ) {
        if (agents.all { it in installed }) {
            recordInstallSuccess(agents)
        } else {
            finishInstallFailure(agents, installed, failureReason)
        }
    }

    private fun finishInstallFailure(
        agents: Set<LocalAgent>,
        installed: Set<LocalAgent>,
        reason: String?,
    ) {
        val missing = agents.filter { it !in installed }
        if (missing.isEmpty()) {
            recordInstallSuccess(agents)
            return
        }
        val detail =
            reason?.takeIf(String::isNotBlank)
                ?: app.getString(R.string.v1_onboarding_install_error_generic)
        updateProgress { current ->
            current.copy(
                installPendingAgentIds = emptySet(),
                installFailedAgentIds = missing.map { it.id }.toSet(),
                installErrors = missing.associate { it.id to detail },
                installInterrupted = false,
            )
        }
        refreshMetadata()
    }

    private fun recordInstallSuccess(agents: Set<LocalAgent>) {
        updateProgress { current ->
            current.copy(
                installPendingAgentIds = emptySet(),
                installFailedAgentIds = emptySet(),
                installErrors = emptyMap(),
                installInterrupted = false,
            )
        }
        refreshMetadata()
        app.codexController.refresh()
        app.antigravityController.refresh()
        selectRuntimeAfterInstall(agents)
    }

    private fun selectRuntimeAfterInstall(agents: Set<LocalAgent>) {
        val installed = currentInstalledAgents()
        val preferred =
            listOf(LocalAgent.OPEN_CODE, LocalAgent.CODEX, LocalAgent.ANTIGRAVITY)
                .firstOrNull { it in agents && it in installed }
                ?: return
        val current = app.runtimeRegistry.selected.value
        val currentUsable = current != null && (current.agent == null || current.agent in installed)
        if (!currentUsable) {
            runCatching { app.selectRuntime(preferred.targetId) }
        }
        app.catalogRepository.refreshProvidersOnly()
    }

    /**
     * Resolves a persisted pending install against real state. Safe to call repeatedly; callers
     * invoke it after returning to the route or whenever real install flows become idle.
     */
    fun reconcilePendingInstall() {
        if (reconcileInFlight || mutableInstallStarting.value) return
        val current = _progress()
        val pending = current.installPendingAgents
        if (pending.isEmpty()) return
        val runtime = app.localRuntimeManager.state.value
        val codex = app.codexController.state.value
        val antigravity = app.antigravityController.state.value
        if (isInstalling(runtime, codex, antigravity)) return
        // Give a just-requested install a short window to reach its Installing state.
        if (current.updatedAtMillis > 0 && System.currentTimeMillis() - current.updatedAtMillis < 1_200) {
            return
        }
        reconcileInFlight = true
        viewModelScope.launch {
            try {
                refreshMetadataNow()
                val latest = _progress()
                val latestPending = latest.installPendingAgents
                if (latestPending.isEmpty()) return@launch
                val runtimeNow = app.localRuntimeManager.state.value
                val codexNow = app.codexController.state.value
                val antigravityNow = app.antigravityController.state.value
                if (isInstalling(runtimeNow, codexNow, antigravityNow)) return@launch
                val installed = currentInstalledAgents().map { it.id }.toSet()
                val failures =
                    buildMap {
                        (codexNow.install as? CodexInstallStatus.Failed)?.let { failed ->
                            put(
                                LocalAgent.CODEX.id,
                                failed.message?.takeIf(String::isNotBlank)
                                    ?: app.getString(R.string.v1_onboarding_install_error_generic),
                            )
                        }
                        (antigravityNow.install as? AntigravityInstallStatus.Failed)?.let { failed ->
                            put(LocalAgent.ANTIGRAVITY.id, failed.message)
                        }
                    }
                val runtimeError =
                    when (runtimeNow) {
                        is LocalRuntimeStatus.Broken -> runtimeNow.reason
                        is LocalRuntimeStatus.UnsupportedAbi ->
                            app.getString(R.string.v1_onboarding_env_unsupported_abi_status, runtimeNow.abi)
                        else -> null
                    }
                val next =
                    resolvePendingInstall(
                        progress = latest,
                        installedAgentIds = installed,
                        isInstalling = false,
                        failureMessages = failures,
                        runtimeTerminalError = runtimeError,
                    )
                applyProgress(next)
                val completedNow =
                    latestPending.isNotEmpty() &&
                        next.installPendingAgentIds.isEmpty() &&
                        next.installFailedAgentIds.isEmpty() &&
                        next.installErrors.isEmpty() &&
                        !next.installInterrupted
                if (completedNow) {
                    refreshMetadata()
                    app.codexController.refresh()
                    app.antigravityController.refresh()
                    selectRuntimeAfterInstall(latestPending)
                }
            } finally {
                reconcileInFlight = false
            }
        }
    }

    fun completeOnboarding() {
        updateProgress { current ->
            current.copy(
                started = true,
                completed = true,
                currentStepKey = SUMMARY.key,
                installPendingAgentIds = emptySet(),
                installFailedAgentIds = emptySet(),
                installErrors = emptyMap(),
                installInterrupted = false,
            )
        }
        runCatching { app.settings.onboardingCompleted = true }
    }

    private fun isAnyInstallRunning(): Boolean {
        val runtime = app.localRuntimeManager.state.value
        val codex = app.codexController.state.value
        val antigravity = app.antigravityController.state.value
        return isInstalling(runtime, codex, antigravity)
    }

    private fun isInstalling(
        runtime: LocalRuntimeStatus,
        codex: CodexUiState,
        antigravity: AntigravityControllerState,
    ): Boolean =
        runtime is LocalRuntimeStatus.Installing ||
            runtime is LocalRuntimeStatus.Updating ||
            codex.install is CodexInstallStatus.Installing ||
            antigravity.install is AntigravityInstallStatus.Installing

    private companion object {
        const val INSTALL_START_TIMEOUT_MS = 15_000L
        const val METADATA_SETTLE_ATTEMPTS = 24
        const val METADATA_SETTLE_DELAY_MS = 250L
    }
}
