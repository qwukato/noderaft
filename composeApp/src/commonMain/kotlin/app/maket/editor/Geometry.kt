// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Pt
import app.maket.model.Seg
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/** One segment of a contour: a line (c1 == null) or a cubic curve. */
class CSeg(val from: Offset, val c1: Offset?, val c2: Offset?, val to: Offset) {
    val isLine get() = c1 == null
    fun at(t: Float): Offset {
        if (c1 == null || c2 == null) return from + (to - from) * t
        val u = 1 - t
        return from * (u * u * u) + c1 * (3 * u * u * t) + c2 * (3 * u * t * t) + to * (t * t * t)
    }
    /** Dense polyline approximation including both ends. */
    val samples: List<Offset> by lazy { if (isLine) listOf(from, to) else (0..40).map { at(it / 40f) } }
    val length: Float by lazy { samples.zipWithNext { a, b -> (b - a).getDistance() }.sum() }
}

class Contour(val segs: List<CSeg>, val closed: Boolean)

private fun dir(a: Offset, b: Offset): Offset {
    val d = b - a
    val l = d.getDistance()
    return if (l < 1e-5f) Offset.Zero else d / l
}

/** Direction at the end of a polyline (last non-degenerate piece). */
private fun endDir(p: List<Offset>): Offset {
    for (i in p.size - 1 downTo 1) { val d = dir(p[i - 1], p[i]); if (d != Offset.Zero) return d }
    return Offset.Zero
}
private fun startDir(p: List<Offset>): Offset {
    for (i in 1 until p.size) { val d = dir(p[i - 1], p[i]); if (d != Offset.Zero) return d }
    return Offset.Zero
}

/** Point and tangent at arc-length [dist] from the start of the polyline. */
private fun along(p: List<Offset>, dist: Float): Pair<Offset, Offset> {
    var left = dist
    for (i in 1 until p.size) {
        val l = (p[i] - p[i - 1]).getDistance()
        if (l >= left && l > 0f) return (p[i - 1] + (p[i] - p[i - 1]) * (left / l)) to dir(p[i - 1], p[i])
        left -= l
    }
    return p.last() to endDir(p)
}

/** Sub-polyline between arc lengths [d0] and [d1]. */
private fun slice(p: List<Offset>, d0: Float, d1: Float): List<Offset> {
    val out = mutableListOf(along(p, d0).first)
    var acc = 0f
    for (i in 1 until p.size) {
        acc += (p[i] - p[i - 1]).getDistance()
        if (acc > d0 && acc < d1) out += p[i]
    }
    out += along(p, d1).first
    return out
}

/**
 * Writes the contours into [path], rounding each vertex by a true circular arc of the radius given by [radiusAt]
 * (vertex index across all contours). Curved neighbours are trimmed along their length, so rounding also
 * works where two curves meet — e.g. the notch of two merged circles.
 */
fun Path.addContours(contours: List<Contour>, smoothing: Float = 0f, radiusAt: (Int) -> Float) {
    val xi = smoothing.coerceIn(0f, 1f)
    var base = 0
    for (c in contours) {
        val segs = c.segs
        val m = segs.size
        if (m == 0) continue
        val vCount = if (c.closed) m else m + 1
        // Corner geometry per vertex
        val trimIn = FloatArray(m)   // trimmed length at the end of segment j
        val trimOut = FloatArray(m)  // trimmed length at the start of segment j
        val arcs = arrayOfNulls<Array<Offset>>(vCount)
        for (v in 0 until vCount) {
            val inSeg = if (c.closed) (v - 1 + m) % m else v - 1
            val outSeg = if (c.closed) v else if (v < m) v else -1
            if (inSeg < 0 || outSeg < 0) continue
            val r = radiusAt(base + v)
            if (r <= 0.01f) continue
            val a = segs[inSeg]
            val b = segs[outSeg]
            val tin = endDir(a.samples)
            val tout = startDir(b.samples)
            if (tin == Offset.Zero || tout == Offset.Zero) continue
            val cosT = (tin.x * tout.x + tin.y * tout.y).coerceIn(-1f, 1f)
            val phi = acos(cosT) // turning angle
            if (phi < 0.03f || phi > PI.toFloat() - 0.01f) continue
            var d = r * tan(phi / 2f)
            val maxIn = a.length * (if (!c.closed && inSeg == 0) 1f else 0.5f)
            val maxOut = b.length * (if (!c.closed && outSeg == m - 1) 1f else 0.5f)
            d = min(d, min(maxIn, maxOut)).coerceAtLeast(0f)
            if (d < 0.01f) continue
            val rEff = d / tan(phi / 2f)
            val (pa, ta) = along(a.samples.asReversed(), d).let { it.first to -it.second }
            val (pb, tb) = along(b.samples, d)
            val k = 4f / 3f * tan(phi / 4f) * rEff
            // Corner smoothing: the curve starts earlier on the side and eases into a shorter arc (as in Figma and iOS)
            val room = min(maxIn, maxOut)
            val p = if (xi > 0f && a.isLine && b.isLine) min(d * (1f + xi), room) else d
            val ease = if (d > 0f) (p / d - 1f).coerceIn(0f, 1f) else 0f
            if (ease > 0.01f) {
                val beta = phi / 2f * ease
                val turn = if (tin.x * tout.y - tin.y * tout.x > 0f) 1f else -1f
                val nIn = Offset(-ta.y, ta.x) * turn
                val nOut = Offset(-tb.y, tb.x) * turn
                // Where the arc proper begins and ends, and where its tangents there meet the sides
                val a0 = pa + ta * (rEff * sin(beta)) + nIn * (rEff * (1f - cos(beta)))
                val a1 = pb - tb * (rEff * sin(beta)) + nOut * (rEff * (1f - cos(beta)))
                val q0 = pa + ta * (rEff * tan(beta / 2f))
                val q1 = pb - tb * (rEff * tan(beta / 2f))
                val s0 = pa - ta * (p - d)
                val s1 = pb + tb * (p - d)
                val mid = phi - 2f * beta
                val km = 4f / 3f * tan(mid / 4f) * rEff
                val t0 = ta * cos(beta) + nIn * sin(beta)
                val t1 = tb * cos(beta) - nOut * sin(beta)
                arcs[v] = arrayOf(s0, s0 + (q0 - s0) * (2f / 3f), q0, a0, a0 + t0 * km, a1 - t1 * km, a1, q1, s1 + (q1 - s1) * (2f / 3f), s1)
                trimIn[inSeg] = p
                trimOut[outSeg] = p
                continue
            }
            arcs[v] = arrayOf(pa, pa + ta * k, pb - tb * k, pb)
            trimIn[inSeg] = d
            trimOut[outSeg] = d
        }
        // Emit
        fun emitSeg(j: Int) {
            val s = segs[j]
            val t0 = trimOut[j]
            val t1 = trimIn[j]
            if (s.isLine) {
                val e = if (t1 > 0f) along(s.samples, s.length - t1).first else s.to
                lineTo(e.x, e.y)
            } else if (t0 == 0f && t1 == 0f) {
                cubicTo(s.c1!!.x, s.c1.y, s.c2!!.x, s.c2.y, s.to.x, s.to.y)
            } else {
                slice(s.samples, t0, s.length - t1).drop(1).forEach { lineTo(it.x, it.y) }
            }
        }
        fun emitArc(v: Int) {
            val a = arcs[v] ?: return
            for (q in 1 until a.size step 3) cubicTo(a[q].x, a[q].y, a[q + 1].x, a[q + 1].y, a[q + 2].x, a[q + 2].y)
        }
        val start = arcs[0]?.last() ?: segs[0].from
        moveTo(start.x, start.y)
        for (j in 0 until m) {
            emitSeg(j)
            val v = j + 1
            if (c.closed) emitArc(v % m) else if (v < vCount - 1) emitArc(v)
        }
        if (c.closed) close()
        base += vCount
    }
}

/** Corner vertices in the order used by [Node.cornerRadii] (world coordinates, unrotated). */
fun Node.cornerVertices(): List<Offset> = when (type) {
    NodeType.RECT, NodeType.FRAME, NodeType.IMAGE -> listOf(Offset(x, y), Offset(x + w, y), Offset(x + w, y + h), Offset(x, y + h))
    NodeType.POLYGON, NodeType.STAR -> polygonPoints(x, y)
    NodeType.PATH, NodeType.LINE -> if (segs.isNotEmpty()) segContours(x, y).flatMap { c ->
        if (c.closed) c.segs.map { it.from } else c.segs.map { it.from } + c.segs.last().to
    } else points.map { Offset(x + it.x, y + it.y) }
    else -> emptyList()
}

/** True when the vertex has a visible corner (worth showing a radius control). */
fun Node.sharpVertexIndices(): List<Int> {
    if (type == NodeType.PATH && segs.isNotEmpty()) {
        var base = 0
        val out = mutableListOf<Int>()
        for (c in segContours(x, y)) {
            val m = c.segs.size
            val vCount = if (c.closed) m else m + 1
            for (v in 0 until vCount) {
                val inSeg = if (c.closed) (v - 1 + m) % m else v - 1
                val outSeg = if (c.closed) v else if (v < m) v else -1
                if (inSeg < 0 || outSeg < 0) continue
                val tin = endDir(c.segs[inSeg].samples)
                val tout = startDir(c.segs[outSeg].samples)
                if (acos((tin.x * tout.x + tin.y * tout.y).coerceIn(-1f, 1f)) > 0.12f) out += base + v
            }
            base += vCount
        }
        return out
    }
    return cornerVertices().indices.toList()
}

fun Node.polygonPoints(l: Float, t: Float): List<Offset> {
    val n = sides.coerceIn(3, 60)
    val cx = l + w / 2f
    val cy = t + h / 2f
    val count = if (type == NodeType.STAR) n * 2 else n
    return (0 until count).map { i ->
        val ang = -PI / 2 + 2 * PI * i / count
        val k = if (type == NodeType.STAR && i % 2 == 1) innerRatio.coerceIn(0.05f, 1f) else 1f
        Offset(cx + (w / 2f) * k * cos(ang).toFloat(), cy + (h / 2f) * k * sin(ang).toFloat())
    }
}

fun polylineContour(pts: List<Offset>, closed: Boolean): Contour {
    val segs = mutableListOf<CSeg>()
    for (i in 0 until pts.size - 1) segs += CSeg(pts[i], null, null, pts[i + 1])
    if (closed && pts.size > 2) segs += CSeg(pts.last(), null, null, pts.first())
    return Contour(segs, closed && pts.size > 2)
}

fun Node.segContours(l: Float, t: Float): List<Contour> {
    val out = mutableListOf<Contour>()
    var cur = mutableListOf<CSeg>()
    var start = Offset(l, t)
    var pos = start
    fun flush(closed: Boolean) {
        if (closed && cur.isNotEmpty()) {
            if ((pos - start).getDistance() > 0.01f) cur += CSeg(pos, null, null, start)
            else if (cur.size > 1 && cur.last().isLine && (cur.last().to - start).getDistance() <= 0.01f && cur.last().length < 0.01f) cur.removeAt(cur.lastIndex)
        }
        if (cur.isNotEmpty()) out += Contour(cur, closed)
        cur = mutableListOf()
    }
    for (s in segs) {
        val q = s.p
        when (s.k) {
            0 -> { flush(false); start = Offset(l + q[0], t + q[1]); pos = start }
            1 -> { val e = Offset(l + q[0], t + q[1]); if ((e - pos).getDistance() > 0.001f) cur += CSeg(pos, null, null, e); pos = e }
            2 -> {
                val c = Offset(l + q[0], t + q[1]); val e = Offset(l + q[2], t + q[3])
                cur += CSeg(pos, pos + (c - pos) * (2f / 3f), e + (c - e) * (2f / 3f), e); pos = e
            }
            3 -> { val e = Offset(l + q[4], t + q[5]); cur += CSeg(pos, Offset(l + q[0], t + q[1]), Offset(l + q[2], t + q[3]), e); pos = e }
            else -> { flush(true); pos = start }
        }
    }
    flush(false)
    return out
}

/** Auto (Catmull-Rom) handles for the legacy "smooth" mode and for new smooth points. */
fun autoHandles(pts: List<Pt>, closed: Boolean, i: Int): Pt {
    val n = pts.size
    val p = pts[i]
    val prev = if (i > 0) pts[i - 1] else if (closed) pts[n - 1] else null
    val next = if (i < n - 1) pts[i + 1] else if (closed) pts[0] else null
    if (prev == null && next == null) return p
    val a = prev ?: p
    val b = next ?: p
    val tx = (b.x - a.x) / 6f
    val ty = (b.y - a.y) / 6f
    return p.copy(ix = if (prev != null) -tx else 0f, iy = if (prev != null) -ty else 0f, ox = if (next != null) tx else 0f, oy = if (next != null) ty else 0f)
}

fun Node.pointContour(l: Float, t: Float): Contour {
    val pts = if (smooth && points.none { it.hasHandles }) points.indices.map { autoHandles(points, closed, it) } else points
    val n = pts.size
    val segs = mutableListOf<CSeg>()
    val count = if (closed && n > 2) n else n - 1
    for (i in 0 until count) {
        val a = pts[i]
        val b = pts[(i + 1) % n]
        val from = Offset(l + a.x, t + a.y)
        val to = Offset(l + b.x, t + b.y)
        segs += if (a.ox == 0f && a.oy == 0f && b.ix == 0f && b.iy == 0f) CSeg(from, null, null, to)
        else CSeg(from, Offset(from.x + a.ox, from.y + a.oy), Offset(to.x + b.ix, to.y + b.iy), to)
    }
    return Contour(segs, closed && n > 2)
}

fun Node.radiusAt(i: Int): Float {
    val v = cornerRadii.getOrNull(i)
    if (v != null && v >= 0f) return v
    if (type == NodeType.STAR && i % 2 == 1 && innerCorner >= 0f) return innerCorner
    return cornerRadius
}

@Suppress("unused")
private fun unused() = abs(0f)
