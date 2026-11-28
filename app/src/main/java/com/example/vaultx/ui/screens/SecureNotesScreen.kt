package com.example.vaultx.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.example.vaultx.domain.model.BuiltInCategory
import com.example.vaultx.domain.model.VaultEntry
import com.example.vaultx.domain.model.VaultFolder
import com.example.vaultx.ui.components.VaultEmptyState
import com.example.vaultx.ui.components.VaultEntryCard
import com.example.vaultx.ui.components.VaultTopBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecureNotesScreen(
    allEntries: List<VaultEntry>,
    folders: List<VaultFolder>,
    onOpenNote: (String) -> Unit,
    onCreateNote: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onBack: (() -> Unit)? = null,
    onLockNow: () -> Unit,
) {
    if (onBack != null) BackHandler(onBack = onBack)

    var query by remember { mutableStateOf("") }
    val foldersMap = folders.associateBy { it.id }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    val notes = remember(allEntries, query) {
        val q = query.trim().lowercase()
        allEntries
            .filter { it.categoryId == BuiltInCategory.SECURE_NOTES.id }
            .filter { entry ->
                q.isEmpty() ||
                    entry.payload.title.lowercase().contains(q) ||
                    entry.payload.tags.any { it.lowercase().contains(q) } ||
                    entry.payload.noteContent.lowercase().contains(q)
            }
            .sortedByDescending { it.updatedAt }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            VaultTopBar(
                title = "Secure Notes",
                subtitle = "${notes.size} encrypted notes",
                onNavigateBack = onBack,
                onLockNow = onLockNow,
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreateNote,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_secure_note_fab"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add Secure Note")
            }
        },
    ) { innerPadding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search encrypted notes & tags...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search notes") },
                singleLine = true,
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize(),
            ) {
                if (notes.isEmpty()) {
                    item {
                        Box(modifier = Modifier.widthIn(max = 680.dp)) {
                            VaultEmptyState(
                                icon = Icons.Rounded.Description,
                                title = "No Secure Notes Yet",
                                description = "Store private keys, confidential memos, recovery instructions, and custom fields encrypted with AES-256-GCM.",
                                actionLabel = "Create Secure Note",
                                onAction = onCreateNote,
                            )
                        }
                    }
                } else {
                    items(notes, key = { it.id }) { note ->
                        Box(modifier = Modifier.widthIn(max = 680.dp)) {
                            VaultEntryCard(
                                entry = note,
                                categoryLabel = "Secure Note",
                                folderName = note.folderId?.let { foldersMap[it]?.name },
                                onClick = { onOpenNote(note.id) },
                                onToggleFavorite = { onToggleFavorite(note.id) },
                            )
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(72.dp)) }
            }
        }
    }
}
