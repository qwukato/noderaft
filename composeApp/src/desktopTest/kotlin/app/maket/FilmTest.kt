// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import app.maket.data.VideoStore
import app.maket.editor.FilmKind
import app.maket.editor.FilmWish
import app.maket.editor.SoundMix
import app.maket.editor.SoundPart
import app.maket.editor.faster
import app.maket.editor.filmSound
import app.maket.editor.hasSound
import app.maket.editor.lasts
import app.maket.editor.makeFilm
import app.maket.editor.moments
import app.maket.editor.secondAt
import app.maket.editor.size
import app.maket.model.*
import app.maket.platform.openStills
import app.maket.platform.readSound
import app.maket.platform.videoInfo
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** A timeline saved as a film, a GIF and a picture; its sounds. */
class FilmTest {
    private val out = File("build/films").apply { mkdirs() }
    private fun k(t: Float, vararg v: Float) = Key(t, Val(v.toList()), Ease(ProtoEasing.LINEAR))

    private fun page(line: Timeline = Timeline(1000f), video: VideoClip? = null) = listOf(
        Node("f", NodeType.FRAME, "f", null, 50f, 70f, 200f, 100f, fills = listOf(Fill(0xFFFFFFFF)), timeline = line),
        Node("r", NodeType.RECT, "r", "f", 50f, 100f, 40f, 40f, fills = listOf(Fill(0xFFFF0000)), motion = NodeMotion(listOf(Track("move", listOf(k(0f, 0f, 0f), k(1000f, 160f, 0f)))))),
    ) + listOfNotNull(video?.let { Node("v", NodeType.IMAGE, "v", "f", 50f, 70f, 40f, 22f, imageId = "p", video = it) })

    private fun doc(l: List<Node>) = Document("d", "d", listOf(Page("p", "p", l)), updatedAt = 1L, createdAt = 1L)
    private fun red(b: ImageBitmap): Float? { val p = IntArray(b.width * b.height); b.readPixels(p, 0, 0, b.width, b.height); var n = 0; var s = 0L; for (i in p.indices) { val c = p[i]; if ((c shr 16 and 255) > 180 && (c shr 8 and 255) < 90 && (c and 255) < 90) { n++; s += i % b.width } }; return if (n < 20) null else s.toFloat() / n }

    /** A beep of 100 ms at [at] ms of a second of silence. */
    private fun beep(name: String, at: Int): String {
        val f = File(VideoStore.path(name)).apply { parentFile.mkdirs() }
        val n = 44100; val data = ByteArray(n * 2)
        for (i in n * at / 1000 until n * (at + 100) / 1000) { val v = (sin(i * 2 * PI * 880 / 44100) * 20000).toInt(); data[i * 2] = v.toByte(); data[i * 2 + 1] = (v shr 8).toByte() }
        javax.sound.sampled.AudioSystem.write(javax.sound.sampled.AudioInputStream(data.inputStream(), javax.sound.sampled.AudioFormat(44100f, 16, 1, true, false), n.toLong()), javax.sound.sampled.AudioFileFormat.Type.WAVE, f)
        return name
    }

    /** Where it is loud, ms. */
    private fun loud(s: ShortArray, size: Int = s.size): Pair<Float, Float>? { var a = -1; var b = -1; for (i in 0 until size / 2) if (abs(s[i * 2].toInt()) > 3000) { if (a < 0) a = i; b = i }; return if (a < 0) null else a / 48f to b / 48f }

    @Test
    fun aFilmShowsWhatTheTimelineShows() = runBlocking {
        val l = page(Timeline(1000f, sounds = listOf(SoundClip("s", beep("filmbeep1.wav", 300), "beep", 1000f, at = 200f))))
        val wish = FilmWish(FilmKind.MP4, short = 200, fps = 30)
        assertEquals(400 to 200, wish.size(200f, 100f)); assertEquals(31, wish.moments(l[0].timeline!!).size)
        assertTrue(hasSound(l, "f"))
        val path = File(out, "a.mp4").absolutePath; var told = 0
        assertTrue(makeFilm(wish, doc(l), l, "f", path, Color.White, filmSound(wish, l, "f")) { told = it.done })
        assertEquals(31, told)
        val info = assertNotNull(videoInfo(path)); assertEquals(400, info.width); assertEquals(200, info.height); assertTrue(info.sound); assertEquals(1.03f, info.length, 0.08f)
        val s = assertNotNull(openStills(path, 400, 200))
        // (the square's middle goes from 40 to 360 of 400)
        for ((t, x) in listOf(0f to 40f, 0.5f to 200f, 1f to 360f, 0.2f to 104f)) assertEquals(x, assertNotNull(red(assertNotNull(s.at(t + 0.001f)))), 3f, "at $t")
        s.close()
        val pcm = ShortArray(48000 * 4); var n = 0
        assertTrue(readSound(path, 0f) { p, size -> val m = minOf(size, pcm.size - n); p.copyInto(pcm, n, 0, m); n += m; true })
        val (a, b) = assertNotNull(loud(pcm, n)); assertEquals(500f, a, 35f); assertEquals(600f, b, 35f)
    }

    @Test
    fun roundsThereAndBack() = runBlocking {
        val line = Timeline(500f, MotionLoop.PINGPONG, sounds = listOf(SoundClip("s", beep("filmbeep2.wav", 100), "beep", 1000f)))
        val l = page(line); val wish = FilmWish(FilmKind.MP4, short = 100, fps = 24, rounds = 2)
        assertEquals(2000f, wish.lasts(line)); val m = wish.moments(line); assertEquals(48, m.size); assertEquals(m[4], m[20], 0.1f); assertEquals(m[3], m[27], 0.1f)
        val s = assertNotNull(filmSound(wish, l, "f"))
        // Heard once on each way there, never on the way back
        fun at(ms: Int) = (ms * 48 until (ms + 60) * 48).maxOf { abs(s[it * 2].toInt()) }
        assertTrue(at(120) > 8000); assertTrue(at(1120) > 8000); assertTrue(at(620) < 100); assertTrue(at(1620) < 100)
        Unit
    }

    @Test
    fun aGifAndAPicture() = runBlocking {
        val l = page(); val g = File(out, "a.gif").absolutePath
        assertTrue(makeFilm(FilmWish(FilmKind.GIF, short = 100, fps = 25), doc(l), l, "f", g, Color.White) {})
        val c = org.jetbrains.skia.Codec.makeFromData(org.jetbrains.skia.Data.makeFromBytes(File(g).readBytes()))
        assertEquals(200, c.width); assertEquals(26, c.frameCount); assertTrue(c.framesInfo.dropLast(1).all { it.duration == 40 }, c.framesInfo.map { it.duration }.toString())
        val p = File(out, "a.png").absolutePath
        assertTrue(makeFilm(FilmWish(FilmKind.PNG, short = 100), doc(l), l, "f", p, Color.White, at = 500f) {})
        assertEquals(100f, assertNotNull(red(assertNotNull(app.maket.platform.decodeImage(File(p).readBytes())))), 1.5f)
    }

    /** A video inside goes on in the film: dark at its start, red at its end. */
    @Test
    fun aVideoInTheFilm() = runBlocking {
        val v = VideoClip(PlayVideoTest.file, 2f, 640, 360, sound = true, muted = false)
        assertEquals(0.5f, v.secondAt(2500f), 0.01f); assertEquals(0f, v.copy(start = VideoStart.TAP).secondAt(900f)); assertEquals(1f, v.copy(start = VideoStart.DELAY, delay = 500).secondAt(1500f), 0.01f)
        val l = page(Timeline(1900f), v); val path = File(out, "v.mp4").absolutePath; val wish = FilmWish(FilmKind.MP4, short = 400, fps = 30)
        assertTrue(makeFilm(wish, doc(l), l, "f", path, Color.White, filmSound(wish, l, "f")) {})
        val s = assertNotNull(openStills(path, 800, 400))
        fun r(t: Float): Int { val p = IntArray(1); s.at(t)!!.readPixels(p, 80, 44, 1, 1); return p[0] shr 16 and 255 }
        val (a, b, c) = Triple(r(0.05f), r(0.8f), r(1.8f)); s.close()
        assertTrue(a < 60 && b in 60..150 && c > 170, "$a $b $c")
    }

    @Test
    fun theMix() {
        val one = ShortArray(3840) { 10000 }
        val p = SoundPart(0f, one, 1f, 0f, 0f, rounds = true, loops = false)
        val m = SoundMix(listOf(p, SoundPart(10f, one, 0.5f, 0f, 0f, rounds = true, loops = false)), 100f, 100f)
        val a = ShortArray(3840); m.fill(a, 0); assertEquals(10000, a[800].toInt()); assertEquals(15000, a[1800].toInt())
        val b = ShortArray(3840); m.fill(b, 4800); assertTrue(a.contentEquals(b)); val c = ShortArray(960); m.fill(c, 2600); assertTrue(c.all { it.toInt() == 0 })
        // In half the time, and as high as it was
        val t = ShortArray(48000 * 2) { (sin(it / 2 * 2 * PI * 440 / 48000) * 12000).toInt().toShort() }
        val f = faster(t, 2f); assertEquals(24000f, f.size / 2f, 2500f)
        fun crossings(s: ShortArray, a: Int, b: Int) = (a until b).count { s[it * 2] < 0 && s[it * 2 + 2] >= 0 }
        assertEquals(crossings(t, 6000, 18000).toFloat(), crossings(f, 6000, 18000).toFloat(), 4f)
    }
}
