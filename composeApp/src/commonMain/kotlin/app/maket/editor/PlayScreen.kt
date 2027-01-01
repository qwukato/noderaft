// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.AnimatedVisibility
import app.maket.ui.components.backPage
import app.maket.ui.pressScale
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import app.maket.ui.components.DropdownMenuItem
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.maket.model.Fill
import app.maket.model.FillType
import app.maket.model.Node
import app.maket.model.matrix3dValues
import app.maket.model.has3d
import app.maket.model.NodeType
import app.maket.model.ProtoAction
import app.maket.model.ProtoAnim
import app.maket.model.ProtoTrigger
import app.maket.model.Reaction
import app.maket.model.center
import app.maket.model.descendantIds
import app.maket.model.hitSelf
import app.maket.model.normalized
import app.maket.model.resizeComponent
import app.maket.model.rotateSubtree
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.material.icons.outlined.PlayArrow
import app.maket.model.OverlayPos
import app.maket.model.OverlaySettings
import app.maket.model.ProtoDir
import app.maket.model.ProtoEasing
import app.maket.model.allInteractions
import app.maket.model.canonical
import app.maket.model.hasInteractions
import kotlinx.coroutines.Job
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Videocam
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import app.maket.platform.PlatformBackHandler
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.components.DropdownMenu
import app.maket.ui.components.Tip
import app.maket.ui.components.taken
import app.maket.ui.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

// ------------------------------------------------------------------------------------------------
// Play mode: the page's frames run as an app. Reactions open frames with transitions (including a
// Smart animate that morphs layers of the same name), every Material 3 component from the library
// works, presses ripple, hovers glow — and nothing in the document changes.

/** M3 emphasized easing: what Material uses for screen transitions. */
private const val PLAY_CANVAS = "__play_canvas"

private val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** Whether [n] reacts in Play mode: its own interaction, or any component from the library. */
private fun Node.isHotspot() = hasInteractions || libKey != null || parentId != null && timeline?.start == app.maket.model.MotionStart.TAP

// ------------------------------------------------------------------ smart animate

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

private fun lerpColor(a: Long, b: Long, t: Float): Long {
    fun ch(c: Long, s: Int) = ((c shr s) and 0xFF).toFloat()
    fun mix(s: Int) = lerp(ch(a, s), ch(b, s), t).toLong().coerceIn(0, 255) shl s
    return mix(24) or mix(16) or mix(8) or mix(0)
}

private fun withAlphaK(c: Long, k: Float): Long = ((((c ushr 24) and 0xFF) * k).toLong().coerceIn(0, 255) shl 24) or (c and 0xFFFFFF)

private fun lerpFills(a: List<Fill>, b: List<Fill>, t: Float): List<Fill> =
    // A fill that appears (a selected item's container) fades in, one that goes fades out
    if (a.isEmpty() && b.isNotEmpty() && b.all { it.type == FillType.SOLID }) b.map { it.copy(color = withAlphaK(it.color, t)) }
    else if (b.isEmpty() && a.isNotEmpty() && a.all { it.type == FillType.SOLID }) (if (t >= 1f) b else a.map { it.copy(color = withAlphaK(it.color, 1f - t)) })
    else if (a.size != b.size) b else b.mapIndexed { i, f ->
        val o = a[i]
        if (o.type == FillType.SOLID && f.type == FillType.SOLID) f.copy(color = lerpColor(o.color, f.color, t)) else f
    }

/**
 * Keys that survive a rebuild: layers are matched by their place in the tree and their name
 * (the n-th "Handle" inside the same parent), the way Figma's Smart animate matches layers.
 * [anchor] gives fixed keys to some layers (a component's root, the frame itself).
 */
private fun keysOf(list: List<Node>, anchor: (Node) -> String?): Map<String, String> {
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

/** A vector figure between two states: the same figure bends point by point, another one is only stretched to the size on the way. */
private fun blendSegs(o: Node, n: Node, t: Float): List<app.maket.model.Seg> {
    if (n.segs.isEmpty() || o.w == n.w && o.h == n.h && o.segs == n.segs) return n.segs
    if (o.segs.size == n.segs.size && o.segs.indices.all { o.segs[it].k == n.segs[it].k && o.segs[it].p.size == n.segs[it].p.size })
        return n.segs.mapIndexed { i, s -> s.copy(p = s.p.mapIndexed { j, v -> lerp(o.segs[i].p[j], v, t) }) }
    if (n.w <= 0f || n.h <= 0f) return n.segs
    val sx = lerp(o.w, n.w, t).coerceAtLeast(0f) / n.w; val sy = lerp(o.h, n.h, t).coerceAtLeast(0f) / n.h
    return n.segs.map { s -> s.copy(p = s.p.mapIndexed { j, v -> v * if (j % 2 == 0) sx else sy }) }
}

/**
 * The list [to] on its way from [from] (0 → 1): matched layers glide and change colour, new ones fade
 * in, gone ones fade out. [shift] moves [from]'s layers into [to]'s space (frame-to-frame Smart animate).
 */
internal fun blend(
    from: List<Node>, to: List<Node>, t: Float,
    fromKeys: Map<String, String>, toKeys: Map<String, String>,
    shift: Offset = Offset.Zero,
    focus: Offset? = null,
    scalesOut: MutableMap<String, Float>? = null,
    /** Progress of colour and opacity (M3's effects spring, no overshoot); by default the space progress, clamped. */
    effects: Float = t,
): List<Node> {
    val fromByKey = HashMap<String, Node>()
    from.forEach { n -> fromByKey[fromKeys[n.id] ?: n.id] = n }
    // Space may overshoot (an M3 Expressive spring); colours and fades never do
    val te = effects.coerceIn(0f, 1f)
    // Layers that appear or go away one after another (a FAB menu's items): the nearest to where you
    // tapped first when they appear, the farthest first when they go — each fading and growing in
    val toggled = to.filter { n -> fromByKey[toKeys[n.id] ?: n.id]?.let { o -> o.visible != n.visible } == true }
    val delayOf = HashMap<String, Float>()
    if (toggled.size >= 2) {
        val c = focus ?: toggled.first().center()
        for (appearing in listOf(true, false)) {
            val group = toggled.filter { it.visible == appearing }
                .sortedBy { (it.center() - c).getDistance().let { d -> if (appearing) d else -d } }
            group.forEachIndexed { i, n -> delayOf[n.id] = min(i * 0.09f, 0.45f) }
        }
    }
    val toKeySet = HashSet<String>()
    val toIdByKey = HashMap<String, String>()
    val out = ArrayList<Node>(to.size + 8)
    for (n in to) {
        val k = toKeys[n.id] ?: n.id
        toKeySet += k
        toIdByKey[k] = n.id
        val o = fromByKey[k]
        // Shown / hidden layers (a dismissed dialog, a FAB menu's items) fade and scale instead of blinking
        val op0 = if (o != null && !o.visible) 0f else o?.opacity ?: 0f
        val op1 = if (!n.visible) 0f else n.opacity
        val flip = o != null && o.visible != n.visible
        val pf = if (flip) { val d = delayOf[n.id] ?: 0f; ((te - d) / (1f - d)).coerceIn(0f, 1f) } else te
        if (flip && scalesOut != null) {
            val hidden = if (max(n.w, n.h) > 240f) 0.94f else 0.8f
            val e = pf * pf * (3f - 2f * pf)
            val k = lerp(if (o!!.visible) 1f else hidden, if (n.visible) 1f else hidden, e)
            if (k != 1f) scalesOut[n.id] = k
        }
        // A small part that's new (a checkbox's check, a radio's dot) grows in as it fades in
        if (o == null && scalesOut != null && max(n.w, n.h) <= 48f && te < 1f) scalesOut[n.id] = lerp(0.4f, 1f, te * te * (3f - 2f * te))
        // An active indicator that lights up (a navigation bar's or rail's pill, a tab's line) grows out from its
        // centre as it fills in — the M3 navigation indicator motion; the one that goes dark only fades
        val grows = o != null && o.fills.none { it.visible && (it.color ushr 24) > 8L } && n.fills.any { it.visible && (it.color ushr 24) > 8L } &&
            n.type != NodeType.TEXT && n.type != NodeType.PATH && n.h > 4f && n.w <= 96f && n.name.contains("indicator", true)
        // Never narrower than it is tall, so a pill stays a pill (its corners never look lost) while it grows
        val gx = if (grows) lerp(n.h / n.w.coerceAtLeast(1f), 1f, t.coerceAtLeast(0f)).coerceAtMost(1.2f) else 1f
        out += if (o == null) n.copy(opacity = n.opacity * te) else n.copy(
            x = if (grows) n.x + n.w * (1f - gx) / 2f else lerp(o.x + shift.x, n.x, t), y = lerp(o.y + shift.y, n.y, t),
            w = if (grows) n.w * gx else lerp(o.w, n.w, t).coerceAtLeast(0f), h = lerp(o.h, n.h, t).coerceAtLeast(0f),
            rotation = lerp(o.rotation, n.rotation, t), opacity = lerp(op0, op1, pf),
            visible = n.visible || o.visible,
            cornerRadii = if (o.cornerRadii.size == 4 && n.cornerRadii.size == 4) n.cornerRadii.mapIndexed { i, r -> lerp(o.cornerRadii[i], r, t).coerceAtLeast(0f) } else n.cornerRadii,
            cornerRadius = lerp(o.cornerRadius, n.cornerRadius, t).coerceAtLeast(0f),
            cornerSmoothing = lerp(o.cornerSmoothing, n.cornerSmoothing, t).coerceIn(0f, 1f),
            pose = blendPose(o.pose, n.pose, t, te), trim = blendTrim(o.trim, n.trim, te),
            tiltX = lerp(o.tiltX, n.tiltX, t), tiltY = lerp(o.tiltY, n.tiltY, t), camera = if (o.camera > 0f && n.camera > 0f) lerp(o.camera, n.camera, te) else n.camera,
            depth = lerp(o.depth, n.depth, t).coerceAtLeast(0f), bevel = lerp(o.bevel, n.bevel, t).coerceAtLeast(0f), gloss = lerp(o.gloss, n.gloss, te), depthShade = lerp(o.depthShade, n.depthShade, te), lightDir = lerp(o.lightDir, n.lightDir, te),
            fills = lerpFills(o.fills, n.fills, te),
            strokes = if (o.strokes.size == n.strokes.size) n.strokes.mapIndexed { i, s ->
                s.copy(color = lerpColor(o.strokes[i].color, s.color, te), width = lerp(o.strokes[i].width, s.width, te))
            } else n.strokes,
            points = if (o.points.size == n.points.size && o.points.isNotEmpty()) n.points.mapIndexed { i, p ->
                val q = o.points[i]
                p.copy(x = lerp(q.x, p.x, t), y = lerp(q.y, p.y, t), ix = lerp(q.ix, p.ix, t), iy = lerp(q.iy, p.iy, t), ox = lerp(q.ox, p.ox, t), oy = lerp(q.oy, p.oy, t), r = if (q.r >= 0f && p.r >= 0f) lerp(q.r, p.r, t) else p.r)
            } else if (o.w == n.w && o.h == n.h || n.w <= 0f || n.h <= 0f) n.points else {
                val sx = lerp(o.w, n.w, t).coerceAtLeast(0f) / n.w; val sy = lerp(o.h, n.h, t).coerceAtLeast(0f) / n.h
                n.points.map { p -> p.copy(x = p.x * sx, y = p.y * sy, ix = p.ix * sx, iy = p.iy * sy, ox = p.ox * sx, oy = p.oy * sy) }
            },
            segs = blendSegs(o, n, t),
        )
    }
    // Layers that are going away fade out where they were (inside the parent that matches theirs)
    val leaving = HashSet<String>()
    // …and where they were among the others: under the next one that stays, not over everything
    val under = HashMap<String, ArrayList<Node>>()
    val siblings by lazy { from.groupBy { it.parentId } }
    for (o in from) {
        val k = fromKeys[o.id] ?: o.id
        if (k in toKeySet) continue
        val pid = o.parentId ?: continue
        // Inside a layer that goes too: it fades with that one
        val inside = pid in leaving
        val parent = if (inside) "$pid~out" else toIdByKey[fromKeys[pid] ?: pid] ?: continue
        leaving += o.id
        val gone = o.copy(id = o.id + "~out", parentId = parent, x = o.x + shift.x, y = o.y + shift.y, opacity = if (inside) o.opacity else o.opacity * (1f - te))
        val next = if (inside) null else siblings[pid].orEmpty().let { l -> l.subList(l.indexOf(o) + 1, l.size).firstNotNullOfOrNull { s -> toIdByKey[fromKeys[s.id] ?: s.id] } }
        if (next == null) out += gone else under.getOrPut(next) { ArrayList() } += gone
        if (scalesOut != null && max(o.w, o.h) <= 48f) scalesOut[o.id + "~out"] = lerp(1f, 0.4f, te)
    }
    return if (under.isEmpty()) out else out.flatMap { n -> under[n.id]?.let { it + n } ?: listOf(n) }
}

// ------------------------------------------------------------------ overlay

/** Play mode as a layer over the editor that grows in and fades out (instead of an abrupt cut). */
@Composable
fun PlayOverlay(state: EditorState) {
    val ts = remember { MutableTransitionState(false) }
    ts.targetState = state.presenting
    if (!state.presenting && !ts.currentState && ts.isIdle) return
    val host = app.maket.ui.components.LocalSheetHost.current
    val body: @Composable () -> Unit = {
        AnimatedVisibility(
            ts,
            enter = fadeIn(tween(220)) + scaleIn(spring(dampingRatio = 0.86f, stiffness = 380f), initialScale = 0.92f),
            exit = fadeOut(tween(200)) + scaleOut(tween(220, easing = Emphasized), targetScale = 0.94f),
        ) {
            PlayScreen(state) { state.presenting = false }
        }
    }
    if (host != null) {
        val entry = remember { app.maket.ui.components.SheetEntry().also { it.content = body } }
        SideEffect { entry.content = body }
        DisposableEffect(host) {
            host.entries += entry
            onDispose { host.entries -= entry }
        }
    } else body()
}

private class Trans(val from: String, val to: String, val anim: ProtoAnim, val dir: ProtoDir, val r: Reaction, val back: Boolean)

/** Where a frame is on screen: screen = (world − frame's corner) × [s] + ([ox], [oy]). */
private class Placement(val s: Float, val ox: Float, val oy: Float, val vw: Float = 0f, val vh: Float = 0f)

private enum class Nav { PUSH, REPLACE }

/** A screen visited in Play mode and the interaction that led to it (Back plays that in reverse). */
private class Visit(val frame: String, val via: Reaction?)

/** A frame opened over the screen (Figma's Open overlay). */
private class Overlay(val frame: String, val via: Reaction, val settings: OverlaySettings) {
    val prog = Animatable(0f)
    var closing by mutableStateOf(false)
}

/** One screen on view — the current one or an overlay — and where it is drawn. */
private class Surf(val frame: Node, val pl: Placement, val overlay: Overlay?) {
    fun toWorld(p: Offset) = Offset((p.x - pl.ox) / pl.s + frame.x, (p.y - pl.oy) / pl.s + frame.y)
    /** The visible part on screen: the frame, or the device's screen when a device is shown. */
    val rect: Rect get() = Rect(pl.ox, pl.oy, pl.ox + (if (pl.vw > 0f) pl.vw else frame.w) * pl.s, pl.oy + (if (pl.vh > 0f) pl.vh else frame.h) * pl.s)
    fun rectOf(n: Node) = Rect(pl.ox + (n.x - frame.x) * pl.s, pl.oy + (n.y - frame.y) * pl.s, pl.ox + (n.x + n.w - frame.x) * pl.s, pl.oy + (n.y + n.h - frame.y) * pl.s)
}

/** What an interaction did, so "While hovering" / "While pressing" can undo it. */
private sealed interface Done {
    class Went(val visit: Visit) : Done
    class Opened(val overlay: Overlay) : Done
    class Toggled(val id: String) : Done
    /** An interactive component switched [inst] from variant [from] ("while…" triggers switch it back). */
    class Changed(val inst: String, val from: String, val r: Reaction) : Done
}

/** Built-in moves: the ‹ › buttons (an M3 emphasized push) and picking a frame from the list. */
private val StepNav = Reaction(anim = ProtoAnim.PUSH, dir = ProtoDir.LEFT, easing = ProtoEasing.CUSTOM_BEZIER, bezier = listOf(0.2f, 0f, 0f, 1f), duration = 420)
private val PickNav = Reaction(anim = ProtoAnim.DISSOLVE, easing = ProtoEasing.EASE_OUT, duration = 240)

/** Triggers that make a layer show a hand cursor. */
private val Clicky = setOf(ProtoTrigger.TAP, ProtoTrigger.PRESS, ProtoTrigger.LONG_PRESS, ProtoTrigger.TOUCH_DOWN, ProtoTrigger.TOUCH_UP, ProtoTrigger.DRAG)

@Composable
fun PlayScreen(state: EditorState, onClose: () -> Unit) {
    val measurer = rememberTextMeasurer(cacheSize = 256)
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    // --- the play copy of the page
    // Parts lying on the canvas outside any screen (a component dropped to try it) run in a stand-in
    // screen of their own when there are no screens or one of them is what's selected
    val setup = remember(state.pageId) { state.atRest {
        val real = state.topFrames().sortedWith(compareBy({ it.y }, { it.x }))
        val map = state.nodeMap
        var top = state.selectedNodes.firstOrNull()
        while (top?.parentId != null) top = map[top.parentId]
        val loose = state.nodes.filter { it.parentId == null && it.visible && real.none { f -> f.id == it.id } }
        val looseStart = top != null && real.none { it.id == top.id }
        val b = if (loose.isNotEmpty() && (real.isEmpty() || looseStart)) app.maket.model.unionBounds(loose) else null
        // Where it starts: the flow it was started from, the selected screen, the first flow, the first screen
        val asked = state.playStart?.takeIf { id -> real.any { it.id == id } }
        state.playStart = null
        val firstFlow = state.liveFlows().map { it.frameId }.firstOrNull { id -> real.any { it.id == id } }
        if (b == null) Triple(state.nodes, real, asked ?: top?.takeIf { t -> real.any { it.id == t.id } }?.id ?: firstFlow ?: real.firstOrNull()?.id)
        else {
            val pad = 24f
            val vf = Node(
                PLAY_CANVAS, NodeType.FRAME, tr("Canvas", "Холст"), null, b.left - pad, b.top - pad, b.width + pad * 2, b.height + pad * 2,
                fills = listOf(Fill(0xFFFFFFFF)), clip = true,
            )
            val looseIds = loose.map { it.id }.toSet()
            Triple(listOf(vf) + state.nodes.map { if (it.id in looseIds) it.copy(parentId = PLAY_CANVAS) else it }, real + vf, asked ?: PLAY_CANVAS)
        }
    } }
    // The device the screens are shown in (Prototype settings): its screen's proportions; taller frames scroll
    // "Auto": the device whose screen is the size of the first screen (an iPhone frame plays in an iPhone)
    val device = app.maket.model.PlayDevice.of(state.page.protoDevice) ?: if (state.page.protoDevice == app.maket.model.PlayDevice.AUTO)
        setup.second.firstOrNull { it.id == setup.third }?.let { app.maket.model.PlayDevice.matching(it.w, it.h, it.name) } else null
    fun viewH(f: Node) = if (device != null && f.parentId == null) f.w * device.h / device.w else f.h
    val flows = remember(state.pageId) { state.liveFlows().filter { f -> setup.second.any { it.id == f.frameId } } }
    var nodes by remember { mutableStateOf(setup.first) }
    val nodesNow = rememberUpdatedState(nodes)
    val frames = setup.second
    var startId by remember { mutableStateOf(setup.third) }
    val stack = remember { mutableStateListOf<Visit>().apply { setup.third?.let { add(Visit(it, null)) } } }
    val current = stack.lastOrNull()?.frame
    fun cur(): String? = stack.lastOrNull()?.frame
    val overlays = remember { mutableStateListOf<Overlay>() }
    // Frames that scroll (Figma's overflow): offsets, flicks and what happens past the ends (PlayScroll)
    val asked = runCatching { ScrollEdge.valueOf(state.page.protoEdge) }.getOrDefault(ScrollEdge.AUTO)
    val edges = remember(asked, device, startId) { HashMap<String, ScrollEdge>() }
    val edgeNow = rememberUpdatedState<(Node) -> ScrollEdge> { n ->
        if (asked != ScrollEdge.AUTO) asked else {
            val list = nodesNow.value
            var top = n
            while (true) { val up = top.parentId ?: break; top = list.firstOrNull { it.id == up } ?: break }
            edges.getOrPut(top.id) { autoEdge(device?.kind, top, list) }
        }
    }
    val viewHNow = rememberUpdatedState<(Node) -> Float> { viewH(it) }
    val scroll = remember { PlayScroll(scope, { nodesNow.value }, { viewHNow.value(it) }, { edgeNow.value(it) }) }

    // --- videos: only those on view are open (see VideoStage); one that runs out may start an interaction of its layer
    val videoEnded = remember { mutableStateOf<(String) -> Unit>({}) }
    val videos = remember { VideoStage(scope) { videoEnded.value(it) } }
    DisposableEffect(videos) {
        VideoStage.playing = videos
        onDispose { if (VideoStage.playing === videos) VideoStage.playing = null; videos.close() }
    }
    var videoRound by remember { mutableStateOf(0) }

    // --- screen transitions
    var trans by remember { mutableStateOf<Trans?>(null) }
    val tProg = remember { Animatable(1f) }
    // --- changes inside the screen (a switch flips, a tab is chosen…), glided
    var compFrom by remember { mutableStateOf<List<Node>?>(null) }
    val cProg = remember { Animatable(1f) }
    // Colour / opacity of that change: M3's effects spring runs beside the spatial one and never overshoots
    val eProg = remember { Animatable(1f) }
    // The motion of the component being worked (its settings, else the guidelines for its kind)
    var motion by remember { mutableStateOf(CompMotion()) }
    // --- touch feedback
    // What's pressed: the point and the part under it, resolved again every frame against what's on
    // screen — so after a tap rebuilds the component, the layer still fits the part as it is now
    var pressAt by remember { mutableStateOf<Offset?>(null) }
    var pressUnit by remember { mutableStateOf<String?>(null) }
    var pressFrame by remember { mutableStateOf<String?>(null) }
    val pressProg = remember { Animatable(0f) }
    // iOS parts: the touch and its three springs (press, elastic pull / swipe, position) — see IosPlay
    var iosT by remember { mutableStateOf<IosTouch?>(null) }
    val iosPress = remember { Animatable(0f) }
    val iosPull = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val iosPos = remember { Animatable(0f) }
    // The finger's sideways speed, smoothed: raw touch speeds jump from event to event and would make a drop shiver
    val iosSpeed = remember { Animatable(0f) }
    // A drop's swell, across and along: two springs with different damping wobble like liquid (Kyant0/AndroidLiquidGlass)
    val iosSX = remember { Animatable(1f) }
    val iosSY = remember { Animatable(1f) }
    val iosSerial = remember { intArrayOf(0) }
    var rippleAt by remember { mutableStateOf(Offset.Zero) }
    val rippleGrow = remember { Animatable(0f) }
    // The turned plane the press lies on (a component in 3D); null for anything flat
    var pressPlane by remember { mutableStateOf<TurnedPlane?>(null) }
    val rippleAlpha = remember { Animatable(0f) }
    var hoverAt by remember { mutableStateOf<Offset?>(null) }
    var hoverFrame by remember { mutableStateOf<String?>(null) }
    var hoverHand by remember { mutableStateOf(false) }
    val hoverIds = remember { HashSet<String>() }
    val hoverDone = remember { ArrayList<Pair<Rect, Done>>() }
    var showHotspots by remember { mutableStateOf(false) }
    val flash = remember { Animatable(0f) }
    // --- typing (a text field component, or any text layer of a search bar etc.)
    var editing by remember { mutableStateOf<String?>(null) }
    var editingComponent by remember { mutableStateOf(false) }
    var editingOriginal by remember { mutableStateOf("") }
    var typed by remember { mutableStateOf("") }
    var caretOn by remember { mutableStateOf(true) }
    // --- running clock for loading indicators
    var clock by remember { mutableFloatStateOf(0f) }
    var canvasSize by remember { mutableStateOf(Size.Zero) }
    var framesMenu by remember { mutableStateOf(false) }
    // --- recording a GIF of the session
    var recording by remember { mutableStateOf(false) }
    var recSeconds by remember { mutableStateOf(0) }
    var recSaved by remember { mutableStateOf<Pair<String, ByteArray>?>(null) }
    val recLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    // Room the bottom toolbar takes (with the system bars), so the frame is laid out above it
    var barPx by remember { mutableStateOf(0f) }
    val dens = LocalDensity.current
    val topInsetPx = WindowInsets.safeDrawing.getTop(dens).toFloat()

    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }

    fun fit(list: List<Node>) = fitTextNodes(list, measurer)
    // --- motion: the timelines of the screens on view and of the components on them
    val timelines = remember { MotionPlayer(scope, ::fit) }
    DisposableEffect(timelines) { onDispose { timelines.hush(all = true) } }
    timelines.take(nodes)
    val idKey: (List<Node>) -> Map<String, String> = { l -> l.associate { it.id to it.id } }

    // The page as seen, frames scrolled (worked out once per change, not every frame)
    val scrollMemo = remember { arrayOfNulls<Any>(3) }
    fun scrolledOf(list: List<Node>): List<Node> {
        val sc = scroll.offsets
        if (sc.isEmpty() && device == null) return list
        @Suppress("UNCHECKED_CAST")
        if (scrollMemo[0] === list && scrollMemo[1] === sc) return scrollMemo[2] as List<Node>
        val r = applyScroll(list, sc, 1f, viewH = ::viewH)
        scrollMemo[0] = list; scrollMemo[1] = sc; scrollMemo[2] = r
        return r
    }
    /** The page as it is seen now, for what is touched: moved by its timelines, scrolled. */
    fun seenPage(): List<Node> = scrolledOf(timelines.pose(nodesNow.value))
    fun unscroll(list: List<Node>) = if (scroll.offsets.isEmpty() && device == null) list else applyScroll(list, scroll.offsets, -1f, base = nodesNow.value, viewH = ::viewH)

    /** What is on screen: the play copy, mid-way through a change if one is gliding. */
    // Scales of layers fading in or out this frame (filled by settled())
    val blendScales = remember { HashMap<String, Float>() }
    var changeFocus by remember { mutableStateOf<Offset?>(null) }
    fun settled(): List<Node> {
        blendScales.clear()
        val from = compFrom ?: return nodes
        return blend(from, nodes, cProg.value, idKey(from), idKey(nodes), focus = changeFocus, scalesOut = blendScales, effects = eProg.value)
    }

    fun change(newNodes: List<Node>, fade: Int = 0, after: () -> Unit = {}) {
        if (newNodes === nodes) return
        val before = settled()
        nodes = newNodes
        compFrom = before
        val m = motion
        if (m.none && fade == 0) {
            // "No animation": the new state at once
            compFrom = null
            scope.launch { cProg.snapTo(1f); eProg.snapTo(1f); after() }
            return
        }
        scope.launch {
            cProg.snapTo(0f)
            eProg.snapTo(0f)
            if (fade > 0) {
                launch { eProg.animateTo(1f, tween(fade, easing = Emphasized)) }
                cProg.animateTo(1f, tween(fade, easing = Emphasized))
            } else if (m.timed) {
                launch { eProg.animateTo(1f, tween((m.durationMs * 0.6f).toInt(), easing = Emphasized)) }
                cProg.animateTo(1f, tween(m.durationMs, easing = Emphasized))
            } else {
                // Space on the component's spatial spring (fast for small controls, default for bars, slow for
                // big surfaces), colour on the matching effects spring — MotionScheme in androidx material3
                val (sd, ss) = m.spatial()
                val (ed, es) = m.effects()
                launch { eProg.animateTo(1f, spring(dampingRatio = ed, stiffness = es, visibilityThreshold = 0.001f)) }
                cProg.animateTo(1f, spring(dampingRatio = sd, stiffness = ss, visibilityThreshold = 0.001f))
                eProg.snapTo(1f)
            }
            compFrom = null
            after()
        }
    }

    fun placement(f: Node, size: Size): Placement {
        val pad = 16f * dens.density
        val top = topInsetPx + pad
        val bottom = max(barPx, 96f * dens.density) + 8f * dens.density
        val aw = size.width - pad * 2
        val ah = (size.height - top - bottom).coerceAtLeast(1f)
        val vw = f.w.coerceAtLeast(1f)
        val vh = viewH(f).coerceAtLeast(1f)
        // Room for the device's bezel around the screen
        val bez = if (device != null) device.bezel * vw else 0f
        val bezY = if (device != null) device.bezelY * vw else 0f
        val s = min(aw / (vw + bez * 2f), ah / (vh + bezY * 2f)).coerceAtMost(4f)
        return Placement(s, (size.width - vw * s) / 2f, top + (ah - vh * s) / 2f, vw, vh)
    }

    /** Where an overlay sits over the screen: one of eight spots, or where it was put by hand. */
    fun overlayPlacement(base: Placement, bf: Node, of: Node, st: OverlaySettings): Placement {
        val bw = if (base.vw > 0f) base.vw else bf.w
        val bh = if (base.vh > 0f) base.vh else bf.h
        val cx = (bw - of.w) / 2f
        val r = bw - of.w
        val b = bh - of.h
        val (x, y) = when (st.position) {
            OverlayPos.CENTER -> cx to b / 2f
            OverlayPos.TOP_LEFT -> 0f to 0f
            OverlayPos.TOP_CENTER -> cx to 0f
            OverlayPos.TOP_RIGHT -> r to 0f
            OverlayPos.BOTTOM_LEFT -> 0f to b
            OverlayPos.BOTTOM_CENTER -> cx to b
            OverlayPos.BOTTOM_RIGHT -> r to b
            OverlayPos.MANUAL -> st.x to st.y
        }
        return Placement(base.s, base.ox + x * base.s, base.oy + y * base.s, of.w, of.h)
    }

    /** The screens on view, bottom to top: the current one and the overlays over it. */
    fun surfaces(list: List<Node>, withClosing: Boolean = false): List<Surf> {
        val f = list.firstOrNull { it.id == cur() } ?: return emptyList()
        val pl = placement(f, canvasSize)
        val out = arrayListOf(Surf(f, pl, null))
        overlays.forEach { o ->
            if (o.closing && !withClosing) return@forEach
            list.firstOrNull { it.id == o.frame }?.let { of -> out += Surf(of, overlayPlacement(pl, f, of, o.settings), o) }
        }
        return out
    }

    /** The screen a pointer at [p] belongs to: the overlay on top (null outside it), else the current screen. */
    fun surfaceAt(list: List<Node>, p: Offset): Surf? {
        val ss = surfaces(list)
        val top = ss.lastOrNull() ?: return null
        // In a device, only its screen takes touches
        return if ((top.overlay == null && device == null) || top.rect.contains(p)) top else null
    }

    // ------------------------------------------------ navigation

    fun runTrans(t: Trans) {
        trans = t
        val ms = t.r.motionMillis().coerceAtLeast(1)
        scope.launch {
            tProg.snapTo(0f)
            tProg.animateTo(1f, tween(ms, easing = LinearEasing))
            if (trans === t) trans = null
        }
    }

    fun closeOverlay(o: Overlay, instant: Boolean = false) {
        if (o.closing) return
        o.closing = true
        scope.launch {
            val ms = o.via.motionMillis()
            if (!instant && ms > 0 && o.prog.value > 0f) o.prog.animateTo(0f, tween((ms * o.prog.value).roundToInt().coerceAtLeast(1), easing = LinearEasing))
            overlays.remove(o)
        }
    }

    fun closeAllOverlays(instant: Boolean = false) = overlays.toList().forEach { closeOverlay(it, instant) }

    /** A new screen (or overlay) starts scrolled to the top. */
    fun resetScroll(frameId: String) {
        scroll.reset(nodes.descendantIds(frameId) + frameId)
    }

    fun navigate(to: String, r: Reaction, mode: Nav = Nav.PUSH): Visit? {
        val from = cur() ?: return null
        if (from == to) return null
        // Leaving the screen closes what was open over it
        if (overlays.isNotEmpty()) closeAllOverlays(instant = true)
        val rc = r.canonical()
        val v = Visit(to, rc)
        when (mode) {
            Nav.PUSH -> stack.add(v)
            Nav.REPLACE -> stack[stack.lastIndex] = v
        }
        resetScroll(to)
        timelines.open(to)
        hoverAt = null
        if (rc.anim == ProtoAnim.INSTANT) trans = null else runTrans(Trans(from, to, rc.anim, rc.dir, rc, back = false))
        return v
    }

    /** Back: closes the overlay on top, else returns to the previous screen the way it came, reversed. */
    fun back() {
        overlays.lastOrNull { !it.closing }?.let { closeOverlay(it); return }
        if (stack.size < 2) return
        val leaving = stack.removeAt(stack.lastIndex)
        val to = stack.last().frame
        hoverAt = null
        val via = leaving.via
        if (via == null || via.anim == ProtoAnim.INSTANT) { trans = null; return }
        val (a, d) = reverseOf(via.anim, via.dir)
        runTrans(Trans(leaving.frame, to, a, d, via, back = true))
    }

    fun step(dir: Int) {
        val i = frames.indexOfFirst { it.id == cur() }
        val j = i + dir
        if (i < 0 || j !in frames.indices) return
        navigate(frames[j].id, StepNav.copy(dir = if (dir > 0) ProtoDir.LEFT else ProtoDir.RIGHT), if (dir > 0) Nav.PUSH else Nav.REPLACE)
    }

    fun openOverlay(to: String, r: Reaction): Overlay? {
        val of = nodes.firstOrNull { it.id == to } ?: return null
        if (to == cur() || overlays.any { it.frame == to && !it.closing }) return null
        val o = Overlay(to, r.canonical(), of.overlay ?: OverlaySettings())
        overlays.add(o)
        resetScroll(to)
        timelines.open(to)
        hoverAt = null
        scope.launch {
            val ms = o.via.motionMillis()
            if (ms <= 0) o.prog.snapTo(1f) else o.prog.animateTo(1f, tween(ms, easing = LinearEasing))
        }
        return o
    }

    fun scrollTo(id: String, r: Reaction) {
        val list = nodes
        val map = list.associateBy { it.id }
        val t = map[id] ?: return
        var p = t.parentId?.let { map[it] }
        while (p != null && p.overflow == 0 && !(p.parentId == null && p.h > viewH(p) + 0.5f)) p = p.parentId?.let { map[it] }
        val sc = p ?: return
        val range = scroll.range(sc)
        val from = scroll.position(sc.id)
        val goal = Offset(
            if (range.x > 0f) (t.x - sc.x).coerceIn(0f, range.x) else from.x,
            if (range.y > 0f) (t.y - sc.y).coerceIn(0f, range.y) else from.y,
        )
        val rc = r.canonical()
        if (rc.anim == ProtoAnim.INSTANT || rc.motionMillis() <= 0) { scroll.animate { scroll.jump(sc.id, goal) }; return }
        scroll.animate {
            val a = Animatable(0f)
            a.animateTo(1f, tween(rc.motionMillis(), easing = LinearEasing)) { scroll.jump(sc.id, from + (goal - from) * rc.ease(value)) }
        }
    }

    // ------------------------------------------------ typing

    fun setText(id: String, text: String, focused: Boolean) {
        val n = nodes.firstOrNull { it.id == id } ?: return
        nodes = if (editingComponent) {
            val comp = componentFor(n.libKey) ?: return
            run {
                // An error stays an error (M3: the error colours win over focus); otherwise focus shows in primary
                val base = n.libProps["_rest"] ?: n.libProps["state"]?.takeIf { it != "focused" } ?: "default"
                val state = if (base == "error") "error" else if (focused) "focused" else base
                nodes.withComponentProps(id, comp.defaults + n.libProps + ("value" to text) + ("state" to state) + ("_rest" to base), ::fit)
            }
        } else fit(nodes.map { if (it.id == id) it.copy(text = text) else it }).normalizedAround(id)
    }
    fun stopEditing() {
        val id = editing ?: return
        editing = null
        val before = settled()
        setText(id, if (!editingComponent && typed.isEmpty()) editingOriginal else typed, focused = false)
        compFrom = before
        scope.launch { cProg.snapTo(0f); cProg.animateTo(1f, tween(180)); compFrom = null }
    }
    fun startEditing(id: String) {
        if (editing == id) return
        stopEditing()
        val n = nodes.firstOrNull { it.id == id } ?: return
        editingComponent = n.libKey == "p-text-field" || n.libKey == "ios-textfield" || n.libKey == "ios-search" || n.libKey == "oui-textfield" || n.libKey == "oui-search"
        editingOriginal = if (editingComponent) n.libProps["value"].orEmpty() else n.text
        // A search bar's hint gives way to what's typed; a field keeps its value to edit
        typed = if (editingComponent) editingOriginal else ""
        editing = id
        // M3 text field focus: the outline / indicator turns primary and thickens, the label follows (150 ms effects)
        if (editingComponent && n.libKey == "p-text-field") {
            val before = settled()
            setText(id, typed, focused = true)
            compFrom = before
            scope.launch { cProg.snapTo(0f); cProg.animateTo(1f, tween(150, easing = Emphasized)); compFrom = null }
        }
    }

    // ------------------------------------------------ interactions

    fun toggleLayer(t: String): Done? {
        val n = nodes.firstOrNull { it.id == t } ?: return null
        if (!n.visible) {
            val shown = nodes.map { if (it.id == t) it.copy(visible = true) else it }
            val before = settled().map { if (it.id == t) it.copy(visible = true, opacity = 0f) else it }
            nodes = shown; compFrom = before
            scope.launch { cProg.snapTo(0f); cProg.animateTo(1f, tween(240, easing = Emphasized)); compFrom = null }
        } else change(nodes.map { if (it.id == t) it.copy(opacity = 0f) else it }, fade = 220) {
            nodes = nodes.map { if (it.id == t) it.copy(visible = false, opacity = n.opacity) else it }
        }
        return Done.Toggled(t)
    }

    /**
     * Figma's interactive components: the instance around [sourceId] (made from a variant of the same set as the
     * target) becomes that variant, keeping what was changed in it; matching layers glide (Smart animate).
     */
    fun changeTo(r: Reaction, sourceId: String?, instId: String? = null): Done? {
        val target = r.target ?: return null
        val pages = state.document.pages
        val pageOf = HashMap<String, List<Node>>()
        fun mainNode(id: String?): Node? {
            if (id == null) return null
            for (p in pages) p.nodes.firstOrNull { it.id == id && it.isComponent }?.let { pageOf[id] = p.nodes; return it }
            return null
        }
        val goal = mainNode(target) ?: return null
        val list = nodes
        val map = list.associateBy { it.id }
        var n = (instId ?: sourceId)?.let { map[it] }
        while (n != null) {
            val m = mainNode(n.mainId)
            if (m != null && m.parentId == goal.parentId) break
            n = n.parentId?.let { map[it] }
        }
        val inst = n ?: return null
        val from = mainNode(inst.mainId) ?: return null
        if (from.id == goal.id) return null
        val before = settled()
        val next = list.rebuildInstance(inst.id, pageOf.getValue(from.id).subtreeOf(from.id), pageOf.getValue(goal.id).subtreeOf(goal.id), ::fit, state.subLookup())
        val rc = r.canonical()
        nodes = next
        timelines.take(next); timelines.anew(inst.id)
        if (rc.anim != ProtoAnim.INSTANT && rc.motionMillis() > 0) {
            compFrom = before
            scope.launch {
                cProg.snapTo(0f)
                cProg.animateTo(1f, tween(rc.motionMillis(), easing = androidx.compose.animation.core.Easing { rc.ease(it) }))
                compFrom = null
            }
        } else compFrom = null
        return Done.Changed(inst.id, from.id, r)
    }

    /** Runs an interaction of layer [sourceId]; returns what it did (for the "while…" triggers to undo). */
    fun perform(r0: Reaction, sourceId: String?): Done? {
        val r = r0.canonical()
        val list = nodes
        fun screen(id: String?) = id?.takeIf { t -> list.any { it.id == t && it.parentId == null } }
        return when (r.action) {
            ProtoAction.NAVIGATE -> screen(r.target)?.let { t -> navigate(t, r)?.let { Done.Went(it) } }
            ProtoAction.BACK -> { back(); null }
            ProtoAction.OPEN_URL -> { r.url.takeIf { it.isNotBlank() }?.let { u -> runCatching { uri.openUri(if ("://" in u) u else "https://$u") } }; null }
            ProtoAction.TOGGLE_LAYER -> r.target?.let { toggleLayer(it) }
            ProtoAction.OPEN_OVERLAY -> screen(r.target)?.let { t -> openOverlay(t, r)?.let { Done.Opened(it) } }
            ProtoAction.SWAP_OVERLAY -> screen(r.target)?.let { t ->
                overlays.lastOrNull { !it.closing }?.let { closeOverlay(it, instant = r.anim == ProtoAnim.INSTANT) }
                openOverlay(t, r)?.let { Done.Opened(it) }
            }
            ProtoAction.CLOSE_OVERLAY -> {
                // The overlay this layer sits on, else the one on top
                val o = sourceId?.let { sid -> overlays.lastOrNull { !it.closing && (it.frame == sid || sid in list.descendantIds(it.frame)) } }
                    ?: overlays.lastOrNull { !it.closing }
                o?.let { closeOverlay(it) }
                null
            }
            ProtoAction.SCROLL_TO -> { r.target?.let { scrollTo(it, r) }; null }
            ProtoAction.CHANGE_TO -> changeTo(r, sourceId)
            ProtoAction.VIDEO_TOGGLE, ProtoAction.VIDEO_PLAY, ProtoAction.VIDEO_PAUSE, ProtoAction.VIDEO_RESTART, ProtoAction.VIDEO_MUTE -> {
                (r.target ?: sourceId)?.let { videos.act(r.action, it) }
                null
            }
            ProtoAction.MOTION_TOGGLE, ProtoAction.MOTION_PLAY, ProtoAction.MOTION_PAUSE, ProtoAction.MOTION_RESTART, ProtoAction.MOTION_BACK -> {
                (r.target ?: sourceId?.let { timelines.ownerOf(it) } ?: cur())?.let { timelines.act(r.action, it) }
                null
            }
        }
    }

    fun undo(d: Done) {
        when (d) {
            is Done.Went -> if (stack.lastOrNull() === d.visit) back()
            is Done.Opened -> closeOverlay(d.overlay)
            is Done.Toggled -> toggleLayer(d.id)
            is Done.Changed -> changeTo(d.r.copy(target = d.from), null, d.inst)
        }
    }

    fun restart(to: String? = startId) {
        stopEditing()
        closeAllOverlays(instant = true)
        nodes = setup.first
        timelines.reset()
        videos.close(); videoRound++
        compFrom = null
        scroll.reset()
        val first = to ?: return
        startId = first
        val was = cur()
        stack.clear(); stack.add(Visit(first, null))
        if (was != null && was != first) runTrans(Trans(was, first, ProtoAnim.DISSOLVE, ProtoDir.LEFT, PickNav, back = false))
    }

    // ------------------------------------------------ hover (mouse)

    fun hoverMove(surf: Surf?, chain: List<Node>, p: Offset?) {
        // "While hovering" ends once the pointer leaves the layer it started on
        hoverDone.toList().forEach { pair -> if (p == null || !pair.first.contains(p)) { hoverDone.remove(pair); undo(pair.second) } }
        val now = chain.map { it.id }.toSet()
        val byId = nodesNow.value.associateBy { it.id }
        val left = hoverIds.filter { it !in now }
        videos.hovered(now)
        val entered = chain.filter { it.id !in hoverIds }
        hoverIds.clear(); hoverIds.addAll(now)
        for (id in left) byId[id]?.allInteractions?.firstOrNull { it.trigger == ProtoTrigger.MOUSE_LEAVE }?.let { perform(it, id) }
        for (n in entered) {
            n.allInteractions.firstOrNull { it.trigger == ProtoTrigger.MOUSE_ENTER }?.let { perform(it, n.id) }
            n.allInteractions.firstOrNull { it.trigger == ProtoTrigger.HOVER }?.let { r ->
                val rect = surf?.rectOf(n)
                val d = perform(r, n.id)
                if (d != null && rect != null) hoverDone += rect to d
            }
        }
    }

    /** Records what's on screen (the device or frame, not the controls) into a GIF, up to 30 s. */
    fun toggleRecording() {
        if (recording) { recording = false; return }
        val list = nodesNow.value
        val surf0 = surfaces(list).firstOrNull() ?: return
        val bz = if (device != null) device.bezelY * surf0.pl.vw * surf0.pl.s else 0f
        val area = surf0.rect.inflate(bz + 4f * dens.density)
        val cx0 = area.left.toInt().coerceIn(0, (canvasSize.width - 2).toInt().coerceAtLeast(0))
        val cy0 = area.top.toInt().coerceIn(0, (canvasSize.height - 2).toInt().coerceAtLeast(0))
        val cw = (area.right.toInt().coerceAtMost(canvasSize.width.toInt()) - cx0).coerceAtLeast(2)
        val ch = (area.bottom.toInt().coerceAtMost(canvasSize.height.toInt()) - cy0).coerceAtLeast(2)
        val k = min(1f, min(420f / cw, 760f / ch))
        val tw = (cw * k).toInt().coerceAtLeast(2)
        val th = (ch * k).toInt().coerceAtLeast(2)
        recSaved = null
        recSeconds = 0
        recording = true
        Haptics.play(Haptic.CONFIRM)
        scope.launch {
            val gif = GifWriter(tw, th)
            delay(50)
            val started = app.maket.platform.nowMillis()
            var last = started
            while (recording && app.maket.platform.nowMillis() - started < 30_000) {
                val at = app.maket.platform.nowMillis()
                recSeconds = ((at - started) / 1000).toInt()
                val img = runCatching { recLayer.toImageBitmap() }.getOrNull()
                if (img != null && img.width >= cx0 + cw && img.height >= cy0 + ch) {
                    val px = IntArray(cw * ch)
                    app.maket.platform.readPixelsArgb(img, px, cx0, cy0, cw, ch)
                    val wait = (at - last).toInt()
                    last = at
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { gif.add(GifWriter.shrink(px, cw, ch, tw, th), wait) }
                }
                delay((70 - (app.maket.platform.nowMillis() - at)).coerceAtLeast(10))
            }
            recording = false
            if (gif.frames == 0) return@launch
            val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { gif.finish(600) }
            val base = state.document.name.filter { it.isLetterOrDigit() || it == ' ' || it == '_' || it == '-' }.trim().ifEmpty { "Noderaft" }
            val name = "$base prototype.gif"
            val where = kotlinx.coroutines.withContext(app.maket.platform.ioDispatcher) { app.maket.platform.exportFile(name, bytes, "image/gif") }
            Haptics.play(Haptic.CONFIRM)
            recSaved = (if (where != null) tr("Saved · ", "Сохранено · ") + name else tr("Couldn’t save the GIF", "Не удалось сохранить GIF")) to bytes
            delay(8000)
            if (recSaved?.second === bytes) recSaved = null
        }
    }

    // Inside the prototype "back" goes a screen back; from its first screen it leaves, and the whole player gives way to the finger
    val leaving = editing == null && stack.size <= 1 && overlays.none { !it.closing }
    PlatformBackHandler(!leaving) { if (editing != null) stopEditing() else if (stack.size > 1 || overlays.any { !it.closing }) back() else onClose() }
    val pull = app.maket.ui.components.rememberBackPull(leaving, onClose)

    // After delay: a screen (or an overlay) that stays long enough runs its timed interaction
    val topVisit = stack.lastOrNull()
    LaunchedEffect(topVisit) {
        val v = topVisit ?: return@LaunchedEffect
        val f = nodesNow.value.firstOrNull { it.id == v.frame } ?: return@LaunchedEffect
        val r = f.allInteractions.firstOrNull { it.trigger == ProtoTrigger.AFTER_DELAY } ?: return@LaunchedEffect
        delay((v.via?.motionMillis() ?: 0).toLong() + r.delay.toLong())
        if (stack.lastOrNull() === v) perform(r, f.id)
    }
    val topOverlay = overlays.lastOrNull { !it.closing }
    LaunchedEffect(topOverlay) {
        val o = topOverlay ?: return@LaunchedEffect
        val f = nodesNow.value.firstOrNull { it.id == o.frame } ?: return@LaunchedEffect
        val r = f.allInteractions.firstOrNull { it.trigger == ProtoTrigger.AFTER_DELAY } ?: return@LaunchedEffect
        delay(o.via.motionMillis().toLong() + r.delay.toLong())
        if (overlays.lastOrNull { !it.closing } === o) perform(r, f.id)
    }

    // Typing: the text (with a blinking caret) is written into the layer itself
    LaunchedEffect(editing) {
        caretOn = true
        while (editing != null) { delay(530); caretOn = !caretOn }
    }
    LaunchedEffect(editing, caretOn, typed) {
        val id = editing ?: return@LaunchedEffect
        setText(id, typed + if (caretOn) "|" else " ", focused = true)
    }
    // Which videos are on view: the screen's, the overlays', and while screens change, both screens'
    videoEnded.value = { id -> nodesNow.value.firstOrNull { it.id == id }?.let { n -> n.allInteractions.firstOrNull { it.trigger == ProtoTrigger.VIDEO_END }?.let { perform(it, id) } } }
    val hasVideo = remember(nodes) { nodes.any { it.video != null } }
    if (hasVideo) {
        val onView = setOfNotNull(current, trans?.from, trans?.to) + overlays.filter { !it.closing }.map { it.frame }
        LaunchedEffect(nodes, onView, videoRound) {
            val list = nodesNow.value
            val map = list.associateBy { it.id }
            fun rootOf(n: Node): String { var r = n; while (true) r = map[r.parentId ?: return r.id] ?: return r.id }
            fun seen(n: Node): Boolean { var r: Node? = n; while (r != null) { if (!r.visible) return false; r = r.parentId?.let { map[it] } }; return true }
            val s = list.firstOrNull { it.id == cur() }?.let { placement(it, canvasSize).s } ?: 1f
            videos.show(list.filter { it.video != null && rootOf(it) in onView && seen(it) }, { max(it.w, it.h) * s }, startDelay = trans?.r?.motionMillis() ?: 0)
        }
    }
    // The timelines go on while something on view moves; one that comes to its end may start an interaction
    val scenes = setOfNotNull(current, trans?.from, trans?.to) + overlays.map { it.frame }
    LaunchedEffect(scenes, timelines.woken, nodes) {
        if (!timelines.busy(scenes)) { timelines.hush(); return@LaunchedEffect }
        var last = withFrameNanos { it }
        while (timelines.busy(scenes)) {
            val over = withFrameNanos { now -> timelines.tick(((now - last) / 1_000_000f).coerceIn(0f, 100f), scenes).also { last = now } }
            for (id in over) nodesNow.value.firstOrNull { it.id == id }?.let { n -> n.allInteractions.firstOrNull { it.trigger == ProtoTrigger.MOTION_END }?.let { r -> scope.launch { perform(r, id) } } }
        }
        timelines.hush()
    }
    // Clock for loading indicators (runs only while one is on the page)
    val hasLoading = remember(nodes) { hasLiveMotion(nodes) }
    LaunchedEffect(hasLoading) {
        if (!hasLoading) return@LaunchedEffect
        val t0 = withFrameNanos { it }
        while (true) withFrameNanos { clock = (it - t0) / 1e9f }
    }

    fun pressNow(list: List<Node>): PlayHit? {
        val at = pressAt ?: return null
        val u = pressUnit ?: return null
        val f = pressFrame ?: return null
        return playHit(pressPlane?.flat(list) ?: list, f, at)?.takeIf { it.unit.id == u }
    }

    /** Everything as drawn this frame (glides, scrolling, spinning indicators, the pressed look) and what's pressed. */
    fun shown(): Pair<List<Node>, PlayHit?> {
        var list = scrolledOf(timelines.pose(settled()))
        if (hasLoading) list = liveMotion(list, clock)
        val ph = pressNow(list)
        if (ph != null) motionOf(ph.root).let { m ->
            // The shape morph on press belongs to M3 Expressive (and the bouncy style); the others keep their corners
            if (m.press) list = pressedLook(list, ph, (pressProg.value * m.depth).coerceIn(0f, 1f), morph = m.style == "expressive" || m.style == "bouncy")
        }
        iosT?.let { t -> list = iosLook(list, t, iosPress.value, iosPull.value, iosPos.value, ::fit, speed = iosSpeed.value, sx = iosSX.value, sy = iosSY.value) }
        return list to ph
    }

    val bg = state.page.protoBg.let { if (it == 0L) Color(0xFF121016) else Color(it) }
    // The clock and the battery stay readable on this background, whatever the app's own theme is
    if (!app.maket.platform.isDesktopPlatform) {
        val scheme = MaterialTheme.colorScheme
        val dark = bg.luminance() < 0.5f
        DisposableEffect(dark) {
            app.maket.ui.theme.playBars = true
            app.maket.platform.onWindowColors(0L, 0L, dark)
            onDispose { app.maket.ui.theme.playBars = false; app.maket.platform.onWindowColors(0L, 0L, scheme.surface.luminance() < 0.5f) }
        }
    }
    val onBg = if (bg.red * 0.3f + bg.green * 0.59f + bg.blue * 0.11f > 0.5f) Color.Black else Color.White

    Box(
        Modifier.fillMaxSize().backPage(pull).background(bg).focusRequester(fr).focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown || editing != null) return@onKeyEvent false
                // The prototype's own keys first: Key / gamepad interactions of the screen on top
                val name = keyName(e.key)
                val topFrame = overlays.lastOrNull { !it.closing }?.frame ?: cur()
                if (name != null && topFrame != null && trans == null) {
                    val list = nodesNow.value
                    val ids = list.descendantIds(topFrame) + topFrame
                    for (n in list) {
                        if (n.id !in ids) continue
                        val r = n.allInteractions.firstOrNull { it.trigger == ProtoTrigger.KEY && it.key == name } ?: continue
                        perform(r, n.id)
                        return@onKeyEvent true
                    }
                }
                when (e.key) {
                    Key.Escape -> { if (overlays.any { !it.closing }) back() else onClose(); true }
                    Key.Backspace -> { back(); true }
                    Key.DirectionLeft -> { if (stack.size > 1 || overlays.any { !it.closing }) back() else step(-1); true }
                    Key.DirectionRight -> { step(1); true }
                    Key.R -> { restart(); true }
                    Key.H -> { showHotspots = !showHotspots; true }
                    else -> false
                }
            },
    ) {
        if (current == null) {
            Text(tr("No frames to play", "Нет фреймов для запуска"), Modifier.align(Alignment.Center), color = onBg, style = MaterialTheme.typography.titleLarge)
        } else {
            Canvas(
                Modifier.fillMaxSize()
                    .onSizeChanged { canvasSize = Size(it.width.toFloat(), it.height.toFloat()) }
                    // While recording, what's drawn also goes into a layer the recorder reads
                    .drawWithContent {
                        if (recording) {
                            recLayer.record { this@drawWithContent.drawContent() }
                            drawLayer(recLayer)
                        } else drawContent()
                    }
                    .pointerHoverIcon(if (hoverHand) PointerIcon.Hand else PointerIcon.Default)
                    // Hover (mouse only): the M3 hover state on what can be pressed, mouse enter / leave and
                    // "while hovering"; the wheel scrolls frames that scroll. Touch never hovers — a finger's
                    // moves must not leave a layer behind after it lifts.
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent()
                                val c = e.changes.firstOrNull() ?: continue
                                if (c.type != PointerType.Mouse || e.type == PointerEventType.Exit) {
                                    hoverAt = null; hoverHand = false
                                    if (c.type == PointerType.Mouse) hoverMove(null, emptyList(), null)
                                    continue
                                }
                                val listS = seenPage()
                                if (e.type == PointerEventType.Scroll) {
                                    val surf = if (trans != null) null else surfaceAt(listS, c.position)
                                    if (surf != null) {
                                        val sd = c.scrollDelta
                                        val fine = sd.x != kotlin.math.round(sd.x) || sd.y != kotlin.math.round(sd.y)
                                        val k = (if (fine) 40f else 64f) * dens.density / surf.pl.s
                                        val d = if (e.keyboardModifiers.isShiftPressed) Offset(if (abs(sd.x) >= abs(sd.y)) sd.x else sd.y, 0f) else sd
                                        val scs = scroll.under(listS, surf.frame.id, surf.toWorld(c.position))
                                        if (scs.isNotEmpty()) { scroll.wheel(scs, d * k, fine); c.consume() }
                                    }
                                    continue
                                }
                                if (e.type != PointerEventType.Move && e.type != PointerEventType.Enter) continue
                                val surf = if (trans != null) null else surfaceAt(listS, c.position)
                                if (surf == null) { hoverAt = null; hoverHand = false; hoverMove(null, emptyList(), c.position); continue }
                                val w = surf.toWorld(c.position)
                                hoverAt = w
                                hoverFrame = surf.frame.id
                                val chain = turnedAt(listS, surf.frame.id, w).let { tp -> playChain(tp?.flat(listS) ?: listS, surf.frame.id, tp?.at ?: w) }
                                hoverHand = turnedAt(listS, surf.frame.id, w).let { tp -> playHit(tp?.flat(listS) ?: listS, surf.frame.id, tp?.at ?: w) }?.feedback == true || chain.any { n -> n.allInteractions.any { it.trigger in Clicky } || n.timeline?.start == app.maket.model.MotionStart.TAP || n.video?.let { v -> v.on && (v.tap || v.start == app.maket.model.VideoStart.TAP) } == true }
                                hoverMove(surf, chain, c.position)
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            // A touch that stops moving content only stops it: nothing under it is pressed
                            val caught = scroll.grab()
                            if (trans != null) return@awaitEachGesture
                            val pageList = seenPage()
                            val then = timelines.moment
                            val surf = surfaceAt(pageList, down.position)
                            if (surf == null) {
                                // Outside the overlay on top: closes it when it's set to; never reaches what's under it
                                overlays.lastOrNull { !it.closing }?.let { o -> if (o.settings.closeOutside) { Haptics.play(Haptic.TICK); closeOverlay(o) } }
                                while (true) { val ev = awaitPointerEvent(); if (ev.changes.none { it.pressed }) break }
                                return@awaitEachGesture
                            }
                            val f = surf.frame
                            val pl = surf.pl
                            val pageAt = surf.toWorld(down.position)
                            val scs = scroll.under(pageList, f.id, pageAt)
                            if (caught) {
                                val track = VelocityTracker()
                                track.addPointerInputChange(down)
                                var on = false
                                var last = down.position
                                try {
                                    while (true) {
                                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                        track.addPointerInputChange(ch)
                                        if (!ch.pressed) break
                                        val d = (last - ch.position) / pl.s
                                        if (!on && (ch.position - down.position).getDistance() > 2f * dens.density) { on = scroll.begin(scs, (down.position - ch.position) / pl.s) }
                                        if (on) { scroll.drag(d); ch.consume() }
                                        last = ch.position
                                    }
                                } finally {
                                    val v = track.calculateVelocity()
                                    scroll.release(if (on) Offset(-v.x, -v.y) / pl.s else Offset.Zero)
                                }
                                return@awaitEachGesture
                            }
                            // Turned in 3D: from here on everything happens on the component's own plane
                            val plane = turnedAt(pageList, f.id, pageAt)
                            val listS = plane?.flat(pageList) ?: pageList
                            val w0 = plane?.at ?: pageAt
                            fun toWorld(p: Offset): Offset = surf.toWorld(p).let { plane?.point(it) ?: it }
                            fun seenNow(): List<Node> = seenPage().let { plane?.flat(it) ?: it }
                            /** A change made to what was seen ([at]: when the finger came down, or now), as a change of the page. */
                            fun put(out: List<Node>, early: Boolean = false): List<Node> {
                                val page = if (early) pageList else seenPage(); val at = if (early) then else timelines.moment
                                return timelines.unpose(nodesNow.value, at, unscroll(plane?.back(out, page) ?: out))
                            }
                            val hit = playHit(listS, f.id, w0)
                            val chain = playChain(listS, f.id, w0)
                            fun reactor(t: ProtoTrigger) = firstInteraction(chain) { it.trigger == t }
                            reactor(ProtoTrigger.TOUCH_DOWN)?.let { (n, r) -> perform(r, n.id) }
                            val whilePress = reactor(ProtoTrigger.PRESS)?.let { (n, r) -> perform(r, n.id) }
                            val dragR = reactor(ProtoTrigger.DRAG)
                            val longR = reactor(ProtoTrigger.LONG_PRESS)
                            // iOS parts answer with their own motion (IosPlay); everything else with the M3 press
                            iosSerial[0]++
                            val ios = hit?.let { iosTouchStart(listS, it, w0, f.id, iosSerial[0]) }
                            val iosOwns = ios?.kind?.drags == true
                            /** Runs the springs back, then lets go of the touch (unless another one started meanwhile). */
                            fun iosSettle(s: Int, vararg anims: suspend () -> Unit) {
                                scope.launch {
                                    anims.map { a -> launch { a() } }.forEach { it.join() }
                                    if (iosT?.serial == s) iosT = null
                                }
                            }
                            if (ios != null) {
                                iosT = ios
                                scope.launch { iosPull.snapTo(Offset.Zero) }
                                scope.launch { iosSpeed.snapTo(0f) }
                                scope.launch {
                                    iosPos.snapTo(if (ios.kind == IosKind.SWITCH || ios.kind == IosKind.LENS) ios.start else 0f)
                                    // The drop goes to the finger
                                    if (ios.kind == IosKind.LENS) iosPos.animateTo(w0.x, spring(dampingRatio = 1f, stiffness = 1000f))
                                }
                                scope.launch {
                                    when (ios.kind) {
                                        // Liquid Glass lifts with a soft bounce
                                        IosKind.GLASS, IosKind.PAGES -> iosPress.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 300f))
                                        IosKind.SWITCH, IosKind.SLIDER, IosKind.LENS -> iosPress.animateTo(1f, spring(dampingRatio = 1f, stiffness = 1000f))
                                        // One UI buttons sink in smoothly
                                        IosKind.DIM, IosKind.STEPPER -> if (isOneUi(ios.key)) iosPress.animateTo(1f, spring(dampingRatio = 1f, stiffness = 1200f)) else iosPress.snapTo(1f)
                                        IosKind.HIGHLIGHT, IosKind.SCRUB -> if (!isOneUi(ios.key)) iosPress.snapTo(1f) else iosPress.animateTo(1f, spring(dampingRatio = 1f, stiffness = 1200f))
                                        // Rows, menu items, keys, dimming: at once, like UIKit
                                        else -> iosPress.snapTo(1f)
                                    }
                                }
                                // The drop swells: a switch knob or a slider thumb by half, a tab bar's selection to 78 / 56
                                val swell = when {
                                    ios.kind == IosKind.SWITCH || ios.kind == IosKind.SLIDER -> 1.5f
                                    ios.kind == IosKind.LENS && ios.key == "ios-tabbar" -> 78f / 56f
                                    ios.kind == IosKind.LENS -> 1.3f
                                    else -> 1f
                                }
                                if (swell != 1f) {
                                    scope.launch { iosSX.animateTo(swell, spring(dampingRatio = 0.6f, stiffness = 250f)) }
                                    scope.launch { iosSY.animateTo(swell, spring(dampingRatio = 0.7f, stiffness = 250f)) }
                                } else scope.launch { iosSX.snapTo(1f); iosSY.snapTo(1f) }
                            }
                            // Stepper: held, it keeps counting
                            var iosRepeated = false
                            val repeatJob: Job? = if (ios?.kind == IosKind.STEPPER) scope.launch {
                                delay(450)
                                while (true) {
                                    val cur = seenNow()
                                    val h2 = playHit(cur, f.id, w0) ?: break
                                    val out = tapComponent(cur, h2, w0, ::fit)
                                    if (out.nodes === cur) break
                                    iosRepeated = true
                                    Haptics.play(Haptic.TICK)
                                    change(put(out.nodes))
                                    delay(110)
                                }
                            } else null
                            // The component's motion (iOS ones too) for everything this touch changes
                            if (hit != null) motion = motionOf(hit.root)
                            // Press: squish + morph in, ripple from the finger
                            var pressJob: Job? = null
                            if (hit != null && ios == null) {
                                pressAt = w0
                                pressUnit = hit.unit.id
                                pressFrame = f.id
                                rippleAt = w0
                                pressPlane = plane
                                motion = motionOf(hit.root)
                                // Pressing: the fast spatial spring (no bounce on the way in), the ripple grows 225 ms
                                pressJob = scope.launch { pressProg.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 1400f)) }
                                if (motion.ripple) scope.launch { rippleAlpha.snapTo(1f); rippleGrow.snapTo(0f); rippleGrow.animateTo(1f, tween(225, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
                            }
                            fun release() {
                                // Springs back with a little bounce (M3 Expressive), the ripple fades, nothing stays behind
                                val job = pressJob ?: return
                                pressJob = null
                                scope.launch {
                                    kotlinx.coroutines.withTimeoutOrNull(110) { job.join() }
                                    if (pressAt != w0) return@launch
                                    job.cancel()
                                    // Let go: back on the component's own spatial spring (a little bounce in Expressive)
                                    val (sd, ss) = motion.spatial()
                                    if (motion.none) pressProg.snapTo(0f) else pressProg.animateTo(0f, spring(dampingRatio = sd, stiffness = maxOf(ss, 800f)))
                                    if (pressAt == w0) { pressAt = null; pressUnit = null; pressProg.snapTo(0f) }
                                }
                                scope.launch { delay(75); rippleAlpha.animateTo(0f, tween(150)) }
                            }
                            var slider = hit?.root?.libKey == "p-slider" || hit?.root?.libKey == "ios-slider" || (hit?.root?.libKey == "oui-slider" && ios?.kind == IosKind.SLIDER)
                            fun sliderTo(p: Offset, glide: Boolean) {
                                val root = hit?.root ?: return
                                val now = nodesNow.value.firstOrNull { it.id == root.id } ?: return
                                val seen = seenNow().firstOrNull { it.id == root.id } ?: now
                                val comp = componentFor(now.libKey) ?: return
                                val l = (toWorld(p).x - seen.x) / now.w.coerceAtLeast(1f)
                                val v = (l * 100f).coerceIn(0f, 100f).toInt().toString()
                                if (now.libProps["value"] == v) return
                                val updated = nodes.withComponentProps(root.id, comp.defaults + now.libProps + ("value" to v), ::fit)
                                if (glide) change(updated) else { compFrom = null; nodes = updated }
                            }
                            // In a list the finger may be about to scroll it: the slider follows once that is clear, or on a tap
                            val waits = slider && ios == null && scs.any { scroll.range(it).y > 0.5f }
                            if (slider && !waits) sliderTo(down.position, glide = true)
                            val longAt = down.uptimeMillis + viewConfiguration.longPressTimeoutMillis
                            // A swipe in from the left edge goes back, like on a phone
                            val edgeStart = down.type == PointerType.Touch && down.position.x < 24f * dens.density
                            val canGoBack = stack.size > 1 || overlays.any { !it.closing }
                            val tracker = VelocityTracker().also { it.addPointerInputChange(down) }
                            var long = false
                            var moved = false
                            var scrolling = false
                            var cancelled = true
                            var last = down.position
                            var lastTime = down.uptimeMillis
                            var iosItem: String? = ios?.let { iosItemAt(listS, it, w0)?.id }
                            var iosRow = ios?.let { t -> if (t.kind == IosKind.PICKER) t.start.roundToInt() else iosLensIndex(listS, t, t.start)?.first } ?: 0
                            /** On an iOS button only a move along a way the page can scroll scrolls it (a sideways drag keeps the press). */
                            fun iosScrollsAlong(d: Offset): Boolean {
                                val vertical = abs(d.y) >= abs(d.x)
                                return scs.any { sc ->
                                    val r = scroll.range(sc)
                                    if (vertical) r.y > 0.5f else r.x > 0.5f
                                }
                            }
                            fun iosMove(pScreen: Offset) {
                                val t0 = iosT?.takeIf { it.serial == ios?.serial } ?: return
                                val w = toWorld(pScreen)
                                val vv = tracker.calculateVelocity()
                                val vel = Offset(vv.x, vv.y) / pl.s
                                val d = w - w0
                                val cur = seenNow()
                                val root = cur.firstOrNull { it.id == t0.root }
                                scope.launch { iosSpeed.animateTo(vel.x.coerceIn(-4000f, 4000f), spring(dampingRatio = 0.5f, stiffness = 240f)) }
                                when (t0.kind) {
                                    IosKind.GLASS, IosKind.DIM, IosKind.HIGHLIGHT, IosKind.STEPPER, IosKind.NONE -> {
                                        // Like UIKit: the press holds while the finger stays near the part, and comes back when it returns
                                        val part = cur.firstOrNull { it.id == (t0.target ?: t0.root) }
                                        val inside = part == null || part.rect().inflate(70f).contains(w)
                                        // Glass stays lifted under the finger however far it goes (iOS 26); rows and plain buttons let go past 70 pt
                                        if (inside != t0.inside && t0.kind != IosKind.GLASS) {
                                            if (!inside) repeatJob?.cancel()
                                            scope.launch { iosPress.animateTo(if (inside) 1f else 0f, spring(dampingRatio = if (inside) 0.55f else 1f, stiffness = 500f)) }
                                        }
                                        iosT = t0.copy(at = w, vel = vel, inside = inside)
                                        // How far the finger has gone: the glass leans and stretches after it (damped in the look)
                                        if (t0.kind == IosKind.GLASS && part != null) scope.launch { iosPull.snapTo(d) }
                                    }
                                    IosKind.SWITCH -> {
                                        iosT = t0.copy(at = w, vel = vel)
                                        val knob = cur.firstOrNull { it.id == t0.target }
                                        if (moved && root != null && knob != null) {
                                            val travel = (root.w - (root.h - knob.h) - knob.w).coerceAtLeast(1f)
                                            val f0 = clampRubber(t0.start + d.x / travel, 0f, 1f, 0.12f)
                                            scope.launch { iosPos.snapTo(f0) }
                                        }
                                    }
                                    IosKind.SLIDER -> iosT = t0.copy(at = w, vel = vel)
                                    IosKind.LENS -> {
                                        iosT = t0.copy(at = w, vel = vel)
                                        scope.launch { iosPos.animateTo(w.x, spring(dampingRatio = 1f, stiffness = 1000f)) }
                                        val i = iosLensIndex(cur, t0, w.x)?.first
                                        if (i != null && i != iosRow) { iosRow = i; Haptics.play(Haptic.TICK) }
                                    }
                                    IosKind.SHEET -> {
                                        iosT = t0.copy(at = w, vel = vel)
                                        scope.launch { iosPull.snapTo(Offset(0f, if (d.y > 0f) d.y else rubber(d.y, 36f))) }
                                    }
                                    IosKind.BANNER -> {
                                        iosT = t0.copy(at = w, vel = vel)
                                        scope.launch { iosPull.snapTo(Offset(0f, if (d.y < 0f) d.y else rubber(d.y, 28f))) }
                                    }
                                    IosKind.PICKER -> {
                                        iosT = t0.copy(at = w, vel = vel)
                                        if (root == null) return
                                        val p = d.y / wheelOf(root, t0).rowH
                                        scope.launch { iosPos.snapTo(p) }
                                        val r = (t0.start - p).roundToInt()
                                        if (r != iosRow) { iosRow = r; Haptics.play(Haptic.TICK) }
                                    }
                                    IosKind.PAGES -> {
                                        iosT = t0.copy(at = w, vel = vel)
                                        if (!moved || root == null) return
                                        val pp = iosProps(root)
                                        val n = (pp["count"]?.toFloatOrNull()?.roundToInt() ?: 5).coerceIn(2, 10)
                                        val i = (((w.x - root.x) / root.w.coerceAtLeast(1f)) * n).toInt().coerceIn(0, n - 1) + 1
                                        if ((pp["selected"]?.toFloatOrNull()?.roundToInt() ?: 1) != i) {
                                            Haptics.play(Haptic.TICK)
                                            change(nodes.withComponentProps(root.id, pp + ("selected" to "$i"), ::fit))
                                        }
                                    }
                                    IosKind.SCRUB, IosKind.KEY -> {
                                        iosT = t0.copy(at = w, vel = vel)
                                        val it2 = iosItemAt(cur, t0, w)?.id
                                        if (it2 != iosItem) { iosItem = it2; if (it2 != null) Haptics.play(Haptic.TICK) }
                                    }
                                }
                            }
                            /** The finger lifted: true when the iOS part did everything itself (no tap to run). */
                            fun iosRelease(t: IosTouch, wUp: Offset, vel: Offset): Boolean {
                                val s = t.serial
                                scope.launch { iosSpeed.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 220f)) }
                                val cur = seenNow()
                                val root = cur.firstOrNull { it.id == t.root }
                                fun hide(id: String) { compFrom = null; nodes = nodes.map { if (it.id == id) it.copy(visible = false) else it } }
                                when (t.kind) {
                                    IosKind.SWITCH -> {
                                        if (root == null) { iosSettle(s); return true }
                                        val pp = iosProps(root)
                                        val was = pp["on"] == "true"
                                        // Dragged: where the knob was let go (a flick counts); tapped: flips
                                        val on = if (moved) iosPos.value + vel.x * 0.0012f > 0.5f else !was
                                        if (on != was) {
                                            Haptics.play(Haptic.CLICK)
                                            compFrom = null
                                            nodes = nodes.withComponentProps(root.id, pp + ("on" to on.toString()), ::fit)
                                        }
                                        iosSettle(
                                            s, { iosPress.animateTo(0f, spring(dampingRatio = 1f, stiffness = 1000f)) },
                                            { iosPos.animateTo(if (on) 1f else 0f, spring(dampingRatio = 0.68f, stiffness = 420f)) },
                                            { iosSX.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 250f)) }, { iosSY.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 250f)) },
                                        )
                                        if (!moved) reactor(ProtoTrigger.TAP)?.let { (n, r) -> perform(r, n.id) }
                                        return true
                                    }
                                    IosKind.SLIDER -> {
                                        iosSettle(
                                            s, { iosPress.animateTo(0f, spring(dampingRatio = 1f, stiffness = 1000f)) },
                                            { iosSX.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 250f)) }, { iosSY.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 250f)) },
                                        )
                                        return true
                                    }
                                    IosKind.LENS -> {
                                        // Snaps to the item it's over (a flick carries it a little further)
                                        // The tab under the finger where it lifted (a flick carries it a little further)
                                        val (i, cx) = iosLensIndex(cur, t, wUp.x + if (moved) vel.x * 0.04f else 0f) ?: run { iosSettle(s); return true }
                                        if (root != null) {
                                            val pp = iosProps(root)
                                            if ((pp["selected"]?.toFloatOrNull()?.roundToInt() ?: 1) != i + 1) {
                                                Haptics.play(Haptic.CLICK)
                                                change(nodes.withComponentProps(root.id, pp + ("selected" to "${i + 1}"), ::fit))
                                            }
                                        }
                                        // Flies to the tab still lifted, and only there settles back into the pill (Kyant0's tab bar)
                                        val swell = if (t.key == "ios-tabbar") 78f / 56f else 1.3f
                                        scope.launch {
                                            val lift = launch {
                                                launch { iosPress.animateTo(1f, spring(dampingRatio = 1f, stiffness = 1000f)) }
                                                launch { iosSX.animateTo(swell, spring(dampingRatio = 0.6f, stiffness = 250f)) }
                                                launch { iosSY.animateTo(swell, spring(dampingRatio = 0.7f, stiffness = 250f)) }
                                            }
                                            iosPos.animateTo(cx, spring(dampingRatio = 1f, stiffness = 1000f))
                                            lift.cancel()
                                            iosSettle(
                                                s, { iosPress.animateTo(0f, spring(dampingRatio = 1f, stiffness = 1000f)) },
                                                { iosSX.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 250f)) }, { iosSY.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 250f)) },
                                            )
                                        }
                                        if (!moved) reactor(ProtoTrigger.TAP)?.let { (n, r) -> perform(r, n.id) }
                                        return true
                                    }
                                    IosKind.SHEET, IosKind.BANNER -> {
                                        val sheet = t.kind == IosKind.SHEET
                                        val off = iosPull.value.y
                                        val away = root != null && moved && if (sheet) off > root.h * 0.28f || vel.y > 900f else off < -24f || vel.y < -500f
                                        if (away && root != null) {
                                            Haptics.play(Haptic.TICK)
                                            scope.launch {
                                                iosPull.animateTo(Offset(0f, if (sheet) root.h + 80f else -(root.h + 240f)), tween(240, easing = LinearEasing))
                                                if (iosT?.serial == s) { hide(t.root); iosT = null; iosPull.snapTo(Offset.Zero) }
                                            }
                                        } else iosSettle(s, { iosPull.animateTo(Offset.Zero, spring(dampingRatio = 0.75f, stiffness = 380f)) })
                                        return moved
                                    }
                                    IosKind.PICKER -> {
                                        if (root == null || !moved) { scope.launch { iosPos.snapTo(0f) }; if (iosT?.serial == s) iosT = null; return root == null }
                                        val wheel = wheelOf(root, t)
                                        val n = wheel.count
                                        val rowH = wheel.rowH
                                        // Spins on with the flick, slows down and settles on a row
                                        val proj = iosPos.value + vel.y / rowH * 0.22f
                                        val row = (t.start - proj).roundToInt().coerceIn(0, n - 1)
                                        scope.launch {
                                            iosPos.animateTo(t.start - row, spring(dampingRatio = 1f, stiffness = 140f), initialVelocity = vel.y / rowH)
                                            if (iosT?.serial == s) {
                                                val r0 = nodes.firstOrNull { it.id == t.root }
                                                if (r0 != null) { compFrom = null; nodes = nodes.withComponentProps(t.root, iosProps(r0) + wheel.set(row), ::fit) }
                                                iosT = null
                                                iosPos.snapTo(0f)
                                            }
                                        }
                                        return true
                                    }
                                    IosKind.PAGES -> {
                                        iosSettle(s, { iosPress.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 400f)) })
                                        return moved
                                    }
                                    IosKind.SCRUB -> {
                                        iosSettle(s, { iosPress.animateTo(0f, tween(180)) })
                                        if (!moved) return false
                                        // Slid onto an item and let go there: it's chosen
                                        val item = iosItemAt(cur, t, wUp)
                                        if (item != null && root != null) {
                                            Haptics.play(Haptic.CLICK)
                                            val out = tapComponent(cur, PlayHit(root, item, null, emptyList()), wUp, ::fit)
                                            if (out.nodes !== cur) change(put(out.nodes))
                                        }
                                        return true
                                    }
                                    IosKind.KEY -> {
                                        val key = iosItemAt(cur, t, wUp)
                                        scope.launch { iosPress.snapTo(0f); if (iosT?.serial == s) iosT = null }
                                        if (key != null) {
                                            Haptics.play(Haptic.TICK)
                                            if (editing != null) {
                                                when (key.name) {
                                                    "Delete" -> typed = typed.dropLast(1)
                                                    "Return" -> stopEditing()
                                                    else -> iosKeyText(cur, key)?.let { typed += it }
                                                }
                                                caretOn = true
                                            }
                                        }
                                        return true
                                    }
                                    IosKind.GLASS -> {
                                        // Even a quick tap gets the whole bounce
                                        iosSettle(s, {
                                            if (iosPress.value < 0.6f) iosPress.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 900f))
                                            iosPress.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 300f))
                                        }, { iosPull.animateTo(Offset.Zero, spring(dampingRatio = 0.5f, stiffness = 300f)) })
                                        return false
                                    }
                                    IosKind.HIGHLIGHT, IosKind.DIM, IosKind.STEPPER -> {
                                        if (isOneUi(t.key)) iosSettle(s, {
                                            // One UI rebounds: even a quick tap sinks all the way, then springs back past its place
                                            if (iosPress.value < 0.85f) iosPress.animateTo(1f, spring(dampingRatio = 1f, stiffness = 2600f))
                                            iosPress.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 380f))
                                        })
                                        // A row fades back the way a table cell does
                                        else iosSettle(s, { iosPress.animateTo(0f, tween(if (t.kind == IosKind.HIGHLIGHT) 320 else 200)) })
                                        return false
                                    }
                                    IosKind.NONE -> { iosSettle(s, { iosPress.snapTo(0f) }); return false }
                                }
                                @Suppress("UNREACHABLE_CODE")
                                return false
                            }
                            var taken = false
                            try {
                                while (true) {
                                    // A finger held still sends nothing: wait for the long press with a timeout
                                    val ev = if (longR != null && !long && !moved) withTimeoutOrNull((longAt - lastTime).coerceAtLeast(1L)) { awaitPointerEvent() } else awaitPointerEvent()
                                    if (ev == null) {
                                        long = true
                                        longR?.let { (n, r) -> Haptics.play(Haptic.LONG_PRESS); perform(r, n.id) }
                                        continue
                                    }
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    lastTime = ch.uptimeMillis
                                    tracker.addPointerInputChange(ch)
                                    val gone = ch.position - down.position
                                    if (!moved && gone.getDistance() > viewConfiguration.touchSlop) {
                                        moved = true
                                        if (waits && abs(gone.y) > abs(gone.x)) slider = false
                                        if (!slider && !iosOwns && dragR != null) {
                                            // On drag: the interaction runs as soon as the finger moves
                                            Haptics.play(Haptic.TICK)
                                            perform(dragR.second, dragR.first.id)
                                        }
                                    }
                                    // Asked again on every move until something scrolls: a finger that sets out a little sideways
                                    // and then goes up scrolls all the same. Only a swipe inwards from the edge is left to Back
                                    if (moved && !scrolling && ch.pressed && !slider && !iosOwns && dragR == null && scs.isNotEmpty() &&
                                        !(edgeStart && canGoBack && gone.x > abs(gone.y)) && (ios == null || iosScrollsAlong(gone)) && scroll.begin(scs, -gone / pl.s)
                                    ) {
                                        scrolling = true
                                        release()
                                        // Scrolling takes the finger from an iOS button
                                        if (ios != null) {
                                            repeatJob?.cancel()
                                            iosT = iosT?.takeIf { it.serial == ios.serial }?.copy(inside = false)
                                            iosSettle(ios.serial, { iosPress.animateTo(0f, spring(dampingRatio = 1f, stiffness = 600f)) }, { iosPull.animateTo(Offset.Zero, spring(dampingRatio = 0.6f, stiffness = 400f)) })
                                        }
                                    }
                                    if (slider && ch.pressed && moved) { sliderTo(ch.position, glide = false); ch.consume() }
                                    if (ios != null && !scrolling && ch.pressed) { iosMove(ch.position); if (iosOwns) ch.consume() }
                                    if (scrolling && ch.pressed) {
                                        scroll.drag((last - ch.position) / pl.s)
                                        ch.consume()
                                    }
                                    last = ch.position
                                    if (!long && !moved && ch.uptimeMillis >= longAt) {
                                        long = true
                                        longR?.let { (n, r) -> Haptics.play(Haptic.LONG_PRESS); perform(r, n.id) }
                                    }
                                    // (a finger the system took for "back" has not tapped anything)
                                    if (ch.taken) taken = true
                                    if (!ch.pressed) break
                                }
                                cancelled = taken
                            } finally {
                                // Always, even if the gesture is cut short
                                release()
                                if (scrolling) {
                                    val v = tracker.calculateVelocity()
                                    scroll.release(if (cancelled) Offset.Zero else Offset(-v.x, -v.y) / pl.s)
                                }
                                repeatJob?.cancel()
                                if (cancelled && ios != null) iosSettle(
                                    ios.serial, { iosPress.animateTo(0f, spring(dampingRatio = 1f, stiffness = 500f)) }, { iosPull.animateTo(Offset.Zero, spring(dampingRatio = 0.7f, stiffness = 400f)) },
                                    { iosSX.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 250f)) }, { iosSY.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 250f)) },
                                )
                            }
                            whilePress?.let { undo(it) }
                            if (waits && slider && !moved && !cancelled) sliderTo(down.position, glide = true)
                            if (edgeStart && !cancelled && !scrolling) {
                                val d = last - down.position
                                if (d.x > 80f * dens.density && abs(d.y) < d.x * 0.7f && (stack.size > 1 || overlays.any { !it.closing })) {
                                    Haptics.play(Haptic.CLICK)
                                    back()
                                    return@awaitEachGesture
                                }
                            }
                            if (cancelled) return@awaitEachGesture
                            reactor(ProtoTrigger.TOUCH_UP)?.let { (n, r) -> perform(r, n.id) }
                            var iosTap = false
                            if (ios != null) {
                                val wUp = toWorld(last)
                                val vv = tracker.calculateVelocity()
                                val inside = iosT?.takeIf { it.serial == ios.serial }?.inside ?: true
                                iosT = iosT?.takeIf { it.serial == ios.serial }?.copy(at = wUp, finger = false) ?: iosT
                                if (iosRelease(ios, wUp, Offset(vv.x, vv.y) / pl.s)) return@awaitEachGesture
                                iosTap = !scrolling && !long && !iosRepeated && inside && (ios.kind.tapsInside || !moved)
                                if (!iosTap) return@awaitEachGesture
                            }
                            if (long || (moved && !iosTap)) return@awaitEachGesture
                            val tapR = reactor(ProtoTrigger.TAP)
                            val film = if (tapR == null) chain.firstOrNull { it.video?.on == true } else null
                            if (film != null && (hit == null || hit.unit.id == film.id) && videos.tapped(film.id)) { stopEditing(); Haptics.play(Haptic.CLICK); return@awaitEachGesture }
                            // A timeline that waits for a tap: of the component that was tapped, else of the screen
                            val timer = if (tapR == null) chain.firstOrNull { it.timeline?.start == app.maket.model.MotionStart.TAP } else null
                            if (timer != null && (hit == null || hit.unit.id == timer.id || timer.parentId != null)) { stopEditing(); Haptics.play(Haptic.CLICK); timelines.act(ProtoAction.MOTION_TOGGLE, timer.id); return@awaitEachGesture }
                            if (hit == null) {
                                stopEditing()
                                if (tapR != null) { Haptics.play(Haptic.CLICK); perform(tapR.second, tapR.first.id) }
                                // iOS: a tap on the status bar takes the list back to its top
                                else if (whilePress == null && longR == null && pageAt.y - f.y < 44f && edgeNow.value(f) == ScrollEdge.IOS && scroll.toTop(f.id)) Haptics.play(Haptic.TICK)
                                else if (whilePress == null && longR == null) {
                                    // Like Figma: a tap on nothing shows what can be tapped
                                    scope.launch { flash.snapTo(1f); delay(350); flash.animateTo(0f, tween(450)) }
                                }
                                return@awaitEachGesture
                            }
                            Haptics.play(Haptic.CLICK)
                            changeFocus = w0
                            motion = motionOf(hit.root)
                            val out0 = tapComponent(listS, hit, w0, ::fit)
                            // "Changes on tap" off: the component stays as designed (fields still take typing, back still works)
                            val out = if (motion.select) out0 else TapOutcome(listS, edit = out0.edit, back = out0.back, consumed = out0.consumed)
                            if (out.nodes !== listS) change(put(out.nodes, early = true))
                            // A field's ✕ cleared it while typing: start over from empty
                            if (out.edit != null && out.edit == editing && out.nodes.firstOrNull { it.id == out.edit }?.libProps?.get("value").isNullOrEmpty()) typed = ""
                            out.edit?.let { startEditing(it) } ?: stopEditing()
                            if (out.back) back()
                            // The tapped part's own interaction always runs. One on a layer above it does — for a
                            // component pressed as a whole always, for a container (a navigation bar, tabs) only when
                            // the tap didn't just pick something inside it.
                            if (tapR != null) {
                                val ui = chain.indexOfFirst { it.id == hit.unit.id }
                                val ri = chain.indexOfFirst { it.id == tapR.first.id }
                                val own = ui < 0 || ri <= ui
                                val whole = hit.root == null || hit.unit.id == hit.root.id
                                if (own || whole || !out.consumed) perform(tapR.second, tapR.first.id)
                            }
                        }
                    },
            ) {
                val (base, ph) = shown()
                val tree = buildTree(base)
                val sq0 = ph?.takeIf { motionOf(it.root).press }?.let { squishOf(base, it) }
                val depthK = ph?.let { motionOf(it.root).depth } ?: 1f
                val sq = sq0?.let { (id, k) -> id to (1f - (1f - k) * depthK * pressProg.value) }
                val allScales = if (sq != null && sq.second != 1f) blendScales + sq else blendScales.toMap()
                val env = RenderEnv(measurer, state.document.images, state.imageCache, scales = allScales, pages = state.document.pages, videos = videos, stretches = scroll.stretches, live = true)
                val plain = RenderEnv(measurer, state.document.images, state.imageCache, pages = state.document.pages, videos = videos, stretches = scroll.stretches, live = true)

                // Feedback on a screen: hover and press state layers, ripple, the hotspot flash
                fun feedback(f: Node, pl: Placement) {
                    withTransform({ translate(pl.ox, pl.oy); scale(pl.s, pl.s, Offset.Zero); translate(-f.x, -f.y) }) {
                        fun layer(h: PlayHit, alpha: Float, ripple: Boolean, plane: TurnedPlane?) {
                            val press = if (ph != null && h.unit.id == ph.unit.id) sq else null
                            val turned = plane?.ids?.mapNotNull { id -> base.firstOrNull { it.id == id } }.orEmpty()
                            // A turned component shrinks as it is seen, so the layer on its face shrinks with the whole picture
                            val whole = press != null && turned.any { it.id == press.first }
                            // (a part as wide as the rounded body itself lies where the body is widest)
                            val sunk = turned.lastOrNull()?.takeIf { it.bevel > 0.25f && it.depth > 0f && (h.unit.w * h.unit.h > it.w * it.h * 0.9f || state.imageCache.solids.body(it.id)?.parts?.any { p -> p.id == h.unit.id } == true) }?.let { min(it.bevel, min(it.depth / 2f, min(h.unit.w, h.unit.h) * 0.36f)) } ?: 0f
                            onTurned(turned, press?.takeIf { whole }, sunk) {
                                drawStateLayer(base, h, alpha, press?.takeIf { !whole }, ripple = if (ripple) rippleAt else null, rippleGrow = rippleGrow.value, rippleAlpha = rippleAlpha.value)
                            }
                        }
                        val hoverPlane = if (hoverFrame == f.id) hoverAt?.let { turnedAt(base, f.id, it) } else null
                        val hh = if (hoverFrame == f.id) hoverAt?.let { playHit(hoverPlane?.flat(base) ?: base, f.id, hoverPlane?.at ?: it) } else null
                        // M3 state layers: pressed 10 %, hovered 8 % of the content colour (off when the component says so)
                        if (ph != null && pressFrame == f.id && motionOf(ph.root).ripple && (rippleAlpha.value > 0.01f || pressProg.value > 0.01f)) layer(ph, 0.10f * pressProg.value.coerceIn(0f, 1f), ripple = true, plane = pressPlane)
                        else if (hh != null && motionOf(hh.root).ripple) layer(hh, 0.08f, ripple = false, plane = hoverPlane)
                        val fl = max(flash.value, if (showHotspots) 1f else 0f)
                        if (fl > 0.01f) {
                            val ids = base.descendantIds(f.id)
                            val byId = base.associateBy { it.id }
                            base.filter { it.id in ids && it.visible && it.isHotspot() && it.parentId?.let { p -> byId[p]?.libKey } == null }.forEach { h ->
                                val turned = generateSequence(h) { x -> x.parentId?.let { byId[it] } }.filter { it.has3d() }.toList().asReversed()
                                onTurned(turned, null) {
                                val o = h.outlineCached()
                                drawPath(o, Color(0xFF6750A4).copy(alpha = 0.14f * fl))
                                drawPath(o, Color(0xFF6750A4).copy(alpha = fl), style = Stroke(2f / pl.s))
                                }
                            }
                        }
                    }
                }

                val tr0 = trans
                val baseNow = base.firstOrNull { it.id == cur() } ?: return@Canvas
                val basePl = placement(baseNow, size)
                val bRect = Rect(basePl.ox, basePl.oy, basePl.ox + basePl.vw * basePl.s, basePl.oy + basePl.vh * basePl.s)
                // The device around the screen: body, then everything clipped to its rounded screen
                // Points of the device → where its screen is here (the shown part of a page may be a little off its height)
                val onDevice: androidx.compose.ui.graphics.drawscope.DrawTransform.() -> Unit = {
                    translate(bRect.left, bRect.top)
                    if (device != null) scale(bRect.width / device.w, bRect.height / device.h, Offset.Zero)
                }
                if (device != null) withTransform(onDevice) { drawDevice(device, MockFinish.GRAPHITE, hole = false, cuts = false, stand = false) }
                val screenClip = if (device != null) device.screenPath().apply {
                    transform(androidx.compose.ui.graphics.Matrix().apply { translate(bRect.left, bRect.top); scale(bRect.width / device.w, bRect.height / device.h) })
                } else null
                fun inScreen(block: DrawScope.() -> Unit) {
                    if (screenClip != null) clipPath(screenClip) { block() } else block()
                }
                inScreen {
                // What is scrolled out of the screen isn't painted (a little room: shadows, and glass that looks around itself)
                fun seen(f: Node, pl: Placement): Rect? = if (f.rotation != 0f || device == null && !f.clip || ph != null && sq != null && sq.first == f.id) null else Rect(f.x, f.y, f.x + pl.vw, f.y + (if (pl.vh > 0f) pl.vh else f.h)).inflate(120f)
                if (tr0 == null) {
                    env.view = seen(baseNow, basePl)
                    drawFrame(baseNow, tree, env, basePl)
                    feedback(baseNow, basePl)
                } else {
                    val t = tr0.r.ease(tProg.value)
                    val from = base.firstOrNull { it.id == tr0.from } ?: return@inScreen
                    val to = base.firstOrNull { it.id == tr0.to } ?: return@inScreen
                    val pf = placement(from, size)
                    val pt = placement(to, size)
                    // Screens move inside the device's window (the larger of the two), like Figma's prototype view
                    val win = Rect(min(pf.ox, pt.ox), min(pf.oy, pt.oy), max(pf.ox + pf.vw * pf.s, pt.ox + pt.vw * pt.s), max(pf.oy + pf.vh * pf.s, pt.oy + pt.vh * pt.s))
                    val anchor: (Node) -> String? = { n -> if (n.id == to.id) "frame" else null }
                    if (tr0.anim == ProtoAnim.SMART) {
                        // Layers with the same name glide from where they were to where they are
                        val fromIds = setOf(from.id) + base.descendantIds(from.id)
                        val toIds = setOf(to.id) + base.descendantIds(to.id)
                        val fromList = base.filter { it.id in fromIds }.map { if (it.id == from.id) it.copy(id = to.id) else if (it.parentId == from.id) it.copy(parentId = to.id) else it }
                        val toList = base.filter { it.id in toIds }
                        val mid = blend(fromList, toList, t, keysOf(fromList, anchor), keysOf(toList, anchor), shift = Offset(to.x - from.x, to.y - from.y))
                        val te = t.coerceIn(0f, 1f)
                        val midFrame = to.copy(fills = lerpFills(from.fills, to.fills, te), w = lerp(from.w, to.w, t), h = lerp(from.h, to.h, t))
                        val list = mid.map { if (it.id == to.id) midFrame else it }
                        clipRect(win.left, win.top, win.right, win.bottom) {
                            drawFrame(midFrame, buildTree(list), plain, Placement(lerp(pf.s, pt.s, t), lerp(pf.ox, pt.ox, t), lerp(pf.oy, pt.oy, t)))
                        }
                    } else {
                        // "Smart animate matching layers": what both screens share (a top bar, a navigation bar)
                        // glides on its own while the rest moves with the screen
                        fun kidsKeys(f: Node): Map<String, String> {
                            val kids = base.filter { it.parentId == f.id && it.visible }
                            return kids.associate { k -> k.id to (k.name + "#" + kids.filter { it.name == k.name }.indexOf(k)) }
                        }
                        val fk = if (tr0.r.smartMatch) kidsKeys(from) else emptyMap()
                        val tk = if (tr0.r.smartMatch) kidsKeys(to) else emptyMap()
                        val shared = fk.values.toSet() intersect tk.values.toSet()
                        val sharedIds = fk.filterValues { it in shared }.keys + tk.filterValues { it in shared }.keys
                        val treeT = if (sharedIds.isEmpty()) tree else buildTree(base.map { if (it.id in sharedIds) it.copy(visible = false) else it })
                        val ps = posesOf(tr0.anim, tr0.dir, t, win.width, win.height, back = tr0.back)
                        clipRect(win.left, win.top, win.right, win.bottom) {
                            fun drawTo() = drawFrame(to, treeT, plain, pt, dx = ps.to.dx, dy = ps.to.dy, scale = ps.to.scale, alpha = ps.to.alpha.coerceIn(0f, 1f), pivot = win.center)
                            if (!ps.toOnTop) drawTo()
                            ps.from?.let { p -> drawFrame(from, treeT, plain, pf, dx = p.dx, dy = p.dy, scale = p.scale, alpha = p.alpha.coerceIn(0f, 1f), pivot = win.center) }
                            if (ps.toOnTop) drawTo()
                            if (sharedIds.isNotEmpty()) {
                                val fromKeep = fk.filterValues { it in shared }.keys
                                val toKeep = tk.filterValues { it in shared }.keys
                                fun under(ids: Set<String>) = ids + ids.flatMap { base.descendantIds(it) }
                                val fIds = under(fromKeep)
                                val tIds = under(toKeep)
                                val carrier = to.copy(fills = emptyList(), strokes = emptyList(), effects = emptyList(), shadow = null)
                                val fromList = listOf(carrier) + base.filter { it.id in fIds }.map { if (it.parentId == from.id) it.copy(parentId = to.id) else it }
                                val toList = listOf(carrier) + base.filter { it.id in tIds }
                                val mid = blend(fromList, toList, t, keysOf(fromList, anchor), keysOf(toList, anchor), shift = Offset(to.x - from.x, to.y - from.y))
                                drawFrame(carrier, buildTree(mid), plain, Placement(lerp(pf.s, pt.s, t), lerp(pf.ox, pt.ox, t), lerp(pf.oy, pt.oy, t)))
                            }
                        }
                    }
                }

                // Overlays over the screen, each with the background behind it
                overlays.forEach { o ->
                    val of = base.firstOrNull { it.id == o.frame } ?: return@forEach
                    val opl = overlayPlacement(basePl, baseNow, of, o.settings)
                    val t = o.via.ease(o.prog.value)
                    val te = t.coerceIn(0f, 1f)
                    clipRect(bRect.left, bRect.top, bRect.right, bRect.bottom) {
                        if (o.settings.background != 0L) {
                            val c = Color(o.settings.background)
                            drawRect(c.copy(alpha = c.alpha * te), bRect.topLeft, bRect.size)
                        }
                        val oRect = Rect(opl.ox, opl.oy, opl.ox + of.w * opl.s, opl.oy + of.h * opl.s)
                        var anim = o.via.anim
                        var dir = o.via.dir
                        if (anim == ProtoAnim.MOVE_OUT || anim == ProtoAnim.SLIDE_OUT) { anim = ProtoAnim.MOVE_IN; dir = dir.opposite() }
                        val k = 1f - t
                        val pose = when (anim) {
                            ProtoAnim.INSTANT -> Pose()
                            ProtoAnim.DISSOLVE, ProtoAnim.SMART -> Pose(alpha = te)
                            ProtoAnim.SCALE -> Pose(alpha = te, scale = 0.9f + 0.1f * t)
                            // Move in / Push / Slide in: from just outside the screen's edge
                            else -> when (dir) {
                                ProtoDir.LEFT -> Pose(dx = (bRect.right - oRect.left) * k)
                                ProtoDir.RIGHT -> Pose(dx = -(oRect.right - bRect.left) * k)
                                ProtoDir.UP -> Pose(dy = (bRect.bottom - oRect.top) * k)
                                ProtoDir.DOWN -> Pose(dy = -(oRect.bottom - bRect.top) * k)
                            }
                        }
                        env.view = if (of.clip && of.rotation == 0f) of.rect().inflate(120f) else null
                        drawFrame(of, tree, env, opl, dx = pose.dx, dy = pose.dy, scale = pose.scale, alpha = pose.alpha.coerceIn(0f, 1f), pivot = oRect.center)
                        if (!o.closing && tr0 == null) feedback(of, opl)
                    }
                }
                }
                // The camera lies over everything the screen shows
                if (device != null) withTransform(onDevice) { drawCuts(device) }
            }
        }

        // Typing: an invisible field takes the keys, the layer shows them
        editing?.let { id ->
            val focus = remember(id) { FocusRequester() }
            LaunchedEffect(id) { runCatching { focus.requestFocus() } }
            BasicTextField(
                value = typed,
                onValueChange = { v -> typed = v; caretOn = true },
                singleLine = true,
                textStyle = TextStyle(color = Color.Transparent),
                cursorBrush = SolidColor(Color.Transparent),
                modifier = Modifier.size(1.dp).offset((-100).dp, (-100).dp).focusRequester(focus)
                    .onKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.Escape)) {
                            stopEditing(); runCatching { fr.requestFocus() }; true
                        } else false
                    },
            )
        }

        // Recording: a red chip at the top (tap to stop); then where the GIF went, with Share
        androidx.compose.animation.AnimatedVisibility(
            recording, Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 8.dp),
            enter = fadeIn() + scaleIn(initialScale = 0.8f), exit = fadeOut() + scaleOut(targetScale = 0.8f),
        ) {
            Surface(onClick = { toggleRecording() }, shape = CircleShape, color = MaterialTheme.colorScheme.errorContainer, shadowElevation = 4.dp) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        tr("Recording", "Запись") + " · 0:" + recSeconds.toString().padStart(2, '0') + " · " + tr("tap to stop", "нажмите, чтобы остановить"),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
        val saved = app.maket.ui.components.lingering(recSaved)
        androidx.compose.animation.AnimatedVisibility(
            recSaved != null, Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 8.dp, start = 16.dp, end = 16.dp),
            enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f),
        ) {
            if (saved != null) Surface(shape = app.maket.ui.theme.rounded(24.dp, 4.dp), color = MaterialTheme.colorScheme.inverseSurface, shadowElevation = 6.dp) {
                Row(Modifier.padding(start = 18.dp, end = 6.dp).height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(saved.first, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.inverseOnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    androidx.compose.material3.TextButton(onClick = {
                        val base = state.document.name.filter { it.isLetterOrDigit() || it == ' ' || it == '_' || it == '-' }.trim().ifEmpty { "Noderaft" }
                        app.maket.platform.shareFile("$base prototype.gif", saved.second, "image/gif")
                    }) { Text(tr("Share", "Поделиться"), color = MaterialTheme.colorScheme.inversePrimary) }
                    IconButton(onClick = { recSaved = null }) { Icon(Icons.Outlined.Close, tr("Close", "Закрыть"), tint = MaterialTheme.colorScheme.inverseOnSurface) }
                }
            }
        }

        val canBack = stack.size > 1 || overlays.any { !it.closing }
        PlayControls(
            frames = frames, current = current, name = nodes.firstOrNull { it.id == current }?.name.orEmpty(),
            canBack = canBack, showHotspots = showHotspots, framesMenu = framesMenu,
            flows = flows, onFlow = { f -> restart(f.frameId) },
            onFramesMenu = { framesMenu = it }, onClose = onClose, onPrev = { if (canBack) back() else step(-1) },
            onPick = { id -> if (id != cur()) navigate(id, PickNav) },
            onNext = { step(1) }, onHotspots = { showHotspots = !showHotspots }, onRestart = { restart() },
            recording = recording, onRecord = { toggleRecording() },
            device = state.page.protoDevice, onDevice = { id -> state.updatePage("protoDevice") { it.copy(protoDevice = id) } },
            modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { barPx = it.height.toFloat() },
        )
    }
}

/**
 * The floating controls of Play mode, an M3 Expressive floating toolbar at the bottom (where the thumb
 * is): stop, previous (or back), the frame you're on (tap for every frame), next, "show what can be
 * pressed" and restart. On a narrow screen the last two fold into a ⋮ menu so nothing gets squeezed.
 */
@Composable
private fun PlayControls(
    frames: List<Node>, current: String?, name: String, canBack: Boolean, showHotspots: Boolean, framesMenu: Boolean,
    flows: List<app.maket.model.Flow>, onFlow: (app.maket.model.Flow) -> Unit,
    onFramesMenu: (Boolean) -> Unit, onClose: () -> Unit, onPrev: () -> Unit, onPick: (String) -> Unit,
    onNext: () -> Unit, onHotspots: () -> Unit, onRestart: () -> Unit,
    recording: Boolean = false, onRecord: () -> Unit = {},
    device: String = "", onDevice: (String) -> Unit = {}, modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val idx = frames.indexOfFirst { it.id == current }
    val e = app.maket.ui.theme.isExpressive
    var more by remember { mutableStateOf(false) }
    // Flows first (start over from one), then every frame
    val framesMenuItems: @Composable () -> Unit = {
        // Flows first (start over from one), then every frame
        if (flows.isNotEmpty()) {
            Text(tr("Flows", "Потоки"), style = MaterialTheme.typography.labelMedium, color = colors.primary, modifier = Modifier.padding(start = 20.dp, top = 6.dp, bottom = 4.dp))
            flows.forEach { fl ->
                Row(
                    Modifier.widthIn(min = 240.dp).then(if (e) Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(12.dp)) else Modifier)
                        .clickable { onFramesMenu(false); onFlow(fl) }.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(colors.primary), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.PlayArrow, null, Modifier.size(16.dp), tint = colors.onPrimary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(fl.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().height(1.dp).background(colors.outlineVariant))
            Text(tr("Frames", "Фреймы"), style = MaterialTheme.typography.labelMedium, color = colors.primary, modifier = Modifier.padding(start = 20.dp, top = 4.dp, bottom = 4.dp))
        }
        frames.forEachIndexed { i, item ->
            val on = item.id == current
            Row(
                Modifier.widthIn(min = 240.dp).then(if (e) Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(12.dp)) else Modifier)
                    .background(if (on) colors.secondaryContainer else Color.Transparent)
                    .clickable { onFramesMenu(false); onPick(item.id) }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.width(24.dp))
                Text(item.name, style = MaterialTheme.typography.bodyMedium, color = if (on) colors.onSecondaryContainer else colors.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    val moreMenuItems: @Composable () -> Unit = {
        DropdownMenuItem(
            text = { Text(tr("Show what can be pressed", "Показать, что можно нажать")) },
            leadingIcon = { Icon(Icons.Outlined.TouchApp, null, tint = if (showHotspots) colors.primary else colors.onSurfaceVariant) },
            trailingIcon = { if (showHotspots) Icon(Icons.Outlined.Check, null, tint = colors.primary) },
            onClick = { more = false; onHotspots() },
        )
        DropdownMenuItem(
            text = { Text(tr("Restart", "Начать заново")) },
            leadingIcon = { Icon(Icons.Outlined.Replay, null) },
            onClick = { more = false; onRestart() },
        )
        DropdownMenuItem(
            text = { Text(if (recording) tr("Stop recording", "Остановить запись") else tr("Record a GIF", "Записать GIF")) },
            leadingIcon = { Icon(if (recording) Icons.Outlined.Stop else Icons.Outlined.Videocam, null, tint = if (recording) colors.error else colors.onSurfaceVariant) },
            onClick = { more = false; onRecord() },
        )
        HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = colors.outlineVariant)
        // The devices fold into one entry (it opens in place)
        var devOpen by remember { mutableStateOf(false) }
        val turn by animateFloatAsState(if (devOpen) 180f else 0f, label = "dev")
        DropdownMenuItem(
            text = {
                Column {
                    Text(tr("Device", "Устройство"))
                    Text(deviceLabel(device), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
            },
            leadingIcon = { Icon(Icons.Outlined.Smartphone, null) },
            trailingIcon = { Icon(Icons.Outlined.ExpandMore, null, Modifier.graphicsLayer { rotationZ = turn }) },
            onClick = { devOpen = !devOpen },
        )
        androidx.compose.animation.AnimatedVisibility(
            devOpen,
            // Opens downward in place (the default grows out of a corner, so it looked like it flew in from the side)
            enter = androidx.compose.animation.expandVertically(app.maket.ui.Motion.intSizeSpatial, clip = false, expandFrom = androidx.compose.ui.Alignment.Top) + androidx.compose.animation.fadeIn(app.maket.ui.Motion.effects()),
            exit = androidx.compose.animation.shrinkVertically(app.maket.ui.Motion.intSizeSmooth, clip = false, shrinkTowards = androidx.compose.ui.Alignment.Top) + androidx.compose.animation.fadeOut(app.maket.ui.Motion.fastEffects()),
        ) {
            Column { DeviceItems(device) { more = false; onDevice(it) } }
        }
    }
    if (!e) {
        // Material 3: a docked bottom app bar — stop, previous, the frame (opens the list), next, overflow
        Surface(color = colors.surfaceContainer, shadowElevation = 3.dp, modifier = modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.safeDrawing.only(androidx.compose.foundation.layout.WindowInsetsSides.Horizontal + androidx.compose.foundation.layout.WindowInsetsSides.Bottom))
                    .height(64.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Tip(tr("Stop · Esc", "Остановить · Esc")) { IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, tr("Stop", "Остановить")) } }
                Tip(if (canBack) tr("Back · ←", "Назад · ←") else tr("Previous frame · ←", "Предыдущий фрейм · ←")) {
                    IconButton(onClick = onPrev, enabled = canBack || idx > 0) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back", "Назад")) }
                }
                Box(Modifier.weight(1f)) {
                    Row(
                        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(8.dp)).clickable { onFramesMenu(true) }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(name.ifEmpty { "—" }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (frames.size > 1 && idx >= 0) Text("${idx + 1} / ${frames.size}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                        }
                        Icon(Icons.Outlined.ArrowDropDown, null, tint = colors.onSurfaceVariant)
                    }
                    DropdownMenu(framesMenu, { onFramesMenu(false) }) { framesMenuItems() }
                }
                Tip(tr("Next frame · →", "Следующий фрейм · →")) {
                    IconButton(onClick = onNext, enabled = idx < frames.size - 1) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, tr("Next", "Дальше")) }
                }
                Box {
                    IconButton(onClick = { more = true }) { Icon(Icons.Outlined.MoreVert, tr("More", "Ещё")) }
                    DropdownMenu(more, { more = false }) { moreMenuItems() }
                }
            }
        }
        return
    }
    BoxWithConstraints(modifier.fillMaxWidth().safeDrawingPadding().padding(start = 12.dp, end = 12.dp, bottom = 16.dp)) {
        val compact = maxWidth < 470.dp
        // M3 Expressive floating toolbar with FAB: the 64 dp standard toolbar (surface container, level 3) and,
        // 8 dp after it, the 56 dp FAB (16 dp corners) — here Stop
        Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = colors.surfaceContainer, shadowElevation = 6.dp, modifier = Modifier.weight(1f, fill = false)) {
                Row(Modifier.height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Tip(if (canBack) tr("Back · ←", "Назад · ←") else tr("Previous frame · ←", "Предыдущий фрейм · ←")) {
                        IconButton(onClick = onPrev, enabled = canBack || idx > 0) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back", "Назад")) }
                    }
                    Box(Modifier.weight(1f, fill = false)) {
                        Row(
                            Modifier.widthIn(min = 64.dp, max = 260.dp).height(48.dp).clip(CircleShape).background(colors.secondaryContainer)
                                .clickable { onFramesMenu(true) }.padding(start = 16.dp, end = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f, fill = false)) {
                                Text(name.ifEmpty { "—" }, style = MaterialTheme.typography.labelLarge, color = colors.onSecondaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (frames.size > 1 && idx >= 0) Text(
                                    if (compact) "${idx + 1} / ${frames.size}" else tr("Frame ${idx + 1} of ${frames.size}", "Фрейм ${idx + 1} из ${frames.size}"),
                                    style = MaterialTheme.typography.labelSmall, color = colors.onSecondaryContainer.copy(alpha = 0.72f), maxLines = 1,
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Outlined.ExpandMore, null, Modifier.size(20.dp), tint = colors.onSecondaryContainer)
                        }
                        DropdownMenu(framesMenu, { onFramesMenu(false) }) {
                            framesMenuItems()
                        }
                    }
                    Tip(tr("Next frame · →", "Следующий фрейм · →")) {
                        IconButton(onClick = onNext, enabled = idx < frames.size - 1) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, tr("Next", "Дальше")) }
                    }
                    if (compact) {
                        Box {
                            IconButton(onClick = { more = true }) { Icon(Icons.Outlined.MoreVert, tr("More", "Ещё")) }
                            DropdownMenu(more, { more = false }) {
                                moreMenuItems()
                            }
                        }
                    } else {
                        Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(24.dp).background(colors.outlineVariant))
                        Tip(tr("Show what can be pressed · H", "Показать, что можно нажать · H")) {
                            IconButton(onClick = onHotspots) {
                                Box(
                                    Modifier.size(40.dp).clip(RoundedCornerShape(androidx.compose.animation.core.animateDpAsState(if (showHotspots) 12.dp else 20.dp, app.maket.ui.Motion.fastSpatial(), label = "hs").value)).background(if (showHotspots) colors.primary else Color.Transparent),
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Outlined.TouchApp, null, tint = if (showHotspots) colors.onPrimary else colors.onSurfaceVariant) }
                            }
                        }
                        Tip(tr("Restart · R", "Заново · R")) {
                            IconButton(onClick = onRestart) { Icon(Icons.Outlined.Replay, tr("Restart", "Заново")) }
                        }
                        Box {
                            var devMenu by remember { mutableStateOf(false) }
                            Tip(tr("Device", "Устройство")) {
                                IconButton(onClick = { devMenu = true }) { Icon(Icons.Outlined.Smartphone, tr("Device", "Устройство"), tint = if (device.isNotEmpty()) colors.primary else colors.onSurfaceVariant) }
                            }
                            DropdownMenu(devMenu, { devMenu = false }) {
                                DeviceItems(device) { devMenu = false; onDevice(it) }
                            }
                        }
                        Tip(if (recording) tr("Stop recording", "Остановить запись") else tr("Record a GIF", "Записать GIF")) {
                            IconButton(onClick = onRecord) {
                                Icon(if (recording) Icons.Outlined.Stop else Icons.Outlined.Videocam, tr("Record", "Запись"), tint = if (recording) colors.error else colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Tip(tr("Stop · Esc", "Остановить · Esc")) {
                val si = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                androidx.compose.material3.FloatingActionButton(
                    onClick = onClose, containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer,
                    interactionSource = si, modifier = Modifier.pressScale(si, 0.92f),
                ) { Icon(Icons.Outlined.Close, tr("Stop", "Остановить")) }
            }
        }
    }
}

/** The chosen device as it reads in the menu. */
@Composable
internal fun deviceLabel(id: String): String = when {
    id == app.maket.model.PlayDevice.AUTO -> tr("Automatic", "Автоматически")
    else -> app.maket.model.PlayDevice.of(id)?.let { tr(it.en, it.ru) } ?: tr("No device", "Без устройства")
}

/** Devices to show the prototype in (picked right in Play mode): none, automatic, then by kind. */
@Composable
internal fun DeviceItems(current: String, onPick: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    @Composable
    fun item(id: String, label: String, sub: String? = null) {
        val on = id == current || (id.isEmpty() && current != app.maket.model.PlayDevice.AUTO && app.maket.model.PlayDevice.of(current) == null)
        DropdownMenuItem(
            text = {
                Column {
                    Text(label)
                    if (sub != null) Text(sub, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
            },
            trailingIcon = { if (on) Icon(Icons.Outlined.Check, null, tint = colors.primary) },
            onClick = { onPick(id) },
            modifier = Modifier.widthIn(min = 240.dp),
        )
    }
    @Composable
    fun header(t: String) = Text(t, style = MaterialTheme.typography.labelMedium, color = colors.primary, modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 4.dp))
    item("", tr("No device", "Без устройства"))
    item(app.maket.model.PlayDevice.AUTO, tr("Automatic", "Автоматически"), tr("Matches the frame's size", "По размеру фрейма"))
    val all = app.maket.model.PlayDevice.entries
    header(tr("Phones", "Телефоны"))
    all.filter { it.phone && it != app.maket.model.PlayDevice.WATCH }.forEach { item(it.id, tr(it.en, it.ru), "${it.w.toInt()} × ${it.h.toInt()}") }
    header(tr("Tablets", "Планшеты"))
    all.filter { !it.phone && it.w < 1100f && it.h > it.w }.forEach { item(it.id, tr(it.en, it.ru), "${it.w.toInt()} × ${it.h.toInt()}") }
    header(tr("Computers", "Компьютеры"))
    all.filter { !it.phone && it.w > it.h }.forEach { item(it.id, tr(it.en, it.ru), "${it.w.toInt()} × ${it.h.toInt()}") }
    header(tr("Watch", "Часы"))
    item(app.maket.model.PlayDevice.WATCH.id, tr(app.maket.model.PlayDevice.WATCH.en, app.maket.model.PlayDevice.WATCH.ru), "208 × 248")
}

/**
 * The M3 state layer of [hit] in world coordinates: the part's own shape tinted with its content colour
 * (a label's, an icon's), squished along with it, with the ripple spreading inside from the finger.
 */
internal fun DrawScope.drawStateLayer(
    nodes: List<Node>, hit: PlayHit, alpha: Float, squish: Pair<String, Float>?,
    ripple: Offset? = null, rippleGrow: Float = 0f, rippleAlpha: Float = 0f,
) {
    val sl = stateLayer(nodes, hit) ?: return
    val tint = Color(sl.color)
    val k = squish?.second ?: 1f
    val sp = sl.space
    // A turned or mirrored component: the layer is drawn in its upright space and turned with it
    val within = if (sp != null) sl.local else nodes
    val c = squish?.let { (id, _) -> within.firstOrNull { it.id == id }?.center() }
    val rip = if (sp != null && ripple != null) sp.pointToLocal(ripple) else ripple
    withTransform({
        if (sp != null) { rotate(sp.rot, sp.pivot); scale(if (sp.fh) -1f else 1f, if (sp.fv) -1f else 1f, sp.mirrorAt) }
        if (k != 1f && c != null) scale(k, k, c)
    }) {
        clipPath(sl.shape) {
            if (alpha > 0.001f) drawPath(sl.shape, tint.copy(alpha = alpha))
            if (rip != null && rippleAlpha > 0.01f) {
                val b = sl.shape.getBounds()
                drawCircle(tint.copy(alpha = 0.12f * rippleAlpha), radius = max(b.width, b.height) * 1.1f * rippleGrow, center = rip)
            }
        }
    }
}

/** Draws [block] on the plane of the layers [turned] in 3D (the outermost first), the way they show it; [press]: one of them shrunk as a whole. */
private fun DrawScope.onTurned(turned: List<Node>, press: Pair<String, Float>?, sunk: Float = 0f, block: DrawScope.() -> Unit) {
    if (turned.isEmpty()) return block()
    drawContext.canvas.save()
    for (n in turned) {
        if (press != null && press.first == n.id) drawContext.transform.scale(press.second, press.second, n.center())
        drawContext.canvas.concat(androidx.compose.ui.graphics.Matrix(n.matrix3dValues(n.faceZ().let { z -> if (n !== turned.last()) z else if (z == 0f) -sunk else z + sunk }).also { it[2] = 0f; it[6] = 0f; it[10] = 1f; it[14] = 0f }))
    }
    try { block() } finally { drawContext.canvas.restore() }
}

/** One frame at its place on screen, optionally moved / scaled / faded for a transition. */
private fun DrawScope.drawFrame(
    f: Node, tree: Map<String?, List<Node>>, env: RenderEnv, pl: Placement,
    dx: Float = 0f, dy: Float = 0f, scale: Float = 1f, alpha: Float = 1f, pivot: Offset? = null,
) {
    if (alpha <= 0.001f) return
    val c = pivot ?: Offset(size.width / 2f, size.height / 2f)
    withTransform({
        translate(dx, dy)
        if (scale != 1f) scale(scale, scale, c)
        translate(pl.ox, pl.oy)
        scale(pl.s, pl.s, Offset.Zero)
        translate(-f.x, -f.y)
    }) {
        drawNode(f.copy(rotation = 0f), tree, env, parentAlpha = alpha)
    }
}
