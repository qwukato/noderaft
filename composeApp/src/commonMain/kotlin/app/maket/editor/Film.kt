// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.maket.data.VideoStore
import app.maket.model.Document
import app.maket.model.MotionLoop
import app.maket.model.Node
import app.maket.model.Timeline
import app.maket.model.VideoClip
import app.maket.model.VideoEnd
import app.maket.model.VideoStart
import app.maket.model.descendantIds
import app.maket.model.place
import app.maket.motion.MotionScene
import app.maket.platform.PicturePress
import app.maket.platform.VideoStills
import app.maket.platform.deleteFile
import app.maket.platform.encodePng
import app.maket.platform.filmSize
import app.maket.platform.isDesktopPlatform
import app.maket.platform.nowMillis
import app.maket.platform.openFilm
import app.maket.platform.openStills
import app.maket.platform.readPixelsArgb
import app.maket.platform.writeBinaryFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// A frame's timeline as a film, a GIF or a picture of one moment: drawn by the same code as the canvas, beside the screen.

enum class FilmKind(val ext: String, val mime: String) { MP4("mp4", "video/mp4"), GIF("gif", "image/gif"), PNG("png", "image/png") }

/** What is wanted. [short]: pixels on the shorter side; 0 = as large as the frame. */
data class FilmWish(val kind: FilmKind = FilmKind.MP4, val short: Int = 1080, val fps: Int = 30, /** How many times it plays, one after another. */ val rounds: Int = 1, val forEver: Boolean = true, val sound: Boolean = true)

/** Width and height in pixels of a film of a frame [w] × [h] wide: even, and no larger than can be made. */
fun FilmWish.size(w: Float, h: Float): Pair<Int, Int> {
    val s = min(w, h).coerceAtLeast(1f); var k = if (short <= 0) 1f else short / s
    if (kind != FilmKind.MP4) { k = min(k, min(8192f / max(w, h), kotlin.math.sqrt((if (kind == FilmKind.GIF) 1_600_000f else 24_000_000f) / (w * h)))); return max(2, (w * k).roundToInt()) to max(2, (h * k).roundToInt()) }
    return filmSize(max(16, (w * k / 2f).roundToInt() * 2), max(16, (h * k / 2f).roundToInt() * 2), fps)
}

/** How long it all is, ms: there and back is one round. */
fun FilmWish.lasts(l: Timeline): Float = l.length * (if (l.loop == MotionLoop.PINGPONG) 2f else 1f) * (if (kind == FilmKind.MP4) rounds else 1)

/** The film's moments, in the timeline's own ms. A film that plays once ends on its very last moment; one that goes round doesn't say it twice. */
fun FilmWish.moments(l: Timeline): FloatArray {
    val whole = lasts(l); val step = 1000f / fps
    val round = l.length * (if (l.loop == MotionLoop.PINGPONG) 2f else 1f)
    val goes = l.loop != MotionLoop.ONCE
    val n = if (goes) max(1, ceil(whole / step - 0.01f).toInt()) else max(1, floor(whole / step + 0.01f).toInt() + 1)
    return FloatArray(n) { i -> val t = i * step; val last = rounds > 1 && kind == FilmKind.MP4 && !goes; if (goes) l.place(t) else if (last) { val k = min((t / round).toInt(), rounds - 1); min(t - k * round, l.length) } else min(t, l.length) }
}

/** What second of its file a video shows when its screen has been up for [ms]; a video that waits to be touched stands at its start. */
fun VideoClip.secondAt(ms: Float): Float {
    val wait = when (start) { VideoStart.SCREEN -> 0f; VideoStart.DELAY -> delay.toFloat(); else -> return from }
    val gone = (ms - wait).coerceAtLeast(0f) / 1000f * speed.coerceIn(0.25f, 4f); val long = (until - from).coerceAtLeast(0.05f)
    return when { gone < long -> from + gone; end == VideoEnd.LOOP -> from + gone % long; end == VideoEnd.STOP -> until - 0.04f; else -> from }
}

/** Draws one frame of the design at any moment of its timeline. Its layers, texts and pictures are its own: the screen is not disturbed. Used by one thread. */
internal class FilmStage(doc: Document, page: List<Node>, private val root: String, val width: Int, val height: Int, private val ground: Color) {
    private val measurer = measurerApart()
    private val scene = MotionScene(page.apart()) { fitTextNodes(it, measurer) }
    private val doc = if (page.none { it.liveOf != null }) doc else doc.copy(pages = doc.pages.map { it.copy(nodes = it.nodes.apart()) })
    private val cache = ImageCache()
    private val frame = scene.nodes.first { it.id == root }
    private val area = Rect(frame.x, frame.y, frame.x + frame.w, frame.y + frame.h)
    private val k = max(width / area.width, height / area.height)
    private val press = PicturePress(width, height)

    private val films = HashMap<String, VideoStills>()
    private val shown = object : VideoPictures {
        var ms = 0f; var beat = 0
        private val clips = scene.nodes.filter { it.video?.on == true }.associateBy { it.id }
        private val none = HashSet<String>()
        override fun version(id: String) = beat
        override fun picture(id: String): ImageBitmap? {
            val n = clips[id] ?: return null; val c = n.video ?: return null
            if (id in none) return null
            val f = films[id] ?: run {
                val s = min(1f, max(n.w * k / c.width.coerceAtLeast(1), n.h * k / c.height.coerceAtLeast(1)).coerceAtLeast(0.05f))
                val o = if (VideoStore.has(c.file)) openStills(VideoStore.path(c.file), max(2, (c.width * s).roundToInt() / 2 * 2), max(2, (c.height * s).roundToInt() / 2 * 2)) else null
                if (o == null) { none += id; return null }
                films[id] = o; o
            }
            return f.at(c.secondAt(ms))
        }
    }

    /** [t]: the timeline's moment; [gone]: ms since the film began (videos go on while the timeline goes round). */
    fun draw(t: Float, gone: Float = t): ImageBitmap {
        val nodes = scene.at(root, t).nodes
        shown.ms = gone; shown.beat++
        val tree = buildTree(nodes); val n = nodes.first { it.id == root }
        return press.draw { c: Canvas ->
            val env = RenderEnv(measurer, doc.images, cache, pixelScale = k, cacheBackdrops = false, videos = shown, pages = doc.pages, background = ground)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, c, Size(width.toFloat(), height.toFloat())) {
                if (ground.alpha > 0f) drawRect(ground)
                withTransform({ scale(k, k, Offset.Zero); translate(-area.left - (area.width - width / k) / 2f, -area.top - (area.height - height / k) / 2f) }) { clipRect(area.left - 1f, area.top - 1f, area.right + 1f, area.bottom + 1f) { drawNode(n, tree, env) } }
            }
        }
    }

    fun close() { press.close(); films.values.forEach { it.close() } }
}

/** How far a film is. */
class FilmProgress(val done: Int, val all: Int, /** Seconds left, when it can be told. */ val left: Int?, /** The picture being made, small. */ val picture: ImageBitmap?)

/**
 * Makes the film into the file [path]. Pictures are drawn by as many threads as it pays (a phone's graphics chip by one) while another
 * packs them. False when it couldn't be made; when stopped, nothing is left.
 */
suspend fun makeFilm(wish: FilmWish, doc: Document, page: List<Node>, root: String, path: String, ground: Color, sound: ShortArray? = null, at: Float = 0f, onProgress: (FilmProgress) -> Unit): Boolean = withContext(Dispatchers.Default) {
    val n = page.firstOrNull { it.id == root } ?: return@withContext false
    val line = n.timeline ?: Timeline()
    val (w, h) = wish.size(n.w, n.h)
    if (wish.kind == FilmKind.PNG) {
        val s = FilmStage(doc, page, root, w, h, Color.Transparent)
        try { writeBinaryFile(path, encodePng(s.draw(at))); true } finally { s.close() }
    } else {
        // See-through parts of a film would be black
        val back = if (ground.alpha >= 1f) ground else Color.White
        val moments = wish.moments(line); val step = 1000f / wish.fps
        var ok = false
        try {
            coroutineScope {
                val gif = if (wish.kind == FilmKind.GIF) {
                    // Its colours are chosen from a dozen of its pictures, drawn small
                    val k = min(1f, 260f / max(w, h)); val sw = max(2, (w * k).toInt()); val sh = max(2, (h * k).toInt())
                    val s = FilmStage(doc, page, root, sw, sh, back)
                    val some = try { (0 until min(12, moments.size)).map { i -> ensureActive(); val m = i * (moments.size - 1) / max(1, min(12, moments.size) - 1); IntArray(sw * sh).also { readPixelsArgb(s.draw(moments[m], m * step), it, 0, 0, sw, sh) } } } finally { s.close() }
                    GifWriter(w, h, GifColors.of(some), wish.forEver)
                } else null
                val film = if (gif == null) openFilm(path, w, h, wish.fps, filmBits(w, h, wish.fps), sound) ?: return@coroutineScope else null
                val hands = if (isDesktopPlatform) (app.maket.platform.cores() / 2).coerceIn(1, 4).coerceAtMost(max(1, 60_000_000 / (w * h))) else 1
                val ready = List(hands) { Channel<IntArray>(1) }; val free = List(hands) { Channel<IntArray>(2) }
                val makers = List(hands) { k -> launch {
                    val s = FilmStage(doc, page, root, w, h, back)
                    try {
                        repeat(2) { free[k].send(IntArray(w * h)) }
                        var i = k
                        while (i < moments.size) { ensureActive(); val p = free[k].receive(); readPixelsArgb(s.draw(moments[i], i * step), p, 0, 0, w, h); ready[k].send(p); i += hands }
                    } finally { s.close() }
                } }
                var whole = true
                try {
                    val t0 = nowMillis(); var told = 0L; var small: ImageBitmap? = null; var wait = 0f
                    for (i in moments.indices) {
                        ensureActive()
                        val p = ready[i % hands].receive()
                        if (gif != null) { val cs = ((i * step) / 10f).roundToInt() - ((i - 1) * step / 10f).roundToInt(); gif.add(p, if (i == 0) 0 else cs * 10) } else if (!film!!.add(p)) { whole = false; break }
                        val now = nowMillis()
                        if (now - told > 120 || i == moments.lastIndex) {
                            told = now
                            val k = min(1f, 480f / max(w, h)); val sw = max(1, (w * k).toInt()); val sh = max(1, (h * k).toInt())
                            small = app.maket.platform.imageFromArgb(sw, sh, sparse(p, w, h, sw, sh))
                            val spent = now - t0
                            onProgress(FilmProgress(i + 1, moments.size, if (spent > 900 && i > 4) ceil(spent / 1000f / (i + 1) * (moments.size - i - 1)).toInt() else null, small))
                        }
                        free[i % hands].trySend(p)
                    }
                    if (whole) { if (gif != null) { val l = line.loop == MotionLoop.ONCE; writeBinaryFile(path, gif.finish(if (l) max(step.roundToInt(), 600) else step.roundToInt())); ok = true } else ok = film!!.end() }
                    else film?.drop()
                } catch (e: Throwable) { film?.drop(); throw e } finally { makers.forEach { it.cancel() } }
            }
        } catch (e: CancellationException) { deleteFile(path); throw e } catch (e: Throwable) { println("film: $e"); deleteFile(path); ok = false }
        currentCoroutineContext().ensureActive()
        ok
    }
}

private fun sparse(p: IntArray, w: Int, h: Int, sw: Int, sh: Int) = IntArray(sw * sh) { i -> p[(i / sw) * h / sh * w + (i % sw) * w / sw] }

/** As many bits as a clean picture takes: drawn things are easier than what a camera sees. */
private fun filmBits(w: Int, h: Int, fps: Int): Int = (w.toFloat() * h * fps * (if (fps > 40) 0.11f else 0.15f)).coerceIn(1_500_000f, 60_000_000f).toInt()
