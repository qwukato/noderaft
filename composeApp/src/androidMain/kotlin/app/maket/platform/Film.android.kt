// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.nio.ByteBuffer

actual val canFilm: Boolean get() = true

private const val AVC = MediaFormat.MIMETYPE_VIDEO_AVC

/** What the phone's own H.264 encoders can take, the fastest first. */
private fun encoders(): List<MediaCodecInfo> = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { c -> c.isEncoder && c.supportedTypes.any { it.equals(AVC, true) } }
    .filter { c -> c.getCapabilitiesForType(AVC).colorFormats.any { it == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible } }
    .sortedBy { c -> if (c.name.startsWith("OMX.google") || c.name.startsWith("c2.android")) 1 else 0 }

/** The largest size not over [w] × [h], of the same shape, that [c] can make; null when it can't make any. */
private fun fitting(c: MediaCodecInfo, w: Int, h: Int, fps: Int): Pair<Int, Int>? {
    val v = c.getCapabilitiesForType(AVC).videoCapabilities ?: return null
    val aw = v.widthAlignment.coerceAtLeast(2); val ah = v.heightAlignment.coerceAtLeast(2)
    var k = 1f
    repeat(60) {
        val x = (w * k).toInt() / aw * aw; val y = (h * k).toInt() / ah * ah
        if (x < 16 || y < 16) return null
        if (runCatching { v.isSizeSupported(x, y) && (v.areSizeAndRateSupported(x, y, fps.toDouble()) || fps <= 30 || k < 0.72f) }.getOrDefault(false)) return x to y
        k *= 0.96f
    }
    return null
}

actual fun filmSize(width: Int, height: Int, fps: Int): Pair<Int, Int> =
    runCatching { encoders().mapNotNull { fitting(it, width, height, fps) }.maxByOrNull { it.first * it.second } }.getOrNull() ?: (width / 2 * 2 to height / 2 * 2)

actual fun openFilm(path: String, width: Int, height: Int, fps: Int, bits: Int, sound: ShortArray?): FilmWriter? {
    for (c in runCatching { encoders() }.getOrDefault(emptyList())) {
        if (fitting(c, width, height, fps) != width to height) continue
        runCatching { AndroidFilm(c, File(path), width, height, fps, bits, sound) }.onSuccess { return it }.onFailure { android.util.Log.w("noderaft", "film: ${c.name}", it) }
    }
    return null
}

private class Packet(val data: ByteArray, val at: Long, val flags: Int)

/** The phone's encoder, fed with pictures from memory: each stands exactly where it belongs in time, however long it took to draw. */
private class AndroidFilm(info: MediaCodecInfo, private val file: File, private val w: Int, private val h: Int, private val fps: Int, bits: Int, sound: ShortArray?) : FilmWriter {
    private val codec = MediaCodec.createByCodecName(info.name)
    private var muxer: MediaMuxer? = null
    private val yuv = Yuv(w, h)
    private val told = MediaCodec.BufferInfo()
    private var track = -1; private var voice = -1
    private var n = 0
    private var written = 0
    private var row = ByteArray(0)
    private var heardFormat: MediaFormat? = null
    private val heard = ArrayDeque<Packet>()

    init {
        try {
            val f = MediaFormat.createVideoFormat(AVC, w, h).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, bits.coerceAtMost(runCatching { info.getCapabilitiesForType(AVC).videoCapabilities.bitrateRange.upper }.getOrDefault(bits)))
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
                setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
                setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
                setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            }
            codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            file.parentFile?.mkdirs()
            muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            if (sound != null && sound.isNotEmpty()) aac(sound)
        } catch (e: Throwable) { drop(); throw e }
    }

    /** The whole sound at once: a minute of it is a moment's work. */
    private fun aac(s: ShortArray) {
        val f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SOUND_RATE, 2).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, 192_000); setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC); setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }
        val c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        try {
            c.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); c.start()
            val about = MediaCodec.BufferInfo(); var at = 0; var sent = false
            while (true) {
                if (!sent) { val i = c.dequeueInputBuffer(5_000); if (i >= 0) {
                    val b = c.getInputBuffer(i)!!; b.clear(); val k = minOf(s.size - at, b.remaining() / 2, 4096)
                    val time = at / 2L * 1_000_000L / SOUND_RATE
                    if (k <= 0) { c.queueInputBuffer(i, 0, 0, time, MediaCodec.BUFFER_FLAG_END_OF_STREAM); sent = true }
                    else { b.order(java.nio.ByteOrder.nativeOrder()).asShortBuffer().put(s, at, k); at += k; c.queueInputBuffer(i, 0, k * 2, time, 0) }
                } }
                val o = c.dequeueOutputBuffer(about, 5_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) heardFormat = c.outputFormat
                else if (o >= 0) {
                    if (about.size > 0 && about.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) heard += Packet(c.getOutputBuffer(o)!!.let { b -> b.position(about.offset); ByteArray(about.size).also { b.get(it) } }, about.presentationTimeUs, about.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv())
                    c.releaseOutputBuffer(o, false)
                    if (about.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } finally { runCatching { c.stop() }; c.release() }
    }

    override fun add(pixels: IntArray): Boolean = try {
        yuv.take(pixels)
        var i = codec.dequeueInputBuffer(10_000)
        var wait = 0
        while (i < 0) { drain(false); i = codec.dequeueInputBuffer(10_000); check(++wait < 800) { "the encoder is stuck" } }
        val img = checkNotNull(codec.getInputImage(i)) { "no picture to fill" }
        plane(img.planes[0], yuv.y, w, h); plane(img.planes[1], yuv.u, w / 2, h / 2); plane(img.planes[2], yuv.v, w / 2, h / 2)
        codec.queueInputBuffer(i, 0, w * h * 3 / 2, n * 1_000_000L / fps, 0)
        n++
        drain(false)
        true
    } catch (e: Throwable) { android.util.Log.w("noderaft", "film", e); false }

    private fun plane(p: android.media.Image.Plane, src: ByteArray, pw: Int, ph: Int) {
        val b = p.buffer; val rs = p.rowStride; val ps = p.pixelStride; val start = b.position()
        if (ps == 1) { for (y in 0 until ph) { b.position(start + y * rs); b.put(src, y * pw, pw) }; return }
        // Two planes in one, by turns: a row is read, this plane's bytes put into it, and the row written back
        val len = (pw - 1) * ps + 1
        if (row.size < len) row = ByteArray(len)
        for (y in 0 until ph) {
            b.position(start + y * rs); b.get(row, 0, len)
            var o = 0; var s = y * pw
            repeat(pw) { row[o] = src[s++]; o += ps }
            b.position(start + y * rs); b.put(row, 0, len)
        }
    }

    private fun drain(all: Boolean) {
        val m = muxer ?: return
        var idle = 0
        while (true) {
            val o = codec.dequeueOutputBuffer(told, if (all) 10_000 else 0)
            if (o == MediaCodec.INFO_TRY_AGAIN_LATER) { if (!all) return; check(++idle < 800) { "the encoder is stuck" } }
            else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { track = m.addTrack(codec.outputFormat); heardFormat?.let { voice = m.addTrack(it) }; m.start() }
            else if (o >= 0) {
                idle = 0
                if (told.size > 0 && told.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && track >= 0) {
                    speak(told.presentationTimeUs)
                    val b = codec.getOutputBuffer(o)!!; b.position(told.offset); b.limit(told.offset + told.size)
                    m.writeSampleData(track, b, told); written++
                }
                codec.releaseOutputBuffer(o, false)
                if (told.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            }
        }
    }

    /** The sound goes into the file beside the pictures of its time. */
    private fun speak(to: Long) {
        if (voice < 0) return
        val about = MediaCodec.BufferInfo()
        while (heard.isNotEmpty() && heard.first().at <= to) { val p = heard.removeFirst(); about.set(0, p.data.size, p.at, p.flags); muxer!!.writeSampleData(voice, ByteBuffer.wrap(p.data), about) }
    }

    override fun end(): Boolean = try {
        var i = codec.dequeueInputBuffer(10_000); var wait = 0
        while (i < 0) { drain(false); i = codec.dequeueInputBuffer(10_000); check(++wait < 800) { "the encoder is stuck" } }
        codec.queueInputBuffer(i, 0, 0, n * 1_000_000L / fps, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        drain(true); speak(Long.MAX_VALUE)
        runCatching { codec.stop() }; codec.release()
        muxer!!.stop(); muxer!!.release(); muxer = null
        written > 0
    } catch (e: Throwable) { android.util.Log.w("noderaft", "film", e); drop(); false }

    override fun drop() { runCatching { codec.release() }; runCatching { muxer?.release() }; muxer = null; file.delete() }
}

/** From Android 12 the graphics chip draws (blurs and shaders need it), as on the screen; before that, the processor. */
actual class PicturePress actual constructor(private val width: Int, private val height: Int) {
    private val chip = if (Build.VERSION.SDK_INT >= 31) runCatching { Chip(width, height) }.getOrNull() else null
    private val plain by lazy(LazyThreadSafetyMode.NONE) { ImageBitmap(width, height) }

    actual fun draw(f: (androidx.compose.ui.graphics.Canvas) -> Unit): ImageBitmap {
        if (chip != null && Build.VERSION.SDK_INT >= 31) chip.draw(f)?.let { return it }
        plain.asAndroidBitmap().eraseColor(0)
        f(androidx.compose.ui.graphics.Canvas(plain))
        return plain
    }

    actual fun close() { if (chip != null && Build.VERSION.SDK_INT >= 31) chip.close() }

    @RequiresApi(31)
    private class Chip(private val w: Int, private val h: Int) {
        private val reader = android.media.ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 2, android.hardware.HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or android.hardware.HardwareBuffer.USAGE_GPU_COLOR_OUTPUT)
        private val node = android.graphics.RenderNode("film").apply { setPosition(0, 0, w, h) }
        private val renderer = android.graphics.HardwareRenderer().apply { isOpaque = false; setContentRoot(node); setSurface(reader.surface) }

        fun draw(f: (androidx.compose.ui.graphics.Canvas) -> Unit): ImageBitmap? {
            val rc = node.beginRecording()
            try { f(androidx.compose.ui.graphics.Canvas(rc)) } finally { node.endRecording() }
            renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
            val image = reader.acquireLatestImage() ?: return null
            try {
                val hb = image.hardwareBuffer ?: return null
                try { return Bitmap.wrapHardwareBuffer(hb, android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB))?.copy(Bitmap.Config.ARGB_8888, false)?.asImageBitmap() } finally { hb.close() }
            } finally { image.close() }
        }

        fun close() { runCatching { renderer.destroy() }; runCatching { reader.close() }; runCatching { node.discardDisplayList() } }
    }
}

actual fun openStills(path: String, width: Int, height: Int): VideoStills? = runCatching { AndroidStills(path, width, height) }.getOrNull()

private class AndroidStills(path: String, private val w: Int, private val h: Int) : VideoStills {
    private val r = MediaMetadataRetriever().apply { setDataSource(path) }
    private var last = -1L; private var had: ImageBitmap? = null

    override fun at(seconds: Float): ImageBitmap? {
        val us = (seconds * 1_000_000f).toLong().coerceAtLeast(0L)
        if (us == last) return had
        last = us
        fun one() = runCatching {
            if (Build.VERSION.SDK_INT >= 27) r.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST, w, h) else r.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST)
        }.getOrNull()
        // (a busy phone may not give a picture the first time; the one before it would stand in the film instead)
        val b = one() ?: one()
        if (b != null) had = b.asImageBitmap()
        return had
    }

    override fun close() { runCatching { r.release() } }
}
