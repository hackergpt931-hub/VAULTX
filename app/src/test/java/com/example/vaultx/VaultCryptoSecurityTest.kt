package com.example.vaultx

import com.example.vaultx.crypto.AesGcmCipher
import com.example.vaultx.crypto.Argon2Kdf
import com.example.vaultx.crypto.BackupIntegrityException
import com.example.vaultx.crypto.CorruptedVaultDataException
import com.example.vaultx.crypto.KdfParams
import com.example.vaultx.crypto.PasswordGenOptions
import com.example.vaultx.crypto.PasswordGenerator
import com.example.vaultx.crypto.RecoveryKitManager
import com.example.vaultx.data.backup.VaultBackupManager
import com.example.vaultx.domain.model.BuiltInCategory
import com.example.vaultx.domain.model.DecryptedEntryPayload
import com.example.vaultx.domain.model.VaultEntry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultCryptoSecurityTest {

    @Test
    fun `argon2id produces deterministic 256-bit key for same password and salt`() {
        val salt = Argon2Kdf.generateSalt(16)
        val params = KdfParams(memoryKiB = 4096, iterations = 1, parallelism = 1)
        val k1 = Argon2Kdf.deriveKey("correct-horse-battery".toCharArray(), salt, params)
        val k2 = Argon2Kdf.deriveKey("correct-horse-battery".toCharArray(), salt, params)
        assertEquals(32, k1.size)
        assertArrayEquals(k1, k2)

        val differentSalt = Argon2Kdf.generateSalt(16)
        val k3 = Argon2Kdf.deriveKey("correct-horse-battery".toCharArray(), differentSalt, params)
        assertFalse(k1.contentEquals(k3))
    }

    @Test
    fun `aes gcm uses unique nonces and rejects tampered ciphertext or mismatched aad`() {
        val key = Argon2Kdf.generateKey256()
        val plaintext = "super-secret-api-token-998877"
        val aad = "entry:id-1:1"

        val c1 = AesGcmCipher.encryptString(plaintext, key, 1, aad)
        val c2 = AesGcmCipher.encryptString(plaintext, key, 1, aad)
        assertNotEquals(c1, c2) // Unique random 96-bit IV every time

        assertEquals(plaintext, AesGcmCipher.decryptString(c1, key, aad))

        // Mismatched AAD must fail tag verification
        assertThrows(CorruptedVaultDataException::class.java) {
            AesGcmCipher.decryptString(c1, key, "entry:id-2:1")
        }

        // Tampered ciphertext character must fail tag verification
        val tampered = c1.dropLast(1) + if (c1.last() == 'A') 'B' else 'A'
        assertThrows(CorruptedVaultDataException::class.java) {
            AesGcmCipher.decryptString(tampered, key, aad)
        }
    }

    @Test
    fun `password generator enforces options and excludes ambiguous chars`() {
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
        assertTrue(strength.entropyBits > 70.0)
    }

    @Test
    fun `modified encrypted backup fails integrity verification`() {
        val backupMgr = VaultBackupManager()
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
            payload = DecryptedEntryPayload(title = "GitHub", username = "alice", password = "s3cr3t!Password#9"),
        )
        val json = backupMgr.exportEncryptedBackup(
            backupPassword = "backup-passphrase-123".toCharArray(),
            vaultId = "vault-test",
            entries = listOf(entry),
            folders = emptyList(),
            customCategories = emptyList(),
            kdfParams = KdfParams(4096, 1, 1),
        )

        val restored = backupMgr.decryptBackup(json, "backup-passphrase-123".toCharArray())
        assertEquals(1, restored.entries.size)
        assertEquals("GitHub", restored.entries.first().payload.title)

        // Wrong backup password
        assertThrows(BackupIntegrityException::class.java) {
            backupMgr.decryptBackup(json, "wrong-backup-password".toCharArray())
        }

        // Tampered payload hash
        val tampered = json.replace("\"payloadSha256Hex\":\"", "\"payloadSha256Hex\":\"0000")
        assertThrows(BackupIntegrityException::class.java) {
            backupMgr.decryptBackup(tampered, "backup-passphrase-123".toCharArray())
        }
    }

    @Test
    fun `recovery key generates expected format and normalizes cleanly`() {
        val key = RecoveryKitManager.generateRecoveryKey()
        assertTrue(key.startsWith("VX-"))
        val normalized = RecoveryKitManager.normalizeRecoveryKey(key.lowercase().replace("-", " "))
        assertEquals(32, normalized.size)
    }
}
