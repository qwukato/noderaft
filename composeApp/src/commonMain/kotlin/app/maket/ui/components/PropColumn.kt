// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/*
 * Property panels are long runs of fields. This column shows which of them belong together: a group begins at every
 * subheader ([GroupLabel]) or wherever a child asks for it, and each design marks the groups in its own way.
 */

private class PropGroupMark(val alone: Boolean) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?) = this@PropGroupMark
}

/** Begins a new group in a [PropColumn] with this child. */
fun Modifier.propStart(): Modifier = this.then(PropGroupMark(false))

/** This child is a group of its own in a [PropColumn]. */
fun Modifier.propAlone(): Modifier = this.then(PropGroupMark(true))

/** The tone of a group's card: a step away from the sheet it lies on and from the fields that lie on it. */
@Composable
fun propCardColor(): Color {
    val c = MaterialTheme.colorScheme
    return if (c.surface.luminance() < 0.5f) c.surfaceContainerHigh else c.surfaceContainerLowest
}

/**
 * Fields in groups. Expressive ([cards]): segmented cards — large corners on the outer ends, small ones where the
 * cards meet, a thin gap between them. Material 3: groups on the sheet itself, parted by inset dividers.
 */
@Composable
fun PropColumn(cards: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    // Where the groups landed (top and bottom, px): written by layout, read when drawing
    var groups by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    val card = propCardColor()
    val line = MaterialTheme.colorScheme.outlineVariant
    Layout(
        content,
        modifier.drawBehind {
            if (cards) {
                val side = 12.dp.toPx(); val outer = CornerRadius(22.dp.toPx()); val inner = CornerRadius(6.dp.toPx())
                groups.forEachIndexed { i, (a, b) ->
                    val top = if (i == 0) outer else inner
                    val bottom = if (i == groups.lastIndex) outer else inner
                    drawPath(Path().apply { addRoundRect(RoundRect(Rect(side, a, size.width - side, b), top, top, bottom, bottom)) }, card)
                }
            } else groups.drop(1).forEach { (a, _) ->
                val inset = 16.dp.toPx()
                drawLine(line, Offset(inset, a), Offset(size.width - inset, a), 1.dp.toPx())
            }
        },
    ) { children: List<Measurable>, c: Constraints ->
        val side = if (cards) 12.dp.roundToPx() else 0
        val pad = if (cards) 14.dp.roundToPx() else 0
        val row = 12.dp.roundToPx()
        // Between groups: the seam of the cards, or the divider with air on both sides
        val seam = if (cards) 3.dp.roundToPx() else 0
        val above = 14.dp.roundToPx(); val below = 12.dp.roundToPx()
        val w = c.maxWidth
        val inside = Constraints(maxWidth = (w - side * 2).coerceAtLeast(0))
        val placed = children.map { it.measure(inside) }
        val ys = IntArray(placed.size)
        val found = ArrayList<Pair<Float, Float>>()
        var y = 0
        var begin = -1
        var fresh = true
        var after = false
        for (i in placed.indices) {
            val p = placed[i]
            ys[i] = y
            if (p.height == 0) continue
            val mark = children[i].parentData as? PropGroupMark
            val starts = begin < 0 || mark != null || after
            after = mark?.alone == true
            if (starts) {
                if (begin >= 0) {
                    y += if (cards) pad else above
                    found += begin.toFloat() to y.toFloat()
                    y += seam
                }
                begin = y
                y += if (cards) pad else if (found.isEmpty()) 0 else below
                fresh = true
            }
            if (!fresh) y += row
            fresh = false
            ys[i] = y
            y += p.height
        }
        if (begin >= 0) { y += pad; found += begin.toFloat() to y.toFloat() }
        if (found != groups) groups = found
        layout(w, y.coerceIn(c.minHeight, c.maxHeight)) { placed.forEachIndexed { i, p -> p.place(side, ys[i]) } }
    }
}
