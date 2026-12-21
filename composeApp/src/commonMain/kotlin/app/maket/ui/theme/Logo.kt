// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * The noderaft mark: two columns of soft tiles over tall pills, joined by a bridge — an "H"-like node raft.
 * Designed in a 356 × 401 box.
 */

internal const val MW = 356f
internal const val MH = 401f

/** One piece of the mark: its box, corner radii (tl, tr, br, bl) and colour. */
internal class Piece(val l: Float, val t: Float, val w: Float, val h: Float, val tl: Float, val tr: Float, val br: Float, val bl: Float, val color: Long)

private const val R = 66.75f
internal val PIECES = listOf(
    Piece(0f, 133.5f, 133.5f, 267f, R, R, R, R, 0xFF684DAB),        // left pill
    Piece(222.5f, 133.5f, 133.5f, 267f, R, R, R, R, 0xFF9A82DB),    // right pill
    Piece(0f, 133.5f, 133.5f, 133.5f, R, 0f, R, R, 0xFFB69DF8),     // left middle
    Piece(0f, 0f, 133.5f, 133.5f, R, R, 0f, R, 0xFF684DAB),         // left top
    Piece(222.5f, 0f, 133.5f, 133.5f, R, R, R, 0f, 0xFFB69DF8),     // right top
    Piece(222.5f, 133.5f, 133.5f, 133.5f, 0f, R, R, R, 0xFF684DAB), // right middle
    Piece(133.5f, 133.5f, 89f, 133.5f, 44.5f, 44.5f, 44.5f, 44.5f, 0xFFD0BCFF), // bridge
)

/**
 * Draws the mark centred in the draw area, [inset] px from its edges.
 * With [color] the whole mark is one colour (monochrome); otherwise the brand purples.
 */
fun DrawScope.drawMaketMark(color: Color? = null, inset: Float = 0f) {
    val aw = size.width - inset * 2
    val ah = size.height - inset * 2
    val s = minOf(aw / MW, ah / MH)
    val ox = (size.width - MW * s) / 2f
    val oy = (size.height - MH * s) / 2f
    for (p in PIECES) {
        val path = Path().apply {
            addRoundRect(
                RoundRect(
                    Rect(Offset(ox + p.l * s, oy + p.t * s), androidx.compose.ui.geometry.Size(p.w * s, p.h * s)),
                    CornerRadius(p.tl * s), CornerRadius(p.tr * s), CornerRadius(p.br * s), CornerRadius(p.bl * s),
                ),
            )
        }
        drawPath(path, color ?: Color(p.color))
    }
}

/** The app icon as a tile: the mark on a black rounded square. */
fun DrawScope.drawMaketTile() {
    val corner = size.minDimension * 0.28f
    drawRoundRect(Color.Black, cornerRadius = CornerRadius(corner, corner))
    drawMaketMark(inset = size.minDimension * 0.19f)
}

/** Logo tile like the app icon. */
@Composable
fun MaketLogo(size: Dp = 40.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) { drawMaketTile() }
}

/** The bare mark, in brand colours or in one [color]. */
@Composable
fun MaketMark(size: Dp, color: Color? = null, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) { drawMaketMark(color) }
}
