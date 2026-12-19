package com.yugahashimoto.andcode.feature.chat

private const val HANDOFF_HEADER =
    "Below is a summary of a conversation handed over from another session. Continue from where it left off."

private const val HANDOFF_CONTEXT_OPEN = "[MCode handoff context"
private const val HANDOFF_CONTEXT_CLOSE = "[/MCode handoff context]"
private const val LEGACY_HANDOFF_CONTEXT_OPEN = "[AndCode handoff context"
private const val LEGACY_HANDOFF_CONTEXT_CLOSE = "[/AndCode handoff context]"

/** Prefix on local-only messages carried from before an agent switch. */
internal const val CARRIED_MESSAGE_ID_PREFIX = "handoff:"

internal fun carriedMessageId(id: String): String = if (id.startsWith(CARRIED_MESSAGE_ID_PREFIX)) id else "$CARRIED_MESSAGE_ID_PREFIX$id"

internal fun isCarriedMessageId(id: String): Boolean = id.startsWith(CARRIED_MESSAGE_ID_PREFIX)

fun buildHandoffPrompt(
    messages: List<ChatMessage>,
    maxChars: Int = 16000,
): String {
    val lines =
        messages.mapNotNull { message ->
            val text = message.text.trim()
            if (text.isEmpty()) return@mapNotNull null
            val role = if (message.isUser) "User" else "Assistant"
            "$role: $text"
        }
    if (lines.isEmpty()) return HANDOFF_HEADER

    val kept = ArrayDeque<String>()
    var length = HANDOFF_HEADER.length + 2
    for (line in lines.asReversed()) {
        val addedLength = line.length + 2
        if (kept.isNotEmpty() && length + addedLength > maxChars) break
        kept.addFirst(line)
        length += addedLength
    }

    return buildString {
        append(HANDOFF_HEADER)
        append("\n\n")
        append(kept.joinToString("\n\n"))
    }
}

/**
 * Wraps the prior transcript in a handoff block that can be prefixed to the user's next prompt when
 * a chat moves to another agent mid-session.
 *
 * The marker is stripped again before anything is drawn on screen, so the user keeps seeing the
 * same conversation instead of an internal prompt block.
 */
internal fun buildHandoffContext(
    messages: List<ChatMessage>,
    sourceLabel: String? = null,
    maxChars: Int = 16000,
): String {
    val label = escapeHandoffFrame(sourceLabel.orEmpty().replace(Regex("\\s+"), " ").trim().take(60))
    val opening = if (label.isEmpty()) "$HANDOFF_CONTEXT_OPEN]" else "$HANDOFF_CONTEXT_OPEN · $label]"
    val body = escapeHandoffFrame(buildHandoffPrompt(messages, maxChars))
    return buildString {
        append(opening)
        append('\n')
        append(body)
        append('\n')
        append("Treat the conversation above as prior context for this same chat and continue from where it left off.")
        append('\n')
        append(HANDOFF_CONTEXT_CLOSE)
    }
}

/** Keeps carried text from imitating the framing marker that [stripHandoffContext] looks for. */
private fun escapeHandoffFrame(text: String): String =
    text
        .replace(HANDOFF_CONTEXT_CLOSE, "[/MCode handoff_context]")
        .replace(HANDOFF_CONTEXT_OPEN, "[MCode handoff_context")
        .replace(LEGACY_HANDOFF_CONTEXT_CLOSE, "[/AndCode handoff_context]")
        .replace(LEGACY_HANDOFF_CONTEXT_OPEN, "[AndCode handoff_context")

internal fun appendHandoffContext(
    context: String,
    userText: String,
): String =
    if (userText.isBlank()) {
        context
    } else {
        "$context\n\n$userText"
    }

internal fun stripHandoffContext(text: String): String {
    val (open, close) =
        when {
            text.startsWith(HANDOFF_CONTEXT_OPEN) -> HANDOFF_CONTEXT_OPEN to HANDOFF_CONTEXT_CLOSE
            text.startsWith(LEGACY_HANDOFF_CONTEXT_OPEN) -> LEGACY_HANDOFF_CONTEXT_OPEN to LEGACY_HANDOFF_CONTEXT_CLOSE
            else -> return text
        }
    val end = text.indexOf(close)
    if (end < 0) return text
    return text.substring(end + close.length).trimStart('\n', '\r', ' ')
}

/**
 * Strips any leaked handoff frame prefix (including truncated titles like
 * `[MCode handoff context · Antigra...`) so session titles in the top bar and
 * drawer never display internal continuation markers.
 */
internal fun cleanSessionTitle(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.startsWith(HANDOFF_CONTEXT_OPEN) || trimmed.startsWith(LEGACY_HANDOFF_CONTEXT_OPEN)) {
        val stripped = stripHandoffContext(trimmed).trim()
        if (stripped.isNotEmpty() &&
            !stripped.startsWith(HANDOFF_CONTEXT_OPEN) &&
            !stripped.startsWith(LEGACY_HANDOFF_CONTEXT_OPEN)
        ) {
            return stripped
        }
        return ""
    }
    return trimmed
}
