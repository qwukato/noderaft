// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import app.maket.model.AutoLayout
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.FillType
import app.maket.model.FontKind
import app.maket.model.GradientStop
import app.maket.model.LayoutAlign
import app.maket.model.LayoutDirection
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.StrokeStyle
import app.maket.model.TextAlignment
import app.maket.model.newId
import app.maket.ui.tr
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// ================================================================================================
// One UI components (Samsung Galaxy), drawn from scratch for a 412 dp wide phone: rounded focus blocks on a grey page,
// big reachable titles, floating pill bars at the bottom. Colours, sizes, corners and text styles follow the values of
// One UI 9 as the community One UI Design Kit 4.0 (That Josh Guy, DalgleishGX) measures it: 392 dp blocks with 26 dp
// corners, 64 / 85 dp rows, 40 × 22 switches, frosted 54 dp bars. Icons are the basic pack (Phosphor, MIT) and the
// coloured Settings icons brought in by the project's owner (OneIcons.kt). Not made or endorsed by Samsung. More parts are in OneUiKit.kt.
// Everything interactive is a configurable component, so Play mode can press, drag and pick in it (OneUiPlay.kt).
// ================================================================================================

/** The orange of One UI badges. */
private const val OUI_BADGE = 0xFFEF5E16L

/** One UI colours in light or dark. */
internal class Oui(val dark: Boolean, accent: String?) {
    val bg = if (dark) 0xFF010102L else 0xFFF1F1F3L
    val card = if (dark) 0xFF17171AL else 0xFFFCFCFFL
    val text = if (dark) 0xFFFFFFFFL else 0xFF000000L
    val sub = 0xFF848487L
    val hint = 0xFF848487L
    /** Small headings over a block. */
    val heading = 0xFF848487L
    val divider = if (dark) 0xFF3A3A3CL else 0xFFEAEAEAL
    val control = if (dark) 0xFF2E2E30L else 0xFFE8E8EAL
    /** A switch that is off, an empty check. */
    val controlStrong = if (dark) 0xFF848487L else 0xFF9A999EL
    /** The part of a slider still ahead. */
    val rail = if (dark) 0xFF848487L else 0xFFD4D4D8L
    /** Frosted glass of bars and menus floating over content, and what is chosen on it. */
    val float = if (dark) 0x992E2E30L else 0xB3FCFCFFL
    val floatOn = if (dark) 0xB32E2E30L else 0xE6FCFCFFL
    /** Icons and labels on that glass which aren't chosen. */
    val nav = if (dark) 0x99FFFFFFL else 0x99000000L
    val pop = if (dark) 0xB32E2E30L else 0xCCFCFCFFL
    val solid = if (dark) 0xFF2E2E30L else 0xFFFCFCFFL
    val white = 0xFFFFFFFFL
    val error = 0xFFD93E36L

    /** Sliders, tabs, icons, links. */
    val accent: Long = when (accent) {
        "green" -> 0xFF1DB862L
        "orange" -> 0xFFF0803CL
        "red" -> 0xFFEA504EL
        "purple" -> 0xFF7A5AF5L
        "mono" -> text
        else -> 0xFF387AFFL
    }
    /** Contained buttons. */
    val button: Long = this.accent
    /** Switches and check marks when on. */
    val on: Long = this.accent
    val onAccent = if (accent == "mono" && dark) 0xFF010102L else white
}

internal fun Map<String, String>.oui() = Oui(this["appearance"] == "dark", this["accent"])
internal fun Map<String, String>.obool(k: String) = this[k] == "true"
internal fun Map<String, String>.onum(k: String, d: Float) = this[k]?.toFloatOrNull() ?: d
internal fun Map<String, String>.oint(k: String, d: Int) = this[k]?.toFloatOrNull()?.roundToInt() ?: d
/** A comma-separated setting; blanks are kept, so "a,,c" leaves the second one empty. */
internal fun Map<String, String>.olist(k: String): List<String> = this[k].orEmpty().let { if (it.isBlank()) emptyList() else it.split(',').map { s -> s.trim() } }
internal fun Map<String, String>.obits(k: String): List<Boolean> = olist(k).map { it == "1" || it == "true" }
internal fun Map<String, String>.owide(d: Float, min: Float): Float = (this["_w"]?.toFloatOrNull() ?: this["width"]?.toFloatOrNull() ?: d).coerceAtLeast(min)

private fun t(en: String, ru: String): () -> String = { tr(en, ru) }
internal val appearanceP = ChoiceProp("appearance", t("Appearance", "Оформление"), listOf("light" to t("Light", "Светлое"), "dark" to t("Dark", "Тёмное")))
internal val accentP = ChoiceProp("accent", t("Accent", "Акцент"), listOf(
    "blue" to t("Blue", "Синий"), "green" to t("Green", "Зелёный"), "orange" to t("Orange", "Оранжевый"),
    "red" to t("Red", "Красный"), "purple" to t("Purple", "Фиолетовый"), "mono" to t("Monochrome", "Монохром"),
))
internal fun widthP(min: Float = 120f, max: Float = 1200f) = NumberProp("width", t("Width", "Ширина"), min, max)

internal fun oRow(gap: Float = 0f, padH: Float = 0f, justify: LayoutAlign = LayoutAlign.START, hug: Boolean = false, padV: Float = 0f) =
    AutoLayout(LayoutDirection.HORIZONTAL, gap = gap, paddingH = padH, paddingV = padV, align = LayoutAlign.CENTER, hug = hug, justify = justify)
internal fun oCol(gap: Float = 0f, padH: Float = 0f, padV: Float = 0f, align: LayoutAlign = LayoutAlign.START, justify: LayoutAlign = LayoutAlign.START, hugH: Boolean = false) =
    AutoLayout(LayoutDirection.VERTICAL, gap = gap, paddingH = padH, paddingV = padV, align = align, hug = false, justify = justify, hugW = false, hugH = hugH)

/** A box whose content sits exactly in its middle. */
internal fun B.oCell(
    name: String, x: Float, y: Float, w: Float, h: Float, parent: String?, fill: Long? = null, radius: Float = 0f, effects: List<Effect> = emptyList(),
    justify: LayoutAlign = LayoutAlign.CENTER, gap: Float = 0f, padH: Float = 0f, stroke: StrokeStyle? = null, clip: Boolean = false,
) = frame(name, x, y, w, h, parent, fill = fill, radius = radius, stroke = stroke, layout = oRow(gap, padH, justify), effects = effects, clip = clip)

/** Text in One UI's face ([ONE_FONT]). */
internal fun B.oText(
    name: String, text: String, parent: String?, size: Float = 17f, weight: Int = 400, color: Long, width: Float? = null,
    align: TextAlignment = TextAlignment.LEFT, x: Float = 0f, y: Float = 0f,
): String = node(Node(
    newId(), NodeType.TEXT, name, null, 0f, 0f, width ?: 10f, size * 1.2f, text = text, fontSize = size, fontWeight = weight,
    font = FontKind.SANS, fontFamily = ONE_FONT, fills = listOf(Fill(color)), autoWidth = width == null, textAlign = align,
), x, y, parent)

internal fun B.oIcon(name: String?, parent: String?, color: Long, size: Float = 24f, x: Float = 0f, y: Float = 0f, filled: Boolean = false): String {
    // Filled signs that One UI draws its own way (Wi-Fi is arcs, not a fan)
    val v = (if (filled) oneSigns[name]?.let { OneIcons.vector(it) } else null) ?: basicIconByName(name, filled) ?: basicIconByName("Star", filled)!!
    return icon(v, x, y, parent, color, size)
}

/** Letter widths of the app's face in hundredths of the size (its bold cut, rounded up), narrow to wide. */
private val oGlyphs: Map<Char, Int> = buildMap {
    listOf(
        22 to "’", 24 to " ", 26 to "',.l|·", 28 to "`i", 30 to "Ij", 32 to "!:;", 36 to "[]", 38 to "r°", 40 to "()f{}", 42 to "\"-t“”", 44 to "/1\\_", 46 to "г", 48 to "sz•", 50 to "*зстэ", 52 to "?", 54 to "Lakxаеёь", 56 to "\$37FJcev–вучя", 58 to "269hnuyГкнпх", 60 to "5ET^bdoqЕЁЗийлор", 62 to "8BPSgpбдц", 64 to "#+4<=>Z«»×", 66 to "&0RYБРТЬъ", 68 to "KX~В", 70 to "DКСУЧЭЯ", 72 to "AU…АХ", 74 to "CV", 76 to "GHИЙЛНПм", 78 to "NЦ", 80 to "OQы", 82 to "%ДОЪф", 84 to "w", 86 to "Mжшю", 88 to "mщ", 90 to "Ф", 96 to "Ы", 98 to "М", 100 to "@W", 106 to "Ш", 108 to "Ж", 110 to "—Щ", 112 to "Ю", 120 to "№"
    ).forEach { (w, chars) -> chars.forEach { put(it, w) } }
}

/** How wide [text] is on one line at [size]. */
internal fun oWidth(text: String, size: Float): Float = text.sumOf { oGlyphs[it] ?: 70 } * size / 100f

/** The size at which [text] fits [width]: the given one, or down to 7/10 of it. */
internal fun oSize(text: String, width: Float, size: Float): Float {
    val w = oWidth(text, size) + 1f
    return if (w <= width) size else (size * width / w).coerceAtLeast(size * 0.7f)
}

/** One line in [width]: the text gets a little smaller first ([oSize]); only what still doesn't fit ends in "…". */
internal fun oFit(text: String, width: Float, size: Float): String {
    val at = oSize(text, width, size)
    if (oWidth(text, at) <= width) return text
    var n = text.length - 1
    while (n > 1 && oWidth(text.take(n).trimEnd() + "…", at) > width) n--
    return text.take(n).trimEnd() + "…"
}
/** The end of a typed line (the caret's side). */
internal fun oTail(text: String, width: Float, size: Float): String {
    val line = text.substringAfterLast('\n')
    val n = (width / (size * 0.54f)).toInt().coerceAtLeast(3)
    return if (line.length <= n) line else "…" + line.takeLast(n - 1)
}

internal val floatShadow = listOf(
    Effect(EffectType.DROP_SHADOW, color = 0x1F000000L, y = 3f, blur = 16f),
)
internal val floatFx = floatShadow + Effect(EffectType.BACKGROUND_BLUR, blur = 28f)
internal val popShadow = listOf(Effect(EffectType.DROP_SHADOW, color = 0x1F000000L, y = 5f, blur = 24f), Effect(EffectType.BACKGROUND_BLUR, blur = 32f))

internal fun oui(
    id: String, title: () -> String, props: List<LibProp>, defaults: Map<String, String>,
    visibleIf: (LibProp, Map<String, String>) -> Boolean = { _, _ -> true }, accent: Boolean = true,
    build: B.(Map<String, String>) -> Unit,
) = ParamComponent(
    id, title, props + (if (accent) listOf(accentP) else emptyList()) + appearanceP,
    defaults + mapOf("appearance" to "light") + (if (accent) mapOf("accent" to "blue") else emptyMap()), visibleIf,
) { v ->
    build(v)
    // Marks the root, so Material theming leaves these colours alone
    if (nodes.isNotEmpty()) nodes[0] = nodes[0].copy(libKey = id)
    // One UI's corners run smoothly into the sides; full capsules and small bits stay plain
    for (i in nodes.indices) {
        val n = nodes[i]
        val flat = min(n.w, n.h) / 2f
        val grows = n.layout?.hugH == true
        if ((n.type == NodeType.FRAME || n.type == NodeType.RECT) && n.cornerSmoothing == 0f && n.cornerRadius >= 12f && (grows || n.cornerRadius < flat - 1f)) nodes[i] = n.copy(cornerSmoothing = 0.6f)
    }
}

// ------------------------------------------------------------------ controls

/** The kit's stand-in icon: four dots. */
internal const val O_DOTS = "ph:circles-four"
/** Filled icons read better on frosted bars; these have no filled form that looks like themselves. */
internal fun oFills(name: String?) = name !in setOf("Search", "Menu", "Add", "Close", "MoreVert", "MoreHoriz")

/** The switch: a 40 × 22 track with an 18 dp knob, 2 dp in. */
internal fun B.oSwitch(x: Float, y: Float, parent: String?, on: Boolean, c: Oui, name: String = "Switch"): String {
    val f = frame(name, x, y, 40f, 22f, parent, fill = if (on) c.on else c.controlStrong, radius = 11f)
    node(Node(newId(), NodeType.ELLIPSE, "Knob", null, 0f, 0f, 18f, 18f, fills = listOf(Fill(c.white))), if (on) 20f else 2f, 2f, f)
    return f
}

internal fun B.oCheck(parent: String?, on: Boolean, c: Oui): String {
    val f = oCell("Check", 0f, 0f, 24f, 24f, parent, fill = if (on) c.on else null, radius = 12f, stroke = if (on) null else StrokeStyle(c.controlStrong, 2f, align = 1))
    if (on) oIcon("Check", f, c.white, 16f)
    return f
}

internal fun B.oRadio(parent: String?, on: Boolean, c: Oui): String {
    val f = frame("Radio", 0f, 0f, 24f, 24f, parent, radius = 12f, stroke = StrokeStyle(if (on) c.on else c.controlStrong, 2f, align = 1))
    if (on) dot("Centre", 6f, 6f, 12f, f, c.on)
    return f
}

val OneButton = oui(
    "oui-button", t("One UI button", "Кнопка One UI"),
    listOf(
        ChoiceProp("style", t("Style", "Стиль"), listOf("filled" to t("Colour", "Цветная"), "gray" to t("Card", "Как карточка"), "outline" to t("Outlined", "Контурная"), "flat" to t("Text", "Текст"))),
        ChoiceProp("size", t("Size", "Размер"), listOf("small" to t("Small", "Маленькая"), "medium" to t("Medium", "Средняя"), "large" to t("Large", "Большая"))),
        TextProp("label", t("Label", "Подпись")), ToggleProp("showIcon", t("Icon", "Иконка")), IconProp("icon", t("Icon", "Иконка")), ToggleProp("disabled", t("Disabled", "Недоступна")),
    ),
    mapOf("style" to "filled", "size" to "large", "label" to "Button", "showIcon" to "true", "icon" to O_DOTS, "disabled" to "false"),
    visibleIf = { p, v -> p.key != "icon" || v.obool("showIcon") },
) { v ->
    val c = v.oui()
    val size = v["size"]
    val line = v["style"] == "outline"
    val h = v["_h"]?.toFloatOrNull()?.coerceAtLeast(24f) ?: when (size) { "small" -> if (line) 35f else 38f; "medium" -> 48f; else -> 60f }
    val fs = when (size) { "small" -> 14f; "medium" -> 16f; else -> 18f }
    val pad = when (size) { "small" -> 12f; "medium" -> 20f; else -> 28f }
    val (bg, fg) = when (v["style"]) { "gray" -> c.card to c.text; "flat" -> null to (if (v["accent"] == "mono") c.text else c.accent); "outline" -> null to c.accent; else -> c.button to c.onAccent }
    val label = v["label"].orEmpty().ifBlank { "Button" }
    // A large button is 248 dp wide and grows only for a longer label
    val w = v["_w"]?.toFloatOrNull() ?: if (size == "large" && !line) max(248f, label.length * 10.5f + 96f) else null
    val f = frame(tr("Button", "Кнопка"), 0f, 0f, w ?: 10f, h, fill = bg, radius = h / 2f, stroke = if (line) StrokeStyle(c.accent, 1.5f, align = 1) else null,
        layout = oRow(if (size == "small") 5f else 10f, pad, LayoutAlign.CENTER).let { if (w == null) it.copy(hugW = true, hugH = false) else it })
    if (v.obool("showIcon")) oIcon(v["icon"], f, fg, if (size == "small") 16f else fs + 4f, filled = v["icon"] == O_DOTS)
    oText("Label", label, f, fs, if (size == "small") 500 else 600, fg)
    if (v.obool("disabled")) nodes[0] = nodes[0].copy(opacity = 0.4f)
}

val OneIconButton = oui(
    "oui-icon-button", t("One UI icon button", "Кнопка-иконка One UI"),
    listOf(
        ChoiceProp("style", t("Style", "Стиль"), listOf("float" to t("Floating", "Парящая"), "filled" to t("Colour", "Цветная"), "plain" to t("No background", "Без фона"))),
        ChoiceProp("size", t("Size", "Размер"), listOf("medium" to t("Medium", "Средняя"), "large" to t("Large", "Большая"))),
        IconProp("icon", t("Icon", "Иконка")), ToggleProp("badge", t("Dot badge", "Точка-бейдж")),
    ),
    mapOf("style" to "float", "size" to "medium", "icon" to "Search", "badge" to "false"),
) { v ->
    val c = v.oui()
    val d0 = if (v["size"] == "large") 70f else 54f
    val d = listOfNotNull(v["_w"]?.toFloatOrNull(), v["_h"]?.toFloatOrNull()).minOrNull()?.coerceAtLeast(20f) ?: d0
    val (bg, fg) = when (v["style"]) { "filled" -> c.button to c.onAccent; "plain" -> null to c.text; else -> c.float to (if (v["icon"] == "Add") c.nav else c.text) }
    val f = oCell(tr("Button", "Кнопка"), 0f, 0f, d, d, null, fill = bg, radius = d / 2f, effects = when (v["style"]) { "plain" -> emptyList(); "filled" -> emptyList(); else -> floatFx })
    oIcon(v["icon"], f, fg, (if (v["size"] == "large") 36f else if (v["icon"] == "Add") 30f else 24f) * d / d0)
    if (v.obool("badge")) { dot("Badge", d * 0.68f, d * 0.2f, 7f, f, OUI_BADGE); absolute(nodes.last().id) }
}

val OneSwitch = oui(
    "oui-switch", t("One UI switch", "Переключатель One UI"),
    listOf(ToggleProp("on", t("On", "Включён")), ToggleProp("disabled", t("Disabled", "Недоступен"))), mapOf("on" to "true", "disabled" to "false"),
) { v ->
    oSwitch(0f, 0f, null, v.obool("on"), v.oui(), tr("Switch", "Переключатель"))
    if (v.obool("disabled")) nodes[0] = nodes[0].copy(opacity = 0.4f)
}

val OneCheckbox = oui(
    "oui-checkbox", t("One UI checkbox", "Флажок One UI"), listOf(ToggleProp("on", t("Checked", "Отмечен")), TextProp("label", t("Label", "Подпись"))), mapOf("on" to "true", "label" to "Remember me"),
) { v ->
    val c = v.oui()
    val f = frame(tr("Checkbox", "Флажок"), 0f, 0f, 10f, 40f, layout = oRow(12f, 4f).copy(hugW = true, hugH = false))
    oCheck(f, v.obool("on"), c)
    if (v["label"].orEmpty().isNotBlank()) oText("Label", v["label"].orEmpty(), f, 16f, 400, c.text)
}

val OneSlider = oui(
    "oui-slider", t("One UI slider", "Слайдер One UI"),
    listOf(
        ChoiceProp("style", t("Style", "Стиль"), listOf("thin" to t("In an app", "В приложении"), "level" to t("Steps", "С шагами"), "thick" to t("Quick panel", "Быстрая панель"))),
        NumberProp("value", t("Value", "Значение"), 0f, 100f, "%"), NumberProp("steps", t("Steps", "Шагов"), 2f, 10f), IconProp("icon", t("Icon", "Иконка")), widthP(),
    ),
    mapOf("style" to "thin", "value" to "50", "steps" to "4", "icon" to "WbSunny", "width" to "306"),
    visibleIf = { p, v -> when (p.key) { "steps" -> v["style"] == "level"; "icon" -> v["style"] == "thick"; else -> true } },
) { v ->
    val c = v.oui()
    val w = v.owide(306f, 80f)
    var k = v.onum("value", 50f).coerceIn(0f, 100f) / 100f
    if (v["style"] == "thick") {
        // One UI 9: an 80 dp slab, frosted, filled with white; the icon rides at the start
        val h = 80f
        val f = frame(tr("Slider", "Слайдер"), 0f, 0f, w, h, fill = if (c.dark) 0x59FFFFFFL else 0x40848487L, radius = h / 2f, clip = true, effects = listOf(Effect(EffectType.BACKGROUND_BLUR, blur = 28f)))
        val fw = max(h, w * k)
        node(Node(newId(), NodeType.RECT, "Fill", null, 0f, 0f, fw, h, cornerRadius = h / 2f, fills = listOf(Fill(0xFFFCFCFFL))), 0f, 0f, f)
        val ic = oCell("Sun", 0f, 0f, 68f, h, f)
        oIcon(v["icon"], ic, 0xFF2E2E30L, 26f, filled = true)
    } else {
        // A 19 dp rail; the handle is a ring of the accent around the page's colour
        val steps = v["style"] == "level"
        val n = v.oint("steps", 4).coerceIn(2, 10)
        if (steps) k = (k * n).roundToInt() / n.toFloat()
        val f = frame(tr("Slider", "Слайдер"), 0f, 0f, w, 24f)
        val th = 24f
        val x = k * (w - th)
        rect("Track", 0f, 2.5f, w, 19f, f, if (steps) (if (c.dark) 0xFF5F5F61L else 0xFFD4D4D8L) else c.rail, 9.5f)
        if (steps) for (i in 0..n) dot("Tick", th / 2f + (w - th) * i / n - 5f, 7f, 10f, f, if (c.dark) 0xFF848487L else 0xFF9A999EL)
        else rect("Fill", 0f, 2.5f, max(19f, x + th / 2f), 19f, f, c.accent, 9.5f)
        node(Node(newId(), NodeType.ELLIPSE, "Handle", null, 0f, 0f, th, th, fills = listOf(Fill(if (c.dark) (if (steps) c.card else c.bg) else 0xFFFFFFFFL)), strokes = listOf(StrokeStyle(c.accent, 2f, align = 1))), x, 0f, f)
    }
}

val OneProgress = oui(
    "oui-progress", t("One UI progress", "Прогресс One UI"),
    listOf(
        ChoiceProp("type", t("Type", "Тип"), listOf("bar" to t("Bar", "Полоса"), "circle" to t("Circle", "Круг"), "spinner" to t("Loading", "Загрузка"))),
        NumberProp("value", t("Value", "Значение"), 0f, 100f, "%"), widthP(24f),
    ),
    mapOf("type" to "bar", "value" to "60", "width" to "340"),
    visibleIf = { p, v -> when (p.key) { "value" -> v["type"] != "spinner"; "width" -> v["type"] == "bar"; else -> true } },
) { v ->
    val c = v.oui()
    val k = v.onum("value", 60f).coerceIn(0f, 100f) / 100f
    if (v["type"] == "bar") {
        val w = v.owide(340f, 20f)
        val f = frame(tr("Progress", "Прогресс"), 0f, 0f, w, 4f, fill = c.rail, radius = 2f, clip = true)
        rect("Fill", 0f, 0f, max(4f, w * k), 4f, f, c.accent, 2f)
    } else {
        val d = v["_w"]?.toFloatOrNull()?.coerceAtLeast(12f) ?: 48f
        val f = frame(tr("Progress", "Прогресс"), 0f, 0f, d, d)
        fun arc(name: String, col: Long, from: Float, sweep: Float) =
            node(Node(newId(), NodeType.ELLIPSE, name, null, 0f, 0f, d, d, fills = listOf(Fill(col)), arcStart = from, arcSweep = sweep, arcRatio = 0.84f), 0f, 0f, f)
        arc("Track", c.control, 0f, 360f)
        arc("Arc", c.accent, -90f, if (v["type"] == "spinner") 100f else (360f * k).coerceIn(4f, 360f))
    }
}

val OneStepper = oui(
    "oui-stepper", t("One UI number stepper", "Степпер One UI"),
    listOf(NumberProp("value", t("Value", "Значение"), -999f, 999f), NumberProp("min", t("Minimum", "Минимум"), -999f, 999f), NumberProp("max", t("Maximum", "Максимум"), -999f, 999f)),
    mapOf("value" to "2", "min" to "0", "max" to "10"), accent = false,
) { v ->
    val c = v.oui()
    val n = v.oint("value", 2)
    val f = frame(tr("Stepper", "Степпер"), 0f, 0f, 140f, 44f, fill = c.control, radius = 22f)
    val a = oCell("Minus", 0f, 0f, 44f, 44f, f, radius = 22f)
    oIcon("Remove", a, if (n <= v.oint("min", 0)) c.hint else c.text, 22f)
    val m = oCell("Value", 44f, 0f, 52f, 44f, f)
    oText("Label", "$n", m, 17f, 600, c.text, width = 52f, align = TextAlignment.CENTER)
    val b = oCell("Plus", 96f, 0f, 44f, 44f, f, radius = 22f)
    oIcon("Add", b, if (n >= v.oint("max", 10)) c.hint else c.text, 22f)
}

val OneChips = oui(
    "oui-chips", t("One UI chips", "Чипы One UI"),
    listOf(
        TextProp("items", t("Chips (comma separated)", "Чипы (через запятую)")), ToggleProp("multi", t("Pick several", "Выбор нескольких")),
        TextProp("on", t("Selected (1 = yes)", "Выбраны (1 = да)")),
    ),
    mapOf("items" to "All,Unread,Family,Work", "multi" to "false", "on" to "1,0,0,0"), accent = false,
) { v ->
    val c = v.oui()
    val on = v.obits("on")
    val f = frame(tr("Chips", "Чипы"), 0f, 0f, 10f, 36f, layout = oRow(8f, hug = true))
    v.olist("items").filter { it.isNotEmpty() }.take(8).ifEmpty { listOf("Chip") }.forEachIndexed { i, s ->
        val sel = on.getOrElse(i) { false }
        val chip = frame("Chip", 0f, 0f, 10f, 36f, f, fill = if (sel) c.text else c.control, radius = 18f, layout = oRow(0f, 16f).copy(hugW = true, hugH = false))
        oText("Label", s, chip, 14f, 600, if (sel) c.bg else c.text)
    }
}

// ------------------------------------------------------------------ bars

private val navIcons = listOf("Photo", "Bookmarks", "Bookmark", "Search", "Menu")

val OneTabBar = oui(
    "oui-tabbar", t("One UI floating tab bar", "Парящая панель вкладок One UI"),
    listOf(
        TextProp("items", t("Tabs (comma separated, 2–5)", "Вкладки (через запятую, 2–5)")), NumberProp("selected", t("Selected", "Выбрана"), 1f, 5f),
        ChoiceProp("content", t("Shows", "Показывать"), listOf("both" to t("Icon and label", "Иконка и подпись"), "text" to t("Label", "Подпись"), "icon" to t("Icon", "Иконка"))),
        IconProp("icon1", t("Icon 1", "Иконка 1")), IconProp("icon2", t("Icon 2", "Иконка 2")), IconProp("icon3", t("Icon 3", "Иконка 3")), IconProp("icon4", t("Icon 4", "Иконка 4")), IconProp("icon5", t("Icon 5", "Иконка 5")),
        ToggleProp("search", t("Button beside", "Кнопка рядом")), IconProp("icon", t("Button icon", "Иконка кнопки")),
        TextProp("badges", t("Badges by tab (e.g. ,3,,•)", "Бейджи по вкладкам (напр. ,3,,•)")), NumberProp("width", t("Screen width", "Ширина экрана"), 280f, 1200f),
    ),
    mapOf("items" to "Images,Album,Stories,Search", "selected" to "1", "content" to "both", "icon1" to navIcons[0], "icon2" to navIcons[1], "icon3" to navIcons[2], "icon4" to navIcons[3], "icon5" to navIcons[4],
        "search" to "true", "icon" to "Add", "badges" to "", "width" to "412"),
    visibleIf = { p, v ->
        val n = v.olist("items").count { it.isNotEmpty() }.coerceIn(2, 5)
        when { p.key == "icon" -> v.obool("search"); p.key.startsWith("icon") -> v["content"] != "text" && (p.key.last() - '0') <= n; else -> true }
    },
) { v ->
    val c = v.oui()
    val sw = v.owide(412f, 260f)
    val items = v.olist("items").filter { it.isNotEmpty() }.take(5).let { if (it.size < 2) it + listOf("Tab", "Tab").take(2 - it.size) else it }
    val n = items.size
    val sel = (v.oint("selected", 1) - 1).coerceIn(0, n - 1)
    val both = v["content"] != "text" && v["content"] != "icon"
    val only = v["content"] == "icon"
    val h = if (only) 58f else if (both) 54f else 52f
    val side = v.obool("search")
    val room = sw - 24f - (if (side) 64f else 0f)
    // As wide as its tabs need, at most the screen; the chosen one lies 4 dp inside the glass
    val pad = if (only) 6f else 8f
    val longest = items.maxOf { it.length } * (if (both) 6.4f else 9f) + 14f
    val iw = min((room - pad * 2f) / n, if (only) 50f else max(if (both) 68f else 76f, longest))
    val bw = iw * n + pad * 2f
    val x0 = (sw - bw - (if (side) 64f else 0f)) / 2f
    val root = frame(tr("Tab bar", "Панель вкладок"), 0f, 0f, sw, h)
    val bar = frame("Bar", x0, 0f, bw, h, root, fill = c.float, radius = h / 2f, effects = floatFx)
    val selW = if (only) 50f else iw + 8f
    val selH = if (only) 46f else h - 8f
    node(Node(newId(), NodeType.RECT, "Selection", null, 0f, 0f, selW, selH, cornerRadius = 23f, fills = listOf(Fill(c.floatOn))), pad + sel * iw + (iw - selW) / 2f, (h - selH) / 2f, bar)
    val badges = v.olist("badges")
    items.forEachIndexed { i, s ->
        val on = i == sel
        val col = if (on) (if (v["accent"] == "blue" || v["accent"] == null) c.text else c.accent) else c.nav
        val tab = frame("Tab", pad + i * iw, 0f, iw, h, bar, layout = oCol(1f, align = LayoutAlign.CENTER, justify = LayoutAlign.CENTER))
        if (v["content"] != "text") oIcon(v["icon${i + 1}"], tab, col, if (only) 24f else 21f, filled = oFills(v["icon${i + 1}"]))
        if (v["content"] != "icon") {
            val fs = if (both) 11f else 16f
            oText("Label", oFit(s, iw, fs), tab, oSize(s, iw, fs), if (on) 700 else 400, col, width = iw, align = TextAlignment.CENTER)
        }
        val b = badges.getOrNull(i).orEmpty()
        if (b.isNotEmpty()) {
            val dot = b == "•" || b == "."
            val w = if (dot) 8f else max(16f, 8f + b.length * 7f)
            val bc = oCell("Badge", pad + i * iw + iw / 2f + 6f, if (dot) 8f else 4f, w, if (dot) 8f else 16f, bar, fill = OUI_BADGE, radius = 8f)
            if (!dot) oText("Count", b, bc, 10f, 700, c.white)
        }
    }
    if (side) {
        val s = oCell("Side button", x0 + bw + 10f, (h - 54f) / 2f, 54f, 54f, root, fill = c.float, radius = 27f, effects = floatFx)
        oIcon(v["icon"], s, c.nav, if (v["icon"] == "Add") 30f else 24f)
    }
}

val OneSubTabs = oui(
    "oui-subtabs", t("One UI tabs", "Вкладки One UI"),
    listOf(
        ChoiceProp("style", t("Style", "Стиль"), listOf("slide" to t("Slide", "Скользящие"), "block" to t("Block", "Блоком"), "inset" to t("Small", "Небольшие"), "icons" to t("Icons on glass", "Иконки на стекле"))),
        TextProp("items", t("Tabs (comma separated)", "Вкладки (через запятую)")), NumberProp("selected", t("Selected", "Выбрана"), 1f, 6f),
        ToggleProp("showIcon", t("Icons", "Иконки")),
        IconProp("icon1", t("Icon 1", "Иконка 1")), IconProp("icon2", t("Icon 2", "Иконка 2")), IconProp("icon3", t("Icon 3", "Иконка 3")), IconProp("icon4", t("Icon 4", "Иконка 4")), IconProp("icon5", t("Icon 5", "Иконка 5")), IconProp("icon6", t("Icon 6", "Иконка 6")), widthP(),
    ),
    mapOf("style" to "slide", "items" to "Receive,Send", "selected" to "1", "showIcon" to "true", "icon1" to "ph:arrow-line-down", "icon2" to "ph:map-pin", "icon3" to "Star", "icon4" to "Photo", "icon5" to "Bookmark", "icon6" to "Settings", "width" to "353"),
    visibleIf = { p, v -> if (p.key.startsWith("icon")) v["style"] == "icons" || v["style"] != "inset" && v.obool("showIcon") && (p.key.last() - '0') <= v.olist("items").size else p.key != "showIcon" || v["style"] == "slide" || v["style"] == "block" },
) { v ->
    val c = v.oui()
    val style = v["style"]
    val items = v.olist("items").filter { it.isNotEmpty() }.take(6).ifEmpty { listOf("One", "Two") }
    val n = items.size
    val w = v.owide(353f, 44f * n)
    val sel = (v.oint("selected", 1) - 1).coerceIn(0, n - 1)
    val h = when (style) { "block" -> 52f; "inset" -> 40f; "icons" -> 46f; else -> 60f }
    val pad = when (style) { "block" -> 3f; "inset" -> 4f; else -> 0f }
    val bg = when (style) { "block" -> if (c.dark) 0xFF606062L else c.card; "inset" -> c.control; "icons" -> if (c.dark) 0x4717171AL else 0x59FCFCFFL; else -> c.card }
    val f = frame(tr("Tabs", "Вкладки"), 0f, 0f, w, h, fill = bg, radius = if (style == "block") 12f else h / 2f,
        stroke = if (style == "icons") StrokeStyle(0x33FFFFFFL, 1f, align = 1) else null, effects = if (style == "icons") listOf(Effect(EffectType.BACKGROUND_BLUR, blur = 28f)) else emptyList())
    val iw = (w - pad * 2f) / n
    val sh = h - pad * 2f
    val selFill = when (style) { "block" -> c.control; "inset" -> if (c.dark) 0xFF5F5F61L else c.card; "icons" -> if (c.dark) 0x40FFFFFFL else 0xB3FCFCFFL; else -> c.accent }
    node(Node(newId(), NodeType.RECT, "Selection", null, 0f, 0f, iw, sh, cornerRadius = if (style == "block") 10f else sh / 2f, fills = listOf(Fill(selFill))), pad + sel * iw, pad, f)
    items.forEachIndexed { i, s ->
        val on = i == sel
        val col = when (style) { "block" -> if (on) c.accent else c.text; "inset" -> if (on) c.text else c.sub; "icons" -> if (on) c.text else c.nav; else -> if (on) c.onAccent else c.text }
        val tab = oCell("Tab", pad + i * iw, 0f, iw, h, f, gap = 10f)
        if (style == "icons") oIcon(v["icon${i + 1}"], tab, col, 24f)
        else {
            val ic = style != "inset" && v.obool("showIcon")
            if (ic) oIcon(v["icon${i + 1}"], tab, col, 24f)
            val fs = if (style == "inset") 14f else 18f
            oText("Label", oFit(s, iw - (if (ic) 44f else 10f), fs), tab, oSize(s, iw - (if (ic) 44f else 10f), fs), if (on && style == "inset") 600 else 400, col)
        }
    }
}

/** Option names in one line; the chosen one stands larger in the middle. */
val OneCarousel = oui(
    "oui-carousel", t("One UI carousel tabs", "Вкладки-карусель One UI"),
    listOf(TextProp("items", t("Options (comma separated)", "Варианты (через запятую)")), NumberProp("selected", t("Selected", "Выбран"), 1f, 9f), widthP()),
    mapOf("items" to "Option 1,Option 2,Selected,Option 3,Option 4", "selected" to "3", "width" to "412"), accent = false,
) { v ->
    val c = v.oui()
    val w = v.owide(412f, 160f)
    val items = v.olist("items").filter { it.isNotEmpty() }.take(9).ifEmpty { listOf("One", "Two") }
    val sel = (v.oint("selected", 3) - 1).coerceIn(0, items.lastIndex)
    val f = frame(tr("Carousel", "Карусель"), 0f, 0f, w, 48f, clip = true)
    fun wide(i: Int) = items[i].length * (if (i == sel) 11f else 7.4f) + 20f
    var x = w / 2f - wide(sel) / 2f
    for (i in 0 until sel) x -= wide(i)
    items.forEachIndexed { i, s ->
        val tab = oCell("Tab", x, 0f, wide(i), 48f, f)
        oText("Label", s, tab, if (i == sel) 20f else 14f, if (i == sel) 600 else 400, if (i == sel) c.text else c.nav)
        x += wide(i)
    }
}

val OneAppBar = oui(
    "oui-appbar", t("One UI app bar", "Верхняя панель One UI"),
    listOf(
        ChoiceProp("style", t("Style", "Стиль"), listOf("expanded" to t("Enlarged", "Крупная"), "collapsed" to t("At the top", "Вверху страницы"), "scrolled" to t("While scrolling", "При прокрутке"))),
        TextProp("title", t("Title", "Заголовок")), TextProp("subtitle", t("Subtitle", "Подзаголовок")), ToggleProp("logo", t("Icon over the title", "Иконка над заголовком")), IconProp("icon", t("Icon", "Иконка")), TextProp("label", t("Button under the title", "Кнопка под заголовком")),
        ToggleProp("back", t("Button on the left", "Кнопка слева")), IconProp("lead", t("Left button", "Левая кнопка")), NumberProp("actions", t("Buttons on the right", "Кнопок справа"), 0f, 3f),
        IconProp("icon1", t("Button 1", "Кнопка 1")), IconProp("icon2", t("Button 2", "Кнопка 2")), IconProp("icon3", t("Button 3", "Кнопка 3")),
        NumberProp("width", t("Screen width", "Ширина экрана"), 280f, 1200f),
    ),
    mapOf("style" to "expanded", "title" to "Settings", "subtitle" to "", "logo" to "false", "icon" to "Photo", "label" to "", "back" to "false", "lead" to "Menu", "actions" to "2", "icon1" to "Search", "icon2" to "MoreVert", "icon3" to "Add", "width" to "412"),
    visibleIf = { p, v -> when { p.key == "icon" -> v["style"] == "expanded" && v.obool("logo"); p.key == "logo" || p.key == "label" -> v["style"] == "expanded"; p.key == "lead" -> v.obool("back"); p.key.startsWith("icon") -> (p.key.last() - '0') <= v.oint("actions", 2); else -> true } }, accent = false,
) { v ->
    val c = v.oui()
    val sw = v.owide(412f, 260f)
    val big = v["style"] != "collapsed" && v["style"] != "scrolled"
    val over = v["style"] == "scrolled"
    val title = v["title"].orEmpty()
    val sub = v["subtitle"].orEmpty()
    val label = v["label"].orEmpty()
    val logo = big && v.obool("logo")
    val na = v.oint("actions", 2).coerceIn(0, 3)
    val back = v.obool("back")
    val tools = !big || na > 0 || back
    // The viewing area: icon, title and a line under it in the middle, out of the thumb's way
    val body = (if (logo) 81f else 0f) + 44f + (if (sub.isNotBlank()) 30f else 0f) + (if (label.isNotBlank()) 50f else 0f)
    val head = if (big) max(body + 72f, 180f) else 0f
    val f = frame(tr("App bar", "Верхняя панель"), 0f, 0f, sw, head + if (tools) (if (over) 72f else 54f) else 0f)
    if (over) {
        // Content fades away under the bar
        val solid = c.bg and 0xFFFFFFL
        nodes[0] = nodes[0].copy(fills = listOf(Fill(c.bg, type = FillType.LINEAR, angle = 90f, stops = listOf(GradientStop(0f, solid or 0xFF000000L), GradientStop(0.45f, solid or 0xB3000000L), GradientStop(1f, solid)))))
    }
    if (big) {
        val box = frame("Header", 24f, 0f, sw - 48f, head, f, layout = oCol(0f, align = LayoutAlign.CENTER, justify = LayoutAlign.CENTER))
        if (logo) {
            val ic = oCell("App icon", 0f, 0f, 70f, 70f, box, fill = 0xFFD9D9D9L, radius = 25f)
            nodes[nodes.lastIndex] = nodes.last().copy(cornerSmoothing = 0.8f)
            oIcon(v["icon"], ic, 0xFF5F5F61L, 34f, filled = true)
            frame("Gap", 0f, 0f, 1f, 11f, box)
        }
        oText("Title", title, box, 36f, 700, c.text, width = sw - 48f, align = TextAlignment.CENTER)
        if (sub.isNotBlank()) { frame("Gap", 0f, 0f, 1f, 12f, box); oText("Subtitle", sub, box, 14f, 400, c.text, width = sw - 48f, align = TextAlignment.CENTER) }
        if (label.isNotBlank()) {
            frame("Gap", 0f, 0f, 1f, 12f, box)
            val b = frame("Button", 0f, 0f, 10f, 38f, box, fill = c.card, radius = 19f, layout = oRow(0f, 12f).copy(hugW = true, hugH = false))
            oText("Label", label, b, 14f, 400, c.text)
        }
    }
    if (back) {
        val b = oCell("Back", if (over) 10f else 5f, head + 2f, 50f, 50f, f, fill = if (over) c.float else null, radius = 25f, effects = if (over) listOf(Effect(EffectType.BACKGROUND_BLUR, blur = 24f)) else emptyList())
        oIcon(v["lead"], b, c.text, 24f)
    }
    if (na > 0) {
        val gw = na * 50f
        val g = frame("Actions", sw - gw - if (over) 10f else 5f, head + 2f, gw, 50f, f, fill = if (over) c.float else null, radius = 25f, effects = if (over) listOf(Effect(EffectType.BACKGROUND_BLUR, blur = 24f)) else emptyList(), layout = oRow())
        for (i in 1..na) { val a = oCell("Action", 0f, 0f, 50f, 50f, g, radius = 25f); oIcon(v["icon$i"], a, c.text, 24f) }
    }
    if (!big) {
        val x = if (back) (if (over) 78f else 58f) else 24f
        val tw = (sw - x - 16f - na * 50f).coerceAtLeast(40f)
        val box = frame("Header", x, 0f, tw, 54f, f, layout = oCol(1f, justify = LayoutAlign.CENTER))
        oText("Title", oFit(title, tw, 20f), box, oSize(title, tw, 20f), 700, c.text, width = tw)
        if (sub.isNotBlank()) oText("Subtitle", oFit(sub, tw, 14f), box, oSize(sub, tw, 14f), 400, if (over && c.dark) 0xB3FFFFFFL else c.sub, width = tw)
    }
}

val OneBottomBar = oui(
    "oui-bottombar", t("One UI floating toolbar", "Парящие инструменты One UI"),
    listOf(
        TextProp("items", t("Actions (comma separated, up to 5)", "Действия (через запятую, до 5)")),
        IconProp("icon1", t("Icon 1", "Иконка 1")), IconProp("icon2", t("Icon 2", "Иконка 2")), IconProp("icon3", t("Icon 3", "Иконка 3")), IconProp("icon4", t("Icon 4", "Иконка 4")), IconProp("icon5", t("Icon 5", "Иконка 5")),
        NumberProp("width", t("Screen width", "Ширина экрана"), 280f, 1200f),
    ),
    mapOf("items" to "Add to,Copy,Share,Delete,More", "icon1" to "Add", "icon2" to "ContentCopy", "icon3" to "Share", "icon4" to "DeleteOutline", "icon5" to "MoreVert", "width" to "412"),
    visibleIf = { p, v -> !p.key.startsWith("icon") || (p.key.last() - '0') <= v.olist("items").size }, accent = false,
) { v ->
    val c = v.oui()
    val sw = v.owide(412f, 260f)
    val items = v.olist("items").take(5).ifEmpty { listOf("Share") }
    val iw = min((sw - 36f) / items.size, max(54f, items.maxOf { it.length } * 6.2f + 10f))
    val bw = iw * items.size + 12f
    val f = frame(tr("Toolbar", "Инструменты"), 0f, 0f, sw, 53f)
    val bar = frame("Bar", (sw - bw) / 2f, 0f, bw, 53f, f, fill = c.float, radius = 26.5f, effects = floatFx)
    items.forEachIndexed { i, s ->
        val a = frame("Action", 6f + i * iw, 3f, iw, 47f, bar, radius = 23f, layout = oCol(1f, align = LayoutAlign.CENTER, justify = LayoutAlign.CENTER))
        oIcon(v["icon${i + 1}"], a, c.text, 22f)
        if (s.isNotEmpty()) oText("Label", oFit(s, iw, 10.5f), a, oSize(s, iw, 10.5f), 500, c.text, width = iw, align = TextAlignment.CENTER)
    }
}

val OneSearch = oui(
    "oui-search", t("One UI search", "Поиск One UI"),
    listOf(
        ChoiceProp("style", t("Style", "Стиль"), listOf("float" to t("Compact, floating", "Компактный, парящий"), "block" to t("Wide", "Широкий"), "ai" to t("Galaxy AI", "Galaxy AI"))),
        TextProp("value", t("Text", "Текст")), TextProp("placeholder", t("Placeholder", "Подсказка")), ToggleProp("mic", t("Voice input", "Голосовой ввод")), widthP(),
    ),
    mapOf("style" to "float", "value" to "", "placeholder" to "Search", "mic" to "true", "width" to "275"), accent = false,
) { v ->
    val c = v.oui()
    val fl = v["style"] != "block" && v["style"] != "ai"
    val ai = v["style"] == "ai"
    val w = v.owide(if (fl) 275f else 392f, 120f)
    val value = v["value"].orEmpty()
    val tail = value.isNotEmpty() || v.obool("mic")
    val f = frame(tr("Search", "Поиск"), 0f, 0f, w, 58f, fill = if (c.dark) 0xFF17171AL else c.card, radius = 29f, effects = if (ai) listOf(Effect(EffectType.DROP_SHADOW, color = 0x994A78C8L, blur = 8f, y = 0f, spread = 1f)) else if (fl) floatShadow else emptyList())
    if (ai) nodes[0] = nodes[0].copy(fills = listOf(Fill(type = FillType.LINEAR, angle = 0f, stops = if (c.dark) listOf(GradientStop(0f, 0xFF3A4F78L), GradientStop(0.62f, 0xFF37444DL), GradientStop(1f, 0xFF2D2D2FL)) else listOf(GradientStop(0f, 0xFFBFD3FFL), GradientStop(0.62f, 0xFFC9EDF0L), GradientStop(1f, 0xFFF1F1F3L)))))
    if (fl) { val ic = oCell("Magnifier", 10f, 0f, 46f, 58f, f); oIcon("Search", ic, c.sub, 26f) }
    val x = if (fl) 56f else 20f
    val tw = w - x - (if (tail) 58f else 20f)
    val fs = if (fl) 20f else 16f
    val box = oCell("Input", x, 0f, tw, 58f, f, justify = LayoutAlign.START)
    if (value.isEmpty()) oText("Placeholder", oFit(v["placeholder"].orEmpty(), tw, fs), box, oSize(v["placeholder"].orEmpty(), tw, fs), if (fl) 500 else 600, if (fl) c.sub else c.text, width = tw)
    else oText("Value", oTail(value, tw, fs), box, fs, 500, c.text, width = tw)
    val glow = listOf(Fill(type = FillType.LINEAR, angle = 0f, stops = listOf(GradientStop(0f, if (c.dark) 0xFF6BA0F2L else 0xFF3B73D9L), GradientStop(1f, if (c.dark) 0xFF35C8B0L else 0xFF159C86L))))
    if (ai) nodes[nodes.lastIndex] = nodes.last().copy(fills = glow)
    if (tail) {
        val m = oCell(if (value.isNotEmpty()) "Clear" else "Mic", w - 58f, 7f, 44f, 44f, f, radius = 22f)
        oIcon(if (value.isNotEmpty()) "Close" else "Mic", m, if (ai) 0xFF3DB4D0L else c.text, 24f, filled = value.isEmpty())
    }
}

val OneTextField = oui(
    "oui-textfield", t("One UI text field", "Поле ввода One UI"),
    listOf(
        TextProp("value", t("Text", "Текст")), TextProp("placeholder", t("Placeholder", "Подсказка")),
        ChoiceProp("state", t("State", "Состояние"), listOf("default" to t("Default", "Обычное"), "focused" to t("Focused", "В фокусе"), "error" to t("Error", "Ошибка"))),
        TextProp("supporting", t("Error text", "Текст ошибки")), widthP(100f),
    ),
    mapOf("value" to "", "placeholder" to "Name", "state" to "default", "supporting" to "Enter a name", "width" to "340"),
    visibleIf = { p, v -> p.key != "supporting" || v["state"] == "error" },
) { v ->
    val c = v.oui()
    val w = v.owide(340f, 80f)
    val err = v["state"] == "error"
    val focus = v["state"] == "focused"
    val value = v["value"].orEmpty()
    val f = frame(tr("Text field", "Поле ввода"), 0f, 0f, w, if (err) 66f else 44f)
    val clear = focus && value.isNotEmpty()
    val tw = w - 8f - (if (clear) 36f else 0f)
    val box = oCell("Input", 4f, 0f, tw, 40f, f, justify = LayoutAlign.START)
    if (value.isEmpty()) oText("Placeholder", oFit(v["placeholder"].orEmpty(), tw, 18f), box, oSize(v["placeholder"].orEmpty(), tw, 18f), 400, c.hint, width = tw)
    else oText("Value", oTail(value, tw, 18f), box, 18f, 400, c.text, width = tw)
    if (clear) { val x = oCell("Clear", w - 36f, 4f, 32f, 32f, f, radius = 16f); oIcon("Close", x, c.sub, 20f) }
    rect("Line", 0f, 41f, w, if (focus || err) 2f else 1f, f, if (err) c.error else if (focus) c.accent else c.controlStrong, 1f)
    if (err) oText("Supporting", oFit(v["supporting"].orEmpty(), w, 13f), f, oSize(v["supporting"].orEmpty(), w, 13f), 400, c.error, width = w - 8f, x = 4f, y = 47f)
}

// ------------------------------------------------------------------ focus blocks

internal data class OneRow(val icon: String, val color: Long)
internal val rowLooks = listOf(
    OneRow("Wifi", 0xFF3E7BFAL), OneRow("Speaker", 0xFF8A5CF5L), OneRow("Notifications", 0xFFF2742AL), OneRow("WbSunny", 0xFF22B573L),
    OneRow("Image", 0xFFE8508AL), OneRow("Lock", 0xFF5B6BF0L), OneRow("BatteryFull", 0xFF14AFA4L), OneRow("Apps", 0xFF4B8DF8L),
)

private val rowIcons = listOf("Wifi", "Bluetooth", "ph:contactless-payment", "Notifications", "WbSunny", "Lock", "BatteryFull", "Apps")

val OneList = oui(
    "oui-list", t("One UI card", "Карточка One UI"),
    listOf(
        TextProp("items", t("Rows (comma separated)", "Строки (через запятую)")), TextProp("details", t("Second lines (comma separated)", "Вторые строки (через запятую)")),
        ChoiceProp("accessory", t("Control", "Элемент"), listOf("none" to t("None", "Нет"), "switch" to t("Switch", "Переключатель"), "chevron" to t("Arrow", "Стрелка"), "radio" to t("Pick one", "Выбор одного"), "check" to t("Pick several", "Выбор нескольких"))),
        TextProp("on", t("On (1 = yes)", "Включены (1 = да)")), NumberProp("selected", t("Selected row", "Выбранная строка"), 1f, 8f),
        ToggleProp("icons", t("Icons", "Иконки")), ToggleProp("colored", t("Coloured icons", "Цветные иконки")),
    ) + (1..8).map { IconProp("icon$it", t("Icon $it", "Иконка $it")) } + listOf(
        TextProp("header", t("Header", "Заголовок")), NumberProp("width", t("Screen width", "Ширина экрана"), 260f, 1200f),
    ),
    mapOf("items" to "Wi-Fi,Bluetooth,NFC and payments", "details" to "Home,,", "accessory" to "switch", "on" to "1,0,1,0,0,0,0,0", "selected" to "1", "icons" to "true", "colored" to "false", "header" to "", "width" to "412") +
        rowIcons.mapIndexed { i, n -> "icon${i + 1}" to n },
    visibleIf = { p, v ->
        val n = v.olist("items").count { it.isNotEmpty() }
        when { p.key == "on" -> v["accessory"] == "switch" || v["accessory"] == "check"; p.key == "selected" -> v["accessory"] == "radio"; p.key == "colored" -> v.obool("icons")
            p.key.startsWith("icon") && p.key != "icons" -> v.obool("icons") && (p.key.last() - '0') <= n; else -> true }
    },
) { v ->
    val c = v.oui()
    val sw = v.owide(412f, 240f)
    val items = v.olist("items").filter { it.isNotEmpty() }.take(8).ifEmpty { listOf("Item") }
    val details = v.olist("details")
    val acc = v["accessory"]
    val lead = acc == "radio" || acc == "check"
    val icons = v.obool("icons") && !lead
    val on = v.obits("on")
    val sel = v.oint("selected", 1) - 1
    val w = sw - 20f
    val root = frame(tr("Card", "Карточка"), 0f, 0f, sw, 10f, layout = oCol(0f, 10f, 0f, hugH = true))
    if (v["header"].orEmpty().isNotBlank()) {
        val hc = oCell("Header", 0f, 0f, w, 38f, root, justify = LayoutAlign.START, padH = 20f)
        oText("Label", v["header"].orEmpty(), hc, 14f, 600, c.heading, width = w - 40f)
    }
    val block = frame("Section", 0f, 0f, w, 10f, root, fill = c.card, radius = 26f, clip = true, layout = oCol(hugH = true))
    items.forEachIndexed { i, s ->
        val d = details.getOrNull(i).orEmpty()
        val h = if (d.isNotEmpty()) 85f else 64f
        val row = frame("Row", 0f, 0f, w, h, block, layout = oRow())
        // Text starts 64 dp in with an icon, 20 without one
        val x = if (icons || lead) 64f else 20f
        val cell = oCell("Lead", 0f, 0f, x, h, row)
        if (icons) {
            val name = v["icon${i + 1}"]
            if (v.obool("colored")) oSettingsIcon(name, cell, 34f, rowLooks[i % rowLooks.size].color)
            else oIcon(name, cell, c.text, 24f)
        }
        if (acc == "radio") oRadio(cell, i == sel, c)
        if (acc == "check") oCheck(cell, on.getOrElse(i) { false }, c)
        val end = when (acc) { "switch" -> 86f; "chevron" -> 52f; else -> 20f }
        val tw = w - x - end
        val texts = frame("Texts", 0f, 0f, tw, h, row, layout = oCol(3f, justify = LayoutAlign.CENTER))
        oText("Title", oFit(s, tw, 18f), texts, oSize(s, tw, 18f), 400, c.text, width = tw)
        if (d.isNotEmpty()) oText("Detail", oFit(d, tw, 14f), texts, oSize(d, tw, 14f), 400, c.sub, width = tw)
        if (acc == "switch") {
            val tail = oCell("Tail", 0f, 0f, 66f, h, row, justify = LayoutAlign.END, gap = 20f)
            rect("Divider", 0f, 0f, 1f, 24f, tail, c.divider)
            oSwitch(0f, 0f, tail, on.getOrElse(i) { false }, c)
        }
        if (acc == "chevron") { val tail = oCell("Tail", 0f, 0f, 40f, h, row); oIcon("ChevronRight", tail, c.controlStrong, 24f) }
        if (i < items.lastIndex) absolute(rect("Separator", 15f, h - 1f, w - 30f, 1f, row, c.divider))
    }
}

val OneMasterSwitch = oui(
    "oui-master", t("One UI main switch", "Главный переключатель One UI"),
    listOf(ToggleProp("on", t("On", "Включён")), TextProp("label", t("Text when on", "Текст, когда включён")), TextProp("title", t("Text when off", "Текст, когда выключен")), widthP(160f)),
    mapOf("on" to "true", "label" to "On", "title" to "Off", "width" to "392"),
) { v ->
    val c = v.oui()
    val w = v.owide(392f, 140f)
    val on = v.obool("on")
    val f = frame(tr("Main switch", "Главный переключатель"), 0f, 0f, w, 64f, fill = c.card, radius = 26f, layout = oRow(20f, 20f))
    oText("Label", if (on) v["label"].orEmpty() else v["title"].orEmpty(), f, 18f, 600, if (on) c.accent else c.text, width = w - 40f - 81f)
    rect("Divider", 0f, 0f, 1f, 24f, f, c.divider)
    oSwitch(0f, 0f, f, on, c)
}

val OneTipCard = oui(
    "oui-tip", t("One UI suggestion card", "Карточка-совет One UI"),
    listOf(TextProp("title", t("Title", "Заголовок")), TextProp("body", t("Text", "Текст")), TextProp("label", t("Button", "Кнопка")), ToggleProp("close", t("Close button", "Кнопка закрытия")), widthP(200f)),
    mapOf("title" to "Back up your photos", "body" to "Keep your pictures safe if you lose your phone.", "label" to "Turn on", "close" to "true", "width" to "392"),
) { v ->
    val c = v.oui()
    val w = v.owide(392f, 180f)
    val close = v.obool("close")
    val f = frame(tr("Suggestion card", "Карточка-совет"), 0f, 0f, w, 10f, fill = c.card, radius = 26f, layout = oCol(8f, 20f, 20f, hugH = true))
    oText("Title", v["title"].orEmpty(), f, 18f, 400, c.text, width = w - 40f - if (close) 36f else 0f)
    oText("Body", v["body"].orEmpty(), f, 14f, 400, c.text, width = w - 40f)
    nodes[nodes.lastIndex] = nodes.last().copy(lineHeight = 19f)
    if (v["label"].orEmpty().isNotBlank()) {
        frame("Gap", 0f, 0f, 1f, 4f, f)
        val b = frame("Button", 0f, 0f, 10f, 36f, f, fill = c.control, radius = 18f, layout = oRow(0f, 18f).copy(hugW = true, hugH = false))
        oText("Label", v["label"].orEmpty(), b, 14f, 600, c.text)
    }
    if (close) { val x = oCell("Close", w - 48f, 10f, 40f, 40f, f, radius = 20f); absolute(x); oIcon("Close", x, c.sub, 20f) }
}

val OneSpinner = oui(
    "oui-dropdown", t("One UI dropdown", "Выпадающий список One UI"),
    listOf(TextProp("items", t("Options (comma separated)", "Варианты (через запятую)")), NumberProp("selected", t("Selected", "Выбран"), 1f, 8f), ToggleProp("open", t("Open", "Раскрыт")), widthP(120f)),
    mapOf("items" to "Date,Name,Size", "selected" to "1", "open" to "false", "width" to "200"),
) { v ->
    val c = v.oui()
    val w = v.owide(200f, 100f)
    val items = v.olist("items").filter { it.isNotEmpty() }.take(8).ifEmpty { listOf("Option") }
    val sel = (v.oint("selected", 1) - 1).coerceIn(0, items.lastIndex)
    val open = v.obool("open")
    val f = frame(tr("Dropdown", "Выпадающий список"), 0f, 0f, w, if (open) 56f + items.size * 50f + 16f else 48f)
    val field = oCell("Field", 0f, 0f, w, 48f, f, fill = c.control, radius = 24f, justify = LayoutAlign.START, padH = 18f, gap = 4f)
    oText("Label", oFit(items[sel], w - 64f, 16f), field, oSize(items[sel], w - 64f, 16f), 600, c.text, width = w - 36f - 28f)
    oIcon(if (open) "ExpandLess" else "ExpandMore", field, c.text, 24f)
    if (open) oneMenu(this, f, 56f, w, items, sel, c)
}

private fun oneMenu(b: B, parent: String?, y: Float, w: Float, items: List<String>, sel: Int, c: Oui, icons: (Int) -> String? = { null }, split: Int = 0, foot: Int = 0): String = with(b) {
    val cut = split in 1 until items.size
    val h = 8f + items.size * 50f + (if (cut) 24f else 0f) + (if (foot > 0) 24f + 50f else 0f) + 8f
    val m = frame(if (parent == null) tr("Menu", "Меню") else "Menu", 0f, y, w, h, parent, fill = c.pop, radius = 26f, effects = popShadow, clip = false)
    fun line(at: Float) = node(Node(newId(), NodeType.LINE, "Divider", null, 0f, 0f, w - 27f, 0f, points = listOf(app.maket.model.Pt(0f, 0f), app.maket.model.Pt(w - 27f, 0f)), strokes = listOf(StrokeStyle(0xFF848487L, 1.5f, dash = 1.5f, gap = 1.5f, cap = 0))), 13.5f, at, m)
    items.forEachIndexed { i, s ->
        val top = 8f + i * 50f + if (cut && i >= split) 24f else 0f
        val ic = icons(i)
        val it0 = oCell("Item", 4f, top, w - 8f, 50f, m, radius = 22f, justify = LayoutAlign.START, padH = 18f, gap = 7f)
        val tw = w - 8f - 36f - (if (sel >= 0) 30f else 0f) - (if (ic != null) 29f else 0f)
        if (ic != null) oIcon(ic, it0, c.text, 22f, filled = ic == O_DOTS)
        oText("Label", oFit(s, tw, 18f), it0, oSize(s, tw, 18f), 400, if (i == sel) c.accent else c.text, width = tw)
        if (i == sel) oIcon("Check", it0, c.accent, 22f)
    }
    if (cut) line(8f + split * 50f + 12f)
    if (foot > 0) {
        val top = 8f + items.size * 50f + if (cut) 24f else 0f
        line(top + 12f)
        val step = (w - 36f) / foot
        val names = listOf("Share", "Star", "ContentCopy", "DeleteOutline", "Info")
        for (i in 0 until foot) { val q = oCell("Foot", 18f + i * step, top + 24f, step, 50f, m, radius = 22f); oIcon(names[i % 5], q, c.text, 22f) }
    }
    m
}

val OneMenu = oui(
    "oui-menu", t("One UI menu", "Меню One UI"),
    listOf(
        TextProp("title", t("Title (makes it a selection menu)", "Заголовок (станет меню выбора)")), TextProp("items", t("Items (comma separated)", "Пункты (через запятую)")), NumberProp("selected", t("Checked (0 = none)", "Отмечен (0 = нет)"), 0f, 8f),
        ToggleProp("icons", t("Icons", "Иконки")), NumberProp("split", t("Divider after row", "Разделитель после строки"), 0f, 7f), NumberProp("foot", t("Icons at the bottom", "Иконок внизу"), 0f, 5f),
    ) + (1..8).map { IconProp("icon$it", t("Icon $it", "Иконка $it")) } + widthP(140f),
    mapOf("title" to "", "items" to "Edit,Select,Sort by,Slideshow,Settings", "selected" to "0", "icons" to "true", "split" to "3", "foot" to "5", "width" to "197",
        "icon1" to "Edit", "icon2" to "ph:check-circle", "icon3" to "ph:sort-ascending", "icon4" to "ph:play-circle", "icon5" to "Settings", "icon6" to "Star", "icon7" to "Share", "icon8" to "Info"),
    visibleIf = { p, v -> when { p.key.startsWith("icon") && p.key != "icons" -> v["title"].orEmpty().isBlank() && v.obool("icons") && (p.key.last() - '0') <= v.olist("items").size; p.key in setOf("icons", "split", "foot") -> v["title"].orEmpty().isBlank(); else -> true } },
) { v ->
    val c = v.oui()
    val items = v.olist("items").filter { it.isNotEmpty() }.take(8).ifEmpty { listOf("Item") }
    val sel = v.oint("selected", 0) - 1
    val title = v["title"].orEmpty()
    if (title.isBlank()) oneMenu(this, null, 0f, v.owide(197f, 120f), items, sel, c, { i -> if (v.obool("icons")) v["icon${i + 1}"] else null }, v.oint("split", 0), v.oint("foot", 0).coerceIn(0, 5))
    else {
        val w = v.owide(354f, 160f)
        val m = frame(tr("Selection menu", "Меню выбора"), 0f, 0f, w, 70f + items.size * 46f + 16f, fill = c.pop, radius = 26f, effects = popShadow)
        val hd = oCell("Header", 25f, 16f, w - 50f, 46f, m, justify = LayoutAlign.START)
        oText("Title", oFit(title, w - 50f, 20f), hd, oSize(title, w - 50f, 20f), 600, c.text, width = w - 50f)
        items.forEachIndexed { i, s ->
            val q = oCell("Item", 7f, 70f + i * 46f, w - 14f, 46f, m, radius = 20f, justify = LayoutAlign.START, padH = 18f, gap = 8f)
            val tw = w - 50f - if (sel >= 0) 30f else 0f
            oText("Label", oFit(s, tw, 20f), q, oSize(s, tw, 20f), 400, if (i == sel) c.accent else c.text, width = tw)
            if (i == sel) oIcon("Check", q, c.accent, 22f)
        }
    }
}

// ------------------------------------------------------------------ dialogs and sheets

val OneDialog = oui(
    "oui-dialog", t("One UI dialog", "Диалог One UI"),
    listOf(
        TextProp("title", t("Title", "Заголовок")), TextProp("body", t("Text", "Текст")), TextProp("items", t("Buttons (comma separated, up to 3)", "Кнопки (через запятую, до 3)")),
        ChoiceProp("style", t("Buttons", "Кнопки"), listOf("text" to t("Text", "Текстом"), "pill" to t("Pills", "Капсулами"))),
        ToggleProp("danger", t("The last button is destructive", "Последняя кнопка удаляет")), widthP(240f),
    ),
    mapOf("title" to "Delete 3 pictures?", "body" to "They'll stay in the Recycle bin for 30 days.", "items" to "Cancel,Delete", "style" to "text", "danger" to "false", "width" to "372"),
) { v ->
    val c = v.oui()
    val w = v.owide(372f, 220f)
    val btns = v.olist("items").filter { it.isNotEmpty() }.take(3).ifEmpty { listOf("OK") }
    val pill = v["style"] == "pill"
    val f = frame(tr("Dialog", "Диалог"), 0f, 0f, w, 10f, fill = c.pop, radius = 30f, effects = popShadow, layout = oCol(0f, 20f, 0f, hugH = true))
    frame("Gap", 0f, 0f, 1f, 23f, f)
    val title = v["title"].orEmpty()
    val body = v["body"].orEmpty()
    if (title.isNotBlank()) oText("Title", title, f, 20f, 600, c.text, width = w - 40f)
    if (title.isNotBlank() && body.isNotBlank()) frame("Gap", 0f, 0f, 1f, 13f, f)
    if (body.isNotBlank()) { oText("Body", body, f, 14f, 400, c.text, width = w - 40f); nodes[nodes.lastIndex] = nodes.last().copy(lineHeight = 19f) }
    frame("Gap", 0f, 0f, 1f, if (pill) 16f else 10f, f)
    // The buttons share the width at the thumb, parted by a short line; or pills
    val row = frame("Buttons", 0f, 0f, w - 40f, if (pill) 64f else 57f, f, layout = null)
    val gap = if (pill) 10f else 0f
    val bw = (w - 40f - gap * (btns.size - 1)) / btns.size
    val fs = if (btns.size > 2) 16f else 20f
    btns.forEachIndexed { i, s ->
        val last = i == btns.lastIndex
        val b = oCell("Button", i * (bw + gap), 0f, bw, 48f, row, fill = if (pill) (if (c.dark) 0x33FFFFFFL else 0x14000000L) else null, radius = 24f)
        oText("Label", oFit(s, bw - 12f, fs), b, oSize(s, bw - 12f, fs), 600, if (last && v.obool("danger")) c.error else if (v["accent"] == null || v["accent"] == "blue" || v["accent"] == "mono" || !last) c.text else c.button, width = bw - 8f, align = TextAlignment.CENTER)
        if (!pill && !last) rect("Hairline", (i + 1) * bw - 0.5f, 16f, 1f, 16f, row, if (c.dark) 0x99FFFFFFL else 0x40000000L)
    }
}

val OneSheet = oui(
    "oui-sheet", t("One UI bottom sheet", "Нижняя панель One UI"),
    listOf(
        TextProp("title", t("Title", "Заголовок")), TextProp("items", t("Options (comma separated, up to 8)", "Варианты (через запятую, до 8)")),
        TextProp("label", t("Button", "Кнопка")), NumberProp("width", t("Screen width", "Ширина экрана"), 260f, 1200f),
    ),
    mapOf("title" to "Share", "items" to "Quick Share,Messages,Email,Bluetooth", "label" to "Cancel", "width" to "412"),
) { v ->
    val c = v.oui()
    val sw = v.owide(412f, 240f)
    val w = v["_w"]?.toFloatOrNull()?.coerceAtLeast(224f) ?: (sw - 16f)
    val items = v.olist("items").filter { it.isNotEmpty() }.take(8)
    val f = frame(tr("Bottom sheet", "Нижняя панель"), 0f, 0f, w, 10f, fill = if (c.dark) c.card else c.bg, radius = 32f, effects = popShadow, layout = oCol(12f, 20f, 12f, align = LayoutAlign.CENTER, hugH = true))
    rect("Handle", 0f, 0f, 43f, 4f, f, 0xFF5F5F61L, 2f)
    if (v["title"].orEmpty().isNotBlank()) oText("Title", v["title"].orEmpty(), f, 20f, 700, c.text, width = w - 48f)
    val icons = listOf("Send", "Sms", "Email", "Bluetooth", "Cloud", "Link", "Print", "MoreHoriz")
    if (items.isNotEmpty()) {
        val cols = 4
        val cw = (w - 40f) / cols
        val rows = (items.size + cols - 1) / cols
        val grid = frame("Grid", 0f, 0f, w - 40f, rows * 92f, f)
        items.forEachIndexed { i, s ->
            val cell = frame("Item", (i % cols) * cw, (i / cols) * 92f, cw, 88f, grid, radius = 22f, layout = oCol(8f, align = LayoutAlign.CENTER, justify = LayoutAlign.CENTER))
            val look = rowLooks[i % rowLooks.size]
            val ic = oCell("Icon", 0f, 0f, 48f, 48f, cell, fill = look.color, radius = 17f)
            oIcon(icons[i].let { if (it == "Send") "NearMe" else it }, ic, c.white, 24f, filled = true)
            oText("Label", oFit(s, cw - 4f, 13f), cell, oSize(s, cw - 4f, 13f), 500, c.text, width = cw - 2f, align = TextAlignment.CENTER)
        }
    }
    if (v["label"].orEmpty().isNotBlank()) {
        val b = oCell("Button", 0f, 0f, w - 40f, 54f, f, fill = if (c.dark) c.control else c.card, radius = 27f)
        oText("Label", v["label"].orEmpty(), b, 16f, 700, c.text)
    }
}

val OneToast = oui(
    "oui-toast", t("One UI toast", "Тост One UI"),
    listOf(TextProp("message", t("Text", "Текст")), TextProp("action", t("Button", "Кнопка")), ToggleProp("showIcon", t("Icon", "Иконка")), IconProp("icon", t("Icon", "Иконка"))),
    mapOf("message" to "Copied to clipboard", "action" to "", "showIcon" to "true", "icon" to O_DOTS), visibleIf = { p, v -> p.key != "icon" || v.obool("showIcon") }, accent = false,
) { v ->
    val c = v.oui()
    val act = v["action"].orEmpty()
    val icon = v.obool("showIcon")
    val msg = v["message"].orEmpty()
    // Black in the dark, pale in the light, the button the other way round
    val f = frame(tr("Toast", "Тост"), 0f, 0f, 10f, 42f, fill = c.bg, radius = 21f, effects = floatShadow, layout = oRow(0f).copy(hugW = true, hugH = false))
    val lead = oCell("Lead", 0f, 0f, if (icon) 44f else 20f, 42f, f)
    if (icon) oIcon(v["icon"], lead, c.text, 22f, filled = v["icon"] == O_DOTS)
    oText("Message", msg, f, 14f, 400, c.text)
    frame("Gap", 0f, 0f, if (act.isBlank()) 20f else 14f, 42f, f)
    if (act.isNotBlank()) {
        val b = oCell("Button", 0f, 0f, max(84f, act.length * 8f + 28f), 28f, f, fill = c.text, radius = 14f)
        oText("Label", act, b, 14f, 600, c.bg)
        frame("Gap", 0f, 0f, 10f, 42f, f)
    }
}

// ------------------------------------------------------------------ date and time

private val monthsEnO = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
private val monthsRuO = listOf("Январь", "Февраль", "Март", "Апрель", "Май", "Июнь", "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь")

val OneCalendar = oui(
    "oui-calendar", t("One UI calendar", "Календарь One UI"),
    listOf(NumberProp("year", t("Year", "Год"), 1900f, 2100f), NumberProp("month", t("Month", "Месяц"), 1f, 12f), NumberProp("day", t("Selected day", "Выбранный день"), 1f, 31f),
        ChoiceProp("week", t("Week starts on", "Неделя с"), listOf("mon" to t("Monday", "Понедельника"), "sun" to t("Sunday", "Воскресенья"))), widthP(260f)),
    mapOf("year" to "2026", "month" to "12", "day" to "22", "week" to "mon", "width" to "388"),
) { v ->
    val c = v.oui()
    val w = v.owide(388f, 240f)
    val y = v.oint("year", 2026)
    val m = v.oint("month", 12).coerceIn(1, 12)
    val (days, first0) = monthInfo(y, m)
    val mon = v["week"] != "sun"
    val first = if (mon) (first0 + 6) % 7 else first0
    val day = v.oint("day", 22).coerceIn(1, days)
    val cw = (w - 32f) / 7f
    val f = frame(tr("Calendar", "Календарь"), 0f, 0f, w, 104f + ((first + days + 6) / 7) * 44f + 16f, fill = c.card, radius = 28f)
    val ru = app.maket.ui.I18n.language == app.maket.ui.AppLanguage.RU
    val prev = oCell("Previous", 16f, 14f, 44f, 44f, f, radius = 22f)
    oIcon("ExpandMore", prev, c.text, 26f); nodes[nodes.lastIndex] = nodes.last().copy(rotation = 90f)
    val head = oCell("Month", 64f, 14f, w - 128f, 44f, f)
    oText("Label", (if (ru) monthsRuO else monthsEnO)[m - 1] + " $y", head, 18f, 700, c.text, width = w - 132f, align = TextAlignment.CENTER)
    val next = oCell("Next", w - 60f, 14f, 44f, 44f, f, radius = 22f)
    oIcon("ExpandMore", next, c.text, 26f); nodes[nodes.lastIndex] = nodes.last().copy(rotation = -90f)
    val wd = (if (ru) listOf("В", "П", "В", "С", "Ч", "П", "С") else listOf("S", "M", "T", "W", "T", "F", "S")).let { if (mon) it.drop(1) + it.first() else it }
    val sunday = if (mon) 6 else 0
    wd.forEachIndexed { i, s ->
        val h = oCell("Weekday", 16f + i * cw, 66f, cw, 28f, f)
        oText("Day name", s, h, 12f, 600, if (i == sunday) c.error else c.sub, width = cw, align = TextAlignment.CENTER)
    }
    for (d in 1..days) {
        val i = first + d - 1
        val cell = oCell("Date", 16f + (i % 7) * cw, 98f + (i / 7) * 44f, cw, 44f, f)
        val disc = oCell("Day", 0f, 0f, 38f, 38f, cell, fill = if (d == day) c.accent else null, radius = 19f)
        oText("Label", "$d", disc, 16f, if (d == day) 700 else 400, if (d == day) c.onAccent else if (i % 7 == sunday) c.error else c.text, width = 38f, align = TextAlignment.CENTER)
    }
}

/** Rows of one time wheel. */
internal const val ONE_WHEEL_ROW = 56f

val OneTimePicker = oui(
    "oui-time", t("One UI time picker", "Выбор времени One UI"),
    listOf(NumberProp("hour", t("Hour", "Час"), 0f, 23f), NumberProp("minute", t("Minute", "Минута"), 0f, 59f), widthP(200f)),
    mapOf("hour" to "7", "minute" to "30", "width" to "320"), accent = false,
) { v ->
    val c = v.oui()
    val w = v.owide(320f, 180f)
    val h = ONE_WHEEL_ROW * 3f
    val f = frame(tr("Time picker", "Выбор времени"), 0f, 0f, w, h, fill = c.card, radius = 28f, clip = true)
    val cw = (w - 40f) / 2f
    fun wheel(name: String, x: Float, value: Int, count: Int, prop: String) {
        val wh = frame(name, x, 0f, cw, h, f, clip = true)
        val pos = if (v["_cp"] == prop) v["_c"]?.toFloatOrNull() ?: value.toFloat() else value.toFloat()
        val mid = pos.roundToInt()
        for (i in mid - 2..mid + 2) {
            if (i !in 0 until count) continue
            val k = i - pos
            if (abs(k) > 1.9f) continue
            val fade = (1f - abs(k) * 0.72f).coerceIn(0.22f, 1f)
            val cell = oCell("Option", 0f, ONE_WHEEL_ROW * (1f + k), cw, ONE_WHEEL_ROW, wh)
            oText("Label", i.toString().padStart(2, '0'), cell, 40f - 8f * min(1f, abs(k)), if (abs(k) < 0.5f) 600 else 300,
                (c.text and 0xFFFFFFL) or ((255 * fade).roundToInt().toLong() shl 24), width = cw, align = TextAlignment.CENTER)
        }
    }
    wheel("Hour", 0f, v.oint("hour", 7).coerceIn(0, 23), 24, "hour")
    val colon = oCell("Colon", cw, 0f, 40f, h, f)
    oText("Label", ":", colon, 38f, 600, c.text)
    wheel("Minute", cw + 40f, v.oint("minute", 30).coerceIn(0, 59), 60, "minute")
}

// ------------------------------------------------------------------ system

val OnePages = oui(
    "oui-pages", t("One UI page dots", "Точки страниц One UI"), listOf(NumberProp("count", t("Pages", "Страниц"), 2f, 10f), NumberProp("selected", t("Current", "Текущая"), 1f, 10f)), mapOf("count" to "4", "selected" to "1"), accent = false,
) { v ->
    val c = v.oui()
    val n = v.oint("count", 4).coerceIn(2, 10)
    val sel = (v.oint("selected", 1) - 1).coerceIn(0, n - 1)
    val f = frame(tr("Page dots", "Точки страниц"), 0f, 0f, n * 16f + 8f, 24f)
    for (i in 0 until n) { val d = if (i == sel) 8f else 6f; dot("Page", 12f + i * 16f - d / 2f, 12f - d / 2f, d, f, if (i == sel) c.text else c.controlStrong) }
}

internal fun B.oneStatus(parent: String?, w: Float, c: Oui, time: String, percent: String = "69", call: String = ""): String {
    val s = frame(tr("Status bar", "Статус-бар"), 0f, 0f, w, 44f, parent)
    val t0 = oCell("Clock", 18f, 0f, 160f, 44f, s, justify = LayoutAlign.START, gap = 7f)
    oText("Time", time, t0, 16f, 500, c.text)
    if (call.isNotBlank()) {
        val p = frame("Call", 0f, 0f, 10f, 20f, t0, fill = 0xFF1FC95BL, radius = 10f, layout = oRow(4f, 7f).copy(hugW = true, hugH = false))
        oIcon("Call", p, c.white, 11f, filled = true)
        oText("Label", call, p, 11f, 600, c.white)
    }
    val r = frame("Indicators", w - 138f, 0f, 120f, 44f, s, layout = oRow(6f, 0f, LayoutAlign.END))
    oIcon("Wifi", r, c.text, 20f, filled = true)
    val g = frame("Signal", 0f, 0f, 15f, 14f, r)
    for (i in 0..3) { val h = 5f + i * 3f; rect("Bar", i * 4f, 14f - h, 3f, h, g, c.text, 1f) }
    val b = oCell("Battery", 0f, 0f, 28f, 17f, r, fill = if (c.dark) 0xE6FFFFFFL else 0xB3000000L, radius = 8.5f)
    oText("Percent", percent, b, 12f, 700, if (c.dark) 0xFF000000L else 0xFFFFFFFFL)
    return s
}

val OneStatusBar = oui(
    "oui-status-bar", t("One UI status bar", "Статус-бар One UI"),
    listOf(TextProp("time", t("Time", "Время")), TextProp("label", t("Call timer", "Таймер звонка")), NumberProp("value", t("Battery", "Батарея"), 0f, 100f), NumberProp("width", t("Screen width", "Ширина экрана"), 200f, 1200f)),
    mapOf("time" to "9:41", "label" to "", "value" to "69", "width" to "412"), accent = false,
) { v -> oneStatus(null, v.owide(412f, 200f), v.oui(), v["time"].orEmpty(), v.oint("value", 69).toString(), v["label"].orEmpty()) }

val OneNavButtons = oui(
    "oui-navigation", t("One UI navigation bar", "Навигация One UI"),
    listOf(ChoiceProp("style", t("Style", "Стиль"), listOf("gesture" to t("Gestures", "Жесты"), "buttons" to t("Buttons", "Кнопки"))), NumberProp("width", t("Screen width", "Ширина экрана"), 200f, 1200f)),
    mapOf("style" to "gesture", "width" to "412"), accent = false,
) { v ->
    val c = v.oui()
    val w = v.owide(412f, 160f)
    val btn = v["style"] == "buttons"
    val f = frame(tr("Navigation bar", "Навигация"), 0f, 0f, w, if (btn) 48f else 24f)
    if (!btn) rect("Gesture line", w / 2f - 72f, 9f, 144f, 4f, f, if (c.dark) 0xFFB8B8BAL else c.sub, 2f)
    else listOf("Recents", "Home", "Back").forEachIndexed { i, n ->
        val b = oCell(n, w * (i + 1f) / 4f - 36f, 0f, 72f, 48f, f, radius = 24f)
        when (i) {
            0 -> { val g = frame("Lines", 0f, 0f, 14f, 15f, b); for (k in 0..2) rect("Line", k * 6f, 0f, 2f, 15f, g, c.text, 1f) }
            1 -> frame("Square", 0f, 0f, 16f, 16f, b, radius = 5f, stroke = StrokeStyle(c.text, 2f, align = 1))
            else -> { oIcon("KeyboardArrowDown", b, c.text, 28f); nodes[nodes.lastIndex] = nodes.last().copy(rotation = 90f) }
        }
    }
}

// ------------------------------------------------------------------ catalogue

val OneUiParams: List<ParamComponent> by lazy {
    listOf(
        OneButton, OneIconButton, OneSwitch, OneCheckbox, OneSlider, OneProgress, OneStepper, OneChips, OneBigChips,
        OneTabBar, OneSubTabs, OneCarousel, OneAppBar, OneBottomBar, OneActionPill, OneSearch, OneLowerBar, OneRail, OneTextField, OneList, OneMasterSwitch, OneTipCard, OneButtonGrid, OneSpinner, OneMenu, OneWebMenu,
        OneDialog, OneSheet, OneToast, OneCalendar, OneTimePicker, OneQuickPanel, OneTile, OneThings, OneSim, OneNotification, OnePlayer, OneNowBar, OneLive, OneWidget, OneAppIcon, OneDock, OneAlbum, OneNote, OneKeyboard,
        OnePages, OneStatusBar, OneNavButtons, OneSettingsIcon,
    )
}

private fun o(key: String, cat: LibCategory, en: String, ru: String, nEn: String, nRu: String, comp: ParamComponent, preset: Map<String, String> = emptyMap()): LibItem {
    lateinit var self: LibItem
    self = LibItem(key, cat, { tr(en, ru) }, { tr(nEn, nRu) }, { p -> comp.build(p, self.startProps()) }, comp, preset)
    return self
}

val OneUiLibrary: List<LibItem> by lazy {
    val ctl = LibCategory.ONE_CONTROLS; val bars = LibCategory.ONE_BARS; val lists = LibCategory.ONE_LISTS; val pops = LibCategory.ONE_POPUPS; val sys = LibCategory.ONE_SYSTEM
    listOf(
        o("oui-btn", ctl, "Button", "Кнопка", "Main action", "Главное действие", OneButton),
        o("oui-btn-gray", ctl, "Card button", "Кнопка-карточка", "Medium emphasis", "Средний акцент", OneButton, mapOf("style" to "gray")),
        o("oui-btn-small", ctl, "Little button", "Маленькая кнопка", "Under a header", "Под заголовком", OneButton, mapOf("style" to "gray", "size" to "small", "showIcon" to "false", "label" to "Little button")),
        o("oui-btn-outline", ctl, "Outlined button", "Контурная кнопка", "State or adding", "Состояние или добавление", OneButton, mapOf("style" to "outline", "size" to "small", "accent" to "green", "icon" to "Add", "label" to "Connected")),
        o("oui-fab", ctl, "Floating button", "Парящая кнопка", "Creates something new", "Создаёт новое", OneIconButton, mapOf("style" to "filled", "size" to "large", "icon" to "Add", "accent" to "red")),
        o("oui-icon-btn", ctl, "Glass icon button", "Стеклянная кнопка", "Round, over content", "Круглая, над контентом", OneIconButton),
        o("oui-switch", ctl, "Switch", "Переключатель", "Tap or drag", "Нажмите или тяните", OneSwitch),
        o("oui-checkbox", ctl, "Checkbox", "Флажок", "Round, with a label", "Круглый, с подписью", OneCheckbox),
        o("oui-slider", ctl, "Slider", "Слайдер", "In settings", "В настройках", OneSlider),
        o("oui-slider-level", ctl, "Step slider", "Слайдер с шагами", "Snaps to steps", "Прилипает к шагам", OneSlider, mapOf("style" to "level")),
        o("oui-progress", ctl, "Progress bar", "Полоса прогресса", "How far along", "Сколько сделано", OneProgress),
        o("oui-progress-circle", ctl, "Progress circle", "Круг прогресса", "How far along", "Сколько сделано", OneProgress, mapOf("type" to "circle")),
        o("oui-spinner", ctl, "Loading", "Загрузка", "Spins in Play mode", "Крутится в режиме запуска", OneProgress, mapOf("type" to "spinner")),
        o("oui-stepper", ctl, "Stepper", "Степпер", "Minus and plus", "Минус и плюс", OneStepper),
        o("oui-chips", ctl, "Chips", "Чипы", "Filters", "Фильтры", OneChips),
        o("oui-bigchips", ctl, "Large chips", "Большие чипы", "Shortcuts with counts", "Разделы со счётчиком", OneBigChips),
        o("oui-dropdown", ctl, "Dropdown", "Выпадающий список", "Opens in Play mode", "Раскрывается в запуске", OneSpinner),
        o("oui-pages", ctl, "Page dots", "Точки страниц", "Which page you're on", "Какая страница открыта", OnePages),
        o("oui-tabbar", bars, "In-app navigation", "Навигация приложения", "Glass bar with a button", "Стеклянная панель с кнопкой", OneTabBar),
        o("oui-tabbar-icons", bars, "Navigation, icons", "Навигация с иконками", "Icons only", "Только иконки", OneTabBar, mapOf("content" to "icon", "items" to "Images,Album,Stories,Search,Menu", "search" to "false")),
        o("oui-tabbar-text", bars, "Navigation, text", "Навигация с текстом", "Labels only", "Только подписи", OneTabBar, mapOf("content" to "text", "search" to "false", "items" to "Images,Album,Stories")),
        o("oui-subtabs", bars, "Slide navigation", "Скользящие вкладки", "Two or three pages", "Две-три страницы", OneSubTabs),
        o("oui-subtabs-small", bars, "Sub tabs", "Вкладки в блоке", "Switch inside a page", "Переключают часть страницы", OneSubTabs, mapOf("style" to "inset", "items" to "Day,Week,Month", "width" to "380")),
        o("oui-topnav", bars, "Top navigation", "Верхняя навигация", "Icons on glass", "Иконки на стекле", OneSubTabs, mapOf("style" to "icons", "items" to "1,2,3,4,5,6", "icon1" to "ph:play-circle", "width" to "384")),
        o("oui-carousel", bars, "Carousel navigation", "Карусель", "The chosen one in the middle", "Выбранное посередине", OneCarousel),
        o("oui-appbar", bars, "Enlarged header", "Крупный заголовок", "Title up high", "Заголовок вверху", OneAppBar),
        o("oui-header", bars, "App header", "Шапка с иконкой", "Icon, title, button", "Иконка, заголовок, кнопка", OneAppBar, mapOf("logo" to "true", "title" to "Enlarged headers", "subtitle" to "This is text inside a header.", "label" to "Button", "actions" to "0")),
        o("oui-appbar-small", bars, "Top app bar", "Верхняя панель", "At the top of a page", "Вверху страницы", OneAppBar, mapOf("style" to "collapsed", "back" to "true", "title" to "Title", "subtitle" to "Subtitle")),
        o("oui-appbar-over", bars, "Top app bar, scrolling", "Панель при прокрутке", "Buttons in glass", "Кнопки в стекле", OneAppBar, mapOf("style" to "scrolled", "back" to "true", "title" to "Title", "subtitle" to "Subtitle")),
        o("oui-bottombar", bars, "Floating toolbar", "Парящие инструменты", "For selected items", "Для выбранных объектов", OneBottomBar),
        o("oui-actionpill", bars, "Action bar", "Панель «Отмена | Сохранить»", "Two answers in one pill", "Два ответа в капсуле", OneActionPill),
        o("oui-search", bars, "Collapsed search", "Компактный поиск", "Type in Play mode", "Ввод в режиме запуска", OneSearch),
        o("oui-search-wide", bars, "Search bar", "Строка поиска", "Across the page", "Во всю ширину", OneSearch, mapOf("style" to "block", "placeholder" to "What are you looking for?", "width" to "392")),
        o("oui-search-ai", bars, "Galaxy AI search", "Поиск Galaxy AI", "Glows blue and green", "Светится синим и зелёным", OneSearch, mapOf("style" to "ai", "placeholder" to "What are you looking for?", "width" to "392")),
        o("oui-lowerbar", bars, "Lower bar", "Нижняя строка", "A field and a button", "Поле и кнопка", OneLowerBar),
        o("oui-rail", bars, "Navigation rail", "Боковая навигация", "The menu button unfolds it", "Раскрывается кнопкой меню", OneRail),
        o("oui-list", lists, "Card with switches", "Карточка с переключателями", "Tap a row", "Нажмите на строку", OneList),
        o("oui-list-settings", lists, "Settings card", "Карточка настроек", "Coloured icons", "Цветные иконки", OneList, mapOf("accessory" to "none", "colored" to "true", "items" to "Connections,Sounds and vibration,Notifications,Display", "details" to "Wi-Fi • Bluetooth,Sound mode • Ringtone,Status bar • Do not disturb,Brightness • Dark mode", "icon1" to "one:wifi", "icon2" to "one:sounds", "icon3" to "one:notifications", "icon4" to "one:display")),
        o("oui-seticon", lists, "Settings icon", "Иконка настроек", "34 Samsung icons", "34 иконки Samsung", OneSettingsIcon),
        o("oui-list-arrow", lists, "Card with an arrow", "Карточка со стрелкой", "Opens a page", "Открывает страницу", OneList, mapOf("accessory" to "chevron", "icons" to "false", "items" to "Galaxy Store", "details" to "")),
        o("oui-list-radio", lists, "Single choice", "Выбор одного", "Radio buttons", "Радиокнопки", OneList, mapOf("accessory" to "radio", "items" to "Light,Dark", "details" to "")),
        o("oui-list-check", lists, "Multiple choice", "Выбор нескольких", "Checkboxes", "Флажки", OneList, mapOf("accessory" to "check", "items" to "Pictures,Videos,Documents", "details" to "")),
        o("oui-list-info", lists, "Info card", "Карточка сведений", "A name and a value", "Название и значение", OneList, mapOf("accessory" to "none", "icons" to "false", "items" to "One UI version", "details" to "9.0")),
        o("oui-master", lists, "Main switch", "Главный переключатель", "Turns the whole page on", "Включает всю страницу", OneMasterSwitch),
        o("oui-tip", lists, "Text card", "Карточка с текстом", "Text and a button", "Текст и кнопка", OneTipCard),
        o("oui-grid", lists, "Button grid", "Сетка кнопок", "Actions in a card", "Действия в карточке", OneButtonGrid),
        o("oui-textfield", lists, "Text field", "Поле ввода", "Type in Play mode", "Ввод в режиме запуска", OneTextField),
        o("oui-calendar", lists, "Calendar", "Календарь", "Pick a date", "Выбор даты", OneCalendar),
        o("oui-time", lists, "Time picker", "Выбор времени", "Spin the wheels", "Крутите колёса", OneTimePicker),
        o("oui-album", lists, "Album", "Альбом", "Cover with a name", "Обложка с названием", OneAlbum),
        o("oui-note", lists, "Note", "Заметка", "A sheet of paper", "Лист бумаги", OneNote),
        o("oui-dialog", pops, "Dialog", "Диалог", "Frosted glass", "Матовое стекло", OneDialog),
        o("oui-menu", pops, "Drop-down menu", "Выпадающее меню", "More options", "Дополнительные действия", OneMenu),
        o("oui-menu-select", pops, "Selection menu", "Меню выбора", "With a title", "С заголовком", OneMenu, mapOf("title" to "This is a menu title", "items" to "This is a menu slot,Put whatever you want here,Literally whatever", "width" to "354")),
        o("oui-gallery-menu", pops, "Gallery menu", "Меню галереи", "Buttons on glass", "Кнопки на стекле", OneButtonGrid, mapOf("style" to "glass", "columns" to "4", "items" to "Videos,Favourites,Recent,Locations,Private album,Trash,Settings,Studio", "icon1" to "ph:monitor-play", "icon2" to "Favorite", "icon3" to "ph:clock", "icon4" to "PhotoCamera", "icon5" to "Lock", "icon6" to "Delete", "icon7" to "Settings", "icon8" to "ph:film-slate")),
        o("oui-webmenu", pops, "Internet menu", "Меню браузера", "Page, actions, tools", "Страница, действия, инструменты", OneWebMenu),
        o("oui-sheet", pops, "Bottom sheet", "Нижняя панель", "Swipe down to close", "Смахните вниз", OneSheet),
        o("oui-toast", pops, "Toast", "Тост", "Short message", "Короткое сообщение", OneToast),
        o("oui-snackbar", pops, "Toast with a button", "Тост с кнопкой", "Message with an action", "Сообщение с действием", OneToast, mapOf("message" to "Moved to Recycle bin", "action" to "Undo")),
        o("oui-tile", sys, "Quick panel toggle", "Кнопка шторки", "Tap to turn on", "Нажмите, чтобы включить", OneTile),
        o("oui-tile-round", sys, "Round toggle", "Круглая кнопка шторки", "One cell", "Одна клетка", OneTile, mapOf("style" to "round", "icon" to "Bluetooth")),
        o("oui-quick", sys, "Icon drawer", "Панель иконок", "Tap to turn on", "Нажмите, чтобы включить", OneQuickPanel),
        o("oui-slider-thick", sys, "Panel slider", "Слайдер шторки", "Brightness, volume", "Яркость, громкость", OneSlider, mapOf("style" to "thick", "value" to "40", "width" to "374", "appearance" to "dark")),
        o("oui-player", sys, "Media player", "Плеер", "Play and pause", "Пуск и пауза", OnePlayer),
        o("oui-player-small", sys, "Small player", "Маленький плеер", "2 × 2 cells", "2 × 2 клетки", OnePlayer, mapOf("size" to "small", "width" to "177")),
        o("oui-things", sys, "SmartThings", "SmartThings", "Three devices", "Три устройства", OneThings),
        o("oui-sim", sys, "SIM manager", "Управление SIM", "Calls, texts, data", "Звонки, SMS, данные", OneSim),
        o("oui-notification", sys, "Notification", "Уведомление", "Expand or swipe away", "Раскройте или смахните", OneNotification),
        o("oui-live", sys, "Live notification", "Живое уведомление", "A trip or a workout", "Поездка или тренировка", OneLive),
        o("oui-nowbar", sys, "Now Bar", "Now Bar", "What's going on now", "Что происходит сейчас", OneNowBar),
        o("oui-nowbar-media", sys, "Now Bar, music", "Now Bar: музыка", "Track and buttons", "Трек и кнопки", OneNowBar, mapOf("style" to "media", "title" to "Night drive")),
        o("oui-nowbar-timer", sys, "Now Bar, timer", "Now Bar: таймер", "Counts down", "Обратный отсчёт", OneNowBar, mapOf("style" to "timer", "icon" to "Timer", "title" to "00:05:39")),
        o("oui-nowbar-charge", sys, "Now Bar, charging", "Now Bar: зарядка", "Fills with charge", "Заполняется зарядом", OneNowBar, mapOf("style" to "charge", "title" to "69")),
        o("oui-widget", sys, "Widget 2 × 1", "Виджет 2 × 1", "Home screen", "Рабочий стол", OneWidget),
        o("oui-widget-22", sys, "Widget 2 × 2", "Виджет 2 × 2", "Home screen", "Рабочий стол", OneWidget, mapOf("size" to "2x2")),
        o("oui-widget-42", sys, "Widget 4 × 2", "Виджет 4 × 2", "Home screen", "Рабочий стол", OneWidget, mapOf("size" to "4x2")),
        o("oui-appicon", sys, "App icon", "Иконка приложения", "Samsung's soft square", "Мягкий квадрат", OneAppIcon),
        o("oui-dock", sys, "App dock", "Док приложений", "Four apps and all apps", "Четыре приложения и все", OneDock),
        o("oui-keyboard", sys, "Keyboard", "Клавиатура", "With a toolbar", "С панелью инструментов", OneKeyboard),
        o("oui-status-bar", sys, "Status bar", "Статус-бар", "Time, Wi-Fi, battery", "Время, Wi-Fi, батарея", OneStatusBar),
        o("oui-navigation", sys, "Navigation bar", "Навигация", "Gestures or buttons", "Жесты или кнопки", OneNavButtons),
        LibItem("oui-screen", sys, { tr("Galaxy screen", "Экран Galaxy") }, { tr("412 × 893 with system bars", "412 × 893 с системными панелями") }, { p ->
            B(p).apply {
                val c = Oui(false, null)
                val f = frame("Galaxy", 0f, 0f, 412f, 893f, fill = c.bg, radius = 0f, clip = true)
                nodes[0] = nodes[0].copy(libProps = mapOf("kit" to "oneui"))
                oneStatus(f, 412f, c, "9:41")
                rect("Gesture line", 134f, 880f, 144f, 4f, f, c.sub, 2f)
                for (i in nodes.indices) if (nodes[i].name == "Gesture line") nodes[i] = nodes[i].copy(constraintH = 3, constraintV = 1)
            }.nodes
        }),
        oneScreen("oui-screen-settings", "Settings screen", "Экран настроек", "Built from the kit", "Собран из деталей", listOf(
            OnePart(OneAppBar, 0f, 40f, mapOf("actions" to "0")),
            OnePart(OneList, 0f, 264f, mapOf("accessory" to "none", "colored" to "true", "items" to "Connections,Connected devices", "details" to "", "icon1" to "one:wifi", "icon2" to "one:network")),
            OnePart(OneList, 0f, 408f, mapOf("accessory" to "none", "colored" to "true", "items" to "Modes and Routines,Sounds and vibration,Notifications", "details" to "", "icon1" to "one:routines", "icon2" to "one:sounds", "icon3" to "one:notifications")),
            OnePart(OneList, 0f, 616f, mapOf("accessory" to "none", "colored" to "true", "items" to "Display,Battery,Home screen", "details" to "", "icon1" to "one:display", "icon2" to "one:battery", "icon3" to "one:home")),
            OnePart(OneSearch, 68f, 806f),
        )),
        oneScreen("oui-screen-app", "App screen", "Экран приложения", "Header, cards and a glass bar", "Шапка, карточки, стеклянная панель", listOf(
            OnePart(OneAppBar, 0f, 44f, mapOf("logo" to "true", "title" to "Reminder", "subtitle" to "Two things today", "label" to "Add", "actions" to "0")),
            OnePart(OneMasterSwitch, 10f, 340f, mapOf("label" to "On")),
            OnePart(OneList, 0f, 424f, mapOf("accessory" to "check", "items" to "Buy flowers,Call mum", "details" to "18:00,", "on" to "1,0")),
            OnePart(OneTipCard, 10f, 593f), OnePart(OneTabBar, 0f, 806f),
        )),
        oneScreen("oui-screen-panel", "Quick panel", "Быстрая панель", "One UI 9 layout", "Как в One UI 9", listOf(
            OnePart(OneTile, 20f, 110f, mapOf("on" to "true")), OnePart(OneTile, 215f, 110f, mapOf("title" to "Bluetooth", "subtitle" to "Galaxy Buds", "icon" to "Bluetooth")),
            OnePart(OneQuickPanel, 20f, 207f, mapOf("columns" to "2", "items" to "Sound,Auto rotate,Flight mode,Torch", "on" to "1,1,0,0", "width" to "177")), OnePart(OnePlayer, 215f, 207f, mapOf("size" to "small", "width" to "177")),
            OnePart(OneSlider, 19f, 402f, mapOf("style" to "thick", "value" to "62", "width" to "374")), OnePart(OneSlider, 19f, 500f, mapOf("style" to "thick", "value" to "40", "icon" to "Speaker", "width" to "374")),
            OnePart(OneSim, 19f, 598f), OnePart(OneThings, 19f, 696f),
            OnePart(OneTile, 20f, 794f, mapOf("style" to "shortcut", "title" to "Quick Share", "subtitle" to "Contacts", "icon" to "Share")), OnePart(OneTile, 215f, 794f, mapOf("style" to "shortcut", "title" to "Smart View", "subtitle" to "Off", "icon" to "Cast")),
        ), night = true),
        oneScreen("oui-screen-noti", "Notifications", "Уведомления", "One UI 9 layout", "Как в One UI 9", listOf(
            OnePart(OneSlider, 19f, 120f, mapOf("style" to "thick", "value" to "55", "width" to "374")), OnePart(OnePlayer, 19f, 226f), OnePart(OneLive, 16f, 422f, mapOf("width" to "380")),
            OnePart(OneNotification, 16f, 640f), OnePart(OneNotification, 16f, 730f, mapOf("title" to "Clock", "message" to "Alarm at 7:00", "icon" to "Alarm", "accent" to "purple")),
        ), night = true),
        oneScreen("oui-screen-lock", "Lock screen", "Экран блокировки", "Clock, notifications, Now Bar", "Часы, уведомления, Now Bar", listOf(
            OnePart(OneNotification, 32f, 436f, mapOf("width" to "348")), OnePart(OneNotification, 32f, 524f, mapOf("title" to "Clock", "message" to "Alarm at 7:00", "icon" to "Alarm", "accent" to "purple", "width" to "348")),
            OnePart(OneNowBar, 85f, 804f),
        ), night = true, lock = true),
    )
}

internal class OnePart(val comp: ParamComponent, val x: Float, val y: Float, val props: Map<String, String> = emptyMap())

/** A whole Galaxy screen made of the kit's live components: every part stays configurable and works in Play mode. */
private fun oneScreen(key: String, en: String, ru: String, nEn: String, nRu: String, parts: List<OnePart>, night: Boolean = false, lock: Boolean = false) = LibItem(key, LibCategory.ONE_SYSTEM, { tr(en, ru) }, { tr(nEn, nRu) }, { p ->
    B(p).apply {
        val c = Oui(night, null)
        val f = frame(tr(en, ru), 0f, 0f, 412f, 893f, fill = c.bg, clip = true)
        nodes[0] = nodes[0].copy(libProps = mapOf("kit" to "oneui"))
        if (night) {
            // A soft violet wallpaper; the panel lies over it, blurred and dimmed
            nodes[0] = nodes[0].copy(fills = listOf(Fill(type = FillType.LINEAR, angle = 70f, stops = listOf(GradientStop(0f, 0xFFB79BE8L), GradientStop(0.45f, 0xFFE3B4C4L), GradientStop(1f, 0xFF6E63D9L)))))
            node(Node(newId(), NodeType.ELLIPSE, "Glow", null, 0f, 0f, 420f, 560f, fills = listOf(Fill(0xCC5B32C9L)), effects = listOf(Effect(EffectType.LAYER_BLUR, blur = 90f))), 60f, -60f, f)
            node(Node(newId(), NodeType.ELLIPSE, "Glow", null, 0f, 0f, 380f, 380f, fills = listOf(Fill(0xB3FFC2B0L)), effects = listOf(Effect(EffectType.LAYER_BLUR, blur = 90f))), -140f, 380f, f)
            if (!lock) rect("Dim", 0f, 0f, 412f, 893f, f, 0x3317171AL)
        }
        fun put(comp: ParamComponent, x: Float, y: Float, extra: Map<String, String>) {
            val words = app.maket.ui.I18n.language == app.maket.ui.AppLanguage.RU
            // Only what is read is translated: an icon called "Search" stays that icon
            val texts = comp.props.filterIsInstance<TextProp>().map { it.key }.toSet()
            val props = (comp.defaults + (if (night) mapOf("appearance" to "dark") else emptyMap()) + extra).mapValues { (k, t) -> if (words && k in texts) oneUiRu[t] ?: t else t }
            val built = comp.build(Offset(p.x + x, p.y + y), props)
            nodes += built.withParts(built.first { it.parentId == null }.id).map { if (it.parentId == null) it.copy(parentId = f, libKey = comp.id, libProps = props) else it }
        }
        put(OneStatusBar, 0f, 0f, emptyMap())
        if (night && !lock && key == "oui-screen-panel") listOf("Edit", "ph:power", "Settings").forEachIndexed { i, n -> val b = oCell("Panel button", 240f + i * 53f, 55f, 46f, 46f, f, radius = 23f); oIcon(n, b, c.text, 24f, filled = true) }
        if (key == "oui-screen-noti") {
            oText("Clock", "8:21", f, 26f, 700, c.text, x = 30f, y = 60f); oText("Date", tr("Tue 22 Dec", "Вт, 22 дек."), f, 18f, 500, c.text, x = 96f, y = 67f)
            oText("Section", tr("Other notifications", "Другие уведомления"), f, 14f, 400, c.text, x = 30f, y = 614f)
        }
        if (lock) {
            oText("Date", tr("Tue, December 22", "Вт, 22 декабря"), f, 22f, 500, c.text, width = 412f, align = TextAlignment.CENTER, y = 116f)
            oText("Hours", "09", f, 100f, 300, c.text, width = 412f, align = TextAlignment.CENTER, y = 146f)
            oText("Minutes", "41", f, 100f, 300, c.text, width = 412f, align = TextAlignment.CENTER, y = 236f)
            oText("Hint", tr("Swipe to unlock", "Проведите, чтобы разблокировать"), f, 16f, 400, c.text, width = 412f, align = TextAlignment.CENTER, y = 762f)
            listOf(29f to "Call", 341f to "PhotoCamera").forEach { (x, n) -> val b = oCell("Shortcut", x, 813f, 43f, 43f, f, fill = 0x59303038L, radius = 21.5f, effects = listOf(Effect(EffectType.BACKGROUND_BLUR, blur = 24f))); oIcon(n, b, c.text, 22f, filled = true) }
        }
        parts.forEach { put(it.comp, it.x, it.y, it.props) }
        put(OneNavButtons, 0f, 869f, emptyMap())
    }.nodes
})

/** Russian for the kit's default texts (chosen when a component is placed). */
internal val oneUiRu: Map<String, String> = mapOf(
    "Connections,Connected devices" to "Подключения,Подключённые устройства", "Modes and Routines,Sounds and vibration,Notifications" to "Режимы и сценарии,Звуки и вибрация,Уведомления", "Display,Battery,Home screen" to "Дисплей,Батарея,Главный экран",
    "Button" to "Кнопка", "Little button" to "Кнопка поменьше", "Connected" to "Подключено", "Images,Album,Stories,Search" to "Снимки,Альбомы,Истории,Поиск", "Images,Album,Stories,Search,Menu" to "Снимки,Альбомы,Истории,Поиск,Меню",
    "Images,Album,Stories" to "Снимки,Альбомы,Истории", "Receive,Send" to "Получить,Отправить", "Option 1,Option 2,Selected,Option 3,Option 4" to "Ночь,Фото,Портрет,Видео,Ещё", "Title" to "Заголовок", "Subtitle" to "Подзаголовок",
    "Enlarged headers" to "Крупная шапка", "This is text inside a header." to "Это текст внутри шапки.", "Add to,Copy,Share,Delete,More" to "Добавить,Копия,Отправить,Удалить,Ещё", "Cancel,Save" to "Отмена,Сохранить",
    "What are you looking for?" to "Что вы ищете?", "Suggested action" to "Предложенное действие", "Home,Downloads,Trash" to "Главная,Загрузки,Корзина", "Wi-Fi,Bluetooth,NFC and payments" to "Wi-Fi,Bluetooth,NFC и оплата",
    "Light,Dark" to "Светлая,Тёмная", "One UI version" to "Версия One UI", "Edit,Select,Sort by,Slideshow,Settings" to "Изменить,Выбрать,Порядок,Слайд-шоу,Настройки",
    "This is a menu title" to "Заголовок меню", "This is a menu slot,Put whatever you want here,Literally whatever" to "Первый пункт,Здесь может быть что угодно,Совсем что угодно",
    "Videos,Favourites,Recent,Locations,Private album,Trash,Settings,Studio" to "Видео,Избранное,Недавние,Места,Личное,Корзина,Настройки,Студия", "Call,Message,Video,Mail,Map,Share" to "Звонок,Сообщение,Видео,Почта,Карта,Отправить",
    "Today,Scheduled,Starred,Places,Done,All" to "Сегодня,По плану,Важные,Места,Готово,Все", "Sound,Auto rotate,Flight mode,Torch" to "Звук,Автоповорот,Авиарежим,Фонарик", "Off" to "Выключено", "Carrier" to "Оператор", "History,Downloads,AI,Add to,Settings" to "История,Загрузки,ИИ,Добавить,Настройки",
    "Desktop,Add-ons,Ad block,Privacy,Dark mode,Find,Text size,Save PDF" to "Версия ПК,Дополнения,Без рекламы,Защита,Тёмный,Найти,Размер,PDF",
    "Lights" to "Свет", "2 on" to "2 включено", "Contacts" to "Контакты", "Two things today" to "Два дела на сегодня", "Add" to "Добавить", "Drive 1 min (500 m)" to "Ехать 1 мин (500 м)", "Arrival: 8:22" to "Прибытие: 8:22", "Lenina street, 12" to "улица Ленина, 12", "End trip" to "Завершить",
    "8 min away" to "Через 8 мин", "Arrives 9:45–9:50" to "Приедет в 9:45–9:50", "Text" to "Текст", "Album" to "Альбом", "Note" to "Заметка", "28 Aug" to "28 авг.", "App" to "Приложение", "This page" to "Эта страница", "Calls,Messages,Data" to "Звонки,Сообщения,Данные",
    "Sounds and vibration,Notifications,Display" to "Звуки и вибрация,Уведомления,Дисплей", "Sound mode • Ringtone,Status bar • Do not disturb,Brightness • Dark mode" to "Режим звука • Рингтон,Строка состояния • Не беспокоить,Яркость • Тёмный режим",
    "All,Unread,Family,Work" to "Все,Непрочитанные,Семья,Работа", "Home,Gallery,Favourites" to "Главная,Галерея,Избранное", "Day,Week,Month" to "День,Неделя,Месяц",
    "Settings" to "Настройки", "Share,Edit,Delete,More" to "Поделиться,Изменить,Удалить,Ещё", "Enter a name" to "Введите имя",
    "Connections,Sounds and vibration,Notifications,Display" to "Подключения,Звуки и вибрация,Уведомления,Дисплей",
    "Wi-Fi • Bluetooth,Sound mode • Ringtone,Status bar • Do not disturb,Brightness • Dark mode" to "Wi-Fi • Bluetooth,Режим звука • Рингтон,Строка состояния • Не беспокоить,Яркость • Тёмный режим",
    "Home,," to "Дом,,", "Home" to "Дом", "18:00," to "18:00,", "Light,Dark,Automatic" to "Светлая,Тёмная,Автоматически", "Pictures,Videos,Documents" to "Изображения,Видео,Документы", "On" to "Включено", 
    "Back up your photos" to "Сохраните свои фото", "Keep your pictures safe if you lose your phone." to "Снимки останутся с вами, даже если телефон потеряется.", "Turn on" to "Включить",
    "Date,Name,Size" to "Дата,Имя,Размер", "Edit,Select,Sort by,Settings" to "Изменить,Выбрать,Сортировка,Настройки",
    "Delete 3 pictures?" to "Удалить 3 изображения?", "They'll stay in the Recycle bin for 30 days." to "Они останутся в корзине на 30 дней.", "Cancel,Delete" to "Отмена,Удалить",
    "Quick Share,Messages,Email,Bluetooth" to "Quick Share,Сообщения,Почта,Bluetooth", "Copied to clipboard" to "Скопировано в буфер обмена", "Moved to Recycle bin" to "Перемещено в корзину", "Undo" to "Отменить",
    "Wi-Fi,Sound,Bluetooth,Auto rotate,Flight mode,Torch,Mobile data,Power saving" to "Wi-Fi,Звук,Bluetooth,Автоповорот,Авиарежим,Фонарик,Моб. данные,Экономия",
    "Dark mode,Battery protection" to "Тёмный режим,Защита батареи", "Clock" to "Часы", "Alarm at 7:00" to "Будильник на 7:00", "Every weekday" to "По будням", "Reminder" to "Напоминания", "Today" to "Сегодня",
    "Buy flowers,Call mum" to "Купить цветы,Позвонить маме", "Messages" to "Сообщения", "Anna" to "Анна", "Search" to "Поиск",
    "See you at 7 by the river" to "Увидимся в 7 у реки", "Reply,Mark as read" to "Ответить,Прочитано", "Night drive" to "Ночная дорога", "Timer" to "Таймер",
)
