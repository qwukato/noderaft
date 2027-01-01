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
import androidx.compose.ui.graphics.PathSegment
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.FillType
import app.maket.model.LayerBlend
import app.maket.model.Node
import app.maket.model.bounds
import app.maket.model.seesBackdrop
import app.maket.model.has3d
import app.maket.model.NodeType
import app.maket.model.allEffects
import app.maket.model.center
import app.maket.model.matrix3dValues
import app.maket.model.onlyScaled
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
 * The solid of one layer, relative to the layer's centre, before it is turned: a closed skin of four-cornered pieces.
 * Contours run with the inside on their right (clockwise on screen; holes the other way). Its edges are rounded by the
 * distance to the outline: columns of points go inside from it, and where slopes from different sides meet in a tangle
 * (the middle of a cookie, the lobes of a flower) an even grid laid on the very same surface takes over from them. So
 * the rounding never folds or tears, however big it is, and the outline (with its own corner radius) stays as drawn.
 */
internal class SolidShape(
    /** The outline's points, closed contours one after another. */
    val n: Int,
    val px: FloatArray, val py: FloatArray,
    val starts: IntArray,
    /** Places of the skin. */
    val x: FloatArray, val y: FloatArray, val z: FloatArray,
    /** Corners: the place each is at, its normal (x, y, z), and where it looks in [picture] (x, y in its pixels). */
    val at: IntArray, val normal: FloatArray, val uv: FloatArray?,
    /** Four corners per piece, clockwise seen from outside. */
    val quad: IntArray,
    /** What a piece belongs to: 0 = the face's rounding (wears the layer's picture), 1 = the back's, 2 and up = the side, slab by slab from the face. */
    val part: IntArray,
    /** Pieces that only lie under others, so that nothing shows through where slopes tangle. */
    val spare: BooleanArray,
    /** The flat face and the flat back: contours of places. Empty when rounded off completely. */
    val face: List<IntArray>, val back: List<IntArray>,
    /** For each place on the rim of the face or the back: the next one down its side, else -1. */
    val under: IntArray,
    val depth: Float,
    /** The layer's picture; null = [plain]. */
    val picture: ImageBitmap?,
    /** The picture has see-through parts of its own. */
    val soft: Boolean,
    /** Colours per corner where meshes can't carry a picture. */
    val colors: IntArray?,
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
    /** The size of the grid's pieces, 0 without one. */
    val grain: Float,
    /** One simple convex contour: its visible sides never cover each other, no sorting needed. */
    val convex: Boolean,
    /** How [picture] lies on the layer: pixels per unit, its left and top from the layer's centre. */
    val frame: FloatArray? = null,
) {
    val quads get() = part.size
    /** The body this one was stretched from, or itself. */
    var source: SolidShape = this
        private set
    fun stretchOf(s: SolidShape) { source = s.source }

    private fun like(
        px: FloatArray = this.px, py: FloatArray = this.py, x: FloatArray = this.x, y: FloatArray = this.y, colors: IntArray? = this.colors,
        plain: Int = this.plain, alpha: Int = this.alpha, side: Int = this.sideColor, area: Float = this.flatArea,
    ) = SolidShape(n, px, py, starts, x, y, z, at, normal, uv, quad, part, spare, face, back, under, depth, picture, soft, colors, plain, side, alpha, area, rounded, grain, convex, frame)

    /** The same body in other colours. */
    fun recoloured(plain: Int, colors: IntArray?, alpha: Int, side: Int) = like(colors = colors, plain = plain, alpha = alpha, side = side).also { it.source = source }

    /** The same body stretched: what an animation shows for a moment. */
    fun stretched(kx: Float, ky: Float, dx: Float = 0f, dy: Float = 0f): SolidShape {
        fun FloatArray.by(k: Float, d: Float) = FloatArray(size) { this[it] * k + d }
        return like(px.by(kx, dx), py.by(ky, dy), x.by(kx, dx), y.by(ky, dy), area = flatArea * kx * ky).also { it.source = source }
    }
    /** [picture] as triangles wear it. */
    val skin by lazy(LazyThreadSafetyMode.PUBLICATION) { picture?.let { app.maket.platform.MeshPicture(it) } }
}

/** Everything a solid is made from; equal inputs (whatever the turn, light and place) reuse it. */
private class SolidEntry(val key: Node, val kids: List<Node>, val flat: Node, val stamp: Int, val shape: SolidShape?, val draft: Boolean = false, val took: Long = 0L, val at: Long = 0L, val body: SolidBody? = null) {
    val x get() = flat.x
    val y get() = flat.y
}

/** A layer's outline alone, seen from [at]: equal ones make equal bodies, whatever they are called and however painted. */
private fun Node.bareOutline(at: Offset) = Node(
    id = "", type = if (type == NodeType.FRAME) NodeType.RECT else type, name = "", x = x - at.x, y = y - at.y, w = w, h = h, rotation = rotation, flipX = flipX, flipY = flipY,
    cornerRadius = cornerRadius, cornerRadii = cornerRadii, cornerSmoothing = cornerSmoothing, sides = sides, innerRatio = innerRatio, closed = closed, points = points, segs = segs,
    arcStart = arcStart, arcSweep = arcSweep, arcRatio = arcRatio, strokes = if (isLineBody()) strokes.map { it.copy(color = 0) } else emptyList(),
)

/** Nothing but a line: its body is the line itself. */
private fun Node.isLineBody() = fills.none { it.visible } && strokes.count { it.visible } == 1 && strokes.first { it.visible }.let { s ->
    s.align == 0 && s.dash <= 0f && s.paint == null && (type == NodeType.LINE || type == NodeType.PATH && !closed && segs.none { it.k == 4 } || s.width > 3f)
}

/**
 * What a layer's body is when it can be told without looking at pixels: the shapes it is cut from (the layer itself, or
 * the panes of a component), each in one colour. Labels and icons lie on it and don't change it. [zones]: everything that
 * colours the sides, in painting order ([paint] is theirs). [union]: the shapes run into each other.
 */
internal class SolidBody(val parts: List<Node>, val zones: List<Node>, val at: Offset, val paint: IntArray, val union: Boolean, val sheer: Boolean, val hidden: Set<String>) {
    val outline: List<Node> = parts.map { it.bareOutline(at) }
    private val shared = zones.size == parts.size
    /** Where the colours of the sides change. */
    val places: List<Node> = if (shared && !union) emptyList() else zones.map { Node(id = "", type = NodeType.RECT, name = "", x = it.bounds().left - at.x, y = it.bounds().top - at.y, w = it.bounds().width, h = it.bounds().height, cornerRadius = it.roundness()) }
    val alpha = paint.maxOf { it ushr 24 }
    private val boxes by lazy { zones.map { it.bounds().translate(-at) } }
    private val rounds by lazy { FloatArray(zones.size) { zones[it].roundness() } }
    /** How far [x], [y] is from zone [i], its round corners counted. */
    private fun away(i: Int, x: Float, y: Float): Float {
        val b = boxes[i]; val q = rounds[i]
        val dx = max(b.left + q - x, x - b.right + q); val dy = max(b.top + q - y, y - b.bottom + q)
        return if (dx > 0f && dy > 0f) hypot(dx, dy) - q else max(dx, dy) - q
    }
    /** One colour for all, or the colour of each corner. */
    fun colors(s: SolidShape): IntArray? {
        if (paint.all { it == paint[0] }) return null
        return IntArray(s.at.size) { c ->
            val x = s.x[s.at[c]]; val y = s.y[s.at[c]]
            var best = 0; var far = Float.MAX_VALUE
            for (i in boxes.indices) { val d = max(0.12f, away(i, x, y)); if (d <= far) { far = d; best = i } }
            paint[best] or (0xFF shl 24)
        }
    }
    val box: Rect = outline.map { it.bounds() }.reduce { a, b -> Rect(min(a.left, b.left), min(a.top, b.top), max(a.right, b.right), max(a.bottom, b.bottom)) }
}

/** How round the corners of its box are, about. */
private fun Node.roundness(): Float = if (rotation != 0f) 0f else min(min(w, h) / 2f, if (type == NodeType.ELLIPSE) Float.MAX_VALUE else if (cornerRadii.isNotEmpty()) cornerRadii.min() else cornerRadius)

/** A piece or a ring of a circle: its box says little about where it is. */
private fun Node.isArc() = type == NodeType.ELLIPSE && (abs(arcSweep) < 359.5f || arcRatio > 0.01f)

/** A gradient that runs out to nothing: a veil over the page, not a thing. */
private fun Fill.fades() = type != FillType.SOLID && type != FillType.IMAGE && stops.any { ((it.color ushr 24) and 0xFFL) < 24L }

/** A touch of light or shade over the paint (glass under a finger): it doesn't change what the body is made of. */
private fun Fill.isTouch() = type != FillType.SOLID && type != FillType.IMAGE && stops.isNotEmpty() && stops.all { ((it.color ushr 24) and 0xFFL) <= 0x44L }

/** The same with the parts [scales] shrinks or lifts under a finger as they are drawn then: the body goes along with its face. */
private fun SolidBody.pressed(scales: Map<String, Float>, root: String, tree: Map<String?, List<Node>>): SolidBody {
    val by = HashMap<String, Pair<Float, Offset>>()
    fun go(id: String, held: Pair<Float, Offset>?) {
        for (k in tree[id].orEmpty()) {
            val s = held ?: scales[k.id]?.takeIf { abs(it - 1f) > 0.0005f }?.let { it to k.center() }
            if (s != null) by[k.id] = s
            if (k.isContainer) go(k.id, s)
        }
    }
    go(root, null)
    if (by.isEmpty() || zones.none { it.id in by }) return this
    fun Node.moved(): Node {
        val (k, c) = by[id] ?: return this
        return copy(
            x = c.x + (x - c.x) * k, y = c.y + (y - c.y) * k, w = w * k, h = h * k, cornerRadius = cornerRadius * k, cornerRadii = cornerRadii.map { it * k },
            points = points.map { it.copy(x = it.x * k, y = it.y * k) }, strokes = strokes.map { it.copy(width = it.width * k) },
        )
    }
    return SolidBody(parts.map { it.moved() }, zones.map { it.moved() }, at, paint, union, sheer, hidden)
}

private val cutTypes = setOf(NodeType.RECT, NodeType.FRAME, NodeType.ELLIPSE, NodeType.POLYGON, NodeType.STAR, NodeType.PATH, NodeType.LINE)

/** What a component is made of in 3D: its body, or only words and icons ([words], and how high they are). */
internal class SolidMake(val body: SolidBody?, val words: Int = 0, val size: Float = 0f)

/** One colour of a shape's fills and inner outline over each other; null when it is painted in any other way. */
private fun Node.onePaint(bevel: Float, sheer: Boolean, comp: Boolean): Int? {
    if (effects.any { it.visible && it.type.onSurface() }) return null
    var acc = Color.Transparent
    for (f in fills) if (f.visible && !(comp && f.isTouch())) { if (f.type != FillType.SOLID || f.imageId != null) return null; acc = f.color.toColor().over(acc) }
    val line = strokes.filter { it.visible && it.width > 0f }
    if (isLineBody()) return line[0].color.toInt()
    val empty = acc.alpha < 0.03f
    if (line.any { it.align == 2 || it.align == 0 && !(comp && it.width <= 3f) || it.paint != null && it.paint.type != FillType.SOLID }) return null
    if (line.isNotEmpty() && !sheer) {
        if (line.any { it.width > 3f }) return null
        val c = line.last().color.toColor()
        // A plate that is only outlined: a clear face in a light frame; else its sides go on from its outline
        if (empty) { if (!comp) return null; acc = c }
        else if (bevel <= 0.25f && acc.alpha > 0.97f) acc = c.over(acc)
    }
    val c = acc.toArgbLong().toInt()
    return if ((c ushr 24) < 8 && !sheer) null else c
}

private fun Node.looksBehind() = allEffects().any { it.seesBackdrop() }

internal fun solidMake(node: Node, flat: Node, tree: Map<String?, List<Node>>, sheer: Set<String>): SolidMake? {
    val bevel = node.bevel
    val comp = node.libKey != null
    val parts = ArrayList<Node>(); val zones = ArrayList<Node>(); val paint = ArrayList<Int>(); val thin = ArrayList<Node>()
    // What lies on the body, and which of it a later part covers
    val lies = ArrayList<Node>(); val hidden = HashSet<String>()
    fun covered(k: Node) { val b = k.bounds().inflate(0.5f); for (o in lies) { val c = o.bounds(); if (o.id != k.id && c.left >= b.left && c.top >= b.top && c.right <= b.right && c.bottom <= b.bottom) hidden += o.id } }
    var union = false; var words = 0; var size = 0f
    fun Rect.has(b: Rect) = contains(b.topLeft) && contains(Offset(b.right, b.bottom)) || b.left >= left && b.top >= top && b.right <= right && b.bottom <= bottom
    fun cuts(k: Node) = k.type in cutTypes && (k.type != NodeType.PATH || k.closed || k.segs.any { it.k == 4 } || comp && k.isLineBody()) && (k.type != NodeType.LINE || comp && k.isLineBody())
    fun part(k: Node): Boolean {
        if (!cuts(k) || k.opacity < 0.98f || parts.size >= 24) return false
        val b = k.bounds()
        for (o in parts) if (o.bounds().inflate(0.4f).overlaps(b)) {
            if (!comp || k.isLineBody() || o.isLineBody() || k.isArc() || o.isArc()) return false
            union = true
        }
        paint += k.onePaint(bevel, k.id in sheer, comp) ?: return false
        parts += k; zones += k
        covered(k)
        return true
    }
    fun go(id: String, held: Node?): Boolean {
        for (k in tree[id].orEmpty()) {
            if (!k.visible || k.opacity < 0.02f) continue
            if (k.has3d() || k.isMask) return false
            val clear = k.id !in sheer && k.isContainer && k.fills.none { it.visible } && k.strokes.none { it.visible && it.width > 0f }
            if (clear) { if (!go(k.id, held)) return false; continue }
            val b = k.bounds()
            if (comp && !k.isContainer) lies += k
            val on = held ?: parts.lastOrNull { !it.isLineBody() && !it.isArc() && it.bounds().inflate(0.6f).has(b) }
            val icon = k.type == NodeType.PATH && max(k.w, k.h) <= 34f && !(k.isLineBody() && max(k.w, k.h) > 26f) || k.type != NodeType.TEXT && !k.isContainer && max(k.w, k.h) < 14f && min(k.w, k.h) < 5f
            if (on != null) {
                val pane = on.bounds()
                if (!pane.deflate(max(1f, bevel)).has(b)) {
                    val edge = b.left <= pane.left + 0.8f || b.top <= pane.top + 0.8f || b.right >= pane.right - 0.8f || b.bottom >= pane.bottom - 0.8f
                    // What reaches the edge goes on down the side
                    if (edge && k.type != NodeType.TEXT && !icon && (min(b.width, b.height) > 4f || min(b.width, b.height) > min(pane.width, pane.height) * 0.6f) && on.id !in sheer && k.id !in sheer && !(comp && (k.opacity < 0.98f || k.looksBehind()))) {
                        if (zones.size >= 32 || k.opacity < 0.98f) return false
                        zones += k; covered(k); paint += k.onePaint(bevel, false, false)?.takeIf { (it ushr 24) > 250 } ?: return false
                    }
                }
                if (k.isContainer && !go(k.id, if (held != null || k.clip) (held ?: k) else null)) return false
                continue
            }
            if (k.type == NodeType.TEXT) { if (!comp && k.fontSize > 28f) return false; words += k.text.length; size = max(size, k.fontSize); continue }
            if (!comp && (icon || k.isLineBody() || k.fills.none { it.visible } && k.id !in sheer)) return false
            if (icon) { words += 3; size = max(size, min(k.w, k.h)); continue }
            // A veil that fades away isn't a thing
            if (comp && k.id !in sheer && (k.opacity < 0.98f || k.fills.any { it.visible && it.fades() && !it.isTouch() })) { if (k.isContainer && !go(k.id, k)) return false; continue }
            if (min(b.width, b.height) < 1.6f) { if (!comp) return false; thin += k; continue }
            // A notch for a label in an outline
            val over = parts.firstOrNull { it.bounds().overlaps(b) }
            // (and a drop of glass that has swollen over the edge under a finger)
            if (comp && over != null && k.id !in sheer && (k.looksBehind() || b.height < over.h && b.width * b.height < over.w * over.h * 0.15f)) { if (k.isContainer && !go(k.id, k)) return false; continue }
            if (!part(k)) return false
            if (k.isContainer && !go(k.id, k.takeIf { it.clip })) return false
        }
        return true
    }
    val own = flat.type != NodeType.GROUP && !(comp && flat.id !in sheer && flat.fills.any { it.visible && it.fades() && !it.isTouch() }) && (flat.id in sheer || flat.fills.any { it.visible } || comp && flat.strokes.any { it.visible && it.width > 0f })
    if (own) { if (!part(flat)) return null } else if (!flat.isContainer) return null
    if (!go(flat.id, flat.takeIf { own && it.clip })) return null
    if (parts.isEmpty()) for (k in thin) if (!part(k)) return null
    if (parts.isEmpty()) return if (comp && words > 0) SolidMake(null, words, size) else null
    // See-through and solid shapes in one body: it is all solid, in the colours they have on white
    if (sheer.isEmpty() && paint.any { (it ushr 24) != (paint[0] ushr 24) }) for (i in paint.indices) paint[i] = Color(paint[i]).over(Color.White).toArgbLong().toInt()
    return SolidMake(SolidBody(parts, zones, flat.center(), paint.toIntArray(), union, parts.any { it.id in sheer }, hidden))
}

/** Kept per open file (in its [ImageCache]). */
internal class SolidCache(private val redone: () -> Unit = {}) {
    private class Turned(val shape: SolidShape, val key: Int, val view: SolidView)
    private val views = HashMap<String, Turned>()

    /** The solid as it is turned, lit and placed now; the same one while nothing of that changes. */
    fun view(node: Node, shape: SolidShape, bleed: Float): SolidView {
        var key = node.matrix3dValues(0f).contentHashCode()
        for (v in floatArrayOf(node.lightDir, node.gloss, node.depthShade, node.tiltX, node.tiltY, node.x, node.y, bleed)) key = key * 31 + v.hashCode()
        views[node.id]?.let { if (it.shape === shape && it.key == key) return it.view }
        if (views.size > 256) views.clear()
        return SolidView(node, shape, bleed).also { views[node.id] = Turned(shape, key, it) }
    }

    private class Bend(val shape: SolidShape, val turned: Int, val mask: app.maket.platform.GlassMask?, val box: Rect)
    private val bends = HashMap<String, Bend>()

    /** The glass bend of layer [id], kept while it stands still. */
    fun glass(id: String, shape: SolidShape, turned: Int, box: Rect, make: () -> app.maket.platform.GlassMask?): app.maket.platform.GlassMask? {
        bends[id]?.let { b ->
            if (b.shape === shape && b.turned == turned && b.box == box) return b.mask
            // Only moved (scrolled), in another colour, or stretched for a moment: the same bend goes along
            val m = b.mask
            if (m != null && b.turned == turned && b.shape.source === shape.source && b.box.width > 1f && box.width > 1f) {
                val k = max(box.width / b.box.width, box.height / b.box.height)
                return app.maket.platform.GlassMask(m.w, m.h, m.argb, m.px * k, box.center.x + (m.originX - b.box.center.x) * k, box.center.y + (m.originY - b.box.center.y) * k).also { it.native = m.native }
            }
        }
        if (bends.size > 128) bends.clear()
        return make().also { bends[id] = Bend(shape, turned, it, box) }
    }

    /** Turns once a moment has passed since the last rough body: whatever drew it is drawn again. */
    private val rested = androidx.compose.runtime.mutableStateOf(0)
    private var waiting: kotlinx.coroutines.Job? = null
    private fun wake() {
        // (read here, so that whatever is being drawn now is drawn again when it turns)
        rested.value
        waiting?.cancel()
        waiting = photoScope.launch { kotlinx.coroutines.delay(REST + 20L); redone(); rested.value++ }
    }
    private companion object { const val REST = 180L }

    private class Rasters(val look: Node, val stamp: Int) { val made = HashMap<Int, Raster?>() }
    private val kept = HashMap<String, Rasters>()
    private val map = LinkedHashMap<String, SolidEntry>()

    /**
     * A component whose surface is a pane inside it (a glass tab bar, a floating button with a shadow): with thickness the
     * whole object is that pane, so its glass, blur and shadow belong to the object and not to a sheet lying on its face.
     */
    class Lift(val kids: List<Node>, val rounded: Boolean, val tree: Map<String?, List<Node>>, val effects: List<app.maket.model.Effect>, val panes: Set<String>)
    private val lifts = HashMap<String, Pair<Lift, Boolean>>()

    fun lift(node: Node, tree: Map<String?, List<Node>>): Lift? {
        if (!node.isContainer || node.depth <= 0f || node.fills.any { it.visible && !(node.libKey != null && it.fades()) } || node.allEffects().any { it.seesBackdrop() }) return null
        val kids = descendants(node.id, tree)
        val rounded = node.bevel > 0.25f
        lifts[node.id]?.let { (l, some) -> if (l.rounded == rounded && l.kids.size == kids.size && kids.indices.all { kids[it] === l.kids[it] }) return if (some) l else null }
        val painted = ArrayList<Rect>()
        val panes = ArrayList<Node>()
        // What else has a body of its own (not words, nor what lies on a pane)
        var solid = 0.0
        fun go(id: String) {
            for (k in tree[id].orEmpty()) {
                if (!k.visible || k.opacity < 0.02f) continue
                val b = k.bounds()
                val fx = k.allEffects()
                val pane = k.type != NodeType.TEXT && k.type != NodeType.GROUP && !k.has3d() && fx.any { it.visible && (it.seesBackdrop() || it.type == EffectType.DROP_SHADOW) } && fx.none { it.visible && it.progressive } && painted.none { it.overlaps(b) }
                if (pane) panes += k
                else if (k.isContainer && !k.has3d() && k.fills.none { it.visible } && fx.none { it.visible }) { go(k.id); continue }
                if (!pane && k.type != NodeType.TEXT && panes.none { it.bounds().overlaps(b) }) solid += (b.width * b.height).toDouble()
                painted += b
            }
        }
        go(node.id)
        val much = panes.sumOf { (it.w * it.h).toDouble() }
        // A few glass buttons and a title are an object of glass too, however little of its box they fill
        val some = panes.isNotEmpty() && (much > node.w * node.h * 0.45 || much > solid && panes.any { p -> p.allEffects().any { it.seesBackdrop() } })
        val ids = panes.mapTo(HashSet()) { it.id }
        val own = HashMap<String?, List<Node>>()
        if (some) for (p in kids.mapTo(HashSet<String?>()) { it.parentId } + node.id) tree[p]?.let { l ->
            own[p] = if (l.none { it.id in ids }) l else l.map { k -> if (k.id !in ids) k else k.copy(shadow = null, effects = k.allEffects().filter { it.type != EffectType.DROP_SHADOW && !(rounded && it.seesBackdrop()) }) }
        }
        // (the most telling pane gives the object its effects: a glass one before one that only has a shadow)
        val main = panes.maxByOrNull { it.w * it.h * (if (it.allEffects().any { e -> e.seesBackdrop() }) 100f else 1f) }
        val l = Lift(kids, rounded, own, main?.allEffects().orEmpty().filter { it.visible && (it.seesBackdrop() || it.type == EffectType.DROP_SHADOW) }, ids)
        if (lifts.size > 64) lifts.clear()
        lifts[node.id] = l to some
        return if (some) l else null
    }

    private class Made(val node: Node, val kids: List<Node>, val sheer: Set<String>, val make: SolidMake?)
    private val makes = HashMap<String, Made>()
    private fun make(node: Node, flat: Node, whole: Map<String?, List<Node>>, tree: Map<String?, List<Node>>, sheer: Set<String>): SolidMake? {
        val kids = if (node.isContainer) descendants(node.id, whole) else emptyList()
        val at = if (whole === tree) node.id + "?" else node.id
        makes[at]?.let { m -> if (m.node === node && m.sheer == sheer && m.kids.size == kids.size && kids.indices.all { kids[it] === m.kids[it] }) return m.make }
        if (makes.size > 256) makes.clear()
        return solidMake(node, flat, tree, sheer).also { makes[at] = Made(node, kids, sheer, it) }
    }

    private val thins = HashMap<String, Pair<Node, Node>>()
    /**
     * A component as thick and as round as suits it: one of nothing but words and icons is never a block (a short one gets
     * a little of the thickness, a long one only turns), and the rounding leaves room for what lies on the face.
     */
    fun fitted(node: Node, tree: Map<String?, List<Node>>): Node {
        // A blur that fades away has no edge to be thick at
        if (node.depth > 0f && node.libKey != null && node.allEffects().any { it.visible && it.progressive }) {
            thins[node.id]?.let { (a, x) -> if (a === node) return x }
            return node.copy(depth = 0f, bevel = 0f).also { thins[node.id] = node to it }
        }
        if (node.libKey == null || node.depth <= 0f || !node.isContainer) return node
        val m = make(node, node.flatFace(), tree, tree, emptySet())
        var d = node.depth; var b = node.bevel
        val glass = if (m?.body == null && b > 0.25f) lift(node, tree) else null
        if (glass != null) glass.kids.filter { it.id in glass.panes }.maxByOrNull { it.w * it.h }?.let { b = min(b, min(it.w, it.h) * 0.36f) }
        else if (m?.body != null && m.body.parts.any { p -> p.fills.none { it.visible } && !p.isLineBody() }) b = 0f
        else if (m?.body != null) { val p = m.body.parts.maxBy { it.w * it.h }; b = min(b, max(1f, min(p.w, p.h) * (if (m.body.parts.any { !it.isLineBody() && it.strokes.any { s -> s.visible && s.width > 0f } }) 0.2f else 0.36f))) }
        else if (m != null && !node.allEffects().any { it.seesBackdrop() }) { d = if (m.words <= 14 && m.size >= 12f) min(d, m.size * 0.16f) else 0f; b = 0f }
        if (d == node.depth && b == node.bevel) return node
        thins[node.id]?.let { (a, x) -> if (a === node && x.depth == d && x.bevel == b) return x }
        if (thins.size > 128) thins.clear()
        return node.copy(depth = d, bevel = b).also { thins[node.id] = node to it }
    }

    fun get(node: Node, flat: Node, whole: Map<String?, List<Node>>, env: RenderEnv): SolidShape? {
        val lift = lift(node, whole)
        val tree = lift?.tree ?: whole
        // Glass and frosted panes are next to nothing in a picture, yet it is they that are the body
        val sheer = if (lift != null && lift.effects.any { it.seesBackdrop() }) lift.panes else if (node.isContainer && node.allEffects().any { it.seesBackdrop() }) setOf(node.id) else emptySet()
        val body = make(node, flat, whole, tree, sheer)?.body?.let { b -> if (env.scales.isEmpty()) b else b.pressed(env.scales, node.id, tree) }
        // Something passing (a glow, a fade) that can't be told so: what it was goes on for that moment
        if (body == null && env.live && node.libKey != null) cuts[node.id]?.let { c -> if (c.depth == node.depth && app.maket.platform.nowMillis() - c.at < 700L && c.shape != null) { wake(); return c.shape } }
        bodies[node.id] = body
        if (bodies.size > 256) bodies.clear()
        if (body != null) return cut(node, flat, tree, env, body, sheer)
        val key = flat.copy(x = 0f, y = 0f, name = "", parentId = null, interactions = emptyList(), reaction = null, overlay = null, depth = node.depth, bevel = node.bevel, depthColor = node.depthColor, camera = 0f)
        val kids = if (node.isContainer) descendants(node.id, tree) else emptyList()
        // Only its own photos matter: another picture that has just loaded doesn't make every solid anew
        var stamp = FontRegistry.version.value.hashCode()
        fun photo(id: String) { env.imageCache.get(id, env.images); stamp = stamp * 31 + env.imageCache.state(id) }
        fun photos(n: Node) { n.imageId?.let { photo(it) }; for (f in n.fills) f.imageId?.let { photo(it) } }
        photos(flat); kids.forEach { photos(it) }
        val old = map[node.id]
        val now = app.maket.platform.nowMillis()
        // (a rough one is made properly as soon as the slider rests)
        if (old != null && old.draft) rested.value
        if (old != null && !(old.draft && now - old.at > REST) && old.stamp == stamp && old.key == key && sameKids(old, kids, flat.x, flat.y)) {
            // Only turned: the very same face, with its text already laid out and its outline built
            if (old.x == flat.x && old.y == flat.y) node.cachedFlat = old.flat
            return old.shape
        }
        // While its layers animate the body stays as it was (stretched with the layer) and is made anew once they rest
        if (env.live && old?.shape != null && old.key.depth == key.depth && old.key.bevel == key.bevel && old.stamp == stamp) {
            val since = if (now - (seenAt[node.id] ?: 0L) < 250L) (movingFrom[node.id] ?: now) else now
            seenAt[node.id] = now; movingFrom[node.id] = since
            val still = lastAsked[node.id]?.let { (k0, kids0, t0) -> if (k0 == key && kids0.size == kids.size && kids.indices.all { kids[it] === kids0[it] || kids[it] == kids0[it] }) t0 else null }
            if (still == null) lastAsked[node.id] = Triple(key, kids, now)
            // (what never rests, a spinner, is followed as often as it can be afforded)
            val rest = still != null && now - still >= 90L
            val follow = now - since > 400L && now - old.at > max(60L, old.took * 4)
            if (!rest && !follow) {
                wake()
                val kx = key.w / old.key.w.coerceAtLeast(1f); val ky = key.h / old.key.h.coerceAtLeast(1f)
                return if (abs(kx - 1f) < 0.001f && abs(ky - 1f) < 0.001f) old.shape else old.shape.stretched(kx, ky)
            }
        }
        // The picture its edge is traced from doesn't depend on the thickness: a slider of the panel reuses it
        val look = flat.copy(x = 0f, y = 0f, name = "", parentId = null, interactions = emptyList(), reaction = null, overlay = null)
        var same = false
        val rasters = kept[node.id]?.takeIf { it.stamp == stamp && it.look == look && sameKids(old ?: return@takeIf false, kids, flat.x, flat.y) }?.also { same = true } ?: Rasters(look, stamp)
        if (kept.size > 24) kept.clear()
        kept[node.id] = rasters
        // A slider of the thickness or the rounding, on something heavy: a rough body for as long as it moves
        val draft = same && old != null && old.key != key && old.took > 24 && now - old.at < 450
        val shape = runCatching { buildSolid(node, flat, tree, env, rasters.made, draft, sheer) }.getOrNull()
        val end = app.maket.platform.nowMillis()
        if (draft) { wake(); rested.value }
        map.remove(node.id)
        map[node.id] = SolidEntry(key, kids, flat, stamp, shape, draft, if (draft && old != null) old.took else end - now, end)
        while (map.size > 256) map.remove(map.keys.first())
        return shape
    }

    private val bodies = HashMap<String, SolidBody?>()
    private val seenAt = HashMap<String, Long>()
    private val movingFrom = HashMap<String, Long>()
    private val lastAsked = HashMap<String, Triple<Node, List<Node>, Long>>()

    /** What [id]'s body was cut from, as last drawn. */
    fun body(id: String): SolidBody? = bodies[id]

    private class Cut(val draft: Boolean, val places: List<Node>, val outline: List<Node>, val depth: Float, val bevel: Float, val base: SolidShape?, val paint: IntArray, val side: Long, val shape: SolidShape?, val took: Long, val at: Long)
    private val cuts = LinkedHashMap<String, Cut>()
    private class Wanted(val outline: List<Node>, val places: List<Node>, val since: Long, val shape: SolidShape)
    private val wanted = HashMap<String, Wanted>()

    /** A body told by its shapes alone: neither a label, nor a colour, nor the turn makes it anew. */
    private fun cut(node: Node, flat: Node, tree: Map<String?, List<Node>>, env: RenderEnv, body: SolidBody, sheer: Set<String>): SolidShape? {
        fun paint(s: SolidShape?): SolidShape? = s?.recoloured(body.paint[0], body.colors(s), if (body.alpha == 0 && node.depthColor != 0L) (node.depthColor.toInt() ushr 24) else body.alpha, node.depthColor.toInt())
        val now = app.maket.platform.nowMillis()
        val old = cuts[node.id]
        var draft = false
        if (old != null && old.depth == node.depth && old.bevel == node.bevel) {
            val same = old.outline == body.outline && old.places == body.places
            if (same && (!old.draft || now - old.at < 90L)) {
                wanted.remove(node.id)
                if (old.draft) { rested.value; wake() }
                if (old.side == node.depthColor && old.paint.contentEquals(body.paint)) return old.shape
                val s = paint(old.base)
                cuts[node.id] = Cut(old.draft, old.places, old.outline, old.depth, old.bevel, old.base, body.paint, node.depthColor, s, old.took, old.at)
                return s
            }
            // It moves, and is heavy to make: the one there is, stretched, while that is what happens to it; else a rough one
            val from = old.base
            if (!same && env.live && from != null && old.bevel > 0.25f && old.took > 2L) {
                val w = wanted[node.id]
                if (w != null && w.outline == body.outline && w.places == body.places) { if (now - w.since < 90L) { wake(); return w.shape } }
                else {
                    val b0 = old.outline.boxed(); val b1 = body.box
                    val kx = b1.width / b0.width.coerceAtLeast(1f); val ky = b1.height / b0.height.coerceAtLeast(1f)
                    if (kx in 0.7f..1.4f && ky in 0.7f..1.4f && old.outline.stretchedTo(body.outline, b0, b1, kx, ky)) {
                        val s = paint(from.stretched(kx, ky, b1.left - b0.left * kx, b1.top - b0.top * ky))!!.also { it.stretchOf(from) }
                        wanted[node.id] = Wanted(body.outline, body.places, now, s)
                        wake()
                        return s
                    }
                    draft = true
                    // (what takes long even so doesn't follow every frame)
                    if (old.draft && old.took > 9L && now - old.at < old.took * 3 && now - old.at < 90L) { wake(); return old.shape }
                }
            }
            wanted.remove(node.id)
        }
        val base = runCatching { buildSolid(node, flat, tree, env, HashMap(), draft, sheer, body) }.getOrNull()
        val end = app.maket.platform.nowMillis()
        if (draft) { rested.value; wake() }
        val s = paint(base)
        cuts.remove(node.id)
        cuts[node.id] = Cut(draft, body.places, body.outline, node.depth, node.bevel, base, body.paint, node.depthColor, s, if (draft && old != null) max(end - now, old.took / 3) else end - now, end)
        while (cuts.size > 256) cuts.remove(cuts.keys.first())
        return s
    }

    private fun List<Node>.boxed(): Rect = map { it.bounds() }.reduce { a, b -> Rect(min(a.left, b.left), min(a.top, b.top), max(a.right, b.right), max(a.bottom, b.bottom)) }
    /** The same shapes, each stretched as the box around them all. */
    private fun List<Node>.stretchedTo(o: List<Node>, b0: Rect, b1: Rect, kx: Float, ky: Float) = size == o.size && indices.all { i ->
        val a = this[i]; val b = o[i]
        a.type == b.type && a.rotation == b.rotation && a.sides == b.sides && a.segs.size == b.segs.size && a.points.size == b.points.size && a.arcSweep == b.arcSweep && abs(a.roundness() * ky - b.roundness()) < 1.5f &&
            abs(b1.left + (a.x - b0.left) * kx - b.x) < 1.5f && abs(b1.top + (a.y - b0.top) * ky - b.y) < 1.5f && abs(a.w * kx - b.w) < 1.5f && abs(a.h * ky - b.h) < 1.5f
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
    if (onlyScaled()) return unscaled()
    (cachedFlat as? Node)?.let { return it }
    return copy(
        tiltX = 0f, tiltY = 0f, depth = 0f, bevel = 0f, gloss = 0f, lightDir = 0f, depthShade = 0f, opacity = 1f, blend = LayerBlend.NORMAL, shadow = null, isMask = false,
        effects = allEffects().filter { it.visible && it.type.onSurface() },
        // (its size and how much of it is seen belong to the whole; its letters are the face's own)
        pose = pose?.takeIf { it.text.isNotEmpty() || it.trim != null }?.let { app.maket.model.Pose(px = it.px, py = it.py, text = it.text, trim = it.trim) },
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
    val it = pieces()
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

/** With points where its edges pass the borders of [places]: a colour ends there. */
private fun Pts.cutAt(places: List<Node>): Pts {
    val out = Pts()
    for (i in 0 until size) {
        val j = (i + 1) % size
        val dx = x[j] - x[i]; val dy = y[j] - y[i]; val l = hypot(dx, dy)
        out.add(x[i], y[i])
        if (l < 0.5f) continue
        val e = 0.12f / l
        val ts = ArrayList<Float>()
        for (p in places) {
            if (abs(dx) > 1e-3f) for (v in floatArrayOf(p.x, p.x + p.cornerRadius, p.x + p.w - p.cornerRadius, p.x + p.w)) { val t = (v - x[i]) / dx; val q = y[i] + dy * t; if (t > e * 2f && t < 1f - e * 2f && q > p.y - 1f && q < p.y + p.h + 1f) ts += t }
            if (abs(dy) > 1e-3f) for (v in floatArrayOf(p.y, p.y + p.cornerRadius, p.y + p.h - p.cornerRadius, p.y + p.h)) { val t = (v - y[i]) / dy; val q = x[i] + dx * t; if (t > e * 2f && t < 1f - e * 2f && q > p.x - 1f && q < p.x + p.w + 1f) ts += t }
        }
        ts.sort()
        var last = -1f
        for (t in ts) if (t - last > e * 3f) { last = t; out.add(x[i] + dx * (t - e), y[i] + dy * (t - e)); out.add(x[i] + dx * (t + e), y[i] + dy * (t + e)) }
    }
    return out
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

    /** The colour most of a see-through layer has: its pane, not the opaque labels on it. */
    val film: Int by lazy {
        val much = IntArray(256)
        for (c in px) much[c ushr 24]++
        val a = (4..255).maxByOrNull { much[it] } ?: 0
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (c in px) if (abs((c ushr 24) - a) <= 3) { r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF; n++ }
        if (n == 0) 0 else (a shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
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
                drawNode(flat, tree, RenderEnv(env.measurer, env.images, env.imageCache, hiddenTextId = env.hiddenTextId, pixelScale = k, trackBackdrop = false, cacheBackdrops = false, rawPhotos = env.rawPhotos, photos = 2, pages = env.pages, liveInside = env.liveInside))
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
private class SmoothInset(n: Int, px: FloatArray, py: FloatArray, next: IntArray, bevel: Float, flatTop: Boolean, thin: Float, points: Float = 110000f) {
    val cell: Float
    val left: Float; val top: Float
    val w: Int; val h: Int
    private val v: FloatArray

    init {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (i in 0 until n) { l = min(l, px[i]); r = max(r, px[i]); t = min(t, py[i]); b = max(b, py[i]) }
        // (fine enough for the thinnest parts, too)
        cell = max(max(0.12f, min(bevel / 32f, thin / 6f)), sqrt((r - l) * (b - t) / points))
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
                if (own <= 0f || flatTop && own >= bevel) continue
                // (a figure without a flat face keeps its very top soft too)
                val q = if (flatTop) ((own / bevel - 0.72f) / 0.28f).coerceIn(0f, 1f) else 0f
                // (never less than about a cell: on a thin spike the ridge would alternate from cell to cell)
                val steps = own / cell
                val rr = max(steps * 0.42f, min(1.5f, steps * 0.85f)) * (1f - q * q * (3f - 2f * q))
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

    /** The distance at a point of the grid; negative outside. */
    fun node(x: Int, y: Int) = v[y * w + x]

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

private fun buildSolid(node: Node, flat: Node, tree: Map<String?, List<Node>>, env: RenderEnv, made: HashMap<Int, Raster?>, draft: Boolean = false, sheer: Set<String> = emptySet(), body: SolidBody? = null): SolidShape? {
    fun traceOf(side: Int): Raster? = made.getOrPut(side) { rasterOf(flat, tree, env, side) }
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
    val plain = body != null || shapeLike && !strokes && kids.isEmpty() && flat.type != NodeType.IMAGE && flat.effects.isEmpty() && fills.all { it.type == FillType.SOLID }
    var raster: Raster? = null
    // The paint of a layer whose body had to be traced from something more solid
    var bare: Raster? = null
    var exact = body != null || shapeLike && !outside
    // The rounding shows the layer's picture, so it has to be sharp; plain sides only need its edge
    val fine = if (rounded) (max(flat.w, flat.h) * 2.5f).toInt().coerceIn(320, 1024) else 320
    if ((node.depthColor == 0L || rounded) && !plain || !exact) {
        raster = traceOf(if (exact) fine else max(fine, 480)) ?: return null
        // Clear glass (no paint, or next to none) still has a body: its edge is taken from the layer as if it were painted
        if (!exact && raster.px.maxOf { it ushr 24 } < 24 && kids.isEmpty()) {
            bare = raster
            raster = rasterOf(flat.copy(fills = listOf(app.maket.model.Fill(0xFF000000))), tree, env, max(fine, 480)) ?: return null
        }
        else if (!exact && sheer.isNotEmpty()) {
            fun Node.painted() = if (id in sheer) copy(fills = listOf(app.maket.model.Fill(0xFF000000)), opacity = 1f, effects = emptyList(), shadow = null) else this
            bare = raster
            raster = rasterOf(flat.painted(), tree.mapValues { (_, l) -> if (l.any { it.id in sheer }) l.map { it.painted() } else l }, env, max(fine, 480)) ?: return null
        }
        // A cut-out photo: its own silhouette, not its box
        if (exact && flat.type == NodeType.IMAGE) {
            val r = raster
            val holes = r.px.count { (it ushr 24) < 200 } / r.px.size.toFloat()
            val box = r.k * r.k * flat.w * flat.h / r.px.size
            if (holes > 1f - box * (if (flat.rotation == 0f) 0.97f else 0.9f) + (if (flat.cornerRadius > 0f || flat.cornerRadii.any { it > 0f }) 0.2f else 0.02f)) {
                exact = false
                raster = traceOf(max(fine, 480)) ?: return null
            }
        }
    }
    var loops: List<Pts>
    if (exact) {
        val path = if (body == null) flat.outline() else null
        var evenOdd = path?.fillType == PathFillType.EvenOdd || body?.parts?.singleOrNull()?.outline()?.fillType == PathFillType.EvenOdd
        fun Node.around(): List<Pts> {
            val o = center()
            val l: List<Pts> = if (isLineBody()) this.strokes.first { it.visible }.let { s -> val open = type != NodeType.ELLIPSE || abs(arcSweep) < 359f; app.maket.platform.strokeOutline(outline(), s.width, s.effectiveCap(open), s.effectiveJoin(open)) }?.let { p ->
                runCatching { Path().also { it.op(p, Path(), androidx.compose.ui.graphics.PathOperation.Union) } }.getOrNull()?.takeIf { !it.isEmpty } ?: p }?.polylines(o.x, o.y, rotation).orEmpty()
            else roundLoops() ?: outline().polylines(o.x, o.y, rotation)
            return if (o == c) l else l.map { q -> Pts().also { p -> for (i in 0 until q.size) p.add(q.x[i] + o.x - c.x, q.y[i] + o.y - c.y) } }
        }
        val pieces = body?.parts?.map { it.around() }
        loops = if (pieces != null && body.union) {
            // They run into each other: one body of them all
            var all = Path()
            for (l in pieces) {
                val p = Path()
                for (q in l) { for (i in 0 until q.size) if (i == 0) p.moveTo(q.x[i], q.y[i]) else p.lineTo(q.x[i], q.y[i]); p.close() }
                all = if (all.isEmpty) p else Path().also { it.op(all, p, androidx.compose.ui.graphics.PathOperation.Union) }
            }
            evenOdd = all.fillType == PathFillType.EvenOdd
            all.polylines(0f, 0f, 0f)
        } else pieces?.flatten() ?: flat.roundLoops() ?: path!!.polylines(c.x, c.y, flat.rotation)
        loops = loops.map { it.simplified(0.04f) }.filter { it.size >= 3 && abs(it.area()) > 0.5f }
        if (body != null && body.places.isNotEmpty()) loops = loops.map { l -> l.cutAt(body.places) }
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
    // A cut-out photo's edge comes from pixels: past a few hundred points they only follow its noise, and every one of
    // them costs a column of the skin in each frame it turns
    val traced = !exact && flat.type != NodeType.TEXT
    if (traced) loops = loops.sortedByDescending { abs(it.area()) }.let { l -> val whole = l.sumOf { abs(it.area()).toDouble() }; l.filterIndexed { i, p -> i < 24 && (i == 0 || abs(p.area()) > whole * 0.0004) } }
    val most = if (draft) 320 else if (traced) 720 else 1400
    var tol = if (traced) max(0.12f, max(flat.w, flat.h) / 1600f) else 0.3f
    while (loops.sumOf { it.size } > most && tol < 20f) { loops = loops.map { it.simplified(tol) }.filter { it.size >= 3 }; tol *= 1.8f }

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

    // The outline's points with the directions they go inside. At an inner corner the slope is a fan: several columns
    // leave the same point, or a single one would have to cover the whole turn
    val qx = ArrayList<Float>(); val qy = ArrayList<Float>(); val edgeX = ArrayList<Float>(); val edgeY = ArrayList<Float>()
    val starts = IntArray(loops.size)
    loops.forEachIndexed { li, l ->
        starts[li] = qx.size
        fun edge(i: Int): Offset { val j = (i + 1) % l.size; val dx = l.x[j] - l.x[i]; val dy = l.y[j] - l.y[i]; val q = max(1e-5f, hypot(dx, dy)); return Offset(dy / q, -dx / q) }
        for (i in 0 until l.size) {
            val a = edge((i + l.size - 1) % l.size); val b = edge(i)
            val turn = kotlin.math.atan2(a.x * b.y - a.y * b.x, a.x * b.x + a.y * b.y)
            val fan = if (rounded && turn < -0.3f) ceil(-turn / 0.2f).toInt() else 0
            // (an extra point's own "edge" has no length; its normal is the fan's there)
            for (k in 0 until fan) {
                val t = turn * (k + 0.5f) / fan
                qx += l.x[i]; qy += l.y[i]; edgeX += a.x * cos(t) - a.y * sin(t); edgeY += a.x * sin(t) + a.y * cos(t)
            }
            qx += l.x[i]; qy += l.y[i]; edgeX += b.x; edgeY += b.y
        }
    }
    val n = qx.size
    val px = qx.toFloatArray(); val py = qy.toFloatArray(); val next = IntArray(n); val prev = IntArray(n)
    for (li in starts.indices) {
        val a = starts[li]; val e = if (li + 1 < starts.size) starts[li + 1] else n
        for (i in a until e) { val j = if (i + 1 == e) a else i + 1; next[i] = j; prev[j] = i }
    }
    // Outward normal of each edge (inside on the right of the travel)
    val ex = edgeX.toFloatArray(); val ey = edgeY.toFloatArray()
    val nsx = FloatArray(n); val nsy = FloatArray(n); val nex = FloatArray(n); val ney = FloatArray(n)
    val ix = FloatArray(n); val iy = FloatArray(n)
    val crease = cos(38f * PI.toFloat() / 180f)
    var convex = loops.size == 1
    for (i in 0 until n) {
        val p = prev[i]
        val dot = ex[p] * ex[i] + ey[p] * ey[i]
        val outer = ex[p] * ey[i] - ey[p] * ex[i] >= 0f
        var mx = ex[p] + ex[i]; var my = ey[p] + ey[i]
        val ml = hypot(mx, my)
        if (ml < 1e-3f) { mx = ex[i]; my = ey[i] } else { mx /= ml; my /= ml }
        // At an outer corner the way in is longer than the distance to the sides; at an inner one the corner itself is the nearest
        val miter = if (outer) 1f / max(0.34f, mx * ex[i] + my * ey[i]) else 1f
        ix[i] = -mx * miter; iy[i] = -my * miter
        if (dot > crease) { nsx[i] = mx; nsy[i] = my; nex[p] = mx; ney[p] = my }
        else { nsx[i] = ex[i]; nsy[i] = ey[i]; nex[p] = ex[p]; ney[p] = ey[p] }
        if (ex[p] * ey[i] - ey[p] * ex[i] < -0.01f) convex = false
    }
    // How far in each point may go: until something else of the outline is as near as its own edge
    val limit = FloatArray(n) { Float.MAX_VALUE }
    val corners = ArrayList<Int>()
    var flatTop = true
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
        if (widest < bevel * 0.999f) {
            flatTop = false
            bevel = widest
            rise = min(rise, bevel * 1.2f)
            for (i in 0 until n) limit[i] = min(limit[i], bevel)
        }
    }
    // Between slopes that meet the distance to the outline has a fold; the height of the surface follows a smooth one
    val field = if (rounded && !(flatTop && limit.all { it >= bevel * 0.985f })) SmoothInset(n, px, py, next, bevel, flatTop, limit.sortedArray()[n / 5], if (draft) 8000f else if (traced) 34000f else 110000f) else null
    // Rings: how far inside, and which part of the solid (0 = the face's rounding, 1 = the straight side, 2 = the back's)
    val ringD = ArrayList<Float>(); val ringPart = ArrayList<Int>(); val ringT = ArrayList<Float>()
    val wall = depth - rise * 2f
    val curve = if (rounded) ceil(sqrt(bevel) * 1.3f).toInt().coerceIn(4, 11).let { if (traced) min(it, (9000 / n).coerceIn(4, 11)) else it } else 0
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
    // The skin's places and corners, growing as pieces are added
    val vx = Floats(); val vy = Floats(); val vz = Floats()
    val at = Ints(); val normal = Floats(); val tx = Floats(); val quad = Ints(); val parts = Ints(); val spare = Ints(); val under = Ints()
    val f3 = FloatArray(3)
    val out = FloatArray(4)
    /** The height and the normal of the rounded surface ([back] = the one behind) at a place [along] inside by its own column, [w] of the way by the smooth distance; [gx], [gy] = straight outward. */
    fun surface(x: Float, y: Float, along: Float, w: Float, back: Boolean, gx: Float, gy: Float) {
        val d = if (w > 0f) along + (f3[0].coerceIn(0f, bevel) - along) * w else along
        val up = (1f - d / bevel).coerceIn(0f, 1f) // sine of the profile's angle
        val co = sqrt(max(0f, 1f - up * up))
        // Towards a sharp corner the rounding runs out to a point instead of standing up as a thin blade, which would
        // stick out of the outline as soon as the figure turns
        var lift = 1f; var lx = 0f; var ly = 0f
        if (corners.isNotEmpty()) {
            var best = bevel; var c0 = -1
            for (k in corners) { val q = hypot(px[k] - x, py[k] - y); if (q < best) { best = q; c0 = k } }
            if (c0 >= 0) {
                val t = best / bevel
                lift = max(0.05f, sqrt(t * (2f - t)))
                val q = (1f - t) / lift / bevel / max(1e-3f, best)
                lx = (x - px[c0]) * q; ly = (y - py[c0]) * q
            }
        }
        out[0] = if (back) -depth + rise * (1f - co * lift) else -rise * (1f - co * lift)
        // The ellipse's normal: outward and up parts, and how the surface falls towards a corner
        val a = rise * up; val b = bevel * co; val l = max(1e-5f, hypot(a, b))
        val o = a / l * lift; val fall = if (lift >= 1f) 0f else rise * bevel * co * co / l
        val nx = (gx + (-f3[1] - gx) * w) * o - lx * fall; val ny = (gy + (-f3[2] - gy) * w) * o - ly * fall; val nz = b / l
        val q = max(1e-5f, sqrt(nx * nx + ny * ny + nz * nz))
        out[1] = nx / q; out[2] = ny / q; out[3] = if (back) -nz / q else nz / q
    }
    fun place(x: Float, y: Float, z: Float): Int { vx.add(x); vy.add(y); vz.add(z); under.add(-1); return vx.size - 1 }
    fun corner(place: Int, tx0: Float, ty0: Float): Int { at.add(place); normal.add(out[1]); normal.add(out[2]); normal.add(out[3]); tx.add(tx0); tx.add(ty0); return at.size - 1 }

    // Columns: every point of the outline, ring by ring
    val spot = Array(rings) { IntArray(n) }
    val first = Array(rings) { IntArray(n) }; val second = Array(rings) { IntArray(n) }
    // Grain, gradients and photos go on round the corner (mirrored, as on a stretched canvas); a stroke or
    // something inside doesn't: there the very edge runs down the side
    val wraps = exact && !strokes && kids.isEmpty() && flat.type != NodeType.FRAME
    val hair = raster?.let { 1.4f / it.k } ?: 0f
    for (r in 0 until rings) for (i in 0 until n) {
        val along = min(ringD[r], limit[i])
        val x = px[i] + ix[i] * along; val y = py[i] + iy[i] * along
        val part = ringPart[r]
        val inside = min(when (part) { 1 -> if (wraps) hair + max(0f, wall) * min(ringT[r], 1f - ringT[r]) else hair; else -> max(hair, ringD[r]) }, max(hair, limit[i]))
        val ux = px[i] + ix[i] * inside; val uy = py[i] + iy[i] * inside
        if (part == 1 || !rounded) {
            val z = if (part == 1) -rise - max(0f, wall) * ringT[r] else if (part == 0) 0f else -depth
            spot[r][i] = if (i > 0 && prev[i] == i - 1 && px[i] == px[i - 1] && py[i] == py[i - 1]) spot[r][i - 1] else place(x, y, z)
            out[3] = 0f
            out[1] = nsx[i]; out[2] = nsy[i]; first[r][i] = corner(spot[r][i], ux, uy)
            out[1] = nex[prev[i]]; out[2] = ney[prev[i]]; second[r][prev[i]] = corner(spot[r][i], ux, uy)
            continue
        }
        // Close to the outline the point's own distance is exact; further in the smooth one takes over
        var w = 0f
        if (field != null && along > field.cell) {
            field.at(x, y, f3)
            w = ((along - field.cell) / (field.cell * 2f)).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
        }
        val creased = nsx[i] != nex[prev[i]] || nsy[i] != ney[prev[i]]
        surface(x, y, along, w, part == 2, nsx[i], nsy[i])
        // Rings that ran into the middle of the figure lie on each other there: one place
        val old = if (r > 0 && abs(min(ringD[r - 1], limit[i]) - along) < 1e-4f && ringPart[r - 1] == part) spot[r - 1][i] else -1
        val twin = if (along == 0f && i > 0 && prev[i] == i - 1 && px[i] == px[i - 1] && py[i] == py[i - 1]) spot[r][i - 1] else -1
        // (the side starts where the rounding ends)
        val seam = if (along == 0f && r > 0 && ringD[r - 1] == 0f && abs(vz.a[spot[r - 1][i]] - out[0]) < 1e-3f) spot[r - 1][i] else -1
        spot[r][i] = if (old >= 0) old else if (seam >= 0) seam else if (twin >= 0) twin else place(x, y, out[0])
        first[r][i] = corner(spot[r][i], ux, uy)
        if (creased && w < 1f) surface(x, y, along, w, part == 2, nex[prev[i]], ney[prev[i]])
        second[r][prev[i]] = corner(spot[r][i], ux, uy)
    }
    // Which points of the grid the columns cover well: there the grid isn't needed
    val covered = if (field != null) BooleanArray(field.w * field.h) else null
    fun cover(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float) {
        val f = field ?: return; val to = covered ?: return
        val area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)
        if (area < 1e-7f) return
        val x0 = max(0, ((min(ax, min(bx, cx)) - f.left) / f.cell).toInt()); val x1 = min(f.w - 1, ((max(ax, max(bx, cx)) - f.left) / f.cell).toInt() + 1)
        val y0 = max(0, ((min(ay, min(by, cy)) - f.top) / f.cell).toInt()); val y1 = min(f.h - 1, ((max(ay, max(by, cy)) - f.top) / f.cell).toInt() + 1)
        for (yy in y0..y1) for (xx in x0..x1) {
            val qX = f.left + xx * f.cell; val qY = f.top + yy * f.cell
            val u = ((qX - ax) * (cy - ay) - (qY - ay) * (cx - ax)) / area
            val t = ((bx - ax) * (qY - ay) - (by - ay) * (qX - ax)) / area
            if (u >= -1e-3f && t >= -1e-3f && u + t <= 1.001f) to[yy * f.w + xx] = true
        }
    }
    // Pieces of the columns that don't lie on the surface (four places each)
    val bads = Ints()
    for (r in 0 until rings - 1) {
        val part = if (rounded && ringPart[r + 1] == 0) 0 else if (rounded && ringPart[r] == 2 || rounded && ringPart[r + 1] == 2) 1 else 2 + r
        for (i in 0 until n) {
            val j = next[i]
            val a = second[r][i]; val b = first[r][i]; val c = first[r + 1][i]; val d = second[r + 1][i]
            var bad = false
            if (part < 2 && field != null) {
                val pa = at.a[a]; val pb = at.a[b]; val pc = at.a[c]; val pd = at.a[d]
                if (pa == pd && pb == pc || pa == pb && pc == pd) continue
                // Seen from above on both sides alike: the back's pieces run the other way round
                val s2 = ((vx.a[pa] - vx.a[pc]) * (vy.a[pb] - vy.a[pd]) - (vy.a[pa] - vy.a[pc]) * (vx.a[pb] - vx.a[pd])) * (if (part == 0) -1f else 1f)
                val deep = max(min(ringD[r], limit[i]), max(min(ringD[r + 1], limit[i]), max(min(ringD[r], limit[j]), min(ringD[r + 1], limit[j]))))
                if (s2 > 1e-3f) bad = true
                else if (!flatTop && deep > max(bevel * 0.3f, field.cell * 6f)) bad = true
                // Near the ridge they run into, columns crowd and cross: the grid lies there evenly
                else if (min(limit[i], limit[j]) < bevel * 0.98f && deep > max(field.cell * 2.5f, min(limit[i], limit[j]) * 0.7f)) bad = true
                else if (deep > field.cell * 2.5f && (limit[i] < bevel * 0.98f || limit[j] < bevel * 0.98f)) {
                    // A piece that spans a fold stays above or below the surface it should lie on
                    val mx = (vx.a[pa] + vx.a[pb] + vx.a[pc] + vx.a[pd]) / 4f; val my = (vy.a[pa] + vy.a[pb] + vy.a[pc] + vy.a[pd]) / 4f
                    val mz = (vz.a[pa] + vz.a[pb] + vz.a[pc] + vz.a[pd]) / 4f
                    field.at(mx, my, f3)
                    surface(mx, my, f3[0].coerceIn(0f, bevel), 1f, part == 1, 0f, 0f)
                    var nx = 0f; var ny = 0f; var nz = 0f
                    for (q in intArrayOf(a, b, c, d)) { nx += normal.a[q * 3]; ny += normal.a[q * 3 + 1]; nz += normal.a[q * 3 + 2] }
                    val l = max(1e-5f, sqrt(nx * nx + ny * ny + nz * nz))
                    if (f3[0] > field.cell && (abs(mz - out[0]) > rise * 0.03f || (nx * out[1] + ny * out[2] + nz * out[3]) / l < 0.985f)) bad = true
                }
                if (part == 0 && !bad) { cover(vx.a[pa], vy.a[pa], vx.a[pb], vy.a[pb], vx.a[pc], vy.a[pc]); cover(vx.a[pa], vy.a[pa], vx.a[pc], vy.a[pc], vx.a[pd], vy.a[pd]) }
            }
            if (bad && field != null) {
                bads.add(at.a[a]); bads.add(at.a[b]); bads.add(at.a[c]); bads.add(at.a[d])
                // The grid replaces it, unless it reaches the outline, where the grid has no room: there it stays, under the rest
                val shallow = min(min(min(ringD[r], limit[i]), min(ringD[r + 1], limit[i])), min(min(ringD[r], limit[j]), min(ringD[r + 1], limit[j])))
                if (shallow > field.cell * 2.5f) continue
            }
            quad.add(a); quad.add(b); quad.add(c); quad.add(d); parts.add(part); spare.add(if (bad) 1 else 0)
        }
    }
    // The flat face: the innermost ring, without the points that met a slope before they got to the top
    fun flatOf(r: Int, reach: (Int) -> Boolean): List<IntArray> = starts.indices.mapNotNull { li ->
        val a = starts[li]; val e = if (li + 1 < starts.size) starts[li + 1] else n
        val l = Ints()
        for (i in a until e) if (reach(i) && (l.size == 0 || l.a[l.size - 1] != spot[r][i])) l.add(spot[r][i])
        if (l.size < 3) null else l.a.copyOf(l.size)
    }
    val face = if (!flatTop) emptyList() else flatOf(0) { !rounded || limit[it] >= bevel * 0.985f }
    val back = if (!flatTop || rings < 2) emptyList() else flatOf(rings - 1) { !rounded || limit[it] >= bevel * 0.985f }
    if (rings > 1) for (i in 0 until n) {
        if (spot[0][i] != spot[1][i]) under.a[spot[0][i]] = spot[1][i]
        if (spot[rings - 1][i] != spot[rings - 2][i]) under.a[spot[rings - 1][i]] = spot[rings - 2][i]
    }
    // The grid where the columns left something open, a step wider on every side
    if (field != null && covered != null) {
        val f = field; val w = f.w; val h = f.h
        for (yy in 0 until h) {
            // Under the flat face there is nothing to fill
            val y0 = f.top + yy * f.cell
            val turns = IntArray(w + 1)
            for (l in face) for (q in l.indices) {
                val a = l[q]; val b = l[(q + 1) % l.size]
                val ya = vy.a[a]; val yb = vy.a[b]
                if ((ya <= y0) == (yb <= y0)) continue
                val cx = vx.a[a] + (vx.a[b] - vx.a[a]) * (y0 - ya) / (yb - ya)
                turns[ceil((cx - f.left) / f.cell).toInt().coerceIn(0, w)] += if (yb > ya) 1 else -1
            }
            var k = 0
            for (xx in 0 until w) { k += turns[xx]; if (k != 0) covered[yy * w + xx] = true }
        }
        val open = BooleanArray(w * h)
        for (yy in 1 until h - 1) for (xx in 1 until w - 1) if (!covered[yy * w + xx] && f.node(xx, yy) > f.cell * 0.2f) for (dy in -1..1) for (dx in -1..1) open[(yy + dy) * w + xx + dx] = true
        // A bad piece may be smaller than the grid's step and lie between its points: the grid goes under it as well
        for (q in 0 until bads.size step 4) {
            val a = bads.a[q]; val b = bads.a[q + 1]; val c = bads.a[q + 2]; val d = bads.a[q + 3]
            val along = max(hypot(vx.a[b] - vx.a[a], vy.a[b] - vy.a[a]), hypot(vx.a[c] - vx.a[d], vy.a[c] - vy.a[d]))
            val across = max(hypot(vx.a[d] - vx.a[a], vy.a[d] - vy.a[a]), hypot(vx.a[c] - vx.a[b], vy.a[c] - vy.a[b]))
            val ku = ceil(along / f.cell * 1.5f).toInt().coerceIn(1, 200); val kt = ceil(across / f.cell * 1.5f).toInt().coerceIn(1, 200)
            for (i in 0..ku) for (j in 0..kt) {
                val u = i / ku.toFloat(); val t = j / kt.toFloat()
                val x = (vx.a[a] * (1f - u) + vx.a[b] * u) * (1f - t) + (vx.a[d] * (1f - u) + vx.a[c] * u) * t
                val y = (vy.a[a] * (1f - u) + vy.a[b] * u) * (1f - t) + (vy.a[d] * (1f - u) + vy.a[c] * u) * t
                val xx = ((x - f.left) / f.cell).toInt().coerceIn(0, w - 2); val yy = ((y - f.top) / f.cell).toInt().coerceIn(0, h - 2)
                open[yy * w + xx] = true; open[yy * w + xx + 1] = true; open[(yy + 1) * w + xx] = true; open[(yy + 1) * w + xx + 1] = true
            }
        }
        val front = IntArray(w * h) { -1 }; val rear = IntArray(w * h) { -1 }
        fun node(xx: Int, yy: Int) {
            val q = yy * w + xx
            if (front[q] >= 0) return
            val x = f.left + xx * f.cell; val y = f.top + yy * f.cell
            f.at(x, y, f3)
            val d = f3[0].coerceIn(0f, bevel)
            surface(x, y, d, 1f, false, 0f, 0f); front[q] = corner(place(x, y, out[0]), x, y)
            if (depth > 0f) { surface(x, y, d, 1f, true, 0f, 0f); rear[q] = corner(place(x, y, out[0]), x, y) }
        }
        fun piece(xx: Int, yy: Int, k: Int) {
            val a = yy * w + xx; val b = a + k; val c = a + k * w + k; val d = a + k * w
            node(xx, yy); node(xx + k, yy); node(xx + k, yy + k); node(xx, yy + k)
            quad.add(front[a]); quad.add(front[b]); quad.add(front[c]); quad.add(front[d]); parts.add(0); spare.add(0)
            if (depth > 0f) { quad.add(rear[b]); quad.add(rear[a]); quad.add(rear[d]); quad.add(rear[c]); parts.add(1); spare.add(0) }
        }
        // Large pieces where they fit, small ones along the outline
        val step = (bevel / 11f / f.cell).toInt().coerceIn(1, 6)
        for (y0 in 1 until h - 1 - step step step) for (x0 in 1 until w - 1 - step step step) {
            var any = false; var all = true
            for (yy in y0..y0 + step) for (xx in x0..x0 + step) { if (open[yy * w + xx]) any = true; if (f.node(xx, yy) <= 0f) all = false }
            if (!any) continue
            if (all) {
                // Over a ridge a large piece would cut its crest into steps: small ones follow it
                val a = f.node(x0, y0); val b = f.node(x0 + step, y0); val c = f.node(x0 + step, y0 + step); val d = f.node(x0, y0 + step)
                val m = step / 2
                val sag = max(abs(f.node(x0 + m, y0 + m) - (a + b + c + d) / 4f), max(max(abs(f.node(x0 + m, y0) - (a + b) / 2f), abs(f.node(x0 + m, y0 + step) - (d + c) / 2f)), max(abs(f.node(x0, y0 + m) - (a + d) / 2f), abs(f.node(x0 + step, y0 + m) - (b + c) / 2f))))
                if (step < 2 || sag < f.cell * (if (step % 2 == 0) 0.35f else 0.85f)) { piece(x0, y0, step); continue }
            }
            for (yy in y0 until y0 + step) for (xx in x0 until x0 + step) {
                val q = yy * w + xx
                if ((open[q] || open[q + 1] || open[q + w] || open[q + w + 1]) && min(min(f.node(xx, yy), f.node(xx + 1, yy)), min(f.node(xx, yy + 1), f.node(xx + 1, yy + 1))) > 0f) piece(xx, yy, 1)
            }
        }
    }
    val own = node.depthColor
    val r0 = bare ?: raster
    var plainColor: Int
    var alpha: Int
    var picture: ImageBitmap? = null
    var uv: FloatArray? = null
    var colors: IntArray? = null
    var soft = false
    if (r0 == null) {
        // Solid fills over each other
        var acc = Color.Transparent
        for (f in fills) acc = f.color.toColor().over(acc)
        plainColor = acc.toArgbLong().toInt()
        alpha = plainColor ushr 24
    } else {
        plainColor = if (sheer.isNotEmpty()) r0.film else r0.mean
        alpha = plainColor ushr 24
        if (app.maket.platform.meshSupported) {
            val (px8, sf) = r0.material(alpha)
            soft = sf
            picture = app.maket.platform.imageFromArgb(r0.w, r0.h, px8)
            uv = FloatArray(at.size * 2) { (tx.a[it] - (if (it % 2 == 0) r0.left else r0.top)) * r0.k }
        }
        if (picture == null) colors = IntArray(at.size) { r0.at(tx.a[it * 2], tx.a[it * 2 + 1]) }
    }
    var flatArea = 0f
    for (l in face) for (q in l.indices) { val a = l[q]; val b = l[(q + 1) % l.size]; flatArea += vx.a[a] * vy.a[b] - vx.a[b] * vy.a[a] }
    if (r0 == null && alpha == 0 && own != 0L) alpha = (own.toInt() ushr 24)
    fun Floats.cut(): FloatArray = a.copyOf(size)
    fun Ints.cut(): IntArray = a.copyOf(size)
    return SolidShape(
        n, px, py, starts, vx.cut(), vy.cut(), vz.cut(), at.cut(), normal.cut(), uv, quad.cut(), parts.cut(), BooleanArray(spare.size) { spare.a[it] == 1 }, face, back, under.cut(), depth, picture, soft, colors, plainColor,
        own.toInt(), alpha, max(0f, flatArea / 2f), rounded, field?.let { max(it.cell, bevel / 11f) } ?: 0f, convex, r0?.let { floatArrayOf(it.k, it.left, it.top) },
    )
}

/** Growing arrays without boxes. */
private class Floats { var a = FloatArray(256); var size = 0; fun add(v: Float) { if (size == a.size) a = a.copyOf(size * 2); a[size++] = v } }
private class Ints { var a = IntArray(256); var size = 0; fun add(v: Int) { if (size == a.size) a = a.copyOf(size * 2); a[size++] = v } }

private fun Color.over(b: Color): Color {
    val a = alpha + b.alpha * (1f - alpha)
    if (a <= 0f) return Color.Transparent
    fun m(x: Float, y: Float) = (x * alpha + y * b.alpha * (1f - alpha)) / a
    return Color(m(red, b.red), m(green, b.green), m(blue, b.blue), a)
}

// ------------------------------------------------------------------------------------------------- turned

/** A solid as it shows now: its rings projected, which sides are seen, and its outline on screen (world units). */
internal class SolidView(val node: Node, val s: SolidShape, val bleed: Float = 0f) {
    /** What was built to paint it, kept while it stands still. */
    val painted = HashMap<String, Any?>()
    val x = FloatArray(s.x.size)
    val y = FloatArray(s.x.size)
    val z = FloatArray(s.x.size)
    /** The viewer sees the layer's face (not its back). */
    val facing: Boolean
    /** Pieces seen. */
    val seen = BooleanArray(s.quads)
    private val up: Float
    /** The flat face that shows: contours of places. */
    val cap: List<IntArray>
    /** The flat face as it shows (area on screen); 0 when it is turned away or rounded off completely. */
    val capArea: Float
    /** The places as the sides are painted: a hair under the flat face. */
    val sideX: FloatArray
    val sideY: FloatArray

    init {
        val m = node.matrix3dValues(0f)
        up = m[10]
        val c = node.center()
        fun at(px: Float, py: Float, zz: Float): Offset {
            val w = max(0.02f, m[3] * px + m[7] * py + m[11] * zz + m[15])
            return Offset((m[0] * px + m[4] * py + m[8] * zz + m[12]) / w, (m[1] * px + m[5] * py + m[9] * zz + m[13]) / w)
        }
        for (i in x.indices) {
            val px = c.x + s.x[i]; val py = c.y + s.y[i]; val zz = s.z[i]
            val w = max(0.02f, m[3] * px + m[7] * py + m[11] * zz + m[15])
            x[i] = (m[0] * px + m[4] * py + m[8] * zz + m[12]) / w
            y[i] = (m[1] * px + m[5] * py + m[9] * zz + m[13]) / w
            z[i] = m[2] * px + m[6] * py + m[10] * zz + m[14]
        }
        // Which way a plane of the layer shows: a small square on it, projected
        fun shows(zz: Float): Float {
            val h = max(1f, max(node.w, node.h) / 2f)
            val a = at(c.x - h, c.y - h, zz); val b = at(c.x + h, c.y - h, zz); val d = at(c.x + h, c.y + h, zz); val e = at(c.x - h, c.y + h, zz)
            return ((d.x - a.x) * (e.y - b.y) - (d.y - a.y) * (e.x - b.x)) / 2f / (4f * h * h)
        }
        val front = shows(0f)
        facing = front >= 0f
        cap = if (facing) s.face else s.back
        val scale = if (facing) front else -shows(-s.depth)
        capArea = if (scale <= 0f || s.flatArea < 0.5f) 0f else scale * s.flatArea
        // The solid is a closed surface: a piece is seen when it turns the same way as a face that is seen
        for (q in 0 until s.quads) {
            val a = place(q, 0); val b = place(q, 1); val d = place(q, 2); val e = place(q, 3)
            seen[q] = (x[a] - x[d]) * (y[b] - y[e]) - (y[a] - y[d]) * (x[b] - x[e]) > 1e-4f
        }
        // A hair of the sides goes under the face, so no light leaks between them
        if (bleed > 0f && capArea > 0f) {
            sideX = x.copyOf(); sideY = y.copyOf()
            for (l in cap) for (i in l) {
                val o = s.under[i]
                if (o < 0) continue
                val dx = x[i] - x[o]; val dy = y[i] - y[o]
                val q = hypot(dx, dy)
                val k = if (q > 0.01f) bleed / q else 0f
                sideX[i] = x[i] + dx * k; sideY[i] = y[i] + dy * k
            }
        } else { sideX = x; sideY = y }
    }

    /** The place of corner [k] of piece [q]. */
    fun place(q: Int, k: Int) = s.at[s.quad[q * 4 + k]]

    /** The rounded sides that are seen, as one area. */
    val sides: Path by lazy { border(false) }

    /** The whole object's outline on screen. */
    val silhouette: Path by lazy { border(true) }

    /** The same as one line, without what lies inside it. */
    val rimLine: Path by lazy {
        if (s.grain == 0f) silhouette
        else runCatching { Path().also { it.op(silhouette, Path(), androidx.compose.ui.graphics.PathOperation.Union) } }.getOrNull()?.takeIf { !it.isEmpty } ?: silhouette
    }

    /**
     * The border of everything that is seen. Edges two seen pieces share are left out: drawn or clipped smoothly, each
     * of them would leave a hairline through which the background shows.
     */
    private fun border(withCap: Boolean): Path {
        val bx = if (withCap) x else sideX; val by = if (withCap) y else sideY
        // Directed edges by the place they leave from; an edge and the same one backwards cancel out
        var from = IntArray(256); var to = IntArray(256); var after = IntArray(256); var count = 0
        val head = IntArray(x.size) { -1 }
        val gone = -2
        fun edge(a: Int, b: Int) {
            if (a == b) return
            var k = head[b]
            while (k >= 0) { if (to[k] == a) { to[k] = gone; return }; k = after[k] }
            if (count == from.size) { from = from.copyOf(count * 2); to = to.copyOf(count * 2); after = after.copyOf(count * 2) }
            from[count] = a; to[count] = b; after[count] = head[a]; head[a] = count++
        }
        for (q in 0 until s.quads) if (seen[q]) {
            val a = place(q, 0); val b = place(q, 1); val c = place(q, 2); val d = place(q, 3)
            edge(a, b); edge(b, c); edge(c, d); edge(d, a)
        }
        if (withCap && capArea > 0f) for (l in cap) for (i in l.indices) { val a = l[i]; val b = l[(i + 1) % l.size]; if (facing) edge(a, b) else edge(b, a) }
        val p = Path()
        val run = ArrayList<Int>()
        val tiny = 24f * s.grain * s.grain
        for (e in 0 until count) {
            if (to[e] < 0) continue
            var k = e
            run.clear(); run += from[e]
            var area = 0f
            while (k >= 0) {
                val v = to[k]; val u = from[k]
                to[k] = gone
                area += bx[u] * by[v] - bx[v] * by[u]
                run += v
                k = head[v]
                while (k >= 0 && to[k] < 0) k = after[k]
            }
            // A pinhole where the pieces of two slopes don't quite meet isn't a hole
            if (area < 0f && -area < tiny) continue
            run.forEachIndexed { i, v -> if (i == 0) p.moveTo(bx[v], by[v]) else p.lineTo(bx[v], by[v]) }
            p.close()
        }
        return p
    }

    /**
     * The pieces that are [front] (or turned away) in painting order: slabs of the side from the farthest, and inside a slab
     * farther pieces first. A rounded face is a landscape seen from above: whatever its heights, what lies farther away
     * on the ground goes first, so a near hill covers the valley behind it. [dome]: only the face's rounding, only the rest, or all.
     */
    fun order(front: Boolean, faceLast: Boolean, dome: Boolean? = null): IntArray {
        val slabs = 4096
        val keys = LongArray(s.quads); var k = 0
        for (q in 0 until s.quads) {
            val part = s.part[q]
            // (of a rounded face everything is painted, first of all what is turned away: nearer pieces cover it, and nothing shows through)
            if (seen[q] != front && !(front && part == (if (facing) 0 else 1)) || dome != null && dome != (part == 0)) continue
            val low = s.spare[q] || seen[q] != front
            // What is turned away goes under all the rest, the straight sides too: edge-on it would show through as a slit
            val rank = if (seen[q] != front) 0 else 1 + when (part) { 0 -> slabs; 1 -> 0; else -> slabs + 1 - part }.let { if (faceLast) it else slabs - it } * 2 + (if (low) 0 else 1)
            var near = 0f
            if (!s.convex) for (c in 0..3) { val i = place(q, c); near += if (part < 2) z[i] - up * s.z[i] else z[i] }
            keys[k++] = (rank.toLong() shl 48) or (((near * 32f).toLong().coerceIn(-8_000_000L, 8_000_000L) + 8_388_608L) shl 24) or q.toLong()
        }
        keys.sort(0, k)
        return IntArray(k) { (keys[it] and 0xFFFFFF).toInt() }
    }

    val bounds: Rect by lazy {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (i in x.indices) { l = min(l, x[i]); r = max(r, x[i]); t = min(t, y[i]); b = max(b, y[i]) }
        Rect(l, t, r, b)
    }

    /** The face's rim on the flat layer (world units): what of the layer shows on the face when its edges are rounded. */
    val rim: Path? by lazy {
        if (!s.rounded) null else Path().apply {
            val c = node.center()
            for (l in cap) {
                l.forEachIndexed { k, i -> if (k == 0) moveTo(c.x + s.x[i], c.y + s.y[i]) else lineTo(c.x + s.x[i], c.y + s.y[i]) }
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
    /** Where the light is on screen, a unit vector. */
    val towardX: Float; val towardY: Float
    private val hx: Float; private val hy: Float; private val hz: Float
    private val shade = node.depthShade.coerceIn(0f, 1f)
    val gloss = node.gloss.coerceIn(0f, 1f)
    private val faceK: Float
    /** The highlight the flat face itself catches. */
    val faceShine: Float
    /** How much darker or lighter than its own colours the face looks: 1 until it stands nearly edge-on. */
    val faceLevel: Float

    init {
        val a = node.lightDir * PI.toFloat() / 180f
        val x = sin(a) * 0.8f; val y = -cos(a) * 0.8f; val z = 0.95f
        val l = sqrt(x * x + y * y + z * z)
        lx = x / l; ly = y / l; lz = z / l
        towardX = sin(a); towardY = -cos(a)
        val h = sqrt(lx * lx + ly * ly + (lz + 1f) * (lz + 1f))
        hx = lx / h; hy = ly / h; hz = (lz + 1f) / h
        val f = if (facing) 1f else -1f
        // Everything is lit against the face that is seen. As the solid turns past its edge the back takes the face's
        // place, in quite another light: near the edge both count alike, so nothing jumps
        val own = k(dot(0f, 0f, f))
        val c = min(1f, abs(cx * cy) / 0.4f)
        faceK = own + ((own + k(dot(0f, 0f, -f))) / 2f - own) * (1f - c * c * (3f - 2f * c))
        faceLevel = own / faceK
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
/** Four-cornered pieces ready to be painted, in plain arrays: a cut-out photo has tens of thousands of corners. */
private class Mesh {
    val pos = Floats(); val tex = Floats(); val col = Ints(); val over = Ints()
    /** Which pieces aren't turned away from the viewer. */
    private val top = Ints()
    private var pieces = 0
    var shines = false
    val corners get() = col.size
    val empty get() = pieces == 0
    fun quad(front: Boolean) { if (front) top.add(pieces); pieces++ }

    /** What one draw call takes (65 535 corners at most). */
    private class Part(val pos: FloatArray, val tex: FloatArray?, val from: Int, val idx: ShortArray)
    private var all: List<Part>? = null
    private var near: List<Part>? = null

    private fun parts(which: Int, piece: (Int) -> Int): List<Part> {
        val most = 16000
        val out = ArrayList<Part>()
        var i = 0
        while (i < which) {
            // The pieces of one part lie in the same stretch of corners
            val base = piece(i) / most * most
            var e = i
            while (e < which && piece(e) < base + most) e++
            val idx = ShortArray((e - i) * 6)
            var k = 0
            for (q in i until e) {
                val c = (piece(q) - base) * 4
                idx[k++] = c.toShort(); idx[k++] = (c + 1).toShort(); idx[k++] = (c + 2).toShort()
                idx[k++] = c.toShort(); idx[k++] = (c + 2).toShort(); idx[k++] = (c + 3).toShort()
            }
            val to = min(corners, (base + most) * 4)
            out += Part(pos.a.copyOfRange(base * 8, to * 2), if (tex.size == 0) null else tex.a.copyOfRange(base * 8, to * 2), base * 4, idx)
            i = e
        }
        return out
    }

    fun paint(canvas: androidx.compose.ui.graphics.Canvas, colors: Ints, picture: app.maket.platform.MeshPicture?, topOnly: Boolean = false, veil: Boolean = false) {
        val list = if (topOnly) near ?: parts(top.size) { top.a[it] }.also { near = it } else all ?: parts(pieces) { it }.also { all = it }
        for (p in list) app.maket.platform.drawMesh(canvas, p.pos, if (veil) null else p.tex, colors.a.copyOfRange(p.from, p.from + p.pos.size / 2), p.idx, if (veil) null else picture, veil)
    }
}

private fun Color.argb(): Int = toArgbLong().toInt()

/** See-through pieces that lie over each other show only the nearest one. */
private fun DrawScope.paintVeil(area: Rect, m: Mesh, col: Ints) = drawIntoCanvas {
    it.saveLayer(area, Paint())
    m.paint(it, col, null, veil = true)
    it.restore()
}

/**
 * Where a point of a photo's or a video's layer (world units) looks in its picture, as [drawImageNode] lays it; null when
 * the picture repeats.
 */
private fun Node.photoPlace(bw: Float, bh: Float): ((Float, Float, FloatArray) -> Unit)? {
    if (imageScale == app.maket.model.ImageScale.TILE || type != NodeType.IMAGE) return null
    val c = center()
    val side = imageTurn % 2 != 0
    val iw = if (side) bh else bw; val ih = if (side) bw else bh
    val dst = when {
        imageScale == app.maket.model.ImageScale.STRETCH -> Rect(x, y, x + w, y + h)
        imageScale == app.maket.model.ImageScale.CROP && imgW > 0f && imgH > 0f -> Rect(x + imgX, y + imgY, x + imgX + imgW, y + imgY + imgH)
        else -> {
            val k = if (imageScale == app.maket.model.ImageScale.FIT) min(w / iw, h / ih) else max(w / iw, h / ih)
            Rect(c.x - iw * k / 2f, c.y - ih * k / 2f, c.x + iw * k / 2f, c.y + ih * k / 2f)
        }
    }
    val turn = ((imageTurn % 4) + 4) % 4
    val m = dst.center
    val pw = (if (side) dst.height else dst.width).coerceAtLeast(0.01f); val ph = (if (side) dst.width else dst.height).coerceAtLeast(0.01f)
    return { px, py, to ->
        var p = if (rotation == 0f) Offset(px, py) else rotatePoint(Offset(px, py), c, -rotation)
        if (flipX) p = Offset(2f * c.x - p.x, p.y)
        if (flipY) p = Offset(p.x, 2f * c.y - p.y)
        val dx = p.x - m.x; val dy = p.y - m.y
        val qx = when (turn) { 1 -> dy; 2 -> -dx; 3 -> -dy; else -> dx }
        val qy = when (turn) { 1 -> -dx; 2 -> -dy; 3 -> dx; else -> dy }
        to[0] = ((qx + pw / 2f) / pw * bw).coerceIn(0.5f, bw - 0.5f); to[1] = ((qy + ph / 2f) / ph * bh).coerceIn(0.5f, bh - 0.5f)
    }
}

/** The sides and the rounded edges, smoothly lit, with a clean anti-aliased outline; the face's rounding wears the layer's picture. */
private fun DrawScope.drawSides(v: SolidView, light: Light, film: ImageBitmap? = null, own: Boolean = false, face: (DrawScope.() -> Unit)? = null) {
    val s = v.s
    if (s.alpha < 3 || (s.quads == 0 || v.sides.isEmpty) && face == null) return
    val opaque = s.alpha >= 250
    val sideArgb = if (s.sideColor != 0) s.sideColor else s.plain
    // The face's rounding and the rest are separate meshes (one may have a picture, the other a colour)
    // A video that plays: the same skin, looking into the frame on show instead of the still picture
    val live = film?.takeIf { s.picture != null && s.frame != null }?.let { f -> v.node.photoPlace(f.width.toFloat(), f.height.toFloat()) }
    val spot = FloatArray(2)
    val mid = v.node.center()
    fun build(front: Boolean, dome: Boolean, away: Boolean? = null): Mesh = v.painted.getOrPut("$front$dome$away${if (live != null) film.width else 0}") {
        val m = Mesh()
        val pictured = s.picture != null && (dome || s.sideColor == 0)
        for (q in v.order(front, v.facing, dome)) {
            if (away != null && away != (v.seen[q] != front)) continue
            for (k in 0..3) {
                val c = s.quad[q * 4 + k]
                val at = s.at[c]
                m.pos.add(v.sideX[at]); m.pos.add(v.sideY[at])
                val nx = s.normal[c * 3]; val ny = s.normal[c * 3 + 1]; val nz = s.normal[c * 3 + 2]
                if (pictured) {
                    val tu = s.uv!![c * 2]; val tv = s.uv[c * 2 + 1]
                    if (live == null) { m.tex.add(tu); m.tex.add(tv) } else {
                        val f = s.frame!!
                        live(mid.x + tu / f[0] + f[1], mid.y + tv / f[0] + f[2], spot)
                        m.tex.add(spot[0]); m.tex.add(spot[1])
                    }
                    val l = light.level(nx, ny, nz)
                    val g = min(1f, l)
                    m.col.add(Color(g, g, g, 1f).argb())
                    val w = light.white(l, nx, ny, nz)
                    if (w > 0.004f) m.shines = true
                    m.over.add(((w * 255f + 0.5f).toInt().coerceIn(0, 255) shl 24) or 0xFFFFFF)
                } else m.col.add(light.lit(if (dome || s.sideColor == 0) s.colors?.get(c) ?: s.plain else sideArgb, nx, ny, nz).argb())
            }
            m.quad(v.seen[q] == front)
        }
        m
    } as Mesh
    val frame = if (live != null) app.maket.platform.MeshPicture(film) else null
    val picture = frame ?: s.skin
    fun DrawScope.paint(m: Mesh, topOnly: Boolean = false) {
        if (m.empty) return
        if (!app.maket.platform.meshSupported) {
            val p = Path()
            fun x(i: Int) = m.pos.a[i * 2]
            fun y(i: Int) = m.pos.a[i * 2 + 1]
            for (q in 0 until m.corners / 4) {
                p.reset()
                val b = q * 4
                p.moveTo(x(b), y(b)); for (k in 1..3) p.lineTo(x(b + k), y(b + k)); p.close()
                val c0 = Color(m.col.a[b]); val c2 = Color(m.col.a[b + 2])
                val c = Color((c0.red + c2.red) / 2f, (c0.green + c2.green) / 2f, (c0.blue + c2.blue) / 2f)
                drawPath(p, c)
                drawPath(p, c, style = androidx.compose.ui.graphics.drawscope.Stroke(0.6f))
            }
            return
        }
        drawIntoCanvas { m.paint(it, m.col, if (m.tex.size == 0) null else picture, topOnly) }
        if (m.tex.size > 0 && m.shines) paintVeil(v.bounds.inflate(1f), m, m.over)
    }
    val order = if (v.facing) booleanArrayOf(false, true) else booleanArrayOf(true, false)
    // The far half of the face's rounding goes under the sides, not over them: edge-on it would show through as a slit
    val near = if (v.facing) listOf(build(true, true, away = true), build(true, false), build(true, true, away = false)) else order.map { build(true, it) }
    // A see-through material shows its far walls too
    val far = if (own || opaque && !s.soft) emptyList() else order.reversed().map { build(false, it) }
    val under: Color? = if (s.soft) null else near.lastOrNull { !it.empty }?.let { m ->
        var r = 0f; var g = 0f; var b = 0f
        for (i in 0 until m.corners) { val c = m.col.a[i]; r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF }
        val k = m.corners * 255f
        if (m.tex.size == 0) Color(r / k, g / k, b / k) else Color(r / k * ((s.plain shr 16) and 0xFF) / 255f, g / k * ((s.plain shr 8) and 0xFF) / 255f, b / k * (s.plain and 0xFF) / 255f)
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
        if (app.maket.platform.meshSupported) clipPath(v.sides) {
            near.forEachIndexed { i, it ->
                // Where columns and grid meet, a pixel now and then belongs to neither: the same skin half a pixel
                // aside lies under it, so what shows there is its neighbour
                val twice = v.bleed > 0f && (v.s.grain > 0f || v.s.rounded && opaque)
                // (and along the outline, where the mesh ends a hair before its soft edge does)
                if (twice && v.s.grain == 0f) translate(-v.bleed * 0.6f, -v.bleed * 0.6f) { paint(it) }
                if (twice) {
                    translate(v.bleed * 0.8f, v.bleed * 0.8f) { paint(it) }
                    // (the skin that lies over everything else, the other way too: a gap may run along the first shift)
                    if (i == near.lastIndex) translate(-v.bleed * 0.8f, v.bleed * 0.8f) { paint(it, topOnly = true) }
                }
                // (what is turned away has been laid under already; painted again it would show in the same gaps)
                paint(it, topOnly = twice)
            }
        } else near.forEach { paint(it) }
        face?.invoke(this)
    }
    frame?.close()
}

/** Light in a glass body: its near surface, and faintly the far one through it. */
private fun DrawScope.drawGlassLight(v: SolidView, light: Light, amount: Float) {
    val s = v.s
    if (amount <= 0.01f || !app.maket.platform.meshSupported) return
    if (s.quads > 0) for (front in booleanArrayOf(false, true)) {
        val m = v.painted.getOrPut("glass$front$amount") { Mesh().also { m ->
            for (q in v.order(front, v.facing == front)) {
                for (k in 0..3) {
                    val c = s.quad[q * 4 + k]
                    m.pos.add(v.x[s.at[c]]); m.pos.add(v.y[s.at[c]])
                    m.col.add(light.glass(s.normal[c * 3], s.normal[c * 3 + 1], s.normal[c * 3 + 2], if (front) amount else amount * 0.4f).argb())
                }
                m.quad(true)
            }
        } } as Mesh
        if (!m.empty) clipPath(v.silhouette) { paintVeil(v.bounds.inflate(1f), m, m.col) }
    }
    // A thin bright line where the body ends, as on the edge of real glass
    val b = v.bounds
    val o = b.center
    val d = Offset(light.towardX, light.towardY) * (hypot(b.width, b.height) / 2f)
    clipPath(v.silhouette) {
        drawPath(v.rimLine, androidx.compose.ui.graphics.Brush.linearGradient(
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
            for (l in cap) for (i in l.indices) {
                val g = l[i]; val j = l[(i + 1) % l.size]
                val y0 = y[g]; val y1 = y[j]
                if ((y0 <= at) == (y1 <= at)) continue
                val cx = x[g] + (x[j] - x[g]) * (at - y0) / (y1 - y0)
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
    for (q in order(true, facing)) {
        for (k in 0..3) {
            val c = s.quad[q * 4 + k]
            qx[k] = (x[s.at[c]] - b.left) / p + pad; qy[k] = (y[s.at[c]] - b.top) / p + pad
            light.screen(s.normal[c * 3], s.normal[c * 3 + 1], s.normal[c * 3 + 2]) { a, d, _ -> nx[k] = a; ny[k] = d }
        }
        triangle(0, 1, 2); triangle(0, 2, 3)
    }
    // Softened, so the facets of the mesh never show in what is seen through. Only the body itself counts: what is beside
    // it would weaken the bend at the very edge, where glass bends the most
    val out = IntArray(w * h)
    // A pixel no piece covered (or a sliver did) stands out from all around it: it takes the middle of its neighbours
    val mx = vx.copyOf(); val my = vy.copyOf(); val eight = FloatArray(8)
    fun middle(a: FloatArray, i: Int): Float {
        var k = 0
        for (dy in -1..1) for (dx in -1..1) if (dx != 0 || dy != 0) eight[k++] = a[i + dy * w + dx]
        eight.sort()
        return (eight[3] + eight[4]) / 2f
    }
    for (yy in 1 until h - 1) for (xx in 1 until w - 1) {
        val i = yy * w + xx
        if (body[i] <= 0f || body[i - 1] <= 0f || body[i + 1] <= 0f || body[i - w] <= 0f || body[i + w] <= 0f) continue
        val ax = (mx[i - 1] + mx[i + 1] + mx[i - w] + mx[i + w]) / 4f - mx[i]; val ay = (my[i - 1] + my[i + 1] + my[i - w] + my[i + w]) / 4f - my[i]
        if (ax * ax + ay * ay > 0.01f) { vx[i] = middle(mx, i); vy[i] = middle(my, i) }
    }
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

/** The face of a turned layer as a pane of glass: its outline on screen and the maps between the screen and the layer. */
private fun Node.glassPlane(view: SolidView): GlassPlane? {
    val shape = Path()
    for (l in view.cap) { l.forEachIndexed { k, i -> if (k == 0) shape.moveTo(view.x[i], view.y[i]) else shape.lineTo(view.x[i], view.y[i]) }; shape.close() }
    if (shape.isEmpty) return null
    var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
    for (c in view.cap) for (i in c) { l = min(l, view.x[i]); r = max(r, view.x[i]); t = min(t, view.y[i]); b = max(b, view.y[i]) }
    val m = matrix3dValues(if (view.facing) 0f else -depth)
    // Layer (from its centre, before its own flat turn) → screen
    val c = center()
    val a = rotation * PI.toFloat() / 180f
    val cs = cos(a); val sn = sin(a)
    fun row(k: Int): FloatArray { val x = m[k]; val y = m[4 + k]; return floatArrayOf(x * cs + y * sn, -x * sn + y * cs, x * c.x + y * c.y + m[12 + k]) }
    val f = row(0) + row(1) + row(3)
    val inv = FloatArray(9)
    val det = f[0] * (f[4] * f[8] - f[5] * f[7]) - f[1] * (f[3] * f[8] - f[5] * f[6]) + f[2] * (f[3] * f[7] - f[4] * f[6])
    if (abs(det) < 1e-9f) return null
    inv[0] = f[4] * f[8] - f[5] * f[7]; inv[1] = f[2] * f[7] - f[1] * f[8]; inv[2] = f[1] * f[5] - f[2] * f[4]
    inv[3] = f[5] * f[6] - f[3] * f[8]; inv[4] = f[0] * f[8] - f[2] * f[6]; inv[5] = f[2] * f[3] - f[0] * f[5]
    inv[6] = f[3] * f[7] - f[4] * f[6]; inv[7] = f[1] * f[6] - f[0] * f[7]; inv[8] = f[0] * f[4] - f[1] * f[3]
    // (scaled so that its numbers stay in a range every graphics chip handles)
    for (i in 0..8) inv[i] /= det
    return GlassPlane(shape, Rect(l, t, r, b), inv + f)
}

/** The outline a 3D layer has on screen, null when nothing of it can be seen. */
internal fun solidOutline(given: Node, tree: Map<String?, List<Node>>, env: RenderEnv): Path? = env.imageCache.solids.fitted(given, tree).let { node ->
    env.imageCache.solids.get(node, node.flatFace(), tree, env)?.let { env.imageCache.solids.view(node, it, if (it.alpha >= 250) (0.8f / env.pixelScale).coerceIn(0.05f, 3f) else 0f).silhouette }
}

/** A copy of [node] whose outline is [shape] (already on screen): lets glass and background blur work on a turned layer. */
private fun Node.screenProxy(shape: Path, b: Rect): Node = copy(
    type = NodeType.PATH, x = b.left, y = b.top, w = b.width, h = b.height, rotation = 0f, tiltX = 0f, tiltY = 0f, depth = 0f, bevel = 0f, pose = null,
    cornerRadius = 0f, cornerRadii = emptyList(), flipX = false, flipY = false, closed = true, points = emptyList(), segs = emptyList(), text = "",
).also { it.cachedOutline = shape; it.cachedPaint = b.inflate(2f) }

/**
 * Draws a turned / thick layer: what it frosts behind it, its shadow, the sides, then the face. Effects of the whole
 * object (blur, tint, light, filters), its opacity and blend mode wrap all of that together.
 */
internal fun DrawScope.drawNode3d(given: Node, tree: Map<String?, List<Node>>, env: RenderEnv, parentAlpha: Float) {
    val node = env.imageCache.solids.fitted(given, tree)
    val alpha = (parentAlpha * node.shown).coerceIn(0f, 1f)
    if (alpha <= 0.001f || node.id == env.hiddenTextId) return
    val lift = env.imageCache.solids.lift(node, tree)
    val fx = node.allEffects().filter { it.visible } + lift?.effects.orEmpty()
    val shape = env.imageCache.solids.get(node, node.flatFace(), tree, env)
    val flat = node.flatFace()
    val body = if (shape != null) env.imageCache.solids.body(node.id) else null
    // (a fading veil of the whole component lies behind its parts)
    val veiled = body != null && node.depth > 0f && flat.type != NodeType.GROUP && body.zones.none { it.id == flat.id } && flat.fills.any { it.visible }
    // A see-through component is one film: face and sides together, or their seams and its own back would show through
    val filmed = body != null && node.depth > 0f && body.alpha in 3..249 && (if (body.sheer) shape!!.rounded else body.parts.none { it.looksBehind() }) && body.parts.none { it.fills.none { f -> f.visible } && it.strokes.isNotEmpty() }
    val view = shape?.let { env.imageCache.solids.view(node, it, if (it.alpha >= 250 || filmed) (0.8f / env.pixelScale).coerceIn(0.05f, 3f) else 0f) }
    val area = node.solidBounds(subtreeBounds(flat, tree))
    val seesBehind = fx.any { it.type == EffectType.BACKGROUND_BLUR || it.type == EffectType.GLASS }
    if (view != null && seesBehind && view.bounds.width > 0.5f && view.bounds.height > 0.5f) {
        val proxy = node.screenProxy(view.silhouette, view.bounds)
        drawBackgroundBlur(proxy, view.silhouette, fx, tree, env)
    }
    val glass = fx.firstOrNull { it.type == EffectType.GLASS }
    if (view != null && glass != null && !env.inBackdrop && view.bounds.width > 0.5f && view.bounds.height > 0.5f) {
        // The body itself is the lens: its bend is as strong as it is thick and rounded
        var turned = if (node.flipX) 1 else 0
        for (v in floatArrayOf(node.tiltX, node.tiltY, node.camera, node.rotation, node.lightDir, node.depth)) turned = turned * 31 + v.hashCode()
        val mask = env.imageCache.solids.glass(node.id, view.s, turned, view.bounds) { view.glassMask(Light(node, view.facing)) }
        val reach = min(min(node.w, node.h) * 0.45f, max(8f, max(node.bevel * 1.1f, node.depth * 0.55f)))
        // A face with sharp edges is a pane: the very lens a flat layer has, lying on the face
        val pane = if (!view.s.rounded && view.capArea > 0.3f) node.glassPlane(view) else null
        if (node.depth > 0f && mask != null) {
            if (pane == null) drawSolidGlass(node, view.silhouette, view.bounds, mask, reach, glass, tree, env)
            else clipPath(pane.shape, androidx.compose.ui.graphics.ClipOp.Difference) { drawSolidGlass(node, view.silhouette, view.bounds, mask, reach, glass, tree, env) }
        }
        // (a pane inside the component paints its own glass, on the face)
        if (pane != null && lift != null) Unit
        else if (pane != null) drawGlass(flat, if (flat.type == NodeType.TEXT) null else flat.outlineCached(), fx, tree, env, 1f, pane)
        else if (node.depth <= 0f && mask != null) drawSolidGlass(node, view.silhouette, view.bounds, mask, reach, glass, tree, env)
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
        // Flattened: what comes out lies on the plane it is drawn on. Kept, its depth would go through the
        // perspective of a turned frame around it once more, and the face would part from its sides
        val m = node.matrix3dValues(if (view == null || view.facing) 0f else -view.s.depth).also { it[2] = 0f; it[6] = 0f; it[10] = 1f; it[14] = 0f }
        // The face's own paint, cut to its flat part
        fun DrawScope.zones(whole: Path) {
            clipPath(whole) { body!!.zones.forEachIndexed { i, z ->
                if ((body.paint[i] ushr 24) < 3) return@forEachIndexed
                val line = z.isLineBody()
                // (only outlined: clear inside)
                if (!line && z.fills.none { it.visible } && !body.sheer) return@forEachIndexed
                val p = z.outlineCached(); val color = Color(body.paint[i] or (0xFF shl 24))
                rotate(z.rotation, z.center()) {
                    if (line) { val s = z.strokes.first { it.visible }; drawPath(p, color, style = androidx.compose.ui.graphics.drawscope.Stroke(s.width, cap = if (s.effectiveCap(true) == 1) androidx.compose.ui.graphics.StrokeCap.Round else androidx.compose.ui.graphics.StrokeCap.Butt, join = androidx.compose.ui.graphics.StrokeJoin.Round)) }
                    else drawPath(p, color)
                }
            } }
            // Where one lies on another both edges are soft, and the lower one would show as a thread between the face and the side
            if (body!!.zones.size > 1) body.zones.forEachIndexed { i, z -> if (i > 0 && z.rotation == 0f && !z.isLineBody() && z.fills.any { it.visible }) clipPath(z.outlineCached()) { drawPath(whole, Color(body.paint[i] or (0xFF shl 24)), style = androidx.compose.ui.graphics.drawscope.Stroke(1.4f / env.pixelScale)) } }
        }
        val film: (DrawScope.() -> Unit)? = if (!filmed || view!!.capArea <= 0.3f) null else ({
            drawIntoCanvas { c -> c.save(); c.concat(Matrix(m)); zones(view.rim ?: view.flatOutline); c.restore() }
        })
        if (view != null && shape.alpha >= 250 && node.depth > 0f && fx.any { it.type == EffectType.DROP_SHADOW }) drawPath(view.silhouette, if (shape.colors != null || shape.picture != null) Color.Black.copy(alpha = 0.15f) else androidx.compose.ui.graphics.lerp(Color(shape.plain).copy(alpha = 1f), Color.Black, 0.25f))
        if (veiled) drawIntoCanvas { c -> c.save(); c.concat(Matrix(m)); drawNode(flat.copy(id = flat.id + "#veil"), emptyMap(), env.forFace(tree, floatArrayOf(m[0], m[4], m[12], m[1], m[5], m[13], m[3], m[7], m[15])), scaled = true); c.restore() }
        if (view != null) drawSides(view, light, if (node.video != null) env.videos?.picture(node.id) else null, body != null, film)
        // Edge-on: there is no face to see
        if (view == null || view.capArea > 0.3f || body != null && view.s.rounded && view.bounds.width > 1f && view.bounds.height > 1f) drawIntoCanvas { c ->
            c.save()
            c.concat(Matrix(m))
            val inner = env.forFace(tree, floatArrayOf(m[0], m[4], m[12], m[1], m[5], m[13], m[3], m[7], m[15]))
            val rim = view?.rim
            val from = lift?.tree ?: tree
            val top = if (veiled) flat.copy(fills = emptyList()) else flat
            // The layers without what the body itself already is
            val bared: Pair<Node, Map<String?, List<Node>>>? = if (body == null || !(filmed || rim != null)) null else {
                val ids = body.zones.mapTo(HashSet()) { it.id }
                val was = HashMap<String, Node>()
                fun Node.bared() = if (id in body.hidden) copy(visible = false) else if (id !in ids) this else copy(fills = fills.filter { it.isTouch() }, strokes = if (rim != null) emptyList() else strokes, effects = effects.filter { filmed && it.type != EffectType.DROP_SHADOW }, shadow = null).also { was[id] = this }
                val near = HashMap<String?, List<Node>>()
                for (p in descendants(node.id, from).mapTo(HashSet<String?>()) { it.parentId } + node.id) from[p]?.let { l -> near[p] = if (l.any { it.id in ids || it.id in body.hidden }) l.map { it.bared() } else l }
                (top.bared() to near).also { inner.painted = was }
            }
            val face: DrawScope.() -> Unit = face@{
                if (bared == null) drawNode(top, from, inner, scaled = true) else if (!filmed && rim != null) zones(rim)
                val shine = light.faceShine
                // Nearly edge-on the face goes along with the light on the sides
                val lv = light.faceLevel
                if (view != null && view.s.quads > 0 && abs(lv - 1f) > 0.004f)
                    drawPath(rim ?: view.flatOutline, if (lv < 1f) Color.Black.copy(alpha = 1f - lv) else Color.White.copy(alpha = min(0.6f, (lv - 1f) * 0.75f)))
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
            if (rim == null) face() else if (bared == null) clipPath(rim) { face() } else if (view.capArea > 0.3f) face()
            // Words, icons, knobs: whole, over the rounding too
            if (bared != null) drawNode(bared.first, bared.second, inner, scaled = true)
            c.restore()
        }
        if (view != null && glass != null && node.depth > 0f) drawGlassLight(view, light, (glass.light / 100f).coerceIn(0f, 1f) * (glass.highlight / 100f).coerceIn(0f, 2f).coerceAtMost(1.4f))
    }
    val blur = fx.firstOrNull { it.type == EffectType.LAYER_BLUR && it.blur > 0.3f }
    val blurred: DrawScope.() -> Unit = if (blur == null) solid else ({
        if (blur.progressive) drawProgressiveLayerBlur(area, blur, env.pixelScale, { f -> when (blur.progDir) { 1 -> Offset(area.left, area.top + area.height * f); 2 -> Offset(area.right - area.width * f, area.top); 3 -> Offset(area.left + area.width * f, area.top); else -> Offset(area.left, area.bottom - area.height * f) } }, solid)
        else if (!drawBlurredLayer(area, blur.blur, env.pixelScale, content = solid)) solid()
    })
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
