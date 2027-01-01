// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import app.maket.editor.*
import app.maket.figma.FigmaFile
import app.maket.figma.FigmaRead
import app.maket.figma.FigmaWrite
import app.maket.model.*
import kotlinx.coroutines.runBlocking
import kotlin.random.Random
import kotlin.test.Test

/** Hands that do anything in any order: nothing falls over, every step can be undone and done again, the design stays whole. */
class MonkeyTest {
    class Found(val seed: Int, val step: Int, val what: String, val trail: List<String>, val why: Throwable? = null)

    @Test
    fun anythingInAnyOrder() { for (seed in 1..14) run(seed, 130)?.let { kotlin.test.fail("seed ${it.seed}, step ${it.step}: ${it.what} after ${it.trail} ${it.why?.stackTraceToString().orEmpty().take(900)}") } }

    /** The same with a timeline open: what is seen is a moment of it, and what is done goes to the keys or to the design. */
    @Test
    fun anythingInMotion() { for (seed in 1..14) run(seed + 400, 130, motion = true)?.let { kotlin.test.fail("seed ${it.seed}, step ${it.step}: ${it.what} after ${it.trail} ${it.why?.stackTraceToString().orEmpty().take(1800)}") }; kotlin.test.assertTrue(inMotion > 400 && withKeys > 200, "$inMotion, $withKeys") }

    /** Pages whose layers count from one each: every layer gets a number of its own, and what points at them follows. */
    @Test
    fun everyLayerHasItsNumber() {
        val d = Example.document(1L).withOwnIds(); val all = d.pages.flatMap { it.nodes }
        kotlin.test.assertEquals(all.size, all.map { it.id }.toSet().size)
        for (p in d.pages) { val ids = p.nodes.map { it.id }.toSet(); kotlin.test.assertTrue(p.nodes.all { (it.parentId == null || it.parentId in ids) && it.allInteractions.all { r -> r.target == null || r.target in ids } } && p.flows.all { it.frameId in ids }) }
    }

    /** SVG keeps the lines of a text, its styled words and a stroke inside; an HTML row keeps its middle and what stands freely in it. */
    @Test
    fun codeSaysWhatIsSeen() {
        val t = Node("t", NodeType.TEXT, "T", "f", 0f, 0f, 120f, 60f, text = "One two three four five six seven", fontSize = 20f, autoWidth = false, spans = listOf(TextSpan(0, 3, weight = 700)), fills = listOf(Fill(0xFF000000)))
        val row = Node("f", NodeType.FRAME, "Row", null, 0f, 0f, 400f, 100f, layout = AutoLayout(LayoutDirection.HORIZONTAL, hug = false, justify = LayoutAlign.CENTER), strokes = listOf(StrokeStyle(0xFF112233, 4f, align = 1)))
        val free = Node("a", NodeType.RECT, "Free", "f", 300f, 10f, 20f, 20f, absolute = true, fills = listOf(Fill(0xFFFF0000)))
        val s = EditorState(Document("d", "D", listOf(Page("p", "P", listOf(row, t, free))))); s.measurer = measurerApart()
        val svg = renderSvg(listOf(row), s.document, s.nodes)!!.decodeToString()
        kotlin.test.assertTrue(Regex("<tspan x=").findAll(svg).count() >= 3 && "font-weight=\"700\">One<" in svg && "x=\"2\" y=\"2\" width=\"396\"" in svg, svg)
        val html = s.htmlFor("f", false); kotlin.test.assertTrue("justify-content: center" in html && Regex("\\.free \\{ position: absolute; left: 300px").containsMatchIn(html), html)
    }

    companion object {
        private fun Document.plain() = copy(updatedAt = 0)
        /** Steps made with a timeline open, and with something moving on the page. */
        var inMotion = 0; var withKeys = 0
        /** What is wrong with a design, or null. */
        fun ill(d: Document): String? {
            if (d.pages.isEmpty()) return "no pages"
            for (p in d.pages) {
                val by = HashMap<String, Node>()
                for (n in p.nodes) { if (by.put(n.id, n) != null) return "two layers ${n.name} ${n.id}";}
                for (n in p.nodes) {
                    if (n.parentId != null && n.parentId !in by) return "${n.name}: its frame is gone"
                    var up = n.parentId; var k = 0; while (up != null) { if (k++ > 500) return "${n.name}: is in itself"; up = by[up]?.parentId }
                    if ((listOf(n.x, n.y, n.w, n.h, n.rotation, n.opacity, n.fontSize, n.cornerRadius) + n.points.flatMap { listOf(it.x, it.y) }).any { !it.isFinite() }) return "${n.name}: ${n.x} ${n.y} ${n.w} ${n.h} ${n.rotation}"
                    if (n.w < 0f || n.h < 0f) return "${n.name}: size ${n.w} × ${n.h}"
                    if (n.type == NodeType.GROUP && p.nodes.none { it.parentId == n.id }) return "${n.name}: a group with nothing in it"
                }
            }
            return null
        }

        fun run(seed: Int, steps: Int, heavy: Boolean = true, motion: Boolean = false): Found? {
            val r = Random(seed); val trail = ArrayList<String>()
            val start = if (seed % 3 == 0) Samples.doc() else if (seed % 3 == 1) Example.document(1L) else Document("m", "M", listOf(Page("p1", "One")))
            val s = EditorState(start); s.measurer = measurerApart(); s.canvasSize = Size(1000f, 800f); s.quiet = true
            fun pt() = Offset(r.nextInt(-200, 1400).toFloat(), r.nextInt(-200, 1400).toFloat())
            fun any() = s.nodes.randomOrNull(r)
            fun f(a: Int, b: Int) = r.nextInt(a, b).toFloat()
            val all = M3Library + IosLibrary + OneUiLibrary
            val plain: List<Pair<String, () -> Unit>> = listOf(
                "pick" to { any()?.let { s.selection = setOf(it.id) } }, "pick more" to { s.selection = List(r.nextInt(1, 6)) { any()?.id }.filterNotNull().toSet() }, "pick more2" to { s.selection = s.nodes.filter { it.parentId == null }.shuffled(r).take(3).map { it.id }.toSet() },
                "all" to { s.selectAll() }, "none" to { s.clearSelection() }, "children" to { s.selectChildren() }, "parent" to { s.selectParent() }, "inverse" to { s.selectInverse() },
                "create" to { val t = Tool.entries.random(r); val p = pt(); s.beginCreate(p, t); s.updateCreate(p + Offset(f(-300, 300), f(-300, 300)), r.nextBoolean(), r.nextBoolean()); s.endCreate(); s.finishTextEditing() },
                "create at" to { s.createAt(pt(), Tool.entries.random(r)); s.finishTextEditing() },
                "text" to { s.createText(pt()); s.updateEditingText(listOf("", "Привет", "a\nb c", "🙂 emoji", " ").random(r)); s.finishTextEditing() }, "add text" to { s.addText("Слова и слова ".repeat(r.nextInt(1, 6))) },
                "edit text" to { s.nodes.filter { it.type == NodeType.TEXT }.randomOrNull(r)?.let { s.startTextEditing(it.id); s.updateEditingText(listOf("", "Другой текст", "x").random(r)); s.finishTextEditing() } },
                "delete" to { if (r.nextInt(3) == 0) s.deleteSelection() }, "duplicate" to { if (s.nodes.size < 700) s.duplicate() }, "duplicate in place" to { if (s.nodes.size < 700) s.duplicateInPlace() },
                "copy" to { s.copy() }, "cut" to { s.cut() }, "paste" to { if (s.nodes.size < 700) s.paste() }, "paste at" to { if (s.nodes.size < 700) s.pasteAt(pt()) }, "paste replace" to { s.pasteReplace() }, "paste in place" to { if (s.nodes.size < 700) s.pasteInPlace() },
                "copy style" to { s.copyStyle() }, "paste style" to { s.pasteStyle() }, "group" to { s.group() }, "ungroup" to { s.ungroup() }, "wrap" to { s.wrapInFrame() }, "mask" to { s.useAsMask() },
                "scrollable" to { s.makeScrollable() }, "order" to { s.reorder(ZOrder.entries.random(r)) }, "align" to { s.align(AlignOp.entries.random(r)) }, "tidy" to { s.tidyUp() }, "distribute" to { s.distribute(r.nextBoolean()) }, "flip" to { s.flip(r.nextBoolean()) },
                "nudge" to { s.nudge(f(-50, 50), f(-50, 50)) }, "visible" to { s.toggleVisible() }, "locked" to { s.toggleLocked() }, "show all" to { s.showAllLayers() }, "unlock all" to { s.unlockAllLayers() }, "rename" to { any()?.let { s.rename(it.id, "Имя ${r.nextInt(9)}") } }, "rename many" to { s.renameSelection("L {n}") },
                "fixed" to { s.toggleFixedSize() }, "swap paint" to { s.swapFillAndStroke() }, "layout on" to { s.addAutoLayout() }, "layout" to { s.setAutoLayout(r.nextBoolean()) },
                "bool" to { s.booleanOp(BoolOp.entries.random(r)) }, "geometry" to { s.setGeometry(if (r.nextBoolean()) f(-100, 900) else null, if (r.nextBoolean()) f(-100, 900) else null, if (r.nextBoolean()) f(0, 500) else null, if (r.nextBoolean()) f(0, 500) else null) },
                "rotate" to { s.setRotation(f(-360, 360)) }, "layer" to { val a = any(); val b = any(); if (a != null && b != null && a.id != b.id) s.moveLayer(a.id, b.id, r.nextBoolean()) }, "into" to { val a = any(); val b = s.nodes.filter { it.type == NodeType.FRAME }.randomOrNull(r); if (a != null && b != null) s.moveIntoContainer(a.id, b.id) },
                "add page" to { if (s.document.pages.size < 6) s.addPage() }, "page" to { s.selectPage(s.document.pages.random(r).id) }, "copy page" to { if (s.document.pages.size < 6) s.duplicatePage(s.document.pages.random(r).id) }, "delete page" to { if (r.nextInt(3) == 0) s.deletePage(s.document.pages.random(r).id) }, "to page" to { s.moveToPage(s.document.pages.random(r).id) },
                "drag" to { any()?.let { n -> if (n.id !in s.selection) s.selection = setOf(n.id); val p = Offset(n.x + n.w / 2, n.y + n.h / 2); s.beginMove(p); if (r.nextInt(4) == 0) s.copyWhileMoving(); val q = pt(); s.updateMove((p + q) / 2f, false); s.updateMove(q, r.nextBoolean()); if (r.nextInt(6) == 0) s.cancelGesture() else s.endMove(q) } },
                "resize" to { if (s.selection.isNotEmpty()) { val p = pt(); s.beginResize(Handle(false, r.nextInt(-1, 2), listOf(-1, 1).random(r)), p); s.updateResize(p + Offset(f(-400, 400), f(-400, 400)), r.nextBoolean(), r.nextBoolean()); if (r.nextInt(6) == 0) s.cancelGesture() else s.endResize() } },
                "turn" to { if (s.selection.isNotEmpty()) { val p = pt(); s.beginRotate(p); s.updateRotate(pt(), r.nextBoolean()); s.endRotate() } },
                "marquee" to { s.beginMarquee(pt(), r.nextBoolean()); s.updateMarquee(pt()); s.endMarquee() }, "pencil" to { s.beginPencil(pt()); repeat(r.nextInt(0, 12)) { s.updatePencil(pt()) }; s.endPencil() },
                "component" to { s.createComponent() }, "variants" to { s.combineAsVariants() }, "variant" to { s.nodes.filter { it.isComponent || it.isComponentSet }.randomOrNull(r)?.let { s.addVariant(it.id) } },
                "instance" to { if (s.nodes.size < 700) s.mainComponents().randomOrNull(r)?.let { s.insertInstance(it.id) } }, "detach" to { s.nodes.filter { it.mainId != null }.randomOrNull(r)?.let { s.detachInstance(it.id) } }, "reset" to { s.nodes.filter { it.mainId != null }.randomOrNull(r)?.let { s.resetInstance(it.id) } },
                "library" to { if (s.nodes.size < 500) s.insertLibraryItem(all.random(r)) }, "live" to { s.addLiveCopy() }, "unroll" to { s.unrollLive() }, "vector" to { s.textToVector() }, "flatten" to { s.flatten() }, "outline" to { s.outlineStroke() },
                "variable" to { val v = s.addColorVar(0xFF000000L + r.nextInt(0xFFFFFF)); s.bindFillVar(0, v) }, "mode" to { if (s.document.varModes.size < 4) s.addVarMode() }, "delete variable" to { s.document.colorVars.randomOrNull(r)?.let { s.deleteVar(it.id) } },
                "variation" to { if (s.document.pages.size < 6) s.createVariation("Dark", VariationStart.entries.random(r)) }, "look" to { s.updateSelected { it.copy(cornerRadius = f(0, 60), opacity = r.nextFloat(), strokes = if (r.nextBoolean()) listOf(StrokeStyle(0xFF112233, f(0, 12))) else emptyList()) } },
                "fill w" to { s.updateSelected { it.copy(fillW = r.nextBoolean(), fillH = r.nextBoolean()) } }, "absolute" to { s.updateSelected { it.copy(absolute = r.nextBoolean()) } }, "points" to { any()?.let { s.startPointEditing(it.id); s.pickAllPoints(); s.movePathPoint(0, pt(), true); s.deletePathPoint(1); s.clearSelection() } },
                "interaction" to { any()?.let { s.addInteraction(it.id, s.topFrames().randomOrNull(r)?.id) } }, "css" to { any()?.let { s.applyCss(it.id, "width: ${r.nextInt(300)}px; border-radius: 8px; background: #ff0000") } }, "svg" to { s.importSvgText("<svg xmlns='http://www.w3.org/2000/svg' width='40' height='40'><path d='M0 0h40v40z' fill='red'/><circle cx='9' cy='9' r='5'/></svg>", "S") },
                "repeat" to { if (s.canRepeat() && s.nodes.size < 700) s.repeatLast() }, "undo" to { repeat(r.nextInt(1, 4)) { s.undo() } }, "redo" to { repeat(r.nextInt(1, 4)) { s.redo() } }, "step" to { val (l, _) = s.historyDocs(); s.goToStep(r.nextInt(l.size)) },
                "live props" to { s.setInteractions(s.nodes.randomOrNull(r)?.id ?: return@to, emptyList()) }, "out of frame" to { s.moveOutOfParent() }, "fit" to { s.fitToContent() }, "colors" to { s.selectionColors().randomOrNull(r)?.let { s.replaceSelectionColor(it.first, 0xFF00AA00) } },
            )
            val m = s.motion
            val moving: List<Pair<String, () -> Unit>> = listOf(
                "m enter" to { if (!m.on) m.enter() }, "m enter2" to { if (!m.on) m.enter() }, "m leave" to { if (r.nextInt(3) == 0) m.leave() }, "m seek" to { m.seek(f(0, 2500)) }, "m seek2" to { m.seek(f(0, 2500)) }, "m seek3" to { m.seek(f(0, 2500)) },
                "m record" to { m.recording = r.nextInt(4) != 0 }, "m follow" to { m.follow() }, "m pick" to { m.rows().randomOrNull(r)?.let { s.selection = setOf(it.id); m.follow() } },
                "m clip" to { val k = app.maket.motion.Looks.all.random(r); if (m.on) m.addClip(k, k.phases.random(r)) }, "m clip2" to { val k = app.maket.motion.Looks.all.random(r); if (m.on) m.addClip(k, k.phases.random(r)) },
                "m clip edit" to { m.clip?.let { c -> m.editClip(c) { it.copy(start = f(0, 1500), length = f(50, 2000), by = ClipBy.entries.random(r), order = ClipOrder.entries.random(r), overlap = r.nextFloat(), dir = r.nextInt(4), times = r.nextInt(1, 5)) } } },
                "m key" to { m.targets().randomOrNull(r)?.let { n -> m.toggleKey(listOf(n.id), app.maket.motion.MProps.idsFor(n).random(r)) } }, "m key2" to { m.targets().randomOrNull(r)?.let { n -> m.toggleKey(listOf(n.id), app.maket.motion.MProps.idsFor(n).random(r)) } },
                "m set" to { m.targets().randomOrNull(r)?.let { n -> val id = app.maket.motion.MProps.idsFor(n).random(r); m.set(listOf(n.id), id, "m-$id") { v -> v.copy(v = v.v.map { it * (0.5f + r.nextFloat()) + r.nextFloat() }) } } },
                "m keys" to { s.selectedNodes.randomOrNull(r)?.let { n -> s.restMap[n.id]?.motion?.tracks?.randomOrNull(r)?.let { t -> t.keys.randomOrNull(r)?.let { m.keys = setOf(KeyRef(n.id, t.prop, it.t)) } } } },
                "m move" to { if (m.keys.isNotEmpty()) { m.hold(m.keys.map { it.node }); m.moveKeys(f(-900, 900), r.nextInt(4) == 0) } }, "m layer" to { m.hold(s.selection); m.moveLayer(s.selection, f(-500, 500)) }, "m stretch" to { s.selection.firstOrNull()?.let { m.hold(listOf(it)); m.stretchLayer(it, f(0, 500), f(600, 2000)) } },
                "m ease" to { m.setEase(Ease(ProtoEasing.entries.filter { it != ProtoEasing.CUSTOM_BEZIER && it != ProtoEasing.CUSTOM_SPRING }.random(r), hold = r.nextInt(6) == 0)) }, "m delete" to { m.deleteKeys() }, "m copy" to { m.copy() }, "m paste" to { m.paste() },
                "m clear" to { if (r.nextInt(3) == 0 && m.targets().isNotEmpty()) m.clear(m.targets().map { it.id }) }, "m line" to { m.setLine { it.copy(length = f(200, 4000), loop = MotionLoop.entries.random(r), start = MotionStart.entries.random(r)) } },
                "m jump" to { m.jump(if (r.nextBoolean()) 1 else -1) }, "m step" to { m.step(if (r.nextBoolean()) 1 else -1, r.nextBoolean()) }, "m own" to { s.restMap[m.outer ?: return@to]?.let { m.openTimeline(it.id) } },
                "m play" to { if (m.on) { m.play(); repeat(r.nextInt(1, 30)) { m.tick(40f); m.playingNodes?.size }; m.stop() } },
            )
            val ops = if (motion) plain.filter { it.first !in setOf("page", "copy page", "delete page", "add page") || r.nextInt(3) == 0 } + moving + moving else plain
            for (i in 0 until steps) {
                val (name, op) = ops.random(r); trail += name
                val before = s.document
                try {
                    val undoes = s.canUndo; op()
                    ill(s.document)?.let { w -> val g = before.pages.flatMap { it.nodes }; val lost = s.nodes.filter { n -> n.parentId != null && s.nodes.none { it.id == n.parentId } }.map { n -> val p = g.firstOrNull { it.id == n.parentId }; "${n.type} ${n.name} part=${n.part} in ${p?.type} ${p?.name} main=${p?.mainId} comp=${p?.isComponent}" }; return Found(seed, i, "$w ${s.selectedNodes.map { it.type }} $lost", trail.takeLast(8)) }
                    if (s.document.pages.none { it.id == s.pageId }) return Found(seed, i, "page gone", trail.takeLast(8))
                    val ids = s.nodes.mapTo(HashSet()) { it.id }; if (!ids.containsAll(s.selection)) s.selection = s.selection.filterTo(HashSet()) { it in ids } // (nothing comes of it: only what is there counts as picked)
                    if (name !in setOf("undo", "redo", "step", "page")) {
                        val after = s.document.plain()
                        if (after != before.plain()) {
                            if (!s.canUndo) return Found(seed, i, "can't be undone", trail.takeLast(8))
                            val depth = s.historyDocs().second; var n = 0
                            while (s.canUndo && n < 4 && s.document.plain() != before.plain()) { s.undo(); n++ }
                            if (s.document.plain() != before.plain()) return Found(seed, i, "undo doesn't bring it back ($depth steps)", trail.takeLast(8))
                            repeat(n) { s.redo() }
                            if (s.document.plain() != after) return Found(seed, i, "redo differs", trail.takeLast(8))
                            if (n > 1 && name !in setOf("variable", "points")) return Found(seed, i, "takes $n undos", trail.takeLast(8))
                        }
                    }
                    if (motion && m.on) { inMotion++; withKeys += if (s.page.nodes.any { it.moves }) 1 else 0 }
                    if (motion && m.on) { ill(s.document.copy(pages = listOf(s.page.copy(nodes = s.nodes))))?.let { return Found(seed, i, "at ${m.time} ms: $it", trail.takeLast(8)) }; if (s.nodes.size != s.page.nodes.size) return Found(seed, i, "other layers are seen than there are", trail.takeLast(8)) }
                    if (heavy && i % 60 == 59) {
                        val d = s.document
                        if (app.maket.data.Repository.json.decodeFromString(Document.serializer(), app.maket.data.Repository.json.encodeToString(Document.serializer(), d)) != d) return Found(seed, i, "isn't the same after saving", trail.takeLast(8))
                        for (n in s.nodes) if (listOf(n.x, n.y, n.w, n.h).any { kotlin.math.abs(it) > 1e6f }) return Found(seed, i, "${n.name} has run away: ${n.x} ${n.y} ${n.w} ${n.h}", trail.takeLast(8))
                        renderPng(s.nodes.filter { it.parentId == null }.take(6), d, s.nodes, s.measurer!!, s.imageCache, 0.2f); renderSvg(s.nodes.filter { it.parentId == null }.take(6), d, s.nodes)
                        s.topFrames().firstOrNull()?.let { s.composeFor(it.id); s.htmlFor(it.id, true) }
                        val back = FigmaRead(FigmaFile.read(FigmaWrite(d).file(null))).document(); ill(back)?.let { return Found(seed, i, "from .fig: $it", trail.takeLast(8)) }
                    }
                } catch (e: Throwable) { return Found(seed, i, e.toString().take(300), trail.takeLast(8), e) }
            }
            return null
        }
    }
}
