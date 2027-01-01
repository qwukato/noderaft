// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import androidx.compose.ui.layout.layout
import androidx.compose.ui.input.key.key
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.View
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/** Bridge between the Activity and common code. */
object AndroidBridge {
    lateinit var appContext: Context
    var view: android.view.View? = null
    var launchPicker: ((CompletableDeferred<Uri?>) -> Unit)? = null
    var launchDocPicker: ((List<String>, CompletableDeferred<Uri?>) -> Unit)? = null

    var launchDocsPicker: ((List<String>, CompletableDeferred<List<Uri>>) -> Unit)? = null
    var launchMultiPicker: ((CompletableDeferred<List<Uri>>) -> Unit)? = null

    private fun read(uri: Uri): Pair<String, ByteArray>? = runCatching {
        val resolver = appContext.contentResolver
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
        resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.let { name = it }
        }
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
        name to bytes
    }.getOrNull()

    suspend fun pickDocuments(types: List<String>): List<Pair<String, ByteArray>> {
        val launcher = launchDocsPicker ?: return emptyList()
        val deferred = CompletableDeferred<List<Uri>>()
        withContext(Dispatchers.Main) { launcher(types.ifEmpty { listOf("*/*") }, deferred) }
        val uris = deferred.await()
        return withContext(Dispatchers.IO) { uris.mapNotNull { read(it) } }
    }

    suspend fun pickDocument(types: List<String>): Pair<String, ByteArray>? {
        val launcher = launchDocPicker ?: return null
        val deferred = CompletableDeferred<Uri?>()
        withContext(Dispatchers.Main) { launcher(types.ifEmpty { listOf("*/*") }, deferred) }
        val uri = deferred.await() ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val resolver = appContext.contentResolver
                var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
                resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0)?.let { name = it }
                }
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
                name to bytes
            }.getOrNull()
        }
    }
}

actual val isDesktopPlatform: Boolean = false

actual val systemName: String = "Android"

@Composable
actual fun systemDark(): Boolean = androidx.compose.foundation.isSystemInDarkTheme()

actual fun updateFiles(): List<String> = listOf(".apk")

actual val supportsDynamicColor: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

actual fun nowMillis(): Long = System.currentTimeMillis()

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

actual fun appDataDir(): String = AndroidBridge.appContext.filesDir.absolutePath

actual fun readTextFile(path: String): String? = try {
    val f = File(path)
    if (f.exists()) f.readText() else null
} catch (e: Exception) {
    null
}

actual fun writeTextFile(path: String, text: String) {
    val f = File(path)
    f.parentFile?.mkdirs()
    val tmp = File(path + ".tmp")
    tmp.writeText(text)
    if (!tmp.renameTo(f)) {
        f.writeText(text)
        tmp.delete()
    }
}

actual fun deleteFile(path: String) {
    File(path).delete()
}

actual fun listFileNames(dir: String): List<String> = File(dir).list()?.toList() ?: emptyList()

actual fun decodeImage(bytes: ByteArray): ImageBitmap? = try {
    // Android closes an app that draws a picture of 100 MB or more, and a design made on a computer may hold photos of any
    // size: those are read smaller, 4096 px and 16 megapixels at most (sharper than any screen shows them)
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    var by = 1
    while (maxOf(o.outWidth, o.outHeight) / by > 4096 || o.outWidth.toLong() * o.outHeight / (by.toLong() * by) > 16_000_000L) by *= 2
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = by })?.asImageBitmap()
} catch (e: Throwable) {
    null
}

/**
 * A bitmap canvas on Android is drawn in software, where RenderEffect and RuntimeShader (glass, blurs) do nothing:
 * record into a RenderNode and let the GPU render it into an ImageReader, then copy the pixels out.
 */
actual fun sketch(width: Int, height: Int, draw: (androidx.compose.ui.graphics.Canvas) -> Unit): () -> ImageBitmap {
    val picture = android.graphics.Picture()
    draw(androidx.compose.ui.graphics.Canvas(picture.beginRecording(width, height)))
    picture.endRecording()
    return { ImageBitmap(width, height).also { picture.draw(android.graphics.Canvas(it.asAndroidBitmap())) } }
}

actual fun renderAccelerated(width: Int, height: Int, draw: (androidx.compose.ui.graphics.Canvas) -> Unit): ImageBitmap? {
    if (Build.VERSION.SDK_INT < 31) return null
    var reader: android.media.ImageReader? = null
    var renderer: android.graphics.HardwareRenderer? = null
    val node = android.graphics.RenderNode("export")
    return try {
        reader = android.media.ImageReader.newInstance(
            width, height, android.graphics.PixelFormat.RGBA_8888, 1,
            android.hardware.HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or android.hardware.HardwareBuffer.USAGE_GPU_COLOR_OUTPUT,
        )
        node.setPosition(0, 0, width, height)
        val rc = node.beginRecording()
        try { draw(androidx.compose.ui.graphics.Canvas(rc)) } finally { node.endRecording() }
        renderer = android.graphics.HardwareRenderer().apply {
            isOpaque = false
            setContentRoot(node)
            setSurface(reader.surface)
        }
        renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
        val image = reader.acquireNextImage() ?: return null
        try {
            val hb = image.hardwareBuffer ?: return null
            try {
                val hw = Bitmap.wrapHardwareBuffer(hb, android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB)) ?: return null
                hw.copy(Bitmap.Config.ARGB_8888, false)?.asImageBitmap()
            } finally { hb.close() }
        } finally { image.close() }
    } catch (e: Throwable) {
        null
    } finally {
        runCatching { renderer?.destroy() }
        runCatching { reader?.close() }
        runCatching { node.discardDisplayList() }
    }
}

actual fun encodePng(bitmap: ImageBitmap): ByteArray {
    val out = ByteArrayOutputStream()
    bitmap.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, out)
    return out.toByteArray()
}

/** A picked picture, no bigger than 2048 px on its long side (re-encoded only when it has to be). */
private fun shrinkPicked(raw: ByteArray): ByteArray? = try {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(raw, 0, raw.size, opts)
    val maxSide = maxOf(opts.outWidth, opts.outHeight)
    if (maxSide <= 2048 && raw.size < 3_000_000) raw
    else {
        var sample = 1
        while (maxSide / (sample * 2) >= 2048) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = sample })
        if (decoded == null) null else {
            val scale = minOf(1f, 2048f / maxOf(decoded.width, decoded.height))
            val bmp = if (scale < 1f) Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true) else decoded
            val out = ByteArrayOutputStream()
            if (bmp.hasAlpha()) bmp.compress(Bitmap.CompressFormat.PNG, 100, out) else bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
            out.toByteArray()
        }
    }
} catch (e: Throwable) {
    null
}

actual suspend fun pickImageBytes(): ByteArray? {
    val launcher = AndroidBridge.launchPicker ?: return null
    val deferred = CompletableDeferred<Uri?>()
    withContext(Dispatchers.Main) { launcher(deferred) }
    val uri = deferred.await() ?: return null
    return withContext(Dispatchers.IO) {
        runCatching { AndroidBridge.appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()?.let { shrinkPicked(it) }
    }
}

actual suspend fun pickImagesBytes(): List<ByteArray> {
    val launcher = AndroidBridge.launchMultiPicker ?: return emptyList()
    val deferred = CompletableDeferred<List<Uri>>()
    withContext(Dispatchers.Main) { launcher(deferred) }
    val uris = deferred.await()
    return withContext(Dispatchers.IO) {
        uris.mapNotNull { u -> runCatching { AndroidBridge.appContext.contentResolver.openInputStream(u)?.use { it.readBytes() } }.getOrNull()?.let { shrinkPicked(it) } }
    }
}

private var lastExport: Pair<android.net.Uri, String>? = null

actual fun shareFile(fileName: String, bytes: ByteArray, mime: String): Boolean = runCatching {
    val ctx = AndroidBridge.appContext
    val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
    val f = File(dir, fileName)
    f.writeBytes(bytes)
    shareFrom(f, mime)
    true
}.getOrDefault(false)

private fun shareFrom(f: File, mime: String) {
    val ctx = AndroidBridge.appContext
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = mime
        putExtra(android.content.Intent.EXTRA_STREAM, uri)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(android.content.Intent.createChooser(send, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION))
}

actual val canShare: Boolean get() = true
actual fun shareLastExport(): Boolean = runCatching {
    val (uri, mime) = lastExport ?: return false
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = mime; putExtra(android.content.Intent.EXTRA_STREAM, uri); addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    AndroidBridge.appContext.startActivity(android.content.Intent.createChooser(send, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION))
    true
}.getOrDefault(false)

actual fun cores(): Int = Runtime.getRuntime().availableProcessors()

actual fun keepFile(path: String, fileName: String, mime: String): String? = runCatching {
    val ctx = AndroidBridge.appContext; val from = File(path)
    val film = mime.startsWith("video/"); val picture = mime.startsWith("image/")
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val into = if (film) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else if (picture) MediaStore.Images.Media.EXTERNAL_CONTENT_URI else MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val folder = if (film) Environment.DIRECTORY_MOVIES else if (picture) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOWNLOADS
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName); put(MediaStore.MediaColumns.MIME_TYPE, mime); put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/noderaft"); put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val r = ctx.contentResolver; val uri = r.insert(into, values) ?: return null
        try { r.openOutputStream(uri)!!.use { o -> from.inputStream().use { it.copyTo(o, 1 shl 18) } } } catch (e: Throwable) { r.delete(uri, null, null); throw e }
        r.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        lastExport = uri to mime
        if (film || picture) app.maket.ui.tr("Gallery › $folder/noderaft", "Галерея › $folder/noderaft") else app.maket.ui.tr("Downloads › noderaft", "Загрузки › noderaft")
    } else {
        val to = File(File(ctx.getExternalFilesDir(null), "noderaft").apply { mkdirs() }, fileName)
        from.copyTo(to, overwrite = true)
        lastExport = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", to) to mime
        to.absolutePath
    }
}.getOrNull()

actual fun openLastExport(): Boolean {
    val (uri, mime) = lastExport ?: return false
    return runCatching {
        val i = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        AndroidBridge.appContext.startActivity(android.content.Intent.createChooser(i, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}

actual fun exportFile(fileName: String, bytes: ByteArray, mime: String): String? {
    val ctx = AndroidBridge.appContext
    val isImage = mime.startsWith("image/png")
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = if (isImage) MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            else MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val relative = (if (isImage) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOWNLOADS) + "/noderaft"
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
            }
            val uri = ctx.contentResolver.insert(collection, values) ?: return null
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return null
            lastExport = uri to mime
            if (isImage) app.maket.ui.tr("Gallery › Pictures/noderaft", "Галерея › Pictures/noderaft")
            else app.maket.ui.tr("Downloads › noderaft", "Загрузки › noderaft")
        } else {
            val dir = File(ctx.getExternalFilesDir(null), "noderaft").apply { mkdirs() }
            val f = File(dir, fileName)
            FileOutputStream(f).use { it.write(bytes) }
            lastExport = runCatching { androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f) to mime }.getOrNull()
            f.absolutePath
        }
    } catch (e: Throwable) {
        null
    }
}

// BlurMaskFilter is ignored by the hardware accelerated canvas, so shadows are approximated in common code.
actual fun applyBlur(paint: Paint, radius: Float): Boolean = radius <= 0.5f

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun PlatformBackGesture(enabled: Boolean, onMove: (Float, Boolean) -> Unit, onCancel: () -> Unit, onBack: () -> Unit) {
    val move by rememberUpdatedState(onMove); val cancel by rememberUpdatedState(onCancel); val back by rememberUpdatedState(onBack)
    PredictiveBackHandler(enabled) { events ->
        try {
            events.collect { move(it.progress, it.swipeEdge == BackEventCompat.EDGE_RIGHT) }
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            cancel()
            throw e
        }
        back()
    }
}

@Composable
actual fun dynamicColorScheme(dark: Boolean): ColorScheme? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val ctx = LocalContext.current
    return if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
}

private val googleSans: FontFamily by lazy {
    FontFamily(
        androidx.compose.ui.text.font.Font(app.maket.R.font.google_sans_regular, androidx.compose.ui.text.font.FontWeight.Normal),
        androidx.compose.ui.text.font.Font(app.maket.R.font.google_sans_medium, androidx.compose.ui.text.font.FontWeight.Medium),
        androidx.compose.ui.text.font.Font(app.maket.R.font.google_sans_semibold, androidx.compose.ui.text.font.FontWeight.SemiBold),
        androidx.compose.ui.text.font.Font(app.maket.R.font.google_sans_bold, androidx.compose.ui.text.font.FontWeight.Bold),
    )
}

private val oneFont: FontFamily by lazy {
    FontFamily(
        androidx.compose.ui.text.font.Font(app.maket.R.font.noderaft_one_regular, androidx.compose.ui.text.font.FontWeight.Normal),
        androidx.compose.ui.text.font.Font(app.maket.R.font.noderaft_one_medium, androidx.compose.ui.text.font.FontWeight.Medium),
        androidx.compose.ui.text.font.Font(app.maket.R.font.noderaft_one_semibold, androidx.compose.ui.text.font.FontWeight.SemiBold),
        androidx.compose.ui.text.font.Font(app.maket.R.font.noderaft_one_bold, androidx.compose.ui.text.font.FontWeight.Bold),
    )
}

actual fun oneFontFamily(): FontFamily = oneFont

actual fun appFontFamily(): FontFamily = googleSans

actual fun platformHaptic(kind: app.maket.ui.Haptic) {
    val v = AndroidBridge.view ?: return
    val constant = when (kind) {
        app.maket.ui.Haptic.TICK ->
            if (Build.VERSION.SDK_INT >= 34) android.view.HapticFeedbackConstants.SEGMENT_TICK else android.view.HapticFeedbackConstants.CLOCK_TICK
        app.maket.ui.Haptic.TOGGLE_ON ->
            if (Build.VERSION.SDK_INT >= 34) android.view.HapticFeedbackConstants.TOGGLE_ON else android.view.HapticFeedbackConstants.VIRTUAL_KEY
        app.maket.ui.Haptic.TOGGLE_OFF ->
            if (Build.VERSION.SDK_INT >= 34) android.view.HapticFeedbackConstants.TOGGLE_OFF else android.view.HapticFeedbackConstants.CLOCK_TICK
        app.maket.ui.Haptic.GESTURE_THRESHOLD ->
            if (Build.VERSION.SDK_INT >= 34) android.view.HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE else android.view.HapticFeedbackConstants.CLOCK_TICK
        app.maket.ui.Haptic.DRAG_START ->
            if (Build.VERSION.SDK_INT >= 34) android.view.HapticFeedbackConstants.DRAG_START else android.view.HapticFeedbackConstants.LONG_PRESS
        app.maket.ui.Haptic.GESTURE_END ->
            if (Build.VERSION.SDK_INT >= 30) android.view.HapticFeedbackConstants.GESTURE_END else android.view.HapticFeedbackConstants.CLOCK_TICK
        app.maket.ui.Haptic.CLICK -> android.view.HapticFeedbackConstants.VIRTUAL_KEY
        app.maket.ui.Haptic.LONG_PRESS -> android.view.HapticFeedbackConstants.LONG_PRESS
        app.maket.ui.Haptic.CONFIRM ->
            if (Build.VERSION.SDK_INT >= 30) android.view.HapticFeedbackConstants.CONFIRM else android.view.HapticFeedbackConstants.VIRTUAL_KEY
        app.maket.ui.Haptic.REJECT ->
            if (Build.VERSION.SDK_INT >= 30) android.view.HapticFeedbackConstants.REJECT else android.view.HapticFeedbackConstants.LONG_PRESS
    }
    try {
        v.performHapticFeedback(constant)
    } catch (_: Throwable) {
    }
}

actual fun drawNativeShadow(
    canvas: androidx.compose.ui.graphics.Canvas,
    path: androidx.compose.ui.graphics.Path,
    color: androidx.compose.ui.graphics.Color,
    blur: Float,
    dx: Float,
    dy: Float,
): Boolean {
    // Hardware accelerated shadow layers on any shape are available from Android 9.
    if (Build.VERSION.SDK_INT < 28 || blur < 0.5f) return false
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.color = android.graphics.Color.TRANSPARENT
        style = android.graphics.Paint.Style.FILL
        setShadowLayer(blur * 0.5f, dx, dy, color.toArgb())
    }
    canvas.nativeCanvas.drawPath(path.asAndroidPath(), paint)
    return true
}


/** A recording of what is behind a layer, kept while it stays the same (see [BackdropSlot]). */
private class Recorded(val key: Any, val r: androidx.compose.ui.geometry.Rect, val s: Float, val node: android.graphics.RenderNode) {
    /** The numbers (and the mask) behind the effect the node wears now: the same ones again = the GPU keeps its finished picture. */
    var look: FloatArray? = null
    var mask: Any? = null
}

/** Finds the recording [node] belongs to and says whether it already wears the effect described by [look]. */
private fun wears(slot: BackdropSlot?, tag: String, node: android.graphics.RenderNode, look: FloatArray, mask: Any?): Boolean {
    val rec = (if (slot == null) null else recordings[tag + slot.id])?.takeIf { it.node === node } ?: return false
    if (rec.mask === mask && rec.look?.contentEquals(look) == true) return true
    rec.look = look; rec.mask = mask
    return false
}

/** The scale to record at: [s], or while zooming the one a good enough recording already has. */
private fun scaleFor(slot: BackdropSlot?, tag: String, r: androidx.compose.ui.geometry.Rect, s: Float): Float {
    if (slot == null || !slot.loose) return s
    val had = recordings[tag + slot.id] ?: return s
    return if (had.s / s in 0.8f..1.25f && had.r == r && had.key == slot.key) had.s else s
}
private val recordings = LinkedHashMap<String, Recorded>(64, 0.75f, true)

/** The recording for [slot] if nothing changed, else a fresh one made by [record] (and kept). */
private fun recorded(slot: BackdropSlot?, tag: String, r: androidx.compose.ui.geometry.Rect, s: Float, record: () -> android.graphics.RenderNode): android.graphics.RenderNode {
    if (slot == null) return record()
    val id = tag + slot.id
    recordings[id]?.let { if (it.s == s && it.r == r && it.key == slot.key) return it.node }
    val node = record()
    recordings[id] = Recorded(slot.key, r, s, node)
    while (recordings.size > 256) {
        val k = recordings.keys.first()
        recordings.remove(k)?.node?.discardDisplayList()
    }
    return node
}

actual fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBlurredLayer(
    bounds: androidx.compose.ui.geometry.Rect,
    radius: Float,
    pixelScale: Float,
    slot: BackdropSlot?,
    clampEdges: Boolean,
    content: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
): Boolean {
    if (Build.VERSION.SDK_INT < 31) return false
    var ok = false
    val outer = this
    drawIntoCanvas { c ->
        val nc = c.nativeCanvas
        if (!nc.isHardwareAccelerated) return@drawIntoCanvas
        val pad = if (clampEdges) 0f else radius * 1.5f + 2f
        val r = androidx.compose.ui.geometry.Rect(bounds.left - pad, bounds.top - pad, bounds.right + pad, bounds.bottom + pad)
        // Record at device resolution so the blurred result stays sharp when zoomed in
        var s = pixelScale.coerceAtLeast(0.01f)
        val maxSide = 4096f
        if (r.width * s > maxSide) s = maxSide / r.width
        if (r.height * s > maxSide) s = maxSide / r.height
        s = scaleFor(slot, "blur:", r, s)
        val wpx = kotlin.math.ceil(r.width * s).toInt().coerceAtLeast(1)
        val hpx = kotlin.math.ceil(r.height * s).toInt().coerceAtLeast(1)
        val node = recorded(slot, "blur:", r, s) {
            val node = android.graphics.RenderNode("blur")
            node.setPosition(0, 0, wpx, hpx)
            val rc = node.beginRecording()
            androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(
                outer, outer.layoutDirection, androidx.compose.ui.graphics.Canvas(rc), androidx.compose.ui.geometry.Size(wpx.toFloat(), hpx.toFloat()),
            ) {
                scale(s, s, androidx.compose.ui.geometry.Offset.Zero) {
                    translate(-r.left, -r.top) { content() }
                }
            }
            node.endRecording()
            node
        }
        // Android takes a blur radius and turns it into sigma ≈ 0.577 r + 0.5; we want sigma = blur / 2
        val sigma = radius / 2f * s
        val rad = ((sigma - 0.5f) / 0.57735f).coerceAtLeast(0.5f)
        if (!wears(slot, "blur:", node, floatArrayOf(rad, if (clampEdges) 1f else 0f), null)) node.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(rad, rad, if (clampEdges) android.graphics.Shader.TileMode.CLAMP else android.graphics.Shader.TileMode.DECAL))
        nc.save()
        nc.translate(r.left, r.top)
        nc.scale(1f / s, 1f / s)
        nc.drawRenderNode(node)
        nc.restore()

        ok = true
    }
    return ok
}


actual suspend fun httpGet(url: String): ByteArray? = kotlinx.coroutines.withContext(ioDispatcher) {
    runCatching {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 20000
        c.instanceFollowRedirects = true
        try {
            if (c.responseCode !in 200..299) null else c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }.getOrNull()
}

actual fun unzip(bytes: ByteArray): List<Pair<String, ByteArray>> = runCatching {
    val out = mutableListOf<Pair<String, ByteArray>>()
    java.util.zip.ZipInputStream(bytes.inputStream()).use { z ->
        while (true) {
            val e = z.nextEntry ?: break
            if (!e.isDirectory) out += e.name to z.readBytes()
        }
    }
    out
}.getOrDefault(emptyList())

actual fun readBinaryFile(path: String): ByteArray? = runCatching { java.io.File(path).takeIf { it.exists() }?.readBytes() }.getOrNull()

actual fun writeBinaryFile(path: String, bytes: ByteArray) {
    runCatching {
        val f = java.io.File(path)
        f.parentFile?.mkdirs()
        f.writeBytes(bytes)
    }
}

actual suspend fun pickAnyFile(mimeTypes: List<String>): Pair<String, ByteArray>? = AndroidBridge.pickDocument(mimeTypes)

actual suspend fun pickAnyFiles(mimeTypes: List<String>): List<Pair<String, ByteArray>> = AndroidBridge.pickDocuments(mimeTypes)

actual fun fontFromBytes(key: String, bytes: ByteArray, weight: Int, italic: Boolean, variable: Boolean): androidx.compose.ui.text.font.Font? = runCatching {
    val ctx = AndroidBridge.appContext
    val safe = key.replace(Regex("[^A-Za-z0-9._-]"), "_")
    // (not among the things Android throws away when room runs short: letters without their font would be gone from the screen)
    val f = java.io.File(ctx.noBackupFilesDir, "typefaces/$safe.ttf")
    if (!f.exists() || f.length() != bytes.size.toLong()) {
        f.parentFile?.mkdirs()
        // (whole or not at all)
        val part = java.io.File(f.path + ".part")
        part.writeBytes(bytes)
        if (!part.renameTo(f)) { f.writeBytes(bytes); part.delete() }
    }
    val w = androidx.compose.ui.text.font.FontWeight(weight.coerceIn(1, 1000))
    val style = if (italic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal
    @OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
    if (variable) androidx.compose.ui.text.font.Font(f, w, style, androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(w.weight)))
    else androidx.compose.ui.text.font.Font(f, w, style)
}.getOrNull()

@androidx.compose.runtime.Composable
actual fun DialogNoDim() {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { w ->
            w.setDimAmount(0f)
            w.setWindowAnimations(0)
            // Edge to edge like the activity: transparent system bars, never the default white ones
            w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
            // Draw under the status and navigation bars, so the scrim covers them too
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                w.attributes = w.attributes.apply { layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
            }
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(w, false)
            @Suppress("DEPRECATION")
            run {
                w.statusBarColor = android.graphics.Color.TRANSPARENT
                w.navigationBarColor = android.graphics.Color.TRANSPARENT
            }
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                w.isNavigationBarContrastEnforced = false
                w.isStatusBarContrastEnforced = false
            }
            // Same icon colours as the app window behind
            val activity = (view.context as? android.content.ContextWrapper)?.let { c ->
                var ctx: android.content.Context = c
                while (ctx is android.content.ContextWrapper && ctx !is android.app.Activity) ctx = ctx.baseContext
                ctx as? android.app.Activity
            }
            activity?.window?.let { aw ->
                val src = androidx.core.view.WindowCompat.getInsetsController(aw, aw.decorView)
                val dst = androidx.core.view.WindowCompat.getInsetsController(w, w.decorView)
                dst.isAppearanceLightStatusBars = src.isAppearanceLightStatusBars
                dst.isAppearanceLightNavigationBars = src.isAppearanceLightNavigationBars
            }
        }
    }
}

@androidx.compose.runtime.Composable
actual fun deviceCornerRadius(): androidx.compose.ui.unit.Dp {
    val view = androidx.compose.ui.platform.LocalView.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val px = if (android.os.Build.VERSION.SDK_INT >= 31) {
        view.rootWindowInsets?.let { ins ->
            listOf(android.view.RoundedCorner.POSITION_BOTTOM_LEFT, android.view.RoundedCorner.POSITION_TOP_LEFT)
                .mapNotNull { ins.getRoundedCorner(it)?.radius }.maxOrNull()
        }
    } else null
    // Our UI may be scaled; convert through the scaled density so the curve matches the glass exactly
    return if (px != null && px > 0) with(density) { px.toDp() } else 28.dp
}

private val glyphResolver by lazy { androidx.compose.ui.text.font.createFontFamilyResolver(AndroidBridge.appContext) }

actual fun textRunPath(
    text: String, family: FontFamily?, weight: Int, italic: Boolean, size: Float, letterSpacing: Float,
): androidx.compose.ui.graphics.Path? = runCatching {
    val tf = glyphResolver.resolve(
        family ?: FontFamily.Default,
        androidx.compose.ui.text.font.FontWeight(weight.coerceIn(1, 1000)),
        if (italic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
    ).value as? android.graphics.Typeface
    val paint = android.graphics.Paint().apply {
        isAntiAlias = true
        textSize = size
        typeface = tf ?: android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, if (weight >= 600) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        if (size > 0f) this.letterSpacing = letterSpacing / size
    }
    val out = android.graphics.Path()
    paint.getTextPath(text, 0, text.length, 0f, 0f, out)
    out.asComposePath()
}.getOrNull()

@Suppress("DEPRECATION")
actual fun strokeOutline(path: androidx.compose.ui.graphics.Path, width: Float, cap: Int, join: Int): androidx.compose.ui.graphics.Path? = runCatching {
    val paint = android.graphics.Paint().apply {
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = width
        strokeCap = when (cap) { 1 -> android.graphics.Paint.Cap.ROUND; 2 -> android.graphics.Paint.Cap.SQUARE; else -> android.graphics.Paint.Cap.BUTT }
        strokeJoin = when (join) { 1 -> android.graphics.Paint.Join.ROUND; 2 -> android.graphics.Paint.Join.BEVEL; else -> android.graphics.Paint.Join.MITER }
    }
    val out = android.graphics.Path()
    paint.getFillPath(path.asAndroidPath(), out)
    out.asComposePath()
}.getOrNull()

@androidx.compose.runtime.Composable
actual fun HtmlPreview(html: String, modifier: androidx.compose.ui.Modifier) {
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { ctx ->
            android.webkit.WebView(ctx).apply {
                // The user's own page: scripts on, like in a browser
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                webViewClient = object : android.webkit.WebViewClient() {
                    override fun onPageFinished(view: android.webkit.WebView, url: String?) {
                        // Live edits reload the page: stay where the user was looking
                        val y = (view.tag as? Pair<*, *>)?.second as? Int ?: 0
                        if (y > 0) view.postDelayed({ view.scrollTo(0, y) }, 30)
                    }
                    override fun shouldOverrideUrlLoading(view: android.webkit.WebView, request: android.webkit.WebResourceRequest) = true
                }
            }
        },
        update = { w ->
            val last = (w.tag as? Pair<*, *>)?.first as? String
            if (last != html) {
                w.tag = html to w.scrollY
                w.loadDataWithBaseURL("https://preview.noderaft.local/", html, "text/html", "utf-8", null)
            }
        },
        modifier = modifier,
    )
}

actual suspend fun httpGetText(url: String): String? = withContext(Dispatchers.IO) {
    runCatching {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 10000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "noderaft-app")
        try {
            if (c.responseCode !in 200..299) null else c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }.getOrNull()
}

actual suspend fun downloadAndInstall(url: String, onProgress: (Float) -> Unit): Boolean {
    val ctx = AndroidBridge.appContext
    val file = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
            val f = File(dir, "noderaft-update.apk")
            var c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            c.connectTimeout = 10000
            c.readTimeout = 20000
            c.setRequestProperty("User-Agent", "noderaft-app")
            // GitHub sends release files from another host: follow the redirects by hand
            var hops = 0
            while (c.responseCode in 300..399 && hops++ < 5) {
                val next = c.getHeaderField("Location") ?: break
                c.disconnect()
                c = java.net.URL(next).openConnection() as java.net.HttpURLConnection
                c.setRequestProperty("User-Agent", "noderaft-app")
            }
            if (c.responseCode !in 200..299) return@runCatching null
            val total = c.contentLengthLong.takeIf { it > 0 } ?: -1L
            c.inputStream.use { input ->
                f.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) withContext(Dispatchers.Main) { onProgress((done.toFloat() / total).coerceIn(0f, 1f)) }
                    }
                }
            }
            c.disconnect()
            f
        }.getOrNull()
    } ?: return false
    return runCatching {
        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val i = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(i)
        true
    }.getOrDefault(false)
}

actual fun deflateBytes(data: ByteArray): ByteArray {
    val d = java.util.zip.Deflater(9, true)
    d.setInput(data)
    d.finish()
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(4096)
    while (!d.finished()) out.write(buf, 0, d.deflate(buf))
    d.end()
    return out.toByteArray()
}

actual fun inflateBytes(data: ByteArray): ByteArray? = runCatching {
    val i = java.util.zip.Inflater(true)
    i.setInput(data)
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(4096)
    var guard = 0
    while (!i.finished() && guard++ < 100_000) {
        val n = i.inflate(buf)
        if (n == 0 && (i.needsInput() || i.needsDictionary())) break
        out.write(buf, 0, n)
    }
    i.end()
    out.toByteArray()
}.getOrNull()

/** The clock and the battery read well on what is under them: the app's own theme (not the phone's), or Play mode's background (without [background]: only the top). */
actual fun onWindowColors(background: Long, foreground: Long, dark: Boolean) {
    val view = AndroidBridge.view ?: return
    // (the window's own root doesn't know its activity, what lies in it does)
    var c = view.findViewById<android.view.View>(android.R.id.content)?.context ?: return
    while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
    val window = (c as? android.app.Activity)?.window ?: return
    val bars = androidx.core.view.WindowInsetsControllerCompat(window, view)
    if (bars.isAppearanceLightStatusBars == dark) bars.isAppearanceLightStatusBars = !dark
    if (background != 0L && bars.isAppearanceLightNavigationBars == dark) bars.isAppearanceLightNavigationBars = !dark
}

actual fun deviceName(): String =
    (android.os.Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + android.os.Build.MODEL).let {
        if (android.os.Build.MODEL.startsWith(android.os.Build.MANUFACTURER, ignoreCase = true)) android.os.Build.MODEL else it
    }

private var multicastLock: android.net.wifi.WifiManager.MulticastLock? = null

actual fun wifiLink(on: Boolean) {
    runCatching {
        if (on) {
            if (multicastLock == null) {
                val wm = AndroidBridge.appContext.applicationContext.getSystemService(android.content.Context.WIFI_SERVICE) as android.net.wifi.WifiManager
                multicastLock = wm.createMulticastLock("noderaft-link").apply { setReferenceCounted(false); acquire() }
            }
        } else {
            multicastLock?.release()
            multicastLock = null
        }
    }
}

actual val resizeHorizontalPointer: androidx.compose.ui.input.pointer.PointerIcon = androidx.compose.ui.input.pointer.PointerIcon.Default
actual val resizeVerticalPointer: androidx.compose.ui.input.pointer.PointerIcon = androidx.compose.ui.input.pointer.PointerIcon.Default

actual fun imageFromArgb(width: Int, height: Int, pixels: IntArray): ImageBitmap? = runCatching {
    Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
}.getOrNull()

actual fun readPixelsArgb(bitmap: ImageBitmap, out: IntArray, x: Int, y: Int, w: Int, h: Int) {
    var b = bitmap.asAndroidBitmap()
    if (android.os.Build.VERSION.SDK_INT >= 26 && b.config == Bitmap.Config.HARDWARE) b = b.copy(Bitmap.Config.ARGB_8888, false)
    b.getPixels(out, 0, w, x, y, w, h)
}

actual fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlassLayer(
    region: androidx.compose.ui.geometry.Rect,
    glass: GlassSpec,
    pixelScale: Float,
    slot: BackdropSlot?,
    content: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
): Boolean {
    if (Build.VERSION.SDK_INT < 33) return false
    return drawGlass33(region, glass, pixelScale, slot, content)
}

private var glassShader: android.graphics.RuntimeShader? = null
private var glassRRectShader: android.graphics.RuntimeShader? = null
private var glassPlaneShader: android.graphics.RuntimeShader? = null
private var glassRRectPlaneShader: android.graphics.RuntimeShader? = null
private var glassShaderFailed = false
private val PLANE_ROWS = listOf("toA", "toB", "toC", "backA", "backB", "backC")

@androidx.annotation.RequiresApi(33)
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlass33(
    region: androidx.compose.ui.geometry.Rect,
    g: GlassSpec,
    pixelScale: Float,
    slot: BackdropSlot?,
    content: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
): Boolean {
    if (glassShaderFailed) return false
    val rr = g.rrect
    val shader = if (g.plane != null) {
        // (glass on a turned layer: the same lens, worked out on the layer's plane)
        val had = if (rr != null) glassRRectPlaneShader else glassPlaneShader
        had ?: runCatching { android.graphics.RuntimeShader(if (rr != null) GLASS_RRECT_PLANE_SHADER else GLASS_PLANE_SHADER) }
            .onFailure { android.util.Log.w("Noderaft", "glass", it) }.getOrNull()?.also { if (rr != null) glassRRectPlaneShader = it else glassPlaneShader = it } ?: return false
    } else if (rr != null) {
        glassRRectShader ?: runCatching { android.graphics.RuntimeShader(GLASS_RRECT_SHADER) }
            .onFailure { glassShaderFailed = true }.getOrNull()?.also { glassRRectShader = it } ?: return false
    } else {
        glassShader ?: runCatching { android.graphics.RuntimeShader(GLASS_SHADER) }
            .onFailure { glassShaderFailed = true }.getOrNull()?.also { glassShader = it } ?: return false
    }
    var ok = false
    val outer = this
    drawIntoCanvas { c ->
        val nc = c.nativeCanvas
        if (!nc.isHardwareAccelerated) return@drawIntoCanvas
        val pad = g.frost * 1.5f + 2f
        val r = androidx.compose.ui.geometry.Rect(region.left - pad, region.top - pad, region.right + pad, region.bottom + pad)
        var s = pixelScale.coerceAtLeast(0.01f)
        val maxSide = 4096f
        if (r.width * s > maxSide) s = maxSide / r.width
        if (r.height * s > maxSide) s = maxSide / r.height
        s = scaleFor(slot, "glass:", r, s)
        val wpx = kotlin.math.ceil(r.width * s).toInt().coerceAtLeast(1)
        val hpx = kotlin.math.ceil(r.height * s).toInt().coerceAtLeast(1)
        val node = recorded(slot, "glass:", r, s) {
            val node = android.graphics.RenderNode("glass")
            node.setPosition(0, 0, wpx, hpx)
            val rc = node.beginRecording()
            androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(
                outer, outer.layoutDirection, androidx.compose.ui.graphics.Canvas(rc), androidx.compose.ui.geometry.Size(wpx.toFloat(), hpx.toFloat()),
            ) {
                scale(s, s, androidx.compose.ui.geometry.Offset.Zero) {
                    translate(-r.left, -r.top) { content() }
                }
            }
            node.endRecording()
            node
        }
        val look = floatArrayOf(
            s, g.maskX, g.maskY, g.centerX, g.centerY, g.cos, g.sin, g.bevel, g.refraction, g.dispersion, g.lightX, g.lightY, g.light, g.frost,
            g.maskSX, g.maskSY, g.chromatic, g.saturation, g.highlight, g.rimWidth, g.glow,
        ) + (rr ?: FloatArray(0)) + (g.plane ?: FloatArray(0))
        if (!wears(slot, "glass:", node, look, g.mask)) {
        shader.setFloatUniform("coordScale", 1f / s)
        shader.setFloatUniform("coordOffset", r.left, r.top)
        shader.setFloatUniform("center", g.centerX, g.centerY)
        shader.setFloatUniform("rot", g.cos, g.sin)
        g.plane?.let { p -> PLANE_ROWS.forEachIndexed { i, name -> shader.setFloatUniform(name, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]) } }
        if (rr != null) {
            // A rounded rectangle: the exact edge, nothing to bake (AndroidLiquidGlass's lens)
            shader.setFloatUniform("halfSize", rr[0], rr[1])
            shader.setFloatUniform("cornerRadii", rr[2], rr[3], rr[4], rr[5])
            shader.setFloatUniform("refractionHeight", g.bevel)
            shader.setFloatUniform("refractionAmount", g.refraction)
            shader.setFloatUniform("chromaticAberration", g.chromatic)
            shader.setFloatUniform("saturation", g.saturation)
            shader.setFloatUniform("lightDir", g.lightX, g.lightY)
            shader.setFloatUniform("lightAmount", g.light)
        } else {
            val m = g.mask!!
            val bmp = (m.native as? Bitmap) ?: Bitmap.createBitmap(m.argb, m.w, m.h, Bitmap.Config.ARGB_8888).also { m.native = it }
            val maskShader = android.graphics.BitmapShader(bmp, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
            maskShader.filterMode = android.graphics.BitmapShader.FILTER_MODE_LINEAR
            shader.setInputShader("mask", maskShader)
            shader.setFloatUniform("maskOrigin", g.maskX, g.maskY)
            shader.setFloatUniform("maskScale", g.maskSX, g.maskSY)
            shader.setFloatUniform("bevel", g.bevel)
            shader.setFloatUniform("refraction", g.refraction)
            shader.setFloatUniform("dispersion", g.dispersion)
            shader.setFloatUniform("lightDir", g.lightX, g.lightY)
            shader.setFloatUniform("lightAmount", g.light)
        }
        shader.setFloatUniform("highlight", g.highlight)
        shader.setFloatUniform("rimWidth", g.rimWidth)
        shader.setFloatUniform("glow", g.glow)
        val lens = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
        val effect = if (g.frost > 0.5f) {
            val sigma = g.frost / 2f * s
            val rad = ((sigma - 0.5f) / 0.57735f).coerceAtLeast(0.5f)
            android.graphics.RenderEffect.createChainEffect(lens, android.graphics.RenderEffect.createBlurEffect(rad, rad, android.graphics.Shader.TileMode.CLAMP))
        } else lens
        node.setRenderEffect(effect)
        }
        nc.save()
        nc.translate(r.left, r.top)
        nc.scale(1f / s, 1f / s)
        nc.drawRenderNode(node)
        nc.restore()
        ok = true
    }
    return ok
}

actual val meshSupported: Boolean = Build.VERSION.SDK_INT >= 29

actual fun mousePointer(kind: MousePointer): androidx.compose.ui.input.pointer.PointerIcon = androidx.compose.ui.input.pointer.PointerIcon.Default

actual fun latinKey(e: androidx.compose.ui.input.key.KeyEvent): androidx.compose.ui.input.key.Key = e.key

actual fun clipboardPictures(): List<ByteArray> = emptyList()

actual fun androidx.compose.ui.Modifier.onFilesDropped(action: (List<DroppedFile>, androidx.compose.ui.geometry.Offset) -> Unit): androidx.compose.ui.Modifier = this

actual fun drawMesh(canvas: androidx.compose.ui.graphics.Canvas, pos: FloatArray, tex: FloatArray?, colors: IntArray, indices: ShortArray, picture: MeshPicture?, replace: Boolean) {
    val paint = android.graphics.Paint().apply {
        color = android.graphics.Color.WHITE
        isAntiAlias = false
        isFilterBitmap = true
        if (replace) xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC)
        if (picture != null) shader = picture.shader
    }
    canvas.nativeCanvas.drawVertices(android.graphics.Canvas.VertexMode.TRIANGLES, pos.size, pos, 0, tex ?: pos, 0, colors, 0, indices, 0, indices.size, paint)
}

actual class MeshPicture actual constructor(bitmap: ImageBitmap) {
    internal val shader = android.graphics.BitmapShader(bitmap.asAndroidBitmap(), android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
    actual fun close() {}
}

actual suspend fun httpAsk(url: String, headers: Map<String, String>): Pair<Int, ByteArray>? = kotlinx.coroutines.withContext(ioDispatcher) {
    runCatching {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 15000
        // (a big design is put together there for a minute or more)
        c.readTimeout = 180000
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        try {
            val code = c.responseCode
            code to ((if (code in 200..299) c.inputStream else c.errorStream)?.use { it.readBytes() } ?: ByteArray(0))
        } finally { c.disconnect() }
    }.getOrNull()
}

private fun clipboard() = AndroidBridge.appContext.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager

actual fun clipboardHtml(): String? = runCatching {
    val c = clipboard().primaryClip ?: return null
    (0 until c.itemCount).firstNotNullOfOrNull { i ->
        val item = c.getItemAt(i)
        item.htmlText ?: item.uri?.takeIf { c.description.hasMimeType("text/html") }?.let { u -> AndroidBridge.appContext.contentResolver.openInputStream(u)?.use { it.readBytes().decodeToString() } }
    }
}.getOrNull()

actual fun putClipboard(html: String, text: String): Boolean = runCatching {
    // (the system carries about a megabyte between programs, two bytes a letter: more than that would crash it)
    if (html.length + text.length > 380_000) return false
    clipboard().setPrimaryClip(android.content.ClipData.newHtmlText("Noderaft", text, html))
    true
}.getOrDefault(false)

actual fun encodeJpeg(bitmap: ImageBitmap, quality: Int): ByteArray =
    ByteArrayOutputStream().also { bitmap.asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()

actual fun freshFontResolver(): androidx.compose.ui.text.font.FontFamily.Resolver = androidx.compose.ui.text.font.createFontFamilyResolver(AndroidBridge.appContext)

actual fun handOverPath(fileName: String): String {
    val dir = File(AndroidBridge.appContext.cacheDir, "shared").apply { mkdirs() }
    // (what was shared before has been taken long ago)
    dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 3_600_000L }?.forEach { it.delete() }
    return File(dir, fileName).absolutePath
}

actual fun handOver(path: String, mime: String): String? = runCatching { shareFrom(File(path), mime); "" }.getOrNull()

private fun usageAllowed(ctx: android.content.Context): Boolean = runCatching {
    val ops = ctx.getSystemService(android.content.Context.APP_OPS_SERVICE) as android.app.AppOpsManager
    @Suppress("DEPRECATION")
    ops.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), ctx.packageName) == android.app.AppOpsManager.MODE_ALLOWED
}.getOrDefault(false)

/** Android counts it for every app, and tells once the person has allowed it (Settings → Usage access). */
actual fun systemTimeInApp(): Long? {
    val ctx = AndroidBridge.appContext
    if (!usageAllowed(ctx)) return null
    val m = ctx.getSystemService(android.content.Context.USAGE_STATS_SERVICE) as? android.app.usage.UsageStatsManager ?: return null
    val now = System.currentTimeMillis()
    // The same hours lie in days, weeks, months and years, each kept for another while: the fullest of them
    return listOf(android.app.usage.UsageStatsManager.INTERVAL_YEARLY, android.app.usage.UsageStatsManager.INTERVAL_MONTHLY, android.app.usage.UsageStatsManager.INTERVAL_WEEKLY, android.app.usage.UsageStatsManager.INTERVAL_DAILY).maxOf { kind ->
        m.queryUsageStats(kind, now - 2L * 365 * 24 * 3_600_000L, now).orEmpty().filter { it.packageName == ctx.packageName }.sumOf { it.totalTimeInForeground }
    }.takeIf { it > 0 }
}

actual fun askSystemTime(): Boolean {
    val ctx = AndroidBridge.appContext
    if (usageAllowed(ctx)) return false
    fun open(i: android.content.Intent) = runCatching { ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
    return open(android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName))) || open(android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS))
}

actual val countsTime: Boolean = true

/** Android keeps a layer as pixels on the graphics card when asked to: moving and scaling it then costs the same however much is in it. */
actual fun androidx.compose.ui.Modifier.stillPicture(margin: Float, heavy: () -> Boolean, at: () -> Moved): androidx.compose.ui.Modifier {
    val box = IntArray(4)
    return this.layout { measurable, c ->
        // The layer has to be as big as all that is painted: the box and what is around it
        val w = c.maxWidth; val h = c.maxHeight; val mx = (w * margin).toInt(); val my = (h * margin).toInt()
        box[0] = w; box[1] = h; box[2] = mx; box[3] = my
        val p = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w + 2 * mx, h + 2 * my))
        layout(w, h) {
            p.placeWithLayer(-mx, -my) {
                val m = at()
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(mx / (w + 2f * mx).coerceAtLeast(1f), my / (h + 2f * my).coerceAtLeast(1f))
                scaleX = m.k; scaleY = m.k; translationX = m.x; translationY = m.y
                compositingStrategy = if (heavy()) androidx.compose.ui.graphics.CompositingStrategy.Offscreen else androidx.compose.ui.graphics.CompositingStrategy.Auto
            }
        }
    }.layout { measurable, c ->
        // …and inside it everything stands where it stood
        val p = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(box[0], box[1]))
        layout(c.maxWidth, c.maxHeight) { p.place(box[2], box[3]) }
    }
}

/** Layers of blurs added up on the canvas stop the graphics of Android 14's emulator for good: here it is one effect of one node. */
actual fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFadingBlur(
    bounds: androidx.compose.ui.geometry.Rect, radius: Float, levels: FloatArray, from: androidx.compose.ui.geometry.Offset, to: androidx.compose.ui.geometry.Offset, pixelScale: Float,
    content: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
): Boolean {
    if (Build.VERSION.SDK_INT < 31) return false
    var ok = false
    val outer = this
    drawIntoCanvas { c ->
        val nc = c.nativeCanvas
        if (!nc.isHardwareAccelerated) return@drawIntoCanvas
        val pad = radius * 1.5f + 2f
        val r = androidx.compose.ui.geometry.Rect(bounds.left - pad, bounds.top - pad, bounds.right + pad, bounds.bottom + pad)
        var s = pixelScale.coerceAtLeast(0.01f)
        // (several blurs of it at once: not larger than a screen)
        val maxSide = 2560f
        if (r.width * s > maxSide) s = maxSide / r.width
        if (r.height * s > maxSide) s = maxSide / r.height
        val w = kotlin.math.ceil(r.width * s).toInt().coerceAtLeast(1); val h = kotlin.math.ceil(r.height * s).toInt().coerceAtLeast(1)
        val node = android.graphics.RenderNode("fading blur")
        node.setPosition(0, 0, w, h)
        val rc = node.beginRecording()
        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(outer, outer.layoutDirection, androidx.compose.ui.graphics.Canvas(rc), androidx.compose.ui.geometry.Size(w.toFloat(), h.toFloat())) {
            scale(s, s, androidx.compose.ui.geometry.Offset.Zero) { translate(-r.left, -r.top) { content() } }
        }
        node.endRecording()
        val ax = (from.x - r.left) * s; val ay = (from.y - r.top) * s; val bx = (to.x - r.left) * s; val by = (to.y - r.top) * s
        val on = android.graphics.Color.BLACK; val off = android.graphics.Color.TRANSPARENT
        var all: android.graphics.RenderEffect? = null
        for (k in levels.indices) {
            val rad = ((radius * levels[k] / 2f * s - 0.5f) / 0.57735f).coerceAtLeast(0f)
            val soft = if (rad < 0.3f) android.graphics.RenderEffect.createOffsetEffect(0f, 0f) else android.graphics.RenderEffect.createBlurEffect(rad, rad, android.graphics.Shader.TileMode.DECAL)
            val stops = ArrayList<Pair<Float, Int>>()
            if (k > 0) stops += levels[k - 1] to off
            stops += levels[k] to on
            if (k < levels.lastIndex) stops += levels[k + 1] to off
            val share = android.graphics.LinearGradient(ax, ay, bx, by, IntArray(stops.size) { stops[it].second }, FloatArray(stops.size) { stops[it].first }, android.graphics.Shader.TileMode.CLAMP)
            val part = android.graphics.RenderEffect.createBlendModeEffect(soft, android.graphics.RenderEffect.createShaderEffect(share), android.graphics.BlendMode.DST_IN)
            all = all?.let { android.graphics.RenderEffect.createBlendModeEffect(it, part, android.graphics.BlendMode.PLUS) } ?: part
        }
        node.setRenderEffect(all)
        nc.save()
        nc.translate(r.left, r.top)
        nc.scale(1f / s, 1f / s)
        nc.drawRenderNode(node)
        nc.restore()
        ok = true
    }
    return ok
}

actual fun wrapMouse(): Float = 0f
actual val canWrapMouse: Boolean = false
