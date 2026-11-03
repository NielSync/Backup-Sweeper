package com.danimorph.backupsweeper.kotlin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.danimorph.backupsweeper.kotlin.data.FileRepository
import com.danimorph.backupsweeper.kotlin.data.HistoryStore
import com.danimorph.backupsweeper.kotlin.engine.CleanupDecision
import com.danimorph.backupsweeper.kotlin.engine.CleanupEngine
import com.danimorph.backupsweeper.kotlin.engine.CleanupPlan
import com.danimorph.backupsweeper.kotlin.model.CleanupRule
import com.danimorph.backupsweeper.kotlin.platform.StorageAccess
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.bar
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.card
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.page
import com.danimorph.backupsweeper.kotlin.util.formatFileSize
import com.danimorph.backupsweeper.kotlin.util.folderLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.format.DateTimeFormatter
import java.util.Locale

private val stampDate = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)
private val mtimeDate = DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm", Locale.ENGLISH)

/**
 * Shows every file matched by a rule, ranked newest first, and deletes the
 * entries beyond the rule's keep count after explicit confirmation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewScreen(rule: CleanupRule, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val repo = remember { FileRepository() }
    val history = remember { HistoryStore(context.cacheDir) }

    var plan by remember { mutableStateOf<CleanupPlan?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var needsAccess by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableIntStateOf(0) }
    var deleteProgress by remember { mutableIntStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun load() {
        scope.launch {
            busy = true
            error = null
            needsAccess = false

            // Let the file operations report real errors if the check fails.
            val hasAccess = runCatching { StorageAccess.hasStorageAccess(context) }.getOrDefault(true)
            if (!hasAccess) {
                needsAccess = true
                busy = false
                plan = null
                return@launch
            }

            try {
                val files = withContext(Dispatchers.IO) { repo.listFiles(rule.folderPath) }
                plan = CleanupEngine.plan(rule, files)
                busy = false
            } catch (fileError: IOException) {
                plan = null
                error = fileError.message ?: "Could not read the folder"
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) { load() }
    // Returning from the system settings page after granting access reloads.
    OnResumeEffect { load() }

    val title = rule.name.ifEmpty { folderLabel(rule.folderPath) }

    fun runCleanup() {
        val current = plan ?: return
        val doomed = current.decisions.filter { !it.keep }
        scope.launch {
            busy = true
            deleteTarget = doomed.size
            deleteProgress = 0
            var deleted = 0
            var failed = 0
            for (decision in doomed) {
                val ok = withContext(Dispatchers.IO) {
                    history.backupThenDelete(
                        decision.file,
                        ruleId = rule.id,
                        ruleName = rule.name.ifEmpty { "Unnamed rule" },
                    )
                }
                if (ok) deleted++ else failed++
                deleteProgress = deleted + failed
            }
            busy = false
            deleteTarget = 0
            // Fire-and-forget so the preview reloads without waiting for
            // the toast to dismiss.
            launch { snackbar.showSnackbar(
                if (failed == 0) {
                    "Deleted $deleted file(s)"
                } else {
                    "Deleted $deleted file(s), $failed could not be deleted"
                },
            ) }
            load()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.page,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { if (!busy) load() }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Reload")
                    }
                },
            )
        },
        bottomBar = {
            val deleting = busy && deleteTarget > 0
            val doomed = plan?.deleteCount ?: 0
            // Distinct tonal plane separating the action bar from the page.
            Surface(color = MaterialTheme.colorScheme.bar) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (deleting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.4.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            if (deleteProgress < deleteTarget) {
                                "Deleting ${deleteProgress + 1} of $deleteTarget…"
                            } else {
                                "Finishing up…"
                            },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Button(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            colors = if (doomed > 0) {
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError,
                                )
                            } else {
                                ButtonDefaults.buttonColors()
                            },
                            onClick = { if (doomed > 0 && !busy) confirmDelete = true },
                            enabled = doomed > 0 && !busy,
                        ) {
                            Icon(Icons.Outlined.AutoDelete, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (doomed == 0) "Nothing to delete" else "Delete $doomed old file(s)",
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                busy && plan == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                needsAccess -> CenterColumn {
                    Icon(
                        Icons.Rounded.FolderOff,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(16.dp))
                    Text("Storage access needed", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Grant storage access so Backup Sweeper can list and delete " +
                            "files in this folder.",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = {
                            // Returning from settings triggers a resume, which reloads.
                            StorageAccess.launchAllFilesSettings(context)
                        },
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Grant access")
                    }
                }

                error != null -> CenterColumn {
                    Icon(
                        Icons.Outlined.FolderOff,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(16.dp))
                    Text("Could not read this folder", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "$error\n${rule.folderPath}",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                    Spacer(Modifier.height(24.dp))
                    OutlinedButton(onClick = { if (!busy) load() }) { Text("Retry") }
                }

                else -> {
                    val current = plan
                    if (current == null) {
                        Box(Modifier.fillMaxSize())
                    } else if (current.matchedCount == 0) {
                        NoMatchesState(
                            filesInFolder = current.filesInFolder,
                            pattern = rule.pattern,
                        )
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            StatsHeader(plan = current)
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 16.dp, top = 4.dp, end = 16.dp, bottom = 24.dp,
                                ),
                            ) {
                                itemsIndexed(current.decisions) { _, decision ->
                                    DecisionTile(decision = decision)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    plan?.let { current ->
        if (confirmDelete) {
            val doomedCount = current.decisions.count { !it.keep }
            AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Outlined.AutoDelete, contentDescription = null) },
            title = { Text("Delete $doomedCount file(s)?") },
            text = {
                Text(
                    "The oldest matched files will be removed from " +
                        "${folderLabel(rule.folderPath)}. This cannot be undone.",
                )
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    onClick = {
                        confirmDelete = false
                        runCleanup()
                    },
                ) { Text("Delete") }
            },
            )
        }
    }
}

@Composable
private fun CenterColumn(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

@Composable
private fun RowScope.Stat(color: Color, value: String, label: String) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            value,
            style = MaterialTheme.typography.titleLarge.copy(
                color = color,
                fontWeight = FontWeight.W700,
            ),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(color = scheme.onSurfaceVariant),
        )
    }
}

@Composable
private fun StatsHeader(plan: CleanupPlan) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 8.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.card),
    ) {
        Row(
            Modifier.padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Stat(scheme.onSurfaceVariant, "${plan.filesInFolder}", "files in folder")
            Box(
                Modifier
                    .width(1.dp)
                    .height(36.dp)
                    .background(Color.Black.copy(alpha = 0.26f)),
            )
            Stat(scheme.primary, "${plan.matchedCount}", "matched")
            Box(
                Modifier
                    .width(1.dp)
                    .height(36.dp)
                    .background(Color.Black.copy(alpha = 0.26f)),
            )
            Stat(scheme.error, "${plan.deleteCount}", "to delete")
        }
    }
}

@Composable
private fun DecisionTile(decision: CleanupDecision) {
    val scheme = MaterialTheme.colorScheme
    val file = decision.file
    val formatter = if (decision.dateFromName) stampDate else mtimeDate

    Card(
        modifier = Modifier.padding(bottom = 8.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.card),
    ) {
        ListItem(
            leadingContent = {
                Icon(
                    if (decision.keep) Icons.Outlined.Verified else Icons.Outlined.AutoDelete,
                    contentDescription = null,
                    tint = if (decision.keep) scheme.primary else scheme.error,
                )
            },
            headlineContent = {
                Text(
                    file.name,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = FontFamily.Monospace),
                )
            },
            supportingContent = {
                Text(
                    "${decision.sortDate.format(formatter)} · " +
                        "${formatFileSize(file.size)} · " +
                        "${if (decision.dateFromName) "stamp in name" else "modified time"}",
                    style = MaterialTheme.typography.bodySmall.copy(color = scheme.onSurfaceVariant),
                )
            },
            trailingContent = {
                Surface(
                    shape = RoundedCornerShape(percent = 50),
                    color = if (decision.keep) scheme.secondaryContainer else scheme.errorContainer,
                ) {
                    Text(
                        if (decision.keep) "KEEP" else "DELETE",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.W700,
                            color = if (decision.keep) scheme.onSecondaryContainer else scheme.onErrorContainer,
                        ),
                    )
                }
            },
        )
    }
}

@Composable
private fun NoMatchesState(filesInFolder: Int, pattern: String) {
    val scheme = MaterialTheme.colorScheme
    CenterColumn {
        Icon(
            Icons.Outlined.Inventory2,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = scheme.primary,
        )
        Spacer(Modifier.height(16.dp))
        Text("No matching files", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            if (filesInFolder == 0) {
                "The folder is empty."
            } else {
                "None of the $filesInFolder file(s) in this folder match " +
                    "\"$pattern\"."
            },
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurfaceVariant),
        )
    }
}
