package com.example.vaultx.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        VaultHeaderEntity::class,
        VaultEntryEntity::class,
        FolderEntity::class,
        CustomCategoryEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun vaultHeaderDao(): VaultHeaderDao
    abstract fun vaultEntryDao(): VaultEntryDao
    abstract fun folderDao(): FolderDao
    abstract fun customCategoryDao(): CustomCategoryDao

    suspend fun deleteFolderSafely(folderId: String) {
        withTransaction {
            vaultEntryDao().detachEntriesFromFolder(folderId)
            folderDao().deleteFolderById(folderId)
        }
    }

    suspend fun deleteCustomCategorySafely(categoryId: String, fallbackCategoryId: String) {
        withTransaction {
            vaultEntryDao().reassignEntriesCategory(categoryId, fallbackCategoryId)
            customCategoryDao().deleteCategoryById(categoryId)
        }
    }

    suspend fun replaceVaultContentsAtomically(
        entries: List<VaultEntryEntity>,
        folders: List<FolderEntity>,
        categories: List<CustomCategoryEntity>,
    ) {
        withTransaction {
            vaultEntryDao().deleteAllEntries()
            folderDao().deleteAllFolders()
            customCategoryDao().deleteAllCategories()
            vaultEntryDao().upsertEntries(entries)
            folderDao().upsertFolders(folders)
            customCategoryDao().upsertCategories(categories)
        }
    }

    suspend fun rotateVaultKeyAtomically(
        updatedHeader: VaultHeaderEntity,
        reencryptedEntries: List<VaultEntryEntity>,
        reencryptedFolders: List<FolderEntity>,
    ) {
        withTransaction {
            vaultHeaderDao().upsertHeader(updatedHeader)
            vaultEntryDao().upsertEntries(reencryptedEntries)
            folderDao().upsertFolders(reencryptedFolders)
        }
    }

    companion object {
        private const val DB_NAME = "vaultx_encrypted.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS sync_metadata")
            }
        }

        @Volatile
        private var instance: VaultDatabase? = null

        fun getInstance(context: Context): VaultDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    VaultDatabase::class.java,
                    DB_NAME,
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
