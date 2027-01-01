// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Pt
import app.maket.model.Seg
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import app.maket.model.StrokeStyle
import app.maket.model.center
import app.maket.model.newId
import app.maket.model.normalizedPath
import app.maket.model.removeWithDescendants
import app.maket.model.rotatePoint
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.tr

/** What is under the finger while editing vector points. */
sealed interface VHit {
    data class Point(val i: Int) : VHit
    data class Handle(val i: Int, val out: Boolean) : VHit
    data class Mid(val after: Int) : VHit
    /** The side between point [after] and the next one. */
    data class Edge(val after: Int) : VHit
}

fun Node.worldPoints(): List<Offset> {
    val c = center()
    return points.map { rotatePoint(Offset(x + it.x, y + it.y), c, rotation) }
}

fun Node.worldHandle(i: Int, out: Boolean): Offset {
    val p = points[i]
    val c = center()
    val l = if (out) Offset(x + p.x + p.ox, y + p.y + p.oy) else Offset(x + p.x + p.ix, y + p.y + p.iy)
    return rotatePoint(l, c, rotation)
}

/** World → local coordinates of the node's own (unrotated) box. */
fun Node.toLocal(world: Offset): Offset {
    val l = rotatePoint(world, center(), -rotation)
    return Offset(l.x - x, l.y - y)
}

/** Replaces the points (local to the old box) and re-fits the box without visually moving anything. */
private fun Node.withPoints(pts: List<Pt>): Node {
    if (pts.isEmpty()) return copy(points = pts)
    val intended = rotatePoint(Offset(x + pts[0].x, y + pts[0].y), center(), rotation)
    var nn = copy(points = pts).normalizedPath()
    if (rotation != 0f) {
        val actual = rotatePoint(Offset(nn.x + nn.points[0].x, nn.y + nn.points[0].y), nn.center(), nn.rotation)
        nn = nn.copy(x = nn.x + intended.x - actual.x, y = nn.y + intended.y - actual.y)
    }
    return nn
}

fun Node.isPointEditable() = (type == NodeType.PATH || type == NodeType.LINE) && segs.isEmpty() && points.isNotEmpty()

/** Splits vector data into its contours (each starts with a move). */
fun List<Seg>.contours(): List<List<Seg>> {
    val out = mutableListOf<MutableList<Seg>>()
    forEach { sg -> if (sg.k == 0 || out.isEmpty()) out += mutableListOf<Seg>(); out.last() += sg }
    return out.filter { c -> c.count { it.k in 1..3 } >= 1 }
}

/** One contour of vector data → editable points with real bezier handles. Null if it can't be expressed. */
fun List<Seg>.toEditablePoints(): Pair<List<Pt>, Boolean>? {
    val pts = mutableListOf<Pt>()
    var closed = false
    for (sg in this) {
        val p = sg.p
        when (sg.k) {
            0 -> { if (pts.isNotEmpty()) return null; pts += Pt(p[0], p[1]) }
            1 -> pts += Pt(p[0], p[1])
            2 -> {
                // Quadratic → cubic: control points two-thirds of the way to the quad's control
                val a = pts.lastOrNull() ?: return null
                val c1x = a.x + 2f / 3f * (p[0] - a.x); val c1y = a.y + 2f / 3f * (p[1] - a.y)
                val c2x = p[2] + 2f / 3f * (p[0] - p[2]); val c2y = p[3] + 2f / 3f * (p[1] - p[3])
                pts[pts.lastIndex] = a.copy(ox = c1x - a.x, oy = c1y - a.y)
                pts += Pt(p[2], p[3], ix = c2x - p[2], iy = c2y - p[3])
            }
            3 -> {
                val a = pts.lastOrNull() ?: return null
                pts[pts.lastIndex] = a.copy(ox = p[0] - a.x, oy = p[1] - a.y)
                pts += Pt(p[4], p[5], ix = p[2] - p[4], iy = p[3] - p[5])
            }
            4 -> closed = true
        }
    }
    if (pts.size < 2) return null
    // A closing segment that lands on the start: merge the two ends into one point
    if (pts.size > 2) {
        val f = pts.first(); val l = pts.last()
        if (abs(f.x - l.x) < 0.01f && abs(f.y - l.y) < 0.01f) {
            closed = true
            pts[0] = f.copy(ix = l.ix, iy = l.iy)
            pts.removeAt(pts.lastIndex)
        }
    }
    // Smooth where the handles line up, independent otherwise, corner without handles
    val withModes = pts.map { q ->
        val has = q.ix != 0f || q.iy != 0f || q.ox != 0f || q.oy != 0f
        if (!has) q.copy(m = 0)
        else {
            val cross = q.ix * q.oy - q.iy * q.ox
            val dot = q.ix * q.ox + q.iy * q.oy
            val li = kotlin.math.hypot(q.ix, q.iy); val lo = kotlin.math.hypot(q.ox, q.oy)
            val aligned = li > 0.01f && lo > 0.01f && abs(cross) < 0.02f * li * lo && dot < 0f
            q.copy(m = if (aligned && abs(li - lo) < 0.02f * max(li, lo)) 1 else 2)
        }
    }
    return withModes to closed
}

/**
 * Like Figma's double-click: rectangles, ellipses, polygons, stars and imported / flattened vectors
 * become vector points you can edit. A vector made of several contours is split first.
 */
fun EditorState.makePointEditable(id: String): Boolean = atRest {
    val n = nodeMap[id] ?: return false
    if (n.isPointEditable()) return true
    val segs = when {
        n.type == NodeType.PATH && n.segs.isNotEmpty() -> n.segs
        n.type in setOf(NodeType.RECT, NodeType.ELLIPSE, NodeType.POLYGON, NodeType.STAR) -> n.outline().toSegs(Offset(n.x, n.y))
        else -> return false
    }
    val cs = segs.contours()
    if (cs.size != 1) {
        toast(tr("This vector has ${cs.size} contours — split it to edit points", "В векторе ${cs.size} контура — разделите его, чтобы менять точки"))
        Haptics.play(Haptic.REJECT)
        return false
    }
    val (pts, closed) = cs[0].toEditablePoints() ?: return false
    val v = n.copy(
        type = NodeType.PATH, points = pts, closed = closed, segs = emptyList(), smooth = false,
        cornerRadius = 0f, cornerRadii = emptyList(), libKey = null, libProps = emptyMap(),
    ).normalizedPath()
    commit(nodes.map { if (it.id == id) v else it })
    return true
}

/** Splits a vector into one layer per contour (Figma's "Split" for vector networks), so each can be edited. */
fun EditorState.splitContours() = atRest {
    val n = selectedNodes.singleOrNull()?.takeIf { it.type == NodeType.PATH && it.segs.isNotEmpty() } ?: return
    val cs = n.segs.contours()
    if (cs.size < 2) { toast(tr("Only one contour here", "Здесь только один контур")); return }
    val gid = newId()
    val parts = cs.mapIndexed { i, c ->
        val p = Node("tmp", NodeType.PATH, "", segs = c).outline()
        val b = p.getBounds()
        n.copy(
            id = newId(), parentId = gid, name = "${n.name} ${i + 1}",
            x = n.x + b.left, y = n.y + b.top, w = b.width.coerceAtLeast(0.01f), h = b.height.coerceAtLeast(0.01f),
            segs = c.map { sg -> sg.copy(p = sg.p.mapIndexed { j, v -> if (j % 2 == 0) v - b.left else v - b.top }) },
            effects = emptyList(), evenOdd = false,
        )
    }
    val g = Node(id = gid, type = NodeType.GROUP, name = n.name, parentId = n.parentId, x = n.x, y = n.y, w = n.w, h = n.h, effects = n.effects, opacity = n.opacity)
    val idx = nodes.indexOfFirst { it.id == n.id }
    val list = nodes.toMutableList()
    list[idx] = g
    list.addAll(idx + 1, parts)
    commit(list)
    selection = setOf(gid)
    Haptics.play(Haptic.CONFIRM)
    toast(tr("Split into ${parts.size} vectors", "Разделено на ${parts.size} вектора"))
}

fun EditorState.startPointEditing(id: String) {
    if (!makePointEditable(id)) {
        val n = nodeMap[id]
        if (n != null && !(n.type == NodeType.PATH && n.segs.isNotEmpty())) {
            toast(tr("This layer has no points to edit", "У этого слоя нет точек для редактирования"))
        }
        return
    }
    val n = nodeMap[id] ?: return
    // Legacy auto-smooth paths get real handles, so every point can be tuned
    if (n.smooth && n.points.none { it.hasHandles }) {
        val pts = n.points.indices.map { autoHandles(n.points, n.closed, it).copy(m = 1) }
        commit(nodes.map { if (it.id == id) it.copy(points = pts, smooth = false) else it })
    }
    selection = setOf(id)
    dockOpen = false
    editingPathId = id
    editingPoint = null
    editingPoints = emptySet()
    Haptics.play(Haptic.CLICK)
}

private fun EditorState.editPath(record: Boolean, f: (Node) -> List<Pt>) {
    val id = editingPathId ?: return
    val n = nodeMap[id] ?: return
    val nn = n.withPoints(f(n))
    val list = nodes.map { if (it.id == id) nn else it }
    if (record) commit(list) else setNodes(list)
}

/** Moves point [index] (with its handles) to [world]. */
fun EditorState.movePathPoint(index: Int, world: Offset, record: Boolean) {
    val n = editingPathId?.let { nodeMap[it] } ?: return
    if (index !in n.points.indices) return
    val l = n.toLocal(world)
    editPath(record) { it.points.mapIndexed { i, p -> if (i == index) p.copy(x = l.x, y = l.y) else p } }
}

/** Drags one handle; mirrored points keep the opposite handle symmetric. */
fun EditorState.movePathHandle(index: Int, out: Boolean, world: Offset, record: Boolean) {
    val n = editingPathId?.let { nodeMap[it] } ?: return
    val p = n.points.getOrNull(index) ?: return
    val l = n.toLocal(world)
    val dx = l.x - p.x
    val dy = l.y - p.y
    val mode = if (p.m == 0) 1 else p.m
    val np = when {
        out && mode == 1 -> p.copy(ox = dx, oy = dy, ix = -dx, iy = -dy, m = mode)
        out -> p.copy(ox = dx, oy = dy, m = mode)
        mode == 1 -> p.copy(ix = dx, iy = dy, ox = -dx, oy = -dy, m = mode)
        else -> p.copy(ix = dx, iy = dy, m = mode)
    }
    editPath(record) { it.points.mapIndexed { i, q -> if (i == index) np else q } }
}

fun EditorState.insertPathPoint(afterIndex: Int, world: Offset) {
    val n = editingPathId?.let { nodeMap[it] } ?: return
    val l = n.toLocal(world)
    editPath(true) { it.points.toMutableList().apply { add(afterIndex + 1, Pt(l.x, l.y)) } }
    editingPoints = emptySet()
    editingPoint = afterIndex + 1
    Haptics.play(Haptic.TICK)
}

fun EditorState.deletePathPoint(index: Int) {
    val n = editingPathId?.let { nodeMap[it] } ?: return
    if (n.points.size <= 2) {
        Haptics.play(Haptic.REJECT)
        return
    }
    editPath(true) { it.points.toMutableList().apply { removeAt(index) } }
    editingPoints = emptySet()
    if (n.points.size - 1 < 3 && n.closed) commit(nodes.map { if (it.id == n.id) it.copy(closed = false) else it }, record = false)
    editingPoint = null
    editingPoints = emptySet()
    Haptics.play(Haptic.CONFIRM)
}

/** Corner ↔ smooth (auto handles). */
fun EditorState.setPointMode(index: Int, mode: Int) {
    val n = editingPathId?.let { nodeMap[it] } ?: return
    val p = n.points.getOrNull(index) ?: return
    val np = when (mode) {
        0 -> p.copy(ix = 0f, iy = 0f, ox = 0f, oy = 0f, m = 0)
        else -> (if (p.hasHandles) p else autoHandles(n.points, n.closed, index)).copy(m = mode)
    }
    editPath(true) { it.points.mapIndexed { i, q -> if (i == index) np else q } }
    Haptics.play(Haptic.TICK)
}

fun EditorState.setPointRadius(index: Int, r: Float, key: String?) {
    val id = editingPathId ?: return
    val upd: (Node) -> Node = { n -> n.copy(points = n.points.mapIndexed { i, q -> if (i == index) q.copy(r = r.coerceAtLeast(0f)) else q }) }
    val list = nodes.map { if (it.id == id) upd(it) else it }
    if (key != null) commitCoalesced(key, list) else commit(list)
}

fun EditorState.closeEditedPath() {
    val n = editingPathId?.let { nodeMap[it] } ?: return
    if (n.points.size < 3 || n.closed) return
    commit(nodes.map { if (it.id == n.id) it.copy(closed = true, fills = it.fills.ifEmpty { listOf(Fill(0xFFD9D9D9)) }) else it })
    tool = Tool.SELECT
    editingPoint = null
    editingPoints = emptySet()
    Haptics.play(Haptic.CONFIRM)
    tip(tr("Shape closed — keep editing points or tap Done", "Контур замкнут — продолжайте править точки или нажмите «Готово»"))
}

/** Pen: adds a point at the end of the edited path, starting a new path when needed. Returns its index. */
fun EditorState.penAddPoint(world: Offset): Int {
    val p = snapPoint(world, null)
    guides = emptyList()
    val cur = editingPathId?.let { nodeMap[it] }?.takeIf { !it.closed && it.isPointEditable() }
    if (cur == null) {
        val parent = frameAt(p, emptySet())
        val node = Node(
            id = newId(),
            type = NodeType.PATH,
            name = tr("Vector", "Вектор") + " ${countOf(NodeType.PATH) + 1}",
            parentId = parent?.id,
            x = p.x, y = p.y, w = 0f, h = 0f,
            points = listOf(Pt(0f, 0f)),
            strokes = listOf(StrokeStyle(0xFF1D1B20, 2f)),
        )
        commit(nodes + node)
        selection = setOf(node.id)
        editingPathId = node.id
        editingPoint = 0
        return 0
    }
    val l = cur.toLocal(p)
    editPath(true) { it.points + Pt(l.x, l.y) }
    selection = setOf(cur.id)
    editingPoint = cur.points.size
    Haptics.play(Haptic.TICK)
    return cur.points.size
}

/** Leaves point editing / pen drawing; a path with a single point is discarded. */
fun EditorState.finishPen() {
    val n = editingPathId?.let { nodeMap[it] }
    if (n != null && n.points.size < 2) {
        setNodes(nodes.removeWithDescendants(listOf(n.id)))
        selection = emptySet()
    }
    editingPathId = null
    editingPoint = null
    editingPoints = emptySet()
    penHover = null
    if (tool == Tool.PEN) tool = Tool.SELECT
}

/** Hit test for points, handles of the selected point and segment midpoints (screen coordinates). */
fun EditorState.vectorHitAt(screen: Offset): VHit? {
    val n = editingPathId?.let { nodeMap[it] } ?: return null
    val r = 20f * density
    editingPoint?.takeIf { it in n.points.indices }?.let { i ->
        val p = n.points[i]
        if (p.ox != 0f || p.oy != 0f) if ((toScreen(n.worldHandle(i, true)) - screen).getDistance() < r) return VHit.Handle(i, true)
        if (p.ix != 0f || p.iy != 0f) if ((toScreen(n.worldHandle(i, false)) - screen).getDistance() < r) return VHit.Handle(i, false)
    }
    val wp = n.worldPoints().map { toScreen(it) }
    wp.indices.minByOrNull { (wp[it] - screen).getDistance() }?.let { if ((wp[it] - screen).getDistance() < r) return VHit.Point(it) }
    if (tool != Tool.PEN) {
        val segCount = if (n.closed) wp.size else wp.size - 1
        for (i in 0 until segCount) {
            val a = wp[i]
            val b = wp[(i + 1) % wp.size]
            val m = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
            if ((m - screen).getDistance() < r * 0.8f && (b - a).getDistance() > 40f * density) return VHit.Mid(i)
        }
        // Anywhere else along a side: the side itself (Figma lets you grab and move it)
        var best = -1
        var bestD = r * 0.75f
        for (i in 0 until segCount) {
            val d = n.segmentScreenDistance(i, screen) { toScreen(it) }
            if (d < bestD) { bestD = d; best = i }
        }
        if (best >= 0) return VHit.Edge(best)
    }
    return null
}

/** Distance from [screen] to the drawn side after point [i] (curves sampled). */
private fun Node.segmentScreenDistance(i: Int, screen: Offset, toScreen: (Offset) -> Offset): Float {
    val j = (i + 1) % points.size
    val p0 = worldPoints()[i]
    val p3 = worldPoints()[j]
    val c1 = worldHandle(i, true)
    val c2 = worldHandle(j, false)
    var prev = toScreen(p0)
    var best = Float.MAX_VALUE
    for (k in 1..20) {
        val t = k / 20f
        val u = 1f - t
        val w = p0 * (u * u * u) + c1 * (3 * u * u * t) + c2 * (3 * u * t * t) + p3 * (t * t * t)
        val cur = toScreen(w)
        best = min(best, distToSegment(screen, prev, cur))
        prev = cur
    }
    return best
}

private fun distToSegment(p: Offset, a: Offset, b: Offset): Float {
    val ab = b - a
    val len2 = ab.x * ab.x + ab.y * ab.y
    if (len2 < 1e-6f) return (p - a).getDistance()
    val t = (((p.x - a.x) * ab.x + (p.y - a.y) * ab.y) / len2).coerceIn(0f, 1f)
    return (p - (a + ab * t)).getDistance()
}

/** Every picked point (the main one included). */
fun EditorState.pickedPoints(): Set<Int> = editingPoints + listOfNotNull(editingPoint)

/** Moves [idx] points of [base] (the path as it was when the drag began) by the finger's travel. */
fun EditorState.movePointsFrom(base: Node, idx: Set<Int>, startWorld: Offset, world: Offset) {
    val dl = base.toLocal(world) - base.toLocal(startWorld)
    val pts = base.points.mapIndexed { i, p -> if (i in idx) p.copy(x = p.x + dl.x, y = p.y + dl.y) else p }
    val nn = base.withPoints(pts)
    setNodes(nodes.map { if (it.id == base.id) nn else it })
}

/** Deletes all picked points (a path keeps at least two). */
fun EditorState.deletePickedPoints() {
    val n = editingPathId?.let { nodeMap[it] } ?: return
    val idx = pickedPoints().filter { it in n.points.indices }.toSet()
    if (idx.isEmpty()) return
    if (n.points.size - idx.size < 2) { Haptics.play(Haptic.REJECT); toast(tr("A path needs at least two points", "В контуре должно остаться хотя бы две точки")); return }
    editPath(true) { it.points.filterIndexed { i, _ -> i !in idx } }
    val left = n.points.size - idx.size
    if (left < 3 && n.closed) commit(nodes.map { if (it.id == n.id) it.copy(closed = false) else it }, record = false)
    editingPoint = null
    editingPoints = emptySet()
    editingPoints = emptySet()
    Haptics.play(Haptic.CONFIRM)
}

/** Corner / smooth / free for every picked point at once. */
fun EditorState.setPickedPointsMode(mode: Int) {
    val n = editingPathId?.let { nodeMap[it] } ?: return
    val idx = pickedPoints().filter { it in n.points.indices }
    if (idx.isEmpty()) return
    val np = n.points.mapIndexed { i, p ->
        if (i !in idx) p
        else if (mode == 0) p.copy(ix = 0f, iy = 0f, ox = 0f, oy = 0f, m = 0)
        else (if (p.hasHandles) p else autoHandles(n.points, n.closed, i)).copy(m = mode)
    }
    editPath(true) { np }
    Haptics.play(Haptic.TICK)
}

fun EditorState.pickAllPoints() {
    val n = editingPathId?.let { nodeMap[it] } ?: return
    editingPoints = n.points.indices.toSet()
    editingPoint = editingPoints.firstOrNull()
    Haptics.play(Haptic.TICK)
}


/** Gives every point real, even handles (Figma's "smooth" on the whole path). */
fun EditorState.smoothAllPoints() {
    val id = editingPathId ?: return
    val n = nodeMap[id] ?: return
    if (n.points.size < 3) return
    val flat = n.points.map { it.copy(ix = 0f, iy = 0f, ox = 0f, oy = 0f) }
    val pts = flat.indices.map { autoHandles(flat, n.closed, it).copy(m = 1, r = n.points[it].r) }
    commit(nodes.map { if (it.id == id) it.copy(points = pts, smooth = false) else it })
    Haptics.play(Haptic.CONFIRM)
}

/** Places a point at exact world coordinates (the X / Y fields). */
fun EditorState.setPointPosition(index: Int, x: Float?, y: Float?) {
    val n = editingPathId?.let { nodeMap[it] } ?: return
    val cur = n.worldPoints().getOrNull(index) ?: return
    movePathPoint(index, Offset(x ?: cur.x, y ?: cur.y), record = true)
}


/** Adds or removes a point (or both ends of a side) from the picked set. */
fun EditorState.togglePicked(n: Node, hit: VHit) {
    val add = when (hit) {
        is VHit.Point -> setOf(hit.i)
        is VHit.Edge -> setOf(hit.after, (hit.after + 1) % n.points.size)
        else -> return
    }
    val cur = pickedPoints()
    val next = if (cur.containsAll(add)) cur - add else cur + add
    editingPoints = next
    editingPoint = when (hit) { is VHit.Point -> hit.i.takeIf { it in next }; is VHit.Edge -> hit.after.takeIf { it in next }; else -> null } ?: next.firstOrNull()
    Haptics.play(Haptic.TICK)
}
