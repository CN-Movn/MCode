package com.movn.mcode.core.model

/**
 * Multi-Bot group chat domain models.
 *
 * A Bot group is an independent conversation that routes one user message to one or more member
 * Bots. Each member answers with its own real runtime/agent/model/system prompt and private
 * long-term memory; the shared transcript is supplied to each turn as group context only and is
 * never written into any Bot's private memory. Groups, their messages and per-member runtime
 * session mappings live in their own store and are deliberately separate from a Bot's individual
 * conversations and memory versions.
 */
data class BotGroup(
    val id: String,
    val name: String,
    /** Ordered member Bot ids. Always at least [BotGroupOrchestration.MIN_MEMBERS] distinct ids. */
    val memberBotIds: List<String>,
    val orchestration: BotGroupOrchestration = BotGroupOrchestration(),
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
)

enum class BotGroupExecutionMode {
    /** Members of a round answer one after another in member order. */
    SEQUENTIAL,

    /** All members of a round are dispatched concurrently. */
    PARALLEL,
}

/**
 * Bounded collaboration policy for a group.
 *
 * A user message starts the initial round (round 0). Bots can mention other members in their reply;
 * those mentions become follow-up rounds, capped by [maxAutoRounds]. [maxTotalBotTurns] caps every
 * Bot turn spawned by one user message (initial + follow-ups) and [turnTimeoutMillis] caps one
 * Bot turn.
 */
data class BotGroupOrchestration(
    val mode: BotGroupExecutionMode = BotGroupExecutionMode.SEQUENTIAL,
    val maxAutoRounds: Int = DEFAULT_MAX_AUTO_ROUNDS,
    val maxTotalBotTurns: Int = DEFAULT_MAX_TOTAL_BOT_TURNS,
    val turnTimeoutMillis: Long = DEFAULT_TURN_TIMEOUT_MILLIS,
) {
    companion object {
        const val MIN_MEMBERS = 2
        const val MAX_MEMBERS = 16
        const val MIN_AUTO_ROUNDS = 0
        const val MAX_AUTO_ROUNDS = 10
        const val DEFAULT_MAX_AUTO_ROUNDS = 2
        const val MIN_TOTAL_BOT_TURNS = 1
        const val MAX_TOTAL_BOT_TURNS = 50
        const val DEFAULT_MAX_TOTAL_BOT_TURNS = 6
        const val MIN_TURN_TIMEOUT_MILLIS = 1_000L
        const val MAX_TURN_TIMEOUT_MILLIS = 600_000L
        const val DEFAULT_TURN_TIMEOUT_MILLIS = 120_000L
    }
}

enum class BotGroupMessageRole {
    USER,
    BOT,
    SYSTEM,
    /** Orchestration/task-routing record (for example a broadcast assignment). */
    TASK,
}

enum class BotGroupMessageStatus {
    QUEUED,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED,

    /** The runtime asked for permission or an answer that cannot be granted from a headless turn. */
    PENDING_APPROVAL,
}

data class BotGroupAttachment(
    val filename: String,
    val mime: String = "",
    val workspacePath: String? = null,
)

/** Lightweight, display-safe summary of a tool call performed during a Bot turn. */
data class BotGroupToolSummary(
    val name: String,
    val status: String = "completed",
    val title: String? = null,
)

data class BotGroupMessage(
    val id: String,
    val groupId: String,
    val taskId: String,
    val timestampMillis: Long,
    val role: BotGroupMessageRole,
    val status: BotGroupMessageStatus = BotGroupMessageStatus.COMPLETED,
    /** Bot attribution snapshot captured when the turn was queued/ran. */
    val senderBotId: String? = null,
    val senderName: String? = null,
    val senderRole: String? = null,
    val senderAgent: String? = null,
    val senderModel: String? = null,
    val text: String = "",
    val error: String? = null,
    /** 0 = initial user-directed round; 1.. = automatic follow-up rounds. */
    val round: Int = 0,
    /** Member Bot ids explicitly mentioned in this message. */
    val mentions: List<String> = emptyList(),
    /** True when this user message was routed to every member as a broadcast. */
    val broadcast: Boolean = false,
    /** The triggering message for a follow-up Bot turn. */
    val replyToMessageId: String? = null,
    /** The Bot whose reply mentioned this Bot for a follow-up turn. */
    val replyToBotId: String? = null,
    val sessionId: String? = null,
    val runtimeId: String? = null,
    val durationMillis: Long? = null,
    val toolSummary: List<BotGroupToolSummary> = emptyList(),
    val attachments: List<BotGroupAttachment> = emptyList(),
    val updatedAtMillis: Long = timestampMillis,
)

/** Latest runtime session created for one member inside a group (independent of Bot history). */
data class BotGroupMemberSession(
    val groupId: String,
    val botId: String,
    val runtimeId: String,
    val sessionId: String,
    val workspacePath: String = "",
    val title: String = "",
    val updatedAtMillis: Long = 0L,
)
