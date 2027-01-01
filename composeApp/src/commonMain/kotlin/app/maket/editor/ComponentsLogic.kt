// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import app.maket.model.LayoutDirection
import app.maket.model.Node

import app.maket.model.SavedComponent
import app.maket.model.NodeType

import app.maket.model.descendantIds
import app.maket.model.newId
import app.maket.model.normalized
import app.maket.model.rotateSubtree
import app.maket.model.scaledContent
import app.maket.model.resizeComponent
import app.maket.model.center
import app.maket.model.stretchRoom
import app.maket.model.topLevelOf
import app.maket.model.translateSubtrees
import app.maket.model.unionBounds
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.tr
import kotlin.math.roundToInt

/** Fresh ids for a copied subtree, keeping parent links inside it. */
fun List<Node>.withFreshIds(newParent: String?): List<Node> {
    val ids = associate { it.id to newId() }
    return map { n -> n.copy(id = ids.getValue(n.id), parentId = n.parentId?.let { ids[it] } ?: newParent) }
}

/** Places ready-made nodes (top-left at 0,0) at the centre of the view, inside the frame under it if any. */
fun EditorState.insertNodes(raw: List<Node>, name: String? = null, libKey: String? = null, libProps: Map<String, String> = emptyMap()) = atRest {
    if (raw.isEmpty()) return
    val prepared = fitTexts(raw.themed()).normalized()
    val roots = prepared.filter { r -> prepared.none { it.id == r.parentId } }
    val b = unionBounds(roots) ?: return
    val center = toWorld(canvasCenter())
    val frame = frameAt(center, emptySet())?.takeIf { it.layout == null || it.layout.direction == LayoutDirection.NONE }
    var dx = center.x - b.center.x
    var dy = center.y - b.center.y
    if (frame != null) {
        // Keep it inside the frame when it fits
        if (b.width <= frame.w) dx = dx.coerceIn(frame.x - b.left, frame.x + frame.w - b.right)
        if (b.height <= frame.h) dy = dy.coerceIn(frame.y - b.top, frame.y + frame.h - b.bottom)
    }
    dx = dx.roundToInt().toFloat()
    dy = dy.roundToInt().toFloat()
    val placed = prepared.withFreshIds(frame?.id).map { it.copy(x = it.x + dx, y = it.y + dy) }
    val rootIds = placed.filter { r -> placed.none { it.id == r.parentId } }.map { it.id }
    val named = if (rootIds.size == 1) placed.map { if (it.id == rootIds[0]) it.copy(name = name ?: it.name, libKey = libKey ?: it.libKey, libProps = libProps.ifEmpty { it.libProps }) else it } else placed
    commit(nodes + named)
    selection = rootIds.toSet()
    tool = Tool.SELECT
    dockOpen = false
    Haptics.play(Haptic.CONFIRM)
}

fun EditorState.insertLibraryItem(item: LibItem) {
    val p = item.param
    if (p != null) insertNodes(p.build(Offset.Zero, item.startProps()).let { b -> b.withParts(b.first { r -> b.none { it.id == r.parentId } }.id) }, libKey = p.id, libProps = item.startProps())
    // The iPhone screen is a plain frame (it resizes by its constraints), not a component
    else insertNodes(item.build(Offset.Zero), libKey = item.key.takeUnless { it == "ios-screen" || it.startsWith("oui-screen") })
    toast(tr("${item.title()} added", "Добавлено: ${item.title()}"))
    changeSettings { s -> s.copy(recents = (listOf(item.key) + s.recents.filter { it != item.key }).take(12)) }
}

/** Saves the selection to this file's component library. */
fun EditorState.saveSelectionAsComponent() = atRest {
    val map = nodeMap
    val tops = map.topLevelOf(selection).mapNotNull { map[it] }
    if (tops.isEmpty()) {
        toast(tr("Select something to make a component", "Выделите что-нибудь, чтобы создать компонент"))
        return
    }
    val all = tops.flatMap { t -> listOf(t) + nodes.filter { it.id in nodes.descendantIds(t.id) } }
    val b = unionBounds(tops) ?: return
    val local = all.map { n ->
        val p = if (tops.any { it.id == n.id }) null else n.parentId
        n.copy(x = n.x - b.left, y = n.y - b.top, parentId = p)
    }
    val name = tops.singleOrNull()?.name ?: tr("Component", "Компонент") + " ${document.components.size + 1}"
    val comp = SavedComponent(newId(), name, local, b.width, b.height)
    checkpoint()
    document = document.copy(components = document.components + comp)
    Haptics.play(Haptic.CONFIRM)
    toast(tr("“$name” saved to Components", "«$name» сохранён в компоненты"))
}

fun EditorState.insertSavedComponent(c: SavedComponent) {
    insertNodes(c.nodes, c.name)
}

fun EditorState.deleteSavedComponent(id: String) {
    checkpoint()
    document = document.copy(components = document.components.filterNot { it.id == id })
    Haptics.play(Haptic.CONFIRM)
}

fun EditorState.renameSavedComponent(id: String, name: String) {
    if (name.isBlank()) return
    checkpoint()
    document = document.copy(components = document.components.map { if (it.id == id) it.copy(name = name.trim()) else it })
}


/** Swaps a library component for another variant, keeping its place and the texts typed into it. */
fun EditorState.switchVariant(rootId: String, item: LibItem) = atRest {
    val root = nodeMap[rootId] ?: return
    val ids = setOf(rootId) + nodes.descendantIds(rootId)
    val oldTexts = nodes.filter { it.id in ids && it.type == NodeType.TEXT }.map { it.text }
    val built = item.build(Offset(root.x, root.y)).themed(root.libProps["_colors"])
    var ti = 0
    val withTexts = built.map { n ->
        if (n.type == NodeType.TEXT && ti < oldTexts.size) n.copy(text = oldTexts[ti++]) else n
    }
    val rootNew = withTexts.first { r -> withTexts.none { it.id == r.parentId } }
    val adjusted = withTexts.map { if (it.id == rootNew.id) it.copy(parentId = root.parentId, libKey = item.key, libProps = it.libProps + root.libProps.filterKeys { k -> k == "_colors" }, rotation = root.rotation, opacity = root.opacity) else it }
    val prepared = fitTexts(adjusted).normalized()
    val idx = nodes.indexOfFirst { it.id == rootId }
    val rest = nodes.filter { it.id !in ids }.toMutableList()
    val at = nodes.take(idx).count { it.id !in ids }
    rest.addAll(at, prepared)
    commit(rest)
    selection = setOf(rootNew.id)
    Haptics.play(Haptic.CONFIRM)
}

/** Selects an icon inside a component and opens the icon library to swap it. */
fun EditorState.swapIcon(iconId: String) = atRest {
    // A sheet with the icon libraries right over the properties (the layer stays as it is selected)
    iconSwapTarget = iconId
    iconSheetFor = iconId
}

/** Rebuilds a configurable component with new settings, in place. */
fun EditorState.setComponentProps(rootId: String, comp: ParamComponent, props0: Map<String, String>, coalesceKey: String?) = atRest {
    val root = nodeMap[rootId] ?: return
    // A width / height typed in the settings replaces the size it was stretched to
    var props = props0
    if (comp.drawsAtSize) {
        if (props["width"] != null && props["width"] != root.libProps["width"]) props = props - "_w"
        if (props["height"] != null && props["height"] != root.libProps["height"]) props = props - "_h"
    }
    // An indicator or a switch given another size or kind in the settings forgets the size it was pulled to
    if ((growsEvenly(comp.id, props) || growsEvenly(comp.id, root.libProps)) && listOf("size", "type", "thickness", "wavy").any { props[it] != null && props[it] != (root.libProps[it] ?: comp.defaults[it]) }) props = props - "_w" - "_h"
    // Rebuilt like an instance: what was changed inside it by hand stays (see withComponentProps)
    val rest = nodes.withComponentProps(rootId, props, ::fitTexts)
    if (coalesceKey != null) commitCoalesced(coalesceKey, rest) else commit(rest)
    selection = setOf(rootId)
}

fun componentFor(key: String?): ParamComponent? = ParamComponents.firstOrNull { it.id == key }

/** iOS components lay themselves out at the size they're stretched to (instead of being scaled afterwards). */
val ParamComponent.drawsAtSize: Boolean get() = ownKit(id)

/** The setting that is the component's width (or length), if it has one: resizing sets it and redraws. */
val ParamComponent.lengthProp: String? get() = props.firstOrNull { it is NumberProp && it.key == "width" }?.key

/** The settings a component is built from: its own, plus the stretched size for the ones that draw at size. */
fun Map<String, String>.buildProps(comp: ParamComponent): Map<String, String> =
    filterKeys { !it.startsWith("_") || (comp.drawsAtSize && (it == "_w" || it == "_h" || it == "_c" || it == "_cp")) }

/** Parts of the Material kit made of several pieces side by side: the room between them stretches (see [stretchRoom]). */
private val roomKeys = setOf(
    "p-button-group", "p-toolbar", "p-navbar", "p-fab-menu", "icon-buttons", "segmented", "radio", "badges", "tooltip", "list", "menu", "dialog", "sheet", "tabs",
    "m3e-button-sizes", "m3e-split", "m3e-segmented-list", "m3e-carousel", "date-picker", "time-picker", "chip-filter", "ios-date-compact", "ios-pulldown", "ios-edit-menu",
)

internal fun stretchesRoom(key: String?) = key in roomKeys

private fun roomRule(key: String?) = app.maket.model.RoomRule(
    wideFirst = key == "list" || key == "menu" || key == "m3e-segmented-list" || key == "ios-date-compact", bare = key == "tooltip",
    loose = if (key == "date-picker") setOf("Label", "Headline", "Month") else emptySet(), squares = key == null || "keyboard" !in key,
)

/** These follow their edges sideways and share out the room only up and down. */
private val sideways = setOf("dialog", "sheet", "p-fab-menu")

private fun List<Node>.roomFor(key: String?, id: String, w: Float, h: Float): List<Node> {
    if (key !in sideways) return stretchRoom(id, w, h, roomRule(key))
    val r = first { it.id == id }
    val wide = if (kotlin.math.abs(r.w - w) < 0.5f) this else resizeComponent(id, androidx.compose.ui.geometry.Rect(r.x, r.y, r.x + w, r.y + r.h)).normalized()
    return wide.stretchRoom(id, w, h, roomRule(key))
}

private val wholeKeys = setOf("p-loading", "p-switch", "ios-toggle", "ios-activity", "oui-switch", "oui-appicon", "oui-seticon")

/** Indicators, switches, round buttons and tiles are one shape: they grow evenly, whatever handle is pulled. */
fun growsEvenly(key: String?, props: Map<String, String>): Boolean {
    if (key in wholeKeys) return true
    if (key == "p-progress") return props["type"] == "circular"
    if (!ownKit(key)) return false
    val comp = componentFor(key) ?: return false
    if (comp.id !in setOf("oui-button", "ios-button", "oui-tile", "oui-progress")) return false
    val b = comp.build(Offset.Zero, comp.defaults + props.filterKeys { !it.startsWith("_") })
    val r = b.firstOrNull { r -> b.none { it.id == r.parentId } } ?: return false
    return r.w <= 120f && kotlin.math.abs(r.w - r.h) < 1f
}

/** A freshly built and laid out component [rootId] brought to the size asked for, its own way. */
internal fun List<Node>.broughtTo(rootId: String, comp: ParamComponent, props: Map<String, String>, w: Float, h: Float): List<Node> {
    val r = first { it.id == rootId }
    if (kotlin.math.abs(r.w - w) < 0.5f && kotlin.math.abs(r.h - h) < 0.5f) return this
    if (growsEvenly(comp.id, props)) {
        val k = minOf(w / r.w, h / r.h).coerceAtLeast(0.05f)
        val old = androidx.compose.ui.geometry.Rect(r.x, r.y, r.x + r.w, r.y + r.h)
        val new = androidx.compose.ui.geometry.Rect(r.x, r.y, r.x + r.w * k, r.y + r.h * k)
        return map { it.scaledContent(old, new) }
    }
    if (comp.drawsAtSize || stretchesRoom(comp.id)) return roomFor(comp.id, rootId, w, h)
    // A row round its words (a button, a chip) never gets smaller than they are; a card keeps all it says
    val l = r.layout
    var nw = w
    var nh = h
    if (l != null && l.direction == LayoutDirection.HORIZONTAL && l.hugsW) {
        nw = maxOf(w, r.w - 2f * (l.paddingH - minOf(l.paddingH, 8f)))
        nh = maxOf(h, r.h - 2f * (l.paddingV - minOf(l.paddingV, 4f)))
    }
    if (comp.id == "p-card") nh = maxOf(h, r.h)
    return resizeComponent(rootId, androidx.compose.ui.geometry.Rect(r.x, r.y, r.x + nw, r.y + nh))
}

/** The component [single] at another size ([box] is in its own, unturned space), just as pulling its handles makes it. */
fun List<Node>.stretchComponent(single: Node, box: androidx.compose.ui.geometry.Rect, fit: (List<Node>) -> List<Node>): List<Node> {
    val comp = componentFor(single.libKey)
    var size = mapOf("_w" to "${box.width}", "_h" to "${box.height}")
    if (comp != null) {
        // Drawn anew for the size (tracks, waves, rings, icons keep their measures): nothing is stretched or drifts
        val moved = translateSubtrees(listOf(single.id), box.left - single.x, box.top - single.y)
        val length = comp.lengthProp?.takeIf { !comp.drawsAtSize && !growsEvenly(comp.id, single.libProps) }?.let { mapOf(it to "${box.width.roundToInt()}") } ?: emptyMap()
        // A card pulled only sideways finds its height itself: its picture and words need another one
        if (comp.id == "p-card" && "_h" !in single.libProps && kotlin.math.abs(box.height - single.h) < 0.5f) size = emptyMap()
        val props = comp.defaults + single.libProps - "_sx" - "_sy" + length + size + ("_v" to "2")
        return fit(moved.withComponentProps(single.id, props, fit)).normalized()
    }
    // Remember the size, so changing the component's settings later keeps it
    val list = (if (stretchesRoom(single.libKey)) stretchedStatic(single, box) else resizeComponent(single.id, box))
        .map { if (it.id == single.id) it.copy(libProps = it.libProps - "_sx" - "_sy" + size) else it }
    return fit(list).normalized()
}

private fun List<Node>.stretchedStatic(single: Node, box: androidx.compose.ui.geometry.Rect): List<Node> {
    val ids = descendantIds(single.id) + single.id
    val pivot = single.center()
    val flat = if (single.rotation != 0f) rotateSubtree(ids, pivot, -single.rotation) else this
    val out = flat.roomFor(single.libKey, single.id, box.width, box.height).translateSubtrees(listOf(single.id), box.left - single.x, box.top - single.y)
    return if (single.rotation != 0f) out.rotateSubtree(ids, pivot, single.rotation) else out
}
