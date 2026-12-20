package com.yugahashimoto.andcode.feature.chat

import com.yugahashimoto.andcode.core.api.FileChangeKind
import com.yugahashimoto.andcode.core.api.OpenCodeEvent
import com.yugahashimoto.andcode.core.api.OpenCodeMessage
import com.yugahashimoto.andcode.core.api.OpenCodeModel
import com.yugahashimoto.andcode.core.api.OpenCodeModelLimit
import com.yugahashimoto.andcode.core.api.OpenCodeProvider
import com.yugahashimoto.andcode.core.api.OpenCodeSession
import com.yugahashimoto.andcode.core.api.OpenCodeTime
import com.yugahashimoto.andcode.core.api.PromptAttachment
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import com.yugahashimoto.andcode.core.api.TurnFileChange
import com.yugahashimoto.andcode.data.security.InMemorySharedPreferences
import com.yugahashimoto.andcode.data.settings.RuntimeSelectionMemory
import com.yugahashimoto.andcode.data.settings.SessionEffort
import com.yugahashimoto.andcode.data.settings.SessionEffortRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelModelConfigTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun model(
        id: String,
        variants: List<String> = listOf("low", "high"),
        fast: Boolean = true,
    ): OpenCodeModel =
        OpenCodeModel(
            id = id,
            limit = OpenCodeModelLimit(context = 128_000L, output = 8_000L),
            variants = variants.associateWith { JsonPrimitive(it) },
            codexFastServiceTier = if (fast) "priority" else null,
            codexFastDescription = if (fast) "Fast tier" else null,
            codexFastByDefault = false,
        )

    private fun catalogueFor(
        runtimeId: String,
        vararg models: OpenCodeModel = arrayOf(model("m1"), model("m2")),
    ): RuntimeModelCatalogue =
        RuntimeModelCatalogue(
            runtimeId = runtimeId,
            providers =
                ProviderCatalog(
                    all = listOf(OpenCodeProvider("p", "Provider", models.associateBy { it.id })),
                    connected = listOf("p"),
                ),
            isRefreshing = false,
        )

    private suspend fun kotlinx.coroutines.test.TestScope.openLoadedChat(
        backend: ModelConfigTestBackend,
        viewModel: ChatViewModel,
    ) {
        backend.sessionsById["s1"] =
            OpenCodeSession(
                id = "s1",
                title = "Feature plan",
                directory = "/workspace/demo",
                time = OpenCodeTime(created = 1),
            )
        backend.historyMessages =
            listOf(
                modelConfigTestMessage("u1", "user", "Plan the feature", created = 1),
                modelConfigTestMessage("a1", "assistant", "Here is the plan.", created = 2, completed = 3),
            )
        viewModel.selectWorkspace("/workspace/demo")
        viewModel.openSession("s1", title = "Feature plan", directory = "/workspace/demo")
        advanceUntilIdle()
        backend.events.emit(
            OpenCodeEvent.TurnFileChangesRecorded(
                sessionId = "s1",
                messageId = "a1",
                callId = "call-1",
                toolName = "write",
                changes =
                    listOf(
                        TurnFileChange(
                            path = "/workspace/demo/report.md",
                            displayPath = "report.md",
                            kind = FileChangeKind.CREATED,
                            additions = 3,
                            deletions = 0,
                        ),
                    ),
            ),
        )
        backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
        advanceUntilIdle()
    }

    private fun assertConversationPreserved(
        before: ChatUiState,
        after: ChatUiState,
    ) {
        assertEquals(before.sessionId, after.sessionId)
        assertEquals(before.chatGeneration, after.chatGeneration)
        assertEquals(before.messages, after.messages)
        assertEquals(before.selectedWorkspacePath, after.selectedWorkspacePath)
        assertEquals(before.sessionDirectory, after.sessionDirectory)
        assertEquals(before.sessionTitle, after.sessionTitle)
        assertEquals(before.attachments, after.attachments)
        assertEquals(before.imagePreviews, after.imagePreviews)
        assertEquals(before.turnArtifacts, after.turnArtifacts)
        assertEquals(before.restoredDraft, after.restoredDraft)
    }

    @Test
    fun `atomic same-agent model switch keeps session transcript workspace title draft attachments and artifacts`() =
        runTest(dispatcher) {
            val backend = ModelConfigTestBackend()
            val store = SessionEffortRepository(InMemorySharedPreferences())
            val drafts = ModelConfigTestDraftStore()
            val catalogue = catalogueFor(backend.id)
            val viewModel =
                ChatViewModel(
                    backend = backend,
                    eventFlow = backend.events,
                    effortStore = store,
                    draftRepo = drafts,
                    runtimeCatalogue = { catalogue },
                    initialCodexFastMode = false,
                )
            advanceUntilIdle()
            openLoadedChat(backend, viewModel)
            viewModel.saveDraft("s1", "half-written next step")
            val attachment =
                PromptAttachment(
                    filename = "design.png",
                    mime = "image/png",
                    url = "data:image/png;base64,AAAA",
                    workspacePath = "/workspace/demo/design.png",
                )
            viewModel.addAttachment(attachment)
            val before = viewModel.uiState.value
            assertEquals("s1", before.sessionId)
            assertEquals(listOf("Plan the feature", "Here is the plan."), before.messages.map { it.text })
            assertTrue(before.turnArtifacts.isNotEmpty())

            val result =
                viewModel.applyModelConfiguration(
                    V1ChatModelConfig(
                        providerId = "p",
                        modelId = "m2",
                        agentId = "build",
                        contextLimit = 128_000L,
                        fastServiceTier = "priority",
                        fastByDefault = false,
                        fastDescription = "Fast tier",
                        variant = "high",
                        fastMode = true,
                    ),
                )

            assertTrue(result.isSuccess)
            val after = viewModel.uiState.value
            assertConversationPreserved(before, after)
            assertEquals("m2", after.selectedModelId)
            assertEquals("p", after.selectedProviderId)
            assertEquals("build", after.selectedAgentId)
            assertEquals("high", after.selectedVariant)
            assertTrue(after.fastModeAvailable)
            assertTrue(after.fastModeEnabled)
            assertEquals("Fast tier", after.fastModeDescription)
            assertEquals("half-written next step", viewModel.loadDraft("s1")?.text)
            assertEquals(listOf(attachment), after.attachments)
            assertEquals(SessionEffort("p", "m2", "high"), store.load(backend.id, "s1"))
            assertEquals(
                RuntimeSelectionMemory("p", "m2", "high", fastMode = true),
                store.loadRuntime(backend.id),
            )
            assertTrue(backend.createdSessions.isEmpty())
            assertTrue(backend.abortedSessions.isEmpty())
        }

    @Test
    fun `reasoning variant and fast mode switches preserve the conversation and repeated switches keep identity`() =
        runTest(dispatcher) {
            val backend = ModelConfigTestBackend()
            val store = SessionEffortRepository(InMemorySharedPreferences())
            val drafts = ModelConfigTestDraftStore()
            val catalogue = catalogueFor(backend.id)
            val viewModel =
                ChatViewModel(
                    backend = backend,
                    eventFlow = backend.events,
                    effortStore = store,
                    draftRepo = drafts,
                    runtimeCatalogue = { catalogue },
                    initialCodexFastMode = false,
                )
            advanceUntilIdle()
            openLoadedChat(backend, viewModel)
            viewModel.saveDraft("s1", "keep this draft")
            viewModel.addAttachment(PromptAttachment("notes.txt", "text/plain", "", "/workspace/demo/notes.txt"))
            val before = viewModel.uiState.value

            viewModel.selectConfiguration(
                providerId = "p",
                modelId = "m1",
                agentId = "build",
                contextLimit = 128_000L,
                fastServiceTier = "priority",
                fastDescription = "Fast tier",
                fromPreferences = false,
            )
            assertConversationPreserved(before, viewModel.uiState.value)
            viewModel.selectVariant("high", "p", "m1")
            assertConversationPreserved(before, viewModel.uiState.value)
            viewModel.setFastMode(true)
            assertConversationPreserved(before, viewModel.uiState.value)

            viewModel.selectConfiguration(
                providerId = "p",
                modelId = "m2",
                agentId = "build",
                contextLimit = 128_000L,
                fastServiceTier = "priority",
                fastDescription = "Fast tier",
                fromPreferences = false,
            )
            assertConversationPreserved(before, viewModel.uiState.value)
            viewModel.selectVariant(null, "p", "m2")
            viewModel.setFastMode(false)
            assertConversationPreserved(before, viewModel.uiState.value)

            repeat(3) { index ->
                val target = if (index % 2 == 0) "m1" else "m2"
                val variant = if (index % 2 == 0) "low" else "high"
                val result =
                    viewModel.applyModelConfiguration(
                        V1ChatModelConfig(
                            providerId = "p",
                            modelId = target,
                            agentId = "build",
                            contextLimit = 128_000L,
                            fastServiceTier = "priority",
                            fastDescription = "Fast tier",
                            variant = variant,
                            fastMode = index % 2 == 0,
                        ),
                    )
                assertTrue(result.isSuccess)
                assertConversationPreserved(before, viewModel.uiState.value)
                assertEquals(target, viewModel.uiState.value.selectedModelId)
                assertEquals(variant, viewModel.uiState.value.selectedVariant)
            }
            assertEquals("keep this draft", viewModel.loadDraft("s1")?.text)
            assertEquals(1, viewModel.uiState.value.attachments.size)
            assertTrue(backend.createdSessions.isEmpty())
        }

    @Test
    fun `switching model while running is rejected and leaves the in-flight task and config untouched`() =
        runTest(dispatcher) {
            val backend = ModelConfigTestBackend()
            val store = SessionEffortRepository(InMemorySharedPreferences())
            val catalogue = catalogueFor(backend.id)
            val viewModel =
                ChatViewModel(
                    backend = backend,
                    eventFlow = backend.events,
                    effortStore = store,
                    runtimeCatalogue = { catalogue },
                    initialCodexFastMode = false,
                )
            advanceUntilIdle()
            viewModel.selectConfiguration(
                providerId = "p",
                modelId = "m1",
                agentId = "build",
                contextLimit = 128_000L,
                fastServiceTier = "priority",
                fastDescription = "Fast tier",
                fromPreferences = false,
            )
            viewModel.selectVariant("low", "p", "m1")
            viewModel.setFastMode(false)
            val gate = CompletableDeferred<Unit>()
            backend.sendGate = gate
            viewModel.sendMessage("hello")
            runCurrent()
            val running = viewModel.uiState.value
            assertTrue(running.isRunning)
            assertNotNull(running.sessionId)
            val sessionId = requireNotNull(running.sessionId)
            val sessionEffortBefore = store.load(backend.id, sessionId)
            val runtimeMemoryBefore = store.loadRuntime(backend.id)

            val result =
                viewModel.applyModelConfiguration(
                    V1ChatModelConfig(
                        providerId = "p",
                        modelId = "m2",
                        agentId = "build",
                        variant = "high",
                        fastServiceTier = "priority",
                        fastDescription = "Fast tier",
                        fastMode = true,
                    ),
                )

            assertTrue(result.isFailure)
            assertEquals("当前回复生成中，请完成后切换模型", result.exceptionOrNull()?.message)
            assertEquals(running, viewModel.uiState.value)
            assertEquals(sessionEffortBefore, store.load(backend.id, sessionId))
            assertEquals(runtimeMemoryBefore, store.loadRuntime(backend.id))
            assertEquals(1, backend.createSessionCalls)
            assertTrue(backend.abortedSessions.isEmpty())

            gate.complete(Unit)
            runCurrent()
            backend.events.emit(OpenCodeEvent.SessionIdle(sessionId))
            advanceUntilIdle()

            val request = backend.sentPrompts.single().second
            assertEquals("m1", request.modelId)
            assertEquals("low", request.variant)
            assertEquals("default", request.serviceTier)
        }

    @Test
    fun `failed validation keeps the previous configuration persistence and conversation intact`() =
        runTest(dispatcher) {
            val backend = ModelConfigTestBackend()
            val store = SessionEffortRepository(InMemorySharedPreferences())
            val catalogue = catalogueFor(backend.id)
            var autoAccept = false
            val autoAcceptChanges = mutableListOf<Boolean>()
            val viewModel =
                ChatViewModel(
                    backend = backend,
                    eventFlow = backend.events,
                    effortStore = store,
                    runtimeCatalogue = { catalogue },
                    shouldAutoAccept = { autoAccept },
                    onAutoAcceptPermissionsChanged = {
                        autoAccept = it
                        autoAcceptChanges += it
                    },
                    initialCodexFastMode = false,
                )
            advanceUntilIdle()
            openLoadedChat(backend, viewModel)
            val initial =
                viewModel.applyModelConfiguration(
                    V1ChatModelConfig(
                        providerId = "p",
                        modelId = "m2",
                        agentId = "build",
                        variant = "high",
                        fastServiceTier = "priority",
                        fastDescription = "Fast tier",
                        fastMode = true,
                    ),
                )
            assertTrue(initial.isSuccess)
            val before = viewModel.uiState.value
            val sessionEffortBefore = store.load(backend.id, "s1")
            val runtimeMemoryBefore = store.loadRuntime(backend.id)
            autoAcceptChanges.clear()

            val invalidVariant =
                viewModel.applyModelConfiguration(
                    V1ChatModelConfig(
                        providerId = "p",
                        modelId = "m2",
                        agentId = "build",
                        variant = "ultra",
                        fastServiceTier = "priority",
                        fastMode = false,
                        autoAcceptPermissions = true,
                    ),
                )
            val missingModel =
                viewModel.applyModelConfiguration(
                    V1ChatModelConfig(
                        providerId = "p",
                        modelId = "ghost",
                        autoAcceptPermissions = true,
                    ),
                )

            assertTrue(invalidVariant.isFailure)
            assertTrue(missingModel.isFailure)
            assertEquals(before, viewModel.uiState.value)
            assertEquals(sessionEffortBefore, store.load(backend.id, "s1"))
            assertEquals(runtimeMemoryBefore, store.loadRuntime(backend.id))
            assertFalse(autoAccept)
            assertTrue(autoAcceptChanges.isEmpty())
            assertTrue(backend.createdSessions.isEmpty())
        }

    @Test
    fun `failed persistence callback rolls back state effort runtime memory and callbacks`() =
        runTest(dispatcher) {
            val backend = ModelConfigTestBackend()
            val store = SessionEffortRepository(InMemorySharedPreferences())
            val catalogue = catalogueFor(backend.id)
            var autoAccept = false
            val fastChanges = mutableListOf<Boolean?>()
            val autoAcceptChanges = mutableListOf<Boolean>()
            val viewModel =
                ChatViewModel(
                    backend = backend,
                    eventFlow = backend.events,
                    effortStore = store,
                    runtimeCatalogue = { catalogue },
                    shouldAutoAccept = { autoAccept },
                    onCodexFastModeChanged = { fastChanges += it },
                    onAutoAcceptPermissionsChanged = { enabled ->
                        autoAcceptChanges += enabled
                        if (enabled) throw IllegalStateException("preference write failed")
                        autoAccept = enabled
                    },
                    initialCodexFastMode = false,
                )
            advanceUntilIdle()
            openLoadedChat(backend, viewModel)
            val initial =
                viewModel.applyModelConfiguration(
                    V1ChatModelConfig(
                        providerId = "p",
                        modelId = "m1",
                        agentId = "build",
                        variant = "low",
                        fastServiceTier = "priority",
                        fastDescription = "Fast tier",
                        fastMode = false,
                    ),
                )
            assertTrue(initial.isSuccess)
            fastChanges.clear()
            val before = viewModel.uiState.value
            val sessionEffortBefore = store.load(backend.id, "s1")
            val runtimeMemoryBefore = store.loadRuntime(backend.id)

            val result =
                viewModel.applyModelConfiguration(
                    V1ChatModelConfig(
                        providerId = "p",
                        modelId = "m2",
                        agentId = "build",
                        variant = "high",
                        fastServiceTier = "priority",
                        fastDescription = "Fast tier",
                        fastMode = true,
                        autoAcceptPermissions = true,
                    ),
                )

            assertTrue(result.isFailure)
            assertEquals("preference write failed", result.exceptionOrNull()?.message)
            assertEquals(before, viewModel.uiState.value)
            assertEquals(sessionEffortBefore, store.load(backend.id, "s1"))
            assertEquals(runtimeMemoryBefore, store.loadRuntime(backend.id))
            assertFalse(autoAccept)
            assertEquals(listOf<Boolean?>(true, false), fastChanges)
            assertEquals(listOf(true, false), autoAcceptChanges)
            assertTrue(backend.createdSessions.isEmpty())
        }

    @Test
    fun `continueFrom carries draft attachments and handoff context into the next send`() =
        runTest(dispatcher) {
            val backend = ModelConfigTestBackend()
            val drafts = ModelConfigTestDraftStore()
            val viewModel =
                ChatViewModel(
                    backend = backend,
                    eventFlow = backend.events,
                    draftRepo = drafts,
                )
            advanceUntilIdle()
            val attachment =
                PromptAttachment(
                    filename = "photo.jpg",
                    mime = "image/jpeg",
                    url = "data:image/jpeg;base64,AAAA",
                    workspacePath = "/workspace/photo.jpg",
                )
            val continuation =
                ChatContinuation(
                    messages =
                        listOf(
                            ChatMessage(
                                id = "u1",
                                isUser = true,
                                parts = listOf(ChatPart.Text("p1", "Plan the feature")),
                                timestamp = 1,
                            ),
                        ),
                    sourceLabel = "Codex",
                    title = "Feature plan",
                    directory = "/repo",
                    draft = "follow up question",
                    attachments = listOf(attachment),
                )

            viewModel.continueFrom(continuation)

            val state = viewModel.uiState.value
            assertEquals("Feature plan", state.sessionTitle)
            assertEquals("/repo", state.selectedWorkspacePath)
            assertEquals("follow up question", state.restoredDraft)
            assertEquals(listOf(attachment), state.attachments)
            assertFalse(viewModel.uiState.value.isRunning)

            viewModel.consumeRestoredDraft()
            assertNull(viewModel.uiState.value.restoredDraft)
            viewModel.sendMessage("Implement it")
            runCurrent()
            backend.events.emit(OpenCodeEvent.SessionIdle(requireNotNull(viewModel.uiState.value.sessionId)))
            advanceUntilIdle()

            val request = backend.sentPrompts.single().second
            assertTrue(request.text.startsWith("[MCode handoff context · Codex]"))
            assertTrue(request.text.contains("Implement it"))
            assertEquals("photo.jpg", request.attachments.single().filename)
            assertEquals("data:image/jpeg;base64,AAAA", request.attachments.single().url)
            assertNull(request.attachments.single().workspacePath)
        }

    @Test
    fun `continuity store keeps carried attachment workspace paths across reopen`() =
        runTest(dispatcher) {
            val backend = ModelConfigTestBackend()
            val store = ModelConfigTestContinuityStore()
            val viewModel =
                ChatViewModel(
                    backend = backend,
                    eventFlow = backend.events,
                    continuityStore = store,
                )
            advanceUntilIdle()
            val attachment =
                PromptAttachment(
                    filename = "report.pdf",
                    mime = "application/pdf",
                    url = "",
                    workspacePath = "/workspace/report.pdf",
                )
            viewModel.continueFrom(
                ChatContinuation(
                    messages =
                        listOf(
                            ChatMessage(
                                id = "u1",
                                isUser = true,
                                parts = listOf(ChatPart.Text("p1", "read the report")),
                                attachments = listOf(attachment),
                                timestamp = 1,
                            ),
                        ),
                    sourceLabel = "OpenCode",
                    title = "Report",
                    directory = "/workspace",
                ),
            )
            viewModel.sendMessage("next step")
            runCurrent()
            val created = viewModel.uiState.value.sessionId
            assertNotNull(created)
            val record = requireNotNull(store.load(backend.id, requireNotNull(created)))
            assertEquals("/workspace/report.pdf", record.messages.single().attachments.single().workspacePath)

            backend.historyMessages =
                listOf(modelConfigTestMessage("next", "user", "next step", created = 2, completed = 3))
            backend.events.emit(OpenCodeEvent.SessionIdle(requireNotNull(created)))
            advanceUntilIdle()

            val reopened =
                ChatViewModel(
                    backend = backend,
                    eventFlow = backend.events,
                    continuityStore = store,
                )
            advanceUntilIdle()
            reopened.openSession(requireNotNull(created), title = "Report", directory = "/workspace")
            advanceUntilIdle()

            val carried = reopened.uiState.value.messages.first { it.isUser && it.text == "read the report" }
            assertEquals("/workspace/report.pdf", carried.attachments.single().workspacePath)
        }
}
