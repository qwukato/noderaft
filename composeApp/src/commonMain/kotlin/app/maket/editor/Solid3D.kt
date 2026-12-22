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
 * right (clockwise on screen; holes the other way). Its edges are rounded by the distance to the outline: a point goes
 * inside until it meets the one coming from the other side, and no further. So the rounding can never fold the figure
 * over itself, however big it is, and the outline (with its own corner radius) stays exactly as it was drawn.
 */
internal class SolidShape(
    val n: Int,
    val px: FloatArray, val py: FloatArray,
    val next: IntArray,
    val starts: IntArray,
    /** Rings from the face's rim to the back's rim, ring × point. */
    val x: Array<FloatArray>, val y: Array<FloatArray>, val z: Array<FloatArray>,
    /** Normals (x, y, z) at the start and at the end of the edge that starts at each point: ring × (point × 3). */
    val start: Array<FloatArray>, val end: Array<FloatArray>,
    /** Rings 0..[dome] are the rounding of the face, which wears the layer's own picture. */
    val dome: Int,
    val depth: Float,
    /** The layer's picture and where each ring's points look in it (x, y pairs, in its pixels); null = [plain]. */
    val picture: ImageBitmap?, val u: Array<FloatArray>?,
    /** The picture has see-through parts of its own. */
    val soft: Boolean,
    /** Colours per point where meshes can't carry a picture. */
    val colors: Array<IntArray>?,
    /** The layer's own colour (the mean of its picture). */
    val plain: Int,
    /** A colour chosen for the sides, or 0. */
    val sideColor: Int,
    /** How opaque the material is, 0..255. */
    val alpha: Int,
    /** The flat part of the face left between the rounded edges, as an area (0 = none, a ball or a pillow). */
    val flatArea: Float,
    /** The edges are rounded: the face is smaller than the outline. */
    val rounded: Boolean,
    /** One simple convex contour: its visible sides never cover each other, no sorting needed. */
    val convex: Boolean,
) {
    val rings get() = x.size
}

/** Everything a solid is made from; equal inputs (whatever the turn, light and place) reuse it. */
private class SolidEntry(val key: Node, val kids: List<Node>, val flat: Node, val stamp: Int, val shape: SolidShape?) {
    val x get() = flat.x
    val y get() = flat.y
}

/** Kept per open file (in its [ImageCache]). */
internal class SolidCache {
    private class Turned(val shape: SolidShape, val key: Int, val view: SolidView)
    private val views = HashMap<String, Turned>()

    /** The solid as it is turned, lit and placed now; the same one while nothing of that changes. */
    fun view(node: Node, shape: SolidShape, bleed: Float): SolidView {
        var key = node.matrix3dValues(0f).contentHashCode()
        for (v in floatArrayOf(node.lightDir, node.gloss, node.depthShade, node.tiltX, node.tiltY, node.x, node.y, bleed)) key = key * 31 + v.hashCode()
        views[node.id]?.let { if (it.shape === shape && it.key == key) return it.view }
        if (views.size > 64) views.clear()
        return SolidView(node, shape, bleed).also { views[node.id] = Turned(shape, key, it) }
    }

    private class Bend(val shape: SolidShape, val turned: Int, val mask: app.maket.platform.GlassMask?)
    private val bends = HashMap<String, Bend>()

    /** The glass bend of layer [id], kept while it stands still. */
    fun glass(id: String, shape: SolidShape, turned: Int, make: () -> app.maket.platform.GlassMask?): app.maket.platform.GlassMask? {
        bends[id]?.let { if (it.shape === shape && it.turned == turned) return it.mask }
        if (bends.size > 32) bends.clear()
        return make().also { bends[id] = Bend(shape, turned, it) }
    }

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
    val it = iterator(PathIterator.ConicEvaluation.AsConic, 0.1f)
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
            // An arc of a circle or an ellipse: its weight is what makes it round
            PathSegment.Type.Conic -> {
                val a0 = kotlin.math.atan2(q[3] - q[1], q[2] - q[0]); val a1 = kotlin.math.atan2(q[5] - q[3], q[4] - q[2])
                var turn = abs(a1 - a0); if (turn > PI.toFloat()) turn = 2f * PI.toFloat() - turn
                val steps = ceil(turn / 0.13f).toInt().coerceIn(2, 40)
                // Circular arcs come with the cosine of half their turn; a platform that loses it gives 1
                val wt = if (abs(s.weight - 1f) < 0.001f || s.weight <= 0f) cos(turn / 2f) else s.weight
                val x0 = q[0]; val y0 = q[1]; val x1 = q[2]; val y1 = q[3]; val x2 = q[4]; val y2 = q[5]
                for (k in 1..steps) {
                    val u = k / steps.toFloat(); val v = 1f - u
                    val a = v * v; val b = 2f * v * u * wt; val d = u * u
                    put((a * x0 + b * x1 + d * x2) / (a + b + d), (a * y0 + b * y1 + d * y2) / (a + b + d))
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
private fun traceMask(px: IntArray, w: Int, h: Int, peak: Int): List<Pts> {
    val gw = w + 2; val gh = h + 2
    fun a(x: Int, y: Int): Int = if (x < 1 || y < 1 || x > w || y > h) 0 else (px[(y - 1) * w + x - 1] ushr 24)
    // Half of the most solid place: clear glass has an edge too
    val cut = max(2, peak / 2 + 1)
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
    val mean: Int by lazy {
        var r = 0L; var g = 0L; var b = 0L; var n = 0; var top = 0
        for (c in px) { val a = c ushr 24; top = max(top, a); if (a >= 60) { r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF; n++ } }
        if (n == 0) 0 else (top shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }

    /** The picture as a material: as opaque as the layer gets ([peak]), its colours carried a little past the edge. */
    fun material(peak: Int): Pair<IntArray, Boolean> {
        val top = max(1, peak)
        val out = IntArray(px.size) { val c = px[it]; val a = min(255, (c ushr 24) * 255 / top); (a shl 24) or (c and 0xFFFFFF) }
        repeat(2) {
            val src = out.copyOf()
            for (y in 0 until h) for (x in 0 until w) {
                val i = y * w + x
                val a = src[i] ushr 24
                if (a >= 230) continue
                var best = a; var c = src[i]
                if (x > 0 && (src[i - 1] ushr 24) > best) { c = src[i - 1]; best = c ushr 24 }
                if (x < w - 1 && (src[i + 1] ushr 24) > best) { c = src[i + 1]; best = c ushr 24 }
                if (y > 0 && (src[i - w] ushr 24) > best) { c = src[i - w]; best = c ushr 24 }
                if (y < h - 1 && (src[i + w] ushr 24) > best) { c = src[i + w]; best = c ushr 24 }
                if (best > a + 40) out[i] = c
            }
        }
        var faint = 0; var all = 0
        for (c in out) { val a = c ushr 24; if (a > 24) { all++; if (a < 215) faint++ } }
        return out to (faint > all * 0.04f)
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

/** Whole ellipses, rings and rounded rectangles straight from their geometry: exact on every platform. */
private fun Node.roundLoops(): List<Pts>? {
    val c = center()
    fun Pts.put(x: Float, y: Float) { val p = rotatePoint(Offset(x, y), c, rotation); add(p.x - c.x, p.y - c.y) }
    return when {
        type == NodeType.ELLIPSE && arcSweep >= 359.9f -> {
            fun oval(k: Float) = Pts().also { p ->
                val n = (max(w, h) * k).let { ceil(sqrt(it) * 6f).toInt().coerceIn(28, 96) }
                for (i in 0 until n) { val a = i * 2f * PI.toFloat() / n; p.put(c.x + cos(a) * w * k / 2f, c.y + sin(a) * h * k / 2f) }
            }
            if (arcRatio > 0.001f) listOf(oval(1f), oval(arcRatio)) else listOf(oval(1f))
        }
        (type == NodeType.RECT || type == NodeType.FRAME || type == NodeType.IMAGE) && cornerSmoothing <= 0f -> {
            val lim = min(w, h) / 2f
            val p = Pts()
            val at = arrayOf(Offset(x, y), Offset(x + w, y), Offset(x + w, y + h), Offset(x, y + h))
            for (i in 0..3) {
                val r = radiusAt(i).coerceIn(0f, lim)
                if (r < 0.05f) { p.put(at[i].x, at[i].y); continue }
                val ox = at[i].x + if (i == 0 || i == 3) r else -r
                val oy = at[i].y + if (i < 2) r else -r
                val n = ceil(sqrt(r) * 1.8f).toInt().coerceIn(4, 20)
                for (q in 0..n) { val a = (180f + i * 90f + 90f * q / n) * PI.toFloat() / 180f; p.put(ox + cos(a) * r, oy + sin(a) * r) }
            }
            listOf(p)
        }
        else -> null
    }
}

/**
 * How far inside the outline a place is, without the folds where slopes from different sides meet: the distance on a
 * grid, blurred the more the further in (so the edge itself and the flat face keep it exact), read as a smooth surface.
 */
private class SmoothInset(n: Int, px: FloatArray, py: FloatArray, next: IntArray, bevel: Float) {
    val cell: Float
    private val left: Float; private val top: Float
    private val w: Int; private val h: Int
    private val v: FloatArray

    init {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (i in 0 until n) { l = min(l, px[i]); r = max(r, px[i]); t = min(t, py[i]); b = max(b, py[i]) }
        cell = max(max(0.15f, bevel / 28f), sqrt((r - l) * (b - t) / 60000f))
        left = l - cell * 3f; top = t - cell * 3f
        w = ceil((r - l) / cell).toInt() + 7; h = ceil((b - t) / cell).toInt() + 7
        val reach = bevel * 1.5f + cell * 3f
        val far = reach * reach
        val d = FloatArray(w * h) { far }
        for (i in 0 until n) {
            val j = next[i]
            val ax = px[i]; val ay = py[i]; val bx = px[j] - ax; val by = py[j] - ay
            val l2 = bx * bx + by * by
            val x0 = max(0, ((min(ax, px[j]) - reach - left) / cell).toInt()); val x1 = min(w - 1, ((max(ax, px[j]) + reach - left) / cell).toInt() + 1)
            val y0 = max(0, ((min(ay, py[j]) - reach - top) / cell).toInt()); val y1 = min(h - 1, ((max(ay, py[j]) + reach - top) / cell).toInt() + 1)
            for (y in y0..y1) {
                val qy = top + y * cell - ay
                var at = y * w + x0
                for (x in x0..x1) {
                    val qx = left + x * cell - ax
                    val k = if (l2 < 1e-6f) 0f else ((qx * bx + qy * by) / l2).coerceIn(0f, 1f)
                    val ox = qx - bx * k; val oy = qy - by * k
                    val o = ox * ox + oy * oy
                    if (o < d[at]) d[at] = o
                    at++
                }
            }
        }
        // Inside or outside: how many times the outline goes round, row by row
        val turns = IntArray(w + 1)
        for (y in 0 until h) {
            turns.fill(0)
            val yy = top + y * cell
            for (i in 0 until n) {
                val j = next[i]
                val down = py[i] <= yy && py[j] > yy
                if (!down && !(py[j] <= yy && py[i] > yy)) continue
                val x = px[i] + (px[j] - px[i]) * (yy - py[i]) / (py[j] - py[i])
                turns[ceil((x - left) / cell).toInt().coerceIn(0, w)] += if (down) 1 else -1
            }
            var k = 0
            for (x in 0 until w) { k += turns[x]; val at = y * w + x; d[at] = if (k != 0) sqrt(d[at]) else -sqrt(d[at]) }
        }
        var a = d
        val inner = FloatArray(12) { val q = (it / 2) * PI.toFloat() / 3f; 0.52f * (if (it % 2 == 0) cos(q) else sin(q)) }
        val outer = FloatArray(24) { val q = (it / 2 + 0.5f) * PI.toFloat() / 6f; if (it % 2 == 0) cos(q) else sin(q) }
        for (pass in 0..1) {
            val o = a.copyOf()
            for (y in 1 until h - 1) for (x in 1 until w - 1) {
                val own = d[y * w + x]
                if (own <= 0f || own >= bevel) continue
                val q = ((own / bevel - 0.72f) / 0.28f).coerceIn(0f, 1f)
                val rr = own / cell * 0.42f * (1f - q * q * (3f - 2f * q))
                if (rr < 0.2f) continue
                var sum = a[y * w + x]
                for (k in 0 until 6) sum += line(a, x + inner[k * 2] * rr, y + inner[k * 2 + 1] * rr)
                for (k in 0 until 12) sum += 0.6f * line(a, x + outer[k * 2] * rr, y + outer[k * 2 + 1] * rr)
                o[y * w + x] = sum / 14.2f
            }
            a = o
        }
        v = a
    }

    private fun line(a: FloatArray, x: Float, y: Float): Float {
        val xi = x.toInt().coerceIn(0, w - 2); val yi = y.toInt().coerceIn(0, h - 2)
        val fx = x - xi; val fy = y - yi; val i = yi * w + xi
        return (a[i] * (1f - fx) + a[i + 1] * fx) * (1f - fy) + (a[i + w] * (1f - fx) + a[i + w + 1] * fx) * fy
    }

    private val bx = FloatArray(4); private val by = FloatArray(4); private val gx = FloatArray(4); private val gy = FloatArray(4)
    private fun weights(t: Float, b: FloatArray, g: FloatArray) {
        val s = 1f - t
        b[0] = s * s * s / 6f; b[3] = t * t * t / 6f
        b[1] = (3f * t * t * t - 6f * t * t + 4f) / 6f; b[2] = (3f * s * s * s - 6f * s * s + 4f) / 6f
        g[0] = -s * s / 2f; g[3] = t * t / 2f; g[1] = (3f * t * t - 4f * t) / 2f; g[2] = -(3f * s * s - 4f * s) / 2f
    }

    /** The distance at a place and which way it grows (cubic splines: neither has steps). */
    fun at(x: Float, y: Float, to: FloatArray) {
        val fx = ((x - left) / cell).coerceIn(1f, w - 2.01f); val fy = ((y - top) / cell).coerceIn(1f, h - 2.01f)
        val xi = fx.toInt(); val yi = fy.toInt()
        weights(fx - xi, bx, gx); weights(fy - yi, by, gy)
        var a = 0f; var dx = 0f; var dy = 0f
        for (q in 0..3) for (p in 0..3) {
            val c = v[(yi - 1 + q) * w + xi - 1 + p]
            a += c * bx[p] * by[q]; dx += c * gx[p] * by[q]; dy += c * bx[p] * gy[q]
        }
        to[0] = a; to[1] = dx / cell; to[2] = dy / cell
    }
}

private fun buildSolid(node: Node, flat: Node, tree: Map<String?, List<Node>>, env: RenderEnv): SolidShape? {
    val c = flat.center()
    val depth = node.depth.coerceIn(0f, 2000f)
    // As wide as asked, as high as the thickness lets it: half for the face, half for the back
    var bevel = if (depth <= 0f) 0f else node.bevel.coerceIn(0f, max(flat.w, flat.h) / 2f)
    var rise = min(bevel, depth / 2f)
    val rounded = bevel > 0.25f && rise > 0.05f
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
    // The rounding shows the layer's picture, so it has to be sharp; plain sides only need its edge
    val fine = if (rounded) (max(flat.w, flat.h) * 2.5f).toInt().coerceIn(320, 1024) else 320
    if ((node.depthColor == 0L || rounded) && !plain || !exact) {
        raster = rasterOf(flat, tree, env, if (exact) fine else max(fine, 480)) ?: return null
        // A cut-out photo: its own silhouette, not its box
        if (exact && flat.type == NodeType.IMAGE) {
            val r = raster
            val holes = r.px.count { (it ushr 24) < 200 } / r.px.size.toFloat()
            val box = r.k * r.k * flat.w * flat.h / r.px.size
            if (holes > 1f - box * (if (flat.rotation == 0f) 0.97f else 0.9f) + (if (flat.cornerRadius > 0f || flat.cornerRadii.any { it > 0f }) 0.2f else 0.02f)) {
                exact = false
                raster = rasterOf(flat, tree, env, max(fine, 480)) ?: return null
            }
        }
    }
    var loops: List<Pts>
    if (exact) {
        val path = flat.outline()
        val evenOdd = path.fillType == PathFillType.EvenOdd
        loops = (flat.roundLoops() ?: path.polylines(c.x, c.y, flat.rotation)).map { it.simplified(0.04f) }.filter { it.size >= 3 && abs(it.area()) > 0.5f }
        // Inside on the right: outer contours clockwise, holes the other way
        loops = loops.mapIndexed { i, l ->
            var inside = 0
            loops.forEachIndexed { j, o -> if (i != j && o.holds(l.x[0], l.y[0])) inside += if (evenOdd || (o.area() > 0f) != (l.area() > 0f)) 1 else 2 }
            val hole = inside % 2 == 1
            if ((l.area() > 0f) == !hole) l else l.reversed()
        }
    } else {
        val r = raster ?: return null
        loops = traceMask(r.px, r.w, r.h, r.px.maxOf { it ushr 24 }).filter { abs(it.area()) > 6f }.map { l ->
            val p = Pts()
            for (i in 0 until l.size) p.add(l.x[i] / r.k + r.left, l.y[i] / r.k + r.top)
            p.simplified(0.22f / r.k)
        }.filter { it.size >= 3 }
    }
    if (loops.isEmpty()) return null
    // Very busy outlines (a photo of leaves) get coarser rather than slow
    var tol = 0.3f
    while (loops.sumOf { it.size } > 1400 && tol < 20f) { loops = loops.map { it.simplified(tol) }.filter { it.size >= 3 }; tol *= 1.8f }

    // Long straight edges get points along them: each finds its own way to the middle of the figure
    if (rounded) {
        val length = loops.sumOf { l -> (0 until l.size).sumOf { i -> val j = (i + 1) % l.size; hypot(l.x[j] - l.x[i], l.y[j] - l.y[i]).toDouble() } }.toFloat()
        val step = max(length / 180f, bevel / 4f)
        loops = loops.map { l ->
            val p = Pts()
            for (i in 0 until l.size) {
                val j = (i + 1) % l.size
                val dx = l.x[j] - l.x[i]; val dy = l.y[j] - l.y[i]
                val k = ceil(hypot(dx, dy) / step - 0.2f).toInt().coerceIn(1, 200)
                for (q in 0 until k) p.add(l.x[i] + dx * q / k, l.y[i] + dy * q / k)
            }
            p
        }
    }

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
    // How far in each point may go: until something else of the outline is as near as its own edge
    val limit = FloatArray(n) { Float.MAX_VALUE }
    val corners = ArrayList<Int>()
    if (rounded) {
        fun clear(i: Int, d: Float): Boolean {
            val x = px[i] + ix[i] * d; val y = py[i] + iy[i] * d
            val need = d * 0.985f - 0.02f
            if (need <= 0f) return true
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
        for (i in 0 until n) if (!clear(i, bevel)) {
            var lo = 0f; var hi = bevel
            repeat(9) { val m = (lo + hi) / 2f; if (clear(i, m)) lo = m else hi = m }
            // A hair past the middle, so slopes from both sides overlap and leave no gap
            limit[i] = min(bevel, lo * 1.03f + 0.12f)
        }
        // A corner's own point could run the whole ridge, along which its neighbours stop one after another: that only
        // makes slivers without width. It stops where they do
        val free = limit.copyOf()
        // (only corners that point outwards: an inner corner has the whole slope to itself)
        for (i in 0 until n) if (ex[prev[i]] * ex[i] + ey[prev[i]] * ey[i] <= crease && ex[prev[i]] * ey[i] - ey[prev[i]] * ex[i] > 0f) {
            val near = max(free[prev[i]], free[next[i]])
            if (near < bevel) limit[i] = min(limit[i], near)
            corners += i
        }
        // Rounder than the figure is wide: the rounding ends where the figure does, so its top is a dome and not a roof
        val widest = max(0.5f, free.max())
        if (widest < bevel) {
            bevel = widest
            rise = min(rise, bevel * 1.2f)
            for (i in 0 until n) limit[i] = min(limit[i], bevel)
        }
    }
    // Between slopes that meet the distance to the outline has a fold; the height of the surface follows a smooth one
    val field = if (rounded) SmoothInset(n, px, py, next, bevel) else null
    // Rings: how far inside, and which part of the solid (0 = the face's rounding, 1 = the straight side, 2 = the back's)
    val ringD = ArrayList<Float>(); val ringPart = ArrayList<Int>(); val ringT = ArrayList<Float>()
    val wall = depth - rise * 2f
    val curve = if (rounded) ceil(sqrt(bevel) * 1.3f).toInt().coerceIn(4, 11) else 0
    if (rounded) for (k in 0..curve) { ringD += bevel * (1f - sin(k / curve.toFloat() * PI.toFloat() / 2f)); ringPart += 0; ringT += 0f }
    else { ringD += 0f; ringPart += 1; ringT += 0f }
    if (depth > 0f) {
        if (wall > 0.05f) {
            // A side that others may pass in front of is cut into slabs, nearer ones painted later
            val wrapped = raster != null && exact && !strokes && kids.isEmpty() && flat.type != NodeType.FRAME
            val k = if (convex) (if (wrapped) 2 else 1) else ceil(wall / max(12f, max(flat.w, flat.h) / 5f)).toInt().coerceIn(if (wrapped) 2 else 1, 5)
            for (q in 1..k) { ringD += 0f; ringPart += 1; ringT += q / k.toFloat() }
        }
        if (rounded) for (k in 1..curve) { ringD += bevel * (1f - cos(k / curve.toFloat() * PI.toFloat() / 2f)); ringPart += 2; ringT += 1f }
    }
    val rings = ringD.size
    val xs = Array(rings) { FloatArray(n) }; val ys = Array(rings) { FloatArray(n) }; val zs = Array(rings) { FloatArray(n) }
    val sn = Array(rings) { FloatArray(n * 3) }; val en = Array(rings) { FloatArray(n * 3) }
    // Where slopes from different sides meet, their directions melt into each other: a soft ridge, not a scratch
    val melt = max(0.6f, bevel * 0.16f)
    val g = FloatArray(2)
    fun slope(x: Float, y: Float, nearest: Float) {
        var sx = 0f; var sy = 0f; var sw = 0f
        val far = nearest + melt * 4f
        for (e in 0 until n) {
            val ax = px[e]; val ay = py[e]
            val bx = px[next[e]] - ax; val by = py[next[e]] - ay
            val l2 = bx * bx + by * by
            val t = if (l2 < 1e-6f) 0f else (((x - ax) * bx + (y - ay) * by) / l2).coerceIn(0f, 1f)
            val qx = ax + bx * t - x; val qy = ay + by * t - y
            val q2 = qx * qx + qy * qy
            if (q2 > far * far) continue
            val q = max(1e-3f, sqrt(q2))
            val w = kotlin.math.exp(-(q - nearest) / melt) * sqrt(l2)
            sx += qx / q * w; sy += qy / q * w; sw += w
        }
        if (sw <= 0f) { g[0] = 0f; g[1] = 0f; return }
        sx /= sw; sy /= sw
        val l = hypot(sx, sy)
        val k = if (l < 1e-4f) 0f else min(1f, l * 1.2f) / l
        g[0] = sx * k; g[1] = sy * k
    }
    val f3 = FloatArray(3)
    for (r in 0 until rings) for (i in 0 until n) {
        val along = min(ringD[r], limit[i])
        var d = along
        val x = px[i] + ix[i] * d; val y = py[i] + iy[i] * d
        xs[r][i] = x; ys[r][i] = y
        val part = ringPart[r]
        // Close to the outline the point's own distance is exact; further in the smooth one takes over
        var w = 0f
        if (part != 1 && field != null && along > field.cell) {
            field.at(x, y, f3)
            w = ((along - field.cell) / (field.cell * 2f)).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
            d += (f3[0].coerceIn(0f, bevel) - d) * w
        }
        // Towards a sharp corner the rounding runs out to a point instead of standing up as a thin blade, which would
        // stick out of the outline as soon as the figure turns
        var lift = 1f; var lx = 0f; var ly = 0f
        if (part != 1 && corners.isNotEmpty()) {
            var best = bevel; var at = -1
            for (k in corners) { val q = hypot(px[k] - x, py[k] - y); if (q < best) { best = q; at = k } }
            if (at >= 0) {
                val t = best / bevel
                lift = max(0.05f, sqrt(t * (2f - t)))
                val q = (1f - t) / lift / bevel / max(1e-3f, best)
                lx = (x - px[at]) * q; ly = (y - py[at]) * q
            }
        }
        val up = if (part == 1 || !rounded) 0f else (1f - d / bevel).coerceIn(0f, 1f) // sine of the profile's angle
        val co = if (part == 1 || !rounded) 0f else sqrt(max(0f, 1f - up * up))
        zs[r][i] = when (part) { 0 -> -rise * (1f - co * lift); 1 -> -rise - max(0f, wall) * ringT[r]; else -> -depth + rise * (1f - co * lift) }
        // The ellipse's normal: outward and up parts
        var o = 1f; var u = 0f
        if (part != 1) { val a = rise * up; val b = bevel * co; val l = max(1e-5f, hypot(a, b)); o = a / l; u = b / l * (if (part == 0) 1f else -1f) }
        val creased = nsx[i] != nex[prev[i]] || nsy[i] != ney[prev[i]]
        // A dome that comes to its top level needs no help; only slopes that are cut short meet at an angle
        val soft = part != 1 && along > 0.05f && w < 1f && (creased || limit[i] < bevel * 0.97f && along > limit[i] - melt * 3f)
        if (soft) slope(x, y, along)
        val p3 = i * 3; val e3 = prev[i] * 3
        // (how the surface falls towards a corner, on the same scale as the normal's other parts)
        val side = if (part == 1 || lift >= 1f) 0f else rise * bevel * co * co / max(1e-5f, hypot(rise * up, bevel * co))
        fun put(to: FloatArray, at: Int, gx: Float, gy: Float) {
            val a = (gx + (-f3[1] - gx) * w) * o * lift - lx * side; val b = (gy + (-f3[2] - gy) * w) * o * lift - ly * side
            val l = max(1e-5f, sqrt(a * a + b * b + u * u))
            to[at] = a / l; to[at + 1] = b / l; to[at + 2] = u / l
        }
        put(sn[r], p3, if (soft) g[0] else nsx[i], if (soft) g[1] else nsy[i])
        put(en[r], e3, if (soft) g[0] else nex[prev[i]], if (soft) g[1] else ney[prev[i]])
    }
    val own = node.depthColor
    val r0 = raster
    var plainColor: Int
    var alpha: Int
    var picture: ImageBitmap? = null
    var uv: Array<FloatArray>? = null
    var colors: Array<IntArray>? = null
    var soft = false
    if (r0 == null) {
        // Solid fills over each other
        var acc = Color.Transparent
        for (f in fills) acc = f.color.toColor().over(acc)
        plainColor = acc.toArgbLong().toInt()
        alpha = plainColor ushr 24
    } else {
        plainColor = r0.mean
        alpha = plainColor ushr 24
        // Grain, gradients and photos go on round the corner (mirrored, as on a stretched canvas); a stroke or
        // something inside doesn't: there the very edge runs down the side
        val wraps = exact && !strokes && kids.isEmpty() && flat.type != NodeType.FRAME
        val hair = 1.4f / r0.k
        fun inside(r: Int, i: Int): Float = when (ringPart[r]) {
            1 -> if (wraps) hair + max(0f, wall) * min(ringT[r], 1f - ringT[r]) else hair
            else -> max(hair, ringD[r])
        }.let { min(it, max(hair, limit[i])) }
        if (app.maket.platform.meshSupported) {
            val (px8, sf) = r0.material(alpha)
            soft = sf
            picture = app.maket.platform.imageFromArgb(r0.w, r0.h, px8)
            uv = Array(rings) { r -> FloatArray(n * 2).also { a -> for (i in 0 until n) { val d = inside(r, i); a[i * 2] = (px[i] + ix[i] * d - r0.left) * r0.k; a[i * 2 + 1] = (py[i] + iy[i] * d - r0.top) * r0.k } } }
        }
        if (picture == null) colors = Array(rings) { r -> IntArray(n) { i -> val d = inside(r, i); r0.at(px[i] + ix[i] * d, py[i] + iy[i] * d) } }
    }
    var flatArea = 0f
    for (i in 0 until n) { val j = next[i]; flatArea += xs[0][i] * ys[0][j] - xs[0][j] * ys[0][i] }
    if (r0 == null && alpha == 0 && own != 0L) alpha = (own.toInt() ushr 24)
    return SolidShape(
        n, px, py, next, starts, xs, ys, zs, sn, en, if (rounded) curve else 0, depth, picture, uv, soft, colors, plainColor,
        own.toInt(), alpha, max(0f, flatArea / 2f), rounded, convex,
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
    /** What was built to paint it, kept while it stands still. */
    val painted = HashMap<String, Any?>()
    val x = Array(s.rings) { FloatArray(s.n) }
    val y = Array(s.rings) { FloatArray(s.n) }
    val z = Array(s.rings) { FloatArray(s.n) }
    /** The viewer sees the layer's face (not its back). */
    val facing: Boolean
    /** Sides seen: ring × edge. */
    val seen = Array(max(0, s.rings - 1)) { BooleanArray(s.n) }
    val cap: Int
    private val up: Float
    /** How near the viewer the place on the ground under a point is. */
    fun ground(r: Int, i: Int) = z[r][i] - up * s.z[r][i]
    /** The flat face as it shows (area on screen); 0 when it is turned away or rounded off completely. */
    val capArea: Float
    private val rimX: FloatArray
    private val rimY: FloatArray

    init {
        val m = node.matrix3dValues(0f)
        up = m[10]
        val c = node.center()
        fun at(px: Float, py: Float, zz: Float): Offset {
            val w = max(0.02f, m[3] * px + m[7] * py + m[11] * zz + m[15])
            return Offset((m[0] * px + m[4] * py + m[8] * zz + m[12]) / w, (m[1] * px + m[5] * py + m[9] * zz + m[13]) / w)
        }
        for (r in 0 until s.rings) {
            val xr = x[r]; val yr = y[r]; val zr = z[r]
            for (i in 0 until s.n) {
                val px = c.x + s.x[r][i]; val py = c.y + s.y[r][i]; val zz = s.z[r][i]
                val w = max(0.02f, m[3] * px + m[7] * py + m[11] * zz + m[15])
                xr[i] = (m[0] * px + m[4] * py + m[8] * zz + m[12]) / w
                yr[i] = (m[1] * px + m[5] * py + m[9] * zz + m[13]) / w
                zr[i] = m[2] * px + m[6] * py + m[10] * zz + m[14]
            }
        }
        // Which way a plane of the layer shows: a small square on it, projected
        fun shows(zz: Float): Float {
            val h = max(1f, max(node.w, node.h) / 2f)
            val a = at(c.x - h, c.y - h, zz); val b = at(c.x + h, c.y - h, zz); val d = at(c.x + h, c.y + h, zz); val e = at(c.x - h, c.y + h, zz)
            return ((d.x - a.x) * (e.y - b.y) - (d.y - a.y) * (e.x - b.x)) / 2f / (4f * h * h)
        }
        val front = shows(0f)
        facing = front >= 0f
        cap = if (facing) 0 else s.rings - 1
        val scale = if (facing) front else -shows(-s.depth)
        capArea = if (scale <= 0f || s.flatArea < 0.5f) 0f else scale * s.flatArea
        // The solid is a closed surface: a side is seen when it turns the same way as a face that is seen
        for (r in 0 until s.rings - 1) for (i in 0 until s.n) {
            val j = s.next[i]
            val x0 = x[r]; val y0 = y[r]; val x1 = x[r + 1]; val y1 = y[r + 1]
            // b(r) → a(r) → a(r+1) → b(r+1)
            val area = (x0[j] - x1[i]) * (y0[i] - y1[j]) - (y0[j] - y1[i]) * (x0[i] - x1[j])
            seen[r][i] = area > 1e-4f
        }
        // A hair of the sides goes under the face, so no light leaks between them
        if (bleed > 0f && s.rings > 1 && capArea > 0f) {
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

    /** The rounded sides that are seen, as one area. */
    val sides: Path by lazy { border(false) }

    /** The whole object's outline on screen. */
    val silhouette: Path by lazy { border(true) }

    /**
     * The border of everything that is seen. Edges two seen pieces share are left out: drawn or clipped smoothly, each
     * of them would leave a hairline through which the background shows.
     */
    private fun border(withCap: Boolean): Path {
        val n = s.n; val last = s.rings - 1
        val face = withCap && capArea > 0f
        fun px(r: Int, i: Int) = if (withCap) x[r][i] else sideX(r)[i]
        fun py(r: Int, i: Int) = if (withCap) y[r][i] else sideY(r)[i]
        // Rings that ran into the middle of the figure lie on each other there: one point
        val rep = IntArray((last + 1) * n)
        for (i in 0 until n) for (r in 0..last) {
            rep[r * n + i] = if (r > 0 && abs(px(r, i) - px(r - 1, i)) + abs(py(r, i) - py(r - 1, i)) < 0.02f) rep[(r - 1) * n + i] else r * n + i
        }
        fun nothing(r: Int, i: Int) = !seen[r][i] && rep[r * n + i] == rep[(r + 1) * n + i] && rep[r * n + s.next[i]] == rep[(r + 1) * n + s.next[i]]
        fun above(r: Int, i: Int): Boolean { var k = r - 1; while (k >= 0 && nothing(k, i)) k--; return if (k < 0) face && facing else seen[k][i] }
        fun below(r: Int, i: Int): Boolean { var k = r + 1; while (k < last && nothing(k, i)) k++; return if (k >= last) face && !facing else seen[k][i] }
        // Directed edges by the point they leave from
        var from = IntArray(256); var to = IntArray(256); var after = IntArray(256); var count = 0
        val head = IntArray(rep.size) { -1 }
        fun edge(a0: Int, b0: Int) {
            val a = rep[a0]; val b = rep[b0]
            if (a == b) return
            if (count == from.size) { from = from.copyOf(count * 2); to = to.copyOf(count * 2); after = after.copyOf(count * 2) }
            from[count] = a; to[count] = b; after[count] = head[a]; head[a] = count++
        }
        val prev = IntArray(n).also { for (i in 0 until n) it[s.next[i]] = i }
        for (r in 0 until last) for (i in 0 until n) {
            if (!seen[r][i]) continue
            val j = s.next[i]
            if (!above(r, i)) edge(r * n + j, r * n + i)
            if (!seen[r][prev[i]]) edge(r * n + i, (r + 1) * n + i)
            if (!below(r, i)) edge((r + 1) * n + i, (r + 1) * n + j)
            if (!seen[r][j]) edge((r + 1) * n + j, r * n + j)
        }
        if (face) for (i in 0 until n) {
            val j = s.next[i]
            if (facing) { var k = 0; while (k < last && nothing(k, i)) k++; if (k >= last || !seen[k][i]) edge(i, j) }
            else { var k = last - 1; while (k >= 0 && nothing(k, i)) k--; if (k < 0 || !seen[k][i]) edge(last * n + j, last * n + i) }
        }
        val used = BooleanArray(count)
        val p = Path()
        for (e in 0 until count) {
            if (used[e]) continue
            var k = e
            p.moveTo(px(from[e] / n, from[e] % n), py(from[e] / n, from[e] % n))
            while (k >= 0) {
                used[k] = true
                val v = to[k]
                p.lineTo(px(v / n, v % n), py(v / n, v % n))
                k = head[v]
                while (k >= 0 && used[k]) k = after[k]
            }
            p.close()
        }
        return p
    }

    val bounds: Rect by lazy {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (k in 0 until s.rings) for (i in 0 until s.n) {
            l = min(l, x[k][i]); r = max(r, x[k][i]); t = min(t, y[k][i]); b = max(b, y[k][i])
        }
        Rect(l, t, r, b)
    }

    /** The face's rim on the flat layer (world units): what of the layer shows on the face when its edges are rounded. */
    val rim: Path? by lazy {
        if (!s.rounded) null else Path().apply {
            val c = node.center()
            for (l in s.starts.indices) {
                val a = s.starts[l]
                val e = if (l + 1 < s.starts.size) s.starts[l + 1] else s.n
                // Points that ran into a ridge on the way lie lower than the flat face: they aren't part of it
                val top = if (cap == 0) 0f else -s.depth
                val near = 0.05f + s.depth * 0.003f
                var k = 0
                for (i in a until e) {
                    if (abs(s.z[cap][i] - top) > near) continue
                    if (k++ == 0) moveTo(c.x + s.x[cap][i], c.y + s.y[cap][i]) else lineTo(c.x + s.x[cap][i], c.y + s.y[cap][i])
                }
                if (k > 0) close()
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
    /** Where the light is on screen, a unit vector. */
    val towardX: Float; val towardY: Float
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
        towardX = sin(a); towardY = -cos(a)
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

    /** How much darker (below 1) or lighter (above 1) a surface with this normal is than the face. */
    fun level(x: Float, y: Float, z: Float) = k(dot(x, y, z)) / faceK
    /** White laid over a surface with this normal: where it is lighter than the face, and where it shines. */
    fun white(level: Float, x: Float, y: Float, z: Float): Float {
        val q = if (level <= 1f) 0f else min(0.6f, (level - 1f) * 0.75f)
        return 1f - (1f - q) * (1f - shine(x, y, z) * 0.85f)
    }
    /** The normal as the viewer sees it. */
    fun screen(x: Float, y: Float, z: Float, to: (Float, Float, Float) -> Unit) { turned(x, y, z) { a, b, c -> to(a, b, c); 0f } }
    /** Glass at this normal: light gathers where it turns away from the viewer, white toward the light, a little dark behind. */
    fun glass(x: Float, y: Float, z: Float, amount: Float): Color {
        var a = 0f; var b = 0f; var c = 0f
        screen(x, y, z) { p, q, r -> a = p; b = q; c = r }
        val edge = (1f - abs(c)).coerceIn(0f, 1f)
        val rim = edge * edge * (3f - 2f * edge)
        val to = a * lx + b * ly
        val h = max(0f, a * hx + b * hy + abs(c) * hz).pow(40f)
        val w = (rim * (0.16f + 0.75f * max(0f, to) + 0.3f * max(0f, -to)) + h * 0.8f) * amount
        val d = edge * (1f - edge) * max(0f, -to) * 0.5f * amount
        return if (w >= d) Color.White.copy(alpha = min(0.95f, w - d)) else Color.Black.copy(alpha = min(0.5f, d - w))
    }

    /** [argb] as it looks on a surface with this normal; the face itself keeps the layer's own colours. */
    fun lit(argb: Int, x: Float, y: Float, z: Float): Color {
        val m = level(x, y, z)
        val s = white(m, x, y, z)
        fun ch(shift: Int): Float { val v = ((argb shr shift) and 0xFF) / 255f * min(1f, m); return (v + (1f - v) * s).coerceIn(0f, 1f) }
        return Color(ch(16), ch(8), ch(0), 1f)
    }
}

/** Triangles for one draw call. */
private class Mesh {
    val pos = ArrayList<Offset>(); val tex = ArrayList<Offset>(); val col = ArrayList<Color>(); val over = ArrayList<Color>(); val idx = ArrayList<Int>()
    var shines = false
    val empty get() = idx.isEmpty()
    fun quad() { val b = pos.size - 4; idx += b; idx += b + 1; idx += b + 2; idx += b; idx += b + 2; idx += b + 3 }
}

/**
 * Runs over the quads in painting order: slabs of the sides from the farthest, and inside a slab farther pieces first.
 * A rounded face is a landscape seen from above: whatever its heights, what lies farther away on the ground goes first,
 * so a near hill covers the valley behind it.
 */
private inline fun SolidView.quads(front: Boolean, bands: Iterable<Int>, f: (r: Int, i: Int) -> Unit) {
    for (q in paintingOrder(front, bands.toList())) f(q / s.n, q % s.n)
}

private fun SolidView.paintingOrder(front: Boolean, list: List<Int>): List<Int> {
    val n = s.n
    val out = ArrayList<Int>()
    fun hill(r: Int) = if (r < s.dome) 0 else if (r >= s.rings - 1 - s.dome) 1 else 2 + r
    val key = if (s.convex) FloatArray(0) else FloatArray(s.rings * n)
    var k = 0
    while (k < list.size) {
        var e = k + 1
        while (e < list.size && hill(list[e]) == hill(list[k])) e++
        val land = hill(list[k]) < 2
        val part = ArrayList<Int>()
        for (b in k until e) for (i in 0 until n) if (seen[list[b]][i] == front) part += list[b] * n + i
        if (!s.convex) {
            for (q in part) {
                val r = q / n; val i = q % n; val j = s.next[i]
                key[q] = if (land) ground(r, i) + ground(r, j) + ground(r + 1, i) + ground(r + 1, j) else z[r][i] + z[r][j] + z[r + 1][i] + z[r + 1][j]
            }
            part.sortBy { key[it] }
        }
        out += part
        k = e
    }
    return out
}

private fun DrawScope.paintMesh(pos: List<Offset>, tex: List<Offset>, col: List<Color>, idx: List<Int>, shader: androidx.compose.ui.graphics.Shader?) = drawIntoCanvas {
    it.drawVertices(Vertices(VertexMode.Triangles, pos, tex, col, idx), BlendMode.Modulate, Paint().apply { color = Color.White; isAntiAlias = false; if (shader != null) this.shader = shader })
}

/** The sides and the rounded edges, smoothly lit, with a clean anti-aliased outline; the face's rounding wears the layer's picture. */
private fun DrawScope.drawSides(v: SolidView, light: Light) {
    val s = v.s
    if (s.rings < 2 || v.sides.isEmpty || s.alpha < 3) return
    val bands = if (v.facing) (s.rings - 2 downTo 0) else (0..s.rings - 2)
    val opaque = s.alpha >= 250
    val sideArgb = if (s.sideColor != 0) s.sideColor else s.plain
    // The face's rounding and the rest are separate meshes (one may have a picture, the other a colour)
    fun build(front: Boolean, dome: Boolean): Mesh = v.painted.getOrPut("$front$dome") {
        val m = Mesh()
        val part = bands.filter { (it < s.dome) == dome }
        val pictured = s.picture != null && (dome || s.sideColor == 0)
        v.quads(front, part) { r, i ->
            if (m.pos.size > 64000) return@quads
            val j = s.next[i]
            for (q in 0..3) {
                val ring = if (q < 2) r else r + 1
                val at = if (q == 0 || q == 3) i else j
                m.pos += Offset(v.sideX(ring)[at], v.sideY(ring)[at])
                val nn = if (at == i) s.start[ring] else s.end[ring]
                val nx = nn[i * 3]; val ny = nn[i * 3 + 1]; val nz = nn[i * 3 + 2]
                if (pictured) {
                    val uv = s.u!![ring]
                    m.tex += Offset(uv[at * 2], uv[at * 2 + 1])
                    val l = light.level(nx, ny, nz)
                    val g = min(1f, l)
                    m.col += Color(g, g, g, 1f)
                    val w = light.white(l, nx, ny, nz)
                    if (w > 0.004f) m.shines = true
                    m.over += Color.White.copy(alpha = w)
                } else m.col += light.lit(if (dome || s.sideColor == 0) s.colors?.get(ring)?.get(at) ?: s.plain else sideArgb, nx, ny, nz)
            }
            m.quad()
        }
        m
    } as Mesh
    val shader = s.picture?.let { androidx.compose.ui.graphics.ImageShader(it, androidx.compose.ui.graphics.TileMode.Clamp, androidx.compose.ui.graphics.TileMode.Clamp) }
    fun DrawScope.paint(m: Mesh) {
        if (m.empty) return
        if (!app.maket.platform.meshSupported) {
            val p = Path()
            for (q in 0 until m.pos.size / 4) {
                p.reset()
                val b = q * 4
                p.moveTo(m.pos[b].x, m.pos[b].y); for (k in 1..3) p.lineTo(m.pos[b + k].x, m.pos[b + k].y); p.close()
                val c = Color((m.col[b].red + m.col[b + 2].red) / 2f, (m.col[b].green + m.col[b + 2].green) / 2f, (m.col[b].blue + m.col[b + 2].blue) / 2f)
                drawPath(p, c)
                drawPath(p, c, style = androidx.compose.ui.graphics.drawscope.Stroke(0.6f))
            }
            return
        }
        if (m.tex.isEmpty()) paintMesh(m.pos, m.pos, m.col, m.idx, null)
        else {
            paintMesh(m.pos, m.tex, m.col, m.idx, shader)
            if (m.shines) paintMesh(m.pos, m.pos, m.over, m.idx, null)
        }
    }
    val order = if (v.facing) booleanArrayOf(false, true) else booleanArrayOf(true, false)
    val near = order.map { build(true, it) }
    // A see-through material shows its far walls too
    val far = if (opaque && !s.soft) emptyList() else order.reversed().map { build(false, it) }
    val under: Color? = if (s.soft) null else near.lastOrNull { !it.empty }?.let { m ->
        var r = 0f; var g = 0f; var b = 0f
        for (c in m.col) { r += c.red; g += c.green; b += c.blue }
        val k = m.col.size.toFloat()
        if (m.tex.isEmpty()) Color(r / k, g / k, b / k) else Color(r / k * ((s.plain shr 16) and 0xFF) / 255f, g / k * ((s.plain shr 8) and 0xFF) / 255f, b / k * (s.plain and 0xFF) / 255f)
    }
    val area = v.bounds.inflate(2f)
    fun DrawScope.layer(alpha: Float, body: DrawScope.() -> Unit) = if (alpha > 0.98f) body() else drawIntoCanvas {
        it.saveLayer(area, Paint().apply { this.alpha = alpha })
        body()
        it.restore()
    }
    val a = s.alpha / 255f
    if (far.any { !it.empty } && app.maket.platform.meshSupported) layer(a * 0.6f) { clipPath(v.silhouette) { far.forEach { paint(it) } } }
    layer(if (opaque) 1f else a) {
        // The mesh has hard edges; the same area drawn under it as a shape gives them their smooth outline
        if (under != null) drawPath(v.sides, under)
        if (app.maket.platform.meshSupported) clipPath(v.sides) { near.forEach { paint(it) } } else near.forEach { paint(it) }
    }
}

/** Light in a glass body: its near surface, and faintly the far one through it. */
private fun DrawScope.drawGlassLight(v: SolidView, light: Light, amount: Float) {
    val s = v.s
    if (amount <= 0.01f || !app.maket.platform.meshSupported) return
    if (s.rings >= 2) for (front in booleanArrayOf(false, true)) {
        val m = v.painted.getOrPut("glass$front$amount") { Mesh().also { m ->
        v.quads(front, if (v.facing == front) (s.rings - 2 downTo 0) else (0..s.rings - 2)) { r, i ->
            if (m.pos.size > 64000) return@quads
            val j = s.next[i]
            for (q in 0..3) {
                val ring = if (q < 2) r else r + 1
                val at = if (q == 0 || q == 3) i else j
                m.pos += Offset(v.x[ring][at], v.y[ring][at])
                val nn = if (at == i) s.start[ring] else s.end[ring]
                m.col += light.glass(nn[i * 3], nn[i * 3 + 1], nn[i * 3 + 2], if (front) amount else amount * 0.4f)
            }
            m.quad()
        }
        } } as Mesh
        if (!m.empty) clipPath(v.silhouette) { paintMesh(m.pos, m.pos, m.col, m.idx, null) }
    }
    // A thin bright line where the body ends, as on the edge of real glass
    val b = v.bounds
    val o = b.center
    val d = Offset(light.towardX, light.towardY) * (hypot(b.width, b.height) / 2f)
    clipPath(v.silhouette) {
        drawPath(v.silhouette, androidx.compose.ui.graphics.Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.85f * amount), 0.45f to Color.White.copy(alpha = 0.12f * amount), 0.6f to Color.White.copy(alpha = 0.1f * amount), 1f to Color.White.copy(alpha = 0.5f * amount),
            start = o + d, end = o - d,
        ), style = androidx.compose.ui.graphics.drawscope.Stroke(2.2f))
    }
}

/**
 * How a glass body bends what is behind it: its own surface as it is turned now, painted into a small picture of
 * directions for the glass shader. Rounded edges and sides bend by how far they turn from the viewer; the flat face
 * only shifts the view a little, like a thick pane.
 */
private fun SolidView.glassMask(light: Light): app.maket.platform.GlassMask? {
    val b = bounds
    if (b.width < 1f || b.height < 1f || !b.width.isFinite() || !b.height.isFinite()) return null
    val p = max(b.width, b.height) / 320f
    val pad = 4
    val w = ceil(b.width / p).toInt() + pad * 2; val h = ceil(b.height / p).toInt() + pad * 2
    var fx = 0f; var fy = 0f
    light.screen(0f, 0f, if (facing) 1f else -1f) { x, y, _ -> fx = x; fy = y }
    val vx = FloatArray(w * h) { -fx * 0.3f }; val vy = FloatArray(w * h) { -fy * 0.3f }
    // What belongs to the body: its flat face first, then everything painted over it
    val body = FloatArray(w * h)
    if (capArea > 0f) {
        val turns = IntArray(w + 1)
        for (yy in 0 until h) {
            turns.fill(0)
            val at = b.top + (yy + 0.5f - pad) * p
            for (i in 0 until s.n) {
                val j = s.next[i]
                val y0 = y[cap][i]; val y1 = y[cap][j]
                if ((y0 <= at) == (y1 <= at)) continue
                val cx = x[cap][i] + (x[cap][j] - x[cap][i]) * (at - y0) / (y1 - y0)
                turns[ceil((cx - b.left) / p + pad - 0.5f).toInt().coerceIn(0, w)] += if (y1 > y0) 1 else -1
            }
            var k = 0
            for (xx in 0 until w) { k += turns[xx]; if (k != 0) body[yy * w + xx] = 1f }
        }
    }
    val qx = FloatArray(4); val qy = FloatArray(4); val nx = FloatArray(4); val ny = FloatArray(4)
    fun triangle(a: Int, c: Int, d: Int) {
        val area = (qx[c] - qx[a]) * (qy[d] - qy[a]) - (qy[c] - qy[a]) * (qx[d] - qx[a])
        if (abs(area) < 1e-6f) return
        val x0 = max(0, kotlin.math.floor(min(qx[a], min(qx[c], qx[d]))).toInt()); val x1 = min(w - 1, ceil(max(qx[a], max(qx[c], qx[d]))).toInt())
        val y0 = max(0, kotlin.math.floor(min(qy[a], min(qy[c], qy[d]))).toInt()); val y1 = min(h - 1, ceil(max(qy[a], max(qy[c], qy[d]))).toInt())
        for (y in y0..y1) for (x in x0..x1) {
            val cx = x + 0.5f; val cy = y + 0.5f
            val u = ((cx - qx[a]) * (qy[d] - qy[a]) - (cy - qy[a]) * (qx[d] - qx[a])) / area
            val t = ((qx[c] - qx[a]) * (cy - qy[a]) - (qy[c] - qy[a]) * (cx - qx[a])) / area
            if (u < -0.02f || t < -0.02f || u + t > 1.02f) continue
            val k = 1f - u - t
            vx[y * w + x] = -(nx[a] * k + nx[c] * u + nx[d] * t) + fx * 0.7f
            vy[y * w + x] = -(ny[a] * k + ny[c] * u + ny[d] * t) + fy * 0.7f
            body[y * w + x] = 1f
        }
    }
    if (s.rings >= 2) quads(true, if (facing) (s.rings - 2 downTo 0) else (0..s.rings - 2)) { r, i ->
        val j = s.next[i]
        for (q in 0..3) {
            val ring = if (q < 2) r else r + 1
            val at = if (q == 0 || q == 3) i else j
            qx[q] = (x[ring][at] - b.left) / p + pad; qy[q] = (y[ring][at] - b.top) / p + pad
            val nn = if (at == i) s.start[ring] else s.end[ring]
            light.screen(nn[i * 3], nn[i * 3 + 1], nn[i * 3 + 2]) { a, c, _ -> nx[q] = a; ny[q] = c }
        }
        triangle(0, 1, 2); triangle(0, 2, 3)
    }
    // Softened, so the facets of the mesh never show in what is seen through. Only the body itself counts: what is beside
    // it would weaken the bend at the very edge, where glass bends the most
    val out = IntArray(w * h)
    for (i in body.indices) { vx[i] *= body[i]; vy[i] *= body[i] }
    fun soften(a: FloatArray) {
        val o = FloatArray(a.size)
        for (yy in 0 until h) for (xx in 0 until w) { val i = yy * w + xx; o[i] = a[i] * 2f + a[if (xx > 0) i - 1 else i] + a[if (xx < w - 1) i + 1 else i] }
        for (yy in 0 until h) for (xx in 0 until w) { val i = yy * w + xx; a[i] = (o[i] * 2f + o[if (yy > 0) i - w else i] + o[if (yy < h - 1) i + w else i]) / 16f }
    }
    repeat(3) { soften(vx); soften(vy); soften(body) }
    val sx = FloatArray(w * h) { if (body[it] > 1e-4f) vx[it] / body[it] else -fx * 0.3f }
    val sy = FloatArray(w * h) { if (body[it] > 1e-4f) vy[it] / body[it] else -fy * 0.3f }
    for (i in out.indices) {
        val g8 = ((sx[i].coerceIn(-1f, 1f) * 0.5f + 0.5f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val b8 = ((sy[i].coerceIn(-1f, 1f) * 0.5f + 0.5f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        out[i] = (0xFF shl 24) or (0xFF shl 16) or (g8 shl 8) or b8
    }
    return app.maket.platform.GlassMask(w, h, out, p, b.left - pad * p, b.top - pad * p)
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
    val view = shape?.let { env.imageCache.solids.view(node, it, if (it.alpha >= 250) (0.8f / env.pixelScale).coerceIn(0.05f, 3f) else 0f) }
    val area = node.solidBounds(subtreeBounds(flat, tree))
    val seesBehind = fx.any { it.type == EffectType.BACKGROUND_BLUR || it.type == EffectType.GLASS }
    if (view != null && seesBehind && view.bounds.width > 0.5f && view.bounds.height > 0.5f) {
        val proxy = node.screenProxy(view.silhouette, view.bounds)
        drawBackgroundBlur(proxy, view.silhouette, fx, tree, env)
    }
    val glass = fx.firstOrNull { it.type == EffectType.GLASS }
    if (view != null && glass != null && !env.inBackdrop && view.bounds.width > 0.5f && view.bounds.height > 0.5f) {
        // The body itself is the lens: its bend is as strong as it is thick and rounded
        val turned = node.matrix3dValues(0f).contentHashCode() * 31 + node.lightDir.hashCode()
        val mask = env.imageCache.solids.glass(node.id, view.s, turned) { view.glassMask(Light(node, view.facing)) }
        val reach = min(min(node.w, node.h) * 0.45f, max(8f, max(node.bevel * 1.1f, node.depth * 0.55f)))
        if (mask != null) drawSolidGlass(node, view.silhouette, view.bounds, mask, reach, glass, tree, env)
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
            c.concat(Matrix(node.matrix3dValues(if (view == null || view.facing) 0f else -view.s.depth)))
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
        if (view != null && glass != null) drawGlassLight(view, light, (glass.light / 100f).coerceIn(0f, 1f) * (glass.highlight / 100f).coerceIn(0f, 2f).coerceAtMost(1.4f))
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
