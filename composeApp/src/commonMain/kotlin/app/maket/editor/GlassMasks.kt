// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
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
    private val cache = LinkedHashMap<Any, GlassMask>()
    private var pixels = 0
    /** The kept mask, moved to the end of the line: what hasn't been asked for longest is dropped first. */
    private fun used(key: Any): GlassMask? = cache.remove(key)?.also { cache[key] = it }

    /** A mask built for a [w0] × [h0] layer. */
    class Sized(val mask: GlassMask, val w0: Float, val h0: Float)

    /** Per layer: the size it was last drawn at, and the last mask built for it. */
    private class Live(var w: Float, var h: Float, var built: Sized)
    private val live = HashMap<String, Live>()

    /**
     * The mask for layer [id] at [w] × [h]. While the layer keeps changing size (an iOS part swelling, a resize by hand)
     * the last mask is reused, stretched to the new box — building one per frame is what made animations stutter; once
     * the size holds still for a frame the exact one is built, so what's seen at rest is unchanged.
     */
    fun getLive(id: String, key: Any, w: Float, h: Float, bevel: Float, amount: Float, silhouette: DrawScope.() -> Unit): Sized? {
        used(key)?.let { m -> live[id]?.let { it.w = w; it.h = h }; return Sized(m, w, h) }
        val l = live[id]
        if (l != null) {
            val moving = l.w != w || l.h != h
            l.w = w; l.h = h
            val rx = w / l.built.w0
            val ry = h / l.built.h0
            if (moving && rx in 0.55f..1.8f && ry in 0.55f..1.8f) return l.built
        }
        val m = get(key, w, h, bevel, amount, silhouette) ?: return null
        val sized = Sized(m, w, h)
        if (live.size > 512) live.clear()
        live[id] = Live(w, h, sized)
        return sized
    }

    fun get(key: Any, w: Float, h: Float, bevel: Float, amount: Float, silhouette: DrawScope.() -> Unit): GlassMask? {
        used(key)?.let { return it }
        val m = build(w, h, bevel, amount, silhouette) ?: return null
        cache[key] = m
        pixels += m.w * m.h
        // Keep a handful of shapes (a resize makes a new one every frame): at most ~2.5 M pixels
        while (cache.size > 1 && (cache.size > 24 || pixels > 2_500_000)) {
            val k = cache.keys.first()
            cache.remove(k)?.let { pixels -= it.w * it.h }
        }
        return m
    }

    /**
     * [silhouette] paints the shape in opaque colour in layer coordinates (0, 0 = top left, unrotated).
     * [amount] is the largest shift (world units) the shader will apply; where that would fold the picture over
     * itself (corners, thin parts, a strong lens) the bend is eased off just enough.
     */
    fun build(w: Float, h: Float, bevel: Float, amount: Float, silhouette: DrawScope.() -> Unit): GlassMask? {
        if (w < 0.5f || h < 0.5f) return null
        val b = bevel.coerceAtLeast(0.5f)
        // Mask resolution: fine enough to resolve the rim, never huge
        var p = max(max(w, h) / 640f, min(b / 6f, 1f))
        val area = (w / p) * (h / p)
        if (area > 250_000f) p *= sqrt(area / 250_000f)
        val pad = 2
        val mw = ceil(w / p).toInt() + pad * 2
        val mh = ceil(h / p).toInt() + pad * 2
        val n = mw * mh
        val img = ImageBitmap(mw, mh)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), Size(mw.toFloat(), mh.toFloat())) {
            translate(pad.toFloat(), pad.toFloat()) {
                scale(1f / p, 1f / p, Offset.Zero) { silhouette() }
            }
        }
        val px = IntArray(n)
        img.readPixels(px)
        val a = FloatArray(n) { ((px[it] ushr 24) and 0xFF) / 255f }
        // 1. Exact distance from the edge (Euclidean distance transform), sub-pixel from the anti-aliasing
        //    Signed: inside positive, outside negative, so the direction is known on both sides of the edge
        val fin = FloatArray(n) { if (a[it] >= 0.5f) INF else 0f }
        val fout = FloatArray(n) { if (a[it] >= 0.5f) 0f else INF }
        edt(fin, mw, mh)
        edt(fout, mw, mh)
        val d = FloatArray(n) { i -> if (a[i] >= 0.5f) sqrt(fin[i]) - 1f + (a[i] - 0.5f) else 1f - sqrt(min(fout[i], 1e12f)) + (a[i] - 0.5f) }
        val tmp = FloatArray(n)
        gauss(d, tmp, mw, mh, 0.8f)
        val bp = b / p
        // 2. The bend at every pixel: inward along the normal, by a lens profile that is steepest at the edge,
        //    meets the flat middle smoothly and never folds over
        val vx = FloatArray(n)
        val vy = FloatArray(n)
        val t = FloatArray(n)
        for (y in 0 until mh) for (x in 0 until mw) {
            val i = y * mw + x
            val gx = (d[y * mw + min(x + 1, mw - 1)] - d[y * mw + max(x - 1, 0)]) / 2f
            val gy = (d[min(y + 1, mh - 1) * mw + x] - d[max(y - 1, 0) * mw + x]) / 2f
            val l = sqrt(gx * gx + gy * gy)
            val tt = (d[i] / bp).coerceIn(0f, 1f)
            t[i] = tt
            if (l < 1e-6f || tt >= 1f) continue
            val u = 1f - tt
            val phi = u * u * (1.5f - 0.5f * u)
            // -normal = +gradient (the gradient points inward)
            vx[i] = gx / l * phi
            vy[i] = gy / l * phi
        }
        // 3. Smoothed, so the middle of any shape (where bends from opposite edges meet) is creaseless
        val sv = max(0.6f, 0.22f * bp)
        gauss(vx, tmp, mw, mh, sv)
        gauss(vy, tmp, mw, mh, sv)
        // 4. No folds: the sampled point must keep moving the same way as the pixel does, so the map
        //    p → p + amount·v stays one-to-one (its Jacobian's determinant stays above a margin)
        val kk = amount / p
        if (kk > 0f) {
            val sc = FloatArray(n)
            val m = 0.25f
            for (y in 0 until mh) for (x in 0 until mw) {
                val i = y * mw + x
                val xl = y * mw + max(x - 1, 0); val xr = y * mw + min(x + 1, mw - 1)
                val yu = max(y - 1, 0) * mw + x; val yd = min(y + 1, mh - 1) * mw + x
                val a11 = kk * (vx[xr] - vx[xl]) / 2f
                val a12 = kk * (vx[yd] - vx[yu]) / 2f
                val a21 = kk * (vy[xr] - vy[xl]) / 2f
                val a22 = kk * (vy[yd] - vy[yu]) / 2f
                val tr = a11 + a22
                val de = a11 * a22 - a12 * a21
                sc[i] = firstDrop(tr, de, 1f - m)
            }
            val r = max(1, (sv * 1.5f).roundToInt())
            minFilter(sc, tmp, mw, mh, r)
            gauss(sc, tmp, mw, mh, sv)
            for (i in 0 until n) { vx[i] *= sc[i]; vy[i] *= sc[i] }
        }
        for (i in 0 until n) {
            val r8 = (t[i] * 255f).roundToInt()
            val g8 = ((vx[i].coerceIn(-1f, 1f) * 0.5f + 0.5f) * 255f).roundToInt().coerceIn(0, 255)
            val b8 = ((vy[i].coerceIn(-1f, 1f) * 0.5f + 0.5f) * 255f).roundToInt().coerceIn(0, 255)
            px[i] = (0xFF shl 24) or (r8 shl 16) or (g8 shl 8) or b8
        }
        return GlassMask(mw, mh, px, p, -pad * p, -pad * p)
    }

    private const val INF = 1e20f

    /** The smallest s in (0, 1] where 1 + tr·s + de·s² falls to 1 − [room] (1 when it never does). */
    private fun firstDrop(tr: Float, de: Float, room: Float): Float {
        // de·s² + tr·s + room = 0
        if (kotlin.math.abs(de) < 1e-6f) return if (tr < 0f) (room / -tr).coerceIn(0f, 1f) else 1f
        val disc = tr * tr - 4f * de * room
        if (disc < 0f) return 1f
        val q = sqrt(disc)
        val r1 = (-tr - q) / (2f * de)
        val r2 = (-tr + q) / (2f * de)
        var best = 1f
        if (r1 > 0f && r1 < best) best = r1
        if (r2 > 0f && r2 < best) best = r2
        return best
    }

    /** Minimum over a (2r + 1)² square, in place (van Herk / Gil-Werman, rows then columns). */
    private fun minFilter(a: FloatArray, tmp: FloatArray, w: Int, h: Int, r: Int) {
        val len = max(w, h)
        val line = FloatArray(len)
        val g = FloatArray(len)
        val hh = FloatArray(len)
        val out = FloatArray(len)
        val k = 2 * r + 1
        fun run1(n: Int) {
            for (i in 0 until n) g[i] = if (i % k == 0) line[i] else min(g[i - 1], line[i])
            for (i in n - 1 downTo 0) hh[i] = if (i == n - 1 || (i + 1) % k == 0) line[i] else min(hh[i + 1], line[i])
            for (i in 0 until n) {
                val lo = max(0, i - r)
                val hi = min(n - 1, i + r)
                out[i] = min(hh[lo], g[hi])
            }
        }
        for (y in 0 until h) {
            for (x in 0 until w) line[x] = a[y * w + x]
            run1(w)
            for (x in 0 until w) tmp[y * w + x] = out[x]
        }
        for (x in 0 until w) {
            for (y in 0 until h) line[y] = tmp[y * w + x]
            run1(h)
            for (y in 0 until h) a[y * w + x] = out[y]
        }
    }

    /** Squared Euclidean distance transform in place (Felzenszwalb & Huttenlocher), columns then rows. */
    private fun edt(f: FloatArray, w: Int, h: Int) {
        val nmax = max(w, h)
        val col = FloatArray(nmax)
        val out = FloatArray(nmax)
        val v = IntArray(nmax)
        val z = FloatArray(nmax + 1)
        fun pass(len: Int) {
            var k = 0
            v[0] = 0
            z[0] = -INF
            z[1] = INF
            for (q in 1 until len) {
                fun cross(r: Int) = ((col[q] + q.toFloat() * q) - (col[r] + r.toFloat() * r)) / (2f * q - 2f * r)
                var s = cross(v[k])
                while (s <= z[k]) { k--; s = cross(v[k]) }
                k++
                v[k] = q
                z[k] = s
                z[k + 1] = INF
            }
            k = 0
            for (q in 0 until len) {
                while (z[k + 1] < q) k++
                val r = v[k]
                out[q] = (q - r).toFloat() * (q - r) + col[r]
            }
        }
        for (x in 0 until w) {
            for (y in 0 until h) col[y] = f[y * w + x]
            pass(h)
            for (y in 0 until h) f[y * w + x] = out[y]
        }
        for (y in 0 until h) {
            for (x in 0 until w) col[x] = f[y * w + x]
            pass(w)
            for (x in 0 until w) f[y * w + x] = out[x]
        }
    }

    /** Gaussian blur in place (three box passes each way, edges clamped). */
    private fun gauss(a: FloatArray, tmp: FloatArray, w: Int, h: Int, sigma: Float) {
        for (box in boxes(sigma)) {
            val r = (box - 1) / 2
            boxH(a, tmp, w, h, r)
            boxV(tmp, a, w, h, r)
        }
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
        if (r <= 0) { src.copyInto(dst, 0, 0, w * h); return }
        val inv = 1f / (r + r + 1)
        for (y in 0 until h) {
            val o = y * w
            var acc = 0f
            for (x in -r..r) acc += src[o + x.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                dst[o + x] = acc * inv
                acc += src[o + (x + r + 1).coerceAtMost(w - 1)] - src[o + (x - r).coerceAtLeast(0)]
            }
        }
    }

    private fun boxV(src: FloatArray, dst: FloatArray, w: Int, h: Int, r: Int) {
        if (r <= 0) { src.copyInto(dst, 0, 0, w * h); return }
        val inv = 1f / (r + r + 1)
        for (x in 0 until w) {
            var acc = 0f
            for (y in -r..r) acc += src[y.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) {
                dst[y * w + x] = acc * inv
                acc += src[(y + r + 1).coerceAtMost(h - 1) * w + x] - src[(y - r).coerceAtLeast(0) * w + x]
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
