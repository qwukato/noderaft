// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.maket.editor.EditorState
import app.maket.platform.nowMillis
import app.maket.ui.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The app's own small plugins: useful as they are, and something to begin one's own from. */
object PluginSamples {
    val ready = listOf("data", "contrast", "shades", "grid", "waves", "tokens")

    private fun local(s: String) = Regex("\\{\\{(.*?)\\|(.*?)\\}\\}", RegexOption.DOT_MATCHES_ALL).replace(s) { tr(it.groupValues[1], it.groupValues[2]) }

    fun of(name: String): Plugin {
        val css = PluginTexts.of("samples/style.css")
        val files = PluginTexts.files.filter { it.startsWith("samples/$name/") }.associate { it.substringAfterLast('/') to local(PluginTexts.of(it)).replace("/*style.css*/", css) }
        return Plugin(id = "sample-$name", files = files, made = true, sample = name, added = 0L)
    }
    /** A new plugin of the person's own, begun from one of these. */
    fun begin(name: String, title: String? = null): Plugin {
        val p = of(name); val taken = PluginStore.all.map { it.name }.toSet(); val base = title ?: p.name
        var n = base; var k = 2; while (n in taken) n = "$base ${k++}"
        return p.copy(id = app.maket.model.newId(), added = nowMillis(), sample = "").renamed(n)
    }

    /** What to tell an AI so that what it writes works here; its last line is where the [wish] goes. */
    fun promptForAi(wish: String = ""): String = PluginTexts.of(tr("samples/ai-en.md", "samples/ai-ru.md")).trimEnd() + " " + wish.trim() + "\n"
    /** The same without the last line, when something else follows. */
    fun rulesForAi(): String = promptForAi().trimEnd().substringBeforeLast('\n').trimEnd() + "\n"
}

/** The same plugin under another name. */
fun Plugin.renamed(name: String): Plugin {
    val m = manifest.json
    val json = kotlinx.serialization.json.Json { prettyPrint = true }
    return copy(files = files + ("manifest.json" to json.encodeToString(JsonObject.serializer(), JsonObject((if (m.isEmpty()) mapOf("api" to JsonPrimitive("1.0.0"), "main" to JsonPrimitive("code.js")) else m) + ("name" to JsonPrimitive(name))))))
}

/** Everything about plugins in an open design: which one runs, which sheets are open. */
class PluginDesk(private val state: EditorState) {
    /** The list of plugins. */
    var open by mutableStateOf(false)
    /** The page of the list it opens at: 0 plugins, 1 adding, 2 making. */
    var page by mutableStateOf(0)
    var run by mutableStateOf<PluginRun?>(null)
        private set
    /** The console of the last run. */
    var console by mutableStateOf(false)
    /** Being written in the app; [line] of its code is what to look at. */
    var editing by mutableStateOf<String?>(null)
        private set
    var line = 0
        private set
    /** What the plugin asks for before it does its work. */
    var asks by mutableStateOf<PluginCommand?>(null)
        private set
    /** Several plugins came at once: which of them to add. */
    var found by mutableStateOf<List<Plugin>?>(null)
    /** Something is being read or fetched: what the person sees meanwhile. */
    var busy by mutableStateOf<String?>(null)
        private set
    /** The name of a plugin just added whose window's page is still missing. */
    var lacking by mutableStateOf<String?>(null)
    /** Why what came last isn't a plugin. */
    var trouble by mutableStateOf<String?>(null)

    /** Where the canvas is on the app's window, in its pixels. */
    var canvas = androidx.compose.ui.geometry.Rect.Zero
    /** Set by the screen. */
    var around: PluginAround? = null
    var scope: CoroutineScope? = null

    fun show(at: Int = 0) { PluginStore.ensure(); trouble = null; lacking = null; page = at; open = true }
    fun edit(id: String?, at: Int = 0) { line = at; editing = id }

    private fun commands(l: List<PluginCommand>): List<PluginCommand> = l.flatMap { if (it.inside.isNotEmpty()) commands(it.inside) else if (it.command != null) listOf(it) else emptyList() }
    fun commandsOf(p: Plugin): List<PluginCommand> = commands(p.manifest.menu)

    /** Runs [p]; one that asks for something first gets its answers before. */
    fun start(p: Plugin, command: PluginCommand? = null) {
        val a = around ?: return
        val work = scope ?: return
        val wants = command?.parameters?.ifEmpty { null } ?: p.manifest.parameters.takeIf { command == null || p.manifest.menu.isEmpty() }.orEmpty()
        val c = PluginCommand(command?.name ?: p.name, command?.command, emptyList(), wants)
        run?.let { if (!it.over) it.stop() }
        fun go(now: Plugin) { asks = c.takeIf { wants.isNotEmpty() }; run = PluginRun(now, state, c.command, null, a, wants.isNotEmpty()).also { it.start() } }
        // (one written in a folder on this computer runs as it is there now)
        if (p.folder.isEmpty()) go(p) else work.launch { go(PluginReader.fresh(p)) }
    }

    /** The answers are given: the plugin that has been waiting goes on. */
    fun answered(values: Map<String, JsonElement>) { asks = null; run?.begin(JsonObject(values)) }

    /** The last one once more, with the same command. */
    fun again() {
        PluginStore.ensure()
        val (id, command) = PluginStore.last ?: PluginStore.all.maxByOrNull { it.used }?.takeIf { it.used > 0 }?.let { it.id to null } ?: return show()
        val p = PluginStore.find(id) ?: if (id.startsWith("sample-")) PluginSamples.of(id.removePrefix("sample-")) else return show()
        start(p, commandsOf(p).let { l -> l.firstOrNull { it.command == command } ?: l.firstOrNull() })
    }

    fun stop() { asks = null; run?.stop() }

    /** Takes what [read] finds: one plugin is added at once, of several the person chooses, and if there is none, it says why. */
    fun take(saying: String, read: suspend ((String) -> Unit) -> PluginReader.Found) {
        val work = scope ?: return
        busy = saying; trouble = null
        work.launch {
            val f = try { read { busy = it } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { PluginReader.Found(emptyList(), e.message ?: tr("This can’t be read", "Это не удалось прочитать")) } finally { busy = null }
            // A page or a manifest by itself belongs to the plugin whose code came last
            val last = PluginStore.all.filter { it.folder.isEmpty() }.maxByOrNull { it.added }?.takeIf { nowMillis() - it.added < 30 * 60_000L }
            when {
                f.plugins.isEmpty() && f.parts.isNotEmpty() && last != null -> { PluginStore.save(PluginReader.joined(last, f.parts)); lacking = null; page = 0; open = true; state.toast(tr("Added to “${last.name}”", "Добавлено к «${last.name}»")) }
                f.plugins.isEmpty() -> { trouble = f.trouble ?: tr("There is no plugin here", "Здесь нет плагина"); if (!open) { page = 1; open = true } }
                f.plugins.size > 1 -> { found = f.plugins }
                else -> add(f.plugins)
            }
        }
    }
    fun add(l: List<Plugin>) {
        val had = PluginStore.all.mapTo(HashSet()) { it.id }
        val now = l.map { p ->
            // (a new code without its page keeps the page that was there)
            val old = PluginStore.all.firstOrNull { it.name == p.name && it.from == p.from && p.from.isNotEmpty() }
            PluginStore.add(if (old != null && PluginReader.lacksPage(p) && old.html.isNotBlank()) PluginReader.joined(p, mapOf("ui.html" to old.html)) else p)
        }
        lacking = now.singleOrNull()?.takeIf(PluginReader::lacksPage)?.name
        found = null; page = 0; open = true
        val one = now.singleOrNull()
        state.toast(when {
            one == null -> tr("Plugins added: ${now.size}", "Добавлено плагинов: ${now.size}")
            one.id in had -> tr("Plugin “${one.name}” is up to date now", "Плагин «${one.name}» обновлён")
            else -> tr("Plugin “${one.name}” added", "Плагин «${one.name}» добавлен")
        })
        app.maket.ui.Haptics.play(app.maket.ui.Haptic.CONFIRM)
    }

    /** What went wrong, with the code, in words an AI can mend it by. */
    fun forAi(r: PluginRun): String = buildString {
        append(tr("My Noderaft plugin (it has the Figma Plugin API) doesn’t work right. Mend it and give me the whole files again, each in a code block of its own: manifest.json, code.js", "Мой плагин для Noderaft (в нём Figma Plugin API) работает с ошибкой. Исправь его и пришли файлы целиком заново, каждый в отдельном блоке кода: manifest.json, code.js"))
        if (r.plugin.html.isNotBlank()) append(", ui.html")
        append(".\n")
        if (r.plugin.html.isBlank() && "showUI" in r.plugin.code) append(tr("There is no separate ui.html: the page of the window has to be a string in code.js, const UI_HTML = `…`, opened with figma.showUI(UI_HTML, …); no backticks and no \${…} inside it.", "Отдельного ui.html нет: HTML окна должен лежать в code.js в строке const UI_HTML = `…` и открываться через figma.showUI(UI_HTML, …); внутри неё нет обратных кавычек и \${…}.")).append('\n')
        append('\n').append(tr("What the console says:", "Что пишет консоль:")).append("\n```\n")
        r.console.takeLast(30).forEach { append(it.level).append(": ").append(it.text.take(1200)).append('\n') }
        append("```\n")
        for ((k, v) in r.plugin.files) if (v.length < 60_000) append('\n').append(k).append("\n```").append(when (k.substringAfterLast('.')) { "json" -> "json"; "html" -> "html"; else -> "js" }).append('\n').append(v.trimEnd()).append("\n```\n")
    }
}
