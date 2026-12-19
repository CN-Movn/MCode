package com.yugahashimoto.andcode.runtime.local

/** Shared shape of an update result; each agent keeps its own sealed hierarchy for the UI. */
sealed interface AgentUpdateResult {
    /** The version now installed, whether or not this attempt changed it. */
    val version: String
}

/** What a Codex update attempt did to the installed release. */
sealed interface CodexUpdateResult : AgentUpdateResult {
    data class Updated(val fromVersion: String, override val version: String) : CodexUpdateResult

    data class AlreadyLatest(override val version: String) : CodexUpdateResult
}

/** What an Antigravity update attempt did to the installed release. */
sealed interface AntigravityUpdateResult : AgentUpdateResult {
    data class Updated(val fromVersion: String, override val version: String) : AntigravityUpdateResult

    data class AlreadyLatest(override val version: String) : AntigravityUpdateResult
}

/** Classifies an update by what it did to the installed version. */
private fun <T : AgentUpdateResult> classifyUpdate(
    before: String?,
    after: String,
    updated: (String, String) -> T,
    latest: (String) -> T,
): T =
    if (before.isNullOrBlank() || before == after) {
        latest(after)
    } else {
        updated(before, after)
    }

/** Classifies a Codex update by what it did to the installed version. */
internal fun codexUpdateResult(
    before: String?,
    after: String,
): CodexUpdateResult = classifyUpdate(before, after, CodexUpdateResult::Updated, CodexUpdateResult::AlreadyLatest)

/** Classifies an Antigravity update by what it did to the installed version. */
internal fun antigravityUpdateResult(
    before: String?,
    after: String,
): AntigravityUpdateResult =
    classifyUpdate(before, after, AntigravityUpdateResult::Updated, AntigravityUpdateResult::AlreadyLatest)
