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
// Samsung's own support library (SESL) as the open-source ports of One UI document them; the bars, quick panel and
// player follow One UI 9. Icons are the basic pack (Phosphor, MIT). Not made or endorsed by Samsung; none of its
// artwork, icons or fonts are included.
// Everything interactive is a configurable component, so Play mode can press, drag and pick in it (OneUiPlay.kt).
// ================================================================================================

/** The orange of One UI badges. */
private const val OUI_BADGE = 0xFFEF5E16L

/** One UI colours in light or dark. */
internal class Oui(val dark: Boolean, accent: String?) {
    val bg = if (dark) 0xFF010101L else 0xFFF6F6F6L
    val card = if (dark) 0xFF171717L else 0xFFFCFCFCL
    val text = if (dark) 0xFFFAFAFAL else 0xFF010101L
    val sub = if (dark) 0xFFA8A9A9L else 0xFF858585L
    val hint = if (dark) 0xFF6E6E6EL else 0xFFA6A6A6L
    /** Small headings over a block. */
    val heading = if (dark) 0xFF999999L else 0xFF8C8C8CL
    val divider = if (dark) 0x26FFFFFFL else 0x14000000L
    val control = if (dark) 0xFF2E2E2EL else 0xFFE8E8E8L
    /** A switch that is off, an empty check. */
    val controlStrong = if (dark) 0xFF666660L else 0xFF999999L
    /** The part of a slider still ahead. */
    val rail = if (dark) 0xFF4F4F4FL else 0xFFCACACAL
    /** Floating bars and buttons over content: nearly solid, a little of what's behind comes through. */
    val float = if (dark) 0xE6252525L else 0xEBFFFFFFL
    val pop = if (dark) 0xFF252525L else 0xFFFAFAFAL
    val selected = if (dark) 0xFF3D3D3DL else 0xFFE9E9E9L
    val white = 0xFFFAFAFAL
    val error = if (dark) 0xFFF76F68L else 0xFFDB332AL

    /** Sliders, tabs, icons, links. */
    val accent: Long = when (accent) {
        "green" -> if (dark) 0xFF5AD69EL else 0xFF14A866L
        "orange" -> if (dark) 0xFFF6874FL else 0xFFEF5E16L
        "red" -> if (dark) 0xFFF76F68L else 0xFFDB332AL
        "purple" -> if (dark) 0xFFA48BFFL else 0xFF7A5AF5L
        "mono" -> text
        else -> if (dark) 0xFF3E91FFL else 0xFF0381FEL
    }
    /** Contained buttons. */
    val button: Long = when (accent) { null, "", "blue" -> if (dark) 0xFF3E91FFL else 0xFF0072DEL; else -> this.accent }
    /** Switches and check marks when on. */
    val on: Long = when (accent) { null, "", "blue" -> if (dark) 0xFF3E91FFL else 0xFF0381FEL; else -> this.accent }
    val onAccent = if (accent == "mono" && dark) 0xFF010101L else white
}

internal fun Map<String, String>.oui() = Oui(this["appearance"] == "dark", this["accent"])
internal fun Map<String, String>.obool(k: String) = this[k] == "true"
internal fun Map<String, String>.onum(k: String, d: Float) = this[k]?.toFloatOrNull() ?: d
internal fun Map<String, String>.oint(k: String, d: Int) = this[k]?.toFloatOrNull()?.roundToInt() ?: d
/** A comma-separated setting; blanks are kept, so "a,,c" leaves the second one empty. */
internal fun Map<String, String>.olist(k: String): List<String> = this[k].orEmpty().let { if (it.isBlank()) emptyList() else it.split(',').map { s -> s.trim() } }
internal fun Map<String, String>.obits(k: String): List<Boolean> = olist(k).map { it == "1" || it == "true" }
private fun Map<String, String>.owide(d: Float, min: Float): Float = (this["_w"]?.toFloatOrNull() ?: this["width"]?.toFloatOrNull() ?: d).coerceAtLeast(min)

private fun t(en: String, ru: String): () -> String = { tr(en, ru) }
private val appearanceP = ChoiceProp("appearance", t("Appearance", "Оформление"), listOf("light" to t("Light", "Светлое"), "dark" to t("Dark", "Тёмное")))
private val accentP = ChoiceProp("accent", t("Accent", "Акцент"), listOf(
    "blue" to t("Blue", "Синий"), "green" to t("Green", "Зелёный"), "orange" to t("Orange", "Оранжевый"),
    "red" to t("Red", "Красный"), "purple" to t("Purple", "Фиолетовый"), "mono" to t("Monochrome", "Монохром"),
))
private fun widthP(min: Float = 120f, max: Float = 1200f) = NumberProp("width", t("Width", "Ширина"), min, max)

private fun oRow(gap: Float = 0f, padH: Float = 0f, justify: LayoutAlign = LayoutAlign.START, hug: Boolean = false, padV: Float = 0f) =
    AutoLayout(LayoutDirection.HORIZONTAL, gap = gap, paddingH = padH, paddingV = padV, align = LayoutAlign.CENTER, hug = hug, justify = justify)
private fun oCol(gap: Float = 0f, padH: Float = 0f, padV: Float = 0f, align: LayoutAlign = LayoutAlign.START, justify: LayoutAlign = LayoutAlign.START, hugH: Boolean = false) =
    AutoLayout(LayoutDirection.VERTICAL, gap = gap, paddingH = padH, paddingV = padV, align = align, hug = false, justify = justify, hugW = false, hugH = hugH)

/** A box whose content sits exactly in its middle. */
private fun B.oCell(
    name: String, x: Float, y: Float, w: Float, h: Float, parent: String?, fill: Long? = null, radius: Float = 0f, effects: List<Effect> = emptyList(),
    justify: LayoutAlign = LayoutAlign.CENTER, gap: Float = 0f, padH: Float = 0f, stroke: StrokeStyle? = null, clip: Boolean = false,
) = frame(name, x, y, w, h, parent, fill = fill, radius = radius, stroke = stroke, layout = oRow(gap, padH, justify), effects = effects, clip = clip)

/** Text in the system face — on a Galaxy phone that is Samsung's own. */
private fun B.oText(
    name: String, text: String, parent: String?, size: Float = 17f, weight: Int = 400, color: Long, width: Float? = null,
    align: TextAlignment = TextAlignment.LEFT, x: Float = 0f, y: Float = 0f,
): String = node(Node(
    newId(), NodeType.TEXT, name, null, 0f, 0f, width ?: 10f, size * 1.2f, text = text, fontSize = size, fontWeight = weight,
    font = FontKind.ROBOTO, fills = listOf(Fill(color)), autoWidth = width == null, textAlign = align,
), x, y, parent)

private fun B.oIcon(name: String?, parent: String?, color: Long, size: Float = 24f, x: Float = 0f, y: Float = 0f, filled: Boolean = false): String {
    val v = basicIconByName(name, filled) ?: basicIconByName("Star", filled)!!
    return icon(v, x, y, parent, color, size)
}

/** What fits on one line of [width] at [size]; longer text ends in "…" instead of wrapping under its neighbours. */
private fun oFit(text: String, width: Float, size: Float): String {
    val n = (width / (size * 0.54f)).toInt().coerceAtLeast(2)
    return if (text.length <= n) text else text.take(n - 1).trimEnd() + "…"
}
/** The end of a typed line (the caret's side). */
private fun oTail(text: String, width: Float, size: Float): String {
    val line = text.substringAfterLast('\n')
    val n = (width / (size * 0.54f)).toInt().coerceAtLeast(3)
    return if (line.length <= n) line else "…" + line.takeLast(n - 1)
}

private val floatShadow = listOf(
    Effect(EffectType.DROP_SHADOW, color = 0x1F000000L, y = 4f, blur = 16f),
    Effect(EffectType.DROP_SHADOW, color = 0x0F000000L, y = 0f, blur = 2f),
)
private val floatFx = floatShadow + Effect(EffectType.BACKGROUND_BLUR, blur = 16f)
private val popShadow = listOf(Effect(EffectType.DROP_SHADOW, color = 0x33000000L, y = 8f, blur = 28f))

private fun oui(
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
}

// ------------------------------------------------------------------ controls

/** The switch: a 46 × 26 track with a 22 dp knob, 2 dp in. */
private fun B.oSwitch(x: Float, y: Float, parent: String?, on: Boolean, c: Oui, name: String = "Switch"): String {
    val f = frame(name, x, y, 46f, 26f, parent, fill = if (on) c.on else c.controlStrong, radius = 13f)
    node(Node(newId(), NodeType.ELLIPSE, "Knob", null, 0f, 0f, 22f, 22f, fills = listOf(Fill(c.white)),
        effects = listOf(Effect(EffectType.DROP_SHADOW, color = 0x40000000L, y = 1f, blur = 2f))), if (on) 22f else 2f, 2f, f)
    return f
}

private fun B.oCheck(parent: String?, on: Boolean, c: Oui): String {
    val f = oCell("Check", 0f, 0f, 20f, 20f, parent, fill = if (on) c.on else null, radius = 10f, stroke = if (on) null else StrokeStyle(c.controlStrong, 2f, align = 1))
    if (on) oIcon("Check", f, c.white, 14f)
    return f
}

private fun B.oRadio(parent: String?, on: Boolean, c: Oui): String {
    val f = frame("Radio", 0f, 0f, 20f, 20f, parent, radius = 10f, stroke = StrokeStyle(if (on) c.on else c.controlStrong, 2f, align = 1))
    if (on) dot("Centre", 5f, 5f, 10f, f, c.on)
    return f
}

val OneButton = oui(
    "oui-button", t("One UI button", "Кнопка One UI"),
    listOf(
        ChoiceProp("style", t("Style", "Стиль"), listOf("filled" to t("Contained, colour", "Цветная"), "gray" to t("Contained, grey", "Серая"), "flat" to t("Flat", "Плоская"))),
        ChoiceProp("size", t("Size", "Размер"), listOf("small" to t("Small", "Маленькая"), "medium" to t("Medium", "Средняя"), "large" to t("Large", "Большая"))),
        TextProp("label", t("Label", "Подпись")), ToggleProp("showIcon", t("Icon", "Иконка")), IconProp("icon", t("Icon", "Иконка")), ToggleProp("disabled", t("Disabled", "Недоступна")),
    ),
    mapOf("style" to "filled", "size" to "medium", "label" to "Done", "showIcon" to "false", "icon" to "Add", "disabled" to "false"),
    visibleIf = { p, v -> p.key != "icon" || v.obool("showIcon") },
) { v ->
    val c = v.oui()
    val size = v["size"]
    val h = v["_h"]?.toFloatOrNull()?.coerceAtLeast(24f) ?: when (size) { "small" -> 28f; "large" -> 44f; else -> 36f }
    val fs = when (size) { "small" -> 13f; "large" -> 17f; else -> 15f }
    val pad = when (size) { "small" -> 12f; "large" -> 24f; else -> 16.5f }
    val (bg, fg) = when (v["style"]) { "gray" -> c.control to c.text; "flat" -> null to (if (v["accent"] == "mono") c.text else c.accent); else -> c.button to c.onAccent }
    val w = v["_w"]?.toFloatOrNull()
    val f = frame(tr("Button", "Кнопка"), 0f, 0f, w ?: 10f, h, fill = bg, radius = h / 2f,
        layout = oRow(6f, pad, LayoutAlign.CENTER).let { if (w == null) it.copy(hugW = true, hugH = false) else it })
    if (v.obool("showIcon")) oIcon(v["icon"], f, fg, fs + 5f)
    oText("Label", v["label"].orEmpty().ifBlank { "Button" }, f, fs, if (size == "large") 700 else 600, fg)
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
    val d0 = if (v["size"] == "large") 56f else 44f
    val d = listOfNotNull(v["_w"]?.toFloatOrNull(), v["_h"]?.toFloatOrNull()).minOrNull()?.coerceAtLeast(20f) ?: d0
    val (bg, fg) = when (v["style"]) { "filled" -> c.button to c.onAccent; "plain" -> null to c.text; else -> c.float to c.text }
    val f = oCell(tr("Button", "Кнопка"), 0f, 0f, d, d, null, fill = bg, radius = d / 2f, effects = when (v["style"]) { "plain" -> emptyList(); "filled" -> floatShadow; else -> floatFx })
    oIcon(v["icon"], f, fg, 24f * d / d0)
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
        ChoiceProp("style", t("Style", "Стиль"), listOf("thin" to t("In a list", "Обычный"), "thick" to t("Quick panel", "Быстрая панель"), "level" to t("Steps", "С шагами"))),
        NumberProp("value", t("Value", "Значение"), 0f, 100f, "%"), NumberProp("steps", t("Steps", "Шагов"), 2f, 10f), IconProp("icon", t("Icon", "Иконка")), widthP(),
    ),
    mapOf("style" to "thin", "value" to "45", "steps" to "5", "icon" to "WbSunny", "width" to "340"),
    visibleIf = { p, v -> when (p.key) { "steps" -> v["style"] == "level"; "icon" -> v["style"] == "thick"; else -> true } },
) { v ->
    val c = v.oui()
    val w = v.owide(340f, 80f)
    var k = v.onum("value", 45f).coerceIn(0f, 100f) / 100f
    if (v["style"] == "thick") {
        // One UI 9: thicker, no outline, the icon rides at the start
        val h = 60f
        val f = frame(tr("Slider", "Слайдер"), 0f, 0f, w, h, fill = c.control, radius = h / 2f, clip = true)
        val fw = max(h, w * k)
        node(Node(newId(), NodeType.RECT, "Fill", null, 0f, 0f, fw, h, cornerRadius = h / 2f, fills = listOf(Fill(c.accent))), 0f, 0f, f)
        val ic = oCell("Sun", 0f, 0f, h, h, f)
        oIcon(v["icon"], ic, c.onAccent, 24f)
    } else {
        val n = v.oint("steps", 5).coerceIn(2, 10)
        if (v["style"] == "level") k = (k * n).roundToInt() / n.toFloat()
        val f = frame(tr("Slider", "Слайдер"), 0f, 0f, w, 32f)
        val th = 18f
        val x = k * (w - th)
        rect("Track", 0f, 14f, w, 4f, f, c.rail, 2f)
        rect("Fill", 0f, 14f, max(4f, x + th / 2f), 4f, f, c.accent, 2f)
        if (v["style"] == "level") for (i in 0..n) dot("Tick", th / 2f + (w - th) * i / n - 3.5f, 12.5f, 7f, f, if (i <= k * n) c.accent else c.rail)
        node(Node(newId(), NodeType.ELLIPSE, "Handle", null, 0f, 0f, th, th, fills = listOf(Fill(c.accent)),
            effects = listOf(Effect(EffectType.DROP_SHADOW, color = 0x2E000000L, y = 1f, blur = 3f))), x, 7f, f)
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

private val navIcons = listOf("Home", "Photo", "FavoriteBorder", "PersonOutline", "Settings")

val OneTabBar = oui(
    "oui-tabbar", t("One UI floating tab bar", "Парящая панель вкладок One UI"),
    listOf(
        TextProp("items", t("Tabs (comma separated, 2–5)", "Вкладки (через запятую, 2–5)")), NumberProp("selected", t("Selected", "Выбрана"), 1f, 5f),
        ChoiceProp("content", t("Shows", "Показывать"), listOf("both" to t("Icon and label", "Иконка и подпись"), "text" to t("Label", "Подпись"), "icon" to t("Icon", "Иконка"))),
        IconProp("icon1", t("Icon 1", "Иконка 1")), IconProp("icon2", t("Icon 2", "Иконка 2")), IconProp("icon3", t("Icon 3", "Иконка 3")), IconProp("icon4", t("Icon 4", "Иконка 4")), IconProp("icon5", t("Icon 5", "Иконка 5")),
        ToggleProp("search", t("Button beside", "Кнопка рядом")), IconProp("icon", t("Button icon", "Иконка кнопки")),
        TextProp("badges", t("Badges by tab (e.g. ,3,,•)", "Бейджи по вкладкам (напр. ,3,,•)")), NumberProp("width", t("Screen width", "Ширина экрана"), 280f, 1200f),
    ),
    mapOf("items" to "Home,Gallery,Favourites", "selected" to "1", "content" to "both", "icon1" to navIcons[0], "icon2" to navIcons[1], "icon3" to navIcons[2], "icon4" to navIcons[3], "icon5" to navIcons[4],
        "search" to "true", "icon" to "Search", "badges" to "", "width" to "412"),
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
    val h = if (both) 60f else 52f
    val side = v.obool("search")
    val room = sw - 32f - (if (side) h + 8f else 0f)
    // Compact: as wide as its tabs need, at most the screen
    val longest = items.maxOf { it.length } * (if (both) 12f else 15f) * 0.66f + 26f
    val iw = min((room - 8f) / n, if (v["content"] == "icon") 64f else max(92f, longest))
    val bw = iw * n + 8f
    val x0 = (sw - bw - (if (side) h + 8f else 0f)) / 2f
    val root = frame(tr("Tab bar", "Панель вкладок"), 0f, 0f, sw, h)
    val bar = frame("Bar", x0, 0f, bw, h, root, fill = c.float, radius = h / 2f, effects = floatFx)
    node(Node(newId(), NodeType.RECT, "Selection", null, 0f, 0f, iw, h - 8f, cornerRadius = (h - 8f) / 2f, fills = listOf(Fill(c.selected))), 4f + sel * iw, 4f, bar)
    val badges = v.olist("badges")
    items.forEachIndexed { i, s ->
        val on = i == sel
        val col = if (on) (if (v["accent"] == "blue" || v["accent"] == null) c.text else c.accent) else c.sub
        val tab = frame("Tab", 4f + i * iw, 4f, iw, h - 8f, bar, layout = oCol(1f, align = LayoutAlign.CENTER, justify = LayoutAlign.CENTER))
        if (v["content"] != "text") oIcon(v["icon${i + 1}"], tab, col, 24f, filled = on)
        if (v["content"] != "icon") {
            val fs = if (both) 12f else 15f
            oText("Label", oFit(s, iw - 8f, fs), tab, fs, if (on) 700 else 600, col, width = iw - 6f, align = TextAlignment.CENTER)
        }
        val b = badges.getOrNull(i).orEmpty()
        if (b.isNotEmpty()) {
            val dot = b == "•" || b == "."
            val w = if (dot) 8f else max(16f, 8f + b.length * 7f)
            val bc = oCell("Badge", 4f + i * iw + iw / 2f + 6f, if (dot) 9f else 5f, w, if (dot) 8f else 16f, bar, fill = OUI_BADGE, radius = 8f)
            if (!dot) oText("Count", b, bc, 10f, 700, c.white)
        }
    }
    if (side) {
        val s = oCell("Side button", x0 + bw + 8f, 0f, h, h, root, fill = c.float, radius = h / 2f, effects = floatFx)
        oIcon(v["icon"], s, c.text, 24f)
    }
}

val OneSubTabs = oui(
    "oui-subtabs", t("One UI sub tabs", "Вкладки в блоке One UI"),
    listOf(TextProp("items", t("Tabs (comma separated)", "Вкладки (через запятую)")), NumberProp("selected", t("Selected", "Выбрана"), 1f, 5f), widthP()),
    mapOf("items" to "Day,Week,Month", "selected" to "1", "width" to "380"), accent = false,
) { v ->
    val c = v.oui()
    val items = v.olist("items").filter { it.isNotEmpty() }.take(5).ifEmpty { listOf("One", "Two") }
    val n = items.size
    val w = v.owide(380f, 48f * n)
    val sel = (v.oint("selected", 1) - 1).coerceIn(0, n - 1)
    val f = frame(tr("Sub tabs", "Вкладки"), 0f, 0f, w, 40f, fill = c.control, radius = 20f)
    val iw = (w - 8f) / n
    node(Node(newId(), NodeType.RECT, "Selection", null, 0f, 0f, iw, 32f, cornerRadius = 16f, fills = listOf(Fill(if (c.dark) 0xFF55555CL else c.card)),
        effects = listOf(Effect(EffectType.DROP_SHADOW, color = 0x1A000000L, y = 1f, blur = 4f))), 4f + sel * iw, 4f, f)
    items.forEachIndexed { i, s ->
        val tab = oCell("Tab", 4f + i * iw, 4f, iw, 32f, f)
        oText("Label", oFit(s, iw - 12f, 14f), tab, 14f, if (i == sel) 700 else 500, if (i == sel) c.text else c.sub, width = iw - 8f, align = TextAlignment.CENTER)
    }
}

val OneAppBar = oui(
    "oui-appbar", t("One UI app bar", "Верхняя панель One UI"),
    listOf(
        ChoiceProp("style", t("Size", "Размер"), listOf("expanded" to t("Expanded", "Развёрнутая"), "collapsed" to t("Collapsed", "Свёрнутая"))),
        TextProp("title", t("Title", "Заголовок")), TextProp("subtitle", t("Subtitle", "Подзаголовок")), ToggleProp("back", t("Back button", "Кнопка «Назад»")),
        NumberProp("actions", t("Buttons on the right", "Кнопок справа"), 0f, 3f),
        IconProp("icon1", t("Button 1", "Кнопка 1")), IconProp("icon2", t("Button 2", "Кнопка 2")), IconProp("icon3", t("Button 3", "Кнопка 3")),
        NumberProp("width", t("Screen width", "Ширина экрана"), 280f, 1200f),
    ),
    mapOf("style" to "expanded", "title" to "Settings", "subtitle" to "", "back" to "false", "actions" to "2", "icon1" to "Search", "icon2" to "MoreVert", "icon3" to "Add", "width" to "412"),
    visibleIf = { p, v -> !p.key.startsWith("icon") || (p.key.last() - '0') <= v.oint("actions", 2) }, accent = false,
) { v ->
    val c = v.oui()
    val sw = v.owide(412f, 260f)
    val big = v["style"] != "collapsed"
    val head = if (big) 196f else 0f
    val f = frame(tr("App bar", "Верхняя панель"), 0f, 0f, sw, head + 64f)
    val back = v.obool("back")
    val na = v.oint("actions", 2).coerceIn(0, 3)
    val title = v["title"].orEmpty()
    val sub = v["subtitle"].orEmpty()
    if (big) {
        // The viewing area: the title in the middle of the upper part, out of the thumb's way
        val box = frame("Header", 24f, 0f, sw - 48f, head, f, layout = oCol(6f, align = LayoutAlign.CENTER, justify = LayoutAlign.CENTER))
        oText("Title", title, box, 34f, 600, c.text, width = sw - 48f, align = TextAlignment.CENTER)
        if (sub.isNotBlank()) oText("Subtitle", sub, box, 14f, 400, c.sub, width = sw - 48f, align = TextAlignment.CENTER)
    }
    if (back) {
        val b = oCell("Back", 16f, head + 10f, 44f, 44f, f, fill = c.float, radius = 22f, effects = floatFx)
        oIcon("KeyboardArrowDown", b, c.text, 28f)
        nodes[nodes.lastIndex] = nodes.last().copy(rotation = 90f)
    }
    if (na > 0) {
        val gw = na * 44f
        val g = frame("Actions", sw - 16f - gw, head + 10f, gw, 44f, f, fill = c.float, radius = 22f, effects = floatFx, layout = oRow())
        for (i in 1..na) { val a = oCell("Action", 0f, 0f, 44f, 44f, g, radius = 22f); oIcon(v["icon$i"], a, c.text, 24f) }
    }
    if (!big) {
        val x = if (back) 72f else 24f
        val tw = (sw - x - 28f - na * 44f).coerceAtLeast(40f)
        val box = frame("Header", x, 0f, tw, 64f, f, layout = oCol(1f, justify = LayoutAlign.CENTER))
        oText("Title", oFit(title, tw, 18f), box, 18f, 700, c.text, width = tw)
        if (sub.isNotBlank()) oText("Subtitle", oFit(sub, tw, 13f), box, 13f, 400, c.sub, width = tw)
    }
}

val OneBottomBar = oui(
    "oui-bottombar", t("One UI action bar", "Панель действий One UI"),
    listOf(
        TextProp("items", t("Actions (comma separated, up to 5)", "Действия (через запятую, до 5)")),
        IconProp("icon1", t("Icon 1", "Иконка 1")), IconProp("icon2", t("Icon 2", "Иконка 2")), IconProp("icon3", t("Icon 3", "Иконка 3")), IconProp("icon4", t("Icon 4", "Иконка 4")), IconProp("icon5", t("Icon 5", "Иконка 5")),
        NumberProp("width", t("Screen width", "Ширина экрана"), 280f, 1200f),
    ),
    mapOf("items" to "Share,Edit,Delete,More", "icon1" to "Share", "icon2" to "Edit", "icon3" to "DeleteOutline", "icon4" to "MoreVert", "icon5" to "Star", "width" to "412"),
    visibleIf = { p, v -> !p.key.startsWith("icon") || (p.key.last() - '0') <= v.olist("items").size }, accent = false,
) { v ->
    val c = v.oui()
    val sw = v.owide(412f, 260f)
    val items = v.olist("items").take(5).ifEmpty { listOf("Share") }
    val iw = min((sw - 40f) / items.size, 88f)
    val bw = iw * items.size + 8f
    val f = frame(tr("Action bar", "Панель действий"), 0f, 0f, sw, 60f)
    val bar = frame("Bar", (sw - bw) / 2f, 0f, bw, 60f, f, fill = c.float, radius = 30f, effects = floatFx)
    items.forEachIndexed { i, s ->
        val a = frame("Action", 4f + i * iw, 4f, iw, 52f, bar, radius = 26f, layout = oCol(2f, align = LayoutAlign.CENTER, justify = LayoutAlign.CENTER))
        oIcon(v["icon${i + 1}"], a, c.text, 24f)
        if (s.isNotEmpty()) oText("Label", oFit(s, iw - 6f, 12f), a, 12f, 600, c.text, width = iw - 4f, align = TextAlignment.CENTER)
    }
}

val OneSearch = oui(
    "oui-search", t("One UI search", "Поиск One UI"),
    listOf(
        ChoiceProp("style", t("Style", "Стиль"), listOf("float" to t("Floating, at the bottom", "Парящий, внизу"), "block" to t("On the page", "На странице"))),
        TextProp("value", t("Text", "Текст")), TextProp("placeholder", t("Placeholder", "Подсказка")), ToggleProp("mic", t("Voice input", "Голосовой ввод")), widthP(),
    ),
    mapOf("style" to "float", "value" to "", "placeholder" to "Search", "mic" to "true", "width" to "380"), accent = false,
) { v ->
    val c = v.oui()
    val w = v.owide(380f, 120f)
    val value = v["value"].orEmpty()
    val tail = value.isNotEmpty() || v.obool("mic")
    val fl = v["style"] != "block"
    val f = frame(tr("Search", "Поиск"), 0f, 0f, w, 52f, fill = if (fl) c.float else c.control, radius = 26f, effects = if (fl) floatFx else emptyList())
    val ic = oCell("Magnifier", 8f, 4f, 44f, 44f, f)
    oIcon("Search", ic, c.text, 22f)
    val tw = w - 56f - (if (tail) 52f else 20f)
    val box = oCell("Input", 54f, 0f, tw, 52f, f, justify = LayoutAlign.START)
    if (value.isEmpty()) oText("Placeholder", oFit(v["placeholder"].orEmpty(), tw, 17f), box, 17f, 400, c.sub, width = tw)
    else oText("Value", oTail(value, tw, 17f), box, 17f, 400, c.text, width = tw)
    if (tail) { val m = oCell(if (value.isNotEmpty()) "Clear" else "Mic", w - 50f, 4f, 44f, 44f, f, radius = 22f); oIcon(if (value.isNotEmpty()) "Close" else "Mic", m, c.text, 22f) }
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
    if (value.isEmpty()) oText("Placeholder", oFit(v["placeholder"].orEmpty(), tw, 18f), box, 18f, 400, c.hint, width = tw)
    else oText("Value", oTail(value, tw, 18f), box, 18f, 400, c.text, width = tw)
    if (clear) { val x = oCell("Clear", w - 36f, 4f, 32f, 32f, f, radius = 16f); oIcon("Close", x, c.sub, 20f) }
    rect("Line", 0f, 41f, w, if (focus || err) 2f else 1f, f, if (err) c.error else if (focus) c.accent else c.controlStrong, 1f)
    if (err) oText("Supporting", oFit(v["supporting"].orEmpty(), w, 13f), f, 13f, 400, c.error, width = w - 8f, x = 4f, y = 47f)
}

// ------------------------------------------------------------------ focus blocks

private data class OneRow(val icon: String, val color: Long)
private val rowLooks = listOf(
    OneRow("Wifi", 0xFF3E7BFAL), OneRow("Speaker", 0xFF8A5CF5L), OneRow("Notifications", 0xFFF2742AL), OneRow("WbSunny", 0xFF22B573L),
    OneRow("Image", 0xFFE8508AL), OneRow("Lock", 0xFF5B6BF0L), OneRow("BatteryFull", 0xFF14AFA4L), OneRow("Apps", 0xFF4B8DF8L),
)

val OneList = oui(
    "oui-list", t("One UI list", "Список One UI"),
    listOf(
        TextProp("items", t("Rows (comma separated)", "Строки (через запятую)")), TextProp("details", t("Second lines (comma separated)", "Вторые строки (через запятую)")),
        ChoiceProp("accessory", t("Control", "Элемент"), listOf("none" to t("None", "Нет"), "switch" to t("Switch", "Переключатель"), "radio" to t("Pick one", "Выбор одного"), "check" to t("Pick several", "Выбор нескольких"))),
        TextProp("on", t("On (1 = yes)", "Включены (1 = да)")), NumberProp("selected", t("Selected row", "Выбранная строка"), 1f, 8f),
        ToggleProp("icons", t("Icons", "Иконки")), TextProp("header", t("Header", "Заголовок")), NumberProp("width", t("Screen width", "Ширина экрана"), 260f, 1200f),
    ),
    mapOf("items" to "Connections,Sounds and vibration,Notifications,Display", "details" to "Wi-Fi • Bluetooth,Sound mode • Ringtone,Status bar • Do not disturb,Brightness • Dark mode",
        "accessory" to "none", "on" to "1,0,1,0,0,0,0,0", "selected" to "1", "icons" to "true", "header" to "", "width" to "412"),
    visibleIf = { p, v -> when (p.key) { "on" -> v["accessory"] == "switch" || v["accessory"] == "check"; "selected" -> v["accessory"] == "radio"; else -> true } },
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
    val root = frame(tr("List", "Список"), 0f, 0f, sw, 10f, layout = oCol(0f, 10f, 0f, hugH = true))
    if (v["header"].orEmpty().isNotBlank()) {
        val hc = oCell("Header", 0f, 0f, w, 38f, root, justify = LayoutAlign.START, padH = 24f)
        oText("Label", v["header"].orEmpty(), hc, 13f, 700, c.heading, width = w - 48f)
    }
    val block = frame("Section", 0f, 0f, w, 10f, root, fill = c.card, radius = 26f, clip = true, layout = oCol(hugH = true))
    items.forEachIndexed { i, s ->
        val d = details.getOrNull(i).orEmpty()
        val h = if (d.isNotEmpty()) 70f else 56f
        val row = frame("Row", 0f, 0f, w, h, block, layout = oRow(16f, 24f))
        if (icons) {
            val look = rowLooks[i % rowLooks.size]
            val ic = oCell("Icon", 0f, 0f, 32f, 32f, row, fill = look.color, radius = 11f)
            oIcon(look.icon, ic, c.white, 19f, filled = true)
        }
        if (acc == "radio") oRadio(row, i == sel, c)
        if (acc == "check") oCheck(row, on.getOrElse(i) { false }, c)
        val tw = w - 48f - (if (icons) 48f else if (lead) 36f else 0f) - (if (acc == "switch") 62f else 0f)
        val texts = frame("Texts", 0f, 0f, tw, h, row, layout = oCol(2f, justify = LayoutAlign.CENTER))
        oText("Title", oFit(s, tw, 17f), texts, 17f, if (acc == "radio" && i == sel) 700 else 400, if (acc == "radio" && i == sel) c.accent else c.text, width = tw)
        if (d.isNotEmpty()) oText("Detail", oFit(d, tw, 14f), texts, 14f, 400, if (acc == "switch" && on.getOrElse(i) { false }) c.accent else c.sub, width = tw)
        if (acc == "switch") oSwitch(0f, 0f, row, on.getOrElse(i) { false }, c)
        if (i < items.lastIndex) {
            val sx = if (icons) 72f else if (lead) 60f else 24f
            absolute(rect("Separator", sx, h - 1f, w - sx - 24f, 1f, row, c.divider))
        }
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
    val f = frame(tr("Main switch", "Главный переключатель"), 0f, 0f, w, 64f, fill = if (on) (if (c.dark) 0xFF1D3A63L else 0xFFDCEBFFL) else c.card, radius = 26f, layout = oRow(12f, 24f))
    oText("Label", if (on) v["label"].orEmpty() else v["title"].orEmpty(), f, 18f, 700, if (on) c.accent else c.text, width = w - 48f - 58f)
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
    val f = frame(tr("Suggestion card", "Карточка-совет"), 0f, 0f, w, 10f, fill = c.card, radius = 26f, layout = oCol(6f, 24f, 20f, hugH = true))
    oText("Title", v["title"].orEmpty(), f, 19f, 700, c.text, width = w - 48f - if (close) 36f else 0f)
    oText("Body", v["body"].orEmpty(), f, 14f, 400, c.sub, width = w - 48f)
    if (v["label"].orEmpty().isNotBlank()) {
        frame("Gap", 0f, 0f, 1f, 4f, f)
        val b = frame("Button", 0f, 0f, 10f, 36f, f, fill = c.control, radius = 18f, layout = oRow(0f, 18f).copy(hugW = true, hugH = false))
        oText("Label", v["label"].orEmpty(), b, 14f, 700, c.text)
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
    val f = frame(tr("Dropdown", "Выпадающий список"), 0f, 0f, w, if (open) 56f + items.size * 48f + 16f else 48f)
    val field = oCell("Field", 0f, 0f, w, 48f, f, fill = c.control, radius = 24f, justify = LayoutAlign.START, padH = 18f, gap = 4f)
    oText("Label", oFit(items[sel], w - 64f, 16f), field, 16f, 600, c.text, width = w - 36f - 28f)
    oIcon(if (open) "ExpandLess" else "ExpandMore", field, c.text, 24f)
    if (open) oneMenu(this, f, 56f, w, items, sel, c)
}

private fun oneMenu(b: B, parent: String?, y: Float, w: Float, items: List<String>, sel: Int, c: Oui): String = with(b) {
    val m = frame(if (parent == null) tr("Menu", "Меню") else "Menu", 0f, y, w, items.size * 48f + 16f, parent, fill = c.pop, radius = 26f, effects = popShadow, clip = false)
    items.forEachIndexed { i, s ->
        val it0 = oCell("Item", 6f, 8f + i * 48f, w - 12f, 48f, m, radius = 20f, justify = LayoutAlign.START, padH = 18f, gap = 8f)
        val tw = w - 12f - 36f - (if (sel >= 0) 30f else 0f)
        oText("Label", oFit(s, tw, 16f), it0, 16f, if (i == sel) 700 else 400, if (i == sel) c.accent else c.text, width = tw)
        if (i == sel) oIcon("Check", it0, c.accent, 22f)
    }
    m
}

val OneMenu = oui(
    "oui-menu", t("One UI popup menu", "Всплывающее меню One UI"),
    listOf(TextProp("items", t("Items (comma separated)", "Пункты (через запятую)")), NumberProp("selected", t("Checked (0 = none)", "Отмечен (0 = нет)"), 0f, 8f), widthP(140f)),
    mapOf("items" to "Edit,Select,Sort by,Settings", "selected" to "0", "width" to "220"),
) { v -> oneMenu(this, null, 0f, v.owide(220f, 120f), v.olist("items").filter { it.isNotEmpty() }.take(8).ifEmpty { listOf("Item") }, v.oint("selected", 0) - 1, v.oui()) }

// ------------------------------------------------------------------ dialogs and sheets

val OneDialog = oui(
    "oui-dialog", t("One UI dialog", "Диалог One UI"),
    listOf(
        TextProp("title", t("Title", "Заголовок")), TextProp("body", t("Text", "Текст")), TextProp("items", t("Buttons (comma separated, up to 3)", "Кнопки (через запятую, до 3)")),
        ChoiceProp("style", t("Buttons", "Кнопки"), listOf("text" to t("Text", "Текстом"), "pill" to t("Pills", "Капсулами"))),
        ToggleProp("danger", t("The last button is destructive", "Последняя кнопка удаляет")), widthP(240f),
    ),
    mapOf("title" to "Delete 3 pictures?", "body" to "They'll stay in the Recycle bin for 30 days.", "items" to "Cancel,Delete", "style" to "text", "danger" to "true", "width" to "388"),
) { v ->
    val c = v.oui()
    val w = v.owide(388f, 220f)
    val btns = v.olist("items").filter { it.isNotEmpty() }.take(3).ifEmpty { listOf("OK") }
    val pill = v["style"] == "pill"
    val f = frame(tr("Dialog", "Диалог"), 0f, 0f, w, 10f, fill = c.pop, radius = 28f, effects = popShadow, layout = oCol(14f, 24f, 0f, hugH = true))
    frame("Top", 0f, 0f, 1f, 10f, f)
    if (v["title"].orEmpty().isNotBlank()) oText("Title", v["title"].orEmpty(), f, 20f, 700, c.text, width = w - 48f)
    if (v["body"].orEmpty().isNotBlank()) { oText("Body", v["body"].orEmpty(), f, 16f, 400, c.text, width = w - 48f); nodes[nodes.lastIndex] = nodes.last().copy(lineHeight = 24f) }
    // The buttons share the width at the thumb, parted by hairlines; or grey pills
    val row = frame("Buttons", 0f, 0f, w - 48f, if (pill) 64f else 58f, f, layout = null)
    val gap = if (pill) 8f else 0f
    val bw = (w - 48f - gap * (btns.size - 1)) / btns.size
    btns.forEachIndexed { i, s ->
        val last = i == btns.lastIndex
        val b = oCell("Button", i * (bw + gap), if (pill) 0f else 2f, bw, 44f, row, fill = if (pill) c.control else null, radius = 22f)
        oText("Label", oFit(s, bw - 12f, 16f), b, 16f, if (pill) 700 else 600, if (last && v.obool("danger")) c.error else if (pill && !last) c.text else if (v["accent"] == "mono") c.text else c.button, width = bw - 8f, align = TextAlignment.CENTER)
        if (!pill && !last) rect("Hairline", (i + 1) * bw - 0.5f, 15f, 1f, 18f, row, c.divider)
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
    val w = sw - 16f
    val items = v.olist("items").filter { it.isNotEmpty() }.take(8)
    val f = frame(tr("Bottom sheet", "Нижняя панель"), 0f, 0f, w, 10f, fill = c.pop, radius = 28f, effects = popShadow, layout = oCol(12f, 20f, 12f, align = LayoutAlign.CENTER, hugH = true))
    rect("Handle", 0f, 0f, 36f, 4f, f, c.controlStrong, 2f)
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
            oText("Label", oFit(s, cw - 4f, 13f), cell, 13f, 500, c.text, width = cw - 2f, align = TextAlignment.CENTER)
        }
    }
    if (v["label"].orEmpty().isNotBlank()) {
        val b = oCell("Button", 0f, 0f, w - 40f, 48f, f, fill = c.control, radius = 24f)
        oText("Label", v["label"].orEmpty(), b, 16f, 700, c.text)
    }
}

val OneToast = oui(
    "oui-toast", t("One UI toast", "Тост One UI"),
    listOf(TextProp("message", t("Text", "Текст")), TextProp("action", t("Action (makes it a snackbar)", "Действие (станет снекбаром)")), widthP(200f)),
    mapOf("message" to "Copied to clipboard", "action" to "", "width" to "388"), visibleIf = { p, v -> p.key != "width" || v["action"].orEmpty().isNotBlank() },
) { v ->
    val c = v.oui()
    val act = v["action"].orEmpty()
    if (act.isBlank()) {
        val f = frame(tr("Toast", "Тост"), 0f, 0f, 10f, 44f, fill = 0xE63A3A3AL, radius = 22f, effects = floatShadow, layout = oRow(8f, 20f).copy(hugW = true, hugH = false))
        oText("Message", v["message"].orEmpty(), f, 16f, 400, c.white)
    } else {
        val w = v.owide(388f, 180f)
        val f = frame(tr("Snackbar", "Снекбар"), 0f, 0f, w, 56f, fill = c.pop, radius = 28f, effects = popShadow)
        val aw = min(w * 0.4f, act.length * 9f + 32f)
        val m = oCell("Text", 22f, 0f, w - aw - 34f, 56f, f, justify = LayoutAlign.START)
        oText("Message", oFit(v["message"].orEmpty(), w - aw - 34f, 15f), m, 15f, 400, c.text, width = w - aw - 34f)
        val b = oCell("Button", w - aw - 8f, 10f, aw, 36f, f, radius = 18f)
        oText("Label", oFit(act, aw - 8f, 15f), b, 15f, 700, c.accent)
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

val OneQuickPanel = oui(
    "oui-quick", t("One UI quick buttons", "Быстрые кнопки One UI"),
    listOf(TextProp("items", t("Buttons (comma separated, up to 12)", "Кнопки (через запятую, до 12)")), TextProp("on", t("On (1 = yes)", "Включены (1 = да)")), NumberProp("columns", t("Columns", "Колонок"), 3f, 6f), widthP(200f)),
    mapOf("items" to "Wi-Fi,Sound,Bluetooth,Auto rotate,Flight mode,Torch,Mobile data,Power saving", "on" to "1,1,0,1,0,0,1,0", "columns" to "4", "width" to "392"),
) { v ->
    val c = v.oui()
    val w = v.owide(392f, 180f)
    val items = v.olist("items").take(12).ifEmpty { listOf("Wi-Fi") }
    val cols = v.oint("columns", 4).coerceIn(3, 6)
    val on = v.obits("on")
    val icons = listOf("Wifi", "Speaker", "Bluetooth", "Autorenew", "Flight", "FlashOn", "SwapVert", "BatteryChargingFull", "MyLocation", "Cast", "Lock", "Alarm")
    val cw = (w - 24f) / cols
    val f = frame(tr("Quick buttons", "Быстрые кнопки"), 0f, 0f, w, ((items.size + cols - 1) / cols) * 96f + 24f, fill = c.card, radius = 32f)
    items.forEachIndexed { i, s ->
        val o = on.getOrElse(i) { false }
        val tile = frame("Tile", 12f + (i % cols) * cw, 12f + (i / cols) * 96f, cw, 96f, f, layout = oCol(8f, padV = 8f, align = LayoutAlign.CENTER))
        val b = oCell("Toggle", 0f, 0f, 52f, 52f, tile, fill = if (o) c.accent else c.control, radius = 26f)
        oIcon(icons[i % icons.size], b, if (o) c.onAccent else c.text, 24f, filled = o)
        if (s.isNotEmpty()) oText("Label", oFit(s, cw - 2f, 12f), tile, 12f, 500, c.text, width = cw - 2f, align = TextAlignment.CENTER)
    }
}

val OneNotification = oui(
    "oui-notification", t("One UI notification", "Уведомление One UI"),
    listOf(
        TextProp("app", t("App", "Приложение")), TextProp("title", t("Title", "Заголовок")), TextProp("message", t("Text", "Текст")), TextProp("time", t("Time", "Время")),
        IconProp("icon", t("Icon", "Иконка")), ToggleProp("expanded", t("Expanded", "Раскрыто")), TextProp("items", t("Buttons (comma separated)", "Кнопки (через запятую)")), widthP(220f),
    ),
    mapOf("app" to "Messages", "title" to "Anna", "message" to "See you at 7 by the river", "time" to "09:41", "icon" to "Sms", "expanded" to "true", "items" to "Reply,Mark as read", "width" to "392"),
) { v ->
    val c = v.oui()
    val w = v.owide(392f, 200f)
    val open = v.obool("expanded")
    val btns = v.olist("items").filter { it.isNotEmpty() }.take(3)
    val hasBtns = open && btns.isNotEmpty()
    val f = frame(tr("Notification", "Уведомление"), 0f, 0f, w, if (hasBtns) 124f else 80f, fill = c.card, radius = 28f, effects = floatShadow)
    val ic = oCell("App icon", 18f, 22f, 36f, 36f, f, fill = c.accent, radius = 13f)
    oIcon(v["icon"], ic, c.onAccent, 21f, filled = true)
    val tw = w - 68f - 56f - 18f
    val box = frame("Texts", 68f, 0f, tw, 80f, f, layout = oCol(2f, justify = LayoutAlign.CENTER))
    if (open && v["app"].orEmpty().isNotBlank()) oText("App", oFit(v["app"].orEmpty(), tw, 12f), box, 12f, 500, c.sub, width = tw)
    oText("Title", oFit(v["title"].orEmpty(), tw, 15f), box, 15f, 700, c.text, width = tw)
    oText("Message", oFit(v["message"].orEmpty(), tw, 14f), box, 14f, 400, c.text, width = tw)
    val tm = oCell("Time", w - 72f, 14f, 56f, 20f, f, justify = LayoutAlign.END)
    oText("Label", v["time"].orEmpty(), tm, 12f, 400, c.sub)
    val ex = oCell("Expand", w - 46f, 38f, 30f, 30f, f, fill = c.control, radius = 15f)
    oIcon(if (open) "ExpandLess" else "ExpandMore", ex, c.text, 20f)
    if (hasBtns) {
        val bw = (w - 36f - 8f * (btns.size - 1)) / btns.size
        btns.forEachIndexed { i, s -> val b = oCell("Button", 18f + i * (bw + 8f), 78f, bw, 34f, f, fill = c.control, radius = 17f); oText("Label", oFit(s, bw - 8f, 13f), b, 13f, 700, c.text) }
    }
}

val OnePlayer = oui(
    "oui-player", t("One UI media player", "Плеер One UI"),
    listOf(TextProp("title", t("Track", "Трек")), TextProp("subtitle", t("Artist (One UI 9 hides it)", "Исполнитель (в One UI 9 скрыт)")), ToggleProp("playing", t("Playing", "Играет")), NumberProp("value", t("Progress", "Прогресс"), 0f, 100f, "%"), widthP(240f)),
    mapOf("title" to "Night drive", "subtitle" to "", "playing" to "true", "value" to "35", "width" to "392"),
) { v ->
    // One UI 9: the title in the middle, a thick line to scrub, big round controls
    val c = Oui(true, v["accent"])
    val w = v.owide(392f, 220f)
    val f = frame(tr("Media player", "Плеер"), 0f, 0f, w, 176f, radius = 32f, clip = true)
    nodes[0] = nodes[0].copy(fills = listOf(Fill(type = FillType.LINEAR, angle = 30f, stops = listOf(GradientStop(0f, 0xFF2C3E66L), GradientStop(1f, 0xFF8A4F6BL)))))
    val art = oCell("Cover", 18f, 16f, 40f, 40f, f, fill = 0x33FFFFFFL, radius = 12f)
    oIcon("MusicNote", art, c.white, 22f, filled = true)
    val out = oCell("Output", w - 58f, 16f, 40f, 40f, f, fill = 0x26FFFFFFL, radius = 20f)
    oIcon("Speaker", out, c.white, 20f)
    val sub = v["subtitle"].orEmpty()
    val tw = w - 136f
    val box = frame("Texts", 68f, 16f, tw, 40f, f, layout = oCol(1f, align = LayoutAlign.CENTER, justify = LayoutAlign.CENTER))
    oText("Title", oFit(v["title"].orEmpty(), tw, 17f), box, 17f, 700, c.white, width = tw, align = TextAlignment.CENTER)
    if (sub.isNotBlank()) oText("Artist", oFit(sub, tw, 13f), box, 13f, 400, 0xB3FFFFFFL, width = tw, align = TextAlignment.CENTER)
    val k = v.onum("value", 35f).coerceIn(0f, 100f) / 100f
    rect("Track", 22f, 76f, w - 44f, 8f, f, 0x40FFFFFFL, 4f)
    rect("Fill", 22f, 76f, max(8f, (w - 44f) * k), 8f, f, c.white, 4f)
    listOf("Skip back" to "SkipPrevious", "Play" to (if (v.obool("playing")) "Pause" else "PlayArrow"), "Skip forward" to "SkipNext").forEachIndexed { i, (n, icn) ->
        val big = i == 1
        val d = if (big) 56f else 48f
        val b = oCell(n, w / 2f + (i - 1) * 76f - d / 2f, 130f - d / 2f, d, d, f, fill = if (big) c.white else 0x26FFFFFFL, radius = d / 2f)
        oIcon(icn, b, if (big) 0xFF2B2B33L else c.white, if (big) 28f else 24f, filled = true)
    }
}

val OneNowBar = oui(
    "oui-nowbar", t("One UI Now Bar", "Now Bar One UI"), listOf(IconProp("icon", t("Icon", "Иконка")), TextProp("title", t("Title", "Заголовок")), TextProp("subtitle", t("Second line", "Вторая строка")), widthP(160f)),
    mapOf("icon" to "Timer", "title" to "12:48", "subtitle" to "Timer", "width" to "260"),
) { v ->
    val c = Oui(true, v["accent"])
    val w = v.owide(260f, 140f)
    val f = frame("Now Bar", 0f, 0f, w, 60f, fill = 0xF2151518L, radius = 30f, effects = floatShadow)
    val ic = oCell("Icon", 8f, 8f, 44f, 44f, f, fill = c.accent, radius = 22f)
    oIcon(v["icon"], ic, c.onAccent, 24f, filled = true)
    val tw = w - 84f
    val box = frame("Texts", 64f, 0f, tw, 60f, f, layout = oCol(1f, justify = LayoutAlign.CENTER))
    oText("Title", oFit(v["title"].orEmpty(), tw, 17f), box, 17f, 700, c.white, width = tw)
    if (v["subtitle"].orEmpty().isNotBlank()) oText("Subtitle", oFit(v["subtitle"].orEmpty(), tw, 13f), box, 13f, 400, 0xB3FFFFFFL, width = tw)
}

val OnePages = oui(
    "oui-pages", t("One UI page dots", "Точки страниц One UI"), listOf(NumberProp("count", t("Pages", "Страниц"), 2f, 10f), NumberProp("selected", t("Current", "Текущая"), 1f, 10f)), mapOf("count" to "4", "selected" to "1"), accent = false,
) { v ->
    val c = v.oui()
    val n = v.oint("count", 4).coerceIn(2, 10)
    val sel = (v.oint("selected", 1) - 1).coerceIn(0, n - 1)
    val f = frame(tr("Page dots", "Точки страниц"), 0f, 0f, n * 16f + 8f, 24f)
    for (i in 0 until n) { val d = if (i == sel) 8f else 6f; dot("Page", 12f + i * 16f - d / 2f, 12f - d / 2f, d, f, if (i == sel) c.text else c.controlStrong) }
}

private fun B.oneStatus(parent: String?, w: Float, c: Oui, time: String): String {
    val s = frame(tr("Status bar", "Статус-бар"), 0f, 0f, w, 36f, parent)
    val t0 = oCell("Clock", 24f, 0f, 70f, 36f, s, justify = LayoutAlign.START)
    oText("Time", time, t0, 14f, 700, c.text)
    val r = frame("Indicators", w - 104f, 0f, 80f, 36f, s, layout = oRow(4f, 0f, LayoutAlign.END))
    oIcon("Wifi", r, c.text, 16f, filled = true)
    oText("Percent", "82%", r, 13f, 600, c.text)
    oIcon("BatteryFull", r, c.text, 16f, filled = true)
    return s
}

val OneStatusBar = oui(
    "oui-status-bar", t("One UI status bar", "Статус-бар One UI"), listOf(TextProp("time", t("Time", "Время")), NumberProp("width", t("Screen width", "Ширина экрана"), 200f, 1200f)), mapOf("time" to "9:41", "width" to "412"), accent = false,
) { v -> oneStatus(null, v.owide(412f, 200f), v.oui(), v["time"].orEmpty()) }

val OneNavButtons = oui(
    "oui-navigation", t("One UI navigation bar", "Навигация One UI"),
    listOf(ChoiceProp("style", t("Style", "Стиль"), listOf("gesture" to t("Gestures", "Жесты"), "buttons" to t("Buttons", "Кнопки"))), NumberProp("width", t("Screen width", "Ширина экрана"), 200f, 1200f)),
    mapOf("style" to "gesture", "width" to "412"), accent = false,
) { v ->
    val c = v.oui()
    val w = v.owide(412f, 160f)
    val btn = v["style"] == "buttons"
    val f = frame(tr("Navigation bar", "Навигация"), 0f, 0f, w, if (btn) 48f else 24f)
    if (!btn) rect("Gesture line", w / 2f - 54f, 11f, 108f, 3f, f, c.sub, 1.5f)
    else listOf("Recents", "Home", "Back").forEachIndexed { i, n ->
        val b = oCell(n, w * (i + 0.5f) / 3f - 36f, 0f, 72f, 48f, f, radius = 24f)
        when (i) {
            0 -> { val g = frame("Lines", 0f, 0f, 14f, 15f, b); for (k in 0..2) rect("Line", k * 6f, 0f, 2f, 15f, g, c.text, 1f) }
            1 -> frame("Square", 0f, 0f, 16f, 16f, b, radius = 5f, stroke = StrokeStyle(c.text, 2f, align = 1))
            else -> { oIcon("KeyboardArrowDown", b, c.text, 28f); nodes[nodes.lastIndex] = nodes.last().copy(rotation = 90f) }
        }
    }
}

// ------------------------------------------------------------------ catalogue

val OneUiParams: List<ParamComponent> = listOf(
    OneButton, OneIconButton, OneSwitch, OneCheckbox, OneSlider, OneProgress, OneStepper, OneChips,
    OneTabBar, OneSubTabs, OneAppBar, OneBottomBar, OneSearch, OneTextField, OneList, OneMasterSwitch, OneTipCard, OneSpinner, OneMenu,
    OneDialog, OneSheet, OneToast, OneCalendar, OneTimePicker, OneQuickPanel, OneNotification, OnePlayer, OneNowBar, OnePages, OneStatusBar, OneNavButtons,
)

private fun o(key: String, cat: LibCategory, en: String, ru: String, nEn: String, nRu: String, comp: ParamComponent, preset: Map<String, String> = emptyMap()): LibItem {
    lateinit var self: LibItem
    self = LibItem(key, cat, { tr(en, ru) }, { tr(nEn, nRu) }, { p -> comp.build(p, self.startProps()) }, comp, preset)
    return self
}

val OneUiLibrary: List<LibItem> by lazy {
    listOf(
        o("oui-btn", LibCategory.ONE_CONTROLS, "Button", "Кнопка", "Main action", "Главное действие", OneButton),
        o("oui-btn-large", LibCategory.ONE_CONTROLS, "Large button", "Большая кнопка", "At the bottom of a page", "Внизу страницы", OneButton, mapOf("size" to "large", "label" to "Continue")),
        o("oui-btn-gray", LibCategory.ONE_CONTROLS, "Grey button", "Серая кнопка", "Medium emphasis", "Средний акцент", OneButton, mapOf("style" to "gray", "label" to "Edit")),
        o("oui-btn-flat", LibCategory.ONE_CONTROLS, "Flat button", "Плоская кнопка", "Low emphasis", "Низкий акцент", OneButton, mapOf("style" to "flat", "label" to "Learn more")),
        o("oui-icon-btn", LibCategory.ONE_CONTROLS, "Floating icon button", "Парящая кнопка", "Round, over content", "Круглая, над контентом", OneIconButton),
        o("oui-fab", LibCategory.ONE_CONTROLS, "Floating action button", "Кнопка действия", "Creates something new", "Создаёт новое", OneIconButton, mapOf("style" to "filled", "size" to "large", "icon" to "Add")),
        o("oui-switch", LibCategory.ONE_CONTROLS, "Switch", "Переключатель", "Tap or drag", "Нажмите или тяните", OneSwitch),
        o("oui-checkbox", LibCategory.ONE_CONTROLS, "Checkbox", "Флажок", "Round, with a label", "Круглый, с подписью", OneCheckbox),
        o("oui-slider", LibCategory.ONE_CONTROLS, "Slider", "Слайдер", "In settings", "В настройках", OneSlider),
        o("oui-slider-level", LibCategory.ONE_CONTROLS, "Step slider", "Слайдер с шагами", "Snaps to steps", "Прилипает к шагам", OneSlider, mapOf("style" to "level", "value" to "40")),
        o("oui-slider-thick", LibCategory.ONE_CONTROLS, "Brightness slider", "Слайдер яркости", "Quick panel", "Быстрая панель", OneSlider, mapOf("style" to "thick", "value" to "60")),
        o("oui-progress", LibCategory.ONE_CONTROLS, "Progress bar", "Полоса прогресса", "How far along", "Сколько сделано", OneProgress),
        o("oui-progress-circle", LibCategory.ONE_CONTROLS, "Progress circle", "Круг прогресса", "How far along", "Сколько сделано", OneProgress, mapOf("type" to "circle")),
        o("oui-spinner", LibCategory.ONE_CONTROLS, "Loading", "Загрузка", "Spins in Play mode", "Крутится в режиме запуска", OneProgress, mapOf("type" to "spinner")),
        o("oui-stepper", LibCategory.ONE_CONTROLS, "Stepper", "Степпер", "Minus and plus", "Минус и плюс", OneStepper),
        o("oui-chips", LibCategory.ONE_CONTROLS, "Chips", "Чипы", "Filters", "Фильтры", OneChips),
        o("oui-dropdown", LibCategory.ONE_CONTROLS, "Dropdown", "Выпадающий список", "Opens in Play mode", "Раскрывается в запуске", OneSpinner),
        o("oui-pages", LibCategory.ONE_CONTROLS, "Page dots", "Точки страниц", "Which page you're on", "Какая страница открыта", OnePages),
        o("oui-tabbar", LibCategory.ONE_BARS, "Floating tab bar", "Парящая панель вкладок", "Pill with a button beside", "Капсула с кнопкой рядом", OneTabBar),
        o("oui-tabbar-text", LibCategory.ONE_BARS, "Text tab bar", "Панель вкладок с текстом", "Labels only", "Только подписи", OneTabBar, mapOf("content" to "text", "search" to "false")),
        o("oui-subtabs", LibCategory.ONE_BARS, "Sub tabs", "Вкладки в блоке", "Switch inside a page", "Переключают часть страницы", OneSubTabs),
        o("oui-appbar", LibCategory.ONE_BARS, "Expanded app bar", "Развёрнутая панель", "Big title up high", "Крупный заголовок вверху", OneAppBar),
        o("oui-appbar-small", LibCategory.ONE_BARS, "Collapsed app bar", "Свёрнутая панель", "Title in the bar", "Заголовок в строке", OneAppBar, mapOf("style" to "collapsed", "back" to "true", "title" to "Connections")),
        o("oui-bottombar", LibCategory.ONE_BARS, "Action bar", "Панель действий", "For selected items", "Для выбранных объектов", OneBottomBar),
        o("oui-search", LibCategory.ONE_BARS, "Floating search", "Парящий поиск", "Type in Play mode", "Ввод в режиме запуска", OneSearch),
        o("oui-list", LibCategory.ONE_LISTS, "Settings list", "Список настроек", "Icons and second lines", "Иконки и вторые строки", OneList),
        o("oui-list-switch", LibCategory.ONE_LISTS, "List with switches", "Список с переключателями", "Tap a row", "Нажмите на строку", OneList, mapOf("accessory" to "switch", "icons" to "false", "items" to "Wi-Fi,Bluetooth,NFC", "details" to "Home,,")),
        o("oui-list-radio", LibCategory.ONE_LISTS, "Single choice", "Выбор одного", "Radio buttons", "Радиокнопки", OneList, mapOf("accessory" to "radio", "items" to "Light,Dark,Automatic", "details" to "")),
        o("oui-list-check", LibCategory.ONE_LISTS, "Multiple choice", "Выбор нескольких", "Checkboxes", "Флажки", OneList, mapOf("accessory" to "check", "items" to "Pictures,Videos,Documents", "details" to "")),
        o("oui-master", LibCategory.ONE_LISTS, "Main switch", "Главный переключатель", "Turns the whole page on", "Включает всю страницу", OneMasterSwitch),
        o("oui-tip", LibCategory.ONE_LISTS, "Suggestion card", "Карточка-совет", "Text and a button", "Текст и кнопка", OneTipCard),
        o("oui-textfield", LibCategory.ONE_LISTS, "Text field", "Поле ввода", "Type in Play mode", "Ввод в режиме запуска", OneTextField),
        o("oui-calendar", LibCategory.ONE_LISTS, "Calendar", "Календарь", "Pick a date", "Выбор даты", OneCalendar),
        o("oui-time", LibCategory.ONE_LISTS, "Time picker", "Выбор времени", "Spin the wheels", "Крутите колёса", OneTimePicker),
        o("oui-dialog", LibCategory.ONE_POPUPS, "Dialog", "Диалог", "At the bottom, by the thumb", "Внизу, под пальцем", OneDialog),
        o("oui-sheet", LibCategory.ONE_POPUPS, "Bottom sheet", "Нижняя панель", "Swipe down to close", "Смахните вниз", OneSheet),
        o("oui-menu", LibCategory.ONE_POPUPS, "Popup menu", "Всплывающее меню", "More options", "Дополнительные действия", OneMenu),
        o("oui-toast", LibCategory.ONE_POPUPS, "Toast", "Тост", "Short message", "Короткое сообщение", OneToast),
        o("oui-snackbar", LibCategory.ONE_POPUPS, "Snackbar", "Снекбар", "Message with an action", "Сообщение с действием", OneToast, mapOf("message" to "Moved to Recycle bin", "action" to "Undo")),
        o("oui-quick", LibCategory.ONE_SYSTEM, "Quick buttons", "Быстрые кнопки", "Tap to turn on", "Нажмите, чтобы включить", OneQuickPanel),
        o("oui-notification", LibCategory.ONE_SYSTEM, "Notification", "Уведомление", "Expand or swipe away", "Раскройте или смахните", OneNotification),
        o("oui-player", LibCategory.ONE_SYSTEM, "Media player", "Плеер", "Play and pause", "Пуск и пауза", OnePlayer),
        o("oui-nowbar", LibCategory.ONE_SYSTEM, "Now Bar", "Now Bar", "What's going on now", "Что происходит сейчас", OneNowBar),
        o("oui-status-bar", LibCategory.ONE_SYSTEM, "Status bar", "Статус-бар", "Time, Wi-Fi, battery", "Время, Wi-Fi, батарея", OneStatusBar),
        o("oui-navigation", LibCategory.ONE_SYSTEM, "Navigation bar", "Навигация", "Gestures or buttons", "Жесты или кнопки", OneNavButtons),
        LibItem("oui-screen", LibCategory.ONE_SYSTEM, { tr("Galaxy screen", "Экран Galaxy") }, { tr("412 × 892 with system bars", "412 × 892 с системными панелями") }, { p ->
            B(p).apply {
                val c = Oui(false, null)
                val f = frame("Galaxy", 0f, 0f, 412f, 892f, fill = c.bg, clip = true)
                nodes[0] = nodes[0].copy(libProps = mapOf("kit" to "oneui"))
                oneStatus(f, 412f, c, "9:41")
                rect("Gesture line", 152f, 879f, 108f, 3f, f, c.sub, 1.5f)
                for (i in nodes.indices) if (nodes[i].name == "Gesture line") nodes[i] = nodes[i].copy(constraintH = 3, constraintV = 1)
            }.nodes
        }),
        oneScreen("oui-screen-settings", "Settings screen", "Экран настроек", "Built from the kit", "Собран из деталей", listOf(
            OnePart(OneAppBar, 0f, 36f, mapOf("actions" to "1")), OnePart(OneList, 0f, 300f),
            OnePart(OneList, 0f, 600f, mapOf("accessory" to "switch", "icons" to "false", "items" to "Dark mode,Battery protection", "details" to "", "on" to "0,1")),
            OnePart(OneSearch, 16f, 806f),
        )),
        oneScreen("oui-screen-panel", "Quick panel screen", "Экран быстрой панели", "One UI 9 layout", "Как в One UI 9", listOf(
            OnePart(OneQuickPanel, 10f, 52f), OnePart(OneSlider, 10f, 288f, mapOf("style" to "thick", "value" to "62", "width" to "392")),
            OnePart(OneSlider, 10f, 358f, mapOf("style" to "thick", "value" to "40", "icon" to "Speaker", "width" to "392")),
            OnePart(OnePlayer, 10f, 434f), OnePart(OneNotification, 10f, 626f), OnePart(OneNotification, 10f, 762f, mapOf("app" to "Clock", "title" to "Alarm at 7:00", "message" to "Every weekday", "icon" to "Alarm", "accent" to "purple", "expanded" to "false", "items" to "")),
        )),
        oneScreen("oui-screen-app", "App screen", "Экран приложения", "Tabs, cards and a floating bar", "Вкладки, карточки, парящая панель", listOf(
            OnePart(OneAppBar, 0f, 36f, mapOf("style" to "collapsed", "title" to "Reminder", "actions" to "2", "icon1" to "Search")),
            OnePart(OneSubTabs, 16f, 108f), OnePart(OneTipCard, 10f, 164f), OnePart(OneList, 0f, 342f, mapOf("accessory" to "check", "header" to "Today", "items" to "Buy flowers,Call mum,Water the plants", "details" to "18:00,,", "on" to "1,0,0")),
            OnePart(OneTabBar, 0f, 800f),
        )),
    )
}

private class OnePart(val comp: ParamComponent, val x: Float, val y: Float, val props: Map<String, String> = emptyMap())

/** A whole Galaxy screen made of the kit's live components: every part stays configurable and works in Play mode. */
private fun oneScreen(key: String, en: String, ru: String, nEn: String, nRu: String, parts: List<OnePart>) = LibItem(key, LibCategory.ONE_SYSTEM, { tr(en, ru) }, { tr(nEn, nRu) }, { p ->
    B(p).apply {
        val c = Oui(false, null)
        val f = frame(tr(en, ru), 0f, 0f, 412f, 892f, fill = c.bg, clip = true)
        nodes[0] = nodes[0].copy(libProps = mapOf("kit" to "oneui"))
        fun put(comp: ParamComponent, x: Float, y: Float, extra: Map<String, String>) {
            val words = app.maket.ui.I18n.language == app.maket.ui.AppLanguage.RU
            // Only what is read is translated: an icon called "Search" stays that icon
            val texts = comp.props.filterIsInstance<TextProp>().map { it.key }.toSet()
            val props = (comp.defaults + extra).mapValues { (k, t) -> if (words && k in texts) oneUiRu[t] ?: t else t }
            val built = comp.build(Offset(p.x + x, p.y + y), props)
            nodes += built.withParts(built.first { it.parentId == null }.id).map { if (it.parentId == null) it.copy(parentId = f, libKey = comp.id, libProps = props) else it }
        }
        put(OneStatusBar, 0f, 0f, emptyMap())
        parts.forEach { put(it.comp, it.x, it.y, it.props) }
        put(OneNavButtons, 0f, 868f, emptyMap())
    }.nodes
})

/** Russian for the kit's default texts (chosen when a component is placed). */
internal val oneUiRu: Map<String, String> = mapOf(
    "All,Unread,Family,Work" to "Все,Непрочитанные,Семья,Работа", "Home,Gallery,Favourites" to "Главная,Галерея,Избранное", "Day,Week,Month" to "День,Неделя,Месяц",
    "Settings" to "Настройки", "Share,Edit,Delete,More" to "Поделиться,Изменить,Удалить,Ещё", "Enter a name" to "Введите имя",
    "Connections,Sounds and vibration,Notifications,Display" to "Подключения,Звуки и вибрация,Уведомления,Дисплей",
    "Wi-Fi • Bluetooth,Sound mode • Ringtone,Status bar • Do not disturb,Brightness • Dark mode" to "Wi-Fi • Bluetooth,Режим звука • Рингтон,Строка состояния • Не беспокоить,Яркость • Тёмный режим",
    "Home,," to "Дом,,", "Light,Dark,Automatic" to "Светлая,Тёмная,Автоматически", "Pictures,Videos,Documents" to "Изображения,Видео,Документы", "On" to "Включено", "Off" to "Выключено",
    "Back up your photos" to "Сохраните свои фото", "Keep your pictures safe if you lose your phone." to "Снимки останутся с вами, даже если телефон потеряется.", "Turn on" to "Включить",
    "Date,Name,Size" to "Дата,Имя,Размер", "Edit,Select,Sort by,Settings" to "Изменить,Выбрать,Сортировка,Настройки",
    "Delete 3 pictures?" to "Удалить 3 изображения?", "They'll stay in the Recycle bin for 30 days." to "Они останутся в корзине на 30 дней.", "Cancel,Delete" to "Отмена,Удалить",
    "Quick Share,Messages,Email,Bluetooth" to "Quick Share,Сообщения,Почта,Bluetooth", "Copied to clipboard" to "Скопировано в буфер обмена", "Moved to Recycle bin" to "Перемещено в корзину", "Undo" to "Отменить",
    "Wi-Fi,Sound,Bluetooth,Auto rotate,Flight mode,Torch,Mobile data,Power saving" to "Wi-Fi,Звук,Bluetooth,Автоповорот,Авиарежим,Фонарик,Моб. данные,Экономия",
    "Dark mode,Battery protection" to "Тёмный режим,Защита батареи", "Clock" to "Часы", "Alarm at 7:00" to "Будильник на 7:00", "Every weekday" to "По будням", "Reminder" to "Напоминания", "Today" to "Сегодня",
    "Buy flowers,Call mum,Water the plants" to "Купить цветы,Позвонить маме,Полить растения", "Messages" to "Сообщения", "Anna" to "Анна", "Search" to "Поиск",
    "See you at 7 by the river" to "Увидимся в 7 у реки", "Reply,Mark as read" to "Ответить,Прочитано", "Night drive" to "Ночная дорога", "Timer" to "Таймер",
)
