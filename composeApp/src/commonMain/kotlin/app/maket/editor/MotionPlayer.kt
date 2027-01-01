// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import app.maket.model.Ease
import app.maket.model.MotionLoop
import app.maket.model.MotionStart
import app.maket.model.Node
import app.maket.model.Pose
import app.maket.model.ProtoAction
import app.maket.model.Trim
import app.maket.model.place
import app.maket.motion.Moment
import app.maket.motion.MotionScene
import app.maket.motion.unposed
import kotlin.math.abs

/**
 * Timelines in Play mode. Each has a clock of its own: a screen's starts when the screen comes up (or waits for a tap, or for an
 * interaction), and so does that of every component on it.
 */
internal class MotionPlayer(private val scope: kotlinx.coroutines.CoroutineScope? = null, private val fit: (List<Node>) -> List<Node>) {
    private class Run(var at: Float, var going: Boolean, var back: Boolean = false)

    private val runs = HashMap<String, Run>()
    private val hands = HashMap<String, SoundHand>()

    /** What doesn't go (any more) doesn't sound. */
    fun hush(all: Boolean = false) { for ((o, h) in hands) if (all || runs[o]?.going != true) h.stop() }

    /** Goes up with every frame in which something moved: what draws reads it. */
    var beat by mutableIntStateOf(0)
        private set

    /** Goes up when something starts: whoever keeps the time going wakes up. */
    var woken by mutableIntStateOf(0)
        private set

    private var scene = MotionScene(emptyList())
    private var blended: MotionScene? = null

    /** The page as it is now (the play copy changes as it is played with). */
    fun take(nodes: List<Node>): MotionScene { if (scene.nodes !== nodes) scene = MotionScene(nodes, fit); return scene }

    private fun run(owner: String): Run = runs.getOrPut(owner) { val l = scene.timeline(owner); Run(-delay(owner), l.start == MotionStart.SCREEN) }
    private fun delay(owner: String): Float = if (scene.outer(owner) == null) 0f else scene.nodes.firstOrNull { it.id == owner }?.motion?.start ?: 0f

    /** Where timeline [owner] stands. */
    fun place(owner: String): Float = run(owner).let { scene.timeline(owner).place(it.at) }

    /** Screen [frame] has come up: all that is on it begins anew. */
    fun open(frame: String) { for (o in scene.times) if (scene.screenOf(o) == frame) runs.remove(o); woken++ }

    /** Component [id] has become another (a variant): its own timeline and those in it begin anew. */
    fun anew(id: String) { for (o in scene.times) if (o == id || scene.isIn(o, id)) runs.remove(o); woken++ }

    fun reset() { runs.clear(); woken++ }

    private var last: Moment? = null

    /** [list] (the page, or the page on its way from one state to another) at this moment. */
    fun pose(list: List<Node>): List<Node> {
        val s = if (list === scene.nodes) scene else blended?.takeIf { it.nodes === list } ?: MotionScene(list, fit).also { blended = it }
        if (s.isStill) { last = null; return list }
        @Suppress("UNUSED_EXPRESSION") beat
        return s.at { o -> if (o in scene.times || scene.isStill) place(o) else 0f }.also { last = it }.nodes
    }

    /** The moment the last [pose] was of. */
    val moment: Moment? get() = last

    /** What was changed in a page posed as at [then], as a change of the page itself. */
    fun unpose(nodes: List<Node>, then: Moment?, list: List<Node>): List<Node> {
        if (then == null) return list
        val at = HashMap<String, Float>(); for (o in scene.times) at[o] = then.times[o] ?: place(o)
        return unposed(nodes, then, list, { { o -> at[o] } }, record = false, ease = Ease()) { MotionScene(it, fit) }
    }

    /** Something on [screens] is going. */
    fun busy(screens: Set<String?>): Boolean = scene.times.any { scene.screenOf(it) in screens && run(it).going }

    /** [dt] ms have gone by. Says which timelines have come to their end. */
    fun tick(dt: Float, screens: Set<String?>): List<String> {
        var moved = false; var done: ArrayList<String>? = null
        for (o in scene.times) {
            if (scene.screenOf(o) !in screens) { hands[o]?.stop(); continue }
            val r = run(o); if (!r.going) { hands[o]?.stop(); continue }
            val l = scene.timeline(o); moved = true
            var d = dt
            if (scope != null && (l.sounds.isNotEmpty() || o in hands)) {
                val h = hands.getOrPut(o) { SoundHand(scope) }
                h.keep(l, r.at, !r.back && r.at >= 0f)
                // What is seen goes by what is heard
                h.ear?.let { d = (dt + (it - r.at).coerceIn(-150f, 150f) * 0.1f).coerceAtLeast(0f) }
            }
            r.at += if (r.back) -dt else d
            if (r.back && r.at <= 0f) { r.at = 0f; r.going = false; r.back = false; (done ?: ArrayList<String>().also { done = it }) += o }
            else if (!r.back && l.loop == MotionLoop.ONCE && r.at >= l.length) { r.at = l.length; r.going = false; (done ?: ArrayList<String>().also { done = it }) += o }
        }
        if (moved) beat++
        return done.orEmpty()
    }

    /** An interaction with timeline [owner]. */
    fun act(a: ProtoAction, owner: String) {
        if (owner !in scene.times) return
        val r = run(owner); val l = scene.timeline(owner)
        val over = l.loop == MotionLoop.ONCE && r.at >= l.length
        when (a) {
            ProtoAction.MOTION_PLAY -> { if (over) r.at = 0f; r.back = false; r.going = true }
            ProtoAction.MOTION_PAUSE -> r.going = false
            ProtoAction.MOTION_RESTART -> { r.at = 0f; r.back = false; r.going = true }
            // (from where it is, as quickly as it came; a loop from its place in the round)
            ProtoAction.MOTION_BACK -> { r.at = l.place(r.at); r.back = true; r.going = r.at > 0f }
            else -> if (r.going) r.going = false else { if (over) r.at = 0f; r.back = false; r.going = true }
        }
        woken++; beat++
    }

    /** The timeline that a layer is on, when it has one that goes. */
    fun ownerOf(id: String): String? = scene.ownerOf(id)?.let { o -> if (o in scene.times) o else scene.screenOf(o)?.takeIf { it in scene.times } }

    /** The timelines of [screen]: its own first. */
    fun on(screen: String): List<String> = scene.times.filter { scene.screenOf(it) == screen }.sortedBy { it != screen }
}

/** How a layer posed by its timeline goes over into how another one is (Smart animate between screens that move). */
internal fun blendPose(o: Pose?, n: Pose?, t: Float, te: Float): Pose? {
    if (o == null && n == null || o == n) return n
    val a = o ?: Pose(px = n!!.px, py = n.py); val b = n ?: Pose(px = a.px, py = a.py)
    fun mix(x: Float, y: Float, k: Float) = x + (y - x) * k
    val whole = listOf(0f, 0f, 1f, 1f)
    return Pose(
        mix(a.sx, b.sx, t), mix(a.sy, b.sy, t), mix(a.px, b.px, te), mix(a.py, b.py, te), mix(a.alpha, b.alpha, te).coerceIn(0f, 1f), mix(a.blur, b.blur, te),
        if (a.seen == null && b.seen == null) null else (a.seen ?: whole).let { p -> (b.seen ?: whole).mapIndexed { i, v -> mix(p[i], v, te) } },
        if (te < 0.5f) a.text else b.text, if (a.trim == null && b.trim == null) null else blendTrim(a.trim, b.trim, te),
    ).takeIf { !it.isPlain }
}

internal fun blendTrim(a: Trim?, b: Trim?, t: Float): Trim? {
    if (a == null && b == null) return null
    val x = a ?: Trim(); val y = b ?: Trim()
    return Trim(x.start + (y.start - x.start) * t, x.end + (y.end - x.end) * t, x.shift + (y.shift - x.shift) * t).takeIf { !it.isWhole }
}
