// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.maket.editor.EditorState
import app.maket.editor.MockFinish
import app.maket.editor.OneUiLibrary
import app.maket.editor.addMockup
import app.maket.editor.mockBounds
import app.maket.editor.mockScale
import app.maket.editor.renderMockup
import app.maket.editor.setComponentColors
import app.maket.editor.insertLibraryItem
import app.maket.model.DeviceKind
import app.maket.model.DeviceSpec
import app.maket.model.Devices
import app.maket.model.Document
import app.maket.model.FramePresets
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.platform.encodePng
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Device mockups: how each one looks, and how a mockup lives with its screen. */
class PlayDevicesTest {
    private val out = File("build/screenshots").apply { mkdirs() }

    private fun sheet(name: String, list: List<Pair<DeviceSpec, MockFinish>>, cols: Int, cw: Int, ch: Int) {
        val rows = (list.size + cols - 1) / cols
        val bmp = ImageBitmap(cols * cw, rows * ch)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bmp), Size(bmp.width.toFloat(), bmp.height.toFloat())) {
            drawRect(Color(0xFFE9E6EE))
            list.forEachIndexed { i, (d, f) ->
                val b = d.mockBounds()
                val k = min((cw - 24f) / b.width, (ch - 24f) / b.height)
                val pic = renderMockup(d, f, min(d.mockScale(), k))
                val x = (i % cols) * cw + (cw - pic.width) / 2f; val y = (i / cols) * ch + (ch - pic.height) / 2f
                drawRect(Brush.linearGradient(listOf(Color(0xFFB9A5F5), Color(0xFFF6B6C8))), Offset(x - b.left * k + 3f, y - b.top * k + 3f), Size(d.w * k - 6f, d.h * k - 6f))
                drawImage(pic, Offset(x, y))
            }
        }
        File(out, "$name.png").writeBytes(encodePng(bmp))
    }

    @Test
    fun everyDeviceLooks() {
        val f = MockFinish.entries
        sheet("mock_iphones", Devices.filter { it.kind == DeviceKind.IPHONE }.mapIndexed { i, d -> d to f[i % f.size] }, 5, 340, 660)
        sheet("mock_androids", Devices.filter { it.kind == DeviceKind.ANDROID }.mapIndexed { i, d -> d to f[i % f.size] }, 5, 340, 660)
        sheet("mock_big", Devices.filter { it.kind != DeviceKind.ANDROID && it.kind != DeviceKind.IPHONE }.mapIndexed { i, d -> d to f[i % 2] }, 4, 480, 600)
        // One at its real size: what lands on the canvas
        File(out, "mock_full.png").writeBytes(encodePng(renderMockup(Devices.first(), MockFinish.GRAPHITE)))
        assertEquals(Devices.size, Devices.map { it.id }.distinct().size)
        for (d in Devices) assertTrue(FramePresets.any { it.name == d.name && it.w == d.w && it.h == d.h }, d.name)
    }

    @Test
    fun aMockupLivesWithItsScreen() = runBlocking {
        val st = EditorState(Document("d", "D", listOf(Page("p", "P"))))
        val d = DeviceSpec.named("iPhone 17 Pro")!!
        st.addMockup(d, MockFinish.GRAPHITE)
        val screen = st.nodes.single { it.type == NodeType.FRAME }
        val mock = st.nodes.single { it.mockOf == screen.id }
        assertNotNull(st.document.images[mock.imageId])
        assertEquals(screen.x + d.mockBounds().left, mock.x, 0.01f)
        // A tap in the screen isn't the mockup's; one on its body is
        assertTrue(st.hitTest(Offset(screen.x + 200f, screen.y + 400f), true)?.id != mock.id)
        assertEquals(mock.id, st.hitTest(Offset(screen.x - 6f, screen.y + 400f), true)?.id)
        // They move, copy and go together
        st.selection = setOf(screen.id)
        st.nudge(10f, 0f)
        assertEquals(mock.x + 10f, st.nodes.first { it.id == mock.id }.x, 0.01f)
        st.duplicate()
        assertEquals(2, st.nodes.count { it.mockOf != null })
        assertTrue(st.nodes.filter { it.mockOf != null }.all { m -> st.nodes.any { it.id == m.mockOf } })
        st.deleteSelection()
        assertEquals(1, st.nodes.count { it.mockOf != null })
        // Another finish takes the old one's place
        st.selection = setOf(screen.id)
        st.addMockup(d, MockFinish.SILVER)
        assertEquals(1, st.nodes.count { it.mockOf != null })
    }

    @Test
    fun aComponentTakesItsOwnPalette() {
        val st = EditorState(Document("d", "D", listOf(Page("p", "P"))))
        val item = app.maket.editor.AllLibrary.first { it.param != null && !it.key.startsWith("ios") && !it.key.startsWith("oui") }
        st.insertLibraryItem(item)
        val id = st.selection.single()
        val before = st.nodes.map { n -> n.fills.map { it.color } }
        st.setComponentColors(listOf(id), "green")
        assertEquals("green", st.nodes.first { it.id == id }.libProps["_colors"])
        assertTrue(before != st.nodes.map { n -> n.fills.map { it.color } }, "nothing changed colour")
        st.setComponentColors(listOf(id), "")
        assertEquals(before, st.nodes.map { n -> n.fills.map { it.color } })
        assertTrue(OneUiLibrary.isNotEmpty())
    }
}
