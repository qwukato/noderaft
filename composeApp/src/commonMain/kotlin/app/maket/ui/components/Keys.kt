// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.PlatformTextInputSession

/**
 * Text fields being typed in, wherever they are — a dialog, a sheet, a panel. While there is one, letters are letters:
 * the editor's single-key commands (V, T, Delete, digits…) must not run behind the typing.
 */
object Typing {
    internal var fields = 0
    val on: Boolean get() = fields > 0
}

@OptIn(ExperimentalComposeUiApi::class)
private object TypingWatch : PlatformTextInputInterceptor {
    override suspend fun interceptStartInputMethod(request: PlatformTextInputMethodRequest, nextHandler: PlatformTextInputSession): Nothing {
        Typing.fields++
        try { nextHandler.startInputMethod(request) } finally { Typing.fields-- }
    }
}

/** Everything inside tells [Typing] when a text field takes the keyboard (a computer's matter only). */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun WatchTyping(content: @Composable () -> Unit) {
    if (app.maket.platform.isDesktopPlatform) InterceptPlatformTextInput(TypingWatch, content) else content()
}

/** Sheets and dialogs open over the app, the newest last: commands wait behind them, Esc closes the top one. */
object Modals {
    internal val stack = ArrayList<() -> Unit>()
    val open: Boolean get() = stack.isNotEmpty()
    /** Closes the window on top; false when there is none. */
    fun closeTop(): Boolean { (stack.lastOrNull() ?: return false)(); return true }
}

/** Marks what is shown as a window over the app; [onClose] is what Esc does to it. */
@Composable
fun ModalMark(onClose: () -> Unit) {
    val close = rememberUpdatedState(onClose)
    val entry = remember { { close.value() } }
    DisposableEffect(entry) {
        Modals.stack += entry
        onDispose { Modals.stack -= entry }
    }
}

/** Undo and redo of the open design, for places that would keep Ctrl+Z to themselves. Null outside the editor. */
object EditorUndo {
    var undo: (() -> Unit)? = null
    var redo: (() -> Unit)? = null

    /** Ctrl+Z, Ctrl+Shift+Z, Ctrl+Y — run when [e] is one of them (the press; its release is only recognised). */
    fun take(e: KeyEvent): Boolean {
        if (!(e.isCtrlPressed || e.isMetaPressed) || e.isAltPressed) return false
        val back = when (app.maket.platform.latinKey(e)) { Key.Z -> !e.isShiftPressed; Key.Y -> false; else -> return false }
        val run = (if (back) undo else redo) ?: return false
        if (e.type == KeyEventType.KeyDown) run()
        return true
    }
}

/**
 * The hand on a control: how many times something was pressed and whether it is still held. One long pull of a slider is
 * one step of the history, however slowly it goes.
 */
object Hand {
    var held = false; private set
    var press = 0; private set
    internal fun set(down: Boolean) { if (down && !held) press++; held = down }
    /** Where it is, and how wide the window is, px. */
    internal var x = 0f
    internal var width = 0f
}

/**
 * The finger is gone because the system took it: the swipe "back" from the edge, a screenshot with three fingers. Not a tap and
 * not the end of a drag, though it looks like a finger lifted: nothing is to be done about it, what was begun is taken back.
 */
val androidx.compose.ui.input.pointer.PointerInputChange.taken: Boolean get() = !pressed && isConsumed

/** Follows presses anywhere inside for [Hand], leaving them to whoever they are for. */
fun Modifier.followHand(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            Hand.set(e.changes.any { it.pressed })
            e.changes.firstOrNull()?.let { Hand.x = it.position.x; Hand.width = size.width.toFloat() }
            app.maket.data.TimeSpent.touch()
        }
    }
}

/**
 * Shift, Alt and Ctrl as they are really held. Where Alt+Shift also switches the keyboard's language, the system may tell the
 * app nothing of the second key of the two; a computer fills this in from the keys themselves.
 */
object HeldKeys {
    var shift = false
    var alt = false
    var ctrl = false
    fun clear() { shift = false; alt = false; ctrl = false }
}

val PointerKeyboardModifiers.shiftHeld: Boolean get() = isShiftPressed || HeldKeys.shift
val PointerKeyboardModifiers.altHeld: Boolean get() = isAltPressed || HeldKeys.alt
val KeyEvent.shiftHeld: Boolean get() = isShiftPressed || HeldKeys.shift
val KeyEvent.altHeld: Boolean get() = isAltPressed || HeldKeys.alt

/**
 * A field that takes the keyboard as soon as it is really on the screen: a dialog that is still growing in, or a sheet that
 * is still coming up, isn't there at the first try. [computerOnly]: on a phone that would throw the keyboard over the list.
 */
fun Modifier.takesFocus(computerOnly: Boolean = false): Modifier = if (computerOnly && !app.maket.platform.isDesktopPlatform) this else composed {
    val fr = remember { FocusRequester() }
    val has = remember { booleanArrayOf(false) }
    LaunchedEffect(Unit) {
        var tries = 0
        while (!has[0] && tries++ < 60) { runCatching { fr.requestFocus() }; withFrameNanos { } }
    }
    focusRequester(fr).onFocusChanged { if (it.hasFocus) has[0] = true }
}
