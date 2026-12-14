package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import app.maket.model.Effect
import app.maket.model.EffectType
import app.maket.model.Fill
import app.maket.model.FontKind
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.StrokeStyle
import app.maket.model.TextAlignment
import app.maket.model.newId
import app.maket.ui.tr
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ================================================================================================
// iOS 26 components (Apple's iOS 26 UI kit, Liquid Glass). Sizes are iPhone 16 Pro points (402 × 874).
// Every interactive one is a configurable component, so Play mode can flip, slide and pick in it.
// ================================================================================================

/** iOS 26 system colours (light). */
object IOS {
    const val blue = 0xFF0088FFL
    const val green = 0xFF34C759L
    const val red = 0xFFFF383CL
    const val orange = 0xFFFF8D28L
    const val yellow = 0xFFFFCC00L
    const val pink = 0xFFFF2D55L
    const val purple = 0xFFCB30E0L
    const val indigo = 0xFF6155F5L
    const val teal = 0xFF00C3D0L
    const val gray = 0xFF8E8E93L
    const val gray3 = 0xFFC7C7CCL
    const val label = 0xFF000000L
    const val secondaryLabel = 0x993C3C43L
    const val tertiaryLabel = 0x4D3C3C43L
    const val separator = 0x4A3C3C43L
    const val fill = 0x33787880L
    const val fill2 = 0x29787880L
    const val fill3 = 0x1F767680L
    const val fill4 = 0x14747480L
    const val white = 0xFFFFFFFFL
    const val grouped = 0xFFF2F2F7L
    const val keyboard = 0xFFD8DAE0L
}

private val tints = listOf(
    "blue" to { tr("Blue", "Синий") }, "green" to { tr("Green", "Зелёный") }, "red" to { tr("Red", "Красный") },
    "orange" to { tr("Orange", "Оранжевый") }, "purple" to { tr("Purple", "Фиолетовый") }, "pink" to { tr("Pink", "Розовый") },
    "indigo" to { tr("Indigo", "Индиго") }, "black" to { tr("Black", "Чёрный") },
)

private fun tintOf(v: String?, d: Long = IOS.blue): Long = when (v) {
    "green" -> IOS.green; "red" -> IOS.red; "orange" -> IOS.orange; "purple" -> IOS.purple
    "pink" -> IOS.pink; "indigo" -> IOS.indigo; "black" -> IOS.label; "blue" -> IOS.blue
    else -> d
}

private fun withA(c: Long, a: Int): Long = (c and 0xFFFFFFL) or (a.toLong() shl 24)

/** Liquid Glass as iOS uses it on bars and buttons: soft shadow, light frost, the rim lit from the top left. */
fun iosGlass(clear: Boolean = false, depth: Float = 14f): List<Effect> = listOf(
    Effect(EffectType.DROP_SHADOW, color = 0x14000000L, y = 8f, blur = 32f),
    Effect(EffectType.GLASS, blur = if (clear) 1f else 6f, refraction = 70f, depth = depth, dispersion = 30f, light = 75f),
)

/** Colours of glass parts in light or dark appearance (glass over dark content goes dark, with white content). */
private class Look(val dark: Boolean) {
    val label = if (dark) IOS.white else IOS.label
    val secondary = if (dark) 0x99EBEBF5L else IOS.secondaryLabel
    val glass = if (dark) 0x661C1C1EL else GLASS_FILL
    val panel = if (dark) 0xB31C1C1EL else 0xBFFFFFFFL
    val selection = if (dark) 0x33FFFFFFL else IOS.fill3
    val dotOn = if (dark) 0xFFFFFFFFL else 0xE6000000L
    val dotOff = if (dark) 0x66FFFFFFL else 0x4D000000L
}

private val appearanceProp = ChoiceProp("appearance", { tr("Appearance", "Оформление") }, listOf("light" to { tr("Light", "Светлое") }, "dark" to { tr("Dark", "Тёмное") }))
private fun Map<String, String>.look() = Look(this["appearance"] == "dark")

/** The fill on top of glass: white, mostly see-through ("regular" is a bit milkier than "clear"). */
private const val GLASS_FILL = 0x8CFFFFFFL
private const val GLASS_FILL_CLEAR = 0x26FFFFFFL

/** SF Pro tracking (pt), halved for the stand-in sans. */
private fun tracking(size: Float): Float = 0.5f * when {
    size >= 34f -> 0.4f; size >= 28f -> 0.38f; size >= 22f -> -0.26f; size >= 20f -> -0.45f; size >= 17f -> -0.43f
    size >= 16f -> -0.31f; size >= 15f -> -0.23f; size >= 13f -> -0.08f; else -> 0f
}

/** A text in the iOS type scale (system sans). */
internal fun B.itext(
    name: String, x: Float, y: Float, text: String, parent: String?, size: Float = 17f, weight: Int = 400,
    color: Long = IOS.label, width: Float? = null, align: TextAlignment = TextAlignment.LEFT,
): String = node(Node(
    newId(), NodeType.TEXT, name, null, 0f, 0f, width ?: 10f, size * 1.2f,
    text = text, fontSize = size, fontWeight = weight, font = FontKind.SANS, fills = listOf(Fill(color)),
    autoWidth = width == null, textAlign = align, letterSpacing = tracking(size),
), x, y, parent)

// ------------------------------------------------------------------ SF-style glyphs (drawn here, not SF Symbols)

val IosGlyphs = listOf(
    "chevron.left", "chevron.right", "chevron.down", "chevron.up", "plus", "minus", "xmark", "checkmark", "magnifyingglass",
    "mic", "ellipsis", "house", "person", "gear", "heart", "star", "bell", "share", "trash", "info", "photo", "music",
    "paperplane", "calendar", "bookmark", "folder", "message", "clock", "compose", "play", "pause", "location",
    "wifi", "bluetooth", "antenna", "speaker", "moon", "hourglass", "chevron.updown",
)

private fun glyphTitle(k: String): () -> String = { k }

/** Draws an SF-style glyph in a [size] box at (x, y): one path, stroked (or filled for the solid ones). */
internal fun B.glyph(kind: String, x: Float, y: Float, parent: String?, color: Long, size: Float = 22f, weight: Float = 2f): String {
    val p = Path()
    var solid = false
    fun dot(cx: Float, cy: Float) { p.moveTo(cx, cy); p.lineTo(cx + 0.01f, cy) }
    fun circle(cx: Float, cy: Float, r: Float) { p.addOval(Rect(cx - r, cy - r, cx + r, cy + r)) }
    fun rr(l: Float, t: Float, r: Float, b: Float, rad: Float) {
        p.addRoundRect(androidx.compose.ui.geometry.RoundRect(l, t, r, b, rad, rad))
    }
    when (kind) {
        "chevron.left" -> { p.moveTo(15f, 5f); p.lineTo(8f, 12f); p.lineTo(15f, 19f) }
        "chevron.right" -> { p.moveTo(9f, 5f); p.lineTo(16f, 12f); p.lineTo(9f, 19f) }
        "chevron.down" -> { p.moveTo(5f, 9f); p.lineTo(12f, 16f); p.lineTo(19f, 9f) }
        "chevron.up" -> { p.moveTo(5f, 15f); p.lineTo(12f, 8f); p.lineTo(19f, 15f) }
        "plus" -> { p.moveTo(12f, 4.5f); p.lineTo(12f, 19.5f); p.moveTo(4.5f, 12f); p.lineTo(19.5f, 12f) }
        "minus" -> { p.moveTo(4.5f, 12f); p.lineTo(19.5f, 12f) }
        "xmark" -> { p.moveTo(6.5f, 6.5f); p.lineTo(17.5f, 17.5f); p.moveTo(17.5f, 6.5f); p.lineTo(6.5f, 17.5f) }
        "checkmark" -> { p.moveTo(4.5f, 12.5f); p.lineTo(9.5f, 17.5f); p.lineTo(19.5f, 6.5f) }
        "magnifyingglass" -> { circle(10.5f, 10.5f, 6.5f); p.moveTo(15.3f, 15.3f); p.lineTo(20f, 20f) }
        "mic" -> {
            rr(9f, 3f, 15f, 14.5f, 3f)
            p.moveTo(6f, 11f); p.cubicTo(6f, 18.5f, 18f, 18.5f, 18f, 11f)
            p.moveTo(12f, 17.2f); p.lineTo(12f, 21f)
        }
        "ellipsis" -> { dot(5.5f, 12f); dot(12f, 12f); dot(18.5f, 12f) }
        "house" -> {
            p.moveTo(3.5f, 11.5f); p.lineTo(12f, 4f); p.lineTo(20.5f, 11.5f)
            p.moveTo(6f, 9.5f); p.lineTo(6f, 20f); p.lineTo(18f, 20f); p.lineTo(18f, 9.5f)
            p.moveTo(10f, 20f); p.lineTo(10f, 14.5f); p.lineTo(14f, 14.5f); p.lineTo(14f, 20f)
        }
        "person" -> {
            circle(12f, 8f, 4f)
            p.moveTo(4.5f, 20.5f); p.cubicTo(5.3f, 16.3f, 8.3f, 14f, 12f, 14f); p.cubicTo(15.7f, 14f, 18.7f, 16.3f, 19.5f, 20.5f)
        }
        "gear" -> {
            // Eight rounded teeth around a ring, with the hub
            val n = 8
            for (i in 0 until n * 4) {
                val a = (i / (n * 4f)) * 2f * PI.toFloat() - PI.toFloat() / 2f
                val r = if ((i % 4) == 1 || (i % 4) == 2) 9.6f else 7.6f
                val px = 12f + r * cos(a); val py = 12f + r * sin(a)
                if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
            }
            p.close()
            circle(12f, 12f, 3f)
        }
        "heart" -> {
            p.moveTo(12f, 20f)
            p.cubicTo(5f, 15.5f, 3f, 12f, 3f, 8.8f); p.cubicTo(3f, 6f, 5.2f, 4f, 7.7f, 4f); p.cubicTo(9.6f, 4f, 11.1f, 5.1f, 12f, 6.7f)
            p.cubicTo(12.9f, 5.1f, 14.4f, 4f, 16.3f, 4f); p.cubicTo(18.8f, 4f, 21f, 6f, 21f, 8.8f); p.cubicTo(21f, 12f, 19f, 15.5f, 12f, 20f); p.close()
        }
        "star" -> {
            for (i in 0 until 10) {
                val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f
                val r = if (i % 2 == 0) 9f else 4f
                val px = 12f + r * cos(a); val py = 12.6f + r * sin(a)
                if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
            }
            p.close()
        }
        "bell" -> {
            p.moveTo(6f, 16.5f); p.lineTo(6f, 11f); p.cubicTo(6f, 7.5f, 8.7f, 4.5f, 12f, 4.5f); p.cubicTo(15.3f, 4.5f, 18f, 7.5f, 18f, 11f)
            p.lineTo(18f, 16.5f); p.lineTo(19.5f, 18f); p.lineTo(4.5f, 18f); p.close()
            p.moveTo(10f, 20.5f); p.lineTo(14f, 20.5f)
        }
        "share" -> {
            p.moveTo(12f, 3.5f); p.lineTo(12f, 14.5f); p.moveTo(8.5f, 7f); p.lineTo(12f, 3.5f); p.lineTo(15.5f, 7f)
            p.moveTo(8.5f, 10f); p.lineTo(6.5f, 10f); p.lineTo(6.5f, 20.5f); p.lineTo(17.5f, 20.5f); p.lineTo(17.5f, 10f); p.lineTo(15.5f, 10f)
        }
        "trash" -> {
            p.moveTo(4.5f, 6.5f); p.lineTo(19.5f, 6.5f); p.moveTo(9.5f, 6.5f); p.lineTo(9.5f, 4f); p.lineTo(14.5f, 4f); p.lineTo(14.5f, 6.5f)
            p.moveTo(6.5f, 6.5f); p.lineTo(7.5f, 20.5f); p.lineTo(16.5f, 20.5f); p.lineTo(17.5f, 6.5f)
        }
        "info" -> { circle(12f, 12f, 9f); p.moveTo(12f, 11f); p.lineTo(12f, 16.5f); dot(12f, 7.6f) }
        "photo" -> {
            rr(3f, 5f, 21f, 19f, 3f)
            p.moveTo(3.5f, 16.5f); p.lineTo(9f, 11.5f); p.lineTo(13.5f, 15.5f); p.lineTo(16f, 13.5f); p.lineTo(20.5f, 17f)
            circle(16f, 9f, 1.3f)
        }
        "music" -> {
            p.moveTo(9f, 17.5f); p.lineTo(9f, 5.5f); p.lineTo(19f, 3.5f); p.lineTo(19f, 15.5f)
            circle(6.8f, 17.5f, 2.2f); circle(16.8f, 15.5f, 2.2f)
        }
        "paperplane" -> { p.moveTo(3.5f, 11f); p.lineTo(20.5f, 3.5f); p.lineTo(13f, 20.5f); p.lineTo(11f, 13f); p.close() }
        "calendar" -> { rr(3.5f, 5f, 20.5f, 20.5f, 3f); p.moveTo(3.5f, 9.5f); p.lineTo(20.5f, 9.5f); p.moveTo(8f, 3f); p.lineTo(8f, 6.5f); p.moveTo(16f, 3f); p.lineTo(16f, 6.5f) }
        "bookmark" -> { p.moveTo(7f, 3.5f); p.lineTo(17f, 3.5f); p.lineTo(17f, 20.5f); p.lineTo(12f, 16.5f); p.lineTo(7f, 20.5f); p.close() }
        "folder" -> { p.moveTo(3f, 6.5f); p.lineTo(9.5f, 6.5f); p.lineTo(11.5f, 8.5f); p.lineTo(21f, 8.5f); p.lineTo(21f, 19f); p.lineTo(3f, 19f); p.close() }
        "message" -> {
            p.moveTo(12f, 4f); p.cubicTo(17f, 4f, 21f, 7.2f, 21f, 11.2f); p.cubicTo(21f, 15.2f, 17f, 18.4f, 12f, 18.4f)
            p.cubicTo(10.8f, 18.4f, 9.7f, 18.2f, 8.6f, 17.9f); p.lineTo(4.5f, 20f); p.lineTo(5.6f, 16.3f)
            p.cubicTo(3.9f, 15f, 3f, 13.2f, 3f, 11.2f); p.cubicTo(3f, 7.2f, 7f, 4f, 12f, 4f); p.close()
        }
        "clock" -> { circle(12f, 12f, 9f); p.moveTo(12f, 6.5f); p.lineTo(12f, 12f); p.lineTo(15.5f, 14f) }
        "compose" -> {
            p.moveTo(11f, 4.5f); p.lineTo(6.5f, 4.5f); p.cubicTo(5f, 4.5f, 4.5f, 5f, 4.5f, 6.5f); p.lineTo(4.5f, 17.5f); p.cubicTo(4.5f, 19f, 5f, 19.5f, 6.5f, 19.5f)
            p.lineTo(17.5f, 19.5f); p.cubicTo(19f, 19.5f, 19.5f, 19f, 19.5f, 17.5f); p.lineTo(19.5f, 13f)
            p.moveTo(10f, 14f); p.lineTo(10.5f, 11f); p.lineTo(18f, 3.5f); p.lineTo(20.5f, 6f); p.lineTo(13f, 13.5f); p.close()
        }
        "play" -> { solid = true; p.moveTo(7f, 4.5f); p.lineTo(19.5f, 12f); p.lineTo(7f, 19.5f); p.close() }
        "pause" -> { solid = true; rr(6f, 4.5f, 10f, 19.5f, 1.2f); rr(14f, 4.5f, 18f, 19.5f, 1.2f) }
        "location" -> { p.moveTo(20f, 4f); p.lineTo(4f, 11f); p.lineTo(11.5f, 12.5f); p.lineTo(13f, 20f); p.close() }
        "chevron.updown" -> { p.moveTo(7.5f, 9.5f); p.lineTo(12f, 5f); p.lineTo(16.5f, 9.5f); p.moveTo(7.5f, 14.5f); p.lineTo(12f, 19f); p.lineTo(16.5f, 14.5f) }
        "wifi" -> {
            for (r in listOf(12f, 7.8f, 3.6f)) p.arcTo(Rect(12f - r, 18.5f - r, 12f + r, 18.5f + r), 225f, 90f, true)
            dot(12f, 18.5f)
        }
        "bluetooth" -> { p.moveTo(7f, 7.5f); p.lineTo(16.5f, 16.5f); p.lineTo(12f, 21f); p.lineTo(12f, 3f); p.lineTo(16.5f, 7.5f); p.lineTo(7f, 16.5f) }
        "antenna" -> {
            dot(12f, 9.5f); p.moveTo(12f, 12f); p.lineTo(12f, 20.5f)
            p.moveTo(8.6f, 5.8f); p.quadraticTo(6.2f, 9.5f, 8.6f, 13.2f); p.moveTo(15.4f, 5.8f); p.quadraticTo(17.8f, 9.5f, 15.4f, 13.2f)
            p.moveTo(5.6f, 3.2f); p.quadraticTo(1.6f, 9.5f, 5.6f, 15.8f); p.moveTo(18.4f, 3.2f); p.quadraticTo(22.4f, 9.5f, 18.4f, 15.8f)
        }
        "speaker" -> {
            p.moveTo(3.5f, 9.5f); p.lineTo(7.5f, 9.5f); p.lineTo(12.5f, 5f); p.lineTo(12.5f, 19f); p.lineTo(7.5f, 14.5f); p.lineTo(3.5f, 14.5f); p.close()
            p.moveTo(15.8f, 9.2f); p.quadraticTo(17.6f, 12f, 15.8f, 14.8f); p.moveTo(18.3f, 6.5f); p.quadraticTo(22.2f, 12f, 18.3f, 17.5f)
        }
        "moon" -> {
            p.moveTo(15.5f, 3.8f); p.cubicTo(10.5f, 4.5f, 7.5f, 9.5f, 9.2f, 14.2f); p.cubicTo(10.8f, 18.6f, 16.2f, 20.6f, 20.2f, 18f)
            p.cubicTo(14.5f, 21.8f, 6.5f, 19f, 4.6f, 12.4f); p.cubicTo(3.2f, 7.5f, 8.5f, 2.5f, 15.5f, 3.8f); p.close()
        }
        "hourglass" -> {
            p.moveTo(6.5f, 3.5f); p.lineTo(17.5f, 3.5f); p.moveTo(6.5f, 20.5f); p.lineTo(17.5f, 20.5f)
            p.moveTo(8f, 3.5f); p.cubicTo(8f, 8.5f, 12f, 9.5f, 12f, 12f); p.cubicTo(12f, 14.5f, 8f, 15.5f, 8f, 20.5f)
            p.moveTo(16f, 3.5f); p.cubicTo(16f, 8.5f, 12f, 9.5f, 12f, 12f); p.cubicTo(12f, 14.5f, 16f, 15.5f, 16f, 20.5f)
        }
        else -> { circle(12f, 12f, 8f) }
    }
    val k = size / 24f
    p.transform(Matrix().apply { scale(k, k) })
    val name = "Icon / $kind"
    return if (solid) path(name, x, y, parent, p, fill = color)
    else path(name, x, y, parent, p, stroke = StrokeStyle(color, weight * k * 1.05f, cap = 1, join = 1), closed = false)
}

// ------------------------------------------------------------------ helpers

private fun Map<String, String>.on(k: String) = this[k] == "true"
private fun Map<String, String>.num(k: String, d: Float) = this[k]?.toFloatOrNull() ?: d
private fun Map<String, String>.int(k: String, d: Int) = this[k]?.toFloatOrNull()?.roundToInt() ?: d
private fun t(en: String, ru: String): () -> String = { tr(en, ru) }
private fun Map<String, String>.list(k: String, d: String): List<String> = (this[k] ?: d).split(',').map { it.trim() }.filter { it.isNotEmpty() }

/** Every iOS component marks its root, so theming (Material roles) leaves its colours alone. */
private fun ios(id: String, title: () -> String, props: List<LibProp>, defaults: Map<String, String>, visibleIf: (LibProp, Map<String, String>) -> Boolean = { _, _ -> true }, build: B.(Map<String, String>) -> Unit) =
    ParamComponent(id, title, props, defaults, visibleIf) { v ->
        build(v)
        if (nodes.isNotEmpty()) nodes[0] = nodes[0].copy(libKey = id)
    }

private val glyphOptions = IosGlyphs.map { it to glyphTitle(it) }

/** The iOS 26 switch drawn at (x, y): 64 × 28 track, 38 × 24 capsule knob. */
internal fun B.iosSwitch(x: Float, y: Float, parent: String?, on: Boolean, tint: Long = IOS.green, name: String = "Toggle"): String {
    val f = frame(name, x, y, 64f, 28f, parent, fill = if (on) tint else IOS.fill2, radius = 14f)
    val knob = Node(
        newId(), NodeType.RECT, "Knob", null, 0f, 0f, 38f, 24f, cornerRadius = 12f, fills = listOf(Fill(IOS.white)),
        effects = listOf(Effect(EffectType.DROP_SHADOW, color = 0x26000000L, y = 3f, blur = 8f), Effect(EffectType.DROP_SHADOW, color = 0x0F000000L, y = 1f, blur = 1f)),
    )
    node(knob, if (on) 24f else 2f, 2f, f)
    return f
}

// ------------------------------------------------------------------ controls

val IosButton = ios(
    "ios-button", t("iOS button", "Кнопка iOS"),
    listOf(
        ChoiceProp("style", t("Style", "Стиль"), listOf(
            "glass" to t("Glass", "Стекло"), "prominent" to t("Prominent glass", "Яркое стекло"), "filled" to t("Filled", "Заливная"),
            "tinted" to t("Tinted", "Тонированная"), "gray" to t("Gray", "Серая"), "plain" to t("Plain", "Без фона"),
        )),
        ChoiceProp("size", t("Size", "Размер"), listOf("small" to t("Small", "Маленькая"), "medium" to t("Medium", "Средняя"), "large" to t("Large", "Большая"))),
        ToggleProp("iconOnly", t("Icon only (circle)", "Только иконка (круг)")),
        TextProp("label", t("Label", "Подпись")),
        ToggleProp("showIcon", t("Icon", "Иконка")),
        ChoiceProp("icon", t("Icon", "Иконка"), glyphOptions),
        ChoiceProp("tint", t("Tint", "Цвет"), tints),
        appearanceProp,
    ),
    mapOf("style" to "glass", "size" to "medium", "iconOnly" to "false", "label" to "Done", "showIcon" to "false", "icon" to "plus", "tint" to "blue", "appearance" to "light"),
    visibleIf = { p, v -> when (p.key) { "label", "showIcon" -> !v.on("iconOnly"); "icon" -> v.on("iconOnly") || v.on("showIcon"); else -> true } },
) { v ->
    val tint = tintOf(v["tint"])
    val (h, fs, ph) = when (v["size"]) { "small" -> Triple(28f, 15f, 10f); "large" -> Triple(50f, 17f, 20f); else -> Triple(36f, 17f, 14f) }
    val style = v["style"] ?: "glass"
    val iconOnly = v.on("iconOnly")
    // Glass circles are a touch bigger than capsules of the same size (like bar buttons)
    val hh = if (iconOnly && (style == "glass" || style == "prominent")) when (v["size"]) { "small" -> 36f; "large" -> 56f; else -> 44f } else h
    val (bg, fg, fx) = when (style) {
        "prominent" -> Triple(withA(tint, 0xE6), IOS.white, iosGlass(depth = 10f))
        "filled" -> Triple(tint, IOS.white, emptyList())
        "tinted" -> Triple(withA(tint, 0x26), tint, emptyList())
        "gray" -> Triple(IOS.fill3, tint, emptyList())
        "plain" -> Triple(null, tint, emptyList())
        else -> Triple(v.look().glass, if (v["tint"] == null || v["tint"] == "blue") v.look().label else tint, iosGlass(depth = 10f))
    }
    val weight = if (style == "prominent" || style == "filled") 600 else 500
    val ic = when (v["size"]) { "small" -> 16f; "large" -> 22f; else -> 19f }
    if (iconOnly) {
        val f = frame(tr("Button", "Кнопка"), 0f, 0f, hh, hh, fill = bg, radius = hh / 2f, effects = fx)
        val g = ic * (if (hh >= 44f) 1.15f else 1f)
        glyph(v["icon"] ?: "plus", (hh - g) / 2f, (hh - g) / 2f, f, fg, g)
    } else {
        val f = frame(tr("Button", "Кнопка"), 0f, 0f, 10f, h, fill = bg, radius = h / 2f, effects = fx,
            layout = app.maket.model.AutoLayout(direction = app.maket.model.LayoutDirection.HORIZONTAL, gap = 6f, paddingH = ph, paddingV = (h - fs * 1.2f) / 2f, align = app.maket.model.LayoutAlign.CENTER, hug = true))
        if (v.on("showIcon")) glyph(v["icon"] ?: "plus", 0f, 0f, f, fg, ic)
        itext("Label", 0f, 0f, v["label"].orEmpty().ifBlank { "Button" }, f, fs, weight, fg)
    }
}

val IosToggle = ios(
    "ios-toggle", t("iOS switch", "Переключатель iOS"),
    listOf(ToggleProp("on", t("On", "Включён")), ChoiceProp("tint", t("Tint", "Цвет"), listOf("green" to t("Green", "Зелёный")) + tints), ToggleProp("disabled", t("Disabled", "Недоступен"))),
    mapOf("on" to "true", "tint" to "green", "disabled" to "false"),
) { v ->
    iosSwitch(0f, 0f, null, v.on("on"), tintOf(v["tint"], IOS.green), tr("Switch", "Переключатель"))
    if (v.on("disabled")) nodes[0] = nodes[0].copy(opacity = 0.4f)
}

val IosSlider = ios(
    "ios-slider", t("iOS slider", "Слайдер iOS"),
    listOf(NumberProp("value", t("Value", "Значение"), 0f, 100f, "%"), NumberProp("width", t("Width", "Ширина"), 120f, 600f), ChoiceProp("tint", t("Tint", "Цвет"), tints)),
    mapOf("value" to "40", "width" to "300", "tint" to "blue"),
) { v ->
    val w = v.num("width", 300f)
    val value = v.num("value", 40f).coerceIn(0f, 100f) / 100f
    val f = frame(tr("Slider", "Слайдер"), 0f, 0f, w, 28f)
    rect("Track", 0f, 11f, w, 6f, f, IOS.fill, 3f)
    val kx = value * (w - 38f)
    rect("Fill", 0f, 11f, max(6f, kx + 19f), 6f, f, tintOf(v["tint"]), 3f)
    node(Node(
        newId(), NodeType.RECT, "Handle", null, 0f, 0f, 38f, 24f, cornerRadius = 12f, fills = listOf(Fill(IOS.white)),
        effects = listOf(Effect(EffectType.DROP_SHADOW, color = 0x26000000L, y = 3f, blur = 8f), Effect(EffectType.DROP_SHADOW, color = 0x0F000000L, y = 1f, blur = 1f)),
    ), kx, 2f, f)
}

val IosSegmented = ios(
    "ios-segmented", t("iOS segmented control", "Сегменты iOS"),
    listOf(TextProp("items", t("Segments (comma separated)", "Сегменты (через запятую)")), NumberProp("selected", t("Selected", "Выбран"), 1f, 6f), NumberProp("width", t("Width", "Ширина"), 120f, 600f)),
    mapOf("items" to "Day,Week,Month,Year", "selected" to "1", "width" to "360"),
) { v ->
    val items = v.list("items", "Day,Week,Month,Year").take(6).ifEmpty { listOf("One", "Two") }
    val n = items.size
    val w = v.num("width", 360f)
    val sel = (v.int("selected", 1) - 1).coerceIn(0, n - 1)
    val h = 36f
    val f = frame(tr("Segmented control", "Сегменты"), 0f, 0f, w, h, fill = IOS.fill3, radius = h / 2f)
    val sw = (w - 4f) / n
    node(Node(
        newId(), NodeType.RECT, "Selection", null, 0f, 0f, sw, h - 4f, cornerRadius = (h - 4f) / 2f, fills = listOf(Fill(IOS.white)),
        effects = listOf(Effect(EffectType.DROP_SHADOW, color = 0x1F000000L, y = 3f, blur = 8f), Effect(EffectType.DROP_SHADOW, color = 0x0A000000L, y = 1f, blur = 1f)),
    ), 2f + sel * sw, 2f, f)
    for (i in 0 until n - 1) if (i != sel && i + 1 != sel) rect("Divider", 2f + (i + 1) * sw - 0.5f, 9f, 1f, h - 18f, f, IOS.separator)
    items.forEachIndexed { i, s ->
        val seg = frame("Segment", 2f + i * sw, 2f, sw, h - 4f, f)
        itext("Label", 0f, (h - 4f - 15f * 1.2f) / 2f, s, seg, 15f, if (i == sel) 600 else 500, IOS.label, width = sw, align = TextAlignment.CENTER)
    }
}

val IosStepper = ios(
    "ios-stepper", t("iOS stepper", "Степпер iOS"),
    listOf(TextProp("label", t("Label", "Подпись")), NumberProp("value", t("Value", "Значение"), -999f, 999f), NumberProp("min", t("Minimum", "Минимум"), -999f, 999f), NumberProp("max", t("Maximum", "Максимум"), -999f, 999f)),
    mapOf("label" to "Guests", "value" to "2", "min" to "0", "max" to "10"),
) { v ->
    val value = v.int("value", 2)
    val lo = v.int("min", 0)
    val hi = v.int("max", 10)
    val label = v["label"].orEmpty()
    val lw = if (label.isBlank()) 0f else 170f
    val f = frame(tr("Stepper", "Степпер"), 0f, 0f, lw + 104f, 36f)
    if (label.isNotBlank()) itext("Value", 0f, 7f, "$label: $value", f, 17f, 400, IOS.label)
    val s = frame("Stepper", lw, 2f, 104f, 32f, f, fill = IOS.fill3, radius = 16f)
    val minus = frame("Minus", 0f, 0f, 52f, 32f, s)
    glyph("minus", 16f, 6f, minus, if (value <= lo) IOS.gray3 else IOS.label, 20f)
    rect("Divider", 51.5f, 8f, 1f, 16f, s, IOS.separator)
    val plus = frame("Plus", 52f, 0f, 52f, 32f, s)
    glyph("plus", 16f, 6f, plus, if (value >= hi) IOS.gray3 else IOS.label, 20f)
}

val IosPageControl = ios(
    "ios-page-control", t("iOS page control", "Точки страниц iOS"),
    listOf(NumberProp("count", t("Pages", "Страниц"), 2f, 10f), NumberProp("selected", t("Current", "Текущая"), 1f, 10f), ToggleProp("glass", t("Glass capsule", "Стеклянная капсула")), appearanceProp),
    mapOf("count" to "5", "selected" to "1", "glass" to "true", "appearance" to "light"),
) { v ->
    val n = v.int("count", 5).coerceIn(2, 10)
    val sel = (v.int("selected", 1) - 1).coerceIn(0, n - 1)
    val w = n * 8f + (n - 1) * 9f + 24f
    val lk = v.look()
    val f = frame(tr("Page control", "Точки страниц"), 0f, 0f, w, 26f, fill = if (v.on("glass")) lk.glass else null, radius = 13f, effects = if (v.on("glass")) iosGlass(clear = true, depth = 8f) else emptyList())
    for (i in 0 until n) dot("Page", 12f + i * 17f, 9f, 8f, f, if (i == sel) lk.dotOn else lk.dotOff)
}

val IosProgress = ios(
    "ios-progress", t("iOS progress bar", "Прогресс iOS"),
    listOf(NumberProp("value", t("Value", "Значение"), 0f, 100f, "%"), NumberProp("width", t("Width", "Ширина"), 80f, 600f), ChoiceProp("tint", t("Tint", "Цвет"), tints)),
    mapOf("value" to "60", "width" to "300", "tint" to "blue"),
) { v ->
    val w = v.num("width", 300f)
    val f = frame(tr("Progress", "Прогресс"), 0f, 0f, w, 6f, fill = IOS.fill, radius = 3f, clip = true)
    rect("Progress", 0f, 0f, max(6f, w * v.num("value", 60f).coerceIn(0f, 100f) / 100f), 6f, f, tintOf(v["tint"]), 3f)
}

val IosActivity = ios(
    "ios-activity", t("iOS activity indicator", "Индикатор активности iOS"),
    listOf(ChoiceProp("size", t("Size", "Размер"), listOf("medium" to t("Medium", "Средний"), "large" to t("Large", "Большой")))),
    mapOf("size" to "medium"),
) { v ->
    val d = if (v["size"] == "large") 36f else 20f
    val f = frame(tr("Activity indicator", "Индикатор активности"), 0f, 0f, d, d)
    val step = v["_step"]?.toIntOrNull() ?: 0
    val len = d * 0.27f
    val wid = d * 0.09f
    for (i in 0 until 8) {
        val a = i * 45f
        val k = ((step - i) % 8 + 8) % 8
        val alpha = (0xFF - k * 0x1A).coerceAtLeast(0x40)
        node(Node(
            newId(), NodeType.RECT, "Spoke", null, 0f, 0f, wid, len, rotation = a, cornerRadius = wid / 2f, fills = listOf(Fill(withA(0xFF8E8E93L, alpha))),
        ), d / 2f - wid / 2f + sin(a * PI.toFloat() / 180f) * (d / 2f - len / 2f), d / 2f - len / 2f - cos(a * PI.toFloat() / 180f) * (d / 2f - len / 2f), f)
    }
}

// ------------------------------------------------------------------ bars

private val tabGlyphs = listOf("house" to "Home", "star" to "Favorites", "music" to "Library", "person" to "Profile", "gear" to "Settings")
private fun tabTitle(en: String) = when (en) {
    "Home" -> tr("Home", "Главная"); "Favorites" -> tr("Favorites", "Избранное"); "Library" -> tr("Library", "Медиатека")
    "Profile" -> tr("Profile", "Профиль"); "Settings" -> tr("Settings", "Настройки"); else -> en
}

val IosTabBar = ios(
    "ios-tabbar", t("iOS tab bar", "Таб-бар iOS"),
    listOf(NumberProp("count", t("Tabs", "Вкладок"), 2f, 5f), NumberProp("selected", t("Selected", "Выбрана"), 1f, 5f), ToggleProp("search", t("Search button", "Кнопка поиска")), ChoiceProp("tint", t("Tint", "Цвет"), tints), appearanceProp, TextProp("badge", t("Badge on the 2nd tab", "Бейдж на 2-й вкладке")), NumberProp("width", t("Screen width", "Ширина экрана"), 320f, 1024f)),
    mapOf("count" to "4", "selected" to "1", "search" to "true", "tint" to "blue", "appearance" to "light", "width" to "402", "badge" to "3"),
) { v ->
    val sw = v.num("width", 402f)
    val n = v.int("count", 4).coerceIn(2, 5)
    val sel = (v.int("selected", 1) - 1).coerceIn(0, n - 1)
    val tint = tintOf(v["tint"])
    val search = v.on("search")
    val h = 62f
    val root = frame(tr("Tab bar", "Таб-бар"), 0f, 0f, sw, h + 4f)
    val bw = sw - 42f - if (search) h + 12f else 0f
    val lk = v.look()
    val bar = frame("Bar", 21f, 0f, bw, h, root, fill = lk.glass, radius = h / 2f, effects = iosGlass())
    val iw = (bw - 8f) / n
    node(Node(newId(), NodeType.RECT, "Selection", null, 0f, 0f, iw, h - 8f, cornerRadius = (h - 8f) / 2f, fills = listOf(Fill(lk.selection))), 4f + sel * iw, 4f, bar)
    for (i in 0 until n) {
        val (g, en) = tabGlyphs[i % tabGlyphs.size]
        val c = if (i == sel) tint else lk.label
        val tab = frame("Tab", 4f + i * iw, 4f, iw, h - 8f, bar)
        glyph(g, (iw - 26f) / 2f, 5f, tab, c, 26f, weight = if (i == sel) 2.3f else 2f)
        val badge = v["badge"].orEmpty()
        if (i == 1 && badge.isNotBlank()) {
            val bw = max(18f, 8f + badge.length * 8f)
            val b = frame("Badge", iw / 2f + 6f, 1f, bw, 18f, tab, fill = IOS.red, radius = 9f)
            itext("Count", 0f, 1.5f, badge, b, 12f, 600, IOS.white, width = bw, align = TextAlignment.CENTER)
        }
        itext("Label", 0f, 33f, tabTitle(en), tab, 10f, if (i == sel) 600 else 500, c, width = iw, align = TextAlignment.CENTER)
    }
    if (search) {
        val s = frame("Search", sw - 21f - h, 0f, h, h, root, fill = lk.glass, radius = h / 2f, effects = iosGlass())
        glyph("magnifyingglass", (h - 26f) / 2f, (h - 26f) / 2f, s, lk.label, 26f)
    }
}

val IosNavBar = ios(
    "ios-navbar", t("iOS navigation bar", "Панель навигации iOS"),
    listOf(
        TextProp("title", t("Title", "Заголовок")),
        ChoiceProp("style", t("Title", "Заголовок"), listOf("large" to t("Large", "Большой"), "inline" to t("Inline", "В строке"))),
        ToggleProp("back", t("Back button", "Кнопка «Назад»")),
        NumberProp("actions", t("Buttons on the right", "Кнопок справа"), 0f, 3f),
        appearanceProp,
        NumberProp("width", t("Screen width", "Ширина экрана"), 320f, 1024f),
    ),
    mapOf("title" to "Library", "style" to "large", "back" to "true", "actions" to "2", "appearance" to "light", "width" to "402"),
) { v ->
    val sw = v.num("width", 402f)
    val large = v["style"] != "inline"
    val lk = v.look()
    val f = frame(tr("Navigation bar", "Панель навигации"), 0f, 0f, sw, if (large) 106f else 56f)
    if (v.on("back")) {
        val b = frame("Back", 16f, 6f, 44f, 44f, f, fill = lk.glass, radius = 22f, effects = iosGlass(depth = 10f))
        glyph("chevron.left", 10f, 10f, b, lk.label, 24f, 2.2f)
    }
    val na = v.int("actions", 2).coerceIn(0, 3)
    if (na > 0) {
        val gw = na * 44f
        val g = frame("Actions", sw - 16f - gw, 6f, gw, 44f, f, fill = lk.glass, radius = 22f, effects = iosGlass(depth = 10f))
        val icons = listOf("ellipsis", "share", "plus")
        for (i in 0 until na) {
            val a = frame("Action", i * 44f, 0f, 44f, 44f, g)
            glyph(icons[na - 1 - i], 10f, 10f, a, lk.label, 24f, 2.2f)
        }
    }
    val title = v["title"].orEmpty()
    if (large) itext("Title", 16f, 58f, title, f, 34f, 700, lk.label)
    else itext("Title", 80f, 17f, title, f, 17f, 600, lk.label, width = sw - 160f, align = TextAlignment.CENTER)
}

val IosToolbar = ios(
    "ios-toolbar", t("iOS toolbar", "Тулбар iOS"),
    listOf(NumberProp("count", t("Buttons in the middle group", "Кнопок в группе"), 1f, 5f), ToggleProp("compose", t("Separate action on the right", "Отдельное действие справа")), appearanceProp, NumberProp("width", t("Screen width", "Ширина экрана"), 320f, 1024f)),
    mapOf("count" to "3", "compose" to "true", "appearance" to "light", "width" to "402"),
) { v ->
    val sw = v.num("width", 402f)
    val n = v.int("count", 3).coerceIn(1, 5)
    val f = frame(tr("Toolbar", "Тулбар"), 0f, 0f, sw, 48f)
    val lk = v.look()
    val left = frame("Group", 16f, 0f, 48f, 48f, f, fill = lk.glass, radius = 24f, effects = iosGlass(depth = 10f))
    glyph("ellipsis", 12f, 12f, left, lk.label, 24f, 2.2f)
    val gw = n * 48f
    val gx = (sw - gw) / 2f
    val mid = frame("Group", gx, 0f, gw, 48f, f, fill = lk.glass, radius = 24f, effects = iosGlass(depth = 10f))
    val icons = listOf("share", "heart", "bookmark", "trash", "info")
    for (i in 0 until n) {
        val b = frame("Item", i * 48f, 0f, 48f, 48f, mid)
        glyph(icons[i], 12f, 12f, b, lk.label, 24f, 2.2f)
    }
    if (v.on("compose")) {
        val r = frame("Group", sw - 64f, 0f, 48f, 48f, f, fill = withA(IOS.blue, 0xE6), radius = 24f, effects = iosGlass(depth = 10f))
        glyph("compose", 12f, 12f, r, IOS.white, 24f, 2.2f)
    }
}

val IosSearch = ios(
    "ios-search", t("iOS search field", "Поиск iOS"),
    listOf(
        ChoiceProp("style", t("Style", "Стиль"), listOf("glass" to t("Glass, at the bottom", "Стекло, внизу"), "inline" to t("Inline", "В строке"))),
        TextProp("value", t("Text", "Текст")), TextProp("placeholder", t("Placeholder", "Подсказка")), ToggleProp("mic", t("Dictation", "Диктовка")),
        appearanceProp, NumberProp("width", t("Width", "Ширина"), 160f, 900f),
    ),
    mapOf("style" to "glass", "value" to "", "placeholder" to "Search", "mic" to "true", "appearance" to "light", "width" to "370"),
) { v ->
    val w = v.num("width", 370f)
    val glass = v["style"] != "inline"
    val h = if (glass) 48f else 36f
    val lk = v.look()
    val f = frame(tr("Search field", "Поиск"), 0f, 0f, w, h, fill = if (glass) lk.glass else if (lk.dark) 0x3D767680L else IOS.fill3, radius = h / 2f, effects = if (glass) iosGlass() else emptyList())
    val gs = if (glass) 20f else 18f
    glyph("magnifyingglass", 14f, (h - gs) / 2f, f, lk.secondary, gs)
    val value = v["value"].orEmpty()
    val fs = 17f
    if (value.isEmpty()) itext("Placeholder", 14f + gs + 6f, (h - fs * 1.2f) / 2f, v["placeholder"].orEmpty().ifBlank { tr("Search", "Поиск") }, f, fs, 400, lk.secondary)
    else itext("Value", 14f + gs + 6f, (h - fs * 1.2f) / 2f, value, f, fs, 400, lk.label)
    if (v.on("mic") && value.isEmpty()) glyph("mic", w - 14f - gs, (h - gs) / 2f, f, lk.secondary, gs)
    if (value.isNotEmpty()) {
        val c = frame("Clear", w - 12f - 18f, (h - 18f) / 2f, 18f, 18f, f, fill = 0x993C3C43L, radius = 9f)
        glyph("xmark", 3f, 3f, c, IOS.white, 12f, 2.6f)
    }
}

val IosTextField = ios(
    "ios-textfield", t("iOS text field", "Поле ввода iOS"),
    listOf(TextProp("value", t("Text", "Текст")), TextProp("placeholder", t("Placeholder", "Подсказка")), NumberProp("width", t("Width", "Ширина"), 120f, 900f)),
    mapOf("value" to "", "placeholder" to "Name", "width" to "370"),
) { v ->
    val w = v.num("width", 370f)
    val f = frame(tr("Text field", "Поле ввода"), 0f, 0f, w, 52f, fill = IOS.white, radius = 26f, stroke = StrokeStyle(0x1F000000L, 1f, align = 1))
    val value = v["value"].orEmpty()
    if (value.isEmpty()) itext("Placeholder", 20f, 16f, v["placeholder"].orEmpty().ifBlank { tr("Name", "Имя") }, f, 17f, 400, IOS.tertiaryLabel)
    else itext("Value", 20f, 16f, value, f, 17f, 400, IOS.label)
    if (value.isNotEmpty() && v["state"] == "focused") {
        val c = frame("Clear", w - 16f - 18f, 17f, 18f, 18f, f, fill = 0x4D3C3C43L, radius = 9f)
        glyph("xmark", 3f, 3f, c, IOS.white, 12f, 2.6f)
    }
}

// ------------------------------------------------------------------ lists and pickers

private data class IosRowData(val title: String, val icon: String, val color: Long, val detail: String)
private val settingsRows get() = listOf(
    IosRowData(tr("Wi‑Fi", "Wi‑Fi"), "wifi", IOS.blue, tr("Home", "Дом")),
    IosRowData(tr("Bluetooth", "Bluetooth"), "bluetooth", IOS.blue, tr("On", "Вкл.")),
    IosRowData(tr("Mobile Service", "Сотовая связь"), "antenna", IOS.green, ""),
    IosRowData(tr("Notifications", "Уведомления"), "bell", IOS.red, ""),
    IosRowData(tr("Sounds & Haptics", "Звуки, тактильные сигналы"), "speaker", IOS.pink, ""),
    IosRowData(tr("Focus", "Фокусирование"), "moon", IOS.indigo, ""),
    IosRowData(tr("Screen Time", "Экранное время"), "hourglass", IOS.purple, ""),
    IosRowData(tr("General", "Основные"), "gear", IOS.gray, ""),
)

val IosList = ios(
    "ios-list", t("iOS list", "Список iOS"),
    listOf(
        NumberProp("rows", t("Rows", "Строк"), 1f, 8f),
        ChoiceProp("accessory", t("On the right", "Справа"), listOf("chevron" to t("Chevron", "Шеврон"), "detail" to t("Value and chevron", "Значение и шеврон"), "toggle" to t("Switch", "Переключатель"), "check" to t("Checkmark (pick one)", "Галочка (выбор)"), "none" to t("Nothing", "Ничего"))),
        ToggleProp("icons", t("Icons", "Иконки")),
        TextProp("header", t("Header", "Заголовок")),
        TextProp("footer", t("Footer", "Подпись")),
        NumberProp("selected", t("Checked row", "Отмеченная строка"), 1f, 8f),
        TextProp("on", t("Switches (1 = on)", "Переключатели (1 = вкл.)")),
        NumberProp("width", t("Screen width", "Ширина экрана"), 320f, 1024f),
    ),
    mapOf("rows" to "4", "accessory" to "detail", "icons" to "true", "header" to "", "footer" to "", "selected" to "1", "on" to "1,0,1,0,1,0,1,0", "width" to "402"),
    visibleIf = { p, v -> when (p.key) { "selected" -> v["accessory"] == "check"; "on" -> v["accessory"] == "toggle"; else -> true } },
) { v ->
    val sw = v.num("width", 402f)
    val n = v.int("rows", 4).coerceIn(1, 8)
    val acc = v["accessory"] ?: "detail"
    val icons = v.on("icons")
    val header = v["header"].orEmpty()
    val footer = v["footer"].orEmpty()
    val rowH = 52f
    val top = if (header.isNotBlank()) 38f else 16f
    val bodyH = n * rowH
    val total = top + bodyH + (if (footer.isNotBlank()) 44f else 16f)
    val root = frame(tr("List", "Список"), 0f, 0f, sw, total, fill = IOS.grouped)
    if (header.isNotBlank()) itext("Header", 36f, 14f, header, root, 15f, 600, IOS.label)
    val sec = frame("Section", 16f, top, sw - 32f, bodyH, root, fill = IOS.white, radius = 26f, clip = true)
    val onBits = v.list("on", "1,0,1,0").map { it == "1" || it == "true" }
    val sel = (v.int("selected", 1) - 1)
    val rows = settingsRows
    val textX = if (icons) 58f else 16f
    for (i in 0 until n) {
        val r = rows[i % rows.size]
        val row = frame("Row", 0f, i * rowH, sw - 32f, rowH, sec)
        if (icons) {
            val ic = frame("Icon", 16f, (rowH - 30f) / 2f, 30f, 30f, row, fill = r.color, radius = 8f)
            glyph(r.icon, 5f, 5f, ic, IOS.white, 20f, 2.2f)
        }
        itext("Title", textX, (rowH - 17f * 1.2f) / 2f, r.title, row, 17f, 400, IOS.label)
        val rw = sw - 32f
        when (acc) {
            "chevron" -> glyph("chevron.right", rw - 16f - 14f, (rowH - 16f) / 2f, row, IOS.gray3, 16f, 2.6f)
            "detail" -> {
                glyph("chevron.right", rw - 16f - 14f, (rowH - 16f) / 2f, row, IOS.gray3, 16f, 2.6f)
                if (r.detail.isNotBlank()) itext("Detail", rw - 120f - 34f, (rowH - 17f * 1.2f) / 2f, r.detail, row, 17f, 400, IOS.secondaryLabel, width = 120f, align = TextAlignment.RIGHT)
            }
            "toggle" -> iosSwitch(rw - 16f - 64f, (rowH - 28f) / 2f, row, onBits.getOrElse(i) { false })
            "check" -> if (i == sel) glyph("checkmark", rw - 16f - 20f, (rowH - 20f) / 2f, row, IOS.blue, 20f, 2.6f)
        }
        if (i < n - 1) rect("Separator", textX, rowH - 0.5f, rw - textX, 0.5f, row, IOS.separator)
    }
    if (footer.isNotBlank()) itext("Footer", 36f, top + bodyH + 8f, footer, root, 13f, 400, IOS.secondaryLabel, width = sw - 72f)
}

val IosPicker = ios(
    "ios-picker", t("iOS wheel picker", "Колесо выбора iOS"),
    listOf(TextProp("items", t("Options (comma separated)", "Варианты (через запятую)")), NumberProp("selected", t("Selected", "Выбран"), 1f, 30f), NumberProp("width", t("Width", "Ширина"), 120f, 600f)),
    mapOf("items" to "Small,Medium,Large,Extra Large,Huge,Gigantic", "selected" to "3", "width" to "320"),
) { v ->
    val items = v.list("items", "One,Two,Three").ifEmpty { listOf("—") }
    val w = v.num("width", 320f)
    val sel = (v.int("selected", 1) - 1).coerceIn(0, items.lastIndex)
    val rowH = 34f
    val f = frame(tr("Picker", "Колесо выбора"), 0f, 0f, w, rowH * 7f, fill = IOS.white, radius = 26f, clip = true)
    rect("Selection", 8f, rowH * 3f, w - 16f, rowH, f, IOS.fill4, 10f)
    for (k in -3..3) {
        val i = sel + k
        if (i !in items.indices) continue
        val d = kotlin.math.abs(k)
        val size = when (d) { 0 -> 22f; 1 -> 20f; 2 -> 18f; else -> 16f }
        val col = when (d) { 0 -> IOS.label; 1 -> 0xB3000000L; 2 -> 0x66000000L; else -> 0x33000000L }
        itext("Option", 0f, rowH * (3 + k) + (rowH - size * 1.2f) / 2f, items[i], f, size, if (d == 0) 500 else 400, col, width = w, align = TextAlignment.CENTER)
    }
}

private val monthsEn = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
private val monthsRu = listOf("Январь", "Февраль", "Март", "Апрель", "Май", "Июнь", "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь")

/** Days in [month] (1..12) of [year], and the weekday (0 = Sunday) of its first day. */
internal fun monthInfo(year: Int, month: Int): Pair<Int, Int> {
    val leap = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0
    val days = when (month) { 2 -> if (leap) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }
    // Zeller-like: day of week for the 1st
    val m = if (month < 3) month + 12 else month
    val y = if (month < 3) year - 1 else year
    val h = (1 + (13 * (m + 1)) / 5 + y + y / 4 - y / 100 + y / 400) % 7 // 0 = Saturday
    val sunday0 = (h + 6) % 7
    return days to sunday0
}

val IosDatePicker = ios(
    "ios-datepicker", t("iOS calendar", "Календарь iOS"),
    listOf(NumberProp("year", t("Year", "Год"), 1900f, 2100f), NumberProp("month", t("Month", "Месяц"), 1f, 12f), NumberProp("day", t("Selected day", "Выбранный день"), 1f, 31f), ChoiceProp("tint", t("Tint", "Цвет"), tints)),
    mapOf("year" to "2026", "month" to "12", "day" to "14", "tint" to "blue"),
) { v ->
    val year = v.int("year", 2026)
    val month = v.int("month", 12).coerceIn(1, 12)
    val (days, first) = monthInfo(year, month)
    val day = v.int("day", 14).coerceIn(1, days)
    val tint = tintOf(v["tint"])
    val w = 360f
    val cell = (w - 24f) / 7f
    val rows = (first + days + 6) / 7
    val f = frame(tr("Calendar", "Календарь"), 0f, 0f, w, 104f + rows * 46f + 8f, fill = IOS.white, radius = 26f)
    val mname = if (app.maket.ui.I18n.language == app.maket.ui.AppLanguage.RU) monthsRu[month - 1] else monthsEn[month - 1]
    itext("Month", 16f, 20f, "$mname $year", f, 17f, 600, IOS.label)
    glyph("chevron.right", 16f + (mname.length + 5) * 9.4f, 22f, f, tint, 16f, 2.8f)
    val prev = frame("Previous", w - 92f, 10f, 40f, 40f, f)
    glyph("chevron.left", 9f, 9f, prev, tint, 22f, 2.6f)
    val next = frame("Next", w - 48f, 10f, 40f, 40f, f)
    glyph("chevron.right", 9f, 9f, next, tint, 22f, 2.6f)
    val wd = if (app.maket.ui.I18n.language == app.maket.ui.AppLanguage.RU) listOf("ВС", "ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ") else listOf("SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT")
    wd.forEachIndexed { i, s -> itext("Weekday", 12f + i * cell, 64f, s, f, 13f, 600, IOS.tertiaryLabel, width = cell, align = TextAlignment.CENTER) }
    for (d in 1..days) {
        val idx = first + d - 1
        val cx = 12f + (idx % 7) * cell
        val cy = 92f + (idx / 7) * 46f
        val selected = d == day
        if (selected) dot("Selection", cx + (cell - 44f) / 2f, cy, 44f, f, withA(tint, 0x1F))
        itext("Date", cx, cy + 10f, "$d", f, 20f, if (selected) 600 else 400, if (selected) tint else IOS.label, width = cell, align = TextAlignment.CENTER)
    }
}

// ------------------------------------------------------------------ presentation

val IosAlert = ios(
    "ios-alert", t("iOS alert", "Алерт iOS"),
    listOf(TextProp("title", t("Title", "Заголовок")), TextProp("message", t("Message", "Сообщение")), NumberProp("buttons", t("Buttons", "Кнопок"), 1f, 3f), ToggleProp("destructive", t("Destructive action", "Опасное действие")), TextProp("action", t("Action", "Действие"))),
    mapOf("title" to "Allow notifications?", "message" to "Get alerts about new messages and updates.", "buttons" to "2", "destructive" to "false", "action" to "Allow"),
) { v ->
    val nb = v.int("buttons", 2).coerceIn(1, 3)
    val w = 300f
    val stacked = nb == 3
    val msg = v["message"].orEmpty()
    val msgLines = max(1, (msg.length / 34) + 1)
    val textH = 24f + 26f + (if (msg.isNotBlank()) msgLines * 20f + 6f else 0f)
    val btnH = if (stacked) 3 * 48f + 2 * 8f else 48f
    val h = textH + 18f + btnH + 20f
    val f = frame(tr("Alert", "Алерт"), 0f, 0f, w, h, fill = 0xF7FFFFFFL, radius = 34f,
        effects = listOf(Effect(EffectType.DROP_SHADOW, color = 0x33000000L, y = 12f, blur = 60f)))
    itext("Title", 24f, 24f, v["title"].orEmpty(), f, 17f, 600, IOS.label, width = w - 48f)
    if (msg.isNotBlank()) itext("Message", 24f, 52f, msg, f, 15f, 400, IOS.label, width = w - 48f)
    val by = textH + 18f
    val action = v["action"].orEmpty().ifBlank { "OK" }
    val labels = when (nb) { 1 -> listOf(action); 2 -> listOf(tr("Cancel", "Отмена"), action); else -> listOf(action, tr("Later", "Позже"), tr("Cancel", "Отмена")) }
    labels.forEachIndexed { i, l ->
        val primary = (nb == 1 || (nb == 2 && i == 1) || (stacked && i == 0))
        val danger = primary && v.on("destructive")
        val bg = when { danger -> IOS.red; primary -> IOS.blue; else -> IOS.fill3 }
        val fg = if (primary) IOS.white else IOS.label
        val bw = if (stacked || nb == 1) w - 32f else (w - 32f - 8f) / 2f
        val bx = if (stacked || nb == 1) 16f else 16f + i * (bw + 8f)
        val byy = if (stacked) by + i * 56f else by
        val b = frame("Button", bx, byy, bw, 48f, f, fill = bg, radius = 24f)
        itext("Label", 0f, 14f, l, b, 17f, if (primary) 600 else 500, fg, width = bw, align = TextAlignment.CENTER)
    }
}

val IosActionSheet = ios(
    "ios-action-sheet", t("iOS action sheet", "Меню действий iOS"),
    listOf(TextProp("title", t("Title", "Заголовок")), TextProp("items", t("Actions (comma separated)", "Действия (через запятую)")), ToggleProp("destructive", t("Last one is destructive", "Последнее — опасное"))),
    mapOf("title" to "Share this photo", "items" to "Copy Link,Save to Files,Delete", "destructive" to "true"),
) { v ->
    val items = v.list("items", "Copy Link,Save to Files,Delete")
    val w = 370f
    val title = v["title"].orEmpty()
    val th = if (title.isNotBlank()) 44f else 0f
    val h = th + items.size * 56f + 8f
    val root = frame(tr("Action sheet", "Меню действий"), 0f, 0f, w, h + 12f + 56f + 8f)
    val f = frame("Actions", 0f, 0f, w, h, root, fill = 0xD9FFFFFFL, radius = 30f, effects = iosGlass())
    if (title.isNotBlank()) itext("Title", 0f, 16f, title, f, 13f, 600, IOS.secondaryLabel, width = w, align = TextAlignment.CENTER)
    items.forEachIndexed { i, s ->
        val r = frame("Action", 8f, th + 4f + i * 56f, w - 16f, 56f, f, radius = 22f)
        val danger = v.on("destructive") && i == items.lastIndex
        itext("Label", 0f, 17f, s, r, 17f, 400, if (danger) IOS.red else IOS.blue, width = w - 16f, align = TextAlignment.CENTER)
        if (i < items.lastIndex) rect("Separator", 12f, 55.5f, w - 40f, 0.5f, r, IOS.separator)
    }
    val c = frame("Cancel", 0f, h + 12f, w, 56f, root, fill = 0xF2FFFFFFL, radius = 28f, effects = iosGlass())
    itext("Label", 0f, 17f, tr("Cancel", "Отмена"), c, 17f, 600, IOS.blue, width = w, align = TextAlignment.CENTER)
}

val IosMenu = ios(
    "ios-menu", t("iOS context menu", "Контекстное меню iOS"),
    listOf(TextProp("items", t("Items (comma separated)", "Пункты (через запятую)")), ToggleProp("destructive", t("Last one is destructive", "Последний — опасный")), appearanceProp),
    mapOf("items" to "Copy,Share,Favorite,Delete", "destructive" to "true", "appearance" to "light"),
) { v ->
    val items = v.list("items", "Copy,Share,Favorite,Delete")
    val w = 250f
    val rh = 44f
    val lk = v.look()
    val f = frame(tr("Menu", "Меню"), 0f, 0f, w, items.size * rh + 16f, fill = lk.panel, radius = 26f, effects = iosGlass())
    val icons = listOf("bookmark", "share", "heart", "trash", "info", "folder", "paperplane")
    items.forEachIndexed { i, s ->
        val danger = v.on("destructive") && i == items.lastIndex && items.size > 1
        val c = if (danger) IOS.red else lk.label
        val r = frame("Item", 8f, 8f + i * rh, w - 16f, rh, f, radius = 18f)
        glyph(if (danger) "trash" else icons[i % icons.size], 12f, 11f, r, c, 22f)
        itext("Label", 46f, 12f, s, r, 17f, 400, c)
    }
}

val IosSheet = ios(
    "ios-sheet", t("iOS sheet", "Шторка iOS"),
    listOf(TextProp("title", t("Title", "Заголовок")), NumberProp("height", t("Height", "Высота"), 200f, 860f), NumberProp("width", t("Screen width", "Ширина экрана"), 320f, 1024f)),
    mapOf("title" to "New Event", "height" to "420", "width" to "402"),
) { v ->
    val sw = v.num("width", 402f)
    val h = v.num("height", 420f)
    val w = sw - 16f
    val f = frame(tr("Sheet", "Шторка"), 0f, 0f, w, h, fill = 0xE6FFFFFFL, radius = 38f, effects = iosGlass())
    rect("Grabber", (w - 36f) / 2f, 6f, 36f, 5f, f, IOS.gray3, 2.5f)
    val close = frame("Close", 16f, 18f, 44f, 44f, f, fill = GLASS_FILL, radius = 22f, effects = iosGlass(depth = 10f))
    glyph("xmark", 11f, 11f, close, IOS.label, 22f, 2.2f)
    itext("Title", 70f, 29f, v["title"].orEmpty(), f, 17f, 600, IOS.label, width = w - 140f, align = TextAlignment.CENTER)
    val done = frame("Done", w - 60f, 18f, 44f, 44f, f, fill = withA(IOS.blue, 0xE6), radius = 22f, effects = iosGlass(depth = 10f))
    glyph("checkmark", 11f, 11f, done, IOS.white, 22f, 2.4f)
    val box = frame("Content", 16f, 80f, w - 32f, 104f, f, fill = IOS.white, radius = 26f)
    itext("Field", 20f, 15f, tr("Title", "Название"), box, 17f, 400, IOS.tertiaryLabel)
    rect("Separator", 20f, 51.5f, w - 52f, 0.5f, box, IOS.separator)
    itext("Field", 20f, 67f, tr("Location", "Место"), box, 17f, 400, IOS.tertiaryLabel)
}

val IosNotification = ios(
    "ios-notification", t("iOS notification", "Уведомление iOS"),
    listOf(TextProp("app", t("App", "Приложение")), TextProp("title", t("Title", "Заголовок")), TextProp("body", t("Text", "Текст")), ChoiceProp("tint", t("Icon colour", "Цвет иконки"), tints), appearanceProp),
    mapOf("app" to "Messages", "title" to "Anna", "body" to "See you at 7 by the river 🙂", "tint" to "green", "appearance" to "light"),
) { v ->
    val w = 370f
    val lk = v.look()
    val f = frame(tr("Notification", "Уведомление"), 0f, 0f, w, 76f, fill = if (lk.dark) 0x991C1C1EL else 0xB3FFFFFFL, radius = 24f, effects = iosGlass())
    val ic = frame("App icon", 14f, 16f, 40f, 40f, f, fill = tintOf(v["tint"], IOS.green), radius = 10f)
    glyph("message", 8f, 8f, ic, IOS.white, 24f, 2.2f)
    itext("Title", 66f, 14f, v["title"].orEmpty(), f, 15f, 600, lk.label, width = w - 66f - 60f)
    itext("Time", w - 60f, 15f, tr("now", "сейчас"), f, 13f, 400, lk.secondary, width = 46f, align = TextAlignment.RIGHT)
    itext("Body", 66f, 36f, v["body"].orEmpty(), f, 15f, 400, lk.label, width = w - 66f - 14f)
}

// ------------------------------------------------------------------ system

private fun B.statusBar(x: Float, y: Float, parent: String?, w: Float, dark: Boolean = false): String {
    val c = if (dark) IOS.white else IOS.label
    val f = frame(tr("Status bar", "Статус-бар"), x, y, w, 54f, parent)
    itext("Time", 0f, 18f, "9:41", f, 17f, 600, c, width = w / 2f - 50f, align = TextAlignment.CENTER)
    // Signal: four bars
    val sx = w - 112f
    for (i in 0 until 4) rect("Signal", sx + i * 5f, 28f - (4 + i * 2.6f), 3f, 4f + i * 2.6f, f, c, 1f)
    // Wi-Fi: three arcs and a dot
    val wp = Path()
    for (r in listOf(10.5f, 7f, 3.5f)) wp.arcTo(Rect(12f - r, 13f - r, 12f + r, 13f + r), 225f, 90f, true)
    val wifi = path("Wi‑Fi", sx + 18f, 11f, f, wp, stroke = StrokeStyle(c, 2.2f, cap = 1), closed = false)
    dot("Wi‑Fi dot", sx + 28.5f, 23.5f, 3f, f, c)
    // Battery
    val bx = sx + 46f
    rect("Battery", bx, 18f, 25f, 12f, f, 0x00000000L, 3.5f, StrokeStyle(withA(c, 0x59), 1f, align = 1))
    rect("Charge", bx + 2f, 20f, 21f, 8f, f, c, 2f)
    rect("Cap", bx + 26f, 22f, 1.5f, 4f, f, withA(c, 0x66), 0.75f)
    return f
}

private val IosStatic: List<LibItem> = listOf(
    LibItem("ios-status-bar", LibCategory.IOS_SYSTEM, { tr("Status bar", "Статус-бар") }, { tr("Time, signal, Wi‑Fi, battery", "Время, сеть, Wi‑Fi, батарея") }, { o ->
        B(o).apply { statusBar(0f, 0f, null, 402f); nodes[0] = nodes[0].copy(libKey = "ios-status-bar") }.nodes
    }),
    LibItem("ios-status-bar-light", LibCategory.IOS_SYSTEM, { tr("Status bar · on dark", "Статус-бар · на тёмном") }, { tr("White, for photos and dark screens", "Белый, для фото и тёмных экранов") }, { o ->
        B(o).apply { statusBar(0f, 0f, null, 402f, dark = true); nodes[0] = nodes[0].copy(libKey = "ios-status-bar-light") }.nodes
    }),
    LibItem("ios-typography", LibCategory.IOS_SYSTEM, { tr("Text styles", "Стили текста") }, { tr("Large Title to Caption", "От Large Title до Caption") }, { o ->
        B(o).apply {
            val styles = listOf("Large Title" to (34f to 400), "Title 1" to (28f to 400), "Title 2" to (22f to 400), "Title 3" to (20f to 400),
                "Headline" to (17f to 600), "Body" to (17f to 400), "Callout" to (16f to 400), "Subheadline" to (15f to 400),
                "Footnote" to (13f to 400), "Caption 1" to (12f to 400), "Caption 2" to (11f to 400))
            val f = frame(tr("Text styles", "Стили текста"), 0f, 0f, 360f, styles.sumOf { (_, p) -> (p.first * 1.35f + 6f).toDouble() }.toFloat() + 16f)
            var y = 8f
            styles.forEach { (n, p) ->
                itext(n, 0f, y, n, f, p.first, p.second, IOS.label)
                itext("Size", 260f, y + (p.first * 1.2f - 15f * 1.2f) / 2f, "${p.first.toInt()} pt", f, 15f, 400, IOS.secondaryLabel, width = 100f, align = TextAlignment.RIGHT)
                y += p.first * 1.35f + 6f
            }
            nodes[0] = nodes[0].copy(libKey = "ios-typography")
        }.nodes
    }),
    LibItem("ios-date-compact", LibCategory.IOS_LISTS, { tr("Compact date & time", "Компактные дата и время") }, { tr("Two capsules, like in forms", "Две капсулы, как в формах") }, { o ->
        B(o).apply {
            val f = frame(tr("Date and time", "Дата и время"), 0f, 0f, 370f, 52f, fill = IOS.white, radius = 26f)
            itext("Title", 20f, 16f, tr("Starts", "Начало"), f, 17f, 400, IOS.label)
            val d = frame("Date", 150f, 9f, 118f, 34f, f, fill = IOS.fill3, radius = 17f)
            itext("Label", 0f, 8f, tr("Dec 14, 2026", "14 дек. 2026"), d, 17f, 400, IOS.label, width = 118f, align = TextAlignment.CENTER)
            val tm = frame("Time", 276f, 9f, 78f, 34f, f, fill = IOS.fill3, radius = 17f)
            itext("Label", 0f, 8f, "9:41", tm, 17f, 400, IOS.label, width = 78f, align = TextAlignment.CENTER)
            nodes[0] = nodes[0].copy(libKey = "ios-date-compact")
        }.nodes
    }),
    LibItem("ios-pulldown", LibCategory.IOS_CONTROLS, { tr("Pull-down button", "Кнопка-меню") }, { tr("Value with ⌃⌄", "Значение со стрелками") }, { o ->
        B(o).apply {
            val f = frame(tr("Pull-down button", "Кнопка-меню"), 0f, 0f, 10f, 36f, fill = IOS.fill3, radius = 18f,
                layout = app.maket.model.AutoLayout(direction = app.maket.model.LayoutDirection.HORIZONTAL, gap = 4f, paddingH = 14f, paddingV = 7f, align = app.maket.model.LayoutAlign.CENTER, hug = true))
            itext("Label", 0f, 0f, tr("Newest first", "Сначала новые"), f, 17f, 400, IOS.blue)
            glyph("chevron.updown", 0f, 0f, f, IOS.blue, 16f, 2.6f)
            nodes[0] = nodes[0].copy(libKey = "ios-pulldown")
        }.nodes
    }),
    LibItem("ios-edit-menu", LibCategory.IOS_PRESENT, { tr("Edit menu", "Меню правки") }, { tr("Cut · Copy · Paste", "Вырезать · Скопировать · Вставить") }, { o ->
        B(o).apply {
            val labels = listOf(tr("Cut", "Вырезать"), tr("Copy", "Скопировать"), tr("Paste", "Вставить"))
            val f = frame(tr("Edit menu", "Меню правки"), 0f, 0f, 10f, 40f, fill = 0xBFFFFFFFL, radius = 20f, effects = iosGlass(depth = 10f),
                layout = app.maket.model.AutoLayout(direction = app.maket.model.LayoutDirection.HORIZONTAL, gap = 0f, paddingH = 6f, paddingV = 0f, align = app.maket.model.LayoutAlign.CENTER, hug = true))
            labels.forEachIndexed { i, l ->
                val b = frame("Action", 0f, 0f, 10f, 40f, f, layout = app.maket.model.AutoLayout(direction = app.maket.model.LayoutDirection.HORIZONTAL, gap = 0f, paddingH = 12f, paddingV = 10f, align = app.maket.model.LayoutAlign.CENTER, hug = true))
                itext("Label", 0f, 0f, l, b, 15f, 500, IOS.label)
                if (i < labels.lastIndex) rect("Separator", 0f, 0f, 1f, 20f, f, IOS.separator)
            }
            val more = frame("More", 0f, 0f, 36f, 40f, f)
            glyph("chevron.right", 9f, 11f, more, IOS.label, 18f, 2.4f)
            nodes[0] = nodes[0].copy(libKey = "ios-edit-menu")
        }.nodes
    }),
    LibItem("ios-dynamic-island", LibCategory.IOS_SYSTEM, { tr("Dynamic Island", "Dynamic Island") }, { tr("The camera cut-out", "Вырез камеры") }, { o ->
        B(o).apply { frame("Dynamic Island", 0f, 0f, 126f, 37f, fill = 0xFF000000L, radius = 18.5f); nodes[0] = nodes[0].copy(libKey = "ios-dynamic-island") }.nodes
    }),
    LibItem("ios-home-indicator", LibCategory.IOS_SYSTEM, { tr("Home indicator", "Индикатор «Домой»") }, { tr("The bar at the bottom", "Полоска внизу") }, { o ->
        B(o).apply {
            val f = frame(tr("Home indicator", "Индикатор «Домой»"), 0f, 0f, 402f, 34f)
            rect("Indicator", 134f, 21f, 134f, 5f, f, 0xFF000000L, 2.5f)
            nodes[0] = nodes[0].copy(libKey = "ios-home-indicator")
        }.nodes
    }),
    LibItem("ios-home-indicator-light", LibCategory.IOS_SYSTEM, { tr("Home indicator · on dark", "Индикатор «Домой» · на тёмном") }, { tr("White bar", "Белая полоска") }, { o ->
        B(o).apply {
            val f = frame(tr("Home indicator", "Индикатор «Домой»"), 0f, 0f, 402f, 34f)
            rect("Indicator", 134f, 21f, 134f, 5f, f, 0xFFFFFFFFL, 2.5f)
            nodes[0] = nodes[0].copy(libKey = "ios-home-indicator-light")
        }.nodes
    }),
    LibItem("ios-keyboard", LibCategory.IOS_SYSTEM, { tr("Keyboard", "Клавиатура") }, { tr("QWERTY, iOS 26", "QWERTY, iOS 26") }, { o ->
        B(o).apply {
            val w = 402f
            val f = frame(tr("Keyboard", "Клавиатура"), 0f, 0f, w, 291f, fill = 0xE6D8DAE0L, effects = listOf(Effect(EffectType.BACKGROUND_BLUR, blur = 40f)))
            nodes[nodes.lastIndex] = nodes.last().copy(cornerRadii = listOf(30f, 30f, 0f, 0f))
            val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
            val kw = (w - 6f - 9 * 6f) / 10f
            val kh = 46f
            fun key(name: String, x: Float, y: Float, kw2: Float, label: String, fill: Long = IOS.white, size: Float = 24f, weight: Int = 400, col: Long = IOS.label) {
                val k = frame(name, x, y, kw2, kh, f, fill = fill, radius = 8.5f, effects = listOf(Effect(EffectType.DROP_SHADOW, color = 0x4D000000L, y = 1f, blur = 0f)))
                if (label.isNotEmpty()) itext("Label", 0f, (kh - size * 1.2f) / 2f, label, k, size, weight, col, width = kw2, align = TextAlignment.CENTER)
            }
            rows[0].forEachIndexed { i, ch -> key("Key", 3f + i * (kw + 6f), 10f, kw, ch.toString()) }
            val off1 = (w - (9 * kw + 8 * 6f)) / 2f
            rows[1].forEachIndexed { i, ch -> key("Key", off1 + i * (kw + 6f), 10f + kh + 11f, kw, ch.toString()) }
            val y3 = 10f + 2 * (kh + 11f)
            key("Shift", 3f, y3, 46f, "", 0xFFADB3BCL)
            glyph("chevron.up", 3f + 11f, y3 + 11f, f, IOS.label, 24f, 2.4f)
            val off2 = (w - (7 * kw + 6 * 6f)) / 2f
            rows[2].forEachIndexed { i, ch -> key("Key", off2 + i * (kw + 6f), y3, kw, ch.toString()) }
            key("Delete", w - 49f, y3, 46f, "⌫", 0xFFADB3BCL, 20f)
            val y4 = 10f + 3 * (kh + 11f)
            key("Numbers", 3f, y4, 92f, "123", 0xFFADB3BCL, 17f)
            key("Space", 101f, y4, w - 101f - 101f, tr("space", "пробел"), IOS.white, 17f)
            key("Return", w - 95f, y4, 92f, tr("return", "ввод"), 0xFFADB3BCL, 17f)
            rect("Home indicator", (w - 134f) / 2f, 291f - 13f, 134f, 5f, f, 0xFF000000L, 2.5f)
            nodes[0] = nodes[0].copy(libKey = "ios-keyboard")
        }.nodes
    }),
    LibItem("ios-screen", LibCategory.IOS_SYSTEM, { tr("iPhone screen", "Экран iPhone") }, { tr("402 × 874 with status bar", "402 × 874 со статус-баром") }, { o ->
        B(o).apply {
            val f = frame("iPhone 16 Pro", 0f, 0f, 402f, 874f, fill = IOS.white, radius = 0f, clip = true)
            statusBar(0f, 0f, f, 402f)
            frame("Dynamic Island", 138f, 11f, 126f, 37f, f, fill = 0xFF000000L, radius = 18.5f)
            itext("Title", 16f, 100f, tr("Title", "Заголовок"), f, 34f, 700, IOS.label)
            rect("Home indicator", 134f, 874f - 13f, 134f, 5f, f, 0xFF000000L, 2.5f)
            nodes[0] = nodes[0].copy(libKey = "ios-screen")
        }.nodes
    }),
)

// ------------------------------------------------------------------ catalogue

val IosParams: List<ParamComponent> = listOf(
    IosButton, IosToggle, IosSlider, IosSegmented, IosStepper, IosPageControl, IosProgress, IosActivity,
    IosTabBar, IosNavBar, IosToolbar, IosSearch, IosTextField, IosList, IosPicker, IosDatePicker,
    IosAlert, IosActionSheet, IosMenu, IosSheet, IosNotification,
)

private fun pi(key: String, cat: LibCategory, en: String, ru: String, nEn: String, nRu: String, comp: ParamComponent, preset: Map<String, String> = emptyMap()): LibItem {
    lateinit var self: LibItem
    self = LibItem(key, cat, { tr(en, ru) }, { tr(nEn, nRu) }, { o -> comp.build(o, self.startProps()) }, comp, preset)
    return self
}

val IosLibrary: List<LibItem> by lazy {
    listOf(
        pi("ios-btn-glass", LibCategory.IOS_CONTROLS, "Glass button", "Стеклянная кнопка", "Liquid Glass capsule", "Капсула Liquid Glass", IosButton, mapOf("label" to "Done")),
        pi("ios-btn-prominent", LibCategory.IOS_CONTROLS, "Prominent glass button", "Яркая стеклянная", "Main action", "Главное действие", IosButton, mapOf("style" to "prominent", "label" to "Continue", "size" to "large")),
        pi("ios-btn-filled", LibCategory.IOS_CONTROLS, "Filled button", "Заливная кнопка", "Bordered prominent", "Заливная с акцентом", IosButton, mapOf("style" to "filled", "label" to "Continue", "size" to "large")),
        pi("ios-btn-tinted", LibCategory.IOS_CONTROLS, "Tinted button", "Тонированная кнопка", "Secondary action", "Второстепенное действие", IosButton, mapOf("style" to "tinted", "label" to "Add")),
        pi("ios-btn-gray", LibCategory.IOS_CONTROLS, "Gray button", "Серая кнопка", "Bordered", "С фоном", IosButton, mapOf("style" to "gray", "label" to "Edit")),
        pi("ios-btn-plain", LibCategory.IOS_CONTROLS, "Plain button", "Кнопка без фона", "Text only", "Только текст", IosButton, mapOf("style" to "plain", "label" to "Learn more")),
        pi("ios-btn-circle", LibCategory.IOS_CONTROLS, "Glass icon button", "Стеклянная кнопка-иконка", "Circle, like in bars", "Круглая, как в панелях", IosButton, mapOf("iconOnly" to "true", "icon" to "plus")),
        pi("ios-toggle", LibCategory.IOS_CONTROLS, "Switch", "Переключатель", "64 × 28, capsule knob", "64 × 28, ручка-капсула", IosToggle),
        pi("ios-slider", LibCategory.IOS_CONTROLS, "Slider", "Слайдер", "Drag or tap the track", "Тяните или нажмите на дорожку", IosSlider),
        pi("ios-segmented", LibCategory.IOS_CONTROLS, "Segmented control", "Сегменты", "Pick one", "Выбор одного", IosSegmented),
        pi("ios-stepper", LibCategory.IOS_CONTROLS, "Stepper", "Степпер", "− and +", "− и +", IosStepper),
        pi("ios-page-control", LibCategory.IOS_CONTROLS, "Page control", "Точки страниц", "Dots in a glass capsule", "Точки в стеклянной капсуле", IosPageControl),
        pi("ios-progress", LibCategory.IOS_CONTROLS, "Progress bar", "Прогресс", "Determinate", "С процентом", IosProgress),
        pi("ios-activity", LibCategory.IOS_CONTROLS, "Activity indicator", "Индикатор активности", "Spins in Play", "Крутится в режиме запуска", IosActivity),
        pi("ios-tabbar", LibCategory.IOS_BARS, "Tab bar", "Таб-бар", "Floating glass, with search", "Плавающее стекло, с поиском", IosTabBar),
        pi("ios-navbar", LibCategory.IOS_BARS, "Navigation bar", "Панель навигации", "Large title, glass buttons", "Большой заголовок, стеклянные кнопки", IosNavBar),
        pi("ios-navbar-inline", LibCategory.IOS_BARS, "Navigation bar · inline", "Панель навигации · в строке", "Title in the middle", "Заголовок по центру", IosNavBar, mapOf("style" to "inline", "title" to "Details", "actions" to "1")),
        pi("ios-toolbar", LibCategory.IOS_BARS, "Toolbar", "Тулбар", "Glass groups at the bottom", "Стеклянные группы внизу", IosToolbar),
        pi("ios-search", LibCategory.IOS_BARS, "Search field", "Поиск", "Glass, at the bottom", "Стекло, внизу", IosSearch),
        pi("ios-search-inline", LibCategory.IOS_BARS, "Search field · inline", "Поиск · в строке", "Under a title", "Под заголовком", IosSearch, mapOf("style" to "inline", "mic" to "true")),
        pi("ios-list", LibCategory.IOS_LISTS, "Settings list", "Список настроек", "Inset grouped, icons", "Сгруппированный, с иконками", IosList),
        pi("ios-list-toggles", LibCategory.IOS_LISTS, "List with switches", "Список с переключателями", "Each one flips", "Каждый переключается", IosList, mapOf("accessory" to "toggle", "rows" to "3", "header" to "Connections")),
        pi("ios-list-check", LibCategory.IOS_LISTS, "List · pick one", "Список · выбор", "A checkmark moves", "Галочка переезжает", IosList, mapOf("accessory" to "check", "icons" to "false", "rows" to "3", "footer" to "Choose how often to sync.")),
        pi("ios-textfield", LibCategory.IOS_LISTS, "Text field", "Поле ввода", "Type in Play", "Печатается в режиме запуска", IosTextField),
        pi("ios-picker", LibCategory.IOS_LISTS, "Wheel picker", "Колесо выбора", "Tap above or below", "Нажмите выше или ниже", IosPicker),
        pi("ios-datepicker", LibCategory.IOS_LISTS, "Calendar", "Календарь", "Pick a day, switch months", "Выбор дня, листание месяцев", IosDatePicker),
        pi("ios-alert", LibCategory.IOS_PRESENT, "Alert", "Алерт", "iOS 26 capsule buttons", "Кнопки-капсулы iOS 26", IosAlert),
        pi("ios-action-sheet", LibCategory.IOS_PRESENT, "Action sheet", "Меню действий", "From the bottom", "Снизу", IosActionSheet),
        pi("ios-menu", LibCategory.IOS_PRESENT, "Context menu", "Контекстное меню", "Glass, icons on the left", "Стекло, иконки слева", IosMenu),
        pi("ios-sheet", LibCategory.IOS_PRESENT, "Sheet", "Шторка", "Floating glass, ✕ and ✓", "Плавающее стекло, ✕ и ✓", IosSheet),
        pi("ios-notification", LibCategory.IOS_PRESENT, "Notification", "Уведомление", "Glass banner", "Стеклянный баннер", IosNotification),
    ) + IosStatic
}

// ------------------------------------------------------------------ Play mode

/** What a tap does to an iOS component (null: not an iOS one). */
internal fun tapIos(nodes: List<Node>, hit: PlayHit, w: Offset, fit: (List<Node>) -> List<Node>): TapOutcome? {
    val root = hit.root ?: return null
    val key = root.libKey ?: return null
    if (!key.startsWith("ios-")) return null
    val comp = componentFor(key)
    val p = (comp?.defaults ?: emptyMap()) + root.libProps
    fun set(vararg kv: Pair<String, String>) = TapOutcome(nodes.withComponentProps(root.id, p + kv, fit), consumed = true)
    fun hide() = TapOutcome(nodes.map { if (it.id == root.id) it.copy(visible = false) else it }, consumed = true)
    fun local(): Offset = Offset(w.x - root.x, w.y - root.y)
    fun named(n: String): Node? = (listOf(hit.unit) + chainUp(nodes, hit.unit, root)).firstOrNull { it.name == n }
    return when (key) {
        "ios-toggle" -> if (p["disabled"] == "true") TapOutcome(nodes, consumed = true) else set("on" to (p["on"] != "true").toString())
        "ios-slider" -> {
            val v = ((w.x - root.x) / root.w.coerceAtLeast(1f) * 100f).coerceIn(0f, 100f).roundToInt().toString()
            if (p["value"] == v) TapOutcome(nodes, consumed = true) else set("value" to v)
        }
        "ios-segmented" -> {
            val n = p.list("items", "Day,Week").size.coerceAtLeast(1)
            val i = ((w.x - root.x) / (root.w / n)).toInt().coerceIn(0, n - 1)
            set("selected" to (i + 1).toString())
        }
        "ios-stepper" -> {
            val s = nodes.firstOrNull { it.parentId == root.id && it.name == "Stepper" } ?: return TapOutcome(nodes)
            val v = p.int("value", 0)
            val nv = if (w.x < s.x + s.w / 2f) max(p.int("min", 0), v - 1) else min(p.int("max", 10), v + 1)
            if (nv == v) TapOutcome(nodes, consumed = true) else set("value" to nv.toString())
        }
        "ios-page-control" -> {
            val n = p.int("count", 5)
            val cur = p.int("selected", 1)
            val nv = if (w.x < root.x + root.w / 2f) max(1, cur - 1) else min(n, cur + 1)
            set("selected" to nv.toString())
        }
        "ios-tabbar" -> {
            val bar = nodes.firstOrNull { it.parentId == root.id && it.name == "Bar" } ?: return TapOutcome(nodes)
            if (w.x > bar.x + bar.w) return TapOutcome(nodes)
            val n = p.int("count", 4).coerceIn(2, 5)
            val i = ((w.x - bar.x - 4f) / ((bar.w - 8f) / n)).toInt().coerceIn(0, n - 1)
            set("selected" to (i + 1).toString())
        }
        "ios-navbar" -> if (p["back"] == "true" && local().x < 68f && local().y < 56f) TapOutcome(nodes, back = true, consumed = true) else TapOutcome(nodes)
        "ios-search", "ios-textfield" -> {
            val clear = named("Clear")
            if (clear != null && p["value"].orEmpty().isNotEmpty()) TapOutcome(nodes.withComponentProps(root.id, p + ("value" to ""), fit), edit = root.id, consumed = true)
            else TapOutcome(nodes, edit = root.id, consumed = true)
        }
        "ios-list" -> {
            val row = named("Row") ?: return TapOutcome(nodes)
            val rows = nodes.filter { it.parentId == row.parentId && it.name == "Row" }.sortedBy { it.y }
            val i = rows.indexOfFirst { it.id == row.id }
            when (p["accessory"]) {
                "check" -> set("selected" to (i + 1).toString())
                "toggle" -> {
                    val bits = p.list("on", "").map { it == "1" || it == "true" }.toMutableList()
                    while (bits.size <= i) bits += false
                    bits[i] = !bits[i]
                    set("on" to bits.joinToString(",") { if (it) "1" else "0" })
                }
                else -> TapOutcome(nodes)
            }
        }
        "ios-picker" -> {
            val n = p.list("items", "One").size
            val rowH = root.h / 7f
            val k = ((w.y - root.y) / rowH).toInt() - 3
            val cur = p.int("selected", 1)
            val nv = (cur + k).coerceIn(1, n)
            if (nv == cur) TapOutcome(nodes, consumed = true) else set("selected" to nv.toString())
        }
        "ios-datepicker" -> {
            if (named("Previous") != null || named("Next") != null) {
                var m = p.int("month", 12) + if (named("Next") != null) 1 else -1
                var y = p.int("year", 2026)
                if (m < 1) { m = 12; y-- }
                if (m > 12) { m = 1; y++ }
                return set("month" to m.toString(), "year" to y.toString(), "day" to min(p.int("day", 1), monthInfo(y, m).first).toString())
            }
            val date = nodes.filter { it.parentId == root.id && it.name == "Date" }.minByOrNull { (it.x + it.w / 2f - w.x).let { d -> d * d } + (it.y + it.h / 2f - w.y).let { d -> d * d } }
            val d = date?.text?.trim()?.toIntOrNull() ?: return TapOutcome(nodes)
            if (kotlin.math.abs(date.y + date.h / 2f - w.y) > 26f) return TapOutcome(nodes)
            set("day" to d.toString())
        }
        "ios-alert" -> if (named("Button") != null) hide() else TapOutcome(nodes, consumed = true)
        "ios-action-sheet" -> if (named("Action") != null || named("Cancel") != null) hide() else TapOutcome(nodes, consumed = true)
        "ios-menu" -> if (named("Item") != null) hide() else TapOutcome(nodes, consumed = true)
        "ios-sheet" -> if (named("Close") != null || named("Done") != null) hide() else TapOutcome(nodes)
        "ios-notification" -> hide()
        "ios-edit-menu" -> if (named("Action") != null) hide() else TapOutcome(nodes, consumed = true)
        else -> TapOutcome(nodes)
    }
}

/** [n] and its parents up to (not including) [root]. */
private fun chainUp(nodes: List<Node>, n: Node, root: Node): List<Node> {
    val byId = nodes.associateBy { it.id }
    val out = ArrayList<Node>()
    var c = n.parentId?.let { byId[it] }
    while (c != null && c.id != root.id) { out += c; c = c.parentId?.let { byId[it] } }
    return out
}

/** iOS press feedback: glass and filled buttons swell a little (Liquid Glass), rows and keys highlight, controls don't. */
internal fun iosSquish(hit: PlayHit): Pair<String, Float>? {
    val key = hit.root?.libKey ?: return null
    return when (key) {
        "ios-button" -> hit.root.id to 1.06f
        "ios-tabbar", "ios-navbar", "ios-toolbar", "ios-sheet" -> if (hit.unit.id != hit.root.id) hit.unit.id to 1.08f else null
        "ios-alert", "ios-action-sheet" -> if (hit.unit.id != hit.root.id) hit.unit.id to 0.97f else null
        else -> null
    }
}

/** The pressed highlight colour for iOS parts (null: none). */
internal fun iosHighlight(hit: PlayHit): Long? {
    val key = hit.root?.libKey ?: return null
    return when (key) {
        "ios-list", "ios-menu", "ios-action-sheet", "ios-keyboard" -> 0xFF000000L
        "ios-button" -> if ((componentFor(key)?.defaults.orEmpty() + hit.root.libProps)["style"] in setOf("glass", "plain", "gray", "tinted")) 0xFF000000L else 0xFFFFFFFFL
        "ios-alert", "ios-edit-menu", "ios-pulldown", "ios-date-compact" -> 0xFF000000L
        else -> null
    }
}

/** Frames of the iOS activity indicator's spin (8 steps a second). */
internal fun iosActivityStep(clock: Float): Int = ((clock * 10f).toInt()) % 8

/**
 * iOS 26: a touched switch knob or slider thumb swells into a lens of Liquid Glass (it refracts the
 * track under it) and settles back to solid white when let go.
 */
internal fun iosPressedLook(nodes: List<Node>, hit: PlayHit, p: Float): List<Node>? {
    val root = hit.root ?: return null
    if (root.libKey?.startsWith("ios-") != true) return null
    // Nothing else changes shape when pressed on iOS (no Material morph)
    val (name, grow) = when (root.libKey) { "ios-slider" -> "Handle" to 0.45f; "ios-toggle" -> "Knob" to 0.3f; else -> return nodes }
    val knob = nodes.firstOrNull { it.parentId == root.id && it.name == name } ?: return null
    val k = 1f + grow * p
    val nw = knob.w * k
    val nh = knob.h * k
    val a = (0xFF - (0xFF - 0x1A) * p).roundToInt().coerceIn(0, 255)
    val fx = if (p < 0.15f) knob.effects else listOf(
        Effect(EffectType.DROP_SHADOW, color = 0x1F000000L, y = 4f, blur = 14f),
        Effect(EffectType.GLASS, blur = 0f, refraction = 100f, depth = nh * 0.4f, dispersion = 45f, light = 90f),
    )
    return nodes.map {
        if (it.id != knob.id) it
        else it.copy(x = it.x - (nw - it.w) / 2f, y = it.y - (nh - it.h) / 2f, w = nw, h = nh, cornerRadius = nh / 2f, fills = listOf(Fill(withA(IOS.white, a))), effects = fx)
    }
}
