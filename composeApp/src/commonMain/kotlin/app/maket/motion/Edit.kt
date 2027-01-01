// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.motion

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import app.maket.model.Ease
import app.maket.model.Key
import app.maket.model.MotionClip
import app.maket.model.Node
import app.maket.model.NodeMotion
import app.maket.model.NodeType
import app.maket.model.Timeline
import app.maket.model.Track
import app.maket.model.Val
import app.maket.model.bounds
import app.maket.model.center
import app.maket.model.project3d
import app.maket.model.rotateVector
import app.maket.model.ownerFrom
import kotlin.math.abs

// ------------------------------------------------------------------ a layer's keys

/** The tracks of a layer: on its screen's timeline, or a screen's own. */
val Node.tracks: List<Track> get() = if (parentId == null) timeline?.own.orEmpty() else motion?.tracks.orEmpty()

fun Node.withTracks(list: List<Track>): Node {
    val t = list.filter { it.keys.isNotEmpty() }
    return if (parentId == null) { if (t.isEmpty() && timeline == null) this else copy(timeline = (timeline ?: Timeline()).copy(own = t)) }
    else (motion ?: NodeMotion()).copy(tracks = t).let { m -> copy(motion = m.takeIf { !it.isPlain }) }
}

fun Node.withClips(list: List<MotionClip>): Node = (motion ?: NodeMotion()).copy(clips = list).let { m -> copy(motion = m.takeIf { !it.isPlain }) }

fun Node.track(prop: String): Track? = tracks.firstOrNull { it.prop == prop }

/** Two moments this close are one. */
const val SAME = 0.75f

fun Track.keyAt(t: Float): Key? = keys.firstOrNull { abs(it.t - t) < SAME }

/** With [v] at [t]: in place of the key there, or a new one. */
fun Track.with(t: Float, v: Val, ease: Ease): Track {
    val i = keys.indexOfFirst { abs(it.t - t) < SAME }
    if (i >= 0) return copy(keys = keys.mapIndexed { k, x -> if (k == i) x.copy(at = v) else x })
    // A key put into a bend: the bend goes on as two, close to what it was
    val before = keys.lastOrNull { it.t < t }; val after = keys.firstOrNull { it.t > t }
    return copy(keys = (keys + Key(t, v, ease)).sortedBy { it.t }.let { l ->
        if (prop != MProps.MOVE || before == null || after == null || before.bend.size != 4 && after.bend.size != 4) l
        else l.map { k -> if (k === before && k.bend.size == 4) k.copy(bend = k.bend.take(2) + k.bend.drop(2).map { it * 0.5f }) else if (k === after && k.bend.size == 4) k.copy(bend = k.bend.take(2).map { it * 0.5f } + k.bend.drop(2)) else k }
    })
}

/**
 * The layer with [prop] being [v] at [t]. The first key of all stands at the very start with what it was till now ([was]), so
 * that the change is seen happening.
 */
fun Node.keyed(prop: String, t: Float, v: Val, was: Val?, ease: Ease): Node {
    val had = track(prop)
    val next = if (had != null && had.keys.isNotEmpty()) had.copy(off = false).with(t, v, ease)
    else Track(prop, if (t > SAME && was != null && was != v) listOf(Key(0f, was, ease), Key(t, v, ease)) else listOf(Key(t, v, ease)))
    return withTracks(if (had == null) tracks + next else tracks.map { if (it.prop == prop) next else it })
}

/** What a property is at [t] by its track, or what it is designed to be. */
fun Node.valueAt(prop: String, t: Float): Val? {
    val p = MProps.of(prop) ?: return null
    return track(prop)?.takeIf { !it.off }?.at(t, p.steps) ?: p.rest ?: p.get(this)
}

// ------------------------------------------------------------------ changes made to a page shown at a moment

/** Changing these while recording doesn't make a key by itself: words get corrected, layers hidden to work under them. */
private val quiet = setOf("text", "visible")

/**
 * A page was shown at a moment ([shown]), and something on it was changed ([edited]): what that means for the design and its
 * keys. A property that has keys gets one at that moment; so does any other while [record]ing; else the design itself changes.
 * [clock]: where every timeline stood then. [picked]: what the person has in hand; groups and rows take a new size
 * by themselves when something in them moves, and that is nobody's doing.
 */
fun unposed(base: List<Node>, shown: Moment, edited: List<Node>, clock: (MotionScene) -> (String) -> Float?, record: Boolean, ease: Ease, picked: Set<String>? = null, scene: (List<Node>) -> MotionScene): List<Node> {
    if (edited === shown.nodes) return base
    val was = HashMap<String, Node>(base.size * 2); for (n in shown.nodes) was[n.id] = n
    return Undoing(base, was, edited.following(was, picked), clock, record, ease, picked, scene).done()
}

/** What only followed from something else (a group's box, a place in a row) as it was. */
private fun List<Node>.following(was: Map<String, Node>, picked: Set<String>?): List<Node> {
    if (picked == null) return this
    val now = HashMap<String, Node>(size * 2); for (n in this) now[n.id] = n
    fun held(n: Node): Boolean { var k: Node? = n; var guard = 0; while (k != null && guard++ < 400) { if (k.id in picked) return true; k = k.parentId?.let { now[it] } }; return false }
    var any = false
    val out = map { e ->
        val p = was[e.id]
        if (p == null || p === e || e.x == p.x && e.y == p.y && e.w == p.w && e.h == p.h || e.parentId != p.parentId) return@map e
        val own = e.type == NodeType.GROUP || e.layout != null || e.parentId?.let { now[it] }?.layout != null && !e.absolute
        if (!own || held(e)) e else { any = true; e.copy(x = p.x, y = p.y, w = p.w, h = p.h) }
    }
    return if (any) out else this
}

private class Undoing(val base: List<Node>, val was: Map<String, Node>, edited: List<Node>, val clocks: (MotionScene) -> (String) -> Float?, val record: Boolean, val ease: Ease, val picked: Set<String>?, val scene: (List<Node>) -> MotionScene) {
    val plan = HashMap<String, Node>(base.size * 2).also { for (n in base) it[n.id] = n }
    var edited = edited
    val now = HashMap<String, Node>(edited.size * 2).also { for (n in edited) it[n.id] = n }
    val inside = HashMap<String, ArrayList<Node>>().also { for (n in edited) n.parentId?.let { p -> it.getOrPut(p) { ArrayList() } += n } }
    val clock = clocks(scene(edited))
    fun timeFor(n: Node): Float? = if (n.parentId == null) clock(n.id) else now.ownerFrom(n.parentId)?.let { clock(it) }

    // What is scaled as a picture (a group, a component, a frame pulled together with others) or a group moved and turned: its
    // layers stay as they are, it is the whole that gets a key
    fun tracked(n: Node, p: String) = n.track(p)?.let { !it.off && it.keys.isNotEmpty() } == true
    val grown = HashMap<String, Pair<Float, Float>>()
    val whole = HashSet<String>()

    /** All layers of a group that have a shape of their own. */
    private fun leaves(id: String): List<Node> = inside[id].orEmpty().flatMap { if (it.type == NodeType.GROUP) leaves(it.id) else listOf(it) }

    private fun wholes() {
        for (e0 in edited.toList()) {
            val p = was[e0.id] ?: continue
            if (e0.parentId == null || e0.parentId != p.parentId || !e0.isContainer || timeFor(e0) == null) continue
            if (e0.type == NodeType.GROUP) {
                if (picked != null && e0.id !in picked) continue
                // (its box only follows what is in it)
                if (e0.x != p.x || e0.y != p.y || e0.w != p.w || e0.h != p.h) swap(e0.copy(x = p.x, y = p.y, w = p.w, h = p.h))
                val l = leaves(e0.id); val o = l.map { was[it.id] ?: return@map null }
                if (l.isEmpty() || o.any { it == null } || l.indices.all { l[it] === o[it] }) continue
                val turn = apart(l[0].rotation, o[0]!!.rotation)
                if (l.indices.any { abs(apart(l[it].rotation, o[it]!!.rotation) - turn) > 0.02f }) continue
                val a = l[0].center(); val b = o[0]!!.center()
                val stretched = l.indices.any { abs(l[it].w - o[it]!!.w) > 0.01f || abs(l[it].h - o[it]!!.h) > 0.01f }
                if (stretched) {
                    val f = o.filterNotNull().box(); val g = l.box()
                    var kx = g.width / f.width.coerceAtLeast(0.01f); var ky = g.height / f.height.coerceAtLeast(0.01f)
                    if (l.indices.any { i -> val c = l[i].center(); val d = o[i]!!.center(); abs(g.left + (d.x - f.left) * kx - c.x) > 1f || abs(g.top + (d.y - f.top) * ky - c.y) > 1f }) continue
                    if (!(record || tracked(e0, MProps.SCALE))) continue
                    val lies = abs(apart(p.rotation, 0f))
                    if (lies > 1f) { if (abs(lies - 90f) < 1f) { val x = kx; kx = ky; ky = x } else { val k = kotlin.math.sqrt(kx * ky); kx = k; ky = k } }
                    grown[e0.id] = kx to ky; whole += e0.id
                    val c = p.center(); val n = Offset(g.left + (c.x - f.left) * (g.width / f.width.coerceAtLeast(0.01f)), g.top + (c.y - f.top) * (g.height / f.height.coerceAtLeast(0.01f)))
                    swap(e0.copy(x = n.x - p.w / 2f, y = n.y - p.h / 2f, w = p.w, h = p.h, rotation = p.rotation))
                } else {
                    if (l.indices.any { i -> val w = a + rotateVector(o[i]!!.center() - b, turn) - l[i].center(); abs(w.x) > 0.3f || abs(w.y) > 0.3f }) continue
                    if (!(record || (abs(turn) < 0.005f || tracked(e0, MProps.ROTATE)) && (tracked(e0, MProps.MOVE) || tracked(e0, MProps.X) || tracked(e0, MProps.Y)))) continue
                    val c = a + rotateVector(p.center() - b, turn)
                    whole += e0.id
                    swap(e0.copy(x = c.x - p.w / 2f, y = c.y - p.h / 2f, w = p.w, h = p.h, rotation = p.rotation + turn))
                }
            } else {
                if (e0.w == p.w && e0.h == p.h || tracked(e0, MProps.SIZE) || !(record || tracked(e0, MProps.SCALE))) continue
                if (e0.libKey == null && e0.mainId == null && (inside[e0.id].isNullOrEmpty() || !scaledWhole(e0, p, inside[e0.id]!!, was))) continue
                grown[e0.id] = (if (p.w > 0.01f) e0.w / p.w else 1f) to (if (p.h > 0.01f) e0.h / p.h else 1f); whole += e0.id
            }
        }
    }

    private fun swap(n: Node) { edited = edited.map { if (it.id == n.id) n else it }; now[n.id] = n }

    fun inWhole(n: Node): Boolean { if (whole.isEmpty()) return false; var k = now[n.parentId ?: return false]; var guard = 0; while (k != null && guard++ < 400) { if (k.id in whole) return true; k = k.parentId?.let { now[it] } }; return false }

    fun done(): List<Node> {
        wholes()
        // 1. Everything but the place
        class Turn(val e: Node, val p: Node?, /** Not changed itself: stays where it is seen while what it lies in changes. */ val held: Boolean = false)
        val touched = ArrayList<Turn>()
        val out = ArrayList<Node>(edited.size)
        for (e in edited) {
            val p = was[e.id]; val b = plan[e.id]
            out += when {
                p != null && b != null && (p === e || p == e) -> b
                p != null && b != null && inWhole(e) -> if (e.parentId == b.parentId) b else b.copy(parentId = e.parentId)
                else -> {
                    touched += Turn(e, p)
                    merged(e, p, b ?: e.motion?.let { m -> base.firstOrNull { it.motion === m } }, timeFor(e), record, ease)
                }
            }
        }
        if (touched.isEmpty()) return if (out.size == base.size && out.indices.all { out[it] === base[it] }) base else out
        for (x in touched.toList()) {
            // A frame that turns by its timeline, made larger: its middle is elsewhere now, and it turns around another point
            val e = x.e; val p = x.p ?: continue
            if (e.isContainer && e.motion != null && e.id !in grown && (e.w != p.w || e.h != p.h)) {
                val own = touched.mapTo(HashSet()) { it.e.id }
                fun go(id: String) { for (k in edited) if (k.parentId == id) { if (k.id !in own) was[k.id]?.let { touched += Turn(k, it, held = true) }; if (k.isContainer) go(k.id) } }
                go(e.id)
            }
        }
        val index = HashMap<String, Int>(out.size * 2); for (i in out.indices) index[out[i].id] = i

        // 2. Sizes, turns and places, from the outside in: what the layers around have already done is done
        fun depth(n: Node): Int { var d = 0; var k = now[n.parentId ?: return 0]; while (k != null && d < 400) { d++; k = now[k.parentId ?: break] }; return d }
        val levels = touched.groupBy { depth(it.e) }
        for (d in levels.keys.sorted()) {
            val level = levels.getValue(d)
            var see: Map<String, Node>? = null; var stands: Map<String, Stand> = emptyMap()
            fun look(): Map<String, Node> = see ?: scene(out).let { s -> s.at(clocks(s)) }.let { m -> stands = m.stands; HashMap<String, Node>(m.nodes.size * 2).also { h -> for (n in m.nodes) h[n.id] = n } }.also { see = it }
            for (x in level) {
                if (x.held) continue
                val e = x.e; val p = x.p; val i = index.getValue(e.id); val at = timeFor(e); val q = look()[e.id] ?: continue
                var n = out[i]
                if (e.id in grown && p != null && at != null) {
                    val s = n.valueAt(MProps.SCALE, at)!!.v
                    val (kx, ky) = grown.getValue(e.id)
                    val k = Val(listOf(s[0] * kx, s[1] * ky))
                    n = n.keyed(MProps.SCALE, at, k, Val(listOf(1f, 1f)), ease)
                } else if (abs(e.w - q.w) > 0.01f || abs(e.h - q.h) > 0.01f) {
                    val v = Val(listOf(e.w, e.h))
                    n = if (p != null && (e.w != p.w || e.h != p.h) && at != null && e.type != NodeType.GROUP && (tracked(n, MProps.SIZE) || record && sized(e))) n.keyed(MProps.SIZE, at, v, Val(listOf(q.w, q.h)), ease)
                    // (a size that only follows from something else is worked out again by itself)
                    else if (p == null || e.w != p.w || e.h != p.h) n.grown(n.w + e.w - q.w, n.h + e.h - q.h) else n
                }
                val turn = apart(e.rotation, q.rotation)
                if (abs(turn) > 0.005f && (p == null || apart(e.rotation, p.rotation) != 0f || e.parentId != p.parentId)) n =
                    if (at != null && e.parentId != null && p != null && (tracked(n, MProps.ROTATE) || record)) n.keyed(MProps.ROTATE, at, Val(listOf(n.valueAt(MProps.ROTATE, at)!!.v[0] + turn)), Val(listOf(0f)), ease)
                    else n.copy(rotation = app.maket.model.normalizeAngle(n.rotation + turn))
                if (n !== out[i]) { out[i] = n; see = null }
            }
            val before = look(); val stood = stands
            for (x in level) {
                val e = x.e; val p = x.p; val i = index.getValue(e.id); val at = timeFor(e); val q = before[e.id] ?: continue
                if (!x.held && p != null && e.x == p.x && e.y == p.y && e.w == p.w && e.h == p.h && e.rotation == p.rotation && e.parentId == p.parentId) continue
                // Something the page lays out again anyway stays where the layout puts it
                val far = if (e.id in grown && p != null) p.project3d(e.center()) - q.project3d(q.center()) else e.center() - q.center()
                if (abs(far.x) < 0.01f && abs(far.y) < 0.01f) continue
                val by = rotateVector(far, -(stood[e.id]?.around?.deg ?: 0f))
                var n = out[i]
                val moving = tracked(n, MProps.MOVE) || tracked(n, MProps.X) || tracked(n, MProps.Y)
                n = if (!x.held && at != null && e.parentId != null && p != null && (moving || record) && e.type.movesByKeys(e, now)) {
                    if (tracked(n, MProps.X) || tracked(n, MProps.Y)) {
                        val a = n.valueAt(MProps.X, at)!!.v[0]; val b = n.valueAt(MProps.Y, at)!!.v[0]
                        n.let { if (abs(by.x) < 0.01f) it else it.keyed(MProps.X, at, Val(listOf(a + by.x)), Val(listOf(0f)), ease) }.let { if (abs(by.y) < 0.01f) it else it.keyed(MProps.Y, at, Val(listOf(b + by.y)), Val(listOf(0f)), ease) }
                    } else { val v = n.valueAt(MProps.MOVE, at)!!.v; n.keyed(MProps.MOVE, at, Val(listOf(v[0] + by.x, v[1] + by.y)), Val(listOf(0f, 0f)), ease) }
                } else n.copy(x = n.x + by.x, y = n.y + by.y)
                out[i] = n
            }
        }
        return out
    }
}

@Suppress("UnusedReceiverParameter")
private fun NodeType.movesByKeys(n: Node, all: Map<String, Node>) = n.parentId in all

/** A box that can be larger by itself (a text grows in width only). */
private fun sized(n: Node) = n.type != NodeType.GROUP && n.type != NodeType.LINE && !(n.type == NodeType.TEXT && n.autoWidth)

private fun apart(a: Float, b: Float): Float { var d = (a - b) % 360f; if (d > 180f) d -= 360f; if (d <= -180f) d += 360f; return d }

private fun List<Node>.box(): Rect = map { it.bounds() }.reduce { a, b -> Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom)) }

/** All that is in the frame was stretched with it. */
private fun scaledWhole(e: Node, p: Node, edited: List<Node>, was: Map<String, Node>): Boolean {
    val kx = e.w / p.w.coerceAtLeast(0.01f); val ky = e.h / p.h.coerceAtLeast(0.01f)
    var any = false
    for (k in edited) {
        val o = was[k.id] ?: return false
        any = true
        val c = k.center(); val d = o.center()
        if (abs(e.x + (d.x - p.x) * kx - c.x) > 0.6f || abs(e.y + (d.y - p.y) * ky - c.y) > 0.6f) return false
    }
    return any
}

/** [e] with what its timeline did to it ([p] is how it was shown, [b] how it was designed) taken out again, and keys for what was changed. Its place stays the design's. */
private fun merged(e: Node, p: Node?, b: Node?, t: Float?, record: Boolean, ease: Ease): Node {
    if (b == null) return e.copy(pose = null).plainCopy()
    if (p == null) {
        // A copy of something that moves: its own values are the design's, its place is where it was put
        var n: Node = e.copy(pose = null)
        for (tr in b.tracks) if (tr.prop !in MProps.moves) { val m = MProps.of(tr.prop) ?: continue; m.get(b)?.let { v -> if (m.get(n)?.fits(v) == true) n = m.set(n, v) } }
        return n
    }
    var n = e.copy(
        pose = null, x = b.x, y = b.y, w = b.w, h = b.h, rotation = b.rotation,
        points = if (e.points === p.points || e.points == p.points) b.points else if (b.w != p.w || b.h != p.h) e.points.map { it.scaled(b.w / p.w.coerceAtLeast(0.01f), b.h / p.h.coerceAtLeast(0.01f)) } else e.points,
        segs = if (e.segs === p.segs || e.segs == p.segs) b.segs else e.segs,
    )
    n = n.reindexed(e, p)
    val ids = LinkedHashSet<String>(); n.tracks.forEach { ids += it.prop }; ids += MProps.idsFor(e, self = e.parentId == null)
    for (id in ids) {
        if (id in MProps.moves || id == MProps.SIZE) continue
        val m = MProps.of(id) ?: continue
        val tr = n.track(id); val has = tr != null && !tr.off && tr.keys.isNotEmpty()
        val v = m.get(e) ?: continue; val o = m.get(p); val d = m.get(b)
        if (id == "shape") {
            if (o == null || d == null || t == null || !(has || record)) continue
            if (e.points == p.points && e.segs == p.segs || e.points.size != p.points.size || e.segs.size != p.segs.size) { if (has) n = n.copy(points = b.points, segs = b.segs); continue }
            // (the box moved with the point that was pulled)
            val s = Val(listOf(e.x - p.x + (o.v[0]), e.y - p.y + (o.v[1])) + v.v.drop(2), s = v.s)
            n = n.copy(points = b.points, segs = b.segs).keyed(id, t, s, o, ease)
            continue
        }
        if (o == null || d == null || !v.fits(d) || v == o) { if (has && d != null && v.fits(d)) n = m.set(n, d); continue }
        if (t != null && (has || record && id !in quiet)) {
            // (a tilt an animation is in the middle of is not part of what was set)
            val s = if (id == MProps.TILT) Val(v.v.mapIndexed { i, x -> x - o.v[i] + (b.valueAt(id, t)?.v?.get(i) ?: 0f) }) else v
            n = m.set(n, d).keyed(id, t, s, b.valueAt(id, t) ?: o, ease)
        } else if (id == MProps.TILT && p.pose != null) n = n.copy(tiltX = b.tiltX + e.tiltX - p.tiltX, tiltY = b.tiltY + e.tiltY - p.tiltY)
    }
    return n
}

private fun Node.plainCopy(): Node = this

/** The same kind of value: one can become the other. */
internal fun Val.fits(o: Val) = (v.size == o.v.size || v.size + o.v.size == 5) && c.size == o.c.size && (s == null) == (o.s == null)

/** Paints, lines and effects were added, taken away or put in another order: their tracks go with them. */
private fun Node.reindexed(e: Node, p: Node): Node {
    fun <T> places(a: List<T>, b: List<T>): Map<Int, Int?>? = if (a.size == b.size && a.indices.count { a[it] !== b[it] } <= 1 || a === b) null else b.indices.associateWith { i -> a.indexOfFirst { it === b[i] }.takeIf { it >= 0 } }
    val f = places(e.fills, p.fills); val s = places(e.strokes, p.strokes); val x = places(e.effects, p.effects)
    if (f == null && s == null && x == null || tracks.isEmpty()) return this
    return withTracks(tracks.mapNotNull { t ->
        val i = t.prop.substringAfter('/', "").toIntOrNull() ?: return@mapNotNull t
        val (kind, map) = when (t.prop.substringBefore('/')) { "fill" -> "fill" to f; "stroke" -> "stroke" to s; "effect" -> "effect" to x; else -> return@mapNotNull t }
        if (map == null) t else map[i]?.let { t.copy(prop = "$kind/$it") }
    })
}
