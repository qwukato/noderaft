// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import app.maket.model.Key
import app.maket.model.Node
import app.maket.model.NodeMotion
import app.maket.model.NodeType
import app.maket.model.Val
import app.maket.model.ancestors
import app.maket.model.center
import app.maket.model.has3d
import app.maket.model.project3d
import app.maket.model.rotateVector
import app.maket.model.timeOf
import app.maket.model.toView
import app.maket.model.unproject3d
import app.maket.motion.MProps
import app.maket.motion.SAME
import app.maket.motion.WayBetween
import app.maket.motion.at
import app.maket.motion.track
import app.maket.motion.tracks
import app.maket.motion.valueAt
import app.maket.motion.withTracks
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.components.altHeld
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

// The canvas in Motion mode: the way a layer goes, drawn over the design and bent by hand, the point it turns around, and making
// things larger by their corners.

/** The way a layer goes, as it lies on the canvas now. */
internal class Way(val node: Node, val keys: List<Key>, private val at: (Offset) -> Offset, private val back: (Offset) -> Offset?) {
    /** Where a value of Position is on the page, and the value of a place. */
    fun place(v: List<Float>): Offset = at(Offset(v[0], v[1]))
    fun value(p: Offset): Offset? = back(p)
}

/** What of the way is under the finger: a key's place, or a handle it is bent by. */
internal class WayHit(val key: Int, /** 0 the place itself, 1 the handle before it, 2 after. */ val part: Int)

/** The way of the picked layer, when it has one and its timeline is open. */
internal fun EditorState.way(): Way? {
    val desk = motion
    if (!desk.on || desk.playing || editingTextId != null || editingPathId != null) return null
    val id = selection.singleOrNull() ?: return null
    val rest = restMap[id] ?: return null
    if (restMap.timeOf(id) != desk.rootId) return null
    val t = rest.track(MProps.MOVE)?.takeIf { !it.off && it.keys.size > 1 } ?: return null
    val stand = desk.moment?.stands?.get(id) ?: return null
    val seen = nodeMap[id] ?: return null
    val m = rest.motion ?: NodeMotion()
    val n = stand.laid
    val start = n.center() + rotateVector(Offset((m.ox - 0.5f) * n.w, (m.oy - 0.5f) * n.h), n.rotation)
    val up = nodeMap.ancestors(seen)
    return Way(rest, t.keys, { v -> nodeMap.toView(seen, stand.around.map(start + v), self = false) }, { p ->
        var q: Offset? = p
        for (a in up.asReversed()) if (a.has3d()) q = q?.let { a.unproject3d(it) }
        q?.let { stand.around.back(it) - start }
    })
}

/** The key of the way whose handles are out: the picked one, or the one the playhead stands on. */
private fun EditorState.wayKey(w: Way): Int {
    val p = motion.keys.firstOrNull { it.node == w.node.id && it.prop == MProps.MOVE }
    val t = p?.t ?: motion.time
    return w.keys.indexOfFirst { abs(it.t - t) < SAME }
}

/** Where its handles are, by way of values: before and after. */
private fun Key.handle(part: Int): List<Float>? = if (bend.size != 4) null else if (part == 1) listOf(at.v[0] + bend[0], at.v[1] + bend[1]) else listOf(at.v[0] + bend[2], at.v[1] + bend[3])

/** The point the picked layer turns and grows around, when it can be moved: on the page of its properties. */
internal fun EditorState.pivotPoint(): Offset? {
    val desk = motion
    if (!desk.on || desk.playing || desk.pane != MotionPane.LAYER || editingTextId != null || editingPathId != null) return null
    val n = selectedNodes.singleOrNull()?.takeIf { it.parentId != null } ?: return null
    if (restMap.timeOf(n.id) != desk.rootId) return null
    val m = n.motion ?: NodeMotion()
    return nodeMap.toView(n, n.center() + rotateVector(Offset((m.ox - 0.5f) * n.w, (m.oy - 0.5f) * n.h), n.rotation))
}

internal fun EditorState.wayAt(p: Offset, touch: Boolean): WayHit? {
    val w = way() ?: return null
    val r = (if (touch) 20f else 9f) * density
    val k = wayKey(w)
    if (k >= 0) for (part in 1..2) { if (part == 1 && k == 0 || part == 2 && k == w.keys.lastIndex) continue; val h = w.keys[k].handle(part) ?: continue; if ((toScreen(w.place(h)) - p).getDistance() <= r) return WayHit(k, part) }
    // (the key at the playhead is the layer itself: it is dragged as ever)
    return w.keys.indices.filter { !(abs(w.keys[it].t - motion.time) < SAME) }.map { it to (toScreen(w.place(w.keys[it].at.v)) - p).getDistance() }.filter { it.second <= r * 0.8f }.minByOrNull { it.second }?.let { WayHit(it.first, 0) }
}

private fun EditorState.setWay(w: Way, live: Boolean, f: (List<Key>) -> List<Key>) {
    val g: (Node) -> Node = { n -> n.withTracks(n.tracks.map { if (it.prop == MProps.MOVE) it.copy(keys = f(it.keys)) else it }) }
    if (live) motion.editLive(listOf(w.node.id), g) else motion.edit(listOf(w.node.id), null, g)
}

/** The way through key [i] made round: its handles along the line between its neighbours; or straight again. */
internal fun EditorState.bendWay(i: Int) {
    val w = way() ?: return
    setWay(w, live = false) { ks -> ks.mapIndexed { k, x -> if (k != i) x else if (x.bend.isNotEmpty()) x.copy(bend = emptyList()) else x.copy(bend = roundAt(ks, i)) } }
    Haptics.play(Haptic.CONFIRM)
}

private fun roundAt(ks: List<Key>, i: Int): List<Float> {
    val a = ks.getOrNull(i - 1)?.at?.v; val c = ks.getOrNull(i + 1)?.at?.v; val b = ks[i].at.v
    val p = a ?: b; val q = c ?: b
    var dx = q[0] - p[0]; var dy = q[1] - p[1]
    // At an end: a little aside, so that there is a bend to see
    if (a == null || c == null) { val x = dx; dx = dx * 0.8f - dy * 0.45f; dy = dy * 0.8f + x * 0.45f }
    val l = hypot(dx, dy).coerceAtLeast(0.01f)
    val before = a?.let { hypot(b[0] - it[0], b[1] - it[1]) / 3f } ?: 0f; val after = c?.let { hypot(b[0] - it[0], b[1] - it[1]) / 3f } ?: 0f
    return listOf(-dx / l * before, -dy / l * before, dx / l * after, dy / l * after)
}

/** A key of the way, a handle of it, or the turning point, dragged. True: it was taken. */
internal suspend fun AwaitPointerEventScope.motionGesture(state: EditorState, down: PointerInputChange, touch: Boolean): Boolean {
    val desk = state.motion
    val pivot = state.pivotPoint()?.takeIf { (state.toScreen(it) - down.position).getDistance() <= (if (touch) 20f else 10f) * state.density }
    val hit = if (pivot != null) null else state.wayAt(down.position, touch) ?: return false
    val w = if (hit != null) state.way() else null
    if (pivot == null && w == null) return false
    val ctrl = currentEvent.keyboardModifiers.let { it.isCtrlPressed || it.isMetaPressed }
    down.consume()
    val n = state.selectedNodes.single()
    var moved = false
    val start = w?.keys
    val slop = if (touch) viewConfiguration.touchSlop else 3f
    while (true) {
        val ev = awaitPointerEvent()
        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
        if (!c.pressed) { c.consume(); break }
        if (!moved) { if ((c.position - down.position).getDistance() < slop) { c.consume(); continue }; moved = true; state.checkpoint(); state.interacting = true }
        val p = state.toWorld(c.position)
        if (pivot != null) {
            val q = state.fromView(n, p)
            if (q != null) {
                val d = rotateVector(q - n.center(), -n.rotation)
                // Sticks to the corners, the sides and the middle
                fun stick(v: Float, size: Float): Float { val near = listOf(0f, 0.5f, 1f).minBy { abs(it - v) }; return if (abs(near - v) * size * state.scale < 7f * state.density) near else (v * 1000f).roundToInt() / 1000f }
                val x = stick(d.x / n.w.coerceAtLeast(0.01f) + 0.5f, n.w); val y = stick(d.y / n.h.coerceAtLeast(0.01f) + 0.5f, n.h)
                val m = state.restMap[n.id]?.motion ?: NodeMotion()
                if (m.ox != x || m.oy != y) { if (x in listOf(0f, .5f, 1f) && y in listOf(0f, .5f, 1f)) Haptics.play(Haptic.TICK); desk.editLive(listOf(n.id)) { it.copy(motion = (it.motion ?: NodeMotion()).copy(ox = x, oy = y)) } }
            }
        } else {
            val i = hit!!.key
            // (the finger doesn't cover what it moves: counted from where it was taken)
            val from = w!!.value(state.toWorld(down.position)) ?: continue
            val to = w.value(p) ?: continue
            val d = to - from
            state.setWay(w, live = true) { _ ->
                start!!.mapIndexed { k, x ->
                    if (k != i) x
                    // Ctrl pulls handles out of a key, as with the pen
                    else if (hit.part == 0 && ctrl) x.copy(bend = listOf(-d.x, -d.y, d.x, d.y))
                    else if (hit.part == 0) x.copy(at = Val(listOf((x.at.v[0] + d.x).roundToInt().toFloat(), (x.at.v[1] + d.y).roundToInt().toFloat())))
                    else {
                        // The other handle turns with this one and keeps its length, unless Alt breaks them
                        val o = (hit.part - 1) * 2; val hx = x.bend[o] + d.x; val hy = x.bend[o + 1] + d.y
                        val ox = x.bend[2 - o]; val oy = x.bend[3 - o]; val l = hypot(hx, hy); val ol = hypot(ox, oy)
                        val (px, py) = if (ev.keyboardModifiers.altHeld || l < 0.01f) ox to oy else -hx / l * ol to -hy / l * ol
                        x.copy(bend = if (o == 0) listOf(hx, hy, px, py) else listOf(px, py, hx, hy))
                    }
                }
            }
        }
        c.consume()
    }
    state.interacting = false
    if (!moved && hit != null && w != null) {
        // A tap: there; another one: round or straight
        val t = w.keys[hit.key].t
        if (KeyRef(n.id, MProps.MOVE, t) in desk.keys && hit.part == 0) state.bendWay(hit.key)
        else { desk.keys = setOf(KeyRef(n.id, MProps.MOVE, t)); desk.clip = null; Haptics.play(Haptic.TICK) }
    } else if (moved && hit != null && w != null) desk.keys = setOf(KeyRef(n.id, MProps.MOVE, w.keys[hit.key].t))
    return true
}

/** The place on the plane of [n] that shows at [p]. */
private fun EditorState.fromView(n: Node, p: Offset): Offset? {
    var q: Offset? = p
    for (a in nodeMap.ancestors(n).asReversed()) if (a.has3d()) q = q?.let { a.unproject3d(it) }
    return if (n.has3d()) q?.let { n.unproject3d(it) } else q
}

/** What lies over the canvas in Motion mode. */
internal fun DrawScope.drawMotion(state: EditorState, primary: Color, onPrimary: Color, red: Color, surface: Color) {
    val desk = state.motion
    if (!desk.on) return
    val d = state.density
    // What is recorded is framed in red
    desk.root?.let { r ->
        if (desk.recording && !desk.playing && r.rotation == 0f) {
            val a = state.toScreen(Offset(r.x, r.y)); val b = state.toScreen(Offset(r.x + r.w, r.y + r.h)); val o = 3f * d
            drawRoundRect(red.copy(alpha = red.alpha * 0.8f), Offset(a.x - o, a.y - o), Size(b.x - a.x + o * 2f, b.y - a.y + o * 2f), androidx.compose.ui.geometry.CornerRadius(r.cornerRadius * state.scale + o), style = Stroke(1.5f * d))
        }
    }
    val w = state.way()
    if (w != null) {
        val ks = w.keys
        val path = Path(); var first = true
        // Dots as far apart as it goes in the same time: close together it is slow
        val dots = ArrayList<Offset>()
        for (i in 1 until ks.size) {
            val a = ks[i - 1]; val b = ks[i]
            val way = WayBetween(a, b)
            val bent = a.bend.size == 4 || b.bend.size == 4
            val n = if (bent) 28 else 1
            for (s in 0..n) { val p = state.toScreen(w.place(way.at(s / n.toFloat()).v)); if (first) { path.moveTo(p.x, p.y); first = false } else path.lineTo(p.x, p.y) }
            if (b.ease.hold) continue
            val every = max(1000f / 30f, (b.t - a.t) / 40f); var t = every
            while (t < b.t - a.t - 1f) { dots += state.toScreen(w.place(way.at(b.ease.at(t / (b.t - a.t))).v)); t += every }
        }
        drawPath(path, primary.copy(alpha = primary.alpha * 0.35f), style = Stroke(1.5f * d))
        for (p in dots) drawCircle(primary.copy(alpha = primary.alpha * 0.7f), 1.5f * d, p)
        val out = state.wayKey(w)
        if (out >= 0) for (part in 1..2) {
            if (part == 1 && out == 0 || part == 2 && out == ks.lastIndex) continue
            val h = ks[out].handle(part) ?: continue
            val p = state.toScreen(w.place(ks[out].at.v)); val q = state.toScreen(w.place(h))
            drawLine(primary, p, q, 1f * d); drawCircle(surface, 5f * d, q); drawCircle(primary, 5f * d, q, style = Stroke(1.5f * d))
        }
        ks.forEachIndexed { i, k ->
            val p = state.toScreen(w.place(k.at.v)); val on = KeyRef(w.node.id, MProps.MOVE, k.t) in desk.keys; val r = (if (on) 5.5f else 4.5f) * d
            rotate(45f, p) { drawRect(if (on || i == out) primary else surface, Offset(p.x - r, p.y - r), Size(r * 2f, r * 2f)); drawRect(primary, Offset(p.x - r, p.y - r), Size(r * 2f, r * 2f), style = Stroke(1.5f * d)) }
        }
    }
    state.pivotPoint()?.let { v ->
        val p = state.toScreen(v)
        drawCircle(surface.copy(alpha = surface.alpha * 0.9f), 8f * d, p); drawCircle(primary, 8f * d, p, style = Stroke(1.5f * d))
        drawLine(primary, Offset(p.x - 12f * d, p.y), Offset(p.x + 12f * d, p.y), 1.5f * d); drawLine(primary, Offset(p.x, p.y - 12f * d), Offset(p.x, p.y + 12f * d), 1.5f * d)
    }
}

// ------------------------------------------------------------------ larger and smaller by the handles

/** Layers being made larger by a handle on the timeline: their scale gets keys, around the point each grows from. */
internal class Growing(val at: Offset, val from: Offset, val turn: Float, val was: Map<String, Val>, val t: Float)

/**
 * Whether handle [h] scales the picked layers by keys: the corners do (a picture of the layer grows, its corners and lines with
 * it); the sides of one plain shape change its size, as in the design.
 */
internal fun EditorState.growing(h: Handle, ids: List<String>, world: Offset): Growing? {
    val desk = motion
    if (!desk.on || ids.isEmpty()) return null
    val rest = restMap
    val l = ids.map { rest[it] ?: return null }
    if (l.any { it.parentId == null || rest.timeOf(it.id) != desk.rootId }) return null
    fun has(n: Node, p: String) = n.track(p)?.let { !it.off && it.keys.isNotEmpty() } == true
    if (!desk.recording && l.any { !has(it, MProps.SCALE) }) return null
    val one = l.singleOrNull()
    if (one != null && has(one, MProps.SIZE) && !has(one, MProps.SCALE)) return null
    val picture = one == null || one.type == NodeType.GROUP || one.libKey != null || one.mainId != null
    if (!picture && (h.hx == 0 || h.hy == 0)) return null
    val seen = one?.let { nodeMap[it.id] }
    val m = one?.motion ?: NodeMotion()
    val at = if (seen != null) nodeMap.toView(seen, seen.center() + rotateVector(Offset((m.ox - 0.5f) * seen.w, (m.oy - 0.5f) * seen.h), seen.rotation)) else selectionViewBounds?.center ?: return null
    // Taken right at the point it grows from: counted from the middle then
    val from = if ((world - at).getDistance() * scale < 12f * density) selectionViewBounds?.center?.let { c -> if ((world - c).getDistance() * scale < 12f * density) return null else c } ?: return null else at
    return Growing(from, world, seen?.rotation ?: 0f, l.associate { it.id to (it.valueAt(MProps.SCALE, desk.time) ?: Val(listOf(1f, 1f))) }, desk.time)
}

/** The handle is at [world] now: by how much the layers are larger. Returns what to say beside them. */
internal fun EditorState.grow(g: Growing, h: Handle, world: Offset, free: Boolean): String {
    val a = rotateVector(g.from - g.at, -g.turn); val b = rotateVector(world - g.at, -g.turn)
    val both = h.hx != 0 && h.hy != 0
    var kx = if (abs(a.x) > 0.5f) b.x / a.x else 1f; var ky = if (abs(a.y) > 0.5f) b.y / a.y else 1f
    if (both && !free) { val k = (a.x * b.x + a.y * b.y) / (a.x * a.x + a.y * a.y).coerceAtLeast(0.01f); kx = k; ky = k }
    if (!both) { if (h.hx == 0) kx = 1f else ky = 1f }
    fun neat(v: Float) = (v * 100f).roundToInt().let { if (it == 0) 1 else it } / 100f
    var said = ""
    motion.editLive(g.was.keys) { n ->
        val w = g.was.getValue(n.id).v
        val v = Val(listOf(neat(w[0] * kx), neat(w[1] * ky)))
        said = if (abs(v.v[0] - v.v[1]) < 0.001f) "${(v.v[0] * 100f).roundToInt()}%" else "${(v.v[0] * 100f).roundToInt()} × ${(v.v[1] * 100f).roundToInt()}%"
        motion.keyedNow(n, MProps.SCALE, v, Val(w))
    }
    return said
}
