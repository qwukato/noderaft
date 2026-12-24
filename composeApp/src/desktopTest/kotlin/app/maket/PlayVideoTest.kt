// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import app.maket.data.AppSettings
import app.maket.data.VideoStore
import app.maket.editor.EditorScreen
import app.maket.editor.EditorState
import app.maket.editor.PlayScreen
import app.maket.editor.VideoStage
import app.maket.model.Document
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Page
import app.maket.model.ProtoAction
import app.maket.model.Reaction
import app.maket.model.VideoClip
import app.maket.model.VideoEnd
import app.maket.model.VideoStart
import app.maket.platform.openVideo
import app.maket.platform.videoInfo
import app.maket.ui.AppLanguage
import app.maket.ui.I18n
import app.maket.ui.theme.MaketTheme
import app.maket.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacv.FFmpegFrameRecorder
import org.bytedeco.javacv.Frame
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.ByteBuffer
import java.nio.ShortBuffer
import kotlin.io.encoding.Base64
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Videos: read, played in time, looped, started and stopped as they are set up, seen through glass. */
class PlayVideoTest {
    private val out = File("build/screenshots").apply { mkdirs() }

    companion object {
        /** Two seconds, 30 frames a second: the whole picture goes from black to red, with a tone. */
        val file: String by lazy {
            val name = "test0clip.mp4"
            val f = File(VideoStore.path(name)).apply { parentFile.mkdirs() }
            FFmpegFrameRecorder(f, 640, 360, 1).apply {
                videoCodec = avcodec.AV_CODEC_ID_MPEG4; audioCodec = avcodec.AV_CODEC_ID_AAC; format = "mp4"; frameRate = 30.0; sampleRate = 44100; videoBitrate = 2_000_000
                pixelFormat = avutil.AV_PIX_FMT_YUV420P
                start()
                val fr = Frame(640, 360, Frame.DEPTH_UBYTE, 4)
                val row = ByteArray(fr.imageStride)
                for (i in 0 until 60) {
                    for (x in 0 until 640) { row[x * 4 + 2] = (i * 4).toByte(); row[x * 4 + 3] = -1 }
                    val b = fr.image[0] as ByteBuffer
                    b.position(0); repeat(360) { b.put(row) }; b.position(0)
                    timestamp = i * 1_000_000L / 30
                    record(fr, avutil.AV_PIX_FMT_BGRA)
                    recordSamples(44100, 1, ShortBuffer.wrap(ShortArray(1470) { k -> (sin((i * 1470 + k) * 0.06) * 6000).toInt().toShort() }))
                }
                stop(); release()
            }
            name
        }
    }

    private fun red(b: androidx.compose.ui.graphics.ImageBitmap): Int { val p = IntArray(1); b.readPixels(p, b.width / 2, b.height / 2, 1, 1); return p[0] shr 16 and 255 }

    @Test
    fun readsAndPlaysInTime() {
        val path = VideoStore.path(file)
        val info = assertNotNull(runBlocking { videoInfo(path) })
        assertEquals(640 to 360, info.width to info.height)
        assertTrue(abs(info.length - 2f) < 0.15f, "length ${info.length}"); assertTrue(info.sound)
        val p = assertNotNull(openVideo(path, 320, 180))
        try {
            var first: androidx.compose.ui.graphics.ImageBitmap? = null
            val t0 = System.nanoTime()
            while (first == null && System.nanoTime() - t0 < 8e9) { first = p.frame(); Thread.sleep(5) }
            assertNotNull(first, "the first picture comes while it stands")
            assertEquals(320 to 180, first.width to first.height)
            assertTrue(red(first) < 20)
            Thread.sleep(300); assertTrue(p.position < 0.05f, "it stands: ${p.position}")
            p.play()
            val began = System.nanoTime()
            var worst = 0f; var pictures = 0
            while (!p.ended && System.nanoTime() - began < 6e9) {
                p.frame()?.let { pictures++; val at = red(it) / 4f / 30f; worst = maxOf(worst, abs(at - p.position)) }
                Thread.sleep(4)
            }
            val took = (System.nanoTime() - began) / 1e9
            println("video: $pictures pictures in $took s, furthest from its time $worst s")
            assertTrue(p.ended); assertTrue(took in 1.7..3.2, "took $took"); assertTrue(pictures > 40, "$pictures pictures"); assertTrue(worst < 0.12f, "off by $worst")
            p.seek(1f); p.play()
            var after: androidx.compose.ui.graphics.ImageBitmap? = null
            val t1 = System.nanoTime(); while (after == null && System.nanoTime() - t1 < 5e9) { after = p.frame(); Thread.sleep(4) }
            assertTrue(abs(red(assertNotNull(after)) / 4f / 30f - 1f) < 0.12f, "after a jump")
        } finally { p.close() }
    }

    private class Run(val scene: ImageComposeScene, val out: File) {
        var t = 0L
        /** Real time: a video doesn't wait for a test's clock. */
        fun live(ms: Int) { val end = System.nanoTime() + ms * 1_000_000L; while (System.nanoTime() < end) { scene.render(t * 1_000_000L).close(); t += 16; Thread.sleep(8) } }
        fun shot(name: String) = scene.render(t * 1_000_000L).also { File(out, "$name.png").writeBytes(it.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
        fun tap(p: Offset) {
            scene.sendPointerEvent(PointerEventType.Press, p, timeMillis = t, type = PointerType.Touch); live(40)
            scene.sendPointerEvent(PointerEventType.Release, p, timeMillis = t, type = PointerType.Touch); live(60)
        }
    }

    private fun with(w: Int, h: Int, content: @Composable () -> Unit, act: Run.() -> Unit) {
        I18n.language = AppLanguage.RU
        val scene = ImageComposeScene(w, h, Density(1f)) { MaketTheme(mode = ThemeMode.LIGHT, expressive = false) { Surface(Modifier.fillMaxSize()) { content() } } }
        try { Run(scene, out).act() } finally { scene.close(); I18n.language = AppLanguage.EN }
    }

    private fun doc(clip: VideoClip): Document {
        val info = runBlocking { videoInfo(VideoStore.path(file)) }!!
        return Document(
            "v", "Video",
            listOf(Page("p", "P", nodes = listOf(
                Node("f", NodeType.FRAME, "Screen", w = 390f, h = 700f, fills = listOf(Fill(0xFFF3EDF7))),
                Node("v", NodeType.IMAGE, "Clip", parentId = "f", x = 20f, y = 60f, w = 350f, h = 200f, cornerRadius = 28f, imageId = "i", video = clip),
                Node("g", NodeType.RECT, "Glass", parentId = "f", x = 230f, y = 200f, w = 120f, h = 100f, cornerRadius = 40f, fills = listOf(Fill(0x14FFFFFF)), effects = listOf(Effect(EffectType.GLASS, blur = 3f))),
                Node("t", NodeType.IMAGE, "Turned", parentId = "f", x = 40f, y = 340f, w = 300f, h = 170f, cornerRadius = 20f, imageId = "i", video = clip, tiltX = 20f, tiltY = -25f, depth = 14f),
                Node("b", NodeType.RECT, "Button", parentId = "f", x = 95f, y = 580f, w = 200f, h = 56f, cornerRadius = 28f, fills = listOf(Fill(0xFF6750A4)), interactions = listOf(Reaction(action = ProtoAction.VIDEO_TOGGLE, target = "v"))),
            ))),
            images = mapOf("i" to Base64.Default.encode(info.poster)),
        )
    }

    private val clip get() = VideoClip(file, 2f, 640, 360, sound = true)

    @Test
    fun playsOnTheScreen() {
        val st = EditorState(doc(clip))
        with(430, 900, { PlayScreen(remember { st }) {} }) {
            live(1500)
            val s = assertNotNull(VideoStage.playing)
            assertTrue(s.isPlaying("v"), "starts with the screen")
            assertNotNull(s.picture("v"))
            shot("video_play")
            live(1500); assertTrue(s.isPlaying("v"), "goes round")
        }
    }

    @Test
    fun obeysItsSettings() {
        val st = EditorState(doc(clip.copy(start = VideoStart.ACTION, end = VideoEnd.STOP, tap = false)))
        with(430, 900, { PlayScreen(remember { st }) {} }) {
            live(800)
            val s = assertNotNull(VideoStage.playing)
            assertTrue(!s.isPlaying("v"), "waits for its interaction")
            s.act(ProtoAction.VIDEO_TOGGLE, "v"); live(500); assertTrue(s.isPlaying("v"))
            live(2600); assertTrue(!s.isPlaying("v"), "stops at the end"); assertTrue(s.position("v")!! > 1.8f, "on the last picture")
        }
        val off = EditorState(doc(clip.copy(on = false)))
        with(430, 900, { PlayScreen(remember { off }) {} }) { live(500); assertTrue(VideoStage.playing?.isOpen("v") != true, "switched off: a plain picture") }
    }

    @Test
    fun panelLooks() = with(1440, 1000, { EditorScreen(doc(clip.copy(start = VideoStart.DELAY, muted = false)), AppSettings(showHints = false), {}, {}, {}, initialSelection = setOf("v")) }) { live(900); shot("video_panel") }

    /** Started on the canvas, a video goes on whatever is picked, beside another one, on the faces of a solid too. */
    @Test
    fun goesOnWhileYouWork() {
        lateinit var st: EditorState
        with(1440, 1000, { EditorScreen(doc(clip), AppSettings(showHints = false), {}, {}, {}, initialSelection = setOf("v"), onState = { st = it }) }) {
            live(500); st.previewVideo("v"); live(900)
            val s = assertNotNull(st.videos); assertTrue(s.isPlaying("v"))
            st.selection = emptySet(); st.dockOpen = false; live(400); assertTrue(s.isPlaying("v"), "nothing picked")
            st.previewVideo("t"); live(700); assertTrue(s.isPlaying("v") && s.isPlaying("t"), "both")
            st.selection = setOf("b"); live(300); st.updateSelected { it.copy(cornerRadius = 4f) }; live(300); assertTrue(s.isPlaying("v") && s.isPlaying("t"), "while other layers change")
            shot("video_two")
            live(1500); assertTrue(s.isPlaying("v"), "goes round")
            st.previewVideo("v"); live(200); assertTrue(!s.isPlaying("v") && s.isPlaying("t"), "stopped by hand")
        }
    }

    @Test
    fun travelsInsideItsDesign() = runBlocking {
        val packed = VideoStore.packed(doc(clip))
        assertEquals(setOf(file), packed.videos.keys)
        val f = File(VideoStore.path(file)); val was = f.readBytes(); f.delete()
        val back = VideoStore.unpacked(packed)
        assertTrue(back.videos.isEmpty()); assertTrue(f.readBytes().contentEquals(was))
    }
}
