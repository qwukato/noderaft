// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.motion

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import app.maket.model.ClipBy
import app.maket.model.ClipOrder
import app.maket.model.ClipPhase
import app.maket.model.Ease
import app.maket.model.MotionClip
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.ProtoEasing
import app.maket.model.newId
import app.maket.ui.tr
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** What a ready-made animation does to a layer (or a letter) at a moment, on top of everything else. */
class Fx {
    var dx = 0f; var dy = 0f; var turn = 0f
    var sx = 1f; var sy = 1f
    var alpha = 1f; var blur = 0f
    var tiltX = 0f; var tiltY = 0f
    /** The part that is seen: left, top, right, bottom, in shares. */
    var l = 0f; var t = 0f; var r = 1f; var b = 1f
    /** The part of its lines that is drawn. */
    var trim: Pair<Float, Float>? = null
    /** Turns and grows around this point and not its middle. */
    var px = -1f; var py = -1f
    val still: Boolean get() = dx == 0f && dy == 0f && turn == 0f && sx == 1f && sy == 1f && alpha == 1f && blur == 0f && tiltX == 0f && tiltY == 0f && l == 0f && t == 0f && r == 1f && b == 1f && trim == null
}

/** What a look goes by: how large the thing is, and the frame it is in (to come from outside of it). */
class Stage(val box: Rect, val frame: Rect, /** A letter, a word or a line, not a layer. */ val part: Boolean = false)

/**
 * A ready-made animation. [draw] puts it into an [Fx]: [e] is how far it has come, 0 (away) to 1 (at rest), eased; a loop gets the
 * share of its round gone over instead. The way out is the way in, backwards, to the side it is told to go to.
 */
class Look(
    val id: String, val title: () -> String, val phases: Set<ClipPhase>,
    /** Has sides to come from. */ val sided: Boolean = false,
    /** Made for text: what it goes over if nothing else is said. */ val by: ClipBy = ClipBy.LAYER,
    val length: Float = 600f, val ease: Ease = Ease(ProtoEasing.EASE_OUT), val overlap: Float = 0.5f, val dir: Int = 0, val times: Int = 1,
    /** Only for what has lines. */ val lines: Boolean = false, /** Only for text. */ val words: Boolean = false,
    val draw: Fx.(e: Float, c: MotionClip, s: Stage) -> Unit,
) {
    fun clip(phase: ClipPhase, start: Float, n: Node?): MotionClip {
        val text = n?.type == NodeType.TEXT
        return MotionClip(
            newId(), id, phase, start, if (phase == ClipPhase.LOOP) length else length,
            if (phase == ClipPhase.OUT && ease.kind == ProtoEasing.EASE_OUT) Ease(ProtoEasing.EASE_IN) else if (phase == ClipPhase.OUT && ease.kind == ProtoEasing.EASE_OUT_BACK) Ease(ProtoEasing.EASE_IN_BACK) else ease,
            dir = if (phase == ClipPhase.OUT && sided) dir xor 1 else dir, by = if (by.ofText() && !text) ClipBy.LAYER else by, overlap = overlap, times = times,
        )
    }
}

fun ClipBy.ofText() = this == ClipBy.LETTER || this == ClipBy.WORD || this == ClipBy.LINE

private val IN_OUT = setOf(ClipPhase.IN, ClipPhase.OUT)
private val ROUND = setOf(ClipPhase.LOOP)
private const val TAU = (2 * PI).toFloat()

/** Where a side is: 0 below, 1 above, 2 left, 3 right. */
private fun side(dir: Int): Offset = when (dir) { 1 -> Offset(0f, -1f); 2 -> Offset(-1f, 0f); 3 -> Offset(1f, 0f); else -> Offset(0f, 1f) }

private fun smooth(p: Float) = p.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

/** A ball let go: falls, and jumps lower each time. */
private fun bounced(p: Float): Float {
    val n = 7.5625f; val d = 2.75f
    return when {
        p < 1f / d -> n * p * p
        p < 2f / d -> (p - 1.5f / d).let { n * it * it + 0.75f }
        p < 2.5f / d -> (p - 2.25f / d).let { n * it * it + 0.9375f }
        else -> (p - 2.625f / d).let { n * it * it + 0.984375f }
    }
}

object Looks {
    val all: List<Look> = listOf(
        Look("fade", { tr("Fade", "Проявление") }, IN_OUT, length = 400f) { e, _, _ -> alpha = e.coerceIn(0f, 1f) },
        Look("rise", { tr("Rise", "Подъём") }, IN_OUT, sided = true) { e, c, s ->
            val far = (if (s.part) s.box.height * 0.9f else 24f + min(s.box.width, s.box.height) * 0.12f) * c.amount; val o = side(c.dir)
            dx = o.x * far * (1f - e); dy = o.y * far * (1f - e); alpha = smooth(e * 1.25f)
        },
        Look("slide", { tr("Slide in", "Выезд") }, IN_OUT, sided = true, length = 700f, dir = 2) { e, c, s ->
            // From wholly outside the frame
            val q = (1f - e) * c.amount
            when (c.dir) {
                1 -> dy = -(s.box.bottom - s.frame.top + 8f) * q
                2 -> dx = -(s.box.right - s.frame.left + 8f) * q
                3 -> dx = (s.frame.right - s.box.left + 8f) * q
                else -> dy = (s.frame.bottom - s.box.top + 8f) * q
            }
        },
        Look("pop", { tr("Pop", "Хлопок") }, IN_OUT, length = 500f, ease = Ease(ProtoEasing.CUSTOM_BEZIER, listOf(0.34f, 1.56f, 0.64f, 1f))) { e, c, _ ->
            val k = max(0f, 1f - (1f - e) * c.amount.coerceIn(0.1f, 1f)); sx = k; sy = k; alpha = (e * 3f).coerceIn(0f, 1f)
        },
        Look("zoom", { tr("Zoom", "Зум") }, IN_OUT, length = 700f) { e, c, _ -> val k = 1f + 0.35f * c.amount * (1f - e); sx = k; sy = k; alpha = smooth(e) },
        Look("blur", { tr("Focus", "Фокус") }, IN_OUT, length = 700f) { e, c, s -> blur = (if (s.part) min(14f, s.box.height * 0.35f) else 24f) * c.amount * (1f - e).coerceAtLeast(0f); alpha = smooth(e) },
        Look("wipe", { tr("Wipe", "Шторка") }, IN_OUT, sided = true, length = 700f, dir = 2, ease = Ease(ProtoEasing.EASE_IN_OUT)) { e, c, _ ->
            val k = e.coerceIn(0f, 1f)
            when (c.dir) { 1 -> b = k; 2 -> r = k; 3 -> l = 1f - k; else -> t = 1f - k }
        },
        Look("flip", { tr("Flip", "Переворот") }, IN_OUT, sided = true, length = 800f, dir = 2, ease = Ease(ProtoEasing.EASE_OUT)) { e, c, _ ->
            val a = 90f * c.amount * (1f - e)
            when (c.dir) { 0 -> tiltX = -a; 1 -> tiltX = a; 2 -> tiltY = -a; else -> tiltY = a }
            alpha = (e * 4f).coerceIn(0f, 1f)
        },
        Look("spin", { tr("Spin", "Вращение") }, IN_OUT, length = 800f) { e, c, _ -> turn = -180f * c.amount * (1f - e); val k = max(0f, e); sx = k; sy = k; alpha = (e * 2f).coerceIn(0f, 1f) },
        Look("drop", { tr("Bounce", "Отскок") }, IN_OUT, length = 1000f, ease = Ease(ProtoEasing.LINEAR), dir = 1) { e, c, s ->
            dy = -(if (s.part) s.box.height * 2.2f else min(s.box.bottom - s.frame.top, 120f + s.box.height)) * c.amount * (1f - bounced(e.coerceIn(0f, 1f))); alpha = (e * 5f).coerceIn(0f, 1f)
        },
        Look("stretch", { tr("Stretch", "Растяжение") }, IN_OUT, sided = true, length = 600f, dir = 2, ease = Ease(ProtoEasing.CUSTOM_BEZIER, listOf(0.34f, 1.3f, 0.64f, 1f))) { e, c, _ ->
            val k = max(0f, e)
            when (c.dir) { 0 -> { sy = k; px = 0.5f; py = 1f }; 1 -> { sy = k; px = 0.5f; py = 0f }; 2 -> { sx = k; px = 0f; py = 0.5f }; else -> { sx = k; px = 1f; py = 0.5f } }
        },
        Look("draw", { tr("Draw the line", "Рисование линии") }, IN_OUT, length = 1000f, lines = true, ease = Ease(ProtoEasing.EASE_IN_OUT)) { e, _, _ -> trim = 0f to e.coerceIn(0f, 1f) },
        // text
        Look("type", { tr("Typewriter", "Печать") }, IN_OUT, by = ClipBy.LETTER, length = 1200f, ease = Ease(ProtoEasing.LINEAR), overlap = 0f, words = true) { e, _, _ -> alpha = if (e > 0f) 1f else 0f },
        Look("letters", { tr("By letters", "По буквам") }, IN_OUT, by = ClipBy.LETTER, length = 900f, overlap = 0.35f, words = true) { e, c, s -> dy = s.box.height * 0.6f * c.amount * (1f - e); alpha = smooth(e) },
        Look("words", { tr("By words", "По словам") }, IN_OUT, by = ClipBy.WORD, length = 900f, overlap = 0.45f, words = true) { e, c, s -> dy = s.box.height * 0.45f * c.amount * (1f - e); blur = min(10f, s.box.height * 0.25f) * (1f - e).coerceAtLeast(0f); alpha = smooth(e) },
        Look("lines", { tr("By lines", "По строкам") }, IN_OUT, by = ClipBy.LINE, length = 900f, overlap = 0.55f, words = true) { e, c, s -> dy = s.box.height * 0.5f * c.amount * (1f - e); alpha = smooth(e) },
        Look("jump", { tr("Letters jump in", "Буквы с отскоком") }, IN_OUT, by = ClipBy.LETTER, length = 1100f, overlap = 0.4f, words = true, ease = Ease(ProtoEasing.CUSTOM_BEZIER, listOf(0.34f, 1.56f, 0.64f, 1f))) { e, c, _ ->
            val k = max(0f, 1f - (1f - e) * c.amount.coerceIn(0.1f, 1f)); sx = k; sy = k; alpha = (e * 3f).coerceIn(0f, 1f)
        },
        // round and round
        Look("pulse", { tr("Pulse", "Пульс") }, ROUND, length = 1000f, ease = Ease(ProtoEasing.LINEAR)) { p, c, _ -> val k = 1f + 0.08f * c.amount * sin(p * TAU / 2f); sx = k; sy = k },
        Look("heart", { tr("Heartbeat", "Сердцебиение") }, ROUND, length = 1200f, ease = Ease(ProtoEasing.LINEAR)) { p, c, _ ->
            fun beat(at: Float, w: Float) = (1f - abs(p - at) / w).coerceAtLeast(0f).let(::smooth)
            val k = 1f + 0.16f * c.amount * max(beat(0.14f, 0.14f), 0.7f * beat(0.42f, 0.14f)); sx = k; sy = k
        },
        Look("shake", { tr("Shake", "Тряска") }, ROUND, length = 500f, ease = Ease(ProtoEasing.LINEAR)) { p, c, s -> dx = (if (s.part) 2f else 8f) * c.amount * sin(p * TAU * 3f) * (1f - p) },
        Look("wiggle", { tr("Wiggle", "Покачивание") }, ROUND, length = 800f, ease = Ease(ProtoEasing.LINEAR)) { p, c, _ -> turn = 6f * c.amount * sin(p * TAU * 2f) * sin(p * TAU / 2f) },
        Look("float", { tr("Float", "Парение") }, ROUND, length = 2000f, ease = Ease(ProtoEasing.LINEAR)) { p, c, s -> dy = -(if (s.part) s.box.height * 0.15f else 10f) * c.amount * sin(p * TAU) },
        Look("hop", { tr("Hop", "Прыжки") }, ROUND, length = 800f, ease = Ease(ProtoEasing.LINEAR)) { p, c, s ->
            val h = sin(p * TAU / 2f); dy = -(if (s.part) s.box.height * 0.5f else 24f) * c.amount * h
            val low = (1f - h / 0.35f).coerceAtLeast(0f) * 0.08f * c.amount.coerceAtMost(2f); sx = 1f + low; sy = 1f - low; px = 0.5f; py = 1f
        },
        Look("rotate", { tr("Turn round", "Оборот") }, ROUND, length = 1500f, ease = Ease(ProtoEasing.LINEAR)) { p, c, _ -> turn = 360f * p * (if (c.dir == 1) -1f else 1f) },
        Look("swing", { tr("Swing", "Маятник") }, ROUND, length = 1600f, ease = Ease(ProtoEasing.LINEAR)) { p, c, _ -> turn = 10f * c.amount * sin(p * TAU); px = 0.5f; py = 0f },
        Look("blink", { tr("Blink", "Мигание") }, ROUND, length = 1000f, ease = Ease(ProtoEasing.LINEAR)) { p, c, _ -> alpha = 1f - c.amount.coerceIn(0f, 1f) * (0.5f - 0.5f * kotlin.math.cos(p * TAU)) },
        Look("jelly", { tr("Jelly", "Желе") }, ROUND, length = 900f, ease = Ease(ProtoEasing.LINEAR)) { p, c, _ -> val k = 0.14f * c.amount * sin(p * TAU * 2f) * (1f - p); sx = 1f + k; sy = 1f - k },
        Look("turn3d", { tr("Turn in 3D", "Оборот 3D") }, ROUND, length = 2000f, ease = Ease(ProtoEasing.LINEAR)) { p, c, _ -> if (c.dir < 2) tiltX = 360f * p else tiltY = 360f * p },
        Look("wave", { tr("Wave", "Волна") }, ROUND, by = ClipBy.LETTER, length = 1600f, words = true, ease = Ease(ProtoEasing.LINEAR)) { p, c, s -> dy = -s.box.height * 0.25f * c.amount * sin(p * TAU) },
    )
    private val byId = all.associateBy { it.id }
    fun of(id: String): Look? = byId[id]

    /** Those that suit a layer like [n]. */
    fun forLayer(n: Node, phase: ClipPhase): List<Look> = all.filter { k ->
        phase in k.phases && (!k.words || n.type == NodeType.TEXT) && (!k.lines || n.type == NodeType.LINE || n.type == NodeType.PATH || n.strokes.any { it.visible && it.width > 0f } && n.type != NodeType.TEXT && n.type != NodeType.GROUP)
    }
}

/** Puts [clip] at [p] (0..1 of its own time) into [fx]. */
internal fun MotionClip.put(p: Float, fx: Fx, s: Stage) {
    val look = Looks.of(look) ?: return
    when (phase) {
        ClipPhase.IN -> look.draw(fx, ease.at(p), this, s)
        ClipPhase.OUT -> look.draw(fx, 1f - ease.at(p), this, s)
        ClipPhase.LOOP -> if (p in 0f..1f) { val r = p * times.coerceAtLeast(1); look.draw(fx, ease.at(if (p >= 1f) 1f else r - kotlin.math.floor(r)), this, s) }
    }
}

/** When the [i]-th of [n] parts is at [p] of the whole: each takes [MotionClip.overlap] of the time, and they set out evenly. */
internal fun MotionClip.partAt(p: Float, i: Int, n: Int): Float {
    val k = place(i, n)
    if (phase == ClipPhase.LOOP) {
        // A wave: the same round for all, each a little later
        if (p <= 0f || p >= 1f) return -1f
        val r = p * times.coerceAtLeast(1) - k * (1f - overlap) * 0.999f
        return if (times > 1 || Looks.of(look)?.words == true) (r - kotlin.math.floor(r)) / times.coerceAtLeast(1) else r.coerceIn(0f, 1f)
    }
    val own = overlap.coerceIn(0f, 1f)
    val from = k * (1f - own)
    return if (own < 0.001f) { if (p > from || p >= 1f) 1f else 0f } else ((p - from) / own).coerceIn(0f, 1f)
}

/** Whose turn the [i]-th part is, 0 (first) to 1 (last). */
private fun MotionClip.place(i: Int, n: Int): Float {
    if (n <= 1) return 0f
    return when (order) {
        ClipOrder.FORWARD -> i / (n - 1f)
        ClipOrder.BACKWARD -> 1f - i / (n - 1f)
        ClipOrder.CENTER -> abs(i - (n - 1) / 2f) / ((n - 1) / 2f)
        // (the same every time: a film is made twice alike)
        ClipOrder.RANDOM -> { var h = i * 374761393 + id.hashCode() * 668265263 + n; h = (h xor (h ushr 13)) * 1274126177; ((h xor (h ushr 16)) and 0xFFFF) / 65535f }
    }
}
