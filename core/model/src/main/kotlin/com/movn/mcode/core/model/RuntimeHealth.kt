package com.movn.mcode.core.model

/** Installable/running state of a runtime backend, independent of any single conversation. */
sealed interface RuntimeLifecycleState {
    data object NotInstalled : RuntimeLifecycleState

    data class Installing(val progress: Float? = null, val stage: String? = null) : RuntimeLifecycleState

    data object Stopped : RuntimeLifecycleState

    data class Starting(val reason: String? = null) : RuntimeLifecycleState

    data class Ready(
        val version: String,
        val healthDetail: String? = null,
        val terminalDaemonHealthy: Boolean? = null,
    ) : RuntimeLifecycleState

    data class Stopping(val reason: String? = null) : RuntimeLifecycleState

    data class Updating(val progress: Float? = null, val stage: String? = null) : RuntimeLifecycleState

    data class Broken(val reason: String) : RuntimeLifecycleState

    data class Failed(val message: String, val recoverable: Boolean = true) : RuntimeLifecycleState
}

data class RuntimeHealth(
    val backend: RuntimeBackendRef,
    val state: RuntimeLifecycleState,
    val activeWorkCount: Int = 0,
    val updatedAtMillis: Long,
)

/** Explicit reasons that keep the runtime warm; used by the lifecycle coordinator. */
enum class RuntimeLeaseKind {
    AGENT_TURN,
    TERMINAL_SESSION,
    INTERACTIVE_LOGIN,
    INSTALL_OR_UPDATE,
    SCHEDULED_TASK,
    BOT_RUN,
    ACCOUNT_REFRESH,
}
