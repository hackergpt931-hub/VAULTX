package com.example.vaultx

import com.example.vaultx.crypto.ActiveVaultKey
import com.example.vaultx.crypto.AesGcmCipher
import com.example.vaultx.crypto.Argon2Kdf
import com.example.vaultx.crypto.CorruptedVaultDataException
import com.example.vaultx.crypto.KdfParams
import com.example.vaultx.crypto.PasswordGenOptions
import com.example.vaultx.crypto.PasswordGenerator
import com.example.vaultx.crypto.PasswordStrengthLabel
import com.example.vaultx.crypto.RecoveryKitManager
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class CryptoEngineUnitTest {

    @Test
    fun `argon2id produces deterministic key for same salt and distinct key for new salt`() {
        val salt1 = Argon2Kdf.generateSalt(16)
        val salt2 = Argon2Kdf.generateSalt(16)
        val k1a = Argon2Kdf.deriveKey("correct-horse-battery-staple".toCharArray(), salt1, KdfParams.STANDARD)
        val k1b = Argon2Kdf.deriveKey("correct-horse-battery-staple".toCharArray(), salt1, KdfParams.STANDARD)
        val k2 = Argon2Kdf.deriveKey("correct-horse-battery-staple".toCharArray(), salt2, KdfParams.STANDARD)

        assertArrayEquals(k1a, k1b)
        assertFalse(k1a.contentEquals(k2))
        assertEquals(32, k1a.size)
    }

    @Test
    fun `aes gcm uses unique nonces and rejects tampered ciphertext or wrong aad`() {
        val key = Argon2Kdf.generateKey256()
        val plaintext = "super-secret-api-token-999"
        val aad = "entry:id-1:1"

        val enc1 = AesGcmCipher.encryptString(plaintext, key, 1, aad)
        val enc2 = AesGcmCipher.encryptString(plaintext, key, 1, aad)

        assertNotEquals(enc1, enc2)
        assertEquals(plaintext, AesGcmCipher.decryptString(enc1, key, aad))

        // Wrong AAD must fail authentication
        var aadFailed = false
        try {
            AesGcmCipher.decryptString(enc1, key, "entry:id-2:1")
        } catch (_: CorruptedVaultDataException) {
            aadFailed = true
        }
        assertTrue("Expected CorruptedVaultDataException for mismatched AAD", aadFailed)

        // Modified ciphertext tag must fail authentication
        val parts = enc1.split(":").toMutableList()
        val tamperedCt = parts[3].dropLast(2) + if (parts[3].endsWith("AA")) "BB" else "AA"
        parts[3] = tamperedCt
        var tagFailed = false
        try {
            AesGcmCipher.decryptString(parts.joinToString(":"), key, aad)
        } catch (_: CorruptedVaultDataException) {
            tagFailed = true
        }
        assertTrue("Expected CorruptedVaultDataException for tampered GCM tag", tagFailed)
    }

    @Test
    fun `active vault key zeroize wipes memory`() {
        val raw = ByteArray(32) { 0x42 }
        val active = ActiveVaultKey(raw, 1)
        assertTrue(active.isActive())
        val ref = active.unsafeBytes()
        active.zeroize()
        assertFalse(active.isActive())
        assertTrue(ref.all { it == 0.toByte() })
    }

    @Test
    fun `password generator enforces options and ambiguous exclusion`() {
        val opts = PasswordGenOptions(
            length = 28,
            includeUppercase = true,
            includeLowercase = true,
            includeDigits = true,
            includeSymbols = true,
            excludeAmbiguous = true,
        )
        val pw = PasswordGenerator.generate(opts)
        assertEquals(28, pw.length)
        val ambiguous = setOf('0', 'O', 'o', '1', 'l', 'I', '|')
        assertTrue(pw.none { it in ambiguous })

        val strength = PasswordGenerator.analyzeStrength(pw)
        assertTrue(strength.score >= 3)
        assertTrue(PasswordGenerator.analyzeStrength("123456").label == PasswordStrengthLabel.CRITICAL)
    }

    @Test
    fun `hkdf derives distinct subkeys per info label and recovery key normalizes cleanly`() {
        val dek = Argon2Kdf.generateKey256()
        val salt = "vault-id-1".toByteArray(StandardCharsets.UTF_8)
        val syncKey = Argon2Kdf.hkdfSha256(dek, salt, "sync".toByteArray(StandardCharsets.UTF_8))
        val otherKey = Argon2Kdf.hkdfSha256(dek, salt, "other".toByteArray(StandardCharsets.UTF_8))
        assertFalse(syncKey.contentEquals(otherKey))

        val rec = RecoveryKitManager.generateRecoveryKey()
        assertTrue(rec.startsWith("VX-"))
        val norm = RecoveryKitManager.normalizeRecoveryKey(rec.lowercase().replace("-", " "))
        assertEquals(32, norm.size)
    }

    @Test
    fun `url safe base64 matches rfc 4648 without padding and rejects malformed input`() {
        val jvmEncoder = java.util.Base64.getUrlEncoder().withoutPadding()
        for (len in 0..64) {
            val data = ByteArray(len) { idx -> ((idx * 37 + len) and 0xFF).toByte() }
            val expected = jvmEncoder.encodeToString(data)
            val encoded = AesGcmCipher.encodeBase64(data)
            assertEquals("Mismatch for length $len", expected, encoded)
            assertArrayEquals("Decode mismatch for length $len", data, AesGcmCipher.decodeBase64(encoded))
        }

        var rejectedInvalid = false
        try {
            AesGcmCipher.decodeBase64("not*valid!base64")
        } catch (_: IllegalArgumentException) {
            rejectedInvalid = true
        }
        assertTrue(rejectedInvalid)
    }
}
