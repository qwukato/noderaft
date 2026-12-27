// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/*
 * Plain-text logic of the code editor (no UI): smart typing, indenting, snippets, search and
 * applying CSS back to a layer. Kept apart so it can be unit-tested.
 */

private val VOID_TAGS = setOf("area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "source", "track", "wbr")

private fun lineStart(t: String, i: Int) = if (i <= 0) 0 else t.lastIndexOf('\n', i - 1) + 1
private fun indentOf(t: String, i: Int): String {
    val s = lineStart(t, i)
    var e = s
    while (e < t.length && (t[e] == ' ' || t[e] == '\t')) e++
    return t.substring(s, e)
}

/**
 * Smart typing, applied to what the keyboard just did ([old] → [new]):
 * Enter keeps the indent (one step deeper after `{` or an opening tag, and splits `{|}` / `<a>|</a>` onto
 * their own lines); typing `>` that ends an opening tag adds its closing tag; `}` steps back out.
 */
fun smartEdit(old: TextFieldValue, new: TextFieldValue, html: Boolean): TextFieldValue {
    val o = old.text
    val n = new.text
    if (n.length != o.length + 1 || !new.selection.collapsed) return new
    val at = new.selection.start - 1
    if (at < 0 || n.substring(0, at) + n.substring(at + 1) != o) return new
    val ch = n[at]
    when (ch) {
        '\n' -> {
            val before = n.substring(0, at)
            val ind = indentOf(n, at)
            val prev = before.trimEnd()
            val opens = prev.endsWith("{") || (html && Regex("<([a-zA-Z][\\w-]*)(\\s[^<>]*)?>$").find(prev)?.let { m ->
                m.groupValues[1].lowercase() !in VOID_TAGS && !m.value.endsWith("/>")
            } == true)
            val after = n.substring(at + 1)
            val closesNext = after.startsWith("}") || after.startsWith("</")
            val inner = if (opens) "$ind  " else ind
            val insert = if (opens && closesNext) "$inner\n$ind" else inner
            val t = n.substring(0, at + 1) + insert + after
            return TextFieldValue(t, TextRange(at + 1 + inner.length))
        }
        '>' -> {
            if (!html) return new
            val before = n.substring(0, at + 1)
            val m = Regex("<([a-zA-Z][\\w-]*)(\\s[^<>]*)?>$").find(before) ?: return new
            val tag = m.groupValues[1]
            if (tag.lowercase() in VOID_TAGS || before.endsWith("/>")) return new
            val close = "</$tag>"
            if (n.substring(at + 1).startsWith(close)) return new
            return TextFieldValue(n.substring(0, at + 1) + close + n.substring(at + 1), TextRange(at + 1))
        }
        '}' -> {
            // A lone "}" on an indented line steps back one level
            val s = lineStart(n, at)
            val lead = n.substring(s, at)
            if (lead.isNotEmpty() && lead.isBlank() && lead.length >= 2) {
                val t = n.substring(0, s) + lead.dropLast(2) + n.substring(at)
                return TextFieldValue(t, TextRange(at - 1))
            }
        }
    }
    return new
}

/** Indents (or with [out], outdents) every line the selection touches; with no selection inserts two spaces. */
fun indentLines(v: TextFieldValue, out: Boolean): TextFieldValue {
    val t = v.text
    val a = minOf(v.selection.start, v.selection.end)
    val b = maxOf(v.selection.start, v.selection.end)
    if (!out && a == b) return insertText(v, "  ")
    val s = lineStart(t, a)
    val lines = t.substring(s, b).split('\n')
    var deltaFirst = 0
    var delta = 0
    val changed = lines.mapIndexed { i, l ->
        val r = if (out) { val k = l.takeWhile { it == ' ' }.length.coerceAtMost(2); l.substring(k).also { if (i == 0) deltaFirst = -k; delta -= k } }
        else ("  " + l).also { if (i == 0) deltaFirst = 2; delta += 2 }
        r
    }.joinToString("\n")
    val nt = t.substring(0, s) + changed + t.substring(b)
    val na = (a + deltaFirst).coerceAtLeast(s)
    return TextFieldValue(nt, if (a == b) TextRange(na) else TextRange(na, b + delta))
}

/** Replaces the selection with [s]; a `|` in [s] marks where the cursor goes. Lines after the first get the current indent. */
fun insertText(v: TextFieldValue, s: String): TextFieldValue {
    val t = v.text
    val a = minOf(v.selection.start, v.selection.end)
    val b = maxOf(v.selection.start, v.selection.end)
    val ind = indentOf(t, a)
    val body = s.replace("\n", "\n$ind")
    val caret = body.indexOf('|')
    val clean = if (caret >= 0) body.removeRange(caret, caret + 1) else body
    val nt = t.substring(0, a) + clean + t.substring(b)
    return TextFieldValue(nt, TextRange(a + if (caret >= 0) caret else clean.length))
}

/** Next match of [query] after the cursor (wrapping round), case-insensitive; null if none. */
fun findNext(v: TextFieldValue, query: String, backwards: Boolean = false): TextRange? {
    if (query.isEmpty()) return null
    val t = v.text
    val a = minOf(v.selection.start, v.selection.end)
    val b = maxOf(v.selection.start, v.selection.end)
    val i = if (backwards) {
        (if (a > 0) t.lastIndexOf(query, a - 1, ignoreCase = true) else -1).takeIf { it >= 0 } ?: t.lastIndexOf(query, ignoreCase = true)
    } else t.indexOf(query, b, ignoreCase = true).takeIf { it >= 0 } ?: t.indexOf(query, ignoreCase = true)
    return if (i < 0) null else TextRange(i, i + query.length)
}

fun countMatches(t: String, q: String): Int {
    if (q.isEmpty()) return 0
    var c = 0
    var i = t.indexOf(q, ignoreCase = true)
    while (i >= 0) { c++; i = t.indexOf(q, i + q.length, ignoreCase = true) }
    return c
}

/** Ready-made pieces for the snippet menu: label → code (`|` = cursor). */
fun codeSnippets(html: Boolean): List<Pair<String, String>> = if (html) listOf(
    "Button" to "<button class=\"btn\">|Button</button>",
    "Link" to "<a href=\"#\">|Link</a>",
    "Heading" to "<h2>|Title</h2>",
    "Paragraph" to "<p>|Text</p>",
    "Image" to "<img src=\"|\" alt=\"\">",
    "Row (flex)" to "<div style=\"display: flex; gap: 12px; align-items: center\">\n  |\n</div>",
    "Column (flex)" to "<div style=\"display: flex; flex-direction: column; gap: 12px\">\n  |\n</div>",
    "Centre" to "<div style=\"display: grid; place-items: center\">\n  |\n</div>",
    "Input" to "<input type=\"text\" placeholder=\"|Type here\">",
    "Hover style" to ".btn:hover { filter: brightness(1.08); }\n.btn:active { transform: scale(.97); }|",
    "Smooth motion" to "transition: all .25s cubic-bezier(.2, 0, 0, 1);|",
    "Phone layout" to "@media (max-width: 600px) {\n  |\n}",
    "Script" to "<script>\n  |\n</script>",
) else listOf(
    "Flex row" to "display: flex;\ngap: 12px;\nalign-items: center;|",
    "Flex column" to "display: flex;\nflex-direction: column;\ngap: 12px;|",
    "Centre" to "display: grid;\nplace-items: center;|",
    "Rounded" to "border-radius: |16px;",
    "Shadow" to "box-shadow: 0 4px 16px rgba(0, 0, 0, 0.12);|",
    "Smooth motion" to "transition: all .25s cubic-bezier(.2, 0, 0, 1);|",
    "Opacity" to "opacity: |0.8;",
)

/** One CSS declaration list → pairs, comments dropped. */
fun parseCssDecls(css: String): List<Pair<String, String>> =
    css.replace(Regex("/\\*[\\s\\S]*?\\*/"), "").split(';', '\n').mapNotNull { d ->
        val i = d.indexOf(':')
        if (i <= 0) null else d.substring(0, i).trim().lowercase() to d.substring(i + 1).trim()
    }.filter { it.first.isNotEmpty() && it.second.isNotEmpty() && Regex("[a-z-]+").matches(it.first) }

private fun cssPx(v: String): Float? = Regex("^(-?\\d*\\.?\\d+)(px)?$").find(v.trim())?.groupValues?.get(1)?.toFloatOrNull()

class CssApplyResult(val applied: List<String>, val ignored: List<String>)

/**
 * Applies a hand-edited CSS snippet back to the layer: only declarations that differ from what the layer
 * already generates are applied, so untouched lines never disturb it. Unknown ones are reported, not guessed.
 */
fun EditorState.applyCss(id: String, css: String): CssApplyResult = oneStep { cssOnto(id, css) }
private fun EditorState.cssOnto(id: String, css: String): CssApplyResult {
    val n0 = nodeMap[id] ?: return CssApplyResult(emptyList(), emptyList())
    val before = parseCssDecls(n0.cssSnippet()).toMap()
    val text = n0.type == app.maket.model.NodeType.TEXT
    val applied = mutableListOf<String>()
    val ignored = mutableListOf<String>()
    var n = n0
    var w: Float? = null
    var h: Float? = null
    fun lay() = n.layout ?: app.maket.model.AutoLayout()
    for ((k, v) in parseCssDecls(css)) {
        if (before[k] == v) continue
        val ok: Boolean = when (k) {
            "width" -> cssPx(v)?.takeIf { it > 0f }?.let { w = it; true } ?: false
            "height" -> cssPx(v)?.takeIf { it > 0f }?.let { h = it; true } ?: false
            "opacity" -> (v.removeSuffix("%").toFloatOrNull()?.let { if (v.endsWith("%")) it / 100f else it })?.let { n = n.copy(opacity = it.coerceIn(0f, 1f)); true } ?: false
            "border-radius" -> {
                val parts = v.split(Regex("\\s+")).map { cssPx(it) }
                when {
                    v.trim() == "50%" -> n.type == app.maket.model.NodeType.ELLIPSE
                    parts.size == 1 && parts[0] != null -> { n = n.copy(cornerRadius = parts[0]!!.coerceAtLeast(0f), cornerRadii = emptyList()); true }
                    parts.size == 4 && parts.all { it != null } -> { n = n.copy(cornerRadii = parts.map { it!!.coerceAtLeast(0f) }); true }
                    else -> false
                }
            }
            "background", "background-color" -> if (text) false else parseColor(v)?.let { c -> n = n.copy(fills = listOf(app.maket.model.Fill(color = c))); true } ?: false
            "color" -> if (!text) false else parseColor(v)?.let { c -> n = n.copy(fills = listOf(app.maket.model.Fill(color = c))); true } ?: false
            "font-size" -> if (!text) false else cssPx(v)?.takeIf { it > 0f }?.let { n = n.copy(fontSize = it); true } ?: false
            "font-weight" -> if (!text) false else (when (v) { "bold" -> 700; "normal" -> 400; else -> v.toIntOrNull() })?.let { n = n.copy(fontWeight = it.coerceIn(100, 900)); true } ?: false
            "font-style" -> if (!text) false else { n = n.copy(italic = v == "italic"); true }
            "letter-spacing" -> if (!text) false else (if (v == "normal") 0f else cssPx(v))?.let { n = n.copy(letterSpacing = it); true } ?: false
            "line-height" -> if (!text) false else (if (v == "normal") 0f else cssPx(v))?.let { n = n.copy(lineHeight = it.coerceAtLeast(0f)); true } ?: false
            "text-align" -> if (!text) false else when (v) {
                "left", "start" -> { n = n.copy(textAlign = app.maket.model.TextAlignment.LEFT); true }
                "center" -> { n = n.copy(textAlign = app.maket.model.TextAlignment.CENTER); true }
                "right", "end" -> { n = n.copy(textAlign = app.maket.model.TextAlignment.RIGHT); true }
                else -> false
            }
            "transform" -> Regex("^rotate\\((-?\\d*\\.?\\d+)deg\\)$").find(v)?.let { n = n.copy(rotation = it.groupValues[1].toFloat()); true }
                ?: if (v == "none") { n = n.copy(rotation = 0f); true } else false
            "gap" -> if (n.type != app.maket.model.NodeType.FRAME) false else cssPx(v)?.let { n = n.copy(layout = lay().copy(gap = it.coerceAtLeast(0f))); true } ?: false
            "padding" -> {
                val p = v.split(Regex("\\s+")).map { cssPx(it) }
                if (n.type != app.maket.model.NodeType.FRAME || p.any { it == null } || p.size !in 1..2) false
                else { n = n.copy(layout = lay().copy(paddingV = p[0]!!, paddingH = p.getOrNull(1) ?: p[0]!!)); true }
            }
            "flex-direction" -> if (n.type != app.maket.model.NodeType.FRAME) false else when (v) {
                "row" -> { n = n.copy(layout = lay().copy(direction = app.maket.model.LayoutDirection.HORIZONTAL)); true }
                "column" -> { n = n.copy(layout = lay().copy(direction = app.maket.model.LayoutDirection.VERTICAL)); true }
                else -> false
            }
            "align-items" -> if (n.layout == null) false else when (v) {
                "flex-start", "start" -> { n = n.copy(layout = lay().copy(align = app.maket.model.LayoutAlign.START)); true }
                "center" -> { n = n.copy(layout = lay().copy(align = app.maket.model.LayoutAlign.CENTER)); true }
                "flex-end", "end" -> { n = n.copy(layout = lay().copy(align = app.maket.model.LayoutAlign.END)); true }
                else -> false
            }
            "display" -> when {
                v == "flex" && n.type == app.maket.model.NodeType.FRAME -> { if (n.layout == null) n = n.copy(layout = app.maket.model.AutoLayout()); true }
                v == "block" && n.layout != null -> { n = n.copy(layout = null); true }
                else -> false
            }
            else -> false
        }
        if (ok) applied += k else ignored += k
    }
    if (n != n0) {
        val done = n
        updateNode(id, "css-$id") { done }
    }
    if (w != null || h != null) {
        if (selection == setOf(id)) {
            if (text && w != null) updateNode(id, "css-$id") { it.copy(autoWidth = false) }
            setGeometry(w = w, h = h)
        } else updateNode(id, "css-$id") { it.copy(w = w ?: it.w, h = h ?: it.h, autoWidth = if (w != null) false else it.autoWidth) }
    }
    return CssApplyResult(applied, ignored)
}
