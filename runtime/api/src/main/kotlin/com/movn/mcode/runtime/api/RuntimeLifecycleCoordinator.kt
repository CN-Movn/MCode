package com.movn.mcode.runtime.api

import com.movn.mcode.core.model.RuntimeLeaseKind

data class RuntimeLease(
    val id: String,
    val kind: RuntimeLeaseKind,
    val label: String,
    val acquiredAtMillis: Long,
)

enum class LifecycleDirective {
    /** No work and no warm runtime expectation; a running idle server should stop. */
    STOP_IDLE_RUNTIME,

    /** Runtime may stay warm (foreground) or is inside its idle grace window. */
    KEEP_WARM,

    /** At least one real work lease exists: hold foreground service and wake locks. */
    HOLD_AWAKE,
}

data class RuntimeLifecycleSnapshot(
    val activeLeases: List<RuntimeLease>,
    val appInForeground: Boolean,
    val idleSinceMillis: Long?,
    val stopDueAtMillis: Long?,
    val directive: LifecycleDirective,
) {
    val hasActiveWork: Boolean get() = activeLeases.isNotEmpty()
    val foregroundServiceRequired: Boolean get() = activeLeases.isNotEmpty()
    val keepAwakeRequired: Boolean get() = activeLeases.isNotEmpty()
    val runtimeWarmRequired: Boolean get() = appInForeground || activeLeases.isNotEmpty()
}

/**
 * Pure lifecycle policy for resident agent runtimes (Orca and future backends).
 *
 * - Active leases always require the foreground service and wake lock, even in background.
 * - With no leases and the app in background, the runtime is kept for [idleGraceMillis] and then
 *   becomes eligible for a graceful stop.
 * - Returning to foreground or acquiring a lease before the deadline cancels the pending stop.
 * - Duplicate releases are idempotent; a lease id cannot be overwritten by a different kind.
 *
 * Android FGS/WakeLock adapters observe [snapshot] and translate directives into system calls.
 */
class RuntimeLifecycleCoordinator(
    private val idleGraceMillis: Long,
    private val nowMillis: () -> Long,
) {
    init {
        require(idleGraceMillis >= 0) { "idleGraceMillis must not be negative" }
    }

    private val leases = linkedMapOf<String, RuntimeLease>()
    private var appInForeground: Boolean = true
    private var idleSinceMillis: Long? = null
    private var stopDueAtMillis: Long? = null
    private var lastStoppedAtMillis: Long? = null

    var snapshot: RuntimeLifecycleSnapshot = buildSnapshot()
        private set

    fun acquire(leaseId: String, kind: RuntimeLeaseKind, label: String = kind.name): RuntimeLease {
        require(leaseId.isNotBlank()) { "leaseId must not be blank" }
        val existing = leases[leaseId]
        if (existing != null) {
            require(existing.kind == kind) {
                "lease $leaseId is already held for ${existing.kind}, cannot reuse for $kind"
            }
            return existing
        }
        val lease = RuntimeLease(leaseId, kind, label, nowMillis())
        leases[leaseId] = lease
        cancelIdleWindow()
        refresh()
        return lease
    }

    /** Returns true when a lease was actually released; false for an unknown or already released id. */
    fun release(leaseId: String): Boolean {
        val removed = leases.remove(leaseId) ?: return false
        if (leases.isEmpty() && !appInForeground) {
            scheduleIdleWindow(nowMillis())
        } else {
            cancelIdleWindow()
        }
        refresh()
        assert(removed.id == leaseId)
        return true
    }

    fun setAppForeground(foreground: Boolean) {
        if (appInForeground == foreground) return
        appInForeground = foreground
        when {
            foreground -> cancelIdleWindow()
            leases.isEmpty() -> scheduleIdleWindow(nowMillis())
            else -> cancelIdleWindow()
        }
        refresh()
    }

    /** Call after the runtime process actually stopped so the idle marker resets. */
    fun markRuntimeStopped() {
        lastStoppedAtMillis = nowMillis()
        cancelIdleWindow()
        refresh()
    }

    /** Evaluates time-based directives; call on each tick/alarm while waiting for an idle stop. */
    fun evaluate(): RuntimeLifecycleSnapshot {
        refresh()
        return snapshot
    }

    /** Remaining milliseconds until a stop becomes due, or null when no stop is pending. */
    fun millisUntilStopDue(): Long? {
        val due = stopDueAtMillis ?: return null
        return (due - nowMillis()).coerceAtLeast(0L)
    }

    private fun scheduleIdleWindow(now: Long) {
        idleSinceMillis = now
        stopDueAtMillis = now + idleGraceMillis
    }

    private fun cancelIdleWindow() {
        idleSinceMillis = null
        stopDueAtMillis = null
    }

    private fun refresh() {
        snapshot = buildSnapshot()
    }

    private fun buildSnapshot(): RuntimeLifecycleSnapshot {
        val now = nowMillis()
        val directive =
            when {
                leases.isNotEmpty() -> LifecycleDirective.HOLD_AWAKE
                !appInForeground && stopDueAtMillis != null && now >= stopDueAtMillis!! ->
                    LifecycleDirective.STOP_IDLE_RUNTIME
                else -> LifecycleDirective.KEEP_WARM
            }
        return RuntimeLifecycleSnapshot(
            activeLeases = leases.values.toList(),
            appInForeground = appInForeground,
            idleSinceMillis = idleSinceMillis,
            stopDueAtMillis = stopDueAtMillis,
            directive = directive,
        )
    }
}
