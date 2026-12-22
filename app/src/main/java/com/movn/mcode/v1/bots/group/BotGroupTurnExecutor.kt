package com.movn.mcode.v1.bots.group

import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotGroupMessageStatus
import com.movn.mcode.core.model.BotGroupToolSummary
import com.movn.mcode.core.model.BotGroupTurnRole
import com.movn.mcode.core.model.BotMemory

/**
 * One Bot turn handed to a real execution backend.
 *
 * [prompt] is already composed by [BotGroupPromptComposer]: it carries this Bot's own identity,
 * role, system prompt, working directory and long-term memory from `BotPromptBuilder`, plus the
 * shared group transcript as group context only. [memory] is the Bot's own memory snapshot (never
 * another Bot's) so executors/tests can verify isolation.
 */
data class BotGroupTurnRequest(
    val groupId: String,
    val groupName: String,
    val taskId: String,
    val botMessageId: String,
    val bot: Bot,
    val memory: BotMemory?,
    val prompt: String,
    val taskText: String,
    val groupContext: String,
    val round: Int = 0,
    val isFollowUp: Boolean = false,
    val triggerMessageId: String? = null,
    val triggerBotId: String? = null,
    val triggerBotName: String? = null,
    val triggerText: String? = null,
    val originalUserText: String = "",
    val timeoutMillis: Long,
    val turnRole: BotGroupTurnRole = BotGroupTurnRole.DIRECT,
    val coordinatorBotId: String? = null,
    val workerReportsText: String? = null,
)

sealed interface BotGroupTurnEvent {
    /** The runtime session was allocated for this turn. */
    data class SessionStarted(
        val sessionId: String,
        val runtimeId: String?,
    ) : BotGroupTurnEvent

    /** Latest accumulated assistant text (streaming snapshot). */
    data class TextSnapshot(val text: String) : BotGroupTurnEvent

    data class Status(
        val status: BotGroupMessageStatus,
        val note: String? = null,
    ) : BotGroupTurnEvent

    /** Latest tool activity summaries for the turn. */
    data class ToolSummaries(val tools: List<BotGroupToolSummary>) : BotGroupTurnEvent

    /**
     * The runtime asked for a permission or user answer that cannot be granted headlessly. When
     * auto-accept is off the turn ends as [BotGroupMessageStatus.PENDING_APPROVAL] rather than
     * faking a tool result or hanging forever.
     */
    data class PendingApproval(
        val kind: String,
        val detail: String? = null,
    ) : BotGroupTurnEvent
}

data class BotGroupTurnResult(
    val status: BotGroupMessageStatus,
    val text: String = "",
    val error: String? = null,
    val sessionId: String? = null,
    val runtimeId: String? = null,
    val durationMillis: Long = 0L,
    val toolSummary: List<BotGroupToolSummary> = emptyList(),
) {
    companion object {
        fun completed(
            text: String,
            sessionId: String? = null,
            runtimeId: String? = null,
            durationMillis: Long = 0L,
            toolSummary: List<BotGroupToolSummary> = emptyList(),
        ): BotGroupTurnResult =
            BotGroupTurnResult(
                status = BotGroupMessageStatus.COMPLETED,
                text = text,
                sessionId = sessionId,
                runtimeId = runtimeId,
                durationMillis = durationMillis,
                toolSummary = toolSummary,
            )

        fun failed(
            error: String,
            text: String = "",
            sessionId: String? = null,
            runtimeId: String? = null,
            durationMillis: Long = 0L,
            toolSummary: List<BotGroupToolSummary> = emptyList(),
        ): BotGroupTurnResult =
            BotGroupTurnResult(
                status = BotGroupMessageStatus.FAILED,
                text = text,
                error = error,
                sessionId = sessionId,
                runtimeId = runtimeId,
                durationMillis = durationMillis,
                toolSummary = toolSummary,
            )

        fun cancelled(
            text: String = "",
            error: String? = null,
            sessionId: String? = null,
            runtimeId: String? = null,
            durationMillis: Long = 0L,
        ): BotGroupTurnResult =
            BotGroupTurnResult(
                status = BotGroupMessageStatus.CANCELLED,
                text = text,
                error = error,
                sessionId = sessionId,
                runtimeId = runtimeId,
                durationMillis = durationMillis,
            )

        fun pendingApproval(
            error: String,
            text: String = "",
            sessionId: String? = null,
            runtimeId: String? = null,
            durationMillis: Long = 0L,
            toolSummary: List<BotGroupToolSummary> = emptyList(),
        ): BotGroupTurnResult =
            BotGroupTurnResult(
                status = BotGroupMessageStatus.PENDING_APPROVAL,
                text = text,
                error = error,
                sessionId = sessionId,
                runtimeId = runtimeId,
                durationMillis = durationMillis,
                toolSummary = toolSummary,
            )
    }
}

/**
 * Executes exactly one member Bot's turn against that Bot's own real runtime/agent/model.
 *
 * The production implementation is [RuntimeBotGroupTurnExecutor]. Tests inject fakes to verify
 * routing, concurrency, caps, cancellation and error isolation without any credentials or network.
 */
interface BotGroupTurnExecutor {
    suspend fun execute(
        request: BotGroupTurnRequest,
        onEvent: suspend (BotGroupTurnEvent) -> Unit = {},
    ): BotGroupTurnResult
}
