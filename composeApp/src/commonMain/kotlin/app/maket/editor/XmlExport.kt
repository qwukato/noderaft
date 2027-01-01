// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import app.maket.model.FillType
import app.maket.model.LayoutAlign
import app.maket.model.LayoutDirection
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.TextAlignment

/**
 * Android layout XML for a frame (or any layer): auto layout → LinearLayout (orientation, gravity, padding, spacing as
 * margins), free placement → FrameLayout with margins, texts → TextView, photos → ImageView, shapes → View. Fill →
 * match_parent / weight, Hug → wrap_content, everything else in dp. Corners, strokes and gradients need drawables;
 * those are listed as comments so nothing is silently lost.
 */
fun EditorState.xmlLayoutFor(rootId: String): String = atRest {
    // (code has no word for a live copy: what it shows is written out)
    val nodes = this.nodes.withLiveUnrolled(document.pages).placedByHand(shared = true)
    val map = if (nodes === this.nodes) nodeMap else nodes.associateBy { it.id }
    val root = map[rootId] ?: return ""
    val kids = if (nodes === this.nodes) tree else buildTree(nodes)
    val sb = StringBuilder()
    sb.appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
    sb.appendLine("<!-- Made in Noderaft — ${root.name.replace("--", "—")} -->")
    fun dp(v: Float) = if (v == v.toInt().toFloat()) "${v.toInt()}dp" else "${(v * 10f).toInt() / 10f}dp"
    fun col(c: Long) = "#" + c.toULong().toString(16).padStart(8, '0').uppercase()
    fun esc(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;").replace("\n", "\\n")
    fun gravity(a: LayoutAlign, vertical: Boolean, j: LayoutAlign): String {
        fun h(x: LayoutAlign) = when (x) { LayoutAlign.CENTER -> "center_horizontal"; LayoutAlign.END -> "end"; else -> "start" }
        fun v(x: LayoutAlign) = when (x) { LayoutAlign.CENTER -> "center_vertical"; LayoutAlign.END -> "bottom"; else -> "top" }
        return if (vertical) "${h(a)}|${v(j)}" else "${v(a)}|${h(j)}"
    }
    fun write(n: Node, depth: Int, parent: Node?) {
        if (!n.visible) return
        val ind = "    ".repeat(depth)
        val pl = parent?.layout?.takeIf { it.direction != LayoutDirection.NONE }
        val inRow = pl?.direction == LayoutDirection.HORIZONTAL
        val w = when {
            n.fillW && inRow -> "0dp"
            n.fillW -> "match_parent"
            n.type == NodeType.TEXT && n.autoWidth -> "wrap_content"
            n.layout?.hugsW == true -> "wrap_content"
            else -> dp(n.w)
        }
        val h = when {
            n.fillH && pl?.direction == LayoutDirection.VERTICAL -> "0dp"
            n.fillH -> "match_parent"
            n.type == NodeType.TEXT -> "wrap_content"
            n.layout?.hugsH == true -> "wrap_content"
            else -> dp(n.h)
        }
        val attrs = mutableListOf("android:layout_width=\"$w\"", "android:layout_height=\"$h\"")
        if (parent == null) attrs.add(0, "xmlns:android=\"http://schemas.android.com/apk/res/android\"")
        if ((n.fillW && inRow) || (n.fillH && pl?.direction == LayoutDirection.VERTICAL)) attrs += "android:layout_weight=\"1\""
        // Free placement inside a FrameLayout: margins from the parent's corner
        if (parent != null && pl == null) {
            if (n.x - parent.x != 0f) attrs += "android:layout_marginStart=\"${dp(n.x - parent.x)}\""
            if (n.y - parent.y != 0f) attrs += "android:layout_marginTop=\"${dp(n.y - parent.y)}\""
        }
        // Auto layout spacing: a margin before every child but the first
        if (pl != null && pl.gap > 0f && kids[parent!!.id].orEmpty().filter { it.visible && !it.absolute }.firstOrNull()?.id != n.id)
            attrs += if (inRow) "android:layout_marginStart=\"${dp(pl.gap)}\"" else "android:layout_marginTop=\"${dp(pl.gap)}\""
        if (n.opacity < 1f) attrs += "android:alpha=\"${n.opacity}\""
        if (n.rotation != 0f) attrs += "android:rotation=\"${n.rotation}\""
        val fill = n.fills.firstOrNull { it.visible }
        val notes = mutableListOf<String>()
        if (fill != null && n.type != NodeType.TEXT && n.type != NodeType.IMAGE) {
            if (fill.type == FillType.SOLID) attrs += "android:background=\"${col(fill.color)}\""
            else notes += "gradient fill: needs a <gradient> drawable"
        }
        if (n.cornerRadius > 0f && n.type != NodeType.TEXT) notes += "corner radius ${dp(n.cornerRadius)}: use a shape drawable or MaterialCardView"
        n.strokes.firstOrNull { it.visible }?.let { notes += "stroke ${dp(it.width)} ${col(it.color)}" }
        if (notes.isNotEmpty()) sb.appendLine("$ind<!-- ${notes.joinToString("; ")} -->")
        val children = kids[n.id].orEmpty().filter { it.visible }
        when {
            n.type == NodeType.TEXT -> {
                attrs += "android:text=\"${esc(n.text)}\""
                attrs += "android:textSize=\"${n.fontSize.toInt()}sp\""
                fill?.let { attrs += "android:textColor=\"${col(it.color)}\"" }
                if (n.fontWeight >= 600) attrs += "android:textStyle=\"bold\""
                when (n.textAlign) { TextAlignment.CENTER -> attrs += "android:gravity=\"center_horizontal\""; TextAlignment.RIGHT -> attrs += "android:gravity=\"end\""; else -> {} }
                if (n.letterSpacing != 0f && n.fontSize > 0f) attrs += "android:letterSpacing=\"${n.letterSpacing / n.fontSize}\""
                sb.appendLine("$ind<TextView")
                attrs.forEach { sb.appendLine("$ind    $it") }
                sb.appendLine("$ind    />")
            }
            n.type == NodeType.IMAGE -> {
                attrs += "android:scaleType=\"centerCrop\""
                attrs += "android:contentDescription=\"${esc(n.name)}\""
                sb.appendLine("$ind<ImageView")
                attrs.forEach { sb.appendLine("$ind    $it") }
                sb.appendLine("$ind    />")
            }
            children.isEmpty() && n.type != NodeType.FRAME -> {
                sb.appendLine("$ind<View")
                attrs.forEach { sb.appendLine("$ind    $it") }
                sb.appendLine("$ind    />")
            }
            else -> {
                val lay = n.layout?.takeIf { it.direction != LayoutDirection.NONE }
                val tag = if (lay != null) "LinearLayout" else "FrameLayout"
                if (lay != null) {
                    val vertical = lay.direction == LayoutDirection.VERTICAL
                    attrs += "android:orientation=\"${if (vertical) "vertical" else "horizontal"}\""
                    attrs += "android:gravity=\"${gravity(lay.align, vertical, lay.justify)}\""
                    if (lay.padX > 0f) { attrs += "android:paddingStart=\"${dp(lay.paddingH)}\""; attrs += "android:paddingEnd=\"${dp(lay.padX - lay.paddingH)}\"" }
                    if (lay.padY > 0f) { attrs += "android:paddingTop=\"${dp(lay.paddingV)}\""; attrs += "android:paddingBottom=\"${dp(lay.padY - lay.paddingV)}\"" }
                }
                if (n.clip) attrs += "android:clipChildren=\"true\""
                sb.appendLine("$ind<$tag")
                attrs.forEach { sb.appendLine("$ind    $it") }
                sb.appendLine("$ind    >")
                children.forEach { write(it, depth + 1, n) }
                sb.appendLine("$ind</$tag>")
            }
        }
    }
    write(root, 0, null)
    return sb.toString()
}
