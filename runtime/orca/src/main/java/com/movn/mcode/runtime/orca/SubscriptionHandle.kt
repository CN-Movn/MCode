package com.movn.mcode.runtime.orca

import com.movn.mcode.runtime.api.RuntimeCallError

/**
 * Handle for one RPC subscription opened with [OrcaRpcClient.subscribe].
 *
 * [close] is idempotent and releases the stream: when the host's server-side registration id is
 * known (or not required by the method mapping), the client sends the mapped unsubscribe request
 * on the same encrypted channel before removing the stream. Closed handles ignore late frames.
 */
class SubscriptionHandle internal constructor(
    /** Unique RPC request id that opened this stream; streaming events reuse the same id. */
    val id: String,
    val method: String,
    /** Resolved unsubscribe method, or null when the host ends this stream only on socket close. */
    val unsubscribeMethod: String?,
    initialClosed: Boolean,
    initialError: RuntimeCallError?,
    private val onClose: (() -> Unit)?,
) {
    private val lock = Any()
    private var closed = initialClosed
    private var errorValue: RuntimeCallError? = initialError
    private var subscriptionIdValue: String? = null

    val isClosed: Boolean
        get() = synchronized(lock) { closed }

    /** Failure that closed this stream, if any (local refusal, error envelope, disconnect). */
    val error: RuntimeCallError?
        get() = synchronized(lock) { errorValue }

    /** Host-named subscription id captured from stream results (e.g. accounts.subscribe ready). */
    val subscriptionId: String?
        get() = synchronized(lock) { subscriptionIdValue }

    fun close() {
        if (isClosed) return
        val closer = onClose
        if (closer == null) {
            markClosedInternal(null)
            return
        }
        closer.invoke()
    }

    internal fun setSubscriptionIdInternal(value: String) {
        synchronized(lock) { subscriptionIdValue = value }
    }

    internal fun markClosedInternal(error: RuntimeCallError?) {
        synchronized(lock) {
            closed = true
            errorValue = error
        }
    }

    override fun toString(): String =
        "SubscriptionHandle(id=$id, method=$method, unsubscribeMethod=$unsubscribeMethod, " +
            "closed=$isClosed, errorKind=${error?.let { OrcaRpcErrors.kindOf(it) }})"
}
