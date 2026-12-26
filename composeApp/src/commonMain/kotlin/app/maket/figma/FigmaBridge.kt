// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.figma

import androidx.compose.ui.text.TextMeasurer
import app.maket.editor.FontRegistry
import app.maket.editor.ImageCache
import app.maket.editor.IosFonts
import app.maket.editor.ONE_FONT
import app.maket.editor.layoutNode
import app.maket.editor.renderPng
import app.maket.editor.withLiveUnrolled
import app.maket.model.Document
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.platform.nowMillis
import app.maket.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.io.encoding.Base64

/** The way between this app and Figma: whole designs and pieces of them, there and back. */
object FigmaBridge {
    /** A design taken from Figma, and what of it couldn't be found: fonts by name, pictures by number. */
    class Taken(val doc: Document, val fonts: List<String>, val pictures: Int) {
        /** What is worth saying about it; null when all of it came. */
        fun note(): String? = listOfNotNull(
            fonts.takeIf { it.isNotEmpty() }?.let { f ->
                val names = f.take(6).joinToString(", ") + if (f.size > 6) "…" else ""
                tr("These fonts aren’t on Google Fonts, similar ones stand in for them: $names. Add their files and open the design again to see it exactly.", "Этих шрифтов нет в Google Fonts, вместо них похожие: $names. Добавьте их файлы и откройте дизайн ещё раз, тогда будет точно как в Figma.")
            },
            pictures.takeIf { it > 0 }?.let { tr("Pictures that aren’t in the file: $it.", "Картинок нет в самом файле: $it.") },
        ).joinToString("\n\n").ifEmpty { null }
    }

    suspend fun design(file: FigmaFile, say: (String) -> Unit): Taken {
        say(tr("Building the layers…", "Собираем слои…"))
        val read = FigmaRead(file)
        val doc = withContext(Dispatchers.Default) { read.document() }
        val lost = fonts(read.families, say)
        return Taken(doc.copy(createdAt = nowMillis(), updatedAt = nowMillis()), lost, read.missing.size)
    }

    /** Gets the fonts [families] that aren't here from Google Fonts; returns those that aren't there either. */
    suspend fun fonts(families: Collection<String>, say: (String) -> Unit): List<String> {
        FontRegistry.ensure()
        val need = families.filter { it != ONE_FONT && !FontRegistry.has(it) }
        if (need.isEmpty()) return emptyList()
        val gate = Semaphore(3)
        return coroutineScope {
            need.map { name ->
                async {
                    val ok = gate.withPermit {
                        say(tr("Font: $name", "Шрифт: $name"))
                        val face = IosFonts.face(name)
                        withTimeoutOrNull(30_000) { runCatching { if (face != null) IosFonts.ensure(face) else FontRegistry.downloadGoogleFont(name) }.getOrDefault(false) } ?: false
                    }
                    name.takeIf { !ok }
                }
            }.awaitAll().filterNotNull()
        }
    }

    /**
     * Texts set in fonts nobody has ([lost]) are drawn in another face: their letters are moved closer or apart so that they take the
     * room they had, and what stands around them stays in its place.
     */
    fun keepRoom(nodes: List<Node>, lost: Collection<String>, m: TextMeasurer): List<Node> {
        if (lost.isEmpty()) return nodes
        return nodes.map { n ->
            if (n.type != NodeType.TEXT || n.fontFamily !in lost || n.text.isBlank() || n.w <= 1f) return@map n
            val most = n.fontSize * 0.12f
            if (n.autoWidth) {
                val letters = n.text.lines().maxOf { it.length }.coerceAtLeast(1)
                val by = ((n.w - m.layoutNode(n).size.width) / letters).coerceIn(-most, most)
                return@map if (kotlin.math.abs(by) < 0.02f) n else n.copy(letterSpacing = n.letterSpacing + by)
            }
            val rows = if (n.lineHeight > 0f) kotlin.math.round(n.h / n.lineHeight).toInt() else return@map n
            var out = n
            for (k in 1..6) { if (m.layoutNode(out).lineCount <= rows) break; out = n.copy(letterSpacing = n.letterSpacing - most * k / 6f) }
            out
        }
    }

    /** [doc] as a `.fig` file, its first page on the cover. */
    suspend fun fig(doc: Document, measurer: TextMeasurer?): ByteArray = withContext(Dispatchers.Default) {
        val whole = doc.withLiveUnrolled()
        val page = whole.pages.first()
        val cache = ImageCache()
        val top = page.nodes.filter { it.parentId == null && it.visible }.take(60)
        val cover = measurer?.let { m ->
            val w = (top.maxOfOrNull { it.x + it.w } ?: 1f) - (top.minOfOrNull { it.x } ?: 0f); val h = (top.maxOfOrNull { it.y + it.h } ?: 1f) - (top.minOfOrNull { it.y } ?: 0f)
            runCatching { renderPng(top, whole, page.nodes, m, cache, (400f / maxOf(w, h, 1f)).coerceAtMost(1f)) }.getOrNull()
        }
        FigmaWrite(whole, picture(whole, measurer, cache)).file(cover)
    }

    /** The layers [roots] of page [nodes] as what Figma pastes. */
    suspend fun clip(doc: Document, nodes: List<Node>, roots: Set<String>, measurer: TextMeasurer?): String = withContext(Dispatchers.Default) {
        val list = nodes.withLiveUnrolled(doc.pages)
        FigmaWrite(doc, picture(doc.copy(pages = listOf(doc.pages.first().copy(nodes = list))), measurer, ImageCache())).clipboard(list.filter { it.id in roots }, list)
    }

    private fun picture(doc: Document, measurer: TextMeasurer?, cache: ImageCache): ((Node, List<Node>) -> ByteArray?)? =
        measurer?.let { m -> { n, all -> runCatching { renderPng(listOf(n), doc, all, m, cache, 2f) }.getOrNull() } }

    fun fileName(doc: Document) = doc.name.replace(Regex("[^\\p{L}\\p{N} _.-]"), "").trim(' ', '.').take(80).ifEmpty { "design" } + ".fig"

    /** Pictures as a design keeps them. */
    fun Map<String, ByteArray>.kept(): Map<String, String> = entries.associate { (h, b) -> "fig-$h" to Base64.Default.encode(b) }
}
