package com.movn.mcode.runtime.orca

import com.movn.mcode.core.common.SecretRedactor
import com.movn.mcode.runtime.api.RuntimeCallError
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Coarse failure classification for callers that need a stable way to distinguish Orca RPC
 * failures while the result type remains `RuntimeResult` / `RuntimeCallError` from `:runtime:api`.
 */
enum class OrcaRpcFailureKind {
    UNAUTHORIZED,
    TIMEOUT,
    DISCONNECTED,
    PROTOCOL,
    NOT_SUPPORTED,
    INVALID_REQUEST,
    SERVER_ERROR,
    TRANSPORT,
    BACKEND_UNAVAILABLE,
}

/**
 * Error construction and classification over `:runtime:api`'s [RuntimeCallError].
 *
 * `RuntimeCallError` is a sealed interface in `:runtime:api`, so this module maps Orca protocol
 * conditions onto its existing variants and carries the finer distinction in a stable message
 * prefix (never containing secrets):
 *
 * - unauthorized / rejected E2EE authentication -> [RuntimeCallError.AuthenticationRequired] (`[orca:unauthorized]`)
 * - request/handshake timeout -> [RuntimeCallError.Transport] (`[orca:timeout]`, recoverable=true)
 * - not connected / socket dropped -> [RuntimeCallError.Transport] (`[orca:disconnected]`, recoverable=true)
 * - malformed/undecryptable/illegal frame -> [RuntimeCallError.Transport] (`[orca:protocol]`, recoverable=false)
 * - method not allowlisted or method_not_found -> [RuntimeCallError.NotSupported]
 * - bad request / invalid_argument -> [RuntimeCallError.InvalidRequest]
 * - other host RPC error code -> [RuntimeCallError.Transport] (`[orca:server_error:<code>]`)
 *
 * [kindOf] converts any [RuntimeCallError] back into [OrcaRpcFailureKind].
 */
object OrcaRpcErrors {
    const val PREFIX_UNAUTHORIZED = "[orca:unauthorized]"
    const val PREFIX_TIMEOUT = "[orca:timeout]"
    const val PREFIX_DISCONNECTED = "[orca:disconnected]"
    const val PREFIX_PROTOCOL = "[orca:protocol]"
    const val PREFIX_NOT_SUPPORTED = "[orca:not_supported]"
    const val PREFIX_SERVER_ERROR = "[orca:server_error]"

    private const val MAX_SAFE_TEXT = 512
    private val SAFE_CODE_PATTERN = Regex("^[A-Za-z0-9_:-]{1,64}$")

    fun safeText(value: String, maxLength: Int = MAX_SAFE_TEXT): String {
        val redacted = SecretRedactor.redact(value)
        return if (redacted.length <= maxLength) redacted else redacted.substring(0, maxLength) + "…"
    }

    fun sanitizeCode(code: String): String = if (SAFE_CODE_PATTERN.matches(code)) code else "unknown"

    fun unauthorized(detail: String = "Orca authentication rejected"): RuntimeCallError.AuthenticationRequired =
        RuntimeCallError.AuthenticationRequired("$PREFIX_UNAUTHORIZED ${safeText(detail)}")

    fun timeout(detail: String): RuntimeCallError.Transport =
        RuntimeCallError.Transport("$PREFIX_TIMEOUT ${safeText(detail)}", recoverable = true)

    fun disconnected(
        detail: String,
        recoverable: Boolean = true,
    ): RuntimeCallError.Transport =
        RuntimeCallError.Transport("$PREFIX_DISCONNECTED ${safeText(detail)}", recoverable = recoverable)

    fun protocol(detail: String): RuntimeCallError.Transport =
        RuntimeCallError.Transport("$PREFIX_PROTOCOL ${safeText(detail)}", recoverable = false)

    fun notSupported(
        method: String,
        detail: String = "Orca RPC method is not allowed by the client allowlist",
    ): RuntimeCallError.NotSupported =
        RuntimeCallError.NotSupported(
            "$PREFIX_NOT_SUPPORTED ${safeText(detail)}",
            feature = safeMethodForMessage(method),
        )

    fun invalidRequest(detail: String): RuntimeCallError.InvalidRequest =
        RuntimeCallError.InvalidRequest(safeText(detail))

    fun serverError(
        code: String,
        message: String,
        recoverable: Boolean = true,
    ): RuntimeCallError.Transport {
        val safeCode = sanitizeCode(code)
        return RuntimeCallError.Transport(
            "$PREFIX_SERVER_ERROR[$safeCode] ${safeText(message)}",
            recoverable = recoverable,
        )
    }

    fun kindOf(error: RuntimeCallError): OrcaRpcFailureKind =
        when (error) {
            is RuntimeCallError.AuthenticationRequired -> OrcaRpcFailureKind.UNAUTHORIZED
            is RuntimeCallError.NotSupported -> OrcaRpcFailureKind.NOT_SUPPORTED
            is RuntimeCallError.InvalidRequest -> OrcaRpcFailureKind.INVALID_REQUEST
            is RuntimeCallError.BackendUnavailable -> OrcaRpcFailureKind.BACKEND_UNAVAILABLE
            is RuntimeCallError.UnconfirmedDelivery -> OrcaRpcFailureKind.TRANSPORT
            is RuntimeCallError.Transport ->
                when {
                    error.message.startsWith(PREFIX_TIMEOUT) -> OrcaRpcFailureKind.TIMEOUT
                    error.message.startsWith(PREFIX_PROTOCOL) -> OrcaRpcFailureKind.PROTOCOL
                    error.message.startsWith(PREFIX_SERVER_ERROR) -> OrcaRpcFailureKind.SERVER_ERROR
                    error.message.startsWith(PREFIX_DISCONNECTED) -> OrcaRpcFailureKind.DISCONNECTED
                    else -> OrcaRpcFailureKind.TRANSPORT
                }
        }

    /** Stable synthetic error frame delivered to subscription listeners on stream failure. */
    fun subscriptionErrorFrame(
        error: RuntimeCallError,
        rawCode: String? = null,
        rawMessage: String? = null,
        data: JsonElement? = null,
    ): JsonObject {
        val message = safeText(rawMessage ?: error.message)
        val code = rawCode?.let { sanitizeCode(it) } ?: codeForError(error)
        return buildJsonObject {
            put("type", "error")
            put("message", message)
            put(
                "error",
                buildJsonObject {
                    put("code", code)
                    put("message", message)
                    if (data != null) put("data", data)
                },
            )
        }
    }

    fun codeForError(error: RuntimeCallError): String =
        when (error) {
            is RuntimeCallError.AuthenticationRequired -> "unauthorized"
            is RuntimeCallError.NotSupported -> "not_supported"
            is RuntimeCallError.InvalidRequest -> "invalid_request"
            is RuntimeCallError.BackendUnavailable -> "backend_unavailable"
            is RuntimeCallError.UnconfirmedDelivery -> "unconfirmed_delivery"
            is RuntimeCallError.Transport ->
                when {
                    error.message.startsWith(PREFIX_TIMEOUT) -> "timeout"
                    error.message.startsWith(PREFIX_PROTOCOL) -> "protocol_error"
                    error.message.startsWith(PREFIX_SERVER_ERROR) -> "server_error"
                    else -> "disconnected"
                }
        }

    private fun safeMethodForMessage(method: String): String =
        if (method.length <= 128 && method.all { it.isLetterOrDigit() || it in "_.-" }) method else method.take(128)
}
