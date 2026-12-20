package com.movn.mcode.runtime.orca

import java.math.BigInteger
import java.util.Random

/**
 * Pure-JVM reference implementation of the Orca E2EE v2 NaCl primitives used only by unit tests.
 *
 * - X25519 Montgomery ladder over BigInteger
 * - HSalsa20 / XSalsa20 stream cipher
 * - Poly1305 authenticator over BigInteger
 * - secretbox = XSalsa20 keystream + Poly1305 (MAC || ciphertext)
 *
 * The implementation is cross-checked against golden vectors generated with tweetnacl in
 * `OrcaE2eeV2Test`, so protocol tests exercise real cryptography without Android native libs.
 */
class TestOrcaCrypto(
    seed: Long = 0x5eedL,
    private val queuedKeyPairs: ArrayDeque<OrcaKeyPair> = ArrayDeque(),
) : OrcaCrypto {
    private val random = Random(seed)

    override fun generateKeyPair(): OrcaKeyPair {
        if (queuedKeyPairs.isNotEmpty()) return queuedKeyPairs.removeFirst()
        val secret = randomBytes(32)
        return keyPairFromSecret(secret)
    }

    override fun sharedKey(
        ourSecretKey: ByteArray,
        peerPublicKey: ByteArray,
    ): ByteArray {
        require(ourSecretKey.size == 32) { "secret key must be 32 bytes" }
        require(peerPublicKey.size == 32) { "public key must be 32 bytes" }
        val sharedPoint = x25519(ourSecretKey, peerPublicKey)
        return hsalsa20(sharedPoint, ByteArray(16))
    }

    override fun randomBytes(length: Int): ByteArray = ByteArray(length).also { random.nextBytes(it) }

    override fun secretboxSeal(
        message: ByteArray,
        nonce: ByteArray,
        key: ByteArray,
    ): ByteArray = sealSecretbox(message, nonce, key)

    override fun secretboxOpen(
        box: ByteArray,
        nonce: ByteArray,
        key: ByteArray,
    ): ByteArray? = openSecretbox(box, nonce, key)

    companion object {
        private val P: BigInteger = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
        private val A24: BigInteger = BigInteger.valueOf(121665)
        private val TWO_128: BigInteger = BigInteger.ONE.shiftLeft(128)
        private const val SIGMA0 = 0x61707865
        private const val SIGMA1 = 0x3320646e
        private const val SIGMA2 = 0x79622d32
        private const val SIGMA3 = 0x6b206574
        private val BASE_POINT = ByteArray(32).also { it[0] = 9 }

        fun keyPairFromSecret(secret: ByteArray): OrcaKeyPair {
            require(secret.size == 32)
            return OrcaKeyPair(x25519(secret, BASE_POINT), secret)
        }

        fun sealSecretbox(
            message: ByteArray,
            nonce: ByteArray,
            key: ByteArray,
        ): ByteArray {
            require(nonce.size == 24) { "nonce must be 24 bytes" }
            require(key.size == 32) { "key must be 32 bytes" }
            val stream = xsalsa20Stream(32 + message.size, nonce, key)
            val polyKey = stream.copyOfRange(0, 32)
            val ciphertext = ByteArray(message.size) { index -> (message[index].toInt() xor stream[32 + index].toInt()).toByte() }
            val tag = poly1305(polyKey, ciphertext)
            val out = ByteArray(16 + ciphertext.size)
            tag.copyInto(out, 0)
            ciphertext.copyInto(out, 16)
            return out
        }

        fun openSecretbox(
            box: ByteArray,
            nonce: ByteArray,
            key: ByteArray,
        ): ByteArray? {
            require(nonce.size == 24) { "nonce must be 24 bytes" }
            require(key.size == 32) { "key must be 32 bytes" }
            if (box.size < 16) return null
            val tag = box.copyOfRange(0, 16)
            val ciphertext = box.copyOfRange(16, box.size)
            val stream = xsalsa20Stream(32 + ciphertext.size, nonce, key)
            val polyKey = stream.copyOfRange(0, 32)
            val expectedTag = poly1305(polyKey, ciphertext)
            if (!constantTimeEquals(tag, expectedTag)) return null
            return ByteArray(ciphertext.size) { index -> (ciphertext[index].toInt() xor stream[32 + index].toInt()).toByte() }
        }

        private fun x25519(
            scalar: ByteArray,
            uBytes: ByteArray,
        ): ByteArray {
            require(scalar.size == 32 && uBytes.size == 32)
            val k = scalar.copyOf()
            k[0] = (k[0].toInt() and 248).toByte()
            k[31] = ((k[31].toInt() and 127) or 64).toByte()
            val uInput = uBytes.copyOf()
            uInput[31] = (uInput[31].toInt() and 127).toByte()
            val x1 = littleEndianBigInt(uInput).mod(P)
            var x2 = BigInteger.ONE
            var z2 = BigInteger.ZERO
            var x3 = x1
            var z3 = BigInteger.ONE
            var swap = 0
            for (t in 254 downTo 0) {
                val bit = (k[t ushr 3].toInt() ushr (t and 7)) and 1
                swap = swap xor bit
                if (swap == 1) {
                    val tx = x2
                    x2 = x3
                    x3 = tx
                    val tz = z2
                    z2 = z3
                    z3 = tz
                }
                swap = bit
                val a = x2.add(z2).mod(P)
                val aa = a.multiply(a).mod(P)
                val b = x2.subtract(z2).mod(P)
                val bb = b.multiply(b).mod(P)
                val e = aa.subtract(bb).mod(P)
                val c = x3.add(z3).mod(P)
                val d = x3.subtract(z3).mod(P)
                val da = d.multiply(a).mod(P)
                val cb = c.multiply(b).mod(P)
                val sum = da.add(cb).mod(P)
                val diff = da.subtract(cb).mod(P)
                x3 = sum.multiply(sum).mod(P)
                z3 = x1.multiply(diff.multiply(diff).mod(P)).mod(P)
                x2 = aa.multiply(bb).mod(P)
                z2 = e.multiply(aa.add(A24.multiply(e)).mod(P)).mod(P)
            }
            if (swap == 1) {
                val tx = x2
                x2 = x3
                x3 = tx
                val tz = z2
                z2 = z3
                z3 = tz
            }
            val result = x2.multiply(z2.modPow(P.subtract(BigInteger.TWO), P)).mod(P)
            return bigIntToLittleEndian32(result)
        }

        private fun hsalsa20(
            key: ByteArray,
            input16: ByteArray,
        ): ByteArray {
            require(key.size == 32 && input16.size == 16)
            val k = littleEndianInts(key)
            val n = littleEndianInts(input16)
            val state =
                intArrayOf(
                    SIGMA0, k[0], k[1], k[2], k[3],
                    SIGMA1, n[0], n[1], n[2], n[3],
                    SIGMA2, k[4], k[5], k[6], k[7],
                    SIGMA3,
                )
            val x = salsa20Core(state, addInput = false)
            val out = intArrayOf(x[0], x[5], x[10], x[15], x[6], x[7], x[8], x[9])
            return intsToLittleEndian(out)
        }

        private fun xsalsa20Stream(
            length: Int,
            nonce: ByteArray,
            key: ByteArray,
        ): ByteArray {
            require(nonce.size == 24 && key.size == 32)
            val subKey = hsalsa20(key, nonce.copyOfRange(0, 16))
            val n = littleEndianInts(nonce.copyOfRange(16, 24))
            val k = littleEndianInts(subKey)
            val out = ByteArray(length)
            var offset = 0
            var counter = 0L
            while (offset < length) {
                val state =
                    intArrayOf(
                        SIGMA0, k[0], k[1], k[2], k[3],
                        SIGMA1, n[0], n[1], counter.toInt(), (counter ushr 32).toInt(),
                        SIGMA2, k[4], k[5], k[6], k[7],
                        SIGMA3,
                    )
                val block = intsToLittleEndian(salsa20Core(state, addInput = true))
                val take = minOf(64, length - offset)
                block.copyInto(out, offset, 0, take)
                offset += take
                counter++
            }
            return out
        }

        private fun salsa20Core(
            input: IntArray,
            addInput: Boolean,
        ): IntArray {
            val x = input.copyOf()
            repeat(10) {
                quarterRound(x, 0, 4, 8, 12)
                quarterRound(x, 5, 9, 13, 1)
                quarterRound(x, 10, 14, 2, 6)
                quarterRound(x, 15, 3, 7, 11)
                quarterRound(x, 0, 1, 2, 3)
                quarterRound(x, 5, 6, 7, 4)
                quarterRound(x, 10, 11, 8, 9)
                quarterRound(x, 15, 12, 13, 14)
            }
            if (addInput) {
                for (i in 0 until 16) x[i] += input[i]
            }
            return x
        }

        private fun quarterRound(
            x: IntArray,
            a: Int,
            b: Int,
            c: Int,
            d: Int,
        ) {
            x[b] = x[b] xor Integer.rotateLeft(x[a] + x[d], 7)
            x[c] = x[c] xor Integer.rotateLeft(x[b] + x[a], 9)
            x[d] = x[d] xor Integer.rotateLeft(x[c] + x[b], 13)
            x[a] = x[a] xor Integer.rotateLeft(x[d] + x[c], 18)
        }

        private fun poly1305(
            key: ByteArray,
            message: ByteArray,
        ): ByteArray {
            require(key.size == 32)
            val rBytes = key.copyOfRange(0, 16)
            rBytes[3] = (rBytes[3].toInt() and 15).toByte()
            rBytes[7] = (rBytes[7].toInt() and 15).toByte()
            rBytes[11] = (rBytes[11].toInt() and 15).toByte()
            rBytes[15] = (rBytes[15].toInt() and 15).toByte()
            rBytes[4] = (rBytes[4].toInt() and 252).toByte()
            rBytes[8] = (rBytes[8].toInt() and 252).toByte()
            rBytes[12] = (rBytes[12].toInt() and 252).toByte()
            val r = littleEndianBigInt(rBytes)
            val s = littleEndianBigInt(key.copyOfRange(16, 32))
            val p = BigInteger.ONE.shiftLeft(130).subtract(BigInteger.valueOf(5))
            var acc = BigInteger.ZERO
            var offset = 0
            while (offset < message.size) {
                val chunkLength = minOf(16, message.size - offset)
                val block = ByteArray(chunkLength + 1)
                System.arraycopy(message, offset, block, 0, chunkLength)
                block[chunkLength] = 1
                val n = littleEndianBigInt(block)
                acc = acc.add(n).multiply(r).mod(p)
                offset += chunkLength
            }
            val tag = acc.add(s).mod(TWO_128)
            var remaining = tag
            val out = ByteArray(16)
            for (index in 0 until 16) {
                out[index] = remaining.and(BigInteger.valueOf(255)).toByte()
                remaining = remaining.shiftRight(8)
            }
            return out
        }

        private fun littleEndianBigInt(bytes: ByteArray): BigInteger = BigInteger(1, bytes.reversedArray())

        private fun bigIntToLittleEndian32(value: BigInteger): ByteArray {
            val out = ByteArray(32)
            var remaining = value
            for (index in 0 until 32) {
                out[index] = remaining.and(BigInteger.valueOf(255)).toByte()
                remaining = remaining.shiftRight(8)
            }
            return out
        }

        private fun littleEndianInts(bytes: ByteArray): IntArray {
            require(bytes.size % 4 == 0)
            return IntArray(bytes.size / 4) { index ->
                val offset = index * 4
                (bytes[offset].toInt() and 0xff) or
                    ((bytes[offset + 1].toInt() and 0xff) shl 8) or
                    ((bytes[offset + 2].toInt() and 0xff) shl 16) or
                    ((bytes[offset + 3].toInt() and 0xff) shl 24)
            }
        }

        private fun intsToLittleEndian(words: IntArray): ByteArray {
            val out = ByteArray(words.size * 4)
            for (index in words.indices) {
                val word = words[index]
                val offset = index * 4
                out[offset] = (word and 0xff).toByte()
                out[offset + 1] = ((word ushr 8) and 0xff).toByte()
                out[offset + 2] = ((word ushr 16) and 0xff).toByte()
                out[offset + 3] = ((word ushr 24) and 0xff).toByte()
            }
            return out
        }
    }
}
