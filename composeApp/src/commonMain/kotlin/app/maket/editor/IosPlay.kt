// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.FillType
import app.maket.model.FontKind
import app.maket.model.GradientStop
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Pt
import app.maket.model.TextAlignment
import app.maket.model.scaled
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.tanh

// ================================================================================================
// iOS in Play mode: how parts of the iOS kit answer a finger.
//
// Nothing here draws a Material state layer or ripple. Glass swells and stretches toward the finger
// like a drop (Liquid Glass), plain buttons dim, rows and menu items light up inside their own shape,
// a switch's knob and a slider's thumb become lenses you drag, the selection of a segmented control
// or a tab bar becomes a lens that follows the finger and snaps, sheets and banners follow a swipe,
// the wheel picker spins and keys pop up. The look is worked out per frame from the touch and three
// springs (press, pull, position) that Play mode animates.
// ================================================================================================

internal enum class IosKind { NONE, GLASS, DIM, HIGHLIGHT, STEPPER, SWITCH, SLIDER, LENS, SHEET, BANNER, PICKER, PAGES, SCRUB, KEY }

/** Kinds that own the finger's movement: no scrolling, no tap cancelled by moving. */
internal val IosKind.drags: Boolean
    get() = this == IosKind.SWITCH || this == IosKind.SLIDER || this == IosKind.LENS || this == IosKind.SHEET || this == IosKind.BANNER ||
        this == IosKind.PICKER || this == IosKind.PAGES || this == IosKind.SCRUB || this == IosKind.KEY

/** Kinds that still tap when the finger moved a little but lifted over the part (iOS "touch up inside"). */
internal val IosKind.tapsInside: Boolean
    get() = this == IosKind.GLASS || this == IosKind.DIM || this == IosKind.HIGHLIGHT || this == IosKind.STEPPER

/** A finger on an iOS part. Positions are in the page's (scrolled) coordinates. */
internal data class IosTouch(
    val serial: Int,
    val frame: String,
    val root: String,
    val key: String,
    val kind: IosKind,
    /** The part that reacts (the glass, the row, the knob…); null when it's found under the finger each frame. */
    val target: String?,
    val down: Offset,
    val at: Offset = down,
    val vel: Offset = Offset.Zero,
    val inside: Boolean = true,
    val finger: Boolean = true,
    /** Switch: 0 / 1 when touched. Lens: the selection's centre x. Picker: the selected row (0-based). */
    val start: Float = 0f,
    /** Which of the component's wheels is spun ("hour", "minute"). */
    val part: String = "",
)

/**
 * How a drop deforms at speed [f] (its value range per second, scaled as in Kyant0/AndroidLiquidGlass): longer along
 * the way it moves, flatter across it, never more than 25 % / 20 %.
 */
private fun squash(f: Float): Pair<Float, Float> {
    val a = abs(f)
    return 1f / (1f - min(a * 0.75f, 0.2f)) to (1f - min(a * 0.25f, 0.2f))
}

/** A component's tint colour by name ([d] when it has none). */
internal fun iosTint(v: String?, d: Long): Long = when (v) {
    "blue" -> IOS.blue; "green" -> IOS.green; "red" -> IOS.red; "orange" -> IOS.orange; "purple" -> IOS.purple
    "pink" -> IOS.pink; "indigo" -> IOS.indigo; "black" -> IOS.label; else -> d
}

internal fun Node.rect(): Rect = Rect(x, y, x + w, y + h)

internal fun iosProps(root: Node): Map<String, String> = (componentFor(root.libKey)?.defaults ?: emptyMap()) + root.libProps

private fun Map<String, String>.pInt(k: String, d: Int) = this[k]?.toFloatOrNull()?.roundToInt() ?: d

private fun children(nodes: List<Node>): Map<String?, List<Node>> = nodes.groupBy { it.parentId }

private fun descendantsOf(tree: Map<String?, List<Node>>, id: String): HashSet<String> {
    val out = HashSet<String>()
    val stack = ArrayList<String>().apply { add(id) }
    while (stack.isNotEmpty()) {
        val c = stack.removeAt(stack.lastIndex)
        tree[c]?.forEach { if (out.add(it.id)) stack += it.id }
    }
    return out
}

private fun childNamed(nodes: List<Node>, parent: String, name: String): Node? = nodes.firstOrNull { it.parentId == parent && it.name == name }

/** The smallest visible part named one of [names] under [w], inside [root]. */
internal fun partAt(nodes: List<Node>, root: Node, w: Offset, names: Set<String>): Node? {
    val ids = descendantsOf(children(nodes), root.id)
    return nodes.filter { it.id in ids && it.visible && it.name in names && it.rect().contains(w) }.minByOrNull { it.w * it.h }
}

/** Rubber band: follows [x] at first, then ever more slowly, never past [limit]. */
internal fun rubber(x: Float, limit: Float): Float {
    if (limit <= 0f) return 0f
    val a = abs(x)
    return sign(x) * limit * (1f - 1f / (a / limit * 0.55f + 1f))
}

/** Clamps [v] to [lo]..[hi], letting it go a little past either end with a rubber band. */
internal fun clampRubber(v: Float, lo: Float, hi: Float, limit: Float): Float = when {
    v < lo -> lo + rubber(v - lo, limit)
    v > hi -> hi + rubber(v - hi, limit)
    else -> v
}

internal fun mix(a: Long, b: Long, t: Float): Long {
    val k = t.coerceIn(0f, 1f)
    fun ch(s: Int): Long {
        val x = (a shr s) and 0xFF
        val y = (b shr s) and 0xFF
        return ((x + (y - x) * k).roundToInt().toLong().coerceIn(0, 255)) shl s
    }
    return ch(24) or ch(16) or ch(8) or ch(0)
}

internal fun alpha(c: Long, a: Float): Long = (c and 0xFFFFFFL) or ((((c shr 24) and 0xFF) * a.coerceIn(0f, 1f)).roundToInt().toLong() shl 24)


/**
 * A part turned into a drop of clear glass (a switch knob, a slider thumb, the selection of a tab bar), as
 * Kyant0/AndroidLiquidGlass's catalog draws it: no frost, a lens with chromatic aberration — lens(5, 10) on a 24 pt
 * knob, lens(10, 14) on the tab bar's drop — and a faint 4 pt shadow. [tab]: the tab bar's drop.
 */
private fun lensEffects(h: Float, tab: Boolean = false) = listOf(
    Effect(EffectType.DROP_SHADOW, color = if (tab) 0x1A000000L else 0x0D000000L, y = if (tab) 4f else 0.7f, blur = if (tab) 24f else 4f),
    if (tab) Effect(EffectType.GLASS, blur = 0f, refraction = 70f, depth = 10f.coerceAtMost(h / 2f), dispersion = 50f, light = 100f)
    else Effect(EffectType.GLASS, blur = 0f, refraction = 100f, depth = (h * 5f / 24f).coerceIn(3f, 10f), dispersion = 50f, light = 70f),
)

// ------------------------------------------------------------------ starting a touch

/** What an iOS part does with a finger put down at [w] (null: not an iOS part). */
internal fun iosTouchStart(nodes: List<Node>, hit: PlayHit, w: Offset, frame: String, serial: Int): IosTouch? {
    val root = hit.root ?: return null
    val key = root.libKey ?: return null
    if (isOneUi(key)) return ouiTouchStart(nodes, root, w, frame, serial)
    if (!key.startsWith("ios-")) return null
    val p = iosProps(root)
    fun t(kind: IosKind, target: Node?, start: Float = 0f) = IosTouch(serial, frame, root.id, key, kind, target?.id, w, start = start)
    fun at(vararg n: String) = partAt(nodes, root, w, n.toSet())
    fun glassAt(): Node? {
        val ids = descendantsOf(children(nodes), root.id) + root.id
        return nodes.filter { it.id in ids && it.visible && it.rect().contains(w) && it.effects.any { e -> e.visible && e.type == EffectType.GLASS } }
            .minByOrNull { it.w * it.h }
    }
    return when (key) {
        "ios-toggle" -> if (p["disabled"] == "true") t(IosKind.NONE, null) else t(IosKind.SWITCH, childNamed(nodes, root.id, "Knob"), if (p["on"] == "true") 1f else 0f)
        "ios-slider" -> t(IosKind.SLIDER, childNamed(nodes, root.id, "Handle"))
        "ios-segmented" -> childNamed(nodes, root.id, "Selection")?.let { t(IosKind.LENS, it, it.x + it.w / 2f) } ?: t(IosKind.NONE, null)
        "ios-tabbar" -> {
            val bar = childNamed(nodes, root.id, "Bar")
            val sel = bar?.let { childNamed(nodes, it.id, "Selection") }
            if (bar != null && sel != null && bar.rect().contains(w)) t(IosKind.LENS, sel, sel.x + sel.w / 2f)
            else glassAt()?.let { t(IosKind.GLASS, it) } ?: t(IosKind.NONE, null)
        }
        "ios-sheet" -> at("Close", "Done")?.let { t(IosKind.GLASS, it) } ?: t(IosKind.SHEET, root)
        "ios-notification" -> t(IosKind.BANNER, root)
        "ios-picker" -> t(IosKind.PICKER, root, (p.pInt("selected", 1) - 1).toFloat())
        "ios-page-control" -> t(IosKind.PAGES, root)
        "ios-menu", "ios-action-sheet", "ios-alert", "ios-edit-menu" -> t(IosKind.SCRUB, null)
        "ios-keyboard" -> t(IosKind.KEY, null)
        "ios-stepper" -> at("Minus", "Plus")?.let { t(IosKind.STEPPER, it) } ?: t(IosKind.NONE, null)
        "ios-list" -> {
            val row = at("Row")
            // Rows with a switch don't light up (the switch is what reacts); plain rows without an action neither
            if (row == null || p["accessory"] == "toggle" || p["accessory"] == "none") t(IosKind.NONE, null) else t(IosKind.HIGHLIGHT, row)
        }
        "ios-button" -> if (p["style"] == "glass" || p["style"] == "prominent") t(IosKind.GLASS, root) else t(IosKind.DIM, root)
        "ios-navbar", "ios-toolbar", "ios-search" -> glassAt()?.let { t(IosKind.GLASS, it) } ?: t(IosKind.NONE, null)
        "ios-datepicker" -> at("Previous", "Next")?.let { t(IosKind.DIM, it) } ?: t(IosKind.NONE, null)
        "ios-pulldown" -> t(IosKind.DIM, root)
        "ios-date-compact" -> at("Date", "Time")?.let { t(IosKind.DIM, it) } ?: t(IosKind.NONE, null)
        else -> t(IosKind.NONE, null)
    }
}

/** The menu item / action / key under the finger now (for parts you slide a finger across). */
internal fun iosItemAt(nodes: List<Node>, t: IosTouch, w: Offset): Node? {
    val root = nodes.firstOrNull { it.id == t.root } ?: return null
    return when (t.kind) {
        IosKind.SCRUB -> partAt(nodes, root, w, setOf("Item", "Action", "Cancel", "Button", "More"))
        IosKind.KEY -> partAt(nodes, root, w, setOf("Key", "Shift", "Delete", "Numbers", "Space", "Return"))
        else -> null
    }
}

/** The text a key types (null: Shift, 123…). */
internal fun iosKeyText(nodes: List<Node>, key: Node): String? = when (key.name) {
    "Key" -> nodes.firstOrNull { it.parentId == key.id && it.type == NodeType.TEXT }?.text
    "Space" -> " "
    else -> null
}

// ------------------------------------------------------------------ the segmented control / tab bar lens

/** The container a lens slides in, its inset, and how many items it has. */
internal fun iosLensTrack(nodes: List<Node>, t: IosTouch): Triple<Node, Float, Int>? {
    val root = nodes.firstOrNull { it.id == t.root } ?: return null
    val p = iosProps(root)
    return when (t.key) {
        "oui-subtabs" -> Triple(root, when (p["style"]) { "inset" -> 4f; "block" -> 3f; else -> 0f }, nodes.count { it.parentId == root.id && it.name == "Tab" }.coerceAtLeast(1))
        "oui-tabbar" -> childNamed(nodes, root.id, "Bar")?.let { b -> Triple(b, if (p["content"] == "icon") 6f else 8f, nodes.count { it.parentId == b.id && it.name == "Tab" }.coerceAtLeast(1)) }
        "ios-segmented" -> Triple(root, 2f, p["items"].orEmpty().split(',').count { it.isNotBlank() }.coerceIn(1, 6))
        "ios-tabbar" -> childNamed(nodes, root.id, "Bar")?.let { Triple(it, 4f, p.pInt("count", 4).coerceIn(2, 5)) }
        else -> null
    }
}

/** Which item (0-based) the lens at [x] is over, and that item's centre. */
internal fun iosLensIndex(nodes: List<Node>, t: IosTouch, x: Float): Pair<Int, Float>? {
    val (c, pad, n) = iosLensTrack(nodes, t) ?: return null
    val iw = (c.w - pad * 2f) / n
    val i = ((x - c.x - pad) / iw).toInt().coerceIn(0, n - 1)
    return i to (c.x + pad + iw * (i + 0.5f))
}

// ------------------------------------------------------------------ geometry helpers

/** Scales a node's look by [k] (sizes, text, strokes, effects, path points), keeping its centre. */
private fun Node.zoom(k: Float): Node {
    if (k == 1f) return this
    val nw = w * k
    val nh = h * k
    return copy(
        x = x + (w - nw) / 2f, y = y + (h - nh) / 2f, w = nw, h = nh, cornerRadius = cornerRadius * k, cornerRadii = cornerRadii.map { it * k },
        fontSize = fontSize * k, letterSpacing = letterSpacing * k, lineHeight = lineHeight * k,
        strokes = strokes.map { it.copy(width = it.width * k) },
        effects = effects.map { it.copy(x = it.x * k, y = it.y * k, blur = it.blur * k, spread = it.spread * k, depth = it.depth * k) },
        points = points.map { it.scaled(k, k) }, segs = segs.scaled(k, k),
    )
}

/**
 * The part [id] swells and stretches: its box scales by ([sx], [sy]) about its centre, what's inside it
 * grows by [k] (and spreads with the box), everything moves by [shift].
 */
internal fun List<Node>.swell(id: String, sx: Float, sy: Float, k: Float, shift: Offset): List<Node> {
    val g = firstOrNull { it.id == id } ?: return this
    val ids = descendantsOf(children(this), id)
    val c = Offset(g.x + g.w / 2f, g.y + g.h / 2f)
    return map { n ->
        when {
            n.id == id -> {
                val nw = n.w * sx
                val nh = n.h * sy
                val capsule = n.cornerRadius >= min(n.w, n.h) / 2f - 0.5f
                n.copy(
                    x = c.x - nw / 2f + shift.x, y = c.y - nh / 2f + shift.y, w = nw, h = nh,
                    cornerRadius = if (capsule) min(nw, nh) / 2f else n.cornerRadius * min(sx, sy),
                    cornerRadii = n.cornerRadii.map { it * min(sx, sy) },
                )
            }
            n.id in ids -> {
                val nc = Offset(n.x + n.w / 2f, n.y + n.h / 2f)
                val pc = Offset(c.x + (nc.x - c.x) * sx, c.y + (nc.y - c.y) * sy) + shift
                val z = n.zoom(k)
                z.copy(x = pc.x - z.w / 2f, y = pc.y - z.h / 2f)
            }
            else -> n
        }
    }
}

internal fun List<Node>.moveTree(id: String, d: Offset): List<Node> {
    if (d == Offset.Zero) return this
    val ids = descendantsOf(children(this), id) + id
    return map { if (it.id in ids) it.copy(x = it.x + d.x, y = it.y + d.y) else it }
}

private fun List<Node>.edit(id: String?, f: (Node) -> Node): List<Node> = if (id == null) this else map { if (it.id == id) f(it) else it }

/** Light where the finger touches glass: a soft white spot under it. */
private fun Node.glow(at: Offset, strength: Float): Node {
    if (strength <= 0.01f || w <= 0f || h <= 0f) return this
    val fx = ((at.x - x) / w).coerceIn(0f, 1f)
    val fy = ((at.y - y) / h).coerceIn(0f, 1f)
    // A little light all over and a soft spot under the finger, as the glass is pressed (Kyant0's InteractiveHighlight)
    val r = min(w, h) * 1.5f
    val wash = Fill(alpha(0xFFFFFFFFL, 0.08f * strength))
    val glow = Fill(
        type = FillType.RADIAL, stops = listOf(GradientStop(0f, alpha(0xFFFFFFFFL, 0.2f * strength)), GradientStop(0.5f, alpha(0xFFFFFFFFL, 0.2f * strength)), GradientStop(1f, 0x00FFFFFFL)),
        from = Pt(fx, fy), to = Pt(fx + r / w, fy),
    )
    return copy(fills = fills + wash + glow, effects = effects.map { if (it.type == EffectType.GLASS) it.copy(light = (it.light + 25f * strength).coerceAtMost(100f)) else it })
}

// ------------------------------------------------------------------ the look

/**
 * The page with the touched iOS part as it looks right now. [press] is 0 (at rest) … 1 (held; springs can
 * overshoot), [pull] the elastic pull or swipe, [pos] the switch position / lens centre / picker scroll, [speed] the
 * finger's sideways speed, smoothed (a drop stretches with it); [sx] / [sy] the drop's own swell, two springs with
 * different damping (after Kyant0/AndroidLiquidGlass), which is what makes it wobble like liquid.
 */
internal fun iosLook(nodes: List<Node>, t: IosTouch, press: Float, pull: Offset, pos: Float, fit: (List<Node>) -> List<Node>, speed: Float = 0f, sx: Float = 1f, sy: Float = 1f): List<Node> {
    val root = nodes.firstOrNull { it.id == t.root } ?: return nodes
    if (isOneUi(t.key)) return ouiLook(nodes, root, t, press, pull, pos, fit)
    val pr = press.coerceIn(-0.2f, 1.3f)
    val pin = pr.coerceIn(0f, 1f)
    val target = t.target?.let { id -> nodes.firstOrNull { it.id == id } }
    return when (t.kind) {
        IosKind.NONE -> nodes
        IosKind.GLASS -> {
            val g = target ?: return nodes
            val m = min(g.w, g.h).coerceAtLeast(1f)
            val big = max(g.w, g.h).coerceAtLeast(1f)
            // Lifts 4 pt under the finger, as Kyant0/AndroidLiquidGlass's LiquidButton…
            val lift = 1f + 4f / g.h.coerceAtLeast(1f) * pr
            // …and follows the finger like a drop: it moves after it (tanh, so less and less), and grows only toward it —
            // the far edge stays where it was, the near one is drawn out (a soft limit, so a long pull never balloons)
            val lean = Offset(m * tanh(0.05f * pull.x / m), m * tanh(0.05f * pull.y / m))
            val reachX = 1.5f * tanh(abs(pull.x) / (1.5f * big))
            val reachY = 1.5f * tanh(abs(pull.y) / (1.5f * big))
            val ang = kotlin.math.atan2(pull.y, pull.x)
            val ex = 6f / g.h.coerceAtLeast(1f) * abs(kotlin.math.cos(ang)) * reachX * (g.w / g.h).coerceAtMost(1f)
            val ey = 6f / g.w.coerceAtLeast(1f) * abs(kotlin.math.sin(ang)) * reachY * (g.h / g.w).coerceAtMost(1f)
            val kx = lift + ex
            val ky = lift + ey
            val drawn = Offset(kotlin.math.sign(pull.x) * ex * g.w / 2f, kotlin.math.sign(pull.y) * ey * g.h / 2f)
            val shift = lean + drawn
            nodes.swell(g.id, kx, ky, lift, shift).edit(g.id) { it.glow(t.at, if (t.finger && t.inside) pin else pin * 0.6f) }
        }
        IosKind.DIM -> {
            val g = target ?: return nodes
            val p = iosProps(root)
            // A button with a background darkens it; text and symbols alone fade, as UIKit does
            val filled = g.fills.any { it.visible } && p["style"] != "plain"
            if (filled) nodes.edit(g.id) { it.copy(fills = it.fills + Fill(alpha(0x2E000000L, pin))) }
            else nodes.edit(g.id) { it.copy(opacity = it.opacity * (1f - 0.7f * pin)) }
        }
        IosKind.HIGHLIGHT, IosKind.STEPPER -> {
            val g = target ?: return nodes
            val c = if (t.kind == IosKind.HIGHLIGHT) 0xFFD1D1D6L else 0x1F000000L
            nodes.edit(g.id) { it.copy(fills = it.fills + Fill(alpha(c, pin))) }
        }
        IosKind.SCRUB -> {
            val item = if (t.finger) iosItemAt(nodes, t, t.at) else null
            val it0 = item ?: return nodes
            val dark = iosProps(root)["appearance"] == "dark"
            val c = when (it0.name) {
                "Button" -> 0x26000000L
                else -> if (dark) 0x26FFFFFFL else 0x1F000000L
            }
            nodes.edit(it0.id) { n ->
                n.copy(fills = n.fills + Fill(alpha(c, pin)), cornerRadius = if (n.cornerRadius == 0f) min(20f, n.h / 2.6f) else n.cornerRadius)
            }
        }
        IosKind.KEY -> {
            val key = (if (t.finger) iosItemAt(nodes, t, t.at) else null) ?: return nodes
            if (pin < 0.5f) return nodes
            when (key.name) {
                "Key" -> keyPopup(nodes, root, key)
                "Space", "Return" -> nodes.edit(key.id) { it.copy(fills = listOf(Fill(if (key.name == "Space") 0xFFADB3BCL else 0xFFFFFFFFL))) }
                else -> nodes.edit(key.id) { it.copy(fills = listOf(Fill(IOS.white))) }
            }
        }
        IosKind.SWITCH -> {
            val knob = target ?: return nodes
            val inset = (root.h - knob.h) / 2f
            val travel = root.w - inset * 2f - knob.w
            val p = iosProps(root)
            val onC = iosTint(p["tint"], IOS.green)
            val f = pos
            val (vx, vy) = squash(speed / travel.coerceAtLeast(1f) / 50f)
            val nw = knob.w * sx * vx
            val nh = knob.h * sy * vy
            val cx = root.x + inset + knob.w / 2f + f * travel
            val cy = knob.y + knob.h / 2f
            val a = 1f - 0.9f * pin
            nodes.map {
                when (it.id) {
                    root.id -> it.copy(fills = listOf(Fill(mix(IOS.fill2, onC, f))))
                    knob.id -> it.copy(
                        x = cx - nw / 2f, y = cy - nh / 2f, w = nw, h = nh, cornerRadius = nh / 2f,
                        fills = listOf(Fill(alpha(IOS.white, a))), effects = if (pin < 0.15f) it.effects else lensEffects(nh),
                    )
                    else -> it
                }
            }
        }
        IosKind.SLIDER -> {
            val hd = target ?: return nodes
            val (vx, vy) = squash(speed / root.w.coerceAtLeast(1f) * 10f)
            val nw = hd.w * sx * vx
            val nh = hd.h * sy * vy
            // Past either end the track stretches after the finger, a little
            val over = if (!t.finger) 0f else when {
                t.at.x > root.x + root.w -> rubber(t.at.x - root.x - root.w, 10f)
                t.at.x < root.x -> rubber(t.at.x - root.x, 10f)
                else -> 0f
            } * pin
            val cx = hd.x + hd.w / 2f + over
            val cy = hd.y + hd.h / 2f
            val a = 1f - 0.9f * pin
            nodes.map {
                when {
                    it.id == hd.id -> it.copy(
                        x = cx - nw / 2f, y = cy - nh / 2f, w = nw, h = nh, cornerRadius = nh / 2f,
                        fills = listOf(Fill(alpha(IOS.white, a))), effects = if (pin < 0.15f) it.effects else lensEffects(nh),
                    )
                    it.parentId == root.id && (it.name == "Track" || it.name == "Fill") ->
                        if (over > 0f) it.copy(w = it.w + over) else if (over < 0f) it.copy(x = it.x + over, w = it.w - over) else it
                    else -> it
                }
            }.let { l -> if (pin >= 0.15f) l.filter { it.id != hd.id } + l.first { it.id == hd.id } else l }
        }
        IosKind.LENS -> {
            val sel = target ?: return nodes
            val (cont, pad, count) = iosLensTrack(nodes, t) ?: return nodes
            val bar = t.key == "ios-tabbar"
            val itemW = ((cont.w - pad * 2f) / count).coerceAtLeast(1f)
            // The selection lifts into a drop (bigger than the bar), squashed by its speed
            val (vx, vy) = squash(speed / itemW / 10f)
            val nw = sel.w * sx * vx
            val nh = sel.h * sy * vy
            val half = sel.w / 2f
            val cx = clampRubber(pos, cont.x + pad + half, cont.x + cont.w - pad - half, 10f)
            val cy = sel.y + sel.h / 2f
            val base = sel.fills.firstOrNull()?.color ?: IOS.white
            val lens = sel.copy(
                x = cx - nw / 2f, y = cy - nh / 2f, w = nw, h = nh, cornerRadius = nh / 2f,
                // At rest the grey pill; lifted, a clear drop with a breath of shade
                fills = listOf(Fill(mix(base, 0x08000000L, pin))),
                effects = if (pin < 0.12f) sel.effects else lensEffects(nh, tab = true),
            )
            var l = if (pin >= 0.12f) nodes.filter { it.id != sel.id } + lens else nodes.map { if (it.id == sel.id) lens else it }
            if (pin > 0.01f) {
                val p = iosProps(root)
                val tint = iosTint(p["tint"], IOS.blue)
                val plain = if (p["appearance"] == "dark") IOS.white else IOS.label
                val tree = children(l)
                val items = l.filter { it.parentId == cont.id && (it.name == "Tab" || it.name == "Segment") }
                val tinted = ArrayList<Node>()
                val clipId = "ios-drop-tint"
                for (item in items) {
                    // Every tab grows a little while the bar is held; the one under the drop, a little more
                    val ov = (1f - abs(item.x + item.w / 2f - cx) / (item.w * 0.8f)).coerceIn(0f, 1f)
                    val z = 1f + (if (bar) 0.12f else 0f) * pin + 0.08f * pin * ov
                    if (z > 1.002f) l = l.swell(item.id, z, z, z, Offset.Zero)
                    if (bar) {
                        val ids = descendantsOf(tree, item.id)
                        // Outside the drop every tab is plain; inside it, its icon and label take the tint (a tinted copy
                        // cut to the drop's shape, like Kyant0's tinted tabs seen through the lens)
                        l = l.map { n ->
                            if (n.id in ids && (n.type == NodeType.PATH || n.type == NodeType.TEXT) && n.fills.isNotEmpty())
                                n.copy(fills = listOf(Fill(mix(n.fills[0].color, plain, pin))))
                            else n
                        }
                        for (n in l) if (n.id in ids && (n.type == NodeType.PATH || n.type == NodeType.TEXT) && n.fills.isNotEmpty())
                            tinted += n.copy(id = "ios-tint-" + n.id, parentId = clipId, fills = listOf(Fill(tint)), effects = emptyList())
                    }
                }
                if (tinted.isNotEmpty()) {
                    // Under the drop, so the drop bends the tinted copy (not the plain icon under it) — no doubled icons
                    val clip = Node(clipId, NodeType.FRAME, "Tint", cont.id, lens.x, lens.y, lens.w, lens.h, cornerRadius = lens.cornerRadius, clip = true, opacity = pin)
                    val at = l.indexOfFirst { it.id == lens.id }.let { if (it < 0) l.size else it }
                    l = l.subList(0, at) + clip + tinted + l.subList(at, l.size)
                }
            }
            // The whole bar swells a touch and leans after the finger (a few points at most)
            if (bar && pr > 0.001f) {
                val k = 1f + 16f / cont.w.coerceAtLeast(1f) * pr
                val frac = ((t.at.x - t.down.x) / cont.w.coerceAtLeast(1f)).coerceIn(-1f, 1f)
                val lean = 4f * sign(frac) * (1f - (1f - abs(frac)) * (1f - abs(frac))) * pin
                l = l.swell(cont.id, k, k, k, Offset(lean, 0f))
            }
            l
        }
        IosKind.SHEET, IosKind.BANNER -> nodes.moveTree(root.id, Offset(0f, pull.y))
        IosKind.PAGES -> {
            val k = 1f + 0.12f * pr
            nodes.swell(root.id, k, k, k, Offset.Zero)
        }
        IosKind.PICKER -> {
            val n = iosProps(root)["items"].orEmpty().split(',').count { it.isNotBlank() }.coerceAtLeast(1)
            val c = clampRubber(t.start - pos, 0f, (n - 1).toFloat(), 0.6f)
            if (abs(c - t.start) < 0.001f) nodes
            else nodes.withComponentProps(root.id, iosProps(root) + ("_c" to c.toString()), fit)
        }
    }
}

/** A letter key pressed: the key grows up into a balloon with the letter big in it, like the iOS keyboard. */
private fun keyPopup(nodes: List<Node>, kb: Node, key: Node): List<Node> {
    val text = nodes.firstOrNull { it.parentId == key.id && it.type == NodeType.TEXT }?.text ?: return nodes
    val bw = key.w + 22f
    val bh = key.h * 2.15f
    val bx = (key.x + key.w / 2f - bw / 2f).coerceIn(kb.x + 1f, kb.x + kb.w - bw - 1f)
    val by = key.y + key.h - bh
    val bubble = Node(
        "ios-key-preview", NodeType.FRAME, "Key preview", kb.id, bx, by, bw, bh, cornerRadius = 12f,
        fills = listOf(Fill(IOS.white)),
        effects = listOf(Effect(EffectType.DROP_SHADOW, color = 0x40000000L, y = 1f, blur = 0f), Effect(EffectType.DROP_SHADOW, color = 0x29000000L, y = 3f, blur = 10f)),
    )
    val letter = Node(
        "ios-key-preview-letter", NodeType.TEXT, "Letter", bubble.id, bx, by + 8f, bw, 46f,
        text = text, fontSize = 38f, fontWeight = 300, font = FontKind.SANS, fontFamily = "SF Pro", fills = listOf(Fill(IOS.label)),
        autoWidth = false, textAlign = TextAlignment.CENTER,
    )
    return nodes + bubble + letter
}
