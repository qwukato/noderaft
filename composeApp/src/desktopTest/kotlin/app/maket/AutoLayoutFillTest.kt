// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.model.AutoLayout
import app.maket.model.LayoutDirection
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.normalized
import kotlin.test.Test
import kotlin.test.assertEquals

class AutoLayoutFillTest {
    @Test
    fun fillBeatsHugOnAFrame() {
        val parent = Node("p", NodeType.FRAME, "p", null, 0f, 0f, 400f, 200f, layout = AutoLayout(LayoutDirection.VERTICAL, 8f, 16f, 16f, hug = false))
        val child = Node("c", NodeType.FRAME, "c", "p", 0f, 0f, 50f, 50f, layout = AutoLayout(LayoutDirection.HORIZONTAL, 8f, 8f, 8f, hug = true), fillW = true)
        val inner = Node("i", NodeType.RECT, "i", "c", 0f, 0f, 20f, 20f)
        val out = listOf(parent, child, inner).normalized().associateBy { it.id }
        assertEquals(368f, out.getValue("c").w, 0.5f)
        // Its height still hugs the content
        assertEquals(36f, out.getValue("c").h, 0.5f)
    }

    @Test
    fun nestedFillsSettle() {
        val a = Node("a", NodeType.FRAME, "a", null, 0f, 0f, 500f, 300f, layout = AutoLayout(LayoutDirection.VERTICAL, 0f, 10f, 10f, hug = false))
        val b = Node("b", NodeType.FRAME, "b", "a", 0f, 0f, 10f, 10f, layout = AutoLayout(LayoutDirection.VERTICAL, 0f, 10f, 0f, hug = true), fillW = true)
        val c = Node("c", NodeType.FRAME, "c", "b", 0f, 0f, 10f, 10f, layout = AutoLayout(LayoutDirection.HORIZONTAL, 0f, 0f, 0f, hug = true), fillW = true)
        val d = Node("d", NodeType.RECT, "d", "c", 0f, 0f, 30f, 30f)
        val out = listOf(a, b, c, d).normalized().associateBy { it.id }
        assertEquals(480f, out.getValue("b").w, 0.5f)
        assertEquals(460f, out.getValue("c").w, 0.5f)
    }
}
