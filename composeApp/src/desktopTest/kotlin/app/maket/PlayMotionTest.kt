// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.maket.editor.ImageCache
import app.maket.editor.ParamComponents
import app.maket.editor.RenderEnv
import app.maket.editor.blend
import app.maket.editor.outline
import app.maket.editor.buildTree
import app.maket.editor.drawNodes
import app.maket.editor.fitTextNodes
import app.maket.editor.liveMotion
import app.maket.editor.playHit
import app.maket.editor.tapComponent
import app.maket.editor.themed
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.newId
import app.maket.model.normalized
import app.maket.ui.AppLanguage
import app.maket.ui.I18n
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test

/**
 * Motion in Play mode, frame by frame: the FAB menu folding and unfolding (it must not drift), a
 * loading indicator morphing, a wavy progress travelling. Rows of stills plus a text report.
 */
class PlayMotionTest {
    private val out = File("build/screenshots").apply { mkdirs() }

    private fun comp(id: String, props: Map<String, String>, at: Offset): List<Node> {
        val c = ParamComponents.first { it.id == id }
        val built = c.build(at, props).themed()
        return built.map { if (built.none { p -> p.id == it.parentId }) it.copy(libKey = id, libProps = props) else it }
    }

    /** Half way through a Smart animate a vector figure has half the way's size, and what goes away is still there with all it holds. */
    @Test
    fun halfWay() {
        val frame = Node("f", NodeType.FRAME, "Screen", null, 0f, 0f, 400f, 800f)
        val fig = { size: Float -> app.maket.editor.ExpressiveShapes.first { it.key == "cookie-12" }.build(size).copy(id = "big", name = "Big", parentId = "f") }
        val from = listOf(frame, Node("s", NodeType.FRAME, "Heading", "f", 10f, 10f, 100f, 40f), fig(200f), Node("t", NodeType.TEXT, "Title", "s", 10f, 10f, 100f, 20f, text = "Hi"))
        val to = listOf(frame, fig(100f))
        val ids = { l: List<Node> -> l.associate { it.id to it.id } }
        val mid = blend(from, to, 0.5f, ids(from), ids(to))
        val b = mid.first { it.id == "big" }.outline().getBounds()
        kotlin.test.assertEquals(150f, b.width, 2f)
        kotlin.test.assertTrue(mid.indexOfFirst { it.id == "s~out" } < mid.indexOfFirst { it.id == "big" }, "under the figure, as it was")
        val out = mid.first { it.id == "t~out" }
        kotlin.test.assertEquals("s~out", out.parentId)
        kotlin.test.assertEquals(1f, out.opacity)
        kotlin.test.assertEquals(0.5f, mid.first { it.id == "s~out" }.opacity)
    }

    @Test
    fun motionStrips() {
        I18n.language = AppLanguage.EN
        val report = StringBuilder()
        val frame = Node(newId(), NodeType.FRAME, "Screen", null, 0f, 0f, 360f, 420f, fills = listOf(Fill(0xFFFEF7FF)))
        val strips = ArrayList<Pair<String, List<Pair<List<Node>, Map<String, Float>>>>>()
        val scene = ImageComposeScene(1600, 1200, Density(1f)) {
            MaketTheme(mode = ThemeMode.LIGHT) {
                Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
                    val m = rememberTextMeasurer(cacheSize = 256)
                    val cache = remember { ImageCache() }
                    val rows = remember {
                        val fit = { l: List<Node> -> fitTextNodes(l, m) }
                        fun inFrame(l: List<Node>) = listOf(frame) + fit(l).normalized().map { if (it.parentId == null) it.copy(parentId = frame.id) else it }
                        val res = ArrayList<Pair<String, List<Pair<List<Node>, Map<String, Float>>>>>()
                        // FAB menu: close, then open again
                        var fab = inFrame(comp("p-fab-menu", mapOf("count" to "3"), Offset(150f, 120f)))
                        val col = fab.first { it.libKey == "p-fab-menu" }
                        val close = fab.first { it.parentId == col.id && it.name == "Close" }
                        val at = Offset(close.x + 28f, close.y + 28f)
                        for (step in listOf("close", "open")) {
                            val before = fab
                            val h = playHit(before, frame.id, at)
                            val after = if (h != null) tapComponent(before, h, at, fit).nodes else before
                            val fb = before.first { it.id == close.id }
                            val fa = after.first { it.id == close.id }
                            report.appendLine("fab $step: hit=${h?.unit?.name} FAB before=(${fb.x},${fb.y}) after=(${fa.x},${fa.y}) items visible after=${after.count { it.parentId == col.id && it.visible } - 1}")
                            val after2 = fit(after).normalized()
                            val fn = after2.first { it.id == close.id }
                            report.appendLine("fab $step after a later relayout: FAB=(${fn.x},${fn.y})")
                            val ids = { l: List<Node> -> l.associate { it.id to it.id } }
                            res += "FAB $step" to listOf(0f, 0.12f, 0.25f, 0.4f, 0.6f, 0.8f, 1f).map { t ->
                                val sc = HashMap<String, Float>()
                                blend(before, after, t, ids(before), ids(after), focus = at, scalesOut = sc) to (sc as Map<String, Float>)
                            }
                            fab = after
                        }
                        // Loading indicator and wavy progress over time
                        val live = inFrame(comp("p-loading", mapOf("size" to "96"), Offset(40f, 40f)) + comp("p-progress", mapOf("wavy" to "true", "width" to "240"), Offset(40f, 200f)) +
                            comp("p-progress", mapOf("type" to "circular", "wavy" to "true", "value" to "70"), Offset(200f, 40f)))
                        res += "live" to listOf(0f, 0.1f, 0.2f, 0.35f, 0.65f, 1.3f, 1.95f).map { t -> liveMotion(live, t) to emptyMap<String, Float>() }
                        val s0 = liveMotion(live, 0f).first { it.name == "Shape" }
                        val s1 = liveMotion(live, 0.5f).first { it.name == "Shape" }
                        report.appendLine("loading t0 pts=${s0.points.size} first=${s0.points.first()}; t0.5 first=${s1.points.first()}")
                        val w0 = liveMotion(live, 0f).first { it.name == "Indicator" }.points.take(3)
                        val w1 = liveMotion(live, 0.3f).first { it.name == "Indicator" }.points.take(3)
                        report.appendLine("wave moves: ${w0 != w1}")
                        res
                    }
                    strips.clear(); strips.addAll(rows)
                    Column(Modifier.fillMaxSize().padding(8.dp)) {
                        rows.forEach { (label, frames) ->
                            Text(label, style = MaterialTheme.typography.labelSmall)
                            Row(Modifier.fillMaxWidth().weight(1f)) {
                                frames.forEach { (list, sc) ->
                                    Canvas(Modifier.weight(1f).fillMaxSize().padding(2.dp).background(Color(0xFFEDE7F3))) {
                                        val k = minOf(size.width / frame.w, size.height / frame.h)
                                        val env = RenderEnv(m, emptyMap(), cache, pixelScale = k, scales = sc)
                                        translate((size.width - frame.w * k) / 2f, (size.height - frame.h * k) / 2f) {
                                            scale(k, k, Offset.Zero) { val tree = buildTree(list); drawNodes(tree[null].orEmpty(), tree, env) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        try {
            var t = 0L
            repeat(3) { scene.render(t).close(); t += 16_000_000L }
            val png = scene.render(t).encodeToData(EncodedImageFormat.PNG) ?: return
            File(out, "play_motion.png").writeBytes(png.bytes)
        } finally {
            scene.close()
        }
        File(out, "play_motion_report.txt").writeText(report.toString())
    }
}
