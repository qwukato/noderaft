// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import app.maket.editor.AllActionsSheet
import app.maket.editor.BarActions
import app.maket.editor.BottomBar
import app.maket.editor.EditorState
import app.maket.editor.Section
import app.maket.editor.canvasActs
import app.maket.editor.selectionActs
import app.maket.model.Document
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.ui.AppLanguage
import app.maket.ui.I18n
import app.maket.ui.components.SheetHost
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** "⋯" of the bottom bar, and everything behind it. */
class AllActionsTest {
    @get:Rule
    val rule = createComposeRule()

    private fun doc() = Document("d", "", listOf(Page("p", "", nodes = listOf(
        Node("f", NodeType.FRAME, "Screen", null, 0f, 0f, 360f, 700f, fills = listOf(Fill(0xFFFFFFFF))),
        Node("r", NodeType.RECT, "Card", "f", 20f, 20f, 200f, 100f, fills = listOf(Fill(0xFF6750A4))),
        Node("t", NodeType.TEXT, "Title", "f", 20f, 140f, 200f, 30f, text = "Hello", fontSize = 20f, fills = listOf(Fill(0xFF000000))),
        Node("g", NodeType.GROUP, "Group", "f", 20f, 200f, 100f, 100f),
        Node("e", NodeType.ELLIPSE, "Dot", "g", 20f, 200f, 100f, 100f, fills = listOf(Fill(0xFFFF0000))),
        Node("o", NodeType.STAR, "Star", null, 500f, 0f, 100f, 100f, fills = listOf(Fill(0xFF00FF00))),
    ))))

    @Test
    fun everyActionRuns() {
        for (lang in AppLanguage.entries) {
            I18n.language = lang
            for (pick in listOf(emptySet(), setOf("f"), setOf("r"), setOf("t"), setOf("g"), setOf("o"), setOf("r", "t"), setOf("f", "o"))) {
                fun groups(s: EditorState) = BarActions({}, {}).let { a -> if (pick.isEmpty()) canvasActs(s, a, androidx.compose.ui.geometry.Offset(10f, 10f)) else selectionActs(s, s.selectedNodes, a) }
                fun state() = EditorState(doc()).also { it.selection = pick; it.devMode = true }
                val names = groups(state()).all.map { it.label }
                assertTrue(names.size > 15 && names.all { it.isNotBlank() }, "$pick: $names")
                assertEquals(names.size, names.toSet().size, "$pick has two of " + names.groupBy { it }.filter { it.value.size > 1 }.keys)
                for (i in names.indices) {
                    val s = state()
                    val b = groups(s).all[i]
                    runCatching { b.onClick() }.onFailure { throw AssertionError("$pick: ${b.label}", it) }
                    assertTrue(s.nodes.all { n -> n.parentId == null || s.nodeMap[n.parentId] != null }, "$pick: ${b.label} left a layer without its frame")
                }
            }
        }
    }

    /** "⋯" closes the row of a picked layer, and is not there while nothing is picked. */
    @Test
    fun moreEndsTheRow() {
        I18n.language = AppLanguage.EN
        val s = EditorState(doc())
        rule.setContent {
            MaketTheme(mode = ThemeMode.LIGHT, expressive = true) {
                SheetHost {
                    Box(Modifier.size(400.dp, 800.dp)) {
                        BottomBar(s, false, s.selection.isNotEmpty(), {}, {}, Modifier.align(Alignment.BottomCenter))
                        if (s.allActionsOpen) AllActionsSheet(s, BarActions({}, {})) { s.closeAllActions() }
                    }
                }
            }
        }
        rule.onNodeWithContentDescription("All actions").assertDoesNotExist()
        s.selection = setOf("r")
        rule.waitForIdle()
        for (b in listOf("Colour", "Properties", "Prototype", "Duplicate")) rule.onNodeWithContentDescription(b).assertIsDisplayed()
        rule.onNode(androidx.compose.ui.test.hasScrollToIndexAction()).performScrollToIndex(8)
        rule.onNodeWithContentDescription("All actions").assertIsDisplayed().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Hide").performScrollTo().assertIsDisplayed().performClick()
        rule.waitForIdle()
        assertTrue(!s.allActionsOpen && !s.nodeMap.getValue("r").visible)
    }

    /** The colour and the properties are two buttons for two things. */
    @Test
    fun propertiesAreNotTheColour() {
        val s = EditorState(doc()); s.selection = setOf("r")
        s.openDock(Section.FILL); s.openProperties(); assertEquals(Section.LAYOUT, s.dockSection)
        s.propsSection = Section.EFFECTS; s.openDock(Section.FILL); s.openProperties(); assertEquals(Section.EFFECTS, s.dockSection)
        s.propsSection = null; s.selection = setOf("t"); s.openProperties(); assertEquals(Section.TEXT, s.dockSection)
    }
}
