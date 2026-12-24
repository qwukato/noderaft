// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import app.maket.data.AppSettings
import app.maket.editor.Did
import app.maket.editor.EditorScreen
import app.maket.editor.EditorState
import app.maket.editor.Lesson
import app.maket.editor.M3Library
import app.maket.editor.PlayScreen
import app.maket.editor.componentFor
import app.maket.data.healed
import app.maket.editor.ScrollEdge
import app.maket.editor.ScrollPhysics
import app.maket.editor.applyScroll
import app.maket.editor.colorsUsed
import app.maket.editor.findText
import app.maket.editor.insertLibraryItem
import app.maket.editor.prototypeHtml
import app.maket.editor.repeatLast
import app.maket.editor.replaceColor
import app.maket.editor.replaceText
import app.maket.editor.stepBetween
import app.maket.model.Document
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.ui.AppLanguage
import app.maket.ui.I18n
import app.maket.ui.components.GlideWay
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Scrolling in Play mode, the list of actions and repeating, find and replace, the first steps, the wheel. */
class PlayNewsTest {
    private val out = File("build/screenshots").apply { mkdirs() }

    /** Whatever the app starts runs on the test's own thread, between frames, as on a phone's main thread. */
    private class Between : kotlinx.coroutines.CoroutineDispatcher() {
        private val queue = java.util.concurrent.ConcurrentLinkedQueue<kotlinx.coroutines.Runnable>()
        override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: kotlinx.coroutines.Runnable) { queue.add(block) }
        fun run() { var left = 10_000; while (left-- > 0) (queue.poll() ?: return).run() }
    }

    private class Hand(val scene: ImageComposeScene, val out: File, val between: Between) {
        var t = 0L
        fun frames(n: Int) = repeat(n) { between.run(); scene.render(t * 1_000_000L).close(); t += 16 }
        fun touch(type: PointerEventType, p: Offset) = scene.sendPointerEvent(type, p, timeMillis = t, type = PointerType.Touch)
        fun shot(name: String) { File(out, "$name.png").writeBytes(scene.render(t * 1_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes) }
    }

    private fun with(w: Int, h: Int, d: Float = 1f, expressive: Boolean = true, content: @Composable () -> Unit, act: Hand.() -> Unit) {
        I18n.language = AppLanguage.RU
        val between = Between()
        val scene = ImageComposeScene(w, h, Density(d), coroutineContext = between) { MaketTheme(mode = ThemeMode.LIGHT, expressive = expressive) { Surface(Modifier.fillMaxSize()) { content() } } }
        try { Hand(scene, out, between).apply { frames(8); Thread.sleep(200); frames(20) }.act() } finally { scene.close(); I18n.language = AppLanguage.EN }
    }

    @Test
    fun iosBandAndSpring() {
        // The band: never further than the view is long, softer the further it is pulled, and back again exactly
        var last = 0f; var step = Float.MAX_VALUE
        for (d in 1..40) { val x = ScrollPhysics.rubber(d * 25f, 800f); assertTrue(x > last && x < 800f); assertTrue(x - last <= step + 0.001f); step = x - last; last = x; assertTrue(abs(ScrollPhysics.unrubber(x, 800f) - d * 25f) < 0.5f) }
        // A flick into the end: goes past it, comes back, stops at it; the same at 60 and 240 Hz
        fun run(hz: Int): Pair<Float, Float> { var p = 900f; var v = 2500f; var top = 0f; repeat(hz * 3) { val r = ScrollPhysics.ios(p, v, 1000f, 1f / hz); p = r.first; v = r.second; top = maxOf(top, p) }; return top to p }
        val a = run(60); val b = run(240)
        assertTrue(a.first > 1040f && a.first < 1200f, "past the end by ${a.first - 1000f}")
        assertTrue(abs(a.second - 1000f) < 0.5f); assertTrue(abs(b.second - 1000f) < 0.5f)
        assertTrue(abs(a.first - b.first) < 6f, "${a.first} and ${b.first}")
    }

    private fun feed(sticky: Boolean = false): List<Node> = listOf(
        Node("s", NodeType.FRAME, "iPhone", w = 400f, h = 800f, fills = listOf(Fill(0xFFF2F2F7)), clip = true),
        Node("l", NodeType.FRAME, "List", parentId = "s", x = 0f, y = 100f, w = 400f, h = 600f, fills = listOf(Fill(0xFFFFFFFF)), clip = true, overflow = 1),
        Node("h", NodeType.RECT, "Head", parentId = "l", x = 0f, y = 160f, w = 400f, h = 50f, fills = listOf(Fill(0xFF0088FF)), scrollSticky = sticky),
    ) + (0 until 20).map { Node("r$it", NodeType.RECT, "Row", parentId = "l", x = 20f, y = 220f + it * 90f, w = 360f, h = 76f, cornerRadius = 20f, fills = listOf(Fill(if (it % 2 == 0) 0xFFEADDFF else 0xFFFFD8E4))) }

    @Test
    fun scrollsLikeTheSystem() {
        for (edge in listOf(ScrollEdge.IOS, ScrollEdge.ANDROID)) {
            val st = EditorState(Document("d", "Scroll", listOf(Page("p", "P", nodes = feed(), protoEdge = edge.name))))
            var tapped = false
            with(400, 800, content = { PlayScreen(remember { st }) { tapped = true } }) {
                frames(20)
                fun drag(from: Float, to: Float, steps: Int, up: Boolean = true) {
                    touch(PointerEventType.Press, Offset(200f, from)); frames(1)
                    for (i in 1..steps) { touch(PointerEventType.Move, Offset(200f, from + (to - from) * i / steps)); frames(1) }
                    if (up) { touch(PointerEventType.Release, Offset(200f, to)); frames(1) }
                }
                shot("scroll_${edge.name.lowercase()}_0")
                // Pulled down at the very top and held: past the end
                drag(300f, 560f, 14, up = false); shot("scroll_${edge.name.lowercase()}_pulled")
                touch(PointerEventType.Release, Offset(200f, 560f)); frames(90); shot("scroll_${edge.name.lowercase()}_back")
                drag(600f, 250f, 5); frames(6); shot("scroll_${edge.name.lowercase()}_flick"); frames(200); shot("scroll_${edge.name.lowercase()}_rest")
            }
        }
    }

    /** A finger that sets out sideways, one that starts at the screen's edge, on a hotspot over the list or on a slider in it: the list goes. */
    @Test
    fun scrollsHoweverTheFingerGoes() {
        val spot = Node("spot", NodeType.RECT, "Hotspot", parentId = "s", x = 0f, y = 300f, w = 400f, h = 200f)
        val bar = componentFor("p-slider")!!.let { c -> val l = c.build(Offset(40f, 0f), c.defaults); val r = l.first { it.parentId == null }
            l.map { n -> n.copy(y = n.y - r.y + 400f, parentId = n.parentId ?: "l", libKey = if (n.id == r.id) c.id else n.libKey, libProps = if (n.id == r.id) c.defaults else n.libProps) } }
        for ((name, extra, way) in listOf(
            Triple("curve", emptyList(), List(12) { Offset(200f + minOf(it, 4) * 9f, 560f - maxOf(0, it - 3) * 30f) }),
            Triple("edge", emptyList(), List(12) { Offset(20f, 560f - it * 25f) }),
            Triple("hotspot", listOf(spot), List(12) { Offset(200f, 480f - it * 20f) }),
            Triple("slider", bar, List(12) { Offset(200f + it, 476f - it * 20f) }),
        )) {
            val st = EditorState(Document("d", "Scroll", listOf(Page("p", "P", nodes = feed() + extra, protoEdge = "ANDROID"))))
            with(400, 1000, content = { PlayScreen(remember { st }) { } }) {
                frames(20); val a = scene.render(t * 1_000_000L).peekPixels()!!.buffer.bytes
                touch(PointerEventType.Press, way[0]); frames(1)
                way.drop(1).forEach { touch(PointerEventType.Move, it); frames(1) }
                shot("way_$name")
                touch(PointerEventType.Release, way.last()); frames(150)
                val b = scene.render(t * 1_000_000L).peekPixels()!!.buffer.bytes
                assertTrue(a.indices.count { a[it] != b[it] } > 20_000, "$name: the list moved")
            }
        }
    }

    /** A design goes out as a file and comes in: whole, over an older one, beside a newer one; a broken one is mended. */
    @Test
    fun filesTravel() = kotlinx.coroutines.runBlocking {
        val repo = app.maket.data.Repository; val files = app.maket.data.DesignFiles
        val id = "travel" + app.maket.model.newId()
        val photo = "A".repeat(3_000_000)
        val doc = Document(id, "Дизайн 🎄", listOf(Page("p", "P", nodes = feed() + Node("i", NodeType.IMAGE, "Photo", w = 10f, h = 10f, imageId = "x"))), images = mapOf("x" to photo), updatedAt = 100L)
        val bytes = files.pack(doc)
        assertEquals(doc, files.read(bytes)); assertEquals(doc, files.read(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + bytes))
        try {
            assertEquals(id, files.accept(doc, "file").id); assertEquals(doc, repo.load(id))
            files.accept(doc.copy(name = "New", updatedAt = 200L), "file")
            assertEquals("New", repo.load(id)!!.name); assertTrue(repo.listVersions(id).any { repo.loadVersion(id, it)!!.name == doc.name }, "ours is in the history")
            val old = files.accept(doc, "file"); assertTrue(old.id != id && "file" in old.name); assertEquals("New", repo.load(id)!!.name); repo.delete(old.id); repo.deleteForever(old.id)
        } finally { repo.delete(id); repo.deleteForever(id) }
        for (junk in listOf("", "hello", "{\"oops\":", "[1]", "{}")) assertEquals(null, files.read(junk.encodeToByteArray()), junk)
        val bad = Document("../x", "Bad", listOf(Page("p", "P", nodes = listOf(Node("a", NodeType.GROUP, "A", parentId = "b", w = 5f, h = 5f), Node("b", NodeType.GROUP, "B", parentId = "a", w = 5f, h = 5f), Node("a", NodeType.RECT, "A", w = Float.POSITIVE_INFINITY, h = 5f)))))
        val well = bad.healed()
        assertTrue(well.id.all { it.isLetterOrDigit() }); assertEquals(2, well.pages[0].nodes.size); assertTrue(well.pages[0].nodes.any { it.parentId == null })
        assertTrue(doc.healed() === doc, "an intact one isn't touched")
    }

    /** A list inside a screen scrolls on the web page too, under what lies over it. */
    @Test
    fun webPageScrollsItsLists() {
        val over = Node("bar", NodeType.RECT, "Bar", parentId = "s", x = 40f, y = 620f, w = 320f, h = 60f, cornerRadius = 30f, fills = listOf(Fill(0xFF1D1B20)))
        var html: String? = null
        val scene = ImageComposeScene(100, 100, Density(1f)) { val m = androidx.compose.ui.text.rememberTextMeasurer(); remember { html = EditorState(Document("d", "List", listOf(Page("p", "P", nodes = feed() + over)))).prototypeHtml(m) } }
        try { scene.render(0).close() } finally { scene.close() }
        val page = assertNotNull(html)
        File(out, "news_list.html").writeText(page)
        assertTrue("\"ch\":2010" in page || "\"cw\":400" in page, "the list is a part of its own"); assertTrue("\"over\":\"data:" in page, "the bar stays over it")
    }

    @Test
    fun stickyStays() {
        val n = feed(sticky = true)
        val s = applyScroll(n, mapOf("l" to Offset(0f, 400f)))
        assertEquals(100f, s.first { it.id == "h" }.y, "stays at the edge")
        assertEquals(n.first { it.id == "r5" }.y - 400f, s.first { it.id == "r5" }.y)
        val back = applyScroll(s, mapOf("l" to Offset(0f, 400f)), -1f, n)
        n.forEach { o -> assertEquals(o.y, back.first { it.id == o.id }.y, 0.01f, o.name) }
    }

    @Test
    fun wheelHasNoJolts() {
        for (hz in listOf(60, 144)) {
            val g = GlideWay(); g.add(300f, false)
            var sum = 0f; var before = 0f; var jolt = 0f; var n = 0
            while (g.left != 0f && n++ < 2000) { if (n == hz / 12) g.add(300f, false); val v = g.step(1f / hz, 0.4f); sum += v; jolt = maxOf(jolt, abs(v - before) * hz); before = v }
            assertEquals(600f, sum, 0.5f); assertTrue(n < hz, "takes $n frames at $hz Hz")
            assertTrue(jolt < 4200f, "speed jumps by $jolt at $hz Hz")
        }
    }

    private fun doc() = Document("d", "Steps", listOf(
        Page("p", "One", nodes = listOf(
            Node("f", NodeType.FRAME, "Screen", w = 400f, h = 600f, fills = listOf(Fill(0xFFFFFFFF))),
            Node("a", NodeType.RECT, "Card", parentId = "f", x = 20f, y = 20f, w = 160f, h = 90f, fills = listOf(Fill(0xFF6750A4))),
            Node("b", NodeType.RECT, "Other", parentId = "f", x = 20f, y = 140f, w = 160f, h = 90f, fills = listOf(Fill(0xFF6750A4))),
            Node("t", NodeType.TEXT, "Title", parentId = "f", x = 20f, y = 300f, w = 200f, h = 24f, text = "Привет, мир. привет!", fills = listOf(Fill(0xFF1D1B20))),
        )),
        Page("q", "Two", nodes = listOf(Node("u", NodeType.TEXT, "Label", w = 200f, h = 24f, text = "Большой привет всем", fills = listOf(Fill(0x806750A4))))),
    ))

    @Test
    fun stepsAndRepeating() {
        val st = EditorState(doc())
        st.selection = setOf("a"); st.updateSelected { it.copy(fills = listOf(Fill(0xFFFF0000)), cornerRadius = 12f) }
        val (all, at) = st.historyDocs()
        assertEquals(1, at); assertEquals(Did.FILL, stepBetween(all[0], all[1]).did)
        st.selection = setOf("b"); st.repeatLast()
        assertEquals(0xFFFF0000, st.nodeMap["b"]!!.fills[0].color)
        st.selection = setOf("a"); st.setGeometry(x = 60f)
        assertEquals(Did.MOVE, st.historyDocs().let { (d, i) -> stepBetween(d[i - 1], d[i]).did })
        st.selection = setOf("b"); st.repeatLast(); assertEquals(60f, st.nodeMap["b"]!!.x)
        st.selection = setOf("a"); st.setGeometry(w = 220f); st.selection = setOf("b"); st.repeatLast(); assertEquals(220f, st.nodeMap["b"]!!.w)
        st.selection = setOf("a"); st.deleteSelection(); assertEquals(Did.DELETE, st.historyDocs().let { (d, i) -> stepBetween(d[i - 1], d[i]).did })
        val end = st.historyDocs().second
        st.goToStep(1); assertEquals(0xFFFF0000, st.nodeMap["a"]!!.fills[0].color); assertEquals(20f, st.nodeMap["a"]!!.x); assertTrue(st.canRedo)
        st.goToStep(end); assertTrue("a" !in st.nodeMap); assertTrue(!st.canRedo)
        st.goToStep(0); assertEquals(doc().pages, st.document.pages.map { p -> p.copy(nodes = p.nodes) })
        st.insertLibraryItem(M3Library.first { it.key == "btn-filled" })
        assertEquals(Did.ADD, st.historyDocs().let { (d, i) -> stepBetween(d[i - 1], d[i]).did })
    }

    @Test
    fun findsAndReplaces() {
        val d = doc()
        assertEquals(3, d.findText("привет", false).sumOf { it.times }); assertEquals(2, d.findText("привет", true).sumOf { it.times })
        val r = d.replaceText("привет", "Hi", false)
        assertEquals("Hi, мир. Hi!", r.pages[0].nodes.first { it.id == "t" }.text); assertEquals("Большой Hi всем", r.pages[1].nodes[0].text)
        assertEquals("Большой привет всем", d.replaceText("привет", "Hi", false, only = "t").pages[1].nodes[0].text)
        val c = d.replaceColor(0xFF6750A4, 0xFF00AA00, true)
        assertEquals(2, c.colorsUsed().first { it.first == 0xFF00AA00L }.second); assertEquals(0x8000AA00L, c.pages[1].nodes[0].fills[0].color)
    }

    @Test
    fun sheetsLook() {
        for ((name, open) in listOf<Pair<String, (EditorState) -> Unit>>("steps" to { it.stepsOpen = true }, "find" to { it.findOpen = true }, "library" to { it.libraryOpen = true })) for (wide in listOf(false, true)) {
            lateinit var st: EditorState
            var set by mutableStateOf(AppSettings(showHints = false, favorites = listOf("switch", "m3e-loading"), recents = listOf("btn-filled", "slider", "navbar", "chip-assist", "fab")))
            with(if (wide) 1440 else 824, if (wide) 900 else 1800, if (wide) 1f else 2f, content = { EditorScreen(remember { doc() }, set, { set = it }, {}, {}, onState = { st = it }) }) {
                st.selection = setOf("a"); st.updateSelected { it.copy(fills = listOf(Fill(0xFFFF0000))) }; st.setGeometry(x = 60f); st.setGeometry(w = 220f); st.undo(); st.selection = emptySet(); st.dockOpen = false
                open(st); frames(80); shot("news_${name}_${if (wide) "wide" else "phone"}")
            }
        }
    }

    /** The recent row: one goes by a long press, all of them with the button; favourites stay. */
    @Test
    fun recentsAreCleared() {
        lateinit var st: EditorState
        var set by mutableStateOf(AppSettings(showHints = false, recents = listOf("btn-filled", "switch", "m3e-loading", "navbar")))
        with(824, 1800, 2f, content = { EditorScreen(remember { doc() }, set, { set = it }, {}, {}, onState = { st = it }) }) {
            st.libraryOpen = true; frames(80); shot("recent_0")
            touch(PointerEventType.Press, Offset(200f, 1660f)); frames(60); touch(PointerEventType.Release, Offset(200f, 1660f)); frames(40); shot("recent_menu")
            st.libraryOpen = false; frames(60); st.libraryOpen = true; frames(80)
            touch(PointerEventType.Press, Offset(740f, 1502f)); frames(3); touch(PointerEventType.Release, Offset(740f, 1502f)); frames(60); shot("recent_cleared")
            assertTrue(set.recents.size < 4, "${set.recents}")
        }
    }

    @Test
    fun firstSteps() {
        lateinit var st: EditorState
        var set by mutableStateOf(AppSettings(lesson = 0))
        with(824, 1800, 2f, content = { EditorScreen(remember { doc() }, set, { set = it }, {}, {}, onState = { st = it }) }) {
            frames(80); shot("lesson_0"); assertEquals(0, set.lesson)
            st.selection = setOf("a"); st.setGeometry(x = 60f); frames(4); Thread.sleep(400); frames(40); assertEquals(1, set.lesson, "moved")
            st.zoomBy(1.4f); frames(4); Thread.sleep(400); frames(60); assertEquals(3, set.lesson, "zoomed")
            st.updateSelected { it.copy(fills = listOf(Fill(0xFF00AA00))) }; frames(4); Thread.sleep(400); frames(40); assertEquals(7, set.lesson, "recoloured"); shot("lesson_3")
            st.insertLibraryItem(M3Library.first { it.key == "btn-filled" }); frames(4); Thread.sleep(400); frames(40); assertEquals(15, set.lesson, "component")
            st.presenting = true; frames(20); assertEquals(Lesson.ALL, set.lesson, "played")
            st.presenting = false; st.selection = emptySet(); frames(60); shot("lesson_5")
        }
    }
}
