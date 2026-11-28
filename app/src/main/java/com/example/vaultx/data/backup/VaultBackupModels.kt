package com.example.vaultx.data.backup

import com.example.vaultx.domain.model.CustomField
import com.example.vaultx.domain.model.DecryptedEntryPayload
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class VaultBackupEntryDto(
    val id: String,
    val categoryId: String,
    val folderId: String?,
    val isFavorite: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val lastAccessedAt: Long,
    val syncVersion: Long,
    val payload: DecryptedEntryPayload,
)

@JsonClass(generateAdapter = true)
data class VaultBackupFolderDto(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@JsonClass(generateAdapter = true)
data class VaultBackupCategoryDto(
    val id: String,
    val name: String,
    val createdAt: Long,
)

@JsonClass(generateAdapter = true)
data class VaultSnapshotPayload(
    val snapshotVersion: Int = 1,
    val vaultId: String,
    val exportedAt: Long,
    val entries: List<VaultBackupEntryDto>,
    val folders: List<VaultBackupFolderDto>,
    val customCategories: List<VaultBackupCategoryDto>,
)

@JsonClass(generateAdapter = true)
data class VaultBackupEnvelope(
    val magic: String = MAGIC_HEADER,
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val vaultId: String,
    val exportedAt: Long,
    val kdfMemoryKiB: Int,
    val kdfIterations: Int,
    val kdfParallelism: Int,
    val backupSaltBase64: String,
    val payloadSha256Hex: String,
    val encryptedSnapshot: String,
) {
    companion object {
        const val MAGIC_HEADER = "VAULTX_BACKUP_V1"
        const val CURRENT_FORMAT_VERSION = 1
    }
}

@JsonClass(generateAdapter = true)
data class SyncEnvelope(
    val envelopeVersion: Int = 1,
    val vaultId: String,
    val deviceId: String,
    val syncVersion: Long,
    val updatedAt: Long,
    val encryptedSnapshot: String,
    val payloadSha256Hex: String,
)

enum class RestoreMode {
    MERGE,
    REPLACE,
}
