// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.model

import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A component made larger or smaller the way a designer would do it: what must keep its measures (texts, icons, circles,
 * switches, hairlines) stays exactly as it is, and the room between those things grows or shrinks — along each side on
 * its own. Backgrounds, rows, tracks and pills stretch with the room they hold, so a row stays round its text, a pill
 * stays a pill and a circle a circle, however far the handles are pulled.
 */
fun List<Node>.stretchRoom(rootId: String, w: Float, h: Float, how: RoomRule = RoomRule()): List<Node> {
    val root = firstOrNull { it.id == rootId } ?: return this
    val inside = descendantIds(rootId)
    // Only the component's own layers are looked at
    if (size > inside.size + 1) {
        val now = filter { it.id == rootId || it.id in inside }.map { if (it.id == rootId) it.copy(parentId = null) else it }.stretchRoom(rootId, w, h, how).associateBy { it.id }
        return map { n -> now[n.id]?.let { if (n.id == rootId) it.copy(parentId = n.parentId) else it } ?: n }
    }
    val parts = filter { it.id in inside && it.visible }
    val xs = if (abs(w - root.w) < 0.5f) null else Seams.of(root, parts, false, w, how)
    val ys = if (abs(h - root.h) < 0.5f) null else Seams.of(root, parts, true, h, how)
    if (xs == null && ys == null) return this
    val out = map { n ->
        if (n.id != rootId && n.id !in inside) return@map n
        val turned = n.id != rootId && n.rotation != 0f
        fun side(s: Seams?, at: Float, size: Float, stiff: Boolean): Pair<Float, Float> {
            if (s == null) return at to size
            if (stiff) { val c = at + size / 2f; return s.map(c) - size / 2f to size }
            val a = s.map(at); val b = s.map(at + size)
            return a to max(b - a, 0f)
        }
        val (nx, nw) = side(xs, n.x, n.w, turned || n.id != rootId && n.stiff(false, root, how) != null && n.type != NodeType.TEXT)
        val (ny, nh) = side(ys, n.y, n.h, turned || n.id != rootId && n.stiff(true, root, how) != null)
        if (abs(nw - n.w) < 0.01f && abs(nh - n.h) < 0.01f) return@map n.copy(x = nx, y = ny)
        if (n.type == NodeType.TEXT) return@map n.copy(x = nx, y = ny, w = nw)
        val m = n.scaledInto(Rect(n.x, n.y, n.x + n.w, n.y + n.h), Rect(nx, ny, nx + nw, ny + nh))
        // Round ends stay round ends
        val full = min(n.w, n.h) / 2f
        val now = min(nw, nh) / 2f
        fun corner(r: Float) = if (r >= full - 0.6f && full > 0f) now else min(r, now)
        m.copy(cornerRadius = corner(n.cornerRadius), cornerRadii = n.cornerRadii.map { if (it >= 0f) corner(it) else it })
    }
    // Rows that lay themselves out keep doing so where that gives the very same picture; the rest hold what they have
    val before = associateBy { it.id }
    val byId = out.associateBy { it.id }
    val kids = out.groupBy { it.parentId }
    val tuned = out.map { n ->
        val l = n.layout
        if (l == null || l.direction == LayoutDirection.NONE || n.id != rootId && n.id !in inside) return@map n
        val o = before.getValue(n.id)
        if (abs(o.w - n.w) < 0.01f && abs(o.h - n.h) < 0.01f) return@map n
        val k = kids[n.id].orEmpty().filter { it.visible && !it.absolute }
        if (k.isEmpty()) return@map n.copy(layout = l.copy(hug = false, hugW = null, hugH = null))
        val row = l.direction == LayoutDirection.HORIZONTAL
        val gap = if (k.size < 2) l.gap else k.zipWithNext { a, b -> if (row) b.x - a.x - a.w else b.y - a.y - a.h }.average().toFloat()
        n.copy(layout = l.copy(
            hug = false, hugW = null, hugH = null, gap = gap,
            paddingH = if (row) k.first().x - n.x else min(l.paddingH, (n.w - k.maxOf { it.w }) / 2f).coerceAtLeast(0f),
            paddingV = if (row) min(l.paddingV, (n.h - k.maxOf { it.h }) / 2f).coerceAtLeast(0f) else k.first().y - n.y,
        ))
    }
    val laid = tuned.applyAutoLayout().associateBy { it.id }
    val broken = HashSet<String>()
    for (n in tuned) {
        val a = byId[n.id] ?: continue
        val b = laid[n.id] ?: continue
        if (n.id !in inside) continue
        if (abs(a.x - b.x) > 1f || abs(a.y - b.y) > 1f || abs(a.w - b.w) > 1f || abs(a.h - b.h) > 1f) {
            var p = n.parentId
            while (p != null && (p in inside || p == rootId)) { broken += p; p = byId[p]?.parentId }
        }
    }
    return tuned.map { if (it.id in broken && it.layout != null) it.copy(layout = null) else it }
}

/**
 * How a component's room is shared out sideways: [wideFirst] — the widest room takes most (rows of a list, a menu); [bare] — only
 * the frame grows; [loose] — layers other parts don't have to make way for; [squares] — square parts keep their size.
 */
class RoomRule(val wideFirst: Boolean = false, val bare: Boolean = false, val loose: Set<String> = emptySet(), val squares: Boolean = true)

/** Where a layer may not change along one side: the part of it that must keep its size, or null if all of it may stretch. */
private fun Node.stiff(vertical: Boolean, root: Node, how: RoomRule): ClosedFloatingPointRange<Float>? {
    val at = if (vertical) y else x
    val size = if (vertical) h else w
    val across = if (vertical) w else h
    val whole = at..(at + size)
    val side = if (vertical) root.h else root.w
    if (rotation != 0f) { val c = at + size / 2f; val r = max(w, h) / 2f; return if (max(w, h) < side * 0.6f) (c - r)..(c + r) else null }
    return when (type) {
        NodeType.TEXT -> when {
            vertical || autoWidth -> whole
            // A text box of its own width: the words begin where they begin, the box may grow
            textAlign == TextAlignment.CENTER -> { val c = at + size / 2f; val r = min(size, text.length * fontSize * 0.55f) / 2f; (c - r)..(c + r) }
            textAlign == TextAlignment.RIGHT -> (at + size - min(size, text.length * fontSize * 0.55f))..(at + size)
            else -> at..(at + min(size, text.length * fontSize * 0.55f))
        }
        NodeType.GROUP -> null
        else -> {
            val even = across > 0f && size / across in 0.77f..1.3f
            when {
                size <= 6f -> whole
                // Small bars: a sheet's handle, a tab's underline
                across <= 6f -> if (size < side * 0.4f) whole else null
                type == NodeType.ELLIPSE && even -> whole
                type == NodeType.PATH || type == NodeType.LINE || type == NodeType.POLYGON || type == NodeType.STAR || type == NodeType.IMAGE ->
                    if (max(w, h) / min(w, h) < 3f && size < side * 0.9f) whole else null
                // Round and square buttons, avatars, app tiles, a dial
                size / max(across, 1f) in 0.9f..1.1f && cornerRadius >= min(w, h) / 2f - 1f -> whole
                even && how.squares && painted() && (size <= 66f && size < side * 0.97f || size <= 100f && size < side * 0.5f) -> whole
                // Small round-ended buttons and markers inside something larger
                h <= 44f && w > h && cornerRadius >= h / 2f - 1f && w < root.w * 0.45f && h < root.h * 0.7f -> whole
                // Switches
                w <= 72f && h <= 36f && cornerRadius >= h / 2f - 1f && w > h -> whole
                else -> null
            }
        }
    }
}

/** Something of its own is seen, not only what it holds. */
private fun Node.painted() = strokes.any { it.visible } || effects.any { it.visible } || fills.any { it.visible && (it.type != FillType.SOLID || (it.color ushr 24) and 0xFF > 6) }

/** One side of a component as stiff pieces and the room between them. */
private class Seams(private val from: FloatArray, private val to: FloatArray) {
    fun map(v: Float): Float {
        val n = from.size
        if (v <= from[0]) return v - from[0] + to[0]
        if (v >= from[n - 1]) return v - from[n - 1] + to[n - 1]
        for (i in 1 until n) if (v <= from[i]) {
            val d = from[i] - from[i - 1]
            return if (d < 0.0001f) to[i] else to[i - 1] + (to[i] - to[i - 1]) * (v - from[i - 1]) / d
        }
        return v
    }

    companion object {
        fun of(root: Node, parts: List<Node>, vertical: Boolean, size: Float, how: RoomRule): Seams {
            val a = if (vertical) root.y else root.x
            val old = if (vertical) root.h else root.w
            val b = a + old
            val stiff = parts.filter { vertical || it.name !in how.loose }.mapNotNull { it.stiff(vertical, root, how) }
                .map { max(it.start, a)..min(it.endInclusive, b) }.filter { it.endInclusive > it.start }.sortedBy { it.start }
            // Room between the stiff pieces
            val room = ArrayList<ClosedFloatingPointRange<Float>>()
            var end = a
            for (s in stiff) { if (s.start > end + 0.01f) room += end..s.start; end = max(end, s.endInclusive) }
            if (b > end + 0.01f) room += end..b
            val delta = size - old
            fun len(r: ClosedFloatingPointRange<Float>) = r.endInclusive - r.start
            // Nothing painted behind the parts (a check box with its words, a row of icons): they stay where they begin
            val bare = !vertical && how.bare || !vertical && !root.painted() && parts.none { it.type != NodeType.TEXT && it.painted() && it.w > max(old * 0.3f, 48f) && it.w > it.h * 1.35f }
            val total = room.sumOf { len(it).toDouble() }.toFloat()
            if (bare || total < 1f) return if (bare) Seams(floatArrayOf(a, b), floatArrayOf(a, b)).widened(delta, b) else Seams(floatArrayOf(a, a, b, b), floatArrayOf(a, a + delta / 2f, b + delta / 2f, b + delta)).sane(a, b, delta)
            // Everything gives way alike (a list's rows: the wide room after the words first), down to a third
            val grow = delta > 0f
            val d = if (grow) delta else max(delta, -total * 0.67f)
            val weight = room.map { val l = len(it); if (grow && !vertical && how.wideFirst) l * l else l }
            val sum = weight.sum()
            val from = ArrayList<Float>(); val to = ArrayList<Float>()
            from += a; to += a
            var shift = 0f
            room.forEachIndexed { i, r ->
                from += r.start; to += r.start + shift
                shift += d * weight[i] / sum
                from += r.endInclusive; to += r.endInclusive + shift
            }
            from += b; to += b + shift
            return Seams(from.toFloatArray(), to.toFloatArray())
        }

    }

    /** The parts stay, only the frame's far edge moves. */
    private fun widened(delta: Float, b: Float) = Seams(floatArrayOf(from[0], b - 0.02f, b), floatArrayOf(to[0], b - 0.02f, max(b + delta, from[0] + 1f)))
    private fun sane(a: Float, b: Float, delta: Float) = Seams(floatArrayOf(a, a + 0.02f, b - 0.02f, b), floatArrayOf(a, a + max(delta, 0f) / 2f, b + max(delta, 0f) / 2f, b + max(delta, 0f)))
}
