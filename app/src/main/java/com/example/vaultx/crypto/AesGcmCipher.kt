package com.example.vaultx.crypto

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object AesGcmCipher {

    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LENGTH_BYTES = 12
    private const val TAG_LENGTH_BITS = 128
    private const val ENVELOPE_PREFIX = "vx1"

    private val secureRandom = SecureRandom()
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()

    fun encryptBytes(
        plaintext: ByteArray,
        keyBytes: ByteArray,
        keyVersion: Int,
        aad: String,
    ): String {
        require(keyBytes.size == 32) { "AES-256-GCM requires a 32-byte key." }
        val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val keySpec = SecretKeySpec(keyBytes, "AES")
        val gcmSpec = GCMParameterSpec(TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, gcmSpec)
        cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
        val ciphertext = cipher.doFinal(plaintext)
        return "$ENVELOPE_PREFIX:$keyVersion:${encoder.encodeToString(iv)}:${encoder.encodeToString(ciphertext)}"
    }

    fun decryptBytes(
        payload: String,
        keyBytes: ByteArray,
        expectedAad: String,
    ): Pair<Int, ByteArray> {
        require(keyBytes.size == 32) { "AES-256-GCM requires a 32-byte key." }
        val parts = payload.split(":")
        if (parts.size != 4 || parts[0] != ENVELOPE_PREFIX) {
            throw CorruptedVaultDataException("Invalid encrypted envelope format.")
        }
        val keyVersion = parts[1].toIntOrNull()
            ?: throw CorruptedVaultDataException("Invalid key version in envelope.")

        val iv = try {
            decoder.decode(parts[2])
        } catch (e: IllegalArgumentException) {
            throw CorruptedVaultDataException("Malformed IV in envelope.", e)
        }
        if (iv.size != IV_LENGTH_BYTES) {
            throw CorruptedVaultDataException("Unexpected IV length: ${iv.size}")
        }

        val ciphertext = try {
            decoder.decode(parts[3])
        } catch (e: IllegalArgumentException) {
            throw CorruptedVaultDataException("Malformed ciphertext in envelope.", e)
        }
        if (ciphertext.size < 16) {
            throw CorruptedVaultDataException("Ciphertext truncated below GCM tag length.")
        }

        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val keySpec = SecretKeySpec(keyBytes, "AES")
            val gcmSpec = GCMParameterSpec(TAG_LENGTH_BITS, iv)
            cipher.init(Cipher.DECRYPT_MODE, keySpec, gcmSpec)
            cipher.updateAAD(expectedAad.toByteArray(StandardCharsets.UTF_8))
            val plaintext = cipher.doFinal(ciphertext)
            keyVersion to plaintext
        } catch (e: AEADBadTagException) {
            throw CorruptedVaultDataException("AES-GCM authentication tag verification failed.", e)
        } catch (e: Exception) {
            throw CorruptedVaultDataException("Decryption failed: ${e.javaClass.simpleName}", e)
        }
    }

    fun encryptString(
        plaintext: String,
        keyBytes: ByteArray,
        keyVersion: Int,
        aad: String,
    ): String {
        return encryptBytes(
            plaintext = plaintext.toByteArray(StandardCharsets.UTF_8),
            keyBytes = keyBytes,
            keyVersion = keyVersion,
            aad = aad,
        )
    }

    fun decryptString(
        payload: String,
        keyBytes: ByteArray,
        expectedAad: String,
    ): String {
        val (_, bytes) = decryptBytes(payload, keyBytes, expectedAad)
        return String(bytes, StandardCharsets.UTF_8)
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun encodeBase64(bytes: ByteArray): String = encoder.encodeToString(bytes)

    fun decodeBase64(value: String): ByteArray = decoder.decode(value)
}
