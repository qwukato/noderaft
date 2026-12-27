// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.data.PastTime
import app.maket.data.userAssistMillis
import app.maket.figma.ByteStore
import app.maket.figma.FigmaBridge
import app.maket.figma.FigmaFile
import app.maket.figma.FigmaRead
import app.maket.model.Document
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.model.StrokeStyle
import app.maket.platform.unzip
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PastTimeTest {
    private val min = 60_000L
    private val day = 24 * 60 * min

    @Test
    fun hoursFromWhatWasLeftBehind() {
        val t0 = 1_790_000_000_000L
        // An hour with a copy every ten minutes, and five minutes the next day
        val a = PastTime.Trace("a", t0, t0 + day, List(6) { t0 + (it + 1) * 10 * min }, false)
        assertEquals(65 * min + 5 * min, PastTime.of(a, t0 + 9 * day))
        // Another design open in the same hour isn't time of its own
        val b = PastTime.Trace("b", t0 + 5 * min, t0 + 30 * min, listOf(t0 + 20 * min), false)
        assertEquals(PastTime.of(a, t0 + 9 * day), PastTime.all(listOf(a, b), t0 + 9 * day))
        // What came after the app began to count is counted there
        assertEquals(5 * min, PastTime.of(a, t0))
        // Copies of the first weeks are gone: some of that time is guessed, never more than the days can hold
        val old = PastTime.Trace("c", t0 - 20 * day, t0 + 60 * min, List(6) { t0 + (it + 1) * 10 * min }, true)
        assertTrue(PastTime.of(old, t0 + day) in 65 * min + 1..20 * 4 * 60 * min)
        assertEquals(0L, PastTime.all(emptyList(), t0))
    }

    @Test
    fun whatWindowsCounted() {
        val bytes = ByteArray(72); bytes[12] = 0x40; bytes[13] = 0x77; bytes[14] = 0x1B // 1 800 000 ms
        val hex = bytes.joinToString("") { it.toUByte().toString(16).padStart(2, '0') }
        val name = "C:\\Users\\k\\AppData\\Local\\Noderaft\\Noderaft.exe".map { c -> when (c) { in 'a'..'z' -> 'a' + (c - 'a' + 13) % 26; in 'A'..'Z' -> 'A' + (c - 'A' + 13) % 26; else -> c } }.joinToString("")
        val said = "HKEY_CURRENT_USER\\Software\\…\\Count\r\n    $name    REG_BINARY    ${hex.uppercase()}\r\n    Abgrcnq.rkr    REG_BINARY    $hex\r\n    HRZR_PGYFRFFVBA    REG_BINARY    00\r\n"
        assertEquals(30 * min, userAssistMillis(said) { it.endsWith("Noderaft.exe") })
    }

    /** A .fig is a whole archive with the picture Figma asks for, also when it is only some layers. */
    @Test
    fun aFigFileIsWhole() = runBlocking {
        val doc = Document("d", "Screens", listOf(
            Page("p1", "One", listOf(Node("f", NodeType.FRAME, "Home", null, 0f, 0f, 390f, 844f, fills = listOf(Fill(0xFFFFFFFF))), Node("t", NodeType.TEXT, "Hello", "f", 20f, 40f, 200f, 30f, text = "Привет", fills = listOf(Fill(0xFF000000))), Node("l", NodeType.RECT, "Line", "f", 0f, 100f, 390f, 60f, strokes = listOf(StrokeStyle(0xFF112233, 2f, align = 1, sides = listOf(0f, 0f, 2f, 0f)))), Node("g", NodeType.RECT, "Other", null, 600f, 0f, 100f, 100f))),
            Page("p2", "Two", emptyList())))
        for (only in listOf(emptySet(), setOf("f"))) {
            val out = ByteStore(); FigmaBridge.fig(doc, out, if (only.isEmpty()) null else "p1", only); val b = out.done()
            val files = unzip(b).toMap()
            assertTrue(setOf("canvas.fig", "meta.json", "thumbnail.png").all { it in files }, "${files.keys}"); assertTrue(files.getValue("thumbnail.png").size > 60)
            val back = FigmaRead(FigmaFile.read(b, "x")).document()
            assertEquals("Привет", back.pages[0].nodes.first { it.type == NodeType.TEXT }.text)
            assertEquals(listOf(0f, 0f, 2f, 0f), back.pages[0].nodes.first { it.name == "Line" }.strokes.single().sides) // (a line under it only)
            assertEquals(only.isEmpty(), back.pages.flatMap { it.nodes }.any { it.name == "Other" })
        }
    }
}
