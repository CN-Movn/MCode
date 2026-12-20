package com.movn.mcode.runtime.orca

import com.movn.mcode.core.common.SecretRedactor
import java.nio.charset.StandardCharsets
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrcaPairingCodeTest {
    private val token = "secret-device-token-0123456789abcdef"
    private val publicKey = ByteArray(32) { 7 }
    private val publicKeyB64 = Base64.getEncoder().encodeToString(publicKey)
    private val installationId = "123e4567-e89b-42d3-a456-426614174000"
    private val machineBinding = "A".repeat(43)

    private fun offerJson(
        tokenValue: String = token,
        publicKeyValue: String = publicKeyB64,
        endpoint: String = "ws://127.0.0.1:16768/runtime",
        version: Int = 2,
    ): String =
        buildJsonObject {
            put("v", version)
            put("endpoint", endpoint)
            put("deviceToken", tokenValue)
            put("publicKeyB64", publicKeyValue)
            put("pairedDeviceId", "device-1")
            put("scope", "runtime")
            put(
                "hostDescriptor",
                buildJsonObject {
                    put("installationId", installationId)
                    put("machineBinding", machineBinding)
                },
            )
        }.toString()

    private fun base64UrlCode(json: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray(StandardCharsets.UTF_8))

    private fun assertFailure(
        input: String,
        expected: OrcaPairingFailureReason? = null,
    ): OrcaPairingParseResult.Failure {
        val result = OrcaPairingCode.parse(input)
        assertTrue("expected failure for input length ${input.length}, got $result", result is OrcaPairingParseResult.Failure)
        val failure = result as OrcaPairingParseResult.Failure
        if (expected != null) assertEquals(expected, failure.reason)
        assertFalse("failure message leaked token", failure.message.contains(token))
        assertFalse("failure message echoed pairing code", failure.message.contains(base64UrlCode(offerJson()).take(12)))
        return failure
    }

    @Test
    fun parsesUrlAndBareCodeWithAllFields() {
        val code = base64UrlCode(offerJson())
        for (input in listOf("orca://pair?code=$code", "  orca://pair?code=$code  ", code, "$code\n", "orca://pair?code=$code&extra=1")) {
            val result = OrcaPairingCode.parse(input)
            assertTrue("expected success for $input", result is OrcaPairingParseResult.Success)
            val pairing = (result as OrcaPairingParseResult.Success).pairing
            assertEquals(2, pairing.v)
            assertEquals("ws://127.0.0.1:16768/runtime", pairing.endpoint)
            assertEquals(token, pairing.deviceToken)
            assertEquals(publicKeyB64, pairing.publicKeyB64)
            assertTrue(publicKey.contentEquals(pairing.publicKeyBytes()))
            assertEquals("device-1", pairing.pairedDeviceId)
            assertEquals("runtime", pairing.scope)
            assertEquals(OrcaHostDescriptor(installationId, machineBinding), pairing.hostDescriptor)
            assertEquals(pairing, (OrcaPairingCode.parse(input) as OrcaPairingParseResult.Success).pairing)
            assertEquals("Device token is not part of toString", false, pairing.toString().contains(token))
            assertFalse(pairing.toString().contains(code))
            assertFalse(pairing.toString().contains("secret-device-token"))
            assertFalse(SecretRedactor.containsLikelySecret(pairing.toString()))
            val copy = pairing.publicKeyBytes()
            copy[0] = 0
            assertEquals(7, pairing.publicKeyBytes()[0].toInt())
        }
    }

    @Test
    fun acceptsBareCodeWithOptionalPaddingAndWssEndpoint() {
        val code = base64UrlCode(offerJson(endpoint = "wss://example.com:443/runtime"))
        val padded = code + "=".repeat((4 - code.length % 4) % 4)
        for (input in listOf("orca://pair?code=$padded", padded)) {
            val pairing = OrcaPairingCode.parseOrNull(input)
            assertNotNull(input, pairing)
            assertEquals("wss://example.com:443/runtime", pairing!!.endpoint)
            assertEquals("runtime", pairing.scope)
        }
    }

    @Test
    fun acceptsMinimalOfferWithoutOptionalFieldsAndRelayIsIgnored() {
        val json =
            buildJsonObject {
                put("v", 2)
                put("endpoint", "ws://192.168.1.25:41000/runtime")
                put("deviceToken", "tok")
                put("publicKeyB64", publicKeyB64)
                put(
                    "relay",
                    buildJsonObject {
                        put("v", 1)
                        put("unknown", "ignored")
                    },
                )
            }.toString()
        val pairing = OrcaPairingCode.parseOrNull("orca://pair?code=${base64UrlCode(json)}")
        assertNotNull(pairing)
        assertNull(pairing!!.pairedDeviceId)
        assertNull(pairing.scope)
        assertNull(pairing.hostDescriptor)
        assertEquals("tok", pairing.deviceToken)
    }

    @Test
    fun rejectsEmptyMalformedAndWrappedInputs() {
        assertFailure("", OrcaPairingFailureReason.EMPTY)
        assertFailure("   ", OrcaPairingFailureReason.EMPTY)
        assertFailure("orca://pair?code=", OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD)
        assertFailure("orca://pairing?code=${base64UrlCode(offerJson())}", OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD)
        assertFailure("https://example.com/?code=${base64UrlCode(offerJson())}", OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD)
        assertFailure("orca://pair/extra?code=${base64UrlCode(offerJson())}", OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD)
        assertFailure("Pairing URL: orca://pair?code=${base64UrlCode(offerJson())}", OrcaPairingFailureReason.EXTRA_TEXT_OR_QUOTES)
        assertFailure("'orca://pair?code=${base64UrlCode(offerJson())}'", OrcaPairingFailureReason.EXTRA_TEXT_OR_QUOTES)
        assertFailure("\"${base64UrlCode(offerJson())}\"", OrcaPairingFailureReason.EXTRA_TEXT_OR_QUOTES)
        assertFailure("orca://pair?code=${base64UrlCode(offerJson())} extra", OrcaPairingFailureReason.WHITESPACE_IN_CODE)
        assertFailure("orca://pair?code=" + base64UrlCode(offerJson()).take(10) + " " + base64UrlCode(offerJson()).drop(10), OrcaPairingFailureReason.WHITESPACE_IN_CODE)
        assertFailure("orca://pair?code=not!base64url", OrcaPairingFailureReason.INCOMPLETE_CODE)
        assertFailure("abcde", OrcaPairingFailureReason.INCOMPLETE_CODE) // length % 4 == 1
        assertFailure("a".repeat(OrcaPairingCode.PAIRING_INPUT_MAX_CHARACTERS + 1), OrcaPairingFailureReason.INPUT_TOO_LARGE)
        // Standard base64 alphabet (+, /) is rejected for strict base64url coupling codes.
        assertFailure(base64UrlCode(offerJson()).replace('-', '+').replace('_', '/') + "+/", OrcaPairingFailureReason.INCOMPLETE_CODE)
        val huge = byteArrayOf(0xff.toByte(), 0xfe.toByte())
        assertFailure(
            Base64.getUrlEncoder().withoutPadding().encodeToString(huge),
            OrcaPairingFailureReason.INCOMPLETE_CODE,
        )
    }

    @Test
    fun rejectsInvalidPayloadFieldsWithoutLeakingToken() {
        fun failureFor(json: String): OrcaPairingFailureReason {
            val code = base64UrlCode(json)
            val result = OrcaPairingCode.parse("orca://pair?code=$code")
            assertTrue("expected failure for $json", result is OrcaPairingParseResult.Failure)
            val failure = result as OrcaPairingParseResult.Failure
            assertFalse(failure.message.contains(token))
            assertFalse(failure.message.contains(code))
            return failure.reason
        }

        assertEquals(
            OrcaPairingFailureReason.UNSUPPORTED_VERSION,
            failureFor(offerJson(version = 1)),
        )
        assertEquals(
            OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD,
            failureFor("""{"v":2,"endpoint":"ws://127.0.0.1:1"}"""),
        )
        assertEquals(
            OrcaPairingFailureReason.INVALID_TOKEN,
            failureFor(offerJson(tokenValue = "")),
        )
        assertEquals(
            OrcaPairingFailureReason.INVALID_TOKEN,
            failureFor(offerJson(tokenValue = "$token\n")),
        )
        assertEquals(
            OrcaPairingFailureReason.INVALID_PUBLIC_KEY,
            failureFor(offerJson(publicKeyValue = Base64.getEncoder().encodeToString(ByteArray(31)))),
        )
        assertEquals(
            OrcaPairingFailureReason.INVALID_PUBLIC_KEY,
            failureFor(offerJson(publicKeyValue = publicKeyB64.trimEnd('='))),
        )
        assertEquals(
            OrcaPairingFailureReason.INVALID_PUBLIC_KEY,
            failureFor(offerJson(publicKeyValue = "!".repeat(44))),
        )

        val invalidEndpoints =
            listOf(
                "http://127.0.0.1:16768",
                "https://127.0.0.1:16768",
                "ws://user:pass@127.0.0.1:16768",
                "ws://127.0.0.1:0",
                "ws://0.0.0.0:16768",
                "ws://127.0.0.1:16768#frag",
                "ws://127.0.0.1:16768/runtime#frag",
                "ws://",
                "not-a-url",
            )
        for (endpoint in invalidEndpoints) {
            assertEquals(
                "endpoint $endpoint",
                OrcaPairingFailureReason.INVALID_ENDPOINT,
                failureFor(offerJson(endpoint = endpoint)),
            )
        }

        assertEquals(
            OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD,
            failureFor(offerJson().replace(""""scope":"runtime"""", """"scope":"admin"""")),
        )
        assertEquals(
            OrcaPairingFailureReason.INCOMPATIBLE_PAYLOAD,
            failureFor(offerJson().replace(""""pairedDeviceId":"device-1"""", """"pairedDeviceId":null""")),
        )
        assertEquals(
            OrcaPairingFailureReason.INVALID_HOST_DESCRIPTOR,
            failureFor(offerJson().replace(installationId, "not-a-uuid")),
        )
        assertEquals(
            OrcaPairingFailureReason.INVALID_HOST_DESCRIPTOR,
            failureFor(offerJson().replace(machineBinding, "short")),
        )
        assertEquals(
            OrcaPairingFailureReason.INVALID_HOST_DESCRIPTOR,
            failureFor("""{"v":2,"endpoint":"ws://127.0.0.1:1","deviceToken":"t","publicKeyB64":"$publicKeyB64","hostDescriptor":null}"""),
        )
        assertEquals(
            OrcaPairingFailureReason.INCOMPLETE_CODE,
            failureFor("{not-json"),
        )
    }

    @Test
    fun rawOfferJsonWithInvalidUtf8IsRejectedSafely() {
        val code = Base64.getUrlEncoder().withoutPadding().encodeToString(byteArrayOf(0xc3.toByte(), 0x28))
        val result = OrcaPairingCode.parse(code)
        assertTrue(result is OrcaPairingParseResult.Failure)
        assertEquals(OrcaPairingFailureReason.INCOMPLETE_CODE, (result as OrcaPairingParseResult.Failure).reason)
    }
}
