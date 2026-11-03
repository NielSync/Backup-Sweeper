package com.danimorph.backupsweeper.kotlin.data

import com.danimorph.backupsweeper.kotlin.kAppPackage
import com.danimorph.backupsweeper.kotlin.kAppName
import com.danimorph.backupsweeper.kotlin.kAppVersion
import com.danimorph.backupsweeper.kotlin.model.CleanupRule
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** File name for a configuration backup, e.g.
 * `backup_sweeper_config_2026-10-28_07-05-03.json` — the timestamp is part
 * of the name so successive exports never overwrite each other. */
fun configFileName(at: LocalDateTime): String =
    "backup_sweeper_config_" +
        at.format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) +
        ".json"

/** Pretty-printed JSON snapshot of the app's own configuration (all rules)
 * plus metadata about the export. */
fun buildConfigExportJson(rules: List<CleanupRule>, exportedAt: Instant): String {
    val json = Json {
        encodeDefaults = true
        prettyPrint = true
        prettyPrintIndent = "  "
    }
    val timestamp = DateTimeFormatter
        .ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
        .withZone(ZoneOffset.UTC)
        .format(exportedAt)
    val root = buildJsonObject {
        put("app", kAppName)
        put("package", kAppPackage)
        put("version", kAppVersion)
        put("exportedAt", timestamp)
        put("rules", JsonArray(rules.map { json.encodeToJsonElement(it) }))
    }
    return json.encodeToString(root)
}

/** Parses a configuration export (as written by [buildConfigExportJson]) and
 * returns its rules. Throws [kotlinx.serialization.SerializationException]
 * when the content is not a valid configuration file. */
fun parseConfigImport(content: String): List<CleanupRule> {
    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    val root = json.parseToJsonElement(content).jsonObject
    val rules = root["rules"] ?: throw SerializationException("Missing rules array")
    return json.decodeFromJsonElement(rules)
}
