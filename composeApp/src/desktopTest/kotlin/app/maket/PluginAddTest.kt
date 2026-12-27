// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import app.maket.editor.EditorState
import app.maket.editor.measurerApart
import app.maket.model.Document
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.plugins.Plugin
import app.maket.plugins.PluginAround
import app.maket.plugins.PluginReader
import app.maket.plugins.PluginRun
import app.maket.plugins.PluginSamples
import app.maket.plugins.renamed
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** How plugins come into the app: files, archives, an AI's answer; and the ones the app has itself. */
class PluginAddTest {
    private val screen = Any()

    private class Going(val state: EditorState, val run: PluginRun) {
        val got: MutableList<String> = java.util.Collections.synchronizedList(ArrayList())
        val said get() = run.console.joinToString("\n") { it.text } + " | " + run.failed
        fun wait(what: () -> Boolean) { val end = System.nanoTime() + 20_000_000_000L; while (!what() && System.nanoTime() < end) Thread.sleep(3); assertTrue(what(), said) }
        fun page() { wait { run.window != null || run.over }; run.window!!.ready { got += it } }
        fun press(json: String) = run.window!!.heard(JsonObject(mapOf("t" to JsonPrimitive("ui"), "v" to JsonPrimitive(json))).toString())
    }
    private fun rect(id: String, x: Float, y: Float, w: Float = 100f, h: Float = 50f, parent: String? = null, color: Long = 0xFFFF0000) = Node(id, NodeType.RECT, id, parent, x, y, w, h, fills = listOf(Fill(color)))
    private fun text(id: String, t: String, parent: String? = null, color: Long = 0xFF000000) = Node(id, NodeType.TEXT, id, parent, 10f, 10f, 200f, 20f, text = t, fills = listOf(Fill(color)))

    private fun begin(p: Plugin, nodes: List<Node>, pick: Set<String> = emptySet(), waits: Boolean = false): Going {
        val state = EditorState(Document("d", "File", listOf(Page("p1", "Page 1", nodes))))
        state.measurer = measurerApart(); state.canvasSize = androidx.compose.ui.geometry.Size(1000f, 800f); state.selection = pick
        return Going(state, PluginRun(p, state, null, null, PluginAround(onScreen = { synchronized(screen) { it() } }, fonts = { false }), waits)).also { it.run.start() }
    }

    @Test
    fun theAppsOwnPluginsWork() {
        for (n in PluginSamples.ready + listOf("blank", "window")) { val p = PluginSamples.of(n); assertTrue(p.name.isNotBlank() && "{{" !in p.files.values.joinToString() && "/*style.css*/" !in p.html, n); assertTrue(p.code.isNotBlank(), n) }
        val frame = Node("f", NodeType.FRAME, "f", null, 0f, 0f, 400f, 800f, fills = listOf(Fill(0xFFFFFFFF)))
        begin(PluginSamples.of("shades"), listOf(rect("a", 0f, 0f)), setOf("a")).run {
            page(); wait { got.any { "\"r\":1" in it } }
            press("""{"color":{"r":0.5,"g":0.3,"b":1},"name":"Primary","variables":true}""")
            wait { state.document.colorVars.size == 10 && state.nodes.any { it.name == "Primary/900" } || run.failed != null }
            assertNull(run.failed, said); val b = state.nodes.first { it.name == "Primary" }; assertEquals(960f, b.w); assertEquals(220f, b.x); assertEquals(setOf(b.id), state.selection); run.close(); wait { run.over }
        }
        begin(PluginSamples.of("data"), listOf(frame, text("t", "?", "f")), setOf("f")).run { page(); press("\"city\""); wait { state.nodes.first { it.id == "t" }.text != "?" || run.failed != null }; assertNull(run.failed, said); wait { run.note != null }; run.close(); wait { run.over } }
        begin(PluginSamples.of("contrast"), listOf(frame, text("ok", "Seen", "f"), text("pale", "Pale", "f", 0xFFEEEEEE))).run {
            page(); wait { got.isNotEmpty() }; assertTrue("Pale" in got[0] && "Seen" !in got[0], got[0])
            press("""{"id":"${Regex("\"id\":\"([^\"]+)\"").find(got[0].replace("\\\"", "\""))!!.groupValues[1]}"}"""); wait { state.selection == setOf("pale") }; run.close(); wait { run.over }
        }
        begin(PluginSamples.of("grid"), listOf(rect("a", 0f, 0f)), setOf("a")).run { page(); press("""{"rows":3,"columns":4,"gapX":10,"gapY":10,"together":true}"""); wait { state.nodes.size == 13 || run.failed != null }; assertNull(run.failed, said); val g = state.nodes.first { it.type == NodeType.GROUP }; assertEquals(430f, g.w); assertEquals(170f, g.h); run.close(); wait { run.over } }
        begin(PluginSamples.of("waves"), listOf(frame), setOf("f")).run {
            page(); press("""{"height":200,"count":4,"layers":3,"color":{"r":0,"g":0,"b":1}}"""); wait { state.nodes.count { it.type == NodeType.PATH } == 3 || run.failed != null }; assertNull(run.failed, said)
            press("""{"height":300,"count":2,"layers":2,"color":{"r":0,"g":0,"b":1}}"""); wait { state.nodes.count { it.type == NodeType.PATH } == 2 }; run.close(); wait { run.over }
        }
        begin(PluginSamples.of("tokens"), listOf(frame, text("t", "?", "f"))).run { page(); wait { got.isNotEmpty() }; assertTrue("ffffff" in got[0], got[0]); run.close(); wait { run.over } }
        begin(PluginSamples.of("blank"), listOf(rect("a", 0f, 0f)), setOf("a")).run { wait { run.over }; assertEquals(0.5f, state.nodes[0].opacity); assertNotNull(run.note) }
        begin(PluginSamples.of("window"), emptyList()).run { page(); press("""{"type":"create","count":5}"""); wait { state.nodes.size == 5 }; run.close(); wait { run.over } }
    }

    private fun read(vararg f: Pair<String, String>) = runBlocking { PluginReader.read(f.map { it.first to it.second.encodeToByteArray() }, f.first().first) }

    @Test
    fun anAnswerOfAnAiIsAPlugin() {
        val f = PluginReader.text("""
            Конечно! Вот плагин, который делает квадрат.

            **manifest.json**
            ```json
            { "name": "Квадрат", "id": "123", "api": "1.0.0", "main": "code.js", "ui": "ui.html", "editorType": ["figma"] }
            ```

            **code.js**
            ```javascript
            figma.showUI(__html__, { width: 200, height: 100 })
            figma.ui.onmessage = n => { const r = figma.createRectangle(); r.resize(n, n); figma.closePlugin('Готово') }
            ```

            **ui.html**
            ```html
            <button onclick="parent.postMessage({ pluginMessage: 40 }, '*')">Go</button>
            ```

            Например, так можно выделить слой: `figma.currentPage.selection = [r]`.
        """.trimIndent(), "text")
        val p = f.plugins.single(); assertEquals("Квадрат", p.name); assertTrue("<button" in p.html)
        begin(p, emptyList()).run { page(); press("40"); wait { run.over }; assertNull(run.failed, said); assertEquals(40f, state.nodes.single().w); assertEquals("Готово", run.note?.text) }
        // Only a code, with types in it, and nothing around it
        val t = PluginReader.text("// Name: Dots\nconst make = (n: number): void => { for (let i = 0; i < n; i++) { const e: EllipseNode = figma.createEllipse(); e.x = i * 120 } }\nmake(3)\nfigma.closePlugin()", "text").plugins.single()
        assertEquals("Dots", t.name); begin(t, emptyList()).run { wait { run.over }; assertNull(run.failed, said); assertEquals(3, state.nodes.size) }
        // Something else altogether says what it is not
        assertTrue(PluginReader.text("Привет! Чем помочь?", "text").let { it.plugins.isEmpty() && !it.trouble.isNullOrBlank() })
    }

    @Test
    fun filesFoldersAndArchives() {
        val code = "figma.createFrame(); figma.closePlugin()"
        assertEquals("My dots", read("my-dots.js" to code).plugins.single().name)
        assertEquals("One", read("manifest.json" to """{"name":"One","api":"1.0.0","main":"dist/code.js"}""", "dist/code.js" to code).plugins.single().name)
        // The page takes in what lies beside it
        val w = read("a/manifest.json" to """{"name":"Two","api":"1.0.0","main":"code.js","ui":"ui.html"}""", "a/code.js" to code, "a/ui.html" to "<link rel=\"stylesheet\" href=\"look.css\"><script src=\"./ui.js\"></script>", "a/look.css" to "b{color:red}", "a/ui.js" to "let a = 1").plugins.single()
        assertTrue("b{color:red}" in w.html && "let a = 1" in w.html, w.html)
        // Source that needs building says so
        val s = read("manifest.json" to """{"name":"Three","api":"1.0.0","main":"build/main.js"}""", "src/app.vue" to "x", "readme.md" to "npm run build"); assertTrue(s.plugins.isEmpty() && "Three" in s.trouble.orEmpty(), s.trouble)
        // There and back in a .zip
        val back = runBlocking { PluginReader.read(listOf("two.zip" to PluginReader.pack(w)), "two.zip") }.plugins.single(); assertEquals(w.files, back.files); assertEquals("Two", back.name)
        assertEquals("Again", w.renamed("Again").name); assertEquals("ui.html", w.renamed("Again").manifest.ui[""])
        val link = runBlocking { PluginReader.link("https://www.figma.com/community/plugin/735098390272716381/iconify") {} }; assertTrue(link.plugins.isEmpty() && "GitHub" in link.trouble.orEmpty())
    }

    @Test
    fun whatAPluginAsksFor() {
        val p = Plugin("x", mapOf("manifest.json" to """{"name":"Box","api":"1.0.0","main":"code.js","parameters":[{"name":"Size","key":"size","allowFreeform":true},{"name":"Colour","key":"color"}]}""", "code.js" to """
            const all = [{ name: 'Red', data: { r: 1, g: 0, b: 0 } }, { name: 'Blue', data: { r: 0, g: 0, b: 1 } }]
            figma.parameters.on('input', ({ query, key, parameters, result }) => {
              if (key === 'size') result.setSuggestions(['24', '48', '96'].filter(s => s.includes(query)))
              if (key === 'color') result.setSuggestions(all.filter(c => c.name.toLowerCase().includes(query.toLowerCase())))
            })
            figma.on('run', ({ parameters }) => { const r = figma.createRectangle(); r.resize(+parameters.size, +parameters.size); r.fills = [{ type: 'SOLID', color: parameters.color }]; figma.closePlugin() })
        """))
        begin(p, emptyList(), waits = true).run {
            run.suggest("size", "4", emptyMap()); wait { run.hints.map { it.name } == listOf("24", "48") }
            run.suggest("color", "bl", mapOf("size" to JsonPrimitive("48"))); wait { run.hints.singleOrNull()?.name == "Blue" }
            run.begin(JsonObject(mapOf("size" to JsonPrimitive("48"), "color" to PluginRun.hintValue(run.hints.single())))); wait { run.over }
            assertNull(run.failed, said); assertEquals(48f, state.nodes.single().w); assertEquals(0xFF0000FF, state.nodes.single().fills.single().color)
        }
    }

    @Test
    fun thingsDraggedOutOfTheWindow() {
        val p = Plugin("x", mapOf("manifest.json" to """{"name":"Drop","api":"1.0.0","main":"code.js","ui":"ui.html"}""", "ui.html" to "<b>x</b>", "code.js" to """
            figma.showUI(__html__)
            figma.on('drop', e => { const n = figma.createNodeFromSvg(e.items[0].data); if ('appendChild' in e.node) e.node.appendChild(n); n.x = e.x; n.y = e.y; console.log(e.node.name, e.x, e.y, e.absoluteX, e.absoluteY); return false })
        """))
        val frame = Node("f", NodeType.FRAME, "Screen", null, 100f, 50f, 400f, 800f, fills = listOf(Fill(0xFFFFFFFF)))
        begin(p, listOf(frame)).run {
            page(); synchronized(screen) { state.offset = androidx.compose.ui.geometry.Offset(0f, 0f); state.scale = 1f }
            run.window!!.onCanvas = { x, y -> androidx.compose.ui.geometry.Offset(300f + x, 200f + y) }
            run.window!!.heard("""{"t":"drop","x":-20,"y":30,"items":[{"type":"image/svg+xml","data":"<svg xmlns='http://www.w3.org/2000/svg' width='24' height='24'><rect width='24' height='24' fill='red'/></svg>"}]}""")
            wait { "Screen" in said || run.failed != null }; assertNull(run.failed, said); assertTrue("Screen 180 180 280 230" in said, said)
            wait { state.nodes.any { it.parentId == "f" && it.x == 280f && it.y == 230f } }; run.close(); wait { run.over }
        }
    }

    /** Two answers as an AI gives them, whole screens drawn by them. */
    @Test
    fun screensDrawnByPluginsOfAnAi() {
        fun drawn(file: String): Going { val t = javaClass.getResource("/plugins/$file")!!.readText(); return begin(PluginReader.text(t, "text").plugins.single(), emptyList()).apply { wait { run.over }; assertNull(run.failed, said) } }
        val cards = drawn("cards.md").state.nodes.let { l -> fun n(s: String) = l.first { it.name == s }
            // A row that hugs cards that fill it: all as tall as the tallest needs; the badge keeps to the corner though the card became narrower
            val three = listOf(n("Старт"), n("Про"), n("Команда")); assertTrue(three.all { it.h == three[0].h && it.h > 300f && kotlin.math.abs(it.w - 341.33f) < 0.1f }, "${three.map { it.w to it.h }}")
            val b = n("Badge"); assertEquals(24f, three[1].x + three[1].w - b.x - b.w, 0.1f); assertEquals(24f, b.y - three[1].y, 0.1f)
            assertEquals(three[0].h + 80f, n("Pricing").y + n("Pricing").h - three[0].y, 0.1f); l }
        assertEquals(56f, cards.first { it.text.startsWith("0 ₽") }.h)
        val app = drawn("app.md").state; val l = app.nodes; val home = l.first { it.name == "Home" }; val dark = l.first { it.name == "Home / Dark" }
        assertEquals(390f to 844f, home.w to home.h); assertEquals(2, app.document.varModes.size); assertEquals(5, app.document.colorVars.size)
        val list = l.first { it.name == "History" && it.parentId == home.id }; assertEquals(224f, list.h); assertEquals(350f, list.w)
        val buttons = l.filter { it.mainId != null && it.type == NodeType.FRAME && l.first { p -> p.id == it.parentId }.parentId == home.id }; assertEquals(listOf(169f, 169f), buttons.map { it.w })
        assertEquals(0xFF0E0F13, dark.fills.single().color); assertEquals(0xFFF6F7FB, home.fills.single().color)
    }

    /** A plugin brings colours with a light and a dark look into a design that has such ones of its own. */
    @Test
    fun aSecondSetOfColoursHasItsOwnLooks() {
        val p = Plugin("x", mapOf("manifest.json" to """{"name":"Modes","api":"1.0.0","main":"code.js"}""", "code.js" to """
            const c = figma.variables.createVariableCollection('Bank'); c.renameMode(c.modes[0].modeId, 'Light'); const dark = c.addMode('Dark')
            const v = figma.variables.createVariable('bg', c, 'COLOR'); v.setValueForMode(c.modes[0].modeId, { r: 1, g: 1, b: 1 }); v.setValueForMode(dark, { r: 0, g: 0, b: 0 })
            const f = figma.createFrame(); f.name = 'Day'; f.fills = [figma.variables.setBoundVariableForPaint({ type: 'SOLID', color: { r: 0, g: 0, b: 0 } }, 'color', v)]
            const g = f.clone(); g.name = 'Night'; g.setExplicitVariableModeForCollection(c, dark)
            figma.closePlugin()
        """))
        val state = EditorState(Document("d", "File", listOf(Page("p1", "Page 1", listOf(rect("a", 0f, 0f).copy(fills = listOf(Fill(0xFF112233, varId = "v1")))))),
            varModes = listOf(app.maket.model.VarMode("m1", "Light"), app.maket.model.VarMode("m2", "Dark")), colorVars = listOf(app.maket.model.ColorVar("v1", "ink", mapOf("m1" to 0xFF112233, "m2" to 0xFFDDEEFF)))))
        state.measurer = measurerApart(); state.canvasSize = androidx.compose.ui.geometry.Size(1000f, 800f)
        Going(state, PluginRun(p, state, null, null, PluginAround(onScreen = { synchronized(screen) { it() } }, fonts = { false }))).run {
            run.start(); wait { run.over }; assertNull(run.failed, said); fun colour(n: String) = state.nodes.first { it.name == n }.fills.single().color
            assertEquals(0xFFFFFFFF, colour("Day")); assertEquals(0xFF000000, colour("Night")); assertEquals(0xFF112233, colour("a")); assertEquals(listOf("m1", "m2"), state.document.varModes.map { it.id })
        }
    }

    /** The code the request to an AI shows as an example works, alone or in an answer copied with or without its marks; parts that come one by one find each other. */
    @Test
    fun theRequestsOwnExampleWorks() {
        val ask = app.maket.plugins.PluginSamples.promptForAi("x")
        val code = Regex("```js\\n(.*?)\\n```", RegexOption.DOT_MATCHES_ALL).find(ask)!!.groupValues[1]
        val manifest = """{ "name": "Счёт", "api": "1.0.0", "main": "code.js", "editorType": ["figma"], "networkAccess": { "allowedDomains": ["none"] } }"""
        val ways = listOf(code, "Вот плагин:\n\n```json\n$manifest\n```\n\n```js\n$code\n```\nГотово!", "manifest.json\n\njson\nКопировать код\n$manifest\ncode.js\n\njs\nКопировать код\n$code\n")
        for (w in ways) {
            val p = PluginReader.text(w, "text").plugins.single()
            assertEquals(code.trim(), p.code.trim()); assertEquals(if (w === code) Regex("name: (.*)").find(code)!!.groupValues[1] else "Счёт", p.name)
            assertTrue(!PluginReader.lacksPage(p))
        }
        // The page inside is one a browser can read: no marks of the string around it left in it
        val page = code.substringAfter("UI_HTML = `").substringBefore("`"); assertTrue("\${" !in page && "</script>" in page)
        val old = "figma.showUI(__html__, { width: 300 })\nfigma.ui.onmessage = m => figma.notify(m)"
        val half = PluginReader.text(old, "text").plugins.single(); assertTrue(PluginReader.lacksPage(half))
        val rest = PluginReader.text("```html\n<b>Hi</b>\n```", "text"); assertTrue(rest.plugins.isEmpty()); assertEquals("<b>Hi</b>", rest.parts["ui.html"])
        val both = PluginReader.joined(half, rest.parts); assertTrue(!PluginReader.lacksPage(both)); assertEquals("<b>Hi</b>", both.html)
    }
}
