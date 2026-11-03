package com.danimorph.backupsweeper.kotlin.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.danimorph.backupsweeper.kotlin.data.HistoryEntry
import com.danimorph.backupsweeper.kotlin.data.HistoryStore
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.card
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.page
import com.danimorph.backupsweeper.kotlin.util.folderLabel
import com.danimorph.backupsweeper.kotlin.util.formatFileSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.format.DateTimeFormatter
import java.util.Locale

private val historyDate = DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm", Locale.ENGLISH)

/**
 * Lists files removed by sweeps, kept as copies in the app cache. Entries
 * are selected with checkboxes and can then be restored (save icon) or
 * permanently deleted (trash icon); a select-all checkbox sits above the
 * list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(historyVersion: MutableIntState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val store = remember { HistoryStore(context.cacheDir) }

    var entries by remember { mutableStateOf<List<HistoryEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var deleteTargets by remember { mutableStateOf<List<HistoryEntry>?>(null) }

    fun reload() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { store.entries() }
            entries = loaded
            selected = selected.filter { id -> loaded.any { it.id == id } }.toSet()
            loading = false
        }
    }

    // Reloads on initial composition and whenever a sweep bumps the version.
    LaunchedEffect(historyVersion.intValue) { reload() }

    val totalSize = entries.sumOf { it.size }
    val selectedEntries = entries.filter { it.id in selected }
    val allSelected = entries.isNotEmpty() && selected.size == entries.size

    fun toggle(id: String) {
        if (busy) return
        selected = if (id in selected) selected - id else selected + id
    }

    fun toggleSelectAll() {
        if (busy) return
        selected = if (allSelected) emptySet() else entries.map { it.id }.toSet()
    }

    fun restoreSelected() {
        val targets = selectedEntries
        if (targets.isEmpty() || busy) return
        scope.launch {
            busy = true
            var restored = 0
            var failed = 0
            for (entry in targets) {
                if (withContext(Dispatchers.IO) { store.restore(entry) }) {
                    restored++
                } else {
                    failed++
                }
            }
            busy = false
            selected = emptySet()
            // Fire-and-forget so the list reloads without waiting for the
            // toast to dismiss (Dart's showSnackBar did not suspend).
            launch { snackbar.showSnackbar(
                if (failed == 0) {
                    "Restored $restored file(s)"
                } else {
                    "Restored $restored file(s); $failed could not be restored — " +
                        "the cached copy may be gone or a file already exists at the " +
                        "original path."
                },
            ) }
            reload()
        }
    }

    fun deleteConfirmed(targets: List<HistoryEntry>) {
        scope.launch {
            busy = true
            val removed = withContext(Dispatchers.IO) { store.deleteEntries(targets) }
            busy = false
            selected = emptySet()
            launch { snackbar.showSnackbar("Deleted $removed file(s) from history") }
            reload()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.page,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("History") },
                actions = {
                    IconButton(
                        onClick = { restoreSelected() },
                        enabled = selected.isNotEmpty() && !busy,
                    ) {
                        Icon(Icons.Outlined.RestoreFromTrash, contentDescription = "Restore selected")
                    }
                    IconButton(
                        onClick = { deleteTargets = selectedEntries },
                        enabled = selected.isNotEmpty() && !busy,
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete selected")
                    }
                },
            )
        },
    ) { padding ->
        if (loading) {
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
        } else if (entries.isEmpty()) {
            HistoryEmptyState(Modifier.padding(padding))
        } else {
            Column(Modifier.fillMaxSize().padding(padding)) {
                Card(
                    modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.card),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Inventory2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "${entries.size} deleted file(s) · " +
                                "${formatFileSize(totalSize)} kept in the app " +
                                "cache",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Row(
                    Modifier.padding(start = 8.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TriStateCheckbox(
                        state = when {
                            allSelected -> ToggleableState.On
                            selected.isEmpty() -> ToggleableState.Off
                            else -> ToggleableState.Indeterminate
                        },
                        onClick = { toggleSelectAll() },
                    )
                    Text(
                        "Select all",
                        modifier = Modifier
                            .clickable(enabled = true) { toggleSelectAll() }
                            .padding(start = 4.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (selected.isEmpty()) "Tap files to select them" else "${selected.size} selected",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 24.dp),
                ) {
                    items(entries, key = { it.id }) { entry ->
                        HistoryTile(
                            entry = entry,
                            selected = entry.id in selected,
                            enabled = !busy,
                            onToggle = { toggle(entry.id) },
                        )
                    }
                }
            }
        }
    }

    deleteTargets?.let { targets ->
        AlertDialog(
            onDismissRequest = { deleteTargets = null },
            icon = { Icon(Icons.Outlined.DeleteForever, contentDescription = null) },
            title = { Text("Delete ${targets.size} from history?") },
            text = {
                Text(
                    "The cached copies will be deleted permanently. The deleted files " +
                        "can no longer be restored.",
                )
            },
            dismissButton = { TextButton(onClick = { deleteTargets = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    onClick = {
                        deleteTargets = null
                        deleteConfirmed(targets)
                    },
                ) { Text("Delete") }
            },
        )
    }
}

@Composable
private fun HistoryTile(
    entry: HistoryEntry,
    selected: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.padding(bottom = 8.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.card),
    ) {
        ListItem(
            modifier = Modifier.clickable(enabled = enabled) { onToggle() },
            leadingContent = {
                Checkbox(checked = selected, onCheckedChange = if (enabled) { _ -> onToggle() } else null)
            },
            headlineContent = {
                Text(
                    entry.name,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = FontFamily.Monospace),
                )
            },
            supportingContent = {
                Text(
                    "Deleted ${entry.deletedAt.format(historyDate)}\n" +
                        "${if (entry.folderPath.isEmpty()) "unknown folder" else folderLabel(entry.folderPath)}" +
                        " · ${formatFileSize(entry.size)}",
                    style = MaterialTheme.typography.bodySmall.copy(color = scheme.onSurfaceVariant),
                )
            },
        )
    }
}

@Composable
private fun HistoryEmptyState(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Box(
        modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Rounded.History,
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = scheme.primary,
            )
            Spacer(Modifier.height(16.dp))
            Text("No deleted files yet", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                "Every file a sweep removes is kept here as a copy in the app " +
                    "cache, so you can undo it. Clear the history manually once " +
                    "everything looks good.",
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurfaceVariant),
            )
        }
    }
}
