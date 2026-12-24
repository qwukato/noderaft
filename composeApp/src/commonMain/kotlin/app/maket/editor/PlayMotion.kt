// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.center
import app.maket.model.rotateSubtree
import kotlin.math.PI

/*
 * Motion that runs on its own in Play mode, as in a real app: M3 Expressive loading indicators turn
 * while their shape morphs from one to the next, and wavy progress indicators' waves travel.
 */

/** Whether anything on [nodes] moves by itself (so Play mode keeps a clock running). */
fun hasLiveMotion(nodes: List<Node>): Boolean = nodes.any { it.visible && (it.libKey == "p-loading" || it.libKey == "ios-activity" || ouiSpins(it) || (it.libKey == "p-progress" && liveProgress(it))) }

private fun progProps(n: Node) = ParamProgress.defaults + n.libProps

/** A progress indicator that moves: every circular one turns, a wavy one's wave travels. */
private fun liveProgress(n: Node): Boolean = progProps(n).let { it["wavy"] == "true" || it["type"] == "circular" }

// ------------------------------------------------------------------ loading indicator (M3 Expressive)
//
// As androidx.compose.material3.LoadingIndicator does it: every 650 ms the shape morphs to the next of
// SoftBurst → Cookie9Sided → Pentagon → Pill → Sunny → Cookie4Sided → Oval (and round again) on a
// spring (damping 0.6, stiffness 200), turning an extra 90° with each morph, while the whole indicator
// turns once every 4666 ms. The active shape is 38 of the 48 dp container.

private const val MORPH_MS = 650f
private const val SPIN_MS = 4666f
private const val SAMPLES = 180

/** A closed outline from its corners, with corners rounded off by [round] (0…1, share of the edge). */
private fun rounded(corners: List<Offset>, round: Float): List<Offset> {
    // Dense points along the edges, then each corner replaced by a smooth curve between the points
    // [round] of the way along its two edges (quadratic Bézier through the corner)
    val out = ArrayList<Offset>()
    val n = corners.size
    for (i in 0 until n) {
        val prev = corners[(i - 1 + n) % n]
        val c = corners[i]
        val next = corners[(i + 1) % n]
        val a = c + (prev - c) * (round / 2f)
        val b = c + (next - c) * (round / 2f)
        for (k in 0..10) {
            val t = k / 10f
            val q = a * ((1 - t) * (1 - t)) + c * (2 * t * (1 - t)) + b * (t * t)
            out += q
        }
        // straight run to the next corner's curve
        val a2 = next + (c - next) * (round / 2f)
        for (k in 1..6) out += b + (a2 - b) * (k / 7f)
    }
    return out
}

private fun star(points: Int, inner: Float, round: Float): List<Offset> {
    val c = ArrayList<Offset>()
    for (i in 0 until points * 2) {
        val r = if (i % 2 == 0) 1f else inner
        val a = (i * PI / points - PI / 2).toFloat()
        c += Offset(r * kotlin.math.cos(a), r * kotlin.math.sin(a))
    }
    return rounded(c, round)
}

private fun polygon(sides: Int, round: Float): List<Offset> =
    rounded((0 until sides).map { i -> val a = (i * 2 * PI / sides - PI / 2).toFloat(); Offset(kotlin.math.cos(a), kotlin.math.sin(a)) }, round)

private fun capsule(aspect: Float): List<Offset> {
    // Horizontal pill: half-length 1, half-height [aspect]
    val r = aspect
    val out = ArrayList<Offset>()
    for (k in 0..40) { val a = (-PI / 2 + PI * k / 40).toFloat(); out += Offset(1f - r + r * kotlin.math.cos(a), r * kotlin.math.sin(a)) }
    for (k in 0..40) { val a = (PI / 2 + PI * k / 40).toFloat(); out += Offset(-1f + r + r * kotlin.math.cos(a), r * kotlin.math.sin(a)) }
    return out
}

private fun ellipse(aspect: Float, turn: Float): List<Offset> = (0 until 120).map { k ->
    val a = (2 * PI * k / 120).toFloat()
    val p = Offset(kotlin.math.cos(a), aspect * kotlin.math.sin(a))
    val t = turn * PI.toFloat() / 180f
    Offset(p.x * kotlin.math.cos(t) - p.y * kotlin.math.sin(t), p.x * kotlin.math.sin(t) + p.y * kotlin.math.cos(t))
}

/** An outline as a distance from the centre at [SAMPLES] even angles (0 = up, clockwise), largest = 1. */
private fun radial(outline0: List<Offset>): FloatArray {
    // Straight runs between points become many points, so they stay straight in polar form
    val outline = ArrayList<Offset>()
    for (i in outline0.indices) {
        val a = outline0[i]
        val b = outline0[(i + 1) % outline0.size]
        for (k in 0 until 12) outline += a + (b - a) * (k / 12f)
    }
    val pts = outline.map { Pair(((kotlin.math.atan2(it.x, -it.y) + 2 * PI) % (2 * PI)).toFloat(), it.getDistance()) }.sortedBy { it.first }
    val out = FloatArray(SAMPLES)
    var j = 0
    for (i in 0 until SAMPLES) {
        val a = (2 * PI * i / SAMPLES).toFloat()
        while (j < pts.size - 1 && pts[j + 1].first < a) j++
        val p0 = pts[j]
        val p1 = pts[(j + 1) % pts.size]
        val span = ((p1.first - p0.first) + 2f * PI.toFloat()) % (2f * PI.toFloat())
        val t = if (span < 1e-5f) 0f else ((((a - p0.first) + 2f * PI.toFloat()) % (2f * PI.toFloat())) / span).coerceIn(0f, 1f)
        out[i] = p0.second + (p1.second - p0.second) * t
    }
    val m = out.max()
    for (i in out.indices) out[i] /= m
    return out
}

/** The seven M3 Expressive shapes, in the order the indicator goes through them. */
private val LOADING_SHAPES: List<FloatArray> by lazy {
    listOf(
        radial(star(10, 0.74f, 0.9f)), // SoftBurst
        radial(star(9, 0.82f, 0.95f)), // Cookie9Sided
        radial(polygon(5, 0.34f)), // Pentagon
        radial(capsule(0.56f).map { Offset(it.x * kotlin.math.cos(-0.785f) - it.y * kotlin.math.sin(-0.785f), it.x * kotlin.math.sin(-0.785f) + it.y * kotlin.math.cos(-0.785f)) }), // Pill
        radial(star(8, 0.80f, 0.6f)), // Sunny
        radial(star(4, 0.62f, 0.95f)), // Cookie4Sided
        radial(ellipse(0.66f, -45f)), // Oval
    )
}

/** Step response of spring(dampingRatio = 0.6, stiffness = 200), from 0 to 1, at [t] seconds. */
private fun morphSpring(t: Float): Float {
    if (t <= 0f) return 0f
    val w0 = kotlin.math.sqrt(200f)
    val z = 0.6f
    val wd = w0 * kotlin.math.sqrt(1f - z * z)
    val e = kotlin.math.exp(-z * w0 * t)
    return 1f - e * (kotlin.math.cos(wd * t) + (z * w0 / wd) * kotlin.math.sin(wd * t))
}

/** The loading indicator's outline at [clock] seconds, as points around [c] with radius [r]. */
internal fun loadingOutline(clock: Float, c: Offset, r: Float): List<Offset> {
    val ms = clock * 1000f
    val k = (ms / MORPH_MS).toInt()
    val p = morphSpring((ms - k * MORPH_MS) / 1000f)
    val from = LOADING_SHAPES[k % LOADING_SHAPES.size]
    val to = LOADING_SHAPES[(k + 1) % LOADING_SHAPES.size]
    // M3: rotate(progress * 90 + morphRotationTargetAngle + globalRotation), target 90° more per morph
    val rot = p * 90f + ((k + 1) * 90f) % 360f + (ms % SPIN_MS) / SPIN_MS * 360f
    val rotRad = rot * PI.toFloat() / 180f
    return (0 until SAMPLES).map { i ->
        val rr = (from[i] + (to[i] - from[i]) * p).coerceAtLeast(0.05f) * r
        val a = (2 * PI * i / SAMPLES).toFloat() + rotRad
        Offset(c.x + rr * kotlin.math.sin(a), c.y - rr * kotlin.math.cos(a))
    }
}

/** [nodes] at [clock] seconds: loading shapes turned and morphed, waves moved along. */
fun liveMotion(nodes: List<Node>, clock: Float): List<Node> = ouiSpin(iosSpin(liveMotionM3(nodes, clock), clock), clock)

/** iOS activity indicators: the bright spoke steps round, the rest trail off. */
private fun iosSpin(nodes: List<Node>, clock: Float): List<Node> {
    val spinners = nodes.filter { it.visible && it.libKey == "ios-activity" }.map { it.id }.toSet()
    if (spinners.isEmpty()) return nodes
    val step = iosActivityStep(clock)
    val index = HashMap<String, Int>()
    return nodes.map { n ->
        if (n.parentId !in spinners || n.name != "Spoke") return@map n
        val i = index.getOrPut(n.parentId!!) { 0 }
        index[n.parentId] = i + 1
        val k = ((step - i) % 8 + 8) % 8
        val a = (0xFF - k * 0x1A).coerceAtLeast(0x40).toLong()
        n.copy(fills = n.fills.map { it.copy(color = (it.color and 0xFFFFFFL) or (a shl 24)) })
    }
}

private fun liveMotionM3(nodes: List<Node>, clock: Float): List<Node> {
    val loaders = nodes.filter { it.visible && it.libKey == "p-loading" }.map { it.id }.toSet()
    val waves = nodes.filter { it.visible && it.libKey == "p-progress" && liveProgress(it) }
    if (loaders.isEmpty() && waves.isEmpty()) return nodes
    // New wave geometry for each wavy indicator, built at the current phase
    val waveGeo = HashMap<String, Node>()
    val phase = (clock * 2f * PI.toFloat() * 0.9f) % (2f * PI.toFloat())
    // A circular indicator turns like an indeterminate one (M3: about a turn every 1.3 s)
    val turn = (clock * 280f) % 360f
    for (r in waves) {
        val circ = progProps(r)["type"] == "circular"
        var built = ParamProgress.build(Offset(r.x, r.y), r.libProps + ("_phase" to phase.toString()) + ("_rot" to (if (circ) turn else 0f).toString()))
        // Pulled to another size: the ring of that size
        if (circ && r.libProps["_v"] == "2") built.firstOrNull { b -> built.none { it.id == b.parentId } }?.let { b -> built = built.broughtTo(b.id, ParamProgress, progProps(r), r.w, r.h) }
        // A turned indicator stays turned
        if (r.rotation != 0f) built = built.rotateSubtree(built.map { it.id }.toSet(), r.center(), r.rotation)
        for (name in listOf("Indicator", "Track")) {
            val g = built.firstOrNull { it.name == name } ?: continue
            val cur = nodes.firstOrNull { it.parentId == r.id && it.name == name } ?: continue
            waveGeo[cur.id] = g
        }
    }
    return nodes.map { n ->
        when {
            n.parentId in loaders && n.name == "Shape" -> {
                // The active shape: 38 of the 48 dp container, centred in it
                val root = nodes.firstOrNull { it.id == n.parentId } ?: n
                val d = minOf(root.w, root.h) * (38f / 48f)
                val c = root.center()
                val pts = loadingOutline(clock, Offset(d / 2f, d / 2f), d / 2f)
                n.copy(
                    type = NodeType.PATH, x = c.x - d / 2f, y = c.y - d / 2f, w = d, h = d, rotation = 0f,
                    points = pts.map { app.maket.model.Pt(it.x, it.y) }, segs = emptyList(), closed = true,
                    cornerRadius = 0f,
                )
            }
            n.id in waveGeo -> {
                // Built at the indicator's own position, so its geometry drops straight in
                val g = waveGeo.getValue(n.id)
                n.copy(x = g.x, y = g.y, w = g.w, h = g.h, points = g.points)
            }
            else -> n
        }
    }
}
