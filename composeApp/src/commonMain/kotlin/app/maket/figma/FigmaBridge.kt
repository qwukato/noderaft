// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.figma

import androidx.compose.ui.text.TextMeasurer
import app.maket.editor.FontRegistry
import app.maket.editor.ImageCache
import app.maket.editor.IosFonts
import app.maket.editor.ONE_FONT
import app.maket.editor.apart
import app.maket.editor.measurerApart
import app.maket.editor.layoutNode
import app.maket.editor.renderPng
import app.maket.editor.withLiveUnrolled
import app.maket.model.Document
import app.maket.model.Node
import app.maket.model.withOwnIds
import app.maket.model.NodeType
import app.maket.platform.nowMillis
import app.maket.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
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

    /** [doc] as a `.fig` file, written into [to]; its first page with something on it on the cover. [only]: just these layers of page [on]. */
    suspend fun fig(doc: Document, to: ByteSink, on: String? = null, only: Set<String> = emptySet()) = withContext(Dispatchers.Default) {
        val whole = doc.withOwnIds().withLiveUnrolled().let { d ->
            if (only.isEmpty()) d else {
                val page = d.pages.firstOrNull { it.id == on } ?: d.pages.first()
                val keep = LinkedHashSet<String>(); val byParent = page.nodes.groupBy { it.parentId }
                fun take(id: String) { if (keep.add(id)) byParent[id]?.forEach { take(it.id) } }
                only.forEach(::take)
                // The main components of the copies among them come along on a page of their own, as they do in Figma's libraries
                val chosen = page.nodes.filter { it.id in keep }.map { if (it.id in only) it.copy(parentId = null, absolute = false, fillW = false, fillH = false) else it }
                val rest = LinkedHashMap<String, Node>(); val all = d.pages.flatMap { it.nodes }; val byId = all.associateBy { it.id }; val kids = all.groupBy { it.parentId }
                fun main(id: String) {
                    if (id in keep || id in rest) return
                    val m = byId[id] ?: return
                    fun walk(n: Node, top: Boolean) { rest[n.id] = if (top) n.copy(parentId = null, absolute = false, fillW = false, fillH = false) else n; kids[n.id]?.forEach { walk(it, false) }; n.mainId?.let(::main) }
                    walk(byId[m.parentId]?.takeIf { it.isComponentSet } ?: m, true)
                }
                chosen.forEach { n -> n.mainId?.let(::main) }
                val pages = listOf(page.copy(nodes = chosen, flows = page.flows.filter { it.frameId in keep })) + (if (rest.isEmpty()) emptyList() else listOf(app.maket.model.Page(app.maket.model.newId(), tr("Components", "Компоненты"), rest.values.toList())))
                d.copy(pages = pages)
            }
        }.let { d -> d.copy(pages = d.pages.map { it.copy(nodes = it.nodes.apart()) }) }
        val m = measurerApart()
        val page = whole.pages.firstOrNull { p -> p.nodes.any { it.parentId == null && it.visible } }
        val top = page?.nodes.orEmpty().filter { it.parentId == null && it.visible }.take(60)
        val area = if (top.isEmpty()) null else androidx.compose.ui.geometry.Rect(top.minOf { it.x }, top.minOf { it.y }, top.maxOf { it.x + it.w }, top.maxOf { it.y + it.h })
        val cover = area?.let { a -> runCatching { renderPng(top, whole, page!!.nodes, m, ImageCache(), (400f / maxOf(a.width, a.height, 1f)).coerceAtMost(1f)) }.getOrNull() }
        FigmaWrite(whole, picture(whole) { m }).file(to, cover, area) { ensureActive() }
    }

    /** The layers [roots] of page [nodes] as what Figma pastes. */
    suspend fun clip(doc: Document, nodes: List<Node>, roots: Set<String>): String = withContext(Dispatchers.Default) {
        val list = nodes.withLiveUnrolled(doc.pages).apart()
        FigmaWrite(doc, picture(doc.copy(pages = listOf(doc.pages.first().copy(nodes = list)))) { measurerApart() }).clipboard(list.filter { it.id in roots }, list)
    }

    /** Draws a layer Figma has nothing like: twice its size, but no bigger than a picture there may be. */
    private fun picture(doc: Document, texts: () -> TextMeasurer): (Node, List<Node>) -> ByteArray? {
        val m by lazy(texts)
        val cache = ImageCache()
        return { n, all ->
            val b = app.maket.editor.exportBounds(listOf(n), all)
            val side = maxOf(b?.width ?: 1f, b?.height ?: 1f, 1f)
            runCatching { renderPng(listOf(n), doc, all, m, cache, minOf(2f, 2048f / side)) }.getOrNull()
        }
    }

    fun fileName(name: String) = name.replace(Regex("[^\\p{L}\\p{N} _.-]"), "").trim(' ', '.').take(80).ifEmpty { "design" } + ".fig"

    /** Pictures as a design keeps them. */
    fun Map<String, ByteArray>.kept(): Map<String, String> = entries.associate { (h, b) -> "fig-$h" to Base64.Default.encode(b) }
}
