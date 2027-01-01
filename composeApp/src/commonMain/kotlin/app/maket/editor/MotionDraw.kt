// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.PathSegment
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import app.maket.model.ClipBy
import app.maket.model.Effect
import app.maket.model.Node
import app.maket.model.TextPart
import app.maket.model.Trim
import app.maket.model.center
import app.maket.motion.Fx
import app.maket.motion.Stage
import app.maket.motion.partAt
import app.maket.motion.put
import app.maket.platform.drawBlurredLayer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// How a layer is painted at a moment of its timeline (see app.maket.motion): what its own properties can't tell.

/** As opaque as it is now. */
internal val Node.shown: Float get() = pose?.let { opacity * it.alpha } ?: opacity

/** The layer without what its timeline does to it as a whole: painted into a canvas already grown (and faded). */
internal fun Node.unscaled(): Node {
    (cachedFlat as? Node)?.let { return it }
    return copy(pose = pose?.copy(sx = 1f, sy = 1f)?.takeIf { !it.isPlain }).also {
        it.home = home; it.cachedLayout = cachedLayout; it.cachedLayoutBy = cachedLayoutBy
        cachedFlat = it
    }
}

/** What of its lines is drawn: its own trim, and how far an animation has drawn them. */
internal fun Node.drawnTrim(): Trim? {
    val a = trim?.takeIf { !it.isWhole }; val b = pose?.trim
    if (a == null || b == null) return a ?: b
    return Trim(a.start + (a.end - a.start) * b.start, a.start + (a.end - a.start) * b.end, a.shift)
}

/** Every line of the path on its own. */
internal fun Path.contours(): List<Path> {
    val out = ArrayList<Path>()
    var p: Path? = null
    for (s in pieces()) {
        val q = s.points
        when (s.type) {
            PathSegment.Type.Move -> p = Path().also { it.moveTo(q[0], q[1]); out += it }
            PathSegment.Type.Line -> p?.lineTo(q[2], q[3])
            PathSegment.Type.Quadratic -> p?.quadraticTo(q[2], q[3], q[4], q[5])
            PathSegment.Type.Cubic -> p?.cubicTo(q[2], q[3], q[4], q[5], q[6], q[7])
            PathSegment.Type.Close -> p?.close()
            else -> {}
        }
    }
    return out
}

/** The part of every line of the path that [t] leaves, and its two ends with the ways they look (from, tip) for arrow heads. */
internal class Trimmed(val path: Path, val head: Pair<Offset, Offset>?, val tail: Pair<Offset, Offset>?)

internal fun Path.trimmed(t: Trim): Trimmed {
    val out = Path(); var head: Pair<Offset, Offset>? = null; var tail: Pair<Offset, Offset>? = null
    val a = min(t.start, t.end); val z = max(t.start, t.end)
    if (z - a <= 0.0005f) return Trimmed(out, null, null)
    for (c in contours()) {
        val m = PathMeasure().apply { setPath(c, false) }
        val len = m.length
        if (len <= 0.001f) continue
        // (moved on, it may run over the end of the line and on from its beginning)
        val from = ((a + t.shift) % 1f + 1f) % 1f; val to = from + (z - a)
        m.getSegment(from * len, min(1f, to) * len, out, true)
        if (to > 1f) m.getSegment(0f, (to - 1f) * len, out, true)
        fun end(d: Float, back: Float) = (m.getPosition(d) - m.getTangent(d) * back).let { it to m.getPosition(d) }
        head = end((if (to > 1f) to - 1f else to) * len, 10f); tail = end(from * len, -10f)
    }
    return Trimmed(out, head, tail)
}

/** The part of the layer that is seen ([seen]: left, top, right, bottom in shares); a side not touched lets shadows and lines out. */
internal inline fun DrawScope.seenPart(node: Node, seen: List<Float>, block: DrawScope.() -> Unit) {
    val c = node.center(); val far = 4000f + node.w + node.h
    val l = if (seen[0] <= 0f) node.x - far else node.x + node.w * seen[0]
    val t = if (seen[1] <= 0f) node.y - far else node.y + node.h * seen[1]
    val r = if (seen[2] >= 1f) node.x + node.w + far else node.x + node.w * seen[2]
    val b = if (seen[3] >= 1f) node.y + node.h + far else node.y + node.h * seen[3]
    if (r <= l || b <= t) return
    withTransform({
        if (node.rotation != 0f) rotate(node.rotation, c)
        clipRect(l, t, r, b)
        if (node.rotation != 0f) rotate(-node.rotation, c)
    }) { block() }
}

// ------------------------------------------------------------------ text, letter by letter

/** A letter, a word or a line of a laid out text, as a text of its own. */
private class TextBit(val layout: TextLayoutResult, val at: Offset, val box: Rect)

private class TextBits(val bits: List<TextBit>)

/** Of the last texts painted so, by their layout (the very same object). */
private val bitsOf = ArrayList<Pair<TextLayoutResult, HashMap<ClipBy, TextBits>>>()

private fun bitsFor(l: TextLayoutResult): HashMap<ClipBy, TextBits> {
    for (i in bitsOf.indices.reversed()) if (bitsOf[i].first === l) return bitsOf[i].second
    if (bitsOf.size >= 48) bitsOf.subList(0, 24).clear()
    return HashMap<ClipBy, TextBits>().also { bitsOf += l to it }
}

/** Where each letter as a person sees it begins: marks, skin tones and joined emoji stay with what they belong to. */
internal fun lettersOf(s: String): List<IntRange> {
    val out = ArrayList<IntRange>()
    var i = 0
    fun code(k: Int): Int = if (s[k].isHighSurrogate() && k + 1 < s.length) 0x10000 + ((s[k].code - 0xD800) shl 10) + (s[k + 1].code - 0xDC00) else s[k].code
    fun size(c: Int) = if (c >= 0x10000) 2 else 1
    while (i < s.length) {
        val a = i
        var c = code(i); i += size(c)
        var flags = c in 0x1F1E6..0x1F1FF
        while (i < s.length) {
            val n = code(i)
            val goes = n in 0x300..0x36F || n in 0x483..0x489 || n in 0x591..0x5BD || n in 0x610..0x61A || n in 0x64B..0x65F || n in 0x900..0x903 || n in 0x93A..0x94F || n in 0x1AB0..0x1AFF || n in 0x1DC0..0x1DFF || n in 0x20D0..0x20FF ||
                n == 0x200D || n in 0xFE00..0xFE0F || n in 0x1F3FB..0x1F3FF || n in 0xE0020..0xE007F || c == 0x200D
            if (!goes && !(flags && n in 0x1F1E6..0x1F1FF)) break
            if (flags && n in 0x1F1E6..0x1F1FF) flags = false
            c = n; i += size(n)
        }
        out += a until i
    }
    return out
}

/** Scripts whose letters join or change beside one another: taken apart they would be other letters. */
private fun joins(c: Char) = c.code in 0x0600..0x08FF || c.code in 0x0900..0x0DFF || c.code in 0x1000..0x109F || c.code in 0x1780..0x17FF || c.code in 0xFB50..0xFEFF && c.code !in 0xFE00..0xFE0F

private fun partsOf(s: String, by: ClipBy, layout: TextLayoutResult): List<IntRange> {
    val out = ArrayList<IntRange>()
    when (by) {
        ClipBy.LINE -> for (l in 0 until layout.lineCount) { val a = layout.getLineStart(l); val b = layout.getLineEnd(l, true); if (b > a && s.substring(a, min(b, s.length)).isNotBlank()) out += a until b }
        ClipBy.WORD -> { var i = 0; while (i < s.length) { while (i < s.length && (s[i].isWhitespace() || s[i] == '\u200B')) i++; val a = i; while (i < s.length && !s[i].isWhitespace() && s[i] != '\u200B') i++; if (i > a) out += byLines(a until i, layout) } }
        else -> if (s.any(::joins)) return partsOf(s, ClipBy.WORD, layout) else for (r in lettersOf(s)) if (s[r.first] != '\u200B' && !s.substring(r.first, r.last + 1).isBlank()) out += r
    }
    return out
}

/** A word broken over two lines is two. */
private fun byLines(r: IntRange, layout: TextLayoutResult): List<IntRange> {
    val a = layout.getLineForOffset(r.first); val b = layout.getLineForOffset(r.last)
    if (a == b) return listOf(r)
    return (a..b).mapNotNull { l -> max(r.first, layout.getLineStart(l))..min(r.last, layout.getLineEnd(l, true) - 1) }.filter { !it.isEmpty() }
}

private fun TextMeasurer.bits(node: Node, layout: TextLayoutResult, by: ClipBy): TextBits {
    return bitsFor(layout).getOrPut(by) {
        val whole = layout.layoutInput.text
        val s = whole.text
        // (what was cut off with an ellipsis isn't there)
        val end = if (layout.lineCount > 0) layout.getLineEnd(layout.lineCount - 1, true) else 0
        TextBits(partsOf(s, by, layout).filter { it.last < end || by == ClipBy.LINE }.mapNotNull { r ->
            val last = min(r.last, s.length - 1); if (last < r.first) return@mapNotNull null
            var box = layout.getBoundingBox(r.first)
            for (k in r.first..last) { val q = layout.getBoundingBox(k); if (q.width > 0f) box = if (box.width <= 0f) q else Rect(min(box.left, q.left), min(box.top, q.top), max(box.right, q.right), max(box.bottom, q.bottom)) }
            val one = measure(whole.subSequence(r.first, last + 1), layout.layoutInput.style.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Left), TextOverflow.Visible, softWrap = false, maxLines = 1, constraints = Constraints(), density = UnitDensity)
            val line = layout.getLineForOffset(r.first)
            TextBit(one, Offset(box.left, layout.getLineBaseline(line) - one.firstBaseline), box)
        })
    }
}

/** Every letter, word or line where it is at this moment; false when the text is to be painted as a whole. */
internal fun DrawScope.drawTextParts(node: Node, parts: List<TextPart>, layout: TextLayoutResult, tl: Offset, fx: List<Effect>, env: RenderEnv, alpha: Float, paint: DrawScope.(TextLayoutResult, Offset, Node, Float) -> Unit): Boolean {
    // (the smallest parts asked for: what goes by words moves all the letters of a word alike)
    val order = listOf(ClipBy.LETTER, ClipBy.WORD, ClipBy.LINE)
    val by = parts.minOf { order.indexOf(it.clip.by).coerceAtLeast(0) }.let { order[it] }
    val bits = env.measurer.bits(node, layout, by).bits
    if (bits.isEmpty()) return false
    val frame = Rect(node.x, node.y, node.x + node.w, node.y + node.h)
    val groups = parts.map { p ->
        if (p.clip.by == by) null else env.measurer.bits(node, layout, p.clip.by).bits
    }
    for (i in bits.indices) {
        val b = bits[i]
        var gone = false
        var x = 0f; var y = 0f; var turn = 0f; var sx = 1f; var sy = 1f; var a = 1f; var blur = 0f
        var l = 0f; var t = 0f; var r = 1f; var bt = 1f
        for ((k, p) in parts.withIndex()) {
            val g = groups[k]
            val n: Int; val at: Int
            if (g == null) { n = bits.size; at = i } else { n = g.size; at = g.indexOfFirst { it.box.inflate(0.5f).contains(b.box.center) }.coerceAtLeast(0) }
            val q = p.clip.partAt(p.p, at, n)
            if (q < 0f) continue
            val f = Fx()
            p.clip.put(q, f, Stage(b.box.translate(tl), frame, part = true))
            if (f.still) continue
            x += f.dx; y += f.dy; turn += f.turn; sx *= f.sx; sy *= f.sy; a *= f.alpha; blur += f.blur
            // (turned in depth, a letter is seen narrower)
            if (f.tiltY != 0f) sx *= kotlin.math.cos(f.tiltY * kotlin.math.PI.toFloat() / 180f)
            if (f.tiltX != 0f) sy *= kotlin.math.cos(f.tiltX * kotlin.math.PI.toFloat() / 180f)
            if (f.px >= 0f) { x += (f.px - 0.5f) * b.box.width * (1f - f.sx); y += (f.py - 0.5f) * b.box.height * (1f - f.sy) }
            l = max(l, f.l); t = max(t, f.t); r = min(r, f.r); bt = min(bt, f.b)
        }
        if (a <= 0.004f || abs(sx) < 0.002f || abs(sy) < 0.002f || r <= l || bt <= t) gone = true
        if (gone) continue
        val c = b.box.center + tl
        val one: DrawScope.() -> Unit = { paint(b.layout, tl + b.at, node.copy(x = -b.at.x, y = -b.at.y), alpha * a) }
        val box = Rect(b.box.left + tl.x, b.box.top + tl.y, b.box.right + tl.x, b.box.bottom + tl.y)
        withTransform({
            if (x != 0f || y != 0f) translate(x, y)
            if (turn != 0f) rotate(turn, c)
            if (sx != 1f || sy != 1f) scale(sx, sy, c)
            if (l > 0f || t > 0f || r < 1f || bt < 1f) {
                val m = box.height * 0.3f
                clipRect(if (l > 0f) box.left + box.width * l else box.left - m, if (t > 0f) box.top + box.height * t else box.top - m, if (r < 1f) box.left + box.width * r else box.right + m, if (bt < 1f) box.top + box.height * bt else box.bottom + m)
            }
        }) { if (blur <= 0.3f || !drawBlurredLayer(box.inflate(box.height * 0.3f), blur, env.pixelScale, content = one)) one() }
    }
    return true
}
