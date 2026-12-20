package com.movn.mcode.runtime.orca

import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class OrcaE2eeV2Test {
    private val crypto = TestOrcaCrypto()
    private val clientSecret = ByteArray(32) { 2 }
    private val desktopSecret = ByteArray(32) { 1 }
    private val clientKeyPair = TestOrcaCrypto.keyPairFromSecret(clientSecret)
    private val desktopKeyPair = TestOrcaCrypto.keyPairFromSecret(desktopSecret)
    private val clientNonce = ByteArray(32) { 3 }
    private val desktopNonce = ByteArray(32) { 4 }

    private val transcriptHashB64 = "lrzVHayp1gGAmrlRw2TYcxYz1FiBlK4Y7gzgT90BuKA="
    private val mobileToDesktopKeyHex = "c06fa12fb48b46a841cfaa9387b8ced4eae611f03a5da5d6a3339e8abb50cee9"
    private val desktopToMobileKeyHex = "4b6dd00d818de683537f225dafe680e1e112485374f4b7f763a501b73d59858b"
    private val sessionIdHex = "9e206441b38e8898c704beb11a1c62ffcffa638cdae9148db2c3976273e674c1"

    private val helloJson =
        """{"type":"e2ee_hello","v":2,"clientPublicKeyB64":"zo060cy2M+x7cMF4FKXHbs0CloUFDTRHRboFhw5YfVk=","clientNonceB64":"AwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwM=","capabilities":{"framing":[2],"payloadKinds":["text","binary"]},"context":{"protocol":"orca-mobile-e2ee","initiator":"mobile","responder":"desktop","transport":"direct"}}"""
    private val readyJson =
        """{"type":"e2ee_ready","v":2,"desktopPublicKeyB64":"pOCSkrZRwni5dyxWn1+puxPZBrRqtoyd+dwrRAn4ogk=","clientNonceB64":"AwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwM=","desktopNonceB64":"BAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQ=","selection":{"framing":2,"payloadKinds":["text","binary"]},"context":{"protocol":"orca-mobile-e2ee","initiator":"mobile","responder":"desktop","transport":"direct"}}"""

    private val authFrameB64 =
        "niBkQbOOiJjHBL6xAgAAAAAAAAAAAAAANFDQmBwUARO2w5BZPSe3uvaUenBkJnmk9/vu5byp8asFkO+LnbiNdx4xoK2qE7mH49fDuWLSt/HPeU9YwH9LG8XJ9OTpSeoihaDxvVAr1NRbufs01Lh1dbUCtl6HoxNWdZ77DUMLynxPnC2ope6rpnyuEFC+vShP4oaZRifFHCt5JqD+XiMk8w9iiFKWDcUpdyeNDMwXvs0uVueGKnd7conss4Jngi02U3nmKdUMU1A="
    private val ackFrameB64 =
        "niBkQbOOiJjHBL6xAgEAAAAAAAAAAAAAy/3L6qYtQC+MTd7eVpG3cWATBy7xyzas4EtM+H+gIGv//5CiQXJrth9bLOQOKJxGSQ5FGbEA+xs/AwoqylC1wj1X/1jf9fTfG+diSuWqF9L2HQxPbal/AMvQbqHqSLxMfVyKE6SmJ17F+HYb7nRT4pQ5xpOj43aQMg8QoOOj7VIYu0m1P6pG2c6WY5e8pQ9loSEqzB2KanPk7+ek/h8pCg=="
    private val req1FrameB64 =
        "niBkQbOOiJjHBL6xAgAAAAAAAAAAAAAB5l14GTQlIH8+XUXHe9Rqf/VOKx8/aAC6MDYhB6HHCEa6z5T4F1Rlxu6PqT40aQYUZEkKkT7WRSbTjN5Rvp/a+BiAqODZX3rwYjc7d0WW89nHZWDUxmieXKWKpTu92Dz1kRWFM3ua06nRIw=="
    private val resp1FrameB64 =
        "niBkQbOOiJjHBL6xAgEAAAAAAAAAAAABwe0NNkmWm6VTR7rUrbw+HSV680g8KvbJiArks5YiEeEhYs4c4EXPShmZML+Udpv8KSElIWDVPvekBfCJZDcp3iI7yZ4l8c945lti0CEQSX3m41f9pClZ4jmIojVIvhFpoScuJXuiAyKlKME0TV2qfg=="

    private fun newSession(): OrcaE2eeV2ClientSession =
        OrcaE2eeV2ClientSession.create(
            crypto = crypto,
            pinnedDesktopPublicKey = desktopKeyPair.publicKey(),
            clientKeyPair = clientKeyPair,
            clientNonce = clientNonce,
        )

    private fun readySession(): OrcaE2eeV2ClientSession =
        newSession().also { session ->
            val acceptance = session.acceptReadyText(readyJson)
            assertTrue("expected ready accepted, got $acceptance", acceptance is OrcaReadyAcceptance.Accepted)
        }

    @Test
    fun cryptoReferenceVectorsMatchTweetNaCl() {
        assertEquals("zo060cy2M+x7cMF4FKXHbs0CloUFDTRHRboFhw5YfVk=", b64(clientKeyPair.publicKey()))
        assertEquals("pOCSkrZRwni5dyxWn1+puxPZBrRqtoyd+dwrRAn4ogk=", b64(desktopKeyPair.publicKey()))
        val sharedFromClient = crypto.sharedKey(clientSecret, desktopKeyPair.publicKey())
        val sharedFromDesktop = crypto.sharedKey(desktopSecret, clientKeyPair.publicKey())
        assertEquals("18a99320f3488fa18a04239715d8ee738065e65c3d4b2898522d6c3d4ead588c", hex(sharedFromClient))
        assertTrue(sharedFromClient.contentEquals(sharedFromDesktop))

        val key = ByteArray(32) { 0x11 }
        val nonce = ByteArray(24) { 0x22 }
        val sealed = crypto.secretboxSeal("hello".toByteArray(), nonce, key)
        assertEquals("xgCsY1zlbr89Y2x7DAw2Kt1720iW", b64(sealed))
        assertEquals("hello", String(crypto.secretboxOpen(sealed, nonce, key)!!))
        val tampered = sealed.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 1).toByte() }
        assertNull(crypto.secretboxOpen(tampered, nonce, key))
        assertNull(crypto.secretboxOpen(sealed, nonce, key.copyOf().also { it[0] = 0 }))
    }

    @Test
    fun helloTranscriptAndKeyScheduleMatchVectors() {
        val session = newSession()
        assertEquals(helloJson, session.helloText)
        val parsedHello = Json.parseToJsonElement(helloJson)
        assertEquals(helloJson, parsedHello.toString())
        assertFalse(session.isReady)
        assertNull(session.transcriptHashB64)

        val acceptance = session.acceptReadyText(readyJson)
        assertTrue(acceptance is OrcaReadyAcceptance.Accepted)
        assertTrue(session.isReady)
        assertEquals(transcriptHashB64, session.transcriptHashB64)
        assertEquals("xsalsa20-poly1305", session.selectedCipher)

        val handshake = OrcaE2eeV2Contract.validateHandshake(parsedHello, Json.parseToJsonElement(readyJson))
        assertNotNull(handshake)
        handshake!!
        val transcript = OrcaE2eeV2Contract.encodeTranscript(handshake)
        assertEquals(1317, transcript.size)
        assertEquals(
            "96bcd51daca9d601809ab951c364d8731633d4588194ae18ee0ce04fdd01b8a0",
            hex(OrcaDigest.sha256(transcript)),
        )
        val schedule =
            OrcaE2eeV2KeyDerivation.derive(
                sharedSecret = crypto.sharedKey(clientSecret, desktopKeyPair.publicKey()),
                transcript = transcript,
                clientNonce = clientNonce,
                desktopNonce = desktopNonce,
            )
        assertEquals(mobileToDesktopKeyHex, hex(schedule.mobileToDesktopKey))
        assertEquals(desktopToMobileKeyHex, hex(schedule.desktopToMobileKey))
        assertEquals(sessionIdHex, hex(schedule.sessionId))
        assertEquals(transcriptHashB64, b64(schedule.transcriptHash))
        assertFalse(schedule.toString().contains(mobileToDesktopKeyHex))
    }

    @Test
    fun relayTranscriptMatchesUpstreamFixtureHash() {
        val relaySession =
            OrcaE2eeV2ClientSession.create(
                crypto = crypto,
                pinnedDesktopPublicKey = desktopKeyPair.publicKey(),
                clientKeyPair = clientKeyPair,
                clientNonce = clientNonce,
                transport = OrcaE2eeV2Contract.TRANSPORT_RELAY,
                relayHostId = "AbCdEf0123_-xyZ9",
            )
        val relayReady =
            buildJsonObject {
                put("type", "e2ee_ready")
                put("v", 2)
                put("desktopPublicKeyB64", b64(desktopKeyPair.publicKey()))
                put("clientNonceB64", b64(clientNonce))
                put("desktopNonceB64", b64(desktopNonce))
                put(
                    "selection",
                    buildJsonObject {
                        put("framing", 2)
                        put("payloadKinds", buildJsonArray { add("text"); add("binary") })
                    },
                )
                put("context", relaySession.helloJson.getValue("context"))
            }
        assertTrue(relaySession.acceptReadyText(relayReady.toString()) is OrcaReadyAcceptance.Accepted)
        // Upstream mobile-e2ee-v2-client-session.test.ts fixture (desktop 0x01, client 0x02, nonces 0x03/0x04).
        assertEquals("0MsOjvXsuyjwleiCNSASug/uFkz8+rYlIfG2h2p5OPk=", relaySession.transcriptHashB64)
    }

    @Test
    fun authAndRpcFrameVectorsMatchAndUseExpectedNonceLayout() {
        val session = readySession()
        val authFrame = session.sealAuth("tok-test")
        assertEquals(authFrameB64, authFrame)

        val authBytes = Base64.getDecoder().decode(authFrame)
        val schedule =
            OrcaE2eeV2KeyDerivation.derive(
                sharedSecret = crypto.sharedKey(clientSecret, desktopKeyPair.publicKey()),
                transcript = OrcaE2eeV2Contract.encodeTranscript(
                    OrcaE2eeV2Contract.validateHandshake(
                        Json.parseToJsonElement(helloJson),
                        Json.parseToJsonElement(readyJson),
                    )!!,
                ),
                clientNonce = clientNonce,
                desktopNonce = desktopNonce,
            )
        val expectedAuthNonce =
            OrcaE2eeV2Framing.encodeNonce(
                schedule.sessionId,
                OrcaFrameDirection.MOBILE_TO_DESKTOP,
                OrcaPayloadKind.TEXT,
                0uL,
            )
        assertTrue(expectedAuthNonce.contentEquals(authBytes.copyOfRange(0, 24)))
        assertEquals(2, authBytes[12].toInt())
        assertEquals(0, authBytes[13].toInt())
        assertEquals(0, authBytes[14].toInt())
        assertEquals(0, authBytes[15].toInt())
        for (index in 16 until 24) assertEquals(0, authBytes[index].toInt())
        val authPlain =
            crypto.secretboxOpen(authBytes.copyOfRange(24, authBytes.size), expectedAuthNonce, schedule.mobileToDesktopKey)!!
        assertTrue(
            authPlain.copyOfRange(0, 42).contentEquals(
                OrcaE2eeV2Framing.encodeHeader(
                    schedule.sessionId,
                    OrcaFrameDirection.MOBILE_TO_DESKTOP,
                    OrcaPayloadKind.TEXT,
                    0uL,
                ),
            ),
        )
        assertEquals(
            """{"type":"e2ee_auth","v":2,"transcriptHashB64":"$transcriptHashB64","deviceToken":"tok-test"}""",
            String(authPlain.copyOfRange(42, authPlain.size)),
        )

        val ackPlaintext = session.openText(ackFrameB64)
        assertEquals(
            """{"type":"e2ee_authenticated","v":2,"transcriptHashB64":"$transcriptHashB64"}""",
            ackPlaintext,
        )
        assertTrue(session.classifyAuthReply(ackPlaintext!!) is OrcaAuthReply.Authenticated)

        val req1Plaintext = """{"id":"req-1","method":"status.get","params":{}}"""
        assertEquals(req1FrameB64, session.sealText(req1Plaintext))
        val req1Bytes = Base64.getDecoder().decode(req1FrameB64)
        // Counter 1 follows auth at counter 0.
        assertEquals(1, req1Bytes[23].toInt())
        val req1Plain =
            crypto.secretboxOpen(
                req1Bytes.copyOfRange(24, req1Bytes.size),
                OrcaE2eeV2Framing.encodeNonce(
                    schedule.sessionId,
                    OrcaFrameDirection.MOBILE_TO_DESKTOP,
                    OrcaPayloadKind.TEXT,
                    1uL,
                ),
                schedule.mobileToDesktopKey,
            )!!
        assertEquals(1, req1Plain[41].toInt())

        val resp1Plaintext = """{"id":"req-1","ok":true,"result":{"runtimeId":"rt-1"}}"""
        assertEquals(resp1Plaintext, session.openText(resp1FrameB64))
    }

    @Test
    fun framingRejectsTamperReplayWrongDirectionKindCounterAndShortFrames() {
        val session = readySession()
        // First open consumes inbound counter 0 -> replay must fail.
        assertNotNull(session.openText(ackFrameB64))
        assertNull(session.openText(ackFrameB64))

        // A fresh session rejects a tampered frame, does not advance the counter, and still opens counter 0.
        val fresh = readySession()
        val tampered =
            Base64.getDecoder().decode(ackFrameB64).also { bytes ->
                bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 0x01).toByte()
            }
        assertNull(fresh.openText(Base64.getEncoder().encodeToString(tampered)))
        assertNull(fresh.openText("not-base64!"))
        assertNull(fresh.openText(""))
        assertNull(fresh.openText(Base64.getEncoder().encodeToString(ByteArray(81))))
        assertNotNull(fresh.openText(ackFrameB64))

        val schedule =
            OrcaE2eeV2KeyDerivation.derive(
                sharedSecret = crypto.sharedKey(clientSecret, desktopKeyPair.publicKey()),
                transcript = OrcaE2eeV2Contract.encodeTranscript(
                    OrcaE2eeV2Contract.validateHandshake(
                        Json.parseToJsonElement(helloJson),
                        Json.parseToJsonElement(readyJson),
                    )!!,
                ),
                clientNonce = clientNonce,
                desktopNonce = desktopNonce,
            )
        val frame = Base64.getDecoder().decode(ackFrameB64)
        assertNull(
            OrcaE2eeV2Framing.open(
                frame,
                schedule.desktopToMobileKey,
                schedule.sessionId,
                OrcaFrameDirection.DESKTOP_TO_MOBILE,
                OrcaPayloadKind.TEXT,
                1uL,
                crypto,
            ),
        )
        assertNull(
            OrcaE2eeV2Framing.open(
                frame,
                schedule.desktopToMobileKey,
                schedule.sessionId,
                OrcaFrameDirection.MOBILE_TO_DESKTOP,
                OrcaPayloadKind.TEXT,
                0uL,
                crypto,
            ),
        )
        assertNull(
            OrcaE2eeV2Framing.open(
                frame,
                schedule.desktopToMobileKey,
                schedule.sessionId,
                OrcaFrameDirection.DESKTOP_TO_MOBILE,
                OrcaPayloadKind.BINARY,
                0uL,
                crypto,
            ),
        )
        assertNull(
            OrcaE2eeV2Framing.open(
                frame,
                schedule.desktopToMobileKey,
                ByteArray(32),
                OrcaFrameDirection.DESKTOP_TO_MOBILE,
                OrcaPayloadKind.TEXT,
                0uL,
                crypto,
            ),
        )
        assertNull(
            OrcaE2eeV2Framing.open(
                frame,
                schedule.mobileToDesktopKey,
                schedule.sessionId,
                OrcaFrameDirection.DESKTOP_TO_MOBILE,
                OrcaPayloadKind.TEXT,
                0uL,
                crypto,
            ),
        )

        // Valid MAC + matching nonce, but authenticated header names a different direction.
        val nonce =
            OrcaE2eeV2Framing.encodeNonce(
                schedule.sessionId,
                OrcaFrameDirection.DESKTOP_TO_MOBILE,
                OrcaPayloadKind.TEXT,
                0uL,
            )
        val badHeader =
            OrcaE2eeV2Framing.encodeHeader(
                schedule.sessionId,
                OrcaFrameDirection.MOBILE_TO_DESKTOP,
                OrcaPayloadKind.TEXT,
                0uL,
            )
        val badPlain = badHeader + "payload".toByteArray()
        val badBox = crypto.secretboxSeal(badPlain, nonce, schedule.desktopToMobileKey)
        val badFrame = nonce + badBox
        assertNull(
            OrcaE2eeV2Framing.open(
                badFrame,
                schedule.desktopToMobileKey,
                schedule.sessionId,
                OrcaFrameDirection.DESKTOP_TO_MOBILE,
                OrcaPayloadKind.TEXT,
                0uL,
                crypto,
            ),
        )

        try {
            OrcaE2eeV2Framing.seal(ByteArray(1), ByteArray(31), schedule.sessionId, OrcaFrameDirection.MOBILE_TO_DESKTOP, OrcaPayloadKind.TEXT, 0uL, crypto)
            fail("expected invalid key length to throw")
        } catch (expected: OrcaProtocolException) {
            assertEquals(OrcaProtocolErrorKind.INVALID_INPUT, expected.kind)
        }
    }

    @Test
    fun binaryFramesShareCounterSequenceIndependentOfPayloadKind() {
        val session = readySession()
        val schedule =
            OrcaE2eeV2KeyDerivation.derive(
                sharedSecret = crypto.sharedKey(clientSecret, desktopKeyPair.publicKey()),
                transcript = OrcaE2eeV2Contract.encodeTranscript(
                    OrcaE2eeV2Contract.validateHandshake(
                        Json.parseToJsonElement(helloJson),
                        Json.parseToJsonElement(readyJson),
                    )!!,
                ),
                clientNonce = clientNonce,
                desktopNonce = desktopNonce,
            )
        // Outbound text at 0, binary at 1: both share one outbound counter sequence.
        val textFrame = Base64.getDecoder().decode(session.sealText("one"))
        val binaryFrame = session.sealBinary("bin".toByteArray())
        assertEquals(0, textFrame[23].toInt())
        assertEquals(1, binaryFrame[23].toInt())
        assertEquals(0, binaryFrame[13].toInt())
        assertEquals(1, binaryFrame[14].toInt())

        // Inbound binary frame at counter 0 is not decodable as text; failing openText does not
        // advance the inbound counter, and openBinary still accepts the same counter.
        val serverBinary =
            OrcaE2eeV2Framing.seal(
                payload = "from-desktop".toByteArray(),
                key = schedule.desktopToMobileKey,
                sessionId = schedule.sessionId,
                direction = OrcaFrameDirection.DESKTOP_TO_MOBILE,
                payloadKind = OrcaPayloadKind.BINARY,
                counter = 0uL,
                crypto = crypto,
            )
        assertNull(session.openText(Base64.getEncoder().encodeToString(serverBinary)))
        assertEquals("from-desktop", String(session.openBinary(serverBinary)!!))
        // Next inbound counter is 1 for both text and binary payload kinds.
        val nextText =
            OrcaE2eeV2Framing.seal(
                payload = "next".toByteArray(),
                key = schedule.desktopToMobileKey,
                sessionId = schedule.sessionId,
                direction = OrcaFrameDirection.DESKTOP_TO_MOBILE,
                payloadKind = OrcaPayloadKind.TEXT,
                counter = 1uL,
                crypto = crypto,
            )
        assertEquals("next", session.openText(Base64.getEncoder().encodeToString(nextText)))
        assertNull(session.openBinary(nextText))
    }

    @Test
    fun readyValidationRejectsMalformedMismatchedAndUnpinnedResponses() {
        val session = newSession()
        assertTrue(session.acceptReadyText("not json") is OrcaReadyAcceptance.Rejected)
        assertTrue(session.acceptReadyText(readyJson) is OrcaReadyAcceptance.Accepted)
        val second = session.acceptReadyText(readyJson)
        assertTrue(second is OrcaReadyAcceptance.Rejected)
        assertEquals(OrcaReadyFailure.ALREADY_READY, (second as OrcaReadyAcceptance.Rejected).failure)

        fun rejected(ready: String): OrcaReadyAcceptance.Rejected {
            val s = newSession()
            val result = s.acceptReadyText(ready)
            assertTrue("expected rejection, got $result", result is OrcaReadyAcceptance.Rejected)
            return result as OrcaReadyAcceptance.Rejected
        }

        val readyObject = Json.parseToJsonElement(readyJson) as JsonObject
        fun mutate(block: MutableMap<String, JsonElement>.() -> Unit): String =
            JsonObject(LinkedHashMap<String, JsonElement>(readyObject).apply(block)).toString()

        assertEquals(
            OrcaReadyFailure.INVALID_READY,
            rejected(mutate { put("clientNonceB64", JsonPrimitive(b64(ByteArray(32) { 9 }))) }).failure,
        )
        assertEquals(
            OrcaReadyFailure.INVALID_READY,
            rejected(
                mutate {
                    put(
                        "selection",
                        buildJsonObject {
                            put("framing", 2)
                            put("payloadKinds", buildJsonArray { add("text"); add("binary") })
                            put("cipher", "xsalsa20-poly1305")
                        },
                    )
                },
            ).failure,
        )
        assertEquals(
            OrcaReadyFailure.INVALID_READY,
            rejected(
                mutate {
                    put(
                        "selection",
                        buildJsonObject {
                            put("framing", 1)
                            put("payloadKinds", buildJsonArray { add("text"); add("binary") })
                        },
                    )
                },
            ).failure,
        )
        assertEquals(
            OrcaReadyFailure.INVALID_READY,
            rejected(mutate { put("extra", JsonPrimitive(1)) }).failure,
        )
        assertEquals(
            OrcaReadyFailure.INVALID_READY,
            rejected(
                mutate {
                    put(
                        "context",
                        buildJsonObject {
                            put("protocol", "orca-mobile-e2ee")
                            put("initiator", "mobile")
                            put("responder", "desktop")
                            put("transport", "relay")
                            put("relayHostId", "AbCdEf0123_-xyZ9")
                        },
                    )
                },
            ).failure,
        )
        val mismatch =
            rejected(
                mutate {
                    put("desktopPublicKeyB64", JsonPrimitive(b64(ByteArray(32) { 9 })))
                },
            )
        assertEquals(OrcaReadyFailure.HOST_KEY_MISMATCH, mismatch.failure)
        assertEquals(OrcaE2eeV2Contract.HOST_KEY_MISMATCH_MESSAGE, mismatch.message)

        // Offering ciphers works only when the selection matches the offered list.
        val cipherSession =
            OrcaE2eeV2ClientSession.create(
                crypto = crypto,
                pinnedDesktopPublicKey = desktopKeyPair.publicKey(),
                clientKeyPair = clientKeyPair,
                clientNonce = clientNonce,
                ciphers = listOf("xsalsa20-poly1305", "aes-256-gcm"),
            )
        val helloCaps = cipherSession.helloJson["capabilities"] as JsonObject
        assertEquals("""["xsalsa20-poly1305","aes-256-gcm"]""", helloCaps["ciphers"].toString())
        val cipherReady =
            mutate {
                put(
                    "selection",
                    buildJsonObject {
                        put("framing", 2)
                        put("payloadKinds", buildJsonArray { add("text"); add("binary") })
                        put("cipher", "xsalsa20-poly1305")
                    },
                )
            }
        assertTrue(cipherSession.acceptReadyText(cipherReady) is OrcaReadyAcceptance.Accepted)
    }

    @Test
    fun authReplyClassificationAndPreReadyErrorsAreStrict() {
        val session = newSession()
        try {
            session.sealAuth("tok-test")
            fail("expected NOT_READY")
        } catch (expected: OrcaProtocolException) {
            assertEquals(OrcaProtocolErrorKind.NOT_READY, expected.kind)
        }
        assertNotNull(session.acceptReadyText(readyJson))
        assertEquals("tok-test" in session.toString(), false)

        val valid = """{"type":"e2ee_authenticated","v":2,"transcriptHashB64":"$transcriptHashB64"}"""
        assertTrue(session.classifyAuthReply(valid) is OrcaAuthReply.Authenticated)
        val wrongHash =
            session.classifyAuthReply("""{"type":"e2ee_authenticated","v":2,"transcriptHashB64":"AAAA"}""")
        assertTrue(wrongHash is OrcaAuthReply.Rejected)
        val extraKey =
            session.classifyAuthReply(
                """{"type":"e2ee_authenticated","v":2,"transcriptHashB64":"$transcriptHashB64","extra":1}""",
            )
        assertTrue(extraKey is OrcaAuthReply.Rejected)
        val rejected =
            session.classifyAuthReply("""{"type":"e2ee_error","error":{"code":"unauthorized"}}""")
        assertEquals(OrcaAuthReply.Rejected("e2ee_error", "unauthorized", null), rejected)
        val revoked =
            session.classifyAuthReply("""{"type":"e2ee_error","error":{"code":"device_revoked","deviceId":"d-1"}}""")
        assertEquals(OrcaAuthReply.Rejected("e2ee_error", "device_revoked", "d-1"), revoked)
        assertEquals(OrcaAuthReply.Invalid, session.classifyAuthReply("not-json"))

        session.dispose()
        assertFalse(session.isReady)
        assertNull(session.transcriptHashB64)
        assertNull(session.openText(ackFrameB64))
    }

    private fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
}
