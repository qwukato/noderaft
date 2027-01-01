// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import androidx.compose.ui.input.key.type
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.CoroutineDispatcher

/** True on PC (Windows / macOS / Linux). */
expect val isDesktopPlatform: Boolean

/** What draws the window on a computer ("OPENGL", "DIRECT3D", "Wayland · name of the card"): shown in About, for reports. */
var graphicsUsed = ""

/** The system the app runs on, as people call it: Android, iOS, Windows, macOS, Linux. */
expect val systemName: String

/** Whether the system is in its dark theme now (kept up to date while the app is open). */
@Composable
expect fun systemDark(): Boolean

/** The endings of the release files this installation updates from, best first; empty = it can't update itself. */
expect fun updateFiles(): List<String>

/** Dynamic color: the wallpaper on Android 12+, the accent colour on Windows and on Linux desktops that have one. */
expect val supportsDynamicColor: Boolean

expect fun nowMillis(): Long

expect val ioDispatcher: CoroutineDispatcher

/** Directory where documents and settings are stored. */
expect fun appDataDir(): String

expect fun readTextFile(path: String): String?

expect fun writeTextFile(path: String, text: String)

expect fun deleteFile(path: String)

/** File names (not paths) inside [dir]. */
expect fun listFileNames(dir: String): List<String>

expect fun decodeImage(bytes: ByteArray): ImageBitmap?

expect fun encodePng(bitmap: ImageBitmap): ByteArray

/**
 * Draws [draw] into a [width] × [height] image with the GPU, where effects need it (Liquid Glass, blurs on Android);
 * null when the platform draws them on a plain bitmap anyway (desktop) or can't here.
 */
expect fun renderAccelerated(width: Int, height: Int, draw: (androidx.compose.ui.graphics.Canvas) -> Unit): ImageBitmap?

/**
 * A picture made in two steps: [draw] runs now (texts and fonts belong to the main thread), and what is returned turns it
 * into pixels, on any thread. That second part is the long one.
 */
expect fun sketch(width: Int, height: Int, draw: (androidx.compose.ui.graphics.Canvas) -> Unit): () -> ImageBitmap

/** Lets the user choose an image. Returns encoded image bytes, already downscaled if needed. */
expect suspend fun pickImageBytes(): ByteArray?

/** Several pictures at once (Figma's "Place image" with many files); empty when cancelled. */
expect suspend fun pickImagesBytes(): List<ByteArray>

/** Saves an exported file somewhere the user can find it. Returns a human readable location or null on failure. */
expect fun exportFile(fileName: String, bytes: ByteArray, mime: String): String?

/** Hands a file to the system share sheet (Telegram, mail…). False where there is none (desktop). */
expect fun shareFile(fileName: String, bytes: ByteArray, mime: String): Boolean

/** Opens the file saved by the last [exportFile] (its folder on desktop). False if there's nothing to open. */
expect fun openLastExport(): Boolean

/** Gives what was saved last to another app, where the system has a way to ([canShare]). */
expect fun shareLastExport(): Boolean
expect val canShare: Boolean

/** A finished file goes to where the person looks for such things (films and pictures to the gallery); says where, or null. */
expect fun keepFile(path: String, fileName: String, mime: String): String?

/** How many things this computer or phone does at once. */
expect fun cores(): Int

/** Adds a gaussian blur to the paint (used for drop shadows). Returns false if the platform canvas can't blur. */
expect fun applyBlur(paint: Paint, radius: Float): Boolean

/**
 * Draws a soft drop shadow of [path] with the platform's native blur if available.
 * Returns false when the caller has to fall back to an approximation.
 */
expect fun drawNativeShadow(canvas: androidx.compose.ui.graphics.Canvas, path: androidx.compose.ui.graphics.Path, color: androidx.compose.ui.graphics.Color, blur: Float, dx: Float, dy: Float): Boolean

@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

/**
 * "Back" that can be watched while the finger is down: [onMove] gets how far it has gone (0..1) and whether it came from
 * the right edge, [onCancel] is called when it is taken back. Where the system doesn't tell, only [onBack] is called.
 */
@Composable
expect fun PlatformBackGesture(enabled: Boolean, onMove: (Float, Boolean) -> Unit, onCancel: () -> Unit, onBack: () -> Unit)

/** Wallpaper based scheme on Android 12+, null elsewhere. */
@Composable
expect fun dynamicColorScheme(dark: Boolean): ColorScheme?

/** App UI font family (bundled Roboto on desktop, system Roboto on Android). */
expect fun appFontFamily(): FontFamily

/** The face of the One UI kit: Figtree with Commissioner's Cyrillic, which match One UI Sans letter for letter in width. */
expect fun oneFontFamily(): FontFamily

/** Short vibration feedback. */
expect fun platformHaptic(kind: app.maket.ui.Haptic)


/**
 * Draws [content] through a gaussian blur of [radius] (Figma units: sigma = radius / 2).
 * [bounds] limits the offscreen layer (world units), [pixelScale] is world → device pixels.
 * Returns false when the platform can't blur here (content is not drawn then).
 */
expect fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBlurredLayer(
    bounds: androidx.compose.ui.geometry.Rect,
    radius: Float,
    pixelScale: Float,
    slot: BackdropSlot? = null,
    /** A background blur: only what is inside [bounds] is blurred, its edge pixels carried on (no dark rim from beyond). */
    clampEdges: Boolean = false,
    content: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
): Boolean

/**
 * Lets a blurred / glass layer keep the recording of what is behind it from one frame to the next: when [key] (what
 * lies behind, compared with ==) is the same as last time for this [id], [content] isn't drawn again — the picture
 * on screen is exactly the same, only cheaper.
 */
class BackdropSlot(
    val id: String,
    val key: Any,
    /** While the view is being zoomed: a recording made at nearly this size will do; a sharp one follows when it stops. */
    val loose: Boolean = false,
)

/**
 * Paints Liquid Glass over [region] (world units): [content] is what is behind the layer, drawn in world coordinates;
 * it is frosted, bent through the rim described by [glass] and lit. The caller clips to the layer's shape.
 * Returns false when the platform can't run the shader here (content is not drawn then).
 */
expect fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlassLayer(
    region: androidx.compose.ui.geometry.Rect,
    glass: GlassSpec,
    pixelScale: Float,
    slot: BackdropSlot? = null,
    content: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
): Boolean


/** Downloads [url]; null on any error. Runs on the IO dispatcher. */
expect suspend fun httpGet(url: String): ByteArray?

/** Reads a file picked by the user (fonts and archives): name + bytes, or null if cancelled. */
expect suspend fun pickAnyFile(mimeTypes: List<String>): Pair<String, ByteArray>?

/** Several files at once (name and bytes each); empty when cancelled. */
expect suspend fun pickAnyFiles(mimeTypes: List<String>): List<Pair<String, ByteArray>>

/** Lists the entries of a zip archive as (name, bytes). */
expect fun unzip(bytes: ByteArray): List<Pair<String, ByteArray>>

expect fun readBinaryFile(path: String): ByteArray?
expect fun writeBinaryFile(path: String, bytes: ByteArray)

/** Builds a font from file bytes; [key] must be unique per file. */
/** [variable]: a font with a weight axis, set to [weight]. */
expect fun fontFromBytes(key: String, bytes: ByteArray, weight: Int, italic: Boolean, variable: Boolean = false): androidx.compose.ui.text.font.Font?

/** Inside a Dialog: turns off the platform's own dim, the sheet draws its own scrim. */
@androidx.compose.runtime.Composable
expect fun DialogNoDim()

/** Radius of the screen's own rounded corners (Android 12+ reports it), so floating panels can match the device. */
@androidx.compose.runtime.Composable
expect fun deviceCornerRadius(): androidx.compose.ui.unit.Dp

/**
 * Glyph outlines of one line of text (origin at the baseline start), for "Text to vector" / Flatten.
 * Null when the platform can't produce outlines for this font.
 */
expect fun textRunPath(
    text: String, family: FontFamily?, weight: Int, italic: Boolean, size: Float, letterSpacing: Float,
): androidx.compose.ui.graphics.Path?

/** The filled outline of a stroke along [path] (Figma "Outline stroke"). cap: 0 butt, 1 round, 2 square; join: 0 miter, 1 round, 2 bevel. */
expect fun strokeOutline(path: androidx.compose.ui.graphics.Path, width: Float, cap: Int, join: Int): androidx.compose.ui.graphics.Path?

/** Shows an HTML page (WebView on Android; a hand-off to the browser on desktop). */
@androidx.compose.runtime.Composable
expect fun HtmlPreview(html: String, modifier: androidx.compose.ui.Modifier)

/** GET a URL as text (for the update check); null on any failure. */
expect suspend fun httpGetText(url: String): String?

/**
 * Gets an update: on Android downloads the APK (reporting 0..1) and opens the system installer; on a computer
 * downloads the new version, puts it in place and starts it; on an iPhone opens the release's page.
 */
expect suspend fun downloadAndInstall(url: String, onProgress: (Float) -> Unit): Boolean

/** Raw DEFLATE (for short share codes). */
expect fun deflateBytes(data: ByteArray): ByteArray

/** Undoes [deflateBytes]; null if the data is broken. */
expect fun inflateBytes(data: ByteArray): ByteArray?

/** Colours what the system draws around the app: the window title bar (Windows 11), the status bar (iPhone). No-op elsewhere. */
expect fun onWindowColors(background: Long, foreground: Long, dark: Boolean)

/** A Noderaft on another device in the same Wi-Fi. */
class LanPeer(val id: String, val name: String, val address: String, val port: Int)

/** Answers requests from other devices (only while the link is open). */
interface LanHost {
    suspend fun handle(cmd: String, body: String?): String?
}

/** Phone ⇄ computer over the local network: discovery and a tiny request protocol. */
expect object Lan {
    fun start(deviceName: String, handler: LanHost)
    fun stop()
    suspend fun discover(timeoutMs: Int): List<LanPeer>
    suspend fun request(peer: LanPeer, cmd: String, body: String? = null): String?
    /** This device's local IPv4 addresses (to connect by address when discovery can't). */
    fun addresses(): List<String>
    /** The port this device listens on while the link is open. */
    val port: Int
}

/** This device's name as others will see it. */
expect fun deviceName(): String

/** Android: lets broadcast packets in while the link is open. No-op on desktop. */
expect fun wifiLink(on: Boolean)


/** Shortcuts for key presses that reach the desktop window itself (nothing inside had focus). */
object WindowKeys {
    var handler: ((androidx.compose.ui.input.key.KeyEvent) -> Boolean)? = null

    /** A key nobody inside took: Esc closes the window on top (a sheet, a dialog), everything else is the screen's. */
    fun press(e: androidx.compose.ui.input.key.KeyEvent): Boolean {
        if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && latinKey(e) == androidx.compose.ui.input.key.Key.Escape && app.maket.ui.components.Modals.closeTop()) return true
        return handler?.invoke(e) ?: false
    }
}

/** The ↔ cursor for dragging panel edges (desktop). */
expect val resizeHorizontalPointer: androidx.compose.ui.input.pointer.PointerIcon
expect val resizeVerticalPointer: androidx.compose.ui.input.pointer.PointerIcon

/**
 * The mouse is pressed against the left or the right edge of the screens with nowhere further to go: it is put to the other side, as in
 * Figma. How far that was, px (0: it isn't at an edge, or can't be moved here).
 */
expect fun wrapMouse(): Float
/** Whether the system lets an app put the mouse somewhere else (Wayland doesn't). */
expect val canWrapMouse: Boolean

/** Mouse pointers beyond Compose's own four (a computer has them; elsewhere the ordinary one). */
enum class MousePointer { EW, NS, NWSE, NESW, MOVE, ROTATE }
expect fun mousePointer(kind: MousePointer): androidx.compose.ui.input.pointer.PointerIcon

/** The key by its place on a Latin keyboard: shortcuts work the same while a Russian (or another) layout is on. */
expect fun latinKey(e: androidx.compose.ui.input.key.KeyEvent): androidx.compose.ui.input.key.Key

/** Pictures waiting in the system clipboard (a screenshot, an image copied in a browser, picture files), PNG or as they were. */
expect fun clipboardPictures(): List<ByteArray>

/** A file dragged onto the window from outside. */
class DroppedFile(val name: String, val read: () -> ByteArray?, val copyTo: (String) -> Boolean, /** Where it lies, if it is a whole folder. */ val folder: String? = null)

/** Files dragged from outside and dropped here; the place is within this element, in pixels. */
expect fun androidx.compose.ui.Modifier.onFilesDropped(action: (List<DroppedFile>, androidx.compose.ui.geometry.Offset) -> Unit): androidx.compose.ui.Modifier

/** Reads pixels of [bitmap] as ARGB, also from a GPU-only bitmap (which Android can't read directly). */
/** A new bitmap from ARGB pixels (row by row). */
expect fun imageFromArgb(width: Int, height: Int, pixels: IntArray): ImageBitmap?

expect fun readPixelsArgb(bitmap: androidx.compose.ui.graphics.ImageBitmap, out: IntArray, x: Int, y: Int, w: Int, h: Int)

/** Whether the screen canvas can draw a mesh of coloured triangles (Android 10 and later, always on a computer). */
expect val meshSupported: Boolean

/**
 * Triangles with a colour at each corner ([pos]: x, y pairs, [indices]: three corners each), multiplied by [picture] at the
 * places [tex] (in its pixels) if there is one. [replace]: they replace what is under them instead of lying over it.
 */
expect fun drawMesh(canvas: androidx.compose.ui.graphics.Canvas, pos: FloatArray, tex: FloatArray?, colors: IntArray, indices: ShortArray, picture: MeshPicture?, replace: Boolean)

/**
 * [bitmap] ready to be worn by triangles, made once: the graphics card keeps it from frame to frame instead of being sent it
 * anew by every call. [close] as soon as it isn't needed (a frame of a video); a still picture's may be left to the collector.
 */
expect class MeshPicture(bitmap: ImageBitmap) {
    fun close()
}

/** Asks [url] with [headers] of ours: the answer's code and what came with it. Null when nobody answers. */
expect suspend fun httpAsk(url: String, headers: Map<String, String>): Pair<Int, ByteArray>?

/** The page (HTML) waiting in the system clipboard, if there is one: Figma keeps what was copied in it that way. */
expect fun clipboardHtml(): String?

/** The last [n] bytes of a file as text. */
expect fun fileEnd(path: String, n: Int): String?

/** How long this app has been in front since it was first installed, if the system counts it and tells (ms). */
expect fun systemTimeInApp(): Long?

/** Android tells it only once the person allows it: opens the place where they do. False where there is nothing to ask. */
expect fun askSystemTime(): Boolean

/** The system counts the time in front of each app, and may be asked for it. */
expect val countsTime: Boolean

/** Opens a file to be written piece by piece (its folder is made). */
expect fun fileSink(path: String): app.maket.figma.ByteSink

/** Where a file to be given to the user is written first, and [handOver]: gives it to them — the share sheet on a phone, a folder on a computer. Returns where it is ("" when it was shared), or null. */
expect fun handOverPath(fileName: String): String
expect fun handOver(path: String, mime: String): String?

expect fun encodeJpeg(bitmap: ImageBitmap, quality: Int): ByteArray

/** Lays texts out by itself, away from the screen: the screen's own fonts can't serve two threads at once (the app closes). */
expect fun freshFontResolver(): androidx.compose.ui.text.font.FontFamily.Resolver

/** Puts a page and, for programs that don't take one, a plain text into the system clipboard. False when it doesn't take them. */
expect fun putClipboard(html: String, text: String): Boolean

/** Where something painted before stands now: [k] times its size, moved by [x] and [y] pixels. */
class Moved(val k: Float, val x: Float, val y: Float)

/**
 * Shows its content moved as [at] says. While [heavy] says there is much in it, the content is kept as one picture that is only
 * moved and scaled, instead of being painted for every frame. [margin]: how far beyond its box the content is painted, in shares of it.
 */
expect fun androidx.compose.ui.Modifier.stillPicture(margin: Float, heavy: () -> Boolean, at: () -> Moved): androidx.compose.ui.Modifier

/** A small web server for programs of this device (or, with [start]'s `lan`, of the same network): see [app.maket.mcp.Mcp]. */
expect object LocalWeb {
    /** There can be one on this device. */
    val here: Boolean
    /** [handle] gets a POST's path, its Origin and its body: null — not found, "" — nothing to say. The port it has got; 0 — it couldn't start. */
    fun start(port: Int, lan: Boolean, handle: suspend (path: String, origin: String?, body: String) -> String?): Int
    fun stop()
}

/**
 * [content] sharp at [from] and blurred by [radius] at [to], made by the system as one effect: each of [levels] (shares of the radius, 0 first,
 * 1 last) is seen most at its own share of the way. False: not here, it has to be put together from layers.
 */
expect fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFadingBlur(
    bounds: androidx.compose.ui.geometry.Rect, radius: Float, levels: FloatArray, from: androidx.compose.ui.geometry.Offset, to: androidx.compose.ui.geometry.Offset, pixelScale: Float,
    content: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
): Boolean
