// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.project3d
import app.maket.model.unproject3d
import app.maket.model.has3d
import app.maket.model.NodeType
import app.maket.model.Pt
import app.maket.model.flipped
import app.maket.model.rotatePoint
import app.maket.model.Reaction
import app.maket.model.allInteractions
import app.maket.model.hasInteractions
import app.maket.model.StrokeStyle
import app.maket.model.bounds
import app.maket.model.descendantIds
import app.maket.model.hitSelf
import app.maket.model.normalized
import app.maket.model.resizeComponent
import app.maket.model.rotateSubtree
import app.maket.model.translateSubtrees
import app.maket.model.center
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// ------------------------------------------------------------------------------------------------
// What every Material 3 component does when it's pressed in Play mode. Pure functions over the
// node list (no UI), so each behaviour is tested by pressing every library component headlessly.
//
// Words used here:
//  - root: the component as placed from the library (has libKey);
//  - unit: the part under the finger that reacts on its own — a navigation item, a tab, a menu row,
//    a radio row, a segment — or the whole component when it has no parts;
//  - container: the shape the state layer, ripple and press morph follow (a button's pill, a chip,
//    a navigation item's indicator…). Null when the unit has no shape (text button, list row).

class PlayHit(
    val root: Node?,
    val unit: Node,
    val container: Node?,
    /** The unit's siblings of the same kind (itself included), in order; empty when it stands alone. */
    val items: List<Node>,
    /** Whether pressing shows anything (state layer, squish): containers such as bars and sheets don't. */
    val feedback: Boolean = true,
) {
    /** The layer whose interactions run: the part itself, or the nearest one above it that has some. */
    var actor: Node? = null

    /** The first interaction of [actor] (what a tap usually runs). */
    val reaction: Reaction? get() = actor?.allInteractions?.firstOrNull()

    /** Set when the component is turned or mirrored: the hit's parts are in its own upright space. */
    var space: CompSpace? = null

    val index: Int get() = items.indexOfFirst { it.id == unit.id }
}

/** What a tap leads to beyond changing the nodes. */
class TapOutcome(
    val nodes: List<Node>,
    val back: Boolean = false,
    /** A text layer (or a text field component) to type into. */
    val edit: String? = null,
    /** Whether the component took the tap for itself (then a reaction on it doesn't run). */
    val consumed: Boolean = false,
)

private fun Node.box(): Rect = bounds()

/** The deepest visible layer under [w] inside [frameId], and its chain of parents up to the frame. */
fun hitChain(nodes: List<Node>, frameId: String, w: Offset): List<Node> {
    val tree = buildTree(nodes)
    fun visit(list: List<Node>): Node? {
        for (n in list.asReversed()) {
            if (!n.visible || n.opacity <= 0.01f) continue
            val kids = tree[n.id].orEmpty()
            if (kids.isNotEmpty() && !(n.type == NodeType.FRAME && n.clip && !n.hitSelf(w, 0f))) visit(kids)?.let { return it }
            if (n.hitSelf(w, 3f)) return n
        }
        return null
    }
    val map = nodes.associateBy { it.id }
    val out = ArrayList<Node>()
    var hit = visit(tree[frameId].orEmpty())
    while (hit != null && hit.id != frameId) { out += hit; hit = hit.parentId?.let { map[it] } }
    return out
}

/** Siblings that look like one kind of thing: same type, about the same size across the row. */
private fun sameKind(a: Node, b: Node): Boolean {
    if (a.type != b.type) return false
    // Texts are items only when they're the same kind of label (tabs, days, hours)
    if (a.type == NodeType.TEXT && (a.name != b.name || a.fontSize != b.fontSize)) return false
    val dh = abs(a.h - b.h)
    val dw = abs(a.w - b.w)
    return (dh <= 2f && (a.type != NodeType.TEXT || dw <= max(a.w, b.w))) || (dw <= 2f && dh <= max(a.h, b.h) * 0.5f)
}

private fun itemsAround(n: Node, tree: Map<String?, List<Node>>): List<Node> {
    val sibs = tree[n.parentId].orEmpty().filter { it.visible && sameKind(it, n) }
    // Same-named siblings win over look-alikes (a rail's items, not its FAB of the same height)
    val named = sibs.filter { it.name == n.name }
    // An odd one out beside a named group (a rail's FAB next to its "Item"s) isn't one of them
    if (named.size == 1 && sibs.groupingBy { it.name }.eachCount().any { (k, c) -> k != n.name && c >= 2 && !k.startsWith("Icon") }) return emptyList()
    val list = if (named.size >= 2 && named.size < sibs.size && !n.name.startsWith("Icon")) named else sibs
    return if (list.size >= 2) list else emptyList()
}

private fun Node.hasShape() = fills.any { it.visible && (it.color ushr 24) > 8L } || strokes.any { it.visible && it.width > 0f }

/** A switch's look: a pill about 52×32 with a round thumb inside. */
fun Node.isSwitchLike(tree: Map<String?, List<Node>>): Boolean =
    type == NodeType.FRAME && w in 40f..64f && h in 24f..40f && cornerRadius >= h / 2f - 1f &&
        tree[id].orEmpty().any { it.type == NodeType.ELLIPSE || (it.w == it.h && it.cornerRadius >= it.w / 2f - 0.5f) }

/** Components that show progress and don't react to touch. */
private val passiveKeys = setOf("p-progress", "p-loading", "divider", "ios-progress", "ios-activity", "ios-status-bar", "ios-status-bar-light", "ios-home-indicator", "ios-home-indicator-light", "ios-dynamic-island", "oui-progress", "oui-status-bar")

/** Components that are pressable as a whole (a button, a chip, a card, a field). */
private val wholeKeys = setOf(
    "p-button", "p-icon-button", "p-fab", "p-chip", "p-card", "p-checkbox", "p-switch", "p-text-field",
    "search", "tf-error", "banner", "ios-button", "ios-toggle", "ios-notification", "oui-button", "oui-icon-button", "oui-switch", "oui-checkbox", "oui-master", "oui-tile", "oui-album", "oui-appicon", "oui-note", "oui-widget",
)

private val M3_TEXT_BUTTON_NAMES = setOf("Action", "Confirm", "Cancel", "Undo", "Button")

/** A text that works as a text button (a dialog's "Delete", a snackbar's "Undo", "Learn more"). */
private fun Node.isTextButton(): Boolean {
    if (type != NodeType.TEXT || fontWeight < 500) return false
    val c = fills.firstOrNull { it.visible }?.color ?: return false
    return name in M3_TEXT_BUTTON_NAMES || c == role(M3.primary) || c == role(M3.inversePrimary)
}

/** A part inside a bigger component that's a control on its own: a button, an icon button, a chip, an avatar. */
private fun Node.isControlIn(root: Node): Boolean = when {
    !visible -> false
    type == NodeType.PATH -> name.startsWith("Icon") && w <= 48f
    type == NodeType.TEXT -> isTextButton()
    type == NodeType.FRAME || type == NodeType.RECT || type == NodeType.ELLIPSE ->
        hasShape() && w >= 16f && h >= 16f && h <= 100f && w * h < root.w * root.h * 0.6f && (cornerRadius > 0f || cornerRadii.any { it > 0f } || type == NodeType.ELLIPSE) &&
            name !in setOf("Handle", "Badge", "Dot", "Outline", "Active indicator", "Drag handle", "Selector", "Centre", "Today", "Selected", "Media", "Plain tooltip", "Dial", "Indicator", "Spacer", "Gap", "Label background")
    else -> false
}

/** The area that reacts to a finger: the part itself, at least 48×48 around its centre (M3 touch target). */
private fun touchTarget(n: Node): Rect {
    val b = n.box()
    val c = b.center
    val hw = max(b.width, 48f) / 2f
    val hh = max(b.height, 48f) / 2f
    return Rect(c.x - hw, c.y - hh, c.x + hw, c.y + hh)
}

/** Navigation rail (static): its slots are icon + label pairs laid out by hand. */
private fun railIcons(nodes: List<Node>, root: Node): List<Node> =
    nodes.filter { it.parentId == root.id && it.type == NodeType.PATH && it.name.startsWith("Icon") }.sortedBy { it.y }

/**
 * A component's own upright space. A component turned or mirrored in the editor is worked on as if it
 * weren't — taps, selections, rebuilt settings all assume an upright layout — and turned back after.
 */
class CompSpace(val rootId: String, val pivot: Offset, val rot: Float, val fh: Boolean, val fv: Boolean, val mirrorAt: Offset) {
    private fun subtreeIds(list: List<Node>): Set<String> = setOf(rootId) + list.descendantIds(rootId)
    private fun mirror(list: List<Node>, ids: Set<String>): List<Node> {
        var l = list
        val around = Rect(mirrorAt.x - 1f, mirrorAt.y - 1f, mirrorAt.x + 1f, mirrorAt.y + 1f)
        if (fh) l = l.map { if (it.id in ids) it.flipped(true, around) else it }
        if (fv) l = l.map { if (it.id in ids) it.flipped(false, around) else it }
        return l
    }
    fun toLocal(list: List<Node>): List<Node> {
        val ids = subtreeIds(list)
        return mirror(list.rotateSubtree(ids, pivot, -rot), ids)
    }
    fun toWorld(list: List<Node>): List<Node> {
        val ids = subtreeIds(list)
        return mirror(list, ids).rotateSubtree(ids, pivot, rot)
    }
    fun pointToLocal(p: Offset): Offset {
        val q = rotatePoint(p, pivot, -rot)
        return Offset(if (fh) 2f * mirrorAt.x - q.x else q.x, if (fv) 2f * mirrorAt.y - q.y else q.y)
    }
}

/**
 * The plane a touch lies on when what is under the finger is turned in 3D (or sits on something that is): there the
 * component is as flat as it was drawn, so presses, sliders and taps work on it as on any other. [ids]: the turned
 * layers around it, the outermost first.
 */
class TurnedPlane(private val turned: List<Node>, private val around: Set<String>, val at: Offset) {
    val ids: Set<String> = turned.mapTo(LinkedHashSet()) { it.id }
    private var last = at
    private val outer = turned.first().id

    /** A point of the page → the plane (the last one known where the plane can't be reached). */
    fun point(p: Offset): Offset {
        var q = p
        for (n in turned) q = n.unproject3d(q, n.faceZ()) ?: return last
        last = q
        return q
    }

    private var given: List<Node>? = null
    private var made: List<Node> = emptyList()

    /** The page as that plane sees it: nothing around it is turned, and nothing else is in the way. */
    fun flat(nodes: List<Node>): List<Node> {
        if (nodes === given) return made
        val inside = nodes.descendantIds(outer) + outer
        made = nodes.map { n ->
            when {
                // (and as large as designed, if a timeline has made it larger)
                n.id in ids -> n.copy(tiltX = 0f, tiltY = 0f, depth = 0f, pose = n.pose?.copy(sx = 1f, sy = 1f))
                n.id in inside -> n
                n.id in around -> if (n.clip) n.copy(clip = false) else n
                n.parentId in around && n.visible -> n.copy(visible = false)
                else -> n
            }
        }
        given = nodes
        return made
    }

    /** What came of a tap on [flat], turned and seen again as in [nodes]. */
    fun back(out: List<Node>, nodes: List<Node>): List<Node> {
        val mine = flat(nodes)
        if (out === mine) return nodes
        val was = HashMap<String, Int>(nodes.size * 2)
        nodes.forEachIndexed { i, n -> was[n.id] = i }
        return out.map { n ->
            val i = was[n.id] ?: return@map n
            val o = nodes[i]
            when {
                n === mine[i] -> o
                n.id in ids -> n.copy(tiltX = o.tiltX, tiltY = o.tiltY, depth = o.depth, pose = o.pose)
                mine[i] === o -> n
                else -> n.copy(clip = o.clip, visible = if (n.visible == mine[i].visible) o.visible else n.visible)
            }
        }
    }
}

/** Where the side of the layer that faces the viewer lies. */
internal fun Node.faceZ(): Float {
    val a = project3d(Offset(x, y)); val b = project3d(Offset(x + w, y)); val c = project3d(Offset(x + w, y + h))
    return if ((b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x) >= 0f) 0f else -depth
}

/** The turned plane under [w], or null when nothing there is turned. */
fun turnedAt(nodes: List<Node>, frameId: String, w: Offset): TurnedPlane? {
    if (nodes.none { it.has3d() }) return null
    val tree = buildTree(nodes)
    val chain = ArrayList<Node>()
    fun visit(list: List<Node>, p: Offset): Offset? {
        for (n in list.asReversed()) {
            if (!n.visible || n.opacity <= 0.01f) continue
            val self = n.hitSelf(p, 3f)
            if (n.type == NodeType.FRAME && n.clip && !n.hitSelf(p, 0f)) continue
            val q = if (n.has3d()) n.unproject3d(p, n.faceZ()) else p
            chain += n
            if (q != null) visit(tree[n.id].orEmpty(), q)?.let { return it }
            if (self && n.type != NodeType.GROUP) return if (n.has3d()) Offset((q ?: p).x.coerceIn(n.x + 0.5f, max(n.x + 0.5f, n.x + n.w - 0.5f)), (q ?: p).y.coerceIn(n.y + 0.5f, max(n.y + 0.5f, n.y + n.h - 0.5f))) else p
            chain.removeAt(chain.lastIndex)
        }
        return null
    }
    val at = visit(tree[frameId].orEmpty(), w) ?: return null
    val turned = chain.filter { it.has3d() }
    if (turned.isEmpty()) return null
    val outer = chain.indexOfFirst { it.has3d() }
    // A side of the body was touched: the nearest point of the face
    return TurnedPlane(turned, chain.take(outer).mapTo(HashSet()) { it.id } + frameId, at)
}

private val spaceCache = HashMap<String, Pair<Node, CompSpace?>>()

/** Whether [root] is turned or mirrored, and how (null when it stands as built). */
fun spaceOf(nodes: List<Node>, root: Node): CompSpace? {
    spaceCache[root.id]?.let { (n, sp) -> if (n === root) return sp }
    val sp = computeSpace(nodes, root)
    if (spaceCache.size > 256) spaceCache.clear()
    spaceCache[root.id] = root to sp
    return sp
}

private fun computeSpace(nodes: List<Node>, root: Node): CompSpace? {
    val pivot = root.center()
    val rot = root.rotation
    val sub = subtree(nodes, root)
    var fh = false
    var fv = false
    val texts = sub.filter { it.type == NodeType.TEXT }
    if (texts.isNotEmpty()) {
        // A mirrored component carries mirrored texts
        fh = texts.count { it.flipX } * 2 > texts.size
        fv = texts.count { it.flipY } * 2 > texts.size
    } else {
        // No text to tell: compare with the component as it's built — parts on the other side = mirrored
        val fresh = componentFor(root.libKey)?.let { c -> c.build(Offset(root.x, root.y), c.defaults + root.libProps) }
            ?: AllLibrary.firstOrNull { it.key == root.libKey && it.param == null }?.build?.invoke(Offset(root.x, root.y))
        // Laid out, as the real one is (built parts are only placed by the layout)
        if (fresh != null && fresh.isNotEmpty()) {
            val fresh = fresh.normalized()
            val fRoot = fresh.first { r -> fresh.none { it.id == r.parentId } }
            val anchor: (Node) -> String? = { n -> if (n.id == root.id || n.id == fRoot.id) "root" else null }
            val ok = playKeys(sub, anchor)
            val fk = playKeys(fresh, anchor)
            val freshBy = fresh.associateBy { fk[it.id] }
            var bestX = 0f; var bestY = 0f
            for (o in sub) {
                if (o.id == root.id) continue
                val f = freshBy[ok[o.id]] ?: continue
                val dl = rotatePoint(o.center(), pivot, -rot) - pivot
                val df = f.center() - fRoot.center()
                if (abs(df.x) > bestX && abs(df.x) > 2f) { bestX = abs(df.x); fh = (dl.x > 0f) != (df.x > 0f) }
                if (abs(df.y) > bestY && abs(df.y) > 2f) { bestY = abs(df.y); fv = (dl.y > 0f) != (df.y > 0f) }
            }
        }
    }
    if (rot == 0f && !fh && !fv) return null
    // Turned about the component's own first corner, mirrored across its far edge: both stay put when
    // a tap resizes it (a chip gains its check), so it doesn't creep a little with every tap
    val corner = rotatePoint(Offset(root.x, root.y), pivot, rot)
    return CompSpace(root.id, corner, rot, fh, fv, Offset(corner.x + root.w, corner.y + root.h))
}

/** Finds what reacts under [w]: a layer with an interaction, else the part of a library component. */
fun playHit(nodes: List<Node>, frameId: String, w: Offset): PlayHit? {
    val root = hitChain(nodes, frameId, w).firstOrNull { it.libKey != null }
    val sp = root?.let { spaceOf(nodes, it) } ?: return playHitUpright(nodes, frameId, w)
    val h = playHitUpright(sp.toLocal(nodes), frameId, sp.pointToLocal(w)) ?: return null
    h.space = sp
    return h
}

private fun playHitUpright(nodes: List<Node>, frameId: String, w: Offset): PlayHit? {
    val chain = hitChain(nodes, frameId, w)
    if (chain.isEmpty()) return null
    val tree = buildTree(nodes)
    val reactive = chain.firstOrNull { it.hasInteractions }
    // A component placed inside another (a switch in a sheet): the innermost one that reacts here
    val roots = chain.filter { it.libKey != null }
    var hit: PlayHit? = null
    for (r in roots) {
        val h = resolveHit(nodes, tree, chain, r, reactive, w) ?: continue
        if (hit == null) hit = h
        if (h.feedback) { hit = h; break }
    }
    if (roots.isEmpty()) hit = resolveHit(nodes, tree, chain, null, reactive, w)
    if (hit == null && reactive == null) {
        // A label or icon lying over a button: layers without interactions don't block the hotspot under them
        val hs = hotspotAt(nodes, frameId, w) ?: return null
        return PlayHit(null, hs, if (hs.hasShape() && hs.type != NodeType.TEXT && hs.type != NodeType.PATH) hs else null, emptyList()).also { it.actor = hs }
    }
    if (hit == null) return null
    // The interaction that a tap runs: the part's own or the nearest one above it
    val from = chain.indexOfFirst { it.id == hit.unit.id }.coerceAtLeast(0)
    hit.actor = chain.drop(from).firstOrNull { it.hasInteractions } ?: reactive
    return hit
}

private fun resolveHit(nodes: List<Node>, tree: Map<String?, List<Node>>, chain: List<Node>, root: Node?, reactive: Node?, w: Offset): PlayHit? {
    fun own(n: Node) = PlayHit(root, n, if (n.hasShape() && n.type != NodeType.TEXT && n.type != NodeType.PATH) n else null, emptyList())
    if (root == null) {
        // A switch drawn by hand still flips
        chain.firstOrNull { it.isSwitchLike(tree) }?.let { sw -> if (reactive == null || chain.indexOf(reactive) >= chain.indexOf(sw)) return PlayHit(null, sw, sw, emptyList()) }
        if (reactive != null) return own(reactive)
        // A hand-drawn selection group (chips, tabs, a bottom bar with one item highlighted): one item
        // looks different from the rest, so a tap moves that look to the tapped one
        for (n in chain.asReversed()) {
            val its = itemsAround(n, tree)
            if (its.size < 2 || n.type == NodeType.TEXT) continue
            val looks = its.map { styleOf(subtree(nodes, it)) }
            if (looks.distinct().size == 2 && looks.count { l -> looks.count { it == l } == 1 } == 1) {
                val c = if (n.hasShape()) n else tree[n.id].orEmpty().filter { (it.type == NodeType.FRAME || it.type == NodeType.RECT) && it.hasShape() && it.w >= n.w * 0.5f }.maxByOrNull { it.w * it.h }
                return PlayHit(null, n, c, its)
            }
        }
        return null
    }
    val ri = chain.indexOf(root)
    // A part inside the component with its own interaction is pressed on its own
    if (reactive != null && chain.indexOf(reactive) < ri) return own(reactive)
    val comp = componentHit(nodes, tree, chain, root, w)
    return when {
        comp == null -> reactive?.let { own(it) }
        comp.feedback -> comp
        // A container made clickable as a whole (by its own interaction, or one on a frame around it)
        reactive != null && chain.indexOf(reactive) == ri -> PlayHit(root, root, if (root.hasShape()) root else null, emptyList())
        reactive != null -> own(reactive)
        else -> comp
    }
}

private fun componentHit(nodes: List<Node>, tree: Map<String?, List<Node>>, chain: List<Node>, root: Node, w: Offset): PlayHit? {
    val key = root.libKey
    if (key in passiveKeys) return null
    // A switch anywhere (a side sheet's filters, say) is its own unit
    chain.firstOrNull { it.isSwitchLike(tree) }?.let { sw -> return PlayHit(root, sw, sw, emptyList()) }
    // Sliders and text fields react as a whole
    if (key == "p-slider" || key == "p-text-field" || key == "tf-error" || key == "ios-slider" || key == "ios-textfield" || key == "ios-search" || key == "oui-slider" || key == "oui-textfield" || key == "oui-search") return PlayHit(root, root, null, emptyList())
    // A rail's slot: the icon of the nearest destination (icon + label + space around is one target)
    if (key == "rail") {
        val fab = chain.firstOrNull { it.parentId == root.id && it.type == NodeType.FRAME }
        if (fab == null) {
            val icons = railIcons(nodes, root)
            val near = icons.minByOrNull { abs(it.y + it.h / 2f + 14f - w.y) }
            if (near != null && abs(near.y + near.h / 2f + 14f - w.y) < 40f) return PlayHit(root, near, null, icons)
        }
    }
    // A navigation bar's slot: its column, whichever part of it is under the finger
    if (key == "p-navbar" && (componentFor(key)?.defaults.orEmpty() + root.libProps)["style"] != "flexible") {
        val icons = nodes.filter { it.parentId == root.id && it.type == NodeType.PATH && it.name.startsWith("Icon") }.sortedBy { it.x }
        if (icons.isNotEmpty()) {
            val cw = root.w / icons.size
            val i = ((w.x - root.x) / cw).toInt().coerceIn(0, icons.lastIndex)
            return PlayHit(root, icons[i], null, icons)
        }
    }
    // Date picker: only the days of the month are pressed (the ring of today, the selection circle
    // and the weekday letters aren't buttons)
    if (key == "date-picker") {
        val d = nodes.filter { it.parentId == root.id && it.name == "Date" && it.visible }
            .filter { it.box().inflate(10f).contains(w) }.minByOrNull { dist(it.box().center, w) }
        return if (d != null) PlayHit(root, d, null, nodes.filter { it.parentId == root.id && it.name == "Date" }) else PlayHit(root, root, null, emptyList(), feedback = false)
    }
    // A share sheet's contact: its name belongs to it
    if (key == "sheet") {
        val name = chain.firstOrNull { it.type == NodeType.TEXT && it.name == "Name" }
        if (name != null) {
            val contacts = nodes.filter { it.parentId == root.id && it.name == "Contact" }
            contacts.minByOrNull { abs(it.box().center.x - name.box().center.x) }?.let { return PlayHit(root, it, it, contacts) }
        }
    }
    // A label beside a switch (a settings row) flips that switch
    chain.firstOrNull { it.type == NodeType.TEXT }?.let { t ->
        val sw = tree[t.parentId].orEmpty().firstOrNull { it.isSwitchLike(tree) && abs(it.box().center.y - t.box().center.y) <= 10f && it.x > t.x }
        if (sw != null) return PlayHit(root, sw, sw, emptyList())
    }
    val below = chain.takeWhile { it.id != root.id }
    // Buttons, chips, switches, fields: pressed as a whole wherever the finger lands
    if (key in wholeKeys && key != "p-card" && key != "search" && key != "banner") {
        val c = if (root.hasShape()) root else tree[root.id].orEmpty().filter { (it.type == NodeType.FRAME || it.type == NodeType.RECT) && it.hasShape() && it.w >= root.w * 0.5f }.maxByOrNull { it.w * it.h }
        return PlayHit(root, root, c, emptyList())
    }
    // The outermost repeated part below the root: a nav item, a tab, a row, a segment, a day…
    var unit: Node = root
    var items: List<Node> = emptyList()
    for (n in below.asReversed()) {
        val its = itemsAround(n, tree)
        if (its.isNotEmpty() && (n.type == NodeType.FRAME || n.type == NodeType.GROUP || n.type == NodeType.TEXT || n.type == NodeType.ELLIPSE ||
                (n.type == NodeType.PATH && n.name.startsWith("Icon")))
        ) { unit = n; items = its; break }
    }
    // A button inside a card, a search pill in a bar, a dialog's action: the deepest control under the finger
    if (unit.id == root.id) {
        fun asHit(ctl: Node) = PlayHit(root, ctl, if (ctl.type != NodeType.TEXT && ctl.type != NodeType.PATH) ctl else null, emptyList())
        val okType = { n: Node -> key !in wholeKeys || (n.type != NodeType.PATH && n.type != NodeType.TEXT) }
        // The outermost control under the finger (the FAB, not the icon in it)
        below.lastOrNull { it.isControlIn(root) && okType(it) }?.let { return asHit(it) }
        // Nothing pressable right under the finger: the nearest control whose 48dp touch target covers
        // it (an icon button whose glyph is smaller, an icon under a full-width title)
        val sub = subtree(nodes, root)
        val near = sub.filter { it.isControlIn(root) && okType(it) && touchTarget(it).contains(w) && sub.none { p -> p.id == it.parentId && p.isControlIn(root) } }
            .minByOrNull { dist(it.box().center, w) }
        if (near != null) return asHit(near)
        if (key !in wholeKeys) return PlayHit(root, root, null, emptyList(), feedback = false)
    }
    val container = when {
        unit.hasShape() && unit.type != NodeType.TEXT && unit.type != NodeType.PATH -> unit
        // An item whose shape is a child (a navigation item's indicator pill, a field's outline)
        else -> tree[unit.id].orEmpty()
            .filter { (it.type == NodeType.FRAME || it.type == NodeType.RECT) && it.hasShape() && it.w >= unit.w * 0.5f && it.h >= 20f }
            .maxByOrNull { it.w * it.h }
    }
    return PlayHit(root, unit, container, items)
}

// ------------------------------------------------------------------ press look

/** How strongly the unit shrinks while pressed (Material 3 Expressive "squish"). */
fun pressScaleFor(hit: PlayHit): Float = when {
    hit.root?.libKey in setOf("p-card", "dialog", "sheet", "side-sheet") && hit.unit.id == hit.root?.id -> 0.985f
    hit.unit.w > 240f || hit.unit.h > 160f -> 0.98f
    hit.unit.type == NodeType.TEXT -> 0.96f
    else -> 0.94f
}

/** The checkbox box / radio ring a row is built around (the row reacts, the control shows it). */
private fun smallControl(nodes: List<Node>, hit: PlayHit, tree: Map<String?, List<Node>>): Node? {
    val byId = nodes.associateBy { it.id }
    hit.container?.let { byId[it.id] }?.let { c -> if (c.w <= 26f && c.h <= 26f) return c }
    val u = byId[hit.unit.id] ?: return null
    val kids = tree[u.id].orEmpty()
    if (kids.none { it.type == NodeType.TEXT }) return null
    return kids.firstOrNull { it.w in 16f..26f && it.h in 16f..26f && (it.type == NodeType.FRAME || it.type == NodeType.ELLIPSE || it.type == NodeType.RECT) }
}

/** What shrinks while pressed and to what scale; null when nothing should (fields, sliders, bars). */
fun squishOf(nodes: List<Node>, hit: PlayHit): Pair<String, Float>? = squishUpright(hit.space?.toLocal(nodes) ?: nodes, hit)

private fun squishUpright(nodes: List<Node>, hit: PlayHit): Pair<String, Float>? {
    if (!hit.feedback) return null
    val key = hit.root?.libKey
    // iOS parts answer through their own motion (IosPlay), never a Material squish
    if (ownKit(key)) return null
    if (key == "p-slider" || key == "p-text-field" || key == "tf-error" || key == "tabs") return null
    val tree = buildTree(nodes)
    if (hit.unit.isSwitchLike(tree)) return null
    smallControl(nodes, hit, tree)?.let { return it.id to 0.86f }
    return hit.unit.id to pressScaleFor(hit)
}

/** The colour content is drawn in (a label, an icon): what M3 tints state layers with. */
private fun contentColor(n: Node, tree: Map<String?, List<Node>>): Long {
    fun own(x: Node): Long? = if (x.type == NodeType.TEXT || x.type == NodeType.PATH)
        (x.fills.firstOrNull { it.visible }?.color ?: x.strokes.firstOrNull { it.visible }?.color) else null
    own(n)?.let { return it }
    fun walk(x: Node): Long? {
        for (k in tree[x.id].orEmpty()) {
            if (!k.visible) continue
            own(k)?.let { return it }
            walk(k)?.let { return it }
        }
        return null
    }
    return walk(n) ?: role(M3.onSurface)
}

/** The M3 state layer for a pressed / hovered part: its shape (world coordinates) and tint. */
class StateLayer(val shape: Path, val color: Long) {
    /** The component's upright space the shape is in (null: world), and its layers there. */
    var space: CompSpace? = null
    var local: List<Node> = emptyList()
}

fun stateLayer(nodes: List<Node>, hit: PlayHit): StateLayer? {
    val sp = hit.space ?: return stateLayerUpright(nodes, hit)
    val local = sp.toLocal(nodes)
    return stateLayerUpright(local, hit)?.also { it.space = sp; it.local = local }
}

private fun stateLayerUpright(nodes: List<Node>, hit: PlayHit): StateLayer? {
    if (!hit.feedback) return null
    val key = hit.root?.libKey
    // Sliders show the handle narrowing; text fields show focus — neither gets a press layer
    if (key == "p-slider" || key == "p-text-field" || key == "tf-error") return null
    val byId = nodes.associateBy { it.id }
    val tree = buildTree(nodes)
    val u = byId[hit.unit.id] ?: hit.unit
    val c = hit.container?.let { byId[it.id] }
    // iOS: no state layer at all (rows light up inside their own shape, glass swells — see IosPlay)
    if (ownKit(key)) return null
    fun circle(cc: Offset, r: Float) = Path().apply { addOval(Rect(cc.x - r, cc.y - r, cc.x + r, cc.y + r)) }
    fun pill(r: Rect, rad: Float) = Path().apply { addRoundRect(RoundRect(r, CornerRadius(rad, rad))) }
    if (u.isSwitchLike(tree)) {
        val th = tree[u.id].orEmpty().firstOrNull { it.w == it.h } ?: u
        val on = th.box().center.x > u.x + u.w / 2f
        return StateLayer(circle(th.box().center, 20f), if (on) role(M3.primary) else role(M3.onSurface))
    }
    smallControl(nodes, hit, tree)?.let { ctl ->
        val col = ctl.fills.firstOrNull { it.visible }?.color ?: ctl.strokes.firstOrNull { it.visible }?.color ?: role(M3.onSurface)
        return StateLayer(circle(ctl.box().center, 20f), col)
    }
    val tint = contentColor(c ?: u, tree)
    if ((key == "rail" || key == "p-navbar") && u.type == NodeType.PATH) {
        // The active-indicator pill around the destination's icon
        val cc = u.box().center
        val hw = if (key == "rail") 28f else 32f
        return StateLayer(pill(Rect(cc.x - hw, cc.y - 16f, cc.x + hw, cc.y + 16f), 16f), tint)
    }
    if (key == "tabs" && u.type == NodeType.TEXT) {
        val r = hit.root?.let { byId[it.id] } ?: u
        return StateLayer(Path().apply { addRect(Rect(u.x, r.y, u.x + u.w, r.y + r.h - 1f)) }, tint)
    }
    if (c != null) return StateLayer(c.outline(), tint)
    if (u.type == NodeType.TEXT) {
        val b = u.box()
        if (u.text.trim().length <= 2) return StateLayer(circle(b.center, 22f), tint)
        return StateLayer(pill(Rect(b.left - 12f, b.center.y - 20f, b.right + 12f, b.center.y + 20f), 20f), tint)
    }
    // An icon on its own: the 40dp circle of an icon button
    if (u.type == NodeType.PATH) return StateLayer(circle(u.box().center, 20f), tint)
    // A small part without a shape of its own (an icon button's frame): its own size, round
    if (u.w <= 56f && u.h <= 56f) {
        val b = u.box()
        val r = if (u.cornerRadius > 0f) u.cornerRadius else min(b.width, b.height) / 2f
        return StateLayer(pill(b, r), tint)
    }
    return StateLayer(u.outline(), tint)
}

/**
 * The pressed look at [p] (0 = resting, 1 = fully pressed): round containers morph toward a squarer
 * shape and inner corners of joined buttons round off (M3 Expressive), a pressed button in a standard
 * button group widens while its neighbours give way, a switch's thumb grows, a slider's handle narrows.
 */
fun pressedLook(nodes: List<Node>, hit: PlayHit, p: Float, morph: Boolean = true): List<Node> {
    if (p <= 0.001f || !hit.feedback) return nodes
    val sp = hit.space ?: return pressedLookUpright(nodes, hit, p, morph)
    return sp.toWorld(pressedLookUpright(sp.toLocal(nodes), hit, p, morph))
}

private fun pressedLookUpright(nodes: List<Node>, hit: PlayHit, p: Float, morph: Boolean = true): List<Node> {
    if (p <= 0.001f || !hit.feedback) return nodes
    val c = hit.container
    val tree = buildTree(nodes)
    val thumbId = if (c != null && c.isSwitchLike(tree)) tree[c.id].orEmpty().firstOrNull { it.w == it.h }?.id else null
    val handleId = if (hit.root?.libKey == "p-slider") nodes.firstOrNull { it.parentId == hit.root.id && it.name == "Handle" }?.id else null
    iosPressedLook(nodes, hit, p)?.let { return it }
    // Standard button group: the pressed button takes 15% more width from its neighbours
    val widths = HashMap<String, Pair<Float, Float>>() // id → (dx, dw)
    val root = hit.root
    if (root?.libKey == "p-button-group" && c?.id == hit.unit.id && hit.items.size >= 2 &&
        (root.libProps["type"] ?: componentFor("p-button-group")?.defaults?.get("type")) == "standard"
    ) {
        val its = hit.items.sortedBy { it.x }
        val i = its.indexOfFirst { it.id == hit.unit.id }
        val d = hit.unit.w * 0.15f * p
        val l = its.getOrNull(i - 1)
        val r = its.getOrNull(i + 1)
        when {
            l != null && r != null -> { widths[hit.unit.id] = -d / 2f to d; widths[l.id] = 0f to -d / 2f; widths[r.id] = d / 2f to -d / 2f }
            r != null -> { widths[hit.unit.id] = 0f to d; widths[r.id] = d to -d }
            l != null -> { widths[hit.unit.id] = -d to d; widths[l.id] = 0f to -d }
        }
    }
    // Content inside a resized button stays centred in it
    val shift = HashMap<String, Float>()
    for ((id, wd) in widths) for (k in nodes.descendantIds(id)) shift[k] = wd.first + wd.second / 2f
    return nodes.map { n ->
        val wd = widths[n.id]
        val m = when {
            wd != null -> n.copy(x = n.x + wd.first, w = n.w + wd.second)
            shift[n.id] != null -> n.copy(x = n.x + shift[n.id]!!)
            else -> n
        }
        when {
            m.id == thumbId -> {
                val d = m.w + (28f - m.w) * p
                m.copy(x = m.x + (m.w - d) / 2f, y = m.y + (m.h - d) / 2f, w = d, h = d, cornerRadius = d / 2f)
            }
            m.id == handleId -> { val nw = m.w - 2f * p; m.copy(x = m.x + (m.w - nw) / 2f, w = nw) }
            morph && c != null && m.id == c.id && thumbId == null && m.type != NodeType.ELLIPSE && min(m.w, m.h) > 26f && m.w <= 240f && m.h <= 160f -> {
                val full = min(m.w, m.h) / 2f
                val pillT = max(min(m.w, m.h) * 0.26f, 8f)
                if (m.cornerRadii.size == 4 && m.cornerRadii.distinct().size > 1) {
                    // Joined buttons: outer corners square off a little, inner ones round off
                    m.copy(cornerRadii = m.cornerRadii.map { r -> val t = if (r >= full - 1f) max(pillT, full * 0.6f) else full * 0.7f; r + (t - r) * p })
                } else if (m.cornerRadius > 0f) {
                    val r = m.cornerRadius
                    val t = if (r >= full - 1f) pillT else r * 0.8f
                    m.copy(cornerRadius = r + (t - r) * p)
                } else m
            }
            else -> m
        }
    }
}

// ------------------------------------------------------------------ taps

/** M3 role colours, in the current scheme (wallpaper / accent / lavender). */
private fun role(c: Long): Long = DesignColors.mapsOf(tappedColors).first[c] ?: c

/** The palette of the component being tapped (its own "_colors"), for the parts repainted by hand. */
private var tappedColors: String? = null

private fun toggleSwitch(nodes: List<Node>, sw: Node): List<Node> {
    val tree = buildTree(nodes)
    val thumb = tree[sw.id].orEmpty().firstOrNull { it.w == it.h } ?: return nodes
    val on = thumb.box().center.x > sw.x + sw.w / 2f
    val icon = tree[sw.id].orEmpty().firstOrNull { it.type == NodeType.PATH }
    val d = if (!on || icon != null) 24f else 16f
    val nx = if (!on) sw.x + sw.w - 4f - d else sw.x + if (icon != null) 4f else 8f
    return nodes.map { n ->
        when (n.id) {
            sw.id -> n.copy(
                fills = listOf(Fill(role(if (!on) M3.primary else M3.surfaceHighest))),
                strokes = if (!on) emptyList() else listOf(StrokeStyle(role(M3.outline), 2f, align = 1)),
            )
            thumb.id -> n.copy(x = nx, y = sw.y + (sw.h - d) / 2f, w = d, h = d, cornerRadius = if (n.type == NodeType.ELLIPSE) n.cornerRadius else d / 2f, fills = listOf(Fill(role(if (!on) M3.onPrimary else M3.outline))))
            icon?.id -> n.copy(x = nx + (d - n.w) / 2f, fills = listOf(Fill(role(if (!on) M3.onPrimaryContainer else M3.surfaceHighest))))
            else -> n
        }
    }
}

/** The look of a subtree, layer by layer in order (what makes one item "selected"). */
private fun styleOf(list: List<Node>): List<String> = list.map { n ->
    "${n.type}|" + n.fills.filter { it.visible }.joinToString { it.color.toString() } + "|" + n.strokes.filter { it.visible }.joinToString { it.color.toString() + ":" + it.width } + "|" + n.fontWeight
}

private fun subtree(nodes: List<Node>, root: Node): List<Node> {
    val ids = nodes.descendantIds(root.id)
    return listOf(root) + nodes.filter { it.id in ids }
}

/**
 * Moves "selected" from one item to another in a group whose items are built alike (tabs, segments,
 * radio rows, rail / drawer / menu items, days): the tapped item takes the selected item's colours
 * and weights, the old one takes the plain look; parts only the selected item has (a check, an
 * indicator) move over to the new one, keeping their identity so they glide.
 */
fun moveSelection(nodes: List<Node>, items: List<Node>, tapped: Node): List<Node> {
    if (items.size < 2) return nodes
    val subs = items.map { subtree(nodes, it) }
    val looks = subs.map { styleOf(it) }
    // The selected item: the one that stands out — with extra parts (a check, a dot), bolder text,
    // a filled container in an accent colour. With two items the "most common look" can't tell.
    val accents = setOf(M3.primary, M3.secondaryContainer, M3.primaryContainer, M3.onPrimary, M3.onSecondaryContainer).map { role(it) }.toSet()
    fun score(i: Int): Int {
        val sub = subs[i]
        val behind = nodes.count { o -> o.parentId == items[i].parentId && items.none { it.id == o.id } && o.visible && o.type != NodeType.TEXT && o.name != "Today" && o.hasShape() && ownMark(o.box(), i, items, 16f) }
        return sub.size * 100 + behind * 1000 + sub.sumOf { n -> (if (n.fills.any { it.visible && it.color in accents }) 10 else 0) + n.fontWeight / 100 }
    }
    val counts = looks.groupingBy { it }.eachCount()
    val tapIdx = items.indexOfFirst { it.id == tapped.id }
    val maxCount = counts.values.maxOrNull() ?: return nodes
    val selIdx = if (maxCount >= 2 && counts.values.count { it == maxCount } == 1) {
        val plainLook = counts.entries.first { it.value == maxCount }.key
        items.indices.filter { looks[it] != plainLook }.maxByOrNull { score(it) } ?: -1
    } else items.indices.maxByOrNull { score(it) } ?: -1
    if (selIdx < 0 || tapIdx < 0 || selIdx == tapIdx || looks[tapIdx] == looks[selIdx] && subs[tapIdx].size == subs[selIdx].size) return nodes
    val plainIdx = if (looks[tapIdx] != looks[selIdx]) tapIdx else items.indices.first { looks[it] != looks[selIdx] }
    val sel = subs[selIdx]
    val tap = subs[tapIdx]
    val plain = subs[plainIdx]
    val byName = { list: List<Node>, root: Node ->
        val m = HashMap<String, Node>()
        val tree = buildTree(list)
        fun walk(n: Node, path: String) {
            m[path] = n
            val seen = HashMap<String, Int>()
            // Parts match by kind and order (the 1st icon, the 2nd text…), not by name: items carry
            // different icons ("Icon / Home", "Icon / Star") that are still the same part
            tree[n.id].orEmpty().forEach { c -> val k = c.type.name; val i = seen.getOrElse(k) { 0 }; seen[k] = i + 1; walk(c, "$path\u0001$k#$i") }
        }
        walk(root, "")
        m
    }
    val selMap = byName(sel, items[selIdx])
    val tapMap = byName(tap, tapped)
    val plainMap = byName(plain, items[plainIdx])
    val changes = HashMap<String, Node>()
    // Same parts: swap their looks
    for ((path, s) in selMap) {
        val t = tapMap[path] ?: continue
        val pl = plainMap[path] ?: t
        val sameFrames = s.type == NodeType.FRAME && t.type == NodeType.FRAME
        changes[t.id] = t.copy(fills = s.fills, strokes = s.strokes, fontWeight = s.fontWeight, effects = s.effects, layout = if (sameFrames) s.layout else t.layout)
        changes[s.id] = s.copy(fills = pl.fills, strokes = pl.strokes, fontWeight = pl.fontWeight, effects = pl.effects, layout = if (sameFrames) pl.layout else s.layout)
    }
    // Parts only the selected item has move to the tapped one (same place inside it)
    val dx = tapped.x - items[selIdx].x
    val dy = tapped.y - items[selIdx].y
    val extraIds = HashSet<String>()
    for ((path, s) in selMap) {
        if (path.isEmpty() || tapMap.containsKey(path)) continue
        val parentPath = path.substringBeforeLast('\u0001')
        if (selMap[parentPath]?.id in extraIds) continue
        val newParent = tapMap[parentPath] ?: continue
        val moving = listOf(s) + subtree(nodes, s).drop(1)
        moving.forEach { m -> extraIds += m.id; changes[m.id] = (changes[m.id] ?: m).let { c -> c.copy(x = c.x + dx, y = c.y + dy, parentId = if (m.id == s.id) newParent.id else c.parentId) } }
    }
    // Indicators beside the items (a tab's underline, a rail's pill) follow too
    val itemIds = items.map { it.id }.toSet()
    val sb = items[selIdx].box()
    nodes.filter { it.parentId == items[selIdx].parentId && it.id !in itemIds && it.visible }.forEach { o ->
        val ob = o.box()
        val under = ob.height <= 6f && ob.left >= sb.left - 8f && ob.right <= sb.right + 8f && ob.top >= sb.top - 2f && ob.top <= sb.bottom + 40f
        // A mark of the selection sits by the selected item only — a divider between two items isn't one
        val behind = o.type != NodeType.TEXT && ownMark(ob, selIdx, items, 16f) && o.hasShape() && o.name != "Today"
        if (under || behind) {
            (listOf(o) + subtree(nodes, o).drop(1)).forEach { m -> changes[m.id] = m.copy(x = m.x + dx, y = m.y + dy) }
        }
    }
    if (changes.isEmpty()) return nodes
    // Order: moved parts go to the end of their new parent's children (drawn on top)
    val out = nodes.map { changes[it.id] ?: it }
    return out.normalizedAround(items.first().id)
}

/**
 * Lays out again only the component around [id] (its outermost library ancestor, else its parent): a
 * whole-page relayout would also touch other components — a mirrored one would come undone.
 */
fun List<Node>.normalizedAround(id: String): List<Node> {
    val byId = associateBy { it.id }
    var top: Node? = byId[id]?.parentId?.let { byId[it] }
    var n: Node? = byId[id]
    while (n != null) { if (n.libKey != null) top = n; n = n.parentId?.let { byId[it] } }
    val root = top ?: return this
    val ids = setOf(root.id) + descendantIds(root.id)
    val laid = filter { it.id in ids }.normalized().associateBy { it.id }
    return map { laid[it.id] ?: it }
}

/** Whether a shape at [b] belongs to item [i] alone: next to it and to none of the other items. */
private fun ownMark(b: Rect, i: Int, items: List<Node>, pad: Float): Boolean {
    fun near(sb: Rect) = b.left >= sb.left - pad && b.right <= sb.right + pad && b.top >= sb.top - pad && b.bottom <= sb.bottom + pad
    if (!near(items[i].box())) return false
    return items.indices.none { j -> j != i && near(items[j].box()) }
}

/** A multi-select chip set (filter chips): the tapped chip flips between the two looks. */
private fun toggleLook(nodes: List<Node>, items: List<Node>, tapped: Node): List<Node> {
    val subs = items.map { subtree(nodes, it) }
    val looks = subs.map { styleOf(it) }
    val distinct = looks.distinct()
    if (distinct.size < 2) return nodes
    val ti = items.indexOfFirst { it.id == tapped.id }
    val other = looks.indexOfFirst { it != looks[ti] }
    if (other < 0) return nodes
    return moveSelectionPair(nodes, items[other], tapped, items)
}

/**
 * A filter chip on its own: selected ↔ not, each time from the M3 spec rather than from a neighbour's
 * look (with every chip the same there'd be nothing to copy back). Its check hides instead of going,
 * so it can come back; a chip that never had one borrows a neighbour's.
 */
private fun toggleFilterChip(nodes: List<Node>, chip: Node, items: List<Node>): List<Node> {
    val tree = buildTree(nodes)
    val kids = tree[chip.id].orEmpty()
    val check = kids.firstOrNull { it.type == NodeType.PATH }
    val on = check?.visible == true || (check == null && chip.fills.any { it.visible && it.color == role(M3.secondaryContainer) })
    val label = kids.firstOrNull { it.type == NodeType.TEXT }
    val fg = role(if (on) M3.onSurfaceVariant else M3.onSecondaryContainer)
    fun tint(n: Node) = n.copy(fills = if (n.fills.isEmpty()) n.fills else n.fills.map { it.copy(color = role(M3.onSecondaryContainer)) }, strokes = n.strokes.map { it.copy(color = role(M3.onSecondaryContainer)) })
    val out = nodes.map { n ->
        when (n.id) {
            chip.id -> n.copy(
                fills = if (on) emptyList() else listOf(Fill(role(M3.secondaryContainer))),
                strokes = if (on) listOf(StrokeStyle(role(M3.outlineVariant), 1f, align = 1)) else emptyList(),
                layout = n.layout?.copy(paddingH = if (on) 16f else 8f),
            )
            label?.id -> n.copy(fills = listOf(Fill(fg)))
            check?.id -> tint(n).copy(visible = !on)
            else -> n
        }
    }.toMutableList()
    if (!on && check == null) {
        val template = items.asSequence().flatMap { tree[it.id].orEmpty().asSequence() }.firstOrNull { it.type == NodeType.PATH }
        if (template != null) {
            val i = out.indexOfFirst { it.id == chip.id }
            out.add(i + 1, tint(template).copy(id = template.id + "-" + chip.id, parentId = chip.id, visible = true, x = chip.x + 8f, y = chip.y + (chip.h - template.h) / 2f))
        }
    }
    return out.normalizedAround(chip.id)
}

/** Gives [to] the look of [from]; a check icon only [from] has is copied in, one only [to] has goes. */
private fun moveSelectionPair(nodes: List<Node>, from: Node, to: Node, items: List<Node>): List<Node> {
    val a = subtree(nodes, from)
    val b = subtree(nodes, to)
    val changes = HashMap<String, Node>()
    val bByName = b.drop(1).groupBy { it.name }
    changes[to.id] = to.copy(fills = from.fills, strokes = from.strokes, effects = from.effects, layout = if (from.type == to.type) from.layout else to.layout)
    for (n in a.drop(1)) {
        val t = bByName[n.name]?.firstOrNull() ?: continue
        changes[t.id] = t.copy(fills = n.fills, strokes = n.strokes, fontWeight = n.fontWeight)
    }
    val out = nodes.map { changes[it.id] ?: it }.toMutableList()
    val check = a.firstOrNull { it.type == NodeType.PATH && it.parentId == from.id && b.none { x -> x.name == it.name } }
    val drop = b.firstOrNull { it.type == NodeType.PATH && it.parentId == to.id && a.none { x -> x.name == it.name } }
    if (check != null) {
        // Right after the chip itself: first among its children, so auto layout puts it before the label
        val i = out.indexOfFirst { it.id == to.id }
        out.add(i + 1, check.copy(id = check.id + "-" + to.id, parentId = to.id, x = to.x + (check.x - from.x), y = to.y + (check.y - from.y)))
    } else if (drop != null) out.removeAll { it.id == drop.id }
    return out.normalizedAround(to.id)
}

/**
 * Taps on a library component without its own settings, or parts of any component: selection in
 * groups, switches, chevrons that flip, snackbars and dialogs that go away.
 */
fun tapStatic(nodes: List<Node>, hit: PlayHit): TapOutcome {
    val tree = buildTree(nodes)
    val root = hit.root
    val key = root?.libKey
    val unit = hit.unit
    if (unit.isSwitchLike(tree)) return TapOutcome(toggleSwitch(nodes, unit), consumed = true)
    when (key) {
        "rail" -> if (root != null && unit.type == NodeType.PATH && unit.parentId == root.id) return TapOutcome(tapRail(nodes, root, unit), consumed = true)
        "date-picker" -> if (root != null && unit.type == NodeType.TEXT && unit.name == "Date") return TapOutcome(tapDate(nodes, root, unit), consumed = true)
        "time-picker" -> if (root != null) {
            if (unit.type == NodeType.TEXT && unit.name == "Hour") return TapOutcome(tapHour(nodes, root, unit), consumed = true)
            if (unit.name == "Hours" || unit.name == "Minutes") return TapOutcome(tapTimeBox(nodes, root, unit), consumed = true)
        }
        "chip-filter" -> if (unit.type == NodeType.FRAME && unit.parentId == root?.id) return TapOutcome(toggleFilterChip(nodes, unit, hit.items), consumed = true)
        "segmented", "tabs", "radio", "rail", "m3e-rail-expanded", "drawer", "date-picker", "menu", "icon-buttons-group" ->
            if (hit.items.size >= 2) return TapOutcome(moveSelection(nodes, hit.items, unit), consumed = true)
        "m3e-split", "m3e-segmented-list" -> {
            // The chevron of the tapped part flips (opens / closes)
            val chevron = (listOf(unit) + subtree(nodes, unit)).lastOrNull { it.type == NodeType.PATH && (it.name.contains("Expand") || it.name.contains("Arrow") || it.name.contains("Keyboard")) }
            if (chevron != null) return TapOutcome(nodes.map { if (it.id == chevron.id) it.copy(rotation = if (it.rotation == 0f) 180f else 0f) else it }, consumed = true)
        }
        "snackbar", "dialog", "banner", "tooltip" -> if (root != null && (unit.id != root.id || key == "banner")) {
            // Its action dismisses it
            return TapOutcome(nodes.map { if (it.id == root.id) it.copy(visible = false) else it }, consumed = true)
        }
        "side-sheet", "sheet", "dialog" -> if (root != null && (unit.name.contains("Close") || (key == "side-sheet" && unit.name == "Button"))) {
            // ✕ (and a side sheet's action) closes it
            return TapOutcome(nodes.map { if (it.id == root.id) it.copy(visible = false) else it }, consumed = true)
        }
        "search", "m3e-search-app-bar", "tf-error", "tf-filled", "tf-outlined" -> if (unit.type != NodeType.PATH && unit.type != NodeType.ELLIPSE && unit.name != "Avatar") {
            val textNode = subtree(nodes, root!!).filter { it.type == NodeType.TEXT }.maxByOrNull { it.fontSize * 1000 + it.w }
            if (textNode != null) return TapOutcome(nodes, edit = textNode.id, consumed = true)
        }
        "topbar", "topbar-large" -> if (root != null && unit.x - root.x < 64f && (listOf(unit) + subtree(nodes, unit)).any { it.type == NodeType.PATH && it.name.contains("Arrow") }) return TapOutcome(nodes, back = true, consumed = true)
    }
    // Any group of alike items that shows one as selected (tabs, segments, menus built by hand…)
    if (hit.items.size >= 2) {
        val looks = hit.items.map { styleOf(subtree(nodes, it)) }
        val unique = looks.filter { l -> looks.count { it == l } == 1 }
        if (looks.distinct().size == 2 && unique.size == 1) {
            return TapOutcome(moveSelection(nodes, hit.items, unit), consumed = true)
        }
    }
    return TapOutcome(nodes)
}

private fun dist(a: Offset, b: Offset) = (a - b).getDistance()

/** Puts [id] right before [beforeId] in drawing order (a selection circle goes under its label). */
private fun List<Node>.moveBefore(id: String, beforeId: String): List<Node> {
    val n = firstOrNull { it.id == id } ?: return this
    val rest = filter { it.id != id }.toMutableList()
    val i = rest.indexOfFirst { it.id == beforeId }
    if (i < 0) return this
    rest.add(i, n)
    return rest
}

/** Rail: the indicator pill glides to the tapped destination, icon colours swap. */
private fun tapRail(nodes: List<Node>, root: Node, unit: Node): List<Node> {
    val icons = railIcons(nodes, root)
    val ind = nodes.firstOrNull { it.parentId == root.id && it.name == "Active indicator" } ?: return nodes
    val cur = icons.minByOrNull { abs(it.box().center.y - ind.box().center.y) } ?: return nodes
    if (cur.id == unit.id) return nodes
    val cy = unit.box().center.y
    return nodes.map { n ->
        when (n.id) {
            ind.id -> n.copy(y = cy - n.h / 2f)
            unit.id -> n.copy(fills = cur.fills, strokes = cur.strokes)
            cur.id -> n.copy(fills = unit.fills, strokes = unit.strokes)
            else -> n
        }
    }
}

/** Date picker: the selected circle moves to the tapped day; the headline follows. */
private fun tapDate(nodes: List<Node>, root: Node, unit: Node): List<Node> {
    val dot = nodes.firstOrNull { it.parentId == root.id && it.name == "Selected" } ?: return nodes
    val dates = nodes.filter { it.parentId == root.id && it.name == "Date" }
    val cur = dates.minByOrNull { dist(it.box().center, dot.box().center) } ?: return nodes
    if (cur.id == unit.id) return nodes
    val today = nodes.firstOrNull { it.parentId == root.id && it.name == "Today" }
    val curIsToday = today != null && dist(today.box().center, cur.box().center) < 6f
    val cc = unit.box().center
    val head = nodes.firstOrNull { it.parentId == root.id && it.name == "Headline" }
    // The weekday follows from the one shown now: as many days on as the columns moved
    // Columns counted from the grid's own left edge (the picker may have been stretched around it)
    val gridLeft = dates.minOfOrNull { it.box().center.x } ?: (root.x + 12f)
    fun col(n: Node) = ((n.box().center.x - gridLeft) / 48f).let { kotlin.math.round(it).toInt() }
    val ru = head?.text?.contains("авг") == true
    val names = if (ru) listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс") else listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    val wd0 = names.indexOfFirst { head?.text?.startsWith(it) == true }.coerceAtLeast(0)
    val wd = ((wd0 + col(unit) - col(cur)) % 7 + 7) % 7
    val day = unit.text.trim()
    val headText = if (ru) names[wd] + ", $day авг." else names[wd] + ", Aug $day"
    return nodes.map { n ->
        when (n.id) {
            // Keeps exactly the offset it had from its old day (the design's own placement)
            dot.id -> (cc - cur.box().center).let { d -> n.copy(x = n.x + d.x, y = n.y + d.y) }
            unit.id -> n.copy(fills = cur.fills, fontWeight = 500)
            cur.id -> n.copy(fills = listOf(Fill(role(if (curIsToday) M3.primary else M3.onSurface))), fontWeight = 400)
            head?.id -> n.copy(text = headText)
            else -> n
        }
    }.moveBefore(dot.id, unit.id)
}

/** Position of a dial label: 0 at the top, clockwise to 11. */
private fun dialIndex(dc: Offset, n: Node): Int {
    val c = n.box().center
    val a = kotlin.math.atan2((c.y - dc.y).toDouble(), (c.x - dc.x).toDouble()) + kotlin.math.PI / 2
    return ((kotlin.math.round(a / (kotlin.math.PI / 6)).toInt() % 12) + 12) % 12
}

/** Points the dial at [target]: the selector circle and the hand move there, label colours follow. */
private fun pointDial(nodes: List<Node>, dial: Node, target: Node): List<Node> {
    val sel = nodes.firstOrNull { it.parentId == dial.id && it.name == "Selector" } ?: return nodes
    val labels = nodes.filter { it.parentId == dial.id && it.name == "Hour" }
    val on = labels.minByOrNull { dist(it.box().center, sel.box().center) }
    val onFill = on?.fills ?: listOf(Fill(role(M3.onPrimary)))
    val offFill = labels.firstOrNull { it.id != on?.id }?.fills ?: listOf(Fill(role(M3.onSurface)))
    val cc = target.box().center
    val dc = dial.box().center
    val end = dc + (cc - dc) * 0.75f
    val hand = nodes.firstOrNull { it.parentId == dial.id && it.name == "Hand" }
    val l = min(dc.x, end.x); val t = min(dc.y, end.y)
    return nodes.map { n ->
        when {
            n.id == sel.id -> if (on != null) (cc - on.box().center).let { d -> n.copy(x = n.x + d.x, y = n.y + d.y) } else n.copy(x = cc.x - n.w / 2f, y = cc.y - n.h / 2f)
            n.id == hand?.id -> n.copy(
                x = l, y = t, w = abs(end.x - dc.x).coerceAtLeast(0.01f), h = abs(end.y - dc.y).coerceAtLeast(0.01f),
                segs = emptyList(), points = listOf(Pt(dc.x - l, dc.y - t), Pt(end.x - l, end.y - t)), closed = false,
            )
            n.parentId == dial.id && n.name == "Hour" -> n.copy(fills = if (n.id == target.id) onFill else offFill)
            else -> n
        }
    }.moveBefore(sel.id, target.id)
}

/** Whether the time picker's dial is showing minutes (the Minutes box is the selected one). */
private fun minutesMode(nodes: List<Node>, root: Node): Boolean {
    val h = nodes.firstOrNull { it.parentId == root.id && it.name == "Hours" } ?: return false
    val m = nodes.firstOrNull { it.parentId == root.id && it.name == "Minutes" } ?: return false
    return m.fills.firstOrNull()?.color == role(M3.primaryContainer) && h.fills.firstOrNull()?.color != role(M3.primaryContainer)
}

/** Time picker: the selector and the hand turn to the tapped number; the hours or minutes box shows it. */
private fun tapHour(nodes: List<Node>, root: Node, unit: Node): List<Node> {
    val dial = nodes.firstOrNull { it.id == unit.parentId } ?: return nodes
    val sel = nodes.firstOrNull { it.parentId == dial.id && it.name == "Selector" } ?: return nodes
    val hours = nodes.filter { it.parentId == dial.id && it.name == "Hour" }
    val cur = hours.minByOrNull { dist(it.box().center, sel.box().center) } ?: return nodes
    if (cur.id == unit.id) return nodes
    val box = nodes.firstOrNull { it.parentId == root.id && it.name == (if (minutesMode(nodes, root)) "Minutes" else "Hours") }
    val value = box?.let { b -> nodes.firstOrNull { it.parentId == b.id && it.type == NodeType.TEXT } }
    return pointDial(nodes, dial, unit).map { n -> if (n.id == value?.id) n.copy(text = unit.text.trim().padStart(2, '0')) else n }
}

/** Time picker: tapping the hours or the minutes box turns the dial into that one. */
private fun tapTimeBox(nodes: List<Node>, root: Node, box: Node): List<Node> {
    val hBox = nodes.firstOrNull { it.parentId == root.id && it.name == "Hours" } ?: return nodes
    val mBox = nodes.firstOrNull { it.parentId == root.id && it.name == "Minutes" } ?: return nodes
    val toMinutes = box.id == mBox.id
    if (toMinutes == minutesMode(nodes, root)) return nodes
    val (on, off) = if (toMinutes) mBox to hBox else hBox to mBox
    val onVal = nodes.firstOrNull { it.parentId == on.id && it.type == NodeType.TEXT }
    val offVal = nodes.firstOrNull { it.parentId == off.id && it.type == NodeType.TEXT }
    val dial = nodes.firstOrNull { it.parentId == root.id && it.name == "Dial" } ?: return nodes
    val dc = dial.box().center
    val v = onVal?.text?.trim()?.toIntOrNull() ?: 0
    val want = if (toMinutes) ((v + 2) / 5) % 12 else v % 12
    var out = nodes.map { n ->
        when {
            n.id == on.id -> n.copy(fills = off.fills)
            n.id == off.id -> n.copy(fills = on.fills)
            n.id == onVal?.id -> n.copy(fills = offVal?.fills ?: n.fills)
            n.id == offVal?.id -> n.copy(fills = onVal?.fills ?: n.fills)
            n.parentId == dial.id && n.name == "Hour" -> {
                val i = dialIndex(dc, n)
                n.copy(text = if (toMinutes) (i * 5).toString().padStart(2, '0') else if (i == 0) "12" else "$i")
            }
            else -> n
        }
    }
    val target = out.filter { it.parentId == dial.id && it.name == "Hour" }.firstOrNull { dialIndex(dc, it) == want } ?: return out
    out = pointDial(out, dial, target)
    return out
}

// ------------------------------------------------------------------ configurable components

/**
 * Rebuilds a configurable component with new settings, keeping the identity of every part that still
 * exists (matched by its place and name), so the change can glide instead of jumping.
 */
/**
 * Rebuilds the component [rootId] with [props] — keeping what was done to it by hand, like an instance in Figma:
 * the current parts are compared with a clean build from the settings they had, and every difference (a part hidden
 * or deleted, a colour, a text, an icon, a layer added inside it) is carried over to the new build.
 */
fun List<Node>.withComponentProps(rootId: String, props: Map<String, String>, fit: (List<Node>) -> List<Node>): List<Node> {
    val root = firstOrNull { it.id == rootId } ?: return this
    val comp = componentFor(root.libKey) ?: return this
    val ids = setOf(rootId) + descendantIds(rootId)
    val current = filter { it.id in ids }
    val worn = wornScheme(root, current, comp, fit)
    val before = pristineBuild(root, comp, root.libProps, fit, worn)
    val fresh = pristineBuild(root, comp, props, fit, worn.takeIf { props["_colors"] == root.libProps["_colors"] })
    var merged = mergeOverrides(root, current, before, fresh, fit)
    merged = merged.map {
        if (it.id == rootId) it.copy(
            parentId = root.parentId, libKey = comp.id, libProps = props, rotation = 0f, opacity = root.opacity, name = root.name,
            visible = root.visible, locked = root.locked, reaction = root.reaction, interactions = root.interactions, scrollFixed = root.scrollFixed,
            constraintH = root.constraintH, constraintV = root.constraintV, absolute = root.absolute, part = root.part,
            tiltX = root.tiltX, tiltY = root.tiltY, camera = root.camera, depth = root.depth, depthShade = root.depthShade, depthColor = root.depthColor, bevel = root.bevel, lightDir = root.lightDir, gloss = root.gloss,
        ) else it
    }
    if (root.rotation != 0f) merged = merged.rotateSubtree(merged.map { it.id }.toSet(), merged.first { it.id == rootId }.center(), root.rotation)
    val idx = indexOfFirst { it.id == rootId }
    val rest = filter { it.id !in ids }.toMutableList()
    rest.addAll(take(idx).count { it.id !in ids }, merged)
    return rest
}

/**
 * The scheme a component's colours come from when it isn't the file's own (the file got another accent later, and its
 * layers kept theirs): rebuilt in the file's colours it would come out half old, half new. Null: the file's, or its own.
 */
private fun wornScheme(root: Node, current: List<Node>, comp: ParamComponent, fit: (List<Node>) -> List<Node>): Pair<Map<Long, Long>, Map<Long, Long>>? {
    if (ownKit(comp.id) || !root.libProps["_colors"].isNullOrEmpty()) return null
    val dark = root.libProps["_dark"] == "true"
    // Roles of the clean build next to the colours its parts have now
    val raw = pristineBuild(root, comp, root.libProps - "_dark", fit, emptyMap<Long, Long>() to M3Dark)
    val legacy by lazy { playKeys(current) { n -> if (n.id == root.id) "root" else null } }
    val now = HashMap<String, Node>()
    for (c in current) (if (c.id == root.id) "root" else c.part ?: legacy[c.id])?.let { now[it] = c }
    val pairs = ArrayList<Pair<Long, Long>>()
    for (n in raw) {
        val c = now[if (n.id == root.id) "root" else n.part ?: continue] ?: continue
        if (n.fills.size == c.fills.size) n.fills.forEachIndexed { i, f -> pairs += (f.color or 0xFF000000L) to (c.fills[i].color or 0xFF000000L) }
        if (n.strokes.size == c.strokes.size) n.strokes.forEachIndexed { i, s -> pairs += (s.color or 0xFF000000L) to (c.strokes[i].color or 0xFF000000L) }
    }
    val roles = pairs.filter { it.first in M3Dark }
    if (roles.isEmpty()) return null
    fun hits(m: Pair<Map<Long, Long>, Map<Long, Long>>) = roles.count { (k, v) -> v == (if (dark) m.second[k] ?: M3Dark.getValue(k) else m.first[k] ?: k) }
    val own = hits(DesignColors.roles to DesignColors.darkRoles)
    if (own == roles.size) return null
    val best = DesignColors.knownMaps(DesignColors.docSeeds).maxByOrNull { hits(it) } ?: return null
    return best.takeIf { hits(it) > own }
}

/** The component as its settings alone make it, laid out, at [root]'s place, upright, each part named by its key. */
private fun pristineBuild(root: Node, comp: ParamComponent, props: Map<String, String>, fit: (List<Node>) -> List<Node>, scheme: Pair<Map<Long, Long>, Map<Long, Long>>? = null): List<Node> {
    val maps = scheme ?: DesignColors.mapsOf(props["_colors"])
    val built = comp.build(Offset(root.x, root.y), props.buildProps(comp)).themed(maps = maps).let { if (props["_dark"] == "true") it.m3Appearance(true, maps = maps) else it }
    if (built.isEmpty()) return built
    val rootNew = built.first { r -> built.none { it.id == r.parentId } }
    var adjusted = built.map {
        if (it.id == rootNew.id) it.copy(id = root.id, parentId = null) else if (it.parentId == rootNew.id) it.copy(parentId = root.id) else it
    }
    val fw = props["_w"]?.toFloatOrNull()
    val fh = props["_h"]?.toFloatOrNull()
    if (fw != null && fh != null && !comp.drawsAtSize) {
        val laid = fit(adjusted).normalized()
        val r0 = laid.first { it.id == root.id }
        // (documents made before components stretched this way keep the look they have)
        adjusted = if (props["_v"] == "2") laid.broughtTo(root.id, comp, props, fw, fh) else laid.resizeComponent(root.id, Rect(r0.x, r0.y, r0.x + fw, r0.y + fh))
    }
    var prepared = fit(adjusted).normalized()
    if (fw != null && fh != null && comp.drawsAtSize && props["_v"] == "2") prepared = fit(prepared.broughtTo(root.id, comp, props, fw, fh)).normalized()
    return prepared.withParts(root.id)
}

/** Names every part of the component [rootId] by its key (once named, a part keeps its key even if siblings go). */
fun List<Node>.withParts(rootId: String): List<Node> {
    val keys = playKeys(this) { n -> if (n.id == rootId) "root" else null }
    return map { if (it.id == rootId) it else it.copy(part = keys[it.id]) }
}

private fun near(a: Float, b: Float) = kotlin.math.abs(a - b) < 0.5f

/** [this] (a part of the new build) with what was changed by hand: [c] as it is now, compared with [o] as it was built. */
private fun Node.overriddenBy(o: Node, c: Node): Node {
    var m = this
    if (c.visible != o.visible) m = m.copy(visible = c.visible)
    if (!near(c.opacity * 100f, o.opacity * 100f)) m = m.copy(opacity = c.opacity)
    if (c.fills != o.fills) m = m.copy(fills = c.fills)
    if (c.strokes != o.strokes) m = m.copy(strokes = c.strokes)
    if (c.effects != o.effects) m = m.copy(effects = c.effects)
    if (c.shadow != o.shadow) m = m.copy(shadow = c.shadow)
    if (c.blend != o.blend) m = m.copy(blend = c.blend)
    if (!near(c.cornerRadius, o.cornerRadius)) m = m.copy(cornerRadius = c.cornerRadius)
    if (c.cornerSmoothing != o.cornerSmoothing) m = m.copy(cornerSmoothing = c.cornerSmoothing)
    if (c.tiltX != o.tiltX || c.tiltY != o.tiltY || c.depth != o.depth || c.bevel != o.bevel || c.gloss != o.gloss || c.camera != o.camera || c.depthShade != o.depthShade || c.depthColor != o.depthColor || c.lightDir != o.lightDir)
        m = m.copy(tiltX = c.tiltX, tiltY = c.tiltY, depth = c.depth, bevel = c.bevel, gloss = c.gloss, camera = c.camera, depthShade = c.depthShade, depthColor = c.depthColor, lightDir = c.lightDir)
    if (c.cornerRadii != o.cornerRadii) m = m.copy(cornerRadii = c.cornerRadii)
    if (c.name != o.name) m = m.copy(name = c.name)
    if (c.locked != o.locked) m = m.copy(locked = c.locked)
    if (c.clip != o.clip) m = m.copy(clip = c.clip)
    if (c.layout != o.layout) m = m.copy(layout = c.layout)
    if (c.absolute != o.absolute) m = m.copy(absolute = c.absolute)
    if (c.interactions != o.interactions) m = m.copy(interactions = c.interactions)
    if (c.reaction != o.reaction) m = m.copy(reaction = c.reaction)
    if (c.isMask != o.isMask) m = m.copy(isMask = c.isMask)
    if (c.motion != o.motion) m = m.copy(motion = c.motion)
    if (c.timeline != o.timeline) m = m.copy(timeline = c.timeline)
    if (c.trim != o.trim) m = m.copy(trim = c.trim)
    if (c.flipX != o.flipX || c.flipY != o.flipY) m = m.copy(flipX = c.flipX, flipY = c.flipY)
    if (!near(c.rotation, o.rotation)) m = m.copy(rotation = c.rotation)
    // Text
    if (c.text != o.text) m = m.copy(text = c.text)
    if (!near(c.fontSize, o.fontSize)) m = m.copy(fontSize = c.fontSize)
    if (c.fontWeight != o.fontWeight) m = m.copy(fontWeight = c.fontWeight)
    if (c.italic != o.italic) m = m.copy(italic = c.italic)
    if (c.font != o.font || c.fontFamily != o.fontFamily) m = m.copy(font = c.font, fontFamily = c.fontFamily)
    if (c.textAlign != o.textAlign) m = m.copy(textAlign = c.textAlign)
    if (!near(c.letterSpacing * 10f, o.letterSpacing * 10f)) m = m.copy(letterSpacing = c.letterSpacing)
    if (!near(c.lineHeight, o.lineHeight)) m = m.copy(lineHeight = c.lineHeight)
    if (c.textDecoration != o.textDecoration || c.textCase != o.textCase) m = m.copy(textDecoration = c.textDecoration, textCase = c.textCase)
    // Shape (an icon swapped for another) and image
    val shapeChanged = c.type != o.type || c.segs != o.segs || c.points != o.points
    if (shapeChanged) m = m.copy(type = c.type, segs = c.segs, points = c.points, closed = c.closed, smooth = c.smooth, evenOdd = c.evenOdd, w = c.w, h = c.h)
    if (c.imageId != o.imageId || c.imageScale != o.imageScale) m = m.copy(imageId = c.imageId, imageScale = c.imageScale, imgX = c.imgX, imgY = c.imgY, imgW = c.imgW, imgH = c.imgH)
    // A size set by hand (not one that comes from text or from hugging the content)
    val sized = !shapeChanged && m.type != NodeType.TEXT && o.layout?.let { it.hugsW || it.hugsH } != true && (!near(c.w, o.w) || !near(c.h, o.h))
    if (sized) m = m.copy(w = c.w, h = c.h)
    return m
}

/**
 * Lays [fresh] (the new build) over [current] (the component as it is): parts deleted by hand stay deleted, parts
 * changed keep their changes, layers added by hand keep their place among their siblings.
 */
internal fun mergeOverrides(root: Node, current: List<Node>, before: List<Node>, fresh: List<Node>, fit: (List<Node>) -> List<Node>): List<Node> {
    val legacy by lazy { playKeys(current) { n -> if (n.id == root.id) "root" else null } }
    fun partOf(c: Node): String? = if (c.id == root.id) "root" else c.part ?: legacy[c.id]
    fun keyOf(n: Node): String = if (n.id == root.id) "root" else n.part ?: ""
    val beforeByPart = before.associateBy { keyOf(it) }
    val freshByPart = fresh.associateBy { keyOf(it) }
    val curByPart = HashMap<String, Node>()
    val extras = ArrayList<Node>()
    for (c in current) {
        val k = partOf(c)
        if (k != null && k !in curByPart && (k in beforeByPart || k in freshByPart)) curByPart[k] = c else extras += c
    }
    val freshById = fresh.associateBy { it.id }
    val beforeById = before.associateBy { it.id }
    val curById = current.associateBy { it.id }
    // Final ids: a part keeps the id it has now
    val finalId = HashMap<String, String>()
    for (n in fresh) finalId[n.id] = curByPart[keyOf(n)]?.id ?: n.id
    val out = ArrayList<Node>()
    val kept = HashSet<String>()
    val shift = HashMap<String, Offset>()
    for (n in fresh) {
        val k = keyOf(n)
        val parentKept = n.parentId == null || n.parentId !in freshById || finalId[n.parentId] in kept
        if (!parentKept) continue
        val o = beforeByPart[k]
        val c = curByPart[k]
        // Built before, gone now: deleted by hand
        if (o != null && c == null && n.id != root.id) continue
        var m = if (o != null && c != null) n.overriddenBy(o, c) else n
        // Moved by hand inside a frame that doesn't lay itself out: the same nudge, relative to its parent
        if (o != null && c != null && n.id != root.id) {
            val np = n.parentId?.let { freshById[it] }
            val op = o.parentId?.let { beforeById[it] }
            val cp = c.parentId?.let { curById[it] }
            if (np != null && op != null && cp != null && (np.layout == null || np.layout.direction == app.maket.model.LayoutDirection.NONE || c.absolute)) {
                val d = Offset((c.x - cp.x) - (o.x - op.x), (c.y - cp.y) - (o.y - op.y))
                if (!near(d.x, 0f) || !near(d.y, 0f)) shift[m.id] = d
            }
        }
        m = m.copy(id = finalId[n.id]!!, parentId = n.parentId?.let { finalId[it] ?: it })
        out += m
        kept += m.id
    }
    // Layers added by hand: after the sibling they followed, or first inside their parent
    for (e in extras) {
        val pid = e.parentId ?: continue
        if (pid !in kept) continue
        val siblings = current.filter { it.parentId == pid }
        val prev = siblings.subList(0, siblings.indexOf(e)).lastOrNull { it.id in kept }
        val at = if (prev != null) {
            val sub = out.descendantIds(prev.id) + prev.id
            out.indexOfLast { it.id in sub } + 1
        } else out.indexOfFirst { it.id == pid } + 1
        out.add(at.coerceIn(0, out.size), e)
        kept += e.id
    }
    var list: List<Node> = out
    if (shift.isNotEmpty()) for ((id, d) in shift) list = list.translateSubtrees(listOf(id), d.x, d.y)
    return fit(list).normalized()
}

/** Keys by place and name (the n-th "Handle" in the same parent); [anchor] fixes some keys. */
fun playKeys(list: List<Node>, anchor: (Node) -> String?): Map<String, String> {
    val byId = list.associateBy { it.id }
    val byParent = list.groupBy { it.parentId }
    val keys = HashMap<String, String>()
    fun keyOf(n: Node): String {
        keys[n.id]?.let { return it }
        val k = anchor(n) ?: run {
            val p = n.parentId?.let { byId[it] }
            val prefix = if (p == null) "" else keyOf(p)
            val same = byParent[n.parentId].orEmpty().filter { it.name == n.name }
            "$prefix/${n.name}#${same.indexOf(n)}"
        }
        keys[n.id] = k
        return k
    }
    list.forEach { keyOf(it) }
    return keys
}

/** A tap on [hit]: configurable components change their settings, the rest go through [tapStatic]. */
fun tapComponent(nodes: List<Node>, hit: PlayHit, w: Offset, fit: (List<Node>) -> List<Node>): TapOutcome {
    val sp = hit.space
    if (sp != null) {
        // Worked on upright, turned back (the component keeps its turn / mirror after any rebuild)
        val local = sp.toLocal(nodes)
        val o = tapComponentUpright(local, hit, sp.pointToLocal(w), fit)
        if (o.nodes === local) return TapOutcome(nodes, o.back, o.edit, o.consumed)
        return TapOutcome(sp.toWorld(o.nodes), o.back, o.edit, o.consumed)
    }
    return tapComponentUpright(nodes, hit, w, fit)
}

private fun tapComponentUpright(nodes: List<Node>, hit: PlayHit, w: Offset, fit: (List<Node>) -> List<Node>): TapOutcome {
    tappedColors = hit.root?.libProps?.get("_colors")
    val out = try { tapComponentRaw(nodes, hit, w, fit) } finally { tappedColors = null }
    if (out.nodes === nodes) return out
    // Something went away inside an auto-layout frame (a dismissed dialog, a FAB menu's items): that
    // frame keeps its layout as it is, so nothing around it slides into the gap later
    val before = nodes.associateBy { it.id }
    // Only a whole component going away counts — parts inside a component reflow as it's rebuilt
    val freeze = out.nodes.filter { n -> n.libKey != null && before[n.id]?.let { it.visible && !n.visible } == true }.mapNotNull { it.parentId }.toSet()
    if (freeze.isEmpty()) return out
    return TapOutcome(out.nodes.map { if (it.id in freeze && it.layout != null) it.copy(layout = null) else it }, out.back, out.edit, out.consumed)
}

private fun tapComponentRaw(nodes: List<Node>, hit: PlayHit, w: Offset, fit: (List<Node>) -> List<Node>): TapOutcome {
    tapIos(nodes, hit, w, fit)?.let { return it }
    val tree = buildTree(nodes)
    if (hit.unit.isSwitchLike(tree) && hit.root?.libKey != "p-switch") return tapStatic(nodes, hit)
    val root = hit.root ?: return tapStatic(nodes, hit)
    val comp = componentFor(root.libKey) ?: return tapStatic(nodes, hit)
    val p = comp.defaults + root.libProps
    fun set(vararg kv: Pair<String, String>) = TapOutcome(nodes.withComponentProps(root.id, p + kv, fit), consumed = true)
    fun flip(k: String) = (p[k] != "true").toString()
    return when (root.libKey) {
        "p-switch" -> if (p["disabled"] == "true") TapOutcome(nodes, consumed = true) else set("checked" to flip("checked"))
        "p-checkbox" -> set("state" to if (p["state"] == "off") "checked" else "off")
        "p-chip" -> when (p["type"]) {
            "filter" -> set("selected" to flip("selected"))
            // An input chip's ✕ removes it
            "input" -> if (w.x > root.x + root.w - 36f) TapOutcome(nodes.map { if (it.id == root.id) it.copy(visible = false) else it }, consumed = true) else set("selected" to flip("selected"))
            else -> TapOutcome(nodes)
        }
        "p-button", "p-icon-button" -> if (p["toggle"] == "true") set("selected" to flip("selected")) else TapOutcome(nodes)
        "p-navbar" -> {
            val n = (p["count"]?.toFloatOrNull() ?: 4f).toInt().coerceAtLeast(1)
            val i = ((w.x - root.x) / (root.w / n)).toInt().coerceIn(0, n - 1)
            set("selected" to (i + 1).toString())
        }
        "p-toolbar", "p-button-group" -> {
            val i = hit.index
            if (i >= 0 && hit.items.size >= 2) set("selected" to (i + 1).toString()) else TapOutcome(nodes)
        }
        "p-fab-menu" -> {
            // The ✕ folds the menu into a FAB (its "+" is the ✕ turned 45°) and back; picking an item
            // closes the menu too, as in M3 Expressive
            val kids = tree[root.id].orEmpty()
            val fab = kids.lastOrNull { it.name == "Close" } ?: kids.lastOrNull() ?: return TapOutcome(nodes)
            val items = kids.filter { it.id != fab.id }
            val open = items.any { it.visible }
            val onFab = hit.unit.id == fab.id || subtree(nodes, fab).any { it.id == hit.unit.id }
            if (!onFab && !open) return TapOutcome(nodes)
            val icon = tree[fab.id].orEmpty().firstOrNull { it.type == NodeType.PATH }
            val item = items.firstOrNull()
            val itemIcon = item?.let { tree[it.id].orEmpty().firstOrNull { k -> k.type == NodeType.PATH } }
            val solid = role(when (p["color"]) { "secondary" -> M3.secondaryContainer; "tertiary" -> M3.tertiaryContainer; else -> M3.primary })
            val solidFg = role(when (p["color"]) { "secondary" -> M3.onSecondaryContainer; "tertiary" -> M3.onTertiaryContainer; else -> M3.onPrimary })
            TapOutcome(nodes.map { n ->
                when {
                    // The column stops laying itself out: hidden items would otherwise collapse it and
                    // the FAB would ride up to where the top item was
                    n.id == root.id -> n.copy(layout = null)
                    n.parentId == root.id && n.id != fab.id -> n.copy(visible = !open)
                    n.id == icon?.id -> n.copy(
                        rotation = if (open) 45f else 0f,
                        fills = if (open) itemIcon?.fills ?: n.fills else n.fills.map { it.copy(color = solidFg) },
                        strokes = if (open) itemIcon?.strokes ?: n.strokes else n.strokes.map { it.copy(color = solidFg) },
                    )
                    n.id == fab.id -> n.copy(cornerRadius = if (open) 16f else fab.h / 2f, fills = if (open) item?.fills ?: n.fills else listOf(Fill(solid)))
                    else -> n
                }
            }, consumed = true)
        }
        "p-top-bar" -> if ((p["nav"] ?: "back") == "back" && w.x - root.x < 56f) TapOutcome(nodes, back = true, consumed = true) else TapOutcome(nodes)
        // The trailing ✕ clears the field (and keeps it focused)
        "p-text-field" -> if (p["trailing"] == "true" && p["state"] != "error" && w.x > root.x + root.w - 48f && p["value"].orEmpty().isNotEmpty())
            TapOutcome(nodes.withComponentProps(root.id, p + ("value" to ""), fit), edit = root.id, consumed = true)
        else TapOutcome(nodes, edit = root.id, consumed = true)
        "p-slider" -> {
            // A tap on the track jumps to that value
            val v = ((w.x - root.x) / root.w.coerceAtLeast(1f) * 100f).coerceIn(0f, 100f).toInt().toString()
            if (p["value"] == v) TapOutcome(nodes, consumed = true) else set("value" to v)
        }
        else -> tapStatic(nodes, hit)
    }
}

// ------------------------------------------------------------------ prototype: triggers and scrolling

/** The top-most layer under [w] that has interactions of its own: layers without any don't block it (Figma's hotspots). */
fun hotspotAt(nodes: List<Node>, frameId: String, w: Offset): Node? {
    val tree = buildTree(nodes)
    fun visit(list: List<Node>): Node? {
        for (n in list.asReversed()) {
            if (!n.visible || n.opacity <= 0.01f) continue
            val kids = tree[n.id].orEmpty()
            if (kids.isNotEmpty() && !(n.type == NodeType.FRAME && n.clip && !n.hitSelf(w, 0f))) visit(kids)?.let { return it }
            if (n.hasInteractions && n.hitSelf(w, 3f)) return n
        }
        return null
    }
    return visit(tree[frameId].orEmpty())
}

/**
 * The layers under [w], deepest first, ending with the screen itself (frame-level interactions). When
 * nothing there reacts, the chain of the hotspot under it (a button under its label) is used instead.
 */
fun playChain(nodes: List<Node>, frameId: String, w: Offset): List<Node> {
    val frame = listOfNotNull(nodes.firstOrNull { it.id == frameId })
    val chain = hitChain(nodes, frameId, w)
    if (chain.none { it.hasInteractions }) {
        val hs = hotspotAt(nodes, frameId, w)
        if (hs != null) {
            val map = nodes.associateBy { it.id }
            val out = ArrayList<Node>()
            var n: Node? = hs
            while (n != null && n.id != frameId) { out += n; n = n.parentId?.let { map[it] } }
            return out + frame
        }
    }
    return chain + frame
}

/** The first interaction along [chain] (deepest layer first) that [accept]s — events bubble up, like Figma. */
fun firstInteraction(chain: List<Node>, accept: (Reaction) -> Boolean): Pair<Node, Reaction>? {
    for (n in chain) n.allInteractions.firstOrNull(accept)?.let { return n to it }
    return null
}

/**
 * The page with frames scrolled: every layer inside a frame that has a scroll offset moves by it
 * ([sign] -1 moves them back) — except layers set to stay fixed, which keep their place on screen, and sticky ones,
 * which stop at the frame's edge. [base]: the page as designed, when [nodes] isn't it (the way back needs it).
 * [viewH]: the visible height of a screen taller than its device; what is fixed near its bottom sits at the bottom seen.
 */
fun applyScroll(nodes: List<Node>, scrolls: Map<String, Offset>, sign: Float = 1f, base: List<Node> = nodes, viewH: (Node) -> Float = { it.h }): List<Node> {
    val tall = base.filter { it.parentId == null && it.type == NodeType.FRAME && viewH(it) < it.h - 0.5f }.associate { it.id to it.h - viewH(it) }
    if (tall.isEmpty() && (scrolls.isEmpty() || scrolls.values.all { it == Offset.Zero })) return nodes
    val plan = base.associateBy { it.id }
    val byId = if (base === nodes) plan else nodes.associateBy { it.id }
    val acc = HashMap<String, Offset>()
    var sticky = false
    fun shift(n: Node): Offset {
        acc[n.id]?.let { return it }
        val p = n.parentId?.let { plan[it] ?: byId[it] }
        val s = if (p == null) Offset.Zero else {
            val o = scrolls[p.id] ?: Offset.Zero
            val d = plan[n.id] ?: n
            shift(p) + when {
                n.scrollFixed -> {
                    val cut = tall[p.id] ?: 0f
                    // Designed at the bottom of a long screen: on the device it belongs at the bottom of what is seen
                    if (cut > 0f && d.y + d.h / 2f > p.y + p.h - cut && d.h < p.h - cut) Offset(0f, cut) else Offset.Zero
                }
                n.scrollSticky -> { sticky = true; Offset(if (o.x > 0f) min(o.x, max(0f, d.x - p.x)) else o.x, if (o.y > 0f) min(o.y, max(0f, d.y - p.y)) else o.y) }
                else -> o
            }
        }
        acc[n.id] = s
        return s
    }
    // Most layers of a page don't scroll: only what lies in a scrolled frame is looked at closer
    val out = ArrayList<Node>(nodes.size)
    for (n in nodes) {
        val o = if (n.parentId == null) Offset.Zero else shift(n) * sign
        out += if (o == Offset.Zero) n else n.copy(x = n.x - o.x, y = n.y - o.y).also {
            // Same text, same layout: only the place changed
            it.cachedLayout = n.cachedLayout
            it.cachedLayoutBy = n.cachedLayoutBy
            if (sign > 0f) it.home = n.home ?: n
        }
    }
    // What sticks lies over what passes under it
    return if (sticky && sign > 0f) out.filter { !it.scrollSticky } + out.filter { it.scrollSticky } else out
}

/** How far [frame]'s content can scroll (from 0): what sticks out past its right and bottom edges. */
fun scrollRange(nodes: List<Node>, frame: Node): Offset {
    if (frame.overflow == 0) return Offset.Zero
    val byParent = nodes.groupBy { it.parentId }
    var right = frame.x + frame.w
    var bottom = frame.y + frame.h
    fun visit(id: String) {
        for (c in byParent[id].orEmpty()) {
            if (!c.visible || c.scrollFixed) continue
            right = max(right, c.x + c.w)
            bottom = max(bottom, c.y + c.h)
            if (!(c.type == NodeType.FRAME && c.clip)) visit(c.id)
        }
    }
    visit(frame.id)
    val l = frame.layout
    if (right > frame.x + frame.w + 0.5f) right += l?.let { it.padX - it.paddingH } ?: 0f
    if (bottom > frame.y + frame.h + 0.5f) bottom += l?.let { it.padY - it.paddingV } ?: 0f
    return Offset(
        if (frame.overflow == 2 || frame.overflow == 3) (right - frame.x - frame.w).coerceAtLeast(0f) else 0f,
        if (frame.overflow == 1 || frame.overflow == 3) (bottom - frame.y - frame.h).coerceAtLeast(0f) else 0f,
    )
}
