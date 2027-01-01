// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import app.maket.model.toVideo
import app.maket.model.toMotion
import app.maket.model.Flow
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.ProtoAction
import app.maket.model.ProtoAnim
import app.maket.model.ProtoEasing
import app.maket.model.ProtoTrigger
import app.maket.model.Reaction
import app.maket.model.allInteractions
import app.maket.model.corners
import app.maket.model.hasInteractions
import app.maket.model.isEffectivelyVisible
import app.maket.model.newId
import app.maket.model.withInteractions
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.components.taken
import app.maket.ui.tr
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// Prototype mode in the editor (Figma's Prototype tab): interactions are edited in the panel and drawn
// on the canvas as connections ("noodles") from a layer to the frame it opens. Drag the ⊕ on a layer
// onto a frame to connect them, drag a connection's arrow to another frame to change where it goes
// (or off into empty canvas to remove it), tap a connection to edit it, tap a flow's badge to play it.

/** A connection being dragged: from layer [from] (its interaction [index], or -1 for a new one). */
data class ProtoDrag(val from: String, val index: Int, val at: Offset, val target: String?, val moved: Boolean = false)

// ------------------------------------------------------------------ editing

/** The top-level frame that holds [id] (the layer itself when it is one). */
fun EditorState.topFrameOf(id: String): Node? {
    val map = nodeMap
    var n = map[id] ?: return null
    while (n.parentId != null) n = map[n.parentId] ?: break
    return n
}

fun EditorState.interactionsOf(id: String): List<Reaction> = nodeMap[id]?.allInteractions.orEmpty()

fun EditorState.setInteractions(id: String, list: List<Reaction>, key: String? = null) {
    if (nodeMap[id] == null) return
    updateNode(id, key) { it.withInteractions(list) }
}

/** Actions that lead to a frame (a connection drawn to it). */
val ProtoAction.toFrame: Boolean
    get() = this == ProtoAction.NAVIGATE || this == ProtoAction.OPEN_OVERLAY || this == ProtoAction.SWAP_OVERLAY

/** Actions that point at a layer on the same screen. */
val ProtoAction.toLayer: Boolean
    get() = this == ProtoAction.SCROLL_TO || this == ProtoAction.TOGGLE_LAYER || toVideo

/** What a fresh interaction looks like when nothing was set up yet: tap → navigate, Smart animate. */
private val FirstReaction = Reaction(
    trigger = ProtoTrigger.TAP, action = ProtoAction.NAVIGATE, anim = ProtoAnim.SMART,
    easing = ProtoEasing.EASE_OUT, duration = 300,
)

/**
 * Adds an interaction to [id] — a copy of the last one set up (Figma does the same), pointed at
 * [target] — and opens it for editing. A trigger the layer already uses is swapped for a free one.
 */
fun EditorState.addInteraction(id: String, target: String? = null, forceAction: ProtoAction? = null): Int {
    val n = nodeMap[id] ?: return -1
    val base = protoTemplate ?: FirstReaction
    val action = when {
        forceAction != null -> forceAction
        target == null -> if (base.action.toFrame || base.action == ProtoAction.BACK) base.action else ProtoAction.NAVIGATE
        base.action.toFrame -> base.action
        else -> ProtoAction.NAVIGATE
    }
    val used = n.allInteractions.map { it.trigger }.toSet()
    val topLevel = n.parentId == null
    val order = listOf(base.trigger.takeIf { (it != ProtoTrigger.VIDEO_END || n.video != null) && it != ProtoTrigger.MOTION_END } ?: ProtoTrigger.TAP, ProtoTrigger.TAP, ProtoTrigger.DRAG, ProtoTrigger.PRESS, ProtoTrigger.HOVER, ProtoTrigger.LONG_PRESS, ProtoTrigger.TOUCH_DOWN, ProtoTrigger.TOUCH_UP)
    val trigger = order.firstOrNull { it !in used && (it != ProtoTrigger.AFTER_DELAY || topLevel) && it != ProtoTrigger.KEY } ?: ProtoTrigger.TAP
    val r = (if (base.anim == ProtoAnim.INSTANT && protoTemplate == null) FirstReaction else base).copy(
        trigger = trigger, action = action, target = target, url = "", key = "",
    )
    val list = n.allInteractions + r
    setInteractions(id, list)
    protoTemplate = r
    protoOpen = id to list.lastIndex
    return list.lastIndex
}

fun EditorState.updateInteraction(id: String, index: Int, key: String? = null, f: (Reaction) -> Reaction) {
    val list = interactionsOf(id).toMutableList()
    if (index !in list.indices) return
    val r = f(list[index])
    if (r == list[index]) return
    list[index] = r
    protoTemplate = r
    setInteractions(id, list, key)
}

fun EditorState.removeInteraction(id: String, index: Int) {
    val list = interactionsOf(id).toMutableList()
    if (index !in list.indices) return
    list.removeAt(index)
    setInteractions(id, list)
    val open = protoOpen
    if (open != null && open.first == id) protoOpen = when {
        open.second == index -> null
        open.second > index -> id to open.second - 1
        else -> open
    }
}

/** Updates a frame's prototype settings (overlay, scrolling). */
fun EditorState.updateProto(id: String, key: String? = null, f: (Node) -> Node) {
    if (nodeMap[id] == null) return
    updateNode(id, key, f)
}

// ------------------------------------------------------------------ flows

/** Flows whose starting frame is still on the page. */
fun EditorState.liveFlows(): List<Flow> {
    val map = nodeMap
    return page.flows.filter { f -> map[f.frameId]?.let { it.parentId == null && it.type == NodeType.FRAME } == true }
}

fun EditorState.flowOf(frameId: String): Flow? = liveFlows().firstOrNull { it.frameId == frameId }

fun EditorState.addFlow(frameId: String): Flow {
    flowOf(frameId)?.let { return it }
    val names = page.flows.map { it.name }.toSet()
    var i = page.flows.size + 1
    while (tr("Flow $i", "Поток $i") in names) i++
    val f = Flow(newId(), tr("Flow $i", "Поток $i"), frameId)
    updatePage("flows-add-${f.id}") { p -> p.copy(flows = p.flows.filter { it.frameId != frameId } + f) }
    Haptics.play(Haptic.CONFIRM)
    return f
}

fun EditorState.updateFlow(id: String, key: String, f: (Flow) -> Flow) =
    updatePage("flow-$key-$id") { p -> p.copy(flows = p.flows.map { if (it.id == id) f(it) else it }) }

fun EditorState.removeFlow(id: String) =
    updatePage("flows-remove-$id") { p -> p.copy(flows = p.flows.filter { it.id != id }) }

/** Starts Play mode from a flow's first frame. */
fun EditorState.playFlow(flow: Flow) {
    finishTextEditing()
    playStart = flow.frameId
    presenting = true
}

/** Starts Play mode (from the selected frame, else the first flow, else the first frame). */
fun EditorState.play() {
    finishTextEditing()
    if (selection.isEmpty()) playStart = liveFlows().firstOrNull()?.frameId
    presenting = true
}

// ------------------------------------------------------------------ connections on the canvas

/** One connection as drawn: from a layer's edge to a frame (or a short stub with a label). */
class Noodle(
    val from: String,
    val index: Int,
    val r: Reaction,
    val start: Offset,
    val end: Offset,
    val c1: Offset,
    val c2: Offset,
    val target: String?,
    /** Label at the end of a stub (Back, Close, a link…), when it leads to no layer. */
    val label: String?,
    val emphasized: Boolean,
)

private fun EditorState.screenRect(n: Node): Rect {
    val pts = n.corners().map { toScreen(it) }
    return Rect(pts.minOf { it.x }, pts.minOf { it.y }, pts.maxOf { it.x }, pts.maxOf { it.y })
}

fun bezierPoint(a: Offset, c1: Offset, c2: Offset, b: Offset, t: Float): Offset {
    val u = 1f - t
    return a * (u * u * u) + c1 * (3f * u * u * t) + c2 * (3f * u * t * t) + b * (t * t * t)
}

/** A connection's curve between two screen rectangles, Figma style: out of the side facing the target. */
private fun curve(s: Rect, t: Rect, d: Float, startAt: Offset? = null): Array<Offset> {
    val gap = 8f * d
    fun clampY(y: Float) = y.coerceIn(t.top + min(28f * d, t.height / 2f), t.bottom - min(28f * d, t.height / 2f))
    fun clampX(x: Float) = x.coerceIn(t.left + min(28f * d, t.width / 2f), t.right - min(28f * d, t.width / 2f))
    val a: Offset
    val b: Offset
    val ka: Offset
    when {
        t.left >= s.right + gap -> {
            a = startAt ?: Offset(s.right, s.center.y); b = Offset(t.left, clampY(a.y)); ka = Offset(1f, 0f)
        }
        t.right <= s.left - gap -> {
            a = startAt ?: Offset(s.left, s.center.y); b = Offset(t.right, clampY(a.y)); ka = Offset(-1f, 0f)
        }
        t.top >= s.bottom + gap -> {
            a = startAt ?: Offset(s.center.x, s.bottom); b = Offset(clampX(a.x), t.top); ka = Offset(0f, 1f)
        }
        t.bottom <= s.top - gap -> {
            a = startAt ?: Offset(s.center.x, s.top); b = Offset(clampX(a.x), t.bottom); ka = Offset(0f, -1f)
        }
        else -> {
            // Overlapping (a layer on the same screen): loop out to the right and come back in
            a = startAt ?: Offset(s.right, s.center.y)
            b = Offset(t.right, clampY(t.top + 24f * d))
            val k = 56f * d
            return arrayOf(a, a + Offset(k, 0f), b + Offset(k, 0f), b)
        }
    }
    val dist = (b - a).getDistance()
    val k = max(40f * d, dist * 0.45f)
    return arrayOf(a, a + ka * k, b - ka * k, b)
}

fun ProtoAction.stubLabel(): String = when (this) {
    ProtoAction.BACK -> tr("Back", "Назад")
    ProtoAction.CLOSE_OVERLAY -> tr("Close", "Закрыть")
    ProtoAction.OPEN_URL -> tr("Link", "Ссылка")
    else -> tr("None", "Нет")
}

/**
 * The connections to draw. With nothing selected — every one on the page; otherwise the selected
 * layers' own (and those inside a selected frame), plus the ones that lead to a selected frame.
 */
fun EditorState.noodles(): List<Noodle> {
    val map = nodeMap
    val d = density
    val sel = selection
    val open = protoOpen
    val out = ArrayList<Noodle>()
    for (n in page.nodes) {
        if (!n.hasInteractions || !map.isEffectivelyVisible(n)) continue
        val mine = sel.isEmpty() || n.id in sel || run {
            var p = n.parentId
            var hit = false
            while (p != null) { if (p in sel) { hit = true; break }; p = map[p]?.parentId }
            hit
        }
        val s = screenRect(n)
        n.allInteractions.forEachIndexed { i, r ->
            val dragging = protoDrag?.let { it.from == n.id && it.index == i } == true
            if (dragging) return@forEachIndexed
            val t = r.target?.let { map[it] }?.takeIf { (r.action.toFrame && it.parentId == null) || (r.action.toLayer && it.id != n.id) || (r.action == ProtoAction.CHANGE_TO && it.isComponent) }
            val incoming = t != null && t.id in sel
            if (!mine && !incoming) return@forEachIndexed
            val hov = protoHover
            val picked = protoNoodle
            val emph = (sel.isNotEmpty() && (n.id in sel || incoming)) || (open?.first == n.id && open.second == i) || (hov?.first == n.id && hov.second == i) ||
                (picked?.first == n.id && picked.second == i)
            if (t != null) {
                val c = curve(s, screenRect(t), d)
                out += Noodle(n.id, i, r, c[0], c[3], c[1], c[2], t.id, null, emph)
            } else {
                // Back, Close, a link, or a frame not picked yet: a short stub out of the layer
                val a = Offset(s.right, s.center.y)
                val b = a + Offset(44f * d, 0f)
                val label = when {
                    r.action.toVideo && r.target != null || r.action.toMotion -> r.action.title()
                    r.action.toFrame -> tr("Pick a frame", "Выберите фрейм")
                    r.action.toLayer -> tr("Pick a layer", "Выберите слой")
                    r.action == ProtoAction.CHANGE_TO -> tr("Pick a variant", "Выберите вариант")
                    else -> r.action.stubLabel()
                }
                out += Noodle(n.id, i, r, a, b, a + Offset(16f * d, 0f), b - Offset(16f * d, 0f), null, label, emph)
            }
        }
    }
    return out
}

/** Layers that show the ⊕ to drag a new connection out: the selected one, and (mouse) the one under the pointer. */
fun EditorState.protoHandleNodes(): List<Node> {
    if (!prototypeMode || editingTextId != null || editingPathId != null) return emptyList()
    val map = nodeMap
    val out = ArrayList<Node>(2)
    selectedNodes.singleOrNull()?.let { out += it }
    hoverId?.let { map[it] }?.takeIf { h -> out.none { it.id == h.id } && !h.locked }?.let { out += it }
    return out
}

fun EditorState.protoHandlePos(n: Node): Offset {
    val s = screenRect(n)
    return Offset(s.right, s.center.y)
}

/** What's under a pointer in prototype mode. */
sealed interface ProtoHit {
    data class Handle(val id: String) : ProtoHit
    data class End(val noodle: Noodle) : ProtoHit
    data class Body(val noodle: Noodle) : ProtoHit
    data class Badge(val flowId: String) : ProtoHit
}

fun EditorState.protoHitAt(p: Offset, touch: Boolean): ProtoHit? {
    if (!prototypeMode) return null
    val d = density
    protoBadges.lastOrNull { it.first.inflate(if (touch) 6f * d else 2f * d).contains(p) }?.let { return ProtoHit.Badge(it.second) }
    val handleR = (if (touch) 24f else 14f) * d
    protoHandleNodes().forEach { n -> if ((protoHandlePos(n) - p).getDistance() <= handleR) return ProtoHit.Handle(n.id) }
    val list = noodles()
    val endR = (if (touch) 22f else 12f) * d
    list.filter { it.target != null }.minByOrNull { (it.end - p).getDistance() }?.takeIf { (it.end - p).getDistance() <= endR }?.let { return ProtoHit.End(it) }
    list.filter { it.target == null }.firstOrNull { (it.end - p).getDistance() <= endR + 20f * d && p.x >= it.start.x }?.let { return ProtoHit.End(it) }
    val bodyR = (if (touch) 14f else 6f) * d
    var best: Noodle? = null
    var bestD = bodyR
    for (nd in list) {
        for (k in 1..31) {
            val q = bezierPoint(nd.start, nd.c1, nd.c2, nd.end, k / 32f)
            val dd = (q - p).getDistance()
            if (dd < bestD) { bestD = dd; best = nd }
        }
    }
    return best?.let { ProtoHit.Body(it) }
}

/** The frame a connection dragged from [from] would lead to at [world] (not the layer's own screen). */
fun EditorState.protoDropTarget(world: Offset, from: String, layer: Boolean): String? {
    // Inside a variant: another variant of the same set (Figma's interactive components)
    variantAround(from)?.let { v ->
        val other = nodes.variantsOf(v.parentId ?: "").lastOrNull { o -> o.id != v.id && o.visible && Rect(o.x, o.y, o.x + o.w, o.y + o.h).contains(world) }
        if (other != null) return other.id
    }
    val own = topFrameOf(from)?.id
    if (layer) {
        val h = hitTest(world, false) ?: return null
        return h.id.takeIf { it != from && topFrameOf(it)?.id == own }
    }
    return topFrames().lastOrNull { f -> f.id != own && f.rotation == 0f && Rect(f.x, f.y, f.x + f.w, f.y + f.h).contains(world) }?.id
}

/** Selects the layer of a connection and opens the connection in the panel. */
fun EditorState.openNoodle(nd: Noodle) {
    if (nd.from !in selection) selection = setOf(nd.from)
    protoOpen = nd.from to nd.index
    protoNoodle = nd.from to nd.index
    if (!dockOpen) dockOpen = true
    Haptics.play(Haptic.TICK)
}

/** Dragging the ⊕ handle or a connection's end; tapping a connection or a flow badge. */
internal suspend fun AwaitPointerEventScope.protoGesture(state: EditorState, down: PointerInputChange, hit: ProtoHit, touch: Boolean) {
    val slop = if (touch) viewConfiguration.touchSlop else 3f
    var moved = false
    var last = down.position
    down.consume()
    when (hit) {
        is ProtoHit.Badge, is ProtoHit.Body -> {
            val longAt = down.uptimeMillis + viewConfiguration.longPressTimeoutMillis
            var lastTime = down.uptimeMillis
            while (true) {
                // Held still on a connection: its menu (Edit / Delete)
                val ev = if (hit is ProtoHit.Body && !moved) withTimeoutOrNull((longAt - lastTime).coerceAtLeast(1L)) { awaitPointerEvent() } else awaitPointerEvent()
                if (ev == null) {
                    val nd = (hit as ProtoHit.Body).noodle
                    Haptics.play(Haptic.LONG_PRESS)
                    state.protoNoodle = nd.from to nd.index
                    state.protoMenu = (nd.from to nd.index) to down.position
                    while (true) { val e2 = awaitPointerEvent(); e2.changes.forEach { it.consume() }; if (e2.changes.none { it.pressed }) break }
                    return
                }
                ev.changes.firstOrNull { it.id == down.id }?.let { lastTime = it.uptimeMillis }
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if ((ch.position - down.position).getDistance() > slop) moved = true
                if (moved && hit is ProtoHit.Body) state.panBy(ch.position - last)
                last = ch.position
                if (ch.taken) return
                ch.consume()
                if (!ch.pressed) break
            }
            if (moved) return
            when (hit) {
                is ProtoHit.Badge -> state.page.flows.firstOrNull { it.id == hit.flowId }?.let { Haptics.play(Haptic.CLICK); state.playFlow(it) }
                is ProtoHit.Body -> state.openNoodle(hit.noodle)
                else -> {}
            }
        }
        is ProtoHit.Handle, is ProtoHit.End -> {
            val from = if (hit is ProtoHit.Handle) hit.id else (hit as ProtoHit.End).noodle.from
            val index = if (hit is ProtoHit.End) hit.noodle.index else -1
            val r = if (index >= 0) state.interactionsOf(from).getOrNull(index) else null
            val layer = r?.action?.toLayer == true
            state.protoDrag = ProtoDrag(from, index, down.position, r?.target)
            state.interacting = true
            try {
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (ch.taken) { state.protoDrag = null; return }
                    if ((ch.position - down.position).getDistance() > slop) moved = true
                    // Near the edge of the view the canvas follows, so far frames can be reached
                    val edge = 36f * state.density
                    val cs = state.canvasSize
                    val p = ch.position
                    val pan = Offset(
                        if (p.x < edge) edge - p.x else if (p.x > cs.width - edge) (cs.width - edge) - p.x else 0f,
                        if (p.y < edge) edge - p.y else if (p.y > cs.height - edge) (cs.height - edge) - p.y else 0f,
                    ) * 0.25f
                    if (moved && pan != Offset.Zero) state.panBy(pan)
                    val target = if (moved) state.protoDropTarget(state.toWorld(p), from, layer) else r?.target
                    val was = state.protoDrag
                    if (was != null && target != was.target && target != null) Haptics.play(Haptic.TICK)
                    state.protoDrag = ProtoDrag(from, index, p, target, moved)
                    ch.consume()
                    if (!ch.pressed) break
                }
            } finally {
                state.interacting = false
            }
            val drop = state.protoDrag
            state.protoDrag = null
            if (hit is ProtoHit.Handle) {
                if (!moved) {
                    // A tap on ⊕: pick the frame to go to from a strip of them (no dragging across the canvas)
                    if (from !in state.selection) state.selection = setOf(from)
                    state.dockOpen = false
                    state.protoPick = from
                    Haptics.play(Haptic.CLICK)
                } else if (drop?.target != null) {
                    if (from !in state.selection) state.selection = setOf(from)
                    if (state.isVariant(drop.target)) {
                        val i = state.addInteraction(from, drop.target, ProtoAction.CHANGE_TO)
                        state.updateInteraction(from, i) { it.copy(anim = ProtoAnim.SMART, easing = ProtoEasing.EASE_OUT, duration = 300) }
                    } else state.addInteraction(from, drop.target)
                    Haptics.play(Haptic.CONFIRM)
                    state.nodeMap[drop.target]?.let { t -> state.toast(tr("Connected to “${t.name}”", "Связано с «${t.name}»")) }
                }
            } else {
                val nd = (hit as ProtoHit.End).noodle
                when {
                    !moved -> state.openNoodle(nd)
                    drop?.target != null -> {
                        // A stub (Back, a link…) dragged onto a frame becomes "Navigate to" it
                        state.updateInteraction(from, index) {
                            if (state.isVariant(drop.target)) it.copy(action = ProtoAction.CHANGE_TO, target = drop.target, anim = if (it.anim == ProtoAnim.INSTANT) it.anim else ProtoAnim.SMART)
                            else if (it.action.toFrame || it.action.toLayer) it.copy(target = drop.target)
                            else it.copy(action = ProtoAction.NAVIGATE, target = drop.target, url = "")
                        }
                        state.protoOpen = from to index
                        Haptics.play(Haptic.CONFIRM)
                    }
                    else -> {
                        // Dropped on empty canvas: the connection goes away (Figma)
                        state.removeInteraction(from, index)
                        state.toast(tr("Interaction removed", "Взаимодействие удалено"))
                        Haptics.play(Haptic.CLICK)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ drawing

private fun DrawScope.arrowHead(tip: Offset, from: Offset, color: Color, size: Float) {
    val ang = atan2(tip.y - from.y, tip.x - from.x)
    val spread = 0.5f
    val p = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(tip.x - size * cos(ang - spread), tip.y - size * sin(ang - spread))
        lineTo(tip.x - size * 0.62f * cos(ang), tip.y - size * 0.62f * sin(ang))
        lineTo(tip.x - size * cos(ang + spread), tip.y - size * sin(ang + spread))
        close()
    }
    drawPath(p, color)
}

private fun DrawScope.noodlePath(a: Offset, c1: Offset, c2: Offset, b: Offset, color: Color, width: Float, halo: Color, dashed: Boolean = false) {
    val p = Path().apply { moveTo(a.x, a.y); cubicTo(c1.x, c1.y, c2.x, c2.y, b.x, b.y) }
    drawPath(p, halo, style = Stroke(width + 3f * density, cap = StrokeCap.Round))
    drawPath(
        p, color,
        style = Stroke(
            width, cap = StrokeCap.Round, join = StrokeJoin.Round,
            pathEffect = if (dashed) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f * density, 5f * density)) else null,
        ),
    )
}

/** A rounded label on the canvas (a stub's action, a flow's name). */
private fun DrawScope.pill(measurer: TextMeasurer, text: String, style: TextStyle, at: Offset, bg: Color, fg: Color, d: Float, icon: (DrawScope.(Offset, Float) -> Unit)? = null, maxW: Float = 180f): Rect {
    val l = measurer.measure(text, style.copy(color = fg), overflow = TextOverflow.Ellipsis, maxLines = 1, constraints = Constraints(maxWidth = (maxW * d).roundToInt()))
    val h = l.size.height + 8f * d
    val iconW = if (icon != null) h - 6f * d else 0f
    val w = l.size.width + 16f * d + iconW
    val r = Rect(at, Size(w, h))
    drawRoundRect(bg, r.topLeft, r.size, CornerRadius(h / 2f))
    icon?.invoke(this, Offset(r.left + 6f * d + iconW / 2f, r.center.y), iconW * 0.5f)
    drawText(l, topLeft = Offset(r.left + 8f * d + iconW, r.top + 4f * d))
    return r
}

private fun DrawScope.playGlyph(c: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x - r * 0.45f, c.y - r * 0.6f)
        lineTo(c.x + r * 0.6f, c.y)
        lineTo(c.x - r * 0.45f, c.y + r * 0.6f)
        close()
    }
    drawPath(p, color)
}

/**
 * Prototype mode on the canvas: connections, the ⊕ handle, the frame a connection is being dragged
 * to, and flow badges over their frames.
 */
internal fun DrawScope.drawPrototype(state: EditorState, measurer: TextMeasurer, primary: Color, onPrimary: Color, surface: Color, labelStyle: TextStyle) {
    if (!state.prototypeMode) { state.protoBadges = emptyList(); return }
    val d = state.density
    val map = state.nodeMap
    val halo = surface.copy(alpha = 0.85f)

    // Flow badges over their frames (tap to play from there)
    val badges = ArrayList<Pair<Rect, String>>()
    state.liveFlows().forEach { f ->
        val fr = map[f.frameId] ?: return@forEach
        if (!fr.visible) return@forEach
        val p = state.toScreen(Offset(fr.x, fr.y))
        val nameH = if (state.settings.showFrameNames) 20f * d else 0f
        val probe = measurer.measure(f.name, labelStyle)
        val h = probe.size.height + 8f * d
        val at = Offset(p.x, p.y - nameH - h - 6f * d)
        val r = pill(measurer, f.name, labelStyle, at, primary, onPrimary, d, icon = { c, rr -> playGlyph(c, rr, onPrimary) })
        badges += r to f.id
    }
    state.protoBadges = badges

    // The frame a connection is being dragged onto
    val drag = state.protoDrag
    drag?.target?.let { map[it] }?.let { t ->
        val a = state.toScreen(Offset(t.x, t.y))
        val b = state.toScreen(Offset(t.x + t.w, t.y + t.h))
        drawRect(primary.copy(alpha = 0.08f), a, Size(b.x - a.x, b.y - a.y))
        drawRect(primary, a, Size(b.x - a.x, b.y - a.y), style = Stroke(2.5f * d))
    }

    // The frame the connection under the mouse leads to
    val hov = state.protoHover
    if (drag == null && hov != null) {
        state.interactionsOf(hov.first).getOrNull(hov.second)?.target?.let { map[it] }?.let { t ->
            val a = state.toScreen(Offset(t.x, t.y))
            val b = state.toScreen(Offset(t.x + t.w, t.y + t.h))
            drawRect(primary.copy(alpha = 0.06f), a, Size(b.x - a.x, b.y - a.y))
            drawRect(primary, a, Size(b.x - a.x, b.y - a.y), style = Stroke(1.5f * d))
        }
    }

    // Connections
    val list = state.noodles()
    val anyEmph = list.any { it.emphasized }
    list.sortedBy { it.emphasized }.forEach { nd ->
        val faint = anyEmph && !nd.emphasized
        val col = if (faint) primary.copy(alpha = 0.45f) else primary
        val w = (if (nd.emphasized) 2.5f else 2f) * d
        val dashed = nd.r.action == ProtoAction.OPEN_OVERLAY || nd.r.action == ProtoAction.SWAP_OVERLAY
        noodlePath(nd.start, nd.c1, nd.c2, nd.end, col, w, halo, dashed)
        drawCircle(halo, 6.5f * d, nd.start)
        drawCircle(col, 4.5f * d, nd.start)
        if (nd.label != null) {
            val l = measurer.measure(nd.label, labelStyle)
            val h = l.size.height + 8f * d
            pill(measurer, nd.label, labelStyle, Offset(nd.end.x, nd.end.y - h / 2f), col, onPrimary, d)
        } else {
            arrowHead(nd.end, bezierPoint(nd.start, nd.c1, nd.c2, nd.end, 0.9f), col, 11f * d)
        }
    }

    // The connection being dragged out
    if (drag != null) {
        val src = map[drag.from]
        if (src != null) {
            val a = state.protoHandlePos(src)
            val tgt = drag.target?.let { map[it] }
            val c = if (tgt != null && drag.moved) {
                val t0 = state.toScreen(Offset(tgt.x, tgt.y))
                val t1 = state.toScreen(Offset(tgt.x + tgt.w, tgt.y + tgt.h))
                curve(Rect(a, Size(0.1f, 0.1f)), Rect(t0, t1), d, startAt = a)
            } else {
                val b = drag.at
                val k = max(40f * d, abs(b.x - a.x) * 0.45f)
                val dir = if (b.x >= a.x) 1f else -1f
                arrayOf(a, a + Offset(k * dir, 0f), b - Offset(k * dir, 0f), b)
            }
            noodlePath(c[0], c[1], c[2], c[3], primary, 2.5f * d, halo)
            drawCircle(halo, 7f * d, c[0])
            drawCircle(primary, 5f * d, c[0])
            arrowHead(c[3], bezierPoint(c[0], c[1], c[2], c[3], 0.9f), primary, 12f * d)
            if (tgt == null && drag.moved) {
                drawCircle(primary.copy(alpha = 0.16f), 18f * d, drag.at)
            }
        }
    }

    // ⊕ handles
    if (drag == null) {
        state.protoHandleNodes().forEach { n ->
            val p = state.protoHandlePos(n)
            val r = 10f * d
            drawCircle(halo, r + 2.5f * d, p)
            drawCircle(primary, r, p)
            val k = r * 0.5f
            drawLine(onPrimary, Offset(p.x - k, p.y), Offset(p.x + k, p.y), 2f * d, cap = StrokeCap.Round)
            drawLine(onPrimary, Offset(p.x, p.y - k), Offset(p.x, p.y + k), 2f * d, cap = StrokeCap.Round)
        }
    }
}
