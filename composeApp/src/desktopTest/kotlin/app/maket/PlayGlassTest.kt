// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import app.maket.editor.GlassMasks
import app.maket.platform.drawGlassLayer
import androidx.compose.ui.graphics.asComposeCanvas
import app.maket.editor.ImageCache
import app.maket.editor.RenderEnv
import app.maket.editor.buildTree
import app.maket.editor.drawNodes
import app.maket.editor.fitTextNodes
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.FillType
import app.maket.model.GradientStop
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.StrokeStyle
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Liquid Glass: pictures of every shape kind and setting, plus checks of the baked rim. */
class PlayGlassTest {
    private val out = File("build/screenshots").apply { mkdirs() }

    private fun backdrop(): List<Node> {
        val l = mutableListOf<Node>()
        l += Node("bg", NodeType.FRAME, "Backdrop", null, 0f, 0f, 1400f, 900f, fills = listOf(
            Fill(type = FillType.LINEAR, angle = 30f, stops = listOf(GradientStop(0f, 0xFFF6D365), GradientStop(0.5f, 0xFFFDA085), GradientStop(1f, 0xFF7F7FD5)))
        ))
        for (i in 0 until 12) l += Node("t$i", NodeType.TEXT, "Line", "bg", 20f + (i % 2) * 40f, 12f + i * 74f, 100f, 60f,
            text = "Liquid Glass · noderaft $i", fontSize = 52f, fontWeight = 800, fills = listOf(Fill(0xFF1A1A2E)))
        for (x in 0 until 24) l += Node("s$x", NodeType.RECT, "Stripe", "bg", x * 60f, 0f, 6f, 900f, fills = listOf(Fill(0xFFFFFFFF)))
        l += Node("c1", NodeType.ELLIPSE, "Dot", "bg", 980f, 520f, 220f, 220f, fills = listOf(Fill(0xFF2EC4B6)))
        l += Node("c2", NodeType.ELLIPSE, "Dot", "bg", 260f, 600f, 160f, 160f, fills = listOf(Fill(0xFFE63946)))
        return l
    }

    private fun glass(vararg mods: (Effect) -> Effect): List<Effect> = listOf(mods.fold(Effect(EffectType.GLASS, blur = 4f)) { e, f -> f(e) })

    private fun scene(): List<Node> = backdrop() + listOf(
        // Default settings on a pill with a faint white fill, like Figma's default
        Node("g1", NodeType.RECT, "Pill", "bg", 80f, 110f, 520f, 150f, cornerRadius = 75f, fills = listOf(Fill(0x14FFFFFF)), effects = glass()),
        // Clear glass, rotated
        Node("g2", NodeType.RECT, "Card", "bg", 700f, 80f, 520f, 300f, rotation = 10f, cornerRadius = 40f, fills = listOf(Fill(0x0AFFFFFF)),
            effects = glass({ it.copy(blur = 0f, refraction = 100f, depth = 28f, dispersion = 70f, angle = 30f) })),
        // Lens: splay 100
        Node("g3", NodeType.ELLIPSE, "Lens", "bg", 120f, 360f, 300f, 300f, effects = glass({ it.copy(blur = 0f, refraction = 100f, splay = 100f, dispersion = 40f) })),
        // Text made of glass
        Node("g4", NodeType.TEXT, "Glass text", "bg", 480f, 420f, 100f, 100f, text = "Glass", fontSize = 220f, fontWeight = 900,
            effects = glass({ it.copy(blur = 0f, depth = 14f, refraction = 100f, light = 100f) })),
        // Star with heavy dispersion and frost
        Node("g5", NodeType.STAR, "Star", "bg", 1020f, 430f, 300f, 300f, fills = listOf(Fill(0x1FFFFFFF)), strokes = listOf(StrokeStyle(0x40FFFFFF, 1f)),
            effects = glass({ it.copy(blur = 12f, dispersion = 100f, depth = 30f) })),
        // A small iOS-like button
        Node("g6", NodeType.RECT, "Button", "bg", 520f, 760f, 220f, 64f, cornerRadius = 32f, fills = listOf(Fill(0x1AFFFFFF)), opacity = 1f,
            effects = glass({ it.copy(depth = 12f, blur = 2f) })),
        Node("g6t", NodeType.TEXT, "Label", "bg", 572f, 775f, 100f, 30f, text = "Continue", fontSize = 26f, fontWeight = 600, fills = listOf(Fill(0xFF1A1A2E))),
    )

    private fun render(name: String, w: Int, h: Int, zoom: Float, focus: Offset, nodes0: List<Node>, report: StringBuilder? = null) {
        val scene = ImageComposeScene(w, h, Density(1f)) {
            val m = rememberTextMeasurer()
            val cache = remember { ImageCache() }
            val nodes = remember { fitTextNodes(nodes0, m) }
            Canvas(Modifier.fillMaxSize()) {
                val tree = buildTree(nodes)
                val env = RenderEnv(m, emptyMap(), cache, pixelScale = zoom)
                translate(size.width / 2f - focus.x * zoom, size.height / 2f - focus.y * zoom) {
                    scale(zoom, zoom, Offset.Zero) { drawNodes(tree[null].orEmpty(), tree, env) }
                }
            }
        }
        try {
            var t = 0L
            repeat(3) { scene.render(t).close(); t += 16_000_000L }
            val t0 = System.nanoTime()
            val frames = 10
            repeat(frames) { scene.render(t).close(); t += 16_000_000L }
            report?.appendLine("$name: ${(System.nanoTime() - t0) / frames / 1_000_000} ms / frame (CPU raster)")
            val data = scene.render(t).encodeToData(EncodedImageFormat.PNG) ?: return
            File(out, "$name.png").writeBytes(data.bytes)
        } finally {
            scene.close()
        }
    }

    @Test
    fun glassShots() {
        val report = StringBuilder()
        // Does the shader compile on this Skia?
        report.appendLine("shader: " + runCatching { org.jetbrains.skia.RuntimeEffect.makeForShader(app.maket.platform.GLASS_SHADER); "ok" }.getOrElse { "FAILED " + it.message })
        // And does a glass layer paint what is behind it?
        run {
            var ok: Boolean? = null
            var px = 0
            val sc = ImageComposeScene(200, 200, Density(1f)) {
                Canvas(Modifier.fillMaxSize()) {
                    val mask = GlassMasks.build(100f, 100f, 20f, 0f) { drawRect(androidx.compose.ui.graphics.Color.Black, Offset.Zero, androidx.compose.ui.geometry.Size(100f, 100f)) }!!
                    val spec = app.maket.platform.GlassSpec(mask, 50f + mask.originX, 50f + mask.originY, 100f, 100f, 1f, 0f, 20f, 20f, 0.5f, 0f, -1f, 0.8f, 0f)
                    ok = drawGlassLayer(androidx.compose.ui.geometry.Rect(50f, 50f, 150f, 150f), spec, 1f) { drawRect(androidx.compose.ui.graphics.Color.Red, Offset.Zero, androidx.compose.ui.geometry.Size(200f, 200f)) }
                }
            }
            try {
                val img = sc.render(0L)
                val bmp = org.jetbrains.skia.Bitmap.makeFromImage(img)
                px = bmp.getColor(100, 100)
                img.close()
            } finally { sc.close() }
            report.appendLine("glass layer: returned=$ok centre=${Integer.toHexString(px)}")
        }
        // Step by step on a bare Skia surface
        run {
            val surf = org.jetbrains.skia.Surface.makeRasterN32Premul(200, 200)
            val r = org.jetbrains.skia.Rect.makeLTRB(48f, 48f, 152f, 152f)
            val rec = org.jetbrains.skia.PictureRecorder()
            val rc = rec.beginRecording(r)
            androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr, rc.asComposeCanvas(), androidx.compose.ui.geometry.Size(200f, 200f)) {
                drawRect(androidx.compose.ui.graphics.Color.Red, Offset.Zero, androidx.compose.ui.geometry.Size(200f, 200f))
            }
            val pic = rec.finishRecordingAsPicture()
            surf.canvas.clear(0)
            surf.canvas.drawPicture(pic)
            report.appendLine("picture drawn: " + Integer.toHexString(surf.makeImageSnapshot().let { org.jetbrains.skia.Bitmap.makeFromImage(it).getColor(100, 100) }) + " ops=" + pic.approximateOpCount)
            val sh = pic.makeShader(org.jetbrains.skia.FilterTileMode.DECAL, org.jetbrains.skia.FilterTileMode.DECAL, org.jetbrains.skia.FilterMode.LINEAR, org.jetbrains.skia.Matrix33.makeTranslate(48f, 48f), r)
            surf.canvas.clear(0)
            surf.canvas.drawRect(r, org.jetbrains.skia.Paint().apply { shader = sh })
            report.appendLine("picture shader: " + Integer.toHexString(surf.makeImageSnapshot().let { org.jetbrains.skia.Bitmap.makeFromImage(it).getColor(100, 100) }))
            fun probe(label: String, shader: org.jetbrains.skia.Shader) {
                surf.canvas.clear(0)
                surf.canvas.drawRect(org.jetbrains.skia.Rect.makeLTRB(0f, 0f, 200f, 200f), org.jetbrains.skia.Paint().apply { this.shader = shader })
                val bm = org.jetbrains.skia.Bitmap.makeFromImage(surf.makeImageSnapshot())
                report.appendLine("$label: " + listOf(20 to 20, 60 to 60, 100 to 100, 140 to 140).joinToString { (x, y) -> Integer.toHexString(bm.getColor(x, y)) })
            }
            val D = org.jetbrains.skia.FilterTileMode.DECAL
            val L = org.jetbrains.skia.FilterMode.LINEAR
            probe("pic none", pic.makeShader(D, D, L, null, null))
            probe("pic tile", pic.makeShader(D, D, L, null, r))
            probe("pic matrix", pic.makeShader(D, D, L, org.jetbrains.skia.Matrix33.makeTranslate(48f, 48f), null))
            probe("pic clamp", pic.makeShader(org.jetbrains.skia.FilterTileMode.CLAMP, org.jetbrains.skia.FilterTileMode.CLAMP, L, null, null))
            probe("pic repeat nearest", pic.makeShader(org.jetbrains.skia.FilterTileMode.REPEAT, org.jetbrains.skia.FilterTileMode.REPEAT, org.jetbrains.skia.FilterMode.NEAREST, null, null))
            // A raster snapshot instead
            val off = org.jetbrains.skia.Surface.makeRasterN32Premul(104, 104)
            off.canvas.translate(-48f, -48f)
            off.canvas.drawPicture(pic)
            val img = off.makeImageSnapshot()
            probe("image", img.makeShader(D, D, org.jetbrains.skia.SamplingMode.LINEAR, org.jetbrains.skia.Matrix33.makeTranslate(48f, 48f)))
            val eff = org.jetbrains.skia.RuntimeEffect.makeForShader("uniform shader content; half4 main(float2 p) { return content.eval(p); }")
            val b = org.jetbrains.skia.RuntimeShaderBuilder(eff)
            b.child("content", sh)
            surf.canvas.clear(0)
            surf.canvas.drawRect(r, org.jetbrains.skia.Paint().apply { shader = b.makeShader(null) })
            report.appendLine("runtime(picture): " + Integer.toHexString(surf.makeImageSnapshot().let { org.jetbrains.skia.Bitmap.makeFromImage(it).getColor(100, 100) }))
            val b2 = org.jetbrains.skia.RuntimeShaderBuilder(eff)
            b2.child("content", org.jetbrains.skia.Shader.makeColor(0xFF00FF00.toInt()))
            surf.canvas.clear(0)
            surf.canvas.drawRect(r, org.jetbrains.skia.Paint().apply { shader = b2.makeShader(null) })
            report.appendLine("runtime(color): " + Integer.toHexString(surf.makeImageSnapshot().let { org.jetbrains.skia.Bitmap.makeFromImage(it).getColor(100, 100) }))
        }
        val all = scene()
        render("glass_all", 1400, 900, 1f, Offset(700f, 450f), all, report)
        render("glass_zoom_pill", 1000, 600, 2.5f, Offset(200f, 185f), all)
        render("glass_zoom_text", 1000, 600, 1.6f, Offset(760f, 540f), all)
        render("glass_zoom_button", 900, 400, 3f, Offset(630f, 792f), all)
        // Light from every side and every setting on its own
        val settings = listOf(
            "default" to { e: Effect -> e },
            "no_light" to { e: Effect -> e.copy(light = 0f) },
            "light_right" to { e: Effect -> e.copy(angle = 90f) },
            "no_refraction" to { e: Effect -> e.copy(refraction = 0f) },
            "deep" to { e: Effect -> e.copy(depth = 60f) },
            "no_dispersion" to { e: Effect -> e.copy(dispersion = 0f) },
            "frost_30" to { e: Effect -> e.copy(blur = 30f) },
            "splay_50" to { e: Effect -> e.copy(splay = 50f) },
        )
        settings.forEach { (n, f) ->
            val list = backdrop() + Node("g", NodeType.RECT, "Glass", "bg", 380f, 260f, 640f, 380f, cornerRadius = 60f, fills = listOf(Fill(0x10FFFFFF)), effects = glass(f))
            render("glass_set_$n", 900, 560, 1f, Offset(700f, 450f), list)
        }
        File(out, "glass_report.txt").writeText(report.toString())
    }

    @Test
    fun rimIsBakedFromTheShape() {
        // A 200 × 100 rectangle with a 20 px bevel
        val m = GlassMasks.build(200f, 100f, 20f, 0f) { drawRect(androidx.compose.ui.graphics.Color.Black, Offset.Zero, androidx.compose.ui.geometry.Size(200f, 100f)) }!!
        fun at(x: Float, y: Float): Int {
            val px = ((x - m.originX) / m.px).toInt()
            val py = ((y - m.originY) / m.px).toInt()
            return m.argb[py * m.w + px]
        }
        val mid = at(100f, 50f)
        assertEquals(255, (mid shr 16) and 0xFF, "the middle is past the rim")
        val left = at(1.5f, 50f)
        assertTrue(((left shr 16) and 0xFF) < 40, "close to the edge the rim starts")
        assertTrue(((left shr 8) and 0xFF) > 165, "at the left edge the bend pulls to the right (inward)")
        val top = at(100f, 1.5f)
        assertTrue((top and 0xFF) > 165, "at the top edge the bend pulls down (inward)")
        val mid2 = at(100f, 50f)
        assertTrue(kotlin.math.abs(((mid2 shr 8) and 0xFF) - 128) < 6 && kotlin.math.abs((mid2 and 0xFF) - 128) < 6, "no bend in the flat middle")
        val halfway = (at(10f, 50f) shr 16) and 0xFF
        assertTrue(halfway in 90..170, "half way through the bevel: $halfway")
    }
}
