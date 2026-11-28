package com.example.vaultx.ui.viewmodel

import com.example.vaultx.crypto.KdfParams
import com.example.vaultx.crypto.PasswordGenOptions
import com.example.vaultx.crypto.PasswordGenerator
import com.example.vaultx.crypto.PasswordStrengthResult
import com.example.vaultx.data.backup.CsvImportPreview
import com.example.vaultx.data.backup.VaultBackupEnvelope
import com.example.vaultx.data.backup.VaultSnapshotPayload
import com.example.vaultx.data.local.VaultSettings
import com.example.vaultx.domain.model.RestoreSummary
import com.example.vaultx.domain.model.SecurityAuditReport
import com.example.vaultx.domain.model.SyncStatusInfo
import com.example.vaultx.domain.model.VaultCategoryItem
import com.example.vaultx.domain.model.VaultEntry
import com.example.vaultx.domain.model.VaultFolder
import com.example.vaultx.domain.model.VaultSortOrder
import com.example.vaultx.security.ClipboardStatus
import com.example.vaultx.security.VaultLockState

data class PendingBackupPreview(
    val envelope: VaultBackupEnvelope,
    val rawJson: String,
    val decryptedSnapshot: VaultSnapshotPayload? = null,
)

data class OnboardingDraft(
    val kdfParams: KdfParams = KdfParams.STANDARD,
    val generatedRecoveryKey: String = "",
    val vaultCreated: Boolean = false,
)

data class AuthUiState(
    val isUnlocking: Boolean = false,
    val errorMessage: String? = null,
    val failedAttempts: Int = 0,
    val lockoutRemainingSeconds: Int = 0,
    val biometricAvailable: Boolean = false,
    val biometricConfigured: Boolean = false,
)

data class VaultSearchFilter(
    val query: String = "",
    val categoryId: String? = null,
    val folderId: String? = null,
    val tag: String? = null,
    val favoritesOnly: Boolean = false,
    val sortOrder: VaultSortOrder = VaultSortOrder.UPDATED_DESC,
)

data class VaultDashboardSummary(
    val totalItems: Int = 0,
    val passwordCount: Int = 0,
    val secureNoteCount: Int = 0,
    val apiKeyCount: Int = 0,
    val recoveryCodeCount: Int = 0,
    val recentlyAdded: List<VaultEntry> = emptyList(),
    val recentlyAccessed: List<VaultEntry> = emptyList(),
    val favorites: List<VaultEntry> = emptyList(),
)

data class VaultUiState(
    val lockState: VaultLockState = VaultLockState.UNINITIALIZED,
    val hasVault: Boolean = false,
    val isCheckingInitialVault: Boolean = true,
    val activeVaultId: String = "",
    val settings: VaultSettings = VaultSettings(),
    val clipboardStatus: ClipboardStatus = ClipboardStatus(),
    val onboarding: OnboardingDraft = OnboardingDraft(),
    val auth: AuthUiState = AuthUiState(),
    val entries: List<VaultEntry> = emptyList(),
    val filteredEntries: List<VaultEntry> = emptyList(),
    val folders: List<VaultFolder> = emptyList(),
    val categories: List<VaultCategoryItem> = emptyList(),
    val allTags: List<String> = emptyList(),
    val filter: VaultSearchFilter = VaultSearchFilter(),
    val dashboard: VaultDashboardSummary = VaultDashboardSummary(),
    val securityReport: SecurityAuditReport? = null,
    val generatorOptions: PasswordGenOptions = PasswordGenOptions(),
    val generatedPassword: String = PasswordGenerator.generate(PasswordGenOptions()),
    val generatedStrength: PasswordStrengthResult = PasswordGenerator.analyzeStrength(""),
    val pendingBackupPreview: PendingBackupPreview? = null,
    val restoreSummary: RestoreSummary? = null,
    val csvImportPreview: CsvImportPreview? = null,
    val syncStatus: SyncStatusInfo = SyncStatusInfo(),
    val isBusy: Boolean = false,
    val userMessage: String? = null,
    val errorMessage: String? = null,
)
