package com.yugahashimoto.andcode.feature.chat

import com.yugahashimoto.andcode.core.api.OpenCodeAgent
import com.yugahashimoto.andcode.core.api.OpenCodeEvent
import com.yugahashimoto.andcode.core.api.OpenCodeHealth
import com.yugahashimoto.andcode.core.api.OpenCodeMessage
import com.yugahashimoto.andcode.core.api.OpenCodeMessageInfo
import com.yugahashimoto.andcode.core.api.OpenCodePart
import com.yugahashimoto.andcode.core.api.OpenCodeSession
import com.yugahashimoto.andcode.core.api.OpenCodeTime
import com.yugahashimoto.andcode.core.api.PromptRequest
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import com.yugahashimoto.andcode.data.settings.ContinuityRecord
import com.yugahashimoto.andcode.data.settings.Draft
import com.yugahashimoto.andcode.data.settings.DraftStore
import com.yugahashimoto.andcode.data.settings.SessionContinuityStore
import com.yugahashimoto.andcode.runtime.BackendKind
import com.yugahashimoto.andcode.runtime.PermissionResponse
import com.yugahashimoto.andcode.runtime.RuntimeCapabilities
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.RuntimeType
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Shared recording runtime target used by model-configuration and continuation regression tests. */
internal class ModelConfigTestBackend(
    override val id: String = "fake",
    override val displayName: String = "Fake",
    override val kind: BackendKind = BackendKind.LOCAL,
    override val type: RuntimeType = RuntimeType.LOCAL,
    val providerCatalog: () -> ProviderCatalog = { ProviderCatalog() },
    val agentCatalog: () -> List<OpenCodeAgent> = { emptyList() },
) : RuntimeTarget {
    override val capabilities: RuntimeCapabilities =
        RuntimeCapabilities(editMessages = true, forkSessions = true)
    private val mutableState = MutableStateFlow<RuntimeState>(RuntimeState.Connected("test"))
    override val state: StateFlow<RuntimeState> = mutableState.asStateFlow()

    val events = MutableSharedFlow<OpenCodeEvent>(extraBufferCapacity = 64)
    val sentPrompts = mutableListOf<Pair<String, PromptRequest>>()
    val createdSessions = mutableListOf<OpenCodeSession>()
    val deletedSessions = mutableListOf<String>()
    val abortedSessions = mutableListOf<String>()
    val abortedMessageSessions = mutableListOf<Pair<String, String>>()

    var createSessionCalls = 0
    var lastCreateTitle: String? = null
    var lastCreateDirectory: String? = null
    var sendGate: CompletableDeferred<Unit>? = null
    var createGate: CompletableDeferred<Unit>? = null
    var sendFailure: Throwable? = null
    var historyMessages: List<OpenCodeMessage> = emptyList()
    var historyBySession: Map<String, List<OpenCodeMessage>> = emptyMap()
    val sessionsById = mutableMapOf<String, OpenCodeSession>()

    override suspend fun connect(): Result<OpenCodeHealth> = Result.success(OpenCodeHealth(true, "test"))

    override fun disconnect() = Unit

    override suspend fun health(): OpenCodeHealth = OpenCodeHealth(true, "test")

    override suspend fun listSessions(directory: String?): List<OpenCodeSession> = sessionsById.values.toList()

    override suspend fun session(sessionId: String): OpenCodeSession =
        sessionsById[sessionId] ?: OpenCodeSession(id = sessionId, time = OpenCodeTime(created = 1))

    override suspend fun createSession(
        title: String?,
        directory: String?,
    ): OpenCodeSession {
        createGate?.await()
        createSessionCalls++
        lastCreateTitle = title
        lastCreateDirectory = directory
        val session =
            OpenCodeSession(
                id = "session-$createSessionCalls",
                title = title.orEmpty(),
                directory = directory,
                time = OpenCodeTime(created = 1),
            )
        createdSessions += session
        sessionsById[session.id] = session
        return session
    }

    override suspend fun listMessages(sessionId: String): List<OpenCodeMessage> =
        historyBySession[sessionId] ?: historyMessages

    override suspend fun listProviders(): ProviderCatalog = providerCatalog()

    override suspend fun listAgents(): List<OpenCodeAgent> = agentCatalog()

    override suspend fun sendMessage(
        sessionId: String,
        request: PromptRequest,
    ) {
        sendGate?.await()
        sendFailure?.let { throw it }
        sentPrompts += sessionId to request
    }

    override suspend fun abortSession(sessionId: String): Boolean {
        abortedSessions += sessionId
        return true
    }

    override suspend fun deleteSession(sessionId: String): Boolean {
        deletedSessions += sessionId
        sessionsById.remove(sessionId)
        return true
    }

    override suspend fun deleteMessage(
        sessionId: String,
        messageId: String,
    ): Boolean {
        abortedMessageSessions += sessionId to messageId
        return true
    }

    override suspend fun respondToPermission(
        sessionId: String,
        permissionId: String,
        response: PermissionResponse,
        remember: Boolean,
    ): Boolean = true

    override suspend fun listWorkspaces(): List<WorkspaceRef> = emptyList()

    override fun events(): Flow<OpenCodeEvent> = events
}

internal class ModelConfigTestDraftStore : DraftStore {
    private val drafts = mutableMapOf<String, Draft>()

    override fun save(
        sessionId: String,
        draft: Draft,
    ) {
        drafts[sessionId] = draft
    }

    override fun load(sessionId: String): Draft? = drafts[sessionId]

    override fun clear(sessionId: String) {
        drafts.remove(sessionId)
    }
}

internal class ModelConfigTestContinuityStore : SessionContinuityStore {
    private val saved = mutableMapOf<Pair<String, String>, ContinuityRecord>()

    override fun load(
        runtimeId: String,
        sessionId: String,
    ): ContinuityRecord? = saved[runtimeId to sessionId]

    override fun save(
        runtimeId: String,
        sessionId: String,
        record: ContinuityRecord,
    ) {
        saved[runtimeId to sessionId] = record
    }

    override fun clear(
        runtimeId: String,
        sessionId: String,
    ) {
        saved.remove(runtimeId to sessionId)
    }
}

internal fun modelConfigTestMessage(
    id: String,
    role: String,
    text: String,
    created: Long = 1L,
    completed: Long? = null,
): OpenCodeMessage =
    OpenCodeMessage(
        info =
            OpenCodeMessageInfo(
                id = id,
                sessionId = "s1",
                role = role,
                time = OpenCodeTime(created = created, completed = completed),
            ),
        parts =
            listOf(
                OpenCodePart(
                    id = "$id-text",
                    sessionId = "s1",
                    messageId = id,
                    type = "text",
                    text = text,
                ),
            ),
    )
