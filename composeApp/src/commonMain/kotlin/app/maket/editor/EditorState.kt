// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import app.maket.model.has3d
import app.maket.model.onlyScaled
import app.maket.model.unproject3d
import app.maket.model.viewOutline
import app.maket.model.viewBounds
import app.maket.model.in3d
import app.maket.model.allEffects
import app.maket.model.seesBackdrop
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextMeasurer
import app.maket.data.AppSettings
import app.maket.model.AutoLayout
import app.maket.model.Document
import app.maket.model.Fill
import app.maket.model.FillType
import app.maket.model.LayoutDirection
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.model.Pt
import app.maket.model.StrokeStyle
import app.maket.model.ZOrder
import app.maket.model.after
import app.maket.model.ancestors
import app.maket.model.applyAutoLayout
import app.maket.model.autoLayoutReorder
import app.maket.model.bounds
import app.maket.model.byId
import app.maket.model.center
import app.maket.model.copySubtrees
import app.maket.model.duplicatedAfter
import app.maket.model.corners
import app.maket.model.depth
import app.maket.model.descendantIds
import app.maket.model.rotateSubtree
import app.maket.model.applyConstraints
import app.maket.model.scaledContent
import app.maket.model.scaleKeepingFixed
import app.maket.model.resizeComponent
import app.maket.model.housed
import app.maket.model.normalizeGroups
import app.maket.model.normalized
import app.maket.model.normalizedSince
import app.maket.model.withVariables
import app.maket.model.withVariationsSynced
import app.maket.model.withoutPage
import app.maket.model.displayName
import app.maket.model.flipped
import app.maket.model.hitSelf
import app.maket.model.withCopiedMockups
import app.maket.model.isEffectivelyLocked
import app.maket.model.isEffectivelyVisible
import app.maket.model.newId
import app.maket.model.normalizeAngle
import app.maket.model.normalizeGroups
import app.maket.model.withOwnIds
import app.maket.model.normalizedPath
import app.maket.model.removeWithDescendants
import app.maket.model.reorder
import app.maket.model.rotatePoint
import app.maket.model.rotateVector
import app.maket.model.scaledInto
import app.maket.model.topLevelOf
import app.maket.model.translateSubtrees
import app.maket.model.unionBounds
import app.maket.model.withSize
import app.maket.platform.decodeImage
import app.maket.platform.nowMillis
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.tr
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlin.io.encoding.Base64
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class Tool(val shortcut: String) {
    SELECT("V"),
    HAND("H"),
    FRAME("F"),
    RECT("R"),
    ELLIPSE("O"),
    LINE("L"),
    ARROW("Shift+L"),
    POLYGON(""),
    STAR(""),
    TEXT("T"),
    PEN("P"),
    PENCIL("Shift+P"),
    ;

    val label: String
        get() = when (this) {
            SELECT -> tr("Move", "Выделение")
            HAND -> tr("Hand", "Рука")
            FRAME -> tr("Frame", "Фрейм")
            RECT -> tr("Rectangle", "Прямоугольник")
            ELLIPSE -> tr("Ellipse", "Эллипс")
            LINE -> tr("Line", "Линия")
            ARROW -> tr("Arrow", "Стрелка")
            POLYGON -> tr("Polygon", "Многоугольник")
            STAR -> tr("Star", "Звезда")
            TEXT -> tr("Text", "Текст")
            PEN -> tr("Pen", "Перо")
            PENCIL -> tr("Pencil", "Карандаш")
        }
}

enum class SelectMode {
    NORMAL, MULTI, AREA, VIEW;

    val label: String
        get() = when (this) {
            NORMAL -> tr("Select", "Выбор")
            MULTI -> tr("Select several", "Множественный выбор")
            AREA -> tr("Select by area", "Выделение областью")
            VIEW -> tr("View only", "Просмотр")
        }
}

val ShapeTools = listOf(Tool.RECT, Tool.ELLIPSE, Tool.LINE, Tool.ARROW, Tool.POLYGON, Tool.STAR)
val DrawTools = listOf(Tool.PEN, Tool.PENCIL)

/** A smart guide in world space. kind 0 = alignment line (a == b: point magnet), 1 = equal-spacing gap with [label]. */
data class Guide(val a: Offset, val b: Offset, val kind: Int = 0, val label: String? = null)

/** A selection handle: hx/hy in -1..1 tell which edges move. */
data class Handle(val rotate: Boolean, val hx: Int, val hy: Int)

enum class AlignOp { LEFT, HCENTER, RIGHT, TOP, VCENTER, BOTTOM }

object Clipboard {
    var nodes: List<Node> = emptyList()
    var roots: List<String> = emptyList()
    var images: Map<String, String> = emptyMap()
}

data class ViewTarget(val scale: Float, val offset: Offset)

const val MIN_SCALE = 0.02f
const val MAX_SCALE = 64f

/** A short card after exports and imports: what happened, where, and (for exports) a way to open it. */
class Notice(val title: String, val detail: String = "", val openable: Boolean = false)

class EditorState(initial: Document) {
    var document by mutableStateOf(initial.withOwnIds())
    var pageId by mutableStateOf(initial.pages.first().id)
    var selection by mutableStateOf<Set<String>>(emptySet())
    private var toolState by mutableStateOf(Tool.SELECT)
    var tool: Tool
        get() = toolState
        set(v) {
            toolState = v
            if (v != Tool.SELECT) cursorVariants = false
        }
    var lastShapeTool by mutableStateOf(Tool.RECT)
    var lastDrawTool by mutableStateOf(Tool.PEN)
    var scale by mutableFloatStateOf(1f)
    var offset by mutableStateOf(Offset.Zero)
    var canvasSize by mutableStateOf(Size.Zero)
    var density = 1f
    var hoverId by mutableStateOf<String?>(null)
    var editingTextId by mutableStateOf<String?>(null)
    var guides by mutableStateOf<List<Guide>>(emptyList())
    var marquee by mutableStateOf<Rect?>(null)
    /** Screen point of a long press that will turn into a selection box when the finger slides. */
    var marqueeArmed by mutableStateOf<Offset?>(null)
    var penHover by mutableStateOf<Offset?>(null)
    var pencilPoints by mutableStateOf<List<Offset>>(emptyList())
    var presenting by mutableStateOf(false)
    var spaceDown by mutableStateOf(false)
    /** The held space bar has moved the canvas: let go, it does nothing else. */
    var spaceUsed = false
    /** Z is held: a click zooms in (with Alt out), a drag zooms to what it frames, as in Figma. */
    var zoomKeyDown by mutableStateOf(false)
    /** Esc in the middle of a drag: everything goes back and the rest of the drag does nothing. */
    var dragCancelled = false
    /** The mouse pointer over the selection's handles. */
    var handlePointer by mutableStateOf<app.maket.platform.MousePointer?>(null)
    /** Files dragged onto the canvas from outside (a computer). */
    var dropFiles: ((List<app.maket.platform.DroppedFile>, Offset) -> Unit)? = null
    /** Alt / Option held over the canvas: shows distance guides. */
    var altDown by mutableStateOf(false)
    /** Command palette (Ctrl+/) */
    var quickActionsOpen by mutableStateOf(false)
    /** Plugins: which runs, which are here. */
    val plugins = app.maket.plugins.PluginDesk(this)
    /** The file colours sheet, opened from anywhere (the command palette). */
    var fileColorsOpen by mutableStateOf(false)
    /** Bumped to show the layers and pages (panel or drawer). */
    var layersRequest by mutableStateOf(0)
    /** F1: the keyboard shortcuts list */
    var shortcutsOpen by mutableStateOf(false)
    /** Gives the keyboard back to the editor (so Backspace deletes layers, not a field's text). */
    var focusEditor: (() -> Unit)? = null
    /** Cursor sub-mode: normal, add-to-selection, area (marquee) or view-only. */
    var selectMode by mutableStateOf(SelectMode.NORMAL)
    /** Variants of the cursor tool are showing above the bar. */
    var cursorVariants by mutableStateOf(false)
    /** Component library panel. */
    var libraryOpen by mutableStateOf(false)
    /** Height of the floating property dock in px (0 when closed). */
    var dockHeight by mutableStateOf(0f)
    /** Library tab: 0 components, 1 shapes, 2 icons, 3 this file. */
    var libraryTab by mutableStateOf(0)
    /** Component library kit: false = Material 3, true = iOS 26. */
    /** The kit the library shows: 0 Material 3, 1 iOS 26, 2 One UI. */
    var libraryKit by mutableStateOf(0)
    /** The icon pack shown in the library: 0 Material, 1 iOS, 2 basic; null = the one that goes with [libraryKit]. */
    var iconKit by mutableStateOf<Int?>(null)
    /** The library's “Mine” shows icons, not components. */
    var myIconsShown by mutableStateOf(false)
    /** The look icons are shown and placed in: 0 outlined, 1 rounded, 2 sharp (Material's families), and whether they are filled. */
    var iconFamily by mutableStateOf(0)
    var iconFill by mutableStateOf(false)
    var libraryIos: Boolean
        get() = libraryKit == 1
        set(v) { libraryKit = if (v) 1 else 0 }
    /** The library keeps its place between openings (per kit and tab), and its category. */
    /** The layers list keeps its place between openings. */
    /** Layers panel: which containers are open (kept while the file is open, panel closed or not). */
    val layersOpen = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()
    val layersList = androidx.compose.foundation.lazy.LazyListState()
    val libraryGrids = HashMap<String, androidx.compose.foundation.lazy.grid.LazyGridState>()
    fun libraryGrid(key: String) = libraryGrids.getOrPut(key) { androidx.compose.foundation.lazy.grid.LazyGridState() }
    var libraryCategory by mutableStateOf<app.maket.editor.LibCategory?>(null)
    var libraryQuery by mutableStateOf("")
    var multiSelect: Boolean
        get() = selectMode == SelectMode.MULTI
        set(v) {
            selectMode = if (v) SelectMode.MULTI else if (selectMode == SelectMode.MULTI) SelectMode.NORMAL else selectMode
        }
    /** True while a finger / mouse is dragging on the canvas — floating panels step aside. */
    var interacting by mutableStateOf(false)
    /** True while the canvas is being panned with the middle mouse button. */
    var panning by mutableStateOf(false)
    /** Phone property dock: open only when the user asks for it. */
    var dockOpen by mutableStateOf(false)
    var dockSection by mutableStateOf<Section?>(null)
    /** Asked for by a command: the panel of a computer brings this section into view. */
    var sectionAsk by mutableStateOf<Pair<Section, Int>?>(null)
    /** Vector point editing (double tap a path). */
    var editingPathId by mutableStateOf<String?>(null)
    /** Selected point while editing a vector. */
    var editingPoint by mutableStateOf<Int?>(null)
    /** Points picked together while editing a vector (Figma: several points or sides at once). */
    var editingPoints by mutableStateOf<Set<Int>>(emptySet())
    /** Skew / perspective session for the current selection (rebuilt from its starting shapes). */
    var distort: DistortSession? by mutableStateOf(null)
    /** Prototype mode (Figma's Prototype tab): connections on the canvas, interactions in the panel. */
    var prototypeMode by mutableStateOf(false)
    /** The interaction open in the details editor: its layer and index. */
    var protoOpen by mutableStateOf<Pair<String, Int>?>(null)
    /** The layer whose ⊕ was tapped: a strip of frames to connect it to is open. */
    var protoPick by mutableStateOf<String?>(null)
    /** The connection picked on the canvas (Delete removes it). */
    var protoNoodle by mutableStateOf<Pair<String, Int>?>(null)
    /** A connection's menu (long press / right click): the connection and where on screen. */
    var protoMenu by mutableStateOf<Pair<Pair<String, Int>, Offset>?>(null)
    /** The connection under the mouse (layer id and index), highlighted like in Figma. */
    var protoHover by mutableStateOf<Pair<String, Int>?>(null)
    /** The mouse is over something of prototype mode (a connection, the ⊕, a flow badge). */
    var protoCursor by mutableStateOf(false)
    /** A connection being dragged out on the canvas. */
    var protoDrag by mutableStateOf<ProtoDrag?>(null)
    /** Where on screen the canvas draws its prototype badges (flow starts), for taps on them. */
    var protoBadges: List<Pair<androidx.compose.ui.geometry.Rect, String>> = emptyList()
    /** Play mode starts from this frame (a flow's start) — used once. */
    var playStart: String? = null
    /** The last interaction set up: a new one starts as a copy of it (like Figma). */
    var protoTemplate: app.maket.model.Reaction? = null
    /** Dev mode: code (CSS / HTML) in the properties instead of design controls. */
    var devMode by mutableStateOf(false)
    var devAdaptive by mutableStateOf(true)
    var htmlPreviewId by mutableStateOf<String?>(null)
    /** Dev mode code editor: layer id, and whether it edits the frame's HTML page (else the layer's CSS). */
    var codeEditor by mutableStateOf<Pair<String, Boolean>?>(null)
    /** The "exported" card: what was saved and where. */
    var notice by mutableStateOf<Notice?>(null)
    /** Bulk rename of the selection is open. */
    var renamingMany by mutableStateOf(false)
    /** Corner highlighted in the Corners section (per-corner radius). */
    var cornerFocus by mutableStateOf<Int?>(null)
    /** W/H fields keep proportions (the chain between them). */
    /** The chain is per layer (like Figma): on when every selected layer keeps its proportions. */
    val lockAspect: Boolean get() = selectedNodes.let { l -> l.isNotEmpty() && l.all { it.lockAspect } }
    fun toggleLockAspect() { val on = !lockAspect; updateSelected { it.copy(lockAspect = on) } }
    /** Shape builder session (regions made by overlapping shapes and lines). */
    var shapeBuilder by mutableStateOf<ShapeBuilderSession?>(null)
    /** Space covered by floating chrome, in px — used when fitting content to the screen. */
    var insetTop = 0f
    var insetBottom = 0f
    var contextMenuAt by mutableStateOf<Offset?>(null)

    /** Layer whose rename dialog is open. */
    var renamingId by mutableStateOf<String?>(null)
    var activeOverlay by mutableStateOf<String?>(null) // live label (size / angle) shown while dragging
    var settings by mutableStateOf(AppSettings())
    var canUndo by mutableStateOf(false)
    var canRedo by mutableStateOf(false)
    /** When set, the canvas animates the viewport to this target with a spring. */
    var viewTarget by mutableStateOf<ViewTarget?>(null)

    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Messages whose snackbar offers "Undo" (deletions). */
    val undoableMessages = mutableSetOf<String>()
    val imageCache = ImageCache()
    var measurer: TextMeasurer? = null
    var initialFitDone = false

    private val undoStack = ArrayDeque<Document>()
    private val redoStack = ArrayDeque<Document>()
    private var coalesceKey: String? = null
    private var coalesceTime = 0L
    private var coalescePress = -1

    val page: Page get() = document.pages.firstOrNull { it.id == pageId } ?: document.pages.first()
    /** The layers as they are seen: in Motion mode, at the moment its timeline stands at. The design itself: [Page.nodes] of [page]. */
    val nodes: List<Node> get() = if (resting.intValue > 0) page.nodes else motion.moment?.nodes ?: page.nodes
    val nodeMap: Map<String, Node> by derivedStateOf { if (nodes === page.nodes) restMap else nodes.byId() }
    val tree: Map<String?, List<Node>> by derivedStateOf { if (nodes === page.nodes) restTree else buildTree(nodes) }
    val selectedNodes: List<Node> by derivedStateOf { nodes.filter { it.id in selection } }

    /** The Motion mode: a timeline, its keys, and the page at a moment of it. */
    val motion = MotionDesk(this)
    /** The design, whatever moment is seen. */
    val restMap: Map<String, Node> by derivedStateOf { page.nodes.byId() }
    val restTree: Map<String?, List<Node>> by derivedStateOf { buildTree(page.nodes) }
    /** What the canvas paints: the same, or the next frame of a timeline that plays. */
    val drawnTree: Map<String?, List<Node>> by derivedStateOf { motion.playingNodes?.let { buildTree(it) } ?: tree }
    val drawnMap: Map<String, Node> by derivedStateOf { motion.playingNodes?.byId() ?: nodeMap }

    @PublishedApi internal val resting = androidx.compose.runtime.mutableIntStateOf(0)

    /** For what goes by the design and not by the moment seen (copies, components, the order of layers): [nodes] is the design meanwhile. */
    inline fun <T> atRest(f: () -> T): T { resting.intValue++; try { return f() } finally { resting.intValue-- } }

    /** A list made from [nodes], as the design and its keys. */
    private fun own(list: List<Node>): List<Node> = if (resting.intValue > 0 || motion.moment == null) list else motion.unpose(list)
    val selectionBounds: Rect? by derivedStateOf { unionBounds(selectedNodes) }
    /** The selection's box as it shows on the canvas (3D layers: what they look like, not their flat size). */
    val selectionViewBounds: Rect? by derivedStateOf {
        val map = nodeMap
        val sel = selectedNodes
        if (sel.none { map.in3d(it) }) selectionBounds
        else sel.map { map.viewBounds(it) }.reduceOrNull { a, b -> Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom)) }
    }
    /** Whether any layer on the page blurs what's behind it (only then must the renderer remember painted layers). */
    val hasBackdropBlur: Boolean by derivedStateOf {
        page.nodes.any { n -> n.effects.any { it.seesBackdrop() } }
    }

    fun toast(text: String) {
        messages.tryEmit(text)
    }

    /** Nobody holds this one: it works on a copy of a design (for a plugin), so nothing is felt. */
    var quiet = false
    fun felt(kind: Haptic) { if (!quiet) Haptics.play(kind) }

    /** A tip: shown only while tips are on in settings. */
    fun tip(text: String) {
        if (app.maket.ui.Tips.enabled) messages.tryEmit(text)
    }

    // ------------------------------------------------------------------ viewport

    fun toWorld(screen: Offset): Offset = (screen - offset) / scale
    fun toScreen(world: Offset): Offset = world * scale + offset

    fun zoomAt(newScale: Float, focal: Offset) {
        val s = newScale.coerceIn(MIN_SCALE, MAX_SCALE)
        val w = toWorld(focal)
        scale = s
        offset = focal - w * s
    }

    fun zoomBy(factor: Float, focal: Offset = canvasCenter()) = zoomAt(scale * factor, focal)

    fun canvasCenter() = Offset(canvasSize.width / 2f, canvasSize.height / 2f)

    fun panBy(delta: Offset) {
        offset += delta
    }

    private fun applyView(s: Float, o: Offset, animate: Boolean) {
        if (animate) viewTarget = ViewTarget(s, o) else {
            viewTarget = null
            scale = s
            offset = o
        }
    }

    /** [covered]: a part of the canvas something lies over (a plugin's window): the biggest place beside it is taken, if there is a fair one. */
    fun zoomToRect(rect: Rect?, maxScale: Float = 2f, animate: Boolean = true, covered: Rect? = null) {
        if (canvasSize.width <= 0f || canvasSize.height <= 0f) return
        if (rect == null || rect.width <= 0f && rect.height <= 0f) {
            applyView(1f, canvasCenter() - (rect?.center ?: Offset.Zero), animate)
            return
        }
        val side = 24f * density
        val pad = insetTop + 24f * density
        // The property sheet, when it's up, covers the bottom too: aim above it (the selection never lands under it)
        val dock = if (selection.isNotEmpty() && dockOpen && dockHeight > 0f) dockHeight + 16f * density else 0f
        val bottomPad = max(insetBottom, dock) + 24f * density
        val free = Rect(side, pad, max(side + 1f, canvasSize.width - side), max(pad + 1f, canvasSize.height - bottomPad))
        fun fit(r: Rect) = min(r.width / max(rect.width, 1f), r.height / max(rect.height, 1f)).coerceIn(MIN_SCALE, maxScale)
        val least = 120f * density
        val room = covered?.takeIf { it.overlaps(free) }?.let { w ->
            listOf(Rect(free.left, free.top, w.left - side, free.bottom), Rect(w.right + side, free.top, free.right, free.bottom), Rect(free.left, free.top, free.right, w.top - side), Rect(free.left, w.bottom + side, free.right, free.bottom))
                .filter { it.width >= least && it.height >= least }.maxWithOrNull(compareBy({ fit(it) }, { it.width * it.height }))
        } ?: free
        val s = fit(room)
        applyView(s, room.center - rect.center * s, animate)
    }

    /** Pans (animated) so the selection is fully visible, e.g. after the property dock opens. */
    /** Pans (and if needed zooms out) so the selection sits in the free area between [top] and [bottom] insets. */
    fun ensureSelectionVisible(top: Float = insetTop, bottom: Float = 24f * density) {
        val b = selectionBounds ?: return
        if (canvasSize.width <= 0f) return
        val m = 16f * density
        val areaTop = top + m
        val areaBottom = canvasSize.height - bottom - m
        val areaH = areaBottom - areaTop
        if (areaH < 40f * density) return
        var sc = scale
        val needW = b.width * sc
        val needH = b.height * sc
        if (needW > canvasSize.width - 2 * m || needH > areaH) {
            sc = min((canvasSize.width - 2 * m) / b.width.coerceAtLeast(1f), areaH / b.height.coerceAtLeast(1f)).coerceIn(0.02f, scale)
        }
        // Where the selection lands with the new scale and the current centre of the view
        val c = canvasCenter()
        val wc = toWorld(c)
        val off = c - wc * sc
        fun sx(x: Float) = x * sc + off.x
        fun sy(y: Float) = y * sc + off.y
        var dx = 0f
        var dy = 0f
        val l = sx(b.left); val r = sx(b.right); val t = sy(b.top); val btm = sy(b.bottom)
        if (l < m) dx = m - l else if (r > canvasSize.width - m) dx = canvasSize.width - m - r
        if (t < areaTop) dy = areaTop - t else if (btm > areaBottom) dy = areaBottom - btm
        if (dx != 0f || dy != 0f || sc != scale) viewTarget = ViewTarget(sc, off + Offset(dx, dy))
    }

    fun zoomToFit(animate: Boolean = true) = zoomToRect(unionBounds(nodes.filter { it.parentId == null && it.visible }), animate = animate)
    /** N / Shift+N: next / previous top-level frame, selected and zoomed to. */
    fun jumpFrame(dir: Int) {
        val frames = tree[null].orEmpty().filter { it.type == NodeType.FRAME && it.visible }.sortedWith(compareBy({ it.y }, { it.x }))
        if (frames.isEmpty()) return
        val cur = frames.indexOfFirst { it.id in selection }
        val next = frames[((if (cur < 0) (if (dir > 0) -1 else 0) else cur) + dir).mod(frames.size)]
        selection = setOf(next.id)
        zoomToRect(next.bounds(), 4f)
    }

    fun zoomToSelection() = selectionBounds?.let { zoomToRect(it, 8f) } ?: zoomToFit()
    fun zoomTo100() {
        val c = canvasCenter()
        val w = toWorld(c)
        applyView(1f, c - w, true)
    }

    fun zoomByAnimated(factor: Float) {
        val c = canvasCenter()
        // Pressed again before it got there: from where it is going, not from where it is
        val from = viewTarget ?: ViewTarget(scale, offset)
        val s = (from.scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
        val w = (c - from.offset) / from.scale
        applyView(s, c - w * s, true)
    }

    /** Measures every text layer of every page (needed after opening files made without a text measurer). */
    fun refitTexts() = atRest {
        if (measurer == null) return
        document = document.copy(pages = document.pages.map { p -> p.copy(nodes = fitTexts(p.nodes).normalized()) })
    }

    private fun setGuidesWithFeedback(g: List<Guide>) {
        // A light tick each time the drag clicks onto a new guide (edge, centre, spacing), like a detent
        val was = guides.map { it.kind to it.label }.toSet() + guides.map { it.a }.toSet()
        val now = g.map { it.kind to it.label }.toSet() + g.map { it.a }.toSet()
        if (g.isNotEmpty() && (guides.isEmpty() || !was.containsAll(now))) Haptics.play(Haptic.TICK)
        guides = g
    }

    // ------------------------------------------------------------------ history & mutation

    private fun updateFlags() {
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
    }

    fun checkpoint() {
        undoStack.addLast(document)
        if (undoStack.size > 150) undoStack.removeFirst()
        redoStack.clear()
        coalesceKey = null
        updateFlags()
    }

    /** What [f] does with several changes is one step to undo; none at all if nothing came of it. */
    fun <T> oneStep(f: () -> T): T {
        val was = document
        val out = f()
        val at = undoStack.indexOfLast { it === was }
        if (at >= 0) {
            while (undoStack.size > at + 1) undoStack.removeLast()
            if (document.pages == was.pages && document.copy(updatedAt = was.updatedAt) == was) undoStack.removeLast()
        }
        updateFlags()
        return out
    }

    fun undo() {
        finishTextEditing()
        val prev = undoStack.removeLastOrNull() ?: return
        Haptics.play(Haptic.TICK)
        redoStack.addLast(document)
        document = prev
        // The next change starts a step of its own (never merged into the one just undone)
        coalesceKey = null
        // Corner points belong to the step just undone or redone
        distort = null
        fixState()
        updateFlags()
    }

    fun redo() {
        finishTextEditing()
        val next = redoStack.removeLastOrNull() ?: return
        Haptics.play(Haptic.TICK)
        undoStack.addLast(document)
        document = next
        coalesceKey = null
        // Corner points belong to the step just undone or redone
        distort = null
        fixState()
        updateFlags()
    }

    // Smooth mouse-wheel scrolling and zooming: wheel steps are queued and played out over a few frames
    private val glideX = app.maket.ui.components.GlideWay()
    private val glideY = app.maket.ui.components.GlideWay()
    private val glideZoom = app.maket.ui.components.GlideWay()
    private var wheelZoomAt = Offset.Zero
    var wheelKick by mutableStateOf(0)
    fun wheelPanBy(d: Offset, soft: Boolean = false) {
        viewTarget = null
        if (d.x != 0f) glideX.add(d.x, soft)
        if (d.y != 0f) glideY.add(d.y, soft)
        wheelKick++
    }
    fun wheelZoom(factor: Float, at: Offset, soft: Boolean = false) { viewTarget = null; glideZoom.add(kotlin.math.ln(factor), soft); wheelZoomAt = at; wheelKick++ }

    /** The hand is on the canvas: nothing glides on by itself. */
    fun stopGlide() { viewTarget = null; glideX.stop(); glideY.stop(); glideZoom.stop() }

    /** Plays out a slice of the queued wheel motion; false when nothing is left. */
    fun wheelStep(dt: Float = 1f / 60f): Boolean {
        val d = Offset(glideX.step(dt, 0.4f), glideY.step(dt, 0.4f))
        if (d != Offset.Zero) panBy(d)
        val z = glideZoom.step(dt, 0.0015f)
        if (z != 0f) zoomAt(scale * kotlin.math.exp(z), wheelZoomAt)
        return glideX.left != 0f || glideY.left != 0f || glideZoom.left != 0f
    }

    /** Tab / Shift+Tab: the next or previous layer beside the selected one. */
    fun selectSibling(dir: Int) {
        val cur = selectedNodes.singleOrNull() ?: return
        val sibs = nodes.filter { it.parentId == cur.parentId && it.visible }
        if (sibs.size < 2) return
        val i = sibs.indexOfFirst { it.id == cur.id }
        selection = setOf(sibs[(i + dir + sibs.size) % sibs.size].id)
    }

    /** Desktop property panel: sections folded away (rare ones start folded). */
    var foldedSections by mutableStateOf(setOf(Section.DISTORT, Section.ARRANGE, Section.COLORS))

    /** Variations of the page (same layout, own look): the sheet is open. */
    var variationsOpen by mutableStateOf(false)

    /** The list of actions, and find and replace: open sheets. */
    var stepsOpen by mutableStateOf(false)
    var findOpen by mutableStateOf(false)

    /** Changes the app's settings from inside the editor (set by the screen). */
    var changeSettings: ((AppSettings) -> AppSettings) -> Unit = {}

    /** Every state of the file the history has, oldest first, and which of them is on the screen. */
    fun historyDocs(): Pair<List<Document>, Int> = (undoStack + document + redoStack.reversed()) to undoStack.size

    /** Goes to the [i]-th state of [historyDocs] at once. */
    fun goToStep(i: Int) {
        finishTextEditing()
        while (undoStack.size > i) { redoStack.addLast(document); document = undoStack.removeLast() }
        while (undoStack.size < i && redoStack.isNotEmpty()) { undoStack.addLast(document); document = redoStack.removeLast() }
        distort = null
        fixState()
        updateFlags()
    }

    /** [doc] with its texts measured again and its rows laid out (after a change on several pages). */
    fun refitted(doc: Document): Document = doc.copy(pages = doc.pages.map { p -> if (document.pages.any { it.nodes === p.nodes }) p else p.copy(nodes = fitTexts(p.nodes).normalized()) })

    /** Picks a layer wherever it is and brings it into view. */
    fun showLayer(page: String, id: String) {
        if (page != pageId) pageId = page
        selection = setOf(id)
        zoomToRect(selectionBounds?.inflate(40f), 3f)
    }

    /** Version history: open sheet. */
    var versionsOpen by mutableStateOf(false)

    /** Brings back an earlier version of this file (Undo returns to the current one). */
    fun restoreVersion(old: Document) {
        finishTextEditing()
        checkpoint()
        document = old.copy(id = document.id, name = document.name)
        fixState()
        selection = emptySet()
        toast(tr("Version restored — Undo brings your latest back", "Версия восстановлена — «Отменить» вернёт последнюю"))
        Haptics.play(Haptic.CONFIRM)
    }

    private fun fixState() {
        if (document.pages.none { it.id == pageId }) pageId = document.pages.first().id
        val ids = page.nodes.map { it.id }.toSet()
        selection = selection.filter { it in ids }.toSet()
        coalesceKey = null
    }

    /** Replaces nodes of the current page without touching history. */
    fun setNodes(list: List<Node>) = store(own(list))

    private fun store(list: List<Node>) {
        val pid = pageId
        // Instances follow their main component (Figma), here and on the other pages
        val lookup = subLookup(list)
        val synced = syncComponents(page.nodes, list, ::fitTexts, lookup)
        val next = (synced?.first ?: list).withVariables(document.varModes, document.colorVars)
        val changed = synced?.second
        val before = document.pages
        val pages = before.map {
            when {
                it.id == pid -> it.copy(nodes = next)
                changed != null && it.nodes.any { n -> n.mainId != null && n.mainId in changed } -> it.copy(nodes = it.nodes.syncedWith(changed, ::fitTexts, lookup).normalized())
                else -> it
            }
        }
        // Variations of this page (or the page it is a variation of) take the same layout
        document = document.copy(
            pages = pages.withVariationsSynced(pid, before, document.varModes, document.colorVars).let { l ->
                // (what was taken out of a component or a variation may have held layers put there by hand)
                if (l.size != before.size) l else l.mapIndexed { i, p -> if (p.id == pid || p.nodes === before[i].nodes) p else p.nodes.housed().normalizeGroups().let { if (it === p.nodes) p else p.copy(nodes = it) } }
            },
            updatedAt = nowMillis(),
        )
    }

    fun commit(list: List<Node>, record: Boolean = true) {
        if (record) checkpoint()
        val whole = own(list).withoutLoops(document.pages.flatMap { if (it.id == pageId) emptyList() else it.nodes })
        val laid = fitTexts(whole).normalizedSince(page.nodes)
        store(laid.housed())
        rememberTextStyle()
    }

    /** The type of the last text the user set up by hand (not a component's own labels). */
    private var lastTextStyle: Node? = null

    private fun rememberTextStyle() {
        val n = selection.singleOrNull()?.let { nodeMap[it] } ?: return
        if (n.type != NodeType.TEXT || n.part != null || n.libKey != null) return
        lastTextStyle = n
    }

    /**
     * Whether a change under [key] belongs to the step already in the history: the same control is still held (however
     * long), or its last change was a moment ago. A new pull of the same slider is a new step.
     */
    private fun goesOn(key: String, now: Long): Boolean {
        val hand = app.maket.ui.components.Hand
        val same = key == coalesceKey && if (hand.held) hand.press == coalescePress else now - coalesceTime < 1200
        coalescePress = hand.press
        return same
    }

    /** A change to the file itself (variables…), one undo step ([key]: rapid edits merge); bound colours follow on every page. */
    fun commitDocument(doc: app.maket.model.Document, key: String? = null) {
        val now = nowMillis()
        val record = key == null || !goesOn(key, now)
        if (record) checkpoint()
        coalesceKey = key
        coalesceTime = now
        document = doc.copy(pages = doc.pages.map { p -> p.copy(nodes = p.nodes.withVariables(doc.varModes, doc.colorVars)) }, updatedAt = nowMillis())
    }

    /** Commit that merges rapid edits of the same property (sliders, typing) into one undo step. */
    fun commitCoalesced(key: String, list: List<Node>) {
        val now = nowMillis()
        val record = !goesOn(key, now)
        if (record) checkpoint()
        coalesceKey = key
        coalesceTime = now
        store(fitTexts(own(list)).normalizedSince(page.nodes))
        rememberTextStyle()
    }

    /** A look set for a whole text is set for all of it: parts that had their own take it too. */
    private fun Node.evened(was: Node): Node {
        if (spans.isEmpty() || type != NodeType.TEXT || spans !== was.spans) return this
        val out = spans.map { s ->
            s.copy(
                weight = s.weight.takeIf { fontWeight == was.fontWeight }, italic = s.italic.takeIf { italic == was.italic }, size = s.size.takeIf { fontSize == was.fontSize },
                color = s.color.takeIf { fills == was.fills }, decoration = s.decoration.takeIf { textDecoration == was.textDecoration }, spacing = s.spacing.takeIf { letterSpacing == was.letterSpacing },
                family = s.family.takeIf { fontFamily == was.fontFamily && font == was.font }, font = s.font.takeIf { fontFamily == was.fontFamily && font == was.font },
            )
        }.filter { !it.isPlain }
        return if (out == spans) this else copy(spans = out)
    }

    fun updateSelected(key: String? = null, f: (Node) -> Node) {
        if (selection.isEmpty()) return
        val list = nodes.map { if (it.id in selection) f(it).evened(it) else it }
        if (key != null) commitCoalesced(key, list) else commit(list)
    }

    fun updateNode(id: String, key: String? = null, f: (Node) -> Node) {
        val list = nodes.map { if (it.id == id) f(it).evened(it) else it }
        if (key != null) commitCoalesced(key, list) else commit(list)
    }

    fun updatePage(key: String, f: (Page) -> Page) {
        val now = nowMillis()
        if (!goesOn(key, now)) checkpoint()
        coalesceKey = key
        coalesceTime = now
        val pid = pageId
        document = document.copy(pages = document.pages.map { if (it.id == pid) f(it) else it }, updatedAt = now)
    }

    fun fitTexts(list: List<Node>): List<Node> {
        val m = measurer ?: return list
        return list.map { n ->
            if (n.type != NodeType.TEXT) n
            else {
                // Unchanged text layers are the same objects as before: their measurement is reused
                // (re-measuring every text on each drag frame was a big part of the lag with many layers)
                val r = m.layoutNodeCached(n)
                val nw = if (n.autoWidth) r.size.width.toFloat() else n.w
                val nh = r.tall(n)
                if (nw != n.w || nh != n.h) n.copy(w = nw, h = nh) else n
            }
        }
    }

    // ------------------------------------------------------------------ hit testing

    /** A point as the children of [this] see it: through its 3D, if it is turned (off the plane: nowhere). */
    private fun Node.childWorld(p: Offset): Offset = if (!has3d()) p else unproject3d(p) ?: Offset(1e9f, 1e9f)

    private fun hitTolerance(touch: Boolean) = (if (touch) 10f else 4f) * density / scale

    fun frameLabelRect(frame: Node): Rect {
        val h = 20f * density / scale
        return Rect(frame.x, frame.y - h, frame.x + max(frame.w, 48f * density / scale), frame.y)
    }

    /** How wide the screens' names came out on the canvas, in pixels (filled in as they are drawn). */
    internal val frameNameWidths = HashMap<String, Float>()

    /** Whether [world] is on the name written over a screen: the words themselves, not the empty place beside them. */
    fun onFrameName(n: Node, world: Offset): Boolean {
        if (!settings.showFrameNames || n.type != NodeType.FRAME || n.parentId != null || n.rotation != 0f) return false
        val r = frameLabelRect(n)
        val w = frameNameWidths[n.id]?.let { (it + 6f * density) / scale } ?: r.width
        return r.copy(right = min(r.right, r.left + w)).contains(world)
    }

    /** A device mockup is only its body: what is inside the screen is touched through it. */
    private fun throughMockup(n: Node, world: Offset): Boolean = n.mockOf?.let { nodeMap[it] }?.hitSelf(world, 0f) == true

    /** Deepest visible, unlocked node under [world]. */
    fun hitTest(world: Offset, touch: Boolean): Node? {
        val tol = hitTolerance(touch)
        val map = nodeMap
        val t = tree
        if (settings.showFrameNames) {
            t[null].orEmpty().asReversed().forEach { n ->
                if (n.type == NodeType.FRAME && n.visible && !n.locked && n.rotation == 0f && (if (touch) frameLabelRect(n).contains(world) else onFrameName(n, world))) return n
            }
        }
        fun visit(children: List<Node>, world: Offset): Node? {
            for (n in children.asReversed()) {
                if (!n.visible || n.locked) continue
                when (n.type) {
                    NodeType.FRAME -> {
                        val inside = n.hitSelf(world, 0f)
                        if (!n.clip || inside) {
                            val c = visit(t[n.id].orEmpty(), n.childWorld(world))
                            if (c != null) return c
                        }
                        if (inside) {
                            val kids = t[n.id].orEmpty()
                            return if (n.parentId == null && kids.isNotEmpty()) null else n
                        }
                    }
                    NodeType.GROUP -> {
                        val c = visit(t[n.id].orEmpty(), n.childWorld(world))
                        if (c != null) return c
                    }
                    else -> if (n.hitSelf(world, tol) && !throughMockup(n, world)) return n
                }
            }
            return null
        }
        val hit = visit(t[null].orEmpty(), world)
        return hit?.takeIf { !map.isEffectivelyLocked(it) }
    }

    /**
     * Maps a raw hit to what a click should select, Figma style: groups and nested frames are picked
     * as a whole; children of top-level frames are picked directly; once you are inside a container
     * (something in it is selected), its siblings are picked at that depth. Ctrl/⌘ picks the deepest layer.
     */
    fun selectable(hit: Node, deep: Boolean): Node {
        if (deep) return hit
        val map = nodeMap
        val path = map.ancestors(hit).reversed() + hit // top → hit
        var depth = if (path.size > 1 && path[0].type == NodeType.FRAME && path[0].parentId == null) 1 else 0
        // Already working inside a container on this path? Stay at that depth.
        selection.forEach { sid ->
            val s = map[sid] ?: return@forEach
            val pi = path.indexOfFirst { it.id == s.parentId }
            if (pi >= 0) depth = maxOf(depth, pi + 1)
        }
        return path[depth.coerceAtMost(path.lastIndex)]
    }

    /** Whether the canvas looks dark when no page colour is set (follows the app theme). */
    var canvasIsDark by mutableStateOf(false)

    /** Colour visible at [world]: the top-most opaque fill under the point, else the page. */
    fun backgroundAt(world: Offset): Long {
        val t = tree
        fun visit(children: List<Node>, world: Offset): Long? {
            for (n in children.asReversed()) {
                if (!n.visible || n.type == NodeType.TEXT) continue
                val inside = n.hitSelf(world, 0f)
                if (n.isContainer && (!n.clip || inside)) visit(t[n.id].orEmpty(), n.childWorld(world))?.let { return it }
                if (inside) {
                    val f = n.fills.lastOrNull { it.visible } ?: continue
                    val c = if (f.type == FillType.SOLID) f.color else f.stops.firstOrNull()?.color ?: f.color
                    if (((c ushr 24) and 0xFF) >= 0x80L) return c
                }
            }
            return null
        }
        return visit(t[null].orEmpty(), world) ?: page.background.takeIf { it != 0L } ?: if (canvasIsDark) 0xFF1E1E1E else 0xFFF0F0F0
    }

    /** The bottom bar's setup sheet. */
    var barSetupOpen by mutableStateOf(false)
    /** "Back" would close the properties now: they are open on a phone and nothing newer is in hand. */
    val backIsDocks: Boolean get() = dockOpen && selection.isNotEmpty() && !prototypeMode && !presenting && editingTextId == null && contextMenuAt == null && !libraryOpen &&
        shapeBuilder == null && editingPathId == null && tool == Tool.SELECT

    /** Everything that can be done now, as a sheet (the bar's "⋯"). */
    var allActionsOpen by mutableStateOf(false); private set
    fun openAllActions() { allActionsOpen = true }
    fun closeAllActions() { allActionsOpen = false }

    /** Which of the layer's paints (fills or strokes) shows its gradient handles on the canvas. */
    var gradientIndex by mutableStateOf(-1)

    /** Active eyedropper: the next tap on the canvas picks a colour and hands it here. */
    var eyedropper by mutableStateOf<((Long) -> Unit)?>(null)
    /** While picking a background to remove: photos show (and give) their own pixels, not the keyed ones. */
    var eyedropperRaw by mutableStateOf(false)

    /** Colour under [world] for the eyedropper: top-most visible fill, text included. */
    fun colorAt(world: Offset): Long {
        // The real pixel: draw the page into a 1×1 picture at that spot (images, gradients, effects, blending — all of it)
        renderedColorAt(world)?.let { return it }
        val t = tree
        fun visit(children: List<Node>, world: Offset): Long? {
            for (n in children.asReversed()) {
                if (!n.visible) continue
                val inside = if (n.type == NodeType.TEXT) n.hitSelf(world, 0f) else n.hitSelf(world, 0f)
                if (n.isContainer && (!n.clip || inside)) visit(t[n.id].orEmpty(), n.childWorld(world))?.let { return it }
                if (inside) {
                    val f = n.fills.lastOrNull { it.visible }
                    if (f != null) return if (f.type == FillType.SOLID) f.color else f.stops.firstOrNull()?.color ?: f.color
                    n.strokes.lastOrNull { it.visible }?.let { return it.color }
                }
            }
            return null
        }
        return visit(t[null].orEmpty(), world) ?: page.background.takeIf { it != 0L } ?: if (canvasIsDark) 0xFF1E1E1E else 0xFFF0F0F0
    }

    private fun renderedColorAt(world: Offset): Long? = pixelsAround(world, 1)?.let { it[0].toLong() and 0xFFFFFFFFL }

    /** The [n] × [n] screen pixels around [world], as the page really paints them (ARGB, row by row). */
    fun pixelsAround(world: Offset, n: Int): IntArray? = runCatching {
        val m = measurer ?: return null
        val bmp = androidx.compose.ui.graphics.ImageBitmap(n, n)
        val canvas = androidx.compose.ui.graphics.Canvas(bmp)
        val bg = (page.background.takeIf { it != 0L } ?: if (canvasIsDark) 0xFF1E1E1E else 0xFFF0F0F0).toColor()
        // Sample a little zoomed in, so thin lines and edges read correctly
        val k = scale.coerceAtLeast(1f)
        val half = n / 2f / k
        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(
            androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr, canvas, androidx.compose.ui.geometry.Size(n.toFloat(), n.toFloat()),
        ) {
            drawRect(bg)
            translate(-world.x * k + n / 2f, -world.y * k + n / 2f) {
                scale(k, k, Offset.Zero) {
                    val env = RenderEnv(m, document.images, imageCache, pages = document.pages, background = bg, pixelScale = k, cacheBackdrops = false, rawPhotos = eyedropperRaw, photos = 2,
                        view = Rect(world.x - half, world.y - half, world.x + half, world.y + half))
                    drawNodes(tree[null].orEmpty(), tree, env)
                }
            }
        }
        IntArray(n * n).also { app.maket.platform.readPixelsArgb(bmp, it, 0, 0, n, n) }
    }.getOrNull()

    fun isDarkAt(world: Offset): Boolean {
        val c = backgroundAt(world)
        val r = ((c shr 16) and 0xFF) / 255f
        val g = ((c shr 8) and 0xFF) / 255f
        val b = (c and 0xFF) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b < 0.5f
    }

    /** Everything under [world], top-most first (leaf layers and frames that have no children). */
    fun hitTestAll(world: Offset, touch: Boolean): List<Node> {
        val tol = hitTolerance(touch)
        val t = tree
        val out = mutableListOf<Node>()
        fun visit(children: List<Node>, world: Offset) {
            for (n in children.asReversed()) {
                if (!n.visible || n.locked) continue
                when (n.type) {
                    NodeType.FRAME -> {
                        val inside = n.hitSelf(world, 0f)
                        if (!n.clip || inside) visit(t[n.id].orEmpty(), n.childWorld(world))
                        if (inside && !(n.parentId == null && t[n.id].orEmpty().isNotEmpty())) out += n
                    }
                    NodeType.GROUP -> visit(t[n.id].orEmpty(), n.childWorld(world))
                    else -> if (n.hitSelf(world, tol) && !throughMockup(n, world)) out += n
                }
            }
        }
        visit(t[null].orEmpty(), world)
        return out
    }

    /**
     * A tap on something already selected: go one level deeper if it is a container,
     * otherwise pick the next layer underneath (like clicking again in Figma).
     */
    fun tapAgain(world: Offset, touch: Boolean): Boolean {
        val map = nodeMap
        val current = selection.singleOrNull()?.let { map[it] } ?: return false
        val raw = hitTest(world, touch) ?: return false
        val path = map.ancestors(raw).reversed() + raw
        val ci = path.indexOfFirst { it.id == current.id }
        if (ci >= 0 && ci < path.lastIndex) {
            selection = setOf(path[ci + 1].id)
            Haptics.play(Haptic.TICK)
            return true
        }
        // A leaf: cycle to what lies behind it
        val hits = hitTestAll(world, touch)
        if (hits.size < 2) return false
        val at = hits.indexOfFirst { h -> h.id == current.id || (listOf(h) + map.ancestors(h)).any { it.id == current.id } }
        for (k in 1 until hits.size) {
            val next = hits[(maxOf(at, 0) + k) % hits.size]
            val pick = selectable(next, false).let { if (it.id == current.id) next else it }
            if (pick.id != current.id) {
                selection = setOf(pick.id)
                Haptics.play(Haptic.TICK)
                return true
            }
        }
        return false
    }

    /**
     * The frame new or moved layers go into at [world]: the deepest visible, unlocked frame there — never one inside a
     * library component or an instance (their insides are theirs, like in Figma), so nothing lands in a button.
     */
    fun frameAt(world: Offset, exclude: Set<String>): Node? {
        val map = nodeMap
        fun sealed(n: Node): Boolean = (listOf(n) + map.ancestors(n)).any { it.libKey != null || it.mainId != null }
        return nodes.filter {
            it.type == NodeType.FRAME && it.id !in exclude && map.isEffectivelyVisible(it) &&
                !map.isEffectivelyLocked(it) && it.hitSelf(world, 0f) && !sealed(it)
        }.maxByOrNull { map.depth(it) * 100000 + nodes.indexOf(it) }
    }

    /**
     * Takes the selected layers out of the frame or group they are in, one level up (Figma: drag out, or ⇧⌘↑ out of
     * a component's copy); they stay where they are on the canvas.
     */
    fun moveOutOfParent() = atRest {
        val map = nodeMap
        val sel = selectedNodes.filter { it.parentId != null }
        if (sel.isEmpty()) return
        checkpoint()
        var list = nodes
        for (n in sel) {
            val parent = map[n.parentId] ?: continue
            val up = parent.parentId
            // Just after its old parent among the new siblings, so it shows on top of it
            list = list.filterNot { it.id == n.id }
            val inside = list.descendantIds(parent.id)
            val at = list.indexOfFirst { it.id == parent.id }.let { if (it < 0) list.size else it + 1 + list.drop(it + 1).takeWhile { x -> x.id in inside }.size }
            list = list.toMutableList().apply { add(at.coerceIn(0, size), n.copy(parentId = up, fillW = false, fillH = false, absolute = false)) }
        }
        commit(list.normalized(), record = false)
        Haptics.play(Haptic.CONFIRM)
        toast(tr("Moved out", "Вынесено наружу"))
    }

    // ------------------------------------------------------------------ handles

    fun handlePositions(): List<Pair<Handle, Offset>> {
        val sel = selectedNodes
        if (sel.isEmpty()) return emptyList()
        val single = sel.singleOrNull()
        val corners: List<Offset>
        val rot: Float
        val turned = single != null && nodeMap.in3d(single)
        if (single != null && turned) {
            // 3D: the handles sit on the face as it shows
            corners = nodeMap.viewOutline(single).first
            rot = single.rotation
        } else if (single != null && single.type != NodeType.GROUP) {
            corners = listOf(Offset(single.x, single.y), Offset(single.x + single.w, single.y), Offset(single.x + single.w, single.y + single.h), Offset(single.x, single.y + single.h))
                .map { rotatePoint(it, single.center(), single.rotation) }
            rot = single.rotation
        } else {
            val b = selectionBounds ?: return emptyList()
            corners = listOf(b.topLeft, b.topRight, b.bottomRight, b.bottomLeft)
            rot = 0f
        }
        val s = corners.map { toScreen(it) }
        val mid = { a: Offset, b: Offset -> Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f) }
        val list = mutableListOf(
            Handle(false, -1, -1) to s[0], Handle(false, 1, -1) to s[1],
            Handle(false, 1, 1) to s[2], Handle(false, -1, 1) to s[3],
        )
        val wS = hypot(s[1].x - s[0].x, s[1].y - s[0].y)
        val hS = hypot(s[3].x - s[0].x, s[3].y - s[0].y)
        val isLine = single != null && (single.type == NodeType.LINE)
        if (wS > 40f * density && !isLine) {
            list += Handle(false, 0, -1) to mid(s[0], s[1])
            list += Handle(false, 0, 1) to mid(s[3], s[2])
        }
        if (hS > 40f * density && !isLine) {
            list += Handle(false, -1, 0) to mid(s[0], s[3])
            list += Handle(false, 1, 0) to mid(s[1], s[2])
        }
        // rotation handle above the top edge
        val top = mid(s[0], s[1])
        val up = if (turned) {
            // Square to the face's top edge as it shows
            val e = s[1] - s[0]
            val len = hypot(e.x, e.y).coerceAtLeast(1f)
            Offset(e.y / len, -e.x / len) * (28f * density)
        } else rotateVector(Offset(0f, -28f * density), rot)
        list += Handle(true, 0, -1) to (top + up)
        return list
    }

    /** Where the 3D knob sits (screen): beside the face's right edge, when one turned layer is selected. */
    fun orbitHandle(): Offset? {
        val n = selectedNodes.singleOrNull() ?: return null
        if (!n.has3d() || n.onlyScaled() || motion.playing || editingTextId != null || editingPathId != null || nodeMap.isEffectivelyLocked(n)) return null
        val f = nodeMap.viewOutline(n).first.map { toScreen(it) }
        val mid = (f[1] + f[2]) / 2f
        val c = (f[0] + f[1] + f[2] + f[3]) / 4f
        val out = mid - c
        val len = hypot(out.x, out.y).coerceAtLeast(1f)
        return mid + out / len * (30f * density)
    }

    fun orbitHandleAt(screen: Offset, touch: Boolean): Boolean {
        val p = orbitHandle() ?: return false
        return (p - screen).getDistance() <= (if (touch) 24f else 14f) * density
    }

    /** Turns the selected layer in space by a drag of [dp] (dp): across = turn sideways, up / down = tilt back. Shift: 15° steps. */
    fun orbitBy(from: Offset, dp: Offset, snap: Boolean) {
        fun s(v: Float) = (if (snap) (v / 15f).roundToInt() * 15f else v.roundToInt().toFloat()).let { a -> ((a % 360f) + 540f) % 360f - 180f }
        val tx = s(from.x - dp.y * 0.6f)
        val ty = s(from.y + dp.x * 0.6f)
        updateSelected("t3-orbit") { it.copy(tiltX = tx, tiltY = ty) }
    }

    fun handleAt(screen: Offset, touch: Boolean): Handle? {
        if (selection.isEmpty() || editingTextId != null) return null
        if (selectedNodes.any { nodeMap.isEffectivelyLocked(it) }) return null
        val r = (if (touch) 22f else 9f) * density
        return handlePositions()
            .map { it to (it.second - screen).getDistance() }
            .filter { it.second <= r }
            .minByOrNull { it.second }?.first?.first
    }

    // ------------------------------------------------------------------ snapping

    private data class SnapResult(val dx: Float, val dy: Float, val guides: List<Guide>)

    /** The frame a layer lives in, looking through groups (null = the page). */
    private fun Map<String, Node>.frameContext(parentId: String?): String? {
        var p = parentId
        var guard = 0
        while (p != null && guard++ < 64) {
            val n = this[p] ?: return null
            if (n.type == NodeType.FRAME) return p
            p = n.parentId
        }
        return null
    }

    /**
     * Everything a moving layer can snap to, like Figma: every visible layer in the same frame (groups are looked
     * through, so their children count too) plus the frame itself.
     */
    private fun snapCandidates(exclude: Set<String>, parentId: String?): List<Rect> {
        val map = nodeMap
        val ctx = map.frameContext(parentId)
        // Groups (and hugging auto layouts) around what moves grow with it: snapping to them would make a layer
        // stick to its own old edges — the cause of the odd pulls and hair-thin gaps
        val skip = exclude.toMutableSet()
        for (id in exclude) {
            var p = map[id]?.parentId
            var guard = 0
            while (p != null && guard++ < 64) {
                val n = map[p] ?: break
                if (n.type == NodeType.GROUP || n.layout != null) skip += p
                p = n.parentId
            }
        }
        val list = nodes.filter {
            it.id !in skip && it.visible && map.isEffectivelyVisible(it) && map.frameContext(it.parentId) == ctx
        }.map { it.bounds().clean() }.toMutableList()
        ctx?.let { map[it] }?.let { list += it.bounds().clean() }
        return list
    }

    /** Edges of turned layers come out as 99.99998: rounded to a hundredth, so nothing snaps a hair off. */
    private fun Rect.clean(): Rect {
        fun c(v: Float) = (v * 100f).roundToInt() / 100f
        return Rect(c(left), c(top), c(right), c(bottom))
    }

    private class Span(val a0: Float, val a1: Float, val b0: Float, val b1: Float)
    private fun Rect.span(h: Boolean) = if (h) Span(left, right, top, bottom) else Span(top, bottom, left, right)

    private fun gapGuide(h: Boolean, a0: Float, a1: Float, cross: Float): Guide {
        val label = (a1 - a0).let { v -> if (abs(v - v.roundToInt()) < 0.05f) "${v.roundToInt()}" else ((v * 10f).roundToInt() / 10f).toString() }
        return if (h) Guide(Offset(a0, cross), Offset(a1, cross), 1, label) else Guide(Offset(cross, a0), Offset(cross, a1), 1, label)
    }

    /**
     * Figma's equal spacing: centres the layer between its neighbours, or repeats a gap that already exists
     * between two other layers. Returns the shift along the axis, its distance and the gap markers.
     */
    private fun spacingSnap(m: Rect, cands: List<Rect>, h: Boolean, th: Float): Triple<Float, Float, List<Guide>>? {
        val ms = m.span(h)
        val spans = cands
            .filterNot { it.left <= m.left + 0.01f && it.right >= m.right - 0.01f && it.top <= m.top + 0.01f && it.bottom >= m.bottom - 0.01f }
            .map { it.span(h) }
        if (spans.isEmpty()) return null
        fun over(s: Span, t: Span) = s.b0 < t.b1 && s.b1 > t.b0
        fun mid(s: Span, t: Span) = (max(s.b0, t.b0) + min(s.b1, t.b1)) / 2f
        val row = spans.filter { over(it, ms) }
        val len = ms.a1 - ms.a0
        val left = row.filter { it.a0 < ms.a0 && it.a1 <= ms.a0 + len / 2f }.maxByOrNull { it.a1 }
        val right = row.filter { it.a1 > ms.a1 && it.a0 >= ms.a1 - len / 2f }.minByOrNull { it.a0 }
        var bestT = 0f
        var bestDist = th
        var bestGuides: (() -> List<Guide>)? = null
        fun consider(t: Float, g: () -> List<Guide>) {
            val dist = abs(t - ms.a0)
            if (dist < bestDist) { bestDist = dist; bestT = t; bestGuides = g }
        }
        fun moved(t: Float) = Span(t, t + len, ms.b0, ms.b1)
        if (left != null && right != null) {
            val g = (right.a0 - left.a1 - len) / 2f
            if (g >= 0f) {
                val t = left.a1 + g
                consider(t) {
                    val mm = moved(t)
                    listOf(gapGuide(h, left.a1, mm.a0, mid(left, mm)), gapGuide(h, mm.a1, right.a0, mid(mm, right)))
                }
            }
        }
        // Gaps that already exist between neighbouring layers
        for (p in spans) {
            val q = spans.filter { it !== p && over(it, p) && it.a0 >= p.a1 - 0.01f }.minByOrNull { it.a0 } ?: continue
            val g = q.a0 - p.a1
            if (g < 0.5f) continue
            if (left != null && p !== left) {
                val t = left.a1 + g
                consider(t) { val mm = moved(t); listOf(gapGuide(h, left.a1, mm.a0, mid(left, mm)), gapGuide(h, p.a1, q.a0, mid(p, q))) }
            }
            if (right != null && q !== right) {
                val t = right.a0 - g - len
                consider(t) { val mm = moved(t); listOf(gapGuide(h, mm.a1, right.a0, mid(mm, right)), gapGuide(h, p.a1, q.a0, mid(p, q))) }
            }
        }
        val g = bestGuides ?: return null
        // Also mark every other pair that already has this same gap, like Figma does
        val gap = g().first().let { (if (h) it.b.x - it.a.x else it.b.y - it.a.y) }
        val extra = mutableListOf<Guide>()
        for (p in spans) {
            val q = spans.filter { it !== p && over(it, p) && it.a0 >= p.a1 - 0.01f }.minByOrNull { it.a0 } ?: continue
            if (abs((q.a0 - p.a1) - gap) < 0.05f) extra += gapGuide(h, p.a1, q.a0, mid(p, q))
        }
        val all = (g() + extra).distinctBy { listOf(it.a.x.roundToInt(), it.a.y.roundToInt(), it.b.x.roundToInt(), it.b.y.roundToInt()) }
        return Triple(bestT - ms.a0, bestDist, all)
    }

    private fun computeSnap(moving: Rect, xs: List<Float>, ys: List<Float>, cands: List<Rect>, spacing: Boolean = false): SnapResult {
        if (!settings.smartGuides || cands.isEmpty()) return SnapResult(0f, 0f, emptyList())
        // A calmer pull (5 dp on screen), and only from layers nearby: a layer far above or below doesn't tug at
        // the x of what moves (nor one far to the side at its y) — except the frame around it
        val th = 5f * density / scale
        val reach = maxOf(240f * density / scale, maxOf(moving.width, moving.height) * 1.5f)
        var bestDx = 0f
        var bestX = th
        var bestDy = 0f
        var bestY = th
        for (c in cands) {
            val around = c.left <= moving.left && c.top <= moving.top && c.right >= moving.right && c.bottom >= moving.bottom
            val gapY = maxOf(0f, maxOf(c.top - moving.bottom, moving.top - c.bottom))
            val gapX = maxOf(0f, maxOf(c.left - moving.right, moving.left - c.right))
            if (around || gapY <= reach) for (cx in floatArrayOf(c.left, c.center.x, c.right)) for (mx in xs) {
                val d = cx - mx
                if (abs(d) < bestX) { bestX = abs(d); bestDx = d }
            }
            if (around || gapX <= reach) for (cy in floatArrayOf(c.top, c.center.y, c.bottom)) for (my in ys) {
                val d = cy - my
                if (abs(d) < bestY) { bestY = abs(d); bestDy = d }
            }
        }
        var snappedX = bestX < th
        var snappedY = bestY < th
        var dx = if (snappedX) bestDx else 0f
        var dy = if (snappedY) bestDy else 0f
        var gapX: List<Guide> = emptyList()
        var gapY: List<Guide> = emptyList()
        if (spacing) {
            // Equal spacing wins over an edge snap only when it is closer
            spacingSnap(moving.translate(0f, dy), cands, true, th)?.let { (d, dist, gs) ->
                if (!snappedX || dist < bestX - 0.01f) { dx = d; snappedX = false; gapX = gs }
            }
            spacingSnap(moving.translate(dx, 0f), cands, false, th)?.let { (d, dist, gs) ->
                if (!snappedY || dist < bestY - 0.01f) { dy = d; snappedY = false; gapY = gs }
            }
        }
        val m = moving.translate(dx, dy)
        val guides = mutableListOf<Guide>()
        val eps = 0.01f
        // Alignment lines: every candidate the moved edges now line up with (not only the one that pulled)
        run {
            val mxs = xs.map { it + dx }
            for (c in cands) for (cx in floatArrayOf(c.left, c.center.x, c.right)) {
                if (mxs.any { abs(it - cx) < eps }) {
                    guides += Guide(Offset(cx, min(m.top, c.top)), Offset(cx, max(m.bottom, c.bottom)))
                }
            }
        }
        run {
            val mys = ys.map { it + dy }
            for (c in cands) for (cy in floatArrayOf(c.top, c.center.y, c.bottom)) {
                if (mys.any { abs(it - cy) < eps }) {
                    guides += Guide(Offset(min(m.left, c.left), cy), Offset(max(m.right, c.right), cy))
                }
            }
        }
        return SnapResult(dx, dy, guides + gapX + gapY)
    }

    private fun pixel(v: Float) = if (settings.snapToPixels) v.roundToInt().toFloat() else v

    fun snapPoint(world: Offset, parentId: String?, exclude: Set<String> = emptySet()): Offset {
        val p = Offset(pixel(world.x), pixel(world.y))
        val r = computeSnap(Rect(p, p), listOf(p.x), listOf(p.y), snapCandidates(exclude, parentId))
        setGuidesWithFeedback(r.guides)
        return Offset(p.x + r.dx, p.y + r.dy)
    }

/**
     * Magnets while editing vector points (Figma-like, a bit stronger for fingers):
     * 1. onto other points of this path and corners / midpoints / centres of nearby layers;
     * 2. in line (x or y) with other points of the path and with layer edges and centres;
     * 3. at 0°, 45°, 90°… from the neighbouring points.
     */
    fun snapEditPoint(world: Offset, index: Int): Offset {
        val n = editingPathId?.let { nodeMap[it] } ?: return world
        var p = Offset(pixel(world.x), pixel(world.y))
        if (!settings.smartGuides) return p
        val th = 7f * density / scale
        val pts = n.worldPoints()
        val map = nodeMap
        val view = Rect(toWorld(Offset.Zero), toWorld(Offset(canvasSize.width, canvasSize.height)))
        val layers = nodes.filter { it.id != n.id && it.visible && map.isEffectivelyVisible(it) && it.type != NodeType.GROUP && it.bounds().overlaps(view) }
        // 1. Point onto point — plus centres: the middle of every side, halfway between the neighbours,
        //    the centre of the rest of the path and of nearby layers
        val others = pts.filterIndexed { i, _ -> i != index }
        val segCount = if (n.closed) pts.size else pts.size - 1
        val mids = (0 until segCount).filter { it != index && (it + 1) % pts.size != index }.map { i -> (pts[i] + pts[(i + 1) % pts.size]) / 2f }
        val prevI = if (index > 0) index - 1 else if (n.closed) pts.lastIndex else -1
        val nextI = if (index < pts.lastIndex) index + 1 else if (n.closed) 0 else -1
        val between = if (prevI >= 0 && nextI >= 0 && prevI != nextI) listOf((pts[prevI] + pts[nextI]) / 2f) else emptyList()
        val restBox = if (others.size >= 2) Rect(others.minOf { it.x }, others.minOf { it.y }, others.maxOf { it.x }, others.maxOf { it.y }) else null
        val magnets = others + mids + between + listOfNotNull(restBox?.center) + layers.flatMap { magnetPoints(it) }
        magnets.minByOrNull { (it - p).getDistance() }?.let { m ->
            if ((m - p).getDistance() < th * 1.3f) {
                setGuidesWithFeedback(listOf(Guide(m, m)))
                return m
            }
        }
        // 2. Lining up with other points and layers
        // Lining up also with the middles and with the box of the rest of the path (its centre lines)
        val cands = others.map { Rect(it, it) } + mids.map { Rect(it, it) } + listOfNotNull(restBox) + layers.map { it.bounds() }
        val r = computeSnap(Rect(p, p), listOf(p.x), listOf(p.y), cands)
        p = Offset(p.x + r.dx, p.y + r.dy)
        var guides = r.guides
        // 3. Angle to a neighbour, when nothing lined up on both axes
        if (r.dx == 0f || r.dy == 0f) {
            val nbs = listOfNotNull(
                (index - 1).let { if (it >= 0) it else if (n.closed) pts.lastIndex else null },
                (index + 1).let { if (it <= pts.lastIndex) it else if (n.closed) 0 else null },
            ).filter { it != index }.map { pts[it] }
            for (nb in nbs) {
                val v = p - nb
                val len = v.getDistance()
                if (len < th * 2f) continue
                val ang = atan2(v.y, v.x) * 180f / PI.toFloat()
                val near = (ang / 45f).roundToInt() * 45f
                if (abs(ang - near) < 3.5f) {
                    val rad = near * PI.toFloat() / 180f
                    p = Offset(nb.x + cos(rad) * len, nb.y + sin(rad) * len)
                    guides = guides + Guide(nb, p)
                    break
                }
            }
        }
        setGuidesWithFeedback(guides)
        return p
    }

    /** Handle magnets: straight / 45° directions from its point, and lining up with other points. */
    fun snapHandle(index: Int, out: Boolean, world: Offset): Offset {
        val n = editingPathId?.let { nodeMap[it] } ?: return world
        if (!settings.smartGuides) return world
        val pts = n.worldPoints()
        val anchor = pts.getOrNull(index) ?: return world
        val th = 7f * density / scale
        var p = world
        val v = p - anchor
        val len = v.getDistance()
        var guides = emptyList<Guide>()
        if (len > th) {
            val ang = atan2(v.y, v.x) * 180f / PI.toFloat()
            val near = (ang / 45f).roundToInt() * 45f
            if (abs(ang - near) < 4f) {
                val rad = near * PI.toFloat() / 180f
                p = Offset(anchor.x + cos(rad) * len, anchor.y + sin(rad) * len)
                guides = listOf(Guide(anchor, p))
            }
        }
        if (guides.isEmpty()) {
            val cands = pts.map { Rect(it, it) }
            val r = computeSnap(Rect(p, p), listOf(p.x), listOf(p.y), cands)
            p = Offset(p.x + r.dx, p.y + r.dy)
            guides = r.guides
        }
        setGuidesWithFeedback(guides)
        return p
    }

    /** Points used by the vector magnet: real corners, edge midpoints, centre and vector points. */
    private fun magnetPoints(n: Node): List<Offset> {
        val c = n.center()
        val out = mutableListOf(c)
        when (n.type) {
            NodeType.PATH, NodeType.LINE -> n.points.forEach { out += rotatePoint(Offset(n.x + it.x, n.y + it.y), c, n.rotation) }
            NodeType.POLYGON, NodeType.STAR -> {
                val count = if (n.type == NodeType.STAR) n.sides.coerceIn(3, 60) * 2 else n.sides.coerceIn(3, 60)
                for (i in 0 until count) {
                    val ang = -PI / 2 + 2 * PI * i / count
                    val k = if (n.type == NodeType.STAR && i % 2 == 1) n.innerRatio else 1f
                    val p = Offset(c.x + n.w / 2f * k * cos(ang).toFloat(), c.y + n.h / 2f * k * sin(ang).toFloat())
                    out += rotatePoint(p, c, n.rotation)
                }
            }
            NodeType.ELLIPSE -> listOf(Offset(c.x, n.y), Offset(n.x + n.w, c.y), Offset(c.x, n.y + n.h), Offset(n.x, c.y)).forEach { out += rotatePoint(it, c, n.rotation) }
            else -> {
                val cs = n.corners()
                out += cs
                for (i in 0 until 4) out += Offset((cs[i].x + cs[(i + 1) % 4].x) / 2f, (cs[i].y + cs[(i + 1) % 4].y) / 2f)
            }
        }
        return out
    }

    // ------------------------------------------------------------------ gestures: move

    private var dragStartNodes: List<Node> = emptyList()
    private var dragStartWorld = Offset.Zero
    private var dragIds: List<String> = emptyList()
    private var gestureActive = false

    fun beginMove(world: Offset) {
        val map = nodeMap
        dragIds = map.topLevelOf(selection).filter { id -> map[id]?.let { !map.isEffectivelyLocked(it) } == true }
        if (dragIds.isEmpty()) return
        checkpoint()
        gestureActive = true
        dragStartNodes = nodes
        dragStartWorld = world
    }

    /** Alt during a drag: what was dragged goes back to its place, and a copy of it is dragged on. One step of the history. */
    fun copyWhileMoving() {
        if (!gestureActive || dragIds.isEmpty()) return
        val (list, roots) = dragStartNodes.duplicatedAfter(dragIds, 0f, 0f).withCopiedMockups(dragIds)
        setNodes(list)
        dragStartNodes = nodes
        dragIds = roots
        selection = roots.toSet()
    }

    fun updateMove(world: Offset, shift: Boolean) {
        if (!gestureActive || dragIds.isEmpty()) return
        var d = world - dragStartWorld
        if (shift) d = if (abs(d.x) > abs(d.y)) Offset(d.x, 0f) else Offset(0f, d.y)
        val startMap = dragStartNodes.byId()
        val startSel = dragIds.mapNotNull { startMap[it] }
        val b = (unionBounds(startSel) ?: return).clean()
        d = Offset(pixel(b.left + d.x) - b.left, pixel(b.top + d.y) - b.top)
        val exclude = mutableSetOf<String>()
        dragIds.forEach { exclude += it; exclude += dragStartNodes.descendantIds(it) }
        val moved = b.translate(d)
        // Snap against the frame the layer will land in (it is re-parented on drop), like Figma
        val first = startSel.first()
        val startParent = first.parentId?.let { startMap[it] }
        val ctxParent = when {
            first.parentId == null && first.type == NodeType.FRAME -> null
            startParent != null && (startParent.type == NodeType.GROUP || startParent.layout != null) -> first.parentId
            else -> frameAt(world, exclude)?.id
        }
        val snap = computeSnap(
            moved,
            listOf(moved.left, moved.center.x, moved.right),
            listOf(moved.top, moved.center.y, moved.bottom),
            snapCandidates(exclude, ctxParent),
            spacing = true,
        )
        // Shift locks the drag to one axis: magnets mustn't push it off that line
        val lockX = shift && d.x == 0f
        val lockY = shift && d.y == 0f
        // Guides about the x axis: vertical alignment lines and horizontal gap markers
        fun aboutX(g: Guide) = if (g.kind == 0) g.a.x == g.b.x else g.a.y == g.b.y
        setGuidesWithFeedback(snap.guides.filter { g -> !(lockX && aboutX(g)) && !(lockY && !aboutX(g)) })
        d += Offset(if (lockX) 0f else snap.dx, if (lockY) 0f else snap.dy)
        // Vector magnet: corners, edge midpoints and path points of rotated / vector shapes.
        // Only when nothing lined up already, so it never breaks a clean alignment.
        if (settings.smartGuides && snap.guides.isEmpty()) run {
            val th = 8f * density / scale
            val movers = startSel.map { it.copy(x = it.x + d.x, y = it.y + d.y) }
            val cands = nodes.filter { it.parentId == startSel.first().parentId && it.id !in exclude && it.visible }
            if (movers.any { it.rotation != 0f || it.type == NodeType.PATH || it.type == NodeType.POLYGON || it.type == NodeType.STAR } ||
                cands.any { it.rotation != 0f || it.type == NodeType.PATH || it.type == NodeType.POLYGON || it.type == NodeType.STAR }
            ) {
                var best: Offset? = null
                var bestDist = th
                var at = Offset.Zero
                val targetPts = cands.flatMap { magnetPoints(it) }
                for (mp in movers.flatMap { magnetPoints(it) }) for (tp in targetPts) {
                    val dist = (tp - mp).getDistance()
                    if (dist < bestDist) { bestDist = dist; best = tp - mp; at = tp }
                }
                best?.let {
                    d += it
                    setGuidesWithFeedback(listOf(Guide(at, at)))
                }
            }
        }
        // Snap to pixel grid (Figma): wherever the magnets pulled, the layer's own x / y lands on a whole pixel —
        // centring an odd size between even ones no longer leaves it at .5
        if (settings.snapToPixels && startSel.size == 1) {
            val f0 = startSel.first()
            d = Offset(pixel(f0.x + d.x) - f0.x, pixel(f0.y + d.y) - f0.y)
        } else if (settings.snapToPixels) d = Offset(pixel(b.left + d.x) - b.left, pixel(b.top + d.y) - b.top)
        setNodes(dragStartNodes.translateSubtrees(dragIds, d.x, d.y).let { if (motion.on) it else it.liveLayoutDrag(dragIds) }.normalizeGroups())
        activeOverlay = null
    }

    /**
     * While layers are dragged, the auto layout frames they're in make room as in Figma: inside its frame a layer
     * opens a gap where it would land (its neighbours slide), pulled out of it the gap closes; the layer itself stays
     * under the finger.
     */
    private fun List<Node>.liveLayoutDrag(ids: List<String>): List<Node> {
        val map = associateBy { it.id }
        val inLayout = ids.filter { id -> map[id]?.parentId?.let { map[it] }?.layout?.let { it.direction != app.maket.model.LayoutDirection.NONE } == true && map[id]?.absolute == false }
        if (inLayout.isEmpty()) return this
        val want = inLayout.associateWith { id -> map.getValue(id).let { Offset(it.x, it.y) } }
        var r = this
        val outside = HashSet<String>()
        for (id in inLayout) {
            val n = map.getValue(id)
            val p = map.getValue(n.parentId!!)
            if (p.rect().inflate(8f).contains(n.center())) r = r.autoLayoutReorder(id) else outside += id
        }
        // Pulled out: laid out as if it weren't there
        if (outside.isNotEmpty()) r = r.map { if (it.id in outside) it.copy(absolute = true) else it }
        r = r.applyAutoLayout()
        if (outside.isNotEmpty()) r = r.map { if (it.id in outside) it.copy(absolute = false) else it }
        for (id in inLayout) {
            val now = r.first { it.id == id }
            val w = want.getValue(id)
            if (now.x != w.x || now.y != w.y) r = r.translateSubtrees(listOf(id), w.x - now.x, w.y - now.y)
        }
        return r
    }

    fun endMove(world: Offset) {
        if (!gestureActive) return
        gestureActive = false
        guides = emptyList()
        // (on a timeline a layer only passes over others)
        if (motion.on) { commit(nodes, record = false); return }
        var list = nodes
        val map = list.byId()
        // Nothing that moves can become a drop target for the rest — otherwise, with several layers selected,
        // the others were dropped *into* the one under the finger and got clipped away
        val moving = mutableSetOf<String>()
        dragIds.forEach { moving += it; moving += list.descendantIds(it) }
        val target = frameAt(world, moving)
        for (id in dragIds) {
            val n = map[id] ?: continue
            val parent = n.parentId?.let { map[it] }
            if (parent != null && parent.type == NodeType.GROUP) continue
            // Top-level frames (screens) are never nested by dragging them around
            if (n.parentId == null && n.type == NodeType.FRAME) continue
            // Dragged within its auto layout frame it stays in it (reordered), never dropped into a sibling — as in Figma
            val keep = parent != null && parent.layout?.let { it.direction != app.maket.model.LayoutDirection.NONE } == true && !n.absolute &&
                parent.rect().inflate(8f).contains(n.center())
            val target = if (keep) parent else target
            if (target?.id != n.parentId) {
                list = list.filterNot { it.id == id } + n.copy(parentId = target?.id)
            }
            list = list.autoLayoutReorder(id)
        }
        commit(list, record = false)
    }

    /** Restores the state from before the current drag (e.g. second finger landed). */
    fun cancelGesture() {
        if (gestureActive) {
            // (the very design from before: a copy dragged with Alt goes with it)
            val was = undoStack.removeLastOrNull()
            if (was != null) document = was else setNodes(dragStartNodes)
            fixState()
            updateFlags()
        }
        gestureActive = false
        creatingId = null
        guides = emptyList()
        marquee = null
        pencilPoints = emptyList()
        activeOverlay = null
    }

    // ------------------------------------------------------------------ gestures: resize

    private var resizeHandle = Handle(false, 1, 1)
    private var resizeBox = Rect.Zero
    private var resizeSingle: Node? = null
    private var growing: Growing? = null

    fun beginResize(handle: Handle, world: Offset) {
        val map = nodeMap
        dragIds = map.topLevelOf(selection)
        if (dragIds.isEmpty()) return
        growing = growing(handle, dragIds, world)
        checkpoint()
        gestureActive = true
        dragStartNodes = nodes
        dragStartWorld = world
        resizeHandle = handle
        val sel = dragIds.mapNotNull { map[it] }
        resizeSingle = sel.singleOrNull()?.takeIf { it.type != NodeType.GROUP }
        resizeBox = unionBounds(sel) ?: Rect.Zero
    }

    fun updateResize(world: Offset, shift: Boolean, alt: Boolean) {
        if (!gestureActive) return
        growing?.let { g -> activeOverlay = grow(g, resizeHandle, world, free = shift); return }
        val d = world - dragStartWorld
        val hx = resizeHandle.hx
        val hy = resizeHandle.hy
        val single = resizeSingle
        val rot = single?.rotation ?: 0f
        val w0 = single?.w ?: resizeBox.width
        val h0 = single?.h ?: resizeBox.height
        val origin = single?.let { Offset(it.x, it.y) } ?: resizeBox.topLeft
        val dl = rotateVector(d, -rot)
        var l = 0f
        var t = 0f
        var r = w0
        var b = h0
        if (hx == -1) l += dl.x
        if (hx == 1) r += dl.x
        if (hy == -1) t += dl.y
        if (hy == 1) b += dl.y
        if (alt) {
            if (hx == -1) r -= dl.x
            if (hx == 1) l -= dl.x
            if (hy == -1) b -= dl.y
            if (hy == 1) t -= dl.y
        }
        // Components scale like a picture from the corners (Shift frees the proportions), like Figma's scale tool
        val component = single?.libKey != null
        // Components scale in any direction; Shift keeps the proportions
        // Locked proportions (the chain in W / H) hold on the canvas too — but not for library components, which
        // lay themselves out at any size
        // The chain belongs to the layer itself (only the ones it was turned on for keep their proportions)
        val keepAspect = shift || single != null && component && growsEvenly(single.libKey, single.libProps) || dragStartNodes.filter { it.id in dragIds }.let { l -> l.isNotEmpty() && l.all { it.lockAspect } }
        if (keepAspect && w0 > 0.01f && h0 > 0.01f) {
            val aspect = w0 / h0
            val nw = abs(r - l)
            val nh = abs(b - t)
            val sw = if (r - l >= 0f) 1f else -1f
            val sh = if (b - t >= 0f) 1f else -1f
            if (hx != 0 && hy != 0) {
                if (nw / aspect > nh) {
                    val th = nw / aspect
                    if (hy == -1) t = b - th * sh else b = t + th * sh
                } else {
                    val tw = nh * aspect
                    if (hx == -1) l = r - tw * sw else r = l + tw * sw
                }
            } else if (hx != 0) {
                val th = nw / aspect
                t = h0 / 2f - th / 2f
                b = h0 / 2f + th / 2f
            } else if (hy != 0) {
                val tw = nh * aspect
                l = w0 / 2f - tw / 2f
                r = w0 / 2f + tw / 2f
            }
        }
        // Snapping & pixel rounding for unrotated boxes
        var edgeSnapX = false
        var edgeSnapY = false
        if (rot == 0f) {
            val cands = snapCandidates(
                dragIds.flatMap { dragStartNodes.descendantIds(it) + it }.toSet(),
                dragStartNodes.firstOrNull { it.id == dragIds.firstOrNull() }?.parentId,
            )
            val xs = mutableListOf<Float>()
            val ys = mutableListOf<Float>()
            if (hx == -1) xs += origin.x + l
            if (hx == 1) xs += origin.x + r
            if (hy == -1) ys += origin.y + t
            if (hy == 1) ys += origin.y + b
            val cur = Rect(origin.x + min(l, r), origin.y + min(t, b), origin.x + max(l, r), origin.y + max(t, b))
            // With locked proportions the magnets still work: the edge that comes closest to a target snaps, and the
            // other side follows from the aspect
            val snap = if (!keepAspect) computeSnap(cur, xs, ys, cands) else {
                val sX = if (xs.isNotEmpty()) computeSnap(cur, xs, emptyList(), cands) else null
                val sY = if (ys.isNotEmpty()) computeSnap(cur, emptyList(), ys, cands) else null
                val okX = sX != null && sX.dx != 0f
                val okY = sY != null && sY.dy != 0f
                when {
                    okX && (!okY || abs(sX!!.dx) <= abs(sY!!.dy)) -> sX!!
                    okY -> sY!!
                    else -> SnapResult(0f, 0f, emptyList())
                }
            }
            setGuidesWithFeedback(snap.guides)
            // A snapped edge lands exactly on its target (rounding it afterwards left half-pixel gaps)
            val sx = snap.dx != 0f
            val sy = snap.dy != 0f
            edgeSnapX = sx; edgeSnapY = sy
            // Like Figma with "Snap to pixel grid": a snapped edge still lands on a whole pixel (a target sitting on a
            // half pixel — a centre of an odd size — would otherwise leave 0.5 gaps and sizes)
            fun px(v: Float, @Suppress("UNUSED_PARAMETER") snapped: Boolean) = pixel(v)
            if (hx == -1) l = px(origin.x + l + snap.dx, sx) - origin.x
            if (hx == 1) r = px(origin.x + r + snap.dx, sx) - origin.x
            if (hy == -1) t = px(origin.y + t + snap.dy, sy) - origin.y
            if (hy == 1) b = px(origin.y + b + snap.dy, sy) - origin.y
            if (keepAspect && w0 > 0.01f && h0 > 0.01f) {
                // Rounding / snapping moved one side: bring the other back to the exact proportions
                val aspect = w0 / h0
                val byWidth = if (sx) true else if (sy) false else hx != 0
                if (byWidth) {
                    val th = abs(r - l) / aspect * (if (b - t >= 0f) 1f else -1f)
                    when (hy) { -1 -> t = b - th; 1 -> b = t + th; else -> { t = h0 / 2f - th / 2f; b = h0 / 2f + th / 2f } }
                } else {
                    val tw = abs(b - t) * aspect * (if (r - l >= 0f) 1f else -1f)
                    when (hx) { -1 -> l = r - tw; 1 -> r = l + tw; else -> { l = w0 / 2f - tw / 2f; r = w0 / 2f + tw / 2f } }
                }
            }
        } else if (single != null && !keepAspect && abs(rot / 90f - (rot / 90f).roundToInt()) < 0.001f) {
            // Turned a quarter, half (a vertical flip) or three quarters: the box is still square to the page, so its
            // edges snap like any other — found in world space, then brought back into the layer's own axes
            val cands = snapCandidates(dragIds.flatMap { dragStartNodes.descendantIds(it) + it }.toSet(), single.parentId)
            val quarter = ((rot / 90f).roundToInt() % 4 + 4) % 4
            val lc = Offset((l + r) / 2f - w0 / 2f, (t + b) / 2f - h0 / 2f)
            val wc = single.center() + rotateVector(lc, rot)
            val ew = if (quarter % 2 == 0) abs(r - l) / 2f else abs(b - t) / 2f
            val eh = if (quarter % 2 == 0) abs(b - t) / 2f else abs(r - l) / 2f
            val wr = Rect(wc.x - ew, wc.y - eh, wc.x + ew, wc.y + eh)
            fun dirOf(v: Offset) = Offset(v.x.roundToInt().toFloat(), v.y.roundToInt().toFloat())
            val xs = mutableListOf<Float>()
            val ys = mutableListOf<Float>()
            if (hx != 0) dirOf(rotateVector(Offset(hx.toFloat(), 0f), rot)).let { v -> if (v.x < 0f) xs += wr.left else if (v.x > 0f) xs += wr.right; if (v.y < 0f) ys += wr.top else if (v.y > 0f) ys += wr.bottom }
            if (hy != 0) dirOf(rotateVector(Offset(0f, hy.toFloat()), rot)).let { v -> if (v.x < 0f) xs += wr.left else if (v.x > 0f) xs += wr.right; if (v.y < 0f) ys += wr.top else if (v.y > 0f) ys += wr.bottom }
            val snap = computeSnap(wr, xs, ys, cands)
            setGuidesWithFeedback(snap.guides)
            edgeSnapX = snap.dx != 0f
            edgeSnapY = snap.dy != 0f
            val dloc = rotateVector(Offset(snap.dx, snap.dy), -rot)
            if (hx == -1) l += dloc.x
            if (hx == 1) r += dloc.x
            if (hy == -1) t += dloc.y
            if (hy == 1) b += dloc.y
        } else if (single != null && !keepAspect && settings.smartGuides) {
            // Any other angle (Figma): the handle being dragged is a point in the page; it snaps to the edges and centres
            // of other layers, and the layer's sides move along their own (turned) axes to reach it
            val cands = snapCandidates(dragIds.flatMap { dragStartNodes.descendantIds(it) + it }.toSet(), single.parentId)
            val hxF = if (hx == 0) (l + r) / 2f else if (hx == -1) l else r
            val hyF = if (hy == 0) (t + b) / 2f else if (hy == -1) t else b
            val p = single.center() + rotateVector(Offset(hxF - w0 / 2f, hyF - h0 / 2f), rot)
            val snap = computeSnap(Rect(p, p), listOf(p.x), listOf(p.y), cands)
            if (snap.dx != 0f || snap.dy != 0f) {
                val ux = rotateVector(Offset(1f, 0f), rot)
                val uy = rotateVector(Offset(0f, 1f), rot)
                var dlx = 0f
                var dly = 0f
                if (hx != 0 && hy != 0) {
                    // A corner reaches the snapped point exactly
                    val dloc = rotateVector(Offset(snap.dx, snap.dy), -rot)
                    dlx = dloc.x; dly = dloc.y
                } else {
                    // An edge handle moves along one axis only: slide it until it meets the target line
                    val u = if (hx != 0) ux else uy
                    val sX = if (snap.dx != 0f && abs(u.x) > 0.15f) snap.dx / u.x else null
                    val sY = if (snap.dy != 0f && abs(u.y) > 0.15f) snap.dy / u.y else null
                    val sAlong = listOfNotNull(sX, sY).minByOrNull { abs(it) }
                    if (sAlong != null) { if (hx != 0) dlx = sAlong else dly = sAlong }
                }
                if (dlx != 0f || dly != 0f) {
                    setGuidesWithFeedback(snap.guides)
                    edgeSnapX = dlx != 0f; edgeSnapY = dly != 0f
                    if (hx == -1) l += dlx
                    if (hx == 1) r += dlx
                    if (hy == -1) t += dly
                    if (hy == 1) b += dly
                } else setGuidesWithFeedback(emptyList())
            } else setGuidesWithFeedback(emptyList())
        }
        // Turned layers keep whole-pixel sizes too (Figma rounds W and H)
        if ((rot != 0f || motion.on) && settings.snapToPixels) {
            if (hx == 1 && !edgeSnapX) r = l + (r - l).roundToInt()
            if (hx == -1 && !edgeSnapX) l = r - (r - l).roundToInt()
            if (hy == 1 && !edgeSnapY) b = t + (b - t).roundToInt()
            if (hy == -1 && !edgeSnapY) t = b - (b - t).roundToInt()
        }
        // Square magnet: width and height pull together when nearly equal
        if (settings.smartGuides && !keepAspect) {
            val th = 6f * density / scale
            val cw = abs(r - l)
            val ch = abs(b - t)
            // Never fights an edge that already lined up with something
            val snapped = cw > 1f && abs(cw - ch) < th && !(if (hy != 0) edgeSnapY else edgeSnapX)
            if (snapped) {
                if (hy != 0) {
                    if (hy == 1) b = t + (if (b >= t) cw else -cw) else t = b - (if (b >= t) cw else -cw)
                } else if (hx != 0) {
                    if (hx == 1) r = l + (if (r >= l) ch else -ch) else l = r - (if (r >= l) ch else -ch)
                }
            }
            if (snapped != squareSnapped) {
                squareSnapped = snapped
                if (snapped) Haptics.play(Haptic.TICK)
            }
        }
        val nl = min(l, r)
        val nr = max(l, r)
        val nt = min(t, b)
        val nb = max(t, b)
        val nw = max(nr - nl, if (single?.type == NodeType.LINE || single?.type == NodeType.PATH) 0f else 1f)
        val nh = max(nb - nt, if (single?.type == NodeType.LINE || single?.type == NodeType.PATH) 0f else 1f)
        activeOverlay = (if (squareSnapped) "■ " else "") + "${fmt(nw)} × ${fmt(nh)}"
        if (single != null) {
            val localCenter = Offset((nl + nr) / 2f - w0 / 2f, (nt + nb) / 2f - h0 / 2f)
            val wc = single.center() + rotateVector(localCenter, rot)
            var nn = single.withSize(nw, nh).copy(x = wc.x - nw / 2f, y = wc.y - nh / 2f)
            if (single.type == NodeType.IMAGE && single.imageScale == app.maket.model.ImageScale.CROP) {
                // The picture stays where it is; the layer only changes the visible window
                val d = rotateVector(Offset(nn.x - single.x, nn.y - single.y), -rot)
                nn = nn.copy(imgX = single.imgX - d.x, imgY = single.imgY - d.y)
            }
            if (single.type == NodeType.TEXT && hx != 0) nn = nn.copy(autoWidth = false)
            if (component) {
                // Exactly like an instance in Figma: the size changes, the content follows layout / constraints
                val c = single.center() + localCenter
                val box = Rect(c.x - nw / 2f, c.y - nh / 2f, c.x + nw / 2f, c.y + nh / 2f)
                setNodes(dragStartNodes.stretchComponent(single, box, ::fitTexts))
                return
            }
            var list = dragStartNodes.map { if (it.id == single.id) nn else it }
            // Figma constraints: children of a resized frame follow its edges as they're told to
            if (single.type == NodeType.FRAME && rot == 0f && (single.layout == null || single.layout.direction == app.maket.model.LayoutDirection.NONE)) {
                list = list.applyConstraints(single, nn)
            }
            if (single.type == NodeType.TEXT) list = fitTexts(list)
            setNodes(list.normalizeGroups())
        } else {
            val newBox = Rect(origin.x + nl, origin.y + nt, origin.x + nl + nw, origin.y + nt + nh)
            val all = mutableSetOf<String>()
            dragIds.forEach { all += it; all += dragStartNodes.descendantIds(it) }
            setNodes(dragStartNodes.scaleKeepingFixed(all, resizeBox, newBox).normalizeGroups())
        }
    }

    fun endResize() {
        if (!gestureActive) return
        gestureActive = false
        guides = emptyList()
        activeOverlay = null
        commit(nodes, record = false)
    }

    // ------------------------------------------------------------------ gestures: rotate

    private var squareSnapped = false
    private var rotatePivot = Offset.Zero
    private var rotateSnapped = false
    private var rotateStartAngle = 0f

    fun beginRotate(world: Offset) {
        val map = nodeMap
        dragIds = map.topLevelOf(selection)
        if (dragIds.isEmpty()) return
        checkpoint()
        gestureActive = true
        dragStartNodes = nodes
        val sel = dragIds.mapNotNull { map[it] }
        rotatePivot = sel.singleOrNull()?.takeIf { it.type != NodeType.GROUP }?.let { if (motion.on) it.turnsAround() else it.center() } ?: (unionBounds(sel)?.center ?: Offset.Zero)
        rotateStartAngle = angleOf(world - rotatePivot)
        rotateSnapped = false
    }

    /** The point a layer turns around by its timeline, where it is now. */
    private fun Node.turnsAround(): Offset = motion?.let { m -> center() + rotateVector(Offset((m.ox - 0.5f) * w, (m.oy - 0.5f) * h), rotation) } ?: center()

    private fun angleOf(v: Offset) = (atan2(v.y, v.x) * 180f / PI.toFloat())

    fun updateRotate(world: Offset, shift: Boolean) {
        if (!gestureActive) return
        var delta = angleOf(world - rotatePivot) - rotateStartAngle
        val startMap = dragStartNodes.byId()
        val single = dragIds.singleOrNull()?.let { startMap[it] }?.takeIf { it.type != NodeType.GROUP }
        if (single != null) {
            var target = normalizeAngle(single.rotation + delta)
            if (shift) target = (target / 15f).roundToInt() * 15f
            else if (settings.smartGuides) {
                // Magnet: 0°, 45°, 90°… pull the angle in when close
                val nearest = (target / 45f).roundToInt() * 45f
                val snapped = abs(target - nearest) < 4f
                if (snapped) target = nearest
                if (snapped != rotateSnapped) {
                    rotateSnapped = snapped
                    if (snapped) Haptics.play(Haptic.TICK)
                }
            }
            delta = target - single.rotation
            activeOverlay = "${fmt(normalizeAngle(target))}°"
        } else {
            if (shift) delta = (delta / 15f).roundToInt() * 15f
            activeOverlay = "${fmt(normalizeAngle(delta))}°"
        }
        val all = mutableSetOf<String>()
        dragIds.forEach { all += it; all += dragStartNodes.descendantIds(it) }
        val list = dragStartNodes.map { n ->
            if (n.id !in all || n.type == NodeType.GROUP) n
            else {
                val nc = rotatePoint(n.center(), rotatePivot, delta)
                n.copy(x = nc.x - n.w / 2f, y = nc.y - n.h / 2f, rotation = normalizeAngle(n.rotation + delta))
            }
        }
        setNodes(list.normalizeGroups())
    }

    fun endRotate() {
        if (!gestureActive) return
        gestureActive = false
        activeOverlay = null
        commit(nodes, record = false)
    }

    // ------------------------------------------------------------------ gestures: marquee

    private var marqueeStart = Offset.Zero
    private var marqueeBase: Set<String> = emptySet()
    private var marqueeScope: String? = null

    fun beginMarquee(world: Offset, additive: Boolean) {
        marqueeStart = world
        marqueeBase = if (additive) selection else emptySet()
        marqueeScope = frameAt(world, emptySet())?.id
        marquee = Rect(world, world)
        if (!additive) selection = emptySet()
    }

    fun updateMarquee(world: Offset) {
        val r = Rect(
            min(marqueeStart.x, world.x), min(marqueeStart.y, world.y),
            max(marqueeStart.x, world.x), max(marqueeStart.y, world.y),
        )
        marquee = r
        val map = nodeMap
        val cands = nodes.filter { it.parentId == marqueeScope && it.visible && !map.isEffectivelyLocked(it) }
        val hits = cands.filter { n ->
            val b = n.bounds()
            if (n.type == NodeType.FRAME && n.parentId == null) r.contains(b.topLeft) && r.contains(b.bottomRight)
            else b.overlaps(r) || r.contains(b.center)
        }.map { it.id }
        selection = marqueeBase + hits
    }

    fun endMarquee() {
        marquee = null
    }

    // ------------------------------------------------------------------ creation

    private var creatingId: String? = null
    private var createTool = Tool.RECT

    fun countOf(type: NodeType) = document.pages.sumOf { p -> p.nodes.count { it.type == type } }

    fun newNode(tool: Tool, x: Float, y: Float, w: Float, h: Float, parentId: String?): Node {
        val type = when (tool) {
            Tool.FRAME -> NodeType.FRAME
            Tool.ELLIPSE -> NodeType.ELLIPSE
            Tool.LINE, Tool.ARROW -> NodeType.LINE
            Tool.POLYGON -> NodeType.POLYGON
            Tool.STAR -> NodeType.STAR
            Tool.TEXT -> NodeType.TEXT
            else -> NodeType.RECT
        }
        val name = when (tool) {
            Tool.ARROW -> tr("Arrow", "Стрелка") + " ${countOf(NodeType.LINE) + 1}"
            else -> "${type.displayName()} ${countOf(type) + 1}"
        }
        return Node(
            id = newId(),
            type = type,
            name = name,
            parentId = parentId,
            x = x, y = y, w = w, h = h,
            fills = when (type) {
                NodeType.FRAME -> listOf(Fill(0xFFFFFFFF))
                NodeType.LINE -> emptyList()
                // Like Figma: new text is black on light backgrounds and white on dark ones
                NodeType.TEXT -> listOf(Fill(if (isDarkAt(Offset(x + 1f, y + 1f))) 0xFFFFFFFF else 0xFF1D1B20))
                // The accent (wallpaper / Windows accent / lavender): Figma's light grey vanished on light frames
                else -> listOf(Fill(DesignColors.shapeFill))
            },
            strokes = if (type == NodeType.LINE) listOf(StrokeStyle(0xFF1D1B20, 2f)) else emptyList(),
            arrowEnd = tool == Tool.ARROW,
            sides = if (tool == Tool.STAR) 5 else 3,
        )
    }

    fun beginCreate(world: Offset, t: Tool) {
        checkpoint()
        gestureActive = true
        dragStartNodes = nodes
        createTool = t
        val parent = frameAt(world, emptySet())
        dragStartWorld = snapPoint(world, parent?.id)
        creatingId = null
    }

    fun updateCreate(world: Offset, shift: Boolean, alt: Boolean) {
        if (!gestureActive) return
        val p0 = dragStartWorld
        val parent = frameAt(p0, emptySet())
        // Never snap to the shape being drawn itself
        var p1 = snapPoint(world, parent?.id, setOfNotNull(creatingId))
        val existing = creatingId?.let { id -> nodes.firstOrNull { it.id == id } }
        val node: Node
        if (createTool == Tool.LINE || createTool == Tool.ARROW) {
            if (shift) {
                val v = p1 - p0
                val len = v.getDistance()
                val ang = (atan2(v.y, v.x) / (PI.toFloat() / 4f)).roundToInt() * (PI.toFloat() / 4f)
                p1 = Offset(p0.x + len * cos(ang), p0.y + len * sin(ang))
            }
            val base = existing ?: newNode(createTool, p0.x, p0.y, 0f, 0f, parent?.id)
            node = base.copy(x = p0.x, y = p0.y, w = 0f, h = 0f, points = listOf(Pt(0f, 0f), Pt(p1.x - p0.x, p1.y - p0.y))).normalizedPath()
            activeOverlay = "${fmt((p1 - p0).getDistance())}"
        } else {
            var dx = p1.x - p0.x
            var dy = p1.y - p0.y
            if (shift) {
                val s = max(abs(dx), abs(dy))
                dx = s * (if (dx < 0) -1f else 1f)
                dy = s * (if (dy < 0) -1f else 1f)
            }
            val rect = if (alt) Rect(p0.x - abs(dx), p0.y - abs(dy), p0.x + abs(dx), p0.y + abs(dy))
            else Rect(min(p0.x, p0.x + dx), min(p0.y, p0.y + dy), max(p0.x, p0.x + dx), max(p0.y, p0.y + dy))
            val base = existing ?: newNode(createTool, rect.left, rect.top, rect.width, rect.height, parent?.id)
            node = base.copy(x = rect.left, y = rect.top, w = max(1f, rect.width), h = max(1f, rect.height))
            activeOverlay = "${fmt(node.w)} × ${fmt(node.h)}"
        }
        creatingId = node.id
        setNodes(dragStartNodes + node)
        selection = setOf(node.id)
    }

    fun endCreate() {
        if (!gestureActive) return
        gestureActive = false
        guides = emptyList()
        activeOverlay = null
        val id = creatingId
        creatingId = null
        if (id == null) {
            undoStack.removeLastOrNull()
            updateFlags()
            return
        }
        commit(nodes, record = false)
        selection = setOf(id)
        tool = Tool.SELECT
        Haptics.play(Haptic.CONFIRM)
    }

    /** Tap with a shape tool: creates a default sized shape centered at the tap. */
    fun createAt(world: Offset, t: Tool) {
        val parent = frameAt(world, emptySet())
        val p = snapPoint(world, parent?.id)
        guides = emptyList()
        val size = if (t == Tool.FRAME) 200f else 100f
        val node = if (t == Tool.LINE || t == Tool.ARROW) {
            newNode(t, p.x - 50f, p.y, 100f, 0f, parent?.id).copy(points = listOf(Pt(0f, 0f), Pt(100f, 0f)))
        } else newNode(t, pixel(p.x - size / 2f), pixel(p.y - size / 2f), size, size, parent?.id)
        commit(nodes + node)
        selection = setOf(node.id)
        tool = Tool.SELECT
        Haptics.play(Haptic.CONFIRM)
    }

    // ------------------------------------------------------------------ text

    fun createText(world: Offset) {
        val parent = frameAt(world, emptySet())
        val p = snapPoint(world, parent?.id)
        guides = emptyList()
        // Like Figma, a new text takes the type of the last text worked on (font, weight, size, spacing, colour)
        val base = newNode(Tool.TEXT, p.x, p.y, 10f, 24f, parent?.id).copy(fontSize = 20f, text = "")
        val n = lastTextStyle?.let { st ->
            base.copy(
                font = st.font, fontFamily = st.fontFamily, fontWeight = st.fontWeight, fontSize = st.fontSize, italic = st.italic,
                letterSpacing = st.letterSpacing, lineHeight = st.lineHeight, textDecoration = st.textDecoration, textCase = st.textCase,
                fills = st.fills.ifEmpty { base.fills },
            )
        } ?: base
        commit(nodes + n)
        selection = setOf(n.id)
        tool = Tool.SELECT
        textUntouched = false
        editingTextId = n.id
    }

    /** A finished text layer in the middle of the view. */
    fun addText(text: String) = oneStep {
        createText(toWorld(canvasCenter()))
        updateEditingText(text)
        finishTextEditing()
        if (selectedNodes.size == 1) centerSelectionAt(toWorld(canvasCenter()))
    }

    /** Moves the selected layers so that their middle lies at [world]. */
    fun centerSelectionAt(world: Offset) {
        val b = selectionBounds ?: return
        val roots = nodeMap.topLevelOf(selection)
        if (roots.isNotEmpty()) commitCoalesced("paste-here", nodes.translateSubtrees(roots, (world.x - b.center.x).roundToInt().toFloat(), (world.y - b.center.y).roundToInt().toFloat()))
    }

    /** Double click on a side of the selection: a text takes the size of its words, a frame the size of what is in it (Figma). */
    fun fitToContent() {
        val n = selectedNodes.singleOrNull() ?: return
        if (n.type == NodeType.TEXT) { if (!n.autoWidth) { updateSelected { it.copy(autoWidth = true) }; refitTexts() }; return }
        if (n.type != NodeType.FRAME || n.layout != null) return
        val kids = nodes.filter { it.parentId == n.id && it.visible }.map { it.bounds() }
        if (kids.isEmpty()) return
        val l = kids.minOf { it.left }; val t = kids.minOf { it.top }; val r = kids.maxOf { it.right }; val b = kids.maxOf { it.bottom }
        updateSelected { it.copy(x = l, y = t, w = r - l, h = b - t) }
    }

    private var textUntouched = false

    fun startTextEditing(id: String) {
        val n = nodeMap[id] ?: return
        if (n.type != NodeType.TEXT) return
        // (looking into a text without changing it isn't a step)
        textUntouched = true
        selection = setOf(id)
        editingTextId = id
    }

    fun updateEditingText(text: String) {
        val id = editingTextId ?: return
        if (textUntouched) { if (nodeMap[id]?.text == text) return; textUntouched = false; checkpoint() }
        // Like Figma, a text layer is named after what it says — until it is renamed by hand
        val follows = nodeMap[id]?.let { n -> n.part == null && mainAround(id) == null && (n.name == textLayerName(n.text) || DefaultTextName.matches(n.name)) } == true
        setNodes(fitTexts(nodes.map { if (it.id == id) it.copy(text = text, spans = it.spans.after(it.text, text), name = if (follows) textLayerName(text).ifEmpty { it.name } else it.name) else it }).normalized())
    }

    private val DefaultTextName = Regex("^(Text|Текст)( \\d+)?$")

    /** The first line of a text, as its layer name. */
    private fun textLayerName(t: String) = t.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(48).orEmpty()

    fun finishTextEditing() {
        val id = editingTextId ?: return
        editingTextId = null
        val n = nodeMap[id]
        if (n != null && n.text.isBlank()) {
            if (textUntouched) checkpoint()
            setNodes(nodes.removeWithDescendants(listOf(id)).normalized())
            selection = selection - id
            // (a new text left empty was nothing at all)
            if (undoStack.lastOrNull()?.pages == document.pages) { undoStack.removeLast(); updateFlags() }
        }
        textUntouched = false
    }

    // ------------------------------------------------------------------ pen & pencil

    fun beginPencil(world: Offset) {
        pencilPoints = listOf(world)
    }

    fun updatePencil(world: Offset) {
        val last = pencilPoints.lastOrNull() ?: return
        if ((world - last).getDistance() * scale > 2f) pencilPoints = pencilPoints + world
    }

    fun endPencil() {
        val pts = simplify(pencilPoints, 1.2f / scale)
        pencilPoints = emptyList()
        if (pts.size < 2) return
        val parent = frameAt(pts.first(), emptySet())
        val node = Node(
            id = newId(),
            type = NodeType.PATH,
            name = tr("Drawing", "Рисунок") + " ${countOf(NodeType.PATH) + 1}",
            parentId = parent?.id,
            points = pts.map { Pt(it.x, it.y) },
            smooth = true,
            strokes = listOf(StrokeStyle(0xFF1D1B20, 3f)),
        ).normalizedPath()
        commit(nodes + node)
    }

    private fun simplify(points: List<Offset>, eps: Float): List<Offset> {
        if (points.size < 3) return points
        var maxD = 0f
        var idx = 0
        val a = points.first()
        val b = points.last()
        for (i in 1 until points.size - 1) {
            val d = app.maket.model.distToSegment(points[i], a, b)
            if (d > maxD) { maxD = d; idx = i }
        }
        return if (maxD > eps) {
            simplify(points.subList(0, idx + 1), eps).dropLast(1) + simplify(points.subList(idx, points.size), eps)
        } else listOf(a, b)
    }

    // ------------------------------------------------------------------ selection

    fun select(id: String, additive: Boolean) {
        Haptics.play(Haptic.TICK)
        selection = if (additive) {
            if (id in selection) selection - id else selection + id
        } else setOf(id)
    }

    fun openDock(section: Section? = null) {
        if (selection.isEmpty()) {
            // (a command that does nothing looks broken: it says what it waits for)
            if (section == Section.EXPORT) toast(tr("Select what to export first", "Сначала выделите, что экспортировать"))
            else libraryOpen = false
            return
        }
        libraryOpen = false
        if (section != null) { dockSection = section; sectionAsk = section to (sectionAsk?.second ?: 0) + 1 }
        dockOpen = true
        Haptics.play(Haptic.CLICK)
    }

    /** The section Properties was last left at (the colour aside). */
    internal var propsSection: Section? = null

    /** Properties besides the colour, which has a button of its own: where one left off, or what the layer is about. */
    fun openProperties() {
        if (devMode || selection.isEmpty()) return openDock()
        val all = sectionsFor(selectedNodes)
        val about = setOf(Section.COMPONENT, Section.TEXT, Section.IMAGE)
        openDock(propsSection?.takeIf { it in all } ?: all.firstOrNull { it in about } ?: Section.LAYOUT)
    }

    fun selectAll() {
        val parent = selectedNodes.firstOrNull()?.parentId
        selection = nodes.filter { it.parentId == parent && it.visible && !it.locked }.map { it.id }.toSet()
    }

    fun clearSelection() {
        finishTextEditing()
        editingPathId = null
        editingPoint = null
        editingPoints = emptySet()
        selection = emptySet()
        dockOpen = false
    }

    fun selectChildren() {
        val kids = nodes.filter { it.parentId in selection }.map { it.id }.toSet()
        if (kids.isNotEmpty()) selection = kids
    }

    fun selectParent() {
        val parents = selectedNodes.mapNotNull { it.parentId }.toSet()
        if (parents.isNotEmpty()) selection = parents
    }

    // ------------------------------------------------------------------ commands

    fun deleteSelection() = atRest {
        if (selection.isEmpty()) return
        val n = selection.size
        commit(nodes.removeWithDescendants(selection))
        selection = emptySet()
        dockOpen = false
        val msg = if (n == 1) tr("Deleted", "Удалено") else tr("Deleted $n layers", "Удалено слоёв: $n")
        undoableMessages += msg
        toast(msg)
        app.maket.ui.Haptics.play(app.maket.ui.Haptic.CONFIRM)
    }

    fun duplicate() = atRest {
        val roots = nodeMap.topLevelOf(selection)
        if (roots.isEmpty()) return
        // Each copy right after its original (in auto layout it lands next to it, like Figma)
        val (list, newRoots) = nodes.duplicatedAfter(roots, 16f, 16f).withCopiedMockups(roots)
        commit(list)
        selection = newRoots.toSet()
    }

    /** Copies in the same spot (Alt-drag and Ctrl+Shift+D start from here). */
    fun duplicateInPlace() = atRest {
        val roots = nodeMap.topLevelOf(selection)
        if (roots.isEmpty()) return
        val (list, newRoots) = nodes.duplicatedAfter(roots, 0f, 0f).withCopiedMockups(roots)
        commit(list)
        selection = newRoots.toSet()
    }

    /** Right click → Paste here: the pasted layers land at the cursor. */
    fun pasteAt(screen: Offset): Unit = oneStep {
        val was = document
        paste()
        val b = selectionBounds
        val w = toWorld(screen)
        val roots = nodeMap.topLevelOf(selection)
        // (with nothing to paste the picked layers stay where they are)
        if (b != null && roots.isNotEmpty() && document !== was)
        commitCoalesced("paste-here", nodes.translateSubtrees(roots, w.x - b.left, w.y - b.top))
    }

    /** Figma's "Paste to replace" (Ctrl+Shift+R): the clipboard takes the place of the selection. */
    fun pasteReplace(): Unit = oneStep { replaceByPaste() }
    private fun replaceByPaste() {
        val old = nodeMap.topLevelOf(selection)
        val b = selectionBounds
        if (old.isEmpty() || b == null || Clipboard.nodes.isEmpty()) { paste(); return }
        val parent = nodeMap[old.first()]?.parentId
        // (beside what it replaces, not into it: that goes away)
        selection = emptySet()
        val was = document
        paste()
        if (document === was) { selection = old.toSet(); return }
        val roots = nodeMap.topLevelOf(selection)
        val nb = selectionBounds ?: return
        var list = nodes.removeWithDescendants(old.toSet()).translateSubtrees(roots, b.left - nb.left, b.top - nb.top)
        if (parent != null && list.any { it.id == parent }) list = list.map { if (it.id in roots) it.copy(parentId = parent) else it }
        commitCoalesced("paste-replace", list)
        selection = roots.toSet()
    }

    /** Ctrl+Shift+A: everything next to the selection that isn't selected. */
    fun selectInverse() {
        val parent = selectedNodes.firstOrNull()?.parentId
        selection = nodes.filter { it.parentId == parent && it.visible && !it.locked && it.id !in selection }.map { it.id }.toSet()
    }

    /** Ctrl+arrows: resize the selection by [dw] × [dh] (Shift: by 10), like Figma. */
    fun resizeBy(dw: Float, dh: Float) {
        val roots = nodeMap.topLevelOf(selection)
        if (roots.isEmpty()) return
        commitCoalesced("resize-keys", nodes.map { n ->
            if (n.id in roots && n.type != NodeType.GROUP && n.rotation == 0f) n.withSize(max(1f, n.w + dw), max(1f, n.h + dh)) else n
        })
    }

    /** Ctrl+Shift+X strikethrough, Alt+, / Alt+. letter spacing on text layers. */
    fun toggleStrike() = updateSelected("strike") { n -> if (n.type == NodeType.TEXT) n.copy(textDecoration = n.textDecoration xor 2) else n }
    fun letterSpacingBy(d: Float) { updateSelected("letterSpacing") { n -> if (n.type == NodeType.TEXT) n.copy(letterSpacing = n.letterSpacing + d) else n }; refitTexts() }

    /** Alt+Shift+, / . : the lines of the picked texts closer or wider (from the font's own height when it was left to it). */
    fun lineHeightBy(d: Float) {
        updateSelected("line-height") { n -> if (n.type == NodeType.TEXT) n.copy(lineHeight = ((if (n.lineHeight > 0f) n.lineHeight else (n.fontSize * 1.2f).roundToInt().toFloat()) + d).coerceAtLeast(1f)) else n }
        refitTexts()
    }

    /** Ctrl+Shift+V: pastes exactly where the copied layers were. */
    fun pasteInPlace() = atRest {
        if (Clipboard.nodes.isEmpty()) { paste(); return }
        val src = Clipboard.nodes
        val srcIds = src.map { it.id }.toSet()
        val roots = Clipboard.roots.filter { it in srcIds }
        val (copies, newRoots) = src.copySubtrees(roots)
        val ids = nodeMap.keys
        val list = copies.map { if (it.id in newRoots && it.parentId != null && it.parentId !in ids) it.copy(parentId = null) else it }
        if (Clipboard.images.isNotEmpty()) document = document.copy(images = document.images + Clipboard.images)
        commit(nodes + list)
        selection = newRoots.toSet()
    }

    /** Reads the system clipboard's text (set by the screen); used to paste SVG copied from Figma or a browser. */
    var systemClipText: (() -> String?)? = null
    private var systemClipAtCopy: String? = null
    private var pieceAtCopy: Int? = null
    /** A computer: our copy takes the system clipboard too, so what is newer there (a screenshot, a text) is known by itself. */
    var systemClipTake: ((String) -> Unit)? = null

    /** SVG text waiting in the system clipboard that is newer than our own last copy, or null. */
    fun clipboardSvg(): String? {
        val t = runCatching { systemClipText?.invoke() }.getOrNull() ?: return null
        if (!looksLikeSvg(t)) return null
        return t.takeIf { Clipboard.nodes.isEmpty() || it != systemClipAtCopy }
    }

    fun copy() = atRest {
        val roots = nodeMap.topLevelOf(selection)
        if (roots.isEmpty()) return
        val take = systemClipTake
        if (take != null) runCatching { take(roots.mapNotNull { nodeMap[it]?.let { n -> if (n.type == NodeType.TEXT) n.text else n.name } }.joinToString("\n")) }
        systemClipAtCopy = runCatching { systemClipText?.invoke() }.getOrNull()
        pieceAtCopy = figmaPiece()?.hashCode()
        val all = mutableSetOf<String>()
        roots.forEach { all += it; all += nodes.descendantIds(it) }
        Clipboard.nodes = nodes.filter { it.id in all }
        Clipboard.roots = roots
        val imgIds = Clipboard.nodes.flatMap { listOfNotNull(it.imageId) + it.fills.mapNotNull { f -> f.imageId } }.toSet()
        Clipboard.images = document.images.filterKeys { it in imgIds }
        toast(tr("Copied", "Скопировано"))
        // A computer: what was copied here pastes into Figma as layers too. Big pieces take a moment: they are put there when ready
        if (take != null && Clipboard.nodes.size <= 4000 && Clipboard.images.values.sumOf { it.length.toLong() } < 24_000_000L) {
            val page = nodes; val doc = document; val said = systemClipAtCopy
            work {
                val html = runCatching { app.maket.figma.FigmaBridge.clip(doc, page, roots.toSet()) }.getOrNull() ?: return@work
                // (nothing else was copied meanwhile)
                if (said != null && runCatching { systemClipText?.invoke() }.getOrNull() == said) app.maket.platform.putClipboard(html, said)
            }
        }
    }

    /** Runs what takes a while beside the editor (set by the screen to its own scope). */
    internal var work: (suspend kotlinx.coroutines.CoroutineScope.() -> Unit) -> Unit = { kotlinx.coroutines.MainScope().launch(block = it) }

    /** Puts the selection (or every screen) into the clipboard so that it pastes into Figma as layers. */
    fun copyForFigma() = atRest {
        val roots = nodeMap.topLevelOf(selection).ifEmpty { nodes.filter { it.parentId == null && it.visible }.map { it.id }.toSet() }
        if (roots.isEmpty()) { toast(tr("Nothing to copy", "Нечего копировать")); return }
        val page = nodes; val doc = document
        work {
            val html = runCatching { app.maket.figma.FigmaBridge.clip(doc, page, roots.toSet()) }.getOrNull()
            val names = roots.mapNotNull { nodeMap[it]?.name }.joinToString("\n")
            if (html != null && app.maket.platform.putClipboard(html, names)) {
                pieceAtCopy = figmaPiece()?.hashCode()
                toast(if (app.maket.platform.isDesktopPlatform) tr("Copied: paste it in Figma with Ctrl+V", "Скопировано: вставьте в Figma через Ctrl+V") else tr("Copied: now paste it in Figma", "Скопировано: теперь вставьте в Figma"))
            } else toast(tr("Too much for the clipboard: save a .fig file instead", "Для буфера это слишком много: сохраните файл .fig"))
        }
    }

    /** Layers copied in Figma, waiting in the system clipboard. */
    private fun figmaPiece(): String? = runCatching { app.maket.platform.clipboardHtml() }.getOrNull()?.takeIf { "(figma)" in it }

    /** Pastes them as layers of this design: with their fonts and, when the Figma key is known, with their pictures. */
    private fun pasteFigma(html: String) {
        val target = selectedNodes.singleOrNull()?.takeIf { it.type == NodeType.FRAME }?.id
        val on = pageId
        work {
            val piece = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                runCatching { app.maket.figma.FigmaFile.fromClipboard(html)?.let { f -> val r = app.maket.figma.FigmaRead(f); Triple(f, r, r.layers()) } }.getOrNull()
            }
            if (piece == null || piece.third.first.isEmpty()) { toast(tr("Nothing here to paste from Figma", "Из Figma вставить нечего")); return@work }
            val (file, read, got) = piece
            val known = document.colorVars.map { it.id }.toSet(); val modes = document.varModes.map { it.id }.toSet()
            // Colours tied to variables of another design stay as colours
            val plain = got.first.map { n -> n.copy(fills = n.fills.map { if (it.varId != null && it.varId !in known) it.copy(varId = null) else it }, strokes = n.strokes.map { if (it.varId != null && it.varId !in known) it.copy(varId = null) else it }, varMode = n.varMode?.takeIf { it in modes }) }
            // Their fonts first: laid out once, and right
            val lost = app.maket.figma.FigmaBridge.fonts(read.families) { }
            val m = measurer
            val layers = if (m == null || lost.isEmpty()) plain else app.maket.figma.FigmaBridge.keepRoom(plain, lost, m)
            if (pageId != on) selectPage(on)
            placeCopied(layers, layers.filter { it.parentId == null }.map { it.id }, got.second, target?.let { nodeMap[it] })
            var bare = read.missing.size
            // Figma's clipboard has only the names of pictures: they are asked for by them
            if (bare > 0 && file.source != null && app.maket.figma.FigmaWeb.key.isNotEmpty()) {
                val pics = runCatching { app.maket.figma.FigmaWeb.pictures(file.source, read.missing) }.getOrDefault(emptyMap())
                if (pics.isNotEmpty()) { document = document.copy(images = document.images + with(app.maket.figma.FigmaBridge) { pics.kept() }); bare -= pics.size }
            }
            if (bare > 0) toast(tr("Figma doesn’t put pictures into the clipboard: open the .fig file, or add the Figma key on the home screen", "Figma не кладёт картинки в буфер: откройте файл .fig или добавьте ключ Figma на главном экране"))
            else if (lost.isNotEmpty()) toast(tr("Fonts not found: ", "Не нашлись шрифты: ") + lost.take(3).joinToString(", "))
        }
    }

    private fun selectionSubtree(): Set<String> {
        val out = mutableSetOf<String>()
        selection.forEach { out += it; out += nodes.descendantIds(it) }
        return out
    }

    /** Solid colours used in the selection (fills, strokes, gradient stops), most used first. */
    fun selectionColors(): List<Pair<Long, Int>> {
        val ids = selectionSubtree()
        val counts = LinkedHashMap<Long, Int>()
        fun add(c: Long) { counts[c] = (counts[c] ?: 0) + 1 }
        nodes.forEach { n ->
            if (n.id !in ids) return@forEach
            n.fills.forEach { f -> if (f.visible) { if (f.type == app.maket.model.FillType.SOLID) add(f.color) else f.stops.forEach { add(it.color) } } }
            n.strokes.forEach { s -> if (s.visible) add(s.color) }
        }
        return counts.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }

    fun replaceSelectionColor(from: Long, to: Long) {
        val ids = selectionSubtree()
        val list = nodes.map { n ->
            if (n.id !in ids) n
            else n.copy(
                fills = n.fills.map { f -> f.copy(color = if (f.color == from) to else f.color, stops = f.stops.map { g -> if (g.color == from) g.copy(color = to) else g }) },
                strokes = n.strokes.map { s -> if (s.color == from) s.copy(color = to) else s },
            )
        }
        commitCoalesced("sel-color", list)
    }

    /** Layer whose look "Paste style" applies (fills, strokes, effects, corners, type). */
    var styleSource by mutableStateOf<Node?>(null)
    /** The styles sheet (saved and ready-made looks). */
    var stylesOpen by mutableStateOf(false)

    fun copyStyle() {
        val n = selectedNodes.firstOrNull() ?: return
        styleSource = n
        toast(tr("Style copied", "Стиль скопирован"))
    }

    fun pasteStyle() {
        val s = styleSource ?: return
        applyLook(s)
        toast(tr("Style pasted", "Стиль применён"))
    }

    /** Puts a saved look on the selection: paint, strokes, effects, corners and, between texts, the type. */
    fun applyLook(s: Node) {
        if (selection.isEmpty()) return
        // A photo look (recolour / light only): added on top, everything else the layer wears stays
        val lookOnly = s.fills.isEmpty() && s.strokes.isEmpty() && s.effects.isNotEmpty() &&
            s.effects.all { it.type == app.maket.model.EffectType.TINT || it.type == app.maket.model.EffectType.LIGHT || it.type == app.maket.model.EffectType.FILTER }
        if (lookOnly) {
            updateSelected { n -> n.copy(shadow = null, effects = n.allEffects().filter { e -> s.effects.none { it.type == e.type } } + s.effects) }
            Haptics.play(Haptic.CONFIRM)
            return
        }
        updateSelected { n ->
            var r = n.copy(
                // (a text without any paint can't be seen: the look of a layer that has none leaves it its own)
                fills = if (n.type == NodeType.GROUP || n.type == NodeType.TEXT && s.fills.none { it.visible }) n.fills else s.fills,
                strokes = s.strokes, effects = s.effects, shadow = s.shadow,
                opacity = s.opacity, blend = s.blend,
            )
            val boxy = { t: NodeType -> t == NodeType.RECT || t == NodeType.FRAME || t == NodeType.IMAGE }
            if (boxy(n.type) && boxy(s.type)) r = r.copy(cornerRadius = s.cornerRadius, cornerRadii = s.cornerRadii, cornerSmoothing = s.cornerSmoothing)
            if (n.type == NodeType.TEXT && s.type == NodeType.TEXT) r = r.copy(
                fontSize = s.fontSize, fontWeight = s.fontWeight, italic = s.italic, font = s.font, fontFamily = s.fontFamily,
                letterSpacing = s.letterSpacing, lineHeight = s.lineHeight, textDecoration = s.textDecoration,
                textCase = s.textCase, textAlign = s.textAlign,
            )
            r
        }
        Haptics.play(Haptic.CONFIRM)
    }

    // ---- the file's own styles (Figma "local styles")

    fun saveStyle(name: String) {
        val n = selectedNodes.firstOrNull() ?: return
        val look = n.styleOnly()
        document = document.copy(styles = document.styles + app.maket.model.SavedStyle(newId(), name.ifBlank { tr("Style", "Стиль") }, look))
        toast(tr("Style saved", "Стиль сохранён"))
        Haptics.play(Haptic.CONFIRM)
    }

    fun renameStyle(id: String, name: String) {
        document = document.copy(styles = document.styles.map { if (it.id == id) it.copy(name = name) else it })
    }

    fun deleteStyle(id: String) {
        document = document.copy(styles = document.styles.filterNot { it.id == id })
    }

    /** Selects every layer of the same kind and colour on the page, like Figma's "Select matching layers". */
    fun selectMatching() {
        val ref = selectedNodes.firstOrNull() ?: return
        val color = ref.fills.firstOrNull { it.visible }?.color
        val map = nodeMap
        val found = nodes.filter {
            it.type == ref.type && map.isEffectivelyVisible(it) && !map.isEffectivelyLocked(it) &&
                it.fills.firstOrNull { f -> f.visible }?.color == color &&
                (ref.type != NodeType.TEXT || (it.fontSize == ref.fontSize && it.fontWeight == ref.fontWeight))
        }.map { it.id }.toSet()
        if (found.isEmpty()) return
        selection = found
        toast(tr("Selected ${found.size}", "Выделено: ${found.size}"))
    }

    fun cut() = atRest {
        copy()
        if (selection.isEmpty()) return
        commit(nodes.removeWithDescendants(selection))
        selection = emptySet()
    }

    fun paste() = atRest {
        // SVG copied elsewhere (Figma "Copy as SVG", a browser, an icon site) pastes as editable layers
        clipboardSvg()?.let { importSvgText(it, "SVG"); return }
        // Layers copied in Figma
        figmaPiece()?.let { piece ->
            // (our own copy lies there for Figma too)
            val said = runCatching { systemClipText?.invoke() }.getOrNull()
            val ours = Clipboard.nodes.isNotEmpty() && (piece.hashCode() == pieceAtCopy || systemClipTake != null && said != null && said == systemClipAtCopy)
            if (!ours) { pasteFigma(piece); return }
        }
        // A computer: a picture or a text copied in another program becomes a layer
        if (systemClipTake != null) {
            val pics = app.maket.platform.clipboardPictures()
            if (pics.isNotEmpty()) { selection = emptySet(); insertImages(pics); return }
            val t = runCatching { systemClipText?.invoke() }.getOrNull()?.takeIf { it.isNotBlank() && it != systemClipAtCopy }
            if (t != null) { addText(t.trim().take(20_000)); return }
        }
        if (Clipboard.nodes.isEmpty()) return
        val srcIds = Clipboard.nodes.map { it.id }.toSet()
        // Paste into the selected frame if one is selected, keeping relative offsets
        placeCopied(Clipboard.nodes, Clipboard.roots.filter { it in srcIds }, Clipboard.images, selectedNodes.singleOrNull()?.takeIf { it.type == NodeType.FRAME && it.id !in srcIds })
    }

    private fun placeCopied(src: List<Node>, roots: List<String>, images: Map<String, String>, target: Node?) {
        val (copies, newRoots) = src.copySubtrees(roots)
        var list = copies
        if (target != null) {
            list = list.map { if (it.id in newRoots) it.copy(parentId = target.id) else it }
            val b = unionBounds(list.filter { it.id in newRoots })
            if (b != null && !target.bounds().overlaps(b)) {
                list = list.translateSubtrees(newRoots, target.x + 16f - b.left, target.y + 16f - b.top)
            }
        } else {
            // keep original parent only if it still exists on this page
            val ids = nodeMap.keys
            list = list.map { if (it.id in newRoots && it.parentId != null && it.parentId !in ids) it.copy(parentId = null) else it }
            val existsSamePlace = nodes.any { n -> src.any { it.id == n.id } }
            if (existsSamePlace) list = list.translateSubtrees(newRoots, 16f, 16f)
            else {
                val b = unionBounds(list.filter { it.id in newRoots })
                if (b != null) {
                    val c = toWorld(canvasCenter())
                    val visible = Rect(toWorld(Offset.Zero), toWorld(Offset(canvasSize.width, canvasSize.height)))
                    if (!visible.overlaps(b)) list = list.translateSubtrees(newRoots, c.x - b.center.x, c.y - b.center.y)
                }
            }
        }
        if (images.isNotEmpty()) document = document.copy(images = document.images + images)
        commit(nodes + list)
        selection = newRoots.toSet()
    }

    fun group() = atRest {
        val map = nodeMap
        val roots = map.topLevelOf(selection)
        if (roots.isEmpty()) return
        val sel = roots.mapNotNull { map[it] }
        val parent = sel.map { it.parentId }.distinct().singleOrNull()
        val gid = newId()
        val g = Node(id = gid, type = NodeType.GROUP, name = tr("Group", "Группа") + " ${countOf(NodeType.GROUP) + 1}", parentId = parent)
        val topIdx = nodes.indexOfLast { it.id in roots }
        val list = nodes.toMutableList()
        list.add(topIdx + 1, g)
        val result = list.map { if (it.id in roots) it.copy(parentId = gid) else it }
        commit(result)
        selection = setOf(gid)
    }

    /**
     * Figma "Use as mask": one layer toggles being a mask; several layers are grouped and the
     * bottom one masks the rest.
     */
    fun useAsMask() = atRest {
        val map = nodeMap
        val roots = map.topLevelOf(selection).mapNotNull { map[it] }
        if (roots.isEmpty()) return
        if (roots.size == 1) {
            val n = roots[0]
            commit(nodes.map { if (it.id == n.id) it.copy(isMask = !it.isMask) else it })
            tip(if (n.isMask) tr("No longer a mask", "Больше не маска") else tr("Now masks the layers above it", "Теперь маскирует слои над ним"))
            Haptics.play(Haptic.CONFIRM)
            return
        }
        group()
        val gid = selection.single()
        val bottom = nodes.firstOrNull { it.parentId == gid } ?: return
        commit(nodes.map {
            when (it.id) {
                bottom.id -> it.copy(isMask = true)
                gid -> it.copy(name = tr("Mask group", "Группа с маской"))
                else -> it
            }
        }, record = false)
        Haptics.play(Haptic.CONFIRM)
        tip(tr("“${bottom.name}” masks the group", "«${bottom.name}» маскирует группу"))
    }

    fun ungroup() = atRest {
        val groups = selectedNodes.filter { it.type == NodeType.GROUP || it.type == NodeType.FRAME }
        if (groups.isEmpty()) return
        val newSel = mutableSetOf<String>()
        var list = nodes
        groups.forEach { g0 ->
            // (a group in a group that has just been taken apart stands elsewhere now)
            val g = list.firstOrNull { it.id == g0.id } ?: return@forEach
            newSel -= g.id
            val kids = list.filter { it.parentId == g.id }
            newSel += kids.map { it.id }
            // children take the group's place in z-order
            val m = list.toMutableList()
            val kidsUpdated = kids.map { it.copy(parentId = g.parentId) }
            m.removeAll { k -> kids.any { it.id == k.id } }
            val gi = m.indexOfFirst { it.id == g.id }
            m.removeAt(gi)
            m.addAll(gi, kidsUpdated)
            list = m
        }
        commit(list)
        selection = newSel
    }

    fun wrapInFrame() = atRest {
        val map = nodeMap
        val roots = map.topLevelOf(selection)
        val sel = roots.mapNotNull { map[it] }
        val b = unionBounds(sel) ?: return
        val parent = sel.map { it.parentId }.distinct().singleOrNull()
        val f = newNode(Tool.FRAME, b.left, b.top, b.width, b.height, parent)
        val topIdx = nodes.indexOfLast { it.id in roots }
        val list = nodes.toMutableList()
        list.add(topIdx + 1, f)
        commit(list.map { if (it.id in roots) it.copy(parentId = f.id) else it })
        selection = setOf(f.id)
    }

    /**
     * Makes layer [id] scroll in Play mode ([v]: see [Node.overflow]). A group has no window of its own, it is as large as
     * what is in it: it becomes a frame, cut to the screen around it. An auto layout frame stops hugging that way.
     */
    fun setScrolling(id: String, v: Int) = atRest {
        val n = nodeMap[id] ?: return
        if (v == 0) { updateProto(id) { it.copy(overflow = 0) }; return }
        val p = n.parentId?.let { nodeMap[it] }?.let { var q: Node = it; while (q.type == NodeType.GROUP) q = nodeMap[q.parentId ?: break] ?: break; q }?.takeIf { it.type == NodeType.FRAME }
        val vert = v == 1 || v == 3
        val side = v == 2 || v == 3
        fun cut(m: Node): Node {
            if (p == null || m.rotation != 0f) return m
            // The part of it that is on the screen: that is the window
            val w = if (side && m.x + m.w > p.x + p.w + 0.5f && p.x + p.w - m.x > 24f) p.x + p.w - m.x else m.w
            val h = if (vert && m.y + m.h > p.y + p.h + 0.5f && p.y + p.h - m.y > 24f) p.y + p.h - m.y else m.h
            return m.copy(w = w, h = h)
        }
        val made = when {
            n.type == NodeType.GROUP -> cut(n.copy(type = NodeType.FRAME, fills = emptyList(), strokes = emptyList()))
            n.layout != null -> cut(n).let { m -> m.copy(layout = n.layout.copy(hugW = if (side && m.w != n.w) false else n.layout.hugW, hugH = if (vert && m.h != n.h) false else n.layout.hugH)) }
            n.parentId != null && n.overflow == 0 && !n.clip -> cut(n)
            else -> n
        }.copy(overflow = v, clip = true)
        commit(nodes.map { if (it.id == id) made else it })
    }

    /** What is picked, in a window that scrolls (a frame around it unless it is one layer that can be the window itself). */
    fun makeScrollable(): Unit = oneStep { scrolls() }
    private fun scrolls() {
        val one = selection.singleOrNull()?.let { nodeMap[it] }?.takeIf { (it.type == NodeType.FRAME || it.type == NodeType.GROUP) && it.libKey == null }
        if (one == null) { if (selection.isEmpty()) return; wrapInFrame() }
        val id = selection.singleOrNull() ?: return
        val n = nodeMap[id] ?: return
        val p = n.parentId?.let { nodeMap[it] }
        val wide = p != null && n.x + n.w > p.x + p.w + 0.5f
        val tall = p != null && n.y + n.h > p.y + p.h + 0.5f
        setScrolling(id, if (wide && !tall) 2 else 1)
        Haptics.play(Haptic.CONFIRM)
        val now = nodeMap[id] ?: return
        toast(if (scrollRange(nodes, now).getDistance() > 0.5f) tr("Scrolls in Play mode", "Прокручивается в запуске") else tr("Now make the frame smaller than what's in it", "Теперь сделайте фрейм меньше содержимого"))
    }

    fun reorder(op: ZOrder) = atRest {
        if (selection.isEmpty()) return
        commit(nodes.reorder(selection, op))
    }

    fun align(op: AlignOp) {
        val map = nodeMap
        val roots = map.topLevelOf(selection).mapNotNull { map[it] }
        if (roots.isEmpty()) return
        val ref: Rect = if (roots.size == 1) {
            val p = roots[0].parentId?.let { map[it] } ?: return
            p.bounds()
        } else unionBounds(roots) ?: return
        var list = nodes
        roots.forEach { n ->
            val b = n.bounds()
            val dx = when (op) {
                AlignOp.LEFT -> ref.left - b.left
                AlignOp.HCENTER -> ref.center.x - b.center.x
                AlignOp.RIGHT -> ref.right - b.right
                else -> 0f
            }
            val dy = when (op) {
                AlignOp.TOP -> ref.top - b.top
                AlignOp.VCENTER -> ref.center.y - b.center.y
                AlignOp.BOTTOM -> ref.bottom - b.bottom
                else -> 0f
            }
            list = list.translateSubtrees(listOf(n.id), pixel(dx), pixel(dy))
        }
        // Aligned in its frame, it stays so (Figma-like): its constraint follows the alignment, so resizing it or
        // its frame keeps it centred / at that edge
        if (roots.size == 1 && roots[0].parentId != null) {
            val id = roots[0].id
            list = list.map {
                if (it.id != id) it else when (op) {
                    AlignOp.LEFT -> it.copy(constraintH = 0)
                    AlignOp.HCENTER -> it.copy(constraintH = 3)
                    AlignOp.RIGHT -> it.copy(constraintH = 1)
                    AlignOp.TOP -> it.copy(constraintV = 0)
                    AlignOp.VCENTER -> it.copy(constraintV = 3)
                    AlignOp.BOTTOM -> it.copy(constraintV = 1)
                    else -> it
                }
            }
        }
        commit(list)
    }

    /**
     * Figma's "Tidy up": puts the selection into a neat row, column or grid with one even gap,
     * keeping the reading order (top to bottom, left to right).
     */
    fun tidyUp() {
        val map = nodeMap
        val roots = map.topLevelOf(selection).mapNotNull { map[it] }
        if (roots.size < 2) return
        val boxes = roots.associate { it.id to it.bounds() }
        val all = unionBounds(roots) ?: return
        val maxW = boxes.values.maxOf { it.width }
        val maxH = boxes.values.maxOf { it.height }
        val oneRow = all.height < maxH * 1.5f
        val oneCol = !oneRow && all.width < maxW * 1.5f
        val cols = when {
            oneRow -> roots.size
            oneCol -> 1
            else -> kotlin.math.ceil(kotlin.math.sqrt(roots.size.toDouble())).toInt()
        }
        // Reading order: rows by centre Y (rows = clusters within half the tallest item), then X
        val ordered = roots.sortedWith(compareBy<Node>({ ((boxes.getValue(it.id).center.y - all.top) / (maxH * 0.5f + 0.01f)).toInt() }, { boxes.getValue(it.id).left }))
            .let { if (oneRow) roots.sortedBy { boxes.getValue(it.id).left } else if (oneCol) roots.sortedBy { boxes.getValue(it.id).top } else it }
        // The gap people already use, rounded; 16 when things overlap
        val gaps = ordered.zipWithNext().map { (a, b) ->
            val ba = boxes.getValue(a.id); val bb = boxes.getValue(b.id)
            if (oneCol) bb.top - ba.bottom else bb.left - ba.right
        }.filter { it > 0f }
        val gap = (if (gaps.isEmpty()) 16f else gaps.average().toFloat()).roundToInt().toFloat().coerceAtLeast(0f)
        val rows = ordered.chunked(cols)
        val colW = List(cols) { c -> rows.mapNotNull { it.getOrNull(c) }.maxOf { boxes.getValue(it.id).width } }
        var list = nodes
        var y = all.top
        rows.forEach { row ->
            var x = all.left
            val rowH = row.maxOf { boxes.getValue(it.id).height }
            row.forEachIndexed { c, n ->
                val b = boxes.getValue(n.id)
                list = list.translateSubtrees(listOf(n.id), x - b.left, y - b.top)
                x += (if (oneRow) b.width else colW[c]) + gap
            }
            y += rowH + gap
        }
        commit(list)
        toast(tr("Tidied up · gap ${gap.roundToInt()}", "Упорядочено · отступ ${gap.roundToInt()}"))
    }

    fun distribute(horizontal: Boolean) {
        val map = nodeMap
        val roots = map.topLevelOf(selection).mapNotNull { map[it] }
        if (roots.size < 3) return
        val sorted = roots.sortedBy { if (horizontal) it.bounds().left else it.bounds().top }
        val total = sorted.sumOf { (if (horizontal) it.bounds().width else it.bounds().height).toDouble() }.toFloat()
        val start = if (horizontal) sorted.first().bounds().left else sorted.first().bounds().top
        val end = if (horizontal) sorted.last().bounds().right else sorted.last().bounds().bottom
        val gap = (end - start - total) / (sorted.size - 1)
        var cursor = start
        var list = nodes
        sorted.forEach { n ->
            val b = n.bounds()
            val d = cursor - (if (horizontal) b.left else b.top)
            list = list.translateSubtrees(listOf(n.id), if (horizontal) d else 0f, if (horizontal) 0f else d)
            cursor += (if (horizontal) b.width else b.height) + gap
        }
        commit(list)
    }

    fun flip(horizontal: Boolean) {
        val map = nodeMap
        val roots = map.topLevelOf(selection)
        val b = selectionBounds ?: return
        val all = mutableSetOf<String>()
        roots.forEach { all += it; all += nodes.descendantIds(it) }
        commit(nodes.map { if (it.id in all) it.flipped(horizontal, b) else it })
    }

    fun nudge(dx: Float, dy: Float) {
        val roots = nodeMap.topLevelOf(selection)
        if (roots.isEmpty()) return
        commitCoalesced("nudge", nodes.translateSubtrees(roots, dx, dy))
    }

    fun toggleVisible(ids: Collection<String> = selection) {
        if (ids.isEmpty()) return
        val anyVisible = nodes.any { it.id in ids && it.visible }
        commit(nodes.map { if (it.id in ids) it.copy(visible = !anyVisible) else it })
    }

    fun toggleLocked(ids: Collection<String> = selection) {
        if (ids.isEmpty()) return
        val anyUnlocked = nodes.any { it.id in ids && !it.locked }
        commit(nodes.map { if (it.id in ids) it.copy(locked = anyUnlocked) else it })
        if (anyUnlocked) selection = selection - ids.toSet()
    }

    fun rename(id: String, name: String) {
        if (name.isBlank()) return
        updateNode(id) { it.copy(name = name.trim()) }
    }

    /**
     * Renames every selected layer at once, in reading order (top to bottom, then left to right).
     * "#" in the name becomes the number: "Card #" → Card 1, Card 2…; without "#" the number is appended.
     */
    fun renameSelection(pattern: String) {
        val p = pattern.trim()
        if (p.isEmpty()) return
        val map = nodeMap
        val ordered = map.topLevelOf(selection).mapNotNull { map[it] }.sortedWith(compareBy({ (it.y / 8f).toInt() }, { it.x }))
        if (ordered.isEmpty()) return
        val names = ordered.mapIndexed { i, n -> n.id to (if ('#' in p) p.replace("#", "${i + 1}") else if (ordered.size == 1) p else "$p ${i + 1}") }.toMap()
        commit(nodes.map { n -> names[n.id]?.let { n.copy(name = it) } ?: n })
        toast(tr("Renamed ${ordered.size}", "Переименовано: ${ordered.size}"))
    }

    /** Turns "fixed size inside groups and frames" on or off for the selection. */
    fun toggleFixedSize() = atRest {
        val on = selectedNodes.any { !it.fixedSize }
        updateSelected { it.copy(fixedSize = on) }
        toast(if (on) tr("Size locked: resizing the group only moves it", "Размер закреплён: при растягивании группы слой только двигается")
        else tr("Size follows the group again", "Размер снова меняется вместе с группой"))
    }

    /** Figma's Shift+X: the fill becomes the stroke and the stroke the fill. */
    fun swapFillAndStroke() {
        if (selection.isEmpty()) return
        updateSelected { n ->
            if (n.type == NodeType.GROUP || n.type == NodeType.IMAGE) return@updateSelected n
            val f = n.fills.lastOrNull { it.visible }
            val st = n.strokes.lastOrNull { it.visible && it.width > 0f }
            val newFills = st?.let { listOf(it.paint?.takeIf { p -> p.type != app.maket.model.FillType.SOLID } ?: app.maket.model.Fill(color = it.color)) } ?: emptyList()
            val newStrokes = f?.let {
                val base = st ?: app.maket.model.StrokeStyle(width = 1f)
                listOf(base.copy(color = if (it.type == app.maket.model.FillType.SOLID) it.color else it.stops.firstOrNull()?.color ?: it.color, paint = it.takeIf { p -> p.type != app.maket.model.FillType.SOLID }, visible = true))
            } ?: emptyList()
            n.copy(fills = newFills, strokes = newStrokes)
        }
        Haptics.play(Haptic.CONFIRM)
    }

    /** Shows every hidden layer on the page. */
    fun showAllLayers() {
        val hidden = nodes.count { !it.visible }
        if (hidden == 0) { toast(tr("Nothing is hidden", "Скрытых слоёв нет")); return }
        commit(nodes.map { if (!it.visible) it.copy(visible = true) else it })
        toast(tr("Shown: $hidden", "Показано: $hidden"))
    }

    /** Unlocks every locked layer on the page. */
    fun unlockAllLayers() {
        val locked = nodes.count { it.locked }
        if (locked == 0) { toast(tr("Nothing is locked", "Заблокированных слоёв нет")); return }
        commit(nodes.map { if (it.locked) it.copy(locked = false) else it })
        toast(tr("Unlocked: $locked", "Разблокировано: $locked"))
    }

    fun setAutoLayout(enabled: Boolean) = atRest {
        updateSelected { n ->
            if (n.type != NodeType.FRAME) n
            else n.copy(layout = if (enabled) (n.layout ?: AutoLayout()).copy(direction = (n.layout?.direction?.takeIf { it != LayoutDirection.NONE } ?: LayoutDirection.VERTICAL)) else null)
        }
    }

    /** Adds auto layout: wraps non-frames into a new frame first. */
    fun addAutoLayout(): Unit = oneStep { layOut() }
    private fun layOut() {
        val sel = selectedNodes
        if (sel.size == 1 && sel[0].type == NodeType.FRAME) {
            setAutoLayout(true)
            return
        }
        if (sel.isEmpty()) return
        wrapInFrame()
        val fid = selection.firstOrNull() ?: return
        val horizontal = (selectionBounds?.width ?: 0f) > (selectionBounds?.height ?: 0f)
        updateNode(fid) {
            it.copy(
                name = tr("Auto layout", "Автолэйаут") + " ${countOf(NodeType.FRAME)}",
                fills = emptyList(),
                layout = AutoLayout(direction = if (horizontal) LayoutDirection.HORIZONTAL else LayoutDirection.VERTICAL),
            )
        }
    }

    /** Figma-style boolean operation. The bottom-most layer keeps its style; for Subtract it is the one cut. */
    fun booleanOp(op: app.maket.model.BoolOp) = atRest {
        val map = nodeMap
        val roots = map.topLevelOf(selection).mapNotNull { map[it] }
            .filter { it.type != NodeType.LINE && !(it.type == NodeType.PATH && !it.closed && it.segs.isEmpty()) && it.type != NodeType.GROUP }
        if (roots.size < 2) {
            toast(tr("Select two or more closed shapes", "Выберите две или больше замкнутых фигур"))
            Haptics.play(Haptic.REJECT)
            return
        }
        val ordered = nodes.filter { n -> roots.any { it.id == n.id } }
        fun world(n: Node): androidx.compose.ui.graphics.Path {
            val p = n.outline()
            if (n.rotation != 0f) {
                val c = n.center()
                val m = androidx.compose.ui.graphics.Matrix()
                m.translate(c.x, c.y)
                m.rotateZ(n.rotation)
                m.translate(-c.x, -c.y)
                p.transform(m)
            }
            return p
        }
        val operation = when (op) {
            app.maket.model.BoolOp.UNION -> androidx.compose.ui.graphics.PathOperation.Union
            app.maket.model.BoolOp.SUBTRACT -> androidx.compose.ui.graphics.PathOperation.Difference
            app.maket.model.BoolOp.INTERSECT -> androidx.compose.ui.graphics.PathOperation.Intersect
            app.maket.model.BoolOp.EXCLUDE -> androidx.compose.ui.graphics.PathOperation.Xor
        }
        var result = world(ordered.first())
        for (n in ordered.drop(1)) {
            val r = androidx.compose.ui.graphics.Path()
            r.op(result, world(n), operation)
            result = r
        }
        val b = result.getBounds()
        if (b.isEmpty || b.width <= 0f || b.height <= 0f) {
            toast(tr("The result is empty", "Результат пустой"))
            return
        }
        val segs = mutableListOf<app.maket.model.Seg>()
        val iter = result.pieces()
        while (iter.hasNext()) {
            val seg = iter.next()
            val q = seg.points
            fun lx(i: Int) = q[i] - b.left
            fun ly(i: Int) = q[i] - b.top
            when (seg.type) {
                androidx.compose.ui.graphics.PathSegment.Type.Move -> segs += app.maket.model.Seg(0, listOf(lx(0), ly(1)))
                androidx.compose.ui.graphics.PathSegment.Type.Line -> segs += app.maket.model.Seg(1, listOf(lx(2), ly(3)))
                androidx.compose.ui.graphics.PathSegment.Type.Quadratic -> segs += app.maket.model.Seg(2, listOf(lx(2), ly(3), lx(4), ly(5)))
                androidx.compose.ui.graphics.PathSegment.Type.Cubic -> segs += app.maket.model.Seg(3, listOf(lx(2), ly(3), lx(4), ly(5), lx(6), ly(7)))
                androidx.compose.ui.graphics.PathSegment.Type.Close -> segs += app.maket.model.Seg(4)
                else -> {}
            }
        }
        val base = ordered.first()
        val name = when (op) {
            app.maket.model.BoolOp.UNION -> tr("Union", "Объединение")
            app.maket.model.BoolOp.SUBTRACT -> tr("Subtract", "Вычитание")
            app.maket.model.BoolOp.INTERSECT -> tr("Intersect", "Пересечение")
            app.maket.model.BoolOp.EXCLUDE -> tr("Exclude", "Исключение")
        }
        val node = Node(
            id = newId(), type = NodeType.PATH, name = name, parentId = base.parentId,
            x = b.left, y = b.top, w = b.width, h = b.height,
            segs = segs, closed = true,
            evenOdd = result.fillType == androidx.compose.ui.graphics.PathFillType.EvenOdd,
            fills = base.fills.ifEmpty { listOf(Fill(0xFFD9D9D9)) }, strokes = base.strokes, shadow = base.shadow, effects = base.effects, opacity = base.opacity,
        )
        val ids = roots.map { it.id }.toSet()
        val topIdx = nodes.indexOfLast { it.id in ids }
        val list = nodes.toMutableList()
        list.add(topIdx + 1, node)
        commit(list.removeWithDescendants(ids))
        selection = setOf(node.id)
        Haptics.play(Haptic.CONFIRM)
    }

    /**
     * Imports SVG markup (a file or Figma's "Copy as SVG") as a frame with editable layers,
     * centred in view. Returns false when nothing usable was found.
     */
    /**
     * Puts imported layers on the page: a screen (an Android layout) next to the other screens; anything else into
     * the frame in the middle of the view (centred in it, never inside a component), or on the page there.
     * [slot] / [of]: the place in a row when several files come at once.
     */
    private fun placeImported(nodes0: List<Node>, w: Float, h: Float, asScreen: Boolean, slot: Int = 0, of: Int = 1, rowW: Float = w): List<Node> {
        val roots = nodes0.filter { it.parentId == null }.map { it.id }.toSet()
        val origin = nodes0.filter { it.id in roots }.let { r -> Offset(r.minOf { it.x }, r.minOf { it.y }) }
        val top = nodes.filter { it.parentId == null && it.type == NodeType.FRAME }
        val (x0, y0, parent) = if (asScreen && top.isNotEmpty()) {
            // A screen goes right of the others, top-aligned with the first one
            Triple(top.maxOf { it.x + it.w } + 100f, top.minOf { it.y }, null)
        } else {
            val c = toWorld(canvasCenter())
            val f = if (asScreen) null else frameAt(c, emptySet())
            val total = rowW
            val startX = (f?.let { it.x + it.w / 2f } ?: c.x) - total / 2f
            val y = (f?.let { it.y + it.h / 2f } ?: c.y) - h / 2f
            Triple(startX, y, f?.id)
        }
        val dx = pixel(x0 - origin.x) + slot * 0f
        val dy = pixel(y0 - origin.y)
        return nodes0.map { n -> n.copy(x = n.x + dx, y = n.y + dy, parentId = if (n.id in roots) parent else n.parentId) }
    }

    private fun finishImport(moved: List<Node>, zoom: Boolean, title: String, detail: String) {
        val roots = moved.filter { r -> moved.none { it.id == r.parentId } }
        selection = roots.map { it.id }.toSet()
        tool = Tool.SELECT
        if (zoom) zoomToSelection()
        Haptics.play(Haptic.CONFIRM)
        notice = Notice(title, detail)
    }

    fun importSvgText(svg: String, name: String): Boolean {
        val res = importSvg(svg, name.removeSuffix(".svg").removeSuffix(".SVG")) ?: run {
            toast(tr("Couldn’t read this SVG", "Не удалось прочитать SVG"))
            return false
        }
        val moved = placeImported(res.nodes, res.width, res.height, asScreen = false)
        checkpoint()
        if (res.images.isNotEmpty()) document = document.copy(images = document.images + res.images)
        commit((nodes + moved).normalized(), record = false)
        val root = moved.first { r -> moved.none { it.id == r.parentId } }
        // Bring it into view only when it doesn't fit; small icons keep the current zoom
        finishImport(moved, res.width * scale > canvasSize.width * 0.9f || res.height * scale > canvasSize.height * 0.9f,
            tr("SVG imported", "SVG импортирован"), tr("${moved.size - 1} layers · ${root.name}", "Слоёв: ${moved.size - 1} · ${root.name}"))
        return true
    }

    /** SVG, an Android vector drawable or an Android layout file: each lands as editable layers. */
    fun importMarkup(text: String, name: String): Boolean = when (xmlKind(text)) {
        XmlKind.SVG -> importSvgText(text, name)
        XmlKind.VECTOR -> vectorDrawableToSvg(text)?.let { importSvgText(it, name.removeSuffix(".xml")) } ?: run { toast(tr("Couldn’t read this vector", "Не удалось прочитать вектор")); false }
        XmlKind.LAYOUT -> importLayoutXml(text, name.removeSuffix(".xml"))
        XmlKind.UNKNOWN -> { toast(tr("This isn’t SVG or Android XML", "Это не SVG и не XML-разметка Android")); false }
    }

    /**
     * Several SVG / vector / layout files at once: icons and pictures in one row (24 between them, in the frame in
     * the middle of the view), layouts as screens beside the others — one undo step for all.
     */
    fun importMarkupFiles(files: List<Pair<String, ByteArray>>) {
        if (files.isEmpty()) return
        if (files.size == 1) { importMarkup(files[0].second.decodeToString(), files[0].first); return }
        val pieces = mutableListOf<Triple<List<Node>, Pair<Float, Float>, Boolean>>()
        var images = emptyMap<String, String>()
        var failed = 0
        for ((name, bytes) in files) {
            val text = bytes.decodeToString()
            val base = name.substringBeforeLast('.')
            when (xmlKind(text)) {
                XmlKind.SVG, XmlKind.VECTOR -> {
                    val svg = if (xmlKind(text) == XmlKind.VECTOR) vectorDrawableToSvg(text) else text
                    val r = svg?.let { importSvg(it, base) }
                    if (r == null) failed++ else { pieces += Triple(r.nodes, r.width to r.height, false); images = images + r.images }
                }
                XmlKind.LAYOUT -> importAndroidLayout(text, base)?.let { pieces += Triple(it.nodes, it.width to it.height, true) } ?: failed++
                XmlKind.UNKNOWN -> failed++
            }
        }
        if (pieces.isEmpty()) { toast(tr("None of these files could be read", "Ни один файл не удалось прочитать")); return }
        checkpoint()
        if (images.isNotEmpty()) document = document.copy(images = document.images + images)
        val gap = 24f
        val icons = pieces.filter { !it.third }
        val rowW = icons.sumOf { it.second.first.toDouble() }.toFloat() + gap * (icons.size - 1).coerceAtLeast(0)
        val rowH = icons.maxOfOrNull { it.second.second } ?: 0f
        var list = nodes
        var x = 0f
        val all = mutableListOf<Node>()
        for ((ns, wh, _) in icons) {
            // Lay the row out first (from 0), then place the whole row like one import
            val r0 = ns.filter { it.parentId == null }
            val ox = r0.minOf { it.x }; val oy = r0.minOf { it.y }
            all += ns.map { it.copy(x = it.x - ox + x, y = it.y - oy + (rowH - wh.second) / 2f) }
            x += wh.first + gap
        }
        val moved = if (all.isNotEmpty()) placeImported(all, rowW, rowH, asScreen = false, rowW = rowW) else emptyList()
        list = list + moved
        val screens = mutableListOf<Node>()
        for ((ns, wh, _) in pieces.filter { it.third }) {
            val placed = run {
                val top = (list).filter { it.parentId == null && it.type == NodeType.FRAME }
                val r0 = ns.filter { it.parentId == null }
                val ox = r0.minOf { it.x }; val oy = r0.minOf { it.y }
                val tx = if (top.isEmpty()) toWorld(canvasCenter()).x - wh.first / 2f else top.maxOf { it.x + it.w } + 100f
                val ty = if (top.isEmpty()) toWorld(canvasCenter()).y - wh.second / 2f else top.minOf { it.y }
                ns.map { it.copy(x = it.x - ox + pixel(tx), y = it.y - oy + pixel(ty)) }
            }
            list = list + placed
            screens += placed
        }
        commit(list.normalized(), record = false)
        finishImport(moved + screens, true, tr("${pieces.size} files imported", "Импортировано файлов: ${pieces.size}"),
            if (failed > 0) tr("$failed couldn’t be read", "Не прочитано: $failed") else tr("Each as its own layers", "Каждый — своими слоями"))
    }

    private fun importLayoutXml(xml: String, name: String): Boolean {
        val res = importAndroidLayout(xml, name) ?: run {
            toast(tr("Couldn’t read this layout", "Не удалось прочитать разметку"))
            return false
        }
        val moved = placeImported(res.nodes, res.width, res.height, asScreen = true)
        checkpoint()
        commit((nodes + moved).normalized(), record = false)
        finishImport(moved, true, tr("Layout imported", "Разметка импортирована"), tr("${moved.size - 1} layers · auto layout", "Слоёв: ${moved.size - 1} · автолэйаут"))
        return true
    }

    /** Set before picking a photo: it becomes this layer's fill instead of a new layer. */
    var imageFillTarget: String? = null
    /** Opens the photo picker (set by the screen). */
    var pickImage: (() -> Unit)? = null
    /** Asks for a video file; with a layer's id, the video goes into that layer (set by the screen). */
    var pickVideo: ((String?) -> Unit)? = null
    /** Plays videos right on the canvas while they are looked at in the panel. */
    var videos by mutableStateOf<VideoStage?>(null)

    /** Videos started on the canvas: they go on, whatever is picked or opened meanwhile, until they are stopped. */
    var playingVideos by mutableStateOf<Set<String>>(emptySet())

    /** Opens what should play on this page and closes the rest (each goes on later from where it was). */
    fun syncVideos() {
        val v = videos ?: return
        if (motion.on && !presenting) {
            // In Motion they are all open, and started and stopped by its time
            val l = motion.films()
            v.show(l.map { n -> n.copy(video = n.video?.copy(start = app.maket.model.VideoStart.TAP, resume = false)) }, { max(it.w, it.h) * scale })
            if (l.isNotEmpty()) VideoStage.playing = v
            return
        }
        val on = if (presenting) emptyList() else nodes.filter { it.video != null && it.id in playingVideos }
        v.show(on.map { n -> n.copy(visible = true, video = n.video?.copy(on = true, start = app.maket.model.VideoStart.SCREEN, end = app.maket.model.VideoEnd.LOOP, resume = true)) }, { max(it.w, it.h) * scale })
        if (on.isNotEmpty()) VideoStage.playing = v else if (VideoStage.playing === v) VideoStage.playing = null
    }

    /** Plays or pauses the video of layer [id] on the canvas. */
    fun previewVideo(id: String) {
        val v = videos ?: return
        val n = nodeMap[id] ?: return
        if (v.isOpen(id)) { v.toggle(id); return }
        if (n.video != null && !app.maket.data.VideoStore.has(n.video.file)) { toast(tr("This video isn’t on this device", "Этого видео нет на устройстве")); return }
        playingVideos = playingVideos + id
        syncVideos()
    }

    /** Changes the settings of the picked videos. */
    fun setVideo(key: String? = null, f: (app.maket.model.VideoClip) -> app.maket.model.VideoClip) {
        if (key != null) updateSelected(key) { n -> n.video?.let { n.copy(video = f(it)) } ?: n } else updateSelected { n -> n.video?.let { n.copy(video = f(it)) } ?: n }
        // What is playing on the canvas follows at once
        if (playingVideos.isNotEmpty()) syncVideos()
    }

    /** A video just copied into the app: a new layer in the middle of the view, or a new video for layer [into]. */
    fun insertVideo(file: String, info: app.maket.platform.VideoInfo, name: String, into: String? = null) {
        val imgId = newId()
        val clip = app.maket.model.VideoClip(file, info.length, info.width, info.height, info.sound)
        checkpoint()
        document = document.copy(images = document.images + (imgId to Base64.Default.encode(info.poster)))
        val old = into?.let { nodeMap[it] }
        if (old != null) {
            val v = old.video?.copy(file = clip.file, length = clip.length, width = clip.width, height = clip.height, sound = clip.sound, from = 0f, to = 0f) ?: clip
            commit(nodes.map { if (it.id == old.id) it.copy(imageId = imgId, video = v) else it }, record = false)
            if (playingVideos.isNotEmpty()) syncVideos()
            toast(tr("Video replaced", "Видео заменено"))
            return
        }
        val center = toWorld(canvasCenter())
        val k = min(1f, min(canvasSize.width / scale * 0.6f / info.width, canvasSize.height / scale * 0.6f / info.height))
        val w = (info.width * k).roundToInt().toFloat().coerceAtLeast(1f)
        val h = (info.height * k).roundToInt().toFloat().coerceAtLeast(1f)
        val node = Node(
            id = newId(), type = NodeType.IMAGE, name = name.ifBlank { tr("Video", "Видео") }, parentId = frameAt(center, emptySet())?.id,
            x = pixel(center.x - w / 2f), y = pixel(center.y - h / 2f), w = w, h = h, imageId = imgId, video = clip,
        )
        commit(nodes + node, record = false)
        selection = setOf(node.id)
        tool = Tool.SELECT
        Haptics.play(Haptic.CONFIRM)
        notice = Notice(tr("Video added", "Видео добавлено"), "${info.width} × ${info.height} px · ${clock(info.length)}")
    }

    /** Layers a photo can fill, like Figma's image fill. */
    fun canTakeImageFill(n: Node) = n.libKey == null &&
        (n.type in setOf(NodeType.RECT, NodeType.ELLIPSE, NodeType.POLYGON, NodeType.STAR, NodeType.FRAME) || (n.type == NodeType.PATH && n.closed))

    /** A vector picked to be swapped for an icon (any vector, not only "Icon / …" layers). */
    var iconSwapTarget by mutableStateOf<String?>(null)
    /** The icon layer the icon sheet is open for (Replace icon). */
    var iconSheetFor by mutableStateOf<String?>(null)
    /** The colour variables sheet is open. */
    var varsSheet by mutableStateOf(false)

    /** The image layer a picked picture goes into (Replace image). */
    var imageReplaceTarget: String? = null

    /** Picks a picture to replace the one in image layer [id]. */
    fun requestReplaceImage(id: String) {
        imageReplaceTarget = id
        imageFillTarget = null
        pickImage?.invoke()
    }

    /** The picture in image layer [id] becomes [bytes]: the layer keeps its size, place, crop mode and adjustments. */
    fun replaceImage(id: String, bytes: ByteArray) = atRest {
        val n = nodeMap[id] ?: return
        val bmp = decodeImage(bytes)
        if (bmp == null) {
            toast(tr("Couldn’t open this image", "Не удалось открыть изображение"))
            return
        }
        val imgId = newId()
        checkpoint()
        document = document.copy(images = document.images + (imgId to Base64.Default.encode(bytes)))
        // Crop mode: the new picture covers the layer from its middle (its own proportions)
        val nn = if (n.imageScale == app.maket.model.ImageScale.CROP) {
            val k = kotlin.math.max(n.w / bmp.width, n.h / bmp.height)
            val iw = bmp.width * k
            val ih = bmp.height * k
            n.copy(imageId = imgId, imgX = (n.w - iw) / 2f, imgY = (n.h - ih) / 2f, imgW = iw, imgH = ih)
        } else n.copy(imageId = imgId)
        commit(nodes.map { if (it.id == id) nn else it }, record = false)
        Haptics.play(Haptic.CONFIRM)
        toast(tr("Image replaced", "Изображение заменено"))
    }

    /** Picks a photo and puts it inside [id] as its fill. */
    fun requestImageFill(id: String) {
        imageFillTarget = id
        pickImage?.invoke()
    }

    /** Figma's image fill: the photo becomes the layer's paint (its top fill), covering it and cut to its shape. */
    fun fillWithImage(targetId: String, bytes: ByteArray): Boolean = atRest {
        val t = nodeMap[targetId] ?: return false
        if (decodeImage(bytes) == null) {
            toast(tr("Couldn’t open this image", "Не удалось открыть изображение"))
            return true
        }
        val imgId = newId()
        checkpoint()
        document = document.copy(images = document.images + (imgId to Base64.Default.encode(bytes)))
        val fill = app.maket.model.Fill(type = FillType.IMAGE, imageId = imgId)
        val fills = if (t.fills.isEmpty()) listOf(fill) else t.fills.dropLast(1) + fill
        commit(nodes.map { if (it.id == t.id) it.copy(fills = fills) else it }, record = false)
        selection = setOf(t.id)
        tool = Tool.SELECT
        Haptics.play(Haptic.CONFIRM)
        toast(tr("Photo set as the fill", "Фото стало заливкой"))
        return true
    }

    fun insertImage(bytes: ByteArray) {
        imageReplaceTarget?.let { t -> imageReplaceTarget = null; replaceImage(t, bytes); return }
        // A photo picked for a layer's fill, or dropped while one shape is selected, fills it
        val target = imageFillTarget ?: selectedNodes.singleOrNull()?.takeIf { it.type != NodeType.FRAME && canTakeImageFill(it) }?.id
        imageFillTarget = null
        if (target != null && fillWithImage(target, bytes)) return
        val bmp = decodeImage(bytes)
        if (bmp == null) {
            toast(tr("Couldn’t open this image", "Не удалось открыть изображение"))
            return
        }
        val imgId = newId()
        val center = toWorld(canvasCenter())
        val maxW = canvasSize.width / scale * 0.6f
        val maxH = canvasSize.height / scale * 0.6f
        val k = min(1f, min(maxW / bmp.width, maxH / bmp.height))
        val w = (bmp.width * k).roundToInt().toFloat().coerceAtLeast(1f)
        val h = (bmp.height * k).roundToInt().toFloat().coerceAtLeast(1f)
        val parent = frameAt(center, emptySet())
        val node = Node(
            id = newId(),
            type = NodeType.IMAGE,
            name = tr("Image", "Изображение") + " ${countOf(NodeType.IMAGE) + 1}",
            parentId = parent?.id,
            x = pixel(center.x - w / 2f),
            y = pixel(center.y - h / 2f),
            w = w,
            h = h,
            imageId = imgId,
        )
        checkpoint()
        document = document.copy(images = document.images + (imgId to Base64.Default.encode(bytes)))
        commit(nodes + node, record = false)
        selection = setOf(node.id)
        tool = Tool.SELECT
        notice = Notice(tr("Image added", "Изображение добавлено"), "${bmp.width} × ${bmp.height} px")
    }

    /**
     * Several pictures at once, like Figma: laid out in a tidy grid (a row for a few) with 24 between them, each
     * scaled to a common height, centred in the view — in the frame there if there is one. One undo step.
     */
    fun insertImages(all: List<ByteArray>) {
        val decoded = all.mapNotNull { b -> decodeImage(b)?.let { b to it } }
        if (decoded.isEmpty()) { toast(tr("Couldn’t open these images", "Не удалось открыть изображения")); return }
        val cols = kotlin.math.ceil(kotlin.math.sqrt(decoded.size.toDouble()) * 1.4).toInt().coerceIn(1, decoded.size)
        val rows = (decoded.size + cols - 1) / cols
        val gap = 24f
        val cellH = min(canvasSize.height / scale * 0.7f / rows, 480f).coerceAtLeast(40f)
        val sized = decoded.map { (b, bmp) -> Triple(b, bmp, (bmp.width.toFloat() / bmp.height.coerceAtLeast(1) * cellH).roundToInt().toFloat().coerceAtLeast(1f)) }
        val rowWidths = sized.chunked(cols).map { r -> r.sumOf { it.third.toDouble() }.toFloat() + gap * (r.size - 1) }
        val totalW = rowWidths.max()
        val totalH = rows * cellH + gap * (rows - 1)
        val center = toWorld(canvasCenter())
        val parent = frameAt(center, emptySet())
        var images = document.images
        val added = mutableListOf<Node>()
        var y = pixel(center.y - totalH / 2f)
        sized.chunked(cols).forEachIndexed { ri, r ->
            var x = pixel(center.x - totalW / 2f + (totalW - rowWidths[ri]) / 2f)
            for ((b, _, w) in r) {
                val imgId = newId()
                images = images + (imgId to Base64.Default.encode(b))
                added += Node(
                    id = newId(), type = NodeType.IMAGE, name = tr("Image", "Изображение") + " ${countOf(NodeType.IMAGE) + added.size + 1}",
                    parentId = parent?.id, x = x, y = y, w = w, h = cellH.roundToInt().toFloat(), imageId = imgId,
                )
                x += w + gap
            }
            y += cellH + gap
        }
        checkpoint()
        document = document.copy(images = images)
        commit(nodes + added, record = false)
        selection = added.map { it.id }.toSet()
        tool = Tool.SELECT
        if (totalW * scale > canvasSize.width * 0.95f || totalH * scale > canvasSize.height * 0.95f) zoomToSelection()
        Haptics.play(Haptic.CONFIRM)
        notice = Notice(tr("${added.size} images added", "Добавлено изображений: ${added.size}"), tr("In a grid, 24 apart", "Сеткой, через 24"))
    }

    fun insertPresetFrame(w: Float, h: Float, name: String) {
        val existing = nodes.filter { it.parentId == null }
        val b = unionBounds(existing)
        val x = if (b == null) 0f else b.right + 80f
        val y = b?.top ?: 0f
        val f = newNode(Tool.FRAME, x, y, w, h, null).copy(name = name)
        commit(nodes + f)
        selection = setOf(f.id)
        zoomToRect(f.bounds())
    }

    /** Inspector geometry edits. For several nodes the selection box is moved / scaled. */
    fun setGeometry(x: Float? = null, y: Float? = null, w: Float? = null, h: Float? = null) {
        val map = nodeMap
        val roots = map.topLevelOf(selection)
        val sel = roots.mapNotNull { map[it] }
        if (sel.isEmpty()) return
        val single = sel.singleOrNull()
        var list = nodes
        if (single != null && single.type != NodeType.GROUP) {
            if (x != null || y != null) {
                list = list.translateSubtrees(listOf(single.id), (x ?: single.x) - single.x, (y ?: single.y) - single.y)
            }
            if ((w != null || h != null) && single.libKey != null && single.type == NodeType.FRAME) {
                // A component typed another size is drawn for it, like one pulled by its handles
                val at = list.first { it.id == single.id }
                var nw = max(1f, w ?: at.w)
                var nh = max(1f, h ?: at.h)
                if (growsEvenly(single.libKey, single.libProps)) { if (w != null) nh = at.h * nw / at.w else nw = at.w * nh / at.h }
                val c = at.center()
                val box = if (at.rotation == 0f) Rect(at.x, at.y, at.x + nw, at.y + nh) else Rect(c.x - nw / 2f, c.y - nh / 2f, c.x + nw / 2f, c.y + nh / 2f)
                list = list.stretchComponent(at, box, ::fitTexts)
            } else if (w != null || h != null) {
                val nw = max(if (single.type == NodeType.LINE || single.type == NodeType.PATH) 0f else 1f, w ?: single.w)
                val nh = max(if (single.type == NodeType.LINE || single.type == NodeType.PATH) 0f else 1f, h ?: single.h)
                list = list.map {
                    if (it.id != single.id) it
                    else {
                        val cur = it
                        var nn = cur.withSize(nw, nh)
                        if (cur.type == NodeType.TEXT && w != null) nn = nn.copy(autoWidth = false)
                        nn
                    }
                }
                val before = nodes.first { it.id == single.id }
                val after = list.first { it.id == single.id }
                if (single.type == NodeType.FRAME && single.rotation == 0f && single.libKey == null) list = list.applyConstraints(before.copy(x = after.x, y = after.y), after)
                // Inside a frame, the layer grows from where it is pinned (Figma): centre → from its centre, right /
                // bottom → toward the left / top
                if (single.parentId != null && single.rotation == 0f) {
                    val dw = after.w - before.w
                    val dh = after.h - before.h
                    val ax = when (single.constraintH) { 3 -> -dw / 2f; 1 -> -dw; else -> 0f }
                    val ay = when (single.constraintV) { 3 -> -dh / 2f; 1 -> -dh; else -> 0f }
                    if (ax != 0f || ay != 0f) list = list.translateSubtrees(listOf(single.id), pixel(ax), pixel(ay))
                }
            }
        } else {
            val b = unionBounds(sel) ?: return
            if (x != null || y != null) list = list.translateSubtrees(roots, (x ?: b.left) - b.left, (y ?: b.top) - b.top)
            if (w != null || h != null) {
                val nb = Rect(b.left, b.top, b.left + max(1f, w ?: b.width), b.top + max(1f, h ?: b.height))
                val all = mutableSetOf<String>()
                roots.forEach { all += it; all += nodes.descendantIds(it) }
                list = list.map { if (it.id in all && it.type != NodeType.GROUP) it.scaledInto(b, nb) else it }
            }
        }
        commitCoalesced("geometry", list)
    }

    fun setRotation(deg: Float) {
        val map = nodeMap
        val roots = map.topLevelOf(selection)
        val sel = roots.mapNotNull { map[it] }
        val single = sel.singleOrNull()?.takeIf { it.type != NodeType.GROUP } ?: return
        val delta = normalizeAngle(deg) - single.rotation
        val pivot = if (motion.on) single.turnsAround() else single.center()
        val all = nodes.descendantIds(single.id) + single.id
        commitCoalesced("rotation", nodes.map { n ->
            if (n.id !in all || n.type == NodeType.GROUP) n
            else {
                val nc = rotatePoint(n.center(), pivot, delta)
                n.copy(x = nc.x - n.w / 2f, y = nc.y - n.h / 2f, rotation = normalizeAngle(n.rotation + delta))
            }
        })
    }

    /** Layers panel drag & drop: puts [id] directly above/below [targetId] (z-order), in the target's parent. */
    fun moveLayer(id: String, targetId: String, above: Boolean) = atRest {
        if (id == targetId) return
        val target = nodeMap[targetId] ?: return
        if (targetId in nodes.descendantIds(id)) return
        val m = nodes.toMutableList()
        val node = m.firstOrNull { it.id == id } ?: return
        m.removeAll { it.id == id }
        val tIdx = m.indexOfFirst { it.id == targetId }
        if (tIdx < 0) return
        m.add(if (above) tIdx + 1 else tIdx, node.copy(parentId = target.parentId))
        commit(m)
    }

    /** Moves a layer into a container (as its top-most child). */
    fun moveIntoContainer(id: String, containerId: String) = moveIntoContainer(listOf(id), containerId)

    /** Moves layers into a container, on top of what's in it, keeping their order (one undo step). */
    fun moveIntoContainer(ids: List<String>, containerId: String) {
        val ok = ids.filter { it != containerId && containerId !in nodes.descendantIds(it) && nodeMap[it] != null }
        if (ok.isEmpty()) return
        val order = nodes.filter { it.id in ok }
        commit(nodes.filterNot { it.id in ok } + order.map { it.copy(parentId = containerId) })
    }

    /** Moves layers next to [targetId] (above = in front of it), keeping their order (one undo step). */
    fun moveLayers(ids: List<String>, targetId: String, above: Boolean) = atRest {
        val target = nodeMap[targetId] ?: return
        val ok = ids.filter { it != targetId && targetId !in nodes.descendantIds(it) && nodeMap[it] != null }
        if (ok.isEmpty()) return
        val order = nodes.filter { it.id in ok }
        val m = nodes.filterNot { it.id in ok }.toMutableList()
        val tIdx = m.indexOfFirst { it.id == targetId }
        if (tIdx < 0) return
        m.addAll(if (above) tIdx + 1 else tIdx, order.map { it.copy(parentId = target.parentId) })
        commit(m)
    }

    // ------------------------------------------------------------------ pages

    fun selectPage(id: String) {
        if (id == pageId) return
        finishTextEditing()
        pageId = id
        selection = emptySet()
        zoomToFit()
    }

    fun addPage() {
        checkpoint()
        val p = Page(id = newId(), name = tr("Page", "Страница") + " ${document.pages.size + 1}")
        document = document.copy(pages = document.pages + p, updatedAt = nowMillis())
        selectPage(p.id)
    }

    fun renamePage(id: String, name: String) {
        if (name.isBlank()) return
        checkpoint()
        document = document.copy(pages = document.pages.map { if (it.id == id) it.copy(name = name.trim()) else it }, updatedAt = nowMillis())
    }

    /** Figma's "Move to page": the picked layers go to page [id], keeping their place on the canvas. */
    fun moveToPage(id: String) = atRest {
        val target = document.pages.firstOrNull { it.id == id } ?: return
        if (id == pageId) return
        val roots = nodeMap.topLevelOf(selection).toSet()
        if (roots.isEmpty()) return
        checkpoint()
        val gone = roots.toMutableSet()
        var grew = true
        while (grew) { grew = false; for (n in nodes) if (n.parentId != null && n.parentId in gone && gone.add(n.id)) grew = true }
        val moving = nodes.filter { it.id in gone }.map { if (it.id in roots) it.copy(parentId = null) else it }
        val from = pageId
        // (a variation of this page has these very layers already: there they come as new ones)
        val there = target.nodes.mapTo(HashSet()) { it.id }
        val new = if (moving.any { it.id in there }) moving.associate { it.id to newId() } else emptyMap()
        val coming = if (new.isEmpty()) moving else moving.map { n -> n.copy(id = new.getValue(n.id), parentId = n.parentId?.let { new[it] ?: it }, mockOf = n.mockOf?.let { new[it] ?: it }, liveOf = n.liveOf?.let { new[it] ?: it }) }
        document = document.copy(
            pages = document.pages.map { p ->
                when (p.id) {
                    from -> p.copy(nodes = p.nodes.filter { it.id !in gone }.normalizeGroups())
                    id -> p.copy(nodes = p.nodes + coming)
                    else -> p
                }
            },
            updatedAt = nowMillis(),
        )
        selection = emptySet()
        toast(tr("Moved to “${target.name}”", "Перенесено на «${target.name}»"))
    }

    fun duplicatePage(id: String) {
        val src = document.pages.firstOrNull { it.id == id } ?: return
        checkpoint()
        val roots = src.nodes.filter { it.parentId == null }.map { it.id }
        val (copies, _) = src.nodes.copySubtrees(roots)
        val p = Page(id = newId(), name = src.name + tr(" copy", " (копия)"), nodes = copies, background = src.background)
        val idx = document.pages.indexOfFirst { it.id == id }
        val pages = document.pages.toMutableList().apply { add(idx + 1, p) }
        document = document.copy(pages = pages, updatedAt = nowMillis())
        selectPage(p.id)
    }

    fun deletePage(id: String) {
        if (document.pages.size <= 1) {
            toast(tr("A file needs at least one page", "Нельзя удалить единственную страницу"))
            return
        }
        checkpoint()
        // A main page's variations stay together: the first of them becomes the main page of the rest
        val pages = document.pages.withoutPage(id)
        document = document.copy(pages = pages, updatedAt = nowMillis())
        if (pageId == id) {
            pageId = pages.first().id
            selection = emptySet()
            zoomToFit()
        }
    }

    fun renameDocument(name: String) {
        if (name.isBlank()) return
        document = document.copy(name = name.trim(), updatedAt = nowMillis())
    }

    // ------------------------------------------------------------------ helpers

    /** The page's screens: top-level frames. A library component lying on the canvas (a loading
     *  indicator, a navigation bar) is a frame too, but it's a part, not a screen. */
    fun topFrames(): List<Node> = nodes.filter { it.parentId == null && it.type == NodeType.FRAME && it.visible && it.libKey == null }
}

/** 75 → "1:15". */
fun clock(seconds: Float): String { val s = seconds.coerceAtLeast(0f).toInt(); return "${s / 60}:${(s % 60).toString().padStart(2, '0')}" }

fun fmt(v: Float): String {
    val r = (v * 100).roundToInt() / 100f
    return if (r == r.toInt().toFloat()) r.toInt().toString() else {
        val s = r.toString()
        if (s.contains('.')) s.trimEnd('0').trimEnd('.') else s
    }
}
