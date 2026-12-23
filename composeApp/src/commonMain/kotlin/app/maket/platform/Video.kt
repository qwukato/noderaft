// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import androidx.compose.ui.graphics.ImageBitmap

/** What a video file is, and its first picture (a JPEG or PNG). */
class VideoInfo(val length: Float, val width: Int, val height: Int, val sound: Boolean, val poster: ByteArray)

/**
 * A video being played. It is pulled, not pushed: once per screen frame [frame] is asked for a newer picture, so pictures
 * come in step with the screen and nothing is decoded or drawn that won't be seen.
 */
interface VideoPlayer {
    /** A newer picture than the one given last time, or null while there is none. */
    fun frame(): ImageBitmap?
    /** Seconds from the start of the file. */
    val position: Float
    /** The file has run out (and [loop] is off). */
    val ended: Boolean
    fun play()
    fun pause()
    fun seek(seconds: Float)
    fun loop(on: Boolean)
    fun volume(v: Float)
    fun speed(v: Float)
    fun close()
}

/** Lets the user choose a video and copies it to [to] (without loading it whole into memory); the name it had, or null. */
expect suspend fun pickVideo(to: (extension: String) -> String): PickedVideo?

class PickedVideo(val path: String, val name: String)

expect suspend fun videoInfo(path: String): VideoInfo?

/** Opens a video, paused at its start; pictures come no larger than [width] × [height] pixels. */
expect fun openVideo(path: String, width: Int, height: Int): VideoPlayer?

/** How many bytes a file has; 0 when there is none. */
expect fun fileSize(path: String): Long
