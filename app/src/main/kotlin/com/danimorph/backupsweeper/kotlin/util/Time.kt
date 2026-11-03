package com.danimorph.backupsweeper.kotlin.util

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The Dart app models file times as local wall-clock [DateTime]s; the port
 * keeps that semantics with [LocalDateTime] and converts through the system
 * zone where epoch millis are involved.
 */
fun millisToLocal(millis: Long): LocalDateTime =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDateTime()

fun localToMillis(value: LocalDateTime): Long =
    value.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
