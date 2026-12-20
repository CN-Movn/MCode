package com.movn.mcode.runtime.orca

import com.movn.mcode.core.model.RuntimeBackendRef
import com.movn.mcode.core.model.RuntimeHealth
import com.movn.mcode.core.model.RuntimeLeaseKind
import com.movn.mcode.core.model.RuntimeLifecycleState
import com.movn.mcode.runtime.api.OperationProgress
import com.movn.mcode.runtime.api.RuntimeCallError
import com.movn.mcode.runtime.api.RuntimeLeaseAware
import com.movn.mcode.runtime.api.RuntimeOperationState
import com.movn.mcode.runtime.api.RuntimeResult
import com.movn.mcode.runtime.api.RuntimeSupervisorPort
import com.movn.mcode.runtime.api.StartReason
import com.movn.mcode.runtime.api.StopReason
import java.net.URI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Optional install/update/rollback/delete worker for Orca server artifacts (slots, SHA-256
 * verification, Debian rootfs). When absent, the supervisor reports an explicit
 * `BackendUnavailable` error instead of pretending an install happened.
 */
interface OrcaArtifactManager {
    suspend fun installOrRepair(onProgress: (OperationProgress) -> Unit): RuntimeResult<String>

    suspend fun update(onProgress: (OperationProgress) -> Unit): RuntimeResult<String>

    suspend fun rollback(onProgress: (OperationProgress) -> Unit): RuntimeResult<String>

    suspend fun deleteData(): RuntimeResult<Unit>
}

/**
 * Product `RuntimeSupervisorPort` implementation for the local Orca Headless Server.
 *
 * - Owns the process lifecycle state machine:
 *   NotInstalled/Stopped -> Starting -> Ready | Failed, Ready -> Stopping -> Stopped;
 * - validates the ready payload (loopback endpoint, runtime-scope pairing) before exposing Ready;
 * - tracks real work leases as `activeWorkCount` via [RuntimeLeaseAware];
 * - observes unexpected process exit and reports `Failed(recoverable = true)`;
 * - delegates install/update/rollback/delete to an injected [OrcaArtifactManager] and fails
 *   honestly when none is configured.
 */
class OrcaRuntimeSupervisor(
    override val backend: RuntimeBackendRef,
    private val launcher: OrcaServerLauncher? = null,
    private val launchSpec: OrcaServerLaunchSpec? = null,
    installedVersion: String? = null,
    private val artifactManager: OrcaArtifactManager? = null,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val readyTimeoutMillis: Long = DEFAULT_READY_TIMEOUT_MS,
    private val stopTimeoutMillis: Long = OrcaServerHandle.DEFAULT_STOP_TIMEOUT_MS,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : RuntimeSupervisorPort, RuntimeLeaseAware {
    private val lifecycleMutex = Mutex()
    private val stateLock = Any()
    private val leases = linkedMapOf<String, RuntimeLeaseKind>()

    @Volatile
    private var installedVersion: String? = installedVersion

    private var currentHandle: OrcaServerHandle? = null
    private var currentReady: OrcaReadyInfo? = null
    private var stopping = false

    private val healthFlow =
        MutableStateFlow(
            RuntimeHealth(
                backend = backend,
                state =
                    if (installedVersion != null) {
                        RuntimeLifecycleState.Stopped
                    } else {
                        RuntimeLifecycleState.NotInstalled
                    },
                activeWorkCount = 0,
                updatedAtMillis = nowMillis(),
            ),
        )
    override val health: StateFlow<RuntimeHealth> = healthFlow.asStateFlow()

    private val operationFlow = MutableStateFlow<RuntimeOperationState>(RuntimeOperationState.Idle)
    override val operation: StateFlow<RuntimeOperationState> = operationFlow.asStateFlow()

    /** Pairing offer of the running server, or null when stopped. Never log its contents. */
    fun activePairingInfo(): OrcaReadyInfo? = synchronized(stateLock) { currentReady }

    fun activePairingCode(): OrcaPairingCode? = synchronized(stateLock) { currentReady?.pairing }

    fun activeEndpoint(): String? = synchronized(stateLock) { currentReady?.boundEndpoint }

    fun activeLeaseIds(): Set<String> = synchronized(stateLock) { leases.keys.toSet() }

    override fun noteLease(kind: RuntimeLeaseKind, leaseId: String) {
        if (leaseId.isBlank()) return
        synchronized(stateLock) {
            leases.putIfAbsent(leaseId, kind)
            refreshHealthLocked(healthFlow.value.state)
        }
    }

    override fun noteLeaseReleased(leaseId: String) {
        synchronized(stateLock) {
            if (leases.remove(leaseId) != null) {
                refreshHealthLocked(healthFlow.value.state)
            }
        }
    }

    override suspend fun installOrRepair(onProgress: (OperationProgress) -> Unit): RuntimeResult<RuntimeHealth> =
        runArtifactOperation("install", onProgress) { manager, progress -> manager.installOrRepair(progress) }

    override suspend fun update(onProgress: (OperationProgress) -> Unit): RuntimeResult<RuntimeHealth> =
        runArtifactOperation("update", onProgress) { manager, progress -> manager.update(progress) }

    override suspend fun rollback(): RuntimeResult<RuntimeHealth> =
        runArtifactOperation("rollback", {}) { manager, progress -> manager.rollback(progress) }

    private suspend fun runArtifactOperation(
        operationName: String,
        onProgress: (OperationProgress) -> Unit,
        block: suspend (OrcaArtifactManager, (OperationProgress) -> Unit) -> RuntimeResult<String>,
    ): RuntimeResult<RuntimeHealth> =
        lifecycleMutex.withLock {
            val manager = artifactManager
            if (manager == null) {
                val error = RuntimeCallError.BackendUnavailable("Orca artifact manager is not configured")
                operationFlow.value =
                    RuntimeOperationState.Failed(operationName, error.message, recoverable = true)
                return RuntimeResult.Failure(error)
            }
            val progress: (OperationProgress) -> Unit = { update ->
                operationFlow.value = RuntimeOperationState.Running(operationName, update)
                try {
                    onProgress(update)
                } catch (_: Exception) {
                    // Progress sinks must never break installs.
                }
            }
            setState(
                if (operationName == "install") {
                    RuntimeLifecycleState.Installing(stage = "install")
                } else {
                    RuntimeLifecycleState.Updating(stage = operationName)
                },
            )
            operationFlow.value = RuntimeOperationState.Running(operationName)
            when (val result = block(manager, progress)) {
                is RuntimeResult.Success -> {
                    installedVersion = result.value
                    setState(RuntimeLifecycleState.Stopped)
                    operationFlow.value = RuntimeOperationState.Completed(operationName, result.value)
                    RuntimeResult.Success(healthFlow.value)
                }
                is RuntimeResult.Failure -> {
                    val message = OrcaRpcErrors.safeText(result.error.message)
                    val previous = installedVersion
                    if (previous == null) {
                        setState(RuntimeLifecycleState.Failed(message, recoverable = true))
                    } else {
                        setState(RuntimeLifecycleState.Stopped)
                    }
                    operationFlow.value =
                        RuntimeOperationState.Failed(operationName, message, recoverable = true)
                    result
                }
            }
        }

    override suspend fun start(reason: StartReason): RuntimeResult<RuntimeHealth> =
        lifecycleMutex.withLock {
            val current = healthFlow.value.state
            val existingHandle = synchronized(stateLock) { currentHandle }
            if (current is RuntimeLifecycleState.Ready && existingHandle != null) {
                return RuntimeResult.Success(healthFlow.value)
            }
            val version = installedVersion
            if (version.isNullOrBlank()) {
                val error = RuntimeCallError.BackendUnavailable("Orca runtime is not installed")
                operationFlow.value = RuntimeOperationState.Failed("start", error.message)
                return RuntimeResult.Failure(error)
            }
            val activeLauncher = launcher
            val spec = launchSpec
            if (activeLauncher == null || spec == null) {
                val message =
                    if (activeLauncher == null) "Orca server launcher is not configured"
                    else "Orca server launch spec is not configured"
                val error = RuntimeCallError.BackendUnavailable(message)
                operationFlow.value = RuntimeOperationState.Failed("start", message)
                return RuntimeResult.Failure(error)
            }
            operationFlow.value = RuntimeOperationState.Running("start")
            setState(RuntimeLifecycleState.Starting(reason.name))
            val handle =
                try {
                    activeLauncher.launch(spec) { }
                } catch (t: Throwable) {
                    val message = OrcaRpcErrors.safeText(t.message ?: "launch failed")
                    setState(RuntimeLifecycleState.Failed("Orca server launch failed: $message", recoverable = true))
                    operationFlow.value = RuntimeOperationState.Failed("start", message, recoverable = true)
                    return RuntimeResult.Failure(
                        RuntimeCallError.BackendUnavailable("Could not launch Orca server: $message"),
                    )
                }
            val ready =
                try {
                    withTimeoutOrNull(readyTimeoutMillis) { handle.ready.await() }
                } catch (t: Throwable) {
                    null
                }
            if (ready == null) {
                runCatching { handle.stop(stopTimeoutMillis) }
                    .onFailure { runCatching { handle.forceStop() } }
                val timeout = handle.exited.isCompleted
                val message =
                    if (timeout) {
                        "Orca server exited before becoming ready"
                    } else {
                        "Orca server did not become ready within ${readyTimeoutMillis}ms"
                    }
                setState(RuntimeLifecycleState.Failed(message, recoverable = true))
                operationFlow.value = RuntimeOperationState.Failed("start", message, recoverable = true)
                return RuntimeResult.Failure(
                    if (timeout) {
                        RuntimeCallError.BackendUnavailable(message)
                    } else {
                        OrcaRpcErrors.timeout(message)
                    },
                )
            }
            val validationError = validateReady(ready)
            if (validationError != null) {
                runCatching { handle.stop(stopTimeoutMillis) }
                setState(RuntimeLifecycleState.Failed(validationError, recoverable = true))
                operationFlow.value = RuntimeOperationState.Failed("start", validationError, recoverable = true)
                return RuntimeResult.Failure(RuntimeCallError.BackendUnavailable(validationError))
            }
            synchronized(stateLock) {
                currentHandle = handle
                currentReady = ready
                stopping = false
                refreshHealthLocked(
                    RuntimeLifecycleState.Ready(
                        version = ready.buildVersion.ifBlank { version },
                        healthDetail =
                            buildString {
                                append("node=").append(ready.nodeVersion ?: "unknown")
                                append(", arch=").append(ready.arch ?: "unknown")
                                append(", endpoint=").append(ready.boundEndpoint)
                                ready.profileStateAuthority?.let { append(", state=").append(it) }
                            },
                        terminalDaemonHealthy = ready.terminalDaemonHealthy,
                    ),
                )
            }
            operationFlow.value =
                RuntimeOperationState.Completed("start", ready.buildVersion.ifBlank { version })
            watchHandleExit(handle)
            RuntimeResult.Success(healthFlow.value)
        }

    override suspend fun stop(reason: StopReason): RuntimeResult<Unit> =
        lifecycleMutex.withLock {
            val handle = synchronized(stateLock) { currentHandle }
            if (handle == null) {
                val current = healthFlow.value.state
                if (current !is RuntimeLifecycleState.NotInstalled) {
                    setState(RuntimeLifecycleState.Stopped)
                }
                operationFlow.value = RuntimeOperationState.Completed("stop")
                return RuntimeResult.Success(Unit)
            }
            synchronized(stateLock) { stopping = true }
            operationFlow.value = RuntimeOperationState.Running("stop", OperationProgress(stage = reason.name))
            setState(RuntimeLifecycleState.Stopping(reason = reason.name))
            try {
                handle.stop(stopTimeoutMillis)
            } catch (_: Throwable) {
                runCatching { handle.forceStop() }
            }
            synchronized(stateLock) {
                currentHandle = null
                currentReady = null
                leases.clear()
                stopping = false
                healthFlow.value =
                    RuntimeHealth(
                        backend = backend,
                        state =
                            if (installedVersion == null) {
                                RuntimeLifecycleState.NotInstalled
                            } else {
                                RuntimeLifecycleState.Stopped
                            },
                        activeWorkCount = 0,
                        updatedAtMillis = nowMillis(),
                    )
            }
            operationFlow.value = RuntimeOperationState.Completed("stop")
            RuntimeResult.Success(Unit)
        }

    override suspend fun deleteRuntimeData(): RuntimeResult<Unit> =
        lifecycleMutex.withLock {
            val handle = synchronized(stateLock) { currentHandle }
            if (handle != null) {
                synchronized(stateLock) { stopping = true }
                setState(RuntimeLifecycleState.Stopping(reason = StopReason.USER_ACTION.name))
                runCatching { handle.stop(stopTimeoutMillis) }
                synchronized(stateLock) {
                    currentHandle = null
                    currentReady = null
                    leases.clear()
                    stopping = false
                }
            }
            val manager = artifactManager
            if (manager == null) {
                val error = RuntimeCallError.BackendUnavailable("Orca data deletion is not configured")
                operationFlow.value = RuntimeOperationState.Failed("deleteData", error.message)
                return RuntimeResult.Failure(error)
            }
            operationFlow.value = RuntimeOperationState.Running("deleteData")
            when (val result = manager.deleteData()) {
                is RuntimeResult.Success -> {
                    installedVersion = null
                    setState(RuntimeLifecycleState.NotInstalled)
                    operationFlow.value = RuntimeOperationState.Completed("deleteData")
                    RuntimeResult.Success(Unit)
                }
                is RuntimeResult.Failure -> {
                    val message = OrcaRpcErrors.safeText(result.error.message)
                    operationFlow.value = RuntimeOperationState.Failed("deleteData", message)
                    result
                }
            }
        }

    private fun watchHandleExit(handle: OrcaServerHandle) {
        scope.launch {
            val exit =
                try {
                    handle.exited.await()
                } catch (_: Throwable) {
                    OrcaProcessExit(exitCode = null, reason = "unknown")
                }
            val shouldReportFailure =
                synchronized(stateLock) {
                    if (currentHandle !== handle) return@launch
                    currentHandle = null
                    currentReady = null
                    if (stopping) {
                        false
                    } else {
                        val message =
                            "Orca server exited unexpectedly (code=${exit.exitCode ?: "unknown"}" +
                                (exit.reason?.let { ", reason=$it" } ?: "") + ")"
                        healthFlow.value =
                            RuntimeHealth(
                                backend = backend,
                                state = RuntimeLifecycleState.Failed(message, recoverable = true),
                                activeWorkCount = leases.size,
                                updatedAtMillis = nowMillis(),
                            )
                        true
                    }
                }
            if (shouldReportFailure) {
                operationFlow.value =
                    RuntimeOperationState.Failed("runtime", "Orca server exited unexpectedly", recoverable = true)
            }
        }
    }

    private fun validateReady(ready: OrcaReadyInfo): String? {
        val endpoint = OrcaEndpointRules.normalizeWebSocketEndpoint(ready.boundEndpoint)
            ?: return "Orca server ready JSON has an invalid endpoint"
        val host = try {
            URI(endpoint).host?.lowercase()
        } catch (_: Exception) {
            null
        }
        if (host != "127.0.0.1" && host != "localhost" && host != "::1") {
            return "Orca server is not bound to a loopback endpoint"
        }
        if (ready.scope != "runtime") {
            return "Orca server pairing offer does not grant runtime scope"
        }
        return null
    }

    private fun setState(next: RuntimeLifecycleState) {
        synchronized(stateLock) { refreshHealthLocked(next) }
    }

    private fun refreshHealthLocked(next: RuntimeLifecycleState) {
        healthFlow.value =
            RuntimeHealth(
                backend = backend,
                state = next,
                activeWorkCount = leases.size,
                updatedAtMillis = nowMillis(),
            )
    }

    companion object {
        const val DEFAULT_READY_TIMEOUT_MS = 30_000L
    }
}
