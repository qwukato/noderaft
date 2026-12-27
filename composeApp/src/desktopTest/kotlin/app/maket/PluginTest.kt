// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.editor.EditorState
import app.maket.editor.measurerApart
import app.maket.model.Document
import app.maket.model.Fill
import app.maket.model.LayoutDirection
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.model.normalized
import app.maket.plugins.Plugin
import app.maket.plugins.PluginAround
import app.maket.plugins.PluginRun
import app.maket.plugins.PluginSamples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Plugins as Figma's are written, at work on designs of this app. */
class PluginTest {
    private val screen = Any()

    private class Done(val state: EditorState, val run: PluginRun) {
        val said get() = run.console.joinToString("\n") { it.text }
        fun named(n: String): Node = state.document.pages.flatMap { it.nodes }.first { it.name == n }
    }

    private fun plugin(code: String, html: String = "", manifest: String = "") = Plugin("test", mapOf("manifest.json" to manifest.ifEmpty { """{"name":"Test","api":"1.0.0","main":"code.js","ui":"ui.html"}""" }, "code.js" to code, "ui.html" to html))

    private fun begin(code: String, nodes: List<Node> = emptyList(), html: String = "", doc: Document? = null, set: (EditorState) -> Unit = {}): Done {
        val state = EditorState(doc ?: Document("d", "File", listOf(Page("p1", "Page 1", nodes), Page("p2", "Page 2"))))
        state.measurer = measurerApart()
        state.canvasSize = androidx.compose.ui.geometry.Size(1000f, 800f)
        set(state)
        val run = PluginRun(plugin(code, html), state, null, null, PluginAround(onScreen = { synchronized(screen) { it() } }, fonts = { false }))
        run.start()
        return Done(state, run)
    }

    private fun run(code: String, nodes: List<Node> = emptyList(), doc: Document? = null, fails: Boolean = false, set: (EditorState) -> Unit = {}): Done {
        val d = begin(code, nodes, doc = doc, set = set)
        val end = System.nanoTime() + 60_000_000_000L
        while (!d.run.over && System.nanoTime() < end) Thread.sleep(2)
        assertTrue(d.run.over, "it goes on and on")
        if (!fails) assertEquals(null, d.run.failed, d.said)
        return d
    }

    private fun rect(id: String, x: Float, y: Float, w: Float = 100f, h: Float = 50f, parent: String? = null) = Node(id, NodeType.RECT, id, parent, x, y, w, h, fills = listOf(Fill(0xFFFF0000)))

    @Test
    fun rectanglesOfFigmasFirstExample() {
        // The very code of Figma's own "make your first plugin"
        val d = run("""
            const numberOfRectangles = 5
            const nodes = [];
            for (let i = 0; i < numberOfRectangles; i++) {
              const rect = figma.createRectangle();
              rect.x = i * 150;
              rect.fills = [{ type: 'SOLID', color: { r: 1, g: 0.5, b: 0 } }];
              figma.currentPage.appendChild(rect);
              nodes.push(rect);
            }
            figma.currentPage.selection = nodes;
            figma.viewport.scrollAndZoomIntoView(nodes);
            figma.closePlugin();
        """)
        val n = d.state.page.nodes
        assertEquals(5, n.size); assertEquals(listOf(0f, 150f, 300f, 450f, 600f), n.map { it.x })
        assertEquals(0xFFFF8000L, n[0].fills.single().color); assertEquals(5, d.state.selection.size)
        d.state.undo(); assertEquals(0, d.state.page.nodes.size)
    }

    @Test
    fun autoLayoutAndTexts() {
        val d = run("""
            (async () => {
              await figma.loadFontAsync({ family: 'Inter', style: 'Bold' })
              const f = figma.createFrame()
              f.name = 'Card'; f.layoutMode = 'VERTICAL'; f.itemSpacing = 10; f.paddingLeft = f.paddingRight = 20; f.paddingTop = f.paddingBottom = 16
              const t = figma.createText(); t.fontName = { family: 'Inter', style: 'Bold' }; t.characters = 'Hello plugin'; t.fontSize = 24
              t.fills = [{ type: 'SOLID', color: { r: 0, g: 0, b: 1 } }]
              f.appendChild(t)
              const r = figma.createRectangle(); r.resize(200, 40); f.appendChild(r)
              console.log(JSON.stringify([f.width, f.height, t.x, t.y, r.x, r.y, t.width > 50, f.layoutSizingHorizontal]))
              r.layoutSizingHorizontal = 'FILL'
              f.layoutSizingHorizontal = 'FIXED'; f.resize(400, f.height)
              console.log(JSON.stringify([r.width, f.children.length, f.children[0] === t, t.name]))
              t.setRangeFills(0, 5, [{ type: 'SOLID', color: { r: 1, g: 0, b: 0 } }])
              console.log(t.fills === figma.mixed, JSON.stringify(t.getStyledTextSegments(['fills']).map(s => [s.characters, s.fills[0].color.r])))
              figma.closePlugin('Done')
            })()
        """)
        val t = d.named("Hello plugin")
        val lines = d.said.lines()
        assertEquals("[240,${(t.h + 40 + 10 + 32).let { if (it % 1f == 0f) it.toInt() else it }},20,16,20,${(16 + t.h + 10).let { if (it % 1f == 0f) it.toInt() else it }},true,\"HUG\"]", lines[lines.indexOfFirst { it.startsWith("[240") }.coerceAtLeast(0)], d.said)
        assertTrue("[360,2,true,\"Hello plugin\"]" in d.said, d.said)
        assertTrue("true [[\"Hello\",1],[\" plugin\",0]]" in d.said, d.said)
        val f = d.named("Card")
        assertEquals(LayoutDirection.VERTICAL, f.layout?.direction); assertEquals(400f, f.w); assertEquals(700, t.fontWeight); assertEquals(1, t.spans.size)
        assertEquals("Done", d.run.note?.text)
    }

    @Test
    fun whatIsThereIsReadAsFigmaSaysIt() {
        val nodes = listOf(
            Node("f", NodeType.FRAME, "Frame", null, 100f, 200f, 300f, 200f, fills = listOf(Fill(0x80FFFFFF)), cornerRadius = 12f),
            rect("a", 110f, 220f, parent = "f"),
            Node("t", NodeType.TEXT, "Title", "f", 120f, 300f, text = "Привет", fontWeight = 700, fontSize = 20f, fills = listOf(Fill(0xFF000000))),
            Node("g", NodeType.GROUP, "Group", "f", 200f, 250f, 60f, 60f), rect("b", 200f, 250f, 20f, 20f, "g"), rect("c", 240f, 290f, 20f, 20f, "g"),
        )
        val d = run("""
            const f = figma.currentPage.children[0], [a, t, g] = f.children
            console.log(JSON.stringify([f.type, f.x, f.y, a.x, a.y, a.width, t.type, t.characters, t.fontName.style, t.fontSize, g.type, g.x, g.children[1].x]))
            console.log(JSON.stringify([f.fills[0].opacity.toFixed(2), f.cornerRadius, a.fills[0].color, a.parent === f, a.absoluteTransform[0][2]]))
            console.log(figma.currentPage.findAll(n => n.type === 'RECTANGLE').map(n => n.name).join(), figma.currentPage.findOne(n => n.name === 'c').parent.name, f.findAllWithCriteria({ types: ['TEXT'] }).length)
            console.log('fills' in g, 'characters' in t, 'characters' in a, figma.getNodeById('b').id, figma.getNodeById('zz'))
            console.log(figma.root.children.map(p => p.name).join(), figma.currentPage.selection[0] === a)
            f.x += 50; g.x = 10
            console.log(a.absoluteBoundingBox.x, g.children[0].x)
            figma.closePlugin()
        """, nodes) { it.selection = setOf("a") }
        assertTrue("[\"FRAME\",100,200,10,20,100,\"TEXT\",\"Привет\",\"Bold\",20,\"GROUP\",100,140]" in d.said, d.said)
        assertTrue("[\"0.50\",12,{\"r\":1,\"g\":0,\"b\":0},true,110]" in d.said, d.said)
        assertTrue("a,b,c Group 1" in d.said && "false true false b null" in d.said && "Page 1,Page 2 true" in d.said && "160 10" in d.said, d.said)
        assertEquals(160f, d.named("a").x); assertEquals(160f, d.named("b").x); assertEquals(200f, d.named("c").x)
    }

    @Test
    fun turnedLayersComeBackWhereTheyWere() {
        val d = run("""
            const r = figma.createRectangle(); r.name = 'r'; r.x = 100; r.y = 100; r.resize(200, 100); r.rotation = 30
            const t = r.relativeTransform
            console.log(r.rotation, r.x, r.y, t[0][1].toFixed(3), t[1][0].toFixed(3))
            const f = figma.createFrame(); f.name = 'f'; f.x = 500; f.y = 50; f.resize(300, 300); f.rotation = -45; f.appendChild(r)
            console.log(r.x, r.y, r.rotation)
            const l = figma.createLine(); l.name = 'l'; l.resize(80, 0); l.x = 10; l.y = 20; l.rotation = -90
            console.log(l.width, l.height, l.rotation, l.type)
            figma.closePlugin()
        """)
        assertTrue("30 100 100 0.500 -0.500" in d.said, d.said); assertTrue("\n100 100 30" in d.said, d.said); assertTrue("80 0 -90 LINE" in d.said, d.said)
        val r = d.named("r"); assertEquals(15f, r.rotation, 0.01f); assertEquals(200f, r.w)
        val l = d.named("l"); assertEquals(10f, l.x, 0.01f); assertEquals(20f, l.y, 0.01f); assertEquals(80f, l.h, 0.01f)
    }

    @Test
    fun textsStandInTheirBoxes() {
        val d = run("""
            const t = figma.createText(); t.name = 't'; t.x = 10; t.y = 100; t.characters = 'Label'; t.resize(200, 80); t.textAlignVertical = 'BOTTOM'
            console.log(t.y, t.height, t.textAutoResize); t.y = 200; console.log(t.y, t.height); t.fontSize = 30; console.log(t.y, t.height)
            const g = figma.createFrame(); g.name = 'grid'; g.resize(320, 210); g.layoutMode = 'GRID'; g.gridRowCount = 2; g.gridColumnCount = 3; g.gridRowGap = 10; g.gridColumnGap = 10
            const c = []; for (let i = 0; i < 6; i++) { const r = figma.createRectangle(); g.appendChild(r); r.layoutSizingHorizontal = 'FILL'; r.layoutSizingVertical = 'FILL'; c.push(r) }
            console.log(c[4].x, c[4].y, c[4].width, c[4].height)
            figma.closePlugin()
        """)
        for (s in listOf("100 80 NONE", "\n200 80\n200 80", "110 110 100 100")) assertTrue(s in d.said, "$s\n---\n${d.said}")
        val t = d.named("t"); assertEquals(280f, t.y + t.h, 0.01f)
    }

    @Test
    fun componentsAndInstances() {
        val d = run("""
            (async () => {
              const c = figma.createComponent(); c.name = 'Button'; c.layoutMode = 'HORIZONTAL'; c.paddingLeft = c.paddingRight = 16; c.paddingTop = c.paddingBottom = 8
              const t = figma.createText(); t.characters = 'Button'; c.appendChild(t)
              const prop = c.addComponentProperty('Label', 'TEXT', 'Click'); t.componentPropertyReferences = { characters: prop }
              console.log(prop.startsWith('Label#'), t.characters, Object.keys(c.componentPropertyDefinitions).length, c.componentPropertyDefinitions[prop].defaultValue)
              const i = c.createInstance(); i.name = 'One'; i.x = 300
              console.log(i.type, i.mainComponent === c, i.children[0].characters, i.children.length)
              i.setProperties({ [prop]: 'Buy now' })
              console.log(i.children[0].characters, i.componentProperties[prop].value, i.width > c.width)
              t.fontSize = 30
              console.log(i.children[0].fontSize, i.children[0].characters)
              const b = c.clone(); b.name = 'State=Hover'; c.name = 'State=Default'
              const set = figma.combineAsVariants([c, b], figma.currentPage); set.name = 'Button'
              console.log(set.type, set.children.map(x => x.name).join('|'), JSON.stringify(set.componentPropertyDefinitions.State))
              i.setProperties({ State: 'Hover' })
              console.log((await i.getMainComponentAsync()).name, i.children[0].characters)
              const f = i.detachInstance(); console.log(f.type, f.name)
              figma.closePlugin()
            })()
        """)
        for (s in listOf("true Click 1 Click", "INSTANCE true Click 1", "Buy now Buy now true", "30 Buy now", "COMPONENT_SET State=Default|State=Hover {\"type\":\"VARIANT\",\"defaultValue\":\"Default\",\"variantOptions\":[\"Default\",\"Hover\"]}", "State=Hover Buy now", "FRAME One")) assertTrue(s in d.said, "$s\n---\n${d.said}")
        assertEquals("Buy now", d.state.page.nodes.first { it.parentId == d.named("One").id }.text)
    }

    @Test
    fun shapesPathsAndSvg() {
        val d = run("""
            const v = figma.createVector(); v.name = 'v'; v.vectorPaths = [{ windingRule: 'NONZERO', data: 'M 0 0 L 100 0 L 50 80 Z' }]
            console.log(v.width, v.height, v.vectorPaths[0].data, v.vectorNetwork.vertices.length, v.vectorNetwork.regions.length)
            v.vectorNetwork = { vertices: [{ x: 0, y: 0 }, { x: 40, y: 0 }, { x: 40, y: 30 }], segments: [{ start: 0, end: 1 }, { start: 1, end: 2 }, { start: 2, end: 0 }], regions: [{ windingRule: 'NONZERO', loops: [[0, 1, 2]] }] }
            console.log(v.width, v.height, v.vectorPaths[0].data)
            const a = figma.createEllipse(), b = figma.createRectangle(); b.x = 50
            const u = figma.union([a, b], figma.currentPage); u.name = 'u'; console.log(u.x, u.width, u.height, a.removed)
            const s = figma.createNodeFromSvg('<svg width="24" height="24" viewBox="0 0 24 24"><path d="M4 4h16v16H4z" fill="red"/><circle cx="12" cy="12" r="4"/></svg>'); s.name = 's'; s.x = 200
            console.log(s.type, s.width, s.findAll().length)
            const e = figma.createStar(); e.pointCount = 6; e.innerRadius = 0.7; console.log(e.pointCount, e.innerRadius)
            const g = figma.group([e, u], figma.currentPage); g.name = 'g'; console.log(g.type, g.children.length, g.x, g.width)
            const kids = figma.ungroup(g); console.log(kids.length, g.removed)
            figma.closePlugin()
        """)
        for (s in listOf("100 80 M 0 0 L 100 0 L 50 80 Z 3 1", "40 30 M 0 0 L 40 0 L 40 30 Z", "0 150 100 true", "FRAME 24", "6 0.7", "GROUP 2 0 150", "2 true")) assertTrue(s in d.said, "$s\n---\n${d.said}")
        assertEquals(NodeType.PATH, d.named("u").type); assertEquals(200f, d.named("s").x)
    }

    @Test
    fun stylesVariablesAndStorage() {
        val d = run("""
            (async () => {
              const s = figma.createPaintStyle(); s.name = 'Brand/Main'; s.paints = [{ type: 'SOLID', color: { r: 0, g: 1, b: 0 } }]
              const r = figma.createRectangle(); r.name = 'r'; await r.setFillStyleIdAsync(s.id); console.log(r.fills[0].color.g, (await figma.getLocalPaintStylesAsync()).length, r.fillStyleId === s.id)
              const c = figma.variables.createVariableCollection('Theme'); c.renameMode(c.modes[0].modeId, 'Light'); const dark = c.addMode('Dark')
              const v = figma.variables.createVariable('surface', c, 'COLOR'); v.setValueForMode(c.modes[0].modeId, { r: 1, g: 1, b: 1 }); v.setValueForMode(dark, { r: 0, g: 0, b: 0 })
              const gap = figma.variables.createVariable('gap', c, 'FLOAT'); gap.setValueForMode(c.modes[0].modeId, 24)
              const f = figma.createFrame(); f.name = 'f'; f.fills = [figma.variables.setBoundVariableForPaint(f.fills[0], 'color', v)]
              f.layoutMode = 'VERTICAL'; f.setBoundVariable('itemSpacing', gap); console.log(f.itemSpacing, f.boundVariables.itemSpacing.id === gap.id)
              f.setExplicitVariableModeForCollection(c, dark)
              console.log((await figma.variables.getLocalVariablesAsync('COLOR')).length, v.valuesByMode[dark].r)
              await figma.clientStorage.setAsync('k', { a: [1, 2], b: new Uint8Array([7, 8]), d: undefined }); const k = await figma.clientStorage.getAsync('k'); console.log(JSON.stringify(k.a), k.b instanceof Uint8Array, k.b[1], 'd' in k, await figma.clientStorage.getAsync('none'))
              r.setPluginData('x', 'y'); console.log(r.getPluginData('x'), r.getPluginDataKeys().join())
              figma.closePlugin()
            })()
        """)
        for (s in listOf("1 1 true", "24 true", "1 0", "[1,2] true 8 true undefined", "y x")) assertTrue(s in d.said, "$s\n---\n${d.said}")
        val doc = d.state.document
        assertEquals("Brand/Main", doc.styles.single().name); assertEquals(listOf("Light", "Dark"), doc.varModes.map { it.name }); assertEquals("surface", doc.colorVars.single().name)
        val f = d.named("f"); assertEquals(0xFF000000L, f.fills.single().color); assertEquals(doc.colorVars.single().id, f.fills.single().varId)
        // Another run finds what the first has written down
        val again = run("console.log(figma.currentPage.findOne(n => n.name === 'r').getPluginData('x'), figma.variables.getLocalVariables().map(v => v.name + v.resolvedType).join()); figma.closePlugin()", doc = doc)
        assertTrue("y surfaceCOLOR,gapFLOAT" in again.said, again.said)
    }

    @Test
    fun exportsPicturesAndTimers() {
        val d = run("""
            (async () => {
              const r = figma.createRectangle(); r.resize(50, 40)
              const png = await r.exportAsync({ format: 'PNG', constraint: { type: 'SCALE', value: 2 } }); console.log(png instanceof Uint8Array, png[1], png.length > 60)
              const svg = await r.exportAsync({ format: 'SVG_STRING' }); console.log(svg.includes('<svg'))
              const img = figma.createImage(png), size = await img.getSizeAsync(); console.log(size.width, size.height, (await img.getBytesAsync()).length === png.length)
              const p = figma.createRectangle(); p.name = 'photo'; p.fills = [{ type: 'IMAGE', scaleMode: 'FIT', imageHash: img.hash }]; console.log(p.type, p.fills[0].imageHash === img.hash, p.fills[0].scaleMode)
              const order = []; setTimeout(() => order.push('b'), 30); setTimeout(() => order.push('a'), 5); const t = setInterval(() => order.push('.'), 10)
              await new Promise(r => setTimeout(r, 60)); clearInterval(t); console.log(order.filter(x => x !== '.').join(''), order.length > 3)
              const pdf = await r.exportAsync({ format: 'PDF' }); console.log(String.fromCharCode(...pdf.slice(0, 5)))
              const json = await r.exportAsync({ format: 'JSON_REST_V1' }); console.log(json.document.type)
              figma.closePlugin()
            })()
        """)
        for (s in listOf("true 80 true", "\ntrue\n", "100 80 true", "RECTANGLE true FIT", "ab true", "%PDF-", "RECTANGLE")) assertTrue(s in "\n${d.said}\n", "$s\n---\n${d.said}")
        val p = d.named("photo"); assertEquals(NodeType.IMAGE, p.type); assertNotNull(d.state.document.images[p.imageId])
    }

    @Test
    fun mistakesAreSaidAndEndlessLoopsStop() {
        val d = run("const a = figma.createRectangle(); a.name = 'kept'\nfoo.bar()", fails = true)
        assertTrue(d.run.failed.orEmpty().contains("foo") && d.run.failed.orEmpty().contains("code.js:2"), d.run.failed)
        assertEquals("kept", d.state.page.nodes.single().name)
        val lost = run("(async () => { await figma.getNodeByIdAsync('q'); throw new Error('lost') })()", fails = true); assertTrue("lost" in lost.run.failed.orEmpty(), lost.said)
        val e = begin("while (true) {}"); Thread.sleep(300); e.run.stop(); val end = System.nanoTime() + 3_000_000_000L; while (!e.run.over && System.nanoTime() < end) Thread.sleep(5); assertTrue(e.run.over)
        val bad = run("try { figma.createRectangle().resize('a', 1) } catch (x) { console.log(x.message) }\ntry { figma.createFrame().fills = [{type:'SOLID'}] } catch (x) { console.log(x.message) }\nfigma.closePlugin()"); assertTrue("Expected number" in bad.said && "color" in bad.said, bad.said)
    }

    @Test
    fun windowsAndTheirMessages() {
        val d = begin("""
            figma.showUI(__html__, { width: 320, height: 240, title: 'Hi' })
            figma.ui.postMessage({ type: 'hello', bytes: new Uint8Array([1, 2, 3]) })
            figma.ui.onmessage = msg => {
              if (msg.type === 'make') { for (let i = 0; i < msg.count; i++) { const r = figma.createRectangle(); r.x = i * 110 } figma.ui.postMessage({ made: msg.count }) }
              if (msg.type === 'cancel') figma.closePlugin()
            }
            figma.on('selectionchange', () => figma.ui.postMessage({ selected: figma.currentPage.selection.map(n => n.name) }))
        """, listOf(rect("a", 0f, 0f)), html = "<b>hi</b>")
        fun wait(what: () -> Boolean) { val end = System.nanoTime() + 20_000_000_000L; while (!what() && System.nanoTime() < end) Thread.sleep(3); assertTrue(what(), d.said) }
        wait { d.run.window != null }
        val got = java.util.Collections.synchronizedList(java.util.concurrent.CopyOnWriteArrayList<String>())
        val w = d.run.window!!
        assertEquals(320f, w.width); assertTrue("<b>hi" in w.shell() || "\\u003cb" in w.shell())
        w.ready { got += it }
        wait { got.any { "hello" in it && "AQID" in it } }
        w.heard("""{"t":"ui","v":"{\"type\":\"make\",\"count\":3}"}""")
        wait { got.any { "\"made\":3" in it } && d.state.page.nodes.size == 4 }
        synchronized(screen) { d.state.selection = setOf("a") }; d.run.nudge()
        wait { got.any { "\"selected\":[\"a\"]" in it } }
        // What the person does meanwhile stays, and undo takes back one press of the plugin's button at a time
        synchronized(screen) { d.state.commit(d.state.nodes.map { if (it.id == "a") it.copy(name = "mine") else it }) }
        w.heard("""{"t":"ui","v":"{\"type\":\"make\",\"count\":2}"}""")
        wait { d.state.page.nodes.size == 6 }
        assertEquals("mine", d.state.page.nodes.first { it.id == "a" }.name)
        synchronized(screen) { d.state.undo() }; assertEquals(4, d.state.page.nodes.size); assertEquals("mine", d.state.page.nodes.first { it.id == "a" }.name)
        w.heard("""{"t":"ui","v":"{\"type\":\"cancel\"}"}"""); wait { d.run.over }
    }

    @Test
    fun manyLayersInAMoment() {
        val nodes = List(4000) { rect("n$it", it % 50 * 120f, it / 50 * 60f) }
        val t = System.nanoTime()
        val d = run("""
            const all = figma.currentPage.findAll(n => n.type === 'RECTANGLE'); let reds = 0
            for (const n of all) if (n.fills[0].color.r === 1) { reds++; n.fills = [{ ...n.fills[0], color: { r: 0, g: 0, b: 1 } }]; n.cornerRadius = 8 }
            const f = figma.createFrame(); f.name = 'grid'; f.layoutMode = 'HORIZONTAL'; f.layoutWrap = 'WRAP'; f.primaryAxisSizingMode = 'FIXED'; f.resize(1000, 10); f.counterAxisSizingMode = 'AUTO'
            for (let i = 0; i < 500; i++) { const r = figma.createRectangle(); r.resize(20, 20); f.appendChild(r) }
            console.log(reds, f.height); figma.closePlugin()
        """, nodes)
        val ms = (System.nanoTime() - t) / 1e6
        println("4000 layers: $ms ms")
        assertTrue("4000 200" in d.said, d.said); assertTrue(ms < 8000, "$ms ms")
    }

    /** Only what a change can reach is laid out anew: after hundreds of them everything is still where a whole layout puts it. */
    @Test
    fun aPartIsLaidOutAsGoodAsTheWhole() {
        for (seed in 1..12) {
            val d = run("""
                let s = $seed * 7919; const rnd = n => { s = (s * 1103515245 + 12345) % 2147483648; return Math.floor(s / 2147483648 * n) }
                const pick = l => l[rnd(l.length)]
                const main = figma.createComponent(); main.name = 'Main'; main.layoutMode = 'HORIZONTAL'; main.primaryAxisSizingMode = 'AUTO'; main.counterAxisSizingMode = 'AUTO'
                for (let i = 0; i < 3; i++) { const r = figma.createRectangle(); r.name = 'part' + i; r.resize(20 + i * 10, 20); main.appendChild(r) }
                main.x = 3000
                const frames = [], leaves = [], likes = []
                const inside = (a, b) => { for (let p = a; p; p = p.parent) if (p === b) return true; return false }
                const frame = p => { const f = figma.createFrame(); f.name = 'f' + frames.length; f.resize(100 + rnd(300), 100 + rnd(300)); if (p) p.appendChild(f); if (rnd(3)) { f.layoutMode = pick(['HORIZONTAL', 'VERTICAL']); f.itemSpacing = rnd(20); f.paddingLeft = rnd(20); f.primaryAxisSizingMode = pick(['AUTO', 'FIXED']); f.counterAxisSizingMode = pick(['AUTO', 'FIXED']) } frames.push(f); return f }
                for (let i = 0; i < 14; i++) frame(i > 2 ? pick(frames) : null)
                for (let i = 0; i < 40; i++) { const r = rnd(5) ? figma.createRectangle() : figma.createEllipse(); r.name = 'l' + i; r.resize(5 + rnd(80), 5 + rnd(80)); pick(frames).appendChild(r); r.x = rnd(200); r.y = rnd(200); leaves.push(r) }
                for (let i = 0; i < 8; i++) { const n = main.createInstance(); n.name = 'like' + i; pick(frames).appendChild(n); likes.push(n) }
                let seen = 0
                for (let i = 0; i < 260; i++) {
                  const l = pick(leaves), f = pick(frames)
                  switch (rnd(12)) {
                    case 0: l.resize(5 + rnd(120), 5 + rnd(120)); break
                    case 1: if (!inside(f, l)) f.appendChild(l); break
                    case 2: { const g = pick(frames); if (!inside(g, f) && f !== g) g.appendChild(f); break }
                    case 3: l.visible = !l.visible; break
                    case 4: if (f.layoutMode !== 'NONE') f.itemSpacing = rnd(30); else f.resize(60 + rnd(300), 60 + rnd(300)); break
                    case 5: if (f.layoutMode === 'NONE') { f.layoutMode = 'VERTICAL'; f.primaryAxisSizingMode = 'AUTO' } else f.paddingTop = rnd(30); break
                    case 6: main.children[rnd(3)].resize(10 + rnd(60), 10 + rnd(60)); break
                    case 7: main.children[rnd(3)].opacity = rnd(10) / 10; seen += pick(likes).children[rnd(3)].opacity; break
                    case 8: seen += pick(likes).width + f.height; break
                    case 9: l.x = rnd(300); l.y = rnd(300); break
                    case 10: { const n = pick(likes); if (!inside(f, n)) f.appendChild(n); break }
                    case 11: seen += l.absoluteBoundingBox.x; f.name = f.name; break
                  }
                }
                main.children[0].opacity = .35
                console.log(likes.every(n => n.children[0].opacity > .34 && n.children[0].opacity < .36 && Math.abs(n.width - main.width) < .1))
                console.log(JSON.stringify(figma.currentPage.findAll().map(n => { const b = n.absoluteBoundingBox; return [n.id, b.x, b.y, b.width, b.height] })))
                figma.closePlugin()
            """)
            val nodes = d.state.page.nodes; val whole = nodes.normalized()
            assertEquals("true", d.run.console[0].text, "likenesses follow, $seed")
            assertEquals(nodes.map { it.id }, whole.map { it.id })
            for ((a, b) in nodes.zip(whole)) assertTrue(listOf(a.x - b.x, a.y - b.y, a.w - b.w, a.h - b.h).all { kotlin.math.abs(it) < 0.05f }, "$seed ${a.name}: ${a.x} ${a.y} ${a.w} ${a.h}, whole ${b.x} ${b.y} ${b.w} ${b.h}")
            // And the plugin knows them where they are
            val at = nodes.associateBy { it.id }
            for (r in kotlinx.serialization.json.Json.parseToJsonElement(d.run.console[1].text) as kotlinx.serialization.json.JsonArray) {
                val l = r as kotlinx.serialization.json.JsonArray
                fun f(k: Int) = l[k].toString().toFloat()
                val n = at.getValue(l[0].toString().trim('"'))
                assertTrue(kotlin.math.abs(n.x - f(1)) < 0.05f && kotlin.math.abs(n.y - f(2)) < 0.05f && kotlin.math.abs(n.w - f(3)) < 0.05f && kotlin.math.abs(n.h - f(4)) < 0.05f, "$seed ${n.name}: ${n.x} ${n.y} ${n.w} ${n.h}, told $l")
            }
        }
    }

    @Test
    fun applesMistakesReadLikeTheOthers() {
        assertEquals("    at draw (code.js:7:12)\n    at code.js:3:5", app.maket.plugins.appleStack("draw@file:///code.js:7:12\n[native code]\nforEach@[native code]\nglobal code@file:///code.js:3:5"))
        val e = app.maket.plugins.scriptError("TypeError: null is not an object (evaluating 'null.x')\n" + app.maket.plugins.appleStack("global code@file:///code.js:3:5"))
        assertTrue("code.js:3:5" in e.where && "null" in e.message!!, "${e.message} / ${e.where}")
    }

    /** The screen's states are written by the screen's thread alone: a plugin comes to them through the door it is given. */
    @Test
    fun aPluginKeepsToItsThread() {
        val inside = ThreadLocal.withInitial { false }; val strays = java.util.concurrent.CopyOnWriteArrayList<String>()
        val watch = androidx.compose.runtime.snapshots.Snapshot.registerGlobalWriteObserver { if (Thread.currentThread().name.startsWith("plugin") && !inside.get()) strays += Thread.currentThread().stackTrace.filter { it.className.startsWith("app.maket") }.take(4).joinToString(" < ") { "${it.fileName}:${it.lineNumber}" } }
        try {
            val state = EditorState(Document("d", "File", listOf(Page("p1", "Page 1")))); state.measurer = measurerApart(); state.canvasSize = androidx.compose.ui.geometry.Size(1000f, 800f)
            val run = PluginRun(plugin("""
                const make = n => { const c = figma.createComponent(); c.name = 'State=' + n; c.layoutMode = 'HORIZONTAL'; const r = figma.createRectangle(); c.appendChild(r); return c }
                const set = figma.combineAsVariants([make('A'), make('B')], figma.currentPage); set.name = 'Set'
                const i = set.defaultVariant.createInstance(); i.children[0].opacity = .5; i.resetOverrides()
                const j = i.clone(); j.detachInstance()
                const u = figma.union([figma.createEllipse(), figma.createRectangle()], figma.currentPage); figma.flatten([u])
                figma.createPage().name = 'Two'; figma.currentPage.selection = [i]
                console.log(set.children.length + ' ' + i.children[0].opacity); figma.closePlugin('ok')
            """), state, null, null, PluginAround(onScreen = { inside.set(true); try { it() } finally { inside.set(false) } }, fonts = { false }))
            run.start(); val end = System.nanoTime() + 60_000_000_000L; while (!run.over && System.nanoTime() < end) Thread.sleep(2)
            assertEquals(null, run.failed); assertEquals("2 1", run.console.single().text)
            assertEquals(emptyList<String>(), strays.distinct())
        } finally { watch.dispose() }
    }

    @Test
    fun anEmptyWindowSaysSo() {
        val d = run("figma.showUI(__html__, { width: 300 })", fails = true)
        assertTrue("UI_HTML" in d.said && "ui.html" in d.run.failed.orEmpty(), "${d.run.failed} / ${d.said}")
    }

    /** A page a web view can only say “Script error” about; one a little taller than its window. */
    @Test
    fun aPagesMistakeIsNamedAndItsWindowGrows() {
        val d = begin("figma.showUI(__html__, { width: 300, height: 120 })", html = "<b>x</b>\n<script type=\"text/template\">{{ no code }}</script>\n<script>\nvar a = 1\nvar s = 'one\ntwo'\n</script>")
        fun wait(what: () -> Boolean) { val end = System.nanoTime() + 20_000_000_000L; while (!what() && System.nanoTime() < end) Thread.sleep(3); assertTrue(what(), d.said) }
        wait { d.run.window != null }
        val w = d.run.window!!
        w.heard("""{"t":"tall","h":168}"""); assertEquals(168f, w.height)
        w.heard("""{"t":"tall","h":200}"""); assertEquals(168f, w.height)
        w.heard("""{"t":"log","level":"error","broken":true,"text":"Script error."}""")
        wait { d.run.note?.text?.contains("var s = 'one") == true }
        assertTrue("SyntaxError" in d.said, d.said)
        d.run.close(); wait { d.run.over }
    }

    /** Copies of a layer of an auto layout stand in a grid of their own, not one after another. */
    @Test
    fun theGridPluginKnowsAutoLayout() {
        val p = PluginSamples.of("grid")
        val column = Node("f", NodeType.FRAME, "f", null, 0f, 0f, 400f, 600f, layout = app.maket.model.AutoLayout())
        val d = begin(p.files.getValue("code.js"), listOf(column, rect("a", 0f, 0f, parent = "f"), rect("z", 0f, 60f, parent = "f")), html = p.files.getValue("ui.html")) { it.selection = setOf("a") }
        fun wait(what: () -> Boolean) { val end = System.nanoTime() + 20_000_000_000L; while (!what() && System.nanoTime() < end) Thread.sleep(3); assertTrue(what(), d.said + d.run.failed) }
        wait { d.run.window != null }
        d.run.window!!.heard("""{"t":"ui","v":"{\"rows\":2,\"columns\":3,\"gapX\":10,\"gapY\":10,\"together\":true}"}""")
        wait { d.state.page.nodes.any { it.name == "a × 6" } }
        val box = d.named("a × 6"); val kids = d.state.page.nodes.filter { it.parentId == box.id }
        assertEquals("f", box.parentId); assertEquals(6, kids.size)
        assertEquals(3, kids.map { it.x }.distinct().size); assertEquals(2, kids.map { it.y }.distinct().size)
        assertEquals(320f, box.w); assertEquals(110f, box.h)
        d.run.close(); wait { d.run.over }
    }

    /** Answers that come just as the waiting ends: not one may be lost, or the plugin waits for it for ever. */
    @Test
    fun noAnswerIsLost() {
        val d = run("""
            (async () => {
              const r = figma.createRectangle(); r.resize(20, 20)
              const img = figma.createImage(await r.exportAsync())
              // The work of a moment, then an answer some 19 to 21 thousandths of a second later, over and over, with timers beside it
              for (let i = 0; i < 400; i++) { r.x = i; const t = setTimeout(() => {}, i % 7); const from = Date.now(); while (Date.now() - from < i % 3) {} await img.getBytesAsync(); await Promise.all([img.getBytesAsync(), new Promise(y => setTimeout(y, i % 5))]); clearTimeout(t) }
              console.log('all'); figma.closePlugin()
            })()
        """)
        assertTrue("all" in d.said, d.said)
    }
}
