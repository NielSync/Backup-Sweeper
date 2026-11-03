package com.danimorph.backupsweeper.kotlin.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.danimorph.backupsweeper.kotlin.engine.PatternInference
import com.danimorph.backupsweeper.kotlin.engine.StampFormat
import com.danimorph.backupsweeper.kotlin.model.CleanupRule
import com.danimorph.backupsweeper.kotlin.platform.StorageAccess
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.card
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.page
import com.danimorph.backupsweeper.kotlin.ui.widgets.SectionCard
import com.danimorph.backupsweeper.kotlin.util.folderLabel
import kotlinx.coroutines.launch
import java.util.regex.PatternSyntaxException
import kotlin.math.roundToInt

/**
 * Full-screen editor for creating or modifying a [CleanupRule].
 *
 * The primary flow needs no typing: pick a folder, pick the two or three
 * most recent backup files, and the pattern (including the date format) is
 * inferred. Manual tweaks live under "Advanced".
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RuleEditorScreen(
    existing: CleanupRule?,
    defaultFolderPath: String?,
    navigator: AppNavigator,
    onClose: (CleanupRule?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var pattern by rememberSaveable { mutableStateOf(existing?.pattern ?: "") }
    var dateGroupText by rememberSaveable { mutableStateOf((existing?.dateGroup ?: 1).toString()) }
    var dateFormatText by rememberSaveable { mutableStateOf(existing?.dateFormat ?: "MMddyyyy") }
    var caseSensitive by rememberSaveable { mutableStateOf(existing?.caseSensitive ?: false) }
    var parseDateFromName by rememberSaveable { mutableStateOf(existing?.parseDateFromName ?: false) }
    var keepNewest by rememberSaveable { mutableIntStateOf(existing?.keepNewest ?: 3) }
    var folderPath by rememberSaveable { mutableStateOf(existing?.folderPath ?: defaultFolderPath) }
    var exampleNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var inferenceNote by remember { mutableStateOf<String?>(null) }

    fun compile(text: String): Regex? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        val options = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
        return try {
            Regex(trimmed, options)
        } catch (_: PatternSyntaxException) {
            null
        }
    }

    val compiled = remember(pattern, caseSensitive) { compile(pattern) }
    val patternError: String? = remember(pattern, caseSensitive) {
        val trimmed = pattern.trim()
        if (trimmed.isEmpty()) {
            null
        } else {
            try {
                compile(trimmed)
                null
            } catch (error: PatternSyntaxException) {
                error.message
            }
        }
    }
    val dateFormatValue: StampFormat? = remember(dateFormatText) {
        val text = dateFormatText.trim()
        if (text.isEmpty()) {
            null
        } else {
            try {
                StampFormat(text)
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }

    // Number of capture groups in the pattern, or null when it cannot be
    // determined (group counts are only readable off an actual match, so
    // probe a few sample strings — same approach as the original).
    val patternGroupCount: Int? = remember(compiled) {
        val regex = compiled ?: return@remember null
        val probes = listOf("", "0", "a", "X", "0000", "00000000", "backup_00000000.bkp")
        for (probe in probes) {
            val match = regex.find(probe)
            if (match != null) return@remember match.groupValues.size - 1
        }
        null
    }
    val groupValid = run {
        val group = dateGroupText.toIntOrNull() ?: 0
        if (group < 1) false else patternGroupCount == null || group <= patternGroupCount
    }
    val canSave = folderPath != null &&
        pattern.trim().isNotEmpty() &&
        compiled != null &&
        (!parseDateFromName || (dateFormatValue != null && groupValid))

    fun ensureAccess(): Boolean {
        if (StorageAccess.hasStorageAccess(context)) return true
        scope.launch { snackbar.showSnackbar("Grant storage access first — the folder list needs it.") }
        StorageAccess.launchAllFilesSettings(context)
        return false
    }

    fun pickFolder() {
        if (!ensureAccess()) return
        navigator.push {
            FolderBrowserScreen(
                initialPath = folderPath,
                onClose = { path ->
                    navigator.pop()
                    if (path != null) {
                        if (path != folderPath) exampleNames = emptyList()
                        folderPath = path
                    }
                },
            )
        }
    }

    fun pickExamples() {
        val folder = folderPath
        if (folder == null) {
            scope.launch { snackbar.showSnackbar("Choose a folder first.") }
            return
        }
        navigator.push {
            ExamplePickerScreen(
                folderPath = folder,
                initial = exampleNames,
                onClose = { selected ->
                    navigator.pop()
                    if (selected != null && selected.size >= 2) {
                        val inferred = PatternInference.infer(selected)
                        if (inferred == null) {
                            scope.launch {
                                snackbar.showSnackbar(
                                    "Those names are too similar to detect a pattern — pick files " +
                                        "from the same backup scheme.",
                                )
                            }
                        } else {
                            exampleNames = selected
                            pattern = inferred.pattern
                            caseSensitive = false
                            parseDateFromName = inferred.dateFromName
                            dateFormatText =
                                if (inferred.dateFromName) inferred.dateFormat else "MMddyyyy"
                            dateGroupText = "1"
                            inferenceNote = inferred.explanation
                        }
                    }
                },
            )
        }
    }

    fun save() {
        val folder = folderPath ?: return
        if (!canSave) return
        onClose(
            CleanupRule(
                id = existing?.id ?: CleanupRule.newId(),
                name = name.trim(),
                folderPath = folder,
                pattern = pattern.trim(),
                caseSensitive = caseSensitive,
                keepNewest = keepNewest,
                parseDateFromName = parseDateFromName,
                dateGroup = dateGroupText.toIntOrNull() ?: 1,
                dateFormat = dateFormatText.trim(),
            ),
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.page,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "New rule" else "Edit rule") },
                navigationIcon = {
                    IconButton(onClick = { onClose(null) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { save() }, enabled = canSave) {
                        Icon(Icons.Filled.Check, contentDescription = "Save rule")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp),
        ) {
            SectionCard(title = "Folder") {
                ListItem(
                    modifier = Modifier.clickable { pickFolder() },
                    leadingContent = {
                        val fp = folderPath
                        Icon(
                            if (fp == null) Icons.Filled.FolderOpen else Icons.Outlined.FolderSpecial,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    headlineContent = {
                        val fp = folderPath
                        Text(
                            if (fp == null) "Choose a folder" else folderLabel(fp),
                        )
                    },
                    supportingContent = {
                        val fp = folderPath
                        Text(
                            if (fp == null) {
                                "Browse to where your backups live"
                            } else {
                                "Tap to choose a different folder"
                            },
                        )
                    },
                    trailingContent = {
                        Icon(Icons.Filled.ChevronRight, contentDescription = null)
                    },
                )
            }

            SectionCard(title = "Detect the pattern from examples") {
                if (exampleNames.isEmpty()) {
                    Text(
                        "No typing needed: select the two or three most recent " +
                            "backup files and Backup Sweeper figures out which files " +
                            "belong together.",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (example in exampleNames) {
                            ExamplePill(name = example)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(
                    onClick = { pickExamples() },
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (exampleNames.isEmpty()) "Select recent backups" else "Change examples")
                }
                inferenceNote?.let { note ->
                    Spacer(Modifier.height(12.dp))
                    Row {
                        Icon(
                            Icons.Outlined.Lightbulb,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(note, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            SectionCard(title = "Cleanup") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Keep newest", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { if (keepNewest > 1) keepNewest-- },
                        enabled = keepNewest > 1,
                    ) {
                        Icon(Icons.Outlined.RemoveCircleOutline, contentDescription = "Fewer")
                    }
                    Text(
                        "$keepNewest",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.W600),
                    )
                    IconButton(
                        onClick = { if (keepNewest < 99) keepNewest++ },
                        enabled = keepNewest < 99,
                    ) {
                        Icon(Icons.Outlined.AddCircleOutline, contentDescription = "More")
                    }
                }
                Slider(
                    value = keepNewest.toFloat(),
                    onValueChange = { keepNewest = it.roundToInt() },
                    valueRange = 1f..20f,
                    steps = 18,
                )
                Text(
                    "Everything beyond the newest $keepNewest matching " +
                        "file(s) will be deleted after a confirmation.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }

            AdvancedSection(
                name = name,
                onName = { name = it },
                pattern = pattern,
                onPattern = { pattern = it },
                patternError = patternError,
                caseSensitive = caseSensitive,
                onCaseSensitive = { caseSensitive = it },
                parseDateFromName = parseDateFromName,
                onParseDateFromName = { parseDateFromName = it },
                dateGroupText = dateGroupText,
                onDateGroupText = { dateGroupText = it },
                groupValid = groupValid,
                dateFormatText = dateFormatText,
                onDateFormatText = { dateFormatText = it },
                dateFormatValid = dateFormatValue != null,
            )
        }
    }
}

@Composable
private fun ExamplePill(name: String) {
    val scheme = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(percent = 50),
        color = scheme.secondaryContainer,
    ) {
        Text(
            name,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                color = scheme.onSecondaryContainer,
            ),
        )
    }
}

/** Collapsible section with the manual pattern editor for power users. */
@Composable
private fun AdvancedSection(
    name: String,
    onName: (String) -> Unit,
    pattern: String,
    onPattern: (String) -> Unit,
    patternError: String?,
    caseSensitive: Boolean,
    onCaseSensitive: (Boolean) -> Unit,
    parseDateFromName: Boolean,
    onParseDateFromName: (Boolean) -> Unit,
    dateGroupText: String,
    onDateGroupText: (String) -> Unit,
    groupValid: Boolean,
    dateFormatText: String,
    onDateFormatText: (String) -> Unit,
    dateFormatValid: Boolean,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "advancedChevron",
    )

    Card(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.card),
    ) {
        Column {
            Row(
                Modifier
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Advanced",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = MaterialTheme.colorScheme.primary,
                        ),
                    )
                    Text(
                        "Rule name, manual regex, case sensitivity and date format",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Icon(
                    Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    modifier = Modifier.rotate(chevronRotation),
                )
            }
            AnimatedVisibility(expanded) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = onName,
                        label = { Text("Rule name (optional)") },
                        placeholder = { Text("e.g. App settings backups") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = pattern,
                        onValueChange = onPattern,
                        textStyle = TextStyle(fontFamily = FontFamily.Monospace),
                        label = { Text("File name pattern (regular expression)") },
                        supportingText = {
                            if (patternError != null) {
                                Text(
                                    patternError,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            } else {
                                Text("Checked against each file name, e.g. backup_(\\d{8})\\.bkp")
                            }
                        },
                        isError = patternError != null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SwitchRow(
                        title = "Case sensitive",
                        checked = caseSensitive,
                        onChanged = onCaseSensitive,
                    )
                    SwitchRow(
                        title = "Parse date from file name",
                        subtitle = "Otherwise files are ranked by modified time",
                        checked = parseDateFromName,
                        onChanged = onParseDateFromName,
                    )
                    if (parseDateFromName) {
                        Row {
                            OutlinedTextField(
                                value = dateGroupText,
                                onValueChange = onDateGroupText,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                label = { Text("Capture group #") },
                                supportingText = {
                                    if (!groupValid) {
                                        Text("No such group", color = MaterialTheme.colorScheme.error)
                                    }
                                },
                                isError = !groupValid,
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(12.dp))
                            OutlinedTextField(
                                value = dateFormatText,
                                onValueChange = onDateFormatText,
                                label = { Text("Date format") },
                                supportingText = {
                                    if (!dateFormatValid) {
                                        Text(
                                            "Invalid date format",
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    } else {
                                        Text("e.g. MMddyyyy, yyyy-MM-dd")
                                    }
                                },
                                isError = !dateFormatValid,
                                singleLine = true,
                                modifier = Modifier.weight(2f),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "The numbered capture group in the pattern that holds the " +
                                "date stamp, and the pattern used to read it.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onChanged: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onChanged)
    }
}
