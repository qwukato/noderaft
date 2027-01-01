// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.mcp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.maket.editor.EditorState
import app.maket.editor.ImageCache
import app.maket.editor.apart
import app.maket.editor.composeFor
import app.maket.editor.cssSnippet
import app.maket.editor.exportBounds
import app.maket.editor.htmlFor
import app.maket.editor.measurerApart
import app.maket.editor.renderPng
import app.maket.editor.renderSvg
import app.maket.editor.xmlLayoutFor
import app.maket.model.timeOf
import app.maket.platform.Lan
import app.maket.platform.LocalWeb
import app.maket.platform.isDesktopPlatform
import app.maket.plugins.Plugin
import app.maket.plugins.PluginRun
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.io.encoding.Base64

/**
 * An MCP server: an AI on this computer (Claude Code, Cursor and the like) sees the open design and works in it, with the same
 * engine as plugins. Off until it is turned on in the settings; it answers only who knows the key in its address, on a
 * computer only programs of that computer.
 */
object Mcp {
    /** The design that is open now. */
    var state: EditorState? = null
    /** The address to give to the AI; null while it is off. */
    var address by mutableStateOf<String?>(null); private set

    private const val PORT = 47830
    private var key = ""
    private val turn = Mutex()

    /** Not to be guessed: from the system's own source of chance. */
    @OptIn(kotlin.uuid.ExperimentalUuidApi::class)
    fun newKey(): String = kotlin.uuid.Uuid.random().toHexString()

    fun start(key: String) {
        if (!LocalWeb.here || key.isEmpty()) return
        this.key = key
        val port = LocalWeb.start(PORT, !isDesktopPlatform) { path, origin, body -> if (path.trimEnd('/') != "/mcp/$key" || !own(origin)) null else answer(body) }
        address = if (port == 0) null else "http://${if (isDesktopPlatform) "127.0.0.1" else Lan.addresses().firstOrNull() ?: "127.0.0.1"}:$port/mcp/$key"
    }

    fun stop() { LocalWeb.stop(); address = null }

    /** Pages of the web have no business here, even with the key. */
    private fun own(origin: String?): Boolean = origin == null || origin == "null" || Regex("^https?://(localhost|127\\.0\\.0\\.1|\\[::1])(:\\d+)?$").matches(origin)

    // ---------------------------------------------------------------- the protocol

    /** One message of JSON-RPC (or several); an empty string when nothing is to be said back. */
    internal suspend fun answer(body: String): String {
        val j = runCatching { Json.parseToJsonElement(body) }.getOrNull() ?: return error(JsonNull, -32700, "Parse error").toString()
        if (j is JsonArray) return j.mapNotNull { (it as? JsonObject)?.let { o -> one(o) } }.let { if (it.isEmpty()) "" else JsonArray(it).toString() }
        return (j as? JsonObject)?.let { one(it) }?.toString() ?: ""
    }

    private fun error(id: JsonElement, code: Int, text: String) = buildJsonObject { put("jsonrpc", "2.0"); put("id", id); putJsonObject("error") { put("code", code); put("message", text) } }

    private suspend fun one(o: JsonObject): JsonObject? {
        val id = o["id"] ?: return null
        val p = o["params"] as? JsonObject
        val r: JsonElement = when (val m = (o["method"] as? JsonPrimitive)?.contentOrNull) {
            null -> return null
            "initialize" -> buildJsonObject {
                put("protocolVersion", (p?.get("protocolVersion") as? JsonPrimitive)?.contentOrNull ?: "2025-06-18")
                putJsonObject("capabilities") { putJsonObject("tools") {} }
                putJsonObject("serverInfo") { put("name", "noderaft"); put("title", "Noderaft"); put("version", app.maket.AppInfo.VERSION) }
                put("instructions", "Noderaft is a design editor. Look first (get_design, get_screenshot), then change the design with run_code, which has the Figma Plugin API, and look at the result with get_screenshot. Animate with set_motion. Each run_code is one step of undo for the user.")
            }
            "ping" -> buildJsonObject {}
            "tools/list" -> buildJsonObject { put("tools", tools) }
            "tools/call" -> turn.withLock { call((p?.get("name") as? JsonPrimitive)?.contentOrNull.orEmpty(), p?.get("arguments") as? JsonObject ?: JsonObject(emptyMap())) }
            "resources/list" -> buildJsonObject { putJsonArray("resources") {} }
            "resources/templates/list" -> buildJsonObject { putJsonArray("resourceTemplates") {} }
            "prompts/list" -> buildJsonObject { putJsonArray("prompts") {} }
            else -> return error(id, -32601, "Method not found: $m")
        }
        return buildJsonObject { put("jsonrpc", "2.0"); put("id", id); put("result", r) }
    }

    private class Arg(val name: String, val type: String, val about: String, val must: Boolean = false, val of: List<String> = emptyList())

    private fun tool(name: String, about: String, changes: Boolean, vararg a: Arg) = buildJsonObject {
        put("name", name); put("description", about)
        putJsonObject("inputSchema") {
            put("type", "object")
            putJsonObject("properties") { for (x in a) putJsonObject(x.name) { put("type", x.type); put("description", x.about); if (x.of.isNotEmpty()) putJsonArray("enum") { x.of.forEach { add(it) } } } }
            putJsonArray("required") { a.forEach { if (it.must) add(it.name) } }
        }
        putJsonObject("annotations") { put("readOnlyHint", !changes); if (changes) put("destructiveHint", true) }
    }

    private val tools = buildJsonArray {
        add(tool("get_design", "The layers of the open design as a tree: ids, names, types, places, sizes, texts, colours, auto layout. Without an id: the pages, what is selected and the current page.", false,
            Arg("id", "string", "Only this layer and what is inside it"), Arg("depth", "number", "How many levels deep to go (4 if not said)")))
        add(tool("get_screenshot", "A picture (PNG) of a layer, or of the whole current page.", false,
            Arg("id", "string", "The layer; the whole page if not said"), Arg("scale", "number", "Pixels per point (1 if not said); large pictures are made smaller"), Arg("time", "number", "For what is animated: the moment of its frame's timeline, ms. Without it: the design itself")))
        add(tool("get_code", "A layer as code.", false,
            Arg("id", "string", "The layer; the selected one if not said"), Arg("format", "string", "What to write it in", true, listOf("html", "css", "svg", "compose", "android_xml"))))
        add(tool("run_code", "Runs JavaScript with the Figma Plugin API (`figma.…`) in the open design: creates, changes, finds and deletes layers, components, styles and variables. It is the body of an async function: use `await` freely and `return` what you want to know (layers come back as id, name and type). Load a font before changing a text: await figma.loadFontAsync({family:'Inter',style:'Regular'}). Colours are {r,g,b} from 0 to 1. Put new layers into free space, beside what is there. No windows (figma.showUI) and no closePlugin.", true,
            Arg("code", "string", "The JavaScript", true)))
        add(tool("get_motion", McpMotion.SEE, false, Arg("id", "string", "A frame or a layer", true)))
        add(tool("set_motion", McpMotion.CHANGE, true, Arg("id", "string", "The layer, or the frame for its timeline alone", true), Arg("timeline", "object", "The frame's: length, loop, start"), Arg("keys", "object", "By property: lists of {t, value, ease}"), Arg("animations", "array", "Ready-made animations")))
    }

    // ---------------------------------------------------------------- the tools

    private fun words(t: String, bad: Boolean = false) = buildJsonObject { putJsonArray("content") { addJsonObject { put("type", "text"); put("text", if (t.length > MOST) t.take(MOST) + "\n… (cut: ask for a part of it by id, or less deep)" else t) } }; if (bad) put("isError", true) }
    private const val MOST = 100_000

    private suspend fun call(name: String, a: JsonObject): JsonObject {
        val s = state ?: return words("No design is open in Noderaft: ask the user to open one.", true)
        fun text(k: String) = (a[k] as? JsonPrimitive)?.contentOrNull?.ifBlank { null }
        fun number(k: String) = (a[k] as? JsonPrimitive)?.doubleOrNull
        return try {
            when (name) {
                "get_design" -> run(s, LOOK.replace("\$ID", JsonPrimitive(text("id") ?: "").toString()).replace("\$DEPTH", (number("depth") ?: 4.0).toInt().coerceIn(0, 50).toString()))
                "run_code" -> run(s, text("code") ?: return words("There is no code", true))
                "get_screenshot" -> {
                    val (doc, page) = withContext(Dispatchers.Main) { s.finishTextEditing(); s.document to s.page }
                    val id = text("id"); val time = number("time")
                    val nodes = page.nodes.apart().let { l ->
                        if (time == null) l
                        else { val m = measurerApart(); val at = l.associateBy { it.id }.let { b -> id?.let { b.timeOf(it) } } ?: return words("Say the id of a frame or of a layer in one", true); app.maket.motion.MotionScene(l) { app.maket.editor.fitTextNodes(it, m) }.at(at, time.toFloat()).nodes.apart() }
                    }
                    val of = if (id == null) nodes.filter { it.parentId == null && it.visible } else listOf(nodes.firstOrNull { it.id == id } ?: return words("There is no layer $id on the current page", true))
                    val b = exportBounds(of, nodes) ?: return words("The page is empty", true)
                    val k = (number("scale") ?: 1.0).toFloat().coerceIn(0.05f, 4f).coerceAtMost(1600f / maxOf(b.width, b.height, 1f))
                    val png = withContext(Dispatchers.Default) { renderPng(of, doc, nodes, measurerApart(), ImageCache(), k) } ?: return words("The picture couldn't be made", true)
                    buildJsonObject { putJsonArray("content") {
                        addJsonObject { put("type", "image"); put("data", Base64.Default.encode(png)); put("mimeType", "image/png") }
                    } }
                }
                "get_code" -> {
                    val id = text("id") ?: s.selection.firstOrNull() ?: return words("Nothing is selected: give an id", true)
                    val n = s.nodeMap[id] ?: return words("There is no layer $id on the current page", true)
                    words(when (text("format")) {
                        "css" -> n.cssSnippet()
                        "svg" -> withContext(Dispatchers.Default) { val l = s.page.nodes.apart(); renderSvg(listOf(l.first { it.id == id }), s.document, l) }?.decodeToString() ?: "The layer is empty"
                        "compose" -> withContext(Dispatchers.Main) { s.composeFor(id) }
                        "android_xml" -> withContext(Dispatchers.Main) { s.xmlLayoutFor(id) }
                        else -> withContext(Dispatchers.Main) { s.htmlFor(id, adaptive = false, inlineImages = false) }
                    })
                }
                "get_motion" -> withContext(Dispatchers.Main) { McpMotion.look(s, text("id") ?: s.selection.firstOrNull().orEmpty()) }?.let { words(it.toString()) } ?: words("There is no such layer on the current page", true)
                "set_motion" -> words(withContext(Dispatchers.Main) { McpMotion.change(s, a) })
                else -> words("There is no tool $name", true)
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { words(e.message ?: e.toString(), true) }
    }

    /** Runs [code] as a plugin without a window and brings back what it returns and what it printed. */
    private suspend fun run(s: EditorState, code: String): JsonObject {
        val around = s.plugins.around ?: return words("No design is open in Noderaft: ask the user to open one.", true)
        val whole = "(async () => { try {\nconst value = await (async () => {\n$code\n})()\nconsole.log('$DONE' + (value === undefined ? '' : typeof value === 'string' ? value : JSON.stringify(value, function (k, v) { const w = this[k]; return w && typeof w === 'object' && typeof w.id === 'string' && typeof w.type === 'string' && 'removed' in w ? { id: w.id, name: w.removed ? '(removed)' : w.name, type: w.type } : typeof w === 'symbol' ? 'mixed' : v }, 1)))\n} catch (e) { console.log('$BAD' + (e && e.message || e)) }\nfigma.closePlugin() })()"
        val r = PluginRun(Plugin(id = "mcp", files = mapOf("manifest.json" to """{"name":"MCP","api":"1.0.0","main":"code.js"}""", "code.js" to whole)), s, null, null, around)
        r.start()
        val ended = withTimeoutOrNull(90_000) { while (!r.over) delay(15); true } == true
        if (!ended) { r.stop(); return words("It took more than 90 seconds and was stopped", true) }
        return withContext(Dispatchers.Main) {
            val said = r.console.map { it.text }; val mark = said.lastOrNull { it.startsWith(DONE) || it.startsWith(BAD) }
            val more = said.filter { it !== mark }.joinToString("\n")
            val bad = mark?.startsWith(BAD) == true || mark == null && r.failed != null
            val main = mark?.drop(DONE.length) ?: r.failed ?: ""
            words(listOf(if (bad) "Error: $main" else main.ifEmpty { "Done" }, if (more.isEmpty()) "" else "Console:\n$more").filter { it.isNotEmpty() }.joinToString("\n\n"), bad)
        }
    }

    private const val DONE = "\u2063=\u2063"
    private const val BAD = "\u2063!\u2063"

    /** The design in few words; the ids are the ones [run] and the pictures know. */
    private val LOOK = """
        const hex = c => '#' + [c.r, c.g, c.b].map(v => Math.round(v * 255).toString(16).padStart(2, '0')).join('')
        const round = v => Math.round(v * 100) / 100
        const paint = l => l === figma.mixed ? 'mixed' : l.filter(f => f.visible !== false).map(f => f.type === 'SOLID' ? hex(f.color) + (f.opacity < 1 ? ' ' + Math.round(f.opacity * 100) + '%' : '') : f.type)
        const look = (n, left) => {
          const o = { id: n.id, name: n.name, type: n.type, x: round(n.x), y: round(n.y), w: round(n.width), h: round(n.height) }
          if (n.visible === false) o.hidden = true
          if (n.opacity < 1) o.opacity = round(n.opacity)
          if (n.rotation) o.rotation = round(n.rotation)
          if (n.type === 'TEXT') { o.text = n.characters; if (n.fontSize !== figma.mixed) o.fontSize = n.fontSize; if (n.fontName !== figma.mixed) o.font = n.fontName.family + ' ' + n.fontName.style }
          if ('fills' in n && (n.fills === figma.mixed || n.fills.length)) o.fills = paint(n.fills)
          if ('strokes' in n && n.strokes.length) o.strokes = paint(n.strokes)
          if (typeof n.cornerRadius === 'number' && n.cornerRadius) o.radius = n.cornerRadius
          if (n.layoutMode && n.layoutMode !== 'NONE') o.layout = { mode: n.layoutMode, gap: n.itemSpacing, padding: [n.paddingTop, n.paddingRight, n.paddingBottom, n.paddingLeft], sizing: [n.layoutSizingHorizontal, n.layoutSizingVertical] }
          if (n.children && n.children.length) { if (left > 0) o.children = n.children.map(k => look(k, left - 1)); else o.inside = n.children.length }
          return o
        }
        const id = ${'$'}ID
        if (id) { const n = await figma.getNodeByIdAsync(id); if (!n) throw new Error('There is no layer ' + id); return JSON.stringify(n.type === 'PAGE' ? { id: n.id, name: n.name, layers: n.children.map(k => look(k, ${'$'}DEPTH)) } : look(n, ${'$'}DEPTH)) }
        return JSON.stringify({ file: figma.root.name, pages: figma.root.children.map(p => ({ id: p.id, name: p.name })), selected: figma.currentPage.selection.map(n => n.id), page: figma.currentPage.name, layers: figma.currentPage.children.map(k => look(k, ${'$'}DEPTH - 1)) })
    """.trimIndent()
}
