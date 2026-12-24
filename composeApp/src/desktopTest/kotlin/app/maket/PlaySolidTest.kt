// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import app.maket.editor.ImageCache
import app.maket.editor.RenderEnv
import app.maket.editor.buildTree
import app.maket.editor.drawNodes
import app.maket.editor.flatFace
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.FillType
import app.maket.model.GradientStop
import app.maket.model.LayerBlend
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.StrokeStyle
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlin.test.Test
import kotlin.test.assertTrue

/** 3D solids with everything they have to get along with: rounded edges, text, frames, effects, glass, blend, opacity. */
class PlaySolidTest {
    private fun grad(vararg c: Long) = Fill(c[0], type = FillType.LINEAR, angle = 60f, stops = c.mapIndexed { i, v -> GradientStop(i / (c.size - 1f), v) })
    private val shadow = Effect(EffectType.DROP_SHADOW, color = 0x59000000, y = 24f, blur = 36f)

    private fun Node.turned(tx: Float, ty: Float, d: Float, b: Float = 0f, gloss: Float = 0f) = copy(tiltX = tx, tiltY = ty, camera = 1000f, depth = d, bevel = b, gloss = gloss, depthShade = 0.5f)

    internal fun scene(): List<Node> {
        val out = mutableListOf<Node>()
        var k = 0
        fun cell(f: (Float, Float) -> List<Node>) { val x = 40f + (k % 5) * 240f; val y = 40f + (k / 5) * 240f; k++; out += f(x, y) }
        fun rect(id: String, x: Float, y: Float, w: Float = 150f, h: Float = 110f, r: Float = 0f, fill: Fill = Fill(0xFF6750A4)) = Node(id, NodeType.RECT, id, null, x, y, w, h, cornerRadius = r, fills = listOf(fill))
        cell { x, y -> listOf(rect("plain", x, y).turned(30f, -35f, 60f)) }
        cell { x, y -> listOf(rect("round", x, y, r = 24f, fill = grad(0xFF6750A4, 0xFFFF8A65)).turned(30f, -35f, 60f, 14f).copy(effects = listOf(shadow))) }
        cell { x, y -> listOf(rect("puffy", x, y, 150f, 150f, 48f, Fill(0xFF4F8DFF)).turned(18f, 24f, 70f, 35f, 0.9f).copy(effects = listOf(shadow))) }
        cell { x, y -> listOf(Node("coin", NodeType.ELLIPSE, "coin", null, x, y, 140f, 140f, fills = listOf(grad(0xFFFFE082, 0xFFFFA000))).turned(10f, 50f, 26f, 5f, 0.7f)) }
        cell { x, y -> listOf(Node("star", NodeType.STAR, "star", null, x, y, 160f, 160f, sides = 5, innerRatio = 0.5f, cornerRadius = 10f, fills = listOf(Fill(0xFFE8437A))).turned(20f, -30f, 40f, 9f, 0.5f)) }
        cell { x, y -> listOf(Node("text", NodeType.TEXT, "text", null, x, y + 30f, 170f, 80f, text = "Ag3D", fontSize = 64f, fontWeight = 700, fills = listOf(Fill(0xFF1A73E8))).turned(20f, -30f, 30f, 3f).copy(effects = listOf(shadow))) }
        cell { x, y ->
            listOf(
                Node("frame", NodeType.FRAME, "frame", null, x, y, 150f, 170f, cornerRadius = 20f, fills = listOf(Fill(0xFFFFFFFF)), strokes = listOf(StrokeStyle(0xFF6750A4, 3f, align = 1)), effects = listOf(shadow)).turned(24f, 32f, 18f, 5f),
                Node("fa", NodeType.RECT, "fa", "frame", x + 14f, y + 14f, 122f, 70f, cornerRadius = 12f, fills = listOf(grad(0xFF7C4DFF, 0xFF18FFFF))),
                Node("fb", NodeType.TEXT, "fb", "frame", x + 14f, y + 96f, 120f, 40f, text = "Карточка", fontSize = 22f, fills = listOf(Fill(0xFF1D1B20))),
            )
        }
        cell { x, y ->
            listOf(
                Node("group", NodeType.GROUP, "group", null, x, y, 150f, 150f).turned(28f, -28f, 36f, 6f),
                Node("ga", NodeType.ELLIPSE, "ga", "group", x, y, 100f, 100f, fills = listOf(Fill(0xFF386A20))),
                Node("gb", NodeType.RECT, "gb", "group", x + 60f, y + 60f, 90f, 90f, cornerRadius = 20f, fills = listOf(Fill(0xFFFFB300))),
            )
        }
        cell { x, y -> listOf(rect("glassb", x - 10f, y + 40f, 180f, 60f, 30f, grad(0xFFFF5252, 0xFF448AFF)), rect("glass", x, y, r = 24f, fill = Fill(0x33FFFFFF)).turned(25f, -30f, 24f, 8f).copy(effects = listOf(Effect(EffectType.GLASS, blur = 6f), shadow))) }
        cell { x, y -> listOf(rect("under", x, y + 30f, 180f, 50f, fill = Fill(0xFF000000)), rect("half", x, y, r = 16f).turned(30f, 30f, 40f, 6f).copy(opacity = 0.5f)) }
        cell { x, y -> listOf(rect("noise", x, y, r = 20f, fill = Fill(0xFF00BFA5)).turned(25f, 25f, 40f, 8f).copy(effects = listOf(Effect(EffectType.NOISE, color = 0x66000000), Effect(EffectType.INNER_SHADOW, color = 0x99000000, y = 6f, blur = 14f)))) }
        cell { x, y -> listOf(rect("blur", x, y, r = 20f, fill = Fill(0xFFFF6D00)).turned(25f, -25f, 40f, 8f).copy(effects = listOf(Effect(EffectType.LAYER_BLUR, blur = 8f)))) }
        cell { x, y -> listOf(rect("tint", x, y, r = 20f, fill = grad(0xFFFF6D00, 0xFFFFEB3B)).turned(25f, -25f, 40f, 8f).copy(effects = listOf(Effect(EffectType.TINT, color = 0xFF00C853, light = 80f)))) }
        cell { x, y -> listOf(rect("bg", x, y + 20f, 180f, 80f, fill = Fill(0xFFFFEB3B)), rect("mult", x, y, r = 20f, fill = Fill(0xFF00B0FF)).turned(25f, -25f, 40f, 8f).copy(blend = LayerBlend.MULTIPLY)) }
        cell { x, y -> listOf(rect("sharp", x, y, 160f, 90f).turned(-30f, 20f, 50f).copy(rotation = 20f, depthColor = 0xFFB3261E)) }
        cell { x, y -> listOf(rect("back", x, y, r = 10f).turned(150f, 20f, 40f, 6f)) }
        cell { x, y -> listOf(rect("flatturn", x, y, r = 24f, fill = grad(0xFF6750A4, 0xFFD0BCFF)).turned(50f, 0f, 0f).copy(effects = listOf(shadow))) }
        cell { x, y -> listOf(Node("ring", NodeType.ELLIPSE, "ring", null, x, y, 150f, 150f, arcRatio = 0.6f, fills = listOf(Fill(0xFFD81B60))).turned(35f, -25f, 40f, 10f, 0.8f)) }
        cell { x, y -> listOf(Node("arc", NodeType.ELLIPSE, "arc", null, x, y, 150f, 150f, arcRatio = 0.5f, arcStart = 20f, arcSweep = 240f, fills = listOf(Fill(0xFF3949AB))).turned(35f, 25f, 30f, 6f)) }
        cell { x, y -> listOf(rect("iso", x, y, 120f, 120f, 12f, Fill(0xFF7CB342)).copy(tiltX = 35f, tiltY = -45f, camera = 0f, depth = 80f, bevel = 10f, depthShade = 0.6f)) }
        // A second set: rounding as big as it goes, corners of their own, glass bodies
        val busy = { x: Float, y: Float, id: String -> listOf(rect(id + "1", x - 14f, y + 20f, 180f, 26f, 13f, Fill(0xFFFF5252)), rect(id + "2", x - 14f, y + 62f, 180f, 26f, 13f, Fill(0xFF448AFF)), rect(id + "3", x + 50f, y - 10f, 24f, 160f, 12f, Fill(0xFFFFB300))) }
        cell { x, y -> listOf(rect("frame90", x, y, 150f, 130f, 0f, Fill(0xFF4F8DFF)).turned(20f, 28f, 60f, 30f, 0.6f)) }
        cell { x, y -> listOf(rect("pillow", x, y, 150f, 130f, 30f, grad(0xFFFF6D00, 0xFFFFEB3B)).turned(20f, 28f, 90f, 75f, 0.6f)) }
        cell { x, y -> listOf(Node("star2", NodeType.STAR, "star2", null, x, y, 160f, 160f, sides = 5, innerRatio = 0.5f, fills = listOf(Fill(0xFFFFB300))).turned(20f, -30f, 60f, 60f, 0.6f)) }
        cell { x, y -> listOf(Node("ball", NodeType.ELLIPSE, "ball", null, x, y, 140f, 140f, fills = listOf(Fill(0xFFE8437A))).turned(10f, 30f, 140f, 70f, 0.8f)) }
        cell { x, y -> listOf(Node("text2", NodeType.TEXT, "text2", null, x, y + 30f, 190f, 80f, text = "Bold", fontSize = 72f, fontWeight = 800, fills = listOf(Fill(0xFF00BFA5))).turned(20f, 24f, 34f, 20f, 0.7f)) }
        cell { x, y -> busy(x, y, "g1") + rect("lens1", x, y, 150f, 130f, 44f, Fill(0x22FFFFFF)).turned(18f, 24f, 44f, 26f).copy(effects = listOf(Effect(EffectType.GLASS, blur = 1f, refraction = 90f))) }
        cell { x, y -> busy(x, y, "g2") + Node("lens2", NodeType.ELLIPSE, "lens2", null, x, y, 140f, 140f, fills = listOf(Fill(0x11FFFFFF))).turned(10f, 20f, 140f, 70f).copy(effects = listOf(Effect(EffectType.GLASS, blur = 0f, refraction = 100f))) }
        cell { x, y -> busy(x, y, "g3") + Node("lens3", NodeType.STAR, "lens3", null, x, y, 160f, 160f, sides = 5, innerRatio = 0.55f, cornerRadius = 14f, fills = listOf(Fill(0x446750A4))).turned(24f, -28f, 44f, 20f).copy(effects = listOf(Effect(EffectType.GLASS, blur = 3f), shadow)) }
        cell { x, y -> busy(x, y, "g4") + rect("jelly", x, y, 150f, 130f, 36f, Fill(0x99E8437A)).turned(20f, 28f, 60f, 20f, 0.6f) }
        cell { x, y -> busy(x, y, "g5") + Node("lens4", NodeType.TEXT, "lens4", null, x - 10f, y + 10f, 190f, 110f, text = "Ag", fontSize = 110f, fontWeight = 800, fills = listOf(Fill(0x22FFFFFF))).turned(16f, 24f, 30f, 12f).copy(effects = listOf(Effect(EffectType.GLASS, blur = 1f))) }
        return out
    }

    /** Google's shapes as thick bodies: lobes and valleys, rounded as far as it goes, plain, glossy and of glass. */
    internal fun shapes(glass: Boolean): List<Node> {
        val out = mutableListOf<Node>()
        val ids = listOf("cookie-4", "cookie-6", "cookie-9", "cookie-12", "flower", "clover-4", "clover-8", "soft-burst", "sunny", "puffy", "heart", "ghostish", "boom", "arrow", "pixel-circle", "gem")
        ids.forEachIndexed { k, id ->
            val x = 50f + (k % 4) * 340f; val y = 50f + (k / 4) * 330f
            if (glass) out += listOf(
                Node("a$id", NodeType.RECT, "", null, x - 20f, y + 40f, 280f, 34f, cornerRadius = 17f, fills = listOf(Fill(0xFFFF5252))),
                Node("b$id", NodeType.RECT, "", null, x - 20f, y + 110f, 280f, 34f, cornerRadius = 17f, fills = listOf(Fill(0xFF448AFF))),
                Node("c$id", NodeType.RECT, "", null, x + 90f, y - 20f, 34f, 270f, cornerRadius = 17f, fills = listOf(Fill(0xFFFFB300))),
            )
            val n = app.maket.editor.ExpressiveShapes.first { it.key == id }.build(230f).copy(id = id, x = x, y = y)
            val t = if (k % 2 == 0) n.turned(24f, -28f, 80f, 40f, 0.7f) else n.turned(-18f, 34f, 90f, 200f, 0.5f)
            out += if (glass) t.copy(fills = listOf(Fill(0x14FFFFFF)), effects = listOf(Effect(EffectType.GLASS, blur = 0.5f, refraction = 90f, light = 100f), shadow)) else t.copy(fills = listOf(if (k % 3 == 0) grad(0xFF6750A4, 0xFFFF8A65) else Fill(0xFF8E7CF0)))
        }
        return out
    }

    @Test
    fun shapesLook() {
        val dir = File("build/screenshots").apply { mkdirs() }
        for (glass in listOf(false, true)) {
            val nodes = shapes(glass)
            val scene = ImageComposeScene(1400, 1380, Density(1f)) {
                MaketTheme(mode = ThemeMode.LIGHT) {
                    val m = rememberTextMeasurer(cacheSize = 64)
                    val cache = ImageCache()
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(Color(0xFFECE6F0))
                        val tree = buildTree(nodes)
                        drawNodes(tree[null].orEmpty(), tree, RenderEnv(m, emptyMap(), cache, pixelScale = 1f, background = Color(0xFFECE6F0)))
                    }
                }
            }
            try {
                val began = System.nanoTime()
                scene.render(0L).close()
                val first = (System.nanoTime() - began) / 1_000_000f
                File(dir, "shapes_${if (glass) "glass" else "solid"}.txt").writeText("16 shapes built and drawn: $first ms\n")
                File(dir, "shapes_${if (glass) "glass" else "solid"}.png").writeBytes(scene.render(16_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            } finally { scene.close() }
        }
    }

    /** The skins of a few figures as numbers, for a closer look at a piece that is wrong. */
    @Test
    fun skins() {
        val dir = File("build/screenshots").apply { mkdirs() }
        for (n in shapes(false).filter { it.id in setOf("cookie-9", "soft-burst", "boom") }) {
            val scene = ImageComposeScene(64, 64, Density(1f)) {
                val m = rememberTextMeasurer(cacheSize = 64)
                Canvas(Modifier.fillMaxSize()) {
                    val s = ImageCache().solids.get(n, n.flatFace(), buildTree(listOf(n)), RenderEnv(m, emptyMap(), ImageCache(), pixelScale = 1f, background = Color.White))!!
                    val v = app.maket.editor.SolidView(n, s)
                    File(dir, "skin_${n.id}.txt").writeText(listOf(s.x.joinToString(" "), s.y.joinToString(" "), s.z.joinToString(" "), v.x.joinToString(" "), v.y.joinToString(" "), v.z.joinToString(" "), s.at.joinToString(" "), s.normal.joinToString(" "), s.quad.joinToString(" "), s.part.joinToString(" "), s.spare.joinToString(" ") { if (it) "1" else "0" }, v.order(true, v.facing).joinToString(" "), s.px.joinToString(" "), s.py.joinToString(" "), s.face.joinToString(";") { it.joinToString(" ") }).joinToString("\n"))
                }
            }
            scene.render(0L).close(); scene.close()
        }
    }

    /** How long one frame takes while a figure is being turned: the outline is kept, only its points move. */
    @Test
    fun turningReport() {
        val dir = File("build/screenshots").apply { mkdirs() }
        val sb = StringBuilder()
        for (id in listOf("circle", "cookie-9", "cookie-12", "flower", "puffy", "burst")) for (glass in listOf(false, true)) {
            var tilt by androidx.compose.runtime.mutableStateOf(0f)
            val n = app.maket.editor.ExpressiveShapes.first { it.key == id }.build(230f).copy(id = id, x = 40f, y = 40f).turned(20f, 0f, 80f, 40f, 0.7f).let { if (glass) it.copy(fills = listOf(Fill(0x14FFFFFF)), effects = listOf(Effect(EffectType.GLASS, blur = 0.5f, refraction = 90f, light = 100f))) else it }
            val scene = ImageComposeScene(320, 320, Density(1f)) {
                val m = rememberTextMeasurer(cacheSize = 64)
                val cache = androidx.compose.runtime.remember { ImageCache() }
                Canvas(Modifier.fillMaxSize()) {
                    val tree = buildTree(listOf(n.copy(tiltY = tilt)))
                    drawNodes(tree[null].orEmpty(), tree, RenderEnv(m, emptyMap(), cache, pixelScale = 1f, background = Color(0xFFECE6F0)))
                }
            }
            try {
                var t = 0L
                repeat(15) { tilt = it * 2f; scene.render(t).close(); t += 16_000_000L }
                val began = System.nanoTime()
                repeat(20) { tilt = 30f - it * 3f; scene.render(t).close(); t += 16_000_000L }
                sb.appendLine("$id ${if (glass) "glass" else "solid"}: ${(System.nanoTime() - began) / 20 / 100_000 / 10f} ms")
            } finally { scene.close() }
        }
        File(dir, "solid_turning.txt").writeText(sb.toString())
    }

    /** A cut-out picture as a body: a leaf with a hole and thin twigs, big as a photo. How it looks, how long it takes to make and to turn. */
    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    @Test
    fun cutOuts() {
        val dir = File("build/screenshots").apply { mkdirs() }
        val side = 1400
        val b = org.jetbrains.skia.Surface.makeRasterN32Premul(side, side)
        val p = org.jetbrains.skia.Paint().apply { isAntiAlias = true }
        val path = org.jetbrains.skia.Path()
        for (k in 0..720) { val a = k * Math.PI / 360; val r = 480 + 110 * Math.sin(a * 7) + 30 * Math.sin(a * 31); val x = (700 + r * Math.cos(a)).toFloat(); val y = (700 + r * Math.sin(a)).toFloat(); if (k == 0) path.moveTo(x, y) else path.lineTo(x, y) }
        path.closePath(); path.addCircle(780f, 640f, 150f); path.fillMode = org.jetbrains.skia.PathFillMode.EVEN_ODD
        p.shader = org.jetbrains.skia.Shader.makeLinearGradient(100f, 100f, 1300f, 1300f, intArrayOf(0xFF2E7D32.toInt(), 0xFFFFC107.toInt(), 0xFFE91E63.toInt()))
        b.canvas.drawPath(path, p)
        val png = b.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
        val images = mapOf("leaf" to kotlin.io.encoding.Base64.Default.encode(png))
        val n = Node("c", NodeType.IMAGE, "Cut-out", null, 100f, 100f, 420f, 420f, imageId = "leaf").turned(-14f, 26f, 46f, b = 10f, gloss = 0.4f)
        var node by androidx.compose.runtime.mutableStateOf(n)
        val scene = ImageComposeScene(620, 620, Density(1f)) {
            MaketTheme(mode = ThemeMode.LIGHT) {
                val m = rememberTextMeasurer(cacheSize = 64)
                val cache = androidx.compose.runtime.remember { ImageCache() }
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Color(0xFFECE6F0))
                    val tree = buildTree(listOf(node))
                    drawNodes(tree[null].orEmpty(), tree, RenderEnv(m, images, cache, pixelScale = 1f, background = Color(0xFFECE6F0)))
                }
            }
        }
        try {
            var t = 0L
            val t0 = System.nanoTime(); repeat(40) { scene.render(t).close(); t += 16_000_000L; Thread.sleep(10) }
            val first = (System.nanoTime() - t0) / 1e6
            File(dir, "cutout_1.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            val turn = ArrayList<Double>()
            repeat(60) { node = n.copy(tiltY = 26f - it * 1.6f); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); val s0 = System.nanoTime(); scene.render(t).close(); turn += (System.nanoTime() - s0) / 1e6; t += 16_000_000L }
            File(dir, "cutout_2.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            val thick = ArrayList<Double>()
            repeat(10) { node = n.copy(depth = 20f + it * 6f); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); val s0 = System.nanoTime(); scene.render(t).close(); thick += (System.nanoTime() - s0) / 1e6; t += 16_000_000L }
            // (rough while the slider moves, whole again a moment later, by itself)
            File(dir, "cutout_3.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            Thread.sleep(320); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); t += 16_000_000L; scene.render(t).close(); t += 16_000_000L
            File(dir, "cutout_4.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            File(dir, "cutout.txt").writeText("first 40 frames (with 400 ms of waiting): ${first.toInt()} ms\nturning, median / slowest: ${turn.sorted()[30]} / ${turn.max()} ms\nthickness: ${thick.sorted()[5]} / ${thick.max()} ms\n")
        } finally { scene.close() }
    }

    @Test
    fun solidsLook() {
        val dir = File("build/screenshots").apply { mkdirs() }
        val nodes = scene()
        val scene = ImageComposeScene(1240, 1480, Density(1f)) {
            MaketTheme(mode = ThemeMode.LIGHT) {
                val m = rememberTextMeasurer(cacheSize = 64)
                val cache = ImageCache()
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Color(0xFFECE6F0))
                    val tree = buildTree(nodes)
                    drawNodes(tree[null].orEmpty(), tree, RenderEnv(m, emptyMap(), cache, pixelScale = 1f, background = Color(0xFFECE6F0)))
                }
            }
        }
        try {
            var t = 0L
            repeat(3) { scene.render(t).close(); t += 16_000_000L }
            val began = System.nanoTime()
            repeat(20) { scene.render(t).close(); t += 16_000_000L }
            File(dir, "solid_report.txt").writeText("30 solids, one frame: ${(System.nanoTime() - began) / 20 / 1_000_000f} ms\n")
            val img = scene.render(t)
            File(dir, "solids.png").writeBytes(img.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            // Something is drawn in every cell
            val bmp = org.jetbrains.skia.Bitmap.makeFromImage(img)
            for (i in 0 until 30) {
                var other = 0
                for (dx in 0 until 160 step 8) for (dy in 0 until 160 step 8) if (bmp.getColor(40 + (i % 5) * 240 + dx, 40 + (i / 5) * 240 + dy) != 0xFFECE6F0.toInt()) other++
                assertTrue(other > 40, "cell $i is empty")
            }
        } finally { scene.close() }
    }
}
