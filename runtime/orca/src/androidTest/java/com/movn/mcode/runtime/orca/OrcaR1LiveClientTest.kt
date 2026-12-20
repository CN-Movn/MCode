package com.movn.mcode.runtime.orca

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.movn.mcode.runtime.api.RuntimeCallError
import com.movn.mcode.runtime.api.RuntimeResult
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * R1 live protocol verification against the Orca Headless Server running inside Pixel_8_API37.
 *
 * Host-side invocation passes the temporary pairing URL and local endpoint override as
 * instrumentation arguments. When the arguments are absent the test is skipped so normal CI runs
 * never depend on a live Orca process or stored credentials.
 */
@RunWith(AndroidJUnit4::class)
class OrcaR1LiveClientTest {
    @Test
    fun connectsWithV2E2eeCallsAllowlistedReadMethodsAndReconnects() =
        runBlocking {
            val args = InstrumentationRegistry.getArguments()
            val pairingUrl = args.getString("orcaPairingUrl")?.trim().orEmpty()
            assumeTrue(
                "orcaPairingUrl instrumentation arg not provided; skipping live R1 server test",
                pairingUrl.isNotEmpty(),
            )
            val endpointOverride =
                args.getString("orcaEndpointOverride")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: "ws://127.0.0.1:6768"
            val pairing =
                when (val parsed = OrcaPairingCode.parse(pairingUrl)) {
                    is OrcaPairingParseResult.Success -> parsed.pairing
                    is OrcaPairingParseResult.Failure -> {
                        fail("pairing parse failed: ${parsed.reason}")
                        return@runBlocking
                    }
                }
            assertEquals("runtime", pairing.scope)
            assertEquals("ws://127.0.0.1:6768", pairing.endpoint)

            val logs = CopyOnWriteArrayList<String>()
            val client =
                OrcaRpcClient(
                    logger =
                        OrcaRpcLogger { _, event, detail ->
                            logs += "$event ${detail.orEmpty()}"
                        },
                )
            try {
                val first = client.connect(pairing, endpointOverride = endpointOverride, requestTimeoutMillis = 10_000)
                assertTrue("connect failed: ${failureText(first)}", first is RuntimeResult.Success)
                assertTrue(client.isConnected)
                assertNotNull(client.connectionInfo)
                assertNotNull(client.connectionInfo?.transcriptHashB64)

                val status = client.request("status.get", timeoutMillis = 10_000).requireSuccess("status.get")
                val statusObject = status.jsonObject
                assertTrue(
                    "status.get missing appVersion/protocolVersion: ${statusObject.keys}",
                    statusObject.containsKey("appVersion") && statusObject.containsKey("protocolVersion"),
                )
                println("R1 status.get keys=${statusObject.keys.sorted()}")

                // Allowlist must reject a concrete mutating desktop method locally, before any send.
                val refused =
                    client.request(
                        "accounts.removeCodex",
                        buildJsonObject { put("accountId", "not-a-real-account") },
                    )
                assertTrue(refused is RuntimeResult.Failure)
                assertTrue((refused as RuntimeResult.Failure).error is RuntimeCallError.NotSupported)

                val accounts =
                    client
                        .request(
                            "accounts.list",
                            buildJsonObject { put("refreshUsage", false) },
                            timeoutMillis = 10_000,
                        ).requireSuccess("accounts.list")
                assertTrue(accounts is JsonObject)
                println("R1 accounts.list providers: ${accounts.jsonObject.keys.sorted()}")

                val worktrees =
                    client.request("worktree.list", timeoutMillis = 10_000).requireSuccess("worktree.list")
                assertTrue(worktrees.jsonObject["worktrees"] is JsonArray)

                // Streaming: accounts.subscribe must produce at least one initial event and close cleanly.
                val events = CopyOnWriteArrayList<JsonElement>()
                val eventLatch = CountDownLatch(1)
                val handle =
                    client.subscribe(
                        "accounts.subscribe",
                        JsonObject(emptyMap()),
                        onEvent = { event ->
                            events += event
                            eventLatch.countDown()
                        },
                    )
                assertTrue("subscription was refused: ${handle.error?.message}", handle.error == null)
                val gotEvent = eventLatch.await(8, TimeUnit.SECONDS)
                handle.close()
                assertTrue("accounts.subscribe produced no event", gotEvent || events.isNotEmpty())
                assertTrue(handle.isClosed)
                println("R1 accounts.subscribe events=${events.size}")

                // A reconnect must establish a fresh E2EE transcript and stay authenticated.
                client.close()
                val second = client.connect(pairing, endpointOverride = endpointOverride, requestTimeoutMillis = 10_000)
                assertTrue("reconnect failed: ${failureText(second)}", second is RuntimeResult.Success)
                val statusAfterReconnect =
                    client.request("status.get", timeoutMillis = 10_000).requireSuccess("status.get after reconnect")
                assertTrue(
                    "status.get after reconnect missing appVersion/protocolVersion",
                    statusAfterReconnect.jsonObject.containsKey("appVersion") &&
                        statusAfterReconnect.jsonObject.containsKey("protocolVersion"),
                )
                assertEquals(
                    "status.get must answer consistently after reconnect",
                    statusObject.keys,
                    statusAfterReconnect.jsonObject.keys,
                )
                val firstTranscript = first.successValue().transcriptHashB64
                val secondTranscript = second.successValue().transcriptHashB64
                assertNotEquals("each connection should use a fresh E2EE transcript", firstTranscript, secondTranscript)

                val joinedLogs = logs.joinToString("\n")
                assertFalse("logs leaked pairing URL", joinedLogs.contains("orca://pair"))
                assertFalse("logs leaked device token", joinedLogs.contains(pairing.deviceToken))
                println("R1 live Orca RPC v2 verification passed (logs=${logs.size}, transcript rotations verified)")
            } finally {
                client.close()
            }
        }

    private fun RuntimeResult<JsonElement>.requireSuccess(method: String): JsonElement =
        when (this) {
            is RuntimeResult.Success -> value
            is RuntimeResult.Failure -> error("$method failed: ${error.message}")
        }

    private fun <T> RuntimeResult<T>.successValue(): T =
        when (this) {
            is RuntimeResult.Success -> value
            is RuntimeResult.Failure -> error(error.message)
        }

    private fun failureText(result: RuntimeResult<*>): String =
        (result as? RuntimeResult.Failure)?.error?.message ?: "unknown error"
}
