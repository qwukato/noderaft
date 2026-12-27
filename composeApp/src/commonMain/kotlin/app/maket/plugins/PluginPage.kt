// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Whether a plugin's window is one of the system's own (a computer) and not a card over the canvas. */
expect val pluginWindowsApart: Boolean

/** The page of a plugin, in the system's web view. */
@Composable
expect fun PluginPage(window: PluginWindow, modifier: Modifier)

/** On a computer: the window itself, with the app's [header] over the page; the header's modifier lets the window be dragged. Elsewhere nothing. */
@Composable
expect fun PluginApart(window: PluginWindow, /** The canvas on the app's window, in pixels: the plugin's window begins over it. */ canvas: androidx.compose.ui.geometry.Rect, onClose: () -> Unit, header: @Composable (drag: Modifier) -> Unit)

/** What the shell's page has to say besides the plugin's own messages. Returns false when it is for the plugin. */
internal fun PluginWindow.fromPage(message: String, say: (String) -> Unit) {
    if (message == "{\"t\":\"ready\"}") ready { say("window.__in(${kotlinx.serialization.json.JsonPrimitive(it)})") } else heard(message)
}

/** Wakes the web view up ahead of the first window: it takes a moment. Not on the screen's thread. */
expect fun warmPluginPages()
