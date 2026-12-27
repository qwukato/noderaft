// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import app.maket.platform.LinuxScreen
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.awt.Color
import javax.swing.SwingUtilities

/**
 * A plugin's window as a small program of its own. JavaFX knows only X11, and beside Wayland's own windows it would take the whole app
 * down with it; so there the app starts itself once more just for the page, with X11 (which Wayland desktops have for such programs), and
 * the two talk through that program's input and output, a line of JSON at a time.
 */
internal class HelperPage(private val window: PluginWindow, private val back: Color, private val onClose: () -> Unit, private val onFail: () -> Unit) {
    private var process: Process? = null
    @Volatile private var ended = false

    private fun tell(o: JsonObject) { val p = process ?: return; synchronized(this) { runCatching { p.outputStream.write((o.toString() + "\n").encodeToByteArray()); p.outputStream.flush() } } }
    private fun run(js: String) = tell(buildJsonObject { put("js", js) })

    fun open() = Thread {
        val me = System.getProperty("jpackage.app-path")
        val command = if (me != null) listOf(me) else listOf(System.getProperty("java.home") + "/bin/java", "-Xmx512m", "-cp", System.getProperty("java.class.path"), "app.maket.MainKt")
        var shown = false
        runCatching {
            val p = ProcessBuilder(command).apply { environment().let { it["NODERAFT_PAGE"] = "1"; it["GDK_BACKEND"] = "x11"; it.remove("WAYLAND_DISPLAY"); it.remove("NODERAFT_START") }; redirectError(ProcessBuilder.Redirect.INHERIT) }.start()
            process = p
            if (ended) { p.destroy(); return@runCatching }
            tell(buildJsonObject { put("title", window.title); put("w", window.width); put("h", window.height); put("back", back.rgb and 0xFFFFFF); put("shown", window.shown); put("page", window.shell()) })
            p.inputStream.bufferedReader().forEachLine { l ->
                when {
                    l == "ready" -> shown = true
                    l == "closed" -> SwingUtilities.invokeLater { onClose() }
                    l.startsWith("out ") -> window.fromPage(l.drop(4), ::run)
                    else -> println("Plugin page: $l")
                }
            }
        }.onFailure { println("Plugin page: $it") }
        if (!ended && !shown) SwingUtilities.invokeLater { onFail() } else if (!ended) SwingUtilities.invokeLater { onClose() }
    }.apply { isDaemon = true; name = "plugin page"; start() }

    fun change() = tell(buildJsonObject { put("w", window.width); put("h", window.height); put("shown", window.shown) })
    fun close() { ended = true; window.gone(); tell(buildJsonObject { put("end", true) }); process?.let { p -> Thread { if (!p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) p.destroyForcibly() }.apply { isDaemon = true; start() } } }

    companion object {
        /** (NODERAFT_PAGES=apart asks for it by hand.) */
        val wanted: Boolean get() = (LinuxScreen.wayland || System.getenv("NODERAFT_PAGES") == "apart") && !failed
        /** There is no X11 here: the browser shows the pages. */
        var failed by mutableStateOf(false)
    }
}

@Composable
internal fun HelperApart(window: PluginWindow, onClose: () -> Unit) {
    val back = Color(MaterialTheme.colorScheme.surface.toArgb())
    val end = rememberUpdatedState(onClose)
    val page = remember(window) { HelperPage(window, back, { end.value() }, { HelperPage.failed = true }) }
    DisposableEffect(page) { page.open(); onDispose { page.close() } }
    LaunchedEffect(window.width, window.height, window.shown) { page.change() }
}

/** The program for one page: what [HelperPage] has started. */
internal fun pluginPageProgram() {
    val input = System.`in`.bufferedReader()
    fun next(): JsonObject? = input.readLine()?.let { runCatching { Json.parseToJsonElement(it) as JsonObject }.getOrNull() }
    fun say(s: String) = synchronized(input) { println(s); System.out.flush() }
    val first = next() ?: return
    val back = Color(first.f("back")?.toInt() ?: 0xFFFFFF)
    runCatching {
        javafx.application.Platform.startup {}
        javafx.application.Platform.setImplicitExit(false)
    }.onFailure { say("$it"); Runtime.getRuntime().halt(1) }
    var stage: javafx.stage.Stage? = null
    lateinit var web: FxWeb
    web = FxWeb(first.s("page").orEmpty(), back) { s ->
        if (s == ASKS_MOUSE) { val m = javafx.scene.robot.Robot().mousePosition; val r = stage?.scene?.root?.localToScreen(0.0, 0.0); if (m != null && r != null) web.run("window.__mouse(${m.x - r.x},${m.y - r.y},${m.x},${m.y})") } else say("out $s")
    }
    fun box(kind: javafx.scene.control.Alert.AlertType, m: String) = javafx.scene.control.Alert(kind, m).apply { initOwner(stage); headerText = null; title = first.s("title") }.showAndWait()
    web.alert = { m -> box(javafx.scene.control.Alert.AlertType.INFORMATION, m) }
    web.confirm = { m -> box(javafx.scene.control.Alert.AlertType.CONFIRMATION, m).orElse(null) == javafx.scene.control.ButtonType.OK }
    web.prompt = { m, d -> javafx.scene.control.TextInputDialog(d).apply { initOwner(stage); headerText = null; contentText = m; title = first.s("title") }.showAndWait().orElse(null) }
    javafx.application.Platform.runLater {
        val s = javafx.stage.Stage(); stage = s
        s.title = first.s("title"); s.scene = web.scene(); s.isResizable = false; s.isAlwaysOnTop = true
        fun size(o: JsonObject) { (s.scene.root as javafx.scene.web.WebView).setPrefSize((o.f("w") ?: 300f).toDouble(), (o.f("h") ?: 200f).toDouble()); s.sizeToScene() }
        s.setOnCloseRequest { it.consume(); say("closed") }
        size(first)
        if (first.b("shown") != false) s.show()
        say("ready")
        Thread {
            while (true) {
                val o = next() ?: Runtime.getRuntime().halt(0).let { return@Thread }
                o.s("js")?.let { web.run(it) }
                if (o.b("end") == true) Runtime.getRuntime().halt(0)
                if ("w" in o) javafx.application.Platform.runLater { size(o); if (o.b("shown") == false) s.hide() else if (!s.isShowing) s.show() }
            }
        }.start()
    }
}
