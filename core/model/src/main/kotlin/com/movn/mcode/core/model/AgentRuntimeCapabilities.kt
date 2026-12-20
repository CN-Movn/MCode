package com.movn.mcode.core.model

/** Capability availability is explicit so the UI can show truthful affordances instead of guessing. */
enum class CapabilitySupport {
    SUPPORTED,
    UNSUPPORTED,
    UNKNOWN,
}

data class AgentRuntimeCapabilities(
    val agent: AgentKind,
    val structuredChat: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val permissions: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val questions: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val toolEvents: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val steering: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val queueing: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val attachments: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val fork: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val editingMessages: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val diff: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val worktrees: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val accountSwitching: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val usageReporting: CapabilitySupport = CapabilitySupport.UNKNOWN,
) {
    fun supports(feature: Capability): Boolean = supportOf(feature) == CapabilitySupport.SUPPORTED

    fun supportOf(feature: Capability): CapabilitySupport =
        when (feature) {
            Capability.STRUCTURED_CHAT -> structuredChat
            Capability.PERMISSIONS -> permissions
            Capability.QUESTIONS -> questions
            Capability.TOOL_EVENTS -> toolEvents
            Capability.STEERING -> steering
            Capability.QUEUEING -> queueing
            Capability.ATTACHMENTS -> attachments
            Capability.FORK -> fork
            Capability.EDIT_MESSAGES -> editingMessages
            Capability.DIFF -> diff
            Capability.WORKTREES -> worktrees
            Capability.ACCOUNT_SWITCHING -> accountSwitching
            Capability.USAGE_REPORTING -> usageReporting
        }
}

enum class Capability {
    STRUCTURED_CHAT,
    PERMISSIONS,
    QUESTIONS,
    TOOL_EVENTS,
    STEERING,
    QUEUEING,
    ATTACHMENTS,
    FORK,
    EDIT_MESSAGES,
    DIFF,
    WORKTREES,
    ACCOUNT_SWITCHING,
    USAGE_REPORTING,
}
