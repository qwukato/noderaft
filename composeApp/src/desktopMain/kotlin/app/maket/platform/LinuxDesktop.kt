// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** Which system this computer runs, and on what processor. */
internal object Os {
    private val name = System.getProperty("os.name").orEmpty().lowercase()
    val windows = name.contains("win") && !name.contains("darwin")
    val mac = name.contains("mac") || name.contains("darwin")
    val linux = name.contains("linux")
    val arm = System.getProperty("os.arch").orEmpty().lowercase().let { it.contains("aarch64") || it.contains("arm64") }
}

/**
 * What a Linux desktop offers in place of Windows' own calls: dark mode and the accent colour (the freedesktop portal,
 * GNOME, KDE), opening links and folders, and where pictures go. Everything goes through the small tools every desktop
 * has; when one is missing the answer is null and the app does without.
 */
internal object LinuxDesktop {
    /** Runs a tool and returns what it printed, or null if it isn't there, failed or took too long. */
    internal fun ask(vararg cmd: String, waitMs: Long = 1200): String? = runCatching {
        val p = ProcessBuilder(*cmd).apply { clean(environment()); redirectErrorStream(false); redirectError(ProcessBuilder.Redirect.DISCARD) }.start()
        p.outputStream.close()
        if (!p.waitFor(waitMs, TimeUnit.MILLISECONDS)) { p.destroyForcibly(); return null }
        if (p.exitValue() != 0) null else p.inputStream.bufferedReader().readText().trim().ifEmpty { null }
    }.getOrNull()

    /** Runs a dialog tool until the user is done with it: what it printed ("" = cancelled), or null if there is no such tool. */
    fun waitFor(cmd: List<String>): String? = runCatching {
        val p = ProcessBuilder(cmd).apply { clean(environment()); redirectError(ProcessBuilder.Redirect.DISCARD) }.start()
        p.outputStream.close()
        val text = p.inputStream.bufferedReader().readText()
        if (p.waitFor() == 0) text else ""
    }.getOrNull()

    /** The app's own libraries mustn't get into other programs. */
    private fun clean(env: MutableMap<String, String>) { env.remove("LD_LIBRARY_PATH"); env.remove("LD_PRELOAD"); env.remove("APPDIR"); env.remove("ARGV0"); env.remove("OWD") }

    private fun start(vararg cmd: String): Boolean = runCatching {
        ProcessBuilder(*cmd).apply { clean(environment()); redirectOutput(ProcessBuilder.Redirect.DISCARD); redirectError(ProcessBuilder.Redirect.DISCARD) }.start()
        true
    }.getOrDefault(false)

    private fun portal(key: String): String? = ask(
        "gdbus", "call", "--session", "--timeout", "1", "--dest", "org.freedesktop.portal.Desktop", "--object-path", "/org/freedesktop/portal/desktop",
        "--method", "org.freedesktop.portal.Settings.Read", "org.freedesktop.appearance", key,
    )

    private fun gsettings(key: String): String? = ask("gsettings", "get", "org.gnome.desktop.interface", key)?.trim('\'', '"', ' ')

    /** True = the desktop prefers dark, false = light, null = it doesn't say. */
    fun dark(): Boolean? {
        // (1 = prefer dark, 2 = prefer light, 0 = no preference)
        portal("color-scheme")?.let { r -> Regex("uint32 (\\d)").find(r)?.groupValues?.get(1)?.let { return it == "1" } }
        gsettings("color-scheme")?.let { if (it == "prefer-dark") return true else if (it == "prefer-light" || it == "default") return false }
        return null
    }

    /** The accent colour of GNOME 47+, KDE Plasma and other desktops that have one (ARGB). */
    val accent: Long? by lazy {
        if (!Os.linux) null else readPortalAccent(portal("accent-color")) ?: readKdeAccent() ?: gnomeAccents[gsettings("accent-color")]
    }

    internal fun readPortalAccent(answer: String?): Long? {
        val v = answer?.let { Regex("\\(([\\d.eE+-]+), ([\\d.eE+-]+), ([\\d.eE+-]+)\\)").find(it) }?.groupValues?.drop(1)?.mapNotNull { it.toDoubleOrNull() } ?: return null
        // (outside 0..1 means that no accent is set)
        if (v.size != 3 || v.any { it !in 0.0..1.0 }) return null
        return argb((v[0] * 255).roundToInt(), (v[1] * 255).roundToInt(), (v[2] * 255).roundToInt())
    }

    private fun readKdeAccent(): Long? = runCatching {
        val config = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotEmpty() } ?: (System.getProperty("user.home") + "/.config")
        var general = false
        File(config, "kdeglobals").readLines().firstNotNullOfOrNull { l ->
            if (l.startsWith("[")) general = l.trim() == "[General]"
            if (!general || !l.startsWith("AccentColor=")) null
            else l.substringAfter('=').split(',').mapNotNull { it.trim().toIntOrNull() }.takeIf { it.size >= 3 }?.let { argb(it[0], it[1], it[2]) }
        }
    }.getOrNull()

    private fun argb(r: Int, g: Int, b: Int): Long = 0xFF000000L or ((r and 0xFF).toLong() shl 16) or ((g and 0xFF).toLong() shl 8) or (b and 0xFF).toLong()

    private val gnomeAccents = mapOf(
        "blue" to 0xFF3584E4, "teal" to 0xFF2190A4, "green" to 0xFF3A944A, "yellow" to 0xFFC88800, "orange" to 0xFFED5B00,
        "red" to 0xFFE62D42, "pink" to 0xFFD56199, "purple" to 0xFF9141AC, "slate" to 0xFF6F8396,
    )

    /** Opens a link, a file or a folder in the program the desktop has for it. */
    fun open(what: String): Boolean = start("xdg-open", what) || start("gio", "open", what)

    /** Shows [f] selected in the file manager; where it can't select, just opens the folder. */
    fun show(f: File): Boolean = ask(
        "gdbus", "call", "--session", "--timeout", "2", "--dest", "org.freedesktop.FileManager1", "--object-path", "/org/freedesktop/FileManager1",
        "--method", "org.freedesktop.FileManager1.ShowItems", "['" + f.toURI().toString().replace("file:/", "file:///").replace("file://///", "file:///").replace("'", "%27") + "']", "", waitMs = 2500,
    ) != null || open(f.parent)

    /** The user's Pictures folder, whatever it is called in their language. */
    val pictures: File? by lazy { ask("xdg-user-dir", "PICTURES")?.let { File(it) }?.takeIf { it.isDirectory && it.absolutePath != System.getProperty("user.home") } }

    val videos: File? by lazy { ask("xdg-user-dir", "VIDEOS")?.let { File(it) }?.takeIf { it.isDirectory && it.absolutePath != System.getProperty("user.home") } }

    val downloads: File? by lazy { ask("xdg-user-dir", "DOWNLOAD")?.let { File(it) }?.takeIf { it.isDirectory && it.absolutePath != System.getProperty("user.home") } }

    /** How this copy was installed: the ending of the release file that replaces it (null = unpacked by hand). */
    val packageEnding: String? by lazy {
        val home = runCatching { File(ProcessHandle.current().info().command().orElse("")).canonicalPath }.getOrDefault("")
        when {
            !Os.linux -> null
            System.getenv("APPIMAGE")?.let { File(it).canWrite() } == true -> if (Os.arm) "aarch64.AppImage" else "x86_64.AppImage"
            !home.startsWith("/opt/noderaft/") -> null
            File("/var/lib/dpkg/info/noderaft.list").exists() -> if (Os.arm) "arm64.deb" else "amd64.deb"
            File("/usr/bin/rpm").exists() -> if (Os.arm) "aarch64.rpm" else "x86_64.rpm"
            else -> null
        }
    }

    /** Puts a downloaded release file in place of this copy; the command that starts the new one, or null. */
    fun install(file: File): String? {
        fun asRoot(vararg cmd: String): Boolean = runCatching {
            ProcessBuilder("pkexec", *cmd).apply { clean(environment()); redirectOutput(ProcessBuilder.Redirect.DISCARD); redirectError(ProcessBuilder.Redirect.DISCARD) }.start().waitFor() == 0
        }.getOrDefault(false)
        return when (file.extension) {
            "AppImage" -> runCatching {
                val mine = File(System.getenv("APPIMAGE"))
                file.setExecutable(true, false)
                java.nio.file.Files.move(file.toPath(), mine.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                mine.absolutePath
            }.getOrNull()
            "deb" -> if (asRoot("dpkg", "-i", file.absolutePath)) "/usr/bin/noderaft" else null
            "rpm" -> if (asRoot("rpm", "-U", "--replacepkgs", file.absolutePath)) "/usr/bin/noderaft" else null
            else -> null
        }
    }

    /** Starts [command] a moment later, when this copy has closed (only one runs at a time). */
    fun startLater(command: String) { start("sh", "-c", "sleep 1.5; exec \"$0\"", command) }
}

/** Opens a link in the browser on any computer (Java's own way knows only some Linux desktops). */
internal fun openLink(url: String): Boolean {
    if (Os.linux && LinuxDesktop.open(url)) return true
    return runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(url)); true }.getOrDefault(false)
}
