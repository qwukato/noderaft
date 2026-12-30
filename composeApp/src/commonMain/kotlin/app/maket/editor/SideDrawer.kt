// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import app.maket.ui.components.backPanel
import app.maket.ui.components.untouchable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The phone's layers drawer. Unlike the stock modal drawer it can be pulled out from anywhere —
 * the bottom toolbar feeds its swipe in through [toolbarConnection], so the panel follows the finger.
 */
@Stable
class SideDrawerState(private val scope: CoroutineScope) {
    val progress = Animatable(0f)
    internal var widthPx by mutableFloatStateOf(900f)
    private var dragValue = 0f
    private var dragging by mutableStateOf(false)

    /** Under the finger right now. */
    internal val held: Boolean get() = dragging
    val isOpen: Boolean get() = progress.targetValue > 0.5f || progress.value > 0.01f
    val isVisible: Boolean get() = dragging || progress.value > 0f || progress.isRunning

    // Material 3: critically damped (a plain glide). Expressive: the default spatial spring, a little overshoot
    // A large surface: glides in critically damped in both designs (no bounce)
    // A tiny visibility threshold: the default (1 %) ends the glide with a visible snap of a few dp
    private val motion get() = spring<Float>(dampingRatio = 1f, stiffness = 520f, visibilityThreshold = 0.0005f)

    suspend fun open() = progress.animateTo(1f, motion)
    suspend fun close() = progress.animateTo(0f, motion)

    fun drag(px: Float) {
        if (!dragging) {
            dragging = true
            dragValue = progress.value
        }
        dragValue = (dragValue + px / widthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val v = dragValue
        scope.launch { progress.snapTo(v) }
    }

    fun settle(velocityPx: Float) {
        if (!dragging) return
        dragging = false
        val v = velocityPx / widthPx.coerceAtLeast(1f)
        val target = when {
            v > 1.2f -> 1f
            v < -1.2f -> 0f
            dragValue > 0.5f -> 1f
            else -> 0f
        }
        if (target == 1f && progress.value < 1f) app.maket.ui.Haptics.play(app.maket.ui.Haptic.GESTURE_THRESHOLD)
        scope.launch { progress.animateTo(target, motion, initialVelocity = v) }
    }

    /**
     * Attach to the bottom toolbar: a rightward swipe the toolbar can't use (its tools are already
     * scrolled to the start) pulls the drawer out under the finger; swiping back pushes it in again.
     */
    val toolbarConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            // While the drawer is being pulled, every horizontal move belongs to it
            if (dragging && source == NestedScrollSource.UserInput) {
                drag(available.x)
                return Offset(available.x, 0f)
            }
            return Offset.Zero
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            // The tools moved in this swipe: it's a scroll, not a pull
            if (kotlin.math.abs(consumed.x) > 0.01f) armed = false
            if (armed && available.x > 0.5f && !isOpenForGesture()) {
                drag(available.x)
                return Offset(available.x, 0f)
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            armed = false
            if (!dragging) return Velocity.Zero
            settle(available.x)
            return available
        }
    }

    private fun isOpenForGesture() = progress.value >= 1f && !dragging

    /**
     * Set at every touch-down on the toolbar: the pull only starts when the tools were already at the very start
     * when the finger landed. Scrolling the tools back to the start in the same swipe never opens the drawer.
     */
    private var armed = false
    fun armToolbarGesture(toolsAtStart: Boolean) { armed = toolsAtStart }
}

@Composable
fun rememberSideDrawerState(): SideDrawerState {
    val scope = rememberCoroutineScope()
    return remember { SideDrawerState(scope) }
}

@Composable
fun SideDrawer(
    state: SideDrawerState,
    cornerRadius: androidx.compose.ui.unit.Dp,
    drawerContent: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        content()
        // Known before the first pull: with a placeholder width the very first swipe jumped straight to open
        val e = app.maket.ui.theme.isExpressive
        // Material 3 modal navigation drawer: up to 360 dp, edge to edge; Expressive: a floating card 8 dp in
        val sheetW = if (e) min(320.dp, maxWidth - 56.dp) else min(360.dp, maxWidth - 56.dp)
        val inset = if (e) 8.dp else 0.dp
        val widthPx = with(androidx.compose.ui.platform.LocalDensity.current) { (sheetW + inset).toPx() }
        androidx.compose.runtime.SideEffect { state.widthPx = widthPx }
        if (state.isVisible) {
            // (leaving, it is out of the finger's way: the canvas answers at once)
            val leaving = state.progress.targetValue < 0.5f && !state.held
            val back = app.maket.ui.components.rememberBackPull(!leaving) { scope.launch { state.close() } }
            val dragState = rememberDraggableState { delta -> state.drag(delta) }
            // Scrim: tap or swipe left to close
            Box(
                Modifier
                    .untouchable { leaving }
                    .fillMaxSize()
                    .graphicsLayer { alpha = state.progress.value.coerceIn(0f, 1f) }
                    .background(Color.Black.copy(alpha = 0.32f))
                    .pointerInput(Unit) { detectTapGestures { scope.launch { state.close() } } }
                    .draggable(dragState, Orientation.Horizontal, onDragStopped = { v -> state.settle(v) }),
            )
            Box(
                Modifier
                    .width(sheetW + inset)
                    .fillMaxHeight()
                    // Expressive lets the spring's small overshoot show; Material 3 stays pinned to the edge
                    .graphicsLayer { translationX = -size.width * (1f - state.progress.value.coerceIn(0f, 1f)) }
                    .backPanel(back)
                    .draggable(dragState, Orientation.Horizontal, onDragStopped = { v -> state.settle(v) }),
            ) {
                Surface(
                    // M3: the large (16 dp) corners on the open edge only; Expressive: concentric with the screen corners
                    shape = if (e) RoundedCornerShape(cornerRadius) else RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp),
                    color = app.maket.ui.theme.sheetColor(),
                    shadowElevation = if (e) 2.dp else 1.dp,
                    modifier = Modifier.padding(start = inset, top = inset, bottom = inset).fillMaxSize(),
                ) {
                    app.maket.ui.theme.SheetTheme { Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) { drawerContent() } }
                }
            }
        }
    }
}
