package com.movn.mcode.runtime.orca

import com.movn.mcode.core.model.RuntimeBackendKind
import com.movn.mcode.core.model.RuntimeBackendRef
import com.movn.mcode.core.model.RuntimeLeaseKind
import com.movn.mcode.core.model.RuntimeLifecycleState
import com.movn.mcode.runtime.api.OperationProgress
import com.movn.mcode.runtime.api.RuntimeCallError
import com.movn.mcode.runtime.api.RuntimeLifecycleCoordinator
import com.movn.mcode.runtime.api.RuntimeOperationState
import com.movn.mcode.runtime.api.RuntimeResult
import com.movn.mcode.runtime.api.StartReason
import com.movn.mcode.runtime.api.StopReason
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrcaRuntimeSupervisorTest {
    private val backend =
        RuntimeBackendRef(
            id = "orca-local",
            kind = RuntimeBackendKind.ORCA_LOCAL,
            instanceId = "orca-inst-1",
            displayName = "Orca Local",
        )
    private val spec =
        OrcaServerLaunchSpec(
            instanceId = "orca-inst-1",
            userDataPath = "/poc/orca-data",
            port = 6768,
        )

    private fun pairingCode(scope: String = "runtime", endpoint: String = "ws://127.0.0.1:6768"): OrcaPairingCode {
        val publicKeyB64 =
            Base64.getEncoder().encodeToString(TestOrcaCrypto.keyPairFromSecret(ByteArray(32) { 1 }).publicKey())
        val json =
            """{"v":2,"endpoint":"$endpoint","deviceToken":"tok-supervisor","publicKeyB64":"$publicKeyB64","pairedDeviceId":"dev-1","scope":"$scope"}"""
        val code = Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray())
        return (OrcaPairingCode.parse("orca://pair?code=$code") as OrcaPairingParseResult.Success).pairing
    }

    private fun readyInfo(
        endpoint: String = "ws://127.0.0.1:6768",
        scope: String = "runtime",
        version: String = "0.1.0+test",
        terminalHealthy: Boolean = true,
    ): OrcaReadyInfo =
        OrcaReadyInfo(
            runtimeId = "rt-1",
            endpoint = endpoint,
            boundEndpoint = endpoint,
            advertisedEndpoint = endpoint,
            scope = scope,
            pairing = pairingCode(scope, endpoint),
            buildVersion = version,
            nodeVersion = "24.22.3",
            arch = "x64",
            terminalDaemonState = if (terminalHealthy) "live" else "failed",
            terminalDaemonHealthy = terminalHealthy,
            profileStateAuthority = "sqlite",
        )

    private class FakeHandle(
        val readyInfo: OrcaReadyInfo? = null,
        val completeReady: Boolean = true,
    ) : OrcaServerHandle {
        override val processId: Long? = 4242L
        override val ready = CompletableDeferred<OrcaReadyInfo>()
        override val exited = CompletableDeferred<OrcaProcessExit>()
        var stopCalls = 0
        var forceStopCalls = 0
        var lastStopTimeout: Long = 0

        init {
            if (readyInfo != null && completeReady) ready.complete(readyInfo)
        }

        override suspend fun stop(timeoutMillis: Long) {
            stopCalls++
            lastStopTimeout = timeoutMillis
        }

        override fun forceStop() {
            forceStopCalls++
        }
    }

    private class FakeLauncher(var handle: OrcaServerHandle? = null, var fail: Throwable? = null) : OrcaServerLauncher {
        val specs = CopyOnWriteArrayList<OrcaServerLaunchSpec>()
        override fun launch(spec: OrcaServerLaunchSpec, onLogLine: (String) -> Unit): OrcaServerHandle {
            specs += spec
            fail?.let { throw it }
            return handle ?: error("no handle configured")
        }
    }

    private class FakeArtifacts(
        var installResult: RuntimeResult<String> = RuntimeResult.Success("1.4.315"),
        var updateResult: RuntimeResult<String> = RuntimeResult.Success("1.4.316"),
        var rollbackResult: RuntimeResult<String> = RuntimeResult.Success("1.4.315"),
        var deleteResult: RuntimeResult<Unit> = RuntimeResult.Success(Unit),
    ) : OrcaArtifactManager {
        var installs = 0
        var updates = 0
        var rollbacks = 0
        var deletes = 0
        override suspend fun installOrRepair(onProgress: (OperationProgress) -> Unit): RuntimeResult<String> {
            installs++
            onProgress(OperationProgress("download", 0.5f))
            return installResult
        }

        override suspend fun update(onProgress: (OperationProgress) -> Unit): RuntimeResult<String> {
            updates++
            onProgress(OperationProgress("verify", 0.5f))
            return updateResult
        }

        override suspend fun rollback(onProgress: (OperationProgress) -> Unit): RuntimeResult<String> {
            rollbacks++
            return rollbackResult
        }

        override suspend fun deleteData(): RuntimeResult<Unit> {
            deletes++
            return deleteResult
        }
    }

    @Test
    fun unconfiguredSupervisorReportsHonestUnavailableState() =
        runBlocking {
            withTimeout(5000) {
                val supervisor = OrcaRuntimeSupervisor(backend = backend)
                assertTrue(supervisor.health.value.state is RuntimeLifecycleState.NotInstalled)

                val install = supervisor.installOrRepair()
                val installError = (install as RuntimeResult.Failure).error
                assertTrue(installError is RuntimeCallError.BackendUnavailable)
                assertTrue(supervisor.operation.value is RuntimeOperationState.Failed)

                val start = supervisor.start(StartReason.USER_ACTION)
                val startError = (start as RuntimeResult.Failure).error
                assertTrue(startError is RuntimeCallError.BackendUnavailable)
                assertTrue(supervisor.health.value.state is RuntimeLifecycleState.NotInstalled)

                // Installed but no launcher/spec configured still fails honestly instead of faking Ready.
                val installed = OrcaRuntimeSupervisor(backend = backend, installedVersion = "1.4.315")
                val noLauncher = installed.start(StartReason.USER_ACTION)
                assertTrue((noLauncher as RuntimeResult.Failure).error is RuntimeCallError.BackendUnavailable)
                assertTrue(installed.health.value.state is RuntimeLifecycleState.Stopped)

                val del = supervisor.deleteRuntimeData()
                assertTrue((del as RuntimeResult.Failure).error is RuntimeCallError.BackendUnavailable)
            }
        }

    @Test
    fun startReadyLeaseStopAndFailureTransitions() =
        runBlocking {
            withTimeout(10_000) {
                val ready = readyInfo()
                val handle = FakeHandle(ready)
                val launcher = FakeLauncher(handle)
                val supervisor =
                    OrcaRuntimeSupervisor(
                        backend = backend,
                        launcher = launcher,
                        launchSpec = spec,
                        installedVersion = "1.4.315",
                    )
                assertTrue(supervisor.health.value.state is RuntimeLifecycleState.Stopped)

                // Lease-aware work accounting survives state updates.
                supervisor.noteLease(RuntimeLeaseKind.AGENT_TURN, "turn-1")
                supervisor.noteLease(RuntimeLeaseKind.AGENT_TURN, "turn-1") // idempotent
                supervisor.noteLease(RuntimeLeaseKind.TERMINAL_SESSION, "term-1")
                assertEquals(2, supervisor.health.value.activeWorkCount)
                assertEquals(setOf("turn-1", "term-1"), supervisor.activeLeaseIds())

                val started = supervisor.start(StartReason.ACTIVE_WORK)
                assertTrue("start failed: $started", started is RuntimeResult.Success)
                val health = (started as RuntimeResult.Success).value
                val readyState = health.state as RuntimeLifecycleState.Ready
                assertEquals("0.1.0+test", readyState.version)
                assertEquals(true, readyState.terminalDaemonHealthy)
                assertTrue(readyState.healthDetail!!.contains("node=24.22.3"))
                assertTrue(readyState.healthDetail!!.contains("endpoint=ws://127.0.0.1:6768"))
                assertEquals(2, health.activeWorkCount)
                assertEquals("ws://127.0.0.1:6768", supervisor.activeEndpoint())
                assertNotNull(supervisor.activePairingCode())
                assertTrue(supervisor.operation.value is RuntimeOperationState.Completed)
                assertTrue(supervisor.health.value.state is RuntimeLifecycleState.Ready)

                // Starting an already Ready server is idempotent and does not spawn a second process.
                val startedAgain = supervisor.start(StartReason.USER_ACTION)
                assertTrue(startedAgain is RuntimeResult.Success)
                assertEquals(listOf(spec), launcher.specs.toList())

                supervisor.noteLeaseReleased("turn-1")
                assertEquals(1, supervisor.health.value.activeWorkCount)
                assertTrue(supervisor.health.value.state is RuntimeLifecycleState.Ready)

                val stopped = supervisor.stop(StopReason.IDLE_GRACE_EXPIRED)
                assertTrue(stopped is RuntimeResult.Success)
                assertEquals(1, handle.stopCalls)
                assertTrue(supervisor.health.value.state is RuntimeLifecycleState.Stopped)
                assertNull(supervisor.activePairingCode())
                assertNull(supervisor.activeEndpoint())
                assertEquals(0, supervisor.health.value.activeWorkCount)
                assertTrue(supervisor.operation.value is RuntimeOperationState.Completed)

                // Stopping again is idempotent and does not call the handle again.
                assertTrue(supervisor.stop(StopReason.USER_ACTION) is RuntimeResult.Success)
                assertEquals(1, handle.stopCalls)
            }
        }

    @Test
    fun unexpectedExitBecomesRecoverableFailure() =
        runBlocking {
            withTimeout(10_000) {
                val handle = FakeHandle(readyInfo())
                val supervisor =
                    OrcaRuntimeSupervisor(
                        backend = backend,
                        launcher = FakeLauncher(handle),
                        launchSpec = spec,
                        installedVersion = "1.4.315",
                    )
                assertTrue(supervisor.start(StartReason.USER_ACTION) is RuntimeResult.Success)
                handle.exited.complete(OrcaProcessExit(exitCode = 137, reason = "oom-kill"))
                val deadline = System.currentTimeMillis() + 2000
                while (supervisor.health.value.state !is RuntimeLifecycleState.Failed &&
                    System.currentTimeMillis() < deadline
                ) {
                    delay(10)
                }
                val failed = supervisor.health.value.state as RuntimeLifecycleState.Failed
                assertTrue(failed.recoverable)
                assertTrue(failed.message.contains("137"))
                assertTrue(failed.message.contains("oom-kill"))
                assertNull(supervisor.activePairingCode())
                assertTrue(supervisor.operation.value is RuntimeOperationState.Failed)

                // A new start after crash launch is allowed and uses a fresh handle.
                val secondHandle = FakeHandle(readyInfo(version = "0.1.0+test2"))
                val launcher = FakeLauncher(secondHandle)
                val restarted =
                    OrcaRuntimeSupervisor(
                        backend = backend,
                        launcher = launcher,
                        launchSpec = spec,
                        installedVersion = "1.4.315",
                    )
                assertTrue(restarted.start(StartReason.USER_ACTION) is RuntimeResult.Success)
                assertEquals("0.1.0+test2", (restarted.health.value.state as RuntimeLifecycleState.Ready).version)
            }
        }

    @Test
    fun timeoutAndInvalidReadyPayloadStopTheProcessAndFail() =
        runBlocking {
            withTimeout(10_000) {
                val hanging = FakeHandle(readyInfo(), completeReady = false)
                val timeoutSupervisor =
                    OrcaRuntimeSupervisor(
                        backend = backend,
                        launcher = FakeLauncher(hanging),
                        launchSpec = spec,
                        installedVersion = "1.4.315",
                        readyTimeoutMillis = 60,
                    )
                val result = timeoutSupervisor.start(StartReason.USER_ACTION)
                val error = (result as RuntimeResult.Failure).error
                assertTrue(error is RuntimeCallError.Transport)
                assertEquals(OrcaRpcFailureKind.TIMEOUT, OrcaRpcErrors.kindOf(error))
                assertEquals(1, hanging.stopCalls)
                assertTrue(timeoutSupervisor.health.value.state is RuntimeLifecycleState.Failed)

                // Non-loopback or mobile-scope ready payloads are rejected and the process stopped.
                val mobile = FakeHandle(readyInfo(scope = "mobile"))
                val mobileSupervisor =
                    OrcaRuntimeSupervisor(
                        backend = backend,
                        launcher = FakeLauncher(mobile),
                        launchSpec = spec,
                        installedVersion = "1.4.315",
                    )
                val mobileResult = mobileSupervisor.start(StartReason.USER_ACTION)
                assertTrue(mobileResult is RuntimeResult.Failure)
                assertEquals(1, mobile.stopCalls)
                assertTrue(mobileSupervisor.health.value.state is RuntimeLifecycleState.Failed)

                // Launcher throwing also fails honestly without Ready.
                val throwSupervisor =
                    OrcaRuntimeSupervisor(
                        backend = backend,
                        launcher = FakeLauncher(fail = IllegalStateException("proot missing")),
                        launchSpec = spec,
                        installedVersion = "1.4.315",
                    )
                val thrown = throwSupervisor.start(StartReason.USER_ACTION)
                assertTrue((thrown as RuntimeResult.Failure).error is RuntimeCallError.BackendUnavailable)
                assertTrue(throwSupervisor.health.value.state is RuntimeLifecycleState.Failed)
            }
        }

    @Test
    fun artifactOperationsDelegateAndReportProgress() =
        runBlocking {
            withTimeout(5000) {
                val artifacts = FakeArtifacts()
                val supervisor =
                    OrcaRuntimeSupervisor(
                        backend = backend,
                        installedVersion = "1.4.314",
                        artifactManager = artifacts,
                    )
                val progress = CopyOnWriteArrayList<OperationProgress>()
                val install = supervisor.installOrRepair { progress += it }
                assertTrue(install is RuntimeResult.Success)
                assertTrue((install as RuntimeResult.Success).value.state is RuntimeLifecycleState.Stopped)
                assertTrue(supervisor.health.value.state is RuntimeLifecycleState.Stopped)
                assertEquals(listOf("download"), progress.map { it.stage })
                assertTrue(supervisor.operation.value is RuntimeOperationState.Completed)

                val update = supervisor.update()
                assertTrue(update is RuntimeResult.Success)
                assertEquals(1, artifacts.updates)
                val rollback = supervisor.rollback()
                assertTrue(rollback is RuntimeResult.Success)
                assertEquals(1, artifacts.rollbacks)

                val deleted = supervisor.deleteRuntimeData()
                assertTrue(deleted is RuntimeResult.Success)
                assertEquals(1, artifacts.deletes)
                assertTrue(supervisor.health.value.state is RuntimeLifecycleState.NotInstalled)

                // Failed install keeps honest failure and does not claim installed.
                val failing = OrcaRuntimeSupervisor(
                    backend = backend,
                    artifactManager = FakeArtifacts(installResult = RuntimeResult.Failure(RuntimeCallError.BackendUnavailable("no space"))),
                )
                val failed = failing.installOrRepair()
                assertTrue(failed is RuntimeResult.Failure)
                assertTrue(failing.health.value.state is RuntimeLifecycleState.Failed)
            }
        }

    @Test
    fun supervisorLeaseAwarenessCoordinatesWithRuntimeLifecycleCoordinator() =
        runBlocking {
            withTimeout(5000) {
                var now = 1_000L
                val coordinator = RuntimeLifecycleCoordinator(idleGraceMillis = 500, nowMillis = { now })
                val handle = FakeHandle(readyInfo())
                val supervisor =
                    OrcaRuntimeSupervisor(
                        backend = backend,
                        launcher = FakeLauncher(handle),
                        launchSpec = spec,
                        installedVersion = "1.4.315",
                    )
                assertTrue(supervisor.start(StartReason.USER_ACTION) is RuntimeResult.Success)
                val lease = coordinator.acquire("turn-1", RuntimeLeaseKind.AGENT_TURN)
                supervisor.noteLease(RuntimeLeaseKind.AGENT_TURN, lease.id)
                assertEquals(1, supervisor.health.value.activeWorkCount)
                assertEquals(com.movn.mcode.runtime.api.LifecycleDirective.HOLD_AWAKE, coordinator.snapshot.directive)

                coordinator.setAppForeground(false)
                assertEquals(com.movn.mcode.runtime.api.LifecycleDirective.HOLD_AWAKE, coordinator.snapshot.directive)
                coordinator.release("turn-1")
                supervisor.noteLeaseReleased("turn-1")
                assertEquals(0, supervisor.health.value.activeWorkCount)
                assertEquals(com.movn.mcode.runtime.api.LifecycleDirective.KEEP_WARM, coordinator.snapshot.directive)

                now += 600
                val snapshot = coordinator.evaluate()
                assertEquals(com.movn.mcode.runtime.api.LifecycleDirective.STOP_IDLE_RUNTIME, snapshot.directive)
                assertFalse(snapshot.foregroundServiceRequired)
                val stopped = supervisor.stop(StopReason.IDLE_GRACE_EXPIRED)
                assertTrue(stopped is RuntimeResult.Success)
                coordinator.markRuntimeStopped()
                assertTrue(supervisor.health.value.state is RuntimeLifecycleState.Stopped)
            }
        }
}
