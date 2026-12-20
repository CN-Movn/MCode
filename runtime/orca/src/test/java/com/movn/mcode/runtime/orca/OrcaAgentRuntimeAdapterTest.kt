package com.movn.mcode.runtime.orca

import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.Capability
import com.movn.mcode.core.model.CapabilitySupport
import com.movn.mcode.core.model.ConversationEvent
import com.movn.mcode.core.model.ConversationId
import com.movn.mcode.core.model.ConversationRef
import com.movn.mcode.core.model.ConversationStatus
import com.movn.mcode.core.model.RuntimeBackendKind
import com.movn.mcode.core.model.RuntimeBackendRef
import com.movn.mcode.core.model.RuntimeEngineMode
import com.movn.mcode.core.model.RuntimeLifecycleState
import com.movn.mcode.core.model.SessionOptionsPatch
import com.movn.mcode.core.model.ToolPhase
import com.movn.mcode.core.model.TurnOutcome
import com.movn.mcode.core.model.UserTurn
import com.movn.mcode.runtime.api.ApprovalDecision
import com.movn.mcode.runtime.api.CreateConversationRequest
import com.movn.mcode.runtime.api.QuestionAnswer
import com.movn.mcode.runtime.api.RegisteredBackend
import com.movn.mcode.runtime.api.RuntimeCallError
import com.movn.mcode.runtime.api.RuntimeGateway
import com.movn.mcode.runtime.api.RuntimeResult
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class OrcaAgentRuntimeAdapterTest {
    private val token = "tok-agent"
    private val backend =
        RuntimeBackendRef(
            id = "orca-local",
            kind = RuntimeBackendKind.ORCA_LOCAL,
            instanceId = "orca-inst-1",
            displayName = "Orca Local",
        )
    private val desktopPublicKeyB64 =
        Base64.getEncoder().encodeToString(TestOrcaCrypto.keyPairFromSecret(ByteArray(32) { 1 }).publicKey())
    private val servers = ArrayList<MockWebServer>()
    private val clients = ArrayList<OrcaRpcClient>()
    private val scopes = ArrayList<CoroutineScope>()
    private val backends = ArrayList<OrcaRuntimeBackend>()

    @After
    fun tearDown() {
        backends.forEach { runCatching { it.disconnect() } }
        scopes.forEach { runCatching { it.cancel() } }
        clients.forEach { runCatching { it.close() } }
        servers.forEach { runCatching { it.shutdown() } }
    }

    private fun pairing(scope: String = "runtime"): OrcaPairingCode {
        val json =
            buildJsonObject {
                put("v", 2)
                put("endpoint", "ws://127.0.0.1:1")
                put("deviceToken", token)
                put("publicKeyB64", desktopPublicKeyB64)
                put("pairedDeviceId", "device-1")
                put("scope", scope)
            }.toString()
        val code = Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray())
        return (OrcaPairingCode.parse("orca://pair?code=$code") as OrcaPairingParseResult.Success).pairing
    }

    private fun json(text: String): JsonObject = Json.parseToJsonElement(text) as JsonObject

    private suspend fun newConnectedClient(fake: FakeOrcaServer, mock: MockWebServer): Pair<OrcaRpcClient, String> {
        mock.enqueue(MockResponse().withWebSocketUpgrade(fake))
        val client =
            OrcaRpcClient(
                allowlist = OrcaMethodAllowlist.product(),
                crypto = TestOrcaCrypto(),
                okHttpClient =
                    OkHttpClient.Builder()
                        .connectTimeout(1, TimeUnit.SECONDS)
                        .readTimeout(0, TimeUnit.MILLISECONDS)
                        .build(),
            ).also { clients += it }
        val endpoint = "ws://${mock.hostName}:${mock.port}/"
        val connected = client.connect(pairing(), endpoint, 2000)
        assertTrue("connect failed: $connected", connected is RuntimeResult.Success)
        return client to endpoint
    }

    @Test
    fun unavailableAdapterReportsHonestStateAndRefusesCalls() =
        runBlocking {
            withTimeout(5000) {
                val client = OrcaRpcClient(crypto = TestOrcaCrypto())
                val adapter =
                    OrcaAgentRuntimeAdapter(
                        backend = backend,
                        transport = DirectOrcaTransport(client, closeClient = false),
                    )
                assertTrue(adapter.health.value.state is RuntimeLifecycleState.Stopped)
                assertFalse(adapter.supportsAgent(AgentKind.OPENCODE))
                val caps = adapter.capabilitiesFor(AgentKind.OPENCODE)
                assertEquals(CapabilitySupport.UNKNOWN, caps.structuredChat)
                assertFalse(caps.supports(Capability.STRUCTURED_CHAT))
                assertEquals(CapabilitySupport.UNKNOWN, caps.attachments)

                val refresh = adapter.refreshAgents()
                assertTrue((refresh as RuntimeResult.Failure).error is RuntimeCallError.BackendUnavailable)
                val list = adapter.listConversations()
                assertTrue((list as RuntimeResult.Failure).error is RuntimeCallError.BackendUnavailable)
                val create =
                    adapter.createConversation(
                        CreateConversationRequest(agent = AgentKind.OPENCODE, projectPath = "/workspace"),
                    )
                assertTrue((create as RuntimeResult.Failure).error is RuntimeCallError.BackendUnavailable)
                val send =
                    adapter.sendTurn(ConversationId("orca-local:missing"), UserTurn(text = "hello"))
                assertTrue((send as RuntimeResult.Failure).error is RuntimeCallError.BackendUnavailable)
                val cancel = adapter.cancelTurn(ConversationId("orca-local:missing"), null)
                assertTrue((cancel as RuntimeResult.Failure).error is RuntimeCallError.BackendUnavailable)
                val close = adapter.closeConversation(ConversationId("orca-local:missing"))
                assertTrue((close as RuntimeResult.Failure).error is RuntimeCallError.BackendUnavailable)
                val unknownConversation = adapter.observeConversation(ConversationId("other:something"))
                assertNull(withTimeoutOrNull(100) { unknownConversation.first() })
            }
        }

    @Test
    fun refreshesHealthAgentsCapabilitiesAndListsConversations() =
        runBlocking {
            withTimeout(10_000) {
                val fake = FakeOrcaServer(expectedToken = token)
                val received = CopyOnWriteArrayList<String>()
                fake.respond = { connection, request ->
                    val id = request.string("id")!!
                    val method = request.string("method")!!
                    received += method
                    when (method) {
                        "status.get" -> connection.sendOk(
                            id,
                            json(
                                """{"appVersion":"1.4.315","protocolVersion":"75","arch":"x64","health":{"terminalDaemon":{"state":"live","protocolVersion":75,"selfTest":{"ok":true,"verdict":"healthy"}}}}""",
                            ),
                        )
                        "agentSession.agents" -> connection.sendOk(
                            id,
                            json(
                                """{"agents":[{"agent":"opencode","capabilities":{"steering":"queue","imagePrompts":true}},{"agent":"codex","capabilities":{"rewind":true}},{"agent":"claude","capabilities":{}}]}""",
                            ),
                        )
                        "agentSession.subscribeStatus" -> {
                            val snapshot =
                                buildJsonObject {
                                    put("type", "snapshot")
                                    put(
                                        "sessions",
                                        buildJsonArray {
                                            add(
                                                json(
                                                    """{"sessionId":"s1","agent":"opencode","workspaceId":"ws1","conversationName":"First Chat","launchDirectory":"/workspace/a","status":"working","updatedAt":2000,"statusStartedAt":1000}""",
                                                ),
                                            )
                                            add(
                                                json(
                                                    """{"sessionId":"s2","agent":"codex","workspaceId":"ws2","latestPrompt":"Fix bug","launchDirectory":"/workspace/b","status":null,"updatedAt":1000,"latestTurn":{"itemId":"turn-9","observedAt":900,"turn":{"turnId":"turn-9","state":"completed"}}}""",
                                                ),
                                            )
                                            add(
                                                json(
                                                    """{"sessionId":"s3","agent":"claude","workspaceId":"ws3","updatedAt":3000}""",
                                                ),
                                            )
                                        },
                                    )
                                }
                            connection.sendOk(id, snapshot, streaming = true)
                        }
                        else -> connection.sendError(id, "method_not_found", "no")
                    }
                }
                val mock = MockWebServer().also { servers += it; it.start() }
                val (client, _) = newConnectedClient(fake, mock)
                var now = 777L
                var idCounter = 0
                val adapter =
                    OrcaAgentRuntimeAdapter(
                        backend = backend,
                        transport = DirectOrcaTransport(client, closeClient = false),
                        clock = { now },
                        idGenerator = { "id-${++idCounter}" },
                    )

                val health = adapter.refreshHealth()
                assertTrue("health failed: $health", health is RuntimeResult.Success)
                val ready = (health as RuntimeResult.Success).value.state as RuntimeLifecycleState.Ready
                assertEquals("1.4.315", ready.version)
                assertEquals(true, ready.terminalDaemonHealthy)
                assertTrue(ready.healthDetail!!.contains("protocol=75"))
                assertEquals(ready, (adapter.health.value.state))

                val agents = adapter.refreshAgents()
                assertTrue("agents failed: $agents", agents is RuntimeResult.Success)
                val descriptors = (agents as RuntimeResult.Success).value
                assertEquals(listOf(AgentKind.OPENCODE, AgentKind.CODEX), descriptors.map { it.agent })
                assertTrue(descriptors.all { it.installed })
                assertTrue(adapter.supportsAgent(AgentKind.OPENCODE))
                assertTrue(adapter.supportsAgent(AgentKind.CODEX))
                assertFalse(adapter.supportsAgent(AgentKind.ANTIGRAVITY))
                val caps = adapter.capabilitiesFor(AgentKind.OPENCODE)
                for (supported in listOf(Capability.STRUCTURED_CHAT, Capability.PERMISSIONS, Capability.QUESTIONS, Capability.TOOL_EVENTS)) {
                    assertEquals("$supported", CapabilitySupport.SUPPORTED, caps.supportOf(supported))
                }
                for (unsupported in listOf(Capability.STEERING, Capability.QUEUEING, Capability.ATTACHMENTS, Capability.FORK, Capability.EDIT_MESSAGES, Capability.DIFF, Capability.WORKTREES, Capability.ACCOUNT_SWITCHING, Capability.USAGE_REPORTING)) {
                    assertEquals("$unsupported", CapabilitySupport.UNSUPPORTED, caps.supportOf(unsupported))
                }
                assertFalse(adapter.capabilitiesFor(AgentKind.ANTIGRAVITY).supports(Capability.STRUCTURED_CHAT))

                val conversations = adapter.listConversations()
                assertTrue("list failed: $conversations", conversations is RuntimeResult.Success)
                val list = (conversations as RuntimeResult.Success).value
                assertEquals(listOf("s1", "s2"), list.map { it.sessionRef.nativeSessionId })
                val first = list[0]
                assertEquals(ConversationId("orca-local:s1"), first.id)
                assertEquals(backend, first.backendRef)
                assertEquals(ConversationRef("orca-local", "orca-inst-1", "s1"), first.sessionRef)
                assertEquals(AgentKind.OPENCODE, first.agent)
                assertEquals("First Chat", first.title)
                assertEquals(ConversationStatus.RUNNING, first.status)
                assertEquals("/workspace/a", first.workspacePath)
                assertEquals(1000L, first.createdAtMillis)
                assertEquals(2000L, first.updatedAtMillis)
                val second = list[1]
                assertEquals("Fix bug", second.title)
                assertEquals(ConversationStatus.IDLE, second.status)
                assertEquals(AgentKind.CODEX, second.agent)
                assertTrue(received.containsAll(listOf("status.get", "agentSession.agents", "agentSession.subscribeStatus")))
            }
        }

    @Test
    fun createSendCancelCloseUseExactFingerprintsAndCoordinateLeases() =
        runBlocking {
            withTimeout(10_000) {
                val fake = FakeOrcaServer(expectedToken = token)
                val requests = CopyOnWriteArrayList<JsonObject>()
                var sendCount = 0
                fake.respond = { connection, request ->
                    val id = request.string("id")!!
                    val method = request.string("method")!!
                    requests += request
                    when (method) {
                        "agentSession.create" -> {
                            assertEquals("1000-randomop", ((request["params"] as JsonObject)["envelope"] as JsonObject).string("clientOperationId"))
                            connection.sendOk(
                                id,
                                json(
                                    """{"ok":true,"replayed":false,"fence":4,"cursor":{"epoch":"e1","sequence":1},"value":{"sessionId":"sess-1","fence":4,"page":{"sessionId":"sess-1","epoch":"e1","direction":"tail","items":[],"removedItemIds":[],"submissions":[],"window":{"oldest":null,"newest":null,"nextCursor":{"epoch":"e1","sequence":1}},"hasOlder":false,"hasNewer":false},"unconfirmedClientMessageIds":[]}}""",
                                ),
                            )
                        }
                        "agentSession.send" -> {
                            sendCount++
                            if (sendCount == 1) {
                                connection.sendOk(
                                    id,
                                    json(
                                        """{"ok":true,"replayed":false,"fence":5,"cursor":{"epoch":"e1","sequence":3},"value":{"clientMessageId":"client-1","submission":{"clientMessageId":"client-1","fence":5,"payloadFingerprint":"x","dispatchState":"accepted","providerItemId":"m-1","reason":null,"submittedAt":1000,"resolvedAt":null,"answeredInTurn":{"turnItemId":"turn-1","via":"start"}}}}""",
                                    ),
                                )
                            } else {
                                connection.sendOk(
                                    id,
                                    json("""{"ok":false,"refusal":{"code":"agent_session_operation_conflict","message":"runtime fence mismatch"}}"""),
                                )
                            }
                        }
                        "agentSession.cancel" -> connection.sendOk(
                            id,
                            json("""{"ok":true,"replayed":false,"fence":6,"cursor":{"epoch":"e1","sequence":4},"value":{"turnId":"turn-1","cancelled":true}}"""),
                        )
                        "agentSession.close" -> connection.sendOk(id, json("""{"ok":true}"""))
                        "agentSession.history" -> connection.sendOk(id, json("""{"ok":true,"page":{"fence":4,"sessionId":"sess-1","epoch":"e1","direction":"tail","items":[],"removedItemIds":[],"submissions":[],"window":{"oldest":null,"newest":null,"nextCursor":{"epoch":"e1","sequence":0}},"hasOlder":false,"hasNewer":false}}"""))
                        else -> connection.sendError(id, "method_not_found", "no")
                    }
                }
                val mock = MockWebServer().also { servers += it; it.start() }
                val (client, _) = newConnectedClient(fake, mock)
                val supervisor = OrcaRuntimeSupervisor(backend = backend)
                var now = 1000L
                val ids = ArrayDeque(listOf("sess-1", "random-op", "op-cancel"))
                val adapter =
                    OrcaAgentRuntimeAdapter(
                        backend = backend,
                        transport = DirectOrcaTransport(client, closeClient = false),
                        supervisor = supervisor,
                        clock = { now },
                        idGenerator = { ids.removeFirst() },
                    )

                val created =
                    adapter.createConversation(
                        CreateConversationRequest(
                            agent = AgentKind.OPENCODE,
                            projectPath = "/workspace",
                            title = "My Chat",
                            botId = "bot-1",
                        ),
                    )
                assertTrue("create failed: $created", created is RuntimeResult.Success)
                val summary = (created as RuntimeResult.Success).value
                assertEquals(ConversationId("orca-local:sess-1"), summary.id)
                assertEquals("My Chat", summary.title)
                assertEquals("bot-1", summary.botId)
                assertEquals(ConversationStatus.IDLE, summary.status)
                assertEquals(4, adapter.cachedFence(summary.id))

                val createParams = requests.first { it.string("method") == "agentSession.create" }["params"] as JsonObject
                val createEnvelope = createParams["envelope"] as JsonObject
                assertTrue(createEnvelope.containsKey("expectedRuntimeFence"))
                assertEquals(createEnvelope["expectedRuntimeFence"], kotlinx.serialization.json.JsonNull)
                assertEquals("path:/workspace", createParams.string("worktree"))
                assertEquals("opencode", createParams.string("agent"))
                // Cross-language fixture computed with Node against Orca's canonicalize+SHA-256.
                assertEquals(
                    "7714c301d02340fb5040f90e96623d3fab9e742911fb29de7656e26c5e794a7c",
                    createEnvelope.string("payloadFingerprint"),
                )
                val expectedCreateFp =
                    OrcaStructuredWire.payloadFingerprint(
                        "agentSession.create",
                        "sess-1",
                        buildJsonObject {
                            put("worktree", "path:/workspace")
                            put("agent", "opencode")
                        },
                    )
                assertEquals(expectedCreateFp, createEnvelope.string("payloadFingerprint"))

                val handle =
                    adapter.sendTurn(
                        summary.id,
                        UserTurn(text = "hello world", clientMessageId = "client-1"),
                    )
                assertTrue("send failed: $handle", handle is RuntimeResult.Success)
                val turn = (handle as RuntimeResult.Success).value
                assertEquals("turn-1", turn.turnId)
                assertEquals("client-1", turn.clientMessageId)
                assertEquals(1, supervisor.health.value.activeWorkCount)
                val sendParams = requests.first { it.string("method") == "agentSession.send" }["params"] as JsonObject
                val sendEnvelope = sendParams["envelope"] as JsonObject
                assertEquals(4, sendEnvelope.int("expectedRuntimeFence"))
                assertEquals(
                    "f0c21c04ede18beede5e13782df8b1355fafd454b07905bd27c54695bc2eedfa",
                    sendEnvelope.string("payloadFingerprint"),
                )
                val sendBody = sendParams["body"] as JsonObject
                assertEquals("message", sendBody.string("kind"))
                assertEquals("user", sendBody.string("role"))
                assertEquals(
                    """[{"type":"text","text":"hello world"}]""",
                    sendBody["blocks"].toString(),
                )

                val attachments =
                    adapter.sendTurn(
                        summary.id,
                        UserTurn(text = "hi", attachmentIds = listOf("att-1")),
                    )
                assertTrue((attachments as RuntimeResult.Failure).error is RuntimeCallError.NotSupported)

                // A refused send surfaces the refusal and does not acquire another lease.
                val refused =
                    adapter.sendTurn(
                        summary.id,
                        UserTurn(text = "hello world", clientMessageId = "client-2"),
                    )
                val refusalError = (refused as RuntimeResult.Failure).error
                assertTrue(refusalError is RuntimeCallError.InvalidRequest)
                assertTrue(refusalError.message.contains("agent_session_operation_conflict"))
                assertEquals(1, supervisor.health.value.activeWorkCount)

                val cancelled = adapter.cancelTurn(summary.id, turn.turnId)
                assertTrue("cancel failed: $cancelled", cancelled is RuntimeResult.Success)
                assertEquals(0, supervisor.health.value.activeWorkCount)
                val cancelParams = requests.first { it.string("method") == "agentSession.cancel" }["params"] as JsonObject
                val cancelEnvelope = cancelParams["envelope"] as JsonObject
                assertEquals(5, cancelEnvelope.int("expectedRuntimeFence"))
                assertEquals("turn-1", cancelParams.string("turnId"))
                assertEquals(
                    "5c8e613ac81fefb416b5bf96e0393c81a86d6334b518d87762b7e1456e39fc60",
                    cancelEnvelope.string("payloadFingerprint"),
                )

                val closed = adapter.closeConversation(summary.id)
                assertTrue("close failed: $closed", closed is RuntimeResult.Success)
                val closeParams = requests.first { it.string("method") == "agentSession.close" }["params"] as JsonObject
                assertEquals("sess-1", closeParams.string("sessionId"))
            }
        }

    @Test
    fun resolvesFenceFromHistoryWhenNoSubscriptionOrCreateFenceWasSeen() =
        runBlocking {
            withTimeout(10_000) {
                val fake = FakeOrcaServer(expectedToken = token)
                val requests = CopyOnWriteArrayList<JsonObject>()
                fake.respond = { connection, request ->
                    val id = request.string("id")!!
                    val method = request.string("method")!!
                    requests += request
                    when (method) {
                        "agentSession.history" ->
                            connection.sendOk(id, json("""{"ok":true,"fence":3,"page":{"fence":3}}"""))
                        "agentSession.send" -> connection.sendOk(
                            id,
                            json(
                                """{"ok":true,"fence":4,"cursor":{"epoch":"e","sequence":1},"value":{"clientMessageId":"cm-1","submission":{"clientMessageId":"cm-1","fence":4,"payloadFingerprint":"x","dispatchState":"accepted","providerItemId":"m","reason":null,"submittedAt":1,"resolvedAt":null}}}""",
                            ),
                        )
                        else -> connection.sendError(id, "method_not_found", "no")
                    }
                }
                val mock = MockWebServer().also { servers += it; it.start() }
                val (client, _) = newConnectedClient(fake, mock)
                val adapter = OrcaAgentRuntimeAdapter(backend, DirectOrcaTransport(client, closeClient = false))
                val result = adapter.sendTurn(ConversationId("orca-local:existing-session"), UserTurn(text = "hi"))
                assertTrue(result is RuntimeResult.Success)
                val historyParams = requests.first { it.string("method") == "agentSession.history" }["params"] as JsonObject
                assertEquals("existing-session", historyParams.string("sessionId"))
                assertEquals("tail", historyParams.string("direction"))
                val sendParams = requests.first { it.string("method") == "agentSession.send" }["params"] as JsonObject
                assertEquals(3, (sendParams["envelope"] as JsonObject).int("expectedRuntimeFence"))
                assertEquals(4, adapter.cachedFence(ConversationId("orca-local:existing-session")))
            }
        }

    @Test
    fun streamsTranscriptEventsAndAnswersApprovalQuestionAndOptions() =
        runBlocking {
            withTimeout(10_000) {
                val fake = FakeOrcaServer(expectedToken = token)
                val requests = CopyOnWriteArrayList<JsonObject>()
                var optionFence = 12
                fake.respond = { connection, request ->
                    val id = request.string("id")!!
                    val method = request.string("method")!!
                    requests += request
                    when (method) {
                        "agentSession.create" -> connection.sendOk(
                            id,
                            json("""{"ok":true,"fence":10,"value":{"sessionId":"stream-1","fence":10}}"""),
                        )
                        "agentSession.subscribe" -> {
                            val snapshot =
                                json(
                                    """
                                    {
                                      "type":"snapshot","sessionId":"stream-1","fence":10,
                                      "page":{
                                        "sessionId":"stream-1","epoch":"ep","fence":10,
                                        "items":[
                                          {"itemId":"turn-1","revision":1,"sequence":1,"turnScope":{"kind":"turn","turnItemId":"turn-1"},"body":{"kind":"turn","turnId":"turn-1","state":"running"}},
                                          {"itemId":"m-1","revision":1,"sequence":2,"turnScope":{"kind":"turn","turnItemId":"turn-1"},"body":{"kind":"message","role":"assistant","blocks":[{"type":"text","text":"Hello"}]}},
                                          {"itemId":"tool-1","revision":1,"sequence":3,"turnScope":{"kind":"turn","turnItemId":"turn-1"},"body":{"kind":"tool-call","name":"bash","input":{"command":"pwd"},"state":"running"}},
                                          {"itemId":"approval-1","revision":1,"sequence":4,"turnScope":{"kind":"turn","turnItemId":"turn-1"},"body":{"kind":"approval","title":"Run shell","detail":"pwd","options":[{"id":"opt-allow","label":"Allow once","intent":"allow_once"},{"id":"opt-always","label":"Always","intent":"allow_always"},{"id":"opt-deny","label":"Deny","intent":"reject_once"}],"resolution":{"state":"pending","selectedOptionId":null,"resolvedBy":null,"resolvedAt":null}}},
                                          {"itemId":"question-1","revision":1,"sequence":5,"turnScope":{"kind":"turn","turnItemId":"turn-1"},"body":{"kind":"question","question":"Which mode?","options":[{"id":"q-fast","label":"Fast"},{"id":"q-safe","label":"Safe"}],"freeTextQuestionId":"q-free","resolution":{"state":"pending","selectedOptionId":null,"resolvedBy":null,"resolvedAt":null}}}
                                        ],
                                        "removedItemIds":[],"submissions":[],
                                        "window":{"oldest":null,"newest":null,"nextCursor":{"epoch":"ep","sequence":5}},
                                        "hasOlder":false,"hasNewer":false
                                      }
                                    }
                                    """,
                                )
                            connection.sendOk(id, snapshot, streaming = true)
                            val batch =
                                json(
                                    """
                                    {
                                      "type":"batch","sessionId":"stream-1","fence":10,
                                      "batch":{
                                        "cursor":{"epoch":"ep","sequence":8},
                                        "items":[
                                          {"itemId":"m-1","revision":2,"sequence":6,"turnScope":{"kind":"turn","turnItemId":"turn-1"},"body":{"kind":"message","role":"assistant","blocks":[{"type":"text","text":""}]},"textAppend":{"from":5,"text":" world"}},
                                          {"itemId":"tool-1","revision":2,"sequence":7,"turnScope":{"kind":"turn","turnItemId":"turn-1"},"body":{"kind":"tool-call","name":"bash","input":{"command":"pwd"},"state":"completed"}},
                                          {"itemId":"turn-1","revision":2,"sequence":8,"turnScope":{"kind":"turn","turnItemId":"turn-1"},"body":{"kind":"turn","turnId":"turn-1","state":"completed","outcome":"completed"}}
                                        ],
                                        "removedItemIds":[],"submissions":[]
                                      }
                                    }
                                    """,
                                )
                            connection.sendOk(id, batch, streaming = true)
                        }
                        "agentSession.respondToApproval" -> connection.sendOk(
                            id,
                            json("""{"ok":true,"replayed":false,"fence":11,"value":{"itemId":"approval-1","revision":2}}"""),
                        )
                        "agentSession.respondToQuestion" -> connection.sendOk(
                            id,
                            json("""{"ok":true,"replayed":false,"fence":12,"value":{"itemId":"question-1","revision":2}}"""),
                        )
                        "agentSession.setOption" -> {
                            optionFence += 1
                            connection.sendOk(
                                id,
                                json("""{"ok":true,"replayed":false,"fence":$optionFence,"value":{"key":"k","value":"v"}}"""),
                            )
                        }
                        else -> connection.sendError(id, "method_not_found", "no")
                    }
                }
                val mock = MockWebServer().also { servers += it; it.start() }
                val (client, _) = newConnectedClient(fake, mock)
                val supervisor = OrcaRuntimeSupervisor(backend = backend)
                val ids = ArrayDeque(listOf("stream-1", "op-create", "op-approval", "op-question", "op-option-1", "op-option-2", "op-option-3"))
                val adapter =
                    OrcaAgentRuntimeAdapter(
                        backend = backend,
                        transport = DirectOrcaTransport(client, closeClient = false),
                        supervisor = supervisor,
                        idGenerator = { ids.removeFirst() },
                    )

                val created =
                    adapter.createConversation(
                        CreateConversationRequest(agent = AgentKind.OPENCODE, projectPath = "/workspace"),
                    )
                assertTrue(created is RuntimeResult.Success)
                val conversationId = (created as RuntimeResult.Success).value.id
                assertEquals(ConversationId("orca-local:stream-1"), conversationId)

                val events = withTimeout(4000) { adapter.observeConversation(conversationId).take(8).toList() }
                assertEquals(
                    listOf("TurnStarted", "TextDelta", "ToolActivity", "ApprovalRequested", "QuestionAsked", "TextDelta", "ToolActivity", "TurnFinished"),
                    events.map { it::class.simpleName },
                )
                val started = events[0] as ConversationEvent.TurnStarted
                assertEquals("turn-1", started.turnId)
                assertEquals(conversationId, started.conversationId)
                val firstDelta = events[1] as ConversationEvent.TextDelta
                assertEquals("m-1", firstDelta.itemId)
                assertEquals("Hello", firstDelta.delta)
                val toolStarted = events[2] as ConversationEvent.ToolActivity
                assertEquals(ToolPhase.STARTED, toolStarted.phase)
                assertTrue(toolStarted.summary.startsWith("bash"))
                val approval = events[3] as ConversationEvent.ApprovalRequested
                assertEquals("approval-1", approval.requestId)
                assertEquals("Run shell", approval.title)
                assertEquals("pwd", approval.detail)
                val question = events[4] as ConversationEvent.QuestionAsked
                assertEquals("question-1", question.requestId)
                assertEquals("Which mode?", question.question)
                assertEquals(listOf("Fast", "Safe"), question.options)
                val secondDelta = events[5] as ConversationEvent.TextDelta
                assertEquals(" world", secondDelta.delta)
                assertEquals(ToolPhase.COMPLETED, (events[6] as ConversationEvent.ToolActivity).phase)
                val finished = events[7] as ConversationEvent.TurnFinished
                assertEquals(TurnOutcome.COMPLETED, finished.outcome)

                val approvalResponse = adapter.respondToApproval(conversationId, "approval-1", ApprovalDecision.ALLOW_ONCE)
                assertTrue("approval failed: $approvalResponse", approvalResponse is RuntimeResult.Success)
                val approvalParams =
                    requests.first { it.string("method") == "agentSession.respondToApproval" }["params"] as JsonObject
                assertEquals("approval-1", approvalParams.string("itemId"))
                assertEquals(1, approvalParams.int("expectedRevision"))
                assertEquals("opt-allow", approvalParams.string("optionId"))
                val approvalEnvelope = approvalParams["envelope"] as JsonObject
                assertEquals(10, approvalEnvelope.int("expectedRuntimeFence"))
                assertEquals(
                    OrcaStructuredWire.payloadFingerprint(
                        "agentSession.respondToApproval",
                        "stream-1",
                        buildJsonObject {
                            put("itemId", "approval-1")
                            put("expectedRevision", 1)
                            put("optionId", "opt-allow")
                        },
                    ),
                    approvalEnvelope.string("payloadFingerprint"),
                )

                val questionResponse =
                    adapter.respondToQuestion(
                        conversationId,
                        "question-1",
                        QuestionAnswer(selectedOptions = listOf("Fast"), freeText = "careful"),
                    )
                assertTrue("question failed: $questionResponse", questionResponse is RuntimeResult.Success)
                val questionParams =
                    requests.first { it.string("method") == "agentSession.respondToQuestion" }["params"] as JsonObject
                val answers = questionParams["answers"] as JsonArray
                assertEquals(1, answers.size)
                val answer = answers[0] as JsonObject
                assertEquals("q-free", answer.string("questionId"))
                assertEquals("""["q-fast"]""", answer["optionIds"].toString())
                assertEquals("careful", answer.string("other"))
                val questionEnvelope = questionParams["envelope"] as JsonObject
                assertEquals(11, questionEnvelope.int("expectedRuntimeFence"))

                val optionsResult =
                    adapter.updateSessionOptions(
                        conversationId,
                        SessionOptionsPatch(modelId = "m-1", reasoningEffortId = "high", fastMode = true),
                    )
                assertTrue("setOption failed: $optionsResult", optionsResult is RuntimeResult.Success)
                val optionRequests = requests.filter { it.string("method") == "agentSession.setOption" }
                assertEquals(3, optionRequests.size)
                val optionParams = optionRequests.map { it["params"] as JsonObject }
                assertEquals(listOf("model" to "m-1", "effort" to "high", "fastMode" to "true"), optionParams.map { it.string("key") to it.string("value") })
                assertEquals(12, (optionParams[0]["envelope"] as JsonObject).int("expectedRuntimeFence"))
                assertEquals(13, (optionParams[1]["envelope"] as JsonObject).int("expectedRuntimeFence"))
                assertEquals(14, (optionParams[2]["envelope"] as JsonObject).int("expectedRuntimeFence"))
                val agentSwitch =
                    adapter.updateSessionOptions(conversationId, SessionOptionsPatch(agentId = "codex"))
                assertTrue((agentSwitch as RuntimeResult.Failure).error is RuntimeCallError.NotSupported)
                val unknownPrompt = adapter.respondToApproval(conversationId, "missing", ApprovalDecision.DENY)
                assertTrue((unknownPrompt as RuntimeResult.Failure).error is RuntimeCallError.InvalidRequest)
            }
        }

    @Test
    fun runtimeBackendConnectsRegistersOnlyObservedAgentsWithGateway() =
        runBlocking {
            withTimeout(15_000) {
                val fake = FakeOrcaServer(expectedToken = token)
                fake.respond = { connection, request ->
                    val id = request.string("id")!!
                    val method = request.string("method")!!
                    when (method) {
                        "status.get" -> connection.sendOk(
                            id,
                            json("""{"appVersion":"1.4.315","protocolVersion":"75","health":{"terminalDaemon":{"state":"live","selfTest":{"ok":true}}}}"""),
                        )
                        "agentSession.agents" -> connection.sendOk(
                            id,
                            json("""{"agents":[{"agent":"opencode","capabilities":{}},{"agent":"codex","capabilities":{}}]}"""),
                        )
                        "accounts.subscribe" -> connection.sendOk(
                            id,
                            json("""{"type":"ready","subscriptionId":"sub-a","snapshot":{"codex":{"accounts":[],"activeAccountId":null,"systemDefault":{"hasAuth":false,"authKind":"none","email":null}},"rateLimits":{"codex":null}}}"""),
                            streaming = true,
                        )
                        "accounts.unsubscribe" -> connection.sendOk(id, json("""{"unsubscribed":true}"""))
                        else -> connection.sendError(id, "method_not_found", "no")
                    }
                }
                val mock = MockWebServer().also { servers += it; it.start() }
                mock.enqueue(MockResponse().withWebSocketUpgrade(fake))
                val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
                val supervisor =
                    OrcaRuntimeSupervisor(
                        backend = backend,
                        launcher = object : OrcaServerLauncher {
                            override fun launch(spec: OrcaServerLaunchSpec, onLogLine: (String) -> Unit): OrcaServerHandle =
                                error("not used in this test")
                        },
                        launchSpec = OrcaServerLaunchSpec("orca-inst-1", "/poc/data", 6768),
                        installedVersion = "1.4.315",
                    )
                val backendFacade =
                    OrcaRuntimeBackend(
                        backend = backend,
                        supervisor = supervisor,
                        scope = scope,
                        crypto = TestOrcaCrypto(),
                        reconnectPolicy = OrcaReconnectPolicy(delaysMillis = listOf(20, 40), maxAttempts = 2),
                    ).also { backends += it }
                val gateway = RuntimeGateway(RuntimeEngineMode.ORCA_PRIMARY)
                assertFalse("not connected yet must not register", backendFacade.registerWithGateway(gateway))

                val endpoint = "ws://${mock.hostName}:${mock.port}/"
                val connected = backendFacade.connect(pairing(), endpointOverride = endpoint, requestTimeoutMillis = 2000)
                assertTrue("backend connect failed: $connected", connected is RuntimeResult.Success)
                assertNotNull(backends[0].agent)
                assertNotNull(backends[0].account)
                assertTrue(backends[0].agent!!.supportsAgent(AgentKind.OPENCODE))
                assertTrue(backends[0].agent!!.supportsAgent(AgentKind.CODEX))
                assertFalse(backends[0].agent!!.supportsAgent(AgentKind.ANTIGRAVITY))
                val opencodeHealthy = backendFacade.agent!!.refreshHealth()
                assertTrue(opencodeHealthy is RuntimeResult.Success)
                assertEquals("1.4.315", (opencodeHealthy as RuntimeResult.Success).value.let { (it.state as RuntimeLifecycleState.Ready).version })

                val nativeAntigravity =
                    RuntimeBackendRef("antigravity-local", RuntimeBackendKind.ANTIGRAVITY_LOCAL, "installed", "Antigravity")
                gateway.registerBackend(RegisteredBackend(nativeAntigravity, setOf(AgentKind.ANTIGRAVITY)))
                assertTrue(backendFacade.registerWithGateway(gateway))
                assertEquals(backend, gateway.backendForNewConversation(AgentKind.OPENCODE))
                assertEquals(backend, gateway.backendForNewConversation(AgentKind.CODEX))
                // Unreported agent falls back to native instead of pretending Orca supports it.
                assertEquals(nativeAntigravity, gateway.backendForNewConversation(AgentKind.ANTIGRAVITY))
                assertSame(backendFacade.agent, gateway.adapterForNewConversation(AgentKind.CODEX))

                val stopped = backendFacade.stopRuntime()
                assertTrue(stopped is RuntimeResult.Success)
                assertTrue(backendFacade.connection == null)
            }
        }
}
