package com.danimorph.backupsweeper.kotlin.engine

import java.time.LocalDateTime

/**
 * Derives a matching regex — and, when possible, the date format of the
 * varying stamp — from two or three example file names that follow the same
 * scheme, e.g. `backup_10272026.bkp` and `backup_10012026.bkp`.
 */
object PatternInference {

    /** The result of deriving a rule's pattern from example file names. */
    data class InferredPattern(
        /** Anchored regular expression matched against whole file names. */
        val pattern: String,
        /** True when a date stamp could be decoded from the varying part. */
        val dateFromName: Boolean,
        /** [StampFormat] pattern for the stamp, empty when [dateFromName] is false. */
        val dateFormat: String,
        /** Human-readable summary of what was inferred and how files rank. */
        val explanation: String,
    )

    private data class DateGuess(val format: String)

    fun infer(names: List<String>): InferredPattern? {
        val samples = names.map { it.trim() }.filter { it.isNotEmpty() }
        if (samples.size < 2) return null

        val shortest = samples.reduce { a, b -> if (a.length <= b.length) a else b }

        var prefix = commonPrefix(samples)
        var suffix = commonSuffix(samples)
        while (suffix.isNotEmpty() && prefix.length + suffix.length > shortest.length) {
            suffix = suffix.substring(1)
        }

        // Identical names carry no signal for a pattern.
        val initialMiddles = samples.map { it.substring(prefix.length, it.length - suffix.length) }
        if (initialMiddles.all { it.isEmpty() }) return null

        // Numbers of different widths must still match after inference, so digit
        // runs at the seam fold into the wildcard: '(1)' vs '(10)'.
        prefix = prefix.trimRightDigits()
        suffix = suffix.trimLeftDigits()
        while (suffix.isNotEmpty() && prefix.length + suffix.length > shortest.length) {
            suffix = suffix.substring(1)
        }

        // A timestamp shared by the picked examples would otherwise stay locked
        // in the prefix — picking two backups exported within the same hour
        // produced `backup_sweeper_config_2026-11-03_22-` and the rule never
        // matched the rest of the scheme. Widen by stripping the trailing
        // timestamp-like digit run, but only when the resulting middles remain
        // numeric-ish: that proves the stripped part belonged to the varying
        // stamp and not to the fixed scheme (dump2_a.json keeps its tight
        // pattern because middles "a"/"b" are not numeric).
        fun numericishMiddles(middles: List<String>): Boolean =
            middles.all { middle ->
                middle.isNotEmpty() && middle.all { it.isDigit() || it in "-_." } &&
                    middle.any { it.isDigit() }
            }

        val widenedPrefix = prefix.replace(Regex("[0-9]+(?:[-_.][0-9]+)*[-_.]?$"), "")
        if (widenedPrefix != prefix &&
            widenedPrefix.length + suffix.length <= shortest.length
        ) {
            val widenedMiddles =
                samples.map { it.substring(widenedPrefix.length, it.length - suffix.length) }
            if (numericishMiddles(widenedMiddles)) {
                prefix = widenedPrefix
            }
        }

        val widenedSuffix = suffix.replace(Regex("^[-_.]?[0-9]+(?:[-_.][0-9]+)*"), "")
        if (widenedSuffix != suffix &&
            prefix.length + widenedSuffix.length <= shortest.length
        ) {
            val widenedMiddles =
                samples.map { it.substring(prefix.length, it.length - widenedSuffix.length) }
            if (numericishMiddles(widenedMiddles)) {
                suffix = widenedSuffix
            }
        }

        while (suffix.isNotEmpty() && prefix.length + suffix.length > shortest.length) {
            suffix = suffix.substring(1)
        }

        val middles = samples.map { it.substring(prefix.length, it.length - suffix.length) }

        val allDigits = middles.all { it.isDigits() }
        val anyEmpty = middles.any { it.isEmpty() }
        val wildcard = if (allDigits) {
            if (anyEmpty) "(\\d*)" else "(\\d+)"
        } else {
            if (anyEmpty) "(.*)" else "(.+)"
        }
        val pattern = "^${escapeRegex(prefix)}$wildcard${escapeRegex(suffix)}$"

        val date = inferDate(middles)
        if (date != null) {
            return InferredPattern(
                pattern = pattern,
                dateFromName = true,
                dateFormat = date.format,
                explanation = "Matches names like \"${samples.first()}\". The stamp " +
                    "\"${middles.first()}\" is read as a date (${date.format}) and ranks " +
                    "the files.",
            )
        }
        return InferredPattern(
            pattern = pattern,
            dateFromName = false,
            dateFormat = "",
            explanation = "Matches names like \"${samples.first()}\". Files are ranked by their " +
                "modified time.",
        )
    }

    /** Tries to decode the varying parts as dates. Returns the winning format or null. */
    private fun inferDate(middles: List<String>): DateGuess? {
        // Compact all-digit stamps: 10272026, 20261027143000, …
        if (middles.all { it.isDigits() }) {
            val lengths = middles.map { it.length }
            val minLen = lengths.reduce { a, b -> if (a <= b) a else b }
            val maxLen = lengths.reduce { a, b -> if (a >= b) a else b }
            val candidates: List<String> = when {
                minLen == maxLen && maxLen == 8 -> listOf("yyyyMMdd", "ddMMyyyy", "MMddyyyy")
                minLen == maxLen && maxLen == 6 -> listOf("yyMMdd", "ddMMyy", "MMddyy")
                minLen == maxLen && maxLen == 14 -> listOf("yyyyMMddHHmmss")
                maxLen <= 2 -> listOf("MM", "dd")
                else -> return null
            }
            for (format in candidates) {
                if (middles.all { tryParse(format, it) != null }) {
                    return DateGuess(format)
                }
            }
            return null
        }

        // Separated stamps: 2026-10-27, 27.10.2026, 10-27, … every middle must
        // share the exact same separator layout and part widths.
        val shapes = middles.map { it.separatorShape() }.toSet()
        if (shapes.size != 1) return null
        val shape = shapes.first()
        if (shape.isEmpty() || shape.toSet().size != 1) return null
        val separator = shape[0].toString()

        val first = middles.first()
        val parts = first.split(separator)
        if (parts.size != 2 && parts.size != 3) return null
        val widths = parts.map { it.length }
        for (middle in middles) {
            val other = middle.split(separator)
            if (other.size != parts.size) return null
            for (i in parts.indices) {
                if (!other[i].isDigits() || other[i].length != widths[i]) return null
            }
        }

        val orders: List<List<String>> = when {
            parts.size == 2 -> listOf(listOf("M", "d"), listOf("d", "M"))
            else -> {
                val yearIndex = parts.indexOfFirst { it.length == 4 }
                when (yearIndex) {
                    0, -1 -> listOf(listOf("y", "M", "d"), listOf("y", "d", "M"))
                    2 -> listOf(listOf("M", "d", "y"), listOf("d", "M", "y"))
                    // Year in the middle: too exotic to guess.
                    else -> return null
                }
            }
        }

        for (order in orders) {
            val format = parts.indices.joinToString(separator) { i ->
                if (parts[i].length == 4) "yyyy" else order[i].repeat(parts[i].length)
            }
            if (middles.all { tryParse(format, it) != null }) {
                return DateGuess(format)
            }
        }
        return null
    }

    private fun tryParse(format: String, value: String): LocalDateTime? = try {
        StampFormat(format).tryParse(value)
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun commonPrefix(samples: List<String>): String {
        var prefix = samples.first()
        for (sample in samples.drop(1)) {
            var i = 0
            while (i < prefix.length && i < sample.length && prefix[i] == sample[i]) {
                i++
            }
            prefix = prefix.substring(0, i)
            if (prefix.isEmpty()) break
        }
        return prefix
    }

    private fun commonSuffix(samples: List<String>): String {
        var suffix = samples.first()
        for (sample in samples.drop(1)) {
            var i = 0
            while (i < suffix.length && i < sample.length &&
                suffix[suffix.length - 1 - i] == sample[sample.length - 1 - i]
            ) {
                i++
            }
            suffix = suffix.substring(suffix.length - i)
            if (suffix.isEmpty()) break
        }
        return suffix
    }

    private fun String.separatorShape(): String = this.filterNot { it.isAsciiDigit() }

    private fun String.isDigits(): Boolean = isNotEmpty() && all { it.isAsciiDigit() }

    private fun Char.isAsciiDigit(): Boolean = code in 0x30..0x39

    private fun String.trimRightDigits(): String {
        var end = length
        while (end > 0 && this[end - 1].isAsciiDigit()) {
            end--
        }
        return substring(0, end)
    }

    private fun String.trimLeftDigits(): String {
        var start = 0
        while (start < length && this[start].isAsciiDigit()) {
            start++
        }
        return substring(start)
    }

    /**
     * Escapes regex metacharacters the way Dart's `RegExp.escape` does, so the
     * inferred pattern strings look identical to the original app's.
     */
    private val metaChars = "\\^$.|?*+()[]{}".toSet()

    internal fun escapeRegex(text: String): String = buildString {
        for (ch in text) {
            if (ch in metaChars) append('\\')
            append(ch)
        }
    }
}
