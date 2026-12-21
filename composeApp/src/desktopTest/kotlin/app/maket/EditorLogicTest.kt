// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.model.scaleKeepingFixed
import app.maket.editor.toCode
import app.maket.editor.toJson
import app.maket.model.rotateSubtree
import app.maket.model.descendantIds
import app.maket.editor.insertLibraryItem
import app.maket.editor.distortSession
import app.maket.editor.applyDistort
import app.maket.editor.htmlFor
import app.maket.model.applyAutoLayout

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import app.maket.editor.EditorState
import app.maket.editor.Handle
import app.maket.editor.Tool
import app.maket.editor.*
import app.maket.model.allEffects
import app.maket.model.NodeType
import app.maket.model.ZOrder
import app.maket.model.createDocument
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditorLogicTest {
    private fun state(): EditorState = EditorState(Samples.doc()).apply {
        settings = app.maket.data.AppSettings(smartGuides = false)
        canvasSize = Size(1200f, 900f)
        scale = 1f
        offset = Offset.Zero
    }

    @Test
    fun autoLayoutStacksChildren() {
        val s = state()
        val list = s.nodeMap.getValue("list")
        val r0 = s.nodeMap.getValue("row0")
        val r1 = s.nodeMap.getValue("row1")
        assertEquals(list.x + 16f, r0.x)
        assertEquals(list.y + 16f, r0.y)
        assertEquals(r0.y + 56f + 8f, r1.y)
        assertEquals(16f * 2 + 56f * 3 + 8f * 2, list.h)
    }

    @Test
    fun createMoveUndoRedo() {
        val s = state()
        s.createAt(Offset(1000f, 100f), Tool.RECT)
        val id = s.selection.single()
        val n = s.nodeMap.getValue(id)
        assertEquals(NodeType.RECT, n.type)
        assertEquals(100f, n.w)
        s.beginMove(Offset(1000f, 100f))
        s.updateMove(Offset(1050f, 120f), shift = false)
        s.endMove(Offset(1050f, 120f))
        val moved = s.nodeMap.getValue(id)
        assertEquals(n.x + 50f, moved.x)
        assertEquals(n.y + 20f, moved.y)
        s.undo()
        assertEquals(n.x, s.nodeMap.getValue(id).x)
        s.undo()
        assertNull(s.nodeMap[id])
        s.redo()
        s.redo()
        assertEquals(n.x + 50f, s.nodeMap.getValue(id).x)
    }

    @Test
    fun movingFrameMovesChildren() {
        val s = state()
        s.selection = setOf("f1")
        val before = s.nodeMap.getValue("title")
        s.beginMove(Offset(10f, 10f))
        s.updateMove(Offset(110f, 10f), shift = false)
        s.endMove(Offset(110f, 10f))
        assertEquals(before.x + 100f, s.nodeMap.getValue("title").x)
    }

    @Test
    fun dropIntoFrameReparents() {
        val s = state()
        s.createAt(Offset(1000f, 500f), Tool.ELLIPSE)
        val id = s.selection.single()
        assertNull(s.nodeMap.getValue(id).parentId)
        s.beginMove(Offset(1000f, 500f))
        s.updateMove(Offset(600f, 500f), shift = false)
        s.endMove(Offset(600f, 500f))
        assertEquals("f2", s.nodeMap.getValue(id).parentId)
    }

    @Test
    fun resizeFromCorner() {
        val s = state()
        s.selection = setOf("avatar")
        val a = s.nodeMap.getValue("avatar")
        s.beginResize(Handle(false, 1, 1), Offset(a.x + a.w, a.y + a.h))
        s.updateResize(Offset(a.x + a.w + 20f, a.y + a.h + 10f), shift = false, alt = false)
        s.endResize()
        val r = s.nodeMap.getValue("avatar")
        assertEquals(a.x, r.x)
        assertEquals(a.w + 20f, r.w)
        assertEquals(a.h + 10f, r.h)
    }

    @Test
    fun groupAndUngroup() {
        val s = state()
        s.selection = setOf("btn", "btnText")
        s.group()
        val g = s.nodeMap.getValue(s.selection.single())
        assertEquals(NodeType.GROUP, g.type)
        assertEquals("f1", g.parentId)
        assertEquals(g.id, s.nodeMap.getValue("btn").parentId)
        assertEquals(s.nodeMap.getValue("btn").x, g.x)
        // clicking a child selects the group
        val hit = s.hitTest(Offset(30f, 370f), false)
        assertNotNull(hit)
        assertEquals(g.id, s.selectable(hit, false).id)
        s.ungroup()
        assertEquals("f1", s.nodeMap.getValue("btn").parentId)
        assertNull(s.nodeMap[g.id])
    }

    @Test
    fun hitTestFindsTopmost() {
        val s = state()
        val hit = s.hitTest(Offset(50f, 170f), false)
        assertEquals("cardText", hit?.id)
        val emptyTopFrame = s.hitTest(Offset(200f, 880f), false)
        assertNull(emptyTopFrame)
    }

    @Test
    fun duplicateCopyPaste() {
        val s = state()
        s.selection = setOf("card")
        s.duplicate()
        val copyId = s.selection.single()
        val c = s.nodeMap.getValue(copyId)
        assertEquals("f1", c.parentId)
        assertEquals(s.nodeMap.getValue("card").x + 16f, c.x)
        s.copy()
        s.paste()
        assertEquals(1, s.selection.size)
        assertTrue(s.selection.single() != copyId)
    }

    @Test
    fun reorderAndDelete() {
        val s = state()
        s.selection = setOf("bar")
        s.reorder(ZOrder.FRONT)
        val kids = s.nodes.filter { it.parentId == "f1" }
        assertEquals("bar", kids.last().id)
        s.deleteSelection()
        assertNull(s.nodeMap["bar"])
        s.undo()
        assertNotNull(s.nodeMap["bar"])
    }

    @Test
    fun rotateNode() {
        val s = state()
        s.selection = setOf("star")
        s.setRotation(45f)
        assertEquals(45f, s.nodeMap.getValue("star").rotation)
    }

    @Test
    fun penCreatesClosedPath() {
        val s = state()
        s.tool = Tool.PEN
        s.penAddPoint(Offset(1000f, 100f))
        s.penAddPoint(Offset(1100f, 100f))
        s.penAddPoint(Offset(1050f, 200f))
        s.closeEditedPath()
        val n = s.nodeMap.getValue(s.selection.single())
        assertEquals(NodeType.PATH, n.type)
        assertTrue(n.closed)
        assertEquals(100f, n.w)
        assertEquals(100f, n.h)
    }

    @Test
    fun newDocumentFromTemplate() {
        val d = createDocument("Тест", app.maket.model.DocTemplates.first { it.kind == app.maket.model.TemplateKind.TABLET }, 0L)
        assertEquals(1, d.pages.single().nodes.size)
        assertEquals(NodeType.FRAME, d.pages.single().nodes.single().type)
    }

    @Test
    fun shapeBuilderSplitsRectByLine() {
        val s = state()
        val rect = app.maket.model.Node("sbR", NodeType.RECT, "R", null, 2000f, 2000f, 200f, 100f, fills = listOf(app.maket.model.Fill(0xFF6750A4)))
        val line = app.maket.model.Node("sbL", NodeType.LINE, "L", null, 2100f, 1950f, 0f, 200f, points = listOf(app.maket.model.Pt(0f, 0f), app.maket.model.Pt(0f, 200f)))
        s.commit(s.nodes + rect + line)
        s.selection = setOf("sbR", "sbL")
        s.startShapeBuilderForTest()
        val sb = assertNotNull(s.shapeBuilder)
        assertEquals(2, sb.regions.size)
        s.shapeBuilderTapForTest(Offset(2050f, 2050f))
        s.shapeBuilderRemove()
        s.shapeBuilderApply()
        assertNull(s.nodeMap["sbR"])
        assertNull(s.nodeMap["sbL"])
        val made = s.selection.map { s.nodeMap.getValue(it) }
        assertEquals(1, made.size)
        assertEquals(NodeType.PATH, made[0].type)
        assertTrue(made[0].x > 2095f && made[0].w < 105f)
    }

    @Test
    fun editPathPoint() {
        val s = state()
        val p = app.maket.model.Node("pp", NodeType.PATH, "P", null, 100f, 100f, 100f, 100f, points = listOf(app.maket.model.Pt(0f, 0f), app.maket.model.Pt(100f, 100f)))
        s.commit(s.nodes + p)
        s.startPointEditing("pp")
        s.movePathPoint(1, Offset(300f, 150f), record = true)
        val n = s.nodeMap.getValue("pp")
        assertEquals(200f, n.w)
        assertEquals(50f, n.h)
    }

    @Test
    fun penClosesAndKeepsEditing() {
        val s = state()
        s.tool = Tool.PEN
        s.penAddPoint(Offset(3000f, 3000f))
        s.penAddPoint(Offset(3100f, 3000f))
        s.penAddPoint(Offset(3100f, 3100f))
        val id = assertNotNull(s.editingPathId)
        assertEquals(3, s.nodeMap.getValue(id).points.size)
        s.closeEditedPath()
        assertTrue(s.nodeMap.getValue(id).closed)
        assertEquals(id, s.editingPathId)
        s.movePathHandle(1, true, Offset(3150f, 2980f), record = true)
        val p = s.nodeMap.getValue(id).points[1]
        assertTrue(p.hasHandles)
        assertEquals(-p.ox, p.ix)
        s.finishPen()
        assertNull(s.editingPathId)
    }

    @Test
    fun squareMagnetOnResize() {
        val s = state()
        s.settings = app.maket.data.AppSettings(smartGuides = true, snapToPixels = true)
        val r = app.maket.model.Node("sq", NodeType.RECT, "R", null, 5000f, 5000f, 100f, 80f)
        s.commit(s.nodes + r)
        s.selection = setOf("sq")
        s.beginResize(Handle(false, 1, 1), Offset(5100f, 5080f))
        s.updateResize(Offset(5100f, 5097f), shift = false, alt = false)
        s.endResize()
        val n = s.nodeMap.getValue("sq")
        assertEquals(n.w, n.h)
    }

    @Test
    fun roundedUnionHasMoreSegments() {
        val s = state()
        val a = app.maket.model.Node("ua", NodeType.RECT, "A", null, 6000f, 6000f, 100f, 100f, fills = listOf(app.maket.model.Fill()))
        val b = app.maket.model.Node("ub", NodeType.RECT, "B", null, 6050f, 6050f, 100f, 100f, fills = listOf(app.maket.model.Fill()))
        s.commit(s.nodes + a + b)
        s.selection = setOf("ua", "ub")
        s.booleanOp(app.maket.model.BoolOp.UNION)
        val u = s.nodeMap.getValue(s.selection.single())
        val plain = u.outline().getBounds()
        val rounded = u.copy(cornerRadius = 10f).outline()
        val rb = rounded.getBounds()
        assertTrue(kotlin.math.abs(plain.width - rb.width) < 1f)
        assertTrue(u.sharpVertexIndices().size >= 8)
    }

    @Test
    fun everyLibraryComponentInserts() {
        val s = state()
        val before = s.nodes.size
        M3Library.forEach { item ->
            s.insertLibraryItem(item)
            val root = s.nodeMap.getValue(s.selection.single())
            assertTrue(root.w > 0f && root.h > 0f, item.key)
        }
        assertTrue(s.nodes.size > before + M3Library.size)
        // Saving a component and placing it again
        s.saveSelectionAsComponent()
        assertEquals(1, s.document.components.size)
        val count = s.nodes.size
        s.insertSavedComponent(s.document.components.single())
        assertTrue(s.nodes.size > count)
    }

    @Test
    fun effectsAreKeptAndLegacyShadowMigrates() {
        val n = app.maket.model.Node("e", NodeType.RECT, "E", null, shadow = app.maket.model.Shadow())
        assertEquals(1, n.allEffects().size)
        assertEquals(app.maket.model.EffectType.DROP_SHADOW, n.allEffects()[0].type)
        val m = n.copy(shadow = null, effects = listOf(app.maket.model.Effect(app.maket.model.EffectType.LAYER_BLUR, blur = 4f)))
        assertEquals(app.maket.model.EffectType.LAYER_BLUR, m.allEffects().single().type)
    }

    @Test
    fun groupsSelectFirstThenDigIn() {
        val s = state()
        val g = app.maket.model.Node("gg", NodeType.GROUP, "G", null)
        val a = app.maket.model.Node("ga", NodeType.RECT, "A", "gg", 7000f, 7000f, 100f, 100f, fills = listOf(app.maket.model.Fill()))
        val b = app.maket.model.Node("gb", NodeType.RECT, "B", "gg", 7200f, 7000f, 100f, 100f, fills = listOf(app.maket.model.Fill()))
        s.commit(s.nodes + g + a + b)
        val hit = s.hitTest(Offset(7050f, 7050f), false)!!
        assertEquals("gg", s.selectable(hit, false).id)
        s.selection = setOf("gg")
        assertTrue(s.tapAgain(Offset(7050f, 7050f), false))
        assertEquals(setOf("ga"), s.selection)
        // Inside the group now: the sibling is picked directly
        val hb = s.hitTest(Offset(7250f, 7050f), false)!!
        assertEquals("gb", s.selectable(hb, false).id)
    }

    @Test
    fun tapAgainPicksLayerBehind() {
        val s = state()
        val low = app.maket.model.Node("lo", NodeType.RECT, "Low", null, 8000f, 8000f, 100f, 100f, fills = listOf(app.maket.model.Fill()))
        val high = app.maket.model.Node("hi", NodeType.RECT, "High", null, 8020f, 8020f, 60f, 60f, fills = listOf(app.maket.model.Fill()))
        s.commit(s.nodes + low + high)
        s.selection = setOf("hi")
        assertTrue(s.tapAgain(Offset(8050f, 8050f), false))
        assertEquals(setOf("lo"), s.selection)
    }

    @Test
    fun maskAndConfigurableComponents() {
        val s = state()
        val m = app.maket.model.Node("mk", NodeType.ELLIPSE, "M", null, 9000f, 9000f, 100f, 100f, fills = listOf(app.maket.model.Fill()))
        val c = app.maket.model.Node("ct", NodeType.RECT, "C", null, 8950f, 8950f, 200f, 200f, fills = listOf(app.maket.model.Fill()))
        s.commit(s.nodes + m + c)
        s.selection = setOf("mk", "ct")
        s.useAsMask()
        val gid = s.selection.single()
        assertTrue(s.nodeMap.getValue("mk").isMask)
        assertEquals(gid, s.nodeMap.getValue("ct").parentId)
        // Configurable button: change size and style in place
        s.insertLibraryItem(M3Library.first { it.key == "btn-filled" })
        val root = s.selection.single()
        val before = s.nodeMap.getValue(root)
        s.setComponentProps(root, ParamButton, before.libProps + ("size" to "xl"), null)
        val after = s.nodeMap.getValue(root)
        assertEquals(root, after.id)
        assertTrue(after.h > before.h * 2f, "XL is much taller: ${before.h} → ${after.h}")
        ParamComponents.forEach { comp -> assertTrue(comp.build(Offset.Zero, comp.defaults).isNotEmpty(), comp.id) }
    }

    @Test
    fun equalSpacingSnapsBetweenNeighbours() {
        val s = state()
        s.settings = app.maket.data.AppSettings(smartGuides = true, snapToPixels = true)
        val a = app.maket.model.Node("a", NodeType.RECT, "A", null, 9000f, 9000f, 100f, 100f)
        val b = app.maket.model.Node("b", NodeType.RECT, "B", null, 9300f, 9000f, 100f, 100f)
        val c = app.maket.model.Node("c", NodeType.RECT, "C", null, 9140f, 9030f, 100f, 40f)
        s.commit(s.nodes + a + b + c)
        s.selection = setOf("c")
        s.beginMove(Offset(9150f, 9050f))
        s.updateMove(Offset(9163f, 9050f), shift = false)
        assertTrue(s.guides.any { it.kind == 1 && it.label == "50" }, "gap markers: ${s.guides}")
        s.endMove(Offset(9163f, 9050f))
        assertEquals(9150f, s.nodeMap.getValue("c").x)
    }

    @Test
    fun flipMirrorsCornersAndText() {
        val s = state()
        val r = app.maket.model.Node("r", NodeType.RECT, "R", null, 9000f, 9000f, 100f, 100f, cornerRadii = listOf(1f, 2f, 3f, 4f))
        val t = app.maket.model.Node("t", NodeType.TEXT, "T", null, 9200f, 9000f, 50f, 20f, text = "Hi")
        s.commit(s.nodes + r + t)
        s.selection = setOf("r")
        s.flip(true)
        assertEquals(listOf(2f, 1f, 4f, 3f), s.nodeMap.getValue("r").cornerRadii)
        s.flip(false)
        assertEquals(listOf(3f, 4f, 1f, 2f), s.nodeMap.getValue("r").cornerRadii)
        s.selection = setOf("t")
        s.flip(true)
        assertTrue(s.nodeMap.getValue("t").flipX)
    }

    @Test
    fun movingSeveralKeepsThemSideBySide() {
        val s = state()
        val f = app.maket.model.Node("f", NodeType.FRAME, "F", null, 9000f, 9000f, 600f, 400f)
        val a = app.maket.model.Node("a", NodeType.FRAME, "A", "f", 9020f, 9020f, 100f, 50f)
        val b = app.maket.model.Node("b", NodeType.FRAME, "B", "f", 9200f, 9020f, 100f, 50f)
        s.commit(s.nodes + f + a + b)
        s.selection = setOf("a", "b")
        s.beginMove(Offset(9050f, 9040f))
        s.updateMove(Offset(9070f, 9100f), shift = false)
        s.endMove(Offset(9070f, 9100f))
        assertEquals("f", s.nodeMap.getValue("a").parentId)
        assertEquals("f", s.nodeMap.getValue("b").parentId)
    }

    @Test
    fun tidyUpMakesEvenRow() {
        val s = state()
        val a = app.maket.model.Node("a", NodeType.RECT, "A", null, 9000f, 9000f, 100f, 50f)
        val b = app.maket.model.Node("b", NodeType.RECT, "B", null, 9130f, 9010f, 100f, 50f)
        val c = app.maket.model.Node("c", NodeType.RECT, "C", null, 9250f, 9005f, 100f, 50f)
        s.commit(s.nodes + a + b + c)
        s.selection = setOf("a", "b", "c")
        s.tidyUp()
        val m = s.nodeMap
        assertEquals(m.getValue("b").x - (m.getValue("a").x + 100f), m.getValue("c").x - (m.getValue("b").x + 100f))
        assertEquals(m.getValue("a").y, m.getValue("c").y)
    }

    @Test
    fun importsFigmaSvg() {
        val svg = """<svg width="200" height="120" viewBox="0 0 200 120" fill="none" xmlns="http://www.w3.org/2000/svg">
<g clip-path="url(#clip0_1_2)">
<rect width="200" height="120" fill="white"/>
<g filter="url(#filter0_d_1_2)">
<rect x="20" y="20" width="80" height="40" rx="12" fill="url(#paint0_linear_1_2)"/>
</g>
<circle cx="150" cy="60" r="20" fill="#6750A4" stroke="black" stroke-width="2"/>
<path d="M10 100 A 10 10 0 0 1 30 100 L 40 110 Z" fill="#FF0000" fill-rule="evenodd"/>
<text fill="#1D1B20" style="white-space: pre" font-family="Roboto" font-size="14" font-weight="bold"><tspan x="20" y="90">Hello</tspan></text>
<g transform="rotate(45 170 20)"><rect x="160" y="10" width="20" height="20" fill="red"/></g>
</g>
<defs>
<filter id="filter0_d_1_2" x="16" y="20" width="88" height="48" filterUnits="userSpaceOnUse" color-interpolation-filters="sRGB">
<feFlood flood-opacity="0" result="BackgroundImageFix"/>
<feColorMatrix in="SourceAlpha" type="matrix" values="0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 127 0" result="hardAlpha"/>
<feOffset dy="4"/>
<feGaussianBlur stdDeviation="2"/>
<feColorMatrix type="matrix" values="0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0.25 0"/>
<feBlend mode="normal" in2="BackgroundImageFix" result="effect1_dropShadow_1_2"/>
</filter>
<linearGradient id="paint0_linear_1_2" x1="20" y1="40" x2="100" y2="40" gradientUnits="userSpaceOnUse">
<stop stop-color="#FF8A65"/><stop offset="1" stop-color="#BA68C8"/>
</linearGradient>
<clipPath id="clip0_1_2"><rect width="200" height="120" fill="white"/></clipPath>
</defs>
</svg>"""
        val r = app.maket.editor.importSvg(svg, "Test")
        assertTrue(r != null)
        val nodes = r!!.nodes
        val root = nodes.first()
        assertEquals(NodeType.FRAME, root.type)
        assertEquals(200f, root.w)
        // Figma's frame wrapper folds into one frame with a white fill
        val frame = nodes.first { it.parentId == root.id }
        assertEquals(NodeType.FRAME, frame.type)
        assertEquals(0xFFFFFFFFL, frame.fills.single().color)
        val card = nodes.first { it.type == NodeType.RECT && it.w == 80f }
        assertEquals(12f, card.cornerRadius)
        assertEquals(app.maket.model.FillType.LINEAR, card.fills.single().type)
        val group = nodes.first { it.id == card.parentId }
        assertEquals(4f, group.effects.single().y)
        assertEquals(4f, group.effects.single().blur)
        val circle = nodes.first { it.type == NodeType.ELLIPSE }
        assertEquals(130f, circle.x)
        assertEquals(2f, circle.strokes.single().width)
        val path = nodes.first { it.type == NodeType.PATH }
        assertTrue(path.evenOdd && path.segs.isNotEmpty())
        val text = nodes.first { it.type == NodeType.TEXT }
        assertEquals("Hello", text.text)
        assertEquals(700, text.fontWeight)
        val rotated = nodes.first { it.type == NodeType.RECT && kotlin.math.abs(it.w - 20f) < 0.1f }
        assertEquals(45f, rotated.rotation, 0.01f)
    }

    @Test
    fun flattenMakesOneVector() {
        val s = state()
        val a = app.maket.model.Node("a", NodeType.RECT, "A", null, 9000f, 9000f, 100f, 50f, fills = listOf(app.maket.model.Fill(0xFF6750A4)))
        val b = app.maket.model.Node("b", NodeType.ELLIPSE, "B", null, 9050f, 9020f, 60f, 60f, fills = listOf(app.maket.model.Fill(0xFF6750A4)))
        s.commit(s.nodes + a + b)
        s.selection = setOf("a", "b")
        s.flatten()
        val v = s.nodeMap.getValue(s.selection.single())
        assertEquals(NodeType.PATH, v.type)
        assertTrue(v.segs.isNotEmpty())
        assertTrue("a" !in s.nodeMap && "b" !in s.nodeMap)
        assertEquals(9000f, v.x, 0.5f)
        assertEquals(80f, v.h, 0.5f)
    }

    @Test
    fun outlineStrokeOnLine() {
        val s = state()
        val l = app.maket.model.Node("l", NodeType.PATH, "L", null, 9000f, 9000f, 100f, 0.01f,
            points = listOf(app.maket.model.Pt(0f, 0f), app.maket.model.Pt(100f, 0f)),
            strokes = listOf(app.maket.model.StrokeStyle(0xFF000000, 10f, cap = 0)))
        s.commit(s.nodes + l)
        s.selection = setOf("l")
        s.outlineStroke()
        val v = s.nodeMap.getValue(s.selection.single())
        assertEquals(NodeType.PATH, v.type)
        assertEquals(10f, v.h, 0.5f)
        assertEquals(0xFF000000L, v.fills.single().color)
    }

    @Test
    fun rotatedAutoLayoutKeepsItsShape() {
        val f = app.maket.model.Node("f", NodeType.FRAME, "F", null, 0f, 0f, 120f, 100f,
            layout = app.maket.model.AutoLayout(app.maket.model.LayoutDirection.VERTICAL, gap = 10f, paddingH = 10f, paddingV = 10f))
        val a = app.maket.model.Node("a", NodeType.RECT, "A", "f", 10f, 10f, 100f, 35f)
        val b = app.maket.model.Node("b", NodeType.RECT, "B", "f", 10f, 55f, 100f, 35f)
        val turned = listOf(f, a, b).rotateSubtree(setOf("f", "a", "b"), androidx.compose.ui.geometry.Offset(60f, 50f), 37f)
        val again = turned.applyAutoLayout()
        turned.zip(again).forEach { (x, y) ->
            assertEquals(x.x, y.x, 0.05f); assertEquals(x.y, y.y, 0.05f); assertEquals(x.rotation, y.rotation, 0.05f)
        }
    }

    @Test
    fun componentResizesLikeFigma() {
        val s = state()
        s.insertLibraryItem(app.maket.editor.M3Library.first { it.key == "m3e-fab-menu" })
        val rootId = s.selection.single()
        val before = s.nodeMap
        val root = before.getValue(rootId)
        val ids = s.nodes.descendantIds(rootId)
        val texts0 = ids.mapNotNull { before[it] }.filter { it.type == NodeType.TEXT }
        s.beginResize(app.maket.editor.Handle(false, 1, 1), Offset(root.x + root.w, root.y + root.h))
        s.updateResize(Offset(root.x + root.w * 2f, root.y + root.h * 2f), shift = false, alt = false)
        s.endResize()
        val after = s.nodeMap
        assertEquals(root.w * 2f, after.getValue(rootId).w, root.w * 0.05f)
        // Type never zooms with an instance resize
        texts0.forEach { t -> assertEquals(t.fontSize, after.getValue(t.id).fontSize, 0.01f) }
        // Changing a setting keeps the size
        app.maket.editor.componentFor(after.getValue(rootId).libKey)?.let { comp ->
            s.setComponentProps(rootId, comp, after.getValue(rootId).libProps, null)
            assertEquals(root.w * 2f, s.nodeMap.getValue(rootId).w, root.w * 0.05f)
        }
    }

    @Test
    fun rectBecomesEditablePoints() {
        val s = state()
        val r = app.maket.model.Node("r", NodeType.RECT, "R", null, 9000f, 9000f, 100f, 60f, cornerRadius = 12f)
        s.commit(s.nodes + r)
        s.selection = setOf("r")
        s.startPointEditing("r")
        val v = s.nodeMap.getValue("r")
        assertEquals(NodeType.PATH, v.type)
        assertTrue(v.closed && v.points.size >= 8, "points: ${v.points.size}")
        assertEquals(100f, v.w, 0.5f)
    }

    @Test
    fun constraintsFollowFrame() {
        val s = state()
        val f = app.maket.model.Node("f", NodeType.FRAME, "F", null, 9000f, 9000f, 200f, 200f)
        val a = app.maket.model.Node("a", NodeType.RECT, "A", "f", 9150f, 9010f, 40f, 40f, constraintH = 1)
        val b = app.maket.model.Node("b", NodeType.RECT, "B", "f", 9010f, 9100f, 180f, 20f, constraintH = 2)
        s.commit(s.nodes + f + a + b)
        s.selection = setOf("f")
        s.setGeometry(w = 300f)
        assertEquals(9250f, s.nodeMap.getValue("a").x, 0.01f)
        assertEquals(280f, s.nodeMap.getValue("b").w, 0.01f)
    }

    @Test
    fun componentStretchesWithoutBreaking() {
        val s = state()
        s.insertLibraryItem(app.maket.editor.M3Library.first { it.key == "m3e-fab-menu" })
        val rootId = s.selection.single()
        val before = s.nodeMap
        val root = before.getValue(rootId)
        val ids = s.nodes.descendantIds(rootId)
        val shapes0 = ids.mapNotNull { before[it] }.filter { it.type == NodeType.RECT || it.type == NodeType.FRAME }
        val texts0 = ids.mapNotNull { before[it] }.filter { it.type == NodeType.TEXT }
        // Twice as wide, same height
        s.beginResize(app.maket.editor.Handle(false, 1, 0), Offset(root.x + root.w, root.y + root.h / 2f))
        s.updateResize(Offset(root.x + root.w * 2f, root.y + root.h / 2f), shift = false, alt = false)
        s.endResize()
        val after = s.nodeMap
        val r = after.getValue(rootId)
        assertEquals(root.w * 2f, r.w, root.w * 0.05f)
        assertEquals(root.h, r.h, root.h * 0.05f)
        shapes0.forEach { a -> assertEquals(a.cornerRadius, after.getValue(a.id).cornerRadius, 0.01f) }
        texts0.forEach { t ->
            val t1 = after.getValue(t.id)
            assertEquals(t.fontSize, t1.fontSize, 0.01f)
            assertEquals(t.h, t1.h, 1f)
            // Still inside the component
            assertTrue(t1.x >= r.x - 0.5f && t1.x + t1.w <= r.x + r.w + 0.5f, "text ${t1.x}..${t1.x + t1.w} in ${r.x}..${r.x + r.w}")
        }
    }

    @Test
    fun skewTurnsShapesIntoSkewedVectors() {
        val s = state()
        val r = app.maket.model.Node("r", NodeType.RECT, "R", null, 9000f, 9000f, 100f, 100f, fills = listOf(app.maket.model.Fill(0xFF6750A4)))
        s.commit(s.nodes + r)
        s.selection = setOf("r")
        val ses = s.distortSession()
        ses.skewX = 45f
        s.applyDistort(ses)
        val v = s.nodeMap.getValue("r")
        assertEquals(NodeType.PATH, v.type)
        assertEquals(200f, v.w, 1f)
        // Back to zero restores the box
        ses.skewX = 0f
        s.applyDistort(ses)
        assertEquals(100f, s.nodeMap.getValue("r").w, 1f)
    }

    @Test
    fun devModeWritesResponsiveHtml() {
        val s = state()
        val f = app.maket.model.Node("f", NodeType.FRAME, "Screen", null, 9000f, 9000f, 400f, 300f, fills = listOf(app.maket.model.Fill(0xFFFFFFFF)))
        val col = app.maket.model.Node("c", NodeType.FRAME, "Col", "f", 9010f, 9010f, 200f, 100f,
            layout = app.maket.model.AutoLayout(app.maket.model.LayoutDirection.VERTICAL, gap = 12f))
        val t = app.maket.model.Node("t", NodeType.TEXT, "T", "c", 9020f, 9020f, 50f, 20f, text = "Hi <b>")
        s.commit(s.nodes + f + col + t)
        val html = s.htmlFor("f", adaptive = true)
        assertTrue("display: flex" in html && "gap: 12px" in html, html)
        assertTrue("Hi &lt;b&gt;" in html)
        assertTrue("left: 2.5%" in html, html)
    }

    @Test
    fun codeEditorTypesSmartly() {
        fun tv(t: String, at: Int) = androidx.compose.ui.text.input.TextFieldValue(t, androidx.compose.ui.text.TextRange(at))
        // Closing tag added after ">"
        val a = smartEdit(tv("<div", 4), tv("<div>", 5), html = true)
        assertEquals("<div></div>", a.text); assertEquals(5, a.selection.start)
        // No closing tag for void elements
        assertEquals("<img>", smartEdit(tv("<img", 4), tv("<img>", 5), html = true).text)
        // Enter between tags: indented line, closing tag on its own line
        val b = smartEdit(tv("  <div></div>", 7), tv("  <div>\n</div>", 8), html = true)
        assertEquals("  <div>\n    \n  </div>", b.text); assertEquals(12, b.selection.start)
        // Enter after "{" in CSS
        val c = smartEdit(tv("a {}", 3), tv("a {\n}", 4), html = false)
        assertEquals("a {\n  \n}", c.text)
        // Indent / outdent several lines
        val sel = androidx.compose.ui.text.input.TextFieldValue("x\ny", androidx.compose.ui.text.TextRange(0, 3))
        val ind = indentLines(sel, out = false)
        assertEquals("  x\n  y", ind.text)
        assertEquals("x\ny", indentLines(ind, out = true).text)
        // Snippet with cursor marker keeps indentation
        val sn = insertText(tv("  ", 2), "<p>|</p>\n<i></i>")
        assertEquals("  <p></p>\n  <i></i>", sn.text); assertEquals(5, sn.selection.start)
        assertEquals("sign-in-button", cssClassName("Sign in button"))
        assertEquals("knopka", cssClassName("Кнопка"))
        assertEquals(2, countMatches("Div x div", "div"))
    }

    @Test
    fun cssEditsApplyToLayer() {
        val s = state()
        val r = app.maket.model.Node("r", NodeType.RECT, "Box", null, 0f, 0f, 100f, 50f, fills = listOf(app.maket.model.Fill(0xFFFF0000)))
        s.commit(s.nodes + r)
        val css = r.cssSnippet().replace("width: 100px", "width: 160px").replace("#FF0000", "#00FF00") + "\nborder-radius: 12px;\ncursor: pointer;"
        val res = s.applyCss("r", css)
        val n = s.nodeMap.getValue("r")
        assertEquals(160f, n.w, 0.5f)
        assertEquals(0xFF00FF00, n.fills.last().color)
        assertEquals(12f, n.cornerRadius, 0.01f)
        assertTrue("cursor" in res.ignored, res.ignored.toString())
    }

    @Test
    fun handEditedPageIsKept() {
        val s = state()
        val f = app.maket.model.Node("f", NodeType.FRAME, "Screen", null, 0f, 0f, 400f, 300f)
        s.commit(s.nodes + f)
        assertTrue("class=\"screen\"" in s.pageSource("f"), s.pageSource("f"))
        s.setPageSource("f", "<html><head><meta name=\"viewport\" content=\"x\"></head><body>Mine</body></html>")
        assertTrue(s.pageEdited("f"))
        assertTrue("width=360" in s.pageHtml("f", 360))
        s.setPageSource("f", null)
        assertTrue(!s.pageEdited("f"))
    }

    @Test
    fun bulkRenameAndSwapFillStroke() {
        val s = state()
        val a = app.maket.model.Node("a", NodeType.RECT, "x", null, 100f, 0f, 10f, 10f, fills = listOf(app.maket.model.Fill(0xFFFF0000)))
        val b = app.maket.model.Node("b", NodeType.RECT, "y", null, 0f, 0f, 10f, 10f, strokes = listOf(app.maket.model.StrokeStyle(color = 0xFF00FF00, width = 3f)))
        s.commit(s.nodes + a + b)
        s.selection = setOf("a", "b")
        s.renameSelection("Card #")
        assertEquals("Card 1", s.nodeMap.getValue("b").name)
        assertEquals("Card 2", s.nodeMap.getValue("a").name)
        s.swapFillAndStroke()
        val na = s.nodeMap.getValue("a")
        val nb = s.nodeMap.getValue("b")
        assertTrue(na.fills.isEmpty()); assertEquals(0xFFFF0000, na.strokes.single().color)
        assertEquals(0xFF00FF00, nb.fills.single().color); assertTrue(nb.strokes.isEmpty())
    }

    @Test
    fun fixedSizeLayersOnlyMoveWhenGroupScales() {
        val g = app.maket.model.Node("g", NodeType.GROUP, "G", null, 0f, 0f, 200f, 100f)
        val bar = app.maket.model.Node("bar", NodeType.RECT, "Bar", "g", 0f, 40f, 200f, 20f)
        val dot = app.maket.model.Node("dot", NodeType.ELLIPSE, "Dot", "g", 90f, 40f, 20f, 20f, fixedSize = true)
        val list = listOf(g, bar, dot).scaleKeepingFixed(setOf("g", "bar", "dot"), androidx.compose.ui.geometry.Rect(0f, 0f, 200f, 100f), androidx.compose.ui.geometry.Rect(0f, 0f, 400f, 100f))
        val b = list.first { it.id == "bar" }
        val d = list.first { it.id == "dot" }
        assertEquals(400f, b.w, 0.01f)
        assertEquals(20f, d.w, 0.01f)
        assertEquals(200f, d.x + d.w / 2f, 0.01f) // centre follows the group
    }

    @Test
    fun presetPackRoundTrip() {
        val look = app.maket.model.Node("look", NodeType.RECT, "L", null, 0f, 0f, 10f, 10f, fills = listOf(app.maket.model.Fill(0xFF6750A4)), cornerRadius = 12f)
        val pack = app.maket.editor.PresetPack(name = "Mine", styles = listOf(app.maket.model.SavedStyle("1", "Card", look)), palettes = listOf(app.maket.editor.UserPalette("P", listOf(0xFF000000, 0xFFFFFFFF))))
        val code = pack.toCode()
        assertTrue(code.length < 300, "code is short: ${code.length}")
        val fromCode = app.maket.editor.parsePresetPack("Hey, take this: " + code + " enjoy")!!
        assertEquals("Card", fromCode.styles.single().name)
        assertEquals(look.fills, fromCode.styles.single().look.fills)
        assertEquals(12f, fromCode.styles.single().look.cornerRadius)
        assertEquals(pack.palettes, fromCode.palettes)
        assertEquals(fromCode, app.maket.editor.parsePresetPack(pack.toJson()))
        assertEquals(null, app.maket.editor.parsePresetPack("hello"))
    }

    @Test
    fun updatesReadGithubReleases() {
        assertTrue(app.maket.data.Updates.isNewer("1.10.0", "1.9.3"))
        assertTrue(!app.maket.data.Updates.isNewer("1.5.0", "1.5.0"))
        val body = "- **Share presets** with [friends](https://x)\n- Fixed bugs\n\n| Download | |\n|---|---|"
        val json = """{"tag_name":"v1.6.0","html_url":"https://github.com/x/y/releases/tag/v1.6.0","body":${kotlinx.serialization.json.JsonPrimitive(body)},"assets":[{"name":"noderaft.apk","size":1048576,"browser_download_url":"https://x/noderaft.apk"}]}"""
        val u = app.maket.data.Updates.parse(json)!!
        assertEquals("1.6.0", u.version)
        assertEquals(listOf("Share presets with friends", "Fixed bugs"), u.notes)
        assertEquals("https://x/noderaft.apk", u.apkUrl)
        assertEquals(null, app.maket.data.Updates.parse("""{"tag_name":"build-77","assets":[]}"""))
    }
}
