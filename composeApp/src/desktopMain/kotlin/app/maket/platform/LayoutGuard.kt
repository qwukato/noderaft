// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import app.maket.ui.components.HeldKeys
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import java.awt.AWTEvent
import java.awt.Toolkit
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import java.awt.event.WindowEvent
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** The keyboard's language of this computer: which one is on now, and a way to put one back. Null — it can't be told. */
internal interface KeyboardLayouts {
    fun now(): Long?
    fun put(layout: Long)
}

/**
 * Alt+Shift and Ctrl+Shift are shortcuts of the editor (a copy along one line, resizing from the centre, redo) and also what
 * most computers switch the keyboard's language with. The system switches it anyway, so what a shortcut did to the language is
 * taken back once the keys are up. The two keys pressed on their own still switch it, as everywhere.
 *
 * It also keeps [HeldKeys]: on Linux the key that switches the language comes without its Shift or Alt.
 */
internal class LayoutGuard(private val layouts: KeyboardLayouts?, private val waits: LongArray = longArrayOf(70, 260)) {
    private val worker = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "noderaft-layout").apply { isDaemon = true } }
    private val down = HashSet<Int>()
    private var chord = HashSet<Int>()
    private var used = false
    private var button = false
    private var chords = 0
    @Volatile private var known: Long? = null
    @Volatile private var before: Long? = null

    private fun ask(): Long? = runCatching { layouts?.now() }.getOrNull()

    private fun learn(delay: Long) { if (layouts != null) worker.schedule({ known = ask() ?: known }, delay, TimeUnit.MILLISECONDS) }

    fun start() { learn(0) }

    /** The key pressed, by its place: Shift, Ctrl or Alt — also when it came without a name of its own. */
    private fun modifier(e: KeyEvent): Int = when (e.keyCode) {
        KeyEvent.VK_SHIFT, KeyEvent.VK_CONTROL, KeyEvent.VK_ALT -> e.keyCode
        KeyEvent.VK_ALT_GRAPH -> 0
        // (X11's numbers of the keys; they come only with a name the system has none for)
        KeyEvent.VK_UNDEFINED -> if (!Os.linux) 0 else when (RAW.find(e.paramString())?.groupValues?.get(1)?.toIntOrNull()) {
            50, 62 -> KeyEvent.VK_SHIFT; 37, 105 -> KeyEvent.VK_CONTROL; 64, 108 -> KeyEvent.VK_ALT; else -> 0
        }
        else -> 0
    }

    private fun tellHeld() {
        if (!Os.linux) return
        HeldKeys.shift = KeyEvent.VK_SHIFT in down; HeldKeys.ctrl = KeyEvent.VK_CONTROL in down; HeldKeys.alt = KeyEvent.VK_ALT in down
    }

    /** The chord that a system may take for "switch the language". */
    private fun switches(keys: Set<Int>) = KeyEvent.VK_SHIFT in keys && keys.size >= 2

    fun see(e: AWTEvent) {
        when {
            e is KeyEvent && e.id == KeyEvent.KEY_PRESSED -> {
                val m = modifier(e)
                if (m != 0) {
                    if (down.isEmpty()) { chord = HashSet(); used = button; before = known; val n = ++chords; if (layouts != null) worker.execute { val l = ask(); if (l != null && n == chords && chord.size < 2) { known = l; before = l } } }
                    down += m; chord += m
                    if (used && switches(down)) mask()
                    tellHeld()
                } else if (down.isNotEmpty() && e.keyCode != KeyEvent.VK_UNDEFINED) used = true
            }
            e is KeyEvent && e.id == KeyEvent.KEY_RELEASED -> {
                val m = modifier(e)
                if (m == 0) return
                down -= m
                tellHeld()
                if (down.isEmpty()) up()
            }
            e is MouseEvent -> {
                when (e.id) { MouseEvent.MOUSE_PRESSED -> button = true; MouseEvent.MOUSE_RELEASED -> button = false }
                if (down.isNotEmpty() && !used && e.id in USING) { used = true; if (switches(down)) mask() }
            }
            e is WindowEvent && e.id == WindowEvent.WINDOW_GAINED_FOCUS -> { clear(); learn(120) }
            e is WindowEvent && e.id == WindowEvent.WINDOW_LOST_FOCUS -> clear()
        }
    }

    private fun clear() { down.clear(); chord = HashSet(); used = false; button = false; HeldKeys.clear() }

    /** Windows forgets the switch when another key comes in between: one that no keyboard has is pressed for it. */
    private fun mask() { (layouts as? WindowsLayouts)?.breakChord() }

    private fun up() {
        if (!switches(chord) || layouts == null) return
        val was = before; val n = chords
        if (!used || was == null) { learn(250); return }
        for (wait in waits) worker.schedule({
            // (a new chord has begun meanwhile: that one decides)
            if (n == chords) { val l = ask(); if (l != null && l != was) runCatching { layouts?.put(was) }; known = was }
        }, wait, TimeUnit.MILLISECONDS)
    }

    companion object {
        private val RAW = Regex("rawCode=(\\d+)")
        private val USING = setOf(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_DRAGGED, MouseEvent.MOUSE_WHEEL)

        /** Starts watching every window of the app. */
        fun install() {
            val layouts = when {
                Os.windows -> runCatching { WindowsLayouts() }.getOrNull()
                Os.linux -> LinuxLayouts.find()
                else -> null
            }
            val guard = LayoutGuard(layouts)
            guard.start()
            val mask = AWTEvent.KEY_EVENT_MASK or AWTEvent.MOUSE_EVENT_MASK or AWTEvent.MOUSE_MOTION_EVENT_MASK or AWTEvent.MOUSE_WHEEL_EVENT_MASK or AWTEvent.WINDOW_FOCUS_EVENT_MASK
            Toolkit.getDefaultToolkit().addAWTEventListener({ e -> runCatching { guard.see(e) } }, mask)
        }
    }
}

/** Windows keeps a language per thread with windows: that of this app's. */
internal class WindowsLayouts : KeyboardLayouts {
    private interface User32 : Library {
        fun GetForegroundWindow(): Pointer?
        fun GetWindowThreadProcessId(hwnd: Pointer, pid: IntByReference): Int
        fun GetKeyboardLayout(thread: Int): Pointer?
        fun PostMessageW(hwnd: Pointer, msg: Int, w: Pointer?, l: Pointer?): Boolean
        fun keybd_event(key: Byte, scan: Byte, flags: Int, extra: Pointer?)
    }

    private val api = Native.load("user32", User32::class.java)
    private val own = ProcessHandle.current().pid().toInt()

    /** This app's window with the keyboard, and the thread it lives on. */
    private fun window(): Pair<Pointer, Int>? {
        val hwnd = api.GetForegroundWindow() ?: return null
        val pid = IntByReference()
        val thread = api.GetWindowThreadProcessId(hwnd, pid)
        return if (pid.value == own) hwnd to thread else null
    }

    override fun now(): Long? = window()?.let { (_, t) -> Pointer.nativeValue(api.GetKeyboardLayout(t)) }

    override fun put(layout: Long) { window()?.let { (w, _) -> api.PostMessageW(w, WM_INPUTLANGCHANGEREQUEST, null, Pointer(layout)) } }

    fun breakChord() { runCatching { api.keybd_event(NO_KEY, 0, 0, null); api.keybd_event(NO_KEY, 0, 2, null) } }

    private companion object {
        const val WM_INPUTLANGCHANGEREQUEST = 0x50
        const val NO_KEY = 0xE8.toByte()
    }
}

/** Linux: the X server's own state, or — under Wayland, where the desktop holds it — a question to the desktop. */
internal object LinuxLayouts {
    fun find(): KeyboardLayouts? {
        val wayland = !System.getenv("WAYLAND_DISPLAY").isNullOrEmpty()
        val desktop = System.getenv("XDG_CURRENT_DESKTOP").orEmpty().lowercase()
        return when {
            !wayland -> runCatching { X11() }.getOrNull()
            "kde" in desktop -> Kde
            !System.getenv("HYPRLAND_INSTANCE_SIGNATURE").isNullOrEmpty() -> Hyprland
            !System.getenv("SWAYSOCK").isNullOrEmpty() -> Sway
            // (GNOME gives no program a way to switch it)
            else -> null
        }
    }

    internal class X11 : KeyboardLayouts {
        private interface Lib : Library {
            fun XOpenDisplay(name: String?): Pointer?
            fun XkbGetState(display: Pointer, device: Int, state: Pointer): Int
            fun XkbLockGroup(display: Pointer, device: Int, group: Int): Int
            fun XFlush(display: Pointer): Int
        }

        private val api = Native.load("X11", Lib::class.java)
        private val display = api.XOpenDisplay(null) ?: error("no display")
        private val state = Memory(64)

        override fun now(): Long? = if (api.XkbGetState(display, CORE, state) == 0) (state.getByte(1).toLong() and 0xFF) else null
        override fun put(layout: Long) { api.XkbLockGroup(display, CORE, layout.toInt()); api.XFlush(display) }

        private companion object { const val CORE = 0x100 }
    }

    private object Kde : KeyboardLayouts {
        private val at = arrayOf("org.kde.keyboard", "/Layouts", "org.kde.KeyboardLayouts")
        override fun now(): Long? =
            LinuxDesktop.ask("busctl", "--user", "call", *at, "getLayout")?.substringAfter("u ")?.trim()?.toLongOrNull()
                ?: LinuxDesktop.ask("gdbus", "call", "--session", "--dest", at[0], "--object-path", at[1], "--method", at[2] + ".getLayout")?.let { Regex("uint32 (\\d+)").find(it)?.groupValues?.get(1)?.toLongOrNull() }
        override fun put(layout: Long) {
            LinuxDesktop.ask("busctl", "--user", "call", *at, "setLayout", "u", "$layout")
                ?: LinuxDesktop.ask("gdbus", "call", "--session", "--dest", at[0], "--object-path", at[1], "--method", at[2] + ".setLayout", "uint32 $layout")
        }
    }

    private object Hyprland : KeyboardLayouts {
        override fun now(): Long? = LinuxDesktop.ask("hyprctl", "devices", "-j")?.let { mainKeyboard(it) }
        override fun put(layout: Long) { LinuxDesktop.ask("hyprctl", "switchxkblayout", "all", "$layout") }
    }

    /** The language's number of the keyboard that Hyprland calls the main one. */
    internal fun mainKeyboard(devices: String): Long? = devices.split('{').lastOrNull { Regex("\"main\":\\s*true").containsMatchIn(it) }
        ?.let { Regex("\"active_layout_index\":\\s*(\\d+)").find(it)?.groupValues?.get(1)?.toLongOrNull() }

    private object Sway : KeyboardLayouts {
        override fun now(): Long? = LinuxDesktop.ask("swaymsg", "-t", "get_inputs", "-r")?.let { Regex("\"xkb_active_layout_index\":\\s*(\\d+)").find(it)?.groupValues?.get(1)?.toLongOrNull() }
        override fun put(layout: Long) { LinuxDesktop.ask("swaymsg", "input", "type:keyboard", "xkb_switch_layout", "$layout") }
    }
}
