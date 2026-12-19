package com.yugahashimoto.andcode.feature.chat

import com.yugahashimoto.andcode.core.api.DeliveredFile
import com.yugahashimoto.andcode.core.api.FileChangeKind
import com.yugahashimoto.andcode.core.api.OpenCodeAgent
import com.yugahashimoto.andcode.core.api.OpenCodeEvent
import com.yugahashimoto.andcode.core.api.OpenCodeFileChange
import com.yugahashimoto.andcode.core.api.OpenCodeHealth
import com.yugahashimoto.andcode.core.api.OpenCodeMessage
import com.yugahashimoto.andcode.core.api.OpenCodeMessageInfo
import com.yugahashimoto.andcode.core.api.OpenCodePart
import com.yugahashimoto.andcode.core.api.OpenCodeSession
import com.yugahashimoto.andcode.core.api.OpenCodeTime
import com.yugahashimoto.andcode.core.api.PromptRequest
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import com.yugahashimoto.andcode.core.api.TurnFileChange
import com.yugahashimoto.andcode.data.artifacts.TurnArtifactsRecord
import com.yugahashimoto.andcode.data.artifacts.TurnArtifactsRepository
import com.yugahashimoto.andcode.runtime.BackendKind
import com.yugahashimoto.andcode.runtime.PermissionResponse
import com.yugahashimoto.andcode.runtime.RuntimeCapabilities
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.RuntimeType
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** End-to-end ViewModel behavior for per-turn change/delivery cards. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTurnArtifactsTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `artifacts stay hidden while streaming then aggregate persist and finalize on idle`() =
        runTest(dispatcher) {
            val repository = TurnArtifactsRepository(temp.root)
            val backend = FakeTarget()
            val viewModel =
                ChatViewModel(
                    backend = backend,
                    eventFlow = backend.events,
                    turnArtifactsRepository = repository,
                )
            runCurrent()
            viewModel.selectWorkspace("/workspace/demo")
            viewModel.sendMessage("produce report")
            runCurrent()
            assertEquals("s1", viewModel.uiState.value.sessionId)
            assertTrue(viewModel.uiState.value.isRunning)

            backend.events.emit(assistantTextPart("s1", "a1", "Done"))
            backend.events.emit(
                OpenCodeEvent.TurnFileChangesRecorded(
                    sessionId = "s1",
                    messageId = "a1",
                    callId = "call-1",
                    toolName = "write",
                    changes = listOf(change("/workspace/demo/report.md", "report.md", FileChangeKind.CREATED, 3, 0)),
                ),
            )
            backend.events.emit(
                OpenCodeEvent.TurnFileChangesRecorded(
                    sessionId = "s1",
                    messageId = "a1",
                    callId = "call-2",
                    toolName = "edit",
                    changes =
                        listOf(
                            change("/workspace/demo/report.md", "report.md", FileChangeKind.MODIFIED, 2, 1),
                            change("/workspace/demo/src/App.kt", "src/App.kt", FileChangeKind.MODIFIED, 5, 4),
                        ),
                ),
            )
            // The same completed tool part can be re-delivered; it must not double count.
            backend.events.emit(
                OpenCodeEvent.TurnFileChangesRecorded(
                    sessionId = "s1",
                    messageId = "a1",
                    callId = "call-2",
                    toolName = "edit",
                    changes =
                        listOf(
                            change("/workspace/demo/report.md", "report.md", FileChangeKind.MODIFIED, 2, 1),
                            change("/workspace/demo/src/App.kt", "src/App.kt", FileChangeKind.MODIFIED, 5, 4),
                        ),
                ),
            )
            backend.events.emit(
                OpenCodeEvent.DeliverablesPresented(
                    sessionId = "s1",
                    messageId = "a1",
                    callId = "present-1",
                    files = listOf(delivered("/workspace/demo/report.docx", "report.docx", "最终报告", "snap_1")),
                ),
            )
            backend.events.emit(
                OpenCodeEvent.DeliverablesPresented(
                    sessionId = "s1",
                    messageId = "a1",
                    callId = "present-1",
                    files = listOf(delivered("/workspace/demo/report.docx", "report.docx", "最终报告", "snap_1")),
                ),
            )
            // A session that is not on screen must not contribute cards.
            backend.events.emit(
                OpenCodeEvent.TurnFileChangesRecorded(
                    sessionId = "other-session",
                    messageId = "m-other",
                    callId = "call-other",
                    toolName = "write",
                    changes = listOf(change("/workspace/demo/other.kt", "other.kt", FileChangeKind.CREATED, 1, 0)),
                ),
            )
            runCurrent()

            // Nothing is exposed or persisted until the turn actually ends.
            assertTrue(viewModel.uiState.value.turnArtifacts.isEmpty())
            assertTrue(repository.load(backend.id, "s1").isEmpty())

            backend.messages = listOf(userMessage("u1", "produce report"), assistantMessage("a1", completedAt = 3_000L))
            backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            drainUntil { viewModel.uiState.value.turnArtifacts.isNotEmpty() }

            val records = viewModel.uiState.value.turnArtifacts
            assertEquals(1, records.size)
            val record = records.single()
            assertEquals(backend.id, record.runtimeId)
            assertEquals("s1", record.sessionId)
            assertEquals("a1", record.groupMessageId)
            assertEquals(1, record.userTurnIndex)
            assertEquals(setOf("report.md", "src/App.kt"), record.changedFiles.map { it.displayPath }.toSet())
            val byDisplay = record.changedFiles.associateBy { it.displayPath }
            val report = byDisplay.getValue("report.md")
            assertEquals(FileChangeKind.CREATED, report.kind)
            assertEquals(5, report.additions)
            assertEquals(1, report.deletions)
            val app = byDisplay.getValue("src/App.kt")
            assertEquals(FileChangeKind.MODIFIED, app.kind)
            assertEquals(5, app.additions)
            assertEquals(4, app.deletions)

            val deliveredFile = record.deliveredFiles.single()
            assertEquals("/workspace/demo/report.docx", deliveredFile.path)
            assertEquals("report.docx", deliveredFile.displayPath)
            assertEquals("report.docx", deliveredFile.name)
            assertEquals("最终报告", deliveredFile.description)
            assertEquals("snap_1", deliveredFile.snapshotId)
            assertEquals("hash-snap_1", deliveredFile.sha256)

            drainUntil { repository.load(backend.id, "s1").isNotEmpty() }
            assertEquals(records, repository.load(backend.id, "s1"))
            advanceUntilIdle()
        }

    @Test
    fun `delivery finishing after switching chat persists for that session`() =
        runTest(dispatcher) {
            val repository = TurnArtifactsRepository(temp.root)
            val backend = FakeTarget()
            val viewModel =
                ChatViewModel(
                    backend = backend,
                    eventFlow = backend.events,
                    turnArtifactsRepository = repository,
                )
            runCurrent()
            viewModel.selectWorkspace("/workspace/demo")
            viewModel.sendMessage("write the word report")
            runCurrent()
            backend.events.emit(
                OpenCodeEvent.DeliverablesPresented(
                    sessionId = "s1",
                    messageId = "a1",
                    callId = "present-bg",
                    files = listOf(delivered("/workspace/demo/report.docx", "report.docx", "最终稿", "snap_bg")),
                ),
            )
            runCurrent()
            assertTrue(viewModel.uiState.value.turnArtifacts.isEmpty())

            // Starting a new chat must not throw away the first session's in-flight artifacts.
            viewModel.newSession()
            runCurrent()
            backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            drainUntil { repository.load(backend.id, "s1").isNotEmpty() }

            val record = repository.load(backend.id, "s1").single()
            assertEquals("s1", record.sessionId)
            assertEquals("a1", record.groupMessageId)
            assertEquals("snap_bg", record.deliveredFiles.single().snapshotId)
            advanceUntilIdle()
        }

    @Test
    fun `present from a subagent is folded into the visible parent turn`() =
        runTest(dispatcher) {
            val repository = TurnArtifactsRepository(temp.root)
            val backend = FakeTarget()
            val viewModel =
                ChatViewModel(
                    backend = backend,
                    eventFlow = backend.events,
                    turnArtifactsRepository = repository,
                )
            runCurrent()
            viewModel.selectWorkspace("/workspace/demo")
            viewModel.sendMessage("write the word report")
            runCurrent()
            backend.events.emit(
                OpenCodeEvent.SessionCreated(OpenCodeSession(id = "child-1", parentId = "s1")),
            )
            backend.events.emit(
                OpenCodeEvent.DeliverablesPresented(
                    sessionId = "child-1",
                    messageId = "a-child",
                    callId = "present-child",
                    files = listOf(delivered("/workspace/demo/report.docx", "report.docx", null, "snap_child")),
                ),
            )
            runCurrent()
            assertTrue(viewModel.uiState.value.turnArtifacts.isEmpty())
            backend.messages = listOf(userMessage("u1", "write the word report"), assistantMessage("a1", completedAt = 3_000L))
            backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            drainUntil { viewModel.uiState.value.turnArtifacts.isNotEmpty() }

            val file = viewModel.uiState.value.turnArtifacts.single().deliveredFiles.single()
            assertEquals("report.docx", file.displayPath)
            assertEquals("snap_child", file.snapshotId)
            drainUntil { repository.load(backend.id, "s1").isNotEmpty() }
            advanceUntilIdle()
        }

    @Test
    fun `two turns produce two records anchored to their own assistant replies`() =
        runTest(dispatcher) {
            val repository = TurnArtifactsRepository(temp.root)
            val backend = FakeTarget()
            val viewModel =
                ChatViewModel(
                    backend = backend,
                    eventFlow = backend.events,
                    turnArtifactsRepository = repository,
                )
            runCurrent()
            viewModel.selectWorkspace("/workspace/demo")
            viewModel.sendMessage("first")
            runCurrent()
            backend.events.emit(assistantTextPart("s1", "a1", "First done"))
            backend.events.emit(
                OpenCodeEvent.TurnFileChangesRecorded(
                    sessionId = "s1",
                    messageId = "a1",
                    callId = "call-1",
                    toolName = "edit",
                    changes = listOf(change("/workspace/demo/one.txt", "one.txt", FileChangeKind.MODIFIED, 1, 1)),
                ),
            )
            runCurrent()
            backend.messages = listOf(userMessage("u1", "first"), assistantMessage("a1", completedAt = 3_000L))
            backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            drainUntil { viewModel.uiState.value.turnArtifacts.size == 1 }
            assertEquals("a1", viewModel.uiState.value.turnArtifacts.single().groupMessageId)

            viewModel.sendMessage("second")
            runCurrent()
            assertEquals("s1", viewModel.uiState.value.sessionId)
            backend.events.emit(assistantTextPart("s1", "a2", "Second done"))
            backend.events.emit(
                OpenCodeEvent.TurnFileChangesRecorded(
                    sessionId = "s1",
                    messageId = "a2",
                    callId = "call-2",
                    toolName = "write",
                    changes = listOf(change("/workspace/demo/two.txt", "two.txt", FileChangeKind.CREATED, 2, 0)),
                ),
            )
            backend.events.emit(
                OpenCodeEvent.DeliverablesPresented(
                    sessionId = "s1",
                    messageId = "a2",
                    callId = "present-2",
                    files = listOf(delivered("/workspace/demo/two.pdf", "two.pdf", null, "snap_2")),
                ),
            )
            runCurrent()
            // The second turn is still open: only the first turn's card group is visible.
            assertEquals(listOf("a1"), viewModel.uiState.value.turnArtifacts.map { it.groupMessageId })

            backend.messages =
                listOf(
                    userMessage("u1", "first"),
                    assistantMessage("a1", completedAt = 3_000L),
                    userMessage("u2", "second"),
                    assistantMessage("a2", completedAt = 6_000L),
                )
            backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            drainUntil { viewModel.uiState.value.turnArtifacts.size == 2 }

            val records = viewModel.uiState.value.turnArtifacts
            assertEquals(listOf("a1", "a2"), records.map { it.groupMessageId })
            assertEquals(listOf(1, 2), records.map { it.userTurnIndex })
            assertEquals(listOf("one.txt"), records[0].changedFiles.map { it.displayPath })
            assertTrue(records[0].deliveredFiles.isEmpty())
            assertEquals(listOf("two.txt"), records[1].changedFiles.map { it.displayPath })
            assertEquals(listOf("snap_2"), records[1].deliveredFiles.map { it.snapshotId })
            assertEquals(2, records.map { it.turnKey }.toSet().size)
            assertTrue(records.all { it.turnKey.isNotBlank() })
            drainUntil { repository.load(backend.id, "s1").size == 2 }
            assertEquals(records, repository.load(backend.id, "s1"))
            advanceUntilIdle()
        }

    @Test
    fun `cards reload from the repository when the session is reopened and clear on new chat`() =
        runTest(dispatcher) {
            val repository = TurnArtifactsRepository(temp.root)
            val saved =
                TurnArtifactsRecord(
                    runtimeId = "fake-runtime",
                    sessionId = "s1",
                    turnKey = "turn-saved",
                    groupMessageId = "a1",
                    userTurnIndex = 1,
                    startedAt = 100L,
                    completedAt = 300L,
                    changedFiles = listOf(change("src/Main.kt", "src/Main.kt", FileChangeKind.MODIFIED, 2, 1)),
                    deliveredFiles = listOf(delivered("docs/report.docx", "docs/report.docx", "报告", "snap_saved")),
                )
            repository.save("fake-runtime", "s1", listOf(saved))

            val backend = FakeTarget()
            backend.messages = listOf(userMessage("u1", "hello"), assistantMessage("a1", completedAt = 300L))
            val viewModel =
                ChatViewModel(
                    backend = backend,
                    eventFlow = backend.events,
                    turnArtifactsRepository = repository,
                )
            runCurrent()
            viewModel.openSession("s1", directory = "/workspace/demo")
            drainUntil { viewModel.uiState.value.turnArtifacts.isNotEmpty() }

            assertEquals(listOf(saved), viewModel.uiState.value.turnArtifacts)

            viewModel.newSession()
            runCurrent()
            assertTrue(viewModel.uiState.value.turnArtifacts.isEmpty())
            // Starting a fresh chat must not erase what is stored for the old session.
            assertEquals(listOf(saved), repository.load("fake-runtime", "s1"))
            advanceUntilIdle()
        }

    @Test
    fun `opening a turn diff focuses the tapped file and view all opens the full turn list`() =
        runTest(dispatcher) {
            val repository = TurnArtifactsRepository(temp.root)
            val backend = FakeTarget()
            backend.diffResult =
                listOf(
                    OpenCodeFileChange(file = "report.md", patch = "@@ -1 +1 @@\n-old\n+new"),
                    OpenCodeFileChange(file = "src/App.kt", patch = "@@ -1 +1 @@\n-a\n+b"),
                )
            val viewModel =
                ChatViewModel(
                    backend = backend,
                    eventFlow = backend.events,
                    turnArtifactsRepository = repository,
                )
            runCurrent()
            viewModel.selectWorkspace("/workspace/demo")
            viewModel.sendMessage("change files")
            runCurrent()
            backend.events.emit(assistantTextPart("s1", "a1", "Done"))
            backend.events.emit(
                OpenCodeEvent.TurnFileChangesRecorded(
                    sessionId = "s1",
                    messageId = "a1",
                    callId = "call-1",
                    toolName = "edit",
                    changes =
                        listOf(
                            change("/workspace/demo/report.md", "report.md", FileChangeKind.MODIFIED, 1, 1),
                            change("/workspace/demo/src/App.kt", "src/App.kt", FileChangeKind.MODIFIED, 1, 1),
                        ),
                ),
            )
            runCurrent()
            backend.messages = listOf(userMessage("u1", "change files"), assistantMessage("a1", completedAt = 3_000L))
            backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            drainUntil { viewModel.uiState.value.turnArtifacts.isNotEmpty() }

            val record = viewModel.uiState.value.turnArtifacts.single()
            viewModel.openTurnArtifactsDiff(record, "src/App.kt")
            advanceUntilIdle()

            val focused = viewModel.uiState.value.patchDiff
            assertTrue(focused is PatchDiffState.Loaded)
            val focusedLoaded = focused as PatchDiffState.Loaded
            assertEquals(listOf("report.md", "src/App.kt"), focusedLoaded.files)
            assertEquals("src/App.kt", focusedLoaded.focusFile)
            assertEquals(2, focusedLoaded.changes.size)
            assertEquals("a1", backend.lastDiffMessageId)

            viewModel.openTurnArtifactsDiff(record, null)
            advanceUntilIdle()
            val all = viewModel.uiState.value.patchDiff as PatchDiffState.Loaded
            assertNull(all.focusFile)
            assertEquals(listOf("report.md", "src/App.kt"), all.files)

            viewModel.dismissPatchDiff()
            assertNull(viewModel.uiState.value.patchDiff)
            advanceUntilIdle()
        }

    @Test
    fun `a turn diff captured from tool patches opens immediately without calling the runtime`() =
        runTest(dispatcher) {
            val backend = FakeTarget()
            val viewModel = ChatViewModel(backend = backend, eventFlow = backend.events)
            runCurrent()
            val record =
                TurnArtifactsRecord(
                    runtimeId = "fake-runtime",
                    sessionId = "s1",
                    turnKey = "turn-patched",
                    groupMessageId = "a1",
                    userTurnIndex = 1,
                    startedAt = 1L,
                    completedAt = 2L,
                    changedFiles =
                        listOf(
                            TurnFileChange(
                                path = "/workspace/demo/notes.md",
                                displayPath = "notes.md",
                                kind = FileChangeKind.MODIFIED,
                                additions = 1,
                                deletions = 0,
                                patch = "--- a/notes.md\n+++ b/notes.md\n@@ -1 +1 @@\n-old\n+new",
                            ),
                            TurnFileChange(
                                path = "/workspace/demo/plan.md",
                                displayPath = "plan.md",
                                kind = FileChangeKind.CREATED,
                                additions = 2,
                                deletions = 0,
                                patch = "--- /dev/null\n+++ b/plan.md\n@@ -0,0 +1,2 @@\n+a\n+b",
                            ),
                        ),
                )

            viewModel.openTurnArtifactsDiff(record, "notes.md")
            val focused = viewModel.uiState.value.patchDiff as PatchDiffState.Loaded
            assertEquals("notes.md", focused.focusFile)
            assertEquals(listOf("notes.md", "plan.md"), focused.files)
            assertEquals(2, focused.changes.size)
            assertNull(backend.lastDiffMessageId)

            viewModel.openTurnArtifactsDiff(record, null)
            val all = viewModel.uiState.value.patchDiff as PatchDiffState.Loaded
            assertNull(all.focusFile)
            assertEquals(2, all.changes.size)
            assertEquals("modified", all.changes[0].status)
            assertEquals("added", all.changes[1].status)
            assertNull(backend.lastDiffMessageId)
            advanceUntilIdle()
        }

    @Test
    fun `persisted record reopens unchanged in a fresh view model`() =
        runTest(dispatcher) {
            val repository = TurnArtifactsRepository(temp.root)
            val backend = FakeTarget()
            val viewModel =
                ChatViewModel(
                    backend = backend,
                    eventFlow = backend.events,
                    turnArtifactsRepository = repository,
                )
            runCurrent()
            viewModel.selectWorkspace("/workspace/demo")
            viewModel.sendMessage("go")
            runCurrent()
            backend.events.emit(assistantTextPart("s1", "a1", "Done"))
            backend.events.emit(
                OpenCodeEvent.TurnFileChangesRecorded(
                    sessionId = "s1",
                    messageId = "a1",
                    callId = "call-1",
                    toolName = "edit",
                    changes = listOf(change("/workspace/demo/a.txt", "a.txt", FileChangeKind.MODIFIED, 1, 1)),
                ),
            )
            runCurrent()
            backend.messages = listOf(userMessage("u1", "go"), assistantMessage("a1", completedAt = 3_000L))
            backend.events.emit(OpenCodeEvent.SessionIdle("s1"))
            drainUntil { viewModel.uiState.value.turnArtifacts.isNotEmpty() }
            val firstRecord = viewModel.uiState.value.turnArtifacts.single()
            assertTrue(firstRecord.turnKey.isNotBlank())
            drainUntil { repository.load(backend.id, "s1").isNotEmpty() }

            // Reopen in a fresh view model to prove persistence is not just in-memory state.
            val reopenedBackend = FakeTarget()
            reopenedBackend.messages = backend.messages
            val reopened =
                ChatViewModel(
                    backend = reopenedBackend,
                    eventFlow = reopenedBackend.events,
                    turnArtifactsRepository = repository,
                )
            runCurrent()
            reopened.openSession("s1", directory = "/workspace/demo")
            drainUntil { reopened.uiState.value.turnArtifacts.isNotEmpty() }
            assertEquals(listOf(firstRecord), reopened.uiState.value.turnArtifacts)
            advanceUntilIdle()
        }

    @Test
    fun `captured turn patches open loaded diffs immediately without querying the backend`() =
        runTest(dispatcher) {
            val backend = FakeTarget()
            val viewModel = ChatViewModel(backend = backend, eventFlow = backend.events)
            advanceUntilIdle()
            val record =
                TurnArtifactsRecord(
                    runtimeId = "fake-runtime",
                    sessionId = "s1",
                    turnKey = "turn-patches",
                    groupMessageId = "a1",
                    userTurnIndex = 1,
                    startedAt = 1L,
                    completedAt = 2L,
                    changedFiles =
                        listOf(
                            TurnFileChange(
                                path = "/workspace/demo/notes.md",
                                displayPath = "notes.md",
                                kind = FileChangeKind.MODIFIED,
                                additions = 1,
                                deletions = 1,
                                patch = "--- a/notes.md\n+++ b/notes.md\n@@ -1 +1 @@\n-old\n+new\n",
                            ),
                            TurnFileChange(
                                path = "/workspace/demo/plan.md",
                                displayPath = "plan.md",
                                kind = FileChangeKind.CREATED,
                                additions = 2,
                                deletions = 0,
                                patch = "--- /dev/null\n+++ b/plan.md\n@@ -0,0 +1,2 @@\n+one\n+two\n",
                            ),
                        ),
                )

            viewModel.openTurnArtifactsDiff(record, "plan.md")

            val focused = viewModel.uiState.value.patchDiff
            assertTrue(focused is PatchDiffState.Loaded)
            focused as PatchDiffState.Loaded
            assertEquals("plan.md", focused.focusFile)
            assertEquals(listOf("notes.md", "plan.md"), focused.files)
            assertEquals(2, focused.changes.size)
            assertEquals("added", focused.changes.first { it.displayPath == "plan.md" }.status)
            assertTrue(focused.changes.first { it.displayPath == "plan.md" }.patch!!.contains("+two"))
            assertEquals(0, backend.sessionDiffCalls)

            viewModel.openTurnArtifactsDiff(record, null)
            val all = viewModel.uiState.value.patchDiff as PatchDiffState.Loaded
            assertNull(all.focusFile)
            assertEquals(2, all.changes.size)
            assertEquals(0, backend.sessionDiffCalls)
            advanceUntilIdle()
        }

    /** Advances the test scheduler while real IO (artifact persistence) finishes. */
    private fun TestScope.drainUntil(
        timeoutMs: Long = 3_000L,
        condition: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            runCurrent()
            if (condition()) return
            Thread.sleep(10)
        }
        runCurrent()
        assertTrue("condition not met within ${timeoutMs}ms", condition())
    }

    private class FakeTarget : RuntimeTarget {
        override val id: String = "fake-runtime"
        override val displayName: String = "Fake"
        override val kind: BackendKind = BackendKind.LOCAL
        override val type: RuntimeType = RuntimeType.LOCAL
        override val capabilities: RuntimeCapabilities = RuntimeCapabilities(diffCapable = true)
        private val mutableState = MutableStateFlow<RuntimeState>(RuntimeState.Connected("test"))
        override val state: StateFlow<RuntimeState> = mutableState

        val events = MutableSharedFlow<OpenCodeEvent>(extraBufferCapacity = 64)
        var messages: List<OpenCodeMessage> = emptyList()
        var diffResult: List<OpenCodeFileChange> = emptyList()
        var lastDiffMessageId: String? = null
        var sessionDiffCalls: Int = 0
        val sentPrompts = mutableListOf<PromptRequest>()

        override suspend fun connect(): Result<OpenCodeHealth> = Result.success(OpenCodeHealth(true, "test"))

        override fun disconnect() = Unit

        override suspend fun listWorkspaces(): List<WorkspaceRef> = emptyList()

        override suspend fun health(): OpenCodeHealth = OpenCodeHealth(true, "test")

        override suspend fun listSessions(directory: String?): List<OpenCodeSession> = emptyList()

        override suspend fun createSession(
            title: String?,
            directory: String?,
        ): OpenCodeSession = OpenCodeSession(id = "s1", title = title ?: "", directory = directory, time = OpenCodeTime(created = 1))

        override suspend fun listMessages(sessionId: String): List<OpenCodeMessage> = messages

        override suspend fun listProviders(): ProviderCatalog = ProviderCatalog()

        override suspend fun listAgents(): List<OpenCodeAgent> = emptyList()

        override suspend fun sendMessage(
            sessionId: String,
            request: PromptRequest,
        ) {
            sentPrompts += request
        }

        override suspend fun abortSession(sessionId: String): Boolean = true

        override suspend fun respondToPermission(
            sessionId: String,
            permissionId: String,
            response: PermissionResponse,
            remember: Boolean,
        ): Boolean = true

        override suspend fun sessionDiff(
            sessionId: String,
            directory: String?,
            messageId: String?,
        ): List<OpenCodeFileChange> {
            sessionDiffCalls++
            lastDiffMessageId = messageId
            return diffResult
        }

        override fun events(): Flow<OpenCodeEvent> = events
    }

    private fun change(
        path: String,
        displayPath: String,
        kind: FileChangeKind,
        additions: Int,
        deletions: Int,
    ): TurnFileChange = TurnFileChange(path = path, displayPath = displayPath, kind = kind, additions = additions, deletions = deletions)

    private fun delivered(
        path: String,
        displayPath: String,
        description: String?,
        snapshotId: String,
    ): DeliveredFile =
        DeliveredFile(
            path = path,
            displayPath = displayPath,
            name = displayPath.substringAfterLast('/'),
            description = description,
            snapshotId = snapshotId,
            sha256 = "hash-$snapshotId",
            sizeBytes = 1_200L,
            mime = "application/octet-stream",
        )

    private fun assistantTextPart(
        sessionId: String,
        messageId: String,
        text: String,
    ): OpenCodeEvent.MessagePartUpdated =
        OpenCodeEvent.MessagePartUpdated(
            OpenCodePart(
                id = "$messageId:text",
                sessionId = sessionId,
                messageId = messageId,
                type = "text",
                text = text,
            ),
        )

    private fun userMessage(
        id: String,
        text: String,
    ): OpenCodeMessage =
        OpenCodeMessage(
            info = OpenCodeMessageInfo(id = id, sessionId = "s1", role = "user", time = OpenCodeTime(1L, 1L)),
            parts = listOf(OpenCodePart(id = "$id:text", sessionId = "s1", messageId = id, type = "text", text = text)),
        )

    private fun assistantMessage(
        id: String,
        completedAt: Long,
    ): OpenCodeMessage =
        OpenCodeMessage(
            info =
                OpenCodeMessageInfo(
                    id = id,
                    sessionId = "s1",
                    role = "assistant",
                    time = OpenCodeTime(created = 2_000L, completed = completedAt),
                ),
            parts = listOf(OpenCodePart(id = "$id:text", sessionId = "s1", messageId = id, type = "text", text = "Done")),
        )
}
