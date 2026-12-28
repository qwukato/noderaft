// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.onKeyEvent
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

/** A design file on the command line (double click on a .noderaft file, "Open with" on a .fig one). */
private fun designArg(args: Array<String>): String? = args.firstOrNull { a -> listOf(".noderaft", ".fig", ".zip", ".js").any { a.endsWith(it, ignoreCase = true) } }

private fun readDesignArg(args: Array<String>): ByteArray? =
    designArg(args)?.let { runCatching { java.io.File(it).readBytes() }.getOrNull() }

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
                val f = designArg(args).orEmpty()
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
    if (System.getenv("NODERAFT_PAGE") != null) { app.maket.plugins.pluginPageProgram(); return }
    System.getenv("NODERAFT_START")?.let { StartAt.words = it.split(' ', ',').filter(String::isNotEmpty).toSet() }
    if (SingleInstance.handOver(args)) return
    // (the video library refuses to work once the whole app, designs and photos included, has grown past its own limit)
    System.setProperty("org.bytedeco.javacpp.maxphysicalbytes", "0")
    app.maket.platform.LinuxScreen.prepare()
    // (started here, the window carries the app's own class name: Linux docks find its icon by it)
    if (app.maket.platform.Os.linux) runCatching { java.awt.Toolkit.getDefaultToolkit() }
    readDesignArg(args)?.let { app.maket.ui.home.IncomingFiles.offer(it, java.io.File(designArg(args).orEmpty()).name) }
    SingleInstance.listen { path ->
        java.awt.EventQueue.invokeLater {
            if (path.isNotEmpty()) runCatching { java.io.File(path).readBytes() }.getOrNull()?.let { app.maket.ui.home.IncomingFiles.offer(it, java.io.File(path).name) }
            focusWindow?.invoke()
        }
    }
    app.maket.platform.Warmup.start()
    app.maket.platform.LayoutGuard.install()
    if (app.maket.platform.LinuxScreen.wayland) runWayland() else runApp()
}

/**
 * The app in a window of Wayland's own (see LinuxScreen): an ordinary Swing frame that Compose paints into, sharp at any
 * scale of the screen.
 */
private fun runWayland() = java.awt.EventQueue.invokeLater {
    val frame = javax.swing.JFrame("Noderaft")
    val screen = frame.graphicsConfiguration.bounds
    frame.size = Dimension((screen.width * 0.82f).coerceAtMost(1440f).toInt(), (screen.height * 0.84f).coerceAtMost(940f).toInt())
    frame.minimumSize = Dimension(480, 560)
    frame.setLocationRelativeTo(null)
    frame.iconImage = MaketIcon.toAwtImage(androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr, Size(256f, 256f))
    frame.defaultCloseOperation = javax.swing.WindowConstants.DO_NOTHING_ON_CLOSE
    frame.addWindowListener(object : java.awt.event.WindowAdapter() {
        override fun windowClosing(e: java.awt.event.WindowEvent) {
            runBlocking { AppLifecycle.flush() }
            frame.dispose()
            kotlin.system.exitProcess(0)
        }
    })
    val panel = androidx.compose.ui.awt.ComposePanel()
    panel.setContent {
        // (keys nobody in the window took)
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().onKeyEvent { app.maket.platform.WindowKeys.press(it) }) { WithLinks { Measured { App() } } }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            repeat(5) { androidx.compose.runtime.withFrameNanos { } }
            app.maket.platform.LinuxScreen.shown()
        }
    }
    frame.contentPane.add(panel)
    focusWindow = { frame.toFront(); frame.requestFocus() }
    frame.isVisible = true
    panel.requestFocusInWindow()
    // (once the window is really on the screen)
    java.awt.EventQueue.invokeLater {
        runCatching { app.maket.platform.WaylandGpu.take(frame) }
            .onSuccess { println("Graphics: Wayland, ${app.maket.platform.WaylandGpu.name}"); app.maket.platform.graphicsUsed = "Wayland · ${app.maket.platform.WaylandGpu.name}" }
            .onFailure { it.printStackTrace(); app.maket.platform.LinuxScreen.restart("x11") }
    }
}

/** NODERAFT_FPS=1: draws without a pause and says how many pictures a second that makes (for checks). */
@androidx.compose.runtime.Composable
private fun Measured(content: @androidx.compose.runtime.Composable () -> Unit) {
    if (System.getenv("NODERAFT_FPS") == null) { content(); return }
    val tick = androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        var from = 0L; var n = 0
        while (true) androidx.compose.runtime.withFrameNanos { t ->
            tick.longValue = t
            val now = System.nanoTime(); n++
            if (now - from > 1_000_000_000L) { if (from != 0L) println("fps: " + (n * 1e9 / (now - from)).toInt()); from = now; n = 0 }
        }
    }
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        content()
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { drawRect(Color.Red, size = Size(4f + tick.longValue / 16_000_000 % 60, 3f)) }
    }
}

@androidx.compose.runtime.Composable
private fun WithLinks(content: @androidx.compose.runtime.Composable () -> Unit) = androidx.compose.runtime.CompositionLocalProvider(
    androidx.compose.ui.platform.LocalUriHandler provides object : androidx.compose.ui.platform.UriHandler {
        override fun openUri(uri: String) { app.maket.platform.openLink(uri) }
    },
    content = content,
)

private fun runApp() = application {
    // Opens as a normal floating window (about 80% of the screen), never covering it whole
    val screen = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
    val grow = androidx.compose.runtime.remember {
        app.maket.platform.LinuxScreen.x11Scale(java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration.defaultTransform.scaleX.toFloat())
    }
    val w = (screen.width * 0.82f).coerceAtMost(1440f * grow)
    val h = (screen.height * 0.84f).coerceAtMost(940f * grow)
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
        onKeyEvent = { app.maket.platform.WindowKeys.press(it) },
    ) {
        window.minimumSize = Dimension((480 * grow).toInt().coerceAtMost(screen.width), (560 * grow).toInt().coerceAtMost(screen.height))
        androidx.compose.runtime.DisposableEffect(window) {
            focusWindow = {
                if (windowState.isMinimized) windowState.isMinimized = false
                window.toFront(); window.requestFocus()
            }
            onDispose { focusWindow = null }
        }
        androidx.compose.runtime.LaunchedEffect(window) {
            repeat(10) { androidx.compose.runtime.withFrameNanos { } }
            val api = window.renderApi.toString()
            app.maket.platform.graphicsUsed = api
            println("Graphics: $api")
            // Skia found no way to the graphics card through X11: Wayland's own windows may have one
            if (app.maket.platform.Os.linux && "SOFTWARE" in api && app.maket.platform.LinuxScreen.asked.isEmpty() && !System.getenv("WAYLAND_DISPLAY").isNullOrEmpty()) app.maket.platform.LinuxScreen.restart("wayland")
        }
        // Title bar in the app's colours (Windows 11), kept in step with the theme
        androidx.compose.runtime.DisposableEffect(window) {
            val restyle = { app.maket.platform.Dwm.style(window.windowHandle) }
            app.maket.platform.WindowChrome.apply = { java.awt.EventQueue.invokeLater(restyle) }
            restyle()
            onDispose { app.maket.platform.WindowChrome.apply = null }
        }
        // A Linux screen whose scale Java doesn't know: everything in the window grows by what is missing
        val d = androidx.compose.ui.platform.LocalDensity.current
        val grown = androidx.compose.runtime.remember(d) { androidx.compose.ui.unit.Density(d.density * grow, d.fontScale) }
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides grown) { WithLinks { Measured { App() } } }
    }
}
