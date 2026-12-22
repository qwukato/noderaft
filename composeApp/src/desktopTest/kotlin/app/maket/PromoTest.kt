// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.maket.data.AppSettings
import app.maket.editor.*
import app.maket.model.*
import app.maket.platform.encodePng
import app.maket.ui.AppLanguage
import app.maket.ui.I18n
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.ImageInfo
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test

/** Real pictures and films of the app for its promo video. */
class PromoTest {
    private val out = File("build/promo").apply { mkdirs() }

    private class Loop : kotlinx.coroutines.CoroutineDispatcher() {
        private val queue = java.util.concurrent.ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { queue += block }
        fun run() { var left = 10_000; while (left-- > 0) (queue.poll() ?: return).run() }
    }

    private class Film(val scene: ImageComposeScene, val loop: Loop, val w: Int, val h: Int, val d: Float, file: File, clear: Boolean = false) {
        var t = 0L
        private val info = if (clear) ImageInfo(w, h, org.jetbrains.skia.ColorType.BGRA_8888, org.jetbrains.skia.ColorAlphaType.UNPREMUL) else ImageInfo.makeN32Premul(w, h)
        private val bmp = org.jetbrains.skia.Bitmap().apply { allocPixels(info) }
        private val ff = ProcessBuilder(
            listOf("ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "bgra", "-s", "${w}x$h", "-r", "60", "-i", "-") +
                (if (clear) listOf("-c:v", "libvpx-vp9", "-pix_fmt", "yuva420p", "-b:v", "0", "-crf", "12", "-row-mt", "1", "-cpu-used", "3", "-auto-alt-ref", "0")
                else listOf("-vf", "scale=out_color_matrix=bt709:out_range=tv:flags=accurate_rnd+full_chroma_int", "-c:v", "libx264", "-preset", "medium", "-crf", "11", "-pix_fmt", "yuv420p",
                    "-colorspace", "bt709", "-color_primaries", "bt709", "-color_trc", "bt709", "-color_range", "tv", "-movflags", "+faststart")) + file.path,
        ).redirectErrorStream(true).redirectOutput(File(file.path + ".log")).start()
        private val sink = ff.outputStream.buffered(1 shl 20)
        fun still(): ByteArray { loop.run(); val im = scene.render(t); im.readPixels(bmp, 0, 0); im.close(); loop.run(); t += 16_666_667L; return bmp.readPixels()!! }
        fun skip(n: Int) { repeat(n) { loop.run(); scene.render(t).close(); loop.run(); t += 16_666_667L } }
        fun shoot() { sink.write(still()) }
        fun touch(type: PointerEventType, dp: Offset) = scene.sendPointerEvent(type, dp * d, timeMillis = t / 1_000_000L, type = PointerType.Touch)
        fun close() { sink.close(); ff.waitFor(); scene.close() }
    }

    private fun film(name: String, wDp: Float, hDp: Float, d: Float, clear: Boolean = false, body: (Film) -> Unit, content: @Composable () -> Unit) {
        I18n.language = AppLanguage.RU
        DesignColors.useDocument("baseline", 0xFF6750A4)
        val loop = Loop()
        val w = (wDp * d).toInt() / 2 * 2; val h = (hDp * d).toInt() / 2 * 2
        val scene = ImageComposeScene(w, h, Density(d), coroutineContext = loop) { MaketTheme(mode = ThemeMode.LIGHT, expressive = true) { content() } }
        val f = Film(scene, loop, w, h, d, File(out, if (clear) "$name.webm" else "$name.mp4"), clear)
        try { body(f) } catch (e: Throwable) { File(out, "$name.err.txt").writeText(e.stackTraceToString()) } finally { f.close(); I18n.language = AppLanguage.EN }
    }

    // ------------------------------------------------------------------ the finger

    private var finger by mutableStateOf<Offset?>(null)
    private var pressed by mutableFloatStateOf(0f)
    private var shown by mutableFloatStateOf(0f)
    private var mouse = false

    @Composable
    private fun Finger() = Canvas(Modifier.fillMaxSize()) {
        val p = finger ?: return@Canvas
        val c = Offset(p.x.dp.toPx(), p.y.dp.toPx())
        if (mouse) {
            val a = androidx.compose.ui.graphics.Path().apply { moveTo(0f, 0f); lineTo(0f, 25f); lineTo(6.2f, 19.4f); lineTo(10.4f, 28.6f); lineTo(14.6f, 26.8f); lineTo(10.6f, 17.8f); lineTo(18.6f, 17.4f); close() }
            translate(c.x, c.y) { scale(1.5f, 1.5f, Offset.Zero) { drawPath(a, Color(0xFF1D1B20)); drawPath(a, Color.White, style = Stroke(1.8f, join = androidx.compose.ui.graphics.StrokeJoin.Round)) } }
            return@Canvas
        }
        val r = 23.dp.toPx() * (1f - 0.2f * pressed)
        drawCircle(Color(0xFF1D1B20).copy(alpha = 0.10f * shown), r * 1.35f, c + Offset(0f, 3.dp.toPx()))
        drawCircle(Color(0xFF1D1B20).copy(alpha = (0.28f + 0.14f * pressed) * shown), r, c)
        drawCircle(Color.White.copy(alpha = 0.95f * shown), r, c, style = Stroke(2.4.dp.toPx()))
    }

    private fun ease(x: Float) = x.coerceIn(0f, 1f).let { if (it < 0.5f) 4 * it * it * it else 1 - (-2 * it + 2).let { v -> v * v * v } / 2 }
    private fun mix(a: Offset, b: Offset, t: Float) = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

    /** The finger glides to [to] in [n] frames; with [bow] its way bends aside. */
    private fun Film.glide(to: Offset, n: Int, down: Boolean = false, bow: Float = 0f, each: () -> Unit = {}) {
        val from = finger ?: to
        for (i in 1..n) {
            val e = ease(i / n.toFloat())
            val p = mix(from, to, e) + Offset(bow * sin(e * PI.toFloat()), 0f)
            finger = p
            if (!down) shown = (shown + 0.09f).coerceAtMost(1f)
            if (down) touch(PointerEventType.Move, p)
            each(); shoot()
        }
    }
    private fun Film.down() { touch(PointerEventType.Press, finger!!); for (i in 1..5) { pressed = i / 5f; shoot() } }
    private fun Film.up() { touch(PointerEventType.Release, finger!!); for (i in 4 downTo 0) { pressed = i / 5f; shoot() } }
    private fun Film.rest(n: Int, hide: Boolean = false) = repeat(n) { if (hide) shown = (shown - 0.07f).coerceAtLeast(0f); shoot() }
    private fun Film.start(at: Offset) { finger = at; shown = 0f; pressed = 0f }

    /** Where a colour is in the picture (its middle, in dp), or null. */
    private fun Film.find(argb: Long, area: (Int, Int) -> Boolean = { _, _ -> true }): Offset? {
        val px = still(); var sx = 0L; var sy = 0L; var n = 0
        val r = ((argb shr 16) and 255).toInt(); val g = ((argb shr 8) and 255).toInt(); val b = (argb and 255).toInt()
        for (y in 0 until h step 2) for (x in 0 until w step 2) {
            val i = (y * w + x) * 4
            if ((px[i].toInt() and 255) == b && (px[i + 1].toInt() and 255) == g && (px[i + 2].toInt() and 255) == r && area(x, y)) { sx += x; sy += y; n++ }
        }
        return if (n < 50) null else Offset(sx / n.toFloat() / d, sy / n.toFloat() / d)
    }

    // ------------------------------------------------------------------ files

    private fun Document.only(page: Int, keep: (List<Node>) -> List<Node>): Document {
        val p = pages[page]
        return copy(pages = listOf(p.copy(nodes = keep(p.nodes))))
    }
    private fun List<Node>.tops() = filter { it.parentId == null && it.type == NodeType.FRAME }
    private fun List<Node>.under(id: String) = (setOf(id) + descendantIds(id)).let { s -> filter { it.id in s } }
    private fun example(m: TextMeasurer) = Example.document(1L).withFittedTexts(m)
    private val look = AppSettings(showHints = false, expressiveUi = true, haptics = false)

    /** The editor under a status bar of a phone. */
    @Composable
    private fun PhoneEditor(top: Float, doc: Document) = Box(Modifier.fillMaxSize().background(Color(0xFFF0F0F0))) {
        Box(Modifier.fillMaxSize().padding(top = top.dp)) { Surface(Modifier.fillMaxSize()) { EditorScreen(doc, look, {}, {}, {}) } }
        Finger()
    }

    /** In the hand: a shape is dragged over a poster, then a component is added from the library. */
    @Test
    fun editorPhone() = film("editor", 427f, 952f, 2f, body = { f ->
        f.skip(20); Thread.sleep(300); f.skip(60)
        File(out, "editor_first.png").writeBytes(f.scene.render(f.t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        val rose = f.find(0xFFFFD8E4) ?: Offset(240f, 400f)
        f.start(rose + Offset(70f, 190f))
        f.glide(rose, 24); f.down(); f.up(); f.rest(4)
        f.down()
        f.glide(rose + Offset(-62f, 58f), 30, down = true, bow = 26f)
        f.glide(rose + Offset(-8f, -58f), 34, down = true, bow = -30f)
        f.rest(3); f.up(); f.rest(8)
        File(out, "editor_dragged.png").writeBytes(f.scene.render(f.t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        // Done, then the library
        f.glide(Offset(381f, 905f), 26); f.down(); f.up(); f.rest(24); f.down(); f.up(); f.rest(44)
        File(out, "editor_library.png").writeBytes(f.scene.render(f.t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        f.glide(Offset(200f, 534f), 20); f.down(); f.up(); f.rest(50)
        File(out, "editor_library2.png").writeBytes(f.scene.render(f.t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        f.glide(Offset(214f, 800f), 16); f.down(); f.glide(Offset(224f, 380f), 30, down = true); f.up(); f.rest(60, hide = true)
        File(out, "editor_added.png").writeBytes(f.scene.render(f.t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }) {
        val m = rememberTextMeasurer(cacheSize = 256)
        val doc = remember { example(m).only(0) { l -> l.under(l.tops().first().id) } }
        PhoneEditor(46f, doc)
    }

    /** The computer: the same file, a shape taken and carried. */
    @Test
    fun editorDesktop() = film("desktop", 1512f, 982f, 1f, body = { f ->
        f.skip(20); Thread.sleep(300); f.skip(60)
        File(out, "desktop_first.png").writeBytes(f.scene.render(f.t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        val rose = f.find(0xFFFFD8E4) { x, y -> x in 400..570 && y in 380..560 } ?: Offset(490f, 467f)
        mouse = true
        fun ev(type: PointerEventType, p: Offset) = f.scene.sendPointerEvent(type, p, timeMillis = f.t / 1_000_000L, type = PointerType.Mouse,
            buttons = androidx.compose.ui.input.pointer.PointerButtons(isPrimaryPressed = type == PointerEventType.Press || pressed > 0f),
            button = if (type == PointerEventType.Move) null else androidx.compose.ui.input.pointer.PointerButton.Primary)
        fun go(to: Offset, n: Int, bow: Float = 0f) { val a = finger!!; for (i in 1..n) { val e = ease(i / n.toFloat()); val p = mix(a, to, e) + Offset(0f, bow * sin(e * PI.toFloat())); finger = p; ev(PointerEventType.Move, p); f.shoot() } }
        f.start(Offset(760f, 700f)); shown = 1f
        go(rose, 26); ev(PointerEventType.Press, rose); pressed = 1f; f.rest(4)
        go(rose + Offset(-40f, 96f), 30, 20f); go(rose + Offset(-2f, -46f), 34, -14f); f.rest(3)
        pressed = 0f; ev(PointerEventType.Release, finger!!); f.rest(10); go(Offset(790f, 520f), 30); f.rest(20)
        mouse = false
    }) {
        val m = rememberTextMeasurer(cacheSize = 256)
        val doc = remember { example(m).only(0) { l -> l.tops().take(3).flatMap { t -> l.under(t.id) } } }
        Surface(Modifier.fillMaxSize()) { EditorScreen(doc, look, {}, {}, {}) }
        Finger()
    }

    /** The prototype, played: Morning → timer → done. */
    @Test
    fun play() = film("play", 412f, 1040f, 2f, body = { f ->
        f.skip(20); Thread.sleep(300); f.skip(60)
        // The screen in the window
        val px = f.still(); var l = f.w; var r = 0; var t = f.h; var b = 0
        fun lit(x: Int, y: Int): Boolean { val i = (y * f.w + x) * 4; return (px[i].toInt() and 255) > 200 && (px[i + 2].toInt() and 255) > 200 }
        val lim = (f.h * 0.86f).toInt()
        for (y in 0 until lim) if (lit(f.w / 2, y)) { t = minOf(t, y); b = maxOf(b, y) }
        val my = (t + b) / 2
        for (x in 0 until f.w) if (lit(x, my)) { l = minOf(l, x); r = maxOf(r, x) }
        File(out, "play_box.txt").writeText("$l $t ${r + 1} ${b + 1}")
        val k = (r + 1 - l) / f.d / 412f
        fun at(x: Float, y: Float) = Offset(l / f.d + x * k, t / f.d + y * k)
        File(out, "play_first.png").writeBytes(f.scene.render(f.t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        f.start(at(330f, 620f))
        f.rest(8)
        f.glide(at(270f, 290f), 26); f.down(); f.up(); f.rest(52)
        f.glide(at(320f, 682f), 20); f.down(); f.up(); f.rest(26)
        f.glide(at(206f, 830f), 18); f.down(); f.up(); f.rest(90, hide = true)
    }) {
        val m = rememberTextMeasurer(cacheSize = 256)
        val st = remember { val d = example(m); EditorState(d.copy(pages = listOf(d.pages[1]))) }
        Surface(Modifier.fillMaxSize()) { PlayScreen(st) {} }
        Finger()
    }

    // ------------------------------------------------------------------ worlds drawn by the editor's renderer

    /** A spring from 0 to 1. */
    private fun spring(t: Float, damp: Float = 0.62f, stiff: Float = 260f): Float {
        if (t <= 0f) return 0f
        val w = sqrt(stiff)
        if (damp >= 1f) return 1f - exp(-w * t) * (1f + w * t)
        val wd = w * sqrt(1f - damp * damp)
        return 1f - exp(-damp * w * t) * (cos(wd * t) + damp * w / wd * sin(wd * t))
    }

    private fun world(name: String, frames: Int, w: Float = 540f, h: Float = 720f, d: Float = 2f, clear: Boolean = false, nodes: (Float, (List<Node>) -> List<Node>, MutableMap<String, Float>) -> List<Node>) {
        var clock by mutableFloatStateOf(0f)
        film(name, w, h, d, clear, { f -> f.skip(3); for (i in 0 until frames) { clock = i / 60f; f.shoot() } }) {
            val m = rememberTextMeasurer(cacheSize = 512)
            val cache = remember { ImageCache() }
            Canvas(Modifier.fillMaxSize()) {
                val scales = HashMap<String, Float>()
                val list = nodes(clock, { l -> fitTextNodes(l, m) }, scales)
                val bg = Color(0xFFEADDFF)
                if (!clear) drawRect(bg)
                scale(d, d, Offset.Zero) {
                    val tree = buildTree(list)
                    drawNodes(tree[null].orEmpty(), tree, RenderEnv(m, emptyMap(), cache, pixelScale = d, background = bg, scales = scales))
                }
            }
            Finger()
        }
    }

    private val soft = Effect(EffectType.DROP_SHADOW, color = 0x4021005D, y = 26f, blur = 44f)
    private fun shape(key: String, id: String, cx: Float, cy: Float, size: Float, color: Long) =
        ExpressiveShapes.first { it.key == key }.build(size).let { it.copy(id = id, x = cx - it.w / 2f, y = cy - it.h / 2f, fills = listOf(Fill(color))) }
    private fun Node.turn(tx: Float, ty: Float, depth: Float, bevel: Float, gloss: Float = 0.75f, roll: Float = 0f) =
        copy(tiltX = tx, tiltY = ty, camera = 1100f, depth = depth, bevel = bevel, gloss = gloss, depthShade = 0.5f, rotation = roll)
    private fun back(color: Long) = Node("bg", NodeType.RECT, "", null, -40f, -40f, 620f, 800f, fills = listOf(Fill(color)))

    /** A flat cookie swells into a solid; more solids join it. */
    @Test
    fun solids() = world("solid", 200) { t, _, _ ->
        val p = spring(t - 0.35f, 0.55f, 120f)
        val sway = (t - 0.35f).coerceAtLeast(0f)
        val out = mutableListOf(back(0xFFEADDFF))
        val more = listOf(
            listOf("heart", 0xFFEC6A93, 96f, 262f, 156f, 0.95f), listOf("flower", 0xFFFFB955, 446f, 270f, 164f, 1.10f),
            listOf("clover-4", 0xFF4FB6C6, 98f, 640f, 158f, 1.25f), listOf("soft-burst", 0xFFFF8A65, 440f, 648f, 168f, 1.40f),
        )
        more.forEachIndexed { i, a ->
            val q = spring(t - (a[5] as Float), 0.58f, 150f)
            if (t > (a[5] as Float)) {
                val cx = 270f + ((a[2] as Float) - 270f) * q; val cy = 462f + ((a[3] as Float) - 462f) * q
                val s = (a[4] as Float) * q.coerceIn(0.02f, 1.2f)
                val turn = t * 1.5f + i * 1.7f
                out += shape(a[0] as String, "m$i", cx, cy, s, (a[1] as Number).toLong()).turn(16f * sin(turn * 0.9f) + 8f, 30f * cos(turn), s * 0.32f, s * 0.24f, 0.55f, roll = 10f * sin(turn * 0.6f)).copy(effects = listOf(soft))
            }
        }
        val big = 318f * (1f + 0.06f * p)
        out += shape("cookie-9", "main", 270f, 462f, big, 0xFF7357E8)
            .turn(20f * p * cos(sway * 1.1f).let { 0.6f + 0.4f * it }, 360f * (1f - spring(t - 0.35f, 1f, 26f)).let { if (t < 0.35f) 0f else it } + 36f * p * sin(sway * 1.75f + 0.5f), 104f * p.coerceAtLeast(0f), 50f * p.coerceIn(0f, 1f), 0.5f * p.coerceIn(0f, 1f), 14f * sin(sway * 0.8f))
            .copy(effects = if (p > 0.02f) listOf(soft) else emptyList())
        out
    }

    /** Solids fly out of the depth past the camera. */
    @Test
    fun flyBy() {
        val all = listOf(
            listOf("heart", 0xFFEC6A93, -0.62f, -0.55f, 0.00f, 1.0f), listOf("cookie-9", 0xFF7357E8, 0.70f, -0.30f, 0.05f, 1.15f), listOf("flower", 0xFFFFB955, 0.35f, 0.75f, 0.10f, 1.0f),
            listOf("clover-4", 0xFF4FB6C6, -0.75f, 0.42f, 0.14f, 1.05f), listOf("soft-burst", 0xFFFF8A65, 0.15f, -0.80f, 0.19f, 0.95f), listOf("sunny", 0xFF9B7BFF, -0.35f, 0.80f, 0.24f, 0.9f), listOf("puffy", 0xFF5BC98C, 0.80f, 0.40f, 0.28f, 0.95f),
        )
        for (v in 0..1) world("fly$v", 78, clear = true) { t, _, _ ->
            all.mapIndexedNotNull { i, a ->
                val q = (t - (a[4] as Float)) / 0.92f
                if (q <= 0f || q >= 1f) return@mapIndexedNotNull null
                // From far away to past the lens: 1 / distance
                val z = 1f / (1.06f - q * 1.0f)
                val m = if (v == 0) 1f else -1f
                val size = 46f * (a[5] as Float) * z
                val x = 270f + m * (a[2] as Float) * 78f * z; val y = 380f + (a[3] as Float) * 92f * z
                if (size > 1100f || x < -size || x > 540f + size || y < -size || y > 720f + size) return@mapIndexedNotNull null
                val k = if (v == 0) i else (i + 3) % all.size
                size to shape(all[k][0] as String, "f$i", x, y, size, (all[k][1] as Number).toLong()).turn(30f * sin(t * 4f + i), 40f * cos(t * 3.4f + i * 2f), size * 0.32f, size * 0.2f, 0.6f, 160f * t * (if (i % 2 == 0) 1f else -1f) + i * 40f)
            }.sortedBy { it.first }.map { it.second }
        }
    }

    /** The app's own sign, put together flat, becomes a solid and turns around once. */
    @Test
    fun logo() = world("logo", 210, 400f, 480f, 2f, clear = true) { t, _, _ ->
        val k = 0.6292f; val ox = 200f - 178f * k; val oy = 230f - 200.25f * k; val r = 66.75f * k
        fun part(id: String, x: Float, y: Float, w: Float, h: Float, c: Long, tl: Boolean = true, tr: Boolean = true, br: Boolean = true, bl: Boolean = true, rad: Float = r) =
            Node(id, NodeType.RECT, id, "logo", ox + x * k, oy + y * k, w * k, h * k, cornerRadii = listOf(tl, tr, br, bl).map { if (it) rad else 0f }, fills = listOf(Fill(c)))
        val p = spring(t - 0.05f, 0.6f, 110f)
        val s = (t - 0.05f).coerceAtLeast(0f)
        val spin = if (s <= 0f) 0f else 360f * (1f - spring(s, 1f, 20f))
        listOf(
            Node("logo", NodeType.GROUP, "logo", null, ox, oy, 356f * k, 400.5f * k)
                .turn(12f * p.coerceIn(0f, 1.3f) * cos(s * 1.2f), spin + 26f * p.coerceIn(0f, 1.2f) * sin(s * 1.6f + 0.4f), 46f * p.coerceAtLeast(0f), 13f * p.coerceIn(0f, 1f), 0.55f * p.coerceIn(0f, 1f))
                .copy(effects = if (p > 0.02f) listOf(soft) else emptyList()),
            part("l1", 0f, 133.5f, 133.5f, 267f, 0xFF684DAB), part("l2", 222.5f, 133.5f, 133.5f, 267f, 0xFF9A82DB),
            part("l3", 0f, 133.5f, 133.5f, 133.5f, 0xFFB69DF8, tr = false), part("l4", 0f, 0f, 133.5f, 133.5f, 0xFF684DAB, br = false),
            part("l5", 222.5f, 0f, 133.5f, 133.5f, 0xFFB69DF8, bl = false), part("l6", 222.5f, 133.5f, 133.5f, 133.5f, 0xFF684DAB, tl = false),
            part("l7", 133.5f, 133.5f, 89f, 133.5f, 0xFFD0BCFF, rad = 44.5f * k),
        )
    }

    /** Glass goes over colours and letters. */
    @Test
    fun glass() = world("glass", 200) { t, fit, _ ->
        val out = mutableListOf(back(0xFF21005D))
        fun blob(key: String, id: String, x: Float, y: Float, s: Float, c: Long, k: Float) {
            out += shape(key, id, x + 14f * sin(t * k + s), y + 14f * cos(t * k * 0.8f + s), s, c).copy(rotation = 26f * t * (if (k > 1f) 1f else -1f))
        }
        blob("cookie-12", "a", 96f, 300f, 270f, 0xFFFF8A65, 1.1f)
        blob("sunny", "b", 470f, 400f, 290f, 0xFF7B5CFF, 0.9f)
        blob("clover-8", "c", 130f, 640f, 250f, 0xFF39C5BB, 1.2f)
        blob("puffy", "d", 440f, 690f, 240f, 0xFFFF5C93, 0.8f)
        out += fit(listOf(Node("word", NodeType.TEXT, "", null, 0f, 396f, 540f, 150f, text = "стекло", fontSize = 150f, fontWeight = 700, autoWidth = false, textAlign = TextAlignment.CENTER, fills = listOf(Fill(0xFFFFFFFF)))))
        val turn = t * 1.5f
        val x = 270f - 118f * cos(t * 1.55f); val y = 474f + 34f * sin(t * 2.1f)
        out += shape("flower", "glass", x, y, 312f, 0x14FFFFFF).turn(16f * sin(turn), 26f * cos(turn * 0.9f), 62f, 40f, 0.7f, 24f * t)
            .copy(fills = listOf(Fill(0x14FFFFFF)), effects = listOf(Effect(EffectType.DROP_SHADOW, color = 0x59000000, y = 24f, blur = 40f), Effect(EffectType.GLASS, blur = 0.5f, refraction = 90f, light = 100f)))
        out
    }

    // ------------------------------------------------------------------ boards of components

    private class Part(val id: String, val key: String, val x: Float, val y: Float, val props: Map<String, String> = emptyMap())
    private class Go(val at: Float, val id: String, val dur: Float, vararg val props: Pair<String, (Float) -> String>)

    private fun build(p: Part, fit: (List<Node>) -> List<Node>): List<Node> {
        val lib = AllLibrary.firstOrNull { it.key == p.key }
        val comp = lib?.param ?: componentFor(p.key)!!
        val props = comp.defaults + (lib?.preset ?: emptyMap()) + p.props
        val built = fit(comp.build(Offset(p.x, p.y), props).themed()).normalized()
        val ids = built.map { it.id }.toSet()
        val root = built.first { it.parentId !in ids }
        return built.map { n ->
            val a = if (n.id == root.id) n.copy(id = p.id, libKey = comp.id, libProps = props) else n.copy(id = p.id + "/" + n.id)
            if (n.id == root.id) a.copy(parentId = null) else a.copy(parentId = if (n.parentId == root.id) p.id else p.id + "/" + n.parentId)
        }
    }

    /** [steps]: at a time a component's settings become other ones, all along the way of a spring or a drag. */
    private fun board(name: String, bg: (Float) -> List<Node>, parts: List<Part>, steps: List<Go>, frames: Int = 170) {
        val base = HashMap<String, List<Node>>()
        val made = HashMap<String, List<Node>>()
        world(name, frames) { t, fit, scales ->
            val list = ArrayList(bg(t))
            parts.forEachIndexed { i, p ->
                var cur = base.getOrPut(p.id) { build(p, fit) }
                for ((k, s) in steps.withIndex()) if (s.id == p.id && t >= s.at) {
                    val q = ((t - s.at) / s.dur).coerceIn(0f, 1f)
                    val from = cur
                    if (s.dur > 0f && s.props.first().second(0f) != s.props.first().second(0.5f)) {
                        // Dragged: the value itself moves
                        cur = from.withComponentProps(p.id, from.first { it.id == p.id }.libProps + s.props.associate { it.first to it.second(ease(q)) }, fit)
                    } else {
                        val to = made.getOrPut("${p.id}$k") { from.withComponentProps(p.id, from.first { it.id == p.id }.libProps + s.props.associate { it.first to it.second(1f) }, fit) }
                        val sc = HashMap<String, Float>()
                        cur = blend(from, to, spring(t - s.at, 0.66f, 420f), from.associate { it.id to it.id }, to.associate { it.id to it.id }, scalesOut = sc, effects = spring(t - s.at, 1f, 900f))
                        scales += sc
                    }
                }
                val e = spring(t - 0.05f - i * 0.055f, 0.6f, 230f)
                val rise = (1f - e) * 90f
                val o = ((t - 0.05f - i * 0.055f) * 7f).coerceIn(0f, 1f)
                scales[p.id] = 0.72f + 0.28f * e
                list += cur.map { n -> n.copy(y = n.y + rise).let { if (it.id == p.id) it.copy(opacity = it.opacity * o) else it } }
            }
            liveMotion(list, t)
        }
    }

    private fun num(a: Int, b: Int): (Float) -> String = { q -> (a + (b - a) * q).toInt().toString() }
    private fun to(v: String): (Float) -> String = { v }

    @Test
    fun boardMaterial() = board(
        "m3", { t -> listOf(back(0xFFFEF7FF), shape("cookie-12", "deco", 470f, 640f, 420f, 0xFFEADDFF).copy(rotation = 14f * t), shape("puffy", "deco2", 40f, 250f, 260f, 0xFFFFD8E4).copy(rotation = -16f * t)) },
        listOf(
            Part("a", "p-button", 40f, 214f, mapOf("label" to "Начать", "size" to "l", "showIcon" to "true", "icon" to "PlayArrow")),
            Part("b", "p-loading", 396f, 214f, mapOf("size" to "96")),
            Part("c", "p-button-group", 40f, 338f, mapOf("type" to "connected", "size" to "m", "count" to "3", "selected" to "1", "labels" to "День,Неделя,Месяц")),
            Part("d", "p-switch", 440f, 350f, mapOf("checked" to "false", "icons" to "true")),
            Part("e", "p-slider", 40f, 424f, mapOf("size" to "l", "width" to "460", "value" to "30", "showIcon" to "true", "icon" to "WbSunny")),
            Part("f", "p-progress", 40f, 524f, mapOf("wavy" to "true", "thickness" to "8", "width" to "460", "value" to "24")),
            Part("g", "p-toolbar", 92f, 584f, mapOf("color" to "vibrant", "count" to "4", "selected" to "1", "fab" to "true", "icon1" to "Home", "icon2" to "Event", "icon3" to "BarChart", "icon4" to "Settings")),
        ),
        listOf(
            Go(0.75f, "d", 0f, "checked" to to("true")), Go(0.8f, "e", 0.9f, "value" to num(30, 82)), Go(0.7f, "f", 1.6f, "value" to num(24, 88)),
            Go(1.05f, "c", 0f, "selected" to to("2")), Go(1.35f, "g", 0f, "selected" to to("3")), Go(1.75f, "c", 0f, "selected" to to("3")), Go(2.05f, "d", 0f, "checked" to to("false")),
        ),
    )

    @Test
    fun boardIos() = board(
        "ios", { t -> listOf(back(0xFF5B8DEF).copy(fills = listOf(Fill(0xFFFF5F7E, type = FillType.LINEAR, angle = 60f, stops = listOf(GradientStop(0f, 0xFFFF8A5C), GradientStop(0.5f, 0xFFFF5F8E), GradientStop(1f, 0xFF7A5CFF))))),
            Node("o1", NodeType.ELLIPSE, "", null, 330f + 20f * sin(t * 1.3f), 200f + 24f * cos(t), 280f, 280f, fills = listOf(Fill(0xFFFFD166))),
            Node("o2", NodeType.ELLIPSE, "", null, -90f + 24f * cos(t * 1.1f), 470f + 20f * sin(t), 300f, 300f, fills = listOf(Fill(0xFF06D6A0)))) },
        listOf(
            Part("a", "ios-notification", 40f, 206f, mapOf("width" to "460", "app" to "Noderaft", "title" to "Макет готов", "body" to "Все экраны на месте", "tint" to "blue")),
            Part("b", "ios-segmented", 40f, 304f, mapOf("width" to "460", "items" to "День,Неделя,Месяц,Год")),
            Part("c", "ios-toggle", 40f, 362f, mapOf("on" to "false")),
            Part("d", "ios-slider", 130f, 362f, mapOf("width" to "370", "value" to "25")),
            Part("e", "ios-search", 40f, 416f, mapOf("width" to "460", "placeholder" to "Поиск")),
            Part("f", "ios-btn-glass", 40f, 494f, mapOf("label" to "Готово", "size" to "large")),
            Part("g", "ios-btn-prominent", 210f, 494f, mapOf("label" to "Дальше", "size" to "large")),
            Part("h", "ios-tabbar", 40f, 590f, mapOf("width" to "460")),
        ),
        listOf(
            Go(0.7f, "c", 0f, "on" to to("true")), Go(0.8f, "d", 0.9f, "value" to num(25, 78)), Go(0.95f, "b", 0f, "selected" to to("2")),
            Go(1.3f, "h", 0f, "selected" to to("3")), Go(1.65f, "b", 0f, "selected" to to("4")), Go(2.0f, "h", 0f, "selected" to to("2")),
        ),
    )

    @Test
    fun boardOneUi() = board(
        "oneui", { t -> listOf(back(0xFFEDEDF4), shape("circle", "deco", 480f, 260f, 330f, 0xFFD8E2FF).copy(x = 320f + 16f * sin(t)), shape("circle", "deco2", 40f, 640f, 300f, 0xFFDDF3E4)) },
        listOf(
            Part("a", "oui-quick", 80f, 196f),
            Part("b", "oui-slider-thick", 83f, 374f, mapOf("appearance" to "light", "value" to "30")),
            Part("c", "oui-player", 80f, 460f),
            Part("d", "oui-tabbar", 64f, 646f, mapOf("items" to "Фото,Альбом,Истории,Поиск", "width" to "412")),
        ),
        listOf(Go(0.75f, "b", 0.9f, "value" to num(30, 84)), Go(1.1f, "d", 0f, "selected" to to("2")), Go(1.7f, "d", 0f, "selected" to to("3"))),
    )

    // ------------------------------------------------------------------ what it can do: the tiles

    /** The tiles of the example's last page, moving. */
    @Test
    fun tiles() {
        for ((name, index) in listOf("tile_star" to 1, "tile_glass" to 2, "tile_auto" to 3)) {
            I18n.language = AppLanguage.RU
            var base: List<Node>? = null
            world(name, 150, 412f, 412f, 1.6f) { t, fit, _ ->
                val b = base ?: run {
                    val p = Example.document(1L).pages[2]
                    val l = fit(p.nodes).normalized(); val top = l.tops()[index]
                    l.under(top.id).map { it.copy(x = it.x - top.x, y = it.y - top.y, cornerRadius = if (it.id == top.id) 0f else it.cornerRadius) }
                        .let { q -> q.filterNot { n -> n.name.endsWith("· Текст") || q.any { c -> c.id == n.parentId && c.name.endsWith("· Текст") } } }.also { base = it }
                }
                when (index) {
                    1 -> b.map { n -> if (n.type == NodeType.ELLIPSE) n.copy(x = 76f, y = 76f, w = 260f, h = 260f, rotation = 40f * t, fills = n.fills.map { it.copy(inner = 0.62f + 0.22f * sin(t * 3f)) }) else n }
                    2 -> b.map { n -> if (n.type == NodeType.RECT && n.cornerRadius == 60f) n.copy(x = 76f + 88f * sin(t * 2.1f), y = 170f + 40f * cos(t * 1.6f)) else n }
                    else -> {
                        val row = b.filter { it.name.startsWith("Строка") }[1]
                        val list = b.first { it.name == "Список" }
                        // Out at 0.5, back at 1.5
                        val q = spring(t - 0.5f, 0.72f, 210f) - spring(t - 1.5f, 0.72f, 210f)
                        val gone = b.map { if (it.id == row.id) it.copy(visible = false) else it }.normalized()
                        val keys = b.associate { it.id to it.id }
                        blend(b, gone, q, keys, keys).map { n -> n.copy(y = if (n.id == b.first { it.parentId == null }.id) n.y else n.y - 60f) }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ pictures

    private fun picture(w: Float, h: Float, k: Float, draw: DrawScope.() -> Unit): ImageBitmap {
        val bmp = ImageBitmap((w * k).toInt(), (h * k).toInt())
        CanvasDrawScope().draw(Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(bmp), Size(bmp.width.toFloat(), bmp.height.toFloat())) { scale(k, k, Offset.Zero) { draw() } }
        return bmp
    }

    private fun DrawScope.frame(list: List<Node>, id: String, m: TextMeasurer, k: Float) {
        val f = list.first { it.id == id }
        val part = list.under(id).map { if (it.id == id) it.copy(cornerRadius = 0f, cornerRadii = emptyList()) else it }
        val tree = buildTree(part)
        translate(-f.x, -f.y) { drawNodes(tree[null].orEmpty(), tree, RenderEnv(m, emptyMap(), ImageCache(), pixelScale = k)) }
    }

    /** Every poster and screen in several palettes, and the devices with screens in them. */
    @Test
    fun pictures() {
        I18n.language = AppLanguage.RU
        val desk = File(out, "desktop_first.png").takeIf { it.exists() }
        val scene = ImageComposeScene(64, 64, Density(1f)) {
            val m = rememberTextMeasurer(cacheSize = 512)
            LaunchedEffect(Unit) {
                try {
                    val base = example(m)
                    for ((name, scheme) in listOf("violet" to null, "blue" to "blue", "green" to "green", "orange" to "orange", "pink" to "pink", "teal" to "teal")) {
                        val st = EditorState(base)
                        if (scheme != null) { st.setColorScheme(scheme, SchemePresets.first { it.key == scheme }.seed); st.applyFileColors(false) }
                        val pages = st.document.pages
                        listOf(0 to "poster", 1 to "app").forEach { (p, n) ->
                            val l = pages[p].nodes
                            l.tops().forEachIndexed { i, f -> File(out, "${n}_${i + 1}_$name.png").writeBytes(encodePng(picture(f.w, f.h, 1.4f) { frame(l, f.id, m, 1.4f) })) }
                        }
                    }
                    val app = base.pages[1].nodes; val at = app.tops(); val po = base.pages[0].nodes; val pt = po.tops()
                    fun device(id: String, finish: MockFinish, tall: Float, content: DrawScope.(DeviceSpec, Float) -> Unit) {
                        val d = DeviceSpec.of(id)!!; val b = d.mockBounds(); val k = tall / b.height
                        val body = renderMockup(d, finish, k)
                        val pic = picture(b.width, b.height, k) {
                            translate(-b.left, -b.top) { clipPath(d.screenPath()) { content(d, k) } }
                            withTransform({ scale(1f / k, 1f / k, Offset.Zero) }) { drawImage(body) }
                        }
                        File(out, "dev_$id.png").writeBytes(encodePng(pic))
                        File(out, "devices.txt").appendText("$id ${pic.width} ${pic.height} screen ${-b.left * k} ${-b.top * k} ${d.w * k} ${d.h * k} r ${d.radii.map { it * k }}\n")
                    }
                    fun DrawScope.one(l: List<Node>, f: Node, d: DeviceSpec, k: Float, bg: Color) {
                        drawRect(bg, Offset(-20f, -20f), Size(d.w + 40f, d.h + 40f))
                        val s = d.w / f.w
                        scale(s, s, Offset.Zero) { frame(l, f.id, m, k * s) }
                    }
                    fun DrawScope.several(l: List<Node>, fs: List<Node>, d: DeviceSpec, k: Float, bg: Color, share: Float) {
                        drawRect(bg, Offset(-20f, -20f), Size(d.w + 40f, d.h + 40f))
                        val s = d.h * share / fs[0].h; val gap = d.w * 0.035f
                        val full = fs.size * fs[0].w * s + (fs.size - 1) * gap
                        fs.forEachIndexed { i, f ->
                            translate((d.w - full) / 2f + i * (f.w * s + gap), (d.h - f.h * s) / 2f) {
                                scale(s, s, Offset.Zero) { clipPath(Node("", NodeType.RECT, "", null, 0f, 0f, f.w, f.h, cornerRadius = 40f).outline()) { frame(l, f.id, m, k * s) } }
                            }
                        }
                    }
                    device("pixel10pro", MockFinish.GRAPHITE, 1700f) { d, k -> one(app, at[2], d, k, Color(0xFFFFD8E4)) }
                    File(out, "phone_body.png").writeBytes(encodePng(DeviceSpec.of("pixel10pro")!!.let { renderMockup(it, MockFinish.GRAPHITE, 1700f / it.mockBounds().height) }))
                    File(out, "laptop_body.png").writeBytes(encodePng(DeviceSpec.of("macbookpro14")!!.let { renderMockup(it, MockFinish.SILVER, 1500f / it.mockBounds().width) }))
                    device("iphone17pro", MockFinish.SAND, 1200f) { d, k -> one(app, at[0], d, k, Color(0xFFFEF7FF)) }
                    device("galaxys26ultra", MockFinish.BLUE, 1200f) { d, k -> one(app, at[1], d, k, Color(0xFFEADDFF)) }
                    device("pixel10", MockFinish.CLAY, 1200f) { d, k -> one(app, at[2], d, k, Color(0xFFFFD8E4)) }
                    device("iphoneair", MockFinish.SILVER, 1200f) { d, k -> one(po, pt[3], d, k, Color(0xFF4F378B)) }
                    device("iphoneduoopen", MockFinish.SILVER, 1100f) { d, k -> several(app, at.take(2), d, k, Color(0xFFD0BCFF), 0.74f) }
                    device("pixel10profold", MockFinish.GRAPHITE, 1000f) { d, k -> several(app, at.take(2), d, k, Color(0xFFFFD8E4), 0.86f) }
                    device("ipadpro11", MockFinish.SILVER, 1200f) { d, k -> several(po, pt.take(2), d, k, Color(0xFFE8DEF8), 0.62f) }
                    device("watch46", MockFinish.GRAPHITE, 700f) { d, _ ->
                        drawRect(Color.Black, Offset.Zero, Size(d.w, d.h))
                        val list = listOf(shape("cookie-12", "w", d.w / 2f, d.h / 2f, 170f, 0xFFD0BCFF)) +
                            fitTextNodes(listOf(Node("wt", NodeType.TEXT, "", null, 0f, d.h / 2f - 27f, d.w, 50f, text = "10:00", fontSize = 44f, fontWeight = 600, autoWidth = false, textAlign = TextAlignment.CENTER, fills = listOf(Fill(0xFF381E72)))), m)
                        val tree = buildTree(list); drawNodes(tree[null].orEmpty(), tree, RenderEnv(m, emptyMap(), ImageCache(), pixelScale = 3f))
                    }
                    // Figures of the kit as paths, for the shapes the film itself is cut with
                    val keys = listOf("cookie-4", "cookie-6", "cookie-9", "cookie-12", "flower", "clover-4", "clover-8", "soft-burst", "sunny", "very-sunny", "puffy", "heart", "circle", "pentagon", "boom", "gem", "burst")
                    val sb = StringBuilder("{")
                    for (k in keys) ExpressiveShapes.firstOrNull { it.key == k }?.build(200f)?.let { n ->
                        val pm = androidx.compose.ui.graphics.PathMeasure().apply { setPath(n.copy(x = 0f, y = 0f).outline(), true) }
                        sb.append(if (sb.length > 1) ",\n" else "").append("\"$k\":[").append((0 until 240).joinToString(",") { i -> pm.getPosition(pm.length * i / 240f).let { "[%.3f,%.3f]".format(java.util.Locale.US, (it.x - n.w / 2f) / 100f, (it.y - n.h / 2f) / 100f) } }).append("]")
                    }
                    File(out, "shapes.json").writeText("$sb}")
                    File(out, "facts.txt").writeText("devices ${Devices.size}\nlibrary ${AllLibrary.size}\nshapes ${ExpressiveShapes.size}\n" + AllLibrary.groupBy { it.category.name }.map { "${it.key} ${it.value.size}" }.joinToString("\n"))
                } catch (e: Throwable) { File(out, "pictures.err.txt").writeText(e.stackTraceToString()) }
            }
        }
        try { repeat(4) { scene.render(it * 16_000_000L).close() } } finally { scene.close(); I18n.language = AppLanguage.EN }
    }
}
