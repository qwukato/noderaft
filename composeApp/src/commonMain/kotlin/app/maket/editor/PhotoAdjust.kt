// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.maket.model.ImageAdjust
import app.maket.model.Node
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Photo adjustments. What one colour matrix can do (exposure, contrast, saturation, temperature, tint, hue) is a GPU
 * filter and costs nothing; highlights, shadows, vibrance and sharpness need the pixels and are worked out once per
 * setting — a quick small version while a slider moves, the full one as soon as it rests.
 */

/** All of a photo layer's adjustments in one place. */
val Node.photoAdjust: ImageAdjust
    get() = (adjust ?: ImageAdjust.None).copy(exposure = exposure, contrast = contrast, saturation = saturation, temperature = temperature)

fun Node.withPhotoAdjust(a: ImageAdjust): Node = copy(
    exposure = a.exposure, contrast = a.contrast, saturation = a.saturation, temperature = a.temperature,
    adjust = a.copy(exposure = 0f, contrast = 0f, saturation = 0f, temperature = 0f).takeIf { !it.isZero },
)

internal val ImageAdjust.needsPixels: Boolean get() = highlights != 0f || shadows != 0f || vibrance != 0f || sharpness > 0f

/** Exposure, contrast, saturation, temperature, tint and hue as one colour matrix (null when untouched). */
fun ImageAdjust.colorFilter(): ColorFilter? {
    if (exposure == 0f && contrast == 0f && saturation == 0f && temperature == 0f && tint == 0f && hue == 0f) return null
    val m = ColorMatrix()
    m.setToSaturation(1f + saturation / 100f)
    // Contrast around mid grey, then exposure as a gain
    val k = 1f + contrast / 100f
    val gain = 2f.pow(exposure / 50f)
    val off = 128f * (1f - k)
    val warm = temperature / 100f * 30f
    // Tint: green ↔ magenta
    val mag = tint / 100f * 24f
    m.timesAssign(ColorMatrix(floatArrayOf(
        k * gain, 0f, 0f, 0f, off + warm + mag * 0.6f,
        0f, k * gain, 0f, 0f, off - mag,
        0f, 0f, k * gain, 0f, off - warm + mag * 0.6f,
        0f, 0f, 0f, 1f, 0f,
    )))
    if (hue == 0f) return ColorFilter.colorMatrix(m)
    val a = hue * PI.toFloat() / 180f
    val c = cos(a); val s = sin(a)
    val lr = 0.213f; val lg = 0.715f; val lb = 0.072f
    val h = ColorMatrix(floatArrayOf(
        lr + c * (1 - lr) - s * lr, lg - c * lg - s * lg, lb - c * lb + s * (1 - lb), 0f, 0f,
        lr - c * lr + s * 0.143f, lg + c * (1 - lg) + s * 0.140f, lb - c * lb - s * 0.283f, 0f, 0f,
        lr - c * lr - s * (1 - lr), lg - c * lg + s * lg, lb + c * (1 - lb) + s * lb, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    ))
    h.timesAssign(m)
    return ColorFilter.colorMatrix(h)
}

/** The picture with [a]'s highlights, shadows, vibrance and sharpness worked in, at no more than [pixels] pixels. */
internal fun adjustPixels(full: ImageBitmap, a: ImageAdjust, pixels: Int): ImageBitmap? = runCatching {
    val src = full.shrunkTo(pixels)
    val w = src.width
    val h = src.height
    val px = IntArray(w * h)
    app.maket.platform.readPixelsArgb(src, px, 0, 0, w, h)
    val hi = a.highlights / 100f
    val sh = a.shadows / 100f
    val vib = a.vibrance / 100f
    val sharp = a.sharpness.coerceIn(0f, 100f) / 100f * 1.6f
    // Highlights and shadows as one curve over brightness
    val curve = FloatArray(256) { i ->
        val l = i / 255f
        fun smooth(e0: Float, e1: Float): Float { val t = ((l - e0) / (e1 - e0)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
        val d = hi * 0.32f * smooth(0.35f, 0.95f) * (if (hi > 0) 1.15f - l * 0.6f else l) + sh * 0.34f * (1f - smooth(0.05f, 0.65f)) * (if (sh > 0) 1f else l * 2.2f)
        ((l + d + 0.05f) / (l + 0.05f)).coerceAtLeast(0f)
    }
    val lum = if (sharp > 0f) IntArray(w * h) { i -> val p = px[i]; (((p shr 16) and 0xFF) * 77 + ((p shr 8) and 0xFF) * 150 + (p and 0xFF) * 29) shr 8 } else null
    for (y in 0 until h) for (x in 0 until w) {
        val i = y * w + x
        val p = px[i]
        if ((p ushr 24) == 0) continue
        var r = ((p shr 16) and 0xFF).toFloat()
        var g = ((p shr 8) and 0xFF).toFloat()
        var b = (p and 0xFF).toFloat()
        if (lum != null) {
            val x0 = if (x > 0) -1 else 0; val x1 = if (x < w - 1) 1 else 0
            val y0 = if (y > 0) -w else 0; val y1 = if (y < h - 1) w else 0
            val around = (lum[i + x0] + lum[i + x1] + lum[i + y0] + lum[i + y1]) * 2 + lum[i + x0 + y0] + lum[i + x1 + y0] + lum[i + x0 + y1] + lum[i + x1 + y1]
            val d = (lum[i] - around / 12f) * sharp
            r += d; g += d; b += d
        }
        val l = (r * 0.299f + g * 0.587f + b * 0.114f).coerceIn(0f, 255f)
        val k = curve[l.toInt()]
        if (k != 1f) { r = (r + 12.75f) * k - 12.75f; g = (g + 12.75f) * k - 12.75f; b = (b + 12.75f) * k - 12.75f }
        if (vib != 0f) {
            val sat = (max(r, max(g, b)) - min(r, min(g, b))) / 255f
            val m = 1f + vib * (if (vib > 0) (1f - sat.coerceIn(0f, 1f)) * 1.1f else 0.8f * (1f - sat.coerceIn(0f, 1f) * 0.5f))
            val l2 = r * 0.299f + g * 0.587f + b * 0.114f
            r = l2 + (r - l2) * m; g = l2 + (g - l2) * m; b = l2 + (b - l2) * m
        }
        px[i] = (p and (0xFF shl 24)) or (r.coerceIn(0f, 255f).toInt() shl 16) or (g.coerceIn(0f, 255f).toInt() shl 8) or b.coerceIn(0f, 255f).toInt()
    }
    app.maket.platform.imageFromArgb(w, h, px)
}.getOrNull()

/** Settings that open up a dull or badly lit photo (from its brightness spread), for one tap. */
internal fun autoAdjust(full: ImageBitmap): ImageAdjust = runCatching {
    val s = full.shrunkTo(60_000)
    val px = IntArray(s.width * s.height)
    app.maket.platform.readPixelsArgb(s, px, 0, 0, s.width, s.height)
    val hist = IntArray(256)
    var n = 0
    var satSum = 0f
    for (p in px) {
        if ((p ushr 24) < 128) continue
        val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
        hist[(r * 77 + g * 150 + b * 29) shr 8]++
        satSum += (max(r, max(g, b)) - min(r, min(g, b))) / 255f
        n++
    }
    if (n == 0) return@runCatching ImageAdjust.None
    fun at(q: Float): Int { var c = 0; for (i in 0..255) { c += hist[i]; if (c >= n * q) return i }; return 255 }
    val lo = at(0.01f); val hi = at(0.99f); val mid = at(0.5f)
    val spread = max(40, hi - lo)
    ImageAdjust(
        exposure = ((118 - mid) * 0.22f).coerceIn(-22f, 26f).roundToInt().toFloat(),
        contrast = ((255f / spread - 1f) * 42f).coerceIn(0f, 32f).roundToInt().toFloat(),
        highlights = if (hi > 246) -16f else 0f,
        shadows = if (at(0.2f) < 42) 24f else 0f,
        vibrance = ((0.42f - satSum / n) * 80f).coerceIn(0f, 30f).roundToInt().toFloat(),
        sharpness = 12f,
    )
}.getOrDefault(ImageAdjust.None)

/** Lays [bmp] into [dst] turned by [turn] quarters clockwise ([dst] is the box after turning). */
internal fun DrawScope.drawPhoto(bmp: ImageBitmap, dst: Rect, turn: Int, alpha: Float, filter: ColorFilter?) {
    if (turn % 4 == 0) {
        drawImage(
            image = bmp, srcOffset = IntOffset.Zero, srcSize = IntSize(bmp.width, bmp.height),
            dstOffset = IntOffset(dst.left.roundToInt(), dst.top.roundToInt()), dstSize = IntSize(max(1, dst.width.roundToInt()), max(1, dst.height.roundToInt())),
            alpha = alpha, colorFilter = filter,
        )
        return
    }
    val side = turn % 2 != 0
    val w = if (side) dst.height else dst.width
    val h = if (side) dst.width else dst.height
    val c = dst.center
    withTransform({ rotate(90f * (turn % 4), c); translate(c.x - w / 2f, c.y - h / 2f); scale(w / bmp.width, h / bmp.height, Offset.Zero) }) {
        drawImage(bmp, alpha = alpha, colorFilter = filter)
    }
}

/** [mode]: 0 fill (cover), 1 fit, 2 stretch, 3 tile. */
internal fun DrawScope.drawPhotoMode(bmp: ImageBitmap, box: Rect, mode: Int, turn: Int, tile: Float, alpha: Float, filter: ColorFilter?) {
    val side = turn % 2 != 0
    val iw = (if (side) bmp.height else bmp.width).toFloat().coerceAtLeast(1f)
    val ih = (if (side) bmp.width else bmp.height).toFloat().coerceAtLeast(1f)
    when (mode) {
        2 -> drawPhoto(bmp, box, turn, alpha, filter)
        3 -> {
            // At the picture's own size (× tile), from the layer's top left corner
            val k = tile.coerceIn(0.01f, 20f)
            val brush = ShaderBrush(ImageShader(bmp, TileMode.Repeated, TileMode.Repeated))
            withTransform({ translate(box.left, box.top); scale(k, k, Offset.Zero); if (turn % 4 != 0) rotate(90f * (turn % 4), Offset.Zero) }) {
                val w = box.width / k; val h = box.height / k
                // The turned pattern still covers the whole box
                val o = when (turn % 4) { 1 -> Offset(0f, -w); 2 -> Offset(-w, -h); 3 -> Offset(-h, 0f); else -> Offset.Zero }
                drawRect(brush, o, if (side) Size(h, w) else Size(w, h), alpha = alpha, colorFilter = filter)
            }
        }
        else -> {
            val k = if (mode == 1) min(box.width / iw, box.height / ih) else max(box.width / iw, box.height / ih)
            val w = iw * k; val h = ih * k
            drawPhoto(bmp, Rect(Offset(box.left + (box.width - w) / 2f, box.top + (box.height - h) / 2f), Size(w, h)), turn, alpha, filter)
        }
    }
}
