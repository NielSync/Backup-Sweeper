package com.danimorph.backupsweeper.kotlin.ui

import com.danimorph.backupsweeper.kotlin.R
import com.danimorph.backupsweeper.kotlin.kAppPackage
import com.danimorph.backupsweeper.kotlin.kAppName
import com.danimorph.backupsweeper.kotlin.kAppVersion
import com.danimorph.backupsweeper.kotlin.kRepoUrl

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.danimorph.backupsweeper.kotlin.data.buildConfigExportJson
import com.danimorph.backupsweeper.kotlin.data.RuleStore
import com.danimorph.backupsweeper.kotlin.data.configFileName
import com.danimorph.backupsweeper.kotlin.data.parseConfigImport
import com.danimorph.backupsweeper.kotlin.platform.StorageAccess
import com.danimorph.backupsweeper.kotlin.ui.OnResumeEffect
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.card
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.page
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime

/** Settings: storage-access status and configuration backup/restore points. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onClose: () -> Unit, onRulesChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val store = remember { RuleStore(context) }

    var hasAccess by remember { mutableStateOf<Boolean?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var backupFolderUri by remember {
        mutableStateOf(store.loadBackupFolder()?.let(Uri::parse))
    }
    var backupFolderName by remember { mutableStateOf<String?>(null) }

    fun refreshAccess() {
        // A failing check is treated as granted; the flows surface real errors.
        hasAccess = runCatching { StorageAccess.hasStorageAccess(context) }.getOrDefault(true)
    }

    LaunchedEffect(Unit) { refreshAccess() }
    OnResumeEffect { refreshAccess() }

    LaunchedEffect(backupFolderUri) {
        val uri = backupFolderUri ?: return@LaunchedEffect
        backupFolderName = withContext(Dispatchers.IO) {
            runCatching {
                val docUri = DocumentsContract.buildDocumentUriUsingTree(
                    uri,
                    DocumentsContract.getTreeDocumentId(uri),
                )
                context.contentResolver.query(
                    docUri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                    ?: DocumentsContract.getTreeDocumentId(uri)
            }.getOrElse { uri.lastPathSegment ?: uri.toString() }
        }
    }

    val writePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshAccess() }


    fun requestAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            StorageAccess.launchAllFilesSettings(context)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            writePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    fun exportConfiguration() {
        if (exporting) return
        scope.launch {
            exporting = true
            try {
                if (!StorageAccess.hasStorageAccess(context)) {
                    requestAccess()
                    if (!StorageAccess.hasStorageAccess(context)) {
                        snackbar.showSnackbar(
                            "Storage access is needed to write the configuration file.",
                        )
                        return@launch
                    }
                }

                val written: String? = withContext(Dispatchers.IO) {
                    val rules = store.load()
                    val now = LocalDateTime.now()
                    val content = buildConfigExportJson(rules, exportedAt = Instant.now())
                    val fileName = configFileName(now)

                    // Preferred location: the user-chosen backup folder (SAF
                    // tree with persisted read/write permissions).
                    val treeUri = backupFolderUri
                    if (treeUri != null) {
                        try {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(
                                treeUri,
                                DocumentsContract.getTreeDocumentId(treeUri),
                            )
                            val newDoc = DocumentsContract.createDocument(
                                context.contentResolver,
                                docUri,
                                "application/json",
                                fileName,
                            ) ?: throw IOException("Could not create the document")
                            context.contentResolver.openOutputStream(newDoc)?.use { out ->
                                out.write(content.toByteArray(Charsets.UTF_8))
                            } ?: throw IOException("Could not open the output stream")
                            return@withContext (backupFolderName ?: "backup folder") +
                                "/" + fileName
                        } catch (_: Exception) {
                            // Fall through to the legacy candidate locations.
                        }
                    }

                    val roots = StorageAccess.storageRoots()
                    val primary = roots.firstOrNull() ?: "/storage/emulated/0"
                    val candidateDirs = listOf(
                        "$primary/Download",
                        primary,
                        "/storage/emulated/0/Android/data/$kAppPackage/files",
                    )

                    var result: String? = null
                    for (dirPath in candidateDirs) {
                        try {
                            val dir = File(dirPath)
                            if (!dir.exists()) dir.mkdirs()
                            val file = File(dir, fileName)
                            file.writeText(content)
                            result = file.path
                            break
                        } catch (_: IOException) {
                            // Try the next candidate location.
                            continue
                        }
                    }
                    result
                }

                if (written == null) {
                    snackbar.showSnackbar("Could not write the configuration file.")
                } else {
                    // Intermediate feedback cycle (~2 s): the spinner stays up
                    // while the toast is visible, and the toast auto-dismisses
                    // after two seconds — neither the blink-and-gone version
                    // nor the 10-second one.
                    launch {
                        delay(2000)
                        snackbar.currentSnackbarData?.dismiss()
                    }
                    snackbar.showSnackbar(
                        "Configuration exported to\n$written",
                        duration = SnackbarDuration.Indefinite,
                    )
                }
            } catch (error: Exception) {
                snackbar.showSnackbar("Export failed: ${error.message ?: "unknown error"}")
            } finally {
                exporting = false
            }
        }
    }

    fun importConfiguration(uri: android.net.Uri) {
        if (importing) return
        scope.launch {
            importing = true
            try {
                val rules = withContext(Dispatchers.IO) {
                    val text = context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        ?: throw IOException("Could not read the selected file")
                    parseConfigImport(text)
                }
                withContext(Dispatchers.IO) { store.save(rules) }
                // Notify the Rules tab so it refreshes instantly.
                onRulesChanged()
                importing = false
                if (rules.isEmpty()) {
                    snackbar.showSnackbar("Nothing to import — the file contains no rules.")
                } else {
                    snackbar.showSnackbar("Imported ${rules.size} rule(s)")
                }
            } catch (error: Exception) {
                importing = false
                snackbar.showSnackbar("Could not import the configuration file.")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ImportConfigContract()
    ) { uri ->
        if (uri != null) importConfiguration(uri)
    }

    val backupFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            store.saveBackupFolder(uri.toString())
            backupFolderUri = uri
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.page,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 32.dp),
        ) {
            item {
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    androidx.compose.foundation.Image(
                        painter = painterResource(R.drawable.app_icon),
                        contentDescription = null,
                        modifier = Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(24.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(kAppName, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "v$kAppVersion · $kAppPackage",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Open source · Available on GitHub",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.clickable {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(kRepoUrl)),
                                )
                            }
                        },
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
            item {
                Card(
                    modifier = Modifier.padding(bottom = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.card),
                ) {
                    ListItem(
                        modifier = Modifier.then(
                            if (hasAccess == true) {
                                Modifier
                            } else {
                                Modifier.clickable { requestAccess() }
                            }
                        ),
                        leadingContent = {
                            Icon(
                                if (hasAccess == true) Icons.Outlined.Verified else Icons.Outlined.FolderOff,
                                contentDescription = null,
                                tint = if (hasAccess == true) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                            )
                        },
                        headlineContent = { Text("Storage access") },
                        supportingContent = {
                            Text(
                                when (hasAccess) {
                                    null -> "Checking…"
                                    true -> "Granted — backup folders are accessible"
                                    false -> "Not granted — required to browse and clean folders"
                                },
                            )
                        },
                        trailingContent = {
                            if (hasAccess != true) {
                                FilledTonalButton(onClick = { requestAccess() }) { Text("Grant") }
                            }
                        },
                    )
                }
            }
            item {
                Card(
                    modifier = Modifier.padding(bottom = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.card),
                ) {
                    ListItem(
                        modifier = Modifier.clickable { backupFolderLauncher.launch(backupFolderUri) },
                        leadingContent = {
                            Icon(Icons.Outlined.FolderSpecial, contentDescription = null)
                        },
                        headlineContent = { Text("Configuration backup folder") },
                        supportingContent = {
                            Text(
                                if (backupFolderUri != null) {
                                    "Active: ${backupFolderName ?: "selected folder"}. " +
                                        "Export saves here and the import picker opens here. " +
                                        "Tap to choose a different folder."
                                } else {
                                    "Not set — exports go to Downloads and import opens the " +
                                        "file manager. Tap to choose a folder."
                                },
                            )
                        },
                        trailingContent = {
                            Icon(Icons.Filled.ChevronRight, contentDescription = null)
                        },
                    )
                }
            }
            item {
                Card(
                    modifier = Modifier.padding(bottom = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.card),
                ) {
                    ListItem(
                        modifier = Modifier.clickable(enabled = !exporting) { exportConfiguration() },
                        leadingContent = {
                            if (exporting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.4.dp,
                                )
                            } else {
                                Icon(Icons.Outlined.Download, contentDescription = null)
                            }
                        },
                        headlineContent = { Text("Export configuration") },
                        supportingContent = {
                            Text(
                                if (backupFolderUri != null) {
                                    "Save all rules as a JSON file in the selected backup " +
                                        "folder. The file name captures the export timestamp."
                                } else {
                                    "Save all rules as a JSON file in Downloads. The file name " +
                                        "captures the export timestamp."
                                },
                            )
                        },
                        trailingContent = {
                            Icon(Icons.Filled.ChevronRight, contentDescription = null)
                        },
                    )
                }
            }
            item {
                Card(
                    modifier = Modifier.padding(bottom = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.card),
                ) {
                    ListItem(
                        modifier = Modifier.clickable(enabled = !importing) {
                            importLauncher.launch(
                                arrayOf("application/json", "application/octet-stream", "text/plain"),
                            )
                        },
                        leadingContent = {
                            if (importing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.4.dp,
                                )
                            } else {
                                Icon(Icons.Outlined.Upload, contentDescription = null)
                            }
                        },
                        headlineContent = { Text("Import configuration") },
                        supportingContent = {
                            Text(
                                "Load rules from a previously exported JSON file. " +
                                    "This replaces the current rules.",
                            )
                        },
                        trailingContent = {
                            Icon(Icons.Filled.ChevronRight, contentDescription = null)
                        },
                    )
                }
            }
        }
    }
}

/** [ActivityResultContracts.OpenDocument] that starts in the persisted backup
 * folder when one is set, so restoring a configuration needs no browsing
 * through the file manager. */
private class ImportConfigContract : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent {
        val intent = super.createIntent(context, input)
        val saved = context
            .getSharedPreferences(RuleStore.PREFS_NAME, Context.MODE_PRIVATE)
            .getString(RuleStore.BACKUP_FOLDER_KEY, null)
        if (saved != null) {
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse(saved))
        }
        return intent
    }
}
