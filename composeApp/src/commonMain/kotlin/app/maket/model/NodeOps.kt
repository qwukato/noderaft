// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.model

import androidx.compose.ui.geometry.Offset
import app.maket.editor.Contour
import app.maket.editor.pointContour
import app.maket.editor.segContours
import androidx.compose.ui.geometry.Rect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ---------- Geometry ----------

fun Node.center(): Offset = Offset(x + w / 2f, y + h / 2f)

fun rotatePoint(p: Offset, pivot: Offset, degrees: Float): Offset {
    if (degrees == 0f) return p
    val r = degrees * PI.toFloat() / 180f
    val c = cos(r)
    val s = sin(r)
    val dx = p.x - pivot.x
    val dy = p.y - pivot.y
    return Offset(pivot.x + dx * c - dy * s, pivot.y + dx * s + dy * c)
}

fun rotateVector(v: Offset, degrees: Float): Offset = rotatePoint(v, Offset.Zero, degrees)

/** World-space corners of the node (clockwise from top-left). */
fun Node.corners(): List<Offset> {
    val c = center()
    return listOf(
        Offset(x, y), Offset(x + w, y), Offset(x + w, y + h), Offset(x, y + h),
    ).map { rotatePoint(it, c, rotation) }
}

/** Axis-aligned bounds in world space (rotation aware). */
fun Node.bounds(): Rect {
    if (rotation == 0f) return Rect(x, y, x + w, y + h)
    val cs = corners()
    return Rect(cs.minOf { it.x }, cs.minOf { it.y }, cs.maxOf { it.x }, cs.maxOf { it.y })
}

fun unionBounds(nodes: Collection<Node>): Rect? {
    if (nodes.isEmpty()) return null
    var l = Float.MAX_VALUE
    var t = Float.MAX_VALUE
    var r = -Float.MAX_VALUE
    var b = -Float.MAX_VALUE
    nodes.forEach {
        val bb = it.bounds()
        l = min(l, bb.left); t = min(t, bb.top); r = max(r, bb.right); b = max(b, bb.bottom)
    }
    return Rect(l, t, r, b)
}

/** Converts a world point into the node's local, unrotated coordinates (0..w, 0..h). */
fun Node.toLocal(p: Offset): Offset {
    val q = rotatePoint(p, center(), -rotation)
    return Offset(q.x - x, q.y - y)
}

fun distToSegment(p: Offset, a: Offset, b: Offset): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val len2 = dx * dx + dy * dy
    if (len2 == 0f) return hypot(p.x - a.x, p.y - a.y)
    val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / len2).coerceIn(0f, 1f)
    return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
}

/** Geometry-only hit test of one node (no children). [tol] is in world units. */
fun Node.hitSelf(p: Offset, tol: Float): Boolean {
    if (!has3d()) return hitFlat(p, tol)
    // Turned in 3D: test the face, slices through the thickness and the back, each in the layer's own flat space
    return depthSlices().any { z -> unproject3d(p, z)?.let { hitFlat(it, if (z == 0f) tol else tol + 1f) } == true }
}

private fun Node.hitFlat(p: Offset, tol: Float): Boolean {
    val l = toLocal(p)
    return when (type) {
        NodeType.LINE, NodeType.PATH -> {
            if (segs.isEmpty() && points.size < 2) return false
            val sw = (strokes.firstOrNull { it.visible }?.width ?: 1f) / 2f
            // Far from the box: no need to look at the curve (hover tests every layer on each mouse move)
            val pad = tol + sw + 4f
            if (l.x < -pad || l.y < -pad || l.x > w + pad || l.y > h + pad) return false
            // Hit the real curve: flattened outline (worked out once per layer version), filled area for closed shapes
            @Suppress("UNCHECKED_CAST")
            val cached = cachedFx as? Pair<List<Contour>, List<List<Offset>>>
            val (contours, polys) = cached ?: run {
                val cs = if (segs.isNotEmpty()) segContours(0f, 0f) else listOf(pointContour(0f, 0f))
                (cs to cs.map { c -> c.segs.flatMap { it.samples } }).also { cachedFx = it }
            }
            val filled = (segs.isNotEmpty() || (type == NodeType.PATH && closed)) && fills.any { it.visible }
            if (filled && polys.pointInside(l)) return true
            polys.any { poly -> poly.zipWithNext().any { (a, b) -> distToSegment(l, a, b) <= tol + sw } } ||
                (contours.any { it.closed } && polys.any { poly -> poly.size > 1 && distToSegment(l, poly.last(), poly.first()) <= tol + sw })
        }
        NodeType.ELLIPSE -> {
            val rx = w / 2f + tol
            val ry = h / 2f + tol
            if (rx <= 0f || ry <= 0f) return false
            val dx = l.x - w / 2f
            val dy = l.y - h / 2f
            (dx * dx) / (rx * rx) + (dy * dy) / (ry * ry) <= 1f
        }
        else -> l.x >= -tol && l.y >= -tol && l.x <= w + tol && l.y <= h + tol
    }
}

// ---------- Tree helpers ----------

fun List<Node>.byId(): Map<String, Node> = associateBy { it.id }

fun List<Node>.children(parentId: String?): List<Node> = filter { it.parentId == parentId }

fun List<Node>.descendantIds(id: String): Set<String> {
    val byParent = groupBy { it.parentId }
    val out = mutableSetOf<String>()
    fun walk(pid: String) {
        byParent[pid]?.forEach { if (out.add(it.id)) walk(it.id) }
    }
    walk(id)
    return out
}

fun Map<String, Node>.ancestors(node: Node): List<Node> {
    val out = mutableListOf<Node>()
    var p = node.parentId?.let { this[it] }
    var guard = 0
    while (p != null && guard++ < 200) {
        out += p
        p = p.parentId?.let { this[it] }
    }
    return out
}

fun Map<String, Node>.depth(node: Node): Int = ancestors(node).size

fun Map<String, Node>.isEffectivelyVisible(node: Node): Boolean =
    node.visible && ancestors(node).all { it.visible }

fun Map<String, Node>.isEffectivelyLocked(node: Node): Boolean =
    node.locked || ancestors(node).any { it.locked }

/** Removes the selected roots so that only top-most selected nodes remain. */
fun Map<String, Node>.topLevelOf(ids: Collection<String>): List<String> {
    val set = ids.toSet()
    return ids.filter { id -> val n = this[id]; n != null && ancestors(n).none { it.id in set } }
}

fun List<Node>.translateSubtrees(ids: Collection<String>, dx: Float, dy: Float): List<Node> {
    if (dx == 0f && dy == 0f) return this
    val all = mutableSetOf<String>()
    withMockups(ids).forEach { all += it; all += descendantIds(it) }
    return map { if (it.id in all) it.copy(x = it.x + dx, y = it.y + dy) else it }
}

/** [ids] with the mockups around those screens, and the screens inside those mockups. */
fun List<Node>.withMockups(ids: Collection<String>): Set<String> {
    val set = ids.toMutableSet()
    for (m in this) { val s = m.mockOf ?: continue; if (s in ids) set += m.id else if (m.id in ids && any { it.id == s }) set += s }
    return set
}

/** After copying [roots]: the mockup around a copied screen is copied too and frames the copy. */
fun Pair<List<Node>, List<String>>.withCopiedMockups(roots: List<String>): Pair<List<Node>, List<String>> {
    val (list, fresh) = this
    if (fresh.size != roots.size || list.none { it.mockOf != null && it.mockOf in roots }) return this
    val by = list.associateBy { it.id }
    val to = roots.zip(fresh).toMap()
    val out = list.toMutableList()
    for (m in list) {
        val old = by[m.mockOf ?: continue] ?: continue
        val now = by[to[old.id] ?: continue] ?: continue
        val done = to[m.id]
        if (done != null) out[out.indexOfFirst { it.id == done }] = by.getValue(done).copy(mockOf = now.id)
        else out += m.copy(id = newId(), twin = null, mockOf = now.id, x = m.x + now.x - old.x, y = m.y + now.y - old.y)
    }
    return out to fresh
}

fun List<Node>.removeWithDescendants(ids: Collection<String>): List<Node> {
    val all = mutableSetOf<String>()
    // A screen takes its mockup along; a mockup can go alone
    (ids + filter { it.mockOf != null && it.mockOf in ids }.map { it.id }).forEach { all += it; all += descendantIds(it) }
    return filterNot { it.id in all }
}

/** Copies subtrees with fresh ids. Returned list keeps original relative order. */
fun List<Node>.copySubtrees(rootIds: Collection<String>, dx: Float = 0f, dy: Float = 0f): Pair<List<Node>, List<String>> {
    val all = mutableSetOf<String>()
    rootIds.forEach { all += it; all += descendantIds(it) }
    val mapping = all.associateWith { newId() }
    val copies = filter { it.id in all }.map { n ->
        n.copy(
            id = mapping.getValue(n.id),
            parentId = n.parentId?.let { mapping[it] ?: it },
            // A copy is a new layer of its own, not the mirror of the original's twin
            twin = null,
            mockOf = n.mockOf?.let { mapping[it] },
            // Copied together with what it shows, it shows the copy
            liveOf = n.liveOf?.let { mapping[it] ?: it },
            x = n.x + dx,
            y = n.y + dy,
            // Interactions that point inside what's copied point at the copies (like Figma)
            interactions = if (n.interactions.isEmpty()) n.interactions else n.interactions.map { r -> r.target?.let { mapping[it] }?.let { r.copy(target = it) } ?: r },
            reaction = n.reaction?.let { r -> r.target?.let { mapping[it] }?.let { r.copy(target = it) } ?: r },
        )
    }
    return copies to rootIds.mapNotNull { mapping[it] }
}

/**
 * Copies of [rootIds] put right after each original (its whole subtree), as Figma does: in an auto layout frame
 * the copy comes next to the original, not at the end. In a frame that lays itself out nothing is offset.
 */
fun List<Node>.duplicatedAfter(rootIds: Collection<String>, dx: Float, dy: Float): Pair<List<Node>, List<String>> {
    val byId = associateBy { it.id }
    val out = toMutableList()
    val newRoots = ArrayList<String>()
    for (id in rootIds) {
        val n = byId[id] ?: continue
        val inLayout = n.parentId?.let { byId[it] }?.layout?.let { it.direction != LayoutDirection.NONE } == true && !n.absolute
        val (copies, roots) = out.copySubtrees(listOf(id), if (inLayout) 0f else dx, if (inLayout) 0f else dy)
        val sub = out.descendantIds(id) + id
        val at = out.indexOfLast { it.id in sub } + 1
        out.addAll(at, copies)
        newRoots += roots
    }
    return out to newRoots
}

fun List<Node>.replace(updated: Map<String, Node>): List<Node> =
    if (updated.isEmpty()) this else map { updated[it.id] ?: it }

// ---------- Z-order ----------

enum class ZOrder { FRONT, FORWARD, BACKWARD, BACK }

fun List<Node>.reorder(ids: Collection<String>, op: ZOrder): List<Node> {
    var list = this
    val ordered = list.filter { it.id in ids }
    val seq = if (op == ZOrder.FRONT || op == ZOrder.FORWARD) ordered.reversed() else ordered
    seq.forEach { n -> list = list.reorderOne(n.id, op) }
    return list
}

private fun List<Node>.reorderOne(id: String, op: ZOrder): List<Node> {
    val idx = indexOfFirst { it.id == id }
    if (idx < 0) return this
    val node = this[idx]
    val siblings = withIndex().filter { it.value.parentId == node.parentId }
    val pos = siblings.indexOfFirst { it.value.id == id }
    val m = toMutableList()
    when (op) {
        ZOrder.FRONT -> { m.removeAt(idx); m.add(node) }
        ZOrder.BACK -> { m.removeAt(idx); m.add(0, node) }
        ZOrder.FORWARD -> {
            val next = siblings.getOrNull(pos + 1) ?: return this
            m.removeAt(idx)
            val nextIdx = m.indexOfFirst { it.id == next.value.id }
            m.add(nextIdx + 1, node)
        }
        ZOrder.BACKWARD -> {
            val prev = siblings.getOrNull(pos - 1) ?: return this
            m.removeAt(idx)
            val prevIdx = m.indexOfFirst { it.id == prev.value.id }
            m.add(prevIdx, node)
        }
    }
    return m
}

/** Moves [id] so it sits directly above (in z-order) or below [targetId], adopting the target's parent. */
fun List<Node>.moveNextTo(id: String, targetId: String, above: Boolean, newParent: String?): List<Node> {
    if (id == targetId) return this
    val node = firstOrNull { it.id == id } ?: return this
    val m = toMutableList()
    m.removeAll { it.id == id }
    val tIdx = m.indexOfFirst { it.id == targetId }
    if (tIdx < 0) return this
    m.add(if (above) tIdx + 1 else tIdx, node.copy(parentId = newParent))
    return m
}

// ---------- Transform helpers ----------

/** Scales a node from an old box into a new box (used for group/multi-selection resize). */
fun Node.scaledInto(old: Rect, new: Rect): Node {
    val sx = if (old.width > 0.0001f) new.width / old.width else 1f
    val sy = if (old.height > 0.0001f) new.height / old.height else 1f
    val c = center()
    val nc = Offset(new.left + (c.x - old.left) * sx, new.top + (c.y - old.top) * sy)
    val nw = max(0f, w * abs(sx))
    val nh = max(0f, h * abs(sy))
    return copy(
        x = nc.x - nw / 2f,
        y = nc.y - nh / 2f,
        w = nw,
        h = nh,
        points = points.map { it.scaled(abs(sx), abs(sy)) },
        segs = segs.scaled(abs(sx), abs(sy)),
        imgX = imgX * abs(sx), imgY = imgY * abs(sy), imgW = imgW * abs(sx), imgH = imgH * abs(sy),
        autoWidth = if (type == NodeType.TEXT && sx != 1f) false else autoWidth,
    )
}

/** Resizes a node to the given size, keeping vector points proportional. */
fun Node.withSize(nw: Float, nh: Float): Node {
    val sx = if (w > 0.0001f) nw / w else 1f
    val sy = if (h > 0.0001f) nh / h else 1f
    return copy(w = nw, h = nh, points = points.map { it.scaled(sx, sy) }, segs = segs.scaled(sx, sy))
}

fun List<Seg>.scaled(sx: Float, sy: Float): List<Seg> =
    if (isEmpty() || (sx == 1f && sy == 1f)) this
    else map { s -> s.copy(p = s.p.mapIndexed { i, v -> if (i % 2 == 0) v * sx else v * sy }) }

fun List<Seg>.mirrored(horizontal: Boolean, w: Float, h: Float): List<Seg> =
    map { s -> s.copy(p = s.p.mapIndexed { i, v -> if (horizontal && i % 2 == 0) w - v else if (!horizontal && i % 2 == 1) h - v else v }) }

/** Rebuilds the bounding box of a vector node from its points (world positions preserved). */
fun Node.normalizedPath(): Node {
    if (points.isEmpty()) return this
    val ext = pathExtents()
    val minX = ext[0]
    val minY = ext[1]
    val maxX = ext[2]
    val maxY = ext[3]
    return copy(
        x = x + minX,
        y = y + minY,
        w = maxX - minX,
        h = maxY - minY,
        points = points.map { it.moved(-minX, -minY) },
    )
}

fun Node.flipped(horizontal: Boolean, around: Rect): Node {
    val c = center()
    val nc = if (horizontal) Offset(around.left + around.right - c.x, c.y) else Offset(c.x, around.top + around.bottom - c.y)
    val pts = points.map {
        if (horizontal) it.copy(x = w - it.x, ix = -it.ix, ox = -it.ox) else it.copy(y = h - it.y, iy = -it.iy, oy = -it.oy)
    }
    // Mirroring in world space: M·R(r) = R(-r)·M, so the angle flips and the mirror moves into the layer's own space
    val boxy = type == NodeType.RECT || type == NodeType.FRAME || type == NodeType.IMAGE
    // Corner order is TL, TR, BR, BL
    val radii = if (boxy && cornerRadii.size == 4) {
        if (horizontal) listOf(cornerRadii[1], cornerRadii[0], cornerRadii[3], cornerRadii[2])
        else listOf(cornerRadii[3], cornerRadii[2], cornerRadii[1], cornerRadii[0])
    } else cornerRadii
    val symmetric = type == NodeType.POLYGON || type == NodeType.STAR
    val rot = when {
        // Regular polygons and stars are symmetric about their vertical axis: a vertical flip is a half turn
        symmetric && !horizontal -> normalizeAngle(180f - rotation)
        rotation == 0f -> 0f
        else -> normalizeAngle(-rotation)
    }
    val mirrorsContent = type == NodeType.TEXT || type == NodeType.IMAGE
    fun Pt.m() = if (horizontal) copy(x = 1f - x) else copy(y = 1f - y)
    return copy(
        x = nc.x - w / 2f,
        y = nc.y - h / 2f,
        points = pts,
        segs = segs.mirrored(horizontal, w, h),
        rotation = rot,
        cornerRadii = radii,
        flipX = if (mirrorsContent && horizontal) !flipX else flipX,
        flipY = if (mirrorsContent && !horizontal) !flipY else flipY,
        fills = fills.map { f ->
            if (f.type == FillType.SOLID) f
            else f.copy(
                angle = if (horizontal) normalizeAngle(180f - f.angle) else normalizeAngle(-f.angle),
                from = f.from?.m(), to = f.to?.m(),
            )
        },
    )
}

fun normalizeAngle(a: Float): Float {
    var r = a % 360f
    if (r > 180f) r -= 360f
    if (r <= -180f) r += 360f
    return r
}

// ---------- Groups & auto layout ----------

/** No layer is ever left in a frame that is no more, where nobody would see it again: it comes out onto the page. */
fun List<Node>.housed(): List<Node> {
    val ids = HashSet<String>(size * 2); for (n in this) ids += n.id
    return if (any { it.parentId != null && it.parentId !in ids }) map { if (it.parentId != null && it.parentId !in ids) it.copy(parentId = null) else it } else this
}

/** Keeps every group's box equal to the union of its children; removes empty groups. */
fun List<Node>.normalizeGroups(): List<Node> {
    if (none { it.type == NodeType.GROUP }) return this
    var list = this
    repeat(8) {
        val map = list.byId()
        val groups = list.filter { it.type == NodeType.GROUP }
        if (groups.isEmpty()) return list
        val byParent = list.groupBy { it.parentId }
        val empty = groups.filter { byParent[it.id].isNullOrEmpty() }.map { it.id }.toSet()
        if (empty.isNotEmpty()) {
            list = list.filterNot { it.id in empty }
            return@repeat
        }
        val sorted = groups.sortedByDescending { map.depth(it) }
        val updated = mutableMapOf<String, Node>()
        sorted.forEach { g ->
            val kids = byParent[g.id].orEmpty().map { updated[it.id] ?: it }
            val b = unionBounds(kids) ?: return@forEach
            val ng = g.copy(x = b.left, y = b.top, w = b.width, h = b.height, rotation = 0f)
            if (ng != g) updated[g.id] = ng
        }
        if (updated.isEmpty()) return list
        list = list.replace(updated)
        return list
    }
    return list
}

/** Applies auto layout to every frame that has it (deepest first). */
fun List<Node>.applyAutoLayout(): List<Node> {
    if (none { it.layout != null && it.layout.direction != LayoutDirection.NONE }) return this
    // Rotated layout frames lay out in their own turned space: the general path below handles them
    if (any { it.rotation != 0f && it.type == NodeType.FRAME && it.layout != null && it.layout.direction != LayoutDirection.NONE }) return applyAutoLayoutGeneral()
    return applyAutoLayoutFast()
}

/**
 * Auto layout for upright frames, by index: the same stacking as [applyAutoLayoutGeneral], but each child's subtree
 * is moved through a parent → children index instead of copying the whole page per child (with many components —
 * an iOS list alone has a dozen layout frames — that copying was what made every edit and drag slow).
 */
private fun List<Node>.applyAutoLayoutFast(): List<Node> {
    // Children that fill their frame change size, which can change the frames inside them: a second pass settles it
    val once = applyAutoLayoutPass()
    if (once.none { it.fillW || it.fillH }) return once
    // Fill frames inside fill frames settle one level per pass: go on until nothing moves (a few passes at most)
    var cur = once
    repeat(4) {
        val next = cur.applyAutoLayoutPass()
        if (next == cur) return next
        cur = next
    }
    return cur
}

private fun List<Node>.applyAutoLayoutPass(): List<Node> {
    val arr = ArrayList(this)
    val index = HashMap<String, Int>(size * 2)
    arr.forEachIndexed { i, n -> index[n.id] = i }
    val kidsOf = HashMap<String, MutableList<Int>>()
    arr.forEachIndexed { i, n -> val p = n.parentId; if (p != null && p in index) kidsOf.getOrPut(p) { ArrayList() }.add(i) }
    val depthMemo = IntArray(arr.size) { -1 }
    fun depth(i: Int): Int {
        if (depthMemo[i] >= 0) return depthMemo[i]
        var d = 0
        var p = arr[i].parentId?.let { index[it] }
        var guard = 0
        while (p != null && guard++ < 200) { d++; p = arr[p].parentId?.let { index[it] } }
        depthMemo[i] = d
        return d
    }
    val frames = arr.indices.filter { val n = arr[it]; n.type == NodeType.FRAME && n.layout != null && n.layout.direction != LayoutDirection.NONE }
        .sortedByDescending { depth(it) }
    fun shift(i: Int, dx: Float, dy: Float) {
        val stack = ArrayList<Int>()
        stack.add(i)
        var guard = 0
        while (stack.isNotEmpty() && guard++ < 100_000) {
            val j = stack.removeAt(stack.lastIndex)
            val n = arr[j]
            arr[j] = n.copy(x = n.x + dx, y = n.y + dy)
            kidsOf[n.id]?.let { stack.addAll(it) }
        }
    }
    for (fi in frames) {
        val f = arr[fi]
        val lay = f.layout ?: continue
        val kids = kidsOf[f.id].orEmpty().filter { arr[it].visible && !arr[it].absolute }
        val horizontal = lay.direction == LayoutDirection.HORIZONTAL
        // Figma: a frame set to Fill inside an auto layout frame that can give it room fills — its own "Hug" on that
        // side no longer applies (before, the hug took the width back and Fill seemed to do nothing)
        val pl = f.parentId?.let { index[it] }?.let { arr[it].layout }?.takeIf { it.direction != LayoutDirection.NONE && !f.absolute }
        val hugsW = lay.hugsW && !(f.fillW && pl != null && !pl.hugsW)
        val hugsH = lay.hugsH && !(f.fillH && pl != null && !pl.hugsH)
        val hugMain = if (horizontal) hugsW else hugsH
        val hugCross = if (horizontal) hugsH else hugsW
        fun mainFill(n: Node) = if (horizontal) n.fillW else n.fillH
        fun crossFill(n: Node) = if (horizontal) n.fillH else n.fillW
        // Fill container: along the frame, the fillers share what the others leave; across it, they take it all
        if (!hugMain || !hugCross) {
            val innerMain = if (horizontal) f.w - lay.padX else f.h - lay.padY
            val innerCross = if (horizontal) f.h - lay.padY else f.w - lay.padX
            val fillers = if (hugMain) emptyList() else kids.filter { mainFill(arr[it]) }
            if (fillers.isNotEmpty()) {
                var fixed = if (lay.spaceBetween) 0f else lay.gap * max(0, kids.size - 1)
                for (k in kids) if (k !in fillers) arr[k].bounds().let { fixed += if (horizontal) it.width else it.height }
                // Those that may not be that big or that small get what they may; the rest share again what is left
                var open: List<Int> = fillers
                var left = innerMain - fixed
                while (open.isNotEmpty()) {
                    val each = max(1f, left / open.size)
                    val held = open.filter { k -> arr[k].limits?.let { l -> (if (horizontal) l.w(each) else l.h(each)) != each } == true }
                    val now = if (held.isEmpty()) open else {
                        // First the ones on the side that decides: too much taken in all, or too little
                        val more = held.sumOf { k -> arr[k].limits!!.let { l -> (if (horizontal) l.w(each) else l.h(each)) - each }.toDouble() }
                        held.filter { k -> arr[k].limits!!.let { l -> (if (horizontal) l.w(each) else l.h(each)) - each }.let { if (more >= 0) it > 0 else it < 0 } }.ifEmpty { held }
                    }
                    for (k in now) {
                        val v = arr[k].limits?.let { l -> if (horizontal) l.w(each) else l.h(each) } ?: each
                        arr[k] = if (horizontal) arr[k].copy(w = v) else arr[k].copy(h = v)
                        left -= v
                    }
                    if (now === open) break
                    open = open - now.toSet()
                }
            }
            if (!hugCross) for (k in kids) if (crossFill(arr[k])) {
                val c = max(1f, innerCross)
                val l = arr[k].limits
                arr[k] = if (horizontal) arr[k].copy(h = l?.h(c) ?: c) else arr[k].copy(w = l?.w(c) ?: c)
            }
        }
        if (lay.wraps && !hugsW && kids.isNotEmpty()) {
            // Lines filled one after another; each is set along by itself, all of them share the height
            val inner = f.w - lay.padX
            val lines = ArrayList<MutableList<Int>>()
            var used = 0f
            for (k in kids) {
                val w = arr[k].bounds().width
                if (lines.isEmpty() || used + lay.gap + w > inner + 0.5f) { lines += arrayListOf(k); used = w } else { lines.last() += k; used += lay.gap + w }
            }
            val between = lay.crossGap ?: lay.gap
            val tall = lines.map { l -> l.maxOf { arr[it].bounds().height } }
            val whole = tall.sum() + between * (lines.size - 1)
            val fh = if (hugsH) max(whole + lay.padY, 1f).let { f.limits?.h(it) ?: it } else f.h
            fun share(a: LayoutAlign, free: Float) = when (a) { LayoutAlign.START -> 0f; LayoutAlign.CENTER -> free / 2f; LayoutAlign.END -> free }
            var top = f.y + lay.paddingV + share(lay.align, fh - lay.padY - whole)
            lines.forEachIndexed { i, line ->
                val items = line.sumOf { arr[it].bounds().width.toDouble() }.toFloat()
                val spread = lay.spaceBetween && line.size > 1
                val gap = if (spread) (inner - items) / (line.size - 1) else lay.gap
                var left = f.x + lay.paddingH + if (spread) 0f else share(lay.justify, inner - items - lay.gap * (line.size - 1))
                for (k in line) {
                    val b = arr[k].bounds()
                    val dx = left - b.left; val dy = top + share(lay.align, tall[i] - b.height) - b.top
                    if (dx != 0f || dy != 0f) shift(k, dx, dy)
                    left += b.width + gap
                }
                top += tall[i] + between
            }
            if (fh != f.h) arr[fi] = arr[fi].copy(h = fh)
            continue
        }
        var contentMain = 0f
        var contentCross = 0f
        for (k in kids) {
            val b = arr[k].bounds()
            contentMain += if (horizontal) b.width else b.height
            contentCross = max(contentCross, if (horizontal) b.height else b.width)
        }
        val itemsMain = contentMain
        contentMain += lay.gap * max(0, kids.size - 1)
        var fw = f.w
        var fh = f.h
        if (horizontal) {
            if (hugsW) fw = max(contentMain + lay.padX, 1f)
            if (hugsH) fh = max(contentCross + lay.padY, 1f)
        } else {
            if (hugsW) fw = max(contentCross + lay.padX, 1f)
            if (hugsH) fh = max(contentMain + lay.padY, 1f)
        }
        // (a frame around its content that may not be so small or so big: the content stands in it as in one of a set size)
        var held = false
        f.limits?.let { l ->
            if (hugsW) l.w(fw).let { if (it != fw) { if (horizontal) held = true; fw = it } }
            if (hugsH) l.h(fh).let { if (it != fh) { if (!horizontal) held = true; fh = it } }
        }
        val innerMainNow = if (horizontal) fw - lay.padX else fh - lay.padY
        // "Auto" spacing spreads the children edge to edge
        val gap = if (lay.spaceBetween && (!hugMain || held) && kids.size > 1) (innerMainNow - itemsMain) / (kids.size - 1) else lay.gap
        var cursor = if (horizontal) f.x + lay.paddingH else f.y + lay.paddingV
        if ((!hugMain || held) && !(lay.spaceBetween && kids.size > 1) && lay.justify != LayoutAlign.START) {
            val free = innerMainNow - contentMain
            cursor += if (lay.justify == LayoutAlign.CENTER) free / 2f else free
        }
        for (k in kids) {
            val b = arr[k].bounds()
            val crossAvail = if (horizontal) fh - lay.padY else fw - lay.padX
            val crossSize = if (horizontal) b.height else b.width
            val crossOffset = when (lay.align) {
                LayoutAlign.START -> 0f
                LayoutAlign.CENTER -> (crossAvail - crossSize) / 2f
                LayoutAlign.END -> crossAvail - crossSize
            }
            val targetLeft: Float
            val targetTop: Float
            if (horizontal) {
                targetLeft = cursor
                targetTop = f.y + lay.paddingV + crossOffset
                cursor += b.width + gap
            } else {
                targetTop = cursor
                targetLeft = f.x + lay.paddingH + crossOffset
                cursor += b.height + gap
            }
            val dx = targetLeft - b.left
            val dy = targetTop - b.top
            if (dx != 0f || dy != 0f) shift(k, dx, dy)
        }
        if (fw != f.w || fh != f.h) arr[fi] = arr[fi].copy(w = fw, h = fh)
    }
    return arr
}

/** Auto layout that also handles rotated layout frames (turns their content upright, stacks it, turns it back). */
private fun List<Node>.applyAutoLayoutGeneral(): List<Node> {
    var list = this
    val depthMap = list.byId()
    val frames = list.filter { it.type == NodeType.FRAME && it.layout != null && it.layout.direction != LayoutDirection.NONE }
        .sortedByDescending { depthMap.depth(it) }
    frames.forEach { f0 ->
        val fWorld = list.firstOrNull { it.id == f0.id } ?: return@forEach
        // A rotated frame lays out in its own space: turn its contents upright, stack them, turn them back.
        // (Stacking rotated children along the page axes is what scrambled rotated components.)
        val rot = fWorld.rotation
        val pivot = fWorld.center()
        val inside = if (rot != 0f) list.descendantIds(fWorld.id) else emptySet()
        if (rot != 0f) list = list.rotateSubtree(inside, pivot, -rot)
        val f = fWorld.copy(rotation = 0f)
        val lay = f.layout ?: return@forEach
        val kids = list.filter { it.parentId == f.id && it.visible && !it.absolute }
        val horizontal = lay.direction == LayoutDirection.HORIZONTAL
        val contentMain = kids.sumOf { (if (horizontal) it.bounds().width else it.bounds().height).toDouble() }.toFloat() +
            lay.gap * max(0, kids.size - 1)
        val contentCross = kids.maxOfOrNull { if (horizontal) it.bounds().height else it.bounds().width } ?: 0f
        var fw = f.w
        var fh = f.h
        if (lay.hug) {
            if (horizontal) {
                fw = contentMain + lay.padX
                fh = contentCross + lay.padY
            } else {
                fw = contentCross + lay.padX
                fh = contentMain + lay.padY
            }
            fw = max(fw, 1f)
            fh = max(fh, 1f)
        }
        var cursor = if (horizontal) f.x + lay.paddingH else f.y + lay.paddingV
        if (!lay.hug && lay.justify != LayoutAlign.START) {
            val free = (if (horizontal) fw - lay.padX else fh - lay.padY) - contentMain
            cursor += if (lay.justify == LayoutAlign.CENTER) free / 2f else free
        }
        val moves = mutableListOf<Triple<String, Float, Float>>()
        kids.forEach { k ->
            val b = k.bounds()
            val crossAvail = if (horizontal) fh - lay.padY else fw - lay.padX
            val crossSize = if (horizontal) b.height else b.width
            val crossOffset = when (lay.align) {
                LayoutAlign.START -> 0f
                LayoutAlign.CENTER -> (crossAvail - crossSize) / 2f
                LayoutAlign.END -> crossAvail - crossSize
            }
            val targetLeft: Float
            val targetTop: Float
            if (horizontal) {
                targetLeft = cursor
                targetTop = f.y + lay.paddingV + crossOffset
                cursor += b.width + lay.gap
            } else {
                targetTop = cursor
                targetLeft = f.x + lay.paddingH + crossOffset
                cursor += b.height + lay.gap
            }
            moves += Triple(k.id, targetLeft - b.left, targetTop - b.top)
        }
        moves.forEach { (id, dx, dy) -> list = list.translateSubtrees(listOf(id), dx, dy) }
        if (fw != f.w || fh != f.h) list = list.map { if (it.id == f.id) it.copy(w = fw, h = fh) else it }
        if (rot != 0f) {
            list = list.rotateSubtree(inside, pivot, rot)
            // The frame's own box: its (possibly new) centre turns with the content
            val c1 = Offset(f.x + fw / 2f, f.y + fh / 2f)
            val wc = rotatePoint(c1, pivot, rot)
            list = list.map { if (it.id == f.id) it.copy(x = wc.x - fw / 2f, y = wc.y - fh / 2f) else it }
        }
    }
    return list
}

/** Moves / resizes [old]'s direct children for its new box [new] by their constraints (left, right, both, centre, scale). */
fun List<Node>.applyConstraints(old: Node, new: Node): List<Node> {
    val kids = filter { it.parentId == old.id }
    if (kids.none { it.constraintH != 0 || it.constraintV != 0 }) return this
    val sx = if (old.w > 0.0001f) new.w / old.w else 1f
    val sy = if (old.h > 0.0001f) new.h / old.h else 1f
    var list = this
    for (k in kids) {
        // Default (left / top) still moves with the frame's own top-left
        fun axis(mode: Int, pos: Float, size: Float, o0: Float, oSize: Float, n0: Float, nSize: Float, s: Float): Pair<Float, Float> {
            val before = pos - o0
            val after = o0 + oSize - (pos + size)
            return when (mode) {
                1 -> (n0 + nSize - after - size) to size
                2 -> (n0 + before) to max(1f, nSize - before - after)
                3 -> (n0 + nSize / 2f + (pos + size / 2f - (o0 + oSize / 2f)) - size / 2f) to size
                4 -> if (k.fixedSize) (n0 + (before + size / 2f) * s - size / 2f) to size else (n0 + before * s) to size * s
                else -> (n0 + before) to size
            }
        }
        val (nx, nw) = axis(k.constraintH, k.x, k.w, old.x, old.w, new.x, new.w, sx)
        val (ny, nh) = axis(k.constraintV, k.y, k.h, old.y, old.h, new.y, new.h, sy)
        val dx = nx - k.x
        val dy = ny - k.y
        list = list.translateSubtrees(listOf(k.id), dx, dy)
        if (nw != k.w || nh != k.h) {
            val moved = Rect(nx, ny, nx + k.w, ny + k.h)
            val target = Rect(nx, ny, nx + nw, ny + nh)
            val inner = list.descendantIds(k.id)
            list = list.map {
                when {
                    it.id == k.id -> it.withSize(nw, nh)
                    // Scaled layers bring their contents along
                    it.id in inner && (k.constraintH == 4 || k.constraintV == 4) -> it.scaledInto(moved, target)
                    else -> it
                }
            }
        }
    }
    return list
}

/**
 * Scales the layers [ids] from [old] to [new] as a group would, except layers marked [Node.fixedSize]:
 * they (with everything inside them) keep their size and only move, their centre following the group.
 */
fun List<Node>.scaleKeepingFixed(ids: Set<String>, old: Rect, new: Rect): List<Node> {
    val byId = associateBy { it.id }
    fun underFixed(n: Node): Node? {
        var cur: Node? = n
        var top: Node? = null
        while (cur != null && cur.id in ids) {
            if (cur.fixedSize) top = cur
            cur = cur.parentId?.let { byId[it] }
        }
        return top
    }
    val sx = if (old.width > 0.0001f) new.width / old.width else 1f
    val sy = if (old.height > 0.0001f) new.height / old.height else 1f
    val shift = HashMap<String, Offset>()
    return map { n ->
        if (n.id !in ids || n.type == NodeType.GROUP) return@map n
        val f = underFixed(n)
        if (f == null) n.scaledInto(old, new)
        else {
            val d = shift.getOrPut(f.id) {
                val c = f.center()
                Offset(new.left + (c.x - old.left) * sx - c.x, new.top + (c.y - old.top) * sy - c.y)
            }
            n.copy(x = n.x + d.x, y = n.y + d.y)
        }
    }
}

/** Turns layers (with their own rotation) around [pivot]. */
fun List<Node>.rotateSubtree(ids: Set<String>, pivot: Offset, deg: Float): List<Node> {
    if (ids.isEmpty() || deg == 0f) return this
    return map { n ->
        if (n.id !in ids) n
        else {
            val nc = rotatePoint(n.center(), pivot, deg)
            n.copy(x = nc.x - n.w / 2f, y = nc.y - n.h / 2f, rotation = normalizeAngle(n.rotation + deg))
        }
    }
}

/**
 * Scales one layer of a component (or anything scaled "as a picture") from [old] to [new], in any direction:
 * - containers and backgrounds (frames, rectangles, long bars) stretch along each axis;
 * - things that must keep their shape (icons, circles, stars, images) scale evenly and stay centred in their slot;
 * - text gets an even size and keeps its alignment inside its slot, so it never wraps away or drifts;
 * - corners, strokes, shadows and spacing use the smaller factor, so pills stay pills.
 */
fun Node.scaledContent(old: Rect, new: Rect): Node {
    val sx = if (old.width > 0.0001f) abs(new.width / old.width) else 1f
    val sy = if (old.height > 0.0001f) abs(new.height / old.height) else 1f
    val k = min(sx, sy)
    val even = abs(sx - sy) < 0.001f
    val slot = scaledInto(old, new)
    val looks = copy(
        cornerRadius = cornerRadius * k,
        cornerRadii = cornerRadii.map { if (it >= 0f) it * k else it },
        innerCorner = if (innerCorner >= 0f) innerCorner * k else innerCorner,
        strokes = strokes.map { it.scaled(k) },
        effects = effects.map { it.copy(x = it.x * k, y = it.y * k, blur = it.blur * k, spread = it.spread * k, size = it.size * k) },
        shadow = shadow?.let { it.copy(x = it.x * k, y = it.y * k, blur = it.blur * k) },
    )
    fun centredIn(nw: Float, nh: Float) = Offset(slot.x + (slot.w - nw) / 2f, slot.y + (slot.h - nh) / 2f)
    return when {
        type == NodeType.TEXT -> {
            val nw = if (autoWidth) w * k else slot.w
            val nh = h * k
            val nx = if (!autoWidth) slot.x else when (textAlign) {
                TextAlignment.CENTER -> slot.x + (slot.w - nw) / 2f
                TextAlignment.RIGHT -> slot.x + slot.w - nw
                else -> slot.x
            }
            looks.copy(
                x = nx, y = slot.y + (slot.h - nh) / 2f, w = nw, h = nh,
                fontSize = fontSize * k, letterSpacing = letterSpacing * k, lineHeight = lineHeight * k, paragraphGap = paragraphGap * k,
                spans = if (k == 1f) spans else spans.map { it.copy(size = it.size?.times(k), spacing = it.spacing?.times(k)) },
            )
        }
        !even && keepsShape() -> {
            val nw = w * k
            val nh = h * k
            val o = centredIn(nw, nh)
            looks.copy(
                x = o.x, y = o.y, w = nw, h = nh,
                points = points.map { it.scaled(k, k) }, segs = segs.scaled(k, k),
                imgX = imgX * k, imgY = imgY * k, imgW = imgW * k, imgH = imgH * k,
            )
        }
        else -> looks.copy(
            x = slot.x, y = slot.y, w = slot.w, h = slot.h,
            points = slot.points, segs = slot.segs,
            imgX = slot.imgX, imgY = slot.imgY, imgW = slot.imgW, imgH = slot.imgH,
            layout = layout?.let { l ->
                l.copy(
                    gap = l.gap * (if (l.direction == LayoutDirection.HORIZONTAL) sx else sy),
                    paddingH = l.paddingH * sx, paddingV = l.paddingV * sy, paddingR = l.paddingR?.times(sx), paddingB = l.paddingB?.times(sy), crossGap = l.crossGap?.times(sy),
                    // A stretched frame keeps the size it was stretched to (Figma turns "hug" into "fixed")
                    hug = if (even) l.hug else false,
                    // Per axis: only the side that was stretched stops hugging
                    hugW = if (even || sx == 1f) l.hugsW else false,
                    hugH = if (even || sy == 1f) l.hugsH else false,
                )
            },
        )
    }
}

/**
 * Figma's resize of a component instance. Nothing is "zoomed": the instance gets the new size and
 * - with auto layout, the root turns from hug to fixed and its layout places the children again
 *   (alignment decides where they go, type and corners never change);
 * - without auto layout, children follow "scale" constraints: their boxes move and stretch with the root,
 *   texts keep their font and stay anchored by their centre, so they never wrap or slide out.
 * [newBox] is in the root's own (unrotated) space, around its current centre.
 */
fun List<Node>.resizeComponent(rootId: String, newBox: Rect): List<Node> {
    val root0 = firstOrNull { it.id == rootId } ?: return this
    val inside = descendantIds(rootId)
    val all = inside + rootId
    val rot = root0.rotation
    val pivot = root0.center()
    var list = if (rot != 0f) rotateSubtree(all, pivot, -rot) else this
    val root = list.first { it.id == rootId }
    val old = Rect(root.x, root.y, root.x + root.w, root.y + root.h)
    val lay = root.layout?.takeIf { it.direction != LayoutDirection.NONE }
    val sx = if (old.width > 0.0001f) newBox.width / old.width else 1f
    val sy = if (old.height > 0.0001f) newBox.height / old.height else 1f
    list = list.map { n ->
        when {
            // A row that hugged its content (a button, a chip) keeps it in the middle when stretched, like Figma's centred packing
            n.id == rootId -> n.copy(
                x = newBox.left, y = newBox.top, w = newBox.width, h = newBox.height, cornerRadius = n.roundEnds(newBox.width, newBox.height),
                layout = lay?.copy(hug = false, hugW = null, hugH = null, justify = if (lay.hug && lay.direction == LayoutDirection.HORIZONTAL) LayoutAlign.CENTER else lay.justify) ?: n.layout,
            )
            n.id !in inside -> n
            // Auto layout re-places everything; just keep the parts with the root for now
            lay != null -> n.copy(x = n.x + newBox.left - old.left, y = n.y + newBox.top - old.top)
            // Pickers are a fixed grid (days, a dial): the grid stays whole and centred, the surface stretches around it
            root0.libKey == "date-picker" || root0.libKey == "time-picker" -> n.pinnedInto(old, newBox, centred = true)
            else -> n.pinnedInto(old, newBox)
        }
    }
    if (rot != 0f) list = list.rotateSubtree(all, pivot, rot)
    return list
}

/**
 * Figma-like constraints for a component without auto layout, worked out from where a part sits: a part
 * spanning most of the width (a track, an outline, a divider) stretches, one near the left / right edge stays
 * pinned to that edge, one in the middle stays centred. Icons, dots, handles and texts never change size —
 * an icon in a stretched bar stays 24 dp, exactly like in the Material 3 Figma kit.
 */
private fun Node.pinnedInto(old: Rect, new: Rect, centred: Boolean = false): Node {
    val dw = new.width - old.width
    val dh = new.height - old.height
    val fixed = type == NodeType.TEXT || name.startsWith("Icon") || keepsShape() ||
        name in setOf("Handle", "Stop", "Dot", "Badge", "Avatar", "Thumb", "Knob", "Drag handle", "Selected", "Today")
    fun axis(pos: Float, size: Float, o0: Float, oSize: Float, delta: Float, canStretch: Boolean, proportional: Boolean): Pair<Float, Float> {
        val rel = pos - o0
        if (oSize <= 0.01f) return pos to size
        // Stretches: spans most of the side and may change size
        if (canStretch && size >= oSize * 0.6f) return pos to (size + delta).coerceAtLeast(1f)
        val c = (rel + size / 2f) / oSize
        val shift = when {
            centred -> delta / 2f
            proportional -> delta * c
            c < 0.34f -> 0f
            c > 0.66f -> delta
            else -> delta / 2f
        }
        return pos + shift to size
    }
    // A slider's handle and stops keep their place along the track (its value), not an edge
    // In a picker the grid and the dial stay whole; only bars (the divider) stretch, the header stays on the left
    val canStretch = !fixed && !(centred && (type == NodeType.FRAME || type == NodeType.ELLIPSE))
    val pinLeft = centred && name in setOf("Label", "Headline", "Month")
    val (nx, nw) = if (pinLeft) x to w else axis(x, w, old.left, old.width, dw, canStretch, name == "Handle" || name == "Stop")
    val (ny, nh) = if (pinLeft) y to h else axis(y, h, old.top, old.height, dh, canStretch, false)
    val moved = copy(x = nx + (new.left - old.left), y = ny + (new.top - old.top))
    if (nw == w && nh == h) return moved
    // Stretch along with its points (paths) by the box change
    return moved.copy(x = moved.x, y = moved.y).let { m ->
        val from = Rect(m.x, m.y, m.x + w, m.y + h)
        m.scaledInto(from, Rect(m.x, m.y, m.x + nw, m.y + nh)).copy(cornerRadius = m.roundEnds(nw, nh))
    }
}

/** The corner radius for a new size: a pill stays a pill, any other corner keeps its measure. */
private fun Node.roundEnds(nw: Float, nh: Float): Float =
    if (cornerRadius > 0.5f && cornerRadius >= min(w, h) / 2f - 0.6f && cornerRadii.none { it >= 0f }) min(nw, nh) / 2f else cornerRadius

/** Shapes that would look broken if squashed: icons, circles, regular polygons, stars, pictures. */
private fun Node.keepsShape(): Boolean = when (type) {
    NodeType.POLYGON, NodeType.STAR, NodeType.IMAGE -> true
    NodeType.ELLIPSE -> abs(w - h) < 0.5f
    // Long bars (progress tracks, dividers, waves) may stretch; compact vectors (icons) may not
    NodeType.PATH, NodeType.LINE -> w > 0.01f && h > 0.01f && max(w, h) / min(w, h) < 3f
    else -> false
}


/** Index a dropped child should take inside an auto-layout parent based on its position. */
fun List<Node>.autoLayoutReorder(childId: String): List<Node> {
    val child = firstOrNull { it.id == childId } ?: return this
    val parent = child.parentId?.let { pid -> firstOrNull { it.id == pid } } ?: return this
    val lay = parent.layout ?: return this
    if (lay.direction == LayoutDirection.NONE) return this
    val horizontal = lay.direction == LayoutDirection.HORIZONTAL
    val siblings = filter { it.parentId == parent.id && it.id != childId }
    val cc = child.center()
    val target = siblings.firstOrNull { s -> if (horizontal) cc.x < s.center().x else cc.y < s.center().y }
    val m = toMutableList()
    m.removeAll { it.id == childId }
    if (target == null) {
        val lastIdx = m.indexOfLast { it.parentId == parent.id }
        m.add(if (lastIdx < 0) m.size else lastIdx + 1, child)
    } else {
        m.add(m.indexOfFirst { it.id == target.id }, child)
    }
    return m
}

fun List<Node>.normalized(): List<Node> = applyAutoLayout().normalizeGroups()

/**
 * [normalized], when the page was [before] a moment ago and was in order then: a change in one screen lays out that screen
 * only. (Layers added, taken away or put in another order: the whole page, as ever.)
 */
fun List<Node>.normalizedSince(before: List<Node>): List<Node> {
    if (size < 200 || size != before.size) return normalized()
    var changed = 0
    for (i in indices) { val a = this[i]; val b = before[i]; if (a !== b) { if (a.id != b.id || a.parentId != b.parentId) return normalized(); changed++ } }
    if (changed == 0) return this
    val at = HashMap<String, Int>(size * 2)
    for (i in indices) at[this[i].id] = i
    val root = IntArray(size) { -1 }
    fun rootOf(i: Int): Int {
        if (root[i] >= 0) return root[i]
        var r = i; var guard = 0
        while (guard++ < 400) { if (root[r] >= 0) { r = root[r]; break }; r = this[r].parentId?.let { at[it] } ?: break }
        // (all on the way up share it: the next one asks once)
        var k = i; guard = 0
        while (guard++ < 400 && root[k] < 0) { root[k] = r; k = this[k].parentId?.let { at[it] } ?: break }
        return r
    }
    val touched = HashSet<Int>()
    for (i in indices) if (this[i] !== before[i]) touched += rootOf(i)
    val mine = ArrayList<Int>()
    for (i in indices) if (rootOf(i) in touched) mine += i
    if (mine.size > size * 3 / 4) return normalized()
    val part = mine.map { this[it] }.normalized()
    if (part.size != mine.size) return normalized()
    val out = ArrayList(this)
    for (k in mine.indices) { if (part[k].id != this[mine[k]].id) return normalized(); out[mine[k]] = part[k] }
    return out
}


/** Even-odd point-in-polygon over several rings. */
fun List<List<Offset>>.pointInside(p: Offset): Boolean {
    var inside = false
    for (poly in this) {
        if (poly.size < 3) continue
        var j = poly.size - 1
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[j]
            if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) inside = !inside
            j = i
        }
    }
    return inside
}

/** Local bounds of a point path including its Bezier curves: [minX, minY, maxX, maxY]. */
fun Node.pathExtents(): FloatArray {
    if (smooth && points.none { it.hasHandles } && points.size >= 2) {
        val pts = pointContour(0f, 0f).segs.flatMap { it.samples }
        return floatArrayOf(pts.minOf { it.x }, pts.minOf { it.y }, pts.maxOf { it.x }, pts.maxOf { it.y })
    }
    var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
    fun add(x: Float, y: Float) { if (x < minX) minX = x; if (y < minY) minY = y; if (x > maxX) maxX = x; if (y > maxY) maxY = y }
    points.forEach { add(it.x, it.y) }
    val n = points.size
    val segCount = if (closed) n else n - 1
    for (i in 0 until segCount) {
        val a = points[i]
        val b = points[(i + 1) % n]
        if (a.ox == 0f && a.oy == 0f && b.ix == 0f && b.iy == 0f) continue
        val c1x = a.x + a.ox; val c1y = a.y + a.oy; val c2x = b.x + b.ix; val c2y = b.y + b.iy
        for (k in 1..23) {
            val t = k / 24f; val u = 1 - t
            add(
                u * u * u * a.x + 3 * u * u * t * c1x + 3 * u * t * t * c2x + t * t * t * b.x,
                u * u * u * a.y + 3 * u * u * t * c1y + 3 * u * t * t * c2y + t * t * t * b.y,
            )
        }
    }
    return floatArrayOf(minX, minY, maxX, maxY)
}

/**
 * Every layer of the file has a number of its own. The first designs of the app had pages that counted from one each: to Figma, to plugins
 * and to a layer on its way to another page two layers with one number are one. The later page's get new ones, always the same.
 */
fun Document.withOwnIds(): Document {
    val seen = HashSet<String>()
    if (pages.all { p -> p.nodes.all { seen.add(it.id) } }) return this
    seen.clear()
    return copy(pages = pages.map { p ->
        val new = HashMap<String, String>()
        for (n in p.nodes) if (!seen.add(n.id)) { var id = "${n.id}-${p.id}"; while (!seen.add(id)) id += "x"; new[n.id] = id }
        if (new.isEmpty()) return@map p
        fun at(id: String?) = id?.let { new[it] ?: it }
        p.copy(
            flows = p.flows.map { it.copy(frameId = at(it.frameId)!!) },
            nodes = p.nodes.map { n ->
                n.copy(id = at(n.id)!!, parentId = at(n.parentId), mainId = at(n.mainId), mockOf = at(n.mockOf), liveOf = at(n.liveOf),
                    reaction = n.reaction?.let { r -> r.copy(target = at(r.target)) }, interactions = n.interactions.map { r -> r.copy(target = at(r.target)) })
            },
        )
    })
}
