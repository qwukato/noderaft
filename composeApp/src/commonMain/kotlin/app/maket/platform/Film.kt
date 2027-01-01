// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap

// Making films: pictures go in one by one, an MP4 (H.264, with AAC sound) comes out.

/** All sound here: 48 000 samples a second, left and right in turn. */
const val SOUND_RATE = 48_000

/** A film being written. Everything of one film is done by one thread. */
interface FilmWriter {
    /** The next picture: ARGB, row by row. */
    fun add(pixels: IntArray): Boolean
    /** All is in: the file is whole when this is true. */
    fun end(): Boolean
    /** Not wanted any more: nothing is left behind. */
    fun drop()
}

expect val canFilm: Boolean

/** The size nearest to this one that a film can have here (never larger). */
expect fun filmSize(width: Int, height: Int, fps: Int): Pair<Int, Int>

/** [bits] a second; [sound] as long as the film, or null. */
expect fun openFilm(path: String, width: Int, height: Int, fps: Int, bits: Int, sound: ShortArray?): FilmWriter?

/** Draws picture after picture of one size; the one given is good until the next is drawn. Used by one thread. */
expect class PicturePress(width: Int, height: Int) {
    fun draw(f: (Canvas) -> Unit): ImageBitmap
    fun close()
}

/** A video file's pictures at any moment, no matter how long each takes. */
interface VideoStills {
    fun at(seconds: Float): ImageBitmap?
    fun close()
}

expect fun openStills(path: String, width: Int, height: Int): VideoStills?

/** Plain arithmetic both systems' encoders need: RGB to the colours of films (BT.709, limited range), each 2 × 2 pixels sharing theirs. */
internal class Yuv(val width: Int, val height: Int) {
    val y = ByteArray(width * height)
    val u = ByteArray(width / 2 * (height / 2))
    val v = ByteArray(width / 2 * (height / 2))

    fun take(p: IntArray) {
        val w = width
        for (i in y.indices) {
            val c = p[i]; val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255
            y[i] = ((11966 * r + 40254 * g + 4064 * b + 32768 + (16 shl 16)) shr 16).toByte()
        }
        val cw = w / 2
        for (cy in 0 until height / 2) {
            var i = cy * 2 * w; var o = cy * cw
            repeat(cw) {
                val a = p[i]; val b0 = p[i + 1]; val c = p[i + w]; val d = p[i + w + 1]
                val r = (a shr 16 and 255) + (b0 shr 16 and 255) + (c shr 16 and 255) + (d shr 16 and 255)
                val g = (a shr 8 and 255) + (b0 shr 8 and 255) + (c shr 8 and 255) + (d shr 8 and 255)
                val b = (a and 255) + (b0 and 255) + (c and 255) + (d and 255)
                u[o] = ((-6596 * r - 22189 * g + 28784 * b + (1 shl 17) + (128 shl 18)) shr 18).toByte()
                v[o] = ((28784 * r - 26145 * g - 2639 * b + (1 shl 17) + (128 shl 18)) shr 18).toByte()
                i += 2; o++
            }
        }
    }
}
