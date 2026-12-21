package com.movn.mcode.v1.bots.group

import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotGroupMessageStatus
import com.movn.mcode.core.model.BotGroupToolSummary
import com.movn.mcode.core.model.ModelSelection
import com.yugahashimoto.andcode.core.api.OpenCodeEvent
import com.yugahashimoto.andcode.core.api.OpenCodeMessage
import com.yugahashimoto.andcode.core.api.OpenCodePart
import com.yugahashimoto.andcode.core.api.PromptRequest
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import com.yugahashimoto.andcode.core.api.withoutOpenCodeZen
import com.yugahashimoto.andcode.data.repository.RuntimeActivityRepository
import com.yugahashimoto.andcode.runtime.PermissionResponse
import com.yugahashimoto.andcode.runtime.RuntimeRegistry
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.RuntimeType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Decoupled runtime candidate used to resolve a Bot's own agent to a runtime target. */
data class BotGroupRuntimeCandidate(
    val id: String,
    val agentId: String?,
    val remoteOpenCode: Boolean = false,
    val connected: Boolean = false,
    val unavailable: Boolean = false,
)

/** The user's preferred default model, used when a Bot is left on "default model". */
data class BotGroupDefaultModelSelection(
    val providerId: String? = null,
    val modelId: String? = null,
    val agentId: String? = null,
)

internal data class ResolvedBotGroupModelSelection(
    val providerId: String?,
    val modelId: String?,
    val agentId: String?,
)

/**
 * Resolves the model sent for a group turn. A Bot with an explicit provider+model keeps it; a Bot
 * left on "default model" follows the same app-level default choice as an individual Bot chat
 * instead of prompting with no model at all.
 */
internal fun resolveBotGroupModelSelection(
    selection: ModelSelection?,
    preferred: BotGroupDefaultModelSelection?,
    providers: ProviderCatalog?,
): ResolvedBotGroupModelSelection {
    val selectedProvider = selection?.providerId?.trim()?.takeIf { it.isNotEmpty() }
    val selectedModel = selection?.modelId?.trim()?.takeIf { it.isNotEmpty() }
    val selectionAgent = selection?.agentId?.trim()?.takeIf { it.isNotEmpty() }
    if (selectedProvider != null && selectedModel != null) {
        return ResolvedBotGroupModelSelection(selectedProvider, selectedModel, selectionAgent)
    }
    val catalog = providers?.withoutOpenCodeZen()
    val connected = catalog?.connected.orEmpty().toSet()
    val usable =
        catalog
            ?.all
            .orEmpty()
            .filter { provider ->
                (connected.isEmpty() || provider.id in connected) &&
                    provider.models.values.any { model -> model.status != "deprecated" }
            }
    val preferredProvider = preferred?.providerId?.trim()?.takeIf { it.isNotEmpty() }
    val provider = usable.firstOrNull { it.id == preferredProvider } ?: usable.firstOrNull()
    val preferredModel = preferred?.modelId?.trim()?.takeIf { it.isNotEmpty() }
    val modelId =
        if (provider != null && provider.id == preferredProvider) {
            preferredModel?.takeIf { id -> provider.models[id]?.status != "deprecated" }
                ?: provider.models.entries.firstOrNull { it.value.status != "deprecated" }?.key
        } else {
            provider?.models?.entries?.firstOrNull { it.value.status != "deprecated" }?.key
        }
    val agentId =
        selectionAgent
            ?: if (selection == null) {
                preferred?.agentId?.trim()?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
    return ResolvedBotGroupModelSelection(provider?.id, modelId, agentId)
}

/**
 * Pure runtime resolution shared by the production executor: only a runtime that speaks the Bot's
 * current agent is eligible. A remote target with no local agent speaks OpenCode's protocol, so it
 * is eligible for OpenCode Bots only. A Bot's agent never falls back to another agent's runtime.
 */
fun resolveBotGroupRuntimeId(
    botAgentId: String,
    candidates: List<BotGroupRuntimeCandidate>,
): String? {
    val usable =
        candidates.filter { candidate ->
            candidate.id.isNotBlank() &&
                (if (candidate.agentId == null) candidate.remoteOpenCode && botAgentId == AgentKind.OPENCODE.id else candidate.agentId == botAgentId) &&
                !candidate.unavailable
        }
    if (usable.isEmpty()) return null
    return usable.firstOrNull { it.connected }?.id
        ?: usable.firstOrNull { !it.unavailable }?.id
        ?: null
}

/**
 * Production [BotGroupTurnExecutor] backed by the app's real runtime targets.
 *
 * For every Bot turn it:
 * 1. Resolves a runtime matching that Bot's current agent (never a wrong-agent runtime).
 * 2. Opens a fresh runtime session in the Bot's own working directory (kept independent from the
 *    Bot's individual conversations; only the group store records the latest member session id).
 * 3. Sends the composed prompt (Bot identity/instructions/private memory + group context only)
 *    through the runtime's real `sendMessage` with the Bot's own provider/model/agent/variant and,
 *    when known, Codex service tier.
 * 4. Streams assistant text/tool summaries from the shared activity event stream, settles on
 *    `session.idle`/`session.status idle` with a transcript polling fallback, and aborts the runtime
 *    session when cancelled, timed out or paused for approval.
 *
 * Permission handling: when `shouldAutoAccept()` is true (the app's auto-accept preference),
 * permission asks are answered ONCE without remembering. Otherwise the turn stops honestly with
 * [BotGroupMessageStatus.PENDING_APPROVAL] and an explanatory error instead of faking tool
 * execution; questions likewise end as PENDING_APPROVAL. The UI shows that state and allows retry.
 */
class RuntimeBotGroupTurnExecutor(
    private val runtimeRegistry: RuntimeRegistry,
    private val eventsForRuntime: (String) -> Flow<OpenCodeEvent>,
    private val shouldAutoAccept: () -> Boolean,
    private val unavailableMessage: (String) -> String,
    private val clock: () -> Long = System::currentTimeMillis,
    private val preferredModel: () -> BotGroupDefaultModelSelection? = { null },
    private val fallbackProviders: (String) -> ProviderCatalog? = { null },
) : BotGroupTurnExecutor {
    constructor(
        runtimeRegistry: RuntimeRegistry,
        activityRepository: RuntimeActivityRepository,
        shouldAutoAccept: () -> Boolean,
        unavailableMessage: (String) -> String,
        clock: () -> Long = System::currentTimeMillis,
    ) : this(
        runtimeRegistry = runtimeRegistry,
        eventsForRuntime = activityRepository.events::forRuntime,
        shouldAutoAccept = shouldAutoAccept,
        unavailableMessage = unavailableMessage,
        clock = clock,
    )

    override suspend fun execute(
        request: BotGroupTurnRequest,
        onEvent: suspend (BotGroupTurnEvent) -> Unit,
    ): BotGroupTurnResult {
        val startedAt = clock()
        fun duration(): Long = (clock() - startedAt).coerceAtLeast(0L)

        val candidates =
            runtimeRegistry.targets.value.map { target ->
                val state = target.state.value
                BotGroupRuntimeCandidate(
                    id = target.id,
                    agentId = target.agent?.id,
                    remoteOpenCode = target.agent == null && target.type == RuntimeType.REMOTE,
                    connected = state is RuntimeState.Connected,
                    unavailable = state is RuntimeState.Unavailable || state is RuntimeState.Failed,
                )
            }
        val runtimeId = resolveBotGroupRuntimeId(request.bot.agent.id, candidates)
            ?: return BotGroupTurnResult.failed(
                error = unavailableMessage(request.bot.agent.displayName),
                durationMillis = duration(),
            )
        val target = runtimeRegistry.target(runtimeId)
            ?: return BotGroupTurnResult.failed(
                error = "运行时目标已不可用，请重新连接后重试。",
                durationMillis = duration(),
            )

        if (target.state.value !is RuntimeState.Connected) {
            val connectResult =
                runCatching {
                    withTimeoutOrNull(CONNECT_TIMEOUT_MS) { target.connect() }
                }.getOrNull()
            val connected = connectResult?.isSuccess == true || target.state.value is RuntimeState.Connected
            if (!connected) {
                val reason =
                    when (val state = target.state.value) {
                        is RuntimeState.Unavailable -> state.reason
                        is RuntimeState.Failed -> state.message
                        else -> connectResult?.exceptionOrNull()?.message
                    }
                return BotGroupTurnResult.failed(
                    error = "无法连接 ${request.bot.agent.displayName} 运行时${reason?.takeIf { it.isNotBlank() }?.let { "：$it" }.orEmpty()}",
                    durationMillis = duration(),
                )
            }
        }

        val requestedWorkspace = request.bot.workingDirectory.trim().takeIf { it.isNotEmpty() }
        val workspace =
            if (target.type == RuntimeType.LOCAL && requestedWorkspace != null) {
                com.yugahashimoto.andcode.feature.workspace.WorkspaceFolders.sanitizedDefaultWorkspacePath(requestedWorkspace)
            } else {
                requestedWorkspace
            }
        val session =
            try {
                target.createSession(
                    title = "群聊 ${request.groupName} · ${request.bot.name}".take(160),
                    directory = workspace,
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                return BotGroupTurnResult.failed(
                    error = "创建运行时会话失败：${error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName}",
                    durationMillis = duration(),
                )
            }
        val sessionId = session.id
        runCatching { onEvent(BotGroupTurnEvent.SessionStarted(sessionId, target.id)) }

        val selection = request.bot.modelSelection
        val preferred = preferredModel()
        val catalog =
            if (
                !selection?.providerId.isNullOrBlank() &&
                !selection?.modelId.isNullOrBlank()
            ) {
                null
            } else {
                resolveFallbackProviders(target)
            }
        val resolvedModel = resolveBotGroupModelSelection(selection, preferred, catalog)
        val serviceTier = resolveCodexServiceTier(target, request.bot)
        val promptRequest =
            PromptRequest(
                text = request.prompt,
                providerId = resolvedModel.providerId,
                modelId = resolvedModel.modelId,
                agent = resolvedModel.agentId,
                variant = selection?.reasoningEffortId?.trim()?.takeIf { it.isNotEmpty() },
                serviceTier = serviceTier,
            )

        var sessionSettled = false
        try {
            val raw =
                coroutineScope {
                    val outcome = CompletableDeferred<RawTurnOutcome>()
                    val assistantRoles = mutableMapOf<String, String>()
                    val assistantTexts = LinkedHashMap<String, LinkedHashMap<String, String>>()
                    val toolSummaries = LinkedHashMap<String, BotGroupToolSummary>()
                    var lastStreamedText = ""
                    var lastTools: List<BotGroupToolSummary> = emptyList()

                    suspend fun emitTextSnapshot() {
                        val text =
                            assistantTexts.values
                                .map { parts -> parts.values.joinToString("") }
                                .filter { it.isNotBlank() }
                                .joinToString("\n\n")
                        if (text != lastStreamedText) {
                            lastStreamedText = text
                            runCatching { onEvent(BotGroupTurnEvent.TextSnapshot(text)) }
                        }
                    }

                    suspend fun emitTools() {
                        val tools = toolSummaries.values.toList()
                        if (tools != lastTools) {
                            lastTools = tools
                            runCatching { onEvent(BotGroupTurnEvent.ToolSummaries(tools)) }
                        }
                    }

                    suspend fun completeFromTranscriptOrStream() {
                        if (outcome.isCompleted) return
                        // Best-effort final transcript read for authoritative text/tools/errors.
                        val messagesResult = runCatching { target.listMessages(sessionId) }
                        val messages = messagesResult.getOrNull()
                        if (messages != null) {
                            val newest = messages.lastOrNull()?.info
                            val error = newest?.error
                            if (error != null) {
                                outcome.complete(
                                    if (error.isAbort) {
                                        RawTurnOutcome.Cancelled(error.message ?: "已中止")
                                    } else {
                                        RawTurnOutcome.Failed(error.message ?: error.name ?: "运行时错误")
                                    },
                                )
                                return
                            }
                        }
                        val text = messages?.let(::extractAssistantReply).orEmpty().ifBlank { lastStreamedText }
                        val tools =
                            messages?.let(::extractToolSummary).orEmpty().ifEmpty { toolSummaries.values.toList() }
                        outcome.complete(RawTurnOutcome.Completed(text, tools))
                    }

                    val eventJob =
                        launch(start = CoroutineStart.UNDISPATCHED) {
                            try {
                                eventsForRuntime(target.id).collect { event ->
                                    when (event) {
                                        is OpenCodeEvent.MessageUpdated -> {
                                            if (event.info.sessionId == sessionId) {
                                                assistantRoles[event.info.id] = event.info.role
                                                if (event.info.role == "assistant") {
                                                    assistantTexts.getOrPut(event.info.id) { LinkedHashMap() }
                                                }
                                            }
                                        }
                                        is OpenCodeEvent.MessagePartUpdated -> {
                                            val part = event.part
                                            if (part.sessionId != null && part.sessionId != sessionId) return@collect
                                            handlePartUpdated(
                                                part = part,
                                                assistantRoles = assistantRoles,
                                                assistantTexts = assistantTexts,
                                                toolSummaries = toolSummaries,
                                                emitTextSnapshot = { emitTextSnapshot() },
                                                emitTools = { emitTools() },
                                            )
                                        }
                                        is OpenCodeEvent.MessagePartDelta -> {
                                            if (event.sessionId != sessionId) return@collect
                                            if (event.field != "text") return@collect
                                            if (assistantRoles[event.messageId] == "user") return@collect
                                            val parts = assistantTexts.getOrPut(event.messageId) { LinkedHashMap() }
                                            val previous = parts[event.partId].orEmpty()
                                            parts[event.partId] = event.textAfter(previous)
                                            emitTextSnapshot()
                                        }
                                        is OpenCodeEvent.PermissionAsked -> {
                                            val permission = event.request
                                            if (permission.sessionId != sessionId) return@collect
                                            if (shouldAutoAccept()) {
                                                val permissionResult =
                                                    runCatching {
                                                        target.respondToPermission(
                                                            sessionId,
                                                            permission.id,
                                                            PermissionResponse.ONCE,
                                                            remember = false,
                                                        )
                                                    }
                                                val error = permissionResult.exceptionOrNull()
                                                if (error != null) {
                                                    outcome.complete(
                                                        RawTurnOutcome.Failed(
                                                            "自动批准权限失败：${error.message ?: error.javaClass.simpleName}",
                                                        ),
                                                    )
                                                } else if (permissionResult.getOrNull() != true && !outcome.isCompleted) {
                                                    outcome.complete(
                                                        RawTurnOutcome.Failed("自动批准权限失败：${permission.permission}"),
                                                    )
                                                }
                                            } else {
                                                runCatching {
                                                    onEvent(
                                                        BotGroupTurnEvent.PendingApproval(
                                                            kind = permission.permission,
                                                            detail = "需要手动批准权限：${permission.permission}",
                                                        ),
                                                    )
                                                }
                                                outcome.complete(
                                                    RawTurnOutcome.PendingApproval(
                                                        "需要手动批准权限：${permission.permission}；请开启自动允许权限或到独立会话中手动处理。",
                                                    ),
                                                )
                                            }
                                        }
                                        is OpenCodeEvent.QuestionAsked -> {
                                            val question = event.request
                                            if (question.sessionId != sessionId) return@collect
                                            val prompt = question.questions.firstOrNull()?.question?.take(160).orEmpty()
                                            runCatching {
                                                onEvent(
                                                    BotGroupTurnEvent.PendingApproval(
                                                        kind = "question",
                                                        detail = "Agent 正在等待回答：$prompt",
                                                    ),
                                                )
                                            }
                                            outcome.complete(
                                                RawTurnOutcome.PendingApproval(
                                                    "Agent 需要用户回答问题${prompt.takeIf { it.isNotBlank() }?.let { "：$it" }.orEmpty()}；群聊后台运行无法代为回答。",
                                                ),
                                            )
                                        }
                                        is OpenCodeEvent.SessionIdle -> {
                                            if (event.sessionId == sessionId) completeFromTranscriptOrStream()
                                        }
                                        is OpenCodeEvent.SessionStatusChanged -> {
                                            if (event.sessionId == sessionId && event.status == "idle") {
                                                completeFromTranscriptOrStream()
                                            }
                                        }
                                        is OpenCodeEvent.SessionError -> {
                                            if (event.sessionId == null || event.sessionId == sessionId) {
                                                if (event.isAbort) {
                                                    outcome.complete(RawTurnOutcome.Cancelled(event.message ?: "已中止"))
                                                } else {
                                                    outcome.complete(
                                                        RawTurnOutcome.Failed(
                                                            event.message?.takeIf { it.isNotBlank() }
                                                                ?: event.name?.takeIf { it.isNotBlank() }
                                                                ?: "运行时错误",
                                                        ),
                                                    )
                                                }
                                            }
                                        }
                                        else -> Unit
                                    }
                                }
                            } catch (cancellation: CancellationException) {
                                throw cancellation
                            } catch (_: Exception) {
                                // Event stream dropped; transcript polling below still settles the turn.
                            }
                        }

                    val pollJob =
                        launch {
                            while (isActive && !outcome.isCompleted) {
                                delay(TRANSCRIPT_POLL_INTERVAL_MS)
                                val messages = runCatching { target.listMessages(sessionId) }.getOrNull() ?: continue
                                val newest = messages.lastOrNull()?.info ?: continue
                                if (newest.role == "user") continue
                                val error = newest.error
                                when {
                                    error != null && error.isAbort -> {
                                        outcome.complete(RawTurnOutcome.Cancelled(error.message ?: "已中止"))
                                    }
                                    error != null -> {
                                        outcome.complete(
                                            RawTurnOutcome.Failed(error.message ?: error.name ?: "运行时错误"),
                                        )
                                    }
                                    newest.time.completed != null -> {
                                        outcome.complete(
                                            RawTurnOutcome.Completed(
                                                text = extractAssistantReply(messages),
                                                tools = extractToolSummary(messages),
                                            ),
                                        )
                                    }
                                }
                            }
                        }

                    try {
                        try {
                            target.sendMessage(sessionId, promptRequest)
                        } catch (cancellation: CancellationException) {
                            throw cancellation
                        } catch (error: Exception) {
                            if (!outcome.isCompleted) {
                                outcome.complete(
                                    RawTurnOutcome.Failed(
                                        "发送消息失败：${error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName}",
                                    ),
                                )
                            }
                        }
                        val settled = outcome.await()
                        eventJob.cancel()
                        pollJob.cancel()
                        settled
                    } finally {
                        eventJob.cancel()
                        pollJob.cancel()
                    }
                }
            val durationMillis = duration()
            return when (raw) {
                is RawTurnOutcome.Completed -> {
                    sessionSettled = true
                    BotGroupTurnResult.completed(
                        text = raw.text,
                        sessionId = sessionId,
                        runtimeId = target.id,
                        durationMillis = durationMillis,
                        toolSummary = raw.tools,
                    )
                }
                is RawTurnOutcome.Failed -> {
                    sessionSettled = true
                    BotGroupTurnResult.failed(
                        error = raw.message,
                        sessionId = sessionId,
                        runtimeId = target.id,
                        durationMillis = durationMillis,
                    )
                }
                is RawTurnOutcome.Cancelled -> {
                    sessionSettled = true
                    BotGroupTurnResult.cancelled(
                        text = "",
                        error = raw.reason,
                        sessionId = sessionId,
                        runtimeId = target.id,
                        durationMillis = durationMillis,
                    )
                }
                is RawTurnOutcome.PendingApproval -> {
                    // Abort the runtime session in finally: a paused tool must not keep running.
                    BotGroupTurnResult.pendingApproval(
                        error = raw.message,
                        sessionId = sessionId,
                        runtimeId = target.id,
                        durationMillis = durationMillis,
                    )
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            return BotGroupTurnResult.failed(
                error = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName,
                sessionId = sessionId,
                runtimeId = target.id,
                durationMillis = duration(),
            )
        } finally {
            if (!sessionSettled) {
                runCatching {
                    withContext(NonCancellable) {
                        target.abortSession(sessionId)
                    }
                }
            }
        }
    }

    private suspend fun handlePartUpdated(
        part: OpenCodePart,
        assistantRoles: MutableMap<String, String>,
        assistantTexts: LinkedHashMap<String, LinkedHashMap<String, String>>,
        toolSummaries: LinkedHashMap<String, BotGroupToolSummary>,
        emitTextSnapshot: suspend () -> Unit,
        emitTools: suspend () -> Unit,
    ) {
        val messageId = part.messageId ?: return
        if (assistantRoles[messageId] == "user") return
        when (part.type) {
            "text" -> {
                val parts = assistantTexts.getOrPut(messageId) { LinkedHashMap() }
                val partId = part.id ?: "text-$messageId-${parts.size}"
                parts[partId] = part.text.orEmpty()
                emitTextSnapshot()
            }
            "tool" -> {
                val toolName = part.tool?.takeIf { it.isNotBlank() } ?: "tool"
                val state = part.state.orEmpty()
                val status =
                    (state["status"] as? JsonPrimitive)?.contentOrNull
                        ?.takeIf { it.isNotBlank() }
                        ?: "completed"
                val title =
                    (state["title"] as? JsonPrimitive)?.contentOrNull
                        ?.takeIf { it.isNotBlank() }
                        ?: (state["input"] as? JsonPrimitive)?.contentOrNull?.lineSequence()?.firstOrNull()?.take(120)
                val key =
                    part.id
                        ?: part.callID
                        ?: "$messageId:$toolName:${toolSummaries.size}"
                toolSummaries[key] =
                    BotGroupToolSummary(
                        name = toolName,
                        status = status,
                        title = title,
                    )
                emitTools()
            }
        }
    }

    private suspend fun resolveFallbackProviders(target: RuntimeTarget): ProviderCatalog? {
        fallbackProviders(target.id)?.takeIf { it.all.isNotEmpty() }?.let { return it }
        return try {
            withTimeoutOrNull(PROVIDER_LOOKUP_TIMEOUT_MS) { target.listProviders() }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun resolveCodexServiceTier(
        target: RuntimeTarget,
        bot: Bot,
    ): String? {
        if (bot.agent != AgentKind.CODEX) return null
        val selection = bot.modelSelection ?: return null
        val fastMode = selection.fastMode ?: return null
        val providerId = selection.providerId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val modelId = selection.modelId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val providers =
            runCatching {
                withTimeoutOrNull(SERVICE_TIER_LOOKUP_TIMEOUT_MS) { target.listProviders() }
            }.getOrNull() ?: return null
        val model = providers.all.firstOrNull { it.id == providerId }?.models?.get(modelId) ?: return null
        val fastTier = model.codexFastServiceTier ?: return null
        return if (fastMode) fastTier else "default"
    }

    private fun extractAssistantReply(messages: List<OpenCodeMessage>): String {
        val assistant = messages.filter { it.info.role == "assistant" }
        val lastText =
            assistant.asReversed().firstOrNull { it.text.isNotBlank() }?.text
        if (lastText != null) return lastText
        return assistant.map { it.text.trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")
    }

    private fun extractToolSummary(messages: List<OpenCodeMessage>): List<BotGroupToolSummary> {
        val tools = mutableListOf<BotGroupToolSummary>()
        messages
            .filter { it.info.role == "assistant" }
            .forEach { message ->
                message.parts
                    .filter { it.type == "tool" }
                    .forEach { part ->
                        val state = part.state.orEmpty()
                        val name = part.tool?.takeIf { it.isNotBlank() } ?: "tool"
                        val status =
                            (state["status"] as? JsonPrimitive)?.contentOrNull
                                ?.takeIf { it.isNotBlank() }
                                ?: "completed"
                        val title =
                            (state["title"] as? JsonPrimitive)?.contentOrNull
                                ?.takeIf { it.isNotBlank() } ?: part.callID
                        tools +=
                            BotGroupToolSummary(
                                name = name,
                                status = status,
                                title = title,
                            )
                    }
            }
        return tools.take(24)
    }

    private sealed interface RawTurnOutcome {
        data class Completed(
            val text: String,
            val tools: List<BotGroupToolSummary>,
        ) : RawTurnOutcome

        data class Failed(val message: String) : RawTurnOutcome

        data class Cancelled(val reason: String) : RawTurnOutcome

        data class PendingApproval(val message: String) : RawTurnOutcome
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 20_000L
        private const val TRANSCRIPT_POLL_INTERVAL_MS = 700L
        private const val PROVIDER_LOOKUP_TIMEOUT_MS = 4_000L
        private const val SERVICE_TIER_LOOKUP_TIMEOUT_MS = 3_000L
    }
}
