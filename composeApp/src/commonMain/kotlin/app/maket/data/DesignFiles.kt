// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.data

import app.maket.model.Document
import app.maket.model.Node
import app.maket.model.Page
import app.maket.model.newId
import app.maket.platform.fromBytes
import app.maket.platform.nowMillis
import app.maket.platform.toBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** .noderaft files: a design as it travels through messengers, cables and Wi-Fi. */
object DesignFiles {
    /** The design with everything it needs inside, ready to be sent. */
    suspend fun pack(doc: Document): ByteArray {
        val whole = VideoStore.packed(doc)
        return withContext(Dispatchers.Default) { Repository.json.toBytes(Document.serializer(), whole) }
    }

    /** What [bytes] hold, or null when it isn't a design. Whatever is broken inside is put right, so it always opens. */
    suspend fun read(bytes: ByteArray): Document? = withContext(Dispatchers.Default) {
        // (some apps put a byte order mark in front)
        val bom = bytes.size > 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        val b = if (bom) bytes.copyOfRange(3, bytes.size) else bytes
        val first = b.take(64).firstOrNull { it > 32 }
        if (first != '{'.code.toByte()) return@withContext null
        runCatching { Repository.json.fromBytes(Document.serializer(), b).healed() }.getOrNull()
    }

    /**
     * Saves a design that came from elsewhere: a newer one replaces ours (ours stays in the version history), an older one
     * is kept as a copy named after [from]. Returns what was saved.
     */
    suspend fun accept(sent: Document, from: String): Document {
        // What is being edited right now is saved first: the two are compared as they are, and nothing is written over the new one
        AppLifecycle.flush()
        val doc = VideoStore.unpacked(sent.healed())
        val mine = Repository.load(doc.id)
        if (mine != null && doc.updatedAt < mine.updatedAt) {
            val copy = doc.copy(id = newId(), name = "${doc.name} ($from)", updatedAt = nowMillis())
            Repository.save(copy)
            return copy
        }
        if (mine != null && mine != doc) Repository.keepVersion(mine)
        Repository.save(doc)
        return doc
    }
}

private fun Float.fine(limit: Float = 1_000_000f) = !isNaN() && this <= limit && this >= -limit

/**
 * The same design without what no editor could show: layers twice under one id, inside each other in a circle, sizes without end, a file without pages. An intact design comes back as the very same object.
 */
fun Document.healed(): Document {
    // The id names files: nothing but letters, digits and dashes
    val safe = id.isNotEmpty() && id.length <= 80 && id.all { it.isLetterOrDigit() || it == '-' || it == '_' }
    val ids = HashSet<String>()
    var changed = false
    val ps = pages.map { p ->
        val nodes = p.nodes.healedNodes()
        if (nodes === p.nodes && ids.add(p.id)) p else {
            changed = true
            p.copy(id = if (nodes !== p.nodes && ids.add(p.id)) p.id else newId().also { ids.add(it) }, nodes = nodes)
        }
    }
    val comps = components.map { c -> val n = c.nodes.healedNodes(); if (n === c.nodes) c else { changed = true; c.copy(nodes = n) } }
    if (safe && !changed && ps.isNotEmpty()) return this
    return copy(id = if (safe) id else newId(), pages = ps.ifEmpty { listOf(Page(newId(), "Page 1")) }, components = comps)
}

private fun List<Node>.healedNodes(): List<Node> {
    val byId = HashMap<String, Node>(size * 2)
    var bad = false
    for (n in this) {
        if (byId.put(n.id, n) != null) bad = true
        if (!(n.x.fine() && n.y.fine() && n.w.fine() && n.h.fine() && n.w >= 0f && n.h >= 0f && n.rotation.fine())) bad = true
    }
    // Every chain of parents has to end; ones already walked aren't walked again
    val ends = HashSet<String>()
    val cut = HashSet<String>()
    for (n in this) {
        if (n.parentId == null || n.id in ends) continue
        val way = LinkedHashSet<String>()
        var at: Node? = n
        while (at != null && at.id !in ends) {
            if (!way.add(at.id)) { cut += at.id; break }
            at = at.parentId?.let { byId[it] }
        }
        ends += way
    }
    if (!bad && cut.isEmpty()) return this
    val seen = HashSet<String>()
    return filter { seen.add(it.id) }.map { n ->
        fun fix(v: Float, or: Float) = if (v.fine()) v else or
        val w = fix(n.w, 100f).coerceAtLeast(0f); val h = fix(n.h, 100f).coerceAtLeast(0f)
        val out = n.id in cut
        if (!out && n.x.fine() && n.y.fine() && w == n.w && h == n.h && n.rotation.fine()) n
        else n.copy(parentId = if (out) null else n.parentId, x = fix(n.x, 0f), y = fix(n.y, 0f), w = w, h = h, rotation = fix(n.rotation, 0f))
    }
}
