// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.model

import app.maket.ui.tr
import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
enum class NodeType { FRAME, GROUP, RECT, ELLIPSE, POLYGON, STAR, LINE, TEXT, PATH, IMAGE }

@Serializable
enum class LayoutDirection { NONE, HORIZONTAL, VERTICAL }

@Serializable
enum class LayoutAlign { START, CENTER, END }

@Serializable
enum class TextAlignment { LEFT, CENTER, RIGHT }

@Serializable
enum class FontKind { SANS, SERIF, MONO, CURSIVE, ROBOTO }

@Serializable
enum class FillType {
    SOLID, LINEAR, RADIAL, ANGULAR, IMAGE,
    /** Shaped gradient: colour rings in the shape of a star / polygon (4 points, 0.71 inner = Figma's diamond). */
    STAR,
}

@Serializable
data class GradientStop(val pos: Float, val color: Long)

/** ARGB color packed into a Long so it serializes cleanly. Gradients use [stops] and [angle] (degrees, 90 = top → bottom). */
@Serializable
data class Fill(
    val color: Long = 0xFFD9D9D9,
    val visible: Boolean = true,
    val type: FillType = FillType.SOLID,
    val stops: List<GradientStop> = emptyList(),
    val angle: Float = 90f,
    /** Gradient handles in the layer's box, normalised 0..1 (start/center and end/edge). Null = derived from [angle]. */
    val from: Pt? = null,
    val to: Pt? = null,
    /** Bound to a colour variable (Figma): [color] follows its value in the layer's mode. */
    val varId: String? = null,
    /** Image fill (Figma): the picture, and how it covers the layer — 0 fill (cover), 1 fit, 2 stretch, 3 tile. */
    val imageId: String? = null,
    val imageMode: Int = 0,
    /** Shaped (star) gradient: points, inner radius (1 = polygon), how round its tips are (0..1). */
    val points: Int = 5,
    val inner: Float = 0.5f,
    val roundness: Float = 0f,
    /** The whole paint's own opacity, 0..1 (gradients and photos; a solid colour has its alpha). */
    val opacity: Float = 1f,
    /** Image fill: its colour adjustments, quarter turns clockwise, and the tile's scale. */
    val adjust: ImageAdjust? = null,
    val turn: Int = 0,
    val tile: Float = 1f,
    /**
     * Image fill: where the whole picture lies when it is cropped by hand (Figma's "Crop"), as a matrix from the picture's square to the
     * layer's, both 1 × 1: x = 0·u + 1·v + 2, y = 3·u + 4·v + 5. Empty: as [imageMode] says.
     */
    val place: List<Float> = emptyList(),
    /** Radial and angular gradients: how far they reach across, as a share of how far they reach along the handles (1 = a circle). */
    val across: Float = 1f,
)

/** A photo's colour adjustments, each -100..100 (0 = untouched; sharpness 0..100, hue in degrees -180..180). */
@Serializable
data class ImageAdjust(
    val exposure: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val vibrance: Float = 0f,
    val hue: Float = 0f,
    val sharpness: Float = 0f,
) {
    val isZero: Boolean get() = this == None
    companion object { val None = ImageAdjust() }
}

@Serializable
enum class ImageScale { FILL, FIT, STRETCH, CROP, TILE }

@Serializable
data class StrokeStyle(
    val color: Long = 0xFF1D1B20,
    val width: Float = 1f,
    val visible: Boolean = true,
    /** 0 = center, 1 = inside, 2 = outside. */
    val align: Int = 0,
    /** Dash and gap lengths; 0 = solid line. */
    val dash: Float = 0f,
    val gap: Float = 0f,
    /** Round ends and joins (legacy; [join] / [cap] win when set). */
    val round: Boolean = false,
    /** Gradient paint for the stroke; null or SOLID = [color]. */
    val paint: Fill? = null,
    /** Bound to a colour variable (Figma). */
    val varId: String? = null,
    /** -1 = from [round]; 0 miter, 1 round, 2 bevel. */
    val join: Int = -1,
    /** -1 = from [round]; 0 none, 1 round, 2 square. */
    val cap: Int = -1,
    /** Frames and rectangles: a width for each side (top, right, bottom, left) where they differ; [width] is the widest. Empty: the same all around. */
    val sides: List<Float> = emptyList(),
) {
    /** The same line, [k] times as thick. */
    fun scaled(k: Float): StrokeStyle = copy(width = width * k, dash = dash * k, gap = gap * k, sides = sides.map { it * k })
}

@Serializable
enum class EffectType {
    DROP_SHADOW, INNER_SHADOW, LAYER_BLUR, BACKGROUND_BLUR, NOISE, GLASS,
    /** Recolours the layer (a photo too): one colour or a gradient from [Effect.color] to [Effect.color2]. */
    TINT,
    /** Directional light: lit from [Effect.angle], shaded on the far side. */
    LIGHT,
    /** Photo-style filters (vignette, brighten, warm, matte, gloss, scanlines, duotone, vintage…) chosen by [Effect.mode]. */
    FILTER,
}

/** One entry of a layer's effect stack (Figma-style). Blur-only types use [blur] as the radius. */
@Serializable
data class Effect(
    val type: EffectType = EffectType.DROP_SHADOW,
    val visible: Boolean = true,
    val color: Long = 0x40000000,
    val x: Float = 0f,
    val y: Float = 4f,
    val blur: Float = 12f,
    val spread: Float = 0f,
    /** Noise: grain size in px and how much of the area is covered (0..1). */
    val size: Float = 1f,
    val density: Float = 0.5f,
    /** Which ready-made look added this effect, so looks can be stacked and taken off one by one. */
    val preset: String? = null,
    /** Glass (Figma's settings): light angle in degrees (0 = from the top, -45 = top left) and intensity 0..100. */
    val angle: Float = -45f,
    val light: Float = 80f,
    /** Glass: how strongly the edges bend what is behind (0..100). */
    val refraction: Float = 80f,
    /** Glass: thickness of the bent rim, in px. */
    val depth: Float = 20f,
    /** Glass: rainbow split at the edges (0..100). Frost is [blur]. */
    val dispersion: Float = 50f,
    /** Glass: how far the bend reaches toward the middle (0..100). */
    val splay: Float = 0f,
    /** Glass: strength of the bright line on the rim (0..200 %), its width (0.25..8 px) and the soft glow inside (0..200 %). */
    val highlight: Float = 100f,
    /** Tint: gradient end colour (fully transparent = one colour); light: shade colour. */
    val color2: Long = 0x00000000,
    /** Tint: 0 recolour (keeps light and shade), 1 multiply, 2 overlay, 3 solid. Light: 0 soft, 1 hard, 2 glow. */
    val mode: Int = 0,
    val rimWidth: Float = 1f,
    val glow: Float = 100f,
    /**
     * Blur of the layer or of what is behind it: progressive (Figma / iOS) — no blur at [progStart] (0..100 % of the layer), full at [progEnd].
     * [progDir]: where the full blur is — 0 top, 1 bottom, 2 left, 3 right.
     */
    val progressive: Boolean = false,
    val progStart: Float = 100f,
    val progEnd: Float = 0f,
    val progDir: Int = 0,
    /** A shadow that isn't seen through the layer (Figma hides it behind translucent ones unless told otherwise). */
    val cut: Boolean = false,
    /** A shadow of what the layer shows, its content or its lines, and not of its box. */
    val shape: Boolean = false,
)

/** True for effects that look through the layer at what is painted behind it. */
fun Effect.seesBackdrop(): Boolean = visible && (type == EffectType.BACKGROUND_BLUR || type == EffectType.GLASS)

@Serializable
enum class LayerBlend {
    NORMAL, DARKEN, MULTIPLY, COLOR_BURN, LIGHTEN, SCREEN, COLOR_DODGE, OVERLAY,
    SOFT_LIGHT, HARD_LIGHT, DIFFERENCE, EXCLUSION, HUE, SATURATION, COLOR, LUMINOSITY,
}

@Serializable
data class VarMode(val id: String, val name: String)

/** A colour variable: one value per mode. */
@Serializable
data class ColorVar(val id: String, val name: String, val values: Map<String, Long>)

/**
 * Bound fills and strokes take their variable's value in each layer's mode (the nearest frame with a mode, else the
 * first mode). The same list when nothing changes.
 */
fun List<Node>.withVariables(modes: List<VarMode>, vars: List<ColorVar>): List<Node> {
    if (vars.isEmpty() || modes.isEmpty()) return this
    val byId = vars.associateBy { it.id }
    val first = modes.first().id
    val all = associateBy { it.id }
    val modeOf = HashMap<String, String>()
    fun mode(n: Node): String {
        modeOf[n.id]?.let { return it }
        val m = n.varMode ?: n.parentId?.let { all[it] }?.let { mode(it) } ?: first
        modeOf[n.id] = m
        return m
    }
    fun value(id: String?, n: Node): Long? {
        val v = byId[id ?: return null] ?: return null
        return v.values[mode(n)] ?: v.values[first]
    }
    var changed = false
    val out = map { n ->
        if (n.fills.none { it.varId != null } && n.strokes.none { it.varId != null }) return@map n
        val fills = n.fills.map { f -> value(f.varId, n)?.takeIf { it != f.color }?.let { f.copy(color = it) } ?: f }
        val strokes = n.strokes.map { s -> value(s.varId, n)?.takeIf { it != s.color }?.let { s.copy(color = it) } ?: s }
        if (fills != n.fills || strokes != n.strokes) { changed = true; n.copy(fills = fills, strokes = strokes) } else n
    }
    return if (changed) out else this
}

/** The least and the most an auto layout makes of a layer's sides; null = no such limit. */
@Serializable
data class SizeLimits(val minW: Float? = null, val maxW: Float? = null, val minH: Float? = null, val maxH: Float? = null) {
    val isNone: Boolean get() = minW == null && maxW == null && minH == null && maxH == null
    fun w(v: Float): Float = v.coerceAtMost(maxW ?: v).coerceAtLeast(minW ?: 0f)
    fun h(v: Float): Float = v.coerceAtMost(maxH ?: v).coerceAtLeast(minH ?: 0f)
}

/** A stretch of a text ([start] until [end]) that looks different from the rest of it (Figma's mixed text); null = as the layer. */
@Serializable
data class TextSpan(
    val start: Int, val end: Int,
    val weight: Int? = null, val italic: Boolean? = null, val color: Long? = null, val size: Float? = null,
    /** As [Node.textDecoration]. */
    val decoration: Int? = null, val family: String? = null, val font: FontKind? = null, val spacing: Float? = null,
) {
    val isPlain: Boolean get() = weight == null && italic == null && color == null && size == null && decoration == null && family == null && font == null && spacing == null
}

/** The stretches of [old] text carried over to [new]: what was typed takes the look of what it was typed into. */
fun List<TextSpan>.after(old: String, new: String): List<TextSpan> {
    if (isEmpty() || old == new) return this
    val most = minOf(old.length, new.length)
    var head = 0; while (head < most && old[head] == new[head]) head++
    var tail = 0; while (tail < most - head && old[old.length - 1 - tail] == new[new.length - 1 - tail]) tail++
    val d = new.length - old.length
    // Typed between two stretches, letters look like those before them; what was replaced lets the ends of a stretch close in on it
    val typed = d > 0 && head > 0 && head + tail == old.length
    fun at(i: Int, end: Boolean): Int = when { i < head || i == head && !typed && !(end && d > 0 && head > 0) -> i; i >= old.length - tail -> i + d; else -> if (end) new.length - tail else head }
    return mapNotNull { s -> s.copy(start = at(s.start, false), end = at(s.end, true)).takeIf { it.end > it.start } }
}

@Serializable
enum class CompPropType { TEXT, BOOLEAN, SWAP }

/** A property of a component (Figma): a name and what it changes. */
@Serializable
data class CompProp(val id: String, val name: String, val type: CompPropType)

/** A selection saved to the file's own component library (coordinates relative to its top-left). */
@Serializable
data class SavedComponent(
    val id: String,
    val name: String,
    val nodes: List<Node>,
    val w: Float,
    val h: Float,
)

@Serializable
data class SavedStyle(val id: String, val name: String, val look: Node)

@Serializable
data class Shadow(
    val color: Long = 0x40000000,
    val x: Float = 0f,
    val y: Float = 4f,
    val blur: Float = 12f,
    val visible: Boolean = true,
)

@Serializable
data class AutoLayout(
    val direction: LayoutDirection = LayoutDirection.VERTICAL,
    val gap: Float = 8f,
    val paddingH: Float = 16f,
    val paddingV: Float = 16f,
    val align: LayoutAlign = LayoutAlign.START,
    val hug: Boolean = true,
    /** Where the children sit along the main axis when the frame is larger than they are (Figma's packed alignment). */
    val justify: LayoutAlign = LayoutAlign.START,
    /** Figma's "Auto" spacing: children spread over the frame, the space between them shared out (gap unused). */
    val spaceBetween: Boolean = false,
    /** Hug the content in width / height separately (null: as [hug]); Figma's "Hug" vs "Fixed" per axis. */
    val hugW: Boolean? = null,
    val hugH: Boolean? = null,
    /** Right and bottom padding when they differ from [paddingH] (then the left one) and [paddingV] (the top one). */
    val paddingR: Float? = null,
    val paddingB: Float? = null,
    /** A row that goes on in the next line when it is full (Figma's "Wrap"), [crossGap] between the lines (null: as [gap]). */
    val wrap: Boolean = false,
    val crossGap: Float? = null,
) {
    /** Left and right together, top and bottom together. */
    val padX: Float get() = paddingH + (paddingR ?: paddingH)
    val padY: Float get() = paddingV + (paddingB ?: paddingV)
    val wraps: Boolean get() = wrap && direction == LayoutDirection.HORIZONTAL && !hugsW
    val hugsW: Boolean get() = hugW ?: hug
    val hugsH: Boolean get() = hugH ?: hug
}

@Serializable
data class Pt(
    val x: Float,
    val y: Float,
    /** Bezier handles, relative to the point: incoming (ix, iy) and outgoing (ox, oy). */
    val ix: Float = 0f,
    val iy: Float = 0f,
    val ox: Float = 0f,
    val oy: Float = 0f,
    /** 0 = corner, 1 = mirrored smooth, 2 = independent handles. */
    val m: Int = 0,
    /** Corner radius for this point; negative = use the layer's radius. */
    val r: Float = -1f,
) {
    val hasHandles: Boolean get() = ix != 0f || iy != 0f || ox != 0f || oy != 0f
    fun scaled(sx: Float, sy: Float) = copy(x = x * sx, y = y * sy, ix = ix * sx, iy = iy * sy, ox = ox * sx, oy = oy * sy)
    fun moved(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)
}

/** Vector path segment in local coordinates. k: 0 move, 1 line, 2 quad (c, end), 3 cubic (c1, c2, end), 4 close. */
@Serializable
data class Seg(val k: Int, val p: List<Float> = emptyList())

enum class BoolOp { UNION, SUBTRACT, INTERSECT, EXCLUDE }

@Serializable
data class Node(
    val id: String,
    val type: NodeType,
    val name: String,
    val parentId: String? = null,
    val x: Float = 0f,
    val y: Float = 0f,
    val w: Float = 100f,
    val h: Float = 100f,
    val rotation: Float = 0f,
    /** Mirrored content for layers whose geometry can't be mirrored in data (text, images). */
    val flipX: Boolean = false,
    val flipY: Boolean = false,
    val opacity: Float = 1f,
    val visible: Boolean = true,
    val locked: Boolean = false,
    /** Keeps its size when the group or frame around it is resized; only its place follows. */
    val fixedSize: Boolean = false,
    val fills: List<Fill> = emptyList(),
    val strokes: List<StrokeStyle> = emptyList(),
    val cornerRadius: Float = 0f,
    /** Per-corner radii (rectangles: TL, TR, BR, BL; other shapes: by vertex). Negative / missing = [cornerRadius]. */
    val cornerRadii: List<Float> = emptyList(),
    /** Stars: radius of the inner (valley) corners; negative = same as [cornerRadius]. */
    val innerCorner: Float = -1f,
    /** Corner smoothing 0..1 (Figma): how far a corner's curve eases into its sides; 0.6 = iOS. */
    val cornerSmoothing: Float = 0f,
    /** Library component this frame was made from (enables Properties → Component). */
    val libKey: String? = null,
    /** Settings of a configurable library component. */
    val libProps: Map<String, String> = emptyMap(),
    /** A main component (Figma): instances made from it follow every change to it. */
    val isComponent: Boolean = false,
    /** A component set: the main components inside it are its variants, named "Property=Value, Other=Value". */
    val isComponentSet: Boolean = false,
    /** An instance: the main component it was made from (null = not an instance). */
    val mainId: String? = null,
    /** Main component / set: its properties (Figma's Text, Boolean and Instance swap; variants are in the names). */
    val componentProps: List<CompProp> = emptyList(),
    /** A layer inside a main component bound to a property: its text, its visibility, or (a nested instance) which component it is. */
    val propText: String? = null,
    val propVisible: String? = null,
    val propSwap: String? = null,
    /** Variable mode of a frame (Figma: Light / Dark…); what is inside takes it. Null = from the frame around it. */
    val varMode: String? = null,
    /** An instance: values set for its component's properties (property id → text / "true" / main component id). */
    val propValues: Map<String, String> = emptyMap(),
    /** Which part of its component this layer is ("/Section#0/Row#2"): edits to it survive the component being rebuilt. */
    val part: String? = null,
    /** A device mockup: the screen it frames. They move, copy and go together, and a tap inside the screen passes it by. */
    val mockOf: String? = null,
    /** A live copy: shows the layer with this id as it is now, inside its own outline ("" = a device's screen with nothing on it yet). */
    val liveOf: String? = null,
    /** Ignores the auto layout of its frame (Figma's "absolute position"): stays where it is put. */
    val absolute: Boolean = false,
    /** In an auto layout frame: fills the frame's width / height (Figma's "Fill container"). */
    val fillW: Boolean = false,
    val fillH: Boolean = false,
    /** How small and how big auto layout may make it (Figma's min and max width and height). */
    val limits: SizeLimits? = null,
    /** Masks the layers above it in the same parent (Figma "Use as mask"). */
    val isMask: Boolean = false,
    val clip: Boolean = true,
    /** Constrain proportions (Figma's chain between W and H): this layer keeps its aspect when resized. */
    val lockAspect: Boolean = false,
    // Text
    val text: String = "",
    /** Parts of the text with a look of their own. */
    val spans: List<TextSpan> = emptyList(),
    /** Extra room between paragraphs. */
    val paragraphGap: Float = 0f,
    /** No more lines than this, with "…" at the end of the last one (0: as many as there are). */
    val maxLines: Int = 0,
    val fontSize: Float = 16f,
    val fontWeight: Int = 400,
    val italic: Boolean = false,
    val font: FontKind = FontKind.SANS,
    /** A family added by the user (file or Google Fonts); overrides [font] when available. */
    val fontFamily: String? = null,
    val textAlign: TextAlignment = TextAlignment.LEFT,
    val letterSpacing: Float = 0f,
    /** Bit flags: 1 = underline, 2 = strikethrough. */
    val textDecoration: Int = 0,
    /** 0 = as typed, 1 = UPPERCASE, 2 = lowercase, 3 = Title Case. */
    val textCase: Int = 0,
    val lineHeight: Float = 0f, // 0 = auto
    val autoWidth: Boolean = true,
    // Vector
    val points: List<Pt> = emptyList(), // local coordinates (0..w, 0..h)
    val closed: Boolean = false,
    val smooth: Boolean = false,
    val arrowEnd: Boolean = false,
    val arrowStart: Boolean = false,
    val segs: List<Seg> = emptyList(), // boolean results / complex vectors
    val evenOdd: Boolean = false,
    // Polygon / star
    val sides: Int = 5,
    val innerRatio: Float = 0.45f,
    // Ellipse arc (Figma): start angle and sweep in degrees (360 = full), inner radius 0..1 (donut)
    /** Figma constraints inside a frame: 0 left/top, 1 right/bottom, 2 both (stretch), 3 centre, 4 scale. */
    val constraintH: Int = 0,
    val constraintV: Int = 0,
    val arcStart: Float = 0f,
    val arcSweep: Float = 360f,
    val arcRatio: Float = 0f,
    /**
     * 3D (live, nothing is flattened): tilt back / forward ([tiltX]) and left / right ([tiltY]) in degrees, the camera
     * distance (0 = flat projection, no perspective), and the thickness of the object pushed back ([depth], px) with
     * its sides shaded ([depthShade] 0..1) in their own colour or the layer's ([depthColor] 0 = the layer's own).
     */
    /** Chroma key (photos): this colour turns transparent ([chromaTol] how close counts, [chromaSoft] the soft edge). */
    val chromaKey: Long = 0L,
    val chromaTol: Float = 0.18f,
    val chromaSoft: Float = 0.12f,
    val tiltX: Float = 0f,
    val tiltY: Float = 0f,
    val camera: Float = 800f,
    val depth: Float = 0f,
    val depthShade: Float = 0.35f,
    val depthColor: Long = 0L,
    /** 3D: radius of the solid's rounded edges (px), where its light comes from (degrees, 0 = above) and how glossy it is (0..1). */
    val bevel: Float = 0f,
    val lightDir: Float = -45f,
    val gloss: Float = 0f,
    // Image
    val imageId: String? = null,
    val imageScale: ImageScale = ImageScale.FILL,
    // CROP mode: image rectangle in local coordinates; resizing the layer only changes the visible window
    val imgX: Float = 0f,
    val imgY: Float = 0f,
    val imgW: Float = 0f,
    val imgH: Float = 0f,
    // Image adjustments, -100..100
    val exposure: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val temperature: Float = 0f,
    /** The finer adjustments (tint, highlights, shadows…); the four above keep their own fields. */
    val adjust: ImageAdjust? = null,
    /** The picture's own opacity 0..1 (its stroke and effects keep theirs), and its quarter turns clockwise. */
    val imageOpacity: Float = 1f,
    val imageTurn: Int = 0,
    /** TILE mode: the tile's scale. */
    val imageTile: Float = 1f,
    /** An image layer that plays a video: [imageId] is its first picture. */
    val video: VideoClip? = null,
    // Effects
    val shadow: Shadow? = null, // legacy single shadow, see allEffects()
    val effects: List<Effect> = emptyList(),
    val blend: LayerBlend = LayerBlend.NORMAL,
    // Auto layout (frames)
    val layout: AutoLayout? = null,
    /** Prototype, older files: one interaction (see [interactions], which replaces it). */
    val reaction: Reaction? = null,
    /** Prototype (Figma's interactions): what this layer does in Play mode, each with its own trigger. */
    val interactions: List<Reaction> = emptyList(),
    /** Prototype: how a frame scrolls when its content overflows it — 0 none, 1 vertical, 2 horizontal, 3 both. */
    val overflow: Int = 0,
    /** Prototype: stays in place while the frame around it scrolls (Figma "Fixed"). */
    val scrollFixed: Boolean = false,
    /** Prototype: scrolls with the rest until it reaches the edge of the frame, then stays there (Figma "Sticky"). */
    val scrollSticky: Boolean = false,
    /** Prototype: how this frame shows when it is opened as an overlay. */
    val overlay: OverlaySettings? = null,
    /** On a variation page: the layer of the main page this one mirrors (same place, its own look). */
    val twin: String? = null,
    /** Path trim: how much of its lines is drawn. */
    val trim: Trim? = null,
    /** Motion: how it moves on the timeline around it; and, for a frame or a component, the time of what is inside. */
    val motion: NodeMotion? = null,
    val timeline: Timeline? = null,
    /** At this very moment of its timeline (drawing only; a design has none). */
    @kotlinx.serialization.Transient val pose: Pose? = null,
) {
    val isContainer: Boolean get() = type == NodeType.FRAME || type == NodeType.GROUP

    // Render caches. A node never changes (every edit makes a copy), so what is worked out once for it
    // stays right; they are not saved and take no part in equals / copy.
    @kotlinx.serialization.Transient internal var cachedOutline: Any? = null
    @kotlinx.serialization.Transient internal var cachedLayout: Any? = null
    @kotlinx.serialization.Transient internal var cachedLayoutBy: Any? = null
    @kotlinx.serialization.Transient internal var cachedFx: Any? = null
    @kotlinx.serialization.Transient internal var cachedPaint: Any? = null
    @kotlinx.serialization.Transient internal var cachedFlat: Any? = null
    @kotlinx.serialization.Transient internal var cachedFace: Any? = null
    /** This layer as designed, when it is only carried elsewhere by scrolling: painted from there, all it has worked out stays. */
    @kotlinx.serialization.Transient internal var home: Node? = null
}

/** Prototype (Play mode) — Figma's interactions. New values go at the end (files store names). */
@Serializable
enum class ProtoTrigger { TAP, LONG_PRESS, DRAG, HOVER, PRESS, MOUSE_ENTER, MOUSE_LEAVE, TOUCH_DOWN, TOUCH_UP, AFTER_DELAY, KEY, VIDEO_END, MOTION_END }

@Serializable
enum class ProtoAction { NAVIGATE, BACK, TOGGLE_LAYER, OPEN_URL, OPEN_OVERLAY, SWAP_OVERLAY, CLOSE_OVERLAY, SCROLL_TO, CHANGE_TO, VIDEO_TOGGLE, VIDEO_PLAY, VIDEO_PAUSE, VIDEO_RESTART, VIDEO_MUTE, MOTION_TOGGLE, MOTION_PLAY, MOTION_PAUSE, MOTION_RESTART, MOTION_BACK }

/** Transitions. SLIDE_LEFT, SLIDE_UP and SCALE come from older files (Slide in ← / ↑ and a zoom). */
@Serializable
enum class ProtoAnim { INSTANT, DISSOLVE, SLIDE_LEFT, SLIDE_UP, PUSH, SCALE, SMART, MOVE_IN, MOVE_OUT, SLIDE_IN, SLIDE_OUT }

/** Which way a Move / Push / Slide goes (the way the new screen travels). */
@Serializable
enum class ProtoDir { LEFT, RIGHT, UP, DOWN }

/** Figma's easing curves and spring presets. */
@Serializable
enum class ProtoEasing { LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT, EASE_IN_BACK, EASE_OUT_BACK, EASE_IN_OUT_BACK, CUSTOM_BEZIER, GENTLE, QUICK, BOUNCY, SLOW, CUSTOM_SPRING }

@Serializable
data class Reaction(
    val trigger: ProtoTrigger = ProtoTrigger.TAP,
    val action: ProtoAction = ProtoAction.NAVIGATE,
    /** Frame to open (Navigate, overlays) or layer to show / hide or scroll to. */
    val target: String? = null,
    val url: String = "",
    val anim: ProtoAnim = ProtoAnim.SLIDE_IN,
    val duration: Int = 300,
    val dir: ProtoDir = ProtoDir.LEFT,
    val easing: ProtoEasing = ProtoEasing.EASE_OUT,
    /** Custom bezier: x1, y1, x2, y2. */
    val bezier: List<Float> = emptyList(),
    /** Custom spring: stiffness, damping, mass. */
    val spring: List<Float> = emptyList(),
    /** After delay: milliseconds. */
    val delay: Int = 800,
    /** Key / gamepad: the key's name ("A", "Enter", "ArrowLeft"…). */
    val key: String = "",
    /** Move / Push / Slide: layers of the same name glide instead of moving with the screen (Figma's "Smart animate matching layers"). */
    val smartMatch: Boolean = false,
)

/** The interaction as it plays: older Slide values become Slide in with a direction. */
fun Reaction.canonical(): Reaction = when (anim) {
    ProtoAnim.SLIDE_LEFT -> copy(anim = ProtoAnim.SLIDE_IN, dir = ProtoDir.LEFT)
    ProtoAnim.SLIDE_UP -> copy(anim = ProtoAnim.SLIDE_IN, dir = ProtoDir.UP)
    else -> this
}

/** Every interaction of a layer (an older file's single one included). */
val Node.allInteractions: List<Reaction> get() = if (interactions.isNotEmpty()) interactions else listOfNotNull(reaction)

/** Whether this layer does anything of its own in Play mode. */
val Node.hasInteractions: Boolean get() = interactions.isNotEmpty() || reaction != null

fun Node.withInteractions(list: List<Reaction>): Node = copy(interactions = list, reaction = null)

@Serializable
enum class OverlayPos { CENTER, TOP_LEFT, TOP_CENTER, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT, MANUAL }

@Serializable
data class OverlaySettings(
    val position: OverlayPos = OverlayPos.CENTER,
    /** Manual position: the overlay's top-left inside the screen. */
    val x: Float = 0f,
    val y: Float = 0f,
    val closeOutside: Boolean = true,
    /** Colour shown behind the overlay (0 = none). */
    val background: Long = 0L,
)

/** A flow: a named starting point of the prototype (Figma "Flow starting point"). */
@Serializable
data class Flow(val id: String, val name: String, val frameId: String, val description: String = "")

@Serializable
data class Page(
    val id: String,
    val name: String,
    val nodes: List<Node> = emptyList(),
    val background: Long = 0L, // 0 = automatic (follows app theme)
    /** Prototype: flow starting points on this page. */
    val flows: List<Flow> = emptyList(),
    /** Prototype: colour around the screen in Play mode (0 = default). */
    val protoBg: Long = 0L,
    /** Prototype: the device Play mode shows the screens in ("" = none, see [PlayDevice]). */
    val protoDevice: String = "",
    /** Prototype: what scrolling does past the ends (a name of ScrollEdge; "" = as on the screen's own system). */
    val protoEdge: String = "",
    /** A variation of another page: the same layout as that page, with its own colours, corners and effects. */
    val variantOf: String? = null,
    /** Its name within the set of variations ("Light", "Dark"…); empty = the page's name. */
    val theme: String = "",
    /** Made as the other theme (a dark copy of a light page…): layers added later get flipped too. */
    val flipped: Boolean = false,
)

@Serializable
data class Document(
    val id: String,
    val name: String,
    val pages: List<Page>,
    val images: Map<String, String> = emptyMap(), // id -> base64 encoded image
    /** Only while a design travels between devices: its video files (name → base64); see VideoStore. */
    val videos: Map<String, String> = emptyMap(),
    val components: List<SavedComponent> = emptyList(),
    /** The file's own styles (Figma "local styles"): a saved look — fills, strokes, effects, corners, type. */
    val styles: List<SavedStyle> = emptyList(),
    /** Colour variables (Figma) and their modes; the first mode is the default. */
    val varModes: List<VarMode> = emptyList(),
    val colorVars: List<ColorVar> = emptyList(),
    /** Dev mode: frame id → its page's HTML as edited by hand in the code editor. */
    val devCode: Map<String, String> = emptyMap(),
    /**
     * Colours of the Material library in this file (like Android Studio's colors.xml): "" follows the app,
     * "baseline", "monet" (wallpaper), a preset accent ("blue", "green", "ios"…) or "custom" with [colorSeed].
     */
    val colorScheme: String = "",
    val colorSeed: Long = 0xFF6750A4,
    /** Seeds the user saved as their own schemes. */
    val schemeSeeds: List<Long> = emptyList(),
    /**
     * The file's colors.xml and colors-night.xml: a role ("colorPrimary", night: "colorPrimary.night") set to a hex
     * colour ("#FF6750A4") or an attribute ("?android:attr/colorAccent" — the device accent, "?attr/colorSecondary"…).
     */
    val roleValues: Map<String, String> = emptyMap(),
    /** What plugins have written down: a layer's (or page's, or the file's) id → JSON; "vars" and "styles" — what of those this app has no words for. */
    val pluginData: Map<String, String> = emptyMap(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val version: Int = 1,
)

@Serializable
data class DocumentMeta(
    val id: String,
    val name: String,
    val updatedAt: Long,
)

fun newId(): String {
    val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
    return buildString { repeat(12) { append(chars[Random.nextInt(chars.length)]) } }
}

fun NodeType.displayName(): String = when (this) {
    NodeType.FRAME -> tr("Frame", "Фрейм")
    NodeType.GROUP -> tr("Group", "Группа")
    NodeType.RECT -> tr("Rectangle", "Прямоугольник")
    NodeType.ELLIPSE -> tr("Ellipse", "Эллипс")
    NodeType.POLYGON -> tr("Polygon", "Многоугольник")
    NodeType.STAR -> tr("Star", "Звезда")
    NodeType.LINE -> tr("Line", "Линия")
    NodeType.TEXT -> tr("Text", "Текст")
    NodeType.PATH -> tr("Vector", "Вектор")
    NodeType.IMAGE -> tr("Image", "Изображение")
}

enum class PresetGroup { PHONE, TABLET, DESKTOP, SOCIAL, PRINT, OTHER }

fun PresetGroup.title(): String = when (this) {
    PresetGroup.PHONE -> tr("Phone", "Телефон")
    PresetGroup.TABLET -> tr("Tablet", "Планшет")
    PresetGroup.DESKTOP -> tr("Desktop", "Компьютер")
    PresetGroup.SOCIAL -> tr("Social", "Соцсети")
    PresetGroup.PRINT -> tr("Print", "Печать")
    PresetGroup.OTHER -> tr("Other", "Другое")
}

data class FramePreset(val name: String, val w: Float, val h: Float, val group: PresetGroup)

/** Print sizes are in points (1/72 inch), like Figma. */
val FramePresets: List<FramePreset> = Devices.map { d ->
    FramePreset(d.name, d.w, d.h, when (d.kind) {
        DeviceKind.TABLET -> PresetGroup.TABLET
        DeviceKind.COMPUTER -> PresetGroup.DESKTOP
        else -> PresetGroup.PHONE
    })
} + listOf(
    FramePreset("Slide 16:9", 1920f, 1080f, PresetGroup.OTHER),
    FramePreset("Post 1:1", 1080f, 1080f, PresetGroup.SOCIAL),
    FramePreset("Story 9:16", 1080f, 1920f, PresetGroup.SOCIAL),
    FramePreset("A4", 595f, 842f, PresetGroup.PRINT),
    FramePreset("Portrait 4:5", 1080f, 1350f, PresetGroup.SOCIAL),
    FramePreset("YouTube cover", 1280f, 720f, PresetGroup.SOCIAL),
    FramePreset("Channel banner", 2560f, 1440f, PresetGroup.SOCIAL),
    FramePreset("X header", 1500f, 500f, PresetGroup.SOCIAL),
    FramePreset("Avatar", 400f, 400f, PresetGroup.SOCIAL),
    FramePreset("A5", 420f, 595f, PresetGroup.PRINT),
    FramePreset("A3", 842f, 1191f, PresetGroup.PRINT),
    FramePreset("Letter", 612f, 792f, PresetGroup.PRINT),
    FramePreset("Poster 18×24\"", 1296f, 1728f, PresetGroup.PRINT),
    FramePreset("Business card", 252f, 144f, PresetGroup.PRINT),
    FramePreset("Slide 4:3", 1024f, 768f, PresetGroup.OTHER),
    FramePreset("Wallpaper 4K", 3840f, 2160f, PresetGroup.OTHER),
)

fun presetNamed(name: String) = FramePresets.first { it.name == name }

/** Localised preset name (device names stay as they are). */
fun FramePreset.title(): String = when (name) {
    "Slide 16:9" -> tr("Slide 16:9", "Слайд 16:9")
    "Slide 4:3" -> tr("Slide 4:3", "Слайд 4:3")
    "Post 1:1" -> tr("Post 1:1", "Пост 1:1")
    "Story 9:16" -> tr("Story 9:16", "Сторис 9:16")
    "Portrait 4:5" -> tr("Portrait 4:5", "Пост 4:5")
    "YouTube cover" -> tr("YouTube cover", "Обложка YouTube")
    "Channel banner" -> tr("Channel banner", "Шапка канала")
    "X header" -> tr("X header", "Шапка X")
    "Avatar" -> tr("Avatar", "Аватар")
    "Letter" -> tr("Letter", "Letter (США)")
    "Poster 18×24\"" -> tr("Poster 18×24\"", "Постер 18×24\"")
    "Business card" -> tr("Business card", "Визитка")
    "Wallpaper 4K" -> tr("Wallpaper 4K", "Обои 4K")
    "Apple Watch 46 mm" -> tr("Apple Watch 46 mm", "Apple Watch 46 мм")
    "iPhone Duo (open)" -> tr("iPhone Duo (open)", "iPhone Duo (раскрыт)")
    "Pixel 10 Pro Fold (open)" -> tr("Pixel 10 Pro Fold (open)", "Pixel 10 Pro Fold (раскрыт)")
    "Galaxy Z Fold8 Ultra (open)" -> tr("Galaxy Z Fold8 Ultra (open)", "Galaxy Z Fold8 Ultra (раскрыт)")
    "Galaxy Z Fold8 Ultra (cover)" -> tr("Galaxy Z Fold8 Ultra (cover)", "Galaxy Z Fold8 Ultra (внешний)")
    else -> name
}

enum class TemplateKind { BLANK, PHONE, TABLET, DESKTOP, SLIDES, POST, STORY, POSTER, COVER }

/** Templates offered when a new design is created: interfaces and graphic formats side by side. */
data class DocTemplate(val kind: TemplateKind, val preset: FramePreset?) {
    val title: String
        get() = when (kind) {
            TemplateKind.BLANK -> tr("Blank canvas", "Пустой холст")
            TemplateKind.PHONE -> tr("Phone", "Телефон")
            TemplateKind.TABLET -> tr("Tablet", "Планшет")
            TemplateKind.DESKTOP -> tr("Desktop", "Компьютер")
            TemplateKind.SLIDES -> tr("Presentation", "Презентация")
            TemplateKind.POST -> tr("Social post", "Пост")
            TemplateKind.STORY -> tr("Story", "Сторис")
            TemplateKind.POSTER -> tr("Poster A4", "Постер A4")
            TemplateKind.COVER -> tr("Video cover", "Обложка видео")
        }
    val subtitle: String
        get() = preset?.let { "${it.w.toInt()} × ${it.h.toInt()}" } ?: tr("Infinite", "Бесконечный")
}

val DocTemplates = listOf(
    DocTemplate(TemplateKind.BLANK, null),
    DocTemplate(TemplateKind.POST, presetNamed("Post 1:1")),
    DocTemplate(TemplateKind.POSTER, presetNamed("A4")),
    DocTemplate(TemplateKind.STORY, presetNamed("Story 9:16")),
    DocTemplate(TemplateKind.PHONE, presetNamed("Android Compact")),
    DocTemplate(TemplateKind.COVER, presetNamed("YouTube cover")),
    DocTemplate(TemplateKind.SLIDES, presetNamed("Slide 16:9")),
    DocTemplate(TemplateKind.DESKTOP, presetNamed("Desktop")),
    DocTemplate(TemplateKind.TABLET, presetNamed("Android Tablet")),
)

fun createDocument(name: String, template: DocTemplate?, now: Long): Document {
    val nodes = mutableListOf<Node>()
    val preset = template?.preset
    if (preset != null) {
        nodes += Node(
            id = newId(),
            type = NodeType.FRAME,
            name = preset.title(),
            x = 0f, y = 0f, w = preset.w, h = preset.h,
            fills = listOf(Fill(0xFFFFFFFF)),
        )
    }
    return Document(
        id = newId(),
        name = name,
        pages = listOf(Page(id = newId(), name = tr("Page 1", "Страница 1"), nodes = nodes)),
        createdAt = now,
        updatedAt = now,
    )
}


/** The effect stack, including a shadow saved by older versions. */
fun Node.allEffects(): List<Effect> {
    val s = shadow
    val own = if (s != null && effects.isEmpty()) listOf(Effect(EffectType.DROP_SHADOW, s.visible, s.color, s.x, s.y, s.blur)) else effects
    val soft = pose?.blur ?: return own
    return if (soft > 0.05f) own.filter { it.type != EffectType.LAYER_BLUR || !it.visible } + Effect(EffectType.LAYER_BLUR, blur = soft + (own.firstOrNull { it.visible && it.type == EffectType.LAYER_BLUR }?.blur ?: 0f)) else own
}
