// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import app.maket.editor.ImageCache
import app.maket.editor.RenderEnv
import app.maket.editor.buildTree
import app.maket.editor.drawNodes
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
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/** Liquid Glass on every kind of 3D layer, next to the same layer flat; and 3D together with everything else. */
class PlayGlass3dTest {
    private val glass = Effect(EffectType.GLASS, blur = 2f, depth = 18f, refraction = 80f, light = 80f, dispersion = 30f)
    private val bg = Color(0xFFECE6F0)

    private fun stripes(x: Float, y: Float, id: String) = listOf(
        Node("$id-a", NodeType.RECT, "", null, x - 14f, y + 18f, 180f, 22f, fills = listOf(Fill(0xFFFF5252))),
        Node("$id-b", NodeType.RECT, "", null, x - 14f, y + 56f, 180f, 22f, fills = listOf(Fill(0xFF448AFF))),
        Node("$id-c", NodeType.RECT, "", null, x - 14f, y + 94f, 180f, 22f, fills = listOf(Fill(0xFF00BFA5))),
        Node("$id-d", NodeType.RECT, "", null, x + 40f, y - 12f, 22f, 170f, fills = listOf(Fill(0xFFFFB300))),
        Node("$id-e", NodeType.RECT, "", null, x + 96f, y - 12f, 22f, 170f, fills = listOf(Fill(0xFF6750A4))),
    )

    private fun draw(nodes: List<Node>, w: Int, h: Int, images: Map<String, String> = emptyMap(), name: String? = null): org.jetbrains.skia.Bitmap {
        val scene = ImageComposeScene(w, h, Density(1f)) {
            MaketTheme(mode = ThemeMode.LIGHT) {
                val m = rememberTextMeasurer(cacheSize = 64)
                val cache = ImageCache()
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(bg)
                    val tree = buildTree(nodes)
                    drawNodes(tree[null].orEmpty(), tree, RenderEnv(m, images, cache, pixelScale = 1f, background = bg, view = androidx.compose.ui.geometry.Rect(0f, 0f, w.toFloat(), h.toFloat())))
                }
            }
        }
        try {
            scene.render(0L).close()
            val img = scene.render(16_000_000L)
            if (name != null) File(File("build/screenshots").apply { mkdirs() }, "$name.png").writeBytes(img.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            return org.jetbrains.skia.Bitmap.makeFromImage(img)
        } finally { scene.close() }
    }

    private fun kinds(x: Float, y: Float): List<Node> {
        val f = listOf(Fill(0x14FFFFFF))
        return listOf(
            Node("card", NodeType.RECT, "", null, x, y, 150f, 130f, cornerRadius = 32f, fills = f),
            Node("square", NodeType.RECT, "", null, x, y, 150f, 130f, fills = f),
            Node("empty", NodeType.RECT, "", null, x, y, 150f, 130f, cornerRadius = 32f),
            Node("circle", NodeType.ELLIPSE, "", null, x, y, 140f, 140f, fills = f),
            Node("oval", NodeType.ELLIPSE, "", null, x, y + 15f, 150f, 100f, fills = f),
            Node("star", NodeType.STAR, "", null, x, y, 150f, 150f, sides = 5, innerRatio = 0.6f, cornerRadius = 12f, fills = f),
            Node("text", NodeType.TEXT, "", null, x - 8f, y, 170f, 130f, text = "Ag", fontSize = 110f, fontWeight = 800, fills = f),
            Node("clearText", NodeType.TEXT, "", null, x - 8f, y, 170f, 130f, text = "Ag", fontSize = 110f, fontWeight = 800),
            Node("stroke", NodeType.RECT, "", null, x, y, 150f, 130f, cornerRadius = 32f, fills = f, strokes = listOf(StrokeStyle(0x99FFFFFF, 2f, align = 1))),
            Node("frame", NodeType.FRAME, "", null, x, y, 150f, 130f, cornerRadius = 24f, fills = f),
        ).map { it.copy(effects = listOf(glass)) }
    }

    @Test
    fun everyKind() {
        val turns: List<(Node) -> Node> = listOf(
            { it },
            { it.copy(tiltX = 25f, tiltY = -30f, camera = 900f) },
            { it.copy(tiltX = 25f, tiltY = -30f, camera = 900f, depth = 30f) },
            { it.copy(tiltX = 25f, tiltY = -30f, camera = 900f, depth = 40f, bevel = 16f) },
            { it.copy(depth = 30f, camera = 900f) },
            { it.copy(tiltX = 20f, tiltY = 160f, camera = 900f, depth = 24f, rotation = 12f) },
        )
        val out = mutableListOf<Node>()
        val n = kinds(0f, 0f).size
        for (r in turns.indices) for (k in 0 until n) {
            val x = 40f + k * 220f; val y = 40f + r * 220f
            out += stripes(x, y, "s$r-$k")
            out += turns[r](kinds(x, y)[k]).let { it.copy(id = it.id + r) }
        }
        val b = draw(out, 40 + n * 220, 40 + turns.size * 220, name = "glass3d")
        // Glass always bends: inside each layer something differs from the bare stripes
        val bare = draw(out.filter { "-" in it.id }, 40 + n * 220, 40 + turns.size * 220)
        for (r in turns.indices) for (k in 0 until n) {
            var other = 0
            for (dx in 10 until 140 step 5) for (dy in 10 until 130 step 5) { val px = 40 + k * 220 + dx; val py = 40 + r * 220 + dy; if (far(b.getColor(px, py), bare.getColor(px, py)) > 24) other++ }
            assertTrue(other > 40, "row $r, ${kinds(0f, 0f)[k].id}: no glass ($other)")
        }
    }

    private fun far(a: Int, b: Int) = maxOf(abs((a shr 16 and 255) - (b shr 16 and 255)), abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255)))

    /** A layer turned by next to nothing looks as it does flat: its glass is the same glass. */
    @Test
    fun hardlyTurnedIsTheSame() {
        for (k in kinds(40f, 40f).filter { it.id in setOf("card", "square", "circle", "star", "frame", "stroke") }) {
            val flat = draw(stripes(40f, 40f, "s") + k, 240, 240)
            val turned = draw(stripes(40f, 40f, "s") + k.copy(tiltY = 0.05f), 240, 240)
            var sum = 0L; var worst = 0
            for (x in 0 until 240) for (y in 0 until 240) { val d = far(flat.getColor(x, y), turned.getColor(x, y)); sum += d; if (d > 60) worst++ }
            println("${k.id}: mean ${sum / 57600f}, far $worst")
            assertTrue(sum / 57600f < 1.2f && worst < 250, "${k.id} changes when it starts to turn: mean ${sum / 57600f}, far $worst")
        }
    }

    /** Whole components in 3D: what is glass or frosted in them stays so, with the page behind it. */
    @Test
    fun components() {
        val keys = listOf("ios-tabbar", "ios-btn-glass", "ios-navbar", "ios-sheet", "ios-glass-card", "oui-gallery-menu", "fab", "btn-elevated", "card-elevated")
        val all = app.maket.editor.IosLibrary + app.maket.editor.OneUiLibrary + app.maket.editor.M3Library
        val frosted = app.maket.editor.OneUiLibrary.filter { i -> i.build(androidx.compose.ui.geometry.Offset.Zero).any { n -> n.effects.any { it.type == EffectType.BACKGROUND_BLUR } } }.map { it.key }.take(4)
        val items = (keys + frosted).distinct().mapNotNull { k -> all.firstOrNull { it.key == k } }
        val turns: List<(Node) -> Node> = listOf({ it }, { it.copy(tiltX = 25f, tiltY = -30f, camera = 900f) }, { it.copy(tiltX = 25f, tiltY = -30f, camera = 900f, depth = 24f) }, { it.copy(tiltX = 25f, tiltY = -30f, camera = 900f, depth = 30f, bevel = 10f) })
        val out = mutableListOf<Node>(); val under = mutableListOf<Node>(); val tops = ArrayList<Float>(); val sizes = ArrayList<androidx.compose.ui.geometry.Size>()
        var y = 30f
        for ((r, item) in items.withIndex()) {
            val built = item.build(androidx.compose.ui.geometry.Offset.Zero); val root = built.first { it.parentId == null }
            val h = root.h.coerceAtMost(420f); tops += y; sizes += androidx.compose.ui.geometry.Size(root.w, root.h)
            for (c in turns.indices) {
                val x = 40f + c * 480f; val id = "$r-$c-"
                for (s in 0 until (h / 30f).toInt() + 2) under += Node("$id-s$s", NodeType.RECT, "", null, x - 20f, y - 10f + s * 30f, 440f, 14f, fills = listOf(Fill(listOf(0xFFFF5252, 0xFF448AFF, 0xFF00BFA5, 0xFFFFB300)[s % 4])))
                val moved = built.map { it.copy(id = id + it.id, parentId = it.parentId?.let { p -> id + p }, x = it.x - root.x + x, y = it.y - root.y + y) }
                out += under.filter { it.id.startsWith("$id-s") } + moved.map { if (it.parentId == null) turns[c](it) else it }
            }
            y += h + 70f
        }
        draw(out, 1960, y.toInt(), name = "components3d")
        println("components in 3D: " + items.joinToString { it.key })
        // A bar turned by next to nothing looks as it does flat
        val bar = all.first { it.key == "ios-tabbar" }.build(androidx.compose.ui.geometry.Offset(20f, 40f))
        val lines = (0..8).map { Node("l$it", NodeType.RECT, "", null, 0f, it * 24f, 460f, 10f, fills = listOf(Fill(if (it % 2 == 0) 0xFFFF5252 else 0xFF448AFF))) }
        val flat = draw(lines + bar, 460, 200); val turned = draw(lines + bar.map { if (it.parentId == null) it.copy(tiltY = 0.05f) else it }, 460, 200)
        var worst = 0
        for (px in 0 until 460) for (py in 0 until 200) if (far(flat.getColor(px, py), turned.getColor(px, py)) > 60) worst++
        println("tab bar hardly turned: $worst pixels differ")
        assertTrue(worst < 900, "the tab bar's glass changes when it starts to turn: $worst")
    }

    /** 3D with everything it can meet. */
    @Test
    fun company() {
        val out = mutableListOf<Node>()
        var i = 0
        fun cell(f: (Float, Float) -> List<Node>) { val x = 50f + (i % 6) * 230f; val y = 50f + (i / 6) * 230f; i++; out += f(x, y) }
        fun t(n: Node, d: Float = 0f, b: Float = 0f) = n.copy(tiltX = 25f, tiltY = -30f, camera = 900f, depth = d, bevel = b)
        fun card(id: String, x: Float, y: Float, vararg e: Effect) = Node(id, NodeType.RECT, id, null, x, y, 150f, 130f, cornerRadius = 24f, fills = listOf(Fill(0xFF8E7CF0)), effects = e.toList())
        cell { x, y -> stripes(x, y, "k1") + t(card("bb", x, y).copy(fills = listOf(Fill(0x33FFFFFF)), effects = listOf(Effect(EffectType.BACKGROUND_BLUR, blur = 12f)))) }
        cell { x, y -> stripes(x, y, "k2") + t(card("bp", x, y).copy(fills = listOf(Fill(0x33FFFFFF)), effects = listOf(Effect(EffectType.BACKGROUND_BLUR, blur = 16f, progressive = true))), 20f) }
        cell { x, y -> stripes(x, y, "k3") + t(card("g3", x, y).copy(fills = listOf(Fill(0x14FFFFFF)), opacity = 0.5f, effects = listOf(glass)), 20f) }
        cell { x, y -> stripes(x, y, "k4") + t(card("g4", x, y).copy(fills = listOf(Fill(0x14FFFFFF)), effects = listOf(glass, Effect(EffectType.DROP_SHADOW, color = 0x66000000, y = 16f, blur = 24f))), 20f) }
        // flat glass over a 3D body, 3D glass over 3D glass
        cell { x, y -> stripes(x, y, "k5") + t(card("s5", x, y), 40f, 12f) + Node("g5", NodeType.RECT, "", null, x + 40f, y + 40f, 120f, 90f, cornerRadius = 30f, fills = listOf(Fill(0x14FFFFFF)), effects = listOf(glass)) }
        cell { x, y -> stripes(x, y, "k6") + t(card("s6", x, y).copy(fills = listOf(Fill(0x336750A4)), effects = listOf(glass.copy(blur = 8f))), 20f) + t(Node("g6", NodeType.ELLIPSE, "", null, x + 50f, y + 40f, 90f, 90f, fills = listOf(Fill(0x14FFFFFF)), effects = listOf(glass))) }
        // glass inside a turned frame
        cell { x, y -> listOf(t(Node("f7", NodeType.FRAME, "", null, x, y, 150f, 150f, cornerRadius = 20f, fills = listOf(Fill(0xFFFFD8E4))), 14f), Node("f7a", NodeType.ELLIPSE, "", "f7", x + 10f, y + 10f, 90f, 90f, fills = listOf(Fill(0xFF6750A4))), Node("f7b", NodeType.RECT, "", "f7", x + 40f, y + 50f, 100f, 80f, cornerRadius = 24f, fills = listOf(Fill(0x14FFFFFF)), effects = listOf(glass))) }
        cell { x, y -> listOf(t(Node("f8", NodeType.FRAME, "", null, x, y, 150f, 150f, cornerRadius = 20f, fills = listOf(Fill(0xFFD0BCFF)))), t(Node("f8a", NodeType.RECT, "", "f8", x + 30f, y + 30f, 90f, 90f, cornerRadius = 16f, fills = listOf(Fill(0xFFFF8A65))), 20f, 6f)) }
        cell { x, y -> stripes(x, y, "k9") + t(card("m9", x, y).copy(blend = LayerBlend.MULTIPLY)) }
        cell { x, y -> listOf(t(card("ma", x, y).copy(isMask = false, fills = listOf(Fill(0xFF000000, type = FillType.RADIAL, stops = listOf(GradientStop(0f, 0xFFFFE082), GradientStop(1f, 0xFFE8437A))))), 30f)) }
        cell { x, y -> listOf(t(card("noi", x, y, Effect(EffectType.NOISE, color = 0x66000000), Effect(EffectType.INNER_SHADOW, color = 0x99000000, y = 6f, blur = 14f)))) }
        cell { x, y -> listOf(t(card("lb", x, y, Effect(EffectType.LAYER_BLUR, blur = 6f)))) }
        cell { x, y -> listOf(t(card("ti", x, y, Effect(EffectType.TINT, color = 0xFF00C853, light = 80f)))) }
        cell { x, y -> listOf(t(card("ds", x, y, Effect(EffectType.DROP_SHADOW, color = 0x66000000, y = 16f, blur = 24f, spread = 6f)))) }
        cell { x, y -> listOf(t(Node("line", NodeType.LINE, "", null, x, y + 60f, 150f, 0f, points = listOf(app.maket.model.Pt(0f, 0f), app.maket.model.Pt(150f, 0f)), strokes = listOf(StrokeStyle(0xFF6750A4, 10f))), 20f)) }
        cell { x, y -> listOf(t(Node("open", NodeType.PATH, "", null, x, y, 150f, 120f, points = listOf(app.maket.model.Pt(0f, 100f), app.maket.model.Pt(70f, 0f), app.maket.model.Pt(150f, 120f)), strokes = listOf(StrokeStyle(0xFFE8437A, 8f))), 20f)) }
        cell { x, y -> listOf(t(card("out", x, y).copy(strokes = listOf(StrokeStyle(0xFF1D1B20, 8f, align = 2))), 24f)) }
        cell { x, y -> listOf(t(card("flip", x, y).copy(cornerRadii = listOf(0f, 60f, 0f, 60f), rotation = 25f, flipX = true), 24f)) }
        val b = draw(out, 1430, 50 + ((i + 5) / 6) * 230, name = "company3d")
        for (c in 0 until i) {
            var other = 0
            for (dx in 0 until 150 step 5) for (dy in 0 until 140 step 5) if (far(b.getColor(50 + (c % 6) * 230 + dx, 50 + (c / 6) * 230 + dy), 0xFFECE6F0.toInt()) > 8) other++
            assertTrue(other > 30, "cell $c is empty")
        }
    }
}
