// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import app.maket.editor.EditorState
import app.maket.editor.VariationStart
import app.maket.editor.createVariation
import app.maket.editor.ownLookLayers
import app.maket.editor.resetLookToMain
import app.maket.editor.switchVariation
import app.maket.editor.unlinkVariation
import app.maket.editor.variations
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VariationsTest {
    private fun state(): EditorState = EditorState(Samples.doc()).apply {
        settings = app.maket.data.AppSettings(smartGuides = false)
        canvasSize = Size(1200f, 900f)
        scale = 1f
        offset = Offset.Zero
    }

    private fun EditorState.pageNodes(id: String) = document.pages.first { it.id == id }.nodes
    private fun EditorState.twinOn(variantPage: String, baseId: String) = pageNodes(variantPage).first { it.twin == baseId }

    @Test
    fun darkVariationMirrorsLayoutWithItsOwnColours() {
        val s = state()
        s.createVariation("Dark", VariationStart.DARK)
        val v = s.page
        assertEquals("pg1", v.variantOf)
        assertEquals(2, s.variations.size)
        val base = s.pageNodes("pg1")
        assertEquals(base.size, v.nodes.size)
        // Same places, other ids, darker screen
        val f1 = s.twinOn(v.id, "f1")
        assertNotEquals("f1", f1.id)
        assertEquals(base.first { it.id == "f1" }.w, f1.w)
        assertTrue((f1.fills[0].color and 0xFF) < 0x40, "the screen got dark")
        // Ids are unique across the file
        val all = s.document.pages.flatMap { p -> p.nodes.map { it.id } }
        assertEquals(all.size, all.toSet().size)
    }

    @Test
    fun layoutEditsGoBothWaysLookEditsStayPut() {
        val s = state()
        s.createVariation("Dark", VariationStart.DARK)
        val vid = s.pageId
        val card = s.twinOn(vid, "card")
        // Move and recolour on the variation
        s.updateNode(card.id) { it.copy(x = it.x + 30f, fills = listOf(Fill(0xFF00FF00))) }
        val baseCard = s.pageNodes("pg1").first { it.id == "card" }
        assertEquals(card.x + 30f, baseCard.x)
        assertEquals(0xFFEADDFF, baseCard.fills[0].color)
        // Add on the main page: it shows up on the variation too
        s.switchVariation("pg1")
        val added = Node("new", NodeType.RECT, "New", "f1", 50f, 800f, 40f, 40f, fills = listOf(Fill(0xFF123456)))
        s.commit(s.nodes + added)
        val mirror = s.twinOn(vid, "new")
        assertEquals("f1", s.pageNodes(vid).first { it.id == mirror.parentId }.twin)
        // Delete on the variation: gone from the main page
        s.switchVariation(vid)
        s.selection = setOf(mirror.id)
        s.deleteSelection()
        assertTrue(s.pageNodes("pg1").none { it.id == "new" })
    }

    @Test
    fun mainLookChangesReachOnlyWhatTheVariationDidNotChange() {
        val s = state()
        s.createVariation("Same", VariationStart.SAME)
        val vid = s.pageId
        val btn = s.twinOn(vid, "btn")
        s.updateNode(btn.id) { it.copy(cornerRadius = 4f) }
        s.switchVariation("pg1")
        s.updateNode("btn") { it.copy(cornerRadius = 30f, fills = listOf(Fill(0xFFFF0000))) }
        val after = s.twinOn(vid, "btn")
        assertEquals(4f, after.cornerRadius, "own corner kept")
        assertEquals(0xFFFF0000, after.fills[0].color, "untouched colour follows the main page")
    }

    @Test
    fun selectionFollowsAndResetUnlink() {
        val s = state()
        s.createVariation("Dark", VariationStart.DARK)
        val vid = s.pageId
        s.switchVariation("pg1")
        s.selection = setOf("star")
        s.switchVariation(vid)
        val star = s.twinOn(vid, "star")
        assertEquals(setOf(star.id), s.selection)
        assertEquals(1, s.ownLookLayers().size)
        s.resetLookToMain()
        assertEquals(0, s.ownLookLayers().size)
        s.unlinkVariation(vid)
        assertNull(s.page.variantOf)
        assertTrue(s.page.nodes.all { it.twin == null })
    }

    @Test
    fun deletingMainPageHandsTheSetOn() {
        val s = state()
        s.createVariation("Dark", VariationStart.DARK)
        val a = s.pageId
        s.createVariation("Dim", VariationStart.SAME)
        val b = s.pageId
        s.deletePage("pg1")
        val pa = s.document.pages.first { it.id == a }
        val pb = s.document.pages.first { it.id == b }
        assertNull(pa.variantOf)
        assertEquals(a, pb.variantOf)
        val ids = pa.nodes.map { it.id }.toSet()
        assertTrue(pb.nodes.all { it.twin in ids })
        // Still linked: a move on the new main page reaches the other
        val n = pa.nodes.first { it.type == NodeType.RECT }
        s.switchVariation(a)
        s.updateNode(n.id) { it.copy(y = it.y + 10f) }
        assertEquals(n.y + 10f, s.pageNodes(b).first { it.twin == n.id }.y)
    }
}
