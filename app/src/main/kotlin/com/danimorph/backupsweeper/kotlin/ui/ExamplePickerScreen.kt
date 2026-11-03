package com.danimorph.backupsweeper.kotlin.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.danimorph.backupsweeper.kotlin.data.FileRepository
import com.danimorph.backupsweeper.kotlin.engine.FileEntry
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.bar
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.page
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.card
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.page
import com.danimorph.backupsweeper.kotlin.util.formatFileSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.format.DateTimeFormatter
import java.util.Locale

private val pickerDate = DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm", Locale.ENGLISH)

/**
 * Lets the user pick the two or three most recent backup files of a folder;
 * the rule's pattern is then inferred from their names. A search filter
 * helps when the folder holds many files.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamplePickerScreen(
    folderPath: String,
    initial: List<String>,
    onClose: (List<String>?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val repo = remember { FileRepository() }
    val focusRequester = remember { FocusRequester() }

    var files by remember { mutableStateOf<List<FileEntry>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf(initial.toSet()) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }

    fun load() {
        scope.launch {
            error = null
            try {
                val loaded = withContext(Dispatchers.IO) { repo.listFiles(folderPath) }
                files = loaded.sortedByDescending { it.lastModified }
            } catch (loadError: IOException) {
                error = loadError.message ?: "Could not read the folder"
            }
        }
    }

    LaunchedEffect(Unit) { load() }
    LaunchedEffect(searching) { if (searching) focusRequester.requestFocus() }

    val visible = remember(files, query) {
        val all = files ?: emptyList()
        if (query.isEmpty()) {
            all
        } else {
            val needle = query.lowercase()
            all.filter { it.name.lowercase().contains(needle) }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.page,
        topBar = {
            TopAppBar(
                title = { Text("Select recent backups") },
                navigationIcon = {
                    IconButton(onClick = { onClose(null) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (searching) {
                        IconButton(onClick = {
                            searching = false
                            query = ""
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close search")
                        }
                    } else {
                        IconButton(onClick = { searching = true }) {
                            Icon(Icons.Filled.Search, contentDescription = "Search file names")
                        }
                    }
                },
            )
        },
        bottomBar = {
            // The selection count lives in the button label so the bar stays
            // a single full-width control that can never overflow the edge.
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
                        enabled = selected.size >= 2,
                        onClick = { onClose(selected.toList()) },
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (selected.size >= 2) {
                                "Detect pattern · ${selected.size} selected"
                            } else {
                                "Detect pattern · ${selected.size} selected " +
                                    "(2–3 recommended)"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Text(
                "Tap the two or three most recent backup files — newest first, " +
                    "oldest last. Their names reveal the pattern.",
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp),
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
            AnimatedVisibility(
                visible = searching,
                enter = fadeIn(animationSpec = tween(150)),
                exit = fadeOut(animationSpec = tween(150)),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 4.dp)
                        .focusRequester(focusRequester),
                    singleLine = true,
                    placeholder = { Text("Filter file names…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear filter")
                            }
                        }
                    },
                )
            }
            if (searching && query.isNotEmpty()) {
                Row(
                    Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${visible.size} match(es)",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                    Spacer(Modifier.weight(1f))
                    if (visible.isNotEmpty()) {
                        TextButton(onClick = { selected = selected + visible.map { it.name }.toSet() }) {
                            Text("Select all shown")
                        }
                    }
                }
            }
            val all = files
            Box(Modifier.weight(1f)) {
                when {
                    all == null && error != null -> CenterBox(32.dp) {
                        Icon(
                            Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(error!!, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(16.dp))
                        OutlinedButton(onClick = { load() }) { Text("Retry") }
                    }

                    all == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }

                    all.isEmpty() -> CenterBox(32.dp) {
                        Text(
                            "This folder contains no files.",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }

                    visible.isEmpty() -> CenterBox(32.dp) {
                        Text(
                            "No file names match \"$query\".",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }

                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 24.dp),
                    ) {
                        items(visible, key = { it.path }) { file ->
                            val isSelected = file.name in selected
                            Card(
                                modifier = Modifier.padding(bottom = 8.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.card,
                                ),
                            ) {
                                ListItem(
                                    modifier = Modifier.clickable {
                                        selected = toggle(selected, file.name)
                                    },
                                    leadingContent = {
                                        Icon(
                                            if (isSelected) Icons.Rounded.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                            contentDescription = null,
                                            tint = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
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
                                            "${file.lastModified.format(pickerDate)} · " +
                                                "${formatFileSize(file.size)}",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun toggle(selected: Set<String>, name: String): Set<String> =
    if (name in selected) selected - name else selected + name

@Composable
private fun CenterBox(padding: Dp, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}
