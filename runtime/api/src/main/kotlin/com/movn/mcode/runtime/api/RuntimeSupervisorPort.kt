package com.movn.mcode.runtime.api

import com.movn.mcode.core.model.RuntimeBackendRef
import com.movn.mcode.core.model.RuntimeHealth
import com.movn.mcode.core.model.RuntimeLeaseKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class StartReason {
    APP_FOREGROUND_PREWARM,
    USER_ACTION,
    ACTIVE_WORK,
    SCHEDULED_TASK,
    AUTH_FLOW,
}

enum class StopReason {
    USER_ACTION,
    IDLE_GRACE_EXPIRED,
    APP_BACKGROUND_IDLE,
    UPDATE_OR_REPAIR,
    APP_SHUTDOWN,
    LOW_MEMORY,
}

data class OperationProgress(
    val stage: String,
    val fraction: Float? = null,
    val detail: String? = null,
)

sealed interface RuntimeOperationState {
    data object Idle : RuntimeOperationState

    data class Running(val operation: String, val progress: OperationProgress? = null) : RuntimeOperationState

    data class Completed(val operation: String, val message: String? = null) : RuntimeOperationState

    data class Failed(val operation: String, val message: String, val recoverable: Boolean = true) : RuntimeOperationState
}

/**
 * Install/update/rollback and process lifecycle for a backend. Android-specific foreground service
 * and wake-lock wiring lives outside this pure port; adapters receive [StartReason]/[StopReason]
 * from the lifecycle coordinator.
 */
interface RuntimeSupervisorPort {
    val backend: RuntimeBackendRef

    val health: StateFlow<RuntimeHealth>

    val operation: StateFlow<RuntimeOperationState>

    fun observeHealth(): Flow<RuntimeHealth> = health

    suspend fun installOrRepair(onProgress: (OperationProgress) -> Unit = {}): RuntimeResult<RuntimeHealth>

    suspend fun update(onProgress: (OperationProgress) -> Unit = {}): RuntimeResult<RuntimeHealth>

    suspend fun rollback(): RuntimeResult<RuntimeHealth>

    suspend fun start(reason: StartReason): RuntimeResult<RuntimeHealth>

    suspend fun stop(reason: StopReason): RuntimeResult<Unit>

    suspend fun deleteRuntimeData(): RuntimeResult<Unit>
}

/** Optional extension for backends that need to know why work is being kept alive for telemetry. */
interface RuntimeLeaseAware {
    fun noteLease(kind: RuntimeLeaseKind, leaseId: String) = Unit

    fun noteLeaseReleased(leaseId: String) = Unit
}
