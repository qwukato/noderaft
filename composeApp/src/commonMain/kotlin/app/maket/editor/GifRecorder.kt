// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

// Recording Play mode into an animated GIF, in pure Kotlin (no platform encoder): frames are scaled
// down, mapped to a fixed 252-colour palette with ordered dithering (stable between frames, so nothing
// flickers), and only what changed since the previous frame is written — still screens cost almost nothing.

/** A growable byte buffer (common code has no java.io). */
class Bytes(capacity: Int = 1 shl 16) {
    private var buf = ByteArray(capacity)
    var size = 0
        private set

    private fun room(n: Int) {
        if (size + n <= buf.size) return
        var c = buf.size * 2
        while (c < size + n) c *= 2
        buf = buf.copyOf(c)
    }

    fun write(b: Int) { room(1); buf[size++] = b.toByte() }
    fun write(b: ByteArray, off: Int = 0, len: Int = b.size) { room(len); b.copyInto(buf, size, off, off + len); size += len }
    fun short(v: Int) { write(v and 0xFF); write((v shr 8) and 0xFF) }
    fun ascii(s: String) { s.forEach { write(it.code) } }
    fun toByteArray(): ByteArray = buf.copyOf(size)
}

/** GIF's LZW (after Kevin Weiner's encoder): [pixels] are palette indices. */
private class LzwEncoder(private val pixels: ByteArray, private val initCodeSize: Int) {
    private val hsize = 5003
    private val htab = IntArray(hsize)
    private val codetab = IntArray(hsize)
    private val maxbits = 12
    private val maxmaxcode = 1 shl maxbits
    private var nBits = 0
    private var maxcode = 0
    private var freeEnt = 0
    private var clearFlg = false
    private var gInitBits = 0
    private var clearCode = 0
    private var eofCode = 0
    private var curAccum = 0
    private var curBits = 0
    private val masks = intArrayOf(
        0x0000, 0x0001, 0x0003, 0x0007, 0x000F, 0x001F, 0x003F, 0x007F, 0x00FF,
        0x01FF, 0x03FF, 0x07FF, 0x0FFF, 0x1FFF, 0x3FFF, 0x7FFF, 0xFFFF,
    )
    private var aCount = 0
    private val accum = ByteArray(256)
    private var pos = 0

    private fun maxCode(n: Int) = (1 shl n) - 1
    private fun nextPixel(): Int = if (pos >= pixels.size) -1 else pixels[pos++].toInt() and 0xFF

    fun encode(out: Bytes) {
        out.write(initCodeSize)
        compress(initCodeSize + 1, out)
        out.write(0)
    }

    private fun charOut(c: Int, out: Bytes) {
        accum[aCount++] = c.toByte()
        if (aCount >= 254) flush(out)
    }

    private fun flush(out: Bytes) {
        if (aCount > 0) {
            out.write(aCount)
            out.write(accum, 0, aCount)
            aCount = 0
        }
    }

    private fun clearBlock(out: Bytes) {
        htab.fill(-1)
        freeEnt = clearCode + 2
        clearFlg = true
        output(clearCode, out)
    }

    private fun compress(initBits: Int, out: Bytes) {
        gInitBits = initBits
        clearFlg = false
        nBits = gInitBits
        maxcode = maxCode(nBits)
        clearCode = 1 shl (initBits - 1)
        eofCode = clearCode + 1
        freeEnt = clearCode + 2
        aCount = 0
        var ent = nextPixel()
        var hshift = 0
        var fcode = hsize
        while (fcode < 65536) { hshift++; fcode *= 2 }
        hshift = 8 - hshift
        htab.fill(-1)
        output(clearCode, out)
        outer@ while (true) {
            val c = nextPixel()
            if (c == -1) break
            fcode = (c shl maxbits) + ent
            var i = (c shl hshift) xor ent
            if (htab[i] == fcode) { ent = codetab[i]; continue }
            if (htab[i] >= 0) {
                var disp = hsize - i
                if (i == 0) disp = 1
                do {
                    i -= disp
                    if (i < 0) i += hsize
                    if (htab[i] == fcode) { ent = codetab[i]; continue@outer }
                } while (htab[i] >= 0)
            }
            output(ent, out)
            ent = c
            if (freeEnt < maxmaxcode) {
                codetab[i] = freeEnt++
                htab[i] = fcode
            } else clearBlock(out)
        }
        output(ent, out)
        output(eofCode, out)
    }

    private fun output(code: Int, out: Bytes) {
        curAccum = curAccum and masks[curBits]
        curAccum = if (curBits > 0) curAccum or (code shl curBits) else code
        curBits += nBits
        while (curBits >= 8) {
            charOut(curAccum and 0xFF, out)
            curAccum = curAccum ushr 8
            curBits -= 8
        }
        if (freeEnt > maxcode || clearFlg) {
            if (clearFlg) {
                nBits = gInitBits
                maxcode = maxCode(nBits)
                clearFlg = false
            } else {
                nBits++
                maxcode = if (nBits == maxbits) maxmaxcode else maxCode(nBits)
            }
        }
        if (code == eofCode) {
            while (curBits > 0) {
                charOut(curAccum and 0xFF, out)
                curAccum = curAccum ushr 8
                curBits -= 8
            }
            flush(out)
        }
    }
}

/**
 * An animated GIF written frame by frame. [add] takes ARGB pixels of the full [width] × [height] picture
 * and how long the previous frame stayed on screen; [finish] returns the file.
 */
class GifWriter(val width: Int, val height: Int, /** Colours of its own (up to 255); null = the fixed ones. */ private val own: GifColors? = null, /** Goes round for ever; otherwise it stops at its end. */ forEver: Boolean = true) {
    private val out = Bytes()
    private var prev: ByteArray? = null
    // One frame is held back until the next arrives: only then is its time on screen known
    private var pending: Triple<ByteArray, IntArray, Int>? = null // indices of the changed box, box (x, y, w, h), 0

    init {
        out.ascii("GIF89a")
        out.short(width); out.short(height)
        out.write(0xF7) // global colour table, 256 entries
        out.write(TRANSPARENT); out.write(0)
        for (i in 0 until 256) {
            val c = own?.at(i) ?: paletteColor(i)
            out.write((c shr 16) and 0xFF); out.write((c shr 8) and 0xFF); out.write(c and 0xFF)
        }
        // Loop forever
        if (forEver) { out.write(0x21); out.write(0xFF); out.write(11); out.ascii("NETSCAPE2.0"); out.write(3); out.write(1); out.short(0); out.write(0) }
    }

    var frames = 0
        private set

    /** Adds a frame; [delayMs] is how long the previous frame was shown. */
    fun add(argb: IntArray, delayMs: Int) {
        val idx = quantize(argb)
        val p = prev
        var x0 = 0; var y0 = 0; var x1 = width - 1; var y1 = height - 1
        if (p != null) {
            x0 = width; y0 = height; x1 = -1; y1 = -1
            for (y in 0 until height) {
                val row = y * width
                for (x in 0 until width) if (idx[row + x] != p[row + x]) {
                    if (x < x0) x0 = x
                    if (x > x1) x1 = x
                    if (y < y0) y0 = y
                    if (y > y1) y1 = y
                }
            }
            if (x1 < 0) {
                // Nothing changed: the previous frame just stays longer
                pending?.let { pending = Triple(it.first, it.second, it.third + delayMs) }
                return
            }
        }
        pending?.let { writeFrame(it.first, it.second, it.third + delayMs) }
        val bw = x1 - x0 + 1
        val bh = y1 - y0 + 1
        val sub = ByteArray(bw * bh)
        for (y in 0 until bh) for (x in 0 until bw) {
            val i = (y0 + y) * width + x0 + x
            // Pixels that stay the same are left see-through, so the frame before shows
            sub[y * bw + x] = if (p != null && idx[i] == p[i]) TRANSPARENT.toByte() else idx[i]
        }
        pending = Triple(sub, intArrayOf(x0, y0, bw, bh), 0)
        prev = idx
        frames++
    }

    fun finish(lastDelayMs: Int = 1000): ByteArray {
        pending?.let { writeFrame(it.first, it.second, it.third + lastDelayMs) }
        pending = null
        out.write(0x3B)
        return out.toByteArray()
    }

    private fun writeFrame(sub: ByteArray, box: IntArray, delayMs: Int) {
        out.write(0x21); out.write(0xF9); out.write(4)
        out.write((1 shl 2) or 1) // keep the frame below, index 255 is see-through
        out.short(((delayMs + 5) / 10).coerceIn(2, 65535))
        out.write(TRANSPARENT); out.write(0)
        out.write(0x2C)
        out.short(box[0]); out.short(box[1]); out.short(box[2]); out.short(box[3])
        out.write(0)
        LzwEncoder(sub, 8).encode(out)
    }

    private fun quantize(argb: IntArray): ByteArray {
        if (own != null) return own.picture(argb, width, height)
        val r = ByteArray(width * height)
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val c = argb[row + x]
                // Ordered (Bayer) dithering: the same pattern every frame, so still areas never shimmer
                // Threshold in [0, 1): rounds each channel up or down so the pattern averages to the true colour
                val t = (BAYER[(y and 3) * 4 + (x and 3)] + 0.5f) / 16f
                val ri = (((c shr 16) and 0xFF) / 51f + t).toInt().coerceIn(0, 5)
                val gi = (((c shr 8) and 0xFF) / 42.5f + t).toInt().coerceIn(0, 6)
                val bi = ((c and 0xFF) / 51f + t).toInt().coerceIn(0, 5)
                r[row + x] = (ri * 42 + gi * 6 + bi).toByte()
            }
        }
        return r
    }

    companion object {
        const val TRANSPARENT = 255
        private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

        fun paletteColor(i: Int): Int {
            if (i >= 252) return 0x000000
            val ri = i / 42
            val gi = (i / 6) % 7
            val bi = i % 6
            val r = ri * 51
            val g = (gi * 42.5f).toInt().coerceAtMost(255)
            val b = bi * 51
            return (r shl 16) or (g shl 8) or b
        }

        /** [src] (sw × sh ARGB) shrunk to tw × th by averaging the pixels each one covers. */
        fun shrink(src: IntArray, sw: Int, sh: Int, tw: Int, th: Int): IntArray {
            if (tw == sw && th == sh) return src
            val out = IntArray(tw * th)
            for (y in 0 until th) {
                val sy0 = y * sh / th
                val sy1 = maxOf(sy0 + 1, (y + 1) * sh / th)
                for (x in 0 until tw) {
                    val sx0 = x * sw / tw
                    val sx1 = maxOf(sx0 + 1, (x + 1) * sw / tw)
                    var r = 0; var g = 0; var b = 0; var n = 0
                    var yy = sy0
                    while (yy < sy1) {
                        var xx = sx0
                        val row = yy * sw
                        while (xx < sx1) {
                            val c = src[row + xx]
                            r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF; n++
                            xx++
                        }
                        yy++
                    }
                    out[y * tw + x] = (0xFF shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
                }
            }
            return out
        }
    }
}
