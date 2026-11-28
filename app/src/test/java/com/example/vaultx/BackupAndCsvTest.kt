package com.example.vaultx

import com.example.vaultx.crypto.BackupIntegrityException
import com.example.vaultx.crypto.KdfParams
import com.example.vaultx.data.backup.CsvImportExportManager
import com.example.vaultx.data.backup.VaultBackupManager
import com.example.vaultx.domain.model.BuiltInCategory
import com.example.vaultx.domain.model.DecryptedEntryPayload
import com.example.vaultx.domain.model.VaultCategoryItem
import com.example.vaultx.domain.model.VaultEntry
import com.example.vaultx.domain.model.VaultFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupAndCsvTest {

    private val backupManager = VaultBackupManager()

    private fun sampleEntry(id: String = "e1"): VaultEntry = VaultEntry(
        id = id,
        categoryId = BuiltInCategory.LOGINS.id,
        folderId = "f1",
        isFavorite = true,
        createdAt = 1000L,
        updatedAt = 2000L,
        lastAccessedAt = 3000L,
        keyVersion = 1,
        syncVersion = 1L,
        payload = DecryptedEntryPayload(
            title = "GitHub",
            websiteUrl = "https://github.com",
            username = "dev@example.com",
            password = "Strong#Password!99",
            tags = listOf("work", "git"),
        ),
    )

    @Test
    fun `encrypted backup export and decrypt roundtrip succeeds`() {
        val entries = listOf(sampleEntry())
        val folders = listOf(VaultFolder("f1", "Engineering", 1000L, 1000L))
        val cats = listOf(VaultCategoryItem("custom_1", "DevOps", isCustom = true))

        val json = backupManager.exportEncryptedBackup(
            backupPassword = "Backup-Pass-2026!".toCharArray(),
            vaultId = "vault-123",
            entries = entries,
            folders = folders,
            customCategories = cats,
            kdfParams = KdfParams.STANDARD,
        )

        val snapshot = backupManager.decryptBackup(json, "Backup-Pass-2026!".toCharArray())
        assertEquals("vault-123", snapshot.vaultId)
        assertEquals(1, snapshot.entries.size)
        assertEquals("GitHub", snapshot.entries[0].payload.title)
        assertEquals("Strong#Password!99", snapshot.entries[0].payload.password)
        assertEquals(1, snapshot.folders.size)
        assertEquals(1, snapshot.customCategories.size)
    }

    @Test
    fun `wrong backup password or modified backup throws BackupIntegrityException`() {
        val json = backupManager.exportEncryptedBackup(
            backupPassword = "CorrectBackupPassword".toCharArray(),
            vaultId = "vault-123",
            entries = listOf(sampleEntry()),
            folders = emptyList(),
            customCategories = emptyList(),
        )

        var wrongPwFailed = false
        try {
            backupManager.decryptBackup(json, "WrongBackupPassword".toCharArray())
        } catch (_: BackupIntegrityException) {
            wrongPwFailed = true
        }
        assertTrue(wrongPwFailed)

        // Tamper checksum in JSON
        val tampered = json.replace("\"payloadSha256Hex\":\"", "\"payloadSha256Hex\":\"0000")
        var tamperedFailed = false
        try {
            backupManager.decryptBackup(tampered, "CorrectBackupPassword".toCharArray())
        } catch (_: BackupIntegrityException) {
            tamperedFailed = true
        }
        assertTrue(tamperedFailed)
    }

    @Test
    fun `csv import detects duplicates and preserves quoted values`() {
        val existing = listOf(sampleEntry())
        val csv = """
            name,url,username,password,notes
            "GitHub","https://github.com","dev@example.com","Strong#Password!99","Main, account"
            "GitLab","https://gitlab.com","alice","UniquePass#44","Self hosted"
        """.trimIndent()

        val preview = CsvImportExportManager.parseCsvForImport(csv, existing)
        assertEquals(2, preview.candidates.size)
        assertEquals(1, preview.duplicateCount)
        assertTrue(preview.candidates[0].isDuplicate)
        assertEquals("Main, account", preview.candidates[0].entry.payload.notes)
        assertEquals("GitLab", preview.candidates[1].entry.payload.title)

        val exportedCsv = CsvImportExportManager.exportToPlaintextCsv(existing)
        assertTrue(exportedCsv.contains("GitHub"))
        assertTrue(exportedCsv.contains("Strong#Password!99"))
    }
}
