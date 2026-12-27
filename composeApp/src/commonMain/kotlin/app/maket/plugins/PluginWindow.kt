// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A plugin's window: the page it shows and what goes between them. The page itself lives in the system's own web view. */
class PluginWindow(val title: String, val html: String, width: Float, height: Float, shown: Boolean, /** The app's colours, for pages that ask for them. */ val colors: Map<String, String>?, val dark: Boolean, private val got: (String) -> Unit) {
    var width by mutableStateOf(width)
    var height by mutableStateOf(height)
    var shown by mutableStateOf(shown)
    /** Moved there by the plugin, counted from the top left of the canvas; null: where the app likes. */
    var at by mutableStateOf<Pair<Float, Float>?>(null)
    var closed by mutableStateOf(false)
    /** Where a point of the page is on the canvas, in the canvas's pixels: something was dragged out of the window. */
    var onCanvas: ((Float, Float) -> androidx.compose.ui.geometry.Offset)? = null

    /** The part of the canvas the window lies over, in the canvas's pixels: what a plugin shows is shown beside it. */
    var covers: (() -> androidx.compose.ui.geometry.Rect?)? = null

    // What the plugin says before the page is there to listen waits for it
    private val lock = kotlinx.coroutines.sync.Mutex()
    private val waiting = ArrayList<String>()
    private var say: ((String) -> Unit)? = null

    fun send(message: String) { while (!lock.tryLock()) {}; val f = say; if (f == null) waiting += message; lock.unlock(); f?.invoke(message) }
    /** The page listens now, through [f] (it may be called from any thread). */
    fun ready(f: (String) -> Unit) { while (!lock.tryLock()) {}; say = f; val l = waiting.toList(); waiting.clear(); lock.unlock(); l.forEach(f) }
    fun gone() { say = null }
    /** Something the page has said: JSON made by the shell below. */
    fun heard(message: String) = got(message)

    /** The page around the plugin's page. It hands messages over, both ways; `__out` is what the web view gives it to speak to the app. */
    fun shell(): String = buildString {
        append("<!doctype html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no\"><style>html,body{margin:0;height:100%;overflow:hidden;background:transparent}iframe{border:0;width:100%;height:100%;display:block}</style></head><body><script>\n")
        append(script(PluginTexts.of("pack.js"))).append('\n')
        append("var PAGE=").append(script(kotlinx.serialization.json.JsonPrimitive(page()).toString())).append(";\nvar WIDTH=").append(width.toInt()).append(";\n")
        append(script(PluginTexts.of("shell.js")))
        append("\n</script></body></html>")
    }

    /** Text inside a script: nothing in it may look like its end. */
    private fun script(s: String) = s.replace("</", "<\\/").replace("<!--", "<\\!--").replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")

    /** The plugin's page with what it needs in front: the colours, and helpers for what a page inside an app can't do by itself. */
    private fun page(): String {
        val head = buildString {
            if (colors != null) append("<style>:root{color-scheme:").append(if (dark) "dark" else "light").append(';').append(colors.entries.joinToString("") { "${it.key}:${it.value};" }).append("}</style>")
            append("<script>").append(script(PluginTexts.of("page.js"))).append("</script>")
        }
        val h = Regex("<head[^>]*>", RegexOption.IGNORE_CASE).find(html)
        if (h != null) return html.substring(0, h.range.last + 1) + head + html.substring(h.range.last + 1)
        val t = Regex("^\\s*<!doctype[^>]*>(\\s*<html[^>]*>)?", RegexOption.IGNORE_CASE).find(html) ?: Regex("^\\s*<html[^>]*>", RegexOption.IGNORE_CASE).find(html)
        // (a page without <!doctype>, as Figma's own examples are, is shown the old way there too)
        return if (t != null) html.substring(0, t.range.last + 1) + head + html.substring(t.range.last + 1) else head + html
    }
}
