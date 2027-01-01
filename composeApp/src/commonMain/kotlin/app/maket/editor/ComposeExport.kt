// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import app.maket.model.FillType
import app.maket.model.LayoutAlign
import app.maket.model.LayoutDirection
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.ProtoAction
import app.maket.model.allInteractions
import app.maket.model.TextAlignment
import app.maket.model.allEffects
import app.maket.model.descendantIds

/**
 * Jetpack Compose code for a frame (or any layer): Material 3 composables for library components
 * (Button, Switch, Slider, Checkbox, TextField, chips…), Row / Column for auto layout, and Boxes with
 * offsets for free placement. Prototype "open frame" taps become an onNavigate callback.
 */
fun EditorState.composeFor(rootId: String): String = atRest {
    // (code has no word for a live copy: what it shows is written out)
    val nodes = this.nodes.withLiveUnrolled(document.pages).placedByHand(shared = false)
    val map = if (nodes === this.nodes) nodeMap else nodes.associateBy { it.id }
    val root = map[rootId] ?: return ""
    val kids = if (nodes === this.nodes) tree else buildTree(nodes)
    val navigates = (setOf(rootId) + nodes.descendantIds(rootId)).flatMap { map[it]?.allInteractions.orEmpty() }
        .any { it.action == ProtoAction.NAVIGATE || it.action == ProtoAction.BACK }
    val fn = composeName(root.name)
    val targetsTurned = (setOf(rootId) + nodes.descendantIds(rootId)).any { id -> map[id]?.let { it.tiltX != 0f || it.tiltY != 0f } == true }
    val out = StringBuilder()
    out.appendLine("// Made in Noderaft — ${root.name.replace('\n', ' ')}")
    out.appendLine("import androidx.compose.foundation.background")
    out.appendLine("import androidx.compose.foundation.border")
    out.appendLine("import androidx.compose.foundation.clickable")
    out.appendLine("import androidx.compose.foundation.layout.*")
    out.appendLine("import androidx.compose.foundation.shape.CircleShape")
    out.appendLine("import androidx.compose.foundation.shape.RoundedCornerShape")
    out.appendLine("import androidx.compose.material.icons.Icons")
    out.appendLine("import androidx.compose.material.icons.filled.Add")
    out.appendLine("import androidx.compose.material3.*")
    out.appendLine("import androidx.compose.runtime.*")
    out.appendLine("import androidx.compose.ui.Alignment")
    out.appendLine("import androidx.compose.ui.Modifier")
    out.appendLine("import androidx.compose.ui.draw.alpha")
    out.appendLine("import androidx.compose.ui.draw.clip")
    out.appendLine("import androidx.compose.ui.draw.rotate")
    if (nodes.any { n -> n.strokes.any { it.visible && it.sides.size == 4 } }) { out.appendLine("import androidx.compose.ui.draw.drawBehind"); out.appendLine("import androidx.compose.ui.geometry.Offset") }
    out.appendLine("import androidx.compose.ui.draw.shadow")
    out.appendLine("import androidx.compose.ui.graphics.Brush")
    out.appendLine("import androidx.compose.ui.graphics.Color")
    out.appendLine("import androidx.compose.ui.text.font.FontWeight")
    out.appendLine("import androidx.compose.ui.text.style.TextAlign")
    out.appendLine("import androidx.compose.ui.unit.dp")
    if (targetsTurned) out.appendLine("import androidx.compose.ui.graphics.graphicsLayer")
    out.appendLine("import androidx.compose.ui.unit.sp")
    out.appendLine()
    out.appendLine("@Composable")
    out.appendLine(
        if (navigates) "fun $fn(modifier: Modifier = Modifier, onNavigate: (String) -> Unit = {}, onBack: () -> Unit = {}) {"
        else "fun $fn(modifier: Modifier = Modifier) {"
    )

    fun ind(d: Int) = "    ".repeat(d)

    fun shapeOf(n: Node): String? = when {
        n.type == NodeType.ELLIPSE -> "CircleShape"
        n.cornerRadii.any { it > 0f } && n.cornerRadii.size == 4 ->
            "RoundedCornerShape(${dp(n.cornerRadii[0])}, ${dp(n.cornerRadii[1])}, ${dp(n.cornerRadii[2])}, ${dp(n.cornerRadii[3])})"
        n.cornerRadius > 0f -> "RoundedCornerShape(${dp(n.cornerRadius)})"
        else -> null
    }

    fun modifierFor(n: Node, parent: Node?, base: String = "Modifier", size: Boolean = true): String {
        val m = StringBuilder(base)
        val inLayout = parent?.layout?.let { it.direction != LayoutDirection.NONE } == true
        if (parent != null && !inLayout) {
            val dx = n.x - parent.x
            val dy = n.y - parent.y
            if (dx != 0f || dy != 0f) m.append(".offset(${dp(dx)}, ${dp(dy)})")
        }
        if (size && !(n.type == NodeType.TEXT && n.autoWidth)) {
            if (n.type == NodeType.TEXT) m.append(".width(${dp(n.w)})")
            else {
                val own = n.layout?.takeIf { it.direction != LayoutDirection.NONE }; val hw = own?.hugsW == true; val hh = own?.hugsH == true
                if (!hw && !hh) m.append(".size(${dp(n.w)}, ${dp(n.h)})") else if (!hw) m.append(".width(${dp(n.w)})") else if (!hh) m.append(".height(${dp(n.h)})")
            }
        }
        if (n.tiltX != 0f || n.tiltY != 0f) {
            val cam = if (n.camera > 0f) n.camera / 72f else 100f
            m.append(".graphicsLayer { rotationX = ${f(n.tiltX)}f; rotationY = ${f(n.tiltY)}f; cameraDistance = ${f(cam)}f }")
        }
        if (n.rotation != 0f) m.append(".rotate(${f(n.rotation)}f)")
        if (n.opacity < 1f) m.append(".alpha(${f(n.opacity)}f)")
        val shape = shapeOf(n)
        n.allEffectsVisibleShadow()?.let { m.append(".shadow(${dp(it)}${shape?.let { s -> ", $s" } ?: ""})") }
        if (n.type != NodeType.TEXT) {
            if (shape != null && (n.fills.any { it.visible } || n.clip)) m.append(".clip($shape)")
            n.fills.lastOrNull { it.visible }?.let { fl ->
                if (fl.type == FillType.SOLID) m.append(".background(${color(fl.color)})")
                else if (fl.stops.size >= 2) m.append(".background(Brush.linearGradient(listOf(${fl.stops.joinToString { color(it.color) }})))")
            }
            n.strokes.firstOrNull { it.visible && it.width > 0f }?.let { s ->
                if (s.sides.size == 4) {
                    val (t, r, b, l) = s.sides
                    fun line(w: Float, x0: String, y0: String, x1: String, y1: String) = if (w > 0f) "drawLine(${color(s.color)}, Offset($x0, $y0), Offset($x1, $y1), ${dp(w)}.toPx()); " else ""
                    m.append(".drawBehind { " + line(t, "0f", "0f", "size.width", "0f") + line(r, "size.width", "0f", "size.width", "size.height") + line(b, "0f", "size.height", "size.width", "size.height") + line(l, "0f", "0f", "0f", "size.height") + "}")
                } else m.append(".border(${dp(s.width)}, ${color(s.color)}${shape?.let { sh -> ", $sh" } ?: ""})") }
        }
        n.tapReaction()?.let { r ->
            when (r.action) {
                ProtoAction.NAVIGATE -> map[r.target]?.let { t -> m.append(".clickable { onNavigate(\"${esc(t.name)}\") }") }
                ProtoAction.BACK -> m.append(".clickable { onBack() }")
                else -> {}
            }
        }
        val l = n.layout
        if (l != null && l.direction != LayoutDirection.NONE && (l.paddingH > 0f || l.paddingV > 0f)) m.append(if (l.paddingR == null && l.paddingB == null) ".padding(horizontal = ${dp(l.paddingH)}, vertical = ${dp(l.paddingV)})" else ".padding(start = ${dp(l.paddingH)}, top = ${dp(l.paddingV)}, end = ${dp(l.padX - l.paddingH)}, bottom = ${dp(l.padY - l.paddingV)})")
        return m.toString()
    }

    fun arranged(l: app.maket.model.AutoLayout, start: String, center: String, end: String) = if (l.spaceBetween) "Arrangement.SpaceBetween" else "Arrangement.spacedBy(${dp(l.gap)}${when (l.justify) { LayoutAlign.CENTER -> ", Alignment.$center"; LayoutAlign.END -> ", Alignment.$end"; else -> "" }})"

    fun textOf(n: Node): String = esc(n.libProps["label"] ?: n.text)

    fun emit(n: Node, parent: Node?, d: Int, rootModifier: Boolean = false) {
        if (!n.visible) return
        val base = if (rootModifier) "modifier" else "Modifier"
        val p = n.libProps
        // Material 3 components from the library become the real thing
        when (n.libKey) {
            "p-button" -> {
                val call = when (p["style"]) { "tonal" -> "FilledTonalButton"; "outlined" -> "OutlinedButton"; "elevated" -> "ElevatedButton"; "text" -> "TextButton"; else -> "Button" }
                out.appendLine("${ind(d)}$call(onClick = ${clickFor(n, map)}, modifier = ${modifierFor(n, parent, base, size = false)}) { Text(\"${esc(p["label"] ?: "Button")}\") }")
                return
            }
            "p-switch" -> {
                val v = "checked${counter()}"
                out.appendLine("${ind(d)}var $v by remember { mutableStateOf(${p["checked"] != "false"}) }")
                out.appendLine("${ind(d)}Switch(checked = $v, onCheckedChange = { $v = it }, modifier = ${modifierFor(n, parent, base, size = false)})")
                return
            }
            "p-checkbox" -> {
                val v = "checked${counter()}"
                out.appendLine("${ind(d)}var $v by remember { mutableStateOf(${p["state"] != "off"}) }")
                out.appendLine("${ind(d)}Row(${modifierFor(n, parent, base, size = false)}, verticalAlignment = Alignment.CenterVertically) {")
                out.appendLine("${ind(d + 1)}Checkbox(checked = $v, onCheckedChange = { $v = it })")
                if (!p["label"].isNullOrBlank()) out.appendLine("${ind(d + 1)}Text(\"${esc(p["label"]!!)}\")")
                out.appendLine("${ind(d)}}")
                return
            }
            "p-slider" -> {
                val v = "value${counter()}"
                out.appendLine("${ind(d)}var $v by remember { mutableFloatStateOf(${f((p["value"]?.toFloatOrNull() ?: 50f) / 100f)}f) }")
                out.appendLine("${ind(d)}Slider(value = $v, onValueChange = { $v = it }, modifier = ${modifierFor(n, parent, base, size = false)}.width(${dp(n.w)}))")
                return
            }
            "p-text-field" -> {
                val v = "text${counter()}"
                val call = if (p["style"] == "filled") "TextField" else "OutlinedTextField"
                out.appendLine("${ind(d)}var $v by remember { mutableStateOf(\"${esc(p["value"].orEmpty())}\") }")
                out.appendLine("${ind(d)}$call(")
                out.appendLine("${ind(d + 1)}value = $v, onValueChange = { $v = it },")
                out.appendLine("${ind(d + 1)}label = { Text(\"${esc(p["label"].orEmpty())}\") },")
                if (!p["supporting"].isNullOrBlank()) out.appendLine("${ind(d + 1)}supportingText = { Text(\"${esc(p["supporting"]!!)}\") },")
                if (p["state"] == "error") out.appendLine("${ind(d + 1)}isError = true,")
                out.appendLine("${ind(d + 1)}singleLine = true,")
                out.appendLine("${ind(d + 1)}modifier = ${modifierFor(n, parent, base, size = false)}.width(${dp(n.w)}),")
                out.appendLine("${ind(d)})")
                return
            }
            "p-chip" -> {
                val label = "{ Text(\"${esc(p["label"] ?: "Chip")}\") }"
                val m = modifierFor(n, parent, base, size = false)
                when (p["type"]) {
                    "filter" -> {
                        val v = "selected${counter()}"
                        out.appendLine("${ind(d)}var $v by remember { mutableStateOf(${p["selected"] == "true"}) }")
                        out.appendLine("${ind(d)}FilterChip(selected = $v, onClick = { $v = !$v }, label = $label, modifier = $m)")
                    }
                    "input" -> out.appendLine("${ind(d)}InputChip(selected = ${p["selected"] == "true"}, onClick = {}, label = $label, modifier = $m)")
                    "suggestion" -> out.appendLine("${ind(d)}SuggestionChip(onClick = {}, label = $label, modifier = $m)")
                    else -> out.appendLine("${ind(d)}AssistChip(onClick = {}, label = $label, modifier = $m)")
                }
                return
            }
            "p-fab" -> {
                out.appendLine("${ind(d)}FloatingActionButton(onClick = ${clickFor(n, map)}, modifier = ${modifierFor(n, parent, base, size = false)}) { Icon(Icons.Filled.Add, contentDescription = null) }")
                return
            }
            "p-progress" -> {
                val v = f((p["value"]?.toFloatOrNull() ?: 60f) / 100f)
                if (p["type"] == "circular") out.appendLine("${ind(d)}CircularProgressIndicator(progress = { ${v}f }, modifier = ${modifierFor(n, parent, base, size = false)})")
                else out.appendLine("${ind(d)}LinearProgressIndicator(progress = { ${v}f }, modifier = ${modifierFor(n, parent, base, size = false)}.width(${dp(n.w)}))")
                return
            }
        }
        when (n.type) {
            NodeType.TEXT -> {
                val args = mutableListOf("\"${textOf(n)}\"", "modifier = ${modifierFor(n, parent, base)}")
                n.fills.firstOrNull { it.visible }?.let { args += "color = ${color(it.color)}" }
                args += "fontSize = ${f(n.fontSize)}.sp"
                if (n.fontWeight != 400) args += "fontWeight = FontWeight(${n.fontWeight})"
                when (n.textAlign) {
                    TextAlignment.CENTER -> args += "textAlign = TextAlign.Center"
                    TextAlignment.RIGHT -> args += "textAlign = TextAlign.End"
                    else -> {}
                }
                out.appendLine("${ind(d)}Text(${args.joinToString(", ")})")
            }
            NodeType.FRAME, NodeType.GROUP -> {
                val children = kids[n.id].orEmpty()
                val l = n.layout
                val m = modifierFor(n, parent, base)
                val head = when (l?.direction) {
                    LayoutDirection.HORIZONTAL -> "Row($m, horizontalArrangement = ${arranged(l, "Start", "CenterHorizontally", "End")}, verticalAlignment = Alignment.${when (l.align) { LayoutAlign.CENTER -> "CenterVertically"; LayoutAlign.END -> "Bottom"; else -> "Top" }})"
                    LayoutDirection.VERTICAL -> "Column($m, verticalArrangement = ${arranged(l, "Top", "CenterVertically", "Bottom")}, horizontalAlignment = Alignment.${when (l.align) { LayoutAlign.CENTER -> "CenterHorizontally"; LayoutAlign.END -> "End"; else -> "Start" }})"
                    else -> "Box($m)"
                }
                if (children.isEmpty()) out.appendLine("${ind(d)}$head") else {
                    out.appendLine("${ind(d)}$head {")
                    children.forEach { emit(it, n, d + 1) }
                    out.appendLine("${ind(d)}}")
                }
            }
            NodeType.IMAGE -> out.appendLine("${ind(d)}Box(${modifierFor(n, parent, base)}) // ${esc(n.name)}: put an Image(painterResource(…)) here")
            NodeType.PATH, NodeType.LINE, NodeType.POLYGON, NodeType.STAR ->
                out.appendLine("${ind(d)}Box(${modifierFor(n, parent, base)}) // ${esc(n.name)}: vector — export it as SVG and import as an ImageVector")
            else -> out.appendLine("${ind(d)}Box(${modifierFor(n, parent, base)})")
        }
    }
    emit(root, null, 1, rootModifier = true)
    out.appendLine("}")
    return out.toString()
}

private var composeCounter = 0
private fun counter(): Int = ++composeCounter

private fun clickFor(n: Node, map: Map<String, Node>): String {
    val r = n.tapReaction() ?: return "{}"
    return when (r.action) {
        ProtoAction.NAVIGATE -> map[r.target]?.let { "{ onNavigate(\"${esc(it.name)}\") }" } ?: "{}"
        ProtoAction.BACK -> "{ onBack() }"
        else -> "{}"
    }
}

private fun Node.allEffectsVisibleShadow(): Float? =
    allEffects().firstOrNull { it.visible && it.type == app.maket.model.EffectType.DROP_SHADOW }?.let { (it.blur / 2f).coerceAtLeast(1f) }

private fun f(v: Float): String {
    val r = kotlin.math.round(v * 100f) / 100f
    return if (r == r.toInt().toFloat()) r.toInt().toString() else r.toString()
}

private fun dp(v: Float) = "${f(v)}.dp"

private fun color(argb: Long): String = "Color(0x" + (argb and 0xFFFFFFFFL).toString(16).uppercase().padStart(8, '0') + ")"

private fun esc(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$").replace("\n", "\\n")

/** A Kotlin function name from a layer name: "Sign in / Main" → SignInMain. */
fun composeName(name: String): String {
    val words = name.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }
    val joined = words.joinToString("") { w -> w.replaceFirstChar { it.uppercaseChar() } }
    val ascii = joined.filter { it.isLetterOrDigit() && it.code < 128 }
    return when {
        ascii.isEmpty() -> "Screen"
        ascii.first().isDigit() -> "Screen$ascii"
        else -> ascii
    }
}

/** The interaction a tap runs (exported as a click). */
private fun Node.tapReaction(): app.maket.model.Reaction? =
    allInteractions.firstOrNull { it.trigger == app.maket.model.ProtoTrigger.TAP } ?: allInteractions.firstOrNull()
