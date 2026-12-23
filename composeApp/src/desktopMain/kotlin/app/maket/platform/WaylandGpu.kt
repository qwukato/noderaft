// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import org.jetbrains.skia.BackendRenderTarget
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.DirectContext
import org.jetbrains.skia.FramebufferFormat
import org.jetbrains.skia.PixelGeometry
import org.jetbrains.skia.Surface
import org.jetbrains.skia.SurfaceColorFormat
import org.jetbrains.skia.SurfaceOrigin
import org.jetbrains.skia.SurfaceProps
import org.jetbrains.skiko.ExperimentalSkikoApi
import org.jetbrains.skiko.SkikoRenderDelegate
import org.jetbrains.skiko.swing.SkiaSwingLayer
import java.awt.Container
import java.awt.EventQueue
import java.io.File
import java.lang.reflect.Proxy
import javax.swing.JComponent
import javax.swing.JFrame
import javax.swing.RepaintManager
import javax.swing.SwingUtilities
import kotlin.math.roundToInt

/**
 * The window of Wayland's own, drawn by the graphics card.
 *
 * Left to itself, Compose in such a window copies every picture out of the card's memory and hands it to Swing, which
 * copies it three times more: some ten pictures a second on a large screen. Here Compose draws straight onto a surface of
 * the card that lies over the window's contents (see installer/linux/native), at the screen's true resolution and in step
 * with it, and Swing doesn't paint at all.
 */
@OptIn(ExperimentalSkikoApi::class)
internal class WaylandGpu private constructor(private val frame: JFrame, private val layer: SkiaSwingLayer, private val draw: SkikoRenderDelegate) {
    interface Card : Library {
        fun nw_error(): String
        fun nw_open(display: Pointer, surface: Pointer, over: Pointer, parent: Pointer, width: Int, height: Int, done: Done): Pointer?
        fun nw_card(): String
        fun nw_begin(screen: Pointer): Int
        fun nw_size(screen: Pointer, width: Int, height: Int)
        fun nw_show(screen: Pointer): Int
    }
    fun interface Done : Callback { fun invoke() }

    private val card = lib!!
    private lateinit var over: Any
    private lateinit var screen: Pointer
    private lateinit var skia: DirectContext
    private var target: BackendRenderTarget? = null
    private var surface: Surface? = null
    private var wide = 0; private var high = 0; private var logicalWide = 0; private var logicalHigh = 0
    // What came first: a wish for a new picture, or the screen's word that it is ready for one
    @Volatile private var wanted = false
    @Volatile private var showing = false
    @Volatile private var shownAt = 0L
    /** (kept: the library holds only its address) */
    private val done = Done { showing = false; if (wanted) EventQueue.invokeLater(::step) }

    /** How many of the screen's own pixels one of Java's units takes. */
    private fun trueScale(): Double {
        val java = frame.graphicsConfiguration.defaultTransform.scaleX
        val real = LinuxScreen.scale.toDouble()
        return if (real > 1.0 && real < java) real else java
    }

    private fun open() {
        val toolkit = Class.forName("sun.awt.SunToolkit")
        toolkit.getMethod("awtLock").invoke(null)
        try {
            val accessor = Class.forName("sun.awt.AWTAccessor").getMethod("getComponentAccessor").invoke(null)
            val getPeer = Class.forName("sun.awt.AWTAccessor\$ComponentAccessor").methods.first { it.name == "getPeer" }
            val peer = getPeer.invoke(accessor, frame)
            val main = method(peer.javaClass, "getSurface").invoke(peer)
            val mainPointer = method(main.javaClass, "getWlSurfacePtr").invoke(main) as Long
            val at = SwingUtilities.convertPoint(layer, 0, 0, frame)
            val sub = Class.forName("sun.awt.wl.WLSubSurface")
            over = sub.getDeclaredConstructor(Class.forName("sun.awt.wl.WLMainSurface"), Int::class.java, Int::class.java).apply { isAccessible = true }.newInstance(main, at.x, at.y)
            val overPointer = method(sub, "getWlSurfacePtr").invoke(over) as Long
            val relation = sub.getDeclaredField("wlSubSurfacePtr").apply { isAccessible = true }.getLong(over)
            val wl = Class.forName("sun.awt.wl.WLDisplay")
            val display = method(wl, "getDisplayPtr").invoke(method(wl, "getInstance").invoke(null)) as Long
            measure()
            screen = card.nw_open(Pointer(display), Pointer(overPointer), Pointer(relation), Pointer(mainPointer), wide, high, done) ?: error(card.nw_error())
            placeSurface()
        } finally { toolkit.getMethod("awtUnlock").invoke(null) }
        name = card.nw_card()
        skia = DirectContext.makeGL()
    }

    private fun measure(): Boolean {
        val s = trueScale()
        val w = (layer.width * s).roundToInt().coerceAtLeast(1); val h = (layer.height * s).roundToInt().coerceAtLeast(1)
        if (w == wide && h == high && layer.width == logicalWide && layer.height == logicalHigh) return false
        wide = w; high = h; logicalWide = layer.width; logicalHigh = layer.height
        return true
    }

    private fun placeSurface() {
        val c = Class.forName("sun.awt.wl.WLSurface")
        c.getMethod("setSize", Int::class.java, Int::class.java).invoke(over, logicalWide.coerceAtLeast(1), logicalHigh.coerceAtLeast(1))
        c.getMethod("setOpaqueRegion", Int::class.java, Int::class.java, Int::class.java, Int::class.java).invoke(over, 0, 0, logicalWide, logicalHigh)
    }

    fun request() {
        if (wanted) return
        wanted = true
        if (!showing) EventQueue.invokeLater(::step)
    }

    private fun step() {
        if (!wanted || showing || !layer.isShowing) return
        wanted = false
        card.nw_begin(screen)
        if (measure()) {
            surface?.close(); target?.close(); surface = null
            card.nw_size(screen, wide, high)
            val toolkit = Class.forName("sun.awt.SunToolkit")
            toolkit.getMethod("awtLock").invoke(null)
            try { placeSurface() } finally { toolkit.getMethod("awtUnlock").invoke(null) }
        }
        val s = surface ?: run {
            val t = BackendRenderTarget.makeGL(wide, high, 0, 8, 0, FramebufferFormat.GR_GL_RGBA8).also { target = it }
            Surface.makeFromBackendRenderTarget(skia, t, SurfaceOrigin.BOTTOM_LEFT, SurfaceColorFormat.RGBA_8888, ColorSpace.sRGB, SurfaceProps(pixelGeometry = PixelGeometry.UNKNOWN))!!.also { surface = it }
        }
        // Compose measures in Java's whole scale (2 on a screen of 1.5); drawn smaller here, it lands on true pixels
        val java = frame.graphicsConfiguration.defaultTransform.scaleX
        val w = (layer.width * java).toInt(); val h = (layer.height * java).toInt()
        val c = s.canvas
        val saved = c.save()
        c.clear(0xFF000000.toInt() or (frame.background.rgb and 0xFFFFFF))
        if (w > 0 && h > 0 && (w != wide || h != high)) c.scale(wide.toFloat() / w, high.toFloat() / h)
        try { draw.onRender(c, w, h, System.nanoTime()) } finally { c.restoreToCount(saved) }
        skia.flushAndSubmit(s, false)
        showing = true; shownAt = System.nanoTime()
        card.nw_show(screen)
    }

    /** A window that isn't seen gets no word from the screen: the app still moves on, slowly. */
    private val nudge = javax.swing.Timer(300) { if (showing && wanted && System.nanoTime() - shownAt > 900_000_000L) { showing = false; step() } }

    companion object {
        private var lib: Card? = null
        /** The graphics card's name, once it draws. */
        var name = ""
            private set

        /** Before Skia: the library answers for it where OpenGL is. False: it isn't there, or the system has no EGL. */
        fun prepare(): Boolean = runCatching {
            val near = File(System.getProperty("java.home")).resolve("../app/libnoderaft_wayland.so")
            val file = System.getenv("NODERAFT_WAYLAND_LIB")?.let(::File) ?: near
            if (!file.exists()) return false
            // (seen by everything loaded later: lazily bound, global)
            val options = mapOf(Library.OPTION_OPEN_FLAGS to 0x101)
            NativeLibrary.getInstance(file.canonicalPath, options)
            lib = Native.load(file.canonicalPath, Card::class.java, options)
            true
        }.onFailure { println("Wayland graphics: $it") }.getOrDefault(false)

        /** Takes over the drawing of a window that is already up. Throws when it can't. */
        fun take(frame: JFrame): WaylandGpu {
            val layer = find(frame) ?: error("no layer to draw")
            val draw = SkiaSwingLayer::class.java.getDeclaredField("renderDelegateWithClipping").apply { isAccessible = true }.get(layer) as SkikoRenderDelegate
            val gpu = WaylandGpu(frame, layer, draw)
            gpu.open()
            // Skiko's own way out of the card is replaced by nothing: a request to paint asks for a picture instead
            val manager = SkiaSwingLayer::class.java.getDeclaredField("redrawerManager").apply { isAccessible = true }.get(layer)
            val held = manager.javaClass.getDeclaredField("redrawer").apply { isAccessible = true }
            val kind = Class.forName("org.jetbrains.skiko.swing.SwingRedrawer")
            val was = held.get(manager)
            held.set(manager, Proxy.newProxyInstance(kind.classLoader, arrayOf(kind)) { _, m, _ -> if (m.name == "redraw") gpu.request(); null })
            runCatching { kind.getMethod("dispose").apply { isAccessible = true }.invoke(was) }
            RepaintManager.setCurrentManager(object : RepaintManager() {
                override fun addDirtyRegion(c: JComponent, x: Int, y: Int, w: Int, h: Int) {
                    if (c === layer) gpu.request() else super.addDirtyRegion(c, x, y, w, h)
                }
            })
            layer.addComponentListener(object : java.awt.event.ComponentAdapter() { override fun componentResized(e: java.awt.event.ComponentEvent) = gpu.request() })
            gpu.nudge.start()
            gpu.request()
            // (the new surface appears when the window itself next shows something)
            frame.rootPane.repaint()
            return gpu
        }

        private fun find(c: Container): SkiaSwingLayer? {
            for (k in c.components) { if (k is SkiaSwingLayer) return k; if (k is Container) find(k)?.let { return it } }
            return null
        }

        private fun method(c: Class<*>, name: String): java.lang.reflect.Method {
            var k: Class<*>? = c
            while (k != null) { k.declaredMethods.firstOrNull { it.name == name && it.parameterCount == 0 }?.let { it.isAccessible = true; return it }; k = k.superclass }
            error("$name isn't in ${c.name}")
        }
    }
}
