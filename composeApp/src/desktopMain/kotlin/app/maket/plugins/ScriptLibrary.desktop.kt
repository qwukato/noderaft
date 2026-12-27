// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

import java.io.File

/** The library travels inside the app; the system loads it only from a file of its own. */
internal fun loadScriptLibrary() {
    val os = System.getProperty("os.name").lowercase()
    val arm = System.getProperty("os.arch").lowercase().let { "aarch64" in it || "arm64" in it }
    val (dir, name) = if ("win" in os) "windows-x64" to "noderaftjs.dll" else (if (arm) "linux-arm64" else "linux-x64") to "libnoderaftjs.so"
    val bytes = Quick::class.java.getResourceAsStream("/native/$dir/$name")?.use { it.readBytes() } ?: throw UnsatisfiedLinkError("no $dir/$name")
    // (kept between runs under a name of its content: Windows doesn't let a loaded file be replaced)
    val mark = java.security.MessageDigest.getInstance("SHA-256").digest(bytes).take(8).joinToString("") { "%02x".format(it) }
    val home = File(app.maket.platform.appDataDir(), "engine")
    for (folder in listOf(home, File(System.getProperty("java.io.tmpdir"), "noderaft-" + System.getProperty("user.name").filter(Char::isLetterOrDigit)))) try {
        folder.mkdirs()
        val f = File(folder, "$mark-$name")
        if (f.length() != bytes.size.toLong()) { val t = File.createTempFile("noderaft", name, folder); t.writeBytes(bytes); if (!t.renameTo(f)) { f.delete(); if (!t.renameTo(f)) { System.load(t.absolutePath); return } } }
        folder.listFiles()?.filter { it.name.endsWith(name) && it != f }?.forEach { it.delete() }
        System.load(f.absolutePath)
        return
    } catch (e: java.io.IOException) { continue } catch (e: UnsatisfiedLinkError) { continue }
    throw UnsatisfiedLinkError(name)
}
