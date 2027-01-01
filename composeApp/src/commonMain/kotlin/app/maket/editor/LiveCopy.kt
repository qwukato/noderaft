// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import app.maket.model.Document
import app.maket.model.ImageScale
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.model.bounds
import app.maket.model.center
import app.maket.model.copySubtrees
import app.maket.model.descendantIds
import app.maket.model.newId
import app.maket.model.rotateSubtree
import app.maket.model.scaledContent
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.tr
import kotlin.math.max
import kotlin.math.min

/*
 * Live copies: a layer that shows another one — a screen, as a rule — as it is at the moment, at any size and in any
 * outline. There is one design; the copy is a window onto it and follows every change. (The screen of a device placed as
 * an object is such a window too.)
 */

/** The layer a live copy shows and the page's layers it lives among: this page first, then the file's others. */
internal fun RenderEnv.liveSource(id: String, tree: Map<String?, List<Node>>): Pair<Node, Map<String?, List<Node>>>? {
    if (id.isEmpty()) return null
    tree[null]?.firstOrNull { it.id == id }?.let { return it to tree }
    for (l in tree.values) for (n in l) if (n.id == id) return n to tree
    for (p in pages) p.nodes.firstOrNull { it.id == id }?.let { return it to pageTree(p) }
    return null
}

/** Where [r] (what is shown) lands in the live copy: filling it from its top, or whole with room left over. */
internal fun Node.livePlace(r: Rect): Rect {
    val kx = w / r.width; val ky = h / r.height
    val k = if (imageScale == ImageScale.FIT) min(kx, ky) else max(kx, ky)
    val left = x + (w - r.width * k) / 2f
    val top = if (imageScale == ImageScale.FIT) y + (h - r.height * k) / 2f else y
    return Rect(left, top, left + r.width * k, top + r.height * k)
}

/** Paints what [node] shows, inside its outline [path]. A copy of a screen that is itself on that screen shows nothing the second time. */
internal fun DrawScope.drawLive(node: Node, path: Path, tree: Map<String?, List<Node>>, env: RenderEnv, alpha: Float) {
    val id = node.liveOf ?: return
    if (id in env.liveInside) return
    val (src, from) = env.liveSource(id, tree) ?: return
    val r = src.bounds()
    if (r.width < 0.5f || r.height < 0.5f || node.w < 0.5f || node.h < 0.5f) return
    val to = node.livePlace(r)
    val k = if (r.width > 0.001f) to.width / r.width else if (r.height > 0.001f) to.height / r.height else return
    clipPath(path) {
        withTransform({
            translate(to.left, to.top)
            scale(k, k, Offset.Zero)
            translate(-r.left, -r.top)
        }) { drawNode(if (src.visible) src else src.copy(visible = true), from, env.forLive(id, k), alpha) }
    }
}

/** Everything whose change changes what [node] shows (compared by identity). */
internal fun RenderEnv.liveParts(node: Node, tree: Map<String?, List<Node>>): List<Node> {
    val (src, from) = liveSource(node.liveOf ?: return emptyList(), tree) ?: return emptyList()
    val out = ArrayList<Node>()
    fun add(n: Node) { out += n; from[n.id]?.forEach(::add) }
    add(src)
    return out
}

/** [node] as ordinary layers: what it shows, copied at its size, in a frame of its outline (or under a mask, for a drawn one). */
internal fun Node.unrolled(src: Node, among: List<Node>): List<Node> {
    // (a line has no height: nothing is divided by nothing)
    val r = src.bounds().let { androidx.compose.ui.geometry.Rect(it.left, it.top, maxOf(it.right, it.left + 0.01f), maxOf(it.bottom, it.top + 0.01f)) }
    val to = livePlace(r)
    val (copies, roots) = among.copySubtrees(listOf(src.id))
    val placed = copies.map { c -> c.scaledContent(r, to).let { if (it.id == roots.first()) it.copy(parentId = id, visible = true) else it } }
    val boxed = type == NodeType.RECT || type == NodeType.FRAME
    val made = if (boxed) listOf(copy(type = NodeType.FRAME, liveOf = null, clip = true, layout = null, lockAspect = false)) + placed
        else listOf(copy(type = NodeType.GROUP, liveOf = null, fills = emptyList(), strokes = emptyList(), effects = emptyList(), segs = emptyList(), points = emptyList(), rotation = 0f),
            copy(id = newId(), parentId = id, name = tr("Mask", "Маска"), liveOf = null, isMask = true, interactions = emptyList(), reaction = null, rotation = 0f)) + placed
    if (rotation == 0f) return made
    val inside = (made.descendantIds(id) + if (boxed) emptySet() else setOf(id)).toSet()
    return made.rotateSubtree(inside, center(), rotation)
}

/** Every live copy turned into ordinary layers, for whatever can't show one (SVG, HTML, code, Figma). */
internal fun List<Node>.withLiveUnrolled(pages: List<Page>): List<Node> {
    var list = this
    // (a copy of a screen with another copy on it: once more, but not without end)
    repeat(3) {
        if (list.none { it.liveOf != null }) return list
        val out = ArrayList<Node>(list.size)
        for (n in list) {
            val id = n.liveOf
            if (id == null) { out += n; continue }
            val among = if (list.any { it.id == id }) list else pages.firstOrNull { p -> p.nodes.any { it.id == id } }?.nodes
            val src = among?.firstOrNull { it.id == id }
            if (src == null || among.descendantIds(id).contains(n.id)) out += n.copy(liveOf = null) else out += n.unrolled(src, among)
        }
        list = out
    }
    return list.map { if (it.liveOf != null) it.copy(liveOf = null) else it }
}

internal fun Document.withLiveUnrolled(): Document =
    if (pages.none { p -> p.nodes.any { it.liveOf != null } }) this else copy(pages = pages.map { it.copy(nodes = it.nodes.withLiveUnrolled(pages)) })

/** The layer a live copy shows, wherever in the file it is. */
fun EditorState.liveSourceOf(n: Node): Node? = n.liveOf?.takeIf { it.isNotEmpty() }?.let { id -> nodeMap[id] ?: document.pages.firstNotNullOfOrNull { p -> p.nodes.firstOrNull { it.id == id } } }

/** Puts a live copy of each picked layer beside it. */
fun EditorState.addLiveCopy() = atRest {
    val roots = nodes.filter { it.id in selection && nodeMap.let { m -> it.parentId == null || it.parentId !in selection } }
    if (roots.isEmpty()) return
    val fresh = roots.map { n ->
        val b = n.bounds()
        // A copy of a copy shows the very same thing
        val of = n.liveOf?.ifEmpty { null } ?: n.id
        val name = (liveSourceOf(n) ?: n).name
        Node(
            newId(), NodeType.RECT, tr("$name · live", "$name · трансляция"), n.parentId, b.right + if (n.parentId == null) 80f else 16f, b.top, b.width, b.height,
            cornerRadius = n.cornerRadius, cornerRadii = n.cornerRadii, cornerSmoothing = n.cornerSmoothing, lockAspect = true, liveOf = of,
            absolute = n.parentId?.let { nodeMap[it] }?.layout != null,
        )
    }
    commit(nodes + fresh)
    selection = fresh.map { it.id }.toSet()
    Haptics.play(Haptic.CONFIRM)
    toast(tr("Follows every change of the original", "Повторяет все изменения оригинала"))
}

/** Turns the picked live copies into ordinary layers of their own. */
fun EditorState.unrollLive() = atRest {
    val ids = selection.filter { nodeMap[it]?.liveOf != null }.toSet()
    if (ids.isEmpty()) return
    val out = ArrayList<Node>()
    for (n in nodes) {
        val src = if (n.id in ids) liveSourceOf(n) else null
        val among = src?.let { s -> if (nodeMap[s.id] != null) nodes else document.pages.first { p -> p.nodes.any { it.id == s.id } }.nodes }
        if (src == null || among == null) out += if (n.id in ids) n.copy(liveOf = null) else n else out += n.unrolled(src, among)
    }
    commit(out)
    toast(tr("Now ordinary layers", "Теперь это обычные слои"))
}

/** Goes to what the live copy shows. */
fun EditorState.showLiveSource(n: Node) {
    val src = liveSourceOf(n) ?: return
    val page = document.pages.firstOrNull { p -> p.nodes.any { it.id == src.id } } ?: return
    showLayer(page.id, src.id)
}
