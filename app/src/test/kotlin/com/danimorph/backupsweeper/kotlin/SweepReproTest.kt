package com.danimorph.backupsweeper.kotlin

import com.danimorph.backupsweeper.kotlin.engine.CleanupEngine
import com.danimorph.backupsweeper.kotlin.engine.FileEntry
import com.danimorph.backupsweeper.kotlin.engine.PatternInference
import com.danimorph.backupsweeper.kotlin.model.CleanupRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * Regression for the reported sweep gap: many config backups on disk, keep
 * newest 1, yet only ~3-4 files were deleted per sweep. The inferred pattern
 * locked the examples' shared timestamp (day, hour, seconds) into the rule,
 * so it only matched a narrow slice of the scheme.
 */
class SweepReproTest {

    private fun file(name: String, mtime: LocalDateTime) =
        FileEntry(name, mtime, 128, "/storage/emulated/0/Download/$name")

    @Test
    fun `inference widens a timestamp-locked prefix to the whole scheme`() {
        val inferred = PatternInference.infer(
            listOf(
                "backup_sweeper_config_2026-11-03_22-47-11.json",
                "backup_sweeper_config_2026-11-03_22-31-11.json",
            ),
        )
        assertNotNull(inferred)
        assertEquals("^backup_sweeper_config_(.+)\\.json$", inferred!!.pattern)
        assertFalse(inferred.dateFromName)
    }

    @Test
    fun `sweep with the widened rule reaches every config on disk`() {
        // 36 config exports across 3 days and several hours of each day.
        val names = mutableListOf<String>()
        for (d in 1..3) {
            for (hh in listOf(0, 9, 14, 22)) {
                for (mm in listOf(5, 31, 47)) {
                    names.add("backup_sweeper_config_2026-11-%02d_%02d-%02d-11.json".format(d, hh, mm))
                }
            }
        }
        val files = names.mapIndexed { i, n ->
            file(n, LocalDateTime.of(2026, 11, 1 + (i % 3), (i * 7) % 24, (i * 13) % 60, 11))
        }

        val inferred = PatternInference.infer(
            listOf(
                "backup_sweeper_config_2026-11-03_22-47-11.json",
                "backup_sweeper_config_2026-11-03_22-31-11.json",
            ),
        )!!
        val plan = CleanupEngine.plan(
            CleanupRule(
                id = "repro",
                pattern = inferred.pattern,
                keepNewest = 1,
                parseDateFromName = inferred.dateFromName,
                dateFormat = inferred.dateFormat,
            ),
            files,
        )

        assertEquals(36, plan.filesInFolder)
        assertEquals(36, plan.matchedCount)
        assertEquals(35, plan.deleteCount)
    }

    @Test
    fun `widening does not over-generalize non-numeric schemes`() {
        // Middles after widening ("a"/"b") are not numeric, so the tight
        // pattern must be kept — dump1_* files must not become matches.
        val inferred = PatternInference.infer(
            listOf("dump2_a.json", "dump2_b.json"),
        )
        assertNotNull(inferred)
        assertTrue(
            "pattern must stay tight: ${inferred!!.pattern}",
            inferred.pattern == "^dump2_(.+)\\.json$" || inferred.pattern == "^dump2_(.*)\\.json$",
        )
        assertFalse(Regex(inferred.pattern).containsMatchIn("dump1_x.json"))
    }
}
