// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

import app.maket.platform.LinuxDesktop
import app.maket.platform.LinuxScreen
import app.maket.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

actual val pluginFolders: Boolean = true

actual fun readPluginFolder(path: String): List<Pair<String, ByteArray>>? {
    val root = File(path).takeIf { it.isDirectory } ?: return null
    var room = 60_000_000L
    return root.walkTopDown().onEnter { it == root || it.name != "node_modules" && !it.name.startsWith(".") }.maxDepth(6).filter { it.isFile && it.extension.lowercase() in setOf("js", "ts", "tsx", "mjs", "html", "htm", "json", "css", "md", "txt") && it.length() < 24_000_000 }
        .takeWhile { room -= it.length(); room > 0 }.mapNotNull { f -> runCatching { f.relativeTo(root).invariantSeparatorsPath to f.readBytes() }.getOrNull() }.toList()
}

actual suspend fun pickPluginFolder(): String? = withContext(Dispatchers.IO) {
    val title = tr("The plugin’s folder", "Папка плагина")
    if (LinuxScreen.wayland) for (cmd in listOf(listOf("zenity", "--file-selection", "--directory", "--title=$title"), listOf("kdialog", "--title", title, "--getexistingdirectory", System.getProperty("user.home")))) {
        val text = LinuxDesktop.waitFor(cmd) ?: continue
        return@withContext text.trim().takeIf { it.isNotEmpty() && File(it).isDirectory }
    }
    var picked: File? = null
    javax.swing.SwingUtilities.invokeAndWait {
        val c = javax.swing.JFileChooser().apply { dialogTitle = title; fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY }
        if (c.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) picked = c.selectedFile
    }
    picked?.absolutePath
}
