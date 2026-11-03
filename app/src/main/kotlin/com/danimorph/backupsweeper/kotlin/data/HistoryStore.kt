package com.danimorph.backupsweeper.kotlin.data

import com.danimorph.backupsweeper.kotlin.engine.FileEntry
import com.danimorph.backupsweeper.kotlin.util.localToMillis
import com.danimorph.backupsweeper.kotlin.util.millisToLocal
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.LocalDateTime

/** One deleted file kept in the app cache so it can be restored. */
@Serializable
data class HistoryEntry(
    val id: String = "",
    val name: String = "",
    val originalPath: String = "",
    val folderPath: String = "",
    val size: Long = 0,
    @SerialName("lastModified") val lastModifiedMillis: Long = 0,
    @SerialName("deletedAt") val deletedAtMillis: Long = 0,
    val ruleId: String = "",
    val ruleName: String = "",
) {
    val lastModified: LocalDateTime get() = millisToLocal(lastModifiedMillis)
    val deletedAt: LocalDateTime get() = millisToLocal(deletedAtMillis)
}

/**
 * Undo history: before a matched file is deleted, a copy is placed in the
 * app's cache directory (`<root>/files`) and recorded in `<root>/index.json`.
 * Copies live there until the entry is restored or the history is cleared
 * manually (or Android evicts the cache under storage pressure — that is
 * inherent to a cache location).
 *
 * The Dart original exposed suspend-style async APIs around the same blocking
 * file work; here the methods are plain blocking calls and the UI runs them
 * on [kotlinx.coroutines.Dispatchers.IO].
 */
class HistoryStore(cacheDir: File) {

    // The Dart store lives at <cacheDir>/history; the caller passes the cache
    // directory (context.cacheDir in the app, a temp dir in the tests).
    private val root: File = File(cacheDir, "history")

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    private fun indexFile() = File(root, "index.json")

    private fun filesDir() = File(root, "files")

    private fun backupFile(entry: HistoryEntry) = File(filesDir(), "${entry.id}_${entry.name}")

    /** Lists recorded entries, oldest deletions first. */
    fun entries(): List<HistoryEntry> {
        val index = indexFile()
        if (!index.exists()) return emptyList()
        return try {
            json.decodeFromString(index.readText())
        } catch (_: SerializationException) {
            // A corrupt index is replaced by the next recorded deletion.
            emptyList()
        }
    }

    /** Copies [file] into the cache archive and then deletes the original.
     *
     * Returns true only when the copy succeeded and the original is gone; a
     * failed copy leaves the original untouched. */
    fun backupThenDelete(file: FileEntry, ruleId: String, ruleName: String): Boolean {
        val now = Instant.now()
        val id = (now.epochSecond * 1_000_000 + now.nano / 1_000).toString(36)
        val entry = HistoryEntry(
            id = id,
            name = file.name,
            originalPath = file.path,
            folderPath = dirOf(file.path),
            size = file.size,
            lastModifiedMillis = localToMillis(file.lastModified),
            deletedAtMillis = System.currentTimeMillis(),
            ruleId = ruleId,
            ruleName = ruleName,
        )

        val backup = backupFile(entry)
        try {
            filesDir().mkdirs()
            Files.copy(
                File(file.path).toPath(),
                backup.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: IOException) {
            return false
        }

        try {
            Files.delete(File(file.path).toPath())
        } catch (_: IOException) {
            try {
                Files.deleteIfExists(backup.toPath())
            } catch (_: IOException) {
                // Leave the stray copy; clear() removes it eventually.
            }
            return false
        }

        val all = entries().toMutableList()
        all.add(entry)
        writeEntries(all)
        return true
    }

    /** Restores an entry to its original location and drops it from the
     * history. Refuses to overwrite a file that now exists at the original
     * path. */
    fun restore(entry: HistoryEntry): Boolean {
        val backup = backupFile(entry)
        if (!backup.exists()) return false
        if (File(entry.originalPath).exists()) return false

        try {
            val original = File(entry.originalPath)
            original.parentFile?.mkdirs()
            Files.copy(backup.toPath(), original.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (_: IOException) {
            return false
        }

        try {
            Files.deleteIfExists(backup.toPath())
        } catch (_: IOException) {
            // The copy-back already succeeded; drop the entry anyway below.
        }

        writeEntries(entries().filterNot { it.id == entry.id })
        return true
    }

    /** Removes every entry and its cached file copies. */
    fun clear() {
        root.deleteRecursively()
    }

    /** Permanently deletes the cached copies of [toDelete] and drops them from
     * the index. Returns how many entries were removed (copies that were
     * already gone count as removed — the entry cannot be restored anyway). */
    fun deleteEntries(toDelete: List<HistoryEntry>): Int {
        if (toDelete.isEmpty()) return 0
        for (entry in toDelete) {
            try {
                Files.deleteIfExists(backupFile(entry).toPath())
            } catch (_: IOException) {
                // Keep dropping the entry even if its copy resists deletion;
                // clear() removes strays eventually.
            }
        }
        val ids = toDelete.map { it.id }.toSet()
        writeEntries(entries().filterNot { it.id in ids })
        return toDelete.size
    }

    private fun writeEntries(all: List<HistoryEntry>) {
        val index = indexFile()
        index.parentFile?.mkdirs()
        // flush semantics of the original (writeAsString flush: true).
        FileOutputStream(index).use { out ->
            out.write(json.encodeToString(all).toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
    }

    companion object {
        private fun dirOf(path: String): String {
            val slash = path.lastIndexOf('/')
            val backslash = path.lastIndexOf('\\')
            val cut = maxOf(slash, backslash)
            return if (cut <= 0) "" else path.substring(0, cut)
        }
    }
}
