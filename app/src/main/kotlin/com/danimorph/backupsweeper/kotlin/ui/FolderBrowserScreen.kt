package com.danimorph.backupsweeper.kotlin.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.danimorph.backupsweeper.kotlin.platform.StorageAccess
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.bar
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.page
import com.danimorph.backupsweeper.kotlin.util.folderLabel
import com.danimorph.backupsweeper.kotlin.util.parentFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files

/**
 * In-app directory browser used to choose a rule's folder. Requires storage
 * access to be granted first; returns the chosen path via [onClose].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderBrowserScreen(initialPath: String?, onClose: (String?) -> Unit) {
    val scope = rememberCoroutineScope()

    var roots by remember { mutableStateOf<List<String>>(emptyList()) }
    var current by remember { mutableStateOf("/") }
    var directories by remember { mutableStateOf<List<File>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    fun open(path: String) {
        scope.launch {
            loading = true
            error = null
            val children: List<File>? = withContext(Dispatchers.IO) {
                try {
                    val listed = File(path).listFiles()
                        ?: throw IOException("Could not open this folder")
                    listed
                        .filter { it.isDirectory && !Files.isSymbolicLink(it.toPath()) }
                        .filter { !it.name.startsWith(".") }
                        .sortedBy { folderLabel(it.path).lowercase() }
                } catch (_: IOException) {
                    null
                } catch (_: SecurityException) {
                    null
                }
            }
            if (children == null) {
                error = "Could not open this folder"
                directories = null
                loading = false
            } else {
                current = path
                directories = children
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        val loadedRoots = withContext(Dispatchers.IO) {
            runCatching { StorageAccess.storageRoots() }.getOrDefault(emptyList())
        }
        roots = loadedRoots
        val initial = initialPath
            ?: (loadedRoots.firstOrNull() ?: "/storage")
        current = if (File(initial).exists()) {
            initial
        } else {
            loadedRoots.firstOrNull() ?: "/"
        }
        open(current)
    }

    val canGoUp = current !in roots && current != "/"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.page,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(folderLabel(current), style = MaterialTheme.typography.titleMedium)
                        Text(
                            current,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { onClose(null) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { if (!loading && canGoUp) open(parentFolder(current)) },
                        enabled = !loading && canGoUp,
                    ) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = "Parent folder")
                    }
                },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.bar) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 12.dp),
                ) {
                    Button(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        enabled = !loading,
                        onClick = { onClose(current) },
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Use this folder")
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (roots.size > 1) {
                LazyRow(
                    modifier = Modifier.height(64.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(roots, key = { it }) { root ->
                        AssistChip(
                            onClick = { if (!loading) open(root) },
                            enabled = !loading,
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Storage,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = if (current == root) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                )
                            },
                            label = { Text(folderLabel(root)) },
                        )
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                when {
                    loading -> Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }

                    error != null -> BrowserCenter {
                        Icon(
                            Icons.Outlined.FolderOff,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(16.dp))
                        Text("Could not open this folder", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            error!!,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(16.dp))
                        OutlinedButton(onClick = { open(current) }) { Text("Retry") }
                    }

                    else -> {
                        val children = directories
                        if (children == null) {
                            Box(Modifier.fillMaxSize())
                        } else if (children.isEmpty()) {
                            BrowserCenter {
                                Icon(
                                    Icons.Outlined.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(56.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    "No subfolders here. Backups live in a subfolder? Navigate " +
                                        "into it — or simply use this folder.",
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(children, key = { it.absolutePath }) { directory ->
                                    ListItem(
                                        modifier = Modifier.clickable { open(directory.path) },
                                        leadingContent = {
                                            Icon(Icons.Rounded.Folder, contentDescription = null)
                                        },
                                        headlineContent = { Text(folderLabel(directory.path)) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserCenter(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}
