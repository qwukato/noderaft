// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.newId
import app.maket.ui.tr
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The Material 3 Expressive shape set. Star-like shapes are real stars (corner count, depth and both
 * roundings stay editable in Properties → Shape); the rest are vectors that can still be rounded anywhere.
 */
class ExpressiveShape(val key: String, val title: () -> String, val build: (size: Float) -> Node)

private const val FILL = M3.primary

private fun star(name: String, n: Int, inner: Float, outerR: Float, innerR: Float, w: Float = 1f, h: Float = 1f) = { size: Float ->
    Node(
        newId(), NodeType.STAR, name, null, 0f, 0f, size * w, size * h,
        sides = n, innerRatio = inner, cornerRadius = outerR * size, innerCorner = innerR * size,
        fills = listOf(Fill(FILL)),
    )
}

private fun polygon(name: String, n: Int, r: Float, w: Float = 1f, h: Float = 1f, rot: Float = 0f) = { size: Float ->
    Node(
        newId(), NodeType.POLYGON, name, null, 0f, 0f, size * w, size * h,
        sides = n, cornerRadius = r * size, rotation = rot, fills = listOf(Fill(FILL)),
    )
}

/** Vector shape from a path drawn in a 0..1 box. */
private fun vector(name: String, radius: Float = 0f, w: Float = 1f, h: Float = 1f, draw: Path.() -> Unit) = { size: Float ->
    val unit = Path().apply(draw)
    val sx = size * w
    val sy = size * h
    val m = androidx.compose.ui.graphics.Matrix().apply { scale(sx, sy) }
    unit.transform(m)
    val b = unit.getBounds()
    Node(
        newId(), NodeType.PATH, name, null, 0f, 0f, b.width, b.height,
        segs = unit.toSegs(Offset(b.left, b.top)), closed = true, cornerRadius = radius * size,
        fills = listOf(Fill(FILL)),
    )
}

private fun Path.poly(vararg pts: Float) {
    moveTo(pts[0], pts[1])
    var i = 2
    while (i < pts.size) { lineTo(pts[i], pts[i + 1]); i += 2 }
    close()
}

private fun union(a: Path, b: Path) = Path().also { it.op(a, b, PathOperation.Union) }

/**
 * The 35 Material 3 Expressive shapes, in the order of the Material guidelines, built from Google's own
 * definitions ([M3ShapeDefs] — RoundedPolygons with per-corner rounding), placed as editable vector paths.
 */
val ExpressiveShapes: List<ExpressiveShape> = listOf(
    ExpressiveShape("circle", { tr("Circle", "Круг") }, vector("Circle") { addPath(M3ShapeDefs.circle().normalized().toUnitPath()) }),
    ExpressiveShape("square", { tr("Square", "Квадрат") }, vector("Square") { addPath(M3ShapeDefs.square().normalized().toUnitPath()) }),
    ExpressiveShape("slanted", { tr("Slanted", "Наклонный") }, vector("Slanted") { addPath(M3ShapeDefs.slanted().normalized().toUnitPath()) }),
    ExpressiveShape("arch", { tr("Arch", "Арка") }, vector("Arch") { addPath(M3ShapeDefs.arch().normalized().toUnitPath()) }),
    ExpressiveShape("semicircle", { tr("Semicircle", "Полукруг") }, vector("Semicircle") { addPath(M3ShapeDefs.semiCircle().normalized().toUnitPath()) }),
    ExpressiveShape("oval", { tr("Oval", "Овал") }, vector("Oval") { addPath(M3ShapeDefs.oval().normalized().toUnitPath()) }),
    ExpressiveShape("pill", { tr("Pill", "Пилюля") }, vector("Pill") { addPath(M3ShapeDefs.pill().normalized().toUnitPath()) }),
    ExpressiveShape("triangle", { tr("Triangle", "Треугольник") }, vector("Triangle") { addPath(M3ShapeDefs.triangle().normalized().toUnitPath()) }),
    ExpressiveShape("arrow", { tr("Arrow", "Стрелка") }, vector("Arrow") { addPath(M3ShapeDefs.arrow().normalized().toUnitPath()) }),
    ExpressiveShape("fan", { tr("Fan", "Веер") }, vector("Fan") { addPath(M3ShapeDefs.fan().normalized().toUnitPath()) }),
    ExpressiveShape("diamond", { tr("Diamond", "Ромб") }, vector("Diamond") { addPath(M3ShapeDefs.diamond().normalized().toUnitPath()) }),
    ExpressiveShape("clamshell", { tr("Clamshell", "Ракушка") }, vector("Clamshell") { addPath(M3ShapeDefs.clamShell().normalized().toUnitPath()) }),
    ExpressiveShape("pentagon", { tr("Pentagon", "Пятиугольник") }, vector("Pentagon") { addPath(M3ShapeDefs.pentagon().normalized().toUnitPath()) }),
    ExpressiveShape("gem", { tr("Gem", "Кристалл") }, vector("Gem") { addPath(M3ShapeDefs.gem().normalized().toUnitPath()) }),
    ExpressiveShape("very-sunny", { tr("Very sunny", "Яркое солнце") }, vector("Very sunny") { addPath(M3ShapeDefs.verySunny().normalized().toUnitPath()) }),
    ExpressiveShape("sunny", { tr("Sunny", "Солнце") }, vector("Sunny") { addPath(M3ShapeDefs.sunny().normalized().toUnitPath()) }),
    ExpressiveShape("cookie-4", { tr("4-sided cookie", "Печенье 4") }, vector("4-sided cookie") { addPath(M3ShapeDefs.cookie4().normalized().toUnitPath()) }),
    ExpressiveShape("cookie-6", { tr("6-sided cookie", "Печенье 6") }, vector("6-sided cookie") { addPath(M3ShapeDefs.cookie6().normalized().toUnitPath()) }),
    ExpressiveShape("cookie-7", { tr("7-sided cookie", "Печенье 7") }, vector("7-sided cookie") { addPath(M3ShapeDefs.cookie7().normalized().toUnitPath()) }),
    ExpressiveShape("cookie-9", { tr("9-sided cookie", "Печенье 9") }, vector("9-sided cookie") { addPath(M3ShapeDefs.cookie9().normalized().toUnitPath()) }),
    ExpressiveShape("cookie-12", { tr("12-sided cookie", "Печенье 12") }, vector("12-sided cookie") { addPath(M3ShapeDefs.cookie12().normalized().toUnitPath()) }),
    ExpressiveShape("clover-4", { tr("4-leaf clover", "Клевер 4") }, vector("4-leaf clover") { addPath(M3ShapeDefs.clover4().normalized().toUnitPath()) }),
    ExpressiveShape("clover-8", { tr("8-leaf clover", "Клевер 8") }, vector("8-leaf clover") { addPath(M3ShapeDefs.clover8().normalized().toUnitPath()) }),
    ExpressiveShape("burst", { tr("Burst", "Взрыв") }, vector("Burst") { addPath(M3ShapeDefs.burst().normalized().toUnitPath()) }),
    ExpressiveShape("soft-burst", { tr("Soft burst", "Мягкий взрыв") }, vector("Soft burst") { addPath(M3ShapeDefs.softBurst().normalized().toUnitPath()) }),
    ExpressiveShape("boom", { tr("Boom", "Бум") }, vector("Boom") { addPath(M3ShapeDefs.boom().normalized().toUnitPath()) }),
    ExpressiveShape("soft-boom", { tr("Soft boom", "Мягкий бум") }, vector("Soft boom") { addPath(M3ShapeDefs.softBoom().normalized().toUnitPath()) }),
    ExpressiveShape("flower", { tr("Flower", "Цветок") }, vector("Flower") { addPath(M3ShapeDefs.flower().normalized().toUnitPath()) }),
    ExpressiveShape("puffy", { tr("Puffy", "Облачко") }, vector("Puffy") { addPath(M3ShapeDefs.puffy().normalized().toUnitPath()) }),
    ExpressiveShape("puffy-diamond", { tr("Puffy diamond", "Пышный ромб") }, vector("Puffy diamond") { addPath(M3ShapeDefs.puffyDiamond().normalized().toUnitPath()) }),
    ExpressiveShape("ghostish", { tr("Ghost-ish", "Призрак") }, vector("Ghost-ish") { addPath(M3ShapeDefs.ghostish().normalized().toUnitPath()) }),
    ExpressiveShape("pixel-circle", { tr("Pixel circle", "Пиксельный круг") }, vector("Pixel circle") { addPath(M3ShapeDefs.pixelCircle().normalized().toUnitPath()) }),
    ExpressiveShape("pixel-triangle", { tr("Pixel triangle", "Пиксельный треугольник") }, vector("Pixel triangle") { addPath(M3ShapeDefs.pixelTriangle().normalized().toUnitPath()) }),
    ExpressiveShape("bun", { tr("Bun", "Булочка") }, vector("Bun") { addPath(M3ShapeDefs.bun().normalized().toUnitPath()) }),
    ExpressiveShape("heart", { tr("Heart", "Сердце") }, vector("Heart") { addPath(M3ShapeDefs.heart().normalized().toUnitPath()) }),
)

/** Helper used by previews: unit-size star polygon points (for nothing else). */
@Suppress("unused")
private fun ring(n: Int, r: Float) = (0 until n).map { i -> val a = -PI / 2 + 2 * PI * i / n; Offset((0.5 + r * cos(a)).toFloat(), (0.5 + r * sin(a)).toFloat()) }

// ------------------------------------------------------------------------------------------------- the other kits

/** A rectangle with its own corners (fractions of its short side; top left, top right, bottom right, bottom left), still editable. */
private fun card(name: String, fill: Long, w: Float, h: Float, smooth: Float, vararg r: Float) = { size: Float ->
    val side = minOf(w, h) * size
    Node(
        newId(), NodeType.RECT, name, null, 0f, 0f, w * size, h * size,
        cornerRadius = if (r.size == 1) r[0] * side else 0f, cornerRadii = if (r.size == 4) r.map { it * side } else emptyList(),
        cornerSmoothing = smooth, fills = listOf(Fill(fill)),
    )
}
private fun oval(name: String, fill: Long, w: Float, h: Float, hole: Float = 0f) = { size: Float ->
    Node(newId(), NodeType.ELLIPSE, name, null, 0f, 0f, w * size, h * size, arcRatio = hole, fills = listOf(Fill(fill)))
}
private fun ((Float) -> Node).filled(c: Long): (Float) -> Node = { this(it).copy(fills = listOf(Fill(c))) }

/** A closed smooth line through points given around a centre: angle → distance, both axes 0..1. */
private fun Path.around(w: Float, h: Float, r: (Float) -> Float) {
    val n = 96
    for (i in 0..n) {
        val a = i * 2f * PI.toFloat() / n
        val k = r(a)
        val x = w / 2f + cos(a) * k * w / 2f; val y = h / 2f + sin(a) * k * h / 2f
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private const val ONE = 0xFF387AFF
private const val APPLE = 0xFF0088FF

/** Shapes of One UI: its app icon, the home screen's widget outlines and the quick panel's tiles. */
val OneUiShapes: List<ExpressiveShape> = listOf(
    ExpressiveShape("one-icon", { tr("App icon", "Иконка приложения") }, card("App icon", ONE, 1f, 1f, 0.8f, 0.36f)),
    ExpressiveShape("one-widget", { tr("Widget", "Виджет") }, card("Widget", ONE, 0.87f, 1f, 0.3f, 0.2f)),
    ExpressiveShape("one-widget-wide", { tr("Wide widget", "Широкий виджет") }, card("Wide widget", ONE, 1.5f, 0.75f, 0.3f, 0.23f)),
    ExpressiveShape("one-oval", { tr("Oval widget", "Овальный виджет") }, oval("Oval widget", ONE, 0.87f, 1f)),
    ExpressiveShape("one-wave", { tr("Wave", "Волна") }, vector("Wave", w = 0.87f) {
        // Rounded corners pushed out, sides drawn in
        moveTo(0.04f, 0.17f)
        cubicTo(0.0f, 0.05f, 0.07f, -0.01f, 0.2f, 0.01f); cubicTo(0.33f, 0.04f, 0.38f, 0.055f, 0.5f, 0.055f)
        cubicTo(0.62f, 0.055f, 0.67f, 0.04f, 0.8f, 0.01f); cubicTo(0.93f, -0.01f, 1f, 0.05f, 0.96f, 0.17f)
        cubicTo(0.93f, 0.3f, 0.925f, 0.38f, 0.925f, 0.5f); cubicTo(0.925f, 0.62f, 0.93f, 0.7f, 0.96f, 0.83f)
        cubicTo(1f, 0.95f, 0.93f, 1.01f, 0.8f, 0.99f); cubicTo(0.67f, 0.96f, 0.62f, 0.945f, 0.5f, 0.945f)
        cubicTo(0.38f, 0.945f, 0.33f, 0.96f, 0.2f, 0.99f); cubicTo(0.07f, 1.01f, 0f, 0.95f, 0.04f, 0.83f)
        cubicTo(0.07f, 0.7f, 0.075f, 0.62f, 0.075f, 0.5f); cubicTo(0.075f, 0.38f, 0.07f, 0.3f, 0.04f, 0.17f); close()
    }.filled(ONE)),
    ExpressiveShape("one-arch", { tr("Arch", "Арка") }, card("Arch", ONE, 0.87f, 1f, 0f, 0.5f, 0.5f, 0.09f, 0.09f)),
    ExpressiveShape("one-ticket", { tr("Scalloped", "Резной") }, vector("Scalloped", w = 0.87f) {
        // Three little steps of arcs at the top corners, a plain base
        val a = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(0f, 0.16f, 1f, 1f), androidx.compose.ui.geometry.CornerRadius(0.08f, 0.07f))) }
        var p = union(a, Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(0.16f, 0f, 0.84f, 0.5f), androidx.compose.ui.geometry.CornerRadius(0.08f, 0.07f))) })
        p = union(p, Path().apply { addOval(Rect(0.055f, 0.05f, 0.275f, 0.24f)) })
        p = union(p, Path().apply { addOval(Rect(0.725f, 0.05f, 0.945f, 0.24f)) })
        addPath(p)
    }.filled(ONE)),
    ExpressiveShape("one-leaf-1", { tr("Leaf, top left", "Лист: слева сверху") }, card("Leaf", ONE, 0.87f, 1f, 0f, 0.06f, 0.28f, 0.28f, 0.28f)),
    ExpressiveShape("one-leaf-2", { tr("Leaf, top right", "Лист: справа сверху") }, card("Leaf", ONE, 0.87f, 1f, 0f, 0.28f, 0.06f, 0.28f, 0.28f)),
    ExpressiveShape("one-leaf-3", { tr("Leaf, bottom right", "Лист: справа снизу") }, card("Leaf", ONE, 0.87f, 1f, 0f, 0.28f, 0.28f, 0.06f, 0.28f)),
    ExpressiveShape("one-leaf-4", { tr("Leaf, bottom left", "Лист: слева снизу") }, card("Leaf", ONE, 0.87f, 1f, 0f, 0.28f, 0.28f, 0.28f, 0.06f)),
    ExpressiveShape("one-circle", { tr("Toggle", "Переключатель шторки") }, oval("Toggle", ONE, 1f, 1f)),
    ExpressiveShape("one-pill", { tr("Panel tile", "Плитка шторки") }, card("Panel tile", ONE, 1.5f, 0.675f, 0f, 0.5f)),
    ExpressiveShape("one-panel", { tr("Panel card", "Карточка шторки") }, card("Panel card", ONE, 1f, 1f, 0f, 0.23f)),
    ExpressiveShape("one-nowbar", { tr("Now Bar", "Now Bar") }, card("Now Bar", ONE, 1.8f, 0.466f, 0f, 0.5f)),
    ExpressiveShape("one-heart", { tr("Heart", "Сердце") }, vector("Heart") {
        moveTo(0.5f, 0.95f)
        cubicTo(0.36f, 0.88f, 0f, 0.62f, 0f, 0.33f); cubicTo(0f, 0.15f, 0.13f, 0.05f, 0.27f, 0.05f); cubicTo(0.37f, 0.05f, 0.45f, 0.1f, 0.5f, 0.18f)
        cubicTo(0.55f, 0.1f, 0.63f, 0.05f, 0.73f, 0.05f); cubicTo(0.87f, 0.05f, 1f, 0.15f, 1f, 0.33f); cubicTo(1f, 0.62f, 0.64f, 0.88f, 0.5f, 0.95f); close()
    }.filled(ONE)),
)

/** Shapes iOS is made of: continuous corners, capsules, the Dynamic Island, sheets, widgets, bubbles, rings. */
val IosShapes: List<ExpressiveShape> = listOf(
    ExpressiveShape("ios-icon", { tr("App icon", "Иконка приложения") }, card("App icon", APPLE, 1f, 1f, 0.6f, 0.2237f)),
    ExpressiveShape("ios-card", { tr("Continuous corners", "Плавные углы") }, card("Card", APPLE, 1.3f, 0.9f, 0.6f, 0.24f)),
    ExpressiveShape("ios-capsule", { tr("Capsule", "Капсула") }, card("Capsule", APPLE, 1.5f, 0.6f, 0f, 0.5f)),
    ExpressiveShape("ios-circle", { tr("Circle", "Круг") }, oval("Circle", APPLE, 1f, 1f)),
    ExpressiveShape("ios-island", { tr("Dynamic Island", "Dynamic Island") }, card("Dynamic Island", 0xFF000000, 1.5f, 0.44f, 0f, 0.5f)),
    ExpressiveShape("ios-island-open", { tr("Island, expanded", "Остров раскрытый") }, card("Island, expanded", 0xFF000000, 1.6f, 0.7f, 0.6f, 0.46f)),
    ExpressiveShape("ios-widget-s", { tr("Small widget", "Малый виджет") }, card("Small widget", APPLE, 1f, 1f, 0.6f, 0.15f)),
    ExpressiveShape("ios-widget-m", { tr("Medium widget", "Средний виджет") }, card("Medium widget", APPLE, 1.6f, 0.745f, 0.6f, 0.15f)),
    ExpressiveShape("ios-sheet", { tr("Sheet", "Шторка") }, card("Sheet", APPLE, 1.1f, 1f, 0.6f, 0.17f, 0.17f, 0f, 0f)),
    ExpressiveShape("ios-screen", { tr("Screen", "Экран iPhone") }, card("Screen", APPLE, 0.5f, 1.085f, 0.6f, 0.154f)),
    ExpressiveShape("ios-bubble-out", { tr("Message, sent", "Сообщение: моё") }, vector("Message, sent", w = 1.4f, h = 0.75f) {
        val b = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(0f, 0f, 0.95f, 1f), androidx.compose.ui.geometry.CornerRadius(0.24f, 0.45f))) }
        val t = Path().apply { moveTo(0.94f, 0.62f); cubicTo(0.94f, 0.82f, 0.95f, 0.94f, 1f, 1f); cubicTo(0.93f, 1.01f, 0.86f, 0.98f, 0.8f, 0.9f); lineTo(0.8f, 0.62f); close() }
        addPath(union(b, t))
    }.filled(APPLE)),
    ExpressiveShape("ios-bubble-in", { tr("Message, received", "Сообщение: чужое") }, vector("Message, received", w = 1.4f, h = 0.75f) {
        val b = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(0.05f, 0f, 1f, 1f), androidx.compose.ui.geometry.CornerRadius(0.24f, 0.45f))) }
        val t = Path().apply { moveTo(0.06f, 0.62f); cubicTo(0.06f, 0.82f, 0.05f, 0.94f, 0f, 1f); cubicTo(0.07f, 1.01f, 0.14f, 0.98f, 0.2f, 0.9f); lineTo(0.2f, 0.62f); close() }
        addPath(union(b, t))
    }.filled(0xFFE9E9EB)),
    ExpressiveShape("ios-ring", { tr("Activity ring", "Кольцо активности") }, oval("Activity ring", 0xFFFF2D55, 1f, 1f, 0.76f)),
    ExpressiveShape("ios-seal", { tr("Seal", "Печать") }, vector("Seal") { around(1f, 1f) { a -> 0.94f + 0.06f * cos(a * 12f) } }.filled(APPLE)),
    ExpressiveShape("ios-pin", { tr("Map pin", "Метка на карте") }, vector("Map pin", w = 0.78f) {
        moveTo(0.5f, 1f); cubicTo(0.44f, 1f, 0f, 0.66f, 0f, 0.39f); cubicTo(0f, 0.17f, 0.22f, 0f, 0.5f, 0f)
        cubicTo(0.78f, 0f, 1f, 0.17f, 1f, 0.39f); cubicTo(1f, 0.66f, 0.56f, 1f, 0.5f, 1f); close()
    }.filled(0xFFFF383C)),
    ExpressiveShape("ios-drop", { tr("Drop", "Капля") }, vector("Drop", w = 0.72f) {
        moveTo(0.5f, 0f); cubicTo(0.56f, 0.09f, 1f, 0.42f, 1f, 0.67f); cubicTo(1f, 0.86f, 0.78f, 1f, 0.5f, 1f)
        cubicTo(0.22f, 1f, 0f, 0.86f, 0f, 0.67f); cubicTo(0f, 0.42f, 0.44f, 0.09f, 0.5f, 0f); close()
    }.filled(0xFF00C0E8)),
    ExpressiveShape("ios-play", { tr("Play", "Пуск") }, vector("Play", radius = 0.1f, w = 0.88f) { poly(0f, 0f, 1f, 0.5f, 0f, 1f) }.filled(APPLE)),
    ExpressiveShape("ios-star", { tr("Star", "Звезда") }, star("Star", 5, 0.5f, 0.05f, 0.02f).filled(0xFFFFCC00)),
    ExpressiveShape("ios-shield", { tr("Shield", "Щит") }, vector("Shield", w = 0.82f) {
        moveTo(0.5f, 0f); cubicTo(0.62f, 0.09f, 0.78f, 0.13f, 0.92f, 0.14f); cubicTo(0.97f, 0.145f, 1f, 0.17f, 1f, 0.22f)
        cubicTo(1f, 0.62f, 0.9f, 0.84f, 0.5f, 1f); cubicTo(0.1f, 0.84f, 0f, 0.62f, 0f, 0.22f); cubicTo(0f, 0.17f, 0.03f, 0.145f, 0.08f, 0.14f)
        cubicTo(0.22f, 0.13f, 0.38f, 0.09f, 0.5f, 0f); close()
    }.filled(0xFF34C759)),
    ExpressiveShape("ios-home", { tr("Home indicator", "Полоска «Домой»") }, card("Home indicator", 0xFF000000, 1.45f, 0.052f, 0f, 0.5f)),
)

/** The shapes that go with a component kit ([EditorState.libraryKit]). */
fun shapesOf(kit: Int): List<ExpressiveShape> = when (kit) { 1 -> IosShapes; 2 -> OneUiShapes; else -> ExpressiveShapes }
