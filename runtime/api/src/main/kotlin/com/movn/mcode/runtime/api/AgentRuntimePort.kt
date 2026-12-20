package com.movn.mcode.runtime.api

import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.AgentRuntimeCapabilities
import com.movn.mcode.core.model.ConversationEvent
import com.movn.mcode.core.model.ConversationId
import com.movn.mcode.core.model.ConversationSummary
import com.movn.mcode.core.model.ModelSelection
import com.movn.mcode.core.model.RuntimeBackendRef
import com.movn.mcode.core.model.RuntimeHealth
import com.movn.mcode.core.model.SessionOptionsPatch
import com.movn.mcode.core.model.UserTurn
import kotlinx.coroutines.flow.Flow

data class AgentDescriptor(
    val agent: AgentKind,
    val installed: Boolean,
    val version: String? = null,
    /** Null when the backend does not expose auth state for this agent. */
    val signedIn: Boolean? = null,
    val accountCount: Int? = null,
    val issue: String? = null,
)

data class CreateConversationRequest(
    val agent: AgentKind,
    val projectPath: String,
    val workspacePath: String? = projectPath,
    val title: String? = null,
    val botId: String? = null,
    val modelSelection: ModelSelection? = null,
)

data class TurnHandle(
    val turnId: String,
    val clientMessageId: String? = null,
)

enum class ApprovalDecision {
    ALLOW_ONCE,
    ALLOW_SESSION,
    DENY,
    CANCEL,
}

data class QuestionAnswer(
    val selectedOptions: List<String> = emptyList(),
    val freeText: String? = null,
)

sealed interface RuntimeCallError {
    val message: String

    data class BackendUnavailable(override val message: String) : RuntimeCallError

    data class NotSupported(override val message: String, val feature: String) : RuntimeCallError

    data class AuthenticationRequired(override val message: String) : RuntimeCallError

    data class Transport(override val message: String, val recoverable: Boolean = true) : RuntimeCallError

    data class InvalidRequest(override val message: String) : RuntimeCallError

    data class UnconfirmedDelivery(override val message: String) : RuntimeCallError
}

/** Typed result used across ports so callers never need backend-specific exceptions. */
sealed interface RuntimeResult<out T> {
    data class Success<T>(val value: T) : RuntimeResult<T>

    data class Failure(val error: RuntimeCallError) : RuntimeResult<Nothing>
}

/**
 * The single execution boundary between MCode domain/UI and any agent backend
 * (Orca Headless Server, native OpenCode/Codex/Antigravity adapters, remote OpenCode).
 *
 * Implementations translate backend-specific protocols into [ConversationEvent]s and must keep
 * unsupported operations explicit through [capabilitiesFor]. They must not silently fall back to a
 * different backend or replay an accepted turn.
 */
interface AgentRuntimePort {
    val backend: RuntimeBackendRef

    fun supportsAgent(agent: AgentKind): Boolean

    fun capabilitiesFor(agent: AgentKind): AgentRuntimeCapabilities

    fun observeHealth(): Flow<RuntimeHealth>

    fun observeAgents(): Flow<List<AgentDescriptor>>

    /** All conversations currently known to this backend instance, newest first. */
    suspend fun listConversations(): RuntimeResult<List<ConversationSummary>>

    fun observeConversation(conversationId: ConversationId): Flow<ConversationEvent>

    suspend fun createConversation(request: CreateConversationRequest): RuntimeResult<ConversationSummary>

    suspend fun sendTurn(conversationId: ConversationId, turn: UserTurn): RuntimeResult<TurnHandle>

    suspend fun respondToApproval(
        conversationId: ConversationId,
        requestId: String,
        decision: ApprovalDecision,
    ): RuntimeResult<Unit>

    suspend fun respondToQuestion(
        conversationId: ConversationId,
        requestId: String,
        answer: QuestionAnswer,
    ): RuntimeResult<Unit>

    suspend fun cancelTurn(conversationId: ConversationId, turnId: String? = null): RuntimeResult<Unit>

    suspend fun updateSessionOptions(
        conversationId: ConversationId,
        patch: SessionOptionsPatch,
    ): RuntimeResult<Unit>

    suspend fun closeConversation(conversationId: ConversationId): RuntimeResult<Unit>
}
