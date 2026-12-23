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
        fun wheel(p: Offset, d: Offset) = scene.sendPointerEvent(PointerEventType.Scroll, p, scrollDelta = d, timeMillis = t, type = PointerType.Mouse)
        fun shot(name: String) { File(out, "$name.png").writeBytes(scene.render(t * 1_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes) }
    }

    private fun with(w: Int, h: Int, content: @Composable () -> Unit, act: Hand.() -> Unit) {
        I18n.language = AppLanguage.RU
        val scene = ImageComposeScene(w, h, Density(1f)) { MaketTheme(mode = ThemeMode.LIGHT, expressive = false) { Surface(Modifier.fillMaxSize()) { content() } } }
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
        with(800, 800, {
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
    fun menusLook() = with(1440, 900, { EditorScreen(doc(), AppSettings(showHints = false), {}, {}, {}) }) {
        right(Offset(720f, 450f)); shot("mouse_canvas_menu")
        frames(10)
    }

    @Test
    fun layersMenuLooks() = with(1440, 900, { EditorScreen(doc(), AppSettings(showHints = false), {}, {}, {}) }) {
        shot("mouse_before")
        right(Offset(140f, 800f)); shot("mouse_layers_empty_menu")
    }

    @Test
    fun wheelGlides() {
        lateinit var list: androidx.compose.foundation.lazy.LazyListState
        with(400, 400, {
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
        with(1000, 700, {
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
}
