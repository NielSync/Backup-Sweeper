package com.danimorph.backupsweeper.kotlin.model

import kotlinx.serialization.Serializable
import java.time.Instant
import java.util.regex.PatternSyntaxException
import kotlin.random.Random

/**
 * A single cleanup rule: match file names with a regular expression inside a
 * folder and keep only the newest entries.
 */
@Serializable
data class CleanupRule(
    /** Stable identifier used for persistence. */
    val id: String = newId(),

    /** Optional user-facing label, e.g. "App settings backups". */
    val name: String = "",

    /**
     * Filesystem path of the folder this rule operates on.
     *
     * (The Dart original also read a legacy SAF-era `treeUri` key here; that
     * key can never occur in this app's fresh storage, so it is dropped.)
     */
    val folderPath: String = "",

    /** Regular expression matched against the file name (not the full path). */
    val pattern: String = "",

    val caseSensitive: Boolean = false,

    /** How many of the newest matching files to keep; the rest are deleted. */
    val keepNewest: Int = 3,

    /** When true, a date stamp captured from the file name is used to rank
     * files instead of their modification time. */
    val parseDateFromName: Boolean = false,

    /** 1-based index of the regex capture group that holds the date stamp. */
    val dateGroup: Int = 1,

    /** [com.danimorph.backupsweeper.kotlin.engine.StampFormat] pattern used
     * to parse the captured stamp, e.g. `MMddyyyy`. */
    val dateFormat: String = "MMddyyyy",
) {
    /** Compiles [pattern], returning null when it is not a valid regex. */
    fun tryCompile(): Regex? = try {
        val options = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
        Regex(pattern, options)
    } catch (_: PatternSyntaxException) {
        null
    }

    companion object {
        fun newId(): String {
            val now = Instant.now()
            val micros = now.epochSecond * 1_000_000 + now.nano / 1_000
            return micros.toString(36) + Random.nextLong(1L shl 32).toString(36)
        }
    }
}
