// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Content fades out softly at the edges instead of being cut off — for scrolling rows and panels.
 * [start]/[end] are the fade lengths at the two ends of the given axis.
 */
fun Modifier.fadingEdges(horizontal: Boolean, start: Dp = 20.dp, end: Dp = 20.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val len = if (horizontal) size.width else size.height
        if (len <= 0f) return@drawWithContent
        val a = (start.toPx() / len).coerceIn(0f, 0.45f)
        val b = (end.toPx() / len).coerceIn(0f, 0.45f)
        val stops = arrayOf(0f to Color.Transparent, a to Color.Black, (1f - b) to Color.Black, 1f to Color.Transparent)
        val brush = if (horizontal) Brush.horizontalGradient(*stops, startX = 0f, endX = size.width)
        else Brush.verticalGradient(*stops, startY = 0f, endY = size.height)
        drawRect(brush, Offset.Zero, size, blendMode = BlendMode.DstIn)
    }
