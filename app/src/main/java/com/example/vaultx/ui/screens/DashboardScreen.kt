package com.example.vaultx.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.vaultx.domain.model.BuiltInCategory
import com.example.vaultx.ui.components.VaultEmptyState
import com.example.vaultx.ui.components.VaultEntryCard
import com.example.vaultx.ui.components.VaultTopBar
import com.example.vaultx.ui.viewmodel.VaultUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    uiState: VaultUiState,
    onAddEntry: (String?) -> Unit,
    onOpenEntry: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenCategories: (Set<String>) -> Unit,
    onOpenGenerator: () -> Unit,
    onOpenSecurityCenter: () -> Unit,
    onOpenBackupRestore: () -> Unit,
    onOpenSettings: () -> Unit,
    onLockNow: () -> Unit,
) {
    val summary = uiState.dashboard
    val report = uiState.securityReport
    val foldersMap = uiState.folders.associateBy { it.id }
    val categoriesMap = uiState.categories.associateBy { it.id }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    var recentTabIndex by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onAddEntry(null) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("dashboard_add_fab"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add Vault Entry")
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
        ) {
            VaultTopBar(
                title = "VAULTX",
                subtitle = "${summary.totalItems} encrypted items",
                onLockNow = onLockNow,
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("dashboard_settings_button"),
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                },
            )

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Column(modifier = Modifier.widthIn(max = 680.dp)) {
                    // Hero Security Posture Card
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .clickable(onClick = onOpenSecurityCenter)
                            .testTag("dashboard_security_card"),
                    ) {
                        Box(
                            modifier = Modifier.background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                        MaterialTheme.colorScheme.surfaceContainerLow,
                                    ),
                                ),
                            ),
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Shield,
                                                contentDescription = "Security score",
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text("Security Overview", style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = "AES-256-GCM · Offline-First",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${report?.overallScore ?: 100}%",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                LinearProgressIndicator(
                                    progress = { (report?.overallScore ?: 100) / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                val weakCount = report?.weakPasswords?.size ?: 0
                                val reusedCount = report?.reusedPasswordGroups?.size ?: 0
                                Text(
                                    text = if (weakCount == 0 && reusedCount == 0) {
                                        "No weak or reused passwords detected locally."
                                    } else {
                                        "$weakCount weak · $reusedCount reused groups — tap to inspect"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Asymmetric Metrics Grid
            item {
                Column(modifier = Modifier.widthIn(max = 680.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        DashboardMetricTile(
                            title = "Total Saved",
                            count = summary.totalItems,
                            icon = Icons.Rounded.Shield,
                            onClick = { onOpenCategories(emptySet()) },
                            modifier = Modifier.weight(1.2f),
                        )
                        DashboardMetricTile(
                            title = "Passwords",
                            count = summary.passwordCount,
                            icon = Icons.Rounded.Password,
                            onClick = {
                                onOpenCategories(
                                    setOf(
                                        BuiltInCategory.LOGINS.id,
                                        BuiltInCategory.EMAIL_ACCOUNTS.id,
                                        BuiltInCategory.WIFI_CREDENTIALS.id,
                                    ),
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        DashboardMetricTile(
                            title = "Notes",
                            count = summary.secureNoteCount,
                            icon = Icons.Rounded.Description,
                            onClick = { onOpenCategories(setOf(BuiltInCategory.SECURE_NOTES.id)) },
                            modifier = Modifier.weight(1f),
                        )
                        DashboardMetricTile(
                            title = "API Keys",
                            count = summary.apiKeyCount,
                            icon = Icons.Rounded.Key,
                            onClick = { onOpenCategories(setOf(BuiltInCategory.API_KEYS.id)) },
                            modifier = Modifier.weight(1f),
                        )
                        DashboardMetricTile(
                            title = "2FA / Codes",
                            count = summary.recoveryCodeCount,
                            icon = Icons.Rounded.VerifiedUser,
                            onClick = {
                                onOpenCategories(
                                    setOf(
                                        BuiltInCategory.BACKUP_CODES.id,
                                        BuiltInCategory.TWO_FACTOR_SECRETS.id,
                                    ),
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Quick Actions
            item {
                Column(modifier = Modifier.widthIn(max = 680.dp)) {
                    Text("Quick Actions", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        QuickActionPill(
                            label = "New Entry",
                            icon = Icons.Rounded.Add,
                            highlighted = true,
                            onClick = { onAddEntry(null) },
                            testTag = "quick_add_entry",
                        )
                        QuickActionPill(
                            label = "Generator",
                            icon = Icons.Rounded.Password,
                            onClick = onOpenGenerator,
                            testTag = "quick_generator",
                        )
                        QuickActionPill(
                            label = "Audit",
                            icon = Icons.Rounded.Security,
                            onClick = onOpenSecurityCenter,
                            testTag = "quick_security_center",
                        )
                        QuickActionPill(
                            label = "Backup",
                            icon = Icons.Rounded.Backup,
                            onClick = onOpenBackupRestore,
                            testTag = "quick_backup",
                        )
                        QuickActionPill(
                            label = "Lock",
                            icon = Icons.Rounded.Lock,
                            onClick = onLockNow,
                            testTag = "quick_lock",
                        )
                    }
                }
            }

            if (summary.totalItems == 0) {
                item {
                    Box(modifier = Modifier.widthIn(max = 680.dp)) {
                        VaultEmptyState(
                            icon = Icons.Rounded.Lock,
                            title = "Your Vault Is Empty",
                            description = "Add your first website login, API key, 2FA recovery code, or encrypted note.",
                            actionLabel = "Add First Entry",
                            onAction = { onAddEntry(BuiltInCategory.LOGINS.id) },
                        )
                    }
                }
            } else {
                if (summary.favorites.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Favorites", count = summary.favorites.size)
                    }
                    items(summary.favorites.take(5), key = { "fav_${it.id}" }) { entry ->
                        Box(modifier = Modifier.widthIn(max = 680.dp)) {
                            VaultEntryCard(
                                entry = entry,
                                categoryLabel = categoriesMap[entry.categoryId]?.name ?: "Item",
                                folderName = entry.folderId?.let { foldersMap[it]?.name },
                                onClick = { onOpenEntry(entry.id) },
                                onToggleFavorite = { onToggleFavorite(entry.id) },
                            )
                        }
                    }
                }

                val recentEntries = if (recentTabIndex == 0) summary.recentlyAccessed else summary.recentlyAdded
                if (summary.recentlyAccessed.isNotEmpty() || summary.recentlyAdded.isNotEmpty()) {
                    item {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .widthIn(max = 680.dp)
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Recent Activity", style = MaterialTheme.typography.titleMedium)
                                TextButton(onClick = { onOpenCategories(emptySet()) }) {
                                    Text("View All (${summary.totalItems})", maxLines = 1, softWrap = false)
                                }
                            }
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                val recentTabs = listOf("Recently Accessed", "Recently Added")
                                recentTabs.forEachIndexed { index, label ->
                                    SegmentedButton(
                                        selected = recentTabIndex == index,
                                        onClick = { recentTabIndex = index },
                                        shape = SegmentedButtonDefaults.itemShape(index = index, count = recentTabs.size),
                                        label = { Text(label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                                    )
                                }
                            }
                        }
                    }
                    items(recentEntries.take(3), key = { "recent_${recentTabIndex}_${it.id}" }) { entry ->
                        Box(modifier = Modifier.widthIn(max = 680.dp)) {
                            VaultEntryCard(
                                entry = entry,
                                categoryLabel = categoriesMap[entry.categoryId]?.name ?: "Item",
                                folderName = entry.folderId?.let { foldersMap[it]?.name },
                                onClick = { onOpenEntry(entry.id) },
                                onToggleFavorite = { onToggleFavorite(entry.id) },
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(80.dp)) }
        }
        }
    }
}

@Composable
private fun DashboardMetricTile(
    title: String,
    count: Int,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun QuickActionPill(
    label: String,
    icon: ImageVector,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (highlighted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .widthIn(max = 680.dp)
            .fillMaxWidth()
            .padding(top = 6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = "$count items",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
