// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import app.maket.editor.EditorState
import app.maket.editor.FontRegistry
import app.maket.editor.Tool
import app.maket.editor.cssLook
import app.maket.editor.exportBounds
import app.maket.editor.measurerApart
import app.maket.editor.renderPng
import app.maket.editor.renderSvg
import app.maket.model.Document
import app.maket.model.bounds
import app.maket.platform.nowMillis
import app.maket.ui.tr
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64

/** A line of the plugin's console. */
class PluginLine(val level: String, val text: String, val time: Long)

/** What a plugin has to say to the person for a moment (`figma.notify`). */
class PluginNote(val n: Int, val text: String, val error: Boolean, val button: String?, val millis: Long, /** The button opens the console. */ val console: Boolean = false)

/** Answers a plugin gives while the person fills in what it asks for. */
class PluginHint(val name: String, val data: String?)

/** What a run needs of the app around it: where its words go, what colours pages take. */
class PluginAround(
    /** Runs a piece on the screen's thread and waits for it. */
    val onScreen: (() -> Unit) -> Unit,
    /** Starts something that may take time beside everything. */
    val fonts: suspend (String) -> Boolean = { withContext(Dispatchers.Main) { FontRegistry.downloadGoogleFont(it) } },
    val colors: () -> Pair<Map<String, String>, Boolean> = { emptyMap<String, String>() to false },
    val openLink: (String) -> Unit = {},
    val copy: (String) -> Unit = {},
    val keepVersion: suspend (Document) -> Unit = {},
)

/**
 * A plugin at work. Its code runs on a thread of its own over a copy of the design ([Stage]); each time it pauses, what it has made goes to
 * the editor in one piece — one step back undoes it. It sees nothing of the device but the design, its window and the network.
 */
class PluginRun(val plugin: Plugin, private val state: EditorState, private val command: String?, private val parameters: JsonObject?, private val around: PluginAround, /** It asks for something first: it hears what is typed and suggests, and does its work once [begin] is called. */ waits: Boolean = false) {
    var window by mutableStateOf<PluginWindow?>(null)
        private set
    var note by mutableStateOf<PluginNote?>(null)
        private set
    val console = mutableStateListOf<PluginLine>()
    /** Something went wrong in it: there is something to read in the console. */
    var failed by mutableStateOf<String?>(null)
        private set
    /** It has ended. */
    var over by mutableStateOf(false)
        private set
    /** When it began what it is doing now; 0 — it waits. */
    var busySince by mutableStateOf(0L)
        private set
    /** Goes on without a window: it listens to the design. */
    var listening by mutableStateOf(false)
        private set
    var hints by mutableStateOf<List<PluginHint>>(emptyList())
        private set
    var hintNote by mutableStateOf<String?>(null)
        private set
    val startedAt = nowMillis()
    private var held = waits

    private val events = Channel<String>(Channel.UNLIMITED)
    private val beside = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var engine: ScriptEngine? = null
    private var stopped = false
    private lateinit var stage: Stage
    private val measurer by lazy { measurerApart() }

    fun start() = scriptThread("plugin ${plugin.name}") { live() }

    /** The person has had enough of it. */
    fun stop() { stopped = true; engine?.stop(); events.trySend("") }
    /** The window was closed: Figma ends the plugin then, and lets it know. */
    fun close() { if (busySince != 0L && nowMillis() - busySince > 1500) stop() else events.trySend("{\"t\":\"closing\"}") }
    /** Something in the editor may have changed: the plugin that listens hears of it. */
    fun nudge() { events.trySend("{\"t\":\"nudge\"}") }

    fun suggest(key: String, query: String, given: Map<String, JsonElement>) { asked++; events.trySend(buildJsonObject { put("t", "input"); put("n", asked); put("query", query); put("key", key); put("parameters", JsonObject(given)) }.toString()) }
    private var asked = 0

    // ---------------------------------------------------------------- its life

    private fun onScreen(f: () -> Unit) = around.onScreen(f)
    private fun say(level: String, text: String) { val l = PluginLine(level, text, nowMillis()); onScreen { if (level == "clear") console.clear() else { console += l; if (console.size > 2000) console.removeRange(0, 500) } } }

    private fun live() {
        try {
            var start: Document? = null; var page = ""
            onScreen { state.finishTextEditing(); start = state.document; page = state.pageId; toldSelection = state.selection }
            seen = start!!
            stage = Stage(seen, measurer).also { it.pageNow = page }
            val e = ScriptEngine(::host); engine = e
            busy(true)
            e.run(API, "noderaft.js")
            onScreen { PluginStore.touched(plugin.id, command) }
            attempt { e.run(plugin.code, plugin.manifest.main?.substringAfterLast('/') ?: "code.js") }
            if (!held) attempt { e.invoke("__event", runEvent(parameters)) }
            loop(e)
        } catch (x: Throwable) { if (!stopped) mistake(ScriptError(x.message ?: x::class.simpleName ?: "Error", x.stackTraceToString().lineSequence().take(8).joinToString("\n"))) }
        finally {
            runCatching { if (::stage.isInitialized) give() }
            runCatching { save() }
            beside.cancel()
            engine?.close(); engine = null
            onScreen { window?.closed = true; window = null; busySince = 0L; listening = false; over = true }
        }
    }

    private fun runEvent(p: JsonObject?) = buildJsonObject { put("t", "run"); put("command", command.orEmpty()); if (p != null) put("parameters", p) }.toString()
    /** What the plugin asked for is given. */
    fun begin(p: JsonObject) { events.trySend(runEvent(p)) }

    private fun attempt(f: () -> Unit) { try { f() } catch (x: ScriptError) { if (stopped) throw x; mistake(x) } }
    private fun busy(on: Boolean) { val t = if (on) nowMillis() else 0L; if ((busySince != 0L) != on) onScreen { busySince = t } }

    private fun loop(e: ScriptEngine) {
        var given = nowMillis()
        while (!stopped) {
            var left = JsonObject(emptyMap())
            attempt { left = Json.parseToJsonElement(e.invoke("__pause", "") ?: "{}") as JsonObject }
            val closed = left.b("closed") == true || ended
            if (closed) break
            if (failed != null && left.b("waits") != true) break
            if (left.b("waits") != true && left.b("hears") != true && !held) break
            // While answers follow one another closely, the editor isn't troubled with each of them
            var next = events.tryReceive().getOrNull()
            if (next == null && changed) next = await(20)
            if (changed && (next == null || nowMillis() - given > 400)) { give(); given = nowMillis() }
            if (next == null) {
                busy(false)
                onScreen { listening = window == null && left.f("asks") == 0f }
                next = await(wakeAt - nowMillis())
            }
            if (stopped) break
            if (next == null) { wakeAt = Long.MAX_VALUE; next = "{\"t\":\"tick\"}" }
            if (next.isEmpty()) continue
            busy(true)
            lookAround(e)
            if (next == "{\"t\":\"nudge\"}") continue
            if (next == "{\"t\":\"closing\"}") { attempt { e.invoke("__event", next) }; attempt { e.invoke("__pause", "") }; break }
            if (next.startsWith("{\"t\":\"ui\"")) step++
            if (next.startsWith("{\"t\":\"run\"")) held = false
            attempt { e.invoke("__event", next) }
        }
    }
    // (one or the other, never both: with a time limit around receive() an answer that came at the very last moment was lost, and the plugin waited for it for ever)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun await(millis: Long): String? = runBlocking { if (millis > 3_600_000L * 24) events.receive() else select<String?> { events.onReceive { it }; onTimeout(millis.coerceAtLeast(1)) { null } } }
    private var wakeAt = Long.MAX_VALUE
    private var ended = false

    private fun mistake(x: ScriptError) {
        val where = x.where.lineSequence().filter { "noderaft.js" !in it }.joinToString("\n").trimEnd()
        val line = Regex("([\\w./-]+):(\\d+)(?::\\d+)?\\)?\\s*$").find(where.lineSequence().firstOrNull().orEmpty())?.let { " (${it.groupValues[1]}:${it.groupValues[2]})" }.orEmpty()
        say("error", (x.message.orEmpty() + if (where.isNotBlank()) "\n$where" else "").trim())
        onScreen { failed = x.message.orEmpty() + line }
    }

    // ---------------------------------------------------------------- the editor

    /** The design as this run last knew it to be in the editor. */
    private lateinit var seen: Document
    private var toldSelection: Set<String> = emptySet()
    private var step = 0
    private var stepGiven = -1
    private val changed get() = stage.changed || stage.selected != null || views.isNotEmpty() || stage.pageNow != pageGiven
    private var pageGiven = ""
    private val views = ArrayList<() -> Unit>()

    /** What the plugin has made goes to the editor. */
    private fun give() {
        if (!changed) return
        val made = stage.changed; val base = seen; val doc = if (made) stage.snapshot() else seen
        val pick = stage.selected; stage.selected = null
        val page = stage.pageNow; val look = views.toList(); views.clear()
        onScreen {
            if (made) { state.takeDesign(base, doc, step != stepGiven); stepGiven = step }
            if (page != pageGiven && page != state.pageId && state.document.pages.any { it.id == page }) state.selectPage(page)
            if (pick != null && pick.first == state.pageId) { val ids = state.page.nodes.mapTo(HashSet()) { it.id }; state.selection = pick.second.filterTo(LinkedHashSet()) { it in ids }; if (state.selection.isNotEmpty() && state.tool != Tool.SELECT) state.tool = Tool.SELECT }
            look.forEach { it() }
            seen = state.document; toldSelection = state.selection
        }
        pageGiven = page
        // (the editor may have put something in order: mostly there is nothing new)
        if (made) stage.catchUp(seen)?.let { (news, _) -> if (!news.isEmpty) after = news.toString() }
    }
    private var after: String? = null

    /** What the person has done meanwhile. */
    private fun lookAround(e: ScriptEngine) {
        var now: Document? = null; var picked: Set<String> = emptySet(); var page = ""
        onScreen { now = state.document; picked = state.selection; page = state.pageId }
        if (now !== seen && stage.changed) { give(); onScreen { now = state.document } }
        after?.let { a -> after = null; attempt { e.invoke("__event", "{\"t\":\"edit\",\"d\":$a}") } }
        if (now !== seen) {
            seen = now!!
            stage.catchUp(seen)?.let { (news, more) ->
                if (more) attempt { e.invoke("__event", "{\"t\":\"forget\",\"styles\":true,\"vars\":true}") }
                if (!news.isEmpty) attempt { e.invoke("__event", "{\"t\":\"edit\",\"d\":$news}") }
            }
        }
        if (stage.selected == null && (picked != toldSelection || page != pageGiven && pageGiven.isNotEmpty())) {
            toldSelection = picked; stage.pageNow = page; pageGiven = page
            attempt { e.invoke("__event", buildJsonObject { put("t", "sel"); put("page", page); put("ids", JsonArray(picked.map { JsonPrimitive(it) })) }.toString()) }
        }
    }

    // ---------------------------------------------------------------- what the plugin's code asks for

    private val answers = HashMap<Int, ByteArray>()
    private val lock = Mutex()
    private var stored: MutableMap<String, String>? = null
    private var storedNew = false
    private fun save() { if (storedNew) { storedNew = false; PluginStore.store(plugin.id, stored.orEmpty()) } }

    private fun host(op: String, arg: String, bytes: ByteArray?): Any? {
        when (op) {
            "ops" -> return stage.ops(arg)
            "look" -> return stage.look((Json.parseToJsonElement(arg) as JsonArray).mapNotNull { it.str() })
            "do" -> return if (arg == "{\"k\":\"undo\"}") { give(); onScreen { state.undo() }; "{}" } else stage.act(arg)
            "page" -> return stage.page(arg)
            "where" -> return stage.where(arg)
            "wells" -> return stage.wells(arg)
            "data" -> return stage.data(arg)
            "vector" -> return stage.vector(arg)
            "outline" -> return stage.outline(arg)
            "strokeOutline" -> return stage.strokeOutline(arg)
            "defs" -> return stage.defs(arg)
            "values" -> return stage.values(arg)
            "instances" -> return stage.instances(arg)
            "styles" -> return stage.styles()
            "vars" -> return stage.variables()
            "b64" -> return Base64.Default.encode(bytes ?: ByteArray(0))
            "unb64" -> return runCatching { Base64.Default.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL).decode(arg.filter { !it.isWhitespace() }.replace('-', '+').replace('_', '/')) }.getOrElse { throw Refusal("The string to be decoded is not correctly encoded") }
            "utf8" -> return arg.encodeToByteArray()
            "text" -> return (bytes ?: ByteArray(0)).decodeToString()
            "sha" -> return app.maket.figma.sha1(arg.encodeToByteArray()).joinToString("") { it.toUByte().toString(16).padStart(2, '0') }
            "wake" -> { wakeAt = nowMillis() + (arg.toLongOrNull() ?: 0L); return null }
            "start" -> return beginning()
            "take" -> return runBlocking { lock.withLock { answers.remove(arg.toInt()) } } ?: ByteArray(0)
            "log" -> { say(arg.substringBefore(' '), arg.substringAfter(' ')); return null }
            "mistake", "rejected" -> { if (!stopped) mistake(scriptError(arg)); return null }
            "ask" -> { ask(Json.parseToJsonElement(arg) as JsonObject, bytes); return null }
            "ui" -> { ui(Json.parseToJsonElement(arg) as JsonObject); return null }
            "post" -> { window?.send(arg); return null }
            "uiAt" -> return Say().obj { val p = window?.at ?: (0f to 0f); obj("windowSpace") { put("x", p.first); put("y", p.second) }; val v = view(); obj("canvasSpace") { put("x", v.left + p.first / v.width.coerceAtLeast(1f)); put("y", v.top) } }.toString()
            "close" -> { ended = true; if (arg.isNotBlank()) onScreen { note = PluginNote(0, arg, false, null, 4000) }; return null }
            "notify" -> { val o = Json.parseToJsonElement(arg) as JsonObject; val t = o.f("time"); onScreen { note?.let { was -> if (was.n != 0) dequeued(was, "dismiss") }; note = PluginNote(o.f("n")!!.toInt(), o.s("text").orEmpty(), o.b("error") == true, o.s("button"), if (t == null) 3500L else if (t == 0f) 0L else t.toLong().coerceIn(500, 60_000)) }; return null }
            "unnotify" -> { onScreen { note?.takeIf { "${it.n}" == arg }?.let { dequeued(it, "dismiss"); note = null } }; return null }
            "step" -> { give(); step++; return null }
            "open" -> { if (Regex("^(https?|mailto|figma):.*", RegexOption.DOT_MATCHES_ALL).matches(arg)) onScreen { around.openLink(arg) }; return null }
            "image" -> return stage.image(bytes ?: ByteArray(0))
            "hasImage" -> return if (stage.hasImage(arg)) "1" else null
            "imageSize" -> return stage.imageBytes(arg)?.let { b -> app.maket.figma.PictureHead.of(b).let { if (it.w > 0) it.w to it.h else app.maket.platform.decodeImage(b)?.let { i -> i.width to i.height } } }?.let { "{\"width\":${it.first},\"height\":${it.second}}" } ?: "null"
            "seen" -> { stage.where(arg) ?: return "null"; val i = stage.item(arg); val all = stage.nodesOf(i); return exportBounds(listOf(i.node), all)?.let { "[${it.left},${it.top},${it.width},${it.height}]" } ?: "null" }
            "css" -> return JsonObject(stage.item(arg).node.cssLook().associate { it.first to JsonPrimitive(it.second) }).toString()
            "view" -> { view(Json.parseToJsonElement(arg) as JsonObject); return null }
            "viewport" -> { val v = view(); var z = 1f; onScreen { z = state.scale }; return Say().obj { put("x", v.left); put("y", v.top); put("w", v.width); put("h", v.height); put("zoom", z) }.toString() }
            "store" -> return store(Json.parseToJsonElement(arg) as JsonObject)
            "suggest" -> {
                val o = Json.parseToJsonElement(arg) as JsonObject
                if (o.f("n")?.toInt() == asked) onScreen { hintNote = o.s("error") ?: o.s("wait"); if ("list" in o) hints = o["list"].arr().mapNotNull { it.obj() }.map { PluginHint(it.s("name").orEmpty(), it.s("data")) } }
                return null
            }
        }
        throw Refusal("Noderaft doesn't know \"$op\"")
    }

    private fun beginning(): String {
        val m = plugin.manifest
        pageGiven = stage.pageNow
        return Say(4096).obj {
            put("root", "0:0"); put("file", stage.doc.name); put("plugin", m.figmaId ?: plugin.id); put("command", command.orEmpty()); put("page", stage.pageNow)
            obj("user") { put("id", "noderaft"); put("name", app.maket.platform.deviceName()) }
            stage.pageLines(this)
            list("selection") { toldSelection.forEach { put(null, it) } }
            put("html", plugin.html)
            obj("files") { for ((k, v) in m.ui) if (k.isNotEmpty()) put(k, plugin.files[v].orEmpty()) }
        }.toString()
    }

    private fun store(o: JsonObject): String? {
        val m = stored ?: PluginStore.stored(plugin.id).also { stored = it }
        o.s("get")?.let { return m[it] }
        o.s("set")?.let { m[it] = o.s("v").orEmpty(); storedNew = true; save(); return null }
        o.s("del")?.let { m.remove(it); storedNew = true; save(); return null }
        return JsonArray(m.keys.map { JsonPrimitive(it) }).toString()
    }

    /** What of the page is on the screen. */
    private fun view(): Rect { var r = Rect.Zero; onScreen { val a = state.toWorld(Offset.Zero); val b = state.toWorld(Offset(state.canvasSize.width, state.canvasSize.height)); r = Rect(a, b) }; return r }
    private fun view(o: JsonObject) {
        val show = o["show"].arr().mapNotNull { it.num() }
        views += {
            if (show.size == 4) state.zoomToRect(Rect(show[0], show[1], show[0] + show[2], show[1] + show[3]), 2f, covered = window?.takeIf { it.shown }?.covers?.invoke())
            else {
                val z = o.f("zoom")
                if (z != null) state.zoomAt(z.coerceIn(app.maket.editor.MIN_SCALE, app.maket.editor.MAX_SCALE), state.canvasCenter())
                val x = o.f("x"); val y = o.f("y")
                if (x != null && y != null) { state.stopGlide(); state.offset = state.canvasCenter() - Offset(x, y) * state.scale }
            }
        }
    }

    // ---------------------------------------------------------------- things that take time

    private fun answer(n: Int, v: String?, data: ByteArray? = null): Unit = runBlocking { if (data != null) lock.withLock { answers[n] = data }; events.trySend("{\"t\":\"done\",\"n\":$n${if (data != null) ",\"bin\":true" else ",\"v\":${v ?: "null"}"}}"); Unit }
    private fun refuse(n: Int, why: String) { events.trySend(buildJsonObject { put("t", "done"); put("n", n); put("bad", why) }.toString()) }
    private val drawing = Mutex()
    private val cache by lazy { app.maket.editor.ImageCache() }
    private val fontsAsked = HashSet<String>()

    private fun ask(o: JsonObject, bytes: ByteArray?) {
        val n = o.f("n")!!.toInt()
        // (what is drawn is the design as it is this very moment)
        val doc = if (o.s("k") == "export") stage.snapshotApart() else null
        val pictures = if (o.s("k") == "imageBytes") stage.imageBytes(o.s("hash").orEmpty()) else null
        beside.launch {
            try {
                when (o.s("k")) {
                    "export" -> drawing.withLock { export(n, o, doc!!) }
                    "fetch" -> {
                        val url = o.s("url").orEmpty()
                        if (!allowed(url)) { refuse(n, "The address isn't in the plugin's networkAccess.allowedDomains: $url"); return@launch }
                        val r = httpSend(o.s("method") ?: "GET", url, o["headers"].obj()?.entries?.mapNotNull { (k, v) -> v.str()?.let { k to it } }?.toMap().orEmpty(), bytes)
                        if (r == null) refuse(n, "Failed to fetch") else {
                            lock.withLock { answers[n] = r.body }
                            events.trySend(buildJsonObject { put("t", "done"); put("n", n); put("v", buildJsonObject { put("n", n); put("status", r.code); put("statusText", r.say); put("url", url); put("headers", JsonObject(r.headers.mapValues { JsonPrimitive(it.value) })) }) }.toString())
                        }
                    }
                    "imageUrl" -> {
                        val r = httpSend("GET", o.s("url").orEmpty(), emptyMap(), null)
                        if (r == null || r.code !in 200..299) refuse(n, "in createImageAsync: The image could not be loaded") else pictureCame(n, r.body)
                    }
                    "imageBytes" -> if (pictures == null) refuse(n, "in getBytesAsync: There is no such image") else answer(n, null, pictures)
                    "fonts" -> answer(n, fonts())
                    "font" -> { font(o.s("family").orEmpty()); answer(n, "null") }
                    "version" -> { var d: Document? = null; onScreen { d = state.document }; around.keepVersion(d!!); answer(n, "null") }
                    else -> refuse(n, "Unknown")
                }
            } catch (x: kotlinx.coroutines.CancellationException) { throw x } catch (x: Throwable) { refuse(n, x.message ?: "Error") }
        }
    }
    /** A picture from the network joins the file on the plugin's own thread. */
    private fun pictureCame(n: Int, b: ByteArray) { events.trySend("{\"t\":\"nudge\"}"); val r = stage.imageLater(b); if (r.startsWith("!")) refuse(n, "in createImageAsync: ${r.drop(1)}") else answer(n, JsonPrimitive(r).toString()) }

    /** Whether the manifest lets the plugin speak with this address; one that says nothing of it may with any (as in Figma while a plugin is being made). */
    private fun allowed(url: String): Boolean {
        val list = plugin.manifest.network ?: return true
        if ("*" in list) return true
        val at = Regex("^([a-z]+)://([^/?#]+)([^?#]*)", RegexOption.IGNORE_CASE).find(url) ?: return false
        val (scheme, host, path) = at.destructured
        return list.any { d ->
            val m = Regex("^(?:([a-z]+)://)?([^/]+)(/.*)?$", RegexOption.IGNORE_CASE).find(d) ?: return@any false
            val (s, h, p) = m.destructured
            (s.isEmpty() || s.equals(scheme, true)) && (h == "*" || h.equals(host, true) || h.startsWith("*.") && host.endsWith(h.drop(1), true) || h.equals(host.substringBefore(':'), true)) && (p.isEmpty() || p == "/" || if (p.endsWith("/")) path.startsWith(p) else path == p)
        }
    }

    private fun export(n: Int, o: JsonObject, doc: Document) {
        val id = o.s("id").orEmpty()
        val page = doc.pages.firstOrNull { it.id == id }
        val nodes = page?.nodes ?: doc.pages.first { p -> p.nodes.any { it.id == id } }.nodes
        val targets = if (page != null) nodes.filter { it.parentId == null && it.visible } else listOf(nodes.first { it.id == id })
        if (targets.isEmpty()) return refuse(n, "in exportAsync: The page is empty")
        val format = o.s("format")
        if (format == "SVG" || format == "SVG_STRING") {
            val svg = renderSvg(targets, doc, nodes) ?: return refuse(n, "in exportAsync: Failed to export node")
            return if (format == "SVG") answer(n, null, svg) else answer(n, JsonPrimitive(svg.decodeToString()).toString())
        }
        val b = exportBounds(targets, nodes) ?: return refuse(n, "in exportAsync: Failed to export node. This node may not have any visible layers.")
        val c = o["size"].obj(); val v = c?.f("value") ?: 1f
        val k = when (c?.s("type")) { "WIDTH" -> v / b.width; "HEIGHT" -> v / b.height; else -> if (c == null && format == "PDF") 2f else v }.coerceIn(0.01f, 64f)
        val png = renderPng(targets, doc, nodes, measurerFor(), cache, k) ?: return refuse(n, "in exportAsync: Failed to export node")
        when (format) {
            "PNG" -> answer(n, null, png)
            else -> {
                val bitmap = app.maket.platform.decodeImage(png) ?: return refuse(n, "in exportAsync: Failed to export node")
                // (JPEG has no transparency: white lies under it)
                val flat = androidx.compose.ui.graphics.ImageBitmap(bitmap.width, bitmap.height)
                androidx.compose.ui.graphics.Canvas(flat).apply { drawRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), androidx.compose.ui.graphics.Paint().apply { color = androidx.compose.ui.graphics.Color.White }); drawImage(bitmap, Offset.Zero, androidx.compose.ui.graphics.Paint()) }
                val jpeg = app.maket.platform.encodeJpeg(flat, 92)
                answer(n, null, if (format == "PDF") pdfOf(listOf(PdfPage(jpeg, flat.width, flat.height, b.width, b.height))) else jpeg)
            }
        }
    }
    private var drawer: androidx.compose.ui.text.TextMeasurer? = null
    private fun measurerFor() = drawer ?: measurerApart().also { drawer = it }

    private fun fonts(): String {
        FontRegistry.ensure()
        val names = LinkedHashMap<String, List<Int>>()
        for (f in listOf("Roboto", "Google Sans", "Roboto Mono", "Noto Serif", "Dancing Script")) names[f] = listOf(400, 500, 600, 700)
        for (f in FontRegistry.names.toList()) names[f] = FontRegistry.weights(f) ?: listOf(400)
        for (f in app.maket.editor.PopularGoogleFonts) if (f !in names) names[f] = listOf(400, 500, 600, 700)
        return Say(8192).list {
            for ((f, w) in names.entries.sortedBy { it.key }) for (i in listOf(false, true)) for (k in w) obj { obj("fontName") { put("family", f); put("style", app.maket.figma.figmaStyle(f, k, i)) } }
        }.toString()
    }

    /** A font the plugin wants: it is fetched when it is a free one that isn't here; without it, texts are set in a face like it. */
    private suspend fun font(family: String) {
        val f = app.maket.figma.knownFamily(family) ?: return
        FontRegistry.ensure()
        if (f in setOf("Roboto", "Roboto Mono", "Noto Serif", "Dancing Script") || FontRegistry.family(f) != null) return
        drawing.withLock {
            if (!fontsAsked.add(f) || FontRegistry.family(f) != null) return
            if (withTimeoutOrNull(20_000) { runCatching { around.fonts(f) }.getOrDefault(false) } != true) say("warn", tr("There is no font “$f” here: the text is set in one like it.", "Шрифта «$f» здесь нет: текст набран похожим."))
        }
    }

    // ---------------------------------------------------------------- its window

    private fun ui(o: JsonObject) {
        onScreen {
            val w = window
            when (o.s("k")) {
                "open" -> {
                    val (colors, dark) = around.colors()
                    w?.closed = true
                    window = PluginWindow(o.s("title") ?: plugin.name, o.s("html").orEmpty(), (o.f("w") ?: 300f).coerceIn(70f, 4000f), (o.f("h") ?: 200f).coerceIn(0f, 4000f), o.b("visible") != false, if (o.b("colors") == true) colors else null, dark, ::heard)
                    o["at"].obj()?.let { window?.at = (it.f("x") ?: 0f) to (it.f("y") ?: 0f) }
                }
                "show" -> w?.shown = true
                "hide" -> w?.shown = false
                "slip" -> slip = o.s("text")
                "size" -> { sized = true; w?.width = o.f("w") ?: 300f; w?.height = o.f("h") ?: 200f }
                "at" -> w?.at = (o.f("x") ?: 0f) to (o.f("y") ?: 0f)
                "close" -> { w?.closed = true; window = null }
            }
        }
    }

    /** From the window's page: a message, a file to save, words for the clipboard. */
    private fun heard(message: String) {
        val o = runCatching { Json.parseToJsonElement(message) as JsonObject }.getOrNull() ?: return
        when (o.s("t")) {
            "ui" -> events.trySend(message)
            "drop" -> onScreen {
                // (where the system doesn't tell how the two windows lie, the middle of the canvas)
                val at = window?.let { w -> w.onCanvas?.invoke(o.f("x") ?: 0f, o.f("y") ?: 0f) ?: state.canvasCenter() } ?: return@onScreen
                // (dropped back onto the window or past the canvas: nothing)
                if (at.x < 0f || at.y < 0f || at.x > state.canvasSize.width || at.y > state.canvasSize.height) return@onScreen
                val w = state.toWorld(at); val under = state.nodes.lastOrNull { it.visible && it.bounds().contains(w) }
                events.trySend(JsonObject(o + mapOf("x" to JsonPrimitive(w.x), "y" to JsonPrimitive(w.y)) + if (under != null) mapOf("node" to JsonPrimitive(under.id)) else emptyMap()).toString())
            }
            // (a page a little taller than its window: the window grows, once, instead of a scrollbar for the last few points)
            "tall" -> onScreen { val h = o.f("h"); window?.takeIf { h != null && !sized && h > it.height && h - it.height <= 96f }?.let { sized = true; it.height = h!! } }
            "log" -> { val broken = o.b("broken") == true; val text = o.s("text").orEmpty().let { t -> slip?.takeIf { broken && (t.startsWith("Script error") || "SyntaxError" in t) } ?: t }; say(o.s("level") ?: "log", text); if (broken && !pageBroke) { pageBroke = true; onScreen { note = PluginNote(0, tr("A mistake in the plugin’s window: ", "Ошибка в окне плагина: ") + text.lineSequence().first().take(140), true, tr("Details", "Подробнее"), 12_000, console = true) } } }
            "open" -> o.s("url")?.let { u -> onScreen { around.openLink(u) } }
            "copy" -> o.s("text")?.let { t -> onScreen { around.copy(t); note = PluginNote(0, tr("Copied", "Скопировано"), false, null, 1500) } }
            "save" -> beside.launch {
                val data = runCatching { Base64.Default.decode(o.s("data").orEmpty()) }.getOrNull() ?: return@launch
                val name = o.s("name").orEmpty().filter { it !in "/\\:*?\"<>|" }.ifBlank { "file" }
                val where = app.maket.platform.exportFile(name, data, o.s("type")?.ifBlank { null } ?: "application/octet-stream")
                onScreen { note = if (where != null) PluginNote(0, tr("Saved: $where", "Сохранено: $where"), false, null, 4000) else PluginNote(0, tr("Couldn’t save the file", "Не удалось сохранить файл"), true, null, 4000) }
            }
        }
    }

    private var pageBroke = false
    /** What is wrong in the scripts of the page, in full: a web view itself says only “Script error”. */
    @kotlin.concurrent.Volatile private var slip: String? = null
    /** The window has the size the plugin itself asked for, or has grown already. */
    @kotlin.concurrent.Volatile private var sized = false
    private fun dequeued(n: PluginNote, why: String) { if (n.n != 0) events.trySend("{\"t\":\"notified\",\"n\":${n.n},\"why\":\"$why\"}") }
    /** The words have been on the screen long enough, or were tapped away. */
    fun noteGone(n: PluginNote, timeout: Boolean) { if (note === n) note = null; dequeued(n, if (timeout) "timeout" else "dismiss") }
    fun noteButton(n: PluginNote) { if (note === n) note = null; dequeued(n, "action_button_click") }

    companion object {
        /** An answer as the plugin gets it: what it gave along with the suggestion, else the words themselves. */
        fun hintValue(h: PluginHint): JsonElement = h.data?.let { d -> buildJsonObject { put("__p", d) } } ?: JsonPrimitive(h.name)

        private val API: String by lazy { "(function () {\n'use strict'\n" + listOf("pack.js", "figma-1.js", "figma-2.js", "figma-3.js").joinToString("\n") { PluginTexts.of(it) } + "\n})()" }
    }
}

/** A picture of [w] × [h] pixels on a page of [pw] × [ph] points. */
internal class PdfPage(val jpeg: ByteArray, val w: Int, val h: Int, val pw: Float, val ph: Float)

/** Pages with a picture on each. */
internal fun pdfOf(pages: List<PdfPage>): ByteArray {
    val o = app.maket.figma.Out(pages.sumOf { it.jpeg.size } + 1024 * pages.size); val at = ArrayList<Int>()
    fun t(s: String) = o.bytes(s.encodeToByteArray())
    fun thing(s: String) { at += o.size; t("${at.size} 0 obj\n$s\nendobj\n") }
    t("%PDF-1.4\n%\u00e2\u00e3\n")
    thing("<</Type/Catalog/Pages 2 0 R>>"); thing("<</Type/Pages/Kids[${pages.indices.joinToString(" ") { "${3 + it * 3} 0 R" }}]/Count ${pages.size}>>")
    for (p in pages) {
        val n = at.size + 1; val draw = "q ${p.pw} 0 0 ${p.ph} 0 0 cm /I Do Q"
        thing("<</Type/Page/Parent 2 0 R/MediaBox[0 0 ${p.pw} ${p.ph}]/Contents ${n + 1} 0 R/Resources<</XObject<</I ${n + 2} 0 R>>>>>>")
        thing("<</Length ${draw.length}>>\nstream\n$draw\nendstream")
        at += o.size; t("${n + 2} 0 obj\n<</Type/XObject/Subtype/Image/Width ${p.w}/Height ${p.h}/ColorSpace/DeviceRGB/BitsPerComponent 8/Filter/DCTDecode/Length ${p.jpeg.size}>>\nstream\n"); o.bytes(p.jpeg); t("\nendstream\nendobj\n")
    }
    val x = o.size
    t("xref\n0 ${at.size + 1}\n0000000000 65535 f \n"); at.forEach { t("${it.toString().padStart(10, '0')} 00000 n \n") }
    t("trailer\n<</Size ${at.size + 1}/Root 1 0 R>>\nstartxref\n$x\n%%EOF\n")
    return o.done()
}
