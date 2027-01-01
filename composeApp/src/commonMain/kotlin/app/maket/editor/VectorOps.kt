// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import app.maket.model.unionBounds
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.center
import app.maket.model.bounds
import app.maket.model.descendantIds
import app.maket.model.newId
import app.maket.model.removeWithDescendants
import app.maket.model.topLevelOf
import app.maket.platform.strokeOutline
import app.maket.platform.textRunPath
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.tr

/** Rotation and mirroring of a layer, as a matrix around its centre (identity when it has neither). */
internal fun Node.ownTransform(): Matrix? {
    if (rotation == 0f && !flipX && !flipY) return null
    val c = center()
    return Matrix().apply {
        translate(c.x, c.y)
        if (rotation != 0f) rotateZ(rotation)
        if (flipX || flipY) scale(if (flipX) -1f else 1f, if (flipY) -1f else 1f)
        translate(-c.x, -c.y)
    }
}

/** Real glyph outlines of a text layer, laid out exactly like on the canvas (lines, alignment, case, spacing). */
fun EditorState.textOutline(n: Node): Path? = measurer?.let { textShape(n, it) }

/** The letters of a text as one shape, on the page. */
internal fun textShape(n: Node, m: androidx.compose.ui.text.TextMeasurer): Path? {
    val layout = m.layoutNode(n)
    val text = n.displayText()
    val family = FontRegistry.family(n.fontFamily, n.fontSize) ?: n.font.family()
    val out = Path()
    var any = false
    for (i in 0 until layout.lineCount) {
        val s = layout.getLineStart(i)
        val e = layout.getLineEnd(i, visibleEnd = true).coerceAtMost(text.length)
        if (e <= s) continue
        val line = text.substring(s, e)
        if (line.isBlank()) continue
        val run = textRunPath(line, family, n.fontWeight, n.italic, n.fontSize, n.letterSpacing) ?: return null
        out.addPath(run, Offset(n.x + layout.getLineLeft(i), n.y - layout.slack(n) + layout.getLineBaseline(i)))
        any = true
    }
    if (!any) return null
    n.ownTransform()?.let { out.transform(it) }
    return out
}

/** World-space outline of one layer's own shape (text → glyphs). Null for things with no shape (images, empty containers). */
private fun EditorState.shapeOf(n: Node): Path? = when (n.type) {
    NodeType.TEXT -> textOutline(n)
    NodeType.IMAGE, NodeType.GROUP -> null
    else -> n.outline().also { p -> n.ownTransform()?.let { p.transform(it) } }
}

private fun vectorNode(path: Path, like: Node, name: String, parentId: String?, closed: Boolean = true): Node? {
    val b = path.getBounds()
    if (b.isEmpty && b.width <= 0f && b.height <= 0f) return null
    val segs = path.toSegs(Offset(b.left, b.top))
    if (segs.size < 2) return null
    return Node(
        id = newId(), type = NodeType.PATH, name = name, parentId = parentId,
        x = b.left, y = b.top, w = b.width.coerceAtLeast(0.01f), h = b.height.coerceAtLeast(0.01f),
        segs = segs, closed = closed,
        fills = like.fills, strokes = like.strokes, effects = like.effects, shadow = like.shadow,
        opacity = like.opacity, blend = like.blend, visible = like.visible,
    )
}

/** Turns the selected texts into vectors with the same look (Figma "Outline text"). */
fun EditorState.textToVector() = atRest {
    val texts = selectedNodes.filter { it.type == NodeType.TEXT }
    if (texts.isEmpty()) return
    var list = nodes
    val made = mutableListOf<String>()
    var failed = false
    for (t in texts) {
        val p = textOutline(t)
        val v = p?.let { vectorNode(it, t, t.name, t.parentId) }
        if (v == null) { failed = true; continue }
        val idx = list.indexOfFirst { it.id == t.id }
        list = list.toMutableList().also { it[idx] = v }
        made += v.id
    }
    if (made.isEmpty()) {
        toast(tr("Couldn’t outline this font", "Не удалось получить контуры этого шрифта"))
        Haptics.play(Haptic.REJECT)
        return
    }
    commit(list)
    selection = made.toSet()
    Haptics.play(Haptic.CONFIRM)
    toast(if (failed) tr("Some texts couldn’t be outlined", "Часть текстов не удалось перевести") else tr("Text is now a vector", "Текст переведён в вектор"))
}

/**
 * Figma's Flatten: every shape in the selection (texts, frames and groups included) becomes one vector layer
 * that keeps the paths as they are — no boolean merge — with the look of the top-most shape.
 */
fun EditorState.flatten() = atRest {
    // Texts alone: the same as "Text to vector" — each text becomes its own vector, look kept
    if (selectedNodes.isNotEmpty() && selectedNodes.all { it.type == NodeType.TEXT }) { textToVector(); return }
    val map = nodeMap
    val roots = map.topLevelOf(selection).mapNotNull { map[it] }
    if (roots.isEmpty()) return
    // Leaves in paint order (bottom to top), looking through containers
    val rootIds = roots.map { it.id }.toSet()
    val inside = mutableSetOf<String>()
    roots.forEach { inside += it.id; inside += nodes.descendantIds(it.id) }
    val leaves = nodes.filter { it.id in inside && it.visible && it.type != NodeType.GROUP }
    // Shapes that look the same merge into one vector. When the selection mixes looks (white text on a dark frame),
    // each look becomes its own vector inside one group, so nothing changes colour — Figma would paint it all one colour.
    data class Bucket(val look: Node, val path: Path, var closed: Boolean)
    val buckets = mutableListOf<Bucket>()
    for (n in leaves) {
        if (n.type == NodeType.FRAME && n.fills.none { it.visible } && n.strokes.none { it.visible }) continue
        val p = shapeOf(n) ?: continue
        val key = Triple(n.fills, n.strokes, n.effects)
        val last = buckets.lastOrNull()
        val open = (n.type == NodeType.LINE) || (n.type == NodeType.PATH && !n.closed && n.segs.isEmpty())
        // Only neighbours in the stack merge, so the stacking order stays right
        if (last != null && Triple(last.look.fills, last.look.strokes, last.look.effects) == key) {
            last.path.addPath(p)
            if (open) last.closed = false
        } else buckets += Bucket(n, Path().also { it.addPath(p) }, !open)
    }
    val first = roots.first()
    val name = if (roots.size == 1) first.name else tr("Vector", "Вектор")
    val made: List<Node> = if (buckets.size <= 1) {
        listOfNotNull(buckets.firstOrNull()?.let { vectorNode(it.path, it.look, name, first.parentId, closed = it.closed) })
    } else {
        val gid = newId()
        val parts = buckets.mapNotNull { vectorNode(it.path, it.look, it.look.name, gid, closed = it.closed) }
        if (parts.isEmpty()) emptyList()
        else listOf(Node(id = gid, type = NodeType.GROUP, name = name, parentId = first.parentId, x = first.x, y = first.y, w = first.w, h = first.h)) + parts
    }
    val v = made.firstOrNull()
    if (v == null) {
        toast(tr("Nothing to flatten", "Нечего объединять в вектор"))
        Haptics.play(Haptic.REJECT)
        return
    }
    // Take the place of the top-most selected layer in the stack
    val top = nodes.indexOfLast { it.id in rootIds }
    val before = nodes.take(top + 1).count { it.id in inside }
    var list = nodes.removeWithDescendants(rootIds)
    val at = (top + 1 - before).coerceIn(0, list.size)
    list = list.toMutableList().also { it.addAll(at, made) }
    commit(list)
    selection = setOf(v.id)
    Haptics.play(Haptic.CONFIRM)
    toast(if (made.size == 1) tr("Flattened into one vector", "Объединено в один вектор") else tr("Flattened, colours kept", "Переведено в векторы, цвета сохранены"))
}

/**
 * Figma's "Outline stroke": the stroke becomes a filled vector of its own (keeping inside / outside alignment).
 * A layer with a fill keeps it, and both land in a group.
 */
fun EditorState.outlineStroke() = atRest {
    val targets = selectedNodes.filter { n -> n.strokes.any { it.visible && it.width > 0f } && n.type != NodeType.GROUP }
    if (targets.isEmpty()) {
        toast(tr("Select a layer with a stroke", "Выберите слой с обводкой"))
        Haptics.play(Haptic.REJECT)
        return
    }
    var list = nodes
    val result = mutableSetOf<String>()
    for (n0 in targets) {
        // (the layer it stands in may have changed places since)
        val n = list.firstOrNull { it.id == n0.id } ?: continue
        val s = n.strokes.last { it.visible && it.width > 0f }
        val open = n.type == NodeType.LINE || (n.type == NodeType.PATH && !n.closed && n.segs.isEmpty())
        val shape = shapeOf(n) ?: continue
        val inOut = !open && s.align != 0
        val ring = strokeOutline(shape, if (inOut) s.width * 2f else s.width, s.effectiveCap(open), s.effectiveJoin(open)) ?: continue
        val outline = when {
            !open && s.align == 1 -> Path().also { it.op(ring, shape, PathOperation.Intersect) }
            !open && s.align == 2 -> Path().also { it.op(ring, shape, PathOperation.Difference) }
            // Union cleans up the overlaps a stroke makes at sharp turns
            else -> Path().also { it.op(ring, Path(), PathOperation.Union) }
        }
        val paint = s.paint?.takeIf { it.type != app.maket.model.FillType.SOLID } ?: app.maket.model.Fill(s.color)
        val strokeNode = vectorNode(outline, n.copy(fills = listOf(paint), strokes = emptyList(), effects = emptyList()), tr("Stroke", "Обводка"), n.parentId) ?: continue
        // (a frame with layers in it stays, too: they need it)
        val keepsFill = !open && n.fills.any { it.visible } || list.any { it.parentId == n.id }
        val idx = list.indexOfFirst { it.id == n.id }
        val mutable = list.toMutableList()
        if (keepsFill) {
            val gid = newId()
            val g = Node(id = gid, type = NodeType.GROUP, name = n.name, parentId = n.parentId, x = n.x, y = n.y, w = n.w, h = n.h, effects = n.effects, opacity = n.opacity)
            mutable[idx] = n.copy(parentId = gid, strokes = n.strokes - s, effects = emptyList(), opacity = 1f)
            mutable.add(idx, g)
            mutable.add(idx + 2, strokeNode.copy(parentId = gid))
            result += gid
        } else {
            mutable[idx] = strokeNode.copy(name = n.name, effects = n.effects, opacity = n.opacity)
            result += strokeNode.id
        }
        list = mutable
    }
    if (result.isEmpty()) {
        toast(tr("Couldn’t outline this stroke", "Не удалось перевести обводку"))
        return
    }
    commit(list)
    selection = result
    Haptics.play(Haptic.CONFIRM)
    toast(tr("Stroke is now a shape", "Обводка стала фигурой"))
}

// ---------------------------------------------------------------- skew & perspective (the "Skew" plugin, built in)

/** Settings of the distort panel; the geometry is always rebuilt from [base], so sliders can go back and forth. */
class DistortSession(val ids: Set<String>, val base: List<Node>) {
    // Observed, so the panel's numbers always show what the shapes have
    var skewX by androidx.compose.runtime.mutableFloatStateOf(0f)
    var skewY by androidx.compose.runtime.mutableFloatStateOf(0f)
    var perspH by androidx.compose.runtime.mutableFloatStateOf(0f)
    var perspV by androidx.compose.runtime.mutableFloatStateOf(0f)
    /** A preset's linear part (isometric faces), applied before the sliders: a, b, c, d of [[a c][b d]]. */
    var preset by androidx.compose.runtime.mutableStateOf(floatArrayOf(1f, 0f, 0f, 1f))
    /** The layers as this session last left them; any other edit since starts a fresh session. */
    var last: List<Node>? = null
    /** Free distort by points: the box's corners dragged anywhere (TL, TR, BR, BL, world); null = sliders. */
    var quad by androidx.compose.runtime.mutableStateOf<Array<Offset>?>(null)
    /** The starting box (world). */
    var box: Rect = Rect.Zero
}

/** The projective map taking the unit square's corners (0,0) (1,0) (1,1) (0,1) to [q]: a perspective, exactly. */
private fun squareToQuad(q: Array<Offset>): (Float, Float) -> Offset {
    val (x0, y0) = q[0].x to q[0].y
    val (x1, y1) = q[1].x to q[1].y
    val (x2, y2) = q[2].x to q[2].y
    val (x3, y3) = q[3].x to q[3].y
    val dx1 = x1 - x2; val dx2 = x3 - x2; val dx3 = x0 - x1 + x2 - x3
    val dy1 = y1 - y2; val dy2 = y3 - y2; val dy3 = y0 - y1 + y2 - y3
    val den = dx1 * dy2 - dx2 * dy1
    val g = if (kotlin.math.abs(den) < 1e-6f) 0f else (dx3 * dy2 - dx2 * dy3) / den
    val h = if (kotlin.math.abs(den) < 1e-6f) 0f else (dx1 * dy3 - dx3 * dy1) / den
    val a = x1 - x0 + g * x1; val b = x3 - x0 + h * x3; val c = x0
    val d = y1 - y0 + g * y1; val e = y3 - y0 + h * y3; val f = y0
    return { u, v ->
        val w = (g * u + h * v + 1f).let { if (kotlin.math.abs(it) < 1e-4f) 1e-4f else it }
        Offset((a * u + b * v + c) / w, (d * u + e * v + f) / w)
    }
}

/** Free distort is on for the current selection (points mode of the Skew panel). */
fun EditorState.distortPoints(): Array<Offset>? =
    // Only while the layers are as the session left them: an undo, a move or any other edit puts the points away
    distort?.takeIf { it.ids == selection && it.quad != null && (it.last == null || it.last === nodes) }?.quad

/** Which distort point is under [screen]: 0..3 corners, 4..7 sides (top, right, bottom, left); -1 none. */
fun EditorState.distortHandleAt(screen: Offset, touch: Boolean): Int {
    val q = distortPoints() ?: return -1
    val r = (if (touch) 22f else 9f) * density
    val pts = q.toList() + (0 until 4).map { (q[it] + q[(it + 1) % 4]) / 2f }
    var best = -1
    var bd = r
    pts.forEachIndexed { i, p -> val d = (toScreen(p) - screen).getDistance(); if (d < bd) { bd = d; best = i } }
    return best
}

private var distortGrab: Array<Offset>? = null

fun EditorState.beginDistortDrag() { distortGrab = distortPoints()?.copyOf() }

/** Drags point [i] (a corner, or a whole side by its middle) to [world], with magnets; rebuilds the shapes. */
fun EditorState.dragDistortPoint(i: Int, start: Offset, world: Offset) {
    val s = distort ?: return
    val q0 = distortGrab ?: return
    val q = q0.copyOf()
    if (i < 4) {
        // A corner lands on what it is near (other layers' edges, centres), like any point
        q[i] = snapPoint(q0[i] + (world - start), null, s.ids + s.ids.flatMap { s.base.descendantIds(it) })
    } else {
        val k = i - 4
        val mid = (q0[k] + q0[(k + 1) % 4]) / 2f
        val to = snapPoint(mid + (world - start), null, s.ids + s.ids.flatMap { s.base.descendantIds(it) })
        val d = to - mid
        q[k] = q0[k] + d
        q[(k + 1) % 4] = q0[(k + 1) % 4] + d
    }
    s.quad = q
    applyDistort(s)
}

fun EditorState.endDistortDrag() {
    distortGrab = null
    guides = emptyList()
}

/** Turns points mode on (the box's corners as they are now) or off. */
fun EditorState.setDistortPoints(on: Boolean) {
    val s = distortSession()
    if (on) {
        s.skewX = 0f; s.skewY = 0f; s.perspH = 0f; s.perspV = 0f; s.preset = floatArrayOf(1f, 0f, 0f, 1f)
        val map = s.base.associateBy { it.id }
        val roots = map.topLevelOf(s.ids).mapNotNull { map[it] }
        val b = unionBounds(roots) ?: return
        s.box = b
        s.quad = arrayOf(b.topLeft, b.topRight, b.bottomRight, b.bottomLeft)
        applyDistort(s)
    } else {
        s.quad = null
        applyDistort(s)
    }
}

private fun Path.mapped(f: (Offset) -> Offset): Path {
    val segs = toSegs(Offset.Zero)
    val out = Path()
    for (s in segs) {
        val p = s.p.toList().chunked(2).map { f(Offset(it[0], it[1])) }
        when (s.k) {
            0 -> out.moveTo(p[0].x, p[0].y)
            1 -> out.lineTo(p[0].x, p[0].y)
            2 -> out.quadraticTo(p[0].x, p[0].y, p[1].x, p[1].y)
            3 -> out.cubicTo(p[0].x, p[0].y, p[1].x, p[1].y, p[2].x, p[2].y)
            4 -> out.close()
        }
    }
    out.fillType = fillType
    return out
}

fun EditorState.distortSession(): DistortSession {
    val cur = distort
    if (cur != null && cur.ids == selection && (cur.last == null || cur.last === nodes)) return cur
    return DistortSession(selection, nodes).also { distort = it }
}

/** Rebuilds the selection from the session's starting shapes with the current skew / perspective. */
fun EditorState.applyDistort(s: DistortSession) {
    val map = s.base.associateBy { it.id }
    val roots = map.topLevelOf(s.ids).mapNotNull { map[it] }
    if (roots.isEmpty()) return
    val inside = mutableSetOf<String>()
    roots.forEach { inside += it.id; inside += s.base.descendantIds(it.id) }
    var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
    roots.forEach { n -> val bb = n.bounds(); l = minOf(l, bb.left); t = minOf(t, bb.top); r = maxOf(r, bb.right); b = maxOf(b, bb.bottom) }
    val w = (r - l).coerceAtLeast(1f)
    val h = (b - t).coerceAtLeast(1f)
    val c = Offset((l + r) / 2f, (t + b) / 2f)
    val tx = kotlin.math.tan(s.skewX * kotlin.math.PI.toFloat() / 180f)
    val ty = kotlin.math.tan(s.skewY * kotlin.math.PI.toFloat() / 180f)
    val m = s.preset
    val quad = s.quad
    val proj = quad?.let { squareToQuad(it) }
    val bx = s.box
    fun f(p: Offset): Offset {
        if (proj != null && bx.width > 0f && bx.height > 0f) return proj((p.x - bx.left) / bx.width, (p.y - bx.top) / bx.height)
        var x = p.x - c.x
        var y = p.y - c.y
        // Perspective: one side shrinks towards the middle line, like a plane turning away
        if (s.perspH != 0f) y *= (1f - s.perspH * ((x / w) + 0.5f)).coerceAtLeast(0.02f)
        if (s.perspV != 0f) x *= (1f - s.perspV * ((y / h) + 0.5f)).coerceAtLeast(0.02f)
        val px = m[0] * x + m[2] * y
        val py = m[1] * x + m[3] * y
        x = px + tx * py
        y = py + ty * px
        return Offset(c.x + x, c.y + y)
    }
    val out = mutableListOf<Node>()
    for (n in s.base) {
        if (n.id !in inside) { out += n; continue }
        when (n.type) {
            NodeType.GROUP -> out += n
            NodeType.IMAGE -> {
                // Pictures can't bend: they move with their centre (a photo inside a shape bends with it as an image fill)
                val nc = f(n.center())
                out += n.copy(x = nc.x - n.w / 2f, y = nc.y - n.h / 2f)
            }
            NodeType.FRAME -> {
                // A frame turns into a group holding its own background as a vector
                out += n.copy(type = NodeType.GROUP, fills = emptyList(), strokes = emptyList(), clip = false, layout = null)
                if (n.fills.any { it.visible } || n.strokes.any { it.visible }) {
                    val p = n.outline().also { o -> n.rotationMatrixOrNull()?.let { o.transform(it) } }.mapped(::f)
                    vectorNodePublic(p, n, n.name, n.id)?.let { out += it.copy(id = n.id + "-bg", effects = n.effects) }
                }
            }
            else -> {
                val shape = if (n.type == NodeType.TEXT) textOutline(n) else n.outline().also { o -> n.rotationMatrixOrNull()?.let { o.transform(it) } }
                val v = shape?.mapped(::f)?.let { vectorNodePublic(it, n, n.name, n.parentId) }
                out += v?.copy(id = n.id) ?: n
            }
        }
    }
    commitCoalesced("distort", out)
    s.last = nodes
}

fun EditorState.resetDistort() {
    val s = distort ?: return
    s.skewX = 0f; s.skewY = 0f; s.perspH = 0f; s.perspV = 0f; s.preset = floatArrayOf(1f, 0f, 0f, 1f)
    val hadPoints = s.quad != null
    commit(s.base)
    distort = DistortSession(s.ids, nodes)
    if (hadPoints) setDistortPoints(true)
}

private fun Node.rotationMatrixOrNull(): Matrix? {
    if (rotation == 0f && !flipX && !flipY) return null
    val c = center()
    return Matrix().apply {
        translate(c.x, c.y)
        if (rotation != 0f) rotateZ(rotation)
        if (flipX || flipY) scale(if (flipX) -1f else 1f, if (flipY) -1f else 1f)
        translate(-c.x, -c.y)
    }
}

private fun vectorNodePublic(path: Path, like: Node, name: String, parentId: String?): Node? {
    val b = path.getBounds()
    if (b.width <= 0f && b.height <= 0f) return null
    val segs = path.toSegs(Offset(b.left, b.top))
    if (segs.size < 2) return null
    return Node(
        id = newId(), type = NodeType.PATH, name = name, parentId = parentId,
        x = b.left, y = b.top, w = b.width.coerceAtLeast(0.01f), h = b.height.coerceAtLeast(0.01f),
        segs = segs, closed = segs.any { it.k == 4 }, evenOdd = path.fillType == androidx.compose.ui.graphics.PathFillType.EvenOdd,
        fills = if (like.type == NodeType.LINE || (like.type == NodeType.PATH && !like.closed && like.segs.isEmpty())) emptyList() else like.fills,
        strokes = like.strokes, effects = like.effects, shadow = like.shadow,
        opacity = like.opacity, blend = like.blend, visible = like.visible,
    )
}
