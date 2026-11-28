package com.example.vaultx

import com.example.vaultx.crypto.AesGcmCipher
import com.example.vaultx.crypto.Argon2Kdf
import com.example.vaultx.crypto.BackupIntegrityException
import com.example.vaultx.crypto.CorruptedVaultDataException
import com.example.vaultx.crypto.KdfParams
import com.example.vaultx.crypto.PasswordGenOptions
import com.example.vaultx.crypto.PasswordGenerator
import com.example.vaultx.crypto.PasswordStrengthLabel
import com.example.vaultx.crypto.RecoveryKitManager
import com.example.vaultx.data.backup.VaultBackupManager
import com.example.vaultx.domain.model.BuiltInCategory
import com.example.vaultx.domain.model.DecryptedEntryPayload
import com.example.vaultx.domain.model.VaultEntry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultCryptoAndSecurityTest {

    @Test
    fun `argon2id derives deterministic 256-bit key for same password and salt`() {
        val salt = Argon2Kdf.generateSalt(16)
        val params = KdfParams(memoryKiB = 4096, iterations = 1, parallelism = 1)
        val k1 = Argon2Kdf.deriveKey("correct-horse-battery-staple".toCharArray(), salt, params)
        val k2 = Argon2Kdf.deriveKey("correct-horse-battery-staple".toCharArray(), salt, params)
        val k3 = Argon2Kdf.deriveKey("wrong-password-123".toCharArray(), salt, params)

        assertEquals(32, k1.size)
        assertArrayEquals(k1, k2)
        assertFalse(k1.contentEquals(k3))
    }

    @Test
    fun `aes gcm uses unique nonces and verifies authentication tag and AAD`() {
        val key = Argon2Kdf.generateKey256()
        val aad = "entry:test-1:1"
        val ct1 = AesGcmCipher.encryptString("secret-token-value", key, 1, aad)
        val ct2 = AesGcmCipher.encryptString("secret-token-value", key, 1, aad)

        assertNotEquals("Each encryption must generate a unique nonce", ct1, ct2)
        assertEquals("secret-token-value", AesGcmCipher.decryptString(ct1, key, aad))

        // Wrong AAD must fail authentication
        var aadFailed = false
        try {
            AesGcmCipher.decryptString(ct1, key, "entry:other:1")
        } catch (_: CorruptedVaultDataException) {
            aadFailed = true
        }
        assertTrue(aadFailed)

        // Modified ciphertext must fail GCM tag verification
        val parts = ct1.split(":").toMutableList()
        val tamperedCt = parts[3].dropLast(2) + "AA"
        parts[3] = tamperedCt
        var tagFailed = false
        try {
            AesGcmCipher.decryptString(parts.joinToString(":"), key, aad)
        } catch (_: CorruptedVaultDataException) {
            tagFailed = true
        }
        assertTrue(tagFailed)
    }

    @Test
    fun `truncated or corrupted envelope throws CorruptedVaultDataException`() {
        val key = Argon2Kdf.generateKey256()
        val valid = AesGcmCipher.encryptString("hello", key, 1, "aad")
        val truncated = valid.substring(0, valid.length - 10)
        var threw = false
        try {
            AesGcmCipher.decryptString(truncated, key, "aad")
        } catch (_: CorruptedVaultDataException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun `password generator honors options and excludes ambiguous characters`() {
        val opts = PasswordGenOptions(
            length = 28,
            includeUppercase = true,
            includeLowercase = true,
            includeDigits = true,
            includeSymbols = true,
            excludeAmbiguous = true,
        )
        val generated = PasswordGenerator.generate(opts)
        assertEquals(28, generated.length)
        val ambiguous = setOf('0', 'O', 'o', '1', 'l', 'I', '|')
        assertTrue(generated.none { it in ambiguous })

        val strength = PasswordGenerator.analyzeStrength(generated)
        assertTrue(strength.score >= 3)
        assertTrue(strength.entropyBits > 80.0)

        val weak = PasswordGenerator.analyzeStrength("123456")
        assertEquals(PasswordStrengthLabel.CRITICAL, weak.label)
    }

    @Test
    fun `recovery key generates expected format and normalizes cleanly`() {
        val key = RecoveryKitManager.generateRecoveryKey()
        assertTrue(key.startsWith("VX-"))
        val normalized = RecoveryKitManager.normalizeRecoveryKey(key.lowercase().replace("-", " "))
        assertEquals(32, normalized.size)
    }

    @Test
    fun `modified encrypted backup fails integrity verification`() {
        val backupManager = VaultBackupManager()
        val entry = VaultEntry(
            id = "e1",
            categoryId = BuiltInCategory.LOGINS.id,
            folderId = null,
            isFavorite = true,
            createdAt = 1000L,
            updatedAt = 2000L,
            lastAccessedAt = 2000L,
            keyVersion = 1,
            syncVersion = 1L,
            payload = DecryptedEntryPayload(title = "GitHub", username = "dev", password = "Sup3r!SecretValue"),
        )
        val exported = backupManager.exportEncryptedBackup(
            backupPassword = "backup-passphrase-123".toCharArray(),
            vaultId = "vault-1",
            entries = listOf(entry),
            folders = emptyList(),
            customCategories = emptyList(),
            kdfParams = KdfParams(memoryKiB = 4096, iterations = 1, parallelism = 1),
        )

        val decrypted = backupManager.decryptBackup(exported, "backup-passphrase-123".toCharArray())
        assertEquals(1, decrypted.entries.size)
        assertEquals("Sup3r!SecretValue", decrypted.entries.first().payload.password)

        // Wrong backup password
        var wrongPwFailed = false
        try {
            backupManager.decryptBackup(exported, "wrong-backup-pass".toCharArray())
        } catch (_: BackupIntegrityException) {
            wrongPwFailed = true
        }
        assertTrue(wrongPwFailed)

        // Tampered JSON payload
        val tampered = exported.replace("vault-1", "vault-2")
        var tamperFailed = false
        try {
            backupManager.decryptBackup(tampered, "backup-passphrase-123".toCharArray())
        } catch (_: BackupIntegrityException) {
            tamperFailed = true
        }
        assertTrue(tamperFailed)
    }
}
