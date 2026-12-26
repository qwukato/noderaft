// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

/**
 * What a font file says about itself: the family and the style from its name table, the weight from OS/2, the slant, and
 * whether it is a variable font. A file's own name is no guide — "font.ttf", "download (3).otf" — these are.
 */
class FontInfo(val family: String, val style: String, val weight: Int, val italic: Boolean, val variable: IntRange?)

object FontFile {
    /** Reads a .ttf, .otf or the first face of a .ttc; null when the bytes aren't a font. */
    fun read(b: ByteArray): FontInfo? = runCatching { parse(b) }.getOrNull()

    fun isFont(b: ByteArray): Boolean = b.size > 12 && tag(b, 0) in KINDS

    private val KINDS = setOf("\u0000\u0001\u0000\u0000", "OTTO", "true", "ttcf")
    private fun tag(b: ByteArray, o: Int) = CharArray(4) { (b[o + it].toInt() and 0xFF).toChar() }.concatToString()
    private fun u16(b: ByteArray, o: Int) = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)
    private fun u32(b: ByteArray, o: Int) = (u16(b, o) shl 16) or u16(b, o + 2)

    private fun parse(b: ByteArray): FontInfo? {
        if (!isFont(b)) return null
        val at = if (tag(b, 0) == "ttcf") u32(b, 12) else 0
        val tables = HashMap<String, Int>()
        for (i in 0 until u16(b, at + 4)) { val r = at + 12 + i * 16; tables[tag(b, r)] = u32(b, r + 8) }
        val names = tables["name"]?.let { names(b, it) } ?: return null
        val family = (names[16] ?: names[1])?.trim()?.ifBlank { null } ?: return null
        val style = (names[17] ?: names[2]).orEmpty().trim()
        var weight = tables["OS/2"]?.let { u16(b, it + 4) }?.takeIf { it in 1..1000 }
        val slant = (tables["OS/2"]?.let { u16(b, it + 62) and 1 } ?: 0) or (tables["head"]?.let { (u16(b, it + 44) shr 1) and 1 } ?: 0)
        // The style's words say more than the number: many fonts leave 400 in every file
        val said = weightOf(style)
        if (weight == null || said != null && (weight == 400 || said != 400)) weight = said ?: weight ?: 400
        val axis = tables["fvar"]?.let { axis(b, it) }
        return FontInfo(family, style, ((weight + 50) / 100 * 100).coerceIn(100, 900), slant != 0 || italicOf(style), axis)
    }

    /** The names by their number, English first. */
    private fun names(b: ByteArray, at: Int): Map<Int, String> {
        val best = HashMap<Int, Pair<Int, String>>()
        val store = at + u16(b, at + 4)
        for (i in 0 until u16(b, at + 2)) {
            val r = at + 6 + i * 12
            val platform = u16(b, r); val lang = u16(b, r + 4); val id = u16(b, r + 6)
            if (id !in intArrayOf(1, 2, 16, 17)) continue
            val len = u16(b, r + 8); val o = store + u16(b, r + 10)
            if (o + len > b.size) continue
            val text = if (platform == 1) CharArray(len) { (b[o + it].toInt() and 0xFF).toChar() }.concatToString()
                else CharArray(len / 2) { u16(b, o + it * 2).toChar() }.concatToString()
            val rank = when { platform == 3 && lang == 0x409 -> 0; platform == 0 -> 1; platform == 1 && lang == 0 -> 2; platform == 3 -> 3; else -> 4 }
            if (text.isNotBlank() && rank < (best[id]?.first ?: 9)) best[id] = rank to text
        }
        return best.mapValues { it.value.second }
    }

    /** The weights a variable font covers. */
    private fun axis(b: ByteArray, at: Int): IntRange? {
        val first = at + u16(b, at + 4); val size = u16(b, at + 10)
        for (i in 0 until u16(b, at + 8)) {
            val r = first + i * size
            if (tag(b, r) == "wght") return (u32(b, r + 4) shr 16)..(u32(b, r + 12) shr 16)
        }
        return null
    }

    /** "SemiBold Italic" → 600; null when no weight is named. */
    fun weightOf(style: String): Int? {
        val n = style.lowercase().filter { it.isLetterOrDigit() }
        return when {
            "hairline" in n || "thin" in n -> 100
            "extralight" in n || "ultralight" in n -> 200
            "semilight" in n || "demilight" in n -> 300
            "light" in n -> 300
            "semibold" in n || "demibold" in n || n == "demi" -> 600
            "extrabold" in n || "ultrabold" in n -> 800
            "bold" in n -> 700
            "medium" in n -> 500
            "black" in n || "heavy" in n -> 900
            "regular" in n || "normal" in n || "roman" in n || n == "book" || n == "text" -> 400
            else -> null
        }
    }

    fun italicOf(style: String): Boolean = style.lowercase().let { "italic" in it || "oblique" in it }
}
