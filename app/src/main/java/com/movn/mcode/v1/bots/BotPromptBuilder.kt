package com.movn.mcode.v1.bots

import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotMemory

/**
 * Builds the per-turn context block that gives a Bot its independent identity, instructions and
 * long-term memory across every runtime backend.
 *
 * The legacy runtime adapters do not offer a uniform per-session system-prompt API (OpenCode reads
 * a global instructions file, Codex/Antigravity use different launch configs). Injecting a scoped
 * context block at the start of each outgoing turn keeps Bots independent on every runtime and
 * makes memory edits take effect on the next turn without restarting the runtime.
 */
object BotPromptBuilder {
    const val CONTEXT_START = "<<<MCODE_BOT_CONTEXT"
    const val CONTEXT_END = "MCODE_BOT_CONTEXT>>>"

    fun buildContext(
        bot: Bot,
        memory: BotMemory?,
        additionalSessionNote: String? = null,
    ): String {
        val builder = StringBuilder()
        builder.append(CONTEXT_START)
        builder.append(" bot_id=\"")
        builder.append(bot.id.replace("\"", "'"))
        builder.append("\" bot_name=\"")
        builder.append(bot.name.replace("\"", "'"))
        builder.append("\">>>\n")
        builder.append("You are operating as the MCode Bot \"${bot.name}\".")
        if (bot.role.isNotBlank()) {
            builder.append(" Role: ${bot.role.trim()}.")
        }
        builder.append("\n")
        val tagline = bot.tagline
        if (!tagline.isNullOrBlank()) {
            builder.append("Bot description: ${tagline.trim()}\n")
        }
        if (bot.systemPrompt.isNotBlank()) {
            builder.append("Persistent bot instructions:\n")
            builder.append(bot.systemPrompt.trim())
            builder.append("\n")
        }
        if (additionalSessionNote?.isNotBlank() == true) {
            builder.append("Additional context for this task:\n")
            builder.append(additionalSessionNote.trim())
            builder.append("\n")
        }
        if (bot.memoryEnabled) {
            val memoryText = memory?.content?.trim().orEmpty()
            if (memoryText.isNotEmpty()) {
                builder.append("Long-term memory (persistent notes from earlier work; use when relevant):\n")
                builder.append(memoryText)
                builder.append("\n")
            }
        }
        builder.append("Working directory: ${bot.workingDirectory}\n")
        builder.append(
            "Stay in this bot role, act on the user's request using real tools, and do not claim actions you did not perform. " +
                "Reply in the user's language unless the instructions above say otherwise.\n",
        )
        builder.append(CONTEXT_END)
        return builder.toString()
    }

    /** Prepends the Bot context block to a user task for runtime execution. */
    fun composeTaskPrompt(
        bot: Bot,
        memory: BotMemory?,
        task: String,
        additionalSessionNote: String? = null,
    ): String {
        val context = buildContext(bot, memory, additionalSessionNote)
        val trimmedTask = task.trim()
        return "$context\n\nUser task:\n$trimmedTask"
    }

    /**
     * Removes a previously injected context block from text rendered in chat bubbles/history.
     * Returns the original text when no complete block is present.
     */
    fun stripContext(text: String): String {
        val start = text.indexOf(CONTEXT_START)
        if (start < 0) return text
        val endMarker = CONTEXT_END
        val end = text.indexOf(endMarker, start)
        if (end < 0) return text
        val after = text.substring(end + endMarker.length).trimStart('\r', '\n')
        val taskPrefix = "User task:"
        val stripped = if (after.startsWith(taskPrefix)) after.removePrefix(taskPrefix).trimStart('\r', '\n') else after
        return stripped.trim()
    }
}
