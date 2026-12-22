// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.tr

/** Pixels across the loupe (odd: the middle one is the colour taken). */
private const val LOUPE = 11

/**
 * The eyedropper over the canvas. Touch: put a finger down, slide it, lift to take the colour — the loupe floats above
 * the finger with the pixels around the point and its hex. Mouse: the loupe follows the pointer, a click takes it.
 */
@Composable
internal fun EyedropperOverlay(state: EditorState, modifier: Modifier = Modifier, pick: (Long) -> Unit) {
    val latest by rememberUpdatedState(pick)
    var at by remember { mutableStateOf<Offset?>(null) }
    fun close() { state.eyedropper = null; state.eyedropperRaw = false }
    Box(
        modifier.fillMaxSize()
            .pointerInput(state) {
                // Mouse: the loupe is there before the click
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        if (e.type == PointerEventType.Move && e.changes.none { it.pressed }) at = e.changes.first().position
                        if (e.type == PointerEventType.Exit && e.changes.none { it.pressed }) at = null
                    }
                }
            }
            .pointerInput(state) {
                awaitEachGesture {
                    var ch = awaitPointerEvent().changes.first()
                    if (!ch.pressed) return@awaitEachGesture
                    at = ch.position
                    ch.consume()
                    while (true) {
                        val e = awaitPointerEvent()
                        // A second finger: not a pick (nothing is taken by accident)
                        if (e.changes.count { it.pressed } > 1) {
                            e.changes.forEach { it.consume() }
                            at = null
                            while (awaitPointerEvent().changes.any { it.pressed }) Unit
                            return@awaitEachGesture
                        }
                        ch = e.changes.first()
                        at = ch.position
                        ch.consume()
                        if (!ch.pressed) break
                    }
                    val c = state.colorAt(state.toWorld(ch.position))
                    Haptics.play(Haptic.CONFIRM)
                    close()
                    latest(c)
                }
            },
    ) {
        val p = at
        if (p != null) Loupe(state, p)
        Surface(
            shape = CircleShape, color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface, shadowElevation = 3.dp,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 80.dp),
        ) {
            Row(Modifier.padding(start = 16.dp, end = 4.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Colorize, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Slide to a colour and lift", "Ведите к цвету и отпустите"), style = MaterialTheme.typography.bodyMedium)
                IconButton(onClick = { Haptics.play(Haptic.CLICK); close() }) { Icon(Icons.Outlined.Close, tr("Cancel", "Отмена"), Modifier.size(20.dp)) }
            }
        }
    }
}

@Composable
private fun Loupe(state: EditorState, p: Offset) {
    val px = remember(p, state.document, state.scale, state.offset) { state.pixelsAround(state.toWorld(p), LOUPE) } ?: return
    val mid = px[px.size / 2].toLong() and 0xFFFFFFL
    val hex = "#" + mid.toString(16).padStart(6, '0').uppercase()
    val ring = Color((mid or 0xFF000000L).toInt())
    Canvas(Modifier.fillMaxSize()) {
        val r = 52.dp.toPx()
        // Above the finger; under it when there is no room at the top
        val cy = if (p.y - r - 44.dp.toPx() > 0f) p.y - r - 44.dp.toPx() else p.y + r + 44.dp.toPx()
        val c = Offset(p.x.coerceIn(r + 8.dp.toPx(), (size.width - r - 8.dp.toPx()).coerceAtLeast(r + 8.dp.toPx())), cy)
        drawCircle(Color.Black.copy(alpha = 0.22f), r + 8.dp.toPx(), c + Offset(0f, 2.dp.toPx()))
        // The ring is the colour itself, with a white edge so it reads on anything
        drawCircle(Color.White, r + 7.dp.toPx(), c)
        drawCircle(ring, r + 5.dp.toPx(), c)
        val cell = r * 2f / LOUPE
        clipPath(Path().apply { addOval(Rect(c, r)) }) {
            for (y in 0 until LOUPE) for (x in 0 until LOUPE) {
                drawRect(Color(px[y * LOUPE + x] or (0xFF shl 24)), Offset(c.x - r + x * cell, c.y - r + y * cell), Size(cell + 0.6f, cell + 0.6f))
            }
        }
        val o = Offset(c.x - cell / 2f, c.y - cell / 2f)
        drawRect(Color.Black, o - Offset(1.dp.toPx(), 1.dp.toPx()), Size(cell + 2.dp.toPx(), cell + 2.dp.toPx()), style = Stroke(1.dp.toPx()))
        drawRect(Color.White, o, Size(cell, cell), style = Stroke(1.5.dp.toPx()))
        // The very point under the finger
        drawCircle(Color.White, 5.dp.toPx(), p, style = Stroke(2.dp.toPx()))
        drawCircle(Color.Black.copy(alpha = 0.6f), 6.5.dp.toPx(), p, style = Stroke(1.dp.toPx()))
    }
    Box(Modifier.fillMaxSize().padding(bottom = 96.dp), contentAlignment = Alignment.BottomCenter) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface, shadowElevation = 3.dp) {
            Row(Modifier.padding(horizontal = 16.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(20.dp).clip(CircleShape).background(ring).border(1.dp, MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.4f), CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(hex, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
