// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.maket.editor.ImageCache
import app.maket.editor.IosLibrary
import app.maket.editor.RenderEnv
import app.maket.editor.buildTree
import app.maket.editor.drawNodes
import app.maket.editor.drawStateLayer
import app.maket.editor.fitTextNodes
import app.maket.editor.playHit
import app.maket.editor.pressedLook
import app.maket.editor.squishOf
import app.maket.editor.startProps
import app.maket.editor.tapComponent
import app.maket.model.Fill
import app.maket.model.FillType
import app.maket.model.GradientStop
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.newId
import app.maket.model.normalized
import app.maket.model.unionBounds
import app.maket.ui.AppLanguage
import app.maket.ui.I18n
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The iOS 26 kit in Play mode: every component on a busy backdrop (so Liquid Glass shows), pressed the way
 * Play mode presses it — as placed · while pressed · after a tap · after a second tap. Pictures go to
 * build/screenshots/ios_*.png with a text report of what each tap changed.
 */
class PlayIosTest {
    private val out = File("build/screenshots").apply { mkdirs() }

    private val tapAt = mapOf(
        "ios-slider" to (0.85f to 0.5f), "ios-segmented" to (0.6f to 0.5f), "ios-stepper" to (0.92f to 0.5f),
        "ios-page-control" to (0.8f to 0.5f), "ios-tabbar" to (0.45f to 0.5f), "ios-navbar" to (0.08f to 0.25f),
        "ios-navbar-inline" to (0.08f to 0.5f), "ios-list" to (0.5f to 0.4f), "ios-list-toggles" to (0.85f to 0.55f),
        "ios-list-check" to (0.5f to 0.62f), "ios-picker" to (0.5f to 0.85f), "ios-datepicker" to (0.45f to 0.62f),
        "ios-alert" to (0.75f to 0.88f), "ios-action-sheet" to (0.5f to 0.3f), "ios-menu" to (0.4f to 0.3f),
        "ios-sheet" to (0.07f to 0.09f), "ios-search" to (0.5f to 0.5f), "ios-textfield" to (0.5f to 0.5f),
        "ios-keyboard" to (0.3f to 0.1f), "ios-toolbar" to (0.5f to 0.5f),
    )

    private fun backdrop(frame: Node, w: Float, h: Float): List<Node> {
        val out = mutableListOf<Node>()
        val words = listOf("Liquid Glass", "iOS 26", "noderaft", "Prototype", "Play mode")
        var y = 6f
        var i = 0
        while (y < h) {
            out += Node(newId(), NodeType.TEXT, "Text", frame.id, 8f + (i % 3) * 30f, y, 100f, 30f, text = words[i % words.size] + "  ·  " + words[(i + 2) % words.size],
                fontSize = 26f, fontWeight = 800, fills = listOf(Fill(0xFF1D1B3A)))
            y += 38f; i++
        }
        out += Node(newId(), NodeType.ELLIPSE, "Blob", frame.id, w * 0.55f, h * 0.15f, 140f, 140f, fills = listOf(Fill(0xFF2EC4B6)))
        out += Node(newId(), NodeType.ELLIPSE, "Blob", frame.id, w * 0.1f, h * 0.55f, 110f, 110f, fills = listOf(Fill(0xFFE63946)))
        return out
    }

    @Test
    fun pressEveryIosComponent() {
        I18n.language = AppLanguage.EN
        val items = IosLibrary
        val report = StringBuilder()
        items.chunked(6).forEachIndexed { page, chunk ->
            val scene = ImageComposeScene(1700, 6 * 300 + 20, Density(1f)) {
                MaketTheme(mode = ThemeMode.LIGHT) {
                    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
                        val m = rememberTextMeasurer(cacheSize = 512)
                        val cache = remember { ImageCache() }
                        Column(Modifier.fillMaxSize().padding(10.dp)) {
                            chunk.forEach { item ->
                                val states = remember(item.key) {
                                    val fit = { l: List<Node> -> fitTextNodes(l, m) }
                                    val built = fit(item.build(Offset(30f, 30f))).normalized()
                                    val roots = built.filter { r -> built.none { it.id == r.parentId } }
                                    val b = unionBounds(roots)!!
                                    val fw = b.right + 30f
                                    val fh = b.bottom + 30f
                                    val frame = Node(newId(), NodeType.FRAME, "Screen", null, 0f, 0f, fw, fh, fills = listOf(
                                        Fill(type = FillType.LINEAR, angle = 35f, stops = listOf(GradientStop(0f, 0xFFF9D976), GradientStop(0.5f, 0xFFF39F86), GradientStop(1f, 0xFF8EC5FC)))
                                    ))
                                    val withLib = built.map { n ->
                                        if (n.parentId == null) {
                                            val p = item.param
                                            n.copy(parentId = frame.id, libKey = p?.id ?: item.key, libProps = if (p != null) item.startProps() else emptyMap())
                                        } else n
                                    }
                                    val nodes0 = listOf(frame) + fit(backdrop(frame, fw, fh)) + withLib
                                    val root = withLib.first { it.parentId == frame.id }
                                    val (fx, fy) = tapAt[item.key] ?: (0.5f to 0.5f)
                                    val w = Offset(root.x + root.w * fx, root.y + root.h * fy)
                                    val hit = playHit(nodes0, frame.id, w)
                                    // Held the way Play mode holds an iOS part: fully pressed, the finger pulled a little to the right
                                    val touch = hit?.let { app.maket.editor.iosTouchStart(nodes0, it, w, frame.id, 1) }
                                    val pressed = if (touch != null) {
                                        val k = touch.kind
                                        val pos = when (k) {
                                            app.maket.editor.IosKind.SWITCH -> 0.6f
                                            app.maket.editor.IosKind.LENS -> w.x + 10f
                                            app.maket.editor.IosKind.PICKER -> 0.45f
                                            else -> 0f
                                        }
                                        val pull = when (k) {
                                            app.maket.editor.IosKind.GLASS -> Offset(7f, 3f)
                                            app.maket.editor.IosKind.SHEET -> Offset(0f, 60f)
                                            app.maket.editor.IosKind.BANNER -> Offset(0f, -20f)
                                            else -> Offset.Zero
                                        }
                                        app.maket.editor.iosLook(nodes0, touch.copy(at = w + Offset(7f, 3f), vel = Offset(400f, 0f)), 1f, pull, pos, fit)
                                    } else hit?.let { pressedLook(nodes0, it, 1f) } ?: nodes0
                                    val after1 = hit?.let { tapComponent(nodes0, it, w, fit) }
                                    val n1 = after1?.nodes ?: nodes0
                                    val hit2 = playHit(n1, frame.id, w)
                                    val n2 = hit2?.let { tapComponent(n1, it, w, fit).nodes } ?: n1
                                    fun sig(l: List<Node>) = l.filter { it.visible }.joinToString { "${it.x.toInt()},${it.y.toInt()},${it.w.toInt()},${it.fills.map { f -> f.color }},${it.text},${it.libProps}" }
                                    val changed = sig(n1) != sig(nodes0)
                                    report.appendLine(
                                        "${item.key.padEnd(24)} ios=${touch?.kind}/${touch?.target?.let { id -> nodes0.firstOrNull { it.id == id }?.name }} unit=${hit?.unit?.name ?: "-"} items=${hit?.items?.size ?: 0} changed=$changed back=${after1?.back} edit=${after1?.edit != null} " +
                                            "consumed=${after1?.consumed} props=${n1.firstOrNull { it.id == root.id }?.libProps}"
                                    )
                                    listOf(nodes0 to null, pressed to hit, n1 to null, n2 to null) to Pair(frame, w)
                                }
                                Row(Modifier.fillMaxWidth().weight(1f).padding(vertical = 3.dp)) {
                                    Text(item.key, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(130.dp))
                                    val (lists, fw) = states
                                    val (frame, tapW) = fw
                                    listOf("before", "pressed", "after tap", "after 2nd tap").forEachIndexed { i, label ->
                                        val (list, h) = lists[i]
                                        Column(Modifier.weight(1f).fillMaxSize().padding(horizontal = 4.dp)) {
                                            Text(label, style = MaterialTheme.typography.labelSmall)
                                            Canvas(Modifier.fillMaxSize().background(Color(0xFFEDE7F3))) {
                                                val k = minOf(2f, (size.width - 4f) / frame.w, (size.height - 4f) / frame.h)
                                                val tree = buildTree(list)
                                                val sq = h?.let { squishOf(list, it) }
                                                val env = RenderEnv(m, emptyMap(), cache, pixelScale = k, scales = if (sq != null) mapOf(sq) else emptyMap())
                                                translate((size.width - frame.w * k) / 2f, (size.height - frame.h * k) / 2f) {
                                                    scale(k, k, Offset.Zero) {
                                                        drawNodes(tree[null].orEmpty(), tree, env)
                                                        if (h != null) drawStateLayer(list, h, 0.12f, sq)
                                                        if (i == 0) drawCircle(Color(0xFFE91E63), 4f / k, tapW)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            repeat(6 - chunk.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            try {
                var t = 0L
                repeat(3) { scene.render(t).close(); t += 16_000_000L }
                val data = scene.render(t).encodeToData(EncodedImageFormat.PNG) ?: return@forEachIndexed
                File(out, "ios_${(page + 1).toString().padStart(2, '0')}.png").writeBytes(data.bytes)
            } finally {
                scene.close()
            }
        }
        File(out, "ios_report.txt").writeText(report.toString())
        assertTrue(report.isNotEmpty())
    }

    /** A whole iPhone screen built from the kit, at 2×: how it reads together. */
    @Test
    fun iosScreen() {
        I18n.language = AppLanguage.EN
        val scene = ImageComposeScene(402 * 2 * 2 + 40, 874 * 2, Density(1f)) {
            val m = rememberTextMeasurer(cacheSize = 512)
            val cache = remember { ImageCache() }
            val pages = remember {
                fun lib(key: String) = app.maket.editor.AllLibrary.first { it.key == key }
                fun place(key: String, x: Float, y: Float, parent: String, extra: Map<String, String> = emptyMap()): List<Node> {
                    val item = lib(key)
                    val p = item.param
                    val props = (if (p != null) item.startProps() else emptyMap()) + extra
                    val built = if (p != null) p.build(Offset(x, y), props) else item.build(Offset(x, y))
                    return built.mapIndexed { i, n -> if (i == 0) n.copy(parentId = parent, libKey = p?.id ?: item.key, libProps = props) else n }
                }
                // Screen 1: settings over a colourful wallpaper-ish header
                val s1 = Node(newId(), NodeType.FRAME, "Settings", null, 0f, 0f, 402f, 874f, fills = listOf(Fill(0xFFF2F2F7)))
                val hero = Node(newId(), NodeType.RECT, "Hero", s1.id, 0f, 0f, 402f, 300f, fills = listOf(Fill(type = FillType.LINEAR, angle = 120f, stops = listOf(GradientStop(0f, 0xFFFF9A8B), GradientStop(0.55f, 0xFFFF6A88), GradientStop(1f, 0xFF7F5AF0)))))
                val blob1 = Node(newId(), NodeType.ELLIPSE, "Blob", s1.id, 230f, 40f, 170f, 170f, fills = listOf(Fill(0xFFFFD166)))
                val blob2 = Node(newId(), NodeType.ELLIPSE, "Blob", s1.id, -40f, 150f, 160f, 160f, fills = listOf(Fill(0xFF06D6A0)))
                val l1 = s1.copy(id = s1.id)
                val a = listOf(l1, hero, blob1, blob2) +
                    place("ios-status-bar", 0f, 0f, s1.id) +
                    place("ios-navbar", 0f, 54f, s1.id, mapOf("title" to "Settings")) +
                    place("ios-list", 0f, 300f, s1.id, mapOf("rows" to "5")) +
                    place("ios-list-toggles", 0f, 600f, s1.id, mapOf("rows" to "2", "header" to "")) +
                    place("ios-tabbar", 0f, 874f - 34f - 62f, s1.id) +
                    place("ios-home-indicator", 0f, 874f - 34f, s1.id)
                // Screen 2: controls on a photo-like background
                val s2 = Node(newId(), NodeType.FRAME, "Controls", null, 442f, 0f, 402f, 874f, fills = listOf(Fill(type = FillType.LINEAR, angle = 70f, stops = listOf(GradientStop(0f, 0xFF0F2027), GradientStop(0.5f, 0xFF2C5364), GradientStop(1f, 0xFF00B4DB)))))
                val stripes = (0 until 14).map { i -> Node(newId(), NodeType.RECT, "Stripe", s2.id, 442f + i * 30f, 0f, 12f, 874f, rotation = 0f, fills = listOf(Fill(if (i % 2 == 0) 0x33FFFFFF else 0x1AFFD166))) }
                val big = Node(newId(), NodeType.TEXT, "Big", s2.id, 462f, 120f, 100f, 100f, text = "Aa", fontSize = 160f, fontWeight = 900, fills = listOf(Fill(0xFFFFD166)))
                val b = listOf(s2) + stripes + big +
                    place("ios-status-bar-light", 442f, 0f, s2.id) +
                    place("ios-btn-glass", 462f, 330f, s2.id, mapOf("appearance" to "dark")) +
                    place("ios-btn-prominent", 590f, 322f, s2.id) +
                    place("ios-btn-circle", 772f, 326f, s2.id, mapOf("appearance" to "dark")) +
                    place("ios-toggle", 462f, 410f, s2.id) +
                    place("ios-slider", 552f, 410f, s2.id, mapOf("width" to "260")) +
                    place("ios-segmented", 462f, 470f, s2.id) +
                    place("ios-search", 458f, 540f, s2.id, mapOf("appearance" to "dark")) +
                    place("ios-menu", 462f, 600f, s2.id, mapOf("appearance" to "dark")) +
                    place("ios-page-control", 722f, 650f, s2.id, mapOf("appearance" to "dark")) +
                    place("ios-toolbar", 442f, 874f - 34f - 48f, s2.id, mapOf("appearance" to "dark")) +
                    place("ios-home-indicator", 442f, 874f - 34f, s2.id, emptyMap())
                fitTextNodes(a + b, m).normalized()
            }
            Canvas(Modifier.fillMaxSize()) {
                val tree = buildTree(pages)
                val env = RenderEnv(m, emptyMap(), cache, pixelScale = 2f)
                scale(2f, 2f, Offset.Zero) { drawNodes(tree[null].orEmpty(), tree, env) }
            }
        }
        try {
            var t = 0L
            repeat(3) { scene.render(t).close(); t += 16_000_000L }
            val data = scene.render(t).encodeToData(EncodedImageFormat.PNG) ?: return
            File(out, "ios_screen.png").writeBytes(data.bytes)
        } finally {
            scene.close()
        }
    }

    /** iOS physics up close, at 2×: the tab bar drop between tabs, glass pulled by a finger, a switch dragged halfway. */
    @Test
    fun iosMotion() {
        I18n.language = AppLanguage.EN
        val scene = ImageComposeScene(900, 1100, Density(1f)) {
            val m = rememberTextMeasurer(cacheSize = 512)
            val cache = remember { ImageCache() }
            val frames = remember {
                val fit = { l: List<Node> -> fitTextNodes(l, m) }
                fun lib(key: String) = app.maket.editor.AllLibrary.first { it.key == key }
                val bg = Node(newId(), NodeType.FRAME, "Screen", null, 0f, 0f, 430f, 520f, fills = listOf(Fill(type = FillType.LINEAR, angle = 70f, stops = listOf(GradientStop(0f, 0xFFFF9A8B), GradientStop(0.5f, 0xFF7F5AF0), GradientStop(1f, 0xFF2CB67D)))))
                val deco = (0 until 9).map { i -> Node(newId(), NodeType.TEXT, "T", bg.id, 10f, 10f + i * 56f, 420f, 50f, text = "Photos · Music · Maps", fontSize = 40f, fontWeight = 800, fills = listOf(Fill(0x66FFFFFF))) }
                val rootOf = HashMap<String, String>()
                fun place(key: String, x: Float, y: Float, extra: Map<String, String> = emptyMap()): List<Node> {
                    val item = lib(key); val p = item.param!!
                    val props = item.startProps() + extra
                    return p.build(Offset(x, y), props).mapIndexed { i, n -> if (i == 0) { rootOf[key] = n.id; n.copy(parentId = bg.id, libKey = p.id, libProps = props) } else n }
                }
                val base = fit(listOf(bg) + deco + place("ios-tabbar", 0f, 30f) + place("ios-btn-glass", 30f, 150f) + place("ios-btn-circle", 200f, 140f) +
                    place("ios-toggle", 30f, 240f) + place("ios-segmented", 20f, 300f) + place("ios-slider", 30f, 380f)).normalized()
                fun root(key: String) = base.first { it.id == rootOf[key] }
                fun touchAt(key: String, fx: Float, fy: Float): Pair<app.maket.editor.IosTouch, Offset> {
                    val r = root(key); val w = Offset(r.x + r.w * fx, r.y + r.h * fy)
                    return app.maket.editor.iosTouchStart(base, playHit(base, bg.id, w)!!, w, bg.id, 1)!! to w
                }
                val out = ArrayList<List<Node>>()
                out += base
                // Tab bar: the drop held between the 2nd and 3rd tab, moving right
                run {
                    val (t, w) = touchAt("ios-tabbar", 0.3f, 0.5f)
                    out += app.maket.editor.iosLook(base, t.copy(at = w), 1f, Offset.Zero, w.x + 40f, fit, speed = 600f)
                }
                // Glass button pulled right and down; the circle just pressed
                run {
                    val (t, w) = touchAt("ios-btn-glass", 0.5f, 0.5f)
                    var l = app.maket.editor.iosLook(base, t.copy(at = w + Offset(16f, 6f)), 1f, Offset(12f, 5f), 0f, fit)
                    val (t2, w2) = touchAt("ios-btn-circle", 0.5f, 0.5f)
                    l = app.maket.editor.iosLook(l, t2.copy(at = w2), 1.1f, Offset.Zero, 0f, fit)
                    // Switch dragged halfway; segmented drop over "Month"
                    val (t3, w3) = touchAt("ios-toggle", 0.8f, 0.5f)
                    l = app.maket.editor.iosLook(l, t3.copy(at = w3), 1f, Offset.Zero, 0.55f, fit, speed = 300f)
                    val (t4, w4) = touchAt("ios-segmented", 0.62f, 0.5f)
                    l = app.maket.editor.iosLook(l, t4.copy(at = w4), 1f, Offset.Zero, w4.x, fit)
                    out += l
                }
                out
            }
            Canvas(Modifier.fillMaxSize()) {
                frames.forEachIndexed { i, list ->
                    val tree = buildTree(list)
                    val env = RenderEnv(m, emptyMap(), cache, pixelScale = 2f)
                    val ox = if (i == 0) 0f else 450f
                    val oy = if (i == 2) 560f else 0f
                    if (i == 0) {
                        translate(0f, 560f) { scale(1f, 1f, Offset.Zero) { drawNodes(tree[null].orEmpty(), tree, env) } }
                    } else translate(ox, oy) { drawNodes(tree[null].orEmpty(), tree, env) }
                }
            }
        }
        try {
            var t = 0L
            repeat(3) { scene.render(t).close(); t += 16_000_000L }
            val data = scene.render(t).encodeToData(EncodedImageFormat.PNG) ?: return
            File(out, "ios_motion.png").writeBytes(data.bytes)
        } finally {
            scene.close()
        }
    }
}
