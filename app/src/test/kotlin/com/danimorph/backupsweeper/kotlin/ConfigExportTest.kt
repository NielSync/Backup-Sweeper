package com.danimorph.backupsweeper.kotlin

import com.danimorph.backupsweeper.kotlin.data.buildConfigExportJson
import com.danimorph.backupsweeper.kotlin.data.configFileName
import com.danimorph.backupsweeper.kotlin.data.parseConfigImport
import com.danimorph.backupsweeper.kotlin.model.CleanupRule
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime

class ConfigExportTest {

    @Test
    fun `config file name captures a zero-padded timestamp`() {
        assertEquals(
            "backup_sweeper_config_2026-10-28_07-05-03.json",
            configFileName(LocalDateTime.of(2026, 10, 28, 7, 5, 3)),
        )
    }

    @Test
    fun `export JSON captures rules package version and timestamp`() {
        val rule = CleanupRule(
            id = "r1",
            name = "Backups",
            folderPath = "/storage/emulated/0/Backups",
            pattern = "^backup_(\\d+)\\.bkp$",
            keepNewest = 3,
            parseDateFromName = true,
            dateFormat = "MMddyyyy",
        )

        val json = buildConfigExportJson(
            listOf(rule),
            exportedAt = Instant.parse("2026-10-28T12:00:00Z"),
        )

        assertTrue(json.contains("\"exportedAt\": \"2026-10-28T12:00:00.000Z\""))
        assertTrue(json.contains(kAppPackage))
        assertTrue(json.contains("\"version\": \"$kAppVersion\""))
        assertTrue(json.contains("\"pattern\": \"^backup_(\\\\d+)\\\\.bkp$\""))
        assertTrue(json.contains("\"keepNewest\": 3"))
        assertTrue(json.contains("\"parseDateFromName\": true"))
    }

    @Test
    fun `export JSON of an empty rule list is still valid`() {
        val json = buildConfigExportJson(
            emptyList(),
            exportedAt = Instant.parse("2026-01-02T03:04:05Z"),
        )
        assertTrue(json.contains("\"rules\": []"))
    }

    @Test
    fun `import parses a written export back to the same rules`() {
        val rule = CleanupRule(
            id = "r1",
            name = "Backups",
            folderPath = "/storage/emulated/0/Backups",
            pattern = "^backup_(\\d+)\\.bkp$",
            keepNewest = 3,
            parseDateFromName = true,
            dateFormat = "MMddyyyy",
        )
        val json = buildConfigExportJson(
            listOf(rule),
            exportedAt = Instant.parse("2026-10-28T12:00:00Z"),
        )

        assertEquals(listOf(rule), parseConfigImport(json))
    }

    @Test
    fun `import of an empty rule list yields an empty list`() {
        val json = buildConfigExportJson(
            emptyList(),
            exportedAt = Instant.parse("2026-01-02T03:04:05Z"),
        )

        assertTrue(parseConfigImport(json).isEmpty())
    }

    @Test
    fun `import rejects malformed configuration files`() {
        try {
            parseConfigImport("{ not json at all")
            throw AssertionError("malformed JSON should throw")
        } catch (_: SerializationException) {
            // expected
        }
        try {
            parseConfigImport("{\"app\": \"x\"}")
            throw AssertionError("missing rules array should throw")
        } catch (_: SerializationException) {
            // expected
        }
    }
}
