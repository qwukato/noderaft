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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposePanel
import androidx.compose.ui.graphics.toArgb
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Rectangle
import java.awt.Window
import javax.swing.JDialog
import javax.swing.JPanel
import javax.swing.SwingUtilities

actual val pluginWindowsApart: Boolean = true

/** The web view (JavaFX) of one plugin's window. It has a thread of its own, everything about it happens there. */
internal class FxPage(private val window: PluginWindow, private val back: Color) {
    val panel = javafx.embed.swing.JFXPanel()
    private var view: javafx.scene.web.WebView? = null
    private val door = Door()

    /** What the page calls: `__out(text)`. */
    inner class Door { @Suppress("unused") fun out(s: String) { window.fromPage(s, ::run) } }

    private fun run(js: String) = javafx.application.Platform.runLater { runCatching { view?.engine?.executeScript(js) } }

    fun open() = javafx.application.Platform.runLater {
        val v = javafx.scene.web.WebView(); view = v
        val e = v.engine
        v.isContextMenuEnabled = false
        val c = javafx.scene.paint.Color.rgb(back.red, back.green, back.blue)
        v.setPageFill(c)
        e.setOnAlert { m -> javax.swing.JOptionPane.showMessageDialog(panel, m.data, window.title, javax.swing.JOptionPane.PLAIN_MESSAGE) }
        e.setConfirmHandler { m -> javax.swing.JOptionPane.showConfirmDialog(panel, m, window.title, javax.swing.JOptionPane.OK_CANCEL_OPTION, javax.swing.JOptionPane.PLAIN_MESSAGE) == javax.swing.JOptionPane.OK_OPTION }
        e.setPromptHandler { p -> javax.swing.JOptionPane.showInputDialog(panel, p.message, p.defaultValue) }
        e.setCreatePopupHandler { null }
        // (the door has to be there before the page's own scripts: the shell asks for it when the first message comes)
        e.loadWorker.stateProperty().addListener { _, _, s ->
            if (s == javafx.concurrent.Worker.State.RUNNING || s == javafx.concurrent.Worker.State.SCHEDULED) return@addListener
            runCatching { (e.executeScript("window") as netscape.javascript.JSObject).setMember("__door", door); e.executeScript("window.__out=function(s){__door.out(s)};(window.__early||[]).splice(0).forEach(window.__out)") }
        }
        e.loadContent(window.shell().replaceFirst("<script>", "<script>window.__early=[];window.__out=function(s){__early.push(s)};"), "text/html")
        panel.scene = javafx.scene.Scene(v, c)
    }

    fun close() { window.gone(); javafx.application.Platform.runLater { runCatching { view?.engine?.load("about:blank") }; view = null; panel.scene = null } }

    companion object {
        init { javafx.application.Platform.setImplicitExit(false) }
    }
}

@Composable
actual fun PluginPage(window: PluginWindow, modifier: Modifier) = Box(modifier)

/** A window of the system's beside the app's: it can be dragged anywhere, over another screen too. */
@Composable
actual fun PluginApart(window: PluginWindow, canvas: androidx.compose.ui.geometry.Rect, onClose: () -> Unit, header: @Composable (drag: Modifier) -> Unit) {
    val scheme = MaterialTheme.colorScheme; val type = MaterialTheme.typography; val shapes = MaterialTheme.shapes
    val owner = remember { Window.getWindows().firstOrNull { it.isShowing && it is java.awt.Frame } }
    val back = Color(scheme.surface.toArgb())
    val latest = androidx.compose.runtime.rememberUpdatedState(header)
    var frame by remember { mutableStateOf<JDialog?>(null) }
    // Points of the screen, whatever size the interface has been given
    val zoom = remember(owner) { owner?.graphicsConfiguration?.defaultTransform?.scaleX?.toFloat() ?: 1f }
    fun px(v: Float) = kotlin.math.round(v).toInt()
    DisposableEffect(window) {
        val d = JDialog(owner, window.title, java.awt.Dialog.ModalityType.MODELESS)
        d.isUndecorated = true
        d.background = back
        val page = FxPage(window, back)
        val top = ComposePanel()
        top.preferredSize = Dimension(px(window.width), HEAD)
        var grab: Point? = null
        val drag = object : java.awt.event.MouseAdapter() {
            override fun mousePressed(e: java.awt.event.MouseEvent) { val at = MouseInfo.getPointerInfo().location; grab = Point(at.x - d.x, at.y - d.y) }
            override fun mouseDragged(e: java.awt.event.MouseEvent) { val g = grab ?: return; val at = MouseInfo.getPointerInfo().location; d.setLocation(at.x - g.x, at.y - g.y) }
        }
        top.setContent {
            MaterialTheme(scheme, shapes, type) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) { latest.value(Modifier) } }
        }
        val body = JPanel(BorderLayout()).apply { background = back; border = Edge(Color(scheme.outlineVariant.toArgb())); add(top, BorderLayout.NORTH); add(page.panel, BorderLayout.CENTER) }
        d.contentPane = body
        d.defaultCloseOperation = javax.swing.WindowConstants.DO_NOTHING_ON_CLOSE
        d.addWindowListener(object : java.awt.event.WindowAdapter() { override fun windowClosing(e: java.awt.event.WindowEvent) = onClose() })
        top.components.forEach { it.addMouseListener(drag); it.addMouseMotionListener(drag) }
        fun deep(c: java.awt.Container) { for (k in c.components) { k.addMouseListener(drag); k.addMouseMotionListener(drag); if (k is java.awt.Container) deep(k) } }
        SwingUtilities.invokeLater { deep(top) }
        page.open()
        frame = d
        onDispose {
            page.close(); d.isVisible = false; d.dispose(); top.dispose(); frame = null
            // Keys go to the design again
            SwingUtilities.invokeLater { owner?.let { o -> (o.mostRecentFocusOwner ?: o).requestFocus() } }
        }
    }
    LaunchedEffect(frame, window.width, window.height, window.at, window.shown) {
        val d = frame ?: return@LaunchedEffect
        val w = px(window.width) + 2; val h = px(window.height) + HEAD + 2
        val first = !d.isVisible && d.width == 0
        if (d.width != w || d.height != h) {
            d.setSize(w, h)
            runCatching { d.shape = java.awt.geom.RoundRectangle2D.Float(0f, 0f, w.toFloat(), h.toFloat(), ROUND, ROUND) }
        }
        val at = window.at
        if (first || at != null) {
            val o = (owner as? javax.swing.RootPaneContainer)?.contentPane?.takeIf { it.isShowing }?.locationOnScreen
            if (o == null) d.setLocationRelativeTo(owner)
            else {
                // Over the canvas, at its right side, where Figma puts them
                val c = Rectangle(o.x + (canvas.left / zoom).toInt(), o.y + (canvas.top / zoom).toInt(), (canvas.width / zoom).toInt(), (canvas.height / zoom).toInt())
                val x = if (at != null) c.x + at.first.toInt() else c.x + c.width - w - 16
                val y = if (at != null) c.y + at.second.toInt() else c.y + (c.height - h) / 2
                val s = d.graphicsConfiguration.bounds
                d.setLocation(x.coerceIn(s.x, maxOf(s.x, s.x + s.width - w)), y.coerceIn(s.y, maxOf(s.y, s.y + s.height - h)))
            }
        }
        d.validate()
        if (window.shown != d.isVisible) d.isVisible = window.shown
    }
}
private const val HEAD = 48
private const val ROUND = 24f

/** A thin line around the window that follows its round corners. */
private class Edge(private val color: Color) : javax.swing.border.AbstractBorder() {
    override fun getBorderInsets(c: java.awt.Component?) = java.awt.Insets(1, 1, 1, 1)
    override fun getBorderInsets(c: java.awt.Component?, i: java.awt.Insets) = i.apply { set(1, 1, 1, 1) }
    override fun paintBorder(c: java.awt.Component?, g: java.awt.Graphics, x: Int, y: Int, w: Int, h: Int) {
        val g2 = g.create() as java.awt.Graphics2D
        g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color; g2.draw(java.awt.geom.RoundRectangle2D.Float(x + 0.5f, y + 0.5f, w - 1f, h - 1f, ROUND, ROUND)); g2.dispose()
    }
}
