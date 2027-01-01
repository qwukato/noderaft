// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacv.FFmpegFrameFilter
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.Frame
import java.io.File
import java.nio.ByteBuffer
import java.nio.ShortBuffer
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.roundToInt

actual fun fileSize(path: String): Long = File(path).length()

private val VIDEOS = listOf(".mp4", ".mov", ".m4v", ".webm", ".mkv", ".avi", ".3gp", ".gif", ".mpg", ".mpeg", ".wmv")

actual suspend fun pickVideo(to: (extension: String) -> String): PickedVideo? = withContext(Dispatchers.IO) {
    val f = chooseFiles(app.maket.ui.tr("Choose a video", "Выберите видео"), VIDEOS, several = false).firstOrNull() ?: return@withContext null
    runCatching {
        val out = File(to(f.extension))
        out.parentFile?.mkdirs()
        f.copyTo(out, overwrite = true)
        PickedVideo(out.absolutePath, f.nameWithoutExtension)
    }.getOrNull()
}

internal fun grabber(path: String): FFmpegFrameGrabber {
    avutil.av_log_set_level(avutil.AV_LOG_ERROR)
    return FFmpegFrameGrabber(path).apply {
        pixelFormat = avutil.AV_PIX_FMT_BGRA
        setVideoOption("threads", Runtime.getRuntime().availableProcessors().coerceIn(1, 4).toString())
    }
}

/** Quarter turns clockwise the picture needs (a phone held upright films lying down). */
internal fun FFmpegFrameGrabber.quarters(): Int = ((-displayRotation / 90.0).roundToInt() % 4 + 4) % 4

actual suspend fun videoInfo(path: String): VideoInfo? = withContext(Dispatchers.IO) {
    val g = grabber(path)
    try {
        g.start()
        val q = g.quarters()
        val f = g.grabImage() ?: return@withContext null
        val b = f.pixels(q)
        val poster = org.jetbrains.skia.Image.makeRaster(b.info(), b.bytes, b.w * 4)
        val k = minOf(1f, 1600f / maxOf(b.w, b.h))
        val small = org.jetbrains.skia.Surface.makeRasterN32Premul((b.w * k).toInt().coerceAtLeast(1), (b.h * k).toInt().coerceAtLeast(1))
        small.canvas.drawImageRect(poster, org.jetbrains.skia.Rect.makeWH(b.w.toFloat(), b.h.toFloat()), org.jetbrains.skia.Rect.makeWH(small.width.toFloat(), small.height.toFloat()), org.jetbrains.skia.SamplingMode.MITCHELL, null, true)
        val jpeg = small.makeImageSnapshot().encodeToData(org.jetbrains.skia.EncodedImageFormat.JPEG, 90)?.bytes ?: return@withContext null
        VideoInfo(g.lengthInTime / 1_000_000f, b.w, b.h, g.audioChannels > 0, jpeg)
    } catch (e: Throwable) { println("video: $e"); null } finally { runCatching { g.release() } }
}

internal class Pixels(val w: Int, val h: Int, val bytes: ByteArray) {
    fun info() = org.jetbrains.skia.ImageInfo(w, h, org.jetbrains.skia.ColorType.BGRA_8888, org.jetbrains.skia.ColorAlphaType.OPAQUE)
}

/** The frame's pixels, row by row without gaps, turned by [quarters]. */
internal fun Frame.pixels(quarters: Int): Pixels {
    val w = imageWidth; val h = imageHeight
    val src = (image[0] as ByteBuffer).duplicate()
    val out = ByteArray(w * h * 4)
    for (y in 0 until h) { src.position(y * imageStride); src.get(out, y * w * 4, w * 4) }
    if (quarters == 0) return Pixels(w, h, out)
    val a = IntArray(w * h).also { ByteBuffer.wrap(out).asIntBuffer().get(it) }
    val tw = if (quarters % 2 == 1) h else w; val th = if (quarters % 2 == 1) w else h
    val b = IntArray(a.size)
    for (y in 0 until h) for (x in 0 until w) {
        val i = when (quarters) { 1 -> x * tw + (h - 1 - y); 2 -> (h - 1 - y) * tw + (w - 1 - x); else -> (w - 1 - x) * tw + y }
        b[i] = a[y * w + x]
    }
    ByteBuffer.wrap(out).asIntBuffer().put(b)
    return Pixels(tw, th, out)
}

actual fun openVideo(path: String, width: Int, height: Int): VideoPlayer? = runCatching { DesktopVideo(path, width, height) }.getOrNull()

/**
 * FFmpeg decodes on a thread of its own, a few pictures ahead, already at the size they are shown at; [frame] hands out the
 * one whose time has come. With sound on, the sound card's clock is the time; else the computer's.
 */
private class DesktopVideo(path: String, private val width: Int, private val height: Int) : VideoPlayer {
    private class Shot(val pixels: Pixels, val time: Float, val turn: Int)

    private val lock = ReentrantLock()
    private val changed = lock.newCondition()
    private val ahead = ArrayDeque<Shot>()
    private var closed = false
    private var playing = false
    private var looping = false
    private var speed = 1f
    private var volume = 0f
    /** A jump to be made by the decoding thread; pictures of an earlier [turn] are thrown away. */
    private var jump = -1f
    private var turn = 0
    private var atEnd = false

    /** The clock: [base] seconds at [since] (nanoseconds); it runs while playing. */
    private var base = 0f
    private var since = 0L
    /** After a jump the clock waits for the first picture. */
    private var waiting = true
    private val sound = Sound()
    private val given = ArrayDeque<org.jetbrains.skia.Bitmap>()

    private fun now(): Float = if (!playing || waiting) base else base + (System.nanoTime() - since) / 1e9f * speed
    private fun setClock(t: Float) { base = t; since = System.nanoTime() }

    private val thread = Thread({ decode(path) }, "noderaft-video").apply { isDaemon = true; start() }

    override val position: Float get() = lock.withLock { now() }
    override val ended: Boolean get() = lock.withLock { atEnd && ahead.isEmpty() && !looping }

    override fun frame(): ImageBitmap? {
        val shot = lock.withLock {
            var s: Shot? = null
            while (true) {
                val f = ahead.firstOrNull() ?: break
                if (waiting) { s = ahead.removeFirst(); setClock(f.time); waiting = false; break }
                if (!playing || f.time > now() + 0.004f) break
                s = ahead.removeFirst()
            }
            if (s != null) changed.signalAll()
            s
        } ?: return null
        val b = org.jetbrains.skia.Bitmap()
        b.allocPixels(shot.pixels.info())
        b.installPixels(shot.pixels.bytes)
        b.setImmutable()
        given.addLast(b)
        // (the ones on screen a moment ago may still be drawn)
        while (given.size > 4) given.removeFirst().close()
        return b.asComposeImageBitmap()
    }

    override fun play() = lock.withLock { if (!playing) { since = System.nanoTime(); playing = true; atEnd = atEnd && ahead.isEmpty() && jump < 0f; changed.signalAll() } }
    override fun pause() = lock.withLock { base = now(); playing = false; sound.pause(); changed.signalAll() }
    override fun seek(seconds: Float) = lock.withLock { jump = seconds.coerceAtLeast(0f); turn++; ahead.clear(); base = jump; waiting = true; atEnd = false; sound.flush(); changed.signalAll() }
    override fun loop(on: Boolean) = lock.withLock { looping = on; changed.signalAll() }
    override fun volume(v: Float) = lock.withLock { volume = v; sound.volume(v); changed.signalAll() }
    override fun speed(v: Float) = lock.withLock { setClock(now()); speed = v; changed.signalAll() }
    override fun close() { lock.withLock { closed = true; ahead.clear(); changed.signalAll() } }

    private fun decode(path: String) {
        val g = grabber(path)
        var tempo: FFmpegFrameFilter? = null
        var tempoFor = 1f
        try {
            g.start()
            val q = g.quarters()
            // (asked for upright, decoded as filmed)
            val w = if (q % 2 == 1) height else width; val h = if (q % 2 == 1) width else height
            g.setImageScalingFlags(org.bytedeco.ffmpeg.global.swscale.SWS_FAST_BILINEAR)
            g.imageWidth = w; g.imageHeight = h
            val step = 1f / g.videoFrameRate.toFloat().coerceIn(1f, 240f)
            var mine = 0
            var last = 0f
            var skipped = 0
            while (true) {
                var hear = false; var pace = 1f; var to = -1f
                lock.withLock {
                    while (!closed && jump < 0f && (ahead.size >= 4 || atEnd)) changed.await()
                    if (closed) return
                    if (jump >= 0f) { to = jump; jump = -1f; mine = turn }
                    hear = playing && volume > 0f && g.audioChannels > 0
                    pace = speed
                }
                if (to >= 0f) g.setTimestamp((to * 1_000_000f).toLong(), true)
                val f = g.grabFrame(hear, true, true, false, false)
                if (f == null) {
                    val again = lock.withLock { if (looping && turn == mine) true else { if (turn == mine) atEnd = true; false } }
                    if (again) {
                        // Round again: the clock goes back when the first picture is shown
                        lock.withLock { while (!closed && ahead.isNotEmpty() && turn == mine) changed.await(); if (closed) return; if (turn == mine) waiting = true }
                        g.setTimestamp(0L)
                    }
                    continue
                }
                if (f.image != null) {
                    val time = f.timestamp / 1_000_000f
                    // Late already: not worth showing, the next one is nearer
                    val late = lock.withLock { playing && !waiting && time + step < now() && ahead.isEmpty() && time - last < 0.5f }
                    last = time
                    if (late && skipped < 4) { skipped++; continue }
                    skipped = 0
                    val shot = Shot(f.pixels(q), time, mine)
                    lock.withLock { if (turn == mine) ahead.addLast(shot) }
                } else if (f.samples != null && hear) {
                    if (pace == 1f) sound.write(f)
                    else {
                        if (tempo == null || tempoFor != pace) {
                            tempo?.release()
                            tempo = FFmpegFrameFilter(null, "atempo=" + pace.coerceIn(0.5f, 4f), 0, 0, f.audioChannels).apply { sampleRate = f.sampleRate; sampleFormat = g.sampleFormat; start() }
                            tempoFor = pace
                        }
                        tempo.push(f)
                        while (true) sound.write(tempo.pullSamples() ?: break)
                    }
                    // The ear notices what the eye forgives: pictures follow the sound
                    val heard = f.timestamp / 1_000_000f - sound.behind() * pace
                    lock.withLock { if (playing && !waiting && turn == mine && kotlin.math.abs(heard - now()) > 0.06f) setClock(heard) }
                }
            }
        } catch (e: InterruptedException) {
        } catch (e: Throwable) {
            println("video: $e")
            lock.withLock { atEnd = true }
        } finally {
            runCatching { tempo?.release() }
            runCatching { g.release() }
            sound.close()
        }
    }

    /** The loudspeaker. Written to by the decoding thread; it holds a fifth of a second, which also keeps decoding in step. */
    private class Sound {
        private var line: javax.sound.sampled.SourceDataLine? = null
        private var rate = 0; private var channels = 0
        private var gain = 0f
        private var bytes = ByteArray(0)
        @Volatile private var broken = false

        fun volume(v: Float) { gain = v; if (v <= 0f) flush() }
        fun pause() { runCatching { line?.stop() } }
        fun flush() { runCatching { line?.stop(); line?.flush() } }
        fun close() { runCatching { line?.stop(); line?.close() }; line = null }
        /** Seconds written but not heard yet. */
        fun behind(): Float = line?.let { (it.bufferSize - it.available()) / (rate * channels * 2f) } ?: 0f

        fun write(f: Frame) {
            if (broken) return
            val s = f.samples?.firstOrNull() as? ShortBuffer ?: return
            if (line == null || rate != f.sampleRate || channels != f.audioChannels) {
                close()
                rate = f.sampleRate; channels = f.audioChannels
                val format = javax.sound.sampled.AudioFormat(rate.toFloat(), 16, channels, true, false)
                line = runCatching { javax.sound.sampled.AudioSystem.getSourceDataLine(format).apply { open(format, rate * channels * 2 / 5) } }.getOrElse { broken = true; return }
            }
            val n = s.remaining()
            if (bytes.size < n * 2) bytes = ByteArray(n * 2)
            val k = gain
            for (i in 0 until n) { val v = (s.get(s.position() + i) * k).toInt().coerceIn(-32768, 32767); bytes[i * 2] = v.toByte(); bytes[i * 2 + 1] = (v shr 8).toByte() }
            line?.let { l -> if (!l.isRunning) l.start(); l.write(bytes, 0, n * 2) }
        }
    }
}
