// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.maket.platform.appDataDir
import app.maket.platform.deleteFile
import app.maket.platform.listFileNames
import app.maket.platform.nowMillis
import app.maket.platform.readTextFile
import app.maket.platform.writeTextFile
import app.maket.ui.tr
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Something a plugin asks for before it runs (Figma's "parameters"). */
class PluginParameter(val key: String, val name: String, val about: String, val optional: Boolean, val free: Boolean)

/** An entry of a plugin's menu; a line between entries has no [command] and no [inside]. */
class PluginCommand(val name: String, val command: String?, val inside: List<PluginCommand>, val parameters: List<PluginParameter>, val line: Boolean = false)

/** What a manifest.json says. */
class PluginManifest(val json: JsonObject) {
    val name: String = json.s("name")?.trim()?.ifBlank { null } ?: tr("Plugin", "Плагин")
    val figmaId: String? = json.s("id")?.trim()?.ifBlank { null }
    val main: String? = json.s("main")?.trimPath()
    val about: String = json.s("description").orEmpty()
    /** Pages by their names; a single one is under "". */
    val ui: Map<String, String> = when (val u = json["ui"]) { is JsonObject -> u.entries.mapNotNull { (k, v) -> v.str()?.let { k to it.trimPath() } }.toMap(); else -> u.str()?.let { mapOf("" to it.trimPath()) }.orEmpty() }
    val parameters: List<PluginParameter> = parametersOf(json["parameters"])
    val menu: List<PluginCommand> = json["menu"].arr().mapNotNull { it.obj() }.map(::commandOf)
    /** The addresses it says it speaks with; null: it says nothing, "none" is an empty list. */
    val network: List<String>? = json["networkAccess"].obj()?.get("allowedDomains")?.arr()?.mapNotNull { it.str() }?.filter { it != "none" }

    private fun parametersOf(e: JsonElement?) = e.arr().mapNotNull { it.obj() }.mapNotNull { p -> p.s("key")?.let { PluginParameter(it, p.s("name") ?: it, p.s("description").orEmpty(), p.b("optional") == true, p.b("allowFreeform") == true) } }
    private fun commandOf(o: JsonObject): PluginCommand = PluginCommand(o.s("name").orEmpty(), o.s("command"), o["menu"].arr().mapNotNull { it.obj() }.map(::commandOf), parametersOf(o["parameters"]), o.b("separator") == true)

    companion object {
        @OptIn(ExperimentalSerializationApi::class)
        private val lenient = Json { isLenient = true; allowTrailingComma = true; allowComments = true; ignoreUnknownKeys = true }
        fun read(text: String): PluginManifest? = runCatching { PluginManifest(lenient.parseToJsonElement(text.trimStart('\uFEFF')) as JsonObject) }.getOrNull()
        private fun String.trimPath() = replace('\\', '/').removePrefix("./").trimStart('/')
    }
}

/** A plugin on this device: its files by their paths, manifest.json among them. */
@Serializable
data class Plugin(
    val id: String,
    val files: Map<String, String>,
    /** Written here, in the app. */
    val made: Boolean = false,
    /** Where it was got from: a link, a file's name. */
    val from: String = "",
    /** A folder on the computer it is read from anew each time it runs (a plugin being written there). */
    val folder: String = "",
    val added: Long = 0L,
    val used: Long = 0L,
    /** One of the app's own examples, by its name; edited or not. */
    val sample: String = "",
) {
    val manifest: PluginManifest by lazy { files["manifest.json"]?.let(PluginManifest::read) ?: PluginManifest(JsonObject(emptyMap())) }
    val name: String get() = manifest.name
    val code: String get() = manifest.main?.let { files[it] }.orEmpty()
    val html: String get() = manifest.ui[""]?.let { files[it] }.orEmpty()
}

/** The person's plugins. They stay on this device, each in a file of its own. */
object PluginStore {
    private val dir get() = appDataDir() + "/plugins"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    var all by mutableStateOf<List<Plugin>>(emptyList())
        private set
    private var loaded = false
    /** Run last, to run again. */
    var last by mutableStateOf<Pair<String, String?>?>(null)

    fun ensure() {
        if (loaded) return
        loaded = true
        all = listFileNames(dir).filter { it.endsWith(".plugin.json") }.mapNotNull { f -> readTextFile("$dir/$f")?.let { runCatching { json.decodeFromString(Plugin.serializer(), it) }.getOrNull() } }.sortedByDescending { maxOf(it.added, it.used) }
    }
    fun find(id: String): Plugin? { ensure(); return all.firstOrNull { it.id == id } }

    fun save(p: Plugin) {
        ensure()
        all = if (all.any { it.id == p.id }) all.map { if (it.id == p.id) p else it } else listOf(p) + all
        writeTextFile("$dir/${p.id}.plugin.json", json.encodeToString(Plugin.serializer(), p))
    }

    /** Adds a plugin; one that was here already (the same Figma number, or the same name from the same place) is brought up to date and keeps what it has stored. */
    fun add(p: Plugin): Plugin {
        ensure()
        val old = all.firstOrNull { o -> p.manifest.figmaId?.let { it == o.manifest.figmaId } == true && !o.made || o.name == p.name && o.from == p.from && p.from.isNotEmpty() }
        val made = p.copy(id = old?.id ?: app.maket.model.newId(), added = nowMillis(), used = old?.used ?: 0L)
        save(made)
        return made
    }

    fun remove(id: String) { all = all.filter { it.id != id }; deleteFile("$dir/$id.plugin.json"); deleteFile("$dir/$id.data.json") }
    fun touched(id: String, command: String?) { find(id)?.let { save(it.copy(used = nowMillis())) }; last = id to command }

    fun stored(id: String): MutableMap<String, String> = readTextFile("$dir/$id.data.json")?.let { runCatching { json.decodeFromString(kotlinx.serialization.serializer<Map<String, String>>(), it) }.getOrNull() }.orEmpty().toMutableMap()
    fun store(id: String, m: Map<String, String>) = writeTextFile("$dir/$id.data.json", json.encodeToString(kotlinx.serialization.serializer<Map<String, String>>(), m))
}

/** A manifest for a plugin that came without one. */
internal fun manifestText(name: String, main: String, ui: String?): String = pretty.encodeToString(JsonObject.serializer(), buildJsonObject {
    put("name", name); put("api", "1.0.0"); put("main", main); if (ui != null) put("ui", ui); put("editorType", JsonArray(listOf(JsonPrimitive("figma"))))
})
private val pretty = Json { prettyPrint = true; prettyPrintIndent = "  " }
