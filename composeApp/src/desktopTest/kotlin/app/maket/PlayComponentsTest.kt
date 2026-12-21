// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.maket.editor.ImageCache
import app.maket.editor.M3Library
import app.maket.editor.PlayHit
import app.maket.editor.RenderEnv
import app.maket.editor.buildTree
import app.maket.editor.drawNodes
import app.maket.editor.fitTextNodes
import app.maket.editor.playHit
import app.maket.editor.squishOf
import app.maket.editor.drawStateLayer
import app.maket.editor.pressedLook
import app.maket.editor.tapComponent
import app.maket.editor.startProps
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

/**
 * Presses every component of the library the way Play mode does and draws, for each, four states:
 * as placed · while pressed (squish, morph, state layer) · after the tap · after a second tap.
 * The pictures land in build/screenshots/play_*.png and a text report says what changed.
 */
class PlayComponentsTest {
    private val out = File("build/screenshots").apply { mkdirs() }

    /** Where to press, as a fraction of the component's box (a second item, a ✕, a thumb…). */
    private val tapAt = mapOf(
        "navbar" to (0.62f to 0.4f), "m3e-navbar" to (0.62f to 0.5f),
        "connected" to (0.15f to 0.5f), "m3e-button-group" to (0.85f to 0.5f),
        "segmented" to (0.5f to 0.5f), "tabs" to (0.85f to 0.4f), "radio" to (0.2f to 0.8f),
        "rail" to (0.5f to 0.62f), "m3e-rail-expanded" to (0.3f to 0.62f), "drawer" to (0.3f to 0.4f),
        "date-picker" to (0.55f to 0.62f), "menu" to (0.4f to 0.5f), "chip-filter" to (0.78f to 0.5f),
        "m3e-floating-toolbar" to (0.3f to 0.5f), "m3e-floating-toolbar-vibrant" to (0.62f to 0.5f), "m3e-docked-toolbar" to (0.45f to 0.5f),
        "checkbox" to (0.08f to 0.5f), "slider" to (0.8f to 0.5f), "m3e-wavy-slider" to (0.8f to 0.5f), "m3e-slider-inset" to (0.85f to 0.5f),
        "m3e-fab-menu" to (0.8f to 0.92f), "m3e-split" to (0.88f to 0.5f), "m3e-segmented-list" to (0.5f to 0.5f),
        "side-sheet" to (0.86f to 0.44f), "snackbar" to (0.85f to 0.5f), "dialog" to (0.8f to 0.82f),
        "chip-input" to (0.9f to 0.5f), "topbar" to (0.08f to 0.5f), "icon-buttons" to (0.38f to 0.5f),
        "bottom-app-bar" to (0.3f to 0.5f), "list" to (0.5f to 0.5f),
        "time-picker" to (0.79f to 0.667f), "badges" to (0.22f to 0.6f), "m3e-search-app-bar" to (0.45f to 0.5f),
        "tooltip" to (0.2f to 0.85f), "card-elevated" to (0.15f to 0.9f), "card-outlined" to (0.5f to 0.3f), "m3e-carousel" to (0.75f to 0.5f),
    )

    @Test
    fun pressEveryComponent() {
        I18n.language = AppLanguage.EN
        val items = M3Library
        val report = StringBuilder()
        items.chunked(8).forEachIndexed { page, chunk ->
            val scene = ImageComposeScene(1600, 8 * 210 + 20, Density(1f)) {
                MaketTheme(mode = ThemeMode.LIGHT) {
                    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
                        val m = rememberTextMeasurer(cacheSize = 512)
                        val cache = remember { ImageCache() }
                        Column(Modifier.fillMaxSize().padding(10.dp)) {
                            chunk.forEach { item ->
                                val states = remember(item.key) {
                                    val fit = { l: List<Node> -> fitTextNodes(l, m) }
                                    // The component inside a frame, as in a design
                                    val built = fit(item.build(Offset(40f, 40f))).normalized()
                                    val roots = built.filter { r -> built.none { it.id == r.parentId } }
                                    val b = unionBounds(roots)!!
                                    val frame = Node(newId(), NodeType.FRAME, "Screen", null, 0f, 0f, b.right + 40f, b.bottom + 40f, fills = listOf(app.maket.model.Fill(0xFFFEF7FF)))
                                    val withLib = built.map { n ->
                                        if (n.parentId == null) {
                                            val p = item.param
                                            n.copy(parentId = frame.id, libKey = p?.id ?: item.key, libProps = if (p != null) item.startProps() else emptyMap())
                                        } else n
                                    }
                                    val nodes0 = listOf(frame) + withLib
                                    val root = withLib.first { it.parentId == frame.id }
                                    val (fx, fy) = tapAt[item.key] ?: (0.5f to 0.5f)
                                    val w = Offset(root.x + root.w * fx, root.y + root.h * fy)
                                    val hit = playHit(nodes0, frame.id, w)
                                    val pressed = hit?.let { pressedLook(nodes0, it, 1f) } ?: nodes0
                                    val after1 = hit?.let { tapComponent(nodes0, it, w, fit) }
                                    val n1 = after1?.nodes ?: nodes0
                                    val hit2 = playHit(n1, frame.id, w)
                                    val n2 = hit2?.let { tapComponent(n1, it, w, fit).nodes } ?: n1
                                    val hit2s = "unit2=${hit2?.unit?.name ?: "-"} items2=${hit2?.items?.size ?: 0}"
                                    fun sig(l: List<Node>) = l.filter { it.visible }.joinToString { "${it.x.toInt()},${it.y.toInt()},${it.w.toInt()},${it.fills.map { f -> f.color }},${it.strokes.map { s -> s.color }},${it.rotation}" }
                                    val changed = sig(n1) != sig(nodes0)
                                    report.appendLine(
                                        "${item.key.padEnd(30)} unit=${hit?.unit?.name ?: "-"} items=${hit?.items?.size ?: 0} container=${hit?.container?.name ?: "-"} " +
                                            "changed=$changed back=${after1?.back} edit=${after1?.edit != null} consumed=${after1?.consumed} feedback=${hit?.feedback} $hit2s"
                                    )
                                    listOf(nodes0 to null, pressed to hit, n1 to null, n2 to null) to Pair(frame, w)
                                }
                                Row(Modifier.fillMaxWidth().weight(1f).padding(vertical = 3.dp)) {
                                    Text(item.key, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(150.dp))
                                    val (lists, fw) = states
                                    val (frame, tapW) = fw
                                    listOf("before", "pressed", "after tap", "after 2nd tap").forEachIndexed { i, label ->
                                        val (list, h) = lists[i]
                                        Column(Modifier.weight(1f).fillMaxSize().padding(horizontal = 4.dp)) {
                                            Text(label, style = MaterialTheme.typography.labelSmall)
                                            Canvas(Modifier.fillMaxSize().background(Color(0xFFEDE7F3)).border(1.dp, Color(0xFFD0C8DA))) {
                                                val k = minOf(2f, (size.width - 8f) / frame.w, (size.height - 8f) / frame.h)
                                                val tree = buildTree(list)
                                                val sq = h?.let { squishOf(list, it) }
                                                val scales = if (sq != null) mapOf(sq) else emptyMap()
                                                val env = RenderEnv(m, emptyMap(), cache, pixelScale = k, scales = scales)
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
                            repeat(8 - chunk.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            try {
                var t = 0L
                repeat(4) { scene.render(t).close(); t += 16_000_000L }
                val data = scene.render(t).encodeToData(EncodedImageFormat.PNG) ?: return@forEachIndexed
                File(out, "play_${(page + 1).toString().padStart(2, '0')}.png").writeBytes(data.bytes)
            } finally {
                scene.close()
            }
        }
        File(out, "play_report.txt").writeText(report.toString())
    }
}
