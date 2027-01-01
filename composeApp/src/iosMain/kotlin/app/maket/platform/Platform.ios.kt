// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package app.maket.platform

import androidx.compose.ui.input.key.key
import androidx.compose.material3.ColorScheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.maket.ui.Haptic
import app.maket.ui.tr
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.readValue
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.setValue
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice
import platform.UIKit.UIDocumentInteractionController
import platform.UIKit.UIDocumentInteractionControllerDelegateProtocol
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import platform.UIKit.UISelectionFeedbackGenerator
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController
import platform.WebKit.WKNavigation
import platform.WebKit.WKNavigationAction
import platform.WebKit.WKNavigationActionPolicy
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKNavigationTypeOther
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy
import kotlin.coroutines.resume

actual val isDesktopPlatform: Boolean = false

actual val systemName: String = "iOS"

actual val supportsDynamicColor: Boolean = false

@Composable
actual fun systemDark(): Boolean = androidx.compose.foundation.isSystemInDarkTheme()

actual fun updateFiles(): List<String> = emptyList()

actual fun nowMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

// ------------------------------------------------------------------------------------------------------- files

internal fun ByteArray.toNSData(): NSData = if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }

internal fun NSData.toBytes(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

private fun folder(path: String): String {
    NSFileManager.defaultManager.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)
    return path
}

private val dataDir: String by lazy {
    folder((NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String) + "/Noderaft")
}

actual fun appDataDir(): String = dataDir

actual fun readBinaryFile(path: String): ByteArray? = NSData.dataWithContentsOfFile(path)?.toBytes()

actual fun writeBinaryFile(path: String, bytes: ByteArray) {
    folder(path.substringBeforeLast('/'))
    bytes.toNSData().writeToFile(path, atomically = true)
}

actual fun readTextFile(path: String): String? = readBinaryFile(path)?.decodeToString()

actual fun writeTextFile(path: String, text: String) = writeBinaryFile(path, text.encodeToByteArray())

actual fun deleteFile(path: String) { NSFileManager.defaultManager.removeItemAtPath(path, error = null) }

actual fun listFileNames(dir: String): List<String> =
    NSFileManager.defaultManager.contentsOfDirectoryAtPath(dir, error = null)?.mapNotNull { it as? String } ?: emptyList()

// --------------------------------------------------------------------------------------------- windows and sheets

/** The window on screen. */
internal fun mainWindow(): UIWindow? {
    // (tests run as a bare program: there is no application, and asking it anything ends the process)
    if (platform.Foundation.NSBundle.mainBundle.bundleIdentifier == null) return null
    val windows = UIApplication.sharedApplication.connectedScenes.mapNotNull { it as? UIWindowScene }.flatMap { s -> s.windows.mapNotNull { it as? UIWindow } }
    return windows.firstOrNull { it.isKeyWindow() } ?: windows.firstOrNull()
}

/** The controller the user looks at now: system sheets open over it. */
internal fun topController(): UIViewController? {
    var c = mainWindow()?.rootViewController ?: return null
    while (true) c = c.presentedViewController ?: return c
}

internal fun onMain(block: () -> Unit) = dispatch_async(dispatch_get_main_queue(), block)

// -------------------------------------------------------------------------------------------- saving and sharing

private var lastExport: String? = null

/**
 * Exports go to the app's own folder in Files (On My iPhone › Noderaft); pictures are also added to Photos, if the
 * user allows it (the system asks once).
 */
actual fun exportFile(fileName: String, bytes: ByteArray, mime: String): String? {
    val docs = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).firstOrNull() as? String ?: return null
    val path = docs + "/" + fileName.replace('/', '-')
    val data = bytes.toNSData()
    if (!data.writeToFile(path, atomically = true)) return null
    lastExport = path
    val photos = (mime == "image/png" || mime == "image/gif" || mime == "image/jpeg") && saveToPhotos(data)
    return if (photos) tr("Photos and Files › Noderaft", "Фото и Файлы › Noderaft") else tr("Files › Noderaft", "Файлы › Noderaft")
}

actual val canShare: Boolean get() = false
actual fun shareLastExport(): Boolean = false
actual fun cores(): Int = 2
actual fun keepFile(path: String, fileName: String, mime: String): String? = readBinaryFile(path)?.let { exportFile(fileName, it, mime) }

private var preview: UIDocumentInteractionController? = null
private val previewDelegate = object : NSObject(), UIDocumentInteractionControllerDelegateProtocol {
    override fun documentInteractionControllerViewControllerForPreview(controller: UIDocumentInteractionController): UIViewController = topController() ?: UIViewController()
}

actual fun openLastExport(): Boolean {
    val path = lastExport ?: return false
    onMain {
        val c = UIDocumentInteractionController.interactionControllerWithURL(NSURL.fileURLWithPath(path))
        c.delegate = previewDelegate
        preview = c
        // A format the system can't show (.noderaft, code) goes to the share menu instead
        if (!c.presentPreviewAnimated(true)) share(path)
    }
    return true
}

actual fun shareFile(fileName: String, bytes: ByteArray, mime: String): Boolean {
    val path = folder(NSTemporaryDirectory().trimEnd('/') + "/shared") + "/" + fileName.replace('/', '-')
    if (!bytes.toNSData().writeToFile(path, atomically = true)) return false
    onMain { share(path) }
    return true
}

actual fun handOverPath(fileName: String): String = folder(NSTemporaryDirectory().trimEnd('/') + "/shared") + "/" + fileName.replace('/', '-')

actual fun handOver(path: String, mime: String): String? { onMain { share(path) }; return "" }

actual fun fileSink(path: String): app.maket.figma.ByteSink {
    folder(path.substringBeforeLast('/'))
    val f = platform.posix.fopen(path, "wb") ?: throw app.maket.figma.PackError("no place for the file")
    return object : app.maket.figma.ByteSink {
        override fun write(b: ByteArray, from: Int, len: Int) {
            if (len > 0) b.usePinned { if (platform.posix.fwrite(it.addressOf(from), 1.convert(), len.convert(), f).toLong() != len.toLong()) throw app.maket.figma.PackError("no room for the file") }
        }
        override fun close() { platform.posix.fclose(f) }
    }
}

private fun share(path: String) {
    val top = topController() ?: return
    val sheet = UIActivityViewController(activityItems = listOf(NSURL.fileURLWithPath(path)), applicationActivities = null)
    // On an iPad the menu points at something: the middle of the bottom edge
    sheet.popoverPresentationController?.let { p ->
        p.sourceView = top.view
        p.sourceRect = top.view.bounds.useContents { CGRectMake(size.width / 2.0, size.height - 80.0, 1.0, 1.0) }
    }
    top.presentViewController(sheet, animated = true, completion = null)
}

// ------------------------------------------------------------------------------------------------------ network

private suspend fun fetch(url: String, headers: Map<String, String> = emptyMap(), seconds: Double = 20.0): ByteArray? = suspendCancellableCoroutine { co ->
    val u = NSURL.URLWithString(url)
    if (u == null) co.resume(null)
    else {
        val request = NSMutableURLRequest(uRL = u).apply { setTimeoutInterval(seconds); headers.forEach { (k, v) -> setValue(v, forHTTPHeaderField = k) } }
        val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
            val code = (response as? NSHTTPURLResponse)?.statusCode?.toInt() ?: 0
            if (code !in 200..299) println("network: ${url.substringBefore('?')}: ${error?.let { "${it.domain} ${it.code} ${it.localizedDescription}" } ?: "answer $code"}")
            if (co.isActive) co.resume(if (code in 200..299) data?.toBytes() else null)
        }
        co.invokeOnCancellation { task.cancel() }
        task.resume()
    }
}

actual suspend fun httpGet(url: String): ByteArray? = withContext(ioDispatcher) { fetch(url) }

actual suspend fun httpGetText(url: String): String? =
    withContext(ioDispatcher) { fetch(url, mapOf("Accept" to "application/vnd.github+json", "User-Agent" to "noderaft-app"), 10.0)?.decodeToString() }

/** Apps on an iPhone can't replace themselves: the release's page opens, the new .ipa installs the way this one did. */
actual suspend fun downloadAndInstall(url: String, onProgress: (Float) -> Unit): Boolean {
    val u = NSURL.URLWithString(url) ?: return false
    onMain { UIApplication.sharedApplication.openURL(u, options = emptyMap<Any?, Any>(), completionHandler = null) }
    return true
}

actual fun deviceName(): String = UIDevice.currentDevice.name

actual fun wifiLink(on: Boolean) {
    // The screen stays on while the link is open: a sleeping iPhone closes its connections
    onMain { UIApplication.sharedApplication.idleTimerDisabled = on }
}

// ------------------------------------------------------------------------------------------------ look and touch

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    androidx.compose.ui.backhandler.BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun PlatformBackGesture(enabled: Boolean, onMove: (Float, Boolean) -> Unit, onCancel: () -> Unit, onBack: () -> Unit) = PlatformBackHandler(enabled, onBack)

@Composable
actual fun dynamicColorScheme(dark: Boolean): ColorScheme? = null

private fun bundled(prefix: String): FontFamily {
    fun load(name: String, weight: FontWeight): androidx.compose.ui.text.font.Font? {
        val path = NSBundle.mainBundle.pathForResource(name, ofType = "ttf") ?: return null
        val bytes = readBinaryFile(path) ?: return null
        return androidx.compose.ui.text.platform.Font(identity = "noderaft-$name", data = bytes, weight = weight)
    }
    val fonts = listOfNotNull(
        load("$prefix-Regular", FontWeight.Normal), load("$prefix-Medium", FontWeight.Medium),
        load("$prefix-SemiBold", FontWeight.SemiBold), load("$prefix-Bold", FontWeight.Bold),
    )
    return if (fonts.isEmpty()) FontFamily.Default else FontFamily(fonts)
}

private val googleSans: FontFamily by lazy { bundled("GoogleSans") }
private val oneFont: FontFamily by lazy { bundled("NoderaftOne") }

actual fun oneFontFamily(): FontFamily = oneFont

actual fun appFontFamily(): FontFamily = googleSans

private val soft by lazy { UIImpactFeedbackGenerator(style = UIImpactFeedbackStyle.UIImpactFeedbackStyleSoft) }
private val light by lazy { UIImpactFeedbackGenerator(style = UIImpactFeedbackStyle.UIImpactFeedbackStyleLight) }
private val medium by lazy { UIImpactFeedbackGenerator(style = UIImpactFeedbackStyle.UIImpactFeedbackStyleMedium) }
private val rigid by lazy { UIImpactFeedbackGenerator(style = UIImpactFeedbackStyle.UIImpactFeedbackStyleRigid) }
private val steps by lazy { UISelectionFeedbackGenerator() }
private val results by lazy { UINotificationFeedbackGenerator() }

actual fun platformHaptic(kind: Haptic) = onMain {
    when (kind) {
        Haptic.TICK -> steps.selectionChanged()
        Haptic.CLICK -> light.impactOccurredWithIntensity(0.6)
        Haptic.TOGGLE_ON -> rigid.impactOccurredWithIntensity(0.7)
        Haptic.TOGGLE_OFF -> soft.impactOccurredWithIntensity(0.6)
        Haptic.LONG_PRESS, Haptic.DRAG_START -> medium.impactOccurred()
        Haptic.GESTURE_THRESHOLD -> rigid.impactOccurredWithIntensity(0.6)
        Haptic.GESTURE_END -> soft.impactOccurredWithIntensity(0.5)
        Haptic.CONFIRM -> results.notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
        Haptic.REJECT -> results.notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeError)
    }
}

@Composable
actual fun DialogNoDim() {}

/**
 * The screen's own corners. iOS has no public call for them, but the inset at the top tells the generation of the
 * screen: 20 = a home button and square corners, 44–50 = a notch, 51 and more = the island.
 */
@Composable
actual fun deviceCornerRadius(): Dp {
    val top = remember { mainWindow()?.safeAreaInsets?.useContents { top } ?: 0.0 }
    val pad = UIDevice.currentDevice.model.contains("iPad")
    return when {
        pad -> 24.dp
        top <= 24.0 -> 28.dp
        top < 46.0 -> 40.dp
        top < 51.0 -> 47.dp
        top < 61.0 -> 55.dp
        else -> 62.dp
    }
}

/** The status bar's clock and icons are light on a dark app and dark on a light one. */
internal var darkBars = false
    private set
internal var barsChanged: (() -> Unit)? = null

actual fun onWindowColors(background: Long, foreground: Long, dark: Boolean) {
    if (darkBars == dark) return
    darkBars = dark
    barsChanged?.invoke()
}

actual val resizeHorizontalPointer: androidx.compose.ui.input.pointer.PointerIcon = androidx.compose.ui.input.pointer.PointerIcon.Default
actual val resizeVerticalPointer: androidx.compose.ui.input.pointer.PointerIcon = androidx.compose.ui.input.pointer.PointerIcon.Default

/** The user's own page in a web view: scripts on, links stay where they are, an edit keeps the place it was scrolled to. */
private class PageDelegate : NSObject(), WKNavigationDelegateProtocol {
    var shown: String? = null
    private var y = 0.0

    fun show(view: WKWebView, html: String) {
        if (shown == html) return
        y = if (shown == null) 0.0 else view.scrollView.contentOffset.useContents { this.y }
        shown = html
        view.loadHTMLString(html, baseURL = NSURL.URLWithString("https://preview.noderaft.local/"))
    }

    override fun webView(webView: WKWebView, decidePolicyForNavigationAction: WKNavigationAction, decisionHandler: (WKNavigationActionPolicy) -> Unit) {
        decisionHandler(if (decidePolicyForNavigationAction.navigationType == WKNavigationTypeOther) WKNavigationActionPolicy.WKNavigationActionPolicyAllow else WKNavigationActionPolicy.WKNavigationActionPolicyCancel)
    }

    override fun webView(webView: WKWebView, didFinishNavigation: WKNavigation?) {
        if (y > 0.0) webView.evaluateJavaScript("window.scrollTo(0, $y)", completionHandler = null)
    }
}

/**
 * For views of the system's own among ours. The app draws itself a little smaller than its points (see App.kt), and Compose counts
 * such a view's place by that measure: here it is told the screen's own, or the view would stand beside its place and be larger than it.
 */
@Composable
internal fun InOwnPoints(modifier: androidx.compose.ui.Modifier, content: @Composable () -> Unit) {
    val own = androidx.compose.ui.unit.Density(platform.UIKit.UIScreen.mainScreen.scale.toFloat(), androidx.compose.ui.platform.LocalDensity.current.fontScale)
    androidx.compose.foundation.layout.Box(modifier) { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides own) { content() } }
}

@Composable
actual fun HtmlPreview(html: String, modifier: androidx.compose.ui.Modifier) {
    val pages = remember { PageDelegate() }
    InOwnPoints(modifier) {
        androidx.compose.ui.viewinterop.UIKitView(
            factory = { WKWebView(frame = CGRectZero.readValue(), configuration = WKWebViewConfiguration()).apply { navigationDelegate = pages } },
            update = { pages.show(it, html) },
            modifier = androidx.compose.ui.Modifier.fillMaxSize(),
        )
    }
}

actual fun mousePointer(kind: MousePointer): androidx.compose.ui.input.pointer.PointerIcon = androidx.compose.ui.input.pointer.PointerIcon.Default

actual fun latinKey(e: androidx.compose.ui.input.key.KeyEvent): androidx.compose.ui.input.key.Key = e.key

actual fun clipboardPictures(): List<ByteArray> = emptyList()

actual fun androidx.compose.ui.Modifier.onFilesDropped(action: (List<DroppedFile>, androidx.compose.ui.geometry.Offset) -> Unit): androidx.compose.ui.Modifier = this

actual suspend fun httpAsk(url: String, headers: Map<String, String>): Pair<Int, ByteArray>? = withContext(ioDispatcher) {
    suspendCancellableCoroutine { co ->
        val u = NSURL.URLWithString(url)
        if (u == null) co.resume(null)
        else {
            val request = NSMutableURLRequest(uRL = u).apply { setTimeoutInterval(180.0); headers.forEach { (k, v) -> setValue(v, forHTTPHeaderField = k) } }
            val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, _ ->
                val code = (response as? NSHTTPURLResponse)?.statusCode?.toInt() ?: 0
                if (co.isActive) co.resume(if (code == 0) null else code to (data?.toBytes() ?: ByteArray(0)))
            }
            co.invokeOnCancellation { task.cancel() }
            task.resume()
        }
    }
}

actual fun clipboardHtml(): String? =
    platform.UIKit.UIPasteboard.generalPasteboard.dataForPasteboardType("public.html")?.toBytes()?.decodeToString()

actual fun putClipboard(html: String, text: String): Boolean = runCatching {
    platform.UIKit.UIPasteboard.generalPasteboard.setItems(listOf(mapOf<Any?, Any?>("public.html" to html, "public.utf8-plain-text" to text)))
    true
}.getOrDefault(false)

actual fun fileEnd(path: String, n: Int): String? = readBinaryFile(path)?.let { b -> b.decodeToString(maxOf(0, b.size - n), b.size) }

actual fun systemTimeInApp(): Long? = null

actual fun askSystemTime(): Boolean = false

actual val countsTime: Boolean = false

actual fun wrapMouse(): Float = 0f
actual val canWrapMouse: Boolean = false
