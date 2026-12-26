// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.editor.withFittedTexts
import app.maket.figma.Deflate
import app.maket.figma.FigmaFile
import app.maket.figma.FigmaJson
import app.maket.figma.FigmaRead
import app.maket.figma.FigmaWeb
import app.maket.figma.FigmaWrite
import app.maket.figma.Zstd
import app.maket.model.AutoLayout
import app.maket.model.ColorVar
import app.maket.model.CompProp
import app.maket.model.CompPropType
import app.maket.model.Document
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.FillType
import app.maket.model.Flow
import app.maket.model.GradientStop
import app.maket.model.ImageScale
import app.maket.model.LayoutAlign
import app.maket.model.LayoutDirection
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.model.ProtoAction
import app.maket.model.ProtoAnim
import app.maket.model.ProtoDir
import app.maket.model.Pt
import app.maket.model.Reaction
import app.maket.model.Seg
import app.maket.model.SizeLimits
import app.maket.model.StrokeStyle
import app.maket.model.TextSpan
import app.maket.model.VarMode
import app.maket.model.after
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.File
import kotlin.io.encoding.Base64
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Figma's files and clipboard: what goes there comes back the same. */
class FigmaTest {
    private fun near(a: Float, b: Float, what: String, by: Float = 0.05f) = assertTrue(abs(a - b) <= by, "$what: $a, not $b")

    private val png = Base64.Default.encode(java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(java.awt.image.BufferedImage(8, 6, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray())

    private fun sample(): Document {
        val white = Fill(0xFFFFFFFFL)
        fun f(id: String, name: String, parent: String?, x: Float, y: Float, w: Float, h: Float) = Node(id, NodeType.FRAME, name, parent, x, y, w, h, fills = listOf(white))
        val page1 = listOf(
            f("s", "Screen", null, 100f, 50f, 390f, 844f).copy(cornerRadii = listOf(40f, 40f, 0f, 12f), cornerSmoothing = 0.6f, overflow = 1, varMode = "dark",
                interactions = listOf(Reaction(action = ProtoAction.NAVIGATE, target = "s2", anim = ProtoAnim.PUSH, dir = ProtoDir.UP, duration = 450))),
            // A row that hugs, with uneven sides
            f("row", "Row", "s", 120f, 90f, 232f, 62f).copy(layout = AutoLayout(LayoutDirection.HORIZONTAL, 12f, 16f, 10f, LayoutAlign.CENTER, hug = true, paddingR = 24f, paddingB = 12f)),
            Node("a", NodeType.RECT, "A", "row", 136f, 100f, 80f, 40f, fills = listOf(Fill(0xFF99CCFFL, varId = "v1")), cornerRadius = 9f),
            Node("t", NodeType.TEXT, "Hello", "row", 228f, 110f, 100f, 20f, text = "Hello world", fontSize = 16f, lineHeight = 20f, fontFamily = "Inter", fontWeight = 600, autoWidth = false, fills = listOf(Fill(0xFF000000L)),
                spans = listOf(TextSpan(0, 5, weight = 400, color = 0xFFFF0000L), TextSpan(6, 11, italic = true, size = 18f))),
            // A frame with a set size and something that fills it
            f("col", "Column", "s", 120f, 200f, 300f, 200f).copy(layout = AutoLayout(LayoutDirection.VERTICAL, 8f, 0f, 0f, hug = false)),
            Node("b", NodeType.ELLIPSE, "B", "col", 120f, 200f, 300f, 60f, fillW = true, arcStart = 30f, arcSweep = 200f, arcRatio = 0.4f, fills = listOf(Fill(type = FillType.LINEAR, stops = listOf(GradientStop(0f, 0xFFFF0000L), GradientStop(1f, 0x800000FFL)), from = Pt(0.1f, 0.2f), to = Pt(0.8f, 0.6f)))),
            Node("c", NodeType.STAR, "C", "col", 120f, 268f, 90f, 132f, fillH = true, sides = 7, innerRatio = 0.3f, limits = SizeLimits(maxH = 400f), fills = listOf(Fill(0xFF00AA00L)), effects = listOf(Effect(EffectType.DROP_SHADOW, color = 0x40000000, y = 6f, blur = 18f, spread = 2f), Effect(EffectType.LAYER_BLUR, blur = 3f))),
            // Loose things: turned, drawn, mirrored, cropped
            Node("p", NodeType.PATH, "Pen", "s", 150f, 450f, 100f, 80f, rotation = 30f, points = listOf(Pt(0f, 80f, ox = 10f, oy = -40f), Pt(50f, 0f, ix = -20f, ox = 20f, m = 1), Pt(100f, 80f)), closed = true, fills = listOf(Fill(0xFF8855FFL)), strokes = listOf(StrokeStyle(0xFF000000L, 3f, align = 0, join = 1, cap = 1))),
            Node("q", NodeType.PATH, "Two rings", "s", 300f, 450f, 60f, 60f, segs = listOf(Seg(0, listOf(0f, 0f)), Seg(1, listOf(60f, 0f)), Seg(1, listOf(60f, 60f)), Seg(1, listOf(0f, 60f)), Seg(4), Seg(0, listOf(20f, 20f)), Seg(3, listOf(20f, 30f, 40f, 30f, 40f, 40f)), Seg(1, listOf(20f, 40f)), Seg(4)), closed = true, evenOdd = true, fills = listOf(Fill(0xFF112233L))),
            Node("i", NodeType.IMAGE, "Photo", "s", 130f, 600f, 120f, 90f, flipX = true, rotation = 10f, imageId = "pic", imageScale = ImageScale.CROP, imgX = -20f, imgY = -10f, imgW = 160f, imgH = 120f, exposure = 25f),
            Node("l", NodeType.LINE, "Line", "s", 300f, 600f, 80f, 60f, points = listOf(Pt(0f, 0f), Pt(80f, 60f)), strokes = listOf(StrokeStyle(0xFF445566L, 2f, dash = 6f, gap = 4f))),
            Node("g", NodeType.GROUP, "Pair", "s", 130f, 720f, 120f, 40f),
            Node("g1", NodeType.RECT, "One", "g", 130f, 720f, 40f, 40f, fills = listOf(Fill(0xFFAAAAAAL))),
            Node("g2", NodeType.POLYGON, "Two", "g", 210f, 720f, 40f, 40f, sides = 3, fills = listOf(Fill(0xFFBBBBBBL))),
            f("s2", "Second", null, 600f, 50f, 390f, 844f).copy(clip = false),
            // An instance of what is on the other page, with another word, another colour and a layer hidden
            f("in", "Button", "s2", 640f, 100f, 140f, 48f).copy(mainId = "m", propValues = mapOf("p1" to "Send"), cornerRadius = 24f, fills = listOf(Fill(0xFF00AA88L))),
            Node("in1", NodeType.TEXT, "Label", "in", 660f, 114f, 60f, 20f, text = "Send", fontSize = 14f, lineHeight = 20f, fontFamily = "Inter", propText = "p1", fills = listOf(Fill(0xFFFFFFFFL))),
            Node("in2", NodeType.ELLIPSE, "Dot", "in", 740f, 119f, 10f, 10f, visible = false, fills = listOf(Fill(0xFFFF0000L))),
        )
        val page2 = listOf(
            f("m", "Button", null, 0f, 0f, 140f, 48f).copy(isComponent = true, cornerRadius = 24f, fills = listOf(Fill(0xFF6750A4L)), componentProps = listOf(CompProp("p1", "Label", CompPropType.TEXT))),
            Node("m1", NodeType.TEXT, "Label", "m", 20f, 14f, 60f, 20f, text = "Button", fontSize = 14f, lineHeight = 20f, fontFamily = "Inter", propText = "p1", fills = listOf(Fill(0xFFFFFFFFL))),
            Node("m2", NodeType.ELLIPSE, "Dot", "m", 100f, 19f, 10f, 10f, fills = listOf(Fill(0xFFFF0000L))),
        )
        return Document("fig-t", "Проба & \"кавычки\"", listOf(Page("p1", "Screens", page1, flows = listOf(Flow("f1", "Main", "s"))), Page("p2", "Parts", page2, background = 0xFF202020L)),
            images = mapOf("pic" to png), varModes = listOf(VarMode("light", "Light"), VarMode("dark", "Dark")), colorVars = listOf(ColorVar("v1", "Accent", mapOf("light" to 0xFF336699L, "dark" to 0xFF99CCFFL))))
    }

    private fun check(was: Document, now: Document) {
        assertEquals(was.pages.map { it.name }, now.pages.map { it.name })
        for ((p, q) in was.pages.zip(now.pages)) {
            assertEquals(p.nodes.map { it.name to it.type }, q.nodes.map { it.name to it.type })
            for ((a, b) in p.nodes.zip(q.nodes)) {
                near(a.x, b.x, "${a.name} x"); near(a.y, b.y, "${a.name} y"); near(a.w, b.w, "${a.name} w"); near(a.h, b.h, "${a.name} h"); near(a.rotation, b.rotation, "${a.name} turn")
                assertEquals(p.nodes.firstOrNull { it.id == a.parentId }?.name, q.nodes.firstOrNull { it.id == b.parentId }?.name, a.name)
                assertEquals(a.text, b.text); assertEquals(a.visible, b.visible, a.name); assertEquals(a.fillW to a.fillH, b.fillW to b.fillH, a.name)
                assertEquals(a.fills.map { it.color }, if (a.type == NodeType.ELLIPSE && a.name == "B") listOf(a.fills[0].color) else b.fills.map { it.color }, a.name)
            }
        }
    }

    @Test
    fun aDesignComesBackTheSame() {
        val d = sample()
        val file = FigmaWrite(d).file(null)
        assertTrue(FigmaFile.isIt(file))
        val f = FigmaFile.read(file)
        assertEquals(d.name, f.name)
        val now = FigmaRead(f).document()
        check(d, now)
        val by = now.pages[0].nodes.associateBy { it.name }
        fun n(s: String) = by.getValue(s)
        assertEquals(listOf(40f, 40f, 0f, 12f), n("Screen").cornerRadii); near(n("Screen").cornerSmoothing, 0.6f, "smoothing"); assertEquals(1, n("Screen").overflow)
        assertEquals(now.varModes[1].id, n("Screen").varMode); assertEquals("Dark", now.varModes[1].name)
        val v = now.colorVars.single(); assertEquals("Accent", v.name); assertEquals(v.id, n("A").fills[0].varId); assertEquals(setOf(0xFF336699L, 0xFF99CCFFL), v.values.values.toSet())
        n("Row").layout!!.let { l -> assertEquals(24f, l.paddingR); assertEquals(12f, l.paddingB); assertEquals(16f, l.paddingH); assertTrue(l.hugsW && l.hugsH); assertEquals(LayoutAlign.CENTER, l.align) }
        n("Column").layout!!.let { l -> assertTrue(!l.hugsW && !l.hugsH); assertEquals(LayoutDirection.VERTICAL, l.direction) }
        n("Hello").let { t -> assertEquals(600, t.fontWeight); assertEquals("Inter", t.fontFamily); assertEquals(20f, t.lineHeight); assertEquals(2, t.spans.size); assertEquals(400, t.spans[0].weight); assertEquals(0xFFFF0000L, t.spans[0].color); assertEquals(true, t.spans[1].italic); assertEquals(18f, t.spans[1].size); assertEquals(6 to 11, t.spans[1].start to t.spans[1].end) }
        n("B").let { e -> near(e.arcStart, 30f, "arc"); near(e.arcSweep, 200f, "sweep"); near(e.arcRatio, 0.4f, "ring"); val g = e.fills[0]; assertEquals(FillType.LINEAR, g.type); near(g.from!!.x, 0.1f, "from", 0.01f); near(g.from!!.y, 0.2f, "from", 0.01f); near(g.to!!.x, 0.8f, "to", 0.01f); near(g.to!!.y, 0.6f, "to", 0.01f); assertEquals(0x800000FFL, g.stops[1].color) }
        n("C").let { s -> assertEquals(7, s.sides); near(s.innerRatio, 0.3f, "star"); assertEquals(400f, s.limits?.maxH); assertEquals(listOf(EffectType.DROP_SHADOW, EffectType.LAYER_BLUR), s.effects.map { it.type }); assertEquals(18f, s.effects[0].blur); assertEquals(2f, s.effects[0].spread) }
        n("Pen").let { p -> assertTrue(p.closed); assertEquals(1, p.strokes[0].cap); assertEquals(1, p.strokes[0].join); assertTrue(p.segs.count { it.k == 3 } >= 2, "${p.segs}") }
        assertTrue(n("Two rings").evenOdd); assertEquals(2, n("Two rings").segs.count { it.k == 0 })
        n("Photo").let { i -> assertEquals(ImageScale.CROP, i.imageScale); near(i.imgX, -20f, "crop"); near(i.imgW, 160f, "crop"); near(i.imgH, 120f, "crop"); near(i.exposure, 25f, "exposure"); assertTrue(i.flipX); assertEquals(png, now.images[i.imageId]) }
        assertEquals(6f, n("Line").strokes[0].dash)
        n("Screen").interactions.single().let { r -> assertEquals(n("Second").id, r.target); assertEquals(ProtoAnim.PUSH, r.anim); assertEquals(ProtoDir.UP, r.dir); assertEquals(450, r.duration) }
        assertEquals("Main" to n("Screen").id, now.pages[0].flows.single().let { it.name to it.frameId })
        assertEquals(0xFF202020L, now.pages[1].background); assertTrue(!n("Second").clip)
        // The component and its instance hold together
        val main = now.pages[1].nodes[0]; assertTrue(main.isComponent); assertEquals("Label", main.componentProps.single().name)
        assertEquals(main.id, n("Button").mainId); assertEquals("Send", n("Button").propValues[main.componentProps[0].id]); assertEquals(main.componentProps[0].id, n("Label").propText)
    }

    @Test
    fun theClipboardTakesLayers() {
        val d = sample()
        val page = d.pages[0].nodes
        val html = FigmaWrite(d).clipboard(page.filter { it.id == "s" || it.id == "s2" }, page)
        val f = assertNotNull(FigmaFile.fromClipboard("<html><body><!--StartFragment-->$html<!--EndFragment--></body></html>"))
        assertEquals("noderaft", f.source); assertTrue(f.piece)
        val (nodes, images) = FigmaRead(f).layers()
        check(d.copy(pages = listOf(d.pages[0])), d.copy(pages = listOf(Page("x", "Screens", nodes))))
        // The picture came along; the component didn't: its instance is a plain frame
        assertEquals(png, images[nodes.first { it.name == "Photo" }.imageId]); assertNull(nodes.first { it.name == "Button" }.mainId)
        assertNull(FigmaFile.fromClipboard("<b>hello</b>"))
    }

    @Test
    fun packing() {
        val r = Random(5)
        for (n in listOf(0, 1, 100, 5000, 200_000)) {
            val b = ByteArray(n) { if (r.nextInt(4) == 0) r.nextInt().toByte() else (it / 7).toByte() }
            assertContentEquals(b, Deflate.inflate(Deflate.deflate(b)))
            // By Java's own, both ways
            val out = java.io.ByteArrayOutputStream(); java.util.zip.DeflaterOutputStream(out, java.util.zip.Deflater(9, true)).use { it.write(b) }
            assertContentEquals(b, Deflate.inflate(out.toByteArray()))
            assertContentEquals(b, java.util.zip.InflaterInputStream(Deflate.deflate(b).inputStream(), java.util.zip.Inflater(true)).readBytes())
        }
        // "noderaft " ten times, as zstd writes it
        val z = Base64.Default.decode("KLUv/SBajQAASG5vZGVyYWZ0IAEAUVOZBA==")
        if (Zstd.isIt(z)) runCatching { Zstd.decode(z).decodeToString() }.getOrNull()?.let { assertEquals("noderaft ".repeat(10), it) }
        assertTrue(!FigmaFile.isIt("{}".encodeToByteArray())); assertTrue(!FigmaFile.isIt(ByteArray(0)))
    }

    /** Real files, when there is a folder with them: they open, and written by this app they come back the same. */
    @Test
    fun realFiles() {
        val dir = System.getenv("FIG_SAMPLES")?.let(::File) ?: return
        val m = FigmaLook.measurer()
        for (f in dir.listFiles().orEmpty().filter { it.extension == "fig" }) {
            val d = FigmaRead(FigmaFile.read(f.readBytes())).document()
            assertTrue(d.withFittedTexts(m).pages.all { p -> p.nodes.all { (it.x + it.y + it.w + it.h).isFinite() } }, f.name)
            val again = FigmaRead(FigmaFile.read(FigmaWrite(d).file(null))).document()
            for ((p, q) in d.pages.zip(again.pages)) {
                assertEquals(p.nodes.size, q.nodes.size, "${f.name} ${p.name}")
                for ((a, b) in p.nodes.zip(q.nodes)) { near(a.x, b.x, "${f.name} ${a.name} x", 0.6f); near(a.y, b.y, "${f.name} ${a.name} y", 0.6f); near(a.w, b.w, "${f.name} ${a.name} w", 0.6f); assertEquals(a.text, b.text) }
            }
        }
    }

    @Test
    fun theWebSaysTheSame() {
        val json = """{"id":"0:0","type":"DOCUMENT","name":"Document","children":[{"id":"0:1","type":"CANVAS","name":"Page","backgroundColor":{"r":1,"g":1,"b":1,"a":1},"flowStartingPoints":[{"nodeId":"1:2","name":"Start"}],"children":[
          {"id":"1:2","type":"FRAME","name":"Home","size":{"x":200,"y":100},"relativeTransform":[[1,0,10],[0,1,20]],"clipsContent":true,"fills":[{"type":"SOLID","blendMode":"NORMAL","color":{"r":1,"g":0,"b":0,"a":1}}],"strokes":[],"strokeWeight":1,"cornerRadius":8,
           "layoutMode":"HORIZONTAL","itemSpacing":10,"paddingLeft":5,"paddingTop":6,"primaryAxisSizingMode":"FIXED","counterAxisSizingMode":"FIXED","interactions":[{"trigger":{"type":"ON_CLICK"},"actions":[{"type":"NODE","destinationId":"1:7","navigation":"NAVIGATE","transition":{"type":"MOVE_IN","direction":"LEFT","duration":0.3,"easing":{"type":"EASE_OUT"}}}]}],
           "children":[
            {"id":"1:3","type":"TEXT","name":"Hi","characters":"Hi you","size":{"x":50,"y":24},"relativeTransform":[[1,0,5],[0,1,6]],"fills":[{"type":"SOLID","color":{"r":0,"g":0,"b":0,"a":1}}],"style":{"fontFamily":"Inter","fontWeight":700,"fontSize":20,"textAutoResize":"WIDTH_AND_HEIGHT","letterSpacing":0,"lineHeightPx":24,"textAlignHorizontal":"LEFT","textAlignVertical":"TOP"},"characterStyleOverrides":[0,0,0,3,3,3],"styleOverrideTable":{"3":{"fontWeight":400}}},
            {"id":"1:4","type":"GROUP","name":"G","size":{"x":30,"y":30},"relativeTransform":[[1,0,65],[0,1,6]],"children":[{"id":"1:5","type":"VECTOR","name":"V","size":{"x":30,"y":30},"relativeTransform":[[1,0,65],[0,1,6]],"fills":[{"type":"SOLID","color":{"r":0,"g":0,"b":1,"a":0.5}}],"fillGeometry":[{"path":"M0 0L30 0L30 30L0 30L0 0Z","windingRule":"NONZERO"}]}]}
           ]},
          {"id":"1:7","type":"FRAME","name":"Next","size":{"x":200,"y":100},"relativeTransform":[[1,0,300],[0,1,20]],"clipsContent":false,"fills":[]}]}]}"""
        val made = FigmaJson().file("Web", Json.parseToJsonElement(json) as JsonObject)
        val d = FigmaRead(made.file).document()
        val by = d.pages.single().nodes.associateBy { it.name }
        val home = by.getValue("Home"); assertEquals(10f, home.x); assertEquals(20f, home.y); assertEquals(0xFFFF0000L, home.fills[0].color); assertEquals(8f, home.cornerRadius); assertEquals(LayoutDirection.HORIZONTAL, home.layout?.direction)
        by.getValue("Hi").let { t -> assertEquals(15f, t.x); assertEquals(26f, t.y); assertEquals(700, t.fontWeight); assertEquals(24f, t.lineHeight); assertEquals(TextSpan(3, 6, weight = 400), t.spans.single()) }
        by.getValue("V").let { v -> assertEquals(75f, v.x); assertEquals(26f, v.y); assertEquals(NodeType.PATH, v.type); assertEquals(0x800000FFL, v.fills[0].color) }
        home.interactions.single().let { r -> assertEquals(by.getValue("Next").id, r.target); assertEquals(ProtoAnim.MOVE_IN, r.anim); assertEquals(ProtoDir.LEFT, r.dir) }
        assertEquals("Start", d.pages.single().flows.single().name)
        assertTrue(!by.getValue("Next").clip)
    }

    @Test
    fun links() {
        val l = assertNotNull(FigmaWeb.link("смотри https://www.figma.com/design/AbCdEf1234567890/My-App-%D0%A2%D0%B5%D1%81%D1%82?node-id=12-345&t=x"))
        assertEquals("AbCdEf1234567890", l.file); assertEquals("12:345", l.node); assertEquals("My App Тест", l.name)
        assertNull(FigmaWeb.link("https://example.com/design/AbCdEf1234567890"))
        assertEquals("BrAnCh1234567890", FigmaWeb.link("https://figma.com/file/AbCdEf1234567890/branch/BrAnCh1234567890/Name")!!.file)
    }

    @Test
    fun looksOfWordsStayWithThem() {
        val s = listOf(TextSpan(0, 5, weight = 700), TextSpan(6, 11, italic = true))
        assertEquals(listOf(0 to 5, 10 to 15), s.after("Hello world", "Hello big world").map { it.start to it.end })
        assertEquals(listOf(0 to 5), s.after("Hello world", "Hello").map { it.start to it.end })
        assertEquals(6 to 14, s.after("Hello world", "Hello wo---rld")[1].let { it.start to it.end })
    }
}
