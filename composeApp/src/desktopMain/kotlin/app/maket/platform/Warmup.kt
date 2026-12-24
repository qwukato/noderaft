// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import java.io.File
import java.util.jar.JarFile

/**
 * The first time a menu, a sheet or the library opens, Java has to read hundreds of classes in the middle of the
 * animation, and it stutters. They are read beforehand instead: quietly, in small portions, once the window is up.
 */
internal object Warmup {
    private val wanted = listOf("app/maket/editor/", "app/maket/ui/", "app/maket/model/", "androidx/compose/material3/", "androidx/compose/animation/", "androidx/compose/foundation/lazy/", "androidx/compose/ui/window/")
    // Pictures of icons are read one by one, when they are shown
    private val never = Regex("SymbolData|IconData|IconsData|/icons/|MaterialSymbols")

    fun start() {
        Thread {
            runCatching {
                Thread.sleep(1800)
                val loader = Warmup::class.java.classLoader
                val jars = System.getProperty("java.class.path").orEmpty().split(File.pathSeparator).filter { it.endsWith(".jar") }.map(::File).filter { it.isFile }
                var n = 0
                for (jar in jars) JarFile(jar).use { j ->
                    for (e in j.entries()) {
                        val name = e.name
                        if (!name.endsWith(".class") || wanted.none { name.startsWith(it) } || never.containsMatchIn(name)) continue
                        runCatching { Class.forName(name.removeSuffix(".class").replace('/', '.'), false, loader) }
                        // A breath now and then: the app itself comes first
                        if (++n % 24 == 0) Thread.sleep(4)
                        if (n > 6500) return@Thread
                    }
                }
            }
        }.apply { isDaemon = true; priority = Thread.MIN_PRIORITY; name = "noderaft-warmup" }.start()
    }
}
