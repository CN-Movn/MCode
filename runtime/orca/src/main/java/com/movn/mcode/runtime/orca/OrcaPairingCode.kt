package com.movn.mcode.runtime.orca

import com.movn.mcode.core.common.SecretRedactor
import java.net.URI
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Failure reasons for [OrcaPairingCode.parse].
 *
 * Messages attached to these failures are static and never contain the input pairing code, device
 * token, or public key verbatim. Protocol source: `src/shared/remote-runtime/pairing/pairing.ts`,
 * `remote-pairing-address.ts`, and `mobile-relay-pairing-offer.ts` in Orca v1.4.315.
 */
enum class OrcaPairingFailureReason {
    EMPTY,
    WHITESPACE_IN_CODE,
    EXTRA_TEXT_OR_QUOTES,
    INPUT_TOO_LARGE,
    INCOMPLETE_CODE,
    UNSUPPORTED_VERSION,
    INCOMPATIBLE_PAYLOAD,
    INVALID_ENDPOINT,
    INVALID_PUBLIC_KEY,
    INVALID_TOKEN,
    INVALID_HOST_DESCRIPTOR,
}

sealed interface OrcaPairingParseResult {
    data class Success(val pairing: OrcaPairingCode) : OrcaPairingParseResult

    data class Failure(
        val reason: OrcaPairingFailureReason,
        val message: String,
    ) : OrcaPairingParseResult
}

/**
 * Host identity pinned by a pairing offer. Only fields validated by the upstream
 * `RuntimeHostDescriptorSchema` are retained.
 */
data class OrcaHostDescriptor(
    val installationId: String,
    val machineBinding: String? = null,
)

/**
 * Parsed `orca://pair?code=<base64url>` pairing offer (or a bare base64url code).
 *
 * Security invariants:
 * - [deviceToken] is a bearer credential for the Orca runtime and must never be logged or
 *   embedded in exception messages.
 * - [toString] redacts the token and runs the result through [SecretRedactor].
 * - [publicKeyBytes] returns a defensive copy; the pairing pins this 32-byte Curve25519 key.
 */
class OrcaPairingCode private constructor(
    val v: Int,
    val endpoint: String,
    val deviceToken: String,
    val publicKeyB64: String,
    private val publicKeyRaw: ByteArray,
    val pairedDeviceId: String?,
    val scope: String?,
    val hostDescriptor: OrcaHostDescriptor?,
) {
    fun publicKeyBytes(): ByteArray = publicKeyRaw.copyOf()

    override fun toString(): String =
        SecretRedactor.redact(
            "OrcaPairingCode(v=$v, endpoint=$endpoint, deviceToken=<redacted>, " +
                "publicKeyB64=$publicKeyB64, pairedDeviceId=$pairedDeviceId, scope=$scope, " +
                "hostDescriptor=$hostDescriptor)",
        )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is OrcaPairingCode) return false
        return v == other.v &&
            endpoint == other.endpoint &&
            deviceToken == other.deviceToken &&
            publicKeyB64 == other.publicKeyB64 &&
            publicKeyRaw.contentEquals(other.publicKeyRaw) &&
            pairedDeviceId == other.pairedDeviceId &&
            scope == other.scope &&
            hostDescriptor == other.hostDescriptor
    }

    override fun hashCode(): Int {
        var result = v
        result = 31 * result + endpoint.hashCode()
        result = 31 * result + deviceToken.hashCode()
        result = 31 * result + publicKeyB64.hashCode()
        result = 31 * result + publicKeyRaw.contentHashCode()
        result = 31 * result + (pairedDeviceId?.hashCode() ?: 0)
        result = 31 * result + (scope?.hashCode() ?: 0)
        result = 31 * result + (hostDescriptor?.hashCode() ?: 0)
        return result
    }

    companion object {
        const val OFFER_VERSION = 2
        const val PAIRING_CODE_MAX_CHARACTERS = 128 * 1024
        const val PAIRING_INPUT_MAX_CHARACTERS = PAIRING_CODE_MAX_CHARACTERS + 1024
        const val ENDPOINT_MAX_CHARACTERS = 16 * 1024
        const val DEVICE_TOKEN_MAX_CHARACTERS = 64 * 1024
        const val PUBLIC_KEY_MAX_CHARACTERS = 4 * 1024
        const val PAIRED_DEVICE_ID_MAX_CHARACTERS = 128

        private val BASE64URL_PATTERN = Regex("^[A-Za-z0-9_-]+={0,2}$")
        private val SCHEME_PREFIX_PATTERN = Regex("^[A-Za-z][A-Za-z0-9+.-]*://")
        private val HOST_DESCRIPTOR_INSTALLATION_ID =
            Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
        private val HOST_DESCRIPTOR_MACHINE_BINDING = Regex("^[A-Za-z0-9_-]{43}$")

        fun parse(input: String): OrcaPairingParseResult {
            if (input.length > PAIRING_INPUT_MAX_CHARACTERS) {
                return failure(OrcaPairingFailureReason.INPUT_TOO_LARGE, "Pairing input is too large")
            }
            val trimmed = input.trim()
            if (trimmed.isEmpty()) {
                return failure(OrcaPairingFailureReason.EMPTY, "Pairing code is empty")
            }
            if (hasSurroundingText(trimmed)) {
                return failure(
                    OrcaPairingFailureReason.EXTRA_TEXT_OR_QUOTES,
                    "Remove surrounding quotes or extra text around the pairing code",
                )
            }
            if (trimmed.any { it.isWhitespace() }) {
                return failure(
                    OrcaPairingFailureReason.WHITESPACE_IN_CODE,
                    "Pairing code contains spaces or line breaks",
                )
            }

            val lower = trimmed.lowercase()
            val code: String =
                if (lower.startsWith("orca://")) {
                    extractPairingCodeFromUrl(trimmed)
                        ?: return failure(
                            OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD,
                            "Expected an orca://pair link with a pairing code",
                        )
                } else {
                    if (SCHEME_PREFIX_PATTERN.containsMatchIn(trimmed)) {
                        return failure(
                            OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD,
                            "Expected an orca://pair link or a bare pairing code",
                        )
                    }
                    trimmed
                }

            val bytes =
                decodePairingCodeBytes(code)
                    ?: return failure(
                        OrcaPairingFailureReason.INCOMPLETE_CODE,
                        "Pairing code is not valid canonical base64url",
                    )
            val jsonText =
                decodeUtf8Strict(bytes)
                    ?: return failure(
                        OrcaPairingFailureReason.INCOMPLETE_CODE,
                        "Pairing code payload is not valid UTF-8",
                    )
            val parsed: JsonElement =
                try {
                    Json.parseToJsonElement(jsonText)
                } catch (_: Exception) {
                    return failure(
                        if (jsonText.trimStart().startsWith("{")) {
                            OrcaPairingFailureReason.INCOMPLETE_CODE
                        } else {
                            OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD
                        },
                        "Pairing code payload is not valid JSON",
                    )
                }
            val root =
                parsed as? JsonObject
                    ?: return failure(
                        OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD,
                        "Pairing payload must be a JSON object",
                    )
            return parseOffer(root)
        }

        fun parseOrNull(input: String): OrcaPairingCode? = (parse(input) as? OrcaPairingParseResult.Success)?.pairing

        /**
         * Decodes canonical standard Base64 with padding for a 32-byte value (44 characters), used
         * for pairing public keys and for E2EE v2 ready fields.
         */
        internal fun decodeCanonicalBase64Key(value: String): ByteArray? {
            if (value.isEmpty() || value.length > PUBLIC_KEY_MAX_CHARACTERS) return null
            if (value.length != 44) return null
            return OrcaBase64.decodeCanonicalStandard(value, expectedBytes = 32)
        }

        private fun parseOffer(root: JsonObject): OrcaPairingParseResult {
            val versionElement = root["v"]
            if (versionElement == null) {
                return failure(
                    OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD,
                    "Pairing payload is missing v",
                )
            }
            val version = jsonInt(versionElement)
            if (version == null) {
                return failure(
                    OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD,
                    "Pairing payload has an invalid version",
                )
            }
            if (version != OFFER_VERSION) {
                return failure(
                    OrcaPairingFailureReason.UNSUPPORTED_VERSION,
                    "Pairing payload uses an unsupported version",
                )
            }

            val endpoint =
                jsonString(root["endpoint"])
                    ?: return failure(
                        OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD,
                        "Pairing payload is missing endpoint",
                    )
            if (endpoint.isEmpty() || endpoint.length > ENDPOINT_MAX_CHARACTERS) {
                return failure(OrcaPairingFailureReason.INVALID_ENDPOINT, "Pairing endpoint is invalid")
            }
            val normalizedEndpoint =
                OrcaEndpointRules.normalizeWebSocketEndpoint(endpoint)
                    ?: return failure(OrcaPairingFailureReason.INVALID_ENDPOINT, "Pairing endpoint is invalid")

            val deviceToken =
                jsonString(root["deviceToken"])
                    ?: return failure(
                        OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD,
                        "Pairing payload is missing deviceToken",
                    )
            if (deviceToken.isEmpty() ||
                deviceToken.length > DEVICE_TOKEN_MAX_CHARACTERS ||
                deviceToken.any { it.isISOControl() }
            ) {
                return failure(OrcaPairingFailureReason.INVALID_TOKEN, "Pairing deviceToken is invalid")
            }

            val publicKeyB64 =
                jsonString(root["publicKeyB64"])
                    ?: return failure(
                        OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD,
                        "Pairing payload is missing publicKeyB64",
                    )
            val publicKeyBytes =
                decodeCanonicalBase64Key(publicKeyB64)
                    ?: return failure(
                        OrcaPairingFailureReason.INVALID_PUBLIC_KEY,
                        "Pairing publicKeyB64 must be a canonical 32-byte base64 key",
                    )

            var pairedDeviceId: String? = null
            if (root.containsKey("pairedDeviceId")) {
                val value =
                    jsonString(root["pairedDeviceId"])
                        ?: return failure(
                            OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD,
                            "Pairing pairedDeviceId is invalid",
                        )
                if (value.isEmpty() || value.length > PAIRED_DEVICE_ID_MAX_CHARACTERS) {
                    return failure(
                        OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD,
                        "Pairing pairedDeviceId is invalid",
                    )
                }
                pairedDeviceId = value
            }

            var scope: String? = null
            if (root.containsKey("scope")) {
                val value =
                    jsonString(root["scope"])
                        ?: return failure(
                            OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD,
                            "Pairing scope is invalid",
                        )
                if (value != "mobile" && value != "runtime") {
                    return failure(
                        OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD,
                        "Pairing scope is invalid",
                    )
                }
                scope = value
            }

            var hostDescriptor: OrcaHostDescriptor? = null
            if (root.containsKey("hostDescriptor")) {
                val value =
                    root["hostDescriptor"] as? JsonObject
                        ?: return failure(
                            OrcaPairingFailureReason.INVALID_HOST_DESCRIPTOR,
                            "Pairing hostDescriptor is invalid",
                        )
                val installationId =
                    jsonString(value["installationId"])
                        ?: return failure(
                            OrcaPairingFailureReason.INVALID_HOST_DESCRIPTOR,
                            "Pairing hostDescriptor is invalid",
                        )
                if (!HOST_DESCRIPTOR_INSTALLATION_ID.matches(installationId)) {
                    return failure(
                        OrcaPairingFailureReason.INVALID_HOST_DESCRIPTOR,
                        "Pairing hostDescriptor is invalid",
                    )
                }
                var machineBinding: String? = null
                if (value.containsKey("machineBinding")) {
                    val binding =
                        jsonString(value["machineBinding"])
                            ?: return failure(
                                OrcaPairingFailureReason.INVALID_HOST_DESCRIPTOR,
                                "Pairing hostDescriptor is invalid",
                            )
                    if (!HOST_DESCRIPTOR_MACHINE_BINDING.matches(binding)) {
                        return failure(
                            OrcaPairingFailureReason.INVALID_HOST_DESCRIPTOR,
                            "Pairing hostDescriptor is invalid",
                        )
                    }
                    machineBinding = binding
                }
                hostDescriptor = OrcaHostDescriptor(installationId, machineBinding)
            }

            return OrcaPairingParseResult.Success(
                OrcaPairingCode(
                    v = version,
                    endpoint = normalizedEndpoint,
                    deviceToken = deviceToken,
                    publicKeyB64 = publicKeyB64,
                    publicKeyRaw = publicKeyBytes,
                    pairedDeviceId = pairedDeviceId,
                    scope = scope,
                    hostDescriptor = hostDescriptor,
                ),
            )
        }

        private fun failure(
            reason: OrcaPairingFailureReason,
            message: String,
        ): OrcaPairingParseResult.Failure = OrcaPairingParseResult.Failure(reason, message)

        private fun hasSurroundingText(trimmed: String): Boolean {
            val lower = trimmed.lowercase()
            val pairIndex = lower.indexOf("orca://pair")
            if (pairIndex > 0) return true
            if (pairIndex == 0 && (trimmed.last() == '\'' || trimmed.last() == '"' || trimmed.last() == '`' || trimmed.last() == '>')) {
                return true
            }
            if (trimmed.first() == '\'' || trimmed.first() == '"' || trimmed.first() == '`' || trimmed.first() == '<') {
                return true
            }
            if (trimmed.last() == '\'' || trimmed.last() == '"' || trimmed.last() == '`' || trimmed.last() == '>') {
                return true
            }
            return false
        }

        private fun extractPairingCodeFromUrl(url: String): String? {
            val uri =
                try {
                    URI(url)
                } catch (_: Exception) {
                    return null
                }
            if (!"orca".equals(uri.scheme, ignoreCase = true)) return null
            if (uri.rawUserInfo != null) return null
            if (!"pair".equals(uri.host, ignoreCase = true)) return null
            val path = uri.rawPath
            if (path != null && path.isNotEmpty() && path != "/") return null
            if (uri.rawFragment != null || url.contains('#')) {
                // Upstream accepts a hash fallback; reject ambiguous payloads that mix query and hash.
                if (uri.rawQuery != null) return null
                val fragment = uri.rawFragment
                if (fragment.isNullOrEmpty()) return null
                return percentDecode(fragment)
            }
            val rawQuery = uri.rawQuery ?: return null
            for (part in rawQuery.split('&')) {
                if (part.isEmpty()) continue
                val index = part.indexOf('=')
                val key = if (index >= 0) part.substring(0, index) else part
                if (key == "code") {
                    val rawValue = if (index >= 0) part.substring(index + 1) else ""
                    return percentDecode(rawValue)?.takeIf { it.isNotEmpty() }
                }
            }
            return null
        }

        private fun percentDecode(value: String): String? =
            try {
                URLDecoder.decode(value, StandardCharsets.UTF_8.name())
            } catch (_: Exception) {
                null
            }

        private fun decodePairingCodeBytes(code: String): ByteArray? {
            if (code.isEmpty() || code.length > PAIRING_CODE_MAX_CHARACTERS) return null
            if (!BASE64URL_PATTERN.matches(code)) return null
            val stripped = code.trimEnd('=')
            if (stripped.isEmpty() || stripped.length % 4 == 1) return null
            val requiredPadding = (4 - stripped.length % 4) % 4
            val providedPadding = code.length - stripped.length
            if (providedPadding != 0 && (providedPadding != requiredPadding || code.length % 4 != 0)) {
                return null
            }
            val padded = stripped + "=".repeat(requiredPadding)
            val bytes =
                try {
                    Base64.getUrlDecoder().decode(padded)
                } catch (_: IllegalArgumentException) {
                    return null
                }
            if (Base64.getUrlEncoder().withoutPadding().encodeToString(bytes) != stripped) return null
            return bytes
        }

        private fun decodeUtf8Strict(bytes: ByteArray): String? =
            try {
                StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString()
            } catch (_: Exception) {
                null
            }

        private fun jsonString(element: JsonElement?): String? =
            (element as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content

        private fun jsonInt(element: JsonElement?): Int? =
            (element as? JsonPrimitive)?.takeIf { it !is JsonNull && !it.isString }?.content?.toIntOrNull()
    }
}

/**
 * Strict WebSocket endpoint validation shared by pairing parsing and the RPC client's
 * `endpointOverride`. Mirrors the non-connectable destination checks in upstream
 * `remote-pairing-address.ts`.
 */
object OrcaEndpointRules {
    const val ENDPOINT_MAX_CHARACTERS = OrcaPairingCode.ENDPOINT_MAX_CHARACTERS

    fun normalizeWebSocketEndpoint(raw: String): String? {
        if (raw.isEmpty() || raw.length > ENDPOINT_MAX_CHARACTERS) return null
        if (raw.any { it.isWhitespace() || it.isISOControl() }) return null
        if (raw.contains('#')) return null
        val uri =
            try {
                URI(raw)
            } catch (_: Exception) {
                return null
            }
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "ws" && scheme != "wss") return null
        if (uri.rawUserInfo != null) return null
        val host = uri.host ?: return null
        if (host.isEmpty()) return null
        val port = uri.port
        if (port == 0 || port > 65535) return null
        val normalizedHost = host.lowercase().removeSurrounding("[", "]").trimEnd('.')
        if (normalizedHost.isEmpty() || normalizedHost == "0.0.0.0" || normalizedHost == "::" ||
            normalizedHost == "0:0:0:0:0:0:0:0" || normalizedHost == "::ffff:0.0.0.0"
        ) {
            return null
        }
        val originalScheme = uri.scheme ?: return null
        return if (originalScheme == scheme) raw else scheme + raw.substring(originalScheme.length)
    }
}
