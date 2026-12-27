// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.maket.platform.appDataDir
import app.maket.platform.ioDispatcher
import app.maket.platform.nowMillis
import app.maket.platform.readTextFile
import app.maket.platform.writeTextFile
import app.maket.ui.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/**
 * How long the app has been in use, and each design in it: only while it is on the screen and something is being done —
 * three minutes without a touch and the clock waits. It stays on this device, in time.json.
 */
object TimeSpent {
    @Serializable
    private data class Book(
        val total: Long = 0, val designs: Map<String, Long> = emptyMap(),
        /** When the counting began, and what there was before it: in all and for each design (see [PastTime]). */
        val from: Long = 0, val before: Long = 0, val designsBefore: Map<String, Long> = emptyMap(),
        /** The hours before, as the person said them themselves (-1 = they didn't). */
        val said: Long = -1,
        /** What the system itself counts for the app (Android, Windows), counted here meanwhile included; 0 = it doesn't tell. */
        val system: Long = 0, val systemAt: Long = 0,
    )

    private const val TICK = 5_000L
    private const val IDLE = 180_000L
    private val path get() = appDataDir() + "/time.json"

    private var book by mutableStateOf(readTextFile(path)?.let { runCatching { Repository.json.decodeFromString(Book.serializer(), it) }.getOrNull() } ?: Book())
    private var touched = nowMillis()
    private var unsaved = false

    /** The app is out of sight (a phone's home screen, another app over it). */
    var away = false
        set(v) { field = v; if (!v) touched = nowMillis() }

    /** A hand on the app: a touch, the mouse, a key. */
    fun touch() { touched = nowMillis() }

    /** All the time in the app since it was first opened, in milliseconds. */
    val total: Long get() = book.total + before
    /** The part of it from before the counting began. */
    val before: Long get() = when { book.said >= 0 -> book.said; book.system > 0 -> (book.system - book.systemAt).coerceAtLeast(0); else -> book.before }
    /** Whether [before] is an estimate rather than something counted or said. */
    val guessed: Boolean get() = book.said < 0 && book.system <= 0 && book.before > 60_000
    val fromSystem: Boolean get() = book.said < 0 && book.system > 0
    val counted: Long get() = book.total

    fun of(id: String): Long = (book.designs[id] ?: 0) + (book.designsBefore[id] ?: 0)
    fun guessed(id: String): Boolean = (book.designsBefore[id] ?: 0) > 60_000

    /** The person knows better how long it was before; null — as it was worked out. */
    fun say(before: Long?) { book = book.copy(said = before ?: -1); unsaved = true }

    /** Looks back once: what the designs' histories tell of the time before the counting, and what the system has counted itself. */
    suspend fun lookBack() {
        if (book.from == 0L) {
            val from = nowMillis() - book.total
            val traces = withContext(ioDispatcher) { runCatching { Repository.traces() }.getOrDefault(emptyList()) }
            val each = traces.associate { it.id to PastTime.of(it, from) }.filterValues { it > 0 }
            book = book.copy(from = from, before = PastTime.all(traces, from), designsBefore = each)
            unsaved = true
        }
        val s = withContext(ioDispatcher) { runCatching { app.maket.platform.systemTimeInApp() }.getOrNull() } ?: 0L
        if (s > book.system) { book = book.copy(system = s, systemAt = book.total); unsaved = true }
        save()
    }

    /** Counts as long as it runs; [design] is the one open now. */
    suspend fun run(design: () -> String?) {
        var last = nowMillis()
        var since = 0L
        while (true) {
            delay(TICK)
            val now = nowMillis()
            val d = now - last
            last = now
            count(d, now, design())
            since += d
            if (since >= 30_000) { since = 0; save() }
        }
    }

    /** A stretch of [d] ms that ended at [now]. A long one is a computer that slept: it doesn't count. */
    internal fun count(d: Long, now: Long, design: String?) {
        if (away || d !in 1..TICK * 3 || now - touched > IDLE) return
        val b = book
        book = b.copy(total = b.total + d, designs = if (design == null) b.designs else b.designs + (design to (b.designs[design] ?: 0) + d))
        unsaved = true
    }

    suspend fun save() {
        if (!unsaved) return
        unsaved = false
        val b = book
        withContext(ioDispatcher) { runCatching { writeTextFile(path, Repository.json.encodeToString(Book.serializer(), b)) } }
    }

    /** "3 h 20 min", "12 min"; under a minute — in words. */
    fun words(ms: Long): String {
        val min = ms / 60_000
        val h = min / 60
        return when {
            min < 1 -> tr("less than a minute", "меньше минуты")
            h < 1 -> tr("$min min", "$min мин")
            min % 60 == 0L || h >= 100 -> tr("$h h", "$h ч")
            else -> tr("$h h ${min % 60} min", "$h ч ${min % 60} мин")
        }
    }

    /** "12.4 hours", the way game shops write it; minutes before the first hour. */
    fun hours(ms: Long): String {
        val tenths = ms / 360_000
        if (tenths < 10) return words(ms)
        val n = if (tenths >= 1000 || tenths % 10 == 0L) "${tenths / 10}" else tr("${tenths / 10}.${tenths % 10}", "${tenths / 10},${tenths % 10}")
        return tr(if (n == "1") "1 hour" else "$n hours", "$n ч")
    }
}
