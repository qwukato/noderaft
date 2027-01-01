// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import app.maket.platform.renderAccelerated
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import app.maket.model.Document
import app.maket.model.seesBackdrop
import app.maket.model.descendantIds
import app.maket.model.FontKind
import app.maket.model.Node
import app.maket.model.allEffects
import app.maket.model.NodeType
import app.maket.model.TextAlignment
import app.maket.model.center
import app.maket.model.unionBounds
import app.maket.model.bounds
import app.maket.model.has3d
import app.maket.platform.encodePng
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class ExportFormat(val ext: String, val mime: String, val label: String) {
    PNG("png", "image/png", "PNG"),
    JPG("jpg", "image/jpeg", "JPG"),
    SVG("svg", "image/svg+xml", "SVG"),
    PDF("pdf", "application/pdf", "PDF"),
}

/** How far this layer itself paints past its box: drop shadows, layer blur and strokes that reach outside. */
private fun Node.effectMargin(): Float {
    var m = 0f
    for (e in allEffects()) {
        if (!e.visible) continue
        when (e.type) {
            app.maket.model.EffectType.DROP_SHADOW -> m = max(m, e.blur * 1.5f + max(e.spread, 0f) + max(abs(e.x), abs(e.y)))
            app.maket.model.EffectType.LAYER_BLUR -> m = max(m, e.blur * 1.5f)
            else -> {}
        }
    }
    for (st in strokes) if (st.visible) m = max(m, when (st.align) { 1 -> 0f; 2 -> st.width; else -> st.width / 2f })
    // 3D: a turned layer and its thickness reach past its flat box
    if (has3d()) {
        val flat = bounds(); val b = solidBounds(flat)
        m += maxOf(0f, maxOf(flat.left - b.left, b.right - flat.right), maxOf(flat.top - b.top, b.bottom - flat.bottom)) + 1f
    }
    return m
}

/**
 * The exported area: the targets' boxes, grown only by what really spills out of them — their own shadows and
 * outer strokes, and their children's when they don't clip. No more empty (black-looking) border around a frame
 * because some other layer on the page has a shadow.
 */
fun exportBounds(targets: List<Node>, all: List<Node>): Rect? {
    val b = unionBounds(targets) ?: return null
    val tree = all.groupBy { it.parentId }
    var out = b
    fun spill(n: Node) {
        val m = n.effectMargin()
        if (m > 0f) { val nb = n.bounds().inflate(m); out = Rect(min(out.left, nb.left), min(out.top, nb.top), max(out.right, nb.right), max(out.bottom, nb.bottom)) }
        val clips = n.type == NodeType.FRAME && n.clip
        if (!clips) tree[n.id].orEmpty().filter { it.visible }.forEach(::spill)
    }
    targets.forEach(::spill)
    // Whole pixels, so the edge never lands on a half-covered (dark-fringed) pixel
    return Rect(kotlin.math.floor(out.left), kotlin.math.floor(out.top), kotlin.math.ceil(out.right), kotlin.math.ceil(out.bottom))
}

/**
 * Layers to be drawn away from the screen. They keep what was drawn of them last beside them, and two threads at the same
 * drawing close the whole app: so whoever draws in the background takes layers of its own, and [measurerApart] for their texts.
 */
fun List<Node>.apart(): List<Node> = map { it.copy() }

fun measurerApart(): TextMeasurer = TextMeasurer(app.maket.platform.freshFontResolver(), UnitDensity, LayoutDirection.Ltr, 0)

/** [renderPng] beside the screen, which goes on moving meanwhile. */
suspend fun renderPngApart(targets: List<Node>, doc: Document, pageNodes: List<Node>, scale: Float): ByteArray? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
    val mine = pageNodes.apart(); val ids = targets.mapTo(HashSet()) { it.id }
    renderPng(mine.filter { it.id in ids }.sortedBy { n -> targets.indexOfFirst { it.id == n.id } }, if (mine.none { it.liveOf != null }) doc else doc.copy(pages = doc.pages.map { it.copy(nodes = it.nodes.apart()) }), mine, measurerApart(), ImageCache(), scale)
}

/** Renders [targets] (with their subtrees) to a PNG. */
fun renderPng(targets: List<Node>, doc: Document, pageNodes: List<Node>, measurer: TextMeasurer, cache: ImageCache, scale: Float): ByteArray? {
    val b = exportBounds(targets, pageNodes) ?: return null
    // Keep the picture within what a phone can hold (a 4× export of a big canvas would run out of memory):
    // at most 8192 px a side and ~24 Mpx, scaled down evenly rather than cut
    var scale = scale
    val maxPx = 24_000_000f
    if (b.width * scale > 8192f) scale = 8192f / b.width
    if (b.height * scale > 8192f) scale = 8192f / b.height
    if (b.width * scale * b.height * scale > maxPx) scale = kotlin.math.sqrt(maxPx / (b.width * b.height))
    val w = ceil(b.width * scale).toInt().coerceIn(1, 8192)
    val h = ceil(b.height * scale).toInt().coerceIn(1, 8192)
    val tree = buildTree(pageNodes)
    val byId = pageNodes.associateBy { it.id }
    // Glass and background blur show what lies behind them, even when that isn't part of the export
    val looksBehind = pageNodes.any { n -> n.allEffects().any { e -> e.visible && (e.type == app.maket.model.EffectType.GLASS || e.type == app.maket.model.EffectType.BACKGROUND_BLUR) } }
    val paint: (Canvas) -> Unit = { canvas ->
        val env = RenderEnv(measurer, doc.images, cache, pixelScale = scale, cacheBackdrops = false, pages = doc.pages)
        CanvasDrawScope().draw(UnitDensity, LayoutDirection.Ltr, canvas, Size(w.toFloat(), h.toFloat())) {
            withTransform({
                scale(scale, scale, Offset.Zero)
                translate(-b.left, -b.top)
            }) {
                targets.forEach { t ->
                    if (looksBehind && t.parentId != null) paintUnseenBehind(t, tree, byId, env, b)
                    drawNode(t, tree, env)
                }
            }
        }
    }
    return try {
        val bitmap = renderAccelerated(w, h, paint) ?: ImageBitmap(w, h).also { paint(Canvas(it)) }
        encodePng(bitmap)
    } catch (e: Throwable) {
        // Out of memory or a drawing the device refused: no picture, but the app stays
        null
    }
}

/**
 * Paints, invisibly, everything that lies under [t] on the page (the frames around it and what comes before it in
 * them), so its glass or background blur has something to show; nothing of it ends up in the image.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.paintUnseenBehind(t: Node, tree: Map<String?, List<Node>>, byId: Map<String, Node>, env: RenderEnv, area: Rect) {
    val chain = generateSequence(t.parentId?.let { byId[it] }) { n -> n.parentId?.let { byId[it] } }.toList()
    if (chain.isEmpty()) return
    val partial = HashMap(tree)
    var child = t
    for (a in chain) {
        partial[a.id] = tree[a.id].orEmpty().takeWhile { it.id != child.id }
        child = a
    }
    val top = chain.last()
    val before = tree[null].orEmpty().takeWhile { it.id != top.id }
    drawIntoCanvas { cv ->
        cv.saveLayer(area, androidx.compose.ui.graphics.Paint().apply { alpha = 0f })
        before.forEach { drawNode(it, tree, env) }
        drawNode(top, partial, env)
        cv.restore()
    }
}

// ------------------------------------------------------------------ SVG

private fun Long.svgColor(): String {
    val r = (this shr 16) and 0xFF
    val g = (this shr 8) and 0xFF
    val b = this and 0xFF
    val hex = listOf(r, g, b).map { it.toString(16).padStart(2, '0') }
    // #aabbcc → #abc: same colour, shorter file
    return if (hex.all { it[0] == it[1] }) "#" + hex.joinToString("") { it.substring(0, 1) } else "#" + hex.joinToString("")
}

private fun Long.svgAlpha(): Float = ((this shr 24) and 0xFF) / 255f

/** Shortest exact form: 0.5 → .5, -0.25 → -.25, 12 → 12. */
private fun Float.s(): String = (if (isFinite()) fmt(this) else "0").let { t ->
    when {
        t.startsWith("0.") -> t.substring(1)
        t.startsWith("-0.") -> "-" + t.substring(2)
        t == "-0" -> "0"
        else -> t
    }
}

private fun esc(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private val Node.openLine: Boolean get() = type == NodeType.LINE || type == NodeType.PATH && !closed
private fun Node.shownTrim(): app.maket.model.Trim? = trim?.takeIf { !it.isWhole }

private fun pathData(n: Node): String = pathWords(n.outline().let { p -> n.shownTrim()?.takeIf { n.openLine }?.let { p.trimmed(it).path } ?: p })

private fun pathWords(p: Path): String {
    // Compact path syntax: no spaces around commands, none before a minus sign
    val sb = StringBuilder()
    var lastCmd = ' '
    fun cmd(c: Char, vararg v: Float) {
        if (c != lastCmd || c == 'M') sb.append(c) else sb.append(' ')
        lastCmd = c
        v.forEachIndexed { i, f ->
            val t = f.s()
            if (i > 0 && !t.startsWith("-")) sb.append(' ')
            sb.append(t)
        }
    }
    val it = p.pieces()
    while (it.hasNext()) {
        val seg = it.next()
        val q = seg.points
        when (seg.type) {
            androidx.compose.ui.graphics.PathSegment.Type.Move -> cmd('M', q[0], q[1])
            androidx.compose.ui.graphics.PathSegment.Type.Line -> cmd('L', q[2], q[3])
            androidx.compose.ui.graphics.PathSegment.Type.Quadratic -> cmd('Q', q[2], q[3], q[4], q[5])
            androidx.compose.ui.graphics.PathSegment.Type.Cubic -> cmd('C', q[2], q[3], q[4], q[5], q[6], q[7])
            androidx.compose.ui.graphics.PathSegment.Type.Close -> { sb.append('Z'); lastCmd = 'Z' }
            else -> {}
        }
    }
    return sb.toString()
}

/** Corner radius attribute, left out when there are no corners to round. */
private fun rx(v: Float) = if (v <= 0f) "" else " rx=\"${v.s()}\""

private var gradientDefs: StringBuilder? = null

/** What the SVG being written may need besides its words: the design, and what draws the parts SVG has nothing for. */
private class SvgHelp(val doc: Document, val nodes: List<Node>, val curves: Boolean = false) { val texts by lazy { measurerApart() }; val cache by lazy { ImageCache() } }
private var svgHelp: SvgHelp? = null
private val svgTurn = kotlinx.coroutines.sync.Mutex()

@OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
private fun asPicture(n: Node, all: List<Node>, most: Float = 3f): Pair<String, Rect>? {
    val h = svgHelp ?: return null
    val b = exportBounds(listOf(n), all) ?: return null
    val mine = all.apart()
    val png = renderPng(listOf(mine.firstOrNull { it.id == n.id } ?: return null), h.doc, mine, h.texts, h.cache, min(most, 2400f / max(1f, max(b.width, b.height)))) ?: return null
    return kotlin.io.encoding.Base64.Default.encode(png) to b
}

/** Paints SVG has no word for (a star, a sweep, a photo, several one over another): a picture of just them. */
internal fun Node.paintsAreAPicture(): Boolean = fills.filter { it.visible }.let { l -> l.size > 1 || l.any { it.type == app.maket.model.FillType.STAR || it.type == app.maket.model.FillType.ANGULAR || it.type == app.maket.model.FillType.IMAGE } }
/** The paints of a layer on a plain box of its size, as a PNG in base64. */
internal fun paintPicture(n: Node, doc: Document): String? {
    val box = Node(n.id + "-paint", NodeType.RECT, "", null, n.x, n.y, n.w, n.h, fills = n.fills)
    val png = renderPng(listOf(box), doc, listOf(box), measurerApart(), ImageCache(), min(2f, 2400f / max(1f, max(n.w, n.h)))) ?: return null
    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    return kotlin.io.encoding.Base64.Default.encode(png)
}
private fun paintPattern(n: Node, defs: StringBuilder): String? {
    val data = paintPicture(n, svgHelp?.doc ?: return null) ?: return null
    // (the picture is on whole pixels, as large as the layer rounded up)
    val x = kotlin.math.floor(n.x); val y = kotlin.math.floor(n.y); val w = ceil(n.x + n.w) - x; val h = ceil(n.y + n.h) - y
    val id = "p-${n.id}-${defs.length}"
    defs.append("<pattern id=\"$id\" patternUnits=\"userSpaceOnUse\" x=\"${x.s()}\" y=\"${y.s()}\" width=\"${w.s()}\" height=\"${h.s()}\"><image width=\"${w.s()}\" height=\"${h.s()}\" preserveAspectRatio=\"none\" href=\"data:image/png;base64,$data\"/></pattern>")
    return "url(#$id)"
}

/** Layers no words of SVG describe: solids, noise and the like. They go as pictures of what is seen. */
internal fun Node.onlyAPicture(kids: List<Node>): Boolean = has3d() || kids.any { it.isMask && it.visible && it.has3d() } || type == NodeType.IMAGE && imageId != null && !plainPhoto() || type != NodeType.FRAME && odd()
private fun Node.odd() = shownTrim() != null && !openLine || allEffects().any { e -> e.visible && e.type != app.maket.model.EffectType.DROP_SHADOW && e.type != app.maket.model.EffectType.GLASS && e.type != app.maket.model.EffectType.BACKGROUND_BLUR }
private fun Node.plainPhoto() = imageScale == app.maket.model.ImageScale.FILL && cornerRadius <= 0f && cornerRadii.none { it > 0f } && exposure == 0f && contrast == 0f && saturation == 0f && temperature == 0f && adjust == null && imageTurn == 0 && imageOpacity >= 1f && strokes.none { it.visible && it.width > 0f } && allEffects().none { it.visible } && !flipX && !flipY

private fun StringBuilder.svgPicture(pic: Pair<String, Rect>, name: String, more: String = "") {
    val (data, b) = pic
    append("<image id=\"${esc(name)}\" x=\"${b.left.s()}\" y=\"${b.top.s()}\" width=\"${b.width.s()}\" height=\"${b.height.s()}\" preserveAspectRatio=\"none\" href=\"data:image/png;base64,$data\"$more/>")
}

private fun gradientRef(n: Node, f: app.maket.model.Fill): String? {
    if (f.type == app.maket.model.FillType.SOLID) return null
    val defs = gradientDefs ?: return null
    val id = "g-${n.id}-${defs.length}"
    val (a, b) = f.handles(n)
    val stops = (if (f.stops.size >= 2) f.stops else listOf(app.maket.model.GradientStop(0f, f.color), app.maket.model.GradientStop(1f, f.color))).sortedBy { it.pos }
        .joinToString("") { "<stop offset=\"${it.pos.s()}\" stop-color=\"${it.color.svgColor()}\" stop-opacity=\"${(it.color.svgAlpha() * f.opacity).s()}\"/>" }
    if (f.type == app.maket.model.FillType.RADIAL) {
        defs.append("<radialGradient id=\"$id\" gradientUnits=\"userSpaceOnUse\" cx=\"${a.x.s()}\" cy=\"${a.y.s()}\" r=\"${(b - a).getDistance().s()}\">$stops</radialGradient>")
    } else {
        defs.append("<linearGradient id=\"$id\" gradientUnits=\"userSpaceOnUse\" x1=\"${a.x.s()}\" y1=\"${a.y.s()}\" x2=\"${b.x.s()}\" y2=\"${b.y.s()}\">$stops</linearGradient>")
    }
    return "url(#$id)"
}

private fun paintAttrs(n: Node, open: Boolean): String {
    val fill = if (open) null else n.fills.lastOrNull { it.visible }
    val stroke = n.strokes.lastOrNull { it.visible && it.width > 0f }?.takeIf { it.sides.size != 4 && (open || it.align == 0) }
    val sb = StringBuilder()
    val grad = fill?.let { if (n.paintsAreAPicture()) gradientDefs?.let { d -> paintPattern(n, d) } else gradientRef(n, it) }
    if (grad != null) {
        sb.append(" fill=\"$grad\"")
    } else if (fill != null) {
        // Black is SVG's default fill: no attribute needed
        if (fill.color.svgColor() != "#000") sb.append(" fill=\"${fill.color.svgColor()}\"")
        if (fill.color.svgAlpha() < 1f) sb.append(" fill-opacity=\"${fill.color.svgAlpha().s()}\"")
    } else sb.append(" fill=\"none\"")
    if (stroke != null) {
        val sg = stroke.paint?.let { gradientRef(n, it) }
        if (sg != null) sb.append(" stroke=\"$sg\" stroke-width=\"${stroke.width.s()}\"")
        else {
            sb.append(" stroke=\"${stroke.color.svgColor()}\" stroke-width=\"${stroke.width.s()}\"")
            if (stroke.color.svgAlpha() < 1f) sb.append(" stroke-opacity=\"${stroke.color.svgAlpha().s()}\"")
        }
        val cap = stroke.effectiveCap(open)
        val join = stroke.effectiveJoin(open)
        if (cap != 0) sb.append(" stroke-linecap=\"${if (cap == 1) "round" else "square"}\"")
        if (join != 0) sb.append(" stroke-linejoin=\"${if (join == 1) "round" else "bevel"}\"")
        if (stroke.dash > 0f) sb.append(" stroke-dasharray=\"${stroke.dash.s()} ${(if (stroke.gap > 0f) stroke.gap else stroke.dash).s()}\"")
    }
    if (n.opacity < 1f) sb.append(" opacity=\"${n.opacity.s()}\"")
    if (n.allEffects().any { it.visible && it.type == app.maket.model.EffectType.DROP_SHADOW }) sb.append(" filter=\"url(#sh-${n.id})\"")
    return sb.toString()
}

/** Strokes inside or outside of a shape: SVG has them on its edge only, so they go along an edge of their own. */
private fun edgeSvg(n: Node, t: String): String = n.strokes.filter { it.visible && it.width > 0f && it.sides.size != 4 && it.align != 0 }.joinToString("") { s ->
    val d = if (s.align == 1) s.width / 2f else -s.width / 2f
    val dash = if (s.dash > 0f) " stroke-dasharray=\"${s.dash.s()} ${(if (s.gap > 0f) s.gap else s.dash).s()}\"" else ""
    val g = s.paint?.let { gradientRef(n, it) }
    val look = " fill=\"none\" stroke=\"${g ?: s.color.svgColor()}\" stroke-width=\"${s.width.s()}\"${if (g == null && s.color.svgAlpha() < 1f) " stroke-opacity=\"${s.color.svgAlpha().s()}\"" else ""}$dash${if (n.opacity < 1f && n.type != NodeType.FRAME) " opacity=\"${n.opacity.s()}\"" else ""}$t"
    val plain = (n.type == NodeType.RECT || n.type == NodeType.FRAME) && n.cornerRadii.none { it >= 0f } && n.cornerSmoothing <= 0f
    when {
        plain && n.w > s.width && n.h > s.width -> { val r = min(n.cornerRadius, min(n.w, n.h) / 2f); "<rect x=\"${(n.x + d).s()}\" y=\"${(n.y + d).s()}\" width=\"${(n.w - 2 * d).s()}\" height=\"${(n.h - 2 * d).s()}\"${rx(if (r > 0f) max(0f, r - d) else 0f)}$look/>" }
        n.type == NodeType.ELLIPSE && n.arcSweep >= 359.99f && n.arcRatio <= 0f && n.w > s.width && n.h > s.width -> "<ellipse cx=\"${(n.x + n.w / 2).s()}\" cy=\"${(n.y + n.h / 2).s()}\" rx=\"${(n.w / 2 - d).s()}\" ry=\"${(n.h / 2 - d).s()}\"$look/>"
        else -> {
            val shape = n.copy(rotation = 0f, flipX = false, flipY = false).outline()
            val ring = app.maket.platform.strokeOutline(shape, s.width * 2f, s.effectiveCap(false), s.effectiveJoin(false)) ?: return@joinToString ""
            val out = Path().also { it.op(ring, shape, if (s.align == 1) androidx.compose.ui.graphics.PathOperation.Intersect else androidx.compose.ui.graphics.PathOperation.Difference) }
            "<path d=\"${pathWords(out)}\" fill-rule=\"evenodd\" fill=\"${g ?: s.color.svgColor()}\"${if (g == null && s.color.svgAlpha() < 1f) " fill-opacity=\"${s.color.svgAlpha().s()}\"" else ""}${if (n.opacity < 1f && n.type != NodeType.FRAME) " opacity=\"${n.opacity.s()}\"" else ""}$t/>"
        }
    }
}

/** Strokes with a width for each side: SVG has none, so they go as shapes. */
private fun sidesSvg(n: Node, t: String): String = n.strokes.filter { it.visible && it.width > 0f && it.sides.size == 4 }.joinToString("") { s ->
    val d = pathData(n.copy(type = NodeType.PATH, segs = n.sidesBand(s).toSegs(androidx.compose.ui.geometry.Offset(n.x, n.y)), points = emptyList(), cornerRadius = 0f, cornerRadii = emptyList(), closed = true))
    val g = s.paint?.let { gradientRef(n, it) }
    "<path d=\"$d\" fill-rule=\"evenodd\" fill=\"${g ?: s.color.svgColor()}\"${if (g == null && s.color.svgAlpha() < 1f) " fill-opacity=\"${s.color.svgAlpha().s()}\"" else ""}$t/>"
}

private fun transformAttr(n: Node): String {
    if (n.rotation == 0f && !n.flipX && !n.flipY) return ""
    val c = n.center()
    val mirror = if (n.flipX || n.flipY) " translate(${c.x.s()} ${c.y.s()}) scale(${if (n.flipX) "-1" else "1"} ${if (n.flipY) "-1" else "1"}) translate(${(-c.x).s()} ${(-c.y).s()})" else ""
    return " transform=\"rotate(${n.rotation.s()} ${c.x.s()} ${c.y.s()})$mirror\""
}

/** Layers in their order; what lies over a mask goes into a group that is cut by it. */
private fun StringBuilder.svgAll(list: List<Node>, tree: Map<String?, List<Node>>, doc: Document, defs: StringBuilder) {
    val at = list.indexOfFirst { it.isMask && it.visible }
    (if (at < 0) list else list.subList(0, at)).forEach { svgNode(it, tree, doc, defs) }
    if (at < 0) return
    val m = list[at]; val id = "m-${m.id}"
    if (m.masksSoftly(tree)) {
        val b = subtreeBounds(m, tree).inflate(m.effectReach() + 2f + (m.strokes.maxOfOrNull { it.width } ?: 0f))
        val inside = StringBuilder().apply { svgNode(m.copy(isMask = false, blend = app.maket.model.LayerBlend.NORMAL), tree, doc, defs) }
        defs.append("<mask id=\"$id\" style=\"mask-type:alpha\" maskUnits=\"userSpaceOnUse\" x=\"${b.left.s()}\" y=\"${b.top.s()}\" width=\"${b.width.s()}\" height=\"${b.height.s()}\">").append(inside).append("</mask>")
        append("<g mask=\"url(#$id)\">")
    } else {
        defs.append("<clipPath id=\"$id\"><path d=\"${pathData(m)}\"${if (m.evenOdd) " clip-rule=\"evenodd\"" else ""}${transformAttr(m)}/></clipPath>")
        append("<g clip-path=\"url(#$id)\">")
    }
    svgAll(list.subList(at + 1, list.size), tree, doc, defs)
    append("</g>")
}

private fun StringBuilder.svgNode(n: Node, tree: Map<String?, List<Node>>, doc: Document, defs: StringBuilder) {
    if (!n.visible) return
    // A layer that is only blurred stays what it is, under a filter
    n.allEffects().filter { it.visible }.singleOrNull()?.takeIf { it.type == app.maket.model.EffectType.LAYER_BLUR && !it.progressive && it.blur > 0.3f && !n.has3d() }?.let { e ->
        val b = subtreeBounds(n, tree).inflate(e.blur * 1.5f + 2f + (n.strokes.maxOfOrNull { it.width } ?: 0f))
        defs.append("<filter id=\"bl-${n.id}\" filterUnits=\"userSpaceOnUse\" x=\"${b.left.s()}\" y=\"${b.top.s()}\" width=\"${b.width.s()}\" height=\"${b.height.s()}\" color-interpolation-filters=\"sRGB\"><feGaussianBlur stdDeviation=\"${(e.blur / 2f).s()}\"/></filter>")
        val mix = if (n.blend == app.maket.model.LayerBlend.NORMAL) "" else " style=\"mix-blend-mode:${n.blend.name.lowercase().replace('_', '-')}\""
        append("<g filter=\"url(#bl-${n.id})\"$mix>"); svgNode(n.copy(effects = emptyList(), shadow = null, blend = app.maket.model.LayerBlend.NORMAL), tree, doc, defs); append("</g>")
        return
    }
    n.allEffects().firstOrNull { it.visible && it.type == app.maket.model.EffectType.DROP_SHADOW }?.let { s ->
        defs.append("<filter id=\"sh-${n.id}\" x=\"-50%\" y=\"-50%\" width=\"200%\" height=\"200%\"><feDropShadow dx=\"${s.x.s()}\" dy=\"${s.y.s()}\" stdDeviation=\"${(s.blur / 2f).s()}\" flood-color=\"${s.color.svgColor()}\" flood-opacity=\"${s.color.svgAlpha().s()}\"/></filter>")
    }
    val blend = if (n.blend == app.maket.model.LayerBlend.NORMAL) "" else " style=\"mix-blend-mode:${n.blend.name.lowercase().replace('_', '-')}\""
    if (n.onlyAPicture(tree[n.id].orEmpty())) { val h = svgHelp; if (h != null) { asPicture(n.copy(blend = app.maket.model.LayerBlend.NORMAL), h.nodes)?.let { svgPicture(it, n.name, blend); return } } }
    // Glass and frost show what is behind them: a picture of the pane as it is seen here, under whatever stands on it
    val pane = if (n.type != NodeType.GROUP && n.allEffects().any { it.visible && it.seesBackdrop() }) svgHelp?.let { h ->
        val inside = h.nodes.descendantIds(n.id); val bare = n.copy(opacity = 1f, blend = app.maket.model.LayerBlend.NORMAL)
        asPicture(bare, h.nodes.mapNotNull { if (it.id == n.id) bare else if (it.id in inside) null else it }, 2f)
    } else null
    if (pane != null && n.type != NodeType.FRAME) { svgPicture(pane, n.name, blend + if (n.opacity < 1f) " opacity=\"${n.opacity.s()}\"" else ""); return }
    val t = transformAttr(n) + if (n.type == NodeType.GROUP || n.type == NodeType.FRAME) "" else blend
    when (n.type) {
        NodeType.GROUP -> {
            append("<g id=\"${esc(n.name)}\"$blend${if (n.opacity < 1f) " opacity=\"${n.opacity.s()}\"" else ""}>")
            svgAll(tree[n.id].orEmpty(), tree, doc, defs)
            append("</g>")
        }
        NodeType.FRAME -> {
            append("<g id=\"${esc(n.name)}\"$blend${if (n.opacity < 1f) " opacity=\"${n.opacity.s()}\"" else ""}>")
            // Uneven or smoothed corners need a path; plain ones stay a rectangle
            val path = n.cornerRadii.any { it >= 0f } || (n.cornerSmoothing > 0f && n.cornerRadius > 0f)
            val box = pane ?: if (n.odd()) asPicture(n.copy(opacity = 1f, blend = app.maket.model.LayerBlend.NORMAL), listOf(n.copy(opacity = 1f, parentId = null))) else null
            if (box != null) svgPicture(box, n.name) else append(if (path) "<path d=\"${pathData(n)}\"$t${paintAttrs(n.copy(opacity = 1f), false)}/>" else "<rect x=\"${n.x.s()}\" y=\"${n.y.s()}\" width=\"${n.w.s()}\" height=\"${n.h.s()}\"${rx(n.cornerRadius)}$t${paintAttrs(n.copy(opacity = 1f), false)}/>")
            if (n.clip) {
                defs.append("<clipPath id=\"clip-${n.id}\">" + (if (path) "<path d=\"${pathData(n)}\"$t/>" else "<rect x=\"${n.x.s()}\" y=\"${n.y.s()}\" width=\"${n.w.s()}\" height=\"${n.h.s()}\"${rx(n.cornerRadius)}$t/>") + "</clipPath>")
                append("<g clip-path=\"url(#clip-${n.id})\">")
                svgAll(tree[n.id].orEmpty(), tree, doc, defs)
                append("</g>")
            } else svgAll(tree[n.id].orEmpty(), tree, doc, defs)
            if (box == null) { append(sidesSvg(n, t)); append(edgeSvg(n, t)) }
            append("</g>")
        }
        NodeType.RECT -> { if (n.cornerRadii.any { it >= 0f } || (n.cornerSmoothing > 0f && n.cornerRadius > 0f)) append("<path d=\"${pathData(n)}\"$t${paintAttrs(n, false)}/>") else append("<rect x=\"${n.x.s()}\" y=\"${n.y.s()}\" width=\"${n.w.s()}\" height=\"${n.h.s()}\"${rx(min(n.cornerRadius, min(n.w, n.h) / 2f))}$t${paintAttrs(n, false)}/>"); append(sidesSvg(n, t)); append(edgeSvg(n, t)) }
        NodeType.ELLIPSE -> { if (n.arcSweep < 359.99f || n.arcRatio > 0f) append("<path d=\"${pathData(n)}\" fill-rule=\"evenodd\"$t${paintAttrs(n, false)}/>") else append("<ellipse cx=\"${(n.x + n.w / 2).s()}\" cy=\"${(n.y + n.h / 2).s()}\" rx=\"${(n.w / 2).s()}\" ry=\"${(n.h / 2).s()}\"$t${paintAttrs(n, false)}/>"); append(edgeSvg(n, t)) }
        NodeType.POLYGON, NodeType.STAR -> { append("<path d=\"${pathData(n)}\"$t${paintAttrs(n, false)}/>"); append(edgeSvg(n, t)) }
        NodeType.LINE, NodeType.PATH -> {
            val open = n.type == NodeType.LINE || !n.closed
            append("<path d=\"${pathData(n)}\"${if (n.evenOdd) " fill-rule=\"evenodd\"" else ""}$t${paintAttrs(n, open)}/>")
            if (!open) append(edgeSvg(n, t))
            if (n.type == NodeType.LINE && n.arrowEnd && n.points.size >= 2) {
                val a = n.points[n.points.size - 2]
                val b = n.points.last()
                val st = n.strokes.firstOrNull { it.visible }
                if (st != null) {
                    val end = if (n.curves() || n.shownTrim() != null) n.outline().trimmed(n.shownTrim() ?: app.maket.model.Trim()).head else null
                    val ang = if (end != null) atan2(end.second.y - end.first.y, end.second.x - end.first.x) else atan2(b.y - a.y, b.x - a.x)
                    val len = max(8f, st.width * 4f)
                    val tx = end?.second?.x ?: (n.x + b.x)
                    val ty = end?.second?.y ?: (n.y + b.y)
                    val p1x = tx - len * cos(ang - 0.5f)
                    val p1y = ty - len * sin(ang - 0.5f)
                    val p2x = tx - len * cos(ang + 0.5f)
                    val p2y = ty - len * sin(ang + 0.5f)
                    append("<path d=\"M${p1x.s()} ${p1y.s()} L${tx.s()} ${ty.s()} L${p2x.s()} ${p2y.s()}\" fill=\"none\" stroke=\"${st.color.svgColor()}\" stroke-width=\"${st.width.s()}\" stroke-linecap=\"round\" stroke-linejoin=\"round\"$t/>")
                }
            }
        }
        NodeType.TEXT -> svgText(n, t, defs)
        NodeType.IMAGE -> {
            val data = n.imageId?.let { doc.images[it] }
            if (data != null) {
                val mime = if (data.startsWith("/9j")) "image/jpeg" else "image/png"
                append("<image x=\"${n.x.s()}\" y=\"${n.y.s()}\" width=\"${n.w.s()}\" height=\"${n.h.s()}\" preserveAspectRatio=\"xMidYMid slice\" href=\"data:$mime;base64,$data\"$t${if (n.opacity < 1f) " opacity=\"${n.opacity.s()}\"" else ""}/>")
            }
        }
    }
}

private fun fontWords(kind: FontKind, family: String?): String {
    val rest = when (kind) {
        FontKind.SANS -> "Google Sans, Roboto, Arial, sans-serif"
        FontKind.ROBOTO -> "Roboto, Arial, sans-serif"
        FontKind.SERIF -> "Georgia, serif"
        FontKind.MONO -> "Roboto Mono, monospace"
        FontKind.CURSIVE -> "cursive"
    }
    return if (family != null) esc("$family, $rest") else rest
}

/** A text as it stands on the canvas: the same lines, each at its place, stretches of it with looks of their own. */
/** The letters of a text as shapes: one for each look in it. False when some of them have no shape (emoji are pictures). */
private fun StringBuilder.svgCurves(n: Node, t: String, defs: StringBuilder): Boolean {
    val lay = svgHelp!!.texts.layoutNode(n); val words = lay.layoutInput.text.text
    if (words.any { it.isSurrogate() || it in '\u2600'..'\u27BF' || it == '\uFE0F' }) return false
    val styled = if (words.length == n.text.length) n.spans else emptyList()
    val looks = LinkedHashMap<Long?, Path>(); val top = n.y - lay.slack(n)
    for (i in 0 until lay.lineCount) {
        val a = lay.getLineStart(i); val b = lay.getLineEnd(i, visibleEnd = true); val base = top + lay.getLineBaseline(i)
        // (every word begins just where it does on the canvas)
        val cuts = (styled.flatMap { listOf(it.start, it.end) } + (a + 1 until b).filter { words[it - 1] == ' ' && words[it] != ' ' } + a + b).filter { it in a..b }.distinct().sorted()
        for ((p, q) in cuts.zipWithNext()) {
            val part = words.substring(p, q).replace("\u200B", "").replace("\n", "").let { if (q == b && lay.isLineEllipsized(i)) "$it…" else it }
            if (part.isBlank()) continue
            val on = styled.filter { it.start <= p && it.end >= q }
            val size = on.lastOrNull { it.size != null }?.size ?: n.fontSize
            val f = on.lastOrNull { it.family != null || it.font != null }
            val family = if (f != null) FontRegistry.family(f.family, size) ?: (f.font ?: n.font).family() else FontRegistry.family(n.fontFamily, size) ?: n.font.family()
            val run = app.maket.platform.textRunPath(part, family, on.lastOrNull { it.weight != null }?.weight ?: n.fontWeight, on.lastOrNull { it.italic != null }?.italic ?: n.italic, size, on.lastOrNull { it.spacing != null }?.spacing ?: n.letterSpacing) ?: return false
            if (run.isEmpty) return false
            val x = n.x + if (p == a) lay.getLineLeft(i) else lay.getHorizontalPosition(p, true)
            val to = looks.getOrPut(on.lastOrNull { it.color != null }?.color) { Path() }
            to.addPath(run, Offset(x, base))
            val lines = on.lastOrNull { it.decoration != null }?.decoration ?: n.textDecoration
            val end = n.x + if (q == b) lay.getLineRight(i) else lay.getHorizontalPosition(q, true); val thick = max(1f, size / 14f)
            if (lines and 1 != 0) to.addRect(Rect(x, base + size * 0.1f, end, base + size * 0.1f + thick))
            if (lines and 2 != 0) to.addRect(Rect(x, base - size * 0.28f, end, base - size * 0.28f + thick))
        }
    }
    if (looks.isEmpty()) return true
    append("<g id=\"${esc(n.name)}\"${if (n.opacity < 1f) " opacity=\"${n.opacity.s()}\"" else ""}${if (n.allEffects().any { it.visible && it.type == app.maket.model.EffectType.DROP_SHADOW }) " filter=\"url(#sh-${n.id})\"" else ""}$t>")
    val fill = n.fills.lastOrNull { it.visible }; val grad = fill?.let { if (n.paintsAreAPicture()) paintPattern(n, defs) else gradientRef(n, it) }
    val line = n.strokes.lastOrNull { it.visible && it.width > 0f }?.let { s -> " stroke=\"${s.paint?.let { gradientRef(n, it) } ?: s.color.svgColor()}\" stroke-width=\"${(s.width * 2f).s()}\" stroke-linejoin=\"round\" paint-order=\"stroke\"" }.orEmpty()
    for ((own, path) in looks) {
        val color = own ?: fill?.color ?: 0L; val plain = own != null || grad == null
        append("<path d=\"${pathWords(path)}\"${if (fill == null && own == null) " fill=\"none\"" else " fill=\"${if (plain) color.svgColor() else grad}\""}${if (plain && color.svgAlpha() < 1f) " fill-opacity=\"${color.svgAlpha().s()}\"" else ""}$line/>")
    }
    append("</g>")
    return true
}

private fun StringBuilder.svgText(n: Node, t: String, defs: StringBuilder) {
    if (n.text.isEmpty()) return
    if (svgHelp!!.curves) { val had = length; if (svgCurves(n, t, defs)) return; setLength(had) }
    val lay = svgHelp!!.texts.layoutNode(n)
    val words = lay.layoutInput.text.text
    val fill = n.fills.lastOrNull { it.visible }
    val grad = fill?.let { if (n.paintsAreAPicture()) paintPattern(n, defs) else gradientRef(n, it) }
    val color = fill?.color ?: 0L
    val lines = n.textDecoration
    fun deco(d: Int) = listOfNotNull("underline".takeIf { d and 1 != 0 }, "line-through".takeIf { d and 2 != 0 }).joinToString(" ").ifEmpty { "none" }
    append("<text xml:space=\"preserve\" font-family=\"${fontWords(n.font, n.fontFamily)}\" font-size=\"${n.fontSize.s()}\" font-weight=\"${n.fontWeight}\"")
    if (n.italic) append(" font-style=\"italic\"")
    if (n.letterSpacing != 0f) append(" letter-spacing=\"${n.letterSpacing.s()}\"")
    if (lines != 0) append(" text-decoration=\"${deco(lines)}\"")
    append(" text-anchor=\"${when (n.textAlign) { TextAlignment.LEFT -> "start"; TextAlignment.CENTER -> "middle"; TextAlignment.RIGHT -> "end" }}\"")
    append(if (fill == null) " fill=\"none\"" else " fill=\"${grad ?: color.svgColor()}\"")
    if (grad == null && fill != null && color.svgAlpha() < 1f) append(" fill-opacity=\"${color.svgAlpha().s()}\"")
    n.strokes.lastOrNull { it.visible && it.width > 0f }?.let { s -> append(" stroke=\"${s.paint?.let { gradientRef(n, it) } ?: s.color.svgColor()}\" stroke-width=\"${(s.width * 2f).s()}\" stroke-linejoin=\"round\" paint-order=\"stroke\"") }
    if (n.opacity < 1f) append(" opacity=\"${n.opacity.s()}\"")
    if (n.allEffects().any { it.visible && it.type == app.maket.model.EffectType.DROP_SHADOW }) append(" filter=\"url(#sh-${n.id})\"")
    append("$t>")
    val top = n.y - lay.slack(n)
    val styled = if (words.length == n.text.length) n.spans else emptyList()
    for (i in 0 until lay.lineCount) {
        val a = lay.getLineStart(i); val cut = lay.isLineEllipsized(i); val b = lay.getLineEnd(i, visibleEnd = true)
        if (words.substring(a, b).all { it.isWhitespace() || it == '\u200B' }) continue
        val x = n.x + when (n.textAlign) { TextAlignment.LEFT -> lay.getLineLeft(i); TextAlignment.CENTER -> (lay.getLineLeft(i) + lay.getLineRight(i)) / 2f; TextAlignment.RIGHT -> lay.getLineRight(i) }
        append("<tspan x=\"${x.s()}\" y=\"${(top + lay.getLineBaseline(i)).s()}\">")
        val cuts = (styled.flatMap { listOf(it.start, it.end) } + a + b).filter { it in a..b }.distinct().sorted()
        for ((p, q) in cuts.zipWithNext()) {
            val on = styled.filter { it.start <= p && it.end >= q }; val part = esc(words.substring(p, q).replace("\u200B", "").replace("\n", ""))
            if (on.isEmpty()) { append(part); continue }
            append("<tspan")
            on.lastOrNull { it.weight != null }?.let { append(" font-weight=\"${it.weight}\"") }
            on.lastOrNull { it.italic != null }?.let { append(" font-style=\"${if (it.italic == true) "italic" else "normal"}\"") }
            on.lastOrNull { it.size != null }?.let { append(" font-size=\"${it.size!!.s()}\"") }
            on.lastOrNull { it.spacing != null }?.let { append(" letter-spacing=\"${it.spacing!!.s()}\"") }
            on.lastOrNull { it.color != null }?.let { append(" fill=\"${it.color!!.svgColor()}\"${if (it.color.svgAlpha() < 1f) " fill-opacity=\"${it.color.svgAlpha().s()}\"" else ""}") }
            on.lastOrNull { it.decoration != null }?.let { append(" text-decoration=\"${deco(it.decoration!!)}\"") }
            on.lastOrNull { it.family != null || it.font != null }?.let { append(" font-family=\"${fontWords(it.font ?: n.font, it.family)}\"") }
            append(">$part</tspan>")
        }
        if (cut) append("…")
        append("</tspan>")
    }
    append("</text>")
}

/** [curves]: letters go as shapes, so the text looks the same where its font is missing (and can't be edited there as text). */
fun renderSvg(targets: List<Node>, doc: Document, pageNodes: List<Node>, curves: Boolean = false): ByteArray? {
    if (pageNodes.any { it.liveOf != null }) {
        // (a live copy is written out as what it shows)
        val plain = pageNodes.withLiveUnrolled(doc.pages)
        return renderSvg(targets.map { t -> plain.firstOrNull { it.id == t.id } ?: t }, doc, plain, curves)
    }
    val b = exportBounds(targets, pageNodes) ?: return null
    val tree = buildTree(pageNodes)
    val body = StringBuilder()
    val defs = StringBuilder()
    // (one SVG at a time: a plugin may ask for one while the editor makes another)
    while (!svgTurn.tryLock()) {}
    gradientDefs = defs; svgHelp = SvgHelp(doc, pageNodes, curves)
    try { targets.forEach { body.svgNode(it, tree, doc, defs) } } finally { gradientDefs = null; svgHelp = null; svgTurn.unlock() }
    val svg = buildString {
        append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"${b.width.s()}\" height=\"${b.height.s()}\" viewBox=\"${b.left.s()} ${b.top.s()} ${b.width.s()} ${b.height.s()}\">")
        if (defs.isNotEmpty()) append("<defs>").append(defs).append("</defs>")
        append(body)
        append("</svg>")
    }
    return svg.encodeToByteArray()
}

/** For code that has rows and columns but no layer that stands freely in one, nor (XML) space shared out: such a frame places its layers itself. */
internal fun List<Node>.placedByHand(shared: Boolean): List<Node> {
    val free = filter { it.absolute && it.visible }.mapNotNullTo(HashSet()) { it.parentId }
    if (free.isEmpty() && (!shared || none { it.layout?.spaceBetween == true })) return this
    return map { if (it.layout != null && (it.id in free || shared && it.layout.spaceBetween)) it.copy(layout = null) else it }
}

/** A PNG with white under it, as a JPEG or as a page of a PDF [area] large. */
internal fun flatPicture(png: ByteArray, pdf: Boolean, area: Rect): ByteArray? =
    flatJpeg(png)?.let { (jpeg, w, h) -> if (pdf) app.maket.plugins.pdfOf(listOf(app.maket.plugins.PdfPage(jpeg, w, h, area.width, area.height))) else jpeg }

private fun flatJpeg(png: ByteArray): Triple<ByteArray, Int, Int>? {
    val picture = app.maket.platform.decodeImage(png) ?: return null
    val flat = ImageBitmap(picture.width, picture.height)
    Canvas(flat).apply {
        drawRect(0f, 0f, picture.width.toFloat(), picture.height.toFloat(), androidx.compose.ui.graphics.Paint().apply { color = androidx.compose.ui.graphics.Color.White })
        drawImage(picture, Offset.Zero, androidx.compose.ui.graphics.Paint())
    }
    return Triple(app.maket.platform.encodeJpeg(flat, 94), flat.width, flat.height)
}

/** [targets] as a file of [format], made beside the screen. */
suspend fun exportApart(format: ExportFormat, targets: List<Node>, doc: Document, pageNodes: List<Node>, scale: Float, curves: Boolean = false): ByteArray? = when (format) {
    ExportFormat.PNG -> renderPngApart(targets, doc, pageNodes, scale)
    ExportFormat.SVG -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { val mine = pageNodes.apart().associateBy { it.id }; renderSvg(targets.map { mine[it.id] ?: it }, doc, mine.values.toList(), curves) }
    // (a page is for printing: always at a good size)
    ExportFormat.JPG, ExportFormat.PDF -> renderPngApart(targets, doc, pageNodes, if (format == ExportFormat.PDF) 3f else scale)?.let { png ->
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { exportBounds(targets, pageNodes)?.let { flatPicture(png, format == ExportFormat.PDF, it) } }
    }
}

/** [frames] as a PDF, each on a page of its own, in the order they are read on the canvas. */
suspend fun pagesApart(frames: List<Node>, doc: Document, pageNodes: List<Node>): ByteArray? {
    val pages = inReadingOrder(frames).mapNotNull { f ->
        val b = exportBounds(listOf(f), pageNodes) ?: return@mapNotNull null
        // (many pages at once: a little smaller, to fit in memory)
        val png = renderPngApart(listOf(f), doc, pageNodes, if (frames.size > 20) 2f else 3f) ?: return@mapNotNull null
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { flatJpeg(png)?.let { (j, w, h) -> app.maket.plugins.PdfPage(j, w, h, b.width, b.height) } }
    }
    return if (pages.isEmpty()) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { app.maket.plugins.pdfOf(pages) }
}

/** Rows from the top down, each from left to right: frames that stand side by side are a row. */
internal fun inReadingOrder(frames: List<Node>): List<Node> {
    val rows = ArrayList<MutableList<Node>>()
    for (f in frames.sortedBy { it.y }) { val r = rows.lastOrNull(); if (r != null && f.y < r[0].y + r[0].h / 2f) r += f else rows += mutableListOf(f) }
    return rows.flatMap { r -> r.sortedBy { it.x } }
}
