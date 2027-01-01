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
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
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
 * The way a wheel still has to go, covered without a single jolt: a notch doesn't start the motion at full speed but
 * bends the one there is, and it dies away just as softly (a critically damped spring, exact for any frame time).
 * A touchpad already moves evenly: it is followed closely and only smoothed a little.
 */
class GlideWay {
    var left = 0f
        private set
    private var speed = 0f
    private var soft = false

    fun add(d: Float, soft: Boolean) {
        // Turned round: at once, without finishing the old way first
        if (left * d < 0f) { left = 0f; speed = 0f }
        left += d
        this.soft = soft
    }

    /** What to move in this frame; [done] below that much is finished off at once. */
    fun step(dt: Float, done: Float): Float {
        if (left == 0f) return 0f
        val was = left
        if (soft) { left *= exp(-dt / 0.026f); speed = (was - left) / dt }
        else {
            val w = 25f
            val c = w * left - speed
            val e = exp(-w * dt)
            left = (left + c * dt) * e
            speed = -(c * e - w * left)
            if (left * was < 0f) left = 0f
        }
        if (abs(left) < done) { left = 0f; speed = 0f }
        return was - left
    }

    fun stop() { left = 0f; speed = 0f }
}

/**
 * Wheel steps turned into one continuous glide: every notch adds to what is left to go, and each frame covers a part
 * of it that depends only on the time passed — the same at 60, 144 or 240 Hz, with no restart at each notch.
 */
class WheelGlide(private val scope: CoroutineScope, private val onEnd: suspend () -> Unit = {}, private val move: (Float) -> Boolean) {
    private val way = GlideWay()
    private var job: Job? = null

    /** [soft]: a touchpad — it follows the fingers and only smooths out uneven steps. */
    fun add(px: Float, soft: Boolean) {
        way.add(px, soft)
        if (job?.isActive == true) return
        job = scope.launch {
            var last = 0L
            while (way.left != 0f) withFrameNanos { now ->
                val dt = if (last == 0L) 1f / 120f else ((now - last) / 1e9f).coerceIn(0.001f, 0.05f)
                last = now
                if (!move(way.step(dt, 0.4f))) way.stop()
            }
            onEnd()
        }
    }

    fun stop() = way.stop()
}

/** Whose turn the wheel is: lists inside lists all hear it, the innermost one that can still move takes it. */
internal object WheelTurn {
    var at = -1L
    var taken = false
    /** Who moved last and when: a wheel turned without a pause stays with the list it began on, whatever slides under it. */
    var owner: Any? = null
    var ownerAt = -1L
    fun free(who: Any, now: Long) = owner === who || now - ownerAt > 350L
    fun take(who: Any, now: Long) { taken = true; owner = who; ownerAt = now }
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
                        WheelTurn.take(state, c.uptimeMillis)
                        glide.add(d.y * step, soft = d.y != round(d.y))
                    }
                }
            }
        }
    }

/**
 * Moving a list by dragging it with the mouse: a row with either button (left or the wheel pressed), a column with the
 * wheel pressed. Compose itself lets only fingers do that. It glides on a little when let go.
 */
fun Modifier.mouseDrag(state: ScrollableState, vertical: Boolean, reverse: Boolean = false): Modifier =
    if (!app.maket.platform.isDesktopPlatform) this else composed {
        val scope = rememberCoroutineScope()
        val job = remember { arrayOfNulls<Job>(1) }
        pointerInput(state, vertical, reverse) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull() ?: continue
                    if (e.type != PointerEventType.Press || c.type != androidx.compose.ui.input.pointer.PointerType.Mouse) continue
                    job[0]?.cancel()
                    val middle = e.buttons.isTertiaryPressed
                    if (c.isConsumed || !(middle || (!vertical && e.buttons.isPrimaryPressed)) || !(state.canScrollForward || state.canScrollBackward)) continue
                    val from = c.position
                    val slop = (if (middle) 2.dp else 5.dp).toPx()
                    var last = if (vertical) from.y else from.x
                    var on = false
                    val speed = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    while (true) {
                        val m = awaitPointerEvent(PointerEventPass.Initial)
                        val h = m.changes.firstOrNull { it.id == c.id } ?: break
                        if (h.changedToUpIgnoreConsumed() || !h.pressed) { if (on) h.consume(); break }
                        val at = if (vertical) h.position.y else h.position.x
                        val other = if (vertical) h.position.x - from.x else h.position.y - from.y
                        if (!on) {
                            if (abs(at - last) > slop && abs(at - last) >= abs(other)) { on = true; last = at }
                            else if (!middle && abs(other) > slop) break
                        }
                        if (on) {
                            val d = last - at; last = at
                            state.dispatchRawDelta(if (reverse) -d else d)
                            speed.addPosition(h.uptimeMillis, h.position)
                            h.consume()
                        }
                    }
                    if (!on) continue
                    val v0 = speed.calculateVelocity().let { -(if (vertical) it.y else it.x) }.let { if (reverse) -it else it }
                    if (abs(v0) > 80f) job[0] = scope.launch {
                        var v = v0; var t0 = 0L
                        while (abs(v) > 12f) withFrameNanos { now ->
                            val dt = if (t0 == 0L) 1f / 120f else ((now - t0) / 1e9f).coerceIn(0.001f, 0.05f)
                            t0 = now
                            if (abs(state.dispatchRawDelta(v * dt)) < 0.001f) v = 0f
                            v *= exp(-dt / 0.28f)
                        }
                    }
                }
            }
        }
    }

/**
 * A drag of the mouse sideways that no edge of the screen stops (Figma): at the edge the mouse comes out on the other side and goes on.
 * Where an app may not move the mouse, the value goes on by itself while the mouse is held against the edge.
 */
internal class EndlessDrag(private var x: Float) {
    private var jump = 0f

    /** How far the mouse has gone since the last time; [now] is its place. */
    fun by(now: Float): Float {
        val d = now - x
        x = now
        // The first word from the other side: that leap wasn't the hand's. (Older ones may still come from this side.)
        if (jump != 0f && d * jump > 0f && abs(d) > abs(jump) * 0.5f) { jump = 0f; return 0f }
        if (jump == 0f) jump = app.maket.platform.wrapMouse()
        return d
    }

    /** -1 or 1 while the mouse stands at the window's edge and can't be taken further. */
    internal val wall: Int get() = if (app.maket.platform.canWrapMouse || Hand.width <= 0f) 0 else if (Hand.x in -2f..1.5f) -1 else if (Hand.x in Hand.width - 2.5f..Hand.width + 2f) 1 else 0

}

/** The next event of the mouse; while it is held at a wall, [onward] is told how far it would have gone. */
internal suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.awaitDrag(drag: EndlessDrag?, onward: (Float) -> Unit): androidx.compose.ui.input.pointer.PointerEvent {
    while (drag != null && drag.wall != 0) {
        withTimeoutOrNull(16L) { awaitPointerEvent(PointerEventPass.Initial) }?.let { return it }
        onward(drag.wall * 5f * density)
    }
    return awaitPointerEvent(PointerEventPass.Initial)
}

/**
 * A value changed by dragging sideways over it: with the wheel pressed anywhere on it, and with the left button when
 * [left]. Shift goes ten times faster, Alt ten times finer. [perPx]: how much one dp of the way is worth.
 */
fun Modifier.mouseScrub(value: Float, range: ClosedFloatingPointRange<Float>, perPx: Float, left: Boolean = false, onChange: (Float) -> Unit): Modifier =
    if (!app.maket.platform.isDesktopPlatform) this else composed {
        val now = androidx.compose.runtime.rememberUpdatedState(value)
        val change = androidx.compose.runtime.rememberUpdatedState(onChange)
        val per = androidx.compose.runtime.rememberUpdatedState(perPx)
        val span = androidx.compose.runtime.rememberUpdatedState(range)
        (if (left) Modifier.pointerHoverIcon(app.maket.platform.resizeHorizontalPointer) else Modifier).pointerInput(left) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    val c = e.changes.firstOrNull() ?: continue
                    if (e.type != PointerEventType.Press || c.type != androidx.compose.ui.input.pointer.PointerType.Mouse || c.isConsumed) continue
                    val middle = e.buttons.isTertiaryPressed
                    if (!middle && !(left && e.buttons.isPrimaryPressed)) continue
                    if (middle) c.consume()
                    var v = now.value
                    var drag = if (middle) EndlessDrag(c.position.x) else null
                    var k = 1f
                    fun go(px: Float) {
                        v = (v + px / density * per.value * k).coerceIn(span.value.start, span.value.endInclusive)
                        if (v != now.value) change.value(v)
                    }
                    while (true) {
                        val m = awaitDrag(drag, ::go)
                        val h = m.changes.firstOrNull { it.id == c.id } ?: break
                        if (!h.pressed) { if (drag != null) h.consume(); break }
                        if (drag == null && abs(h.position.x - c.position.x) > 3.dp.toPx()) drag = EndlessDrag(h.position.x)
                        else drag?.let { d ->
                            k = if (m.keyboardModifiers.isShiftPressed) 10f else if (m.keyboardModifiers.isAltPressed) 0.1f else 1f
                            go(d.by(h.position.x))
                        }
                        if (drag != null) h.consume()
                    }
                }
            }
        }
    }

/** Drop-in for foundation's verticalScroll with the smooth wheel. */
fun Modifier.verticalScroll(state: androidx.compose.foundation.ScrollState, enabled: Boolean = true): Modifier =
    this.then(if (enabled) Modifier.smoothWheel(state).mouseDrag(state, vertical = true) else Modifier).foundationVerticalScroll(state, enabled)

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
    modifier = modifier.smoothWheel(state, reverseLayout).mouseDrag(state, vertical = true, reverse = reverseLayout), state = state, contentPadding = contentPadding, reverseLayout = reverseLayout,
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
    columns = columns, modifier = modifier.smoothWheel(state, reverseLayout).mouseDrag(state, vertical = true, reverse = reverseLayout), state = state, contentPadding = contentPadding, reverseLayout = reverseLayout,
    verticalArrangement = verticalArrangement, horizontalArrangement = horizontalArrangement, flingBehavior = flingBehavior,
    userScrollEnabled = userScrollEnabled, content = content,
)
