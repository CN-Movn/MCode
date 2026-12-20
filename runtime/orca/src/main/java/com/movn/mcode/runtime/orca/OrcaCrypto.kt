package com.movn.mcode.runtime.orca

import com.goterl.lazysodium.LazySodiumAndroid
import com.goterl.lazysodium.SodiumAndroid
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Key pair for the X25519 (`crypto_box`) key exchange used by Orca E2EE v2.
 *
 * Both arrays are copied on the way in and on the way out so callers cannot mutate the
 * session's key material. [toString] never renders the secret key.
 */
class OrcaKeyPair(
    publicKey: ByteArray,
    secretKey: ByteArray,
) {
    private val publicKeyBytes: ByteArray = publicKey.copyOf()
    private val secretKeyBytes: ByteArray = secretKey.copyOf()

    init {
        require(publicKeyBytes.size == OrcaCrypto.KEY_BYTES) { "Public key must be 32 bytes" }
        require(secretKeyBytes.size == OrcaCrypto.KEY_BYTES) { "Secret key must be 32 bytes" }
    }

    fun publicKey(): ByteArray = publicKeyBytes.copyOf()

    fun secretKey(): ByteArray = secretKeyBytes.copyOf()

    override fun toString(): String =
        "OrcaKeyPair(publicKey=${Base64.getEncoder().encodeToString(publicKeyBytes)}, secretKey=<redacted>)"

    override fun equals(other: Any?): Boolean =
        other is OrcaKeyPair &&
            publicKeyBytes.contentEquals(other.publicKeyBytes) &&
            secretKeyBytes.contentEquals(other.secretKeyBytes)

    override fun hashCode(): Int = 31 * publicKeyBytes.contentHashCode() + secretKeyBytes.contentHashCode()
}

/**
 * Thrown when a cryptographic primitive is unavailable or fails. Messages are protocol-level
 * static strings and never include key material, nonces, or plaintext.
 */
class OrcaCryptoException(message: String) : Exception(message)

/**
 * Minimal NaCl primitives needed by Orca E2EE v2:
 * X25519 (`crypto_box_beforenm`), XSalsa20-Poly1305 (`crypto_secretbox_easy`), and CSPRNG.
 *
 * Production code uses [LazySodiumOrcaCrypto] (libsodium via JNA). JVM unit tests inject a pure
 * JVM reference implementation implementing this interface, which keeps protocol tests free of
 * Android native libraries.
 */
interface OrcaCrypto {
    fun generateKeyPair(): OrcaKeyPair

    /** `crypto_box_beforenm`: X25519 + HSalsa20, returns the 32-byte precomputed shared key. */
    fun sharedKey(
        ourSecretKey: ByteArray,
        peerPublicKey: ByteArray,
    ): ByteArray

    fun randomBytes(length: Int): ByteArray

    /** NaCl secretbox: returns 16-byte MAC followed by ciphertext. */
    fun secretboxSeal(
        message: ByteArray,
        nonce: ByteArray,
        key: ByteArray,
    ): ByteArray

    /** NaCl secretbox open: returns null when authentication fails. */
    fun secretboxOpen(
        box: ByteArray,
        nonce: ByteArray,
        key: ByteArray,
    ): ByteArray?

    /**
     * Whether AES-256-GCM primitives are available. Upstream E2EE v2 clients only offer
     * `aes-256-gcm` in the hello `ciphers` list when both seal and open are implemented.
     */
    val supportsAes256Gcm: Boolean
        get() = true

    /**
     * AES-256-GCM seal returning the upstream wire layout
     * `[12-byte iv][16-byte tag][ciphertext]` with [aad] as the 42-byte frame header.
     */
    fun sealAes256Gcm(
        plaintext: ByteArray,
        iv: ByteArray,
        key: ByteArray,
        aad: ByteArray,
    ): ByteArray = OrcaJceAesGcm.seal(plaintext, iv, key, aad)

    /**
     * AES-256-GCM open taking `[12-byte iv][16-byte tag][ciphertext]`; returns null when the
     * IV does not match [iv], authentication fails, or the payload is malformed.
     */
    fun openAes256Gcm(
        frame: ByteArray,
        iv: ByteArray,
        key: ByteArray,
        aad: ByteArray,
    ): ByteArray? = OrcaJceAesGcm.open(frame, iv, key, aad)

    companion object {
        const val KEY_BYTES = 32
        const val NONCE_BYTES = 24
        const val MAC_BYTES = 16
    }
}

/**
 * JVM/Android standard AES-256-GCM implementation used by E2EE v2 `aes-256-gcm` negotiation.
 *
 * Layout matches Orca upstream `sealNodeAes256Gcm` / `openNodeAes256Gcm`:
 * `[12-byte IV][16-byte authentication tag][ciphertext]`, with the 42-byte E2EE frame header
 * passed as AEAD associated data.
 */
internal object OrcaJceAesGcm {
    const val IV_LENGTH = 12
    const val TAG_LENGTH = 16
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KEY_ALGORITHM = "AES"

    fun seal(
        plaintext: ByteArray,
        iv: ByteArray,
        key: ByteArray,
        aad: ByteArray,
    ): ByteArray {
        requireInputs(iv, key)
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(key, KEY_ALGORITHM),
                GCMParameterSpec(TAG_LENGTH * 8, iv),
            )
            cipher.updateAAD(aad)
            val ciphertextWithTag = cipher.doFinal(plaintext)
            if (ciphertextWithTag.size < TAG_LENGTH) {
                throw OrcaCryptoException("AES-256-GCM produced an invalid payload")
            }
            val ciphertextLength = ciphertextWithTag.size - TAG_LENGTH
            val output = ByteArray(IV_LENGTH + TAG_LENGTH + ciphertextLength)
            iv.copyInto(output, 0)
            ciphertextWithTag.copyInto(output, IV_LENGTH, ciphertextLength, ciphertextWithTag.size)
            ciphertextWithTag.copyInto(output, IV_LENGTH + TAG_LENGTH, 0, ciphertextLength)
            return output
        } catch (e: OrcaCryptoException) {
            throw e
        } catch (_: Throwable) {
            throw OrcaCryptoException("AES-256-GCM sealing failed")
        }
    }

    fun open(
        frame: ByteArray,
        iv: ByteArray,
        key: ByteArray,
        aad: ByteArray,
    ): ByteArray? {
        requireInputs(iv, key)
        if (frame.size < IV_LENGTH + TAG_LENGTH) return null
        for (index in 0 until IV_LENGTH) {
            if (frame[index] != iv[index]) return null
        }
        val ciphertextLength = frame.size - IV_LENGTH - TAG_LENGTH
        val ciphertextWithTag = ByteArray(ciphertextLength + TAG_LENGTH)
        // JCE expects ciphertext||tag.
        frame.copyInto(ciphertextWithTag, 0, IV_LENGTH + TAG_LENGTH, frame.size)
        frame.copyInto(ciphertextWithTag, ciphertextLength, IV_LENGTH, IV_LENGTH + TAG_LENGTH)
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, KEY_ALGORITHM),
                GCMParameterSpec(TAG_LENGTH * 8, iv),
            )
            cipher.updateAAD(aad)
            cipher.doFinal(ciphertextWithTag)
        } catch (_: Throwable) {
            null
        }
    }

    private fun requireInputs(iv: ByteArray, key: ByteArray) {
        if (iv.size != IV_LENGTH) throw OrcaCryptoException("Invalid AES-256-GCM IV length")
        if (key.size != OrcaCrypto.KEY_BYTES) throw OrcaCryptoException("Invalid AES-256-GCM key length")
    }
}

/**
 * Real libsodium-backed implementation for Android.
 *
 * Source mapping (libsodium/tweetnacl used by upstream Orca):
 * - `crypto_box_beforenm(k, pk, sk)` == tweetnacl `nacl.box.before(pk, sk)`;
 * - `crypto_secretbox_easy` == tweetnacl `nacl.secretbox` (XSalsa20-Poly1305, MAC||ciphertext).
 *
 * Every call validates argument lengths before touching native code because libsodium does not
 * bounds-check its raw output buffers.
 */
object LazySodiumOrcaCrypto : OrcaCrypto {
    private val sodium: LazySodiumAndroid by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        try {
            val s = LazySodiumAndroid(SodiumAndroid())
            if (s.sodiumInit() < 0) {
                throw OrcaCryptoException("libsodium initialization failed")
            }
            s
        } catch (e: OrcaCryptoException) {
            throw e
        } catch (_: Throwable) {
            throw OrcaCryptoException("libsodium is unavailable on this runtime")
        }
    }

    override fun generateKeyPair(): OrcaKeyPair {
        val publicKey = ByteArray(OrcaCrypto.KEY_BYTES)
        val secretKey = ByteArray(OrcaCrypto.KEY_BYTES)
        try {
            if (!sodium.cryptoBoxKeypair(publicKey, secretKey)) {
                throw OrcaCryptoException("X25519 key generation failed")
            }
        } catch (e: OrcaCryptoException) {
            throw e
        } catch (_: Throwable) {
            throw OrcaCryptoException("libsodium key generation failed")
        }
        return OrcaKeyPair(publicKey, secretKey)
    }

    override fun sharedKey(
        ourSecretKey: ByteArray,
        peerPublicKey: ByteArray,
    ): ByteArray {
        requireLength(ourSecretKey, OrcaCrypto.KEY_BYTES, "secret key")
        requireLength(peerPublicKey, OrcaCrypto.KEY_BYTES, "public key")
        val sharedKey = ByteArray(OrcaCrypto.KEY_BYTES)
        try {
            if (!sodium.cryptoBoxBeforeNm(sharedKey, peerPublicKey, ourSecretKey)) {
                throw OrcaCryptoException("X25519 key exchange failed")
            }
        } catch (e: OrcaCryptoException) {
            throw e
        } catch (_: Throwable) {
            throw OrcaCryptoException("libsodium key exchange failed")
        }
        return sharedKey
    }

    override fun randomBytes(length: Int): ByteArray {
        if (length < 0 || length > MAX_RANDOM_BYTES) {
            throw OrcaCryptoException("Invalid random byte length")
        }
        if (length == 0) return ByteArray(0)
        try {
            val bytes = sodium.randomBytesBuf(length)
            if (bytes == null || bytes.size != length) {
                throw OrcaCryptoException("libsodium random byte generation failed")
            }
            return bytes
        } catch (e: OrcaCryptoException) {
            throw e
        } catch (_: Throwable) {
            throw OrcaCryptoException("libsodium random byte generation failed")
        }
    }

    override fun secretboxSeal(
        message: ByteArray,
        nonce: ByteArray,
        key: ByteArray,
    ): ByteArray {
        requireLength(nonce, OrcaCrypto.NONCE_BYTES, "nonce")
        requireLength(key, OrcaCrypto.KEY_BYTES, "key")
        val output = ByteArray(message.size + OrcaCrypto.MAC_BYTES)
        try {
            if (!sodium.cryptoSecretBoxEasy(output, message, message.size.toLong(), nonce, key)) {
                throw OrcaCryptoException("XSalsa20-Poly1305 sealing failed")
            }
        } catch (e: OrcaCryptoException) {
            throw e
        } catch (_: Throwable) {
            throw OrcaCryptoException("libsodium sealing failed")
        }
        return output
    }

    override fun secretboxOpen(
        box: ByteArray,
        nonce: ByteArray,
        key: ByteArray,
    ): ByteArray? {
        requireLength(nonce, OrcaCrypto.NONCE_BYTES, "nonce")
        requireLength(key, OrcaCrypto.KEY_BYTES, "key")
        if (box.size < OrcaCrypto.MAC_BYTES) return null
        val output = ByteArray(box.size - OrcaCrypto.MAC_BYTES)
        return try {
            if (sodium.cryptoSecretBoxOpenEasy(output, box, box.size.toLong(), nonce, key)) {
                output
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun requireLength(
        bytes: ByteArray,
        expected: Int,
        label: String,
    ) {
        if (bytes.size != expected) {
            throw OrcaCryptoException("Invalid $label length")
        }
    }

    private const val MAX_RANDOM_BYTES = 1024 * 1024
}

/** Canonical Base64 helpers shared by pairing, handshake, and frame encoding. */
internal object OrcaBase64 {
    private val STANDARD_PATTERN =
        Regex("^(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==|[A-Za-z0-9+/]{3}=)?$")

    fun encodeStandard(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    /**
     * Decodes canonical standard Base64 (with required padding): the regex, decoded length, and
     * re-encode check reject aliases and unused trailing bits. Mirrors upstream
     * `decodeCanonicalBase64Bytes` in `mobile-e2ee-v2-contract.ts`.
     */
    fun decodeCanonicalStandard(
        value: String,
        expectedBytes: Int? = null,
        maxChars: Int = Int.MAX_VALUE,
    ): ByteArray? {
        if (value.length > maxChars) return null
        if (expectedBytes != null && value.length != ((expectedBytes + 2) / 3) * 4) return null
        if (value.isEmpty()) {
            return if (expectedBytes == null || expectedBytes == 0) ByteArray(0) else null
        }
        if (!STANDARD_PATTERN.matches(value)) return null
        val decoded =
            try {
                Base64.getDecoder().decode(value)
            } catch (_: IllegalArgumentException) {
                return null
            }
        if (expectedBytes != null && decoded.size != expectedBytes) return null
        if (encodeStandard(decoded) != value) return null
        return decoded
    }
}

/** SHA-256, HMAC-SHA256 and RFC 5869 HKDF over JVM/Android standard crypto. */
internal object OrcaDigest {
    private const val HMAC_SHA256 = "HmacSHA256"

    fun sha256(data: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(data)

    fun hmacSha256(
        key: ByteArray,
        data: ByteArray,
    ): ByteArray {
        val mac = Mac.getInstance(HMAC_SHA256)
        mac.init(SecretKeySpec(key, HMAC_SHA256))
        return mac.doFinal(data)
    }

    fun hkdfSha256(
        ikm: ByteArray,
        salt: ByteArray,
        info: ByteArray,
        length: Int,
    ): ByteArray {
        require(length in 1..(255 * 32))
        val prk = hmacSha256(if (salt.isEmpty()) ByteArray(32) else salt, ikm)
        val output = ByteArray(length)
        var previous = ByteArray(0)
        var offset = 0
        var block = 1
        while (offset < length) {
            val input = ByteArray(previous.size + info.size + 1)
            previous.copyInto(input, 0)
            info.copyInto(input, previous.size)
            input[input.size - 1] = block.toByte()
            val t = hmacSha256(prk, input)
            val take = minOf(t.size, length - offset)
            t.copyInto(output, offset, 0, take)
            offset += take
            previous = t
            block++
        }
        return output
    }
}

internal fun constantTimeEquals(
    left: ByteArray,
    right: ByteArray,
): Boolean {
    if (left.size != right.size) return false
    var difference = 0
    for (index in left.indices) {
        difference = difference or (left[index].toInt() xor right[index].toInt())
    }
    return difference == 0
}
