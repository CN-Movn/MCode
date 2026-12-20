package com.movn.mcode.runtime.orca

import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.RuntimeBackendRef
import com.movn.mcode.runtime.api.RegisteredBackend
import com.movn.mcode.runtime.api.RuntimeGateway
import com.movn.mcode.runtime.api.RuntimeResult
import com.movn.mcode.runtime.api.StopReason
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import okhttp3.OkHttpClient

/**
 * Product-facing composition root for one local Orca runtime instance.
 *
 * Wiring performed here (main agent can construct one per installed Orca profile and hand the
 * resulting ports to App Core / RuntimeGateway):
 * - [supervisor] owns process install/start/stop/crash state and active work leases;
 * - [connect] creates an [OrcaConnectionManager] (auto reconnect + subscription replay),
 *   [OrcaAgentRuntimeAdapter] (AgentRuntimePort) and [OrcaAccountCenterAdapter]
 *   (AccountCenterPort) from the server's runtime-scope pairing offer;
 * - [startAndConnect] starts the supervisor process, reads its redacted ready info and connects;
 * - [registerWithGateway] registers the backend with only the agents the live host actually
 *   reported through `agentSession.agents`, so `RuntimeGateway` never routes work to an
 *   unavailable Orca backend or an unsupported agent.
 *
 * Nothing here rewrites MCode or Orca configs and nothing fakes agent execution. Callers decide
 * when Orca is eligible (R1 gate/feature flag); when not connected every adapter call returns an
 * explicit failure and capabilities report UNSUPPORTED.
 */
class OrcaRuntimeBackend(
    val backend: RuntimeBackendRef,
    val supervisor: OrcaRuntimeSupervisor,
    private val scope: CoroutineScope,
    private val reconnectPolicy: OrcaReconnectPolicy = OrcaReconnectPolicy.DEFAULT,
    private val allowlistFactory: () -> OrcaMethodAllowlist = { OrcaMethodAllowlist.product() },
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
    private val crypto: OrcaCrypto = LazySodiumOrcaCrypto,
    private val okHttpClientFactory: () -> OkHttpClient? = { null },
    private val offeredCiphers: List<String>? = null,
) {
    @Volatile
    private var connectionManager: OrcaConnectionManager? = null

    @Volatile
    private var agentAdapter: OrcaAgentRuntimeAdapter? = null

    @Volatile
    private var accountAdapter: OrcaAccountCenterAdapter? = null

    val connection: OrcaConnectionManager?
        get() = connectionManager

    val agent: OrcaAgentRuntimeAdapter?
        get() = agentAdapter

    val account: OrcaAccountCenterAdapter?
        get() = accountAdapter

    /**
     * Connects a fresh reconnecting RPC client to [pairing]. On success refreshes health/agents
     * and opens the account subscription so product ports are immediately usable.
     */
    suspend fun connect(
        pairing: OrcaPairingCode,
        endpointOverride: String? = null,
        requestTimeoutMillis: Long = OrcaRpcClient.DEFAULT_REQUEST_TIMEOUT_MS,
    ): RuntimeResult<OrcaConnectionInfo> {
        disconnect()
        val client =
            OrcaRpcClient(
                allowlist = allowlistFactory(),
                crypto = crypto,
                okHttpClient = okHttpClientFactory() ?: defaultOkHttpClient(),
                offeredCiphers = offeredCiphers,
                authClientCapabilities = OrcaClientCapabilities.PRODUCT,
            )
        val manager =
            OrcaConnectionManager(
                client = client,
                scope = scope,
                policy = reconnectPolicy,
                connectTimeoutMillis = requestTimeoutMillis,
            )
        val result = manager.connect(pairing, endpointOverride, requestTimeoutMillis)
        if (result is RuntimeResult.Failure) {
            manager.close()
            return result
        }
        val agentPort =
            OrcaAgentRuntimeAdapter(
                backend = backend,
                transport = manager,
                supervisor = supervisor,
                clock = clock,
                idGenerator = idGenerator,
            )
        val accountPort = OrcaAccountCenterAdapter(manager, backend.id, clock)
        connectionManager = manager
        agentAdapter = agentPort
        accountAdapter = accountPort
        // Best effort warm-up; each call reports its own failure without breaking connect.
        agentPort.refreshHealth()
        agentPort.refreshAgents()
        runCatching { accountPort.start() }
        return result
    }

    /**
     * Starts the supervised Orca server and connects with its runtime-scope pairing offer.
     * Fails honestly when the process/launcher is unavailable.
     */
    suspend fun startAndConnect(
        reason: com.movn.mcode.runtime.api.StartReason = com.movn.mcode.runtime.api.StartReason.USER_ACTION,
        requestTimeoutMillis: Long = OrcaRpcClient.DEFAULT_REQUEST_TIMEOUT_MS,
    ): RuntimeResult<OrcaConnectionInfo> {
        when (val started = supervisor.start(reason)) {
            is RuntimeResult.Failure -> return started
            is RuntimeResult.Success -> Unit
        }
        val ready = supervisor.activePairingInfo()
            ?: return RuntimeResult.Failure(
                OrcaRpcErrors.disconnected("Orca server did not expose a pairing offer after start"),
            )
        return connect(ready.pairing, endpointOverride = ready.boundEndpoint, requestTimeoutMillis = requestTimeoutMillis)
    }

    /**
     * Registers `ORCA_LOCAL` + its adapter with [gateway] using only the agents observed from the
     * live host. Returns false when not connected / no agents are available (nothing registered).
     */
    fun registerWithGateway(gateway: RuntimeGateway): Boolean {
        val adapter = agentAdapter ?: return false
        val supported = AgentKind.entries.filter { adapter.supportsAgent(it) }.toSet()
        if (supported.isEmpty()) return false
        gateway.registerBackend(RegisteredBackend(backend, supported, adapter))
        return true
    }

    /** Drops only the RPC connection/adapters; the supervised server keeps running. */
    fun disconnect() {
        val account = accountAdapter
        accountAdapter = null
        runCatching { account?.stop() }
        val manager = connectionManager
        connectionManager = null
        agentAdapter = null
        runCatching { manager?.close() }
    }

    /** Closes RPC connection then asks the supervisor to stop the server process. */
    suspend fun stopRuntime(reason: StopReason = StopReason.USER_ACTION): RuntimeResult<Unit> {
        disconnect()
        return supervisor.stop(reason)
    }

    private fun defaultOkHttpClient(): OkHttpClient =
        OkHttpClient
            .Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()
}
