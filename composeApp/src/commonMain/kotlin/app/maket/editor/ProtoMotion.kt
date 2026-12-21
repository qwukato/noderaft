// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import app.maket.model.ProtoAnim
import app.maket.model.ProtoDir
import app.maket.model.ProtoEasing
import app.maket.model.Reaction
import app.maket.model.canonical
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// Prototype motion, shared by Play mode and the editor's animation preview: Figma's easing curves,
// its springs (stiffness / damping / mass, with the duration they take to settle) and where the old
// and new screens are at any moment of a transition.

/** Figma's curves as cubic beziers (x1, y1, x2, y2); null for springs. */
fun ProtoEasing.bezierOf(custom: List<Float> = emptyList()): FloatArray? = when (this) {
    ProtoEasing.LINEAR -> floatArrayOf(0f, 0f, 1f, 1f)
    ProtoEasing.EASE_IN -> floatArrayOf(0.42f, 0f, 1f, 1f)
    ProtoEasing.EASE_OUT -> floatArrayOf(0f, 0f, 0.58f, 1f)
    ProtoEasing.EASE_IN_OUT -> floatArrayOf(0.42f, 0f, 0.58f, 1f)
    ProtoEasing.EASE_IN_BACK -> floatArrayOf(0.3f, -0.05f, 0.7f, -0.5f)
    ProtoEasing.EASE_OUT_BACK -> floatArrayOf(0.45f, 1.45f, 0.8f, 1f)
    ProtoEasing.EASE_IN_OUT_BACK -> floatArrayOf(0.7f, -0.4f, 0.4f, 1.4f)
    ProtoEasing.CUSTOM_BEZIER ->
        if (custom.size == 4) floatArrayOf(custom[0].coerceIn(0f, 1f), custom[1], custom[2].coerceIn(0f, 1f), custom[3])
        else floatArrayOf(0.42f, 0f, 0.58f, 1f)
    else -> null
}

/** Figma's spring presets as stiffness, damping, mass; null for curves. */
fun ProtoEasing.springOf(custom: List<Float> = emptyList()): FloatArray? = when (this) {
    ProtoEasing.GENTLE -> floatArrayOf(100f, 15f, 1f)
    ProtoEasing.QUICK -> floatArrayOf(300f, 20f, 1f)
    ProtoEasing.BOUNCY -> floatArrayOf(600f, 15f, 1f)
    ProtoEasing.SLOW -> floatArrayOf(80f, 20f, 1f)
    ProtoEasing.CUSTOM_SPRING ->
        if (custom.size == 3) floatArrayOf(custom[0].coerceIn(1f, 1000f), custom[1].coerceIn(0f, 100f), custom[2].coerceIn(0.1f, 10f))
        else floatArrayOf(100f, 15f, 1f)
    else -> null
}

val ProtoEasing.isSpring: Boolean get() = springOf() != null

/** The y of a CSS-style cubic bezier at time [p] (0..1); y may leave 0..1 (the Back curves). */
fun cubicBezierAt(x1: Float, y1: Float, x2: Float, y2: Float, p: Float): Float {
    if (p <= 0f) return 0f
    if (p >= 1f) return 1f
    fun bx(t: Float) = 3f * (1 - t) * (1 - t) * t * x1 + 3f * (1 - t) * t * t * x2 + t * t * t
    fun by(t: Float) = 3f * (1 - t) * (1 - t) * t * y1 + 3f * (1 - t) * t * t * y2 + t * t * t
    var lo = 0f
    var hi = 1f
    var t = p
    repeat(30) {
        val x = bx(t)
        if (abs(x - p) < 1e-5f) return by(t)
        if (x < p) lo = t else hi = t
        t = (lo + hi) / 2f
    }
    return by(t)
}

/** A spring from 0 to 1 (starting at rest) after [t] seconds. */
fun springAt(k: Float, c: Float, m: Float, t: Float): Float {
    if (t <= 0f) return 0f
    val w0 = sqrt(k / m)
    val z = c / (2f * sqrt(k * m))
    return when {
        z < 0.999f -> {
            val wd = w0 * sqrt(1f - z * z)
            1f - exp(-z * w0 * t) * (cos(wd * t) + (z * w0 / wd) * sin(wd * t))
        }
        z <= 1.001f -> 1f - exp(-w0 * t) * (1f + w0 * t)
        else -> {
            val s = sqrt(z * z - 1f)
            val r1 = -w0 * (z - s)
            val r2 = -w0 * (z + s)
            1f - (r2 * exp(r1 * t) - r1 * exp(r2 * t)) / (r2 - r1)
        }
    }
}

private val settleCache = HashMap<Triple<Float, Float, Float>, Float>()

/** How long a spring takes to settle (within 0.2 %), in seconds — what Figma shows as its duration. */
fun springSeconds(k: Float, c: Float, m: Float): Float = settleCache.getOrPut(Triple(k, c, m)) {
    val dt = 1f / 240f
    var t = 0f
    var last = 0f
    while (t < 8f) {
        if (abs(1f - springAt(k, c, m, t)) > 0.002f) last = t
        t += dt
    }
    (last + dt).coerceIn(0.05f, 8f)
}

/** How long this interaction's animation runs, in ms (a spring's own settle time). */
fun Reaction.motionMillis(): Int {
    if (canonical().anim == ProtoAnim.INSTANT) return 0
    val sp = easing.springOf(spring) ?: return duration.coerceIn(1, 10_000)
    return (springSeconds(sp[0], sp[1], sp[2]) * 1000f).roundToInt()
}

/** Time (0..1 of [motionMillis]) → progress along the animation (may overshoot with Back curves and springs). */
fun Reaction.ease(p: Float): Float {
    if (p <= 0f) return 0f
    if (p >= 1f) return 1f
    val sp = easing.springOf(spring)
    if (sp != null) return springAt(sp[0], sp[1], sp[2], p * springSeconds(sp[0], sp[1], sp[2]))
    val b = easing.bezierOf(bezier) ?: return p
    return cubicBezierAt(b[0], b[1], b[2], b[3], p)
}

fun ProtoDir.opposite(): ProtoDir = when (this) {
    ProtoDir.LEFT -> ProtoDir.RIGHT
    ProtoDir.RIGHT -> ProtoDir.LEFT
    ProtoDir.UP -> ProtoDir.DOWN
    ProtoDir.DOWN -> ProtoDir.UP
}

/** Whether the animation goes somewhere (the direction arrows apply). */
val ProtoAnim.directional: Boolean
    get() = this == ProtoAnim.MOVE_IN || this == ProtoAnim.MOVE_OUT || this == ProtoAnim.PUSH ||
        this == ProtoAnim.SLIDE_IN || this == ProtoAnim.SLIDE_OUT || this == ProtoAnim.SLIDE_LEFT || this == ProtoAnim.SLIDE_UP

/** The way back plays the way there in reverse (Figma's Back): Move in ← comes back as Move out →. */
fun reverseOf(anim: ProtoAnim, dir: ProtoDir): Pair<ProtoAnim, ProtoDir> = when (anim) {
    ProtoAnim.MOVE_IN -> ProtoAnim.MOVE_OUT to dir.opposite()
    ProtoAnim.MOVE_OUT -> ProtoAnim.MOVE_IN to dir.opposite()
    ProtoAnim.PUSH -> ProtoAnim.PUSH to dir.opposite()
    ProtoAnim.SLIDE_IN, ProtoAnim.SLIDE_LEFT, ProtoAnim.SLIDE_UP -> ProtoAnim.SLIDE_OUT to dir.opposite()
    ProtoAnim.SLIDE_OUT -> ProtoAnim.SLIDE_IN to dir.opposite()
    else -> anim to dir
}

/** A screen's place during a transition: moved, faded, scaled. */
class Pose(val dx: Float = 0f, val dy: Float = 0f, val alpha: Float = 1f, val scale: Float = 1f)

/** Both screens of a transition; [from] is null when the old one isn't drawn. */
class Poses(val from: Pose?, val to: Pose, val toOnTop: Boolean = true)

/**
 * Where the old and the new screen are at progress [t] (eased; may overshoot) of [anim] going [dir]:
 * Move in slides the new one over the old, Move out slides the old one away, Push moves both,
 * Slide in / out also shifts and fades the one underneath a little (Figma's offset).
 * [w] and [h] are how far a screen travels to leave the view.
 */
fun posesOf(anim: ProtoAnim, dir: ProtoDir, t: Float, w: Float, h: Float, back: Boolean = false): Poses {
    val te = t.coerceIn(0f, 1f)
    val ux = when (dir) { ProtoDir.LEFT -> -1f; ProtoDir.RIGHT -> 1f; else -> 0f }
    val uy = when (dir) { ProtoDir.UP -> -1f; ProtoDir.DOWN -> 1f; else -> 0f }
    val sx = ux * w
    val sy = uy * h
    fun incoming(k: Float = 1f) = Pose(dx = -sx * k * (1f - t), dy = -sy * k * (1f - t))
    fun outgoing(k: Float = 1f, alpha: Float = 1f) = Pose(dx = sx * k * t, dy = sy * k * t, alpha = alpha)
    return when (anim) {
        ProtoAnim.INSTANT, ProtoAnim.SMART -> Poses(null, Pose())
        ProtoAnim.DISSOLVE -> Poses(Pose(alpha = 1f - te), Pose(alpha = te))
        ProtoAnim.MOVE_IN -> Poses(Pose(), incoming())
        ProtoAnim.MOVE_OUT -> Poses(outgoing(), Pose(), toOnTop = false)
        ProtoAnim.PUSH -> Poses(outgoing(), incoming())
        ProtoAnim.SLIDE_IN, ProtoAnim.SLIDE_LEFT, ProtoAnim.SLIDE_UP -> Poses(outgoing(0.3f, 1f - 0.7f * te), incoming())
        ProtoAnim.SLIDE_OUT -> Poses(outgoing(), Pose(dx = -sx * 0.3f * (1f - t), dy = -sy * 0.3f * (1f - t), alpha = 0.3f + 0.7f * te), toOnTop = false)
        ProtoAnim.SCALE -> Poses(
            Pose(scale = 1f + (if (back) -0.08f else 0.08f) * te, alpha = 1f - te),
            Pose(scale = (if (back) 1.1f else 0.9f) + (if (back) -0.1f else 0.1f) * te, alpha = te),
        )
    }
}
