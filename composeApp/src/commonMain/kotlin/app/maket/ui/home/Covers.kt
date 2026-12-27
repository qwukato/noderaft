// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.maket.AppInfo
import app.maket.editor.ImageCache
import app.maket.editor.RenderEnv
import app.maket.editor.buildTree
import app.maket.editor.drawNodes
import app.maket.editor.measurerApart
import app.maket.editor.toColor
import app.maket.model.Document
import app.maket.model.seesBackdrop
import app.maket.model.unionBounds
import app.maket.platform.appDataDir
import app.maket.platform.decodeImage
import app.maket.platform.deleteFile
import app.maket.platform.encodePng
import app.maket.platform.listFileNames
import app.maket.platform.readBinaryFile
import app.maket.platform.writeBinaryFile
import app.maket.ui.theme.MaketMark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pictures of the designs in the lists. Each is made once, away from the screen, and kept as a file: the lists open, scroll and
 * move without reading a single design, however big the designs are.
 */
internal object Covers {
    /** What a picture was made for. */
    data class Key(val id: String, val updated: Long, val w: Int, val h: Int, val bg: Long, val pad: Int)
    /** [image] is null when there is nothing in the design to draw; [bg] is the colour of its page. */
    class Cover(val image: ImageBitmap?, val bg: Color)

    /** The last picture of each design in each kind of list (their padding tells them apart), the newest at the end. */
    private val shown = mutableStateMapOf<String, Pair<Key, Cover>>()
    private val order = ArrayList<String>()
    private fun name(k: Key) = k.id + "|" + k.pad
    private val dir get() = appDataDir() + "/covers"

    // (one after another: designs may be big, and the screen needs the other cores)
    private val hand = Dispatchers.Default.limitedParallelism(1)
    private val texts by lazy { measurerApart() }

    fun of(id: String, pad: Int): Pair<Key, Cover>? = shown["$id|$pad"]

    private fun file(k: Key) = "${k.id}_${k.updated}_${k.w}x${k.h}_${k.bg.toULong().toString(16)}_${k.pad}_${AppInfo.VERSION}.png"

    suspend fun make(k: Key, layout: LayoutDirection, density: Density, load: suspend () -> Document?) {
        if (shown[name(k)]?.first == k) return
        val made = withContext(hand) {
            val path = "$dir/${file(k)}"
            readBinaryFile(path)?.let { b -> if (b.size < 8) Cover(null, Color(k.bg.toULong())) else decodeImage(b)?.let { return@withContext Cover(it, Color(k.bg.toULong())) } }?.let { return@withContext it }
            val doc = load() ?: return@withContext null
            val img = runCatching { draw(doc, k, layout, density) }.getOrElse { return@withContext null }
            runCatching {
                // (of the same design only the pictures of now stay)
                for (f in listFileNames(dir)) if (f.startsWith(k.id + "_") && !f.startsWith("${k.id}_${k.updated}_")) deleteFile("$dir/$f")
                writeBinaryFile(path, if (img == null) byteArrayOf(0) else encodePng(img))
            }
            Cover(img, Color(k.bg.toULong()))
        } ?: return
        val n = name(k)
        shown[n] = k to made
        order.remove(n); order += n
        while (order.size > 80) shown.remove(order.removeAt(0))
    }

    private fun draw(doc: Document, k: Key, layout: LayoutDirection, density: Density): ImageBitmap? {
        val page = doc.pages.firstOrNull() ?: return null
        val b = unionBounds(page.nodes.filter { it.parentId == null && it.visible }) ?: return null
        val bg = if (page.background != 0L) page.background.toColor() else Color(k.bg.toULong())
        val photos = ImageCache().apply { fillSmall(doc) }
        return app.maket.platform.sketch(k.w, k.h) { canvas ->
            CanvasDrawScope().draw(density, layout, canvas, Size(k.w.toFloat(), k.h.toFloat())) {
                drawRect(bg)
                val pad = k.pad.toFloat()
                val s = min((size.width - pad * 2) / maxOf(b.width, 1f), (size.height - pad * 2) / maxOf(b.height, 1f))
                val tree = buildTree(page.nodes)
                val env = RenderEnv(
                    texts, doc.images, photos, pages = doc.pages, background = bg, pixelScale = s,
                    trackBackdrop = page.nodes.any { n -> n.effects.any { it.seesBackdrop() } }, cacheBackdrops = false,
                )
                withTransform({
                    translate((size.width - b.width * s) / 2f, (size.height - b.height * s) / 2f)
                    scale(s, s, Offset.Zero)
                    translate(-b.left, -b.top)
                }) { drawNodes(tree[null].orEmpty(), tree, env) }
            }
        }()
    }

    /** Forgets the pictures of designs that are gone. */
    suspend fun sweep(ids: Set<String>) = withContext(hand) { runCatching { for (f in listFileNames(dir)) if (f.substringBefore('_') !in ids) deleteFile("$dir/$f") } }
}

/** Whether there is a picture of the design yet (an older one counts). */
@Composable
internal fun hasCover(id: String, pad: Dp = 12.dp): Boolean = Covers.of(id, with(LocalDensity.current) { pad.roundToPx() }) != null

/**
 * The picture of a design, as big as this box — or as [full], when the box is only drawn in a little for a moment: then the same
 * picture is shown smaller. [load] is asked for the design only when there is no picture of it yet.
 */
@Composable
internal fun CoverPicture(id: String, updatedAt: Long, pad: Dp = 12.dp, full: IntSize = IntSize.Zero, load: suspend () -> Document?) {
    val density = LocalDensity.current
    val layout = LocalLayoutDirection.current
    val padPx = with(density) { pad.roundToPx() }
    val ground = MaterialTheme.colorScheme.surfaceContainerHighest
    var own by remember { mutableStateOf(IntSize.Zero) }
    val size = if (full != IntSize.Zero) full else own
    val now = Covers.of(id, padPx)
    val key = remember(id, updatedAt, size, ground, padPx) { Covers.Key(id, updatedAt, size.width, size.height, ground.value.toLong(), padPx) }
    LaunchedEffect(key) {
        if (key.w <= 0 || key.h <= 0) return@LaunchedEffect
        // (a window being pulled bigger asks for a new size every frame: the old picture is stretched until it rests)
        if (now != null && now.first.updated == key.updated && now.first != key) delay(220)
        Covers.make(key, layout, density, load)
    }
    val cover = now?.second
    if (cover != null && cover.image == null && now.first.updated == updatedAt) { MaketMark(28.dp, MaterialTheme.colorScheme.outlineVariant); return }
    Canvas(Modifier.fillMaxSize().onSizeChanged { own = it }.background(ground)) {
        val s = IntSize(this.size.width.roundToInt(), this.size.height.roundToInt())
        val img = cover?.image ?: return@Canvas
        if (img.width == s.width && img.height == s.height) drawImage(img)
        else {
            // As much smaller or bigger as the box is; what is left over at the sides has the colour of the page's edge
            val k = maxOf(s.width / img.width.toFloat(), s.height / img.height.toFloat())
            val w = (img.width * k).roundToInt(); val h = (img.height * k).roundToInt()
            drawImage(img, dstOffset = IntOffset((s.width - w) / 2, (s.height - h) / 2), dstSize = IntSize(w, h), filterQuality = FilterQuality.Medium)
        }
    }
}
