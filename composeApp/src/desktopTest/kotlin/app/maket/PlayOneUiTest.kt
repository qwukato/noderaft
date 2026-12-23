// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import app.maket.editor.ImageCache
import app.maket.editor.IosKind
import app.maket.editor.LibItem
import app.maket.editor.OneUiLibrary
import app.maket.editor.RenderEnv
import app.maket.editor.buildTree
import app.maket.editor.drawNodes
import app.maket.editor.fitTextNodes
import app.maket.editor.iosLook
import app.maket.editor.iosTouchStart
import app.maket.editor.playHit
import app.maket.editor.startProps
import app.maket.editor.tapComponent
import app.maket.editor.toPolygons
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.newId
import app.maket.model.normalized
import app.maket.ui.AppLanguage
import app.maket.ui.I18n
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The One UI kit: how every part looks (light, dark, Russian) and what a press and a tap do to it in Play mode. */
class PlayOneUiTest {
    private val out = File("build/screenshots").apply { mkdirs() }
    private val screen = Node("screen", NodeType.FRAME, "Screen", null, 0f, 0f, 460f, 900f, fills = listOf(Fill(0xFFF2F2F6)))

    private fun place(item: LibItem, x: Float, y: Float, parent: String, more: Map<String, String> = emptyMap()): List<Node> {
        val comp = item.param ?: return item.build(Offset(x, y)).map { if (it.parentId == null) it.copy(parentId = parent) else it }
        val props = item.startProps() + more
        return comp.build(Offset(x, y), props).map { if (it.parentId == null) it.copy(parentId = parent, libKey = comp.id, libProps = props) else it }
    }

    private fun picture(name: String, w: Int, h: Int, k: Float, make: ((List<Node>) -> List<Node>) -> List<Node>) {
        val scene = ImageComposeScene((w * k).toInt(), (h * k).toInt(), Density(1f)) {
            MaketTheme(mode = ThemeMode.LIGHT) {
                val m = rememberTextMeasurer(cacheSize = 1024)
                val nodes = make { fitTextNodes(it, m) }
                Canvas(Modifier.fillMaxSize()) {
                    val tree = buildTree(nodes)
                    scale(k, k, Offset.Zero) { drawNodes(tree[null].orEmpty(), tree, RenderEnv(m, emptyMap(), ImageCache(), pixelScale = k)) }
                }
            }
        }
        try {
            var t = 0L
            repeat(3) { scene.render(t).close(); t += 16_000_000L }
            File(out, "$name.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        } finally { scene.close() }
    }

    private fun sheet(name: String, dark: Boolean, items: List<LibItem>) = picture(name, 1820, 1800, 1f) { fit ->
        val bg = Node("bg", NodeType.FRAME, "Bg", null, 0f, 0f, 1820f, 1800f, fills = if (dark) listOf(Fill(0xFF010102)) else listOf(Fill(0xFFF1F1F3)))
        val all = mutableListOf(bg)
        val ys = floatArrayOf(20f, 20f, 20f, 20f)
        items.filter { !it.key.startsWith("oui-screen") }.forEach { item ->
            val c = ys.indices.minByOrNull { ys[it] }!!
            val built = fit(place(item, 20f + c * 446f, ys[c], "bg", mapOf("appearance" to if (dark) "dark" else "light"))).normalized()
            all += built
            ys[c] += built.maxOf { it.y + it.h } - ys[c] + 26f
        }
        all
    }

    @Test
    fun oneUiLooks() {
        I18n.language = AppLanguage.EN
        val half = OneUiLibrary.indexOfFirst { it.key == "oui-gallery-menu" }
        sheet("oneui_light_1", false, OneUiLibrary.take(half)); sheet("oneui_light_2", false, OneUiLibrary.drop(half))
        sheet("oneui_dark_1", true, OneUiLibrary.take(half)); sheet("oneui_dark_2", true, OneUiLibrary.drop(half))
        I18n.language = AppLanguage.RU
        try { sheet("oneui_ru_1", false, OneUiLibrary.take(half)); sheet("oneui_ru_2", false, OneUiLibrary.drop(half)) } finally { I18n.language = AppLanguage.EN }
    }

    /** Every coloured Settings icon, as the component draws it; and a card set in them with a row held down. */
    @Test
    fun oneUiSettingsIcons() {
        I18n.language = AppLanguage.EN
        assertEquals(34, app.maket.editor.OneIcons.all.size)
        picture("oneui_icons", 900, 620, 2f) { fit ->
            val all = mutableListOf(Node("bg", NodeType.FRAME, "Bg", null, 0f, 0f, 900f, 620f, fills = listOf(Fill(0xFFF1F1F3))))
            app.maket.editor.OneIcons.all.forEachIndexed { i, ic -> all += place(item("oui-seticon"), 20f + i % 12 * 72f, 16f + i / 12 * 72f, "bg", mapOf("icon" to "one:${ic.key}")) }
            val card = place(item("oui-list-settings"), 0f, 250f, "bg")
            val plain = place(item("oui-list"), 440f, 250f, "bg", mapOf("icon1" to "one:wifi", "icon2" to "one:network", "icon3" to "one:care"))
            val nodes = fit(all + card + plain).normalized()
            val row = nodes.filter { it.name == "Row" }[1]
            val at = Offset(row.x + 150f, row.y + 20f)
            val t = iosTouchStart(nodes, playHit(nodes, "bg", at)!!, at, "bg", 1)!!
            assertEquals(IosKind.HIGHLIGHT, t.kind)
            iosLook(nodes, t, 1f, Offset.Zero, 0f, fit)
        }
    }

    /** A circle turned into curves is still a circle. */
    @Test
    fun circlesStayRound() {
        val p = androidx.compose.ui.graphics.Path().apply { addOval(androidx.compose.ui.geometry.Rect(0f, 0f, 20f, 20f)) }
        val far = p.toPolygons().flatten().maxOf { kotlin.math.abs((it - Offset(10f, 10f)).getDistance() - 10f) }
        assertTrue(far < 0.02f, "off by $far")
    }

    @Test
    fun oneUiGlass() {
        I18n.language = AppLanguage.EN
        for (dark in listOf(false, true)) picture(if (dark) "oneui_glass_dark" else "oneui_glass_light", 1300, 1000, 1f) { fit ->
            val all = mutableListOf(Node("bg", NodeType.FRAME, "Bg", null, 0f, 0f, 1300f, 1000f, clip = true, fills = listOf(Fill(0xFFE8DDEA))))
            listOf(0xFFF0699B, 0xFF8C7CF0, 0xFF5FC8E8, 0xFFF4A3B8, 0xFF7A3E9A, 0xFFF07C8C).forEachIndexed { i, c -> all += Node("o$i", NodeType.ELLIPSE, "o", "bg", -100f + i * 230f, (i % 3) * 300f - 60f, 420f, 420f, fills = listOf(Fill(c))) }
            var i = 0
            val ys = floatArrayOf(20f, 20f, 20f)
            listOf("oui-tabbar", "oui-tabbar-icons", "oui-bottombar", "oui-topnav", "oui-icon-btn", "oui-dialog", "oui-menu", "oui-menu-select", "oui-gallery-menu", "oui-webmenu", "oui-tile", "oui-quick", "oui-notification", "oui-player", "oui-appbar-over").forEach { k ->
                val c = ys.indices.minByOrNull { ys[it] }!!
                val b = fit(place(item(k), 10f + c * 430f, ys[c], "bg", mapOf("appearance" to if (dark) "dark" else "light"))).normalized()
                all += b; ys[c] = b.maxOf { it.y + it.h } + 24f; i++
            }
            all
        }
    }
    private fun item(k: String) = OneUiLibrary.first { it.key == k }

    @Test
    fun oneUiScreens() {
        I18n.language = AppLanguage.EN
        picture("oneui_screens", 1320, 900, 2f) { fit ->
            fun phone(i: Int, vararg parts: Triple<String, Offset, Map<String, String>>): List<Node> {
                val x = 10f + i * 440f
                val f = Node("p$i", NodeType.FRAME, "Phone", null, x, 4f, 412f, 892f, clip = true, cornerRadius = 40f, fills = listOf(Fill(0xFFF2F2F6)))
                return listOf(f) + parts.flatMap { (k, o, p) -> place(item(k), x + o.x, 4f + o.y, f.id, p) }
            }
            fit(
                phone(0, Triple("oui-status-bar", Offset(0f, 0f), emptyMap()), Triple("oui-appbar", Offset(0f, 36f), emptyMap()), Triple("oui-list-settings", Offset(0f, 290f), emptyMap()), Triple("oui-list-arrow", Offset(0f, 650f), emptyMap()),
                    Triple("oui-tabbar", Offset(0f, 804f), emptyMap()), Triple("oui-navigation", Offset(0f, 868f), emptyMap())) +
                    phone(1, Triple("oui-status-bar", Offset(0f, 0f), emptyMap()), Triple("oui-appbar-small", Offset(0f, 36f), emptyMap()), Triple("oui-master", Offset(10f, 110f), emptyMap()), Triple("oui-list-radio", Offset(0f, 194f), emptyMap()),
                        Triple("oui-calendar", Offset(12f, 384f), emptyMap()), Triple("oui-search", Offset(16f, 800f), emptyMap()), Triple("oui-navigation", Offset(0f, 868f), emptyMap())) +
                    phone(2, Triple("oui-status-bar", Offset(0f, 0f), emptyMap()), Triple("oui-quick", Offset(19f, 60f), emptyMap()), Triple("oui-slider-thick", Offset(19f, 252f), emptyMap()), Triple("oui-player", Offset(19f, 350f), emptyMap()),
                        Triple("oui-notification", Offset(10f, 526f), emptyMap()), Triple("oui-dialog", Offset(20f, 680f), emptyMap()), Triple("oui-navigation", Offset(0f, 868f), emptyMap()))
            ).normalized()
        }
    }

    @Test
    fun readyScreens() {
        for (ru in listOf(false, true)) {
            I18n.language = if (ru) AppLanguage.RU else AppLanguage.EN
            try {
                picture(if (ru) "oneui_ready_ru" else "oneui_ready", 2180, 913, 1.2f) { fit ->
                    fit(listOf("oui-screen-settings", "oui-screen-app", "oui-screen-panel", "oui-screen-noti", "oui-screen-lock").flatMapIndexed { i, k -> OneUiLibrary.first { it.key == k }.build(Offset(10f + i * 436f, 10f)) }).normalized()
                }
            } finally { I18n.language = AppLanguage.EN }
        }
    }

    @Test
    fun oneUiTapsWork() {
        I18n.language = AppLanguage.EN
        val fit = { l: List<Node> -> l }
        fun props(l: List<Node>, id: String) = l.first { it.id == id }.libProps
        /** Taps the [nth] part called [part] (null: the middle) of the item and returns before, after and the root's id. */
        fun tap(key: String, part: String? = null, nth: Int = 0, more: Map<String, String> = emptyMap()): Triple<List<Node>, List<Node>, String> {
            val nodes = (listOf(screen) + place(OneUiLibrary.first { it.key == key }, 20f, 40f, "screen", more)).normalized()
            val root = nodes.first { it.libKey != null }
            val target = if (part == null) root else nodes.filter { it.name == part }.sortedWith(compareBy({ it.y }, { it.x })).let { l -> l.getOrNull(nth) ?: error("$key: $part $nth of ${l.size}") }
            val w = Offset(target.x + target.w / 2f, target.y + target.h / 2f)
            val hit = playHit(nodes, "screen", w) ?: error("$key: nothing under the finger")
            val touch = iosTouchStart(nodes, hit, w, "screen", 1) ?: error("$key: no touch")
            // Held and dragged a little: the look never loses or duplicates a layer
            val look = iosLook(nodes, touch.copy(at = w + Offset(6f, 2f)), 1f, Offset(6f, 2f), if (touch.kind == IosKind.LENS) w.x + 6f else 0.4f, fit)
            assertEquals(look.map { it.id }.distinct().size, look.size, "$key: doubled layers")
            assertTrue(look.any { it.id == root.id }, "$key: root lost while pressed")
            return Triple(nodes, tapComponent(nodes, hit, w, fit).nodes, root.id)
        }
        val misses = mutableListOf<String>()
        fun check(key: String, prop: String, want: String, part: String? = null, nth: Int = 0, more: Map<String, String> = emptyMap()) {
            // All the misses of one run are listed together
            runCatching {
                val (_, after, id) = tap(key, part, nth, more)
                assertEquals(want, props(after, id)[prop], "$key / $part")
            }.onFailure { misses += it.message ?: it.toString() }
        }
        check("oui-switch", "on", "false")
        check("oui-switch", "on", "true", more = mapOf("disabled" to "true", "on" to "true"))
        check("oui-checkbox", "on", "false")
        check("oui-master", "on", "false")
        check("oui-stepper", "value", "3", "Plus"); check("oui-stepper", "value", "1", "Minus")
        check("oui-stepper", "value", "10", "Plus", more = mapOf("value" to "10"))
        check("oui-chips", "on", "0,0,1,0", "Chip", 2)
        check("oui-chips", "on", "1,0,1,0", "Chip", 2, mapOf("multi" to "true"))
        check("oui-tabbar", "selected", "3", "Tab", 2); check("oui-tabbar-text", "selected", "2", "Tab", 1); check("oui-subtabs", "selected", "2", "Tab", 1); check("oui-topnav", "selected", "4", "Tab", 3)
        check("oui-list", "on", "1,1,1,0,0,0,0,0", "Row", 1); check("oui-rail", "expanded", "false", "Menu"); check("oui-rail", "selected", "2", "Item", 1); check("oui-tile", "on", "false"); check("oui-carousel", "selected", "4", "Tab", 3); check("oui-things", "on", "1,1,1", "Toggle", 1); check("oui-list-radio", "selected", "2", "Row", 1); check("oui-list-check", "on", "0,0,1,0,0,0,0,0", "Row", 0)
        check("oui-quick", "on", "1,1,0,1,0,1,1,0", "Tile", 5)
        check("oui-dropdown", "open", "true", "Field"); check("oui-dropdown", "selected", "2", "Item", 1, mapOf("open" to "true"))
        check("oui-calendar", "month", "1", "Next"); check("oui-calendar", "year", "2027", "Next"); check("oui-calendar", "day", "9", "Day", 8)
        check("oui-player", "playing", "false", "Play"); check("oui-notification", "expanded", "true", "Expand"); check("oui-pages", "selected", "3")
        for ((k, part) in listOf("oui-dialog" to "Button", "oui-sheet" to "Item", "oui-menu" to "Item", "oui-tip" to "Close", "oui-snackbar" to "Button")) {
            runCatching {
                val (_, after, id) = tap(k, part)
                assertTrue(!after.first { it.id == id }.visible, "$k stays open")
            }.onFailure { misses += it.message ?: it.toString() }
        }
        assertTrue(misses.isEmpty(), misses.joinToString("\n"))
        // Every item builds, survives a rebuild at another size and in dark, and has no layer without a size
        for (item in OneUiLibrary) {
            val comp = item.param ?: continue
            for (m in listOf(emptyMap(), mapOf("appearance" to "dark"), mapOf("_w" to "300"), mapOf("_w" to "700"))) {
                val b = comp.build(Offset.Zero, item.startProps() + m).normalized()
                assertTrue(b.isNotEmpty() && b.all { (it.type == NodeType.LINE || it.w > 0f && it.h > 0f) && it.x.isFinite() && it.y.isFinite() }, "${item.key} $m")
            }
        }
        assertEquals(OneUiLibrary.size, OneUiLibrary.map { it.key }.distinct().size)
    }
}
