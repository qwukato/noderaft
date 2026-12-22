// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathIterator
import androidx.compose.ui.graphics.PathSegment
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.maket.model.EffectType
import app.maket.model.FillType
import app.maket.model.LayerBlend
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.allEffects
import app.maket.model.center
import app.maket.model.matrix3dValues
import app.maket.model.rotatePoint
import app.maket.platform.drawBlurredLayer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Live 3D of a layer: a real solid. The layer's outline (exact for shapes, traced from its pixels for text, photos,
 * groups and anything with an outside stroke) is extruded back, its edges are rounded, every side is lit by one light
 * and coloured by what the layer itself paints there. The face is the layer, drawn live through the 3D matrix.
 * The whole solid is one mesh, one draw call, whatever its thickness; the outline is kept between frames, so turning a
 * layer only projects points. Shadows, blur, glass, tints and blend modes act on the finished object, not on slices.
 */

// ------------------------------------------------------------------------------------------------- the outline

/**
 * The solid of one layer, relative to the layer's centre, before it is turned. Contours run with the inside on their
 * right (clockwise on screen; holes the other way).
 */
internal class SolidShape(
    val n: Int,
    val px: FloatArray, val py: FloatArray,
    /** Unit bisector pointing inside × its miter: moving by d along it moves both edges inside by d. */
    val ix: FloatArray, val iy: FloatArray,
    /** How far inside each point may go before the outline would fold over itself. */
    val limit: FloatArray,
    /** Normals (outward) at the start and at the end of the edge that starts at each point. */
    val nsx: FloatArray, val nsy: FloatArray, val nex: FloatArray, val ney: FloatArray,
    val next: IntArray,
    val starts: IntArray,
    /** Rings from the face's rim to the back's rim: inset, z, and the profile's normal (outward part, z part). */
    val inset: FloatArray, val z: FloatArray, val no: FloatArray, val nz: FloatArray,
    /** What the layer paints at each ring's points (ARGB); null = [plain] everywhere. */
    val colors: Array<IntArray>?,
    val plain: Int,
    /** Signed area of the outline (positive). */
    val area: Float,
    /** One simple convex contour: its visible sides never cover each other, no sorting needed. */
    val convex: Boolean,
) {
    val rings get() = inset.size
    /** How opaque the material is, 0..255. */
    val alpha: Int = if (colors == null) plain ushr 24 else colors.maxOf { r -> r.maxOf { it ushr 24 } }
}

/** Everything a solid is made from; equal inputs (whatever the turn, light and place) reuse it. */
private class SolidEntry(val key: Node, val kids: List<Node>, val flat: Node, val stamp: Int, val shape: SolidShape?) {
    val x get() = flat.x
    val y get() = flat.y
}

/** Kept per open file (in its [ImageCache]). */
internal class SolidCache {
    private val map = LinkedHashMap<String, SolidEntry>()

    fun get(node: Node, flat: Node, tree: Map<String?, List<Node>>, env: RenderEnv): SolidShape? {
        val key = flat.copy(x = 0f, y = 0f, name = "", parentId = null, interactions = emptyList(), reaction = null, overlay = null, depth = node.depth, bevel = node.bevel, depthColor = node.depthColor, camera = 0f)
        val kids = if (node.isContainer) descendants(node.id, tree) else emptyList()
        val stamp = env.imageCache.loaded * 31 + FontRegistry.version.value.hashCode()
        val old = map[node.id]
        if (old != null && old.stamp == stamp && old.key == key && sameKids(old, kids, flat.x, flat.y)) {
            // Only turned: the very same face, with its text already laid out and its outline built
            if (old.x == flat.x && old.y == flat.y) node.cachedFlat = old.flat
            return old.shape
        }
        val shape = runCatching { buildSolid(node, flat, tree, env) }.getOrNull()
        map.remove(node.id)
        map[node.id] = SolidEntry(key, kids, flat, stamp, shape)
        while (map.size > 64) map.remove(map.keys.first())
        return shape
    }

    /** The layers inside are the same, only carried along with it. */
    private fun sameKids(e: SolidEntry, kids: List<Node>, x: Float, y: Float): Boolean {
        if (e.kids.size != kids.size) return false
        for (i in kids.indices) {
            val a = e.kids[i]; val b = kids[i]
            if (a === b && x == e.x && y == e.y) continue
            if (abs((a.x - e.x) - (b.x - x)) > 0.05f || abs((a.y - e.y) - (b.y - y)) > 0.05f) return false
            if (a !== b && a.copy(x = b.x, y = b.y) != b) return false
        }
        return true
    }
}

internal fun descendants(id: String, tree: Map<String?, List<Node>>): List<Node> {
    val out = ArrayList<Node>()
    fun go(p: String) { tree[p]?.forEach { out += it; if (it.isContainer) go(it.id) } }
    go(id)
    return out
}

/** Effects that belong to the layer's own surface; the rest (shadows, blurs, glass, tints) act on the whole object. */
private fun EffectType.onSurface() = this == EffectType.INNER_SHADOW || this == EffectType.NOISE

/** The layer as it is painted on the solid's face: upright, opaque, without its object-wide effects. */
internal fun Node.flatFace(): Node {
    (cachedFlat as? Node)?.let { return it }
    return copy(
        tiltX = 0f, tiltY = 0f, depth = 0f, bevel = 0f, gloss = 0f, lightDir = 0f, depthShade = 0f, opacity = 1f, blend = LayerBlend.NORMAL, shadow = null, isMask = false,
        effects = allEffects().filter { it.visible && it.type.onSurface() },
    ).also { cachedFlat = it }
}

private class Pts { val x = ArrayList<Float>(); val y = ArrayList<Float>(); fun add(a: Float, b: Float) { x += a; y += b }; val size get() = x.size }

/** The path as polylines, curves cut finely enough to look smooth when lit. */
private fun Path.polylines(cx: Float, cy: Float, rot: Float): List<Pts> {
    val out = ArrayList<Pts>()
    var cur = Pts()
    val c = Offset(cx, cy)
    var lx = 0f; var ly = 0f
    fun put(x: Float, y: Float) {
        val p = rotatePoint(Offset(x, y), c, rot)
        cur.add(p.x - cx, p.y - cy)
        lx = x; ly = y
    }
    fun flush() { if (cur.size >= 3) out += cur; cur = Pts() }
    val it = iterator(PathIterator.ConicEvaluation.AsQuadratics, 0.1f)
    while (it.hasNext()) {
        val s = it.next()
        val q = s.points
        when (s.type) {
            PathSegment.Type.Move -> { flush(); put(q[0], q[1]) }
            PathSegment.Type.Line -> put(q[2], q[3])
            PathSegment.Type.Quadratic, PathSegment.Type.Cubic -> {
                val cubic = s.type == PathSegment.Type.Cubic
                val x0 = q[0]; val y0 = q[1]
                val ex = if (cubic) q[6] else q[4]; val ey = if (cubic) q[7] else q[5]
                val c1x = if (cubic) q[2] else x0 + (q[2] - x0) * 2f / 3f; val c1y = if (cubic) q[3] else y0 + (q[3] - y0) * 2f / 3f
                val c2x = if (cubic) q[4] else ex + (q[2] - ex) * 2f / 3f; val c2y = if (cubic) q[5] else ey + (q[3] - ey) * 2f / 3f
                fun turn(ax: Float, ay: Float, bx: Float, by: Float): Float {
                    val la = hypot(ax, ay); val lb = hypot(bx, by)
                    if (la < 1e-4f || lb < 1e-4f) return 0f
                    return kotlin.math.acos(((ax * bx + ay * by) / (la * lb)).coerceIn(-1f, 1f))
                }
                val t = turn(c1x - x0, c1y - y0, c2x - c1x, c2y - c1y) + turn(c2x - c1x, c2y - c1y, ex - c2x, ey - c2y)
                val steps = ceil(t / 0.13f).toInt().coerceIn(2, 40)
                for (k in 1..steps) {
                    val u = k / steps.toFloat(); val v = 1f - u
                    val a = v * v * v; val b = 3f * v * v * u; val d = 3f * v * u * u; val e = u * u * u
                    put(a * x0 + b * c1x + d * c2x + e * ex, a * y0 + b * c1y + d * c2y + e * ey)
                }
            }
            PathSegment.Type.Close -> flush()
            else -> {}
        }
    }
    flush()
    return out
}

/** Drops repeated and in-line points; [tol] is the largest shift allowed. */
private fun Pts.simplified(tol: Float): Pts {
    var n = size
    val a = Pts()
    for (i in 0 until n) {
        val m = a.size
        if (m > 0 && hypot(x[i] - a.x[m - 1], y[i] - a.y[m - 1]) < 0.02f) continue
        a.add(x[i], y[i])
    }
    while (a.size > 1 && hypot(a.x[0] - a.x[a.size - 1], a.y[0] - a.y[a.size - 1]) < 0.02f) { a.x.removeAt(a.size - 1); a.y.removeAt(a.y.size - 1) }
    n = a.size
    if (n < 4) return a
    // Douglas–Peucker on the closed line, cut at two far points
    val keep = BooleanArray(n)
    var far = 0
    for (i in 1 until n) if (hypot(a.x[i] - a.x[0], a.y[i] - a.y[0]) > hypot(a.x[far] - a.x[0], a.y[far] - a.y[0])) far = i
    keep[0] = true; keep[far] = true
    val stack = ArrayList<IntArray>()
    stack += intArrayOf(0, far); stack += intArrayOf(far, n)
    while (stack.isNotEmpty()) {
        val (s, e) = stack.removeAt(stack.size - 1)
        val ax = a.x[s]; val ay = a.y[s]; val bx = a.x[e % n]; val by = a.y[e % n]
        val dx = bx - ax; val dy = by - ay
        val l2 = dx * dx + dy * dy
        var worst = tol; var at = -1
        for (i in s + 1 until e) {
            val t = if (l2 < 1e-6f) 0f else (((a.x[i] - ax) * dx + (a.y[i] - ay) * dy) / l2).coerceIn(0f, 1f)
            val d = hypot(a.x[i] - ax - dx * t, a.y[i] - ay - dy * t)
            if (d > worst) { worst = d; at = i }
        }
        if (at > 0) { keep[at] = true; stack += intArrayOf(s, at); stack += intArrayOf(at, e) }
    }
    val r = Pts()
    for (i in 0 until n) if (keep[i]) r.add(a.x[i], a.y[i])
    return r
}

private fun Pts.area(): Float {
    var s = 0f
    for (i in 0 until size) { val j = (i + 1) % size; s += x[i] * y[j] - x[j] * y[i] }
    return s / 2f
}

private fun Pts.holds(qx: Float, qy: Float): Boolean {
    var inside = false
    var j = size - 1
    for (i in 0 until size) {
        if ((y[i] > qy) != (y[j] > qy) && qx < (x[j] - x[i]) * (qy - y[i]) / (y[j] - y[i]) + x[i]) inside = !inside
        j = i
    }
    return inside
}

private fun Pts.reversed(): Pts = Pts().also { r -> for (i in size - 1 downTo 0) r.add(x[i], y[i]) }

/**
 * The edge of an alpha mask (marching squares, with the crossing placed by the pixels' own anti-aliasing).
 * Contours keep the inside on their right.
 */
private fun traceMask(px: IntArray, w: Int, h: Int): List<Pts> {
    val gw = w + 2; val gh = h + 2
    fun a(x: Int, y: Int): Int = if (x < 1 || y < 1 || x > w || y > h) 0 else (px[(y - 1) * w + x - 1] ushr 24)
    val cut = 128
    // Edges: horizontal (x,y)-(x+1,y) first, vertical (x,y)-(x,y+1) after them
    val nEdge = gw * gh
    val next = IntArray(nEdge * 2) { -1 }
    for (y in 0 until gh - 1) for (x in 0 until gw - 1) {
        val c = (if (a(x, y) >= cut) 1 else 0) or (if (a(x + 1, y) >= cut) 2 else 0) or (if (a(x + 1, y + 1) >= cut) 4 else 0) or (if (a(x, y + 1) >= cut) 8 else 0)
        if (c == 0 || c == 15) continue
        val t = y * gw + x; val b = (y + 1) * gw + x; val l = nEdge + y * gw + x; val r = nEdge + y * gw + x + 1
        when (c) {
            1 -> next[t] = l; 2 -> next[r] = t; 4 -> next[b] = r; 8 -> next[l] = b
            3 -> next[r] = l; 6 -> next[b] = t; 12 -> next[l] = r; 9 -> next[t] = b
            7 -> next[b] = l; 11 -> next[r] = b; 13 -> next[t] = r; 14 -> next[l] = t
            5 -> { next[t] = l; next[b] = r }
            10 -> { next[r] = t; next[l] = b }
        }
    }
    val out = ArrayList<Pts>()
    for (s in next.indices) {
        if (next[s] < 0) continue
        val p = Pts()
        var e = s
        while (next[e] >= 0) {
            val v = e >= nEdge
            val k = if (v) e - nEdge else e
            val x = k % gw; val y = k / gw
            val a0 = a(x, y); val a1 = if (v) a(x, y + 1) else a(x + 1, y)
            val f = if (a0 == a1) 0.5f else ((cut - 0.5f - a0) / (a1 - a0)).coerceIn(0f, 1f)
            // Pixel centres sit at (x - 1) + 0.5
            if (v) p.add(x - 0.5f, y - 0.5f + f) else p.add(x - 0.5f + f, y - 0.5f)
            val n = next[e]; next[e] = -1; e = n
        }
        if (p.size >= 6) out += p
    }
    return out
}

/** The layer's own pixels in a small picture: for tracing its edge and for the colours of its sides. */
private class Raster(val px: IntArray, val w: Int, val h: Int, val left: Float, val top: Float, val k: Float) {
    /** The mean of the layer's solid pixels, for a point with none around it. */
    private val mean: Int by lazy {
        var r = 0L; var g = 0L; var b = 0L; var n = 0; var top = 0
        for (c in px) { val a = c ushr 24; top = max(top, a); if (a >= 60) { r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF; n++ } }
        if (n == 0) 0 else (top shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }

    /** The colour at a point relative to the layer's centre: its solid pixels there, averaged (grain doesn't smear along the sides). */
    fun at(x: Float, y: Float): Int {
        val ux = ((x - left) * k).toInt()
        val uy = ((y - top) * k).toInt()
        for (reach in 1..3) {
            var peak = 0
            for (dy in -reach..reach) for (dx in -reach..reach) {
                val xx = ux + dx; val yy = uy + dy
                if (xx in 0 until w && yy in 0 until h) peak = max(peak, px[yy * w + xx] ushr 24)
            }
            if (peak < 60) continue
            var r = 0; var g = 0; var b = 0; var n = 0
            for (dy in -reach..reach) for (dx in -reach..reach) {
                val xx = ux + dx; val yy = uy + dy
                if (xx !in 0 until w || yy !in 0 until h) continue
                val c = px[yy * w + xx]
                if ((c ushr 24) >= peak - 24) { r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF; n++ }
            }
            if (n > 0) return (peak shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
        }
        return mean
    }
}

private fun rasterOf(flat: Node, tree: Map<String?, List<Node>>, env: RenderEnv, side: Int): Raster? {
    val b = subtreeBounds(flat, tree).inflate(2f + (flat.strokes.filter { it.visible }.maxOfOrNull { it.width } ?: 0f) * 2f)
    if (b.width < 0.5f || b.height < 0.5f || !b.width.isFinite() || !b.height.isFinite()) return null
    val k = min(side / max(b.width, b.height), 4f)
    val w = ceil(b.width * k).toInt().coerceIn(1, side + 1)
    val h = ceil(b.height * k).toInt().coerceIn(1, side + 1)
    val bmp = ImageBitmap(w, h)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(bmp), Size(w.toFloat(), h.toFloat())) {
        scale(k, k, Offset.Zero) {
            translate(-b.left, -b.top) {
                drawNode(flat, tree, RenderEnv(env.measurer, env.images, env.imageCache, hiddenTextId = env.hiddenTextId, pixelScale = k, trackBackdrop = false, cacheBackdrops = false, rawPhotos = env.rawPhotos, photos = 2))
            }
        }
    }
    val px = IntArray(w * h)
    app.maket.platform.readPixelsArgb(bmp, px, 0, 0, w, h)
    val c = flat.center()
    return Raster(px, w, h, b.left - c.x, b.top - c.y, k)
}

private fun buildSolid(node: Node, flat: Node, tree: Map<String?, List<Node>>, env: RenderEnv): SolidShape? {
    val c = flat.center()
    val depth = node.depth.coerceIn(0f, 2000f)
    val bevel = if (depth <= 0f) 0f else node.bevel.coerceIn(0f, min(depth, max(flat.w, flat.h)))
    val kids = tree[node.id].orEmpty()
    val strokes = flat.strokes.any { it.visible && it.width > 0f }
    val outside = flat.strokes.any { it.visible && it.width > 0f && it.align != 1 }
    val shapeLike = when (flat.type) {
        NodeType.RECT, NodeType.ELLIPSE, NodeType.POLYGON, NodeType.STAR -> true
        NodeType.PATH -> flat.closed || flat.segs.any { it.k == 4 }
        NodeType.FRAME -> flat.clip || kids.isEmpty()
        NodeType.IMAGE -> true
        else -> false
    }
    val fills = flat.fills.filter { it.visible }
    // A plain colour needs no pixels at all
    val plain = shapeLike && !strokes && kids.isEmpty() && flat.type != NodeType.IMAGE && flat.effects.isEmpty() && fills.all { it.type == FillType.SOLID }
    var raster: Raster? = null
    var exact = shapeLike && !outside
    if (node.depthColor == 0L && !plain || !exact) {
        raster = rasterOf(flat, tree, env, if (exact) 160 else 480) ?: return null
        // A cut-out photo: its own silhouette, not its box
        if (exact && flat.type == NodeType.IMAGE) {
            val r = raster
            val holes = r.px.count { (it ushr 24) < 200 } / r.px.size.toFloat()
            val box = r.k * r.k * flat.w * flat.h / r.px.size
            if (holes > 1f - box * (if (flat.rotation == 0f) 0.97f else 0.9f) + (if (flat.cornerRadius > 0f || flat.cornerRadii.any { it > 0f }) 0.2f else 0.02f)) {
                exact = false
                raster = rasterOf(flat, tree, env, 480) ?: return null
            }
        }
    }
    // The rounding of the edges is the same all around, corners of the outline included (a die, not a picture frame)
    fun roundedPlan(): Node = when (flat.type) {
        NodeType.RECT, NodeType.FRAME, NodeType.IMAGE, NodeType.POLYGON, NodeType.STAR ->
            if (bevel <= 0f) flat else flat.copy(cornerRadius = max(flat.cornerRadius, bevel), cornerRadii = flat.cornerRadii.map { if (it >= 0f) max(it, bevel) else it })
        else -> flat
    }
    var loops: List<Pts>
    if (exact) {
        val path = roundedPlan().outline()
        val evenOdd = path.fillType == PathFillType.EvenOdd
        loops = path.polylines(c.x, c.y, flat.rotation).map { it.simplified(0.04f) }.filter { it.size >= 3 && abs(it.area()) > 0.5f }
        // Inside on the right: outer contours clockwise, holes the other way
        loops = loops.mapIndexed { i, l ->
            var inside = 0
            loops.forEachIndexed { j, o -> if (i != j && o.holds(l.x[0], l.y[0])) inside += if (evenOdd || (o.area() > 0f) != (l.area() > 0f)) 1 else 2 }
            val hole = inside % 2 == 1
            if ((l.area() > 0f) == !hole) l else l.reversed()
        }
    } else {
        val r = raster ?: return null
        loops = traceMask(r.px, r.w, r.h).filter { abs(it.area()) > 6f }.map { l ->
            val p = Pts()
            for (i in 0 until l.size) p.add(l.x[i] / r.k + r.left, l.y[i] / r.k + r.top)
            p.simplified(0.22f / r.k)
        }.filter { it.size >= 3 }
    }
    if (loops.isEmpty()) return null
    // Very busy outlines (a photo of leaves) get coarser rather than slow
    var tol = 0.3f
    while (loops.sumOf { it.size } > 1400 && tol < 20f) { loops = loops.map { it.simplified(tol) }.filter { it.size >= 3 }; tol *= 1.8f }

    val n = loops.sumOf { it.size }
    val px = FloatArray(n); val py = FloatArray(n); val next = IntArray(n); val prev = IntArray(n)
    val starts = IntArray(loops.size)
    var o = 0
    loops.forEachIndexed { li, l ->
        starts[li] = o
        for (i in 0 until l.size) { px[o + i] = l.x[i]; py[o + i] = l.y[i]; next[o + i] = o + (i + 1) % l.size; prev[o + (i + 1) % l.size] = o + i }
        o += l.size
    }
    // Outward normal of each edge (inside on the right of the travel)
    val ex = FloatArray(n); val ey = FloatArray(n)
    for (i in 0 until n) {
        val dx = px[next[i]] - px[i]; val dy = py[next[i]] - py[i]
        val l = max(1e-5f, hypot(dx, dy))
        ex[i] = dy / l; ey[i] = -dx / l
    }
    val nsx = FloatArray(n); val nsy = FloatArray(n); val nex = FloatArray(n); val ney = FloatArray(n)
    val ix = FloatArray(n); val iy = FloatArray(n)
    val crease = cos(38f * PI.toFloat() / 180f)
    var convex = loops.size == 1
    for (i in 0 until n) {
        val p = prev[i]
        val dot = ex[p] * ex[i] + ey[p] * ey[i]
        var mx = ex[p] + ex[i]; var my = ey[p] + ey[i]
        val ml = hypot(mx, my)
        if (ml < 1e-3f) { mx = ex[i]; my = ey[i] } else { mx /= ml; my /= ml }
        val miter = 1f / max(0.34f, mx * ex[i] + my * ey[i])
        ix[i] = -mx * miter; iy[i] = -my * miter
        if (dot > crease) { nsx[i] = mx; nsy[i] = my; nex[p] = mx; ney[p] = my }
        else { nsx[i] = ex[i]; nsy[i] = ey[i]; nex[p] = ex[p]; ney[p] = ey[p] }
        if (ex[p] * ey[i] - ey[p] * ex[i] < -0.01f) convex = false
    }
    // Rings of the profile: a quarter round at the front, the straight side, a quarter round at the back
    val front = min(bevel, depth)
    val back = min(bevel, max(0f, depth - front))
    fun steps(b: Float) = ceil(sqrt(b) * 1.3f).toInt().coerceIn(3, 10)
    val inset = ArrayList<Float>(); val zz = ArrayList<Float>(); val no = ArrayList<Float>(); val nz = ArrayList<Float>()
    if (front > 0.25f) {
        val k = steps(front)
        for (i in 0..k) { val a = i / k.toFloat() * PI.toFloat() / 2f; inset += front * (1f - sin(a)); zz += -front * (1f - cos(a)); no += sin(a); nz += cos(a) }
    } else { inset += 0f; zz += 0f; no += 1f; nz += 0f }
    if (depth > 0f) {
        if (back > 0.25f) {
            val k = steps(back)
            for (i in 0..k) { val a = i / k.toFloat() * PI.toFloat() / 2f; inset += back * (1f - cos(a)); zz += -(depth - back) - back * sin(a); no += cos(a); nz += -sin(a) }
        } else { inset += 0f; zz += -depth; no += 1f; nz += 0f }
    }
    // How far in each point may go
    val limit = FloatArray(n) { Float.MAX_VALUE }
    val deepest = max(front, back)
    if (deepest > 0.25f) {
        fun clear(i: Int, d: Float): Boolean {
            val x = px[i] + ix[i] * d; val y = py[i] + iy[i] * d
            val need = d * 0.985f - 0.02f
            val n2 = need * need
            for (e in 0 until n) {
                val ax = px[e]; val ay = py[e]
                val bx = px[next[e]] - ax; val by = py[next[e]] - ay
                val l2 = bx * bx + by * by
                val t = if (l2 < 1e-6f) 0f else (((x - ax) * bx + (y - ay) * by) / l2).coerceIn(0f, 1f)
                val qx = x - ax - bx * t; val qy = y - ay - by * t
                if (qx * qx + qy * qy < n2) return false
            }
            return true
        }
        for (i in 0 until n) if (!clear(i, deepest)) {
            var lo = 0f; var hi = deepest
            repeat(7) { val m = (lo + hi) / 2f; if (clear(i, m)) lo = m else hi = m }
            limit[i] = lo
        }
    }
    val rings = inset.size
    val own = node.depthColor
    var plainColor = if (own != 0L) own.toInt() else 0
    var colors: Array<IntArray>? = null
    if (own == 0L) {
        val r = raster
        if (r == null) {
            // Solid fills over each other
            var acc = Color.Transparent
            for (f in fills) acc = f.color.toColor().over(acc)
            plainColor = acc.toArgbLong().toInt()
        } else {
            colors = Array(rings) { g ->
                IntArray(n) { i ->
                    val d = min(inset[g], limit[i]) + 1.2f / max(0.2f, min(r.k, 1f))
                    r.at(px[i] + ix[i] * d, py[i] + iy[i] * d)
                }
            }
        }
    }
    val area = loops.sumOf { it.area().toDouble() }.toFloat()
    return SolidShape(
        n, px, py, ix, iy, limit, nsx, nsy, nex, ney, next, starts,
        inset.toFloatArray(), zz.toFloatArray(), no.toFloatArray(), nz.toFloatArray(), colors, plainColor, area, convex,
    )
}

private fun Color.over(b: Color): Color {
    val a = alpha + b.alpha * (1f - alpha)
    if (a <= 0f) return Color.Transparent
    fun m(x: Float, y: Float) = (x * alpha + y * b.alpha * (1f - alpha)) / a
    return Color(m(red, b.red), m(green, b.green), m(blue, b.blue), a)
}

// ------------------------------------------------------------------------------------------------- turned

/** A solid as it shows now: its rings projected, which sides are seen, and its outline on screen (world units). */
internal class SolidView(val node: Node, val s: SolidShape, bleed: Float = 0f) {
    val x = Array(s.rings) { FloatArray(s.n) }
    val y = Array(s.rings) { FloatArray(s.n) }
    val z = Array(s.rings) { FloatArray(s.n) }
    /** The viewer sees the layer's face (not its back). */
    val facing: Boolean
    /** Sides seen: ring × edge. */
    val seen = Array(max(0, s.rings - 1)) { BooleanArray(s.n) }
    val cap: Int
    /** The face as it shows (area on screen, positive). */
    val capArea: Float
    private val rimX: FloatArray
    private val rimY: FloatArray

    init {
        val m = node.matrix3dValues(0f)
        val c = node.center()
        for (r in 0 until s.rings) {
            val xr = x[r]; val yr = y[r]; val zr = z[r]
            val zz = s.z[r]
            for (i in 0 until s.n) {
                val d = min(s.inset[r], s.limit[i])
                val px = c.x + s.px[i] + s.ix[i] * d
                val py = c.y + s.py[i] + s.iy[i] * d
                val w = max(0.02f, m[3] * px + m[7] * py + m[11] * zz + m[15])
                xr[i] = (m[0] * px + m[4] * py + m[8] * zz + m[12]) / w
                yr[i] = (m[1] * px + m[5] * py + m[9] * zz + m[13]) / w
                zr[i] = m[2] * px + m[6] * py + m[10] * zz + m[14]
            }
        }
        val a = ringArea(0)
        facing = a >= 0f
        cap = if (facing) 0 else s.rings - 1
        capArea = abs(ringArea(cap))
        // The solid is a closed surface: a side is seen when it turns the same way as a face that is seen
        for (r in 0 until s.rings - 1) for (i in 0 until s.n) {
            val j = s.next[i]
            val x0 = x[r]; val y0 = y[r]; val x1 = x[r + 1]; val y1 = y[r + 1]
            // b(r) → a(r) → a(r+1) → b(r+1)
            val area = (x0[j] - x1[i]) * (y0[i] - y1[j]) - (y0[j] - y1[i]) * (x0[i] - x1[j])
            seen[r][i] = area > 1e-3f
        }
        // A hair of the sides goes under the face, so no light leaks between them
        if (bleed > 0f && s.rings > 1) {
            val o = if (facing) 1 else s.rings - 2
            rimX = FloatArray(s.n); rimY = FloatArray(s.n)
            for (i in 0 until s.n) {
                val dx = x[cap][i] - x[o][i]; val dy = y[cap][i] - y[o][i]
                val l = hypot(dx, dy)
                val k = if (l > 0.01f) bleed / l else 0f
                rimX[i] = x[cap][i] + dx * k; rimY[i] = y[cap][i] + dy * k
            }
        } else { rimX = x[cap]; rimY = y[cap] }
    }

    fun sideX(r: Int) = if (r == cap) rimX else x[r]
    fun sideY(r: Int) = if (r == cap) rimY else y[r]

    private fun ringArea(r: Int): Float {
        var t = 0f
        val xr = x[r]; val yr = y[r]
        for (i in 0 until s.n) { val j = s.next[i]; t += xr[i] * yr[j] - xr[j] * yr[i] }
        return t / 2f
    }

    /** The rounded sides that are seen, as one area (every piece turns the same way, so they add up without seams). */
    val sides: Path by lazy {
        val p = Path()
        for (i in 0 until s.n) {
            val j = s.next[i]
            var r = 0
            while (r < s.rings - 1) {
                if (!seen[r][i]) { r++; continue }
                val from = r
                while (r < s.rings - 1 && seen[r][i]) r++
                p.moveTo(sideX(from)[j], sideY(from)[j])
                for (k in from..r) p.lineTo(sideX(k)[i], sideY(k)[i])
                for (k in r downTo from + 1) p.lineTo(sideX(k)[j], sideY(k)[j])
                p.close()
            }
        }
        p
    }

    private fun Path.addRing(r: Int, reverse: Boolean) {
        for (l in s.starts.indices) {
            val a = s.starts[l]
            val e = if (l + 1 < s.starts.size) s.starts[l + 1] else s.n
            if (!reverse) { moveTo(x[r][a], y[r][a]); for (i in a + 1 until e) lineTo(x[r][i], y[r][i]) }
            else { moveTo(x[r][e - 1], y[r][e - 1]); for (i in e - 2 downTo a) lineTo(x[r][i], y[r][i]) }
            close()
        }
    }

    /** The whole object's outline on screen. */
    val silhouette: Path by lazy { Path().apply { if (s.rings > 1) addPath(sides); addRing(cap, !facing) } }

    val bounds: Rect by lazy {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (k in 0 until s.rings) for (i in 0 until s.n) {
            l = min(l, x[k][i]); r = max(r, x[k][i]); t = min(t, y[k][i]); b = max(b, y[k][i])
        }
        Rect(l, t, r, b)
    }

    /** The face's rim on the flat layer (world units): what of the layer shows on the face when its edges are rounded. */
    val rim: Path? by lazy {
        if (s.inset[cap] <= 0.25f) null else Path().apply {
            val c = node.center()
            for (l in s.starts.indices) {
                val a = s.starts[l]
                val e = if (l + 1 < s.starts.size) s.starts[l + 1] else s.n
                for (i in a until e) {
                    val d = min(s.inset[cap], s.limit[i])
                    val px = c.x + s.px[i] + s.ix[i] * d; val py = c.y + s.py[i] + s.iy[i] * d
                    if (i == a) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------- light and paint

private class Light(node: Node, facing: Boolean) {
    private val ax = node.tiltX * PI.toFloat() / 180f
    private val ay = node.tiltY * PI.toFloat() / 180f
    private val cx = cos(ax); private val sx = sin(ax); private val cy = cos(ay); private val sy = sin(ay)
    private val lx: Float; private val ly: Float; private val lz: Float
    private val hx: Float; private val hy: Float; private val hz: Float
    private val shade = node.depthShade.coerceIn(0f, 1f)
    val gloss = node.gloss.coerceIn(0f, 1f)
    private val faceK: Float
    /** The highlight the flat face itself catches. */
    val faceShine: Float

    init {
        val a = node.lightDir * PI.toFloat() / 180f
        val x = sin(a) * 0.8f; val y = -cos(a) * 0.8f; val z = 0.95f
        val l = sqrt(x * x + y * y + z * z)
        lx = x / l; ly = y / l; lz = z / l
        val h = sqrt(lx * lx + ly * ly + (lz + 1f) * (lz + 1f))
        hx = lx / h; hy = ly / h; hz = (lz + 1f) / h
        val f = if (facing) 1f else -1f
        faceK = k(dot(0f, 0f, f))
        faceShine = shine(0f, 0f, f)
    }

    /** The layer's normal turned with it, against the light. */
    private inline fun turned(x: Float, y: Float, z: Float, to: (Float, Float, Float) -> Float): Float {
        // tilt X after turn Y, as in the matrix
        val x1 = cy * x + sy * z
        val z1 = -sy * x + cy * z
        return to(x1, cx * y - sx * z1, sx * y + cx * z1)
    }
    private fun dot(x: Float, y: Float, z: Float) = turned(x, y, z) { a, b, c -> a * lx + b * ly + c * lz }
    private fun k(d: Float) = max(0.03f, 1f - shade * 1.55f * (1f - (0.5f + 0.5f * d)))
    private fun shine(x: Float, y: Float, z: Float) = if (gloss <= 0f) 0f else gloss * max(0f, turned(x, y, z) { a, b, c -> a * hx + b * hy + c * hz }).pow(28f)

    /** [argb] as it looks on a surface with this normal; the face itself keeps the layer's own colours. */
    fun lit(argb: Int, x: Float, y: Float, z: Float): Color {
        val m = k(dot(x, y, z)) / faceK
        val s = shine(x, y, z) * 0.85f
        val r = ((argb shr 16) and 0xFF) / 255f; val g = ((argb shr 8) and 0xFF) / 255f; val b = (argb and 0xFF) / 255f
        fun ch(v: Float): Float {
            // Darker by multiplying, brighter toward white (a dark thing catches light too)
            val d = if (m <= 1f) v * m else v + (1f - v) * min(0.6f, (m - 1f) * 0.75f)
            return (d + (1f - d) * s).coerceIn(0f, 1f)
        }
        return Color(ch(r), ch(g), ch(b), 1f)
    }
}

/** The sides and the rounded edges: one mesh, smoothly lit, with a clean anti-aliased outline. */
private fun DrawScope.drawSides(v: SolidView, light: Light) {
    val s = v.s
    if (s.rings < 2 || v.sides.isEmpty) return
    val bands = if (v.facing) (s.rings - 2 downTo 0) else (0..s.rings - 2)
    val alpha = s.alpha
    if (alpha < 3) return
    val opaque = alpha >= 250
    val pos = ArrayList<Offset>(); val col = ArrayList<Color>(); val idx = ArrayList<Int>()
    var sumR = 0f; var sumG = 0f; var sumB = 0f; var count = 0
    for (r in bands) {
        val order: Iterable<Int> = if (s.convex) (0 until s.n) else {
            // Farther pieces first
            (0 until s.n).filter { v.seen[r][it] }.sortedBy { i -> val j = s.next[i]; v.z[r][i] + v.z[r][j] + v.z[r + 1][i] + v.z[r + 1][j] }
        }
        for (i in order) {
            if (!v.seen[r][i]) continue
            val j = s.next[i]
            val base = pos.size
            if (base > 65000) break
            for (q in 0..3) {
                val ring = if (q < 2) r else r + 1
                val at = if (q == 0 || q == 3) i else j
                pos += Offset(v.sideX(ring)[at], v.sideY(ring)[at])
                val nx = if (at == i) s.nsx[i] else s.nex[i]
                val ny = if (at == i) s.nsy[i] else s.ney[i]
                val c = light.lit(s.colors?.get(ring)?.get(at) ?: s.plain, nx * s.no[ring], ny * s.no[ring], s.nz[ring])
                col += c
                sumR += c.red; sumG += c.green; sumB += c.blue; count++
            }
            idx += base; idx += base + 1; idx += base + 2; idx += base; idx += base + 2; idx += base + 3
        }
    }
    if (count == 0) return
    val mean = Color(sumR / count, sumG / count, sumB / count, 1f)
    val area = v.bounds.inflate(2f)
    fun DrawScope.solid() {
        // The mesh has hard edges; the same area drawn under it as a shape gives them their smooth outline
        drawPath(v.sides, mean)
        if (app.maket.platform.meshSupported) clipPath(v.sides) {
            drawIntoCanvas { it.drawVertices(Vertices(VertexMode.Triangles, pos, pos, col, idx), BlendMode.Modulate, Paint().apply { color = Color.White; isAntiAlias = true }) }
        } else {
            val p = Path()
            for (q in 0 until pos.size / 4) {
                p.reset()
                val b = q * 4
                p.moveTo(pos[b].x, pos[b].y); for (k in 1..3) p.lineTo(pos[b + k].x, pos[b + k].y); p.close()
                val c = Color((col[b].red + col[b + 2].red) / 2f, (col[b].green + col[b + 2].green) / 2f, (col[b].blue + col[b + 2].blue) / 2f)
                drawPath(p, c)
                drawPath(p, c, style = androidx.compose.ui.graphics.drawscope.Stroke(0.6f))
            }
        }
    }
    if (opaque) solid() else drawIntoCanvas {
        it.saveLayer(area, Paint().apply { this.alpha = alpha / 255f })
        solid()
        it.restore()
    }
}

/** A copy of [node] whose outline is [shape] (already on screen): lets glass and background blur work on a turned layer. */
private fun Node.screenProxy(shape: Path, b: Rect): Node = copy(
    type = NodeType.PATH, x = b.left, y = b.top, w = b.width, h = b.height, rotation = 0f, tiltX = 0f, tiltY = 0f, depth = 0f, bevel = 0f,
    cornerRadius = 0f, cornerRadii = emptyList(), flipX = false, flipY = false, closed = true, points = emptyList(), segs = emptyList(), text = "",
).also { it.cachedOutline = shape; it.cachedPaint = b.inflate(2f) }

/**
 * Draws a turned / thick layer: what it frosts behind it, its shadow, the sides, then the face. Effects of the whole
 * object (blur, tint, light, filters), its opacity and blend mode wrap all of that together.
 */
internal fun DrawScope.drawNode3d(node: Node, tree: Map<String?, List<Node>>, env: RenderEnv, parentAlpha: Float) {
    val alpha = (parentAlpha * node.opacity).coerceIn(0f, 1f)
    if (alpha <= 0.001f || node.id == env.hiddenTextId) return
    val fx = node.allEffects().filter { it.visible }
    val shape = env.imageCache.solids.get(node, node.flatFace(), tree, env)
    val flat = node.flatFace()
    val view = shape?.let { SolidView(node, it, bleed = if (it.alpha >= 250) (0.8f / env.pixelScale).coerceIn(0.05f, 3f) else 0f) }
    val area = node.solidBounds(subtreeBounds(flat, tree))
    val seesBehind = fx.any { it.type == EffectType.BACKGROUND_BLUR || it.type == EffectType.GLASS }
    if (view != null && seesBehind && view.bounds.width > 0.5f && view.bounds.height > 0.5f) {
        val proxy = node.screenProxy(view.silhouette, view.bounds)
        drawBackgroundBlur(proxy, view.silhouette, fx, tree, env)
        drawGlass(proxy, view.silhouette, fx, tree, env, alpha)
    }
    val solid: DrawScope.() -> Unit = {
        if (view != null) {
            val shadows = fx.filter { it.type == EffectType.DROP_SHADOW }
            if (shadows.isNotEmpty()) {
                val paint: DrawScope.() -> Unit = {
                    shadows.forEach { e ->
                        val p = if (e.spread > 0.5f) app.maket.platform.strokeOutline(view.silhouette, e.spread * 2f, 1, 1)?.let { o -> Path().apply { addPath(view.silhouette); addPath(o) } } ?: view.silhouette else view.silhouette
                        drawShadowPath(p, e.color.toColor(), e.blur, e.x, e.y)
                    }
                }
                // A see-through object doesn't show its own shadow behind itself
                if (seesBehind) clipPath(view.silhouette, androidx.compose.ui.graphics.ClipOp.Difference) { paint() } else paint()
            }
        }
        val light = Light(node, view?.facing ?: true)
        if (view != null) drawSides(view, light)
        // Edge-on: there is no face to see
        if (view == null || view.capArea > 0.3f) drawIntoCanvas { c ->
            c.save()
            c.concat(Matrix(node.matrix3dValues(view?.let { it.s.z[it.cap] } ?: 0f)))
            val inner = env.forFace()
            val rim = view?.rim
            val face: DrawScope.() -> Unit = face@{
                drawNode(flat, tree, inner, scaled = true)
                val shine = light.faceShine
                if (view != null && light.gloss > 0f) {
                    // Gloss: the light the face catches (as its rounded edges do), and on a sharp-edged one a soft sheen
                    if (rim != null) { drawPath(rim, Color.White.copy(alpha = (shine * 0.85f).coerceIn(0f, 1f))); return@face }
                    val o = node.center()
                    val a = node.lightDir * PI.toFloat() / 180f
                    val d = Offset(sin(a), -cos(a)) * (hypot(node.w, node.h) / 2f)
                    drawPath(view.flatOutline, androidx.compose.ui.graphics.Brush.linearGradient(
                        0f to Color.White.copy(alpha = min(0.9f, shine * 0.5f + light.gloss * 0.28f)), 0.55f to Color.White.copy(alpha = shine * 0.3f), 1f to Color.White.copy(alpha = shine * 0.18f),
                        start = o + d, end = o - d,
                    ))
                }
            }
            if (rim != null) clipPath(rim) { face() } else face()
            c.restore()
        }
    }
    val blur = fx.firstOrNull { it.type == EffectType.LAYER_BLUR && it.blur > 0.3f }
    val blurred: DrawScope.() -> Unit = if (blur == null) solid else ({ if (!drawBlurredLayer(area, blur.blur, env.pixelScale, content = solid)) solid() })
    val looks = fx.filter { it.type == EffectType.TINT || it.type == EffectType.LIGHT || it.type == EffectType.FILTER }
    val m = (fx.maxOfOrNull { it.blur * 3f + abs(it.x) + abs(it.y) + abs(it.spread) } ?: 0f) + 4f
    val coloured: DrawScope.() -> Unit = if (looks.isEmpty()) blurred else ({ drawRecoloured(node, area.inflate(m), looks, 1f, blurred) })
    if (alpha < 0.999f || node.blend != LayerBlend.NORMAL) drawIntoCanvas { c ->
        c.saveLayer(area.inflate(m), Paint().apply { this.alpha = alpha; blendMode = node.blend.toBlendMode() })
        coloured()
        c.restore()
    } else coloured()
}

/** The outline of the layer on its own plane (world units). */
private val SolidView.flatOutline: Path get() = Path().apply {
    val c = node.center()
    for (l in s.starts.indices) {
        val a = s.starts[l]
        val e = if (l + 1 < s.starts.size) s.starts[l + 1] else s.n
        for (i in a until e) if (i == a) moveTo(c.x + s.px[i], c.y + s.py[i]) else lineTo(c.x + s.px[i], c.y + s.py[i])
        close()
    }
}

/** The box a turned layer covers on screen, from the [flat] box of what it paints. */
internal fun Node.solidBounds(flat: Rect): Rect {
    var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
    val m = matrix3dValues(0f)
    for (z in if (depth > 0f) floatArrayOf(0f, -depth) else floatArrayOf(0f)) for (k in 0..3) {
        val x = if (k == 0 || k == 3) flat.left else flat.right
        val y = if (k < 2) flat.top else flat.bottom
        val w = max(0.02f, m[3] * x + m[7] * y + m[11] * z + m[15])
        val px = (m[0] * x + m[4] * y + m[8] * z + m[12]) / w
        val py = (m[1] * x + m[5] * y + m[9] * z + m[13]) / w
        l = min(l, px); r = max(r, px); t = min(t, py); b = max(b, py)
    }
    return Rect(l, t, r, b)
}
