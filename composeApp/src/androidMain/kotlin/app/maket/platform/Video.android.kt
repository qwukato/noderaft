// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.media.ImageReader
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.Surface
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

actual fun fileSize(path: String): Long = File(path).length()

actual suspend fun pickVideo(to: (extension: String) -> String): PickedVideo? = pickTo(listOf("video/*"), "video", "mp4", to)

/** A file of these kinds, copied to where [to] says. */
internal suspend fun pickTo(types: List<String>, called: String, usual: String, to: (extension: String) -> String): PickedVideo? {
    val launcher = AndroidBridge.launchDocPicker ?: return null
    val got = CompletableDeferred<android.net.Uri?>()
    withContext(Dispatchers.Main) { launcher(types, got) }
    val uri = got.await() ?: return null
    return withContext(Dispatchers.IO) {
        runCatching {
            val resolver = AndroidBridge.appContext.contentResolver
            var name = called
            resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0)?.let { name = it } }
            val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(resolver.getType(uri)) ?: name.substringAfterLast('.', usual)
            val out = File(to(ext))
            out.parentFile?.mkdirs()
            resolver.openInputStream(uri)!!.use { i -> out.outputStream().use { i.copyTo(it, 1 shl 18) } }
            PickedVideo(out.absolutePath, name.substringBeforeLast('.'))
        }.getOrNull()
    }
}

actual suspend fun videoInfo(path: String): VideoInfo? = withContext(Dispatchers.IO) {
    val r = MediaMetadataRetriever()
    try {
        r.setDataSource(path)
        fun num(k: Int) = r.extractMetadata(k)?.toFloatOrNull() ?: 0f
        val turned = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION).toInt() % 180 != 0
        val w = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt(); val h = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
        val first = r.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: r.frameAtTime ?: return@withContext null
        val k = minOf(1f, 1600f / maxOf(first.width, first.height))
        val small = if (k < 1f) Bitmap.createScaledBitmap(first, (first.width * k).toInt().coerceAtLeast(1), (first.height * k).toInt().coerceAtLeast(1), true) else first
        val jpeg = ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        VideoInfo(
            num(MediaMetadataRetriever.METADATA_KEY_DURATION) / 1000f, (if (turned) h else w).takeIf { it > 0 } ?: first.width, (if (turned) w else h).takeIf { it > 0 } ?: first.height,
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes", jpeg,
        )
    } catch (e: Throwable) { null } finally { runCatching { r.release() } }
}

actual fun openVideo(path: String, width: Int, height: Int): VideoPlayer? = runCatching { AndroidVideo(path, width, height) }.getOrNull()

/**
 * One thread and one graphics context for all videos: the phone's own decoder gives its pictures as textures, they are
 * drawn at just the size they are shown at, and reach the canvas as graphics memory, never passing through the processor.
 */
private object VideoGl {
    val thread = HandlerThread("noderaft-video", android.os.Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    val handler = Handler(thread.looper)
    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private lateinit var config: EGLConfig
    private var program = 0
    private var aPos = 0; private var uTex = 0
    private val square: ByteBuffer = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).apply { floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f).forEach { putFloat(it) }; position(0) }
    private var small: EGLSurface = EGL14.EGL_NO_SURFACE

    private fun ready() {
        if (context != EGL14.EGL_NO_CONTEXT) { EGL14.eglMakeCurrent(display, small, small, context); return }
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val v = IntArray(2)
        check(EGL14.eglInitialize(display, v, 0, v, 1)) { "EGL" }
        val found = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
        val want = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE,
        )
        check(EGL14.eglChooseConfig(display, want, 0, found, 0, 1, n, 0) && n[0] > 0) { "EGL config" }
        config = found[0]!!
        context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        small = EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        EGL14.eglMakeCurrent(display, small, small, context)
        fun shader(type: Int, text: String) = GLES20.glCreateShader(type).also { GLES20.glShaderSource(it, text); GLES20.glCompileShader(it) }
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER, "attribute vec2 p; uniform mat4 m; varying vec2 t; void main() { gl_Position = vec4(p, 0.0, 1.0); t = (m * vec4(p * 0.5 + 0.5, 0.0, 1.0)).xy; }"))
        GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER, "#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying vec2 t; uniform samplerExternalOES s; void main() { gl_FragColor = vec4(texture2D(s, t).rgb, 1.0); }"))
        GLES20.glLinkProgram(program)
        aPos = GLES20.glGetAttribLocation(program, "p"); uTex = GLES20.glGetUniformLocation(program, "m")
    }

    fun texture(): Int {
        ready()
        val t = IntArray(1)
        GLES20.glGenTextures(1, t, 0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, t[0])
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        return t[0]
    }

    fun drop(texture: Int) { ready(); GLES20.glDeleteTextures(1, intArrayOf(texture), 0) }
    fun window(s: Surface): EGLSurface { ready(); return EGL14.eglCreateWindowSurface(display, config, s, intArrayOf(EGL14.EGL_NONE), 0) }
    fun buffer(w: Int, h: Int): EGLSurface { ready(); return EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, w, EGL14.EGL_HEIGHT, h, EGL14.EGL_NONE), 0) }
    fun drop(s: EGLSurface) { ready(); EGL14.eglDestroySurface(display, s) }

    /** The newest picture of [from], drawn over all of [to]; [flip]: top row first, as a bitmap wants it. */
    fun paint(from: SurfaceTexture, texture: Int, to: EGLSurface, w: Int, h: Int, flip: Boolean) {
        ready()
        EGL14.eglMakeCurrent(display, to, to, context)
        from.updateTexImage()
        val m = FloatArray(16); from.getTransformMatrix(m)
        if (flip) { val t = FloatArray(16); android.opengl.Matrix.setIdentityM(t, 0); android.opengl.Matrix.translateM(t, 0, 0f, 1f, 0f); android.opengl.Matrix.scaleM(t, 0, 1f, -1f, 1f); android.opengl.Matrix.multiplyMM(m, 0, m.copyOf(), 0, t, 0) }
        GLES20.glViewport(0, 0, w, h)
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
        GLES20.glUniformMatrix4fv(uTex, 1, false, m, 0)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 8, square)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    fun show(to: EGLSurface) { EGL14.eglSwapBuffers(display, to) }
}

private class AndroidVideo(path: String, private val w: Int, private val h: Int) : VideoPlayer {
    // (all of these belong to the video thread)
    private var player: MediaPlayer? = null
    private var texture = 0
    private var input: SurfaceTexture? = null
    private var surface: Surface? = null
    private var out: EGLSurface? = null
    private var speed = 1f; private var volume = 1f; private var looping = false; private var wantPlay = false; private var wantSeek = -1; private var prepared = false
    @Volatile private var closed = false

    @Volatile private var at = 0f
    @Volatile private var atTime = 0L
    @Volatile private var going = false
    @Volatile override var ended = false
        private set

    private val pictures: Pictures = if (Build.VERSION.SDK_INT >= 29) Shared(w, h) else Copied(w, h)

    init {
        VideoGl.handler.post {
            runCatching {
                texture = VideoGl.texture()
                val t = SurfaceTexture(texture).also { input = it }
                t.setDefaultBufferSize(w, h)
                out = pictures.surface()
                t.setOnFrameAvailableListener({ if (!closed) runCatching { VideoGl.paint(it, texture, out!!, w, h, pictures.flip); pictures.painted(out!!); note() } }, VideoGl.handler)
                val s = Surface(t).also { surface = it }
                player = MediaPlayer().apply {
                    setSurface(s)
                    setDataSource(path)
                    setOnPreparedListener { p ->
                        prepared = true
                        p.isLooping = looping; p.setVolume(volume, volume)
                        jump(if (wantSeek >= 0) wantSeek else 0)
                        if (wantPlay) go()
                    }
                    setOnCompletionListener { if (!looping) { going = false; ended = true } }
                    setOnSeekCompleteListener { note() }
                    setOnErrorListener { _, what, extra -> android.util.Log.w("Noderaft", "video error $what $extra"); going = false; true }
                    prepareAsync()
                }
            }.onFailure { android.util.Log.w("Noderaft", "video", it) }
        }
    }

    private fun note() { val p = player ?: return; if (!prepared) return; runCatching { at = p.currentPosition / 1000f; atTime = SystemClock.elapsedRealtime() } }
    private fun jump(ms: Int) { val p = player ?: return; if (Build.VERSION.SDK_INT >= 26) p.seekTo(ms.toLong(), MediaPlayer.SEEK_CLOSEST) else p.seekTo(ms); at = ms / 1000f; atTime = SystemClock.elapsedRealtime() }
    private fun go() {
        val p = player ?: return
        p.start()
        // (setting a speed on a standing player would start it)
        if (speed != 1f || p.playbackParams.speed != 1f) runCatching { p.playbackParams = p.playbackParams.setSpeed(speed) }
        atTime = SystemClock.elapsedRealtime(); going = true
    }
    private fun later(f: () -> Unit) { if (!closed) VideoGl.handler.post { if (!closed) runCatching(f) } }

    override val position: Float get() = if (going) at + minOf(0.25f, (SystemClock.elapsedRealtime() - atTime) / 1000f) * speed else at
    override fun frame(): ImageBitmap? = if (closed) null else pictures.next()
    override fun play() { ended = false; later { wantPlay = true; if (prepared) go() } }
    override fun pause() { going = false; later { wantPlay = false; if (prepared && player?.isPlaying == true) { player?.pause(); note() } } }
    override fun seek(seconds: Float) { ended = false; at = seconds; atTime = SystemClock.elapsedRealtime(); later { wantSeek = (seconds * 1000f).toInt(); if (prepared) jump(wantSeek) } }
    override fun loop(on: Boolean) = later { looping = on; if (prepared) player?.isLooping = on }
    override fun volume(v: Float) = later { volume = v; if (prepared) player?.setVolume(v, v) }
    override fun speed(v: Float) { later { speed = v; if (prepared && player?.isPlaying == true) player?.playbackParams = player!!.playbackParams.setSpeed(v) } }

    override fun close() {
        if (closed) return
        closed = true
        VideoGl.handler.post {
            runCatching { player?.release() }; player = null
            runCatching { surface?.release() }; runCatching { input?.release() }
            runCatching { out?.let { VideoGl.drop(it) } }; runCatching { if (texture != 0) VideoGl.drop(texture) }
        }
        pictures.close()
    }

    /** Where painted pictures go and how the canvas gets them. */
    private interface Pictures {
        val flip: Boolean
        fun surface(): EGLSurface
        fun painted(s: EGLSurface)
        fun next(): ImageBitmap?
        fun close()
    }

    /** Graphics memory shared with the canvas: nothing is copied. */
    @RequiresApi(29)
    private class Shared(w: Int, h: Int) : Pictures {
        private val reader = ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 5, android.hardware.HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or android.hardware.HardwareBuffer.USAGE_GPU_COLOR_OUTPUT)
        /** The last few stay open: the canvas may still be drawing them. */
        private val held = ArrayDeque<android.media.Image>()
        override val flip = false
        override fun surface() = VideoGl.window(reader.surface)
        override fun painted(s: EGLSurface) = VideoGl.show(s)
        override fun next(): ImageBitmap? {
            while (held.size > 2) held.removeFirst().close()
            val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return null
            held.addLast(image)
            val b = image.hardwareBuffer ?: return null
            return b.use { Bitmap.wrapHardwareBuffer(it, android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB)) }?.asImageBitmap()
        }
        override fun close() { held.forEach { runCatching { it.close() } }; held.clear(); VideoGl.handler.post { runCatching { reader.close() } } }
    }

    /** Older phones: the pixels are read back, into three bitmaps in turn. */
    private class Copied(private val w: Int, private val h: Int) : Pictures {
        private val pixels = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        private val ring = Array(3) { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }
        private var k = 0
        private var fresh: Bitmap? = null
        override val flip = true
        override fun surface() = VideoGl.buffer(w, h)
        override fun painted(s: EGLSurface) {
            pixels.position(0)
            GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
            pixels.position(0)
            val b = ring[k]; k = (k + 1) % ring.size
            b.copyPixelsFromBuffer(pixels)
            synchronized(this) { fresh = b }
        }
        override fun next(): ImageBitmap? = synchronized(this) { fresh.also { fresh = null } }?.asImageBitmap()
        override fun close() {}
    }
}
