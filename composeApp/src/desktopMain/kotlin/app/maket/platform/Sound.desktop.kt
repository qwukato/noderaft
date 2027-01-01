// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.FrameGrabber
import java.io.File
import java.nio.ShortBuffer

private val SOUNDS = listOf(".mp3", ".m4a", ".aac", ".wav", ".ogg", ".oga", ".opus", ".flac", ".wma", ".aif", ".aiff", ".mp4", ".mov", ".webm", ".mkv")

actual suspend fun pickSound(to: (extension: String) -> String): PickedVideo? = withContext(Dispatchers.IO) {
    val f = chooseFiles(app.maket.ui.tr("Choose a sound", "Выберите звук"), SOUNDS, several = false).firstOrNull() ?: return@withContext null
    runCatching {
        val out = File(to(f.extension)); out.parentFile?.mkdirs(); f.copyTo(out, overwrite = true)
        PickedVideo(out.absolutePath, f.nameWithoutExtension)
    }.getOrNull()
}

actual fun readSound(path: String, from: Float, take: (piece: ShortArray, size: Int) -> Boolean): Boolean {
    avutil.av_log_set_level(avutil.AV_LOG_ERROR)
    val g = FFmpegFrameGrabber(path).apply { sampleMode = FrameGrabber.SampleMode.SHORT; sampleRate = SOUND_RATE; audioChannels = 2 }
    return try {
        g.start()
        if (!g.hasAudio()) return false
        // (a compressed sound is found only to a piece of it: what lies before the moment asked for is thrown away)
        if (from > 0.01f) g.setAudioTimestamp(((from - 0.1f).coerceAtLeast(0f) * 1_000_000f).toLong())
        var piece = ShortArray(0); var some = false
        while (true) {
            val f = g.grabSamples() ?: break
            val s = f.samples?.firstOrNull() as? ShortBuffer ?: continue
            val n = s.remaining(); if (n <= 0) continue
            if (piece.size < n) piece = ShortArray(n)
            s.duplicate().get(piece, 0, n)
            val skip = if (some) 0 else (((from - f.timestamp / 1_000_000f) * SOUND_RATE).toInt() * 2).coerceAtLeast(0)
            if (skip >= n) continue
            if (skip > 0) piece.copyInto(piece, 0, skip, n)
            some = true
            if (!take(piece, n - skip)) break
        }
        some
    } catch (e: Throwable) { println("sound: $e"); false } finally { runCatching { g.release() } }
}

actual fun openSound(fill: (ShortArray) -> Unit): SoundLine? = runCatching { DesktopLine(fill) }.onFailure { println("sound: $it") }.getOrNull()

private class DesktopLine(private val fill: (ShortArray) -> Unit) : SoundLine {
    private val line = javax.sound.sampled.AudioFormat(SOUND_RATE.toFloat(), 16, 2, true, false).let { f -> javax.sound.sampled.AudioSystem.getSourceDataLine(f).apply { open(f, SOUND_RATE * 4 / 10) } }
    @Volatile private var closed = false
    override val heard: Float get() = line.longFramePosition * 1000f / SOUND_RATE

    init {
        line.start()
        Thread({
            val p = ShortArray(960 * 2); val b = ByteArray(p.size * 2)
            try { while (!closed) { fill(p); for (i in p.indices) { b[i * 2] = p[i].toByte(); b[i * 2 + 1] = (p[i].toInt() shr 8).toByte() }; line.write(b, 0, b.size) } } catch (_: Throwable) {} finally { runCatching { line.stop(); line.flush(); line.close() } }
        }, "noderaft-sound").apply { isDaemon = true; start() }
    }

    override fun close() { closed = true; runCatching { line.stop(); line.flush() } }
}
