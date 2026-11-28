package com.example.vaultx.data.backup

import com.example.vaultx.domain.model.BuiltInCategory
import com.example.vaultx.domain.model.DecryptedEntryPayload
import com.example.vaultx.domain.model.VaultEntry
import java.util.UUID

data class CsvImportCandidate(
    val entry: VaultEntry,
    val isDuplicate: Boolean,
)

data class CsvImportPreview(
    val totalParsedRows: Int,
    val candidates: List<CsvImportCandidate>,
    val duplicateCount: Int,
    val skippedMalformedRows: Int,
)

object CsvImportExportManager {

    fun parseCsvForImport(
        csvContent: String,
        existingEntries: List<VaultEntry>,
    ): CsvImportPreview {
        val rows = parseRfc4180Csv(csvContent)
        if (rows.isEmpty()) {
            return CsvImportPreview(0, emptyList(), 0, 0)
        }

        val headers = rows.first().map { it.trim().lowercase() }
        val titleIdx = findHeader(headers, "name", "title", "account", "service")
        val urlIdx = findHeader(headers, "url", "login_uri", "website", "uri", "origin")
        val userIdx = findHeader(headers, "username", "login_username", "user", "login")
        val emailIdx = findHeader(headers, "email", "mail")
        val passIdx = findHeader(headers, "password", "login_password", "pass", "secret")
        val notesIdx = findHeader(headers, "notes", "extra", "comment", "comments")
        val totpIdx = findHeader(headers, "totp", "login_totp", "otp", "2fa")
        val catIdx = findHeader(headers, "category", "type", "group")

        val existingFingerprints = existingEntries.map { fingerprint(it) }.toSet()
        val seenInFile = mutableSetOf<String>()

        val candidates = mutableListOf<CsvImportCandidate>()
        var malformed = 0
        var duplicateCount = 0
        val now = System.currentTimeMillis()

        for (i in 1 until rows.size) {
            val row = rows[i]
            if (row.all { it.isBlank() }) continue

            val title = row.getOrNull(titleIdx)?.trim().orEmpty()
            val url = row.getOrNull(urlIdx)?.trim().orEmpty()
            val username = row.getOrNull(userIdx)?.trim().orEmpty()
            val email = row.getOrNull(emailIdx)?.trim().orEmpty()
            val password = row.getOrNull(passIdx).orEmpty()
            val notes = row.getOrNull(notesIdx).orEmpty()
            val totp = row.getOrNull(totpIdx)?.trim().orEmpty()
            val rawCat = row.getOrNull(catIdx)?.trim().orEmpty()

            if (title.isBlank() && url.isBlank() && username.isBlank() && password.isBlank() && notes.isBlank()) {
                malformed++
                continue
            }

            val resolvedTitle = title.ifBlank { url.ifBlank { username.ifBlank { "Imported Item" } } }
            val resolvedCategory = mapCategory(rawCat, password, notes, totp)

            val payload = DecryptedEntryPayload(
                title = resolvedTitle,
                websiteName = resolvedTitle,
                websiteUrl = url,
                username = username,
                email = email,
                password = password,
                notes = notes,
                noteContent = if (resolvedCategory == BuiltInCategory.SECURE_NOTES.id) notes else "",
                totpSecret = totp,
            )

            val entry = VaultEntry(
                id = UUID.randomUUID().toString(),
                categoryId = resolvedCategory,
                folderId = null,
                isFavorite = false,
                createdAt = now,
                updatedAt = now,
                lastAccessedAt = now,
                keyVersion = 1,
                syncVersion = 1L,
                payload = payload,
            )

            val fp = fingerprint(entry)
            val isDup = fp in existingFingerprints || fp in seenInFile
            seenInFile.add(fp)
            if (isDup) duplicateCount++

            candidates.add(CsvImportCandidate(entry = entry, isDuplicate = isDup))
        }

        return CsvImportPreview(
            totalParsedRows = (rows.size - 1).coerceAtLeast(0),
            candidates = candidates,
            duplicateCount = duplicateCount,
            skippedMalformedRows = malformed,
        )
    }

    fun exportToPlaintextCsv(entries: List<VaultEntry>): String {
        val sb = StringBuilder()
        sb.appendLine("title,category,url,username,email,password,totp_secret,notes")
        for (entry in entries) {
            val p = entry.payload
            val catName = BuiltInCategory.fromId(entry.categoryId)?.displayName ?: entry.categoryId
            val secret = entry.primarySecret()
            val noteBody = p.noteContent.ifBlank { p.notes }
            val row = listOf(
                p.title,
                catName,
                p.websiteUrl,
                p.username,
                p.email,
                secret,
                p.totpSecret,
                noteBody,
            ).joinToString(",") { escapeCsv(it) }
            sb.appendLine(row)
        }
        return sb.toString()
    }

    private fun fingerprint(entry: VaultEntry): String {
        val p = entry.payload
        return listOf(
            p.title.trim().lowercase(),
            p.websiteUrl.trim().lowercase(),
            p.username.trim().lowercase(),
            entry.primarySecret(),
        ).joinToString("|")
    }

    private fun mapCategory(rawCat: String, password: String, notes: String, totp: String): String {
        val lower = rawCat.lowercase()
        return when {
            lower.contains("note") -> BuiltInCategory.SECURE_NOTES.id
            lower.contains("api") -> BuiltInCategory.API_KEYS.id
            lower.contains("wifi") -> BuiltInCategory.WIFI_CREDENTIALS.id
            lower.contains("ssh") -> BuiltInCategory.SSH_CREDENTIALS.id
            lower.contains("email") -> BuiltInCategory.EMAIL_ACCOUNTS.id
            lower.contains("totp") || lower.contains("2fa") -> BuiltInCategory.TWO_FACTOR_SECRETS.id
            lower.contains("backup") || lower.contains("recovery") -> BuiltInCategory.BACKUP_CODES.id
            lower.contains("license") -> BuiltInCategory.SOFTWARE_LICENSES.id
            lower.contains("card") || lower.contains("payment") -> BuiltInCategory.PAYMENT_INFO.id
            lower.contains("identity") -> BuiltInCategory.IDENTITY_INFO.id
            password.isBlank() && totp.isNotBlank() -> BuiltInCategory.TWO_FACTOR_SECRETS.id
            password.isBlank() && notes.isNotBlank() -> BuiltInCategory.SECURE_NOTES.id
            else -> BuiltInCategory.LOGINS.id
        }
    }

    private fun findHeader(headers: List<String>, vararg aliases: String): Int {
        for (alias in aliases) {
            val idx = headers.indexOf(alias)
            if (idx >= 0) return idx
        }
        return -1
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        val escaped = value.replace("\"", "\"\"")
        return if (needsQuotes) "\"$escaped\"" else escaped
    }

    internal fun parseRfc4180Csv(input: String): List<List<String>> {
        val rows = mutableListOf<MutableList<String>>()
        var currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < input.length && input[i + 1] == '"') {
                        currentField.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    currentField.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                    }
                    '\r' -> {
                        if (i + 1 < input.length && input[i + 1] == '\n') i++
                        currentRow.add(currentField.toString())
                        currentField.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    '\n' -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> currentField.append(c)
                }
            }
            i++
        }
        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            rows.add(currentRow)
        }
        return rows
    }
}
