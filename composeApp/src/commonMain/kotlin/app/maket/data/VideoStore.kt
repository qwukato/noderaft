// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.data

import app.maket.model.Document
import app.maket.model.newId
import app.maket.platform.appDataDir
import app.maket.platform.deleteFile
import app.maket.platform.fileSize
import app.maket.platform.ioDispatcher
import app.maket.platform.isDesktopPlatform
import app.maket.platform.listFileNames
import app.maket.platform.readBinaryFile
import app.maket.platform.readTextFile
import app.maket.platform.writeBinaryFile
import kotlinx.coroutines.withContext
import kotlin.io.encoding.Base64

/**
 * Videos lie beside the designs as files of their own: a design only names them, so opening, saving and undoing never carry
 * them along. They are put inside only when a design leaves this device ([packed]) and taken out where it arrives ([unpacked]).
 */
object VideoStore {
    private val dir get() = appDataDir() + "/videos"
    fun path(file: String): String = "$dir/$file"
    fun has(file: String): Boolean = fileSize(path(file)) > 0L
    /** A new name with the ending of the file it is for. */
    fun fresh(extension: String): String = newId() + "." + extension.lowercase().filter { it.isLetterOrDigit() }.take(5).ifEmpty { "mp4" }

    /** Arrived since the start: their designs may not be saved yet, so [sweep] leaves them alone. */
    private val arrived = kotlinx.coroutines.flow.MutableStateFlow(emptySet<String>())

    /** How much video a design may carry inside itself: more would not fit into a phone's memory in one piece. */
    private val carry: Long get() = if (isDesktopPlatform) 160_000_000L else 32_000_000L

    private fun Document.videoFiles(): Set<String> =
        (pages.flatMap { it.nodes } + components.flatMap { it.nodes }).flatMapTo(LinkedHashSet()) { n -> listOfNotNull(n.video?.file) + n.timeline?.sounds.orEmpty().map { it.file } }

    /** The design with its videos inside, for sending; the ones that don't fit stay out (their first picture goes along). */
    suspend fun packed(doc: Document): Document = withContext(ioDispatcher) {
        var room = carry
        val inside = LinkedHashMap<String, String>()
        for (f in doc.videoFiles().sortedBy { fileSize(path(it)) }) {
            val size = fileSize(path(f))
            if (size <= 0L || size > room) continue
            val bytes = readBinaryFile(path(f)) ?: continue
            inside[f] = Base64.Default.encode(bytes)
            room -= size
        }
        if (inside.isEmpty()) doc else doc.copy(videos = inside)
    }

    /** A design that came from elsewhere: its videos go to the video folder. */
    suspend fun unpacked(doc: Document): Document {
        if (doc.videos.isEmpty()) return doc
        arrived.value += doc.videos.keys
        return withContext(ioDispatcher) {
            doc.videos.forEach { (name, data) ->
                val safe = name.filter { it.isLetterOrDigit() || it == '.' }
                if (safe == name && !has(name)) runCatching { Base64.Default.decode(data) }.getOrNull()?.let { writeBinaryFile(path(name), it) }
            }
            doc.copy(videos = emptyMap())
        }
    }

    /** Videos no design, version or trashed file names any more. Only at the start, before anything is open (undo may still need one). */
    suspend fun sweep() = withContext(ioDispatcher) {
        val left = listFileNames(dir).toMutableSet()
        if (left.isEmpty()) return@withContext
        val base = appDataDir()
        val files = listFileNames("$base/docs").map { "$base/docs/$it" } + listFileNames("$base/trash").map { "$base/trash/$it" } +
            listFileNames("$base/versions").flatMap { d -> listFileNames("$base/versions/$d").map { "$base/versions/$d/$it" } }
        for (f in files) {
            if (left.isEmpty()) return@withContext
            if (!f.endsWith(".json")) continue
            val text = readTextFile(f) ?: continue
            left.removeAll { it in text }
        }
        (left - arrived.value).forEach { deleteFile(path(it)) }
    }
}
