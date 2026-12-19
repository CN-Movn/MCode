package com.yugahashimoto.andcode.runtime.local

import com.yugahashimoto.andcode.core.api.OpenCodeFileContent
import com.yugahashimoto.andcode.core.api.OpenCodeFileNode
import com.yugahashimoto.andcode.core.api.OpenCodeSearchMatch
import com.yugahashimoto.andcode.runtime.OpenCodeBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The Files view's share, save and delete (#605) for an agent whose workspace is a real folder on
 * this device. Claude Code, Codex and Antigravity all read that folder through [deviceFiles], so the
 * actions - and the workspace reads, search and edits over the same mount - are written once here
 * instead of in each target.
 */
interface DeviceWorkspaceFileActions : OpenCodeBackend {
    val deviceFiles: ClaudeWorkspaceFiles

    override suspend fun listFiles(
        directory: String,
        path: String,
    ): List<OpenCodeFileNode> = withContext(Dispatchers.IO) { deviceFiles.list(directory, path) }

    override suspend fun readFile(
        directory: String,
        path: String,
    ): OpenCodeFileContent = withContext(Dispatchers.IO) { deviceFiles.read(directory, path) }

    override suspend fun readFileForEditing(
        directory: String,
        path: String,
    ): String = withContext(Dispatchers.IO) { deviceFiles.readForEditing(directory, path) }

    override suspend fun writeFile(
        directory: String,
        path: String,
        content: String,
        expectedContent: String?,
    ) = withContext(Dispatchers.IO) { deviceFiles.write(directory, path, content, expectedContent) }

    override suspend fun findFiles(
        directory: String,
        query: String,
        includeDirectories: Boolean?,
        type: String?,
        limit: Int?,
    ): List<String> = withContext(Dispatchers.IO) { deviceFiles.find(directory, query, includeDirectories, limit) }

    override suspend fun searchText(
        directory: String,
        pattern: String,
    ): List<OpenCodeSearchMatch> = withContext(Dispatchers.IO) { deviceFiles.search(directory, pattern) }

    override suspend fun localFile(
        directory: String,
        path: String,
    ): File? = withContext(Dispatchers.IO) { deviceFiles.localFile(directory, path) }

    override suspend fun deleteFile(
        directory: String,
        path: String,
    ) = withContext(Dispatchers.IO) { deviceFiles.delete(directory, path) }
}
