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
                                    val pressed = hit?.let { pressedLook(nodes0, it, 1f) } ?: nodes0
                                    val after1 = hit?.let { tapComponent(nodes0, it, w, fit) }
                                    val n1 = after1?.nodes ?: nodes0
                                    val hit2 = playHit(n1, frame.id, w)
                                    val n2 = hit2?.let { tapComponent(n1, it, w, fit).nodes } ?: n1
                                    fun sig(l: List<Node>) = l.filter { it.visible }.joinToString { "${it.x.toInt()},${it.y.toInt()},${it.w.toInt()},${it.fills.map { f -> f.color }},${it.text},${it.libProps}" }
                                    val changed = sig(n1) != sig(nodes0)
                                    report.appendLine(
                                        "${item.key.padEnd(24)} unit=${hit?.unit?.name ?: "-"} items=${hit?.items?.size ?: 0} changed=$changed back=${after1?.back} edit=${after1?.edit != null} " +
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
}
