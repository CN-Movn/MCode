package com.yugahashimoto.andcode.runtime.local

import com.yugahashimoto.andcode.core.api.OpenCodeFileChange
import com.yugahashimoto.andcode.core.api.OpenCodeVcsInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads the workspace's git state through the sandbox's own `git` for agents whose protocol has no
 * VCS endpoints. [runInWorkspace] returns null when the command fails (including a folder that is
 * not a git repository), and [countLines] counts an untracked file's lines when host file access is
 * available.
 */
internal class WorkspaceGitFallback(
    private val runInWorkspace: suspend (directory: String, script: String) -> String?,
    private val countLines: (directory: String, path: String) -> Int? = { _, _ -> null },
) {
    suspend fun vcsInfo(directory: String): OpenCodeVcsInfo =
        withContext(Dispatchers.IO) {
            val output =
                runInWorkspace(directory, WorkspaceGit.INFO_SCRIPT)
                    ?: error("$directory is not a git repository")
            WorkspaceGit.parseInfo(output)
        }

    suspend fun vcsStatus(directory: String): List<OpenCodeFileChange> =
        withContext(Dispatchers.IO) {
            val status = runInWorkspace(directory, WorkspaceGit.STATUS_SCRIPT).orEmpty()
            // Counts come from a second command because `git status` does not carry them; a
            // repository with no commits has nothing to diff against, hence the empty fallback.
            val counts = WorkspaceGit.parseNumstat(runInWorkspace(directory, WorkspaceGit.NUMSTAT_SCRIPT).orEmpty())
            WorkspaceGit.parseStatus(status, counts).map { change ->
                // An untracked file has nothing to diff against, so git reports no counts for it.
                // Its own length is the addition, which is what OpenCode's server reports too.
                if (change.status != "added" || change.added > 0) return@map change
                val lines = change.path?.let { countLines(directory, it) } ?: return@map change
                change.copy(added = lines, additions = lines.toDouble())
            }
        }

    suspend fun vcsDiff(
        directory: String,
        context: Int?,
    ): List<OpenCodeFileChange> =
        withContext(Dispatchers.IO) {
            WorkspaceGit.parseDiff(runInWorkspace(directory, WorkspaceGit.diffScript(context)).orEmpty())
        }

    suspend fun fileStatus(directory: String): List<OpenCodeFileChange> = vcsStatus(directory)

    /**
     * The unified diff, with three context lines, of [directory] when the caller named it, else the
     * folder [sessionDirectory] resolves for the session, else [fallbackDirectory].
     */
    suspend fun sessionDiff(
        directory: String?,
        sessionDirectory: suspend () -> String?,
        fallbackDirectory: String,
    ): List<OpenCodeFileChange> {
        val dir = directory ?: sessionDirectory() ?: fallbackDirectory
        return vcsDiff(dir, context = 3)
    }
}
