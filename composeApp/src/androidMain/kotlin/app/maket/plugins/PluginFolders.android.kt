// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

actual val pluginFolders: Boolean = false
actual fun readPluginFolder(path: String): List<Pair<String, ByteArray>>? = null
actual suspend fun pickPluginFolder(): String? = null
