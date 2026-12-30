// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.icons.filledForm
import app.maket.ui.theme.isExpressive

/**
 * Something to do, as a cell of a sheet: its picture and its name. [on]: a switch that is on now. [shape] and [tone] set the
 * picture apart from its neighbours (Expressive); without them it is as the others of its group.
 */
class Cell(val icon: ImageVector, val label: String, val danger: Boolean = false, val on: Boolean = false, val shape: Radius? = null, val tone: CellTone? = null, val onClick: () -> Unit)

/** The colours and the shape the pictures of a group of cells sit in (Expressive). */
enum class CellTone { PRIMARY, SECONDARY, TERTIARY }

/** A cell's own ground: a step above the sheet it lies on, in both themes. */
@Composable
fun cellColor(): Color = MaterialTheme.colorScheme.let { if (it.surface.luminance() < 0.5f) it.surfaceContainerHigh else it.surfaceContainerLowest }

/** A card on a sheet: white on the tinted one in the light Expressive, a step off it otherwise. */
@Composable
fun sheetCard(): Color = if (isExpressive) cellColor() else MaterialTheme.colorScheme.surfaceContainerHigh

/**
 * Cells two by two (more on a wide sheet). Expressive: one segmented card — large corners on the outside, small ones where the
 * cells meet — each picture in a shape that rounds out under the finger. Material 3: plain rows of icon and name. All names of
 * a sheet are set in one size, the one at which its longest word ([words]) still stands on a line.
 */
@Composable
fun CellGrid(cells: List<Cell>, modifier: Modifier = Modifier, tone: CellTone = CellTone.SECONDARY, words: List<String> = cells.map { it.label }) {
    if (cells.isEmpty()) return
    val e = isExpressive; val gap = if (e) 3.dp else 0.dp
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val cols = if (maxWidth >= 540.dp) 3 else 2
        val w = (maxWidth - gap * (cols - 1)) / cols
        val style = fittingStyle(words, MaterialTheme.typography.labelLarge, w - (if (e) CellStart + CellPicture + CellGap else 24.dp + 16.dp + 8.dp) - 6.dp)
        val rows = cells.chunked(cols)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            rows.forEachIndexed { r, line ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    line.forEachIndexed { c, cell ->
                        // (the last one, alone in its row, takes the row: no hole in the card)
                        if (e) CardCell(cell, cell.tone ?: tone, style, Modifier.weight(1f).fillMaxHeight(), topStart = r == 0 && c == 0, topEnd = r == 0 && c == line.lastIndex, bottomStart = r == rows.lastIndex && c == 0,
                            bottomEnd = r == rows.lastIndex && c == line.lastIndex)
                        else PlainCell(cell, style, Modifier.width(w).fillMaxHeight())
                    }
                }
            }
        }
    }
}

private val CellStart = 10.dp
private val CellPicture = 40.dp
private val CellGap = 10.dp

@Composable
private fun CardCell(cell: Cell, tone: CellTone, style: TextStyle, modifier: Modifier, topStart: Boolean, topEnd: Boolean, bottomStart: Boolean, bottomEnd: Boolean) {
    val colors = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    // A pressed cell rounds all its corners, as the items of Expressive lists do
    val inner by animateDpAsState(if (pressed) 20.dp else 6.dp, Motion.fastSpatial(), label = "cell")
    fun r(outer: Boolean): Dp = (if (outer) 22.dp else inner).coerceAtLeast(0.dp)
    val bg by animateColorAsState(if (cell.on) colors.secondaryContainer else cellColor(), Motion.fastEffects(), label = "cellBg")
    val (box, ink) = when {
        cell.danger -> colors.errorContainer to colors.onErrorContainer
        cell.on -> colors.primary to colors.onPrimary
        tone == CellTone.PRIMARY -> colors.primaryContainer to colors.onPrimaryContainer
        tone == CellTone.TERTIARY -> colors.tertiaryContainer to colors.onTertiaryContainer
        else -> colors.secondaryContainer to colors.onSecondaryContainer
    }
    Row(
        modifier.heightIn(min = 58.dp).clip(RoundedCornerShape(topStart = r(topStart), topEnd = r(topEnd), bottomStart = r(bottomStart), bottomEnd = r(bottomEnd))).background(bg)
            .clickable(interactionSource = source, indication = ripple()) { Haptics.play(Haptic.CLICK); cell.onClick() }
            .padding(start = CellStart, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShapeAvatar(cell.shape ?: when (tone) { CellTone.PRIMARY -> UiShapes.Cookie9; CellTone.SECONDARY -> UiShapes.Cushion; CellTone.TERTIARY -> UiShapes.Sunny }, box, pressed, size = CellPicture) {
            Icon(if (cell.on) cell.icon.filledForm() else cell.icon, null, Modifier.size(22.dp), tint = ink)
        }
        Spacer(Modifier.width(CellGap))
        Text(cell.label, style = style, color = if (cell.on) colors.onSecondaryContainer else colors.onSurface, maxLines = 3, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun PlainCell(cell: Cell, style: TextStyle, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (cell.on) colors.secondaryContainer else Color.Transparent, Motion.effects(), label = "cellBg")
    Row(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(bg).clickable { Haptics.play(Haptic.CLICK); cell.onClick() }.padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (cell.on) cell.icon.filledForm() else cell.icon, null, Modifier.size(24.dp), tint = if (cell.danger) colors.error else if (cell.on) colors.onSecondaryContainer else colors.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Text(cell.label, style = style, color = if (cell.danger) colors.error else colors.onSurface, maxLines = 3, modifier = Modifier.weight(1f))
    }
}

/**
 * The few things done most, in one row over the rest. Expressive: a connected group of tall filled buttons. Material 3: tonal
 * pills with their names under them, like the items of a navigation bar.
 */
@Composable
fun HeroCells(cells: List<Cell>, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme; val e = isExpressive; val gap = if (e) 3.dp else 0.dp
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val w = (maxWidth - gap * (cells.size - 1)) / cells.size.coerceAtLeast(1)
        // Whole names on one line if that takes little; otherwise they wrap between words
        val base = MaterialTheme.typography.labelMedium
        val whole = fittingStyle(cells.map { it.label.replace(' ', '\u00A0') }, base, w - 12.dp)
        val style = if (whole.fontSize.value >= base.fontSize.value * 0.84f) whole else fittingStyle(cells.map { it.label }, base, w - 12.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            cells.forEachIndexed { i, cell ->
                val source = remember { MutableInteractionSource() }
                val pressed by source.collectIsPressedAsState()
                val bg = if (cell.danger) colors.errorContainer else if (e) colors.primary else colors.secondaryContainer
                val ink = if (cell.danger) colors.onErrorContainer else if (e) colors.onPrimary else colors.onSecondaryContainer
                if (e) {
                    val inner by animateDpAsState(if (pressed) 28.dp else 10.dp, Motion.fastSpatial(), label = "hero")
                    val start = if (i == 0) 28.dp else inner.coerceAtLeast(0.dp); val end = if (i == cells.lastIndex) 28.dp else inner.coerceAtLeast(0.dp)
                    Column(
                        Modifier.width(w).height(76.dp).clip(RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end)).background(bg)
                            .clickable(interactionSource = source, indication = ripple()) { Haptics.play(Haptic.CLICK); cell.onClick() },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(cell.icon, null, Modifier.size(24.dp), tint = ink)
                        Spacer(Modifier.height(6.dp))
                        Text(cell.label, style = style, color = ink, maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 4.dp))
                    }
                } else Column(
                    Modifier.width(w).clip(RoundedCornerShape(16.dp)).clickable(interactionSource = source, indication = null) { Haptics.play(Haptic.CLICK); cell.onClick() }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(width = 60.dp, height = 40.dp).clip(RoundedCornerShape(20.dp)).background(bg).indication(source, ripple()), contentAlignment = Alignment.Center) { Icon(cell.icon, null, Modifier.size(24.dp), tint = ink) }
                    Spacer(Modifier.height(6.dp))
                    Text(cell.label, style = style, color = colors.onSurface, maxLines = 2, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** [base] no larger than lets the longest word of [texts] stand on a line [room] wide: names wrap between words, never inside one. */
@Composable
fun fittingStyle(texts: List<String>, base: TextStyle, room: Dp): TextStyle {
    val measurer = rememberTextMeasurer(); val density = LocalDensity.current
    return remember(texts, base, room, density) {
        val widest = texts.flatMap { it.split(' ', '-') }.distinct().maxOfOrNull { measurer.measure(it, base, softWrap = false).size.width } ?: 0
        val k = if (widest <= 0) 1f else (with(density) { room.toPx() } - 1f) / widest
        if (k >= 1f) base else base.copy(fontSize = base.fontSize * k.coerceAtLeast(0.6f), letterSpacing = base.letterSpacing * 0f)
    }
}

/**
 * Columns wide enough for the longest word of [labels], all in one size of type: a name is never cut or broken in the
 * middle of a word. [content] gets the number of columns, their width and the style of the names.
 */
@Composable
fun LabelledGrid(labels: List<String>, modifier: Modifier = Modifier, content: @Composable (cols: Int, width: Dp, label: TextStyle) -> Unit) {
    val measurer = rememberTextMeasurer(); val density = androidx.compose.ui.platform.LocalDensity.current
    val base = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp, lineHeight = 15.sp, fontSize = 11.5.sp)
    val word = remember(labels, base, density) { with(density) { (labels.flatMap { it.split(' ') }.distinct().maxOfOrNull { measurer.measure(it, base, softWrap = false).size.width } ?: 0).toDp() + 1.dp } }
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        // Four in a row on a phone: for that the type may lose a tenth of its size
        val inner = 4.dp
        val cols = (maxWidth / (word * 0.88f + inner)).toInt().coerceIn(2, 8).let { c -> minOf(c, (maxWidth / 72.dp).toInt().coerceAtLeast(2)) }
        val w = maxWidth / cols
        val k = ((w - inner) / word).coerceAtMost(1f)
        Column { content(cols, w, if (k < 1f) base.copy(fontSize = base.fontSize * k) else base) }
    }
}
