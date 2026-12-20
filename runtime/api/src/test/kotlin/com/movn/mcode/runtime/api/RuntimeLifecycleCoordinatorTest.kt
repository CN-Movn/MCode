package com.movn.mcode.runtime.api

import com.movn.mcode.core.model.RuntimeLeaseKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeLifecycleCoordinatorTest {
    private var now = 1_000L
    private val coordinator = RuntimeLifecycleCoordinator(idleGraceMillis = 3_000L) { now }

    @Test
    fun `foreground with no work stays warm and does not require wake locks`() {
        val snapshot = coordinator.evaluate()
        assertEquals(LifecycleDirective.KEEP_WARM, snapshot.directive)
        assertFalse(snapshot.foregroundServiceRequired)
        assertFalse(snapshot.keepAwakeRequired)
        assertNull(snapshot.stopDueAtMillis)
    }

    @Test
    fun `active lease holds foreground service and wake lock even in background`() {
        coordinator.acquire("turn-1", RuntimeLeaseKind.AGENT_TURN)
        coordinator.setAppForeground(false)
        now += 10_000
        val snapshot = coordinator.evaluate()
        assertEquals(LifecycleDirective.HOLD_AWAKE, snapshot.directive)
        assertTrue(snapshot.foregroundServiceRequired)
        assertTrue(snapshot.keepAwakeRequired)
        assertNull(snapshot.stopDueAtMillis)
    }

    @Test
    fun `background idle stops only after grace window and foreground cancels pending stop`() {
        coordinator.setAppForeground(false)
        now += 1_000
        assertEquals(2_000L, coordinator.millisUntilStopDue())
        assertEquals(LifecycleDirective.KEEP_WARM, coordinator.evaluate().directive)

        now += 2_000
        assertEquals(LifecycleDirective.STOP_IDLE_RUNTIME, coordinator.evaluate().directive)

        coordinator.setAppForeground(true)
        assertEquals(LifecycleDirective.KEEP_WARM, coordinator.evaluate().directive)
        assertNull(coordinator.snapshot.stopDueAtMillis)
    }

    @Test
    fun `releasing last lease in background starts the idle grace window`() {
        val lease = coordinator.acquire("run", RuntimeLeaseKind.BOT_RUN)
        coordinator.setAppForeground(false)
        now += 500
        assertTrue(coordinator.release(lease.id))
        assertFalse(coordinator.release(lease.id)) // idempotent

        assertEquals(4_500L, coordinator.snapshot.stopDueAtMillis)
        now = 4_499
        assertEquals(LifecycleDirective.KEEP_WARM, coordinator.evaluate().directive)
        now = 4_500
        assertEquals(LifecycleDirective.STOP_IDLE_RUNTIME, coordinator.evaluate().directive)

        coordinator.markRuntimeStopped()
        assertNull(coordinator.snapshot.stopDueAtMillis)
    }

    @Test
    fun `acquiring a new lease before deadline cancels planned stop`() {
        coordinator.setAppForeground(false)
        now += 2_500
        coordinator.acquire("login", RuntimeLeaseKind.INTERACTIVE_LOGIN)
        assertNull(coordinator.snapshot.stopDueAtMillis)
        now += 60_000
        assertEquals(LifecycleDirective.HOLD_AWAKE, coordinator.evaluate().directive)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `lease id cannot be silently reused with a different kind`() {
        coordinator.acquire("same-id", RuntimeLeaseKind.AGENT_TURN)
        coordinator.acquire("same-id", RuntimeLeaseKind.TERMINAL_SESSION)
    }
}
