package com.danimorph.backupsweeper.kotlin.util

import java.util.Locale

// Small path/string helpers for display.

/** Short human-readable label for a folder path, e.g.
 * `/storage/emulated/0/Documents/Backups` → `Backups`. */
fun folderLabel(path: String): String {
    val segments = path.split('/', '\\').filter { it.isNotEmpty() }
    if (segments.isEmpty()) return path
    val last = segments.last()
    if (segments.size >= 2 && last == "0" && segments[segments.size - 2] == "emulated") {
        return "Internal storage"
    }
    return last
}

/** Parent directory of [path], or '/' when there is none. */
fun parentFolder(path: String): String {
    val index = path.lastIndexOf('/')
    if (index <= 0) return "/"
    return path.substring(0, index)
}

/** Compact human-readable file size. */
fun formatFileSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.ROOT, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.ROOT, "%.1f MB", mb)
    return String.format(Locale.ROOT, "%.2f GB", mb / 1024.0)
}
