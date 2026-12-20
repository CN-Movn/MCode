package com.movn.mcode.runtime.orca

import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.AgentRuntimeCapabilities
import com.movn.mcode.core.model.CapabilitySupport
import com.movn.mcode.core.model.ConversationEvent
import com.movn.mcode.core.model.ConversationId
import com.movn.mcode.core.model.ConversationRef
import com.movn.mcode.core.model.ConversationStatus
import com.movn.mcode.core.model.ConversationSummary
import com.movn.mcode.core.model.RuntimeBackendRef
import com.movn.mcode.core.model.RuntimeHealth
import com.movn.mcode.core.model.RuntimeLeaseKind
import com.movn.mcode.core.model.RuntimeLifecycleState
import com.movn.mcode.core.model.SessionOptionsPatch
import com.movn.mcode.core.model.ToolPhase
import com.movn.mcode.core.model.TurnOutcome
import com.movn.mcode.core.model.UserTurn
import com.movn.mcode.runtime.api.AgentDescriptor
import com.movn.mcode.runtime.api.AgentRuntimePort
import com.movn.mcode.runtime.api.ApprovalDecision
import com.movn.mcode.runtime.api.CreateConversationRequest
import com.movn.mcode.runtime.api.QuestionAnswer
import com.movn.mcode.runtime.api.RuntimeCallError
import com.movn.mcode.runtime.api.RuntimeResult
import com.movn.mcode.runtime.api.TurnHandle
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Wire encoding helpers shared by the product adapters and tests. */
object OrcaStructuredWire {
    fun agentId(agent: AgentKind): String = agent.id

    fun agentKindFromId(id: String?): AgentKind? = AgentKind.fromId(id?.lowercase())

    /** Exact JavaScript `canonicalize` used by Orca's payload fingerprint. */
    fun canonicalJson(element: JsonElement): String =
        when (element) {
            is JsonObject ->
                element.keys
                    .sorted()
                    .joinToString(",", "{", "}") { key ->
                        "${JsonPrimitive(key)}:${canonicalJson(element.getValue(key))}"
                    }
            is JsonArray -> element.joinToString(",", "[", "]") { canonicalJson(it) }
            is JsonNull -> "null"
            is JsonPrimitive -> element.toString()
        }

    /** SHA-256 hex over canonical `{method, sessionId, fields}`. */
    fun payloadFingerprint(
        method: String,
        sessionId: String,
        fields: JsonObject,
    ): String {
        val canonical =
            canonicalJson(
                buildJsonObject {
                    put("method", method)
                    put("sessionId", sessionId)
                    put("fields", fields)
                },
            )
        return OrcaDigest.sha256(canonical.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun sendBody(text: String): JsonObject =
        buildJsonObject {
            put("kind", "message")
            put("role", "user")
            put(
                "blocks",
                buildJsonArray {
                    add(buildJsonObject { put("type", "text"); put("text", text) })
                },
            )
        }

    fun mutationEnvelope(
        sessionId: String,
        clientOperationId: String,
        expectedRuntimeFence: Int?,
        method: String,
        fields: JsonObject,
    ): JsonObject =
        buildJsonObject {
            put("sessionId", sessionId)
            put("clientOperationId", clientOperationId)
            if (expectedRuntimeFence == null) {
                put("expectedRuntimeFence", JsonNull)
            } else {
                put("expectedRuntimeFence", expectedRuntimeFence)
            }
            put("payloadFingerprint", payloadFingerprint(method, sessionId, fields))
        }

    fun createOperationId(nowMillis: Long, random: String = UUID.randomUUID().toString()): String =
        "${nowMillis}-${random.replace("-", "").lowercase()}"

    fun refusalError(refusal: JsonObject): RuntimeCallError {
        val code = refusal.string("code")?.takeIf { it.isNotBlank() } ?: "unknown"
        val message = refusal.string("message")?.let { OrcaRpcErrors.safeText(it) }
        val safeCode = OrcaRpcErrors.sanitizeCode(code)
        val detail = if (message.isNullOrBlank()) "Orca refused request ($safeCode)" else "Orca refused request ($safeCode): $message"
        return when {
            safeCode.contains("unsupported") || safeCode.contains("not_found") ->
                RuntimeCallError.NotSupported(detail, feature = safeCode)
            safeCode.contains("auth") || safeCode.contains("unauthorized") ->
                RuntimeCallError.AuthenticationRequired(detail)
            else -> RuntimeCallError.InvalidRequest(detail)
        }
    }
}

/**
 * Product `AgentRuntimePort` backed by Orca Headless Server structured agent sessions.
 *
 * Implemented and covered by JVM tests against real E2EE mock servers:
 * - health (`status.get`) / supervisor health;
 * - registered agents (`agentSession.agents`) and honest capability reporting;
 * - conversation listing (`agentSession.subscribeStatus` snapshot);
 * - create/send/cancel/close/options mutations with Orca's canonical SHA-256 payload
 *   fingerprints, runtime fences and client operation ids;
 * - live transcript subscription (`agentSession.subscribe`) translated into
 *   [ConversationEvent]s (turn lifecycle, assistant text deltas, tool activity, approvals,
 *   questions);
 * - approval/question responses using the prompt revision captured from the transcript;
 * - turn leases reported to [OrcaRuntimeSupervisor] (`RuntimeLeaseAware`) for lifecycle
 *   coordination.
 *
 * Not claimed as supported (capabilities report UNSUPPORTED and calls fail truthfully):
 * steering/queueing, attachments, fork, message editing, diff, worktree isolation,
 * account switching and usage reporting through this port. Unknown/other Orca agents are
 * ignored; only OpenCode, Codex and Antigravity map to [AgentKind].
 */
class OrcaAgentRuntimeAdapter(
    override val backend: RuntimeBackendRef,
    private val transport: OrcaRuntimeTransport,
    private val supervisor: OrcaRuntimeSupervisor? = null,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
    private val requestTimeoutMillis: Long = 10_000L,
    private val mutationTimeoutMillis: Long = 15_000L,
) : AgentRuntimePort {
    private val healthFlow = MutableStateFlow(initialHealth())
    val health: StateFlow<RuntimeHealth> = healthFlow.asStateFlow()

    private val agentsFlow = MutableStateFlow<List<AgentDescriptor>>(emptyList())
    private val observedAgentsFlow = MutableStateFlow<Set<AgentKind>>(emptySet())

    private val conversationFlows = ConcurrentHashMap<String, MutableSharedFlow<ConversationEvent>>()
    private val conversationHandles = ConcurrentHashMap<String, OrcaManagedSubscription>()
    private val translators = ConcurrentHashMap<String, SessionTranslator>()
    private val fences = ConcurrentHashMap<String, Int>()
    private val turnLeases = ConcurrentHashMap<String, MutableSet<String>>()

    // 鈹€鈹€ Health & capability reporting 鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€

    private fun initialHealth(): RuntimeHealth {
        val state =
            supervisor?.health?.value?.state
                ?: when (transport.state.value) {
                    OrcaConnectionState.CONNECTED -> RuntimeLifecycleState.Ready(version = "unknown")
                    OrcaConnectionState.CONNECTING,
                    OrcaConnectionState.HANDSHAKING,
                    OrcaConnectionState.AUTHENTICATING,
                    -> RuntimeLifecycleState.Starting("connect")
                    OrcaConnectionState.FAILED ->
                        RuntimeLifecycleState.Failed(
                            transport.lastFailure?.message ?: "Orca connection failed",
                            recoverable = true,
                        )
                    else -> RuntimeLifecycleState.Stopped
                }
        return RuntimeHealth(
            backend = backend,
            state = state,
            activeWorkCount = supervisor?.health?.value?.activeWorkCount ?: 0,
            updatedAtMillis = clock(),
        )
    }

    override fun observeHealth(): Flow<RuntimeHealth> = healthFlow

    /**
     * Refreshes the health snapshot. With a supervisor attached this mirrors supervisor
     * health; otherwise it queries `status.get` on the live connection.
     */
    suspend fun refreshHealth(): RuntimeResult<RuntimeHealth> {
        val sup = supervisor
        if (sup != null && sup.health.value.state is RuntimeLifecycleState.Ready) {
            val next = sup.health.value
            healthFlow.value = next
            return RuntimeResult.Success(next)
        }
        if (transport.state.value != OrcaConnectionState.CONNECTED) {
            if (sup != null) {
                val next = sup.health.value
                healthFlow.value = next
                return RuntimeResult.Success(next)
            }
            val failure = transport.lastFailure
            val state =
                if (failure != null && failure !is RuntimeCallError.Transport) {
                    RuntimeLifecycleState.Failed(failure.message, recoverable = false)
                } else {
                    RuntimeLifecycleState.Stopped
                }
            val next = RuntimeHealth(backend, state, activeLeaseCount(), clock())
            healthFlow.value = next
            return RuntimeResult.Success(next)
        }
        val result = transport.request("status.get", JsonObject(emptyMap()), requestTimeoutMillis)
        return when (result) {
            is RuntimeResult.Success -> {
                val obj = result.value as? JsonObject
                    ?: return RuntimeResult.Failure(
                        OrcaRpcErrors.invalidRequest("Orca status.get did not return an object"),
                    )
                val version =
                    obj.string("appVersion")
                        ?: obj.string("version")
                        ?: obj.string("buildVersion")
                        ?: "unknown"
                val protocolVersion = obj.string("protocolVersion") ?: obj.long("protocolVersion")?.toString()
                val healthObj = obj["health"] as? JsonObject
                val terminal = (healthObj?.get("terminalDaemon") as? JsonObject)
                val terminalHealthy =
                    terminal?.let {
                        it.string("state") == "live" ||
                            (it["selfTest"] as? JsonObject)?.boolean("ok") == true
                    }
                val next =
                    RuntimeHealth(
                        backend = backend,
                        state =
                            RuntimeLifecycleState.Ready(
                                version = version,
                                healthDetail =
                                    buildString {
                                        append("protocol=").append(protocolVersion ?: "unknown")
                                        obj.string("arch")?.let { append(", arch=").append(it) }
                                    },
                                terminalDaemonHealthy = terminalHealthy,
                            ),
                        activeWorkCount = activeLeaseCount(),
                        updatedAtMillis = clock(),
                    )
                healthFlow.value = next
                RuntimeResult.Success(next)
            }
            is RuntimeResult.Failure -> {
                val next =
                    RuntimeHealth(
                        backend = backend,
                        state = RuntimeLifecycleState.Failed(result.error.message, recoverable = true),
                        activeWorkCount = activeLeaseCount(),
                        updatedAtMillis = clock(),
                    )
                healthFlow.value = next
                result
            }
        }
    }

    override fun supportsAgent(agent: AgentKind): Boolean = agent in observedAgentsFlow.value

    override fun capabilitiesFor(agent: AgentKind): AgentRuntimeCapabilities {
        val supported = agent in observedAgentsFlow.value
        if (!supported) {
            return AgentRuntimeCapabilities(agent = agent)
        }
        return AgentRuntimeCapabilities(
            agent = agent,
            structuredChat = CapabilitySupport.SUPPORTED,
            permissions = CapabilitySupport.SUPPORTED,
            questions = CapabilitySupport.SUPPORTED,
            toolEvents = CapabilitySupport.SUPPORTED,
            steering = CapabilitySupport.UNSUPPORTED,
            queueing = CapabilitySupport.UNSUPPORTED,
            attachments = CapabilitySupport.UNSUPPORTED,
            fork = CapabilitySupport.UNSUPPORTED,
            editingMessages = CapabilitySupport.UNSUPPORTED,
            diff = CapabilitySupport.UNSUPPORTED,
            worktrees = CapabilitySupport.UNSUPPORTED,
            accountSwitching = CapabilitySupport.UNSUPPORTED,
            usageReporting = CapabilitySupport.UNSUPPORTED,
        )
    }

    override fun observeAgents(): Flow<List<AgentDescriptor>> = agentsFlow

    /** Reads `agentSession.agents` and updates [observeAgents] / [supportsAgent]. */
    suspend fun refreshAgents(): RuntimeResult<List<AgentDescriptor>> {
        if (transport.state.value != OrcaConnectionState.CONNECTED) {
            return RuntimeResult.Failure(
                RuntimeCallError.BackendUnavailable("Orca runtime is not connected"),
            )
        }
        val result = transport.request("agentSession.agents", JsonObject(emptyMap()), requestTimeoutMillis)
        return when (result) {
            is RuntimeResult.Failure -> result
            is RuntimeResult.Success -> {
                val root = result.value as? JsonObject
                    ?: return RuntimeResult.Failure(
                        OrcaRpcErrors.invalidRequest("Orca agentSession.agents returned an invalid payload"),
                    )
                val rows = root["agents"] as? JsonArray
                    ?: return RuntimeResult.Failure(
                        OrcaRpcErrors.invalidRequest("Orca agentSession.agents response is missing agents"),
                    )
                val descriptors = ArrayList<AgentDescriptor>()
                val seen = linkedSetOf<AgentKind>()
                for (element in rows) {
                    val row = element as? JsonObject ?: continue
                    val kind = OrcaStructuredWire.agentKindFromId(row.string("agent")) ?: continue
                    if (!seen.add(kind)) continue
                    descriptors +=
                        AgentDescriptor(
                            agent = kind,
                            installed = true,
                            version = null,
                            signedIn = null,
                            accountCount = null,
                            issue = null,
                        )
                }
                agentsFlow.value = descriptors
                observedAgentsFlow.value = seen
                RuntimeResult.Success(descriptors)
            }
        }
    }

    // 鈹€鈹€ Conversation lifecycle 鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€

    override suspend fun listConversations(): RuntimeResult<List<ConversationSummary>> {
        if (transport.state.value != OrcaConnectionState.CONNECTED) {
            return RuntimeResult.Failure(
                RuntimeCallError.BackendUnavailable("Orca runtime is not connected"),
            )
        }
        val event =
            firstSubscriptionEvent(
                method = "agentSession.subscribeStatus",
                params = JsonObject(emptyMap()),
                timeoutMillis = requestTimeoutMillis + 5_000L,
            )
        return when (event) {
            is RuntimeResult.Failure -> event
            is RuntimeResult.Success -> {
                val obj = event.value
                if (obj.string("type") == "error") {
                    val errorObj = obj["error"] as? JsonObject
                    val code = errorObj?.string("code") ?: "error"
                    val message = OrcaRpcErrors.safeText(errorObj?.string("message") ?: "Orca subscription status failed")
                    return RuntimeResult.Failure(
                        if (code.contains("unsupported") || code.contains("not_found")) {
                            RuntimeCallError.NotSupported(message, feature = OrcaRpcErrors.sanitizeCode(code))
                        } else {
                            RuntimeCallError.Transport("$code: $message", recoverable = true)
                        },
                    )
                }
                val sessions = obj["sessions"] as? JsonArray ?: JsonArray(emptyList())
                val summaries = ArrayList<ConversationSummary>()
                for (element in sessions) {
                    val row = element as? JsonObject ?: continue
                    val sessionId = row.string("sessionId")?.takeIf { it.isNotBlank() } ?: continue
                    val agent = OrcaStructuredWire.agentKindFromId(row.string("agent")) ?: continue
                    val updatedAt = row.long("updatedAt") ?: clock()
                    val statusText = row.string("status")
                    val outcomeText = row.string("turnOutcome")
                    val status =
                        when {
                            row.boolean("stopping") == true -> ConversationStatus.RUNNING
                            statusText == "working" -> ConversationStatus.RUNNING
                            statusText == "attention" -> ConversationStatus.WAITING_APPROVAL
                            statusText == "failed" || statusText == "error" -> ConversationStatus.FAILED
                            statusText == "interrupted" || statusText == "cancelled" -> ConversationStatus.INTERRUPTED
                            statusText == "starting" || row.string("hostExecutionPhase") == "starting" ->
                                ConversationStatus.STARTING
                            outcomeText == "failed" -> ConversationStatus.FAILED
                            outcomeText == "cancelled" || outcomeText == "interrupted" ->
                                ConversationStatus.INTERRUPTED
                            else -> ConversationStatus.IDLE
                        }
                    val launchDirectory = row.string("launchDirectory")?.takeIf { it.isNotBlank() }
                    val title =
                        row.string("conversationName")?.takeIf { it.isNotBlank() }
                            ?: row.string("latestPrompt")?.takeIf { it.isNotBlank() }?.take(80)
                            ?: sessionId
                    summaries +=
                        ConversationSummary(
                            id = conversationIdFor(sessionId),
                            backendRef = backend,
                            sessionRef = ConversationRef(backend.id, backend.instanceId, sessionId),
                            agent = agent,
                            title = title,
                            projectPath = launchDirectory,
                            workspacePath = launchDirectory,
                            status = status,
                            createdAtMillis = row.long("statusStartedAt") ?: updatedAt,
                            updatedAtMillis = updatedAt,
                        )
                }
                summaries.sortByDescending { it.updatedAtMillis }
                RuntimeResult.Success(summaries)
            }
        }
    }

    override suspend fun createConversation(
        request: CreateConversationRequest,
    ): RuntimeResult<ConversationSummary> {
        if (transport.state.value != OrcaConnectionState.CONNECTED) {
            return RuntimeResult.Failure(
                RuntimeCallError.BackendUnavailable("Orca runtime is not connected"),
            )
        }
        val projectPath = request.projectPath.trim()
        if (projectPath.isEmpty() || projectPath.any { it.isISOControl() }) {
            return RuntimeResult.Failure(
                RuntimeCallError.InvalidRequest("Orca conversation requires a valid project path"),
            )
        }
        val agentId = OrcaStructuredWire.agentId(request.agent)
        val sessionId = idGenerator()
        if (sessionId.isBlank()) {
            return RuntimeResult.Failure(
                RuntimeCallError.InvalidRequest("Conversation id generator returned a blank id"),
            )
        }
        val worktree = workspaceSelector(projectPath)
        val options = optionsFromSelection(request.modelSelection)
        val fields =
            buildJsonObject {
                put("worktree", worktree)
                put("agent", agentId)
                if (options.isNotEmpty()) put("options", buildJsonObject { options.forEach { (k, v) -> put(k, v) } })
            }
        val envelope =
            OrcaStructuredWire.mutationEnvelope(
                sessionId = sessionId,
                clientOperationId = OrcaStructuredWire.createOperationId(clock(), idGenerator()),
                expectedRuntimeFence = null,
                method = "agentSession.create",
                fields = fields,
            )
        val params =
            buildJsonObject {
                put("envelope", envelope)
                put("worktree", worktree)
                put("agent", agentId)
                if (options.isNotEmpty()) put("options", buildJsonObject { options.forEach { (k, v) -> put(k, v) } })
            }
        val result = transport.request("agentSession.create", params, mutationTimeoutMillis)
        return when (result) {
            is RuntimeResult.Failure -> RuntimeResult.Failure(mapMutationFailure("create", result.error))
            is RuntimeResult.Success -> {
                val obj = result.value as? JsonObject
                    ?: return RuntimeResult.Failure(
                        OrcaRpcErrors.invalidRequest("Orca agentSession.create returned an invalid payload"),
                    )
                val ok = obj.boolean("ok")
                if (ok == false) {
                    val refusal = obj["refusal"] as? JsonObject
                    return RuntimeResult.Failure(
                        if (refusal != null) OrcaStructuredWire.refusalError(refusal)
                        else OrcaRpcErrors.invalidRequest("Orca refused agentSession.create"),
                    )
                }
                if (ok != true) {
                    return RuntimeResult.Failure(
                        OrcaRpcErrors.invalidRequest("Orca agentSession.create response is missing ok"),
                    )
                }
                val value = obj["value"] as? JsonObject
                val fence = obj.long("fence") ?: value?.long("fence")
                if (fence != null && fence > 0) fences[sessionId] = fence.toInt()
                val now = clock()
                val summary =
                    ConversationSummary(
                        id = conversationIdFor(sessionId),
                        backendRef = backend,
                        sessionRef = ConversationRef(backend.id, backend.instanceId, sessionId),
                        agent = request.agent,
                        title = request.title?.takeIf { it.isNotBlank() } ?: sessionId,
                        projectPath = projectPath,
                        workspacePath = request.workspacePath ?: projectPath,
                        status = ConversationStatus.IDLE,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                        botId = request.botId,
                    )
                ensureConversationTranslator(sessionId)
                RuntimeResult.Success(summary)
            }
        }
    }

    override suspend fun sendTurn(
        conversationId: ConversationId,
        turn: UserTurn,
    ): RuntimeResult<TurnHandle> {
        val sessionId = sessionIdOf(conversationId)
            ?: return RuntimeResult.Failure(RuntimeCallError.InvalidRequest("Unknown Orca conversation"))
        if (turn.attachmentIds.isNotEmpty()) {
            return RuntimeResult.Failure(
                RuntimeCallError.NotSupported(
                    "Orca attachment upload is not implemented in this adapter",
                    feature = "attachments",
                ),
            )
        }
        if (transport.state.value != OrcaConnectionState.CONNECTED) {
            return RuntimeResult.Failure(
                RuntimeCallError.BackendUnavailable("Orca runtime is not connected"),
            )
        }
        val fence = when (val resolved = resolveFence(sessionId)) {
            is RuntimeResult.Failure -> return resolved
            is RuntimeResult.Success -> resolved.value
        }
        val body = OrcaStructuredWire.sendBody(turn.text)
        val fields = buildJsonObject { put("body", body) }
        val clientMessageId = turn.clientMessageId?.takeIf { it.isNotBlank() } ?: idGenerator()
        val envelope =
            OrcaStructuredWire.mutationEnvelope(
                sessionId = sessionId,
                clientOperationId = clientMessageId,
                expectedRuntimeFence = fence,
                method = "agentSession.send",
                fields = fields,
            )
        val params =
            buildJsonObject {
                put("envelope", envelope)
                put("body", body)
            }
        val result = transport.request("agentSession.send", params, mutationTimeoutMillis)
        return when (result) {
            is RuntimeResult.Failure -> RuntimeResult.Failure(mapMutationFailure("send", result.error))
            is RuntimeResult.Success -> {
                val obj = result.value as? JsonObject
                    ?: return RuntimeResult.Failure(
                        OrcaRpcErrors.invalidRequest("Orca agentSession.send returned an invalid payload"),
                    )
                val ok = obj.boolean("ok")
                if (ok == false) {
                    val refusal = obj["refusal"] as? JsonObject
                    return RuntimeResult.Failure(
                        if (refusal != null) OrcaStructuredWire.refusalError(refusal)
                        else OrcaRpcErrors.invalidRequest("Orca refused agentSession.send"),
                    )
                }
                if (ok != true) {
                    return RuntimeResult.Failure(
                        OrcaRpcErrors.invalidRequest("Orca agentSession.send response is missing ok"),
                    )
                }
                obj.long("fence")?.takeIf { it > 0 }?.let { fences[sessionId] = it.toInt() }
                val value = obj["value"] as? JsonObject
                if (value == null) {
                    return RuntimeResult.Failure(
                        OrcaRpcErrors.invalidRequest("Orca agentSession.send response is missing value"),
                    )
                }
                val returnedClientMessageId = value.string("clientMessageId") ?: clientMessageId
                val submission = value["submission"] as? JsonObject
                val answeredTurn =
                    (submission?.get("answeredInTurn") as? JsonObject)?.string("turnItemId")
                val queued = value["queued"] as? JsonObject
                val turnId =
                    answeredTurn
                        ?: queued?.string("messageId")
                        ?: returnedClientMessageId
                beginTurnLease(sessionId, returnedClientMessageId)
                RuntimeResult.Success(TurnHandle(turnId = turnId, clientMessageId = returnedClientMessageId))
            }
        }
    }

    override suspend fun cancelTurn(
        conversationId: ConversationId,
        turnId: String?,
    ): RuntimeResult<Unit> {
        val sessionId = sessionIdOf(conversationId)
            ?: return RuntimeResult.Failure(RuntimeCallError.InvalidRequest("Unknown Orca conversation"))
        if (transport.state.value != OrcaConnectionState.CONNECTED) {
            return RuntimeResult.Failure(
                RuntimeCallError.BackendUnavailable("Orca runtime is not connected"),
            )
        }
        val fence = when (val resolved = resolveFence(sessionId)) {
            is RuntimeResult.Failure -> return resolved
            is RuntimeResult.Success -> resolved.value
        }
        val fields =
            buildJsonObject {
                turnId?.takeIf { it.isNotBlank() }?.let { put("turnId", it) }
            }
        val envelope =
            OrcaStructuredWire.mutationEnvelope(
                sessionId = sessionId,
                clientOperationId = idGenerator(),
                expectedRuntimeFence = fence,
                method = "agentSession.cancel",
                fields = fields,
            )
        val params =
            buildJsonObject {
                put("envelope", envelope)
                fields.forEach { (key, value) -> put(key, value) }
            }
        val result = transport.request("agentSession.cancel", params, mutationTimeoutMillis)
        return when (result) {
            is RuntimeResult.Failure -> RuntimeResult.Failure(mapMutationFailure("cancel", result.error))
            is RuntimeResult.Success -> {
                val obj = result.value as? JsonObject
                    ?: return RuntimeResult.Failure(
                        OrcaRpcErrors.invalidRequest("Orca agentSession.cancel returned an invalid payload"),
                    )
                val ok = obj.boolean("ok")
                if (ok == false) {
                    val refusal = obj["refusal"] as? JsonObject
                    return RuntimeResult.Failure(
                        if (refusal != null) OrcaStructuredWire.refusalError(refusal)
                        else OrcaRpcErrors.invalidRequest("Orca refused agentSession.cancel"),
                    )
                }
                if (ok != true) {
                    return RuntimeResult.Failure(
                        OrcaRpcErrors.invalidRequest("Orca agentSession.cancel response is missing ok"),
                    )
                }
                obj.long("fence")?.takeIf { it > 0 }?.let { fences[sessionId] = it.toInt() }
                val cancelled = (obj["value"] as? JsonObject)?.boolean("cancelled")
                if (cancelled == true) releaseOneTurnLease(sessionId)
                RuntimeResult.Success(Unit)
            }
        }
    }

    override suspend fun respondToApproval(
        conversationId: ConversationId,
        requestId: String,
        decision: ApprovalDecision,
    ): RuntimeResult<Unit> {
        val sessionId = sessionIdOf(conversationId)
            ?: return RuntimeResult.Failure(RuntimeCallError.InvalidRequest("Unknown Orca conversation"))
        if (transport.state.value != OrcaConnectionState.CONNECTED) {
            return RuntimeResult.Failure(
                RuntimeCallError.BackendUnavailable("Orca runtime is not connected"),
            )
        }
        val prompt = getTranslator(sessionId)?.promptInfo(requestId)
            ?: return RuntimeResult.Failure(
                RuntimeCallError.InvalidRequest("Unknown Orca approval prompt: $requestId"),
            )
        if (prompt.kind != PromptKind.APPROVAL) {
            return RuntimeResult.Failure(
                RuntimeCallError.InvalidRequest("Orca prompt $requestId is not an approval"),
            )
        }
        val intent =
            when (decision) {
                ApprovalDecision.ALLOW_ONCE -> "allow_once"
                ApprovalDecision.ALLOW_SESSION -> "allow_always"
                ApprovalDecision.DENY -> "reject_once"
                ApprovalDecision.CANCEL -> "reject_once"
            }
        val option = prompt.options.firstOrNull { it.intent == intent }
            ?: return RuntimeResult.Failure(
                RuntimeCallError.InvalidRequest("Orca approval has no option for $intent"),
            )
        val fence = when (val resolved = resolveFence(sessionId)) {
            is RuntimeResult.Failure -> return resolved
            is RuntimeResult.Success -> resolved.value
        }
        val fields =
            buildJsonObject {
                put("itemId", requestId)
                put("expectedRevision", prompt.revision)
                put("optionId", option.id)
            }
        val envelope =
            OrcaStructuredWire.mutationEnvelope(
                sessionId = sessionId,
                clientOperationId = idGenerator(),
                expectedRuntimeFence = fence,
                method = "agentSession.respondToApproval",
                fields = fields,
            )
        val params =
            buildJsonObject {
                put("envelope", envelope)
                fields.forEach { (key, value) -> put(key, value) }
            }
        return executeMutation("agentSession.respondToApproval", sessionId, params)
    }

    override suspend fun respondToQuestion(
        conversationId: ConversationId,
        requestId: String,
        answer: QuestionAnswer,
    ): RuntimeResult<Unit> {
        val sessionId = sessionIdOf(conversationId)
            ?: return RuntimeResult.Failure(RuntimeCallError.InvalidRequest("Unknown Orca conversation"))
        if (transport.state.value != OrcaConnectionState.CONNECTED) {
            return RuntimeResult.Failure(
                RuntimeCallError.BackendUnavailable("Orca runtime is not connected"),
            )
        }
        val prompt = getTranslator(sessionId)?.promptInfo(requestId)
            ?: return RuntimeResult.Failure(
                RuntimeCallError.InvalidRequest("Unknown Orca question prompt: $requestId"),
            )
        if (prompt.kind != PromptKind.QUESTION) {
            return RuntimeResult.Failure(
                RuntimeCallError.InvalidRequest("Orca prompt $requestId is not a question"),
            )
        }
        if (prompt.questions.size > 1) {
            return RuntimeResult.Failure(
                RuntimeCallError.NotSupported(
                    "Multi-question Orca prompts are not supported by this adapter yet",
                    feature = "questions.multi",
                ),
            )
        }
        val options = prompt.questions.singleOrNull()?.options ?: prompt.options
        val questionId = prompt.questions.singleOrNull()?.id ?: prompt.freeTextQuestionId ?: "question"
        val optionIds =
            answer.selectedOptions.map { selected ->
                options.firstOrNull { it.id == selected || it.label.equals(selected, ignoreCase = true) }?.id
                    ?: return RuntimeResult.Failure(
                        RuntimeCallError.InvalidRequest("Unknown Orca question option"),
                    )
            }
        val freeText = answer.freeText
        if (optionIds.isEmpty() && freeText.isNullOrEmpty()) {
            return RuntimeResult.Failure(
                RuntimeCallError.InvalidRequest("Question answer requires an option or free text"),
            )
        }
        val fence = when (val resolved = resolveFence(sessionId)) {
            is RuntimeResult.Failure -> return resolved
            is RuntimeResult.Success -> resolved.value
        }
        val answers =
            buildJsonArray {
                add(
                    buildJsonObject {
                        put("questionId", questionId)
                        put("optionIds", buildJsonArray { optionIds.forEach { add(it) } })
                        if (!freeText.isNullOrEmpty()) put("other", freeText)
                    },
                )
            }
        val fields =
            buildJsonObject {
                put("itemId", requestId)
                put("expectedRevision", prompt.revision)
                put("answers", answers)
            }
        val envelope =
            OrcaStructuredWire.mutationEnvelope(
                sessionId = sessionId,
                clientOperationId = idGenerator(),
                expectedRuntimeFence = fence,
                method = "agentSession.respondToQuestion",
                fields = fields,
            )
        val params =
            buildJsonObject {
                put("envelope", envelope)
                fields.forEach { (key, value) -> put(key, value) }
            }
        return executeMutation("agentSession.respondToQuestion", sessionId, params)
    }

    override suspend fun updateSessionOptions(
        conversationId: ConversationId,
        patch: SessionOptionsPatch,
    ): RuntimeResult<Unit> {
        val sessionId = sessionIdOf(conversationId)
            ?: return RuntimeResult.Failure(RuntimeCallError.InvalidRequest("Unknown Orca conversation"))
        if (patch.agentId != null) {
            return RuntimeResult.Failure(
                RuntimeCallError.NotSupported(
                    "Switching the owning agent of an Orca conversation is not implemented",
                    feature = "switchAgent",
                ),
            )
        }
        val updates = ArrayList<Pair<String, String>>()
        patch.modelId?.let { updates += "model" to it }
        patch.reasoningEffortId?.let { updates += "effort" to it }
        patch.fastMode?.let { updates += "fastMode" to if (it) "true" else "false" }
        if (updates.isEmpty()) return RuntimeResult.Success(Unit)
        if (transport.state.value != OrcaConnectionState.CONNECTED) {
            return RuntimeResult.Failure(
                RuntimeCallError.BackendUnavailable("Orca runtime is not connected"),
            )
        }
        for ((key, value) in updates) {
            val fence = when (val resolved = resolveFence(sessionId)) {
                is RuntimeResult.Failure -> return resolved
                is RuntimeResult.Success -> resolved.value
            }
            val fields =
                buildJsonObject {
                    put("key", key)
                    put("value", value)
                }
            val envelope =
                OrcaStructuredWire.mutationEnvelope(
                    sessionId = sessionId,
                    clientOperationId = idGenerator(),
                    expectedRuntimeFence = fence,
                    method = "agentSession.setOption",
                    fields = fields,
                )
            val params =
                buildJsonObject {
                    put("envelope", envelope)
                    put("key", key)
                    put("value", value)
                }
            when (val result = executeMutation("agentSession.setOption", sessionId, params)) {
                is RuntimeResult.Failure -> return result
                is RuntimeResult.Success -> Unit
            }
        }
        return RuntimeResult.Success(Unit)
    }

    override suspend fun closeConversation(conversationId: ConversationId): RuntimeResult<Unit> {
        val sessionId = sessionIdOf(conversationId)
            ?: return RuntimeResult.Failure(RuntimeCallError.InvalidRequest("Unknown Orca conversation"))
        if (transport.state.value != OrcaConnectionState.CONNECTED) {
            return RuntimeResult.Failure(
                RuntimeCallError.BackendUnavailable("Orca runtime is not connected"),
            )
        }
        val params = buildJsonObject { put("sessionId", sessionId) }
        val result = transport.request("agentSession.close", params, requestTimeoutMillis)
        return when (result) {
            is RuntimeResult.Failure -> RuntimeResult.Failure(mapMutationFailure("close", result.error))
            is RuntimeResult.Success -> {
                releaseAllTurnLeases(sessionId)
                RuntimeResult.Success(Unit)
            }
        }
    }

    override fun observeConversation(conversationId: ConversationId): Flow<ConversationEvent> {
        val sessionId = sessionIdOf(conversationId)
            ?: return MutableSharedFlow()
        val flow = ensureConversationTranslator(sessionId)
        ensureConversationSubscription(sessionId)
        return flow
    }

    /** Latest known Orca runtime fence for a session, if observed. */
    fun cachedFence(conversationId: ConversationId): Int? = sessionIdOf(conversationId)?.let { fences[it] }

    // 鈹€鈹€ Internals 鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€鈹€

    private suspend fun firstSubscriptionEvent(
        method: String,
        params: JsonObject,
        timeoutMillis: Long,
    ): RuntimeResult<JsonObject> {
        val deferred = CompletableDeferred<RuntimeResult<JsonObject>>()
        var handle: OrcaManagedSubscription? = null
        handle =
            transport.subscribe(method, params) { frame ->
                if (deferred.isCompleted) return@subscribe
                val obj = frame as? JsonObject
                if (obj == null) {
                    deferred.complete(
                        RuntimeResult.Failure(OrcaRpcErrors.invalidRequest("Orca $method returned a non-object event")),
                    )
                    return@subscribe
                }
                if (obj.string("type") == "error" && !obj.containsKey("sessions") && !obj.containsKey("sessionId")) {
                    val errorObj = obj["error"] as? JsonObject
                    val code = errorObj?.string("code") ?: "error"
                    val message = OrcaRpcErrors.safeText(errorObj?.string("message") ?: "subscription failed")
                    deferred.complete(
                        RuntimeResult.Failure(
                            RuntimeCallError.Transport("$code: $message", recoverable = true),
                        ),
                    )
                } else {
                    deferred.complete(RuntimeResult.Success(obj))
                }
            }
        if (handle.isClosed) {
            val error = handle.error ?: OrcaRpcErrors.disconnected("Orca subscription closed before event")
            return RuntimeResult.Failure(error)
        }
        val result =
            try {
                withTimeoutOrNull(timeoutMillis) { deferred.await() }
            } finally {
                handle.close()
            }
        return result
            ?: RuntimeResult.Failure(OrcaRpcErrors.timeout("Timed out waiting for Orca $method"))
    }

    private suspend fun resolveFence(sessionId: String): RuntimeResult<Int> {
        fences[sessionId]?.let { if (it > 0) return RuntimeResult.Success(it) }
        val params =
            buildJsonObject {
                put("sessionId", sessionId)
                put("direction", "tail")
            }
        val result = transport.request("agentSession.history", params, requestTimeoutMillis)
        return when (result) {
            is RuntimeResult.Failure -> result
            is RuntimeResult.Success -> {
                val obj = result.value as? JsonObject
                    ?: return RuntimeResult.Failure(
                        OrcaRpcErrors.invalidRequest("Orca agentSession.history returned an invalid payload"),
                    )
                if (obj.boolean("ok") == false) {
                    val refusal = obj["refusal"] as? JsonObject
                    if (refusal != null) return RuntimeResult.Failure(OrcaStructuredWire.refusalError(refusal))
                }
                val page = obj["page"] as? JsonObject
                val fence = obj.long("fence") ?: page?.long("fence")
                if (fence != null && fence > 0) {
                    fences[sessionId] = fence.toInt()
                    RuntimeResult.Success(fence.toInt())
                } else {
                    RuntimeResult.Failure(
                        OrcaRpcErrors.invalidRequest("Orca session has no runtime fence yet"),
                    )
                }
            }
        }
    }

    private suspend fun executeMutation(
        method: String,
        sessionId: String,
        params: JsonObject,
    ): RuntimeResult<Unit> {
        val result = transport.request(method, params, mutationTimeoutMillis)
        return when (result) {
            is RuntimeResult.Failure -> RuntimeResult.Failure(mapMutationFailure(method, result.error))
            is RuntimeResult.Success -> {
                val obj = result.value as? JsonObject
                    ?: return RuntimeResult.Failure(
                        OrcaRpcErrors.invalidRequest("Orca $method returned an invalid payload"),
                    )
                val ok = obj.boolean("ok")
                if (ok == false) {
                    val refusal = obj["refusal"] as? JsonObject
                    return RuntimeResult.Failure(
                        if (refusal != null) OrcaStructuredWire.refusalError(refusal)
                        else OrcaRpcErrors.invalidRequest("Orca refused $method"),
                    )
                }
                if (ok != true) {
                    return RuntimeResult.Failure(
                        OrcaRpcErrors.invalidRequest("Orca $method response is missing ok"),
                    )
                }
                obj.long("fence")?.takeIf { it > 0 }?.let { fences[sessionId] = it.toInt() }
                RuntimeResult.Success(Unit)
            }
        }
    }

    private fun mapMutationFailure(operation: String, error: RuntimeCallError): RuntimeCallError =
        when (OrcaRpcErrors.kindOf(error)) {
            OrcaRpcFailureKind.TIMEOUT ->
                RuntimeCallError.UnconfirmedDelivery(
                    "Orca $operation timed out; the request outcome is unconfirmed and must not be replayed blindly",
                )
            else -> error
        }

    private fun conversationIdFor(sessionId: String): ConversationId =
        ConversationId("${backend.id}:$sessionId")

    private fun sessionIdOf(conversationId: ConversationId): String? {
        val prefix = "${backend.id}:"
        val value = conversationId.value
        if (!value.startsWith(prefix)) return null
        return value.removePrefix(prefix).takeIf { it.isNotBlank() }
    }

    private fun workspaceSelector(projectPath: String): String =
        if (projectPath.startsWith("path:") || projectPath.startsWith("id:")) projectPath else "path:$projectPath"

    private fun optionsFromSelection(selection: com.movn.mcode.core.model.ModelSelection?): Map<String, String> {
        if (selection == null) return emptyMap()
        val options = linkedMapOf<String, String>()
        selection.modelId?.takeIf { it.isNotBlank() }?.let { options["model"] = it }
        selection.reasoningEffortId?.takeIf { it.isNotBlank() }?.let { options["effort"] = it }
        selection.fastMode?.let { options["fastMode"] = if (it) "true" else "false" }
        return options
    }

    private fun ensureConversationTranslator(sessionId: String): MutableSharedFlow<ConversationEvent> {
        val flow =
            conversationFlows.computeIfAbsent(sessionId) {
                MutableSharedFlow(replay = 128, extraBufferCapacity = 128)
            }
        translators.computeIfAbsent(sessionId) {
            SessionTranslator(sessionId, conversationIdFor(sessionId), flow)
        }
        return flow
    }

    private fun getTranslator(sessionId: String): SessionTranslator? = translators[sessionId]

    private fun ensureConversationSubscription(sessionId: String) {
        if (conversationHandles[sessionId]?.isClosed == false) return
        val params = buildJsonObject { put("sessionId", sessionId) }
        val handle =
            transport.subscribe("agentSession.subscribe", params) { frame ->
                val translator = translators[sessionId] ?: return@subscribe
                try {
                    translator.handle(frame)
                } catch (_: Exception) {
                    // Malformed frame from a newer host must not break the collector.
                }
            }
        if (handle.isClosed) {
            // Not connected or refused; allow a later observeConversation call to retry.
            conversationHandles.remove(sessionId)
        } else {
            val previous = conversationHandles.put(sessionId, handle)
            if (previous != null && previous !== handle) previous.close()
        }
    }

    private fun activeLeaseCount(): Int = supervisor?.health?.value?.activeWorkCount ?: 0

    private fun beginTurnLease(sessionId: String, clientMessageId: String) {
        val sup = supervisor ?: return
        val leaseId = "orca-turn:$sessionId:$clientMessageId"
        sup.noteLease(RuntimeLeaseKind.AGENT_TURN, leaseId)
        turnLeases.computeIfAbsent(sessionId) { java.util.Collections.synchronizedSet(linkedSetOf()) }.add(leaseId)
    }

    private fun releaseOneTurnLease(sessionId: String) {
        val sup = supervisor ?: return
        val set = turnLeases[sessionId] ?: return
        val leaseId = synchronized(set) { set.firstOrNull()?.also { set.remove(it) } } ?: return
        sup.noteLeaseReleased(leaseId)
    }

    private fun releaseAllTurnLeases(sessionId: String) {
        val sup = supervisor ?: return
        val set = turnLeases.remove(sessionId) ?: return
        val ids = synchronized(set) { set.toList().also { set.clear() } }
        for (id in ids) sup.noteLeaseReleased(id)
    }

    private fun releaseLeasesForTerminalTurn(sessionId: String) {
        releaseOneTurnLease(sessionId)
    }

    private enum class PromptKind { APPROVAL, QUESTION }

    private data class PromptOption(
        val id: String,
        val label: String,
        val intent: String?,
    )

    private data class QuestionDef(
        val id: String,
        val options: List<PromptOption>,
    )

    private data class PromptInfo(
        val kind: PromptKind,
        val revision: Int,
        val options: List<PromptOption>,
        val questions: List<QuestionDef>,
        val freeTextQuestionId: String?,
    )

    /**
     * Translates Orca `agentSession.subscribe` journal frames (snapshot / batch / reset) into
     * MCode [ConversationEvent]s. Orca sends durable journal rows rather than token events, so
     * assistant text is emitted as a delta when text grows (or via host `textAppend` frames),
     * tool rows map to [ConversationEvent.ToolActivity], and pending approval/question rows
     * map to prompt events.
     */
    private inner class SessionTranslator(
        private val sessionId: String,
        private val conversationId: ConversationId,
        private val out: MutableSharedFlow<ConversationEvent>,
    ) {
        private val lock = Any()
        private val itemRevisions = HashMap<String, Int>()
        private val emittedText = HashMap<String, String>()
        private val toolStates = HashMap<String, String>()
        private val announcedPrompts = HashSet<String>()
        private val promptInfos = LinkedHashMap<String, PromptInfo>()
        private val startedTurns = HashSet<String>()
        private val finishedTurns = HashSet<String>()
        private var latestTurnId: String? = null

        fun handle(frame: JsonElement) {
            val obj = frame as? JsonObject ?: return
            val type = obj.string("type") ?: return
            synchronized(lock) {
                when (type) {
                    "snapshot", "reset" -> {
                        val page = obj["page"] as? JsonObject
                        obj.long("fence")?.takeIf { it > 0 }?.let { fences[sessionId] = it.toInt() }
                        page?.long("fence")?.takeIf { it > 0 }?.let { fences[sessionId] = it.toInt() }
                        if (type == "reset") {
                            itemRevisions.clear()
                            emittedText.clear()
                            toolStates.clear()
                            startedTurns.clear()
                            finishedTurns.clear()
                            announcedPrompts.clear()
                            promptInfos.clear()
                        }
                        (page?.get("items") as? JsonArray)?.forEach { (it as? JsonObject)?.let(::processItem) }
                    }
                    "batch" -> {
                        val batch = obj["batch"] as? JsonObject ?: return
                        obj.long("fence")?.takeIf { it > 0 }?.let { fences[sessionId] = it.toInt() }
                        (batch["removedItemIds"] as? JsonArray)?.forEach { removed ->
                            val itemId = (removed as? JsonPrimitive)?.content ?: return@forEach
                            itemRevisions.remove(itemId)
                            emittedText.remove(itemId)
                            toolStates.remove(itemId)
                            announcedPrompts.remove(itemId)
                            promptInfos.remove(itemId)
                        }
                        (batch["items"] as? JsonArray)?.forEach { (it as? JsonObject)?.let(::processItem) }
                    }
                    "end", "error" -> Unit
                }
            }
        }

        fun promptInfo(itemId: String): PromptInfo? = synchronized(lock) { promptInfos[itemId] }

        private fun processItem(item: JsonObject) {
            val itemId = item.string("itemId")?.takeIf { it.isNotBlank() } ?: return
            val revision = item.long("revision")?.toInt() ?: 0
            val previousRevision = itemRevisions[itemId]
            val textAppend = item["textAppend"] as? JsonObject
            if (previousRevision == revision && textAppend == null) return
            itemRevisions[itemId] = revision
            val body = item["body"] as? JsonObject ?: return
            val kind = body.string("kind") ?: return
            val turnScope = item["turnScope"] as? JsonObject
            val scopedTurnId =
                if (turnScope?.string("kind") == "turn") turnScope.string("turnItemId") else null
            val turnId = scopedTurnId ?: latestTurnId ?: itemId
            when (kind) {
                "turn" -> processTurn(itemId, body)
                "message" -> processMessage(itemId, body, turnId, textAppend)
                "tool-call" -> processTool(itemId, body, turnId)
                "approval" -> processApproval(itemId, body, revision, turnId)
                "question" -> processQuestion(itemId, body, revision, turnId)
                else -> Unit
            }
        }

        private fun processTurn(itemId: String, body: JsonObject) {
            val turnId = body.string("turnId")?.takeIf { it.isNotBlank() } ?: itemId
            latestTurnId = turnId
            val state = body.string("state") ?: return
            if (state == "running") {
                if (startedTurns.add(turnId)) {
                    emit(
                        ConversationEvent.TurnStarted(
                            conversationId = conversationId,
                            occurredAtMillis = clock(),
                            turnId = turnId,
                            clientMessageId = null,
                        ),
                    )
                }
                return
            }
            if (finishedTurns.add(turnId)) {
                val outcomeText = body.string("outcome")
                val outcome =
                    when {
                        state == "interrupted" || state == "unverifiable" -> TurnOutcome.INTERRUPTED
                        outcomeText == "cancelled" || outcomeText == "interrupted" -> TurnOutcome.CANCELLED
                        outcomeText == "failed" || outcomeText == "error" -> TurnOutcome.FAILED
                        else -> TurnOutcome.COMPLETED
                    }
                emit(
                    ConversationEvent.TurnFinished(
                        conversationId = conversationId,
                        occurredAtMillis = clock(),
                        turnId = turnId,
                        outcome = outcome,
                        errorMessage = if (outcome == TurnOutcome.FAILED) outcomeText ?: "Orca turn failed" else null,
                    ),
                )
                releaseLeasesForTerminalTurn(sessionId)
            }
        }

        private fun processMessage(
            itemId: String,
            body: JsonObject,
            turnId: String,
            textAppend: JsonObject?,
        ) {
            if (body.string("role") != "assistant") return
            val append = textAppend?.string("text")
            if (append != null) {
                emittedText[itemId] = (emittedText[itemId] ?: "") + append
                if (append.isNotEmpty()) {
                    emit(
                        ConversationEvent.TextDelta(
                            conversationId = conversationId,
                            occurredAtMillis = clock(),
                            turnId = turnId,
                            itemId = itemId,
                            delta = append,
                        ),
                    )
                }
                return
            }
            val text = extractText(body["blocks"]) ?: return
            val previous = emittedText[itemId]
            if (previous == text) return
            emittedText[itemId] = text
            val delta =
                when {
                    previous == null -> text
                    text.startsWith(previous) -> text.removePrefix(previous)
                    else -> text
                }
            if (delta.isEmpty()) return
            emit(
                ConversationEvent.TextDelta(
                    conversationId = conversationId,
                    occurredAtMillis = clock(),
                    turnId = turnId,
                    itemId = itemId,
                    delta = delta,
                ),
            )
        }

        private fun processTool(itemId: String, body: JsonObject, turnId: String) {
            val state = body.string("state") ?: "running"
            val previousState = toolStates[itemId]
            if (previousState == state) return
            toolStates[itemId] = state
            val name = body.string("name")?.takeIf { it.isNotBlank() } ?: "tool"
            val inputText = body["input"]?.let { OrcaRpcErrors.safeText(it.toString(), 200) }
            val summary = if (inputText.isNullOrBlank()) name else "$name $inputText"
            val phase =
                when (state) {
                    "running" -> if (previousState == null) ToolPhase.STARTED else ToolPhase.UPDATED
                    "completed" -> ToolPhase.COMPLETED
                    "failed" -> ToolPhase.FAILED
                    else -> ToolPhase.UPDATED
                }
            emit(
                ConversationEvent.ToolActivity(
                    conversationId = conversationId,
                    occurredAtMillis = clock(),
                    turnId = turnId,
                    itemId = itemId,
                    phase = phase,
                    summary = summary,
                ),
            )
        }

        private fun processApproval(itemId: String, body: JsonObject, revision: Int, turnId: String) {
            val options = parseOptions(body["options"])
            promptInfos[itemId] =
                PromptInfo(
                    kind = PromptKind.APPROVAL,
                    revision = revision,
                    options = options,
                    questions = emptyList(),
                    freeTextQuestionId = null,
                )
            val resolution = body["resolution"] as? JsonObject
            if (resolution?.string("state") != "pending") return
            if (!announcedPrompts.add(itemId)) return
            emit(
                ConversationEvent.ApprovalRequested(
                    conversationId = conversationId,
                    occurredAtMillis = clock(),
                    turnId = turnId,
                    requestId = itemId,
                    title = body.string("title")?.takeIf { it.isNotBlank() } ?: "Approval",
                    detail = body.string("detail"),
                ),
            )
        }

        private fun processQuestion(itemId: String, body: JsonObject, revision: Int, turnId: String) {
            val topOptions = parseOptions(body["options"])
            val questions =
                (body["questions"] as? JsonArray)?.mapNotNull { element ->
                    val q = element as? JsonObject ?: return@mapNotNull null
                    val id = q.string("id") ?: return@mapNotNull null
                    QuestionDef(id = id, options = parseOptions(q["options"]))
                }.orEmpty()
            promptInfos[itemId] =
                PromptInfo(
                    kind = PromptKind.QUESTION,
                    revision = revision,
                    options = topOptions,
                    questions = questions,
                    freeTextQuestionId = body.string("freeTextQuestionId"),
                )
            val resolution = body["resolution"] as? JsonObject
            if (resolution?.string("state") != "pending") return
            if (!announcedPrompts.add(itemId)) return
            val labels = (if (questions.size == 1) questions.single().options else topOptions).map { it.label }
            emit(
                ConversationEvent.QuestionAsked(
                    conversationId = conversationId,
                    occurredAtMillis = clock(),
                    turnId = turnId,
                    requestId = itemId,
                    question = body.string("question")?.takeIf { it.isNotBlank() } ?: "Question",
                    options = labels,
                ),
            )
        }

        private fun parseOptions(element: JsonElement?): List<PromptOption> {
            val array = element as? JsonArray ?: return emptyList()
            return array.mapNotNull { entry ->
                val obj = entry as? JsonObject ?: return@mapNotNull null
                val id = obj.string("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val label = obj.string("label")?.takeIf { it.isNotBlank() } ?: id
                PromptOption(id = id, label = label, intent = obj.string("intent"))
            }
        }

        private fun extractText(blocks: JsonElement?): String? {
            val array = blocks as? JsonArray ?: return null
            val builder = StringBuilder()
            for (element in array) {
                val block = element as? JsonObject ?: continue
                if (block.string("type") == "text") {
                    block.string("text")?.let { builder.append(it) }
                }
            }
            return builder.toString()
        }

        private fun emit(event: ConversationEvent) {
            out.tryEmit(event)
        }
    }
}

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.boolean(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toBooleanStrictOrNull()

private fun JsonObject.long(key: String): Long? =
    (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toDoubleOrNull()?.toLong()
