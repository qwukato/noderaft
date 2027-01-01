// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

actual suspend fun pickSound(to: (extension: String) -> String): PickedVideo? = null
actual fun readSound(path: String, from: Float, take: (piece: ShortArray, size: Int) -> Boolean): Boolean = false
actual fun openSound(fill: (ShortArray) -> Unit): SoundLine? = null
