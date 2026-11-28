package com.example.vaultx.data.backup

import com.example.vaultx.crypto.AesGcmCipher
import com.example.vaultx.crypto.Argon2Kdf
import com.example.vaultx.crypto.BackupIntegrityException
import com.example.vaultx.crypto.KdfParams
import com.example.vaultx.domain.model.VaultCategoryItem
import com.example.vaultx.domain.model.VaultEntry
import com.example.vaultx.domain.model.VaultFolder
import com.squareup.moshi.Moshi
import java.nio.charset.StandardCharsets
import java.util.Arrays

class VaultBackupManager(
    private val moshi: Moshi = Moshi.Builder().build(),
) {
    private val snapshotAdapter = moshi.adapter(VaultSnapshotPayload::class.java)
    private val envelopeAdapter = moshi.adapter(VaultBackupEnvelope::class.java)

    fun exportEncryptedBackup(
        backupPassword: CharArray,
        vaultId: String,
        entries: List<VaultEntry>,
        folders: List<VaultFolder>,
        customCategories: List<VaultCategoryItem>,
        kdfParams: KdfParams = KdfParams.STANDARD,
    ): String {
        require(backupPassword.isNotEmpty()) { "Backup password cannot be empty." }
        val now = System.currentTimeMillis()
        val snapshot = VaultSnapshotPayload(
            snapshotVersion = 1,
            vaultId = vaultId,
            exportedAt = now,
            entries = entries.map {
                VaultBackupEntryDto(
                    id = it.id,
                    categoryId = it.categoryId,
                    folderId = it.folderId,
                    isFavorite = it.isFavorite,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt,
                    lastAccessedAt = it.lastAccessedAt,
                    syncVersion = it.syncVersion,
                    payload = it.payload,
                )
            },
            folders = folders.map {
                VaultBackupFolderDto(
                    id = it.id,
                    name = it.name,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt,
                )
            },
            customCategories = customCategories.filter { it.isCustom }.map {
                VaultBackupCategoryDto(
                    id = it.id,
                    name = it.name,
                    createdAt = now,
                )
            },
        )

        val snapshotJson = snapshotAdapter.toJson(snapshot)
        val snapshotBytes = snapshotJson.toByteArray(StandardCharsets.UTF_8)
        val sha256Hex = AesGcmCipher.sha256Hex(snapshotBytes)
        val salt = Argon2Kdf.generateSalt(16)
        val backupKey = Argon2Kdf.deriveKey(backupPassword, salt, kdfParams)

        return try {
            val aad = "${VaultBackupEnvelope.MAGIC_HEADER}:$vaultId:$now"
            val encryptedSnapshot = AesGcmCipher.encryptBytes(
                plaintext = snapshotBytes,
                keyBytes = backupKey,
                keyVersion = VaultBackupEnvelope.CURRENT_FORMAT_VERSION,
                aad = aad,
            )
            val envelope = VaultBackupEnvelope(
                magic = VaultBackupEnvelope.MAGIC_HEADER,
                formatVersion = VaultBackupEnvelope.CURRENT_FORMAT_VERSION,
                vaultId = vaultId,
                exportedAt = now,
                kdfMemoryKiB = kdfParams.memoryKiB,
                kdfIterations = kdfParams.iterations,
                kdfParallelism = kdfParams.parallelism,
                backupSaltBase64 = AesGcmCipher.encodeBase64(salt),
                payloadSha256Hex = sha256Hex,
                encryptedSnapshot = encryptedSnapshot,
            )
            envelopeAdapter.toJson(envelope)
        } finally {
            Arrays.fill(backupKey, 0.toByte())
        }
    }

    fun inspectEnvelope(rawJson: String): VaultBackupEnvelope {
        val envelope = try {
            envelopeAdapter.fromJson(rawJson)
        } catch (e: Exception) {
            throw BackupIntegrityException("Backup file is not valid VAULTX JSON.", e)
        } ?: throw BackupIntegrityException("Backup file is empty.")

        if (envelope.magic != VaultBackupEnvelope.MAGIC_HEADER) {
            throw BackupIntegrityException("Unsupported backup magic header: ${envelope.magic}")
        }
        if (envelope.formatVersion != VaultBackupEnvelope.CURRENT_FORMAT_VERSION) {
            throw BackupIntegrityException(
                "Incompatible backup version ${envelope.formatVersion}. Supported: ${VaultBackupEnvelope.CURRENT_FORMAT_VERSION}.",
            )
        }
        return envelope
    }

    fun decryptBackup(
        rawJson: String,
        backupPassword: CharArray,
    ): VaultSnapshotPayload {
        if (backupPassword.isEmpty()) {
            throw BackupIntegrityException("Backup password is required.")
        }
        val envelope = inspectEnvelope(rawJson)
        val salt = try {
            AesGcmCipher.decodeBase64(envelope.backupSaltBase64)
        } catch (e: Exception) {
            throw BackupIntegrityException("Corrupted backup salt.", e)
        }

        val kdfParams = KdfParams(
            memoryKiB = envelope.kdfMemoryKiB,
            iterations = envelope.kdfIterations,
            parallelism = envelope.kdfParallelism,
            hashLengthBytes = KdfParams.KEY_LENGTH_BYTES,
        )
        val backupKey = Argon2Kdf.deriveKey(backupPassword, salt, kdfParams)

        return try {
            val aad = "${VaultBackupEnvelope.MAGIC_HEADER}:${envelope.vaultId}:${envelope.exportedAt}"
            val (_, decryptedBytes) = try {
                AesGcmCipher.decryptBytes(
                    payload = envelope.encryptedSnapshot,
                    keyBytes = backupKey,
                    expectedAad = aad,
                )
            } catch (e: Exception) {
                throw BackupIntegrityException("Incorrect backup password or modified encrypted backup.", e)
            }

            val actualHash = AesGcmCipher.sha256Hex(decryptedBytes)
            if (!actualHash.equals(envelope.payloadSha256Hex, ignoreCase = true)) {
                throw BackupIntegrityException("Backup integrity SHA-256 verification failed.")
            }

            val json = String(decryptedBytes, StandardCharsets.UTF_8)
            snapshotAdapter.fromJson(json)
                ?: throw BackupIntegrityException("Corrupted backup snapshot structure.")
        } finally {
            Arrays.fill(backupKey, 0.toByte())
        }
    }
}
