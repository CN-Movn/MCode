package com.movn.mcode.v1.bots.group

import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotGroup
import com.movn.mcode.core.model.BotGroupExecutionMode
import com.movn.mcode.core.model.BotGroupMessage
import com.movn.mcode.core.model.BotGroupMessageRole
import com.movn.mcode.core.model.BotGroupMessageStatus
import com.movn.mcode.core.model.BotGroupOrchestration
import com.movn.mcode.core.model.BotMemory
import com.movn.mcode.v1.bots.BotRepository
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class BotGroupRunStatus {
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED,
}

/** Live (in-memory) state of the active/last orchestration run for one group. */
data class BotGroupRunState(
    val groupId: String,
    val taskId: String,
    val userMessageId: String,
    val status: BotGroupRunStatus = BotGroupRunStatus.RUNNING,
    val round: Int = 0,
    val queuedBotIds: Set<String> = emptySet(),
    val activeBotIds: Set<String> = emptySet(),
    val totalBotTurns: Int = 0,
    val completedTurns: Int = 0,
    val failedTurns: Int = 0,
    val maxTotalBotTurns: Int = BotGroupOrchestration.DEFAULT_MAX_TOTAL_BOT_TURNS,
    val startedAtMillis: Long = 0L,
    val finishedAtMillis: Long? = null,
    val error: String? = null,
)

sealed interface BotGroupSendResult {
    data class Accepted(
        val groupId: String,
        val taskId: String,
        val userMessage: BotGroupMessage,
        val plan: BotGroupRecipientPlan,
    ) : BotGroupSendResult

    data class Rejected(val reason: String) : BotGroupSendResult
}

/**
 * Real multi-Bot group orchestration engine.
 *
 * One user message becomes a task. The initial recipients come from [BotGroupMentions.resolveRecipients]
 * (explicit mentions, explicit targets, broadcast alias/toggle, or all members by default). Each
 * recipient runs through [executor] with its own Bot identity, model selection and private memory;
 * the shared transcript is attached only as group context. Completed replies are scanned for
 * `@OtherBot` mentions, which may trigger follow-up rounds bounded by the group's
 * [BotGroupOrchestration] (`maxAutoRounds`, `maxTotalBotTurns`, per-turn timeout) and cancellation.
 *
 * Execution errors are isolated per Bot: a failed/timed-out Bot marks only its own message and never
 * erases other members' replies. Queued/running messages are persisted and marked cancelled on
 * cancellation or interrupted on restart by [BotGroupRepository].
 */
class BotGroupOrchestrator(
    private val repository: BotGroupRepository,
    private val bots: BotRepository,
    private val executor: BotGroupTurnExecutor,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) {
    private val stateLock = Any()
    private val activeJobs = mutableMapOf<String, ActiveRun>()

    private val mutableRunStates = MutableStateFlow<Map<String, BotGroupRunState>>(emptyMap())
    val runStates: StateFlow<Map<String, BotGroupRunState>> = mutableRunStates.asStateFlow()

    private data class ActiveRun(
        val taskId: String,
        val job: Job,
    )

    private data class PendingTurn(
        val botId: String,
        val round: Int,
        val isFollowUp: Boolean,
        val triggerMessageId: String? = null,
        val triggerBotId: String? = null,
        val triggerBotName: String? = null,
        val triggerText: String? = null,
    )

    private data class TurnOutcome(
        val botId: String,
        val botName: String,
        val messageId: String,
        val status: BotGroupMessageStatus,
        val text: String,
        val error: String?,
    )

    fun sendUserMessage(
        groupId: String,
        text: String,
        broadcast: Boolean = false,
        targetBotIds: List<String>? = null,
    ): BotGroupSendResult {
        val normalizedText = text.trim()
        if (normalizedText.isEmpty()) return BotGroupSendResult.Rejected("消息不能为空")
        reconcileBotMembership()
        val group = repository.group(groupId)
            ?: return BotGroupSendResult.Rejected("群聊不存在或成员不足")
        val members = resolveMembers(group)
        if (members.size != group.memberBotIds.size || members.size < BotGroupOrchestration.MIN_MEMBERS) {
            reconcileBotMembership()
            return BotGroupSendResult.Rejected("群聊成员已变化，请检查成员后重试")
        }
        val memberRefs = members.map { BotGroupMemberRef(it.first, it.second.name) }
        val plan =
            BotGroupMentions.resolveRecipients(
                text = normalizedText,
                members = memberRefs,
                broadcastRequested = broadcast,
                explicitTargetBotIds = targetBotIds,
            )
        if (plan.recipientBotIds.isEmpty()) {
            return BotGroupSendResult.Rejected("未找到有效的接收 Bot")
        }
        synchronized(stateLock) {
            if (activeJobs[groupId]?.job?.isActive == true) {
                return BotGroupSendResult.Rejected("群聊正在回复中，请等待完成或先停止当前运行")
            }
        }
        val taskId = idGenerator()
        val now = clock()
        val userMessage =
            repository.appendMessage(
                groupId = groupId,
                taskId = taskId,
                role = BotGroupMessageRole.USER,
                status = BotGroupMessageStatus.COMPLETED,
                text = normalizedText,
                mentions = plan.matchedMentionBotIds,
                broadcast = plan.broadcast,
            ) ?: return BotGroupSendResult.Rejected("群聊不存在或已被删除")
        val initialRun =
            BotGroupRunState(
                groupId = groupId,
                taskId = taskId,
                userMessageId = userMessage.id,
                status = BotGroupRunStatus.RUNNING,
                round = 0,
                queuedBotIds = plan.recipientBotIds.toSet(),
                maxTotalBotTurns = group.orchestration.maxTotalBotTurns,
                startedAtMillis = now,
            )
        launchRun(
            groupId = groupId,
            taskId = taskId,
            runState = initialRun,
            block = {
                runTask(
                    group = group,
                    orchestration = group.orchestration,
                    taskId = taskId,
                    userMessage = userMessage,
                    initialRecipientIds = plan.recipientBotIds,
                    members = members,
                )
            },
        )
        return BotGroupSendResult.Accepted(
            groupId = groupId,
            taskId = taskId,
            userMessage = userMessage,
            plan = plan,
        )
    }

    /** Suspends until the current/last run for [groupId] leaves RUNNING (used by tests and UI). */
    suspend fun awaitGroupIdle(
        groupId: String,
        taskId: String? = null,
        timeoutMillis: Long = DEFAULT_AWAIT_TIMEOUT_MS,
    ): BotGroupRunState? =
        withTimeoutOrNull(timeoutMillis) {
            runStates
                .map { it[groupId] }
                .filterNotNull()
                .filter { state ->
                    state.status != BotGroupRunStatus.RUNNING && (taskId == null || state.taskId == taskId)
                }
                .first()
        }

    /** Cancels the active run for [groupId]; queued/running messages are marked cancelled. */
    fun cancelGroupRun(groupId: String): Boolean {
        val job =
            synchronized(stateLock) {
                activeJobs[groupId]?.job
            } ?: return false
        if (!job.isActive) return false
        job.cancel()
        return true
    }

    /** Re-runs one failed/cancelled/pending-approval Bot message in place. */
    fun retryMessage(
        groupId: String,
        messageId: String,
    ): Boolean {
        reconcileBotMembership()
        val group = repository.group(groupId) ?: return false
        val message = repository.messagesFor(groupId).firstOrNull { it.id == messageId } ?: return false
        if (message.role != BotGroupMessageRole.BOT) return false
        if (
            message.status != BotGroupMessageStatus.FAILED &&
            message.status != BotGroupMessageStatus.CANCELLED &&
            message.status != BotGroupMessageStatus.PENDING_APPROVAL
        ) {
            return false
        }
        val botId = message.senderBotId?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        if (botId !in group.memberBotIds) return false
        if (bots.blob(botId) == null) return false
        synchronized(stateLock) {
            if (activeJobs[groupId]?.job?.isActive == true) return false
        }
        val taskId = message.taskId
        val userMessage = repository.messagesFor(groupId).firstOrNull { it.taskId == taskId && it.role == BotGroupMessageRole.USER }
        val trigger = message.replyToMessageId?.let { id -> repository.messagesFor(groupId).firstOrNull { it.id == id } }
        val triggerBot = message.replyToBotId?.let { id -> bots.blob(id) }
        val pending =
            PendingTurn(
                botId = botId,
                round = message.round.coerceAtLeast(0),
                isFollowUp = message.replyToMessageId != null,
                triggerMessageId = message.replyToMessageId,
                triggerBotId = message.replyToBotId,
                triggerBotName = triggerBot?.name,
                triggerText = trigger?.text,
            )
        val reset =
            repository.updateMessage(groupId, messageId) { current ->
                current.copy(
                    status = BotGroupMessageStatus.QUEUED,
                    text = "",
                    error = null,
                    toolSummary = emptyList(),
                    sessionId = null,
                    runtimeId = null,
                    durationMillis = null,
                    updatedAtMillis = clock(),
                )
            } ?: return false
        val initialRun =
            BotGroupRunState(
                groupId = groupId,
                taskId = taskId,
                userMessageId = userMessage?.id ?: messageId,
                status = BotGroupRunStatus.RUNNING,
                round = pending.round,
                queuedBotIds = setOf(botId),
                maxTotalBotTurns = 1,
                startedAtMillis = clock(),
            )
        launchRun(
            groupId = groupId,
            taskId = taskId,
            runState = initialRun,
            block = {
                runRetry(group, taskId, reset, pending, userMessage?.text.orEmpty())
            },
        )
        return true
    }

    private fun launchRun(
        groupId: String,
        taskId: String,
        runState: BotGroupRunState,
        block: suspend () -> Unit,
    ) {
        lateinit var job: Job
        job =
            scope.launch(start = CoroutineStart.LAZY) {
                try {
                    block()
                } finally {
                    synchronized(stateLock) {
                        if (activeJobs[groupId]?.job === job) activeJobs.remove(groupId)
                    }
                }
            }
        synchronized(stateLock) {
            activeJobs[groupId] = ActiveRun(taskId, job)
            mutableRunStates.update { it + (groupId to runState) }
        }
        job.invokeOnCompletion {
            synchronized(stateLock) {
                if (activeJobs[groupId]?.job === job) activeJobs.remove(groupId)
            }
        }
        job.start()
    }

    private suspend fun runTask(
        group: BotGroup,
        orchestration: BotGroupOrchestration,
        taskId: String,
        userMessage: BotGroupMessage,
        initialRecipientIds: List<String>,
        members: List<Pair<String, Bot>>,
    ) {
        val groupId = group.id
        val memberRefs = members.map { BotGroupMemberRef(it.first, it.second.name) }
        val userText = userMessage.text
        var totalTurns = 0
        var completedTurns = 0
        var failedTurns = 0
        var lastError: String? = null
        var fatalError: String? = null
        var round = 0
        var pending: List<PendingTurn> =
            initialRecipientIds.map { PendingTurn(botId = it, round = 0, isFollowUp = false) }

        try {
            while (pending.isNotEmpty()) {
                currentCoroutineContext().ensureActive()
                val remainingTurns = orchestration.maxTotalBotTurns - totalTurns
                if (remainingTurns <= 0) {
                    appendSystemNotice(
                        groupId,
                        taskId,
                        round,
                        "已达到每条消息最多 ${orchestration.maxTotalBotTurns} 次 Bot 发言上限，已停止后续协作。",
                    )
                    break
                }
                if (round > orchestration.maxAutoRounds) {
                    appendSystemNotice(
                        groupId,
                        taskId,
                        round,
                        "已达到最多 ${orchestration.maxAutoRounds} 轮自动协作上限，未继续派发：${mentionNames(pending)}",
                    )
                    break
                }
                var roundItems = pending
                if (roundItems.size > remainingTurns) {
                    val dropped = roundItems.drop(remainingTurns)
                    roundItems = roundItems.take(remainingTurns)
                    appendSystemNotice(
                        groupId,
                        taskId,
                        round,
                        "已达到每条消息最多 ${orchestration.maxTotalBotTurns} 次 Bot 发言上限，未派发：${mentionNames(dropped)}",
                    )
                }
                val placeholders = mutableListOf<Pair<PendingTurn, BotGroupMessage>>()
                for (item in roundItems) {
                    currentCoroutineContext().ensureActive()
                    val bot = bots.blob(item.botId)
                    val placeholder =
                        repository.appendMessage(
                            groupId = groupId,
                            taskId = taskId,
                            role = BotGroupMessageRole.BOT,
                            status = BotGroupMessageStatus.QUEUED,
                            text = "",
                            round = round,
                            senderBotId = item.botId,
                            senderName = bot?.name,
                            senderRole = bot?.role,
                            senderAgent = bot?.agent?.displayName,
                            senderModel = bot?.let(::botGroupModelAttribution),
                            replyToMessageId = item.triggerMessageId,
                            replyToBotId = item.triggerBotId,
                        )
                    if (placeholder == null) {
                        fatalError = "群聊已被删除或消息保存失败"
                        break
                    }
                    placeholders += item to placeholder
                }
                if (placeholders.isEmpty()) break
                updateRunStateFor(groupId, taskId) { state ->
                    state.copy(
                        round = round,
                        queuedBotIds = placeholders.mapTo(linkedSetOf()) { it.first.botId },
                        activeBotIds = emptySet(),
                        totalBotTurns = totalTurns,
                        completedTurns = completedTurns,
                        failedTurns = failedTurns,
                    )
                }
                val outcomes: List<TurnOutcome> =
                    when (orchestration.mode) {
                        BotGroupExecutionMode.SEQUENTIAL -> {
                            val results = mutableListOf<TurnOutcome>()
                            for ((item, placeholder) in placeholders) {
                                currentCoroutineContext().ensureActive()
                                val outcome =
                                    executeTurn(
                                        group = group,
                                        orchestration = orchestration,
                                        taskId = taskId,
                                        userText = userText,
                                        placeholder = placeholder,
                                        item = item,
                                        memberRefs = memberRefs,
                                    )
                                results += outcome
                                totalTurns++
                                if (outcome.status == BotGroupMessageStatus.COMPLETED) {
                                    completedTurns++
                                } else {
                                    failedTurns++
                                    if (lastError == null) lastError = outcome.error
                                }
                                updateRunStateFor(groupId, taskId) { state ->
                                    state.copy(
                                        totalBotTurns = totalTurns,
                                        completedTurns = completedTurns,
                                        failedTurns = failedTurns,
                                    )
                                }
                            }
                            results
                        }
                        BotGroupExecutionMode.PARALLEL -> {
                            val results =
                                coroutineScope {
                                    placeholders
                                        .map { (item, placeholder) ->
                                            async {
                                                executeTurn(
                                                    group = group,
                                                    orchestration = orchestration,
                                                    taskId = taskId,
                                                    userText = userText,
                                                    placeholder = placeholder,
                                                    item = item,
                                                    memberRefs = memberRefs,
                                                )
                                            }
                                        }
                                        .awaitAll()
                                }
                            results.forEach { outcome ->
                                totalTurns++
                                if (outcome.status == BotGroupMessageStatus.COMPLETED) {
                                    completedTurns++
                                } else {
                                    failedTurns++
                                    if (lastError == null) lastError = outcome.error
                                }
                            }
                            updateRunStateFor(groupId, taskId) { state ->
                                state.copy(
                                    totalBotTurns = totalTurns,
                                    completedTurns = completedTurns,
                                    failedTurns = failedTurns,
                                )
                            }
                            results
                        }
                    }

                val followUps = LinkedHashMap<String, PendingTurn>()
                val memberIdSet = group.memberBotIds.toSet()
                for (outcome in outcomes) {
                    if (outcome.status != BotGroupMessageStatus.COMPLETED) continue
                    val mentioned =
                        BotGroupMentions.parseMentionedBotIds(outcome.text, memberRefs)
                            .filter { it != outcome.botId && it in memberIdSet }
                    for (targetId in mentioned) {
                        if (targetId !in followUps) {
                            followUps[targetId] =
                                PendingTurn(
                                    botId = targetId,
                                    round = round + 1,
                                    isFollowUp = true,
                                    triggerMessageId = outcome.messageId,
                                    triggerBotId = outcome.botId,
                                    triggerBotName = outcome.botName,
                                    triggerText = outcome.text,
                                )
                        }
                    }
                }
                if (followUps.isEmpty()) break
                val nextRound = round + 1
                if (nextRound > orchestration.maxAutoRounds) {
                    appendSystemNotice(
                        groupId,
                        taskId,
                        nextRound,
                        "已达到最多 ${orchestration.maxAutoRounds} 轮自动协作上限，未继续派发：${mentionNames(followUps.values.toList())}",
                    )
                    break
                }
                val remainingAfter = orchestration.maxTotalBotTurns - totalTurns
                if (remainingAfter <= 0) {
                    appendSystemNotice(
                        groupId,
                        taskId,
                        nextRound,
                        "已达到每条消息最多 ${orchestration.maxTotalBotTurns} 次 Bot 发言上限，未继续派发：${mentionNames(followUps.values.toList())}",
                    )
                    break
                }
                var nextItems = followUps.values.toList()
                if (nextItems.size > remainingAfter) {
                    val dropped = nextItems.drop(remainingAfter)
                    nextItems = nextItems.take(remainingAfter)
                    appendSystemNotice(
                        groupId,
                        taskId,
                        nextRound,
                        "已达到每条消息最多 ${orchestration.maxTotalBotTurns} 次 Bot 发言上限，未派发：${mentionNames(dropped)}",
                    )
                }
                round = nextRound
                pending = nextItems
            }

            val allFailed = totalTurns > 0 && completedTurns == 0 && failedTurns > 0
            val finalStatus =
                when {
                    fatalError != null -> BotGroupRunStatus.FAILED
                    allFailed -> BotGroupRunStatus.FAILED
                    else -> BotGroupRunStatus.COMPLETED
                }
            val finalError = fatalError ?: if (allFailed) lastError ?: "所有 Bot 回复均失败" else null
            updateRunStateFor(groupId, taskId) { state ->
                state.copy(
                    status = finalStatus,
                    queuedBotIds = emptySet(),
                    activeBotIds = emptySet(),
                    totalBotTurns = totalTurns,
                    completedTurns = completedTurns,
                    failedTurns = failedTurns,
                    finishedAtMillis = clock(),
                    error = finalError,
                )
            }
        } catch (cancellation: CancellationException) {
            withContext(NonCancellable) {
                repository.cancelActiveMessages(groupId, taskId, "已取消")
                updateRunStateFor(groupId, taskId) { state ->
                    state.copy(
                        status = BotGroupRunStatus.CANCELLED,
                        queuedBotIds = emptySet(),
                        activeBotIds = emptySet(),
                        totalBotTurns = totalTurns,
                        completedTurns = completedTurns,
                        failedTurns = failedTurns,
                        finishedAtMillis = clock(),
                        error = "已取消",
                    )
                }
            }
            throw cancellation
        } catch (error: Throwable) {
            withContext(NonCancellable) {
                failActiveMessages(groupId, taskId, "执行失败：${error.userMessage()}")
                updateRunStateFor(groupId, taskId) { state ->
                    state.copy(
                        status = BotGroupRunStatus.FAILED,
                        queuedBotIds = emptySet(),
                        activeBotIds = emptySet(),
                        totalBotTurns = totalTurns,
                        completedTurns = completedTurns,
                        failedTurns = failedTurns,
                        finishedAtMillis = clock(),
                        error = error.userMessage(),
                    )
                }
            }
        }
    }

    private suspend fun runRetry(
        group: BotGroup,
        taskId: String,
        placeholder: BotGroupMessage,
        pending: PendingTurn,
        userText: String,
    ) {
        val groupId = group.id
        val memberRefs = resolveMembers(group).map { BotGroupMemberRef(it.first, it.second.name) }
        try {
            val outcome =
                executeTurn(
                    group = group,
                    orchestration = group.orchestration.copy(maxTotalBotTurns = 1),
                    taskId = taskId,
                    userText = userText,
                    placeholder = placeholder,
                    item = pending,
                    memberRefs = memberRefs,
                )
            val finalStatus =
                if (outcome.status == BotGroupMessageStatus.COMPLETED) {
                    BotGroupRunStatus.COMPLETED
                } else if (outcome.status == BotGroupMessageStatus.CANCELLED) {
                    BotGroupRunStatus.CANCELLED
                } else {
                    BotGroupRunStatus.FAILED
                }
            updateRunStateFor(groupId, taskId) { state ->
                state.copy(
                    status = finalStatus,
                    queuedBotIds = emptySet(),
                    activeBotIds = emptySet(),
                    totalBotTurns = 1,
                    completedTurns = if (outcome.status == BotGroupMessageStatus.COMPLETED) 1 else 0,
                    failedTurns = if (outcome.status == BotGroupMessageStatus.COMPLETED) 0 else 1,
                    finishedAtMillis = clock(),
                    error = outcome.error,
                )
            }
        } catch (cancellation: CancellationException) {
            withContext(NonCancellable) {
                repository.updateMessage(groupId, placeholder.id) { message ->
                    if (
                        message.status == BotGroupMessageStatus.QUEUED ||
                        message.status == BotGroupMessageStatus.RUNNING
                    ) {
                        message.copy(
                            status = BotGroupMessageStatus.CANCELLED,
                            error = "已取消",
                            updatedAtMillis = clock(),
                        )
                    } else {
                        message
                    }
                }
                updateRunStateFor(groupId, taskId) { state ->
                    state.copy(
                        status = BotGroupRunStatus.CANCELLED,
                        queuedBotIds = emptySet(),
                        activeBotIds = emptySet(),
                        failedTurns = 1,
                        finishedAtMillis = clock(),
                        error = "已取消",
                    )
                }
            }
            throw cancellation
        } catch (error: Throwable) {
            withContext(NonCancellable) {
                repository.updateMessage(groupId, placeholder.id) { message ->
                    message.copy(
                        status = BotGroupMessageStatus.FAILED,
                        error = error.userMessage(),
                        updatedAtMillis = clock(),
                    )
                }
                updateRunStateFor(groupId, taskId) { state ->
                    state.copy(
                        status = BotGroupRunStatus.FAILED,
                        queuedBotIds = emptySet(),
                        activeBotIds = emptySet(),
                        failedTurns = 1,
                        finishedAtMillis = clock(),
                        error = error.userMessage(),
                    )
                }
            }
        }
    }

    @Suppress("LongParameterList", "LongMethod")
    private suspend fun executeTurn(
        group: BotGroup,
        orchestration: BotGroupOrchestration,
        taskId: String,
        userText: String,
        placeholder: BotGroupMessage,
        item: PendingTurn,
        memberRefs: List<BotGroupMemberRef>,
    ): TurnOutcome {
        val groupId = group.id
        val botId = item.botId
        val bot = bots.blob(botId)
        if (bot == null) {
            val failed =
                repository.updateMessage(groupId, placeholder.id) { message ->
                    message.copy(
                        status = BotGroupMessageStatus.FAILED,
                        error = "Bot 不存在或已删除",
                        updatedAtMillis = clock(),
                    )
                }
            updateRunStateFor(groupId, taskId) { state ->
                state.copy(
                    queuedBotIds = state.queuedBotIds - botId,
                    activeBotIds = state.activeBotIds - botId,
                )
            }
            return TurnOutcome(
                botId = botId,
                botName = placeholder.senderName ?: botId,
                messageId = failed?.id ?: placeholder.id,
                status = BotGroupMessageStatus.FAILED,
                text = failed?.text.orEmpty(),
                error = failed?.error ?: "Bot 不存在或已删除",
            )
        }
        val botMemory: BotMemory? = bots.memory(botId)?.takeIf { it.botId == botId }
        val groupMessages = repository.messagesFor(groupId)
        val memberNames = memberRefs.associate { it.botId to it.name }
        val groupContext =
            BotGroupPromptComposer.buildGroupContext(
                groupName = group.name,
                messages = groupMessages,
                memberNames = memberNames,
                excludeMessageId = placeholder.id,
            )
        val prompt =
            BotGroupPromptComposer.composeTurnPrompt(
                bot = bot,
                memory = botMemory,
                groupName = group.name,
                messages = groupMessages,
                taskText = userText,
                isFollowUp = item.isFollowUp,
                round = item.round,
                triggerBotName = item.triggerBotName,
                triggerText = item.triggerText,
                originalUserText = userText,
                excludeMessageId = placeholder.id,
                memberNames = memberNames,
            )
        val request =
            BotGroupTurnRequest(
                groupId = groupId,
                groupName = group.name,
                taskId = taskId,
                botMessageId = placeholder.id,
                bot = bot,
                memory = botMemory,
                prompt = prompt,
                taskText = userText,
                groupContext = groupContext,
                round = item.round,
                isFollowUp = item.isFollowUp,
                triggerMessageId = item.triggerMessageId,
                triggerBotId = item.triggerBotId,
                triggerBotName = item.triggerBotName,
                triggerText = item.triggerText,
                originalUserText = userText,
                timeoutMillis = orchestration.turnTimeoutMillis,
            )

        repository.updateMessage(groupId, placeholder.id) { message ->
            message.copy(
                status = BotGroupMessageStatus.RUNNING,
                error = null,
                senderBotId = bot.id,
                senderName = bot.name,
                senderRole = bot.role,
                senderAgent = bot.agent.displayName,
                senderModel = botGroupModelAttribution(bot),
                updatedAtMillis = clock(),
            )
        }
        updateRunStateFor(groupId, taskId) { state ->
            state.copy(
                queuedBotIds = state.queuedBotIds - botId,
                activeBotIds = state.activeBotIds + botId,
            )
        }

        val startedAt = clock()
        var lastPersistAt = startedAt
        val onEvent: suspend (BotGroupTurnEvent) -> Unit = { event ->
            when (event) {
                is BotGroupTurnEvent.SessionStarted -> {
                    repository.updateMessage(groupId, placeholder.id, persist = true) { message ->
                        message.copy(
                            sessionId = event.sessionId,
                            runtimeId = event.runtimeId,
                            updatedAtMillis = clock(),
                        )
                    }
                    val runtimeId = event.runtimeId?.takeIf { it.isNotBlank() }
                    if (runtimeId != null) {
                        runCatching {
                            repository.saveMemberSession(
                                groupId = groupId,
                                botId = bot.id,
                                runtimeId = runtimeId,
                                sessionId = event.sessionId,
                                workspacePath = bot.workingDirectory,
                                title = "群聊 ${group.name} · ${bot.name}",
                            )
                        }
                    }
                }
                is BotGroupTurnEvent.TextSnapshot -> {
                    val now = clock()
                    val persist = now - lastPersistAt >= STREAM_PERSIST_INTERVAL_MS
                    if (persist) lastPersistAt = now
                    repository.updateMessage(groupId, placeholder.id, persist = persist) { message ->
                        message.copy(text = event.text, updatedAtMillis = now)
                    }
                }
                is BotGroupTurnEvent.ToolSummaries -> {
                    repository.updateMessage(groupId, placeholder.id, persist = false) { message ->
                        message.copy(toolSummary = event.tools, updatedAtMillis = clock())
                    }
                }
                is BotGroupTurnEvent.Status -> {
                    if (
                        event.status == BotGroupMessageStatus.PENDING_APPROVAL ||
                        event.status == BotGroupMessageStatus.RUNNING
                    ) {
                        repository.updateMessage(groupId, placeholder.id, persist = false) { message ->
                            message.copy(status = event.status, updatedAtMillis = clock())
                        }
                    }
                }
                is BotGroupTurnEvent.PendingApproval -> {
                    repository.updateMessage(groupId, placeholder.id, persist = false) { message ->
                        message.copy(
                            status = BotGroupMessageStatus.PENDING_APPROVAL,
                            error =
                                message.error
                                    ?: event.detail?.takeIf { it.isNotBlank() }
                                    ?: "等待手动批准：${event.kind}",
                            updatedAtMillis = clock(),
                        )
                    }
                }
            }
        }

        val rawResult: BotGroupTurnResult? =
            try {
                withTimeoutOrNull(orchestration.turnTimeoutMillis) {
                    executor.execute(request, onEvent)
                }
            } catch (cancellation: CancellationException) {
                withContext(NonCancellable) {
                    repository.updateMessage(groupId, placeholder.id, persist = true) { message ->
                        if (
                            message.status == BotGroupMessageStatus.QUEUED ||
                            message.status == BotGroupMessageStatus.RUNNING
                        ) {
                            message.copy(
                                status = BotGroupMessageStatus.CANCELLED,
                                error = "已取消",
                                updatedAtMillis = clock(),
                            )
                        } else {
                            message
                        }
                    }
                    updateRunStateFor(groupId, taskId) { state ->
                        state.copy(
                            queuedBotIds = state.queuedBotIds - botId,
                            activeBotIds = state.activeBotIds - botId,
                        )
                    }
                }
                throw cancellation
            } catch (error: Throwable) {
                BotGroupTurnResult.failed(
                    error = error.userMessage(),
                    durationMillis = (clock() - startedAt).coerceAtLeast(0L),
                )
            }

        val currentMessage = repository.messagesFor(groupId).firstOrNull { it.id == placeholder.id }
        val existingText = currentMessage?.text.orEmpty()
        val duration = (clock() - startedAt).coerceAtLeast(0L)
        val result: BotGroupTurnResult =
            if (rawResult == null) {
                BotGroupTurnResult.failed(
                    error = "执行超时（${orchestration.turnTimeoutMillis / 1_000} 秒）",
                    text = existingText,
                    sessionId = currentMessage?.sessionId,
                    runtimeId = currentMessage?.runtimeId,
                    durationMillis = duration,
                    toolSummary = currentMessage?.toolSummary.orEmpty(),
                )
            } else {
                rawResult
            }
        val normalizedStatus =
            when (result.status) {
                BotGroupMessageStatus.COMPLETED,
                BotGroupMessageStatus.FAILED,
                BotGroupMessageStatus.CANCELLED,
                BotGroupMessageStatus.PENDING_APPROVAL -> result.status
                BotGroupMessageStatus.QUEUED,
                BotGroupMessageStatus.RUNNING -> BotGroupMessageStatus.FAILED
            }
        val finalText = result.text.ifBlank { existingText }
        val finalError =
            when (normalizedStatus) {
                BotGroupMessageStatus.COMPLETED -> null
                BotGroupMessageStatus.FAILED ->
                    result.error?.takeIf { it.isNotBlank() }
                        ?: if (result.status == BotGroupMessageStatus.QUEUED || result.status == BotGroupMessageStatus.RUNNING) {
                            "执行器返回了未完成状态"
                        } else {
                            "执行失败"
                        }
                BotGroupMessageStatus.CANCELLED -> result.error?.takeIf { it.isNotBlank() } ?: "已取消"
                BotGroupMessageStatus.PENDING_APPROVAL ->
                    result.error?.takeIf { it.isNotBlank() } ?: "等待手动批准或回答"
                else -> result.error
            }
        val outputMentions =
            if (normalizedStatus == BotGroupMessageStatus.COMPLETED) {
                BotGroupMentions.parseMentionedBotIds(finalText, memberRefs)
                    .filter { it != bot.id && it in group.memberBotIds }
            } else {
                emptyList()
            }
        val sessionId = result.sessionId ?: currentMessage?.sessionId
        val runtimeId = result.runtimeId ?: currentMessage?.runtimeId
        val finalMessage =
            repository.updateMessage(groupId, placeholder.id, persist = true) { message ->
                message.copy(
                    status = normalizedStatus,
                    text = finalText,
                    error = finalError,
                    toolSummary = if (result.toolSummary.isNotEmpty()) result.toolSummary else message.toolSummary,
                    sessionId = sessionId,
                    runtimeId = runtimeId,
                    durationMillis = result.durationMillis.takeIf { it > 0L } ?: duration,
                    mentions = outputMentions,
                    updatedAtMillis = clock(),
                )
            }
        if (runtimeId != null && sessionId != null && normalizedStatus != BotGroupMessageStatus.FAILED) {
            runCatching {
                repository.saveMemberSession(
                    groupId = groupId,
                    botId = bot.id,
                    runtimeId = runtimeId,
                    sessionId = sessionId,
                    workspacePath = bot.workingDirectory,
                    title = "群聊 ${group.name} · ${bot.name}",
                )
            }
        }
        updateRunStateFor(groupId, taskId) { state ->
            state.copy(
                queuedBotIds = state.queuedBotIds - botId,
                activeBotIds = state.activeBotIds - botId,
            )
        }
        return TurnOutcome(
            botId = botId,
            botName = bot.name,
            messageId = finalMessage?.id ?: placeholder.id,
            status = normalizedStatus,
            text = finalText,
            error = finalError,
        )
    }

    private fun reconcileBotMembership() {
        runCatching {
            val ids = bots.bots.value.mapTo(mutableSetOf()) { it.id }
            repository.syncWithBots(ids)
        }
    }

    private fun resolveMembers(group: BotGroup): List<Pair<String, Bot>> =
        group.memberBotIds.mapNotNull { id -> bots.blob(id)?.let { id to it } }

    private fun updateRunStateFor(
        groupId: String,
        taskId: String,
        transform: (BotGroupRunState) -> BotGroupRunState,
    ) {
        mutableRunStates.update { map ->
            val current = map[groupId]
            if (current == null || current.taskId != taskId) {
                map
            } else {
                map + (groupId to transform(current))
            }
        }
    }

    private fun appendSystemNotice(
        groupId: String,
        taskId: String,
        round: Int,
        text: String,
    ) {
        runCatching {
            repository.appendMessage(
                groupId = groupId,
                taskId = taskId,
                role = BotGroupMessageRole.SYSTEM,
                status = BotGroupMessageStatus.COMPLETED,
                text = text,
                round = round,
            )
        }
    }

    private fun failActiveMessages(
        groupId: String,
        taskId: String,
        error: String,
    ) {
        val activeIds =
            repository.messagesFor(groupId)
                .filter {
                    it.taskId == taskId &&
                        (it.status == BotGroupMessageStatus.QUEUED || it.status == BotGroupMessageStatus.RUNNING)
                }
                .map { it.id }
        activeIds.forEach { id ->
            runCatching {
                repository.updateMessage(groupId, id) { message ->
                    if (
                        message.status == BotGroupMessageStatus.QUEUED ||
                        message.status == BotGroupMessageStatus.RUNNING
                    ) {
                        message.copy(
                            status = BotGroupMessageStatus.FAILED,
                            error = error,
                            updatedAtMillis = clock(),
                        )
                    } else {
                        message
                    }
                }
            }
        }
    }

    private fun mentionNames(turns: List<PendingTurn>): String =
        turns.joinToString("、") { turn ->
            val name = bots.blob(turn.botId)?.name ?: turn.botId
            "@$name"
        }

    private fun Throwable.userMessage(): String =
        message?.trim()?.takeIf { it.isNotEmpty() } ?: javaClass.simpleName

    companion object {
        private const val STREAM_PERSIST_INTERVAL_MS = 300L
        const val DEFAULT_AWAIT_TIMEOUT_MS = 20 * 60_000L
    }
}
