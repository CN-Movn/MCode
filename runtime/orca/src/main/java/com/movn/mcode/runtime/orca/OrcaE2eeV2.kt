package com.movn.mcode.runtime.orca

import java.io.ByteArrayOutputStream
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

/**
 * Protocol errors raised by the E2EE v2 layer. Messages are protocol constants or generic
 * descriptions; raw pairing credentials, tokens, keys, and plaintext never appear in them.
 */
enum class OrcaProtocolErrorKind {
    INVALID_INPUT,
    INVALID_CONFIGURATION,
    NOT_READY,
    INVALID_READY,
    HOST_KEY_MISMATCH,
    UNSUPPORTED_CIPHER,
    INVALID_AUTH_REPLY,
    INVALID_FRAME,
    COUNTER_EXHAUSTED,
}

class OrcaProtocolException(
    val kind: OrcaProtocolErrorKind,
    message: String,
) : Exception(message)

/**
 * Validated E2EE v2 handshake values (the parts that feed transcript encoding and key
 * derivation). Mirrors upstream `MobileE2EEV2Handshake`.
 */
class OrcaE2eeV2Handshake(
    clientPublicKey: ByteArray,
    desktopPublicKey: ByteArray,
    clientNonce: ByteArray,
    desktopNonce: ByteArray,
    val offeredCiphers: List<String>? = null,
    val selectedCipher: String? = null,
    val transport: String = OrcaE2eeV2Contract.TRANSPORT_DIRECT,
    val relayHostId: String? = null,
) {
    val clientPublicKey: ByteArray = clientPublicKey.copyOf()
    val desktopPublicKey: ByteArray = desktopPublicKey.copyOf()
    val clientNonce: ByteArray = clientNonce.copyOf()
    val desktopNonce: ByteArray = desktopNonce.copyOf()

    override fun toString(): String =
        "OrcaE2eeV2Handshake(transport=$transport, offeredCiphers=$offeredCiphers, selectedCipher=$selectedCipher)"
}

/**
 * E2EE v2 contract, transcript encoding, and frame layout.
 *
 * Sources (Orca v1.4.315):
 * - `src/shared/remote-runtime/e2ee/mobile-e2ee-v2-contract.ts`
 * - `src/shared/remote-runtime/e2ee/mobile-e2ee-v2-framing.ts`
 * - `src/shared/remote-runtime/e2ee/paired-e2ee-v2-key-schedule.ts`
 * - `src/shared/remote-runtime/e2ee/node/mobile-e2ee-v2-node-key-schedule.ts`
 * - `src/shared/remote-runtime/e2ee/paired-e2ee-v2-client-session.ts`
 * - `src/shared/remote-runtime/e2ee/paired-e2ee-client-handshake.ts`
 */
object OrcaE2eeV2Contract {
    const val PROTOCOL = "orca-mobile-e2ee"
    const val TRANSCRIPT_DOMAIN = "orca-mobile-e2ee/v2/transcript"
    const val VERSION = 2
    const val TYPE_HELLO = "e2ee_hello"
    const val TYPE_READY = "e2ee_ready"
    const val TYPE_AUTH = "e2ee_auth"
    const val TYPE_AUTHENTICATED = "e2ee_authenticated"
    const val TYPE_ERROR = "e2ee_error"
    const val CIPHER_XSALSA20_POLY1305 = "xsalsa20-poly1305"
    const val CIPHER_AES_256_GCM = "aes-256-gcm"
    const val TRANSPORT_DIRECT = "direct"
    const val TRANSPORT_RELAY = "relay"

    const val HOST_KEY_MISMATCH_MESSAGE =
        "Remote Orca runtime identity does not match the pinned host key. If the server was " +
            "reinitialized or replaced, generate a new pairing code on the server and re-pair this client."

    private val RELAY_HOST_ID_PATTERN = Regex("^[A-Za-z0-9_-]{16}$")

    /**
     * Exact-port of `validateMobileE2EEV2Handshake` from `mobile-e2ee-v2-contract.ts`.
     *
     * Returns null for any shape mismatch: extra/missing keys, wrong version/type, invalid
     * capabilities/selection, mismatched client nonce echo, mismatched contexts, non-canonical
     * base64, or keys/nonces that are not exactly 32 bytes.
     */
    fun validateHandshake(
        helloValue: JsonElement,
        readyValue: JsonElement,
    ): OrcaE2eeV2Handshake? {
        val hello = helloValue as? JsonObject ?: return null
        val ready = readyValue as? JsonObject ?: return null
        if (!hasExactKeys(hello, listOf("type", "v", "clientPublicKeyB64", "clientNonceB64", "capabilities", "context")) ||
            !hasExactKeys(
                ready,
                listOf(
                    "type",
                    "v",
                    "desktopPublicKeyB64",
                    "clientNonceB64",
                    "desktopNonceB64",
                    "selection",
                    "context",
                ),
            )
        ) {
            return null
        }
        if (stringField(hello["type"]) != TYPE_HELLO ||
            intField(hello["v"]) != VERSION ||
            stringField(ready["type"]) != TYPE_READY ||
            intField(ready["v"]) != VERSION
        ) {
            return null
        }

        val capabilities = hello["capabilities"] as? JsonObject ?: return null
        val hasCiphers = capabilities.containsKey("ciphers")
        if (!hasExactKeys(
                capabilities,
                if (hasCiphers) listOf("framing", "payloadKinds", "ciphers") else listOf("framing", "payloadKinds"),
            )
        ) {
            return null
        }
        val framing = capabilities["framing"] as? JsonArray ?: return null
        if (framing.size != 1 || intField(framing[0]) != 2) return null
        if (!isTextBinaryPayloadKinds(capabilities["payloadKinds"])) return null
        val offeredCiphers: List<String>? =
            if (hasCiphers) {
                val ciphers = capabilities["ciphers"] as? JsonArray ?: return null
                if (ciphers.isEmpty() || ciphers.size > 2) return null
                val values = ciphers.map { stringField(it) ?: return null }
                if (values.any { !isValidCipher(it) } || values.toSet().size != values.size) return null
                values
            } else {
                null
            }

        val selection = ready["selection"] as? JsonObject ?: return null
        if (!hasExactKeys(
                selection,
                if (hasCiphers) listOf("framing", "payloadKinds", "cipher") else listOf("framing", "payloadKinds"),
            )
        ) {
            return null
        }
        if (intField(selection["framing"]) != 2 || !isTextBinaryPayloadKinds(selection["payloadKinds"])) {
            return null
        }
        val selectedCipher: String? =
            if (hasCiphers) {
                val cipher = stringField(selection["cipher"]) ?: return null
                if (!isValidCipher(cipher) || offeredCiphers == null || cipher !in offeredCiphers) return null
                cipher
            } else {
                null
            }

        if (stringField(ready["clientNonceB64"]) != stringField(hello["clientNonceB64"])) return null

        val helloContext = parseContext(hello["context"]) ?: return null
        val readyContext = parseContext(ready["context"]) ?: return null
        if (helloContext != readyContext) return null

        val clientPublicKey = OrcaBase64.decodeCanonicalStandard(stringField(hello["clientPublicKeyB64"]) ?: return null, 32)
            ?: return null
        val desktopPublicKey =
            OrcaBase64.decodeCanonicalStandard(stringField(ready["desktopPublicKeyB64"]) ?: return null, 32)
                ?: return null
        val clientNonce =
            OrcaBase64.decodeCanonicalStandard(stringField(hello["clientNonceB64"]) ?: return null, 32)
                ?: return null
        val desktopNonce =
            OrcaBase64.decodeCanonicalStandard(stringField(ready["desktopNonceB64"]) ?: return null, 32)
                ?: return null

        return OrcaE2eeV2Handshake(
            clientPublicKey = clientPublicKey,
            desktopPublicKey = desktopPublicKey,
            clientNonce = clientNonce,
            desktopNonce = desktopNonce,
            offeredCiphers = offeredCiphers,
            selectedCipher = selectedCipher,
            transport = helloContext.transport,
            relayHostId = helloContext.relayHostId,
        )
    }

    /**
     * Exact-port of `encodeMobileE2EEV2Transcript`.
     *
     * Each field is `uint32be(nameLen) || nameUtf8 || uint32be(valueLen) || value`. The field order
     * and names are a compatibility contract: any drift changes the transcript hash and breaks
     * authentication against the desktop.
     */
    fun encodeTranscript(handshake: OrcaE2eeV2Handshake): ByteArray {
        val fields = ArrayList<Pair<String, ByteArray>>(30)
        fields += "domain" to utf8(TRANSCRIPT_DOMAIN)
        fields += "mobile-to-desktop.type" to utf8(TYPE_HELLO)
        fields += "mobile-to-desktop.version" to uint32(VERSION)
        fields += "mobile-to-desktop.client-public-key" to handshake.clientPublicKey
        fields += "mobile-to-desktop.client-nonce" to handshake.clientNonce
        fields += "mobile-to-desktop.capabilities.framing" to encodeNumberList(listOf(2))
        fields += "mobile-to-desktop.capabilities.payload-kinds" to encodeStringList(listOf("text", "binary"))
        handshake.offeredCiphers?.let { ciphers ->
            fields += "mobile-to-desktop.capabilities.ciphers" to encodeStringList(ciphers)
        }
        appendContextFields(fields, "mobile-to-desktop", handshake)

        fields += "desktop-to-mobile.type" to utf8(TYPE_READY)
        fields += "desktop-to-mobile.version" to uint32(VERSION)
        fields += "desktop-to-mobile.desktop-public-key" to handshake.desktopPublicKey
        fields += "desktop-to-mobile.client-nonce-echo" to handshake.clientNonce
        fields += "desktop-to-mobile.desktop-nonce" to handshake.desktopNonce
        fields += "desktop-to-mobile.selection.framing" to uint32(2)
        fields += "desktop-to-mobile.selection.payload-kinds" to encodeStringList(listOf("text", "binary"))
        handshake.selectedCipher?.let { cipher ->
            fields += "desktop-to-mobile.selection.cipher" to utf8(cipher)
        }
        appendContextFields(fields, "desktop-to-mobile", handshake)

        val output = ByteArrayOutputStream()
        for ((name, value) in fields) {
            val nameBytes = utf8(name)
            writeUint32(output, nameBytes.size)
            output.write(nameBytes)
            writeUint32(output, value.size)
            output.write(value)
        }
        return output.toByteArray()
    }

    private fun appendContextFields(
        fields: MutableList<Pair<String, ByteArray>>,
        prefix: String,
        handshake: OrcaE2eeV2Handshake,
    ) {
        fields += "$prefix.context.protocol" to utf8(PROTOCOL)
        fields += "$prefix.context.initiator" to utf8("mobile")
        fields += "$prefix.context.responder" to utf8("desktop")
        fields += "$prefix.context.transport" to utf8(handshake.transport)
        fields += "$prefix.context.relay-host-id" to utf8(handshake.relayHostId ?: "")
    }

    private data class ParsedContext(
        val transport: String,
        val relayHostId: String?,
    )

    private fun parseContext(value: JsonElement?): ParsedContext? {
        val context = value as? JsonObject ?: return null
        val transport = stringField(context["transport"]) ?: return null
        val expectedKeys =
            if (transport == TRANSPORT_RELAY) {
                listOf("protocol", "initiator", "responder", "transport", "relayHostId")
            } else {
                listOf("protocol", "initiator", "responder", "transport")
            }
        if (!hasExactKeys(context, expectedKeys)) return null
        if (stringField(context["protocol"]) != PROTOCOL ||
            stringField(context["initiator"]) != "mobile" ||
            stringField(context["responder"]) != "desktop"
        ) {
            return null
        }
        if (transport != TRANSPORT_DIRECT && transport != TRANSPORT_RELAY) return null
        if (transport == TRANSPORT_RELAY) {
            val relayHostId = stringField(context["relayHostId"]) ?: return null
            if (!RELAY_HOST_ID_PATTERN.matches(relayHostId)) return null
            return ParsedContext(TRANSPORT_RELAY, relayHostId)
        }
        return ParsedContext(TRANSPORT_DIRECT, null)
    }

    private fun isValidCipher(value: String): Boolean =
        value == CIPHER_XSALSA20_POLY1305 || value == CIPHER_AES_256_GCM

    private fun isTextBinaryPayloadKinds(value: JsonElement?): Boolean {
        val array = value as? JsonArray ?: return false
        if (array.size != 2) return false
        return stringField(array[0]) == "text" && stringField(array[1]) == "binary"
    }

    private fun hasExactKeys(
        value: JsonObject,
        keys: List<String>,
    ): Boolean = value.size == keys.size && keys.all { value.containsKey(it) }

    private fun stringField(element: JsonElement?): String? =
        (element as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content

    private fun intField(element: JsonElement?): Int? =
        (element as? JsonPrimitive)?.takeIf { it !is JsonNull && !it.isString }?.content?.toIntOrNull()

    private fun encodeNumberList(values: List<Int>): ByteArray {
        val output = ByteArrayOutputStream()
        writeUint32(output, values.size)
        for (value in values) writeUint32(output, value)
        return output.toByteArray()
    }

    private fun uint32(value: Int): ByteArray {
        val output = ByteArrayOutputStream(4)
        writeUint32(output, value)
        return output.toByteArray()
    }

    private fun encodeStringList(values: List<String>): ByteArray {
        val output = ByteArrayOutputStream()
        writeUint32(output, values.size)
        for (value in values) {
            val bytes = utf8(value)
            writeUint32(output, bytes.size)
            output.write(bytes)
        }
        return output.toByteArray()
    }

    private fun writeUint32(
        output: ByteArrayOutputStream,
        value: Int,
    ) {
        output.write((value ushr 24) and 0xff)
        output.write((value ushr 16) and 0xff)
        output.write((value ushr 8) and 0xff)
        output.write(value and 0xff)
    }

    private fun utf8(value: String): ByteArray = value.toByteArray(Charsets.UTF_8)
}

/** Derived E2EE v2 keys and transcript hash. Keys must never be logged. */
class OrcaE2eeV2KeySchedule(
    mobileToDesktopKey: ByteArray,
    desktopToMobileKey: ByteArray,
    sessionId: ByteArray,
    transcriptHash: ByteArray,
) {
    val mobileToDesktopKey: ByteArray = mobileToDesktopKey.copyOf()
    val desktopToMobileKey: ByteArray = desktopToMobileKey.copyOf()
    val sessionId: ByteArray = sessionId.copyOf()
    val transcriptHash: ByteArray = transcriptHash.copyOf()

    internal fun wipe() {
        mobileToDesktopKey.fill(0)
        desktopToMobileKey.fill(0)
        sessionId.fill(0)
        transcriptHash.fill(0)
    }

    override fun toString(): String =
        "OrcaE2eeV2KeySchedule(transcriptHash=${OrcaBase64.encodeStandard(transcriptHash)}, keys=<redacted>)"
}

/**
 * HKDF-SHA256 key schedule from `paired-e2ee-v2-key-schedule.ts` /
 * `mobile-e2ee-v2-node-key-schedule.ts`:
 *
 * - `transcriptHash = SHA-256(transcript)`
 * - `salt = SHA-256("orca-mobile-e2ee/v2/salt\0" || clientNonce || desktopNonce)`
 * - `info = "orca-mobile-e2ee/v2/session\0" || transcriptHash`
 * - `expanded = HKDF-SHA256(sharedSecret, salt, info, 96)`
 * - `mobileToDesktopKey = expanded[0..32]`, `desktopToMobileKey = expanded[32..64]`,
 *   `sessionId = expanded[64..96]`
 */
object OrcaE2eeV2KeyDerivation {
    private val SALT_LABEL = "orca-mobile-e2ee/v2/salt\u0000".toByteArray(Charsets.UTF_8)
    private val INFO_LABEL = "orca-mobile-e2ee/v2/session\u0000".toByteArray(Charsets.UTF_8)

    fun derive(
        sharedSecret: ByteArray,
        transcript: ByteArray,
        clientNonce: ByteArray,
        desktopNonce: ByteArray,
    ): OrcaE2eeV2KeySchedule {
        if (sharedSecret.size != 32 || clientNonce.size != 32 || desktopNonce.size != 32) {
            throw OrcaProtocolException(OrcaProtocolErrorKind.INVALID_INPUT, "Invalid E2EE v2 key schedule input length")
        }
        val transcriptHash = OrcaDigest.sha256(transcript)
        val saltMaterial = ByteArray(SALT_LABEL.size + 64)
        SALT_LABEL.copyInto(saltMaterial, 0)
        clientNonce.copyInto(saltMaterial, SALT_LABEL.size)
        desktopNonce.copyInto(saltMaterial, SALT_LABEL.size + 32)
        val salt = OrcaDigest.sha256(saltMaterial)
        val info = ByteArray(INFO_LABEL.size + transcriptHash.size)
        INFO_LABEL.copyInto(info, 0)
        transcriptHash.copyInto(info, INFO_LABEL.size)
        val expanded = OrcaDigest.hkdfSha256(sharedSecret, salt, info, 96)
        val schedule =
            OrcaE2eeV2KeySchedule(
                mobileToDesktopKey = expanded.copyOfRange(0, 32),
                desktopToMobileKey = expanded.copyOfRange(32, 64),
                sessionId = expanded.copyOfRange(64, 96),
                transcriptHash = transcriptHash,
            )
        expanded.fill(0)
        saltMaterial.fill(0)
        salt.fill(0)
        return schedule
    }
}

enum class OrcaFrameDirection(val wireByte: Int) {
    MOBILE_TO_DESKTOP(0),
    DESKTOP_TO_MOBILE(1),
}

enum class OrcaPayloadKind(val wireByte: Int) {
    TEXT(0),
    BINARY(1),
}

/**
 * E2EE v2 frame layout (XSalsa20-Poly1305 path):
 *
 * - `header(42) = sessionId(32) || directionByte(1) || payloadKindByte(1) || counter(uint64be)`
 * - `nonce(24) = sessionId[0..12) || 0x02 || directionByte || payloadKindByte || 0x00 || counter(uint64be)`
 * - `secretbox(header || payload, nonce, key)` -> `MAC(16) || ciphertext`
 * - wire frame = `nonce(24) || secretboxOutput`, Base64 (standard, canonical) for text frames.
 *
 * Counter values are independent per direction and start at 0. Opening fails unless the nonce
 * prefix, authenticated header (sessionId/direction/payloadKind/counter), and expected counter
 * all match exactly.
 */
object OrcaE2eeV2Framing {
    const val NONCE_LENGTH = 24
    const val MAC_LENGTH = 16
    const val SESSION_ID_LENGTH = 32
    const val HEADER_LENGTH = SESSION_ID_LENGTH + 1 + 1 + 8
    const val FRAME_VERSION = 2
    const val FRAME_OVERHEAD_BYTES = NONCE_LENGTH + MAC_LENGTH + HEADER_LENGTH
    const val MAX_TEXT_PAYLOAD_BYTES = 4 * 1024 * 1024
    val MAX_TEXT_FRAME_BASE64_CHARACTERS: Int =
        (((MAX_TEXT_PAYLOAD_BYTES.toLong() + FRAME_OVERHEAD_BYTES) + 2) / 3 * 4).toInt()

    fun seal(
        payload: ByteArray,
        key: ByteArray,
        sessionId: ByteArray,
        direction: OrcaFrameDirection,
        payloadKind: OrcaPayloadKind,
        counter: ULong,
        crypto: OrcaCrypto,
        cipher: String = OrcaE2eeV2Contract.CIPHER_XSALSA20_POLY1305,
    ): ByteArray {
        validateInputs(key, sessionId)
        if (cipher == OrcaE2eeV2Contract.CIPHER_AES_256_GCM) {
            if (!crypto.supportsAes256Gcm) {
                throw OrcaCryptoException("AES-256-GCM seal primitive is unavailable")
            }
            val iv = encodeAesGcmIv(sessionId, direction, payloadKind, counter)
            val aad = encodeHeader(sessionId, direction, payloadKind, counter)
            return crypto.sealAes256Gcm(payload, iv, key, aad)
        }
        if (cipher != OrcaE2eeV2Contract.CIPHER_XSALSA20_POLY1305) {
            throw OrcaProtocolException(OrcaProtocolErrorKind.UNSUPPORTED_CIPHER, "Unsupported E2EE v2 cipher")
        }
        val nonce = encodeNonce(sessionId, direction, payloadKind, counter)
        val header = encodeHeader(sessionId, direction, payloadKind, counter)
        val plaintext = ByteArray(HEADER_LENGTH + payload.size)
        header.copyInto(plaintext, 0)
        payload.copyInto(plaintext, HEADER_LENGTH)
        val box = crypto.secretboxSeal(plaintext, nonce, key)
        if (box.size != plaintext.size + MAC_LENGTH) {
            throw OrcaProtocolException(OrcaProtocolErrorKind.INVALID_FRAME, "Unexpected E2EE v2 secretbox output length")
        }
        val out = ByteArray(NONCE_LENGTH + box.size)
        nonce.copyInto(out, 0)
        box.copyInto(out, NONCE_LENGTH)
        return out
    }

    fun open(
        frame: ByteArray,
        key: ByteArray,
        sessionId: ByteArray,
        direction: OrcaFrameDirection,
        payloadKind: OrcaPayloadKind,
        expectedCounter: ULong,
        crypto: OrcaCrypto,
        cipher: String = OrcaE2eeV2Contract.CIPHER_XSALSA20_POLY1305,
    ): ByteArray? {
        validateInputs(key, sessionId)
        if (cipher == OrcaE2eeV2Contract.CIPHER_AES_256_GCM) {
            if (!crypto.supportsAes256Gcm) return null
            if (frame.size < OrcaJceAesGcm.IV_LENGTH + OrcaJceAesGcm.TAG_LENGTH) return null
            val iv = encodeAesGcmIv(sessionId, direction, payloadKind, expectedCounter)
            if (!regionEquals(frame, 0, iv)) return null
            val aad = encodeHeader(sessionId, direction, payloadKind, expectedCounter)
            return crypto.openAes256Gcm(frame, iv, key, aad)
        }
        if (cipher != OrcaE2eeV2Contract.CIPHER_XSALSA20_POLY1305) return null
        if (frame.size < NONCE_LENGTH + MAC_LENGTH + HEADER_LENGTH) return null
        val nonce = encodeNonce(sessionId, direction, payloadKind, expectedCounter)
        if (!regionEquals(frame, 0, nonce)) return null
        val box = frame.copyOfRange(NONCE_LENGTH, frame.size)
        val plaintext = crypto.secretboxOpen(box, nonce, key) ?: return null
        if (plaintext.size < HEADER_LENGTH) return null
        val header = encodeHeader(sessionId, direction, payloadKind, expectedCounter)
        if (!regionEquals(plaintext, 0, header)) return null
        return plaintext.copyOfRange(HEADER_LENGTH, plaintext.size)
    }

    /**
     * AES-256-GCM IV layout from `mobile-e2ee-v2-framing.ts`:
     * `sessionId[0..2) || 0x02 || (direction << 1) | payloadKind || counter(uint64be)`.
     */
    fun encodeAesGcmIv(
        sessionId: ByteArray,
        direction: OrcaFrameDirection,
        payloadKind: OrcaPayloadKind,
        counter: ULong,
    ): ByteArray {
        require(sessionId.size == SESSION_ID_LENGTH) { "Invalid E2EE v2 session ID length" }
        val iv = ByteArray(OrcaJceAesGcm.IV_LENGTH)
        iv[0] = sessionId[0]
        iv[1] = sessionId[1]
        iv[2] = FRAME_VERSION.toByte()
        iv[3] = ((direction.wireByte shl 1) or payloadKind.wireByte).toByte()
        writeUint64(iv, 4, counter)
        return iv
    }

    fun encodeNonce(
        sessionId: ByteArray,
        direction: OrcaFrameDirection,
        payloadKind: OrcaPayloadKind,
        counter: ULong,
    ): ByteArray {
        require(sessionId.size == SESSION_ID_LENGTH) { "Invalid E2EE v2 session ID length" }
        val nonce = ByteArray(NONCE_LENGTH)
        sessionId.copyInto(nonce, 0, 0, 12)
        nonce[12] = FRAME_VERSION.toByte()
        nonce[13] = direction.wireByte.toByte()
        nonce[14] = payloadKind.wireByte.toByte()
        nonce[15] = 0
        writeUint64(nonce, 16, counter)
        return nonce
    }

    fun encodeHeader(
        sessionId: ByteArray,
        direction: OrcaFrameDirection,
        payloadKind: OrcaPayloadKind,
        counter: ULong,
    ): ByteArray {
        require(sessionId.size == SESSION_ID_LENGTH) { "Invalid E2EE v2 session ID length" }
        val header = ByteArray(HEADER_LENGTH)
        sessionId.copyInto(header, 0)
        header[SESSION_ID_LENGTH] = direction.wireByte.toByte()
        header[SESSION_ID_LENGTH + 1] = payloadKind.wireByte.toByte()
        writeUint64(header, SESSION_ID_LENGTH + 2, counter)
        return header
    }

    private fun validateInputs(
        key: ByteArray,
        sessionId: ByteArray,
    ) {
        if (key.size != OrcaCrypto.KEY_BYTES) {
            throw OrcaProtocolException(OrcaProtocolErrorKind.INVALID_INPUT, "Invalid E2EE v2 key length")
        }
        if (sessionId.size != SESSION_ID_LENGTH) {
            throw OrcaProtocolException(OrcaProtocolErrorKind.INVALID_INPUT, "Invalid E2EE v2 session ID length")
        }
    }

    private fun writeUint64(
        target: ByteArray,
        offset: Int,
        value: ULong,
    ) {
        var remaining = value
        for (index in 7 downTo 0) {
            target[offset + index] = (remaining and 0xffuL).toByte()
            remaining = remaining shr 8
        }
    }
}

sealed interface OrcaReadyAcceptance {
    data class Accepted(val handshake: OrcaE2eeV2Handshake) : OrcaReadyAcceptance

    data class Rejected(
        val failure: OrcaReadyFailure,
        val message: String,
    ) : OrcaReadyAcceptance
}

enum class OrcaReadyFailure {
    ALREADY_READY,
    INVALID_READY,
    HOST_KEY_MISMATCH,
    UNSUPPORTED_CIPHER,
}

sealed interface OrcaAuthReply {
    data object Authenticated : OrcaAuthReply

    data class Rejected(
        val type: String?,
        val errorCode: String?,
        val errorDeviceId: String?,
    ) : OrcaAuthReply

    data object Invalid : OrcaAuthReply
}

/**
 * Client-side E2EE v2 session: hello construction, ready validation/pinning, transcript and
 * HKDF key schedule derivation, ordered text/binary frame counters, and token authentication
 * frames. Ported from `paired-e2ee-v2-client-session.ts` and `paired-e2ee-client-handshake.ts`.
 *
 * Security invariants:
 * - ready must echo the exact hello clientNonce and match the pinned 32-byte desktop public key;
 * - each direction has its own counter starting at 0; frames that fail authentication or header
 *   checks do not advance the inbound counter;
 * - AES-256-GCM is intentionally not offered; default offers omit `ciphers`, and the default
 *   selected cipher is xsalsa20-poly1305.
 */
class OrcaE2eeV2ClientSession private constructor(
    private val crypto: OrcaCrypto,
    private val clientSecretKey: ByteArray,
    private val pinnedDesktopPublicKey: ByteArray,
    val helloJson: JsonObject,
    val helloText: String,
    val transport: String,
    val relayHostId: String?,
    val clientPublicKeyB64: String,
    val clientNonceB64: String,
) {
    private var outboundCounter: ULong = 0uL
    private var inboundCounter: ULong = 0uL
    private var schedule: OrcaE2eeV2KeySchedule? = null
    private var selectedCipherValue: String? = null
    private var transcriptHashB64Value: String? = null
    private var precomputedSharedSecret: ByteArray? = null

    @Volatile
    private var disposed = false

    val isReady: Boolean
        get() = synchronized(this) { schedule != null && !disposed }

    val transcriptHashB64: String?
        get() = synchronized(this) { transcriptHashB64Value }

    val selectedCipher: String
        get() = synchronized(this) { selectedCipherValue ?: OrcaE2eeV2Contract.CIPHER_XSALSA20_POLY1305 }

    /** Precomputes X25519 while the socket/TLS handshake is in flight; optional. */
    @Synchronized
    fun precomputeSharedSecret() {
        if (disposed || schedule != null || precomputedSharedSecret != null) return
        precomputedSharedSecret = crypto.sharedKey(clientSecretKey, pinnedDesktopPublicKey)
    }

    @Synchronized
    fun acceptReadyText(readyText: String): OrcaReadyAcceptance {
        if (disposed) return OrcaReadyAcceptance.Rejected(OrcaReadyFailure.INVALID_READY, "E2EE v2 session is closed")
        if (schedule != null) {
            return OrcaReadyAcceptance.Rejected(OrcaReadyFailure.ALREADY_READY, "E2EE v2 ready has already been accepted")
        }
        val readyValue =
            try {
                Json.parseToJsonElement(readyText)
            } catch (_: Exception) {
                return OrcaReadyAcceptance.Rejected(OrcaReadyFailure.INVALID_READY, "Invalid E2EE v2 ready frame")
            }
        val handshake =
            OrcaE2eeV2Contract.validateHandshake(helloJson, readyValue)
                ?: return OrcaReadyAcceptance.Rejected(OrcaReadyFailure.INVALID_READY, "Invalid E2EE v2 ready frame")
        if (!constantTimeEquals(handshake.desktopPublicKey, pinnedDesktopPublicKey)) {
            return OrcaReadyAcceptance.Rejected(
                OrcaReadyFailure.HOST_KEY_MISMATCH,
                OrcaE2eeV2Contract.HOST_KEY_MISMATCH_MESSAGE,
            )
        }
        val cipher = handshake.selectedCipher ?: OrcaE2eeV2Contract.CIPHER_XSALSA20_POLY1305
        if (cipher == OrcaE2eeV2Contract.CIPHER_AES_256_GCM && !crypto.supportsAes256Gcm) {
            return OrcaReadyAcceptance.Rejected(
                OrcaReadyFailure.UNSUPPORTED_CIPHER,
                "Unsupported E2EE v2 cipher selection",
            )
        }
        if (cipher != OrcaE2eeV2Contract.CIPHER_XSALSA20_POLY1305 &&
            cipher != OrcaE2eeV2Contract.CIPHER_AES_256_GCM
        ) {
            return OrcaReadyAcceptance.Rejected(
                OrcaReadyFailure.UNSUPPORTED_CIPHER,
                "Unsupported E2EE v2 cipher selection",
            )
        }
        val sharedSecret = precomputedSharedSecret ?: crypto.sharedKey(clientSecretKey, pinnedDesktopPublicKey)
        precomputedSharedSecret = null
        try {
            val transcript = OrcaE2eeV2Contract.encodeTranscript(handshake)
            val derived =
                OrcaE2eeV2KeyDerivation.derive(
                    sharedSecret = sharedSecret,
                    transcript = transcript,
                    clientNonce = handshake.clientNonce,
                    desktopNonce = handshake.desktopNonce,
                )
            schedule = derived
            selectedCipherValue = cipher
            transcriptHashB64Value = OrcaBase64.encodeStandard(derived.transcriptHash)
        } finally {
            sharedSecret.fill(0)
        }
        return OrcaReadyAcceptance.Accepted(handshake)
    }

    @Synchronized
    fun sealText(plaintext: String): String =
        OrcaBase64.encodeStandard(sealBytes(plaintext.toByteArray(Charsets.UTF_8), OrcaPayloadKind.TEXT))

    @Synchronized
    fun openText(frameB64: String): String? {
        if (disposed) return null
        val frame =
            OrcaBase64.decodeCanonicalStandard(
                frameB64,
                expectedBytes = null,
                maxChars = OrcaE2eeV2Framing.MAX_TEXT_FRAME_BASE64_CHARACTERS,
            ) ?: return null
        val plaintext = openBytes(frame, OrcaPayloadKind.TEXT) ?: return null
        return String(plaintext, Charsets.UTF_8)
    }

    @Synchronized
    fun sealBinary(plaintext: ByteArray): ByteArray = sealBytes(plaintext, OrcaPayloadKind.BINARY)

    @Synchronized
    fun openBinary(frame: ByteArray): ByteArray? {
        if (disposed) return null
        return openBytes(frame, OrcaPayloadKind.BINARY)
    }

    /** Seals the token auth frame at the current outbound counter (counter 0 on a fresh session). */
    @Synchronized
    fun sealAuth(
        deviceToken: String,
        clientCapabilities: List<String>? = null,
    ): String {
        if (schedule == null) throw OrcaProtocolException(OrcaProtocolErrorKind.NOT_READY, "E2EE v2 ready has not been accepted")
        if (disposed) throw OrcaProtocolException(OrcaProtocolErrorKind.NOT_READY, "E2EE v2 session is closed")
        if (deviceToken.isEmpty()) {
            throw OrcaProtocolException(OrcaProtocolErrorKind.INVALID_INPUT, "Device token is required")
        }
        val transcriptHash =
            transcriptHashB64Value
                ?: throw OrcaProtocolException(OrcaProtocolErrorKind.NOT_READY, "E2EE v2 ready has not been accepted")
        val authJson =
            buildJsonObject {
                put("type", OrcaE2eeV2Contract.TYPE_AUTH)
                put("v", OrcaE2eeV2Contract.VERSION)
                put("transcriptHashB64", transcriptHash)
                put("deviceToken", deviceToken)
                if (!clientCapabilities.isNullOrEmpty()) {
                    put(
                        "clientCapabilities",
                        buildJsonArray { clientCapabilities.forEach { add(JsonPrimitive(it)) } },
                    )
                }
            }.toString()
        return OrcaBase64.encodeStandard(sealBytes(authJson.toByteArray(Charsets.UTF_8), OrcaPayloadKind.TEXT))
    }

    /**
     * Exact-port of `classifyPairedE2EEV2AuthReply`: only the exact key set
     * `transcriptHashB64,type,v` with matching values is authenticated.
     */
    @Synchronized
    fun classifyAuthReply(plaintext: String): OrcaAuthReply {
        val expectedHash = transcriptHashB64Value ?: return OrcaAuthReply.Invalid
        val reply =
            try {
                Json.parseToJsonElement(plaintext) as? JsonObject
            } catch (_: Exception) {
                null
            } ?: return OrcaAuthReply.Invalid
        if (reply.size == 3 &&
            reply.containsKey("type") &&
            reply.containsKey("v") &&
            reply.containsKey("transcriptHashB64")
        ) {
            val type = (reply["type"] as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content
            val version = (reply["v"] as? JsonPrimitive)?.takeIf { it !is JsonNull && !it.isString }?.content?.toIntOrNull()
            val hash =
                (reply["transcriptHashB64"] as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content
            if (type == OrcaE2eeV2Contract.TYPE_AUTHENTICATED && version == OrcaE2eeV2Contract.VERSION && hash == expectedHash) {
                return OrcaAuthReply.Authenticated
            }
        }
        val type = (reply["type"] as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content
        val error = reply["error"] as? JsonObject
        val errorCode = (error?.get("code") as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content
        val errorDeviceId = (error?.get("deviceId") as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content
        return OrcaAuthReply.Rejected(type = type, errorCode = errorCode, errorDeviceId = errorDeviceId)
    }

    /** Clears key material and makes the session unusable. Idempotent. */
    @Synchronized
    fun dispose() {
        if (disposed) return
        disposed = true
        schedule?.wipe()
        schedule = null
        selectedCipherValue = null
        transcriptHashB64Value = null
        precomputedSharedSecret?.fill(0)
        precomputedSharedSecret = null
        clientSecretKey.fill(0)
        pinnedDesktopPublicKey.fill(0)
    }

    private fun sealBytes(
        plaintext: ByteArray,
        payloadKind: OrcaPayloadKind,
    ): ByteArray {
        val schedule = schedule ?: throw OrcaProtocolException(OrcaProtocolErrorKind.NOT_READY, "E2EE v2 ready has not been accepted")
        if (disposed) throw OrcaProtocolException(OrcaProtocolErrorKind.NOT_READY, "E2EE v2 session is closed")
        if (outboundCounter == ULong.MAX_VALUE) {
            throw OrcaProtocolException(OrcaProtocolErrorKind.COUNTER_EXHAUSTED, "E2EE v2 outbound counter exhausted")
        }
        val frame =
            OrcaE2eeV2Framing.seal(
                payload = plaintext,
                key = schedule.mobileToDesktopKey,
                sessionId = schedule.sessionId,
                direction = OrcaFrameDirection.MOBILE_TO_DESKTOP,
                payloadKind = payloadKind,
                counter = outboundCounter,
                crypto = crypto,
                cipher = selectedCipher,
            )
        outboundCounter++
        return frame
    }

    private fun openBytes(
        frame: ByteArray,
        payloadKind: OrcaPayloadKind,
    ): ByteArray? {
        val schedule = schedule ?: return null
        val plaintext =
            OrcaE2eeV2Framing.open(
                frame = frame,
                key = schedule.desktopToMobileKey,
                sessionId = schedule.sessionId,
                direction = OrcaFrameDirection.DESKTOP_TO_MOBILE,
                payloadKind = payloadKind,
                expectedCounter = inboundCounter,
                crypto = crypto,
                cipher = selectedCipher,
            ) ?: return null
        inboundCounter++
        return plaintext
    }

    companion object {
        private val RELAY_HOST_ID_PATTERN = Regex("^[A-Za-z0-9_-]{16}$")

        /**
         * Creates a session and its hello. By default no `ciphers` are offered, matching upstream:
         * the desktop then selects the implicit default xsalsa20-poly1305 and omits
         * `selection.cipher`. AES-256-GCM is never offered by this client.
         */
        fun create(
            crypto: OrcaCrypto,
            pinnedDesktopPublicKey: ByteArray,
            clientKeyPair: OrcaKeyPair? = null,
            clientNonce: ByteArray? = null,
            transport: String = OrcaE2eeV2Contract.TRANSPORT_DIRECT,
            relayHostId: String? = null,
            ciphers: List<String>? = null,
        ): OrcaE2eeV2ClientSession {
            if (pinnedDesktopPublicKey.size != OrcaCrypto.KEY_BYTES) {
                throw OrcaProtocolException(
                    OrcaProtocolErrorKind.INVALID_CONFIGURATION,
                    "Pinned desktop public key must be 32 bytes",
                )
            }
            if (transport != OrcaE2eeV2Contract.TRANSPORT_DIRECT && transport != OrcaE2eeV2Contract.TRANSPORT_RELAY) {
                throw OrcaProtocolException(OrcaProtocolErrorKind.INVALID_CONFIGURATION, "Invalid E2EE v2 transport")
            }
            if (transport == OrcaE2eeV2Contract.TRANSPORT_RELAY) {
                if (relayHostId == null || !RELAY_HOST_ID_PATTERN.matches(relayHostId)) {
                    throw OrcaProtocolException(
                        OrcaProtocolErrorKind.INVALID_CONFIGURATION,
                        "Relay transport requires a 16-character relayHostId",
                    )
                }
            } else if (relayHostId != null) {
                throw OrcaProtocolException(
                    OrcaProtocolErrorKind.INVALID_CONFIGURATION,
                    "Direct transport cannot carry relayHostId",
                )
            }
            val keyPair = clientKeyPair ?: crypto.generateKeyPair()
            val nonce = clientNonce?.copyOf() ?: crypto.randomBytes(32)
            if (nonce.size != 32) {
                throw OrcaProtocolException(OrcaProtocolErrorKind.INVALID_CONFIGURATION, "Client nonce must be 32 bytes")
            }
            val offeredCiphers: List<String>? =
                if (ciphers == null || ciphers.isEmpty()) {
                    null
                } else {
                    if (ciphers.any {
                            it != OrcaE2eeV2Contract.CIPHER_XSALSA20_POLY1305 &&
                                it != OrcaE2eeV2Contract.CIPHER_AES_256_GCM
                        } || ciphers.toSet().size != ciphers.size
                    ) {
                        throw OrcaProtocolException(
                            OrcaProtocolErrorKind.INVALID_CONFIGURATION,
                            "Invalid E2EE v2 cipher list",
                        )
                    }
                    // Upstream omits aes-256-gcm when the platform has no primitive for it.
                    ciphers
                        .filter {
                            it != OrcaE2eeV2Contract.CIPHER_AES_256_GCM || crypto.supportsAes256Gcm
                        }
                        .takeIf { it.isNotEmpty() }
                }

            val clientPublicKeyB64 = OrcaBase64.encodeStandard(keyPair.publicKey())
            val clientNonceB64 = OrcaBase64.encodeStandard(nonce)
            val context =
                buildJsonObject {
                    put("protocol", OrcaE2eeV2Contract.PROTOCOL)
                    put("initiator", "mobile")
                    put("responder", "desktop")
                    put("transport", transport)
                    if (transport == OrcaE2eeV2Contract.TRANSPORT_RELAY) put("relayHostId", relayHostId!!)
                }
            val hello =
                buildJsonObject {
                    put("type", OrcaE2eeV2Contract.TYPE_HELLO)
                    put("v", OrcaE2eeV2Contract.VERSION)
                    put("clientPublicKeyB64", clientPublicKeyB64)
                    put("clientNonceB64", clientNonceB64)
                    put(
                        "capabilities",
                        buildJsonObject {
                            put("framing", buildJsonArray { add(2) })
                            put(
                                "payloadKinds",
                                buildJsonArray {
                                    add("text")
                                    add("binary")
                                },
                            )
                            if (offeredCiphers != null) {
                                put("ciphers", buildJsonArray { offeredCiphers.forEach { add(it) } })
                            }
                        },
                    )
                    put("context", context)
                }
            return OrcaE2eeV2ClientSession(
                crypto = crypto,
                clientSecretKey = keyPair.secretKey(),
                pinnedDesktopPublicKey = pinnedDesktopPublicKey.copyOf(),
                helloJson = hello,
                helloText = hello.toString(),
                transport = transport,
                relayHostId = relayHostId,
                clientPublicKeyB64 = clientPublicKeyB64,
                clientNonceB64 = clientNonceB64,
            )
        }
    }
}

private fun regionEquals(
    source: ByteArray,
    offset: Int,
    expected: ByteArray,
): Boolean {
    if (offset < 0 || source.size - offset < expected.size) return false
    var difference = 0
    for (index in expected.indices) {
        difference = difference or (source[offset + index].toInt() xor expected[index].toInt())
    }
    return difference == 0
}
