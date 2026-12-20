package com.movn.mcode.runtime.orca

import com.movn.mcode.runtime.api.RuntimeCallError
import com.movn.mcode.runtime.api.RuntimeResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** Outcome of a streaming RPC that can be replayed across reconnects. */
interface OrcaManagedSubscription {
    val id: String
    val method: String
    val unsubscribeMethod: String?
    val isClosed: Boolean
    val error: RuntimeCallError?

    fun close()
}

/**
 * Transport surface consumed by the product `AgentRuntimePort` / `AccountCenterPort` adapters.
 * Both the raw [OrcaRpcClient] (through [DirectOrcaTransport]) and the reconnecting
 * [OrcaConnectionManager] satisfy it.
 */
interface OrcaRuntimeTransport {
    val state: StateFlow<OrcaConnectionState>
    val connectionInfo: OrcaConnectionInfo?
    val lastFailure: RuntimeCallError?

    suspend fun request(
        method: String,
        params: JsonElement = JsonObject(emptyMap()),
        timeoutMillis: Long = OrcaRpcClient.DEFAULT_REQUEST_TIMEOUT_MS,
    ): RuntimeResult<JsonElement>

    fun subscribe(
        method: String,
        params: JsonElement = JsonObject(emptyMap()),
        unsubscribeMethod: String? = null,
        onEvent: (JsonElement) -> Unit,
    ): OrcaManagedSubscription

    fun close()
}

/** Minimal [OrcaRuntimeTransport] over a single [OrcaRpcClient] without reconnect/replay. */
class DirectOrcaTransport(
    private val client: OrcaRpcClient,
    private val closeClient: Boolean = true,
) : OrcaRuntimeTransport {
    override val state: StateFlow<OrcaConnectionState>
        get() = client.state

    override val connectionInfo: OrcaConnectionInfo?
        get() = client.connectionInfo

    override val lastFailure: RuntimeCallError?
        get() = client.lastFailure

    override suspend fun request(
        method: String,
        params: JsonElement,
        timeoutMillis: Long,
    ): RuntimeResult<JsonElement> = client.request(method, params, timeoutMillis)

    override fun subscribe(
        method: String,
        params: JsonElement,
        unsubscribeMethod: String?,
        onEvent: (JsonElement) -> Unit,
    ): OrcaManagedSubscription = client.subscribe(method, params, onEvent, unsubscribeMethod)

    override fun close() {
        if (closeClient) client.close()
    }
}

/**
 * Exponential reconnect schedule mirroring Orca mobile `rpc-client-reconnect-schedule.ts`
 * (`[500, 1000, 2000, 4000, 8000, 15000, 30000, 60000]`, attempt limit 12).
 */
data class OrcaReconnectPolicy(
    val delaysMillis: List<Long> = DEFAULT_DELAYS,
    val maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
) {
    init {
        require(delaysMillis.isNotEmpty()) { "delaysMillis must not be empty" }
        require(delaysMillis.all { it >= 0 }) { "delaysMillis must not contain negative values" }
        require(maxAttempts >= 0) { "maxAttempts must not be negative" }
    }

    fun delayMillisForAttempt(attempt: Int): Long {
        require(attempt >= 1) { "attempt must be >= 1" }
        return delaysMillis[(attempt - 1).coerceAtMost(delaysMillis.lastIndex)]
    }

    companion object {
        val DEFAULT_DELAYS: List<Long> =
            listOf(500L, 1_000L, 2_000L, 4_000L, 8_000L, 15_000L, 30_000L, 60_000L)
        const val DEFAULT_MAX_ATTEMPTS = 12
        val DEFAULT = OrcaReconnectPolicy()
    }
}

/**
 * Client capability strings advertised to the host after authentication. Exact strings are from
 * Orca `src/shared/agent-session/capabilities` at v1.4.315; the host gates structured
 * agent-session reads/mutations and typed turn rows on this per-connection advertisement.
 */
object OrcaClientCapabilities {
    val PRODUCT: List<String> =
        listOf(
            "agent-session.structured.v1",
            "agent-session.structured.registered-agents.v1",
            "agent-session.turn-item.v1",
            "agent-session.subscribe-installs-host.v1",
            "agent-session.question-answers.v1",
            "agent-session.accepted-send.v1",
            "agent-session.pending-send-result.v1",
        )
}

/**
 * Owns one [OrcaRpcClient] connection across drops:
 *
 * - after an authenticated drop (socket closed, network failure, transient server error) it
 *   reconnects with exponential backoff;
 * - subscriptions registered through [subscribe] stay alive across reconnects and are replayed
 *   with their original method/params on the new connection (hosts answer with a fresh snapshot);
 * - authentication rejection, protocol errors and local [close] never loop;
 * - terminal failures and exhausted retry budgets are exposed honestly through [lastFailure],
 *   [reconnectAttempt] and [reconnectExhausted].
 *
 * [scope] and [sleeper] are injected so unit tests can drive the schedule deterministically.
 */
class OrcaConnectionManager(
    private val client: OrcaRpcClient,
    private val scope: CoroutineScope,
    private val policy: OrcaReconnectPolicy = OrcaReconnectPolicy.DEFAULT,
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
    private val connectTimeoutMillis: Long = OrcaRpcClient.DEFAULT_REQUEST_TIMEOUT_MS,
) : OrcaRuntimeTransport {
    private val stateFlow = MutableStateFlow(client.currentState)
    override val state: StateFlow<OrcaConnectionState> = stateFlow.asStateFlow()

    private val attemptFlow = MutableStateFlow(0)
    val reconnectAttempt: StateFlow<Int> = attemptFlow.asStateFlow()

    private val failureFlow = MutableStateFlow<RuntimeCallError?>(null)
    override val lastFailure: RuntimeCallError?
        get() = failureFlow.value

    val lastFailureFlow: StateFlow<RuntimeCallError?> = failureFlow.asStateFlow()

    private val exhaustedFlow = MutableStateFlow(false)
    val reconnectExhausted: StateFlow<Boolean> = exhaustedFlow.asStateFlow()

    override val connectionInfo: OrcaConnectionInfo?
        get() = client.connectionInfo

    private val connectMutex = Mutex()
    private val subscriptionsLock = Any()
    private val subscriptions = LinkedHashMap<String, ManagedSubscription>()

    @Volatile
    private var desiredConnected = false

    @Volatile
    private var closedByUser = false

    @Volatile
    private var terminalFailure = false

    @Volatile
    private var lastPairing: OrcaPairingCode? = null

    @Volatile
    private var lastEndpointOverride: String? = null

    private var reconnectJob: Job? = null
    private val stateWatcher: Job =
        scope.launch {
            client.state.collect { next ->
                stateFlow.value = next
                when (next) {
                    OrcaConnectionState.CONNECTED -> {
                        attemptFlow.value = 0
                        exhaustedFlow.value = false
                        terminalFailure = false
                        failureFlow.value = null
                    }
                    OrcaConnectionState.DISCONNECTED, OrcaConnectionState.FAILED -> {
                        client.lastFailure?.let { failureFlow.value = it }
                        if (!desiredConnected || closedByUser || terminalFailure) return@collect
                        val failure = client.lastFailure
                        if (failure != null && isTerminalFailure(failure)) {
                            terminalFailure = true
                            attemptFlow.value = 0
                            return@collect
                        }
                        scheduleReconnect()
                    }
                    else -> Unit
                }
            }
        }

    /**
     * Connects and enables automatic reconnect for subsequent drops. A failed manual connect
     * does not start a background retry loop; terminal failures (auth/host-key/protocol) are
     * latched and never retried automatically.
     */
    suspend fun connect(
        pairing: OrcaPairingCode,
        endpointOverride: String? = null,
        requestTimeoutMillis: Long = connectTimeoutMillis,
    ): RuntimeResult<OrcaConnectionInfo> {
        closedByUser = false
        terminalFailure = false
        exhaustedFlow.value = false
        lastPairing = pairing
        lastEndpointOverride = endpointOverride
        val result = connectMutex.withLock { client.connect(pairing, endpointOverride, requestTimeoutMillis) }
        return when (result) {
            is RuntimeResult.Success -> {
                desiredConnected = true
                failureFlow.value = null
                attemptFlow.value = 0
                replaySubscriptions()
                result
            }
            is RuntimeResult.Failure -> {
                failureFlow.value = result.error
                if (isTerminalFailure(result.error)) {
                    desiredConnected = false
                    terminalFailure = true
                }
                result
            }
        }
    }

    override suspend fun request(
        method: String,
        params: JsonElement,
        timeoutMillis: Long,
    ): RuntimeResult<JsonElement> = client.request(method, params, timeoutMillis)

    override fun subscribe(
        method: String,
        params: JsonElement,
        unsubscribeMethod: String?,
        onEvent: (JsonElement) -> Unit,
    ): OrcaManagedSubscription {
        val id = client.nextRequestId()
        if (!client.isConnected && !desiredConnected) {
            // Not connected and not reconnecting: preserve the raw client's local rejection /
            // disconnected error frame semantics without keeping a dead pooled entry.
            val handle = client.subscribe(method, params, onEvent, unsubscribeMethod)
            return handle
        }
        val entry =
            ManagedSubscription(
                id = id,
                method = method,
                params = params,
                onEvent = onEvent,
                unsubscribeMethod = unsubscribeMethod,
            )
        entry.closeHook = {
            synchronized(subscriptionsLock) { subscriptions.remove(entry.id) }
        }
        synchronized(subscriptionsLock) { subscriptions[id] = entry }
        if (client.isConnected) {
            attach(entry)
        }
        return entry
    }

    /**
     * Drops the current socket without tearing down the manager. Auto reconnect stays disabled
     * until [connect] succeeds again.
     */
    fun disconnect() {
        desiredConnected = false
        reconnectJob?.cancel()
        reconnectJob = null
        client.close()
    }

    /** Permanently closes the manager, its subscriptions and the underlying client. */
    override fun close() {
        closedByUser = true
        desiredConnected = false
        reconnectJob?.cancel()
        reconnectJob = null
        val entries =
            synchronized(subscriptionsLock) {
                val copy = subscriptions.values.toList()
                subscriptions.clear()
                copy
            }
        for (entry in entries) entry.closeFromManager()
        stateWatcher.cancel()
        client.close()
        stateFlow.value = OrcaConnectionState.CLOSED
    }

    private fun scheduleReconnect() {
        if (closedByUser || terminalFailure || exhaustedFlow.value) return
        if (reconnectJob?.isActive == true) return
        val pairing = lastPairing ?: return
        reconnectJob =
            scope.launch {
                var attempt = 1
                var connected = false
                while (desiredConnected && !closedByUser && !terminalFailure) {
                    if (attempt > policy.maxAttempts) {
                        exhaustedFlow.value = true
                        break
                    }
                    attemptFlow.value = attempt
                    val waitMillis = policy.delayMillisForAttempt(attempt)
                    if (waitMillis > 0) sleeper(waitMillis)
                    if (!desiredConnected || closedByUser || terminalFailure) break
                    if (client.isConnected) {
                        connected = true
                        replaySubscriptions()
                        break
                    }
                    val result =
                        connectMutex.withLock {
                            client.connect(pairing, lastEndpointOverride, connectTimeoutMillis)
                        }
                    when (result) {
                        is RuntimeResult.Success -> {
                            connected = true
                            failureFlow.value = null
                            attemptFlow.value = 0
                            replaySubscriptions()
                            break
                        }
                        is RuntimeResult.Failure -> {
                            failureFlow.value = result.error
                            if (isTerminalFailure(result.error)) {
                                terminalFailure = true
                                desiredConnected = false
                                break
                            }
                            if (attempt >= policy.maxAttempts) {
                                exhaustedFlow.value = true
                                break
                            }
                            attempt++
                        }
                    }
                }
                if (connected) {
                    attemptFlow.value = 0
                } else if (!exhaustedFlow.value && !closedByUser) {
                    // Deliberate disconnect/terminal auth failure: leave attempt counter clear.
                    attemptFlow.value = 0
                } else {
                    attemptFlow.value = 0
                }
            }
    }

    private fun replaySubscriptions() {
        val active =
            synchronized(subscriptionsLock) {
                subscriptions.values.filter { !it.isClosed }
            }
        for (entry in active) {
            if (client.isConnected) attach(entry)
        }
    }

    private fun attach(entry: ManagedSubscription) {
        if (entry.isClosed) return
        val handle =
            client.subscribe(
                method = entry.method,
                params = entry.params,
                onEvent = { frame -> entry.deliver(frame) },
                unsubscribeMethod = entry.unsubscribeMethod,
            )
        if (handle.isClosed) {
            // Local refusal or immediate failure. Terminal errors close the pooled entry; a
            // transient disconnect leaves the entry queued for the next replay.
            val error = handle.error
            if (error != null && isTerminalFailure(error)) {
                entry.markClosed(error)
                synchronized(subscriptionsLock) { subscriptions.remove(entry.id) }
            }
            return
        }
        entry.attachHandle(handle)
    }

    private class ManagedSubscription(
        override val id: String,
        override val method: String,
        val params: JsonElement,
        val onEvent: (JsonElement) -> Unit,
        override val unsubscribeMethod: String?,
    ) : OrcaManagedSubscription {
        private val lock = Any()
        private var handle: OrcaManagedSubscription? = null
        private var closed = false
        private var errorValue: RuntimeCallError? = null

        override val isClosed: Boolean
            get() = synchronized(lock) { closed }

        override val error: RuntimeCallError?
            get() = synchronized(lock) { errorValue }

        fun attachHandle(next: OrcaManagedSubscription) {
            val closeNow = synchronized(lock) {
                if (closed) true else { handle = next; false }
            }
            if (closeNow) next.close()
        }

        fun deliver(frame: JsonElement) {
            if (isClosed) return
            try {
                onEvent(frame)
            } catch (_: Exception) {
                // A subscriber callback must never break the reconnect reader.
            }
        }

        fun markClosed(error: RuntimeCallError?) {
            synchronized(lock) {
                closed = true
                errorValue = error
            }
        }

        fun closeFromManager() {
            val current =
                synchronized(lock) {
                    closed = true
                    val value = handle
                    handle = null
                    value
                }
            current?.close()
        }

        override fun close() {
            val current =
                synchronized(lock) {
                    if (closed) return
                    closed = true
                    val value = handle
                    handle = null
                    value
                }
            current?.close()
            // ManagedSubscription.close() is invoked by callers; removal from the pool happens
            // in OrcaConnectionManager.subscribe's returned wrapper (see closeHook).
            closeHook?.invoke()
        }

        var closeHook: (() -> Unit)? = null
    }

    private companion object {
        fun isTerminalFailure(error: RuntimeCallError): Boolean =
            when (OrcaRpcErrors.kindOf(error)) {
                OrcaRpcFailureKind.UNAUTHORIZED,
                OrcaRpcFailureKind.PROTOCOL,
                OrcaRpcFailureKind.NOT_SUPPORTED,
                OrcaRpcFailureKind.INVALID_REQUEST,
                -> true
                else -> false
            }
    }
}
