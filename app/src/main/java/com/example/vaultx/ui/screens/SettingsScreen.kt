package com.example.vaultx.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.VaultMonoTextStyle
import com.example.vaultx.crypto.KdfParams
import com.example.vaultx.ui.components.VaultTopBar
import com.example.vaultx.ui.viewmodel.VaultUiState

@Composable
fun SettingsScreen(
    uiState: VaultUiState,
    onSetAutoLockTimeout: (Int) -> Unit,
    onSetLockOnScreenOff: (Boolean) -> Unit,
    onSetClipboardTimeout: (Int) -> Unit,
    onSetFlagSecure: (Boolean) -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onEnrollBiometrics: (FragmentActivity) -> Unit,
    onDisableBiometrics: () -> Unit,
    onRotateMasterPassword: (CharArray, CharArray, KdfParams, (String) -> Unit) -> Unit,
    onOpenBackupRestore: () -> Unit,
    onOpenCloudSync: () -> Unit,
    onBack: () -> Unit,
    onLockNow: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val settings = uiState.settings

    var showDisableFlagSecureWarning by remember { mutableStateOf(false) }
    var showRotatePasswordDialog by remember { mutableStateOf(false) }
    var rotatedRecoveryKey by remember { mutableStateOf<String?>(null) }
    var showSecurityDocsDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        VaultTopBar(
            title = "Settings",
            subtitle = "Security, Privacy & Appearance",
            onNavigateBack = onBack,
            onLockNow = onLockNow,
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.widthIn(max = 640.dp),
            ) {
                // Auto-Lock & Session
                SettingsSectionCard(title = "Auto-Lock & Session", icon = Icons.Rounded.LockClock) {
                    Text("Inactivity Auto-Lock", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(0 to "Bg", 30 to "30s", 120 to "2m", 300 to "5m").forEach { (sec, label) ->
                            TextButton(
                                onClick = { onSetAutoLockTimeout(sec) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = if (settings.autoLockTimeoutSeconds == sec) "✓ $label" else label,
                                    color = if (settings.autoLockTimeoutSeconds == sec) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    SettingsSwitchRow(
                        label = "Lock immediately when screen turns off",
                        checked = settings.lockOnScreenOff,
                        onCheckedChange = onSetLockOnScreenOff,
                    )
                }

                // Clipboard & Screen Protection
                SettingsSectionCard(title = "Clipboard & Screen Protection", icon = Icons.Rounded.ScreenshotMonitor) {
                    Text("Clipboard Auto-Clear Timer", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(10 to "10s", 30 to "30s", 60 to "60s", 0 to "Off").forEach { (sec, label) ->
                            TextButton(
                                onClick = { onSetClipboardTimeout(sec) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = if (settings.clipboardClearSeconds == sec) "✓ $label" else label,
                                    color = if (settings.clipboardClearSeconds == sec) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    SettingsSwitchRow(
                        label = "Block screenshots & screen recording (FLAG_SECURE)",
                        checked = settings.flagSecureEnabled,
                        onCheckedChange = { wantEnabled ->
                            if (!wantEnabled) {
                                showDisableFlagSecureWarning = true
                            } else {
                                onSetFlagSecure(true)
                            }
                        },
                        testTag = "settings_flag_secure_switch",
                    )
                }

                // Cryptography & Authentication
                SettingsSectionCard(title = "Authentication & Key Rotation", icon = Icons.Rounded.Key) {
                    if (uiState.auth.biometricAvailable && activity != null) {
                        SettingsSwitchRow(
                            label = "Fingerprint Unlock (Android Keystore)",
                            checked = uiState.auth.biometricConfigured,
                            onCheckedChange = { enable ->
                                if (enable) onEnrollBiometrics(activity) else onDisableBiometrics()
                            },
                            testTag = "settings_biometric_switch",
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Strong biometric hardware not enrolled on this device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showRotatePasswordDialog = true }
                            .padding(vertical = 8.dp)
                            .testTag("settings_change_master_password"),
                    ) {
                        Text("Change Master Password & Rotate Vault Keys", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                    }
                }

                // Data Management Links
                SettingsSectionCard(title = "Backup & Synchronization", icon = Icons.Rounded.Backup) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenBackupRestore)
                            .padding(vertical = 8.dp)
                            .testTag("settings_backup_restore_link"),
                    ) {
                        Text("Backup, Restore & CSV Import/Export", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenCloudSync)
                            .padding(vertical = 8.dp)
                            .testTag("settings_cloud_sync_link"),
                    ) {
                        Icon(Icons.Rounded.CloudSync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Optional Zero-Knowledge Cloud Sync", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                    }
                }

                // Appearance
                SettingsSectionCard(title = "Appearance", icon = Icons.Rounded.Palette) {
                    Text("Theme Mode", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        AppThemeMode.entries.forEach { mode ->
                            TextButton(
                                onClick = { onSetThemeMode(mode) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = if (settings.themeMode == mode) "✓ ${mode.name}" else mode.name,
                                    color = if (settings.themeMode == mode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    SettingsSwitchRow(
                        label = "Material You Dynamic Color (Android 12+)",
                        checked = settings.dynamicColorEnabled,
                        onCheckedChange = onSetDynamicColor,
                    )
                }

                // Privacy & Open Source Info
                SettingsSectionCard(title = "Privacy & Security Architecture", icon = Icons.Rounded.PrivacyTip) {
                    Text(
                        text = "VAULTX is open-source, contains zero ads, zero analytics, and zero trackers. No security tool can claim 100% immunity against a compromised OS, so always protect your device passcode.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { showSecurityDocsDialog = true }) {
                        Text("View Cryptographic Architecture & Permissions")
                    }
                }

                Spacer(modifier = Modifier.height(48.dp))
            }
        }
    }

    if (showDisableFlagSecureWarning) {
        AlertDialog(
            onDismissRequest = { showDisableFlagSecureWarning = false },
            title = { Text("Disable Screenshot Protection?") },
            text = {
                Text("Disabling FLAG_SECURE allows screenshots, screen recording apps, and the Android recent-apps preview to capture sensitive passwords and recovery codes on screen. Only disable this temporarily if needed.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSetFlagSecure(false)
                        showDisableFlagSecureWarning = false
                    },
                ) { Text("Disable Anyway", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDisableFlagSecureWarning = false }) { Text("Keep Protected") }
            },
        )
    }

    if (showRotatePasswordDialog) {
        var currentPw by remember { mutableStateOf("") }
        var newPw by remember { mutableStateOf("") }
        var confirmNewPw by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRotatePasswordDialog = false },
            title = { Text("Rotate Master Password & Vault Keys") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Generates a new 256-bit DEK, re-encrypts all vault entries atomically, and issues a new Recovery Key.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = currentPw,
                        onValueChange = { currentPw = it },
                        label = { Text("Current Master Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newPw,
                        onValueChange = { newPw = it },
                        label = { Text("New Master Password (min 10 chars)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = confirmNewPw,
                        onValueChange = { confirmNewPw = it },
                        label = { Text("Confirm New Master Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = currentPw.isNotEmpty() && newPw.length >= 10 && newPw == confirmNewPw,
                    onClick = {
                        val curr = currentPw.toCharArray()
                        val next = newPw.toCharArray()
                        currentPw = ""
                        newPw = ""
                        confirmNewPw = ""
                        showRotatePasswordDialog = false
                        onRotateMasterPassword(curr, next, KdfParams.STANDARD) { newRec ->
                            rotatedRecoveryKey = newRec
                        }
                    },
                ) { Text("Rotate Keys") }
            },
            dismissButton = {
                TextButton(onClick = { showRotatePasswordDialog = false }) { Text("Cancel") }
            },
        )
    }

    rotatedRecoveryKey?.let { keyText ->
        AlertDialog(
            onDismissRequest = { rotatedRecoveryKey = null },
            title = { Text("New Recovery Key Issued") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Because your vault keys were rotated, your previous Recovery Key is retired. Save this new Recovery Key offline:")
                    Text(keyText, style = VaultMonoTextStyle, color = MaterialTheme.colorScheme.primary)
                }
            },
            confirmButton = {
                TextButton(onClick = { rotatedRecoveryKey = null }) { Text("Done") }
            },
        )
    }

    if (showSecurityDocsDialog) {
        AlertDialog(
            onDismissRequest = { showSecurityDocsDialog = false },
            title = { Text("VAULTX Security & Permissions") },
            text = {
                Text(
                    "• KDF: Argon2id (RFC 9106) with 16-byte CSPRNG salt\n" +
                        "• Encryption: AES-256-GCM with unique 96-bit IVs & AAD\n" +
                        "• Key Hierarchy: DEK wrapped by Password KEK, Recovery KEK, and optional Android Keystore Biometric KEK\n" +
                        "• Permissions: USE_BIOMETRIC (optional unlock), INTERNET & ACCESS_NETWORK_STATE (unused unless optional Zero-Knowledge Sync is enabled)\n" +
                        "• Storage Backup: android:allowBackup=false",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                TextButton(onClick = { showSecurityDocsDialog = false }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null,
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
        )
    }
}
