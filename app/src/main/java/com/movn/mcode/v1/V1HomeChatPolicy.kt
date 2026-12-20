package com.movn.mcode.v1

/**
 * Whether a fresh Home chat action should swap the Home overview for the live chat surface.
 * Sending a prompt enters the conversation immediately; a plain "new chat" action only resets
 * the Home overview to a fresh page instead of opening a second empty-chat screen.
 */
internal fun v1FreshHomeChatEntersChat(
    enterChat: Boolean,
    prompt: String?,
): Boolean = enterChat || !prompt.isNullOrBlank()
