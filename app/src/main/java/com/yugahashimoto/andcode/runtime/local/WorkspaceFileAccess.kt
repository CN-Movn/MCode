package com.yugahashimoto.andcode.runtime.local

import com.yugahashimoto.andcode.core.api.OpenCodeFileContent
import com.yugahashimoto.andcode.core.api.OpenCodeFileNode
import com.yugahashimoto.andcode.core.api.OpenCodeSearchMatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Runs workspace file operations through optionally wired host access on the IO dispatcher.
 *
 * Every operation returns null (or false for the Unit-returning ones) when [files] is null, so
 * callers keep their own fallback: OpenCode's unsupported defaults or the backend they wrap.
 */
internal class WorkspaceFileAccess(private val files: ClaudeWorkspaceFiles?) {
    private suspend fun <T> withFiles(block: (ClaudeWorkspaceFiles) -> T): T? =
        files?.let { hostFiles -> withContext(Dispatchers.IO) { block(hostFiles) } }

    suspend fun listFiles(
        directory: String,
        path: String,
    ): List<OpenCodeFileNode>? = withFiles { it.list(directory, path) }

    suspend fun readFile(
        directory: String,
        path: String,
    ): OpenCodeFileContent? = withFiles { it.read(directory, path) }

    suspend fun readFileForEditing(
        directory: String,
        path: String,
    ): String? = withFiles { it.readForEditing(directory, path) }

    suspend fun writeFile(
        directory: String,
        path: String,
        content: String,
        expectedContent: String?,
    ): Boolean =
        withFiles {
            it.write(directory, path, content, expectedContent)
            true
        } ?: false

    suspend fun localFile(
        directory: String,
        path: String,
    ): File? = withFiles { it.localFile(directory, path) }

    suspend fun deleteFile(
        directory: String,
        path: String,
    ): Boolean =
        withFiles {
            it.delete(directory, path)
            true
        } ?: false

    suspend fun searchText(
        directory: String,
        pattern: String,
    ): List<OpenCodeSearchMatch>? = withFiles { it.search(directory, pattern) }

    suspend fun findFiles(
        directory: String,
        query: String,
        includeDirectories: Boolean?,
        limit: Int?,
    ): List<String>? = withFiles { it.find(directory, query, includeDirectories, limit) }
}
