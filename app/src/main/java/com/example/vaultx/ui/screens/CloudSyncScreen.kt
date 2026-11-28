package com.example.vaultx.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.vaultx.data.local.VaultSettings
import com.example.vaultx.domain.model.SyncStatusInfo
import com.example.vaultx.ui.components.VaultTopBar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CloudSyncScreen(
    settings: VaultSettings,
    syncStatus: SyncStatusInfo,
    onSaveConfig: (enabled: Boolean, endpointUrl: String, authHeader: String, intervalHours: Int) -> Unit,
    onManualSync: () -> Unit,
    onBack: () -> Unit,
    onLockNow: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var enabled by remember(settings.syncEnabled) { mutableStateOf(settings.syncEnabled) }
    var endpointUrl by remember(settings.syncEndpointUrl) { mutableStateOf(settings.syncEndpointUrl) }
    var authHeader by remember(settings.syncAuthHeader) { mutableStateOf(settings.syncAuthHeader) }
    var intervalHours by remember(settings.syncIntervalHours) { mutableIntStateOf(settings.syncIntervalHours) }

    Column(modifier = Modifier.fillMaxSize()) {
        VaultTopBar(
            title = "Zero-Knowledge Sync",
            subtitle = "Optional Client-Encrypted Sync",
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
                modifier = Modifier.widthIn(max = 620.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Icon(
                            imageVector = if (syncStatus.syncEnabled) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = if (syncStatus.syncEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable Zero-Knowledge Sync", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "All payloads are encrypted client-side with an HKDF subkey + AES-256-GCM before upload. VAULTX runs 100% offline when disabled.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { enabled = it },
                            modifier = Modifier.testTag("sync_enable_switch"),
                        )
                    }
                }

                OutlinedTextField(
                    value = endpointUrl,
                    onValueChange = { endpointUrl = it },
                    label = { Text("HTTPS WebDAV / Vault Object URL") },
                    placeholder = { Text("https://your-server.example/vaultx/vault.json") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sync_endpoint_input"),
                )

                OutlinedTextField(
                    value = authHeader,
                    onValueChange = { authHeader = it },
                    label = { Text("Authorization Header (optional Bearer/Basic)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Background Sync Interval (WorkManager)", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1, 6, 12, 24).forEach { hrs ->
                                OutlinedButton(
                                    onClick = { intervalHours = hrs },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(if (intervalHours == hrs) "✓ ${hrs}h" else "${hrs}h")
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = { onSaveConfig(enabled, endpointUrl, authHeader, intervalHours) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_sync_config_button"),
                ) {
                    Text("Save Sync Settings")
                }

                if (settings.syncEnabled && settings.syncEndpointUrl.startsWith("https://")) {
                    OutlinedButton(
                        enabled = !syncStatus.isSyncing,
                        onClick = onManualSync,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("manual_sync_now_button"),
                    ) {
                        if (syncStatus.isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Syncing Encrypted Snapshot...")
                        } else {
                            Icon(Icons.Rounded.Sync, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sync Now")
                        }
                    }
                }

                // Telemetry-free Sync Status
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Device & Version Status", style = MaterialTheme.typography.titleSmall)
                        Text("Device ID: ${syncStatus.deviceId.ifBlank { "Pending" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Remote Sync Version: v${syncStatus.lastServerVersion}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val lastSyncText = syncStatus.lastSyncTimestamp?.let {
                            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(it))
                        } ?: "Never"
                        Text("Last Sync: $lastSyncText", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        syncStatus.lastResultMessage?.let {
                            Text("Status: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        syncStatus.lastError?.let {
                            Text("Error: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}
