package com.yugahashimoto.andcode.feature.chat

import com.yugahashimoto.andcode.core.api.QuestionPrompt

/** Pure chat composition helpers kept by the domain after the legacy chat cards were removed. */

internal fun asyncReply(
    prompts: List<QuestionPrompt>,
    answers: List<String>,
): String =
    prompts.indices.joinToString("\n\n") { index ->
        prompts[index].question.prependIndent("> ") + "\n" + answers[index].trim()
    }

internal fun showsChatWelcome(state: ChatUiState): Boolean =
    !state.isReadOnly &&
        state.messages.isEmpty() &&
        !state.isRunning &&
        !state.isThinking &&
        state.error == null &&
        state.permissions.isEmpty() &&
        state.pendingQuestions.isEmpty()

internal fun withStarter(
    current: String,
    starter: String,
): String = if (current.isBlank()) starter else current.trimEnd() + "\n\n" + starter
