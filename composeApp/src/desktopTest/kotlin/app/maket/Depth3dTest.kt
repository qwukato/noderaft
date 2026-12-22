// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.ui.geometry.Offset
import app.maket.editor.EditorState
import app.maket.editor.distortPoints
import app.maket.editor.setDistortPoints
import app.maket.model.Document
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.model.hitSelf
import app.maket.model.project3d
import app.maket.model.unproject3d
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Depth3dTest {
    private fun box(tx: Float = 50f, ty: Float = -30f, d: Float = 0f) =
        Node("a", NodeType.RECT, "a", null, 100f, 100f, 200f, 200f, fills = listOf(Fill(0xFF112233)), tiltX = tx, tiltY = ty, depth = d)

    @Test
    fun projectionGoesBothWays() {
        val n = box()
        for (p in listOf(Offset(100f, 100f), Offset(300f, 100f), Offset(180f, 260f), Offset(300f, 300f))) for (z in listOf(0f, -40f)) {
            val back = assertNotNull(n.unproject3d(n.project3d(p, z), z))
            assertEquals(p.x, back.x, 0.1f); assertEquals(p.y, back.y, 0.1f)
        }
    }

    @Test
    fun hitAreaIsWhatYouSee() {
        val n = box()
        val q = n.project3d(Offset(110f, 110f))
        assertTrue(n.hitSelf(q, 0f))
        // The flat corner is outside of the turned square
        assertTrue(!n.hitSelf(Offset(102f, 102f), 0f))
        val thick = box(tx = 40f, ty = 0f, d = 80f)
        assertTrue(thick.hitSelf(thick.project3d(Offset(200f, 200f), -80f), 0f))
    }

    @Test
    fun distortPointsGoAwayOnUndoAndMove() {
        val s = EditorState(Document("d", "d", listOf(Page("p", "p", listOf(box(0f, 0f))))))
        s.selection = setOf("a")
        s.setDistortPoints(true)
        assertNotNull(s.distortPoints())
        s.updateSelected { it.copy(x = it.x + 50f) }
        assertNull(s.distortPoints())
        s.setDistortPoints(true)
        s.undo()
        assertNull(s.distortPoints())
    }

    @Test
    fun turnedLayerIsPickedWhereItShows() {
        val s = EditorState(Document("d", "d", listOf(Page("p", "p", listOf(box(60f, 0f))))))
        assertEquals("a", s.hitTest(Offset(200f, 200f), false)?.id)
        assertNull(s.hitTest(Offset(200f, 104f), false))
        s.updateSelected { it }
        s.selection = setOf("a")
        s.updateSelected { it.copy(x = it.x + 400f) }
        assertNull(s.hitTest(Offset(200f, 200f), false))
        assertEquals("a", s.hitTest(Offset(600f, 200f), false)?.id)
    }
}
