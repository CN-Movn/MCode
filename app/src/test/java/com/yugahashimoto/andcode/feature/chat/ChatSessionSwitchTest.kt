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
import com.yugahashimoto.andcode.data.settings.SessionChainTracker
import com.yugahashimoto.andcode.data.settings.SessionContinuityStore
import com.yugahashimoto.andcode.runtime.BackendKind
import com.yugahashimoto.andcode.runtime.PermissionResponse
import com.yugahashimoto.andcode.runtime.RuntimeCapabilities
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.RuntimeType
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ChatSessionSwitchTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun seedMessages() =
        listOf(
            ChatMessage(
                id = "u1",
                isUser = true,
                parts = listOf(ChatPart.Text("p1", "Plan the feature")),
                timestamp = 1,
            ),
            ChatMessage(
                id = "a1",
                isUser = false,
                parts = listOf(ChatPart.Text("p2", "Here is the plan.")),
                timestamp = 2,
                completedAt = 3,
            ),
        )

    private fun continuation() =
        ChatContinuation(
            messages = seedMessages(),
            sourceLabel = "Claude Code",
            title = "Feature plan",
            directory = "/repo",
        )

    private fun continuationViewModel(
        backend: FakeBackend,
        store: InMemoryContinuityStore? = null,
    ) = ChatViewModel(
        backend = backend,
        eventFlow = backend.events,
        continuation = continuation(),
        continuityStore = store,
    )

    @Test
    fun `a continuation keeps the transcript and prefixes only the next prompt`() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val store = InMemoryContinuityStore()
            val viewModel = continuationViewModel(backend, store)
            advanceUntilIdle()

            assertEquals("Feature plan", viewModel.uiState.value.sessionTitle)
            assertEquals("/repo", viewModel.uiState.value.selectedWorkspacePath)
            assertEquals(listOf("Plan the feature", "Here is the plan."), viewModel.uiState.value.messages.map { it.text })

            viewModel.sendMessage("Implement it")
            runCurrent()
            backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            advanceUntilIdle()

            val firstPrompt = backend.sentPrompts.single().second.text
            assertTrue(firstPrompt.startsWith("[MCode handoff context · Claude Code]"))
            assertTrue(firstPrompt.contains("User: Plan the feature"))
            assertTrue(firstPrompt.contains("Assistant: Here is the plan."))
            assertTrue(firstPrompt.endsWith("Implement it"))
            assertEquals("/repo", backend.lastCreateDirectory)
            assertFalse(viewModel.uiState.value.messages.any { it.text.contains("[MCode handoff context") })
            assertTrue(viewModel.uiState.value.messages.any { it.text == "Implement it" })
            val record = store.load("fake", "s1")
            assertEquals(listOf("handoff:u1", "handoff:a1"), record?.messages?.map { it.id })
            assertEquals(true, record?.delivered)

            viewModel.sendMessage("Second step")
            runCurrent()
            backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            advanceUntilIdle()

            assertEquals("Second step", backend.sentPrompts.last().second.text)
        }

    @Test
    fun `continueFrom replaces a reused runtime view model with the carried conversation`() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val viewModel = ChatViewModel(backend, eventFlow = backend.events)
            advanceUntilIdle()

            viewModel.selectConfiguration("provider", "model", null)
            viewModel.selectVariant("high")
            viewModel.continueFrom(continuation())
            // The target runtime keeps its remembered model thinking effort on an agent switch.
            assertEquals("high", viewModel.uiState.value.selectedVariant)
            assertEquals("Feature plan", viewModel.uiState.value.sessionTitle)
            assertEquals("/repo", viewModel.uiState.value.selectedWorkspacePath)
            assertEquals(listOf("Plan the feature", "Here is the plan."), viewModel.uiState.value.messages.map { it.text })

            viewModel.sendMessage("Implement it")
            runCurrent()
            backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            advanceUntilIdle()

            assertTrue(backend.sentPrompts.single().second.text.startsWith("[MCode handoff context · Claude Code]"))
        }

    @Test
    fun `chained runtime switches keep every origin session until the first send on the final agent`() =
        runTest(dispatcher) {
            val firstBackend = FakeBackend()
            val secondBackend = FakeBackend()
            val oldSessionId = "origin-session-${System.nanoTime()}"
            val firstContinuation =
                ChatContinuation(
                    messages = seedMessages(),
                    sourceLabel = "Antigravity",
                    title = "Feature plan",
                    directory = "/repo",
                    sourceSessionId = oldSessionId,
                    sourceRuntimeId = "antigravity-local",
                )
            val middle = ChatViewModel(firstBackend, eventFlow = firstBackend.events)
            advanceUntilIdle()
            middle.continueFrom(firstContinuation)

            assertEquals(listOf(oldSessionId), middle.pendingSupersededSessions().map { it.sessionId })
            assertEquals("Antigravity", middle.carriedContinuationSourceLabel("OpenCode"))

            // Switching again before sending carries the still-pending origin session along.
            val chained =
                ChatContinuation(
                    messages = middle.uiState.value.messages,
                    sourceLabel = middle.carriedContinuationSourceLabel("OpenCode"),
                    title = middle.uiState.value.sessionTitle,
                    directory = middle.uiState.value.selectedWorkspacePath,
                    sourceSessionId = middle.uiState.value.sessionId,
                    sourceRuntimeId = "local-android",
                    supersededSessions = middle.pendingSupersededSessions(),
                )
            val last = ChatViewModel(secondBackend, eventFlow = secondBackend.events)
            advanceUntilIdle()
            last.continueFrom(chained)

            assertEquals(listOf(oldSessionId), last.pendingSupersededSessions().map { it.sessionId })
            assertEquals("antigravity-local", last.pendingSupersededSessions().single().runtimeId)
            assertEquals("Antigravity", last.carriedContinuationSourceLabel("Codex"))

            last.sendMessage("你是谁")
            runCurrent()
            secondBackend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            advanceUntilIdle()

            val prompt = secondBackend.sentPrompts.single().second.text
            assertTrue(prompt.startsWith("[MCode handoff context · Antigravity]"))
            assertTrue(prompt.endsWith("你是谁"))
            assertTrue(oldSessionId in SessionChainTracker.supersededIds.value)
            assertTrue(last.pendingSupersededSessions().isEmpty())
        }

    @Test
    fun `removing the open session resets the chat to a blank conversation`() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val removed = MutableStateFlow<Set<String>>(emptySet())
            val viewModel = ChatViewModel(backend, eventFlow = backend.events, removedSessionIds = removed)
            advanceUntilIdle()
            viewModel.sendMessage("Plan the feature")
            runCurrent()
            backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            advanceUntilIdle()
            assertNotNull(viewModel.uiState.value.sessionId)

            removed.value = setOf("another-session")
            advanceUntilIdle()
            assertNotNull(viewModel.uiState.value.sessionId)

            removed.value = removed.value + "s1"
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.sessionId)
            assertTrue(viewModel.uiState.value.messages.isEmpty())
            assertTrue(viewModel.uiState.value.sessionTitle.isEmpty())
        }

    @Test
    fun `superseded sessions cannot be reopened and close when they become superseded`() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val superseded = MutableStateFlow(setOf("hidden-session"))
            val viewModel =
                ChatViewModel(
                    backend,
                    eventFlow = backend.events,
                    supersededSessionIds = superseded,
                )
            advanceUntilIdle()

            viewModel.openSession("hidden-session", title = "Simple greeting", directory = "/repo")
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.sessionId)
            assertTrue(viewModel.uiState.value.messages.isEmpty())

            backend.sessionsById = mapOf("visible-session" to fakeSession("visible-session"))
            viewModel.openSession("visible-session", title = "Visible", directory = "/repo")
            advanceUntilIdle()
            assertEquals("visible-session", viewModel.uiState.value.sessionId)

            superseded.value = superseded.value + "visible-session"
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.sessionId)
            assertTrue(viewModel.uiState.value.messages.isEmpty())
        }

    @Test
    fun `archiving closes the open chat while archived chats remain readable from the archive`() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val archived = MutableStateFlow<Set<String>>(emptySet())
            val viewModel =
                ChatViewModel(
                    backend,
                    eventFlow = backend.events,
                    archivedSessionIds = archived,
                )
            advanceUntilIdle()
            backend.sessionsById = mapOf("archived-chat" to fakeSession("archived-chat"))

            viewModel.openSession("archived-chat", title = "Archived", directory = "/repo")
            advanceUntilIdle()
            assertEquals("archived-chat", viewModel.uiState.value.sessionId)

            archived.value = setOf("archived-chat")
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.sessionId)

            viewModel.openSession("archived-chat", title = "Archived", directory = "/repo")
            advanceUntilIdle()
            assertEquals("archived-chat", viewModel.uiState.value.sessionId)
        }

    @Test
    fun `starting a new chat after a continuation does not reuse the carried title`() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val viewModel = continuationViewModel(backend)
            advanceUntilIdle()

            viewModel.newSession()
            viewModel.sendMessage("Fresh topic")
            runCurrent()
            backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            advanceUntilIdle()

            assertNull(backend.createdTitles.single())
            assertEquals("Fresh topic", backend.sentPrompts.single().second.text)
        }

    @Test
    fun `a drawer rename is carried to the next runtime and survives reopening`() =
        runTest(dispatcher) {
            val firstBackend = FakeBackend()
            firstBackend.historyMessages =
                listOf(textMessage(id = "u0", role = "user", text = "你随便画个图给我", created = 1))
            val first = ChatViewModel(firstBackend, eventFlow = firstBackend.events)
            advanceUntilIdle()
            first.openSession("old-chat", title = "你随便画个图给我", directory = "/repo")
            advanceUntilIdle()

            first.onSessionRenamed("old-chat", "我的手动标题")
            assertEquals("我的手动标题", first.uiState.value.sessionTitle)

            val nextBackend = FakeBackend()
            val next = ChatViewModel(nextBackend, eventFlow = nextBackend.events)
            advanceUntilIdle()
            next.continueFrom(
                ChatContinuation(
                    messages = first.uiState.value.messages,
                    sourceLabel = "OpenCode",
                    title = first.uiState.value.sessionTitle,
                    directory = "/repo",
                    sourceSessionId = "old-chat",
                    sourceRuntimeId = "local-android",
                ),
            )
            next.sendMessage("继续聊")
            runCurrent()
            nextBackend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            advanceUntilIdle()

            assertEquals(listOf("我的手动标题"), nextBackend.createdTitles)
            assertEquals("我的手动标题", next.uiState.value.sessionTitle)

            nextBackend.sessionsById = mapOf("s1" to fakeSession("s1").copy(title = "我的手动标题"))
            val reopened = ChatViewModel(nextBackend, eventFlow = nextBackend.events)
            advanceUntilIdle()
            reopened.openSession(
                "s1",
                title = nextBackend.listSessions(null).single().title,
                directory = "/repo",
            )
            advanceUntilIdle()
            assertEquals("我的手动标题", reopened.uiState.value.sessionTitle)
        }

    @Test
    fun `a drawer rename only updates the open chat it names`() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val viewModel = ChatViewModel(backend, eventFlow = backend.events)
            advanceUntilIdle()
            viewModel.openSession("s1", title = "First", directory = "/repo")
            advanceUntilIdle()

            viewModel.onSessionRenamed("other", "Other title")
            assertEquals("First", viewModel.uiState.value.sessionTitle)

            viewModel.onSessionRenamed("s1", "My title")
            assertEquals("My title", viewModel.uiState.value.sessionTitle)
        }

    @Test
    fun `backend transcript with handoff context is shown as the original prompt`() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val viewModel = continuationViewModel(backend)
            advanceUntilIdle()

            viewModel.sendMessage("Implement it")
            runCurrent()
            val sentText = backend.sentPrompts.single().second.text
            backend.historyMessages = historyWithReply(sentText)
            backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            advanceUntilIdle()

            assertEquals(
                listOf("Plan the feature", "Here is the plan.", "Implement it", "Done."),
                viewModel.uiState.value.messages.map { it.text },
            )
        }

    @Test
    fun `reopening the new session restores the pre-switch transcript`() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val store = InMemoryContinuityStore()
            val first = continuationViewModel(backend, store)
            advanceUntilIdle()
            first.sendMessage("Implement it")
            runCurrent()
            val sentText = backend.sentPrompts.single().second.text
            backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            advanceUntilIdle()
            backend.sessionsById = mapOf("s1" to fakeSession())
            backend.historyMessages = historyWithReply(sentText)

            val reopened = ChatViewModel(backend, eventFlow = backend.events, continuityStore = store)
            advanceUntilIdle()
            reopened.openSession("s1", title = "Feature plan", directory = "/repo")
            advanceUntilIdle()

            assertEquals(
                listOf("Plan the feature", "Here is the plan.", "Implement it", "Done."),
                reopened.uiState.value.messages.map { it.text },
            )
        }

    @Test
    fun `reopening after a failed first send still carries the handoff context on retry`() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val store = InMemoryContinuityStore()
            val first = continuationViewModel(backend, store)
            advanceUntilIdle()
            backend.sendFailure = IOException("send failed")
            first.sendMessage("Implement it")
            advanceUntilIdle()
            val failedRecord = store.load("fake", "s1")
            assertNotNull(failedRecord)
            assertEquals(false, failedRecord?.delivered)
            backend.sendFailure = null

            val reopened = ChatViewModel(backend, eventFlow = backend.events, continuityStore = store)
            advanceUntilIdle()
            reopened.openSession("s1", title = "Feature plan", directory = "/repo")
            advanceUntilIdle()
            reopened.sendMessage("Retry")
            runCurrent()
            backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            advanceUntilIdle()

            val retryPrompt = backend.sentPrompts.single().second.text
            assertTrue(retryPrompt.startsWith("[MCode handoff context · Claude Code]"))
            assertTrue(retryPrompt.endsWith("Retry"))
            assertEquals(true, store.load("fake", "s1")?.delivered)
        }

    @Test
    fun `a delayed failed send does not restore context into another chat`() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val viewModel = continuationViewModel(backend)
            advanceUntilIdle()
            val gate = CompletableDeferred<Unit>()
            backend.sendGate = gate
            backend.sendFailure = IOException("send failed")
            viewModel.sendMessage("Implement it")
            runCurrent()

            viewModel.openSession("s2", title = "Other chat", directory = "/repo")
            advanceUntilIdle()
            gate.complete(Unit)
            advanceUntilIdle()
            backend.sendGate = null
            backend.sendFailure = null

            viewModel.sendMessage("Fresh prompt")
            runCurrent()
            backend.events.emit(OpenCodeEvent.SessionIdle("s2"))
            advanceUntilIdle()

            assertEquals("Fresh prompt", backend.sentPrompts.last().second.text)
        }

    @Test
    fun `continueFrom cancels in-flight work from the previous chat`() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val viewModel = ChatViewModel(backend, eventFlow = backend.events)
            advanceUntilIdle()
            val gate = CompletableDeferred<Unit>()
            backend.createSessionGate = gate
            viewModel.sendMessage("Old prompt")
            runCurrent()

            viewModel.continueFrom(
                ChatContinuation(
                    messages =
                        listOf(
                            ChatMessage(
                                id = "u2",
                                isUser = true,
                                parts = listOf(ChatPart.Text("p3", "Next topic")),
                                timestamp = 1,
                            ),
                        ),
                    sourceLabel = "Codex",
                    title = "Second plan",
                    directory = "/other",
                ),
            )
            gate.complete(Unit)
            advanceUntilIdle()
            assertTrue(backend.sentPrompts.isEmpty())

            viewModel.sendMessage("New prompt")
            runCurrent()
            backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            advanceUntilIdle()

            val prompt = backend.sentPrompts.single().second.text
            assertTrue(prompt.startsWith("[MCode handoff context · Codex]"))
            assertTrue(prompt.contains("User: Next topic"))
            assertTrue(prompt.endsWith("New prompt"))
            assertEquals(listOf("Second plan"), backend.createdTitles)
        }

    @Test
    fun `carried messages cannot be deleted or forked on the new backend`() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val viewModel = continuationViewModel(backend)
            advanceUntilIdle()
            viewModel.sendMessage("Implement it")
            runCurrent()
            backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            advanceUntilIdle()
            backend.deletedMessageIds.clear()

            viewModel.deleteMessagesFrom("handoff:u1")
            viewModel.forkSessionAt("handoff:u1")
            advanceUntilIdle()

            assertTrue(backend.deletedMessageIds.isEmpty())
            assertTrue(backend.forkBoundaries.isEmpty())
            assertTrue(viewModel.uiState.value.messages.any { it.text == "Plan the feature" })
        }

    private fun historyWithReply(sentText: String): List<OpenCodeMessage> =
        listOf(
            textMessage(id = "b1", role = "user", text = sentText, created = 10),
            textMessage(id = "b2", role = "assistant", text = "Done.", created = 11, completed = 12),
        )

    private fun textMessage(
        id: String,
        role: String,
        text: String,
        created: Long,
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
                        id = "$id-part",
                        sessionId = "s1",
                        messageId = id,
                        type = "text",
                        text = text,
                    ),
                ),
        )

    private fun fakeSession(id: String = "s1"): OpenCodeSession =
        OpenCodeSession(
            id = id,
            title = "Feature plan",
            directory = "/repo",
            time = OpenCodeTime(created = 1),
        )

    private class InMemoryContinuityStore : SessionContinuityStore {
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

    private class FakeBackend : RuntimeTarget {
        override val id: String = "fake"
        override val displayName: String = "Fake"
        override val kind: BackendKind = BackendKind.LOCAL
        override val type: RuntimeType = RuntimeType.LOCAL
        override val capabilities: RuntimeCapabilities =
            RuntimeCapabilities(editMessages = true, forkSessions = true)
        private val mutableState = MutableStateFlow<RuntimeState>(RuntimeState.Connected("test"))
        override val state: StateFlow<RuntimeState> = mutableState.asStateFlow()
        val events = MutableSharedFlow<OpenCodeEvent>(extraBufferCapacity = 20)
        val sentPrompts = mutableListOf<Pair<String, PromptRequest>>()
        val createdTitles = mutableListOf<String?>()
        val deletedMessageIds = mutableListOf<String>()
        val forkBoundaries = mutableListOf<String?>()
        var sendFailure: Throwable? = null
        var sendGate: CompletableDeferred<Unit>? = null
        var createSessionGate: CompletableDeferred<Unit>? = null
        var createSessionCalls = 0
        var lastCreateDirectory: String? = null
        var historyMessages: List<OpenCodeMessage> = emptyList()
        var sessionsById: Map<String, OpenCodeSession> = emptyMap()

        override suspend fun connect(): Result<OpenCodeHealth> = Result.success(OpenCodeHealth(true, "test"))

        override fun disconnect() = Unit

        override suspend fun listWorkspaces(): List<WorkspaceRef> = emptyList()

        override suspend fun health(): OpenCodeHealth = OpenCodeHealth(true, "test")

        override suspend fun listSessions(directory: String?): List<OpenCodeSession> = sessionsById.values.toList()

        override suspend fun session(sessionId: String): OpenCodeSession =
            sessionsById[sessionId]
                ?: OpenCodeSession(id = sessionId, time = OpenCodeTime(created = 1))

        override suspend fun createSession(
            title: String?,
            directory: String?,
        ): OpenCodeSession {
            createSessionGate?.await()
            createSessionCalls++
            createdTitles += title
            lastCreateDirectory = directory
            return OpenCodeSession(
                id = "s1",
                title = title ?: "",
                directory = directory,
                time = OpenCodeTime(created = 1),
            )
        }

        override suspend fun listMessages(sessionId: String): List<OpenCodeMessage> = historyMessages

        override suspend fun deleteMessage(
            sessionId: String,
            messageId: String,
        ): Boolean {
            deletedMessageIds += messageId
            return true
        }

        override suspend fun forkSession(
            sessionId: String,
            messageId: String?,
        ): OpenCodeSession {
            forkBoundaries += messageId
            return OpenCodeSession(id = "forked", time = OpenCodeTime(created = 1))
        }

        override suspend fun listProviders(): ProviderCatalog = ProviderCatalog()

        override suspend fun listAgents(): List<OpenCodeAgent> = emptyList()

        override suspend fun sendMessage(
            sessionId: String,
            request: PromptRequest,
        ) {
            sendGate?.await()
            sendFailure?.let { throw it }
            sentPrompts += sessionId to request
        }

        override suspend fun abortSession(sessionId: String): Boolean = true

        override suspend fun respondToPermission(
            sessionId: String,
            permissionId: String,
            response: PermissionResponse,
            remember: Boolean,
        ): Boolean = true

        override fun events(): Flow<OpenCodeEvent> = events
    }
}
