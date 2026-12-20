package com.movn.mcode.runtime.orca

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device verification that the real libsodium (LazySodium) backend matches the tweetnacl
 * golden vectors used by the JVM unit tests. Does not require a running Orca server.
 */
@RunWith(AndroidJUnit4::class)
class LazySodiumOrcaCryptoTest {
    private val crypto: OrcaCrypto = LazySodiumOrcaCrypto

    private val clientSecret = ByteArray(32) { 2 }
    private val desktopSecret = ByteArray(32) { 1 }
    private val clientPublic = ByteArray(32) { 0 }
    private val clientNonce = ByteArray(32) { 3 }
    private val desktopNonce = ByteArray(32) { 4 }

    private val clientPublicB64 = "zo060cy2M+x7cMF4FKXHbs0CloUFDTRHRboFhw5YfVk="
    private val desktopPublicB64 = "pOCSkrZRwni5dyxWn1+puxPZBrRqtoyd+dwrRAn4ogk="
    private val helloJson =
        """{"type":"e2ee_hello","v":2,"clientPublicKeyB64":"$clientPublicB64","clientNonceB64":"AwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwM=","capabilities":{"framing":[2],"payloadKinds":["text","binary"]},"context":{"protocol":"orca-mobile-e2ee","initiator":"mobile","responder":"desktop","transport":"direct"}}"""
    private val readyJson =
        """{"type":"e2ee_ready","v":2,"desktopPublicKeyB64":"$desktopPublicB64","clientNonceB64":"AwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwMDAwM=","desktopNonceB64":"BAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQ=","selection":{"framing":2,"payloadKinds":["text","binary"]},"context":{"protocol":"orca-mobile-e2ee","initiator":"mobile","responder":"desktop","transport":"direct"}}"""
    private val transcriptHashB64 = "lrzVHayp1gGAmrlRw2TYcxYz1FiBlK4Y7gzgT90BuKA="
    private val authFrameB64 =
        "niBkQbOOiJjHBL6xAgAAAAAAAAAAAAAANFDQmBwUARO2w5BZPSe3uvaUenBkJnmk9/vu5byp8asFkO+LnbiNdx4xoK2qE7mH49fDuWLSt/HPeU9YwH9LG8XJ9OTpSeoihaDxvVAr1NRbufs01Lh1dbUCtl6HoxNWdZ77DUMLynxPnC2ope6rpnyuEFC+vShP4oaZRifFHCt5JqD+XiMk8w9iiFKWDcUpdyeNDMwXvs0uVueGKnd7conss4Jngi02U3nmKdUMU1A="
    private val ackFrameB64 =
        "niBkQbOOiJjHBL6xAgEAAAAAAAAAAAAAy/3L6qYtQC+MTd7eVpG3cWATBy7xyzas4EtM+H+gIGv//5CiQXJrth9bLOQOKJxGSQ5FGbEA+xs/AwoqylC1wj1X/1jf9fTfG+diSuWqF9L2HQxPbal/AMvQbqHqSLxMfVyKE6SmJ17F+HYb7nRT4pQ5xpOj43aQMg8QoOOj7VIYu0m1P6pG2c6WY5e8pQ9loSEqzB2KanPk7+ek/h8pCg=="
    private val req1FrameB64 =
        "niBkQbOOiJjHBL6xAgAAAAAAAAAAAAAB5l14GTQlIH8+XUXHe9Rqf/VOKx8/aAC6MDYhB6HHCEa6z5T4F1Rlxu6PqT40aQYUZEkKkT7WRSbTjN5Rvp/a+BiAqODZX3rwYjc7d0WW89nHZWDUxmieXKWKpTu92Dz1kRWFM3ua06nRIw=="

    @Test
    fun secretboxMatchesTweetNaClVector() {
        val key = ByteArray(32) { 0x11 }
        val nonce = ByteArray(24) { 0x22 }
        val sealed = crypto.secretboxSeal("hello".toByteArray(), nonce, key)
        assertEquals("xgCsY1zlbr89Y2x7DAw2Kt1720iW", Base64.getEncoder().encodeToString(sealed))
        assertEquals("hello", String(crypto.secretboxOpen(sealed, nonce, key)!!))
        val tampered = sealed.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 1).toByte() }
        assertNull(crypto.secretboxOpen(tampered, nonce, key))
    }

    @Test
    fun sharedKeyAndV2SessionMatchTweetNaClVectors() {
        val desktopPublic = Base64.getDecoder().decode(desktopPublicB64)
        val shared = crypto.sharedKey(clientSecret, desktopPublic)
        assertEquals(
            "18a99320f3488fa18a04239715d8ee738065e65c3d4b2898522d6c3d4ead588c",
            shared.joinToString("") { "%02x".format(it) },
        )

        val session =
            OrcaE2eeV2ClientSession.create(
                crypto = crypto,
                pinnedDesktopPublicKey = desktopPublic,
                clientKeyPair = OrcaKeyPair(Base64.getDecoder().decode(clientPublicB64), clientSecret),
                clientNonce = clientNonce,
            )
        assertEquals(helloJson, session.helloText)
        val acceptance = session.acceptReadyText(readyJson)
        assertTrue("expected Accepted, got $acceptance", acceptance is OrcaReadyAcceptance.Accepted)
        assertEquals(transcriptHashB64, session.transcriptHashB64)
        assertEquals(authFrameB64, session.sealAuth("tok-test"))
        assertEquals(req1FrameB64, session.sealText("""{"id":"req-1","method":"status.get","params":{}}"""))

        val ackPlaintext = session.openText(ackFrameB64)
        assertEquals(
            """{"type":"e2ee_authenticated","v":2,"transcriptHashB64":"$transcriptHashB64"}""",
            ackPlaintext,
        )
        assertTrue(session.classifyAuthReply(ackPlaintext!!) is OrcaAuthReply.Authenticated)
        assertNull(session.openText(ackFrameB64))
        session.dispose()
    }

    @Test
    fun hostKeyMismatchIsRejected() {
        val session =
            OrcaE2eeV2ClientSession.create(
                crypto = crypto,
                pinnedDesktopPublicKey = Base64.getDecoder().decode(desktopPublicB64),
                clientKeyPair = OrcaKeyPair(Base64.getDecoder().decode(clientPublicB64), clientSecret),
                clientNonce = clientNonce,
            )
        val otherKey = Base64.getEncoder().encodeToString(ByteArray(32) { 9 })
        val mismatchedReady = readyJson.replace(desktopPublicB64, otherKey)
        val acceptance = session.acceptReadyText(mismatchedReady)
        assertTrue(acceptance is OrcaReadyAcceptance.Rejected)
        assertEquals(OrcaReadyFailure.HOST_KEY_MISMATCH, (acceptance as OrcaReadyAcceptance.Rejected).failure)
        assertFalse(session.isReady)
    }

    @Test
    fun generatedKeyPairsAndRandomnessWork() {
        val first = crypto.generateKeyPair()
        val second = crypto.generateKeyPair()
        assertEquals(32, first.publicKey().size)
        assertEquals(32, first.secretKey().size)
        val sharedA = crypto.sharedKey(first.secretKey(), second.publicKey())
        val sharedB = crypto.sharedKey(second.secretKey(), first.publicKey())
        assertTrue(sharedA.contentEquals(sharedB))
        assertFalse(first.publicKey().contentEquals(second.publicKey()))

        val random = crypto.randomBytes(32)
        assertEquals(32, random.size)
        assertFalse(random.all { it == 0.toByte() })
        assertNotNull(crypto.secretboxOpen(crypto.secretboxSeal("payload".toByteArray(), ByteArray(24) { 7 }, ByteArray(32) { 5 }), ByteArray(24) { 7 }, ByteArray(32) { 5 }))
    }
}
