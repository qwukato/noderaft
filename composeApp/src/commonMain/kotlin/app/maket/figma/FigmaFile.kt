// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.figma

import kotlin.io.encoding.Base64

/**
 * A Figma file, or a piece copied in Figma, taken out of its packing: every layer as a flat list of records, the outlines and
 * other loose bytes they point at by number, and the pictures by their fingerprint.
 */
class FigmaFile(
    val name: String,
    val records: List<Fields>,
    internal val blobs: List<ByteArray>,
    val images: Map<String, ByteArray>,
    /** A piece from the clipboard rather than a whole file. */
    val piece: Boolean = false,
    /** Children come with their instances (Figma's web API gives them so; its files keep only what differs from the main component). */
    internal val whole: Boolean = false,
    /** A piece from the clipboard: the design in Figma it was copied from. */
    val source: String? = null,
) {
    companion object {
        /** What this app has no use for: it isn't kept while reading. */
        private val SKIP = setOf(
            "editInfo", "pluginData", "pluginRelaunchData", "exportSettings", "guides", "layoutGrids", "aiChatThread", "chatMessages", "sourceCode", "codeSnapshot", "codeSyntax",
            "annotations", "measurements", "imageThumbnail", "thumbHash", "thumbHashBase64", "sharedSymbolMappings", "logicalIndexToCharacterOffsetMap", "fontMetaDataKeys",
            "symbolLinks", "overrideStash", "overrideStashV2", "handoffStatusMap", "libraryMoveHistory", "ancestorPathBeforeDeletion", "mentionBoxes", "hyperlinkBoxes", "derivedImmutableFrameData",
        )

        private fun starts(b: ByteArray, at: Int, s: String) = b.size >= at + s.length && s.indices.all { b[at + it] == s[it].code.toByte() }

        private fun isCanvas(b: ByteArray) = starts(b, 0, "fig-") && b.size > 16

        /** Whether these are the bytes of a Figma file (Design, Slides, FigJam…), zipped or not. */
        fun isIt(b: ByteArray): Boolean {
            if (isCanvas(b)) return true
            if (!starts(b, 0, "PK\u0003\u0004") || b.size < 30) return false
            // (its first files are always these)
            val head = b.decodeToString(30, minOf(b.size, 30 + (b[26].toInt() and 0xFF)))
            return head == "canvas.fig" || head == "canvas" || head == "meta.json" || head == "thumbnail.png" || head.startsWith("images/")
        }

        fun read(b: ByteArray, name: String = ""): FigmaFile {
            if (isCanvas(b)) return canvas(b, name, emptyMap(), false)
            val zip = unzipAll(b)
            val main = zip["canvas.fig"] ?: zip["canvas"] ?: zip.values.firstOrNull { isCanvas(it) } ?: throw PackError("no canvas inside")
            val said = zip["meta.json"]?.decodeToString()?.let { Regex("\"file_name\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(it)?.groupValues?.get(1) }?.let(::plain)
            val images = zip.entries.filter { it.key.startsWith("images/") && it.value.size > 8 }.associate { it.key.removePrefix("images/") to it.value }
            return canvas(main, said?.ifBlank { null } ?: name, images, false)
        }

        /** The escapes of a JSON string. */
        private fun plain(s: String) = s.replace(Regex("\\\\u([0-9a-fA-F]{4})")) { it.groupValues[1].toInt(16).toChar().toString() }.replace("\\\"", "\"").replace("\\/", "/").replace("\\\\", "\\")

        /** What Figma puts on the clipboard: a web page with nothing to see and the layers packed into it. Null when it isn't that. */
        fun fromClipboard(html: String): FigmaFile? {
            val a = html.indexOf("(figma)"); if (a < 0) return null
            val z = html.indexOf("(/figma)", a); if (z < 0) return null
            val text = html.substring(a + 7, z).filter { it.isLetterOrDigit() || it == '+' || it == '/' }
            val base = Base64.Default.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)
            // (beside it: which design it is from)
            val said = Regex("\\(figmeta\\)([A-Za-z0-9+/=]+)").find(html)?.let { m -> runCatching { base.decode(m.groupValues[1]).decodeToString() }.getOrNull() }
            val from = said?.let { Regex("\"fileKey\"\\s*:\\s*\"([A-Za-z0-9]+)\"").find(it)?.groupValues?.get(1) }
            return runCatching { canvas(base.decode(text), "", emptyMap(), true, from) }.getOrNull()
        }

        private fun open(b: ByteArray, from: Int, to: Int): ByteArray = when {
            Zstd.isIt(b, from) -> Zstd.decode(b, from, to)
            // (some writers put zlib's two bytes in front)
            b[from] == 0x78.toByte() && (((b[from].toInt() and 0xFF) shl 8) or (b[from + 1].toInt() and 0xFF)) % 31 == 0 ->
                runCatching { Deflate.inflate(b, from + 2, to) }.getOrElse { Deflate.inflate(b, from, to) }
            else -> Deflate.inflate(b, from, to)
        }

        private fun canvas(b: ByteArray, name: String, images: Map<String, ByteArray>, piece: Boolean, source: String? = null): FigmaFile {
            if (!isCanvas(b)) throw PackError("not a Figma canvas")
            fun u32(i: Int) = (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8) or ((b[i + 2].toInt() and 0xFF) shl 16) or ((b[i + 3].toInt() and 0xFF) shl 24)
            val chunks = ArrayList<Pair<Int, Int>>()
            var p = 12
            while (p + 4 <= b.size) { val n = u32(p); if (n <= 0 || p + 4 + n > b.size) break; chunks += p + 4 to p + 4 + n; p += 4 + n }
            if (chunks.size < 2) throw PackError("no layers inside")
            val kiwi = Kiwi.schema(open(b, chunks[0].first, chunks[0].second))
            val data = open(b, chunks[1].first, chunks[1].second)
            // Where each letter stood is of use only for texts of moderate files; in giant ones it is most of what there is
            val m = kiwi.read(data, "Message", if (data.size > 80_000_000) SKIP + "glyphs" else SKIP)
            return FigmaFile(name, m.list("nodeChanges"), m.list("blobs").map { it.bytes("bytes") ?: ByteArray(0) }, images, piece, source = source)
        }
    }
}
