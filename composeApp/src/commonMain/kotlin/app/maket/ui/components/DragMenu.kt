// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.toSize
import app.maket.ui.Haptic
import app.maket.ui.Haptics

/**
 * "Press and slide" popup menus, like on Android: put a finger on a menu button and slide —
 * the menu opens under the finger, the item under it lights up, and letting go picks it.
 * A plain tap still just opens the menu.
 */
class DragMenuState {
    internal val items = mutableMapOf<Any, Pair<Rect, () -> Unit>>()
    /** Items that open a nested page of the menu instead of acting: the menu stays open for them. */
    internal val pageItems = mutableSetOf<Any>()
    var hovered by mutableStateOf<Any?>(null)
        internal set
    var sliding by mutableStateOf(false)
        internal set
    internal var anchor: LayoutCoordinates? = null
    /** Where the open menu is on screen. */
    internal var menuRect: Rect? = null
}

val LocalDragMenu = compositionLocalOf<DragMenuState?> { null }

@Composable
fun rememberDragMenuState() = remember { DragMenuState() }

/** Gives the menu's content access to the slide (wrap the content of the DropdownMenu with it). */
@Composable
fun DragMenuScope(state: DragMenuState, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDragMenu provides state) {
        androidx.compose.foundation.layout.Box(
            Modifier.onGloballyPositioned { c ->
                val p = runCatching { c.localToScreen(Offset.Zero) }.getOrNull() ?: return@onGloballyPositioned
                state.menuRect = Rect(p, c.size.toSize())
            },
        ) { content() }
    }
}

/**
 * On the button that opens the menu. The menu follows a slide only when the screen stands still:
 * if a list scrolls under the finger, it's a scroll. Holding the button a moment opens it anyway,
 * so it works inside scrolling lists too. With [holdOnly] (buttons in lists) only the hold opens it.
 * Letting go over an item picks it; letting go anywhere else after sliding closes the menu.
 */
fun Modifier.slideToMenu(state: DragMenuState, open: () -> Unit, close: () -> Unit, holdOnly: Boolean = false): Modifier =
    this
        .onGloballyPositioned { state.anchor = it }
        .pointerInput(state) {
            awaitEachGesture {
                // Final pass: a scrolling parent has already had its say (and consumed the move) by now
                val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Final)
                val slop = viewConfiguration.touchSlop
                val holdMs = 220L
                var opened = false
                var slid = false
                var openedAt = Offset.Zero
                val anchorStart = state.anchor?.let { runCatching { it.localToScreen(Offset.Zero) }.getOrNull() }
                fun begin() {
                    opened = true
                    openedAt = currentEvent.changes.firstOrNull { it.id == down.id }?.position ?: down.position
                    state.sliding = true
                    state.menuRect = null
                    Haptics.play(Haptic.CLICK)
                    open()
                }
                // Resting on an item that opens a nested page opens it after a short dwell, like a cascading menu
                val dwellMs = 350L
                var hoverSince = 0L
                var lastTime = down.uptimeMillis
                while (true) {
                    val left = holdMs - (currentEvent.changes.firstOrNull()?.uptimeMillis?.minus(down.uptimeMillis) ?: 0L)
                    val onPage = opened && state.hovered != null && state.hovered in state.pageItems
                    val ev = if (opened && !onPage) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Final)
                    else if (opened) withTimeoutOrNull((dwellMs - (lastTime - hoverSince)).coerceAtLeast(1L)) { awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Final) }
                    else withTimeoutOrNull(left.coerceAtLeast(1L)) { awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Final) }
                    if (ev == null && opened) {
                        // Dwelled on a page item: open its page and go on sliding in it
                        val h = state.hovered
                        state.hovered = null
                        h?.let { state.items[it]?.second }?.invoke()
                        continue
                    }
                    if (ev == null) {
                        // Held still: open now, so the slide works even inside scrolling lists
                        val anchorNow = state.anchor?.let { runCatching { it.localToScreen(Offset.Zero) }.getOrNull() }
                        if (anchorStart != null && anchorNow != null && (anchorNow - anchorStart).getDistance() > 2f) return@awaitEachGesture
                        begin()
                        continue
                    }
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    lastTime = ch.uptimeMillis
                    if (!ch.pressed) break
                    if (!opened) {
                        val moved = (ch.position - down.position).getDistance() > slop
                        // The button itself moved on screen (a list is scrolling) → not ours
                        val anchorNow = state.anchor?.let { runCatching { it.localToScreen(Offset.Zero) }.getOrNull() }
                        val scrolled = anchorStart != null && anchorNow != null && (anchorNow - anchorStart).getDistance() > 2f
                        if (scrolled || (moved && ch.isConsumed)) return@awaitEachGesture
                        // In a list, moving before the hold is a scroll or a stray touch: leave it alone
                        if (moved && holdOnly) return@awaitEachGesture
                        if (moved || ch.uptimeMillis - down.uptimeMillis > holdMs) begin() else continue
                    }
                    ch.consume()
                    val a = state.anchor ?: continue
                    val screen = runCatching { a.localToScreen(ch.position) }.getOrNull() ?: continue
                    if ((ch.position - openedAt).getDistance() > slop) slid = true
                    // The newest page wins while two pages overlap mid-transition
                    val hit = state.items.entries.lastOrNull { it.value.first.contains(screen) }?.key
                    if (hit != state.hovered) {
                        if (hit != null) Haptics.play(Haptic.TICK)
                        state.hovered = hit
                        hoverSince = ch.uptimeMillis
                    }
                }
                if (opened) {
                    val h = state.hovered
                    state.sliding = false
                    state.hovered = null
                    val action = h?.let { state.items[it]?.second }
                    if (action != null && h in state.pageItems) {
                        // Let go on a page item: open the page and keep the menu up to tap in it
                        action()
                    } else if (action != null) {
                        Haptics.play(Haptic.CONFIRM)
                        action()
                        close()
                    } else if (slid) close() // let go off the items after sliding: the menu goes away
                    // (a plain hold-and-release keeps it open, to tap in it)
                }
            }
        }

/**
 * On a menu item: lets a sliding finger pick it, and lights it up while the finger is over it.
 * Does nothing outside a [DragMenuScope].
 */
fun Modifier.slideTarget(key: Any, opensPage: Boolean = false, onPick: () -> Unit): Modifier = composed {
    val st = LocalDragMenu.current ?: return@composed this
    DisposableEffect(st, key, opensPage) {
        if (opensPage) st.pageItems += key
        onDispose { st.items.remove(key); st.pageItems.remove(key) }
    }
    val on = st.hovered == key
    val bg by animateColorAsState(if (on) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f) else Color.Transparent, label = "slide")
    this
        .onGloballyPositioned { c ->
            val p = runCatching { c.localToScreen(Offset.Zero) }.getOrNull() ?: return@onGloballyPositioned
            st.items[key] = Rect(p, c.size.toSize()) to onPick
        }
        .background(bg)
}
