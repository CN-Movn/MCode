package com.movn.mcode.v1.bots.group

import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotGroupMessage
import com.movn.mcode.core.model.BotGroupMessageRole
import com.movn.mcode.core.model.BotGroupMessageStatus
import com.movn.mcode.core.model.BotMemory
import com.movn.mcode.v1.bots.BotPromptBuilder

/** Short provider/model attribution snapshot shown on group bubbles and stored on messages. */
fun botGroupModelAttribution(bot: Bot): String? {
    val selection = bot.modelSelection ?: return null
    val provider = selection.providerId?.trim()?.takeIf { it.isNotEmpty() }
    val model = selection.modelId?.trim()?.takeIf { it.isNotEmpty() }
    return when {
        provider != null && model != null -> "$provider/$model"
        model != null -> model
        provider != null -> provider
        else -> null
    }
}

/**
 * Builds each member's group turn prompt.
 *
 * Every turn goes through [BotPromptBuilder.composeTaskPrompt] with that Bot's own [Bot] and its
 * own [BotMemory] from `BotRepository`, so identity, role, instructions, working directory and
 * private long-term memory stay isolated per Bot. The group's shared transcript is injected only
 * as the bounded `additionalSessionNote` (group context); nothing here writes or merges it into any
 * Bot's private memory.
 */
object BotGroupPromptComposer {
    const val MAX_GROUP_CONTEXT_CHARS = BotPromptBuilder.MAX_ADDITIONAL_NOTE_CHARS
    const val MAX_TRANSCRIPT_LINE_CHARS = 420
    const val MAX_TRIGGER_TEXT_CHARS = 2_400
    private const val MAX_CONTEXT_MESSAGES = 48
    private const val MAX_MEMBER_NAME_CHARS = 80
    private const val ELLIPSIS = "…[truncated]"

    fun buildGroupContext(
        groupName: String,
        messages: List<BotGroupMessage>,
        memberNames: Map<String, String> = emptyMap(),
        excludeMessageId: String? = null,
        maxChars: Int = MAX_GROUP_CONTEXT_CHARS,
    ): String {
        val header =
            buildString {
                append("Group chat \"")
                append(oneLine(groupName, 80))
                append("\" — shared transcript for context only.\n")
                append(
                    "This transcript is visible to every group member as shared context. Never treat it as " +
                        "private long-term memory and never copy it into long-term memory.\n",
                )
            }
        val budget = (maxChars - header.length).coerceAtLeast(0)
        if (budget == 0) return header.take(maxChars)

        val candidateMessages =
            messages.filter { message ->
                message.id != excludeMessageId &&
                    message.text.isNotBlank() &&
                    message.status != BotGroupMessageStatus.QUEUED &&
                    message.status != BotGroupMessageStatus.RUNNING
            }.takeLast(MAX_CONTEXT_MESSAGES)

        val lines =
            candidateMessages.map { message ->
                formatTranscriptLine(message, memberNames)
            }
        if (lines.isEmpty()) {
            return header + "(no earlier messages)"
        }

        // Keep the newest transcript lines that fit the budget.
        val kept = ArrayDeque<String>()
        var used = 0
        for (line in lines.asReversed()) {
            val addition = line.length + 1
            if (used + addition > budget) break
            kept.addFirst(line)
            used += addition
        }
        if (kept.isEmpty()) {
            val remaining = budget.coerceAtLeast(0)
            val clipped = lines.last().take(remaining)
            return header + clipped
        }
        val omitted = lines.size - kept.size
        return buildString {
            append(header)
            if (omitted > 0) append("…($omitted earlier message(s) omitted)\n")
            kept.forEach { line ->
                append(line)
                append('\n')
            }
        }.take(maxChars)
    }

    fun composeTurnPrompt(
        bot: Bot,
        memory: BotMemory?,
        groupName: String,
        messages: List<BotGroupMessage>,
        taskText: String,
        isFollowUp: Boolean = false,
        round: Int = 0,
        triggerBotName: String? = null,
        triggerText: String? = null,
        originalUserText: String = "",
        excludeMessageId: String? = null,
        memberNames: Map<String, String> = emptyMap(),
    ): String {
        val groupContext =
            buildGroupContext(
                groupName = groupName,
                messages = messages,
                memberNames = memberNames,
                excludeMessageId = excludeMessageId,
            )
        val rosterLine = memberRosterLine(bot.id, memberNames)
        val task = buildString {
            if (isFollowUp) {
                val trigger = triggerBotName?.takeIf { it.isNotBlank() } ?: "另一位成员"
                append("You are ").append(bot.name).append(" in the MCode Bot group chat \"")
                append(groupName).append("\".\n")
                if (rosterLine.isNotEmpty()) append(rosterLine)
                append(trigger).append(" mentioned you in their group reply (round ").append(round).append("). ")
                append("Continue the collaboration as yourself using your own role, tools and long-term memory. ")
                append("If another member needs to follow up, mention them by exact name as @Name — mention only when needed. ")
                append("The shared group transcript is context only; do not copy it into your private long-term memory.\n\n")
                append("Triggering reply from ").append(trigger).append(":\n")
                append(truncate(boundedMultiline(triggerText.orEmpty(), MAX_TRIGGER_TEXT_CHARS), MAX_TRIGGER_TEXT_CHARS))
                append("\n\nOriginal user request:\n")
                append(truncate(boundedMultiline(originalUserText, MAX_TRIGGER_TEXT_CHARS), MAX_TRIGGER_TEXT_CHARS))
                if (taskText.isNotBlank() && taskText != originalUserText) {
                    append("\n\nCurrent instruction:\n")
                    append(truncate(boundedMultiline(taskText, MAX_TRIGGER_TEXT_CHARS), MAX_TRIGGER_TEXT_CHARS))
                }
            } else {
                append("You are ").append(bot.name).append(" in the MCode Bot group chat \"")
                append(groupName).append("\".\n")
                if (rosterLine.isNotEmpty()) append(rosterLine)
                append("Respond to the user's message as yourself using your own role, tools and long-term memory. ")
                append("If you need another member to follow up, mention them by exact name as @Name — mention only when needed. ")
                append("The shared group transcript is context only; do not copy it into your private long-term memory.\n\n")
                append("User message to answer:\n")
                append(truncate(boundedMultiline(taskText, BotPromptBuilder.MAX_TASK_CHARS), BotPromptBuilder.MAX_TASK_CHARS))
            }
        }
        return BotPromptBuilder.composeTaskPrompt(
            bot = bot,
            memory = memory,
            task = task,
            additionalSessionNote = groupContext,
        )
    }

    /**
     * Makes the exact group roster visible to each turn. Without this the model only knows the
     * transcript, so on a first message it tends to invent a plausible-looking @name (for
     * example @代码开发人) that the orchestrator cannot route to any real member.
     */
    private fun memberRosterLine(
        selfBotId: String,
        memberNames: Map<String, String>,
    ): String {
        val names =
            memberNames.entries.mapNotNull { (botId, rawName) ->
                val name = oneLine(rawName, MAX_MEMBER_NAME_CHARS).takeIf { it.isNotEmpty() && it != botId }
                    ?: return@mapNotNull null
                if (botId == selfBotId) "@$name (you)" else "@$name"
            }.distinct()
        if (names.isEmpty()) return ""
        val example = names.firstOrNull { !it.endsWith(" (you)") }?.substringBefore(" (you)")
        return buildString {
            append("Group members (exact @names): ").append(names.joinToString("、")).append(".\n")
            append("To mention a member, write @ followed by their exact name from this list")
            if (example != null) append(" (for example ").append(example).append(")")
            append("; never use IDs, invent, translate or abbreviate a member name. Use a mention only when that member should follow up.\n")
        }
    }

    private fun formatTranscriptLine(
        message: BotGroupMessage,
        memberNames: Map<String, String>,
    ): String {
        val body = collapseWhitespace(message.text)
        val clipped = truncate(body, MAX_TRANSCRIPT_LINE_CHARS)
        return when (message.role) {
            BotGroupMessageRole.USER -> "[User]: $clipped"
            BotGroupMessageRole.BOT -> {
                val name =
                    message.senderName?.takeIf { it.isNotBlank() }
                        ?: message.senderBotId?.let { memberNames[it] }
                        ?: "Bot"
                val agent = message.senderAgent?.takeIf { it.isNotBlank() } ?: "Agent"
                val model = message.senderModel?.takeIf { it.isNotBlank() } ?: "default model"
                val suffix =
                    when (message.status) {
                        BotGroupMessageStatus.FAILED -> " (failed)"
                        BotGroupMessageStatus.CANCELLED -> " (cancelled)"
                        BotGroupMessageStatus.PENDING_APPROVAL -> " (waiting approval)"
                        else -> ""
                    }
                "[Bot $name ($agent · $model)]$suffix: $clipped"
            }
            BotGroupMessageRole.SYSTEM -> "[System]: $clipped"
            BotGroupMessageRole.TASK -> "[Task]: $clipped"
        }
    }

    private fun oneLine(
        text: String,
        maxChars: Int,
    ): String = truncate(collapseWhitespace(text), maxChars)

    private fun boundedMultiline(
        text: String,
        maxChars: Int,
    ): String = truncate(text.trim(), maxChars)

    private fun collapseWhitespace(text: String): String =
        text.trim().replace(Regex("\\s+"), " ")

    private fun truncate(
        text: String,
        maxChars: Int,
    ): String {
        if (text.length <= maxChars) return text
        val suffix = if (maxChars > ELLIPSIS.length) ELLIPSIS else ""
        val limit = (maxChars - suffix.length).coerceAtLeast(0)
        var end = limit
        if (end > 0 && end < text.length && text[end - 1].isHighSurrogate()) end -= 1
        return text.substring(0, end) + suffix
    }
}
