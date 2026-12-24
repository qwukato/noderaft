// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import app.maket.editor.ImageCache
import app.maket.editor.IosLibrary
import app.maket.editor.LibItem
import app.maket.editor.M3Library
import app.maket.editor.OneUiLibrary
import app.maket.editor.RenderEnv
import app.maket.editor.buildTree
import app.maket.editor.drawNodes
import app.maket.editor.fitTextNodes
import app.maket.editor.growsEvenly
import app.maket.editor.startProps
import app.maket.editor.stretchComponent
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.normalized
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertTrue

/** Every component of every kit pulled by its handles: wider, taller, bigger, smaller. Nothing may squash, drift out or lose its size. */
class PlayStretchTest {
    private val out = File("build/screenshots").apply { mkdirs() }
    private val sizes = listOf(1f to 1f, 1.6f to 1f, 1f to 1.6f, 1.6f to 1.6f, 0.75f to 0.75f)
    private val wrong = sortedSetOf<String>()

    private fun natural(item: LibItem, m: TextMeasurer, x: Float, y: Float): List<Node> {
        val b = item.build(Offset(x, y))
        val root = b.first { r -> b.none { it.id == r.parentId } }
        return fitTextNodes(b.map { if (it.id == root.id) it.copy(libKey = item.param?.id ?: item.key, libProps = if (item.param != null) item.startProps() else emptyMap()) else it }, m).normalized()
    }

    private fun check(key: String, n: List<Node>, now: List<Node>, w: Float, h: Float) {
        val r = now.first { r -> now.none { it.id == r.parentId } }
        val o0 = n.first { it.id == r.id }
        // Smaller than what it holds a component doesn't get; one that grows evenly keeps its proportions
        val even = growsEvenly(r.libKey, r.libProps)
        fun off(got: Float, ask: Float, was: Float) = abs(got - ask) > 1.5f && !(ask < was && got > ask)
        if (even) { if (abs(r.w / r.h - o0.w / o0.h) > 0.03f) wrong += "$key squashed ${r.w}x${r.h}" }
        else if (off(r.w, w, o0.w) || r.libKey != "p-card" && off(r.h, h, o0.h)) wrong += "$key size ${r.w.toInt()}x${r.h.toInt()} asked ${w.toInt()}x${h.toInt()}"
        fun round(l: List<Node>) = l.filter { it.type == NodeType.ELLIPSE && it.w > 3f && abs(it.w - it.h) < 0.6f }.size
        if (round(now) < round(n) && n.size == now.size) wrong += "$key squashed circle"
        if (w >= n.first { it.id == r.id }.w && h >= n.first { it.id == r.id }.h) for (k in now) {
            val o = n.firstOrNull { it.id == k.id } ?: continue
            fun outBy(x: Node, f: Node) = max(max(f.x - x.x, x.x + x.w - f.x - f.w), max(f.y - x.y, x.y + x.h - f.y - f.h))
            if (k.visible && k.rotation == 0f && outBy(k, r) > max(outBy(o, n.first { it.id == r.id }), 0f) + 2f) wrong += "$key '${k.name}' sticks out by ${outBy(k, r).toInt()}"
        }
    }

    private fun sheet(name: String, items: List<LibItem>) {
        val w = 2600
        var tall = 0f
        fun make(m: TextMeasurer): List<Node> {
            val all = mutableListOf<Node>()
            var y = 20f
            for (item in items) {
                val n = natural(item, m, 0f, 0f)
                val r = n.first { r -> n.none { it.id == r.parentId } }
                var x = 20f
                for ((a, b) in sizes) {
                    val nw = r.w * a; val nh = r.h * b
                    val now = if (a == 1f && b == 1f) n else n.stretchComponent(r, Rect(r.x, r.y, r.x + nw, r.y + nh)) { fitTextNodes(it, m) }
                    check(item.key, n, now, nw, nh)
                    val rr = now.first { q -> now.none { it.id == q.parentId } }
                    val k = "${item.key}$x"
                    all += now.map { it.copy(id = k + it.id, parentId = it.parentId?.let { p -> k + p }, x = it.x - rr.x + x, y = it.y - rr.y + y) }
                    x += max(r.w * a, rr.w) + 30f
                }
                y += r.h * 1.6f + 26f
            }
            tall = y
            return all
        }
        var nodes: List<Node> = emptyList()
        ImageComposeScene(10, 10, Density(1f)) { MaketTheme(mode = ThemeMode.LIGHT) { val m = rememberTextMeasurer(); nodes = make(m) } }.let { it.render(0).close(); it.close() }
        val h = tall.toInt().coerceAtMost(9000)
        val scene = ImageComposeScene(w, h, Density(1f)) {
            MaketTheme(mode = ThemeMode.LIGHT) {
                val m = rememberTextMeasurer(cacheSize = 1024)
                Canvas(Modifier.fillMaxSize()) {
                    val l = listOf(Node("bg", NodeType.RECT, "Bg", null, 0f, 0f, w.toFloat(), h.toFloat(), fills = listOf(Fill(0xFFE4E4EA)))) + nodes
                    val tree = buildTree(l)
                    scale(1f, 1f, Offset.Zero) { drawNodes(tree[null].orEmpty(), tree, RenderEnv(m, emptyMap(), ImageCache(), pixelScale = 1f)) }
                }
            }
        }
        try { repeat(3) { scene.render(it * 16_000_000L).close() }; File(out, "$name.png").writeBytes(scene.render(64_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes) } finally { scene.close() }
    }

    private fun kit(name: String, list: List<LibItem>) {
        // Whole screens are frames of their own
        val l = list.filter { "screen" !in it.key }
        l.chunked(14).forEachIndexed { i, c -> sheet("stretch_${name}_$i", c) }
        File(out, "stretch_$name.txt").writeText(wrong.joinToString("\n"))
        assertTrue(wrong.isEmpty(), "Stretch badly:\n" + wrong.joinToString("\n"))
    }

    @Test fun material() = kit("m3", M3Library)
    @Test fun ios() = kit("ios", IosLibrary)
    @Test fun oneUi() = kit("oneui", OneUiLibrary)
}
