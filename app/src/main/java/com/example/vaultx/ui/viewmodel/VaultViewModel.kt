package com.example.vaultx.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ui.theme.AppThemeMode
import com.example.vaultx.VaultXApplication
import com.example.vaultx.crypto.KdfParams
import com.example.vaultx.crypto.PasswordGenOptions
import com.example.vaultx.crypto.PasswordGenerator
import com.example.vaultx.crypto.RecoveryKitManager
import com.example.vaultx.data.backup.CsvImportExportManager
import com.example.vaultx.data.backup.RestoreMode
import com.example.vaultx.domain.model.BuiltInCategory
import com.example.vaultx.domain.model.VaultCategoryItem
import com.example.vaultx.domain.model.VaultEntry
import com.example.vaultx.domain.model.VaultSortOrder
import com.example.vaultx.security.BiometricPromptHelper
import com.example.vaultx.security.VaultLockState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class VaultViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as VaultXApplication).container
    private val repository = container.vaultRepository
    private val preferences = container.preferences
    private val clipboard = container.clipboardManager
    private val session = container.sessionManager
    private val backupManager = container.backupManager

    private val _uiState = MutableStateFlow(
        VaultUiState(
            generatedStrength = PasswordGenerator.analyzeStrength(
                PasswordGenerator.generate(PasswordGenOptions()),
            ),
        ),
    )
    val uiState: StateFlow<VaultUiState> = _uiState.asStateFlow()

    private var lockoutJob: Job? = null

    init {
        regeneratePassword(PasswordGenOptions())
        observeCoreFlows()
        initializeVaultState()
    }

    private fun initializeVaultState() {
        viewModelScope.launch {
            val exists = repository.hasVault()
            val header = repository.getVaultHeader()
            session.setInitialized(exists)
            val bioHardware = BiometricPromptHelper.canAuthenticate(getApplication())
            _uiState.update {
                it.copy(
                    hasVault = exists,
                    isCheckingInitialVault = false,
                    auth = it.auth.copy(
                        biometricAvailable = bioHardware,
                        biometricConfigured = header?.encryptedDekByBiometric != null,
                    ),
                )
            }
        }
    }

    private fun observeCoreFlows() {
        viewModelScope.launch {
            combine(
                session.lockState,
                preferences.settingsFlow,
                clipboard.status,
            ) { lockState, settings, clipStatus ->
                Triple(lockState, settings, clipStatus)
            }.collect { (lockState, settings, clipStatus) ->
                session.updatePolicy(settings.autoLockTimeoutSeconds, settings.lockOnScreenOff)
                _uiState.update { current ->
                    val lockLabel = when (lockState) {
                        VaultLockState.UNLOCKED -> "Unlocked (In-Memory Session Active)"
                        VaultLockState.LOCKED -> "Locked (Keys Zeroized)"
                        VaultLockState.UNINITIALIZED -> "Uninitialized"
                    }
                    val audit = if (lockState == VaultLockState.UNLOCKED) {
                        repository.analyzeSecurity(
                            vaultLockStatus = lockLabel,
                            lastBackupTimestamp = settings.lastBackupTimestamp,
                            biometricEnabled = settings.biometricEnabled,
                        )
                    } else null

                    current.copy(
                        lockState = lockState,
                        settings = settings,
                        clipboardStatus = clipStatus,
                        securityReport = audit,
                    )
                }
            }
        }

        viewModelScope.launch {
            combine(
                repository.entries,
                repository.folders,
                repository.customCategories,
                repository.activeVaultId,
            ) { entries, folders, customCats, vaultId ->
                Tuple4(entries, folders, customCats, vaultId)
            }.collect { (entries, folders, customCats, vaultId) ->
                _uiState.update { current ->
                    val builtInItems = BuiltInCategory.entries.map { cat ->
                        VaultCategoryItem(
                            id = cat.id,
                            name = cat.displayName,
                            isCustom = false,
                            entryCount = entries.count { it.categoryId == cat.id },
                        )
                    }
                    val customItems = customCats.map { cat ->
                        VaultCategoryItem(
                            id = cat.id,
                            name = cat.name,
                            isCustom = true,
                            entryCount = entries.count { it.categoryId == cat.id },
                        )
                    }
                    val allCats = builtInItems + customItems
                    val allTags = entries.flatMap { it.payload.tags }
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .sorted()

                    val dashboard = buildDashboardSummary(entries)
                    val filtered = applyFilterAndSort(entries, current.filter)
                    val lockLabel = if (current.lockState == VaultLockState.UNLOCKED) {
                        "Unlocked (In-Memory Session Active)"
                    } else {
                        "Locked"
                    }
                    val audit = if (current.lockState == VaultLockState.UNLOCKED) {
                        repository.analyzeSecurity(
                            vaultLockStatus = lockLabel,
                            lastBackupTimestamp = current.settings.lastBackupTimestamp,
                            biometricEnabled = current.settings.biometricEnabled,
                        )
                    } else null

                    current.copy(
                        hasVault = vaultId.isNotBlank() || current.hasVault,
                        activeVaultId = vaultId,
                        entries = entries,
                        filteredEntries = filtered,
                        folders = folders,
                        categories = allCats,
                        allTags = allTags,
                        dashboard = dashboard,
                        securityReport = audit,
                    )
                }
            }
        }
    }

    private fun buildDashboardSummary(entries: List<VaultEntry>): VaultDashboardSummary {
        val passwordsCount = entries.count {
            it.categoryId == BuiltInCategory.LOGINS.id ||
                it.categoryId == BuiltInCategory.EMAIL_ACCOUNTS.id ||
                it.categoryId == BuiltInCategory.WIFI_CREDENTIALS.id
        }
        val notesCount = entries.count { it.categoryId == BuiltInCategory.SECURE_NOTES.id }
        val apiCount = entries.count { it.categoryId == BuiltInCategory.API_KEYS.id }
        val recoveryCount = entries.count {
            it.categoryId == BuiltInCategory.BACKUP_CODES.id ||
                it.categoryId == BuiltInCategory.TWO_FACTOR_SECRETS.id
        }
        return VaultDashboardSummary(
            totalItems = entries.size,
            passwordCount = passwordsCount,
            secureNoteCount = notesCount,
            apiKeyCount = apiCount,
            recoveryCodeCount = recoveryCount,
            recentlyAdded = entries.sortedByDescending { it.createdAt }.take(5),
            recentlyAccessed = entries.sortedByDescending { it.lastAccessedAt }.take(5),
            favorites = entries.filter { it.isFavorite }.sortedByDescending { it.updatedAt },
        )
    }

    private fun applyFilterAndSort(entries: List<VaultEntry>, filter: VaultSearchFilter): List<VaultEntry> {
        val q = filter.query.trim().lowercase()
        val matched = entries.filter { entry ->
            val catMatch = when {
                filter.categoryIds.isNotEmpty() -> entry.categoryId in filter.categoryIds
                filter.categoryId != null -> entry.categoryId == filter.categoryId
                else -> true
            }
            val folderMatch = filter.folderId == null || entry.folderId == filter.folderId
            val favMatch = !filter.favoritesOnly || entry.isFavorite
            val tagMatch = filter.tag == null || entry.payload.tags.any { it.equals(filter.tag, ignoreCase = true) }
            val queryMatch = if (q.isEmpty()) {
                true
            } else {
                val p = entry.payload
                val catName = _uiState.value.categories.firstOrNull { it.id == entry.categoryId }?.name.orEmpty()
                p.title.lowercase().contains(q) ||
                    p.username.lowercase().contains(q) ||
                    p.email.lowercase().contains(q) ||
                    p.websiteName.lowercase().contains(q) ||
                    p.websiteUrl.lowercase().contains(q) ||
                    p.apiProvider.lowercase().contains(q) ||
                    p.totpIssuer.lowercase().contains(q) ||
                    p.wifiSsid.lowercase().contains(q) ||
                    catName.lowercase().contains(q) ||
                    p.tags.any { it.lowercase().contains(q) }
            }
            catMatch && folderMatch && favMatch && tagMatch && queryMatch
        }

        return when (filter.sortOrder) {
            VaultSortOrder.UPDATED_DESC -> matched.sortedByDescending { it.updatedAt }
            VaultSortOrder.CREATED_DESC -> matched.sortedByDescending { it.createdAt }
            VaultSortOrder.ACCESSED_DESC -> matched.sortedByDescending { it.lastAccessedAt }
            VaultSortOrder.TITLE_ASC -> matched.sortedBy { it.payload.title.lowercase() }
            VaultSortOrder.FAVORITES_FIRST -> matched.sortedWith(
                compareByDescending<VaultEntry> { it.isFavorite }.thenByDescending { it.updatedAt },
            )
        }
    }

    fun recordActivity() {
        session.recordUserActivity()
    }

    fun selectOnboardingKdf(params: KdfParams) {
        _uiState.update { it.copy(onboarding = it.onboarding.copy(kdfParams = params)) }
    }

    fun createVaultWithMasterPassword(
        masterPassword: CharArray,
        onCreated: () -> Unit,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            try {
                val recoveryKey = RecoveryKitManager.generateRecoveryKey()
                val kdf = _uiState.value.onboarding.kdfParams
                repository.createNewVault(masterPassword, kdf, recoveryKey)
                session.setInitialized(true)
                session.markUnlocked()
                preferences.setOnboardingCompleted(true)
                val bioAvail = BiometricPromptHelper.canAuthenticate(getApplication())
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        hasVault = true,
                        onboarding = it.onboarding.copy(
                            generatedRecoveryKey = recoveryKey,
                            vaultCreated = true,
                        ),
                        auth = it.auth.copy(
                            biometricAvailable = bioAvail,
                            biometricConfigured = false,
                        ),
                    )
                }
                onCreated()
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = e.message ?: "Failed to create vault.") }
            } finally {
                masterPassword.fill('\u0000')
            }
        }
    }

    fun unlockWithMasterPassword(masterPassword: CharArray) {
        if (_uiState.value.auth.lockoutRemainingSeconds > 0) {
            masterPassword.fill('\u0000')
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(auth = it.auth.copy(isUnlocking = true, errorMessage = null)) }
            try {
                repository.unlockWithMasterPassword(masterPassword)
                session.markUnlocked()
                val header = repository.getVaultHeader()
                _uiState.update {
                    it.copy(
                        auth = it.auth.copy(
                            isUnlocking = false,
                            errorMessage = null,
                            failedAttempts = 0,
                            lockoutRemainingSeconds = 0,
                            biometricConfigured = header?.encryptedDekByBiometric != null,
                        ),
                    )
                }
            } catch (_: Exception) {
                val attempts = _uiState.value.auth.failedAttempts + 1
                val cooldown = when {
                    attempts >= 5 -> 30
                    attempts >= 3 -> 10
                    else -> 0
                }
                _uiState.update {
                    it.copy(
                        auth = it.auth.copy(
                            isUnlocking = false,
                            failedAttempts = attempts,
                            errorMessage = "Incorrect master password. Please verify and try again.",
                            lockoutRemainingSeconds = cooldown,
                        ),
                    )
                }
                if (cooldown > 0) startAuthCooldown(cooldown)
            } finally {
                masterPassword.fill('\u0000')
            }
        }
    }

    fun clearAuthError() {
        _uiState.update { it.copy(auth = it.auth.copy(errorMessage = null)) }
    }

    fun unlockWithRecoveryKey(recoveryKeyInput: String) {
        if (_uiState.value.auth.lockoutRemainingSeconds > 0) return
        viewModelScope.launch {
            _uiState.update { it.copy(auth = it.auth.copy(isUnlocking = true, errorMessage = null)) }
            try {
                repository.unlockWithRecoveryKey(recoveryKeyInput)
                session.markUnlocked()
                lockoutJob?.cancel()
                val header = repository.getVaultHeader()
                _uiState.update {
                    it.copy(
                        auth = it.auth.copy(
                            isUnlocking = false,
                            errorMessage = null,
                            failedAttempts = 0,
                            lockoutRemainingSeconds = 0,
                            biometricConfigured = header?.encryptedDekByBiometric != null,
                        ),
                        userMessage = "Unlocked with Recovery Key. Consider rotating your Master Password in Settings.",
                    )
                }
            } catch (e: Exception) {
                val attempts = _uiState.value.auth.failedAttempts + 1
                val cooldown = when {
                    attempts >= 5 -> 30
                    attempts >= 3 -> 10
                    else -> 0
                }
                _uiState.update {
                    it.copy(
                        auth = it.auth.copy(
                            isUnlocking = false,
                            failedAttempts = attempts,
                            errorMessage = e.message ?: "Invalid Recovery Key.",
                            lockoutRemainingSeconds = cooldown,
                        ),
                    )
                }
                if (cooldown > 0) startAuthCooldown(cooldown)
            }
        }
    }

    private fun startAuthCooldown(seconds: Int) {
        lockoutJob?.cancel()
        lockoutJob = viewModelScope.launch {
            var remaining = seconds
            while (remaining > 0) {
                delay(1000L)
                remaining--
                _uiState.update { it.copy(auth = it.auth.copy(lockoutRemainingSeconds = remaining)) }
            }
        }
    }

    fun enrollBiometrics(activity: FragmentActivity, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val cipher = repository.prepareBiometricEnrollmentCipher(requireBiometricAuth = true)
                BiometricPromptHelper.authenticateWithCipher(
                    activity = activity,
                    title = "Enable VAULTX Fingerprint Unlock",
                    subtitle = "Hardware-backed Keystore protection for your vault key",
                    cipher = cipher,
                    onSuccess = { authedCipher ->
                        viewModelScope.launch {
                            try {
                                repository.completeBiometricEnrollment(authedCipher)
                                preferences.setBiometricEnabled(true)
                                _uiState.update {
                                    it.copy(
                                        auth = it.auth.copy(biometricConfigured = true),
                                        userMessage = "Biometric unlock enabled.",
                                    )
                                }
                                onDone(true)
                            } catch (e: Exception) {
                                _uiState.update { it.copy(errorMessage = e.message) }
                                onDone(false)
                            }
                        }
                    },
                    onError = { err ->
                        _uiState.update { it.copy(errorMessage = err) }
                        onDone(false)
                    },
                )
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Biometric enrollment unavailable.") }
                onDone(false)
            }
        }
    }

    fun unlockWithBiometrics(activity: FragmentActivity) {
        viewModelScope.launch {
            try {
                val cipher = repository.prepareBiometricUnlockCipher()
                BiometricPromptHelper.authenticateWithCipher(
                    activity = activity,
                    title = "Unlock VAULTX",
                    subtitle = "Verify your fingerprint to decrypt the vault",
                    cipher = cipher,
                    onSuccess = { authedCipher ->
                        viewModelScope.launch {
                            try {
                                repository.unlockWithBiometricCipher(authedCipher)
                                session.markUnlocked()
                                _uiState.update {
                                    it.copy(auth = it.auth.copy(errorMessage = null, failedAttempts = 0))
                                }
                            } catch (e: Exception) {
                                _uiState.update {
                                    it.copy(auth = it.auth.copy(errorMessage = e.message ?: "Biometric unlock failed."))
                                }
                            }
                        }
                    },
                    onError = { err ->
                        _uiState.update { it.copy(auth = it.auth.copy(errorMessage = err)) }
                    },
                )
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        auth = it.auth.copy(
                            errorMessage = e.message ?: "Biometric key invalidated. Unlock with Master Password.",
                            biometricConfigured = false,
                        ),
                    )
                }
            }
        }
    }

    fun disableBiometrics() {
        viewModelScope.launch {
            repository.disableBiometricUnlock()
            preferences.setBiometricEnabled(false)
            _uiState.update {
                it.copy(
                    auth = it.auth.copy(biometricConfigured = false),
                    userMessage = "Biometric unlock disabled.",
                )
            }
        }
    }

    fun lockNow() {
        clipboard.clearClipboardNow()
        session.lockNow()
    }

    fun updateSearchFilter(transform: (VaultSearchFilter) -> VaultSearchFilter) {
        session.recordUserActivity()
        _uiState.update { current ->
            val updated = transform(current.filter)
            current.copy(
                filter = updated,
                filteredEntries = applyFilterAndSort(current.entries, updated),
            )
        }
    }

    fun saveEntry(entry: VaultEntry, onSaved: (VaultEntry) -> Unit = {}) {
        viewModelScope.launch {
            session.recordUserActivity()
            try {
                val saved = repository.saveEntry(entry)
                _uiState.update { it.copy(userMessage = "Entry encrypted and saved.") }
                onSaved(saved)
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Failed to save entry.") }
            }
        }
    }

    fun duplicateEntry(entry: VaultEntry, onDuplicated: (VaultEntry) -> Unit = {}) {
        viewModelScope.launch {
            session.recordUserActivity()
            val copy = repository.duplicateEntry(entry)
            _uiState.update { it.copy(userMessage = "Entry duplicated.") }
            onDuplicated(copy)
        }
    }

    fun toggleFavorite(entryId: String) {
        viewModelScope.launch {
            session.recordUserActivity()
            repository.toggleFavorite(entryId)
        }
    }

    fun moveEntryToFolder(entryId: String, folderId: String?) {
        viewModelScope.launch {
            session.recordUserActivity()
            repository.moveEntryToFolder(entryId, folderId)
            _uiState.update { it.copy(userMessage = "Entry folder updated.") }
        }
    }

    fun deleteEntry(entryId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            session.recordUserActivity()
            repository.deleteEntry(entryId)
            _uiState.update { it.copy(userMessage = "Entry permanently deleted.") }
            onDeleted()
        }
    }

    fun touchEntryAccessed(entryId: String) {
        viewModelScope.launch {
            session.recordUserActivity()
            repository.touchEntryAccessed(entryId)
        }
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            session.recordUserActivity()
            runCatching { repository.createFolder(name) }
                .onSuccess { folder ->
                    _uiState.update { state -> state.copy(userMessage = "Folder '${folder.name}' created.") }
                }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun renameFolder(folderId: String, newName: String) {
        viewModelScope.launch {
            session.recordUserActivity()
            runCatching { repository.renameFolder(folderId, newName) }
                .onSuccess {
                    _uiState.update { it.copy(userMessage = "Folder renamed.") }
                }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun deleteFolderSafely(folderId: String) {
        viewModelScope.launch {
            session.recordUserActivity()
            repository.deleteFolderPreservingEntries(folderId)
            _uiState.update { state ->
                val clearedFilter = if (state.filter.folderId == folderId) {
                    state.filter.copy(folderId = null)
                } else state.filter
                state.copy(
                    filter = clearedFilter,
                    userMessage = "Folder deleted. All entries were preserved.",
                )
            }
        }
    }

    fun createCustomCategory(name: String) {
        viewModelScope.launch {
            session.recordUserActivity()
            runCatching { repository.createCustomCategory(name) }
                .onSuccess {
                    _uiState.update { it.copy(userMessage = "Category created.") }
                }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun renameCustomCategory(categoryId: String, newName: String) {
        viewModelScope.launch {
            session.recordUserActivity()
            runCatching { repository.renameCustomCategory(categoryId, newName) }
                .onSuccess {
                    _uiState.update { it.copy(userMessage = "Category renamed.") }
                }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun deleteCustomCategorySafely(categoryId: String) {
        viewModelScope.launch {
            session.recordUserActivity()
            repository.deleteCustomCategoryPreservingEntries(categoryId)
            _uiState.update { state ->
                val clearedFilter = state.filter.copy(
                    categoryId = if (state.filter.categoryId == categoryId) null else state.filter.categoryId,
                    categoryIds = state.filter.categoryIds - categoryId,
                )
                state.copy(
                    filter = clearedFilter,
                    userMessage = "Custom category deleted. Existing items moved to Custom.",
                )
            }
        }
    }

    fun copyToClipboard(label: String, value: String, isSecret: Boolean = true) {
        session.recordUserActivity()
        clipboard.copySensitive(
            label = label,
            secretValue = value,
            autoClearSeconds = _uiState.value.settings.clipboardClearSeconds,
            isSecret = isSecret,
        )
    }

    fun clearClipboardNow() {
        clipboard.clearClipboardNow()
    }

    fun regeneratePassword(options: PasswordGenOptions) {
        session.recordUserActivity()
        val safeOptions = if (!options.includeUppercase && !options.includeLowercase &&
            !options.includeDigits && !options.includeSymbols && options.customCharset.isBlank()
        ) {
            options.copy(includeLowercase = true)
        } else {
            options
        }
        val pw = PasswordGenerator.generate(safeOptions)
        val strength = PasswordGenerator.analyzeStrength(pw)
        _uiState.update {
            it.copy(
                generatorOptions = safeOptions,
                generatedPassword = pw,
                generatedStrength = strength,
            )
        }
    }

    suspend fun buildEncryptedBackupJson(backupPassword: CharArray): Result<String> {
        return withContext(Dispatchers.Default) {
            try {
                val state = _uiState.value
                val json = backupManager.exportEncryptedBackup(
                    backupPassword = backupPassword,
                    vaultId = state.activeVaultId.ifBlank { "vaultx" },
                    entries = state.entries,
                    folders = state.folders,
                    customCategories = state.categories,
                    kdfParams = KdfParams.STANDARD,
                )
                Result.success(json)
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                backupPassword.fill('\u0000')
            }
        }
    }

    fun markEncryptedBackupSaved() {
        viewModelScope.launch {
            preferences.setLastBackupTimestamp(System.currentTimeMillis())
            _uiState.update { it.copy(userMessage = "Encrypted backup exported successfully.") }
        }
    }

    fun reportUiError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    suspend fun createShareBackupIntent(encryptedJson: String): Intent = withContext(Dispatchers.IO) {
        val ctx = getApplication<Application>()
        val backupDir = File(ctx.cacheDir, "backups").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val outFile = File(backupDir, "vaultx_backup_$stamp.vaultx")
        outFile.writeText(encryptedJson)
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", outFile)
        Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "VAULTX Encrypted Backup ($stamp)")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun inspectSelectedBackupFile(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            try {
                val (raw, envelope) = withContext(Dispatchers.IO) {
                    val text = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?.bufferedReader()?.use { it.readText() }
                        ?: error("Unable to read selected backup file.")
                    val env = backupManager.inspectEnvelope(text)
                    text to env
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        pendingBackupPreview = PendingBackupPreview(envelope, raw),
                        restoreSummary = null,
                        errorMessage = null,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        pendingBackupPreview = null,
                        errorMessage = e.message ?: "Invalid VAULTX backup file.",
                    )
                }
            }
        }
    }

    fun decryptPendingBackup(backupPassword: CharArray) {
        val pending = _uiState.value.pendingBackupPreview ?: run {
            backupPassword.fill('\u0000')
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            try {
                val snapshot = withContext(Dispatchers.Default) {
                    backupManager.decryptBackup(pending.rawJson, backupPassword)
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        pendingBackupPreview = pending.copy(decryptedSnapshot = snapshot),
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = e.message ?: "Failed to decrypt backup.",
                    )
                }
            } finally {
                backupPassword.fill('\u0000')
            }
        }
    }

    fun applyPendingRestore(mode: RestoreMode, freshMasterPasswordIfUninitialized: CharArray? = null) {
        val pending = _uiState.value.pendingBackupPreview
        val snapshot = pending?.decryptedSnapshot ?: run {
            freshMasterPasswordIfUninitialized?.fill('\u0000')
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            try {
                val vaultExists = repository.hasVault()
                if (vaultExists && !repository.isUnlocked()) {
                    error("A vault already exists on this device. Unlock it first before restoring.")
                }
                var createdRecoveryKey: String? = null
                if (!vaultExists) {
                    val masterPw = freshMasterPasswordIfUninitialized
                        ?: error("Enter a Master Password to initialize this device's vault before restoring.")
                    val recKey = RecoveryKitManager.generateRecoveryKey()
                    repository.createNewVault(masterPw, KdfParams.STANDARD, recKey)
                    session.setInitialized(true)
                    session.markUnlocked()
                    preferences.setOnboardingCompleted(true)
                    createdRecoveryKey = recKey
                }
                val summary = repository.applyRestoredSnapshot(snapshot, mode)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        hasVault = true,
                        pendingBackupPreview = null,
                        restoreSummary = summary,
                        newlyRestoredRecoveryKey = createdRecoveryKey,
                        userMessage = "Restore complete: ${summary.addedCount} added, ${summary.updatedCount} updated.",
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = e.message ?: "Failed to restore backup.")
                }
            } finally {
                freshMasterPasswordIfUninitialized?.fill('\u0000')
            }
        }
    }

    fun dismissRestoredRecoveryKey() {
        _uiState.update { it.copy(newlyRestoredRecoveryKey = null) }
    }

    fun clearPendingBackup() {
        _uiState.update { it.copy(pendingBackupPreview = null, restoreSummary = null) }
    }

    fun previewCsvImport(uri: Uri) {
        viewModelScope.launch {
            try {
                val preview = withContext(Dispatchers.IO) {
                    val raw = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?.bufferedReader()?.use { it.readText() }
                        ?: error("Unable to read CSV file.")
                    CsvImportExportManager.parseCsvForImport(raw, _uiState.value.entries)
                }
                _uiState.update { it.copy(csvImportPreview = preview, errorMessage = null) }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Failed to parse CSV.") }
            }
        }
    }

    fun confirmCsvImport(skipDuplicates: Boolean) {
        val preview = _uiState.value.csvImportPreview ?: return
        viewModelScope.launch {
            val toImport = preview.candidates
                .filter { !skipDuplicates || !it.isDuplicate }
                .map { it.entry }
            val count = repository.importCsvEntries(toImport)
            _uiState.update {
                it.copy(
                    csvImportPreview = null,
                    userMessage = "Imported $count encrypted items from CSV.",
                )
            }
        }
    }

    fun dismissCsvPreview() {
        _uiState.update { it.copy(csvImportPreview = null) }
    }

    suspend fun verifyPasswordAndBuildPlaintextCsv(password: CharArray): Result<String> {
        return try {
            val ok = repository.verifyMasterPasswordOnly(password)
            if (!ok) {
                Result.failure(IllegalArgumentException("Incorrect Master Password."))
            } else {
                Result.success(CsvImportExportManager.exportToPlaintextCsv(_uiState.value.entries))
            }
        } finally {
            password.fill('\u0000')
        }
    }

    fun rotateMasterPassword(
        currentPassword: CharArray,
        newPassword: CharArray,
        kdfParams: KdfParams,
        onNewRecoveryKey: (String) -> Unit,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            try {
                val newRecKey = repository.rotateMasterPasswordAndKeys(currentPassword, newPassword, kdfParams)
                preferences.setBiometricEnabled(false)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        auth = it.auth.copy(biometricConfigured = false),
                        userMessage = "Master password and encryption keys rotated successfully.",
                    )
                }
                onNewRecoveryKey(newRecKey)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = e.message ?: "Key rotation failed.")
                }
            } finally {
                currentPassword.fill('\u0000')
                newPassword.fill('\u0000')
            }
        }
    }

    fun setAutoLockTimeout(seconds: Int) {
        viewModelScope.launch { preferences.setAutoLockTimeout(seconds) }
    }

    fun setLockOnScreenOff(enabled: Boolean) {
        viewModelScope.launch { preferences.setLockOnScreenOff(enabled) }
    }

    fun setClipboardClearSeconds(seconds: Int) {
        viewModelScope.launch { preferences.setClipboardClearSeconds(seconds) }
    }

    fun setFlagSecureEnabled(enabled: Boolean) {
        getApplication<Application>()
            .getSharedPreferences("vaultx_window_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putBoolean("flag_secure_enabled", enabled)
            .apply()
        viewModelScope.launch { preferences.setFlagSecureEnabled(enabled) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setDynamicColorEnabled(enabled) }
    }

    fun consumeMessages() {
        _uiState.update { it.copy(userMessage = null, errorMessage = null) }
    }

    fun buildRecoveryKitExportText(recoveryKey: String): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        return RecoveryKitManager.formatRecoveryKitDocument(
            vaultId = _uiState.value.activeVaultId.ifBlank { "local-vault" },
            recoveryKey = recoveryKey,
            createdDateFormatted = dateStr,
        )
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                    return VaultViewModel(application) as T
                }
            }
    }
}

private data class Tuple4<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
