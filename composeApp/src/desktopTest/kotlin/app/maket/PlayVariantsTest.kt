// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.maket.editor.ChoiceProp
import app.maket.editor.ImageCache
import app.maket.editor.M3Library
import app.maket.editor.ParamComponents
import app.maket.editor.PlayHit
import app.maket.editor.RenderEnv
import app.maket.editor.ToggleProp
import app.maket.editor.buildTree
import app.maket.editor.drawNodes
import app.maket.editor.drawStateLayer
import app.maket.editor.fitTextNodes
import app.maket.editor.playHit
import app.maket.editor.pressedLook
import app.maket.editor.squishOf
import app.maket.editor.stateLayer
import app.maket.editor.tapComponent
import app.maket.editor.themed
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.newId
import app.maket.model.normalized
import app.maket.model.center
import app.maket.model.flipped
import app.maket.model.rotateSubtree
import app.maket.model.unionBounds
import app.maket.ui.AppLanguage
import app.maket.ui.I18n
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test

/**
 * Presses every configurable component in every variant (one setting changed at a time) and every
 * static library item all over its surface, the way Play mode does. For each it draws a press map
 * (the outline of every distinct state layer the finger can produce) and, for the first parts, the
 * pressed look and the result of the tap. The report lists what each part does and flags a state
 * layer that isn't where the finger is or spills out of the component.
 */
class PlayVariantsTest {
    private val out = File("build/screenshots").apply { mkdirs() }

    private class Case(val name: String, val build: (Offset) -> List<Node>, val libKey: String, val props: Map<String, String>, val post: ((List<Node>) -> List<Node>)? = null)

    private fun cases(): List<Case> {
        val list = ArrayList<Case>()
        for (c in ParamComponents) {
            val base = c.defaults
            val variants = LinkedHashMap<String, Map<String, String>>()
            variants["default"] = base
            for (p in c.props) {
                if (!c.visibleIf(p, base)) continue
                when (p) {
                    is ChoiceProp -> p.options.forEach { (v, _) -> if (base[p.key] != v) variants["${p.key}=$v"] = base + (p.key to v) }
                    is ToggleProp -> variants["${p.key}=${base[p.key] != "true"}"] = base + (p.key to (base[p.key] != "true").toString())
                    else -> {}
                }
            }
            for ((label, props) in variants) list += Case("${c.id} $label", { o -> c.build(o, props).themed() }, c.id, props)
        }
        for (item in M3Library) if (item.param == null) list += Case(item.key, item.build, item.key, emptyMap())
        // Turned and mirrored, as a person may do in the editor: they must keep working
        fun turned(l: List<Node>, deg: Float): List<Node> {
            val r = l.first { n -> l.none { it.id == n.parentId } }
            return l.rotateSubtree(l.map { it.id }.toSet(), r.center(), deg)
        }
        fun mirrored(l: List<Node>): List<Node> {
            val r = l.first { n -> l.none { it.id == n.parentId } }
            val b = Rect(r.x, r.y, r.x + r.w, r.y + r.h)
            return l.map { it.flipped(true, b) }
        }
        val pick = listOf("p-switch", "p-navbar", "p-button-group", "p-slider", "p-toolbar", "p-chip", "segmented", "tabs", "radio", "chip-filter", "p-fab-menu")
        for (c in list.filter { it.name.substringBefore(' ') in pick && (it.props.isEmpty() || it.name.endsWith("default")) }.toList()) {
            // Turned / mirrored after it's laid out, as the editor does it
            list += Case(c.name.substringBefore(' ') + " turned 90", c.build, c.libKey, c.props) { l -> turned(l, 90f) }
            list += Case(c.name.substringBefore(' ') + " mirrored", c.build, c.libKey, c.props) { l -> mirrored(l) }
        }
        return list
    }

    private class Part(val hit: PlayHit, val at: Offset, val layer: Path?, var points: Int = 0)

    @Test
    fun pressEveryVariantEverywhere() {
        I18n.language = AppLanguage.EN
        val all = cases()
        val report = StringBuilder()
        var far = 0
        var spill = 0
        val rows = 7
        all.chunked(rows).forEachIndexed { page, chunk ->
            val scene = ImageComposeScene(1600, rows * 230 + 20, Density(1f)) {
                MaketTheme(mode = ThemeMode.LIGHT) {
                    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
                        val m = rememberTextMeasurer(cacheSize = 512)
                        val cache = remember { ImageCache() }
                        Column(Modifier.fillMaxSize().padding(10.dp)) {
                            chunk.forEach { case ->
                                val data = remember(case.name) {
                                    val fit = { l: List<Node> -> fitTextNodes(l, m) }
                                    val built = fit(case.build(Offset(40f, 40f))).normalized().let { case.post?.invoke(it) ?: it }
                                    val roots = built.filter { r -> built.none { it.id == r.parentId } }
                                    val b = unionBounds(roots)!!
                                    val frame = Node(newId(), NodeType.FRAME, "Screen", null, 0f, 0f, b.right + 40f, b.bottom + 40f, fills = listOf(Fill(0xFFFEF7FF)))
                                    val nodes0 = listOf(frame) + built.map { n ->
                                        if (n.parentId == null) n.copy(parentId = frame.id, libKey = case.libKey, libProps = case.props) else n
                                    }
                                    // Press everywhere on a 4dp grid
                                    val parts = LinkedHashMap<String, Part>()
                                    val passive = ArrayList<Offset>()
                                    var farHere = 0
                                    var spillHere = 0
                                    val rb = Rect(b.left, b.top, b.right, b.bottom)
                                    var y = b.top + 2f
                                    while (y < b.bottom) {
                                        var x = b.left + 2f
                                        while (x < b.right) {
                                            val w = Offset(x, y)
                                            val h = playHit(nodes0, frame.id, w)
                                            if (h != null) {
                                                if (!h.feedback) passive += w
                                                else {
                                                    val sl = stateLayer(nodes0, h)
                                                    val lb = sl?.shape?.getBounds()
                                                    val key = h.unit.id + "|" + (lb?.let { "${it.left.toInt()},${it.top.toInt()},${it.right.toInt()},${it.bottom.toInt()}" } ?: "-")
                                                    val part = parts.getOrPut(key) { Part(h, w, sl?.shape) }
                                                    part.points++
                                                    if (lb != null) {
                                                        val small = lb.width <= 48f && lb.height <= 48f
                                                        if (!small && !lb.inflate(4f).contains(w)) farHere++
                                                        if (lb.left < rb.left - 6f || lb.top < rb.top - 6f || lb.right > rb.right + 6f || lb.bottom > rb.bottom + 6f) {
                                                            if (!small) spillHere++
                                                        }
                                                    }
                                                }
                                            }
                                            x += 4f
                                        }
                                        y += 4f
                                    }
                                    far += farHere; spill += spillHere
                                    // Tap each part once
                                    val results = parts.values.map { part ->
                                        val o = tapComponent(nodes0, part.hit, part.at, fit)
                                        fun sig(l: List<Node>) = l.filter { it.visible }.joinToString { "${it.x.toInt()},${it.y.toInt()},${it.w.toInt()},${it.h.toInt()},${it.fills.map { f -> f.color }},${it.strokes.map { s -> s.color }},${it.rotation},${it.text}" }
                                        val changed = sig(o.nodes) != sig(nodes0)
                                        Triple(part, o, changed)
                                    }
                                    // Tap the same spot again and again, as a person would: a toggle must go back and
                                    // forth, a selection must stay put, nothing may drift into a third state
                                    fun sig2(l: List<Node>) = l.filter { it.visible && (it.parentId == null || l.firstOrNull { p -> p.id == it.parentId }?.visible != false) }
                                        .joinToString(" ;; ") { "${it.name}|${it.x.toInt()},${it.y.toInt()},${it.w.toInt()},${it.h.toInt()},${it.fills.map { f -> f.color }},${it.strokes.map { s -> s.color }},${it.rotation.toInt()},${it.text},${it.cornerRadius.toInt()}" }
                                    val seq = parts.values.map { part ->
                                        val states = ArrayList<List<Node>>()
                                        states += nodes0
                                        repeat(4) {
                                            val cur = states.last()
                                            val h = playHit(cur, frame.id, part.at)
                                            states += if (h == null) cur else tapComponent(cur, h, part.at, fit).nodes
                                        }
                                        val sg = states.map { sig2(it) }
                                        val cls = when {
                                            sg[1] == sg[0] -> "static"
                                            sg[2] == sg[0] && sg[3] == sg[1] && sg[4] == sg[0] -> "toggle"
                                            sg[2] == sg[1] && sg[3] == sg[1] && sg[4] == sg[1] -> "select"
                                            else -> {
                                                // What differs between the start and two taps later, to see why it didn't come back
                                                val a0 = sg[0].split(" ;; ").toSet()
                                                val a2 = sg[2].split(" ;; ")
                                                val diff = a2.filter { it !in a0 }.take(2).joinToString(" / ")
                                                "BROKEN(" + sg.map { x -> sg.indexOf(x) }.joinToString("") + " units=" +
                                                    (0..3).joinToString(">") { i -> playHit(states[i], frame.id, part.at)?.unit?.name ?: "-" } + " diff=" + diff + ")"
                                            }
                                        }
                                        "${part.hit.unit.name}=$cls"
                                    }
                                    report.appendLine("  SEQ ${case.name}: " + seq.joinToString(" "))
                                    // Pick another item, then the one that was selected: everything must be as it was
                                    val back = parts.values.filter { p -> p.hit.items.size >= 2 }
                                    val home = back.firstOrNull { p -> tapComponent(nodes0, p.hit, p.at, fit).nodes.let { sig2(it) == sig2(nodes0) } }
                                    if (home != null) {
                                        val ret = back.filter { it !== home }.map { p ->
                                            val s1 = playHit(nodes0, frame.id, p.at)?.let { tapComponent(nodes0, it, p.at, fit).nodes } ?: nodes0
                                            val s2 = playHit(s1, frame.id, home.at)?.let { tapComponent(s1, it, home.at, fit).nodes } ?: s1
                                            if (sig2(s1) == sig2(nodes0)) "${p.hit.unit.name}:same" else if (sig2(s2) == sig2(nodes0)) "${p.hit.unit.name}:ok" else "${p.hit.unit.name}:NO-RETURN[" + sig2(s2).split(" ;; ").filter { it !in sig2(nodes0).split(" ;; ").toSet() }.take(3).joinToString(" / ") + " WAS " + sig2(nodes0).split(" ;; ").filter { it !in sig2(s2).split(" ;; ").toSet() }.take(3).joinToString(" / ") + "]"
                                        }
                                        report.appendLine("  RET ${case.name} home=${home.hit.unit.name}: " + ret.joinToString(" "))
                                    }
                                    report.appendLine(
                                        "${case.name.padEnd(40)} parts=${parts.size} passivePts=${passive.size} far=$farHere spill=$spillHere :: " +
                                            results.joinToString(" ; ") { (p, o, ch) ->
                                                "${p.hit.unit.name}[${p.points}]${if (ch) " CHANGES" else ""}${if (o.back) " BACK" else ""}${if (o.edit != null) " EDIT" else ""}"
                                            }
                                    )
                                    // Columns: the press map, then pressed + after for the first parts that change something
                                    val show = (results.filter { it.third } + results.filter { !it.third }).take(2)
                                    listOf(
                                        Triple(nodes0, null as PlayHit?, null as Offset?),
                                    ) + show.flatMap { (p, o, _) -> listOf(Triple(pressedLook(nodes0, p.hit, 1f), p.hit, p.at), Triple(o.nodes, null, null)) } to
                                        Triple(frame, parts.values.toList(), passive)
                                }
                                Row(Modifier.fillMaxWidth().weight(1f).padding(vertical = 3.dp)) {
                                    Text(case.name, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(130.dp))
                                    val (cols, meta) = data
                                    val (frame, parts, passive) = meta
                                    val labels = listOf("press map", "pressed A", "after A", "pressed B", "after B")
                                    labels.forEachIndexed { i, label ->
                                        val col = cols.getOrNull(i)
                                        Column(Modifier.weight(1f).fillMaxSize().padding(horizontal = 3.dp)) {
                                            Text(label, style = MaterialTheme.typography.labelSmall)
                                            if (col != null) Canvas(Modifier.fillMaxSize().background(Color(0xFFEDE7F3)).border(1.dp, Color(0xFFD0C8DA))) {
                                                val (list, h, at) = col
                                                val k = minOf(2.5f, (size.width - 8f) / frame.w, (size.height - 8f) / frame.h)
                                                val tree = buildTree(list)
                                                val sq = h?.let { squishOf(list, it) }
                                                val env = RenderEnv(m, emptyMap(), cache, pixelScale = k, scales = if (sq != null) mapOf(sq) else emptyMap())
                                                translate((size.width - frame.w * k) / 2f, (size.height - frame.h * k) / 2f) {
                                                    scale(k, k, Offset.Zero) {
                                                        drawNodes(tree[null].orEmpty(), tree, env)
                                                        if (h != null) drawStateLayer(list, h, 0.12f, sq)
                                                        if (at != null) drawCircle(Color(0xFFE91E63), 3f / k, at)
                                                        if (i == 0) {
                                                            val palette = listOf(0xFFE91E63, 0xFF2196F3, 0xFF4CAF50, 0xFFFF9800, 0xFF9C27B0, 0xFF00BCD4, 0xFF795548)
                                                            parts.forEachIndexed { pi, p ->
                                                                val c = Color(palette[pi % palette.size])
                                                                p.layer?.let { drawPath(it, c, style = Stroke(1.5f / k)) }
                                                            }
                                                            passive.forEachIndexed { pi, pt -> if (pi % 9 == 0) drawCircle(Color(0x66000000), 1.2f / k, pt) }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            repeat(rows - chunk.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            try {
                var t = 0L
                repeat(3) { scene.render(t).close(); t += 16_000_000L }
                val png = scene.render(t).encodeToData(EncodedImageFormat.PNG) ?: return@forEachIndexed
                File(out, "var_${(page + 1).toString().padStart(2, '0')}.png").writeBytes(png.bytes)
            } finally {
                scene.close()
            }
        }
        report.appendLine("TOTAL far=$far spill=$spill cases=${all.size}")
        File(out, "var_report.txt").writeText(report.toString())
    }
}
