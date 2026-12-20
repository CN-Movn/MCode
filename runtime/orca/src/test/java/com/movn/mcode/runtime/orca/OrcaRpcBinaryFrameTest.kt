package com.movn.mcode.runtime.orca

import com.movn.mcode.runtime.api.RuntimeCallError
import com.movn.mcode.runtime.api.RuntimeResult
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrcaRpcBinaryFrameTest {
    private val token = "tok-binary"
    private val desktopPublicKeyB64 =
        Base64.getEncoder().encodeToString(TestOrcaCrypto.keyPairFromSecret(ByteArray(32) { 1 }).publicKey())
    private val servers = ArrayList<MockWebServer>()
    private val clients = ArrayList<OrcaRpcClient>()

    @After
    fun tearDown() {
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
            crypto = TestOrcaCrypto(),
            okHttpClient =
                OkHttpClient
                    .Builder()
                    .connectTimeout(1, TimeUnit.SECONDS)
                    .readTimeout(0, TimeUnit.MILLISECONDS)
                    .build(),
        ).also { clients += it }

    @Test
    fun inboundAndOutboundBinaryFramesShareCounterWithText() =
        runBlocking {
            withTimeout(10_000) {
                val fake = FakeOrcaServer(expectedToken = token)
                val server = MockWebServer()
                servers += server
                server.start()
                server.enqueue(MockResponse().withWebSocketUpgrade(fake))
                fake.respond = { connection, request ->
                    val id = request.string("id")!!
                    when (request.string("method")) {
                        "status.get" ->
                            connection.sendOk(id, buildJsonObject { put("runtimeId", "rt-1") })
                        "accounts.list" ->
                            connection.sendOk(id, buildJsonObject { put("accounts", "x") })
                        else -> connection.sendError(id, "method_not_found", "no")
                    }
                }
                val endpoint = "ws://${server.hostName}:${server.port}/"
                val client = newClient()
                val connectResult = client.connect(pairing(), endpointOverride = endpoint, requestTimeoutMillis = 2000)
                assertTrue("connect failed: $connectResult", connectResult is RuntimeResult.Success)

                val received = CopyOnWriteArrayList<ByteArray>()
                val binaryLatch = CountDownLatch(2)
                val remove =
                    client.addBinaryFrameListener { bytes ->
                        received += bytes
                        binaryLatch.countDown()
                    }

                // Text response consumes inbound counter 0; binary binary frames then use 1 and 2.
                val status = client.request("status.get")
                assertTrue(status is RuntimeResult.Success)
                assertTrue(fake.connection!!.sendBinary(byteArrayOf(1, 2, 3, 4)))
                assertTrue(fake.connection!!.sendBinary(byteArrayOf(9, 8, 7)))
                assertTrue(binaryLatch.await(3, TimeUnit.SECONDS))
                assertEquals(listOf("1,2,3,4", "9,8,7"), received.map { it.joinToString(",") })

                // Next text response must use the next shared counter and still decode.
                val accounts = client.request("accounts.list")
                assertTrue("accounts.list failed: $accounts", accounts is RuntimeResult.Success)

                // Outbound binary payloads decrypt on the fake desktop with the shared counter.
                val sent1 = client.sendBinary(byteArrayOf(5, 6, 7))
                val sent2 = client.sendBinary(byteArrayOf(10, 11))
                assertTrue(sent1 is RuntimeResult.Success)
                assertTrue(sent2 is RuntimeResult.Success)
                val deadline = System.currentTimeMillis() + 2000
                while (fake.receivedBinaryFrames.size < 2 && System.currentTimeMillis() < deadline) {
                    Thread.sleep(10)
                }
                assertEquals(listOf("5,6,7", "10,11"), fake.receivedBinaryFrames.map { it.joinToString(",") })
                assertTrue(client.request("status.get") is RuntimeResult.Success)
                remove()
                client.close()
            }
        }

    @Test
    fun tamperedOrUnexpectedBinaryFrameClosesConnectionWithProtocolError() =
        runBlocking {
            withTimeout(10_000) {
                val fake = FakeOrcaServer(expectedToken = token)
                val server = MockWebServer()
                servers += server
                server.start()
                server.enqueue(MockResponse().withWebSocketUpgrade(fake))
                fake.respond = { connection, request ->
                    connection.sendOk(
                        request.string("id")!!,
                        buildJsonObject { put("runtimeId", "rt-1") },
                    )
                }
                val client = newClient()
                val connectResult =
                    client.connect(
                        pairing(),
                        endpointOverride = "ws://${server.hostName}:${server.port}/",
                        requestTimeoutMillis = 2000,
                    )
                assertTrue(connectResult is RuntimeResult.Success)
                val events = CopyOnWriteArrayList<ByteArray>()
                client.addBinaryFrameListener { events += it }

                // Raw bytes are not a valid sealed binary frame.
                assertTrue(fake.connection!!.sendRawBinary(byteArrayOf(1, 2, 3, 4)))
                val deadline = System.currentTimeMillis() + 2000
                while (client.isConnected && System.currentTimeMillis() < deadline) {
                    Thread.sleep(10)
                }
                assertFalse(client.isConnected)
                assertEquals(OrcaConnectionState.FAILED, client.currentState)
                val error = client.lastFailure
                assertTrue(error is RuntimeCallError.Transport)
                assertEquals(OrcaRpcFailureKind.PROTOCOL, OrcaRpcErrors.kindOf(error!!))
                assertTrue(events.isEmpty())

                // Send binary while disconnected fails cleanly.
                val send = client.sendBinary(byteArrayOf(1))
                assertTrue(send is RuntimeResult.Failure)
                assertEquals(
                    OrcaRpcFailureKind.DISCONNECTED,
                    OrcaRpcErrors.kindOf((send as RuntimeResult.Failure).error),
                )
                client.close()
            }
        }
}
