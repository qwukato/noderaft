// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

import app.maket.editor.EditorState
import app.maket.model.Document
import app.maket.model.Node
import app.maket.model.withVariationsSynced
import app.maket.platform.nowMillis

/**
 * What a plugin has made of the design joins the one on the screen: [base] is what it began from, [made] what came of it. Whatever the person
 * has changed meanwhile stays, layer by layer. [step]: a new step to undo.
 */
fun EditorState.takeDesign(base: Document, made: Document, step: Boolean) {
    if (editingTextId != null) finishTextEditing()
    val now = document
    val whole = if (now === base) made else joined(base, made, now)
    if (step || !canUndo) checkpoint()
    var pages = whole.pages
    for (p in whole.pages) if (now.pages.firstOrNull { it.id == p.id }.let { it != null && it !== p && it.nodes !== p.nodes }) pages = pages.withVariationsSynced(p.id, now.pages, whole.varModes, whole.colorVars)
    document = whole.copy(pages = pages, updatedAt = nowMillis())
    if (document.pages.none { it.id == pageId }) pageId = document.pages.first().id
    val ids = page.nodes.mapTo(HashSet()) { it.id }
    if (selection.any { it !in ids }) selection = selection.filterTo(LinkedHashSet()) { it in ids }
}

private fun joined(base: Document, made: Document, now: Document): Document {
    fun <T> pick(b: T, m: T, n: T): T = if (m !== b) m else n
    val b = base.pages.associateBy { it.id }; val n = now.pages.associateBy { it.id }
    val pages = made.pages.mapNotNull { p ->
        val was = b[p.id] ?: return@mapNotNull p // the plugin's own new page
        val cur = n[p.id] ?: return@mapNotNull null // removed by hand
        if (p === was) cur else if (cur === was) p else {
            val q = if (p.name != was.name || p.background != was.background || p.flows != was.flows) p.copy(nodes = cur.nodes) else cur
            q.copy(nodes = layers(was.nodes, p.nodes, cur.nodes))
        }
    } + now.pages.filter { it.id !in b }
    return now.copy(
        name = now.name, pages = pages.ifEmpty { now.pages }, images = if (made.images !== base.images) now.images + made.images else now.images, styles = pick(base.styles, made.styles, now.styles),
        varModes = pick(base.varModes, made.varModes, now.varModes), colorVars = pick(base.colorVars, made.colorVars, now.colorVars), pluginData = pick(base.pluginData, made.pluginData, now.pluginData),
    )
}

private fun layers(base: List<Node>, made: List<Node>, now: List<Node>): List<Node> {
    if (made === base) return now
    val b = base.associateBy { it.id }; val m = made.associateBy { it.id }
    val out = ArrayList<Node>(now.size + 16)
    for (n in now) { val x = m[n.id]; if (x == null) { if (n.id !in b) out += n } else out += if (x !== b[n.id]) x else n }
    // New ones go after the one they follow in the plugin's order
    val at = HashMap<String, Int>(); out.forEachIndexed { i, n -> at[n.id] = i }
    var before: String? = null
    val adds = LinkedHashMap<String?, ArrayList<Node>>()
    for (n in made) { if (n.id in b) before = n.id.takeIf { it in at } ?: before else adds.getOrPut(before) { ArrayList() } += n }
    if (adds.isEmpty()) return out
    val all = ArrayList<Node>(out.size + 16)
    adds[null]?.let { all += it }
    for (n in out) { all += n; adds[n.id]?.let { all += it } }
    val ids = all.mapTo(HashSet()) { it.id }
    return all.map { if (it.parentId != null && it.parentId !in ids) it.copy(parentId = null) else it }
}
