// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.StrokeStyle
import app.maket.model.bounds
import app.maket.model.center
import app.maket.model.descendantIds
import app.maket.model.moves
import app.maket.model.newId
import app.maket.model.normalized
import app.maket.model.resizeComponent
import app.maket.model.rotateSubtree
import app.maket.model.topLevelOf
import app.maket.model.unionBounds
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.tr
import kotlin.math.abs
import kotlin.math.roundToInt

// Figma's own components: a main component on the canvas, instances that follow it (keeping what was changed in
// each), component sets whose variants are named "Property=Value, …", and interactive components ("Change to").

/** Figma's component purple. */
const val COMPONENT_PURPLE = 0xFF9747FFL

/** "State=Pressed, Size=Large" → State: Pressed, Size: Large (in order). */
fun variantProps(name: String): LinkedHashMap<String, String> {
    val out = LinkedHashMap<String, String>()
    for (part in name.split(',')) {
        val i = part.indexOf('=')
        if (i <= 0) continue
        val k = part.substring(0, i).trim()
        val v = part.substring(i + 1).trim()
        if (k.isNotEmpty()) out[k] = v
    }
    return out
}

fun variantName(props: Map<String, String>): String = props.entries.joinToString(", ") { "${it.key}=${it.value}" }

/** [id] and everything inside it, parents first, in drawing order. */
fun List<Node>.subtreeOf(id: String): List<Node> {
    val tree = groupBy { it.parentId }
    val root = firstOrNull { it.id == id } ?: return emptyList()
    val out = ArrayList<Node>()
    fun walk(n: Node) {
        out += n
        tree[n.id]?.forEach { walk(it) }
    }
    walk(root)
    return out
}

/** The main component's subtree with its own place and page-level fields taken out (what instances copy). */
private fun List<Node>.contentKey(): List<Node> {
    val m = firstOrNull() ?: return this
    return map { n ->
        if (n.id == m.id) n.copy(
            x = 0f, y = 0f, parentId = null, visible = true, locked = false, constraintH = 0, constraintV = 0,
            absolute = false, fillW = false, fillH = false, part = null, motion = null,
        ) else n.copy(x = n.x - m.x, y = n.y - m.y)
    }
}

/**
 * An instance of the main component [sub] (its subtree) as it comes out of the main: the root takes [rootId] and
 * [at], the other layers new ids and a part key each (by place and name, so a variant's layers match the same layers
 * of another variant); with [size] the instance is resized as Figma resizes one.
 */
fun instanceBuild(sub: List<Node>, rootId: String, at: Offset, size: Size?, fit: (List<Node>) -> List<Node>): List<Node> {
    if (sub.isEmpty()) return sub
    val main = sub.first()
    var src = sub
    if (main.rotation != 0f) src = src.rotateSubtree(src.map { it.id }.toSet(), main.center(), -main.rotation)
    val m0 = src.first()
    val keys = playKeys(src) { n -> if (n.id == m0.id) "root" else null }
    val ids = src.associate { it.id to if (it.id == m0.id) rootId else newId() }
    val dx = at.x - m0.x
    val dy = at.y - m0.y
    val time = m0.timeline ?: app.maket.model.Timeline().takeIf { src.any { it.id != m0.id && it.moves } }
    var out = src.map { n ->
        val isRoot = n.id == m0.id
        n.copy(
            id = ids.getValue(n.id),
            parentId = if (isRoot) null else n.parentId?.let { ids[it] },
            x = n.x + dx, y = n.y + dy, rotation = if (isRoot) 0f else n.rotation,
            part = if (isRoot) null else keys[n.id],
            isComponent = false, isComponentSet = false,
            mainId = if (isRoot) main.id else n.mainId,
            componentProps = if (isRoot) emptyList() else n.componentProps,
            propValues = if (isRoot) emptyMap() else n.propValues,
            // The component's time goes with it; how the main itself moves about on its screen doesn't
            motion = if (isRoot) null else n.motion, timeline = if (isRoot) time else n.timeline,
        )
    }
    if (size != null && (abs(size.width - m0.w) > 0.5f || abs(size.height - m0.h) > 0.5f)) {
        out = fit(out).normalized().resizeComponent(rootId, Rect(at.x, at.y, at.x + size.width, at.y + size.height))
    }
    return fit(out).normalized()
}

/**
 * Rebuilds instance [instId] from [newSub] (a main component's subtree), keeping what was changed in it by hand —
 * compared with [oldSub], the main it was made from as it was (Figma's overrides).
 */
fun List<Node>.rebuildInstance(
    instId: String, oldSub: List<Node>, newSub: List<Node>, fit: (List<Node>) -> List<Node>,
    subOf: ((String) -> List<Node>?)? = null,
): List<Node> {
    val inst = firstOrNull { it.id == instId } ?: return this
    if (oldSub.isEmpty() || newSub.isEmpty()) return this
    // Never an instance inside its own main (it would grow forever)
    if (newSub.any { it.id == instId } || oldSub.any { it.id == instId }) return this
    val ids = setOf(instId) + descendantIds(instId)
    var current = filter { it.id in ids }
    val rot = inst.rotation
    if (rot != 0f) current = current.rotateSubtree(ids, inst.center(), -rot)
    val root = current.first { it.id == instId }
    val oldMain = oldSub.first()
    // Resized by hand: both builds take the instance's size, so the size is not taken for a change
    val resized = abs(root.w - oldMain.w) > 0.5f || abs(root.h - oldMain.h) > 0.5f
    val size = if (resized) Size(root.w, root.h) else null
    val at = Offset(root.x, root.y)
    val before = instanceBuild(oldSub, instId, at, size, fit)
    val fresh = instanceBuild(newSub, instId, at, size, fit)
    // A part key of another scheme (this instance copied inside another one's) is worked out again by place and name
    val known = before.mapNotNullTo(HashSet()) { it.part }
    current = current.map { if (it.id != instId && it.part != null && it.part !in known) it.copy(part = null) else it }
    var merged = mergeOverrides(root, current, before, fresh, fit)
    merged = merged.map {
        if (it.id == instId) it.copy(
            parentId = inst.parentId, mainId = newSub.first().id, isComponent = false, isComponentSet = false,
            part = inst.part, constraintH = inst.constraintH, constraintV = inst.constraintV, absolute = inst.absolute,
            fillW = inst.fillW, fillH = inst.fillH, locked = inst.locked, visible = inst.visible, rotation = 0f,
            propValues = inst.propValues, propSwap = inst.propSwap, propVisible = inst.propVisible, componentProps = emptyList(),
            // An instance renamed by hand keeps its name; otherwise it follows its main's
            name = if (oldMain.id == newSub.first().id && inst.name == oldMain.name) newSub.first().name else inst.name,
        ) else it
    }
    // Its property values (texts, shown layers, swapped instances) win over what the main has
    merged = merged.withPropValues(instId, subOf, fit)
    if (rot != 0f) merged = merged.rotateSubtree(merged.map { it.id }.toSet(), merged.first { it.id == instId }.center(), rot)
    val idx = indexOfFirst { it.id == instId }
    val rest = filter { it.id !in ids }.toMutableList()
    rest.addAll(take(idx).count { it.id !in ids }, merged)
    return rest
}

/** Main components whose content differs between [old] and [new] (moving one is not a change): id → (old, new) subtrees. */
fun changedMains(old: List<Node>, new: List<Node>): Map<String, Pair<List<Node>, List<Node>>> {
    val mains = new.filter { it.isComponent }
    if (mains.isEmpty()) return emptyMap()
    val oldById = old.associateBy { it.id }
    val out = LinkedHashMap<String, Pair<List<Node>, List<Node>>>()
    val newTree = new.groupBy { it.parentId }
    val oldTree = old.groupBy { it.parentId }
    fun sub(tree: Map<String?, List<Node>>, root: Node): List<Node> {
        val o = ArrayList<Node>()
        fun walk(n: Node) { o += n; tree[n.id]?.forEach { walk(it) } }
        walk(root)
        return o
    }
    for (m in mains) {
        val om = oldById[m.id] ?: continue
        val ns = sub(newTree, m)
        val os = sub(oldTree, om)
        // Nothing touched: the same objects
        if (ns.size == os.size && ns.indices.all { ns[it] === os[it] }) continue
        if (os.first().isComponent && ns.contentKey() == os.contentKey()) continue
        out[m.id] = os to ns
    }
    return out
}

/**
 * After [new] replaced [old]: every instance of a main component that changed follows it — on this page and, through
 * [others], on the other pages; instances nested in mains are followed a few levels up. Null when nothing changed.
 */
fun syncComponents(old: List<Node>, new: List<Node>, fit: (List<Node>) -> List<Node>, subOf: ((String) -> List<Node>?)? = null): Pair<List<Node>, Map<String, Pair<List<Node>, List<Node>>>>? {
    if (new.none { it.isComponent }) return null
    var prev = old
    var cur = new
    val all = LinkedHashMap<String, Pair<List<Node>, List<Node>>>()
    for (round in 0 until 4) {
        val ch = changedMains(prev, cur)
        if (ch.isEmpty()) break
        for ((k, v) in ch) all[k] = (all[k]?.first ?: v.first) to v.second
        val synced = cur.syncedWith(ch, fit, subOf)
        if (synced === cur) break
        prev = cur
        cur = synced
    }
    if (all.isEmpty()) return null
    return (if (cur === new) cur else cur.normalized()) to all
}

/** Every instance of the changed mains in [list] follows its main (nested instances too, a few levels deep). */
fun List<Node>.syncedWith(changed: Map<String, Pair<List<Node>, List<Node>>>, fit: (List<Node>) -> List<Node>, subOf: ((String) -> List<Node>?)? = null): List<Node> {
    if (changed.isEmpty()) return this
    var list = this
    for ((mainId, subs) in changed) {
        for (inst in list.filter { it.mainId == mainId }) list = list.rebuildInstance(inst.id, subs.first, subs.second, fit, subOf)
    }
    return list
}

/** All layers of every page (to find a main component wherever it is). */
fun app.maket.model.Document.allNodes(): Sequence<Node> = pages.asSequence().flatMap { it.nodes.asSequence() }

/** The variants of the set [setId] (its main components), in order. */
fun List<Node>.variantsOf(setId: String): List<Node> = filter { it.parentId == setId && it.isComponent }

/** Every property of a set with all its values, in the order they first appear. */
fun variantAxes(variants: List<Node>): LinkedHashMap<String, List<String>> {
    val axes = LinkedHashMap<String, MutableList<String>>()
    for (v in variants) for ((k, value) in variantProps(v.name)) {
        val l = axes.getOrPut(k) { ArrayList() }
        if (value !in l) l += value
    }
    @Suppress("UNCHECKED_CAST")
    return axes as LinkedHashMap<String, List<String>>
}

/** The variant with [want] (or, failing that, the one sharing most of it that has [must] = its value). */
fun pickVariant(variants: List<Node>, want: Map<String, String>, must: Pair<String, String>? = null): Node? {
    val cands = if (must != null) variants.filter { variantProps(it.name)[must.first] == must.second } else variants
    return cands.maxByOrNull { v -> val p = variantProps(v.name); want.count { (k, value) -> p[k] == value } }
}

// ------------------------------------------------------------------ editor actions

/** The main component an instance was made from, on any page (with the page's layers). */
fun EditorState.mainOf(inst: Node): Pair<Node, List<Node>>? {
    val id = inst.mainId ?: return null
    for (p in document.pages) {
        val m = p.nodes.firstOrNull { it.id == id && it.isComponent } ?: continue
        return m to p.nodes
    }
    return null
}

/** Main components of the file, all pages (for the library): variants of a set count once, as the set. */
fun EditorState.mainComponents(): List<Node> {
    val all = document.allNodes().toList()
    val sets = all.filter { it.isComponentSet }.mapTo(HashSet()) { it.id }
    return all.filter { it.isComponentSet || (it.isComponent && it.parentId !in sets) }
}

/** The instance a layer belongs to (itself or the nearest instance around it). */
fun EditorState.instanceAround(id: String): Node? {
    val map = nodeMap
    var n = map[id]
    while (n != null) {
        if (n.mainId != null) return n
        n = n.parentId?.let { map[it] }
    }
    return null
}

/** The variant (a main component in a set) [id] is in, or is. */
fun EditorState.variantAround(id: String): Node? {
    val map = nodeMap
    var n = map[id]
    while (n != null) {
        if (n.isComponent && map[n.parentId ?: ""]?.isComponentSet == true) return n
        n = n.parentId?.let { map[it] }
    }
    return null
}

/** The component set around layer [id] (through its variant). */
fun EditorState.variantSetAround(id: String): Node? = variantAround(id)?.parentId?.let { nodeMap[it] }

/** Figma's Create component (Ctrl+Alt+K): a frame becomes a main component; anything else is framed first. */
fun EditorState.createComponent() = atRest {
    val map = nodeMap
    val tops = map.topLevelOf(selection).mapNotNull { map[it] }
    if (tops.isEmpty()) {
        toast(tr("Select something to make a component", "Выделите что-нибудь, чтобы создать компонент"))
        return
    }
    // Not inside an instance or another main component
    val inside = tops.any { t -> generateSequence(t.parentId?.let { map[it] }) { p -> p.parentId?.let { map[it] } }.any { it.mainId != null || it.isComponent } }
    if (inside) {
        toast(tr("Components can't be made inside a component or an instance", "Компонент нельзя создать внутри компонента или экземпляра"))
        return
    }
    val single = tops.singleOrNull()
    if (single != null && single.isComponent) { toast(tr("It is a component already", "Это уже компонент")); return }
    val name = single?.name?.takeUnless { single.type != NodeType.FRAME } ?: (tr("Component", "Компонент") + " ${mainComponents().size + 1}")
    val id: String
    var list = nodes
    if (single != null && single.type == NodeType.FRAME && single.mainId == null && !single.isComponentSet) {
        id = single.id
        list = list.map { if (it.id == id) it.copy(isComponent = true) else it }
    } else {
        val b = unionBounds(tops) ?: return
        val parent = tops.map { it.parentId }.distinct().singleOrNull()
        val f = newNode(Tool.FRAME, b.left, b.top, b.width, b.height, parent).copy(name = name, fills = emptyList(), clip = false, isComponent = true)
        id = f.id
        val roots = tops.map { it.id }.toSet()
        val topIdx = list.indexOfLast { it.id in roots }
        val m = list.toMutableList()
        m.add(topIdx + 1, f)
        list = m.map { if (it.id in roots) it.copy(parentId = f.id) else it }
    }
    commit(list)
    selection = setOf(id)
    Haptics.play(Haptic.CONFIRM)
    toast(tr("Component created — add instances from Components", "Компонент создан — экземпляры в «Компонентах»"))
}

private val setLook = listOf(StrokeStyle(color = COMPONENT_PURPLE, width = 1f, align = 1, dash = 4f, gap = 4f))

/** Figma's Combine as variants: the selected main components go into a component set. */
fun EditorState.combineAsVariants(ids: Collection<String> = selection) = atRest {
    val map = nodeMap
    val mains = map.topLevelOf(ids).mapNotNull { map[it] }.filter { it.isComponent && map[it.parentId ?: ""]?.isComponentSet != true }
    if (mains.isEmpty()) return
    val b = unionBounds(mains) ?: return
    val pad = 20f
    val parent = mains.map { it.parentId }.distinct().singleOrNull()
    val set = newNode(Tool.FRAME, b.left - pad, b.top - pad, b.width + 2 * pad, b.height + 2 * pad, parent).copy(
        name = mains.first().name.substringBefore('=').let { if ('=' in mains.first().name) tr("Component", "Компонент") else it },
        fills = emptyList(), strokes = setLook, cornerRadius = 5f, clip = false, isComponentSet = true,
    )
    val used = HashSet<String>()
    val named = mains.mapIndexed { i, m ->
        val props = variantProps(m.name)
        val n = if (props.isNotEmpty()) m.name else "Property 1=" + (if (i == 0) "Default" else "Variant${i + 1}")
        val unique = if (used.add(n)) n else "Property 1=Variant${i + 1}".also { used += it }
        m.id to unique
    }.toMap()
    val roots = mains.map { it.id }.toSet()
    val topIdx = nodes.indexOfLast { it.id in roots }
    val list = nodes.toMutableList()
    list.add(topIdx + 1, set)
    commit(list.map { if (it.id in roots) it.copy(parentId = set.id, name = named.getValue(it.id), constraintH = 0, constraintV = 0) else it })
    selection = setOf(set.id)
    felt(Haptic.CONFIRM)
}

/** Figma's Add variant: a copy of the last variant below it (a lone main component becomes a set first). */
fun EditorState.addVariant(id: String): Unit = oneStep { oneMore(id) }
private fun EditorState.oneMore(id: String) = atRest {
    var n = nodeMap[id] ?: return
    if (n.isComponent && nodeMap[n.parentId ?: ""]?.isComponentSet != true) {
        combineAsVariants(listOf(id))
        n = nodeMap[id] ?: return
    }
    val set = if (n.isComponentSet) n else nodeMap[n.parentId ?: ""]?.takeIf { it.isComponentSet } ?: return
    val variants = nodes.variantsOf(set.id)
    val last = variants.maxByOrNull { it.y + it.h } ?: return
    val sub = nodes.subtreeOf(last.id)
    val ids = sub.associate { it.id to newId() }
    val dy = last.h + 20f
    // A new value for the first property ("Variant3"), unused so far
    val props = variantProps(last.name).ifEmpty { linkedMapOf("Property 1" to "Default") }
    val axis = props.keys.first()
    val values = variants.mapNotNull { variantProps(it.name)[axis] }.toSet()
    var k = variants.size + 1
    while ("Variant$k" in values) k++
    val newName = variantName(LinkedHashMap(props).apply { put(axis, "Variant$k") })
    val copy = sub.map { c ->
        c.copy(
            id = ids.getValue(c.id), parentId = if (c.id == last.id) set.id else c.parentId?.let { ids[it] ?: it }, y = c.y + dy,
            name = if (c.id == last.id) newName else c.name,
        )
    }
    val at = nodes.indexOfLast { it.id in ids.keys } + 1
    val list = nodes.toMutableList()
    list.addAll(at, copy)
    // The set grows to hold it
    val grown = list.map { if (it.id == set.id) it.copy(h = maxOf(it.h, last.y + dy + last.h + 20f - it.y)) else it }
    commit(grown)
    selection = setOf(ids.getValue(last.id))
    Haptics.play(Haptic.CONFIRM)
}

/** An instance of main component (or set: its first variant) [id] in the middle of the view. */
fun EditorState.insertInstance(id: String) = atRest {
    val all = document.allNodes().toList()
    val n = all.firstOrNull { it.id == id } ?: return
    val main = if (n.isComponentSet) all.variantsOf(n.id).firstOrNull() ?: return else n
    val page = document.pages.first { p -> p.nodes.any { it.id == main.id } }
    val sub = page.nodes.subtreeOf(main.id)
    val built = instanceBuild(sub, newId(), Offset.Zero, null, ::fitTexts).let { b ->
        if (n.isComponentSet) b.map { if (it.parentId == null) it.copy(name = n.name) else it } else b
    }
    val center = toWorld(canvasCenter())
    val root = built.first()
    val frame = frameAt(center, emptySet())?.takeIf { it.layout == null || it.layout.direction == app.maket.model.LayoutDirection.NONE }
    val dx = (center.x - root.w / 2f - root.x).roundToInt().toFloat()
    val dy = (center.y - root.h / 2f - root.y).roundToInt().toFloat()
    val placed = built.map { it.copy(x = it.x + dx, y = it.y + dy, parentId = if (it.id == root.id) frame?.id else it.parentId) }
    commit(nodes + placed)
    selection = setOf(root.id)
    tool = Tool.SELECT
    dockOpen = false
    Haptics.play(Haptic.CONFIRM)
}

/** Figma's Detach instance: a plain frame again (instances nested in it stay instances). */
fun EditorState.detachInstance(id: String) = atRest {
    val n = nodeMap[id] ?: return
    if (n.mainId == null) return
    val inside = nodes.descendantIds(id)
    // Parts of nested instances keep their keys (they still belong to those instances)
    val nested = nodes.filter { it.id in inside && it.mainId != null }.flatMap { nodes.descendantIds(it.id) }.toSet()
    commit(nodes.map {
        when {
            it.id == id -> it.copy(mainId = null)
            it.id in inside && it.id !in nested -> it.copy(part = null)
            else -> it
        }
    })
    felt(Haptic.CONFIRM)
}

/** Figma's Reset all changes: the instance as its main makes it (keeping its place and size). */
fun EditorState.resetInstance(id: String) = atRest {
    val n = nodeMap[id] ?: return
    val (main, pageNodes) = mainOf(n) ?: return
    val sub = pageNodes.subtreeOf(main.id)
    val ids = setOf(id) + nodes.descendantIds(id)
    var fresh = instanceBuild(sub, id, Offset(n.x, n.y), Size(n.w, n.h).takeIf { abs(n.w - main.w) > 0.5f || abs(n.h - main.h) > 0.5f }, ::fitTexts)
    fresh = fresh.map { if (it.id == id) it.copy(parentId = n.parentId, part = n.part, constraintH = n.constraintH, constraintV = n.constraintV, absolute = n.absolute, fillW = n.fillW, fillH = n.fillH) else it }
    if (n.rotation != 0f) fresh = fresh.rotateSubtree(fresh.map { it.id }.toSet(), fresh.first().center(), n.rotation)
    val idx = nodes.indexOfFirst { it.id == id }
    val rest = nodes.filter { it.id !in ids }.toMutableList()
    rest.addAll(nodes.take(idx).count { it.id !in ids }, fresh)
    commit(rest)
    felt(Haptic.CONFIRM)
}

/** Figma's Go to main component: its page, selected and in view. */
fun EditorState.goToMain(id: String) {
    val n = nodeMap[id] ?: return
    val mid = n.mainId ?: return
    val page = document.pages.firstOrNull { p -> p.nodes.any { it.id == mid } }
    if (page == null) {
        toast(tr("The main component was deleted", "Главный компонент удалён"))
        return
    }
    if (page.id != pageId) selectPage(page.id)
    selection = setOf(mid)
    zoomToSelection()
}

/** Switches instance [id] to the variant with [prop] = [value], keeping its other properties and its overrides. */
fun EditorState.setVariant(id: String, prop: String, value: String) = atRest {
    val n = nodeMap[id] ?: return
    val (main, pageNodes) = mainOf(n) ?: return
    val set = pageNodes.firstOrNull { it.id == main.parentId && it.isComponentSet } ?: return
    val want = LinkedHashMap(variantProps(main.name)).apply { put(prop, value) }
    val target = pickVariant(pageNodes.variantsOf(set.id), want, prop to value) ?: return
    if (target.id == main.id) return
    commit(nodes.rebuildInstance(id, pageNodes.subtreeOf(main.id), pageNodes.subtreeOf(target.id), ::fitTexts))
    felt(Haptic.TICK)
}

/** Renames a property of a set, or one of its values, in every variant's name. */
fun EditorState.renameVariantProp(setId: String, prop: String, newProp: String?, oldValue: String? = null, newValue: String? = null) = atRest {
    val list = nodes.map { v ->
        if (v.parentId != setId || !v.isComponent) return@map v
        val p = variantProps(v.name)
        val out = LinkedHashMap<String, String>()
        for ((k, value) in p) {
            val key = if (k == prop && !newProp.isNullOrBlank()) newProp.trim() else k
            val vv = if (k == prop && oldValue != null && value == oldValue && !newValue.isNullOrBlank()) newValue.trim() else value
            out[key] = vv
        }
        v.copy(name = variantName(out))
    }
    commit(list)
}

/** Adds a property (with its first value for every variant) to set [setId]. */
fun EditorState.addVariantProp(setId: String) = atRest {
    val variants = nodes.variantsOf(setId)
    val axes = variantAxes(variants)
    var i = axes.size + 1
    while ("Property $i" in axes) i++
    val key = "Property $i"
    commit(nodes.map { v -> if (v.parentId == setId && v.isComponent) v.copy(name = variantName(LinkedHashMap(variantProps(v.name)).apply { put(key, "Default") })) else v })
}

/** Renames one variant's value of [prop]. */
fun EditorState.setVariantValue(variantId: String, prop: String, value: String) = atRest {
    if (value.isBlank()) return
    updateNode(variantId) { v -> v.copy(name = variantName(LinkedHashMap(variantProps(v.name)).apply { put(prop, value.trim()) })) }
}

/** Figma's Create instance from a main component or set [id]: a new instance right of it, on this page. */
fun EditorState.insertInstanceBeside(id: String) = atRest {
    val n = nodeMap[id] ?: return
    val holder = if (n.isComponent) nodeMap[n.parentId ?: ""]?.takeIf { it.isComponentSet } ?: n else n
    val main = if (n.isComponentSet) nodes.variantsOf(n.id).firstOrNull() ?: return else n
    val b = holder.bounds()
    val built = instanceBuild(nodes.subtreeOf(main.id), newId(), Offset(b.right + 40f, b.top), null, ::fitTexts).let { list ->
        if (holder.isComponentSet) list.map { if (it.parentId == null) it.copy(name = holder.name) else it } else list
    }
    // Next to it, inside whatever holds it (a plain frame or the canvas)
    val parent = holder.parentId?.let { nodeMap[it] }?.takeIf { it.layout == null || it.layout.direction == app.maket.model.LayoutDirection.NONE }
    commit(nodes + built.map { if (it.parentId == null) it.copy(parentId = parent?.id) else it })
    selection = setOf(built.first().id)
    Haptics.play(Haptic.CONFIRM)
}

/** A main component, a set, an instance or a layer inside one (drawn in purple on the canvas). */
fun EditorState.inComponent(n: Node): Boolean {
    if (n.isComponent || n.isComponentSet || n.mainId != null) return true
    val map = nodeMap
    var p = n.parentId?.let { map[it] }
    var depth = 0
    while (p != null && depth++ < 64) {
        if (p.isComponent || p.mainId != null) return true
        p = p.parentId?.let { map[it] }
    }
    return false
}

/** A main component inside a set (a variant). */
fun EditorState.isVariant(id: String): Boolean {
    val n = nodeMap[id] ?: return false
    return n.isComponent && nodeMap[n.parentId ?: ""]?.isComponentSet == true
}

// ------------------------------------------------------------------ component properties (Figma)

/**
 * Instance [instId] with its property values applied: bound texts, bound shown / hidden layers, and nested instances
 * swapped for another component ([subOf] gives a main component's subtree; a set gives its first variant).
 */
fun List<Node>.withPropValues(instId: String, subOf: ((String) -> List<Node>?)?, fit: (List<Node>) -> List<Node>): List<Node> {
    val inst = firstOrNull { it.id == instId } ?: return this
    val values = inst.propValues
    if (values.isEmpty()) return this
    val tree = groupBy { it.parentId }
    val targets = ArrayList<Node>()
    fun walk(id: String) {
        tree[id]?.forEach { c -> targets += c; if (c.mainId == null) walk(c.id) }
    }
    walk(instId)
    val edits = HashMap<String, Node>()
    val swaps = ArrayList<Pair<String, String>>()
    for (c in targets) {
        var m = c
        c.propText?.let { values[it] }?.let { t -> if (m.type == NodeType.TEXT && m.text != t) m = m.copy(text = t) }
        c.propVisible?.let { values[it] }?.let { v -> val vis = v == "true"; if (m.visible != vis) m = m.copy(visible = vis) }
        if (m !== c) edits[c.id] = m
        val t = c.propSwap?.let { values[it] }
        if (t != null && c.mainId != null && c.mainId != t) swaps += c.id to t
    }
    var list = if (edits.isEmpty()) this else map { edits[it.id] ?: it }
    var swapped = false
    if (subOf != null) for ((id, t) in swaps) {
        val n = list.firstOrNull { it.id == id } ?: continue
        val old = subOf(n.mainId ?: continue) ?: continue
        // Already a variant of the set it is swapped to
        if (old.first().parentId == t) continue
        val fresh = subOf(t) ?: continue
        if (fresh.first().id == n.mainId) continue
        list = list.rebuildInstance(id, old, fresh, fit, subOf)
        swapped = true
    }
    return if (edits.isEmpty() && !swapped) this else fit(list).normalized()
}

/** A main component's subtree by id, on [cur] (this page as it is now) or any page; a set → its first variant. */
fun EditorState.subLookup(cur: List<Node>? = null): (String) -> List<Node>? = { id ->
    val pages = sequence { if (cur != null) yield(cur); for (p in document.pages) yield(p.nodes) }
    var out: List<Node>? = null
    for (nodesOf in pages) {
        val n = nodesOf.firstOrNull { it.id == id } ?: continue
        val main = if (n.isComponentSet) nodesOf.variantsOf(n.id).firstOrNull() else n.takeIf { it.isComponent }
        if (main != null) out = nodesOf.subtreeOf(main.id)
        break
    }
    out
}

/** The main component around layer [id] (or itself), on this page. */
fun EditorState.mainAround(id: String): Node? {
    val map = nodeMap
    var n = map[id]
    while (n != null) {
        if (n.isComponent) return n
        n = n.parentId?.let { map[it] }
    }
    return null
}

/** Where a main component's properties are kept: its set if it is a variant, else itself. */
fun EditorState.propOwner(main: Node): Node = nodeMap[main.parentId ?: ""]?.takeIf { it.isComponentSet && main.isComponent } ?: main

/** The properties an instance offers (from its main component or its set). */
fun EditorState.instanceProps(inst: Node): List<app.maket.model.CompProp> {
    val (main, pageNodes) = mainOf(inst) ?: return emptyList()
    val set = pageNodes.firstOrNull { it.id == main.parentId && it.isComponentSet }
    return (set ?: main).componentProps
}

/** Adds a property to [ownerId] (a main component or set) and, if given, binds layer [bind] to it. Returns its id. */
fun EditorState.addCompProp(ownerId: String, type: app.maket.model.CompPropType, bind: String? = null): String = atRest {
    val owner = nodeMap[ownerId] ?: return ""
    val base = when (type) {
        app.maket.model.CompPropType.TEXT -> tr("Text", "Текст")
        app.maket.model.CompPropType.BOOLEAN -> tr("Show", "Показать")
        app.maket.model.CompPropType.SWAP -> tr("Instance", "Экземпляр")
    }
    var name = base
    var i = 2
    while (owner.componentProps.any { it.name == name }) name = "$base ${i++}"
    val p = app.maket.model.CompProp(newId(), bind?.let { nodeMap[it]?.name?.takeIf { n -> owner.componentProps.none { it.name == n } } } ?: name, type)
    commit(nodes.map {
        when (it.id) {
            ownerId -> it.copy(componentProps = it.componentProps + p)
            bind -> it.bound(type, p.id)
            else -> it
        }
    })
    return p.id
}

private fun Node.bound(type: app.maket.model.CompPropType, id: String?): Node = when (type) {
    app.maket.model.CompPropType.TEXT -> copy(propText = id)
    app.maket.model.CompPropType.BOOLEAN -> copy(propVisible = id)
    app.maket.model.CompPropType.SWAP -> copy(propSwap = id)
}

/** Binds (or, with null, unbinds) layer [id] to property [propId] of [type]. */
fun EditorState.bindProp(id: String, type: app.maket.model.CompPropType, propId: String?) = updateNode(id) { it.bound(type, propId) }

fun EditorState.renameCompProp(ownerId: String, propId: String, name: String) = atRest {
    if (name.isBlank()) return
    updateNode(ownerId, "prop-name-$propId") { o -> o.copy(componentProps = o.componentProps.map { if (it.id == propId) it.copy(name = name.trim()) else it }) }
}

/** Removes a property and unbinds every layer of the component (all variants) from it. */
fun EditorState.deleteCompProp(ownerId: String, propId: String) = atRest {
    val inside = nodes.descendantIds(ownerId)
    commit(nodes.map {
        when {
            it.id == ownerId -> it.copy(componentProps = it.componentProps.filterNot { p -> p.id == propId })
            it.id in inside && (it.propText == propId || it.propVisible == propId || it.propSwap == propId) -> it.copy(
                propText = it.propText.takeIf { v -> v != propId }, propVisible = it.propVisible.takeIf { v -> v != propId }, propSwap = it.propSwap.takeIf { v -> v != propId },
            )
            else -> it
        }
    })
}

/** Sets an instance's property value (a text, "true"/"false", or a component id to swap to). */
fun EditorState.setInstanceProp(instId: String, propId: String, value: String, key: String? = null) = atRest {
    val list = nodes.map { if (it.id == instId) it.copy(propValues = it.propValues + (propId to value)) else it }
    val applied = list.withPropValues(instId, subLookup(list), ::fitTexts)
    if (key != null) commitCoalesced(key, applied) else commit(applied)
}

/** What a property shows in instance [inst] now: the bound layer's text / visibility / component. */
fun List<Node>.currentPropValue(inst: Node, p: app.maket.model.CompProp): String? {
    inst.propValues[p.id]?.let { return it }
    val inside = descendantIds(inst.id)
    val n = firstOrNull { it.id in inside && (it.propText == p.id || it.propVisible == p.id || it.propSwap == p.id) } ?: return null
    return when (p.type) {
        app.maket.model.CompPropType.TEXT -> n.text
        app.maket.model.CompPropType.BOOLEAN -> n.visible.toString()
        app.maket.model.CompPropType.SWAP -> n.mainId
    }
}

/**
 * A component can't hold a likeness of itself, not through another one either: it would have no end (Figma refuses such a drop).
 * A likeness that has come into its own component stays there as plain layers.
 */
fun List<Node>.withoutLoops(elsewhere: List<Node> = emptyList()): List<Node> {
    if (none { it.isComponent } || none { it.mainId != null }) return this
    val at = HashMap<String, Node>(size * 2); for (n in elsewhere) at[n.id] = n; for (n in this) at[n.id] = n
    fun around(n: Node): List<String> { val o = ArrayList<String>(); var p = n.parentId?.let { at[it] }; var k = 0; while (p != null && k++ < 500) { if (p.isComponent) o += p.id; p = p.parentId?.let { at[it] } }; return o }
    val holds = HashMap<String, HashSet<String>>()
    for (n in at.values) if (n.mainId != null) for (c in around(n)) holds.getOrPut(c) { HashSet() } += n.mainId
    if (holds.isEmpty()) return this
    fun leads(from: String, to: String): Boolean { val seen = hashSetOf(from); val todo = arrayListOf(from); while (todo.isNotEmpty()) { val c = todo.removeAt(todo.lastIndex); if (c == to) return true; holds[c]?.forEach { if (seen.add(it)) todo += it } }; return false }
    var out = this
    for (n in this) {
        if (n.mainId == null || around(n).none { leads(n.mainId, it) }) continue
        val inside = out.descendantIds(n.id)
        val nested = out.filter { it.id in inside && it.mainId != null }.flatMap { out.descendantIds(it.id) }.toSet()
        out = out.map { if (it.id == n.id) it.copy(mainId = null) else if (it.id in inside && it.id !in nested) it.copy(part = null) else it }
    }
    return out
}
