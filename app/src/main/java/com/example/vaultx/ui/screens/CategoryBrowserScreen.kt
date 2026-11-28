package com.example.vaultx.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.vaultx.domain.model.VaultCategoryItem
import com.example.vaultx.domain.model.VaultFolder
import com.example.vaultx.domain.model.VaultSortOrder
import com.example.vaultx.ui.components.VaultEmptyState
import com.example.vaultx.ui.components.VaultEntryCard
import com.example.vaultx.ui.components.VaultTopBar
import com.example.vaultx.ui.components.categoryIcon
import com.example.vaultx.ui.viewmodel.VaultSearchFilter
import com.example.vaultx.ui.viewmodel.VaultUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryBrowserScreen(
    uiState: VaultUiState,
    onUpdateFilter: ((VaultSearchFilter) -> VaultSearchFilter) -> Unit,
    onOpenEntry: (String) -> Unit,
    onAddEntry: (String?) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onCreateCustomCategory: (String) -> Unit,
    onRenameCustomCategory: (String, String) -> Unit,
    onDeleteCustomCategory: (String) -> Unit,
    onLockNow: () -> Unit,
) {
    val filter = uiState.filter
    val foldersMap = uiState.folders.associateBy { it.id }
    val categoriesMap = uiState.categories.associateBy { it.id }
    val customCategories = remember(uiState.categories) { uiState.categories.filter { it.isCustom } }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    var showSortMenu by remember { mutableStateOf(false) }
    var showFolderManager by remember { mutableStateOf(false) }
    var showCustomCategoryManager by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onAddEntry(filter.categoryId) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("browser_add_fab"),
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
                title = "Vault Browser",
                subtitle = "${uiState.filteredEntries.size} matching items",
                onLockNow = onLockNow,
                centerTitle = false,
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(
                        onClick = { showFolderManager = true },
                        modifier = Modifier.testTag("manage_folders_button"),
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "Manage folders")
                    }
                    Box {
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier.testTag("sort_entries_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort entries")
                        }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            VaultSortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = order.label,
                                            color = if (filter.sortOrder == order) {
                                                MaterialTheme.colorScheme.primary
                                            } else MaterialTheme.colorScheme.onSurface,
                                        )
                                    },
                                    onClick = {
                                        onUpdateFilter { it.copy(sortOrder = order) }
                                        showSortMenu = false
                                    },
                                )
                            }
                        }
                    }
                },
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                OutlinedTextField(
                    value = filter.query,
                    onValueChange = { q -> onUpdateFilter { it.copy(query = q) } },
                    placeholder = { Text("Search titles, usernames, URLs, tags...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search") },
                    singleLine = true,
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .testTag("vault_search_input"),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Category strip (all 12 built-in + custom + manage custom)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = filter.categoryId == null && filter.categoryIds.isEmpty(),
                        onClick = { onUpdateFilter { it.copy(categoryId = null, categoryIds = emptySet()) } },
                        label = { Text("All (${uiState.entries.size})") },
                    )
                }
                items(uiState.categories, key = { it.id }) { cat ->
                    val isSelected = filter.categoryId == cat.id || cat.id in filter.categoryIds
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            onUpdateFilter {
                                it.copy(
                                    categoryId = if (it.categoryId == cat.id && it.categoryIds.isEmpty()) null else cat.id,
                                    categoryIds = emptySet(),
                                )
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = categoryIcon(cat.id),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text("${cat.name} (${cat.entryCount})") },
                    )
                }
                item {
                    OutlinedButton(
                        onClick = { showCustomCategoryManager = true },
                        modifier = Modifier.testTag("new_custom_category_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (customCategories.isEmpty()) "Custom" else "Manage Custom")
                    }
                }
            }

            // Folder, Favorites & Tag quick filters
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                FilterChip(
                    selected = filter.favoritesOnly,
                    onClick = { onUpdateFilter { it.copy(favoritesOnly = !it.favoritesOnly) } },
                    leadingIcon = { Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Favorites") },
                )
                uiState.folders.forEach { folder ->
                    FilterChip(
                        selected = filter.folderId == folder.id,
                        onClick = {
                            onUpdateFilter {
                                it.copy(folderId = if (it.folderId == folder.id) null else folder.id)
                            }
                        },
                        leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(folder.name) },
                    )
                }
                uiState.allTags.forEach { tag ->
                    FilterChip(
                        selected = filter.tag == tag,
                        onClick = {
                            onUpdateFilter { it.copy(tag = if (it.tag == tag) null else tag) }
                        },
                        label = { Text("#$tag") },
                    )
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize(),
            ) {
                if (uiState.filteredEntries.isEmpty()) {
                    item {
                        Box(modifier = Modifier.widthIn(max = 680.dp)) {
                            VaultEmptyState(
                                icon = Icons.Rounded.Search,
                                title = "No Matching Items",
                                description = "Adjust your search or category/folder filters, or add a new item.",
                                actionLabel = "Add Entry",
                                onAction = { onAddEntry(filter.categoryId) },
                            )
                        }
                    }
                } else {
                    items(uiState.filteredEntries, key = { it.id }) { entry ->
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
                item { Spacer(modifier = Modifier.height(80.dp)) }
            }
        }
    }

    if (showFolderManager) {
        FolderManagementDialog(
            folders = uiState.folders,
            onCreateFolder = onCreateFolder,
            onRenameFolder = onRenameFolder,
            onDeleteFolder = onDeleteFolder,
            onDismiss = { showFolderManager = false },
        )
    }

    if (showCustomCategoryManager) {
        CustomCategoryManagementDialog(
            customCategories = customCategories,
            onCreateCategory = onCreateCustomCategory,
            onRenameCategory = onRenameCustomCategory,
            onDeleteCategory = onDeleteCustomCategory,
            onDismiss = { showCustomCategoryManager = false },
        )
    }
}

@Composable
private fun CustomCategoryManagementDialog(
    customCategories: List<VaultCategoryItem>,
    onCreateCategory: (String) -> Unit,
    onRenameCategory: (String, String) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var catName by remember { mutableStateOf("") }
    var renamingCategory by remember { mutableStateOf<VaultCategoryItem?>(null) }
    var renameText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Categories") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Deleting a custom category moves its items to Custom and never deletes entries.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = catName,
                        onValueChange = { catName = it },
                        label = { Text("New category name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        enabled = catName.isNotBlank(),
                        onClick = {
                            onCreateCategory(catName)
                            catName = ""
                        },
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Create category")
                    }
                }
                if (customCategories.isEmpty()) {
                    Text(
                        "No custom categories yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    customCategories.forEach { cat ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Rounded.Category, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    "${cat.name} (${cat.entryCount})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        renamingCategory = cat
                                        renameText = cat.name
                                    },
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Rename category", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteCategory(cat.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete category", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (catName.isNotBlank()) {
                        onCreateCategory(catName)
                    }
                    onDismiss()
                },
            ) {
                Text(if (catName.isNotBlank()) "Create & Done" else "Done")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )

    renamingCategory?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingCategory = null },
            title = { Text("Rename Custom Category") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = renameText.isNotBlank(),
                    onClick = {
                        onRenameCategory(target.id, renameText)
                        renamingCategory = null
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingCategory = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun FolderManagementDialog(
    folders: List<VaultFolder>,
    onCreateFolder: (String) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var newFolderName by remember { mutableStateOf("") }
    var renamingFolder by remember { mutableStateOf<VaultFolder?>(null) }
    var renameText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manage Folders") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Deleting a folder moves its items to Unfiled and never deletes entries.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        label = { Text("New folder name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        enabled = newFolderName.isNotBlank(),
                        onClick = {
                            onCreateFolder(newFolderName)
                            newFolderName = ""
                        },
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Create folder")
                    }
                }
                if (folders.isEmpty()) {
                    Text(
                        "No folders created yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    folders.forEach { folder ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(folder.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        renamingFolder = folder
                                        renameText = folder.name
                                    },
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Rename folder", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteFolder(folder.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete folder", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )

    renamingFolder?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingFolder = null },
            title = { Text("Rename Folder") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = renameText.isNotBlank(),
                    onClick = {
                        onRenameFolder(target.id, renameText)
                        renamingFolder = null
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingFolder = null }) { Text("Cancel") }
            },
        )
    }
}
