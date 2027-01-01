// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height

actual val isDesktopPlatform: Boolean = true

actual val systemName: String = if (Os.windows) "Windows" else if (Os.mac) "macOS" else "Linux"

actual val supportsDynamicColor: Boolean get() = Os.windows || LinuxDesktop.accent != null

/** Linux desktops tell it in their own way: asked at the start and each time the window comes to the front. */
@Composable
actual fun systemDark(): Boolean {
    val own = androidx.compose.foundation.isSystemInDarkTheme()
    if (!Os.linux) return own
    val focused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    var dark by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(linuxDark) }
    androidx.compose.runtime.LaunchedEffect(focused) { withContext(Dispatchers.IO) { LinuxDesktop.dark() }?.let { dark = it } }
    return dark ?: own
}
private val linuxDark: Boolean? by lazy { LinuxDesktop.dark() }

actual fun updateFiles(): List<String> = if (Os.windows) listOf(".exe", ".msi") else listOfNotNull(LinuxDesktop.packageEnding)

actual fun nowMillis(): Long = System.currentTimeMillis()

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

private val dataDir: File by lazy {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    val home = System.getProperty("user.home")
    fun dirFor(name: String) = when {
        os.contains("win") -> File(System.getenv("APPDATA") ?: home, name)
        os.contains("mac") -> File(home, "Library/Application Support/$name")
        else -> File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotEmpty() } ?: "$home/.local/share", name.lowercase())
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

private val PHOTOS = listOf(".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp")

actual suspend fun pickImagesBytes(): List<ByteArray> = withContext(Dispatchers.IO) {
    chooseFiles(app.maket.ui.tr("Choose pictures", "Выберите изображения"), PHOTOS, several = true)
        .filter { it.length() <= 25_000_000 }.mapNotNull { runCatching { it.readBytes() }.getOrNull() }
}

actual suspend fun pickImageBytes(): ByteArray? = withContext(Dispatchers.IO) {
    chooseFiles(app.maket.ui.tr("Choose a picture", "Выберите изображение"), PHOTOS, several = false).firstOrNull()
        ?.takeIf { it.length() <= 25_000_000 }?.let { runCatching { it.readBytes() }.getOrNull() }
}

private var lastExportFile: File? = null

actual fun shareFile(fileName: String, bytes: ByteArray, mime: String): Boolean = false

actual fun openLastExport(): Boolean {
    val f = lastExportFile ?: return false
    if (Os.linux) return LinuxDesktop.show(f)
    return runCatching {
        val d = java.awt.Desktop.getDesktop()
        // Show the file in its folder where the system can; otherwise open the folder
        if (d.isSupported(java.awt.Desktop.Action.BROWSE_FILE_DIR)) d.browseFileDirectory(f) else d.open(f.parentFile)
        true
    }.getOrDefault(false)
}

/** Pictures go to Pictures, everything else to Downloads. */
private fun exportFolder(picture: Boolean): File {
    val home = File(System.getProperty("user.home"))
    val into = if (picture) (if (Os.linux) LinuxDesktop.pictures else null) ?: File(home, "Pictures") else (if (Os.linux) LinuxDesktop.downloads else null) ?: File(home, "Downloads")
    return File(if (into.exists()) into else home, "noderaft").apply { mkdirs() }
}

actual val canShare: Boolean get() = false
actual fun shareLastExport(): Boolean = false
actual fun cores(): Int = Runtime.getRuntime().availableProcessors()

actual fun keepFile(path: String, fileName: String, mime: String): String? = runCatching {
    val home = File(System.getProperty("user.home"))
    val films = (if (Os.linux) LinuxDesktop.videos else null) ?: File(home, if (System.getProperty("os.name").startsWith("Mac")) "Movies" else "Videos")
    val dir = if (mime.startsWith("video/") && films.isDirectory) File(films, "noderaft").apply { mkdirs() } else exportFolder(mime.startsWith("image/"))
    // (what was saved before stays)
    var to = File(dir, fileName); var k = 2
    while (to.exists()) to = File(dir, fileName.substringBeforeLast('.') + " ${k++}." + fileName.substringAfterLast('.'))
    // (a system whose language can't write this name in its own letters still gets the file)
    runCatching { java.nio.file.Files.move(File(path).toPath(), to.toPath()) }.onFailure { File(path).inputStream().use { i -> java.io.FileOutputStream(to).use { i.copyTo(it) } } }
    lastExportFile = to
    to.absolutePath.replace(home.absolutePath, "~")
}.onFailure { println("keep: $it") }.getOrNull()

actual fun handOverPath(fileName: String): String = File(exportFolder(false), fileName).absolutePath

actual fun handOver(path: String, mime: String): String? {
    lastExportFile = File(path)
    return path.replace(System.getProperty("user.home"), "~")
}

actual fun exportFile(fileName: String, bytes: ByteArray, mime: String): String? = try {
    val home = File(System.getProperty("user.home"))
    val f = File(exportFolder(mime.startsWith("image/")), fileName)
    f.writeBytes(bytes)
    lastExportFile = f
    f.absolutePath.replace(home.absolutePath, "~")
} catch (e: Throwable) {
    null
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Desktop uses Esc, handled by the screens' key handlers.
}

/** A computer has no such gesture. The tests have: they play it on the newest of [DesktopBack.taken]. */
class DesktopBack(val move: (Float, Boolean) -> Unit, val cancel: () -> Unit, val back: () -> Unit) {
    companion object { val taken = ArrayList<DesktopBack>() }
}

@Composable
actual fun PlatformBackGesture(enabled: Boolean, onMove: (Float, Boolean) -> Unit, onCancel: () -> Unit, onBack: () -> Unit) {
    val move by androidx.compose.runtime.rememberUpdatedState(onMove); val cancel by androidx.compose.runtime.rememberUpdatedState(onCancel); val back by androidx.compose.runtime.rememberUpdatedState(onBack)
    androidx.compose.runtime.DisposableEffect(enabled) {
        val own = if (enabled) DesktopBack({ p, r -> move(p, r) }, { cancel() }, { back() }) else null
        if (own != null) DesktopBack.taken += own
        onDispose { if (own != null) DesktopBack.taken -= own }
    }
}

@Composable
/** A computer has no wallpaper palette, but it may have an accent colour: the lavender scheme turned to its hue. */
actual fun dynamicColorScheme(dark: Boolean): ColorScheme? =
    androidx.compose.runtime.remember(dark) { (Dwm.accent() ?: LinuxDesktop.accent)?.let { app.maket.ui.theme.accentScheme(it, dark) } }

private fun bundled(prefix: String): FontFamily {
    fun load(name: String, weight: FontWeight): androidx.compose.ui.text.font.Font? {
        val bytes = Thread.currentThread().contextClassLoader?.getResourceAsStream("fonts/$name")?.use { it.readBytes() }
            ?: object {}.javaClass.getResourceAsStream("/fonts/$name")?.use { it.readBytes() }
            ?: return null
        return Font(identity = "noderaft-$name", data = bytes, weight = weight)
    }
    val fonts = listOfNotNull(
        load("$prefix-Regular.ttf", FontWeight.Normal), load("$prefix-Medium.ttf", FontWeight.Medium),
        load("$prefix-SemiBold.ttf", FontWeight.SemiBold), load("$prefix-Bold.ttf", FontWeight.Bold),
    )
    return if (fonts.isEmpty()) FontFamily.Default else FontFamily(fonts)
}

private val roboto: FontFamily by lazy { bundled("GoogleSans") }
private val oneFont: FontFamily by lazy { bundled("NoderaftOne") }

actual fun oneFontFamily(): FontFamily = oneFont

actual fun appFontFamily(): FontFamily = roboto

actual fun platformHaptic(kind: app.maket.ui.Haptic) {
    // No vibration motor on PC.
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

actual suspend fun pickAnyFile(mimeTypes: List<String>): Pair<String, ByteArray>? = pickAny(false).firstOrNull()

actual suspend fun pickAnyFiles(mimeTypes: List<String>): List<Pair<String, ByteArray>> = pickAny(true)

private suspend fun pickAny(several: Boolean): List<Pair<String, ByteArray>> = kotlinx.coroutines.withContext(ioDispatcher) {
    chooseFiles(app.maket.ui.tr("Open", "Открыть"), emptyList(), several).mapNotNull { f -> runCatching { f.name to f.readBytes() }.getOrNull() }
}

@androidx.compose.runtime.Composable
actual fun DialogNoDim() {}

@androidx.compose.runtime.Composable
actual fun deviceCornerRadius(): androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(28f)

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
                val shown = runCatching { openLink(LivePreviewServer.url()) }.getOrDefault(false)
                if (!shown) runCatching {
                    val f = java.io.File.createTempFile("noderaft-preview", ".html")
                    f.writeText(html)
                    openLink(f.toURI().toString())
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
    // The setup .exe is fetched here (with progress) and started; it closes the app itself to update it. On Linux the
    // new package or AppImage takes this one's place. Anything else is a page: the browser shows it
    val ending = url.substringAfterLast('.', "").takeIf { it.equals("exe", true) || it in listOf("AppImage", "deb", "rpm") } ?: return openLink(url)
    val folder = if (ending == "AppImage") System.getenv("APPIMAGE")?.let { File(it).absoluteFile.parentFile } else null
    val file = withContext(Dispatchers.IO) {
        runCatching {
            val f = File(folder ?: File(System.getProperty("java.io.tmpdir")), if (ending.equals("exe", true)) "noderaft-setup.exe" else ".noderaft-update.$ending")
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
    if (Os.linux) {
        val next = withContext(Dispatchers.IO) { LinuxDesktop.install(file).also { runCatching { file.delete() } } }
            ?: return openLink("https://github.com/${app.maket.AppInfo.REPO}/releases/latest")
        runCatching { app.maket.data.AppLifecycle.flush() }
        LinuxDesktop.startLater(next)
        kotlin.system.exitProcess(0)
    }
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
actual val resizeVerticalPointer: androidx.compose.ui.input.pointer.PointerIcon =
    androidx.compose.ui.input.pointer.PointerIcon(java.awt.Cursor(java.awt.Cursor.N_RESIZE_CURSOR))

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

actual fun clipboardHtml(): String? = runCatching {
    val t = java.awt.Toolkit.getDefaultToolkit().systemClipboard.getContents(null) ?: return null
    val kinds = t.transferDataFlavors.filter { it.isMimeTypeEqual("text/html") }
    // As a text when it is given as one, otherwise as bytes (some programs give only those)
    for (k in kinds.filter { it.representationClass == String::class.java }) (t.getTransferData(k) as? String)?.takeIf { "(figma)" in it }?.let { return it }
    for (k in kinds.filter { it.isRepresentationClassInputStream }.take(4)) {
        val b = (t.getTransferData(k) as? java.io.InputStream)?.use { it.readBytes() } ?: continue
        val s = String(b, if (b.size > 1 && (b[0] == 0.toByte() || b[1] == 0.toByte())) Charsets.UTF_16 else Charsets.UTF_8)
        if ("(figma)" in s) return s
    }
    kinds.firstOrNull { it.representationClass == String::class.java }?.let { t.getTransferData(it) as? String }
}.getOrNull()

actual fun putClipboard(html: String, text: String): Boolean = runCatching {
    val page = java.awt.datatransfer.DataFlavor("text/html;class=java.lang.String;charset=Unicode")
    val parts = arrayOf(java.awt.datatransfer.DataFlavor.fragmentHtmlFlavor, java.awt.datatransfer.DataFlavor.allHtmlFlavor, page, java.awt.datatransfer.DataFlavor.stringFlavor)
    java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(object : java.awt.datatransfer.Transferable {
        override fun getTransferDataFlavors() = parts
        override fun isDataFlavorSupported(f: java.awt.datatransfer.DataFlavor) = parts.any { it.equals(f) }
        override fun getTransferData(f: java.awt.datatransfer.DataFlavor): Any = if (f.isMimeTypeEqual("text/html")) html else if (f == java.awt.datatransfer.DataFlavor.stringFlavor) text else throw java.awt.datatransfer.UnsupportedFlavorException(f)
    }, null)
    true
}.getOrDefault(false)

/** Windows keeps it for its Start menu; on Linux nobody does. */
actual fun systemTimeInApp(): Long? {
    if (!Os.windows) return null
    val p = ProcessBuilder("reg", "query", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\UserAssist\\{CEBFF5CD-ACE2-4F4F-9178-9926F41749EA}\\Count").redirectError(ProcessBuilder.Redirect.DISCARD).start()
    p.outputStream.close()
    val text = p.inputStream.bufferedReader().readText()
    if (!p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) { p.destroyForcibly(); return null }
    // (the app was called Maket and Makeit before)
    return app.maket.data.userAssistMillis(text) { n -> Regex("(?i)(^|[\\\\/.])(noderaft|makeit|maket)\\.exe$").containsMatchIn(n) }.takeIf { it > 0 }
}

actual fun askSystemTime(): Boolean = false

actual val countsTime: Boolean = false
