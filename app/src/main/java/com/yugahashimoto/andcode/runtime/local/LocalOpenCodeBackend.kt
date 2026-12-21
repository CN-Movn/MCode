package com.yugahashimoto.andcode.runtime.local

import com.yugahashimoto.andcode.core.api.ConfiguredProvider
import com.yugahashimoto.andcode.core.api.McpAuthRemoval
import com.yugahashimoto.andcode.core.api.McpAuthStart
import com.yugahashimoto.andcode.core.api.McpAuthStatus
import com.yugahashimoto.andcode.core.api.McpServer
import com.yugahashimoto.andcode.core.api.OpenCodeAgent
import com.yugahashimoto.andcode.core.api.OpenCodeCommand
import com.yugahashimoto.andcode.core.api.OpenCodeEvent
import com.yugahashimoto.andcode.core.api.OpenCodeFileChange
import com.yugahashimoto.andcode.core.api.OpenCodeFileContent
import com.yugahashimoto.andcode.core.api.OpenCodeFileNode
import com.yugahashimoto.andcode.core.api.OpenCodeHealth
import com.yugahashimoto.andcode.core.api.OpenCodeMessage
import com.yugahashimoto.andcode.core.api.OpenCodePathInfo
import com.yugahashimoto.andcode.core.api.OpenCodeProject
import com.yugahashimoto.andcode.core.api.OpenCodeSearchMatch
import com.yugahashimoto.andcode.core.api.OpenCodeSession
import com.yugahashimoto.andcode.core.api.OpenCodeSkill
import com.yugahashimoto.andcode.core.api.OpenCodeTodo
import com.yugahashimoto.andcode.core.api.OpenCodeVcsInfo
import com.yugahashimoto.andcode.core.api.PromptRequest
import com.yugahashimoto.andcode.core.api.ProviderAuthAuthorization
import com.yugahashimoto.andcode.core.api.ProviderAuthMethod
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import com.yugahashimoto.andcode.core.api.QuestionRequest
import com.yugahashimoto.andcode.runtime.BackendKind
import com.yugahashimoto.andcode.runtime.OpenCodeBackend
import com.yugahashimoto.andcode.runtime.PermissionResponse
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.io.File

/**
 * On-device OpenCode backend backed by [LocalOpenCodeAcpRuntime] (`opencode acp` over stdio),
 * host-side workspace file access ([ClaudeWorkspaceFiles]), and sandboxed git via [runInWorkspace].
 *
 * Unlike [com.yugahashimoto.andcode.runtime.remote.RemoteOpenCodeBackend], this never opens or
 * talks to a local HTTP server or fixed port.
 */
@Suppress("TooManyFunctions")
class LocalOpenCodeBackend(
    private val acpRuntime: LocalOpenCodeAcpRuntime,
    private val files: ClaudeWorkspaceFiles? =
        ClaudeWorkspaceFiles(
            workspaceHostDir = File(acpRuntime.runtimeDirectory, "workspace"),
            rootfsHostDir = File(acpRuntime.runtimeDirectory, "environment/rootfs"),
        ),
    private val runInWorkspace: suspend (directory: String, script: String) -> String? = { _, _ -> null },
) : OpenCodeBackend {
    override val id: String = "local-android"
    override val displayName: String = "Android local"
    override val kind: BackendKind = BackendKind.LOCAL

    private val fileAccess = WorkspaceFileAccess(files)

    private val git =
        WorkspaceGitFallback(
            runInWorkspace = runInWorkspace,
            countLines = { directory, path -> files?.countLines(directory, path) },
        )

    suspend fun stopProcess() = acpRuntime.stop()

    override suspend fun warmUp() = acpRuntime.warmUp()

    fun storedMessages(sessionId: String): List<OpenCodeMessage> = acpRuntime.storedMessages(sessionId)

    override suspend fun health(): OpenCodeHealth = acpRuntime.health()

    override suspend fun listSessions(directory: String?): List<OpenCodeSession> = acpRuntime.listSessions(directory)

    override suspend fun listProjectSessions(directory: String): List<OpenCodeSession> = acpRuntime.listSessions(directory)

    override suspend fun session(sessionId: String): OpenCodeSession = acpRuntime.session(sessionId)

    override suspend fun createSession(
        title: String?,
        directory: String?,
    ): OpenCodeSession = acpRuntime.createSession(title, directory)

    override suspend fun listMessages(sessionId: String): List<OpenCodeMessage> = acpRuntime.listMessages(sessionId)

    override suspend fun forkSession(
        sessionId: String,
        messageId: String?,
    ): OpenCodeSession = acpRuntime.forkSession(sessionId, messageId)

    override suspend fun deleteMessage(
        sessionId: String,
        messageId: String,
    ): Boolean = acpRuntime.deleteMessage(sessionId, messageId)

    override suspend fun listProviders(): ProviderCatalog = acpRuntime.listProviders()

    override suspend fun listAgents(): List<OpenCodeAgent> = acpRuntime.listAgents()

    override suspend fun providerAuthMethods(): Map<String, List<ProviderAuthMethod>> = acpRuntime.providerAuthMethods()

    override suspend fun authorizeProvider(
        providerId: String,
        methodIndex: Int,
        inputs: Map<String, String>,
    ): ProviderAuthAuthorization = acpRuntime.authorizeProvider(providerId, methodIndex, inputs)

    override suspend fun completeProviderOAuth(
        providerId: String,
        methodIndex: Int,
        code: String?,
    ): Boolean = acpRuntime.completeProviderOAuth(providerId, methodIndex, code)

    override suspend fun setProviderApiKey(
        providerId: String,
        apiKey: String,
        metadata: Map<String, String>,
    ): Boolean = acpRuntime.setProviderApiKey(providerId, apiKey)

    override suspend fun removeProviderAuth(providerId: String): Boolean = acpRuntime.removeProviderAuth(providerId)

    override suspend fun listProjects(directory: String?): List<OpenCodeProject> {
        val worktree = LocalOpenCodeAcpRuntime.normalizeGuestCwd(directory)
        return listOf(OpenCodeProject(id = worktree, worktree = worktree, name = worktree.substringAfterLast('/')))
    }

    override suspend fun currentProject(directory: String?): OpenCodeProject {
        val worktree = LocalOpenCodeAcpRuntime.normalizeGuestCwd(directory)
        return OpenCodeProject(id = worktree, worktree = worktree, name = worktree.substringAfterLast('/'))
    }

    override suspend fun pathInfo(directory: String?): OpenCodePathInfo {
        val worktree = LocalOpenCodeAcpRuntime.normalizeGuestCwd(directory)
        return OpenCodePathInfo(
            home = "/root",
            state = "/root/.local/state",
            config = "/root/.config/opencode",
            worktree = worktree,
            directory = worktree,
        )
    }

    override suspend fun listFiles(
        directory: String,
        path: String,
    ): List<OpenCodeFileNode> =
        fileAccess.listFiles(directory, path) ?: super.listFiles(directory, path)

    override suspend fun readFile(
        directory: String,
        path: String,
    ): OpenCodeFileContent =
        fileAccess.readFile(directory, path) ?: super.readFile(directory, path)

    override suspend fun readFileForEditing(
        directory: String,
        path: String,
    ): String =
        fileAccess.readFileForEditing(directory, path) ?: super.readFileForEditing(directory, path)

    override suspend fun writeFile(
        directory: String,
        path: String,
        content: String,
        expectedContent: String?,
    ) {
        if (!fileAccess.writeFile(directory, path, content, expectedContent)) {
            super.writeFile(directory, path, content, expectedContent)
        }
    }

    override suspend fun localFile(
        directory: String,
        path: String,
    ): File? = fileAccess.localFile(directory, path)

    override suspend fun deleteFile(
        directory: String,
        path: String,
    ) {
        if (!fileAccess.deleteFile(directory, path)) super.deleteFile(directory, path)
    }

    override suspend fun searchText(
        directory: String,
        pattern: String,
    ): List<OpenCodeSearchMatch> =
        fileAccess.searchText(directory, pattern) ?: super.searchText(directory, pattern)

    override suspend fun findFiles(
        directory: String,
        query: String,
        includeDirectories: Boolean?,
        type: String?,
        limit: Int?,
    ): List<String> =
        fileAccess.findFiles(directory, query, includeDirectories, limit)
            ?: super.findFiles(directory, query, includeDirectories, type, limit)

    override suspend fun vcsInfo(directory: String): OpenCodeVcsInfo = git.vcsInfo(directory)

    override suspend fun vcsStatus(directory: String): List<OpenCodeFileChange> = git.vcsStatus(directory)

    override suspend fun fileStatus(directory: String): List<OpenCodeFileChange> = git.fileStatus(directory)

    override suspend fun vcsDiff(
        directory: String,
        mode: String,
        context: Int?,
    ): List<OpenCodeFileChange> = git.vcsDiff(directory, context)

    override suspend fun sessionDiff(
        sessionId: String,
        directory: String?,
        messageId: String?,
    ): List<OpenCodeFileChange> {
        if (!messageId.isNullOrBlank()) {
            return acpRuntime.sessionDiff(sessionId, directory, messageId)
        }
        return git.sessionDiff(
            directory = directory,
            sessionDirectory = { runCatching { acpRuntime.session(sessionId).directory }.getOrNull() },
            fallbackDirectory = LocalOpenCodeAcpRuntime.WORKSPACE_ROOT,
        )
    }

    override suspend fun sessionTodo(
        sessionId: String,
        directory: String?,
    ): List<OpenCodeTodo> = acpRuntime.todos(sessionId)

    override suspend fun sendMessage(
        sessionId: String,
        request: PromptRequest,
    ) = acpRuntime.sendMessage(sessionId, request)

    override suspend fun summarizeSession(
        sessionId: String,
        providerId: String,
        modelId: String,
    ): Boolean = acpRuntime.summarizeSession(sessionId)

    override suspend fun abortSession(sessionId: String): Boolean = acpRuntime.abortSession(sessionId)

    override suspend fun renameSession(
        sessionId: String,
        title: String,
    ): OpenCodeSession = acpRuntime.renameSession(sessionId, title)

    override suspend fun deleteSession(sessionId: String): Boolean = acpRuntime.deleteSession(sessionId)

    override suspend fun deleteSessions(sessionIds: Collection<String>): Set<String> =
        acpRuntime.deleteSessions(sessionIds)

    override suspend fun forgetDeletedSession(sessionId: String) {
        acpRuntime.forgetDeletedSession(sessionId)
    }

    override suspend fun respondToPermission(
        sessionId: String,
        permissionId: String,
        response: PermissionResponse,
        remember: Boolean,
    ): Boolean {
        val effective = if (remember && response == PermissionResponse.ONCE) PermissionResponse.ALWAYS else response
        return acpRuntime.respondToPermission(sessionId, permissionId, effective)
    }

    override suspend fun answerQuestion(
        requestId: String,
        answers: List<List<String>>,
        directory: String?,
    ): Boolean = acpRuntime.answerQuestion(requestId, answers)

    override suspend fun rejectQuestion(
        requestId: String,
        directory: String?,
    ): Boolean = acpRuntime.rejectQuestion(requestId)

    override suspend fun pendingQuestions(directory: String?): List<QuestionRequest> = acpRuntime.pendingQuestions()

    override suspend fun archiveSession(sessionId: String): OpenCodeSession = acpRuntime.archiveSession(sessionId)

    override suspend fun listArchivedSessions(directory: String?): List<OpenCodeSession> = acpRuntime.listArchivedSessions(directory)

    override suspend fun unarchiveSession(sessionId: String): OpenCodeSession = acpRuntime.unarchiveSession(sessionId)

    override suspend fun mcpServers(): List<McpServer> = acpRuntime.mcpServers()

    override suspend fun addMcpServer(body: JsonObject): McpServer {
        val spec = OpenCodeMcpBody.toSpec(body)
        return McpServer(
            name = spec.name,
            status = "connected",
            type = if (spec.url != null) "remote" else "local",
            command = spec.command?.joinToString(" "),
            url = spec.url,
        )
    }

    override suspend fun connectMcpServer(name: String): Boolean = acpRuntime.setMcpServerEnabled(name, enabled = true)

    override suspend fun disconnectMcpServer(name: String): Boolean = acpRuntime.setMcpServerEnabled(name, enabled = false)

    override suspend fun mcpAuth(name: String): McpAuthStart = acpRuntime.mcpAuth(name)

    override suspend fun mcpAuthCallback(
        name: String,
        code: String,
    ): McpAuthStatus = acpRuntime.mcpAuthCallback(name, code)

    override suspend fun removeMcpAuth(name: String): McpAuthRemoval = acpRuntime.removeMcpAuth(name)

    override suspend fun config(): JsonElement = acpRuntime.config()

    override suspend fun updateConfig(patch: JsonObject): JsonElement = acpRuntime.updateConfig(patch)

    override suspend fun configProviders(): List<ConfiguredProvider> = acpRuntime.configProviders()

    override suspend fun commands(sessionId: String?): List<OpenCodeCommand> = acpRuntime.commands(sessionId)

    override suspend fun commands(): List<OpenCodeCommand> = acpRuntime.commands()

    override suspend fun skills(directory: String?): List<OpenCodeSkill> = acpRuntime.skills(directory)

    override suspend fun skills(): List<OpenCodeSkill> = acpRuntime.skills()

    override suspend fun executeCommand(
        sessionId: String,
        command: String,
        arguments: String,
    ) = acpRuntime.executeCommand(sessionId, command, arguments)

    override fun events(): Flow<OpenCodeEvent> = acpRuntime.events()
}
