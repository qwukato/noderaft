// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.maket.data.AppSettings
import app.maket.editor.EditorScreen
import app.maket.editor.EditorCanvas
import app.maket.editor.EditorState
import app.maket.model.Document
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.platform.backdropsPainted
import app.maket.ui.AppLanguage
import app.maket.ui.I18n
import app.maket.ui.components.LazyColumn
import app.maket.ui.components.horizontalScroll
import app.maket.ui.components.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The mouse: right clicks open their menus, the wheel glides; and still glass costs nothing. */
class PlayMouseTest {
    private val out = File("build/screenshots").apply { mkdirs() }

    private class Hand(val scene: ImageComposeScene, val out: File) {
        var t = 0L
        fun frames(n: Int) = repeat(n) { scene.render(t * 1_000_000L).close(); t += 16 }
        fun right(p: Offset) {
            scene.sendPointerEvent(PointerEventType.Move, p, timeMillis = t, type = PointerType.Mouse); frames(2)
            scene.sendPointerEvent(PointerEventType.Press, p, timeMillis = t, type = PointerType.Mouse, buttons = PointerButtons(isSecondaryPressed = true), button = PointerButton.Secondary); frames(2)
            scene.sendPointerEvent(PointerEventType.Release, p, timeMillis = t, type = PointerType.Mouse, buttons = PointerButtons(), button = PointerButton.Secondary); frames(40)
        }
        /** Presses at [p] with one button and pulls to [to]. */
        fun drag(p: Offset, to: Offset, button: PointerButton = PointerButton.Primary, steps: Int = 12) {
            val held = PointerButtons(isPrimaryPressed = button == PointerButton.Primary, isSecondaryPressed = button == PointerButton.Secondary, isTertiaryPressed = button == PointerButton.Tertiary)
            scene.sendPointerEvent(PointerEventType.Move, p, timeMillis = t, type = PointerType.Mouse); frames(2)
            scene.sendPointerEvent(PointerEventType.Press, p, timeMillis = t, type = PointerType.Mouse, buttons = held, button = button); frames(1)
            for (i in 1..steps) { scene.sendPointerEvent(PointerEventType.Move, p + (to - p) * (i / steps.toFloat()), timeMillis = t, type = PointerType.Mouse, buttons = held); frames(1) }
            scene.sendPointerEvent(PointerEventType.Release, to, timeMillis = t, type = PointerType.Mouse, buttons = PointerButtons(), button = button); frames(3)
        }
        fun wheel(p: Offset, d: Offset) = scene.sendPointerEvent(PointerEventType.Scroll, p, scrollDelta = d, timeMillis = t, type = PointerType.Mouse)
        fun shot(name: String) { File(out, "$name.png").writeBytes(scene.render(t * 1_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes) }
    }

    private fun with(w: Int, h: Int, expressive: Boolean = false, content: @Composable () -> Unit, act: Hand.() -> Unit) {
        I18n.language = AppLanguage.RU
        val scene = ImageComposeScene(w, h, Density(1f)) { MaketTheme(mode = ThemeMode.LIGHT, expressive = expressive) { Surface(Modifier.fillMaxSize()) { content() } } }
        try { Hand(scene, out).apply { frames(8); Thread.sleep(200); frames(20) }.act() } finally { scene.close(); I18n.language = AppLanguage.EN }
    }

    private fun doc(): Document = Document(
        "d", "Mouse",
        listOf(
            Page("p1", "One", nodes = listOf(
                Node("f", NodeType.FRAME, "Screen", x = 0f, y = 0f, w = 400f, h = 400f, fills = listOf(Fill(0xFFEADDFF))),
                Node("r", NodeType.RECT, "Card", parentId = "f", x = 100f, y = 100f, w = 200f, h = 200f, fills = listOf(Fill(0xFF6750A4))),
            )),
            Page("p2", "Two"),
        ),
    )

    @Test
    fun rightClickOnTheCanvas() {
        lateinit var st: EditorState
        with(800, 800, content = {
            st = remember { EditorState(doc()) }
            EditorCanvas(st, Modifier.fillMaxSize(), onCanvasFocus = {}, contextMenu = {})
        }) {
            right(st.toScreen(Offset(200f, 200f)))
            assertNotNull(st.contextMenuAt, "a right click opens the menu")
            assertEquals(setOf("r"), st.selection)
            st.panBy(Offset(120f, 0f)); frames(4)
            right(st.toScreen(Offset(0f, 200f)) - Offset(60f, 0f))
            assertNotNull(st.contextMenuAt)
            assertTrue(st.selection.isEmpty(), "empty canvas clears the selection")
            st.selection = setOf("r")
            st.moveToPage("p2")
            assertEquals(listOf("f"), st.document.pages[0].nodes.map { it.id })
            assertEquals(listOf("r"), st.document.pages[1].nodes.map { it.id })
        }
    }

    @Test
    fun menusLook() = with(1440, 900, content = { EditorScreen(doc(), AppSettings(showHints = false), {}, {}, {}) }) {
        right(Offset(720f, 450f)); shot("mouse_canvas_menu")
        frames(10)
    }

    @Test
    fun layersMenuLooks() = with(1440, 900, content = { EditorScreen(doc(), AppSettings(showHints = false), {}, {}, {}) }) {
        shot("mouse_before")
        right(Offset(140f, 800f)); shot("mouse_layers_empty_menu")
    }

    @Test
    fun wheelGlides() {
        lateinit var list: androidx.compose.foundation.lazy.LazyListState
        with(400, 400, content = {
            list = rememberLazyListState()
            LazyColumn(state = list) { items(100) { Column(Modifier.fillMaxWidth().height(50.dp).background(if (it % 2 == 0) Color.White else MaterialTheme.colorScheme.primaryContainer)) {} } }
        }) {
            fun at() = list.firstVisibleItemIndex * 50 + list.firstVisibleItemScrollOffset
            val path = mutableListOf(at())
            wheel(Offset(200f, 200f), Offset(0f, 1f))
            repeat(6) { frames(1); path += at() }
            wheel(Offset(200f, 200f), Offset(0f, 1f))
            repeat(40) { frames(1); path += at() }
            val steps = path.zipWithNext { a, b -> b - a }
            println("wheel $steps")
            assertTrue(steps.all { it >= 0 }, "never back")
            assertTrue(steps.max() < 60, "no jump: $steps")
            assertTrue(at() in 172..180, "two notches: ${at()}")
        }
    }

    @Test
    fun stillGlassIsNotPaintedAgain() {
        lateinit var st: EditorState
        val glass = List(60) { i ->
            Node("g$i", NodeType.RECT, "Glass $i", parentId = "f", x = 20f + (i % 10) * 95f, y = 20f + (i / 10) * 95f, w = 120f, h = 110f, cornerRadius = 30f, effects = listOf(Effect(EffectType.GLASS, blur = 8f)))
        }
        val d = Document("d", "Glass", listOf(Page("p", "P", nodes = listOf(
            Node("f", NodeType.FRAME, "Screen", w = 1000f, h = 620f, fills = listOf(Fill(0xFFFFD8E4))),
            Node("c", NodeType.ELLIPSE, "Ball", parentId = "f", x = 200f, y = 80f, w = 500f, h = 400f, fills = listOf(Fill(0xFF6750A4))),
        ) + glass)))
        with(1000, 700, content = {
            st = remember { EditorState(d) }
            EditorCanvas(st, Modifier.fillMaxSize(), onCanvasFocus = {}, contextMenu = {})
        }) {
            frames(20)
            val was = backdropsPainted
            assertTrue(was >= 60, "each glass once at least: $was")
            shot("glass_many")
            repeat(10) { st.panBy(Offset(1f, 0f)); frames(1) }
            assertEquals(was, backdropsPainted, "moving the view repaints no backdrop")
            val t0 = System.nanoTime()
            repeat(20) { st.panBy(Offset(if (it % 2 == 0) 1f else -1f, 0f)); frames(1) }
            println("60 glass layers: ${(System.nanoTime() - t0) / 20_000_000f} ms a frame (software)")
        }
    }

    /** The menu of a layer and its side list, in both looks. */
    @Test
    fun layerMenuLooks() {
        for (e in listOf(false, true)) with(1440, 900, e, { EditorScreen(doc(), AppSettings(showHints = false), {}, {}, {}) }) {
            right(Offset(700f, 420f)); shot("mouse_layer_menu_$e")
            // (somewhere among the lists that open to the side)
            for (y in 420..800 step 6) { scene.sendPointerEvent(PointerEventType.Move, Offset(800f, y.toFloat()), timeMillis = t, type = PointerType.Mouse); frames(1) }
            for (y in 800 downTo 620 step 6) { scene.sendPointerEvent(PointerEventType.Move, Offset(800f, y.toFloat()), timeMillis = t, type = PointerType.Mouse); frames(1) }
            frames(30); Thread.sleep(300); frames(30); shot("mouse_layer_side_$e")
        }
    }

    /** Rows: pulled with the left button or the wheel pressed, turned by the wheel, left alone while the panel is scrolling. */
    @Test
    fun rowsFollowTheMouse() {
        lateinit var row: androidx.compose.foundation.ScrollState
        lateinit var column: androidx.compose.foundation.ScrollState
        with(400, 400, content = {
            column = androidx.compose.foundation.rememberScrollState(); row = androidx.compose.foundation.rememberScrollState()
            Column(Modifier.fillMaxSize().verticalScroll(column)) {
                Column(Modifier.fillMaxWidth().height(100.dp)) {}
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().height(60.dp).horizontalScroll(row)) { repeat(20) { androidx.compose.foundation.layout.Box(Modifier.size(100.dp, 60.dp).background(if (it % 2 == 0) Color.Red else Color.Blue)) } }
                Column(Modifier.fillMaxWidth().height(2000.dp)) {}
            }
        }) {
            drag(Offset(300f, 130f), Offset(200f, 130f)); frames(60)
            assertTrue(row.value >= 90, "the left button pulls: ${row.value}")
            val a = row.value
            drag(Offset(300f, 130f), Offset(200f, 130f), PointerButton.Tertiary); frames(60)
            assertTrue(row.value >= a + 90, "the wheel pressed pulls: ${row.value}")
            val b = row.value
            wheel(Offset(200f, 130f), Offset(0f, 1f)); frames(50)
            assertTrue(row.value > b, "the wheel turns the row under it"); assertEquals(0, column.value)
            wheel(Offset(200f, 300f), Offset(0f, 1f)); frames(3)
            val c = row.value
            assertTrue(column.value > 0, "the panel elsewhere")
            wheel(Offset(200f, 60f), Offset(0f, 1f)); frames(50)
            assertEquals(c, row.value, "a panel being scrolled isn't caught by a row")
            drag(Offset(200f, 300f), Offset(200f, 250f), PointerButton.Tertiary); frames(20)
        }
    }

    /** A number: pulled sideways with the left button and with the wheel pressed. */
    @Test
    fun numbersArePulled() {
        val v = androidx.compose.runtime.mutableStateOf(100f)
        with(300, 200, content = { app.maket.ui.components.NumberField("W", v.value, { v.value = it }, Modifier.width(140.dp)) }) {
            drag(Offset(30f, 22f), Offset(70f, 22f))
            assertTrue(v.value in 110f..125f, "left: ${v.value}")
            val was = v.value
            drag(Offset(90f, 22f), Offset(50f, 22f), PointerButton.Tertiary)
            assertTrue(v.value in was - 25f..was - 10f, "wheel pressed: ${v.value}")
        }
    }

    /** The canvas: a drag of the right button moves it, one from a screen's background draws a selection box, Z zooms. */
    @Test
    fun canvasGestures() {
        lateinit var st: EditorState
        with(800, 800, content = {
            st = remember { EditorState(doc()) }
            EditorCanvas(st, Modifier.fillMaxSize(), onCanvasFocus = {}, contextMenu = {})
        }) {
            val o = st.offset
            drag(Offset(400f, 400f), Offset(460f, 430f), PointerButton.Secondary)
            assertTrue((st.offset - o - Offset(60f, 30f)).getDistance() < 2f, "moved ${st.offset - o}"); assertEquals(null, st.contextMenuAt)
            st.selection = emptySet()
            val f = st.nodes.first { it.id == "f" }
            drag(st.toScreen(Offset(20f, 20f)), st.toScreen(Offset(250f, 250f)))
            assertEquals(f, st.nodes.first { it.id == "f" }, "the screen stays"); assertEquals(setOf("r"), st.selection)
            val s = st.scale
            st.zoomKeyDown = true
            drag(st.toScreen(Offset(100f, 100f)), st.toScreen(Offset(200f, 200f))); frames(80)
            assertTrue(st.scale > s * 1.5f, "zoomed to the frame: ${st.scale} from $s"); assertEquals(null, st.marquee)
            st.zoomKeyDown = false
        }
    }

    /** The view moves what has been painted instead of painting it again: the picture must be the same as one painted afresh. */
    @Test
    fun movedViewIsTheSamePicture() {
        for (glass in listOf(false, true)) {
            val d = Document("d", "Many", listOf(Page("p", "P", nodes = buildList {
                for (k in 0..3) {
                    add(Node("f$k", NodeType.FRAME, "Screen $k", x = k * 420f, w = 390f, h = 600f, clip = true, fills = listOf(Fill(0xFFF3EDF7))))
                    for (i in 0..5) {
                        add(Node("r$k$i", NodeType.RECT, "Card", parentId = "f$k", x = k * 420f + 20f, y = 20f + i * 95f, w = 350f, h = 80f, cornerRadius = 24f, fills = listOf(Fill(0xFF6750A4 + i * 0x101800))))
                        add(Node("t$k$i", NodeType.TEXT, "T", parentId = "f$k", x = k * 420f + 44f, y = 44f + i * 95f, w = 200f, h = 30f, text = "Строка $i", fontSize = 22f, fills = listOf(Fill(0xFFFFFFFF))))
                    }
                }
                if (glass) add(Node("g", NodeType.RECT, "Glass", x = 300f, y = 150f, w = 260f, h = 200f, cornerRadius = 60f, fills = listOf(Fill(0x14FFFFFF)), effects = listOf(Effect(EffectType.GLASS, blur = 3f))))
            })))
            fun pixels(act: Hand.(EditorState) -> Unit): IntArray {
                lateinit var st: EditorState
                var out = IntArray(0)
                with(900, 700, content = { st = remember { EditorState(d) }; EditorCanvas(st, Modifier.fillMaxSize(), onCanvasFocus = {}, contextMenu = {}) }) {
                    act(st)
                    val img = scene.render(t * 1_000_000L)
                    val b = org.jetbrains.skia.Bitmap().apply { allocPixels(org.jetbrains.skia.ImageInfo.makeN32Premul(900, 700)) }
                    img.readPixels(b, 0, 0)
                    val bytes = b.readPixels()!!
                    out = IntArray(900 * 700) { i -> (bytes[i * 4].toInt() and 255) or ((bytes[i * 4 + 1].toInt() and 255) shl 8) or ((bytes[i * 4 + 2].toInt() and 255) shl 16) }
                }
                return out
            }
            var scale = 0f; var offset = Offset.Zero
            val moved = pixels { st ->
                repeat(12) { st.panBy(Offset(-17f, 9f)); frames(1) }
                repeat(6) { st.zoomBy(1.06f, Offset(450f, 350f)); frames(1) }
                Thread.sleep(300); frames(30)
                repeat(5) { st.panBy(Offset(-11f, -6f)); frames(1) }
                scale = st.scale; offset = st.offset
            }
            val fresh = pixels { st -> st.scale = scale; st.offset = offset; frames(4); Thread.sleep(300); frames(30) }
            fun far(a: Int, b: Int) = maxOf(kotlin.math.abs((a and 255) - (b and 255)), kotlin.math.abs((a shr 8 and 255) - (b shr 8 and 255)), kotlin.math.abs((a shr 16 and 255) - (b shr 16 and 255)))
            val off = moved.indices.count { far(moved[it], fresh[it]) > 24 }
            println("moved view, glass $glass: $off pixels of ${moved.size} differ")
            assertTrue(off < moved.size / 500, "$off pixels differ (glass $glass)")
        }
    }
}
