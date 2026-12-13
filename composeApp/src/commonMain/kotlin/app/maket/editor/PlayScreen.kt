package app.maket.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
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
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.maket.model.Fill
import app.maket.model.FillType
import app.maket.model.Node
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
import app.maket.platform.PlatformBackHandler
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.components.DropdownMenu
import app.maket.ui.components.Tip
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
private fun Node.isHotspot() = reaction != null || libKey != null

// ------------------------------------------------------------------ smart animate

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

private fun lerpColor(a: Long, b: Long, t: Float): Long {
    fun ch(c: Long, s: Int) = ((c shr s) and 0xFF).toFloat()
    fun mix(s: Int) = lerp(ch(a, s), ch(b, s), t).toLong().coerceIn(0, 255) shl s
    return mix(24) or mix(16) or mix(8) or mix(0)
}

private fun lerpFills(a: List<Fill>, b: List<Fill>, t: Float): List<Fill> =
    if (a.size != b.size) b else b.mapIndexed { i, f ->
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
): List<Node> {
    val fromByKey = HashMap<String, Node>()
    from.forEach { n -> fromByKey[fromKeys[n.id] ?: n.id] = n }
    // Space may overshoot (an M3 Expressive spring); colours and fades never do
    val te = t.coerceIn(0f, 1f)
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
        out += if (o == null) n.copy(opacity = n.opacity * te) else n.copy(
            x = lerp(o.x + shift.x, n.x, t), y = lerp(o.y + shift.y, n.y, t),
            w = lerp(o.w, n.w, t).coerceAtLeast(0f), h = lerp(o.h, n.h, t).coerceAtLeast(0f),
            rotation = lerp(o.rotation, n.rotation, t), opacity = lerp(op0, op1, pf),
            visible = n.visible || o.visible,
            cornerRadii = if (o.cornerRadii.size == 4 && n.cornerRadii.size == 4) n.cornerRadii.mapIndexed { i, r -> lerp(o.cornerRadii[i], r, t).coerceAtLeast(0f) } else n.cornerRadii,
            cornerRadius = lerp(o.cornerRadius, n.cornerRadius, t).coerceAtLeast(0f),
            fills = lerpFills(o.fills, n.fills, te),
            strokes = if (o.strokes.size == n.strokes.size) n.strokes.mapIndexed { i, s ->
                s.copy(color = lerpColor(o.strokes[i].color, s.color, te), width = lerp(o.strokes[i].width, s.width, te))
            } else n.strokes,
            points = if (o.points.size == n.points.size && o.points.isNotEmpty()) n.points.mapIndexed { i, p -> app.maket.model.Pt(lerp(o.points[i].x, p.x, t), lerp(o.points[i].y, p.y, t)) } else n.points,
        )
    }
    // Layers that are going away fade out where they were (inside the parent that matches theirs)
    for (o in from) {
        val k = fromKeys[o.id] ?: o.id
        if (k in toKeySet) continue
        val pk = o.parentId?.let { fromKeys[it] ?: it } ?: continue
        val parent = toIdByKey[pk] ?: continue
        out += o.copy(id = o.id + "~out", parentId = parent, x = o.x + shift.x, y = o.y + shift.y, opacity = o.opacity * (1f - te))
        if (scalesOut != null && max(o.w, o.h) <= 48f) scalesOut[o.id + "~out"] = lerp(1f, 0.4f, te)
    }
    return out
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

private class Trans(val from: String, val to: String, val anim: ProtoAnim, val forward: Boolean)

private class Placement(val s: Float, val ox: Float, val oy: Float)

private enum class Nav { PUSH, REPLACE, POP }

@Composable
fun PlayScreen(state: EditorState, onClose: () -> Unit) {
    val measurer = rememberTextMeasurer(cacheSize = 256)
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme

    // --- the play copy of the page
    // Parts lying on the canvas outside any screen (a component dropped to try it) run in a stand-in
    // screen of their own when there are no screens or one of them is what's selected
    val setup = remember(state.pageId) {
        val real = state.topFrames().sortedWith(compareBy({ it.y }, { it.x }))
        val map = state.nodeMap
        var top = state.selectedNodes.firstOrNull()
        while (top?.parentId != null) top = map[top.parentId]
        val loose = state.nodes.filter { it.parentId == null && it.visible && real.none { f -> f.id == it.id } }
        val looseStart = top != null && real.none { it.id == top.id }
        val b = if (loose.isNotEmpty() && (real.isEmpty() || looseStart)) app.maket.model.unionBounds(loose) else null
        if (b == null) Triple(state.nodes, real, (top?.takeIf { t -> real.any { it.id == t.id } } ?: real.firstOrNull())?.id)
        else {
            val pad = 24f
            val vf = Node(
                PLAY_CANVAS, NodeType.FRAME, tr("Canvas", "Холст"), null, b.left - pad, b.top - pad, b.width + pad * 2, b.height + pad * 2,
                fills = listOf(Fill(0xFFFFFFFF)), clip = true,
            )
            val looseIds = loose.map { it.id }.toSet()
            Triple(listOf(vf) + state.nodes.map { if (it.id in looseIds) it.copy(parentId = PLAY_CANVAS) else it }, real + vf, PLAY_CANVAS)
        }
    }
    var nodes by remember { mutableStateOf(setup.first) }
    val nodesNow = rememberUpdatedState(nodes)
    val frames = setup.second
    val start = setup.third
    val stack = remember { mutableStateListOf<String>().apply { start?.let { add(it) } } }
    val current = stack.lastOrNull()

    // --- screen transitions
    var trans by remember { mutableStateOf<Trans?>(null) }
    val tProg = remember { Animatable(1f) }
    // --- changes inside the screen (a switch flips, a tab is chosen…), glided
    var compFrom by remember { mutableStateOf<List<Node>?>(null) }
    val cProg = remember { Animatable(1f) }
    // --- touch feedback
    // What's pressed: the point and the part under it, resolved again every frame against what's on
    // screen — so after a tap rebuilds the component, the layer still fits the part as it is now
    var pressAt by remember { mutableStateOf<Offset?>(null) }
    var pressUnit by remember { mutableStateOf<String?>(null) }
    val pressProg = remember { Animatable(0f) }
    var rippleAt by remember { mutableStateOf(Offset.Zero) }
    val rippleGrow = remember { Animatable(0f) }
    val rippleAlpha = remember { Animatable(0f) }
    var hoverAt by remember { mutableStateOf<Offset?>(null) }
    var hoverHand by remember { mutableStateOf(false) }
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
    // Room the bottom toolbar takes (with the system bars), so the frame is laid out above it
    var barPx by remember { mutableStateOf(0f) }
    val dens = LocalDensity.current
    val topInsetPx = WindowInsets.safeDrawing.getTop(dens).toFloat()

    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }

    fun fit(list: List<Node>) = fitTextNodes(list, measurer)
    val idKey: (List<Node>) -> Map<String, String> = { l -> l.associate { it.id to it.id } }

    /** What is on screen: the play copy, mid-way through a change if one is gliding. */
    // Scales of layers fading in or out this frame (filled by settled())
    val blendScales = remember { HashMap<String, Float>() }
    var changeFocus by remember { mutableStateOf<Offset?>(null) }
    fun settled(): List<Node> {
        blendScales.clear()
        val from = compFrom ?: return nodes
        return blend(from, nodes, cProg.value, idKey(from), idKey(nodes), focus = changeFocus, scalesOut = blendScales)
    }

    fun change(newNodes: List<Node>, fade: Int = 0, after: () -> Unit = {}) {
        if (newNodes === nodes) return
        val before = settled()
        nodes = newNodes
        compFrom = before
        scope.launch {
            cProg.snapTo(0f)
            if (fade > 0) cProg.animateTo(1f, tween(fade, easing = Emphasized))
            // M3 Expressive spatial spring: quick, with a slight overshoot
            else cProg.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 380f))
            compFrom = null
            after()
        }
    }

    fun navigate(to: String, anim: ProtoAnim, duration: Int, forward: Boolean, mode: Nav = Nav.PUSH) {
        val from = stack.lastOrNull() ?: return
        if (from == to) return
        when (mode) {
            Nav.PUSH -> stack.add(to)
            Nav.REPLACE -> stack[stack.lastIndex] = to
            Nav.POP -> if (stack.size > 1) stack.removeAt(stack.lastIndex) else stack[stack.lastIndex] = to
        }
        hoverAt = null
        if (anim == ProtoAnim.INSTANT) { trans = null; return }
        trans = Trans(from, to, anim, forward)
        scope.launch {
            tProg.snapTo(0f)
            if (anim == ProtoAnim.SMART) tProg.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = when { duration <= 200 -> 700f; duration >= 450 -> 220f; else -> 380f }))
            else tProg.animateTo(1f, tween(duration, easing = Emphasized))
            trans = null
        }
    }
    fun back(anim: ProtoAnim = ProtoAnim.SLIDE_LEFT, duration: Int = 300) {
        if (stack.size < 2) return
        navigate(stack[stack.lastIndex - 1], anim, duration, forward = false, mode = Nav.POP)
    }
    fun step(dir: Int) {
        val i = frames.indexOfFirst { it.id == stack.lastOrNull() }
        val j = i + dir
        if (i < 0 || j !in frames.indices) return
        navigate(frames[j].id, ProtoAnim.PUSH, 320, forward = dir > 0, mode = if (dir > 0) Nav.PUSH else Nav.REPLACE)
    }
    fun setText(id: String, text: String, focused: Boolean) {
        val n = nodes.firstOrNull { it.id == id } ?: return
        nodes = if (editingComponent) {
            val comp = componentFor(n.libKey) ?: return
            nodes.withComponentProps(id, comp.defaults + n.libProps + ("value" to text) + ("state" to if (focused) "focused" else "default"), ::fit)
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
        editingComponent = n.libKey == "p-text-field"
        editingOriginal = if (editingComponent) n.libProps["value"].orEmpty() else n.text
        // A search bar's hint gives way to what's typed; a field keeps its value to edit
        typed = if (editingComponent) editingOriginal else ""
        editing = id
    }
    fun perform(r: Reaction) {
        when (r.action) {
            ProtoAction.NAVIGATE -> r.target?.takeIf { t -> nodes.any { it.id == t } }?.let { navigate(it, r.anim, r.duration, forward = true) }
            ProtoAction.BACK -> back(r.anim, r.duration)
            ProtoAction.TOGGLE_LAYER -> {
                val t = r.target ?: return
                val n = nodes.firstOrNull { it.id == t } ?: return
                if (!n.visible) {
                    val shown = nodes.map { if (it.id == t) it.copy(visible = true) else it }
                    val before = settled().map { if (it.id == t) it.copy(visible = true, opacity = 0f) else it }
                    nodes = shown; compFrom = before
                    scope.launch { cProg.snapTo(0f); cProg.animateTo(1f, tween(240, easing = Emphasized)); compFrom = null }
                } else change(nodes.map { if (it.id == t) it.copy(opacity = 0f) else it }, fade = 220) {
                    nodes = nodes.map { if (it.id == t) it.copy(visible = false, opacity = n.opacity) else it }
                }
            }
            ProtoAction.OPEN_URL -> r.url.takeIf { it.isNotBlank() }?.let { u -> runCatching { uri.openUri(if ("://" in u) u else "https://$u") } }
        }
    }
    fun restart() {
        stopEditing()
        nodes = setup.first
        compFrom = null
        val first = start ?: return
        if (stack.lastOrNull() != first) navigate(first, ProtoAnim.DISSOLVE, 260, forward = false, mode = Nav.REPLACE)
        stack.clear(); stack.add(first)
    }

    PlatformBackHandler(true) { if (editing != null) stopEditing() else if (stack.size > 1) back() else onClose() }

    // Typing: the text (with a blinking caret) is written into the layer itself
    LaunchedEffect(editing) {
        caretOn = true
        while (editing != null) { delay(530); caretOn = !caretOn }
    }
    LaunchedEffect(editing, caretOn, typed) {
        val id = editing ?: return@LaunchedEffect
        setText(id, typed + if (caretOn) "|" else " ", focused = true)
    }
    // Clock for loading indicators (runs only while one is on the page)
    val hasLoading = remember(nodes) { hasLiveMotion(nodes) }
    LaunchedEffect(hasLoading) {
        if (!hasLoading) return@LaunchedEffect
        val t0 = withFrameNanos { it }
        while (true) withFrameNanos { clock = (it - t0) / 1e9f }
    }

    fun placement(f: Node, size: Size): Placement {
        val pad = 16f * dens.density
        val top = topInsetPx + pad
        val bottom = max(barPx, 96f * dens.density) + 8f * dens.density
        val vw = size.width - pad * 2
        val vh = (size.height - top - bottom).coerceAtLeast(1f)
        val s = min(vw / f.w.coerceAtLeast(1f), vh / f.h.coerceAtLeast(1f)).coerceAtMost(4f)
        return Placement(s, (size.width - f.w * s) / 2f, top + (vh - f.h * s) / 2f)
    }

    fun pressNow(list: List<Node>): PlayHit? {
        val at = pressAt ?: return null
        val u = pressUnit ?: return null
        val f = stack.lastOrNull() ?: return null
        return playHit(list, f, at)?.takeIf { it.unit.id == u }
    }

    /** Everything as drawn this frame (glides, spinning indicators, the pressed look) and what's pressed. */
    fun shown(): Pair<List<Node>, PlayHit?> {
        var list = settled()
        if (hasLoading) list = liveMotion(list, clock)
        val ph = pressNow(list)
        if (ph != null) list = pressedLook(list, ph, pressProg.value.coerceIn(0f, 1f))
        return list to ph
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xFF121016)).focusRequester(fr).focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown || editing != null) return@onKeyEvent false
                when (e.key) {
                    Key.Escape -> { onClose(); true }
                    Key.Backspace -> { back(); true }
                    Key.DirectionLeft -> { if (stack.size > 1) back() else step(-1); true }
                    Key.DirectionRight -> { step(1); true }
                    Key.R -> { restart(); true }
                    Key.H -> { showHotspots = !showHotspots; true }
                    else -> false
                }
            },
    ) {
        if (current == null) {
            Text(tr("No frames to play", "Нет фреймов для запуска"), Modifier.align(Alignment.Center), color = Color.White, style = MaterialTheme.typography.titleLarge)
        } else {
            Canvas(
                Modifier.fillMaxSize()
                    .onSizeChanged { canvasSize = Size(it.width.toFloat(), it.height.toFloat()) }
                    .pointerHoverIcon(if (hoverHand) PointerIcon.Hand else PointerIcon.Default)
                    // Hover (mouse only): the M3 hover state on what can be pressed. Touch never hovers —
                    // a finger's moves must not leave a layer behind after it lifts.
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent()
                                val c = e.changes.firstOrNull() ?: continue
                                if (c.type != PointerType.Mouse || e.type == PointerEventType.Exit) { hoverAt = null; hoverHand = false; continue }
                                if (e.type != PointerEventType.Move && e.type != PointerEventType.Enter) continue
                                val f = stack.lastOrNull()?.let { i -> nodesNow.value.firstOrNull { it.id == i } }
                                if (f == null || trans != null) { hoverAt = null; hoverHand = false; continue }
                                val pl = placement(f, canvasSize)
                                val w = Offset((c.position.x - pl.ox) / pl.s + f.x, (c.position.y - pl.oy) / pl.s + f.y)
                                hoverAt = w
                                hoverHand = playHit(nodesNow.value, f.id, w)?.let { it.feedback || it.unit.reaction != null } == true
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            if (trans != null) return@awaitEachGesture
                            val f = stack.lastOrNull()?.let { i -> nodesNow.value.firstOrNull { it.id == i } } ?: return@awaitEachGesture
                            val pl = placement(f, canvasSize)
                            fun toWorld(p: Offset) = Offset((p.x - pl.ox) / pl.s + f.x, (p.y - pl.oy) / pl.s + f.y)
                            val w0 = toWorld(down.position)
                            val hit = playHit(nodesNow.value, f.id, w0)
                            if (hit == null) {
                                // Like Figma: a tap on nothing shows what can be tapped
                                stopEditing()
                                scope.launch { flash.snapTo(1f); delay(350); flash.animateTo(0f, tween(450)) }
                                return@awaitEachGesture
                            }
                            // Press: squish + morph in, ripple from the finger
                            pressAt = w0
                            pressUnit = hit.unit.id
                            rippleAt = w0
                            val pressJob = scope.launch { pressProg.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 1500f)) }
                            scope.launch { rippleAlpha.snapTo(1f); rippleGrow.snapTo(0f); rippleGrow.animateTo(1f, tween(450, easing = Emphasized)) }
                            val slider = hit.root?.libKey == "p-slider"
                            fun sliderTo(p: Offset, glide: Boolean) {
                                val root = hit.root ?: return
                                val now = nodesNow.value.firstOrNull { it.id == root.id } ?: return
                                val comp = componentFor(now.libKey) ?: return
                                val l = (toWorld(p).x - now.x) / now.w.coerceAtLeast(1f)
                                val v = (l * 100f).coerceIn(0f, 100f).toInt().toString()
                                if (now.libProps["value"] == v) return
                                val updated = nodes.withComponentProps(root.id, comp.defaults + now.libProps + ("value" to v), ::fit)
                                if (glide) change(updated) else { compFrom = null; nodes = updated }
                            }
                            if (slider) sliderTo(down.position, glide = true)
                            val longAt = down.uptimeMillis + viewConfiguration.longPressTimeoutMillis
                            var long = false
                            var moved = false
                            var cancelled = true
                            try {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if ((ch.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                                    if (slider && ch.pressed && moved) { sliderTo(ch.position, glide = false); ch.consume() }
                                    if (!long && !moved && ch.uptimeMillis >= longAt) {
                                        long = true
                                        hit.unit.reaction?.takeIf { it.trigger == ProtoTrigger.LONG_PRESS }?.let { Haptics.play(Haptic.LONG_PRESS); perform(it) }
                                    }
                                    if (!ch.pressed) break
                                }
                                cancelled = false
                            } finally {
                                // Release (always, even if the gesture is cut short): springs back with a
                                // little bounce (M3 Expressive), the ripple fades, nothing stays behind
                                scope.launch {
                                    kotlinx.coroutines.withTimeoutOrNull(110) { pressJob.join() }
                                    if (pressAt != w0) return@launch
                                    pressJob.cancel()
                                    pressProg.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 600f))
                                    if (pressAt == w0) { pressAt = null; pressUnit = null; pressProg.snapTo(0f) }
                                }
                                scope.launch { delay(90); rippleAlpha.animateTo(0f, tween(300)) }
                            }
                            if (cancelled) return@awaitEachGesture
                            if (long || moved) return@awaitEachGesture
                            Haptics.play(Haptic.CLICK)
                            changeFocus = w0
                            val out = tapComponent(nodesNow.value, hit, w0, ::fit)
                            if (out.nodes !== nodesNow.value) change(out.nodes)
                            // A field's ✕ cleared it while typing: start over from empty
                            if (out.edit != null && out.edit == editing && out.nodes.firstOrNull { it.id == out.edit }?.libProps?.get("value").isNullOrEmpty()) typed = ""
                            out.edit?.let { startEditing(it) } ?: stopEditing()
                            if (out.back) back()
                            // The tapped part's own interaction always runs. Otherwise the nearest one above it does —
                            // for a component pressed as a whole (a button, a switch) always, for a container
                            // (a navigation bar, tabs) only when the tap didn't just pick something inside it.
                            val whole = hit.root == null || hit.unit.id == hit.root.id
                            (hit.unit.reaction ?: hit.reaction?.takeIf { whole || !out.consumed })
                                ?.takeIf { it.trigger == ProtoTrigger.TAP }?.let { perform(it) }
                        }
                    },
            ) {
                val (base, ph) = shown()
                val tree = buildTree(base)
                val sq0 = ph?.let { squishOf(base, it) }
                val sq = sq0?.let { (id, k) -> id to (1f - (1f - k) * pressProg.value) }
                val allScales = if (sq != null && sq.second != 1f) blendScales + sq else blendScales.toMap()
                val env = RenderEnv(measurer, state.document.images, state.imageCache, scales = allScales)
                val tr0 = trans
                if (tr0 == null) {
                    val f = base.firstOrNull { it.id == current } ?: return@Canvas
                    val pl = placement(f, size)
                    drawFrame(f, tree, env, pl)
                    // Feedback on the current frame: hover and press state layers, ripple, hotspot flash
                    withTransform({ translate(pl.ox, pl.oy); scale(pl.s, pl.s, Offset.Zero); translate(-f.x, -f.y) }) {
                        fun layer(h: PlayHit, alpha: Float, ripple: Boolean) {
                            drawStateLayer(base, h, alpha, if (ph != null && h.unit.id == ph.unit.id) sq else null,
                                ripple = if (ripple) rippleAt else null, rippleGrow = rippleGrow.value, rippleAlpha = rippleAlpha.value)
                        }
                        val hh = hoverAt?.let { playHit(base, f.id, it) }
                        if (ph != null && (rippleAlpha.value > 0.01f || pressProg.value > 0.01f)) layer(ph, 0.10f * pressProg.value.coerceIn(0f, 1f), ripple = true)
                        else if (hh != null) layer(hh, 0.08f, ripple = false)
                        val fl = max(flash.value, if (showHotspots) 1f else 0f)
                        if (fl > 0.01f) {
                            val ids = base.descendantIds(f.id)
                            val byId = base.associateBy { it.id }
                            base.filter { it.id in ids && it.visible && it.isHotspot() && it.parentId?.let { p -> byId[p]?.libKey } == null }.forEach { h ->
                                val o = h.outlineCached()
                                drawPath(o, Color(0xFF6750A4).copy(alpha = 0.14f * fl))
                                drawPath(o, Color(0xFF6750A4).copy(alpha = fl), style = Stroke(2f / pl.s))
                            }
                        }
                    }
                } else {
                    val t = tProg.value
                    val from = base.firstOrNull { it.id == tr0.from } ?: return@Canvas
                    val to = base.firstOrNull { it.id == tr0.to } ?: return@Canvas
                    val dir = if (tr0.forward) 1f else -1f
                    val pf = placement(from, size)
                    val pt = placement(to, size)
                    val plain = RenderEnv(measurer, state.document.images, state.imageCache)
                    when (tr0.anim) {
                        ProtoAnim.SMART -> {
                            // Layers with the same name glide from where they were to where they are
                            val fromIds = setOf(from.id) + base.descendantIds(from.id)
                            val toIds = setOf(to.id) + base.descendantIds(to.id)
                            val fromList = base.filter { it.id in fromIds }.map { if (it.id == from.id) it.copy(id = to.id) else if (it.parentId == from.id) it.copy(parentId = to.id) else it }
                            val toList = base.filter { it.id in toIds }
                            val anchor: (Node) -> String? = { n -> if (n.id == to.id) "frame" else null }
                            val mid = blend(fromList, toList, t, keysOf(fromList, anchor), keysOf(toList, anchor), shift = Offset(to.x - from.x, to.y - from.y))
                            val midFrame = to.copy(fills = lerpFills(from.fills, to.fills, t), w = lerp(from.w, to.w, t), h = lerp(from.h, to.h, t))
                            val list = mid.map { if (it.id == to.id) midFrame else it }
                            drawFrame(midFrame, buildTree(list), plain, Placement(lerp(pf.s, pt.s, t), lerp(pf.ox, pt.ox, t), lerp(pf.oy, pt.oy, t)))
                        }
                        ProtoAnim.DISSOLVE -> {
                            drawFrame(from, tree, plain, pf, alpha = 1f - t)
                            drawFrame(to, tree, plain, pt, alpha = t)
                        }
                        ProtoAnim.SLIDE_LEFT -> {
                            drawFrame(from, tree, plain, pf, dx = -size.width * 0.15f * t * dir, alpha = 1f - 0.4f * t)
                            drawFrame(to, tree, plain, pt, dx = size.width * (1f - t) * dir)
                        }
                        ProtoAnim.PUSH -> {
                            drawFrame(from, tree, plain, pf, dx = -size.width * t * dir)
                            drawFrame(to, tree, plain, pt, dx = size.width * (1f - t) * dir)
                        }
                        ProtoAnim.SLIDE_UP -> {
                            drawFrame(from, tree, plain, pf, alpha = 1f - 0.4f * t)
                            drawFrame(to, tree, plain, pt, dy = size.height * (1f - t) * dir)
                        }
                        ProtoAnim.SCALE -> {
                            drawFrame(from, tree, plain, pf, scale = 1f + (if (tr0.forward) 0.08f else -0.08f) * t, alpha = 1f - t)
                            drawFrame(to, tree, plain, pt, scale = (if (tr0.forward) 0.9f else 1.1f) + (if (tr0.forward) 0.1f else -0.1f) * t, alpha = t)
                        }
                        ProtoAnim.INSTANT -> drawFrame(to, tree, plain, pt)
                    }
                }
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

        PlayControls(
            frames = frames, current = current, name = nodes.firstOrNull { it.id == current }?.name.orEmpty(),
            canBack = stack.size > 1, showHotspots = showHotspots, framesMenu = framesMenu,
            onFramesMenu = { framesMenu = it }, onClose = onClose, onPrev = { if (stack.size > 1) back() else step(-1) },
            onPick = { id -> if (id != current) navigate(id, ProtoAnim.DISSOLVE, 240, forward = true) },
            onNext = { step(1) }, onHotspots = { showHotspots = !showHotspots }, onRestart = { restart() },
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
    onFramesMenu: (Boolean) -> Unit, onClose: () -> Unit, onPrev: () -> Unit, onPick: (String) -> Unit,
    onNext: () -> Unit, onHotspots: () -> Unit, onRestart: () -> Unit, modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val idx = frames.indexOfFirst { it.id == current }
    BoxWithConstraints(modifier.fillMaxWidth().safeDrawingPadding().padding(start = 12.dp, end = 12.dp, bottom = 16.dp)) {
        val compact = maxWidth < 470.dp
        var more by remember { mutableStateOf(false) }
        Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
            // Stop: its own round button, apart from the toolbar
            Tip(tr("Stop · Esc", "Остановить · Esc")) {
                Surface(onClick = onClose, shape = CircleShape, color = colors.primaryContainer, shadowElevation = 6.dp, modifier = Modifier.size(56.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, tr("Stop", "Остановить"), tint = colors.onPrimaryContainer) }
                }
            }
            Spacer(Modifier.width(8.dp))
            Surface(shape = CircleShape, color = colors.surfaceContainerHigh, shadowElevation = 6.dp, modifier = Modifier.weight(1f, fill = false)) {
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
                        DropdownMenu(framesMenu, { onFramesMenu(false) }, shape = RoundedCornerShape(20.dp), containerColor = colors.surfaceContainerHigh) {
                            frames.forEachIndexed { i, item ->
                                val on = item.id == current
                                Row(
                                    Modifier.widthIn(min = 240.dp).padding(horizontal = 6.dp).clip(RoundedCornerShape(14.dp))
                                        .background(if (on) colors.secondaryContainer else Color.Transparent)
                                        .clickable { onFramesMenu(false); onPick(item.id) }.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.width(24.dp))
                                    Text(item.name, style = MaterialTheme.typography.bodyMedium, color = if (on) colors.onSecondaryContainer else colors.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    Tip(tr("Next frame · →", "Следующий фрейм · →")) {
                        IconButton(onClick = onNext, enabled = idx < frames.size - 1) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, tr("Next", "Дальше")) }
                    }
                    if (compact) {
                        Box {
                            IconButton(onClick = { more = true }) { Icon(Icons.Outlined.MoreVert, tr("More", "Ещё")) }
                            DropdownMenu(more, { more = false }, shape = RoundedCornerShape(20.dp), containerColor = colors.surfaceContainerHigh) {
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
                            }
                        }
                    } else {
                        Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(24.dp).background(colors.outlineVariant))
                        Tip(tr("Show what can be pressed · H", "Показать, что можно нажать · H")) {
                            IconButton(onClick = onHotspots) {
                                Box(
                                    Modifier.size(40.dp).clip(CircleShape).background(if (showHotspots) colors.primary else Color.Transparent),
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Outlined.TouchApp, null, tint = if (showHotspots) colors.onPrimary else colors.onSurfaceVariant) }
                            }
                        }
                        Tip(tr("Restart · R", "Заново · R")) {
                            IconButton(onClick = onRestart) { Icon(Icons.Outlined.Replay, tr("Restart", "Заново")) }
                        }
                    }
                }
            }
        }
    }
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

/** One frame at its place on screen, optionally moved / scaled / faded for a transition. */
private fun DrawScope.drawFrame(
    f: Node, tree: Map<String?, List<Node>>, env: RenderEnv, pl: Placement,
    dx: Float = 0f, dy: Float = 0f, scale: Float = 1f, alpha: Float = 1f,
) {
    if (alpha <= 0.001f) return
    val c = Offset(size.width / 2f, size.height / 2f)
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
