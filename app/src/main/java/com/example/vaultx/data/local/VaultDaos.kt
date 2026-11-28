package com.example.vaultx.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultHeaderDao {
    @Query("SELECT * FROM vault_header WHERE id = 1")
    fun observeHeader(): Flow<VaultHeaderEntity?>

    @Query("SELECT * FROM vault_header WHERE id = 1")
    suspend fun getHeader(): VaultHeaderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHeader(header: VaultHeaderEntity)

    @Query("DELETE FROM vault_header")
    suspend fun deleteHeader()
}

@Dao
interface VaultEntryDao {
    @Query("SELECT * FROM vault_entries WHERE isDeleted = 0 ORDER BY updatedAt DESC")
    fun observeActiveEntries(): Flow<List<VaultEntryEntity>>

    @Query("SELECT * FROM vault_entries WHERE isDeleted = 0")
    suspend fun getAllActiveEntries(): List<VaultEntryEntity>

    @Query("SELECT * FROM vault_entries")
    suspend fun getAllEntriesIncludingDeleted(): List<VaultEntryEntity>

    @Query("SELECT * FROM vault_entries WHERE id = :id")
    suspend fun getEntryById(id: String): VaultEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntry(entry: VaultEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntries(entries: List<VaultEntryEntity>)

    @Query("DELETE FROM vault_entries WHERE id = :id")
    suspend fun hardDeleteEntry(id: String)

    @Query("DELETE FROM vault_entries")
    suspend fun deleteAllEntries()

    @Query("UPDATE vault_entries SET folderId = NULL WHERE folderId = :folderId")
    suspend fun detachEntriesFromFolder(folderId: String)

    @Query("UPDATE vault_entries SET lastAccessedAt = :timestamp WHERE id = :id")
    suspend fun touchLastAccessed(id: String, timestamp: Long)
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM vault_folders ORDER BY createdAt ASC")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM vault_folders ORDER BY createdAt ASC")
    suspend fun getAllFolders(): List<FolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: FolderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolders(folders: List<FolderEntity>)

    @Query("DELETE FROM vault_folders WHERE id = :id")
    suspend fun deleteFolderById(id: String)

    @Query("DELETE FROM vault_folders")
    suspend fun deleteAllFolders()
}

@Dao
interface CustomCategoryDao {
    @Query("SELECT * FROM custom_categories ORDER BY createdAt ASC")
    fun observeCategories(): Flow<List<CustomCategoryEntity>>

    @Query("SELECT * FROM custom_categories ORDER BY createdAt ASC")
    suspend fun getAllCategories(): List<CustomCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: CustomCategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<CustomCategoryEntity>)

    @Query("DELETE FROM custom_categories WHERE id = :id")
    suspend fun deleteCategoryById(id: String)

    @Query("DELETE FROM custom_categories")
    suspend fun deleteAllCategories()
}

@Dao
interface SyncMetadataDao {
    @Query("SELECT * FROM sync_metadata WHERE id = 1")
    fun observeSyncMetadata(): Flow<SyncMetadataEntity?>

    @Query("SELECT * FROM sync_metadata WHERE id = 1")
    suspend fun getSyncMetadata(): SyncMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncMetadata(metadata: SyncMetadataEntity)
}

interface VaultTransactionRunner {
    @Transaction
    suspend fun deleteFolderPreservingEntries(
        folderId: String,
        entryDao: VaultEntryDao,
        folderDao: FolderDao,
    ) {
        entryDao.detachEntriesFromFolder(folderId)
        folderDao.deleteFolderById(folderId)
    }
}
