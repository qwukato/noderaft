// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.foundation.background
import app.maket.ui.components.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import app.maket.ui.components.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.FillType
import app.maket.model.FontKind
import app.maket.model.LayerBlend
import app.maket.model.LayoutAlign
import app.maket.model.LayoutDirection
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.TextAlignment
import app.maket.model.bounds
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.model.allEffects
import app.maket.ui.tr

/*
 * Dev mode: CSS for any layer, and a frame as a real, responsive HTML page —
 * auto layout becomes flexbox, constraints become CSS positioning, and with "Adaptive" on
 * everything else stretches with the screen width.
 */

private fun px(v: Float) = "${fmt(v)}px"

private fun cssColor(c: Long): String {
    val a = ((c ushr 24) and 0xFF) / 255f
    val r = (c shr 16) and 0xFF
    val g = (c shr 8) and 0xFF
    val b = c and 0xFF
    return if (a >= 0.999f) "#" + listOf(r, g, b).joinToString("") { it.toString(16).padStart(2, '0') }.uppercase()
    else "rgba($r, $g, $b, ${fmt(a)})"
}

private fun cssPaint(f: Fill): String = when (f.type) {
    FillType.SOLID -> cssColor(f.color)
    FillType.LINEAR -> "linear-gradient(${fmt(f.angle + 90f)}deg, ${f.stops.joinToString(", ") { "${cssColor(it.color)} ${fmt(it.pos * 100f)}%" }})"
    FillType.RADIAL -> "radial-gradient(circle at ${fmt((f.from?.x ?: 0.5f) * 100f)}% ${fmt((f.from?.y ?: 0.5f) * 100f)}%, ${f.stops.joinToString(", ") { "${cssColor(it.color)} ${fmt(it.pos * 100f)}%" }})"
    FillType.ANGULAR -> "conic-gradient(from 90deg at ${fmt((f.from?.x ?: 0.5f) * 100f)}% ${fmt((f.from?.y ?: 0.5f) * 100f)}%, ${f.stops.joinToString(", ") { "${cssColor(it.color)} ${fmt(it.pos * 100f)}%" }})"
    FillType.IMAGE -> cssColor(0xFFD9D9D9)
    FillType.STAR -> "radial-gradient(circle at ${fmt((f.from?.x ?: 0.5f) * 100f)}% ${fmt((f.from?.y ?: 0.5f) * 100f)}%, ${f.stops.joinToString(", ") { "${cssColor(it.color)} ${fmt(it.pos * 100f)}%" }}) /* star gradient */"
}

private fun fontStack(n: Node): String {
    val custom = n.fontFamily
    val generic = when (n.font) {
        FontKind.SERIF -> "Georgia, serif"
        FontKind.MONO -> "'Roboto Mono', monospace"
        FontKind.CURSIVE -> "cursive"
        FontKind.ROBOTO -> "Roboto, system-ui, sans-serif"
        else -> "system-ui, -apple-system, Roboto, sans-serif"
    }
    return if (custom != null) "'$custom', $generic" else generic
}

/** The look of a layer in CSS (no position). */
fun Node.cssLook(): List<Pair<String, String>> {
    val out = mutableListOf<Pair<String, String>>()
    val fills = fills.filter { it.visible }
    if (type == NodeType.TEXT) {
        out += "font-family" to fontStack(this)
        out += "font-size" to px(fontSize)
        out += "font-weight" to "$fontWeight"
        if (italic) out += "font-style" to "italic"
        if (lineHeight > 0f) out += "line-height" to px(lineHeight)
        if (letterSpacing != 0f) out += "letter-spacing" to px(letterSpacing)
        if (textAlign != TextAlignment.LEFT) out += "text-align" to textAlign.name.lowercase()
        val deco = listOfNotNull("underline".takeIf { textDecoration and 1 != 0 }, "line-through".takeIf { textDecoration and 2 != 0 })
        if (deco.isNotEmpty()) out += "text-decoration" to deco.joinToString(" ")
        when (textCase) { 1 -> out += "text-transform" to "uppercase"; 2 -> out += "text-transform" to "lowercase"; 3 -> out += "text-transform" to "capitalize" }
        out += "white-space" to if (autoWidth) "pre" else "pre-wrap"
        val f = fills.lastOrNull()
        if (f != null && f.type != FillType.SOLID) {
            // Gradient type: painted through the letters
            out += "background" to cssPaint(f)
            out += "-webkit-background-clip" to "text"
            out += "background-clip" to "text"
            out += "color" to "transparent"
        } else if (f != null) out += "color" to cssColor(f.color)
    } else if (fills.isNotEmpty() && type != NodeType.IMAGE) {
        out += "background" to fills.asReversed().joinToString(", ") { cssPaint(it).let { p -> if (it.type == FillType.SOLID && fills.size > 1) "linear-gradient($p, $p)" else p } }
    }
    when (type) {
        NodeType.ELLIPSE -> out += "border-radius" to "50%"
        NodeType.RECT, NodeType.FRAME, NodeType.IMAGE -> {
            if (cornerRadii.size == 4 && cornerRadii.any { it >= 0f }) out += "border-radius" to cornerRadii.joinToString(" ") { px(if (it >= 0f) it else cornerRadius) }
            else if (cornerRadius > 0f) out += "border-radius" to px(cornerRadius.coerceAtMost(minOf(w, h) / 2f))
        }
        else -> {}
    }
    strokes.lastOrNull { it.visible && it.width > 0f }?.takeIf { type != NodeType.TEXT }?.let { s ->
        val style = if (s.dash > 0f) "dashed" else "solid"
        if (s.sides.size == 4) {
            for ((i, side) in listOf("top", "right", "bottom", "left").withIndex()) if (s.sides[i] > 0f) out += "border-$side" to "${px(s.sides[i])} $style ${cssColor(s.color)}"
            out += "box-sizing" to "border-box"
        } else when (s.align) {
            1 -> { out += "box-shadow" to "inset 0 0 0 ${px(s.width)} ${cssColor(s.color)}" }
            2 -> { out += "outline" to "${px(s.width)} $style ${cssColor(s.color)}" }
            else -> { out += "border" to "${px(s.width)} $style ${cssColor(s.color)}"; out += "box-sizing" to "border-box" }
        }
    }
    val fx = allEffects().filter { it.visible }
    val shadows = fx.filter { it.type == EffectType.DROP_SHADOW || it.type == EffectType.INNER_SHADOW }
    if (shadows.isNotEmpty()) {
        val v = shadows.joinToString(", ") { e ->
            (if (e.type == EffectType.INNER_SHADOW) "inset " else "") + "${px(e.x)} ${px(e.y)} ${px(e.blur)} ${px(e.spread)} ${cssColor(e.color)}"
        }
        if (type == NodeType.TEXT) out += "text-shadow" to shadows.first().let { "${px(it.x)} ${px(it.y)} ${px(it.blur)} ${cssColor(it.color)}" }
        else out += "box-shadow" to v
    }
    fx.firstOrNull { it.type == EffectType.LAYER_BLUR }?.let { out += "filter" to "blur(${px(it.blur / 2f)})" }
    (fx.firstOrNull { it.type == EffectType.BACKGROUND_BLUR } ?: fx.firstOrNull { it.type == EffectType.GLASS })?.let { out += "backdrop-filter" to "blur(${px(it.blur / 2f)})" }
    if (opacity < 0.999f) out += "opacity" to fmt(opacity)
    if (blend != LayerBlend.NORMAL) out += "mix-blend-mode" to blend.name.lowercase().replace('_', '-')
    if (cornerSmoothing > 0f && cornerRadius > 0f) out += "corner-shape" to "superellipse(${fmt(1f + cornerSmoothing)})"
    val turned = tiltX != 0f || tiltY != 0f
    if (turned || rotation != 0f) out += "transform" to listOfNotNull(
        if (turned && camera > 0f) "perspective(${px(camera)})" else null, if (tiltX != 0f) "rotateX(${fmt(tiltX)}deg)" else null, if (tiltY != 0f) "rotateY(${fmt(tiltY)}deg)" else null,
        if (rotation != 0f) "rotate(${fmt(rotation)}deg)" else null,
    ).joinToString(" ")
    if (clip && type == NodeType.FRAME) out += "overflow" to "hidden"
    // Several box-shadows (inside stroke + shadows) become one declaration
    val shadowsAll = out.filter { it.first == "box-shadow" }.joinToString(", ") { it.second }
    return out.filter { it.first != "box-shadow" } + if (shadowsAll.isNotEmpty()) listOf("box-shadow" to shadowsAll) else emptyList()
}

/** Where the children stand along the way they go (nothing said: at its beginning). */
private fun app.maket.model.AutoLayout.cssJustify(): String? = if (spaceBetween) "space-between" else when (justify) { LayoutAlign.START -> null; LayoutAlign.CENTER -> "center"; LayoutAlign.END -> "flex-end" }

/** "16px 24px", or all four when they differ. */
private fun app.maket.model.AutoLayout.cssPadding(): String =
    if (paddingR == null && paddingB == null) "${px(paddingV)} ${px(paddingH)}" else "${px(paddingV)} ${px(padX - paddingH)} ${px(padY - paddingV)} ${px(paddingH)}"

/** A text for a page, its stretches with looks of their own in spans. */
private fun Node.htmlText(): String {
    if (spans.isEmpty()) return htmlEscape(text)
    val cuts = (spans.flatMap { listOf(it.start, it.end) } + 0 + text.length).filter { it in 0..text.length }.distinct().sorted()
    return cuts.zipWithNext().joinToString("") { (a, b) ->
        val on = spans.filter { it.start <= a && it.end >= b }
        val css = buildList {
            on.lastOrNull { it.weight != null }?.let { add("font-weight: ${it.weight}") }
            on.lastOrNull { it.italic != null }?.let { add("font-style: ${if (it.italic == true) "italic" else "normal"}") }
            on.lastOrNull { it.size != null }?.let { add("font-size: ${px(it.size!!)}") }
            on.lastOrNull { it.color != null }?.let { add("color: ${cssColor(it.color!!)}") }
            on.lastOrNull { it.family != null }?.let { add("font-family: '${it.family}'") }
            on.lastOrNull { it.decoration != null }?.let { add("text-decoration: ${listOfNotNull("underline".takeIf { _ -> it.decoration!! and 1 != 0 }, "line-through".takeIf { _ -> it.decoration!! and 2 != 0 }).joinToString(" ").ifEmpty { "none" }}") }
        }
        val t = htmlEscape(text.substring(a, b))
        if (css.isEmpty()) t else "<span style=\"${css.joinToString("; ")}\">$t</span>"
    }
}

/** The CSS shown in dev mode for one layer: size and look. */
fun Node.cssSnippet(): String {
    val sz = buildList {
        add("width" to px(w))
        if (type != NodeType.TEXT || !autoWidth) add("height" to px(h))
        layout?.takeIf { it.direction != LayoutDirection.NONE }?.let { l ->
            add("display" to "flex")
            add("flex-direction" to if (l.direction == LayoutDirection.HORIZONTAL) "row" else "column")
            if (l.wraps) add("flex-wrap" to "wrap")
            add("gap" to if (l.wraps && l.crossGap != null) "${px(l.crossGap)} ${px(l.gap)}" else px(l.gap))
            add("padding" to l.cssPadding())
            add("align-items" to when (l.align) { LayoutAlign.START -> "flex-start"; LayoutAlign.CENTER -> "center"; LayoutAlign.END -> "flex-end" })
            l.cssJustify()?.let { add("justify-content" to it) }
        }
    }
    return (sz + cssLook()).joinToString("\n") { "${it.first}: ${it.second};" }
}

/**
 * A frame as a standalone responsive page. Auto layout → flexbox; other children are placed by their
 * constraints; with [adaptive], layers pinned to the left (the default) stretch and move with the width instead.
 */
fun EditorState.htmlFor(rootId: String, adaptive: Boolean, viewportWidth: Int? = null, inlineImages: Boolean = true): String {
    // (code has no word for a live copy: what it shows is written out)
    val nodes = this.nodes.withLiveUnrolled(document.pages)
    val map = if (nodes === this.nodes) nodeMap else nodes.associateBy { it.id }
    val root = map[rootId] ?: return ""
    val tree = if (nodes === this.nodes) tree else buildTree(nodes)
    val css = StringBuilder()
    val body = StringBuilder()
    val used = mutableMapOf<String, Int>()
    val taken = HashSet<String>()
    // Readable class names from the layer names: "Sign in button" → .sign-in-button
    fun cls(n: Node): String {
        val base = cssClassName(n.name).ifEmpty { n.type.name.lowercase() }
        // (a second "Title" isn't given the name of a layer called "Title 2")
        var k = used.getOrElse(base) { 0 }
        var name: String
        do { k++; name = if (k == 1) base else "$base-$k" } while (!taken.add(name))
        used[base] = k
        return name
    }
    val fonts = linkedMapOf<String, MutableSet<Int>>()

    fun emit(n: Node, parent: Node?, sb: StringBuilder, indent: String) {
        if (!n.visible) return
        val c = cls(n)
        if (n.type == NodeType.TEXT) (n.fontFamily ?: if (n.font == FontKind.ROBOTO) "Roboto" else if (n.font == FontKind.MONO) "Roboto Mono" else null)?.let { fonts.getOrPut(it) { mutableSetOf() } += n.fontWeight.coerceIn(100, 900) / 100 * 100 }
        val props = mutableListOf<Pair<String, String>>()
        // (a layer that keeps out of its frame's row stands where it stands)
        val parentFlex = parent?.layout?.takeIf { it.direction != LayoutDirection.NONE && !n.absolute }
        val vectorish = n.type in setOf(NodeType.PATH, NodeType.LINE, NodeType.POLYGON, NodeType.STAR) ||
            (n.type == NodeType.ELLIPSE && (n.arcSweep < 359.9f || n.arcRatio > 0f)) || n.type != NodeType.IMAGE && n.onlyAPicture(tree[n.id].orEmpty())
        val box = if (vectorish) (exportBounds(listOf(n), nodes) ?: n.bounds()) else androidx.compose.ui.geometry.Rect(n.x, n.y, n.x + n.w, n.y + n.h)
        if (parent == null) {
            props += "position" to "relative"
            props += "width" to "100%"
            if (!adaptive) props += "max-width" to px(n.w)
            props += "min-height" to px(n.h)
            props += "margin" to "0 auto"
        } else if (parentFlex != null) {
            props += "flex" to "none"
            // (as wide as Figma's "Fill": it takes what is left when the page is wider)
            val row = parentFlex.direction == LayoutDirection.HORIZONTAL
            if (adaptive && n.fillW && row) { props[props.lastIndex] = "flex" to "1 1 0"; props += "min-width" to "0" } else if (adaptive && n.fillW) props += "align-self" to "stretch"
            else if (!(n.type == NodeType.TEXT && n.autoWidth)) props += "width" to px(box.width)
            if (!(n.type == NodeType.TEXT && n.autoWidth)) props += "height" to px(box.height)
        } else {
            props += "position" to "absolute"
            val pw = parent.w.coerceAtLeast(1f)
            val ph = parent.h.coerceAtLeast(1f)
            val l = box.left - parent.x
            val t = box.top - parent.y
            val r = parent.x + parent.w - box.right
            val b = parent.y + parent.h - box.bottom
            val h = if (adaptive && n.constraintH == 0) 4 else n.constraintH
            when (h) {
                1 -> { props += "right" to px(r); props += "width" to px(box.width) }
                2 -> { props += "left" to px(l); props += "right" to px(r) }
                3 -> { props += "left" to "calc(50% + ${px(box.left - (parent.x + pw / 2f))})"; props += "width" to px(box.width) }
                4 -> { props += "left" to "${fmt(l / pw * 100f)}%"; props += "width" to "${fmt(box.width / pw * 100f)}%" }
                else -> { props += "left" to px(l); props += "width" to px(box.width) }
            }
            when (n.constraintV) {
                1 -> { props += "bottom" to px(b); props += "height" to px(box.height) }
                2 -> { props += "top" to px(t); props += "bottom" to px(b) }
                3 -> { props += "top" to "calc(50% + ${px(box.top - (parent.y + ph / 2f))})"; props += "height" to px(box.height) }
                4 -> { props += "top" to "${fmt(t / ph * 100f)}%"; props += "height" to "${fmt(box.height / ph * 100f)}%" }
                else -> { props += "top" to px(t); if (!(n.type == NodeType.TEXT && n.autoWidth)) props += "height" to px(box.height) }
            }
            if (n.type == NodeType.TEXT && n.autoWidth && h != 2) props.removeAll { it.first == "width" }
        }
        n.layout?.takeIf { it.direction != LayoutDirection.NONE }?.let { l ->
            props += "display" to "flex"
            props += "flex-direction" to if (l.direction == LayoutDirection.HORIZONTAL) "row" else "column"
            if (l.wraps) props += "flex-wrap" to "wrap"
            props += "gap" to if (l.wraps && l.crossGap != null) "${px(l.crossGap)} ${px(l.gap)}" else px(l.gap)
            props += "padding" to l.cssPadding()
            props += "box-sizing" to "border-box"
            props += "align-items" to when (l.align) { LayoutAlign.START -> "flex-start"; LayoutAlign.CENTER -> "center"; LayoutAlign.END -> "flex-end" }
            l.cssJustify()?.let { props += "justify-content" to it }
            if (parent != null) props += "position" to (if (parentFlex != null) "relative" else "absolute")
        }
        // A group in a row is one thing in it, a see-through one fades as one: such a group has a box
        if (n.type == NodeType.GROUP && !vectorish) { if (parentFlex != null) props += "position" to "relative"; if (n.opacity < 0.999f) props += "opacity" to fmt(n.opacity) }
        if (!vectorish && n.type != NodeType.GROUP) {
            val look = n.cssLook()
            // A star of colours, a photo as a paint: CSS has no word for them, a picture of them goes along
            val paint = if (n.type != NodeType.IMAGE && n.fills.any { it.visible && (it.type == FillType.STAR || it.type == FillType.IMAGE) }) app.maket.editor.paintPicture(n, document) else null
            props += if (paint == null) look else look.map { if (it.first == "background") "background" to "center / 100% 100% no-repeat url(data:image/png;base64,$paint)" else it }
        }
        css.append(".$c { ").append(props.joinToString(" ") { "${it.first}: ${it.second};" }).append(" }\n")
        val kids = tree[n.id].orEmpty()
        when {
            vectorish -> {
                val svg = renderSvg(listOf(n), document, nodes)?.decodeToString()?.substringAfter("?>")?.trim() ?: ""
                sb.append(indent).append("<div class=\"$c\">").append(svg.replace(Regex("<svg "), "<svg style=\"width:100%;height:100%;display:block\" ")).append("</div>\n")
            }
            n.type == NodeType.TEXT -> {
                // Big type reads as a heading, so the page has a real outline (and SEO)
                val tag = when { n.fontSize >= 32f -> "h1"; n.fontSize >= 22f -> "h2"; else -> "p" }
                sb.append(indent).append("<$tag class=\"$c\">").append(n.htmlText()).append("</$tag>\n")
            }
            n.type == NodeType.IMAGE -> {
                val data = n.imageId?.let { document.images[it] }
                val fit = when (n.imageScale) { app.maket.model.ImageScale.FIT -> "contain"; app.maket.model.ImageScale.STRETCH -> "fill"; else -> "cover" }
                val src = when {
                    data == null -> null
                    inlineImages -> "data:${imageMime(data)};base64,$data"
                    else -> "$IMAGE_REF${n.imageId}"
                }
                val film = n.video?.takeIf { it.on }
                if (film != null) {
                    // The file itself stays in the app: beside the page it goes by this name
                    val starts = if (film.start == app.maket.model.VideoStart.SCREEN) " autoplay" else ""
                    val sound = if (film.muted) " muted" else ""
                    val round = if (film.end == app.maket.model.VideoEnd.LOOP) " loop" else ""
                    sb.append(indent).append("<video class=\"$c\" style=\"object-fit:$fit\" src=\"${htmlEscape(film.file)}\"${if (src != null) " poster=\"$src\"" else ""}$starts$sound$round playsinline></video>\n")
                } else if (src != null) sb.append(indent).append("<img class=\"$c\" alt=\"${htmlEscape(n.name)}\" style=\"object-fit:$fit\" src=\"$src\">\n")
                else sb.append(indent).append("<div class=\"$c\"></div>\n")
            }
            else -> {
                val tag = if (parent == null) "main" else "div"
                sb.append(indent).append("<$tag class=\"$c\">\n")
                // Groups have no box in HTML: their children (at any depth) belong to the nearest real parent
                fun flat(k: Node): List<Node> = if (k.type == NodeType.GROUP && k.visible && k.opacity > 0.999f && !k.onlyAPicture(tree[k.id].orEmpty()) && (k.absolute || n.layout == null || n.layout.direction == LayoutDirection.NONE)) tree[k.id].orEmpty().flatMap { flat(it) } else listOf(k)
                kids.flatMap { flat(it) }.forEach { k -> emit(k, n, sb, "$indent  ") }
                sb.append(indent).append("</$tag>\n")
            }
        }
    }
    emit(root, null, body, "  ")
    val vp = viewportWidth?.let { "width=$it" } ?: "width=device-width, initial-scale=1"
    // Web fonts: the plain family always loads; the exact weights in a second link (Google answers an error for a
    // weight a family lacks, and then only that link is lost)
    val fontLink = if (fonts.isEmpty()) "" else buildString {
        append("<link rel=\"preconnect\" href=\"https://fonts.gstatic.com\" crossorigin>\n")
        fonts.forEach { (f, ws) ->
            val fam = f.trim().replace(' ', '+')
            append("<link rel=\"stylesheet\" href=\"https://fonts.googleapis.com/css2?family=$fam&display=swap\">\n")
            if (ws.any { it != 400 }) append("<link rel=\"stylesheet\" href=\"https://fonts.googleapis.com/css2?family=$fam:wght@${ws.sorted().joinToString(";")}&display=swap\">\n")
        }
    }
    val bg = cssColor(page.background.takeIf { it != 0L } ?: 0xFFFFFFFF)
    return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="$vp">
<title>${htmlEscape(root.name)}</title>
$fontLink<style>
*, *::before, *::after { box-sizing: border-box; }
html, body { margin: 0; padding: 0; }
body { background: $bg; ${if (adaptive) "overflow-x: hidden; " else ""}-webkit-font-smoothing: antialiased; -moz-osx-font-smoothing: grayscale; text-rendering: optimizeLegibility; }
h1, h2, p { margin: 0; font: inherit; }
img { display: block; }
$css</style>
</head>
<body>
$body</body>
</html>
"""
}

/** Stand-in for an image's data in the code editor, so the code stays readable and light. */
const val IMAGE_REF = "noderaft-image:"

private fun htmlEscape(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private fun imageMime(b64: String) = when {
    b64.startsWith("/9j/") -> "image/jpeg"
    b64.startsWith("R0lG") -> "image/gif"
    b64.startsWith("UklG") -> "image/webp"
    else -> "image/png"
}

/** "Sign in button" → "sign-in-button"; Cyrillic is transliterated so the class is plain ASCII. */
fun cssClassName(name: String): String {
    val tl = mapOf('а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "e", 'ж' to "zh", 'з' to "z", 'и' to "i", 'й' to "y",
        'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "h",
        'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "sch", 'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya")
    val s = buildString { name.lowercase().forEach { ch -> append(tl[ch] ?: ch.toString()) } }
        .replace(Regex("[^a-z0-9]+"), "-").trim('-').take(32).trimEnd('-')
    return if (s.firstOrNull()?.isDigit() == true) "l-$s" else s
}

/** Puts the real image data back in place of [IMAGE_REF]s. */
fun EditorState.resolveImages(html: String): String =
    Regex("${Regex.escape(IMAGE_REF)}([A-Za-z0-9_-]+)").replace(html) { m ->
        document.images[m.groupValues[1]]?.let { "data:${imageMime(it)};base64,$it" } ?: m.value
    }

/** Is the frame's page hand-edited in the code editor? */
fun EditorState.pageEdited(frameId: String) = document.devCode.containsKey(frameId)

/** The page's code as the editor shows it: the hand-edited version if there is one, else generated. */
fun EditorState.pageSource(frameId: String): String = document.devCode[frameId] ?: htmlFor(frameId, devAdaptive, inlineImages = false)

/** The page ready to open or save: images inlined; [viewportWidth] simulates a device in the preview. */
fun EditorState.pageHtml(frameId: String, viewportWidth: Int? = null): String {
    val src = document.devCode[frameId] ?: return htmlFor(frameId, devAdaptive, viewportWidth)
    val withVp = if (viewportWidth == null) src else
        src.replace(Regex("<meta\\s+name=\"viewport\"[^>]*>", RegexOption.IGNORE_CASE), "<meta name=\"viewport\" content=\"width=$viewportWidth\">")
    return resolveImages(withVp)
}

fun EditorState.setPageSource(frameId: String, code: String?) {
    val m = document.devCode.toMutableMap()
    if (code == null) m.remove(frameId) else m[frameId] = code
    document = document.copy(devCode = m, updatedAt = app.maket.platform.nowMillis())
}

fun EditorState.savePageFile(frameId: String) {
    val n = nodeMap[frameId] ?: return
    val name = n.name.replace(Regex("[^\\p{L}\\p{N} _.-]"), "").trim().ifBlank { "page" } + ".html"
    val where = app.maket.platform.exportFile(name, pageHtml(frameId).encodeToByteArray(), "text/html")
    if (where != null) notice = Notice(tr("Saved · ", "Сохранено · ") + name, where, openable = true) else toast(tr("Couldn’t save", "Не удалось сохранить"))
}

/** Dock section in dev mode: the layer's CSS, or a frame's HTML page; tap the code (or Edit) to edit it full screen. */
@Composable
fun DevCodeBody(state: EditorState, n: Node) {
    val colors = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val frame = n.type == NodeType.FRAME
    var tab by remember(n.id) { mutableStateOf(if (frame && state.pageEdited(n.id)) 1 else 0) }
    val html = frame && tab == 1
    if (frame) {
        app.maket.ui.components.ConnectedToggle(listOf("CSS", "HTML"), tab, { tab = it }, Modifier.padding(horizontal = 16.dp), height = 40.dp)
    }
    val edited = html && state.pageEdited(n.id)
    if (html && !edited) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Adaptive", "Адаптивная вёрстка"), style = MaterialTheme.typography.bodyLarge)
                Text(tr("Layers stretch with the screen width", "Слои подстраиваются под ширину экрана"), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Switch(state.devAdaptive, { state.devAdaptive = it })
        }
    }
    if (edited) {
        // Hand-edited page: say so, and offer the way back to the design's code
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(app.maket.ui.theme.rounded(16.dp)).background(colors.secondaryContainer).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                tr("Edited by hand — design changes won’t show here", "Изменён вручную — правки макета сюда не попадут"),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSecondaryContainer, modifier = Modifier.weight(1f),
            )
            androidx.compose.material3.TextButton(onClick = { state.setPageSource(n.id, null); state.toast(tr("Code follows the design again", "Код снова из макета")) }) {
                Text(tr("Reset", "Сбросить"))
            }
        }
    }
    val code = remember(n.id, html, state.nodes, state.document.devCode, state.devAdaptive) { if (html) state.pageSource(n.id) else n.cssSnippet() }
    val palette = rememberCodePalette()
    val shown = remember(code, palette) {
        val lines = code.lineSequence().take(80).toList()
        highlightCode(lines.joinToString("\n") + if (code.count { it == '\n' } >= 80) "\n…" else "", html, palette)
    }
    Box(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceContainerLowest)
            .clickable { Haptics.play(Haptic.CLICK); state.codeEditor = n.id to html },
    ) {
        Text(
            shown, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp, color = colors.onSurface,
            modifier = Modifier.verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(14.dp),
        )
    }
    // Buttons share the width: text buttons stretch, icon buttons keep their size (nothing gets squeezed)
    Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Button(
            onClick = { Haptics.play(Haptic.CLICK); state.codeEditor = n.id to html },
            modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
        ) {
            Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(tr("Edit", "Изменить"), maxLines = 1)
        }
        if (html) {
            FilledTonalButton(
                onClick = { state.htmlPreviewId = n.id },
                modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
            ) {
                Icon(Icons.Outlined.PlayArrow, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Preview", "Просмотр"), maxLines = 1)
            }
        }
        val copy = {
            clipboard.setText(AnnotatedString(if (html) state.pageHtml(n.id) else code))
            Haptics.play(Haptic.CONFIRM)
            state.toast(tr("Copied", "Скопировано"))
        }
        if (html) {
            app.maket.ui.components.ConnectedIcons(listOf(
                app.maket.ui.components.ConnectedIcon(Icons.Outlined.ContentCopy, tr("Copy", "Копировать"), onClick = copy),
                app.maket.ui.components.ConnectedIcon(Icons.Outlined.Download, tr("Save as .html", "Сохранить .html"), onClick = { state.savePageFile(n.id) }),
            ), height = 40.dp, fill = false, itemWidth = 48.dp)
        } else {
            FilledTonalButton(
                onClick = copy, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
            ) {
                Icon(Icons.Outlined.ContentCopy, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Copy", "Копировать"), maxLines = 1)
            }
        }
    }
}

/** Live preview of the frame's page at phone, tablet and desktop widths — to check it adapts. */
@Composable
fun HtmlPreviewSheet(state: EditorState, frameId: String, onDismiss: () -> Unit) {
    val widths = listOf(360, 820, 1280)
    var w by remember { mutableStateOf(0) }
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss, halfFraction = 0.92f) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Page preview", "Просмотр страницы"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            androidx.compose.material3.TextButton(onClick = { onDismiss(); state.codeEditor = frameId to true }) {
                Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Edit code", "Изменить код"))
            }
        }
        app.maket.ui.components.ConnectedToggle(
            listOf(tr("Phone", "Телефон"), tr("Tablet", "Планшет"), tr("Desktop", "Компьютер")), w, { w = it },
            Modifier.padding(horizontal = 16.dp), height = 40.dp,
        )
        Spacer(Modifier.height(12.dp))
        val html = remember(frameId, w, state.devAdaptive, state.nodes, state.document.devCode) { state.pageHtml(frameId, widths[w]) }
        Box(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp).fillMaxWidth().weight(1f).clip(app.maket.ui.theme.rounded(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerLowest)) {
            app.maket.platform.HtmlPreview(html, Modifier.fillMaxSize())
        }
    }
}
