package com.danimorph.backupsweeper.kotlin.data

import android.content.Context
import androidx.core.content.edit
import com.danimorph.backupsweeper.kotlin.model.CleanupRule
import kotlinx.serialization.json.Json

/** Persists the list of rules as JSON in shared preferences. */
class RuleStore(context: Context) {

    private val prefs =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // Same resilience as the Dart store: unknown keys ignored, nulls coerced
    // to defaults, all defaults written like Dart's toJson, corrupt data → [].
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    fun load(): List<CleanupRule> = try {
        val raw = prefs.getString(KEY, null)
        if (raw.isNullOrEmpty()) emptyList() else json.decodeFromString(raw)
    } catch (_: Exception) {
        // Corrupt data should never brick the app; start fresh.
        emptyList()
    }

    fun save(rules: List<CleanupRule>) {
        prefs.edit { putString(KEY, json.encodeToString(rules)) }
    }

    /** Folder of the most recently saved rule, used to pre-select the folder
     * for the next rule so the flow starts one tap ahead. */
    fun loadLastFolder(): String? = prefs.getString(LAST_FOLDER_KEY, null)

    fun saveLastFolder(path: String) {
        prefs.edit { putString(LAST_FOLDER_KEY, path) }
    }

    /** SAF tree URI of the user-chosen configuration backup folder, if set.
     * Exports write there directly and the import picker opens there. */
    fun loadBackupFolder(): String? = prefs.getString(BACKUP_FOLDER_KEY, null)

    fun saveBackupFolder(uri: String?) {
        prefs.edit {
            if (uri == null) remove(BACKUP_FOLDER_KEY) else putString(BACKUP_FOLDER_KEY, uri)
        }
    }

    companion object {
        const val PREFS_NAME = "backup_sweeper_prefs"
        const val BACKUP_FOLDER_KEY = "backup_folder_v1"
        private const val KEY = "rules_v1"
        private const val LAST_FOLDER_KEY = "last_folder_v1"
    }
}
