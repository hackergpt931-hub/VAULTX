package com.example.vaultx.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.VaultMonoTextStyle
import com.example.vaultx.data.backup.RestoreMode
import com.example.vaultx.ui.components.VaultTopBar
import com.example.vaultx.ui.viewmodel.VaultUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreScreen(
    uiState: VaultUiState,
    isVaultUnlocked: Boolean,
    onBuildEncryptedBackup: suspend (CharArray) -> Result<String>,
    onMarkBackupCompleted: () -> Unit,
    onReportError: (String) -> Unit,
    onCreateShareIntent: suspend (String) -> Intent,
    onInspectBackupUri: (Uri) -> Unit,
    onDecryptBackup: (CharArray) -> Unit,
    onApplyRestore: (RestoreMode, CharArray?) -> Unit,
    onClearPendingBackup: () -> Unit,
    onDismissRestoredRecoveryKey: () -> Unit,
    onCopyRecoveryKey: (String) -> Unit,
    onBuildRecoveryKitText: (String) -> String,
    onPreviewCsvImport: (Uri) -> Unit,
    onConfirmCsvImport: (Boolean) -> Unit,
    onDismissCsvPreview: () -> Unit,
    onVerifyPasswordAndBuildCsv: suspend (CharArray) -> Result<String>,
    onBack: () -> Unit,
    onLockNow: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showExportBackupDialog by remember { mutableStateOf(false) }
    var shareAfterExport by remember { mutableStateOf(false) }
    var isEncryptingBackup by remember { mutableStateOf(false) }
    var pendingExportJson by remember { mutableStateOf<String?>(null) }

    var showCsvExportAuthDialog by remember { mutableStateOf(false) }
    var csvExportPreviewContent by remember { mutableStateOf<String?>(null) }
    var csvExportAuthError by remember { mutableStateOf<String?>(null) }

    val saveEncryptedBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri: Uri? ->
        val json = pendingExportJson
        pendingExportJson = null
        if (uri != null && json != null) {
            scope.launch {
                val writeResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val out = context.contentResolver.openOutputStream(uri)
                            ?: error("Could not open destination file for writing.")
                        out.use { stream ->
                            stream.write(json.toByteArray(Charsets.UTF_8))
                            stream.flush()
                        }
                    }
                }
                writeResult
                    .onSuccess { onMarkBackupCompleted() }
                    .onFailure { err -> onReportError(err.message ?: "Failed to save encrypted backup.") }
            }
        }
    }

    val openEncryptedBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) onInspectBackupUri(uri)
    }

    val openCsvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) onPreviewCsvImport(uri)
    }

    val savePlaintextCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri: Uri? ->
        val csv = csvExportPreviewContent
        csvExportPreviewContent = null
        if (uri != null && csv != null) {
            scope.launch {
                val writeResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val out = context.contentResolver.openOutputStream(uri)
                            ?: error("Could not open CSV destination for writing.")
                        out.use { stream ->
                            stream.write(csv.toByteArray(Charsets.UTF_8))
                            stream.flush()
                        }
                    }
                }
                writeResult.onFailure { err ->
                    onReportError(err.message ?: "Failed to write CSV export file.")
                }
            }
        }
    }

    val saveRecoveryKitLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri: Uri? ->
        val recKey = uiState.newlyRestoredRecoveryKey
        if (uri != null && recKey != null) {
            scope.launch {
                val content = onBuildRecoveryKitText(recKey)
                withContext(Dispatchers.IO) {
                    runCatching {
                        val out = context.contentResolver.openOutputStream(uri)
                            ?: error("Unable to open Recovery Kit file.")
                        out.use { stream ->
                            stream.write(content.toByteArray(Charsets.UTF_8))
                            stream.flush()
                        }
                    }
                }.onFailure { err ->
                    onReportError(err.message ?: "Failed to export Recovery Kit.")
                }
            }
        }
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
    ) {
        VaultTopBar(
            title = "Backup & Restore",
            subtitle = "Encrypted SAF Archives & Migration",
            onNavigateBack = onBack,
            onLockNow = if (isVaultUnlocked) onLockNow else null,
            scrollBehavior = scrollBehavior,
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
                if (isVaultUnlocked) {
                    val lastTs = uiState.settings.lastBackupTimestamp
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (lastTs != null) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                        } else {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (lastTs != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(14.dp),
                        ) {
                            Icon(
                                imageVector = if (lastTs != null) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = if (lastTs != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (lastTs != null) {
                                        val formatted = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(lastTs))
                                        "Last encrypted backup: $formatted"
                                    } else {
                                        "No encrypted backup created yet"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "${uiState.entries.size} entries · ${uiState.folders.size} folders ready for offline export",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // Local Encrypted Backup Card
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Encrypted .vaultx Backup", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "Exports a portable Argon2id + AES-256-GCM archive protected by a dedicated backup password. Restorable on any device without Android Keystore lock-in.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    enabled = !isEncryptingBackup,
                                    onClick = {
                                        shareAfterExport = false
                                        showExportBackupDialog = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("export_local_backup_button"),
                                ) {
                                    if (isEncryptingBackup) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isEncryptingBackup) "Encrypting..." else "Save to Device",
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                OutlinedButton(
                                    enabled = !isEncryptingBackup,
                                    onClick = {
                                        shareAfterExport = true
                                        showExportBackupDialog = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("share_encrypted_backup_button"),
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share Sheet", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Text(
                                text = "Use Share Sheet to transfer your already-encrypted .vaultx file to external storage, another device, or personal document apps.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Restore Card (available when uninitialized or unlocked)
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Restore Encrypted Backup", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "Select a .vaultx backup file to verify format & SHA-256 integrity, decrypt with its backup password, and merge or replace your vault.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            enabled = !uiState.isBusy,
                            onClick = { openEncryptedBackupLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("select_backup_to_restore_button"),
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Choose .vaultx Backup File")
                        }
                    }
                }

                // CSV Import & Export
                if (isVaultUnlocked) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("CSV Import & Plaintext Export", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "Import CSV files from common password managers with automatic duplicate detection. Plaintext CSV exports require Master Password confirmation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { openCsvImportLauncher.launch(arrayOf("text/*", "text/csv", "application/csv", "*/*")) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("import_csv_button"),
                                ) {
                                    Text("Import CSV", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = {
                                        csvExportAuthError = null
                                        showCsvExportAuthDialog = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("export_csv_button"),
                                ) {
                                    Text("Export CSV", color = MaterialTheme.colorScheme.tertiary, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                // Restore Summary Card
                uiState.restoreSummary?.let { summary ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Restoration Summary (${summary.modeName})", style = MaterialTheme.typography.titleSmall)
                            Text("Added: ${summary.addedCount} · Updated: ${summary.updatedCount} · Skipped: ${summary.skippedCount}", style = MaterialTheme.typography.bodySmall)
                            Text("Folders restored: ${summary.foldersRestored} · Custom categories: ${summary.categoriesRestored}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(48.dp))
            }
        }
    }

    // Dialog: Create Backup Password for Export
    if (showExportBackupDialog) {
        var backupPass by remember { mutableStateOf("") }
        var backupPassConfirm by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showExportBackupDialog = false },
            title = { Text("Set Backup Encryption Password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Use a strong dedicated backup password (min 8 chars). You will need this password to restore on any device.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = backupPass,
                        onValueChange = { backupPass = it },
                        label = { Text("Backup Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = backupPassConfirm,
                        onValueChange = { backupPassConfirm = it },
                        label = { Text("Confirm Backup Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = backupPass.length >= 8 && backupPass == backupPassConfirm,
                    onClick = {
                        val chars = backupPass.toCharArray()
                        backupPass = ""
                        backupPassConfirm = ""
                        showExportBackupDialog = false
                        isEncryptingBackup = true
                        scope.launch {
                            val res = onBuildEncryptedBackup(chars)
                            isEncryptingBackup = false
                            res.onSuccess { json ->
                                if (shareAfterExport) {
                                    runCatching {
                                        val intent = onCreateShareIntent(json)
                                        context.startActivity(Intent.createChooser(intent, "Share Encrypted VAULTX Backup"))
                                    }.onSuccess {
                                        onMarkBackupCompleted()
                                    }.onFailure { err ->
                                        onReportError(err.message ?: "Failed to share encrypted backup.")
                                    }
                                } else {
                                    pendingExportJson = json
                                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                    saveEncryptedBackupLauncher.launch("vaultx_backup_$stamp.vaultx")
                                }
                            }.onFailure { err ->
                                onReportError(err.message ?: "Failed to build encrypted backup.")
                            }
                        }
                    },
                ) {
                    Text(if (shareAfterExport) "Encrypt & Share" else "Encrypt & Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportBackupDialog = false }) { Text("Cancel") }
            },
        )
    }

    // Dialog: Decrypt & Apply Pending Backup Restore
    uiState.pendingBackupPreview?.let { pending ->
        var restorePass by remember { mutableStateOf("") }
        var freshMasterPass by remember { mutableStateOf("") }
        var selectedMode by remember { mutableStateOf(RestoreMode.MERGE) }
        var confirmReplace by remember { mutableStateOf(false) }

        val dateFmt = remember(pending.envelope.exportedAt) {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(pending.envelope.exportedAt))
        }

        AlertDialog(
            onDismissRequest = onClearPendingBackup,
            title = { Text("VAULTX Backup Found") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Format v${pending.envelope.formatVersion} · Exported $dateFmt",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (pending.decryptedSnapshot == null) {
                        OutlinedTextField(
                            value = restorePass,
                            onValueChange = { restorePass = it },
                            label = { Text("Enter Backup Password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        val snap = pending.decryptedSnapshot
                        Text(
                            "Verified Integrity! Contains ${snap.entries.size} entries and ${snap.folders.size} folders.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (!isVaultUnlocked) {
                            OutlinedTextField(
                                value = freshMasterPass,
                                onValueChange = { freshMasterPass = it },
                                label = { Text("Set Device Master Password (min 10 chars)") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            val modes = RestoreMode.entries
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                modes.forEachIndexed { index, mode ->
                                    SegmentedButton(
                                        selected = selectedMode == mode,
                                        onClick = { selectedMode = mode },
                                        shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                                        label = { Text(if (mode == RestoreMode.MERGE) "Merge" else "Replace") },
                                    )
                                }
                            }
                            if (selectedMode == RestoreMode.REPLACE) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = confirmReplace, onCheckedChange = { confirmReplace = it })
                                    Text("Confirm overwriting all current vault entries", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (pending.decryptedSnapshot == null) {
                    TextButton(
                        enabled = !uiState.isBusy && restorePass.isNotEmpty(),
                        onClick = {
                            val chars = restorePass.toCharArray()
                            restorePass = ""
                            onDecryptBackup(chars)
                        },
                    ) { Text(if (uiState.isBusy) "Decrypting..." else "Verify & Decrypt") }
                } else {
                    val canApply = if (!isVaultUnlocked) {
                        freshMasterPass.length >= 10
                    } else {
                        selectedMode == RestoreMode.MERGE || confirmReplace
                    }
                    TextButton(
                        enabled = !uiState.isBusy && canApply,
                        onClick = {
                            val mp = if (!isVaultUnlocked) freshMasterPass.toCharArray() else null
                            freshMasterPass = ""
                            onApplyRestore(selectedMode, mp)
                        },
                    ) { Text(if (uiState.isBusy) "Restoring..." else "Restore Now") }
                }
            },
            dismissButton = {
                TextButton(onClick = onClearPendingBackup) { Text("Cancel") }
            },
        )
    }

    // Dialog: Show Newly Generated Recovery Key after fresh-device restore
    uiState.newlyRestoredRecoveryKey?.let { recKey ->
        AlertDialog(
            onDismissRequest = onDismissRestoredRecoveryKey,
            icon = { Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Save Your New Recovery Key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "A new vault was initialized for this device during restore. Save this Recovery Key offline — without it or your Master Password, this device vault cannot be unlocked.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = recKey,
                            style = VaultMonoTextStyle,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onCopyRecoveryKey(recKey) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Copy", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { saveRecoveryKitLauncher.launch("vaultx-recovery-kit.txt") },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save Kit", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissRestoredRecoveryKey) { Text("Saved Safely") }
            },
        )
    }

    // Dialog: CSV Import Preview with Duplicate Detection
    uiState.csvImportPreview?.let { preview ->
        var skipDuplicates by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = onDismissCsvPreview,
            title = { Text("CSV Import Preview") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Parsed ${preview.candidates.size} valid items from ${preview.totalParsedRows} rows.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "Duplicates detected: ${preview.duplicateCount} · Skipped malformed: ${preview.skippedMalformedRows}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = skipDuplicates, onCheckedChange = { skipDuplicates = it })
                        Text("Skip duplicate entries", style = MaterialTheme.typography.bodySmall)
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            "Warning: Delete the unencrypted CSV source file after importing into VAULTX.",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = preview.candidates.isNotEmpty(),
                    onClick = { onConfirmCsvImport(skipDuplicates) },
                ) { Text("Import Encrypted") }
            },
            dismissButton = {
                TextButton(onClick = onDismissCsvPreview) { Text("Cancel") }
            },
        )
    }

    // Dialog: Plaintext CSV Export Auth + Preview + Security Warning
    if (showCsvExportAuthDialog) {
        var authPw by remember { mutableStateOf("") }
        var acknowledgedPlaintextRisk by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showCsvExportAuthDialog = false },
            title = { Text("Plaintext CSV Export Warning") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Plaintext CSV files are UNENCRYPTED. Anyone who reads the exported file can see all your passwords and API secrets.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                    Text(
                        "Preview: ${uiState.entries.size} entries will be exported.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = authPw,
                        onValueChange = { authPw = it },
                        label = { Text("Re-enter Master Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = acknowledgedPlaintextRisk, onCheckedChange = { acknowledgedPlaintextRisk = it })
                        Text("I accept the plaintext export risk", style = MaterialTheme.typography.bodySmall)
                    }
                    csvExportAuthError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = authPw.isNotEmpty() && acknowledgedPlaintextRisk,
                    onClick = {
                        val chars = authPw.toCharArray()
                        authPw = ""
                        scope.launch {
                            val res = onVerifyPasswordAndBuildCsv(chars)
                            res.onSuccess { csv ->
                                showCsvExportAuthDialog = false
                                csvExportPreviewContent = csv
                                savePlaintextCsvLauncher.launch("vaultx_plaintext_export.csv")
                            }.onFailure { err ->
                                csvExportAuthError = err.message
                            }
                        }
                    },
                ) { Text("Verify & Export CSV") }
            },
            dismissButton = {
                TextButton(onClick = { showCsvExportAuthDialog = false }) { Text("Cancel") }
            },
        )
    }
}
