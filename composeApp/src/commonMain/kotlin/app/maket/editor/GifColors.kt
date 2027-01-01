// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import kotlin.math.abs
import kotlin.math.max

/**
 * The 254 colours a GIF does best with, chosen from some of its pictures (boxes of colours cut in halves, then each colour moved
 * to the middle of what it stands for). One set for the whole film: nothing flickers from picture to picture.
 */
class GifColors private constructor(private val list: IntArray) {
    fun at(i: Int): Int = if (i < list.size) list[i] else 0

    // Nearest colours already looked up: by 6 bits of each part
    private val known = ShortArray(1 shl 18) { -1 }

    private fun nearest(r: Int, g: Int, b: Int): Int {
        val k = (r shr 2 shl 12) or (g shr 2 shl 6) or (b shr 2)
        val had = known[k].toInt(); if (had >= 0) return had
        val x = (r and 0xFC) + 2; val y = (g and 0xFC) + 2; val z = (b and 0xFC) + 2
        var best = 0; var far = Int.MAX_VALUE
        for (i in list.indices) { val c = list[i]; val dr = x - (c shr 16 and 255); val dg = y - (c shr 8 and 255); val db = z - (c and 255); val d = dr * dr * 3 + dg * dg * 6 + db * db; if (d < far) { far = d; best = i } }
        known[k] = best.toShort()
        return best
    }

    /** The picture in these colours. Where a colour is missing, two near ones are mixed in a pattern that is the same in every picture. */
    fun picture(argb: IntArray, width: Int, height: Int): ByteArray {
        val out = ByteArray(width * height)
        for (y in 0 until height) for (x in 0 until width) {
            val i = y * width + x; val c = argb[i]
            val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255
            var at = nearest(r, g, b)
            val p = list[at]
            val off = max(abs(r - (p shr 16 and 255)), max(abs(g - (p shr 8 and 255)), abs(b - (p and 255))))
            if (off > 3) {
                val s = (BAYER[(y and 7) * 8 + (x and 7)] * 2 - 63) * minOf(off * 2, 28) / 64
                at = nearest((r + s).coerceIn(0, 255), (g + s).coerceIn(0, 255), (b + s).coerceIn(0, 255))
            }
            out[i] = at.toByte()
        }
        return out
    }

    companion object {
        private const val MOST = 254
        private val BAYER = IntArray(64) { i -> val x = i and 7; val y = i shr 3; var v = 0; for (b in 0 until 3) { val s = 2 - b; v = v or ((((x xor y) shr b) and 1) shl (s * 2 + 1)) or (((y shr b) and 1) shl (s * 2)) }; v }

        fun of(pictures: List<IntArray>): GifColors {
            // How often each colour comes (5 bits of each part), and its true middle
            val n = IntArray(1 shl 15); val rs = LongArray(1 shl 15); val gs = LongArray(1 shl 15); val bs = LongArray(1 shl 15)
            for (p in pictures) for (c in p) { val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255; val k = (r shr 3 shl 10) or (g shr 3 shl 5) or (b shr 3); n[k]++; rs[k] += r.toLong(); gs[k] += g.toLong(); bs[k] += b.toLong() }
            val keys = n.indices.filter { n[it] > 0 }
            if (keys.isEmpty()) return GifColors(intArrayOf(0))
            val r = IntArray(keys.size) { (rs[keys[it]] / n[keys[it]]).toInt() }; val g = IntArray(keys.size) { (gs[keys[it]] / n[keys[it]]).toInt() }; val b = IntArray(keys.size) { (bs[keys[it]] / n[keys[it]]).toInt() }
            // (a wide even ground must not take all the colours from small things: its weight grows slowly)
            val w = DoubleArray(keys.size) { kotlin.math.sqrt(n[keys[it]].toDouble()) }
            class Box(val of: List<Int>) {
                val spread: Double; val along: IntArray
                init {
                    fun range(a: IntArray, k: Int) = (of.maxOf { a[it] } - of.minOf { a[it] }) * k
                    val x = range(r, 3); val y = range(g, 4); val z = range(b, 2)
                    along = if (y >= x && y >= z) g else if (x >= z) r else b
                    spread = if (of.size < 2) 0.0 else max(x, max(y, z)) * kotlin.math.sqrt(of.sumOf { w[it] })
                }
            }
            val boxes = arrayListOf(Box(keys.indices.toList()))
            while (boxes.size < MOST) {
                val big = boxes.maxBy { it.spread }; if (big.spread <= 0.0) break
                val sorted = big.of.sortedBy { big.along[it] }
                val half = sorted.sumOf { w[it] } / 2; var sum = 0.0; var cut = 0
                while (cut < sorted.size - 1 && sum < half) sum += w[sorted[cut++]]
                cut = cut.coerceIn(1, sorted.size - 1)
                boxes.remove(big); boxes += Box(sorted.subList(0, cut)); boxes += Box(sorted.subList(cut, sorted.size))
            }
            fun middle(l: List<Int>): Int {
                val s = l.sumOf { w[it] }
                fun m(a: IntArray) = (l.sumOf { a[it] * w[it] } / s).toInt().coerceIn(0, 255)
                return (m(r) shl 16) or (m(g) shl 8) or m(b)
            }
            var out = IntArray(boxes.size) { middle(boxes[it].of) }
            repeat(3) {
                val near = Array(out.size) { ArrayList<Int>() }
                for (i in keys.indices) { var best = 0; var far = Int.MAX_VALUE; for (k in out.indices) { val c = out[k]; val dr = r[i] - (c shr 16 and 255); val dg = g[i] - (c shr 8 and 255); val db = b[i] - (c and 255); val d = dr * dr * 3 + dg * dg * 6 + db * db; if (d < far) { far = d; best = k } }; near[best] += i }
                out = IntArray(out.size) { if (near[it].isEmpty()) out[it] else middle(near[it]) }
            }
            // The colours that cover most stay exactly as they are: even grounds are even
            val most = keys.indices.sortedByDescending { n[keys[it]] }.take(24)
            val exact = HashSet<Int>()
            for (i in most) {
                val k = out.indices.filter { it !in exact }.minByOrNull { j -> val o = out[j]; val dr = r[i] - (o shr 16 and 255); val dg = g[i] - (o shr 8 and 255); val db = b[i] - (o and 255); dr * dr * 3 + dg * dg * 6 + db * db } ?: break
                out[k] = (r[i] shl 16) or (g[i] shl 8) or b[i]; exact += k
            }
            return GifColors(out)
        }
    }
}
