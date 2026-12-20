package com.yugahashimoto.andcode.feature.schedule

import com.movn.mcode.core.model.Bot
import com.yugahashimoto.andcode.data.schedule.Schedule

/** A runtime target's resolved agent/state, decoupled from Android runtime objects for tests. */
internal data class ScheduleRuntimeCandidate(
    val id: String,
    val agentId: String?,
    val connected: Boolean,
    val unavailable: Boolean,
)

/**
 * Resolves the runtime for a Bot-backed schedule.
 *
 * A Bot schedule follows the Bot's current agent. The runtimeId saved on the schedule is only a
 * preference among targets for that agent; if the Bot's agent has no usable runtime we return null
 * instead of silently falling back to the stale runtimeId (which may belong to a different agent).
 */
internal fun resolveBotScheduleRuntimeId(
    botAgentId: String,
    preferredRuntimeId: String?,
    candidates: List<ScheduleRuntimeCandidate>,
): String? {
    val usable = candidates.filter { it.id.isNotBlank() && it.agentId == botAgentId && !it.unavailable }
    if (usable.isEmpty()) return null
    val preferred = preferredRuntimeId?.trim()?.takeIf(String::isNotEmpty)
    return usable.firstOrNull { it.id == preferred && it.connected }?.id
        ?: usable.firstOrNull { it.connected }?.id
        ?: usable.firstOrNull { it.id == preferred }?.id
        ?: usable.first().id
}

internal data class BotSchedulePromptSelection(
    val providerId: String?,
    val modelId: String?,
    val agentId: String?,
    val variant: String?,
)

/**
 * Freezes the prompt routing for one scheduled run.
 *
 * For a Bot schedule the Bot's current model selection is authoritative; the provider/model/agent
 * copied onto the schedule when it was created are a legacy snapshot and must not override a Bot
 * that was later switched back to "follow default" or another model.
 */
internal fun botSchedulePromptSelection(
    bot: Bot?,
    schedule: Schedule,
): BotSchedulePromptSelection =
    if (bot != null) {
        val selection = bot.modelSelection
        BotSchedulePromptSelection(
            providerId = selection?.providerId,
            modelId = selection?.modelId,
            agentId = selection?.agentId,
            variant = selection?.reasoningEffortId,
        )
    } else {
        BotSchedulePromptSelection(
            providerId = schedule.providerId,
            modelId = schedule.modelId,
            agentId = schedule.agentId,
            variant = null,
        )
    }

/** The working directory is resolved from the Bot's live config, falling back to the schedule. */
internal fun botScheduleWorkspace(
    bot: Bot?,
    schedule: Schedule,
): String? =
    bot?.workingDirectory?.trim()?.takeIf(String::isNotEmpty)
        ?: schedule.workspacePath.trim().takeIf(String::isNotEmpty)

/** Human-readable title that keeps the Bot's name visible in sessions and notifications. */
internal fun botScheduleNotificationTitle(
    botName: String?,
    scheduleName: String?,
): String {
    val bot = botName?.trim().orEmpty()
    val schedule = scheduleName?.trim().orEmpty()
    return when {
        bot.isNotEmpty() && schedule.isNotEmpty() -> "$bot · $schedule"
        bot.isNotEmpty() -> bot
        schedule.isNotEmpty() -> schedule
        else -> ""
    }
}

internal fun botScheduleForegroundText(
    title: String,
    status: String,
): String =
    listOf(title.trim(), status.trim())
        .filter(String::isNotEmpty)
        .joinToString(" · ")
