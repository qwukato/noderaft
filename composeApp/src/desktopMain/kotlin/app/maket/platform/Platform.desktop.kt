// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.asSkiaPath
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MaskFilter
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height

actual val isDesktopPlatform: Boolean = true

actual val supportsDynamicColor: Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("win")

actual fun nowMillis(): Long = System.currentTimeMillis()

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

private val dataDir: File by lazy {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    val home = System.getProperty("user.home")
    fun dirFor(name: String) = when {
        os.contains("win") -> File(System.getenv("APPDATA") ?: home, name)
        os.contains("mac") -> File(home, "Library/Application Support/$name")
        else -> File(home, ".local/share/${name.lowercase()}")
    }
    val base = dirFor("Makeit")
    // Carry over designs saved under the old name
    val old = dirFor("Maket")
    if (!base.exists() && old.exists()) old.renameTo(base)
    base.apply { mkdirs() }
}

actual fun appDataDir(): String = dataDir.absolutePath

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
    Image.makeFromEncoded(bytes).toComposeImageBitmap()
} catch (e: Throwable) {
    null
}

// Skia draws runtime shaders and blurs on a plain bitmap too
actual fun renderAccelerated(width: Int, height: Int, draw: (androidx.compose.ui.graphics.Canvas) -> Unit): ImageBitmap? = null

actual fun encodePng(bitmap: ImageBitmap): ByteArray {
    val image = Image.makeFromBitmap(bitmap.asSkiaBitmap())
    return image.encodeToData(EncodedImageFormat.PNG)?.bytes ?: ByteArray(0)
}

actual suspend fun pickImagesBytes(): List<ByteArray> {
    val files = withContext(Dispatchers.Main) {
        val dialog = FileDialog(null as Frame?, "Выберите изображения", FileDialog.LOAD)
        dialog.isMultipleMode = true
        dialog.setFilenameFilter { _, name ->
            val n = name.lowercase()
            n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".webp") || n.endsWith(".gif") || n.endsWith(".bmp")
        }
        dialog.isVisible = true
        dialog.files.orEmpty().toList()
    }
    return withContext(Dispatchers.IO) { files.filter { it.length() <= 25_000_000 }.mapNotNull { runCatching { it.readBytes() }.getOrNull() } }
}

actual suspend fun pickImageBytes(): ByteArray? {
    val path = withContext(Dispatchers.Main) {
        val dialog = FileDialog(null as Frame?, "Выберите изображение", FileDialog.LOAD)
        dialog.setFilenameFilter { _, name ->
            val n = name.lowercase()
            n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".webp") || n.endsWith(".gif") || n.endsWith(".bmp")
        }
        dialog.isVisible = true
        val dir = dialog.directory
        val file = dialog.file
        if (dir != null && file != null) File(dir, file).absolutePath else null
    } ?: return null
    return withContext(Dispatchers.IO) {
        try {
            val f = File(path)
            if (f.length() > 25_000_000) null else f.readBytes()
        } catch (e: Throwable) {
            null
        }
    }
}

private var lastExportFile: File? = null

actual fun shareFile(fileName: String, bytes: ByteArray, mime: String): Boolean = false

actual fun openLastExport(): Boolean {
    val f = lastExportFile ?: return false
    return runCatching {
        val d = java.awt.Desktop.getDesktop()
        // Show the file in its folder where the system can; otherwise open the folder
        if (d.isSupported(java.awt.Desktop.Action.BROWSE_FILE_DIR)) d.browseFileDirectory(f) else d.open(f.parentFile)
        true
    }.getOrDefault(false)
}

actual fun exportFile(fileName: String, bytes: ByteArray, mime: String): String? = try {
    val home = File(System.getProperty("user.home"))
    val pictures = File(home, "Pictures")
    val dir = File(if (pictures.exists()) pictures else home, "noderaft").apply { mkdirs() }
    val f = File(dir, fileName)
    f.writeBytes(bytes)
    lastExportFile = f
    f.absolutePath.replace(home.absolutePath, "~")
} catch (e: Throwable) {
    null
}

actual fun applyBlur(paint: Paint, radius: Float): Boolean {
    if (radius > 0.5f) {
        paint.asFrameworkPaint().maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, radius / 2f)
    }
    return true
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Desktop uses Esc, handled by the screens' key handlers.
}

@Composable
/** Windows has no wallpaper palette, but it has an accent colour: the lavender scheme turned to its hue. */
actual fun dynamicColorScheme(dark: Boolean): ColorScheme? =
    androidx.compose.runtime.remember(dark) { Dwm.accent()?.let { app.maket.ui.theme.accentScheme(it, dark) } }

private val roboto: FontFamily by lazy {
    fun load(name: String, weight: FontWeight): androidx.compose.ui.text.font.Font? {
        val bytes = Thread.currentThread().contextClassLoader?.getResourceAsStream("fonts/$name")?.use { it.readBytes() }
            ?: object {}.javaClass.getResourceAsStream("/fonts/$name")?.use { it.readBytes() }
            ?: return null
        return Font(identity = "noderaft-$name", data = bytes, weight = weight)
    }
    val fonts = listOfNotNull(
        load("GoogleSans-Regular.ttf", FontWeight.Normal),
        load("GoogleSans-Medium.ttf", FontWeight.Medium),
        load("GoogleSans-SemiBold.ttf", FontWeight.SemiBold),
        load("GoogleSans-Bold.ttf", FontWeight.Bold),
    )
    if (fonts.isEmpty()) FontFamily.Default else FontFamily(fonts)
}

actual fun appFontFamily(): FontFamily = roboto

actual fun platformHaptic(kind: app.maket.ui.Haptic) {
    // No vibration motor on PC.
}

actual fun drawNativeShadow(
    canvas: androidx.compose.ui.graphics.Canvas,
    path: androidx.compose.ui.graphics.Path,
    color: androidx.compose.ui.graphics.Color,
    blur: Float,
    dx: Float,
    dy: Float,
): Boolean = false // Skia mask filter blur is used instead (see applyBlur)


/** A recording of what is behind a layer, kept while it stays the same (see [BackdropSlot]). */
private class Recorded(val key: Any, val r: org.jetbrains.skia.Rect, val picture: org.jetbrains.skia.Picture)
private val recordings = LinkedHashMap<String, Recorded>(64, 0.75f, true)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.record(r: org.jetbrains.skia.Rect, content: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit): org.jetbrains.skia.Picture {
    val recorder = org.jetbrains.skia.PictureRecorder()
    val rc = recorder.beginRecording(r)
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(this, layoutDirection, rc.asComposeCanvas(), size) { content() }
    return recorder.finishRecordingAsPicture()
}

/** What is behind, as a picture: the kept one for [slot] if nothing changed, else recorded now (and kept when there's a slot). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.behindPicture(slot: BackdropSlot?, tag: String, r: org.jetbrains.skia.Rect, content: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit): Pair<org.jetbrains.skia.Picture, Boolean> {
    if (slot == null) return record(r, content) to false
    val id = tag + slot.id
    recordings[id]?.let { if (it.r == r && it.key == slot.key) return it.picture to true }
    val pic = record(r, content)
    recordings.put(id, Recorded(slot.key, r, pic))?.picture?.close()
    while (recordings.size > 96) {
        val k = recordings.keys.first()
        recordings.remove(k)?.picture?.close()
    }
    return pic to true
}

actual fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBlurredLayer(
    bounds: androidx.compose.ui.geometry.Rect,
    radius: Float,
    pixelScale: Float,
    slot: BackdropSlot?,
    clampEdges: Boolean,
    content: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
): Boolean {
    val sigma = (radius / 2f).coerceAtLeast(0.01f)
    val pad = if (clampEdges) 0f else radius * 1.5f + 2f
    val r = org.jetbrains.skia.Rect.makeLTRB(bounds.left - pad, bounds.top - pad, bounds.right + pad, bounds.bottom + pad)
    drawIntoCanvas { c ->
        val sk = c.nativeCanvas
        val paint = org.jetbrains.skia.Paint().apply {
            imageFilter = org.jetbrains.skia.ImageFilter.makeBlur(sigma, sigma, if (clampEdges) org.jetbrains.skia.FilterTileMode.CLAMP else org.jetbrains.skia.FilterTileMode.DECAL)
        }
        sk.saveLayer(r, paint)
        if (slot == null) content()
        else {
            val (pic, kept) = behindPicture(slot, "blur:", r, content)
            sk.drawPicture(pic)
            if (!kept) pic.close()
        }
        sk.restore()
        paint.close()
    }
    return true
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

actual suspend fun pickAnyFile(mimeTypes: List<String>): Pair<String, ByteArray>? = kotlinx.coroutines.withContext(ioDispatcher) {
    val dialog = java.awt.FileDialog(null as java.awt.Frame?, "Open", java.awt.FileDialog.LOAD)
    dialog.isMultipleMode = false
    dialog.isVisible = true
    val file = dialog.file ?: return@withContext null
    val f = java.io.File(dialog.directory, file)
    runCatching { f.name to f.readBytes() }.getOrNull()
}

actual suspend fun pickAnyFiles(mimeTypes: List<String>): List<Pair<String, ByteArray>> = kotlinx.coroutines.withContext(ioDispatcher) {
    val dialog = java.awt.FileDialog(null as java.awt.Frame?, "Open", java.awt.FileDialog.LOAD)
    dialog.isMultipleMode = true
    dialog.isVisible = true
    dialog.files.orEmpty().mapNotNull { f -> runCatching { f.name to f.readBytes() }.getOrNull() }
}

actual fun fontFromBytes(key: String, bytes: ByteArray, weight: Int, italic: Boolean): androidx.compose.ui.text.font.Font? = runCatching {
    androidx.compose.ui.text.platform.Font(
        identity = key, data = bytes,
        weight = androidx.compose.ui.text.font.FontWeight(weight.coerceIn(1, 1000)),
        style = if (italic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
    )
}.getOrNull()

@androidx.compose.runtime.Composable
actual fun DialogNoDim() {}

@androidx.compose.runtime.Composable
actual fun deviceCornerRadius(): androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(28f)

private val glyphResolver by lazy { androidx.compose.ui.text.font.createFontFamilyResolver() }

/** Finds the Skia typeface behind whatever the font resolver hands back. */
private fun skiaTypeface(v: Any?): org.jetbrains.skia.Typeface? {
    if (v is org.jetbrains.skia.Typeface) return v
    if (v == null) return null
    return runCatching {
        v.javaClass.methods.firstOrNull { it.parameterCount == 0 && org.jetbrains.skia.Typeface::class.java.isAssignableFrom(it.returnType) }
            ?.invoke(v) as? org.jetbrains.skia.Typeface
    }.getOrNull()
}

actual fun textRunPath(
    text: String, family: FontFamily?, weight: Int, italic: Boolean, size: Float, letterSpacing: Float,
): androidx.compose.ui.graphics.Path? = runCatching {
    val style = org.jetbrains.skia.FontStyle(weight.coerceIn(100, 900), 5, if (italic) org.jetbrains.skia.FontSlant.ITALIC else org.jetbrains.skia.FontSlant.UPRIGHT)
    val resolved = runCatching {
        glyphResolver.resolve(
            family ?: FontFamily.Default, FontWeight(weight.coerceIn(1, 1000)),
            if (italic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
        ).value
    }.getOrNull()
    val tf = skiaTypeface(resolved)
        ?: org.jetbrains.skia.FontMgr.default.matchFamilyStyle("Roboto", style)
        ?: org.jetbrains.skia.FontMgr.default.matchFamilyStyle(null, style)
        ?: return@runCatching null
    val font = org.jetbrains.skia.Font(tf, size)
    val glyphs = font.getStringGlyphs(text)
    val widths = font.getWidths(glyphs)
    val paths = font.getPaths(glyphs)
    val out = org.jetbrains.skia.Path()
    var x = 0f
    glyphs.indices.forEach { i ->
        paths.getOrNull(i)?.let { out.addPath(it, x, 0f, false) }
        x += widths[i] + letterSpacing
    }
    out.asComposePath()
}.getOrNull()

actual fun strokeOutline(path: androidx.compose.ui.graphics.Path, width: Float, cap: Int, join: Int): androidx.compose.ui.graphics.Path? = runCatching {
    val paint = org.jetbrains.skia.Paint().apply {
        mode = org.jetbrains.skia.PaintMode.STROKE
        strokeWidth = width
        strokeCap = when (cap) { 1 -> org.jetbrains.skia.PaintStrokeCap.ROUND; 2 -> org.jetbrains.skia.PaintStrokeCap.SQUARE; else -> org.jetbrains.skia.PaintStrokeCap.BUTT }
        strokeJoin = when (join) { 1 -> org.jetbrains.skia.PaintStrokeJoin.ROUND; 2 -> org.jetbrains.skia.PaintStrokeJoin.BEVEL; else -> org.jetbrains.skia.PaintStrokeJoin.MITER }
    }
    val src = path.asSkiaPath()
    // Skiko moved this API between versions; find whichever one is there
    val out = runCatching {
        // (the JVM lists overloads in any order: the shortest that works is taken, not the first)
        paint.javaClass.methods.filter { it.name == "getFillPath" && it.parameterCount >= 1 }.sortedBy { it.parameterCount }.firstNotNullOfOrNull { m ->
            runCatching {
                val args: Array<Any?> = Array(m.parameterCount) { i -> if (i == 0) src else if (m.parameterTypes[i] == java.lang.Float.TYPE) 1f else null }
                (m.invoke(paint, *args) as? org.jetbrains.skia.Path)?.takeIf { !it.isEmpty }
            }.getOrNull()
        }
    }.getOrNull() ?: runCatching {
        val utils = Class.forName("org.jetbrains.skia.PathUtils")
        val inst = utils.getField("INSTANCE").get(null)
        utils.methods.filter { it.name == "fillPathWithPaint" }.sortedBy { it.parameterCount }.firstNotNullOfOrNull { m -> runCatching {
            val dst = org.jetbrains.skia.Path()
            val args = m.parameterTypes.map { t ->
                when {
                    t == org.jetbrains.skia.Path::class.java -> null
                    t == org.jetbrains.skia.Paint::class.java -> paint
                    t == java.lang.Float.TYPE -> 1f
                    else -> null
                }
            }.toMutableList()
            // First Path parameter is the source, the second (if any) the destination
            val pathIdx = m.parameterTypes.indices.filter { m.parameterTypes[it] == org.jetbrains.skia.Path::class.java }
            pathIdx.getOrNull(0)?.let { args[it] = src }
            pathIdx.getOrNull(1)?.let { args[it] = dst }
            val argArr: Array<Any?> = args.toTypedArray()
            val r = m.invoke(inst, *argArr)
            ((r as? org.jetbrains.skia.Path) ?: dst).takeIf { !it.isEmpty }
        }.getOrNull() }
    }.getOrNull()
    (out as? org.jetbrains.skia.Path)?.asComposePath()
}.getOrNull()

@androidx.compose.runtime.Composable
actual fun HtmlPreview(html: String, modifier: androidx.compose.ui.Modifier) {
    // Live in the browser: a tiny local server shows the latest code, and the page reloads itself on every edit
    androidx.compose.runtime.SideEffect { LivePreviewServer.publish(html) }
    androidx.compose.foundation.layout.Box(modifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
        androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            androidx.compose.material3.Text(
                app.maket.ui.tr("Live preview in your browser", "Живой просмотр в браузере"),
                style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
            )
            androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.height(4.dp))
            androidx.compose.material3.Text(
                app.maket.ui.tr("Changes appear there as you type", "Изменения появляются там сразу"),
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
            )
            androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.height(16.dp))
            androidx.compose.material3.FilledTonalButton(onClick = {
                runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(LivePreviewServer.url())) }
                    .onFailure {
                        runCatching {
                            val f = java.io.File.createTempFile("noderaft-preview", ".html")
                            f.writeText(html)
                            java.awt.Desktop.getDesktop().browse(f.toURI())
                        }
                    }
            }) { androidx.compose.material3.Text(app.maket.ui.tr("Open in browser", "Открыть в браузере")) }
        }
    }
}

/** Serves the preview page on localhost; the page polls a version number and reloads when the code changes. */
private object LivePreviewServer {
    @Volatile private var html = ""
    @Volatile private var version = 0
    private var socket: java.net.ServerSocket? = null

    fun publish(h: String) { if (h != html) { html = h; version++ } }

    @Synchronized fun url(): String {
        val s = socket ?: java.net.ServerSocket(0, 50, java.net.InetAddress.getLoopbackAddress()).also { ss ->
            socket = ss
            Thread {
                while (!ss.isClosed) {
                    val c = runCatching { ss.accept() }.getOrNull() ?: continue
                    Thread { runCatching { serve(c) }; runCatching { c.close() } }.apply { isDaemon = true }.start()
                }
            }.apply { isDaemon = true; name = "noderaft-preview" }.start()
        }
        return "http://127.0.0.1:${s.localPort}/"
    }

    private fun serve(c: java.net.Socket) {
        c.soTimeout = 5000
        val line = c.getInputStream().bufferedReader().readLine() ?: return
        val path = line.split(' ').getOrNull(1) ?: "/"
        val (type, body) = if (path.startsWith("/v")) "text/plain" to version.toString()
        else "text/html; charset=utf-8" to injectReload(html, version)
        val bytes = body.toByteArray(Charsets.UTF_8)
        val out = c.getOutputStream()
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: $type\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").toByteArray())
        out.write(bytes)
        out.flush()
    }

    private fun injectReload(h: String, v: Int): String {
        val js = "<script>(function(){var v=$v;setInterval(function(){fetch('/v',{cache:'no-store'}).then(function(r){return r.text()})" +
            ".then(function(t){if(+t!==v){sessionStorage.setItem('mk-y',scrollY);location.reload()}}).catch(function(){})},700);" +
            "var y=sessionStorage.getItem('mk-y');if(y)addEventListener('load',function(){scrollTo(0,+y)})})();</script>"
        val i = h.lastIndexOf("</body>", ignoreCase = true)
        return if (i >= 0) h.substring(0, i) + js + h.substring(i) else h + js
    }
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
    // The setup .exe is fetched here (with progress) and started; it closes the app itself to update it
    if (!url.endsWith(".exe", ignoreCase = true)) return runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(url)); true }.getOrDefault(false)
    val file = withContext(Dispatchers.IO) {
        runCatching {
            val f = File(System.getProperty("java.io.tmpdir"), "noderaft-setup.exe")
            var c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "noderaft-app")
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
                        if (total > 0) { val p = (done.toFloat() / total).coerceIn(0f, 1f); javax.swing.SwingUtilities.invokeLater { onProgress(p) } }
                    }
                }
            }
            f
        }.getOrNull()
    } ?: return false
    // The installer updates in place with a small progress window and opens Noderaft again when done
    val started = runCatching { ProcessBuilder(file.absolutePath, "/SILENT", "/SUPPRESSMSGBOXES", "/NORESTART", "/RELAUNCH=1").start(); true }.getOrDefault(false)
    if (started) {
        runCatching { app.maket.data.AppLifecycle.flush() }
        kotlinx.coroutines.delay(300)
        kotlin.system.exitProcess(0)
    }
    return started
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

/** Last app colours, applied to the window as soon as it exists (and again on every theme change). */
object WindowChrome {
    var background = 0xFFF3EDF7L
    var foreground = 0xFF1D1B20L
    var dark = false
    var apply: (() -> Unit)? = null
}

actual fun onWindowColors(background: Long, foreground: Long, dark: Boolean) {
    if (WindowChrome.background == background && WindowChrome.foreground == foreground && WindowChrome.dark == dark) return
    WindowChrome.background = background
    WindowChrome.foreground = foreground
    WindowChrome.dark = dark
    WindowChrome.apply?.invoke()
}

/** Windows DWM: dark mode, caption and text colours, rounded corners — the native title bar in our colours. */
internal object Dwm {
    private interface Api : com.sun.jna.Library {
        fun DwmSetWindowAttribute(hwnd: com.sun.jna.Pointer, attr: Int, value: com.sun.jna.Pointer, size: Int): Int
        fun DwmGetColorizationColor(color: com.sun.jna.ptr.IntByReference, opaque: com.sun.jna.ptr.IntByReference): Int
    }

    /** The Windows accent colour (ARGB), read once. */
    private val accentColor: Long? by lazy {
        val a = api ?: return@lazy null
        runCatching {
            val c = com.sun.jna.ptr.IntByReference(); val o = com.sun.jna.ptr.IntByReference()
            if (a.DwmGetColorizationColor(c, o) == 0) (c.value.toLong() and 0xFFFFFFL) or 0xFF000000L else null
        }.getOrNull()
    }
    fun accent(): Long? = accentColor
    private val api: Api? by lazy {
        if (!System.getProperty("os.name").orEmpty().lowercase().contains("win")) null
        else runCatching { com.sun.jna.Native.load("dwmapi", Api::class.java) }.getOrNull()
    }

    private fun set(hwnd: Long, attr: Int, v: Int) {
        val a = api ?: return
        runCatching {
            val m = com.sun.jna.Memory(4)
            m.setInt(0, v)
            a.DwmSetWindowAttribute(com.sun.jna.Pointer(hwnd), attr, m, 4)
        }
    }

    /** COLORREF is 0x00BBGGRR. */
    private fun colorRef(argb: Long): Int {
        val r = ((argb shr 16) and 0xFF).toInt(); val g = ((argb shr 8) and 0xFF).toInt(); val b = (argb and 0xFF).toInt()
        return (b shl 16) or (g shl 8) or r
    }

    fun style(hwnd: Long) {
        if (hwnd == 0L) return
        set(hwnd, 20, if (WindowChrome.dark) 1 else 0)          // DWMWA_USE_IMMERSIVE_DARK_MODE
        set(hwnd, 33, 2)                                           // DWMWA_WINDOW_CORNER_PREFERENCE: round
        set(hwnd, 35, colorRef(WindowChrome.background))           // DWMWA_CAPTION_COLOR
        set(hwnd, 36, colorRef(WindowChrome.foreground))           // DWMWA_TEXT_COLOR
        set(hwnd, 34, colorRef(WindowChrome.background))           // DWMWA_BORDER_COLOR
    }
}

actual fun deviceName(): String = runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Computer"

actual fun wifiLink(on: Boolean) {}

actual val resizeHorizontalPointer: androidx.compose.ui.input.pointer.PointerIcon =
    androidx.compose.ui.input.pointer.PointerIcon(java.awt.Cursor(java.awt.Cursor.E_RESIZE_CURSOR))

actual fun imageFromArgb(width: Int, height: Int, pixels: IntArray): androidx.compose.ui.graphics.ImageBitmap? = runCatching<androidx.compose.ui.graphics.ImageBitmap> {
    val bytes = java.nio.ByteBuffer.allocate(pixels.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    for (p in pixels) bytes.putInt(p)
    val info = org.jetbrains.skia.ImageInfo(width, height, org.jetbrains.skia.ColorType.BGRA_8888, org.jetbrains.skia.ColorAlphaType.UNPREMUL)
    val img = org.jetbrains.skia.Image.makeRaster(info, bytes.array(), width * 4)
    img.toComposeImageBitmap()
}.getOrNull()

actual fun readPixelsArgb(bitmap: androidx.compose.ui.graphics.ImageBitmap, out: IntArray, x: Int, y: Int, w: Int, h: Int) {
    bitmap.readPixels(out, x, y, w, h)
}

private val glassEffect: org.jetbrains.skia.RuntimeEffect? by lazy {
    runCatching { org.jetbrains.skia.RuntimeEffect.makeForShader(GLASS_SHADER) }
        .onFailure { System.err.println("Glass shader: ${it.message}") }.getOrNull()
}
private val glassRRectEffect: org.jetbrains.skia.RuntimeEffect? by lazy {
    runCatching { org.jetbrains.skia.RuntimeEffect.makeForShader(GLASS_RRECT_SHADER) }
        .onFailure { System.err.println("Glass shader: ${it.message}") }.getOrNull()
}

private fun GlassMask.skiaImage(): org.jetbrains.skia.Image {
    (native as? org.jetbrains.skia.Image)?.let { return it }
    val bytes = ByteArray(w * h * 4)
    for (i in 0 until w * h) {
        val v = argb[i]
        bytes[i * 4] = (v shr 16).toByte()
        bytes[i * 4 + 1] = (v shr 8).toByte()
        bytes[i * 4 + 2] = v.toByte()
        bytes[i * 4 + 3] = (v ushr 24).toByte()
    }
    val info = org.jetbrains.skia.ImageInfo(w, h, org.jetbrains.skia.ColorType.RGBA_8888, org.jetbrains.skia.ColorAlphaType.OPAQUE)
    return Image.makeRaster(info, bytes, w * 4).also { native = it }
}

actual fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlassLayer(
    region: androidx.compose.ui.geometry.Rect,
    glass: GlassSpec,
    pixelScale: Float,
    slot: BackdropSlot?,
    content: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
): Boolean {
    val effect = glassEffect ?: return false
    val g = glass
    val pad = g.frost * 1.5f + 2f
    val r = org.jetbrains.skia.Rect.makeLTRB(region.left - pad, region.top - pad, region.right + pad, region.bottom + pad)
    // What is behind, recorded in world coordinates (kept while it doesn't change), then frosted
    val (raw, kept) = behindPicture(slot, "glass:", r, content)
    val recorder = org.jetbrains.skia.PictureRecorder()
    val rc = recorder.beginRecording(r)
    if (g.frost > 0.5f) {
        val sigma = g.frost / 2f
        rc.saveLayer(r, org.jetbrains.skia.Paint().apply { imageFilter = org.jetbrains.skia.ImageFilter.makeBlur(sigma, sigma, org.jetbrains.skia.FilterTileMode.CLAMP) })
    }
    rc.drawPicture(raw)
    if (g.frost > 0.5f) rc.restore()
    val picture = recorder.finishRecordingAsPicture()
    if (!kept) raw.close()
    // A picture shader puts its tile (the recording's bounds) at (0, 0): move it back to where it was recorded.
    // (Passing the tile rectangle explicitly paints nothing on this Skia.)
    val behind = picture.makeShader(org.jetbrains.skia.FilterTileMode.DECAL, org.jetbrains.skia.FilterTileMode.DECAL, org.jetbrains.skia.FilterMode.LINEAR, org.jetbrains.skia.Matrix33.makeTranslate(r.left, r.top), null)
    val rr = g.rrect
    val m = g.mask
    val maskShader = if (rr == null && m != null) m.skiaImage().makeShader(org.jetbrains.skia.FilterTileMode.CLAMP, org.jetbrains.skia.FilterTileMode.CLAMP, org.jetbrains.skia.SamplingMode.LINEAR, null) else null
    val b = org.jetbrains.skia.RuntimeShaderBuilder(if (rr != null) (glassRRectEffect ?: return false) else effect)
    b.uniform("coordScale", 1f)
    b.uniform("coordOffset", 0f, 0f)
    b.uniform("center", g.centerX, g.centerY)
    b.uniform("rot", g.cos, g.sin)
    if (rr != null) {
        b.uniform("halfSize", rr[0], rr[1])
        b.uniform("cornerRadii", rr[2], rr[3], rr[4], rr[5])
        b.uniform("refractionHeight", g.bevel)
        b.uniform("refractionAmount", g.refraction)
        b.uniform("chromaticAberration", g.chromatic)
        b.uniform("saturation", g.saturation)
        b.uniform("lightDir", g.lightX, g.lightY)
        b.uniform("lightAmount", g.light)
    } else {
        b.uniform("maskOrigin", g.maskX, g.maskY)
        b.uniform("maskScale", g.maskSX, g.maskSY)
        b.uniform("bevel", g.bevel)
        b.uniform("refraction", g.refraction)
        b.uniform("dispersion", g.dispersion)
        b.uniform("lightDir", g.lightX, g.lightY)
        b.uniform("lightAmount", g.light)
        b.child("mask", maskShader!!)
    }
    b.uniform("highlight", g.highlight)
    b.uniform("rimWidth", g.rimWidth)
    b.uniform("glow", g.glow)
    b.child("content", behind)
    val lens = b.makeShader(null)
    drawIntoCanvas { c ->
        val paint = org.jetbrains.skia.Paint()
        paint.shader = lens
        c.nativeCanvas.drawRect(org.jetbrains.skia.Rect.makeLTRB(region.left, region.top, region.right, region.bottom), paint)
        paint.close()
    }
    lens.close(); behind.close(); maskShader?.close(); picture.close(); b.close()
    return true
}

actual val meshSupported: Boolean = true
