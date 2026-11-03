package com.danimorph.backupsweeper.kotlin.engine

import java.time.DateTimeException
import java.time.LocalDateTime
import java.util.regex.Pattern

/**
 * Strict parser for date stamps embedded in file names, driven by a
 * DateFormat-style pattern (`MMddyyyy`, `yyyy-MM-dd`, …).
 *
 * Common date formatters read numeric fields greedily, so they cannot handle
 * compact, separator-free stamps: `MMddyyyy` fails on `10272026`. This class
 * instead compiles the pattern into a regex with fixed-width digit groups and
 * matches the *whole* stamp — a direct port of the Dart `StampFormat`.
 */
class StampFormat(rawPattern: String) {

    /** The original pattern, as given (trimmed). */
    val pattern: String = rawPattern.trim()

    private data class Field(val component: Component, val minDigits: Int, val maxDigits: Int)

    private enum class Component { YEAR, MONTH, DAY, HOUR, MINUTE, SECOND }

    private val fields: List<Field>
    private val regex: Regex

    init {
        if (pattern.isEmpty()) {
            throw IllegalArgumentException("Date format is empty")
        }

        val parsed = ArrayList<Field>()
        val regexSource = StringBuilder()
        var i = 0
        while (i < pattern.length) {
            val char = pattern[i]

            // Quoted text is a literal.
            if (char == '\'') {
                val close = pattern.indexOf('\'', i + 1)
                if (close < 0) {
                    throw IllegalArgumentException("Unmatched ' in date format")
                }
                regexSource.append(Pattern.quote(pattern.substring(i + 1, close)))
                i = close + 1
                continue
            }

            if (isAsciiLetter(char)) {
                var run = 0
                while (i + run < pattern.length && pattern[i + run] == char) {
                    run++
                }
                val field = fieldFor(char, run)
                    ?: throw IllegalArgumentException(
                        "Unsupported date format field \"$char\" (run of $run)"
                    )
                parsed.add(field)
                regexSource.append(
                    if (field.minDigits == field.maxDigits) {
                        "(\\d{${field.minDigits}})"
                    } else {
                        "(\\d{${field.minDigits},${field.maxDigits}})"
                    }
                )
                i += run
                continue
            }

            regexSource.append(Pattern.quote(char.toString()))
            i++
        }

        fields = parsed
        // \A/\z mirror Dart's ^/$ semantics (no before-final-newline match).
        regex = Regex("\\A${regexSource}\\z")
    }

    /**
     * Parses [input], returning null when it does not match the pattern or
     * holds impossible values (month 99, Feb 30, …). When the pattern carries
     * no year, the current year is assumed.
     */
    fun tryParse(input: String): LocalDateTime? {
        val match = regex.find(input) ?: return null

        var year = LocalDateTime.now().year
        var month = 1
        var day = 1
        var hour = 0
        var minute = 0
        var second = 0

        for (g in fields.indices) {
            val value = match.groupValues[g + 1].toInt()
            when (fields[g].component) {
                Component.YEAR -> year = if (value < 100) 2000 + value else value
                Component.MONTH -> month = value
                Component.DAY -> day = value
                Component.HOUR -> hour = value
                Component.MINUTE -> minute = value
                Component.SECOND -> second = value
            }
        }

        // LocalDateTime.of rejects impossible dates outright (the Dart
        // original normalized then round-tripped to the same effect).
        return try {
            LocalDateTime.of(year, month, day, hour, minute, second)
        } catch (_: DateTimeException) {
            null
        }
    }

    private fun fieldFor(char: Char, run: Int): Field? = when (char) {
        'y' -> when (run) {
            4 -> Field(Component.YEAR, 4, 4)
            2 -> Field(Component.YEAR, 2, 2)
            else -> null
        }
        'M', 'd', 'H', 'm', 's' -> {
            val component = when (char) {
                'M' -> Component.MONTH
                'd' -> Component.DAY
                'H' -> Component.HOUR
                'm' -> Component.MINUTE
                else -> Component.SECOND
            }
            when (run) {
                1 -> Field(component, 1, 2)
                2 -> Field(component, 2, 2)
                else -> null
            }
        }
        else -> null
    }

    private fun isAsciiLetter(char: Char): Boolean {
        val code = char.code
        return (code in 65..90) || (code in 97..122)
    }
}
