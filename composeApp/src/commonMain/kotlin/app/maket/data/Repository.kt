// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.data

import app.maket.platform.nowMillis

import app.maket.model.Document
import app.maket.model.DocumentMeta
import app.maket.platform.appDataDir
import app.maket.platform.deleteFile
import app.maket.platform.ioDispatcher
import app.maket.platform.listFileNames
import app.maket.platform.fromBytes
import app.maket.platform.readBinaryFile
import app.maket.platform.readTextFile
import app.maket.platform.toBytes
import app.maket.platform.writeWhole
import app.maket.platform.writeTextFile
import app.maket.ui.theme.ThemeMode
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val snapToPixels: Boolean = true,
    val smartGuides: Boolean = true,
    val showHints: Boolean = true,
    val showFrameNames: Boolean = true,
    val language: app.maket.ui.AppLanguage = app.maket.ui.AppLanguage.EN,
    val haptics: Boolean = true,
    val seeded: Boolean = false,
    val uiScale: Float = 0.92f,
    /** The update version whose banner on the home screen was closed. */
    val dismissedUpdate: String = "",
    /** Desktop side panels, in dp (dragged by their edges). */
    val layersWidth: Float = 272f,
    val propertiesWidth: Float = 320f,
    /** The prototype mode's first-steps card was closed. */
    val protoCoachDone: Boolean = false,
    val motionCoachDone: Boolean = false,
    /** Interface design: false = Material 3 (strict, calm), true = Material 3 Expressive. */
    val expressiveUi: Boolean = true,
    /** The bottom bar as set up by the user: button ids in order, for the tools and for a selected layer; empty = standard. */
    val barTools: List<String> = emptyList(),
    val barActions: List<String> = emptyList(),
    /** First steps on the canvas: a bit for each one done; 32 = not for whoever used the app before they existed, 33 = over. */
    val lesson: Int = 32,
    /** Library components: the starred ones and the last ones placed (keys, newest first). */
    val favorites: List<String> = emptyList(),
    val recents: List<String> = emptyList(),
    /** The same for icons: the pack's letter and the name ("m/home", "i/house", "b/heart", "my/…"). */
    val iconFavorites: List<String> = emptyList(),
    val iconRecents: List<String> = emptyList(),
    /** An AI may work in the open design (see [app.maket.mcp.Mcp]); the key is part of the address. */
    val mcp: Boolean = false,
    val mcpKey: String = "",
)

object Repository {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        coerceInputValues = true
    }

    private val docsDir get() = appDataDir() + "/docs"
    private val settingsPath get() = appDataDir() + "/settings.json"
    private fun docPath(id: String) = "$docsDir/$id.json"
    private fun metaPath(id: String) = "$docsDir/$id.meta"

    suspend fun listDocuments(): List<DocumentMeta> = withContext(ioDispatcher) {
        listFileNames(docsDir)
            .filter { it.endsWith(".meta") }
            .mapNotNull { name ->
                readTextFile("$docsDir/$name")?.let {
                    runCatching { json.decodeFromString(DocumentMeta.serializer(), it) }.getOrNull()
                }
            }
            .sortedByDescending { it.updatedAt }
    }

    suspend fun load(id: String): Document? = withContext(ioDispatcher) {
        readBinaryFile(docPath(id))?.let { runCatching { json.fromBytes(Document.serializer(), it).healed() }.getOrNull() }
    }

    private val writeLock = Mutex()

    suspend fun save(doc: Document) = withContext(ioDispatcher) {
        val clean = doc.pruned()
        writeLock.withLock {
            writeWhole(docPath(clean.id), json.toBytes(Document.serializer(), clean))
            writeTextFile(metaPath(clean.id), json.encodeToString(DocumentMeta.serializer(), DocumentMeta(clean.id, clean.name, clean.updatedAt)))
            snapshot(clean)
        }
    }

    private fun versionsDir(id: String) = appDataDir() + "/versions/$id"

    /** Version history: a copy every 10 minutes of editing, the last 15 kept. */
    private fun snapshot(doc: Document, always: Boolean = false) {
        val dir = versionsDir(doc.id)
        val stamps = listFileNames(dir).mapNotNull { it.removeSuffix(".json").takeIf { n -> n != it }?.toLongOrNull() }.sorted()
        val now = nowMillis()
        if (!always && stamps.isNotEmpty() && now - stamps.last() < 10 * 60_000L) return
        writeWhole("$dir/$now.json", json.toBytes(Document.serializer(), doc))
        (stamps + now).dropLast(15).forEach { deleteFile("$dir/$it.json") }
    }

    /** Puts [doc] into its version history right now (something is about to replace it). */
    suspend fun keepVersion(doc: Document) = withContext(ioDispatcher) { writeLock.withLock { snapshot(doc.pruned(), always = true) } }

    /** Saved versions of a file, newest first (times in ms). */
    suspend fun listVersions(id: String): List<Long> = withContext(ioDispatcher) {
        listFileNames(versionsDir(id)).mapNotNull { it.removeSuffix(".json").takeIf { n -> n != it }?.toLongOrNull() }.sortedDescending()
    }

    /** When each design was made, changed and copied into its history (those in the trash too). */
    internal fun traces(): List<PastTime.Trace> {
        fun of(meta: String, doc: String): PastTime.Trace? {
            val m = readTextFile(meta)?.let { runCatching { json.decodeFromString(DocumentMeta.serializer(), it) }.getOrNull() } ?: return null
            val stamps = listFileNames(versionsDir(m.id)).mapNotNull { it.removeSuffix(".json").toLongOrNull() }
            // (the design itself isn't read: it says when it was made near its end, and may be big)
            val made = app.maket.platform.fileEnd(doc, 400)?.let { Regex("\"createdAt\":(\\d{10,})").find(it)?.groupValues?.get(1)?.toLongOrNull() } ?: 0L
            return PastTime.Trace(m.id, made, m.updatedAt, stamps, stamps.size >= 15)
        }
        return listFileNames(docsDir).filter { it.endsWith(".meta") }.mapNotNull { of("$docsDir/$it", "$docsDir/" + it.removeSuffix(".meta") + ".json") } +
            listFileNames(trashDir).filter { it.endsWith(".meta") }.mapNotNull { of("$trashDir/$it", "$trashDir/" + it.removeSuffix(".meta") + ".json") }
    }

    suspend fun loadVersion(id: String, stamp: Long): Document? = withContext(ioDispatcher) {
        readTextFile("${versionsDir(id)}/$stamp.json")?.let { runCatching { json.decodeFromString(Document.serializer(), it) }.getOrNull() }
    }

    private val trashDir get() = appDataDir() + "/trash"

    /** Moves a file to the trash (kept 30 days, restorable). */
    suspend fun delete(id: String) = withContext(ioDispatcher) {
        val doc = readTextFile(docPath(id))
        val meta = readTextFile(metaPath(id))?.let { runCatching { json.decodeFromString(DocumentMeta.serializer(), it) }.getOrNull() }
        if (doc != null && meta != null) {
            writeTextFile("$trashDir/$id.json", doc)
            writeTextFile("$trashDir/$id.meta", json.encodeToString(TrashedMeta.serializer(), TrashedMeta(meta.id, meta.name, meta.updatedAt, nowMillis())))
        }
        deleteFile(docPath(id))
        deleteFile(metaPath(id))
    }

    /** Files in the trash, newest deletion first; ones older than 30 days are removed for good. */
    suspend fun listTrash(): List<TrashedMeta> = withContext(ioDispatcher) {
        val limit = nowMillis() - 30L * 24 * 3600 * 1000
        listFileNames(trashDir).filter { it.endsWith(".meta") }.mapNotNull { name ->
            readTextFile("$trashDir/$name")?.let { runCatching { json.decodeFromString(TrashedMeta.serializer(), it) }.getOrNull() }
        }.filter { m ->
            if (m.deletedAt < limit) { deleteFile("$trashDir/${m.id}.json"); deleteFile("$trashDir/${m.id}.meta"); false } else true
        }.sortedByDescending { it.deletedAt }
    }

    suspend fun loadTrashed(id: String): Document? = withContext(ioDispatcher) {
        readTextFile("$trashDir/$id.json")?.let { runCatching { json.decodeFromString(Document.serializer(), it) }.getOrNull() }
    }

    /** Puts a file back where it was. */
    suspend fun restore(id: String) = withContext(ioDispatcher) {
        val doc = readTextFile("$trashDir/$id.json") ?: return@withContext
        val m = readTextFile("$trashDir/$id.meta")?.let { runCatching { json.decodeFromString(TrashedMeta.serializer(), it) }.getOrNull() } ?: return@withContext
        writeTextFile(docPath(id), doc)
        writeTextFile(metaPath(id), json.encodeToString(DocumentMeta.serializer(), DocumentMeta(m.id, m.name, m.updatedAt)))
        deleteFile("$trashDir/$id.json")
        deleteFile("$trashDir/$id.meta")
    }

    suspend fun deleteForever(id: String) = withContext(ioDispatcher) {
        deleteFile("$trashDir/$id.json")
        deleteFile("$trashDir/$id.meta")
    }

    fun loadSettings(): AppSettings =
        readTextFile(settingsPath)?.let { runCatching { json.decodeFromString(AppSettings.serializer(), it) }.getOrNull() ?: AppSettings() }
            // (nobody has been here yet: the first steps wait on the canvas)
            ?: AppSettings(lesson = 0)

    suspend fun saveSettings(s: AppSettings) = withContext(ioDispatcher) {
        writeTextFile(settingsPath, json.encodeToString(AppSettings.serializer(), s))
    }
}

@kotlinx.serialization.Serializable
data class TrashedMeta(val id: String, val name: String, val updatedAt: Long, val deletedAt: Long)

/** Drops embedded images no longer used by any node. */
fun Document.pruned(): Document {
    if (images.isEmpty()) return this
    // A picture is used by an image layer or by an image fill (any fill, any stroke paint)
    fun refs(n: app.maket.model.Node) = listOfNotNull(n.imageId) + n.fills.mapNotNull { it.imageId } + n.strokes.mapNotNull { it.paint?.imageId }
    val used = (pages.flatMap { p -> p.nodes.flatMap { refs(it) } } + components.flatMap { c -> c.nodes.flatMap { refs(it) } }).toSet()
    return if (images.keys.all { it in used }) this else copy(images = images.filterKeys { it in used })
}

/** Holds the document being edited so it can be flushed when the app goes to background / closes. */
object AppLifecycle {
    var pending: Document? = null

    suspend fun flush() {
        TimeSpent.save()
        val d = pending ?: return
        pending = null
        Repository.save(d)
    }
}
