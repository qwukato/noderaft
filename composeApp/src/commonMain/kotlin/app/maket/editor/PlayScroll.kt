// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.core.DecayAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.splineBasedDecay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.center
import app.maket.model.descendantIds
import app.maket.ui.components.WheelGlide
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/** What a scrolled frame does past its end. Kept in files (a page's `protoEdge`): never rename. */
enum class ScrollEdge { AUTO, IOS, ANDROID, NONE }

/** How content is stretched past an end (Android): by [x], [y] (1 = not at all) away from the end it is held at. */
class Stretch(val x: Float, val y: Float, val fromRight: Boolean, val fromBottom: Boolean)

/** One axis of iOS or Android scrolling, away from any frame clock: position in, position out. */
object ScrollPhysics {
    /** UIScrollView's rubber band: how far content follows a finger that is [d] past the end of a view [dim] long. */
    fun rubber(d: Float, dim: Float): Float {
        val a = abs(d)
        val x = (1f - 1f / (a * 0.55f / dim.coerceAtLeast(1f) + 1f)) * dim
        return if (d < 0f) -x else x
    }

    /** The finger's distance that shows as [x] (the band caught while it springs back). */
    fun unrubber(x: Float, dim: Float): Float {
        val k = (abs(x) / dim.coerceAtLeast(1f)).coerceAtMost(0.98f)
        val d = dim / 0.55f * (1f / (1f - k) - 1f)
        return if (x < 0f) -d else d
    }

    /** UIScrollView's normal deceleration: 0.998 of the speed is left after each millisecond. */
    const val IOS_RATE = 2.002f
    /** The spring that brings content back, critically damped: about half a second, never past its place. */
    const val BACK = 11.5f

    /**
     * One step of iOS motion: decelerates inside [0, [end]], springs back outside. Exact for any [dt], so it runs the same
     * at 60 and at 240 Hz. Returns position and speed.
     */
    fun ios(p0: Float, v0: Float, end: Float, dt: Float): Pair<Float, Float> {
        var p = p0; var v = v0; var t = dt
        repeat(3) {
            if (t <= 0f) return p to v
            val edge = if (p < 0f || p <= 0f && v < 0f) 0f else if (p > end || p >= end && v > 0f) end else Float.NaN
            if (edge.isNaN()) {
                val e = exp(-IOS_RATE * t)
                val np = p + v * (1f - e) / IOS_RATE
                val wall = if (np < 0f) 0f else if (np > end) end else { return np to v * e }
                // Reaches the end within this step: the rest of it belongs to the spring
                val left = 1f - (wall - p) * IOS_RATE / v
                val used = (-kotlin.math.ln(left.coerceIn(1e-4f, 1f)) / IOS_RATE).coerceIn(0f, t)
                v *= exp(-IOS_RATE * used); p = wall; t -= used
            } else {
                val x = p - edge
                val c = v + BACK * x
                val e = exp(-BACK * t)
                val nx = (x + c * t) * e
                val nv = (v - BACK * c * t) * e
                // Flicked back in faster than the spring pulls: goes on scrolling from the end
                if (x != 0f && nx * x < 0f) { p = edge; v = nv; return p + (if (x > 0f) -0.01f else 0.01f) to nv }
                return edge + nx to nv
            }
        }
        return p to v
    }
}

/**
 * The scrolling of a prototype: which frames have moved and by how much, the finger's drag, the flick after it, the
 * wheel, and what happens past the ends — the rubber band of iOS or the stretch of Android.
 * Everything is in world units (dp of the design), whatever size the screen is shown at.
 */
class PlayScroll(
    private val scope: CoroutineScope,
    private val nodes: () -> List<Node>,
    /** The visible height of a frame (a screen taller than its device scrolls by itself). */
    private val viewH: (Node) -> Float,
    private val edge: (Node) -> ScrollEdge,
) {
    private class Axis(val vertical: Boolean, var chain: List<Node>, var owner: Node)

    /** Where each frame is, within its range. */
    private val at = HashMap<String, Offset>()
    /** How far past its end each frame is, as shown. */
    private val over = HashMap<String, Offset>()

    /** Offsets as drawn (iOS: past the end too), and Android's stretch. New maps only when something moved. */
    var offsets by mutableStateOf<Map<String, Offset>>(emptyMap()); private set
    var stretches by mutableStateOf<Map<String, Stretch>>(emptyMap()); private set

    private var job: Job? = null
    private var axes: List<Axis> = emptyList()
    private var speed = 0f
    private var rangesOf: List<Node>? = null
    private val ranges = HashMap<String, Offset>()
    private val byId = HashMap<String, Node>()

    private fun node(id: String): Node? { fresh(); return byId[id] }
    private fun fresh() {
        val l = nodes()
        if (rangesOf === l) return
        rangesOf = l; ranges.clear(); byId.clear()
        l.forEach { byId[it.id] = it }
    }

    /** How far [n] scrolls: its overflowing content, plus (in a device) what doesn't fit the screen. */
    fun range(n: Node): Offset {
        fresh()
        return ranges.getOrPut(n.id) {
            val r = scrollRange(nodes(), n)
            if (n.parentId == null) Offset(r.x, r.y + (n.h - viewH(n)).coerceAtLeast(0f)) else r
        }
    }

    private fun scrolls(n: Node) = n.type == NodeType.FRAME && n.visible && (n.overflow != 0 || n.parentId == null && n.h > viewH(n) + 0.5f)

    /**
     * The frames under [w] that can scroll, the innermost first, as designed. By place, not by what is painted there: the
     * gap between two cards scrolls the list as well. [shown] is the page as scrolled now.
     */
    fun under(shown: List<Node>, frameId: String, w: Offset): List<Node> {
        fresh()
        val tree = buildTree(shown)
        val out = ArrayList<Node>()
        fun visit(n: Node): Boolean {
            if (!n.visible || n.opacity <= 0.01f) return false
            val box = n.type == NodeType.FRAME
            val inside = !box || n.hitBounds(w)
            if (box && n.clip && !inside) return false
            for (k in tree[n.id].orEmpty().asReversed()) if (visit(k)) { if (scrolls(n) && inside) byId[n.id]?.let { out += it }; return true }
            // A panel with a fill of its own stops the finger; a lone layer over a list (a hotspot, a divider) doesn't
            if (!scrolls(n) || !inside || range(n).getDistance() < 0.5f) return box && inside && n.fills.any { it.visible }
            byId[n.id]?.let { out += it }
            return true
        }
        shown.firstOrNull { it.id == frameId }?.let { f ->
            for (k in tree[f.id].orEmpty().asReversed()) if (visit(k)) break
            if (scrolls(f)) byId[f.id]?.let { out += it }
        }
        return out.filter { range(it).let { r -> r.x > 0.5f || r.y > 0.5f } }
    }

    private fun Node.hitBounds(w: Offset): Boolean {
        val p = if (rotation == 0f) w else app.maket.model.rotatePoint(w, center(), -rotation)
        return p.x >= x && p.x <= x + this.w && p.y >= y && p.y <= y + h
    }

    private fun Offset.on(v: Boolean) = if (v) y else x
    private fun Offset.with(v: Boolean, k: Float) = if (v) copy(y = k) else copy(x = k)
    private fun dim(n: Node, v: Boolean) = if (v) (if (n.parentId == null) viewH(n) else n.h) else n.w
    private fun pos(id: String) = at[id] ?: Offset.Zero
    private fun out(id: String) = over[id] ?: Offset.Zero

    private fun publish() {
        val m = HashMap<String, Offset>()
        val s = HashMap<String, Stretch>()
        for (id in at.keys + over.keys) {
            val p = pos(id); val o = out(id)
            val n = node(id) ?: continue
            if (o == Offset.Zero || edge(n) != ScrollEdge.ANDROID) { (p + o).let { if (it != Offset.Zero) m[id] = it } }
            else {
                if (p != Offset.Zero) m[id] = p
                fun k(v: Boolean) = 1f + 0.085f * (1f - exp(-3.6f * abs(o.on(v)) / dim(n, v).coerceAtLeast(1f)))
                s[id] = Stretch(k(false), k(true), o.x > 0f, o.y > 0f)
            }
        }
        if (m != offsets) offsets = m
        if (s.isNotEmpty() || stretches.isNotEmpty()) stretches = s
    }

    /** Stops whatever still moves under the finger that has come down; true when it was going (that touch isn't a tap). */
    fun grab(): Boolean {
        val going = job?.isActive == true && speed > 30f
        job?.cancel(); job = null
        wheelX.stop(); wheelY.stop()
        speed = 0f
        return going || over.values.any { it.getDistance() > 2f }
    }

    /**
     * A drag begins over [under]; [d] is the way the content is to go (against the finger). Picks who scrolls: along the
     * main direction, the innermost frame that still can, else the innermost at all — it shows its end.
     * False: nothing here scrolls that way, the finger is free for something else.
     */
    fun begin(under: List<Node>, d: Offset): Boolean {
        fun axis(v: Boolean): Axis? {
            val chain = under.filter { range(it).on(v) > 0.5f }
            if (chain.isEmpty()) return null
            val s = d.on(v)
            val able = chain.firstOrNull { n -> val p = pos(n.id).on(v); if (s >= 0f) p < range(n).on(v) - 0.5f else p > 0.5f }
            val held = chain.firstOrNull { abs(out(it.id).on(v)) > 0.5f }
            return Axis(v, chain, held ?: able ?: chain.first())
        }
        val vertical = abs(d.y) >= abs(d.x)
        val main = axis(vertical)
        val side = axis(!vertical)
        axes = when {
            // Both ways in one frame, and the finger goes slantwise: it moves freely
            main != null && side != null && main.owner.id == side.owner.id && min(abs(d.x), abs(d.y)) > max(abs(d.x), abs(d.y)) * 0.4f -> listOf(main, side)
            main != null -> listOf(main)
            side != null && min(abs(d.x), abs(d.y)) > max(abs(d.x), abs(d.y)) * 0.6f -> listOf(side)
            else -> emptyList()
        }
        return axes.isNotEmpty()
    }

    /** The finger moved the content by [d]. */
    fun drag(d: Offset) {
        for (a in axes) { val k = d.on(a.vertical); if (k != 0f) dragAxis(a, k) }
        publish()
    }

    private fun move(n: Node, v: Boolean, d: Float): Float {
        val p = pos(n.id)
        val to = (p.on(v) + d).coerceIn(0f, range(n).on(v))
        at[n.id] = p.with(v, to)
        return d - (to - p.on(v))
    }

    private fun dragAxis(a: Axis, d0: Float) {
        val v = a.vertical
        var d = d0
        // What is pulled out goes back first
        val o = out(a.owner.id).on(v)
        if (o != 0f) {
            val dm = dim(a.owner, v)
            val raw = ScrollPhysics.unrubber(o, dm)
            val next = raw + d
            if (raw * next > 0f) { over[a.owner.id] = out(a.owner.id).with(v, ScrollPhysics.rubber(next, dm)); return }
            over[a.owner.id] = out(a.owner.id).with(v, 0f)
            d = next
        }
        d = move(a.owner, v, d)
        if (abs(d) < 0.001f) return
        // Android hands what is left to the frame around; iOS keeps the finger with the one it began on
        if (edge(a.owner) != ScrollEdge.IOS) for (n in a.chain.dropWhile { it.id != a.owner.id }.drop(1)) {
            val left = move(n, v, d)
            if (left != d) a.owner = n
            d = left
            if (abs(d) < 0.001f) return
        }
        if (edge(a.owner) != ScrollEdge.NONE) over[a.owner.id] = out(a.owner.id).with(v, ScrollPhysics.rubber(d, dim(a.owner, v)))
    }

    /** The finger left with the content going at [v] a second. */
    fun release(v: Offset) {
        val runs = axes.map { a -> Run(a, v.on(a.vertical).coerceIn(-9000f, 9000f)) }
        axes = emptyList()
        // Whatever else was caught half way back goes home too
        val rest = over.filter { (id, o) -> o != Offset.Zero && runs.none { it.a.owner.id == id } }.keys.mapNotNull { node(it) }
            .flatMap { n -> listOf(true, false).filter { out(n.id).on(it) != 0f }.map { Run(Axis(it, listOf(n), n), 0f) } }
        start(runs + rest)
    }

    private inner class Run(val a: Axis, var v: Float) {
        var decay: DecayAnimation<Float, androidx.compose.animation.core.AnimationVector1D>? = null
        var since = 0L
        var last = 0f
        var done = false

        fun step(dt: Float) {
            val n = a.owner
            val ax = a.vertical
            val end = range(n).on(ax)
            if (edge(n) == ScrollEdge.IOS) {
                val (np, nv) = ScrollPhysics.ios(pos(n.id).on(ax) + out(n.id).on(ax), v, end, dt)
                v = nv
                val inside = np.coerceIn(0f, end)
                at[n.id] = pos(n.id).with(ax, inside)
                over[n.id] = out(n.id).with(ax, np - inside)
                if (abs(np - inside) < 0.25f && abs(v) < 12f) { over[n.id] = out(n.id).with(ax, 0f); done = true }
                return
            }
            // Android: the platform's own fling curve, then the spring of what is stretched
            val o = out(n.id).on(ax)
            if (o != 0f) {
                val w = 13f
                val c = v + w * o
                val e = exp(-w * dt)
                val no = (o + c * dt) * e
                v = (v - w * c * dt) * e
                if (no * o < 0f || abs(no) < 0.3f && abs(v) < 12f) { over[n.id] = out(n.id).with(ax, 0f); done = true } else over[n.id] = out(n.id).with(ax, no)
                return
            }
            val d = decay ?: DecayAnimation(Fling, Float.VectorConverter, 0f, v).also { decay = it; since = 0L; last = 0f }
            since += (dt * 1e9f).toLong()
            val now = d.getValueFromNanos(since)
            v = d.getVelocityVectorFromNanos(since).value
            var left = move(n, ax, now - last)
            last = now
            if (abs(left) > 0.001f) {
                for (p in a.chain.dropWhile { it.id != n.id }.drop(1)) { val r = move(p, ax, left); if (r != left) { a.owner = p; left = r; break } }
                if (abs(left) > 0.001f) {
                    decay = null
                    // The end takes the blow
                    if (edge(a.owner) == ScrollEdge.NONE || abs(v) < 60f) done = true
                    else { v *= 0.55f; over[a.owner.id] = out(a.owner.id).with(ax, if (left > 0f) 0.5f else -0.5f) }
                }
            } else if (since >= d.durationNanos || abs(v) < 8f) done = true
        }
    }

    private fun start(runs: List<Run>) {
        job?.cancel()
        // A slow lift isn't a flick
        for (r in runs) if (abs(r.v) < 45f) { r.v = 0f; if (out(r.a.owner.id).on(r.a.vertical) == 0f) r.done = true }
        if (runs.all { it.done }) { publish(); return }
        job = scope.launch {
            var last = 0L
            while (runs.any { !it.done }) withFrameNanos { now ->
                val dt = if (last == 0L) 1f / 120f else ((now - last) / 1e9f).coerceIn(0.0005f, 0.05f)
                last = now
                runs.forEach { if (!it.done) it.step(dt) }
                speed = runs.maxOf { if (it.done) 0f else abs(it.v) }
                publish()
            }
            speed = 0f
        }
    }

    // ------------------------------------------------ wheel and touchpad

    private var turned: List<Node> = emptyList()
    private fun wheelMove(v: Boolean, d0: Float): Boolean {
        var d = d0
        for (n in turned) { if (range(n).on(v) <= 0.5f) continue; d = move(n, v, d); if (abs(d) < 0.001f) break }
        publish()
        return d != d0
    }
    private val wheelX = WheelGlide(scope) { wheelMove(false, it) }
    private val wheelY = WheelGlide(scope) { wheelMove(true, it) }

    /** The wheel turned over [under]; [fine]: a touchpad. */
    fun wheel(under: List<Node>, d: Offset, fine: Boolean) {
        job?.cancel()
        if (over.values.any { it != Offset.Zero }) { over.clear(); publish() }
        turned = under
        // A plain wheel over a strip that only goes sideways moves it sideways
        val side = d.x == 0f && under.firstOrNull()?.let { range(it).y <= 0.5f && range(it).x > 0.5f } == true && under.none { range(it).y > 0.5f }
        if (side) wheelX.add(d.y, fine) else {
            if (d.x != 0f) wheelX.add(d.x, fine)
            if (d.y != 0f) wheelY.add(d.y, fine)
        }
    }

    // ------------------------------------------------ from the prototype itself

    fun position(id: String): Offset = pos(id)

    fun jump(id: String, to: Offset) {
        val n = node(id) ?: return
        val r = range(n)
        at[id] = Offset(to.x.coerceIn(0f, r.x), to.y.coerceIn(0f, r.y)); over.remove(id)
        publish()
    }

    /** Runs [block] in place of a flick (scroll to a layer): a touch stops it. */
    fun animate(block: suspend CoroutineScope.() -> Unit) { job?.cancel(); speed = 0f; job = scope.launch(block = block) }

    /** Glides whatever is scrolled down in the screen [frameId] to its top; false when all of it is there already. */
    fun toTop(frameId: String): Boolean {
        val ids = nodes().descendantIds(frameId) + frameId
        val down = at.filter { (id, p) -> id in ids && p.y > 1f }.toMap()
        if (down.isEmpty()) return false
        animate {
            androidx.compose.animation.core.animate(1f, 0f, animationSpec = androidx.compose.animation.core.tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { k, _ ->
                down.forEach { (id, p) -> at[id] = Offset(p.x, p.y * k) }
                publish()
            }
        }
        return true
    }

    /** Back to the top: these frames, or all of them. */
    fun reset(ids: Set<String>? = null) {
        if (ids == null) { job?.cancel(); at.clear(); over.clear() } else { ids.forEach { at.remove(it); over.remove(it) } }
        publish()
    }

    private companion object { val Fling = splineBasedDecay<Float>(Density(1f)) }
}

/** The way past the ends for "auto": as on the phone this screen is for, else as on the one it runs on. */
fun autoEdge(kind: app.maket.model.DeviceKind?, frame: Node?, all: List<Node>): ScrollEdge {
    when (kind) {
        app.maket.model.DeviceKind.IPHONE, app.maket.model.DeviceKind.WATCH -> return ScrollEdge.IOS
        app.maket.model.DeviceKind.ANDROID -> return ScrollEdge.ANDROID
        else -> {}
    }
    if (frame != null) {
        val ids = all.descendantIds(frame.id)
        val libs = all.filter { it.id in ids && it.libKey != null }.map { it.libKey!! }
        val ios = libs.count { it.startsWith("ios-") }
        if (ios > 0) return if (ios * 2 >= libs.size) ScrollEdge.IOS else ScrollEdge.ANDROID
        if (libs.isNotEmpty()) return ScrollEdge.ANDROID
        val dev = app.maket.model.PlayDevice.matching(frame.w, frame.h, frame.name)?.kind
        if (dev == app.maket.model.DeviceKind.IPHONE) return ScrollEdge.IOS
        if (dev == app.maket.model.DeviceKind.ANDROID) return ScrollEdge.ANDROID
        if (frame.name.contains("iPhone", true) || frame.name.contains("iPad", true) || frame.name.contains("iOS", true)) return ScrollEdge.IOS
    }
    return if (app.maket.platform.systemName.startsWith("i")) ScrollEdge.IOS else ScrollEdge.ANDROID
}
