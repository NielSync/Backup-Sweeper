package com.danimorph.backupsweeper.kotlin.data

import com.danimorph.backupsweeper.kotlin.engine.FileEntry
import com.danimorph.backupsweeper.kotlin.util.millisToLocal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** File operations on plain filesystem paths. Requires the storage access
 * granted through [com.danimorph.backupsweeper.kotlin.platform.StorageAccess]. */
class FileRepository {

    /**
     * Lists the regular files directly inside [folderPath] (no recursion).
     * Mirrors the Dart listing: symbolic links are skipped, per-entry stat
     * failures are skipped, and a folder that cannot be listed raises
     * [IOException].
     */
    suspend fun listFiles(folderPath: String): List<FileEntry> = withContext(Dispatchers.IO) {
        val children = File(folderPath).listFiles()
            ?: throw IOException("Could not list $folderPath")
        val entries = ArrayList<FileEntry>()
        for (child in children) {
            // followLinks: false in the original — links are not listed.
            if (Files.isSymbolicLink(child.toPath())) continue
            if (!child.isFile) continue
            val modified = try {
                child.lastModified()
            } catch (_: SecurityException) {
                0L
            }
            // 0 means the stat failed (vanished file); skip like the original.
            if (modified == 0L) continue
            entries.add(
                FileEntry(
                    name = child.name,
                    lastModified = millisToLocal(modified),
                    size = child.length(),
                    path = child.absolutePath,
                )
            )
        }
        entries
    }
}
