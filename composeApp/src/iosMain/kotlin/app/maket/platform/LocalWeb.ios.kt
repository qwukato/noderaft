// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

/** An iPhone puts apps to sleep as soon as they are left: there is nobody to answer. */
actual object LocalWeb {
    actual val here: Boolean get() = false
    actual fun start(port: Int, lan: Boolean, handle: suspend (path: String, origin: String?, body: String) -> String?): Int = 0
    actual fun stop() {}
}
