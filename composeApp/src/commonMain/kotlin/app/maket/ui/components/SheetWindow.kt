// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.maket.ui.theme.isExpressive

/**
 * What scrolls in a sheet goes under its header behind a rounded edge, as wide as the cards ([side] is their distance from the
 * sheet's own edge) — not behind a straight cut. Nothing is rounded while the list stands at its beginning: the corners grow
 * with the first bit of scrolling, so a heading at the very top keeps its letters whole. Goes before the scroll itself.
 */
@Composable
fun Modifier.sheetWindow(side: Dp = 16.dp, radius: Dp = if (isExpressive) 24.dp else 16.dp, scrolled: () -> Int): Modifier = graphicsLayer {
    shape = Window(side.toPx(), minOf(radius.toPx(), scrolled().toFloat()).coerceAtLeast(0f))
    clip = true
}

@Composable
fun Modifier.sheetWindow(state: ScrollState, side: Dp = 16.dp): Modifier = sheetWindow(side) { state.value }

@Composable
fun Modifier.sheetWindow(state: LazyListState, side: Dp = 16.dp): Modifier = sheetWindow(side) { if (state.firstVisibleItemIndex > 0) Int.MAX_VALUE else state.firstVisibleItemScrollOffset }

@Composable
fun Modifier.sheetWindow(state: LazyGridState, side: Dp = 16.dp): Modifier = sheetWindow(side) { if (state.firstVisibleItemIndex > 0) Int.MAX_VALUE else state.firstVisibleItemScrollOffset }

/** Rounded at the top between the [side]s; below its corners as wide as the sheet, for the rows that slide off its edges. */
private data class Window(val side: Float, val r: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        if (r < 0.5f || size.width <= side * 2 || size.height <= r) return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        val top = Path().apply { addRoundRect(RoundRect(side, 0f, size.width - side, size.height, topLeftCornerRadius = CornerRadius(r), topRightCornerRadius = CornerRadius(r))) }
        val rest = Path().apply { addRect(Rect(0f, r, size.width, size.height)) }
        return Outline.Generic(Path.combine(PathOperation.Union, top, rest))
    }
}
