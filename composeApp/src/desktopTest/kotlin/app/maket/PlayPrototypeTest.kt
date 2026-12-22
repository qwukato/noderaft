// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import app.maket.data.AppSettings
import app.maket.editor.EditorScreen
import app.maket.editor.EditorState
import app.maket.editor.PlayScreen
import app.maket.editor.addFlow
import app.maket.editor.addInteraction
import app.maket.editor.applyScroll
import app.maket.editor.cubicBezierAt
import app.maket.editor.ease
import app.maket.editor.interactionsOf
import app.maket.editor.motionMillis
import app.maket.editor.noodles
import app.maket.editor.playChain
import app.maket.editor.playHit
import app.maket.editor.posesOf
import app.maket.editor.protoHitAt
import app.maket.editor.removeInteraction
import app.maket.editor.reverseOf
import app.maket.editor.scrollRange
import app.maket.editor.springOf
import app.maket.editor.springSeconds
import app.maket.editor.withFittedTexts
import app.maket.editor.prototypeHtml
import app.maket.model.Document
import app.maket.model.Fill
import app.maket.model.Flow
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.OverlayPos
import app.maket.model.OverlaySettings
import app.maket.model.ProtoAction
import app.maket.model.ProtoAnim
import app.maket.model.ProtoDir
import app.maket.model.ProtoEasing
import app.maket.model.ProtoTrigger
import app.maket.model.Reaction
import app.maket.model.allInteractions
import app.maket.model.canonical
import app.maket.model.newId
import app.maket.model.normalized
import app.maket.model.copySubtrees
import app.maket.model.withInteractions
import app.maket.ui.AppLanguage
import app.maket.ui.I18n
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import kotlinx.serialization.json.Json
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Prototype mode: the model, the motion maths, connections in the editor and Play mode's overlays and scrolling. */
class PlayPrototypeTest {
    private val out = File("build/screenshots").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; coerceInputValues = true }

    // ------------------------------------------------------------------ a document with a prototype

    private fun protoDoc(): Document {
        val lang = I18n.language
        I18n.language = AppLanguage.EN
        val doc = LegacyExample.document(1L)
        I18n.language = lang
        val page = doc.pages.first()
        val nodes = page.nodes.toMutableList()
        fun id(name: String) = nodes.first { it.name == name }.id
        val home = id("Home")
        val profile = id("Profile")
        // A menu sheet opened as an overlay from the avatar
        val menu = Node(
            "menu", NodeType.FRAME, "Menu", null, 1500f, 0f, 412f, 300f, cornerRadius = 28f, fills = listOf(Fill(0xFFF3EDF7)),
            overlay = OverlaySettings(OverlayPos.BOTTOM_CENTER, background = 0x66000000L),
        )
        nodes += menu
        listOf("Share", "Settings", "Help").forEachIndexed { i, t ->
            nodes += Node("menu-row-$i", NodeType.RECT, "Row $t", "menu", 1516f, 40f + i * 64f, 380f, 56f, cornerRadius = 16f, fills = listOf(Fill(0xFFE8DEF8)))
            nodes += Node("menu-text-$i", NodeType.TEXT, t, "menu", 1540f, 56f + i * 64f, 200f, 22f, text = t, fontSize = 16f, fills = listOf(Fill(0xFF1D1B20)))
        }
        nodes += Node(
            "menu-close", NodeType.RECT, "Close", "menu", 1516f, 236f, 380f, 48f, cornerRadius = 24f, fills = listOf(Fill(0xFF6750A4)),
            interactions = listOf(Reaction(ProtoTrigger.TAP, ProtoAction.CLOSE_OVERLAY)),
        )
        // A long feed that scrolls, with a top bar that stays
        val feed = Node("feed", NodeType.FRAME, "Feed", null, 2000f, 0f, 412f, 917f, fills = listOf(Fill(0xFFFFFFFF)), overflow = 1)
        nodes += feed
        repeat(14) { i ->
            nodes += Node("feed-$i", NodeType.RECT, "Post ${i + 1}", "feed", 2016f, 96f + i * 132f, 380f, 120f, cornerRadius = 20f, fills = listOf(Fill(if (i % 2 == 0) 0xFFEADDFF else 0xFFFFD8E4)))
        }
        nodes += Node("feed-bar", NodeType.RECT, "Top bar", "feed", 2000f, 0f, 412f, 80f, fills = listOf(Fill(0xFF6750A4)), scrollFixed = true)
        val links = mapOf(
            id("Avatar") to listOf(
                Reaction(ProtoTrigger.TAP, ProtoAction.OPEN_OVERLAY, target = "menu", anim = ProtoAnim.MOVE_IN, dir = ProtoDir.UP, easing = ProtoEasing.QUICK),
            ),
            id("FAB") to listOf(
                Reaction(ProtoTrigger.TAP, ProtoAction.NAVIGATE, target = "feed", anim = ProtoAnim.PUSH, dir = ProtoDir.LEFT),
                Reaction(ProtoTrigger.LONG_PRESS, ProtoAction.NAVIGATE, target = profile, anim = ProtoAnim.SLIDE_IN, dir = ProtoDir.UP),
            ),
            id("Search bar") to listOf(Reaction(ProtoTrigger.TAP, ProtoAction.OPEN_URL, url = "t.me/noderaft")),
            home to (nodes.first { it.id == home }.allInteractions + Reaction(ProtoTrigger.KEY, ProtoAction.NAVIGATE, target = profile, key = "P")),
        )
        val linked = nodes.map { n -> links[n.id]?.let { n.withInteractions(it) } ?: n }
        val flows = page.flows + Flow(newId(), "Menu flow", "feed")
        return doc.copy(pages = listOf(page.copy(nodes = linked.normalized(), flows = flows)) + doc.pages.drop(1))
    }

    private fun idOf(doc: Document, name: String) = doc.pages.first().nodes.first { it.name == name }.id

    // ------------------------------------------------------------------ logic

    @Test
    fun prototypeLogic() {
        val sb = StringBuilder()

        // Older files: a single "reaction", Slide values without a direction
        val old = json.decodeFromString(Node.serializer(), """{"id":"a","type":"RECT","name":"b","reaction":{"action":"NAVIGATE","target":"f2"}}""")
        assertEquals(1, old.allInteractions.size)
        assertEquals(ProtoAnim.SLIDE_IN, old.allInteractions.first().canonical().anim)
        assertEquals(ProtoDir.LEFT, old.allInteractions.first().canonical().dir)
        val up = json.decodeFromString(Node.serializer(), """{"id":"a","type":"RECT","name":"b","reaction":{"anim":"SLIDE_UP","target":"f2"}}""")
        assertEquals(ProtoDir.UP, up.allInteractions.first().canonical().dir)
        val future = json.decodeFromString(Node.serializer(), """{"id":"a","type":"RECT","name":"b","interactions":[{"trigger":"SOMETHING_NEW","target":"f2"}]}""")
        assertEquals(ProtoTrigger.TAP, future.allInteractions.first().trigger)
        sb.appendLine("legacy: ${old.allInteractions.first().canonical()}")

        // Round trip of everything new
        val doc = protoDoc()
        val text = json.encodeToString(Document.serializer(), doc)
        val back = json.decodeFromString(Document.serializer(), text)
        assertEquals(doc.pages.first().flows, back.pages.first().flows)
        assertEquals(doc.pages.first().nodes.map { it.allInteractions }, back.pages.first().nodes.map { it.allInteractions })
        assertEquals(OverlayPos.BOTTOM_CENTER, back.pages.first().nodes.first { it.id == "menu" }.overlay?.position)
        sb.appendLine("round trip: ${text.length} chars, flows=${back.pages.first().flows.map { it.name }}")

        // Easing and springs
        val mid = cubicBezierAt(0f, 0f, 0.58f, 1f, 0.5f)
        assertTrue(mid in 0.5f..1f, "ease out at half: $mid")
        val backPeak = (0..100).maxOf { Reaction(easing = ProtoEasing.EASE_OUT_BACK).ease(it / 100f) }
        assertTrue(backPeak > 1.02f, "ease out back overshoots: $backPeak")
        for (e in listOf(ProtoEasing.GENTLE, ProtoEasing.QUICK, ProtoEasing.BOUNCY, ProtoEasing.SLOW)) {
            val sp = e.springOf()!!
            val secs = springSeconds(sp[0], sp[1], sp[2])
            val peak = (0..200).maxOf { Reaction(easing = e).ease(it / 200f) }
            sb.appendLine("spring $e: ${(secs * 1000).toInt()} ms, peak ${"%.3f".format(peak)}, motionMillis ${Reaction(easing = e, anim = ProtoAnim.PUSH).motionMillis()}")
            assertTrue(secs in 0.2f..3f, "$e settles in $secs s")
        }
        assertEquals(1f, Reaction(easing = ProtoEasing.BOUNCY).ease(1f))

        // Transitions
        val push0 = posesOf(ProtoAnim.PUSH, ProtoDir.LEFT, 0f, 400f, 800f)
        val push1 = posesOf(ProtoAnim.PUSH, ProtoDir.LEFT, 1f, 400f, 800f)
        assertEquals(400f, push0.to.dx)
        assertEquals(0f, push1.to.dx)
        assertEquals(-400f, push1.from!!.dx)
        val moveIn = posesOf(ProtoAnim.MOVE_IN, ProtoDir.UP, 0f, 400f, 800f)
        assertEquals(800f, moveIn.to.dy)
        assertEquals(0f, moveIn.from!!.dy)
        assertEquals(ProtoAnim.MOVE_OUT to ProtoDir.RIGHT, reverseOf(ProtoAnim.MOVE_IN, ProtoDir.LEFT))
        assertEquals(ProtoAnim.SLIDE_OUT to ProtoDir.DOWN, reverseOf(ProtoAnim.SLIDE_IN, ProtoDir.UP))

        // Scrolling: content moves, a fixed layer stays, the range is what sticks out
        val nodes = doc.pages.first().nodes
        val feed = nodes.first { it.id == "feed" }
        val range = scrollRange(nodes, feed)
        sb.appendLine("feed range: $range")
        assertTrue(range.y > 900f && range.x == 0f, "feed scrolls down only: $range")
        val scrolled = applyScroll(nodes, mapOf("feed" to Offset(0f, 300f)))
        assertEquals(nodes.first { it.id == "feed-0" }.y - 300f, scrolled.first { it.id == "feed-0" }.y)
        assertEquals(nodes.first { it.id == "feed-bar" }.y, scrolled.first { it.id == "feed-bar" }.y)
        val restored = applyScroll(scrolled, mapOf("feed" to Offset(0f, 300f)), -1f)
        assertEquals(nodes.first { it.id == "feed-5" }.y, restored.first { it.id == "feed-5" }.y)

        // A label over a button doesn't block the button's interaction
        val home = idOf(doc, "Home")
        val label = nodes.first { it.name == "Button label" && it.parentId == home }
        val at = Offset(label.x + label.w / 2f, label.y + label.h / 2f)
        val chain = playChain(nodes, home, at)
        sb.appendLine("chain at the label: ${chain.map { it.name }}")
        assertTrue(chain.any { it.name == "Button" }, "the button is reached through its label")
        val hit = playHit(nodes, home, at)
        assertEquals("Button", hit?.actor?.name)

        // The editor: connections, the ⊕ handle, new interactions copying the last one, flows
        val state = EditorState(doc)
        state.density = 1f
        state.prototypeMode = true
        val all = state.noodles()
        sb.appendLine("noodles: ${all.map { "${state.nodeMap[it.from]?.name}#${it.index} → ${it.target?.let { t -> state.nodeMap[t]?.name } ?: it.label}" }}")
        assertTrue(all.size >= 6, "every connection is drawn: ${all.size}")
        val card = idOf(doc, "Hero card")
        state.selection = setOf(card)
        state.protoTemplate = Reaction(ProtoTrigger.TAP, ProtoAction.NAVIGATE, anim = ProtoAnim.PUSH, dir = ProtoDir.UP, easing = ProtoEasing.BOUNCY)
        val i0 = state.addInteraction(card, idOf(doc, "Profile"))
        val i1 = state.addInteraction(card, "feed")
        val list = state.interactionsOf(card)
        sb.appendLine("card interactions: ${list.map { "${it.trigger} ${it.action} ${it.anim} ${it.dir} ${it.easing}" }}")
        assertEquals(listOf(0, 1), listOf(i0, i1))
        assertEquals(ProtoAnim.PUSH, list[0].anim)
        assertTrue(list[0].trigger != list[1].trigger, "a second connection gets a free trigger")
        val handle = state.selectedNodes.first().let { n -> Offset(n.x + n.w, n.y + n.h / 2f) }
        assertTrue(state.protoHitAt(handle, touch = true) is app.maket.editor.ProtoHit.Handle, "the ⊕ is on the right edge")
        state.removeInteraction(card, 0)
        assertEquals(1, state.interactionsOf(card).size)
        state.undo()
        assertEquals(2, state.interactionsOf(card).size)
        val flow = state.addFlow(idOf(doc, "Profile"))
        assertNotNull(state.page.flows.firstOrNull { it.id == flow.id })
        sb.appendLine("flows: ${state.page.flows.map { it.name }}")

        File(out, "proto_report.txt").writeText(sb.toString())
    }

    // ------------------------------------------------------------------ screenshots

    private class Loop : kotlinx.coroutines.CoroutineDispatcher() {
        private val queue = java.util.concurrent.ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { queue += block }
        fun run() { var left = 10_000; while (left-- > 0) (queue.poll() ?: return).run() }
    }

    private fun shot(name: String, w: Int, h: Int, density: Float, dark: Boolean = false, ru: Boolean = false, expressive: Boolean = false, actions: (ImageComposeScene, () -> Unit) -> Unit = { _, _ -> }, content: @Composable () -> Unit) {
        I18n.language = if (ru) AppLanguage.RU else AppLanguage.EN
        // Stuck for a minute: say where, instead of only running into the time limit
        val me = Thread.currentThread()
        val watch = kotlin.concurrent.thread(isDaemon = true) {
            try {
                Thread.sleep(60_000)
                repeat(3) {
                    File(out, "stuck_$name.txt").appendText(me.stackTrace.joinToString("\n", "== $name\n", "\n"))
                    Thread.sleep(700)
                }
                File(out, "stuck_$name.txt").appendText(Thread.getAllStackTraces().filter { it.key != me && it.value.any { f -> f.className.startsWith("app.maket") } }.map { (t, st) -> t.name + "\n" + st.joinToString("\n") }.joinToString("\n\n"))
            } catch (_: InterruptedException) {
            }
        }
        // Everything on this one thread: by default a finished delay() goes on in a thread of its own, and the two could block each other
        val loop = Loop()
        val scene = ImageComposeScene(w, h, Density(density), coroutineContext = loop) {
            MaketTheme(mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, expressive = expressive) {
                Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) { content() }
            }
        }
        try {
            var t = 0L
            val frame = { loop.run(); scene.render(t).close(); loop.run(); t += 16_000_000L }
            repeat(10) { frame() }
            Thread.sleep(300)
            repeat(10) { frame() }
            actions(scene, frame)
            repeat(60) { frame() }
            Thread.sleep(300)
            repeat(60) { frame() }
            val data = scene.render(t).encodeToData(EncodedImageFormat.PNG) ?: return
            File(out, "$name.png").writeBytes(data.bytes)
        } finally {
            watch.interrupt()
            scene.close()
            I18n.language = AppLanguage.EN
        }
    }

    private val doc: Document by lazy { protoDoc() }

    @Composable
    private fun fitted(): Document {
        val m = rememberTextMeasurer()
        return remember { doc.withFittedTexts(m) }
    }

    @Test
    fun protoDesktop() = shot("proto_desktop", 1600, 1000, 1f) {
        val d = fitted()
        val avatar = idOf(d, "Avatar")
        EditorScreen(d, AppSettings(showHints = false), {}, {}, {}, initialSelection = setOf(avatar), initialPrototype = true, initialProtoOpen = avatar to 0)
    }

    @Test
    fun protoDesktopAllDark() = shot("proto_desktop_all_dark", 1600, 1000, 1f, dark = true, ru = true) {
        EditorScreen(fitted(), AppSettings(showHints = false), {}, {}, {}, initialPrototype = true)
    }

    @Test
    fun protoDesktopButton() = shot("proto_desktop_button", 1600, 1000, 1f) {
        val d = fitted()
        val b = idOf(d, "Button")
        EditorScreen(d, AppSettings(showHints = false), {}, {}, {}, initialSelection = setOf(b), initialPrototype = true, initialProtoOpen = b to 0)
    }

    @Test
    fun protoPhoneDock() = shot("proto_phone_dock", 412 * 2, 900 * 2, 2f) {
        val d = fitted()
        val fab = idOf(d, "FAB")
        EditorScreen(d, AppSettings(showHints = false), {}, {}, {}, initialSelection = setOf(fab), initialDockOpen = true, initialPrototype = true, initialProtoOpen = fab to 1)
    }

    @Test
    fun protoPhoneDockExpressive() = shot("proto_phone_dock_e", 412 * 2, 900 * 2, 2f, expressive = true) {
        val d = fitted()
        val fab = idOf(d, "FAB")
        EditorScreen(d, AppSettings(showHints = false, expressiveUi = true), {}, {}, {}, initialSelection = setOf(fab), initialDockOpen = true, initialPrototype = true, initialProtoOpen = fab to 1)
    }

    @Test
    fun protoPhone() = shot("proto_phone_ru", 412 * 2, 900 * 2, 2f, ru = true) {
        EditorScreen(fitted(), AppSettings(showHints = false), {}, {}, {}, initialPrototype = true)
    }

    @Test
    fun protoPhoneFlows() = shot("proto_phone_flows", 412 * 2, 900 * 2, 2f) {
        EditorScreen(fitted(), AppSettings(showHints = false), {}, {}, {}, initialPrototype = true, initialDockOpen = true)
    }

    /** Play: an overlay opened by a timer on the first screen (bottom sheet over a dimmed screen). */
    @Test
    fun playOverlay() = shot("play_proto_overlay", 412 * 2, 900 * 2, 2f) {
        val d = fitted()
        val st = remember {
            val home = idOf(d, "Home")
            val p = d.pages.first()
            val timed = p.nodes.map { n ->
                if (n.id == home) n.withInteractions(listOf(Reaction(ProtoTrigger.AFTER_DELAY, ProtoAction.OPEN_OVERLAY, target = "menu", anim = ProtoAnim.MOVE_IN, dir = ProtoDir.UP, easing = ProtoEasing.EASE_OUT, delay = 0)))
                else n
            }
            EditorState(d.copy(pages = listOf(p.copy(nodes = timed)) + d.pages.drop(1))).apply { playStart = home }
        }
        PlayScreen(st) {}
    }

    /** Play: the feed dragged up — posts scroll under the top bar, which stays. */
    @Test
    fun playScroll() = shot("play_proto_scroll", 412 * 2, 900 * 2, 2f, actions = { scene, frame ->
        val x = 412f
        var y = 1300f
        var time = 1000L
        scene.sendPointerEvent(PointerEventType.Press, Offset(x, y), timeMillis = time, type = PointerType.Touch)
        frame()
        repeat(12) {
            y -= 50f
            time += 16
            scene.sendPointerEvent(PointerEventType.Move, Offset(x, y), timeMillis = time, type = PointerType.Touch)
            frame()
        }
        scene.sendPointerEvent(PointerEventType.Release, Offset(x, y), timeMillis = time + 16, type = PointerType.Touch)
        frame()
    }) {
        val d = fitted()
        val st = remember { EditorState(d).apply { playStart = "feed" } }
        PlayScreen(st) {}
    }

    /** The GIF writer: two frames, read back by Java's own GIF reader. */
    @Test
    fun gifWriter() {
        val w = 40; val h = 30
        val g = app.maket.editor.GifWriter(w, h)
        val a = IntArray(w * h) { 0xFF6750A4.toInt() }
        val b = a.copyOf().also { for (y in 10 until 20) for (x in 5 until 25) it[y * w + x] = 0xFFFFD8E4.toInt() }
        g.add(a, 0)
        g.add(b, 100)
        g.add(b, 100) // unchanged: the previous frame just stays longer
        val bytes = g.finish(500)
        File(out, "proto_test.gif").writeBytes(bytes)
        val reader = javax.imageio.ImageIO.getImageReadersByFormatName("gif").next()
        reader.input = javax.imageio.ImageIO.createImageInputStream(java.io.ByteArrayInputStream(bytes))
        assertEquals(2, reader.getNumImages(true))
        val second = reader.read(1)
        assertEquals(20, second.width)
        assertEquals(10, second.height)
        val first = reader.read(0)
        // Dithered: a 4×4 patch averages back to the colour
        var r = 0; var bl = 0
        for (y in 0 until 4) for (x in 0 until 4) { val c = java.awt.Color(first.getRGB(x, y)); r += c.red; bl += c.blue }
        r /= 16; bl /= 16
        assertTrue(kotlin.math.abs(r - 0x67) < 20 && kotlin.math.abs(bl - 0xA4) < 20, "colour survives: $r $bl")
    }

    /** Copying screens together: their links point at the copies. */
    @Test
    fun copiesKeepLinksInside() {
        val d = protoDoc()
        val nodes = d.pages.first().nodes
        val home = idOf(d, "Home")
        val profile = idOf(d, "Profile")
        val (copies, roots) = nodes.copySubtrees(listOf(home, profile))
        val newProfile = roots[1]
        val button = copies.first { it.name == "Button" }
        assertEquals(newProfile, button.allInteractions.first().target)
    }

    /** The prototype as a web page. */
    @Test
    fun htmlExport() {
        val d = protoDoc()
        var html: String? = null
        val scene = ImageComposeScene(200, 200, Density(1f)) {
            val m = rememberTextMeasurer()
            remember { html = EditorState(d.withFittedTexts(m)).prototypeHtml(m) }
        }
        try { scene.render(0).close() } finally { scene.close() }
        val page = assertNotNull(html)
        File(out, "proto_prototype.html").writeText(page)
        assertTrue(page.contains("data:image/png;base64,"), "screens are pictures")
        assertTrue(page.contains("\"a\":\"OPEN_OVERLAY\""), "overlay interactions are there")
        assertTrue(!page.contains("/*DATA*/"))
    }

    /** Play in a phone: the device around the screen, the feed scrolling inside it. */
    @Test
    fun playDevice() = shot("play_proto_device", 412 * 2, 900 * 2, 2f) {
        val d = fitted()
        val st = remember {
            val p = d.pages.first()
            EditorState(d.copy(pages = listOf(p.copy(protoDevice = "iphone")) + d.pages.drop(1))).apply { playStart = idOf(d, "Home") }
        }
        PlayScreen(st) {}
    }

    /** A tap on ⊕: the strip of frames to connect to. */
    @Test
    fun protoPicker() = shot("proto_phone_picker", 412 * 2, 900 * 2, 2f, actions = { _, _ -> }) {
        val d = fitted()
        val b = idOf(d, "Hero card")
        EditorScreen(d, AppSettings(showHints = true), {}, {}, {}, initialSelection = setOf(b), initialPrototype = true, initialProtoPick = b)
    }

    /** The first-steps card in prototype mode (tips on). */
    @Test
    fun protoCoach() = shot("proto_desktop_coach", 1600, 1000, 1f) {
        EditorScreen(fitted(), AppSettings(showHints = true), {}, {}, {}, initialPrototype = true)
    }
}
