package com.example.vaultx

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.vaultx.crypto.AesGcmCipher
import com.example.vaultx.crypto.DeviceKeyProtector
import com.example.vaultx.crypto.InvalidMasterPasswordException
import com.example.vaultx.crypto.KdfParams
import com.example.vaultx.crypto.SealedBiometricBlob
import com.example.vaultx.data.backup.RestoreMode
import com.example.vaultx.data.backup.VaultBackupManager
import com.example.vaultx.data.local.VaultDatabase
import com.example.vaultx.data.repository.VaultRepository
import com.example.vaultx.domain.model.BuiltInCategory
import com.example.vaultx.domain.model.DecryptedEntryPayload
import com.example.vaultx.domain.model.VaultEntry
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VaultRepositoryIntegrationTest {

    private lateinit var db: VaultDatabase
    private lateinit var repository: VaultRepository
    private lateinit var fakeProtector: FakeDeviceKeyProtector

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, VaultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fakeProtector = FakeDeviceKeyProtector()
        repository = VaultRepository(db, fakeProtector)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `vault creation, lock, wrong password rejection, biometric unlock, and recovery unlock`() = runBlocking {
        val recoveryKey = "VX-2345-6789-ABCD-EFGH-JKLM-NPQR-STUV-WXYZ"
        repository.createNewVault("MasterPassphrase#2026".toCharArray(), KdfParams.STANDARD, recoveryKey)
        assertTrue(repository.isUnlocked())

        // Enroll fake biometric cipher
        val enrollCipher = repository.prepareBiometricEnrollmentCipher(requireBiometricAuth = false)
        repository.completeBiometricEnrollment(enrollCipher)

        repository.saveEntry(
            VaultEntry(
                id = "item-1",
                categoryId = BuiltInCategory.LOGINS.id,
                folderId = null,
                isFavorite = false,
                createdAt = 1L,
                updatedAt = 1L,
                lastAccessedAt = 1L,
                keyVersion = 1,
                syncVersion = 1L,
                payload = DecryptedEntryPayload(title = "Proton", username = "user", password = "pw"),
            ),
        )

        repository.lockVault()
        assertFalse(repository.isUnlocked())
        assertTrue(repository.entries.value.isEmpty())

        // Wrong password must fail
        var failed = false
        try {
            repository.unlockWithMasterPassword("WrongPassword123".toCharArray())
        } catch (_: InvalidMasterPasswordException) {
            failed = true
        }
        assertTrue(failed)

        // Biometric unlock
        val bioDecryptCipher = repository.prepareBiometricUnlockCipher()
        repository.unlockWithBiometricCipher(bioDecryptCipher)
        assertTrue(repository.isUnlocked())
        assertEquals(1, repository.entries.value.size)

        // Recovery key unlock
        repository.lockVault()
        repository.unlockWithRecoveryKey(recoveryKey)
        assertTrue(repository.isUnlocked())
        assertEquals("Proton", repository.entries.value.first().payload.title)
    }

    @Test
    fun `deleting folder preserves entries and key rotation re-encrypts vault atomically`() = runBlocking {
        val oldRecovery = "VX-2345-6789-ABCD-EFGH-JKLM-NPQR-STUV-WXYZ"
        repository.createNewVault("OldMasterPass#2026".toCharArray(), KdfParams.STANDARD, oldRecovery)

        val folder = repository.createFolder("Work")
        repository.saveEntry(
            VaultEntry(
                id = "e-work",
                categoryId = BuiltInCategory.API_KEYS.id,
                folderId = folder.id,
                isFavorite = true,
                createdAt = 1L,
                updatedAt = 1L,
                lastAccessedAt = 1L,
                keyVersion = 1,
                syncVersion = 1L,
                payload = DecryptedEntryPayload(title = "Stripe", apiProvider = "Stripe", secretKey = "sk_live_test"),
            ),
        )

        repository.deleteFolderPreservingEntries(folder.id)
        assertTrue(repository.folders.value.isEmpty())
        assertEquals(1, repository.entries.value.size)
        assertNull(repository.entries.value.first().folderId)

        // Key rotation
        val newRecovery = repository.rotateMasterPasswordAndKeys(
            currentPassword = "OldMasterPass#2026".toCharArray(),
            newPassword = "NewMasterPass#2027".toCharArray(),
            newKdfParams = KdfParams.STANDARD,
        )
        repository.lockVault()

        // Old password must fail after rotation
        var oldFailed = false
        try {
            repository.unlockWithMasterPassword("OldMasterPass#2026".toCharArray())
        } catch (_: InvalidMasterPasswordException) {
            oldFailed = true
        }
        assertTrue(oldFailed)

        // New password unlocks rotated key v2 entries
        repository.unlockWithMasterPassword("NewMasterPass#2027".toCharArray())
        val rotatedEntry = repository.entries.value.first()
        assertEquals(2, rotatedEntry.keyVersion)
        assertEquals("sk_live_test", rotatedEntry.payload.secretKey)

        // New recovery key also works
        repository.lockVault()
        repository.unlockWithRecoveryKey(newRecovery)
        assertTrue(repository.isUnlocked())
    }

    @Test
    fun `concurrent writes preserve all entries and backup merge restores safely`() = runBlocking {
        repository.createNewVault("ConcurrentVault#2026".toCharArray(), KdfParams.STANDARD, "VX-2345-6789-ABCD-EFGH-JKLM-NPQR-STUV-WXYZ")

        val jobs = (1..10).map { i ->
            async {
                repository.saveEntry(
                    VaultEntry(
                        id = "entry-$i",
                        categoryId = BuiltInCategory.LOGINS.id,
                        folderId = null,
                        isFavorite = false,
                        createdAt = i.toLong(),
                        updatedAt = i.toLong(),
                        lastAccessedAt = i.toLong(),
                        keyVersion = 1,
                        syncVersion = 1L,
                        payload = DecryptedEntryPayload(
                            title = "Service $i",
                            username = "u$i",
                            password = if (i <= 2) "weak" else "Strong#Unique#$i",
                        ),
                    ),
                )
            }
        }
        jobs.awaitAll()
        assertEquals(10, repository.entries.value.size)

        val audit = repository.analyzeSecurity("Unlocked", null, false)
        assertEquals(2, audit.weakPasswords.size)

        val backupManager = VaultBackupManager()
        val exported = backupManager.exportEncryptedBackup(
            backupPassword = "ExportPassword99".toCharArray(),
            vaultId = repository.activeVaultId.value,
            entries = repository.entries.value,
            folders = repository.folders.value,
            customCategories = emptyList(),
        )
        repository.deleteEntry("entry-1")
        assertEquals(9, repository.entries.value.size)

        val snapshot = backupManager.decryptBackup(exported, "ExportPassword99".toCharArray())
        val summary = repository.applyRestoredSnapshot(snapshot, RestoreMode.MERGE)
        assertEquals(1, summary.addedCount)
        assertEquals(10, repository.entries.value.size)
    }

    @Test
    fun `renaming and deleting custom category preserves entries by moving them to Custom`() = runBlocking {
        repository.createNewVault("CategoryVault#2026".toCharArray(), KdfParams.STANDARD, "VX-2345-6789-ABCD-EFGH-JKLM-NPQR-STUV-WXYZ")
        val cat = repository.createCustomCategory("Cloud Infra")
        repository.saveEntry(
            VaultEntry(
                id = "cat-entry-1",
                categoryId = cat.id,
                folderId = null,
                isFavorite = false,
                createdAt = 1L,
                updatedAt = 1L,
                lastAccessedAt = 1L,
                keyVersion = 1,
                syncVersion = 1L,
                payload = DecryptedEntryPayload(title = "Hetzner Root"),
            ),
        )

        repository.renameCustomCategory(cat.id, "Bare Metal")
        assertEquals("Bare Metal", repository.customCategories.value.first().name)

        repository.deleteCustomCategoryPreservingEntries(cat.id)
        assertTrue(repository.customCategories.value.isEmpty())
        assertEquals(1, repository.entries.value.size)
        assertEquals(BuiltInCategory.CUSTOM.id, repository.entries.value.first().categoryId)
    }

    private class FakeDeviceKeyProtector : DeviceKeyProtector {
        private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256, SecureRandom()) }.generateKey()

        override fun isKeystoreSupported(): Boolean = true

        override fun getOrCreateBiometricEncryptCipher(requireBiometricAuth: Boolean): Cipher {
            return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
        }

        override fun getBiometricDecryptCipher(ivBase64: String): Cipher {
            val iv = AesGcmCipher.decodeBase64(ivBase64)
            return Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            }
        }

        override fun sealDekWithCipher(dekBytes: ByteArray, cipher: Cipher): SealedBiometricBlob {
            return SealedBiometricBlob(
                ivBase64 = AesGcmCipher.encodeBase64(cipher.iv),
                ciphertextBase64 = AesGcmCipher.encodeBase64(cipher.doFinal(dekBytes)),
            )
        }

        override fun unsealDekWithCipher(ciphertextBase64: String, cipher: Cipher): ByteArray {
            return cipher.doFinal(AesGcmCipher.decodeBase64(ciphertextBase64))
        }

        override fun deleteBiometricKey() = Unit
    }
}
