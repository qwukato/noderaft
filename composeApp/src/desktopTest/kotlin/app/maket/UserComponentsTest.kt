// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.ui.geometry.Offset
import app.maket.editor.changedMains
import app.maket.editor.instanceBuild
import app.maket.editor.pickVariant
import app.maket.editor.rebuildInstance
import app.maket.editor.subtreeOf
import app.maket.editor.syncComponents
import app.maket.editor.variantAxes
import app.maket.editor.variantProps
import app.maket.editor.withPropValues
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.normalized
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Figma's components: instances follow their main, keep their overrides, switch variants. */
class UserComponentsTest {
    private val fit: (List<Node>) -> List<Node> = { it.normalized() }

    private fun button(id: String, name: String, fill: Long, x: Float = 0f, parent: String? = null) = listOf(
        Node(id, NodeType.FRAME, name, parentId = parent, x = x, y = 0f, w = 120f, h = 44f, fills = listOf(Fill(fill)), cornerRadius = 22f, isComponent = true),
        Node("$id-bg", NodeType.RECT, "Shine", parentId = id, x = x + 4f, y = 4f, w = 20f, h = 10f, fills = listOf(Fill(0x40FFFFFF))),
        Node("$id-t", NodeType.TEXT, "Label", parentId = id, x = x + 30f, y = 12f, w = 60f, h = 20f, text = "Buy", fills = listOf(Fill(0xFFFFFFFF))),
    )

    @Test
    fun instancesFollowTheirMainAndKeepOverrides() {
        val main = button("m", "Button", 0xFF6750A4)
        val inst = instanceBuild(main, "i", Offset(0f, 200f), null, fit)
        var page = (main + inst).normalized()
        assertEquals("m", page.first { it.id == "i" }.mainId)
        assertEquals(3, page.subtreeOf("i").size)
        // Override in the instance: its label text and colour
        val label = page.first { it.parentId == "i" && it.name == "Label" }
        page = page.map { if (it.id == label.id) it.copy(text = "Mine", fills = listOf(Fill(0xFFFF0000))) else it }

        // The main changes: a new fill, a new layer, the shine hidden
        val next = page.map {
            when (it.id) {
                "m" -> it.copy(fills = listOf(Fill(0xFF00AA00)))
                "m-bg" -> it.copy(visible = false)
                else -> it
            }
        } + Node("m-dot", NodeType.ELLIPSE, "Dot", parentId = "m", x = 100f, y = 4f, w = 8f, h = 8f)
        val synced = syncComponents(page, next, fit)
        assertNotNull(synced)
        val out = synced!!.first
        val root = out.first { it.id == "i" }
        assertEquals(0xFF00AA00, root.fills.single().color, "the main's new fill reaches the instance")
        assertEquals(200f, root.y, "the instance stays where it is")
        val kids = out.subtreeOf("i").drop(1)
        assertTrue(kids.any { it.name == "Dot" }, "a layer added to the main appears in the instance")
        assertFalse(kids.first { it.name == "Shine" }.visible, "hidden in the main → hidden in the instance")
        val l = kids.first { it.name == "Label" }
        assertEquals(label.id, l.id, "parts keep their ids (so Play can glide them)")
        assertEquals("Mine", l.text, "the instance's own text stays")
        assertEquals(0xFFFF0000, l.fills.single().color, "the instance's own colour stays")

        // Moving the main is not a change
        val moved = out.map { if (it.id == "m" || it.parentId == "m") it.copy(x = it.x + 50f) else it }
        assertTrue(changedMains(out, moved).isEmpty())
    }

    @Test
    fun variantsSwitchKeepingOverrides() {
        assertEquals(mapOf("State" to "Pressed", "Size" to "L"), variantProps("State=Pressed, Size=L"))
        val set = Node("s", NodeType.FRAME, "Button", w = 400f, h = 100f, isComponentSet = true)
        val a = button("a", "State=Default", 0xFF6750A4, 20f, "s")
        val b = button("b", "State=Pressed", 0xFF21005D, 200f, "s").map { if (it.name == "Label") it.copy(x = it.x + 10f, fontSize = 18f) else it }
        val page0 = (listOf(set) + a + b).normalized()
        val variants = page0.filter { it.parentId == "s" && it.isComponent }
        assertEquals(listOf("Default", "Pressed"), variantAxes(variants)["State"])
        assertEquals("b", pickVariant(variants, mapOf("State" to "Pressed"))?.id)

        var page = page0 + instanceBuild(page0.subtreeOf("a"), "i", Offset(0f, 300f), null, fit)
        val label = page.first { it.parentId == "i" && it.name == "Label" }
        page = page.map { if (it.id == label.id) it.copy(text = "Go") else it }
        val swapped = page.rebuildInstance("i", page.subtreeOf("a"), page.subtreeOf("b"), fit)
        val root = swapped.first { it.id == "i" }
        assertEquals("b", root.mainId)
        assertEquals(0xFF21005D, root.fills.single().color)
        val l = swapped.first { it.id == label.id }
        assertEquals("Go", l.text, "the text typed into the instance survives the switch")
        assertEquals(18f, l.fontSize, "the new variant's own look comes through")
    }

    @Test
    fun propertiesDriveInstances() {
        val main = button("m", "Button", 0xFF6750A4).map { if (it.name == "Label") it.copy(propText = "p1") else if (it.name == "Shine") it.copy(propVisible = "p2") else it }
        var page = (main + instanceBuild(main, "i", Offset(0f, 200f), null, fit)).normalized()
        page = page.map { if (it.id == "i") it.copy(propValues = mapOf("p1" to "Hello", "p2" to "false")) else it }.withPropValues("i", null, fit)
        val kids = page.subtreeOf("i")
        assertEquals("Hello", kids.first { it.name == "Label" }.text)
        assertFalse(kids.first { it.name == "Shine" }.visible)
        // The main changes its text: the instance keeps its property value
        val next = page.map { if (it.id == "m-t") it.copy(text = "Sale", fontSize = 20f) else it }
        val out = syncComponents(page, next, fit)!!.first
        val l = out.subtreeOf("i").first { it.name == "Label" }
        assertEquals("Hello", l.text)
        assertEquals(20f, l.fontSize)
    }
}
