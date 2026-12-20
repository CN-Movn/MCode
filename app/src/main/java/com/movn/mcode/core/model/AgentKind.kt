package com.movn.mcode.core.model

/**
 * Coding agents MCode v1.0 manages as first-class local runtimes.
 *
 * Keep this list limited to agents with a real, tested adapter. Adding an entry here is a product
 * commitment, not a menu placeholder.
 */
enum class AgentKind(
    val id: String,
    val displayName: String,
) {
    OPENCODE("opencode", "OpenCode"),
    CODEX("codex", "Codex"),
    ANTIGRAVITY("antigravity", "Antigravity"),
    ;

    companion object {
        fun fromId(id: String?): AgentKind? = entries.firstOrNull { it.id == id }
    }
}
