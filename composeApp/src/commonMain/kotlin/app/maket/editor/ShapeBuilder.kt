// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathIterator
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.PathSegment
import app.maket.model.Fill
import app.maket.model.ImageScale
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Pt
import app.maket.model.Seg
import app.maket.model.byId
import app.maket.model.center
import app.maket.model.newId
import app.maket.model.normalizedPath
import app.maket.model.removeWithDescendants
import app.maket.model.rotatePoint
import app.maket.model.topLevelOf
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.tr
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

// ======================================================================= helpers

/** Outline of a node in world space with its rotation applied. */
fun Node.worldPath(): Path {
    val p = outline()
    if (rotation != 0f) {
        val c = center()
        val m = Matrix()
        m.translate(c.x, c.y)
        m.rotateZ(rotation)
        m.translate(-c.x, -c.y)
        p.transform(m)
    }
    return p
}

/** Flattens a path into polygons (curves approximated by their control polygon end points). */
fun Path.toPolygons(): List<List<Offset>> {
    val out = mutableListOf<List<Offset>>()
    var cur = mutableListOf<Offset>()
    val it = iterator(PathIterator.ConicEvaluation.AsQuadratics, 0.5f)
    while (it.hasNext()) {
        val s = it.next()
        val q = s.points
        when (s.type) {
            PathSegment.Type.Move -> {
                if (cur.size > 2) out += cur
                cur = mutableListOf(Offset(q[0], q[1]))
            }
            PathSegment.Type.Line -> cur += Offset(q[2], q[3])
            PathSegment.Type.Quadratic -> {
                val a = Offset(q[0], q[1]); val c = Offset(q[2], q[3]); val b = Offset(q[4], q[5])
                for (i in 1..6) { val t = i / 6f; cur += a * ((1 - t) * (1 - t)) + c * (2 * (1 - t) * t) + b * (t * t) }
            }
            PathSegment.Type.Cubic -> {
                val a = Offset(q[0], q[1]); val c1 = Offset(q[2], q[3]); val c2 = Offset(q[4], q[5]); val b = Offset(q[6], q[7])
                for (i in 1..8) {
                    val t = i / 8f; val u = 1 - t
                    cur += a * (u * u * u) + c1 * (3 * u * u * t) + c2 * (3 * u * t * t) + b * (t * t * t)
                }
            }
            PathSegment.Type.Close -> { if (cur.size > 2) out += cur; cur = mutableListOf() }
            else -> {}
        }
    }
    if (cur.size > 2) out += cur
    return out
}

/** Even-odd point in polygon set. */
fun List<List<Offset>>.containsPoint(p: Offset): Boolean {
    var inside = false
    for (poly in this) {
        var j = poly.size - 1
        for (i in poly.indices) {
            val a = poly[i]; val b = poly[j]
            if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) inside = !inside
            j = i
        }
    }
    return inside
}

fun Path.toSegs(origin: Offset): List<Seg> {
    val segs = mutableListOf<Seg>()
    // (a loose tolerance turns a small circle into a soft square)
    val it = iterator(PathIterator.ConicEvaluation.AsQuadratics, 0.01f)
    while (it.hasNext()) {
        val s = it.next()
        val q = s.points
        fun x(i: Int) = q[i] - origin.x
        fun y(i: Int) = q[i] - origin.y
        when (s.type) {
            PathSegment.Type.Move -> segs += Seg(0, listOf(x(0), y(1)))
            PathSegment.Type.Line -> segs += Seg(1, listOf(x(2), y(3)))
            PathSegment.Type.Quadratic -> segs += Seg(2, listOf(x(2), y(3), x(4), y(5)))
            PathSegment.Type.Cubic -> segs += Seg(3, listOf(x(2), y(3), x(4), y(5), x(6), y(7)))
            PathSegment.Type.Close -> segs += Seg(4)
            else -> {}
        }
    }
    return segs
}

private fun op(a: Path, b: Path, o: PathOperation): Path = Path().also { it.op(a, b, o) }

private fun Path.meaningful(): Boolean {
    val b = getBounds()
    return !b.isEmpty && b.width > 0.75f && b.height > 0.75f && toPolygons().isNotEmpty()
}

// ======================================================================= shape builder

class Region(val path: Path, val source: Node) {
    val polys: List<List<Offset>> = path.toPolygons()
    val bounds: Rect = path.getBounds()
}

class ShapeBuilderSession(
    val regions: List<Region>,
    val selected: Set<Int> = emptySet(),
    val removed: Set<Int> = emptySet(),
    val merged: List<Set<Int>> = emptyList(),
    val sourceIds: Set<String>,
)

/** Splits [shape] by an open polyline: returns the parts on both sides (or the shape itself). */
private fun splitByPolyline(shape: Path, pts: List<Offset>): List<Path> {
    if (pts.size < 2) return listOf(shape)
    val L = 100000f
    val d0 = (pts[1] - pts[0]).let { it / max(0.0001f, it.getDistance()) }
    val dn = (pts.last() - pts[pts.size - 2]).let { it / max(0.0001f, it.getDistance()) }
    val start = pts.first() - d0 * L
    val end = pts.last() + dn * L
    val n0 = Offset(-d0.y, d0.x)
    val nn = Offset(-dn.y, dn.x)
    val half = Path().apply {
        moveTo(start.x, start.y)
        pts.forEach { lineTo(it.x, it.y) }
        lineTo(end.x, end.y)
        val e2 = end + nn * L
        val s2 = start + n0 * L
        lineTo(e2.x, e2.y)
        lineTo(s2.x, s2.y)
        close()
    }
    val a = op(shape, half, PathOperation.Intersect)
    val b = op(shape, half, PathOperation.Difference)
    return if (a.meaningful() && b.meaningful()) listOf(a, b) else listOf(shape)
}

fun EditorState.startShapeBuilder() {
    val map = nodeMap
    val sel = map.topLevelOf(selection).mapNotNull { map[it] }
    val shapes = sel.filter { it.type != NodeType.LINE && it.type != NodeType.GROUP && it.type != NodeType.TEXT && !(it.type == NodeType.PATH && !it.closed && it.segs.isEmpty()) }
    val cutters = sel.filter { it.type == NodeType.LINE || (it.type == NodeType.PATH && !it.closed && it.segs.isEmpty()) }
    if (shapes.isEmpty() || sel.size < 2) {
        toast(tr("Select overlapping shapes or a shape and a line", "Выберите пересекающиеся фигуры или фигуру и линию"))
        Haptics.play(Haptic.REJECT)
        return
    }
    // 1. Partition overlapping shapes into atomic regions
    var regions = mutableListOf<Pair<Path, Node>>()
    for (s in shapes) {
        val sp = s.worldPath()
        val next = mutableListOf<Pair<Path, Node>>()
        var rest = sp
        for ((r, src) in regions) {
            val inter = op(r, sp, PathOperation.Intersect)
            val diff = op(r, sp, PathOperation.Difference)
            if (inter.meaningful()) next += inter to s
            if (diff.meaningful()) next += diff to src
            rest = op(rest, r, PathOperation.Difference)
        }
        if (rest.meaningful()) next += rest to s
        regions = next
    }
    // 2. Cut regions with lines / open paths
    for (c in cutters) {
        val cc = c.center()
        val pts = c.points.map { rotatePoint(Offset(c.x + it.x, c.y + it.y), cc, c.rotation) }
        regions = regions.flatMap { (r, src) -> splitByPolyline(r, pts).map { it to src } }.toMutableList()
    }
    if (regions.size < 2) {
        toast(tr("Nothing to split here — shapes must overlap or be crossed by a line", "Нечего делить — фигуры должны пересекаться или пересекаться линией"))
        return
    }
    shapeBuilder = ShapeBuilderSession(regions.map { Region(it.first, it.second) }, sourceIds = sel.map { it.id }.toSet())
    tool = Tool.SELECT
    Haptics.play(Haptic.CONFIRM)
}

fun EditorState.shapeBuilderTap(world: Offset) {
    val sb = shapeBuilder ?: return
    // Smallest region under the finger wins (inner pieces before outer ones)
    val idx = sb.regions.indices
        .filter { it !in sb.removed && sb.regions[it].polys.containsPoint(world) }
        .minByOrNull { sb.regions[it].bounds.width * sb.regions[it].bounds.height } ?: return
    val sel = if (idx in sb.selected) sb.selected - idx else sb.selected + idx
    shapeBuilder = ShapeBuilderSession(sb.regions, sel, sb.removed, sb.merged, sb.sourceIds)
    Haptics.play(Haptic.TICK)
}

fun EditorState.shapeBuilderRemove() {
    val sb = shapeBuilder ?: return
    if (sb.selected.isEmpty()) return
    shapeBuilder = ShapeBuilderSession(sb.regions, emptySet(), sb.removed + sb.selected, sb.merged.map { it - sb.selected }.filter { it.isNotEmpty() }, sb.sourceIds)
    Haptics.play(Haptic.CONFIRM)
}

fun EditorState.shapeBuilderMerge() {
    val sb = shapeBuilder ?: return
    if (sb.selected.size < 2) return
    val groups = sb.merged.filter { g -> g.none { it in sb.selected } }.toMutableList()
    val joined = sb.selected + sb.merged.filter { g -> g.any { it in sb.selected } }.flatten()
    groups += joined
    shapeBuilder = ShapeBuilderSession(sb.regions, emptySet(), sb.removed, groups, sb.sourceIds)
    Haptics.play(Haptic.CONFIRM)
}

fun EditorState.shapeBuilderCancel() {
    shapeBuilder = null
}

/** Turns the remaining regions into vector layers and removes the source shapes and lines. */
fun EditorState.shapeBuilderApply() {
    val sb = shapeBuilder ?: return
    shapeBuilder = null
    val alive = sb.regions.indices.filter { it !in sb.removed }
    if (alive.isEmpty()) {
        commit(nodes.removeWithDescendants(sb.sourceIds))
        selection = emptySet()
        return
    }
    // Groups: explicit merges, then — like the video — all untouched pieces of the same source shape join back together
    val groups = mutableListOf<Set<Int>>()
    val used = mutableSetOf<Int>()
    sb.merged.forEach { g -> val gg = g.filter { it in alive }.toSet(); if (gg.isNotEmpty()) { groups += gg; used += gg } }
    alive.filter { it !in used }.groupBy { sb.regions[it].source.id }.values.forEach { groups += it.toSet() }
    val first = nodes.first { it.id in sb.sourceIds }
    val created = mutableListOf<Node>()
    groups.forEachIndexed { i, g ->
        var p = sb.regions[g.first()].path
        g.drop(1).forEach { p = op(p, sb.regions[it].path, PathOperation.Union) }
        val b = p.getBounds()
        val src = sb.regions[g.first()].source
        created += Node(
            id = newId(), type = NodeType.PATH, name = tr("Shape", "Фигура") + " ${i + 1}", parentId = first.parentId,
            x = b.left, y = b.top, w = b.width, h = b.height,
            segs = p.toSegs(Offset(b.left, b.top)), closed = true, evenOdd = p.fillType == PathFillType.EvenOdd,
            fills = src.fills.ifEmpty { listOf(Fill(0xFFD9D9D9)) }, strokes = src.strokes, shadow = src.shadow, effects = src.effects, opacity = src.opacity,
        )
    }
    val topIdx = nodes.indexOfLast { it.id in sb.sourceIds }
    val list = nodes.toMutableList()
    list.addAll(topIdx + 1, created)
    commit(list.removeWithDescendants(sb.sourceIds))
    selection = created.map { it.id }.toSet()
    Haptics.play(Haptic.CONFIRM)
}

// ======================================================================= images

fun EditorState.setImageScale(mode: ImageScale) {
    val n = selectedNodes.singleOrNull()?.takeIf { it.type == NodeType.IMAGE } ?: return
    var nn = n.copy(imageScale = mode)
    if (mode == ImageScale.CROP) {
        val bmp = imageCache.get(n.imageId, document.images)
        if (bmp != null) {
            val k = max(n.w / bmp.width, n.h / bmp.height)
            val w = bmp.width * k
            val h = bmp.height * k
            nn = nn.copy(imgX = (n.w - w) / 2f, imgY = (n.h - h) / 2f, imgW = w, imgH = h)
        }
    }
    commit(nodes.map { if (it.id == n.id) nn else it })
}

/** Resets the layer to the picture's own proportions. */
fun EditorState.resetImageSize() {
    val n = selectedNodes.singleOrNull()?.takeIf { it.type == NodeType.IMAGE } ?: return
    val bmp = imageCache.get(n.imageId, document.images) ?: return
    val k = min(n.w / bmp.width, n.h / bmp.height).let { if (it <= 0f) 1f else it }
    val w = bmp.width * k
    val h = bmp.height * k
    commit(nodes.map { if (it.id == n.id) it.copy(w = w, h = h, imgX = 0f, imgY = 0f, imgW = w, imgH = h) else it })
}

// Test hooks (no UI / haptics side effects needed)
fun EditorState.startShapeBuilderForTest() = startShapeBuilder()
fun EditorState.shapeBuilderTapForTest(world: Offset) = shapeBuilderTap(world)
