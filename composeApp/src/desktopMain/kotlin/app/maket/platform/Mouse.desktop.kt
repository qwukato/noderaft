// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import java.awt.Cursor
import java.awt.datatransfer.DataFlavor
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File

private val pointers = HashMap<MousePointer, PointerIcon>()

actual fun mousePointer(kind: MousePointer): PointerIcon = pointers.getOrPut(kind) {
    PointerIcon(
        when (kind) {
            MousePointer.EW -> Cursor(Cursor.E_RESIZE_CURSOR)
            MousePointer.NS -> Cursor(Cursor.N_RESIZE_CURSOR)
            MousePointer.NWSE -> Cursor(Cursor.NW_RESIZE_CURSOR)
            MousePointer.NESW -> Cursor(Cursor.NE_RESIZE_CURSOR)
            MousePointer.MOVE -> Cursor(Cursor.MOVE_CURSOR)
            MousePointer.ROTATE -> runCatching { rotateCursor() }.getOrNull() ?: Cursor(Cursor.HAND_CURSOR)
        },
    )
}

/** A bent arrow: no system has one of its own. */
private fun rotateCursor(): Cursor? {
    val kit = java.awt.Toolkit.getDefaultToolkit()
    val size = kit.getBestCursorSize(32, 32)
    if (size.width < 16 || size.height < 16) return null
    val img = BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON)
    val k = size.width / 32.0
    g.scale(k, k)
    fun draw(w: Float, c: java.awt.Color) {
        g.color = c
        g.stroke = java.awt.BasicStroke(w, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND)
        g.draw(java.awt.geom.Arc2D.Double(8.0, 8.0, 16.0, 16.0, 50.0, 260.0, java.awt.geom.Arc2D.OPEN))
        g.draw(java.awt.geom.Path2D.Double().apply { moveTo(16.0, 6.0); lineTo(21.2, 9.8); lineTo(17.2, 14.6) })
    }
    draw(4.6f, java.awt.Color.WHITE); draw(2.2f, java.awt.Color.BLACK)
    g.dispose()
    return kit.createCustomCursor(img, java.awt.Point(size.width / 2, size.height / 2), "rotate")
}

private val robot by lazy { runCatching { java.awt.Robot() }.getOrNull() }
private var wrapFails = false

// (X11 windows on a Wayland desktop can't move the real pointer either)
actual val canWrapMouse: Boolean get() = !wrapFails && !LinuxScreen.wayland && !(Os.linux && !System.getenv("WAYLAND_DISPLAY").isNullOrEmpty())

actual fun wrapMouse(): Float = runCatching {
    if (!canWrapMouse) return 0f
    val info = java.awt.MouseInfo.getPointerInfo() ?: return 0f
    val p = info.location; val conf = info.device.defaultConfiguration; val b = conf.bounds
    val right = p.x >= b.x + b.width - 2; val left = p.x <= b.x + 1
    if (!right && !left) return 0f
    // Another screen begins there: the mouse just goes on to it
    val beyond = if (right) b.x + b.width + 2 else b.x - 3
    if (java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any { it.defaultConfiguration.bounds.contains(beyond, p.y) }) return 0f
    val to = if (right) b.x + 4 else b.x + b.width - 5
    (robot ?: return 0f).mouseMove(to, p.y)
    val now = java.awt.MouseInfo.getPointerInfo()?.location ?: return 0f
    if (kotlin.math.abs(now.x - to) > b.width / 4) { wrapFails = true; return 0f }
    ((to - p.x) * conf.defaultTransform.scaleX).toFloat()
}.getOrDefault(0f)

private const val CYRILLIC = "йцукенгшщзхъфывапролджэячсмитьбюё"
private const val LATIN = "qwertyuiop[]asdfghjkl;'zxcvbnm,.`"

actual fun latinKey(e: KeyEvent): Key {
    val n = e.nativeKeyEvent as? java.awt.event.KeyEvent ?: return e.key
    // Windows and macOS give the Latin key themselves; Linux gives the letter of the layout that is on
    val ch = when {
        n.extendedKeyCode ushr 24 == 1 -> (n.extendedKeyCode and 0xFFFFFF).toChar()
        n.keyCode == 0 && n.keyChar != java.awt.event.KeyEvent.CHAR_UNDEFINED -> n.keyChar
        else -> return e.key
    }.lowercaseChar()
    val i = CYRILLIC.indexOf(ch)
    if (i < 0) return e.key
    return when (val c = LATIN[i]) {
        '[' -> Key.LeftBracket; ']' -> Key.RightBracket; ';' -> Key.Semicolon; '\'' -> Key.Apostrophe
        ',' -> Key.Comma; '.' -> Key.Period; '`' -> Key.Grave
        else -> Key(java.awt.event.KeyEvent.getExtendedKeyCodeForChar(c.code))
    }
}

private val PICTURES = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")

actual fun clipboardPictures(): List<ByteArray> = runCatching {
    val t = java.awt.Toolkit.getDefaultToolkit().systemClipboard.getContents(null) ?: return emptyList()
    if (t.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
        val files = (t.getTransferData(DataFlavor.javaFileListFlavor) as List<*>).filterIsInstance<File>().filter { it.extension.lowercase() in PICTURES }
        if (files.isNotEmpty()) return files.take(40).map { it.readBytes() }
    }
    if (!t.isDataFlavorSupported(DataFlavor.imageFlavor)) return emptyList()
    val img = t.getTransferData(DataFlavor.imageFlavor) as? java.awt.Image ?: return emptyList()
    val b = img as? BufferedImage ?: BufferedImage(img.getWidth(null), img.getHeight(null), BufferedImage.TYPE_INT_ARGB).also { it.createGraphics().apply { drawImage(img, 0, 0, null); dispose() } }
    listOf(ByteArrayOutputStream().also { javax.imageio.ImageIO.write(b, "png", it) }.toByteArray())
}.getOrDefault(emptyList())

@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
actual fun Modifier.onFilesDropped(action: (List<DroppedFile>, Offset) -> Unit): Modifier = composed {
    val latest = rememberUpdatedState(action)
    val origin = remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current.density
    val target = remember(density) {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean = runCatching {
                val files = (event.awtTransferable.getTransferData(DataFlavor.javaFileListFlavor) as List<*>).filterIsInstance<File>().filter { it.exists() }
                val at = (event.nativeEvent as? java.awt.dnd.DropTargetDropEvent)?.location
                if (files.isEmpty()) return false
                latest.value(
                    files.map { f -> DroppedFile(f.name, { runCatching { f.readBytes() }.getOrNull() }, { to -> runCatching { File(to).parentFile?.mkdirs(); f.copyTo(File(to), true) }.isSuccess }, f.path.takeIf { f.isDirectory }) },
                    if (at == null) Offset.Unspecified else Offset(at.x * density, at.y * density) - origin.value,
                )
                true
            }.getOrDefault(false)
        }
    }
    onGloballyPositioned { origin.value = it.positionInRoot() }.dragAndDropTarget(
        shouldStartDragAndDrop = { runCatching { it.awtTransferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor) }.getOrDefault(false) }, target = target,
    )
}
