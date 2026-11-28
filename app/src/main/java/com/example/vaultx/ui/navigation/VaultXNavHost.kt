package com.example.vaultx.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.vaultx.domain.model.BuiltInCategory
import com.example.vaultx.security.VaultLockState
import com.example.vaultx.ui.components.ClipboardBanner
import com.example.vaultx.ui.components.MessageBanner
import com.example.vaultx.ui.screens.AddEditEntryScreen
import com.example.vaultx.ui.screens.AuthScreen
import com.example.vaultx.ui.screens.BackupRestoreScreen
import com.example.vaultx.ui.screens.BiometricSetupScreen
import com.example.vaultx.ui.screens.CategoryBrowserScreen
import com.example.vaultx.ui.screens.DashboardScreen
import com.example.vaultx.ui.screens.EntryDetailsScreen
import com.example.vaultx.ui.screens.MasterPasswordCreateScreen
import com.example.vaultx.ui.screens.PasswordGeneratorScreen
import com.example.vaultx.ui.screens.RecoverySetupScreen
import com.example.vaultx.ui.screens.SecureNotesScreen
import com.example.vaultx.ui.screens.SecurityCenterScreen
import com.example.vaultx.ui.screens.SettingsScreen
import com.example.vaultx.ui.screens.SplashScreen
import com.example.vaultx.ui.screens.VaultSetupScreen
import com.example.vaultx.ui.screens.WelcomeScreen
import com.example.vaultx.ui.viewmodel.VaultUiState
import com.example.vaultx.ui.viewmodel.VaultViewModel

object VaultRoutes {
    const val SPLASH = "splash"
    const val WELCOME = "welcome"
    const val VAULT_SETUP = "vault_setup"
    const val MASTER_PASSWORD = "master_password"
    const val RECOVERY_SETUP = "recovery_setup"
    const val BIOMETRIC_SETUP = "biometric_setup"
    const val AUTH = "auth"
    const val DASHBOARD = "dashboard"
    const val BROWSER = "browser"
    const val ENTRY_DETAILS = "entry_details/{entryId}"
    const val ADD_EDIT = "add_edit?entryId={entryId}&categoryId={categoryId}"
    const val GENERATOR = "generator"
    const val SECURE_NOTES = "secure_notes"
    const val SECURITY_CENTER = "security_center"
    const val BACKUP_RESTORE = "backup_restore"
    const val SETTINGS = "settings"

    fun entryDetails(entryId: String) = "entry_details/$entryId"
    fun addEdit(entryId: String? = null, categoryId: String? = null): String {
        val params = buildList {
            if (!entryId.isNullOrBlank()) add("entryId=$entryId")
            if (!categoryId.isNullOrBlank()) add("categoryId=$categoryId")
        }.joinToString("&")
        return if (params.isEmpty()) "add_edit" else "add_edit?$params"
    }
}

private data class TopLevelTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String,
)

private val topLevelTabs = listOf(
    TopLevelTab(VaultRoutes.DASHBOARD, "Home", Icons.Rounded.Dashboard, "nav_dashboard"),
    TopLevelTab(VaultRoutes.BROWSER, "Vault", Icons.Rounded.FolderCopy, "nav_browser"),
    TopLevelTab(VaultRoutes.SECURE_NOTES, "Notes", Icons.Rounded.Description, "nav_notes"),
    TopLevelTab(VaultRoutes.GENERATOR, "Generator", Icons.Rounded.Password, "nav_generator"),
    TopLevelTab(VaultRoutes.SECURITY_CENTER, "Audit", Icons.Rounded.Security, "nav_security"),
)

@Composable
fun VaultXNavHost(
    viewModel: VaultViewModel,
    uiState: VaultUiState,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    fun navigateTopLevelTab(route: String) {
        viewModel.recordActivity()
        if (route == VaultRoutes.DASHBOARD) {
            navController.navigate(VaultRoutes.DASHBOARD) {
                popUpTo(VaultRoutes.DASHBOARD) {
                    inclusive = false
                    saveState = false
                }
                launchSingleTop = true
                restoreState = false
            }
        } else {
            navController.navigate(route) {
                popUpTo(VaultRoutes.DASHBOARD) {
                    inclusive = false
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    // Enforce lock-state routing transitions
    LaunchedEffect(uiState.isCheckingInitialVault, uiState.lockState, uiState.hasVault, currentRoute) {
        if (uiState.isCheckingInitialVault || currentRoute == null) return@LaunchedEffect
        when (uiState.lockState) {
            VaultLockState.UNINITIALIZED -> {
                if (currentRoute == VaultRoutes.SPLASH || currentRoute == VaultRoutes.AUTH) {
                    navController.navigate(VaultRoutes.WELCOME) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
            VaultLockState.LOCKED -> {
                val allowedWhileLocked = currentRoute == VaultRoutes.AUTH
                if (!allowedWhileLocked) {
                    navController.navigate(VaultRoutes.AUTH) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
            VaultLockState.UNLOCKED -> {
                val isOnboarding = currentRoute == VaultRoutes.RECOVERY_SETUP || currentRoute == VaultRoutes.BIOMETRIC_SETUP
                val shouldEnterDashboard =
                    currentRoute == VaultRoutes.SPLASH ||
                    currentRoute == VaultRoutes.AUTH ||
                    currentRoute == VaultRoutes.WELCOME
                if (!isOnboarding && shouldEnterDashboard) {
                    navController.navigate(VaultRoutes.DASHBOARD) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
        }
    }

    LaunchedEffect(uiState.userMessage, uiState.errorMessage) {
        if (uiState.userMessage != null && uiState.errorMessage == null) {
            kotlinx.coroutines.delay(3500)
            viewModel.consumeMessages()
        }
    }

    val showTopLevelChrome = uiState.lockState == VaultLockState.UNLOCKED &&
        topLevelTabs.any { it.route == currentRoute }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (showTopLevelChrome && !useRail) {
                    NavigationBar(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        topLevelTabs.forEach { tab ->
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateTopLevelTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (showTopLevelChrome && useRail) {
                    NavigationRail {
                        topLevelTabs.forEach { tab ->
                            NavigationRailItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateTopLevelTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                val hasFloatingActionButton = currentRoute == VaultRoutes.DASHBOARD ||
                    currentRoute == VaultRoutes.BROWSER ||
                    currentRoute == VaultRoutes.SECURE_NOTES

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = VaultRoutes.SPLASH,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                            composable(VaultRoutes.SPLASH) {
                                SplashScreen()
                            }

                            composable(VaultRoutes.WELCOME) {
                                WelcomeScreen(
                                    onCreateVault = { navController.navigate(VaultRoutes.VAULT_SETUP) },
                                    onRestoreBackup = { navController.navigate(VaultRoutes.BACKUP_RESTORE) },
                                )
                            }

                            composable(VaultRoutes.VAULT_SETUP) {
                                VaultSetupScreen(
                                    selectedKdf = uiState.onboarding.kdfParams,
                                    onSelectKdf = { viewModel.selectOnboardingKdf(it) },
                                    onContinue = { navController.navigate(VaultRoutes.MASTER_PASSWORD) },
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(VaultRoutes.MASTER_PASSWORD) {
                                MasterPasswordCreateScreen(
                                    isBusy = uiState.isBusy,
                                    errorMessage = uiState.errorMessage,
                                    onCreateVault = { chars ->
                                        viewModel.createVaultWithMasterPassword(chars) {
                                            navController.navigate(VaultRoutes.RECOVERY_SETUP) {
                                                popUpTo(VaultRoutes.WELCOME) { inclusive = true }
                                            }
                                        }
                                    },
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(VaultRoutes.RECOVERY_SETUP) {
                                RecoverySetupScreen(
                                    recoveryKey = uiState.onboarding.generatedRecoveryKey,
                                    onCopyRecoveryKey = { key ->
                                        viewModel.copyToClipboard("Recovery Key", key, isSecret = true)
                                    },
                                    onBuildRecoveryKitText = { key -> viewModel.buildRecoveryKitExportText(key) },
                                    onContinue = { navController.navigate(VaultRoutes.BIOMETRIC_SETUP) },
                                )
                            }

                            composable(VaultRoutes.BIOMETRIC_SETUP) {
                                BiometricSetupScreen(
                                    biometricAvailable = uiState.auth.biometricAvailable,
                                    biometricConfigured = uiState.auth.biometricConfigured,
                                    onEnrollBiometrics = { activity -> viewModel.enrollBiometrics(activity) },
                                    onFinish = {
                                        navController.navigate(VaultRoutes.DASHBOARD) {
                                            popUpTo(0) { inclusive = true }
                                        }
                                    },
                                )
                            }

                            composable(VaultRoutes.AUTH) {
                                AuthScreen(
                                    authState = uiState.auth,
                                    onUnlockPassword = { chars -> viewModel.unlockWithMasterPassword(chars) },
                                    onUnlockRecoveryKey = { key -> viewModel.unlockWithRecoveryKey(key) },
                                    onUnlockBiometric = { activity -> viewModel.unlockWithBiometrics(activity) },
                                    onClearError = { viewModel.clearAuthError() },
                                )
                            }

                            composable(VaultRoutes.DASHBOARD) {
                                DashboardScreen(
                                    uiState = uiState,
                                    onAddEntry = { catId -> navController.navigate(VaultRoutes.addEdit(categoryId = catId)) },
                                    onOpenEntry = { id -> navController.navigate(VaultRoutes.entryDetails(id)) },
                                    onToggleFavorite = { id -> viewModel.toggleFavorite(id) },
                                    onOpenCategories = { catIds ->
                                        viewModel.updateSearchFilter {
                                            when {
                                                catIds.isEmpty() -> it.copy(categoryId = null, categoryIds = emptySet())
                                                catIds.size == 1 -> it.copy(categoryId = catIds.first(), categoryIds = emptySet())
                                                else -> it.copy(categoryId = null, categoryIds = catIds)
                                            }
                                        }
                                        navigateTopLevelTab(VaultRoutes.BROWSER)
                                    },
                                    onOpenGenerator = { navigateTopLevelTab(VaultRoutes.GENERATOR) },
                                    onOpenSecurityCenter = { navigateTopLevelTab(VaultRoutes.SECURITY_CENTER) },
                                    onOpenBackupRestore = { navController.navigate(VaultRoutes.BACKUP_RESTORE) },
                                    onOpenSettings = { navController.navigate(VaultRoutes.SETTINGS) },
                                    onLockNow = { viewModel.lockNow() },
                                )
                            }

                            composable(VaultRoutes.BROWSER) {
                                CategoryBrowserScreen(
                                    uiState = uiState,
                                    onUpdateFilter = { transform -> viewModel.updateSearchFilter(transform) },
                                    onOpenEntry = { id -> navController.navigate(VaultRoutes.entryDetails(id)) },
                                    onAddEntry = { catId -> navController.navigate(VaultRoutes.addEdit(categoryId = catId)) },
                                    onToggleFavorite = { id -> viewModel.toggleFavorite(id) },
                                    onCreateFolder = { name -> viewModel.createFolder(name) },
                                    onRenameFolder = { id, name -> viewModel.renameFolder(id, name) },
                                    onDeleteFolder = { id -> viewModel.deleteFolderSafely(id) },
                                    onCreateCustomCategory = { name -> viewModel.createCustomCategory(name) },
                                    onRenameCustomCategory = { id, name -> viewModel.renameCustomCategory(id, name) },
                                    onDeleteCustomCategory = { id -> viewModel.deleteCustomCategorySafely(id) },
                                    onLockNow = { viewModel.lockNow() },
                                )
                            }

                            composable(
                                route = VaultRoutes.ENTRY_DETAILS,
                                arguments = listOf(navArgument("entryId") { type = NavType.StringType }),
                            ) { entry ->
                                val entryId = entry.arguments?.getString("entryId").orEmpty()
                                val found = uiState.entries.firstOrNull { it.id == entryId }
                                val catName = uiState.categories.firstOrNull { it.id == found?.categoryId }?.name ?: "Vault Entry"
                                EntryDetailsScreen(
                                    entry = found,
                                    categoryName = catName,
                                    folders = uiState.folders,
                                    onTouchAccessed = { id -> viewModel.touchEntryAccessed(id) },
                                    onCopy = { label, value, isSecret -> viewModel.copyToClipboard(label, value, isSecret) },
                                    onToggleFavorite = { id -> viewModel.toggleFavorite(id) },
                                    onMoveToFolder = { id, fId -> viewModel.moveEntryToFolder(id, fId) },
                                    onEdit = { id -> navController.navigate(VaultRoutes.addEdit(entryId = id)) },
                                    onDuplicate = { item ->
                                        viewModel.duplicateEntry(item) { copy ->
                                            navController.navigate(VaultRoutes.entryDetails(copy.id))
                                        }
                                    },
                                    onDelete = { id ->
                                        viewModel.deleteEntry(id) {
                                            navController.popBackStack()
                                        }
                                    },
                                    onBack = { navController.popBackStack() },
                                    onLockNow = { viewModel.lockNow() },
                                )
                            }

                            composable(
                                route = VaultRoutes.ADD_EDIT,
                                arguments = listOf(
                                    navArgument("entryId") { type = NavType.StringType; nullable = true; defaultValue = null },
                                    navArgument("categoryId") { type = NavType.StringType; nullable = true; defaultValue = null },
                                ),
                            ) { backStack ->
                                val entryId = backStack.arguments?.getString("entryId")
                                val catId = backStack.arguments?.getString("categoryId")
                                val existing = entryId?.let { id -> uiState.entries.firstOrNull { it.id == id } }
                                AddEditEntryScreen(
                                    existingEntry = existing,
                                    initialCategoryId = catId,
                                    categories = uiState.categories,
                                    folders = uiState.folders,
                                    onSave = { updated ->
                                        viewModel.saveEntry(updated) {
                                            navController.popBackStack()
                                        }
                                    },
                                    onBack = { navController.popBackStack() },
                                    onLockNow = { viewModel.lockNow() },
                                )
                            }

                            composable(VaultRoutes.GENERATOR) {
                                PasswordGeneratorScreen(
                                    options = uiState.generatorOptions,
                                    generatedPassword = uiState.generatedPassword,
                                    strength = uiState.generatedStrength,
                                    onOptionsChange = { opts -> viewModel.regeneratePassword(opts) },
                                    onRegenerate = { viewModel.regeneratePassword(uiState.generatorOptions) },
                                    onCopyPassword = { pw -> viewModel.copyToClipboard("Generated Password", pw, isSecret = true) },
                                    onBack = null,
                                    onLockNow = { viewModel.lockNow() },
                                )
                            }

                            composable(VaultRoutes.SECURE_NOTES) {
                                SecureNotesScreen(
                                    allEntries = uiState.entries,
                                    folders = uiState.folders,
                                    onOpenNote = { id -> navController.navigate(VaultRoutes.entryDetails(id)) },
                                    onCreateNote = {
                                        navController.navigate(
                                            VaultRoutes.addEdit(categoryId = BuiltInCategory.SECURE_NOTES.id),
                                        )
                                    },
                                    onToggleFavorite = { id -> viewModel.toggleFavorite(id) },
                                    onBack = null,
                                    onLockNow = { viewModel.lockNow() },
                                )
                            }

                            composable(VaultRoutes.SECURITY_CENTER) {
                                SecurityCenterScreen(
                                    report = uiState.securityReport,
                                    onOpenEntry = { id -> navController.navigate(VaultRoutes.entryDetails(id)) },
                                    onOpenBackupRestore = { navController.navigate(VaultRoutes.BACKUP_RESTORE) },
                                    onBack = null,
                                    onLockNow = { viewModel.lockNow() },
                                )
                            }

                            composable(VaultRoutes.BACKUP_RESTORE) {
                                BackupRestoreScreen(
                                    uiState = uiState,
                                    isVaultUnlocked = uiState.lockState == VaultLockState.UNLOCKED,
                                    onBuildEncryptedBackup = { pw -> viewModel.buildEncryptedBackupJson(pw) },
                                    onMarkBackupCompleted = { viewModel.markEncryptedBackupSaved() },
                                    onReportError = { msg -> viewModel.reportUiError(msg) },
                                    onCreateShareIntent = { json -> viewModel.createShareBackupIntent(json) },
                                    onInspectBackupUri = { uri -> viewModel.inspectSelectedBackupFile(uri) },
                                    onDecryptBackup = { pw -> viewModel.decryptPendingBackup(pw) },
                                    onApplyRestore = { mode, masterPw -> viewModel.applyPendingRestore(mode, masterPw) },
                                    onClearPendingBackup = { viewModel.clearPendingBackup() },
                                    onDismissRestoredRecoveryKey = { viewModel.dismissRestoredRecoveryKey() },
                                    onCopyRecoveryKey = { key -> viewModel.copyToClipboard("Recovery Key", key, isSecret = true) },
                                    onBuildRecoveryKitText = { key -> viewModel.buildRecoveryKitExportText(key) },
                                    onPreviewCsvImport = { uri -> viewModel.previewCsvImport(uri) },
                                    onConfirmCsvImport = { skipDups -> viewModel.confirmCsvImport(skipDups) },
                                    onDismissCsvPreview = { viewModel.dismissCsvPreview() },
                                    onVerifyPasswordAndBuildCsv = { pw -> viewModel.verifyPasswordAndBuildPlaintextCsv(pw) },
                                    onBack = { navController.popBackStack() },
                                    onLockNow = { viewModel.lockNow() },
                                )
                            }

                            composable(VaultRoutes.SETTINGS) {
                                SettingsScreen(
                                    uiState = uiState,
                                    onSetAutoLockTimeout = { viewModel.setAutoLockTimeout(it) },
                                    onSetLockOnScreenOff = { viewModel.setLockOnScreenOff(it) },
                                    onSetClipboardTimeout = { viewModel.setClipboardClearSeconds(it) },
                                    onSetFlagSecure = { viewModel.setFlagSecureEnabled(it) },
                                    onSetThemeMode = { viewModel.setThemeMode(it) },
                                    onSetDynamicColor = { viewModel.setDynamicColorEnabled(it) },
                                    onEnrollBiometrics = { act -> viewModel.enrollBiometrics(act) },
                                    onDisableBiometrics = { viewModel.disableBiometrics() },
                                    onRotateMasterPassword = { curr, next, params, cb ->
                                        viewModel.rotateMasterPassword(curr, next, params, cb)
                                    },
                                    onOpenBackupRestore = { navController.navigate(VaultRoutes.BACKUP_RESTORE) },
                                    onBack = { navController.popBackStack() },
                                    onLockNow = { viewModel.lockNow() },
                                )
                            }
                        }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .widthIn(max = 600.dp)
                            .padding(
                                end = if (hasFloatingActionButton) 72.dp else 0.dp,
                                bottom = 4.dp,
                            ),
                    ) {
                        MessageBanner(
                            message = uiState.errorMessage ?: uiState.userMessage,
                            isError = uiState.errorMessage != null,
                            onDismiss = { viewModel.consumeMessages() },
                        )
                        ClipboardBanner(
                            status = uiState.clipboardStatus,
                            onClearNow = { viewModel.clearClipboardNow() },
                        )
                    }
                }
            }
        }
    }
}
