package app.maket.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Maket's own icon set: drawn on the Material 24dp grid with a 2dp live area margin,
 * 1.75dp round strokes, so every tool reads with identical optical weight.
 */
private class IconScope {
    val strokes = mutableListOf<PathBuilder.() -> Unit>()
    val fills = mutableListOf<PathBuilder.() -> Unit>()
    val evenOddFills = mutableListOf<PathBuilder.() -> Unit>()
    fun stroke(b: PathBuilder.() -> Unit) { strokes += b }
    fun fill(b: PathBuilder.() -> Unit) { fills += b }
    fun fillEvenOdd(b: PathBuilder.() -> Unit) { evenOddFills += b }
}

private fun icon(name: String, build: IconScope.() -> Unit): ImageVector {
    val scope = IconScope().apply(build)
    val b = ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
    scope.fills.forEach { block -> b.path(fill = SolidColor(Color.Black), pathBuilder = block) }
    scope.evenOddFills.forEach { block ->
        b.path(fill = SolidColor(Color.Black), pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd, pathBuilder = block)
    }
    scope.strokes.forEach { block ->
        b.path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.75f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }
    return b.build()
}

private fun PathBuilder.roundRect(l: Float, t: Float, r: Float, b: Float, rad: Float) {
    moveTo(l + rad, t)
    lineTo(r - rad, t)
    arcTo(rad, rad, 0f, false, true, r, t + rad)
    lineTo(r, b - rad)
    arcTo(rad, rad, 0f, false, true, r - rad, b)
    lineTo(l + rad, b)
    arcTo(rad, rad, 0f, false, true, l, b - rad)
    lineTo(l, t + rad)
    arcTo(rad, rad, 0f, false, true, l + rad, t)
    close()
}

private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    moveTo(cx - r, cy)
    arcTo(r, r, 0f, true, true, cx + r, cy)
    arcTo(r, r, 0f, true, true, cx - r, cy)
    close()
}

object MaketIcons {
    val Move = icon("Move") {
        stroke {
            moveTo(6f, 3.8f); lineTo(18.6f, 12.1f); lineTo(12.9f, 13.3f); lineTo(10.1f, 19.6f); close()
        }
    }
    val Hand = icon("Hand") {
        stroke {
            moveTo(8f, 13f); verticalLineTo(6.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 11f, 6.5f); verticalLineTo(11.5f)
            moveTo(11f, 11.5f); verticalLineTo(5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 14f, 5f); verticalLineTo(11.5f)
            moveTo(14f, 11.5f); verticalLineTo(6.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 17f, 6.5f); verticalLineTo(12f)
            moveTo(17f, 9.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 20f, 9.5f); verticalLineTo(14.5f)
            arcTo(6f, 6f, 0f, false, true, 14f, 20.5f); horizontalLineTo(13f)
            arcTo(5.5f, 5.5f, 0f, false, true, 8.4f, 18f); lineTo(5.2f, 14.6f)
            arcTo(1.4f, 1.4f, 0f, false, true, 7.4f, 12.9f); lineTo(8f, 13.6f)
        }
    }
    val Frame = icon("Frame") {
        stroke {
            moveTo(8.5f, 4f); verticalLineTo(20f)
            moveTo(15.5f, 4f); verticalLineTo(20f)
            moveTo(4f, 8.5f); horizontalLineTo(20f)
            moveTo(4f, 15.5f); horizontalLineTo(20f)
        }
    }
    val Rectangle = icon("Rectangle") { stroke { roundRect(4.5f, 4.5f, 19.5f, 19.5f, 2.5f) } }
    val Ellipse = icon("Ellipse") { stroke { circle(12f, 12f, 7.75f) } }
    val Line = icon("Line") { stroke { moveTo(5f, 19f); lineTo(19f, 5f) } }
    val Arrow = icon("Arrow") {
        stroke {
            moveTo(5f, 19f); lineTo(19f, 5f)
            moveTo(11.5f, 5f); horizontalLineTo(19f); verticalLineTo(12.5f)
        }
    }
    val Polygon = icon("Polygon") { stroke { moveTo(12f, 4.5f); lineTo(19.8f, 18.5f); horizontalLineTo(4.2f); close() } }
    val Star = icon("Star") {
        stroke {
            for (i in 0 until 10) {
                val a = -PI / 2 + PI * i / 5
                val r = if (i % 2 == 0) 8.4f else 3.7f
                val x = 12f + r * cos(a).toFloat()
                val y = 12.6f + r * sin(a).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    }
    val Text = icon("Text") {
        stroke {
            moveTo(5f, 7f); verticalLineTo(4.75f); horizontalLineTo(19f); verticalLineTo(7f)
            moveTo(12f, 4.75f); verticalLineTo(19.25f)
            moveTo(9.25f, 19.25f); horizontalLineTo(14.75f)
        }
    }
    val Pen = icon("Pen") {
        stroke {
            moveTo(12f, 3.5f); lineTo(17.5f, 10f); lineTo(15f, 17.5f); horizontalLineTo(9f); lineTo(6.5f, 10f); close()
            moveTo(12f, 3.5f); verticalLineTo(10.5f)
            moveTo(9f, 20.5f); horizontalLineTo(15f)
        }
        fill { circle(12f, 12f, 1.4f) }
    }
    val Pencil = icon("Pencil") {
        stroke {
            moveTo(4.5f, 19.5f); lineTo(5.5f, 15.2f); lineTo(15.6f, 5.1f)
            arcTo(2f, 2f, 0f, false, true, 18.4f, 5.1f); lineTo(18.9f, 5.6f)
            arcTo(2f, 2f, 0f, false, true, 18.9f, 8.4f); lineTo(8.8f, 18.5f); close()
            moveTo(13.5f, 7.2f); lineTo(16.8f, 10.5f)
        }
    }
    val Image = icon("Image") {
        stroke {
            roundRect(3.75f, 4.75f, 20.25f, 19.25f, 3f)
            moveTo(20.25f, 15f); lineTo(15.5f, 10.5f); lineTo(6f, 19.25f)
        }
        fill { circle(9f, 9.75f, 1.6f) }
    }
    val Layers = icon("Layers") {
        stroke {
            moveTo(12f, 4f); lineTo(20f, 8.5f); lineTo(12f, 13f); lineTo(4f, 8.5f); close()
            moveTo(4f, 12.5f); lineTo(12f, 17f); lineTo(20f, 12.5f)
            moveTo(4f, 16.25f); lineTo(12f, 20.75f); lineTo(20f, 16.25f)
        }
    }
    val Fill = icon("Fill") {
        stroke {
            moveTo(12f, 3.75f)
            curveTo(12f, 3.75f, 6f, 10.2f, 6f, 14.25f)
            arcTo(6f, 6f, 0f, false, false, 18f, 14.25f)
            curveTo(18f, 10.2f, 12f, 3.75f, 12f, 3.75f)
            close()
        }
    }
    val Stroke = icon("Stroke") {
        stroke {
            roundRect(4.25f, 4.25f, 19.75f, 19.75f, 3.5f)
            roundRect(8.75f, 8.75f, 15.25f, 15.25f, 1.25f)
        }
    }
    val Opacity = icon("Opacity") {
        stroke { circle(12f, 12f, 7.75f) }
        fill { moveTo(12f, 4.25f); arcTo(7.75f, 7.75f, 0f, false, true, 12f, 19.75f); close() }
    }
    val Corner = icon("Corner") {
        stroke {
            moveTo(5f, 19f); verticalLineTo(12f)
            arcTo(7f, 7f, 0f, false, true, 12f, 5f); horizontalLineTo(19f)
        }
    }
    val Size = icon("Size") {
        stroke {
            moveTo(4.5f, 9.5f); verticalLineTo(4.5f); horizontalLineTo(9.5f)
            moveTo(14.5f, 4.5f); horizontalLineTo(19.5f); verticalLineTo(9.5f)
            moveTo(19.5f, 14.5f); verticalLineTo(19.5f); horizontalLineTo(14.5f)
            moveTo(9.5f, 19.5f); horizontalLineTo(4.5f); verticalLineTo(14.5f)
        }
    }
    val Effects = icon("Effects") {
        stroke {
            roundRect(4f, 4f, 16f, 16f, 2.75f)
            moveTo(8f, 20f); horizontalLineTo(17.25f)
            arcTo(2.75f, 2.75f, 0f, false, false, 20f, 17.25f); verticalLineTo(8f)
        }
    }
    val AutoLayout = icon("AutoLayout") {
        stroke {
            roundRect(4.25f, 4.25f, 19.75f, 9.75f, 1.75f)
            roundRect(4.25f, 14.25f, 19.75f, 19.75f, 1.75f)
        }
    }
    val Arrange = icon("Arrange") {
        stroke {
            moveTo(4.5f, 4f); verticalLineTo(20f)
            roundRect(8.25f, 6f, 19.75f, 10.5f, 1.75f)
            roundRect(8.25f, 13.5f, 15.25f, 18f, 1.75f)
        }
    }
    val Export = icon("Export") {
        stroke {
            moveTo(12f, 15f); verticalLineTo(4.25f)
            moveTo(7.75f, 8.25f); lineTo(12f, 4.25f); lineTo(16.25f, 8.25f)
            moveTo(4.75f, 13.5f); verticalLineTo(17.25f)
            arcTo(2.5f, 2.5f, 0f, false, false, 7.25f, 19.75f); horizontalLineTo(16.75f)
            arcTo(2.5f, 2.5f, 0f, false, false, 19.25f, 17.25f); verticalLineTo(13.5f)
        }
    }
    val Group = icon("Group") {
        stroke {
            moveTo(4.25f, 8f); verticalLineTo(4.25f); horizontalLineTo(8f)
            moveTo(16f, 4.25f); horizontalLineTo(19.75f); verticalLineTo(8f)
            moveTo(19.75f, 16f); verticalLineTo(19.75f); horizontalLineTo(16f)
            moveTo(8f, 19.75f); horizontalLineTo(4.25f); verticalLineTo(16f)
            roundRect(8f, 8f, 16f, 16f, 1.5f)
        }
    }
    val Vector = icon("Vector") {
        stroke {
            moveTo(5f, 18f); curveTo(8f, 6f, 16f, 18f, 19f, 6f)
        }
        fill { circle(5f, 18f, 1.6f); circle(19f, 6f, 1.6f) }
    }
    val Marquee = icon("Marquee") {
        stroke {
            moveTo(4f, 7f); verticalLineTo(4f); horizontalLineTo(7f)
            moveTo(10.5f, 4f); horizontalLineTo(13.5f)
            moveTo(17f, 4f); horizontalLineTo(20f); verticalLineTo(7f)
            moveTo(20f, 10.5f); verticalLineTo(12f)
            moveTo(4f, 10.5f); verticalLineTo(13.5f)
            moveTo(4f, 17f); verticalLineTo(20f); horizontalLineTo(7f)
            moveTo(10.5f, 20f); horizontalLineTo(12f)
        }
        fill { moveTo(14f, 14f); lineTo(21f, 16.6f); lineTo(17.8f, 17.8f); lineTo(16.6f, 21f); close() }
    }
    val MultiSelect = icon("MultiSelect") {
        stroke {
            roundRect(3.75f, 3.75f, 13.25f, 13.25f, 2f)
            moveTo(16.5f, 8f); horizontalLineTo(18.25f); quadTo(20.25f, 8f, 20.25f, 10f); verticalLineTo(18.25f); quadTo(20.25f, 20.25f, 18.25f, 20.25f); horizontalLineTo(10f); quadTo(8f, 20.25f, 8f, 18.25f); verticalLineTo(16.5f)
            moveTo(6.5f, 8.5f); lineTo(8f, 10f); lineTo(10.75f, 7f)
        }
    }
    val View = icon("View") {
        stroke {
            moveTo(2.75f, 12f); quadTo(7f, 5f, 12f, 5f); quadTo(17f, 5f, 21.25f, 12f); quadTo(17f, 19f, 12f, 19f); quadTo(7f, 19f, 2.75f, 12f); close()
        }
        fill { circle(12f, 12f, 3f) }
    }
    val FxDropShadow = icon("FxDropShadow") {
        fill { roundRect(8f, 8f, 20.5f, 20.5f, 3f) }
        stroke { roundRect(3.75f, 3.75f, 16.25f, 16.25f, 2.5f) }
    }
    val FxInnerShadow = icon("FxInnerShadow") {
        stroke { roundRect(3.75f, 3.75f, 20.25f, 20.25f, 3f) }
        fillEvenOdd {
            moveTo(6.5f, 6.5f); lineTo(17.5f, 6.5f); lineTo(17.5f, 9f); lineTo(9f, 9f); lineTo(9f, 17.5f); lineTo(6.5f, 17.5f); close()
        }
    }
    val FxLayerBlur = icon("FxLayerBlur") {
        fill { circle(12f, 12f, 4.5f) }
        fill {
            circle(12f, 4.5f, 1f); circle(12f, 19.5f, 1f); circle(4.5f, 12f, 1f); circle(19.5f, 12f, 1f)
            circle(6.7f, 6.7f, 1f); circle(17.3f, 6.7f, 1f); circle(6.7f, 17.3f, 1f); circle(17.3f, 17.3f, 1f)
        }
    }
    val FxBackgroundBlur = icon("FxBackgroundBlur") {
        stroke { roundRect(3.75f, 5.75f, 20.25f, 18.25f, 3f) }
        fill {
            circle(8f, 10f, 1f); circle(12f, 10f, 1f); circle(16f, 10f, 1f)
            circle(8f, 14f, 1f); circle(12f, 14f, 1f); circle(16f, 14f, 1f)
        }
    }
    val FxNoise = icon("FxNoise") {
        fill {
            circle(5f, 5f, 1.1f); circle(10f, 4f, 0.9f); circle(15f, 6f, 1.1f); circle(19.5f, 4.5f, 0.8f)
            circle(6.5f, 10f, 0.9f); circle(12f, 9.5f, 1.2f); circle(17.5f, 11f, 1f)
            circle(4f, 15f, 1f); circle(9f, 14.5f, 1.1f); circle(14f, 15.5f, 0.9f); circle(19.5f, 16f, 1.1f)
            circle(6.5f, 19.5f, 1f); circle(12f, 20f, 0.8f); circle(17f, 19.5f, 1f)
        }
    }
    val FxGlass = icon("FxGlass") {
        stroke { roundRect(3.75f, 6.25f, 20.25f, 17.75f, 5.75f) }
        stroke { moveTo(7.25f, 11.5f); quadTo(7.4f, 9.6f, 9.75f, 9.5f) }
        fill { circle(16.25f, 14f, 1.1f) }
    }
    val Mask = icon("Mask") {
        stroke { roundRect(3.75f, 3.75f, 20.25f, 20.25f, 4f) }
        fill { circle(12f, 12f, 5f) }
    }
    val Icons = icon("Icons") {
        stroke {
            circle(7.5f, 7.5f, 3.75f)
            roundRect(13.25f, 3.75f, 20.25f, 10.75f, 1.5f)
            moveTo(7.5f, 13.5f); lineTo(11.25f, 20.25f); lineTo(3.75f, 20.25f); close()
        }
        fill { moveTo(16.75f, 13.25f); lineTo(17.9f, 15.6f); lineTo(20.5f, 16f); lineTo(18.6f, 17.8f); lineTo(19.1f, 20.4f); lineTo(16.75f, 19.2f); lineTo(14.4f, 20.4f); lineTo(14.9f, 17.8f); lineTo(13f, 16f); lineTo(15.6f, 15.6f); close() }
    }
    val Components = icon("Components") {
        stroke {
            moveTo(12f, 2.75f); lineTo(15.25f, 6f); lineTo(12f, 9.25f); lineTo(8.75f, 6f); close()
            moveTo(12f, 14.75f); lineTo(15.25f, 18f); lineTo(12f, 21.25f); lineTo(8.75f, 18f); close()
            moveTo(6f, 8.75f); lineTo(9.25f, 12f); lineTo(6f, 15.25f); lineTo(2.75f, 12f); close()
            moveTo(18f, 8.75f); lineTo(21.25f, 12f); lineTo(18f, 15.25f); lineTo(14.75f, 12f); close()
        }
    }
    val ShapeBuilder = icon("ShapeBuilder") {
        stroke {
            roundRect(4.25f, 6.25f, 15.75f, 17.75f, 1.75f)
            moveTo(3f, 21f); lineTo(21f, 3f)
        }
        fill { moveTo(15.75f, 8.25f); lineTo(15.75f, 15.75f); lineTo(8.25f, 15.75f); close() }
    }
    val BoolUnion = icon("BoolUnion") {
        fill { roundRect(4f, 4f, 15f, 15f, 2f); roundRect(9f, 9f, 20f, 20f, 2f) }
    }
    val BoolSubtract = icon("BoolSubtract") {
        fillEvenOdd { roundRect(4f, 4f, 15f, 15f, 2f); moveTo(9f, 9f); lineTo(15f, 9f); lineTo(15f, 15f); lineTo(9f, 15f); close() }
        stroke { roundRect(9.5f, 9.5f, 19.5f, 19.5f, 1.75f) }
    }
    val BoolIntersect = icon("BoolIntersect") {
        stroke { roundRect(4.5f, 4.5f, 14.5f, 14.5f, 1.75f); roundRect(9.5f, 9.5f, 19.5f, 19.5f, 1.75f) }
        fill { moveTo(9.5f, 9.5f); lineTo(14.5f, 9.5f); lineTo(14.5f, 14.5f); lineTo(9.5f, 14.5f); close() }
    }
    val BoolExclude = icon("BoolExclude") {
        fillEvenOdd { roundRect(4f, 4f, 15f, 15f, 2f); roundRect(9f, 9f, 20f, 20f, 2f) }
    }
}
