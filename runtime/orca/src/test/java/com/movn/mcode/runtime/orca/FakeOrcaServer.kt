package com.movn.mcode.runtime.orca

import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicReference
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString

/**
 * In-process fake Orca desktop speaking real E2EE v2 frames (via [TestOrcaCrypto]) on a
 * MockWebServer WebSocket upgrade. It performs the server side of the handshake and lets each
 * test script responses per request.
 */
class FakeOrcaServer(
    val expectedToken: String,
    val crypto: OrcaCrypto = TestOrcaCrypto(),
    val desktopKeyPair: OrcaKeyPair = TestOrcaCrypto.keyPairFromSecret(ByteArray(32) { 1 }),
    val desktopNonce: ByteArray = ByteArray(32) { 4 },
) : WebSocketListener() {
    enum class HandshakeMode {
        NORMAL,
        HOST_KEY_MISMATCH,
        INVALID_READY_JSON,
        WRONG_NONCE_ECHO,
        NO_READY,
        CLOSE_4001_ON_OPEN,
    }

    enum class AuthMode {
        NORMAL,
        REJECT_WITH_E2EE_ERROR,
        SEND_GARBAGE,
        CLOSE_4001_AFTER_READY,
        MALFORMED_ACK,
    }

    private enum class Stage { AWAITING_HELLO, AWAITING_AUTH, READY }

    @Volatile
    var handshakeMode: HandshakeMode = HandshakeMode.NORMAL

    @Volatile
    var authMode: AuthMode = AuthMode.NORMAL

    /** Cipher the fake desktop selects when the client offers `capabilities.ciphers`. */
    @Volatile
    var cipherSelection: String? = null

    @Volatile
    var respond: (FakeConnection, JsonObject) -> Unit = { connection, request ->
        val id = (request["id"] as? JsonPrimitive)?.content ?: "unknown"
        connection.sendOk(id, buildJsonObject { put("runtimeId", "rt-1") })
    }

    @Volatile
    var connection: FakeConnection? = null

    val helloText = AtomicReference<String?>(null)
    val authJson = AtomicReference<JsonObject?>(null)
    val authClientCapabilities = AtomicReference<List<String>?>(null)
    val receivedRequests = CopyOnWriteArrayList<JsonObject>()
    val receivedBinaryFrames = CopyOnWriteArrayList<ByteArray>()
    val events = CopyOnWriteArrayList<String>()
    val opened = CountDownLatch(1)

    val receivedMethods: List<String>
        get() =
            receivedRequests.mapNotNull { request ->
                (request["method"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            }

    val desktopPublicKeyB64: String = Base64.getEncoder().encodeToString(desktopKeyPair.publicKey())

    override fun onOpen(
        webSocket: WebSocket,
        response: Response,
    ) {
        connection = FakeConnection(webSocket)
        opened.countDown()
        events += "open"
    }

    override fun onMessage(
        webSocket: WebSocket,
        text: String,
    ) {
        connection?.handleText(text)
    }

    override fun onMessage(
        webSocket: WebSocket,
        bytes: ByteString,
    ) {
        connection?.handleBinary(bytes.toByteArray())
    }

    override fun onClosing(
        webSocket: WebSocket,
        code: Int,
        reason: String,
    ) {
        try {
            webSocket.close(1000, null)
        } catch (_: Exception) {
            // already closing
        }
    }

    override fun onClosed(
        webSocket: WebSocket,
        code: Int,
        reason: String,
    ) {
        events += "closed:$code:$reason"
    }

    override fun onFailure(
        webSocket: WebSocket,
        t: Throwable,
        response: Response?,
    ) {
        events += "failure:${t.javaClass.simpleName}"
    }

    inner class FakeConnection(
        private val socket: WebSocket,
    ) {
        private val lock = Any()
        private var stage = Stage.AWAITING_HELLO
        private var schedule: OrcaE2eeV2KeySchedule? = null
        private var negotiatedCipher: String = OrcaE2eeV2Contract.CIPHER_XSALSA20_POLY1305
        private var inboundCounter = 0uL
        private var outboundCounter = 0uL

        fun handleText(text: String) {
            var requestToDispatch: JsonObject? = null
            synchronized(lock) {
                when (stage) {
                    Stage.AWAITING_HELLO -> handleHelloLocked(text)
                    Stage.AWAITING_AUTH -> handleAuthLocked(text)
                    Stage.READY -> {
                        val openedText = openClientTextLocked(text)
                        if (openedText == null) {
                            serverEvents("decrypt-failed")
                            return
                        }
                        val parsed =
                            try {
                                Json.parseToJsonElement(openedText) as? JsonObject
                            } catch (_: Exception) {
                                null
                            }
                        if (parsed == null) {
                            serverEvents("bad-request-json")
                            return
                        }
                        receivedRequests += parsed
                        requestToDispatch = parsed
                    }
                }
            }
            requestToDispatch?.let { request -> respond(this, request) }
        }

        fun handleBinary(bytes: ByteArray) {
            if (stage != Stage.READY) {
                serverEvents("binary-before-ready:${bytes.size}")
                return
            }
            val currentSchedule = schedule ?: return
            val plaintext =
                synchronized(lock) {
                    OrcaE2eeV2Framing.open(
                        frame = bytes,
                        key = currentSchedule.mobileToDesktopKey,
                        sessionId = currentSchedule.sessionId,
                        direction = OrcaFrameDirection.MOBILE_TO_DESKTOP,
                        payloadKind = OrcaPayloadKind.BINARY,
                        expectedCounter = inboundCounter,
                        crypto = crypto,
                        cipher = negotiatedCipher,
                    )?.also { inboundCounter++ }
                }
            if (plaintext == null) {
                serverEvents("binary-decrypt-failed")
                return
            }
            receivedBinaryFrames += plaintext
            serverEvents("binary:${plaintext.size}")
        }

        private fun handleHelloLocked(text: String) {
            helloText.set(text)
            val hello =
                try {
                    Json.parseToJsonElement(text) as? JsonObject
                } catch (_: Exception) {
                    null
                }
            if (hello == null) {
                serverEvents("bad-hello")
                return
            }
            when (handshakeMode) {
                HandshakeMode.NO_READY -> {
                    serverEvents("no-ready")
                    return
                }
                HandshakeMode.CLOSE_4001_ON_OPEN -> {
                    serverEvents("close-on-open")
                    socket.close(4001, "Unauthorized")
                    return
                }
                else -> Unit
            }
            val context = hello["context"] as? JsonObject ?: return
            val clientNonceB64 = hello.string("clientNonceB64") ?: return
            val readyDesktopKey =
                if (handshakeMode == HandshakeMode.HOST_KEY_MISMATCH) {
                    Base64.getEncoder().encodeToString(ByteArray(32) { 9 })
                } else {
                    desktopPublicKeyB64
                }
            val readyNonceEcho =
                if (handshakeMode == HandshakeMode.WRONG_NONCE_ECHO) {
                    Base64.getEncoder().encodeToString(ByteArray(32) { 8 })
                } else {
                    clientNonceB64
                }
            val capabilities = hello["capabilities"] as? JsonObject
            val offeredCiphers =
                (capabilities?.get("ciphers") as? JsonArray)?.mapNotNull { element ->
                    (element as? JsonPrimitive)?.takeIf { it.isString }?.content
                }
            val chosenCipher =
                if (offeredCiphers == null) {
                    null
                } else {
                    val desired =
                        cipherSelection
                            ?: offeredCiphers.firstOrNull { it == OrcaE2eeV2Contract.CIPHER_XSALSA20_POLY1305 }
                            ?: offeredCiphers.firstOrNull()
                            ?: return
                    if (desired !in offeredCiphers) return
                    desired
                }
            val ready =
                buildJsonObject {
                    put("type", "e2ee_ready")
                    put("v", 2)
                    put("desktopPublicKeyB64", readyDesktopKey)
                    put("clientNonceB64", readyNonceEcho)
                    put("desktopNonceB64", Base64.getEncoder().encodeToString(desktopNonce))
                    put(
                        "selection",
                        buildJsonObject {
                            put("framing", 2)
                            put(
                                "payloadKinds",
                                buildJsonArray {
                                    add("text")
                                    add("binary")
                                },
                            )
                            if (chosenCipher != null) put("cipher", chosenCipher)
                        },
                    )
                    put("context", context)
                }
            if (handshakeMode == HandshakeMode.INVALID_READY_JSON) {
                socket.send("{not-valid-json")
                serverEvents("invalid-ready-json")
                return
            }
            socket.send(ready.toString())
            serverEvents("ready-sent")
            val handshake = OrcaE2eeV2Contract.validateHandshake(hello, ready) ?: return
            negotiatedCipher = handshake.selectedCipher ?: OrcaE2eeV2Contract.CIPHER_XSALSA20_POLY1305
            val shared = crypto.sharedKey(desktopKeyPair.secretKey(), handshake.clientPublicKey)
            schedule =
                OrcaE2eeV2KeyDerivation.derive(
                    sharedSecret = shared,
                    transcript = OrcaE2eeV2Contract.encodeTranscript(handshake),
                    clientNonce = handshake.clientNonce,
                    desktopNonce = handshake.desktopNonce,
                )
            stage = Stage.AWAITING_AUTH
        }

        private fun handleAuthLocked(text: String) {
            val openedText = openClientTextLocked(text)
            if (openedText == null) {
                serverEvents("auth-decrypt-failed")
                return
            }
            val auth =
                try {
                    Json.parseToJsonElement(openedText) as? JsonObject
                } catch (_: Exception) {
                    null
                }
            if (auth == null) {
                serverEvents("bad-auth-json")
                return
            }
            authJson.set(auth)
            when (authMode) {
                AuthMode.CLOSE_4001_AFTER_READY -> {
                    serverEvents("close-after-ready")
                    socket.close(4001, "Unauthorized")
                    return
                }
                AuthMode.SEND_GARBAGE -> {
                    serverEvents("garbage-auth")
                    socket.send("garbage-not-a-frame")
                    return
                }
                AuthMode.REJECT_WITH_E2EE_ERROR -> {
                    sendSealedLocked("""{"type":"e2ee_error","error":{"code":"unauthorized"}}""")
                    serverEvents("auth-rejected")
                    socket.close(4001, "Unauthorized")
                    return
                }
                AuthMode.MALFORMED_ACK -> {
                    sendSealedLocked("""{"type":"e2ee_authenticated","v":2,"transcriptHashB64":"AAAA"}""")
                    serverEvents("malformed-ack")
                    return
                }
                AuthMode.NORMAL -> Unit
            }
            val currentSchedule = schedule ?: return
            val expectedHash = Base64.getEncoder().encodeToString(currentSchedule.transcriptHash)
            val baseKeys = setOf("type", "v", "transcriptHashB64", "deviceToken")
            val hasCapabilities = auth.containsKey("clientCapabilities")
            val keysValid = auth.keys == baseKeys || (hasCapabilities && auth.keys == baseKeys + "clientCapabilities")
            val capabilitiesValid =
                !hasCapabilities ||
                    (auth["clientCapabilities"] as? JsonArray)?.all { element ->
                        (element as? JsonPrimitive)?.takeIf { it.isString }?.content?.isNotBlank() == true
                    } == true
            val valid =
                keysValid &&
                    capabilitiesValid &&
                    auth.string("type") == "e2ee_auth" &&
                    auth.int("v") == 2 &&
                    auth.string("transcriptHashB64") == expectedHash &&
                    auth.string("deviceToken") == expectedToken
            if (valid && hasCapabilities) {
                authClientCapabilities.set(
                    (auth["clientCapabilities"] as JsonArray).map {
                        (it as JsonPrimitive).content
                    },
                )
            }
            if (!valid) {
                sendSealedLocked("""{"type":"e2ee_error","error":{"code":"unauthorized"}}""")
                serverEvents("auth-invalid")
                socket.close(4001, "Unauthorized")
                return
            }
            sendSealedLocked(
                """{"type":"e2ee_authenticated","v":2,"transcriptHashB64":"$expectedHash"}""",
            )
            stage = Stage.READY
            serverEvents("authenticated")
        }

        private fun openClientTextLocked(text: String): String? {
            val currentSchedule = schedule ?: return null
            val frame =
                try {
                    Base64.getDecoder().decode(text)
                } catch (_: Exception) {
                    return null
                }
            val plaintext =
                OrcaE2eeV2Framing.open(
                    frame = frame,
                    key = currentSchedule.mobileToDesktopKey,
                    sessionId = currentSchedule.sessionId,
                    direction = OrcaFrameDirection.MOBILE_TO_DESKTOP,
                    payloadKind = OrcaPayloadKind.TEXT,
                    expectedCounter = inboundCounter,
                    crypto = crypto,
                    cipher = negotiatedCipher,
                ) ?: return null
            inboundCounter++
            return String(plaintext, Charsets.UTF_8)
        }

        private fun sendSealedLocked(plaintext: String): Boolean =
            sendSealedBytesLocked(plaintext.toByteArray(Charsets.UTF_8), OrcaPayloadKind.TEXT)

        private fun sendSealedBytesLocked(
            payload: ByteArray,
            payloadKind: OrcaPayloadKind,
        ): Boolean {
            val currentSchedule = schedule ?: return false
            if (outboundCounter == ULong.MAX_VALUE) return false
            val frame =
                OrcaE2eeV2Framing.seal(
                    payload = payload,
                    key = currentSchedule.desktopToMobileKey,
                    sessionId = currentSchedule.sessionId,
                    direction = OrcaFrameDirection.DESKTOP_TO_MOBILE,
                    payloadKind = payloadKind,
                    counter = outboundCounter,
                    crypto = crypto,
                    cipher = negotiatedCipher,
                )
            outboundCounter++
            return try {
                if (payloadKind == OrcaPayloadKind.BINARY) {
                    socket.send(frame.toByteString())
                } else {
                    socket.send(Base64.getEncoder().encodeToString(frame))
                }
            } catch (_: Exception) {
                false
            }
        }

        fun sendBinary(payload: ByteArray): Boolean =
            synchronized(lock) { sendSealedBytesLocked(payload, OrcaPayloadKind.BINARY) }

        fun sendOk(
            id: String,
            result: JsonElement,
            streaming: Boolean = false,
        ): Boolean =
            synchronized(lock) {
                val envelope =
                    buildJsonObject {
                        put("id", id)
                        put("ok", true)
                        put("result", result)
                        if (streaming) put("streaming", true)
                    }.toString()
                sendSealedLocked(envelope)
            }

        fun sendError(
            id: String,
            code: String,
            message: String,
            data: JsonElement? = null,
        ): Boolean =
            synchronized(lock) {
                val envelope =
                    buildJsonObject {
                        put("id", id)
                        put("ok", false)
                        put(
                            "error",
                            buildJsonObject {
                                put("code", code)
                                put("message", message)
                                if (data != null) put("data", data)
                            },
                        )
                    }.toString()
                sendSealedLocked(envelope)
            }

        fun sendKeepalive(): Boolean =
            synchronized(lock) { sendSealedLocked("""{"_keepalive":true}""") }

        fun sendRawEncrypted(plaintext: String): Boolean =
            synchronized(lock) { sendSealedLocked(plaintext) }

        fun sendRawText(text: String): Boolean =
            synchronized(lock) {
                try {
                    socket.send(text)
                } catch (_: Exception) {
                    false
                }
            }

        fun sendRawBinary(bytes: ByteArray): Boolean =
            synchronized(lock) {
                try {
                    socket.send(bytes.toByteString())
                } catch (_: Exception) {
                    false
                }
            }

        fun close(
            code: Int,
            reason: String,
        ) {
            synchronized(lock) {
                try {
                    socket.close(code, reason)
                } catch (_: Exception) {
                    // already closed
                }
            }
        }

        private fun serverEvents(event: String) {
            this@FakeOrcaServer.events += event
        }
    }
}

internal fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content

internal fun JsonObject.int(key: String): Int? =
    (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull && !it.isString }?.content?.toIntOrNull()
