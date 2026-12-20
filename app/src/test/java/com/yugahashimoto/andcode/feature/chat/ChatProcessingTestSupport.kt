package com.yugahashimoto.andcode.feature.chat

private const val SHOW_QUIET_AFTER_MS = 30_000L

internal fun ChatUiState.hasIndependentRunClock(): Boolean = inlineSubagentCallId == null

internal fun ChatUiState.processingStartTime(): Long? = processingStartedAt ?: processingStartTime(messages)

internal fun processingStartTime(messages: List<ChatMessage>): Long? {
    val prompt = messages.indexOfLast { it.isUser && !it.steered && !it.queuedOffline && !isCarriedMessageId(it.id) }
    if (prompt < 0) return null
    val reply = messages.indexOfLast { !it.isUser }
    if (reply > prompt && messages[reply].completedAt != null) {
        val liveTool =
            messages[reply].parts.any {
                it is ChatPart.Tool && (it.status == ToolStatus.PENDING || it.status == ToolStatus.RUNNING)
            }
        if (!liveTool) return null
    }
    return messages[prompt].timestamp.takeIf { it > 0L }
}

internal fun processingQuietSeconds(quietMs: Long?): Long? = quietMs?.takeIf { it >= SHOW_QUIET_AFTER_MS }?.div(1_000L)
