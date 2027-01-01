// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.maket.data.AppSettings
import app.maket.data.VideoStore
import app.maket.editor.EditorScreen
import app.maket.editor.EditorState
import app.maket.editor.PlayScreen
import app.maket.editor.VideoStage
import app.maket.editor.size
import app.maket.platform.openVideo
import app.maket.platform.videoInfo
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/** On an emulator: videos, glass and 3D as Android draws them (pictures go to the branch android-shots). */
@RunWith(AndroidJUnit4::class)
class PhoneTest {
    private val auto get() = InstrumentationRegistry.getInstrumentation().uiAutomation
    private lateinit var scene: ActivityScenario<MainActivity>

    @Before
    fun start() {
        scene = ActivityScenario.launch(MainActivity::class.java)
        Thread.sleep(25000)
        File(VideoStore.path(TestClip.NAME)).apply { parentFile?.mkdirs(); writeBytes(TestClip.bytes) }
    }

    private fun shot(name: String): Bitmap {
        val b = auto.takeScreenshot()
        File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return b.copy(Bitmap.Config.ARGB_8888, false)
    }

    private fun red(b: androidx.compose.ui.graphics.ImageBitmap): Int {
        val s = b.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val c = s.getPixel(s.width / 2, s.height * 3 / 4); val top = s.getPixel(s.width / 2, s.height / 16)
        assertTrue("the blue band is on top: ${Integer.toHexString(top)} / ${Integer.toHexString(c)}", (top and 255) > 120 && (c and 255) < 80)
        return c shr 16 and 255
    }

    @Test
    fun videoPlaysInTime() {
        val path = VideoStore.path(TestClip.NAME)
        val info = runBlocking { videoInfo(path) }
        assertNotNull(info); info!!
        assertEquals(160 to 120, info.width to info.height); assertTrue(info.sound); assertTrue("${info.length}", abs(info.length - 2f) < 0.3f)
        val p = openVideo(path, 160, 120)!!
        try {
            val t0 = System.nanoTime(); var first: androidx.compose.ui.graphics.ImageBitmap? = null
            while (first == null && System.nanoTime() - t0 < 10e9) { first = p.frame(); Thread.sleep(8) }
            assertNotNull("the first picture comes while it stands", first)
            assertTrue(red(first!!) < 60)
            p.play(); val began = System.nanoTime(); var n = 0; var last = 0
            while (!p.ended && System.nanoTime() - began < 10e9) { p.frame()?.let { n++; last = red(it) }; Thread.sleep(8) }
            android.util.Log.i("Noderaft", "video: $n pictures, last $last, ${(System.nanoTime() - began) / 1e9} s")
            assertTrue("ends", p.ended); assertTrue("$n pictures", n > 10); assertTrue("goes on: $last", last > 150)
        } finally { p.close() }
    }

    @Test
    fun playMode() {
        val doc = TestClip.document()
        scene.onActivity { a -> a.setContent { MaketTheme(mode = ThemeMode.LIGHT, expressive = false) { PlayScreen(remember { EditorState(doc) }) {} } } }
        Thread.sleep(6000)
        assertTrue("plays", VideoStage.playing?.isPlaying("v") == true); assertNotNull(VideoStage.playing?.picture("v"))
        shot("play_1"); Thread.sleep(700); shot("play_2")
    }

    @Test
    fun editor() {
        val doc = TestClip.document()
        // (twice: a freshly booted emulator may start the activity anew in between)
        repeat(2) {
            scene.onActivity { a -> a.setContent { MaketTheme(mode = ThemeMode.LIGHT, expressive = false) { EditorScreen(doc, AppSettings(showHints = false), {}, {}, {}, initialSelection = setOf("v")) } } }
            Thread.sleep(6000)
        }
        shot("editor")
    }

    private val out = StringBuilder()

    /** A finger from [y0] to [y1] within [ms], as a real one: an event every 8 ms. */
    private fun swipe(x: Float, y0: Float, y1: Float, ms: Int, side: Float = 0f, /** Evenly, and at rest before it is lifted: nothing is thrown. */ rest: Boolean = false) {
        val t0 = android.os.SystemClock.uptimeMillis(); val n = ms / 8
        fun send(a: Int, k: Float) {
            // (a finger, not "something": what is held is told from what a mouse presses)
            val who = arrayOf(android.view.MotionEvent.PointerProperties().apply { id = 0; toolType = android.view.MotionEvent.TOOL_TYPE_FINGER })
            val at = arrayOf(android.view.MotionEvent.PointerCoords().apply { this.x = x + side * (if (rest) (k * 1.6f).coerceAtMost(1f) else 1f - (1f - k) * (1f - k) * (1f - k)); this.y = y0 + (y1 - y0) * k; pressure = 1f; size = 1f })
            val e = android.view.MotionEvent.obtain(t0, android.os.SystemClock.uptimeMillis(), a, 1, who, at, 0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0)
            auto.injectInputEvent(e, a != android.view.MotionEvent.ACTION_MOVE); e.recycle()
        }
        send(android.view.MotionEvent.ACTION_DOWN, 0f)
        for (i in 1..n) { Thread.sleep((t0 + i * 8 - android.os.SystemClock.uptimeMillis()).coerceAtLeast(0)); send(android.view.MotionEvent.ACTION_MOVE, i / n.toFloat()) }
        send(android.view.MotionEvent.ACTION_UP, 1f)
    }

    /** A long feed in Play mode, flicked: what a frame costs the app's own thread (the emulator's graphics are software). */
    @Test
    fun feedScrolls() {
        fun f(c: Long) = listOf(app.maket.model.Fill(c))
        val rows = (0 until 80).flatMap { i ->
            val y = 100f + i * 130f; val id = "c$i"
            listOf(
                app.maket.model.Node(id, app.maket.model.NodeType.FRAME, "Card", parentId = "s", x = 16f, y = y, w = 380f, h = 116f, cornerRadius = 24f, clip = true, fills = f(if (i % 2 == 0) 0xFFEADDFF else 0xFFFFD8E4),
                    effects = listOf(app.maket.model.Effect(app.maket.model.EffectType.DROP_SHADOW, blur = 12f, y = 4f, color = 0x40000000))),
                app.maket.model.Node("$id-s", app.maket.model.NodeType.STAR, "Star", parentId = id, x = 32f, y = y + 18f, w = 80f, h = 80f, cornerRadius = 8f, fills = f(0xFF6750A4)),
                app.maket.model.Node("$id-t", app.maket.model.NodeType.TEXT, "Title", parentId = id, x = 130f, y = y + 24f, w = 240f, h = 28f, text = "Card number $i", fontSize = 20f, fills = f(0xFF1D1B20)),
                app.maket.model.Node("$id-b", app.maket.model.NodeType.TEXT, "Body", parentId = id, x = 130f, y = y + 56f, w = 240f, h = 40f, text = "Some words about what is on this card, two lines of them", fontSize = 14f, fills = f(0xFF49454F)),
            )
        }
        val screen = app.maket.model.Node("s", app.maket.model.NodeType.FRAME, "Pixel", w = 412f, h = 850f, clip = true, overflow = 1, fills = f(0xFFFFFFFF))
        val doc = app.maket.model.Document("feed", "Feed", listOf(app.maket.model.Page("p", "P", nodes = listOf(screen) + rows)))
        val draws = java.util.Collections.synchronizedList(ArrayList<Double>())
        scene.onActivity { a ->
            a.window.addOnFrameMetricsAvailableListener({ _, m, _ -> draws += (m.getMetric(android.view.FrameMetrics.DRAW_DURATION) + m.getMetric(android.view.FrameMetrics.ANIMATION_DURATION) + m.getMetric(android.view.FrameMetrics.INPUT_HANDLING_DURATION)) / 1e6 }, android.os.Handler(android.os.Looper.getMainLooper()))
            a.setContent { MaketTheme(mode = ThemeMode.LIGHT, expressive = true) { PlayScreen(remember { EditorState(doc) }) {} } }
        }
        Thread.sleep(6000); shot("feed_0"); draws.clear()
        repeat(4) { swipe(500f, 1500f, 600f, 130); Thread.sleep(900) }
        shot("feed_1")
        val s = draws.toList().sorted()
        android.util.Log.i("Noderaft", "feed: ${s.size} frames, half ${s.getOrNull(s.size / 2)} ms, slow ${s.getOrNull(s.size * 95 / 100)} ms")
        // A finger that sets out sideways and then goes up
        val a = shotOf(); swipe(300f, 1500f, 900f, 260, side = 260f); Thread.sleep(1500); val b = shot("feed_2")
        android.util.Log.i("Noderaft", "feed: a curved swipe moves it: ${!same(a, b)}")
    }

    private fun shotOf() = auto.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)
    private fun same(a: Bitmap, b: Bitmap): Boolean { var d = 0; for (y in 500 until 1500 step 7) for (x in 200 until 900 step 9) if (a.getPixel(x, y) != b.getPixel(x, y)) d++; return d < 200 }

    /** A design from a computer, with photos larger than a phone can draw, opened from another app; then the app started anew. */
    @Test
    fun opensSharedFile() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val images = HashMap<String, String>()
        for (i in 0 until 3) {
            val big = Bitmap.createBitmap(9000, 6000, Bitmap.Config.RGB_565); val c = android.graphics.Canvas(big); c.drawColor(0xFF6750A4.toInt()); c.drawCircle(4500f, 3000f, 2000f + i * 300f, android.graphics.Paint().apply { color = 0xFFFFD8E4.toInt() })
            val o = java.io.ByteArrayOutputStream(); big.compress(Bitmap.CompressFormat.JPEG, 90, o); big.recycle()
            images["i$i"] = android.util.Base64.encodeToString(o.toByteArray(), android.util.Base64.NO_WRAP)
        }
        // (and what a damaged file may hold: a layer twice, two inside each other)
        val nodes = (0 until 3).map { app.maket.model.Node("n$it", app.maket.model.NodeType.IMAGE, "Photo", x = 20f, y = 20f + it * 260f, w = 360f, h = 240f, imageId = "i$it") } +
            app.maket.model.Node("n0", app.maket.model.NodeType.RECT, "Twice", w = 10f, h = 10f) +
            app.maket.model.Node("g1", app.maket.model.NodeType.GROUP, "A", parentId = "g2", w = 10f, h = 10f) + app.maket.model.Node("g2", app.maket.model.NodeType.GROUP, "B", parentId = "g1", w = 10f, h = 10f)
        val doc = app.maket.model.Document("shared-big", "От друга", listOf(app.maket.model.Page("p", "P", nodes = nodes)), images = images, updatedAt = 5L)
        val file = File(ctx.cacheDir, "shared/От друга.v2.noderaft").apply { parentFile!!.mkdirs(); writeText(app.maket.data.Repository.json.encodeToString(app.maket.model.Document.serializer(), doc)) }
        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val open = android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, "application/octet-stream").addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        assertNotNull("the app offers itself", ctx.packageManager.resolveActivity(android.content.Intent(open).setPackage(ctx.packageName), 0))
        ctx.startActivity(open.setPackage(ctx.packageName))
        Thread.sleep(12000); shot("shared_editor")
        val kept = runBlocking { app.maket.data.Repository.load("shared-big") }
        assertNotNull("saved", kept); assertEquals("От друга", kept!!.name); assertEquals(5, kept.pages[0].nodes.size)
        scene.close(); scene = ActivityScenario.launch(MainActivity::class.java); Thread.sleep(8000); shot("shared_home")
        // Something that isn't a design says so
        val junk = File(ctx.cacheDir, "shared/junk.noderaft").apply { writeText("{\"oops\": tru") }
        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", junk), "application/octet-stream").addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK).setPackage(ctx.packageName))
        Thread.sleep(4000); shot("shared_junk")
    }

    /** Glass and frosted components turned in 3D on a real Android canvas: flat, tilted, thick, rounded. */
    @Test
    fun componentsIn3d() {
        val all = app.maket.editor.IosLibrary + app.maket.editor.OneUiLibrary
        val nodes = ArrayList<app.maket.model.Node>()
        val keys = listOf("ios-tabbar", "ios-glass-card", "oui-gallery-menu", "ios-navbar")
        for (i in 0 until 60) nodes += app.maket.model.Node("line$i", app.maket.model.NodeType.RECT, "", x = 0f, y = i * 30f, w = 1700f, h = 14f, fills = listOf(app.maket.model.Fill(listOf(0xFFFF5252, 0xFF448AFF, 0xFF00BFA5, 0xFFFFB300)[i % 4])))
        for ((r, k) in keys.withIndex()) for (c in 0 until 4) {
            val built = all.first { it.key == k }.build(androidx.compose.ui.geometry.Offset(30f + c * 420f, 40f + r * 300f)); val id = "$r-$c-"
            nodes += built.map { it.copy(id = id + it.id, parentId = it.parentId?.let { p -> id + p }) }.map { n -> if (n.parentId != null || c == 0) n else n.copy(tiltX = 20f, tiltY = -25f, camera = 900f, depth = if (c > 1) 24f else 0f, bevel = if (c > 2) 8f else 0f) }
        }
        val doc = app.maket.model.Document("three", "Three", listOf(app.maket.model.Page("p", "P", nodes = nodes)))
        scene.onActivity { a -> a.setContent { MaketTheme(mode = ThemeMode.LIGHT, expressive = true) { app.maket.editor.EditorScreen(remember { doc }, app.maket.data.AppSettings(lesson = 33), {}, {}, {}) } } }
        Thread.sleep(9000); shot("solid_components")
    }

    private fun find(text: String): android.graphics.Rect? {
        val root = auto.rootInActiveWindow ?: return null
        val all = ArrayDeque(listOf(root))
        while (all.isNotEmpty()) { val n = all.removeFirst(); if (n.text?.toString() == text || n.contentDescription?.toString() == text) return android.graphics.Rect().also { n.getBoundsInScreen(it) }; for (i in 0 until n.childCount) n.getChild(i)?.let { all += it } }
        return null
    }
    /** Where the plugin's page is on the screen. */
    private fun web(): android.graphics.Rect? {
        var r: android.graphics.Rect? = null
        fun look(v: android.view.View) { if (v is android.webkit.WebView) { val at = IntArray(2); v.getLocationOnScreen(at); r = android.graphics.Rect(at[0], at[1], at[0] + v.width, at[1] + v.height) } else if (v is android.view.ViewGroup) for (i in 0 until v.childCount) look(v.getChildAt(i)) }
        scene.onActivity { look(it.window.decorView) }
        return r
    }
    private fun tap(text: String): Boolean {
        val end = System.nanoTime() + 20e9.toLong(); var r = find(text)
        while (r == null && System.nanoTime() < end) { Thread.sleep(300); r = find(text) }
        r ?: return false
        swipe(r.exactCenterX(), r.exactCenterY(), r.exactCenterY(), 60); return true
    }

    /** A plugin with a window on a phone: its engine, its page in Android's web view and what they say to each other. */
    @Test
    fun aPluginWithAWindow() {
        val doc = app.maket.model.Document("plug", "Plugin", listOf(app.maket.model.Page("p", "P", nodes = listOf(app.maket.model.Node("a", app.maket.model.NodeType.RECT, "Box", x = 0f, y = 0f, w = 100f, h = 100f, fills = listOf(app.maket.model.Fill(0xFF2E7D45)))))))
        var st: EditorState? = null; fun layers() = st!!.document.pages[0].nodes
        StartAt.words = setOf("plugin")
        try {
            scene.onActivity { a -> a.setContent { MaketTheme(mode = ThemeMode.LIGHT, expressive = true) { EditorScreen(remember { doc }, AppSettings(lesson = 33, showHints = false), {}, {}, {}, initialSelection = setOf("a"), onState = { st = it }) } } }
            Thread.sleep(9000); shot("plugin_window")
            // (the page has taken the colour of the selected layer: the plugin's code has spoken to it)
            // (old web views don't tell what is in them: there the button is pressed where it stands, at the page's lower edge)
            val pressed = tap("Make shades") || tap("Создать оттенки") || web()?.let { r -> swipe(r.exactCenterX(), r.bottom - r.width() * .14f, r.bottom - r.width() * .14f, 60); true } ?: false
            Thread.sleep(3500); shot("plugin_done")
            // The window goes over the screen's edge by its head, and comes back
            val w = web()!!; val head = w.top - w.width() * .08f
            swipe(w.left + 60f, head, head, 500, side = w.width() * .7f); Thread.sleep(1200); shot("plugin_aside")
            val out = web()!!; swipe(out.left + 60f, head, head, 500, side = -w.width() * .7f); Thread.sleep(1000)
            android.util.Log.i("Noderaft", "window: ${w.left} → ${out.left} → ${web()!!.left}")
            assertTrue("the window is over the edge: ${w.left} → ${out.left}", out.left - w.left > w.width() / 3)
            val folded = tap("Fold") || tap("Свернуть"); Thread.sleep(1200); shot("plugin_folded")
            android.util.Log.i("Noderaft", "plugin: pressed $pressed, folded $folded, layers ${layers().size}, ${layers().map { it.name }.take(12)}")
            assertTrue("the button is there", pressed)
            assertTrue("ten shades: ${layers().map { it.name }}", layers().any { it.name == "Primary/900" })
            assertTrue("of the layer's colour", layers().first { it.name == "Primary/500" }.fills.first().color == 0xFF2E7D45)
        } finally { StartAt.words = emptySet() }
    }

    /** The engine itself on this phone: quick, and stopped when it runs in circles. */
    @Test
    fun pluginsAreQuickHereToo() {
        fun run(code: String, most: Long): Pair<EditorState, app.maket.plugins.PluginRun> {
            val state = EditorState(app.maket.model.Document("q", "Q", listOf(app.maket.model.Page("p", "P")))); state.canvasSize = androidx.compose.ui.geometry.Size(1000f, 1000f)
            val r = app.maket.plugins.PluginRun(app.maket.plugins.Plugin("q", mapOf("manifest.json" to """{"name":"Q","api":"1.0.0","main":"code.js"}""", "code.js" to code)), state, null, null, app.maket.plugins.PluginAround(onScreen = { f -> runBlocking(kotlinx.coroutines.Dispatchers.Main) { f() } }))
            val t = System.nanoTime(); r.start(); while (!r.over && System.nanoTime() - t < most * 1_000_000) Thread.sleep(5)
            android.util.Log.i("Noderaft", "plugin code: over ${r.over} in ${(System.nanoTime() - t) / 1_000_000} ms, ${r.failed.orEmpty()} ${r.console.joinToString { it.text }}")
            return state to r
        }
        val (s, r) = run("for (let i = 0; i < 1000; i++) { const b = figma.createRectangle(); b.x = i % 40 * 110; b.y = Math.floor(i / 40) * 110; b.name = 'Квадрат ' + i }\nconsole.log(figma.currentPage.findAll(n => n.name.endsWith('7')).length)\nfigma.closePlugin()", 60_000)
        assertEquals(null, r.failed); assertEquals(1000, s.page.nodes.size); assertTrue(r.console.any { it.text == "100" })
        val (_, e) = run("while (true) {}", 1500); e.stop(); Thread.sleep(1500); assertTrue("an endless one stops", e.over)
    }

    /** Texts seen from near: in a screen far from the page's corner, in rounded and turned ones, on their own, and letters larger than the screen. */
    @Test
    fun textUpClose() {
        fun f(c: Long) = listOf(app.maket.model.Fill(c))
        val nodes = ArrayList<app.maket.model.Node>()
        val frame = app.maket.model.Node("", app.maket.model.NodeType.FRAME, "Screen", w = 360f, h = 780f, fills = f(0xFFFFFFFF))
        val text = app.maket.model.Node("", app.maket.model.NodeType.TEXT, "T", w = 300f, h = 40f, fills = f(0xFF000000), text = "HHHHHHHHH", fontSize = 24f, autoWidth = false)
        val spots = LinkedHashMap<String, androidx.compose.ui.geometry.Rect>()
        fun put(name: String, x: Float, y: Float, inside: app.maket.model.Node?) {
            if (inside != null) nodes += inside.copy(id = "f$name", x = x, y = y)
            nodes += text.copy(id = "t$name", parentId = if (inside != null) "f$name" else null, x = x + 24f, y = y + 600f)
            spots[name] = androidx.compose.ui.geometry.Rect(x + 24f, y + 596f, x + 144f, y + 640f)
        }
        put("near", 0f, 0f, frame); put("far", 1300f, 900f, frame); put("round", 1300f, 1900f, frame.copy(cornerRadius = 40f))
        put("open", 1800f, 900f, frame.copy(clip = false)); put("loose", 2300f, 900f, null); put("before", -900f, -1500f, frame)
        val doc = app.maket.model.Document("near", "Near", listOf(app.maket.model.Page("p", "P", nodes = nodes)))
        var st: EditorState? = null
        scene.onActivity { a -> a.setContent { MaketTheme(mode = ThemeMode.LIGHT, expressive = true) { EditorScreen(remember { doc }, AppSettings(lesson = 33, showHints = false), {}, {}, {}, onState = { st = it }) } } }
        Thread.sleep(8000)
        val lost = ArrayList<String>()
        for ((name, r) in spots) for (most in listOf(2f, 6f, 24f)) {
            scene.onActivity { st!!.zoomToRect(if (most > 20f) androidx.compose.ui.geometry.Rect(r.left, r.top, r.left + 24f, r.bottom) else r, most, animate = false) }
            Thread.sleep(1500)
            val b = shotOf(); var dark = 0
            for (y in b.height / 4 until b.height * 3 / 4 step 3) for (x in 0 until b.width step 3) { val c = b.getPixel(x, y); if ((c shr 16 and 255) < 60 && (c shr 8 and 255) < 60 && (c and 255) < 60) dark++ }
            android.util.Log.i("Noderaft", "up close: $name at ${st!!.scale}: $dark dark")
            if (name == "far") shot("near_${most.toInt()}")
            if (dark < 60) lost += "$name × ${st!!.scale}"
        }
        assertTrue("texts not seen: $lost", lost.isEmpty())
    }

    /** A blur that grows along the layer, masks and see-through groups, as a phone paints them. */
    @Test
    fun fadesAndMasks() {
        fun f(c: Long) = listOf(app.maket.model.Fill(c))
        val nodes = ArrayList<app.maket.model.Node>()
        for (i in 0 until 4) {
            val x = i % 2 * 200f; val y = i / 2 * 220f
            nodes += app.maket.model.Node("f$i", app.maket.model.NodeType.FRAME, "f$i", null, x, y, 180f, 200f, fills = f(0xFF6750A4), cornerRadius = 24f, effects = listOf(app.maket.model.Effect(app.maket.model.EffectType.LAYER_BLUR, blur = 40f, progressive = true, progDir = i)))
            for (j in 0 until 4) nodes += app.maket.model.Node("t$i$j", app.maket.model.NodeType.TEXT, "t", "f$i", x + 16f, y + 16f + j * 44f, 150f, 30f, text = "Progressive", fontSize = 24f, fills = f(0xFFFFFFFF))
        }
        nodes += app.maket.model.Node("g", app.maket.model.NodeType.GROUP, "g", null, 0f, 450f, 180f, 120f)
        nodes += app.maket.model.Node("m", app.maket.model.NodeType.TEXT, "m", "g", 0f, 450f, 180f, 120f, text = "Mask", fontSize = 72f, fontWeight = 700, isMask = true, fills = f(0xFF000000))
        nodes += app.maket.model.Node("r", app.maket.model.NodeType.RECT, "r", "g", 0f, 450f, 180f, 120f, fills = listOf(app.maket.model.Fill(0xFFFF0000, type = app.maket.model.FillType.LINEAR, stops = listOf(app.maket.model.GradientStop(0f, 0xFFFF0000), app.maket.model.GradientStop(1f, 0xFF0000FF)))))
        nodes += app.maket.model.Node("h", app.maket.model.NodeType.GROUP, "h", null, 200f, 450f, 180f, 120f, opacity = 0.5f)
        nodes += app.maket.model.Node("h1", app.maket.model.NodeType.RECT, "h1", "h", 200f, 450f, 110f, 80f, fills = f(0xFFFF0000)); nodes += app.maket.model.Node("h2", app.maket.model.NodeType.RECT, "h2", "h", 260f, 490f, 110f, 80f, fills = f(0xFF0000FF))
        // …a blur inside a see-through group, and frost that grows over what is behind it
        nodes += app.maket.model.Node("k", app.maket.model.NodeType.GROUP, "k", null, 0f, 600f, 180f, 120f, opacity = 0.6f)
        nodes += app.maket.model.Node("k1", app.maket.model.NodeType.RECT, "k1", "k", 0f, 600f, 110f, 80f, fills = f(0xFF00796B), effects = listOf(app.maket.model.Effect(app.maket.model.EffectType.LAYER_BLUR, blur = 20f)))
        nodes += app.maket.model.Node("k2", app.maket.model.NodeType.RECT, "k2", "k", 60f, 640f, 110f, 80f, fills = f(0xFFFFA000), effects = listOf(app.maket.model.Effect(app.maket.model.EffectType.LAYER_BLUR, blur = 20f, progressive = true)))
        for (j in 0 until 6) nodes += app.maket.model.Node("l$j", app.maket.model.NodeType.RECT, "l", null, 200f, 600f + j * 20f, 180f, 8f, fills = f(0xFF1746C4))
        nodes += app.maket.model.Node("gl", app.maket.model.NodeType.RECT, "gl", null, 200f, 600f, 180f, 120f, fills = f(0x22FFFFFF), effects = listOf(app.maket.model.Effect(app.maket.model.EffectType.BACKGROUND_BLUR, blur = 24f, progressive = true)))
        val doc = app.maket.model.Document("fades", "Fades", listOf(app.maket.model.Page("p", "P", nodes = nodes)))
        scene.onActivity { a -> a.setContent { MaketTheme(mode = ThemeMode.LIGHT, expressive = true) { EditorScreen(remember { doc }, AppSettings(lesson = 33, showHints = false), {}, {}, {}) } } }
        Thread.sleep(8000); shot("fades")
    }

    /** What is on the screen, by its text or description. */
    private fun seen(text: String, tries: Int = 20, last: Boolean = false): android.graphics.Rect? {
        val found = ArrayList<android.view.accessibility.AccessibilityNodeInfo>()
        fun walk(n: android.view.accessibility.AccessibilityNodeInfo?, what: String) {
            n ?: return
            if (n.isVisibleToUser && (n.text?.toString()?.startsWith(what) == true || n.contentDescription?.toString() == what)) found += n
            for (i in 0 until n.childCount) walk(n.getChild(i), what)
        }
        repeat(tries) {
            // (new Androids answer from what they remember of the screen)
            if (android.os.Build.VERSION.SDK_INT >= 34) auto.clearCache()
            // (a slow emulator says that its own launcher doesn't answer, over everything)
            walk(auto.rootInActiveWindow, "Wait"); found.firstOrNull()?.let { it.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK); Thread.sleep(1500) }; found.clear()
            walk(auto.rootInActiveWindow, text)
            // (after a menu has closed, Android 9 goes on asking the window that is no more)
            if (found.isEmpty()) {
                auto.serviceInfo = auto.serviceInfo.apply { flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
                auto.windows.forEach { walk(it.root, text) }
            }
            (if (last) found.lastOrNull() else found.firstOrNull())?.let { n -> return android.graphics.Rect().also { n.getBoundsInScreen(it) } }
            Thread.sleep(500)
        }
        return null
    }
    private fun press(text: String, last: Boolean = false) { val r = seen(text, last = last); assertNotNull("«$text» is on the screen", r); swipe(r!!.exactCenterX(), r.exactCenterY(), r.exactCenterY(), 48); Thread.sleep(2500) }
    private fun hold(x: Float, y: Float) { swipe(x, y, y, 1200); Thread.sleep(2500) }
    private fun goBack() { auto.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK); Thread.sleep(2000) }
    private fun inRussian(f: () -> Unit) { val was = app.maket.ui.I18n.language; app.maket.ui.I18n.language = app.maket.ui.AppLanguage.RU; try { f() } finally { app.maket.ui.I18n.language = was } }
    private var ed: EditorState? = null
    private var opened = 0
    private fun openEditor(picked: String, dark: Boolean = false, expressive: Boolean = true) {
        fun f(c: Long) = listOf(app.maket.model.Fill(c))
        val doc = app.maket.model.Document("bar${++opened}", "Панель", listOf(app.maket.model.Page("p", "P", nodes = listOf(
            app.maket.model.Node("s", app.maket.model.NodeType.FRAME, "Экран", w = 360f, h = 780f, fills = f(0xFFFFFFFF)),
            app.maket.model.Node("c", app.maket.model.NodeType.RECT, "Карточка", parentId = "s", x = 24f, y = 60f, w = 312f, h = 180f, cornerRadius = 24f, fills = f(0xFF6750A4)),
            app.maket.model.Node("t", app.maket.model.NodeType.TEXT, "Подпись", parentId = "s", x = 24f, y = 720f, w = 200f, h = 28f, text = "Внизу экрана", fontSize = 22f, fills = f(0xFF1D1B20)),
        ))))
        repeat(2) {
            scene.onActivity { a -> a.setContent { MaketTheme(mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, expressive = expressive) { app.maket.ui.components.SheetHost { EditorScreen(doc, AppSettings(showHints = false), {}, {}, {}, initialSelection = setOf(picked), onState = { ed = it }) } } } }
            Thread.sleep(6000)
        }
    }

    /** The bottom bar on a phone, the sheet of actions behind its last button, the menu under a held finger, and a message above an open sheet. */
    @Test
    fun barAndMessages() = inRussian {
        openEditor("c")
        seen("Дублировать"); shot("bar_picked")
        val m = auto.takeScreenshot().let { it.width to it.height }
        // A finger held on the layer, then on the empty canvas beside the screen
        hold(m.first / 2f, m.second * 0.34f); shot("bar_held"); assertNotNull("the menu for a held layer", seen("Сгруппировать")); goBack()
        assertTrue("\"back\" closes it, and only it", seen("Сгруппировать", 1) == null && ed!!.selection == setOf("c"))
        val bar = seen("Дублировать")!!
        // (not thrown: what a slow emulator sees of a finger that brakes is now and then a throw the other way)
        repeat(2) { swipe(m.first * 0.7f, bar.exactCenterY(), bar.exactCenterY(), 400, side = -m.first * 0.6f, rest = true); Thread.sleep(1200) }
        shot("bar_end")
        // (once before: the very first opening is slow on an emulator just started, and it is the touch after that counts)
        press("Все действия"); goBack()
        press("Все действия"); shot("bar_all")
        // A tap beside the sheet closes it, and the canvas goes with the very next touch
        val was = ed!!.offset
        swipe(m.first / 2f, m.second * 0.1f, m.second * 0.1f, 40); Thread.sleep(60)
        swipe(m.first / 2f, m.second * 0.30f, m.second * 0.42f, 160)
        Thread.sleep(1500); assertTrue("the canvas moved at once: $was, ${ed!!.offset}, ${ed!!.nodeMap["c"]}", ed!!.offset != was || ed!!.nodeMap.getValue("c").y != 60f)
        press("Все действия")
        press("Удалить"); assertNotNull("says it is gone", seen("Удалено")); shot("bar_tools")
        assertTrue("nothing picked, no «⋯»", seen("Все действия", 1) == null)
        hold(m.first * 0.96f, m.second * 0.5f); shot("bar_canvas"); assertNotNull("the menu for the canvas", seen("Вставить сюда"))
        goBack(); press("Компоненты"); press("Мои"); press("Иконки", last = true)
        scene.onActivity { a -> (a.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("t", "no icon here")) }
        press(if (seen("Добавить свою иконку", 4) != null) "Добавить свою иконку" else "Добавить")
        press("Из буфера обмена")
        val said = seen("В буфере нет кода SVG"); shot("bar_said")
        assertNotNull("says what is wrong", said)
        assertTrue("stands above the sheet: $said", said!!.bottom <= seen("Библиотека")!!.top)
    }

    /** Typing from the properties: the text stays above the keyboard; and the dock pulled over the whole screen by its handle. */
    @Test
    fun typingAndDock() = inRussian {
        openEditor("t", dark = true)
        press("Свойства"); shot("type_dock")
        press("Изменить текст"); Thread.sleep(2500)
        shot("type_text")
        val strip = seen("Меньше"); assertNotNull("the strip for text", strip)
        val text = seen("Внизу экрана"); assertNotNull("the text itself", text)
        assertTrue("above the strip and the keyboard: $text, $strip", text!!.bottom <= strip!!.top && text.top > 0)
        press("Больше")
        press("Готово"); assertNotNull("back in the properties", seen("Скрыть свойства"))
        val hide = seen("Скрыть свойства")!!; val m = auto.takeScreenshot()
        val y = hide.top - 24f * m.width / 411f
        swipe(m.width / 2f, y, m.height * 0.1f, 400); Thread.sleep(2000)
        shot("type_full")
        assertTrue("over the whole screen", seen("Скрыть свойства")!!.top < m.height * 0.2f)
    }

    /** The gesture "back" from the left edge: [name] is the picture of its middle; [done] lets go there, otherwise the finger returns. */
    private fun edge(name: String, done: Boolean) {
        val m = auto.takeScreenshot(); val y = m.height * 0.45f; val t0 = android.os.SystemClock.uptimeMillis()
        fun send(a: Int, x: Float) {
            val who = arrayOf(android.view.MotionEvent.PointerProperties().apply { id = 0; toolType = android.view.MotionEvent.TOOL_TYPE_FINGER })
            val at = arrayOf(android.view.MotionEvent.PointerCoords().apply { this.x = x; this.y = y; pressure = 1f; size = 1f })
            val e = android.view.MotionEvent.obtain(t0, android.os.SystemClock.uptimeMillis(), a, 1, who, at, 0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0)
            auto.injectInputEvent(e, a != android.view.MotionEvent.ACTION_MOVE); e.recycle()
        }
        val far = m.width * 0.5f
        send(android.view.MotionEvent.ACTION_DOWN, 1f)
        for (i in 1..30) { Thread.sleep(12); send(android.view.MotionEvent.ACTION_MOVE, 1f + far * i / 30f) }
        repeat(20) { Thread.sleep(40); send(android.view.MotionEvent.ACTION_MOVE, 1f + far + it % 2) }
        shot(name)
        if (!done) for (i in 29 downTo 0) { Thread.sleep(12); send(android.view.MotionEvent.ACTION_MOVE, 1f + far * i / 30f) }
        send(android.view.MotionEvent.ACTION_UP, if (done) 1f + far else 1f)
        Thread.sleep(2000)
    }

    /** Sheets, the properties and menus under the gesture "back" (Android 14; the older ones have a button). */
    @Test
    fun backUnderTheFinger() = inRussian {
        openEditor("c")
        val new = android.os.Build.VERSION.SDK_INT >= 34
        fun back(name: String) { if (new) edge(name, done = true) else { shot(name); goBack() } }
        press("Свойства")
        if (new) { edge("back_dock", done = false); assertNotNull("taken back, the properties stay", seen("Скрыть свойства", 4)) }
        back("back_dock2"); assertTrue("closed", seen("Скрыть свойства", 1) == null && ed!!.selection == setOf("c"))
        press("Все действия".takeIf { seen(it, 1) != null } ?: "Свойства")
        back("back_sheet"); assertTrue("the sheet is closed, the layer still picked", !ed!!.allActionsOpen && ed!!.selection == setOf("c"))
        press("Готово"); press("Добавить"); assertNotNull("the sheet of what can be added", seen("Из галереи или файлов")); back("back_add")
        assertTrue("closed", seen("Из галереи или файлов", 1) == null)
        press("Ещё"); assertNotNull(seen("Настройки холста")); back("back_menu"); assertTrue("closed", seen("Настройки холста", 1) == null)
        press("Ещё"); press("Настройки холста"); shot("menu_settings"); press("Магнит"); assertNotNull("the menu stays", seen("Названия фреймов", 3)); goBack()
        press("Ещё"); press("Файл"); shot("menu_file"); press("Переименовать"); assertNotNull(seen("Название файла"))
        // (the first "back" is the keyboard's, where one has come up)
        goBack(); if (seen("Сохранить", 4) != null) back("back_dialog"); assertTrue("closed", seen("Сохранить", 1) == null)
        assertNotNull("still in the editor", seen("Добавить"))
    }

    /** What there is to add, in both designs, light and dark. */
    @Test
    fun addInBothDesigns() = inRussian {
        for (expressive in listOf(true, false)) for (dark in listOf(false, true)) {
            openEditor("c", dark, expressive); press("Готово"); press("Добавить")
            val name = "add_" + (if (expressive) "e" else "m") + (if (dark) "d" else "l")
            shot(name + "1"); val m = auto.takeScreenshot()
            swipe(m.width / 2f, m.height * 0.85f, m.height * 0.25f, 300); Thread.sleep(1500); swipe(m.width / 2f, m.height * 0.85f, m.height * 0.45f, 300); Thread.sleep(1500); shot(name + "2")
            assertNotNull("further down", seen("Многоугольник") ?: seen("Рамки устройств", 2)); goBack()
        }
    }

    private fun moving(line: app.maket.model.Timeline): app.maket.model.Document {
        fun f(c: Long) = listOf(app.maket.model.Fill(c))
        fun k(t: Float, vararg v: Float) = app.maket.model.Key(t, app.maket.model.Val(v.toList()), app.maket.model.Ease(app.maket.model.ProtoEasing.LINEAR))
        fun clip(look: String, n: app.maket.model.Node, at: Float = 0f) = app.maket.motion.Looks.of(look)!!.clip(app.maket.model.ClipPhase.IN, at, n)
        val t = app.maket.model.Node("t", app.maket.model.NodeType.TEXT, "Заголовок", parentId = "s", x = 30f, y = 420f, w = 300f, h = 40f, text = "Привет, motion! 👋", fontSize = 30f, fills = f(0xFF1D1B20))
        return app.maket.model.Document("motion${++opened}", "Моушен", listOf(app.maket.model.Page("p", "P", nodes = listOf(
            app.maket.model.Node("s", app.maket.model.NodeType.FRAME, "Экран", w = 360f, h = 640f, fills = f(0xFFFFFFFF), timeline = line),
            app.maket.model.Node("r", app.maket.model.NodeType.RECT, "Квадрат", parentId = "s", x = 20f, y = 60f, w = 80f, h = 80f, fills = f(0xFFFF0000), motion = app.maket.model.NodeMotion(listOf(app.maket.model.Track("move", listOf(k(0f, 0f, 0f), k(1000f, 240f, 0f)))))),
            app.maket.model.Node("g", app.maket.model.NodeType.RECT, "Стекло", parentId = "s", x = 90f, y = 200f, w = 180f, h = 90f, cornerRadius = 45f, fills = f(0xFF6750A4), effects = listOf(app.maket.model.Effect(app.maket.model.EffectType.DROP_SHADOW, color = 0x66000000, y = 8f, blur = 16f)), motion = app.maket.model.NodeMotion(listOf(app.maket.model.Track("rotate", listOf(k(0f, 0f), k(1000f, 180f)))))),
            t.copy(motion = app.maket.model.NodeMotion(clips = listOf(clip("letters", t)))),
        ))))
    }

    /** A film made by the phone's own encoder, with sound, and read back; how long it takes. */
    @Test
    fun motionBecomesAFilm() {
        val beep = "motionbeep.wav"
        File(VideoStore.path(beep)).apply { parentFile?.mkdirs() }.outputStream().use { o ->
            val n = 48000; val b = java.nio.ByteBuffer.allocate(44 + n * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            b.put("RIFF".toByteArray()).putInt(36 + n * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(48000).putInt(96000).putShort(2).putShort(16).put("data".toByteArray()).putInt(n * 2)
            for (i in 0 until n) b.putShort(if (i in 14400 until 19200) (kotlin.math.sin(i * 0.115) * 20000).toInt().toShort() else 0)
            o.write(b.array())
        }
        val line = app.maket.model.Timeline(1000f, sounds = listOf(app.maket.model.SoundClip("s", beep, "Beep", 1000f, at = 200f)))
        val doc = moving(line); val page = doc.pages[0].nodes
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        for ((short, fps) in listOf(360 to 30, 1080 to 30)) {
            val wish = app.maket.editor.FilmWish(app.maket.editor.FilmKind.MP4, short, fps); val (w, h) = wish.size(360f, 640f)
            val path = File(dir, "film$short.mp4").absolutePath; val t0 = System.nanoTime()
            val ok = runBlocking { app.maket.editor.makeFilm(wish, doc, page, "s", path, androidx.compose.ui.graphics.Color.White, app.maket.editor.filmSound(wish, page, "s")) {} }
            out.append("film $w x $h: ${(System.nanoTime() - t0) / 1_000_000} ms, ${File(path).length() / 1000} KB\n")
            assertTrue("made $short", ok)
            val info = runBlocking { videoInfo(path) }!!; assertEquals(w to h, info.width to info.height); assertTrue("has sound", info.sound); assertTrue("${info.length}", abs(info.length - 1.03f) < 0.15f)
            val s = app.maket.platform.openStills(path, 360, 640)!!
            for ((t, x) in listOf(0f to 60f, 0.5f to 180f, 0.95f to 288f)) {
                val b = s.at(t + 0.005f)!!.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false); var n = 0; var sum = 0L; val y = b.height * 100 / 640
                for (i in 0 until b.width) { val c = b.getPixel(i, y); if ((c shr 16 and 255) > 180 && (c shr 8 and 255) < 90 && (c and 255) < 90) { n++; sum += i } }
                assertTrue("red is there at $t", n > 20); assertEquals("at $t", x, sum.toFloat() / n * 360f / b.width, 6f)
                File(dir, "film_${short}_${(t * 100).toInt()}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            s.close()
            var a = -1; var z = -1; var at = 0
            assertTrue(app.maket.platform.readSound(path, 0f) { p, size -> for (i in 0 until size / 2) if (abs(p[i * 2].toInt()) > 3000) { if (a < 0) a = at + i; z = at + i }; at += size / 2; true })
            assertEquals("the beep begins", 500f, a / 48f, 60f); assertEquals("and ends", 600f, z / 48f, 60f)
        }
        val g = File(dir, "film.gif").absolutePath; val t0 = System.nanoTime()
        assertTrue(runBlocking { app.maket.editor.makeFilm(app.maket.editor.FilmWish(app.maket.editor.FilmKind.GIF, 360, 25), doc, page, "s", g, androidx.compose.ui.graphics.Color.White) {} })
        out.append("gif: ${(System.nanoTime() - t0) / 1_000_000} ms, ${File(g).length() / 1000} KB\n")
        assertNotNull("kept in the gallery", app.maket.platform.keepFile(File(dir, "film360.mp4").absolutePath, "noderaft test.mp4", "video/mp4"))
        // What plays is heard, and says how far it is
        var asked = 0; val l = app.maket.platform.openSound { asked++; it.fill(0) }!!; Thread.sleep(1500); val heard = l.heard; l.close()
        out.append("sound: $heard ms of 1500\n"); assertTrue("$heard, $asked", asked > 5 && heard > 300f)
        android.util.Log.i("Noderaft", out.toString()); File(dir, "notes.txt").appendText(out.toString()); out.clear()
    }

    /** The Motion mode: its panel, a layer picked, ready-made animations, properties, what is moved becomes a key; then in Play mode. */
    @Test
    fun motionPanel() = inRussian {
        val doc = moving(app.maket.model.Timeline(1000f))
        for (e in listOf(true, false)) {
            repeat(2) {
                scene.onActivity { a -> a.setContent { MaketTheme(mode = if (e) ThemeMode.LIGHT else ThemeMode.DARK, expressive = e) { app.maket.ui.components.SheetHost { EditorScreen(doc, AppSettings(showHints = false), {}, {}, {}, initialSelection = setOf("r"), onState = { ed = it }) } } } }
                Thread.sleep(6000)
            }
            val st = ed!!; val x = if (e) "e" else "m"
            scene.onActivity { st.motion.enter() }; Thread.sleep(2500); shot("motion_${x}_time")
            press("Анимации"); shot("motion_${x}_looks")
            press("Свойства"); shot("motion_${x}_props")
            press("Таймлайн")
            scene.onActivity { st.motion.seek(600f) }; Thread.sleep(800); shot("motion_${x}_mid")
            val was = st.motion.time; press("Воспроизвести"); assertTrue("it played: $was, ${st.motion.time}, ${st.motion.playing}", st.motion.playing || st.motion.time != was)
            scene.onActivity { st.motion.stop(); st.motion.film.open = true }; Thread.sleep(2500); shot("motion_${x}_save")
            scene.onActivity { st.motion.film.open = false; st.motion.leave() }; Thread.sleep(1500)
        }
        scene.onActivity { a -> a.setContent { MaketTheme(mode = ThemeMode.LIGHT, expressive = true) { PlayScreen(remember { EditorState(doc) }) {} } } }
        Thread.sleep(5000); shot("motion_play")
    }

    /** Motion by hand, as it is met for the first time: a layer, what it does, its beginning and its end, and the layer held on the timeline. */
    @Test
    fun motionByHand() = inRussian {
        fun f(c: Long) = listOf(app.maket.model.Fill(c))
        val doc = app.maket.model.Document("hand${++opened}", "Моушен", listOf(app.maket.model.Page("p", "P", nodes = listOf(
            app.maket.model.Node("s", app.maket.model.NodeType.FRAME, "Экран", w = 360f, h = 480f, fills = f(0xFFF7F2FA), timeline = app.maket.model.Timeline(2000f)),
            app.maket.model.Node("b", app.maket.model.NodeType.RECT, "Кнопка", parentId = "s", x = 80f, y = 380f, w = 200f, h = 56f, cornerRadius = 28f, fills = f(0xFF6750A4)),
            app.maket.model.Node("z", app.maket.model.NodeType.STAR, "Звёздочка", parentId = "s", x = 100f, y = 120f, w = 160f, h = 160f, innerRatio = 0.5f, fills = f(0xFFFFB300)),
        ))))
        repeat(2) {
            scene.onActivity { a -> a.setContent { MaketTheme(mode = ThemeMode.LIGHT, expressive = true) { app.maket.ui.components.SheetHost { var set by remember { mutableStateOf(AppSettings(showHints = true, lesson = 9)) }; EditorScreen(doc, set, { set = it }, {}, {}, onState = { ed = it }) } } } }
            Thread.sleep(6000)
        }
        val st = ed!!; val desk = st.motion
        scene.onActivity { desk.enter() }; Thread.sleep(2500); shot("hand_1")
        press("Звёздочка"); assertEquals(setOf("z"), st.selection); shot("hand_2")
        press("Добавить действие"); shot("hand_3")
        press("Лучи"); assertEquals("star", desk.act); shot("hand_4")
        press("Выпустить лучи"); shot("hand_5")
        val ks = { st.restMap["z"]!!.motion!!.tracks.first { it.prop == "star" }.keys }
        assertEquals(listOf(1f, 0.5f), ks().map { it.at.v[0] }); assertEquals(listOf(0f, 1000f), ks().map { it.t })
        press("Конец"); assertEquals(1000f, desk.time); shot("hand_6")
        press("Воспроизвести"); Thread.sleep(1500); assertTrue("the first steps are over", seen("Настройте", tries = 1) == null)
        goBack(); assertEquals(app.maket.editor.MotionPane.TIME, desk.pane); assertTrue(desk.on); shot("hand_7")
        // Held by its name, then by its row
        val r = seen("Звёздочка")!!; hold(r.exactCenterX(), r.exactCenterY()); shot("hand_8"); assertNotNull("the layer's menu", seen("Развернуть наоборот"))
        press("Развернуть наоборот"); assertEquals(listOf(0.5f, 1f), ks().map { it.at.v[0] })
        hold(r.exactCenterX() + 560f, r.exactCenterY()); shot("hand_9"); assertNotNull("the same by its row", seen("Копировать анимацию"))
        press("Копировать анимацию"); assertTrue(desk.canPaste)
        press("Свойства"); shot("hand_10"); press("Добавить действие"); press("Поворот"); press("Полный оборот"); shot("hand_11")
        assertEquals(360f, st.restMap["z"]!!.motion!!.tracks.first { it.prop == "rotate" }.keys.last().at.v[0])
        goBack(); goBack(); Thread.sleep(500)
    }
}
