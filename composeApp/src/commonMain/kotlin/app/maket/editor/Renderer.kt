// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import app.maket.model.matrix3dValues
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import app.maket.model.FontKind
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.seesBackdrop
import app.maket.model.TextAlignment
import app.maket.model.center
import app.maket.model.normalized
import app.maket.platform.appFontFamily
import app.maket.platform.applyBlur
import app.maket.platform.drawNativeShadow
import kotlin.io.encoding.Base64
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import app.maket.model.withSize
import app.maket.platform.drawBlurredLayer
import app.maket.platform.drawFadingBlur
import app.maket.platform.drawGlassLayer
import app.maket.model.bounds
import app.maket.model.has3d
import app.maket.model.plane
import app.maket.model.pivot
import app.maket.model.onlyScaled
import app.maket.model.allEffects
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

fun Long.toColor(): Color = Color(this.toInt())

fun Color.toArgbLong(): Long {
    val a = (alpha * 255).roundToInt()
    val r = (red * 255).roundToInt()
    val g = (green * 255).roundToInt()
    val b = (blue * 255).roundToInt()
    return ((a.toLong() and 0xFF) shl 24) or ((r.toLong() and 0xFF) shl 16) or ((g.toLong() and 0xFF) shl 8) or (b.toLong() and 0xFF)
}

val UnitDensity = Density(1f, 1f)

fun FontKind.family(): FontFamily = when (this) {
    FontKind.SANS -> appFontFamily()
    FontKind.SERIF -> FontFamily.Serif
    FontKind.MONO -> FontFamily.Monospace
    FontKind.CURSIVE -> FontFamily.Cursive
    FontKind.ROBOTO -> FontFamily.SansSerif
}

fun Node.textColor(): Color = fills.firstOrNull { it.visible }?.color?.toColor() ?: Color.Transparent

fun Node.textStyle(scale: Float = 1f): TextStyle = TextStyle(
    color = textColor(),
    fontSize = (fontSize * scale).sp,
    fontWeight = FontWeight(fontWeight.coerceIn(100, 900)),
    fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
    fontFamily = FontRegistry.family(fontFamily, fontSize) ?: font.family(),
    letterSpacing = (letterSpacing * scale).sp,
    textDecoration = androidx.compose.ui.text.style.TextDecoration.combine(listOfNotNull(
        if (textDecoration and 1 != 0) androidx.compose.ui.text.style.TextDecoration.Underline else null,
        if (textDecoration and 2 != 0) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
    )),
    // "Auto" line height is a tight 1.2 em, trimmed at the top and bottom, so the box hugs the text
    lineHeight = if (lineHeight > 0f) (lineHeight * scale).sp else 1.2.em,
    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
        alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
        trim = if (lineHeight > 0f) androidx.compose.ui.text.style.LineHeightStyle.Trim.None else androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
    ),
    textAlign = when (textAlign) {
        TextAlignment.LEFT -> TextAlign.Left
        TextAlignment.CENTER -> TextAlign.Center
        TextAlignment.RIGHT -> TextAlign.Right
    },
)

/** Text as shown on the canvas, with the layer's letter case applied (the typed text is kept as is). */
fun Node.displayText(): String = when (textCase) {
    1 -> text.uppercase()
    2 -> text.lowercase()
    3 -> text.split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercaseChar() } }
    else -> text
}

/** The text as it is laid out: its words with the looks some of them have of their own. */
fun Node.styledText(scale: Float = 1f): androidx.compose.ui.text.AnnotatedString {
    val t = displayText()
    val gaps = paragraphGap >= 1f && '\n' in t
    if ((spans.isEmpty() || t.length != text.length) && !gaps) return androidx.compose.ui.text.AnnotatedString(t)
    return androidx.compose.ui.text.buildAnnotatedString {
        // The room between paragraphs is an empty line of that height, standing where the line break was: the letters keep their numbers
        append(if (gaps) t.replace('\n', '\u200B') else t)
        if (gaps) for (i in t.indices) if (t[i] == '\n') {
            addStyle(androidx.compose.ui.text.ParagraphStyle(lineHeight = (paragraphGap * scale).sp, lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None)), i, i + 1)
            addStyle(androidx.compose.ui.text.SpanStyle(fontSize = (0.5f * scale).sp), i, i + 1)
        }
        if (t.length != text.length) return@buildAnnotatedString
        for (s in spans) {
            val a = s.start.coerceIn(0, t.length); val b = s.end.coerceIn(a, t.length)
            if (a == b) continue
            addStyle(
                androidx.compose.ui.text.SpanStyle(
                    color = s.color?.toColor() ?: Color.Unspecified,
                    fontSize = s.size?.let { (it * scale).sp } ?: androidx.compose.ui.unit.TextUnit.Unspecified,
                    fontWeight = s.weight?.let { FontWeight(it.coerceIn(100, 900)) },
                    fontStyle = s.italic?.let { if (it) FontStyle.Italic else FontStyle.Normal },
                    fontFamily = if (s.family != null || s.font != null) FontRegistry.family(s.family, s.size ?: fontSize) ?: (s.font ?: font).family() else null,
                    letterSpacing = s.spacing?.let { (it * scale).sp } ?: androidx.compose.ui.unit.TextUnit.Unspecified,
                    textDecoration = s.decoration?.let { d ->
                        androidx.compose.ui.text.style.TextDecoration.combine(listOfNotNull(
                            if (d and 1 != 0) androidx.compose.ui.text.style.TextDecoration.Underline else null, if (d and 2 != 0) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                        ))
                    },
                ), a, b,
            )
        }
    }
}

/** The node's own text layout, measured once per node version (the measurer's own cache holds only a few). */
fun TextMeasurer.layoutNodeCached(node: Node): TextLayoutResult {
    if (node.cachedLayoutBy === this) (node.cachedLayout as? TextLayoutResult)?.let { return it }
    val r = layoutNode(node)
    node.cachedLayout = r
    node.cachedLayoutBy = this
    return r
}

/**
 * How tall a text is: its lines, as high as they are set. Lines set closer than the letters are tall get room added above
 * and below by the text engine, so nothing is cut off; in a design they are exactly as high as they say, and the
 * letters may stick out of the box.
 */
fun TextLayoutResult.tall(node: Node): Float =
    if (node.lineHeight > 0f && !(node.paragraphGap >= 1f && '\n' in node.text)) kotlin.math.round(lineCount * node.lineHeight).coerceAtLeast(1f) else size.height.toFloat()

/** The room the engine added above the first line: the text is drawn that much higher. */
fun TextLayoutResult.slack(node: Node): Float =
    if (node.lineHeight > 0f && !(node.paragraphGap >= 1f && '\n' in node.text)) ((size.height - lineCount * node.lineHeight) / 2f).let { if (it > 0.75f) it else 0f } else 0f

/** A text of another size: lines set by hand keep their share of it. */
internal fun Node.sized(v: Float): Node = copy(fontSize = v, lineHeight = if (lineHeight > 0f && fontSize > 0f) kotlin.math.round(lineHeight * v / fontSize * 100f) / 100f else lineHeight)

/** The outline in world space, built once per node version. Read-only: copy before transforming it. */
fun Node.outlineCached(): Path =
    (cachedOutline as? Path) ?: outline().also { cachedOutline = it }

fun TextMeasurer.layoutNode(node: Node, maxWidthOverride: Float? = null): TextLayoutResult {
    // Fixed width boxes must lay out at exactly that width, otherwise centre/right alignment is lost
    val constraints = if (node.autoWidth && maxWidthOverride == null) Constraints()
    else Constraints.fixedWidth(max(1, ceil(maxWidthOverride ?: node.w).toInt()))
    return measure(
        text = if (node.text.isEmpty()) androidx.compose.ui.text.AnnotatedString(" ") else node.styledText(),
        style = node.textStyle(),
        overflow = if (node.maxLines > 0) androidx.compose.ui.text.style.TextOverflow.Ellipsis else androidx.compose.ui.text.style.TextOverflow.Clip,
        maxLines = if (node.maxLines > 0) node.maxLines else Int.MAX_VALUE,
        constraints = constraints,
        density = UnitDensity,
    )
}

/** Image cache keyed by image id. Decoding happens once per document image. */
/** Photos of a design decoded in the background before it is shown: opening it doesn't stop the app for them. */
internal object PhotosAhead {
    private val ready = kotlinx.coroutines.flow.MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())
    private fun key(id: String, data: String) = "$id|${data.length}"

    /** The photos of a design's first page. Up to a sensible amount: the rest are decoded as they come into view. */
    suspend fun decode(doc: app.maket.model.Document, page: app.maket.model.Page? = doc.pages.firstOrNull()) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val out = HashMap<String, ImageBitmap>()
        var area = 0L
        for (id in photosOf(page)) {
            val data = doc.images[id] ?: continue
            if (area > 60_000_000L) break
            val b = runCatching { app.maket.platform.decodeImage(Base64.Default.decode(data)) }.getOrNull() ?: continue
            area += b.width.toLong() * b.height
            out[key(id, data)] = b
        }
        ready.value = out
    }

    fun photosOf(page: app.maket.model.Page?): Set<String> =
        page?.nodes.orEmpty().flatMapTo(LinkedHashSet()) { n -> listOfNotNull(n.imageId) + n.fills.mapNotNull { it.imageId } }

    fun take(id: String, data: String): ImageBitmap? = ready.value[key(id, data)]
    fun forget() { ready.value = emptyMap() }
}

class ImageCache {
    private val cache = HashMap<String, ImageBitmap?>()
    private var area = 0L
    /** Images decoded so far (a picture that just loaded changes what's behind a glass). */
    var loaded = 0
        private set
    /** Says whether photo [id] is there yet, and which one it is. */
    fun state(id: String): Int = (cache[id]?.hashCode() ?: 0) * 31 + id.hashCode()

    /** Outlines of the file's 3D layers. */
    internal val solids = SolidCache { loaded++ }
    private val keyed = HashMap<String, ImageBitmap?>()

    /**
     * The picture with a colour keyed out (chroma key), cached per setting: pixels near [key] go transparent with a
     * soft edge, and the key's tint is taken out of the half-transparent edge (no green fringe).
     */
    fun getKeyed(id: String?, images: Map<String, String>, key: Long, tol: Float, soft: Float): ImageBitmap? {
        val full = get(id, images) ?: return null
        if (key == 0L) return full
        val k = "$id|$key|$tol|$soft"
        if (keyed.containsKey(k)) return keyed[k]
        if (keyed.size > 6) keyed.clear()
        // A huge camera photo is keyed at up to ~3 megapixels: enough on any screen, and it always fits in memory
        val src = runCatching { full.shrunkTo(3_000_000) }.getOrDefault(full)
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        val out = runCatching {
            app.maket.platform.readPixelsArgb(src, px, 0, 0, w, h)
            val kr = ((key shr 16) and 0xFF) / 255f
            val kg = ((key shr 8) and 0xFF) / 255f
            val kb = (key and 0xFF) / 255f
            // Compare in chroma (Cb, Cr) mostly, a little in brightness: shadows on a green screen still key out
            fun cb(r: Float, g: Float, b: Float) = -0.1687f * r - 0.3313f * g + 0.5f * b
            fun cr(r: Float, g: Float, b: Float) = 0.5f * r - 0.4187f * g - 0.0813f * b
            fun y(r: Float, g: Float, b: Float) = 0.299f * r + 0.587f * g + 0.114f * b
            val kcb = cb(kr, kg, kb); val kcr = cr(kr, kg, kb); val ky = y(kr, kg, kb)
            val t = tol.coerceIn(0.01f, 0.9f)
            val s = soft.coerceIn(0.001f, 0.6f)
            for (i in px.indices) {
                val p = px[i]
                val a0 = (p ushr 24) and 0xFF
                if (a0 == 0) continue
                val r = ((p shr 16) and 0xFF) / 255f
                val g = ((p shr 8) and 0xFF) / 255f
                val b = (p and 0xFF) / 255f
                val dc = kotlin.math.hypot(cb(r, g, b) - kcb, cr(r, g, b) - kcr)
                val d = dc * 1.6f + kotlin.math.abs(y(r, g, b) - ky) * 0.35f
                val a = ((d - t) / s).coerceIn(0f, 1f)
                if (a >= 1f) continue
                if (a <= 0f) { px[i] = 0; continue }
                // Edge: un-mix the key colour from the pixel (foreground estimate)
                val fr = ((r - (1 - a) * kr) / a).coerceIn(0f, 1f)
                val fg = ((g - (1 - a) * kg) / a).coerceIn(0f, 1f)
                val fb = ((b - (1 - a) * kb) / a).coerceIn(0f, 1f)
                val na = (a * a0).toInt().coerceIn(0, 255)
                px[i] = (na shl 24) or ((fr * 255).toInt() shl 16) or ((fg * 255).toInt() shl 8) or (fb * 255).toInt()
            }
            app.maket.platform.imageFromArgb(w, h, px)
        }.getOrNull() ?: src
        keyed[k] = out
        return out
    }

    /** Pictures with their pixel adjustments worked in, by picture and setting; written from the background too. */
    private val adjusted = androidx.compose.runtime.mutableStateMapOf<String, ImageBitmap>()
    private val previews = LinkedHashMap<String, ImageBitmap>()
    private val wanted = HashMap<String, String>()

    /**
     * [src] with [a]'s highlights, shadows, vibrance and sharpness. [mode] 0 = on screen: a small version at once, the
     * full one when the setting has rested a moment; 1 = the full one now (export); 2 = whichever is ready or quick.
     */
    internal fun adjusted(src: ImageBitmap, srcKey: String, a: app.maket.model.ImageAdjust, mode: Int): ImageBitmap {
        val key = srcKey + "|" + a.highlights + "|" + a.shadows + "|" + a.vibrance + "|" + a.sharpness
        adjusted[key]?.let { return it }
        val quick = 400_000
        if (mode == 1) {
            val f = adjustPixels(src, a, 6_000_000) ?: return src
            if (adjusted.size > 8) adjusted.clear()
            adjusted[key] = f
            return f
        }
        val small = previews[key] ?: run {
            val base = previews.getOrPut("$srcKey|small") { src.shrunkTo(quick) }
            if (previews.size > 12) previews.keys.filter { !it.endsWith("|small") }.dropLast(4).forEach { previews.remove(it) }
            (adjustPixels(base, a, quick) ?: base).also { previews[key] = it }
        }
        if (mode == 0 && wanted[srcKey] != key) {
            wanted[srcKey] = key
            photoScope.launch {
                kotlinx.coroutines.delay(220)
                if (wanted[srcKey] != key) return@launch
                val f = adjustPixels(src, a, 4_000_000) ?: return@launch
                // Snapshot state: the canvas that drew the small one redraws by itself
                if (adjusted.size > 8) adjusted.clear()
                adjusted[key] = f
            }
        }
        return small
    }

    /** Small versions of a design's photos, for its thumbnail; made in the background. */
    internal fun fillSmall(doc: app.maket.model.Document) {
        for (id in PhotosAhead.photosOf(doc.pages.firstOrNull())) {
            val data = doc.images[id] ?: continue
            cache[id] = runCatching { app.maket.platform.decodeImage(Base64.Default.decode(data))?.shrunkTo(400_000) }.getOrNull()
        }
    }

    fun get(id: String?, images: Map<String, String>): ImageBitmap? {
        if (id == null) return null
        if (cache.containsKey(id)) return cache[id]
        val data = images[id] ?: return null
        val bmp = PhotosAhead.take(id, data) ?: try {
            // A phone keeps some 150 MB of photos at full size; the ones after that are kept smaller
            app.maket.platform.decodeImage(Base64.Default.decode(data))?.let { if (!app.maket.platform.isDesktopPlatform && area > 40_000_000L) it.shrunkTo(1_500_000) else it }
        } catch (e: Throwable) {
            null
        }
        if (bmp != null) area += bmp.width.toLong() * bmp.height
        cache[id] = bmp
        loaded++
        return bmp
    }
}

internal val photoScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default + kotlinx.coroutines.SupervisorJob())

/** The picture scaled down to at most [pixels] pixels (itself when it is small enough). */
internal fun ImageBitmap.shrunkTo(pixels: Int): ImageBitmap {
    val area = width.toLong() * height
    if (area <= pixels) return this
    val k = kotlin.math.sqrt(pixels / area.toDouble())
    val w = (width * k).toInt().coerceAtLeast(1)
    val h = (height * k).toInt().coerceAtLeast(1)
    val out = ImageBitmap(w, h)
    androidx.compose.ui.graphics.Canvas(out).drawImageRect(
        this, IntOffset.Zero, IntSize(width, height), IntOffset.Zero, IntSize(w, h),
        Paint().apply { filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium },
    )
    return out
}

class RenderEnv(
    val measurer: TextMeasurer,
    val images: Map<String, String>,
    val imageCache: ImageCache,
    val hiddenTextId: String? = null,
    /** What is behind everything (used by background blur). */
    val background: Color = Color.Transparent,
    /** World units → device pixels, so blurred layers are rendered at full resolution. */
    val pixelScale: Float = 1f,
    /** The visible part of the world: layers wholly outside it aren't painted at all. Null = paint everything. */
    var view: Rect? = null,
    /** Only when some layer blurs what is behind it do painted layers need to be remembered. */
    val trackBackdrop: Boolean = true,
    /** Layers drawn scaled about their centre (Play mode's press "squish"). */
    val scales: Map<String, Float> = emptyMap(),
    /**
     * Backdrop recordings (glass, background blur) may be kept between frames. Off for one-off pictures (export):
     * those must never share or evict the recordings the canvas on screen is still drawing.
     */
    val cacheBackdrops: Boolean = true,
    /** Photos without their colour keyed out (while its eyedropper is out). */
    val rawPhotos: Boolean = false,
    /** How adjusted photos are made (see [ImageCache.adjusted]): 0 on screen, 1 exact, 2 whatever is quick. */
    val photos: Int = if (cacheBackdrops) 0 else 1,
    /** The view is being zoomed right now (see [app.maket.platform.BackdropSlot.loose]). */
    val zooming: Boolean = false,
    /** Videos that play on this canvas (null = every video shows its first picture). */
    val videos: VideoPictures? = null,
    /** Frames whose content is pulled past its end and stretches (Play mode, Android's way), by id. */
    val stretches: Map<String, Stretch> = emptyMap(),
    /** Things move by themselves here (Play mode): a 3D body is kept or stretched while its layers animate, not made anew each frame. */
    val live: Boolean = false,
    /** The file's pages: a live copy may show a screen of another one. */
    val pages: List<app.maket.model.Page> = emptyList(),
    /** What live copies are being painted right now, one inside another. */
    internal val liveInside: Set<String> = emptySet(),
    /** What lies behind the 3D layer on whose face this paints; null anywhere else. */
    private val through: Through? = null,
) {
    /** The world behind a turned plane: [toWorld] leads from the plane to it, [toPlane] back. */
    class Through internal constructor(val env: RenderEnv, val tree: Map<String?, List<Node>>, val history: Int, val toWorld: FloatArray, val toPlane: FloatArray) {
        val turn = toPlane.toList()
        /** The part of the world seen through [r] of the plane. */
        fun area(r: Rect): Rect {
            var a = Float.MAX_VALUE; var b = Float.MAX_VALUE; var c = -Float.MAX_VALUE; var d = -Float.MAX_VALUE
            for (i in 0..3) {
                val x = if (i % 2 == 0) r.left else r.right; val y = if (i < 2) r.top else r.bottom
                val w = max(0.05f, toWorld[6] * x + toWorld[7] * y + toWorld[8])
                val u = (toWorld[0] * x + toWorld[1] * y + toWorld[2]) / w; val v = (toWorld[3] * x + toWorld[4] * y + toWorld[5]) / w
                a = min(a, u); b = min(b, v); c = max(c, u); d = max(d, v)
            }
            return Rect(a, b, c, d)
        }
    }

    /** A photo ready to draw: its background keyed out, its pixel adjustments in (the rest is a colour filter). */
    internal fun photo(id: String?, a: app.maket.model.ImageAdjust?, key: Long = 0L, tol: Float = 0f, soft: Float = 0f): ImageBitmap? {
        val keyed = key != 0L && !rawPhotos
        val base = (if (keyed) imageCache.getKeyed(id, images, key, tol, soft) else imageCache.get(id, images)) ?: return null
        if (a == null || !a.needsPixels || rawPhotos) return base
        return imageCache.adjusted(base, if (keyed) "$id|$key|$tol|$soft" else "$id", a, photos)
    }

    /** Everything painted so far, in order — background blur re-paints it blurred. */
    val drawn = mutableListOf<Node>()
    /** The clip each of [drawn] was painted under (the frames around it that clip; null = none). */
    val drawnClip = mutableListOf<Rect?>()
    /** The clip of the frames being painted into right now (world, upright box). */
    var clip: Rect? = null
    var inBackdrop = false
    /** Layers whose own paint a 3D body has already put down, as they really are: glass over them sees that. */
    internal var painted: Map<String, Node> = emptyMap()

    private val subPaint = HashMap<String, Rect>()

    /** Everything [node] and what is inside it can paint (worked out once per frame). */
    fun subtreePaint(node: Node, tree: Map<String?, List<Node>>): Rect {
        subPaint[node.id]?.let { return it }
        if (node.has3d() && node.isContainer) return node.solidBounds(subtreeBounds(node.flatFace(), tree).inflate(8f)).inflate(node.effectReach()).also { subPaint[node.id] = it }
        var r = node.paintBounds()
        if (node.type == NodeType.GROUP || (node.type == NodeType.FRAME && !node.clip)) {
            tree[node.id]?.forEach { k ->
                if (!k.visible) return@forEach
                val b = subtreePaint(k, tree)
                r = Rect(min(r.left, b.left), min(r.top, b.top), max(r.right, b.right), max(r.bottom, b.bottom))
            }
        }
        subPaint[node.id] = r
        return r
    }

    /** How much each of [drawn] frosted what was behind it (glass, background blur); 0 = not at all. */
    val drawnFrost = mutableListOf<Float>()

    /**
     * What a blurred / glass layer would see behind [area] with [history] layers painted: compared with == from frame
     * to frame, so its recording is reused while nothing there changes (see [app.maket.platform.BackdropSlot]).
     */
    fun backdropKey(history: Int, area: Rect): Any {
        val a = area.inflate(48f)
        val parts = ArrayList<Any?>()
        for (i in 0 until history) {
            val n = drawn[i]
            if (!n.paintBounds().overlaps(a)) continue
            parts += n
            parts += drawnClip[i]
            parts += drawnFrost.getOrElse(i) { 0f }
            if (n.video != null && videos != null) parts += videos.version(n.id)
            drawnInside[i]?.forEach { parts += it; if (it.video != null && videos != null) parts += videos.version(it.id) }
        }
        through?.let { parts.add(it.turn); parts.add(it.env.backdropKey(it.history, it.area(a))) }
        parts += background
        parts += imageCache.loaded
        parts += app.maket.editor.FontRegistry.version.value
        return IdentityKey(parts)
    }

    /** Layers inside a remembered 3D frame or group (it is painted again as one thing). */
    private val drawnInside = HashMap<Int, List<Node>>()

    fun remember(n: Node, frost: Float = 0f, inside: List<Node> = emptyList()) {
        if (inside.isNotEmpty()) drawnInside[drawn.size] = inside
        drawn += painted[n.id.removeSuffix("#fill")]?.let { o -> if (n.id.endsWith("#fill")) o.faceOnly() else o } ?: n
        drawnClip += clip
        drawnFrost += frost
    }

    /**
     * For what is painted on the face of a 3D layer: a plane of its own. Glass and blur there see each other and, through
     * the plane, what is behind the whole object; nothing is skipped as off screen by its flat place.
     */
    fun forFace(tree: Map<String?, List<Node>>, toWorld: FloatArray): RenderEnv = RenderEnv(
        measurer, images, imageCache, hiddenTextId, background, pixelScale, view = null, trackBackdrop = trackBackdrop, scales = scales,
        cacheBackdrops = cacheBackdrops, rawPhotos = rawPhotos, photos = photos, zooming = zooming, videos = videos, stretches = stretches, live = live,
        pages = pages, liveInside = liveInside, through = inverted3x3(toWorld)?.let { Through(this, tree, drawn.size, toWorld, it) },
    ).also { it.inBackdrop = inBackdrop }

    private val trees = HashMap<String, Map<String?, List<Node>>>()
    internal fun pageTree(p: app.maket.model.Page): Map<String?, List<Node>> = trees.getOrPut(p.id) { buildTree(p.nodes) }

    /** For a live copy's contents, [k] times their size: a small world of their own, whose recordings stay apart from the original's. */
    internal fun forLive(of: String, k: Float): RenderEnv = RenderEnv(
        measurer, images, imageCache, null, Color.Transparent, pixelScale * k, view = null, trackBackdrop = trackBackdrop, cacheBackdrops = false,
        rawPhotos = rawPhotos, photos = photos, zooming = zooming, videos = videos, live = live, pages = pages, liveInside = liveInside + of,
    )

    /** Re-paints what was drawn before, as it was clipped, skipping what lies outside [area]. */
    fun DrawScope.paintBehind(history: Int, area: Rect, tree: Map<String?, List<Node>>) {
        // Taken back from the screen onto the plane: drawn on the turned face it lies exactly where it is in the world
        through?.let { th ->
            val m = th.toPlane
            val was = th.env.inBackdrop
            th.env.inBackdrop = true
            drawIntoCanvas { c ->
                c.save()
                c.concat(androidx.compose.ui.graphics.Matrix(floatArrayOf(m[0], m[3], 0f, m[6], m[1], m[4], 0f, m[7], 0f, 0f, 1f, 0f, m[2], m[5], 0f, m[8])))
                try { with(th.env) { paintBehind(th.history, th.area(area), th.tree) } } finally { c.restore(); th.env.inBackdrop = was }
            }
        }
        for (i in 0 until history) {
            val n = drawn[i]
            if (!n.paintBounds().overlaps(area)) continue
            val c = drawnClip[i]
            if (c != null && !c.overlaps(area)) continue
            val one: DrawScope.() -> Unit = {
                val f = drawnFrost.getOrElse(i) { 0f }
                // Glass on glass: the frosted layer underneath shows frosted (what was behind it, blurred, in its shape),
                // so a drop of glass over a tab bar bends the bar, not the page under the bar
                val prog = n.effects.firstOrNull { it.visible && it.type == app.maket.model.EffectType.BACKGROUND_BLUR && it.progressive }
                if (f > 0.5f && n.type != NodeType.TEXT && prog != null && !n.has3d()) {
                    // A progressive blur seen through glass stays progressive
                    val sub = n.paintBounds().inflate(f * 3f + 2f)
                    clipPath(n.outlineCached()) {
                        drawProgressiveBlur(n, prog, this@RenderEnv, backdropKey(i, sub), "#under") {
                            if (background.alpha > 0f) drawRect(background, Offset(sub.left, sub.top), Size(sub.width, sub.height))
                            paintBehind(i, sub, tree)
                        }
                    }
                } else if (f > 0.5f && (n.type != NodeType.TEXT || n.has3d())) {
                    val sub = n.paintBounds().inflate(f * 3f + 2f)
                    clipPath((if (n.has3d()) solidOutline(n, tree, this@RenderEnv) else null) ?: n.outlineCached()) {
                        // Cached like any backdrop: re-made only when what is under that layer changes
                        drawBlurredLayer(if (n.has3d()) n.paintBounds() else n.bounds(), f, pixelScale, (if (cacheBackdrops) app.maket.platform.BackdropSlot(n.id + "#under", backdropKey(i, sub), zooming) else null), clampEdges = true) {
                            if (background.alpha > 0f) drawRect(background, Offset(sub.left, sub.top), Size(sub.width, sub.height))
                            paintBehind(i, sub, tree)
                        }
                    }
                }
                drawNode(n, tree, this@RenderEnv)
            }
            if (c != null) clipRect(c.left, c.top, c.right, c.bottom) { one() } else one()
        }
    }
}

/**
 * A backdrop key compared by identity: layers are immutable and an unchanged one is the very same object, so the
 * check is a pointer compare per layer instead of comparing every field of every layer under every glass each frame.
 */
private class IdentityKey(private val parts: List<Any?>) {
    private val hash = parts.fold(1) { h, p -> 31 * h + (if (p is Node) p.id.hashCode() else p.hashCode()) }
    override fun hashCode() = hash
    override fun equals(other: Any?): Boolean {
        if (other !is IdentityKey || other.hash != hash || other.parts.size != parts.size) return false
        for (i in parts.indices) {
            val a = parts[i]
            val b = other.parts[i]
            if (a is Node || b is Node) { if (a !== b) return false } else if (a != b) return false
        }
        return true
    }
}

/**
 * A frame's own paint without its effects and strokes, as glass above it sees it. The very same object every time:
 * backdrops are compared by identity, and a fresh copy per frame made every glass on a frame blur its backdrop anew.
 */
private fun Node.faceOnly(): Node = (cachedFace as? Node)
    ?: copy(id = "$id#fill", effects = emptyList(), shadow = null, strokes = emptyList()).also { cachedFace = it }

/** How much a layer frosts what is behind it (its glass's frost or background blur); 0 = none. */
private fun Node.backdropFrost(): Float =
    effects.filter { it.visible && (it.type == app.maket.model.EffectType.GLASS || it.type == app.maket.model.EffectType.BACKGROUND_BLUR) }.maxOfOrNull { it.blur } ?: 0f

/** Outline path of a node in world coordinates (rotation not applied). */
/** An ellipse, or Figma's arc: a pie slice, a ring, or a ring segment. */
private fun Node.ellipseArc(p: Path, l: Float, t: Float) {
    val box = Rect(l, t, l + w, t + h)
    val sweep = arcSweep.coerceIn(0f, 360f)
    val ratio = arcRatio.coerceIn(0f, 0.999f)
    if (sweep >= 359.99f && ratio <= 0f) { p.addOval(box); return }
    val inner = Rect(box.center.x - w * ratio / 2f, box.center.y - h * ratio / 2f, box.center.x + w * ratio / 2f, box.center.y + h * ratio / 2f)
    if (sweep >= 359.99f) {
        // Full ring: outer oval minus the inner one
        p.addOval(box)
        p.addOval(inner)
        p.fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
        return
    }
    if (sweep <= 0.01f) return
    p.arcTo(box, arcStart, sweep, forceMoveTo = true)
    if (ratio > 0f) p.arcTo(inner, arcStart + sweep, -sweep, forceMoveTo = false)
    else p.lineTo(box.center.x, box.center.y)
    p.close()
}

fun Node.outline(dx: Float = 0f, dy: Float = 0f): Path {
    val p = Path()
    val l = x + dx
    val t = y + dy
    when (type) {
        NodeType.ELLIPSE -> ellipseArc(p, l, t)
        NodeType.POLYGON, NodeType.STAR -> {
            p.addContours(listOf(polylineContour(polygonPoints(l, t), closed = true)), cornerSmoothing) { radiusAt(it) }
        }
        NodeType.PATH, NodeType.LINE -> if (segs.isNotEmpty()) {
            val rounded = cornerRadius > 0f || cornerRadii.any { it > 0f }
            if (rounded) {
                p.addContours(segContours(l, t), cornerSmoothing) { radiusAt(it) }
            } else for (s in segs) {
                val q = s.p
                when (s.k) {
                    0 -> p.moveTo(l + q[0], t + q[1])
                    1 -> p.lineTo(l + q[0], t + q[1])
                    2 -> p.quadraticTo(l + q[0], t + q[1], l + q[2], t + q[3])
                    3 -> p.cubicTo(l + q[0], t + q[1], l + q[2], t + q[3], l + q[4], t + q[5])
                    else -> p.close()
                }
            }
            if (evenOdd) p.fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
        } else if (points.size >= 2) {
            val autoSmooth = smooth && points.none { it.hasHandles }
            p.addContours(listOf(pointContour(l, t)), cornerSmoothing) { i ->
                val pt = points.getOrNull(i)
                when {
                    pt == null || autoSmooth || pt.m != 0 -> 0f
                    pt.r >= 0f -> pt.r
                    else -> cornerRadius
                }
            }
        }
        NodeType.RECT, NodeType.FRAME, NodeType.IMAGE -> {
            val lim = min(w, h) / 2f
            fun cr(i: Int) = radiusAt(i).coerceIn(0f, lim).let { CornerRadius(it, it) }
            if (cornerSmoothing > 0f && (0..3).any { radiusAt(it) > 0.5f })
                p.addContours(listOf(polylineContour(listOf(Offset(l, t), Offset(l + w, t), Offset(l + w, t + h), Offset(l, t + h)), closed = true)), cornerSmoothing) { radiusAt(it).coerceIn(0f, lim) }
            else p.addRoundRect(RoundRect(Rect(l, t, l + w, t + h), cr(0), cr(1), cr(2), cr(3)))
        }
        else -> {
            val r = min(cornerRadius, min(w, h) / 2f).coerceAtLeast(0f)
            p.addRoundRect(RoundRect(l, t, l + w, t + h, CornerRadius(r, r)))
        }
    }
    return p
}

/** Polyline / polygon with every corner rounded by [radius] (clamped to half of the adjacent edges). */
fun Path.addRoundedPolyline(pts: List<Offset>, radius: Float, closed: Boolean) {
    val n = pts.size
    if (n < 2) return
    if (radius <= 0f || n < 3) {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until n) lineTo(pts[i].x, pts[i].y)
        if (closed) close()
        return
    }
    fun corner(i: Int): Pair<Offset, Offset> {
        val cur = pts[i]
        val prev = pts[(i - 1 + n) % n]
        val next = pts[(i + 1) % n]
        val d1 = (prev - cur).getDistance()
        val d2 = (next - cur).getDistance()
        if (d1 < 0.001f || d2 < 0.001f) return cur to cur
        val r = min(radius, min(d1, d2) / 2f)
        return (cur + (prev - cur) / d1 * r) to (cur + (next - cur) / d2 * r)
    }
    if (closed) {
        val last = corner(n - 1)
        moveTo(last.second.x, last.second.y)
        for (i in 0 until n) {
            val (a, b) = corner(i)
            lineTo(a.x, a.y)
            quadraticTo(pts[i].x, pts[i].y, b.x, b.y)
        }
        close()
    } else {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until n - 1) {
            val (a, b) = corner(i)
            lineTo(a.x, a.y)
            quadraticTo(pts[i].x, pts[i].y, b.x, b.y)
        }
        lineTo(pts[n - 1].x, pts[n - 1].y)
    }
}

/** Gradient handles in world coordinates (unrotated): start/center and end/edge. */
fun app.maket.model.Fill.handles(node: Node): Pair<Offset, Offset> {
    val f = from
    val tt = to
    if (f != null && tt != null) return Offset(node.x + f.x * node.w, node.y + f.y * node.h) to Offset(node.x + tt.x * node.w, node.y + tt.y * node.h)
    val c = node.center()
    if (type == app.maket.model.FillType.RADIAL || type == app.maket.model.FillType.ANGULAR || type == app.maket.model.FillType.STAR) return c to Offset(c.x + max(node.w, node.h) / 2f, c.y)
    val a = angle * PI.toFloat() / 180f
    val dx = cos(a)
    val dy = sin(a)
    val ext = kotlin.math.abs(node.w / 2f * dx) + kotlin.math.abs(node.h / 2f * dy)
    return Offset(c.x - dx * ext, c.y - dy * ext) to Offset(c.x + dx * ext, c.y + dy * ext)
}

/** Brush for a gradient fill, laid out over the node's (unrotated) box. */
fun app.maket.model.Fill.brush(node: Node): Brush? {
    if (type == app.maket.model.FillType.SOLID) return null
    val raw = if (stops.size >= 2) stops else listOf(app.maket.model.GradientStop(0f, color), app.maket.model.GradientStop(1f, color and 0x00FFFFFF))
    val stopsList = raw.sortedBy { it.pos }.map { it.pos.coerceIn(0f, 1f) to it.color.toColor() }.toTypedArray()
    val (a, b) = handles(node)
    return when (type) {
        app.maket.model.FillType.RADIAL, app.maket.model.FillType.STAR -> Brush.radialGradient(*stopsList, center = a, radius = max(1f, (b - a).getDistance()), tileMode = TileMode.Clamp)
        app.maket.model.FillType.ANGULAR -> Brush.sweepGradient(*stopsList, center = a)
        else -> {
            val end = if ((b - a).getDistance() < 0.5f) a + Offset(0f, 1f) else b
            Brush.linearGradient(*stopsList, start = a, end = end, tileMode = TileMode.Clamp)
        }
    }
}

fun DrawScope.drawFill(path: Path, f: app.maket.model.Fill, node: Node, alpha0: Float, env: RenderEnv? = null) {
    val alpha = if (f.type == app.maket.model.FillType.SOLID || f.type == app.maket.model.FillType.IMAGE) alpha0 else alpha0 * f.opacity.coerceIn(0f, 1f)
    if (f.type == app.maket.model.FillType.IMAGE) {
        val a = alpha * f.opacity.coerceIn(0f, 1f)
        val bmp = env?.photo(f.imageId, f.adjust) ?: run { drawPath(path, Color(0xFFD9D9D9), alpha = a); return }
        if (f.place.size == 6) {
            val p = f.place
            // From the picture stretched over the layer to where it really lies
            val m = androidx.compose.ui.graphics.Matrix()
            m[0, 0] = p[0]; m[1, 0] = p[1] * node.w / node.h.coerceAtLeast(0.01f); m[3, 0] = p[2] * node.w
            m[0, 1] = p[3] * node.h / node.w.coerceAtLeast(0.01f); m[1, 1] = p[4]; m[3, 1] = p[5] * node.h
            clipPath(path) { withTransform({ translate(node.x, node.y); transform(m) }) { drawPhotoMode(bmp, Rect(0f, 0f, node.w, node.h), 2, f.turn, 1f, a, f.adjust?.colorFilter()) } }
            return
        }
        clipPath(path) { drawPhotoMode(bmp, Rect(node.x, node.y, node.x + node.w, node.y + node.h), f.imageMode, f.turn, f.tile, a, f.adjust?.colorFilter()) }
        return
    }
    if (f.type == app.maket.model.FillType.STAR) { drawStarGradient(path, f, node, alpha); return }
    val b = f.brush(node)
    if (b != null && f.across != 1f && f.across > 0.001f && f.type != app.maket.model.FillType.LINEAR) {
        // An ellipse: the round gradient pressed together across its handles, seen through the shape
        val (c, e) = f.handles(node)
        val turn = kotlin.math.atan2(e.y - c.y, e.x - c.x) * 180f / PI.toFloat()
        val far = (abs(c.x - node.x) + abs(c.y - node.y) + node.w + node.h) * 1.5f / min(1f, f.across)
        clipPath(path) { withTransform({ rotate(turn, c); scale(1f, f.across, c); rotate(-turn, c) }) { drawRect(b, Offset(c.x - far, c.y - far), Size(far * 2f, far * 2f), alpha = alpha) } }
        return
    }
    if (b != null) drawPath(path, b, alpha = alpha) else drawPath(path, f.color.toColor(), alpha = alpha)
}

/** The colour at [t] (0..1) along sorted gradient stops. */
private fun stopColor(stops: List<Pair<Float, Color>>, t: Float): Color {
    if (t <= stops.first().first) return stops.first().second
    for (i in 1 until stops.size) {
        val (p1, c1) = stops[i]
        val (p0, c0) = stops[i - 1]
        if (t <= p1) return androidx.compose.ui.graphics.lerp(c0, c1, if (p1 - p0 < 1e-4f) 1f else (t - p0) / (p1 - p0))
    }
    return stops.last().second
}

/**
 * A shaped gradient: colour bands shaped like a star (or polygon / diamond), from the centre handle out to the
 * edge handle (whose direction turns it). Drawn as nested stars, outermost first, cut to the layer.
 */
fun DrawScope.drawStarGradient(path: Path, f: app.maket.model.Fill, node: Node, alpha: Float) {
    val raw = if (f.stops.size >= 2) f.stops else listOf(app.maket.model.GradientStop(0f, f.color), app.maket.model.GradientStop(1f, f.color and 0x00FFFFFF))
    val stops = raw.sortedBy { it.pos }.map { it.pos.coerceIn(0f, 1f) to it.color.toColor() }
    val (c, e) = f.handles(node)
    val r = max(1f, (e - c).getDistance())
    val rot = kotlin.math.atan2(e.y - c.y, e.x - c.x)
    val pts = f.points.coerceIn(3, 24)
    val inner = f.inner.coerceIn(0.05f, 1f)
    val round = f.roundness.coerceIn(0f, 1f)
    // Far enough out to cover the whole layer whatever the shape
    val cover = (listOf(Offset(node.x, node.y), Offset(node.x + node.w, node.y), Offset(node.x, node.y + node.h), Offset(node.x + node.w, node.y + node.h))
        .maxOf { (it - c).getDistance() } / (r * inner)).coerceAtLeast(1f)
    fun star(scale: Float): Path = Path().apply {
        val n = pts * 2
        val vs = (0 until n).map { k ->
            val rr = r * scale * (if (k % 2 == 0) 1f else inner)
            val a = rot + k * PI.toFloat() / pts
            Offset(c.x + cos(a) * rr, c.y + sin(a) * rr)
        }
        if (round <= 0.001f) {
            moveTo(vs[0].x, vs[0].y); for (k in 1 until n) lineTo(vs[k].x, vs[k].y); close()
        } else {
            // Round tips: each corner becomes a curve through the midpoints of its sides
            fun mid(a: Offset, b: Offset, t: Float) = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
            val t = 0.5f * round
            val start = mid(vs[0], vs[1], t)
            moveTo(start.x, start.y)
            for (k in 1..n) {
                val p = vs[k % n]
                val a0 = mid(p, vs[(k - 1) % n], t)
                val a1 = mid(p, vs[(k + 1) % n], t)
                lineTo(a0.x, a0.y)
                quadraticTo(p.x, p.y, a1.x, a1.y)
            }
            close()
        }
    }
    clipPath(path) {
        // Beyond the edge: the last colour
        drawRect(stops.last().second, Offset(node.x - 2f, node.y - 2f), androidx.compose.ui.geometry.Size(node.w + 4f, node.h + 4f), alpha = alpha)
        val steps = 96
        val outer = minOf(cover, 6f)
        for (i in 0..steps) {
            val s = outer * (1f - i / steps.toFloat())
            if (s <= 0.002f) break
            drawPath(star(s), stopColor(stops, s.coerceAtMost(1f)), alpha = alpha)
        }
    }
}

/** Paints the blurred shadow of [path] moved by (dx, dy). */
fun DrawScope.drawShadowPath(path: Path, color: Color, blur: Float, dx: Float, dy: Float) {
    var done = false
    drawIntoCanvas { canvas -> done = drawNativeShadow(canvas, path, color, blur, dx, dy) }
    if (done) return
    withTransform({ translate(dx, dy) }) {
        drawIntoCanvas { canvas ->
            val paint = Paint()
            paint.color = color
            if (applyBlur(paint, blur)) {
                canvas.drawPath(path, paint)
                done = true
            }
        }
        if (!done) {
            // Older Android: gaussian-weighted stacked strokes for a smooth, band-free fall-off.
            val steps = 24
            val base = color.alpha
            val sigma = steps / 2.6f
            var total = 0f
            val weights = FloatArray(steps) { i -> kotlin.math.exp(-(i * i) / (2f * sigma * sigma)).also { total += it } }
            drawPath(path, color.copy(alpha = base * 0.55f))
            for (i in steps - 1 downTo 0) {
                val w = blur * 2f * (i + 1) / steps
                drawPath(path, color.copy(alpha = (base * weights[i] / total).coerceIn(0f, 1f)), style = Stroke(width = w, join = StrokeJoin.Round))
            }
        }
    }
}

/** The node grown (or shrunk) by [s] on every side — used for shadow spread. */
fun Node.inflated(s: Float): Node {
    if (s == 0f) return this
    val nw = max(0.01f, w + 2 * s)
    val nh = max(0.01f, h + 2 * s)
    val base = if (points.isNotEmpty() || segs.isNotEmpty()) withSize(nw, nh) else copy(w = nw, h = nh)
    return base.copy(
        x = x - s, y = y - s,
        cornerRadius = if (cornerRadius > 0f) max(0f, cornerRadius + s) else 0f,
        cornerRadii = cornerRadii.map { if (it > 0f) max(0f, it + s) else it },
    )
}

private fun DrawScope.drawDropShadows(node: Node, fx: List<app.maket.model.Effect>, alpha: Float) {
    if (fx.none { it.visible && it.type == app.maket.model.EffectType.DROP_SHADOW && !it.shape }) return
    val draw: DrawScope.() -> Unit = {
        fx.forEach { e ->
            if (!e.visible || e.type != app.maket.model.EffectType.DROP_SHADOW || e.shape) return@forEach
            val color = e.color.toColor()
            drawShadowPath(node.inflated(e.spread).outline(), color.copy(alpha = color.alpha * alpha), e.blur, e.x, e.y)
        }
    }
    // Glass and frosted layers show what is behind them, not their own shadow (like Figma)
    if (fx.any { it.seesBackdrop() || it.visible && it.cut }) clipPath(node.outlineCached(), androidx.compose.ui.graphics.ClipOp.Difference) { draw() }
    else draw()
}

private fun DrawScope.drawInnerShadows(node: Node, path: Path, fx: List<app.maket.model.Effect>, alpha: Float) {
    fx.forEach { e ->
        if (!e.visible || e.type != app.maket.model.EffectType.INNER_SHADOW) return@forEach
        val color = e.color.toColor()
        val m = e.blur * 2f + abs(e.x) + abs(e.y) + abs(e.spread) + 16f
        val inv = Path().apply {
            addRect(Rect(node.x - m, node.y - m, node.x + node.w + m, node.y + node.h + m))
            addPath(node.inflated(-e.spread).outline())
            fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
        }
        clipPath(path) { drawShadowPath(inv, color.copy(alpha = color.alpha * alpha), e.blur, e.x, e.y) }
    }
}

private fun DrawScope.drawNoise(path: Path, fx: List<app.maket.model.Effect>, alpha: Float) {
    fx.forEach { e ->
        if (!e.visible || e.type != app.maket.model.EffectType.NOISE) return@forEach
        val tile = NoiseTiles.tile(e.size, e.density, e.color)
        val brush = androidx.compose.ui.graphics.ShaderBrush(androidx.compose.ui.graphics.ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
        drawPath(path, brush, alpha = alpha)
    }
}

/** Deterministic grain tiles for the Noise effect (128 × 128 world units, repeated). */
object NoiseTiles {
    private val cache = HashMap<String, ImageBitmap>()
    fun tile(size: Float, density: Float, color: Long): ImageBitmap {
        val cell = size.coerceIn(0.5f, 16f)
        val d = density.coerceIn(0f, 1f)
        val key = "$cell/$d/$color"
        return cache.getOrPut(key) {
            val px = 128
            val img = ImageBitmap(px, px)
            val canvas = androidx.compose.ui.graphics.Canvas(img)
            val paint = Paint().apply { this.color = color.toColor() }
            val rnd = kotlin.random.Random(7)
            val n = (px / cell).toInt().coerceAtLeast(1)
            for (i in 0 until n) for (j in 0 until n) {
                if (rnd.nextFloat() < d) {
                    paint.alpha = 0.35f + rnd.nextFloat() * 0.65f
                    canvas.drawRect(i * cell, j * cell, (i + 1) * cell, (j + 1) * cell, paint)
                }
            }
            if (cache.size > 32) cache.clear()
            img
        }
    }
}

/** World-space box covering a node and everything it paints (children of unclipped frames, groups). */
fun subtreeBounds(node: Node, tree: Map<String?, List<Node>>): Rect {
    if (node.has3d()) return node.solidBounds(subtreeBounds(node.flatFace(), tree)).inflate(node.effectReach())
    var r = node.bounds()
    if (node.type == NodeType.GROUP || (node.type == NodeType.FRAME && !node.clip)) {
        tree[node.id]?.forEach { k -> r = r.union(subtreeBounds(k, tree)) }
    }
    node.allEffects().filter { it.visible && it.type == app.maket.model.EffectType.DROP_SHADOW }.forEach { e ->
        val g = e.blur * 1.5f + abs(e.spread)
        r = r.union(Rect(r.left + e.x - g, r.top + e.y - g, r.right + e.x + g, r.bottom + e.y + g))
    }
    return r
}

private fun Rect.union(o: Rect) = Rect(min(left, o.left), min(top, o.top), max(right, o.right), max(bottom, o.bottom))

/** Background blur: what is already painted behind the shape, blurred, seen through it. */
internal fun DrawScope.drawBackgroundBlur(node: Node, path: Path, fx: List<app.maket.model.Effect>, tree: Map<String?, List<Node>>, env: RenderEnv) {
    if (env.inBackdrop) return
    val e = fx.firstOrNull { it.visible && it.type == app.maket.model.EffectType.BACKGROUND_BLUR && it.blur > 0f } ?: return
    val c = node.center()
    val history = env.drawn.size
    val area = node.paintBounds().inflate(e.blur * 3f + 2f)
    withTransform({
        rotate(node.rotation, c)
        clipPath(path)
        rotate(-node.rotation, c)
    }) {
        env.inBackdrop = true
        try {
            val key = env.backdropKey(history, area)
            val paint: DrawScope.() -> Unit = {
                if (env.background.alpha > 0f) drawRect(env.background, Offset(node.x - e.blur * 3f, node.y - e.blur * 3f), Size(node.w + e.blur * 6f, node.h + e.blur * 6f))
                with(env) { paintBehind(history, area, tree) }
            }
            if (!e.progressive) drawBlurredLayer(node.bounds(), e.blur, env.pixelScale, (if (env.cacheBackdrops) app.maket.platform.BackdropSlot(node.id, key, env.zooming) else null), clampEdges = true, content = paint)
            else drawProgressiveBlur(node, e, env, key, paint = paint)
        } finally {
            env.inBackdrop = false
        }
    }
}

/**
 * Progressive background blur (iOS bars, Figma's progressive blur): three blurs, a third, two thirds and all of the
 * radius, each faded in along the direction over its own stretch and covering the one before — the blur grows
 * smoothly from none to full. Each level's backdrop is cached like a plain blur, so it costs three blurs once.
 */
internal fun DrawScope.drawProgressiveBlur(node: Node, e: app.maket.model.Effect, env: RenderEnv, key: Any, tag: String = "", paint: DrawScope.() -> Unit) {
    val b = node.bounds()
    val s0 = (e.progStart / 100f).coerceIn(0f, 1f)
    val s1 = (e.progEnd / 100f).coerceIn(0f, 1f)
    fun at(f: Float): Offset = node.along(e.progDir, f)
    // Position along the direction, as a fraction of the layer: 0 = the clear end, 1 = the full end
    // (progStart / progEnd are measured from the full end like Figma's handles: 100 % = far side)
    val clear = 1f - s0
    val full = 1f - s1
    val levels = 3
    for (k in 1..levels) {
        val a = clear + (full - clear) * (k - 1) / levels
        val z = clear + (full - clear) * k / levels
        drawIntoCanvas { c ->
            c.saveLayer(b.inflate(1f), Paint())
            drawBlurredLayer(b, e.blur * k / levels, env.pixelScale, (if (env.cacheBackdrops) app.maket.platform.BackdropSlot(node.id + tag + "#p" + k, key, env.zooming) else null), clampEdges = true, content = paint)
            val brush = Brush.linearGradient(
                0f to Color.Transparent, 1f to Color.Black,
                start = at(a), end = at(if (abs(z - a) < 0.001f) a + 0.001f else z),
            )
            drawRect(brush, b.topLeft, b.size, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            c.restore()
        }
    }
}

/** The point [f] of the way to the side [dir] of the layer (0 top, 1 bottom, 2 left, 3 right), turned with it. */
internal fun Node.along(dir: Int, f: Float): Offset {
    val c = center(); val (x, y) = when (dir) { 1 -> 0f to h * (f - 0.5f); 2 -> w * (0.5f - f) to 0f; 3 -> w * (f - 0.5f) to 0f; else -> 0f to h * (0.5f - f) }
    if (rotation == 0f) return Offset(c.x + x, c.y + y)
    val r = rotation * (PI.toFloat() / 180f); val s = sin(r); val k = cos(r)
    return Offset(c.x + x * k - y * s, c.y + x * s + y * k)
}

/** Where between the clear and the blurred end each blur of a progressive one stands: every next one is twice as strong. */
private val FADES = floatArrayOf(0f, 0.125f, 0.25f, 0.5f, 1f)

/**
 * A layer that is sharp at one side and blurred at the other: the layer itself and four blurs of it, each seen most where
 * its strength belongs and fading into the next one; at any place their shares make a whole, so nothing gets darker or
 * thinner. [at]: a point of the way from the clear side to the blurred one. False: no blurs on this device.
 */
internal fun DrawScope.drawProgressiveLayerBlur(area: Rect, e: app.maket.model.Effect, pixelScale: Float, at: (Float) -> Offset, content: DrawScope.() -> Unit): Boolean {
    val all = area.inflate(e.blur * 1.5f + 2f)
    val clear = 1f - (e.progStart / 100f).coerceIn(0f, 1f); val full = (1f - (e.progEnd / 100f).coerceIn(0f, 1f)).let { if (abs(it - clear) < 0.001f) clear + 0.001f else it }
    val a = at(clear); val z = at(full)
    if (drawFadingBlur(area, e.blur, FADES, a, z, pixelScale, content)) return true
    var ok = true
    drawIntoCanvas { c ->
        c.saveLayer(all, Paint())
        for (k in FADES.indices) {
            val r = e.blur * FADES[k]
            c.saveLayer(all, Paint().apply { blendMode = androidx.compose.ui.graphics.BlendMode.Plus })
            if (r < 0.3f) content() else if (!drawBlurredLayer(area, r, pixelScale, content = content)) { ok = false; content() }
            val stops = listOfNotNull(
                (if (k == 0) null else FADES[k - 1] to Color.Transparent), FADES[k] to Color.Black, (if (k == FADES.lastIndex) null else FADES[k + 1] to Color.Transparent),
            ).toTypedArray()
            drawRect(Brush.linearGradient(*stops, start = a, end = z), all.topLeft, all.size, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            c.restore()
        }
        c.restore()
    }
    return ok
}

/** Liquid Glass (Figma's Glass effect): what is behind, frosted, bent through the rim and lit. Fills and strokes go on top. */
internal fun DrawScope.drawGlass(node: Node, path: Path?, fx: List<app.maket.model.Effect>, tree: Map<String?, List<Node>>, env: RenderEnv, alpha: Float, plane: GlassPlane? = null) {
    if (env.inBackdrop) return
    val e = fx.firstOrNull { it.visible && it.type == app.maket.model.EffectType.GLASS } ?: return
    val minHalf = min(node.w, node.h) / 2f
    val depth = e.depth.coerceAtLeast(0f)
    val bevel = min(minHalf, depth + (e.splay / 100f).coerceIn(0f, 1f) * max(0f, minHalf - depth)).coerceAtLeast(0.5f)
    val layout = if (node.type == NodeType.TEXT) env.measurer.layoutNodeCached(node) else null
    val rrect = node.glassRRect()
    if (rrect != null) {
        drawGlassOver(node, path, e, tree, env, alpha, null, rrect, layout, plane)
        return
    }
    // Largest shift through the rim: a lens as strong as the rim is deep (folds are eased off in the mask)
    val amount = (e.refraction / 100f).coerceIn(0f, 1f) * bevel * 1.6f
    val key = Triple(node.copy(id = "", name = "", x = 0f, y = 0f, rotation = 0f, opacity = 1f, fills = emptyList(), strokes = emptyList(), effects = emptyList(), shadow = null, locked = false, visible = true, interactions = emptyList(), libProps = emptyMap()), bevel, amount)
    val sized = GlassMasks.getLive(node.id, key, node.w, node.h, bevel, amount) {
        if (layout != null) {
            flipped(node.flipX, node.flipY, Offset(node.w / 2f, node.h / 2f)) {
                drawText(layout, color = Color.Black, topLeft = Offset(0f, -layout.slack(node)), shadow = androidx.compose.ui.graphics.Shadow.None, drawStyle = androidx.compose.ui.graphics.drawscope.Fill)
            }
        } else if (path != null) {
            translate(-node.x, -node.y) { drawPath(path, Color.Black) }
        }
    } ?: return
    drawGlassOver(node, path, e, tree, env, alpha, sized, null, layout, plane)
}

/** The inverse of a 3 × 3 homography (row by row), null when it squeezes the plane into a line. */
internal fun inverted3x3(f: FloatArray): FloatArray? {
    val det = f[0] * (f[4] * f[8] - f[5] * f[7]) - f[1] * (f[3] * f[8] - f[5] * f[6]) + f[2] * (f[3] * f[7] - f[4] * f[6])
    if (abs(det) < 1e-6f) return null
    val o = floatArrayOf(
        f[4] * f[8] - f[5] * f[7], f[2] * f[7] - f[1] * f[8], f[1] * f[5] - f[2] * f[4],
        f[5] * f[6] - f[3] * f[8], f[0] * f[8] - f[2] * f[6], f[2] * f[3] - f[0] * f[5],
        f[3] * f[7] - f[4] * f[6], f[1] * f[6] - f[0] * f[7], f[0] * f[4] - f[1] * f[3],
    )
    for (i in o.indices) o[i] /= det
    return o
}

/** Where the glass of a layer turned in 3D lies: the [shape] it covers on screen and the way between the screen and its plane. */
internal class GlassPlane(val shape: Path, val box: Rect, val maps: FloatArray)

/**
 * A rectangle, rounded rectangle, capsule or circle as AndroidLiquidGlass draws it: half size, then the radii
 * (top left, top right, bottom right, bottom left), each no more than half the short side. Null for any other outline.
 */
private fun Node.glassRRect(): FloatArray? {
    val hw = w / 2f
    val hh = h / 2f
    if (hw < 0.5f || hh < 0.5f) return null
    val lim = min(hw, hh)
    return when (type) {
        NodeType.RECT, NodeType.FRAME, NodeType.IMAGE -> {
            var r = FloatArray(4) { radiusAt(it).coerceIn(0f, lim) }
            if (flipX) r = floatArrayOf(r[1], r[0], r[3], r[2])
            if (flipY) r = floatArrayOf(r[3], r[2], r[1], r[0])
            floatArrayOf(hw, hh, r[0], r[1], r[2], r[3])
        }
        NodeType.ELLIPSE -> if (abs(w - h) < 0.01f && arcSweep >= 359.99f && arcRatio <= 0f) floatArrayOf(hw, hh, lim, lim, lim, lim) else null
        else -> null
    }
}

private fun DrawScope.drawGlassOver(
    node: Node, path: Path?, e: app.maket.model.Effect, tree: Map<String?, List<Node>>, env: RenderEnv, alpha: Float,
    sized: GlassMasks.Sized?, rrect: FloatArray?, layout: TextLayoutResult?, plane: GlassPlane? = null,
) {
    val minHalf = min(node.w, node.h) / 2f
    val depth = e.depth.coerceAtLeast(0f)
    val bevel = min(minHalf, depth + (e.splay / 100f).coerceIn(0f, 1f) * max(0f, minHalf - depth)).coerceAtLeast(0.5f)
    val mask = sized?.mask
    // A mask made for another size (while the layer animates) is stretched over this box
    val kx = if (sized != null) node.w / sized.w0 else 1f
    val ky = if (sized != null) node.h / sized.h0 else 1f
    val px = mask?.px ?: 1f
    val c = node.center()
    val rad = node.rotation * (PI.toFloat() / 180f)
    val cs = cos(rad)
    val sn = sin(rad)
    val la = e.angle * (PI.toFloat() / 180f)
    val refr = (e.refraction / 100f).coerceIn(0f, 1f)
    val spec = app.maket.platform.GlassSpec(
        mask = mask, maskX = node.x + (mask?.originX ?: 0f) * kx, maskY = node.y + (mask?.originY ?: 0f) * ky, maskSX = 1f / (px * kx), maskSY = 1f / (px * ky),
        centerX = c.x, centerY = c.y, cos = cs, sin = sn,
        bevel = bevel,
        // AndroidLiquidGlass bends by up to twice the rim's height (lens(12dp, 24dp)); the baked mask eases folds off at 1.6
        refraction = refr * bevel * (if (rrect != null) 2f else 1.6f),
        dispersion = (e.dispersion / 100f).coerceIn(0f, 1f),
        lightX = sin(la), lightY = -cos(la), light = (e.light / 100f).coerceIn(0f, 1f), frost = e.blur.coerceAtLeast(0f),
        highlight = (e.highlight / 100f).coerceIn(0f, 2f), rimWidth = e.rimWidth.coerceIn(0.25f, 8f), glow = (e.glow / 100f).coerceIn(0f, 2f),
        rrect = rrect,
        chromatic = if (rrect != null) (e.dispersion / 50f).coerceIn(0f, 1f) else 0f,
        saturation = if (rrect != null) 1.5f else 1f,
        plane = plane?.maps,
    )
    // Axis-aligned box around the (rotated) layer
    val hw = node.w / 2f
    val hh = node.h / 2f
    val ex = abs(hw * cs) + abs(hh * sn)
    val ey = abs(hw * sn) + abs(hh * cs)
    val region = plane?.box?.inflate(1f) ?: Rect(c.x - ex - 1f, c.y - ey - 1f, c.x + ex + 1f, c.y + ey + 1f)
    val history = env.drawn.size
    val area = region.inflate(spec.frost * 3f + 2f)
    val behind: DrawScope.() -> Unit = {
        if (env.background.alpha > 0f) drawRect(env.background, Offset(area.left, area.top), Size(area.width, area.height))
        with(env) { paintBehind(history, area, tree) }
    }
    val paint: DrawScope.() -> Unit = {
        env.inBackdrop = true
        try {
            val slot = if (env.cacheBackdrops) app.maket.platform.BackdropSlot(if (plane != null) node.id + "#plane" else node.id, env.backdropKey(history, area), env.zooming) else null
            val ok = drawGlassLayer(region, spec, env.pixelScale, slot, behind)
            if (!ok) {
                // No shader here (older Android, software canvas): frosted backdrop and a painted rim
                if (!drawBlurredLayer(region, spec.frost, env.pixelScale, slot, content = behind)) behind()
                if (path != null && plane == null) rot(node.rotation, c) {
                    val lx = spec.lightX * hw
                    val ly = spec.lightY * hh
                    val l = spec.light
                    val brush = Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.9f * l), 0.35f to Color.White.copy(alpha = 0f),
                        0.65f to Color.White.copy(alpha = 0f), 1f to Color.White.copy(alpha = 0.5f * l),
                        start = Offset(c.x + lx, c.y + ly), end = Offset(c.x - lx, c.y - ly),
                    )
                    drawPath(path, brush, style = Stroke(width = 3f))
                }
            }
        } finally {
            env.inBackdrop = false
        }
    }
    val faded: DrawScope.() -> Unit = {
        if (alpha < 0.999f) drawIntoCanvas { cv ->
            val fade = Paint()
            fade.alpha = alpha
            cv.saveLayer(region, fade)
            paint()
            cv.restore()
        } else paint()
    }
    if (plane != null) clipPath(plane.shape) { faded() }
    else if (layout != null) {
        // Text: keep the glass only where the letters are
        drawIntoCanvas { cv ->
            cv.saveLayer(region, Paint())
            faded()
            cv.saveLayer(region, Paint().apply { blendMode = androidx.compose.ui.graphics.BlendMode.DstIn })
            rot(node.rotation, c) { flipped(node.flipX, node.flipY, c) {
                drawText(layout, color = Color.Black, topLeft = Offset(node.x, node.y - layout.slack(node)), shadow = androidx.compose.ui.graphics.Shadow.None, drawStyle = androidx.compose.ui.graphics.drawscope.Fill)
            } }
            cv.restore()
            cv.restore()
        }
    } else if (path != null) {
        withTransform({
            rotate(node.rotation, c)
            clipPath(path)
            rotate(-node.rotation, c)
        }) { faded() }
    }
}

/**
 * Glass of a 3D body: what is behind it, frosted and bent by [mask] (the body's own surface as it is turned now) by up
 * to [reach]. Its lights are painted by the body itself, on top.
 */
internal fun DrawScope.drawSolidGlass(node: Node, outline: Path, box: Rect, mask: app.maket.platform.GlassMask, reach: Float, e: app.maket.model.Effect, tree: Map<String?, List<Node>>, env: RenderEnv) {
    val spec = app.maket.platform.GlassSpec(
        mask = mask, maskX = mask.originX, maskY = mask.originY, centerX = box.center.x, centerY = box.center.y, cos = 1f, sin = 0f,
        bevel = 1000f, refraction = (e.refraction / 100f).coerceIn(0f, 1f) * reach * 1.6f, dispersion = (e.dispersion / 100f).coerceIn(0f, 1f),
        lightX = 0f, lightY = -1f, light = 0f, frost = e.blur.coerceAtLeast(0f), highlight = 0f, glow = 0f,
    )
    val region = box.inflate(1f)
    val area = region.inflate(spec.frost * 3f + 2f)
    val history = env.drawn.size
    val behind: DrawScope.() -> Unit = {
        if (env.background.alpha > 0f) drawRect(env.background, area.topLeft, area.size)
        with(env) { paintBehind(history, area, tree) }
    }
    clipPath(outline) {
        env.inBackdrop = true
        try {
            val slot = if (env.cacheBackdrops) app.maket.platform.BackdropSlot(node.id, env.backdropKey(history, area), env.zooming) else null
            if (!drawGlassLayer(region, spec, env.pixelScale, slot, behind) && !drawBlurredLayer(region, spec.frost, env.pixelScale, slot, content = behind)) behind()
        } finally { env.inBackdrop = false }
    }
}

/** Stroke ends: 0 none, 1 round, 2 square. Open paths default to round, as before. */
fun app.maket.model.StrokeStyle.effectiveCap(open: Boolean): Int = if (cap >= 0) cap else if (round || open) 1 else 0
/** Stroke corners: 0 miter, 1 round, 2 bevel. */
fun app.maket.model.StrokeStyle.effectiveJoin(open: Boolean): Int = if (join >= 0) join else if (round || open) 1 else 0

/** The stroke's gradient brush laid over [node]'s box, or null for a solid colour. */
fun app.maket.model.StrokeStyle.brush(node: Node?): Brush? {
    val p = paint ?: return null
    if (p.type == app.maket.model.FillType.SOLID || node == null) return null
    return p.brush(node)
}

/** What a stroke with a width of its own for each side covers: the room between two rounded boxes (Figma's strokes per side). */
fun Node.sidesBand(s: app.maket.model.StrokeStyle): Path {
    val out = when (s.align) { 1 -> 0f; 2 -> 1f; else -> 0.5f }
    val c = List(4) { i -> (cornerRadii.getOrNull(i)?.takeIf { it >= 0f } ?: cornerRadius).coerceIn(0f, min(w, h) / 2f) }
    val (t, r, b, l) = s.sides
    fun box(k: Float): androidx.compose.ui.geometry.RoundRect { // [k] times the widths out of the layer's edge
        val rect = Rect(x - l * k, y - t * k, max(x - l * k, x + w + r * k), max(y - t * k, y + h + b * k))
        fun corner(v: Float, a: Float, z: Float) = if (v <= 0f) androidx.compose.ui.geometry.CornerRadius.Zero else androidx.compose.ui.geometry.CornerRadius(max(0f, v + a * k), max(0f, v + z * k))
        return androidx.compose.ui.geometry.RoundRect(rect, corner(c[0], l, t), corner(c[1], r, t), corner(c[2], r, b), corner(c[3], l, b))
    }
    return Path().apply {
        fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
        // (smoothed corners: the layer's own outline stays the layer's own)
        if (s.align == 1) addPath(outline()) else addRoundRect(box(out))
        if (s.align == 2) addPath(outline()) else addRoundRect(box(out - 1f))
    }
}

/** Strokes with alignment (inside / center / outside), dashes, caps, joins and gradients. */
fun DrawScope.drawStrokeStyled(path: Path, s: app.maket.model.StrokeStyle, alpha: Float, open: Boolean, node: Node? = null) {
    if (!s.visible || s.width <= 0f) return
    if (s.sides.size == 4 && node != null) {
        val band = node.sidesBand(s)
        s.brush(node)?.let { drawPath(band, it, alpha = alpha) } ?: drawPath(band, s.color.toColor(), alpha = alpha)
        return
    }
    val effect = if (s.dash > 0f) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(s.dash, max(0.5f, if (s.gap > 0f) s.gap else s.dash))) else null
    val inside = !open && s.align == 1
    val outside = !open && s.align == 2
    val w = if (inside || outside) s.width * 2f else s.width
    val cap = when (s.effectiveCap(open)) { 1 -> StrokeCap.Round; 2 -> StrokeCap.Square; else -> StrokeCap.Butt }
    val join = when (s.effectiveJoin(open)) { 1 -> StrokeJoin.Round; 2 -> StrokeJoin.Bevel; else -> StrokeJoin.Miter }
    val style = Stroke(width = w, cap = cap, join = join, pathEffect = effect)
    val brush = s.brush(node)
    val line = node?.drawnTrim()?.let { path.trimmed(it).path } ?: path
    fun draw() = if (brush != null) drawPath(line, brush, alpha = alpha, style = style) else drawPath(line, s.color.toColor(), alpha = alpha, style = style)
    when {
        inside -> clipPath(path) { draw() }
        outside -> clipPath(path, androidx.compose.ui.graphics.ClipOp.Difference) { draw() }
        else -> draw()
    }
}

/** Figma-style arrow head: an open chevron at [tip], pointing from [from]. */
internal fun Node.curves(): Boolean = smooth || points.any { it.hasHandles }

private fun DrawScope.drawArrowHead(from: Offset, tip: Offset, s: app.maket.model.StrokeStyle, node: Node, alpha: Float) {
    val ang = atan2(tip.y - from.y, tip.x - from.x)
    val len = max(8f, s.width * 4f)
    val spread = 0.5f
    val p1 = Offset(tip.x - len * cos(ang - spread), tip.y - len * sin(ang - spread))
    val p2 = Offset(tip.x - len * cos(ang + spread), tip.y - len * sin(ang + spread))
    val head = Path().apply { moveTo(p1.x, p1.y); lineTo(tip.x, tip.y); lineTo(p2.x, p2.y) }
    val style = Stroke(s.width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val b = s.brush(node)
    if (b != null) drawPath(head, b, alpha = alpha, style = style) else drawPath(head, s.color.toColor(), alpha = alpha, style = style)
}

private fun DrawScope.drawFillsAndStrokes(node: Node, path: Path, alpha: Float, fx: List<app.maket.model.Effect>, env: RenderEnv? = null) {
    val isOpenPath = (node.type == NodeType.LINE) || (node.type == NodeType.PATH && !node.closed)
    if (!isOpenPath) {
        node.fills.forEach { f -> if (f.visible) drawFill(path, f, node, alpha, env) }
        drawNoise(path, fx, alpha)
        drawInnerShadows(node, path, fx, alpha)
    }
    node.strokes.forEach { s -> drawStrokeStyled(path, s, alpha, isOpenPath, node) }
    if ((node.type == NodeType.LINE || (node.type == NodeType.PATH && !node.closed)) && (node.arrowEnd || node.arrowStart) && node.points.size >= 2) {
        val stroke = node.strokes.firstOrNull { it.visible } ?: return
        // The head looks the way the line comes to its end, wherever that is now
        (node.drawnTrim() ?: if (node.curves()) app.maket.model.Trim() else null)?.let { t ->
            val p = path.trimmed(t)
            if (node.arrowEnd) p.head?.let { (a, b) -> drawArrowHead(a, b, stroke, node, alpha) }
            if (node.arrowStart) p.tail?.let { (a, b) -> drawArrowHead(a, b, stroke, node, alpha) }
            return
        }
        fun at(i: Int) = node.points[i].let { Offset(node.x + it.x, node.y + it.y) }
        if (node.arrowEnd) drawArrowHead(at(node.points.size - 2), at(node.points.lastIndex), stroke, node, alpha)
        if (node.arrowStart) drawArrowHead(at(1), at(0), stroke, node, alpha)
    }
}

fun DrawScope.drawImageNode(node: Node, env: RenderEnv, alpha: Float) {
    val adjust = node.photoAdjust
    val bmp = (if (node.video != null) env.videos?.picture(node.id) else null) ?: env.photo(node.imageId, adjust, node.chromaKey, node.chromaTol, node.chromaSoft)
    val filter = adjust.colorFilter()
    val a = alpha * node.imageOpacity.coerceIn(0f, 1f)
    clipPath(node.outlineCached()) {
        flipped(node.flipX, node.flipY, node.center()) {
            val box = Rect(node.x, node.y, node.x + node.w, node.y + node.h)
            if (bmp == null) drawRect(Color(0xFFE6E0E9), box.topLeft, box.size, alpha = a)
            else when (node.imageScale) {
                app.maket.model.ImageScale.STRETCH -> drawPhotoMode(bmp, box, 2, node.imageTurn, 1f, a, filter)
                app.maket.model.ImageScale.FIT -> drawPhotoMode(bmp, box, 1, node.imageTurn, 1f, a, filter)
                app.maket.model.ImageScale.TILE -> drawPhotoMode(bmp, box, 3, node.imageTurn, node.imageTile, a, filter)
                app.maket.model.ImageScale.CROP ->
                    if (node.imgW > 0f && node.imgH > 0f) drawPhoto(bmp, Rect(Offset(node.x + node.imgX, node.y + node.imgY), Size(node.imgW, node.imgH)), node.imageTurn, a, filter)
                    else drawPhotoMode(bmp, box, 0, node.imageTurn, 1f, a, filter)
                app.maket.model.ImageScale.FILL -> drawPhotoMode(bmp, box, 0, node.imageTurn, 1f, a, filter)
            }
        }
    }
}

internal fun app.maket.model.LayerBlend.toBlendMode(): androidx.compose.ui.graphics.BlendMode = when (this) {
    app.maket.model.LayerBlend.NORMAL -> androidx.compose.ui.graphics.BlendMode.SrcOver
    app.maket.model.LayerBlend.DARKEN -> androidx.compose.ui.graphics.BlendMode.Darken
    app.maket.model.LayerBlend.MULTIPLY -> androidx.compose.ui.graphics.BlendMode.Multiply
    app.maket.model.LayerBlend.COLOR_BURN -> androidx.compose.ui.graphics.BlendMode.ColorBurn
    app.maket.model.LayerBlend.LIGHTEN -> androidx.compose.ui.graphics.BlendMode.Lighten
    app.maket.model.LayerBlend.SCREEN -> androidx.compose.ui.graphics.BlendMode.Screen
    app.maket.model.LayerBlend.COLOR_DODGE -> androidx.compose.ui.graphics.BlendMode.ColorDodge
    app.maket.model.LayerBlend.OVERLAY -> androidx.compose.ui.graphics.BlendMode.Overlay
    app.maket.model.LayerBlend.SOFT_LIGHT -> androidx.compose.ui.graphics.BlendMode.Softlight
    app.maket.model.LayerBlend.HARD_LIGHT -> androidx.compose.ui.graphics.BlendMode.Hardlight
    app.maket.model.LayerBlend.DIFFERENCE -> androidx.compose.ui.graphics.BlendMode.Difference
    app.maket.model.LayerBlend.EXCLUSION -> androidx.compose.ui.graphics.BlendMode.Exclusion
    app.maket.model.LayerBlend.HUE -> androidx.compose.ui.graphics.BlendMode.Hue
    app.maket.model.LayerBlend.SATURATION -> androidx.compose.ui.graphics.BlendMode.Saturation
    app.maket.model.LayerBlend.COLOR -> androidx.compose.ui.graphics.BlendMode.Color
    app.maket.model.LayerBlend.LUMINOSITY -> androidx.compose.ui.graphics.BlendMode.Luminosity
}

/**
 * Draws siblings in order. A visible mask layer is not painted itself: everything above it
 * in the same parent is clipped to its outline.
 */
fun DrawScope.drawNodes(list: List<Node>, tree: Map<String?, List<Node>>, env: RenderEnv, parentAlpha: Float = 1f) {
    var i = 0
    while (i < list.size) {
        val n = list[i]
        if (n.isMask && n.visible) {
            val rest = list.subList(i + 1, list.size)
            if (rest.isEmpty()) return
            if (n.masksSoftly(tree)) {
                // What the mask is made of counts, not only its outline: letters, a fade, a picture, several shapes
                val box = env.subtreePaint(n, tree).inflate(1f)
                drawIntoCanvas { cv ->
                    cv.saveLayer(box, Paint())
                    clipRect(box.left, box.top, box.right, box.bottom) { drawNodes(rest, tree, env, parentAlpha) }
                    cv.saveLayer(box, Paint().apply { blendMode = androidx.compose.ui.graphics.BlendMode.DstIn })
                    val was = env.inBackdrop
                    env.inBackdrop = true
                    try { drawNode(n, tree, env) } finally { env.inBackdrop = was }
                    cv.restore()
                    cv.restore()
                }
                return
            }
            val c = n.center()
            val clip = if (n.type == NodeType.TEXT || n.type == NodeType.GROUP || n.type == NodeType.FRAME && tree[n.id].orEmpty().isNotEmpty())
                Path().apply { addRect(subtreeBounds(n, tree)) } else n.outlineCached()
            val grown = n.pose?.takeIf { it.scales }; val pivot = n.pivot()
            if (grown != null && (abs(grown.sx) < 0.0005f || abs(grown.sy) < 0.0005f)) return
            withTransform({
                rotate(n.rotation, c)
                if (grown != null) { val q = app.maket.model.rotatePoint(pivot, c, -n.rotation); scale(grown.sx, grown.sy, q); clipPath(clip); scale(1f / grown.sx, 1f / grown.sy, q) } else clipPath(clip)
                rotate(-n.rotation, c)
            }) {
                drawNodes(rest, tree, env, parentAlpha)
            }
            return
        }
        drawNode(n, tree, env, parentAlpha)
        i++
    }
}

/** A mask that isn't one plain opaque shape. (One with no paint at all masks by its outline.) */
internal fun Node.masksSoftly(tree: Map<String?, List<Node>>): Boolean {
    if (pose?.let { it.alpha < 0.999f || it.blur > 0.3f || it.seen != null || it.text.isNotEmpty() } == true) return true
    if (has3d() && !onlyScaled()) return false
    val paints = fills.filter { it.visible }; val lines = strokes.filter { it.visible && it.width > 0f }
    if (isContainer) return tree[id].orEmpty().any { it.visible }
    if (type == NodeType.TEXT || type == NodeType.IMAGE && imageId != null) return true
    if (paints.isEmpty() && lines.isEmpty()) return false
    return shown < 0.999f || lines.isNotEmpty() || effects.any { it.visible } ||
        paints.none { f -> f.opacity > 0.999f && if (f.type == app.maket.model.FillType.SOLID) f.color ushr 24 == 0xFFL else f.stops.isNotEmpty() && f.stops.all { it.color ushr 24 == 0xFFL } }
}

/** The layers of a frame; pulled past its end, what scrolls is stretched away from that end and what is fixed isn't. */
private fun DrawScope.drawKids(frame: Node, kids: List<Node>, tree: Map<String?, List<Node>>, env: RenderEnv, alpha: Float) {
    val s = env.stretches[frame.id]
    if (s == null || s.x == 1f && s.y == 1f) { drawNodes(kids, tree, env, alpha); return }
    val pivot = Offset(if (s.fromRight) frame.x + frame.w else frame.x, if (s.fromBottom) frame.y + frame.h else frame.y)
    var i = 0
    while (i < kids.size) {
        val fixed = kids[i].scrollFixed
        var j = i + 1
        while (j < kids.size && kids[j].scrollFixed == fixed) j++
        val run = kids.subList(i, j)
        if (fixed) drawNodes(run, tree, env, alpha) else withTransform({ scale(s.x, s.y, pivot) }) { drawNodes(run, tree, env, alpha) }
        i = j
    }
}

/**
 * Everything a layer can paint, in world space: its box (turned, if rotated) plus room for strokes,
 * shadows and blur. Generous on purpose — it only decides what is certainly off screen.
 */
fun Node.paintBounds(): Rect {
    (cachedPaint as? Rect)?.let { return it }
    return paintBoundsRaw().also { cachedPaint = it }
}

/** How far a layer's effects reach beyond it. */
internal fun Node.effectReach(): Float = allEffects().filter { it.visible }.maxOfOrNull { it.blur * 3f + abs(it.x) + abs(it.y) + abs(it.spread) + 4f } ?: 2f

private fun Node.paintBoundsRaw(): Rect {
    if (has3d()) return solidBounds(flatFace().paintBounds()).inflate(effectReach())
    val box = if (rotation == 0f) Rect(x, y, x + w, y + h) else {
        val c = center()
        val r = kotlin.math.hypot(w, h) / 2f
        Rect(c.x - r, c.y - r, c.x + r, c.y + r)
    }
    var m = 2f
    for (s in strokes) if (s.visible) m = max(m, s.width * 2f + 2f)
    if (type == NodeType.LINE || type == NodeType.PATH) m += 24f // arrow heads, round caps
    for (e in allEffects()) if (e.visible) m = max(m, e.blur * 3f + abs(e.x) + abs(e.y) + abs(e.spread) + 4f)
    if (type == NodeType.TEXT) m += max(w, h) * 0.1f + 8f // italics and tall glyphs can spill out
    return box.inflate(m)
}

/** [rotate], skipped when there's nothing to turn (most layers): no canvas save/restore per layer. */
private inline fun DrawScope.rot(degrees: Float, pivot: Offset, block: DrawScope.() -> Unit) {
    if (degrees == 0f) block() else rotate(degrees, pivot, block)
}

/** Mirroring, skipped when the layer isn't flipped. */
private inline fun DrawScope.flipped(x: Boolean, y: Boolean, pivot: Offset, block: DrawScope.() -> Unit) {
    if (!x && !y) block() else scale(if (x) -1f else 1f, if (y) -1f else 1f, pivot, block)
}

/** Draws [node] and its subtree. [tree] maps parent id to ordered children. */
/**
 * Colour looks on top of a layer (photos included), kept inside its own pixels: the layer is drawn into its own
 * buffer, the tint / light is painted over it with its blend mode, then everything outside the layer's alpha is cut
 * away by drawing the layer once more as a mask (DstIn).
 */
internal fun DrawScope.drawRecoloured(node: Node, area: Rect, looks: List<app.maket.model.Effect>, alpha: Float, body: DrawScope.() -> Unit) {
    if (area.width <= 0f || area.height <= 0f) { body(); return }
    drawIntoCanvas { c ->
        c.saveLayer(area, Paint())
        body()
        val c0 = node.center()
        for (e in looks) {
            val strength = (e.light / 100f).coerceIn(0f, 1f) * alpha
            if (strength <= 0.001f) continue
            // Gradient direction across the layer's own box (turned with it): angle 0 = from the top
            val a = (e.angle) * (PI.toFloat() / 180f)
            val dir = Offset(kotlin.math.sin(a), -kotlin.math.cos(a))
            val r = node.rotation * (PI.toFloat() / 180f)
            val wd = Offset(dir.x * cos(r) - dir.y * sin(r), dir.x * sin(r) + dir.y * cos(r))
            val reach = (abs(wd.x) * node.w + abs(wd.y) * node.h) / 2f
            val from = c0 + wd * reach
            val to = c0 - wd * reach
            if (e.type == app.maket.model.EffectType.FILTER) {
                drawFilter(e, area, c0, node, strength)
            } else if (e.type == app.maket.model.EffectType.TINT && e.mode >= 4) {
                // Adjustments: invert (difference with white), black & white (no saturation), sepia (B&W, then a warm tone)
                when (e.mode) {
                    4 -> drawRect(Color.White, area.topLeft, area.size, alpha = strength, blendMode = androidx.compose.ui.graphics.BlendMode.Difference)
                    5 -> drawRect(Color(0.5f, 0.5f, 0.5f), area.topLeft, area.size, alpha = strength, blendMode = androidx.compose.ui.graphics.BlendMode.Saturation)
                    else -> {
                        drawRect(Color(0.5f, 0.5f, 0.5f), area.topLeft, area.size, alpha = strength, blendMode = androidx.compose.ui.graphics.BlendMode.Saturation)
                        drawRect(Color(0xFFA0723C), area.topLeft, area.size, alpha = strength * 0.85f, blendMode = androidx.compose.ui.graphics.BlendMode.Color)
                    }
                }
            } else if (e.type == app.maket.model.EffectType.TINT) {
                val col = e.color.toColor()
                val col2 = if ((e.color2 ushr 24) == 0L) col else e.color2.toColor()
                val brush = Brush.linearGradient(listOf(col, col2), from, to)
                val bm = when (e.mode) {
                    1 -> androidx.compose.ui.graphics.BlendMode.Multiply
                    2 -> androidx.compose.ui.graphics.BlendMode.Overlay
                    3 -> androidx.compose.ui.graphics.BlendMode.SrcAtop
                    else -> androidx.compose.ui.graphics.BlendMode.Color
                }
                drawRect(brush, area.topLeft, area.size, alpha = strength, blendMode = bm)
            } else {
                // Light: a lit side and a shaded side, softened toward the middle by [spread] (0..100 %)
                val lit = e.color.toColor().copy(alpha = 1f)
                val shade = if ((e.color2 ushr 24) == 0L) Color.Black else e.color2.toColor().copy(alpha = 1f)
                val soft = (e.spread / 100f).coerceIn(0f, 1f)
                val mid = Color(0.5f, 0.5f, 0.5f)
                val stops = arrayOf(0f to lit, (0.5f * soft).coerceAtLeast(0.001f) to androidx.compose.ui.graphics.lerp(lit, mid, soft), 0.5f to mid, (1f - 0.5f * soft).coerceAtMost(0.999f) to androidx.compose.ui.graphics.lerp(shade, mid, soft), 1f to shade)
                val bm = when (e.mode) {
                    1 -> androidx.compose.ui.graphics.BlendMode.Hardlight
                    2 -> androidx.compose.ui.graphics.BlendMode.Screen
                    else -> androidx.compose.ui.graphics.BlendMode.Overlay
                }
                val brush = if (e.mode == 2) Brush.linearGradient(listOf(lit, Color.Black), from, to) else Brush.linearGradient(*stops, start = from, end = to)
                drawRect(brush, area.topLeft, area.size, alpha = strength, blendMode = bm)
            }
        }
        // Keep it inside the layer: what the layer covers stays, the rest goes
        c.saveLayer(area, Paint().apply { blendMode = androidx.compose.ui.graphics.BlendMode.DstIn })
        body()
        c.restore()
        c.restore()
    }
}

/** Filter modes, in the order the editor lists them. */
object Filters {
    const val VIGNETTE = 0; const val BRIGHTEN = 1; const val DARKEN = 2; const val WARM = 3; const val COOL = 4
    const val MATTE = 5; const val GLOSS = 6; const val SCANLINES = 7; const val DUOTONE = 8; const val VINTAGE = 9
    const val CONTRAST = 10; const val NIGHT = 11; const val DREAM = 12; const val STRIPES = 13
}

/** One filter over the layer's pixels (the caller keeps it inside them). */
private fun DrawScope.drawFilter(e: app.maket.model.Effect, area: Rect, c0: Offset, node: Node, k: Float) {
    val bm = androidx.compose.ui.graphics.BlendMode
    val r = kotlin.math.hypot(node.w, node.h) / 2f
    fun vignette(a: Float) = drawRect(Brush.radialGradient(0f to Color.Transparent, 0.55f to Color.Transparent, 1f to Color.Black, center = c0, radius = r.coerceAtLeast(1f)), area.topLeft, area.size, alpha = a, blendMode = bm.Multiply)
    fun gray(a: Float) = drawRect(Color(0.5f, 0.5f, 0.5f), area.topLeft, area.size, alpha = a, blendMode = bm.Saturation)
    when (e.mode) {
        Filters.VIGNETTE -> vignette(k)
        Filters.BRIGHTEN -> drawRect(Color.White, area.topLeft, area.size, alpha = k * 0.45f, blendMode = bm.Softlight).also { drawRect(Color.White, area.topLeft, area.size, alpha = k * 0.18f, blendMode = bm.Screen) }
        Filters.DARKEN -> drawRect(Color(0xFF202020), area.topLeft, area.size, alpha = k * 0.5f, blendMode = bm.Multiply)
        Filters.WARM -> drawRect(Color(0xFFFF9E40), area.topLeft, area.size, alpha = k * 0.35f, blendMode = bm.Overlay)
        Filters.COOL -> drawRect(Color(0xFF3D8BFF), area.topLeft, area.size, alpha = k * 0.35f, blendMode = bm.Overlay)
        Filters.MATTE -> drawRect(Color(0xFF3A3640), area.topLeft, area.size, alpha = k * 0.8f, blendMode = bm.Lighten)
        Filters.GLOSS -> {
            // A soft shine on the top half, like a glossy sticker
            val top = Offset(c0.x, node.y); val mid = Offset(c0.x, node.y + node.h * 0.55f)
            drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.08f), Color.Transparent), top, mid), area.topLeft, area.size, alpha = k, blendMode = bm.Screen)
        }
        Filters.SCANLINES, Filters.STRIPES -> {
            val step = if (e.mode == Filters.SCANLINES) 3f else 8f
            var y = area.top
            while (y < area.bottom) {
                drawRect(Color.Black, Offset(area.left, y), androidx.compose.ui.geometry.Size(area.width, step / 3f), alpha = k * 0.35f, blendMode = bm.Multiply)
                y += step
            }
        }
        Filters.DUOTONE -> {
            gray(1f * k)
            val dark = e.color.toColor().copy(alpha = 1f)
            val light = (if ((e.color2 ushr 24) == 0L) 0xFFFFE082 else e.color2).toColor().copy(alpha = 1f)
            drawRect(light, area.topLeft, area.size, alpha = k, blendMode = bm.Multiply)
            drawRect(dark, area.topLeft, area.size, alpha = k, blendMode = bm.Screen)
        }
        Filters.VINTAGE -> {
            gray(k * 0.6f)
            drawRect(Color(0xFFB07A3C), area.topLeft, area.size, alpha = k * 0.45f, blendMode = bm.Color)
            drawRect(Color(0xFF2A2018), area.topLeft, area.size, alpha = k * 0.6f, blendMode = bm.Lighten)
            vignette(k * 0.6f)
        }
        Filters.CONTRAST -> {
            drawRect(Color.Black, area.topLeft, area.size, alpha = k * 0.25f, blendMode = bm.Overlay)
            drawRect(Color.White, area.topLeft, area.size, alpha = k * 0.12f, blendMode = bm.Softlight)
        }
        Filters.NIGHT -> {
            gray(k * 0.5f)
            drawRect(Color(0xFF1B2A6B), area.topLeft, area.size, alpha = k * 0.55f, blendMode = bm.Multiply)
            drawRect(Color(0xFF7FA8FF), area.topLeft, area.size, alpha = k * 0.15f, blendMode = bm.Screen)
        }
        else -> {
            // Dream: a soft pastel haze
            drawRect(Brush.linearGradient(listOf(Color(0xFFFFB3E6), Color(0xFFB3E5FF)), Offset(node.x, node.y), Offset(node.x + node.w, node.y + node.h)), area.topLeft, area.size, alpha = k * 0.4f, blendMode = bm.Screen)
            drawRect(Color.White, area.topLeft, area.size, alpha = k * 0.15f, blendMode = bm.Softlight)
        }
    }
}

/**
 * A stroke that follows the alpha of what [body] draws: the shape is stamped around a circle of the stroke's
 * reach (outside: its width, centre: half), tinted with the stroke colour, then the shape goes on top
 * (inside strokes are drawn over the shape's edge instead).
 */
private fun DrawScope.drawSilhouetteStrokes(area: Rect, strokes: List<app.maket.model.StrokeStyle>, alpha: Float, body: DrawScope.() -> Unit) {
    drawIntoCanvas { c ->
        for (s in strokes) {
            // Outside: the full width beyond the edge; centre and inside show half of it around the edge
            val reach = if (s.align == 2) s.width else s.width / 2f
            c.saveLayer(area, Paint())
            val steps = (12 + reach * 2f).toInt().coerceIn(12, 48)
            for (k in 0 until steps) {
                val a = k * 2f * PI.toFloat() / steps
                translate(cos(a) * reach, sin(a) * reach) { body() }
            }
            // Fill the ring's inside too, so thick strokes have no holes
            body()
            drawRect(s.color.toColor(), area.topLeft, area.size, alpha = alpha, blendMode = androidx.compose.ui.graphics.BlendMode.SrcIn)
            c.restore()
        }
        body()
    }
}

fun DrawScope.drawNode(node: Node, tree: Map<String?, List<Node>>, env: RenderEnv, parentAlpha: Float = 1f, scaled: Boolean = false, faded: Boolean = false, cut: Boolean = false) {
    if (!node.visible) return
    if (!scaled) env.scales[node.id]?.takeIf { it != 1f }?.let { k ->
        withTransform({ scale(k, k, node.center()) }) { drawNode(node, tree, env, parentAlpha, scaled = true) }
        return
    }
    // Off screen: a leaf, or a frame that clips its children, can be skipped whole; a group or an unclipped
    // frame when everything in it is off screen too
    // (what is behind a glass is recorded whole and kept: it mustn't miss what happened to be off screen just then)
    val view = if (env.inBackdrop) null else env.view
    if (view != null && node.blend == app.maket.model.LayerBlend.NORMAL) {
        val open = node.type == NodeType.GROUP || (node.type == NodeType.FRAME && !node.clip)
        if (!(if (open) env.subtreePaint(node, tree) else node.paintBounds()).overlaps(view)) return
    }
    if (node.onlyScaled()) {
        // Larger or smaller by its timeline: a canvas of that size, a plane of its own for what looks through
        val p = node.pose!!
        if (parentAlpha * node.shown <= 0.001f || abs(p.sx) < 0.0005f || abs(p.sy) < 0.0005f) return
        val at = node.pivot(); val flat = node.unscaled()
        withTransform({
            if (node.rotation != 0f) rotate(node.rotation, at)
            scale(p.sx, p.sy, at)
            if (node.rotation != 0f) rotate(-node.rotation, at)
        }) { drawNode(flat, tree, env.forFace(tree, node.plane(0f)), parentAlpha, scaled = true) }
        if (env.trackBackdrop && !env.inBackdrop) env.remember(node, node.backdropFrost(), inside = if (node.isContainer) descendants(node.id, tree) else emptyList())
        return
    }
    if (!cut) node.pose?.seen?.let { part ->
        if (node.depth > 0f || node.tiltX != 0f || node.tiltY != 0f) {
            // (of something turned, a part of what it covers on screen)
            val b = node.solidBounds(subtreeBounds(node.flatFace(), tree))
            val m = node.effectReach()
            fun side(k: Int, v: Float, whole: Float, out: Float) = if (v == whole) out else if (k % 2 == 0) b.left + b.width * v else b.top + b.height * v
            val l = side(0, part[0], 0f, b.left - m); val t = side(1, part[1], 0f, b.top - m); val r = side(2, part[2], 1f, b.right + m); val z = side(3, part[3], 1f, b.bottom + m)
            if (r > l && z > t) clipRect(l, t, r, z) { drawNode(node, tree, env, parentAlpha, scaled = true, faded = faded, cut = true) }
        } else seenPart(node, part) { drawNode(node, tree, env, parentAlpha, scaled = true, faded = faded, cut = true) }
        return
    }
    if (node.has3d()) {
        drawNode3d(node, tree, env, parentAlpha)
        // What looks through later layers sees the finished object
        if (env.trackBackdrop && !env.inBackdrop) env.remember(node, node.backdropFrost(), inside = if (node.isContainer) descendants(node.id, tree) else emptyList())
        return
    }
    val alpha = (if (faded) parentAlpha else parentAlpha * node.shown).coerceIn(0f, 1f)
    if (alpha <= 0.001f) return
    // A see-through group or frame fades as a whole: its layers don't show through one another
    if (!faded && node.shown < 0.999f && node.isContainer && tree[node.id].orEmpty().let { k -> k.size > 1 || k.size == 1 && (k[0].isContainer || node.fills.any { it.visible }) }) {
        drawIntoCanvas { cv ->
            cv.saveLayer(env.subtreePaint(node, tree).inflate(2f), Paint().apply { this.alpha = node.shown.coerceIn(0f, 1f) })
            drawNode(node, tree, env, parentAlpha, scaled = true, faded = true, cut = true)
            cv.restore()
        }
        return
    }
    val fx = node.allEffects()
    val layerBlur = fx.firstOrNull { it.visible && it.type == app.maket.model.EffectType.LAYER_BLUR && it.blur > 0.3f }
    val body: DrawScope.() -> Unit = {
        if (layerBlur != null) {
            val paint: DrawScope.() -> Unit = { drawNodeBody(node, fx, tree, env, alpha) }
            if (layerBlur.progressive) drawProgressiveLayerBlur(subtreeBounds(node, tree), layerBlur, env.pixelScale, { node.along(layerBlur.progDir, it) }, paint)
            else if (!drawBlurredLayer(subtreeBounds(node, tree), layerBlur.blur, env.pixelScale, content = paint)) paint()
        } else drawNodeBody(node, fx, tree, env, alpha)
    }
    val looks = fx.filter { it.visible && (it.type == app.maket.model.EffectType.TINT || it.type == app.maket.model.EffectType.LIGHT || it.type == app.maket.model.EffectType.FILTER) }
    val recoloured: DrawScope.() -> Unit = if (looks.isEmpty()) body else ({ drawRecoloured(node, subtreeBounds(node, tree).inflate(2f), looks, alpha, body) })
    // Photos, PNGs and groups (an imported icon): the stroke traces their own outline, like Figma's stroke on vectors
    val outlines = if (node.type == NodeType.IMAGE || node.type == NodeType.GROUP) node.strokes.filter { it.visible && it.width > 0f } else emptyList()
    val flat: DrawScope.() -> Unit = if (outlines.isEmpty()) recoloured else ({
        drawSilhouetteStrokes(subtreeBounds(node, tree).inflate(outlines.maxOf { it.width } * 2f + 2f), outlines, alpha, recoloured)
    })
    val cast = if (node.type == NodeType.TEXT) emptyList() else fx.filter { it.visible && it.shape && it.type == app.maket.model.EffectType.DROP_SHADOW }
    val painted: DrawScope.() -> Unit = if (cast.isEmpty()) flat else ({
        // Shadows of what is seen of the layer: the same picture in the shadow's colour, blurred and moved
        val area = subtreeBounds(node, tree).inflate(node.effectReach())
        for (e in cast) withTransform({ translate(e.x, e.y) }) {
            val tinted: DrawScope.() -> Unit = {
                drawIntoCanvas { c ->
                    c.saveLayer(area, Paint().apply { colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(e.color.toColor(), androidx.compose.ui.graphics.BlendMode.SrcIn) })
                    recoloured()
                    c.restore()
                }
            }
            if (e.blur < 0.3f || !drawBlurredLayer(area, e.blur, env.pixelScale, content = tinted)) tinted()
        }
        flat()
    })
    if (node.blend != app.maket.model.LayerBlend.NORMAL) {
        drawIntoCanvas { c ->
            val p = Paint().apply { blendMode = node.blend.toBlendMode() }
            c.saveLayer(subtreeBounds(node, tree).inflate(4f), p)
            painted()
            c.restore()
        }
    } else painted()
    if (env.trackBackdrop && !env.inBackdrop && node.type != NodeType.GROUP && node.type != NodeType.FRAME) env.remember(node, node.backdropFrost(), inside = if (node.liveOf != null) env.liveParts(node, tree) else emptyList())
}

/** Paints [node] where it was designed, moved to where scrolling has carried it: its outline and all that is made from it stay the same. */
private inline fun DrawScope.fromHome(node: Node, block: DrawScope.(Node) -> Unit) {
    val h = node.home
    if (h == null) block(node) else withTransform({
        // (turned by its timeline as well)
        if (node.rotation != h.rotation) rotate(node.rotation - h.rotation, node.center())
        translate(node.x - h.x, node.y - h.y)
    }) { block(h) }
}

/** Paints a text laid out as [layout] at [tl]: its fills, then its strokes. [node] stands where the layout's own numbers count from. */
private fun DrawScope.drawTextPaint(layout: TextLayoutResult, tl: Offset, node: Node, fx: List<app.maket.model.Effect>, alpha: Float) {
    val sh = fx.firstOrNull { it.visible && it.type == app.maket.model.EffectType.DROP_SHADOW }?.let {
        // The mirror would flip the shadow too; keep it falling the same way as everywhere else
        androidx.compose.ui.graphics.Shadow(it.color.toColor(), Offset(if (node.flipX) -it.x else it.x, if (node.flipY) -it.y else it.y), it.blur)
    }
    val fills = node.fills.filter { it.visible }
    fills.forEachIndexed { i, f ->
        val b = if (f.type == app.maket.model.FillType.SOLID) null else f.brush(node)
        // Paragraph paint is sticky on Android: unset style/shadow keep the previous draw's values,
        // so every call states them explicitly (otherwise text stays outlined after a stroke draw)
        val shadow = (if (i == 0) sh else null) ?: androidx.compose.ui.graphics.Shadow.None
        if (b != null) drawText(layout, brush = b, topLeft = tl, alpha = alpha, shadow = shadow, drawStyle = androidx.compose.ui.graphics.drawscope.Fill)
        else drawText(layout, color = f.color.toColor(), topLeft = tl, alpha = alpha, shadow = shadow, drawStyle = androidx.compose.ui.graphics.drawscope.Fill)
    }
    val strokes = node.strokes.filter { it.visible && it.width > 0f }
    if (strokes.isNotEmpty()) {
        // Glyph outlines (especially of variable fonts) overlap; stroking them raw shows seams inside letters.
        // Stroke in a separate layer, then cut the letters' insides out of it: a clean outside stroke, like Figma.
        val maxW = strokes.maxOf { it.width }
        val bounds = androidx.compose.ui.geometry.Rect(
            tl.x - maxW * 2f, tl.y - maxW * 2f,
            tl.x + layout.size.width + maxW * 2f, tl.y + layout.size.height + maxW * 2f,
        )
        drawContext.canvas.saveLayer(bounds, androidx.compose.ui.graphics.Paint())
        strokes.forEach { s ->
            val st = Stroke(width = s.width * 2f, join = StrokeJoin.Round, cap = StrokeCap.Round)
            val sb = if (s.paint == null || s.paint.type == app.maket.model.FillType.SOLID) null else s.brush(node)
            if (sb != null) drawText(layout, brush = sb, topLeft = tl, alpha = alpha, shadow = androidx.compose.ui.graphics.Shadow.None, drawStyle = st)
            else drawText(layout, color = s.color.toColor(), topLeft = tl, alpha = alpha, shadow = androidx.compose.ui.graphics.Shadow.None, drawStyle = st)
        }
        // The letters, composited with DstOut, erase the stroke inside them
        drawContext.canvas.saveLayer(bounds, androidx.compose.ui.graphics.Paint().apply { blendMode = androidx.compose.ui.graphics.BlendMode.DstOut })
        drawText(layout, color = Color.Black, topLeft = tl, shadow = androidx.compose.ui.graphics.Shadow.None, drawStyle = androidx.compose.ui.graphics.drawscope.Fill)
        drawContext.canvas.restore()
        drawContext.canvas.restore()
    }
}

private fun DrawScope.drawNodeBody(node: Node, fx: List<app.maket.model.Effect>, tree: Map<String?, List<Node>>, env: RenderEnv, alpha: Float) {
    if (node.home != null && !node.isContainer && fx.none { it.visible && it.seesBackdrop() }) {
        fromHome(node) { drawNodeBody(it, fx, tree, env, alpha) }
        return
    }
    val c = node.center()
    when (node.type) {
        NodeType.GROUP -> {
            drawNodes(tree[node.id].orEmpty(), tree, env, alpha)
        }
        NodeType.FRAME -> {
            val path = node.outlineCached()
            drawBackgroundBlur(node, path, fx, tree, env)
            drawGlass(node, path, fx, tree, env, alpha)
            fromHome(node) { n ->
                val own = n.outlineCached()
                rot(n.rotation, n.center()) {
                    drawDropShadows(n, fx, alpha)
                    n.fills.forEach { f -> if (f.visible) drawFill(own, f, n, alpha, env) }
                    drawNoise(own, fx, alpha)
                    drawInnerShadows(n, own, fx, alpha)
                }
            }
            // The frame's own paint is part of what children with background blur see
            if (env.trackBackdrop && !env.inBackdrop) env.remember(node.faceOnly(), node.backdropFrost())
            val kids = tree[node.id].orEmpty()
            if (kids.isNotEmpty()) {
                val outerClip = env.clip
                if (node.clip && env.trackBackdrop && !env.inBackdrop) {
                    // What the frame lets through, for layers that look behind themselves later
                    val hw = node.w / 2f; val hh = node.h / 2f
                    val r = node.rotation * (PI.toFloat() / 180f)
                    val ex = abs(hw * cos(r)) + abs(hh * sin(r)); val ey = abs(hw * sin(r)) + abs(hh * cos(r))
                    val box = Rect(c.x - ex, c.y - ey, c.x + ex, c.y + ey)
                    env.clip = outerClip?.intersect(box) ?: box
                }
                if (node.clip) {
                    if (node.rotation == 0f && node.cornerRadius <= 0f && node.cornerRadii.none { it > 0f } && node.type == NodeType.FRAME) {
                        // A square, upright frame: a rectangle clip is far cheaper than a path clip
                        clipRect(node.x, node.y, node.x + node.w, node.y + node.h) { drawKids(node, kids, tree, env, alpha) }
                    } else withTransform({
                        rotate(node.rotation, c)
                        clipPath(path)
                        rotate(-node.rotation, c)
                    }) {
                        drawKids(node, kids, tree, env, alpha)
                    }
                } else {
                    drawKids(node, kids, tree, env, alpha)
                }
                env.clip = outerClip
            }
            if (node.strokes.isNotEmpty()) fromHome(node) { n ->
                rot(n.rotation, n.center()) { n.strokes.forEach { s -> drawStrokeStyled(n.outlineCached(), s, alpha, open = false, node = n) } }
            }
        }
        NodeType.TEXT -> {
            if (node.id == env.hiddenTextId) return
            drawGlass(node, null, fx, tree, env, alpha)
            rot(node.rotation, c) { flipped(node.flipX, node.flipY, c) {
                val layout = env.measurer.layoutNodeCached(node)
                val tl = Offset(node.x, node.y - layout.slack(node))
                val parts = node.pose?.text
                // (text brushes live in the layout's own coordinates)
                if (parts.isNullOrEmpty() || !drawTextParts(node, parts, layout, tl, fx, env, alpha) { l, at, own, a -> drawTextPaint(l, at, own, fx, a) }) drawTextPaint(layout, tl, node.copy(x = 0f, y = 0f), fx, alpha)
            } }
        }
        NodeType.IMAGE -> {
            val path = node.outlineCached()
            drawBackgroundBlur(node, path, fx, tree, env)
            drawGlass(node, path, fx, tree, env, alpha)
            rot(node.rotation, c) {
                drawDropShadows(node, fx, alpha)
                drawImageNode(node, env, alpha)
                drawNoise(path, fx, alpha)
                drawInnerShadows(node, path, fx, alpha)
                // The stroke follows the picture's own shape (a PNG's cut-out), drawn in drawNode
            }
        }
        else -> {
            val path = node.outlineCached()
            drawBackgroundBlur(node, path, fx, tree, env)
            drawGlass(node, path, fx, tree, env, alpha)
            rot(node.rotation, c) {
                drawDropShadows(node, fx, alpha)
                if (node.liveOf == null) drawFillsAndStrokes(node, path, alpha, fx, env) else {
                    node.fills.forEach { f -> if (f.visible) drawFill(path, f, node, alpha, env) }
                    drawLive(node, path, tree, env, alpha)
                    drawNoise(path, fx, alpha)
                    drawInnerShadows(node, path, fx, alpha)
                    node.strokes.forEach { s -> drawStrokeStyled(path, s, alpha, false, node) }
                }
            }
        }
    }
}

fun buildTree(nodes: List<Node>): Map<String?, List<Node>> = nodes.groupBy { it.parentId }

/** Sets every text layer's box to its measured size (auto width) or measured height (fixed width). */
fun fitTextNodes(list: List<Node>, m: TextMeasurer): List<Node> = list.map { n ->
    if (n.type != NodeType.TEXT) n
    else {
        val r = m.layoutNodeCached(n)
        val nw = if (n.autoWidth) r.size.width.toFloat() else n.w
        val nh = r.tall(n)
        if (nw != n.w || nh != n.h) n.copy(w = nw, h = nh) else n
    }
}

fun app.maket.model.Document.withFittedTexts(m: TextMeasurer): app.maket.model.Document =
    copy(pages = pages.map { p -> p.copy(nodes = fitTextNodes(p.nodes, m).normalized()) })
