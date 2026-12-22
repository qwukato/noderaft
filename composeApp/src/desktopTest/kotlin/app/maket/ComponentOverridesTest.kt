// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.ui.geometry.Offset
import app.maket.editor.themed
import app.maket.editor.AllLibrary
import app.maket.editor.withComponentProps
import app.maket.editor.withParts
import app.maket.editor.startProps
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.copySubtrees
import app.maket.model.normalized
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What is changed inside a component by hand stays when it is rebuilt (stretched, set up, used in Play). */
class ComponentOverridesTest {
    private val fit: (List<Node>) -> List<Node> = { it.normalized() }

    private fun list(): List<Node> {
        val item = AllLibrary.first { it.key == "ios-list" }
        val p = item.param!!
        val props = item.startProps()
        val built = p.build(Offset.Zero, props)
        val rootId = built.first { r -> built.none { it.id == r.parentId } }.id
        return built.withParts(rootId).map { if (it.id == rootId) it.copy(libKey = p.id, libProps = props) else it }.normalized()
    }

    @Test
    fun editsSurviveStretchAndSettings() {
        var nodes = list()
        val root = nodes.first { it.parentId == null }
        val rows = nodes.filter { it.name == "Row" }
        assertTrue(rows.size >= 4)
        // Hide the 2nd row, delete the 3rd, recolour a title, duplicate the 1st row
        val titles = nodes.filter { it.name == "Title" }
        val hidden = rows[1].id
        val gone = rows[2].id
        val goneIds = setOf(gone) + nodes.filter { it.parentId == gone }.map { it.id }
        nodes = nodes.filter { it.id !in goneIds }.map {
            when (it.id) {
                hidden -> it.copy(visible = false)
                titles[0].id -> it.copy(fills = listOf(Fill(0xFFFF0000)), text = "Mine")
                else -> it
            }
        }
        val (copies, _) = nodes.copySubtrees(listOf(rows[0].id))
        val at = nodes.indexOfLast { it.id == rows[0].id || it.parentId == rows[0].id } + 1
        nodes = (nodes.take(at) + copies + nodes.drop(at)).normalized()
        val rowsBefore = nodes.count { it.name == "Row" }

        // Stretched wider (iOS parts lay themselves out again)
        val wider = nodes.withComponentProps(root.id, root.libProps + ("_w" to "500") + ("_h" to "400"), fit)
        // …and a setting changed (accessory)
        val changed = wider.withComponentProps(root.id, wider.first { it.id == root.id }.libProps + ("accessory" to "chevron"), fit)
        for (after in listOf(wider, changed)) {
            assertEquals(rowsBefore, after.count { it.name == "Row" }, "rows kept: deleted stays deleted, the copy stays")
            assertFalse(after.first { it.id == hidden }.visible, "a hidden row stays hidden")
            assertTrue(after.none { it.id == gone }, "a deleted row stays deleted")
            val t = after.first { it.id == titles[0].id }
            assertEquals("Mine", t.text)
            assertEquals(0xFFFF0000, t.fills.first().color)
        }
        assertEquals(500f, wider.first { it.id == root.id }.w, 0.5f)
        // Rows stack without gaps where one was taken out (auto layout)
        val sec = changed.first { it.name == "Section" }
        val vis = changed.filter { it.parentId == sec.id && it.visible }.sortedBy { it.y }
        for (k in 1 until vis.size) assertEquals(vis[k - 1].y + vis[k - 1].h, vis[k].y, 0.6f)
    }

    /** A group of buttons made in one accent, the file moved to another: a tap keeps the group in the accent it wears. */
    @Test
    fun tapsKeepTheAccentWorn() {
        val scheme = app.maket.editor.DesignColors
        try {
            for ((made, now) in listOf("violet" to "teal", "teal" to "")) {
                scheme.useDocument(if (made == "violet") "baseline" else made, 0xFF6750A4)
                val c = app.maket.editor.componentFor("p-button-group")!!
                val props = c.defaults + mapOf("type" to "connected", "count" to "3", "selected" to "2", "labels" to "A,B,C")
                val built = c.build(Offset.Zero, props).themed()
                val rootId = built.first { r -> built.none { it.id == r.parentId } }.id
                val nodes = built.withParts(rootId).map { if (it.id == rootId) it.copy(libKey = c.id, libProps = props) else it }.normalized()
                val wanted = nodes.withComponentProps(rootId, props + ("selected" to "3"), fit).map { n -> n.fills.map { it.color } }
                scheme.useDocument(now, 0xFF6750A4)
                assertEquals(wanted, nodes.withComponentProps(rootId, props + ("selected" to "3"), fit).map { n -> n.fills.map { it.color } }, "$made, then $now")
            }
        } finally { scheme.useDocument("", 0xFF6750A4) }
    }
}
