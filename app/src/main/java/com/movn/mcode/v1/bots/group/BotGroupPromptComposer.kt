package com.movn.mcode.v1.bots.group

import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotGroupMessage
import com.movn.mcode.core.model.BotGroupMessageRole
import com.movn.mcode.core.model.BotGroupMessageStatus
import com.movn.mcode.core.model.BotGroupTurnRole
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
 *
 * The coordinator ("总管") receives the user's task, may dispatch workers with @mentions, then
 * reviews their reports and decides whether to run another round or deliver the final answer.
 */
object BotGroupPromptComposer {
    const val MAX_GROUP_CONTEXT_CHARS = BotPromptBuilder.MAX_ADDITIONAL_NOTE_CHARS
    const val MAX_TRANSCRIPT_LINE_CHARS = 420
    const val MAX_TRIGGER_TEXT_CHARS = 6_000
    const val MAX_WORKER_REPORTS_CHARS = 6_000
    private const val MAX_ORIGINAL_TASK_CHARS = 12_000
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
        turnRole: BotGroupTurnRole = BotGroupTurnRole.DIRECT,
        coordinatorBotId: String? = null,
        workerReportsText: String? = null,
    ): String {
        val groupContext =
            buildGroupContext(
                groupName = groupName,
                messages = messages,
                memberNames = memberNames,
                excludeMessageId = excludeMessageId,
            )
        val rosterLine = memberRosterLine(bot.id, memberNames, coordinatorBotId)
        val task = buildString {
            when (turnRole) {
                BotGroupTurnRole.COORDINATOR_PLAN,
                BotGroupTurnRole.COORDINATOR_REVIEW -> {
                    append("You are ").append(bot.name).append(" in the MCode Bot group chat \"")
                    append(groupName).append("\".\n")
                    if (rosterLine.isNotEmpty()) append(rosterLine)
                    append(
                        "You are the coordinator (总管) of this group. The user gives each task to you " +
                            "first; you decide how to split it among the worker Bots, check their reports, " +
                            "and deliver the final answer to the user.\n",
                    )
                    append("Dispatch rules:\n")
                    append(
                        "- To assign work, mention every needed worker by their exact @Name in your reply " +
                            "and put their concrete task next to the mention (for example " +
                            "\"@Worker: implement X and report what changed\"). You may dispatch several " +
                            "workers in one reply.\n",
                    )
                    append("- Do not mention yourself. Only mentions outside code blocks, block quotes and quoted text count as dispatches.\n")
                    append(
                        "- Mentioned workers receive the shared transcript and your message, complete only " +
                            "their own assignment, and report back to you automatically. Workers do not talk " +
                            "to each other.\n",
                    )
                    append(
                        "- When their reports come back, you get a review turn. If work is incomplete, wrong " +
                            "or needs another pass, mention the specific workers again with concrete " +
                            "follow-up instructions; that starts another round.\n",
                    )
                    append(
                        "- When the task is complete (or no worker is needed), write the final answer for " +
                            "the user and do not include any @member mention. That ends the task and your " +
                            "final answer is what the user receives.\n",
                    )
                    append("- You decide how many rounds are needed; stop as soon as the task is genuinely complete and never request an extra round just because you can.\n")
                    append("- You may also do part of the work yourself with your own tools before dispatching or finishing.\n")
                    append("- The shared group transcript is context only; never copy it into your long-term memory.\n\n")
                    if (turnRole == BotGroupTurnRole.COORDINATOR_PLAN) {
                        append("User task:\n")
                        append(truncate(boundedMultiline(taskText, MAX_ORIGINAL_TASK_CHARS), MAX_ORIGINAL_TASK_CHARS))
                    } else {
                        val original = originalUserText.takeIf { it.isNotBlank() } ?: taskText
                        append("Original user task:\n")
                        append(truncate(boundedMultiline(original, MAX_ORIGINAL_TASK_CHARS), MAX_ORIGINAL_TASK_CHARS))
                        append("\n\nWorker reports for round ").append(round.coerceAtLeast(1)).append(":\n")
                        val reports = workerReportsText?.takeIf { it.isNotBlank() }
                        if (reports != null) {
                            append(truncate(boundedMultiline(reports, MAX_WORKER_REPORTS_CHARS), MAX_WORKER_REPORTS_CHARS))
                        } else {
                            append("(No separate report block was available; rely on the shared transcript above.)")
                        }
                        append(
                            "\n\nReview the worker reports now: either dispatch concrete follow-up @mention(s) " +
                                "for another round if more work is needed, or deliver the final answer to the " +
                                "user without mentioning any member.",
                        )
                    }
                }
                BotGroupTurnRole.WORKER -> {
                    append("You are ").append(bot.name).append(", a worker Bot in the MCode Bot group chat \"")
                    append(groupName).append("\".\n")
                    if (rosterLine.isNotEmpty()) append(rosterLine)
                    val coordinatorName =
                        triggerBotName?.takeIf { it.isNotBlank() }
                            ?: coordinatorBotId?.let { memberNames[it]?.takeIf { name -> name.isNotBlank() } }
                            ?: "the coordinator"
                    append("The coordinator ").append(coordinatorName).append(
                        " assigned you work as part of a multi-round task. Complete only the assignment " +
                            "addressed to you, using your own role, tools and long-term memory. Your reply is a " +
                            "work report for the coordinator, not the final answer to the user.\n",
                    )
                    append("- Report concrete results: what you did, what changed, verification results, blockers, and whether your assigned work is complete.\n")
                    append("- Do not @mention any group member; the coordinator decides whether another round is needed.\n")
                    append("- The shared group transcript is context only; never copy it into your long-term memory.\n\n")
                    val original = originalUserText.takeIf { it.isNotBlank() } ?: taskText
                    append("Original user task:\n")
                    append(truncate(boundedMultiline(original, MAX_ORIGINAL_TASK_CHARS), MAX_ORIGINAL_TASK_CHARS))
                    append("\n\nCoordinator's dispatch message (round ").append(round.coerceAtLeast(1)).append("):\n")
                    val dispatch = triggerText?.takeIf { it.isNotBlank() } ?: taskText
                    append(truncate(boundedMultiline(dispatch, MAX_TRIGGER_TEXT_CHARS), MAX_TRIGGER_TEXT_CHARS))
                }
                BotGroupTurnRole.DIRECT -> {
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
                        append("Respond to the user's message directly as yourself using your own role, tools and long-term memory. ")
                        append("Only the group's coordinator runs multi-Bot follow-up rounds; do not wait for or mention other members. ")
                        append("The shared group transcript is context only; do not copy it into your long-term memory.\n\n")
                        append("User message to answer:\n")
                        append(truncate(boundedMultiline(taskText, BotPromptBuilder.MAX_TASK_CHARS), BotPromptBuilder.MAX_TASK_CHARS))
                    }
                }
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
        coordinatorBotId: String?,
    ): String {
        val entries =
            memberNames.entries.mapNotNull { (botId, rawName) ->
                val name = oneLine(rawName, MAX_MEMBER_NAME_CHARS).takeIf { it.isNotEmpty() && it != botId }
                    ?: return@mapNotNull null
                botId to name
            }.distinctBy { it.first }
        if (entries.isEmpty()) return ""
        val names =
            entries.map { (botId, name) ->
                val roleSuffix =
                    when {
                        botId == selfBotId && botId == coordinatorBotId -> " (you, coordinator)"
                        botId == selfBotId -> " (you)"
                        botId == coordinatorBotId -> " (coordinator)"
                        else -> ""
                    }
                "@$name$roleSuffix"
            }
        val example = entries.firstOrNull { it.first != selfBotId }?.let { "@${it.second}" }
        return buildString {
            append("Group members (exact @names): ").append(names.joinToString("、")).append(".\n")
            append("To mention a member, write @ followed by their exact name from this list")
            if (example != null) append(" (for example ").append(example).append(")")
            append("; never use IDs, invent, translate or abbreviate a member name. Use a mention only when that member should take a turn.\n")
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
                val roleTag =
                    when (message.turnRole) {
                        BotGroupTurnRole.COORDINATOR_PLAN,
                        BotGroupTurnRole.COORDINATOR_REVIEW -> " (coordinator)"
                        BotGroupTurnRole.WORKER -> " (worker)"
                        BotGroupTurnRole.DIRECT -> ""
                    }
                val suffix =
                    when (message.status) {
                        BotGroupMessageStatus.FAILED -> " (failed)"
                        BotGroupMessageStatus.CANCELLED -> " (cancelled)"
                        BotGroupMessageStatus.PENDING_APPROVAL -> " (waiting approval)"
                        else -> ""
                    }
                "[Bot $name$roleTag ($agent · $model)]$suffix: $clipped"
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
