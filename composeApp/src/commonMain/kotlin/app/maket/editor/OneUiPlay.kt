// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// ================================================================================================
// One UI in Play mode. The touch machinery is the iOS kit's (IosPlay.kt: springs, dragging, snapping); the look is
// One UI's own: buttons shrink a little and darken, rows light up inside the block, knobs and pills follow the finger.
// ================================================================================================

internal fun isOneUi(key: String?): Boolean = key?.startsWith("oui-") == true

/** Kits with their own motion and colours: Material's state layers, squish and theming leave them alone. */
internal fun ownKit(key: String?): Boolean = key != null && (key.startsWith("ios-") || key.startsWith("oui-"))

/** A wheel a finger spins: its row height, how many rows, and what choosing a row sets. */
internal class Wheel(val rowH: Float, val count: Int, val set: (Int) -> Pair<String, String>)

internal fun wheelOf(root: Node, t: IosTouch): Wheel = when {
    t.key == "oui-time" && t.part == "minute" -> Wheel(ONE_WHEEL_ROW, 60) { "minute" to "$it" }
    t.key == "oui-time" -> Wheel(ONE_WHEEL_ROW, 24) { "hour" to "$it" }
    else -> Wheel((root.h / 7f).coerceAtLeast(1f), iosProps(root)["items"].orEmpty().split(',').count { it.isNotBlank() }.coerceAtLeast(1)) { "selected" to "${it + 1}" }
}

internal fun ouiTouchStart(nodes: List<Node>, root: Node, w: Offset, frame: String, serial: Int): IosTouch {
    val key = root.libKey.orEmpty()
    val p = iosProps(root)
    fun t(kind: IosKind, target: Node? = null, start: Float = 0f, part: String = "") = IosTouch(serial, frame, root.id, key, kind, target?.id, w, start = start, part = part)
    fun at(vararg n: String) = partAt(nodes, root, w, n.toSet())
    fun kid(name: String, of: Node = root) = nodes.firstOrNull { it.parentId == of.id && it.name == name }
    fun press(vararg n: String) = at(*n)?.let { t(IosKind.DIM, it) } ?: t(IosKind.NONE)
    if (p["disabled"] == "true") return t(IosKind.NONE)
    return when (key) {
        "oui-switch" -> t(IosKind.SWITCH, kid("Knob"), if (p["on"] == "true") 1f else 0f)
        "oui-slider" -> t(IosKind.SLIDER, kid("Handle") ?: root)
        "oui-carousel" -> press("Tab")
        "oui-subtabs" -> kid("Selection")?.let { t(IosKind.LENS, it, it.x + it.w / 2f) } ?: t(IosKind.NONE)
        "oui-tabbar" -> {
            val bar = kid("Bar")
            val sel = bar?.let { kid("Selection", it) }
            if (bar != null && sel != null && bar.rect().contains(w)) t(IosKind.LENS, sel, sel.x + sel.w / 2f) else press("Side button")
        }
        "oui-time" -> {
            val m = w.x > root.x + root.w / 2f
            t(IosKind.PICKER, root, (p[if (m) "minute" else "hour"]?.toFloatOrNull() ?: 0f), if (m) "minute" else "hour")
        }
        "oui-pages" -> t(IosKind.PAGES, root)
        "oui-menu" -> t(IosKind.SCRUB)
        "oui-dropdown" -> if (at("Field") != null) press("Field") else t(IosKind.SCRUB)
        "oui-stepper" -> at("Minus", "Plus")?.let { t(IosKind.STEPPER, it) } ?: t(IosKind.NONE)
        "oui-list" -> at("Row")?.let { t(IosKind.HIGHLIGHT, it) } ?: t(IosKind.NONE)
        "oui-sheet" -> at("Button", "Item")?.let { t(IosKind.DIM, it) } ?: t(IosKind.SHEET, root)
        "oui-notification" -> at("Button", "Expand")?.let { t(IosKind.DIM, it) } ?: t(IosKind.BANNER, root)
        "oui-button", "oui-icon-button", "oui-checkbox", "oui-master", "oui-tile", "oui-album", "oui-appicon", "oui-note", "oui-widget", "oui-seticon" -> t(IosKind.DIM, root)
        "oui-nowbar" -> at("Skip back", "Play", "Skip forward")?.let { t(IosKind.DIM, it) } ?: t(IosKind.DIM, root)
        "oui-rail" -> press("Menu", "Gear", "Item")
        "oui-things" -> at("Toggle")?.let { t(IosKind.DIM, it) } ?: t(IosKind.DIM, root)
        "oui-grid", "oui-bigchips" -> press("Tile")
        "oui-webmenu" -> press("Tile", "Button")
        "oui-actionpill", "oui-live", "oui-lowerbar" -> press("Button")
        "oui-dock" -> press("App", "All apps")
        "oui-keyboard" -> press("Key", "Space", "Shift", "Delete", "Symbols", "Enter", "Tool")
        "oui-chips" -> press("Chip")
        "oui-appbar" -> press("Back", "Action")
        "oui-bottombar" -> press("Action")
        "oui-search" -> press("Clear", "Mic")
        "oui-textfield" -> press("Clear")
        "oui-tip", "oui-dialog", "oui-toast" -> press("Button", "Close")
        "oui-calendar" -> press("Previous", "Next", "Day")
        "oui-quick" -> press("Tile")
        "oui-player" -> press("Skip back", "Play", "Skip forward", "Shuffle", "Like", "Output button")
        "oui-navigation" -> press("Recents", "Home", "Back")
        else -> t(IosKind.NONE)
    }
}

/** What's touched right now, as it looks (see [iosLook] for the springs). */
internal fun ouiLook(nodes: List<Node>, root: Node, t: IosTouch, press: Float, pull: Offset, pos: Float, fit: (List<Node>) -> List<Node>): List<Node> {
    val pin = press.coerceIn(0f, 1f)
    val dark = iosProps(root)["appearance"] == "dark"
    val shade = if (dark) 0x24FFFFFFL else 0x14000000L
    val target = t.target?.let { id -> nodes.firstOrNull { it.id == id } }
    fun wash(n: Node, k: Float = pin) = n.copy(fills = n.fills + Fill(alpha(shade, k)))
    return when (t.kind) {
        IosKind.DIM, IosKind.STEPPER -> {
            val g = target ?: return nodes
            // Sinks by about 5 dp whatever its size, and springs back a little past its place
            val k = 1f - (5f / max(g.w, g.h).coerceAtLeast(1f)).coerceIn(0.014f, 0.07f) * press.coerceIn(-0.6f, 1f)
            nodes.swell(g.id, k, k, k, Offset.Zero).map { if (it.id == g.id && (it.cornerRadius > 0f || it.fills.isNotEmpty())) wash(it) else it }
        }
        IosKind.HIGHLIGHT -> {
            // The row lights up edge to edge; what's on it gives way under the finger and rebounds
            val g = target ?: return nodes
            val k = 1f - 0.022f * press.coerceIn(-0.6f, 1f)
            nodes.swell(g.id, k, k, k, Offset.Zero).map { if (it.id == g.id) wash(g) else it }
        }
        IosKind.SCRUB -> {
            val item = (if (t.finger) iosItemAt(nodes, t, t.at) else null) ?: return nodes
            nodes.map { if (it.id == item.id) wash(it) else it }
        }
        IosKind.SWITCH -> {
            val knob = target ?: return nodes
            val c = iosProps(root).oui()
            val inset = (root.h - knob.h) / 2f
            // The knob stretches while held and slides with the finger
            val w = knob.w + 4f * pin
            val x = root.x + inset + pos.coerceIn(-0.05f, 1.05f) * (root.w - inset * 2f - w)
            nodes.map {
                when (it.id) {
                    root.id -> it.copy(fills = listOf(Fill(mix(c.controlStrong, c.on, pos))))
                    knob.id -> it.copy(x = x, w = w)
                    else -> it
                }
            }
        }
        IosKind.SLIDER -> {
            val h = target ?: return nodes
            val p = press.coerceIn(-0.4f, 1.2f)
            // Past either end the whole slider stretches after the finger and springs back
            val over = if (!t.finger) 0f else when {
                t.at.x > root.x + root.w -> rubber(t.at.x - root.x - root.w, 12f)
                t.at.x < root.x -> rubber(t.at.x - root.x, 12f)
                else -> 0f
            } * pin
            if (h.id == root.id) {
                // The quick panel's slab swells a touch while held
                val lean = kotlin.math.abs(over)
                val sx = 1f + 0.012f * p + lean / root.w
                val sy = 1f + 0.03f * p - lean * 0.12f / root.h
                val out = nodes.swell(root.id, sx, sy, 1f, Offset(over / 2f, 0f))
                val slab = out.first { it.id == root.id }
                // What is filled keeps to the slab's start and height
                out.map { if (it.parentId == root.id && it.name == "Fill") it.copy(x = slab.x, y = slab.y, w = it.w * sx, h = slab.h, cornerRadius = slab.h / 2f) else it }
            } else {
                val k = 1f + 0.16f * p
                nodes.map { n ->
                    if (n.parentId != root.id || n.name != "Track" && n.name != "Fill") n
                    else { val g = 2f * p; n.copy(x = n.x + min(0f, over), w = n.w + (if (n.name == "Track" || over < 0f) kotlin.math.abs(over) else 0f), y = n.y - g / 2f, h = n.h + g, cornerRadius = (n.h + g) / 2f) }
                }.swell(h.id, k, k, k, Offset(over, 0f))
            }
        }
        IosKind.LENS -> {
            val sel = target ?: return nodes
            val (cont, pad, count) = iosLensTrack(nodes, t) ?: return nodes
            val step = (cont.w - pad * 2f) / count
            val cx = clampRubber(pos, cont.x + pad + step / 2f, cont.x + cont.w - pad - step / 2f, 4f)
            // Held, the glass lifts a little; dragged, it runs long like a drop
            val k = 1f + 0.04f * pin
            // How far the finger is ahead: the pill leans out towards it and gets a touch lower; it eases off with the press
            val run = (t.at.x.coerceIn(cont.x + pad + step / 2f, max(cont.x + pad + step / 2f, cont.x + cont.w - pad - step / 2f)) - cx).coerceIn(-step, step) * pin
            val long = kotlin.math.abs(run) * 0.3f
            val h = 1f - 0.08f * (kotlin.math.abs(run) / step.coerceAtLeast(1f))
            nodes.map {
                if (it.id != sel.id) it
                else {
                    val w = it.w * k + long
                    it.copy(x = cx - it.w * k / 2f - (if (run < 0f) long else 0f), y = it.y + it.h * (1f - k * h) / 2f, w = w, h = it.h * k * h)
                }
            }
        }
        IosKind.SHEET, IosKind.BANNER -> nodes.moveTree(root.id, Offset(0f, pull.y))
        IosKind.PAGES -> nodes
        IosKind.PICKER -> {
            val wh = wheelOf(root, t)
            val c = clampRubber(t.start - pos, 0f, (wh.count - 1).toFloat(), 0.5f)
            if (kotlin.math.abs(c - t.start) < 0.001f) nodes
            else nodes.withComponentProps(root.id, iosProps(root) + mapOf("_c" to c.toString(), "_cp" to t.part), fit)
        }
        else -> nodes
    }
}

/** What a tap does to a One UI component. */
internal fun tapOneUi(nodes: List<Node>, root: Node, w: Offset, fit: (List<Node>) -> List<Node>): TapOutcome {
    val p = iosProps(root)
    fun set(vararg kv: Pair<String, String>) = TapOutcome(nodes.withComponentProps(root.id, p + kv, fit), consumed = true)
    fun hide() = TapOutcome(nodes.map { if (it.id == root.id) it.copy(visible = false) else it }, consumed = true)
    fun at(vararg n: String) = partAt(nodes, root, w, n.toSet())
    val still = TapOutcome(nodes)
    val eaten = TapOutcome(nodes, consumed = true)
    /** The place of [part] among its namesakes, in reading order. */
    fun place(part: Node): Int = nodes.filter { it.parentId == part.parentId && it.name == part.name && it.visible }.sortedWith(compareBy({ (it.y / 8f).roundToInt() }, { it.x })).indexOfFirst { it.id == part.id }
    fun flipBit(i: Int): String = p.obits("on").toMutableList().also { while (it.size <= i) it += false; it[i] = !it[i] }.joinToString(",") { if (it) "1" else "0" }
    fun flip(k: String) = k to (p[k] != "true").toString()
    if (p["disabled"] == "true") return eaten
    return when (root.libKey) {
        "oui-switch", "oui-checkbox", "oui-master" -> set(flip("on"))
        "oui-tile" -> if (p["style"] == "shortcut") still else set(flip("on"))
        "oui-things" -> at("Toggle")?.let { b ->
            val i = place(b)
            set("on" to flipBit(i))
        } ?: still
        "oui-rail" -> when (val b = at("Menu", "Item")) { null -> still; else -> if (b.name == "Menu") set(flip("expanded")) else set("selected" to "${place(b) + 1}") }
        "oui-actionpill" -> if (at("Button") != null) hide() else still
        "oui-slider" -> set("value" to ((w.x - root.x) / root.w.coerceAtLeast(1f) * 100f).coerceIn(0f, 100f).roundToInt().toString())
        "oui-subtabs", "oui-tabbar", "oui-carousel" -> {
            val tab = at("Tab") ?: return still
            set("selected" to "${place(tab) + 1}")
        }
        "oui-stepper" -> {
            val b = at("Minus", "Plus") ?: return eaten
            val v = p.oint("value", 0)
            val nv = if (b.name == "Minus") max(p.oint("min", 0), v - 1) else min(p.oint("max", 10), v + 1)
            if (nv == v) eaten else set("value" to "$nv")
        }
        "oui-chips" -> {
            val i = at("Chip")?.let { place(it) } ?: return still
            if (p["multi"] == "true") set("on" to flipBit(i)) else set("on" to nodes.count { it.parentId == root.id && it.name == "Chip" }.let { n -> (0 until n).joinToString(",") { if (it == i) "1" else "0" } })
        }
        "oui-list" -> {
            val i = at("Row")?.let { place(it) } ?: return still
            when (p["accessory"]) { "switch", "check" -> set("on" to flipBit(i)); "radio" -> set("selected" to "${i + 1}"); else -> still }
        }
        "oui-quick" -> at("Tile")?.let { set("on" to flipBit(place(it))) } ?: still
        "oui-pages" -> {
            val n = p.oint("count", 4).coerceIn(2, 10)
            set("selected" to "${((w.x - root.x) / root.w.coerceAtLeast(1f) * n).toInt().coerceIn(0, n - 1) + 1}")
        }
        "oui-dropdown" -> when {
            at("Field") != null -> set(flip("open"))
            else -> at("Item")?.let { set("selected" to "${place(it) + 1}", "open" to "false") } ?: eaten
        }
        "oui-menu" -> at("Item")?.let { i ->
            // A menu with a check mark remembers the choice before it closes
            val chosen = if (p.oint("selected", 0) > 0) nodes.withComponentProps(root.id, p + ("selected" to "${place(i) + 1}"), fit) else nodes
            TapOutcome(chosen.map { if (it.id == root.id) it.copy(visible = false) else it }, consumed = true)
        } ?: eaten
        "oui-dialog" -> if (at("Button") != null) hide() else eaten
        "oui-sheet" -> if (at("Button", "Item") != null) hide() else eaten
        "oui-tip" -> if (at("Close", "Button") != null) hide() else still
        "oui-toast" -> if (at("Button") != null) hide() else still
        "oui-notification" -> when { at("Button") != null -> hide(); at("Expand") != null -> set(flip("expanded")); else -> still }
        "oui-player" -> when (at("Skip back", "Play", "Skip forward", "Shuffle", "Like")?.name) {
            "Play" -> set(flip("playing"))
            "Like" -> set(flip("liked"))
            "Shuffle" -> eaten
            null -> still
            else -> set("value" to "0")
        }
        "oui-appbar" -> if (at("Back") != null && p["lead"] != "Menu") TapOutcome(nodes, back = true, consumed = true) else still
        "oui-navigation" -> if (at("Back") != null) TapOutcome(nodes, back = true, consumed = true) else still
        "oui-search", "oui-textfield" ->
            if (at("Clear") != null) TapOutcome(nodes.withComponentProps(root.id, p + ("value" to ""), fit), edit = root.id, consumed = true) else TapOutcome(nodes, edit = root.id, consumed = true)
        "oui-calendar" -> when (val b = at("Previous", "Next", "Day")) {
            null -> still
            else -> if (b.name == "Day") {
                val d = nodes.firstOrNull { it.parentId == b.id && it.type == NodeType.TEXT }?.text?.toIntOrNull() ?: return still
                set("day" to "$d")
            } else {
                var m = p.oint("month", 12) + if (b.name == "Next") 1 else -1
                var y = p.oint("year", 2026)
                if (m < 1) { m = 12; y-- }
                if (m > 12) { m = 1; y++ }
                set("month" to "$m", "year" to "$y", "day" to "${min(p.oint("day", 1), monthInfo(y, m).first)}")
            }
        }
        "oui-time" -> {
            // A tap above or below turns the wheel one row
            val minute = w.x > root.x + root.w / 2f
            val k = ((w.y - root.y) / ONE_WHEEL_ROW).toInt().coerceIn(0, 2) - 1
            val prop = if (minute) "minute" else "hour"
            if (k == 0) eaten else set(prop to "${(p.oint(prop, 0) + k).coerceIn(0, if (minute) 59 else 23)}")
        }
        else -> still
    }
}

/** The loading circle turns: about once a second. */
internal fun ouiSpin(nodes: List<Node>, clock: Float): List<Node> {
    val ids = nodes.filter { it.visible && ouiSpins(it) }.map { it.id }.toSet()
    if (ids.isEmpty()) return nodes
    return nodes.map { if (it.parentId in ids && it.name == "Arc") it.copy(arcStart = -90f + (clock * 330f) % 360f) else it }
}
internal fun ouiSpins(n: Node) = n.libKey == "oui-progress" && n.libProps["type"] == "spinner"
