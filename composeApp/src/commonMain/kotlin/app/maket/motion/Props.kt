// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.motion

import app.maket.editor.bezierOf
import app.maket.editor.cubicBezierAt
import app.maket.editor.handles
import app.maket.editor.springAt
import app.maket.editor.springOf
import app.maket.editor.springSeconds
import app.maket.model.Ease
import app.maket.model.FillType
import app.maket.model.ImageScale
import app.maket.model.Key
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Pt
import app.maket.model.Seg
import app.maket.model.Track
import app.maket.model.Trim
import app.maket.model.Val
import kotlin.math.abs
import kotlin.math.hypot

/** How far between two keys at [p] (0..1 of the time between them); may overshoot. */
fun Ease.at(p: Float): Float {
    if (hold) return if (p >= 1f) 1f else 0f
    if (p <= 0f) return 0f
    if (p >= 1f) return 1f
    kind.springOf(spring)?.let { s -> return springAt(s[0], s[1], s[2], p * springSeconds(s[0], s[1], s[2])) }
    val b = kind.bezierOf(bezier) ?: return p
    return cubicBezierAt(b[0], b[1], b[2], b[3], p)
}

/**
 * Something of a layer that can change with time. Everything a layer has is here, a few things that go together as one (the
 * numbers of a shadow, the two of a size), so that a diamond stands for what a person would call one thing.
 */
class MProp(
    val id: String,
    /** Changing it may move other layers: what is around is laid out again. */
    val layout: Boolean = false,
    /** Steps from one value to the next, there is nothing between. */
    val steps: Boolean = false,
    /** It is not a value of the layer but something on top of it (a move, a turn, a size in shares): what it is at rest. */
    val rest: Val? = null,
    val get: (Node) -> Val?,
    val set: (Node, Val) -> Node,
)

object MProps {
    const val MOVE = "move"; const val X = "x"; const val Y = "y"; const val SCALE = "scale"; const val ROTATE = "rotate"
    const val SIZE = "size"; const val OPACITY = "opacity"; const val RADIUS = "radius"; const val TILT = "tilt"; const val TRIM = "trim"

    val moves = setOf(MOVE, X, Y, SCALE, ROTATE)

    private fun of(vararg v: Float) = Val(v.toList())
    private val made = HashMap<String, MProp>()
    private fun add(p: MProp) { made[p.id] = p }
    private fun move(id: String, rest: Val) = add(MProp(id, rest = rest, get = { rest }, set = { n, _ -> n }))

    init {
        move(MOVE, of(0f, 0f)); move(X, of(0f)); move(Y, of(0f)); move(SCALE, of(1f, 1f)); move(ROTATE, of(0f))
        add(MProp(OPACITY, get = { of(it.opacity) }, set = { n, v -> n.copy(opacity = v.v[0].coerceIn(0f, 1f)) }))
        add(MProp("visible", steps = true, get = { of(if (it.visible) 1f else 0f) }, set = { n, v -> n.copy(visible = v.v[0] > 0.5f) }))
        add(MProp(SIZE, layout = true, get = { of(it.w, it.h) }, set = { n, v ->
            val w = v.v[0].coerceAtLeast(0.01f); val h = v.v[1].coerceAtLeast(0.01f)
            if (w == n.w && h == n.h) n else if (n.type == NodeType.TEXT) n.grown(w, n.h).copy(autoWidth = n.autoWidth && abs(w - n.w) < 0.5f) else n.withBox(w, h)
        }))
        add(MProp(RADIUS, get = { if (it.cornerRadii.any { r -> r >= 0f }) Val((0..3).map { i -> it.cornerRadii.getOrNull(i)?.takeIf { r -> r >= 0f } ?: it.cornerRadius }) else of(it.cornerRadius) }, set = { n, v ->
            if (v.v.size == 1) n.copy(cornerRadius = v.v[0].coerceAtLeast(0f), cornerRadii = emptyList()) else n.copy(cornerRadii = v.v.map { it.coerceAtLeast(0f) })
        }))
        add(MProp(TILT, get = { of(it.tiltX, it.tiltY) }, set = { n, v -> n.copy(tiltX = v.v[0], tiltY = v.v[1]) }))
        add(MProp("solid", get = { of(it.depth, it.bevel, it.camera, it.lightDir, it.gloss) }, set = { n, v -> n.copy(depth = v.v[0].coerceAtLeast(0f), bevel = v.v[1].coerceAtLeast(0f), camera = v.v[2], lightDir = v.v[3], gloss = v.v[4].coerceIn(0f, 1f)) }))
        add(MProp(TRIM, get = { n -> (n.trim ?: Trim()).let { of(it.start, it.end, it.shift) } }, set = { n, v ->
            val t = Trim(v.v[0].coerceIn(0f, 1f), v.v[1].coerceIn(0f, 1f), v.v[2])
            n.copy(trim = t.takeIf { !it.isWhole })
        }))
        add(MProp("arc", get = { of(it.arcStart, it.arcSweep, it.arcRatio) }, set = { n, v -> n.copy(arcStart = v.v[0], arcSweep = v.v[1].coerceIn(-360f, 360f), arcRatio = v.v[2].coerceIn(0f, 1f)) }))
        add(MProp("star", get = { of(it.innerRatio, it.innerCorner) }, set = { n, v -> n.copy(innerRatio = v.v[0].coerceIn(0.01f, 1f), innerCorner = v.v[1]) }))
        add(MProp("font", layout = true, get = { of(it.fontSize, it.letterSpacing, it.lineHeight) }, set = { n, v -> n.copy(fontSize = v.v[0].coerceAtLeast(0.5f), letterSpacing = v.v[1], lineHeight = v.v[2].coerceAtLeast(0f)) }))
        add(MProp("text", layout = true, get = { Val(s = it.text) }, set = { n, v -> n.copy(text = v.s ?: n.text, spans = if (v.s != null && v.s != n.text) n.spans.mapNotNull { sp -> sp.copy(end = minOf(sp.end, v.s.length)).takeIf { it.end > it.start } } else n.spans) }))
        add(MProp("layout", layout = true, get = { n -> n.layout?.let { l -> of(l.gap, l.paddingH, l.paddingV, l.paddingR ?: l.paddingH, l.paddingB ?: l.paddingV, l.crossGap ?: l.gap) } }, set = { n, v ->
            n.layout?.let { l -> n.copy(layout = l.copy(
                gap = v.v[0], paddingH = v.v[1].coerceAtLeast(0f), paddingV = v.v[2].coerceAtLeast(0f),
                paddingR = if (l.paddingR == null && v.v[3] == v.v[1]) null else v.v[3].coerceAtLeast(0f), paddingB = if (l.paddingB == null && v.v[4] == v.v[2]) null else v.v[4].coerceAtLeast(0f),
                crossGap = if (l.crossGap == null && v.v[5] == v.v[0]) null else v.v[5],
            )) } ?: n
        }))
        // The points of a drawn line: a shape flows into another
        add(MProp("shape", get = { n -> n.shapeVal() }, set = { n, v -> n.withShape(v) }))
        add(MProp("photo", get = { of(it.exposure, it.contrast, it.saturation, it.temperature, it.imageOpacity) }, set = { n, v -> n.copy(exposure = v.v[0], contrast = v.v[1], saturation = v.v[2], temperature = v.v[3], imageOpacity = v.v[4].coerceIn(0f, 1f)) }))
        add(MProp("crop", get = { if (it.imageScale == ImageScale.CROP && it.imgW > 0f) of(it.imgX, it.imgY, it.imgW, it.imgH) else null }, set = { n, v -> n.copy(imgX = v.v[0], imgY = v.v[1], imgW = v.v[2], imgH = v.v[3]) }))
    }

    /** A property by its name: "fill/0" is the first paint, "stroke/0" the first line, "effect/1" the second effect. */
    fun of(id: String): MProp? = made[id] ?: indexed(id)?.also { made[id] = it }

    private fun indexed(id: String): MProp? {
        val i = id.substringAfter('/', "").toIntOrNull() ?: return null
        return when (id.substringBefore('/')) {
            "fill" -> MProp(id, get = { n -> n.fills.getOrNull(i)?.let { f ->
                when (f.type) {
                    FillType.SOLID -> Val(listOf(f.opacity), listOf(f.color))
                    FillType.IMAGE -> Val(listOf(f.opacity))
                    else -> {
                        val (a, b) = if (f.from != null && f.to != null) f.from to f.to else f.handles(n).let { (p, q) -> Pt((p.x - n.x) / n.w.coerceAtLeast(0.01f), (p.y - n.y) / n.h.coerceAtLeast(0.01f)) to Pt((q.x - n.x) / n.w.coerceAtLeast(0.01f), (q.y - n.y) / n.h.coerceAtLeast(0.01f)) }
                        Val(listOf(f.opacity, a.x, a.y, b.x, b.y) + f.stops.map { it.pos }, f.stops.map { it.color })
                    }
                }
            } }, set = { n, v -> n.fills.getOrNull(i)?.let { f ->
                val g = when {
                    f.type == FillType.SOLID && v.v.size == 1 && v.c.size == 1 -> f.copy(opacity = v.v[0].coerceIn(0f, 1f), color = v.c[0], varId = f.varId.takeIf { v.c[0] == f.color })
                    v.v.size == 1 -> f.copy(opacity = v.v[0].coerceIn(0f, 1f))
                    v.v.size == 5 + v.c.size && f.type != FillType.SOLID && f.type != FillType.IMAGE -> f.copy(
                        opacity = v.v[0].coerceIn(0f, 1f), from = Pt(v.v[1], v.v[2]), to = Pt(v.v[3], v.v[4]),
                        stops = v.c.mapIndexed { k, c -> app.maket.model.GradientStop(v.v[5 + k], c) },
                    )
                    else -> f
                }
                n.copy(fills = n.fills.mapIndexed { k, x -> if (k == i) g else x })
            } ?: n })
            "stroke" -> MProp(id, get = { n -> n.strokes.getOrNull(i)?.let { s -> Val(listOf(s.width, s.dash, s.gap), listOf(s.color)) } }, set = { n, v -> n.strokes.getOrNull(i)?.let { s ->
                val k = if (s.width > 0.001f) v.v[0] / s.width else 1f
                n.copy(strokes = n.strokes.mapIndexed { j, x -> if (j == i) s.copy(width = v.v[0].coerceAtLeast(0f), dash = v.v[1].coerceAtLeast(0f), gap = v.v[2].coerceAtLeast(0f), color = v.c[0], sides = s.sides.map { it * k }, varId = s.varId.takeIf { v.c[0] == s.color }) else x })
            } ?: n })
            "effect" -> MProp(id, get = { n -> n.effects.getOrNull(i)?.let { e ->
                Val(listOf(e.x, e.y, e.blur, e.spread, e.size, e.density, e.angle, e.light, e.refraction, e.depth, e.dispersion, e.splay, e.highlight, e.rimWidth, e.glow, e.progStart, e.progEnd), listOf(e.color, e.color2))
            } }, set = { n, v -> n.effects.getOrNull(i)?.let { e ->
                n.copy(effects = n.effects.mapIndexed { j, x -> if (j != i) x else e.copy(
                    x = v.v[0], y = v.v[1], blur = v.v[2].coerceAtLeast(0f), spread = v.v[3], size = v.v[4].coerceAtLeast(0.1f), density = v.v[5].coerceIn(0f, 1f), angle = v.v[6], light = v.v[7].coerceAtLeast(0f),
                    refraction = v.v[8].coerceIn(0f, 100f), depth = v.v[9].coerceAtLeast(0f), dispersion = v.v[10].coerceIn(0f, 100f), splay = v.v[11].coerceIn(0f, 100f), highlight = v.v[12].coerceAtLeast(0f),
                    rimWidth = v.v[13].coerceAtLeast(0f), glow = v.v[14].coerceAtLeast(0f), progStart = v.v[15], progEnd = v.v[16], color = v.c[0], color2 = v.c[1],
                ) })
            } ?: n })
            else -> null
        }
    }

    /** Everything that can change of a layer like [n], in the order it is shown. */
    fun idsFor(n: Node, self: Boolean = false): List<String> = buildList {
        if (!self) { add(MOVE); add(SCALE); add(ROTATE); add(TILT) }
        add(OPACITY)
        if (!self) add("visible")
        if (n.type != NodeType.GROUP && n.type != NodeType.LINE) add(SIZE)
        if (n.type == NodeType.RECT || n.type == NodeType.FRAME || n.type == NodeType.IMAGE || n.type == NodeType.POLYGON || n.type == NodeType.STAR || n.type == NodeType.PATH) add(RADIUS)
        if (n.type != NodeType.GROUP && n.type != NodeType.IMAGE) n.fills.forEachIndexed { i, f -> if (f.visible) add("fill/$i") }
        n.strokes.forEachIndexed { i, s -> if (s.visible) add("stroke/$i") }
        if (n.strokes.any { it.visible && it.width > 0f } && n.type != NodeType.TEXT && n.type != NodeType.GROUP) add(TRIM)
        n.effects.forEachIndexed { i, e -> if (e.visible) add("effect/$i") }
        if (n.type == NodeType.TEXT) { add("text"); add("font") }
        if (n.type == NodeType.ELLIPSE) add("arc")
        if (n.type == NodeType.STAR) add("star")
        if ((n.type == NodeType.PATH || n.type == NodeType.LINE) && (n.points.isNotEmpty() || n.segs.isNotEmpty())) add("shape")
        if (n.layout != null) add("layout")
        if (n.type == NodeType.IMAGE) { add("photo"); if (n.imageScale == ImageScale.CROP && n.imgW > 0f) add("crop") }
        if (!self && n.depth > 0f) add("solid")
    }
}

/** Another size, the first corner where it was, however the layer is turned. */
internal fun Node.grown(nw: Float, nh: Float): Node {
    if (rotation == 0f) return copy(w = nw, h = nh)
    val d = app.maket.model.rotateVector(androidx.compose.ui.geometry.Offset((nw - w) / 2f, (nh - h) / 2f), rotation)
    return copy(x = x + w / 2f + d.x - nw / 2f, y = y + h / 2f + d.y - nh / 2f, w = nw, h = nh)
}

/** A new box for a shape: its own points go with it. */
private fun Node.withBox(nw: Float, nh: Float): Node {
    if (points.isEmpty() && segs.isEmpty()) return grown(nw, nh)
    val kx = if (w > 0.01f) nw / w else 1f; val ky = if (h > 0.01f) nh / h else 1f
    return grown(nw, nh).copy(points = points.map { it.scaled(kx, ky) }, segs = segs.map { s -> Seg(s.k, s.p.mapIndexed { i, v -> if (i % 2 == 0) v * kx else v * ky }) })
}

/** A drawn shape as numbers: how far its corner is from where it was designed, its box, then its points (or pieces, whose kinds are in the words). */
internal fun Node.shapeVal(): Val? = when {
    points.isNotEmpty() -> Val(ArrayList<Float>(4 + points.size * 7).also { o -> o += 0f; o += 0f; o += w; o += h; points.forEach { p -> o += p.x; o += p.y; o += p.ix; o += p.iy; o += p.ox; o += p.oy; o += p.r } }, s = "p" + points.joinToString("") { it.m.toString() })
    segs.isNotEmpty() -> Val(ArrayList<Float>().also { o -> o += 0f; o += 0f; o += w; o += h; segs.forEach { o.addAll(it.p) } }, s = "s" + segs.joinToString("") { it.k.toString() })
    else -> null
}

private fun Node.withShape(v: Val): Node {
    val kinds = v.s ?: return this
    // (a point pulled out moves the corner the others are counted from)
    val at = copy(x = x + v.v[0], y = y + v.v[1], w = v.v[2].coerceAtLeast(0f), h = v.v[3].coerceAtLeast(0f))
    return if (kinds.startsWith("p")) at.copy(points = List(kinds.length - 1) { i -> val o = 4 + i * 7; Pt(v.v[o], v.v[o + 1], v.v[o + 2], v.v[o + 3], v.v[o + 4], v.v[o + 5], kinds[i + 1] - '0', v.v[o + 6]) })
    else { var o = 4; at.copy(segs = kinds.drop(1).map { c -> val n = when (c) { '0', '1' -> 2; '2' -> 4; '3' -> 6; else -> 0 }; Seg(c - '0', v.v.subList(o, o + n).toList()).also { o += n } }) }
}

// ------------------------------------------------------------------ between two values

internal fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

internal fun mixColor(a: Long, b: Long, t: Float): Long {
    if (a == b) return a
    fun ch(c: Long, s: Int) = ((c shr s) and 0xFF).toFloat()
    // (what can't be seen has no colour of its own: it only fades)
    val ca = if (ch(a, 24) == 0f) (a and 0xFF000000L) or (b and 0xFFFFFF) else a
    val cb = if (ch(b, 24) == 0f) (b and 0xFF000000L) or (a and 0xFFFFFF) else b
    fun m(s: Int) = (mix(ch(ca, s), ch(cb, s), t) + 0.5f).toLong().coerceIn(0, 255) shl s
    return m(24) or m(16) or m(8) or m(0)
}

private val NUMBER = Regex("[-−]?(?:\\d{1,3}(?:[ \\u00A0\\u202F]\\d{3})+|\\d+)(?:[.,]\\d+)?")

/** The one number in a text and where it stands; null when there is none, or more than one. */
internal fun numberIn(s: String): Triple<IntRange, Double, Int>? {
    val m = NUMBER.findAll(s).toList().singleOrNull() ?: return null
    val t = m.value.trimEnd(' ', '\u00A0', '\u202F')
    val plain = t.replace(" ", "").replace("\u00A0", "").replace("\u202F", "").replace('−', '-').replace(',', '.')
    val v = plain.toDoubleOrNull() ?: return null
    return Triple(m.range.first until m.range.first + t.length, v, plain.substringAfter('.', "").length)
}

/** [v] written the way the numbers in [like] are: as many digits after the point, thousands set apart the same. */
internal fun numberLike(v: Double, like: String, digits: Int): String {
    var k = 1.0; repeat(digits) { k *= 10 }
    val n = kotlin.math.round(abs(v) * k).toLong()
    val whole = (n / k.toLong()).toString()
    val gap = like.firstOrNull { it == ' ' || it == '\u00A0' || it == '\u202F' }
    val set = if (gap == null || whole.length < 4) whole else whole.reversed().chunked(3).joinToString(gap.toString()).reversed()
    val tail = if (digits == 0) "" else (if (',' in like) "," else ".") + (n % k.toLong()).toString().padStart(digits, '0')
    return (if (v < 0 && n != 0L) "-" else "") + set + tail
}

/** Words on their way from [a] to [b]: when only a number in them differs, it counts; else they change at the end. */
private fun mixWords(a: String, b: String, t: Float): String {
    if (a == b) return a
    val x = numberIn(a); val y = numberIn(b)
    if (x != null && y != null && a.substring(0, x.first.first) == b.substring(0, y.first.first) && a.substring(x.first.last + 1) == b.substring(y.first.last + 1)) {
        val like = b.substring(y.first).let { s -> if (s.any { it == ' ' || it == '\u00A0' || it == '\u202F' }) s else a.substring(x.first).takeIf { o -> o.any { it == ' ' || it == '\u00A0' || it == '\u202F' } }?.let { o -> if (',' in s || '.' in s) s + o.first { it == ' ' || it == '\u00A0' || it == '\u202F' } else o } ?: s }
        return b.substring(0, y.first.first) + numberLike(x.second + (y.second - x.second) * t, like, maxOf(x.third, y.third)) + b.substring(y.first.last + 1)
    }
    return if (t >= 1f) b else a
}

internal fun mix(a: Val, b: Val, t: Float): Val {
    if (t == 0f || a == b) return a
    if (t == 1f) return b
    val apart = a.v.size != b.v.size || a.c.size != b.c.size
    // One radius and four: each corner from the one
    if (apart && a.c.size == b.c.size && a.v.size + b.v.size == 5) return mix(if (a.v.size == 1) a.copy(v = List(4) { a.v[0] }) else a, if (b.v.size == 1) b.copy(v = List(4) { b.v[0] }) else b, t)
    if (apart || a.v.isNotEmpty() && a.s != null && b.s != null && a.s != b.s) return if (t >= 1f) b else a
    return Val(if (a.v.isEmpty()) a.v else List(a.v.size) { mix(a.v[it], b.v[it], t) }, if (a.c.isEmpty()) a.c else List(a.c.size) { mixColor(a.c[it], b.c[it], t.coerceIn(0f, 1f)) }, if (a.s != null && b.s != null) mixWords(a.s, b.s, t) else a.s)
}

/** What the track says at [t]; before the first key as at it, after the last as at that. */
fun Track.at(t: Float, steps: Boolean = false): Val? {
    if (keys.isEmpty()) return null
    if (t <= keys[0].t) return keys[0].at
    val last = keys[keys.size - 1]
    if (t >= last.t) return last.at
    var lo = 0; var hi = keys.size - 1
    while (hi - lo > 1) { val m = (lo + hi) ushr 1; if (keys[m].t <= t) lo = m else hi = m }
    val a = keys[lo]; val b = keys[hi]
    val p = (t - a.t) / (b.t - a.t).coerceAtLeast(0.001f)
    if (steps) return a.at
    val e = b.ease.at(p)
    if (prop == MProps.MOVE && (a.bend.size == 4 || b.bend.size == 4)) return WayBetween(a, b).at(e)
    return mix(a.at, b.at, e)
}

/** The bent way between two places, gone over evenly. */
class WayBetween(a: Key, b: Key) {
    private val x0 = a.at.v[0]; private val y0 = a.at.v[1]; private val x3 = b.at.v[0]; private val y3 = b.at.v[1]
    private val x1 = x0 + (a.bend.getOrNull(2) ?: 0f); private val y1 = y0 + (a.bend.getOrNull(3) ?: 0f)
    private val x2 = x3 + (b.bend.getOrNull(0) ?: 0f); private val y2 = y3 + (b.bend.getOrNull(1) ?: 0f)
    private val far = FloatArray(N + 1)

    init {
        var px = x0; var py = y0
        for (i in 1..N) { val s = i / N.toFloat(); val x = bx(s); val y = by(s); far[i] = far[i - 1] + hypot(x - px, y - py); px = x; py = y }
    }

    private fun bx(s: Float): Float { val u = 1f - s; return u * u * u * x0 + 3f * u * u * s * x1 + 3f * u * s * s * x2 + s * s * s * x3 }
    private fun by(s: Float): Float { val u = 1f - s; return u * u * u * y0 + 3f * u * u * s * y1 + 3f * u * s * s * y2 + s * s * s * y3 }

    /** [e]: the share of the way gone; beyond its ends (an overshoot) straight on. */
    fun at(e: Float): Val {
        val whole = far[N]
        if (whole < 0.01f) return Val(listOf(mix(x0, x3, e), mix(y0, y3, e)))
        if (e < 0f || e > 1f) {
            val s = if (e < 0f) 0.02f else 0.98f; val ex = if (e < 0f) x0 else x3; val ey = if (e < 0f) y0 else y3
            val dx = (if (e < 0f) bx(s) - ex else ex - bx(s)); val dy = (if (e < 0f) by(s) - ey else ey - by(s)); val d = hypot(dx, dy).coerceAtLeast(0.001f)
            val over = (if (e < 0f) e else e - 1f) * whole
            return Val(listOf(ex + dx / d * over, ey + dy / d * over))
        }
        val want = e * whole
        var i = 1; while (i < N && far[i] < want) i++
        val s = (i - 1 + (want - far[i - 1]) / (far[i] - far[i - 1]).coerceAtLeast(0.0001f)) / N
        return Val(listOf(bx(s), by(s)))
    }

    /** Which way it goes there, degrees (0 = to the right). */
    fun heading(e: Float): Float {
        val a = at((e - 0.01f).coerceIn(0f, 0.98f)); val b = at((e + 0.01f).coerceIn(0.02f, 1f))
        return kotlin.math.atan2(b.v[1] - a.v[1], b.v[0] - a.v[0]) * 180f / kotlin.math.PI.toFloat()
    }

    private companion object { const val N = 32 }
}
