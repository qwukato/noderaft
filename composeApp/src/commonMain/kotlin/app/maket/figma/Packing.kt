// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.figma

/*
 * What a Figma file is packed with, in plain Kotlin so that every platform reads it the same: deflate (RFC 1951) both ways,
 * Zstandard (RFC 8878) for reading, a ZIP and a SHA-1 for writing.
 */

class PackError(message: String) : Exception(message)

/** Bytes that grow. */
internal class Out(start: Int = 1024) {
    var data = ByteArray(start); private set
    var size = 0; private set
    fun room(n: Int) { if (size + n > data.size) data = data.copyOf(maxOf(data.size * 2, size + n)) }
    fun byte(v: Int) { room(1); data[size++] = v.toByte() }
    fun bytes(b: ByteArray, from: Int = 0, len: Int = b.size) { room(len); b.copyInto(data, size, from, from + len); size += len }
    fun u16(v: Int) { byte(v); byte(v ushr 8) }
    fun u32(v: Int) { u16(v); u16(v ushr 16) }
    fun fill(v: Int, len: Int) { room(len); data.fill(v.toByte(), size, size + len); size += len }
    /** Repeats what lies [back] bytes behind, [len] bytes of it (they may overlap). */
    fun again(back: Int, len: Int) {
        if (back <= 0 || back > size) throw PackError("bad distance")
        room(len)
        var s = size - back
        if (back >= len) data.copyInto(data, size, s, s + len) else for (i in 0 until len) data[size + i] = data[s++]
        size += len
    }
    fun done(): ByteArray = data.copyOf(size)
}

// ------------------------------------------------------------------ deflate

internal object Deflate {
    private val LEN_BASE = intArrayOf(3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258)
    private val LEN_BITS = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0)
    private val DIST_BASE = intArrayOf(1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577)
    private val DIST_BITS = intArrayOf(0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13)
    private val ORDER = intArrayOf(16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15)

    /** A code as a table: the next 15 bits (first bit lowest) → symbol shl 4 or its length. */
    private class Code(lengths: IntArray, n: Int) {
        val max = (0 until n).maxOfOrNull { lengths[it] } ?: 0
        val table = IntArray(1 shl maxOf(max, 1)) { -1 }
        init {
            val count = IntArray(16); for (i in 0 until n) count[lengths[i]]++
            count[0] = 0
            val next = IntArray(16); var c = 0
            for (b in 1..15) { c = (c + count[b - 1]) shl 1; next[b] = c }
            for (s in 0 until n) {
                val l = lengths[s]; if (l == 0) continue
                var r = 0; val v = next[l]++
                for (i in 0 until l) if (v shr i and 1 != 0) r = r or (1 shl (l - 1 - i))
                var i = r; val step = 1 shl l
                while (i < table.size) { table[i] = (s shl 4) or l; i += step }
            }
        }
    }

    private val fixedLit by lazy { Code(IntArray(288) { if (it < 144) 8 else if (it < 256) 9 else if (it < 280) 7 else 8 }, 288) }
    private val fixedDist by lazy { Code(IntArray(30) { 5 }, 30) }

    fun inflate(src: ByteArray, from: Int = 0, to: Int = src.size): ByteArray {
        val out = Out(maxOf(1024, (to - from) * 4))
        var pos = from; var hold = 0L; var bits = 0
        fun fill() { while (bits <= 48 && pos < to) { hold = hold or ((src[pos++].toLong() and 0xFF) shl bits); bits += 8 } }
        fun take(n: Int): Int { if (n == 0) return 0; if (bits < n) { fill(); if (bits < n) throw PackError("cut short") }; val v = (hold and ((1L shl n) - 1)).toInt(); hold = hold ushr n; bits -= n; return v }
        fun sym(c: Code): Int {
            if (bits < 15) fill()
            val e = c.table[(hold and (c.table.size - 1).toLong()).toInt()]
            val l = e and 15
            if (e < 0 || l > bits) throw PackError("bad code")
            hold = hold ushr l; bits -= l
            return e ushr 4
        }
        while (true) {
            val last = take(1); val kind = take(2)
            when (kind) {
                0 -> {
                    take(bits and 7)
                    val len = take(16); take(16)
                    // (whole bytes already taken in go first)
                    var left = len
                    while (left > 0 && bits >= 8) { out.byte(take(8)); left-- }
                    if (pos + left > to) throw PackError("cut short")
                    out.bytes(src, pos, left); pos += left
                }
                1, 2 -> {
                    val lit: Code; val dist: Code
                    if (kind == 1) { lit = fixedLit; dist = fixedDist } else {
                        val nl = take(5) + 257; val nd = take(5) + 1; val nc = take(4) + 4
                        val cl = IntArray(19); for (i in 0 until nc) cl[ORDER[i]] = take(3)
                        val cc = Code(cl, 19)
                        val all = IntArray(nl + nd); var i = 0
                        while (i < all.size) when (val s = sym(cc)) {
                            16 -> { val v = all[i - 1]; repeat(3 + take(2)) { all[i++] = v } }
                            17 -> i += 3 + take(3)
                            18 -> i += 11 + take(7)
                            else -> all[i++] = s
                        }
                        lit = Code(all, nl); dist = Code(all.copyOfRange(nl, nl + nd), nd)
                    }
                    while (true) {
                        val s = sym(lit)
                        if (s < 256) out.byte(s) else if (s == 256) break else {
                            val len = LEN_BASE[s - 257] + take(LEN_BITS[s - 257])
                            val d = sym(dist)
                            out.again(DIST_BASE[d] + take(DIST_BITS[d]), len)
                        }
                    }
                }
                else -> throw PackError("bad block")
            }
            if (last == 1) return out.done()
        }
    }

    /** Packs [src]: repeats are found within 32 KB, codes are the fixed ones — quick, and near enough to the best. */
    fun deflate(src: ByteArray): ByteArray {
        val out = Out(src.size / 2 + 64)
        var hold = 0; var bits = 0
        fun put(v: Int, n: Int) { hold = hold or (v shl bits); bits += n; while (bits >= 8) { out.byte(hold and 0xFF); hold = hold ushr 8; bits -= 8 } }
        fun code(v: Int, n: Int) { var r = 0; for (i in 0 until n) if (v shr i and 1 != 0) r = r or (1 shl (n - 1 - i)); put(r, n) }
        fun lit(s: Int) = when { s < 144 -> code(48 + s, 8); s < 256 -> code(400 + s - 144, 9); s < 280 -> code(s - 256, 7); else -> code(192 + s - 280, 8) }
        put(1, 1); put(1, 2)
        val head = IntArray(1 shl 15) { -1 }; val prev = IntArray(1 shl 15) { -1 }
        fun hash(i: Int) = (((src[i].toInt() and 0xFF) * 506832829 + (src[i + 1].toInt() and 0xFF) * 268582165 + (src[i + 2].toInt() and 0xFF) * 97531) ushr 11) and 0x7FFF
        var i = 0
        while (i < src.size) {
            var best = 0; var at = 0
            if (i + 3 <= src.size) {
                val h = hash(i)
                var c = head[h]; var tries = 48
                val max = minOf(258, src.size - i)
                while (c >= 0 && i - c <= 32768 && tries-- > 0) {
                    if (best == 0 || src[c + best] == src[i + best]) {
                        var l = 0; while (l < max && src[c + l] == src[i + l]) l++
                        if (l > best) { best = l; at = i - c; if (l == max) break }
                    }
                    val p = prev[c and 0x7FFF]
                    if (p >= c) break
                    c = p
                }
                prev[i and 0x7FFF] = head[h]; head[h] = i
            }
            if (best >= 4 || best == 3 && at < 4096) {
                var k = LEN_BASE.size - 1; while (LEN_BASE[k] > best) k--
                lit(257 + k); put(best - LEN_BASE[k], LEN_BITS[k])
                var d = DIST_BASE.size - 1; while (DIST_BASE[d] > at) d--
                code(d, 5); put(at - DIST_BASE[d], DIST_BITS[d])
                for (j in i + 1 until i + best) if (j + 3 <= src.size) { val h = hash(j); prev[j and 0x7FFF] = head[h]; head[h] = j }
                i += best
            } else lit(src[i++].toInt() and 0xFF)
        }
        lit(256)
        if (bits > 0) out.byte(hold and 0xFF)
        return out.done()
    }
}

// ------------------------------------------------------------------ Zstandard

internal object Zstd {
    fun isIt(b: ByteArray, at: Int = 0) = b.size >= at + 4 && b[at] == 0x28.toByte() && b[at + 1] == 0xB5.toByte() && b[at + 2] == 0x2F.toByte() && b[at + 3] == 0xFD.toByte()

    private val LL_BASE = intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 18, 20, 22, 24, 28, 32, 40, 48, 64, 128, 256, 512, 1024, 2048, 4096, 8192, 16384, 32768, 65536)
    private val LL_BITS = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 3, 3, 4, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16)
    private val ML_BASE = IntArray(53) { i -> if (i < 32) i + 3 else intArrayOf(35, 37, 39, 41, 43, 47, 51, 59, 67, 83, 99, 131, 259, 515, 1027, 2051, 4099, 8195, 16387, 32771, 65539)[i - 32] }
    private val ML_BITS = IntArray(53) { i -> if (i < 32) 0 else intArrayOf(1, 1, 1, 1, 2, 2, 3, 3, 4, 4, 5, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16)[i - 32] }
    private val LL_NORM = intArrayOf(4, 3, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 1, 1, 1, 2, 2, 2, 2, 2, 2, 2, 2, 2, 3, 2, 1, 1, 1, 1, 1, -1, -1, -1, -1)
    private val ML_NORM = intArrayOf(1, 4, 3, 2, 2, 2, 2, 2, 2, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, -1, -1, -1, -1, -1, -1, -1)
    private val OF_NORM = intArrayOf(1, 1, 1, 1, 1, 1, 2, 2, 2, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, -1, -1, -1, -1, -1)

    private class Fse(val log: Int, val symbol: IntArray, val bits: IntArray, val base: IntArray)

    private fun table(norm: IntArray, n: Int, log: Int): Fse {
        val size = 1 shl log
        val symbol = IntArray(size); val next = IntArray(n)
        var high = size - 1
        for (s in 0 until n) if (norm[s] == -1) { symbol[high--] = s; next[s] = 1 } else next[s] = norm[s]
        val step = (size shr 1) + (size shr 3) + 3; val mask = size - 1
        var p = 0
        for (s in 0 until n) for (i in 0 until norm[s]) { symbol[p] = s; do { p = (p + step) and mask } while (p > high) }
        val bits = IntArray(size); val base = IntArray(size)
        for (i in 0 until size) { val x = next[symbol[i]]++; val b = log - (31 - x.countLeadingZeroBits()); bits[i] = b; base[i] = (x shl b) - size }
        return Fse(log, symbol, bits, base)
    }

    private fun one(s: Int) = Fse(0, intArrayOf(s), intArrayOf(0), intArrayOf(0))

    private val llFixed by lazy { table(LL_NORM, LL_NORM.size, 6) }
    private val mlFixed by lazy { table(ML_NORM, ML_NORM.size, 6) }
    private val ofFixed by lazy { table(OF_NORM, OF_NORM.size, 5) }

    /** Reads a table's description at [at]; returns it and where it ends. */
    private fun readTable(b: ByteArray, at: Int, end: Int, maxLog: Int, maxSymbol: Int): Pair<Fse, Int> {
        var bit = at * 8
        fun peek(n: Int): Int { var v = 0; for (i in 0 until n) { val q = bit + i; if (q shr 3 < end && (b[q shr 3].toInt() shr (q and 7)) and 1 != 0) v = v or (1 shl i) }; return v }
        val log = peek(4) + 5; bit += 4
        if (log > maxLog) throw PackError("bad table")
        val norm = IntArray(maxSymbol + 1)
        var left = (1 shl log) + 1; var s = 0
        while (left > 1 && s <= maxSymbol) {
            val n = 32 - left.countLeadingZeroBits()
            val max = (1 shl n) - 1 - left
            var v = peek(n)
            val low = v and ((1 shl (n - 1)) - 1)
            if (low < max) { v = low; bit += n - 1 } else { if (v >= 1 shl (n - 1)) v -= max; bit += n }
            val p = v - 1
            norm[s++] = p
            left -= if (p < 0) 1 else p
            if (p == 0) while (true) { val r = peek(2); bit += 2; s += r; if (r != 3) break }
        }
        return table(norm, minOf(s, maxSymbol + 1), log) to (bit + 7) / 8
    }

    /** Bits read from the end backwards. */
    private class Back(val b: ByteArray, val start: Int, end: Int) {
        var pos: Int
        init {
            if (end <= start) throw PackError("empty stream")
            val last = b[end - 1].toInt() and 0xFF
            if (last == 0) throw PackError("bad stream")
            pos = (end - start) * 8 - (last.countLeadingZeroBits() - 24) - 1
        }
        /** The [n] bits before the place read up to now (missing ones are zeros). */
        fun peek(n: Int): Int {
            if (n == 0) return 0
            var from = pos - n; var short = 0
            if (from < 0) { short = -from; from = 0 }
            if (short >= n) return 0
            var v = 0L; val first = from shr 3; val last = (pos - 1) shr 3
            for (i in last downTo first) v = (v shl 8) or (b[start + i].toLong() and 0xFF)
            return (((v ushr (from and 7)) and ((1L shl (n - short)) - 1)) shl short).toInt()
        }
        fun take(n: Int): Int { val v = peek(n); pos -= n; return v }
    }

    private class Huff(val log: Int, val symbol: ByteArray, val bits: ByteArray)

    private fun huffTable(w: IntArray, count: Int): Huff {
        var sum = 0; for (i in 0 until count) if (w[i] > 0) sum += 1 shl (w[i] - 1)
        val log = 32 - sum.countLeadingZeroBits()
        val rest = (1 shl log) - sum
        if (rest <= 0 || rest and (rest - 1) != 0) throw PackError("bad tree")
        w[count] = 32 - rest.countLeadingZeroBits()
        val n = count + 1
        val symbol = ByteArray(1 shl log); val bits = ByteArray(1 shl log)
        // Longest codes (the smallest weights) come first
        var p = 0
        for (weight in 1..log) for (s in 0 until n) if (w[s] == weight) {
            val len = 1 shl (weight - 1); val nb = (log + 1 - weight).toByte()
            for (i in p until p + len) { symbol[i] = s.toByte(); bits[i] = nb }
            p += len
        }
        return Huff(log, symbol, bits)
    }

    private fun readHuff(b: ByteArray, at: Int, end: Int): Pair<Huff, Int> {
        val h = b[at].toInt() and 0xFF
        val w = IntArray(256); var n = 0
        if (h >= 128) {
            n = h - 127
            for (i in 0 until n) { val v = b[at + 1 + i / 2].toInt() and 0xFF; w[i] = if (i % 2 == 0) v shr 4 else v and 15 }
            return huffTable(w, n) to at + 1 + (n + 1) / 2
        }
        val stop = at + 1 + h
        if (stop > end) throw PackError("cut short")
        val (t, from) = readTable(b, at + 1, stop, 6, 255)
        val r = Back(b, from, stop)
        var s1 = r.take(t.log); var s2 = r.take(t.log)
        while (true) {
            w[n++] = t.symbol[s1]
            if (r.pos < t.bits[s1]) { w[n++] = t.symbol[s2]; break }
            s1 = t.base[s1] + r.take(t.bits[s1])
            w[n++] = t.symbol[s2]
            if (r.pos < t.bits[s2]) { w[n++] = t.symbol[s1]; break }
            s2 = t.base[s2] + r.take(t.bits[s2])
        }
        return huffTable(w, n) to stop
    }

    private fun stream(h: Huff, b: ByteArray, from: Int, to: Int, dst: ByteArray, at: Int, len: Int) {
        val r = Back(b, from, to)
        for (i in at until at + len) { val k = r.peek(h.log); dst[i] = h.symbol[k]; r.pos -= h.bits[k] }
        if (r.pos != 0) throw PackError("bad literals")
    }

    fun decode(b: ByteArray, from: Int = 0, to: Int = b.size): ByteArray {
        var at = from
        val out = Out(maxOf(4096, (to - from) * 4))
        fun u8(i: Int) = b[i].toInt() and 0xFF
        while (at + 4 <= to) {
            // (a frame that is only a note)
            if (u8(at + 1) == 0x2A && u8(at + 2) == 0x4D && u8(at + 3) == 0x18) { at += 8 + (u8(at + 4) or (u8(at + 5) shl 8) or (u8(at + 6) shl 16) or (u8(at + 7) shl 24)); continue }
            if (!isIt(b, at)) throw PackError("not zstd")
            at += 4
            val d = u8(at++)
            val single = d and 0x20 != 0
            if (!single) at++
            at += intArrayOf(0, 1, 2, 4)[d and 3]
            at += when (d shr 6) { 0 -> if (single) 1 else 0; 1 -> 2; 2 -> 4; else -> 8 }
            var huff: Huff? = null; var ll: Fse? = null; var of: Fse? = null; var ml: Fse? = null
            var r1 = 1; var r2 = 4; var r3 = 8
            while (true) {
                val h = u8(at) or (u8(at + 1) shl 8) or (u8(at + 2) shl 16); at += 3
                val size = h shr 3; val last = h and 1
                when ((h shr 1) and 3) {
                    0 -> { out.bytes(b, at, size); at += size }
                    1 -> { out.fill(u8(at), size); at++ }
                    2 -> {
                        val end = at + size
                        if (end > to) throw PackError("cut short")
                        // ---- literals
                        val l0 = u8(at); val kind = l0 and 3; val sf = (l0 shr 2) and 3
                        val lits: ByteArray
                        if (kind < 2) {
                            val n: Int
                            when (sf) { 0, 2 -> { n = l0 shr 3; at += 1 }; 1 -> { n = (l0 shr 4) or (u8(at + 1) shl 4); at += 2 }; else -> { n = (l0 shr 4) or (u8(at + 1) shl 4) or (u8(at + 2) shl 12); at += 3 } }
                            if (kind == 0) { lits = b.copyOfRange(at, at + n); at += n } else { lits = ByteArray(n) { _ -> b[at] }; at++ }
                        } else {
                            val head = if (sf < 2) 3 else if (sf == 2) 4 else 5
                            var v = 0L; for (i in head - 1 downTo 0) v = (v shl 8) or u8(at + i).toLong()
                            val w = if (sf < 2) 10 else if (sf == 2) 14 else 18
                            val n = ((v shr 4) and ((1L shl w) - 1)).toInt(); val packed = ((v shr (4 + w)) and ((1L shl w) - 1)).toInt()
                            at += head
                            val stop = at + packed
                            if (kind == 2) { val (t, a) = readHuff(b, at, stop); huff = t; at = a }
                            val t = huff ?: throw PackError("no tree")
                            lits = ByteArray(n)
                            if (sf == 0) stream(t, b, at, stop, lits, 0, n) else {
                                val s1 = u8(at) or (u8(at + 1) shl 8); val s2 = u8(at + 2) or (u8(at + 3) shl 8); val s3 = u8(at + 4) or (u8(at + 5) shl 8)
                                at += 6
                                val each = (n + 3) / 4
                                stream(t, b, at, at + s1, lits, 0, each); at += s1
                                stream(t, b, at, at + s2, lits, each, each); at += s2
                                stream(t, b, at, at + s3, lits, each * 2, each); at += s3
                                stream(t, b, at, stop, lits, each * 3, n - each * 3)
                            }
                            at = stop
                        }
                        // ---- sequences
                        var n = u8(at++)
                        if (n >= 128) { if (n < 255) n = ((n - 128) shl 8) + u8(at++) else { n = u8(at) + (u8(at + 1) shl 8) + 0x7F00; at += 2 } }
                        var lit = 0
                        if (n > 0) {
                            val modes = u8(at++)
                            fun pick(mode: Int, fixed: Fse, was: Fse?, maxLog: Int, maxSym: Int): Fse = when (mode) {
                                0 -> fixed
                                1 -> one(u8(at++))
                                2 -> readTable(b, at, end, maxLog, maxSym).let { (t, a) -> at = a; t }
                                else -> was ?: throw PackError("no table")
                            }
                            val tl = pick(modes shr 6, llFixed, ll, 9, 35); ll = tl
                            val to2 = pick((modes shr 4) and 3, ofFixed, of, 8, 31); of = to2
                            val tm = pick((modes shr 2) and 3, mlFixed, ml, 9, 52); ml = tm
                            val r = Back(b, at, end)
                            var sl = r.take(tl.log); var so = r.take(to2.log); var sm = r.take(tm.log)
                            for (i in 0 until n) {
                                val oc = to2.symbol[so]; val lc = tl.symbol[sl]; val mc = tm.symbol[sm]
                                val ov = (1 shl oc) + r.take(oc)
                                val mLen = ML_BASE[mc] + r.take(ML_BITS[mc])
                                val lLen = LL_BASE[lc] + r.take(LL_BITS[lc])
                                val off: Int
                                if (ov > 3) { off = ov - 3; r3 = r2; r2 = r1; r1 = off } else {
                                    val k = if (lLen == 0) ov + 1 else ov
                                    off = when (k) { 1 -> r1; 2 -> r2; 3 -> r3; else -> r1 - 1 }
                                    if (k != 1) { if (k != 2) r3 = r2; r2 = r1; r1 = off }
                                }
                                if (i < n - 1) {
                                    sl = tl.base[sl] + r.take(tl.bits[sl])
                                    sm = tm.base[sm] + r.take(tm.bits[sm])
                                    so = to2.base[so] + r.take(to2.bits[so])
                                }
                                out.bytes(lits, lit, lLen); lit += lLen
                                out.again(off, mLen)
                            }
                        }
                        out.bytes(lits, lit, lits.size - lit)
                        at = end
                    }
                    else -> throw PackError("bad block")
                }
                if (last == 1) break
            }
            if (d and 4 != 0) at += 4
        }
        return out.done()
    }
}

// ------------------------------------------------------------------ ZIP and SHA-1

internal object Crc {
    private val table = IntArray(256) { i -> var c = i; repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }; c }
    fun of(b: ByteArray): Int { var c = -1; for (x in b) c = table[(c xor x.toInt()) and 0xFF] xor (c ushr 8); return c.inv() }
}

/** A ZIP of [files], stored as they are (what goes into a .fig is packed already). */
internal fun zipOf(files: List<Pair<String, ByteArray>>): ByteArray {
    val out = Out(files.sumOf { it.second.size } + files.size * 128 + 64)
    val dir = Out()
    for ((name, data) in files) {
        val n = name.encodeToByteArray(); val at = out.size; val crc = Crc.of(data)
        fun head(o: Out) { o.u16(20); o.u16(0x0800); o.u16(0); o.u16(0); o.u16(0x5421); o.u32(crc); o.u32(data.size); o.u32(data.size); o.u16(n.size); o.u16(0) }
        out.u32(0x04034B50); head(out); out.bytes(n); out.bytes(data)
        dir.u32(0x02014B50); dir.u16(20); head(dir); dir.u16(0); dir.u16(0); dir.u16(0); dir.u32(0); dir.u32(at); dir.bytes(n)
    }
    val start = out.size
    out.bytes(dir.data, 0, dir.size)
    out.u32(0x06054B50); out.u16(0); out.u16(0); out.u16(files.size); out.u16(files.size); out.u32(dir.size); out.u32(start); out.u16(0)
    return out.done()
}

/** The files of a ZIP by name. (The system's own unzip is quicker with big ones; this one needs nothing of it.) */
internal fun unzipAll(b: ByteArray): Map<String, ByteArray> {
    fun u16(i: Int) = (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8)
    fun u32(i: Int) = u16(i) or (u16(i + 2) shl 16)
    var e = b.size - 22
    while (e >= 0 && u32(e) != 0x06054B50) e--
    if (e < 0) throw PackError("not a zip")
    val out = LinkedHashMap<String, ByteArray>()
    var p = u32(e + 16)
    repeat(u16(e + 10)) {
        if (u32(p) != 0x02014B50) return out
        val method = u16(p + 10); val packed = u32(p + 20); val nl = u16(p + 28); val at = u32(p + 42)
        val name = b.decodeToString(p + 46, p + 46 + nl)
        p += 46 + nl + u16(p + 30) + u16(p + 32)
        if (!name.endsWith("/")) {
            val data = at + 30 + u16(at + 26) + u16(at + 28)
            out[name] = when (method) { 0 -> b.copyOfRange(data, data + packed); 8 -> Deflate.inflate(b, data, data + packed); 93 -> Zstd.decode(b, data, data + packed); else -> throw PackError("zip method $method") }
        }
    }
    return out
}

internal fun sha1(b: ByteArray): ByteArray {
    val len = b.size.toLong() * 8
    val m = b.copyOf(((b.size + 8) / 64 + 1) * 64)
    m[b.size] = 0x80.toByte()
    for (i in 0 until 8) m[m.size - 1 - i] = (len ushr (8 * i)).toByte()
    var h0 = 0x67452301; var h1 = 0xEFCDAB89.toInt(); var h2 = 0x98BADCFE.toInt(); var h3 = 0x10325476; var h4 = 0xC3D2E1F0.toInt()
    val w = IntArray(80)
    for (o in m.indices step 64) {
        for (i in 0 until 16) w[i] = ((m[o + i * 4].toInt() and 0xFF) shl 24) or ((m[o + i * 4 + 1].toInt() and 0xFF) shl 16) or ((m[o + i * 4 + 2].toInt() and 0xFF) shl 8) or (m[o + i * 4 + 3].toInt() and 0xFF)
        for (i in 16 until 80) w[i] = (w[i - 3] xor w[i - 8] xor w[i - 14] xor w[i - 16]).rotateLeft(1)
        var a = h0; var c1 = h1; var c = h2; var d = h3; var e = h4
        for (i in 0 until 80) {
            val f: Int; val k: Int
            when { i < 20 -> { f = (c1 and c) or (c1.inv() and d); k = 0x5A827999 }; i < 40 -> { f = c1 xor c xor d; k = 0x6ED9EBA1 }
                i < 60 -> { f = (c1 and c) or (c1 and d) or (c and d); k = 0x8F1BBCDC.toInt() }; else -> { f = c1 xor c xor d; k = 0xCA62C1D6.toInt() } }
            val t = a.rotateLeft(5) + f + e + k + w[i]
            e = d; d = c; c = c1.rotateLeft(30); c1 = a; a = t
        }
        h0 += a; h1 += c1; h2 += c; h3 += d; h4 += e
    }
    return intArrayOf(h0, h1, h2, h3, h4).let { h -> ByteArray(20) { i -> (h[i / 4] ushr (24 - 8 * (i % 4))).toByte() } }
}

internal fun ByteArray.hex(): String = buildString(size * 2) { for (x in this@hex) { val v = x.toInt() and 0xFF; append("0123456789abcdef"[v shr 4]); append("0123456789abcdef"[v and 15]) } }
