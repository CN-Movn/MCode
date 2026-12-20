package com.movn.mcode.core.model

/**
 * A local-first Bot owned by MCode App Core.
 *
 * The Bot identity, memory and schedules belong to MCode; agent conversations execute through an
 * [AgentRuntimePort] and are linked by [id]. Multiple Bots may use the same agent/model with
 * different instructions, memory and working directories.
 */
data class Bot(
    val id: String,
    val name: String,
    /** Short role/identity line, e.g. "代码审查搭档". */
    val role: String = "",
    val avatar: BotAvatar = BotAvatar(),
    val tagline: String? = null,
    val agent: AgentKind,
    val modelSelection: ModelSelection? = null,
    /** Independent behavior instructions injected into every Bot turn. */
    val systemPrompt: String = "",
    val workingDirectory: String,
    val memoryEnabled: Boolean = true,
    val pinned: Boolean = false,
    val sortOrder: Int = 0,
    val lastConversationId: ConversationId? = null,
    val lastRuntimeId: String? = null,
    val lastConversationTitle: String? = null,
    val archived: Boolean = false,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

/** Preset icon/color keep avatars lightweight; custom images are copied to app-private storage. */
data class BotAvatar(
    val iconId: String = "code",
    val colorId: String = "blue",
    val customImageRelativePath: String? = null,
)

/** Null fields mean "follow the account/session default" or "let the user choose at chat start". */
data class ModelSelection(
    val accountId: String? = null,
    val providerId: String? = null,
    val modelId: String? = null,
    val reasoningEffortId: String? = null,
    val fastMode: Boolean? = null,
    val agentId: String? = null,
)

data class BotConversationMeta(
    val botId: String,
    val conversationId: ConversationId,
    val title: String,
    val runtimeId: String = "",
    val workspacePath: String = "",
    val lastMessagePreview: String? = null,
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

/** Persistent long-term memory for one Bot plus its append-only revision history. */
data class BotMemory(
    val botId: String,
    val content: String = "",
    val updatedAtMillis: Long = 0L,
    val revisions: List<BotMemoryRevision> = emptyList(),
)

enum class BotMemorySource {
    USER,
    AGENT_TIDY,
    CREATED,
    RESTORED,
}

data class BotMemoryRevision(
    val id: String,
    val botId: String,
    val content: String,
    val source: BotMemorySource,
    val createdAtMillis: Long,
    val parentId: String? = null,
)

/**
 * Bot schedules are unified with the app's Schedule engine: a concrete schedule entry points at
 * [botId] so the executor resolves the Bot's current agent/model/workspace at run time.
 */
data class BotSchedule(
    val id: String,
    val botId: String,
    val prompt: String,
    val cron: String? = null,
    val oneTimeAtMillis: Long? = null,
    val enabled: Boolean = true,
) {
    init {
        require(cron != null || oneTimeAtMillis != null) { "A schedule needs cron or a one-time timestamp" }
    }
}
