package com.example.vaultx.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "vault_header")
data class VaultHeaderEntity(
    @PrimaryKey val id: Int = 1,
    val vaultId: String,
    val kdfSaltBase64: String,
    val kdfMemoryKiB: Int,
    val kdfIterations: Int,
    val kdfParallelism: Int,
    val encryptedDekByPassword: String,
    val recoverySaltBase64: String? = null,
    val encryptedDekByRecovery: String? = null,
    val encryptedDekByBiometric: String? = null,
    val biometricIvBase64: String? = null,
    val keyVersion: Int = 1,
    val keyVerificationTag: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "vault_entries")
data class VaultEntryEntity(
    @PrimaryKey val id: String,
    val categoryId: String,
    val folderId: String?,
    val isFavorite: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val lastAccessedAt: Long,
    val keyVersion: Int,
    val syncVersion: Long,
    val isDeleted: Boolean = false,
    val encryptedPayload: String,
)

@Entity(tableName = "vault_folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val encryptedName: String,
    val keyVersion: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "custom_categories")
data class CustomCategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
)

@Entity(tableName = "sync_metadata")
data class SyncMetadataEntity(
    @PrimaryKey val id: Int = 1,
    val deviceId: String,
    val lastSyncAt: Long? = null,
    val lastServerVersion: Long = 0L,
    val lastError: String? = null,
    val lastResultMessage: String? = null,
)
