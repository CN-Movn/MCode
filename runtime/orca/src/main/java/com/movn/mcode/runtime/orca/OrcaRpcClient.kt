package com.movn.mcode.runtime.orca

import com.movn.mcode.core.common.SecretRedactor
import com.movn.mcode.runtime.api.RuntimeCallError
import com.movn.mcode.runtime.api.RuntimeResult
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString

enum class OrcaConnectionState {
    DISCONNECTED,
    CONNECTING,
    HANDSHAKING,
    AUTHENTICATING,
    CONNECTED,
    CLOSED,
    FAILED,
}

/** Safe connection summary exposed after the E2EE v2 handshake and token authentication succeed. */
data class OrcaConnectionInfo(
    val endpoint: String,
    val hostPublicKeyB64: String,
    val transcriptHashB64: String,
    val pairedDeviceId: String?,
    val scope: String?,
    val authenticatedAtMillis: Long,
    val cipher: String = OrcaE2eeV2Contract.CIPHER_XSALSA20_POLY1305,
)

enum class OrcaRpcLogLevel { DEBUG, INFO, WARN }

/**
 * Optional diagnostic sink for [OrcaRpcClient]. The client sanitizes every event/detail through
 * [SecretRedactor] before calling it and never passes tokens, pairing codes, keys, or auth
 * plaintext.
 */
fun interface OrcaRpcLogger {
    fun log(
        level: OrcaRpcLogLevel,
        event: String,
        detail: String?,
    )

    companion object {
        val NONE: OrcaRpcLogger = OrcaRpcLogger { _, _, _ -> }
    }
}

/**
 * Headless Orca v1.4.315 RPC client over OkHttp WebSocket with E2EE v2 (X25519 +
 * XSalsa20-Poly1305).
 *
 * Connection lifecycle:
 * 1. `connect(pairing, endpointOverride, requestTimeoutMillis)` opens the WebSocket;
 * 2. sends `e2ee_hello` (v2, no ciphers offered);
 * 3. validates `e2ee_ready` against the pinned desktop key, client nonce echo, context, and
 *    selection, derives the transcript hash and HKDF key schedule;
 * 4. seals `e2ee_auth` at outbound counter 0 and requires `e2ee_authenticated` with the exact
 *    transcript hash;
 * 5. routes sealed RPC envelopes and streams.
 *
 * The E2EE handshake is bounded by `min(requestTimeoutMillis, 10_000)` ms to match the desktop's
 * `PAIRED_E2EE_HANDSHAKE_DEADLINE_MS`.
 */
class OrcaRpcClient(
    private val allowlist: OrcaMethodAllowlist = OrcaMethodAllowlist.default(),
    private val crypto: OrcaCrypto = LazySodiumOrcaCrypto,
    private val okHttpClient: OkHttpClient = createDefaultOkHttpClient(),
    private val logger: OrcaRpcLogger = OrcaRpcLogger.NONE,
    private val offeredCiphers: List<String>? = null,
    private val authClientCapabilities: List<String>? = null,
) {
    private val stateFlow = MutableStateFlow(OrcaConnectionState.DISCONNECTED)
    val state: StateFlow<OrcaConnectionState> = stateFlow.asStateFlow()

    private val binaryFrameListeners = java.util.concurrent.CopyOnWriteArrayList<(ByteArray) -> Unit>()

    private val lifecycleLock = Any()
    private val idCounter = AtomicLong(0)
    private val clientInstanceId = UUID.randomUUID().toString().replace("-", "").take(8)

    @Volatile
    private var activeConnection: ActiveConnection? = null

    @Volatile
    var connectionInfo: OrcaConnectionInfo? = null
        private set

    @Volatile
    var lastFailure: RuntimeCallError? = null
        private set

    val currentState: OrcaConnectionState
        get() = stateFlow.value

    val isConnected: Boolean
        get() = stateFlow.value == OrcaConnectionState.CONNECTED && activeConnection != null

    /**
     * Opens the WebSocket and completes E2EE v2 hello/ready/auth.
     *
     * @param pairing parsed pairing code whose `publicKeyB64` is pinned as the desktop key.
     * @param endpointOverride optional ws/wss URL (for example an `adb forward` loopback port).
     * @param requestTimeoutMillis handshake deadline, clamped to at most 10 seconds.
     */
    suspend fun connect(
        pairing: OrcaPairingCode,
        endpointOverride: String? = null,
        requestTimeoutMillis: Long = DEFAULT_REQUEST_TIMEOUT_MS,
    ): RuntimeResult<OrcaConnectionInfo> {
        if (requestTimeoutMillis <= 0) {
            return RuntimeResult.Failure(OrcaRpcErrors.invalidRequest("requestTimeoutMillis must be positive"))
        }
        val rawEndpoint = endpointOverride ?: pairing.endpoint
        val endpoint =
            OrcaEndpointRules.normalizeWebSocketEndpoint(rawEndpoint)
                ?: return RuntimeResult.Failure(OrcaRpcErrors.invalidRequest("Invalid Orca WebSocket endpoint"))
        val pinnedDesktopPublicKey = pairing.publicKeyBytes()
        val session =
            try {
                OrcaE2eeV2ClientSession.create(
                    crypto = crypto,
                    pinnedDesktopPublicKey = pinnedDesktopPublicKey,
                    transport = OrcaE2eeV2Contract.TRANSPORT_DIRECT,
                    ciphers = offeredCiphers,
                )
            } catch (_: OrcaProtocolException) {
                return RuntimeResult.Failure(OrcaRpcErrors.protocol("Invalid E2EE v2 client configuration"))
            } catch (_: OrcaCryptoException) {
                return RuntimeResult.Failure(OrcaRpcErrors.protocol("E2EE v2 crypto is unavailable"))
            }

        val previous = synchronized(lifecycleLock) {
            val old = activeConnection
            activeConnection = null
            connectionInfo = null
            old
        }
        previous?.closeByClient()

        val connection = ActiveConnection(endpoint = endpoint, pairing = pairing, session = session)
        synchronized(lifecycleLock) {
            activeConnection = connection
            connectionInfo = null
            lastFailure = null
            stateFlow.value = OrcaConnectionState.CONNECTING
        }
        log(OrcaRpcLogLevel.INFO, "connect.start")

        val request =
            try {
                Request.Builder().url(endpoint).build()
            } catch (_: Exception) {
                val error = OrcaRpcErrors.invalidRequest("Invalid Orca WebSocket endpoint")
                connection.terminate(FailureSpec(error, closeCode = null, closeReason = null, state = OrcaConnectionState.FAILED), closeSocket = false)
                return RuntimeResult.Failure(error)
            }
        val webSocket =
            try {
                okHttpClient.newWebSocket(request, connection)
            } catch (_: Exception) {
                val error = OrcaRpcErrors.disconnected("Could not open Orca WebSocket")
                connection.terminate(FailureSpec(error, closeCode = null, closeReason = null, state = OrcaConnectionState.FAILED), closeSocket = false)
                return RuntimeResult.Failure(error)
            }
        connection.attachWebSocket(webSocket)

        val handshakeTimeout = minOf(requestTimeoutMillis, MAX_HANDSHAKE_TIMEOUT_MS)
        val result =
            try {
                withTimeoutOrNull(handshakeTimeout) { connection.authenticated.await() }
            } catch (e: CancellationException) {
                connection.failFromClient(OrcaRpcErrors.disconnected("Orca connection attempt cancelled"))
                throw e
            }
        if (result == null) {
            val error = OrcaRpcErrors.timeout("Orca E2EE handshake timed out")
            connection.failHandshakeTimeout(error)
            return RuntimeResult.Failure(error)
        }
        return result
    }

    /**
     * Sends one authenticated RPC request. Method names outside [allowlist] are refused locally
     * with [RuntimeCallError.NotSupported] without touching the socket.
     */
    suspend fun request(
        method: String,
        params: JsonElement = JsonObject(emptyMap()),
        timeoutMillis: Long = DEFAULT_REQUEST_TIMEOUT_MS,
    ): RuntimeResult<JsonElement> {
        if (!OrcaMethodAllowlist.isValidMethodName(method)) {
            return RuntimeResult.Failure(OrcaRpcErrors.invalidRequest("Invalid Orca RPC method name"))
        }
        if (!allowlist.isAllowed(method)) {
            return RuntimeResult.Failure(OrcaRpcErrors.notSupported(method))
        }
        if (timeoutMillis <= 0) {
            return RuntimeResult.Failure(OrcaRpcErrors.invalidRequest("timeoutMillis must be positive"))
        }
        val connection = activeConnection
            ?: return RuntimeResult.Failure(OrcaRpcErrors.disconnected("Orca RPC client is not connected"))
        return connection.request(method, params, timeoutMillis, nextRequestId())
    }

    /**
     * Opens a streaming RPC using its own unique request id. Every `ok:true` response carrying the
     * same id is delivered to [onEvent], including the initial result and later updates, until a
     * result `{type:"end"}` arrives, an error envelope ends the stream, the connection drops, or
     * [SubscriptionHandle.close] is called.
     *
     * [unsubscribeMethod] overrides the default mapping (for example
     * `accounts.subscribe -> accounts.unsubscribe`, `session.tabs.subscribe ->
     * session.tabs.unsubscribe`, `agentSession.subscribe -> agentSession.unsubscribe`, or
     * `*.subscribe -> *.unsubscribe`). Methods without a mapped cleanup method (such as
     * `agentSession.subscribeStatus`) rely on socket close unless an explicit method is supplied.
     */
    fun subscribe(
        method: String,
        params: JsonElement = JsonObject(emptyMap()),
        onEvent: (JsonElement) -> Unit,
        unsubscribeMethod: String? = null,
    ): SubscriptionHandle {
        val id = nextRequestId()
        if (!OrcaMethodAllowlist.isValidMethodName(method)) {
            return rejectedSubscription(id, method, unsubscribeMethod, onEvent, OrcaRpcErrors.invalidRequest("Invalid Orca RPC method name"))
        }
        if (!allowlist.isAllowed(method)) {
            return rejectedSubscription(id, method, unsubscribeMethod, onEvent, OrcaRpcErrors.notSupported(method))
        }
        if (unsubscribeMethod != null && !OrcaMethodAllowlist.isValidMethodName(unsubscribeMethod)) {
            return rejectedSubscription(id, method, unsubscribeMethod, onEvent, OrcaRpcErrors.invalidRequest("Invalid unsubscribe method name"))
        }
        val resolvedUnsubscribe = resolveUnsubscribeMethod(method, unsubscribeMethod)
        val connection = activeConnection
            ?: return rejectedSubscription(
                id,
                method,
                resolvedUnsubscribe,
                onEvent,
                OrcaRpcErrors.disconnected("Orca RPC client is not connected"),
            )
        return connection.subscribe(method, params, onEvent, unsubscribeMethod, resolvedUnsubscribe, id)
    }

    /**
     * Registers a listener for authenticated binary WebSocket payloads (for example terminal
     * stream frames). Each payload is already decrypted with the active E2EE v2 session; the
     * listener receives a defensive copy. Returned function removes the listener.
     */
    fun addBinaryFrameListener(listener: (ByteArray) -> Unit): () -> Unit {
        binaryFrameListeners += listener
        return { binaryFrameListeners.remove(listener) }
    }

    /**
     * Sends an E2EE v2 binary payload (for example a terminal input frame). Returns
     * [RuntimeCallError.NotSupported] when the client is not connected or has not authenticated.
     */
    fun sendBinary(payload: ByteArray): RuntimeResult<Unit> {
        val connection = activeConnection
            ?: return RuntimeResult.Failure(OrcaRpcErrors.disconnected("Orca RPC client is not connected"))
        return connection.sendBinary(payload)
    }

    private fun dispatchBinaryFrame(payload: ByteArray) {
        for (listener in binaryFrameListeners) {
            try {
                listener(payload.copyOf())
            } catch (_: Exception) {
                log(OrcaRpcLogLevel.WARN, "binary.listener_failed")
            }
        }
    }

    /** Closes the active WebSocket, fails pending calls/subscriptions, and clears key material. */
    fun close() {
        val connection = synchronized(lifecycleLock) { activeConnection }
        if (connection != null) {
            connection.closeByClient()
            return
        }
        synchronized(lifecycleLock) {
            if (activeConnection == null) stateFlow.value = OrcaConnectionState.CLOSED
        }
    }

    internal fun nextRequestId(): String = "orca-$clientInstanceId-${idCounter.incrementAndGet()}"

    private fun updateConnectionState(
        connection: ActiveConnection,
        next: OrcaConnectionState,
        info: OrcaConnectionInfo? = null,
    ) {
        synchronized(lifecycleLock) {
            if (activeConnection !== connection) return
            if (next == OrcaConnectionState.CONNECTED) connectionInfo = info
            stateFlow.value = next
        }
    }

    private fun detachAndPublish(
        connection: ActiveConnection,
        next: OrcaConnectionState,
        failure: RuntimeCallError,
    ) {
        var updated = false
        synchronized(lifecycleLock) {
            if (activeConnection === connection) {
                activeConnection = null
                connectionInfo = null
                lastFailure = failure
                stateFlow.value = next
                updated = true
            }
        }
        if (updated) {
            log(OrcaRpcLogLevel.WARN, "connection.closed", OrcaRpcErrors.kindOf(failure).name)
        }
    }

    private fun rejectedSubscription(
        id: String,
        method: String,
        unsubscribeMethod: String?,
        onEvent: (JsonElement) -> Unit,
        error: RuntimeCallError,
    ): SubscriptionHandle {
        val handle = SubscriptionHandle(id, method, unsubscribeMethod, initialClosed = true, initialError = error, onClose = null)
        invokeSubscriptionListener(onEvent, OrcaRpcErrors.subscriptionErrorFrame(error))
        return handle
    }

    private fun invokeSubscriptionListener(
        onEvent: (JsonElement) -> Unit,
        frame: JsonElement,
    ) {
        try {
            onEvent(frame)
        } catch (_: Exception) {
            log(OrcaRpcLogLevel.WARN, "subscription.listener_failed")
        }
    }

    private fun log(
        level: OrcaRpcLogLevel,
        event: String,
        detail: String? = null,
    ) {
        try {
            logger.log(level, SecretRedactor.redact(event), detail?.let { SecretRedactor.redact(it) })
        } catch (_: Exception) {
            // Logging must never break the transport.
        }
    }

    private enum class Phase {
        AWAITING_OPEN,
        AWAITING_READY,
        AWAITING_AUTH,
        CONNECTED,
        TERMINATED,
    }

    private class FailureSpec(
        val failure: RuntimeCallError,
        val closeCode: Int?,
        val closeReason: String?,
        val state: OrcaConnectionState,
    )

    private class PendingRequest(
        val id: String,
        val method: String,
        val deferred: CompletableDeferred<RuntimeResult<JsonElement>>,
    )

    private inner class ActiveConnection(
        val endpoint: String,
        private val pairing: OrcaPairingCode,
        val session: OrcaE2eeV2ClientSession,
    ) : WebSocketListener() {
        val authenticated = CompletableDeferred<RuntimeResult<OrcaConnectionInfo>>()

        @Volatile
        private var webSocket: WebSocket? = null
        private var phase = Phase.AWAITING_OPEN
        private var terminated = false
        private val pendingRequests = LinkedHashMap<String, PendingRequest>()
        private val subscriptions = LinkedHashMap<String, SubscriptionEntry>()

        fun attachWebSocket(socket: WebSocket) {
            webSocket = socket
        }

        override fun onOpen(
            webSocket: WebSocket,
            response: Response,
        ) {
            var failure: FailureSpec? = null
            var sentHello = false
            synchronized(this) {
                if (terminated) return
                this.webSocket = webSocket
                if (phase != Phase.AWAITING_OPEN) {
                    failure = protocolFailure("Unexpected duplicate WebSocket open")
                } else {
                    phase = Phase.AWAITING_READY
                    sentHello = true
                    val sent =
                        try {
                            webSocket.send(session.helloText)
                        } catch (_: Exception) {
                            false
                        }
                    if (!sent) {
                        failure =
                            FailureSpec(
                                OrcaRpcErrors.disconnected("Failed to send E2EE v2 hello"),
                                closeCode = 1002,
                                closeReason = "send failed",
                                state = OrcaConnectionState.FAILED,
                            )
                    }
                }
            }
            if (sentHello) {
                updateConnectionState(this, OrcaConnectionState.HANDSHAKING)
                log(OrcaRpcLogLevel.INFO, "connect.handshaking")
            }
            failure?.let { terminate(it, closeSocket = true) }
        }

        override fun onMessage(
            webSocket: WebSocket,
            text: String,
        ) {
            var failure: FailureSpec? = null
            val stateUpdates = ArrayList<Pair<OrcaConnectionState, OrcaConnectionInfo?>>()
            val effects = ArrayList<() -> Unit>()
            var logEvent: String? = null

            synchronized(this) {
                if (terminated) return
                when (phase) {
                    Phase.AWAITING_OPEN -> {
                        failure = protocolFailure("E2EE message arrived before WebSocket open")
                    }
                    Phase.AWAITING_READY -> {
                        val acceptance =
                            try {
                                session.acceptReadyText(text)
                            } catch (_: Exception) {
                                null
                            }
                        when (acceptance) {
                            is OrcaReadyAcceptance.Accepted -> {
                                phase = Phase.AWAITING_AUTH
                                stateUpdates += OrcaConnectionState.AUTHENTICATING to null
                                val authFrame =
                                    try {
                                        session.sealAuth(pairing.deviceToken, authClientCapabilities)
                                    } catch (_: OrcaProtocolException) {
                                        failure = protocolFailure("Failed to create E2EE v2 authentication frame")
                                        null
                                    } catch (_: OrcaCryptoException) {
                                        failure = protocolFailure("E2EE v2 crypto failure")
                                        null
                                    }
                                if (authFrame != null) {
                                    val sent =
                                        try {
                                            webSocket.send(authFrame)
                                        } catch (_: Exception) {
                                            false
                                        }
                                    if (!sent) {
                                        failure =
                                            FailureSpec(
                                                OrcaRpcErrors.disconnected("Failed to send E2EE v2 authentication"),
                                                closeCode = 1002,
                                                closeReason = "send failed",
                                                state = OrcaConnectionState.FAILED,
                                            )
                                    } else {
                                        logEvent = "connect.authenticating"
                                    }
                                }
                            }
                            is OrcaReadyAcceptance.Rejected -> {
                                failure = readyFailureSpec(acceptance)
                            }
                            null -> {
                                failure = protocolFailure("E2EE v2 ready processing failed")
                            }
                        }
                    }
                    Phase.AWAITING_AUTH -> {
                        val plaintext =
                            try {
                                session.openText(text)
                            } catch (_: Exception) {
                                null
                            }
                        if (plaintext == null) {
                            failure =
                                FailureSpec(
                                    OrcaRpcErrors.protocol("E2EE v2 authentication frame could not be decrypted"),
                                    closeCode = 4003,
                                    closeReason = "decrypt failed",
                                    state = OrcaConnectionState.FAILED,
                                )
                        } else {
                            when (val reply = session.classifyAuthReply(plaintext)) {
                                OrcaAuthReply.Authenticated -> {
                                    val transcriptHash = session.transcriptHashB64
                                    if (transcriptHash == null) {
                                        failure = protocolFailure("E2EE v2 transcript hash is unavailable")
                                    } else {
                                        val info =
                                            OrcaConnectionInfo(
                                                endpoint = endpoint,
                                                hostPublicKeyB64 = pairing.publicKeyB64,
                                                transcriptHashB64 = transcriptHash,
                                                pairedDeviceId = pairing.pairedDeviceId,
                                                scope = pairing.scope,
                                                authenticatedAtMillis = System.currentTimeMillis(),
                                                cipher = session.selectedCipher,
                                            )
                                        phase = Phase.CONNECTED
                                        stateUpdates += OrcaConnectionState.CONNECTED to info
                                        effects += { authenticated.complete(RuntimeResult.Success(info)) }
                                        logEvent = "connect.authenticated"
                                    }
                                }
                                is OrcaAuthReply.Rejected -> {
                                    val rejectedAsAuth =
                                        reply.type == OrcaE2eeV2Contract.TYPE_ERROR || reply.errorCode in AUTH_REJECT_CODES
                                    if (rejectedAsAuth) {
                                        val detail = buildString {
                                            append("Orca E2EE authentication rejected")
                                            if (!reply.type.isNullOrEmpty()) append(" (").append(scrubServerText(reply.type)).append(")")
                                            if (!reply.errorCode.isNullOrEmpty()) {
                                                append(" code=").append(OrcaRpcErrors.sanitizeCode(scrubServerText(reply.errorCode)))
                                            }
                                        }
                                        failure =
                                            FailureSpec(
                                                OrcaRpcErrors.unauthorized(detail),
                                                closeCode = 4001,
                                                closeReason = "auth rejected",
                                                state = OrcaConnectionState.FAILED,
                                            )
                                    } else {
                                        failure = protocolFailure("Invalid E2EE v2 authenticated response")
                                    }
                                }
                                OrcaAuthReply.Invalid -> {
                                    failure = protocolFailure("Invalid E2EE v2 authenticated response")
                                }
                            }
                        }
                    }
                    Phase.CONNECTED -> {
                        failure = processAuthenticatedTextLocked(text, effects)
                    }
                    Phase.TERMINATED -> Unit
                }
            }
            for ((state, info) in stateUpdates) {
                updateConnectionState(this, state, info)
            }
            logEvent?.let { log(OrcaRpcLogLevel.INFO, it) }
            for (effect in effects) {
                try {
                    effect()
                } catch (_: Exception) {
                    // Effects complete deferreds / deliver to guarded listeners; never crash the reader.
                }
            }
            failure?.let { terminate(it, closeSocket = true) }
        }

        override fun onMessage(
            webSocket: WebSocket,
            bytes: ByteString,
        ) {
            var opened: ByteArray? = null
            var failure: FailureSpec? = null
            synchronized(this) {
                if (terminated) return
                if (phase != Phase.CONNECTED) {
                    failure = protocolFailure("Unexpected binary WebSocket frame")
                } else {
                    opened =
                        try {
                            session.openBinary(bytes.toByteArray())
                        } catch (_: Exception) {
                            null
                        }
                    if (opened == null) {
                        failure = protocolFailure("E2EE v2 binary frame could not be decrypted")
                    }
                }
            }
            opened?.let { dispatchBinaryFrame(it) }
            failure?.let { terminate(it, closeSocket = true) }
        }

        override fun onClosing(
            webSocket: WebSocket,
            code: Int,
            reason: String,
        ) {
            try {
                webSocket.close(1000, null)
            } catch (_: Exception) {
                // Already closing.
            }
        }

        override fun onClosed(
            webSocket: WebSocket,
            code: Int,
            reason: String,
        ) {
            val spec = synchronized(this) {
                if (terminated) return
                when (phase) {
                    Phase.CONNECTED ->
                        FailureSpec(
                            OrcaRpcErrors.disconnected("Orca connection closed by host (code=$code)"),
                            closeCode = null,
                            closeReason = null,
                            state = OrcaConnectionState.DISCONNECTED,
                        )
                    Phase.AWAITING_READY, Phase.AWAITING_AUTH ->
                        when {
                            code == 4001 ->
                                FailureSpec(
                                    OrcaRpcErrors.unauthorized("Orca E2EE authentication rejected"),
                                    closeCode = null,
                                    closeReason = null,
                                    state = OrcaConnectionState.FAILED,
                                )
                            code == 4002 || reason.contains("timeout", ignoreCase = true) ->
                                FailureSpec(
                                    OrcaRpcErrors.timeout("Orca E2EE handshake timed out"),
                                    closeCode = null,
                                    closeReason = null,
                                    state = OrcaConnectionState.FAILED,
                                )
                            code == 4003 || reason.contains("decrypt", ignoreCase = true) ->
                                FailureSpec(
                                    OrcaRpcErrors.protocol("E2EE v2 decryption failed"),
                                    closeCode = null,
                                    closeReason = null,
                                    state = OrcaConnectionState.FAILED,
                                )
                            else ->
                                FailureSpec(
                                    OrcaRpcErrors.disconnected("Orca connection closed during E2EE handshake (code=$code)"),
                                    closeCode = null,
                                    closeReason = null,
                                    state = OrcaConnectionState.FAILED,
                                )
                        }
                    else ->
                        FailureSpec(
                            OrcaRpcErrors.disconnected("Orca connection closed (code=$code)"),
                            closeCode = null,
                            closeReason = null,
                            state = OrcaConnectionState.DISCONNECTED,
                        )
                }
            }
            terminate(spec, closeSocket = false)
        }

        override fun onFailure(
            webSocket: WebSocket,
            t: Throwable,
            response: Response?,
        ) {
            val timedOut = t is SocketTimeoutException || t.message?.contains("timeout", ignoreCase = true) == true
            val error =
                if (timedOut) {
                    OrcaRpcErrors.timeout("Orca connection timed out")
                } else {
                    OrcaRpcErrors.disconnected("Orca WebSocket failure (${t.javaClass.simpleName})")
                }
            val phaseWasConnected = synchronized(this) {
                if (terminated) return
                phase == Phase.CONNECTED
            }
            terminate(
                FailureSpec(
                    error,
                    closeCode = null,
                    closeReason = null,
                    state = if (phaseWasConnected) OrcaConnectionState.DISCONNECTED else OrcaConnectionState.FAILED,
                ),
                closeSocket = false,
            )
        }

        suspend fun request(
            method: String,
            params: JsonElement,
            timeoutMillis: Long,
            id: String,
        ): RuntimeResult<JsonElement> {
            val deferred = CompletableDeferred<RuntimeResult<JsonElement>>()
            val pending = PendingRequest(id, method, deferred)
            var notConnected = false
            var sendError: RuntimeCallError? = null
            synchronized(this) {
                if (terminated || phase != Phase.CONNECTED) {
                    notConnected = true
                } else {
                    pendingRequests[id] = pending
                    sendError = trySendRequestLocked(id, method, params)
                    if (sendError != null) pendingRequests.remove(id)
                }
            }
            if (notConnected) {
                return RuntimeResult.Failure(OrcaRpcErrors.disconnected("Orca RPC client is not connected"))
            }
            val immediateError = sendError
            if (immediateError != null) {
                terminate(
                    FailureSpec(immediateError, 1002, "send failed", stateForFailure(immediateError)),
                    closeSocket = true,
                )
                return RuntimeResult.Failure(immediateError)
            }

            val result =
                try {
                    withTimeoutOrNull(timeoutMillis) { deferred.await() }
                } catch (e: CancellationException) {
                    synchronized(this) {
                        if (pendingRequests[id] === pending) pendingRequests.remove(id)
                    }
                    throw e
                }
            if (result == null) {
                synchronized(this) {
                    if (pendingRequests[id] === pending) pendingRequests.remove(id)
                }
                return RuntimeResult.Failure(OrcaRpcErrors.timeout("Orca RPC request timed out: ${OrcaRpcErrors.safeText(method, 128)}"))
            }
            return result
        }

        fun subscribe(
            method: String,
            params: JsonElement,
            onEvent: (JsonElement) -> Unit,
            explicitUnsubscribeMethod: String?,
            resolvedUnsubscribeMethod: String?,
            id: String,
        ): SubscriptionHandle {
            lateinit var handle: SubscriptionHandle
            handle =
                SubscriptionHandle(
                    id = id,
                    method = method,
                    unsubscribeMethod = resolvedUnsubscribeMethod,
                    initialClosed = false,
                    initialError = null,
                    onClose = { closeSubscription(handle) },
                )
            val entry =
                SubscriptionEntry(
                    id = id,
                    method = method,
                    params = params,
                    onEvent = onEvent,
                    explicitUnsubscribeMethod = explicitUnsubscribeMethod,
                    resolvedUnsubscribeMethod = resolvedUnsubscribeMethod,
                    handle = handle,
                    waitForSubscriptionId =
                        explicitUnsubscribeMethod == null &&
                            method == "accounts.subscribe" &&
                            resolvedUnsubscribeMethod == "accounts.unsubscribe",
                )
            var notConnected = false
            var sendError: RuntimeCallError? = null
            synchronized(this) {
                if (terminated || phase != Phase.CONNECTED) {
                    notConnected = true
                } else {
                    subscriptions[id] = entry
                    sendError = trySendRequestLocked(id, method, params)
                    if (sendError != null) subscriptions.remove(id)
                }
            }
            if (notConnected) {
                val error = OrcaRpcErrors.disconnected("Orca RPC client is not connected")
                failSubscriptionHandle(handle, onEvent, error)
                return handle
            }
            val immediateError = sendError
            if (immediateError != null) {
                failSubscriptionHandle(handle, onEvent, immediateError)
                terminate(
                    FailureSpec(immediateError, 1002, "send failed", stateForFailure(immediateError)),
                    closeSocket = true,
                )
                return handle
            }
            return handle
        }

        fun sendBinary(payload: ByteArray): RuntimeResult<Unit> {
            var notConnected = false
            var sealed: ByteArray? = null
            var sealingError: RuntimeCallError? = null
            synchronized(this) {
                if (terminated || phase != Phase.CONNECTED) {
                    notConnected = true
                } else {
                    try {
                        sealed = session.sealBinary(payload)
                    } catch (_: OrcaProtocolException) {
                        sealingError = OrcaRpcErrors.protocol("E2EE v2 binary frame sealing failed")
                    } catch (_: OrcaCryptoException) {
                        sealingError = OrcaRpcErrors.protocol("E2EE v2 binary frame sealing failed")
                    } catch (_: Exception) {
                        sealingError = OrcaRpcErrors.protocol("E2EE v2 binary frame sealing failed")
                    }
                }
            }
            if (notConnected) {
                return RuntimeResult.Failure(OrcaRpcErrors.disconnected("Orca RPC client is not connected"))
            }
            sealingError?.let { return RuntimeResult.Failure(it) }
            val frame = sealed ?: return RuntimeResult.Failure(
                OrcaRpcErrors.protocol("E2EE v2 binary frame sealing failed"),
            )
            val socket = webSocket
                ?: return RuntimeResult.Failure(OrcaRpcErrors.disconnected("Orca WebSocket is not open"))
            val sent =
                try {
                    socket.send(frame.toByteString())
                } catch (_: Exception) {
                    false
                }
            if (!sent) {
                val error = OrcaRpcErrors.disconnected("Failed to send Orca binary frame")
                terminate(
                    FailureSpec(error, 1002, "send failed", OrcaConnectionState.DISCONNECTED),
                    closeSocket = true,
                )
                return RuntimeResult.Failure(error)
            }
            return RuntimeResult.Success(Unit)
        }

        fun closeSubscription(handle: SubscriptionHandle) {
            var sendError: RuntimeCallError? = null
            synchronized(this) {
                val entry = subscriptions[handle.id]
                if (entry == null) {
                    handle.markClosedInternal(handle.error)
                    return
                }
                if (entry.cancelled) {
                    handle.markClosedInternal(entry.handle.error)
                    return
                }
                entry.cancelled = true
                if (entry.resolvedUnsubscribeMethod == null) {
                    subscriptions.remove(entry.id)
                    handle.markClosedInternal(null)
                    return
                }
                if (entry.waitForSubscriptionId && entry.subscriptionId == null) {
                    // Keep the cancelled entry until the ready result names the host subscription id.
                    handle.markClosedInternal(null)
                    return
                }
                sendError = sendUnsubscribeLocked(entry)
                subscriptions.remove(entry.id)
                handle.markClosedInternal(null)
            }
            sendError?.let { error ->
                terminate(
                    FailureSpec(error, 1002, "unsubscribe send failed", stateForFailure(error)),
                    closeSocket = true,
                )
            }
        }

        fun closeByClient() {
            terminate(
                FailureSpec(
                    OrcaRpcErrors.disconnected("Orca RPC client closed"),
                    closeCode = 1000,
                    closeReason = "client closed",
                    state = OrcaConnectionState.CLOSED,
                ),
                closeSocket = true,
            )
        }

        fun failHandshakeTimeout(error: RuntimeCallError) {
            val canFail = synchronized(this) { !terminated && phase != Phase.CONNECTED }
            if (canFail) {
                terminate(
                    FailureSpec(error, 1002, "handshake timeout", OrcaConnectionState.FAILED),
                    closeSocket = true,
                )
            }
        }

        fun failFromClient(error: RuntimeCallError) {
            if (synchronized(this) { terminated }) return
            terminate(
                FailureSpec(error, 1000, "cancelled", OrcaConnectionState.DISCONNECTED),
                closeSocket = true,
            )
        }

        fun terminate(
            spec: FailureSpec,
            closeSocket: Boolean,
        ) {
            val pendingToFail: List<PendingRequest>
            val subscriptionsToFail: List<SubscriptionEntry>
            val socket: WebSocket?
            val authDeferred: CompletableDeferred<RuntimeResult<OrcaConnectionInfo>>
            synchronized(this) {
                if (terminated) return
                terminated = true
                phase = Phase.TERMINATED
                pendingToFail = pendingRequests.values.toList()
                pendingRequests.clear()
                subscriptionsToFail = subscriptions.values.toList()
                subscriptions.clear()
                socket = webSocket
                authDeferred = authenticated
                session.dispose()
            }
            detachAndPublish(this, spec.state, spec.failure)
            if (closeSocket && socket != null) {
                try {
                    val code = spec.closeCode ?: 1000
                    socket.close(code, spec.closeReason)
                } catch (_: Exception) {
                    // Socket may already be closed.
                }
            }
            authDeferred.complete(RuntimeResult.Failure(spec.failure))
            for (pending in pendingToFail) {
                pending.deferred.complete(RuntimeResult.Failure(spec.failure))
            }
            for (subscription in subscriptionsToFail) {
                subscription.notifyFailure(spec.failure)
            }
        }

        private fun processAuthenticatedTextLocked(
            text: String,
            effects: MutableList<() -> Unit>,
        ): FailureSpec? {
            val plaintext =
                try {
                    session.openText(text)
                } catch (_: Exception) {
                    null
                } ?: return protocolFailure("E2EE v2 frame could not be decrypted")
            val parsed =
                try {
                    Json.parseToJsonElement(plaintext)
                } catch (_: Exception) {
                    return protocolFailure("Invalid RPC JSON payload")
                }
            val obj = parsed as? JsonObject ?: return protocolFailure("Invalid RPC JSON frame")

            if (obj.containsKey("_keepalive")) {
                val keepalive = jsonBoolean(obj["_keepalive"])
                if (keepalive != true) return protocolFailure("Invalid keepalive frame")
                return null
            }

            val id = jsonString(obj["id"]) ?: return protocolFailure("RPC frame is missing a string id")
            val ok = jsonBoolean(obj["ok"]) ?: return protocolFailure("RPC frame has invalid ok")

            if (ok) {
                if (!obj.containsKey("result")) return protocolFailure("RPC success frame is missing result")
                val result = obj.getValue("result")
                val subscription = subscriptions[id]
                if (subscription != null) {
                    val resultObject = result as? JsonObject
                    val subscriptionId = jsonString(resultObject?.get("subscriptionId"))
                    if (subscriptionId != null) {
                        subscription.subscriptionId = subscriptionId
                        subscription.handle.setSubscriptionIdInternal(subscriptionId)
                    }
                    val resultType = jsonString(resultObject?.get("type"))
                    if (subscription.cancelled) {
                        if (resultType == "end") {
                            subscriptions.remove(id)
                            subscription.handle.markClosedInternal(null)
                        } else if (subscription.waitForSubscriptionId && subscription.subscriptionId != null) {
                            val sendError = sendUnsubscribeLocked(subscription)
                            subscriptions.remove(id)
                            subscription.handle.markClosedInternal(null)
                            if (sendError != null) {
                                return FailureSpec(sendError, 1002, "unsubscribe send failed", stateForFailure(sendError))
                            }
                        }
                        return null
                    }
                    if (resultType == "end") {
                        subscriptions.remove(id)
                        subscription.handle.markClosedInternal(null)
                        effects += { subscription.invoke(result) }
                        return null
                    }
                    effects += { subscription.invoke(result) }
                    return null
                }
                val pending = pendingRequests.remove(id)
                if (pending != null) {
                    effects += { pending.deferred.complete(RuntimeResult.Success(result)) }
                }
                // Unknown ids are late/ignored responses (for example to an unsubscribe).
                return null
            }

            val errorObject = obj["error"] as? JsonObject ?: return protocolFailure("RPC failure frame is missing error")
            val code = jsonString(errorObject["code"]) ?: return protocolFailure("RPC failure frame is missing error.code")
            val message = jsonString(errorObject["message"]) ?: return protocolFailure("RPC failure frame is missing error.message")
            val data = errorObject["data"]
            val subscription = subscriptions[id]
            if (subscription != null) {
                val mapped = mapServerRpcError(code, message, subscription.method, pairing.deviceToken)
                subscriptions.remove(id)
                subscription.handle.markClosedInternal(mapped)
                if (!subscription.cancelled) {
                    effects += {
                        subscription.invoke(
                            OrcaRpcErrors.subscriptionErrorFrame(
                                mapped,
                                scrubServerText(code),
                                scrubServerText(message),
                                data?.let { scrubJsonElement(it) },
                            ),
                        )
                    }
                }
                if (code == "unauthorized") {
                    return FailureSpec(mapped, 4001, "unauthorized", OrcaConnectionState.FAILED)
                }
                return null
            }
            val pending = pendingRequests[id]
            if (pending != null) {
                val mapped = mapServerRpcError(code, message, pending.method, pairing.deviceToken)
                if (code == "unauthorized") {
                    // terminate() fails this and every other pending request with the mapped error.
                    return FailureSpec(mapped, 4001, "unauthorized", OrcaConnectionState.FAILED)
                }
                pendingRequests.remove(id)
                effects += { pending.deferred.complete(RuntimeResult.Failure(mapped)) }
                return null
            }
            // Unknown id: valid error envelope for a request we no longer await. An unauthorized
            // refusal still means the socket credential is no longer valid, matching upstream
            // DirectRpcClient.handleRpcResponse, so close the connection.
            if (code == "unauthorized") {
                val mapped = mapServerRpcError(code, message, "unknown", pairing.deviceToken)
                return FailureSpec(mapped, 4001, "unauthorized", OrcaConnectionState.FAILED)
            }
            return null
        }

        private fun trySendRequestLocked(
            id: String,
            method: String,
            params: JsonElement,
        ): RuntimeCallError? {
            val requestJson =
                try {
                    buildJsonObject {
                        put("id", id)
                        put("method", method)
                        put("params", params)
                    }.toString()
                } catch (_: Exception) {
                    return OrcaRpcErrors.invalidRequest("Could not serialize Orca RPC request")
                }
            val sealed =
                try {
                    session.sealText(requestJson)
                } catch (_: OrcaProtocolException) {
                    return OrcaRpcErrors.protocol("E2EE v2 frame sealing failed")
                } catch (_: OrcaCryptoException) {
                    return OrcaRpcErrors.protocol("E2EE v2 crypto failure")
                } catch (_: Exception) {
                    return OrcaRpcErrors.protocol("E2EE v2 frame sealing failed")
                }
            val socket = webSocket ?: return OrcaRpcErrors.disconnected("Orca WebSocket is not open")
            val sent =
                try {
                    socket.send(sealed)
                } catch (_: Exception) {
                    false
                }
            return if (sent) null else OrcaRpcErrors.disconnected("Failed to send Orca RPC frame")
        }

        private fun sendUnsubscribeLocked(entry: SubscriptionEntry): RuntimeCallError? {
            val method = entry.resolvedUnsubscribeMethod ?: return null
            val params = buildUnsubscribeParams(entry)
            val unsubscribeId = nextRequestId()
            return trySendRequestLocked(unsubscribeId, method, params)
        }

        private fun buildUnsubscribeParams(entry: SubscriptionEntry): JsonObject {
            val base = entry.params as? JsonObject
            return when {
                entry.explicitUnsubscribeMethod != null ->
                    buildJsonObject {
                        base?.forEach { (key, value) -> if (key != "subscriptionId") put(key, value) }
                        put("subscriptionId", entry.subscriptionId ?: entry.id)
                    }
                entry.method == "accounts.subscribe" ->
                    buildJsonObject {
                        put("subscriptionId", entry.subscriptionId ?: entry.id)
                    }
                entry.method == "session.tabs.subscribe" ->
                    buildJsonObject {
                        base?.forEach { (key, value) -> if (key != "subscriptionId") put(key, value) }
                        put("subscriptionId", entry.id)
                    }
                entry.method == "session.tabs.subscribeAll" ->
                    buildJsonObject {
                        put("subscriptionId", entry.id)
                    }
                entry.method == "agentSession.subscribe" ->
                    buildJsonObject {
                        val sessionId = jsonString(base?.get("sessionId"))
                        if (sessionId != null) put("sessionId", sessionId)
                        put("subscriptionId", entry.id)
                    }
                else ->
                    buildJsonObject {
                        base?.forEach { (key, value) -> if (key != "subscriptionId") put(key, value) }
                        put("subscriptionId", entry.subscriptionId ?: entry.id)
                    }
            }
        }

        private fun scrubServerText(value: String): String {
            val token = pairing.deviceToken
            val replaced = if (token.isNotEmpty()) value.replace(token, "<redacted>") else value
            return OrcaRpcErrors.safeText(replaced)
        }

        private fun scrubJsonElement(element: JsonElement): JsonElement =
            when (element) {
                is JsonObject -> JsonObject(element.mapValues { (_, value) -> scrubJsonElement(value) })
                is JsonArray -> JsonArray(element.map { scrubJsonElement(it) })
                is JsonPrimitive ->
                    if (element is JsonNull || !element.isString) {
                        element
                    } else {
                        JsonPrimitive(scrubServerText(element.content))
                    }
                else -> element
            }

        private fun readyFailureSpec(rejected: OrcaReadyAcceptance.Rejected): FailureSpec =
            when (rejected.failure) {
                OrcaReadyFailure.HOST_KEY_MISMATCH ->
                    protocolFailure(OrcaE2eeV2Contract.HOST_KEY_MISMATCH_MESSAGE)
                OrcaReadyFailure.UNSUPPORTED_CIPHER ->
                    protocolFailure("Unsupported E2EE v2 cipher selection")
                OrcaReadyFailure.INVALID_READY, OrcaReadyFailure.ALREADY_READY ->
                    protocolFailure("Invalid E2EE v2 ready frame")
            }

        private fun protocolFailure(detail: String): FailureSpec =
            FailureSpec(
                OrcaRpcErrors.protocol(detail),
                closeCode = 1002,
                closeReason = "protocol error",
                state = OrcaConnectionState.FAILED,
            )

        private fun stateForFailure(error: RuntimeCallError): OrcaConnectionState =
            if (OrcaRpcErrors.kindOf(error) == OrcaRpcFailureKind.DISCONNECTED) {
                OrcaConnectionState.DISCONNECTED
            } else {
                OrcaConnectionState.FAILED
            }

        private fun failSubscriptionHandle(
            handle: SubscriptionHandle,
            onEvent: (JsonElement) -> Unit,
            error: RuntimeCallError,
        ) {
            handle.markClosedInternal(error)
            invokeSubscriptionListener(onEvent, OrcaRpcErrors.subscriptionErrorFrame(error))
        }
    }

    private class SubscriptionEntry(
        val id: String,
        val method: String,
        val params: JsonElement,
        val onEvent: (JsonElement) -> Unit,
        val explicitUnsubscribeMethod: String?,
        val resolvedUnsubscribeMethod: String?,
        val handle: SubscriptionHandle,
        val waitForSubscriptionId: Boolean,
    ) {
        var cancelled: Boolean = false
        var subscriptionId: String? = null

        fun invoke(result: JsonElement) {
            try {
                onEvent(result)
            } catch (_: Exception) {
                // A subscriber callback must never take down the WebSocket reader.
            }
        }

        fun notifyFailure(error: RuntimeCallError) {
            handle.markClosedInternal(error)
            if (!cancelled) {
                invoke(OrcaRpcErrors.subscriptionErrorFrame(error))
            }
        }
    }

    companion object {
        const val DEFAULT_REQUEST_TIMEOUT_MS = 10_000L
        const val MAX_HANDSHAKE_TIMEOUT_MS = 10_000L

        private val AUTH_REJECT_CODES =
            setOf("unauthorized", "bad_auth", "device_revoked", "registry_unavailable", "bad_proof")

        private fun createDefaultOkHttpClient(): OkHttpClient =
            OkHttpClient
                .Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .build()

        private fun jsonString(element: JsonElement?): String? =
            (element as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content

        private fun jsonBoolean(element: JsonElement?): Boolean? {
            val primitive = element as? JsonPrimitive ?: return null
            if (primitive is JsonNull || primitive.isString) return null
            return primitive.content.toBooleanStrictOrNull()
        }

        private fun mapServerRpcError(
            code: String,
            message: String,
            method: String,
            secret: String,
        ): RuntimeCallError {
            fun scrub(value: String): String {
                val replaced = if (secret.isNotEmpty()) value.replace(secret, "<redacted>") else value
                return OrcaRpcErrors.safeText(replaced)
            }
            val safeCode = OrcaRpcErrors.sanitizeCode(scrub(code))
            val safeMessage = scrub(message)
            return when (safeCode) {
                "unauthorized" ->
                    OrcaRpcErrors.unauthorized(
                        if (safeMessage.isEmpty()) "Orca RPC request unauthorized" else "Orca RPC request unauthorized: $safeMessage",
                    )
                "method_not_found", "not_supported", "unsupported_method" ->
                    OrcaRpcErrors.notSupported(method, "Orca host does not support method")
                "invalid_argument", "invalid_request", "bad_request" ->
                    OrcaRpcErrors.invalidRequest("Orca host rejected request ($safeCode): $safeMessage")
                else -> OrcaRpcErrors.serverError(safeCode, safeMessage)
            }
        }
    }
}

/**
 * Default subscription unsubscribe mapping derived from upstream
 * `src/shared/remote-runtime/relay/client/relay-stream-unsubscribe.ts` and
 * `remote-runtime-shared-control-protocol.ts`. `agentSession.subscribeStatus` has no server-side
 * unsubscribe method and returns null unless the caller supplies `unsubscribeMethod`.
 */
internal fun resolveUnsubscribeMethod(
    method: String,
    explicit: String?,
): String? {
    if (explicit != null) return explicit.takeIf { OrcaMethodAllowlist.isValidMethodName(it) }
    return when (method) {
        "accounts.subscribe" -> "accounts.unsubscribe"
        "session.tabs.subscribe" -> "session.tabs.unsubscribe"
        "session.tabs.subscribeAll" -> "session.tabs.unsubscribeAll"
        "agentSession.subscribe" -> "agentSession.unsubscribe"
        "orchestration.workerApprovalsSubscribe" -> "orchestration.workerApprovalsUnsubscribe"
        "nativeChat.subscribe" -> "nativeChat.unsubscribe"
        "browser.screencast" -> "browser.screencast.unsubscribe"
        "notifications.subscribe" -> "notifications.unsubscribe"
        "runtime.clientEvents.subscribe" -> "runtime.clientEvents.unsubscribe"
        else -> if (method.endsWith(".subscribe")) method.removeSuffix(".subscribe") + ".unsubscribe" else null
    }
}
