// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import app.maket.model.AutoLayout
import app.maket.model.LayoutAlign
import app.maket.model.LayoutDirection
import app.maket.model.scaled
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
/**
 * Liquid Glass as Kyant0/AndroidLiquidGlass's catalog sets it up: vibrancy, blur([blurDp]), lens([depth], [amount]),
 * Highlight.Default and Shadow.Default (24 radius, 4 down, black 10 %). Buttons: lens(12, 24), blur 2; bars: lens(24, 24), blur 8.
 */
fun iosGlass(clear: Boolean = false, depth: Float = 12f, amount: Float = 2f * depth, blurDp: Float = 2f): List<Effect> = listOf(
    Effect(EffectType.DROP_SHADOW, color = 0x1A000000L, y = 4f, blur = 24f),
    Effect(
        EffectType.GLASS,
        // A RenderEffect blur of radius r has σ ≈ 0.577 r + 0.5 px; our frost is 2σ
        blur = if (clear) 0.5f else 1.155f * blurDp + 0.35f,
        refraction = (amount / (2f * depth) * 100f).coerceIn(0f, 100f), depth = depth, dispersion = 0f, light = 100f,
    ),
)

/** Colours of glass parts in light or dark appearance (glass over dark content goes dark, with white content). */
private class Look(val dark: Boolean) {
    val label = if (dark) IOS.white else IOS.label
    val secondary = if (dark) 0x99EBEBF5L else IOS.secondaryLabel
    val glass = if (dark) 0x2E1C1C1EL else GLASS_FILL
    val panel = if (dark) 0xB31C1C1EL else 0xBFFFFFFFL
    val selection = if (dark) 0x33FFFFFFL else IOS.fill3
    val dotOn = if (dark) 0xFFFFFFFFL else 0xE6000000L
    val dotOff = if (dark) 0x66FFFFFFL else 0x4D000000L
}

private val appearanceProp = ChoiceProp("appearance", { tr("Appearance", "Оформление") }, listOf("light" to { tr("Light", "Светлое") }, "dark" to { tr("Dark", "Тёмное") }))
private fun Map<String, String>.look() = Look(this["appearance"] == "dark")

/** The fill on top of glass: white, mostly see-through ("regular" is a bit milkier than "clear"). */
private const val GLASS_FILL = 0x4DFFFFFFL
private const val GLASS_FILL_CLEAR = 0x14FFFFFFL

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
    text = text, fontSize = size, fontWeight = weight, font = FontKind.SANS, fontFamily = "SF Pro", fills = listOf(Fill(color)),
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

/** The iOS symbol each of the component glyphs uses (SF Symbols names, `.` → `_`). */
private val glyphSymbols = mapOf(
    "chevron.left" to "chevron_left", "chevron.right" to "chevron_right", "chevron.down" to "chevron_down", "chevron.up" to "chevron_up",
    "plus" to "plus", "minus" to "minus", "xmark" to "xmark", "checkmark" to "checkmark", "magnifyingglass" to "search",
    "mic" to "mic_fill", "ellipsis" to "ellipsis", "house" to "house_fill", "person" to "person_crop_circle_fill", "gear" to "gear",
    "heart" to "heart_fill", "star" to "star_fill", "bell" to "bell_fill", "share" to "square_arrow_up", "trash" to "trash",
    "info" to "info_circle", "photo" to "photo_fill", "music" to "music_note", "paperplane" to "paperplane_fill", "calendar" to "calendar",
    "bookmark" to "bookmark_fill", "folder" to "folder_fill", "message" to "bubble_left_fill", "clock" to "clock_fill",
    "compose" to "square_pencil", "play" to "play_fill", "pause" to "pause_fill", "location" to "location_fill", "wifi" to "wifi",
    "antenna" to "antenna_radiowaves_left_right", "speaker" to "speaker_2_fill", "moon" to "moon_fill", "hourglass" to "hourglass",
    "chevron.updown" to "chevron_up_chevron_down", "doc" to "doc_on_doc", "copy" to "doc_on_doc", "heart.outline" to "heart",
    "star.outline" to "star", "person.outline" to "person", "camera" to "camera_fill", "phone" to "phone_fill", "envelope" to "envelope_fill",
    "globe" to "globe", "lock" to "lock_fill", "cart" to "cart_fill", "bag" to "bag_fill",
)

/**
 * Draws a glyph in a [size] box at (x, y): the iOS symbol (filled path) when there is one, otherwise a stroked
 * stand-in. [kind] is a component glyph name ("chevron.left") or any symbol name ("house_fill").
 */
internal fun B.glyph(kind: String, x: Float, y: Float, parent: String?, color: Long, size: Float = 22f, weight: Float = 2f): String {
    val sym = glyphSymbols[kind] ?: kind.takeIf { IosSymbols.has(it) }?.let { IosSymbols.variant(it.removeSuffix("_fill"), it.endsWith("_fill")) }
    val p24 = sym?.let { IosSymbols.path24(it) }
    if (p24 != null) {
        val sp = Path()
        sp.addPath(p24)
        sp.transform(Matrix().apply { scale(size / 24f, size / 24f) })
        return path("Icon / ${sym.replace('_', '.')}", x, y, parent, sp, fill = color)
    }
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

/** The width the component is drawn at: the size it was stretched to, else its own width setting, else [d]. */
private fun Map<String, String>.wide(d: Float, min: Float = 40f): Float = (this["_w"]?.toFloatOrNull() ?: this["width"]?.toFloatOrNull() ?: d).coerceAtLeast(min)
private fun Map<String, String>.tall(d: Float, min: Float = 40f): Float = (this["_h"]?.toFloatOrNull() ?: this["height"]?.toFloatOrNull() ?: d).coerceAtLeast(min)

private fun row(gap: Float = 0f, padH: Float = 0f, padV: Float = 0f, justify: LayoutAlign = LayoutAlign.START, align: LayoutAlign = LayoutAlign.CENTER, hug: Boolean = false) =
    AutoLayout(direction = LayoutDirection.HORIZONTAL, gap = gap, paddingH = padH, paddingV = padV, align = align, hug = hug, justify = justify)

private fun column(gap: Float = 0f, padH: Float = 0f, padV: Float = 0f, justify: LayoutAlign = LayoutAlign.START, align: LayoutAlign = LayoutAlign.CENTER, hug: Boolean = false) =
    AutoLayout(direction = LayoutDirection.VERTICAL, gap = gap, paddingH = padH, paddingV = padV, align = align, hug = hug, justify = justify)

/** A box that keeps what is inside it exactly in its middle (auto layout, both axes centred). */
private fun B.cell(
    name: String, x: Float, y: Float, w: Float, h: Float, parent: String?, fill: Long? = null, radius: Float = 0f,
    effects: List<Effect> = emptyList(), gap: Float = 0f, padH: Float = 0f, justify: LayoutAlign = LayoutAlign.CENTER, stroke: StrokeStyle? = null, clip: Boolean = false,
): String = frame(name, x, y, w, h, parent, fill = fill, radius = radius, stroke = stroke, layout = row(gap = gap, padH = padH, justify = justify), effects = effects, clip = clip)

/** A text centred in a [w] × [h] box. */
private fun B.label(
    name: String, x: Float, y: Float, w: Float, h: Float, text: String, parent: String?, size: Float = 17f, weight: Int = 400,
    color: Long = IOS.label, align: TextAlignment = TextAlignment.CENTER, boxName: String = name,
): String {
    val c = cell(boxName, x, y, w, h, parent, justify = when (align) { TextAlignment.LEFT -> LayoutAlign.START; TextAlignment.RIGHT -> LayoutAlign.END; else -> LayoutAlign.CENTER })
    itext(if (boxName == name) "Label" else name, 0f, 0f, text, c, size, weight, color, width = w, align = align)
    return c
}

/** Uniform scale of a built component around its origin (for parts with a fixed iOS size that were stretched). */
private fun List<Node>.zoomed(o: Offset, k: Float): List<Node> = map { n ->
    fun px(v: Float) = o.x + (v - o.x) * k
    fun py(v: Float) = o.y + (v - o.y) * k
    n.copy(
        x = px(n.x), y = py(n.y), w = n.w * k, h = n.h * k, cornerRadius = n.cornerRadius * k, cornerRadii = n.cornerRadii.map { it * k },
        fontSize = n.fontSize * k, letterSpacing = n.letterSpacing * k, lineHeight = n.lineHeight * k,
        strokes = n.strokes.map { it.copy(width = it.width * k) },
        effects = n.effects.map { it.copy(x = it.x * k, y = it.y * k, blur = it.blur * k, spread = it.spread * k, depth = it.depth * k) },
        points = n.points.map { it.scaled(k, k) }, segs = n.segs.scaled(k, k),
        layout = n.layout?.let { it.copy(gap = it.gap * k, paddingH = it.paddingH * k, paddingV = it.paddingV * k) },
    )
}

/**
 * Every iOS component marks its root (so Material theming leaves Apple's colours alone). [fixed] parts have
 * one size on iOS (a switch, a stepper): stretched, they scale as a whole instead of distorting.
 */
private fun ios(
    id: String, title: () -> String, props: List<LibProp>, defaults: Map<String, String>,
    visibleIf: (LibProp, Map<String, String>) -> Boolean = { _, _ -> true }, fixed: Boolean = false,
    build: B.(Map<String, String>) -> Unit,
) = ParamComponent(id, title, props, defaults, visibleIf) { v ->
    build(v)
    if (nodes.isNotEmpty()) {
        nodes[0] = nodes[0].copy(libKey = id)
        val sw = v["_w"]?.toFloatOrNull()
        val sh = v["_h"]?.toFloatOrNull()
        if (fixed && (sw != null || sh != null)) {
            val r = nodes[0]
            val k = min(sw?.let { it / r.w } ?: Float.MAX_VALUE, sh?.let { it / r.h } ?: Float.MAX_VALUE).coerceIn(0.25f, 8f)
            if (k != 1f) {
                val z = nodes.zoomed(Offset(r.x, r.y), k)
                nodes.clear(); nodes.addAll(z)
            }
        }
    }
}

private val glyphOptions = listOf(
    "plus", "xmark", "checkmark", "ellipsis", "share", "heart", "star", "bookmark", "trash", "compose", "magnifyingglass", "gear",
    "person", "bell", "paperplane", "message", "phone", "envelope", "camera", "photo", "play", "pause", "music", "mic", "location",
    "calendar", "clock", "folder", "doc", "lock", "globe", "cart", "bag", "info", "chevron.left", "chevron.right", "chevron.down", "chevron.up",
).map { it to glyphTitle(it) }

private val knobShadow = listOf(
    Effect(EffectType.DROP_SHADOW, color = 0x1F000000L, y = 3f, blur = 8f),
    Effect(EffectType.DROP_SHADOW, color = 0x0F000000L, y = 1f, blur = 1.5f),
)

/** The iOS 26 switch drawn at (x, y): 64 × 28 track, 38 × 24 capsule knob. */
internal fun B.iosSwitch(x: Float, y: Float, parent: String?, on: Boolean, tint: Long = IOS.green, name: String = "Toggle"): String {
    val f = frame(name, x, y, 64f, 28f, parent, fill = if (on) tint else IOS.fill2, radius = 14f)
    node(Node(newId(), NodeType.RECT, "Knob", null, 0f, 0f, 38f, 24f, cornerRadius = 12f, fills = listOf(Fill(IOS.white)), effects = knobShadow), if (on) 24f else 2f, 2f, f)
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
    val size = v["size"] ?: "medium"
    val style = v["style"] ?: "glass"
    val lk = v.look()
    val iconOnly = v.on("iconOnly")
    val glassy = style == "glass" || style == "prominent"
    val h = when (size) { "small" -> 28f; "large" -> 50f; else -> 34f }
    val fs = when (size) { "small" -> 15f; else -> 17f }
    val ph = when (size) { "small" -> 12f; "large" -> 20f; else -> 16f }
    val (bg, fg, fx) = when (style) {
        "prominent" -> Triple(withA(tint, 0xE6), IOS.white, iosGlass())
        "filled" -> Triple(tint, IOS.white, emptyList())
        "tinted" -> Triple(withA(tint, 0x26), tint, emptyList())
        "gray" -> Triple(if (lk.dark) 0x3D767680L else IOS.fill3, tint, emptyList())
        "plain" -> Triple(null, tint, emptyList())
        else -> Triple(lk.glass, if (v["tint"] == null || v["tint"] == "blue") lk.label else tint, iosGlass())
    }
    val weight = if (style == "prominent" || style == "filled" || size == "large") 600 else 500
    val ic = when (size) { "small" -> 16f; "large" -> 22f; else -> 19f }
    if (iconOnly) {
        // Bar buttons: glass circles a touch bigger than capsules of the same size
        val d0 = if (glassy) when (size) { "small" -> 36f; "large" -> 56f; else -> 44f } else h
        val d = v["_w"]?.toFloatOrNull()?.let { w -> min(w, v["_h"]?.toFloatOrNull() ?: w) } ?: d0
        val f = cell(tr("Button", "Кнопка"), 0f, 0f, d, d, null, fill = bg, radius = d / 2f, effects = fx)
        glyph(v["icon"] ?: "plus", 0f, 0f, f, fg, ic * (d / d0) * (if (glassy) 1.15f else 1f))
    } else {
        val w = v["_w"]?.toFloatOrNull()
        val hh = v["_h"]?.toFloatOrNull()?.coerceAtLeast(20f) ?: h
        val f = frame(
            tr("Button", "Кнопка"), 0f, 0f, w ?: 10f, hh, fill = bg, radius = hh / 2f, effects = fx,
            // Hugs its label until stretched; then the label stays in the middle
            layout = row(gap = 6f, padH = ph, justify = LayoutAlign.CENTER, hug = false).let { if (w == null) it.copy(hug = true, paddingV = (hh - fs * 1.2f) / 2f) else it },
        )
        if (v.on("showIcon")) glyph(v["icon"] ?: "plus", 0f, 0f, f, fg, ic)
        itext("Label", 0f, 0f, v["label"].orEmpty().ifBlank { "Button" }, f, fs, weight, fg)
    }
}

val IosToggle = ios(
    "ios-toggle", t("iOS switch", "Переключатель iOS"),
    listOf(ToggleProp("on", t("On", "Включён")), ChoiceProp("tint", t("Tint", "Цвет"), listOf("green" to t("Green", "Зелёный")) + tints), ToggleProp("disabled", t("Disabled", "Недоступен"))),
    mapOf("on" to "true", "tint" to "green", "disabled" to "false"),
    fixed = true,
) { v ->
    iosSwitch(0f, 0f, null, v.on("on"), tintOf(v["tint"], IOS.green), tr("Switch", "Переключатель"))
    if (v.on("disabled")) nodes[0] = nodes[0].copy(opacity = 0.4f)
}

val IosSlider = ios(
    "ios-slider", t("iOS slider", "Слайдер iOS"),
    listOf(NumberProp("value", t("Value", "Значение"), 0f, 100f, "%"), NumberProp("width", t("Width", "Ширина"), 120f, 900f), ChoiceProp("tint", t("Tint", "Цвет"), tints)),
    mapOf("value" to "40", "width" to "300", "tint" to "blue"),
) { v ->
    val w = v.wide(300f, 80f)
    val value = v.num("value", 40f).coerceIn(0f, 100f) / 100f
    val f = frame(tr("Slider", "Слайдер"), 0f, 0f, w, 28f)
    rect("Track", 0f, 11f, w, 6f, f, IOS.fill, 3f)
    val kx = value * (w - 38f)
    rect("Fill", 0f, 11f, max(6f, kx + 19f), 6f, f, tintOf(v["tint"]), 3f)
    node(Node(newId(), NodeType.RECT, "Handle", null, 0f, 0f, 38f, 24f, cornerRadius = 12f, fills = listOf(Fill(IOS.white)), effects = knobShadow), kx, 2f, f)
}

val IosSegmented = ios(
    "ios-segmented", t("iOS segmented control", "Сегменты iOS"),
    listOf(TextProp("items", t("Segments (comma separated)", "Сегменты (через запятую)")), NumberProp("selected", t("Selected", "Выбран"), 1f, 6f), NumberProp("width", t("Width", "Ширина"), 120f, 900f)),
    mapOf("items" to "Day,Week,Month,Year", "selected" to "1", "width" to "360"),
) { v ->
    val items = v.list("items", "Day,Week,Month,Year").take(6).ifEmpty { listOf("One", "Two") }
    val n = items.size
    val w = v.wide(360f, 60f * n)
    val sel = (v.int("selected", 1) - 1).coerceIn(0, n - 1)
    val h = 36f
    val f = frame(tr("Segmented control", "Сегменты"), 0f, 0f, w, h, fill = IOS.fill3, radius = h / 2f)
    val sw = (w - 4f) / n
    node(Node(newId(), NodeType.RECT, "Selection", null, 0f, 0f, sw, h - 4f, cornerRadius = (h - 4f) / 2f, fills = listOf(Fill(IOS.white)), effects = knobShadow), 2f + sel * sw, 2f, f)
    for (i in 0 until n - 1) if (i != sel && i + 1 != sel) rect("Divider", 2f + (i + 1) * sw - 0.5f, 10f, 1f, h - 20f, f, IOS.separator)
    items.forEachIndexed { i, s ->
        val seg = cell("Segment", 2f + i * sw, 2f, sw, h - 4f, f, padH = 6f)
        itext("Label", 0f, 0f, s, seg, 14f, if (i == sel) 600 else 500, IOS.label, width = sw - 12f, align = TextAlignment.CENTER)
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
    val caption = v["label"].orEmpty()
    val sw = 94f
    val w = if (caption.isBlank()) sw else v.wide(280f, sw + 60f)
    val f = frame(tr("Stepper", "Степпер"), 0f, 0f, w, 32f)
    if (caption.isNotBlank()) label("Value", 0f, 0f, w - sw - 12f, 32f, "$caption: $value", f, 17f, 400, IOS.label, TextAlignment.LEFT)
    val s = frame("Stepper", w - sw, 0f, sw, 32f, f, fill = IOS.fill3, radius = 16f, clip = true)
    val minus = cell("Minus", 0f, 0f, sw / 2f, 32f, s)
    glyph("minus", 0f, 0f, minus, if (value <= lo) IOS.gray3 else IOS.label, 18f)
    rect("Divider", sw / 2f - 0.5f, 8f, 1f, 16f, s, IOS.separator)
    val plus = cell("Plus", sw / 2f, 0f, sw / 2f, 32f, s)
    glyph("plus", 0f, 0f, plus, if (value >= hi) IOS.gray3 else IOS.label, 18f)
}

val IosPageControl = ios(
    "ios-page-control", t("iOS page control", "Точки страниц iOS"),
    listOf(NumberProp("count", t("Pages", "Страниц"), 2f, 10f), NumberProp("selected", t("Current", "Текущая"), 1f, 10f), ToggleProp("glass", t("Glass capsule", "Стеклянная капсула")), appearanceProp),
    mapOf("count" to "5", "selected" to "1", "glass" to "true", "appearance" to "light"),
    fixed = true,
) { v ->
    val n = v.int("count", 5).coerceIn(2, 10)
    val sel = (v.int("selected", 1) - 1).coerceIn(0, n - 1)
    val lk = v.look()
    val w = n * 8f + (n - 1) * 9f + 24f
    val f = frame(tr("Page control", "Точки страниц"), 0f, 0f, w, 26f, fill = if (v.on("glass")) lk.glass else null, radius = 13f, effects = if (v.on("glass")) iosGlass(clear = true, depth = 8f) else emptyList())
    for (i in 0 until n) dot("Page", 12f + i * 17f, 9f, 8f, f, if (i == sel) lk.dotOn else lk.dotOff)
}

val IosProgress = ios(
    "ios-progress", t("iOS progress bar", "Прогресс iOS"),
    listOf(NumberProp("value", t("Value", "Значение"), 0f, 100f, "%"), NumberProp("width", t("Width", "Ширина"), 40f, 900f), ChoiceProp("tint", t("Tint", "Цвет"), tints)),
    mapOf("value" to "60", "width" to "300", "tint" to "blue"),
) { v ->
    val w = v.wide(300f, 20f)
    val f = frame(tr("Progress", "Прогресс"), 0f, 0f, w, 6f, fill = IOS.fill, radius = 3f, clip = true)
    rect("Progress", 0f, 0f, max(6f, w * v.num("value", 60f).coerceIn(0f, 100f) / 100f), 6f, f, tintOf(v["tint"]), 3f)
}

val IosActivity = ios(
    "ios-activity", t("iOS activity indicator", "Индикатор активности iOS"),
    listOf(ChoiceProp("size", t("Size", "Размер"), listOf("medium" to t("Medium", "Средний"), "large" to t("Large", "Большой")))),
    mapOf("size" to "medium"),
    fixed = true,
) { v ->
    val d = if (v["size"] == "large") 36f else 20f
    val f = frame(tr("Activity indicator", "Индикатор активности"), 0f, 0f, d, d)
    val len = d * 0.28f
    val wid = d * 0.09f
    for (i in 0 until 8) {
        val a = i * 45f
        val alpha = (0xFF - i * 0x1A).coerceAtLeast(0x40)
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
    listOf(NumberProp("count", t("Tabs", "Вкладок"), 2f, 5f), NumberProp("selected", t("Selected", "Выбрана"), 1f, 5f), ToggleProp("search", t("Search button", "Кнопка поиска")), ChoiceProp("tint", t("Tint", "Цвет"), tints), appearanceProp, TextProp("badges", t("Badges by tab (comma separated, e.g. ,3,,•)", "Бейджи по вкладкам (через запятую, напр. ,3,,•)")), NumberProp("width", t("Screen width", "Ширина экрана"), 320f, 1366f)),
    mapOf("count" to "4", "selected" to "1", "search" to "true", "tint" to "blue", "appearance" to "light", "width" to "402", "badges" to ",3"),
) { v ->
    val sw = v.wide(402f, 280f)
    val n = v.int("count", 4).coerceIn(2, 5)
    val sel = (v.int("selected", 1) - 1).coerceIn(0, n - 1)
    val tint = tintOf(v["tint"])
    val search = v.on("search")
    val lk = v.look()
    val h = 62f
    val root = frame(tr("Tab bar", "Таб-бар"), 0f, 0f, sw, h)
    val bw = sw - 42f - if (search) h + 12f else 0f
    val bar = frame("Bar", 21f, 0f, bw, h, root, fill = lk.glass, radius = h / 2f, effects = iosGlass(depth = 24f, amount = 24f, blurDp = 8f))
    val iw = (bw - 8f) / n
    node(Node(newId(), NodeType.RECT, "Selection", null, 0f, 0f, iw, h - 8f, cornerRadius = (h - 8f) / 2f, fills = listOf(Fill(lk.selection))), 4f + sel * iw, 4f, bar)
    for (i in 0 until n) {
        val (g, en) = tabGlyphs[i % tabGlyphs.size]
        val c = if (i == sel) tint else lk.label
        val tab = frame("Tab", 4f + i * iw, 4f, iw, h - 8f, bar, layout = column(gap = 1f, justify = LayoutAlign.CENTER))
        glyph(g, 0f, 0f, tab, c, 26f)
        itext("Label", 0f, 0f, tabTitle(en), tab, min(10f, (iw - 4f) / (tabTitle(en).length * 0.6f)).coerceAtLeast(7f), if (i == sel) 600 else 500, c, width = iw - 4f, align = TextAlignment.CENTER)
        // Any tab can carry a badge (older files: one "badge", on the second tab); "•" is a dot without a number
        val badges = v["badges"]?.split(',')?.map { it.trim() } ?: listOf("", v["badge"].orEmpty())
        val badge = badges.getOrNull(i).orEmpty()
        if (badge.isNotBlank()) {
            // Floats over the icon (outside the tab's layout, so nothing shifts)
            val dot = badge == "•" || badge == "."
            val bdw = if (dot) 10f else max(18f, 8f + badge.length * 8f)
            val b = cell("Badge", 4f + i * iw + iw / 2f + 6f, if (dot) 8f else 5f, bdw, if (dot) 10f else 18f, bar, fill = IOS.red, radius = if (dot) 5f else 9f)
            if (!dot) itext("Count", 0f, 0f, badge, b, 12f, 600, IOS.white, width = bdw, align = TextAlignment.CENTER)
        }
    }
    if (search) {
        val s = cell("Search", sw - 21f - h, 0f, h, h, root, fill = lk.glass, radius = h / 2f, effects = iosGlass())
        glyph("magnifyingglass", 0f, 0f, s, lk.label, 26f)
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
        NumberProp("width", t("Screen width", "Ширина экрана"), 320f, 1366f),
    ),
    mapOf("title" to "Library", "style" to "large", "back" to "true", "actions" to "2", "appearance" to "light", "width" to "402"),
) { v ->
    val sw = v.wide(402f, 280f)
    val large = v["style"] != "inline"
    val lk = v.look()
    val f = frame(tr("Navigation bar", "Панель навигации"), 0f, 0f, sw, if (large) 104f else 56f)
    if (v.on("back")) {
        val b = cell("Back", 16f, 6f, 44f, 44f, f, fill = lk.glass, radius = 22f, effects = iosGlass())
        glyph("chevron.left", 0f, 0f, b, lk.label, 22f)
    }
    val na = v.int("actions", 2).coerceIn(0, 3)
    if (na > 0) {
        val gw = na * 44f
        val g = frame("Actions", sw - 16f - gw, 6f, gw, 44f, f, fill = lk.glass, radius = 22f, effects = iosGlass(), layout = row())
        val icons = listOf("ellipsis", "share", "plus")
        for (i in 0 until na) {
            val a = cell("Action", 0f, 0f, 44f, 44f, g)
            glyph(icons[na - 1 - i], 0f, 0f, a, lk.label, 22f)
        }
    }
    val title = v["title"].orEmpty()
    if (large) label("Title", 16f, 58f, sw - 32f, 42f, title, f, 34f, 700, lk.label, TextAlignment.LEFT)
    else label("Title", 76f, 6f, sw - 152f, 44f, title, f, 17f, 600, lk.label)
}

val IosToolbar = ios(
    "ios-toolbar", t("iOS toolbar", "Тулбар iOS"),
    listOf(NumberProp("count", t("Buttons in the middle group", "Кнопок в группе"), 1f, 5f), ToggleProp("compose", t("Separate action on the right", "Отдельное действие справа")), appearanceProp, NumberProp("width", t("Screen width", "Ширина экрана"), 320f, 1366f)),
    mapOf("count" to "3", "compose" to "true", "appearance" to "light", "width" to "402"),
) { v ->
    val sw = v.wide(402f, 280f)
    val n = v.int("count", 3).coerceIn(1, 5)
    val lk = v.look()
    val f = frame(tr("Toolbar", "Тулбар"), 0f, 0f, sw, 48f)
    val left = cell("Group", 16f, 0f, 48f, 48f, f, fill = lk.glass, radius = 24f, effects = iosGlass())
    glyph("ellipsis", 0f, 0f, left, lk.label, 22f)
    val gw = n * 48f
    val mid = frame("Group", (sw - gw) / 2f, 0f, gw, 48f, f, fill = lk.glass, radius = 24f, effects = iosGlass(), layout = row())
    val icons = listOf("share", "heart.outline", "bookmark", "trash", "info")
    for (i in 0 until n) {
        val b = cell("Item", 0f, 0f, 48f, 48f, mid)
        glyph(icons[i], 0f, 0f, b, lk.label, 22f)
    }
    if (v.on("compose")) {
        val r = cell("Group", sw - 64f, 0f, 48f, 48f, f, fill = withA(IOS.blue, 0xE6), radius = 24f, effects = iosGlass())
        glyph("compose", 0f, 0f, r, IOS.white, 22f)
    }
}

val IosSearch = ios(
    "ios-search", t("iOS search field", "Поиск iOS"),
    listOf(
        ChoiceProp("style", t("Style", "Стиль"), listOf("glass" to t("Glass, at the bottom", "Стекло, внизу"), "inline" to t("Inline", "В строке"))),
        TextProp("value", t("Text", "Текст")), TextProp("placeholder", t("Placeholder", "Подсказка")), ToggleProp("mic", t("Dictation", "Диктовка")),
        appearanceProp, NumberProp("width", t("Width", "Ширина"), 120f, 1200f),
    ),
    mapOf("style" to "glass", "value" to "", "placeholder" to "Search", "mic" to "true", "appearance" to "light", "width" to "370"),
) { v ->
    val w = v.wide(370f, 120f)
    val glass = v["style"] != "inline"
    val h = if (glass) 48f else 36f
    val lk = v.look()
    val gs = if (glass) 20f else 17f
    val value = v["value"].orEmpty()
    val mic = v.on("mic") && value.isEmpty()
    val clear = value.isNotEmpty()
    val f = frame(
        tr("Search field", "Поиск"), 0f, 0f, w, h, fill = if (glass) lk.glass else if (lk.dark) 0x3D767680L else IOS.fill3, radius = h / 2f,
        effects = if (glass) iosGlass() else emptyList(), layout = row(gap = 6f, padH = if (glass) 16f else 10f), clip = true,
    )
    glyph("magnifyingglass", 0f, 0f, f, lk.secondary, gs)
    val tw = w - (if (glass) 32f else 20f) - gs - 6f - (if (mic || clear) gs + 6f else 0f)
    if (value.isEmpty()) itext("Placeholder", 0f, 0f, v["placeholder"].orEmpty().ifBlank { tr("Search", "Поиск") }, f, 17f, 400, lk.secondary, width = tw)
    else itext("Value", 0f, 0f, oneLine(value, tw), f, 17f, 400, lk.label, width = tw)
    if (mic) glyph("mic", 0f, 0f, f, lk.secondary, gs)
    if (clear) {
        val c = cell("Clear", 0f, 0f, 18f, 18f, f, fill = 0x993C3C43L, radius = 9f)
        glyph("xmark", 0f, 0f, c, IOS.white, 10f)
    }
}

val IosTextField = ios(
    "ios-textfield", t("iOS text field", "Поле ввода iOS"),
    listOf(TextProp("value", t("Text", "Текст")), TextProp("placeholder", t("Placeholder", "Подсказка")), NumberProp("width", t("Width", "Ширина"), 100f, 1200f)),
    mapOf("value" to "", "placeholder" to "Name", "width" to "370"),
) { v ->
    val w = v.wide(370f, 100f)
    val value = v["value"].orEmpty()
    val clear = value.isNotEmpty() && v["state"] == "focused"
    val f = frame(tr("Text field", "Поле ввода"), 0f, 0f, w, 52f, fill = IOS.white, radius = 26f, stroke = StrokeStyle(0x1F000000L, 1f, align = 1), layout = row(gap = 8f, padH = 20f), clip = true)
    val tw = w - 40f - if (clear) 26f else 0f
    if (value.isEmpty()) itext("Placeholder", 0f, 0f, v["placeholder"].orEmpty().ifBlank { tr("Name", "Имя") }, f, 17f, 400, IOS.tertiaryLabel, width = tw)
    else itext("Value", 0f, 0f, oneLine(value, tw), f, 17f, 400, IOS.label, width = tw)
    if (clear) {
        val c = cell("Clear", 0f, 0f, 18f, 18f, f, fill = 0x4D3C3C43L, radius = 9f)
        glyph("xmark", 0f, 0f, c, IOS.white, 10f)
    }
}

/**
 * What a one-line iOS field shows of [text] in [width] points at 17 pt: all of it if it fits, else its end (the
 * caret's side), like a field scrolled to where you type — never a second line that would stretch the field.
 */
private fun oneLine(text: String, width: Float): String {
    val firstLine = text.substringAfterLast('\n')
    val fits = (width / 8.6f).toInt().coerceAtLeast(4)
    return if (firstLine.length <= fits) firstLine else "…" + firstLine.takeLast(fits - 1)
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
        NumberProp("width", t("Screen width", "Ширина экрана"), 320f, 1366f),
    ),
    mapOf("rows" to "4", "accessory" to "detail", "icons" to "true", "header" to "", "footer" to "", "selected" to "1", "on" to "1,0,1,0,1,0,1,0", "width" to "402"),
    visibleIf = { p, v -> when (p.key) { "selected" -> v["accessory"] == "check"; "on" -> v["accessory"] == "toggle"; else -> true } },
) { v ->
    val sw = v.wide(402f, 280f)
    val n = v.int("rows", 4).coerceIn(1, 8)
    val acc = v["accessory"] ?: "detail"
    val icons = v.on("icons")
    val header = v["header"].orEmpty()
    val footer = v["footer"].orEmpty()
    val rowH = 52f
    val rw = sw - 32f
    // Everything stacks by auto layout: rows can be hidden, deleted or duplicated by hand and the list closes up / grows
    val root = frame(tr("List", "Список"), 0f, 0f, sw, 10f, fill = IOS.grouped, layout = column(gap = 6f, padH = 16f, padV = 14f, align = LayoutAlign.START, hug = true))
    if (header.isNotBlank()) {
        val hc = cell("Header", 0f, 0f, rw, 30f, root, padH = 16f, justify = LayoutAlign.START)
        itext("Label", 0f, 0f, header, hc, 15f, 600, IOS.label, width = rw - 32f)
    }
    val sec = frame("Section", 0f, 0f, rw, 10f, root, fill = IOS.white, radius = 26f, clip = true, layout = column(align = LayoutAlign.START, hug = true))
    val onBits = v.list("on", "1,0,1,0").map { it == "1" || it == "true" }
    val sel = (v.int("selected", 1) - 1)
    val rows = settingsRows
    val textX = if (icons) 58f else 16f
    val accW = when (acc) { "chevron" -> 14f; "detail" -> 14f; "toggle" -> 64f; "check" -> 20f; else -> 0f }
    for (i in 0 until n) {
        val r = rows[i % rows.size]
        // A narrow list gives the value only what it needs, so the name has room
        val detailW = if (acc == "detail") min(120f, max(r.detail.length * 9.6f + 4f, rw - 250f)) else 0f
        val rowF = frame("Row", 0f, i * rowH, rw, rowH, sec, layout = row(gap = 12f, padH = 16f))
        if (icons) {
            val ic = cell("Icon", 0f, 0f, 30f, 30f, rowF, fill = r.color, radius = 8f)
            glyph(r.icon, 0f, 0f, ic, IOS.white, 19f)
        }
        val titleW = rw - 32f - (if (icons) 42f else 0f) - (if (accW > 0f) accW + 12f else 0f) - (if (detailW > 0f) detailW + 8f else 0f)
        itext("Title", 0f, 0f, r.title, rowF, 17f, 400, IOS.label, width = titleW)
        if (acc == "detail") itext("Detail", 0f, 0f, r.detail, rowF, 17f, 400, IOS.secondaryLabel, width = detailW, align = TextAlignment.RIGHT)
        when (acc) {
            "chevron", "detail" -> glyph("chevron.right", 0f, 0f, rowF, IOS.gray3, 14f)
            "toggle" -> iosSwitch(0f, 0f, rowF, onBits.getOrElse(i) { false })
            "check" -> if (i == sel) glyph("checkmark", 0f, 0f, rowF, IOS.blue, 18f) else frame("Space", 0f, 0f, 20f, 20f, rowF)
        }
        // The separator belongs to its row (a copy of the row brings one) and ignores the row's layout
        rect("Separator", textX, rowH - 0.5f, rw - textX, 0.5f, rowF, IOS.separator)
        nodes[nodes.lastIndex] = nodes.last().copy(absolute = true, visible = i < n - 1)
    }
    if (footer.isNotBlank()) {
        val fc = cell("Footer", 0f, 0f, rw, 34f, root, padH = 16f, justify = LayoutAlign.START)
        itext("Label", 0f, 0f, footer, fc, 13f, 400, IOS.secondaryLabel, width = rw - 32f)
    }
}

val IosPicker = ios(
    "ios-picker", t("iOS wheel picker", "Колесо выбора iOS"),
    listOf(TextProp("items", t("Options (comma separated)", "Варианты (через запятую)")), NumberProp("selected", t("Selected", "Выбран"), 1f, 30f), NumberProp("width", t("Width", "Ширина"), 120f, 900f)),
    mapOf("items" to "Small,Medium,Large,Extra Large,Huge,Gigantic", "selected" to "3", "width" to "320"),
) { v ->
    val items = v.list("items", "One,Two,Three").ifEmpty { listOf("—") }
    val w = v.wide(320f, 100f)
    val sel = (v.int("selected", 1) - 1).coerceIn(0, items.lastIndex)
    val rowH = 34f
    val f = frame(tr("Picker", "Колесо выбора"), 0f, 0f, w, rowH * 7f, fill = IOS.white, radius = 26f, clip = true)
    rect("Selection", 8f, rowH * 3f, w - 16f, rowH, f, IOS.fill4, 10f)
    // Where the wheel is (in rows; fractional while it spins in Play mode)
    val c = v["_c"]?.toFloatOrNull() ?: sel.toFloat()
    val mid = c.roundToInt()
    for (i in mid - 4..mid + 4) {
        if (i !in items.indices) continue
        val k = i - c
        val d = kotlin.math.abs(k)
        if (d > 3.6f) continue
        val size = (22f - 2f * d).coerceAtLeast(15f)
        val col = withA(IOS.label, (255f - 76f * d).coerceAtLeast(40f).roundToInt())
        label("Option", 0f, rowH * (3f + k), w, rowH, items[i], f, size, if (d < 0.5f) 500 else 400, col)
    }
}

private val monthsEn = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
private val monthsRu = listOf("Январь", "Февраль", "Март", "Апрель", "Май", "Июнь", "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь")

/** Days in [month] (1..12) of [year], and the weekday (0 = Sunday) of its first day. */
internal fun monthInfo(year: Int, month: Int): Pair<Int, Int> {
    val leap = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0
    val days = when (month) { 2 -> if (leap) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }
    val m = if (month < 3) month + 12 else month
    val y = if (month < 3) year - 1 else year
    val h = (1 + (13 * (m + 1)) / 5 + y + y / 4 - y / 100 + y / 400) % 7 // 0 = Saturday
    return days to (h + 6) % 7
}

val IosDatePicker = ios(
    "ios-datepicker", t("iOS calendar", "Календарь iOS"),
    listOf(NumberProp("year", t("Year", "Год"), 1900f, 2100f), NumberProp("month", t("Month", "Месяц"), 1f, 12f), NumberProp("day", t("Selected day", "Выбранный день"), 1f, 31f), ChoiceProp("tint", t("Tint", "Цвет"), tints), NumberProp("width", t("Width", "Ширина"), 280f, 900f)),
    mapOf("year" to "2026", "month" to "12", "day" to "14", "tint" to "blue", "width" to "360"),
) { v ->
    val year = v.int("year", 2026)
    val month = v.int("month", 12).coerceIn(1, 12)
    val (days, first) = monthInfo(year, month)
    val day = v.int("day", 14).coerceIn(1, days)
    val tint = tintOf(v["tint"])
    val w = v.wide(360f, 280f)
    val cellW = (w - 24f) / 7f
    val cellH = 46f
    val rows = (first + days + 6) / 7
    val f = frame(tr("Calendar", "Календарь"), 0f, 0f, w, 94f + rows * cellH + 10f, fill = IOS.white, radius = 26f)
    val ru = app.maket.ui.I18n.language == app.maket.ui.AppLanguage.RU
    val mname = if (ru) monthsRu[month - 1] else monthsEn[month - 1]
    val head = frame("Month", 16f, 12f, 10f, 36f, f, layout = row(gap = 6f, hug = true))
    itext("Label", 0f, 0f, "$mname $year", head, 17f, 600, IOS.label)
    glyph("chevron.right", 0f, 0f, head, tint, 13f)
    val prev = cell("Previous", w - 92f, 10f, 40f, 40f, f)
    glyph("chevron.left", 0f, 0f, prev, tint, 20f)
    val next = cell("Next", w - 48f, 10f, 40f, 40f, f)
    glyph("chevron.right", 0f, 0f, next, tint, 20f)
    val wd = if (ru) listOf("ВС", "ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ") else listOf("SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT")
    wd.forEachIndexed { i, s -> label("Weekday", 12f + i * cellW, 56f, cellW, 22f, s, f, 13f, 600, IOS.tertiaryLabel) }
    for (d in 1..days) {
        val idx = first + d - 1
        val cx = 12f + (idx % 7) * cellW
        val cy = 86f + (idx / 7) * cellH
        val selected = d == day
        val dc = cell("Date", cx, cy, cellW, cellH, f)
        val disc = cell("Day", 0f, 0f, 44f, 44f, dc, fill = if (selected) withA(tint, 0x1F) else null, radius = 22f)
        itext("Label", 0f, 0f, "$d", disc, 20f, if (selected) 600 else 400, if (selected) tint else IOS.label, width = 44f, align = TextAlignment.CENTER)
    }
}

// ------------------------------------------------------------------ presentation

val IosAlert = ios(
    "ios-alert", t("iOS alert", "Алерт iOS"),
    listOf(TextProp("title", t("Title", "Заголовок")), TextProp("message", t("Message", "Сообщение")), NumberProp("buttons", t("Buttons", "Кнопок"), 1f, 3f), ToggleProp("destructive", t("Destructive action", "Опасное действие")), TextProp("action", t("Action", "Действие")), NumberProp("width", t("Width", "Ширина"), 240f, 600f)),
    mapOf("title" to "Allow notifications?", "message" to "Get alerts about new messages and updates.", "buttons" to "2", "destructive" to "false", "action" to "Allow", "width" to "300"),
) { v ->
    val nb = v.int("buttons", 2).coerceIn(1, 3)
    val w = v.wide(300f, 240f)
    val inner = w - 40f
    val f = frame(tr("Alert", "Алерт"), 0f, 0f, w, 10f, fill = 0xF7FFFFFFL, radius = 34f,
        effects = listOf(Effect(EffectType.DROP_SHADOW, color = 0x33000000L, y = 12f, blur = 60f)),
        layout = column(gap = 6f, padH = 20f, padV = 22f, align = LayoutAlign.START, hug = true))
    itext("Title", 0f, 0f, v["title"].orEmpty(), f, 17f, 600, IOS.label, width = inner)
    val msg = v["message"].orEmpty()
    if (msg.isNotBlank()) itext("Message", 0f, 0f, msg, f, 15f, 400, IOS.label, width = inner)
    frame("Space", 0f, 0f, inner, 10f, f)
    val action = v["action"].orEmpty().ifBlank { "OK" }
    val labels = when (nb) { 1 -> listOf(action); 2 -> listOf(tr("Cancel", "Отмена"), action); else -> listOf(action, tr("Later", "Позже"), tr("Cancel", "Отмена")) }
    val stacked = nb != 2
    val group = frame("Buttons", 0f, 0f, inner, 10f, f, layout = if (stacked) column(gap = 8f, hug = true) else row(gap = 8f, hug = true))
    labels.forEachIndexed { i, l ->
        val primary = nb == 1 || (nb == 2 && i == 1) || (nb == 3 && i == 0)
        val danger = primary && v.on("destructive")
        val bg = when { danger -> IOS.red; primary -> IOS.blue; else -> IOS.fill3 }
        val fg = if (primary) IOS.white else IOS.label
        val bw = if (stacked) inner else (inner - 8f) / 2f
        val b = cell("Button", 0f, 0f, bw, 48f, group, fill = bg, radius = 24f, padH = 10f)
        itext("Label", 0f, 0f, l, b, 17f, if (primary) 600 else 500, fg, width = bw - 20f, align = TextAlignment.CENTER)
    }
}

val IosActionSheet = ios(
    "ios-action-sheet", t("iOS action sheet", "Меню действий iOS"),
    listOf(TextProp("title", t("Title", "Заголовок")), TextProp("items", t("Actions (comma separated)", "Действия (через запятую)")), ToggleProp("destructive", t("Last one is destructive", "Последнее — опасное")), NumberProp("width", t("Width", "Ширина"), 240f, 900f)),
    mapOf("title" to "Share this photo", "items" to "Copy Link,Save to Files,Delete", "destructive" to "true", "width" to "370"),
) { v ->
    val items = v.list("items", "Copy Link,Save to Files,Delete")
    val w = v.wide(370f, 240f)
    val title = v["title"].orEmpty()
    val th = if (title.isNotBlank()) 44f else 0f
    val h = th + items.size * 56f + 8f
    val root = frame(tr("Action sheet", "Меню действий"), 0f, 0f, w, h + 12f + 56f, layout = column(gap = 12f, align = LayoutAlign.START, hug = true))
    val f = frame("Actions", 0f, 0f, w, h, root, fill = 0xD9FFFFFFL, radius = 30f, effects = iosGlass(), layout = column(padH = 8f, padV = 4f, align = LayoutAlign.START, hug = true))
    if (title.isNotBlank()) label("Title", 0f, 0f, w - 16f, 40f, title, f, 13f, 600, IOS.secondaryLabel)
    items.forEachIndexed { i, s ->
        val danger = v.on("destructive") && i == items.lastIndex
        val a = label("Label", 0f, 0f, w - 16f, 56f, s, f, 17f, 400, if (danger) IOS.red else IOS.blue, boxName = "Action")
        // Separator inside the action (copies bring one), outside its layout
        rect("Separator", 12f, 55.5f, w - 40f, 0.5f, a, IOS.separator)
        nodes[nodes.lastIndex] = nodes.last().copy(absolute = true, visible = i < items.lastIndex)
    }
    val c = cell("Cancel", 0f, h + 12f, w, 56f, root, fill = 0xF2FFFFFFL, radius = 28f, effects = iosGlass())
    itext("Label", 0f, 0f, tr("Cancel", "Отмена"), c, 17f, 600, IOS.blue, width = w - 32f, align = TextAlignment.CENTER)
}

val IosMenu = ios(
    "ios-menu", t("iOS context menu", "Контекстное меню iOS"),
    listOf(TextProp("items", t("Items (comma separated)", "Пункты (через запятую)")), ToggleProp("destructive", t("Last one is destructive", "Последний — опасный")), appearanceProp, NumberProp("width", t("Width", "Ширина"), 180f, 600f)),
    mapOf("items" to "Copy,Share,Favorite,Delete", "destructive" to "true", "appearance" to "light", "width" to "250"),
) { v ->
    val items = v.list("items", "Copy,Share,Favorite,Delete")
    val w = v.wide(250f, 180f)
    val rh = 44f
    val lk = v.look()
    val f = frame(tr("Menu", "Меню"), 0f, 0f, w, items.size * rh + 16f, fill = lk.panel, radius = 26f, effects = iosGlass(), layout = column(padH = 8f, padV = 8f, align = LayoutAlign.START, hug = true))
    val icons = listOf("doc", "share", "heart.outline", "trash", "info", "folder", "paperplane")
    items.forEachIndexed { i, s ->
        val danger = v.on("destructive") && i == items.lastIndex && items.size > 1
        val c = if (danger) IOS.red else lk.label
        val r = frame("Item", 8f, 8f + i * rh, w - 16f, rh, f, radius = 18f, layout = row(gap = 12f, padH = 12f))
        val ib = cell("Glyph", 0f, 0f, 24f, 24f, r)
        glyph(if (danger) "trash" else icons[i % icons.size], 0f, 0f, ib, c, 19f)
        itext("Label", 0f, 0f, s, r, 17f, 400, c, width = w - 16f - 24f - 36f)
    }
}

val IosSheet = ios(
    "ios-sheet", t("iOS sheet", "Шторка iOS"),
    listOf(TextProp("title", t("Title", "Заголовок")), NumberProp("height", t("Height", "Высота"), 160f, 900f), NumberProp("width", t("Screen width", "Ширина экрана"), 320f, 1366f)),
    mapOf("title" to "New Event", "height" to "420", "width" to "402"),
) { v ->
    // Floats 8 pt in from the screen's sides, like iOS 26 sheets at medium height
    val w = v["_w"]?.toFloatOrNull()?.coerceAtLeast(240f) ?: (v.num("width", 402f) - 16f)
    val h = v.tall(420f, 160f)
    val f = frame(tr("Sheet", "Шторка"), 0f, 0f, w, h, fill = 0xE6FFFFFFL, radius = 38f, effects = iosGlass())
    rect("Grabber", (w - 36f) / 2f, 6f, 36f, 5f, f, IOS.gray3, 2.5f)
    val close = cell("Close", 16f, 18f, 44f, 44f, f, fill = GLASS_FILL, radius = 22f, effects = iosGlass())
    glyph("xmark", 0f, 0f, close, IOS.label, 19f)
    label("Title", 70f, 18f, w - 140f, 44f, v["title"].orEmpty(), f, 17f, 600, IOS.label)
    val done = cell("Done", w - 60f, 18f, 44f, 44f, f, fill = withA(IOS.blue, 0xE6), radius = 22f, effects = iosGlass())
    glyph("checkmark", 0f, 0f, done, IOS.white, 19f)
    val box = frame("Content", 16f, 80f, w - 32f, 104f, f, fill = IOS.white, radius = 26f)
    label("Field", 20f, 0f, w - 72f, 52f, tr("Title", "Название"), box, 17f, 400, IOS.tertiaryLabel, TextAlignment.LEFT)
    rect("Separator", 20f, 51.75f, w - 52f, 0.5f, box, IOS.separator)
    label("Field", 20f, 52f, w - 72f, 52f, tr("Location", "Место"), box, 17f, 400, IOS.tertiaryLabel, TextAlignment.LEFT)
}

val IosNotification = ios(
    "ios-notification", t("iOS notification", "Уведомление iOS"),
    listOf(TextProp("app", t("App", "Приложение")), TextProp("title", t("Title", "Заголовок")), TextProp("body", t("Text", "Текст")), ChoiceProp("tint", t("Icon colour", "Цвет иконки"), tints), appearanceProp, NumberProp("width", t("Width", "Ширина"), 240f, 900f)),
    mapOf("app" to "Messages", "title" to "Anna", "body" to "See you at 7 by the river 🙂", "tint" to "green", "appearance" to "light", "width" to "370"),
) { v ->
    val w = v.wide(370f, 240f)
    val lk = v.look()
    val colW = w - 14f - 40f - 12f - 14f
    val f = frame(tr("Notification", "Уведомление"), 0f, 0f, w, 10f, fill = if (lk.dark) 0x991C1C1EL else 0xB3FFFFFFL, radius = 24f, effects = iosGlass(),
        layout = row(gap = 12f, padH = 14f, padV = 14f, align = LayoutAlign.START, hug = true))
    val ic = cell("App icon", 0f, 0f, 40f, 40f, f, fill = tintOf(v["tint"], IOS.green), radius = 10f)
    glyph("message", 0f, 0f, ic, IOS.white, 23f)
    val col = frame("Text", 0f, 0f, colW, 10f, f, layout = column(gap = 1f, align = LayoutAlign.START, hug = true))
    val top = frame("Top", 0f, 0f, colW, 10f, col, layout = row(gap = 6f, hug = true))
    itext("Title", 0f, 0f, v["title"].orEmpty(), top, 15f, 600, lk.label, width = colW - 52f)
    itext("Time", 0f, 0f, tr("now", "сейчас"), top, 13f, 400, lk.secondary, width = 46f, align = TextAlignment.RIGHT)
    itext("Body", 0f, 0f, v["body"].orEmpty(), col, 15f, 400, lk.label, width = colW)
}

// ------------------------------------------------------------------ system

private fun B.statusBar(x: Float, y: Float, parent: String?, w: Float, dark: Boolean = false): String {
    val c = if (dark) IOS.white else IOS.label
    val f = frame(tr("Status bar", "Статус-бар"), x, y, w, 54f, parent)
    // Everything sits on the Dynamic Island's middle line; the time in the left "ear", the indicators in the right one
    val cy = 29.5f
    val ear = (w - 126f) / 2f
    label("Time", 0f, cy - 13f, ear, 26f, "9:41", f, 17f, 600, c)
    val sw = 19.2f
    val ww = 17.1f
    val bw = 27.4f
    val gap = 6.6f
    var sx = w - ear / 2f - (sw + ww + bw + gap * 2f) / 2f
    // Cellular: four bars, 3 pt wide
    val cell = frame("Cellular", sx, cy - 6.1f, sw, 12.2f, f)
    listOf(4f, 6.4f, 8.8f, 12.2f).forEachIndexed { i, h -> rect("Bar", i * 5.4f, 12.2f - h, 3f, h, cell, c, 1f) }
    sx += sw + gap
    // Wi‑Fi: the symbol, 17 × 12 pt
    val wp = Path()
    IosSymbols.path24("wifi")?.let { p -> wp.addPath(p, Offset(-0.857f, -3.99f)) }
    wp.transform(Matrix().apply { scale(ww / 22.29f, ww / 22.29f) })
    path("Wi‑Fi", sx, cy - 6.15f, f, wp, fill = c)
    sx += ww + gap
    // Battery: outline at 35 %, full charge, the cap at 40 %
    val bat = frame("Battery", sx, cy - 6.5f, bw, 13f, f)
    rect("Body", 0f, 0f, 25f, 13f, bat, 0x00000000L, 4.3f, StrokeStyle(withA(c, 0x59), 1f, align = 1))
    rect("Charge", 2f, 2f, 21f, 9f, bat, c, 2.5f)
    rect("Cap", 26f, 4.4f, 1.4f, 4.2f, bat, withA(c, 0x66), 0.7f)
    return f
}

val IosStatusBar = ios(
    "ios-status-bar", t("iOS status bar", "Статус-бар iOS"),
    listOf(appearanceProp, NumberProp("width", t("Screen width", "Ширина экрана"), 320f, 1366f)),
    mapOf("appearance" to "light", "width" to "402"),
) { v -> statusBar(0f, 0f, null, v.wide(402f, 280f), dark = v["appearance"] == "dark") }

val IosHomeIndicator = ios(
    "ios-home-indicator", t("iOS home indicator", "Индикатор «Домой» iOS"),
    listOf(appearanceProp, NumberProp("width", t("Screen width", "Ширина экрана"), 320f, 1366f)),
    mapOf("appearance" to "light", "width" to "402"),
) { v ->
    val w = v.wide(402f, 160f)
    val f = frame(tr("Home indicator", "Индикатор «Домой»"), 0f, 0f, w, 34f)
    rect("Indicator", (w - 134f) / 2f, 21f, 134f, 5f, f, if (v["appearance"] == "dark") 0xFFFFFFFFL else 0xFF000000L, 2.5f)
}

val IosKeyboard = ios(
    "ios-keyboard", t("iOS keyboard", "Клавиатура iOS"),
    listOf(NumberProp("width", t("Screen width", "Ширина экрана"), 320f, 1366f)),
    mapOf("width" to "402"),
) { v ->
    val w = v.wide(402f, 300f)
    val f = frame(tr("Keyboard", "Клавиатура"), 0f, 0f, w, 291f, fill = 0xE6D8DAE0L, effects = listOf(Effect(EffectType.BACKGROUND_BLUR, blur = 40f)))
    nodes[nodes.lastIndex] = nodes.last().copy(cornerRadii = listOf(30f, 30f, 0f, 0f))
    val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    val kw = (w - 6f - 9 * 6f) / 10f
    val kh = 46f
    fun key(name: String, x: Float, y: Float, kw2: Float, text: String, fill: Long = IOS.white, size: Float = 24f) =
        cell(name, x, y, kw2, kh, f, fill = fill, radius = 8.5f, effects = listOf(Effect(EffectType.DROP_SHADOW, color = 0x4D000000L, y = 1f, blur = 0f))).also { k ->
            if (text.isNotEmpty()) itext("Label", 0f, 0f, text, k, size, 400, IOS.label, width = kw2, align = TextAlignment.CENTER)
        }
    rows[0].forEachIndexed { i, ch -> key("Key", 3f + i * (kw + 6f), 10f, kw, ch.toString()) }
    val off1 = (w - (9 * kw + 8 * 6f)) / 2f
    rows[1].forEachIndexed { i, ch -> key("Key", off1 + i * (kw + 6f), 10f + kh + 11f, kw, ch.toString()) }
    val y3 = 10f + 2 * (kh + 11f)
    val shift = key("Shift", 3f, y3, 46f, "", 0xFFADB3BCL)
    glyph("arrow_up", 0f, 0f, shift, IOS.label, 22f)
    val off2 = (w - (7 * kw + 6 * 6f)) / 2f
    rows[2].forEachIndexed { i, ch -> key("Key", off2 + i * (kw + 6f), y3, kw, ch.toString()) }
    val del = key("Delete", w - 49f, y3, 46f, "", 0xFFADB3BCL)
    glyph("delete_left", 0f, 0f, del, IOS.label, 22f)
    val y4 = 10f + 3 * (kh + 11f)
    key("Numbers", 3f, y4, 92f, "123", 0xFFADB3BCL, 17f)
    key("Space", 101f, y4, w - 202f, tr("space", "пробел"), IOS.white, 17f)
    key("Return", w - 95f, y4, 92f, tr("return", "ввод"), 0xFFADB3BCL, 17f)
    rect("Home indicator", (w - 134f) / 2f, 291f - 13f, 134f, 5f, f, 0xFF000000L, 2.5f)
}

/** One ready-made glass or material swatch: a frame with [effects] and [fill], named like Figma's iOS 26 kit. */
private fun material(key: String, en: String, ru: String, nEn: String, nRu: String, w: Float, h: Float, radius: Float, fill: Long?, effects: List<Effect>) =
    LibItem(key, LibCategory.IOS_MATERIALS, { tr(en, ru) }, { tr(nEn, nRu) }, { o ->
        B(o).apply {
            frame(tr(en, ru), 0f, 0f, w, h, fill = fill, radius = radius, effects = effects)
            nodes[0] = nodes[0].copy(libKey = key)
        }.nodes
    })

/** Background blur materials of iOS (light appearance): blur and the white wash over it. */
private fun blurMaterial(blur: Float, @Suppress("UNUSED_PARAMETER") wash: Long) = listOf(Effect(EffectType.BACKGROUND_BLUR, blur = blur))

/** iOS scroll edge effect: a progressive blur fading out from a bar's edge. */
private fun edgeBlur(dir: Int) = listOf(Effect(EffectType.BACKGROUND_BLUR, blur = 24f, progressive = true, progDir = dir, progEnd = 30f, progStart = 100f))

internal val IosMaterials: List<LibItem> = listOf(
    material("ios-glass-regular", "Liquid Glass · Regular", "Liquid Glass · обычное", "Bars, buttons, menus", "Панели, кнопки, меню", 240f, 120f, 34f, GLASS_FILL, iosGlass()),
    material("ios-glass-clear", "Liquid Glass · Clear", "Liquid Glass · прозрачное", "Over photos and video", "Поверх фото и видео", 240f, 120f, 34f, 0x14FFFFFFL, iosGlass(clear = true)),
    material("ios-glass-capsule", "Glass capsule", "Стеклянная капсула", "44 pt high", "Высота 44 pt", 160f, 44f, 22f, GLASS_FILL, iosGlass()),
    material("ios-glass-circle", "Glass circle", "Стеклянный круг", "44 pt, for icons", "44 pt, для иконок", 44f, 44f, 22f, GLASS_FILL, iosGlass()),
    material("ios-glass-bar", "Glass bar", "Стеклянная панель", "Like the tab bar", "Как таб-бар", 360f, 62f, 31f, GLASS_FILL, iosGlass(depth = 24f, amount = 24f, blurDp = 8f)),
    material("ios-glass-card", "Glass card", "Стеклянная карточка", "Sheets and popovers", "Шторки и поповеры", 320f, 200f, 34f, GLASS_FILL, iosGlass(depth = 24f, amount = 24f, blurDp = 8f)),
    material("ios-mat-ultrathin", "Ultra thin material", "Ультратонкий материал", "Blur, most see-through", "Размытие, самое прозрачное", 240f, 120f, 26f, 0x4DFFFFFFL, blurMaterial(30f, 0)),
    material("ios-mat-thin", "Thin material", "Тонкий материал", "Blur, light wash", "Размытие, лёгкая заливка", 240f, 120f, 26f, 0x80FFFFFFL, blurMaterial(36f, 0)),
    material("ios-mat-regular", "Regular material", "Обычный материал", "Blur, the default", "Размытие, по умолчанию", 240f, 120f, 26f, 0xA6FFFFFFL, blurMaterial(48f, 0)),
    material("ios-mat-thick", "Thick material", "Плотный материал", "Blur, most opaque", "Размытие, самое плотное", 240f, 120f, 26f, 0xCCFFFFFFL, blurMaterial(60f, 0)),
    material("ios-mat-chrome", "Chrome material", "Материал Chrome", "Blur with a grey wash", "Размытие с серой заливкой", 240f, 120f, 26f, 0xBFF2F2F7L, blurMaterial(48f, 0)),
    material("ios-edge-top", "Scroll edge · top", "Край прокрутки · сверху", "Progressive blur under a bar", "Прогрессивное размытие под панелью", 402f, 140f, 0f, null, edgeBlur(0)),
    material("ios-edge-bottom", "Scroll edge · bottom", "Край прокрутки · снизу", "Progressive blur above a tab bar", "Прогрессивное размытие над таб-баром", 402f, 140f, 0f, null, edgeBlur(1)),
    material("ios-progressive", "Progressive blur", "Прогрессивное размытие", "Sharp → blurred, any direction", "Чётко → размыто, любое направление", 300f, 300f, 0f, null,
        listOf(Effect(EffectType.BACKGROUND_BLUR, blur = 32f, progressive = true, progDir = 1, progEnd = 0f, progStart = 100f))),
)

private val IosStatic: List<LibItem> = listOf(
    LibItem("ios-typography", LibCategory.IOS_SYSTEM, { tr("Text styles", "Стили текста") }, { tr("Large Title to Caption", "От Large Title до Caption") }, { o ->
        B(o).apply {
            val styles = listOf("Large Title" to (34f to 400), "Title 1" to (28f to 400), "Title 2" to (22f to 400), "Title 3" to (20f to 400),
                "Headline" to (17f to 600), "Body" to (17f to 400), "Callout" to (16f to 400), "Subheadline" to (15f to 400),
                "Footnote" to (13f to 400), "Caption 1" to (12f to 400), "Caption 2" to (11f to 400))
            val f = frame(tr("Text styles", "Стили текста"), 0f, 0f, 360f, 10f, layout = column(gap = 6f, padV = 8f, align = LayoutAlign.START, hug = true))
            styles.forEach { (n, p) ->
                val r = frame(n, 0f, 0f, 360f, p.first * 1.3f, f, layout = row(gap = 8f))
                itext(n, 0f, 0f, n, r, p.first, p.second, IOS.label, width = 252f)
                itext("Size", 0f, 0f, "${p.first.toInt()} pt", r, 15f, 400, IOS.secondaryLabel, width = 100f, align = TextAlignment.RIGHT)
            }
            nodes[0] = nodes[0].copy(libKey = "ios-typography")
        }.nodes
    }),
    LibItem("ios-date-compact", LibCategory.IOS_LISTS, { tr("Compact date & time", "Компактные дата и время") }, { tr("Two capsules, like in forms", "Две капсулы, как в формах") }, { o ->
        B(o).apply {
            val f = frame(tr("Date and time", "Дата и время"), 0f, 0f, 370f, 52f, fill = IOS.white, radius = 26f, layout = row(gap = 8f, padH = 16f))
            itext("Title", 0f, 0f, tr("Starts", "Начало"), f, 17f, 400, IOS.label, width = 370f - 32f - 118f - 78f - 16f)
            val d = cell("Date", 0f, 0f, 118f, 34f, f, fill = IOS.fill3, radius = 17f)
            itext("Label", 0f, 0f, tr("Dec 14, 2026", "14 дек. 2026"), d, 17f, 400, IOS.label)
            val tm = cell("Time", 0f, 0f, 78f, 34f, f, fill = IOS.fill3, radius = 17f)
            itext("Label", 0f, 0f, "9:41", tm, 17f, 400, IOS.label)
            nodes[0] = nodes[0].copy(libKey = "ios-date-compact")
        }.nodes
    }),
    LibItem("ios-pulldown", LibCategory.IOS_CONTROLS, { tr("Pull-down button", "Кнопка-меню") }, { tr("Value with ⌃⌄", "Значение со стрелками") }, { o ->
        B(o).apply {
            val f = frame(tr("Pull-down button", "Кнопка-меню"), 0f, 0f, 10f, 34f, fill = IOS.fill3, radius = 17f, layout = row(gap = 4f, padH = 14f, padV = 7f, hug = true))
            itext("Label", 0f, 0f, tr("Newest first", "Сначала новые"), f, 17f, 400, IOS.blue)
            glyph("chevron.updown", 0f, 0f, f, IOS.blue, 15f)
            nodes[0] = nodes[0].copy(libKey = "ios-pulldown")
        }.nodes
    }),
    LibItem("ios-edit-menu", LibCategory.IOS_PRESENT, { tr("Edit menu", "Меню правки") }, { tr("Cut · Copy · Paste", "Вырезать · Скопировать · Вставить") }, { o ->
        B(o).apply {
            val labels = listOf(tr("Cut", "Вырезать"), tr("Copy", "Скопировать"), tr("Paste", "Вставить"))
            val f = frame(tr("Edit menu", "Меню правки"), 0f, 0f, 10f, 40f, fill = 0xBFFFFFFFL, radius = 20f, effects = iosGlass(), layout = row(padH = 6f, hug = true))
            labels.forEachIndexed { i, l ->
                val b = frame("Action", 0f, 0f, 10f, 40f, f, layout = row(padH = 12f, padV = 10f, hug = true))
                itext("Label", 0f, 0f, l, b, 15f, 500, IOS.label)
                if (i < labels.lastIndex) rect("Separator", 0f, 0f, 1f, 20f, f, IOS.separator)
            }
            val more = cell("More", 0f, 0f, 36f, 40f, f)
            glyph("chevron.right", 0f, 0f, more, IOS.label, 15f)
            nodes[0] = nodes[0].copy(libKey = "ios-edit-menu")
        }.nodes
    }),
    LibItem("ios-dynamic-island", LibCategory.IOS_SYSTEM, { tr("Dynamic Island", "Dynamic Island") }, { tr("The camera cut-out", "Вырез камеры") }, { o ->
        B(o).apply { frame("Dynamic Island", 0f, 0f, 126f, 37f, fill = 0xFF000000L, radius = 18.5f); nodes[0] = nodes[0].copy(libKey = "ios-dynamic-island") }.nodes
    }),
    LibItem("ios-screen", LibCategory.IOS_SYSTEM, { tr("iPhone screen", "Экран iPhone") }, { tr("402 × 874 with status bar", "402 × 874 со статус-баром") }, { o ->
        B(o).apply {
            // A plain frame (resizes like any frame); its parts are pinned the way iOS lays them out
            val f = frame("iPhone 17 Pro", 0f, 0f, 402f, 874f, fill = IOS.white, clip = true)
            statusBar(0f, 0f, f, 402f)
            frame("Dynamic Island", 138f, 11f, 126f, 37f, f, fill = 0xFF000000L, radius = 18.5f)
            itext("Title", 16f, 100f, tr("Title", "Заголовок"), f, 34f, 700, IOS.label)
            rect("Home indicator", 134f, 874f - 13f, 134f, 5f, f, 0xFF000000L, 2.5f)
            for (i in nodes.indices) {
                val n = nodes[i]
                nodes[i] = when (n.name) {
                    "Dynamic Island" -> n.copy(constraintH = 3)
                    "Home indicator" -> n.copy(constraintH = 3, constraintV = 1)
                    tr("Status bar", "Статус-бар") -> if (n.parentId == f) n.copy(constraintH = 2) else n
                    else -> n
                }
            }
            nodes[0] = nodes[0].copy(libProps = mapOf("kit" to "ios"))
        }.nodes
    }),
)

// ------------------------------------------------------------------ catalogue

val IosParams: List<ParamComponent> = listOf(
    IosButton, IosToggle, IosSlider, IosSegmented, IosStepper, IosPageControl, IosProgress, IosActivity,
    IosTabBar, IosNavBar, IosToolbar, IosSearch, IosTextField, IosList, IosPicker, IosDatePicker,
    IosAlert, IosActionSheet, IosMenu, IosSheet, IosNotification, IosStatusBar, IosHomeIndicator, IosKeyboard,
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
        pi("ios-toggle", LibCategory.IOS_CONTROLS, "Switch", "Переключатель", "Tap or drag the knob", "Нажмите или тяните ручку", IosToggle),
        pi("ios-slider", LibCategory.IOS_CONTROLS, "Slider", "Слайдер", "Drag or tap the track", "Тяните или нажмите на дорожку", IosSlider),
        pi("ios-segmented", LibCategory.IOS_CONTROLS, "Segmented control", "Сегменты", "Tap or slide the selection", "Нажмите или проведите выбор", IosSegmented),
        pi("ios-stepper", LibCategory.IOS_CONTROLS, "Stepper", "Степпер", "− and +, hold to repeat", "− и +, удержание повторяет", IosStepper),
        pi("ios-page-control", LibCategory.IOS_CONTROLS, "Page control", "Точки страниц", "Tap or scrub", "Нажмите или проведите", IosPageControl),
        pi("ios-progress", LibCategory.IOS_CONTROLS, "Progress bar", "Прогресс", "Determinate", "С процентом", IosProgress),
        pi("ios-activity", LibCategory.IOS_CONTROLS, "Activity indicator", "Индикатор активности", "Spins in Play", "Крутится в режиме запуска", IosActivity),
        pi("ios-tabbar", LibCategory.IOS_BARS, "Tab bar", "Таб-бар", "Floating glass; drag across tabs", "Плавающее стекло; можно вести по вкладкам", IosTabBar),
        pi("ios-navbar", LibCategory.IOS_BARS, "Navigation bar", "Панель навигации", "Large title, glass buttons", "Большой заголовок, стеклянные кнопки", IosNavBar),
        pi("ios-navbar-inline", LibCategory.IOS_BARS, "Navigation bar · inline", "Панель навигации · в строке", "Title in the middle", "Заголовок по центру", IosNavBar, mapOf("style" to "inline", "title" to "Details", "actions" to "1")),
        pi("ios-toolbar", LibCategory.IOS_BARS, "Toolbar", "Тулбар", "Glass groups at the bottom", "Стеклянные группы внизу", IosToolbar),
        pi("ios-search", LibCategory.IOS_BARS, "Search field", "Поиск", "Glass, at the bottom", "Стекло, внизу", IosSearch),
        pi("ios-search-inline", LibCategory.IOS_BARS, "Search field · inline", "Поиск · в строке", "Under a title", "Под заголовком", IosSearch, mapOf("style" to "inline", "mic" to "true")),
        pi("ios-status-bar", LibCategory.IOS_SYSTEM, "Status bar", "Статус-бар", "Time, signal, Wi‑Fi, battery", "Время, сеть, Wi‑Fi, батарея", IosStatusBar),
        pi("ios-status-bar-light", LibCategory.IOS_SYSTEM, "Status bar · on dark", "Статус-бар · на тёмном", "White, for photos and dark screens", "Белый, для фото и тёмных экранов", IosStatusBar, mapOf("appearance" to "dark")),
        pi("ios-home-indicator", LibCategory.IOS_SYSTEM, "Home indicator", "Индикатор «Домой»", "The bar at the bottom", "Полоска внизу", IosHomeIndicator),
        pi("ios-home-indicator-light", LibCategory.IOS_SYSTEM, "Home indicator · on dark", "Индикатор «Домой» · на тёмном", "White bar", "Белая полоска", IosHomeIndicator, mapOf("appearance" to "dark")),
        pi("ios-keyboard", LibCategory.IOS_SYSTEM, "Keyboard", "Клавиатура", "QWERTY; keys pop up in Play", "QWERTY; клавиши всплывают при нажатии", IosKeyboard),
        pi("ios-list", LibCategory.IOS_LISTS, "Settings list", "Список настроек", "Inset grouped, icons", "Сгруппированный, с иконками", IosList),
        pi("ios-list-toggles", LibCategory.IOS_LISTS, "List with switches", "Список с переключателями", "Each one flips", "Каждый переключается", IosList, mapOf("accessory" to "toggle", "rows" to "3", "header" to "Connections")),
        pi("ios-list-check", LibCategory.IOS_LISTS, "List · pick one", "Список · выбор", "A checkmark moves", "Галочка переезжает", IosList, mapOf("accessory" to "check", "icons" to "false", "rows" to "3", "footer" to "Choose how often to sync.")),
        pi("ios-textfield", LibCategory.IOS_LISTS, "Text field", "Поле ввода", "Type in Play", "Печатается в режиме запуска", IosTextField),
        pi("ios-picker", LibCategory.IOS_LISTS, "Wheel picker", "Колесо выбора", "Spin it with a finger", "Крутится пальцем", IosPicker),
        pi("ios-datepicker", LibCategory.IOS_LISTS, "Calendar", "Календарь", "Pick a day, switch months", "Выбор дня, листание месяцев", IosDatePicker),
        pi("ios-alert", LibCategory.IOS_PRESENT, "Alert", "Алерт", "Capsule buttons", "Кнопки-капсулы", IosAlert),
        pi("ios-action-sheet", LibCategory.IOS_PRESENT, "Action sheet", "Меню действий", "From the bottom", "Снизу", IosActionSheet),
        pi("ios-menu", LibCategory.IOS_PRESENT, "Context menu", "Контекстное меню", "Glass; slide a finger over it", "Стекло; можно вести пальцем", IosMenu),
        pi("ios-sheet", LibCategory.IOS_PRESENT, "Sheet", "Шторка", "Floating glass; swipe down to close", "Плавающее стекло; смахните вниз", IosSheet),
        pi("ios-notification", LibCategory.IOS_PRESENT, "Notification", "Уведомление", "Glass banner; swipe up to dismiss", "Стеклянный баннер; смахните вверх", IosNotification),
    ) + IosStatic + IosMaterials
}

// ------------------------------------------------------------------ Play mode

/** What a tap does to an iOS component (null: not an iOS one). */
internal fun tapIos(nodes: List<Node>, hit: PlayHit, w: Offset, fit: (List<Node>) -> List<Node>): TapOutcome? {
    val root = hit.root ?: return null
    val key = root.libKey ?: return null
    if (isOneUi(key)) return tapOneUi(nodes, root, w, fit)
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
            // The day's number is the text inside its cell
            val dayIds = date?.let { dn -> nodes.filter { it.parentId == dn.id }.map { it.id }.toSet() + dn.id }.orEmpty()
            val d = nodes.firstOrNull { it.type == NodeType.TEXT && it.parentId in dayIds }?.text?.trim()?.toIntOrNull() ?: return TapOutcome(nodes)
            if (kotlin.math.abs(date!!.y + date.h / 2f - w.y) > 26f) return TapOutcome(nodes)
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
internal fun chainUp(nodes: List<Node>, n: Node, root: Node): List<Node> {
    val byId = nodes.associateBy { it.id }
    val out = ArrayList<Node>()
    var c = n.parentId?.let { byId[it] }
    while (c != null && c.id != root.id) { out += c; c = c.parentId?.let { byId[it] } }
    return out
}

/** Frames of the iOS activity indicator's spin (8 steps a second). */
internal fun iosActivityStep(clock: Float): Int = ((clock * 10f).toInt()) % 8

/**
 * iOS 26: a touched switch knob or slider thumb swells into a lens of Liquid Glass (it refracts the
 * track under it) and settles back to solid white when let go.
 */
internal fun iosPressedLook(nodes: List<Node>, hit: PlayHit, p: Float): List<Node>? {
    val root = hit.root ?: return null
    if (isOneUi(root.libKey)) return nodes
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
