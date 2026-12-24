// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.scene.ComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import app.maket.data.AppSettings
import app.maket.editor.EditorCanvas
import app.maket.editor.EditorScreen
import app.maket.editor.EditorState
import app.maket.editor.PlayScreen
import app.maket.model.Document
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.jetbrains.skia.PictureRecorder
import org.jetbrains.skia.Rect
import kotlin.test.Test
import kotlin.time.TimeSource

/**
 * What a frame costs the app itself (layout, drawing orders; not the graphics card's part), on a phone-sized screen.
 * Prints numbers; run on a computer and on iPhone's simulator, in a release build there.
 */
@OptIn(InternalComposeUiApi::class)
class PlayBenchTest {
    private val w = 1179
    private val h = 2556

    /** Everything the screen starts runs between frames on this very thread, as on a phone's main thread: never beside a frame. */
    private class Between : kotlinx.coroutines.CoroutineDispatcher() {
        private val queue = kotlinx.coroutines.channels.Channel<kotlinx.coroutines.Runnable>(kotlinx.coroutines.channels.Channel.UNLIMITED)
        override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: kotlinx.coroutines.Runnable) { queue.trySend(block) }
        fun run() { var left = 10_000; while (left-- > 0) (queue.tryReceive().getOrNull() ?: return).run() }
    }

    private inner class Run(val scene: ComposeScene, val between: Between) {
        var t = 0L
        val rec = PictureRecorder()
        fun frame(): Double {
            val m = TimeSource.Monotonic.markNow()
            between.run()
            val c = rec.beginRecording(Rect.makeWH(w.toFloat(), h.toFloat()))
            scene.render(c.asComposeCanvas(), t * 1_000_000L)
            rec.finishRecordingAsPicture().close()
            t += 16
            return m.elapsedNow().inWholeMicroseconds / 1000.0
        }
        fun touch(type: PointerEventType, p: Offset) = scene.sendPointerEvent(type, p, timeMillis = t, type = PointerType.Touch)
        /** Frames of [n] steps, the first few left out (they warm things up). */
        fun measure(name: String, n: Int = 90, each: (Int) -> Unit) {
            repeat(15) { each(it); frame() }
            val all = DoubleArray(n) { each(it + 15); frame() }
            all.sort()
            fun r(x: Double) = (x * 100).toInt() / 100.0
            println("bench $name: half ${r(all[n / 2])} ms, slow ${r(all[n * 95 / 100])} ms, slowest ${r(all[n - 1])} ms")
        }
    }

    private fun on(content: @Composable () -> Unit, act: Run.() -> Unit) {
        val between = Between()
        val scene = CanvasLayersComposeScene(density = Density(3f), size = IntSize(w, h), coroutineContext = between)
        scene.setContent { MaketTheme(mode = ThemeMode.LIGHT, expressive = true) { Surface(Modifier.fillMaxSize()) { content() } } }
        try { Run(scene, between).apply { repeat(40) { frame() } }.act() } finally { scene.close() }
    }

    private fun glassy(n: Int) = Document("d", "Glass", listOf(Page("p", "P", nodes = listOf(
        Node("f", NodeType.FRAME, "Screen", w = 390f, h = 800f, fills = listOf(Fill(0xFFFFD8E4))),
        Node("c", NodeType.ELLIPSE, "Ball", parentId = "f", x = 60f, y = 80f, w = 300f, h = 400f, fills = listOf(Fill(0xFF6750A4))),
    ) + List(n) { i -> Node("g$i", NodeType.RECT, "Glass $i", parentId = "f", x = 20f + (i % 4) * 90f, y = 20f + (i / 4) * 90f, w = 100f, h = 90f, cornerRadius = 30f, effects = listOf(Effect(EffectType.GLASS, blur = 8f))) })))

    @Test
    fun canvas() {
        lateinit var st: EditorState
        for ((name, doc) in listOf("example" to app.maket.model.Example.document(1L), "glass" to glassy(24))) on({ st = remember { EditorState(doc) }; EditorCanvas(st, Modifier.fillMaxSize(), onCanvasFocus = {}, contextMenu = {}) }) {
            measure("$name still") { }
            measure("$name move") { st.panBy(Offset(if (it / 20 % 2 == 0) 7f else -7f, 3f)) }
            measure("$name zoom") { st.zoomBy(if (it / 20 % 2 == 0) 1.02f else 1 / 1.02f) }
            val n = st.nodes.last { it.parentId != null }
            st.selection = setOf(n.id)
            st.beginMove(Offset(n.x, n.y))
            measure("$name drag") { st.updateMove(Offset(n.x + it % 40, n.y + it % 30), false) }
            st.endMove(Offset(n.x, n.y))
        }
    }

    @Test
    fun editor() {
        lateinit var st: EditorState
        val doc = app.maket.model.Example.document(1L)
        val pick = doc.pages[0].nodes.last { it.parentId != null && it.type != NodeType.TEXT }.id
        on({ EditorScreen(doc, AppSettings(showHints = false), {}, {}, {}, initialSelection = setOf(pick), onState = { st = it }) }) {
            measure("editor still") { }
            measure("editor move") { st.panBy(Offset(if (it / 20 % 2 == 0) 7f else -7f, 3f)) }
            val n = st.nodes.first { it.id == pick }
            st.beginMove(Offset(n.x, n.y))
            measure("editor drag") { st.updateMove(Offset(n.x + it % 40, n.y + it % 30), false) }
            st.endMove(Offset(n.x, n.y))
            // The panel under the finger
            var y = 2300f
            touch(PointerEventType.Press, Offset(500f, y)); frame()
            measure("editor panel scroll", 60) { y += if (it / 15 % 2 == 0) -14f else 14f; touch(PointerEventType.Move, Offset(500f, y)) }
            touch(PointerEventType.Release, Offset(500f, y))
        }
    }

    @Test
    fun play() {
        val doc = app.maket.model.Example.document(1L)
        on({ PlayScreen(remember { EditorState(doc) }) {} }) { measure("play still") { }; }
    }
}
