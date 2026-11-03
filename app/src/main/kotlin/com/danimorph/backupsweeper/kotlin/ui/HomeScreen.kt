package com.danimorph.backupsweeper.kotlin.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.ManageSearch
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.danimorph.backupsweeper.kotlin.data.FileRepository
import com.danimorph.backupsweeper.kotlin.data.HistoryStore
import com.danimorph.backupsweeper.kotlin.data.RuleStore
import com.danimorph.backupsweeper.kotlin.engine.CleanupEngine
import com.danimorph.backupsweeper.kotlin.model.CleanupRule
import com.danimorph.backupsweeper.kotlin.platform.StorageAccess
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.card
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.page
import com.danimorph.backupsweeper.kotlin.ui.widgets.InfoPill
import com.danimorph.backupsweeper.kotlin.util.folderLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

private data class SweepSummary(val lines: List<String>, val totalDeleted: Int)

/** Rules tab: rule list, sweep-all, access banner, empty state. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    navigator: AppNavigator,
    onHistoryChanged: () -> Unit,
    rulesVersion: MutableIntState,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val store = remember { RuleStore(context) }
    val repo = remember { FileRepository() }
    val history = remember { HistoryStore(context.cacheDir) }

    var rules by remember { mutableStateOf<List<CleanupRule>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var hasAccess by remember { mutableStateOf(true) }
    var lastUsedFolder by remember { mutableStateOf<String?>(null) }

    // Reloads on first composition and whenever something outside this screen
    // changes the stored rules (e.g. Settings → Import configuration) — bump
    // rulesVersion to trigger an instant refresh.
    LaunchedEffect(rulesVersion.intValue) {
        val (loaded, last) = withContext(Dispatchers.IO) {
            store.load() to store.loadLastFolder()
        }
        rules = loaded
        lastUsedFolder = last
        loading = false
        hasAccess = StorageAccess.hasStorageAccess(context)
    }

    // Returning from the system settings page after granting "All files access".
    OnResumeEffect { hasAccess = StorageAccess.hasStorageAccess(context) }

    val writePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { hasAccess = StorageAccess.hasStorageAccess(context) }

    fun grantAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Opens system settings; OnResumeEffect re-checks when the user
            // returns.
            StorageAccess.launchAllFilesSettings(context)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            writePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    fun label(rule: CleanupRule) = rule.name.ifEmpty { folderLabel(rule.folderPath) }

    var confirmSweep by remember { mutableStateOf(false) }
    var sweepResult by remember { mutableStateOf<SweepSummary?>(null) }

    fun persist(current: List<CleanupRule>) {
        scope.launch(Dispatchers.IO) { store.save(current) }
    }

    fun addOrEditRule(existing: CleanupRule?) {
        navigator.push {
            RuleEditorScreen(
                existing = existing,
                // New rules start in the folder used last time; the folder card
                // stays tappable to pick a different one.
                defaultFolderPath = if (existing == null) lastUsedFolder else null,
                navigator = navigator,
                onClose = { saved ->
                    navigator.pop()
                    if (saved != null) {
                        val updated = rules.toMutableList()
                        val index = updated.indexOfFirst { it.id == saved.id }
                        if (index < 0) updated.add(saved) else updated[index] = saved
                        rules = updated
                        lastUsedFolder = saved.folderPath
                        scope.launch(Dispatchers.IO) {
                            store.saveLastFolder(saved.folderPath)
                            store.save(updated)
                        }
                    }
                },
            )
        }
    }

    fun deleteRule(rule: CleanupRule) {
        val index = rules.indexOf(rule)
        val updated = rules.toMutableList().apply { remove(rule) }
        rules = updated
        persist(updated)
        scope.launch {
            val result = snackbar.showSnackbar("Rule \"${label(rule)}\" deleted", actionLabel = "Undo")
            if (result == SnackbarResult.ActionPerformed) {
                val restored = rules.toMutableList()
                restored.add(index.coerceIn(0, restored.size), rule)
                rules = restored
                persist(restored)
            }
        }
    }

    fun openPreview(rule: CleanupRule) {
        navigator.push {
            PreviewScreen(rule = rule, onClose = {
                navigator.pop()
                // The preview may have deleted files; let the History tab reload.
                onHistoryChanged()
            })
        }
    }

    fun runSweepFlow() {
        scope.launch {
            val summary = withContext(Dispatchers.IO) {
                val lines = mutableListOf<String>()
                var totalDeleted = 0
                for (rule in rules) {
                    try {
                        val files = repo.listFiles(rule.folderPath)
                        val plan = CleanupEngine.plan(rule, files)
                        var deleted = 0
                        for (decision in plan.decisions) {
                            if (!decision.keep &&
                                history.backupThenDelete(
                                    decision.file,
                                    ruleId = rule.id,
                                    ruleName = label(rule),
                                )
                            ) {
                                deleted++
                            }
                        }
                        totalDeleted += deleted
                        lines.add("• ${label(rule)}: deleted $deleted of ${plan.matchedCount} matched")
                    } catch (error: IOException) {
                        lines.add("• ${label(rule)}: failed — ${error.message ?: "unknown error"}")
                    }
                }
                SweepSummary(lines, totalDeleted)
            }
            if (summary.totalDeleted > 0) onHistoryChanged()
            sweepResult = summary
        }
    }

    fun sweepAll() {
        if (rules.isEmpty()) {
            scope.launch { snackbar.showSnackbar("No rules yet — add a rule first.") }
            return
        }
        if (!StorageAccess.hasStorageAccess(context)) {
            scope.launch { snackbar.showSnackbar("Grant storage access to sweep files.") }
            grantAccess()
            return
        }
        confirmSweep = true
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.page,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Backup Sweeper") },
                actions = {
                    IconButton(onClick = { sweepAll() }) {
                        Icon(
                            Icons.Outlined.CleaningServices,
                            contentDescription = "Sweep all rules",
                        )
                    }
                    IconButton(onClick = {
                        navigator.push {
                            SettingsScreen(
                                onClose = { navigator.pop() },
                                onRulesChanged = { rulesVersion.intValue++ },
                            )
                        }
                    }) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { addOrEditRule(null) },
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("New rule")
            }
        },
    ) { padding ->
        if (loading) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
        } else {
            Column(Modifier.padding(padding)) {
                if (!hasAccess) AccessBanner(onGrant = { grantAccess() })
                Box(Modifier.weight(1f)) {
                    if (rules.isEmpty()) {
                        EmptyState(onAdd = { addOrEditRule(null) })
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
                        ) {
                            items(rules, key = { it.id }) { rule ->
                                RuleCard(
                                    rule = rule,
                                    onTap = { openPreview(rule) },
                                    onEdit = { addOrEditRule(rule) },
                                    onDelete = { deleteRule(rule) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmSweep) {
        AlertDialog(
            onDismissRequest = { confirmSweep = false },
            icon = { Icon(Icons.Outlined.CleaningServices, contentDescription = null) },
            title = { Text("Sweep all rules?") },
            text = {
                Text(
                    "Every rule runs now: matched files beyond the newest ones each rule " +
                        "keeps will be deleted. This cannot be undone.",
                )
            },
            dismissButton = { TextButton(onClick = { confirmSweep = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = { confirmSweep = false; runSweepFlow() }) { Text("Sweep") }
            },
        )
    }

    sweepResult?.let { summary ->
        AlertDialog(
            onDismissRequest = { sweepResult = null },
            icon = {
                Icon(
                    if (summary.totalDeleted > 0) Icons.Filled.CleaningServices else Icons.Outlined.Inventory2,
                    contentDescription = null,
                )
            },
            title = {
                Text(
                    if (summary.totalDeleted > 0) "Swept ${summary.totalDeleted} file(s)" else "Nothing to sweep",
                )
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    for (line in summary.lines) {
                        Text(line, modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
            },
            confirmButton = { Button(onClick = { sweepResult = null }) { Text("Done") } },
        )
    }
}

@Composable
private fun AccessBanner(onGrant: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.errorContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.FolderOff, contentDescription = null, tint = scheme.onErrorContainer)
            Spacer(Modifier.width(12.dp))
            Text(
                "Backup Sweeper needs storage access to browse and clean " +
                    "your backup folders.",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium.copy(color = scheme.onErrorContainer),
            )
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(onClick = onGrant) { Text("Grant") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleCard(
    rule: CleanupRule,
    onTap: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.padding(bottom = 12.dp),
        onClick = onTap,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.card),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    rule.name.ifEmpty { "Untitled rule" },
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                var menuOpen by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Rule options")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = {
                                Row {
                                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Text("Edit")
                                }
                            },
                            onClick = { menuOpen = false; onEdit() },
                        )
                        DropdownMenuItem(
                            text = {
                                Row {
                                    Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Text("Delete")
                                }
                            },
                            onClick = { menuOpen = false; onDelete() },
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InfoPill(Icons.Outlined.Folder, folderLabel(rule.folderPath))
                InfoPill(Icons.Outlined.ManageSearch, rule.pattern)
                InfoPill(Icons.Outlined.AutoDelete, "Keep newest ${rule.keepNewest}")
                if (rule.parseDateFromName) {
                    InfoPill(Icons.Outlined.Event, rule.dateFormat)
                }
            }
        }
    }
}

@Composable
private fun EmptyState(onAdd: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Outlined.CleaningServices,
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = scheme.primary.copy(alpha = 0.7f),
            )
            Spacer(Modifier.height(16.dp))
            Text("No rules yet", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                "Pick a backup folder and its two most recent files — " +
                    "Backup Sweeper detects the pattern and deletes the older " +
                    "matches for you.",
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurfaceVariant),
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onAdd) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Add your first rule")
            }
        }
    }
}
