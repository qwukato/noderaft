// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.FFmpegFrameRecorder
import org.bytedeco.javacv.Frame
import java.io.File
import java.nio.ByteBuffer
import java.nio.ShortBuffer

actual val canFilm: Boolean get() = true

/** What H.264 can hold (level 5.2): so many pixels, and no side longer than this. */
private const val FILM_PIXELS = 9_000_000f
private const val FILM_SIDE = 4096f

actual fun filmSize(width: Int, height: Int, fps: Int): Pair<Int, Int> {
    val k = minOf(1f, FILM_SIDE / maxOf(width, height), kotlin.math.sqrt(FILM_PIXELS / (width.toFloat() * height)))
    return ((width * k).toInt() / 2 * 2).coerceAtLeast(16) to ((height * k).toInt() / 2 * 2).coerceAtLeast(16)
}

actual fun openFilm(path: String, width: Int, height: Int, fps: Int, bits: Int, sound: ShortArray?): FilmWriter? =
    runCatching { DesktopFilm(File(path), width, height, fps, bits, sound) }.onFailure { println("film: $it") }.getOrNull()

private class DesktopFilm(private val file: File, private val w: Int, private val h: Int, private val fps: Int, bits: Int, private val sound: ShortArray?) : FilmWriter {
    private val out = FFmpegFrameRecorder(file, w, h, if (sound != null) 2 else 0)
    private val yuv = Yuv(w, h)
    private val frame = Frame(w, h * 3 / 2, Frame.DEPTH_UBYTE, 1, w)
    private var n = 0
    private var heard = 0

    init {
        avutil.av_log_set_level(avutil.AV_LOG_ERROR)
        file.parentFile?.mkdirs()
        out.format = "mp4"
        out.videoCodec = avcodec.AV_CODEC_ID_H264; out.videoCodecName = "libx264"
        out.pixelFormat = avutil.AV_PIX_FMT_YUV420P
        out.frameRate = fps.toDouble(); out.gopSize = fps * 2; out.videoBitrate = bits
        // x264, by quality and not by size: drawn things stay as sharp as they are
        for ((k, v) in listOf("crf" to "15", "preset" to "faster", "tune" to "animation", "profile" to "high")) out.setVideoOption(k, v)
        for ((k, v) in listOf("colorspace" to "bt709", "color_primaries" to "bt709", "color_trc" to "bt709", "color_range" to "tv")) out.setVideoOption(k, v)
        out.setOption("movflags", "+faststart")
        if (sound != null) { out.audioCodec = avcodec.AV_CODEC_ID_AAC; out.sampleRate = SOUND_RATE; out.audioBitrate = 192_000 }
        try { out.start() } catch (e: Throwable) { runCatching { out.release() }; file.delete(); throw e }
    }

    override fun add(pixels: IntArray): Boolean = try {
        yuv.take(pixels)
        val b = frame.image[0] as ByteBuffer
        b.clear(); b.put(yuv.y); b.put(yuv.u); b.put(yuv.v); b.position(0)
        // (the three planes lie one after another in it; it is as high as the picture)
        val shown = Frame(); shown.imageWidth = w; shown.imageHeight = h; shown.imageDepth = Frame.DEPTH_UBYTE; shown.imageChannels = 1; shown.imageStride = w; shown.image = arrayOf(b)
        out.timestamp = n * 1_000_000L / fps
        out.record(shown, avutil.AV_PIX_FMT_YUV420P)
        n++
        listen((n.toLong() * SOUND_RATE / fps).toInt())
        true
    } catch (e: Throwable) { println("film: $e"); false }

    /** The sound up to sample [to]. */
    private fun listen(to: Int) {
        val s = sound ?: return
        val end = (to * 2).coerceAtMost(s.size)
        while (heard < end) { val k = minOf(end - heard, 9600); out.recordSamples(SOUND_RATE, 2, ShortBuffer.wrap(s, heard, k)); heard += k }
    }

    override fun end(): Boolean = try { out.stop(); out.release(); n > 0 && file.length() > 0 } catch (e: Throwable) { println("film: $e"); drop(); false }
    override fun drop() { runCatching { out.release() }; file.delete() }
}

actual fun openStills(path: String, width: Int, height: Int): VideoStills? = runCatching { DesktopStills(path, width, height) }.getOrNull()

private class DesktopStills(path: String, width: Int, height: Int) : VideoStills {
    private val g: FFmpegFrameGrabber = grabber(path)
    private val turned: Int
    private val step: Float
    private var at = -1f
    private var ahead: Pair<Float, ImageBitmap>? = null
    private var now: ImageBitmap? = null

    init {
        g.start()
        turned = g.quarters()
        g.imageWidth = if (turned % 2 == 1) height else width; g.imageHeight = if (turned % 2 == 1) width else height
        step = 1f / g.videoFrameRate.toFloat().coerceIn(1f, 240f)
    }

    private fun read(): Pair<Float, ImageBitmap>? {
        val f = g.grabImage() ?: return null
        val t = f.timestamp / 1_000_000f; val p = f.pixels(turned)
        val b = org.jetbrains.skia.Bitmap(); b.allocPixels(p.info()); b.installPixels(p.bytes); b.setImmutable()
        return t to b.asComposeImageBitmap()
    }

    override fun at(seconds: Float): ImageBitmap? {
        if (seconds < at - step / 2 || seconds > at + 2f) { g.setTimestamp((seconds * 1_000_000f).toLong().coerceAtLeast(0L), true); ahead = null; now = null }
        at = seconds
        while (true) {
            val a = ahead ?: read() ?: break
            if (a.first > seconds + step * 0.1f && now != null) { ahead = a; break }
            now = a.second; ahead = null
            if (a.first > seconds - step * 0.9f) break
        }
        return now
    }

    override fun close() { runCatching { g.release() } }
}
