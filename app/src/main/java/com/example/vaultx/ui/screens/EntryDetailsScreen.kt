package com.example.vaultx.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.VaultMonoTextStyle
import com.example.vaultx.crypto.PasswordGenerator
import com.example.vaultx.domain.model.BuiltInCategory
import com.example.vaultx.domain.model.VaultEntry
import com.example.vaultx.domain.model.VaultFolder
import com.example.vaultx.ui.components.SmallMetaPill
import com.example.vaultx.ui.components.StrengthMeterBar
import com.example.vaultx.ui.components.VaultTopBar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EntryDetailsScreen(
    entry: VaultEntry?,
    categoryName: String,
    folders: List<VaultFolder>,
    onTouchAccessed: (String) -> Unit,
    onCopy: (label: String, value: String, isSecret: Boolean) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onMoveToFolder: (String, String?) -> Unit,
    onEdit: (String) -> Unit,
    onDuplicate: (VaultEntry) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit,
    onLockNow: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    if (entry == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            VaultTopBar(title = "Entry Not Found", onNavigateBack = onBack, onLockNow = onLockNow)
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Text("This item may have been deleted.")
            }
        }
        return
    }

    LaunchedEffect(entry.id) {
        onTouchAccessed(entry.id)
    }

    var revealSecrets by remember(entry.id) { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showDuplicateConfirm by remember { mutableStateOf(false) }
    var showMoveFolderDialog by remember { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val p = entry.payload
    val currentFolderName = folders.firstOrNull { it.id == entry.folderId }?.name

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
    ) {
        VaultTopBar(
            title = p.title.ifBlank { "Untitled" },
            subtitle = categoryName,
            onNavigateBack = onBack,
            onLockNow = onLockNow,
            centerTitle = false,
            scrollBehavior = scrollBehavior,
            actions = {
                IconButton(
                    onClick = { onToggleFavorite(entry.id) },
                    modifier = Modifier.testTag("details_favorite_button"),
                ) {
                    Icon(
                        imageVector = if (entry.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = "Favorite",
                        tint = if (entry.isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = { onEdit(entry.id) },
                    modifier = Modifier.testTag("details_edit_button"),
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit entry")
                }
            },
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.widthIn(max = 640.dp),
            ) {
                // Metadata & Folder chips
                if (!currentFolderName.isNullOrBlank() || p.tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!currentFolderName.isNullOrBlank()) {
                            SmallMetaPill("Folder: $currentFolderName")
                        }
                        p.tags.forEach { tag -> SmallMetaPill("#$tag") }
                    }
                }

                // TOTP Storage Disclaimer
                if (entry.categoryId == BuiltInCategory.TWO_FACTOR_SECRETS.id || p.totpSecret.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "TOTP Storage Only: VAULTX stores 2FA secrets & recovery parameters safely without generating live OTP codes.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                // Primary Credentials Fields
                if (p.websiteName.isNotBlank()) DetailFieldCard("Website / Service", p.websiteName, isSecret = false, revealed = true, onRevealToggle = {}, onCopy = { onCopy("Website", p.websiteName, false) })
                if (p.websiteUrl.isNotBlank()) {
                    DetailFieldCard(
                        label = "Website URL",
                        value = p.websiteUrl,
                        isSecret = false,
                        revealed = true,
                        onRevealToggle = {},
                        onCopy = { onCopy("URL", p.websiteUrl, false) },
                        trailingExtra = {
                            val normalizedUrl = normalizeSafeHttpUrl(p.websiteUrl)
                            if (normalizedUrl != null) {
                                IconButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalizedUrl)))
                                        }
                                    },
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open website")
                                }
                            }
                        },
                    )
                }
                if (p.username.isNotBlank()) DetailFieldCard("Username", p.username, isSecret = false, revealed = true, onRevealToggle = {}, onCopy = { onCopy("Username", p.username, false) })
                if (p.email.isNotBlank()) DetailFieldCard("Email", p.email, isSecret = false, revealed = true, onRevealToggle = {}, onCopy = { onCopy("Email", p.email, false) })

                if (p.password.isNotBlank()) {
                    DetailFieldCard(
                        label = "Password",
                        value = p.password,
                        isSecret = true,
                        revealed = revealSecrets,
                        onRevealToggle = { revealSecrets = !revealSecrets },
                        onCopy = { onCopy("Password", p.password, true) },
                    )
                    StrengthMeterBar(PasswordGenerator.analyzeStrength(p.password))
                }

                // API Key Fields
                if (p.apiProvider.isNotBlank()) DetailFieldCard("API Provider", p.apiProvider, false, true, {}, { onCopy("Provider", p.apiProvider, false) })
                if (p.keyName.isNotBlank()) DetailFieldCard("Key Name", p.keyName, false, true, {}, { onCopy("Key Name", p.keyName, false) })
                if (p.secretKey.isNotBlank()) DetailFieldCard("Secret Key / Token", p.secretKey, true, revealSecrets, { revealSecrets = !revealSecrets }, { onCopy("API Secret", p.secretKey, true) })
                if (p.apiEndpoint.isNotBlank()) DetailFieldCard("API Endpoint", p.apiEndpoint, false, true, {}, { onCopy("Endpoint", p.apiEndpoint, false) })
                if (p.projectId.isNotBlank()) DetailFieldCard("Project ID", p.projectId, false, true, {}, { onCopy("Project ID", p.projectId, false) })
                if (p.environment.isNotBlank()) DetailFieldCard("Environment", p.environment, false, true, {}, { onCopy("Environment", p.environment, false) })

                // TOTP & Backup/Recovery Codes
                if (p.totpIssuer.isNotBlank()) DetailFieldCard("TOTP Issuer", p.totpIssuer, false, true, {}, { onCopy("Issuer", p.totpIssuer, false) })
                if (p.totpAccountName.isNotBlank()) DetailFieldCard("TOTP Account", p.totpAccountName, false, true, {}, { onCopy("Account", p.totpAccountName, false) })
                if (p.totpSecret.isNotBlank()) {
                    DetailFieldCard("TOTP Secret", p.totpSecret, true, revealSecrets, { revealSecrets = !revealSecrets }, { onCopy("TOTP Secret", p.totpSecret, true) })
                    DetailFieldCard("TOTP Parameters", "${p.totpAlgorithm} · ${p.totpDigits} digits · ${p.totpPeriod}s", false, true, {}, {})
                }
                if (p.backupCodes.isNotEmpty()) {
                    DetailFieldCard("Backup Codes", p.backupCodes.joinToString("\n"), true, revealSecrets, { revealSecrets = !revealSecrets }, { onCopy("Backup Codes", p.backupCodes.joinToString("\n"), true) })
                }
                if (p.recoveryCodes.isNotEmpty()) {
                    DetailFieldCard("Recovery Codes", p.recoveryCodes.joinToString("\n"), true, revealSecrets, { revealSecrets = !revealSecrets }, { onCopy("Recovery Codes", p.recoveryCodes.joinToString("\n"), true) })
                }

                // Wi-Fi
                if (p.wifiSsid.isNotBlank()) DetailFieldCard("Wi-Fi SSID (${p.wifiSecurityType})", p.wifiSsid, false, true, {}, { onCopy("SSID", p.wifiSsid, false) })
                if (p.wifiPassword.isNotBlank()) DetailFieldCard("Wi-Fi Password", p.wifiPassword, true, revealSecrets, { revealSecrets = !revealSecrets }, { onCopy("Wi-Fi Password", p.wifiPassword, true) })

                // SSH
                if (p.sshHost.isNotBlank()) DetailFieldCard("SSH Host", p.sshHost, false, true, {}, { onCopy("SSH Host", p.sshHost, false) })
                if (p.sshUsername.isNotBlank()) DetailFieldCard("SSH Username", p.sshUsername, false, true, {}, { onCopy("SSH User", p.sshUsername, false) })
                if (p.sshPublicKey.isNotBlank()) DetailFieldCard("SSH Public Key", p.sshPublicKey, false, true, {}, { onCopy("Public Key", p.sshPublicKey, false) })
                if (p.sshPrivateKey.isNotBlank()) DetailFieldCard("SSH Private Key", p.sshPrivateKey, true, revealSecrets, { revealSecrets = !revealSecrets }, { onCopy("Private Key", p.sshPrivateKey, true) })
                if (p.sshPassphrase.isNotBlank()) DetailFieldCard("SSH Passphrase", p.sshPassphrase, true, revealSecrets, { revealSecrets = !revealSecrets }, { onCopy("SSH Passphrase", p.sshPassphrase, true) })

                // License
                if (p.softwareName.isNotBlank()) DetailFieldCard("Software", p.softwareName, false, true, {}, { onCopy("Software", p.softwareName, false) })
                if (p.licenseKey.isNotBlank()) DetailFieldCard("License Key", p.licenseKey, true, revealSecrets, { revealSecrets = !revealSecrets }, { onCopy("License Key", p.licenseKey, true) })
                if (p.licensedTo.isNotBlank()) DetailFieldCard("Licensed To", p.licensedTo, false, true, {}, { onCopy("Licensed To", p.licensedTo, false) })
                if (p.expirationDate.isNotBlank()) DetailFieldCard("Expiration", p.expirationDate, false, true, {}, {})

                // Payment
                if (p.cardholderName.isNotBlank()) DetailFieldCard("Cardholder", p.cardholderName, false, true, {}, { onCopy("Cardholder", p.cardholderName, false) })
                if (p.cardNumber.isNotBlank()) DetailFieldCard("Card Number", p.cardNumber, true, revealSecrets, { revealSecrets = !revealSecrets }, { onCopy("Card Number", p.cardNumber, true) })
                if (p.expiryDate.isNotBlank()) DetailFieldCard("Expiry Date", p.expiryDate, false, true, {}, { onCopy("Expiry", p.expiryDate, false) })
                if (p.cvv.isNotBlank()) DetailFieldCard("CVV", p.cvv, true, revealSecrets, { revealSecrets = !revealSecrets }, { onCopy("CVV", p.cvv, true) })

                // Identity
                if (p.fullName.isNotBlank()) DetailFieldCard("Full Name", p.fullName, false, true, {}, { onCopy("Name", p.fullName, false) })
                if (p.idType.isNotBlank()) DetailFieldCard("Document Type", p.idType, false, true, {}, {})
                if (p.idNumber.isNotBlank()) DetailFieldCard("Document Number", p.idNumber, true, revealSecrets, { revealSecrets = !revealSecrets }, { onCopy("ID Number", p.idNumber, true) })
                if (p.phone.isNotBlank()) DetailFieldCard("Phone", p.phone, false, true, {}, { onCopy("Phone", p.phone, false) })
                if (p.address.isNotBlank()) DetailFieldCard("Address", p.address, false, true, {}, { onCopy("Address", p.address, false) })

                // Secure Note & Notes
                if (p.noteContent.isNotBlank()) DetailFieldCard("Encrypted Note", p.noteContent, false, true, {}, { onCopy("Note", p.noteContent, true) })
                if (p.notes.isNotBlank()) DetailFieldCard("Notes", p.notes, false, true, {}, { onCopy("Notes", p.notes, true) })

                // Custom Fields
                p.customFields.forEach { cf ->
                    DetailFieldCard(
                        label = cf.label.ifBlank { "Custom Field" },
                        value = cf.value,
                        isSecret = cf.isSecret,
                        revealed = if (cf.isSecret) revealSecrets else true,
                        onRevealToggle = { revealSecrets = !revealSecrets },
                        onCopy = { onCopy(cf.label, cf.value, cf.isSecret) },
                    )
                }

                // Actions Bar
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        onClick = { showMoveFolderDialog = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Move Folder", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { showDuplicateConfirm = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("details_duplicate_button"),
                    ) {
                        Icon(Icons.Rounded.FileCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Duplicate", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("details_delete_button"),
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Delete Entry", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                }

                // Audit Timestamps
                val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
                Text(
                    text = "Created: ${fmt.format(Date(entry.createdAt))} · Modified: ${fmt.format(Date(entry.updatedAt))} · Key v${entry.keyVersion}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(64.dp))
            }
        }
    }

    if (showDuplicateConfirm) {
        AlertDialog(
            onDismissRequest = { showDuplicateConfirm = false },
            title = { Text("Duplicate Entry?") },
            text = {
                Text("Create a separate copy of \"${p.title.ifBlank { "this entry" }}\" in your local vault?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDuplicateConfirm = false
                        onDuplicate(entry)
                    },
                    modifier = Modifier.testTag("confirm_duplicate_button"),
                ) {
                    Text("Duplicate")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDuplicateConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Entry?") },
            text = { Text("This encrypted entry will be permanently removed from your local vault.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(entry.id)
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showMoveFolderDialog) {
        AlertDialog(
            onDismissRequest = { showMoveFolderDialog = false },
            title = { Text("Move to Folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            onMoveToFolder(entry.id, null)
                            showMoveFolderDialog = false
                        },
                    ) {
                        Text("Unfiled (No Folder)")
                    }
                    folders.forEach { folder ->
                        TextButton(
                            onClick = {
                                onMoveToFolder(entry.id, folder.id)
                                showMoveFolderDialog = false
                            },
                        ) {
                            Text(folder.name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMoveFolderDialog = false }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun DetailFieldCard(
    label: String,
    value: String,
    isSecret: Boolean,
    revealed: Boolean,
    onRevealToggle: () -> Unit,
    onCopy: () -> Unit,
    trailingExtra: @Composable () -> Unit = {},
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isSecret && !revealed) "••••••••••••••••" else value,
                    style = if (isSecret) VaultMonoTextStyle else MaterialTheme.typography.bodyLarge,
                )
            }
            trailingExtra()
            if (isSecret) {
                IconButton(onClick = onRevealToggle) {
                    Icon(
                        imageVector = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (revealed) "Hide secret" else "Reveal secret",
                    )
                }
            }
            if (value.isNotBlank()) {
                IconButton(onClick = onCopy) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy $label")
                }
            }
        }
    }
}

private fun normalizeSafeHttpUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return null
    val candidate = if (trimmed.startsWith("https://", ignoreCase = true) ||
        trimmed.startsWith("http://", ignoreCase = true)
    ) {
        trimmed
    } else if (!trimmed.contains(":")) {
        "https://$trimmed"
    } else {
        return null
    }
    return candidate
}
