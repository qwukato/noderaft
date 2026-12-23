// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import java.io.File
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SocketChannel

/**
 * How big things are on a Linux screen, and in whose windows the app opens.
 *
 * Java's ordinary windows on Linux are X11 ones. On a Wayland desktop whose screen is scaled, such a window is drawn at a
 * lower resolution and then stretched: everything looks made of big pixels. The Java that comes with the Linux builds
 * (JetBrains Runtime) can open Wayland's own windows, which are drawn at the screen's full resolution; they are used
 * exactly when the screen is scaled. On X11 the scale the desktop asks programs for (Xft.dpi) is applied by the app.
 */
internal object LinuxScreen {
    private val cache = File(System.getenv("XDG_CACHE_HOME")?.takeIf { it.isNotEmpty() } ?: (System.getProperty("user.home") + "/.cache"), "noderaft")
    /** Left behind only when the last start with Wayland windows never got as far as showing one. */
    private val trying = File(cache, "wayland-starting")

    /** True once [prepare] has chosen Wayland's own windows. */
    var wayland = false
        private set

    /** The scale of the (largest scaled) Wayland screen, as the compositor tells it. */
    var scale = 1f
        private set
    /** What the person chose by hand (NODERAFT_WINDOWS), if anything. */
    val asked = System.getenv("NODERAFT_WINDOWS").orEmpty().lowercase()

    /** Must run before anything touches AWT. */
    fun prepare() {
        if (!Os.linux) return
        if (asked == "x11") return
        val display = System.getenv("WAYLAND_DISPLAY").orEmpty()
        if (display.isEmpty()) return
        if (runCatching { Class.forName("sun.awt.wl.WLToolkit", false, null) }.isFailure) return
        scale = runCatching { waylandScale(display) }.onFailure { println("Wayland scale: $it") }.getOrDefault(1f)
        if (asked != "wayland") {
            if (trying.exists()) { trying.delete(); println("Wayland windows failed last time: using X11"); return }
            println("Wayland screen scale: $scale")
            if (scale < 1.02f) return
        }
        // Without the graphics card such a window would be sharp but slow: better an ordinary one
        if (!WaylandGpu.prepare()) { println("Wayland windows can't use the graphics card here: using X11"); return }
        runCatching { cache.mkdirs(); trying.writeText("") }
        System.setProperty("awt.toolkit.name", "WLToolkit")
        // Compose lives in a Swing panel; what it draws goes to the graphics card (WaylandGpu), Skiko's own ways aren't used
        System.setProperty("compose.swing.render.on.graphics", "true")
        System.setProperty("skiko.renderApi", "SOFTWARE_FAST")
        wayland = true
    }

    /** The window is up. */
    fun shown() { trying.delete() }

    /** Starts the app once more with the other kind of windows, and ends this one. */
    fun restart(windows: String) {
        println("Starting again with $windows windows")
        val me = System.getProperty("jpackage.app-path") ?: return
        trying.delete()
        runCatching {
            ProcessBuilder("sh", "-c", "sleep 1; exec \"$0\"", me).apply { environment()["NODERAFT_WINDOWS"] = windows }.inheritIO().start()
            Runtime.getRuntime().halt(0)
        }
    }

    /** How much larger than Java thinks everything should be on this X11 screen. */
    fun x11Scale(javaScale: Float): Float {
        if (!Os.linux || wayland) return 1f
        val dpi = (java.awt.Toolkit.getDefaultToolkit().getDesktopProperty("gnome.Xft/DPI") as? Int)?.let { it / 1024f }?.takeIf { it > 0f }
            ?: runCatching { xResources() }.getOrNull()?.let { Regex("Xft\\.dpi:\\s*([\\d.]+)").find(it)?.groupValues?.get(1)?.toFloatOrNull() }
            ?: return 1f
        return (dpi / 96f / javaScale).coerceIn(1f, 4f).let { if (it < 1.05f) 1f else it }
    }

    private fun xResources(): String? {
        val x = com.sun.jna.NativeLibrary.getInstance("X11")
        val d = x.getFunction("XOpenDisplay").invokePointer(arrayOf<Any?>(null)) ?: return null
        return try { x.getFunction("XResourceManagerString").invokePointer(arrayOf<Any?>(d))?.getString(0) } finally { x.getFunction("XCloseDisplay").invokeInt(arrayOf<Any?>(d)) }
    }

    /**
     * The largest scale among the screens, asked from the compositor itself: a screen's real width in pixels over the
     * width it is given in the desktop's units (or the whole number it announces, if it doesn't tell the second).
     */
    internal fun waylandScale(display: String): Float {
        val path = if (display.startsWith("/")) display else System.getenv("XDG_RUNTIME_DIR") + "/" + display
        SocketChannel.open(StandardProtocolFamily.UNIX).use { ch ->
            ch.connect(UnixDomainSocketAddress.of(path))
            // (a compositor that doesn't answer must not hold the start up)
            val watch = Thread { runCatching { Thread.sleep(1500); ch.close() } }.apply { isDaemon = true; start() }
            fun send(obj: Int, op: Int, vararg args: Any) {
                val b = ByteBuffer.allocate(1024).order(ByteOrder.nativeOrder())
                b.position(8)
                for (a in args) when (a) {
                    is Int -> b.putInt(a)
                    is String -> { val s = a.toByteArray() + 0; b.putInt(s.size); b.put(s); while (b.position() % 4 != 0) b.put(0) }
                }
                val n = b.position()
                b.putInt(0, obj); b.putInt(4, (n shl 16) or op)
                b.flip()
                while (b.hasRemaining()) ch.write(b)
            }
            class Out(val id: Int, val name: Int, val version: Int) { var width = 0; var turned = false; var scale = 1; var logical = 0; var height = 0 }
            val outs = LinkedHashMap<Int, Out>()
            val logicalOf = HashMap<Int, Out>()
            var manager = 0; var managerVersion = 0; var managerName = 0
            var next = 4
            val input = ByteBuffer.allocate(1 shl 16).order(ByteOrder.nativeOrder())
            input.flip()
            fun need(n: Int) {
                while (input.remaining() < n) { input.compact(); if (ch.read(input) < 0) error("closed"); input.flip() }
            }
            fun until(callback: Int) {
                while (true) {
                    need(8)
                    val obj = input.getInt(input.position())
                    val head = input.getInt(input.position() + 4)
                    val size = head ushr 16; val op = head and 0xFFFF
                    need(size)
                    val m = input.slice().order(ByteOrder.nativeOrder()).limit(size).position(8) as ByteBuffer
                    m.order(ByteOrder.nativeOrder())
                    input.position(input.position() + size)
                    fun text(): String { val n = m.getInt(); val b = ByteArray(n); m.get(b); while (m.position() % 4 != 0) m.get(); return String(b, 0, (n - 1).coerceAtLeast(0)) }
                    when {
                        obj == callback -> return
                        obj == 1 && op == 0 -> error("refused")
                        obj == 2 && op == 0 -> {
                            val name = m.getInt(); val what = text(); val v = m.getInt()
                            if (what == "wl_output") outs[next] = Out(next++, name, minOf(v, 2))
                            if (what == "zxdg_output_manager_v1") { managerName = name; managerVersion = minOf(v, 2) }
                        }
                        outs[obj] != null -> outs.getValue(obj).let { o ->
                            when (op) {
                                0 -> { repeat(5) { m.getInt() }; text(); text(); o.turned = m.getInt() % 2 == 1 }
                                1 -> { val f = m.getInt(); val w = m.getInt(); val h = m.getInt(); if (f and 1 != 0) { o.width = w; o.height = h } }
                                3 -> o.scale = m.getInt()
                            }
                        }
                        logicalOf[obj] != null && op == 1 -> logicalOf.getValue(obj).logical = m.getInt()
                    }
                }
            }
            send(1, 1, 2)            // wl_display.get_registry
            send(1, 0, 3)            // wl_display.sync
            until(3)
            outs.values.forEach { send(2, 0, it.name, "wl_output", it.version, it.id) }
            if (managerName != 0) {
                manager = next++
                send(2, 0, managerName, "zxdg_output_manager_v1", managerVersion, manager)
                outs.values.forEach { o -> val id = next++; logicalOf[id] = o; send(manager, 1, id, o.id) }
            }
            val done = next++
            send(1, 0, done)
            until(done)
            watch.interrupt()
            return outs.values.maxOfOrNull { o ->
                val real = if (o.turned) o.height else o.width
                if (o.logical > 0 && real > 0) real.toFloat() / o.logical else o.scale.toFloat()
            } ?: 1f
        }
    }
}
