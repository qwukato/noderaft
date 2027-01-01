// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.motion

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import app.maket.model.ClipBy
import app.maket.model.ClipPhase
import app.maket.model.Key
import app.maket.model.MotionClip
import app.maket.model.MotionStart
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Pose
import app.maket.model.TextAlignment
import app.maket.model.TextPart
import app.maket.model.Timeline
import app.maket.model.Track
import app.maket.model.Trim
import app.maket.model.applyConstraints
import app.maket.model.bounds
import app.maket.model.center
import app.maket.model.moves
import app.maket.model.normalized
import app.maket.model.ownerFrom
import app.maket.model.ownsTime
import app.maket.model.place
import app.maket.model.rotateVector
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** A move and a turn of the page: where a point of a design gets to. */
internal class Rigid(val deg: Float, private val c: Float, private val s: Float, private val tx: Float, private val ty: Float) {
    fun map(p: Offset) = Offset(c * p.x - s * p.y + tx, s * p.x + c * p.y + ty)
    fun back(p: Offset): Offset { val x = p.x - tx; val y = p.y - ty; return Offset(c * x + s * y, -s * x + c * y) }
    val still: Boolean get() = deg == 0f && tx == 0f && ty == 0f

    /** First [o], then this. */
    fun after(o: Rigid): Rigid { val m = map(Offset(o.tx, o.ty)); return if (o.still) this else Rigid(deg + o.deg, c * o.c - s * o.s, s * o.c + c * o.s, m.x, m.y) }

    companion object {
        val None = Rigid(0f, 1f, 0f, 0f, 0f)
        /** Turned around [p] by [deg], then moved by [d]. */
        fun of(deg: Float, p: Offset, d: Offset): Rigid {
            if (deg == 0f) return if (d == Offset.Zero) None else Rigid(0f, 1f, 0f, d.x, d.y)
            val a = deg * PI.toFloat() / 180f; val c = cos(a); val s = sin(a)
            return Rigid(deg, c, s, p.x - (c * p.x - s * p.y) + d.x, p.y - (s * p.x + c * p.y) + d.y)
        }
    }
}

/** How a layer came to lie where it does at a moment: needed to take a change of it back to its keys or its design. */
internal class Stand(
    /** What the layers around it do. */
    val around: Rigid,
    /** The layer with its own values of that moment, laid out, not yet moved. */
    val laid: Node,
    val move: Offset, val turn: Float, val sx: Float, val sy: Float,
    /** The same of its ready-made animations. */
    val clipMove: Offset, val clipTurn: Float, val clipSx: Float, val clipSy: Float,
)

/** A page at a moment of its timelines. */
class Moment internal constructor(val nodes: List<Node>, internal val stands: Map<String, Stand>, /** Where every timeline that goes stood. */ val times: Map<String, Float> = emptyMap())

/**
 * The layers of a page and all that moves on it. [at] tells what the page looks like at a moment; a layer that nothing happens
 * to is the very same object, so that only what moves is worked out and painted anew.
 * [fit] measures texts whose words or size change (none where nothing is ever measured).
 */
class MotionScene(val nodes: List<Node>, private val fit: ((List<Node>) -> List<Node>)? = null) {
    private val index = HashMap<String, Int>(nodes.size * 2)
    private val byId = HashMap<String, Node>(nodes.size * 2)
    private val kids = HashMap<String, ArrayList<Int>>()

    /** A layer with something to do, and whose time it goes by. */
    private class Mover(val i: Int, val owner: String, val values: List<Pair<MProp, Track>>, val moves: Map<String, Track>, val clips: List<MotionClip>)
    private val movers = ArrayList<Mover>()
    private val moverOf = HashMap<String, Mover>()
    private val owners = LinkedHashSet<String>()

    /** Where the walk over the layers starts: the topmost one that moves, and all inside. */
    private val tops = ArrayList<Int>()

    init {
        for (i in nodes.indices) { val n = nodes[i]; index[n.id] = i; byId[n.id] = n; n.parentId?.let { kids.getOrPut(it) { ArrayList() } += i } }
        for (i in nodes.indices) {
            val n = nodes[i]
            val line = n.timeline
            if (line != null && line.sounds.any { !it.off } && n.ownsTime()) owners += n.id
            if (line != null && line.own.isNotEmpty() && n.ownsTime()) put(Mover(i, n.id, line.own.values(), emptyMap(), emptyList()))
            if (n.parentId == null || !n.moves) continue
            val owner = byId.ownerFrom(n.parentId) ?: continue
            val m = n.motion!!
            val live = m.tracks.filter { !it.off && it.keys.isNotEmpty() }
            put(Mover(i, owner, live.values(), live.filter { it.prop in MProps.moves }.associateBy { it.prop }, m.clips.filter { !it.off }))
        }
        for (m in movers) {
            var p = nodes[m.i].parentId; var inside = false; var guard = 0
            while (p != null && guard++ < 400) { if (p in moverOf) { inside = true; break }; p = byId[p]?.parentId }
            if (!inside) { val i = m.i; if (tops.lastOrNull() != i && i !in tops) tops += i }
        }
    }

    private fun List<Track>.values() = mapNotNull { t -> if (t.off || t.keys.isEmpty() || t.prop in MProps.moves) null else MProps.of(t.prop)?.let { it to t } }

    private fun put(m: Mover) {
        owners += m.owner; movers += m
        // (a component moved by its screen and with values of its own)
        val id = nodes[m.i].id
        val had = moverOf[id]
        moverOf[id] = if (had == null || m.moves.isNotEmpty() || m.clips.isNotEmpty()) m else had
    }

    /** Nothing ever moves here. */
    val isStill: Boolean get() = movers.isEmpty()
    /** The frames and components in which something moves or sounds, each with its own time. */
    val times: Set<String> get() = owners

    fun timeline(owner: String): Timeline = byId[owner]?.timeline ?: Timeline()

    /** The screen (or whatever lies on the page itself) around [id]. */
    fun screenOf(id: String): String? { var n = byId[id] ?: return null; var guard = 0; while (guard++ < 400) n = byId[n.parentId ?: break] ?: break; return n.id }
    fun isIn(id: String, outer: String): Boolean { var n = byId[id]; var guard = 0; while (n != null && guard++ < 400) { if (n.parentId == outer) return true; n = n.parentId?.let { byId[it] } }; return false }
    /** Whose time layer [id] is on. */
    fun ownerOf(id: String): String? = byId.ownerFrom(id)

    /** The time around [owner] in which its own starts: its screen's, or null for a screen. */
    fun outer(owner: String): String? = byId[owner]?.parentId?.let { byId.ownerFrom(it) }

    /**
     * Every timeline's place when [root]'s is at [t] and those inside it go by themselves, each from its own start.
     * Timelines elsewhere on the page don't go: null.
     */
    fun clocks(root: String, t: Float): (String) -> Float? {
        val at = HashMap<String, Float?>()
        fun of(o: String): Float? = if (o == root) t else at.getOrPut(o) {
            val up = outer(o) ?: return@getOrPut null
            val around = of(up) ?: return@getOrPut null
            val l = timeline(o); if (l.start == MotionStart.SCREEN) l.place(around - (byId[o]?.motion?.start ?: 0f)) else 0f
        }
        return ::of
    }

    fun at(root: String, t: Float): Moment = at(clocks(root, t))

    fun at(time: (String) -> Float?): Moment {
        if (movers.isEmpty()) return Moment(nodes, emptyMap())
        val now = HashMap<String, Float>()
        for (o in owners) time(o)?.let { now[o] = it }
        if (now.isEmpty()) return Moment(nodes, emptyMap())
        val out = ArrayList(nodes)
        // 1. Values of their own, and what they do to the layout around
        var laid: ArrayList<Int>? = null
        for (m in movers) {
            val t = now[m.owner] ?: continue
            var n = out[m.i]
            for ((p, tr) in m.values) {
                val v = tr.at(t, p.steps) ?: continue
                val was = p.get(n) ?: continue
                if (was == v) continue
                n = p.set(n, v)
                if (p.layout) { val l = laid ?: ArrayList<Int>().also { laid = it }; if (l.lastOrNull() != m.i) l += m.i }
            }
            out[m.i] = n
        }
        laid?.let { layOut(out, it) }
        // 2. Moves, turns and ready-made animations, from the outside in
        val stands = HashMap<String, Stand>()
        for (i in tops) walk(i, Rigid.None, null, out, now, stands)
        return Moment(out, stands, now)
    }

    /** What was resized, rewritten or spaced differently changes what is around and inside it. */
    private fun layOut(out: ArrayList<Node>, changed: List<Int>) {
        val roots = LinkedHashSet<Int>()
        for (i in changed) { var k = i; var guard = 0; while (guard++ < 400) k = index[nodes[k].parentId ?: break] ?: break; roots += k }
        for (r in roots) {
            val all = ArrayList<Int>()
            fun go(i: Int) { all += i; kids[nodes[i].id]?.forEach { go(it) } }
            go(r); all.sort()
            val before: List<Node> = all.map { out[it] }
            var list = before
            for (i in changed) {
                val a = nodes[i]; val b = out[i]
                if (b.type == NodeType.FRAME && b.layout == null && (a.w != b.w || a.h != b.h) && i in all) list = list.applyConstraints(a, list.first { it.id == a.id })
            }
            val sized = fit?.invoke(list) ?: list
            // A text that grows by itself grows to the side it is set to
            list = if (fit == null) sized else sized.mapIndexed { k, n ->
                val o = list[k]
                if (n.type == NodeType.TEXT && n.autoWidth && n.w != o.w && n.textAlign != TextAlignment.LEFT) n.copy(x = o.x - (n.w - o.w) * (if (n.textAlign == TextAlignment.CENTER) 0.5f else 1f)) else n
            }
            val done = list.normalized()
            if (done.size == all.size) for (k in all.indices) if (done[k].id == nodes[all[k]].id) out[all[k]] = done[k]
        }
    }

    private fun walk(i: Int, around: Rigid, given: Fx?, out: ArrayList<Node>, now: Map<String, Float>, stands: HashMap<String, Stand>) {
        val n = out[i]
        val m = moverOf[n.id]
        val t = m?.let { now[it.owner] }
        var go = around
        // (what its kids do one after another)
        var chain: List<Pair<MotionClip, Float>>? = null
        if (given != null || m != null && t != null && (m.moves.isNotEmpty() || m.clips.isNotEmpty())) {
            val ox = n.motion?.ox ?: 0.5f; val oy = n.motion?.oy ?: 0.5f
            val arm = rotateVector(Offset((ox - 0.5f) * n.w, (oy - 0.5f) * n.h), n.rotation)
            val p = n.center() + arm
            var dx = 0f; var dy = 0f; var turn = 0f; var sx = 1f; var sy = 1f
            var cdx = 0f; var cdy = 0f; var cturn = 0f; var csx = 1f; var csy = 1f
            var alpha = 1f; var blur = 0f; var tx = 0f; var ty = 0f
            var l = 0f; var u = 0f; var r = 1f; var b = 1f
            var trim: Trim? = null
            var parts: ArrayList<TextPart>? = null
            if (m != null && t != null) {
                m.moves[MProps.MOVE]?.let { tr ->
                    tr.at(t)?.let { dx += it.v[0]; dy += it.v[1] }
                    if (n.motion?.along == true) heading(tr, t)?.let { turn += it }
                }
                m.moves[MProps.X]?.at(t)?.let { dx += it.v[0] }
                m.moves[MProps.Y]?.at(t)?.let { dy += it.v[0] }
                m.moves[MProps.ROTATE]?.at(t)?.let { turn += it.v[0] }
                m.moves[MProps.SCALE]?.at(t)?.let { sx *= it.v[0]; sy *= it.v[1] }
            }
            fun put(f: Fx) {
                if (f.still) return
                var ax = f.dx; var ay = f.dy
                if (f.px >= 0f) {
                    // Around a point of its own: the same as around the layer's, and a move
                    val v = Offset((f.px - ox) * n.w, (f.py - oy) * n.h)
                    val grown = Offset(v.x * (1f - f.sx), v.y * (1f - f.sy))
                    val g = rotateVector(grown, n.rotation)
                    val w = rotateVector(v, n.rotation); val z = rotateVector(w, f.turn)
                    ax += g.x + w.x - z.x; ay += g.y + w.y - z.y
                }
                cdx += ax; cdy += ay; cturn += f.turn; csx *= f.sx; csy *= f.sy
                alpha *= f.alpha; blur += f.blur; tx += f.tiltX; ty += f.tiltY
                l = max(l, f.l); u = max(u, f.t); r = min(r, f.r); b = min(b, f.b)
                f.trim?.let { q -> trim = trim?.let { Trim(max(it.start, q.first), min(it.end, q.second)) } ?: Trim(q.first, q.second) }
            }
            if (given != null) put(given)
            if (m != null && t != null && m.clips.isNotEmpty()) {
                val stage = Stage(n.bounds(), (byId[m.owner] ?: n).bounds())
                for (c in m.clips) {
                    val at = m.clips.stands(c, t) ?: continue
                    when {
                        c.by.ofText() && n.type == NodeType.TEXT -> (parts ?: ArrayList<TextPart>().also { parts = it }) += TextPart(c, at)
                        c.by == ClipBy.CHILD && n.isContainer -> chain = chain.orEmpty() + (c to at)
                        else -> put(Fx().also { c.put(at, it, stage) })
                    }
                }
            }
            go = around.after(Rigid.of(turn + cturn, p, Offset(dx + cdx, dy + cdy)))
            val pose = Pose(sx * csx, sy * csy, ox, oy, alpha.coerceIn(0f, 1f), blur, if (l > 0f || u > 0f || r < 1f || b < 1f) listOf(l, u, r, b) else null, parts.orEmpty(), trim?.takeIf { !it.isWhole }).takeIf { !it.isPlain }
            stands[n.id] = Stand(around, n, Offset(dx, dy), turn, sx, sy, Offset(cdx, cdy), cturn, csx, csy)
            out[i] = n.carried(go, pose, tx, ty)
        } else {
            if (m != null || !around.still) stands[n.id] = Stand(around, n, Offset.Zero, 0f, 1f, 1f, Offset.Zero, 0f, 1f, 1f)
            if (!around.still) out[i] = n.carried(around, n.pose, 0f, 0f)
        }
        val inside = kids[n.id] ?: return
        val line = chain
        if (line == null) { if (!go.still || hasMovers(n.id)) for (k in inside) walk(k, go, null, out, now, stands); return }
        val shown = inside.filter { out[it].visible }
        for (k in inside) {
            val at = shown.indexOf(k)
            val f = if (at < 0) null else Fx().also { f ->
                val kid = out[k]
                val stage = Stage(kid.bounds(), (byId[m!!.owner] ?: n).bounds())
                for ((c, p) in line) { val q = c.partAt(p, at, shown.size); if (q >= 0f) Fx().also { one -> c.put(q, one, stage) }.addTo(f, kid) }
            }
            walk(k, go, f, out, now, stands)
        }
    }

    private val busy = HashMap<String, Boolean>()
    private fun hasMovers(id: String): Boolean = busy.getOrPut(id) { kids[id]?.any { nodes[it].id in moverOf || hasMovers(nodes[it].id) } == true }

    /** Which way the layer is going, degrees; at a stop, the way it has come or is about to go. */
    private fun heading(tr: Track, t: Float): Float? {
        val k = tr.keys
        if (k.size < 2) return null
        var i = k.indexOfLast { it.t <= t }.coerceIn(0, k.size - 2)
        // (a stretch in which it stays where it is has no way)
        fun far(a: Key, b: Key) = abs(a.at.v[0] - b.at.v[0]) + abs(a.at.v[1] - b.at.v[1]) > 0.01f || a.bend.isNotEmpty() || b.bend.isNotEmpty()
        while (i > 0 && !far(k[i], k[i + 1])) i--
        while (i < k.size - 2 && !far(k[i], k[i + 1])) i++
        if (!far(k[i], k[i + 1])) return null
        val a = k[i]; val b = k[i + 1]
        return WayBetween(a, b).heading(b.ease.at(((t - a.t) / (b.t - a.t).coerceAtLeast(0.001f)).coerceIn(0f, 1f)).coerceIn(0f, 1f))
    }
}

/** One look after another on the same layer. */
private fun Fx.addTo(o: Fx, n: Node) {
    if (still) return
    var ax = dx; var ay = dy
    if (px >= 0f) { val v = Offset((px - 0.5f) * n.w, (py - 0.5f) * n.h); val w = rotateVector(v, turn); ax += v.x * (1f - sx) + v.x - w.x; ay += v.y * (1f - sy) + v.y - w.y }
    o.dx += ax; o.dy += ay; o.turn += turn; o.sx *= sx; o.sy *= sy; o.alpha *= alpha; o.blur += blur; o.tiltX += tiltX; o.tiltY += tiltY
    o.l = max(o.l, l); o.t = max(o.t, t); o.r = min(o.r, r); o.b = min(o.b, b); if (trim != null) o.trim = trim
}

/** Moved and turned with what is around it; drawn from where it was designed wherever it only changed its place. */
private fun Node.carried(by: Rigid, pose: Pose?, tx: Float, ty: Float): Node {
    if (by.still && pose == this.pose && tx == 0f && ty == 0f) return this
    val c = by.map(center())
    val moved = copy(x = c.x - w / 2f, y = c.y - h / 2f, rotation = if (by.deg == 0f) rotation else turned(rotation + by.deg), tiltX = tiltX + tx, tiltY = tiltY + ty, pose = pose)
    moved.cachedLayout = cachedLayout; moved.cachedLayoutBy = cachedLayoutBy
    if (pose?.text.isNullOrEmpty() && pose?.trim == null && tx == 0f && ty == 0f) moved.home = home ?: this
    return moved
}

private fun turned(a: Float): Float { var r = a % 360f; if (r > 180f) r -= 360f; if (r <= -180f) r += 360f; return r }

/**
 * How far clip [c] is at [t], 0..1; null when it changes nothing then. What comes in is away before it starts, what goes out stays
 * away after: until something else brings it back.
 */
internal fun List<MotionClip>.stands(c: MotionClip, t: Float): Float? {
    val p = (t - c.start) / c.length.coerceAtLeast(1f)
    return when (c.phase) {
        ClipPhase.LOOP -> p.takeIf { it > 0f && it < 1f }
        ClipPhase.IN -> when {
            p >= 1f -> null
            p >= 0f -> p
            else -> {
                val out = filter { it.phase == ClipPhase.OUT && it.start < c.start }.maxByOrNull { it.start }
                val came = any { it !== c && it.phase == ClipPhase.IN && it.start + it.length <= c.start && (out == null || it.start >= out.start) }
                if (came) null else if (out == null || t >= out.start + out.length) 0f else null
            }
        }
        ClipPhase.OUT -> when {
            p <= 0f -> null
            p < 1f -> p
            else -> if (any { it.phase == ClipPhase.IN && it.start >= c.start && it.start <= t }) null else 1f
        }
    }
}
