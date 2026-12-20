package com.movn.mcode.core.model

/** Stable identifier for a backend implementation instance (one local runtime, one remote host). */
data class RuntimeBackendRef(
    val id: String,
    val kind: RuntimeBackendKind,
    /** Changes when the backend's data root is reset so old conversations can never resolve to new sessions. */
    val instanceId: String,
    val displayName: String,
    val isLocal: Boolean = kind != RuntimeBackendKind.OPENCODE_REMOTE,
)

enum class RuntimeBackendKind {
    ORCA_LOCAL,
    OPENCODE_LOCAL,
    CODEX_LOCAL,
    ANTIGRAVITY_LOCAL,
    OPENCODE_REMOTE,
}

/** Which execution engine new conversations default to. Running conversations keep their binding. */
enum class RuntimeEngineMode {
    ORCA_PRIMARY,
    NATIVE,
}

/** MCode user-facing conversation identity mapped onto a backend-native session. */
@JvmInline
value class ConversationId(val value: String)

/**
 * Immutable binding between an MCode conversation and the backend session that owns its execution.
 *
 * A backend switch is never implicit: the caller has to create a new conversation (or explicitly
 * hand off) with a new binding. This prevents silently replaying prompts/tools on another runtime.
 */
data class ConversationRef(
    val backendId: String,
    val backendInstanceId: String,
    val nativeSessionId: String,
) {
    init {
        require(backendId.isNotBlank()) { "backendId must not be blank" }
        require(backendInstanceId.isNotBlank()) { "backendInstanceId must not be blank" }
        require(nativeSessionId.isNotBlank()) { "nativeSessionId must not be blank" }
    }

    val key: String get() = "$backendId/$backendInstanceId/$nativeSessionId"
}

enum class ConversationStatus {
    IDLE,
    STARTING,
    RUNNING,
    WAITING_APPROVAL,
    WAITING_ANSWER,
    INTERRUPTED,
    FAILED,
}

data class ConversationSummary(
    val id: ConversationId,
    val backendRef: RuntimeBackendRef,
    val sessionRef: ConversationRef,
    val agent: AgentKind,
    val title: String,
    val projectPath: String?,
    val workspacePath: String?,
    val status: ConversationStatus,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val botId: String? = null,
)

/** User turn submitted to an agent runtime. Attachments are opaque ids resolved by the adapter. */
data class UserTurn(
    val text: String,
    val attachmentIds: List<String> = emptyList(),
    val clientMessageId: String? = null,
)

data class SessionOptionsPatch(
    val modelId: String? = null,
    val reasoningEffortId: String? = null,
    val fastMode: Boolean? = null,
    val agentId: String? = null,
)

/**
 * Backend-neutral events emitted by every [AgentRuntimePort]. Raw backend payloads stay inside the
 * adapter; UI/domain consumers only see these domain shapes.
 */
sealed interface ConversationEvent {
    val conversationId: ConversationId
    val occurredAtMillis: Long

    data class TurnStarted(
        override val conversationId: ConversationId,
        override val occurredAtMillis: Long,
        val turnId: String,
        val clientMessageId: String? = null,
    ) : ConversationEvent

    data class TextDelta(
        override val conversationId: ConversationId,
        override val occurredAtMillis: Long,
        val turnId: String,
        val itemId: String,
        val delta: String,
    ) : ConversationEvent

    data class ToolActivity(
        override val conversationId: ConversationId,
        override val occurredAtMillis: Long,
        val turnId: String,
        val itemId: String,
        val phase: ToolPhase,
        val summary: String,
    ) : ConversationEvent

    data class ApprovalRequested(
        override val conversationId: ConversationId,
        override val occurredAtMillis: Long,
        val turnId: String,
        val requestId: String,
        val title: String,
        val detail: String?,
    ) : ConversationEvent

    data class QuestionAsked(
        override val conversationId: ConversationId,
        override val occurredAtMillis: Long,
        val turnId: String,
        val requestId: String,
        val question: String,
        val options: List<String>,
    ) : ConversationEvent

    data class TurnFinished(
        override val conversationId: ConversationId,
        override val occurredAtMillis: Long,
        val turnId: String,
        val outcome: TurnOutcome,
        val errorMessage: String? = null,
    ) : ConversationEvent
}

enum class ToolPhase {
    STARTED,
    UPDATED,
    COMPLETED,
    FAILED,
}

enum class TurnOutcome {
    COMPLETED,
    CANCELLED,
    INTERRUPTED,
    FAILED,
}
