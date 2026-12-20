package com.movn.mcode.runtime.orca

import com.movn.mcode.core.common.SecretRedactor
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Host-agnostic launch description for Orca Headless Server inside MCode's PRoot Debian guest.
 *
 * Security invariants enforced at construction:
 * - only loopback bind/pairing addresses are accepted (no `--allow-public` ever emitted);
 * - data/instance identifiers cannot carry control characters or argument injection;
 * - the caller (Android layer) supplies the PRoot wrapper command through
 *   [ProcessBuilderOrcaLauncher]'s [OrcaProcessSpec] factory.
 */
data class OrcaServerLaunchSpec(
    val instanceId: String,
    val userDataPath: String,
    val port: Int,
    val bindHost: String = "127.0.0.1",
    val pairingAddress: String = "127.0.0.1",
    val guestHome: String = "/root",
    val guestTmpDir: String = "/tmp",
) {
    init {
        require(instanceId.isNotBlank() && instanceId.length <= 128 && instanceId.none { it.isISOControl() || it.isWhitespace() }) {
            "Invalid Orca instance id"
        }
        require(userDataPath.startsWith("/") && userDataPath.length <= 1024 && userDataPath.none { it.isISOControl() }) {
            "Orca userDataPath must be an absolute guest path without control characters"
        }
        require(port in 1..65535) { "Orca port must be in 1..65535" }
        require(isLoopbackHost(bindHost)) { "Orca server may only bind to a loopback address" }
        require(isLoopbackHost(pairingAddress)) { "Orca pairing address must be loopback" }
        require(guestHome.startsWith("/") && guestHome.none { it.isISOControl() }) { "Invalid guest home" }
        require(guestTmpDir.startsWith("/") && guestTmpDir.none { it.isISOControl() }) { "Invalid guest temp dir" }
    }

    private fun isLoopbackHost(value: String): Boolean =
        value == "127.0.0.1" || value == "localhost" || value == "::1"
}

/** Guest arguments and environment for launching Orca Headless Server. */
data class OrcaServerCommand(
    val guestArguments: List<String>,
    val environment: Map<String, String>,
)

object OrcaServerCommandBuilder {
    /**
     * Builds `bin/orca-ide serve --json --bind 127.0.0.1 --pairing-address 127.0.0.1 --port N`
     * with the minimal guest environment from architecture §3.3. Never adds `--allow-public`.
     */
    fun build(spec: OrcaServerLaunchSpec): OrcaServerCommand =
        OrcaServerCommand(
            guestArguments =
                listOf(
                    "bin/orca-ide",
                    "serve",
                    "--json",
                    "--bind",
                    spec.bindHost,
                    "--pairing-address",
                    spec.pairingAddress,
                    "--port",
                    spec.port.toString(),
                ),
            environment =
                linkedMapOf(
                    "ORCA_USER_DATA_PATH" to spec.userDataPath,
                    "ORCA_INSTANCE_ID" to spec.instanceId,
                    "HOME" to spec.guestHome,
                    "TMPDIR" to spec.guestTmpDir,
                    "TMP" to spec.guestTmpDir,
                    "TEMP" to spec.guestTmpDir,
                ),
        )
}

/** Parsed `orca_server_ready` startup JSON. Pairing credentials are redacted from toString. */
data class OrcaReadyInfo(
    val runtimeId: String?,
    val endpoint: String,
    val boundEndpoint: String,
    val advertisedEndpoint: String?,
    val scope: String?,
    val pairing: OrcaPairingCode,
    val buildVersion: String,
    val nodeVersion: String?,
    val arch: String?,
    val terminalDaemonState: String?,
    val terminalDaemonHealthy: Boolean?,
    val profileStateAuthority: String?,
) {
    override fun toString(): String =
        "OrcaReadyInfo(endpoint=$boundEndpoint, buildVersion=$buildVersion, nodeVersion=$nodeVersion, " +
            "arch=$arch, scope=$scope, terminalDaemonState=$terminalDaemonState, " +
            "terminalDaemonHealthy=$terminalDaemonHealthy, pairing=<redacted>)"
}

/** Strict parser for the single-line startup readiness JSON printed by `orca-ide serve --json`. */
object OrcaReadyParser {
    fun parseLine(line: String): OrcaReadyInfo? {
        val trimmed = line.trim()
        if (!trimmed.startsWith("{")) return null
        val root = try {
            Json.parseToJsonElement(trimmed) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: return null
        if (root.string("type") != "orca_server_ready") return null
        val schema = root.int("schemaVersion")
        if (schema != null && schema != 1) return null
        val endpoint = root.string("endpoint") ?: return null
        val boundEndpoint = root.string("boundEndpoint") ?: endpoint
        if (OrcaEndpointRules.normalizeWebSocketEndpoint(endpoint) == null) return null
        if (OrcaEndpointRules.normalizeWebSocketEndpoint(boundEndpoint) == null) return null
        val advertisedEndpoint = root.string("advertisedEndpoint")
        val pairingObject = root["pairing"] as? JsonObject ?: return null
        if (pairingObject.boolean("available") != true) return null
        val pairingUrl = pairingObject.string("url") ?: return null
        val parsed = OrcaPairingCode.parse(pairingUrl) as? OrcaPairingParseResult.Success ?: return null
        val pairing = parsed.pairing
        val pairingScope = pairingObject.string("scope") ?: pairing.scope
        val endpointMatches =
            pairing.endpoint == endpoint ||
                pairing.endpoint == boundEndpoint ||
                (advertisedEndpoint != null && pairing.endpoint == advertisedEndpoint)
        if (!endpointMatches) return null
        if (pairingScope != null && pairingScope != "runtime" && pairingScope != "mobile") return null

        val health = root["health"] as? JsonObject
        val terminalDaemon = health?.get("terminalDaemon") as? JsonObject
        val selfTest = terminalDaemon?.get("selfTest") as? JsonObject
        val terminalState = terminalDaemon?.string("state")
        val selfTestOk = selfTest?.boolean("ok")
        val healthy =
            when {
                selfTestOk != null -> selfTestOk
                terminalState != null -> terminalState == "live"
                else -> null
            }
        val authority = (health?.get("profileStateAuthority") as? JsonObject)?.string("backend")
        return OrcaReadyInfo(
            runtimeId = root.string("runtimeId"),
            endpoint = endpoint,
            boundEndpoint = boundEndpoint,
            advertisedEndpoint = advertisedEndpoint,
            scope = pairingScope,
            pairing = pairing,
            buildVersion = health?.string("buildVersion") ?: health?.string("version") ?: "",
            nodeVersion = health?.string("nodeVersion"),
            arch = health?.string("arch"),
            terminalDaemonState = terminalState,
            terminalDaemonHealthy = healthy,
            profileStateAuthority = authority,
        )
    }
}

/** Exit summary of a supervised Orca server process. */
data class OrcaProcessExit(
    val exitCode: Int?,
    val reason: String?,
)

/** Running server process abstraction; tests provide fakes. */
interface OrcaServerHandle {
    val processId: Long?
    val ready: CompletableDeferred<OrcaReadyInfo>
    val exited: CompletableDeferred<OrcaProcessExit>

    suspend fun stop(timeoutMillis: Long = DEFAULT_STOP_TIMEOUT_MS)

    fun forceStop()

    companion object {
        const val DEFAULT_STOP_TIMEOUT_MS = 5_000L
    }
}

/**
 * Launches the server process. Implementations must never print or pass pairing URLs to
 * [onLogLine] unredacted; [ProcessBuilderOrcaLauncher] redacts every line before forwarding.
 */
interface OrcaServerLauncher {
    fun launch(
        spec: OrcaServerLaunchSpec,
        onLogLine: (String) -> Unit = {},
    ): OrcaServerHandle
}

/** Concrete OS process invocation (for PRoot the Android layer supplies the proot argv here). */
data class OrcaProcessSpec(
    val program: String,
    val arguments: List<String>,
    val environment: Map<String, String> = emptyMap(),
    val workingDirectory: String? = null,
)

/**
 * [OrcaServerLauncher] backed by `java.lang.ProcessBuilder`. Works on JVM and Android.
 * The provided [specFactory] translates [OrcaServerLaunchSpec] into the PRoot argv/env
 * (the Android integration layer owns rootfs paths and bind mounts).
 */
class ProcessBuilderOrcaLauncher(
    private val specFactory: (OrcaServerLaunchSpec) -> OrcaProcessSpec,
) : OrcaServerLauncher {
    override fun launch(
        spec: OrcaServerLaunchSpec,
        onLogLine: (String) -> Unit,
    ): OrcaServerHandle {
        val processSpec = specFactory(spec)
        val command = listOf(processSpec.program) + processSpec.arguments
        val builder = ProcessBuilder(command)
        if (processSpec.environment.isNotEmpty()) {
            builder.environment().putAll(processSpec.environment)
        }
        processSpec.workingDirectory?.let { builder.directory(File(it)) }
        builder.redirectErrorStream(true)
        val process = builder.start()
        val ready = CompletableDeferred<OrcaReadyInfo>()
        val exited = CompletableDeferred<OrcaProcessExit>()
        val stopped = AtomicBoolean(false)
        val pid = readPid(process)

        Thread(
            {
                try {
                    process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (!ready.isCompleted) {
                                OrcaReadyParser.parseLine(line)?.let { info ->
                                    ready.complete(info)
                                }
                            }
                            try {
                                onLogLine(SecretRedactor.redact(line))
                            } catch (_: Exception) {
                                // Log sink failures must not break process startup.
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Stream closed when the process exits.
                }
            },
            "orca-server-stdout",
        ).apply {
            isDaemon = true
            start()
        }
        Thread(
            {
                val code = try {
                    process.waitFor()
                } catch (_: Exception) {
                    null
                }
                if (!ready.isCompleted) {
                    ready.completeExceptionally(
                        IllegalStateException("Orca server exited before becoming ready (code=$code)"),
                    )
                }
                exited.complete(OrcaProcessExit(exitCode = code, reason = if (stopped.get()) "stopped" else "exited"))
            },
            "orca-server-wait",
        ).apply {
            isDaemon = true
            start()
        }
        return object : OrcaServerHandle {
            override val processId: Long? = pid
            override val ready: CompletableDeferred<OrcaReadyInfo> = ready
            override val exited: CompletableDeferred<OrcaProcessExit> = exited

            override suspend fun stop(timeoutMillis: Long) {
                stopped.set(true)
                process.destroy()
                val finished = try {
                    process.waitFor(timeoutMillis.coerceAtLeast(0), TimeUnit.MILLISECONDS)
                } catch (_: Exception) {
                    false
                }
                if (!finished) {
                    process.destroyForcibly()
                }
            }

            override fun forceStop() {
                stopped.set(true)
                process.destroyForcibly()
            }
        }
    }

    private fun readPid(process: Process): Long? =
        try {
            (process.javaClass.getMethod("pid").invoke(process) as? Number)?.toLong()
        } catch (_: Exception) {
            null
        }
}

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.int(key: String): Int? =
    (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toIntOrNull()

private fun JsonObject.boolean(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toBooleanStrictOrNull()
