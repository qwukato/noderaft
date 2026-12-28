// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.editor.ImageCache
import app.maket.editor.importSvg
import app.maket.editor.inReadingOrder
import app.maket.editor.measurerApart
import app.maket.editor.pagesApart
import app.maket.editor.renderPng
import app.maket.editor.renderSvg
import app.maket.model.Document
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What comes in from SVG and what goes out: as a browser shows it, by the colour of a few points. */
class InOutTest {
    private val white = Node("bg0", NodeType.FRAME, "bg", null, 0f, 0f, 200f, 200f, fills = listOf(Fill(0xFFFFFFFF)))
    private fun paint(nodes: List<Node>, images: Map<String, String> = emptyMap()): BufferedImage {
        val all = listOf(white) + nodes.map { if (it.parentId == null) it.copy(parentId = "bg0") else it }
        val doc = Document("d", "D", listOf(Page("p", "P", nodes = all)), images = images)
        return javax.imageio.ImageIO.read(renderPng(listOf(all[0]), doc, all, measurerApart(), ImageCache(), 1f)!!.inputStream())
    }
    private fun svg(inside: String): BufferedImage = importSvg("""<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="200" height="200" viewBox="0 0 200 200">$inside</svg>""", "t")!!.let { paint(it.nodes, it.images) }
    private fun BufferedImage.at(x: Int, y: Int, c: Int) { val p = getRGB(x, y); for (s in listOf(0, 8, 16)) assertTrue(abs((p shr s and 255) - (c shr s and 255)) < 14, "$x,$y is ${Integer.toHexString(p)}, not ${Integer.toHexString(c)}") }

    @Test
    fun cutsAndMasks() {
        svg("""<defs><clipPath id="c"><rect x="10" y="10" width="40" height="40"/><circle cx="140" cy="140" r="50"/></clipPath></defs><rect width="200" height="200" fill="#ff0000" clip-path="url(#c)"/>""").run { at(20, 20, 0xFF0000); at(140, 140, 0xFF0000); at(80, 30, 0xFFFFFF); at(93, 93, 0xFFFFFF) }
        svg("""<defs><linearGradient id="l"><stop offset="0" stop-color="#fff"/><stop offset="1" stop-color="#000"/></linearGradient><mask id="m"><rect width="200" height="100" fill="url(#l)"/><rect y="100" width="200" height="100" fill="white"/><circle cx="100" cy="150" r="30" fill="black"/></mask></defs><rect width="200" height="200" fill="#0000ff" mask="url(#m)"/>""")
            .run { at(3, 50, 0x0303FF); at(197, 50, 0xFCFCFF); at(20, 150, 0x0000FF); at(100, 150, 0xFFFFFF) }
    }

    @Test
    fun symbolsMarkersStylesAndTiles() {
        svg("""<symbol id="s" viewBox="0 0 10 10"><rect width="10" height="10"/></symbol><use href="#s" x="100" y="100" width="80" height="80" fill="#00ff00"/>""").run { at(105, 105, 0x00FF00); at(175, 175, 0x00FF00); at(95, 95, 0xFFFFFF) }
        svg("""<style>g rect{fill:#ff0000} #a{fill:#0000ff} rect{fill:#00ff00}</style><rect width="50" height="50"/><g><rect x="60" width="50" height="50"/><rect id="a" x="120" width="50" height="50"/></g>""").run { at(20, 20, 0x00FF00); at(80, 20, 0xFF0000); at(140, 20, 0x0000FF) }
        svg("""<defs><marker id="m" viewBox="0 0 10 10" refX="5" refY="5" markerWidth="6" markerHeight="6"><rect width="10" height="10" fill="#ff0000"/></marker></defs><path d="M20 100H150" stroke="#000" stroke-width="4" marker-end="url(#m)"/>""").run { at(158, 108, 0xFF0000); at(60, 100, 0); at(60, 110, 0xFFFFFF) }
        svg("""<defs><pattern id="p" width="40" height="40" patternUnits="userSpaceOnUse"><rect width="20" height="20" fill="#ff0000"/></pattern></defs><rect x="10" y="10" width="180" height="180" fill="url(#p)"/>""").run { at(15, 15, 0xFF0000); at(30, 15, 0xFFFFFF); at(50, 50, 0xFF0000); at(70, 50, 0xFFFFFF); at(130, 130, 0xFF0000) }
    }

    @Test
    fun wordsKeepTheirOrderAndColours() {
        val r = importSvg("""<!DOCTYPE svg [<!ENTITY who "мир">]><svg xmlns="http://www.w3.org/2000/svg" width="200" height="200"><text x="100" y="50" text-anchor="middle" font-size="20">Привет, <tspan fill="#f00" font-weight="bold">&who;</tspan> тут<tspan x="100" dy="24">ниже</tspan></text></svg>""", "t")!!
        val t = r.nodes.first { it.type == NodeType.TEXT }
        assertEquals("Привет, мир тут\nниже", t.text); val s = t.spans.single(); assertEquals("мир", t.text.substring(s.start, s.end)); assertEquals(0xFFFF0000, s.color); assertEquals(700, s.weight)
        assertTrue(abs(t.x + t.w / 2f - 100f) < 1.5f, "${t.x} ${t.w}")
    }

    @Test
    fun aGroupFadesAsAWhole() {
        val g = Node("g", NodeType.GROUP, "g", null, 20f, 20f, 150f, 150f, opacity = 0.5f)
        fun r(id: String, x: Float, c: Long) = Node(id, NodeType.RECT, id, "g", x, x, 100f, 100f, fills = listOf(Fill(c)))
        paint(listOf(g, r("a", 20f, 0xFFFF0000), r("b", 70f, 0xFF0000FF))).run { at(30, 30, 0xFF8080); at(100, 100, 0x8080FF); at(160, 160, 0x8080FF) }
    }

    @Test
    fun lettersMaskAndGoOutAsShapes() {
        val g = Node("g", NodeType.GROUP, "g", null, 0f, 0f, 200f, 200f)
        val m = Node("m", NodeType.TEXT, "m", "g", 0f, 0f, 200f, 170f, text = "I", fontSize = 160f, fontWeight = 900, isMask = true, fills = listOf(Fill(0xFF000000)))
        val r = Node("r", NodeType.RECT, "r", "g", 0f, 0f, 200f, 200f, fills = listOf(Fill(0xFFFF0000)))
        val pic = paint(listOf(g, m, r)); val red = (0 until 200).count { pic.getRGB(it, 100) and 0xFFFFFF == 0xFF0000 }
        assertTrue(red in 8..80, "$red")
        val all = listOf(g, m, r); val doc = Document("d", "D", listOf(Page("p", "P", nodes = all)))
        val s = renderSvg(listOf(g), doc, all, curves = true)!!.decodeToString()
        assertTrue("<mask" in s && "mask-type:alpha" in s && "<text" !in s && "<image" !in s, s)
        // …and back in: the same picture
        val back = importSvg(s, "b")!!; val again = paint(back.nodes.map { it.copy(x = it.x, y = it.y) }, back.images)
        val now = (0 until 200).count { again.getRGB(it, 100) and 0xFFFFFF == 0xFF0000 }
        assertTrue(abs(now - red) <= 3, "$red, then $now: $s ${back.nodes.map { listOf(it.type, it.isMask, it.x, it.y, it.w, it.h, it.fills) }}")
    }

    @Test
    fun severalScreensAreAPdfOfPages() {
        fun f(id: String, x: Float, y: Float, w: Float) = Node(id, NodeType.FRAME, id, null, x, y, w, 100f, fills = listOf(Fill(0xFF2E7D45)))
        val all = listOf(f("c", 0f, 300f, 60f), f("b", 200f, 10f, 80f), f("a", 0f, 0f, 100f))
        assertEquals(listOf("a", "b", "c"), inReadingOrder(all).map { it.id })
        val pdf = assertNotNull(runBlocking { pagesApart(all, Document("d", "D", listOf(Page("p", "P", nodes = all))), all) }); val t = String(pdf, Charsets.ISO_8859_1)
        assertEquals(listOf("100.0", "80.0", "60.0"), Regex("MediaBox\\[0 0 ([\\d.]+)").findAll(t).map { it.groupValues[1] }.toList()); assertTrue("/Count 3" in t)
        // (each thing is where the table says)
        val at = Regex("(\\d{10}) 00000 n").findAll(t).map { it.groupValues[1].toInt() }.toList(); assertEquals(11, at.size)
        at.forEachIndexed { i, o -> assertTrue(t.startsWith("${i + 1} 0 obj", o), "$i") }
        java.io.File("/tmp/pages.pdf").takeIf { java.io.File("/tmp/run").exists() }?.writeBytes(pdf)
    }

    @Test
    fun aLayersBlurFadesAway() {
        val r = Node("r", NodeType.RECT, "r", null, 50f, 20f, 100f, 160f, fills = listOf(Fill(0xFF000000)), effects = listOf(Effect(EffectType.LAYER_BLUR, blur = 30f, progressive = true, progDir = 1)))
        paint(listOf(r)).run {
            // Sharp above, soft below, whole in the middle
            at(47, 30, 0xFFFFFF); at(53, 30, 0); at(100, 90, 0)
            val side = getRGB(47, 160) and 255; assertTrue(side in 40..235, "$side")
        }
    }
}
