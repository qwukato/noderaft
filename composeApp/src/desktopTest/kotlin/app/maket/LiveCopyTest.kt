// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.maket.editor.EditorCanvas
import app.maket.editor.EditorState
import app.maket.editor.addLiveCopy
import app.maket.editor.addMockupObject
import app.maket.editor.MockFinish
import app.maket.editor.renderSvg
import app.maket.editor.unrollLive
import app.maket.model.Devices
import app.maket.model.Document
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A window onto another layer: it follows it, can be let go, and a device can be a layer like any other. */
class LiveCopyTest {
    private fun doc() = Document("live-t", "Live", listOf(Page("p1", "Page 1", listOf(
        Node("s", NodeType.FRAME, "Home", null, 0f, 0f, 390f, 844f, cornerRadius = 40f, fills = listOf(Fill(0xFFFFFFFFL))),
        Node("a", NodeType.RECT, "Card", "s", 20f, 80f, 350f, 200f, cornerRadius = 24f, fills = listOf(Fill(0xFF6750A4L))),
        Node("b", NodeType.ELLIPSE, "Dot", "s", 145f, 400f, 100f, 100f, fills = listOf(Fill(0xFFB3261EL))),
    ))), updatedAt = 1L)

    /** The colour at a place of the canvas, as the editor draws it. */
    private class Eye(doc: Document) {
        val state = EditorState(doc)
        // What the canvas does after a while it does between two frames, on this thread, as in the app: not beside the test
        private val later = java.util.concurrent.ConcurrentLinkedQueue<Runnable>()
        private val here = object : kotlinx.coroutines.CoroutineDispatcher() { override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { later += block } }
        val scene = ImageComposeScene(1400, 900, Density(1f), coroutineContext = here) {
            MaketTheme(mode = ThemeMode.LIGHT) { EditorCanvas(state, Modifier.fillMaxSize(), onCanvasFocus = {}, contextMenu = {}) }
        }
        var t = 0L
        fun frames(n: Int) = repeat(n) { while (true) (later.poll() ?: break).run(); scene.render(t * 1_000_000L).close(); t += 16 }
        fun at(x: Float, y: Float): Int {
            frames(20)
            val img = scene.render(t * 1_000_000L)
            val bmp = org.jetbrains.skia.Bitmap.makeFromImage(img)
            val p = state.toScreen(androidx.compose.ui.geometry.Offset(x, y))
            return bmp.getColor(p.x.toInt(), p.y.toInt()).also { bmp.close(); img.close() }
        }
        fun shot(name: String) = scene.render(t * 1_000_000L).let { i -> File("build/screenshots").mkdirs(); File("build/screenshots/$name.png").writeBytes(i.encodeToData(EncodedImageFormat.PNG)!!.bytes); i.close() }
    }

    /** On the thread windows live on, as in the app: Compose tells of changes from there, and two threads would get in each other's way. */
    private fun onScreen(body: () -> Unit) = try { javax.swing.SwingUtilities.invokeAndWait(body) } catch (e: java.lang.reflect.InvocationTargetException) { throw e.targetException }

    @Test
    fun aCopyFollows() = onScreen {
        val e = Eye(doc()); e.frames(30)
        val s = e.state
        s.selection = setOf("s"); s.addLiveCopy()
        val c = s.selectedNodes.single()
        assertEquals("s", c.liveOf); assertEquals(470f, c.x)
        s.zoomToFit(animate = false); e.frames(30)
        assertEquals(0xFFB3261E.toInt(), e.at(c.x + 195f, 450f))
        // The original changes, the copy with it
        s.selection = setOf("b"); s.updateSelected { it.copy(fills = listOf(Fill(0xFF146C2EL))) }
        assertEquals(0xFF146C2E.toInt(), e.at(c.x + 195f, 450f))
        s.selection = setOf(c.id); e.frames(10); e.shot("live-copy")
        // Half the size, still the whole of it
        s.updateSelected { it.copy(w = 195f, h = 422f) }
        assertEquals(0xFF146C2E.toInt(), e.at(c.x + 97f, 225f))
        // SVG has it written out
        val svg = renderSvg(s.selectedNodes, s.document, s.nodes)!!.decodeToString()
        assertTrue("146C2E" in svg.uppercase(), svg.take(600))
        // Let go: layers of its own
        s.unrollLive()
        val f = s.nodeMap.getValue(c.id)
        assertEquals(NodeType.FRAME, f.type); assertNull(f.liveOf)
        assertEquals(3, s.nodes.count { it.parentId == f.id || s.nodeMap[it.parentId]?.parentId == f.id })
        s.selection = setOf("b"); s.updateSelected { it.copy(fills = listOf(Fill(0xFF000000L))) }
        assertEquals(0xFF146C2E.toInt(), e.at(c.x + 97f, 225f))
    }

    @Test
    fun aDeviceIsAnObject() = onScreen {
        val e = Eye(doc()); e.frames(30)
        val s = e.state
        val d = Devices.first { it.w == 402f }
        runBlocking { s.addMockupObject(d, MockFinish.GRAPHITE, s.nodeMap.getValue("s")) }
        val g = s.selectedNodes.single()
        assertEquals(NodeType.GROUP, g.type); assertNull(g.parentId)
        s.zoomToFit(animate = false); e.frames(40)
        val screen = s.nodes.first { it.parentId == g.id && it.type == NodeType.PATH }
        assertEquals("s", screen.liveOf)
        assertEquals(0xFFB3261E.toInt(), e.at(screen.x + screen.w / 2f, screen.y + 450f * screen.w / 390f))
        e.shot("device-object")
        // Halved with its screen, all of it
        s.setGeometry(w = g.w / 2f, h = g.h / 2f)
        val half = s.nodes.first { it.id == screen.id }
        assertTrue(kotlin.math.abs(half.w - screen.w / 2f) < 1f, "${half.w} of ${screen.w}")
        // Without a screen to show it waits for one
        s.selection = emptySet()
        runBlocking { s.addMockupObject(d, MockFinish.SILVER) }
        assertEquals("", s.nodes.last { it.name == screen.name }.liveOf)
    }
}
