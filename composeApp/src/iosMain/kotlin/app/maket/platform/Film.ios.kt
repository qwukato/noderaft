// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

// (not on the iPhone yet: a GIF is made there, and pictures)
actual val canFilm: Boolean get() = false
actual fun filmSize(width: Int, height: Int, fps: Int): Pair<Int, Int> = width to height
actual fun openFilm(path: String, width: Int, height: Int, fps: Int, bits: Int, sound: ShortArray?): FilmWriter? = null
actual fun openStills(path: String, width: Int, height: Int): VideoStills? = null
