package com.example.vaultx.domain.model

import com.squareup.moshi.JsonClass

enum class BuiltInCategory(
    val id: String,
    val displayName: String,
    val shortLabel: String,
) {
    LOGINS("cat_logins", "Logins", "Logins"),
    EMAIL_ACCOUNTS("cat_email", "Email Accounts", "Emails"),
    API_KEYS("cat_api_keys", "API Keys", "API Keys"),
    TWO_FACTOR_SECRETS("cat_totp", "Two-Factor Secrets", "2FA Secrets"),
    BACKUP_CODES("cat_backup_codes", "Backup Codes", "Backup Codes"),
    SECURE_NOTES("cat_notes", "Secure Notes", "Notes"),
    WIFI_CREDENTIALS("cat_wifi", "Wi-Fi Credentials", "Wi-Fi"),
    SSH_CREDENTIALS("cat_ssh", "SSH Credentials", "SSH Keys"),
    SOFTWARE_LICENSES("cat_licenses", "Software Licenses", "Licenses"),
    PAYMENT_INFO("cat_payment", "Payment Information", "Payment"),
    IDENTITY_INFO("cat_identity", "Identity Information", "Identity"),
    CUSTOM("cat_custom", "Custom Entries", "Custom");

    companion object {
        fun fromId(id: String): BuiltInCategory? = entries.firstOrNull { it.id == id }
    }
}

data class VaultCategoryItem(
    val id: String,
    val name: String,
    val isCustom: Boolean,
    val entryCount: Int = 0,
)

@JsonClass(generateAdapter = true)
data class CustomField(
    val id: String,
    val label: String,
    val value: String,
    val isSecret: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class DecryptedEntryPayload(
    val title: String = "",
    val websiteName: String = "",
    val websiteUrl: String = "",
    val username: String = "",
    val email: String = "",
    val password: String = "",
    val notes: String = "",
    val tags: List<String> = emptyList(),
    val customFields: List<CustomField> = emptyList(),
    // API Keys
    val apiProvider: String = "",
    val keyName: String = "",
    val secretKey: String = "",
    val apiEndpoint: String = "",
    val projectId: String = "",
    val environment: String = "",
    // TOTP Secret & Recovery Codes (storage only — no code generation)
    val totpSecret: String = "",
    val totpIssuer: String = "",
    val totpAccountName: String = "",
    val totpAlgorithm: String = "SHA1",
    val totpDigits: Int = 6,
    val totpPeriod: Int = 30,
    val backupCodes: List<String> = emptyList(),
    val recoveryCodes: List<String> = emptyList(),
    // Secure Note
    val noteContent: String = "",
    val isRichMarkdown: Boolean = false,
    // Wi-Fi
    val wifiSsid: String = "",
    val wifiPassword: String = "",
    val wifiSecurityType: String = "WPA3",
    // SSH
    val sshHost: String = "",
    val sshUsername: String = "",
    val sshPublicKey: String = "",
    val sshPrivateKey: String = "",
    val sshPassphrase: String = "",
    // Software License
    val softwareName: String = "",
    val licenseKey: String = "",
    val licensedTo: String = "",
    val expirationDate: String = "",
    // Payment
    val cardholderName: String = "",
    val cardNumber: String = "",
    val expiryDate: String = "",
    val cvv: String = "",
    val billingZip: String = "",
    // Identity
    val fullName: String = "",
    val idType: String = "",
    val idNumber: String = "",
    val phone: String = "",
    val address: String = "",
)

data class VaultEntry(
    val id: String,
    val categoryId: String,
    val folderId: String?,
    val isFavorite: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val lastAccessedAt: Long,
    val keyVersion: Int,
    val syncVersion: Long,
    val payload: DecryptedEntryPayload,
) {
    fun primarySecret(): String {
        return when (categoryId) {
            BuiltInCategory.API_KEYS.id -> payload.secretKey
            BuiltInCategory.WIFI_CREDENTIALS.id -> payload.wifiPassword
            BuiltInCategory.SSH_CREDENTIALS.id -> payload.sshPrivateKey.ifBlank { payload.sshPassphrase }
            BuiltInCategory.TWO_FACTOR_SECRETS.id -> payload.totpSecret
            BuiltInCategory.BACKUP_CODES.id -> payload.backupCodes.joinToString("\n")
            BuiltInCategory.SOFTWARE_LICENSES.id -> payload.licenseKey
            BuiltInCategory.PAYMENT_INFO.id -> payload.cardNumber
            else -> payload.password
        }
    }

    fun primarySubtitle(): String {
        return when (categoryId) {
            BuiltInCategory.LOGINS.id,
            BuiltInCategory.EMAIL_ACCOUNTS.id -> payload.username.ifBlank { payload.email }.ifBlank { payload.websiteUrl }
            BuiltInCategory.API_KEYS.id -> payload.apiProvider.ifBlank { payload.environment }.ifBlank { payload.keyName }
            BuiltInCategory.TWO_FACTOR_SECRETS.id -> payload.totpIssuer.ifBlank { payload.totpAccountName }
            BuiltInCategory.BACKUP_CODES.id -> "${payload.backupCodes.size + payload.recoveryCodes.size} stored codes"
            BuiltInCategory.SECURE_NOTES.id -> payload.noteContent.lineSequence().firstOrNull()?.take(48).orEmpty()
            BuiltInCategory.WIFI_CREDENTIALS.id -> "${payload.wifiSsid} (${payload.wifiSecurityType})"
            BuiltInCategory.SSH_CREDENTIALS.id -> payload.sshHost.ifBlank { payload.sshUsername }
            BuiltInCategory.SOFTWARE_LICENSES.id -> payload.softwareName.ifBlank { payload.licensedTo }
            BuiltInCategory.PAYMENT_INFO.id -> payload.cardholderName
            BuiltInCategory.IDENTITY_INFO.id -> payload.fullName.ifBlank { payload.idType }
            else -> payload.username.ifBlank { payload.websiteName }.ifBlank { payload.notes.take(40) }
        }.ifBlank { "Encrypted item" }
    }
}

data class VaultFolder(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
)

enum class VaultSortOrder(val label: String) {
    UPDATED_DESC("Recently Modified"),
    CREATED_DESC("Recently Added"),
    ACCESSED_DESC("Recently Accessed"),
    TITLE_ASC("Title (A-Z)"),
    FAVORITES_FIRST("Favorites First"),
}

data class SecurityRecommendation(
    val id: String,
    val title: String,
    val description: String,
    val severity: RecommendationSeverity,
)

enum class RecommendationSeverity {
    HIGH, MEDIUM, LOW
}

data class SecurityAuditReport(
    val overallScore: Int,
    val totalEntries: Int,
    val passwordBearingCount: Int,
    val weakPasswords: List<VaultEntry>,
    val reusedPasswordGroups: List<List<VaultEntry>>,
    val emptyPasswords: List<VaultEntry>,
    val duplicateCredentials: List<List<VaultEntry>>,
    val recommendations: List<SecurityRecommendation>,
    val vaultLockStatus: String,
    val lastBackupTimestamp: Long?,
    val encryptionStatus: String,
)

data class RestoreSummary(
    val addedCount: Int,
    val updatedCount: Int,
    val skippedCount: Int,
    val foldersRestored: Int,
    val categoriesRestored: Int,
    val modeName: String,
)

data class SyncStatusInfo(
    val isSyncing: Boolean = false,
    val syncEnabled: Boolean = false,
    val endpointUrl: String = "",
    val deviceId: String = "",
    val lastSyncTimestamp: Long? = null,
    val lastServerVersion: Long = 0L,
    val lastError: String? = null,
    val lastResultMessage: String? = null,
)
