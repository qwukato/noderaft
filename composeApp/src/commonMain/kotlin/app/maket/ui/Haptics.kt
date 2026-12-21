// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui

import app.maket.platform.platformHaptic

/**
 * Kinds of feedback, after the Android haptics guidelines: each interaction gets its own feel instead of one buzz.
 * TICK — a segment / step changes (selection in a group, a slider step); CLICK — a plain button; TOGGLE_ON /
 * TOGGLE_OFF — a switch or checkbox; LONG_PRESS — a long press that opens something; GESTURE_THRESHOLD — a swipe or
 * drag passes the point where it will take effect (a sheet snapping to an anchor, a drawer opening); DRAG_START —
 * an item is picked up to be moved; GESTURE_END — a drag finished; CONFIRM / REJECT — an action succeeded / was refused.
 */
enum class Haptic { TICK, CLICK, CONFIRM, LONG_PRESS, REJECT, TOGGLE_ON, TOGGLE_OFF, GESTURE_THRESHOLD, DRAG_START, GESTURE_END }

/** Vibration feedback. Can be turned off in Settings. */
object Haptics {
    var enabled = true

    fun play(kind: Haptic) {
        if (enabled) platformHaptic(kind)
    }
}
