package com.movn.mcode.v1.chat

import com.yugahashimoto.andcode.core.api.OpenCodeAgent
import com.yugahashimoto.andcode.core.api.OpenCodeEvent
import com.yugahashimoto.andcode.core.api.OpenCodeModel
import com.yugahashimoto.andcode.core.api.OpenCodeModelLimit
import com.yugahashimoto.andcode.core.api.OpenCodeProvider
import com.yugahashimoto.andcode.core.api.OpenCodeSession
import com.yugahashimoto.andcode.core.api.OpenCodeTime
import com.yugahashimoto.andcode.core.api.PromptAttachment
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import com.yugahashimoto.andcode.data.repository.PreviewCatalog
import com.yugahashimoto.andcode.data.security.InMemorySharedPreferences
import com.yugahashimoto.andcode.data.settings.RuntimeSelectionMemory
import com.yugahashimoto.andcode.data.settings.SessionChainTracker
import com.yugahashimoto.andcode.data.settings.SessionEffort
import com.yugahashimoto.andcode.data.settings.SessionEffortRepository
import com.yugahashimoto.andcode.feature.chat.ChatViewModel
import com.yugahashimoto.andcode.feature.chat.ModelConfigTestBackend
import com.yugahashimoto.andcode.feature.chat.ModelConfigTestContinuityStore
import com.yugahashimoto.andcode.feature.chat.ModelConfigTestDraftStore
import com.yugahashimoto.andcode.feature.chat.RuntimeModelCatalogue
import com.yugahashimoto.andcode.feature.chat.V1ChatModelConfig
import com.yugahashimoto.andcode.feature.chat.modelConfigTestMessage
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
class V1ChatSessionControllerTest {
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
    ): OpenCodeModel =
        OpenCodeModel(
            id = id,
            limit = OpenCodeModelLimit(context = 128_000L, output = 8_000L),
            variants = variants.associateWith { JsonPrimitive(it) },
            codexFastServiceTier = "priority",
            codexFastDescription = "Fast tier",
        )

    private fun preview(runtimeId: String): PreviewCatalog =
        PreviewCatalog(
            runtimeId = runtimeId,
            providers =
                ProviderCatalog(
                    all =
                        listOf(
                            OpenCodeProvider(
                                "p",
                                "Provider",
                                models = listOf(model("m1"), model("m2")).associateBy { it.id },
                            ),
                        ),
                    connected = listOf("p"),
                ),
            agents =
                listOf(
                    OpenCodeAgent("build", mode = "primary"),
                    OpenCodeAgent("plan", mode = "primary"),
                ),
            providersLoaded = true,
            agentsLoaded = true,
        )

    private fun catalogueFor(runtimeId: String): RuntimeModelCatalogue =
        RuntimeModelCatalogue(
            runtimeId = runtimeId,
            providers = preview(runtimeId).providers,
            isRefreshing = false,
        )

    private fun attachment(name: String = "notes.txt") =
        PromptAttachment(
            filename = name,
            mime = "text/plain",
            url = "",
            workspacePath = "/workspace/repo/$name",
        )

    private fun seedConversation(
        backend: ModelConfigTestBackend,
        viewModel: ChatViewModel,
        sessionId: String,
        title: String = "Feature plan",
        directory: String = "/workspace/repo",
    ) {
        backend.sessionsById[sessionId] =
            OpenCodeSession(
                id = sessionId,
                title = title,
                directory = directory,
                time = OpenCodeTime(created = 1),
            )
        backend.historyMessages =
            listOf(
                modelConfigTestMessage("u1", "user", "Plan the feature", created = 1),
                modelConfigTestMessage("a1", "assistant", "Here is the plan.", created = 2, completed = 3),
            )
        viewModel.selectWorkspace(directory)
        viewModel.openSession(sessionId, title = title, directory = directory)
    }

    @Test
    fun `cross runtime confirmation queues handoff and supersedes the old session only on first send`() =
        runTest(dispatcher) {
            val originId = "origin-${System.nanoTime()}"
            val backendA = ModelConfigTestBackend(id = "runtime-a")
            val backendB = ModelConfigTestBackend(id = "runtime-b")
            val effortStore = SessionEffortRepository(InMemorySharedPreferences())
            val drafts = ModelConfigTestDraftStore()
            val continuity = ModelConfigTestContinuityStore()
            val source =
                ChatViewModel(
                    backend = backendA,
                    eventFlow = backendA.events,
                    effortStore = effortStore,
                    draftRepo = drafts,
                    continuityStore = continuity,
                    runtimeCatalogue = { catalogueFor(backendA.id) },
                )
            advanceUntilIdle()
            seedConversation(backendA, source, originId)
            advanceUntilIdle()
            source.saveDraft(originId, "typed next")
            val pendingAttachment = attachment()
            source.addAttachment(pendingAttachment)

            val previewed = mutableListOf<String>()
            val controller =
                V1ChatSessionController(
                    previewLoader = { runtimeId ->
                        previewed += runtimeId
                        Result.success(preview(runtimeId))
                    },
                    draftStore = drafts,
                    runtimeLabel = { runtimeId -> if (runtimeId == "runtime-a") "Agent A" else "Agent B" },
                    initialRuntimeId = backendA.id,
                    initialConfig = V1ChatModelConfig(providerId = "p", modelId = "m1", agentId = "build"),
                )
            controller.syncCommitted(backendA.id, V1ChatModelConfig(providerId = "p", modelId = "m1", agentId = "build"))
            controller.beginPicker()
            controller.chooseRuntime(backendB.id)
            val targetConfig =
                V1ChatModelConfig(
                    providerId = "p",
                    modelId = "m2",
                    agentId = "plan",
                    variant = "high",
                    fastServiceTier = "priority",
                    fastDescription = "Fast tier",
                    fastMode = true,
                    autoAcceptPermissions = true,
                )
            controller.chooseConfig(targetConfig)

            val selected = mutableListOf<String>()
            val confirmation =
                controller.confirm(
                    chatViewModel = source,
                    switchRuntime = {
                        selected += it
                        true
                    },
                    draftText = "typed next",
                )

            assertTrue(confirmation is V1ChatConfirmationResult.Switched)
            assertEquals(listOf(backendB.id), selected)
            assertEquals(listOf(backendB.id), previewed)
            val pending = controller.pendingContinuation(backendB.id)
            assertNotNull(pending)
            assertEquals(originId, pending!!.continuation.sourceSessionId)
            assertEquals(backendA.id, pending.continuation.sourceRuntimeId)
            assertEquals("Agent A", pending.continuation.sourceLabel)
            assertEquals("Feature plan", pending.continuation.title)
            assertEquals("/workspace/repo", pending.continuation.directory)
            assertEquals(listOf(originId), pending.continuation.supersededSessions.map { it.sessionId })
            assertEquals("typed next", pending.continuation.draft)
            assertEquals(listOf(pendingAttachment), pending.continuation.attachments)
            assertEquals(targetConfig.normalized(), pending.config)
            assertEquals("Feature plan", source.uiState.value.sessionTitle)
            assertEquals(originId, source.uiState.value.sessionId)
            assertFalse(originId in SessionChainTracker.supersededIds.value)
            assertTrue(backendA.deletedSessions.isEmpty())

            val targetBackend = backendB
            var autoAccept: Boolean? = null
            val target =
                ChatViewModel(
                    backend = targetBackend,
                    eventFlow = targetBackend.events,
                    effortStore = effortStore,
                    draftRepo = drafts,
                    continuityStore = continuity,
                    runtimeCatalogue = { catalogueFor(targetBackend.id) },
                    onAutoAcceptPermissionsChanged = { autoAccept = it },
                )
            advanceUntilIdle()
            val applied = controller.consumeAndApply(backendB.id, target)

            assertTrue(applied is V1ChatConfirmationResult.Applied)
            assertEquals(true, autoAccept)
            assertNull(controller.pendingContinuation(backendB.id))
            val carried = target.uiState.value
            assertNull(carried.sessionId)
            assertEquals(listOf("Plan the feature", "Here is the plan."), carried.messages.map { it.text })
            assertEquals("Feature plan", carried.sessionTitle)
            assertEquals("/workspace/repo", carried.selectedWorkspacePath)
            assertEquals("typed next", carried.restoredDraft)
            assertEquals(listOf(pendingAttachment), carried.attachments)
            assertEquals("p", carried.selectedProviderId)
            assertEquals("m2", carried.selectedModelId)
            assertEquals("plan", carried.selectedAgentId)
            assertEquals("high", carried.selectedVariant)
            assertTrue(carried.fastModeAvailable)
            assertTrue(carried.fastModeEnabled)
            assertEquals("Fast tier", carried.fastModeDescription)
            assertEquals(RuntimeSelectionMemory("p", "m2", "high", fastMode = true), effortStore.loadRuntime(backendB.id))
            // Carried configuration only becomes a session effort once the target session exists.
            assertNull(effortStore.load(backendB.id, "session-1"))
            assertFalse(originId in SessionChainTracker.supersededIds.value)

            val previousDeleteHook = SessionChainTracker.onDeleteSuperseded
            SessionChainTracker.onDeleteSuperseded = { runtimeId, sessionId ->
                if (runtimeId == backendA.id) backendA.deleteSession(sessionId)
            }
            try {
                target.sendMessage("continue")
                runCurrent()

                assertTrue(originId in SessionChainTracker.supersededIds.value)
                assertEquals(listOf(originId), backendA.deletedSessions)
                val request = backendB.sentPrompts.single().second
                assertTrue(request.text.startsWith("[MCode handoff context · Agent A]"))
                assertTrue(request.text.contains("continue"))
                assertEquals("session-1", target.uiState.value.sessionId)
                assertNull(target.uiState.value.restoredDraft)
                backendB.events.emit(OpenCodeEvent.SessionIdle("session-1"))
                advanceUntilIdle()
            } finally {
                SessionChainTracker.onDeleteSuperseded = previousDeleteHook
                SessionChainTracker.forget(originId)
            }
        }

    @Test
    fun `sequential switches before the first send keep every origin session and the original handoff label`() =
        runTest(dispatcher) {
            val originId = "origin-chain-${System.nanoTime()}"
            val backendA = ModelConfigTestBackend(id = "runtime-a")
            val backendB = ModelConfigTestBackend(id = "runtime-b")
            val backendC = ModelConfigTestBackend(id = "runtime-c")
            val effortStore = SessionEffortRepository(InMemorySharedPreferences())
            val continuity = ModelConfigTestContinuityStore()
            val source =
                ChatViewModel(
                    backend = backendA,
                    eventFlow = backendA.events,
                    effortStore = effortStore,
                    continuityStore = continuity,
                    runtimeCatalogue = { catalogueFor(backendA.id) },
                )
            advanceUntilIdle()
            seedConversation(backendA, source, originId)
            advanceUntilIdle()

            val controller =
                V1ChatSessionController(
                    previewLoader = { runtimeId -> Result.success(preview(runtimeId)) },
                    runtimeLabel = { runtimeId ->
                        when (runtimeId) {
                            "runtime-a" -> "Agent A"
                            "runtime-b" -> "Agent B"
                            else -> "Agent C"
                        }
                    },
                    initialRuntimeId = backendA.id,
                )
            controller.beginPicker(backendA.id, V1ChatModelConfig("p", "m1", "build"))
            controller.chooseRuntime(backendB.id)
            controller.chooseConfig(V1ChatModelConfig("p", "m2", "plan", variant = "high"))
            val first = controller.confirm(source, switchRuntime = { true })
            assertTrue(first is V1ChatConfirmationResult.Switched)

            val middleBackend = backendB
            val middle =
                ChatViewModel(
                    backend = middleBackend,
                    eventFlow = middleBackend.events,
                    effortStore = effortStore,
                    continuityStore = continuity,
                    runtimeCatalogue = { catalogueFor(middleBackend.id) },
                )
            advanceUntilIdle()
            assertTrue(controller.consumeAndApply(backendB.id, middle) is V1ChatConfirmationResult.Applied)
            assertEquals(listOf(originId), middle.pendingSupersededSessions().map { it.sessionId })

            controller.beginPicker(backendB.id, V1ChatModelConfig("p", "m2", "plan", variant = "high"))
            controller.chooseRuntime(backendC.id)
            controller.chooseConfig(V1ChatModelConfig("p", "m1", "build", variant = "low"))
            val second = controller.confirm(middle, switchRuntime = { true })
            assertTrue(second is V1ChatConfirmationResult.Switched)
            val pendingC = controller.pendingContinuation(backendC.id)
            assertNotNull(pendingC)
            assertEquals(listOf(originId), pendingC!!.continuation.supersededSessions.map { it.sessionId })
            assertEquals("Agent A", pendingC.continuation.sourceLabel)
            assertEquals(listOf("Plan the feature", "Here is the plan."), pendingC.continuation.messages.map { it.text })
            assertNull(pendingC.continuation.sourceSessionId)

            val lastBackend = backendC
            val last =
                ChatViewModel(
                    backend = lastBackend,
                    eventFlow = lastBackend.events,
                    effortStore = effortStore,
                    continuityStore = continuity,
                    runtimeCatalogue = { catalogueFor(lastBackend.id) },
                )
            advanceUntilIdle()
            assertTrue(controller.consumeAndApply(backendC.id, last) is V1ChatConfirmationResult.Applied)

            val previousDeleteHook = SessionChainTracker.onDeleteSuperseded
            SessionChainTracker.onDeleteSuperseded = { runtimeId, sessionId ->
                if (runtimeId == backendA.id) backendA.deleteSession(sessionId)
            }
            try {
                last.sendMessage("continue on C")
                runCurrent()

                assertTrue(originId in SessionChainTracker.supersededIds.value)
                assertEquals(listOf(originId), backendA.deletedSessions)
                assertEquals(1, backendC.createdSessions.size)
                assertTrue(backendB.createdSessions.isEmpty())
                val request = backendC.sentPrompts.single().second
                assertTrue(request.text.startsWith("[MCode handoff context · Agent A]"))
                assertTrue(request.text.endsWith("continue on C"))
                backendC.events.emit(OpenCodeEvent.SessionIdle("session-1"))
                advanceUntilIdle()
            } finally {
                SessionChainTracker.onDeleteSuperseded = previousDeleteHook
                SessionChainTracker.forget(originId)
            }
        }

    @Test
    fun `cancelling a staged picker changes nothing`() =
        runTest(dispatcher) {
            val backend = ModelConfigTestBackend()
            val source = ChatViewModel(backend, eventFlow = backend.events, runtimeCatalogue = { catalogueFor(backend.id) })
            advanceUntilIdle()
            seedConversation(backend, source, "s1")
            advanceUntilIdle()
            val committed = V1ChatModelConfig(providerId = "p", modelId = "m1", agentId = "build", variant = "low")
            val controller =
                V1ChatSessionController(
                    previewLoader = { Result.success(preview(it)) },
                    initialRuntimeId = backend.id,
                    initialConfig = committed,
                )
            controller.refreshPreview(backend.id)
            controller.beginPicker()
            controller.chooseConfig(V1ChatModelConfig(providerId = "p", modelId = "m2", variant = "high", fastMode = true))
            val stateBeforeCancel = source.uiState.value
            val controllerBefore = controller.state.value

            controller.cancelPicker()

            val controllerAfter = controller.state.value
            assertNull(controllerAfter.draft)
            assertNull(controllerAfter.lastResult)
            assertEquals(controllerBefore.committedRuntimeId, controllerAfter.committedRuntimeId)
            assertEquals(controllerBefore.committedConfig, controllerAfter.committedConfig)
            assertEquals(controllerBefore.pendingContinuations, controllerAfter.pendingContinuations)
            assertEquals(controllerBefore.previews, controllerAfter.previews)
            assertEquals(stateBeforeCancel, source.uiState.value)
        }

    @Test
    fun `confirming a switch while a reply is running is rejected without touching the task`() =
        runTest(dispatcher) {
            val backendA = ModelConfigTestBackend(id = "runtime-a")
            val backendB = ModelConfigTestBackend(id = "runtime-b")
            val effortStore = SessionEffortRepository(InMemorySharedPreferences())
            val source =
                ChatViewModel(
                    backend = backendA,
                    eventFlow = backendA.events,
                    effortStore = effortStore,
                    runtimeCatalogue = { catalogueFor(backendA.id) },
                )
            advanceUntilIdle()
            source.selectConfiguration(
                providerId = "p",
                modelId = "m1",
                agentId = "build",
                contextLimit = 128_000L,
                fastServiceTier = "priority",
                fastDescription = "Fast tier",
                fromPreferences = false,
            )
            source.selectVariant("low", "p", "m1")
            source.setFastMode(false)
            val gate = CompletableDeferred<Unit>()
            backendA.sendGate = gate
            source.sendMessage("hello")
            runCurrent()
            val running = source.uiState.value
            assertTrue(running.isRunning)
            val sessionId = requireNotNull(running.sessionId)
            val sessionEffort = effortStore.load(backendA.id, sessionId)
            val runtimeMemory = effortStore.loadRuntime(backendA.id)
            var previewCalls = 0
            val controller =
                V1ChatSessionController(
                    previewLoader = {
                        previewCalls++
                        Result.success(preview(it))
                    },
                    initialRuntimeId = backendA.id,
                    initialConfig = V1ChatModelConfig("p", "m1", "build", variant = "low"),
                )
            controller.beginPicker()
            controller.chooseRuntime(backendB.id)
            controller.chooseConfig(V1ChatModelConfig("p", "m2", "plan", variant = "high"))
            val switchCalls = mutableListOf<String>()

            val result =
                controller.confirm(
                    chatViewModel = source,
                    switchRuntime = {
                        switchCalls += it
                        true
                    },
                )

            assertTrue(result is V1ChatConfirmationResult.Failed)
            assertEquals("当前回复生成中，请完成后切换模型", (result as V1ChatConfirmationResult.Failed).message)
            assertEquals(running, source.uiState.value)
            assertEquals(sessionEffort, effortStore.load(backendA.id, sessionId))
            assertEquals(runtimeMemory, effortStore.loadRuntime(backendA.id))
            assertTrue(switchCalls.isEmpty())
            assertTrue(controller.state.value.pendingContinuations.isEmpty())
            assertEquals(backendA.id, controller.state.value.committedRuntimeId)
            assertEquals(0, previewCalls)
            assertTrue(backendA.abortedSessions.isEmpty())
            assertEquals(1, backendA.createSessionCalls)

            gate.complete(Unit)
            runCurrent()
            backendA.events.emit(OpenCodeEvent.SessionIdle(sessionId))
            advanceUntilIdle()

            val request = backendA.sentPrompts.single().second
            assertEquals("m1", request.modelId)
            assertEquals("low", request.variant)
            assertEquals("default", request.serviceTier)
        }

    @Test
    fun `failed same and cross runtime confirmation keeps committed config and conversation intact`() =
        runTest(dispatcher) {
            val backendA = ModelConfigTestBackend(id = "runtime-a")
            val backendB = ModelConfigTestBackend(id = "runtime-b")
            val source = ChatViewModel(backendA, eventFlow = backendA.events, runtimeCatalogue = { catalogueFor(backendA.id) })
            advanceUntilIdle()
            seedConversation(backendA, source, "s1")
            advanceUntilIdle()
            val initial = V1ChatModelConfig(providerId = "p", modelId = "m1", agentId = "build", variant = "low")
            val controller =
                V1ChatSessionController(
                    previewLoader = { Result.success(preview(it)) },
                    initialRuntimeId = backendA.id,
                    initialConfig = initial,
                )
            val stateBefore = source.uiState.value
            val switchCalls = mutableListOf<String>()

            controller.beginPicker()
            controller.chooseConfig(V1ChatModelConfig(providerId = "p", modelId = "ghost", agentId = "build"))
            val sameRuntime = controller.confirm(source, switchRuntime = { switchCalls += it; true })
            assertTrue(sameRuntime is V1ChatConfirmationResult.Failed)
            assertEquals(stateBefore, source.uiState.value)
            assertEquals(initial, controller.state.value.committedConfig)
            assertEquals(backendA.id, controller.state.value.committedRuntimeId)
            assertTrue(controller.state.value.pendingContinuations.isEmpty())
            assertTrue(switchCalls.isEmpty())

            controller.beginPicker()
            controller.chooseRuntime(backendB.id)
            controller.chooseConfig(V1ChatModelConfig(providerId = "p", modelId = "ghost", agentId = "build"))
            val crossRuntime = controller.confirm(source, switchRuntime = { switchCalls += it; true })
            assertTrue(crossRuntime is V1ChatConfirmationResult.Failed)
            assertEquals(stateBefore, source.uiState.value)
            assertEquals(initial, controller.state.value.committedConfig)
            assertEquals(backendA.id, controller.state.value.committedRuntimeId)
            assertTrue(controller.state.value.pendingContinuations.isEmpty())
            assertTrue(switchCalls.isEmpty())
        }

    @Test
    fun `failed switch callback rolls back the pending continuation and committed state`() =
        runTest(dispatcher) {
            val backendA = ModelConfigTestBackend(id = "runtime-a")
            val backendB = ModelConfigTestBackend(id = "runtime-b")
            val source = ChatViewModel(backendA, eventFlow = backendA.events, runtimeCatalogue = { catalogueFor(backendA.id) })
            advanceUntilIdle()
            seedConversation(backendA, source, "s1")
            advanceUntilIdle()
            val initial = V1ChatModelConfig(providerId = "p", modelId = "m1", agentId = "build", variant = "low")
            val controller =
                V1ChatSessionController(
                    previewLoader = { Result.success(preview(it)) },
                    initialRuntimeId = backendA.id,
                    initialConfig = initial,
                )
            val stateBefore = source.uiState.value
            controller.beginPicker()
            controller.chooseRuntime(backendB.id)
            controller.chooseConfig(V1ChatModelConfig(providerId = "p", modelId = "m2", agentId = "plan", variant = "high"))

            val result = controller.confirm(source, switchRuntime = { false })

            assertTrue(result is V1ChatConfirmationResult.Failed)
            assertEquals("无法切换运行环境", (result as V1ChatConfirmationResult.Failed).message)
            assertEquals(stateBefore, source.uiState.value)
            assertEquals(initial, controller.state.value.committedConfig)
            assertEquals(backendA.id, controller.state.value.committedRuntimeId)
            assertTrue(controller.state.value.pendingContinuations.isEmpty())
            assertNotNull(controller.state.value.draft)
        }

    @Test
    fun `preview failure is exposed and never switches or mutates the active chat`() =
        runTest(dispatcher) {
            val backendA = ModelConfigTestBackend(id = "runtime-a")
            val source = ChatViewModel(backendA, eventFlow = backendA.events, runtimeCatalogue = { catalogueFor(backendA.id) })
            advanceUntilIdle()
            seedConversation(backendA, source, "s1")
            advanceUntilIdle()
            var failPreview = false
            val controller =
                V1ChatSessionController(
                    previewLoader = { runtimeId ->
                        if (failPreview) {
                            Result.failure(IllegalStateException("preview offline"))
                        } else {
                            Result.success(preview(runtimeId))
                        }
                    },
                    runtimeLabel = { it },
                    initialRuntimeId = backendA.id,
                    initialConfig = V1ChatModelConfig("p", "m1", "build", variant = "low"),
                )
            assertTrue(controller.refreshPreview("runtime-b").isSuccess)
            assertNotNull(controller.previewFor("runtime-b")?.providers?.all?.singleOrNull())
            val stateBefore = source.uiState.value
            val committedBefore = controller.state.value.committedConfig
            failPreview = true

            val refresh = controller.refreshPreview("runtime-b")
            assertTrue(refresh.isFailure)
            val failedPreview = controller.previewFor("runtime-b")
            assertNotNull(failedPreview)
            assertEquals("preview offline", failedPreview?.error)
            assertNotNull("previous providers are retained on failure", failedPreview?.providers?.all?.singleOrNull())
            assertFalse(failedPreview?.providersLoading == true)
            assertEquals(stateBefore, source.uiState.value)
            assertEquals(committedBefore, controller.state.value.committedConfig)
            assertEquals(backendA.id, controller.state.value.committedRuntimeId)

            controller.beginPicker()
            controller.chooseRuntime("runtime-c")
            controller.chooseConfig(V1ChatModelConfig("p", "m1", "build"))
            val switchCalls = mutableListOf<String>()
            val confirm = controller.confirm(source, switchRuntime = { switchCalls += it; true })
            assertTrue(confirm is V1ChatConfirmationResult.Failed)
            assertEquals("preview offline", (confirm as V1ChatConfirmationResult.Failed).message)
            assertTrue(switchCalls.isEmpty())
            assertTrue(controller.state.value.pendingContinuations.isEmpty())
            assertEquals(stateBefore, source.uiState.value)
            assertEquals(backendA.id, controller.state.value.committedRuntimeId)
        }

    @Test
    fun `restart recovers the carried conversation from the persisted continuity record`() =
        runTest(dispatcher) {
            val originId = "origin-restart-${System.nanoTime()}"
            val backendA = ModelConfigTestBackend(id = "runtime-a")
            val backendB = ModelConfigTestBackend(id = "runtime-b")
            val continuity = ModelConfigTestContinuityStore()
            val effortStore = SessionEffortRepository(InMemorySharedPreferences())
            val source =
                ChatViewModel(
                    backend = backendA,
                    eventFlow = backendA.events,
                    effortStore = effortStore,
                    continuityStore = continuity,
                    runtimeCatalogue = { catalogueFor(backendA.id) },
                )
            advanceUntilIdle()
            seedConversation(backendA, source, originId)
            advanceUntilIdle()
            val controller =
                V1ChatSessionController(
                    previewLoader = { Result.success(preview(it)) },
                    runtimeLabel = { if (it == "runtime-a") "Agent A" else "Agent B" },
                    initialRuntimeId = backendA.id,
                    initialConfig = V1ChatModelConfig("p", "m1", "build"),
                )
            controller.beginPicker()
            controller.chooseRuntime(backendB.id)
            controller.chooseConfig(V1ChatModelConfig("p", "m2", "plan", variant = "high"))
            assertTrue(controller.confirm(source, switchRuntime = { true }) is V1ChatConfirmationResult.Switched)
            val targetBackend = backendB
            val target =
                ChatViewModel(
                    backend = targetBackend,
                    eventFlow = targetBackend.events,
                    effortStore = effortStore,
                    continuityStore = continuity,
                    runtimeCatalogue = { catalogueFor(targetBackend.id) },
                )
            advanceUntilIdle()
            assertTrue(controller.consumeAndApply(backendB.id, target) is V1ChatConfirmationResult.Applied)

            val deleteHook = SessionChainTracker.onDeleteSuperseded
            SessionChainTracker.onDeleteSuperseded = { _, _ -> }
            try {
                target.sendMessage("carry on")
                runCurrent()
                val sentText = backendB.sentPrompts.single().second.text
                backendB.events.emit(OpenCodeEvent.SessionIdle("session-1"))
                advanceUntilIdle()
                val createdSession = requireNotNull(target.uiState.value.sessionId)
                val record = continuity.load(backendB.id, createdSession)
                assertNotNull(record)
                assertEquals(true, record?.delivered)
                assertEquals(listOf("handoff:u1", "handoff:a1"), record?.messages?.map { it.id })

                // Simulate process restart: fresh ViewModels/controller, same persisted stores.
                backendB.historyMessages =
                    listOf(
                        modelConfigTestMessage("sent", "user", sentText, created = 10),
                        modelConfigTestMessage("reply", "assistant", "Done.", created = 11, completed = 12),
                    )
                val freshController =
                    V1ChatSessionController(
                        previewLoader = { Result.success(preview(it)) },
                        runtimeLabel = { if (it == "runtime-a") "Agent A" else "Agent B" },
                        initialRuntimeId = backendB.id,
                        initialConfig = V1ChatModelConfig("p", "m2", "plan", variant = "high"),
                    )
                val reopened =
                    ChatViewModel(
                        backend = backendB,
                        eventFlow = backendB.events,
                        effortStore = effortStore,
                        continuityStore = continuity,
                    )
                advanceUntilIdle()
                assertNull(freshController.pendingContinuation(backendB.id))
                reopened.openSession(createdSession, title = "Feature plan", directory = "/workspace/repo")
                advanceUntilIdle()

                assertEquals(
                    listOf("Plan the feature", "Here is the plan.", "carry on", "Done."),
                    reopened.uiState.value.messages.map { it.text },
                )
                assertEquals("m2", reopened.uiState.value.selectedModelId)
                assertEquals("high", reopened.uiState.value.selectedVariant)
            } finally {
                SessionChainTracker.onDeleteSuperseded = deleteHook
                SessionChainTracker.forget(originId)
            }
        }
}
