package com.example.vaultx.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.vaultx.domain.model.RecommendationSeverity
import com.example.vaultx.domain.model.SecurityAuditReport
import com.example.vaultx.domain.model.VaultEntry
import com.example.vaultx.ui.components.VaultTopBar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurityCenterScreen(
    report: SecurityAuditReport?,
    onOpenEntry: (String) -> Unit,
    onOpenBackupRestore: () -> Unit,
    onBack: (() -> Unit)? = null,
    onLockNow: () -> Unit,
) {
    if (onBack != null) BackHandler(onBack = onBack)
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
    ) {
        VaultTopBar(
            title = "Security Center",
            subtitle = "100% On-Device Local Analysis",
            onNavigateBack = onBack,
            onLockNow = onLockNow,
            scrollBehavior = scrollBehavior,
        )

        if (report == null) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Text("Unlock vault to analyze security posture.")
            }
            return
        }

        val lastBackupFormatted = rememberBackupDate(report.lastBackupTimestamp)

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Column(modifier = Modifier.widthIn(max = 680.dp)) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text("Vault Health Score", style = MaterialTheme.typography.titleLarge)
                                        Text(report.encryptionStatus, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Text(
                                    text = "${report.overallScore}%",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("security_score_value"),
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            LinearProgressIndicator(
                                progress = { report.overallScore / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(CircleShape),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Lock State: ${report.vaultLockStatus}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Last Encrypted Backup: $lastBackupFormatted", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Audit Breakdown Counts
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.widthIn(max = 680.dp),
                ) {
                    Text("Local Password Diagnostics", style = MaterialTheme.typography.titleMedium)
                    AuditCategorySection(
                        title = "Weak Passwords",
                        entries = report.weakPasswords,
                        emptyMessage = "All analyzed passwords meet strong entropy thresholds.",
                        onOpenEntry = onOpenEntry,
                    )
                    AuditCategorySection(
                        title = "Empty Passwords",
                        entries = report.emptyPasswords,
                        emptyMessage = "No password entries are missing credentials.",
                        onOpenEntry = onOpenEntry,
                    )
                    AuditGroupSection(
                        title = "Reused Passwords",
                        groups = report.reusedPasswordGroups,
                        emptyMessage = "Every credential uses a unique password.",
                        onOpenEntry = onOpenEntry,
                    )
                    AuditGroupSection(
                        title = "Duplicate Credentials",
                        groups = report.duplicateCredentials,
                        emptyMessage = "No duplicate website + username + password combinations.",
                        onOpenEntry = onOpenEntry,
                    )
                }
            }

            // Recommendations
            if (report.recommendations.isNotEmpty()) {
                item {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.widthIn(max = 680.dp),
                    ) {
                        Text("Recommendations", style = MaterialTheme.typography.titleMedium)
                        report.recommendations.forEach { rec ->
                            val tint = when (rec.severity) {
                                RecommendationSeverity.HIGH -> MaterialTheme.colorScheme.error
                                RecommendationSeverity.MEDIUM -> MaterialTheme.colorScheme.tertiary
                                RecommendationSeverity.LOW -> MaterialTheme.colorScheme.primary
                            }
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (rec.id == "rec_backup") onOpenBackupRestore()
                                    },
                            ) {
                                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(rec.title, style = MaterialTheme.typography.titleSmall)
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(rec.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Box(modifier = Modifier.widthIn(max = 680.dp)) {
                    Text(
                        text = "Note: All security checks run strictly offline on your device. VAULTX never transmits passwords to external breach-check APIs.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(64.dp)) }
        }
    }
}

@Composable
private fun AuditCategorySection(
    title: String,
    entries: List<VaultEntry>,
    emptyMessage: String,
    onOpenEntry: (String) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (entries.isEmpty()) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = if (entries.isEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(title, style = MaterialTheme.typography.titleSmall)
                }
                Text(
                    text = entries.size.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (entries.isEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
            if (entries.isEmpty()) {
                Text(emptyMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                entries.forEach { entry ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenEntry(entry.id) }
                            .padding(vertical = 4.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.payload.title, style = MaterialTheme.typography.bodyMedium)
                            Text(entry.primarySubtitle(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Open item")
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditGroupSection(
    title: String,
    groups: List<List<VaultEntry>>,
    emptyMessage: String,
    onOpenEntry: (String) -> Unit,
) {
    AuditCategorySection(
        title = title,
        entries = groups.flatten(),
        emptyMessage = emptyMessage,
        onOpenEntry = onOpenEntry,
    )
}

@Composable
private fun rememberBackupDate(timestamp: Long?): String {
    if (timestamp == null) return "Never backed up"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(timestamp))
}
