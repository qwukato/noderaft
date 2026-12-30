// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.maket.data.AppSettings
import app.maket.editor.EditorScreen
import app.maket.editor.EditorState
import app.maket.editor.InsertSheet
import app.maket.editor.Tool
import app.maket.model.Document
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.platform.DesktopBack
import app.maket.ui.AppLanguage
import app.maket.ui.I18n
import app.maket.ui.components.AnimatedDialog
import app.maket.ui.components.DropdownMenu
import app.maket.ui.components.FloatingSheet
import app.maket.ui.components.SheetHost
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What closes: it is out of the finger's way at once, and gives way to the gesture "back" (as Android 14 plays it). */
class SheetsAndBackTest {
    @get:Rule
    val rule = createComposeRule()

    private fun doc() = Document("d", "File", listOf(Page("p", "P", nodes = listOf(
        Node("f", NodeType.FRAME, "Screen", null, 0f, 0f, 360f, 700f, fills = listOf(Fill(0xFFFFFFFF))),
        Node("r", NodeType.RECT, "Card", "f", 20f, 20f, 320f, 300f, fills = listOf(Fill(0xFF6750A4))),
    ))))

    /** The editor as on a phone. */
    private fun editor(expressive: Boolean = true, picked: Set<String> = emptySet(), settings: AppSettings = AppSettings(showHints = false), onSettings: (AppSettings) -> Unit = {}): () -> EditorState {
        I18n.language = AppLanguage.EN
        var st: EditorState? = null
        var now by mutableStateOf(settings)
        rule.setContent {
            MaketTheme(mode = ThemeMode.LIGHT, expressive = expressive) {
                SheetHost { Box(Modifier.size(412.dp, 740.dp).pointerInput(Unit) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); if (take) e.changes.forEach { if (!it.pressed) it.consume() } } } }) { EditorScreen(doc(), now, { now = it; onSettings(it) }, {}, {}, initialSelection = picked, onState = { st = it }) } }
            }
        }
        rule.waitForIdle()
        return { st!! }
    }

    @Test
    fun whatIsUnderALeavingSheetAnswersAtOnce() {
        var under = 0; var open by mutableStateOf(true); var gone = 0
        rule.setContent { sheetOver({ under++ }, { open }, { open = false; gone++ }) }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        // The scrim closes it; the next touch, two frames later, is the canvas's
        rule.onRoot().performTouchInput { down(Offset(200f, 60f)); up() }
        rule.mainClock.advanceTimeBy(40)
        assertTrue(open && gone == 0, "it is still on its way out")
        rule.onRoot().performTouchInput { down(Offset(200f, 60f)); up() }
        rule.mainClock.advanceTimeBy(40)
        assertEquals(1, under)
        // …also where the sheet itself still is
        rule.onRoot().performTouchInput { down(Offset(200f, 700f)); up() }
        rule.mainClock.advanceTimeBy(40)
        assertEquals(2, under)
        rule.mainClock.advanceTimeBy(600)
        assertTrue(!open && gone == 1, "and it is over in good time")
    }

    @androidx.compose.runtime.Composable
    private fun sheetOver(onUnder: () -> Unit, open: () -> Boolean, onGone: () -> Unit) {
        MaketTheme(mode = ThemeMode.LIGHT, expressive = true) {
            SheetHost {
                Box(Modifier.size(412.dp, 740.dp)) {
                    Box(Modifier.fillMaxSize().clickable { onUnder() })
                    if (open()) FloatingSheet(onDismissRequest = onGone) { Box(Modifier.fillMaxWidth().height(300.dp).testTag("in")) }
                }
            }
        }
    }

    /** A sheet dropped by its caller (its flag flipped) lets go of the touches just as well. */
    @Test
    fun aDroppedSheetLetsGo() {
        var under = 0; var open by mutableStateOf(true)
        rule.setContent { sheetOver({ under++ }, { open }, {}) }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        open = false
        rule.mainClock.advanceTimeBy(40)
        rule.onRoot().performTouchInput { down(Offset(200f, 60f)); up() }
        rule.mainClock.advanceTimeBy(40)
        assertEquals(1, under)
    }

    @Test
    fun aSheetGivesWayToTheGesture() {
        var open by mutableStateOf(true)
        rule.setContent { sheetOver({}, { open }, { open = false }) }
        rule.waitForIdle()
        fun width() = rule.onNodeWithTag("in").fetchSemanticsNode().boundsInRoot.width
        val whole = width()
        rule.runOnIdle { DesktopBack.taken.last().move(0.6f, false) }
        rule.waitForIdle()
        assertTrue(width() < whole - 20f, "narrower under the finger: ${width()} of $whole")
        rule.runOnIdle { DesktopBack.taken.last().cancel() }
        rule.waitForIdle()
        assertEquals(whole, width(), 0.6f); assertTrue(open)
        rule.runOnIdle { DesktopBack.taken.last().let { it.move(1f, true); it.back() } }
        rule.waitForIdle()
        assertTrue(!open)
        assertTrue(DesktopBack.taken.isEmpty(), "nothing is left waiting for the gesture")
    }

    @Test
    fun menusAndDialogsToo() {
        var menu by mutableStateOf(true); var dialog by mutableStateOf(false)
        rule.setContent {
            MaketTheme(mode = ThemeMode.LIGHT, expressive = true) {
                SheetHost {
                    Box(Modifier.size(412.dp, 740.dp)) {
                        DropdownMenu(menu, { menu = false }) { Box(Modifier.size(200.dp).testTag("menu")) }
                        if (dialog) AnimatedDialog({ dialog = false }) { Box(Modifier.size(200.dp).testTag("dialog")) }
                    }
                }
            }
        }
        for (what in listOf("menu", "dialog")) {
            if (what == "dialog") { dialog = true; rule.waitForIdle() }
            fun width() = rule.onNodeWithTag(what).fetchSemanticsNode().boundsInRoot.width
            rule.waitForIdle(); val whole = width()
            rule.runOnIdle { DesktopBack.taken.last().move(1f, false) }
            rule.waitForIdle()
            assertTrue(width() < whole * 0.93f, "$what: ${width()} of $whole")
            rule.runOnIdle { DesktopBack.taken.last().back() }
            rule.waitForIdle()
            rule.onNodeWithTag(what).assertDoesNotExist()
        }
        assertTrue(!menu && !dialog && DesktopBack.taken.isEmpty())
    }

    /** "Back" with the properties open closes them and nothing else; with the library over them, the library first. */
    @Test
    fun backClosesTheNewestThing() {
        val s = editor(picked = setOf("r"))
        rule.runOnIdle { s().openProperties() }; rule.waitForIdle()
        assertTrue(s().dockOpen)
        rule.runOnIdle { s().libraryOpen = true }; rule.waitForIdle()
        rule.runOnIdle { DesktopBack.taken.last().back() }; rule.waitForIdle()
        assertTrue(!s().libraryOpen && s().dockOpen, "the library went, the properties stayed")
        rule.runOnIdle { DesktopBack.taken.last().let { it.move(0.5f, false); it.back() } }; rule.waitForIdle()
        assertTrue(!s().dockOpen && s().selection == setOf("r"))
        assertTrue(DesktopBack.taken.isEmpty(), "the rest is the editor's own \"back\"")
    }

    /** A finger held on a layer, or on the empty canvas: the short menu beside it, not the sheet of everything. */
    @Test
    fun heldFingerOpensTheMenu() {
        val s = editor()
        val at = s().toScreen(Offset(180f, 150f))
        rule.onRoot().performTouchInput { down(at); advanceEventTime(900); up() }
        rule.waitForIdle()
        assertEquals(setOf("r"), s().selection); assertTrue(!s().allActionsOpen)
        for (t in listOf("Group", "Auto layout", "Properties", "Styles", "More")) rule.onNodeWithText(t).assertIsDisplayed()
        rule.onNodeWithText("Properties").performClick(); rule.waitForIdle()
        assertTrue(s().dockOpen && s().contextMenuAt == null)
        rule.runOnIdle { s().dockOpen = false; s().selection = emptySet() }; rule.waitForIdle()
        rule.onRoot().performTouchInput { down(Offset(6f, 330f)); advanceEventTime(900); up() }
        rule.waitForIdle()
        rule.onNodeWithText("Paste here").assertIsDisplayed()
    }

    /** The canvas's settings are switches: each flips under a tap and the menu stays. */
    @Test
    fun settingsAreSwitches() {
        var last = AppSettings(showHints = false)
        editor(settings = last) { last = it }
        rule.onNodeWithContentDescription("More").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Canvas settings").performClick(); rule.waitForIdle()
        val magnet = last.smartGuides
        rule.onNodeWithText("Magnet (snapping)").performClick(); rule.waitForIdle()
        assertEquals(!magnet, last.smartGuides)
        rule.onNodeWithText("Magnet (snapping)").assertIsDisplayed().performClick(); rule.waitForIdle()
        assertEquals(magnet, last.smartGuides)
    }

    /** "+": libraries first, then the plain elements, the screens and the rest. */
    @Test
    fun theOldOrderOfAdd() {
        I18n.language = AppLanguage.EN
        val s = EditorState(doc()); var shut = 0
        rule.setContent { MaketTheme(mode = ThemeMode.LIGHT, expressive = true) { SheetHost { Box(Modifier.size(412.dp, 740.dp)) { InsertSheet(s, {}) { shut++ } } } } }
        rule.waitForIdle()
        val names = listOf("Components", "Icons", "Shapes", "Image", "Video", "Elements", "Text", "Rectangle", "Star", "Screens", "Frames by size", "Device mockups", "More", "SVG or XML file", "Paste SVG or XML", "New page")
        val tops = names.map { rule.onNodeWithText(it).getUnclippedBoundsInRoot().top }
        assertEquals(tops.sorted(), tops, names.zip(tops).toString())
        rule.onNodeWithText("Icons").performClick(); rule.waitForIdle()
        assertTrue(s.libraryOpen && s.libraryTab == 2 && shut == 1)
    }

    /** The system takes the finger for its own "back" (or a screenshot): that is no tap, and what was begun is taken back. */
    @Test
    fun aFingerTheSystemTookDidNothing() {
        val s = editor(picked = setOf("r"))
        val layers = s().nodes.size
        // From the edge over the empty canvas: the layer stays picked
        lost { down(Offset(1f, 330f)); moveBy(Offset(4f, 0f)); up() }
        assertEquals(setOf("r"), s().selection)
        // …with a tool in hand nothing is made
        rule.runOnIdle { s().tool = Tool.RECT }; rule.waitForIdle()
        lost { down(Offset(1f, 330f)); moveBy(Offset(4f, 0f)); up() }
        assertEquals(layers, s().nodes.size)
        rule.runOnIdle { s().tool = Tool.SELECT }; rule.waitForIdle()
        // …a layer half dragged goes back
        val at = s().toScreen(Offset(180f, 150f))
        lost { down(at); repeat(8) { moveBy(Offset(10f, 6f)) }; up() }
        assertEquals(20f, s().nodeMap.getValue("r").x); assertEquals(setOf("r"), s().selection)
        // …and two fingers undo nothing
        rule.runOnIdle { s().updateSelected { it.copy(name = "Renamed") } }; rule.waitForIdle()
        lost { down(1, Offset(100f, 300f)); down(2, Offset(200f, 300f)); up(1); up(2) }
        assertEquals("Renamed", s().nodeMap.getValue("r").name)
        // A real tap is a tap still, a real drag moves
        rule.onRoot().performTouchInput { down(at); repeat(8) { moveBy(Offset(10f, 6f)) }; up() }; rule.waitForIdle()
        assertTrue(s().nodeMap.getValue("r").x > 60f)
        rule.onRoot().performTouchInput { down(Offset(1f, 330f)); up() }; rule.waitForIdle()
        assertTrue(s().selection.isEmpty())
    }

    /** Touches whose end the system takes away: to the app it is a finger lifted, but spoken for. */
    private fun lost(touch: androidx.compose.ui.test.TouchInjectionScope.() -> Unit) { take = true; rule.onRoot().performTouchInput(touch); rule.waitForIdle(); take = false }
    private var take = false
}
