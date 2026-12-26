// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.maket.model.Cut
import app.maket.model.DeviceKind
import app.maket.model.DeviceSpec
import app.maket.model.Fold
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.bounds
import app.maket.model.laptop
import app.maket.model.newId
import app.maket.model.scaledContent
import app.maket.model.title
import app.maket.model.unionBounds
import app.maket.platform.encodePng
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/*
 * Device mockups: a neutral body around every screen the app knows, drawn from the device's own numbers — the size of
 * the screen, its corners, the border and what is cut out — and put on the canvas as a PNG at the screen's full
 * resolution with a see-through screen. The bodies are this app's own plain ones: no maker's marks, one set of finishes.
 */

/** What the body is made of. */
enum class MockFinish(val key: String, private val en: String, private val ru: String, val dark: Color, val light: Color, val glass: Color) {
    GRAPHITE("graphite", "Graphite", "Графит", Color(0xFF1D1D20), Color(0xFF8E8E96), Color(0xFF050506)),
    SILVER("silver", "Silver", "Серебро", Color(0xFF8C8D93), Color(0xFFFBFBFD), Color(0xFF050506)),
    SAND("sand", "Sand", "Песок", Color(0xFF8B7355), Color(0xFFF8EBD8), Color(0xFF050506)),
    BLUE("blue", "Blue", "Синий", Color(0xFF25344C), Color(0xFFA6BBDA), Color(0xFF050506)),
    CLAY("clay", "White clay", "Белая глина", Color(0xFFDADAE0), Color(0xFFFFFFFF), Color(0xFFF3F3F6));

    val title: String get() = tr(en, ru)
}

/** Border left, top, right and bottom of the screen. */
private val DeviceSpec.sides: FloatArray get() = floatArrayOf(border, border + bars, border, border + bars + if (laptop) 6f else 0f)

/** The body without buttons and feet, around a screen whose top left is at 0, 0. */
private fun DeviceSpec.body(): Rect = sides.let { Rect(-it[0], -it[1], w + it[2], h + it[3]) }

/** Everything a mockup takes up, around a screen whose top left is at 0, 0. */
fun DeviceSpec.mockBounds(): Rect {
    val b = body()
    return when {
        laptop -> Rect(b.left - w * BASE_OUT - 2f, b.top - 2f, b.right + w * BASE_OUT + 2f, b.bottom + BASE_H + 2f)
        kind == DeviceKind.COMPUTER -> Rect(b.left - 2f, b.top - 2f, b.right + 2f, b.bottom + h * 0.17f + 2f)
        kind == DeviceKind.WATCH -> Rect(b.left - 6f, b.top - STRAP, b.right + 14f, b.bottom + STRAP)
        else -> b.inflate(6f)
    }
}

private const val BASE_OUT = 0.085f
private const val BASE_H = 26f
private const val STRAP = 74f

/** A rectangle with its own corners, grown by [by] on every side with the corners kept concentric. */
private fun DeviceSpec.shape(r: Rect, by: Float): Path {
    val round = corners(by)
    if (smooth > 0f && round.min() > 0.5f) return softBox(r, round)
    return Node("", NodeType.RECT, "", null, r.left, r.top, r.width, r.height, cornerRadii = round).outline()
}

private fun DeviceSpec.corners(by: Float) = radii.map { c -> if (laptop || kind == DeviceKind.COMPUTER || bars > 0f) if (by > 0f) max(c, if (bars > 0f) 44f else 8f) + by * 0.6f else c else if (c + by <= 0f) 0f else c + by }

/** Corners whose bend grows and fades evenly, without a place where a straight side turns into an arc: how phone bodies are cut. */
private fun softBox(b: Rect, r: List<Float>): Path = Path().apply {
    val reach = min(b.width, b.height) / 2f / 1.5287f
    // Along the side into the corner (dx, dy) and out of it (ex, ey)
    fun corner(x: Float, y: Float, dx: Float, dy: Float, ex: Float, ey: Float, radius: Float, first: Boolean) {
        val q = min(radius, reach)
        // How far from the corner each point is along the two sides
        fun px(a: Float, c: Float) = x - dx * a * q + ex * c * q
        fun py(a: Float, c: Float) = y - dy * a * q + ey * c * q
        if (first) moveTo(px(1.5287f, 0f), py(1.5287f, 0f)) else lineTo(px(1.5287f, 0f), py(1.5287f, 0f))
        cubicTo(px(1.0885f, 0f), py(1.0885f, 0f), px(0.8684f, 0f), py(0.8684f, 0f), px(0.6315f, 0.0749f), py(0.6315f, 0.0749f))
        cubicTo(px(0.3728f, 0.1691f), py(0.3728f, 0.1691f), px(0.1691f, 0.3728f), py(0.1691f, 0.3728f), px(0.0749f, 0.6315f), py(0.0749f, 0.6315f))
        cubicTo(px(0f, 0.8684f), py(0f, 0.8684f), px(0f, 1.0885f), py(0f, 1.0885f), px(0f, 1.5287f), py(0f, 1.5287f))
    }
    corner(b.left, b.top, 0f, -1f, 1f, 0f, r[0], true)
    corner(b.right, b.top, 1f, 0f, 0f, 1f, r[1], false)
    corner(b.right, b.bottom, 0f, 1f, -1f, 0f, r[2], false)
    corner(b.left, b.bottom, -1f, 0f, 0f, -1f, r[3], false)
    close()
}

/** The screen's own outline. */
fun DeviceSpec.screenPath(): Path = shape(Rect(0f, 0f, w, h), 0f)

/** How bright the edge of the body is from the outside (0) to the glass (1): a rounded metal band. */
private fun band(t: Float): Float {
    val at = floatArrayOf(0f, 0.12f, 0.3f, 0.5f, 0.75f, 0.92f, 1f)
    val v = floatArrayOf(0.1f, 0.6f, 1f, 0.62f, 0.4f, 0.72f, 0.08f)
    for (i in 1 until at.size) if (t <= at[i]) return v[i - 1] + (v[i] - v[i - 1]) * (t - at[i - 1]) / (at[i] - at[i - 1])
    return v.last()
}

/**
 * The device around a screen whose top left is at 0, 0, in points. [hole] cuts the screen out (only on a picture of
 * its own); [cuts] draws the camera over it; [stand] adds feet, keyboard and straps.
 */
fun DrawScope.drawDevice(d: DeviceSpec, finish: MockFinish, hole: Boolean, cuts: Boolean = true, stand: Boolean = true, shells: Int = if (d.metal >= 6f) 28 else 18) {
    val body = d.body()
    fun tone(k: Float) = lerp(finish.dark, finish.light, k.coerceIn(0f, 1f))
    if (stand) drawStand(d, body, ::tone)
    drawButtons(d, body, ::tone)
    // The metal: thin shells from the outside in
    for (k in 0..shells) {
        val t = k / shells.toFloat()
        val inset = d.metal * t
        drawPath(d.shape(body.deflate(inset), d.border - inset), tone(band(t)))
    }
    // Light from the upper left lies over the band
    drawPath(d.shape(body, d.border), Brush.linearGradient(
        0f to Color.White.copy(alpha = 0.34f), 0.3f to Color.Transparent, 0.7f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.26f),
        start = body.topLeft, end = body.bottomRight,
    ))
    if (d.kind == DeviceKind.IPHONE || d.kind == DeviceKind.ANDROID) drawSeams(d, body, ::tone)
    // The glass: a hairline where it meets the metal, then the border itself
    val glass = body.deflate(d.metal)
    val rim = d.border - d.metal
    drawPath(d.shape(glass, rim), lerp(finish.glass, Color(0xFF8A8A90), if (finish == MockFinish.CLAY) 0.25f else 0.35f))
    drawPath(d.shape(glass.deflate(0.7f), rim - 0.7f), finish.glass)
    if (d.bars > 0f) drawBars(d, finish)
    if (d.kind == DeviceKind.IPHONE || d.kind == DeviceKind.ANDROID) if (d.bars == 0f && d.fold != Fold.ALONG) {
        // The slit of the earpiece, between the glass and the metal
        val x = d.w / 2f
        drawRoundRect(lerp(finish.glass, Color(0xFF77777C), 0.4f), Offset(x - 26f, -d.border + d.metal + 0.6f), Size(52f, 2.2f), CornerRadius(1.1f))
    }
    (d.cut as? Cut.Border)?.let { c -> val r = min(5f, d.black * 0.13f); lens(if (c.side) Offset(d.w + d.black / 2f, d.h / 2f) else Offset(d.w / 2f, -d.black / 2f), r) }
    if (hole) drawPath(d.screenPath(), Color.Black, blendMode = BlendMode.Clear)
    if (cuts) drawCuts(d)
}

/** Cameras and the fold: what lies over the screen itself. */
fun DrawScope.drawCuts(d: DeviceSpec) {
    val ink = Color(0xFF000000)
    when (val c = d.cut) {
        is Cut.Pill -> {
            val left = (d.w - c.w) / 2f
            drawRoundRect(ink, Offset(left, c.top), Size(c.w, c.h), CornerRadius(c.h / 2f))
            lens(Offset(left + c.w - c.h / 2f, c.top + c.h / 2f), c.h * 0.29f)
        }
        is Cut.Hole -> { val o = Offset(d.w * c.x, c.y); drawCircle(ink, c.d / 2f, o); lens(o, c.d * 0.33f) }
        is Cut.Notch -> {
            val l = (d.w - c.w) / 2f; val r = l + c.w; val e = min(6f, c.r * 0.5f)
            drawPath(Path().apply {
                // Eased out into the top edge, round at the bottom
                moveTo(l - e, -0.6f); lineTo(r + e, -0.6f); lineTo(r + e, 0f)
                quadraticTo(r, 0f, r, e)
                lineTo(r, c.h - c.r); quadraticTo(r, c.h, r - c.r, c.h)
                lineTo(l + c.r, c.h); quadraticTo(l, c.h, l, c.h - c.r)
                lineTo(l, e); quadraticTo(l, 0f, l - e, 0f); close()
            }, ink)
            if (d.laptop) lens(Offset(d.w / 2f, c.h * 0.45f), 4.5f) else {
                lens(Offset(r - c.w * 0.2f, c.h * 0.5f), 5.2f)
                drawRoundRect(Color(0xFF1B1B1E), Offset(d.w / 2f - 24f, 3f), Size(48f, 4f), CornerRadius(2f))
            }
        }
        else -> {}
    }
    if (d.fold != Fold.NONE) {
        // A crease you notice only when the light catches it
        val across = d.fold == Fold.ACROSS
        val mid = if (across) d.h / 2f else d.w / 2f
        val stops = arrayOf(0f to Color.Transparent, 0.35f to Color.Black.copy(alpha = 0.05f), 0.5f to Color.White.copy(alpha = 0.06f), 0.65f to Color.Black.copy(alpha = 0.05f), 1f to Color.Transparent)
        if (across) drawRect(Brush.verticalGradient(*stops, startY = mid - 20f, endY = mid + 20f), Offset(0f, mid - 20f), Size(d.w, 40f))
        else drawRect(Brush.horizontalGradient(*stops, startX = mid - 20f, endX = mid + 20f), Offset(mid - 20f, 0f), Size(40f, d.h))
    }
}

/** A camera: dark rings, a deep blue heart and a speck of light. */
private fun DrawScope.lens(o: Offset, r: Float) {
    drawCircle(Color(0xFF101116), r, o)
    drawCircle(Color(0xFF05060A), r * 0.82f, o)
    drawCircle(Brush.radialGradient(0f to Color(0xFF2A4182), 0.55f to Color(0xFF141E42), 1f to Color(0xFF070912), center = o + Offset(r * 0.12f, r * 0.14f), radius = r * 0.6f), r * 0.6f, o)
    drawCircle(Color.White.copy(alpha = 0.55f), r * 0.11f, o + Offset(-r * 0.24f, -r * 0.26f))
    drawCircle(Color.White.copy(alpha = 0.16f), r * 0.07f, o + Offset(r * 0.2f, r * 0.24f))
}

private fun DrawScope.drawButtons(d: DeviceSpec, body: Rect, tone: (Float) -> Color) {
    fun side(right: Boolean, top: Float, height: Float, out: Float = 2.8f) {
        for (k in 0..5) {
            val i = k * 0.45f
            val x = if (right) body.right - 4f else body.left - out + i
            drawRoundRect(tone(floatArrayOf(0.05f, 0.5f, 0.85f, 0.6f, 0.45f, 0.4f)[k]), Offset(x, top + i), Size(out + 4f - i, height - i * 2f), CornerRadius(1.8f))
        }
    }
    val h = body.height; val t = body.top
    when {
        d.kind == DeviceKind.WATCH -> {
            // Crown and side button
            val cy = t + h * 0.27f
            for (k in 0..8) drawRoundRect(tone(floatArrayOf(0.1f, 0.6f, 0.95f, 0.8f, 0.6f, 0.5f, 0.45f, 0.4f, 0.35f)[k]), Offset(body.right - 4f, cy + k * 0.6f), Size(15f - k * 0.6f, 42f - k * 1.2f), CornerRadius(4.5f))
            for (k in 0 until 9) drawLine(tone(0f).copy(alpha = 0.55f), Offset(body.right + 1f, cy + 7f + k * 3.5f), Offset(body.right + 9.6f, cy + 7f + k * 3.5f), 0.9f)
            side(true, t + h * 0.58f, 54f, 3.2f)
        }
        d.kind == DeviceKind.IPHONE && d.bars == 0f -> {
            side(false, t + h * 0.185f, h * 0.036f)
            side(false, t + h * 0.252f, h * 0.068f); side(false, t + h * 0.338f, h * 0.068f)
            side(true, t + h * 0.272f, h * 0.108f)
        }
        d.kind == DeviceKind.IPHONE -> { side(false, t + h * 0.16f, h * 0.045f); side(false, t + h * 0.24f, h * 0.07f); side(false, t + h * 0.33f, h * 0.07f); side(true, t + h * 0.24f, h * 0.08f) }
        d.kind == DeviceKind.ANDROID -> { side(true, t + h * 0.19f, h * 0.13f); side(true, t + h * 0.36f, h * 0.075f) }
        d.kind == DeviceKind.TABLET -> { side(true, t + h * 0.045f, h * 0.035f, 2.4f); side(true, t + h * 0.09f, h * 0.035f, 2.4f) }
    }
}

/** Fine lines across the metal: antenna breaks, and the hinge of a folding phone. */
private fun DrawScope.drawSeams(d: DeviceSpec, body: Rect, tone: (Float) -> Color) {
    val c = tone(0.32f)
    val m = d.metal
    val r = d.radii.max() + d.border
    for (y in floatArrayOf(body.top + r + 14f, body.bottom - r - 14f)) {
        drawRect(c, Offset(body.left, y), Size(m, 3.4f)); drawRect(c, Offset(body.right - m, y), Size(m, 3.4f))
    }
    if (d.fold == Fold.ACROSS) for (s in intArrayOf(-1, 1)) {
        val y = body.center.y + s * 7f
        drawRect(tone(0f), Offset(body.left, y - 0.6f), Size(m, 1.2f)); drawRect(tone(0f), Offset(body.right - m, y - 0.6f), Size(m, 1.2f))
    }
    if (d.fold == Fold.ALONG) for (s in intArrayOf(-1, 1)) {
        val x = body.center.x + s * 7f
        drawRect(tone(0f), Offset(x - 0.6f, body.top), Size(1.2f, m)); drawRect(tone(0f), Offset(x - 0.6f, body.bottom - m), Size(1.2f, m))
    }
}

/** Above and below the screen of a phone with a round button. */
private fun DrawScope.drawBars(d: DeviceSpec, finish: MockFinish) {
    val ink = lerp(finish.glass, Color(0xFF77777C), 0.35f)
    val top = -d.bars / 2f - d.black / 2f
    drawRoundRect(ink, Offset(d.w / 2f - 28f, top - 3f), Size(56f, 6f), CornerRadius(3f))
    lens(Offset(d.w / 2f - 56f, top), 5.4f)
    val o = Offset(d.w / 2f, d.h + d.bars / 2f + d.black / 2f)
    drawCircle(Brush.linearGradient(listOf(lerp(finish.dark, finish.light, 0.35f), lerp(finish.dark, finish.light, 0.8f)), o - Offset(32f, 32f), o + Offset(32f, 32f)), 31f, o)
    drawCircle(finish.glass, 28.6f, o)
    drawCircle(Color.White.copy(alpha = 0.05f), 28.6f, o)
}

private fun DrawScope.drawStand(d: DeviceSpec, body: Rect, tone: (Float) -> Color) {
    when {
        d.laptop -> {
            // The keyboard half, seen from the front: a thin slab wider than the lid, with a scoop to open it
            val out = d.w * BASE_OUT
            val l = body.left - out; val r = body.right + out; val y = body.bottom - 1f
            val slab = Path().apply {
                moveTo(l, y); lineTo(r, y); lineTo(r, y + BASE_H * 0.42f)
                cubicTo(r - 4f, y + BASE_H * 0.86f, r - out * 0.5f, y + BASE_H, r - out, y + BASE_H)
                lineTo(l + out, y + BASE_H)
                cubicTo(l + out * 0.5f, y + BASE_H, l + 4f, y + BASE_H * 0.86f, l, y + BASE_H * 0.42f); close()
            }
            drawPath(slab, Brush.verticalGradient(0f to tone(0.95f), 0.1f to tone(0.78f), 0.42f to tone(0.62f), 0.46f to tone(0.4f), 1f to tone(0.12f), startY = y, endY = y + BASE_H))
            drawPath(slab, Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.28f), 0.03f to Color.Transparent, 0.97f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.28f), startX = l, endX = r))
            val sw = d.w * 0.15f; val sx = d.w / 2f - sw / 2f
            drawPath(Path().apply {
                moveTo(sx, y); lineTo(sx + sw, y); quadraticTo(sx + sw - 2f, y + 9f, sx + sw - 14f, y + 9f); lineTo(sx + 14f, y + 9f); quadraticTo(sx + 2f, y + 9f, sx, y); close()
            }, Brush.horizontalGradient(0f to tone(0.2f), 0.12f to tone(0.55f), 0.88f to tone(0.55f), 1f to tone(0.2f), startX = sx, endX = sx + sw))
        }
        d.kind == DeviceKind.COMPUTER -> {
            val cx = d.w / 2f; val top = body.bottom - 4f; val foot = body.bottom + d.h * 0.17f
            val nw = d.w * 0.13f; val fw = d.w * 0.3f
            drawPath(Path().apply {
                moveTo(cx - nw / 2f, top); lineTo(cx + nw / 2f, top); lineTo(cx + nw * 0.56f, foot - 8f); lineTo(cx - nw * 0.56f, foot - 8f); close()
            }, Brush.verticalGradient(0f to tone(0.12f), 0.3f to tone(0.5f), 1f to tone(0.72f), startY = top, endY = foot))
            drawRoundRect(Brush.verticalGradient(0f to tone(0.95f), 0.4f to tone(0.6f), 1f to tone(0.18f), startY = foot - 12f, endY = foot), Offset(cx - fw / 2f, foot - 12f), Size(fw, 12f), CornerRadius(5f))
        }
        d.kind == DeviceKind.WATCH -> {
            // Stubs of a strap that fade out
            val sw = body.width * 0.72f; val x = body.center.x - sw / 2f
            val c = lerp(tone(0f), tone(0.3f), 0.5f)
            drawRoundRect(Brush.verticalGradient(0f to c.copy(alpha = 0f), 0.75f to c, startY = body.top - STRAP, endY = body.top + 24f), Offset(x, body.top - STRAP), Size(sw, STRAP + 34f), CornerRadius(10f))
            drawRoundRect(Brush.verticalGradient(0.25f to c, 1f to c.copy(alpha = 0f), startY = body.bottom - 24f, endY = body.bottom + STRAP), Offset(x, body.bottom - 34f), Size(sw, STRAP + 34f), CornerRadius(10f))
        }
    }
}

/** Pixels per point: the device's own density, within what a phone can hold as one picture. */
fun DeviceSpec.mockScale(): Float {
    val b = mockBounds()
    val own = when (kind) { DeviceKind.IPHONE, DeviceKind.ANDROID -> 3f; DeviceKind.WATCH -> 4f; else -> 2f }
    return min(own, 4096f / max(b.width, b.height))
}

/** The mockup as a picture with a see-through screen. */
fun renderMockup(d: DeviceSpec, finish: MockFinish, scale: Float = d.mockScale()): ImageBitmap {
    val b = d.mockBounds()
    val w = ceil(b.width * scale).toInt(); val h = ceil(b.height * scale).toInt()
    val out = ImageBitmap(w, h)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(out), Size(w.toFloat(), h.toFloat())) {
        withTransform({ scale(scale, scale, Offset.Zero); translate(-b.left, -b.top) }) { drawDevice(d, finish, hole = true) }
    }
    return out
}

/** The mockup's picture and its key in the file, drawn when it isn't there yet. */
@OptIn(ExperimentalEncodingApi::class)
private suspend fun EditorState.mockPicture(d: DeviceSpec, finish: MockFinish): Pair<String, String>? {
    val key = "mock-${d.id}-${finish.key}"
    val png = document.images[key] ?: withContext(Dispatchers.Default) { runCatching { Base64.Default.encode(encodePng(renderMockup(d, finish))) }.getOrNull() }
    if (png.isNullOrEmpty()) { toast(tr("Not enough memory for this mockup", "Не хватило памяти для этой рамки")); return null }
    return key to png
}

/**
 * Puts a device on the canvas as an object: its body with a screen in it, one group that is moved, sized and turned like
 * any other layer and can lie in any frame. The screen can hold a picture or a colour — or show a screen of the design
 * live: the picked one, when there is one ([live]).
 */
suspend fun EditorState.addMockupObject(d: DeviceSpec, finish: MockFinish, live: Node? = null) {
    val (key, png) = mockPicture(d, finish) ?: return
    val b = d.mockBounds()
    val title = app.maket.model.FramePresets.firstOrNull { it.name == d.name }?.title() ?: d.name
    val group = Node(newId(), NodeType.GROUP, title, null, b.left, b.top, b.width, b.height, lockAspect = true)
    val screen = Node(
        newId(), NodeType.PATH, tr("Screen", "Экран"), group.id, 0f, 0f, d.w, d.h, segs = d.screenPath().toSegs(Offset.Zero), closed = true,
        fills = listOf(app.maket.model.Fill(0xFFF3EDF7L)), liveOf = live?.id.orEmpty(),
    )
    val body = Node(
        newId(), NodeType.IMAGE, tr("Body", "Корпус"), group.id, b.left, b.top,
        ceil(b.width * d.mockScale()) / d.mockScale(), ceil(b.height * d.mockScale()) / d.mockScale(), imageId = key, mockOf = screen.id,
    )
    document = document.copy(images = document.images + (key to png))
    // In a frame that is smaller than the device it comes in at a size that fits (in one with auto layout it isn't put)
    val into = frameAt(toWorld(canvasCenter()), emptySet())?.takeIf { it.id != live?.id && (it.layout == null || it.layout.direction == app.maket.model.LayoutDirection.NONE) }
    val k = if (into == null) 1f else min(1f, min(into.w * 0.86f / b.width, into.h * 0.86f / b.height))
    val old = group.bounds()
    val new = Rect(old.left, old.top, old.left + old.width * k, old.top + old.height * k)
    val all = listOf(group, screen, body).map { if (k == 1f) it else it.scaledContent(old, new) }
    if (live != null && into == null) {
        // Beside the screen it shows, not over it
        val right = unionBounds(nodes.filter { it.parentId == null })?.right ?: 0f
        val at = live.bounds().top
        commit(nodes + all.map { it.copy(x = it.x + right + 80f - new.left, y = it.y + at - new.top) })
        selection = setOf(group.id)
        tool = Tool.SELECT
        selectionBounds?.let { zoomToRect(it) }
        Haptics.play(Haptic.CONFIRM)
    } else insertNodes(all)
    toast(if (live != null) tr("$title shows “${live.name}” live", "$title показывает «${live.name}» вживую") else tr("$title added", "Добавлено: $title"))
}

/**
 * Puts a mockup on the canvas. A selected screen of the device's size gets it around itself; otherwise the screen is
 * added too. The picture is stored once per device and finish, however many screens wear it.
 */
@OptIn(ExperimentalEncodingApi::class)
suspend fun EditorState.addMockup(d: DeviceSpec, finish: MockFinish) {
    val (key, png) = mockPicture(d, finish) ?: return
    val b = d.mockBounds()
    val title = app.maket.model.FramePresets.firstOrNull { it.name == d.name }?.title() ?: d.name
    // The picked screen, or the one the picked mockup is around: a new finish takes the old one's place
    val picked = selectedNodes.firstOrNull { it.type == NodeType.FRAME && kotlin.math.abs(it.w - d.w) <= 2f && kotlin.math.abs(it.h - d.h) <= 2f && it.rotation == 0f }
        ?: selectedNodes.firstNotNullOfOrNull { m -> m.mockOf?.let { nodeMap[it] } }?.takeIf { it.type == NodeType.FRAME && kotlin.math.abs(it.w - d.w) <= 2f && kotlin.math.abs(it.h - d.h) <= 2f }
    checkpoint()
    document = document.copy(images = document.images + (key to png))
    val screen = picked ?: run {
        val all = unionBounds(nodes.filter { it.parentId == null })
        newNode(Tool.FRAME, if (all == null) 0f else all.right + 80f - b.left, all?.top?.let { it - b.top } ?: 0f, d.w, d.h, null).copy(name = title)
    }
    // The screen takes the device's corners, so nothing sticks out from under the body
    val round = if (screen.cornerRadius == 0f && screen.cornerRadii.all { it <= 0f }) screen.copy(cornerRadii = d.radii.map { max(0f, it - if (d.border > 3f) 2f else 0f) }, cornerSmoothing = d.smooth, clip = true) else screen
    val mock = Node(
        newId(), NodeType.IMAGE, tr("Mockup", "Рамка") + " · " + title, round.parentId, round.x + b.left, round.y + b.top,
        ceil(b.width * d.mockScale()) / d.mockScale(), ceil(b.height * d.mockScale()) / d.mockScale(), imageId = key, mockOf = round.id,
    )
    val base = nodes.filter { it.mockOf != round.id }
    commit((if (picked == null) base + round else base.map { if (it.id == round.id) round else it }) + mock, record = false)
    selection = setOf(round.id)
    tool = Tool.SELECT
    zoomToRect(mock.bounds())
    Haptics.play(Haptic.CONFIRM)
    toast(tr("Mockup added: ", "Рамка добавлена: ") + title)
}
