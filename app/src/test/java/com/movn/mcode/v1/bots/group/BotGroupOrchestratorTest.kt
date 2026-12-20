package com.movn.mcode.v1.bots.group

import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotGroup
import com.movn.mcode.core.model.BotGroupExecutionMode
import com.movn.mcode.core.model.BotGroupMessage
import com.movn.mcode.core.model.BotGroupMessageRole
import com.movn.mcode.core.model.BotGroupMessageStatus
import com.movn.mcode.core.model.BotGroupOrchestration
import com.movn.mcode.core.model.ModelSelection
import com.movn.mcode.v1.bots.BotRepository
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BotGroupOrchestratorTest {
    private class FakeExecutor : BotGroupTurnExecutor {
        val calls = CopyOnWriteArrayList<BotGroupTurnRequest>()
        val cancelledBotIds = CopyOnWriteArrayList<String>()
        val active = AtomicInteger()
        val maxActive = AtomicInteger()

        @Volatile
        var behavior: suspend (BotGroupTurnRequest, suspend (BotGroupTurnEvent) -> Unit) -> BotGroupTurnResult =
            { request, _ -> BotGroupTurnResult.completed("reply from ${request.bot.name}") }

        override suspend fun execute(
            request: BotGroupTurnRequest,
            onEvent: suspend (BotGroupTurnEvent) -> Unit,
        ): BotGroupTurnResult {
            calls += request
            val current = active.incrementAndGet()
            maxActive.updateAndGet { maxOf(it, current) }
            try {
                return behavior(request, onEvent)
            } catch (cancellation: CancellationException) {
                cancelledBotIds += request.bot.id
                throw cancellation
            } finally {
                active.decrementAndGet()
            }
        }
    }

    private class Harness(
        val maxMessagesPerGroup: Int = BotGroupRepository.MAX_MESSAGES_PER_GROUP,
    ) {
        val directory: File = Files.createTempDirectory("mcode-bot-group-orch-test").toFile()
        val botStore = File(directory, "bots.json")
        val groupStore = File(directory, "bots/groups.json")
        val bots = BotRepository(botStore)
        val groups =
            BotGroupRepository(
                storeFile = groupStore,
                botExists = { bots.blob(it) != null },
                maxMessagesPerGroup = maxMessagesPerGroup,
            )
        val executor = FakeExecutor()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val orchestrator = BotGroupOrchestrator(groups, bots, executor, scope)

        fun createBot(
            name: String,
            role: String = "",
            systemPrompt: String = "",
            agent: AgentKind = AgentKind.OPENCODE,
            modelSelection: ModelSelection? = null,
            directory: String = "/workspace/${name.lowercase()}",
            memory: String? = null,
        ): Bot {
            val bot =
                bots.create(
                    name = name,
                    role = role,
                    agent = agent,
                    modelSelection = modelSelection,
                    systemPrompt = systemPrompt,
                    workingDirectory = directory,
                )
            if (memory != null) bots.saveMemory(bot.id, memory)
            return bots.blob(bot.id)!!
        }

        fun createGroup(
            name: String,
            bots: List<Bot>,
            orchestration: BotGroupOrchestration = BotGroupOrchestration(),
        ): BotGroup =
            groups.createGroup(
                name = name,
                memberBotIds = bots.map { it.id },
                orchestration = orchestration,
            )

        suspend fun sendAndWait(
            groupId: String,
            text: String,
            broadcast: Boolean = false,
            targetBotIds: List<String>? = null,
        ): Pair<BotGroupSendResult.Accepted, BotGroupRunState?> {
            val result = orchestrator.sendUserMessage(groupId, text, broadcast, targetBotIds)
            assertTrue("Expected accepted, got $result", result is BotGroupSendResult.Accepted)
            val accepted = result as BotGroupSendResult.Accepted
            val state = orchestrator.awaitGroupIdle(groupId, accepted.taskId, 15_000)
            return accepted to state
        }

        fun close() {
            scope.cancel()
            directory.deleteRecursively()
        }
    }

    private fun withHarness(
        maxMessagesPerGroup: Int = BotGroupRepository.MAX_MESSAGES_PER_GROUP,
        block: suspend Harness.() -> Unit,
    ) {
        val harness =
            Harness(maxMessagesPerGroup).also { h ->
                // Fresh harness per call; cleanup is guaranteed even when assertions fail.
            }
        try {
            runBlocking {
                withTimeout(30_000) {
                    harness.block()
                }
            }
        } finally {
            harness.close()
        }
    }

    @Test
    fun `mention routing targets only named member and invalid explicit targets are rejected`() {
        withHarness {
            val alpha = createBot("Alpha", role = "Reviewer", systemPrompt = "ALPHA_PROMPT")
            val beta = createBot("Beta", role = "Builder", systemPrompt = "BETA_PROMPT")
            val group = createGroup("Squad", listOf(alpha, beta))

            val (accepted, state) = sendAndWait(group.id, "@beta please check the diff")
            assertEquals(listOf(beta.id), accepted.plan.recipientBotIds)
            assertFalse(accepted.plan.broadcast)
            assertEquals(BotGroupRunStatus.COMPLETED, state!!.status)
            assertEquals(listOf(beta.id), executor.calls.map { it.bot.id })
            val messages = groups.messagesFor(group.id)
            assertEquals(2, messages.size)
            assertEquals(BotGroupMessageRole.USER, messages[0].role)
            assertFalse(messages[0].broadcast)
            assertEquals(listOf(beta.id), messages[0].mentions)
            val reply = messages[1]
            assertEquals(BotGroupMessageRole.BOT, reply.role)
            assertEquals(beta.id, reply.senderBotId)
            assertEquals("Beta", reply.senderName)
            assertEquals("Builder", reply.senderRole)
            assertEquals("OpenCode", reply.senderAgent)
            assertEquals(BotGroupMessageStatus.COMPLETED, reply.status)
            assertEquals("reply from Beta", reply.text)

            val rejected = orchestrator.sendUserMessage(group.id, "hello", targetBotIds = listOf("ghost"))
            assertTrue(rejected is BotGroupSendResult.Rejected)
        }
    }

    @Test
    fun `broadcast default, explicit broadcast and explicit target list route correctly`() {
        withHarness {
            val alpha = createBot("Alpha")
            val beta = createBot("Beta")
            val group = createGroup("Squad", listOf(alpha, beta))

            val (first, firstState) = sendAndWait(group.id, "hello everyone")
            assertTrue(first.plan.broadcast)
            assertTrue(first.plan.defaultedToAllMembers)
            assertEquals(listOf(alpha.id, beta.id), first.plan.recipientBotIds)
            assertEquals(BotGroupRunStatus.COMPLETED, firstState!!.status)
            assertEquals(listOf(alpha.id, beta.id), executor.calls.map { it.bot.id })
            assertTrue(groups.messagesFor(group.id).first().broadcast)
            assertEquals(2, groups.messagesFor(group.id).count { it.role == BotGroupMessageRole.BOT })

            executor.calls.clear()
            val (second, _) = sendAndWait(group.id, "@Alpha hi", broadcast = true)
            assertTrue(second.plan.broadcast)
            assertEquals(listOf(alpha.id, beta.id), second.plan.recipientBotIds)
            assertEquals(listOf(alpha.id, beta.id), executor.calls.map { it.bot.id })

            executor.calls.clear()
            val (third, _) = sendAndWait(group.id, "@all check", broadcast = false)
            assertTrue(third.plan.broadcast)
            assertEquals(listOf(alpha.id, beta.id), third.plan.recipientBotIds)

            executor.calls.clear()
            val (fourth, _) = sendAndWait(group.id, "just beta", targetBotIds = listOf(beta.id, "ghost", beta.id))
            assertEquals(listOf(beta.id), fourth.plan.recipientBotIds)
            assertEquals(listOf(beta.id), executor.calls.map { it.bot.id })
        }
    }

    @Test
    fun `each bot gets its own identity model memory and attributed group context`() {
        withHarness {
            val alpha =
                createBot(
                    name = "Alpha",
                    role = "Reviewer",
                    systemPrompt = "ALPHA_ONLY_PROMPT",
                    agent = AgentKind.OPENCODE,
                    modelSelection = ModelSelection(providerId = "openai", modelId = "gpt-5", agentId = "build"),
                    directory = "/workspace/alpha",
                    memory = "ALPHA_PRIVATE_MEMORY",
                )
            val beta =
                createBot(
                    name = "Beta",
                    role = "Builder",
                    systemPrompt = "BETA_ONLY_PROMPT",
                    agent = AgentKind.CODEX,
                    modelSelection = ModelSelection(providerId = "anthropic", modelId = "claude-4"),
                    directory = "/workspace/beta",
                    memory = "BETA_PRIVATE_MEMORY",
                )
            val group = createGroup("Squad", listOf(alpha, beta))
            val alphaMemoryBefore = bots.memory(alpha.id)!!
            val betaMemoryBefore = bots.memory(beta.id)!!

            executor.behavior = { request, onEvent ->
                onEvent(
                    BotGroupTurnEvent.SessionStarted(
                        sessionId = "sess-${request.bot.name.lowercase()}",
                        runtimeId = "runtime-${request.bot.agent.id}",
                    ),
                )
                BotGroupTurnResult.completed(
                    text = "reply from ${request.bot.name}",
                    sessionId = "sess-${request.bot.name.lowercase()}",
                    runtimeId = "runtime-${request.bot.agent.id}",
                    durationMillis = 5L,
                )
            }

            val (_, state) = sendAndWait(group.id, "please collaborate")
            assertEquals(BotGroupRunStatus.COMPLETED, state!!.status)
            assertEquals(2, executor.calls.size)
            val callA = executor.calls.first { it.bot.id == alpha.id }
            val callB = executor.calls.first { it.bot.id == beta.id }

            // True multi-agent dispatch: each call carries its own bot's agent/model/memory.
            assertEquals(AgentKind.OPENCODE, callA.bot.agent)
            assertEquals("gpt-5", callA.bot.modelSelection?.modelId)
            assertEquals(alpha.id, callA.memory?.botId)
            assertTrue(callA.prompt.contains("ALPHA_ONLY_PROMPT"))
            assertTrue(callA.prompt.contains("ALPHA_PRIVATE_MEMORY"))
            assertTrue(callA.prompt.contains("Role: Reviewer"))
            assertTrue(callA.prompt.contains("Working directory: /workspace/alpha"))
            assertFalse(callA.prompt.contains("BETA_PRIVATE_MEMORY"))
            assertFalse(callA.prompt.contains("BETA_ONLY_PROMPT"))
            assertTrue(callA.prompt.contains("[User]: please collaborate"))

            assertEquals(AgentKind.CODEX, callB.bot.agent)
            assertEquals("claude-4", callB.bot.modelSelection?.modelId)
            assertEquals(beta.id, callB.memory?.botId)
            assertTrue(callB.prompt.contains("BETA_ONLY_PROMPT"))
            assertTrue(callB.prompt.contains("BETA_PRIVATE_MEMORY"))
            assertTrue(callB.prompt.contains("Role: Builder"))
            assertTrue(callB.prompt.contains("Working directory: /workspace/beta"))
            assertFalse(callB.prompt.contains("ALPHA_PRIVATE_MEMORY"))
            assertFalse(callB.prompt.contains("ALPHA_ONLY_PROMPT"))
            assertTrue(callB.prompt.contains("[User]: please collaborate"))
            assertTrue(callB.prompt.contains("[Bot Alpha (OpenCode · openai/gpt-5)]: reply from Alpha"))
            assertTrue(callB.groupContext.contains("[Bot Alpha (OpenCode · openai/gpt-5)]"))

            // Group turns never write private memory, conversation links or memory revisions.
            assertEquals(alphaMemoryBefore, bots.memory(alpha.id))
            assertEquals(betaMemoryBefore, bots.memory(beta.id))
            assertTrue(bots.conversationsFor(alpha.id).isEmpty())
            assertTrue(bots.conversationsFor(beta.id).isEmpty())
            assertNull(bots.blob(alpha.id)!!.lastConversationId)
            assertNull(bots.blob(beta.id)!!.lastConversationId)

            // Session mappings are kept in the group store, independent from Bot conversations.
            assertEquals("sess-alpha", groups.memberSession(group.id, alpha.id)!!.sessionId)
            assertEquals("sess-beta", groups.memberSession(group.id, beta.id)!!.sessionId)
            val botMessages = groups.messagesFor(group.id).filter { it.role == BotGroupMessageRole.BOT }
            assertEquals(2, botMessages.size)
            assertEquals(setOf("sess-alpha", "sess-beta"), botMessages.mapNotNull { it.sessionId }.toSet())
            assertEquals("runtime-codex", botMessages.first { it.senderBotId == beta.id }.runtimeId)
        }
    }

    @Test
    fun `sequential mode runs members in order without concurrency`() {
        withHarness {
            val alpha = createBot("Alpha")
            val beta = createBot("Beta")
            val group = createGroup("Squad", listOf(alpha, beta), BotGroupOrchestration(mode = BotGroupExecutionMode.SEQUENTIAL))

            val (_, state) = sendAndWait(group.id, "go")
            assertEquals(BotGroupRunStatus.COMPLETED, state!!.status)
            assertEquals(listOf(alpha.id, beta.id), executor.calls.map { it.bot.id })
            assertEquals(1, executor.maxActive.get())
        }
    }

    @Test
    fun `parallel mode dispatches round members concurrently`() {
        withHarness {
            val alpha = createBot("Alpha")
            val beta = createBot("Beta")
            val group =
                createGroup(
                    "Squad",
                    listOf(alpha, beta),
                    BotGroupOrchestration(mode = BotGroupExecutionMode.PARALLEL),
                )
            val started = AtomicInteger()
            val gate = CompletableDeferred<Unit>()
            executor.behavior = { request, _ ->
                if (started.incrementAndGet() == 2) gate.complete(Unit)
                withTimeout(5_000) { gate.await() }
                BotGroupTurnResult.completed("parallel ${request.bot.name}")
            }

            val (_, state) = sendAndWait(group.id, "go")
            assertEquals(BotGroupRunStatus.COMPLETED, state!!.status)
            assertTrue("Expected concurrent execution, maxActive=${executor.maxActive.get()}", executor.maxActive.get() >= 2)
            assertEquals(setOf(alpha.id, beta.id), executor.calls.map { it.bot.id }.toSet())
            assertEquals(2, state.completedTurns)
            val botMessages = groups.messagesFor(group.id).filter { it.role == BotGroupMessageRole.BOT }
            assertEquals(2, botMessages.size)
            assertTrue(botMessages.all { it.status == BotGroupMessageStatus.COMPLETED })
        }
    }

    @Test
    fun `bounded collaboration stops at max auto rounds`() {
        withHarness {
            val alpha = createBot("Alpha")
            val beta = createBot("Beta")
            val group =
                createGroup(
                    "Squad",
                    listOf(alpha, beta),
                    BotGroupOrchestration(
                        mode = BotGroupExecutionMode.SEQUENTIAL,
                        maxAutoRounds = 2,
                        maxTotalBotTurns = 10,
                    ),
                )
            executor.behavior = { request, _ ->
                when (request.bot.id) {
                    alpha.id -> BotGroupTurnResult.completed("Alpha says @Beta please verify")
                    else -> BotGroupTurnResult.completed("Beta says @Alpha please confirm")
                }
            }

            val (_, state) = sendAndWait(group.id, "@Alpha start")
            assertEquals(BotGroupRunStatus.COMPLETED, state!!.status)
            assertEquals(listOf(alpha.id, beta.id, alpha.id), executor.calls.map { it.bot.id })
            assertEquals(3, state.totalBotTurns)
            val messages = groups.messagesFor(group.id)
            val botMessages = messages.filter { it.role == BotGroupMessageRole.BOT }
            assertEquals(3, botMessages.size)
            assertEquals(listOf(0, 1, 2), botMessages.map { it.round })
            assertEquals(beta.id, botMessages[0].mentions.single())
            assertEquals(alpha.id, botMessages[1].mentions.single())
            assertTrue(botMessages.all { it.status == BotGroupMessageStatus.COMPLETED })
            val notice = messages.last { it.role == BotGroupMessageRole.SYSTEM }
            assertTrue(notice.text.contains("自动协作上限"))
            assertTrue(notice.text.contains("@Beta"))
        }
    }

    @Test
    fun `max total bot turns caps collaboration and self mentions do not loop`() {
        withHarness {
            val alpha = createBot("Alpha")
            val beta = createBot("Beta")
            val group =
                createGroup(
                    "Squad",
                    listOf(alpha, beta),
                    BotGroupOrchestration(
                        mode = BotGroupExecutionMode.SEQUENTIAL,
                        maxAutoRounds = 10,
                        maxTotalBotTurns = 2,
                    ),
                )
            executor.behavior = { request, _ ->
                when (request.bot.id) {
                    alpha.id -> BotGroupTurnResult.completed("Alpha self @Alpha and asks @Beta")
                    else -> BotGroupTurnResult.completed("Beta asks @Alpha")
                }
            }

            val (_, state) = sendAndWait(group.id, "@Alpha go")
            assertEquals(BotGroupRunStatus.COMPLETED, state!!.status)
            assertEquals(listOf(alpha.id, beta.id), executor.calls.map { it.bot.id })
            assertEquals(2, state.totalBotTurns)
            val messages = groups.messagesFor(group.id)
            val notice = messages.last { it.role == BotGroupMessageRole.SYSTEM }
            assertTrue(notice.text.contains("发言上限"))
            assertTrue(notice.text.contains("@Alpha"))

            // Self mention only never schedules a follow-up.
            executor.calls.clear()
            executor.behavior = { request, _ -> BotGroupTurnResult.completed("Only @${request.bot.name} here") }
            val singleGroup =
                createGroup(
                    "Self",
                    listOf(alpha, beta),
                    BotGroupOrchestration(mode = BotGroupExecutionMode.SEQUENTIAL, maxAutoRounds = 5, maxTotalBotTurns = 5),
                )
            val (_, selfState) = sendAndWait(singleGroup.id, "@Alpha go")
            assertEquals(1, executor.calls.size)
            assertEquals(1, selfState!!.totalBotTurns)
        }
    }

    @Test
    fun `cancellation stops running and queued tasks and persists partial text`() {
        withHarness {
            val alpha = createBot("Alpha")
            val beta = createBot("Beta")
            val group = createGroup("Squad", listOf(alpha, beta))
            val started = CompletableDeferred<Unit>()
            executor.behavior = { request, onEvent ->
                if (request.bot.id == alpha.id) {
                    onEvent(BotGroupTurnEvent.TextSnapshot("partial alpha"))
                    started.complete(Unit)
                    awaitCancellation()
                } else {
                    BotGroupTurnResult.completed("beta should not run")
                }
            }

            val accepted = orchestrator.sendUserMessage(group.id, "go")
            assertTrue(accepted is BotGroupSendResult.Accepted)
            accepted as BotGroupSendResult.Accepted
            withTimeout(5_000) { started.await() }

            val busy = orchestrator.sendUserMessage(group.id, "again")
            assertTrue(busy is BotGroupSendResult.Rejected)
            assertTrue((busy as BotGroupSendResult.Rejected).reason.contains("正在回复"))

            assertTrue(orchestrator.cancelGroupRun(group.id))
            val state = orchestrator.awaitGroupIdle(group.id, accepted.taskId, 10_000)
            assertEquals(BotGroupRunStatus.CANCELLED, state!!.status)
            assertEquals(listOf(alpha.id), executor.calls.map { it.bot.id })
            assertTrue(executor.cancelledBotIds.contains(alpha.id))

            val messages = groups.messagesFor(group.id)
            val alphaMessage = messages.first { it.role == BotGroupMessageRole.BOT && it.senderBotId == alpha.id }
            val betaMessage = messages.first { it.role == BotGroupMessageRole.BOT && it.senderBotId == beta.id }
            assertEquals(BotGroupMessageStatus.CANCELLED, alphaMessage.status)
            assertEquals("partial alpha", alphaMessage.text)
            assertEquals("已取消", alphaMessage.error)
            assertEquals(BotGroupMessageStatus.CANCELLED, betaMessage.status)
            assertEquals("已取消", betaMessage.error)

            // Partial text and cancellation survive a repository restart.
            val reloaded = BotGroupRepository(groupStore, botExists = { bots.blob(it) != null })
            val reloadedAlpha =
                reloaded.messagesFor(group.id).first { it.role == BotGroupMessageRole.BOT && it.senderBotId == alpha.id }
            assertEquals(BotGroupMessageStatus.CANCELLED, reloadedAlpha.status)
            assertEquals("partial alpha", reloadedAlpha.text)
        }
    }

    @Test
    fun `one failed bot does not erase others and retry re-runs only the failed member`() {
        withHarness {
            val alpha = createBot("Alpha")
            val beta = createBot("Beta")
            val group = createGroup("Squad", listOf(alpha, beta))
            executor.behavior = { request, _ ->
                if (request.bot.id == alpha.id) {
                    BotGroupTurnResult.failed("boom from Alpha")
                } else {
                    BotGroupTurnResult.completed("Beta completed fine")
                }
            }

            val (_, state) = sendAndWait(group.id, "go")
            assertEquals(BotGroupRunStatus.COMPLETED, state!!.status)
            assertEquals(1, state.completedTurns)
            assertEquals(1, state.failedTurns)
            val messages = groups.messagesFor(group.id)
            val alphaMessage = messages.first { it.role == BotGroupMessageRole.BOT && it.senderBotId == alpha.id }
            val betaMessage = messages.first { it.role == BotGroupMessageRole.BOT && it.senderBotId == beta.id }
            assertEquals(BotGroupMessageStatus.FAILED, alphaMessage.status)
            assertEquals("boom from Alpha", alphaMessage.error)
            assertEquals(BotGroupMessageStatus.COMPLETED, betaMessage.status)
            assertEquals("Beta completed fine", betaMessage.text)

            executor.behavior = { request, _ -> BotGroupTurnResult.completed("Alpha retried ${request.bot.name}") }
            assertTrue(orchestrator.retryMessage(group.id, alphaMessage.id))
            val retryState = orchestrator.awaitGroupIdle(group.id, alphaMessage.taskId, 10_000)
            assertEquals(BotGroupRunStatus.COMPLETED, retryState!!.status)
            val updatedAlpha = groups.messagesFor(group.id).first { it.id == alphaMessage.id }
            assertEquals(BotGroupMessageStatus.COMPLETED, updatedAlpha.status)
            assertEquals("Alpha retried Alpha", updatedAlpha.text)
            assertNull(updatedAlpha.error)
            val unchangedBeta = groups.messagesFor(group.id).first { it.id == betaMessage.id }
            assertEquals("Beta completed fine", unchangedBeta.text)
            assertEquals(3, executor.calls.size)
        }
    }

    @Test
    fun `executor exceptions are isolated per bot`() {
        withHarness {
            val alpha = createBot("Alpha")
            val beta = createBot("Beta")
            val group = createGroup("Squad", listOf(alpha, beta))
            executor.behavior = { request, _ ->
                if (request.bot.id == alpha.id) throw IllegalStateException("crash A")
                BotGroupTurnResult.completed("B survived")
            }
            val (_, state) = sendAndWait(group.id, "go")
            assertEquals(BotGroupRunStatus.COMPLETED, state!!.status)
            val botMessages = groups.messagesFor(group.id).filter { it.role == BotGroupMessageRole.BOT }
            val alphaMessage = botMessages.first { it.senderBotId == alpha.id }
            val betaMessage = botMessages.first { it.senderBotId == beta.id }
            assertEquals(BotGroupMessageStatus.FAILED, alphaMessage.status)
            assertTrue(alphaMessage.error!!.contains("crash A"))
            assertEquals(BotGroupMessageStatus.COMPLETED, betaMessage.status)
            assertEquals("B survived", betaMessage.text)
        }
    }

    @Test
    fun `per-turn timeout fails only the slow bot`() {
        withHarness {
            val alpha = createBot("Alpha")
            val beta = createBot("Beta")
            val group =
                createGroup(
                    "Squad",
                    listOf(alpha, beta),
                    BotGroupOrchestration(
                        mode = BotGroupExecutionMode.SEQUENTIAL,
                        maxAutoRounds = 0,
                        maxTotalBotTurns = 4,
                        turnTimeoutMillis = 1_000L,
                    ),
                )
            executor.behavior = { request, _ ->
                if (request.bot.id == alpha.id) awaitCancellation()
                BotGroupTurnResult.completed("Beta fast")
            }
            val startedAt = System.currentTimeMillis()
            val (_, state) = sendAndWait(group.id, "go")
            val elapsed = System.currentTimeMillis() - startedAt
            assertTrue("Expected timeout wait, elapsed=$elapsed", elapsed >= 800L)
            assertTrue("Timeout took too long: $elapsed", elapsed < 8_000L)
            assertEquals(BotGroupRunStatus.COMPLETED, state!!.status)
            val botMessages = groups.messagesFor(group.id).filter { it.role == BotGroupMessageRole.BOT }
            val alphaMessage = botMessages.first { it.senderBotId == alpha.id }
            val betaMessage = botMessages.first { it.senderBotId == beta.id }
            assertEquals(BotGroupMessageStatus.FAILED, alphaMessage.status)
            assertTrue(alphaMessage.error!!.contains("超时"))
            assertTrue(executor.cancelledBotIds.contains(alpha.id))
            assertEquals(BotGroupMessageStatus.COMPLETED, betaMessage.status)
            assertEquals("Beta fast", betaMessage.text)
        }
    }

    @Test
    fun `pending approval is surfaced honestly and can be retried`() {
        withHarness {
            val alpha = createBot("Alpha")
            val beta = createBot("Beta")
            val group = createGroup("Squad", listOf(alpha, beta))
            executor.behavior = { request, onEvent ->
                if (request.bot.id == alpha.id) {
                    onEvent(BotGroupTurnEvent.PendingApproval("bash", "需要手动批准权限：bash"))
                    BotGroupTurnResult.pendingApproval("需要手动批准权限：bash")
                } else {
                    BotGroupTurnResult.completed("Beta done")
                }
            }
            val (_, state) = sendAndWait(group.id, "go")
            assertEquals(BotGroupRunStatus.COMPLETED, state!!.status)
            val botMessages = groups.messagesFor(group.id).filter { it.role == BotGroupMessageRole.BOT }
            val alphaMessage = botMessages.first { it.senderBotId == alpha.id }
            val betaMessage = botMessages.first { it.senderBotId == beta.id }
            assertEquals(BotGroupMessageStatus.PENDING_APPROVAL, alphaMessage.status)
            assertTrue(alphaMessage.error!!.contains("手动批准权限"))
            assertEquals(BotGroupMessageStatus.COMPLETED, betaMessage.status)

            executor.behavior = { request, _ -> BotGroupTurnResult.completed("Alpha approved") }
            assertTrue(orchestrator.retryMessage(group.id, alphaMessage.id))
            orchestrator.awaitGroupIdle(group.id, alphaMessage.taskId, 10_000)
            val retried = groups.messagesFor(group.id).first { it.id == alphaMessage.id }
            assertEquals(BotGroupMessageStatus.COMPLETED, retried.status)
            assertEquals("Alpha approved", retried.text)
        }
    }

    @Test
    fun `group history and completed replies restore after restart and interrupted tasks become retryable failures`() {
        withHarness {
            val alpha = createBot("Alpha")
            val beta = createBot("Beta")
            val group = createGroup("Squad", listOf(alpha, beta))
            sendAndWait(group.id, "first")
            val before = groups.messagesFor(group.id)
            assertEquals(3, before.size)

            val restartedGroups = BotGroupRepository(groupStore, botExists = { bots.blob(it) != null })
            val restarted = BotGroupOrchestrator(restartedGroups, bots, executor, scope)
            assertEquals("Squad", restartedGroups.group(group.id)!!.name)
            assertEquals(before.map { it.id }, restartedGroups.messagesFor(group.id).map { it.id })
            assertEquals(before.map { it.text }, restartedGroups.messagesFor(group.id).map { it.text })

            val interrupted =
                restartedGroups.appendMessage(
                    groupId = group.id,
                    taskId = "interrupted-task",
                    role = BotGroupMessageRole.BOT,
                    status = BotGroupMessageStatus.RUNNING,
                    text = "partial work",
                    senderBotId = alpha.id,
                    senderName = alpha.name,
                    senderAgent = alpha.agent.displayName,
                    senderModel = botGroupModelAttribution(alpha),
                )!!
            val reloadedGroups = BotGroupRepository(groupStore, botExists = { bots.blob(it) != null })
            val recovered = reloadedGroups.messagesFor(group.id).first { it.id == interrupted.id }
            assertEquals(BotGroupMessageStatus.FAILED, recovered.status)
            assertTrue(recovered.error!!.contains("中断"))
            assertEquals("partial work", recovered.text)

            val recoveryOrchestrator = BotGroupOrchestrator(reloadedGroups, bots, executor, scope)
            executor.calls.clear()
            executor.behavior = { request, _ -> BotGroupTurnResult.completed("recovered reply from ${request.bot.name}") }
            assertTrue(recoveryOrchestrator.retryMessage(group.id, interrupted.id))
            val retryState = recoveryOrchestrator.awaitGroupIdle(group.id, "interrupted-task", 10_000)
            assertEquals(BotGroupRunStatus.COMPLETED, retryState!!.status)
            val fixed = reloadedGroups.messagesFor(group.id).first { it.id == interrupted.id }
            assertEquals(BotGroupMessageStatus.COMPLETED, fixed.status)
            assertEquals("recovered reply from Alpha", fixed.text)
            assertEquals(listOf(alpha.id), executor.calls.map { it.bot.id })
        }
    }

    @Test
    fun `service membership observer cleans deleted bots from groups and removes invalid groups`() {
        withHarness {
            val alpha = createBot("Alpha")
            val beta = createBot("Beta")
            val gamma = createBot("Gamma")
            val group = createGroup("Squad", listOf(alpha, beta, gamma))
            groups.saveMemberSession(group.id, beta.id, "local", "session-beta")
            val service = BotGroupService(groups, orchestrator, bots, scope)
            try {
                assertTrue(bots.delete(beta.id))
                withTimeout(5_000) {
                    service.groups.filter { it.firstOrNull()?.memberBotIds == listOf(alpha.id, gamma.id) }.first()
                }
                assertNull(groups.memberSession(group.id, beta.id))
                assertNotNull(groups.messagesFor(group.id))

                groups.appendMessage(group.id, "t", BotGroupMessageRole.USER, text = "hello")
                assertTrue(bots.delete(alpha.id))
                withTimeout(5_000) {
                    service.groups.filter { it.isEmpty() }.first()
                }
                assertTrue(groups.messages.value.isEmpty())
                assertTrue(groups.memberSession(group.id, gamma.id) == null)
            } finally {
                service.close()
            }
        }
    }
}
