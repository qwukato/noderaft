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
    private data class Book(val total: Long = 0, val designs: Map<String, Long> = emptyMap())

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

    /** In milliseconds. */
    val total: Long get() = book.total
    fun of(id: String): Long = book.designs[id] ?: 0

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
        book = b.copy(total = b.total + d, designs = if (design == null) b.designs else b.designs + (design to of(design) + d))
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
