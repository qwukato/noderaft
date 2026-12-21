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
