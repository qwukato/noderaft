// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import app.maket.model.AutoLayout
import app.maket.model.Fill
import app.maket.model.FontKind
import app.maket.model.LayoutAlign
import app.maket.model.LayoutDirection
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.StrokeStyle
import app.maket.model.TextAlignment
import app.maket.model.normalized

/**
 * Android XML: vector drawables (`<vector>`, as Android Studio and Figma plugins write them) become editable vectors,
 * and layout files (LinearLayout, FrameLayout, ConstraintLayout, TextView, Button, ImageView, EditText, CardView…)
 * become frames with auto layout, texts and shapes — sizes in dp, `match_parent` as Fill, `wrap_content` as Hug.
 */
enum class XmlKind { VECTOR, LAYOUT, SVG, UNKNOWN }

fun xmlKind(text: String): XmlKind {
    val t = text.take(6000)
    return when {
        "<svg" in t -> XmlKind.SVG
        Regex("<vector[\\s>]").containsMatchIn(t) -> XmlKind.VECTOR
        "xmlns:android" in t || Regex("<(LinearLayout|FrameLayout|RelativeLayout|TextView|Button|ImageView|androidx\\.|com\\.google\\.android)").containsMatchIn(t) -> XmlKind.LAYOUT
        else -> XmlKind.UNKNOWN
    }
}

// ------------------------------------------------------------------ vector drawable → SVG (then the SVG importer)

private fun XmlEl.a(name: String): String? = attrs["android:$name"] ?: attrs[name] ?: attrs["app:$name"]

private fun dpOf(v: String?): Float? = v?.trim()?.removeSuffix("dp")?.removeSuffix("dip")?.removeSuffix("sp")?.removeSuffix("px")?.toFloatOrNull()

/** Android colour (#RGB, #ARGB, #RRGGBB, #AARRGGBB) as an SVG colour and opacity. */
private fun androidColor(v: String?): Pair<String, Float>? {
    val s = v?.trim() ?: return null
    if (!s.startsWith("#")) return when {
        s.startsWith("@android:color/white") || s == "@color/white" -> "#ffffff" to 1f
        s.startsWith("@android:color/black") || s == "@color/black" -> "#000000" to 1f
        s.startsWith("@android:color/transparent") -> "#000000" to 0f
        else -> null
    }
    val h = s.substring(1)
    return when (h.length) {
        3 -> "#$h" to 1f
        4 -> "#${h.substring(1)}" to (h.substring(0, 1).repeat(2).toInt(16) / 255f)
        6 -> "#$h" to 1f
        8 -> "#${h.substring(2)}" to (h.substring(0, 2).toInt(16) / 255f)
        else -> null
    }
}

fun vectorDrawableToSvg(xml: String): String? {
    val root = runCatching { XmlParser(xml).parse() }.getOrNull() ?: return null
    val v = root.find { it.tag == "vector" } ?: return null
    val w = dpOf(v.a("width")) ?: 24f
    val h = dpOf(v.a("height")) ?: 24f
    val vw = v.a("viewportWidth")?.toFloatOrNull() ?: w
    val vh = v.a("viewportHeight")?.toFloatOrNull() ?: h
    val tint = androidColor(v.a("tint"))
    val sb = StringBuilder()
    sb.append("""<svg xmlns="http://www.w3.org/2000/svg" width="$w" height="$h" viewBox="0 0 $vw $vh">""")
    fun emit(el: XmlEl) {
        when (el.tag) {
            "group" -> {
                val tx = el.a("translateX")?.toFloatOrNull() ?: 0f
                val ty = el.a("translateY")?.toFloatOrNull() ?: 0f
                val rot = el.a("rotation")?.toFloatOrNull() ?: 0f
                val px = el.a("pivotX")?.toFloatOrNull() ?: 0f
                val py = el.a("pivotY")?.toFloatOrNull() ?: 0f
                val sx = el.a("scaleX")?.toFloatOrNull() ?: 1f
                val sy = el.a("scaleY")?.toFloatOrNull() ?: 1f
                // Android applies scale and rotation about the pivot, then the translation
                sb.append("""<g transform="translate(${tx + px} ${ty + py}) rotate($rot) scale($sx $sy) translate(${-px} ${-py})">""")
                el.children.forEach(::emit)
                sb.append("</g>")
            }
            "path" -> {
                val d = el.a("pathData") ?: return
                val fill = androidColor(el.a("fillColor")) ?: tint?.takeIf { el.a("strokeColor") == null }
                val stroke = androidColor(el.a("strokeColor"))
                val fa = (el.a("fillAlpha")?.toFloatOrNull() ?: 1f) * (fill?.second ?: 1f)
                val sa = (el.a("strokeAlpha")?.toFloatOrNull() ?: 1f) * (stroke?.second ?: 1f)
                sb.append("<path d=\"").append(d.replace("\"", "")).append('"')
                sb.append(" fill=\"").append(fill?.first ?: "none").append('"')
                if (fill != null && fa < 1f) sb.append(" fill-opacity=\"$fa\"")
                if (el.a("fillType") == "evenOdd") sb.append(" fill-rule=\"evenodd\"")
                if (stroke != null) {
                    sb.append(" stroke=\"${stroke.first}\" stroke-width=\"${el.a("strokeWidth") ?: "1"}\"")
                    if (sa < 1f) sb.append(" stroke-opacity=\"$sa\"")
                    el.a("strokeLineCap")?.let { sb.append(" stroke-linecap=\"$it\"") }
                    el.a("strokeLineJoin")?.let { sb.append(" stroke-linejoin=\"$it\"") }
                }
                sb.append("/>")
            }
            else -> el.children.forEach(::emit)
        }
    }
    v.children.forEach(::emit)
    sb.append("</svg>")
    return sb.toString()
}

// ------------------------------------------------------------------ layout XML → frames with auto layout

class XmlLayoutResult(val nodes: List<Node>, val width: Float, val height: Float)

fun importAndroidLayout(xml: String, name: String, newId: () -> String = { app.maket.model.newId() }): XmlLayoutResult? {
    val top = runCatching { XmlParser(xml).parse() }.getOrNull() ?: return null
    val rootEl = top.takeIf { it.tag != "#root" } ?: top.children.firstOrNull() ?: return null
    val out = mutableListOf<Node>()
    val screenW = 412f

    fun color(v: String?, fallback: Long? = null): Long? {
        val (hex, a) = androidColor(v) ?: return fallback
        val rgb = hex.removePrefix("#").let { if (it.length == 3) it.map { c -> "$c$c" }.joinToString("") else it }.toLongOrNull(16) ?: return fallback
        return ((a * 255f).toLong().coerceIn(0, 255) shl 24) or rgb
    }
    fun pad(el: XmlEl, side: String): Float = dpOf(el.a("padding$side")) ?: dpOf(el.a(if (side == "Left" || side == "Right") "paddingHorizontal" else "paddingVertical")) ?: dpOf(el.a("padding")) ?: 0f
    fun short(tag: String) = tag.substringAfterLast('.')

    fun build(el: XmlEl, parent: String?, parentVertical: Boolean?, availW: Float): String {
        val tag = short(el.tag)
        val id = newId()
        val lw = el.a("layout_width")
        val lh = el.a("layout_height")
        val fillW = lw == "match_parent" || lw == "fill_parent" || (lw == "0dp" && parentVertical == false && el.a("layout_weight") != null)
        val fillH = lh == "match_parent" || lh == "fill_parent" || (lh == "0dp" && parentVertical == true && el.a("layout_weight") != null)
        val w = dpOf(lw)?.takeIf { it > 0f } ?: if (fillW) availW else 10f
        val h = dpOf(lh)?.takeIf { it > 0f } ?: 10f
        val bg = color(el.a("background")) ?: color(el.a("backgroundTint")) ?: color(el.a("cardBackgroundColor"))
        val radius = dpOf(el.a("cornerRadius")) ?: dpOf(el.a("cardCornerRadius")) ?: 0f
        val label = (el.a("id")?.substringAfter('/') ?: tag)
        val hugW = lw == "wrap_content"
        val hugH = lh == "wrap_content"
        val pl = pad(el, "Left").let { if (it == 0f) pad(el, "Start") else it }
        val pt = pad(el, "Top")
        val text = el.a("text")?.let { t -> if (t.startsWith("@")) t.substringAfterLast('/').replace('_', ' ') else t }
        fun gravityAlign(g: String?): Pair<LayoutAlign, LayoutAlign> {
            val s = g.orEmpty()
            val ch = if ("center_horizontal" in s || s == "center" || "|center" in s || "center|" in s) LayoutAlign.CENTER else if ("end" in s || "right" in s) LayoutAlign.END else LayoutAlign.START
            val cv = if ("center_vertical" in s || s == "center" || "|center" in s || "center|" in s) LayoutAlign.CENTER else if ("bottom" in s) LayoutAlign.END else LayoutAlign.START
            return ch to cv
        }
        when {
            tag.endsWith("TextView") || tag == "Chip" -> {
                val size = dpOf(el.a("textSize")) ?: 14f
                val bold = el.a("textStyle")?.contains("bold") == true
                val tc = color(el.a("textColor"), 0xFF1D1B20)!!
                val g = gravityAlign(el.a("gravity")).first
                out += Node(
                    id, NodeType.TEXT, label, parent, 0f, 0f, if (fillW || !hugW) w else 10f, size * 1.4f,
                    text = text ?: "Text", fontSize = size, fontWeight = if (bold) 700 else 400, font = FontKind.ROBOTO,
                    fills = listOf(Fill(tc)), autoWidth = hugW && !fillW, fillW = fillW,
                    textAlign = when (g) { LayoutAlign.CENTER -> TextAlignment.CENTER; LayoutAlign.END -> TextAlignment.RIGHT; else -> TextAlignment.LEFT },
                )
            }
            tag.endsWith("Button") && !tag.contains("Image") && !tag.contains("Radio") -> {
                // A Material filled button unless told otherwise: 40 dp, full radius, Label large
                val outlined = el.a("style")?.contains("Outlined") == true
                val textBtn = el.a("style")?.contains("TextButton") == true
                val fg = color(el.a("textColor"), if (outlined || textBtn) 0xFF6750A4 else 0xFFFFFFFF)!!
                out += Node(
                    id, NodeType.FRAME, label, parent, 0f, 0f, w, 40f,
                    fills = if (outlined || textBtn) emptyList() else listOf(Fill(bg ?: 0xFF6750A4)), cornerRadius = if (radius > 0f) radius else 20f,
                    strokes = if (outlined) listOf(StrokeStyle(0xFF79747E, 1f, align = 1)) else emptyList(),
                    layout = AutoLayout(LayoutDirection.HORIZONTAL, 8f, if (textBtn) 12f else 24f, 10f, LayoutAlign.CENTER, hug = !fillW, justify = LayoutAlign.CENTER, hugW = !fillW, hugH = true),
                    fillW = fillW,
                )
                out += Node(newId(), NodeType.TEXT, "Label", id, 0f, 0f, 10f, 20f, text = text ?: "Button", fontSize = 14f, fontWeight = 500, font = FontKind.ROBOTO, fills = listOf(Fill(fg)), autoWidth = true)
            }
            tag == "ImageView" || tag == "ImageButton" || tag.endsWith("ShapeableImageView") -> {
                out += Node(id, NodeType.RECT, label, parent, 0f, 0f, if (fillW || hugW) maxOf(w, 48f) else w, if (hugH) 48f else h, fills = listOf(Fill(bg ?: 0xFFE6E0E9)), cornerRadius = radius, fillW = fillW, fillH = fillH)
            }
            tag == "EditText" || tag.endsWith("TextInputEditText") || tag.endsWith("TextInputLayout") -> {
                out += Node(
                    id, NodeType.FRAME, label, parent, 0f, 0f, w, 56f, cornerRadius = 4f,
                    strokes = listOf(StrokeStyle(0xFF79747E, 1f, align = 1)),
                    layout = AutoLayout(LayoutDirection.HORIZONTAL, 16f, 16f, 0f, LayoutAlign.CENTER, hug = false), fillW = fillW,
                )
                val hint = (el.a("hint") ?: el.children.firstNotNullOfOrNull { it.a("hint") } ?: text ?: "").let { t -> if (t.startsWith("@")) t.substringAfterLast('/').replace('_', ' ') else t }
                out += Node(newId(), NodeType.TEXT, "Value", id, 0f, 0f, w - 32f, 22f, text = hint, fontSize = 16f, font = FontKind.ROBOTO, fills = listOf(Fill(0xFF49454F)), fillW = true)
            }
            tag == "View" || tag == "Space" || tag.endsWith("Divider") -> {
                out += Node(id, NodeType.RECT, label, parent, 0f, 0f, w, if (tag.endsWith("Divider")) 1f else h, fills = listOfNotNull((bg ?: if (tag.endsWith("Divider")) 0xFFCAC4D0 else null)?.let { Fill(it) }), cornerRadius = radius, fillW = fillW, fillH = fillH)
            }
            tag.contains("Switch") || tag == "CheckBox" || tag == "RadioButton" -> {
                out += Node(id, NodeType.FRAME, label, parent, 0f, 0f, w, 48f, layout = AutoLayout(LayoutDirection.HORIZONTAL, 16f, 0f, 0f, LayoutAlign.CENTER, hug = !fillW, hugW = !fillW, hugH = true), fillW = fillW)
                val on = el.a("checked") == "true"
                if (tag.contains("Switch")) {
                    if (text != null) out += Node(newId(), NodeType.TEXT, "Label", id, 0f, 0f, 200f, 22f, text = text, fontSize = 16f, font = FontKind.ROBOTO, fills = listOf(Fill(0xFF1D1B20)), fillW = fillW, autoWidth = !fillW)
                    val sw = newId()
                    out += Node(sw, NodeType.FRAME, "Switch", id, 0f, 0f, 52f, 32f, fills = listOf(Fill(if (on) 0xFF6750A4 else 0xFFE6E0E9)), cornerRadius = 16f, strokes = if (on) emptyList() else listOf(StrokeStyle(0xFF79747E, 2f, align = 1)))
                    out += Node(newId(), NodeType.ELLIPSE, "Handle", sw, if (on) 24f else 8f, if (on) 4f else 8f, if (on) 24f else 16f, if (on) 24f else 16f, fills = listOf(Fill(if (on) 0xFFFFFFFF else 0xFF79747E)))
                } else {
                    val round = tag == "RadioButton"
                    out += Node(newId(), if (round) NodeType.ELLIPSE else NodeType.RECT, "Box", id, 0f, 0f, 18f, 18f, cornerRadius = if (round) 0f else 2f,
                        fills = if (on) listOf(Fill(0xFF6750A4)) else emptyList(), strokes = if (on) emptyList() else listOf(StrokeStyle(0xFF49454F, 2f, align = 1)))
                    if (text != null) out += Node(newId(), NodeType.TEXT, "Label", id, 0f, 0f, 200f, 22f, text = text, fontSize = 16f, font = FontKind.ROBOTO, fills = listOf(Fill(0xFF1D1B20)), autoWidth = true)
                }
            }
            else -> {
                // Containers: LinearLayout stacks; the others (Frame / Constraint / Relative / Card / ScrollView…) are
                // laid out top to bottom too, which keeps every child visible and editable
                val vertical = tag != "LinearLayout" || el.a("orientation") != "horizontal"
                val (gh, gv) = gravityAlign(el.a("gravity"))
                val isCard = tag.contains("Card")
                val innerW = (if (fillW || hugW) availW else w) - pl * 2
                out += Node(
                    id, NodeType.FRAME, label, parent, 0f, 0f, if (fillW || !hugW) w else 10f, h,
                    fills = listOfNotNull((bg ?: if (isCard) 0xFFF7F2FA else null)?.let { Fill(it) }),
                    cornerRadius = if (isCard && radius == 0f) 12f else radius,
                    layout = AutoLayout(
                        if (vertical) LayoutDirection.VERTICAL else LayoutDirection.HORIZONTAL,
                        0f, pl, pt, if (vertical) gh else gv, hug = false, justify = if (vertical) gv else gh,
                        hugW = hugW && !fillW, hugH = hugH,
                    ),
                    fillW = fillW && parent != null, fillH = fillH && parent != null,
                )
                el.children.filter { it.tag != "include" && it.tag != "merge" && !it.tag.startsWith("#") }.forEach { c ->
                    build(c, id, vertical, innerW)
                }
            }
        }
        return id
    }

    val rid = build(rootEl, null, null, screenW)
    // The root of a layout is the screen: match_parent gives it a phone's size
    val list = out.map {
        if (it.id != rid) it
        else it.copy(name = name, w = if (it.fillW || it.w <= 10f) screenW else it.w, h = if (rootEl.a("layout_height") == "match_parent") 917f else it.h, fillW = false, fillH = false)
    }
    val laid = list.normalized()
    val r = laid.first { it.id == rid }
    return XmlLayoutResult(laid, r.w, r.h)
}
