// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import app.maket.platform.renderAccelerated
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import app.maket.model.Document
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
    SVG("svg", "image/svg+xml", "SVG"),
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
private fun Float.s(): String = fmt(this).let { t ->
    when {
        t.startsWith("0.") -> t.substring(1)
        t.startsWith("-0.") -> "-" + t.substring(2)
        t == "-0" -> "0"
        else -> t
    }
}

private fun esc(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private fun pathData(n: Node): String {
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
    val it = n.outline().pieces()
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

private fun gradientRef(n: Node, f: app.maket.model.Fill): String? {
    if (f.type == app.maket.model.FillType.SOLID) return null
    val defs = gradientDefs ?: return null
    val id = "g-${n.id}-${defs.length}"
    val (a, b) = f.handles(n)
    val stops = (if (f.stops.size >= 2) f.stops else listOf(app.maket.model.GradientStop(0f, f.color), app.maket.model.GradientStop(1f, f.color))).sortedBy { it.pos }
        .joinToString("") { "<stop offset=\"${it.pos.s()}\" stop-color=\"${it.color.svgColor()}\" stop-opacity=\"${it.color.svgAlpha().s()}\"/>" }
    if (f.type == app.maket.model.FillType.RADIAL) {
        defs.append("<radialGradient id=\"$id\" gradientUnits=\"userSpaceOnUse\" cx=\"${a.x.s()}\" cy=\"${a.y.s()}\" r=\"${(b - a).getDistance().s()}\">$stops</radialGradient>")
    } else {
        defs.append("<linearGradient id=\"$id\" gradientUnits=\"userSpaceOnUse\" x1=\"${a.x.s()}\" y1=\"${a.y.s()}\" x2=\"${b.x.s()}\" y2=\"${b.y.s()}\">$stops</linearGradient>")
    }
    return "url(#$id)"
}

private fun paintAttrs(n: Node, open: Boolean): String {
    val fill = if (open) null else n.fills.lastOrNull { it.visible }
    val stroke = n.strokes.lastOrNull { it.visible && it.width > 0f }?.takeIf { it.sides.size != 4 }
    val sb = StringBuilder()
    val grad = fill?.let { gradientRef(n, it) }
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

private fun StringBuilder.svgNode(n: Node, tree: Map<String?, List<Node>>, doc: Document, defs: StringBuilder) {
    if (!n.visible) return
    n.allEffects().firstOrNull { it.visible && it.type == app.maket.model.EffectType.DROP_SHADOW }?.let { s ->
        defs.append("<filter id=\"sh-${n.id}\" x=\"-50%\" y=\"-50%\" width=\"200%\" height=\"200%\"><feDropShadow dx=\"${s.x.s()}\" dy=\"${s.y.s()}\" stdDeviation=\"${(s.blur / 2f).s()}\" flood-color=\"${s.color.svgColor()}\" flood-opacity=\"${s.color.svgAlpha().s()}\"/></filter>")
    }
    val t = transformAttr(n)
    when (n.type) {
        NodeType.GROUP -> {
            append("<g id=\"${esc(n.name)}\"${if (n.opacity < 1f) " opacity=\"${n.opacity.s()}\"" else ""}>")
            tree[n.id]?.forEach { svgNode(it, tree, doc, defs) }
            append("</g>")
        }
        NodeType.FRAME -> {
            append("<g id=\"${esc(n.name)}\"${if (n.opacity < 1f) " opacity=\"${n.opacity.s()}\"" else ""}>")
            // Uneven or smoothed corners need a path; plain ones stay a rectangle
            val path = n.cornerRadii.any { it >= 0f } || (n.cornerSmoothing > 0f && n.cornerRadius > 0f)
            append(if (path) "<path d=\"${pathData(n)}\"$t${paintAttrs(n.copy(opacity = 1f), false)}/>" else "<rect x=\"${n.x.s()}\" y=\"${n.y.s()}\" width=\"${n.w.s()}\" height=\"${n.h.s()}\"${rx(n.cornerRadius)}$t${paintAttrs(n.copy(opacity = 1f), false)}/>")
            if (n.clip) {
                defs.append("<clipPath id=\"clip-${n.id}\">" + (if (path) "<path d=\"${pathData(n)}\"$t/>" else "<rect x=\"${n.x.s()}\" y=\"${n.y.s()}\" width=\"${n.w.s()}\" height=\"${n.h.s()}\"${rx(n.cornerRadius)}$t/>") + "</clipPath>")
                append("<g clip-path=\"url(#clip-${n.id})\">")
                tree[n.id]?.forEach { svgNode(it, tree, doc, defs) }
                append("</g>")
            } else tree[n.id]?.forEach { svgNode(it, tree, doc, defs) }
            append(sidesSvg(n, t))
            append("</g>")
        }
        NodeType.RECT -> { if (n.cornerRadii.any { it >= 0f } || (n.cornerSmoothing > 0f && n.cornerRadius > 0f)) append("<path d=\"${pathData(n)}\"$t${paintAttrs(n, false)}/>") else append("<rect x=\"${n.x.s()}\" y=\"${n.y.s()}\" width=\"${n.w.s()}\" height=\"${n.h.s()}\"${rx(min(n.cornerRadius, min(n.w, n.h) / 2f))}$t${paintAttrs(n, false)}/>"); append(sidesSvg(n, t)) }
        NodeType.ELLIPSE -> if (n.arcSweep < 359.99f || n.arcRatio > 0f) append("<path d=\"${pathData(n)}\" fill-rule=\"evenodd\"$t${paintAttrs(n, false)}/>") else append("<ellipse cx=\"${(n.x + n.w / 2).s()}\" cy=\"${(n.y + n.h / 2).s()}\" rx=\"${(n.w / 2).s()}\" ry=\"${(n.h / 2).s()}\"$t${paintAttrs(n, false)}/>")
        NodeType.POLYGON, NodeType.STAR -> append("<path d=\"${pathData(n)}\"$t${paintAttrs(n, false)}/>")
        NodeType.LINE, NodeType.PATH -> {
            val open = n.type == NodeType.LINE || !n.closed
            append("<path d=\"${pathData(n)}\"${if (n.evenOdd) " fill-rule=\"evenodd\"" else ""}$t${paintAttrs(n, open)}/>")
            if (n.type == NodeType.LINE && n.arrowEnd && n.points.size >= 2) {
                val a = n.points[n.points.size - 2]
                val b = n.points.last()
                val st = n.strokes.firstOrNull { it.visible }
                if (st != null) {
                    val ang = atan2(b.y - a.y, b.x - a.x)
                    val len = max(8f, st.width * 4f)
                    val tx = n.x + b.x
                    val ty = n.y + b.y
                    val p1x = tx - len * cos(ang - 0.5f)
                    val p1y = ty - len * sin(ang - 0.5f)
                    val p2x = tx - len * cos(ang + 0.5f)
                    val p2y = ty - len * sin(ang + 0.5f)
                    append("<path d=\"M${p1x.s()} ${p1y.s()} L${tx.s()} ${ty.s()} L${p2x.s()} ${p2y.s()}\" fill=\"none\" stroke=\"${st.color.svgColor()}\" stroke-width=\"${st.width.s()}\" stroke-linecap=\"round\" stroke-linejoin=\"round\"$t/>")
                }
            }
        }
        NodeType.TEXT -> {
            val fill = n.fills.firstOrNull { it.visible }?.color ?: 0xFF000000
            val family = when (n.font) {
                FontKind.SANS -> "Google Sans, Roboto, Arial, sans-serif"
                FontKind.ROBOTO -> "Roboto, Arial, sans-serif"
                FontKind.SERIF -> "Georgia, serif"
                FontKind.MONO -> "Roboto Mono, monospace"
                FontKind.CURSIVE -> "cursive"
            }
            val anchor = when (n.textAlign) {
                TextAlignment.LEFT -> "start"
                TextAlignment.CENTER -> "middle"
                TextAlignment.RIGHT -> "end"
            }
            val ax = when (n.textAlign) {
                TextAlignment.LEFT -> n.x
                TextAlignment.CENTER -> n.x + n.w / 2
                TextAlignment.RIGHT -> n.x + n.w
            }
            val lh = if (n.lineHeight > 0f) n.lineHeight else n.fontSize * 1.17f
            append("<text font-family=\"$family\" font-size=\"${n.fontSize.s()}\" font-weight=\"${n.fontWeight}\"")
            if (n.italic) append(" font-style=\"italic\"")
            if (n.letterSpacing != 0f) append(" letter-spacing=\"${n.letterSpacing.s()}\"")
            append(" text-anchor=\"$anchor\" fill=\"${fill.svgColor()}\"")
            if (fill.svgAlpha() < 1f) append(" fill-opacity=\"${fill.svgAlpha().s()}\"")
            if (n.opacity < 1f) append(" opacity=\"${n.opacity.s()}\"")
            append("$t>")
            n.text.split('\n').forEachIndexed { i, line ->
                val y = n.y + n.fontSize * 0.93f + lh * i
                append("<tspan x=\"${ax.s()}\" y=\"${y.s()}\">${esc(line)}</tspan>")
            }
            append("</text>")
        }
        NodeType.IMAGE -> {
            val data = n.imageId?.let { doc.images[it] }
            if (data != null) {
                val mime = if (data.startsWith("/9j")) "image/jpeg" else "image/png"
                append("<image x=\"${n.x.s()}\" y=\"${n.y.s()}\" width=\"${n.w.s()}\" height=\"${n.h.s()}\" preserveAspectRatio=\"xMidYMid slice\" href=\"data:$mime;base64,$data\"$t${if (n.opacity < 1f) " opacity=\"${n.opacity.s()}\"" else ""}/>")
            }
        }
    }
}

fun renderSvg(targets: List<Node>, doc: Document, pageNodes: List<Node>): ByteArray? {
    if (pageNodes.any { it.liveOf != null }) {
        // (a live copy is written out as what it shows)
        val plain = pageNodes.withLiveUnrolled(doc.pages)
        return renderSvg(targets.map { t -> plain.firstOrNull { it.id == t.id } ?: t }, doc, plain)
    }
    val b = exportBounds(targets, pageNodes) ?: return null
    val tree = buildTree(pageNodes)
    val body = StringBuilder()
    val defs = StringBuilder()
    gradientDefs = defs
    targets.forEach { body.svgNode(it, tree, doc, defs) }
    gradientDefs = null
    val svg = buildString {
        append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"${b.width.s()}\" height=\"${b.height.s()}\" viewBox=\"${b.left.s()} ${b.top.s()} ${b.width.s()} ${b.height.s()}\">")
        if (defs.isNotEmpty()) append("<defs>").append(defs).append("</defs>")
        append(body)
        append("</svg>")
    }
    return svg.encodeToByteArray()
}
