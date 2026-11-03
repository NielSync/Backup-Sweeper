package com.danimorph.backupsweeper.kotlin

import com.danimorph.backupsweeper.kotlin.engine.CleanupEngine
import com.danimorph.backupsweeper.kotlin.engine.FileEntry
import com.danimorph.backupsweeper.kotlin.engine.PatternInference
import com.danimorph.backupsweeper.kotlin.engine.StampFormat
import com.danimorph.backupsweeper.kotlin.model.CleanupRule
import com.danimorph.backupsweeper.kotlin.util.folderLabel
import com.danimorph.backupsweeper.kotlin.util.formatFileSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

private fun file(name: String, mtime: LocalDateTime, size: Int = 128) = FileEntry(
    name = name,
    lastModified = mtime,
    size = size.toLong(),
    path = "/storage/emulated/0/Backups/$name",
)

private fun rule(
    pattern: String,
    keepNewest: Int = 2,
    parseDateFromName: Boolean = false,
    dateGroup: Int = 1,
    dateFormat: String = "MMddyyyy",
) = CleanupRule(
    id = "test",
    name = "",
    folderPath = "/storage/emulated/0/Backups",
    pattern = pattern,
    keepNewest = keepNewest,
    parseDateFromName = parseDateFromName,
    dateGroup = dateGroup,
    dateFormat = dateFormat,
)

private val dt = { y: Int, m: Int, d: Int -> LocalDateTime.of(y, m, d, 0, 0) }

class CleanupEngineTest {

    @Test
    fun `date-stamped backups are ranked by the stamp in the name`() {
        val plan = CleanupEngine.plan(
            rule("backup_(\\d{8})\\.bkp", keepNewest = 2, parseDateFromName = true),
            listOf(
                file("backup_09182025.bkp", dt(2026, 1, 1)),
                file("backup_10272026.bkp", dt(2020, 1, 1)),
                file("backup_10262026.bkp", dt(2026, 10, 26)),
                file("readme.txt", dt(2026, 10, 27)),
            ),
        )

        assertEquals(3, plan.matchedCount)
        assertEquals(4, plan.filesInFolder)
        assertEquals(
            listOf("backup_10272026.bkp", "backup_10262026.bkp", "backup_09182025.bkp"),
            plan.decisions.map { it.file.name },
        )
        assertEquals(listOf(true, true, false), plan.decisions.map { it.keep })
        assertTrue(plan.decisions.all { it.dateFromName })
        assertEquals(1, plan.deleteCount)
    }

    @Test
    fun `numbered copies fall back to the modification time`() {
        val base = LocalDateTime.of(2026, 10, 27, 9, 0)
        val plan = CleanupEngine.plan(
            rule("backup( \\(\\d+\\))?\\.json", keepNewest = 1),
            listOf(
                file("backup (1).json", base.minusHours(2)),
                file("backup.json", base),
                file("backup (2).json", base.minusHours(1)),
            ),
        )

        assertEquals("backup.json", plan.decisions.first().file.name)
        assertEquals(listOf(true, false, false), plan.decisions.map { it.keep })
        assertTrue(plan.decisions.all { !it.dateFromName })
    }

    @Test
    fun `keepNewest larger than the match count keeps everything`() {
        val plan = CleanupEngine.plan(
            rule("backup_(\\d{8})\\.bkp", keepNewest = 10, parseDateFromName = true),
            listOf(
                file("backup_10272026.bkp", dt(2026, 10, 27)),
                file("backup_10262026.bkp", dt(2026, 10, 26)),
            ),
        )

        assertEquals(0, plan.deleteCount)
        assertTrue(plan.decisions.all { it.keep })
    }

    @Test
    fun `an invalid pattern produces an empty plan`() {
        val plan = CleanupEngine.plan(
            rule("backup_(\\d+\$"),
            listOf(file("backup_1.bkp", dt(2026, 1, 1))),
        )

        assertTrue(plan.decisions.isEmpty())
        assertEquals(1, plan.filesInFolder)
    }

    @Test
    fun `stamps that cannot be parsed fall back to the modified time`() {
        val plan = CleanupEngine.plan(
            rule("backup_(\\d{8})\\.bkp", keepNewest = 1, parseDateFromName = true),
            listOf(
                file("backup_99999999.bkp", dt(2020, 5, 1)),
                file("backup_10272026.bkp", dt(2019, 5, 1)),
            ),
        )

        // 10272026 parses to 2026-10-27 and wins even though its mtime is older;
        // 99999999 cannot parse and ranks by its 2020 mtime instead.
        assertEquals("backup_10272026.bkp", plan.decisions.first().file.name)
        assertTrue(plan.decisions.first().dateFromName)
        assertEquals("backup_99999999.bkp", plan.decisions.last().file.name)
        assertFalse(plan.decisions.last().dateFromName)
    }

    @Test
    fun `CleanupRule tryCompile rejects broken patterns`() {
        assertNotNull(rule("backup_(\\d{8})\\.bkp").tryCompile())
        assertNull(rule("backup_(\\d+\$").tryCompile())
    }

    @Test
    fun `folder labels are short and readable`() {
        assertEquals("Backups", folderLabel("/storage/emulated/0/Documents/Backups"))
        assertEquals("Internal storage", folderLabel("/storage/emulated/0"))
        assertEquals("SDBackups", folderLabel("/storage/0000-1118/SDBackups"))
    }

    @Test
    fun `file sizes format compactly`() {
        assertEquals("512 B", formatFileSize(512))
        assertEquals("2.0 KB", formatFileSize(2048))
        assertEquals("5.0 MB", formatFileSize(5L * 1024 * 1024))
    }

    @Test
    fun `StampFormat parses compact separator-free stamps`() {
        val format = StampFormat("MMddyyyy")
        assertEquals(LocalDateTime.of(2026, 10, 27, 0, 0), format.tryParse("10272026"))
        assertEquals(LocalDateTime.of(2026, 1, 2, 0, 0), format.tryParse("01022026"))
    }

    @Test
    fun `StampFormat parses separated stamps and date-times`() {
        assertEquals(
            LocalDateTime.of(2026, 10, 27, 0, 0),
            StampFormat("yyyy-MM-dd").tryParse("2026-10-27"),
        )
        assertEquals(
            LocalDateTime.of(2026, 10, 27, 14, 5, 30),
            StampFormat("yyyyMMdd-HHmmss").tryParse("20261027-140530"),
        )
    }

    @Test
    fun `StampFormat rejects impossible stamps`() {
        val format = StampFormat("MMddyyyy")
        assertNull("month 99, day 99", format.tryParse("99999999"))
        assertNull("February 30th", format.tryParse("02302026"))
        assertNull("wrong length", format.tryParse("1027202"))
        assertNull(format.tryParse("not-a-stamp"))
    }

    @Test
    fun `StampFormat rejects unsupported patterns`() {
        try {
            StampFormat("")
            throw AssertionError("empty format should throw")
        } catch (_: IllegalArgumentException) {
            // expected
        }
        try {
            StampFormat("MMM dd yyyy") // month names are not supported
            throw AssertionError("MMM should throw")
        } catch (_: IllegalArgumentException) {
            // expected
        }
        try {
            StampFormat("yyyy'MM") // unterminated quote
            throw AssertionError("unterminated quote should throw")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }
}

class PatternInferenceTest {

    @Test
    fun `detects MMddyyyy from date-stamped names`() {
        val inferred = PatternInference.infer(listOf("backup_10272026.bkp", "backup_10012026.bkp"))
        assertNotNull(inferred)
        assertTrue(inferred!!.dateFromName)
        assertEquals("MMddyyyy", inferred.dateFormat)
        assertEquals("^backup_(\\d+)\\.bkp$", inferred.pattern)

        val regex = Regex(inferred.pattern)
        assertTrue(regex.containsMatchIn("backup_10272026.bkp"))
        assertTrue(regex.containsMatchIn("backup_01012025.bkp"))
        assertFalse(
            "inferred patterns are anchored",
            regex.containsMatchIn("backup_10272026.bkp.old"),
        )
    }

    @Test
    fun `disambiguates day-first stamps`() {
        val inferred =
            PatternInference.infer(listOf("backup_27012026.bkp", "backup_09022026.bkp"))
        assertEquals("ddMMyyyy", inferred!!.dateFormat)
    }

    @Test
    fun `detects year-first stamps`() {
        val inferred =
            PatternInference.infer(listOf("backup_20261027.bkp", "backup_20260918.bkp"))
        assertEquals("yyyyMMdd", inferred!!.dateFormat)
    }

    @Test
    fun `detects full timestamps`() {
        val inferred = PatternInference.infer(
            listOf("backup_20261027143000.bkp", "backup_20261026103000.bkp"),
        )
        assertEquals("yyyyMMddHHmmss", inferred!!.dateFormat)
    }

    @Test
    fun `handles numbers of different width`() {
        val inferred = PatternInference.infer(listOf("backup (1).json", "backup (10).json"))
        assertEquals("^backup \\((\\d+)\\)\\.json$", inferred!!.pattern)
        assertFalse(inferred.dateFromName)
        assertTrue(Regex(inferred.pattern).containsMatchIn("backup (9).json"))
        assertTrue(Regex(inferred.pattern).containsMatchIn("backup (11).json"))
    }

    @Test
    fun `works with three examples`() {
        val inferred = PatternInference.infer(
            listOf("backup (1).json", "backup (10).json", "backup (3).json"),
        )
        assertEquals("^backup \\((\\d+)\\)\\.json$", inferred!!.pattern)
    }

    @Test
    fun `falls back to a free-form wildcard for text middles`() {
        val inferred = PatternInference.infer(listOf("report_q3.txt", "report_final.txt"))
        assertEquals("^report_(.+)\\.txt$", inferred!!.pattern)
        assertFalse(inferred.dateFromName)
    }

    @Test
    fun `returns null for identical names`() {
        assertNull(PatternInference.infer(listOf("same.txt", "same.txt")))
        assertNull(PatternInference.infer(listOf("same.txt")))
    }

    @Test
    fun `inferred pattern drives the cleanup engine end to end`() {
        val inferred = PatternInference.infer(
            listOf("backup_10272026.bkp", "backup_10202026.bkp"),
        )
        assertNotNull(inferred)
        val regex = Regex(inferred!!.pattern)
        val plan = CleanupEngine.plan(
            rule(
                inferred.pattern,
                keepNewest = 1,
                parseDateFromName = inferred.dateFromName,
                dateFormat = inferred.dateFormat,
            ),
            listOf(
                file("backup_10062026.bkp", dt(2026, 1, 1)),
                file("backup_10272026.bkp", dt(2019, 1, 1)),
                file("notes.txt", dt(2026, 10, 27)),
            ).filter { regex.containsMatchIn(it.name) },
        )

        assertEquals(2, plan.matchedCount)
        assertEquals(
            "backup_10272026.bkp",
            plan.decisions.first().file.name,
        )
        assertTrue(plan.decisions.first().keep)
        assertFalse(plan.decisions.last().keep)
    }
}
