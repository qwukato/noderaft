// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.nio.ByteOrder

actual suspend fun pickSound(to: (extension: String) -> String): PickedVideo? = pickTo(listOf("audio/*", "application/ogg"), "sound", "mp3", to)

actual fun readSound(path: String, from: Float, take: (piece: ShortArray, size: Int) -> Boolean): Boolean {
    val x = MediaExtractor(); var c: MediaCodec? = null
    return try {
        x.setDataSource(path)
        val t = (0 until x.trackCount).firstOrNull { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return false
        x.selectTrack(t)
        val f = x.getTrackFormat(t)
        x.seekTo((from * 1_000_000f).toLong().coerceAtLeast(0L), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val d = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!).also { c = it }
        d.configure(f, null, null, 0); d.start()
        val about = MediaCodec.BufferInfo(); var sent = false; var some = false; var idle = 0
        var rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); var ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT); var float = false
        var out = ShortArray(0)
        // Another rate is brought to ours by drawing a line between two samples: where we are between them, and the last of the piece before
        var at = 0.0; var pl = 0f; var pr = 0f
        while (true) {
            if (!sent) { val i = d.dequeueInputBuffer(5_000); if (i >= 0) { val n = x.readSampleData(d.getInputBuffer(i)!!, 0); if (n < 0) { d.queueInputBuffer(i, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM); sent = true } else { d.queueInputBuffer(i, 0, n, x.sampleTime, 0); x.advance() } } }
            val o = d.dequeueOutputBuffer(about, 5_000)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val g = d.outputFormat; rate = g.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = g.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                float = g.containsKey(MediaFormat.KEY_PCM_ENCODING) && g.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
            } else if (o >= 0) {
                idle = 0
                var go = true
                if (about.size > 0) {
                    val b = d.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder()); b.position(about.offset); b.limit(about.offset + about.size)
                    val frames = about.size / ch / (if (float) 4 else 2)
                    val fb = if (float) b.asFloatBuffer() else null; val sb = if (float) null else b.asShortBuffer()
                    fun v(i: Int, c0: Int): Float { val k = i * ch + minOf(c0, ch - 1); return if (fb != null) fb.get(k) * 32767f else sb!!.get(k).toFloat() }
                    val skip = if (some) 0 else (((from * 1_000_000.0 - about.presentationTimeUs) / 1_000_000.0) * rate).toInt().coerceAtLeast(0)
                    if (skip < frames) {
                        val step = rate / SOUND_RATE.toDouble(); val most = ((frames - skip) / step).toInt() + 2
                        if (out.size < most * 2) out = ShortArray(most * 2)
                        var n = 0
                        if (!some) { pl = v(skip, 0); pr = v(skip, 1); at = 0.0 }
                        // (place −1 is the last sample of the piece before)
                        while (true) {
                            val i = kotlin.math.floor(at).toInt(); if (i >= frames - skip - 1) break
                            val k = (at - i).toFloat()
                            val l0 = if (i < 0) pl else v(skip + i, 0); val r0 = if (i < 0) pr else v(skip + i, 1)
                            out[n++] = (l0 + (v(skip + i + 1, 0) - l0) * k).toInt().coerceIn(-32768, 32767).toShort(); out[n++] = (r0 + (v(skip + i + 1, 1) - r0) * k).toInt().coerceIn(-32768, 32767).toShort()
                            at += step
                        }
                        at -= (frames - skip).toDouble(); pl = v(frames - 1, 0); pr = v(frames - 1, 1)
                        some = true
                        if (n > 0) go = take(out, n)
                    }
                }
                d.releaseOutputBuffer(o, false)
                if (!go || about.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            } else if (++idle > 1000) break
        }
        some
    } catch (e: Throwable) { android.util.Log.w("noderaft", "sound", e); false } finally { runCatching { c?.release() }; runCatching { x.release() } }
}

actual fun openSound(fill: (ShortArray) -> Unit): SoundLine? = runCatching { AndroidLine(fill) }.getOrNull()

private class AndroidLine(private val fill: (ShortArray) -> Unit) : SoundLine {
    private val track = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        .setAudioFormat(AudioFormat.Builder().setSampleRate(SOUND_RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
        .setTransferMode(AudioTrack.MODE_STREAM)
        .setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(SOUND_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT), SOUND_RATE * 4 / 12)).build()
    @Volatile private var closed = false
    override val heard: Float get() = if (closed) 0f else runCatching { (track.playbackHeadPosition.toLong() and 0xFFFFFFFFL) * 1000f / SOUND_RATE }.getOrDefault(0f)

    init {
        track.play()
        Thread({
            val p = ShortArray(960 * 2)
            try { while (!closed) { fill(p); if (track.write(p, 0, p.size) < 0) break } } catch (_: Throwable) {} finally { runCatching { track.release() } }
        }, "noderaft-sound").apply { isDaemon = true; start() }
    }

    override fun close() { closed = true; runCatching { track.pause(); track.flush() } }
}
