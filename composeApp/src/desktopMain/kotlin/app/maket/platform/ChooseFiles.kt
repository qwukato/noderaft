// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import java.io.File

/** The system's "open" dialog; [endings] (".png"…) empty = any file. Blocks until it is closed, so never on the UI thread. */
internal fun chooseFiles(title: String, endings: List<String>, several: Boolean): List<File> {
    if (LinuxScreen.wayland) {
        val masks = endings.flatMap { listOf("*$it", "*" + it.uppercase()) }.joinToString(" ")
        // The desktop's own dialog: Java has none for Wayland windows
        val zenity = mutableListOf("zenity", "--file-selection", "--title=$title")
        if (several) zenity += listOf("--multiple", "--separator=\n")
        if (masks.isNotEmpty()) zenity += "--file-filter=$masks"
        val kdialog = mutableListOf("kdialog", "--title", title, "--getopenfilename", System.getProperty("user.home"), masks.ifEmpty { "*" })
        if (several) kdialog += listOf("--multiple", "--separate-output")
        val kde = System.getenv("XDG_CURRENT_DESKTOP").orEmpty().contains("KDE")
        for (cmd in if (kde) listOf(kdialog, zenity) else listOf(zenity, kdialog)) {
            val text = LinuxDesktop.waitFor(cmd) ?: continue
            return text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { File(it) }.filter { it.isFile }
        }
        var picked: List<File> = emptyList()
        val show = Runnable {
            val c = javax.swing.JFileChooser().apply { dialogTitle = title; isMultiSelectionEnabled = several }
            if (endings.isNotEmpty()) c.fileFilter = javax.swing.filechooser.FileNameExtensionFilter(endings.joinToString(), *endings.map { it.removePrefix(".") }.toTypedArray())
            if (c.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) picked = if (several) c.selectedFiles.toList() else listOfNotNull(c.selectedFile)
        }
        if (java.awt.EventQueue.isDispatchThread()) show.run() else java.awt.EventQueue.invokeAndWait(show)
        return picked
    }
    val dialog = java.awt.FileDialog(null as java.awt.Frame?, title, java.awt.FileDialog.LOAD)
    dialog.isMultipleMode = several
    if (endings.isNotEmpty()) {
        dialog.setFilenameFilter { _, name -> endings.any { name.endsWith(it, ignoreCase = true) } }
        // (Windows ignores the filter above and takes masks as the file's name)
        if (Os.windows) dialog.file = endings.joinToString(";") { "*$it" }
    }
    dialog.isVisible = true
    return dialog.files.orEmpty().toList()
}
