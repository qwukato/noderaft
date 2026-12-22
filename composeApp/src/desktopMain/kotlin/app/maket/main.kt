// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.maket.data.AppLifecycle
import app.maket.ui.theme.drawMaketTile
import kotlinx.coroutines.runBlocking
import java.awt.Dimension

private object MaketIcon : Painter() {
    override val intrinsicSize: Size = Size(256f, 256f)
    override fun DrawScope.onDraw() {
        drawMaketTile()
    }
}

/** A design file passed on the command line (double click on a .noderaft file). */
private fun readDesignArg(args: Array<String>): ByteArray? =
    args.firstOrNull { it.endsWith(".noderaft", ignoreCase = true) }?.let { runCatching { java.io.File(it).readBytes() }.getOrNull() }

/**
 * One Noderaft at a time: a second launch (say, opening another file) hands its file to the running app
 * over a local socket and quits, so two windows never write the same designs.
 */
private object SingleInstance {
    private const val PORT = 47822
    fun handOver(args: Array<String>): Boolean = runCatching {
        java.net.Socket().use { s ->
            s.connect(java.net.InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), PORT), 400)
            java.io.DataOutputStream(s.getOutputStream()).use { out ->
                val f = args.firstOrNull { it.endsWith(".noderaft", ignoreCase = true) }.orEmpty()
                out.writeUTF("NODERAFT-OPEN"); out.writeUTF(java.io.File(f).absolutePath.takeIf { f.isNotEmpty() }.orEmpty())
            }
        }
        true
    }.getOrDefault(false)

    fun listen(onOpen: (String) -> Unit) {
        val ss = runCatching { java.net.ServerSocket(PORT, 8, java.net.InetAddress.getLoopbackAddress()) }.getOrNull() ?: return
        Thread {
            while (!ss.isClosed) {
                val c = runCatching { ss.accept() }.getOrNull() ?: continue
                runCatching {
                    c.soTimeout = 2000
                    java.io.DataInputStream(c.getInputStream()).use { input ->
                        if (input.readUTF() == "NODERAFT-OPEN") onOpen(input.readUTF())
                    }
                }
                runCatching { c.close() }
            }
        }.apply { isDaemon = true; name = "noderaft-single" }.start()
    }
}

/** Set by the window so a second launch can bring it to the front. */
private var focusWindow: (() -> Unit)? = null

fun main(args: Array<String>) {
    if (SingleInstance.handOver(args)) return
    // (started here, the window carries the app's own class name: Linux docks find its icon by it)
    if (app.maket.platform.Os.linux) runCatching { java.awt.Toolkit.getDefaultToolkit() }
    readDesignArg(args)?.let { app.maket.ui.home.IncomingFiles.offer(it) }
    SingleInstance.listen { path ->
        java.awt.EventQueue.invokeLater {
            if (path.isNotEmpty()) runCatching { java.io.File(path).readBytes() }.getOrNull()?.let { app.maket.ui.home.IncomingFiles.offer(it) }
            focusWindow?.invoke()
        }
    }
    runApp()
}

private fun runApp() = application {
    // Opens as a normal floating window (about 80% of the screen), never covering it whole
    val screen = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
    val w = (screen.width * 0.82f).coerceAtMost(1440f)
    val h = (screen.height * 0.84f).coerceAtMost(940f)
    val windowState = rememberWindowState(
        placement = androidx.compose.ui.window.WindowPlacement.Floating,
        width = w.dp, height = h.dp, position = WindowPosition(Alignment.Center),
    )
    Window(
        onCloseRequest = {
            runBlocking { AppLifecycle.flush() }
            exitApplication()
        },
        title = "Noderaft",
        icon = MaketIcon,
        state = windowState,
        onKeyEvent = { app.maket.platform.WindowKeys.handler?.invoke(it) ?: false },
    ) {
        window.minimumSize = Dimension(480, 560)
        androidx.compose.runtime.DisposableEffect(window) {
            focusWindow = {
                if (windowState.isMinimized) windowState.isMinimized = false
                window.toFront(); window.requestFocus()
            }
            onDispose { focusWindow = null }
        }
        // Title bar in the app's colours (Windows 11), kept in step with the theme
        androidx.compose.runtime.DisposableEffect(window) {
            val restyle = { app.maket.platform.Dwm.style(window.windowHandle) }
            app.maket.platform.WindowChrome.apply = { java.awt.EventQueue.invokeLater(restyle) }
            restyle()
            onDispose { app.maket.platform.WindowChrome.apply = null }
        }
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalUriHandler provides object : androidx.compose.ui.platform.UriHandler {
                override fun openUri(uri: String) { app.maket.platform.openLink(uri) }
            },
        ) { App() }
    }
}
