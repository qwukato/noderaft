// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import app.maket.platform.LinuxScreen
import app.maket.platform.openLink
import app.maket.ui.tr
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.Window
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import javax.swing.JComponent
import javax.swing.JDialog
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.SwingUtilities

actual val pluginWindowsApart: Boolean = true

/** How a plugin's page is shown: in the window itself or, where that can't be, in the browser. */
internal interface PageView { val view: JComponent; fun open(); fun close() }

/** The web view itself (JavaFX) with the page in it. Made and spoken to on JavaFX's own thread. */
internal class FxWeb(private val html: String, private val back: Color, private val got: (String) -> Unit) {
    private var web: javafx.scene.web.WebView? = null
    private val door = Door()
    /** How the page's alert(), confirm() and prompt() look. */
    var alert: (String) -> Unit = {}
    var confirm: (String) -> Boolean = { true }
    var prompt: (String, String) -> String? = { _, d -> d }

    /** What the page calls: `__out(text)`. */
    inner class Door { @Suppress("unused") fun out(s: String) = got(s) }

    fun run(js: String) = javafx.application.Platform.runLater { runCatching { web?.engine?.executeScript(js) } }

    fun scene(): javafx.scene.Scene {
        val v = javafx.scene.web.WebView(); web = v
        val e = v.engine
        v.isContextMenuEnabled = false
        val c = javafx.scene.paint.Color.rgb(back.red, back.green, back.blue)
        v.setPageFill(c)
        e.setOnAlert { m -> alert(m.data.orEmpty()) }
        e.setConfirmHandler { m -> confirm(m.orEmpty()) }
        e.setPromptHandler { p -> prompt(p.message.orEmpty(), p.defaultValue.orEmpty()) }
        e.setCreatePopupHandler { null }
        // (what the page says before the door is there waits for it)
        e.loadWorker.stateProperty().addListener { _, _, s ->
            if (s == javafx.concurrent.Worker.State.RUNNING || s == javafx.concurrent.Worker.State.SCHEDULED) return@addListener
            runCatching { (e.executeScript("window") as netscape.javascript.JSObject).setMember("__door", door); e.executeScript("window.__out=function(s){__door.out(s)};(window.__early||[]).splice(0).forEach(window.__out)") }
        }
        e.loadContent(html.replaceFirst("<script>", "<script>window.__early=[];window.__out=function(s){__early.push(s)};"), "text/html")
        return javafx.scene.Scene(v, c)
    }
    fun close() { runCatching { web?.engine?.load("about:blank") }; web = null }
}
/** The page asks where the pointer is (see page.js). */
internal const val ASKS_MOUSE = "{\"t\":\"mouse\"}"

/** A plugin's page inside the window beside the app's. */
internal class FxPage(private val window: PluginWindow, back: Color) : PageView {
    override val view = javafx.embed.swing.JFXPanel()
    private val web: FxWeb = FxWeb(window.shell(), back) { s -> if (s == ASKS_MOUSE) SwingUtilities.invokeLater { mouse() } else heard(s) }.apply {
        alert = { m -> JOptionPane.showMessageDialog(view, m, window.title, JOptionPane.PLAIN_MESSAGE) }
        confirm = { m -> JOptionPane.showConfirmDialog(view, m, window.title, JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION }
        prompt = { m, d -> JOptionPane.showInputDialog(view, m, d) }
    }
    private fun heard(s: String) = window.fromPage(s, web::run)
    /** Where the pointer is, counted from the page's corner. */
    private fun mouse() { val m = MouseInfo.getPointerInfo()?.location ?: return; val at = runCatching { view.locationOnScreen }.getOrNull() ?: return; web.run("window.__mouse(${m.x - at.x},${m.y - at.y},${m.x},${m.y})") }

    override fun open() = javafx.application.Platform.runLater { view.scene = web.scene() }
    override fun close() { window.gone(); javafx.application.Platform.runLater { web.close(); view.scene = null } }

    companion object {
        /** Whether the web view works on this computer: tried once. (Inside a window of Wayland's own it doesn't: see [HelperPage].) */
        val works: Boolean by lazy { !LinuxScreen.wayland && runCatching { javafx.embed.swing.JFXPanel(); javafx.application.Platform.setImplicitExit(false) }.onFailure { println("Web view: $it") }.isSuccess }
    }
}

/**
 * Where the web view can't be had, the page opens in the person's browser. A small server hands it over: on this computer only, by an
 * address nobody can guess, and only while the plugin runs.
 */
internal class BrowserPage(private val window: PluginWindow, back: Color, ink: Color) : PageView {
    private val key = java.util.UUID.randomUUID().toString()
    private val said = java.util.concurrent.LinkedBlockingQueue<String>()
    private val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), 0), 0)
    val address get() = "http://127.0.0.1:${server.address.port}/$key/"
    override val view: JPanel = JPanel(java.awt.GridBagLayout()).apply {
        background = back
        val box = javax.swing.Box.createVerticalBox()
        box.add(javax.swing.JLabel(tr("The plugin’s window is open in the browser", "Окно плагина открыто в браузере")).apply { foreground = ink; alignmentX = 0.5f })
        box.add(javax.swing.Box.createVerticalStrut(12))
        box.add(javax.swing.JButton(tr("Open it once more", "Открыть ещё раз")).apply { alignmentX = 0.5f; addActionListener { openLink(address) } })
        add(box)
    }

    override fun open() {
        server.executor = java.util.concurrent.Executors.newCachedThreadPool { Thread(it, "plugin page").apply { isDaemon = true } }
        fun answer(x: com.sun.net.httpserver.HttpExchange, body: String, type: String) { val b = body.encodeToByteArray(); x.responseHeaders["Content-Type"] = listOf("$type; charset=utf-8"); x.responseHeaders["Cache-Control"] = listOf("no-store"); x.sendResponseHeaders(200, b.size.toLong()); x.responseBody.use { it.write(b) } }
        val page = window.shell().replaceFirst("<script>", "<script>window.__q=Promise.resolve();window.__out=function(s){__q=__q.then(function(){return fetch('out',{method:'POST',body:s})})};(function next(){fetch('in').then(function(r){return r.json()}).then(function(l){l.forEach(function(s){(0,eval)(s)});next()},function(){setTimeout(next,1000)})})();")
        server.createContext("/$key/") { x ->
            runCatching {
                when (x.requestURI.path.substringAfterLast('/')) {
                    "out" -> { val s = x.requestBody.readBytes().decodeToString(); answer(x, "", "text/plain"); window.fromPage(s) { said += it } }
                    "in" -> { val l = ArrayList<String>(); said.poll(20, java.util.concurrent.TimeUnit.SECONDS)?.let { l += it; said.drainTo(l) }; answer(x, kotlinx.serialization.json.JsonArray(l.map { kotlinx.serialization.json.JsonPrimitive(it) }).toString(), "application/json") }
                    else -> answer(x, page, "text/html")
                }
            }
            x.close()
        }
        server.start()
        openLink(address)
    }
    override fun close() { window.gone(); server.stop(0) }
}

@Composable
actual fun PluginPage(window: PluginWindow, modifier: Modifier) = Box(modifier)

/** The app's own head of the window, drawn by Compose into a picture: it needs nothing of the graphics card and works in any window. */
@OptIn(ExperimentalComposeUiApi::class)
private class Head(private val content: @Composable () -> Unit) : JPanel() {
    private var scene: ImageComposeScene? = null
    private var picture: BufferedImage? = null
    private var scale = 0f
    private val clock = javax.swing.Timer(16) { step() }

    init {
        isOpaque = true
        val mouse = object : MouseAdapter() {
            private fun send(e: MouseEvent, t: PointerEventType, down: Boolean = false) { runCatching { scene?.sendPointerEvent(t, Offset(e.x * scale, e.y * scale), buttons = PointerButtons(isPrimaryPressed = down), button = if (t == PointerEventType.Press || t == PointerEventType.Release) PointerButton.Primary else null) }; step() }
            override fun mousePressed(e: MouseEvent) = send(e, PointerEventType.Press, true)
            override fun mouseReleased(e: MouseEvent) = send(e, PointerEventType.Release)
            override fun mouseMoved(e: MouseEvent) = send(e, PointerEventType.Move)
            override fun mouseEntered(e: MouseEvent) = send(e, PointerEventType.Enter)
            override fun mouseExited(e: MouseEvent) = send(e, PointerEventType.Exit)
        }
        addMouseListener(mouse); addMouseMotionListener(mouse)
    }

    private fun step() {
        val s = scene ?: return
        if (!s.hasInvalidations() && picture != null) return
        draw(s); repaint()
    }
    private fun draw(s: ImageComposeScene) {
        val image = s.render(System.nanoTime())
        val b = org.jetbrains.skia.Bitmap(); b.allocPixels(org.jetbrains.skia.ImageInfo(image.width, image.height, org.jetbrains.skia.ColorType.BGRA_8888, org.jetbrains.skia.ColorAlphaType.PREMUL))
        image.readPixels(b)
        val to = picture?.takeIf { it.width == image.width && it.height == image.height } ?: BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_ARGB_PRE).also { picture = it }
        b.readPixels()?.let { java.nio.ByteBuffer.wrap(it).order(java.nio.ByteOrder.LITTLE_ENDIAN).asIntBuffer().get((to.raster.dataBuffer as DataBufferInt).data) }
        b.close(); image.close()
    }
    override fun paintComponent(g: Graphics) {
        super.paintComponent(g)
        val k = (g as Graphics2D).deviceConfiguration?.defaultTransform?.scaleX?.toFloat() ?: 1f
        val w = (width * k).toInt(); val h = (height * k).toInt(); if (w <= 0 || h <= 0) return
        if (scene == null || k != scale || picture?.width != w || picture?.height != h) {
            scene?.close(); scale = k
            val s = ImageComposeScene(w, h, Density(k)) { content() }
            scene = s; draw(s); clock.start()
        }
        g.drawImage(picture, 0, 0, width, height, null)
    }
    fun close() { clock.stop(); scene?.close(); scene = null }
}

/** A window of the system's beside the app's: it can be dragged anywhere, over another screen too. */
@Composable
actual fun PluginApart(window: PluginWindow, canvas: androidx.compose.ui.geometry.Rect, onClose: () -> Unit, header: @Composable (drag: Modifier) -> Unit) {
    if (HelperPage.wanted) { HelperApart(window, onClose); return }
    val scheme = rememberUpdatedState(MaterialTheme.colorScheme); val type = MaterialTheme.typography; val shapes = MaterialTheme.shapes
    val owner = remember { Window.getWindows().firstOrNull { it.isShowing && it is java.awt.Frame } }
    val place = rememberUpdatedState(canvas)
    val latest = rememberUpdatedState(header); val end = rememberUpdatedState(onClose)
    var frame by remember { mutableStateOf<JDialog?>(null) }
    // Points of the screen, whatever size the interface has been given
    val zoom = remember(owner) { owner?.graphicsConfiguration?.defaultTransform?.scaleX?.toFloat() ?: 1f }
    // (Wayland lets nobody but itself place windows: there it has the system's own bar to be moved by)
    val own = !LinuxScreen.wayland
    val head = if (own) HEAD else 0; val edge = if (own) 1 else 0
    DisposableEffect(window) {
        val c = scheme.value; val back = Color(c.surface.toArgb())
        val d = JDialog(owner, window.title, java.awt.Dialog.ModalityType.MODELESS)
        d.isUndecorated = own
        d.background = back
        val page = if (FxPage.works) FxPage(window, back) else BrowserPage(window, back, Color(c.onSurface.toArgb()))
        val body = JPanel(BorderLayout()).apply { background = back; add(page.view, BorderLayout.CENTER) }
        val top = if (own) Head { MaterialTheme(scheme.value, shapes, type) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) { latest.value(Modifier) } } } else null
        if (top != null) {
            top.preferredSize = Dimension(px(window.width), HEAD)
            val drag = object : MouseAdapter() {
                private var grab: Point? = null
                override fun mousePressed(e: MouseEvent) { val at = MouseInfo.getPointerInfo().location; grab = Point(at.x - d.x, at.y - d.y) }
                override fun mouseDragged(e: MouseEvent) { val g = grab ?: return; val at = MouseInfo.getPointerInfo().location; d.setLocation(at.x - g.x, at.y - g.y) }
            }
            top.addMouseListener(drag); top.addMouseMotionListener(drag)
            body.border = Edge(Color(c.outlineVariant.toArgb())); body.add(top, BorderLayout.NORTH)
        }
        d.contentPane = body
        d.defaultCloseOperation = javax.swing.WindowConstants.DO_NOTHING_ON_CLOSE
        d.addWindowListener(object : java.awt.event.WindowAdapter() { override fun windowClosing(e: java.awt.event.WindowEvent) = end.value() })
        window.onCanvas = { x, y ->
            val v = runCatching { page.view.locationOnScreen }.getOrDefault(Point()); val o = runCatching { (owner as javax.swing.RootPaneContainer).contentPane.locationOnScreen }.getOrDefault(Point())
            Offset((v.x + x - o.x) * zoom - place.value.left, (v.y + y - o.y) * zoom - place.value.top)
        }
        window.covers = {
            runCatching {
                val o = (owner as javax.swing.RootPaneContainer).contentPane.locationOnScreen; val at = d.locationOnScreen
                androidx.compose.ui.geometry.Rect(Offset((at.x - o.x) * zoom - place.value.left, (at.y - o.y) * zoom - place.value.top), androidx.compose.ui.geometry.Size(d.width * zoom, d.height * zoom))
            }.getOrNull()
        }
        runCatching { page.open() }
        frame = d
        onDispose {
            page.close(); d.isVisible = false; d.dispose(); top?.close(); frame = null
            // Keys go to the design again
            SwingUtilities.invokeLater { owner?.let { o -> (o.mostRecentFocusOwner ?: o).requestFocus() } }
        }
    }
    LaunchedEffect(frame, window.width, window.height, window.at, window.shown) {
        val d = frame ?: return@LaunchedEffect
        val w = px(window.width) + edge * 2; val h = px(window.height) + head + edge * 2
        val first = !d.isVisible && d.width == 0
        if (!own) { (d.contentPane as JPanel).preferredSize = Dimension(w, h); d.pack() }
        else if (d.width != w || d.height != h) { d.setSize(w, h); runCatching { d.shape = RoundRectangle2D.Float(0f, 0f, w.toFloat(), h.toFloat(), ROUND, ROUND) } }
        val at = window.at
        if (own && (first || at != null)) {
            val o = (owner as? javax.swing.RootPaneContainer)?.contentPane?.takeIf { it.isShowing }?.locationOnScreen
            if (o == null) d.setLocationRelativeTo(owner)
            else {
                // Over the canvas, at its right side, where Figma puts them
                val c = Rectangle(o.x + (canvas.left / zoom).toInt(), o.y + (canvas.top / zoom).toInt(), (canvas.width / zoom).toInt(), (canvas.height / zoom).toInt())
                val x = if (at != null) c.x + at.first.toInt() else c.x + c.width - w - 16
                val y = if (at != null) c.y + at.second.toInt() else c.y + (c.height - h) / 2
                val s = owner.graphicsConfiguration.bounds
                d.setLocation(x.coerceIn(s.x, maxOf(s.x, s.x + s.width - w)), y.coerceIn(s.y, maxOf(s.y, s.y + s.height - h)))
            }
        }
        d.validate()
        if (window.shown != d.isVisible) d.isVisible = window.shown
    }
}
private const val HEAD = 48
private const val ROUND = 24f
private fun px(v: Float) = kotlin.math.round(v).toInt()

/** A thin line around the window that follows its round corners. */
private class Edge(private val color: Color) : javax.swing.border.AbstractBorder() {
    override fun getBorderInsets(c: java.awt.Component?) = java.awt.Insets(1, 1, 1, 1)
    override fun getBorderInsets(c: java.awt.Component?, i: java.awt.Insets) = i.apply { set(1, 1, 1, 1) }
    override fun paintBorder(c: java.awt.Component?, g: Graphics, x: Int, y: Int, w: Int, h: Int) {
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color; g2.draw(RoundRectangle2D.Float(x + 0.5f, y + 0.5f, w - 1f, h - 1f, ROUND, ROUND)); g2.dispose()
    }
}

actual fun warmPluginPages() { if (!HelperPage.wanted) FxPage.works }
