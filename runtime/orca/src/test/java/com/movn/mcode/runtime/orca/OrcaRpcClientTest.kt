package com.movn.mcode.runtime.orca

import com.movn.mcode.core.common.SecretRedactor
import com.movn.mcode.runtime.api.RuntimeCallError
import com.movn.mcode.runtime.api.RuntimeResult
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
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
import org.junit.Assert.assertTrue
import org.junit.Test

class OrcaRpcClientTest {
    private val token = "tok-test"
    private val desktopPublicKeyB64 =
        Base64.getEncoder().encodeToString(TestOrcaCrypto.keyPairFromSecret(ByteArray(32) { 1 }).publicKey())
    private val servers = ArrayList<MockWebServer>()
    private val clients = ArrayList<OrcaRpcClient>()

    @After
    fun tearDown() {
        for (client in clients) {
            runCatching { client.close() }
        }
        for (server in servers) {
            runCatching { server.shutdown() }
        }
    }

    private data class Endpoint(
        val mock: MockWebServer,
        val url: String,
    )

    private fun newMockServer(): MockWebServer {
        val mock = MockWebServer()
        mock.start()
        servers += mock
        return mock
    }

    private fun enqueueUpgrade(
        mock: MockWebServer,
        fake: FakeOrcaServer,
    ): Endpoint {
        mock.enqueue(MockResponse().withWebSocketUpgrade(fake))
        return Endpoint(mock, "ws://${mock.hostName}:${mock.port}/")
    }

    private fun enqueueServer(fake: FakeOrcaServer): Endpoint = enqueueUpgrade(newMockServer(), fake)

    private fun pairing(tokenValue: String = token): OrcaPairingCode {
        val json =
            buildJsonObject {
                put("v", 2)
                put("endpoint", "ws://127.0.0.1:1")
                put("deviceToken", tokenValue)
                put("publicKeyB64", desktopPublicKeyB64)
                put("pairedDeviceId", "device-1")
                put("scope", "runtime")
            }.toString()
        val code = Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray())
        val result = OrcaPairingCode.parse("orca://pair?code=$code")
        assertTrue(result is OrcaPairingParseResult.Success)
        return (result as OrcaPairingParseResult.Success).pairing
    }

    private fun newClient(
        allowlist: OrcaMethodAllowlist = OrcaMethodAllowlist.default(),
        logger: OrcaRpcLogger = OrcaRpcLogger.NONE,
    ): OrcaRpcClient {
        val client =
            OrcaRpcClient(
                allowlist = allowlist,
                crypto = TestOrcaCrypto(),
                okHttpClient =
                    OkHttpClient
                        .Builder()
                        .connectTimeout(1, TimeUnit.SECONDS)
                        .readTimeout(0, TimeUnit.MILLISECONDS)
                        .build(),
                logger = logger,
            )
        clients += client
        return client
    }

    private suspend fun connectOk(
        client: OrcaRpcClient,
        endpointUrl: String,
        pairingValue: OrcaPairingCode = pairing(),
        timeoutMillis: Long = 3_000,
    ): OrcaConnectionInfo {
        val result = client.connect(pairingValue, endpointOverride = endpointUrl, requestTimeoutMillis = timeoutMillis)
        assertTrue("connect failed: $result", result is RuntimeResult.Success)
        return (result as RuntimeResult.Success).value
    }

    private fun failureOf(result: RuntimeResult<*>): RuntimeCallError {
        assertTrue("expected failure, got $result", result is RuntimeResult.Failure)
        return (result as RuntimeResult.Failure).error
    }

    private fun kindOf(error: RuntimeCallError): OrcaRpcFailureKind = OrcaRpcErrors.kindOf(error)

    @Test
    fun connectRequestKeepaliveAndRedaction() =
        runBlocking {
            withTimeout(10_000) {
                val secretToken = "tok-secret-0123456789"
                val fake = FakeOrcaServer(expectedToken = secretToken)
                fake.respond = { connection, request ->
                    val id = request.string("id")!!
                    when (request.string("method")) {
                        "status.get" -> {
                            connection.sendKeepalive()
                            connection.sendOk(
                                id,
                                buildJsonObject {
                                    put("runtimeId", "rt-1")
                                    put("version", "1.4.315")
                                },
                            )
                        }
                        "accounts.list" -> connection.sendOk(
                            id,
                            buildJsonObject { put("accounts", buildJsonArray {}) },
                        )
                        else -> connection.sendError(id, "method_not_found", "no")
                    }
                }
                val endpoint = enqueueServer(fake)
                val logs = CopyOnWriteArrayList<String>()
                val client =
                    newClient(
                        logger =
                            OrcaRpcLogger { level, event, detail ->
                                logs += "$level|$event|${detail ?: ""}"
                            },
                    )
                val pairingValue = pairing(secretToken)
                assertFalse(pairingValue.toString().contains(secretToken))
                assertFalse(secretToken in pairingValue.toString())

                val info = connectOk(client, endpoint.url, pairingValue)
                assertEquals(endpoint.url, info.endpoint)
                assertEquals(desktopPublicKeyB64, info.hostPublicKeyB64)
                assertEquals(44, info.transcriptHashB64.length)
                assertEquals("device-1", info.pairedDeviceId)
                assertEquals("runtime", info.scope)
                assertEquals(info, client.connectionInfo)
                assertTrue(client.isConnected)
                assertEquals(OrcaConnectionState.CONNECTED, client.currentState)
                assertNull(client.lastFailure)

                val hello = Json.parseToJsonElement(fake.helloText.get()!!) as JsonObject
                assertEquals("e2ee_hello", hello.string("type"))
                assertEquals(2, hello.int("v"))
                val capabilities = hello["capabilities"] as JsonObject
                assertFalse("default hello must not offer ciphers", capabilities.containsKey("ciphers"))
                assertEquals("[2]", capabilities["framing"].toString())
                assertEquals("""["text","binary"]""", capabilities["payloadKinds"].toString())
                val context = hello["context"] as JsonObject
                assertEquals("orca-mobile-e2ee", context.string("protocol"))
                assertEquals("mobile", context.string("initiator"))
                assertEquals("desktop", context.string("responder"))
                assertEquals("direct", context.string("transport"))
                assertFalse(fake.helloText.get()!!.contains(secretToken))

                val auth = fake.authJson.get()!!
                assertEquals(setOf("type", "v", "transcriptHashB64", "deviceToken"), auth.keys)
                assertEquals("e2ee_auth", auth.string("type"))
                assertEquals(2, auth.int("v"))
                assertEquals(secretToken, auth.string("deviceToken"))
                assertEquals(info.transcriptHashB64, auth.string("transcriptHashB64"))

                val status = client.request("status.get")
                assertTrue("status.get failed: $status", status is RuntimeResult.Success)
                assertEquals(
                    "rt-1",
                    ((status as RuntimeResult.Success).value as JsonObject).string("runtimeId"),
                )
                val accounts =
                    client.request("accounts.list", buildJsonObject { put("refreshUsage", false) })
                assertTrue("accounts.list failed: $accounts", accounts is RuntimeResult.Success)

                assertEquals(2, fake.receivedRequests.size)
                val ids = fake.receivedRequests.map { it.string("id")!! }
                assertEquals(2, ids.toSet().size)
                for (request in fake.receivedRequests) {
                    assertFalse("request frames must not carry deviceToken", request.containsKey("deviceToken"))
                    assertFalse(request.toString().contains(secretToken))
                }
                assertEquals(listOf("status.get", "accounts.list"), fake.receivedMethods)
                assertEquals(
                    """{"refreshUsage":false}""",
                    fake.receivedRequests[1]["params"].toString(),
                )

                assertTrue(logs.isNotEmpty())
                for (entry in logs) {
                    assertFalse(entry.contains(secretToken))
                    assertFalse(entry.contains("deviceToken"))
                    assertFalse(entry.contains("e2ee_auth"))
                }
                assertFalse(SecretRedactor.containsLikelySecret(logs.joinToString("\n")))
                assertFalse(SecretRedactor.containsLikelySecret(client.toString()))
            }
        }

    @Test
    fun allowlistRejectsUnapprovedMethodsLocallyAndSupportsAppendPolicy() =
        runBlocking {
            withTimeout(10_000) {
                val fake = FakeOrcaServer(expectedToken = token)
                val endpoint = enqueueServer(fake)
                val client = newClient()

                val beforeConnect = client.request("agentSession.send")
                val beforeError = failureOf(beforeConnect)
                assertTrue(beforeError is RuntimeCallError.NotSupported)
                assertEquals("agentSession.send", (beforeError as RuntimeCallError.NotSupported).feature)
                assertEquals(OrcaRpcFailureKind.NOT_SUPPORTED, kindOf(beforeError))

                val notConnected = client.request("status.get")
                assertEquals(OrcaRpcFailureKind.DISCONNECTED, kindOf(failureOf(notConnected)))
                assertEquals(OrcaConnectionState.DISCONNECTED, client.currentState)

                connectOk(client, endpoint.url, timeoutMillis = 2000)
                val denied = client.request("agentSession.send")
                val deniedError = failureOf(denied)
                assertTrue(deniedError is RuntimeCallError.NotSupported)
                assertEquals(OrcaRpcFailureKind.NOT_SUPPORTED, kindOf(deniedError))
                assertTrue(fake.receivedRequests.isEmpty())

                val invalidName = client.request("bad method")
                assertTrue(invalidName is RuntimeResult.Failure)
                assertTrue((invalidName as RuntimeResult.Failure).error is RuntimeCallError.InvalidRequest)
                assertEquals(OrcaRpcFailureKind.INVALID_REQUEST, kindOf(invalidName.error))

                val rejectedEvents = CopyOnWriteArrayList<JsonElement>()
                val rejected =
                    client.subscribe("agentSession.send", JsonObject(emptyMap()), { rejectedEvents += it })
                assertTrue(rejected.isClosed)
                assertTrue(rejected.error is RuntimeCallError.NotSupported)
                assertEquals(1, rejectedEvents.size)
                assertEquals("error", (rejectedEvents[0] as JsonObject).string("type"))
                assertTrue(fake.receivedRequests.isEmpty())

                val allowed = client.request("status.get")
                assertTrue(allowed is RuntimeResult.Success)
                assertTrue(client.isConnected)

                // Append policy: default set remains plus the caller-approved method.
                val fake2 = FakeOrcaServer(expectedToken = token)
                fake2.respond = { connection, request ->
                    connection.sendOk(
                        request.string("id")!!,
                        buildJsonObject { put("agents", buildJsonArray {}) },
                    )
                }
                val endpoint2 = enqueueServer(fake2)
                val client2 = newClient(allowlist = OrcaMethodAllowlist.withAdditional(listOf("agentSession.agents")))
                connectOk(client2, endpoint2.url, timeoutMillis = 2000)
                val agents = client2.request("agentSession.agents")
                assertTrue("agents failed: $agents", agents is RuntimeResult.Success)
                assertEquals(listOf("agentSession.agents"), fake2.receivedMethods)
            }
        }

    @Test
    fun serverErrorEnvelopesMapToDistinctFailuresAndScrubTokens() =
        runBlocking {
            withTimeout(10_000) {
                val fake = FakeOrcaServer(expectedToken = token)
                fake.respond = { connection, request ->
                    val id = request.string("id")!!
                    when (request.string("method")) {
                        "status.get" -> connection.sendError(id, "method_not_found", "no handler")
                        "accounts.list" -> connection.sendError(id, "invalid_argument", "bad params")
                        "worktree.list" -> connection.sendError(id, "internal_error", "boom")
                        "worktree.ps" -> connection.sendError(id, "unauthorized", "revoked $token for device")
                        else -> connection.sendError(id, "internal_error", "unexpected")
                    }
                }
                val endpoint = enqueueServer(fake)
                val client = newClient()
                connectOk(client, endpoint.url, timeoutMillis = 2000)

                val notFound = failureOf(client.request("status.get"))
                assertTrue(notFound is RuntimeCallError.NotSupported)
                assertEquals("status.get", (notFound as RuntimeCallError.NotSupported).feature)
                assertEquals(OrcaRpcFailureKind.NOT_SUPPORTED, kindOf(notFound))

                val invalid = failureOf(client.request("accounts.list"))
                assertTrue(invalid is RuntimeCallError.InvalidRequest)
                assertEquals(OrcaRpcFailureKind.INVALID_REQUEST, kindOf(invalid))
                assertTrue(invalid.message.contains("invalid_argument"))
                assertFalse(invalid.message.contains(token))

                val serverError = failureOf(client.request("worktree.list"))
                assertEquals(OrcaRpcFailureKind.SERVER_ERROR, kindOf(serverError))
                assertTrue(serverError is RuntimeCallError.Transport)
                assertTrue((serverError as RuntimeCallError.Transport).recoverable)
                assertTrue(serverError.message.contains("internal_error"))
                assertTrue(serverError.message.contains("boom"))
                assertTrue(client.isConnected)

                val unauthorized = failureOf(client.request("worktree.ps"))
                assertTrue(unauthorized is RuntimeCallError.AuthenticationRequired)
                assertEquals(OrcaRpcFailureKind.UNAUTHORIZED, kindOf(unauthorized))
                assertFalse(unauthorized.message.contains(token))
                assertTrue(unauthorized.message.contains("<redacted>"))
                assertFalse(client.isConnected)
                assertEquals(OrcaConnectionState.FAILED, client.currentState)
                assertEquals(4, fake.receivedRequests.size)

                val after = failureOf(client.request("status.get"))
                assertEquals(OrcaRpcFailureKind.DISCONNECTED, kindOf(after))
            }
        }

    @Test
    fun requestTimeoutAllowsLateResponseIgnoredAndConnectionRemainsUsable() =
        runBlocking {
            withTimeout(10_000) {
                val delayedId = AtomicReference<String?>()
                val delayedSeen = CountDownLatch(1)
                val fake = FakeOrcaServer(expectedToken = token)
                fake.respond = { connection, request ->
                    val id = request.string("id")!!
                    when (request.string("method")) {
                        "worktree.ps" -> {
                            delayedId.set(id)
                            delayedSeen.countDown()
                        }
                        "status.get" ->
                            connection.sendOk(
                                id,
                                buildJsonObject { put("runtimeId", "rt-ok") },
                            )
                        else -> connection.sendError(id, "method_not_found", "no")
                    }
                }
                val endpoint = enqueueServer(fake)
                val client = newClient()
                connectOk(client, endpoint.url, timeoutMillis = 2000)

                val timedOut = client.request("worktree.ps", timeoutMillis = 150)
                val error = failureOf(timedOut)
                assertEquals(OrcaRpcFailureKind.TIMEOUT, kindOf(error))
                assertTrue(error is RuntimeCallError.Transport)
                assertTrue((error as RuntimeCallError.Transport).recoverable)
                assertTrue(error.message.contains("timed out"))
                assertTrue(delayedSeen.await(2, TimeUnit.SECONDS))
                assertTrue(client.isConnected)
                assertEquals(OrcaConnectionState.CONNECTED, client.currentState)

                // The late response arrives after the pending entry was removed: it must be
                // ignored as an unknown valid id, not treated as a protocol error.
                val connection = fake.connection!!
                assertTrue(
                    connection.sendOk(
                        delayedId.get()!!,
                        buildJsonObject { put("late", true) },
                    ),
                )
                delay(150)
                assertTrue(client.isConnected)

                val next = client.request("status.get")
                assertTrue("next request failed: $next", next is RuntimeResult.Success)
                assertEquals(
                    "rt-ok",
                    ((next as RuntimeResult.Success).value as JsonObject).string("runtimeId"),
                )
                assertTrue(client.isConnected)
                assertEquals(OrcaConnectionState.CONNECTED, client.currentState)
            }
        }

    @Test
    fun subscriptionStreamsSameIdEventsAndCloseSendsUnsubscribe() =
        runBlocking {
            withTimeout(10_000) {
                val unsubscribeLatch = CountDownLatch(1)
                val unsubscribeRequests = CopyOnWriteArrayList<JsonObject>()
                val fake = FakeOrcaServer(expectedToken = token)
                fake.respond = { connection, request ->
                    val id = request.string("id")!!
                    when (request.string("method")) {
                        "accounts.subscribe" -> {
                            connection.sendOk(
                                id,
                                buildJsonObject {
                                    put("type", "ready")
                                    put("subscriptionId", "sub-1")
                                    put("snapshot", buildJsonObject { put("accounts", buildJsonArray {}) })
                                },
                                streaming = true,
                            )
                            connection.sendOk(
                                id,
                                buildJsonObject {
                                    put("type", "snapshot")
                                    put("snapshot", buildJsonObject { put("accounts", buildJsonArray { add("a1") }) })
                                },
                                streaming = true,
                            )
                        }
                        "accounts.unsubscribe" -> {
                            unsubscribeRequests += request
                            unsubscribeLatch.countDown()
                            connection.sendOk(id, buildJsonObject { put("unsubscribed", true) })
                        }
                        "status.get" ->
                            connection.sendOk(id, buildJsonObject { put("runtimeId", "rt-1") })
                        else -> connection.sendError(id, "method_not_found", "no")
                    }
                }
                val endpoint = enqueueServer(fake)
                val client = newClient()
                connectOk(client, endpoint.url, timeoutMillis = 2000)

                val events = CopyOnWriteArrayList<JsonElement>()
                val gotTwo = CountDownLatch(2)
                val handle =
                    client.subscribe(
                        "accounts.subscribe",
                        JsonObject(emptyMap()),
                        { event ->
                            events += event
                            gotTwo.countDown()
                        },
                    )
                assertFalse(handle.isClosed)
                assertTrue(handle.id.isNotEmpty())
                assertEquals("accounts.subscribe", handle.method)
                assertEquals("accounts.unsubscribe", handle.unsubscribeMethod)
                assertTrue(gotTwo.await(2, TimeUnit.SECONDS))
                assertEquals(2, events.size)
                assertEquals("ready", (events[0] as JsonObject).string("type"))
                assertEquals("snapshot", (events[1] as JsonObject).string("type"))
                assertEquals("sub-1", handle.subscriptionId)

                val subscribeRequest = fake.receivedRequests.first { it.string("method") == "accounts.subscribe" }
                assertEquals(handle.id, subscribeRequest.string("id"))
                assertEquals("""{}""", subscribeRequest["params"].toString())

                handle.close()
                assertTrue(handle.isClosed)
                assertTrue(unsubscribeLatch.await(2, TimeUnit.SECONDS))
                assertEquals("accounts.unsubscribe", unsubscribeRequests[0].string("method"))
                assertEquals("sub-1", (unsubscribeRequests[0]["params"] as JsonObject).string("subscriptionId"))
                assertFalse("unsubscribe must use a fresh request id", unsubscribeRequests[0].string("id") == handle.id)

                handle.close()
                delay(100)
                assertEquals(1, unsubscribeRequests.size)
                assertTrue(client.isConnected)
                assertTrue(client.request("status.get") is RuntimeResult.Success)

                val requestIds = fake.receivedRequests.map { it.string("id")!! }
                assertEquals("all request ids unique", requestIds.toSet().size, requestIds.size)
            }
        }

    @Test
    fun subscriptionCloseBeforeReadyDefersUnsubscribeUntilHostNamesSubscriptionId() =
        runBlocking {
            withTimeout(10_000) {
                val subscribeSeen = CountDownLatch(1)
                val subscribeId = AtomicReference<String?>()
                val unsubscribeSeen = CountDownLatch(1)
                val unsubscribeParams = AtomicReference<JsonObject?>()
                val fake = FakeOrcaServer(expectedToken = token)
                fake.respond = { connection, request ->
                    val id = request.string("id")!!
                    when (request.string("method")) {
                        "accounts.subscribe" -> {
                            subscribeId.set(id)
                            subscribeSeen.countDown()
                        }
                        "accounts.unsubscribe" -> {
                            unsubscribeParams.set(request["params"] as JsonObject)
                            unsubscribeSeen.countDown()
                            connection.sendOk(id, buildJsonObject { put("unsubscribed", true) })
                        }
                        else -> connection.sendOk(id, buildJsonObject { put("runtimeId", "rt-1") })
                    }
                }
                val endpoint = enqueueServer(fake)
                val client = newClient()
                connectOk(client, endpoint.url, timeoutMillis = 2000)

                val events = CopyOnWriteArrayList<JsonElement>()
                val handle =
                    client.subscribe("accounts.subscribe", JsonObject(emptyMap()), { events += it })
                assertTrue(subscribeSeen.await(2, TimeUnit.SECONDS))
                handle.close()
                assertTrue(handle.isClosed)
                delay(100)
                assertTrue("no unsubscribe before ready id is known", unsubscribeParams.get() == null)

                assertTrue(
                    fake.connection!!.sendOk(
                        subscribeId.get()!!,
                        buildJsonObject {
                            put("type", "ready")
                            put("subscriptionId", "sub-late")
                            put("snapshot", buildJsonObject {})
                        },
                        streaming = true,
                    ),
                )
                assertTrue(unsubscribeSeen.await(2, TimeUnit.SECONDS))
                assertEquals("sub-late", unsubscribeParams.get()!!.string("subscriptionId"))
                assertTrue("cancelled stream must not deliver ready", events.isEmpty())
                assertEquals("sub-late", handle.subscriptionId)
                assertNull(handle.error)
                assertTrue(client.isConnected)
                assertTrue(client.request("status.get") is RuntimeResult.Success)
            }
        }

    @Test
    fun subscriptionMappingsExplicitUnsubscribeAndEndEvent() =
        runBlocking {
            withTimeout(10_000) {
                val explicitUnsubscribe = AtomicReference<JsonObject?>()
                val explicitSeen = CountDownLatch(1)
                val tabsUnsubscribe = AtomicReference<JsonObject?>()
                val tabsSeen = CountDownLatch(1)
                val fake = FakeOrcaServer(expectedToken = token)
                fake.respond = { connection, request ->
                    val id = request.string("id")!!
                    when (request.string("method")) {
                        "agentSession.subscribeStatus" -> connection.sendOk(
                            id,
                            buildJsonObject {
                                put("type", "snapshot")
                                put("sessions", buildJsonArray {})
                            },
                            streaming = true,
                        )
                        "agentSession.unsubscribe" -> {
                            explicitUnsubscribe.set(request)
                            explicitSeen.countDown()
                            connection.sendOk(id, buildJsonObject { put("unsubscribed", true) })
                        }
                        "session.tabs.subscribe" -> {
                            val worktree = (request["params"] as JsonObject).string("worktree")
                            connection.sendOk(
                                id,
                                buildJsonObject {
                                    put("type", "snapshot")
                                    put("worktree", worktree ?: "")
                                },
                                streaming = true,
                            )
                            if (worktree == "/repo") {
                                connection.sendOk(id, buildJsonObject { put("type", "end") }, streaming = true)
                            }
                        }
                        "session.tabs.unsubscribe" -> {
                            tabsUnsubscribe.set(request)
                            tabsSeen.countDown()
                            connection.sendOk(id, buildJsonObject { put("unsubscribed", true) })
                        }
                        else -> connection.sendOk(id, buildJsonObject { put("runtimeId", "rt-1") })
                    }
                }
                val endpoint = enqueueServer(fake)
                val client = newClient()
                connectOk(client, endpoint.url, timeoutMillis = 2000)

                // Explicit unsubscribe method wins for methods without a built-in mapping.
                val statusEvents = CopyOnWriteArrayList<JsonElement>()
                val statusReady = CountDownLatch(1)
                val statusHandle =
                    client.subscribe(
                        "agentSession.subscribeStatus",
                        JsonObject(emptyMap()),
                        { event ->
                            statusEvents += event
                            statusReady.countDown()
                        },
                        unsubscribeMethod = "agentSession.unsubscribe",
                    )
                assertEquals("agentSession.unsubscribe", statusHandle.unsubscribeMethod)
                assertTrue(statusReady.await(2, TimeUnit.SECONDS))
                assertEquals(1, statusEvents.size)
                statusHandle.close()
                assertTrue(explicitSeen.await(2, TimeUnit.SECONDS))
                assertEquals("agentSession.unsubscribe", explicitUnsubscribe.get()!!.string("method"))
                assertEquals(
                    statusHandle.id,
                    (explicitUnsubscribe.get()!!["params"] as JsonObject).string("subscriptionId"),
                )

                // A host `end` event closes the handle and must not trigger an unsubscribe.
                val tabEvents = CopyOnWriteArrayList<JsonElement>()
                val tabEnded = CountDownLatch(1)
                val endedHandle =
                    client.subscribe(
                        "session.tabs.subscribe",
                        buildJsonObject { put("worktree", "/repo") },
                        { event ->
                            tabEvents += event
                            if ((event as? JsonObject)?.string("type") == "end") tabEnded.countDown()
                        },
                    )
                assertTrue(tabEnded.await(2, TimeUnit.SECONDS))
                assertTrue(endedHandle.isClosed)
                assertNull(endedHandle.error)
                assertEquals("session.tabs.unsubscribe", endedHandle.unsubscribeMethod)
                assertEquals(2, tabEvents.size)
                assertEquals("snapshot", (tabEvents[0] as JsonObject).string("type"))
                assertEquals("end", (tabEvents[1] as JsonObject).string("type"))
                delay(100)
                assertNull("server-ended stream needs no unsubscribe", tabsUnsubscribe.get())

                // Closing an open tabs stream sends the mapped unsubscribe with the original params.
                val openEvents = CopyOnWriteArrayList<JsonElement>()
                val openReady = CountDownLatch(1)
                val openHandle =
                    client.subscribe(
                        "session.tabs.subscribe",
                        buildJsonObject { put("worktree", "/other") },
                        { event ->
                            openEvents += event
                            openReady.countDown()
                        },
                    )
                assertTrue(openReady.await(2, TimeUnit.SECONDS))
                openHandle.close()
                assertTrue(tabsSeen.await(2, TimeUnit.SECONDS))
                assertEquals("session.tabs.unsubscribe", tabsUnsubscribe.get()!!.string("method"))
                val params = tabsUnsubscribe.get()!!["params"] as JsonObject
                assertEquals("/other", params.string("worktree"))
                assertEquals(openHandle.id, params.string("subscriptionId"))
                assertEquals(1, openEvents.size)
            }
        }

    @Test
    fun unknownValidIdsIgnoredAndProtocolErrorsCloseConnection() =
        runBlocking {
            withTimeout(10_000) {
                // Unknown valid ids (late responses / unsubscribe replies) are ignored safely.
                val fake = FakeOrcaServer(expectedToken = token)
                fake.respond = { connection, request ->
                    val id = request.string("id")!!
                    connection.sendOk("unknown-success-id", buildJsonObject { put("x", 1) })
                    connection.sendError("unknown-error-id", "internal_error", "ignored")
                    connection.sendRawEncrypted("""{"_keepalive":true}""")
                    connection.sendOk(id, buildJsonObject { put("runtimeId", "rt-unknown-ok") })
                }
                val endpoint = enqueueServer(fake)
                val client = newClient()
                connectOk(client, endpoint.url, timeoutMillis = 2000)
                val result = client.request("status.get")
                assertTrue("expected success, got $result", result is RuntimeResult.Success)
                assertEquals(
                    "rt-unknown-ok",
                    ((result as RuntimeResult.Success).value as JsonObject).string("runtimeId"),
                )
                assertTrue(client.isConnected)
                assertEquals(OrcaConnectionState.CONNECTED, client.currentState)

                // Illegal envelope shape after auth closes the connection with a protocol error.
                val fakeBadEnvelope = FakeOrcaServer(expectedToken = token)
                fakeBadEnvelope.respond = { connection, _ ->
                    connection.sendRawEncrypted("""{"foo":"bar"}""")
                }
                val endpointBadEnvelope = enqueueServer(fakeBadEnvelope)
                val clientBadEnvelope = newClient()
                connectOk(clientBadEnvelope, endpointBadEnvelope.url, timeoutMillis = 2000)
                val envelopeError = failureOf(clientBadEnvelope.request("status.get"))
                assertEquals(OrcaRpcFailureKind.PROTOCOL, kindOf(envelopeError))
                assertTrue(envelopeError is RuntimeCallError.Transport)
                assertFalse((envelopeError as RuntimeCallError.Transport).recoverable)
                assertFalse(clientBadEnvelope.isConnected)
                assertEquals(OrcaConnectionState.FAILED, clientBadEnvelope.currentState)
                assertEquals(
                    OrcaRpcFailureKind.DISCONNECTED,
                    kindOf(failureOf(clientBadEnvelope.request("status.get"))),
                )
                assertFalse(envelopeError.message.contains(token))

                // Undecryptable frame after auth is a protocol error, not a crash.
                val fakeBadFrame = FakeOrcaServer(expectedToken = token)
                fakeBadFrame.respond = { connection, _ ->
                    connection.sendRawText("AAAA")
                }
                val endpointBadFrame = enqueueServer(fakeBadFrame)
                val clientBadFrame = newClient()
                connectOk(clientBadFrame, endpointBadFrame.url, timeoutMillis = 2000)
                val frameError = failureOf(clientBadFrame.request("status.get"))
                assertEquals(OrcaRpcFailureKind.PROTOCOL, kindOf(frameError))
                assertFalse(clientBadFrame.isConnected)

                // Error envelope on a subscription stream closes only that handle and delivers an error frame.
                val fakeStreamError = FakeOrcaServer(expectedToken = token)
                fakeStreamError.respond = { connection, request ->
                    val id = request.string("id")!!
                    when (request.string("method")) {
                        "accounts.subscribe" -> connection.sendError(
                            id,
                            "internal_error",
                            "stream failed $token",
                            buildJsonObject { put("detail", "x") },
                        )
                        else -> connection.sendOk(id, buildJsonObject { put("runtimeId", "rt-stream-err") })
                    }
                }
                val endpointStreamError = enqueueServer(fakeStreamError)
                val clientStreamError = newClient()
                connectOk(clientStreamError, endpointStreamError.url, timeoutMillis = 2000)
                val streamEvents = CopyOnWriteArrayList<JsonElement>()
                val streamClosed = CountDownLatch(1)
                val streamHandle =
                    clientStreamError.subscribe(
                        "accounts.subscribe",
                        JsonObject(emptyMap()),
                        { event ->
                            streamEvents += event
                            streamClosed.countDown()
                        },
                    )
                assertTrue(streamClosed.await(2, TimeUnit.SECONDS))
                assertTrue(streamHandle.isClosed)
                val streamError = streamHandle.error!!
                assertEquals(OrcaRpcFailureKind.SERVER_ERROR, kindOf(streamError))
                assertFalse(streamError.message.contains(token))
                assertEquals(1, streamEvents.size)
                val errorFrame = streamEvents[0] as JsonObject
                assertEquals("error", errorFrame.string("type"))
                assertFalse(errorFrame.toString().contains(token))
                assertTrue(clientStreamError.isConnected)
                assertTrue(clientStreamError.request("status.get") is RuntimeResult.Success)

                // An unauthorized refusal even under an unknown id closes the socket and fails pending calls.
                val fakeUnknownUnauthorized = FakeOrcaServer(expectedToken = token)
                fakeUnknownUnauthorized.respond = { connection, _ ->
                    connection.sendError("some-other-id", "unauthorized", "credential revoked")
                }
                val endpointUnknownUnauthorized = enqueueServer(fakeUnknownUnauthorized)
                val clientUnknownUnauthorized = newClient()
                connectOk(clientUnknownUnauthorized, endpointUnknownUnauthorized.url, timeoutMillis = 2000)
                val revoked = failureOf(clientUnknownUnauthorized.request("status.get"))
                assertEquals(OrcaRpcFailureKind.UNAUTHORIZED, kindOf(revoked))
                assertFalse(clientUnknownUnauthorized.isConnected)
                assertEquals(OrcaConnectionState.FAILED, clientUnknownUnauthorized.currentState)
            }
        }

    @Test
    fun handshakeFailuresMapToDistinctSafeErrors() =
        runBlocking {
            withTimeout(15_000) {
                suspend fun expectFailure(
                    fake: FakeOrcaServer,
                    pairingValue: OrcaPairingCode = pairing(),
                    timeoutMillis: Long = 2000,
                ): Pair<RuntimeCallError, OrcaRpcClient> {
                    val endpoint = enqueueServer(fake)
                    val client = newClient()
                    val result = client.connect(pairingValue, endpointOverride = endpoint.url, requestTimeoutMillis = timeoutMillis)
                    val error = failureOf(result)
                    assertFalse(error.message.contains(token))
                    assertFalse(error.message.contains("tok-secret"))
                    return error to client
                }

                val hostMismatch =
                    expectFailure(
                        FakeOrcaServer(expectedToken = token).apply { handshakeMode = FakeOrcaServer.HandshakeMode.HOST_KEY_MISMATCH },
                    )
                assertEquals(OrcaRpcFailureKind.PROTOCOL, kindOf(hostMismatch.first))
                assertTrue(hostMismatch.first.message.contains("pinned host key"))
                assertEquals(OrcaConnectionState.FAILED, hostMismatch.second.currentState)

                val invalidReady =
                    expectFailure(
                        FakeOrcaServer(expectedToken = token).apply { handshakeMode = FakeOrcaServer.HandshakeMode.INVALID_READY_JSON },
                    )
                assertEquals(OrcaRpcFailureKind.PROTOCOL, kindOf(invalidReady.first))

                val wrongNonce =
                    expectFailure(
                        FakeOrcaServer(expectedToken = token).apply { handshakeMode = FakeOrcaServer.HandshakeMode.WRONG_NONCE_ECHO },
                    )
                assertEquals(OrcaRpcFailureKind.PROTOCOL, kindOf(wrongNonce.first))

                val timeout =
                    expectFailure(
                        FakeOrcaServer(expectedToken = token).apply { handshakeMode = FakeOrcaServer.HandshakeMode.NO_READY },
                        timeoutMillis = 200,
                    )
                assertEquals(OrcaRpcFailureKind.TIMEOUT, kindOf(timeout.first))
                assertEquals(OrcaConnectionState.FAILED, timeout.second.currentState)

                val closeOnOpen =
                    expectFailure(
                        FakeOrcaServer(expectedToken = token).apply { handshakeMode = FakeOrcaServer.HandshakeMode.CLOSE_4001_ON_OPEN },
                    )
                assertEquals(OrcaRpcFailureKind.UNAUTHORIZED, kindOf(closeOnOpen.first))
                assertTrue(closeOnOpen.first is RuntimeCallError.AuthenticationRequired)

                val authRejected =
                    expectFailure(
                        FakeOrcaServer(expectedToken = token).apply { authMode = FakeOrcaServer.AuthMode.REJECT_WITH_E2EE_ERROR },
                    )
                assertEquals(OrcaRpcFailureKind.UNAUTHORIZED, kindOf(authRejected.first))
                assertTrue(authRejected.first is RuntimeCallError.AuthenticationRequired)
                assertEquals(OrcaConnectionState.FAILED, authRejected.second.currentState)

                val wrongToken = "wrong-token-value"
                val badToken =
                    expectFailure(
                        FakeOrcaServer(expectedToken = token),
                        pairingValue = pairing(wrongToken),
                    )
                assertEquals(OrcaRpcFailureKind.UNAUTHORIZED, kindOf(badToken.first))
                assertFalse(badToken.first.message.contains(wrongToken))
                assertEquals(OrcaConnectionState.FAILED, badToken.second.currentState)

                val garbageAuth =
                    expectFailure(
                        FakeOrcaServer(expectedToken = token).apply { authMode = FakeOrcaServer.AuthMode.SEND_GARBAGE },
                    )
                assertEquals(OrcaRpcFailureKind.PROTOCOL, kindOf(garbageAuth.first))
                assertTrue(garbageAuth.first.message.contains("authentication"))

                val malformedAck =
                    expectFailure(
                        FakeOrcaServer(expectedToken = token).apply { authMode = FakeOrcaServer.AuthMode.MALFORMED_ACK },
                    )
                assertEquals(OrcaRpcFailureKind.PROTOCOL, kindOf(malformedAck.first))

                val closeDuringAuth =
                    expectFailure(
                        FakeOrcaServer(expectedToken = token).apply { authMode = FakeOrcaServer.AuthMode.CLOSE_4001_AFTER_READY },
                    )
                assertEquals(OrcaRpcFailureKind.UNAUTHORIZED, kindOf(closeDuringAuth.first))
            }
        }

    @Test
    fun closeFailsPendingRequestsAndSubscriptionsThenReconnectSucceeds() =
        runBlocking {
            withTimeout(10_000) {
                val subscribeReady = CountDownLatch(1)
                val pendingSeen = CountDownLatch(1)
                val fake1 = FakeOrcaServer(expectedToken = token)
                fake1.respond = { connection, request ->
                    val id = request.string("id")!!
                    when (request.string("method")) {
                        "accounts.subscribe" -> {
                            connection.sendOk(
                                id,
                                buildJsonObject {
                                    put("type", "ready")
                                    put("subscriptionId", "sub-1")
                                    put("snapshot", buildJsonObject {})
                                },
                                streaming = true,
                            )
                            subscribeReady.countDown()
                        }
                        "worktree.ps" -> {
                            pendingSeen.countDown()
                            // Deliberately never responds.
                        }
                        else -> connection.sendError(id, "method_not_found", "no")
                    }
                }
                val mock = newMockServer()
                val endpoint = enqueueUpgrade(mock, fake1)
                val fake2 = FakeOrcaServer(expectedToken = token)
                fake2.respond = { connection, request ->
                    connection.sendOk(
                        request.string("id")!!,
                        buildJsonObject { put("runtimeId", "rt-2") },
                    )
                }
                mock.enqueue(MockResponse().withWebSocketUpgrade(fake2))

                val client = newClient()
                connectOk(client, endpoint.url, timeoutMillis = 2000)
                val subscriptionEvents = CopyOnWriteArrayList<JsonElement>()
                val readyEvent = CountDownLatch(1)
                val handle =
                    client.subscribe(
                        "accounts.subscribe",
                        JsonObject(emptyMap()),
                        { event ->
                            subscriptionEvents += event
                            readyEvent.countDown()
                        },
                    )
                assertTrue(readyEvent.await(2, TimeUnit.SECONDS))
                assertEquals("sub-1", handle.subscriptionId)
                assertFalse(handle.isClosed)

                val pending = async(Dispatchers.IO) { client.request("worktree.ps", timeoutMillis = 5000) }
                assertTrue(pendingSeen.await(2, TimeUnit.SECONDS))

                client.close()
                assertEquals(OrcaConnectionState.CLOSED, client.currentState)
                assertFalse(client.isConnected)
                assertNull(client.connectionInfo)
                val pendingError = failureOf(pending.await())
                assertEquals(OrcaRpcFailureKind.DISCONNECTED, kindOf(pendingError))
                assertTrue(handle.isClosed)
                assertNotNull(handle.error)
                assertEquals(OrcaRpcFailureKind.DISCONNECTED, kindOf(handle.error!!))
                assertEquals(2, subscriptionEvents.size)
                assertEquals("ready", (subscriptionEvents[0] as JsonObject).string("type"))
                assertEquals("error", (subscriptionEvents[1] as JsonObject).string("type"))
                assertFalse(subscriptionEvents[1].toString().contains(token))

                client.close()

                val info2 = connectOk(client, endpoint.url, timeoutMillis = 2000)
                assertEquals(endpoint.url, info2.endpoint)
                assertEquals(OrcaConnectionState.CONNECTED, client.currentState)
                assertTrue(client.isConnected)
                val reconnected = client.request("status.get")
                assertTrue("reconnected request failed: $reconnected", reconnected is RuntimeResult.Success)
                assertEquals(
                    "rt-2",
                    ((reconnected as RuntimeResult.Success).value as JsonObject).string("runtimeId"),
                )
                assertEquals("status.get", fake2.receivedMethods.single())

                val allIds = (fake1.receivedRequests + fake2.receivedRequests).map { it.string("id")!! }
                assertEquals("request ids unique across reconnects", allIds.toSet().size, allIds.size)
            }
        }

    @Test
    fun authFrameCarriesConfiguredClientCapabilities() =
        runBlocking {
            withTimeout(10_000) {
                val caps = OrcaClientCapabilities.PRODUCT
                val fake = FakeOrcaServer(expectedToken = token)
                fake.respond = { connection, request ->
                    connection.sendOk(
                        request.string("id")!!,
                        buildJsonObject { put("runtimeId", "rt-caps") },
                    )
                }
                val endpoint = enqueueServer(fake)
                val client =
                    OrcaRpcClient(
                        crypto = TestOrcaCrypto(),
                        okHttpClient =
                            OkHttpClient.Builder()
                                .connectTimeout(1, TimeUnit.SECONDS)
                                .readTimeout(0, TimeUnit.MILLISECONDS)
                                .build(),
                        authClientCapabilities = caps,
                    ).also { clients += it }
                connectOk(client, endpoint.url, timeoutMillis = 2000)
                val auth = fake.authJson.get()!!
                assertEquals(setOf("type", "v", "transcriptHashB64", "deviceToken", "clientCapabilities"), auth.keys)
                assertEquals(caps, fake.authClientCapabilities.get())
                assertEquals("""["agent-session.structured.v1","agent-session.structured.registered-agents.v1","agent-session.turn-item.v1","agent-session.subscribe-installs-host.v1","agent-session.question-answers.v1","agent-session.accepted-send.v1","agent-session.pending-send-result.v1"]""", auth["clientCapabilities"].toString())
                val status = client.request("status.get")
                assertTrue(status is RuntimeResult.Success)
                client.close()
            }
        }

    @Test
    fun aesGcmNegotiatesWithFakeServerWhenOffered() =
        runBlocking {
            withTimeout(10_000) {
                val fake = FakeOrcaServer(expectedToken = token).apply { cipherSelection = "aes-256-gcm" }
                fake.respond = { connection, request ->
                    val id = request.string("id")!!
                    connection.sendOk(
                        id,
                        buildJsonObject {
                            put("runtimeId", "rt-aes")
                            put("binaryProbe", "ok")
                        },
                    )
                }
                val endpoint = enqueueServer(fake)
                val client =
                    OrcaRpcClient(
                        crypto = TestOrcaCrypto(),
                        okHttpClient =
                            OkHttpClient.Builder()
                                .connectTimeout(1, TimeUnit.SECONDS)
                                .readTimeout(0, TimeUnit.MILLISECONDS)
                                .build(),
                        offeredCiphers = listOf("aes-256-gcm", "xsalsa20-poly1305"),
                    ).also { clients += it }
                val info = connectOk(client, endpoint.url, timeoutMillis = 2000)
                assertEquals("aes-256-gcm", info.cipher)
                val hello = Json.parseToJsonElement(fake.helloText.get()!!) as JsonObject
                val caps = hello["capabilities"] as JsonObject
                assertEquals("""["aes-256-gcm","xsalsa20-poly1305"]""", caps["ciphers"].toString())
                val status = client.request("status.get")
                assertTrue("status failed: $status", status is RuntimeResult.Success)
                assertEquals(
                    "rt-aes",
                    ((status as RuntimeResult.Success).value as JsonObject).string("runtimeId"),
                )

                // Binary payloads also work under AES-GCM framing (shared counter sequence).
                val received = CopyOnWriteArrayList<ByteArray>()
                val binaryLatch = CountDownLatch(1)
                client.addBinaryFrameListener { bytes ->
                    received += bytes
                    binaryLatch.countDown()
                }
                assertTrue(fake.connection!!.sendBinary(byteArrayOf(4, 5, 6)))
                assertTrue(binaryLatch.await(2, TimeUnit.SECONDS))
                assertEquals(listOf("4,5,6"), received.map { it.joinToString(",") })
                val sent = client.sendBinary(byteArrayOf(7, 8))
                assertTrue(sent is RuntimeResult.Success)
                val deadline = System.currentTimeMillis() + 2000
                while (fake.receivedBinaryFrames.isEmpty() && System.currentTimeMillis() < deadline) {
                    Thread.sleep(10)
                }
                assertEquals(listOf("7,8"), fake.receivedBinaryFrames.map { it.joinToString(",") })
                client.close()
            }
        }

    @Test
    fun invalidEndpointOverrideAndArgumentsFailLocally() =
        runBlocking {
            withTimeout(5_000) {
                val client = newClient()
                val pairingValue = pairing()
                val badEndpoint =
                    failureOf(
                        client.connect(
                            pairingValue,
                            endpointOverride = "http://127.0.0.1:8080",
                            requestTimeoutMillis = 1000,
                        ),
                    )
                assertTrue(badEndpoint is RuntimeCallError.InvalidRequest)
                assertEquals(OrcaRpcFailureKind.INVALID_REQUEST, kindOf(badEndpoint))
                assertEquals(OrcaConnectionState.DISCONNECTED, client.currentState)

                val zeroTimeout =
                    failureOf(
                        client.connect(
                            pairingValue,
                            endpointOverride = "ws://127.0.0.1:8080",
                            requestTimeoutMillis = 0,
                        ),
                    )
                assertTrue(zeroTimeout is RuntimeCallError.InvalidRequest)
                assertEquals(OrcaConnectionState.DISCONNECTED, client.currentState)

                val invalidMethod = failureOf(client.request("bad method"))
                assertTrue(invalidMethod is RuntimeCallError.InvalidRequest)
                val zeroRequestTimeout = failureOf(client.request("status.get", timeoutMillis = 0))
                assertTrue(zeroRequestTimeout is RuntimeCallError.InvalidRequest)
            }
        }
}
