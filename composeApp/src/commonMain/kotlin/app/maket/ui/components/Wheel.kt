// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.components

import androidx.compose.foundation.verticalScroll as foundationVerticalScroll
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.round

/**
 * The first press of any mouse button. Compose's own awaitFirstDown answers only to the left one on a computer, so a
 * gesture that begins with it never hears a right click.
 */
suspend fun AwaitPointerEventScope.awaitAnyDown(): PointerInputChange {
    while (true) {
        val e = awaitPointerEvent()
        e.changes.firstOrNull { it.changedToDownIgnoreConsumed() }?.let { return it }
    }
}

/**
 * Wheel steps turned into one continuous glide: every notch adds to what is left to go, and each frame covers a part
 * of it that depends only on the time passed — the same at 60, 144 or 240 Hz, with no restart at each notch.
 */
class WheelGlide(private val scope: CoroutineScope, private val onEnd: suspend () -> Unit = {}, private val move: (Float) -> Boolean) {
    private var left = 0f
    private var tau = 0.075f
    private var job: Job? = null

    /** [soft]: a touchpad — it follows the fingers and only smooths out uneven steps. */
    fun add(px: Float, soft: Boolean) {
        if (left * px < 0f) left = 0f // turned round: at once, without finishing the old way first
        left += px
        tau = if (soft) 0.028f else 0.075f
        if (job?.isActive == true) return
        job = scope.launch {
            var last = 0L
            while (abs(left) > 0.4f) withFrameNanos { now ->
                val dt = if (last == 0L) 1f / 120f else ((now - last) / 1e9f).coerceIn(0.001f, 0.05f)
                last = now
                val s = left * (1f - exp(-dt / tau))
                left -= s
                if (!move(s)) left = 0f
            }
            left = 0f
            onEnd()
        }
    }

    fun stop() { left = 0f }
}

/** Whose turn the wheel is: lists inside lists all hear it, the innermost one that can still move takes it. */
internal object WheelTurn {
    var at = -1L
    var taken = false
}

private object NoConnection : NestedScrollConnection

private const val NOTCH_DP = 88

/** The mouse wheel over a vertical list, on a computer: an even glide in place of Compose's short restarts. */
fun Modifier.smoothWheel(state: ScrollableState, reverse: Boolean = false): Modifier =
    if (!app.maket.platform.isDesktopPlatform) this else composed {
        val scope = rememberCoroutineScope()
        val nested = remember { NestedScrollDispatcher() }
        val glide = remember(state) {
            WheelGlide(scope, onEnd = {
                // Bars and sheets that moved along come to rest
                nested.dispatchPreFling(Velocity.Zero)
                nested.dispatchPostFling(Velocity.Zero, Velocity.Zero)
            }) { s ->
                val pre = nested.dispatchPreScroll(Offset(0f, -s), NestedScrollSource.UserInput).y
                val rest = s + pre
                val dir = if (reverse) -1f else 1f
                val used = dir * state.dispatchRawDelta(dir * rest)
                nested.dispatchPostScroll(Offset(0f, -used), Offset(0f, -(rest - used)), NestedScrollSource.UserInput)
                abs(pre) > 0.001f || abs(used) > 0.001f || abs(rest) < 0.01f
            }
        }
        val step = with(LocalDensity.current) { NOTCH_DP.dp.toPx() }
        nestedScroll(NoConnection, nested).pointerInput(state, step) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    if (e.type != PointerEventType.Scroll) continue
                    val c = e.changes.firstOrNull() ?: continue
                    val m = e.keyboardModifiers
                    val d = c.scrollDelta
                    if (m.isShiftPressed || m.isCtrlPressed || m.isMetaPressed || abs(d.x) > abs(d.y) || d.y == 0f) continue
                    if (!c.isConsumed) { WheelTurn.at = c.uptimeMillis; WheelTurn.taken = false; c.consume() }
                    else if (WheelTurn.at != c.uptimeMillis) continue
                    // On the way back up the innermost list is asked first
                    awaitPointerEvent(PointerEventPass.Main)
                    if (WheelTurn.taken) continue
                    val forward = (d.y > 0f) != reverse
                    if (if (forward) state.canScrollForward else state.canScrollBackward) {
                        WheelTurn.taken = true
                        glide.add(d.y * step, soft = d.y != round(d.y))
                    }
                }
            }
        }
    }

/** Drop-in for foundation's verticalScroll with the smooth wheel. */
fun Modifier.verticalScroll(state: androidx.compose.foundation.ScrollState, enabled: Boolean = true): Modifier =
    this.then(if (enabled) Modifier.smoothWheel(state) else Modifier).foundationVerticalScroll(state, enabled)

/** Drop-in for LazyColumn with the smooth wheel. */
@Composable
fun LazyColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    reverseLayout: Boolean = false,
    verticalArrangement: Arrangement.Vertical = if (!reverseLayout) Arrangement.Top else Arrangement.Bottom,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    flingBehavior: FlingBehavior = ScrollableDefaults.flingBehavior(),
    userScrollEnabled: Boolean = true,
    content: LazyListScope.() -> Unit,
) = androidx.compose.foundation.lazy.LazyColumn(
    modifier = modifier.smoothWheel(state, reverseLayout), state = state, contentPadding = contentPadding, reverseLayout = reverseLayout,
    verticalArrangement = verticalArrangement, horizontalAlignment = horizontalAlignment, flingBehavior = flingBehavior,
    userScrollEnabled = userScrollEnabled, content = content,
)

/** Drop-in for LazyVerticalGrid with the smooth wheel. */
@Composable
fun LazyVerticalGrid(
    columns: GridCells,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    reverseLayout: Boolean = false,
    verticalArrangement: Arrangement.Vertical = if (!reverseLayout) Arrangement.Top else Arrangement.Bottom,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    flingBehavior: FlingBehavior = ScrollableDefaults.flingBehavior(),
    userScrollEnabled: Boolean = true,
    content: LazyGridScope.() -> Unit,
) = androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
    columns = columns, modifier = modifier.smoothWheel(state, reverseLayout), state = state, contentPadding = contentPadding, reverseLayout = reverseLayout,
    verticalArrangement = verticalArrangement, horizontalArrangement = horizontalArrangement, flingBehavior = flingBehavior,
    userScrollEnabled = userScrollEnabled, content = content,
)
