// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import app.maket.editor.ImageCache
import app.maket.editor.renderPng
import app.maket.editor.withFittedTexts
import app.maket.figma.FigmaFile
import app.maket.figma.FigmaRead
import app.maket.model.Document
import app.maket.model.Node
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import java.io.File
import kotlin.math.max

/** For looking at real Figma files: `FigmaLook file.fig out-folder [page or layer names…]` draws their pages into pictures. */
object FigmaLook {
    fun measurer(): TextMeasurer {
        var m: TextMeasurer? = null
        val s = ImageComposeScene(100, 100, Density(1f)) { MaketTheme(mode = ThemeMode.LIGHT) { m = rememberTextMeasurer(256) } }
        repeat(20) { s.render(it * 16_000_000L).close() }
        return m!!
    }

    fun draw(d: Document, nodes: List<Node>, only: List<Node>, m: TextMeasurer, side: Float, out: File) {
        if (only.isEmpty()) return
        val w = only.maxOf { it.x + it.w } - only.minOf { it.x }; val h = only.maxOf { it.y + it.h } - only.minOf { it.y }
        renderPng(only, d, nodes, m, ImageCache(), (side / max(w, h)).coerceAtMost(2f))?.let { out.writeBytes(it) }
    }

    @JvmStatic
    fun main(a: Array<String>) {
        val f = File(a[0]); val dir = File(a[1]).apply { mkdirs() }
        val t0 = System.currentTimeMillis()
        val file = FigmaFile.read(f.readBytes(), f.nameWithoutExtension)
        val t1 = System.currentTimeMillis()
        var r = FigmaRead(file)
        var d = r.document()
        System.getenv("AGAIN")?.let { to ->
            // Written by this app and read once more
            val t = System.currentTimeMillis()
            val b = app.maket.figma.FigmaWrite(d).file(null)
            File(to).writeBytes(b)
            println("  written: ${b.size} bytes in ${System.currentTimeMillis() - t} ms")
            val was = d
            r = FigmaRead(FigmaFile.read(b)); d = r.document()
            for ((i, p) in was.pages.withIndex()) { val q = d.pages[i]; if (p.nodes.size != q.nodes.size || p.nodes.count { it.mainId != null } != q.nodes.count { it.mainId != null }) println("  page $i ${p.name}: ${p.nodes.size} → ${q.nodes.size} layers, instances ${p.nodes.count { it.mainId != null }} → ${q.nodes.count { it.mainId != null }}") }
            var off = 0
            for ((i, p) in was.pages.withIndex()) { val q = d.pages[i]; if (p.nodes.size == q.nodes.size) for (k in p.nodes.indices) { val a = p.nodes[k]; val c = q.nodes[k]
                if (kotlin.math.abs(a.x - c.x) + kotlin.math.abs(a.y - c.y) + kotlin.math.abs(a.w - c.w) + kotlin.math.abs(a.h - c.h) > 0.5f || a.type != c.type || a.text != c.text || a.visible != c.visible) { if (off++ < 12) println("    ${p.name}: ${a.type} '${a.name}' ${a.x},${a.y} ${a.w}x${a.h} ${a.visible} → ${c.type} ${c.x},${c.y} ${c.w}x${c.h} ${c.visible} '${a.text.take(20)}' '${c.text.take(20)}'") } } }
            println("  different: $off")
            for ((i, p) in was.pages.withIndex()) { val q = d.pages[i]; if (p.nodes.size != q.nodes.size) continue
                val k = p.nodes.indices.firstOrNull { val a = p.nodes[it]; val c = q.nodes[it]; kotlin.math.abs(a.x - c.x) + kotlin.math.abs(a.y - c.y) > 0.5f } ?: continue
                val pn = p.nodes.associateBy { it.id }; val qn = q.nodes.associateBy { it.id }
                var a: app.maket.model.Node? = p.nodes[k]; var c: app.maket.model.Node? = q.nodes[k]
                while (a != null && c != null) { println("      ${a.type} '${a.name}' ${a.x},${a.y} ${a.w}x${a.h} main ${a.mainId?.let { m -> was.pages.firstNotNullOfOrNull { z -> z.nodes.firstOrNull { it.id == m } }?.name }} ${a.layout}\n      → ${c.x},${c.y} ${c.w}x${c.h} main ${c.mainId != null} ${c.layout}"); a = a.parentId?.let { pn[it] }; c = c.parentId?.let { qn[it] } }
            }
        }
        val t2 = System.currentTimeMillis()
        println("${file.name}: ${file.records.size} records, read ${t1 - t0} ms, made ${t2 - t1} ms; images ${d.images.size}, missing ${r.missing.size}, modes ${d.varModes.map { it.name }}, colours ${d.colorVars.size}, styles ${d.styles.size}, fonts ${r.families}")
        for (n in r.families) if (!app.maket.editor.FontRegistry.has(n)) println("  font $n: " + runCatching { kotlinx.coroutines.runBlocking { app.maket.editor.FontRegistry.downloadGoogleFont(n) } }.getOrElse { "$it" })
        val m = measurer()
        val raw = d
        for (p in raw.pages) p.nodes.firstOrNull { !(it.x + it.y + it.w + it.h + it.rotation + (it.layout?.let { l -> l.padX + l.padY + l.gap + (l.crossGap ?: 0f) } ?: 0f)).isFinite() }?.let { println("NOT A NUMBER: ${p.name} $it".take(600)) }
        System.getenv("TREE")?.let { want ->
            var left = 60
            for (p in raw.pages) {
                fun show(n: Node, deep: Int) { if (left-- < 0) return; println("  ".repeat(deep) + "${n.type} '${n.name}' ${n.x},${n.y} ${n.w}×${n.h}${if (n.visible) "" else " HIDDEN"}${if (n.absolute) " ABS" else ""} r${n.rotation} fill ${n.fillW}/${n.fillH} auto ${n.autoWidth} ${n.layout ?: ""} fills ${n.fills.size} strokes ${n.strokes.size} text '${n.text.take(20)}' ${n.fontSize}/${n.lineHeight}"); p.nodes.filter { it.parentId == n.id }.forEach { show(it, deep + 1) } }
                p.nodes.filter { it.name == want }.take(2).forEach { show(it, 0) }
            }
        }
        val t3 = System.currentTimeMillis()
        d = d.withFittedTexts(m)
        println("  laid out in ${System.currentTimeMillis() - t3} ms")
        for ((i, p) in d.pages.withIndex()) {
            println("  $i ${p.name}: ${p.nodes.size} layers, ${p.nodes.count { it.parentId == null }} on top, ${p.nodes.count { it.isComponent }} components, ${p.nodes.count { it.mainId != null }} instances, flows ${p.flows.size}, bg ${p.background.toString(16)}")
            // What our own layout did to the places Figma had
            val was = raw.pages[i].nodes.associateBy { it.id }
            val moved = p.nodes.mapNotNull { n -> val o = was[n.id] ?: return@mapNotNull null; val e = maxOf(kotlin.math.abs(o.w - n.w), kotlin.math.abs(o.h - n.h), kotlin.math.abs(o.x - n.x), kotlin.math.abs(o.y - n.y)); if (e > 1.5f || e.isNaN()) Triple(e, o, n) else null }
            if (moved.isNotEmpty()) {
                println("    moved ${moved.size}")
                val by = p.nodes.associateBy { it.id }
                // The causes: sizes changed where nothing inside changed its size
                val sized = moved.filter { (_, o, n) -> kotlin.math.abs(o.w - n.w) > 1.5f || kotlin.math.abs(o.h - n.h) > 1.5f || n.w.isNaN() || n.h.isNaN() }
                val parents = sized.mapNotNull { it.third.parentId }.toSet()
                for ((_, o, n) in sized.filter { it.third.id !in parents }.take(System.getenv("MOVED")?.toInt() ?: 6)) println("      ${n.type} '${n.name.take(30)}' in '${by[n.parentId]?.name?.take(30)}' ${by[n.parentId]?.layout?.direction} ${o.w}×${o.h} → ${n.w}×${n.h} fill ${n.fillW}/${n.fillH} auto ${n.autoWidth} lay ${n.layout?.let { l -> "${l.direction} hug ${l.hugsW}/${l.hugsH} wrap ${l.wrap}" }}")
            }
            val top = p.nodes.filter { it.parentId == null }
            if (a.size == 2) draw(d, p.nodes, top, m, 1400f, File(dir, "$i.png"))
            else if (a[2] == "#") a.drop(3).map { it.toInt() }.forEach { k -> top.getOrNull(k)?.let { draw(d, p.nodes, listOf(it), m, 1200f, File(dir, "$i-top$k.png")) } }
            else for (want in a.drop(2)) p.nodes.filter { it.name == want || it.id == want }.take(1).forEach { n -> draw(d, p.nodes, listOf(n), m, 1200f, File(dir, "$i-${want.filter { it.isLetterOrDigit() }}.png")) }
        }
        System.exit(0)
    }
}
