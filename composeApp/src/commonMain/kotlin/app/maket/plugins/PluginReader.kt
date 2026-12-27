// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

import app.maket.platform.unzip
import app.maket.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Whether this device has folders a plugin can be read from while it is being written there (a computer). */
expect val pluginFolders: Boolean
/** Everything in a folder that may belong to a plugin, by paths inside it; null: there is no such folder. */
expect fun readPluginFolder(path: String): List<Pair<String, ByteArray>>?
/** The system's dialog for a folder. */
expect suspend fun pickPluginFolder(): String?

/**
 * Finds the plugin in whatever it comes as: a manifest.json with its files, a zip of them, a single .js or .ts, a page of an AI's answer with
 * the code in it, a link to a repository.
 */
object PluginReader {
    /** What was found, and what is in the way of the rest, in words for the person. */
    class Found(val plugins: List<Plugin>, val trouble: String? = null, /** Only a page or a manifest: a part of a plugin whose code came before. */ val parts: Map<String, String> = emptyMap())

    private val texts = setOf("js", "ts", "tsx", "jsx", "mjs", "cjs", "html", "htm", "json", "css", "txt", "md")
    private fun String.end() = substringAfterLast('/').substringAfterLast('.', "").lowercase()
    private fun String.stem() = substringAfterLast('/').substringBeforeLast('.')

    /** A single file from somewhere, perhaps without a name: a plugin if it looks like one, null if it is something else altogether. */
    suspend fun whatever(name: String, b: ByteArray): Found? {
        val zip = b.size > 4 && b[0] == 'P'.code.toByte() && b[1] == 'K'.code.toByte()
        val text = if (zip || b.size > 24_000_000) "" else b.decodeToString()
        if (!zip && "figma" !in text) return null
        val called = name.takeIf { it.end() in texts || it.end() == "zip" } ?: ((name.stem().ifBlank { "plugin" }) + if (zip) ".zip" else if (text.trimStart().startsWith("{")) ".json" else if ("```" in text) ".md" else ".js")
        return read(listOf(called to b), called).takeIf { it.plugins.isNotEmpty() || !zip }
    }

    suspend fun read(files: List<Pair<String, ByteArray>>, from: String, folder: String = ""): Found = withContext(Dispatchers.Default) {
        val all = LinkedHashMap<String, String>()
        fun take(name: String, b: ByteArray, deep: Int) {
            val path = name.replace('\\', '/').removePrefix("./").trimStart('/')
            if ("node_modules/" in path || "__MACOSX/" in path || path.substringAfterLast('/').startsWith("._") || ".git/" in path) return
            if (deep < 3 && b.size > 4 && b[0] == 'P'.code.toByte() && b[1] == 'K'.code.toByte() && b[2].toInt() == 3) { for ((n, x) in unzip(b)) take(if (deep == 0) n else path.substringBeforeLast('.') + "/" + n, x, deep + 1); return }
            if (path.end() in texts && b.size < 24_000_000) all[path] = b.decodeToString()
        }
        files.forEach { (n, b) -> take(n, b, 0) }
        if (all.isEmpty()) return@withContext Found(emptyList(), tr("There is no plugin here: a plugin is a manifest.json with its files, a .zip of them, or a .js file.", "Здесь нет плагина: плагин — это manifest.json с файлами, их .zip или файл .js."))
        found(all, from, folder)
    }

    private fun found(all: Map<String, String>, from: String, folder: String): Found {
        val out = ArrayList<Plugin>(); val troubles = ArrayList<String>()
        val manifests = all.keys.filter { it.substringAfterLast('/') == "manifest.json" }.mapNotNull { p -> PluginManifest.read(all.getValue(p))?.takeIf { it.main != null || "ui" in it.json && "api" in it.json }?.let { p to it } }
            // (a built copy beside the source is the same plugin)
            .sortedBy { (p, _) -> p.count { it == '/' } }
        for ((path, m) in manifests) {
            val dir = path.substringBeforeLast('/', "")
            val (p, t) = put(all, dir, m, from, folder)
            if (p != null) { if (out.none { it.name == p.name && it.manifest.figmaId == p.manifest.figmaId }) out += p } else if (t != null) troubles += t
        }
        if (out.isNotEmpty()) return Found(out, null)
        if (troubles.isNotEmpty()) return Found(emptyList(), troubles.first())
        return loose(all, from, folder)
    }

    /** A plugin by its manifest in [dir]. */
    private fun put(all: Map<String, String>, dir: String, m: PluginManifest, from: String, folder: String): Pair<Plugin?, String?> {
        fun at(p: String): String? { val parts = ArrayList<String>(if (dir.isEmpty()) emptyList() else dir.split('/')); for (x in p.split('/')) when (x) { "..", -> parts.removeLastOrNull(); ".", "" -> {}; else -> parts += x }; return parts.joinToString("/").takeIf { it in all } }
        val name = m.name; val main = m.main
        val files = LinkedHashMap<String, String>()
        if (main != null) {
            // The built file, or the source it would be built from
            val stem = main.stem()
            val source = at(main) ?: listOf(main.substringBeforeLast('.') + ".ts", "$stem.ts", "src/$stem.ts", "code.ts", "src/code.ts", "main.ts", "src/main.ts", "src/plugin.ts", "src/index.ts", "src/controller.ts", "src/plugin/index.ts", "src/plugin/main.ts", "plugin/code.ts", "src/code.js", "src/main.js").firstNotNullOfOrNull { p -> at(p)?.takeIf { "figma." in all.getValue(it) } }
                ?: return null to unbuilt(name, main)
            val code = plain(all, source).getOrElse { return null to (it.message ?: unbuilt(name, main)) }
            files[main] = code
        } else files["code.js"] = "figma.showUI(__html__, { width: 400, height: 500 })"
        for ((_, p) in m.ui) {
            val page = at(p) ?: listOf("ui.html", "src/ui.html", "src/ui/index.html", "ui/index.html", "index.html").firstNotNullOfOrNull { at(it) }?.takeIf { val t = all.getValue(it); !Regex("<script[^>]+src=[\"'](?!https?:|//)").containsMatchIn(t) && Regex("<script[^>]*>\\s*\\S").containsMatchIn(t) }
            if (page == null) {
                val code = main?.let { files[it] }.orEmpty()
                // (its window is written in the code itself: the manifest only thinks there is a page)
                if ("showUI" in code && "__html__" !in code && "__uiFiles__" !in code) continue
                return null to if (all.keys.any { it.substringAfterLast('/') in setOf("package.json", "tsconfig.json") }) unbuilt(name, p)
                    else tr("“$name” has no $p, and that is its window. Add it together with the other files.", "У «$name» нет файла $p, а это его окно. Добавьте его вместе с остальными файлами.")
            }
            files[p] = whole(all, page)
        }
        val text = if (main != null) all.entries.first { it.key == (if (dir.isEmpty()) "" else "$dir/") + "manifest.json" }.value else pretty(JsonObject(m.json + buildJsonObject { put("main", "code.js") }))
        files["manifest.json"] = text
        return Plugin("", files, from = from, folder = folder) to null
    }

    private fun unbuilt(name: String, file: String) = tr("“$name” came as source code: there is no $file in it yet. Build it (npm install, npm run build) and add the folder or a .zip of it, or look for a ready .zip among its releases.",
        "«$name» — это исходники: файла $file в них ещё нет. Соберите плагин (npm install, npm run build) и добавьте папку или её .zip — или поищите готовый .zip в релизах.")

    /** A page with the scripts and styles that lie beside it put into it: a window has only the page itself. */
    private fun whole(all: Map<String, String>, path: String): String {
        val dir = path.substringBeforeLast('/', "")
        fun beside(p: String): String? = if (Regex("^(https?:|//|data:)").containsMatchIn(p)) null else { val parts = ArrayList<String>(if (dir.isEmpty()) emptyList() else dir.split('/')); for (x in p.substringBefore('?').split('/')) when (x) { ".." -> parts.removeLastOrNull(); ".", "" -> {}; else -> parts += x }; all[parts.joinToString("/")] }
        var s = all.getValue(path)
        s = Regex("<script([^>]*?)\\ssrc=[\"']([^\"']+)[\"']([^>]*)>\\s*</script>", RegexOption.IGNORE_CASE).replace(s) { m -> beside(m.groupValues[2])?.let { "<script${m.groupValues[1]}${m.groupValues[3]}>${it.replace("</script", "<\\/script")}</script>" } ?: m.value }
        return Regex("<link[^>]*?href=[\"']([^\"']+\\.css[^\"']*)[\"'][^>]*>", RegexOption.IGNORE_CASE).replace(s) { m -> beside(m.groupValues[1])?.let { "<style>$it</style>" } ?: m.value }
    }

    /** Files without a manifest: a code that speaks with `figma`, a page if there is one; or a text with both in it. */
    private fun loose(all: Map<String, String>, from: String, folder: String): Found {
        val codes = all.entries.filter { it.key.end() in setOf("js", "ts", "tsx", "mjs", "cjs") && "figma." in it.value }
        if (codes.isNotEmpty()) {
            val best = codes.sortedWith(compareBy({ it.key.count { c -> c == '/' } }, { if (it.key.stem().lowercase() in setOf("code", "main", "plugin", "index")) 0 else 1 }, { it.key.end() != "js" })).first()
            val page = all.entries.filter { it.key.end() in setOf("html", "htm") }.minByOrNull { if (it.key.stem().lowercase() in setOf("ui", "index")) 0 else 1 }?.key
            // Several codes side by side without a manifest: each is a plugin of its own
            val many = codes.filter { it.key.end() == "js" && it.key.substringBeforeLast('/', "") == best.key.substringBeforeLast('/', "") }.takeIf { it.size > 1 && page == null && best.key.stem().lowercase() !in setOf("code", "main", "plugin", "index") } ?: listOf(best)
            val out = ArrayList<Plugin>()
            for (c in many) {
                val code = plain(all, c.key).getOrElse { return Found(emptyList(), it.message) }
                out += made(nameIn(c.value) ?: c.key.stem().takeIf { it.lowercase() !in setOf("code", "main", "plugin", "index") }?.title() ?: from.substringAfterLast('/').substringBeforeLast('.').takeIf { it.isNotBlank() && it.lowercase() !in setOf("code", "main", "plugin", "index") }?.title() ?: tr("My plugin", "Мой плагин"), code, page?.let { whole(all, it) }, from, folder)
            }
            return Found(out)
        }
        for ((k, v) in all) if (k.end() in setOf("txt", "md", "json", "html")) text(v, from).let { if (it.plugins.isNotEmpty()) return it }
        return Found(emptyList(), tr("There is no plugin here: none of the files speaks with “figma”.", "Здесь нет плагина: ни в одном файле нет обращений к «figma»."))
    }

    private fun made(name: String, code: String, page: String?, from: String, folder: String = "", manifest: String? = null): Plugin {
        val files = linkedMapOf("code.js" to code); if (page != null) files["ui.html"] = page
        // (a manifest that came with the text says its name, menu and addresses; the files are called as they are here)
        val m = manifest?.let(PluginManifest::read)
        files["manifest.json"] = if (m == null) manifestText(name, "code.js", if (page != null) "ui.html" else null)
            else pretty(JsonObject(m.json.filterKeys { it != "ui" } + buildJsonObject { put("name", m.name); put("main", "code.js"); if (page != null) put("ui", "ui.html") }))
        return Plugin("", files, from = from, folder = folder)
    }
    private fun pretty(o: JsonObject) = kotlinx.serialization.json.Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), o)

    private fun nameIn(code: String): String? = Regex("(?:^|\\n)\\s*(?://|/?\\*+|<!--)\\s*(?:@?name|plugin(?: name)?|title|название|плагин)\\s*[:：\\s]\\s*(.{2,60}?)\\s*(?:\\*/|-->|\\n)", RegexOption.IGNORE_CASE).find(code.take(1500))?.groupValues?.get(1)?.trim()
    private fun String.title() = replace(Regex("[-_]+"), " ").replaceFirstChar { it.uppercase() }

    // ---------------------------------------------------------------- texts: a code, or an AI's answer with it

    /** Code pasted from somewhere, or a whole answer of an AI: its blocks are sorted out by what is in them. */
    fun text(s: String, from: String): Found {
        val blocks = ArrayList<Triple<String, String, String>>() // what stands before it, its language, itself
        for (m in Regex("(?:^|\\n)[ \\t]*(`{3,}|~{3,})[ \\t]*([\\w+#.-]*)([^\\n]*)\\n(.*?)\\n[ \\t]*\\1", RegexOption.DOT_MATCHES_ALL).findAll("\n" + s)) blocks += Triple((s.take((m.range.first - 1).coerceAtLeast(0)).trimEnd().takeLast(160).substringAfterLast('\n') + " " + m.groupValues[3]).lowercase(), m.groupValues[2].lowercase(), m.groupValues[4])
        if (blocks.isEmpty()) blocks += unfenced(s)
        var code: String? = null; var ts = false; var page: String? = null; var manifest: String? = null
        for ((_, lang, b) in blocks) {
            val t = b.trimStart()
            val json = t.startsWith("{") && (Regex("\"(main|api|editorType)\"\\s*:").containsMatchIn(t))
            when {
                json -> manifest = b
                t.startsWith("<") || lang == "html" -> if (page == null || b.length > page.length) page = b
                "figma." in b && lang !in setOf("bash", "sh", "json", "css") -> {
                    // (examples of a line or two among the answer aren't the code)
                    if (code == null || b.length > code.length) { code = b; ts = lang == "ts" || lang == "typescript" || lang == "tsx" }
                }
            }
        }
        val parts = buildMap { page?.let { put("ui.html", it) }; manifest?.let { put("manifest.json", it) } }
        val c = code ?: return Found(emptyList(), parts = parts, trouble = if (manifest != null || page != null) tr("There is no code here: a plugin needs a code that speaks with “figma”.", "Здесь нет самого кода: плагину нужен код, который обращается к «figma».") else tr("This doesn’t look like a plugin: there is no “figma.” in it.", "Это не похоже на плагин: в тексте нет «figma.»."))
        val clean = plain(mapOf((if (ts || typed(c)) "code.ts" else "code.js") to c), if (ts || typed(c)) "code.ts" else "code.js").getOrElse { return Found(emptyList(), it.message) }
        val name = manifest?.let(PluginManifest::read)?.name ?: nameIn(c) ?: Regex("(?:^|\\n)#{1,3}\\s*(.{3,50})\\n").find(s)?.groupValues?.get(1)?.trim('*', ' ', '`')?.takeIf { blocks.size > 1 || "```" in s } ?: tr("My plugin", "Мой плагин")
        return Found(listOf(made(name, clean, page, from, manifest = manifest)))
    }

    /** An answer copied without its ``` marks: a manifest, the names of the files and the code, one after another. */
    private fun unfenced(s: String): List<Triple<String, String, String>> {
        val out = ArrayList<Triple<String, String, String>>(); var rest = s
        val label = Regex("^[\\s#*`]*(manifest\\.json|code\\.js|ui\\.html|json|js|javascript|html|copy(?: code)?|копировать(?: код)?)[\\s:*`]*$", RegexOption.IGNORE_CASE)
        fun trimmed(t: String) = t.lines().dropWhile { it.isBlank() || label.matches(it) }.dropLastWhile { it.isBlank() || label.matches(it) }.joinToString("\n")
        val at = Regex("(?:^|\\n)[ \\t]*\\{\\s*\\n?\\s*\"").find(s)?.let { s.indexOf('{', it.range.first) } ?: -1
        // (only one that stands before the code: braces further on are the code's own)
        if (at >= 0 && "figma." !in s.take(at)) {
            var depth = 0; var i = at; var quoted = false
            while (i < s.length) { val ch = s[i]; if (quoted) { if (ch == '\\') i++ else if (ch == '"') quoted = false } else if (ch == '"') quoted = true else if (ch == '{') depth++ else if (ch == '}' && --depth == 0) break; i++ }
            val m = s.substring(at, (i + 1).coerceAtMost(s.length))
            if (Regex("\"(main|api|editorType)\"\\s*:").containsMatchIn(m)) { out += Triple("", "json", m); rest = s.substring((i + 1).coerceAtMost(s.length)) }
        }
        val page = Regex("\\n[\\s#*`]*ui\\.html[\\s:*`]*\\n(?=(?:\\s*(?:html|copy(?: code)?|копировать(?: код)?)\\s*\\n)*\\s*<)", RegexOption.IGNORE_CASE).find(rest)
        if (page != null) { out += Triple("", "html", trimmed(rest.substring(page.range.last + 1))); rest = rest.substring(0, page.range.first) }
        trimmed(rest).let { if (it.isNotBlank()) out += Triple("", "", it) }
        return out
    }

    /** Whether the code opens the page of a ui.html that isn't there. */
    fun lacksPage(p: Plugin): Boolean = p.html.isBlank() && Regex("showUI\\s*\\(\\s*__html__").containsMatchIn(p.code)

    /** [p] with a page or a manifest that came after its code. */
    fun joined(p: Plugin, parts: Map<String, String>): Plugin {
        val m = parts["manifest.json"]?.let(PluginManifest::read) ?: p.manifest
        val page = parts["ui.html"] ?: p.html.takeIf { it.isNotBlank() }
        val files = linkedMapOf((p.manifest.main ?: "code.js").let { "code.js" to p.code })
        if (page != null) files["ui.html"] = page
        files["manifest.json"] = pretty(JsonObject(m.json.filterKeys { it != "ui" } + buildJsonObject { put("name", m.name); put("main", "code.js"); if (page != null) put("ui", "ui.html") }))
        return p.copy(files = files)
    }

    private fun typed(c: String) = Regex("\\b(interface|type|enum)\\s+[A-Z]\\w*\\s*[={<]|\\)\\s*:\\s*[A-Z]\\w+(<[^>]*>)?\\s*(\\{|=>)|\\bas\\s+(const|any|unknown|[A-Z]\\w+)\\b|(const|let|var)\\s+\\w+\\s*:\\s*[\\w<{\\[(]|\\(\\w+\\s*:\\s*(string|number|boolean|any|[A-Z]\\w+)").containsMatchIn(c)

    /** JavaScript out of [path]: TypeScript loses its types, files taken from beside are put together. */
    internal fun plain(all: Map<String, String>, path: String): Result<String> = runCatching {
        val s = all.getValue(path)
        if (path.end() !in setOf("ts", "tsx") && !Regex("^\\s*(import\\s*[\\w{*'\"]|export\\s+[\\w{*])", RegexOption.MULTILINE).containsMatchIn(s)) return@runCatching s
        val e = ScriptEngine { _, _, _ -> null }
        val o = try {
            e.run(PluginTexts.of("typescript.js"), "typescript.js")
            kotlinx.serialization.json.Json.parseToJsonElement(e.invoke("__plain", buildJsonObject { put("main", path); put("files", JsonObject(all.filterKeys { it == path || it.end() in texts && it.end() != "html" && all.getValue(it).length < 2_000_000 }.mapValues { kotlinx.serialization.json.JsonPrimitive(it.value) })) }.toString()).orEmpty()) as JsonObject
        } finally { e.close() }
        o.s("code") ?: throw Exception(o.s("error")?.let { tr("There is a mistake in the code: $it", "В коде ошибка: $it") }
            ?: tr("The plugin is source code that needs building: it takes ${o.s("bad")} from npm. Build it (npm install, npm run build) and add what comes out.", "Плагин — исходники, которым нужна сборка: они берут ${o.s("bad")} из npm. Соберите его (npm install, npm run build) и добавьте то, что получится."))
    }

    // ---------------------------------------------------------------- links

    suspend fun link(l: String, progress: (String) -> Unit): Found {
        val url = l.trim()
        Regex("figma\\.com/(?:community/)?plugin/(\\d+)").find(url)?.let {
            return Found(emptyList(), tr("Figma doesn’t give the code of its Community plugins to anyone, so they can’t be added by this link. Many are open source, though: look on the plugin’s page for a link to GitHub and paste that one.",
                "Figma никому не отдаёт код плагинов из Community, поэтому по такой ссылке их не добавить. Но многие плагины открытые: поищите на странице плагина ссылку на GitHub и вставьте её."))
        }
        val nobody = Found(emptyList(), tr("Nobody answers there. Check the link and the internet.", "По ссылке никто не отвечает. Проверьте её и интернет."))
        Regex("gist\\.github\\.com/(?:[\\w-]+/)?([0-9a-f]{8,})").find(url)?.let { m ->
            progress(tr("Fetching from GitHub…", "Берём с GitHub…"))
            val a = httpSend("GET", "https://api.github.com/gists/${m.groupValues[1]}", mapOf("Accept" to "application/vnd.github+json"), null)?.takeIf { it.code == 200 } ?: return nobody
            val files = (kotlinx.serialization.json.Json.parseToJsonElement(a.body.decodeToString()) as JsonObject)["files"].obj()?.values?.mapNotNull { it.obj() }?.mapNotNull { f -> f.s("filename")?.let { it to f.s("content").orEmpty().encodeToByteArray() } }.orEmpty()
            return read(files, url)
        }
        val repo = Regex("github\\.com/([\\w.-]+)/([\\w.-]+?)(?:\\.git)?(?:/(tree|blob)/([^/?#]+)(?:/([^?#]*))?)?(?:[?#].*)?$").find(url)?.takeIf { "/releases/download/" !in url && "/raw/" !in url && "/archive/" !in url }
        if (repo != null) {
            val (owner, name, how, ref, path) = repo.destructured
            if (how == "blob" && path.end() in setOf("js", "ts", "zip")) return link("https://raw.githubusercontent.com/$owner/$name/$ref/$path", progress)
            progress(tr("Fetching from GitHub…", "Берём с GitHub…"))
            val dir = if (how == "blob") path.substringBeforeLast('/', "") else path.trim('/')
            val zip = httpSend("GET", "https://codeload.github.com/$owner/$name/zip/${ref.ifEmpty { "HEAD" }}", emptyMap(), null) ?: return nobody
            if (zip.code == 404) return Found(emptyList(), tr("There is no such repository on GitHub, or it is private.", "Такого репозитория на GitHub нет, или он закрытый."))
            if (zip.code != 200) return nobody
            progress(tr("Looking for the plugin…", "Ищем плагин…"))
            val files = unzip(zip.body).mapNotNull { (n, b) -> n.substringAfter('/').takeIf { dir.isEmpty() || it.startsWith("$dir/") }?.let { (if (dir.isEmpty()) it else it.removePrefix("$dir/")) to b } }
            val here = read(files, "github.com/$owner/$name")
            if (here.plugins.isNotEmpty()) return here
            // Only the source is there: the ready plugin may be among the releases
            val rel = httpSend("GET", "https://api.github.com/repos/$owner/$name/releases/latest", mapOf("Accept" to "application/vnd.github+json"), null)?.takeIf { it.code == 200 }?.let { kotlinx.serialization.json.Json.parseToJsonElement(it.body.decodeToString()) as JsonObject }
            for (a in rel?.get("assets").arr().mapNotNull { it.obj() }.filter { it.s("name").orEmpty().endsWith(".zip") }.take(3)) {
                val b = a.s("browser_download_url")?.let { httpSend("GET", it, emptyMap(), null) }?.takeIf { it.code == 200 } ?: continue
                read(listOf(a.s("name").orEmpty() to b.body), "github.com/$owner/$name").let { if (it.plugins.isNotEmpty()) return it }
            }
            return here
        }
        if (!Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(url)) return Found(emptyList(), tr("This isn’t a link.", "Это не ссылка."))
        progress(tr("Fetching…", "Скачиваем…"))
        val a = httpSend("GET", url, emptyMap(), null)?.takeIf { it.code == 200 } ?: return nobody
        val name = url.substringBefore('?').substringAfterLast('/').ifBlank { "plugin.js" }
        return read(listOf((if (name.end() in texts || name.end() == "zip") name else "$name.js") to a.body), url.substringAfter("://").substringBefore('?'))
    }

    /** The plugin as its folder has it this moment; the one kept here when the folder is gone or broken. */
    suspend fun fresh(p: Plugin): Plugin {
        if (p.folder.isEmpty() || !pluginFolders) return p
        val files = readPluginFolder(p.folder) ?: return p
        val now = read(files, p.from, p.folder).plugins.let { l -> l.firstOrNull { it.name == p.name } ?: l.singleOrNull() } ?: return p
        return if (now.files == p.files) p else p.copy(files = now.files).also { PluginStore.save(it) }
    }

    /** The plugin as one file to pass on. */
    fun pack(p: Plugin): ByteArray { val s = app.maket.figma.ByteStore(); val z = app.maket.figma.ZipWriter(s); val dir = fileName(p); for ((k, v) in p.files) z.put("$dir/$k", v.encodeToByteArray()); z.end(); return s.done() }
    fun fileName(p: Plugin) = p.name.filter { it.isLetterOrDigit() || it in " -_." }.trim().ifBlank { "plugin" }
}
