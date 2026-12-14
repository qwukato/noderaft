package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.maket.platform.GlassMask
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Bakes a layer's silhouette into a [GlassMask]: the silhouette is blurred (σ = bevel / 2.5), the blur is read back as
 * distance from the edge (inverse normal CDF) and its gradient gives the outward normal. Works for any shape, text included,
 * and rounds sharp corners the way liquid does. Masks are cached by geometry, so moving a layer never rebuilds one.
 */
object GlassMasks {
    private val cache = LinkedHashMap<Any, GlassMask>(16, 0.75f, true)
    private var pixels = 0

    fun get(key: Any, w: Float, h: Float, bevel: Float, silhouette: DrawScope.() -> Unit): GlassMask? {
        cache[key]?.let { return it }
        val m = build(w, h, bevel, silhouette) ?: return null
        cache[key] = m
        pixels += m.w * m.h
        // Keep a handful of shapes (a resize makes a new one every frame): at most ~2.5 M pixels
        while (cache.size > 1 && (cache.size > 24 || pixels > 2_500_000)) {
            val k = cache.keys.first()
            cache.remove(k)?.let { pixels -= it.w * it.h }
        }
        return m
    }

    /** [silhouette] paints the shape in opaque colour in layer coordinates (0, 0 = top left, unrotated). */
    fun build(w: Float, h: Float, bevel: Float, silhouette: DrawScope.() -> Unit): GlassMask? {
        if (w < 0.5f || h < 0.5f) return null
        val b = bevel.coerceAtLeast(0.5f)
        val sigma = b / 2.5f
        // Mask resolution: fine enough to resolve the rim, never huge
        var p = max(max(w, h) / 640f, min(sigma / 2.5f, 1f))
        val area = (w / p) * (h / p)
        if (area > 250_000f) p *= sqrt(area / 250_000f)
        val pad = 2
        val mw = ceil(w / p).toInt() + pad * 2
        val mh = ceil(h / p).toInt() + pad * 2
        val img = ImageBitmap(mw, mh)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), Size(mw.toFloat(), mh.toFloat())) {
            translate(pad.toFloat(), pad.toFloat()) {
                scale(1f / p, 1f / p, Offset.Zero) { silhouette() }
            }
        }
        val px = IntArray(mw * mh)
        img.readPixels(px)
        val a = FloatArray(mw * mh) { ((px[it] ushr 24) and 0xFF) / 255f }
        val sp = sigma / p
        val tmp = FloatArray(a.size)
        for (box in boxes(sp)) {
            val r = (box - 1) / 2
            boxH(a, tmp, mw, mh, r)
            boxV(tmp, a, mw, mh, r)
        }
        val flat = (0xFF shl 24) or (255 shl 16) or (128 shl 8) or 128
        val far = (0xFF shl 24) or (128 shl 8) or 128
        for (y in 0 until mh) for (x in 0 until mw) {
            val i = y * mw + x
            val m = a[i]
            // Past the rim (t = 1) or well outside (only ever sampled at the anti-aliased edge): nothing to work out
            if (m >= 0.9938f) { px[i] = flat; continue }
            if (m <= 0.02f) { px[i] = far; continue }
            val z = probit(m)
            val t = (z * sigma / b).coerceIn(0f, 1f)
            var nx = 0f
            var ny = 0f
            val phi = exp(-z * z / 2f) * 0.39894228f
            if (t < 0.999f && phi > 1e-4f) {
                val gx = (a[y * mw + min(x + 1, mw - 1)] - a[y * mw + max(x - 1, 0)]) / 2f
                val gy = (a[min(y + 1, mh - 1) * mw + x] - a[max(y - 1, 0) * mw + x]) / 2f
                // Unit length along a straight edge; shrinks smoothly toward ridges of thin shapes
                nx = -gx * sp / phi
                ny = -gy * sp / phi
                val l = sqrt(nx * nx + ny * ny)
                if (l > 1f) { nx /= l; ny /= l }
            }
            val r8 = (t * 255f).roundToInt()
            val g8 = ((nx * 0.5f + 0.5f) * 255f).roundToInt().coerceIn(0, 255)
            val b8 = ((ny * 0.5f + 0.5f) * 255f).roundToInt().coerceIn(0, 255)
            px[i] = (0xFF shl 24) or (r8 shl 16) or (g8 shl 8) or b8
        }
        return GlassMask(mw, mh, px, p, -pad * p, -pad * p)
    }

    /** Three box widths whose passes add up to a gaussian of [sigma] (pixels). */
    private fun boxes(sigma: Float): IntArray {
        val n = 3
        val wIdeal = sqrt(12f * sigma * sigma / n + 1f)
        var wl = floor(wIdeal).toInt()
        if (wl % 2 == 0) wl--
        if (wl < 1) wl = 1
        val wu = wl + 2
        val m = ((12f * sigma * sigma - n * wl * wl - 4f * n * wl - 3f * n) / (-4f * wl - 4f)).roundToInt()
        return IntArray(n) { if (it < m) wl else wu }
    }

    private fun boxH(src: FloatArray, dst: FloatArray, w: Int, h: Int, r: Int) {
        if (r <= 0) { src.copyInto(dst); return }
        val inv = 1f / (r + r + 1)
        for (y in 0 until h) {
            val o = y * w
            var acc = 0f
            for (x in 0..min(r, w - 1)) acc += src[o + x]
            for (x in 0 until w) {
                dst[o + x] = acc * inv
                val add = x + r + 1
                val sub = x - r
                if (add < w) acc += src[o + add]
                if (sub >= 0) acc -= src[o + sub]
            }
        }
    }

    private fun boxV(src: FloatArray, dst: FloatArray, w: Int, h: Int, r: Int) {
        if (r <= 0) { src.copyInto(dst); return }
        val inv = 1f / (r + r + 1)
        for (x in 0 until w) {
            var acc = 0f
            for (y in 0..min(r, h - 1)) acc += src[y * w + x]
            for (y in 0 until h) {
                dst[y * w + x] = acc * inv
                val add = y + r + 1
                val sub = y - r
                if (add < h) acc += src[add * w + x]
                if (sub >= 0) acc -= src[sub * w + x]
            }
        }
    }

    /** Inverse of the standard normal CDF (Acklam's approximation). */
    fun probit(p0: Float): Float {
        val p = p0.toDouble().coerceIn(1e-6, 1 - 1e-6)
        val pl = 0.02425
        return if (p < pl) {
            val q = sqrt(-2 * ln(p))
            ((((((-7.78489400243029e-3 * q - 0.322396458041136) * q - 2.40075827716184) * q - 2.54973253934373) * q + 4.37466414146497) * q + 2.93816398269878) /
                ((((7.78469570904146e-3 * q + 0.32246712907004) * q + 2.445134137143) * q + 3.75440866190742) * q + 1)).toFloat()
        } else if (p <= 1 - pl) {
            val q = p - 0.5
            val r = q * q
            ((((((-39.6968302866538 * r + 220.946098424521) * r - 275.928510446969) * r + 138.357751867269) * r - 30.6647980661472) * r + 2.50662827745924) * q /
                (((((-54.4760987982241 * r + 161.585836858041) * r - 155.698979859887) * r + 66.8013118877197) * r - 13.2806815528857) * r + 1)).toFloat()
        } else {
            val q = sqrt(-2 * ln(1 - p))
            (-((((((-7.78489400243029e-3 * q - 0.322396458041136) * q - 2.40075827716184) * q - 2.54973253934373) * q + 4.37466414146497) * q + 2.93816398269878) /
                ((((7.78469570904146e-3 * q + 0.32246712907004) * q + 2.445134137143) * q + 3.75440866190742) * q + 1))).toFloat()
        }
    }
}
