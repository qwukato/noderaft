// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.model

import kotlinx.serialization.Serializable

/** When a video starts in Play mode: with its screen, some time after it, by a tap, under the mouse, or only by an interaction. */
@Serializable
enum class VideoStart { SCREEN, DELAY, TAP, HOVER, ACTION }

/** What happens when it runs out: again from the start, the last picture stays, or back to the first one. */
@Serializable
enum class VideoEnd { LOOP, STOP, REWIND }

/**
 * A video in an image layer: the layer's picture is its first frame, so everywhere a video can't play (thumbnails, PNG, SVG)
 * the layer still looks right, and everything an image can have — crop, corners, effects, 3D — works on the moving picture.
 */
@Serializable
data class VideoClip(
    /** The file's name in the app's own video folder (see VideoStore). */
    val file: String,
    /** Length in seconds, size in pixels, and whether it has a sound track. */
    val length: Float,
    val width: Int,
    val height: Int,
    val sound: Boolean = false,
    /** Off: the layer is just its picture. */
    val on: Boolean = true,
    val start: VideoStart = VideoStart.SCREEN,
    /** [VideoStart.DELAY]: milliseconds after the screen opens. */
    val delay: Int = 500,
    val end: VideoEnd = VideoEnd.LOOP,
    /** The part that plays, in seconds; [to] 0 = to the very end. */
    val from: Float = 0f,
    val to: Float = 0f,
    val muted: Boolean = true,
    val volume: Float = 1f,
    val speed: Float = 1f,
    /** A tap pauses it and lets it go on. */
    val tap: Boolean = true,
    /** Coming back to the screen, it goes on from where it was. */
    val resume: Boolean = false,
) {
    val until: Float get() = if (to > from + 0.05f) minOf(to, length) else length
}

/** Interactions that work a video. */
val ProtoAction.toVideo: Boolean
    get() = this == ProtoAction.VIDEO_TOGGLE || this == ProtoAction.VIDEO_PLAY || this == ProtoAction.VIDEO_PAUSE || this == ProtoAction.VIDEO_RESTART || this == ProtoAction.VIDEO_MUTE
