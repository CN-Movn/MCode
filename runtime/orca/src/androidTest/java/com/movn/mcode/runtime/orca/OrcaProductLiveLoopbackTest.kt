package com.movn.mcode.runtime.orca

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.RuntimeBackendKind
import com.movn.mcode.core.model.RuntimeBackendRef
import com.movn.mcode.core.model.RuntimeEngineMode
import com.movn.mcode.core.model.RuntimeLifecycleState
import com.movn.mcode.runtime.api.RuntimeGateway
import com.movn.mcode.runtime.api.RuntimeResult
import com.movn.mcode.runtime.api.StartReason
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Live product-integration verification against the real Orca Headless Server running inside
 * Pixel_8_API37. Skipped unless host-side instrumentation passes a temporary pairing URL.
 *
 * Covers:
 * 1) LazySodium-backed E2EE AES-256-GCM negotiation + authenticated RPC on the real server;
 * 2) OrcaRuntimeBackend wiring the real server into MCode's RuntimeGateway /
 *    AgentRuntimePort / AccountCenterPort contracts with real capability advertisement.
 */
@RunWith(AndroidJUnit4::class)
class OrcaProductLiveLoopbackTest {
    private data class Args(
        val pairing: OrcaPairingCode,
        val endpoint: String,
    )

    private fun requireArgs(): Args {
        val args = InstrumentationRegistry.getArguments()
        val pairingUrl = args.getString("orcaPairingUrl")?.trim().orEmpty()
        assumeTrue(
            "orcaPairingUrl instrumentation arg not provided; skipping live Orca product test",
            pairingUrl.isNotEmpty(),
        )
        val endpoint =
            args.getString("orcaEndpointOverride")?.trim()?.takeIf { it.isNotEmpty() }
                ?: "ws://127.0.0.1:6768"
        val pairing =
            when (val parsed = OrcaPairingCode.parse(pairingUrl)) {
                is OrcaPairingParseResult.Success -> parsed.pairing
                is OrcaPairingParseResult.Failure -> error("pairing parse failed: ${parsed.reason}")
            }
        return Args(pairing, endpoint)
    }

    @Test
    fun aesGcmNegotiatesAndCarriesRealRpcOnRealServer() =
        runBlocking {
            val args = requireArgs()
            val client =
                OrcaRpcClient(
                    allowlist = OrcaMethodAllowlist.product(),
                    offeredCiphers = listOf("aes-256-gcm"),
                    authClientCapabilities = OrcaClientCapabilities.PRODUCT,
                )
            try {
                val connected = client.connect(args.pairing, args.endpoint, 10_000)
                assertTrue("AES-GCM connect failed: $connected", connected is RuntimeResult.Success)
                val info = (connected as RuntimeResult.Success).value
                assertEquals("aes-256-gcm", info.cipher)
                assertTrue(client.isConnected)

                val status = client.request("status.get", timeoutMillis = 10_000)
                assertTrue("status.get failed: $status", status is RuntimeResult.Success)
                val statusObj = (status as RuntimeResult.Success).value as JsonObject
                assertTrue(statusObj.containsKey("appVersion") && statusObj.containsKey("protocolVersion"))

                // Token auth carried OrcaClientCapabilities.PRODUCT; structured agents read succeeds.
                val agents = client.request("agentSession.agents", timeoutMillis = 10_000)
                assertTrue("agentSession.agents failed: $agents", agents is RuntimeResult.Success)
                println("LIVE_AES_GCM_OK cipher=${info.cipher} statusKeys=${statusObj.keys.sorted()} agents=${agents.successValue()}")
            } finally {
                client.close()
            }
        }

    @Test
    fun productBackendConnectsToRealServerAndFeedsRuntimeGateway() =
        runBlocking {
            val args = requireArgs()
            val backendRef =
                RuntimeBackendRef(
                    id = "orca-local",
                    kind = RuntimeBackendKind.ORCA_LOCAL,
                    instanceId = "live-r1-instance",
                    displayName = "Orca Local",
                )
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val supervisor = OrcaRuntimeSupervisor(backend = backendRef, installedVersion = "1.4.315")
            val backend =
                OrcaRuntimeBackend(
                    backend = backendRef,
                    supervisor = supervisor,
                    scope = scope,
                    reconnectPolicy = OrcaReconnectPolicy(delaysMillis = listOf(200, 500), maxAttempts = 3),
                )
            try {
                val connected = backend.connect(args.pairing, args.endpoint, 10_000)
                assertTrue("backend connect failed: $connected", connected is RuntimeResult.Success)
                val agent = backend.agent
                val account = backend.account
                assertNotNull(agent)
                assertNotNull(account)

                val health = agent!!.refreshHealth()
                assertTrue("refreshHealth failed: $health", health is RuntimeResult.Success)
                val ready =
                    ((health as RuntimeResult.Success).value.state as? RuntimeLifecycleState.Ready)
                        ?: error("expected Ready health, got ${health.value.state}")
                assertTrue("unexpected version ${ready.version}", ready.version.isNotBlank() && ready.version != "unknown")
                println("LIVE_PRODUCT_HEALTH version=${ready.version} detail=${ready.healthDetail}")

                val agents = agent.refreshAgents()
                assertTrue("refreshAgents failed: $agents", agents is RuntimeResult.Success)
                val descriptors = (agents as RuntimeResult.Success).value
                assertTrue("registered agents inventory was empty", descriptors.isNotEmpty())
                for (descriptor in descriptors) {
                    val caps = agent.capabilitiesFor(descriptor.agent)
                    assertTrue(caps.supports(com.movn.mcode.core.model.Capability.STRUCTURED_CHAT))
                }
                println("LIVE_PRODUCT_AGENTS ${descriptors.map { it.agent }}")

                val refreshed = account!!.refresh()
                assertTrue("account refresh failed: $refreshed", refreshed is RuntimeResult.Success)
                val snapshot = (refreshed as RuntimeResult.Success).value
                assertEquals("orca-local", snapshot.backendId)
                assertTrue(snapshot.refreshedAtMillis > 0)
                println("LIVE_PRODUCT_ACCOUNTS count=${snapshot.accounts.size} providers=${snapshot.accounts.map { it.provider to it.id }}")

                val gateway = RuntimeGateway(RuntimeEngineMode.ORCA_PRIMARY)
                assertTrue("gateway registration failed", backend.registerWithGateway(gateway))
                val firstAgent = descriptors.first().agent
                assertEquals(backendRef, gateway.backendForNewConversation(firstAgent))
                assertEquals(agent, gateway.adapterForNewConversation(firstAgent, RuntimeEngineMode.ORCA_PRIMARY))
                for (missing in AgentKind.entries.filter { it !in descriptors.map { d -> d.agent } }) {
                    assertFalse(gateway.registeredBackends().single().supportedAgents.contains(missing))
                }

                // Account subscription was opened by connect; stopping closes it cleanly.
                val stopped = backend.stopRuntime()
                assertTrue("stopRuntime failed: $stopped", stopped is RuntimeResult.Success)
                assertTrue(supervisor.health.value.state is RuntimeLifecycleState.Stopped)
            } finally {
                runCatching { backend.disconnect() }
                scope.cancel()
            }
        }

    private fun <T> RuntimeResult<T>.successValue(): T =
        when (this) {
            is RuntimeResult.Success -> value
            is RuntimeResult.Failure -> error(error.message)
        }
}
