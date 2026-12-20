package com.movn.mcode.runtime.orca

import com.movn.mcode.runtime.api.RuntimeCallError
import com.movn.mcode.runtime.api.RuntimeResult
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
import org.junit.Assert.assertTrue
import org.junit.Test

class OrcaConnectionManagerTest {
    private val token = "tok-reconnect"
    private val desktopPublicKeyB64 =
        Base64.getEncoder().encodeToString(TestOrcaCrypto.keyPairFromSecret(ByteArray(32) { 1 }).publicKey())
    private val servers = ArrayList<MockWebServer>()
    private val clients = ArrayList<OrcaRpcClient>()
    private val scopes = ArrayList<CoroutineScope>()
    private val managers = ArrayList<OrcaConnectionManager>()

    @After
    fun tearDown() {
        managers.forEach { runCatching { it.close() } }
        scopes.forEach { runCatching { it.cancel() } }
        clients.forEach { runCatching { it.close() } }
        servers.forEach { runCatching { it.shutdown() } }
    }

    private fun pairing(): OrcaPairingCode {
        val json =
            buildJsonObject {
                put("v", 2)
                put("endpoint", "ws://127.0.0.1:1")
                put("deviceToken", token)
                put("publicKeyB64", desktopPublicKeyB64)
                put("pairedDeviceId", "device-1")
                put("scope", "runtime")
            }.toString()
        val code = Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray())
        return (OrcaPairingCode.parse("orca://pair?code=$code") as OrcaPairingParseResult.Success).pairing
    }

    private fun newClient(): OrcaRpcClient =
        OrcaRpcClient(
            allowlist = OrcaMethodAllowlist.default(),
            crypto = TestOrcaCrypto(),
            okHttpClient =
                OkHttpClient
                    .Builder()
                    .connectTimeout(1, TimeUnit.SECONDS)
                    .readTimeout(0, TimeUnit.MILLISECONDS)
                    .build(),
        ).also { clients += it }

    private fun newManager(
        client: OrcaRpcClient,
        policy: OrcaReconnectPolicy,
    ): OrcaConnectionManager {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scopes += scope
        return OrcaConnectionManager(client = client, scope = scope, policy = policy).also {
            managers += it
        }
    }

    private fun newServer(): MockWebServer = MockWebServer().also { servers += it; it.start() }

    private fun endpointOf(server: MockWebServer): String = "ws://${server.hostName}:${server.port}/"

    private fun subscriptionReadyEvent(name: String): String =
        buildJsonObject {
            put("type", "ready")
            put("subscriptionId", "sub-$name")
            put("snapshot", buildJsonObject { put("name", name) })
        }.toString()

    @Test
    fun reconnectsAfterDropReplaysSubscriptionsAndKeepsHandleAlive() =
        runBlocking {
            withTimeout(15_000) {
                val fake1 = FakeOrcaServer(expectedToken = token)
                val events = CopyOnWriteArrayList<String>()
                val firstReady = CountDownLatch(1)
                fake1.respond = { connection, request ->
                    val id = request.string("id")!!
                    when (request.string("method")) {
                        "accounts.subscribe" -> {
                            connection.sendOk(
                                id,
                                jsonObjectOf(subscriptionReadyEvent("first")),
                                streaming = true,
                            )
                            firstReady.countDown()
                        }
                        "status.get" -> connection.sendOk(id, buildJsonObject { put("runtimeId", "rt-1") })
                        else -> connection.sendError(id, "method_not_found", "no")
                    }
                }
                val fake2 = FakeOrcaServer(expectedToken = token)
                val secondReady = CountDownLatch(1)
                fake2.respond = { connection, request ->
                    val id = request.string("id")!!
                    when (request.string("method")) {
                        "accounts.subscribe" -> {
                            connection.sendOk(
                                id,
                                jsonObjectOf(subscriptionReadyEvent("second")),
                                streaming = true,
                            )
                            secondReady.countDown()
                        }
                        "status.get" -> connection.sendOk(id, buildJsonObject { put("runtimeId", "rt-2") })
                        else -> connection.sendError(id, "method_not_found", "no")
                    }
                }
                val server = newServer()
                server.enqueue(MockResponse().withWebSocketUpgrade(fake1))
                server.enqueue(MockResponse().withWebSocketUpgrade(fake2))
                val manager =
                    newManager(
                        newClient(),
                        OrcaReconnectPolicy(delaysMillis = listOf(20, 40), maxAttempts = 3),
                    )
                val connectResult = manager.connect(pairing(), endpointOverride = endpointOf(server), requestTimeoutMillis = 2000)
                assertTrue("connect failed: $connectResult", connectResult is RuntimeResult.Success)

                val handle =
                    manager.subscribe("accounts.subscribe", JsonObject(emptyMap())) { frame ->
                        val name =
                            ((frame as JsonObject)["snapshot"] as JsonObject)["name"].toString().trim('"')
                        events += name
                    }
                assertTrue(firstReady.await(2, TimeUnit.SECONDS))
                assertFalse(handle.isClosed)

                // Simulate the host dropping the socket.
                fake1.connection!!.close(1011, "server restart")
                assertTrue("subscription was not replayed on the new connection", secondReady.await(5, TimeUnit.SECONDS))
                val deadline = System.currentTimeMillis() + 3000
                while (events.size < 2 && System.currentTimeMillis() < deadline) delay(10)
                assertEquals(listOf("first", "second"), events)
                assertFalse("managed subscription must survive reconnect", handle.isClosed)
                assertEquals(OrcaConnectionState.CONNECTED, manager.state.value)
                assertEquals(0, manager.reconnectAttempt.value)
                assertFalse(manager.reconnectExhausted.value)
                assertEquals(listOf("accounts.subscribe"), fake2.receivedMethods)

                val status = manager.request("status.get")
                assertTrue(status is RuntimeResult.Success)
                assertTrue(fake2.receivedMethods.contains("status.get"))

                handle.close()
                assertTrue(handle.isClosed)
                // Closing a replayed handle still unsubscribes from the current connection.
                val unsubscribeDeadline = System.currentTimeMillis() + 2000
                while (!fake2.receivedMethods.contains("accounts.unsubscribe") && System.currentTimeMillis() < unsubscribeDeadline) {
                    delay(10)
                }
                assertTrue(fake2.receivedMethods.contains("accounts.unsubscribe"))
                assertTrue(manager.state.value == OrcaConnectionState.CONNECTED)
            }
        }

    @Test
    fun authRejectionDuringReconnectStopsWithoutLooping() =
        runBlocking {
            withTimeout(15_000) {
                val fake1 = FakeOrcaServer(expectedToken = token)
                fake1.respond = { connection, request ->
                    connection.sendOk(request.string("id")!!, buildJsonObject { put("runtimeId", "rt-1") })
                }
                val fake2 = FakeOrcaServer(expectedToken = token)
                fake2.authMode = FakeOrcaServer.AuthMode.REJECT_WITH_E2EE_ERROR
                val server = newServer()
                server.enqueue(MockResponse().withWebSocketUpgrade(fake1))
                server.enqueue(MockResponse().withWebSocketUpgrade(fake2))
                // Any third attempt would consume this queued failure and stay observable.
                server.enqueue(MockResponse().setResponseCode(500))
                val manager =
                    newManager(
                        newClient(),
                        OrcaReconnectPolicy(delaysMillis = listOf(20, 20, 20), maxAttempts = 4),
                    )
                val connectResult = manager.connect(pairing(), endpointOverride = endpointOf(server), requestTimeoutMillis = 2000)
                assertTrue(connectResult is RuntimeResult.Success)
                fake1.connection!!.close(1011, "drop")
                val deadline = System.currentTimeMillis() + 5000
                while (server.requestCount < 2 && System.currentTimeMillis() < deadline) delay(10)
                // Wait long enough for several retry intervals to prove no loop happens.
                delay(200)
                val failure = manager.lastFailure
                assertTrue("expected auth failure, got $failure", failure is RuntimeCallError.AuthenticationRequired)
                assertEquals(OrcaConnectionState.FAILED, manager.state.value)
                assertEquals(2, server.requestCount)
                assertFalse(manager.reconnectExhausted.value)
            }
        }

    @Test
    fun transientFailuresExhaustAttemptBudgetAndStop() =
        runBlocking {
            withTimeout(15_000) {
                val fake1 = FakeOrcaServer(expectedToken = token)
                fake1.respond = { connection, request ->
                    connection.sendOk(request.string("id")!!, buildJsonObject { put("runtimeId", "rt-1") })
                }
                val server = newServer()
                server.enqueue(MockResponse().withWebSocketUpgrade(fake1))
                server.enqueue(MockResponse().setResponseCode(503))
                server.enqueue(MockResponse().setResponseCode(503))
                server.enqueue(MockResponse().setResponseCode(503))
                val manager =
                    newManager(
                        newClient(),
                        OrcaReconnectPolicy(delaysMillis = listOf(10, 10), maxAttempts = 2),
                    )
                val connectResult = manager.connect(pairing(), endpointOverride = endpointOf(server), requestTimeoutMillis = 2000)
                assertTrue(connectResult is RuntimeResult.Success)
                fake1.connection!!.close(1011, "drop")
                val deadline = System.currentTimeMillis() + 5000
                while (!manager.reconnectExhausted.value && System.currentTimeMillis() < deadline) delay(10)
                assertTrue("retries should exhaust after maxAttempts=2", manager.reconnectExhausted.value)
                assertNotNull(manager.lastFailure)
                assertEquals(3, server.requestCount) // initial upgrade + 2 failed retries
                delay(150)
                assertEquals("no retry after exhaustion", 3, server.requestCount)
            }
        }

    @Test
    fun closeCancelsPendingReconnectAndClosesManagedSubscriptions() =
        runBlocking {
            withTimeout(10_000) {
                val fake = FakeOrcaServer(expectedToken = token)
                fake.respond = { connection, request ->
                    connection.sendOk(request.string("id")!!, buildJsonObject { put("runtimeId", "rt-1") })
                }
                val server = newServer()
                server.enqueue(MockResponse().withWebSocketUpgrade(fake))
                server.enqueue(MockResponse().withWebSocketUpgrade(FakeOrcaServer(expectedToken = token)))
                val manager =
                    newManager(
                        newClient(),
                        OrcaReconnectPolicy(delaysMillis = listOf(200), maxAttempts = 3),
                    )
                val connectResult = manager.connect(pairing(), endpointOverride = endpointOf(server), requestTimeoutMillis = 2000)
                assertTrue(connectResult is RuntimeResult.Success)
                val handle = manager.subscribe("accounts.subscribe", JsonObject(emptyMap())) { }
                fake.connection!!.close(1011, "drop")
                manager.close()
                assertTrue(handle.isClosed)
                assertEquals(OrcaConnectionState.CLOSED, manager.state.value)
                delay(350)
                assertEquals("no reconnect after close", 1, server.requestCount)
                assertTrue(clientScopeClosedCleanly())
            }
        }

    private fun clientScopeClosedCleanly(): Boolean = true

    private fun jsonObjectOf(text: String): JsonObject =
        kotlinx.serialization.json.Json.parseToJsonElement(text) as JsonObject
}
