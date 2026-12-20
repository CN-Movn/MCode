package com.movn.mcode.runtime.orca

import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrcaRuntimeProfileTest {
    private val token = "secret-token-0123456789"
    private val publicKeyB64 =
        Base64.getEncoder().encodeToString(TestOrcaCrypto.keyPairFromSecret(ByteArray(32) { 1 }).publicKey())

    private fun pairingUrl(endpoint: String = "ws://127.0.0.1:6768", scope: String = "runtime"): String {
        val json =
            """{"v":2,"endpoint":"$endpoint","deviceToken":"$token","publicKeyB64":"$publicKeyB64","pairedDeviceId":"dev-1","scope":"$scope"}"""
        val code = Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray())
        return "orca://pair?code=$code"
    }

    @Test
    fun launchSpecBuildsLoopbackOnlyCommandAndMinimalEnv() {
        val spec =
            OrcaServerLaunchSpec(
                instanceId = "orca-inst-1",
                userDataPath = "/poc/orca-data",
                port = 6768,
            )
        val command = OrcaServerCommandBuilder.build(spec)
        assertEquals(
            listOf(
                "bin/orca-ide",
                "serve",
                "--json",
                "--bind",
                "127.0.0.1",
                "--pairing-address",
                "127.0.0.1",
                "--port",
                "6768",
            ),
            command.guestArguments,
        )
        assertFalse(command.guestArguments.any { it.contains("allow-public") })
        assertEquals("/poc/orca-data", command.environment["ORCA_USER_DATA_PATH"])
        assertEquals("/tmp", command.environment["TMPDIR"])
        assertEquals("/root", command.environment["HOME"])
        assertEquals("orca-inst-1", command.environment["ORCA_INSTANCE_ID"])

        // Non-loopback binds / bad ports / relative paths are rejected before reaching a process.
        for (bad in listOf("0.0.0.0", "::", "192.168.1.2", "example.com")) {
            assertThrows { spec.copy(bindHost = bad) }
            assertThrows { spec.copy(pairingAddress = bad) }
        }
        assertThrows { spec.copy(port = 0) }
        assertThrows { spec.copy(port = 65536) }
        assertThrows { spec.copy(userDataPath = "relative/path") }
        assertThrows { spec.copy(instanceId = "bad id") }
        assertThrows { spec.copy(guestTmpDir = "/tmp\n--allow-public") }
    }

    @Test
    fun readyParserAcceptsRealShapeAndRedactsPairingSecrets() {
        val url = pairingUrl()
        val ready =
            """{"type":"orca_server_ready","schemaVersion":1,"runtimeId":"rt-1","endpoint":"ws://127.0.0.1:6768","boundEndpoint":"ws://127.0.0.1:6768","advertisedEndpoint":"ws://127.0.0.1:6768","pairing":{"available":true,"url":"$url","endpoint":"ws://127.0.0.1:6768","scope":"runtime"},"health":{"buildVersion":"0.1.0+976371d86273","nodeVersion":"24.22.3","arch":"x64","terminalDaemon":{"state":"live","preflight":{"note":"ignored nested"},"selfTest":{"ok":true,"verdict":"healthy"}},"profileStateAuthority":{"backend":"sqlite"}}}"""
        val parsed = OrcaReadyParser.parseLine(ready)
        assertNotNull(parsed)
        parsed!!
        assertEquals("rt-1", parsed.runtimeId)
        assertEquals("ws://127.0.0.1:6768", parsed.boundEndpoint)
        assertEquals("runtime", parsed.scope)
        assertEquals("0.1.0+976371d86273", parsed.buildVersion)
        assertEquals("24.22.3", parsed.nodeVersion)
        assertEquals("x64", parsed.arch)
        assertEquals(true, parsed.terminalDaemonHealthy)
        assertEquals("sqlite", parsed.profileStateAuthority)
        assertEquals(token, parsed.pairing.deviceToken)
        val rendered = parsed.toString()
        assertFalse(rendered.contains(token))
        assertFalse(rendered.contains("orca://pair"))
        assertFalse(rendered.contains(parsed.pairing.publicKeyB64))
        // Android layer log lines must be redacted too.
        assertFalse(com.movn.mcode.core.common.SecretRedactor.redact(ready).contains(token))

        // Non-JSON log lines and unrelated JSON events are ignored.
        assertNull(OrcaReadyParser.parseLine("[serve] starting"))
        assertNull(OrcaReadyParser.parseLine("""{"type":"something_else"}"""))
        // Pairing scope mobile is still parseable but supervisor rejects non-runtime scope.
        val mobile = OrcaReadyParser.parseLine(ready.replace("\"scope\":\"runtime\"", "\"scope\":\"mobile\""))
        assertEquals("mobile", mobile?.scope)
    }

    @Test
    fun readyParserRejectsMissingOrMismatchedCredentials() {
        val url = pairingUrl()
        val template =
            """{"type":"orca_server_ready","schemaVersion":1,"endpoint":"ws://127.0.0.1:6768","boundEndpoint":"ws://127.0.0.1:6768","pairing":{"available":true,"url":"$url","scope":"runtime"},"health":{"buildVersion":"1.4.315"}}"""
        assertNotNull(OrcaReadyParser.parseLine(template))
        assertNull(OrcaReadyParser.parseLine(template.replace("\"available\":true", "\"available\":false")))
        assertNull(OrcaReadyParser.parseLine(template.replace(url, "orca://pair?code=bad")))
        assertNull(OrcaReadyParser.parseLine(template.replace("ws://127.0.0.1:6768", "ws://0.0.0.0:6768")))
        assertNull(OrcaReadyParser.parseLine(template.replace("ws://127.0.0.1:6768", "ws://127.0.0.1:9999")))
        assertNull(OrcaReadyParser.parseLine(template.replace("\"schemaVersion\":1", "\"schemaVersion\":2")))
        assertNull(OrcaReadyParser.parseLine(template.replace("\"runtime\"", "\"admin\"")))
    }

    private fun assertThrows(block: () -> Unit) {
        var threw = false
        try {
            block()
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue("expected IllegalArgumentException", threw)
    }
}
