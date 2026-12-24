// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import app.maket.editor.EditorState
import app.maket.editor.ImageCache
import app.maket.editor.IosLibrary
import app.maket.editor.LibItem
import app.maket.editor.M3Library
import app.maket.editor.OneUiLibrary
import app.maket.editor.PlayScreen
import app.maket.editor.RenderEnv
import app.maket.editor.buildTree
import app.maket.editor.drawNodes
import app.maket.editor.fitTextNodes
import app.maket.model.normalized
import app.maket.editor.startProps
import app.maket.model.Document
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.model.project3d
import app.maket.model.unionBounds
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import kotlin.math.abs
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertTrue

/** Every component of the library in 3D, and how each is pressed, switched and dragged there in Play mode. */
class Play3dTest {
    private val out = File("build/screenshots").apply { mkdirs() }

    private fun LibItem.laid(m: TextMeasurer): List<Node> {
        val l = fitTextNodes(build(Offset.Zero), m).normalized()
        val roots = l.filter { r -> l.none { it.id == r.parentId } }
        if (roots.size == 1) return l.map { if (it.id == roots[0].id) it.copy(parentId = null, libKey = param?.id ?: key, libProps = if (param != null) startProps() else emptyMap()) else it }
        val b = unionBounds(roots)!!
        return listOf(Node("all-$key", NodeType.GROUP, key, null, b.left, b.top, b.width, b.height, libKey = key.takeUnless { "screen" in it })) + l.map { n -> if (roots.any { it.id == n.id }) n.copy(parentId = "all-$key") else n }
    }

    private val turns: List<(Node) -> Node> = listOf(
        { it.copy(tiltX = 18f, tiltY = -26f, camera = 1000f) },
        { it.copy(tiltX = 18f, tiltY = -26f, camera = 1000f, depth = 16f) },
        { it.copy(tiltX = 18f, tiltY = -26f, camera = 1000f, depth = 18f, bevel = 8f) },
    )

    /** Pictures of everything there is, to be looked at. */
    @Test
    fun everyComponent() {
        val report = StringBuilder()
        for ((lib, items) in listOf("m3" to M3Library, "ios" to IosLibrary, "oui" to OneUiLibrary)) items.chunked(21).forEachIndexed { page, chunk ->
            val cw = 270f; val ch = 210f
            val scene = ImageComposeScene((cw * 9).toInt(), (ch * 7).toInt(), Density(1f)) {
                MaketTheme(mode = ThemeMode.LIGHT) {
                    val m = rememberTextMeasurer(cacheSize = 512)
                    val sets = remember { chunk.map { it.key to it.laid(m) } }
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(Color(0xFFECE6F0))
                        sets.forEachIndexed { i, (key, l) ->
                            val root = l.first { it.parentId == null }
                            for (c in 0..2) {
                                val x = ((i % 3) * 3 + c) * cw; val y = (i / 3) * ch
                                val k = min(min((cw - 50f) / root.w, (ch - 60f) / root.h), 1.6f)
                                val nodes = l.map { if (it.id == root.id) turns[c](it) else it }
                                withTransform({ translate(x + (cw - root.w * k) / 2f, y + 12f + (ch - root.h * k) / 2f); scale(k, k, Offset.Zero); translate(-root.x, -root.y) }) {
                                    val area = Rect(root.x - 2000f, root.y - 2000f, root.x + 3000f, root.y + 3000f)
                                    val t0 = System.nanoTime()
                                    val tree = buildTree(nodes)
                                    val cache = ImageCache()
                                    // (stripes behind, for what is glass)
                                    if (lib != "m3") for (s in 0..7) drawRect(Color(listOf(0xFFFFCDD2, 0xFFBBDEFB, 0xFFC8E6C9, 0xFFFFECB3)[s % 4]), Offset(root.x - 14f / k, root.y + root.h * s / 8f), androidx.compose.ui.geometry.Size(root.w + 28f / k, root.h / 16f))
                                    drawNodes(tree[null].orEmpty(), tree, RenderEnv(m, emptyMap(), cache, pixelScale = k, background = Color(0xFFECE6F0), view = area))
                                    if (c == 2) report.appendLine("$lib $page $key ${"%.0f".format((System.nanoTime() - t0) / 1e6)} ms")
                                }
                            }
                            drawText(m, key, Offset((i % 3) * 3 * cw + 6f, (i / 3) * ch + 2f), TextStyle(color = Color.Black, fontSize = 13.sp))
                        }
                    }
                }
            }
            try {
                scene.render(0L).close()
                File(out, "all3d_${lib}_$page.png").writeBytes(scene.render(16_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            } finally { scene.close() }
        }
        File(out, "all3d_times.txt").writeText(report.toString())
    }

    private class Between : kotlinx.coroutines.CoroutineDispatcher() {
        private val queue = java.util.concurrent.ConcurrentLinkedQueue<kotlinx.coroutines.Runnable>()
        override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: kotlinx.coroutines.Runnable) { queue.add(block) }
        fun run() { var left = 10_000; while (left-- > 0) (queue.poll() ?: return).run() }
    }

    /** Where to touch and, for what is dragged, where to let go (parts of its size). */
    private class Way(val from: Offset, val to: Offset? = null)

    private val ways = mapOf(
        "btn-filled" to Way(Offset(0.5f, 0.5f)), "fab" to Way(Offset(0.5f, 0.5f)), "switch-on" to Way(Offset(0.5f, 0.5f)), "switch" to Way(Offset(0.5f, 0.5f)), "checkbox" to Way(Offset(0.08f, 0.5f)),
        "slider" to Way(Offset(0.5f, 0.5f), Offset(0.85f, 0.5f)), "segmented" to Way(Offset(0.85f, 0.5f)), "navbar" to Way(Offset(0.62f, 0.4f)), "tabs" to Way(Offset(0.85f, 0.4f)), "chip-filter" to Way(Offset(0.78f, 0.5f)),
        "list" to Way(Offset(0.5f, 0.5f)), "card-elevated" to Way(Offset(0.15f, 0.9f)), "m3e-loading" to Way(Offset(0.5f, 0.5f)), "m3e-button-group" to Way(Offset(0.8f, 0.5f)), "m3e-floating-toolbar" to Way(Offset(0.3f, 0.5f)), "m3e-fab-menu" to Way(Offset(0.8f, 0.92f)), "m3e-wavy-slider" to Way(Offset(0.5f, 0.5f), Offset(0.8f, 0.5f)),
        "ios-btn-glass" to Way(Offset(0.5f, 0.5f)), "ios-btn-filled" to Way(Offset(0.5f, 0.5f)), "ios-toggle" to Way(Offset(0.5f, 0.5f)), "ios-slider" to Way(Offset(0.5f, 0.5f), Offset(0.85f, 0.5f)), "ios-tabbar" to Way(Offset(0.45f, 0.5f)), "ios-segmented" to Way(Offset(0.8f, 0.5f)), "ios-stepper" to Way(Offset(0.8f, 0.5f)), "ios-navbar" to Way(Offset(0.08f, 0.3f)),
        "oui-btn" to Way(Offset(0.5f, 0.5f)), "oui-switch" to Way(Offset(0.5f, 0.5f)), "oui-slider" to Way(Offset(0.5f, 0.5f), Offset(0.85f, 0.5f)), "oui-subtabs" to Way(Offset(0.8f, 0.5f)), "oui-chips" to Way(Offset(0.8f, 0.5f)), "oui-fab" to Way(Offset(0.5f, 0.5f)), "oui-stepper" to Way(Offset(0.9f, 0.5f)), "oui-list-settings" to Way(Offset(0.5f, 0.5f)), "oui-tabbar" to Way(Offset(0.6f, 0.5f)), "oui-checkbox" to Way(Offset(0.08f, 0.5f)),
    )

    private class Run(val shots: List<Image>, val ms: List<Double>, val rest: Bitmap, val end: Bitmap, val solid: Rect)

    private fun play(item: LibItem, way: Way, turn: (Node) -> Node): Run {
        var made: List<Node>? = null
        ImageComposeScene(10, 10, Density(1f)) { val m = rememberTextMeasurer(); remember { made = item.laid(m) } }.run { render(0L).close(); close() }
        val l0 = made!!; val r0 = l0.first { it.parentId == null }
        val fw = r0.w + 120f; val fh = r0.h + 140f
        val l = l0.map { n -> n.copy(x = n.x - r0.x + 60f, y = n.y - r0.y + 70f, parentId = n.parentId ?: "screen") }.map { if (it.id == r0.id) turn(it) else it }
        val root = l.first { it.id == r0.id }
        val st = EditorState(Document("d", "3D", listOf(Page("p", "P", nodes = listOf(Node("screen", NodeType.FRAME, "Screen", w = fw, h = fh, fills = listOf(Fill(0xFFF3EDF7)), clip = true)) + l))))
        val between = Between()
        val k = min(1.5f, 700f / fw)
        val w = (fw * k).toInt() + 32; val h = (fh * k).toInt() + 120
        val scene = ImageComposeScene(w, h, Density(1f), coroutineContext = between) { MaketTheme(mode = ThemeMode.LIGHT) { Surface(Modifier.fillMaxSize()) { PlayScreen(remember { st }) { } } } }
        try {
            var t = 0L
            val ms = ArrayList<Double>()
            fun frames(n: Int) = repeat(n) { val a = System.nanoTime(); between.run(); scene.render(t * 1_000_000L).close(); ms += (System.nanoTime() - a) / 1e6; t += 16 }
            // (rests are counted by the clock on the wall)
            fun rest() { frames(20); Thread.sleep(240); frames(3); Thread.sleep(240); frames(3) }
            fun shot() = scene.render(t * 1_000_000L)
            fun at(p: Offset): Offset {
                val q = root.project3d(Offset(root.x + root.w * p.x, root.y + root.h * p.y))
                // The frame is fitted into the window
                val s = min((w - 32f) / fw, (h - 120f) / fh).coerceAtMost(4f)
                return Offset((w - fw * s) / 2f + q.x * s, 16f + (h - 120f - fh * s) / 2f + q.y * s)
            }
            fun touch(type: PointerEventType, p: Offset) = scene.sendPointerEvent(type, p, timeMillis = t, type = PointerType.Touch)
            frames(30); rest(); frames(60)
            val shots = ArrayList<Image>()
            shots += shot(); val a = Bitmap.makeFromImage(shots[0])
            ms.clear()
            touch(PointerEventType.Press, at(way.from)); frames(5); shots += shot(); frames(8); shots += shot()
            if (way.to != null) for (i in 1..10) { touch(PointerEventType.Move, at(way.from + (way.to - way.from) * (i / 10f))); frames(1); if (i == 6) shots += shot() }
            touch(PointerEventType.Release, at(way.to ?: way.from)); frames(4); shots += shot(); frames(6); shots += shot(); frames(30)
            val took = ms.toList()
            rest(); frames(60)
            shots += shot()
            val pts = listOf(Offset(0f, 0f), Offset(1f, 0f), Offset(1f, 1f), Offset(0f, 1f)).map { at(it) }
            return Run(shots, took, a, Bitmap.makeFromImage(shots.last()), Rect(pts.minOf { it.x }, pts.minOf { it.y }, pts.maxOf { it.x }, pts.maxOf { it.y }))
        } finally { scene.close() }
    }

    private fun far(a: Int, b: Int) = maxOf(abs((a shr 16 and 255) - (b shr 16 and 255)), abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255)))
    private fun changed(a: Bitmap, b: Bitmap): Int { var n = 0; for (x in 0 until a.width step 2) for (y in 0 until a.height step 2) if (far(a.getColor(x, y), b.getColor(x, y)) > 14) n++; return n }

    /** Pressing, letting go and dragging: the strip of each, flat above and in 3D under it; the same things happen in both. */
    @Test
    fun pressing() {
        val all = M3Library + IosLibrary + OneUiLibrary
        val list = ways.keys.mapNotNull { k -> all.firstOrNull { it.key == k } }
        val report = StringBuilder(); val wrong = ArrayList<String>()
        report.appendLine("missing: ${ways.keys.filter { k -> all.none { it.key == k } }}")
        for (item in list) {
            val way = ways[item.key]!!
            val runs = listOf<(Node) -> Node>({ it }, turns[1], turns[2]).map { play(item, way, it) }
            val w = runs[0].shots[0].width; val h = runs[0].shots[0].height
            val cols = runs.maxOf { it.shots.size }
            val s = org.jetbrains.skia.Surface.makeRasterN32Premul(cols * (w + 6), 3 * (h + 6))
            s.canvas.clear(0xFFB00020.toInt())
            runs.forEachIndexed { r, run -> run.shots.forEachIndexed { c, i -> s.canvas.drawImage(i, c * (w + 6f), r * (h + 6f)) } }
            File(out, "press3d_${item.key}.png").writeBytes(s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes)
            val c = runs.map { changed(it.rest, it.end) }
            report.appendLine("${item.key.padEnd(24)} changed $c  frame ms " + runs.joinToString(" | ") { r -> val m = r.ms.sorted(); "mid %.1f p95 %.1f max %.1f".format(m[m.size / 2], m[m.size * 95 / 100], m.last()) })
            if ((c[0] > 40) != (c[1] > 40) || (c[0] > 40) != (c[2] > 40)) wrong += "${item.key}: $c"
        }
        File(out, "press3d_report.txt").writeText(report.toString())
        assertTrue(wrong.isEmpty(), "does something else in 3D: $wrong")
    }
}
