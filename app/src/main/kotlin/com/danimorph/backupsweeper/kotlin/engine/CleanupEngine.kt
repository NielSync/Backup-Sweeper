package com.danimorph.backupsweeper.kotlin.engine

import com.danimorph.backupsweeper.kotlin.model.CleanupRule
import java.time.LocalDateTime

/** One file inside the folder a rule points at. */
data class FileEntry(
    val name: String,
    val lastModified: LocalDateTime,
    val size: Long,
    /** Full filesystem path, used as the deletion handle. */
    val path: String,
)

/** What will happen to a matched file when the rule is applied. */
data class CleanupDecision(
    val file: FileEntry,
    /** True for the newest entries that survive the sweep. */
    val keep: Boolean,
    /** The date the file was ranked by (name stamp when available, otherwise
     * the modification time). */
    val sortDate: LocalDateTime,
    /** True when [sortDate] was parsed from the file name. */
    val dateFromName: Boolean,
)

/** The result of applying a rule to a folder listing. */
data class CleanupPlan(
    /** Matched files sorted newest first. */
    val decisions: List<CleanupDecision>,
    /** How many files the folder contained in total. */
    val filesInFolder: Int,
) {
    val matchedCount: Int get() = decisions.size
    val keepCount: Int get() = decisions.count { it.keep }
    val deleteCount: Int get() = decisions.count { !it.keep }
}

/** Pure matching/ranking logic — no Android dependencies, so it is directly
 * unit-testable. */
object CleanupEngine {

    /**
     * Matches [files] against [rule] and marks everything beyond the newest
     * [CleanupRule.keepNewest] entries for deletion.
     *
     * When the rule parses dates from file names, the captured stamp ranks the
     * files; entries whose stamp cannot be parsed (or rules without date
     * parsing) fall back to the file's modification time.
     */
    fun plan(rule: CleanupRule, files: List<FileEntry>): CleanupPlan {
        val regExp = rule.tryCompile()
            ?: return CleanupPlan(decisions = emptyList(), filesInFolder = files.size)

        var format: StampFormat? = null
        if (rule.parseDateFromName) {
            try {
                format = StampFormat(rule.dateFormat)
            } catch (_: IllegalArgumentException) {
                format = null
            }
        }

        val keyed = ArrayList<Triple<FileEntry, LocalDateTime, Boolean>>()
        for (file in files) {
            val match = regExp.find(file.name) ?: continue

            var stamp = file.lastModified
            var fromName = false
            val f = format
            if (f != null) {
                // An unmatched group yields "" here; tryParse then rejects it,
                // which mirrors the Dart original skipping a null group.
                val raw = match.groupValues.getOrNull(rule.dateGroup)
                if (!raw.isNullOrEmpty()) {
                    val parsed = f.tryParse(raw)
                    if (parsed != null) {
                        stamp = parsed
                        fromName = true
                    }
                }
            }
            keyed.add(Triple(file, stamp, fromName))
        }

        // Stable newest-first order (ties keep the folder-listing order).
        keyed.sortByDescending { it.second }
        val decisions = keyed.mapIndexed { i, (file, stamp, fromName) ->
            CleanupDecision(
                file = file,
                keep = i < rule.keepNewest,
                sortDate = stamp,
                dateFromName = fromName,
            )
        }
        return CleanupPlan(decisions = decisions, filesInFolder = files.size)
    }
}
