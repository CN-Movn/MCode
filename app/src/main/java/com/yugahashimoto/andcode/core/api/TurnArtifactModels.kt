package com.yugahashimoto.andcode.core.api

import kotlinx.serialization.Serializable

/** How a file was touched by a file-writing tool call in a turn. */
@Serializable
enum class FileChangeKind {
    CREATED,
    MODIFIED,
    DELETED,
}

/** One aggregated file change belonging to an assistant turn. */
@Serializable
data class TurnFileChange(
    /** Normalized guest/workspace path (absolute when the runtime supplies one). */
    val path: String,
    /** Workspace-relative (or best available) path for display. */
    val displayPath: String,
    val kind: FileChangeKind,
    val additions: Int = 0,
    val deletions: Int = 0,
    /**
     * Unified-diff text captured from the tool call that made this change, when the runtime
     * returned one (or a new-file diff that can be synthesized from the written content).
     * Lets the turn diff dialog render immediately and survive after the workspace changes.
     */
    val patch: String? = null,
)

/** One file explicitly delivered to the user with the `present` tool. */
@Serializable
data class DeliveredFile(
    /** Normalized path in the runtime's filesystem. */
    val path: String,
    /** Path for display (usually relative to the session workspace). */
    val displayPath: String,
    val name: String,
    val description: String? = null,
    /** Host-owned immutable snapshot id; always non-blank for a completed delivery. */
    val snapshotId: String,
    /** Lowercase hex SHA-256 of the snapshot bytes. */
    val sha256: String,
    val sizeBytes: Long,
    val mime: String? = null,
)
