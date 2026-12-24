// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import app.maket.model.Node
import app.maket.model.Page
import app.maket.model.flipTone
import app.maket.model.flippedTheme
import app.maket.model.lightness
import app.maket.model.look
import app.maket.model.mirrorIds
import app.maket.model.newId
import app.maket.model.retargeted
import app.maket.model.unlinked
import app.maket.model.variationBase
import app.maket.model.variationSet
import app.maket.model.withLook
import app.maket.model.withVariables
import app.maket.platform.nowMillis
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.tr

/** How a new variation starts out. */
enum class VariationStart { SAME, DARK, LIGHT }

/** The pages of the current page's set of variations (main page first); empty when it has none. */
val EditorState.variations: List<Page> get() = document.pages.variationSet(page)

/** The current page is a variation (not the main page of its set). */
val EditorState.onVariation: Boolean get() = page.variantOf != null && document.pages.any { it.id == page.variantOf }

/** What a page is called within its set. */
fun Page.themeName(): String = theme.ifBlank { name }

/** The current page reads as dark. */
fun EditorState.pageIsDark(): Boolean = page.nodes.lightness() < 0.5f

/** A name for a new variation that the set doesn't have yet. */
fun EditorState.suggestedVariationName(start: VariationStart): String {
    val taken = variations.map { it.themeName().lowercase() }.toSet()
    val base = when (start) {
        VariationStart.DARK -> tr("Dark", "Тёмная")
        VariationStart.LIGHT -> tr("Light", "Светлая")
        VariationStart.SAME -> tr("Variation", "Вариация")
    }
    if (base.lowercase() !in taken) return base
    var i = 2
    while ("$base $i".lowercase() in taken) i++
    return "$base $i"
}

/**
 * A new variation of the current page: a copy that keeps the same layout as the page from now on, with its own look.
 * [modeId]: the variable mode its screens take (Figma's Light / Dark modes), if the file has modes.
 */
fun EditorState.createVariation(name: String, start: VariationStart, modeId: String? = null) {
    finishTextEditing()
    val src = page
    val baseId = document.pages.variationBase(src)?.id ?: src.id
    checkpoint()
    val ids = src.nodes.associate { it.id to newId() }
    val flip = when (start) {
        VariationStart.SAME -> false
        VariationStart.DARK -> !pageIsDark()
        VariationStart.LIGHT -> pageIsDark()
    }
    val nodes = src.nodes.map { n ->
        var c = n.copy(
            id = ids.getValue(n.id),
            twin = if (src.id == baseId) n.id else (n.twin ?: n.id),
            parentId = n.parentId?.let { ids[it] ?: it },
            isComponent = false, isComponentSet = false, componentProps = emptyList(),
        ).retargeted(ids)
        if (flip) c = c.flippedTheme()
        if (modeId != null && c.parentId == null) c = c.copy(varMode = modeId)
        c
    }.withVariables(document.varModes, document.colorVars)
    val label = name.trim().ifBlank { suggestedVariationName(start) }
    val basePage = document.pages.first { it.id == baseId }
    val p = Page(
        id = newId(),
        name = basePage.name + " · " + label,
        nodes = nodes,
        background = if (flip && src.background != 0L) flipTone(src.background) else src.background,
        protoBg = src.protoBg,
        protoDevice = src.protoDevice,
        protoEdge = src.protoEdge,
        variantOf = baseId,
        theme = label,
        flipped = flip != (src.flipped && src.id != baseId),
    )
    // The main page gets a name in the set too, the first time (Light or Dark, by what it looks like)
    val baseTheme = basePage.theme.ifBlank {
        if (basePage.nodes.lightness() < 0.5f) tr("Dark", "Тёмная") else tr("Light", "Светлая")
    }.let { if (it.equals(label, ignoreCase = true)) tr("Main", "Основная") else it }
    val set = document.pages.filter { it.id == baseId || it.variantOf == baseId }.map { it.id }.toSet()
    val at = document.pages.indexOfLast { it.id in set } + 1
    val pages = document.pages.map { if (it.id == baseId && it.theme.isBlank()) it.copy(theme = baseTheme) else it }.toMutableList()
    pages.add(at, p)
    document = document.copy(pages = pages, updatedAt = nowMillis())
    switchVariation(p.id)
    Haptics.play(Haptic.CONFIRM)
}

/** Shows another page of the set in place: same view, the same layers stay selected. */
fun EditorState.switchVariation(id: String) {
    if (id == pageId) return
    val to = document.pages.firstOrNull { it.id == id } ?: return
    finishTextEditing()
    val sel = mirrorIds(selection, page.nodes, to.nodes)
    pageId = id
    selection = sel
    Haptics.play(Haptic.TICK)
}

/** Steps to the next / previous page of the set (wraps around). */
fun EditorState.cycleVariation(dir: Int) {
    val set = variations
    if (set.size < 2) return
    val i = set.indexOfFirst { it.id == pageId }.coerceAtLeast(0)
    switchVariation(set[(i + dir).mod(set.size)].id)
}

/** The main page's layer that [n] (on a variation) mirrors. */
fun EditorState.twinOf(n: Node): Node? {
    val baseId = page.variantOf ?: return null
    val id = n.twin ?: return null
    return document.pages.firstOrNull { it.id == baseId }?.nodes?.firstOrNull { it.id == id }
}

/** Selected layers of this variation whose look is their own (differs from the main page). */
fun EditorState.ownLookLayers(): List<Node> {
    if (!onVariation) return emptyList()
    val baseId = page.variantOf ?: return emptyList()
    val base = document.pages.firstOrNull { it.id == baseId }?.nodes?.associateBy { it.id } ?: return emptyList()
    return selectedNodes.filter { n -> n.twin?.let { base[it] }?.let { it.look() != n.look() } == true }
}

/** Gives the selected layers the main page's look again. */
fun EditorState.resetLookToMain() {
    if (!onVariation) return
    val baseId = page.variantOf ?: return
    val base = document.pages.firstOrNull { it.id == baseId }?.nodes?.associateBy { it.id } ?: return
    updateSelected { n -> n.twin?.let { base[it] }?.let { n.withLook(it.look()) } ?: n }
    Haptics.play(Haptic.CONFIRM)
}

/** Renames a page within its set. */
fun EditorState.renameVariation(id: String, theme: String) {
    val t = theme.trim()
    if (t.isEmpty()) return
    checkpoint()
    document = document.copy(pages = document.pages.map { if (it.id == id) it.copy(theme = t) else it }, updatedAt = nowMillis())
}

/** Makes a variation a page of its own: it stops following the main page. */
fun EditorState.unlinkVariation(id: String) {
    checkpoint()
    document = document.copy(pages = document.pages.unlinked(id), updatedAt = nowMillis())
    toast(tr("The page no longer follows its main page", "Страница больше не повторяет основную"))
}
