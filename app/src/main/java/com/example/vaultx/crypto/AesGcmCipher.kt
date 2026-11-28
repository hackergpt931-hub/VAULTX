package com.example.vaultx.crypto

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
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
        return "$ENVELOPE_PREFIX:$keyVersion:${UrlBase64.encode(iv)}:${UrlBase64.encode(ciphertext)}"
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
            UrlBase64.decode(parts[2])
        } catch (e: IllegalArgumentException) {
            throw CorruptedVaultDataException("Malformed IV in envelope.", e)
        }
        if (iv.size != IV_LENGTH_BYTES) {
            throw CorruptedVaultDataException("Unexpected IV length: ${iv.size}")
        }

        val ciphertext = try {
            UrlBase64.decode(parts[3])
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

    fun encodeBase64(bytes: ByteArray): String = UrlBase64.encode(bytes)

    fun decodeBase64(value: String): ByteArray = UrlBase64.decode(value)

    private object UrlBase64 {
        private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        private val DECODE_TABLE = IntArray(128) { -1 }.apply {
            ALPHABET.forEachIndexed { index, ch -> this[ch.code] = index }
        }

        fun encode(input: ByteArray): String {
            if (input.isEmpty()) return ""
            val out = StringBuilder(((input.size + 2) / 3) * 4)
            var i = 0
            while (i + 2 < input.size) {
                val b0 = input[i].toInt() and 0xFF
                val b1 = input[i + 1].toInt() and 0xFF
                val b2 = input[i + 2].toInt() and 0xFF
                out.append(ALPHABET[b0 ushr 2])
                out.append(ALPHABET[((b0 and 0x03) shl 4) or (b1 ushr 4)])
                out.append(ALPHABET[((b1 and 0x0F) shl 2) or (b2 ushr 6)])
                out.append(ALPHABET[b2 and 0x3F])
                i += 3
            }
            val rem = input.size - i
            if (rem == 1) {
                val b0 = input[i].toInt() and 0xFF
                out.append(ALPHABET[b0 ushr 2])
                out.append(ALPHABET[(b0 and 0x03) shl 4])
            } else if (rem == 2) {
                val b0 = input[i].toInt() and 0xFF
                val b1 = input[i + 1].toInt() and 0xFF
                out.append(ALPHABET[b0 ushr 2])
                out.append(ALPHABET[((b0 and 0x03) shl 4) or (b1 ushr 4)])
                out.append(ALPHABET[(b1 and 0x0F) shl 2])
            }
            return out.toString()
        }

        fun decode(input: String): ByteArray {
            if (input.isEmpty()) return ByteArray(0)
            var end = input.length
            var paddingCount = 0
            while (end > 0 && input[end - 1] == '=') {
                end--
                paddingCount++
            }
            if (paddingCount > 2 || (paddingCount > 0 && input.length % 4 != 0)) {
                throw IllegalArgumentException("Invalid base64 padding.")
            }
            if (end % 4 == 1) {
                throw IllegalArgumentException("Invalid base64 length.")
            }
            val outLen = (end / 4) * 3 + when (end % 4) {
                2 -> 1
                3 -> 2
                else -> 0
            }
            val out = ByteArray(outLen)
            var inIdx = 0
            var outIdx = 0
            while (inIdx + 3 < end) {
                val c0 = decodeChar(input[inIdx])
                val c1 = decodeChar(input[inIdx + 1])
                val c2 = decodeChar(input[inIdx + 2])
                val c3 = decodeChar(input[inIdx + 3])
                out[outIdx++] = ((c0 shl 2) or (c1 ushr 4)).toByte()
                out[outIdx++] = (((c1 and 0x0F) shl 4) or (c2 ushr 2)).toByte()
                out[outIdx++] = (((c2 and 0x03) shl 6) or c3).toByte()
                inIdx += 4
            }
            val rem = end - inIdx
            if (rem == 2) {
                val c0 = decodeChar(input[inIdx])
                val c1 = decodeChar(input[inIdx + 1])
                out[outIdx] = ((c0 shl 2) or (c1 ushr 4)).toByte()
            } else if (rem == 3) {
                val c0 = decodeChar(input[inIdx])
                val c1 = decodeChar(input[inIdx + 1])
                val c2 = decodeChar(input[inIdx + 2])
                out[outIdx++] = ((c0 shl 2) or (c1 ushr 4)).toByte()
                out[outIdx] = (((c1 and 0x0F) shl 4) or (c2 ushr 2)).toByte()
            }
            return out
        }

        private fun decodeChar(ch: Char): Int {
            val code = ch.code
            if (code >= 128) throw IllegalArgumentException("Illegal base64 character: $ch")
            val mapped = DECODE_TABLE[code]
            if (mapped < 0) throw IllegalArgumentException("Illegal base64 character: $ch")
            return mapped
        }
    }
}
