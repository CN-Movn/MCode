package com.movn.mcode.runtime.api

import kotlinx.coroutines.flow.Flow

data class WorktreeInfo(
    val id: String,
    val repoRoot: String,
    val path: String,
    val branch: String?,
    val isMain: Boolean = false,
    val isCurrent: Boolean = false,
    val isLocked: Boolean = false,
    val isPrunable: Boolean = false,
    val hasUncommittedChanges: Boolean? = null,
    val activeConversationCount: Int = 0,
)

data class CreateWorktreeRequest(
    val repoRoot: String,
    val name: String,
    val baseRef: String? = null,
    val createBranch: Boolean = true,
)

data class GitChange(
    val path: String,
    val originalPath: String? = null,
    val indexStatus: String,
    val worktreeStatus: String,
    val staged: Boolean = false,
    val additions: Int? = null,
    val deletions: Int? = null,
    val patch: String? = null,
)

data class GitRepositoryStatus(
    val repoRoot: String,
    val branch: String?,
    val detachedHead: Boolean = false,
    val upstream: String? = null,
    val ahead: Int? = null,
    val behind: Int? = null,
    val changes: List<GitChange> = emptyList(),
)

interface WorktreePort {
    suspend fun listWorktrees(repoRoot: String): RuntimeResult<List<WorktreeInfo>>

    fun observeWorktrees(repoRoot: String): Flow<List<WorktreeInfo>>? = null

    suspend fun createWorktree(request: CreateWorktreeRequest): RuntimeResult<WorktreeInfo>

    suspend fun removeWorktree(
        repoRoot: String,
        worktreePath: String,
        force: Boolean = false,
        deleteBranch: Boolean = false,
    ): RuntimeResult<Unit>

    suspend fun status(repoRoot: String): RuntimeResult<GitRepositoryStatus>
}

/** Bot jobs are executed through [AgentRuntimePort]; this port describes scheduling-facing execution. */
interface BotExecutionPort {
    suspend fun startBotTurn(
        botId: String,
        conversationId: String?,
        prompt: String,
        triggerId: String? = null,
    ): RuntimeResult<TurnHandle>
}
