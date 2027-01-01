// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Rect
import app.maket.model.viewOutline
import app.maket.model.bounds
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import app.maket.platform.stillPicture
import app.maket.model.descendantIds
import app.maket.model.has3d
import app.maket.model.seesBackdrop
import app.maket.platform.onFilesDropped
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.ancestors
import app.maket.model.corners
import app.maket.model.hitSelf
import app.maket.model.isEffectivelyLocked
import app.maket.model.rotatePoint
import app.maket.model.center
import app.maket.ui.components.awaitAnyDown
import app.maket.ui.Haptic
import app.maket.ui.components.altHeld
import app.maket.ui.components.shiftHeld
import app.maket.ui.Haptics
import app.maket.ui.components.taken
import app.maket.ui.tr
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

private class TapTracker {
    var lastTime = 0L
    var lastPos = Offset.Zero
    /** Registers a tap; true when it completes a double tap. */
    fun isDouble(pos: Offset, time: Long, slop: Float = 48f): Boolean {
        val d = time - lastTime < 350 && (pos - lastPos).getDistance() < slop
        lastTime = if (d) 0L else time
        lastPos = pos
        return d
    }
}

private sealed interface Phase1 {
    data object Tap : Phase1
    data object Drag : Phase1
    data object Multi : Phase1
    data object LongPress : Phase1
    /** The system took the finger. */
    data object Taken : Phase1
}

private enum class Intent { PAN, MOVE, RESIZE, ROTATE, MARQUEE, CREATE, PENCIL, DISTORT, ORBIT, NONE }

@Composable
fun canvasBackground(state: EditorState): Color {
    val bg = state.page.background
    if (bg != 0L) return bg.toColor()
    return if (MaterialTheme.colorScheme.surface.luminanceApprox() < 0.5f) Color(0xFF1E1E1E) else Color(0xFFF0F0F0)
}

fun Color.luminanceApprox(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

/**
 * The view on its way to another place and size. Size changes by equal shares in equal times and the point that stays in
 * place stays exactly there, so it looks like moving nearer or away and not like a stretch; asked for another place on
 * the way, it goes on with the speed it has.
 */
private class ViewFlight {
    private var pan = Offset.Zero
    private var zoom = 0f
    private var at = 0L

    suspend fun fly(state: EditorState, to: ViewTarget) {
        val s0 = state.scale
        val o0 = state.offset
        val path = kotlin.math.ln(to.scale / s0)
        val way = to.offset - o0
        val zooms = kotlin.math.abs(path) > 0.01f
        // The point of the screen that doesn't move
        val still = if (zooms) (o0 * to.scale - to.offset * s0) / (to.scale - s0) else Offset.Zero
        val far = way.getDistance()
        // (stopped or slowed down since: no speed is carried over)
        val v0 = if (at == 0L || now() - at > 60_000_000L) 0f
            else if (zooms) (zoom / path).coerceIn(-12f, 12f) else if (far > 1f) ((pan.x * way.x + pan.y * way.y) / (far * far)).coerceIn(-12f, 12f) else 0f
        Animatable(0f).animateTo(1f, spring(dampingRatio = 1f, stiffness = 330f, visibilityThreshold = 0.0004f), initialVelocity = v0) {
            val t = value
            if (zooms) {
                val s = s0 * kotlin.math.exp(path * t)
                state.scale = s
                state.offset = still + (o0 - still) * (s / s0)
            } else {
                state.scale = s0 + (to.scale - s0) * t
                state.offset = o0 + way * t
            }
            zoom = path * velocity
            pan = way * velocity
            at = now()
        }
        state.scale = to.scale
        state.offset = to.offset
    }

    private val start = kotlin.time.TimeSource.Monotonic.markNow()
    private fun now() = start.elapsedNow().inWholeNanoseconds
}

@Composable
fun EditorCanvas(
    state: EditorState,
    modifier: Modifier = Modifier,
    onCanvasFocus: () -> Unit,
    contextMenu: @Composable (Offset) -> Unit,
) {
    val measurer = rememberTextMeasurer(cacheSize = 256)
    state.measurer = measurer
    // Plays out queued wheel scrolling / zooming smoothly, frame by frame
    // One long-lived loop (restarting it on every notch made the motion stutter); time based, so it
    // glides the same at 60, 144 or 240 Hz
    androidx.compose.runtime.LaunchedEffect(state) {
        androidx.compose.runtime.snapshotFlow { state.wheelKick }.collect {
            var last = 0L
            while (true) {
                var busy = false
                androidx.compose.runtime.withFrameNanos { now ->
                    val dt = if (last == 0L) 1f / 120f else ((now - last) / 1e9f).coerceIn(0.001f, 0.05f)
                    last = now
                    busy = state.wheelStep(dt)
                }
                if (!busy) break
            }
        }
    }
    val density = LocalDensity.current
    state.density = density.density
    val colors = MaterialTheme.colorScheme
    val bg = canvasBackground(state)
    // A new selection fades its frame and handles in instead of snapping on
    val selFade = remember { androidx.compose.animation.core.Animatable(1f) }
    val prevSel = remember { arrayOf<Set<String>>(emptySet()) }
    LaunchedEffect(state.selection) {
        val prev = prevSel[0]
        prevSel[0] = state.selection
        // Only for a genuinely new pick — a growing marquee or a drag doesn't flicker
        if (state.selection.isNotEmpty() && state.selection.none { it in prev }) {
            selFade.snapTo(0.25f)
            selFade.animateTo(1f, androidx.compose.animation.core.tween(180))
        }
    }
    val tapTracker = remember { TapTracker() }
    val labelStyle = MaterialTheme.typography.labelSmall

    val cursor = when {
        state.tool == Tool.HAND || state.spaceDown || state.panning -> PointerIcon.Hand
        state.zoomKeyDown -> PointerIcon.Crosshair
        state.tool == Tool.SELECT && state.handlePointer != null -> app.maket.platform.mousePointer(state.handlePointer!!)
        state.prototypeMode && state.protoCursor -> PointerIcon.Hand
        state.tool == Tool.TEXT -> PointerIcon.Text
        state.tool != Tool.SELECT -> PointerIcon.Crosshair
        else -> PointerIcon.Default
    }

    val flight = remember { ViewFlight() }
    LaunchedEffect(state.viewTarget) {
        val target = state.viewTarget ?: return@LaunchedEffect
        flight.fly(state, target)
        state.viewTarget = null
    }

    Box(
        modifier
            .clipToBounds()
            .onFilesDropped { files, at -> state.dropFiles?.invoke(files, at) }
            .onSizeChanged {
                val old = state.canvasSize
                val first = old == Size.Zero
                state.canvasSize = it.toSize()
                if (first && !state.initialFitDone && it.width > 0) {
                    state.initialFitDone = true
                    state.refitTexts()
                    state.zoomToFit(animate = false)
                } else if (!first) {
                    // Keep the centre of the view in place when panels open or close
                    state.offset += Offset((it.width - old.width) / 2f, (it.height - old.height) / 2f)
                }
            }
    ) {
        // The document on its own layers: selection, hover and guides (drawn above) change without repainting it
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            drawRect(bg)
            if (state.scale >= 8f) drawPixelGrid(state, if (bg.luminanceApprox() < 0.5f) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.06f))
        }
        DocumentLayers(state, measurer, bg)
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer()
                .pointerHoverIcon(cursor)
                .pointerInput(state) { hoverAndScroll(state) }
                .pointerInput(state) { gestures(state, tapTracker, onCanvasFocus) }
        ) {
            val f = selFade.value
            drawOverlays(state, measurer, colors.primary.copy(alpha = f), colors.onPrimary.copy(alpha = f), colors.tertiary, colors.onSurfaceVariant, colors.surface, labelStyle, colors.error)
            drawPrototype(state, measurer, colors.primary, colors.onPrimary, colors.surface, labelStyle)
        }

        // Inline text editor
        val editing = state.editingTextId?.let { state.nodeMap[it] }
        if (editing != null && editing.type == NodeType.TEXT) {
            InlineTextEditor(state, editing)
        }

        // Kept after closing so the menu fades out the way it came in
        app.maket.ui.components.lingering(state.contextMenuAt)?.let { contextMenu(it) }
        // A connection's menu (long press or right click on it)
        app.maket.ui.components.lingering(state.protoMenu)?.let { (key, pos) -> ConnectionMenu(state, key, pos) }
    }
}

/** Where the document was last painted from: moving and zooming the view only moves what is painted, see [DocumentLayers]. */
private class PaintedFrom(val scale: Float, val offset: Offset, val view: Rect, var tick: Int, val size: Size)

/** How a sheaf was last painted: at what size, and which part of the page (null = all of it). */
private class PaintedSheaf(val scale: Float, val part: Rect?)

/** Some neighbouring screens (or loose layers) of the page, with everything in them: painted together, kept while none of it changes. */
@androidx.compose.runtime.Immutable
private class Sheaf(
    val roots: List<Node>, val all: List<Node>, val tree: Map<String?, List<Node>>, /** What its live copies show from other pages. */ val pages: List<app.maket.model.Page> = emptyList(),
    /** Something in it shows what is behind it (glass, background blur). */ val glass: Boolean = false,
) {
    /** All it paints, effects and what sticks out of open frames included. */
    val extent: Rect by lazy(LazyThreadSafetyMode.NONE) { roots.map { reach(it, tree) }.reduceOrNull(::joined) ?: Rect.Zero }

    fun same(o: Sheaf): Boolean {
        if (all.size != o.all.size || roots.size != o.roots.size) return false
        for (i in all.indices) if (all[i] !== o.all[i]) return false
        return true
    }
}

private fun joined(a: Rect, b: Rect) = Rect(min(a.left, b.left), min(a.top, b.top), max(a.right, b.right), max(a.bottom, b.bottom))

/** Everything a layer and what is inside it can paint. */
private fun reach(n: Node, tree: Map<String?, List<Node>>): Rect {
    if (n.has3d()) return n.solidBounds(tree[n.id].orEmpty().filter { it.visible }.map { reach(it, tree) }.fold(n.flatFace().paintBounds(), ::joined).inflate(8f)).inflate(n.effectReach())
    var r = n.paintBounds()
    if (n.type == NodeType.GROUP || n.type == NodeType.FRAME && !n.clip) tree[n.id]?.forEach { if (it.visible) r = joined(r, reach(it, tree)) }
    return r
}

/** How far around a glass or a blur what is behind it shows in it. */
private fun Node.looksAround(): Float = effects.filter { it.visible && it.seesBackdrop() }.maxOfOrNull { it.blur * 3f + it.depth + 60f } ?: 0f

/**
 * Splits the page into sheaves. Screens stay apart, so that a change in one doesn't repaint the others — but a glass has to
 * know all that lies below it: a screen whose glass reaches over earlier ones is painted together with them.
 */
private fun sheavesOf(tree: Map<String?, List<Node>>, gather: (List<Node>) -> Sheaf): List<Sheaf> {
    val roots = tree[null].orEmpty()
    // (a mask at the top level clips all that follows: nothing to take apart)
    if (roots.size <= 1 || roots.any { it.isMask }) return listOf(gather(roots))
    val reaches = arrayOfNulls<Rect>(roots.size)
    fun of(i: Int) = reaches[i] ?: reach(roots[i], tree).also { reaches[i] = it }
    // For each root the first one it has to be painted with
    val first = IntArray(roots.size) { it }
    var glassy = 0
    val hasGlass = BooleanArray(roots.size)
    for (i in roots.indices) {
        var area: Rect? = null
        fun look(n: Node) {
            if (!n.visible) return
            val by = n.looksAround()
            if (by > 0f) { hasGlass[i] = true; val r = n.paintBounds().inflate(by); area = area?.let { joined(it, r) } ?: r }
            // (tilted screens and live copies bring glass of their own: what is under them counts whole)
            if (n.has3d() || !n.liveOf.isNullOrEmpty()) { val r = reach(n, tree).inflate(60f); area = area?.let { joined(it, r) } ?: r }
            tree[n.id]?.forEach(::look)
        }
        look(roots[i])
        val a = area ?: continue
        if (hasGlass[i]) glassy++
        for (j in 0 until i) if (roots[j].visible && of(j).overlaps(a)) { first[i] = j; break }
    }
    if (glassy == 0) return roots.chunked(((roots.size + 39) / 40).coerceAtLeast(1)).map(gather)
    // What must be together stays in its order: from the first of them to the last
    val groups = ArrayList<IntRange>()
    for (i in roots.indices) {
        var from = first[i]
        while (groups.isNotEmpty() && groups.last().last >= from) from = min(from, groups.removeAt(groups.size - 1).first)
        groups += from..i
    }
    // Not too many layers of the system's: small plain neighbours go together
    val out = ArrayList<List<Node>>(); val most = ((roots.size + 39) / 40).coerceAtLeast(1)
    var loose = ArrayList<Node>()
    fun flush() { if (loose.isNotEmpty()) { out += loose; loose = ArrayList() } }
    for (g in groups) {
        if (g.first == g.last && !hasGlass[g.first]) { loose += roots[g.first]; if (loose.size >= most) flush() } else { flush(); out += roots.subList(g.first, g.last + 1) }
    }
    flush()
    return out.map(gather)
}

@androidx.compose.runtime.Immutable
private class Pictures(val map: Map<String, String>)

private const val MANY = 1200

/** So much in view that painting it all again for every step of a move is work: it is moved as a picture instead. */
private const val HEAVY = 260

/**
 * The page. Its layers are painted once and kept as the system's own drawing lists: moving the view or pinching only
 * moves and scales those, which costs next to nothing however much is on the page (and stays sharp, they aren't pixels).
 * They are painted anew when the view leaves what was painted, and when a zoom comes to rest. A change repaints only the
 * screens it is in — and those whose glass shows them.
 */
@Composable
private fun DocumentLayers(state: EditorState, measurer: androidx.compose.ui.text.TextMeasurer, bg: Color) {
    // Counts the times a zoom has come to rest
    val rest = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(state) {
        androidx.compose.runtime.snapshotFlow { state.scale }.drop(1).collectLatest { kotlinx.coroutines.delay(140); rest.intValue++ }
    }
    val tree = state.drawnTree
    val held = remember { arrayOf(emptyList<Sheaf>()) }
    // Live copies of screens on other pages (rare: only then do those pages count)
    val away = remember(tree) { tree.values.any { l -> l.any { n -> !n.liveOf.isNullOrEmpty() && state.drawnMap[n.liveOf] == null } } }
    val others = if (away) state.document.pages else emptyList()
    val sheaves = remember(tree, others) {
        fun gather(some: List<Node>): Sheaf {
            val all = ArrayList<Node>()
            fun add(n: Node) { all += n; tree[n.id]?.forEach(::add) }
            some.forEach(::add)
            // A live copy is painted anew with what it shows
            val shown = all.mapNotNull { it.liveOf?.ifEmpty { null } }
            shown.distinct().forEach { id -> (state.drawnMap[id] ?: others.firstNotNullOfOrNull { p -> p.nodes.firstOrNull { it.id == id } })?.let { src -> if (state.drawnMap[id] != null) add(src) else others.firstOrNull { p -> src in p.nodes }?.let { p -> all += src; val inside = p.nodes.descendantIds(id); p.nodes.filterTo(all) { it.id in inside } } } }
            return Sheaf(some, all, tree, if (shown.isEmpty()) emptyList() else others, all.any { n -> n.effects.any { it.seesBackdrop() } })
        }
        val made = sheavesOf(tree, ::gather)
        val old = held[0]
        val byFirst = old.associateBy { it.roots.firstOrNull()?.id }
        made.map { m -> byFirst[m.roots.firstOrNull()?.id]?.takeIf { it.same(m) } ?: m }.also { held[0] = it }
    }
    val images = state.document.images
    val pictures = remember { arrayOf(Pictures(images)) }.let { h -> if (h[0].map !== images) h[0] = Pictures(images); h[0] }
    val last = remember { arrayOfNulls<PaintedFrom>(1) }
    val from = remember(state) {
        last[0] = null
        androidx.compose.runtime.derivedStateOf(androidx.compose.runtime.referentialEqualityPolicy()) {
            val s = state.scale; val o = state.offset; val size = state.canvasSize; val tick = rest.intValue
            val was = last[0]
            val view = Rect(-o.x / s, -o.y / s, (size.width - o.x) / s, (size.height - o.y) / s)
            val fits = was != null && was.size == size && s / was.scale in 0.55f..1.8f && (was.tick == tick || was.scale == s) &&
                was.view.left <= view.left && was.view.top <= view.top && was.view.right >= view.right && was.view.bottom >= view.bottom
            if (fits) was!!.also { it.tick = tick } else {
                val mx = view.width * MARGIN; val my = view.height * MARGIN
                PaintedFrom(s, o, Rect(view.left - mx, view.top - my, view.right + mx, view.bottom + my), tick, size).also { last[0] = it }
            }
        }
    }
    // How much there is around the view: a lot of it is moved as a picture
    val heavy = remember(sheaves) {
        androidx.compose.runtime.derivedStateOf {
            val v = from.value.view
            var n = 0
            for (sh in sheaves) { if (!sh.extent.overlaps(v)) continue; n += if (sh.glass) HEAVY else sh.all.size; if (n >= HEAVY) break }
            n >= HEAVY
        }
    }
    val films = remember(sheaves) { sheaves.any { sh -> sh.all.any { it.video != null } } }
    // While layers change every frame there is no picture of them worth keeping
    val calm = remember { mutableStateOf(false) }
    LaunchedEffect(sheaves, pictures, state.editingTextId) { calm.value = false; kotlinx.coroutines.delay(300); calm.value = true }
    Box(
        Modifier.fillMaxSize().stillPicture(MARGIN, { heavy.value && calm.value && !films }) {
            val f = from.value
            val k = state.scale / f.scale
            app.maket.platform.Moved(k, state.offset.x - f.offset.x * k, state.offset.y - f.offset.y * k)
        }
    ) {
        val hidden = state.editingTextId
        sheaves.forEach { sheaf ->
            androidx.compose.runtime.key(sheaf.roots.firstOrNull()?.id) {
                SheafLayer(sheaf, pictures, state.imageCache, measurer, bg, hidden?.takeIf { id -> sheaf.all.any { it.id == id } }, state.eyedropperRaw, state.videos?.takeIf { sheaf.all.any { n -> n.video != null } }, from)
            }
        }
    }
}

/** How much of the page around the view is painted ahead, in shares of the view. */
private const val MARGIN = 0.4f

@Composable
private fun SheafLayer(
    sheaf: Sheaf, pictures: Pictures, cache: ImageCache, measurer: androidx.compose.ui.text.TextMeasurer, bg: Color, hiddenText: String?,
    rawPhotos: Boolean, videos: VideoPictures?, from: androidx.compose.runtime.State<PaintedFrom>,
) {
    // A small one is painted whole, of a large one only what is near the view. Either way it stays as it is while the view moves over what was painted
    val whole = sheaf.all.size <= MANY / 4 || !sheaf.glass && sheaf.all.size <= MANY
    val last = remember { arrayOfNulls<PaintedSheaf>(1) }
    val painted = remember(sheaf) {
        last[0] = null
        androidx.compose.runtime.derivedStateOf(androidx.compose.runtime.referentialEqualityPolicy()) {
            val f = from.value
            val seen = sheaf.extent.overlaps(f.view)
            val was = last[0]
            val fits = was != null && (!seen || was.scale == f.scale && (was.part == null || was.part.let { p -> val e = sheaf.extent; p.left <= max(f.view.left, e.left) && p.top <= max(f.view.top, e.top) && p.right >= min(f.view.right, e.right) && p.bottom >= min(f.view.bottom, e.bottom) }))
            if (fits) was!! else PaintedSheaf(f.scale, if (whole && seen) null else f.view).also { last[0] = it }
        }
    }
    // The layer is as large as all that is painted into it, and begins where that begins. Android remembers what is drawn within the
    // bounds of its layer: a clip beyond them (a screen seen from near, or far from the page's corner) counts as empty there, and
    // text in an empty clip isn't drawn at all, though shapes are.
    fun room(): androidx.compose.ui.unit.IntRect {
        val p = painted.value; val a = p.part ?: sheaf.extent
        fun at(v: Float) = (v * p.scale).coerceIn(-4_000_000f, 4_000_000f)
        val l = kotlin.math.floor(at(a.left)).toInt() - 1; val t = kotlin.math.floor(at(a.top)).toInt() - 1
        return androidx.compose.ui.unit.IntRect(l, t, max(l + 1, ceil(at(a.right)).toInt() + 1), max(t + 1, ceil(at(a.bottom)).toInt() + 1))
    }
    androidx.compose.foundation.layout.Spacer(
        Modifier.layout { measurable, c ->
            val p = measurable.measure(androidx.compose.ui.unit.Constraints())
            layout(c.maxWidth, c.maxHeight) { p.place(0, 0) }
        }.graphicsLayer {
            val f = from.value; val k = f.scale / painted.value.scale; val r = room()
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
            scaleX = k; scaleY = k
            translationX = f.offset.x + r.left * k; translationY = f.offset.y + r.top * k
        }.drawBehind {
            val p = painted.value; val r = room()
            val env = RenderEnv(
                measurer, pictures.map, cache, hiddenTextId = hiddenText, background = bg, pixelScale = p.scale,
                view = p.part, trackBackdrop = sheaf.glass, rawPhotos = rawPhotos, videos = videos, pages = sheaf.pages,
            )
            withTransform({ translate(-r.left.toFloat(), -r.top.toFloat()); scale(p.scale, p.scale, Offset.Zero) }) { drawNodes(sheaf.roots, sheaf.tree, env) }
        }.layout { measurable, _ ->
            val r = room(); val p = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(0, 0))
            layout(r.width, r.height) { p.place(0, 0) }
        }
    )
}

@Composable
private fun InlineTextEditor(state: EditorState, node: Node) {
    val density = LocalDensity.current
    var value by remember(node.id) { mutableStateOf(TextFieldValue(node.text, TextRange(0, node.text.length))) }
    val fr = remember(node.id) { FocusRequester() }
    LaunchedEffect(node.id) {
        try {
            fr.requestFocus()
        } catch (_: Exception) {
        }
    }
    val k = state.scale / (density.density * density.fontScale)
    val style = node.textStyle(k)
    val topLeft = state.toScreen(Offset(node.x, node.y - (state.measurer?.layoutNodeCached(node)?.slack(node) ?: 0f)))
    val slack = if (node.autoWidth) node.fontSize * state.scale * 0.6f else 0f
    val widthPx = max(node.w, 1f) * state.scale + slack + 2f
    // The line being typed stays in sight: clear of the keyboard (the canvas ends where it begins), of the bars above and below
    var caret by remember(node.id) { mutableStateOf<Rect?>(null) }
    LaunchedEffect(node.id, caret, state.canvasSize) {
        val c = caret ?: return@LaunchedEffect
        // (the keyboard comes up in steps, the canvas following: once it has settled)
        kotlinx.coroutines.delay(90)
        val at = state.toScreen(Offset(node.x, node.y)); val d = density.density
        var from = state.insetTop + 8f * d; var to = state.canvasSize.height - 160f * d
        if (to - from < c.height + 16f * d) { from = state.insetTop * 0.6f; to = max(from + c.height, state.canvasSize.height - 90f * d) }
        val top = at.y + c.top; val bottom = at.y + c.bottom
        val dy = if (bottom > to) max(to - bottom, from - top) else if (top < from) from - top else 0f
        val x = at.x + c.left; val m = 24f * d; val right = state.canvasSize.width - m
        val dx = if (x > right) right - x else if (x < m) m - x else 0f
        if (dx != 0f || dy != 0f) state.viewTarget = ViewTarget(state.scale, state.offset + Offset(dx, dy))
    }
    BasicTextField(
        value = value,
        onTextLayout = { l -> caret = runCatching { l.getCursorRect(value.selection.end.coerceIn(0, l.layoutInput.text.length)) }.getOrNull() },
        onValueChange = {
            value = it
            state.updateEditingText(it.text)
        },
        textStyle = style,
        // Words with a look of their own keep it while the text is being typed
        visualTransformation = if (node.spans.isEmpty()) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.VisualTransformation { t ->
            val s = node.copy(text = t.text, textCase = 0, spans = node.spans).styledText(k)
            androidx.compose.ui.text.input.TransformedText(if (s.length == t.length) s else t, androidx.compose.ui.text.input.OffsetMapping.Identity)
        },
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .offset { IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()) }
            .graphicsLayer {
                rotationZ = node.rotation
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                    (node.w * state.scale / 2f) / widthPx, 0.5f,
                )
            }
            .width(with(density) { widthPx.toDp() })
            .focusRequester(fr)
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) {
                    state.finishTextEditing()
                    true
                } else false
            },
    )
}

// ---------------------------------------------------------------- pointer handling

internal suspend fun androidx.compose.ui.input.pointer.PointerInputScope.hoverAndScroll(state: EditorState) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent()
            val ch = e.changes.firstOrNull() ?: continue
            if (ch.type == PointerType.Mouse) state.altDown = e.keyboardModifiers.altHeld
            if (ch.type == PointerType.Mouse && e.buttons.isTertiaryPressed && e.type == PointerEventType.Press) {
                state.panning = true
                state.stopGlide()
                var last = ch.position
                ch.consume()
                while (true) {
                    val m = awaitPointerEvent()
                    val c = m.changes.firstOrNull() ?: continue
                    if (!m.buttons.isTertiaryPressed) break
                    state.panBy(c.position - last)
                    last = c.position
                    c.consume()
                }
                state.panning = false
                continue
            }
            when (e.type) {
                PointerEventType.Scroll -> {
                    val d = ch.scrollDelta
                    val ctrl = e.keyboardModifiers.isCtrlPressed || e.keyboardModifiers.isMetaPressed
                    // Mouse wheels move in steps: queue them and let them glide (touchpads already send small deltas)
                    // Touchpads send fine fractional deltas: follow them 1:1, no glide (it would feel laggy)
                    val fine = d.x != kotlin.math.round(d.x) || d.y != kotlin.math.round(d.y)
                    // Shift+wheel scrolls sideways. Depending on the system the delta arrives already
                    // turned (x) or not (y): either way it ends up horizontal, never back to vertical
                    val shift = e.keyboardModifiers.shiftHeld
                    val side = if (kotlin.math.abs(d.x) >= kotlin.math.abs(d.y)) d.x else d.y
                    if (fine && !ctrl) {
                        val dd = if (shift) Offset(-side, 0f) else Offset(-d.x, -d.y)
                        state.wheelPanBy(dd * 40f, soft = true)
                    } else if (ctrl) {
                        val z = if (kotlin.math.abs(d.y) >= kotlin.math.abs(d.x)) d.y else d.x
                        state.wheelZoom(1.14f.pow(-z), ch.position, soft = fine)
                    } else if (shift) {
                        state.wheelPanBy(Offset(-side * 64f, 0f))
                    } else {
                        state.wheelPanBy(Offset(-d.x * 64f, -d.y * 64f))
                    }
                    ch.consume()
                }
                PointerEventType.Move -> {
                    if (ch.type == PointerType.Mouse && !e.buttons.isPrimaryPressed) {
                        val w = state.toWorld(ch.position)
                        val hp = if (state.tool == Tool.SELECT && !state.prototypeMode && !e.buttons.isTertiaryPressed && !e.buttons.isSecondaryPressed) state.handlePointerAt(ch.position) else null
                        if (hp != state.handlePointer) state.handlePointer = hp
                        if (state.tool == Tool.PEN) state.penHover = w
                        // Prototype mode: the layer keeps its ⊕ while the pointer is on it; a connection under it lights up
                        val onHandle = state.prototypeMode && state.protoHandleNodes().any { (state.protoHandlePos(it) - ch.position).getDistance() <= 14f * state.density }
                        if (state.prototypeMode) {
                            val ph = if (onHandle) null else state.protoHitAt(ch.position, false)
                            val hv = when (ph) {
                                is ProtoHit.End -> ph.noodle.from to ph.noodle.index
                                is ProtoHit.Body -> ph.noodle.from to ph.noodle.index
                                else -> null
                            }
                            if (hv != state.protoHover) state.protoHover = hv
                            val cur = onHandle || ph != null
                            if (cur != state.protoCursor) state.protoCursor = cur
                        }
                        if (!onHandle) state.hoverId = if (state.tool == Tool.SELECT) state.hitTest(w, false)?.let { state.selectable(it, e.keyboardModifiers.isCtrlPressed) }?.id else null
                    }
                }
                PointerEventType.Exit -> { state.hoverId = null; state.handlePointer = null; state.protoHover = null; state.protoCursor = false }
                else -> {}
            }
        }
    }
}

/** What the mouse pointer says over a handle: which way it pulls, turned along with the layer. */
private fun EditorState.handlePointerAt(p: Offset): app.maket.platform.MousePointer? {
    if (selection.isEmpty()) return null
    val h = handleAt(p, false) ?: return null
    if (h.rotate) return app.maket.platform.MousePointer.ROTATE
    val turn = selectedNodes.singleOrNull()?.rotation ?: 0f
    val a = kotlin.math.atan2(h.hy.toFloat(), h.hx.toFloat()) * 180f / kotlin.math.PI.toFloat() + turn
    return when ((((a % 180f) + 180f) % 180f / 45f).roundToInt() % 4) {
        0 -> app.maket.platform.MousePointer.EW
        1 -> app.maket.platform.MousePointer.NWSE
        2 -> app.maket.platform.MousePointer.NS
        else -> app.maket.platform.MousePointer.NESW
    }
}

/** How far the canvas slides on by itself while something is dragged against its edge with the mouse. */
private fun EditorState.edgePush(p: Offset): Offset {
    val zone = 14f * density
    fun push(at: Float, size: Float) = when {
        at < zone -> ((zone - at) / density * 0.6f).coerceIn(2f, 26f)
        at > size - zone -> -((at - size + zone) / density * 0.6f).coerceIn(2f, 26f)
        else -> 0f
    } * density
    return Offset(push(p.x, canvasSize.width), push(p.y, canvasSize.height))
}

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.gestures(
    state: EditorState,
    taps: TapTracker,
    onCanvasFocus: () -> Unit,
) {
    awaitEachGesture {
        // (any button: a right click begins here too)
        val down = awaitAnyDown()
        val ev0 = currentEvent
        state.stopGlide()
        onCanvasFocus()
        state.contextMenuAt = null
        val touch = down.type == PointerType.Touch
        val mods = ev0.keyboardModifiers
        val shift = mods.shiftHeld || state.multiSelect
        val ctrl = mods.isCtrlPressed || mods.isMetaPressed
        val alt = mods.altHeld
        val startPos = down.position
        val startWorld = state.toWorld(startPos)

        if (state.editingTextId != null) {
            val editing = state.nodeMap[state.editingTextId!!]
            if (editing != null && editing.hitSelf(startWorld, 4f / state.scale)) return@awaitEachGesture
            state.finishTextEditing()
        }

        if (ev0.buttons.isTertiaryPressed && down.type == PointerType.Mouse) {
            // Middle button panning is handled by the hover loop (Figma style)
            while (true) {
                val ev = awaitPointerEvent()
                if (ev.changes.none { it.pressed }) break
            }
            return@awaitEachGesture
        }

        if (ev0.buttons.isSecondaryPressed) {
            down.consume()
            // Right click on a connection: its menu
            if (state.prototypeMode) {
                val ph = state.protoHitAt(startPos, false)
                val nd = (ph as? ProtoHit.Body)?.noodle ?: (ph as? ProtoHit.End)?.noodle
                if (nd != null) {
                    while (true) { val ev = awaitPointerEvent(); ev.changes.forEach { it.consume() }; if (ev.changes.none { it.pressed }) break }
                    state.protoNoodle = nd.from to nd.index
                    state.protoMenu = (nd.from to nd.index) to startPos
                    return@awaitEachGesture
                }
            }
            // The menu opens when the button comes up: opened on the press, the release that follows
            // could land outside the fresh popup and close it straight away. Dragged instead, it moves the canvas
            var lastR = startPos
            var pulled = false
            while (true) {
                val ev = awaitPointerEvent()
                ev.changes.forEach { it.consume() }
                val at = ev.changes.firstOrNull { it.id == down.id }?.position ?: lastR
                if (!pulled && (at - startPos).getDistance() > 5f * state.density) { pulled = true; state.panning = true; lastR = startPos }
                if (pulled) { state.panBy(at - lastR); lastR = at }
                if (ev.changes.none { it.pressed }) break
            }
            if (pulled) { state.panning = false; return@awaitEachGesture }
            // Vector points: the one under the cursor is picked, the menu is about points
            if (state.editingPathId != null) {
                (state.vectorHitAt(startPos) as? VHit.Point)?.let { v -> if (v.i !in state.editingPoints) { state.editingPoint = v.i; state.editingPoints = setOf(v.i) } }
                state.contextMenuAt = startPos
                return@awaitEachGesture
            }
            val hit = state.hitTest(startWorld, false)?.let { state.selectable(it, ctrl) }
            // Like Figma: right click on a layer picks it, on empty canvas clears the selection
            if (hit == null) state.selection = emptySet()
            else if (hit.id !in state.selection) state.selection = setOf(hit.id)
            state.contextMenuAt = startPos
            down.consume()
            return@awaitEachGesture
        }

        // ---- Z held: click zooms in, Alt+click out, a drag zooms to what it frames
        if (state.zoomKeyDown && !touch) {
            down.consume()
            var framed = false
            var at = startPos
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                ch.consume()
                at = ch.position
                if ((at - startPos).getDistance() > 4f * state.density) framed = true
                if (framed) { val w = state.toWorld(at); state.marquee = Rect(min(w.x, startWorld.x), min(w.y, startWorld.y), max(w.x, startWorld.x), max(w.y, startWorld.y)) }
                if (!ch.pressed) break
            }
            val r = state.marquee
            state.marquee = null
            if (framed && r != null) state.zoomToRect(r, 64f) else state.wheelZoom(if (alt) 0.5f else 2f, startPos)
            return@awaitEachGesture
        }

        // ---- Shape builder: taps pick regions, drags pan
        if (state.shapeBuilder != null) {
            val slop0 = if (touch) viewConfiguration.touchSlop else 3f
            var moved = false
            var last = startPos
            while (true) {
                val ev = awaitPointerEvent()
                if (ev.changes.count { it.pressed } >= 2) {
                    transformLoop(state, if (moved) -1L else down.uptimeMillis)
                    return@awaitEachGesture
                }
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (ch.taken) return@awaitEachGesture
                if (!ch.pressed) break
                if ((ch.position - startPos).getDistance() > slop0) moved = true
                if (moved) state.panBy(ch.position - last)
                last = ch.position
                ch.consume()
            }
            if (!moved) state.shapeBuilderTap(startWorld)
            return@awaitEachGesture
        }

        // ---- Gradient handles (Fill section open on a gradient)
        state.gradientHandleAt(startPos)?.let { which ->
            state.checkpoint()
            state.interacting = true
            try {
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    state.moveGradientHandle(which, state.toWorld(ch.position))
                    if (!ch.pressed) break
                    ch.consume()
                }
            } finally {
                state.interacting = false
            }
            return@awaitEachGesture
        }

        // ---- Pen and vector point editing
        val penMode = state.tool == Tool.PEN
        if (penMode || (state.editingPathId != null && state.tool == Tool.SELECT)) {
            val hit = state.vectorHitAt(startPos)
            if (!penMode && hit == null) {
                // Off the points: a drag moves the canvas, two fingers zoom — editing stays on.
                // Only a plain tap decides: on the shape it drops the point, elsewhere it finishes editing.
                val slopE = if (touch) viewConfiguration.touchSlop else 3f
                var movedE = false
                var lastE = startPos
                while (true) {
                    val ev = awaitPointerEvent()
                    if (ev.changes.count { it.pressed } >= 2) {
                        transformLoop(state, if (movedE) -1L else down.uptimeMillis)
                        return@awaitEachGesture
                    }
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (ch.taken) return@awaitEachGesture
                    if (!ch.pressed) break
                    if ((ch.position - startPos).getDistance() > slopE) movedE = true
                    if (movedE) state.panBy(ch.position - lastE)
                    lastE = ch.position
                    ch.consume()
                }
                if (!movedE) {
                    val other = state.hitTest(startWorld, touch)
                    if (other?.id != state.editingPathId) state.finishPen()
                    else { state.editingPoint = null; state.editingPoints = emptySet() }
                }
                return@awaitEachGesture
            } else {
                val slop0 = if (touch) viewConfiguration.touchSlop else 3f
                // Holding a point or a side adds it to the picked set (several points / sides, like Figma's Shift)
                val canDelete = touch && (hit is VHit.Point || hit is VHit.Edge) && !penMode
                val shiftHeld = currentEvent.keyboardModifiers.shiftHeld
                // Wait to see whether this is a tap, a drag or (for points) a long press
                var dragging = false
                var longPressed = false
                var multi = false
                val r = withTimeoutOrNull(if (canDelete) viewConfiguration.longPressTimeoutMillis else 600_000L) {
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.count { it.pressed } >= 2) return@withTimeoutOrNull 2
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull 0
                        if (ch.taken) return@withTimeoutOrNull 3
                        if (!ch.pressed) return@withTimeoutOrNull 0
                        if ((ch.position - startPos).getDistance() > slop0) return@withTimeoutOrNull 1
                    }
                    0
                }
                when (r) {
                    null -> longPressed = true
                    1 -> dragging = true
                    2 -> multi = true
                    3 -> return@awaitEachGesture
                }
                if (multi) {
                    transformLoop(state, down.uptimeMillis)
                    return@awaitEachGesture
                }
                if (longPressed && (hit is VHit.Point || hit is VHit.Edge)) {
                    val n = state.editingPathId?.let { state.nodeMap[it] }
                    if (n != null) state.togglePicked(n, hit)
                    Haptics.play(Haptic.LONG_PRESS)
                    while (true) { val ev = awaitPointerEvent(); ev.changes.forEach { it.consume() }; if (ev.changes.none { it.pressed }) break }
                    return@awaitEachGesture
                }
                // Tap
                if (!dragging) {
                    when (hit) {
                        is VHit.Point -> {
                            val n = state.editingPathId?.let { state.nodeMap[it] }
                            if (penMode && n != null && hit.i == 0 && n.points.size >= 3 && !n.closed) {
                                state.closeEditedPath()
                            } else if (state.editingPoint == hit.i && taps.isDouble(startPos, down.uptimeMillis)) {
                                val p = n?.points?.getOrNull(hit.i)
                                if (p != null) state.setPointMode(hit.i, if (p.m == 0) 1 else 0)
                            } else if (shiftHeld && n != null) {
                                state.togglePicked(n, hit)
                            } else {
                                state.editingPoint = hit.i
                                state.editingPoints = setOf(hit.i)
                                taps.isDouble(startPos, down.uptimeMillis)
                                Haptics.play(Haptic.TICK)
                            }
                        }
                        is VHit.Edge -> {
                            val n = state.editingPathId?.let { state.nodeMap[it] }
                            if (n != null) {
                                val j = (hit.after + 1) % n.points.size
                                if (shiftHeld) state.togglePicked(n, hit)
                                else { state.editingPoints = setOf(hit.after, j); state.editingPoint = hit.after }
                                Haptics.play(Haptic.TICK)
                            }
                        }
                        is VHit.Mid -> state.insertPathPoint(hit.after, startWorld)
                        is VHit.Handle -> {}
                        null -> if (penMode) state.penAddPoint(startWorld)
                    }
                    return@awaitEachGesture
                }
                // Drag: a point, a handle, a fresh midpoint, or (pen) a new point pulling out its handles
                var target: VHit = hit ?: VHit.Point(-1)
                state.checkpoint()
                when (hit) {
                    is VHit.Mid -> {
                        state.insertPathPoint(hit.after, startWorld)
                        target = VHit.Point(hit.after + 1)
                    }
                    null -> {
                        val i = state.penAddPoint(startWorld)
                        target = VHit.Handle(i, true)
                    }
                    is VHit.Point -> {
                        state.editingPoint = hit.i
                        if (hit.i !in state.editingPoints) state.editingPoints = setOf(hit.i)
                    }
                    is VHit.Edge -> {
                        val n = state.editingPathId?.let { state.nodeMap[it] }
                        if (n != null) {
                            val j = (hit.after + 1) % n.points.size
                            if (!(hit.after in state.editingPoints && j in state.editingPoints)) state.editingPoints = setOf(hit.after, j)
                            state.editingPoint = hit.after
                        }
                    }
                    else -> {}
                }
                // Several points (or a side) move together, from where they were when the drag began
                val base = state.editingPathId?.let { state.nodeMap[it] }
                val group = state.pickedPoints()
                val lead = when (val t = target) { is VHit.Point -> t.i; is VHit.Edge -> t.after; else -> -1 }
                val together = base != null && lead >= 0 && group.size > 1 && lead in group
                state.interacting = true
                try {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        val w = state.toWorld(ch.position)
                        if (together && base != null) {
                            // The lead point snaps; the rest follow by the same amount
                            val leadStart = base.worldPoints()[lead]
                            val snapped = state.snapEditPoint(leadStart + (w - startWorld), lead)
                            state.movePointsFrom(base, group, leadStart, snapped)
                            if (!ch.pressed) break
                            ch.consume()
                            continue
                        }
                        when (val t = target) {
                            is VHit.Point -> state.movePathPoint(t.i, if (t.i >= 0) state.snapEditPoint(w, t.i) else w, record = false)
                            is VHit.Handle -> state.movePathHandle(t.i, t.out, state.snapHandle(t.i, t.out, w), record = false)
                            else -> {}
                        }
                        if (!ch.pressed) break
                        ch.consume()
                    }
                } finally {
                    state.interacting = false
                    state.guides = emptyList()
                    state.commit(state.nodes, record = false)
                }
                return@awaitEachGesture
            }
        }

        // ---- Motion: what plays is stopped by a touch, the way a layer goes and the point it turns around are taken first
        if (state.motion.on && state.tool == Tool.SELECT && !state.spaceDown && !ev0.buttons.isTertiaryPressed) {
            state.motion.stop()
            if (motionGesture(state, down, touch)) return@awaitEachGesture
        }

        // ---- Prototype mode: connections, the ⊕ handle, flow badges
        if (state.prototypeMode && state.tool == Tool.SELECT && !state.spaceDown && !ev0.buttons.isTertiaryPressed) {
            val ph = state.protoHitAt(startPos, touch)
            if (ph != null) {
                protoGesture(state, down, ph, touch)
                return@awaitEachGesture
            }
            state.protoNoodle = null
            state.protoPick = null
        }

        // Decide what a drag would do
        var intent = Intent.NONE
        var handle: Handle? = null
        var distortPoint = -1
        var orbitFrom = Offset.Zero
        var target: Node? = null
        var selectedOnDown = false
        var pendingSelect: String? = null
        val selectionBefore = state.selection
        val tool = state.tool
        val viewOnly = tool == Tool.SELECT && state.selectMode == SelectMode.VIEW
        if (ev0.buttons.isTertiaryPressed || tool == Tool.HAND || state.spaceDown || viewOnly) {
            state.spaceUsed = true
            intent = Intent.PAN
        } else when (tool) {
            Tool.SELECT -> {
                distortPoint = if (state.prototypeMode) -1 else state.distortHandleAt(startPos, touch)
                handle = if (state.prototypeMode || distortPoint >= 0) null else state.handleAt(startPos, touch)
                if (distortPoint >= 0) {
                    intent = Intent.DISTORT
                } else if (!state.prototypeMode && state.orbitHandleAt(startPos, touch)) {
                    // The 3D knob: drag to turn the layer in space
                    intent = Intent.ORBIT
                    orbitFrom = state.selectedNodes.first().let { Offset(it.tiltX, it.tiltY) }
                    handle = null
                } else if (handle != null) {
                    intent = if (handle.rotate) Intent.ROTATE else Intent.RESIZE
                } else if (state.selectMode == SelectMode.AREA && !(state.selection.isNotEmpty() && state.selectionViewBounds?.contains(startWorld) == true)) {
                    // Area mode: drags draw a selection box (dragging inside the current selection still moves it)
                    target = state.hitTest(startWorld, touch)?.let { state.selectable(it, ctrl) }
                    intent = Intent.MARQUEE
                } else {
                    target = state.hitTest(startWorld, touch)?.let { state.selectable(it, ctrl) }
                    // Inside the selection's box (a finger's width around it on touch) a drag always moves the selection,
                    // whatever lies under the finger — what is held is never swapped for something else (Figma)
                    val pad = if (touch) 12f * state.density / state.scale else 0f
                    val inSelBox = state.selection.isNotEmpty() && state.selectionViewBounds?.inflate(pad)?.contains(startWorld) == true
                    // A finger on something huge that isn't selected (a background, a whole screen) pans instead of
                    // dragging it away by accident
                    val huge = touch && target != null && target.id !in state.selection && !state.multiSelect && run {
                        val b = target.bounds()
                        b.width * state.scale > state.canvasSize.width * 0.8f && b.height * state.scale > state.canvasSize.height * 0.6f
                    }
                    val byName = !touch && target != null && state.onFrameName(target, startWorld)
                    if (!byName && target != null && target.id !in state.selection && inSelBox && !shift) {
                        // A tap still picks what is under the finger; a drag moves the selection
                        intent = Intent.MOVE
                    } else if (huge) {
                        intent = Intent.PAN
                    } else if (byName && target != null) {
                        // Held by its name, like Figma: the whole frame goes with the mouse at once
                        if (target.id !in state.selection) {
                            state.selection = if (shift) state.selection + target.id else setOf(target.id)
                            Haptics.play(Haptic.TICK)
                            selectedOnDown = true
                        }
                        intent = Intent.MOVE
                    } else if (!touch && target != null && target.id !in state.selection && !shift && (ctrl || (target.type == NodeType.FRAME && target.parentId == null && state.nodes.any { it.parentId == target.id }))) {
                        // The mouse, like Figma: a click picks the screen, a drag that starts on its background draws a
                        // selection box inside it (Ctrl does so over anything)
                        pendingSelect = target.id
                        intent = Intent.MARQUEE
                    } else if (target != null) {
                        if (target.id !in state.selection) {
                            // Touch: wait until we know it's a tap or a drag, so a pinch never selects things
                            if (!touch) {
                                if (shift) state.selection = state.selection + target.id else state.selection = setOf(target.id)
                                Haptics.play(Haptic.TICK)
                            } else pendingSelect = target.id
                            selectedOnDown = true
                        }
                        intent = Intent.MOVE
                    } else if (inSelBox && !shift) {
                        intent = Intent.MOVE
                    } else {
                        intent = if (touch && !state.multiSelect) Intent.PAN else Intent.MARQUEE
                    }
                }
            }
            Tool.PENCIL -> intent = Intent.PENCIL
            Tool.PEN -> intent = Intent.PAN // handled above
            Tool.TEXT -> intent = Intent.PAN
            else -> intent = Intent.CREATE
        }

        // ---- phase 1: tap, drag, long press or multi-touch?
        val slop = if (touch) viewConfiguration.touchSlop else 3f
        val longPressMs = if (touch) viewConfiguration.longPressTimeoutMillis else 60_000L
        var lastPos = startPos
        val phase: Phase1 = withTimeoutOrNull(longPressMs) {
            var result: Phase1? = null
            while (result == null) {
                val ev = awaitPointerEvent()
                if (ev.changes.count { it.pressed } >= 2) {
                    result = Phase1.Multi
                } else {
                    val ch = ev.changes.firstOrNull { it.id == down.id }
                    if (ch?.taken == true) {
                        result = Phase1.Taken
                    } else if (ch == null || !ch.pressed) {
                        result = Phase1.Tap
                    } else if ((ch.position - startPos).getDistance() > slop) {
                        lastPos = ch.position
                        result = Phase1.Drag
                    }
                }
            }
            result
        } ?: Phase1.LongPress

        when (phase) {
            Phase1.Multi -> {
                transformLoop(state, down.uptimeMillis)
                return@awaitEachGesture
            }
            Phase1.Taken -> return@awaitEachGesture
            Phase1.LongPress -> {
                if (viewOnly) {
                    while (true) { val ev = awaitPointerEvent(); if (ev.changes.none { it.pressed }) break }
                    return@awaitEachGesture
                }
                // Long press: hold still → menu; hold and slide → selection box (like on a desktop)
                Haptics.play(Haptic.LONG_PRESS)
                state.marqueeArmed = startPos
                var boxing = false
                var lastPointer = startPos
                try {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id }
                        if (ch?.taken == true) { if (boxing) state.endMarquee(); return@awaitEachGesture }
                        ev.changes.forEach { it.consume() }
                        if (ch == null || !ch.pressed) break
                        lastPointer = ch.position
                        if (!boxing && (ch.position - startPos).getDistance() > viewConfiguration.touchSlop) {
                            boxing = true
                            state.marqueeArmed = null
                            state.beginMarquee(startWorld, additive = false)
                            Haptics.play(Haptic.TICK)
                        }
                        if (boxing) {
                            // Auto-scroll when the finger reaches an edge
                            val edge = 48f * state.density
                            val sz = state.canvasSize
                            var px = 0f
                            var py = 0f
                            if (ch.position.x < edge) px = 12f else if (ch.position.x > sz.width - edge) px = -12f
                            if (ch.position.y < state.insetTop) py = 12f else if (ch.position.y > sz.height - state.insetBottom) py = -12f
                            if (px != 0f || py != 0f) state.panBy(Offset(px, py))
                            val before = state.selection.size
                            state.updateMarquee(state.toWorld(ch.position))
                            if (state.selection.size != before) Haptics.play(Haptic.TICK)
                        }
                    }
                } finally {
                    state.marqueeArmed = null
                }
                if (boxing) {
                    state.endMarquee()
                    val n = state.selection.size
                    if (n > 0) state.tip(tr("Selected: $n", "Выбрано: $n"))
                } else {
                    val hit = state.hitTest(startWorld, true)?.let { state.selectable(it, false) }
                    if (hit != null && hit.id !in state.selection) state.selection = setOf(hit.id)
                    state.contextMenuAt = startPos
                }
                return@awaitEachGesture
            }
            Phase1.Tap -> {
                if (pendingSelect != null) selectedOnDown = false
                val now = down.uptimeMillis
                val isDouble = now - taps.lastTime < 350 && (startPos - taps.lastPos).getDistance() < 32f * state.density
                taps.lastTime = if (isDouble) 0L else now
                taps.lastPos = startPos
                // A double click on a side: the selection takes the size of what is in it
                if (isDouble && !touch && handle != null && !handle.rotate) { state.fitToContent(); return@awaitEachGesture }
                handleTap(state, tool, startWorld, target, selectedOnDown, shift, ctrl, isDouble, touch)
                return@awaitEachGesture
            }
            Phase1.Drag -> {}
        }

        // ---- phase 2: dragging
        state.dragCancelled = false
        state.interacting = true
        var copied = false
        /** What is being dragged goes where the mouse is. */
        fun follow(w: Offset, sh: Boolean, al: Boolean) = when (intent) {
            Intent.MOVE -> state.updateMove(w, sh)
            Intent.RESIZE -> state.updateResize(w, sh, al)
            Intent.MARQUEE -> state.updateMarquee(w)
            Intent.CREATE -> state.updateCreate(w, sh, al)
            else -> {}
        }
        try {
        when (intent) {
            Intent.MOVE -> {
                pendingSelect?.let { id ->
                    state.selection = if (shift) state.selection + id else setOf(id)
                    Haptics.play(Haptic.TICK)
                }
                // Alt-drag drags out a copy, like Figma
                if (!touch && currentEvent.keyboardModifiers.altHeld) { state.duplicateInPlace(); copied = true }
                state.beginMove(startWorld)
            }
            Intent.RESIZE -> state.beginResize(handle!!, startWorld)
            Intent.ROTATE -> state.beginRotate(startWorld)
            Intent.MARQUEE -> state.beginMarquee(startWorld, shift)
            Intent.CREATE -> state.beginCreate(startWorld, tool)
            Intent.PENCIL -> state.beginPencil(startWorld)
            Intent.DISTORT -> state.beginDistortDrag()
            else -> {}
        }
        if (intent == Intent.PAN) state.panBy(lastPos - startPos)
        // Where the hand already is: a quick pull can be over before the next word from the mouse
        if (!touch) follow(state.toWorld(lastPos), currentEvent.keyboardModifiers.shiftHeld, currentEvent.keyboardModifiers.altHeld)
        var prev = lastPos
        val slides = !touch && (intent == Intent.MOVE || intent == Intent.RESIZE || intent == Intent.MARQUEE || intent == Intent.CREATE)
        var lastSh = shift; var lastAl = alt
        while (true) {
            val push = if (slides) state.edgePush(prev) else Offset.Zero
            val ev = if (push == Offset.Zero) awaitPointerEvent() else withTimeoutOrNull(16L) { awaitPointerEvent() }
            if (ev == null) {
                // Held against the edge: the canvas goes on, and what is dragged with it
                if (state.dragCancelled) continue
                state.panBy(push)
                val w = state.toWorld(prev)
                when (intent) {
                    Intent.MOVE -> state.updateMove(w, lastSh)
                    Intent.RESIZE -> state.updateResize(w, lastSh, lastAl)
                    Intent.MARQUEE -> state.updateMarquee(w)
                    else -> state.updateCreate(w, lastSh, lastAl)
                }
                continue
            }
            if (state.dragCancelled) {
                ev.changes.forEach { it.consume() }
                if (ev.changes.none { it.pressed }) break
                continue
            }
            if (ev.changes.count { it.pressed } >= 2 && touch) {
                state.cancelGesture()
                // A pinch that started as a quick drag must not leave a new selection behind
                if (pendingSelect != null) state.selection = selectionBefore
                transformLoop(state, -1L)
                return@awaitEachGesture
            }
            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
            if (ch.taken && touch) {
                state.cancelGesture()
                if (pendingSelect != null || intent == Intent.MARQUEE) state.selection = selectionBefore
                break
            }
            val m = ev.keyboardModifiers
            val sh = m.shiftHeld
            val al = m.altHeld
            lastSh = sh; lastAl = al
            val w = state.toWorld(ch.position)
            if (!ch.pressed) {
                if (!touch && ch.position != prev) follow(w, sh, al)
                when (intent) {
                    Intent.MOVE -> state.endMove(w)
                    Intent.RESIZE -> state.endResize()
                    Intent.ROTATE -> state.endRotate()
                    Intent.MARQUEE -> {
                        state.endMarquee()
                        // Area selection is a one-shot: once something is picked, go back to the normal cursor
                        if (state.selectMode == SelectMode.AREA && state.selection.isNotEmpty()) {
                            state.selectMode = SelectMode.NORMAL
                            state.tip(tr("Selected ${state.selection.size} — back to the normal cursor", "Выбрано: ${state.selection.size} — курсор снова обычный"))
                        }
                    }
                    Intent.CREATE -> state.endCreate()
                    Intent.PENCIL -> state.endPencil()
                    Intent.DISTORT -> state.endDistortDrag()
                    else -> {}
                }
                ch.consume()
                break
            }
            when (intent) {
                Intent.PAN -> state.panBy(ch.position - prev)
                Intent.MOVE -> {
                    // Alt pressed on the way: the layer stays where it was and a copy goes on with the mouse, as in Figma
                    if (al && !copied && !touch) { copied = true; state.copyWhileMoving() }
                    state.updateMove(w, sh)
                }
                Intent.RESIZE -> state.updateResize(w, sh, al)
                Intent.ROTATE -> state.updateRotate(w, sh)
                Intent.MARQUEE -> state.updateMarquee(w)
                Intent.CREATE -> state.updateCreate(w, sh, al)
                Intent.PENCIL -> state.updatePencil(w)
                Intent.DISTORT -> state.dragDistortPoint(distortPoint, startWorld, w)
                Intent.ORBIT -> state.orbitBy(orbitFrom, (ch.position - startPos) / state.density, sh)
                else -> {}
            }
            prev = ch.position
            ch.consume()
        }
        } finally {
            state.interacting = false
        }
    }
}


/**
 * Two (or more) finger gesture: pan + pinch zoom. A quick tap with two fingers undoes, with three fingers redoes.
 * [startTime] < 0 disables the tap shortcuts (gesture started as a one finger drag).
 */
/** When the last real pan / pinch ended: a "tap" right after one is a finger landing again, not an undo. */
private var lastTransformEnd = 0L

internal suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.transformLoop(state: EditorState, startTime: Long) {
    // Count the fingers already down: a quick tap often lifts both in the very next event,
    // which used to leave the count at zero and silently skip the undo
    var maxPointers = currentEvent.changes.count { it.pressed }
    // Where and when each finger touched down, and how far it wandered
    val downs = HashMap<androidx.compose.ui.input.pointer.PointerId, Pair<Offset, Long>>()
    currentEvent.changes.filter { it.pressed }.forEach { downs[it.id] = it.position to it.uptimeMillis }
    var wander = 0f
    var travel = 0f
    var zoomTotal = 1f
    var endTime = startTime
    var firstUp = -1L
    var lastUp = -1L
    var taken = false
    while (true) {
        val ev = awaitPointerEvent()
        maxPointers = max(maxPointers, ev.changes.count { it.pressed })
        endTime = ev.changes.maxOfOrNull { it.uptimeMillis } ?: endTime
        ev.changes.forEach { ch ->
            if (ch.pressed && ch.id !in downs) downs[ch.id] = ch.position to ch.uptimeMillis
            downs[ch.id]?.let { (p, _) -> wander = max(wander, (ch.position - p).getDistance()) }
            if (ch.previousPressed && !ch.pressed) { if (firstUp < 0) firstUp = ch.uptimeMillis; lastUp = ch.uptimeMillis }
            if (ch.taken) taken = true
        }
        if (ev.changes.none { it.pressed }) break
        val zoom = ev.calculateZoom()
        val pan = ev.calculatePan()
        val c = ev.calculateCentroid(useCurrent = true)
        travel += pan.getDistance()
        if (zoom.isFinite() && zoom > 0f) zoomTotal *= zoom
        state.panBy(pan)
        if (c != Offset.Unspecified && zoom != 1f && zoom.isFinite() && zoom > 0f) state.zoomAt(state.scale * zoom, c)
        ev.changes.forEach { it.consume() }
    }
    val d = state.density
    val downSpread = downs.values.maxOfOrNull { it.second }?.let { last -> last - (downs.values.minOf { it.second }) } ?: 0L
    val upSpread = if (firstUp >= 0) lastUp - firstUp else 0L
    // A real two-finger tap: short, fingers land and lift together, nothing moved, nothing zoomed,
    // and not a finger landing again right after a pan
    val tap = !taken && startTime >= 0 && endTime - startTime < 260 && downSpread < 120 && upSpread < 120 &&
        wander < 10f * d && travel < 10f * d && kotlin.math.abs(zoomTotal - 1f) < 0.03f &&
        startTime - lastTransformEnd > 350
    if (!tap) lastTransformEnd = endTime
    if (tap) {
        if (maxPointers == 2 && state.canUndo) {
            state.undo()
            state.toast(tr("Undo", "Отменено"))
        } else if (maxPointers >= 3 && state.canRedo) {
            state.redo()
            state.toast(tr("Redo", "Повторено"))
        }
    }
}

private fun handleTap(
    state: EditorState,
    tool: Tool,
    world: Offset,
    target: Node?,
    selectedOnDown: Boolean,
    shift: Boolean,
    ctrl: Boolean,
    isDouble: Boolean,
    touch: Boolean,
) {
    when (tool) {
        Tool.SELECT -> {
            if (state.selectMode == SelectMode.VIEW) return
            if (target == null) {
                if (!shift) state.clearSelection()
                return
            }
            if (isDouble) {
                // Its name twice: a new one is typed in
                if (!touch && state.onFrameName(target, world)) { state.renamingId = target.id; return }
                if (target.type == NodeType.TEXT) {
                    state.startTextEditing(target.id)
                    return
                }
                // A live copy leads to what it shows
                if (!target.liveOf.isNullOrEmpty()) { state.showLiveSource(target); return }
                // Like Figma: double-tap a shape or a vector to edit its points
                if (target.libKey == null && (target.isPointEditable() || (target.type == NodeType.PATH && target.segs.isNotEmpty()) ||
                        target.type in setOf(NodeType.RECT, NodeType.ELLIPSE, NodeType.POLYGON, NodeType.STAR))) {
                    state.startPointEditing(target.id)
                    return
                }
                if (target.isContainer) {
                    val raw = state.hitTest(world, touch)
                    if (raw != null) {
                        val chain = listOf(raw) + state.nodeMap.ancestors(raw)
                        val child = chain.firstOrNull { it.parentId == target.id }
                        if (child != null) {
                            state.selection = setOf(child.id)
                            if (child.type == NodeType.TEXT) state.startTextEditing(child.id)
                            return
                        }
                    }
                }
            }
            // Tapping what is already selected digs one level deeper or picks the layer behind
            // (Texts and vectors keep the first tap free, so a double tap still edits them.)
            // (A double tap still edits a text or a vector: it edits what is under the finger, not the cycled pick.)
            if (!selectedOnDown && !shift && !ctrl && state.selection.size == 1 && target.id in state.selection) {
                state.tapAgain(world, touch)
                return
            }
            if (!selectedOnDown) {
                state.selection = when {
                    !shift -> setOf(target.id)
                    target.id in state.selection -> state.selection - target.id
                    else -> state.selection + target.id
                }
                Haptics.play(Haptic.TICK)
            }
        }
        Tool.HAND -> {}
        Tool.TEXT -> {
            val hit = state.hitTest(world, touch)
            if (hit != null && hit.type == NodeType.TEXT) {
                state.tool = Tool.SELECT
                state.startTextEditing(hit.id)
            } else state.createText(world)
        }
        Tool.PEN -> {}
        Tool.PENCIL -> {}
        else -> state.createAt(world, tool)
    }
}

// ---------------------------------------------------------------- overlays

private fun DrawScope.drawPixelGrid(state: EditorState, color: Color) {
    val s = state.scale
    val left = floor(-state.offset.x / s)
    val top = floor(-state.offset.y / s)
    val right = ceil((size.width - state.offset.x) / s)
    val bottom = ceil((size.height - state.offset.y) / s)
    var x = left
    while (x <= right) {
        val sx = x * s + state.offset.x
        drawLine(color, Offset(sx, 0f), Offset(sx, size.height), 1f)
        x += 1f
    }
    var y = top
    while (y <= bottom) {
        val sy = y * s + state.offset.y
        drawLine(color, Offset(0f, sy), Offset(size.width, sy), 1f)
        y += 1f
    }
}

/** A layer's outline as it shows: flat, or its 3D face (and, with thickness, the back and the edges between). */
private fun DrawScope.layerOutline(state: EditorState, n: app.maket.model.Node, color: Color, width: Float) {
    val (front, back) = state.nodeMap.viewOutline(n)
    polygon(front.map { state.toScreen(it) }, color, width)
    if (back != null) {
        val b = back.map { state.toScreen(it) }
        polygon(b, color.copy(alpha = color.alpha * 0.55f), width * 0.75f)
        for (i in 0 until 4) drawLine(color.copy(alpha = color.alpha * 0.55f), state.toScreen(front[i]), b[i], width * 0.75f)
    }
}

private fun DrawScope.polygon(points: List<Offset>, color: Color, width: Float, closed: Boolean = true) {
    if (points.size < 2) return
    val p = Path()
    p.moveTo(points[0].x, points[0].y)
    for (i in 1 until points.size) p.lineTo(points[i].x, points[i].y)
    if (closed) p.close()
    drawPath(p, color, style = Stroke(width))
}

private val MeasureRed = Color(0xFFF24822)

private fun DrawScope.drawMeasureGuides(state: EditorState, measurer: TextMeasurer, labelStyle: TextStyle) {
    val a = state.selectionBounds ?: return
    val map = state.nodeMap
    val hover = state.hoverId?.takeIf { it !in state.selection }?.let { map[it] }
    val b = hover?.bounds()
        ?: state.selectedNodes.singleOrNull()?.parentId?.let { map[it] }?.bounds()
        ?: return
    val d = state.density
    fun label(v: Float, at: Offset) {
        val txt = if (kotlin.math.abs(v - v.roundToInt()) < 0.05f) v.roundToInt().toString() else ((v * 10).roundToInt() / 10f).toString()
        val lay = measurer.measure(txt, labelStyle.copy(color = Color.White))
        val pad = 4f * d
        val tl = Offset(at.x - lay.size.width / 2f - pad, at.y - lay.size.height / 2f - pad / 2)
        drawRoundRect(MeasureRed, tl, Size(lay.size.width + pad * 2, lay.size.height + pad), androidx.compose.ui.geometry.CornerRadius(4f * d))
        drawText(lay, topLeft = Offset(tl.x + pad, tl.y + pad / 2))
    }
    fun seg(p1: Offset, p2: Offset, v: Float) {
        if (v <= 0.01f) return
        val s1 = state.toScreen(p1); val s2 = state.toScreen(p2)
        drawLine(MeasureRed, s1, s2, 1f * d)
        label(v, Offset((s1.x + s2.x) / 2, (s1.y + s2.y) / 2))
    }
    fun dash(p1: Offset, p2: Offset) {
        drawLine(MeasureRed, state.toScreen(p1), state.toScreen(p2), 1f * d, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4f * d, 3f * d)))
    }
    polygon(listOf(b.topLeft, b.topRight, b.bottomRight, b.bottomLeft).map { state.toScreen(it) }, MeasureRed, 1f * d)
    val cx = a.center.x; val cy = a.center.y
    if (b.left <= a.left && b.right >= a.right && b.top <= a.top && b.bottom >= a.bottom) {
        // Inside: distances to every side
        seg(Offset(a.left, cy), Offset(b.left, cy), a.left - b.left)
        seg(Offset(a.right, cy), Offset(b.right, cy), b.right - a.right)
        seg(Offset(cx, a.top), Offset(cx, b.top), a.top - b.top)
        seg(Offset(cx, a.bottom), Offset(cx, b.bottom), b.bottom - a.bottom)
        return
    }
    if (a.left >= b.left && a.right <= b.right && a.top <= b.top && a.bottom >= b.bottom) return
    // Apart (or overlapping): gaps between the nearest edges
    val oy = if (kotlin.math.max(a.top, b.top) < kotlin.math.min(a.bottom, b.bottom)) (kotlin.math.max(a.top, b.top) + kotlin.math.min(a.bottom, b.bottom)) / 2 else cy
    val ox = if (kotlin.math.max(a.left, b.left) < kotlin.math.min(a.right, b.right)) (kotlin.math.max(a.left, b.left) + kotlin.math.min(a.right, b.right)) / 2 else cx
    when {
        b.left >= a.right -> { seg(Offset(a.right, oy), Offset(b.left, oy), b.left - a.right); if (oy !in b.top..b.bottom) dash(Offset(b.left, oy), Offset(b.left, if (oy < b.top) b.top else b.bottom)) }
        a.left >= b.right -> { seg(Offset(b.right, oy), Offset(a.left, oy), a.left - b.right); if (oy !in b.top..b.bottom) dash(Offset(b.right, oy), Offset(b.right, if (oy < b.top) b.top else b.bottom)) }
        else -> { seg(Offset(a.left, oy), Offset(b.left, oy), kotlin.math.abs(a.left - b.left)); seg(Offset(a.right, oy), Offset(b.right, oy), kotlin.math.abs(b.right - a.right)) }
    }
    when {
        b.top >= a.bottom -> { seg(Offset(ox, a.bottom), Offset(ox, b.top), b.top - a.bottom); if (ox !in b.left..b.right) dash(Offset(ox, b.top), Offset(if (ox < b.left) b.left else b.right, b.top)) }
        a.top >= b.bottom -> { seg(Offset(ox, b.bottom), Offset(ox, a.top), a.top - b.bottom); if (ox !in b.left..b.right) dash(Offset(ox, b.bottom), Offset(if (ox < b.left) b.left else b.right, b.bottom)) }
        else -> { seg(Offset(ox, a.top), Offset(ox, b.top), kotlin.math.abs(a.top - b.top)); seg(Offset(ox, a.bottom), Offset(ox, b.bottom), kotlin.math.abs(b.bottom - a.bottom)) }
    }
}

private fun DrawScope.drawOverlays(
    state: EditorState,
    measurer: TextMeasurer,
    primary: Color,
    onPrimary: Color,
    guideColor: Color,
    labelColor: Color,
    surface: Color,
    labelStyle: TextStyle,
    red: Color,
) {
    val d = state.density
    val map = state.nodeMap
    if (state.motion.on) drawMotion(state, primary, onPrimary, red, surface)

    // Frame names
    if (state.settings.showFrameNames) {
        state.tree[null]?.forEach { f ->
            if (f.type != NodeType.FRAME || !f.visible || f.rotation != 0f) return@forEach
            val p = state.toScreen(Offset(f.x, f.y))
            val maxW = max(1, (f.w * state.scale).roundToInt())
            val selected = f.id in state.selection
            val comp = f.isComponent || f.isComponentSet || f.mainId != null
            val layout = measurer.measure(
                if (comp) "◆ " + f.name else f.name,
                labelStyle.copy(color = if (comp) Color(COMPONENT_PURPLE) else if (selected) primary else labelColor),
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                constraints = Constraints(maxWidth = max(maxW, (48 * d).roundToInt())),
            )
            state.frameNameWidths[f.id] = layout.size.width.toFloat()
            drawText(layout, topLeft = Offset(p.x, p.y - layout.size.height - 4f * d))
        }
    }

    // While a timeline plays nothing lies over it
    if (state.motion.playing) return

    // Hover outline
    val hover = state.hoverId?.let { map[it] }
    if (hover != null && hover.id !in state.selection && state.editingTextId == null) {
        layerOutline(state, hover, if (state.inComponent(hover)) Color(COMPONENT_PURPLE) else primary, 1.5f * d)
    }

    // Alt / Option: red distance guides to the hovered layer (or the parent), like Figma
    if (state.altDown && state.editingTextId == null) drawMeasureGuides(state, measurer, labelStyle)

    // Selection (in Figma's purple on components, instances and what's inside them)
    val sel = state.selectedNodes
    @Suppress("NAME_SHADOWING")
    val primary = if (sel.isNotEmpty() && sel.all { state.inComponent(it) }) Color(COMPONENT_PURPLE) else primary
    if (sel.isNotEmpty()) {
        val single = sel.singleOrNull()
        if (single == null) {
            sel.forEach { layerOutline(state, it, primary, 1f * d) }
            state.selectionBounds?.let { b ->
                polygon(listOf(b.topLeft, b.topRight, b.bottomRight, b.bottomLeft).map { state.toScreen(it) }, primary, 1.5f * d)
            }
        } else if (single.type == NodeType.LINE && single.points.size >= 2) {
            val pts = single.points.map { state.toScreen(rotatePoint(Offset(single.x + it.x, single.y + it.y), Offset(single.x + single.w / 2f, single.y + single.h / 2f), single.rotation)) }
            polygon(pts, primary, 1.5f * d, closed = false)
        } else {
            layerOutline(state, single, primary, 1.5f * d)
        }
        // Prototype mode: just the outline (the ⊕ handle to connect sits on the right edge)
        if (state.editingTextId == null && state.editingPathId == null && state.shapeBuilder == null && !state.prototypeMode) {
            val locked = sel.any { map.isEffectivelyLocked(it) }
            val quad = state.distortPoints()
            if (quad != null && !locked) {
                // Free distort: the four corners and the four sides' middles, on the distorted outline
                val q = quad.map { state.toScreen(it) }
                polygon(q, primary, 1.5f * d)
                val pts = q + (0 until 4).map { (q[it] + q[(it + 1) % 4]) / 2f }
                pts.forEachIndexed { i, p ->
                    val r = if (i < 4) 6.5f * d else 5f * d
                    drawCircle(Color.Black.copy(alpha = 0.18f), r + 1.5f * d, p + Offset(0f, 0.8f * d))
                    drawCircle(Color.White, r, p)
                    drawCircle(primary, r - 1.8f * d, p)
                }
            } else if (!locked) {
                state.orbitHandle()?.let { p ->
                    // 3D knob: a little globe with its two turning arcs
                    drawCircle(Color.Black.copy(alpha = 0.18f), 12.5f * d, p + Offset(0f, 0.8f * d))
                    drawCircle(Color.White, 12f * d, p)
                    drawCircle(primary, 12f * d, p, style = Stroke(1.5f * d))
                    drawOval(primary, Offset(p.x - 7f * d, p.y - 3f * d), Size(14f * d, 6f * d), style = Stroke(1.3f * d))
                    drawOval(primary, Offset(p.x - 3f * d, p.y - 7f * d), Size(6f * d, 14f * d), style = Stroke(1.3f * d))
                }
                val hs = state.handlePositions()
                hs.forEach { (h, p) ->
                    if (h.rotate) {
                        val anchor = hs.firstOrNull { !it.first.rotate && it.first.hx == 0 && it.first.hy == -1 }?.second
                        if (anchor != null) drawLine(primary, anchor, p, 1f * d)
                        drawCircle(Color.White, 7f * d, p)
                        drawCircle(primary, 7f * d, p, style = Stroke(1.5f * d))
                        drawCircle(primary, 2.5f * d, p)
                    } else {
                        drawCircle(Color.White, 5f * d, p)
                        drawCircle(primary, 5f * d, p, style = Stroke(1.5f * d))
                    }
                }
            }
            // Size label
            val b = state.selectionViewBounds
            if (b != null) {
                val text = state.activeOverlay ?: "${fmt(if (single != null) single.w else b.width)} × ${fmt(if (single != null) single.h else b.height)}"
                val layout = measurer.measure(text, labelStyle.copy(color = onPrimary))
                val bottomCenter = state.toScreen(Offset(b.center.x, b.bottom))
                val padH = 6f * d
                val padV = 2f * d
                val w = layout.size.width + padH * 2
                val h = layout.size.height + padV * 2
                val tl = Offset(bottomCenter.x - w / 2f, bottomCenter.y + 10f * d)
                drawRoundRect(primary, tl, Size(w, h), CornerRadius(h / 2f, h / 2f))
                drawText(layout, topLeft = Offset(tl.x + padH, tl.y + padV))
            }
        }
    }

    // Shape builder regions
    state.shapeBuilder?.let { sb ->
        withTransform({
            translate(state.offset.x, state.offset.y)
            scale(state.scale, state.scale, Offset.Zero)
        }) {
            sb.regions.forEachIndexed { i, r ->
                when {
                    i in sb.removed -> {
                        drawPath(r.path, surface.copy(alpha = 0.82f))
                        drawPath(r.path, labelColor.copy(alpha = 0.5f), style = Stroke(1f * d / state.scale, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f * d / state.scale, 4f * d / state.scale))))
                    }
                    i in sb.selected -> {
                        drawPath(r.path, primary.copy(alpha = 0.28f))
                        drawPath(r.path, primary, style = Stroke(2f * d / state.scale))
                    }
                    sb.merged.any { i in it } -> {
                        drawPath(r.path, guideColor.copy(alpha = 0.18f))
                        drawPath(r.path, primary.copy(alpha = 0.7f), style = Stroke(1f * d / state.scale))
                    }
                    else -> drawPath(r.path, primary.copy(alpha = 0.7f), style = Stroke(1f * d / state.scale))
                }
            }
        }
    }

    // Vector point editing (pen + edit mode)
    state.editingPathId?.let { map[it] }?.let { n ->
        val pts = n.worldPoints().map { state.toScreen(it) }
        // Outline of the path itself, so the edited curve is always visible
        withTransform({
            translate(state.offset.x, state.offset.y)
            scale(state.scale, state.scale, Offset.Zero)
            rotate(n.rotation, n.center())
        }) {
            drawPath(n.outline(), primary, style = Stroke(1.5f * d / state.scale))
        }
        if (state.tool != Tool.PEN && pts.size > 1) {
            val segCount = if (n.closed) pts.size else pts.size - 1
            for (i in 0 until segCount) {
                val a = pts[i]
                val b = pts[(i + 1) % pts.size]
                if ((b - a).getDistance() > 40f * d) {
                    val m = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
                    drawCircle(surface, 4f * d, m)
                    drawCircle(primary.copy(alpha = 0.6f), 4f * d, m, style = Stroke(1.2f * d))
                }
            }
        }
        // Rubber band to the cursor while drawing with the pen
        val hover = state.penHover
        if (state.tool == Tool.PEN && hover != null && pts.isNotEmpty() && !n.closed) {
            drawLine(primary.copy(alpha = 0.6f), pts.last(), state.toScreen(hover), 1.2f * d)
        }
        // Handles of the selected point
        state.editingPoint?.takeIf { it in n.points.indices }?.let { i ->
            val p = n.points[i]
            listOf(true, false).forEach { out ->
                val has = if (out) p.ox != 0f || p.oy != 0f else p.ix != 0f || p.iy != 0f
                if (has) {
                    val h = state.toScreen(n.worldHandle(i, out))
                    drawLine(primary, pts[i], h, 1.2f * d)
                    drawCircle(surface, 5f * d, h)
                    drawCircle(primary, 5f * d, h, style = Stroke(1.5f * d))
                }
            }
        }
        // Picked sides: both ends picked and next to each other
        val picked = state.pickedPoints()
        if (picked.size > 1) {
            val segs = if (n.closed) pts.size else pts.size - 1
            for (i in 0 until segs) {
                val j = (i + 1) % pts.size
                if (i in picked && j in picked) {
                    val p0 = n.worldPoints()[i]; val p3 = n.worldPoints()[j]
                    val c1 = n.worldHandle(i, true); val c2 = n.worldHandle(j, false)
                    val path = androidx.compose.ui.graphics.Path().apply {
                        val a = state.toScreen(p0); moveTo(a.x, a.y)
                        val b1 = state.toScreen(c1); val b2 = state.toScreen(c2); val e = state.toScreen(p3)
                        cubicTo(b1.x, b1.y, b2.x, b2.y, e.x, e.y)
                    }
                    drawPath(path, primary, style = Stroke(3f * d, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                }
            }
        }
        pts.forEachIndexed { i, p ->
            val sel = i == state.editingPoint || i in picked
            val first = i == 0 && state.tool == Tool.PEN && !n.closed && pts.size >= 3
            val s2 = (if (sel || first) 6f else 5f) * d
            if (n.points[i].m != 0) {
                drawCircle(if (sel) primary else Color.White, s2, p)
                drawCircle(primary, s2, p, style = Stroke(1.5f * d))
            } else {
                drawRect(if (sel) primary else Color.White, Offset(p.x - s2, p.y - s2), Size(s2 * 2, s2 * 2))
                drawRect(primary, Offset(p.x - s2, p.y - s2), Size(s2 * 2, s2 * 2), style = Stroke(1.5f * d))
            }
            if (first) drawCircle(primary.copy(alpha = 0.25f), 12f * d, p)
        }
    }

    // Gradient handles
    val gradientOn = state.gradientTarget()
    // The layer's other gradients: small quiet handles, a touch picks that gradient up
    state.gradientTargets().forEach { t ->
        if (t.index == gradientOn?.index) return@forEach
        val hs = state.gradientHandlesOnScreen(t) ?: return@forEach
        drawLine(Color.White.copy(alpha = 0.7f), hs[0], hs[1], 2f * d)
        drawLine(primary.copy(alpha = 0.6f), hs[0], hs[1], 1f * d)
        for (k in 0..1) { drawCircle(Color.White, 6f * d, hs[k]); drawCircle(primary.copy(alpha = 0.7f), 6f * d, hs[k], style = Stroke(1.5f * d)) }
    }
    state.gradientHandlesOnScreen(gradientOn)?.let { hs ->
        val f = gradientOn!!.paint
        val stops = f.stops.sortedBy { it.pos }
        drawLine(Color.White, hs[0], hs[1], 3f * d)
        drawLine(primary, hs[0], hs[1], 1.5f * d)
        listOf(stops.firstOrNull()?.color ?: f.color, stops.lastOrNull()?.color ?: f.color).forEachIndexed { k, col ->
            drawCircle(Color.White, 10f * d, hs[k])
            drawCircle(col.toColor(), 7f * d, hs[k])
            drawCircle(primary, 10f * d, hs[k], style = Stroke(1.5f * d))
        }
        // Star: a diamond on the notch (how deep the rays are), a small dot on the next ray (how many)
        if (hs.size >= 4) {
            val q = hs[2]; val s1 = 8f * d
            val dia = Path().apply { moveTo(q.x, q.y - s1); lineTo(q.x + s1, q.y); lineTo(q.x, q.y + s1); lineTo(q.x - s1, q.y); close() }
            drawPath(dia, Color.White)
            drawPath(dia, primary, style = Stroke(1.5f * d))
            drawCircle(primary, 8f * d, hs[3])
            drawCircle(Color.White, 8f * d, hs[3], style = Stroke(1.5f * d))
        }
    }

    // Corner markers while the Corners section is open (per-corner radius)
    if (state.dockOpen && state.dockSection == Section.CORNERS && state.editingPathId == null && !state.prototypeMode) {
        state.selectedNodes.singleOrNull()?.let { n ->
            val c = n.center()
            val verts = n.cornerVertices()
            n.sharpVertexIndices().forEach { i ->
                val v = verts.getOrNull(i) ?: return@forEach
                val sp = state.toScreen(rotatePoint(v, c, n.rotation))
                val on = i == state.cornerFocus
                drawCircle(if (on) primary else surface, 7f * d, sp)
                drawCircle(primary, 7f * d, sp, style = Stroke(1.5f * d))
            }
        }
    }

    // Smart guides
    state.guides.forEach { g ->
        if (g.kind == 1) {
            // Equal-spacing marker: the gap with end ticks and its size in a pill, like Figma
            val a = state.toScreen(g.a)
            val b = state.toScreen(g.b)
            val horizontal = kotlin.math.abs(b.x - a.x) >= kotlin.math.abs(b.y - a.y)
            val t = 4f * d
            drawLine(guideColor, a, b, 1f * d)
            if (horizontal) {
                drawLine(guideColor, Offset(a.x, a.y - t), Offset(a.x, a.y + t), 1f * d)
                drawLine(guideColor, Offset(b.x, b.y - t), Offset(b.x, b.y + t), 1f * d)
            } else {
                drawLine(guideColor, Offset(a.x - t, a.y), Offset(a.x + t, a.y), 1f * d)
                drawLine(guideColor, Offset(b.x - t, b.y), Offset(b.x + t, b.y), 1f * d)
            }
            g.label?.let { label ->
                val tl = measurer.measure(label, labelStyle.copy(color = if (guideColor.luminance() > 0.5f) Color.Black else Color.White))
                val pw = tl.size.width + 10f * d
                val ph = tl.size.height + 2f * d
                val c = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
                val o = if (horizontal) Offset(c.x - pw / 2f, c.y + 6f * d) else Offset(c.x + 6f * d, c.y - ph / 2f)
                drawRoundRect(guideColor, o, Size(pw, ph), androidx.compose.ui.geometry.CornerRadius(ph / 2f))
                drawText(tl, topLeft = Offset(o.x + 5f * d, o.y + 1f * d))
            }
        } else if (g.a == g.b) {
            // Point magnet marker
            val p = state.toScreen(g.a)
            val r = 5f * d
            drawLine(guideColor, Offset(p.x - r, p.y - r), Offset(p.x + r, p.y + r), 1.5f * d)
            drawLine(guideColor, Offset(p.x - r, p.y + r), Offset(p.x + r, p.y - r), 1.5f * d)
        } else drawLine(guideColor, state.toScreen(g.a), state.toScreen(g.b), 1f * d)
    }

    // Marquee
    state.marquee?.let { r ->
        val a = state.toScreen(r.topLeft)
        val b = state.toScreen(r.bottomRight)
        val sz = Size(b.x - a.x, b.y - a.y)
        val cr = androidx.compose.ui.geometry.CornerRadius(4f * d)
        drawRoundRect(primary.copy(alpha = 0.10f), a, sz, cr)
        drawRoundRect(primary, a, sz, cr, style = Stroke(1.5f * d, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f * d, 4f * d))))
        // Live count badge at the corner under the finger
        val count = state.selection.size
        if (count > 0) {
            val label = "$count"
            val tl = measurer.measure(label, labelStyle.copy(color = onPrimary))
            val bw = maxOf(tl.size.width + 16f * d, 24f * d)
            val bh = 24f * d
            val bx = (b.x + 6f * d).coerceAtMost(size.width - bw - 4f * d)
            val by = (b.y + 6f * d).coerceAtMost(size.height - bh - 4f * d)
            drawRoundRect(primary, Offset(bx, by), Size(bw, bh), androidx.compose.ui.geometry.CornerRadius(bh / 2f))
            drawText(tl, topLeft = Offset(bx + (bw - tl.size.width) / 2f, by + (bh - tl.size.height) / 2f))
        }
    }
    // Armed: held long enough — a soft ring says "slide to select"
    state.marqueeArmed?.let { p ->
        drawCircle(primary.copy(alpha = 0.16f), 28f * d, p)
        drawCircle(primary, 28f * d, p, style = Stroke(2f * d))
    }

    // Pen preview


    // Pencil preview
    if (state.pencilPoints.size > 1) {
        val p = Path()
        val pts = state.pencilPoints.map { state.toScreen(it) }
        p.moveTo(pts[0].x, pts[0].y)
        pts.drop(1).forEach { p.lineTo(it.x, it.y) }
        drawPath(p, Color(0xFF1D1B20), style = Stroke(3f * state.scale, cap = StrokeCap.Round))
    }

    // Dashed outline for the text being edited
    state.editingTextId?.let { map[it] }?.let { n ->
        polygon(n.corners().map { state.toScreen(it) }, primary, 1f * d)
    }
}



/** Edit or delete a connection (long press on it on a phone, right click on a computer). */
@Composable
private fun ConnectionMenu(state: EditorState, key: Pair<String, Int>, pos: Offset) {
    val colors = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Box(Modifier.offset { IntOffset(pos.x.roundToInt(), pos.y.roundToInt()) }) {
        app.maket.ui.components.DropdownMenu(
            expanded = state.protoMenu != null, onDismissRequest = { state.protoMenu = null },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp), containerColor = colors.surfaceContainerHigh,
        ) {
            val r = state.interactionsOf(key.first).getOrNull(key.second)
            if (r != null) androidx.compose.material3.Text(
                r.trigger.title() + " · " + state.summaryOf(r), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp).widthIn(max = 260.dp),
            )
            app.maket.ui.components.DropdownMenuItem(
                text = { androidx.compose.material3.Text(tr("Edit", "Изменить")) },
                leadingIcon = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Tune, null) },
                onClick = {
                    state.protoMenu = null
                    if (key.first !in state.selection) state.selection = setOf(key.first)
                    state.protoOpen = key
                    state.dockOpen = true
                },
            )
            app.maket.ui.components.DropdownMenuItem(
                text = { androidx.compose.material3.Text(tr("Delete", "Удалить"), color = colors.error) },
                leadingIcon = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Delete, null, tint = colors.error) },
                trailingIcon = { if (app.maket.platform.isDesktopPlatform) androidx.compose.material3.Text("Del", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant) },
                onClick = {
                    state.protoMenu = null
                    state.protoNoodle = null
                    state.removeInteraction(key.first, key.second)
                    Haptics.play(Haptic.CLICK)
                },
            )
        }
    }
}
