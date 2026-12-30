// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import app.maket.model.putNew
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.FillType
import app.maket.model.FontKind
import app.maket.model.GradientStop
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Pt
import app.maket.model.StrokeStyle
import app.maket.model.TextAlignment
import app.maket.model.bounds
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * SVG import, aiming at what Figma, Illustrator, Inkscape and icon sets actually write:
 * groups, every shape and path command (arcs included), transforms, inherited and CSS styles,
 * linear and radial gradients, Figma's drop/inner shadows and blurs, clip-path frames, `<use>`,
 * embedded images (also Figma's pattern fills) and text.
 *
 * Shapes stay editable where they can: rectangles and ellipses become real rectangles and ellipses,
 * lines and polygons become point paths, everything else becomes a vector.
 */
class SvgImportResult(val nodes: List<Node>, val images: Map<String, String>, val width: Float, val height: Float)

fun importSvg(svg: String, name: String, newId: () -> String = { app.maket.model.newId() }): SvgImportResult? {
    val root = runCatching { XmlParser(svg).parse() }.getOrNull() ?: return null
    val svgEl = if (root.tag == "svg") root else root.find { it.tag == "svg" } ?: return null
    return SvgBuilder(svgEl, name, newId).build()
}

/** True when [text] looks like SVG markup (e.g. Figma's "Copy as SVG"). */
fun looksLikeSvg(text: String): Boolean {
    val t = text.trimStart()
    return (t.startsWith("<svg") || t.startsWith("<?xml") || t.startsWith("<!--")) && "<svg" in t.take(4000)
}

/**
 * The SVG drawings in a text, whatever is around them: a file as it is, a page's code, a React component, an answer of an AI,
 * an Android vector or a "data:" address. Empty when there are none.
 */
internal fun svgsIn(text: String): List<String> {
    val t = text.trim()
    if (t.isEmpty()) return emptyList()
    if (looksLikeSvg(t) && t.endsWith("</svg>") && !t.contains("={") && Regex("<svg[\\s>]").findAll(t).count() == 1) return listOf(t)
    if ("<svg" !in t) {
        Regex("<vector[\\s>][\\s\\S]*?</vector>").findAll(t).mapNotNull { vectorDrawableToSvg(it.value) }.toList().ifEmpty { null }?.let { return it }
        val data = Regex("data:image/svg\\+xml([^,]*),([^\"')\\s>]+)").findAll(t).mapNotNull { m ->
            runCatching {
                if ("base64" in m.groupValues[1]) kotlin.io.encoding.Base64.Default.decode(m.groupValues[2].trimEnd('=').let { it + "=".repeat((4 - it.length % 4) % 4) }).decodeToString() else percentDecoded(m.groupValues[2])
            }.getOrNull()?.takeIf { "<svg" in it }
        }.toList()
        return data
    }
    // Each outermost <svg>…</svg>
    val out = ArrayList<String>(); var depth = 0; var from = 0
    for (m in Regex("<svg(?=[\\s>])|</svg\\s*>").findAll(t)) {
        if (m.value.startsWith("</")) { if (depth > 0 && --depth == 0) out += plainSvg(t.substring(from, m.range.last + 1)) }
        else if (depth++ == 0) from = m.range.first
    }
    return out
}

/** SVG written as JSX (strokeWidth={2}, className, {...props}) as plain SVG; plain SVG stays as it is. */
private fun plainSvg(svg: String): String {
    if ("={" !in svg && "className" !in svg && "{..." !in svg && "strokeWidth" !in svg && "fillRule" !in svg) return svg
    var s = svg.replace(Regex("\\{/\\*[\\s\\S]*?\\*/\\}"), "").replace(Regex("\\{\\s*\\.\\.\\.[^}]*\\}"), "")
    s = s.replace(Regex("([\\w:-]+)=\\{\\s*([\"'`]?)([^{}]*?)\\2\\s*\\}")) { m ->
        val (name, quote, value) = m.destructured
        when {
            quote.isNotEmpty() || value.trim().toFloatOrNull() != null -> "$name=\"${value.trim()}\""
            // (a value only the program knows: the colour is the text's, a size is the drawing's own)
            name in setOf("stroke", "fill", "color") -> "$name=\"currentColor\""
            else -> ""
        }
    }
    return s.replace(Regex("\\bclassName=")) { "class=" }.replace(Regex("\\bxlinkHref=")) { "xlink:href=" }
        .replace(Regex("\\b(stroke|fill|clip|stop|font|text|flood|letter|word|dominant|alignment|vector)(Width|Linecap|Linejoin|Miterlimit|Dasharray|Dashoffset|Opacity|Rule|Path|Color|Family|Size|Weight|Style|Anchor|Decoration|Spacing|Baseline|Effect)=")) { m ->
            m.groupValues[1] + "-" + m.groupValues[2].lowercase() + "="
        }
}

private fun percentDecoded(s: String): String {
    val out = ArrayList<Byte>(s.length); var i = 0
    while (i < s.length) {
        val hex = if (s[i] == '%' && i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null
        if (hex != null) { out += hex.toByte(); i += 3 } else { s[i].toString().encodeToByteArray().forEach { out += it }; i++ }
    }
    return out.toByteArray().decodeToString()
}

// ======================================================================= a small XML parser

internal class XmlEl(val tag: String, val attrs: Map<String, String>, val children: MutableList<XmlEl> = mutableListOf()) {
    var text: StringBuilder = StringBuilder()
    /** Where in the text of the element around it this one stands. */
    var at = 0
    fun find(p: (XmlEl) -> Boolean): XmlEl? {
        if (p(this)) return this
        for (c in children) c.find(p)?.let { return it }
        return null
    }
    fun walk(f: (XmlEl) -> Unit) { f(this); children.forEach { it.walk(f) } }
}

internal class XmlParser(private val s: String) {
    private var i = 0
    /** Words of the file's own (`<!ENTITY name "value">`, as Illustrator writes them). */
    private val words = HashMap<String, String>()

    fun parse(): XmlEl {
        val top = XmlEl("#root", emptyMap())
        val stack = ArrayDeque<XmlEl>().apply { addLast(top) }
        while (i < s.length) {
            if (s[i] != '<') {
                val end = s.indexOf('<', i).let { if (it < 0) s.length else it }
                stack.last().text.append(decode(s.substring(i, end)))
                i = end
                continue
            }
            when {
                s.startsWith("<!--", i) -> i = s.indexOf("-->", i).let { if (it < 0) s.length else it + 3 }
                s.startsWith("<![CDATA[", i) -> {
                    val end = s.indexOf("]]>", i).let { if (it < 0) s.length else it }
                    stack.last().text.append(s.substring(i + 9, end))
                    i = end + 3
                }
                s.startsWith("<?", i) -> i = s.indexOf("?>", i).let { if (it < 0) s.length else it + 2 }
                s.startsWith("<!", i) -> {
                    val end = skipDeclaration()
                    Regex("<!ENTITY\\s+([\\w.-]+)\\s+(?:\"([^\"]*)\"|'([^']*)')").findAll(s.substring(i, end)).forEach { m -> if (words.size < 500) words[m.groupValues[1]] = m.groupValues[2] + m.groupValues[3] }
                    i = end
                }
                s.startsWith("</", i) -> {
                    val end = s.indexOf('>', i).let { if (it < 0) s.length else it }
                    val tag = s.substring(i + 2, end).trim().substringAfter(':')
                    // Pop up to the matching tag (tolerates sloppy markup)
                    if (stack.any { it.tag == tag }) while (stack.size > 1) { if (stack.removeLast().tag == tag) break }
                    i = end + 1
                }
                else -> {
                    i++
                    val tag = readName().substringAfter(':')
                    val attrs = LinkedHashMap<String, String>()
                    while (i < s.length) {
                        skipWs()
                        if (i >= s.length) break
                        if (s[i] == '/' || s[i] == '>') break
                        val an = readName()
                        if (an.isEmpty()) { i++; continue }
                        skipWs()
                        var v = ""
                        if (i < s.length && s[i] == '=') {
                            i++
                            skipWs()
                            val q = s[i]
                            if (q == '"' || q == '\'') {
                                val end = s.indexOf(q, i + 1).let { if (it < 0) s.length else it }
                                v = s.substring(i + 1, end)
                                i = end + 1
                            } else {
                                val st = i
                                while (i < s.length && !s[i].isWhitespace() && s[i] != '>' && s[i] != '/') i++
                                v = s.substring(st, i)
                            }
                        }
                        // xlink:href and href mean the same thing
                        attrs[if (an == "xlink:href") "href" else an] = decode(v)
                    }
                    val el = XmlEl(tag, attrs)
                    el.at = stack.last().text.length
                    stack.last().children += el
                    if (i < s.length && s[i] == '/') {
                        i = s.indexOf('>', i).let { if (it < 0) s.length else it + 1 }
                    } else {
                        i++
                        stack.addLast(el)
                    }
                }
            }
        }
        return top.children.firstOrNull { it.tag == "svg" } ?: top.children.firstOrNull() ?: top
    }

    private fun skipDeclaration(): Int {
        var depth = 0
        var j = i
        while (j < s.length) {
            when (s[j]) {
                '[' -> depth++
                ']' -> depth--
                '>' -> if (depth <= 0) return j + 1
            }
            j++
        }
        return s.length
    }

    private fun readName(): String {
        val st = i
        while (i < s.length && (s[i].isLetterOrDigit() || s[i] == ':' || s[i] == '-' || s[i] == '_' || s[i] == '.')) i++
        return s.substring(st, i)
    }

    private fun skipWs() { while (i < s.length && s[i].isWhitespace()) i++ }

    private fun decode(t: String): String {
        if ('&' !in t) return t
        return Regex("&(#x[0-9a-fA-F]+|#\\d+|[A-Za-z][\\w.-]*);").replace(t) { m ->
            val v = m.groupValues[1]
            when {
                v.startsWith("#x") -> v.drop(2).toIntOrNull(16)?.let { codePointString(it) } ?: ""
                v.startsWith("#") -> v.drop(1).toIntOrNull()?.let { codePointString(it) } ?: ""
                v == "amp" -> "&"; v == "lt" -> "<"; v == "gt" -> ">"; v == "quot" -> "\""; v == "apos" -> "'"
                v == "nbsp" -> " "
                else -> words[v] ?: m.value
            }
        }
    }

    private fun codePointString(cp: Int): String =
        if (cp < 0x10000) cp.toChar().toString()
        else { val v = cp - 0x10000; charArrayOf((0xD800 + (v shr 10)).toChar(), (0xDC00 + (v and 0x3FF)).toChar()).concatToString() }
}

// ======================================================================= geometry

/** 2D affine transform: x' = a·x + c·y + e, y' = b·x + d·y + f (SVG order). */
internal data class Aff(val a: Float = 1f, val b: Float = 0f, val c: Float = 0f, val d: Float = 1f, val e: Float = 0f, val f: Float = 0f) {
    operator fun times(o: Aff) = Aff(
        a * o.a + c * o.b, b * o.a + d * o.b,
        a * o.c + c * o.d, b * o.c + d * o.d,
        a * o.e + c * o.f + e, b * o.e + d * o.f + f,
    )
    fun map(x: Float, y: Float) = Offset(a * x + c * y + e, b * x + d * y + f)
    fun map(p: Offset) = map(p.x, p.y)
    val scale: Float get() = sqrt(abs(a * d - b * c)).takeIf { it > 0f } ?: 1f
    val isAxisAligned: Boolean get() = abs(b) < 1e-5f && abs(c) < 1e-5f && a > 0f && d > 0f
    /** Rotation + uniform scale (no skew, no mirror): returns the angle in degrees. */
    val similarityAngle: Float? get() =
        if (abs(a - d) < 1e-3f * max(1f, abs(a)) && abs(b + c) < 1e-3f * max(1f, abs(b)) && (a != 0f || b != 0f)) Math.toDegreesF(atan2(b, a)) else null

    fun toMatrix() = Matrix().apply {
        values[Matrix.ScaleX] = a; values[Matrix.SkewY] = b
        values[Matrix.SkewX] = c; values[Matrix.ScaleY] = d
        values[Matrix.TranslateX] = e; values[Matrix.TranslateY] = f
    }

    companion object {
        fun translate(x: Float, y: Float) = Aff(e = x, f = y)
        fun scale(x: Float, y: Float) = Aff(a = x, d = y)
        fun rotate(deg: Float, cx: Float = 0f, cy: Float = 0f): Aff {
            val r = deg * kotlin.math.PI.toFloat() / 180f
            val m = Aff(cos(r), sin(r), -sin(r), cos(r))
            return if (cx == 0f && cy == 0f) m else translate(cx, cy) * m * translate(-cx, -cy)
        }
    }
}

private object Math {
    fun toDegreesF(r: Float) = r * 180f / kotlin.math.PI.toFloat()
}

internal fun parseTransform(t: String?): Aff {
    if (t.isNullOrBlank()) return Aff()
    var m = Aff()
    Regex("(matrix|translate|scale|rotate|skewX|skewY)\\s*\\(([^)]*)\\)").findAll(t).forEach { mt ->
        val v = numbers(mt.groupValues[2])
        val op = when (mt.groupValues[1]) {
            "matrix" -> if (v.size >= 6) Aff(v[0], v[1], v[2], v[3], v[4], v[5]) else Aff()
            "translate" -> Aff.translate(v.getOrElse(0) { 0f }, v.getOrElse(1) { 0f })
            "scale" -> Aff.scale(v.getOrElse(0) { 1f }, v.getOrElse(1) { v.getOrElse(0) { 1f } })
            "rotate" -> Aff.rotate(v.getOrElse(0) { 0f }, v.getOrElse(1) { 0f }, v.getOrElse(2) { 0f })
            "skewX" -> Aff(c = kotlin.math.tan(v.getOrElse(0) { 0f } * kotlin.math.PI.toFloat() / 180f))
            "skewY" -> Aff(b = kotlin.math.tan(v.getOrElse(0) { 0f } * kotlin.math.PI.toFloat() / 180f))
            else -> Aff()
        }
        m = m * op
    }
    return m
}

private fun numbers(s: String): List<Float> =
    Regex("[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?").findAll(s).mapNotNull { it.value.toFloatOrNull() }.toList()

/** A length: plain number, px, pt, mm, cm, in, em or % (of [percentOf]). */
private fun length(v: String?, percentOf: Float = 0f, fontSize: Float = 16f): Float? {
    if (v == null) return null
    val t = v.trim()
    val n = numbers(t).firstOrNull() ?: return null
    return when {
        t.endsWith("%") -> n / 100f * percentOf
        t.endsWith("pt") -> n * 4f / 3f
        t.endsWith("mm") -> n * 96f / 25.4f
        t.endsWith("cm") -> n * 96f / 2.54f
        t.endsWith("in") -> n * 96f
        t.endsWith("em") -> n * fontSize
        else -> n
    }
}

/** Fraction for gradient coordinates: "50%" → 0.5, "0.5" → 0.5. */
private fun fraction(v: String?, def: Float): Float {
    if (v == null) return def
    val n = numbers(v).firstOrNull() ?: return def
    return if (v.trim().endsWith("%")) n / 100f else n
}

// ======================================================================= colours

private val NAMED = mapOf(
    "black" to 0x000000, "white" to 0xFFFFFF, "red" to 0xFF0000, "green" to 0x008000, "blue" to 0x0000FF,
    "yellow" to 0xFFFF00, "cyan" to 0x00FFFF, "aqua" to 0x00FFFF, "magenta" to 0xFF00FF, "fuchsia" to 0xFF00FF,
    "gray" to 0x808080, "grey" to 0x808080, "silver" to 0xC0C0C0, "maroon" to 0x800000, "olive" to 0x808000,
    "lime" to 0x00FF00, "teal" to 0x008080, "navy" to 0x000080, "purple" to 0x800080, "orange" to 0xFFA500,
    "pink" to 0xFFC0CB, "brown" to 0xA52A2A, "gold" to 0xFFD700, "indigo" to 0x4B0082, "violet" to 0xEE82EE,
    "coral" to 0xFF7F50, "salmon" to 0xFA8072, "tomato" to 0xFF6347, "crimson" to 0xDC143C, "khaki" to 0xF0E68C,
    "beige" to 0xF5F5DC, "ivory" to 0xFFFFF0, "lavender" to 0xE6E6FA, "plum" to 0xDDA0DD, "orchid" to 0xDA70D6,
    "tan" to 0xD2B48C, "chocolate" to 0xD2691E, "skyblue" to 0x87CEEB, "steelblue" to 0x4682B4, "royalblue" to 0x4169E1,
    "darkgray" to 0xA9A9A9, "darkgrey" to 0xA9A9A9, "lightgray" to 0xD3D3D3, "lightgrey" to 0xD3D3D3, "dimgray" to 0x696969,
    "whitesmoke" to 0xF5F5F5, "gainsboro" to 0xDCDCDC, "darkblue" to 0x00008B, "darkred" to 0x8B0000, "darkgreen" to 0x006400,
    "turquoise" to 0x40E0D0, "slategray" to 0x708090, "midnightblue" to 0x191970, "hotpink" to 0xFF69B4, "deeppink" to 0xFF1493,
    "limegreen" to 0x32CD32, "seagreen" to 0x2E8B57, "forestgreen" to 0x228B22, "firebrick" to 0xB22222, "orangered" to 0xFF4500,
    "dodgerblue" to 0x1E90FF, "deepskyblue" to 0x00BFFF, "mediumpurple" to 0x9370DB, "rebeccapurple" to 0x663399,
)

/** ARGB, or null for none / unknown. */
internal fun parseColor(v: String?, current: Long = 0xFF000000): Long? {
    val t = v?.trim()?.lowercase() ?: return null
    if (t.isEmpty() || t == "none" || t == "transparent") return null
    if (t == "currentcolor") return current
    if (t.startsWith("#")) {
        val h = t.drop(1)
        return when (h.length) {
            3, 4 -> {
                val r = h[0].digitToIntOrNull(16) ?: return null
                val g = h[1].digitToIntOrNull(16) ?: return null
                val b = h[2].digitToIntOrNull(16) ?: return null
                val a = if (h.length == 4) (h[3].digitToIntOrNull(16) ?: 15) else 15
                ((a * 17L) shl 24) or ((r * 17L) shl 16) or ((g * 17L) shl 8) or (b * 17L)
            }
            6 -> h.toLongOrNull(16)?.let { it or 0xFF000000 }
            8 -> h.toLongOrNull(16)?.let { ((it and 0xFF) shl 24) or (it ushr 8) }
            else -> null
        }
    }
    if (t.startsWith("rgb")) {
        val parts = t.substringAfter('(').substringBefore(')').split(Regex("[,\\s/]+")).filter { it.isNotBlank() }
        fun ch(p: String) = if (p.endsWith("%")) (p.dropLast(1).toFloatOrNull() ?: 0f) * 2.55f else p.toFloatOrNull() ?: 0f
        if (parts.size < 3) return null
        val a = parts.getOrNull(3)?.let { if (it.endsWith("%")) (it.dropLast(1).toFloatOrNull() ?: 100f) / 100f else it.toFloatOrNull() ?: 1f } ?: 1f
        return argb(a, ch(parts[0]) / 255f, ch(parts[1]) / 255f, ch(parts[2]) / 255f)
    }
    if (t.startsWith("hsl")) {
        val parts = t.substringAfter('(').substringBefore(')').split(Regex("[,\\s/]+")).filter { it.isNotBlank() }
        if (parts.size < 3) return null
        val h = (parts[0].trimEnd('d', 'e', 'g').toFloatOrNull() ?: 0f) / 360f
        val s = (parts[1].trimEnd('%').toFloatOrNull() ?: 0f) / 100f
        val l = (parts[2].trimEnd('%').toFloatOrNull() ?: 0f) / 100f
        val a = parts.getOrNull(3)?.let { if (it.endsWith("%")) (it.dropLast(1).toFloatOrNull() ?: 100f) / 100f else it.toFloatOrNull() ?: 1f } ?: 1f
        val q = if (l < 0.5f) l * (1 + s) else l + s - l * s
        val p = 2 * l - q
        fun hue(t0: Float): Float {
            var tt = t0
            if (tt < 0) tt += 1f
            if (tt > 1) tt -= 1f
            return when { tt < 1f / 6 -> p + (q - p) * 6 * tt; tt < 0.5f -> q; tt < 2f / 3 -> p + (q - p) * (2f / 3 - tt) * 6; else -> p }
        }
        return argb(a, hue(h + 1f / 3), hue(h), hue(h - 1f / 3))
    }
    return NAMED[t]?.let { it.toLong() or 0xFF000000 }
}

private fun argb(a: Float, r: Float, g: Float, b: Float): Long {
    fun c(v: Float) = (v.coerceIn(0f, 1f) * 255f + 0.5f).toLong()
    return (c(a) shl 24) or (c(r) shl 16) or (c(g) shl 8) or c(b)
}

private fun Long.withAlpha(k: Float): Long {
    if (k >= 0.999f) return this
    val a = ((this ushr 24) and 0xFF) * k.coerceIn(0f, 1f)
    return ((a + 0.5f).toLong() shl 24) or (this and 0xFFFFFF)
}

// ======================================================================= the builder

private val INHERITED = setOf(
    "fill", "fill-opacity", "fill-rule", "stroke", "stroke-width", "stroke-opacity", "stroke-linecap", "stroke-linejoin",
    "stroke-dasharray", "font-family", "font-size", "font-weight", "font-style", "text-anchor", "visibility", "color",
    "letter-spacing", "text-decoration", "marker-start", "marker-end",
)
private val PRESENTATION = INHERITED + setOf("opacity", "display", "filter", "clip-path", "mask", "mask-type", "marker", "stop-color", "stop-opacity", "mix-blend-mode")

private class Style(val props: Map<String, String>) {
    operator fun get(k: String) = props[k]
}

private class SvgBuilder(val svg: XmlEl, val docName: String, val newId: () -> String) {
    val out = mutableListOf<Node>()
    val images = LinkedHashMap<String, String>()
    val byId = HashMap<String, XmlEl>()
    val css = mutableListOf<Pair<String, Map<String, String>>>()
    var vw = 0f
    var vh = 0f

    fun build(): SvgImportResult? {
        svg.walk { el -> el.attrs["id"]?.let { byId.putNew(it, el) } }
        svg.walk { el -> if (el.tag == "style") parseCss(el.text.toString()) }
        val vb = svg.attrs["viewBox"]?.let { numbers(it) }?.takeIf { it.size == 4 && it[2] > 0f && it[3] > 0f }
        val w = length(svg.attrs["width"]?.takeIf { !it.trim().endsWith("%") }) ?: vb?.get(2) ?: 300f
        val h = length(svg.attrs["height"]?.takeIf { !it.trim().endsWith("%") }) ?: vb?.get(3) ?: 150f
        vw = vb?.get(2) ?: w
        vh = vb?.get(3) ?: h
        // viewBox → the frame's size (preserveAspectRatio xMidYMid meet)
        val m = if (vb != null) fit(vb, w, h, svg.attrs["preserveAspectRatio"]) else Aff()
        css.sortBy { (sel, _) -> weightOf(sel) }
        val rootId = newId()
        out += Node(
            id = rootId, type = NodeType.FRAME, name = docName.ifBlank { "SVG" }, x = 0f, y = 0f, w = w, h = h,
            fills = emptyList(), clip = true,
        )
        val rootStyle = computeStyle(svg, Style(emptyMap()))
        svg.children.forEach { visit(it, m, rootStyle, rootId) }
        if (out.size == 1) return null
        return SvgImportResult(out.toList(), images, w, h)
    }

    /** A viewBox in its place of [w] × [h], as preserveAspectRatio says. */
    fun fit(vb: List<Float>, w: Float, h: Float, how: String?): Aff {
        val t = how?.trim().orEmpty()
        val to = Aff.translate(-vb[0], -vb[1])
        if (t.startsWith("none")) return Aff.scale(w / vb[2], h / vb[3]) * to
        val k = if (t.endsWith("slice")) max(w / vb[2], h / vb[3]) else min(w / vb[2], h / vb[3])
        val fx = if ("xMin" in t) 0f else if ("xMax" in t) 1f else 0.5f; val fy = if ("YMin" in t) 0f else if ("YMax" in t) 1f else 0.5f
        return Aff.translate((w - vb[2] * k) * fx, (h - vb[3] * k) * fy) * Aff.scale(k, k) * to
    }

    // ---- styles

    /** The elements around the one being read, for selectors like `g rect`. */
    val around = ArrayDeque<XmlEl>()

    /** Ids weigh more than classes, classes more than names: the later rule wins only among equals. */
    fun weightOf(sel: String): Int = sel.count { it == '#' } * 10_000 + sel.count { it == '.' } * 100 + sel.split(Regex("[\\s>]+")).count { it.firstOrNull()?.isLetter() == true }

    fun parseCss(text: String) {
        val clean = text.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
        Regex("([^{}]+)\\{([^}]*)\\}").findAll(clean).forEach { m ->
            val decls = parseDecls(m.groupValues[2])
            m.groupValues[1].split(',').map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("@") }.forEach { sel -> css += sel to decls }
        }
    }

    fun parseDecls(s: String): Map<String, String> = s.split(';').mapNotNull { d ->
        val k = d.substringBefore(':', "").trim().lowercase()
        val v = d.substringAfter(':', "").replace("!important", "").trim()
        if (k.isEmpty() || v.isEmpty()) null else k to v
    }.toMap()

    fun matches(sel: String, el: XmlEl): Boolean {
        val parts = sel.replace(">", " > ").trim().split(Regex("\\s+"))
        if (!isOne(parts.last(), el)) return false
        var i = parts.size - 2; var up = around.size - 1
        while (i >= 0) {
            val direct = parts[i] == ">"; if (direct) i--
            if (i < 0) return false
            if (!direct) while (up >= 0 && !isOne(parts[i], around[up])) up--
            if (up < 0 || !isOne(parts[i], around[up])) return false
            up--; i--
        }
        return true
    }

    private fun isOne(one: String, el: XmlEl): Boolean {
        val m = Regex("^([a-zA-Z*][\\w-]*)?((?:[.#][\\w-]+)*)$").find(one) ?: return false
        val tag = m.groupValues[1]
        if (tag.isNotEmpty() && tag != "*" && tag != el.tag) return false
        val classes = el.attrs["class"]?.split(Regex("\\s+")).orEmpty()
        Regex("([.#])([\\w-]+)").findAll(m.groupValues[2]).forEach { p ->
            if (p.groupValues[1] == "." && p.groupValues[2] !in classes) return false
            if (p.groupValues[1] == "#" && el.attrs["id"] != p.groupValues[2]) return false
        }
        return tag.isNotEmpty() || m.groupValues[2].isNotEmpty()
    }

    fun computeStyle(el: XmlEl, parent: Style): Style {
        val p = HashMap<String, String>()
        parent.props.forEach { (k, v) -> if (k in INHERITED) p[k] = v }
        el.attrs.forEach { (k, v) -> if (k in PRESENTATION) p[k] = v }
        css.forEach { (sel, d) -> if (matches(sel, el)) p.putAll(d) }
        el.attrs["style"]?.let { p.putAll(parseDecls(it)) }
        p.remove("marker")?.let { v -> p["marker-start"] = v; p["marker-end"] = v }
        // "inherit" means the parent's value
        p.entries.toList().forEach { (k, v) -> if (v == "inherit") parent[k]?.let { p[k] = it } ?: p.remove(k) }
        return Style(p)
    }

    // ---- traversal

    fun visit(el: XmlEl, parentM: Aff, parentStyle: Style, parentId: String) {
        if (el.tag in setOf("defs", "style", "title", "desc", "metadata", "clipPath", "mask", "linearGradient", "radialGradient",
                "pattern", "filter", "symbol", "marker", "script", "foreignObject")) return
        if (around.size > 200) return
        val st = computeStyle(el, parentStyle)
        if (st["display"] == "none") return
        val m = parentM * parseTransform(el.attrs["transform"])
        around.addLast(el)
        try { cut(el, m, st, parentId) } finally { around.removeLast() }
    }

    private fun draw(el: XmlEl, m: Aff, st: Style, parentId: String) {
        when (el.tag) {
            "g", "a" -> group(el, m, st, parentId)
            // (the first one that can be shown)
            "switch" -> el.children.firstOrNull { it.tag != "foreignObject" && it.attrs["systemLanguage"] == null }?.let { visit(it, m, st, parentId) }
            "svg" -> nestedSvg(el, m, st, parentId)
            "use" -> use(el, m, st, parentId)
            "rect" -> rect(el, m, st, parentId)
            "circle", "ellipse" -> ellipse(el, m, st, parentId)
            "line", "polyline", "polygon" -> { poly(el, m, st, parentId); markers(el, m, st, parentId) }
            "path" -> { path(el, m, st, parentId); markers(el, m, st, parentId) }
            "text" -> text(el, m, st, parentId)
            "image" -> image(el, m, st, parentId, null)
        }
    }

    // ---- masks: a mask layer under what it lets through, in a group of their own

    private fun target(v: String?, tag: String): XmlEl? = v?.trim()?.takeIf { it.startsWith("url(") }?.substringAfter("#")?.substringBefore(")")?.trim('"', '\'')?.let { byId[it] }?.takeIf { it.tag == tag }

    /** Draws [el] cut by its clip path and its mask; without them it is drawn as it is. */
    private fun cut(el: XmlEl, m: Aff, st: Style, parentId: String) {
        val clip = target(st["clip-path"], "clipPath")?.takeIf { el.tag !in setOf("g", "a", "svg", "use") || clipRectFor(st["clip-path"], m) == null }
        val mask = target(st["mask"], "mask")
        if (clip == null && mask == null) { draw(el, m, st, parentId); return }
        val id = newId(); val start = out.size
        out += Node(id = id, type = NodeType.GROUP, name = label(el, "Group"), parentId = parentId)
        draw(el, m, Style(st.props - (if (clip != null) "clip-path" else "") - "mask"), id)
        if (out.size == start + 1) { out.removeAt(start); return }
        val kids = unionOf(out.subList(start + 1, out.size).filter { it.parentId == id })
        val w = max(kids.width, 0.01f); val h = max(kids.height, 0.01f)
        val masks = ArrayList<List<Node>>()
        if (clip != null) clipNode(clip, m, kids, id)?.let { masks += listOf(it) }
        if (mask != null) maskNodes(mask, m, kids, id).takeIf { it.isNotEmpty() }?.let { masks += it }
        // (cut by both: the second one stands in the first one's group)
        if (masks.size == 2) {
            val inner = newId()
            for (i in start + 1 until out.size) if (out[i].parentId == id) out[i] = out[i].copy(parentId = inner)
            val second = masks[1].map { if (it.parentId == id) it.copy(parentId = inner) else it }
            out.addAll(start + 1, masks[0] + Node(id = inner, type = NodeType.GROUP, name = label(el, "Group"), parentId = id, x = kids.left, y = kids.top, w = w, h = h) + second)
        } else masks.firstOrNull()?.let { out.addAll(start + 1, it) }
        out[start] = out[start].copy(x = kids.left, y = kids.top, w = w, h = h)
    }

    private fun boxed(b: Rect) = Aff.translate(b.left, b.top) * Aff.scale(b.width, b.height)

    /** The outline of a shape of the file, where [m] puts it. */
    private fun outlineOf(el: XmlEl, m: Aff, deep: Int = 0): Path? {
        if (deep > 8) return null
        val mm = m * parseTransform(el.attrs["transform"])
        fun n(k: String, of: Float = 0f) = length(el.attrs[k], of) ?: 0f
        val p = when (el.tag) {
            "rect" -> Path().apply {
                val x = n("x", vw); val y = n("y", vh); val w = n("width", vw); val h = n("height", vh)
                val r = length(el.attrs["rx"], vw) ?: length(el.attrs["ry"], vh) ?: 0f; val r2 = length(el.attrs["ry"], vh) ?: r
                if (r > 0f || r2 > 0f) addRoundRect(RoundRect(x, y, x + w, y + h, CornerRadius(min(r, w / 2f), min(r2, h / 2f)))) else addRect(Rect(x, y, x + w, y + h))
            }
            "circle" -> Path().apply { val r = n("r", sqrt((vw * vw + vh * vh) / 2f)); addOval(Rect(n("cx", vw) - r, n("cy", vh) - r, n("cx", vw) + r, n("cy", vh) + r)) }
            "ellipse" -> Path().apply { addOval(Rect(n("cx", vw) - n("rx", vw), n("cy", vh) - n("ry", vh), n("cx", vw) + n("rx", vw), n("cy", vh) + n("ry", vh))) }
            "line" -> Path().apply { moveTo(n("x1", vw), n("y1", vh)); lineTo(n("x2", vw), n("y2", vh)) }
            "polygon", "polyline" -> numbers(el.attrs["points"].orEmpty()).chunked(2).filter { it.size == 2 }.takeIf { it.size > 1 }?.let { l -> Path().apply { l.forEachIndexed { i, q -> if (i == 0) moveTo(q[0], q[1]) else lineTo(q[0], q[1]) }; if (el.tag == "polygon") close() } }
            "path" -> el.attrs["d"]?.let { d -> runCatching { PathParser().parsePathString(d).toPath() }.getOrNull() }
            "use" -> return el.attrs["href"]?.removePrefix("#")?.let { byId[it] }?.let { outlineOf(it, mm * Aff.translate(n("x", vw), n("y", vh)), deep + 1) }
            else -> null
        } ?: return null
        if ((el.attrs["clip-rule"] ?: el.attrs["style"]?.let { parseDecls(it)["clip-rule"] }) == "evenodd") p.fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
        return p.apply { transform(mm.toMatrix()) }
    }

    private fun shape(p: Path, name: String, parentId: String, box: Rect = p.getBounds()): Node? {
        val segs = p.toSegs(Offset(box.left, box.top))
        if (segs.size < 2) return null
        return Node(
            id = newId(), type = NodeType.PATH, name = name, parentId = parentId, x = box.left, y = box.top, w = max(box.width, 0.01f), h = max(box.height, 0.01f), segs = segs, closed = true,
            evenOdd = p.fillType == androidx.compose.ui.graphics.PathFillType.EvenOdd, fills = listOf(Fill(0xFF000000)),
        )
    }

    private fun clipNode(cp: XmlEl, m: Aff, box: Rect, parentId: String): Node? {
        val mm = (if (cp.attrs["clipPathUnits"] == "objectBoundingBox") boxed(box) else m) * parseTransform(cp.attrs["transform"])
        val all = cp.children.mapNotNull { outlineOf(it, mm) }
        if (all.isEmpty()) return null
        val p = if (all.size == 1) all[0] else all.reduce { a, b -> Path().also { it.op(a, b, androidx.compose.ui.graphics.PathOperation.Union) } }
        return shape(p, app.maket.ui.tr("Mask", "Маска"), parentId)?.copy(isMask = true)
    }

    /** Light parts of an SVG mask let through, dark ones don't; our masks go by what is painted at all: light becomes opacity, black is cut out. */
    private fun maskNodes(el: XmlEl, m: Aff, box: Rect, parentId: String): List<Node> {
        if (around.any { it === el }) return emptyList()
        val group = newId(); val start = out.size
        val style = computeStyle(el, Style(emptyMap()))
        val mm = if (el.attrs["maskContentUnits"] == "objectBoundingBox") boxed(box) else m
        around.addLast(el)
        try { el.children.forEach { visit(it, mm, style, group) } } finally { around.removeLast() }
        var made = out.subList(start, out.size).toList()
        while (out.size > start) out.removeAt(out.size - 1)
        if (style["mask-type"] != "alpha") {
            fun Long.lit(): Long { val l = 0.2126f * ((this shr 16) and 0xFF) + 0.7152f * ((this shr 8) and 0xFF) + 0.0722f * (this and 0xFF); return (kotlin.math.round(((this ushr 24) and 0xFF) * l / 255f).toLong().coerceIn(0, 255) shl 24) }
            fun Fill.lit() = copy(color = color.lit(), stops = stops.map { it.copy(color = it.color.lit()) })
            fun Node.dark() = type != NodeType.GROUP && fills.any { it.visible } && fills.filter { it.visible }.all { it.type == FillType.SOLID && it.color ushr 24 == 0xFFL && it.color.lit() ushr 24 < 6 } && strokes.isEmpty() && opacity > 0.99f
            val done = ArrayList<Node>()
            for (n in made) {
                if (n.dark() && n.type != NodeType.TEXT && n.type != NodeType.IMAGE) {
                    val hole = n.outline().also { p -> n.ownTransform()?.let { p.transform(it) } }
                    for (i in done.indices) {
                        val d = done[i]
                        if (d.type == NodeType.GROUP || d.type == NodeType.FRAME || d.type == NodeType.TEXT || d.type == NodeType.IMAGE || d.strokes.isNotEmpty() || d.rotation != 0f) continue
                        val left = Path().also { it.op(d.outline(), hole, androidx.compose.ui.graphics.PathOperation.Difference) }
                        shape(left, d.name, d.parentId.orEmpty(), d.bounds())?.let { done[i] = it.copy(id = d.id, fills = d.fills, opacity = d.opacity) }
                    }
                } else done += n.copy(fills = n.fills.map { it.lit() }, strokes = n.strokes.map { s -> s.copy(color = s.color.lit(), paint = s.paint?.lit()) })
            }
            made = done
        }
        val tops = made.filter { it.parentId == group }
        if (tops.isEmpty()) return emptyList()
        val name = app.maket.ui.tr("Mask", "Маска")
        tops.singleOrNull()?.let { t -> return made.map { if (it === t) it.copy(parentId = parentId, isMask = true, name = name) else it } }
        val b = unionOf(tops)
        return listOf(Node(id = group, type = NodeType.GROUP, name = name, parentId = parentId, x = b.left, y = b.top, w = max(b.width, 0.01f), h = max(b.height, 0.01f), isMask = true)) + made
    }

    /** Arrowheads and the like at the ends of a line. */
    private fun markers(el: XmlEl, m: Aff, st: Style, parentId: String) {
        val first = target(st["marker-start"], "marker"); val last = target(st["marker-end"], "marker")
        if (first == null && last == null || around.any { it.tag == "marker" }) return
        val p = outlineOf(XmlEl(el.tag, el.attrs - "transform"), Aff()) ?: return
        val way = androidx.compose.ui.graphics.PathMeasure().apply { setPath(p, false) }
        if (way.length <= 0f) return
        val sw = length(st["stroke-width"]) ?: 1f
        fun put(mk: XmlEl, at: Float, start: Boolean) {
            val o = way.getPosition(at); val t = way.getTangent(at.coerceIn(way.length * 0.001f, way.length * 0.999f))
            val orient = mk.attrs["orient"].orEmpty()
            val turn = if (orient.startsWith("auto")) Math.toDegreesF(atan2(t.y, t.x)) + (if (start && "reverse" in orient) 180f else 0f) else numbers(orient).firstOrNull() ?: 0f
            val vb = mk.attrs["viewBox"]?.let { numbers(it) }?.takeIf { it.size == 4 && it[2] > 0f && it[3] > 0f }
            val mw = length(mk.attrs["markerWidth"]) ?: 3f; val mh = length(mk.attrs["markerHeight"]) ?: 3f
            val k = (if (mk.attrs["markerUnits"] == "userSpaceOnUse") 1f else sw) * (if (vb != null) min(mw / vb[2], mh / vb[3]) else 1f)
            val mm = m * Aff.translate(o.x, o.y) * Aff.rotate(turn) * Aff.scale(k, k) * Aff.translate(-(length(mk.attrs["refX"]) ?: 0f), -(length(mk.attrs["refY"]) ?: 0f))
            around.addLast(mk)
            try { val s = computeStyle(mk, Style(emptyMap())); mk.children.forEach { visit(it, mm, s, parentId) } } finally { around.removeLast() }
        }
        first?.let { put(it, 0f, true) }; last?.let { put(it, way.length, false) }
    }

    fun group(el: XmlEl, m: Aff, st: Style, parentId: String) {
        val id = newId()
        val clipRect = clipRectFor(st["clip-path"], m)
        val start = out.size
        out += Node(
            id = id, type = if (clipRect != null) NodeType.FRAME else NodeType.GROUP,
            name = label(el, if (clipRect != null) "Frame" else "Group"),
            parentId = parentId, opacity = opacity(st), visible = st["visibility"] != "hidden",
            fills = emptyList(), clip = clipRect != null, effects = effectsFor(st["filter"], m),
            blend = blendOf(st["mix-blend-mode"]),
        )
        el.children.forEach { visit(it, m, st, id) }
        val kids = out.subList(start + 1, out.size).filter { it.parentId == id }
        if (kids.isEmpty()) { out.removeAt(start); return }
        // Figma wraps every frame as <g clip-path> + background <rect>: fold that rect into the frame's fill
        val bounds = clipRect ?: unionOf(out.subList(start + 1, out.size).filter { it.type != NodeType.GROUP })
        var node = out[start].copy(x = bounds.left, y = bounds.top, w = max(bounds.width, 0.01f), h = max(bounds.height, 0.01f))
        if (clipRect != null) {
            val bg = kids.firstOrNull()
            if (bg != null && bg.type == NodeType.RECT && abs(bg.x - clipRect.left) < 0.5f && abs(bg.y - clipRect.top) < 0.5f &&
                abs(bg.w - clipRect.width) < 0.5f && abs(bg.h - clipRect.height) < 0.5f && bg.strokes.isEmpty() && bg.effects.isEmpty()
            ) {
                node = node.copy(fills = bg.fills, cornerRadius = bg.cornerRadius, cornerRadii = bg.cornerRadii)
                out.removeAll { it.id == bg.id }
            }
        }
        out[start] = node
    }

    fun nestedSvg(el: XmlEl, m: Aff, st: Style, parentId: String) {
        val x = length(el.attrs["x"]) ?: 0f
        val y = length(el.attrs["y"]) ?: 0f
        val vb = el.attrs["viewBox"]?.let { numbers(it) }?.takeIf { it.size == 4 && it[2] > 0f && it[3] > 0f }
        val w = length(el.attrs["width"], vw) ?: vb?.get(2) ?: vw
        val h = length(el.attrs["height"], vh) ?: vb?.get(3) ?: vh
        val inner = Aff.translate(x, y) * if (vb != null) fit(vb, w, h, el.attrs["preserveAspectRatio"]) else Aff()
        group(XmlEl("g", el.attrs - "transform", el.children), m * inner, st, parentId)
    }

    fun use(el: XmlEl, m: Aff, st: Style, parentId: String) {
        val ref = el.attrs["href"]?.removePrefix("#")?.let { byId[it] } ?: return
        val mm = m * Aff.translate(length(el.attrs["x"]) ?: 0f, length(el.attrs["y"]) ?: 0f)
        if (around.count { it === el } > 1) return
        if (ref.tag == "symbol") {
            val s = computeStyle(ref, st)
            if (ref.attrs["viewBox"] == null) group(XmlEl("g", ref.attrs, ref.children), mm, s, parentId)
            else {
                val size = listOf("width", "height").associateWith { k -> el.attrs[k] ?: ref.attrs[k] ?: "100%" }
                nestedSvg(XmlEl("svg", ref.attrs - "x" - "y" + size, ref.children), mm, s, parentId)
            }
        } else if (ref.tag != "use" || ref !== el) {
            val target = XmlEl(ref.tag, ref.attrs, ref.children).also { it.text = ref.text }
            visit(target, mm, st, parentId)
        }
    }

    // ---- shapes

    fun rect(el: XmlEl, m: Aff, st: Style, parentId: String) {
        val x = length(el.attrs["x"], vw) ?: 0f
        val y = length(el.attrs["y"], vh) ?: 0f
        val w = length(el.attrs["width"], vw) ?: return
        val h = length(el.attrs["height"], vh) ?: return
        if (w <= 0f || h <= 0f) return
        var rx = length(el.attrs["rx"], vw)
        var ry = length(el.attrs["ry"], vh)
        if (rx == null) rx = ry
        if (ry == null) ry = rx
        val r = min(rx ?: 0f, w / 2f)
        val ryv = min(ry ?: 0f, h / 2f)
        // An image-pattern fill (Figma exports pictures this way) becomes an image layer
        patternImage(st["fill"])?.let { img -> image(el, m, st, parentId, img to Rect(x, y, x + w, y + h)); return }
        val angle = m.similarityAngle
        if (abs(r - ryv) < 0.01f && (m.isAxisAligned || angle != null)) {
            val k = if (m.isAxisAligned) 1f else m.scale
            val sx = if (m.isAxisAligned) m.a else k
            val sy = if (m.isAxisAligned) m.d else k
            val c = m.map(x + w / 2f, y + h / 2f)
            val nw = w * sx
            val nh = h * sy
            val local = Rect(c.x - nw / 2f, c.y - nh / 2f, c.x + nw / 2f, c.y + nh / 2f)
            add(styled(Node(
                id = newId(), type = NodeType.RECT, name = label(el, "Rectangle"), parentId = parentId,
                x = local.left, y = local.top, w = nw, h = nh,
                rotation = if (m.isAxisAligned) 0f else app.maket.model.normalizeAngle(angle ?: 0f),
                cornerRadius = r * min(sx, sy),
            ), st, m, Rect(x, y, x + w, y + h)))
            return
        }
        val p = Path().apply {
            if (r > 0f || ryv > 0f) addRoundRect(RoundRect(x, y, x + w, y + h, CornerRadius(r, ryv))) else addRect(Rect(x, y, x + w, y + h))
        }
        vector(el, p, m, st, parentId, "Rectangle", Rect(x, y, x + w, y + h))
    }

    fun ellipse(el: XmlEl, m: Aff, st: Style, parentId: String) {
        val cx = length(el.attrs["cx"], vw) ?: 0f
        val cy = length(el.attrs["cy"], vh) ?: 0f
        val rx: Float
        val ry: Float
        if (el.tag == "circle") {
            rx = length(el.attrs["r"], sqrt((vw * vw + vh * vh) / 2f)) ?: return
            ry = rx
        } else {
            rx = length(el.attrs["rx"], vw) ?: length(el.attrs["ry"], vh) ?: return
            ry = length(el.attrs["ry"], vh) ?: rx
        }
        if (rx <= 0f || ry <= 0f) return
        val box = Rect(cx - rx, cy - ry, cx + rx, cy + ry)
        val angle = m.similarityAngle
        if (m.isAxisAligned || angle != null) {
            val sx = if (m.isAxisAligned) m.a else m.scale
            val sy = if (m.isAxisAligned) m.d else m.scale
            val c = m.map(cx, cy)
            add(styled(Node(
                id = newId(), type = NodeType.ELLIPSE, name = label(el, "Ellipse"), parentId = parentId,
                x = c.x - rx * sx, y = c.y - ry * sy, w = 2 * rx * sx, h = 2 * ry * sy,
                rotation = if (m.isAxisAligned) 0f else app.maket.model.normalizeAngle(angle ?: 0f),
            ), st, m, box))
            return
        }
        vector(el, Path().apply { addOval(box) }, m, st, parentId, "Ellipse", box)
    }

    fun poly(el: XmlEl, m: Aff, st: Style, parentId: String) {
        val raw = if (el.tag == "line") listOf(
            length(el.attrs["x1"], vw) ?: 0f, length(el.attrs["y1"], vh) ?: 0f,
            length(el.attrs["x2"], vw) ?: 0f, length(el.attrs["y2"], vh) ?: 0f,
        ) else numbers(el.attrs["points"] ?: return)
        val pts = raw.chunked(2).filter { it.size == 2 }.map { m.map(it[0], it[1]) }
        if (pts.size < 2) return
        val closed = el.tag == "polygon"
        val minX = pts.minOf { it.x }; val minY = pts.minOf { it.y }
        val maxX = pts.maxOf { it.x }; val maxY = pts.maxOf { it.y }
        val localBox = raw.chunked(2).filter { it.size == 2 }.let { l -> Rect(l.minOf { it[0] }, l.minOf { it[1] }, l.maxOf { it[0] }, l.maxOf { it[1] }) }
        add(styled(Node(
            id = newId(), type = if (el.tag == "line") NodeType.LINE else NodeType.PATH,
            name = label(el, if (el.tag == "line") "Line" else if (closed) "Polygon" else "Polyline"), parentId = parentId,
            x = minX, y = minY, w = max(maxX - minX, 0.01f), h = max(maxY - minY, 0.01f),
            points = pts.map { Pt(it.x - minX, it.y - minY) }, closed = closed,
        ), st, m, localBox, open = !closed))
    }

    fun path(el: XmlEl, m: Aff, st: Style, parentId: String) {
        val d = el.attrs["d"]?.takeIf { it.isNotBlank() } ?: return
        val p = runCatching { PathParser().parsePathString(d).toPath() }.getOrNull() ?: return
        vector(el, p, m, st, parentId, "Vector", p.getBounds())
    }

    fun vector(el: XmlEl, p: Path, m: Aff, st: Style, parentId: String, kind: String, localBox: Rect) {
        p.transform(m.toMatrix())
        val b = p.getBounds()
        if (b.isEmpty && b.width <= 0f && b.height <= 0f) return
        val segs = p.toSegs(Offset(b.left, b.top))
        if (segs.size < 2) return
        val open = segs.none { it.k == 4 }
        val fillRule = st["fill-rule"] == "evenodd"
        add(styled(Node(
            id = newId(), type = NodeType.PATH, name = label(el, kind), parentId = parentId,
            x = b.left, y = b.top, w = max(b.width, 0.01f), h = max(b.height, 0.01f),
            segs = segs, evenOdd = fillRule, closed = !open,
        ), st, m, localBox, open = false))
    }

    private class Piece(val text: String, val style: Style)

    /** The words of a text in their order, each with the look it has; a line that begins anew begins with a line break. */
    private fun piecesOf(el: XmlEl, st: Style, out: MutableList<Piece>) {
        var from = 0
        fun own(to: Int) { if (to > from) { out += Piece(el.text.substring(from, to).replace('\n', ' '), st); from = to } }
        for (c in el.children) {
            own(c.at.coerceIn(0, el.text.length))
            if (c.tag != "tspan" && c.tag != "textPath" && c.tag != "a") continue
            val s = computeStyle(c, st)
            if (s["display"] == "none") continue
            if (c.tag == "tspan" && out.any { it.text.isNotBlank() } && (c.attrs["y"] != null || c.attrs["x"] != null && c.attrs["dy"] != null)) out += Piece("\n", s)
            piecesOf(c, s, out)
        }
        own(el.text.length)
    }

    private val measurer by lazy { runCatching { measurerApart() }.getOrNull() }

    fun text(el: XmlEl, m: Aff, st: Style, parentId: String) {
        val raw = ArrayList<Piece>().also { piecesOf(el, st, it) }
        // Spaces run together, none at the ends of a line
        val words = StringBuilder(); val looks = ArrayList<Style>()
        fun trim() { while (words.isNotEmpty() && words.last() == ' ') { words.setLength(words.length - 1); looks.removeAt(looks.size - 1) } }
        for (p in raw) for (ch in p.text) {
            val c = if (ch == '\t' || ch == '\r') ' ' else ch
            if (c == ' ' && (words.isEmpty() || words.last() == ' ' || words.last() == '\n')) continue
            if (c == '\n' && p.text.length == 1) trim()
            words.append(c); looks += p.style
        }
        trim()
        val content = words.toString()
        if (content.isBlank()) return
        // Figma puts the position on the first tspan
        val first = el.children.firstOrNull { it.tag == "tspan" || it.tag == "textPath" }?.takeIf { el.text.take(it.at.coerceAtMost(el.text.length)).isBlank() }
        val base = looks.first()
        fun size(s: Style) = length(s["font-size"], 16f) ?: 16f
        fun start(k: String) = numbers(first?.attrs?.get(k) ?: el.attrs[k] ?: "0").firstOrNull() ?: 0f
        fun shift(k: String) = length(first?.attrs?.get(k) ?: el.attrs[k], fontSize = size(base)) ?: 0f
        val k = m.scale; val fs = size(base) * k
        fun weight(s: Style) = when (val w = s["font-weight"]?.trim()) { null, "normal" -> 400; "bold" -> 700; "bolder" -> 800; "lighter" -> 300; else -> w.toIntOrNull() ?: 400 }
        fun font(s: Style): Pair<FontKind, String?> {
            val family = s["font-family"]?.split(',')?.map { it.trim().trim('"', '\'') }?.firstOrNull { it.isNotEmpty() }
            val kind = when (family?.lowercase()) {
                null -> FontKind.SANS
                "roboto" -> FontKind.ROBOTO
                "serif", "georgia", "times new roman", "times" -> FontKind.SERIF
                "monospace", "courier new", "courier", "menlo", "consolas", "roboto mono" -> FontKind.MONO
                "cursive" -> FontKind.CURSIVE
                else -> FontKind.SANS
            }
            return kind to family?.takeIf { kind == FontKind.SANS && it.lowercase() !in setOf("sans-serif", "system-ui", "inter", "arial", "helvetica") }
        }
        fun colour(s: Style) = parseColor(s["fill"] ?: "#000", parseColor(s["color"]) ?: 0xFF000000)?.withAlpha(fraction(s["fill-opacity"], 1f))
        fun lines(s: Style) = (if (s["text-decoration"]?.contains("underline") == true) 1 else 0) or (if (s["text-decoration"]?.contains("line-through") == true) 2 else 0)
        fun italic(s: Style) = s["font-style"] == "italic" || s["font-style"] == "oblique"
        fun gap(s: Style) = length(s["letter-spacing"], fontSize = size(s))?.times(k) ?: 0f
        val spans = ArrayList<app.maket.model.TextSpan>()
        var i = 0
        while (i < content.length) {
            val s = looks[i]; var j = i
            while (j < content.length && looks[j] === s) j++
            if (s !== base) app.maket.model.TextSpan(
                i, j, weight = weight(s).takeIf { it != weight(base) }, italic = italic(s).takeIf { it != italic(base) }, color = colour(s).takeIf { it != colour(base) }, size = (size(s) * k).takeIf { abs(it - fs) > 0.05f },
                decoration = lines(s).takeIf { it != lines(base) }, family = font(s).second.takeIf { it != font(base).second }, font = font(s).first.takeIf { it != font(base).first }, spacing = gap(s).takeIf { abs(it - gap(base)) > 0.01f },
            ).takeIf { !it.isPlain }?.let { spans += it }
            i = j
        }
        val anchor = base["text-anchor"]; val share = when (anchor) { "middle" -> 0.5f; "end" -> 1f; else -> 0f }
        val square = Node("", NodeType.TEXT, "", x = 0f, y = 0f, w = 1f, h = 1f)
        val plain = Node(
            id = newId(), type = NodeType.TEXT, name = content.lineSequence().first().take(40), parentId = parentId,
            text = content, spans = spans, fontSize = fs, fontWeight = weight(base), italic = italic(base), font = font(base).first, fontFamily = font(base).second,
            textAlign = when (anchor) { "middle" -> TextAlignment.CENTER; "end" -> TextAlignment.RIGHT; else -> TextAlignment.LEFT },
            letterSpacing = gap(base), textDecoration = lines(base),
            // (a fade over the letters: as over their box)
            fills = listOfNotNull(paint(base["fill"] ?: "#000", fraction(base["fill-opacity"], 1f), parseColor(base["color"]) ?: 0xFF000000, square, Aff(), Rect(0f, 0f, 1f, 1f))),
            opacity = opacity(st), autoWidth = true, visible = st["visibility"] != "hidden", effects = effectsFor(st["filter"], m), blend = blendOf(st["mix-blend-mode"]),
        )
        val measure = measurer
        /** [n] with the point [part] of the way along its first line at [at], turned by [turn] about it. */
        fun stand(n: Node, at: Offset, part: Float, turn: Float): Node {
            val l = measure?.let { runCatching { it.layoutNode(n) }.getOrNull() }
            val w = l?.size?.width?.toFloat() ?: (n.text.lines().maxOf { it.length } * fs * 0.55f).coerceAtLeast(1f)
            val h = l?.tall(n) ?: (fs * 1.2f * n.text.lines().size); val bl = l?.let { it.firstBaseline - it.slack(n) } ?: (fs * 0.93f)
            val dx = w * part - w / 2f; val dy = bl - h / 2f; val r = turn * kotlin.math.PI.toFloat() / 180f
            val cx = at.x - (dx * cos(r) - dy * sin(r)); val cy = at.y - (dx * sin(r) + dy * cos(r))
            return n.copy(x = cx - w / 2f, y = cy - h / 2f, w = w, h = h, rotation = app.maket.model.normalizeAngle(turn))
        }
        // Along a line: letter by letter
        val tp = el.children.firstOrNull { it.tag == "textPath" }
        val road = tp?.attrs?.get("href")?.removePrefix("#")?.let { byId[it] }?.let { outlineOf(it, m) }?.let { androidx.compose.ui.graphics.PathMeasure().apply { setPath(it, false) } }?.takeIf { it.length > 0f }
        val all = measure?.let { runCatching { it.layoutNode(plain) }.getOrNull() }
        if (road != null && all != null && all.lineCount == 1 && content.length <= 400) {
            val gid = newId(); val made = ArrayList<Node>()
            val from = (tp.attrs["startOffset"]?.let { if (it.trim().endsWith("%")) fraction(it, 0f) * road.length else (length(it) ?: 0f) * k } ?: 0f) - all.size.width * share
            for (c in content.indices) {
                if (content[c] == ' ' || content[c].isLowSurrogate()) continue
                val at = from + all.getBoundingBox(c).center.x
                if (at < 0f || at > road.length) continue
                val t = road.getTangent(at); val letter = if (content[c].isHighSurrogate() && c + 1 < content.length) content.substring(c, c + 2) else content[c].toString()
                val look = spans.firstOrNull { c >= it.start && c < it.end }
                made += stand(plain.copy(id = newId(), name = letter, text = letter, spans = listOfNotNull(look?.copy(start = 0, end = letter.length)), parentId = gid, opacity = 1f, effects = emptyList(), textAlign = TextAlignment.LEFT), road.getPosition(at), 0.5f, Math.toDegreesF(atan2(t.y, t.x)))
            }
            if (made.isNotEmpty()) {
                val b = unionOf(made)
                add(Node(id = gid, type = NodeType.GROUP, name = plain.name, parentId = parentId, x = b.left, y = b.top, w = b.width, h = b.height, opacity = plain.opacity, effects = plain.effects)); made.forEach(::add)
                return
            }
        }
        add(stand(plain, m.map(start("x") + shift("dx"), start("y") + shift("dy")), share, m.similarityAngle ?: 0f))
    }

    fun image(el: XmlEl, m: Aff, st: Style, parentId: String, pattern: Pair<String, Rect>?) {
        val (href, box) = pattern ?: run {
            val x = length(el.attrs["x"]) ?: 0f
            val y = length(el.attrs["y"]) ?: 0f
            val w = length(el.attrs["width"]) ?: return
            val h = length(el.attrs["height"]) ?: return
            (el.attrs["href"] ?: return) to Rect(x, y, x + w, y + h)
        }
        if (!href.startsWith("data:")) return
        val data = href.substringAfter("base64,", "").filterNot { it.isWhitespace() }
        if (data.isEmpty()) return
        val imgId = newId()
        images[imgId] = data
        val a = m.map(box.left, box.top)
        val b = m.map(box.right, box.bottom)
        val angle = m.similarityAngle
        val c = m.map(box.center)
        val w = if (m.isAxisAligned) abs(b.x - a.x) else box.width * m.scale
        val h = if (m.isAxisAligned) abs(b.y - a.y) else box.height * m.scale
        add(Node(
            id = newId(), type = NodeType.IMAGE, name = label(el, "Image"), parentId = parentId,
            x = c.x - w / 2f, y = c.y - h / 2f, w = w, h = h,
            rotation = if (m.isAxisAligned) 0f else app.maket.model.normalizeAngle(angle ?: 0f),
            imageId = imgId,
            imageScale = if (el.attrs["preserveAspectRatio"] == "none") app.maket.model.ImageScale.STRETCH else app.maket.model.ImageScale.FILL,
            cornerRadius = (length(el.attrs["rx"]) ?: 0f) * m.scale,
            opacity = opacity(st), effects = effectsFor(st["filter"], m),
        ))
    }

    // ---- paint

    fun styled(n: Node, st: Style, m: Aff, localBox: Rect, open: Boolean = false): Node {
        val current = parseColor(st["color"]) ?: 0xFF000000
        val fills = if (open || n.type == NodeType.LINE) emptyList() else listOfNotNull(paint(st["fill"] ?: "#000", fraction(st["fill-opacity"], 1f), current, n, m, localBox))
        val strokeColorRaw = st["stroke"]
        val sw = (length(st["stroke-width"]) ?: 1f) * m.scale
        val strokePaint = strokeColorRaw?.let { paint(it, fraction(st["stroke-opacity"], 1f), current, n, m, localBox) }
        val strokes = if (strokePaint != null && sw > 0f) {
            val dash = st["stroke-dasharray"]?.takeIf { it != "none" }?.let { numbers(it) }.orEmpty().map { it * m.scale }
            listOf(StrokeStyle(
                color = if (strokePaint.type == FillType.SOLID) strokePaint.color else strokePaint.stops.firstOrNull()?.color ?: 0xFF000000,
                width = sw,
                align = 0,
                dash = dash.getOrElse(0) { 0f }, gap = dash.getOrElse(1) { dash.getOrElse(0) { 0f } },
                paint = strokePaint.takeIf { it.type != FillType.SOLID },
                cap = when (st["stroke-linecap"]) { "round" -> 1; "square" -> 2; else -> 0 },
                join = when (st["stroke-linejoin"]) { "round" -> 1; "bevel" -> 2; else -> 0 },
            ))
        } else emptyList()
        return n.copy(
            fills = fills, strokes = strokes, opacity = opacity(st), visible = st["visibility"] != "hidden",
            effects = effectsFor(st["filter"], m), blend = blendOf(st["mix-blend-mode"]),
        )
    }

    fun opacity(st: Style) = fraction(st["opacity"], 1f).coerceIn(0f, 1f)

    fun blendOf(v: String?): app.maket.model.LayerBlend {
        val key = v?.trim()?.uppercase()?.replace('-', '_') ?: return app.maket.model.LayerBlend.NORMAL
        return app.maket.model.LayerBlend.entries.firstOrNull { it.name == key } ?: app.maket.model.LayerBlend.NORMAL
    }

    /** A colour or a gradient, mapped onto [n]'s box. */
    fun paint(v: String, opacity: Float, current: Long, n: Node, m: Aff, localBox: Rect): Fill? {
        val t = v.trim()
        if (t.startsWith("url(")) {
            val id = t.substringAfter("#").substringBefore(")").trim().trim('"', '\'')
            val ref = byId[id]
            val fallback = t.substringAfter(")").trim()
            if (ref?.tag == "pattern") tiles(ref, opacity, m, localBox)?.let { return it }
            if (ref == null || (ref.tag != "linearGradient" && ref.tag != "radialGradient")) {
                return parseColor(fallback, current)?.let { Fill(it.withAlpha(opacity)) }
            }
            return gradient(ref, opacity, n, m, localBox)
        }
        return parseColor(t, current)?.let { Fill(it.withAlpha(opacity)) }
    }

    fun gradient(el: XmlEl, opacity: Float, n: Node, m: Aff, localBox: Rect): Fill? {
        // Attributes and stops can come from a referenced gradient
        val chain = generateSequence(el) { g -> g.attrs["href"]?.removePrefix("#")?.let { byId[it] }?.takeIf { it !== g } }.take(8).toList()
        fun attr(k: String) = chain.firstNotNullOfOrNull { it.attrs[k] }
        val stopsEl = chain.firstOrNull { g -> g.children.any { it.tag == "stop" } }?.children?.filter { it.tag == "stop" }.orEmpty()
        val stops = stopsEl.map { s ->
            val ss = computeStyle(s, Style(emptyMap()))
            val c = parseColor(ss["stop-color"] ?: "#000") ?: 0x00000000
            GradientStop(fraction(s.attrs["offset"], 0f).coerceIn(0f, 1f), c.withAlpha(fraction(ss["stop-opacity"], 1f) * opacity))
        }
        if (stops.isEmpty()) return null
        if (stops.size == 1) return Fill(stops[0].color)
        val userSpace = attr("gradientUnits") == "userSpaceOnUse"
        val gt = parseTransform(attr("gradientTransform"))
        fun toNode(u: Float, v: Float): Pt {
            val local = if (userSpace) gt.map(u, v) else gt.map(u, v).let { q -> Offset(localBox.left + q.x * localBox.width, localBox.top + q.y * localBox.height) }
            val w = m.map(local)
            return Pt((w.x - n.x) / max(n.w, 0.01f), (w.y - n.y) / max(n.h, 0.01f))
        }
        fun coord(k: String, def: Float, ofW: Boolean): Float {
            val raw = attr(k) ?: return if (userSpace) def * (if (ofW) vw else vh) else def
            return if (userSpace) (if (raw.trim().endsWith("%")) fraction(raw, def) * (if (ofW) vw else vh) else numbers(raw).firstOrNull() ?: def) else fraction(raw, def)
        }
        return if (el.tag == "radialGradient") {
            val cx = coord("cx", 0.5f, true)
            val cy = coord("cy", 0.5f, false)
            val r = coord("r", 0.5f, true)
            Fill(stops.first().color, type = FillType.RADIAL, stops = stops, from = toNode(cx, cy), to = toNode(cx + r, cy))
        } else {
            val x1 = coord("x1", 0f, true); val y1 = coord("y1", 0f, false)
            val x2 = coord("x2", 1f, true); val y2 = coord("y2", 0f, false)
            val a = toNode(x1, y1)
            val b = toNode(x2, y2)
            val ang = Math.toDegreesF(atan2((b.y - a.y) * n.h, (b.x - a.x) * n.w))
            Fill(stops.first().color, type = FillType.LINEAR, stops = stops, angle = ang, from = a, to = b)
        }
    }

    /** A pattern of shapes as a picture of one tile of it, laid over the layer (from its corner, so the tile begins where the pattern is there). */
    private fun tiles(el: XmlEl, opacity: Float, m: Aff, localBox: Rect): Fill? = runCatching {
        val chain = generateSequence(el) { g -> g.attrs["href"]?.removePrefix("#")?.let { byId[it] }?.takeIf { it !== g && it.tag == "pattern" } }.take(8).toList()
        fun attr(k: String) = chain.firstNotNullOfOrNull { it.attrs[k] }
        val inside = chain.firstOrNull { it.children.isNotEmpty() } ?: return null
        if (around.any { it === inside }) return null
        val own = attr("patternUnits") == "userSpaceOnUse"
        val pw = if (own) length(attr("width"), vw) ?: 0f else fraction(attr("width"), 0f) * localBox.width
        val ph = if (own) length(attr("height"), vh) ?: 0f else fraction(attr("height"), 0f) * localBox.height
        if (pw <= 0f || ph <= 0f) return null
        val px = if (own) length(attr("x"), vw) ?: 0f else fraction(attr("x"), 0f) * localBox.width + localBox.left
        val py = if (own) length(attr("y"), vh) ?: 0f else fraction(attr("y"), 0f) * localBox.height + localBox.top
        val vb = attr("viewBox")?.let { numbers(it) }?.takeIf { it.size == 4 && it[2] > 0f && it[3] > 0f }
        val gt = parseTransform(attr("patternTransform")); val grow = gt.scale * m.scale
        fun phase(a: Float, size: Float) = ((a % size) + size) % size
        val dx = phase(px + (gt.e - localBox.left) / gt.scale, pw); val dy = phase(py + (gt.f - localBox.top) / gt.scale, ph)
        val sharp = min(4f, 1024f / max(pw * grow, ph * grow)).coerceAtLeast(0.05f)
        val root = Node(id = newId(), type = NodeType.FRAME, name = "", x = 0f, y = 0f, w = pw * grow, h = ph * grow, fills = emptyList(), clip = true)
        val start = out.size
        around.addLast(inside)
        try {
            val s = computeStyle(inside, Style(emptyMap()))
            // What is in a tile is said in the page's own units, from its zero
            val to = if (vb != null) fit(vb, pw, ph, attr("preserveAspectRatio")) else if (attr("patternContentUnits") == "objectBoundingBox") Aff.scale(localBox.width, localBox.height) else if (own) Aff.translate(-px, -py) else Aff()
            for (ix in 0..1) for (iy in 0..1) {
                if (ix == 1 && dx < 0.001f || iy == 1 && dy < 0.001f) continue
                inside.children.forEach { visit(it, Aff.scale(grow, grow) * Aff.translate(dx - ix * pw, dy - iy * ph) * to, s, root.id) }
            }
        } finally { around.removeLast() }
        val nodes = listOf(root) + out.subList(start, out.size)
        while (out.size > start) out.removeAt(out.size - 1)
        if (nodes.size == 1) return null
        val png = renderPng(listOf(root), app.maket.model.Document("d", "", listOf(app.maket.model.Page("p", "", nodes = nodes)), images = images.toMap()), nodes, measurer ?: return null, ImageCache(), sharp) ?: return null
        val made = app.maket.platform.decodeImage(png) ?: return null
        val id = newId(); images[id] = kotlin.io.encoding.Base64.Default.encode(png)
        Fill(0xFFFFFFFF, type = FillType.IMAGE, imageId = id, imageMode = 3, tile = pw * grow / made.width, opacity = opacity)
    }.getOrNull()

    /** The embedded picture behind `fill="url(#pattern)"`, as Figma writes image fills. */
    fun patternImage(fill: String?): String? {
        val id = fill?.trim()?.takeIf { it.startsWith("url(") }?.substringAfter("#")?.substringBefore(")") ?: return null
        val pat = byId[id]?.takeIf { it.tag == "pattern" } ?: return null
        val inner = pat.find { it.tag == "image" || it.tag == "use" } ?: return null
        val img = if (inner.tag == "use") inner.attrs["href"]?.removePrefix("#")?.let { byId[it] } else inner
        return img?.attrs?.get("href")?.takeIf { it.startsWith("data:image") }
    }

    // ---- effects (Figma's filter recipes)

    fun effectsFor(filter: String?, m: Aff): List<Effect> {
        val id = filter?.trim()?.takeIf { it.startsWith("url(") }?.substringAfter("#")?.substringBefore(")") ?: return emptyList()
        val f = byId[id]?.takeIf { it.tag == "filter" } ?: return emptyList()
        val k = m.scale
        val result = mutableListOf<Effect>()
        var cur: Effect? = null
        var inner = false
        fun flush() {
            cur?.let { result += if (inner) it.copy(type = EffectType.INNER_SHADOW) else it }
            cur = null
            inner = false
        }
        for (p in f.children) {
            val a = p.attrs
            when (p.tag) {
                "feDropShadow" -> {
                    flush()
                    val c = parseColor(a["flood-color"] ?: "#000") ?: 0xFF000000
                    result += Effect(
                        EffectType.DROP_SHADOW, color = c.withAlpha(fraction(a["flood-opacity"], 1f)),
                        x = (numbers(a["dx"] ?: "2").firstOrNull() ?: 2f) * k, y = (numbers(a["dy"] ?: "2").firstOrNull() ?: 2f) * k,
                        blur = (numbers(a["stdDeviation"] ?: "2").firstOrNull() ?: 2f) * 2f * k,
                    )
                }
                "feOffset" -> {
                    flush()
                    cur = Effect(EffectType.DROP_SHADOW, color = 0x40000000, x = (numbers(a["dx"] ?: "0").firstOrNull() ?: 0f) * k, y = (numbers(a["dy"] ?: "0").firstOrNull() ?: 0f) * k, blur = 0f)
                }
                "feMorphology" -> {
                    val r = (numbers(a["radius"] ?: "0").firstOrNull() ?: 0f) * k
                    val s = if (a["operator"] == "erode") -r else r
                    cur = (cur ?: Effect(EffectType.DROP_SHADOW, color = 0x40000000, x = 0f, y = 0f, blur = 0f)).copy(spread = s)
                }
                "feGaussianBlur" -> {
                    val std = (numbers(a["stdDeviation"] ?: "0").firstOrNull() ?: 0f) * k
                    val c = cur
                    when {
                        c != null -> cur = c.copy(blur = std * 2f)
                        a["in"] == "BackgroundImageFix" || a["in"] == "BackgroundImage" -> result += Effect(EffectType.BACKGROUND_BLUR, blur = std * 2f)
                        else -> result += Effect(EffectType.LAYER_BLUR, blur = std * 2f)
                    }
                }
                "feComposite" -> if (a["operator"] == "arithmetic" && numbers(a["k2"] ?: "0").firstOrNull() == -1f) inner = true
                "feColorMatrix" -> {
                    val v = numbers(a["values"] ?: "")
                    val c = cur
                    if (c != null && a["type"].let { it == null || it == "matrix" } && v.size == 20 && a["in"] != "SourceAlpha") {
                        cur = c.copy(color = argb(v[18], v[4], v[9], v[14]))
                    }
                }
                "feFlood" -> {
                    val c = cur
                    if (c != null) parseColor(a["flood-color"])?.let { col -> cur = c.copy(color = col.withAlpha(fraction(a["flood-opacity"], 1f))) }
                }
                "feBlend", "feMerge" -> flush()
            }
        }
        flush()
        return result
    }

    // ---- clipping

    /** An axis-aligned clip rectangle (Figma frames), or null. */
    fun clipRectFor(clip: String?, m: Aff): Rect? {
        val id = clip?.trim()?.takeIf { it.startsWith("url(") }?.substringAfter("#")?.substringBefore(")") ?: return null
        val cp = byId[id]?.takeIf { it.tag == "clipPath" } ?: return null
        val shapes = cp.children.filter { it.tag != "title" && it.tag != "desc" }
        val r = shapes.singleOrNull()?.takeIf { it.tag == "rect" } ?: return null
        val mm = m * parseTransform(cp.attrs["transform"]) * parseTransform(r.attrs["transform"])
        if (!mm.isAxisAligned) return null
        val x = length(r.attrs["x"]) ?: 0f
        val y = length(r.attrs["y"]) ?: 0f
        val w = length(r.attrs["width"], vw) ?: return null
        val h = length(r.attrs["height"], vh) ?: return null
        val a = mm.map(x, y)
        val b = mm.map(x + w, y + h)
        return Rect(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y))
    }

    // ---- helpers

    fun add(n: Node) { out += n }

    fun label(el: XmlEl, kind: String): String {
        val id = el.attrs["id"] ?: el.attrs["inkscape:label"] ?: el.attrs["data-name"]
        if (id != null && !Regex("^(path|rect|g|svg|Vector|Group|circle|ellipse)[-_]?\\d+$").matches(id)) return id.replace('_', ' ')
        return when (kind) {
            "Rectangle" -> app.maket.ui.tr("Rectangle", "Прямоугольник")
            "Ellipse" -> app.maket.ui.tr("Ellipse", "Эллипс")
            "Group" -> app.maket.ui.tr("Group", "Группа")
            "Frame" -> app.maket.ui.tr("Frame", "Фрейм")
            "Line" -> app.maket.ui.tr("Line", "Линия")
            "Polygon" -> app.maket.ui.tr("Polygon", "Многоугольник")
            "Polyline" -> app.maket.ui.tr("Polyline", "Ломаная")
            "Image" -> app.maket.ui.tr("Image", "Изображение")
            else -> app.maket.ui.tr("Vector", "Вектор")
        }
    }

    fun unionOf(list: List<Node>): Rect {
        if (list.isEmpty()) return Rect.Zero
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        list.forEach { n ->
            val bb = n.bounds()
            l = min(l, bb.left); t = min(t, bb.top); r = max(r, bb.right); b = max(b, bb.bottom)
        }
        return Rect(l, t, r, b)
    }
}
