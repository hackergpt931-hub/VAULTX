package com.example.vaultx.data.repository

import com.example.vaultx.crypto.ActiveVaultKey
import com.example.vaultx.crypto.AesGcmCipher
import com.example.vaultx.crypto.Argon2Kdf
import com.example.vaultx.crypto.CorruptedVaultDataException
import com.example.vaultx.crypto.DeviceKeyProtector
import com.example.vaultx.crypto.InvalidMasterPasswordException
import com.example.vaultx.crypto.InvalidRecoveryKeyException
import com.example.vaultx.crypto.KdfParams
import com.example.vaultx.crypto.PasswordGenerator
import com.example.vaultx.crypto.RecoveryKitManager
import com.example.vaultx.data.backup.RestoreMode
import com.example.vaultx.data.backup.VaultSnapshotPayload
import com.example.vaultx.data.local.CustomCategoryEntity
import com.example.vaultx.data.local.FolderEntity
import com.example.vaultx.data.local.VaultDatabase
import com.example.vaultx.data.local.VaultEntryEntity
import com.example.vaultx.data.local.VaultHeaderEntity
import com.example.vaultx.domain.model.BuiltInCategory
import com.example.vaultx.domain.model.DecryptedEntryPayload
import com.example.vaultx.domain.model.RecommendationSeverity
import com.example.vaultx.domain.model.RestoreSummary
import com.example.vaultx.domain.model.SecurityAuditReport
import com.example.vaultx.domain.model.SecurityRecommendation
import com.example.vaultx.domain.model.VaultCategoryItem
import com.example.vaultx.domain.model.VaultEntry
import com.example.vaultx.domain.model.VaultFolder
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Arrays
import java.util.UUID
import javax.crypto.Cipher

class VaultRepository(
    private val database: VaultDatabase,
    private val keyProtector: DeviceKeyProtector,
    private val moshi: Moshi = Moshi.Builder().build(),
) {
    private val payloadAdapter = moshi.adapter(DecryptedEntryPayload::class.java)
    private val mutex = Mutex()

    @Volatile
    private var activeKey: ActiveVaultKey? = null

    private val _entries = MutableStateFlow<List<VaultEntry>>(emptyList())
    val entries: StateFlow<List<VaultEntry>> = _entries.asStateFlow()

    private val _folders = MutableStateFlow<List<VaultFolder>>(emptyList())
    val folders: StateFlow<List<VaultFolder>> = _folders.asStateFlow()

    private val _customCategories = MutableStateFlow<List<CustomCategoryEntity>>(emptyList())
    val customCategories: StateFlow<List<CustomCategoryEntity>> = _customCategories.asStateFlow()

    private val _activeVaultId = MutableStateFlow("")
    val activeVaultId: StateFlow<String> = _activeVaultId.asStateFlow()

    fun observeHasVault(): Flow<Boolean> =
        database.vaultHeaderDao().observeHeader().map { it != null }

    suspend fun hasVault(): Boolean = withContext(Dispatchers.IO) {
        database.vaultHeaderDao().getHeader() != null
    }

    suspend fun getVaultHeader(): VaultHeaderEntity? = withContext(Dispatchers.IO) {
        database.vaultHeaderDao().getHeader()
    }

    fun isUnlocked(): Boolean = activeKey?.isActive() == true

    suspend fun createNewVault(
        masterPassword: CharArray,
        kdfParams: KdfParams,
        recoveryKey: String,
    ): String = withContext(Dispatchers.IO) {
        mutex.withLock {
            require(masterPassword.size >= 10) { "Master password must be at least 10 characters." }

            val vaultId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val keyVersion = 1
            val dekBytes = Argon2Kdf.generateKey256()

            val passwordSalt = Argon2Kdf.generateSalt(16)
            val passwordKek = Argon2Kdf.deriveKey(masterPassword, passwordSalt, kdfParams)

            val normalizedRecovery = RecoveryKitManager.normalizeRecoveryKey(recoveryKey)
            val recoverySalt = Argon2Kdf.generateSalt(16)
            val recoveryKek = Argon2Kdf.deriveKey(normalizedRecovery, recoverySalt, KdfParams.STANDARD)

            try {
                val encryptedDekByPassword = AesGcmCipher.encryptBytes(
                    plaintext = dekBytes,
                    keyBytes = passwordKek,
                    keyVersion = keyVersion,
                    aad = "vault_dek:$vaultId:$keyVersion",
                )
                val encryptedDekByRecovery = AesGcmCipher.encryptBytes(
                    plaintext = dekBytes,
                    keyBytes = recoveryKek,
                    keyVersion = keyVersion,
                    aad = "vault_recovery_dek:$vaultId:$keyVersion",
                )
                val keyVerificationTag = AesGcmCipher.encryptString(
                    plaintext = "VAULTX_VERIFIED_$vaultId",
                    keyBytes = dekBytes,
                    keyVersion = keyVersion,
                    aad = "vault_check:$vaultId:$keyVersion",
                )

                val header = VaultHeaderEntity(
                    id = 1,
                    vaultId = vaultId,
                    kdfSaltBase64 = AesGcmCipher.encodeBase64(passwordSalt),
                    kdfMemoryKiB = kdfParams.memoryKiB,
                    kdfIterations = kdfParams.iterations,
                    kdfParallelism = kdfParams.parallelism,
                    encryptedDekByPassword = encryptedDekByPassword,
                    recoverySaltBase64 = AesGcmCipher.encodeBase64(recoverySalt),
                    encryptedDekByRecovery = encryptedDekByRecovery,
                    keyVersion = keyVersion,
                    keyVerificationTag = keyVerificationTag,
                    createdAt = now,
                    updatedAt = now,
                )

                database.replaceVaultContentsAtomically(emptyList(), emptyList(), emptyList())
                database.vaultHeaderDao().upsertHeader(header)
                setUnlockedKeyLocked(dekBytes, keyVersion, vaultId)
                refreshInMemoryStateLocked()
                vaultId
            } finally {
                Arrays.fill(passwordKek, 0.toByte())
                Arrays.fill(recoveryKek, 0.toByte())
                Arrays.fill(dekBytes, 0.toByte())
                Arrays.fill(normalizedRecovery, '\u0000')
            }
        }
    }

    suspend fun unlockWithMasterPassword(masterPassword: CharArray) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val header = database.vaultHeaderDao().getHeader()
                ?: throw CorruptedVaultDataException("No vault initialized on this device.")

            val salt = AesGcmCipher.decodeBase64(header.kdfSaltBase64)
            val params = KdfParams(
                memoryKiB = header.kdfMemoryKiB,
                iterations = header.kdfIterations,
                parallelism = header.kdfParallelism,
            )
            val passwordKek = Argon2Kdf.deriveKey(masterPassword, salt, params)
            val dekBytes = try {
                val (_, unwrapped) = try {
                    AesGcmCipher.decryptBytes(
                        payload = header.encryptedDekByPassword,
                        keyBytes = passwordKek,
                        expectedAad = "vault_dek:${header.vaultId}:${header.keyVersion}",
                    )
                } catch (_: Exception) {
                    throw InvalidMasterPasswordException()
                }
                unwrapped
            } finally {
                Arrays.fill(passwordKek, 0.toByte())
            }

            try {
                verifyVaultTag(dekBytes, header)
                setUnlockedKeyLocked(dekBytes, header.keyVersion, header.vaultId)
                refreshInMemoryStateLocked()
            } finally {
                Arrays.fill(dekBytes, 0.toByte())
            }
        }
    }

    suspend fun unlockWithRecoveryKey(recoveryKeyInput: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val header = database.vaultHeaderDao().getHeader()
                ?: throw CorruptedVaultDataException("No vault initialized on this device.")
            val recoverySaltB64 = header.recoverySaltBase64
                ?: throw InvalidRecoveryKeyException("No recovery key configured for this vault.")
            val encryptedRecoveryDek = header.encryptedDekByRecovery
                ?: throw InvalidRecoveryKeyException("No recovery key configured for this vault.")

            val normalized = RecoveryKitManager.normalizeRecoveryKey(recoveryKeyInput)
            if (normalized.isEmpty()) throw InvalidRecoveryKeyException()
            val salt = AesGcmCipher.decodeBase64(recoverySaltB64)
            val recoveryKek = Argon2Kdf.deriveKey(normalized, salt, KdfParams.STANDARD)

            val dekBytes = try {
                val (_, unwrapped) = try {
                    AesGcmCipher.decryptBytes(
                        payload = encryptedRecoveryDek,
                        keyBytes = recoveryKek,
                        expectedAad = "vault_recovery_dek:${header.vaultId}:${header.keyVersion}",
                    )
                } catch (_: Exception) {
                    throw InvalidRecoveryKeyException()
                }
                unwrapped
            } finally {
                Arrays.fill(recoveryKek, 0.toByte())
                Arrays.fill(normalized, '\u0000')
            }

            try {
                verifyVaultTag(dekBytes, header)
                setUnlockedKeyLocked(dekBytes, header.keyVersion, header.vaultId)
                refreshInMemoryStateLocked()
            } finally {
                Arrays.fill(dekBytes, 0.toByte())
            }
        }
    }

    suspend fun verifyMasterPasswordOnly(masterPassword: CharArray): Boolean = withContext(Dispatchers.IO) {
        val header = database.vaultHeaderDao().getHeader() ?: return@withContext false
        val salt = AesGcmCipher.decodeBase64(header.kdfSaltBase64)
        val params = KdfParams(header.kdfMemoryKiB, header.kdfIterations, header.kdfParallelism)
        val kek = Argon2Kdf.deriveKey(masterPassword, salt, params)
        return@withContext try {
            val (_, dek) = AesGcmCipher.decryptBytes(
                payload = header.encryptedDekByPassword,
                keyBytes = kek,
                expectedAad = "vault_dek:${header.vaultId}:${header.keyVersion}",
            )
            Arrays.fill(dek, 0.toByte())
            true
        } catch (_: Exception) {
            false
        } finally {
            Arrays.fill(kek, 0.toByte())
        }
    }

    fun prepareBiometricEnrollmentCipher(requireBiometricAuth: Boolean = true): Cipher {
        return keyProtector.getOrCreateBiometricEncryptCipher(requireBiometricAuth)
    }

    suspend fun completeBiometricEnrollment(cipher: Cipher) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val key = activeKey ?: error("Vault must be unlocked to enable biometric unlock.")
            val header = database.vaultHeaderDao().getHeader()
                ?: throw CorruptedVaultDataException("Vault header missing.")
            val sealed = keyProtector.sealDekWithCipher(key.unsafeBytes(), cipher)
            database.vaultHeaderDao().upsertHeader(
                header.copy(
                    encryptedDekByBiometric = sealed.ciphertextBase64,
                    biometricIvBase64 = sealed.ivBase64,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun prepareBiometricUnlockCipher(): Cipher = withContext(Dispatchers.IO) {
        val header = database.vaultHeaderDao().getHeader()
            ?: throw CorruptedVaultDataException("Vault header missing.")
        val ivBase64 = header.biometricIvBase64
            ?: throw CorruptedVaultDataException("Biometric unlock is not configured.")
        keyProtector.getBiometricDecryptCipher(ivBase64)
    }

    suspend fun unlockWithBiometricCipher(cipher: Cipher) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val header = database.vaultHeaderDao().getHeader()
                ?: throw CorruptedVaultDataException("Vault header missing.")
            val ciphertext = header.encryptedDekByBiometric
                ?: throw CorruptedVaultDataException("Biometric unlock is not configured.")
            val dekBytes = keyProtector.unsealDekWithCipher(ciphertext, cipher)
            try {
                verifyVaultTag(dekBytes, header)
                setUnlockedKeyLocked(dekBytes, header.keyVersion, header.vaultId)
                refreshInMemoryStateLocked()
            } finally {
                Arrays.fill(dekBytes, 0.toByte())
            }
        }
    }

    suspend fun disableBiometricUnlock() = withContext(Dispatchers.IO) {
        mutex.withLock {
            keyProtector.deleteBiometricKey()
            val header = database.vaultHeaderDao().getHeader() ?: return@withLock
            database.vaultHeaderDao().upsertHeader(
                header.copy(
                    encryptedDekByBiometric = null,
                    biometricIvBase64 = null,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    /**
     * Performs full cryptographic key rotation: derives a new DEK, re-encrypts every entry and folder
     * atomically in a single Room transaction, and wraps the new DEK with the new Master Password.
     */
    suspend fun rotateMasterPasswordAndKeys(
        currentPassword: CharArray,
        newPassword: CharArray,
        newKdfParams: KdfParams = KdfParams.STANDARD,
    ): String = withContext(Dispatchers.IO) {
        mutex.withLock {
            require(newPassword.size >= 10) { "New master password must be at least 10 characters." }
            val header = database.vaultHeaderDao().getHeader()
                ?: throw CorruptedVaultDataException("Vault header missing.")

            val currentSalt = AesGcmCipher.decodeBase64(header.kdfSaltBase64)
            val currentParams = KdfParams(header.kdfMemoryKiB, header.kdfIterations, header.kdfParallelism)
            val currentKek = Argon2Kdf.deriveKey(currentPassword, currentSalt, currentParams)

            val oldDek = try {
                val (_, bytes) = try {
                    AesGcmCipher.decryptBytes(
                        payload = header.encryptedDekByPassword,
                        keyBytes = currentKek,
                        expectedAad = "vault_dek:${header.vaultId}:${header.keyVersion}",
                    )
                } catch (_: Exception) {
                    throw InvalidMasterPasswordException()
                }
                bytes
            } finally {
                Arrays.fill(currentKek, 0.toByte())
            }

            val newVersion = header.keyVersion + 1
            val newDek = Argon2Kdf.generateKey256()
            val newSalt = Argon2Kdf.generateSalt(16)
            val newKek = Argon2Kdf.deriveKey(newPassword, newSalt, newKdfParams)

            val newRecoveryKey = RecoveryKitManager.generateRecoveryKey()
            val normalizedRec = RecoveryKitManager.normalizeRecoveryKey(newRecoveryKey)
            val newRecSalt = Argon2Kdf.generateSalt(16)
            val newRecKek = Argon2Kdf.deriveKey(normalizedRec, newRecSalt, KdfParams.STANDARD)

            try {
                verifyVaultTag(oldDek, header)
                val existingEntries = database.vaultEntryDao().getAllActiveEntries()
                val reencryptedEntries = existingEntries.map { entity ->
                    val json = AesGcmCipher.decryptString(
                        payload = entity.encryptedPayload,
                        keyBytes = oldDek,
                        expectedAad = "entry:${entity.id}:${entity.keyVersion}",
                    )
                    val freshCipher = AesGcmCipher.encryptString(
                        plaintext = json,
                        keyBytes = newDek,
                        keyVersion = newVersion,
                        aad = "entry:${entity.id}:$newVersion",
                    )
                    entity.copy(
                        keyVersion = newVersion,
                        updatedAt = System.currentTimeMillis(),
                        encryptedPayload = freshCipher,
                    )
                }

                val existingFolders = database.folderDao().getAllFolders()
                val reencryptedFolders = existingFolders.map { folder ->
                    val name = AesGcmCipher.decryptString(
                        payload = folder.encryptedName,
                        keyBytes = oldDek,
                        expectedAad = "folder:${folder.id}:${folder.keyVersion}",
                    )
                    val freshNameCipher = AesGcmCipher.encryptString(
                        plaintext = name,
                        keyBytes = newDek,
                        keyVersion = newVersion,
                        aad = "folder:${folder.id}:$newVersion",
                    )
                    folder.copy(
                        keyVersion = newVersion,
                        updatedAt = System.currentTimeMillis(),
                        encryptedName = freshNameCipher,
                    )
                }

                val updatedHeader = header.copy(
                    kdfSaltBase64 = AesGcmCipher.encodeBase64(newSalt),
                    kdfMemoryKiB = newKdfParams.memoryKiB,
                    kdfIterations = newKdfParams.iterations,
                    kdfParallelism = newKdfParams.parallelism,
                    encryptedDekByPassword = AesGcmCipher.encryptBytes(
                        plaintext = newDek,
                        keyBytes = newKek,
                        keyVersion = newVersion,
                        aad = "vault_dek:${header.vaultId}:$newVersion",
                    ),
                    recoverySaltBase64 = AesGcmCipher.encodeBase64(newRecSalt),
                    encryptedDekByRecovery = AesGcmCipher.encryptBytes(
                        plaintext = newDek,
                        keyBytes = newRecKek,
                        keyVersion = newVersion,
                        aad = "vault_recovery_dek:${header.vaultId}:$newVersion",
                    ),
                    // Invalidate old biometric wrap so user re-enrolls cleanly after key rotation
                    encryptedDekByBiometric = null,
                    biometricIvBase64 = null,
                    keyVersion = newVersion,
                    keyVerificationTag = AesGcmCipher.encryptString(
                        plaintext = "VAULTX_VERIFIED_${header.vaultId}",
                        keyBytes = newDek,
                        keyVersion = newVersion,
                        aad = "vault_check:${header.vaultId}:$newVersion",
                    ),
                    updatedAt = System.currentTimeMillis(),
                )

                keyProtector.deleteBiometricKey()
                database.rotateVaultKeyAtomically(updatedHeader, reencryptedEntries, reencryptedFolders)
                setUnlockedKeyLocked(newDek, newVersion, header.vaultId)
                refreshInMemoryStateLocked()
                newRecoveryKey
            } finally {
                Arrays.fill(oldDek, 0.toByte())
                Arrays.fill(newDek, 0.toByte())
                Arrays.fill(newKek, 0.toByte())
                Arrays.fill(newRecKek, 0.toByte())
                Arrays.fill(normalizedRec, '\u0000')
            }
        }
    }

    fun lockVault() {
        activeKey?.zeroize()
        activeKey = null
        _entries.value = emptyList()
        _folders.value = emptyList()
        _customCategories.value = emptyList()
    }

    suspend fun saveEntry(entry: VaultEntry): VaultEntry = withContext(Dispatchers.IO) {
        mutex.withLock {
            val key = activeKey ?: error("Vault is locked.")
            val now = System.currentTimeMillis()
            val normalizedId = entry.id.ifBlank { UUID.randomUUID().toString() }
            val json = payloadAdapter.toJson(entry.payload)
            val encrypted = AesGcmCipher.encryptString(
                plaintext = json,
                keyBytes = key.unsafeBytes(),
                keyVersion = key.keyVersion,
                aad = "entry:$normalizedId:${key.keyVersion}",
            )
            val entity = VaultEntryEntity(
                id = normalizedId,
                categoryId = entry.categoryId,
                folderId = entry.folderId,
                isFavorite = entry.isFavorite,
                createdAt = if (entry.createdAt > 0L) entry.createdAt else now,
                updatedAt = now,
                lastAccessedAt = if (entry.lastAccessedAt > 0L) entry.lastAccessedAt else now,
                keyVersion = key.keyVersion,
                syncVersion = entry.syncVersion + 1L,
                isDeleted = false,
                encryptedPayload = encrypted,
            )
            database.vaultEntryDao().upsertEntry(entity)
            refreshInMemoryStateLocked()
            entry.copy(
                id = normalizedId,
                createdAt = entity.createdAt,
                updatedAt = entity.updatedAt,
                lastAccessedAt = entity.lastAccessedAt,
                keyVersion = key.keyVersion,
                syncVersion = entity.syncVersion,
            )
        }
    }

    suspend fun duplicateEntry(entry: VaultEntry): VaultEntry {
        val now = System.currentTimeMillis()
        val copy = entry.copy(
            id = UUID.randomUUID().toString(),
            createdAt = now,
            updatedAt = now,
            lastAccessedAt = now,
            syncVersion = 1L,
            payload = entry.payload.copy(title = "${entry.payload.title} (Copy)"),
        )
        return saveEntry(copy)
    }

    suspend fun toggleFavorite(entryId: String) {
        val existing = _entries.value.firstOrNull { it.id == entryId } ?: return
        saveEntry(existing.copy(isFavorite = !existing.isFavorite))
    }

    suspend fun moveEntryToFolder(entryId: String, folderId: String?) {
        val existing = _entries.value.firstOrNull { it.id == entryId } ?: return
        saveEntry(existing.copy(folderId = folderId))
    }

    suspend fun deleteEntry(entryId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            database.vaultEntryDao().hardDeleteEntry(entryId)
            refreshInMemoryStateLocked()
        }
    }

    suspend fun touchEntryAccessed(entryId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (activeKey?.isActive() != true) return@withLock
            database.vaultEntryDao().touchLastAccessed(entryId, System.currentTimeMillis())
            refreshInMemoryStateLocked()
        }
    }

    suspend fun createFolder(name: String): VaultFolder = withContext(Dispatchers.IO) {
        mutex.withLock {
            val key = activeKey ?: error("Vault is locked.")
            val trimmed = name.trim()
            require(trimmed.isNotEmpty()) { "Folder name cannot be blank." }
            val id = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val encryptedName = AesGcmCipher.encryptString(
                plaintext = trimmed,
                keyBytes = key.unsafeBytes(),
                keyVersion = key.keyVersion,
                aad = "folder:$id:${key.keyVersion}",
            )
            database.folderDao().upsertFolder(
                FolderEntity(id, encryptedName, key.keyVersion, now, now),
            )
            refreshInMemoryStateLocked()
            VaultFolder(id, trimmed, now, now)
        }
    }

    suspend fun renameFolder(folderId: String, newName: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val key = activeKey ?: error("Vault is locked.")
            val trimmed = newName.trim()
            require(trimmed.isNotEmpty()) { "Folder name cannot be blank." }
            val existing = database.folderDao().getAllFolders().firstOrNull { it.id == folderId } ?: return@withLock
            val encryptedName = AesGcmCipher.encryptString(
                plaintext = trimmed,
                keyBytes = key.unsafeBytes(),
                keyVersion = key.keyVersion,
                aad = "folder:$folderId:${key.keyVersion}",
            )
            database.folderDao().upsertFolder(
                existing.copy(
                    encryptedName = encryptedName,
                    keyVersion = key.keyVersion,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            refreshInMemoryStateLocked()
        }
    }

    suspend fun deleteFolderPreservingEntries(folderId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            database.deleteFolderSafely(folderId)
            refreshInMemoryStateLocked()
        }
    }

    suspend fun createCustomCategory(name: String): VaultCategoryItem = withContext(Dispatchers.IO) {
        mutex.withLock {
            val trimmed = name.trim()
            require(trimmed.isNotEmpty()) { "Category name cannot be blank." }
            val id = "custom_${UUID.randomUUID()}"
            val entity = CustomCategoryEntity(id, trimmed, System.currentTimeMillis())
            database.customCategoryDao().upsertCategory(entity)
            refreshInMemoryStateLocked()
            VaultCategoryItem(id, trimmed, isCustom = true, entryCount = 0)
        }
    }

    suspend fun renameCustomCategory(categoryId: String, newName: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val trimmed = newName.trim()
            require(trimmed.isNotEmpty()) { "Category name cannot be blank." }
            val existing = database.customCategoryDao().getAllCategories().firstOrNull { it.id == categoryId }
                ?: return@withLock
            database.customCategoryDao().upsertCategory(existing.copy(name = trimmed))
            refreshInMemoryStateLocked()
        }
    }

    suspend fun deleteCustomCategoryPreservingEntries(categoryId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            database.deleteCustomCategorySafely(categoryId, BuiltInCategory.CUSTOM.id)
            refreshInMemoryStateLocked()
        }
    }

    suspend fun applyRestoredSnapshot(
        snapshot: VaultSnapshotPayload,
        mode: RestoreMode,
    ): RestoreSummary = withContext(Dispatchers.IO) {
        mutex.withLock {
            val key = activeKey ?: error("Vault is locked.")
            val dek = key.unsafeBytes()
            val ver = key.keyVersion

            val existingEntries = _entries.value.associateBy { it.id }
            val existingFolders = _folders.value.associateBy { it.id }

            var added = 0
            var updated = 0
            var skipped = 0

            val targetFolders = mutableListOf<FolderEntity>()
            if (mode == RestoreMode.REPLACE) {
                for (f in snapshot.folders) {
                    targetFolders.add(
                        FolderEntity(
                            id = f.id,
                            encryptedName = AesGcmCipher.encryptString(f.name, dek, ver, "folder:${f.id}:$ver"),
                            keyVersion = ver,
                            createdAt = f.createdAt,
                            updatedAt = f.updatedAt,
                        ),
                    )
                }
            } else {
                val mergedFolderIds = existingFolders.keys.toMutableSet()
                for (f in snapshot.folders) {
                    if (f.id !in mergedFolderIds || (existingFolders[f.id]?.updatedAt ?: 0L) < f.updatedAt) {
                        targetFolders.add(
                            FolderEntity(
                                id = f.id,
                                encryptedName = AesGcmCipher.encryptString(f.name, dek, ver, "folder:${f.id}:$ver"),
                                keyVersion = ver,
                                createdAt = f.createdAt,
                                updatedAt = f.updatedAt,
                            ),
                        )
                    }
                }
            }

            val targetCategories = snapshot.customCategories.map {
                CustomCategoryEntity(it.id, it.name, it.createdAt)
            }

            val targetEntries = mutableListOf<VaultEntryEntity>()
            for (dto in snapshot.entries) {
                val existing = existingEntries[dto.id]
                val shouldWrite = when (mode) {
                    RestoreMode.REPLACE -> true
                    RestoreMode.MERGE -> existing == null || dto.updatedAt > existing.updatedAt
                }
                if (shouldWrite) {
                    val payloadJson = payloadAdapter.toJson(dto.payload)
                    val encrypted = AesGcmCipher.encryptString(payloadJson, dek, ver, "entry:${dto.id}:$ver")
                    targetEntries.add(
                        VaultEntryEntity(
                            id = dto.id,
                            categoryId = dto.categoryId,
                            folderId = dto.folderId,
                            isFavorite = dto.isFavorite,
                            createdAt = dto.createdAt,
                            updatedAt = dto.updatedAt,
                            lastAccessedAt = dto.lastAccessedAt,
                            keyVersion = ver,
                            syncVersion = dto.syncVersion,
                            isDeleted = false,
                            encryptedPayload = encrypted,
                        ),
                    )
                    if (existing == null) added++ else updated++
                } else {
                    skipped++
                }
            }

            if (mode == RestoreMode.REPLACE) {
                database.replaceVaultContentsAtomically(targetEntries, targetFolders, targetCategories)
            } else {
                if (targetFolders.isNotEmpty()) database.folderDao().upsertFolders(targetFolders)
                if (targetCategories.isNotEmpty()) database.customCategoryDao().upsertCategories(targetCategories)
                if (targetEntries.isNotEmpty()) database.vaultEntryDao().upsertEntries(targetEntries)
            }

            refreshInMemoryStateLocked()
            RestoreSummary(
                addedCount = added,
                updatedCount = updated,
                skippedCount = skipped,
                foldersRestored = targetFolders.size,
                categoriesRestored = targetCategories.size,
                modeName = mode.name,
            )
        }
    }

    suspend fun importCsvEntries(newEntries: List<VaultEntry>): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            val key = activeKey ?: error("Vault is locked.")
            val dek = key.unsafeBytes()
            val ver = key.keyVersion
            val entities = newEntries.map { entry ->
                val json = payloadAdapter.toJson(entry.payload)
                val encrypted = AesGcmCipher.encryptString(json, dek, ver, "entry:${entry.id}:$ver")
                VaultEntryEntity(
                    id = entry.id,
                    categoryId = entry.categoryId,
                    folderId = entry.folderId,
                    isFavorite = entry.isFavorite,
                    createdAt = entry.createdAt,
                    updatedAt = entry.updatedAt,
                    lastAccessedAt = entry.lastAccessedAt,
                    keyVersion = ver,
                    syncVersion = entry.syncVersion,
                    isDeleted = false,
                    encryptedPayload = encrypted,
                )
            }
            database.vaultEntryDao().upsertEntries(entities)
            refreshInMemoryStateLocked()
            entities.size
        }
    }

    fun analyzeSecurity(
        vaultLockStatus: String,
        lastBackupTimestamp: Long?,
        biometricEnabled: Boolean,
    ): SecurityAuditReport {
        val currentEntries = _entries.value
        val passwordEntries = currentEntries.filter {
            it.categoryId == BuiltInCategory.LOGINS.id ||
                it.categoryId == BuiltInCategory.EMAIL_ACCOUNTS.id ||
                it.categoryId == BuiltInCategory.WIFI_CREDENTIALS.id
        }

        val emptyPasswords = passwordEntries.filter { it.primarySecret().isBlank() }
        val weakPasswords = passwordEntries.filter {
            val secret = it.primarySecret()
            secret.isNotBlank() && PasswordGenerator.analyzeStrength(secret).score <= 1
        }

        val reusedGroups = passwordEntries
            .filter { it.primarySecret().isNotBlank() }
            .groupBy { it.primarySecret() }
            .values
            .filter { it.size > 1 }
            .toList()

        val duplicateCredentials = currentEntries
            .filter { it.payload.username.isNotBlank() || it.payload.websiteUrl.isNotBlank() }
            .groupBy {
                Triple(
                    it.payload.websiteUrl.trim().lowercase(),
                    it.payload.username.trim().lowercase(),
                    it.primarySecret(),
                )
            }
            .values
            .filter { it.size > 1 }
            .toList()

        var score = 100
        score -= (emptyPasswords.size * 12).coerceAtMost(30)
        score -= (weakPasswords.size * 10).coerceAtMost(35)
        score -= (reusedGroups.sumOf { it.size - 1 } * 8).coerceAtMost(30)
        score -= (duplicateCredentials.size * 5).coerceAtMost(15)
        if (lastBackupTimestamp == null && currentEntries.isNotEmpty()) score -= 10
        score = score.coerceIn(0, 100)

        val recommendations = buildList {
            if (emptyPasswords.isNotEmpty()) {
                add(
                    SecurityRecommendation(
                        id = "rec_empty",
                        title = "${emptyPasswords.size} entries have empty passwords",
                        description = "Generate unique, high-entropy passwords for entries missing credentials.",
                        severity = RecommendationSeverity.HIGH,
                    ),
                )
            }
            if (weakPasswords.isNotEmpty()) {
                add(
                    SecurityRecommendation(
                        id = "rec_weak",
                        title = "${weakPasswords.size} weak passwords detected",
                        description = "Replace short or predictable passwords using the SecureRandom generator.",
                        severity = RecommendationSeverity.HIGH,
                    ),
                )
            }
            if (reusedGroups.isNotEmpty()) {
                add(
                    SecurityRecommendation(
                        id = "rec_reused",
                        title = "${reusedGroups.size} password reuse groups found",
                        description = "Using the same password across services increases credential-stuffing impact.",
                        severity = RecommendationSeverity.MEDIUM,
                    ),
                )
            }
            if (lastBackupTimestamp == null) {
                add(
                    SecurityRecommendation(
                        id = "rec_backup",
                        title = "Create an encrypted offline backup",
                        description = "Export a password-protected .vaultx archive for device migration and recovery.",
                        severity = RecommendationSeverity.MEDIUM,
                    ),
                )
            }
            if (!biometricEnabled) {
                add(
                    SecurityRecommendation(
                        id = "rec_bio",
                        title = "Optional biometric unlock available",
                        description = "Enable Android Keystore-backed fingerprint unlock for quicker secure access.",
                        severity = RecommendationSeverity.LOW,
                    ),
                )
            }
        }

        return SecurityAuditReport(
            overallScore = score,
            totalEntries = currentEntries.size,
            passwordBearingCount = passwordEntries.size,
            weakPasswords = weakPasswords,
            reusedPasswordGroups = reusedGroups,
            emptyPasswords = emptyPasswords,
            duplicateCredentials = duplicateCredentials,
            recommendations = recommendations,
            vaultLockStatus = vaultLockStatus,
            lastBackupTimestamp = lastBackupTimestamp,
            encryptionStatus = "Argon2id + AES-256-GCM (Local Offline Vault)",
        )
    }

    private fun verifyVaultTag(dekBytes: ByteArray, header: VaultHeaderEntity) {
        val tagPlain = AesGcmCipher.decryptString(
            payload = header.keyVerificationTag,
            keyBytes = dekBytes,
            expectedAad = "vault_check:${header.vaultId}:${header.keyVersion}",
        )
        if (tagPlain != "VAULTX_VERIFIED_${header.vaultId}") {
            throw CorruptedVaultDataException("Vault header verification marker mismatch.")
        }
    }

    private fun setUnlockedKeyLocked(dekBytes: ByteArray, keyVersion: Int, vaultId: String) {
        activeKey?.zeroize()
        activeKey = ActiveVaultKey(dekBytes, keyVersion)
        _activeVaultId.value = vaultId
    }

    private suspend fun refreshInMemoryStateLocked() {
        val key = activeKey ?: return
        if (!key.isActive()) return
        val dek = key.unsafeBytes()

        val rawEntries = database.vaultEntryDao().getAllActiveEntries()
        val decryptedEntries = rawEntries.map { entity ->
            val json = AesGcmCipher.decryptString(
                payload = entity.encryptedPayload,
                keyBytes = dek,
                expectedAad = "entry:${entity.id}:${entity.keyVersion}",
            )
            val payload = payloadAdapter.fromJson(json)
                ?: throw CorruptedVaultDataException("Corrupted entry JSON for ${entity.id}")
            VaultEntry(
                id = entity.id,
                categoryId = entity.categoryId,
                folderId = entity.folderId,
                isFavorite = entity.isFavorite,
                createdAt = entity.createdAt,
                updatedAt = entity.updatedAt,
                lastAccessedAt = entity.lastAccessedAt,
                keyVersion = entity.keyVersion,
                syncVersion = entity.syncVersion,
                payload = payload,
            )
        }

        val rawFolders = database.folderDao().getAllFolders()
        val decryptedFolders = rawFolders.map { f ->
            val name = AesGcmCipher.decryptString(
                payload = f.encryptedName,
                keyBytes = dek,
                expectedAad = "folder:${f.id}:${f.keyVersion}",
            )
            VaultFolder(f.id, name, f.createdAt, f.updatedAt)
        }

        val categories = database.customCategoryDao().getAllCategories()

        _entries.value = decryptedEntries
        _folders.value = decryptedFolders
        _customCategories.value = categories
    }
}
