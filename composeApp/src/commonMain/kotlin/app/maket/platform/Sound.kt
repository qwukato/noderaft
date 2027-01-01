// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

/** Lets the user choose a sound file and copies it to [to]; the name it had, or null. */
expect suspend fun pickSound(to: (extension: String) -> String): PickedVideo?

/** The sound of a file (a film's too) from second [from] on, piece by piece: left and right in turn, [SOUND_RATE]. [take] says whether to go on. False when there is none. */
expect fun readSound(path: String, from: Float, take: (piece: ShortArray, size: Int) -> Boolean): Boolean

/** What plays now; asks for more as it goes. */
interface SoundLine {
    /** How much of it has been heard, ms. */
    val heard: Float
    fun close()
}

/** [fill] is called from a thread of its own, each time for the next piece. */
expect fun openSound(fill: (ShortArray) -> Unit): SoundLine?
