// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.data

/**
 * The time spent before the app began to count it (1.15), told by what it left behind: a design keeps a copy of itself every ten
 * minutes it is worked on. Copies that follow each other closely are one sitting. An estimate, and said to be one.
 */
internal object PastTime {
    private const val MIN = 60_000L
    /** Copies further apart than this belong to two sittings. */
    private const val GAP = 25 * MIN
    /** What the first copy of a sitting stands for: the work before the next one, or all of a short sitting. */
    private const val ALONE = 5 * MIN
    private const val DAY = 24 * 60 * MIN
    /** No day is taken for more than this when guessing about copies that are gone. */
    private const val DAY_MOST = 4 * 60 * MIN

    /** What is known of a design: when it was made and last changed (0 = unknown), and when its copies were kept. */
    class Trace(val id: String, val created: Long, val updated: Long, val copies: List<Long>, val pruned: Boolean)

    /** Stretches of work, from – to. */
    fun sittings(stamps: List<Long>): List<LongRange> {
        val out = ArrayList<LongRange>()
        for (t in stamps.sorted()) {
            val last = out.lastOrNull()
            if (last != null && t - last.last <= GAP) out[out.size - 1] = last.first..maxOf(last.last, t) else out += (t - ALONE)..t
        }
        return out
    }

    private fun List<LongRange>.long() = sumOf { it.last - it.first }

    /** The work on one design up to [until]; the days whose copies are gone are taken to be like those that are known. */
    fun of(t: Trace, until: Long): Long {
        val stamps = (t.copies + listOf(t.created, t.updated)).filter { it in 1..until }
        val seen = sittings(stamps).long()
        val first = t.copies.filter { it <= until }.minOrNull() ?: return seen
        if (!t.pruned || t.created <= 0 || first - t.created < DAY / 4) return seen
        val last = stamps.max()
        val perDay = (seen.toDouble() / maxOf(last - first, DAY / 4) * DAY).coerceAtMost(DAY_MOST.toDouble())
        // (the older a gap, the less is known of it: half of what the known days say)
        return seen + (perDay * (first - t.created) / DAY / 2).toLong()
    }

    /** All designs together: hours spent with two of them open aren't counted twice. */
    fun all(traces: List<Trace>, until: Long): Long {
        val known = traces.flatMap { t -> sittings((t.copies + listOf(t.created, t.updated)).filter { it in 1..until }) }.sortedBy { it.first }
        var sum = 0L; var end = Long.MIN_VALUE
        for (r in known) { if (r.last <= end) continue; sum += r.last - maxOf(r.first, end); end = r.last }
        return sum + traces.sumOf { t -> of(t, until) - sittings((t.copies + listOf(t.created, t.updated)).filter { it in 1..until }).long() }
    }
}

/** Time in front of an app, as Windows counts it for its Start menu: the values of the UserAssist key, `reg query` as it prints them. */
internal fun userAssistMillis(printed: String, isOurs: (String) -> Boolean): Long {
    var sum = 0L
    for (line in printed.lineSequence()) {
        val at = line.indexOf("REG_BINARY"); if (at < 0) continue
        val name = line.substring(0, at).trim().map { c -> when (c) { in 'a'..'z' -> 'a' + (c - 'a' + 13) % 26; in 'A'..'Z' -> 'A' + (c - 'A' + 13) % 26; else -> c } }.joinToString("")
        if (!isOurs(name)) continue
        val hex = line.substring(at + 10).trim()
        if (hex.length < 32) continue
        // (72 bytes: … 12…15 is how long it was in front, in milliseconds)
        val ms = (0 until 4).sumOf { i -> (hex.substring(24 + i * 2, 26 + i * 2).toIntOrNull(16) ?: 0).toLong() shl (8 * i) }
        if (ms in 1..3_000_000_000L) sum += ms
    }
    return sum
}
