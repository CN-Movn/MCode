package com.movn.mcode.core.model

/**
 * Multi-Bot group chat domain models.
 *
 * A Bot group is an independent conversation led by a coordinator ("总管") Bot: a user task goes to
 * the coordinator, which can answer directly or dispatch worker Bots by mentioning them, review
 * their reports, run as many follow-up rounds as it decides are needed, and finally deliver the
 * result to the user. Each member answers with its own real runtime/agent/model/system prompt and
 * private long-term memory; the shared transcript is supplied to each turn as group context only
 * and is never written into any Bot's private memory. Groups, their messages and per-member runtime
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
    /** Worker tasks in a coordinator round run one after another in member order. */
    SEQUENTIAL,

    /** Worker tasks in a coordinator round are dispatched concurrently on their own runtimes. */
    PARALLEL,
}

/**
 * Collaboration policy for a group.
 *
 * A user task is first handled by the coordinator Bot ([coordinatorBotId], defaulting to the first
 * member). The coordinator decides whether to answer directly or dispatch worker Bots by
 * @mentioning them; their reports come back to it for review, and it may run as many follow-up
 * rounds as it decides are needed before delivering the final answer. There is no user-configured
 * round/turn cap — the Agent owns the stopping decision, with an internal safety ceiling kept only
 * to stop runaway loops. [mode] controls how a round of dispatched worker tasks executes and
 * [turnTimeoutMillis] caps one Bot turn.
 */
data class BotGroupOrchestration(
    val mode: BotGroupExecutionMode = BotGroupExecutionMode.PARALLEL,
    val coordinatorBotId: String? = null,
    val turnTimeoutMillis: Long = DEFAULT_TURN_TIMEOUT_MILLIS,
) {
    companion object {
        const val MIN_MEMBERS = 2
        const val MAX_MEMBERS = 16
        const val MIN_TURN_TIMEOUT_MILLIS = 1_000L
        const val MAX_TURN_TIMEOUT_MILLIS = 600_000L
        const val DEFAULT_TURN_TIMEOUT_MILLIS = 120_000L
    }
}

/** The Bot that receives direct user tasks and coordinates worker turns; defaults to the first member. */
val BotGroup.resolvedCoordinatorBotId: String?
    get() = orchestration.coordinatorBotId?.takeIf { it in memberBotIds } ?: memberBotIds.firstOrNull()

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

/** How a Bot turn participates in the group workflow. */
enum class BotGroupTurnRole {
    /** A direct reply to a user mention, explicit target or broadcast. */
    DIRECT,

    /** The coordinator analyzing the user's task and optionally dispatching workers. */
    COORDINATOR_PLAN,

    /** A worker executing a coordinator assignment and reporting back to the coordinator. */
    WORKER,

    /** The coordinator reviewing worker reports and either dispatching another round or finishing. */
    COORDINATOR_REVIEW,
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
    /** 0 = initial user message / coordinator analysis; 1.. = coordinator task cycles. */
    val round: Int = 0,
    /** Which part of the coordinator workflow produced this message. */
    val turnRole: BotGroupTurnRole = BotGroupTurnRole.DIRECT,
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
