// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.maket.plugins

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.viewinterop.UIKitView
import app.maket.platform.InOwnPoints
import kotlinx.cinterop.readValue
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSURL
import platform.UIKit.UIColor
import platform.UIKit.UIScrollViewContentInsetAdjustmentBehavior
import platform.WebKit.WKScriptMessage
import platform.WebKit.WKScriptMessageHandlerProtocol
import platform.WebKit.WKUserContentController
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

actual val pluginWindowsApart: Boolean = false

@Composable
actual fun PluginApart(window: PluginWindow, canvas: Rect, onClose: () -> Unit, header: @Composable (drag: Modifier) -> Unit) {}

/** What the page speaks through. */
private class Door(private val window: PluginWindow) : NSObject(), WKScriptMessageHandlerProtocol {
    var web: WKWebView? = null
    override fun userContentController(userContentController: WKUserContentController, didReceiveScriptMessage: WKScriptMessage) {
        val s = didReceiveScriptMessage.body as? String ?: return
        window.fromPage(s) { js -> dispatch_async(dispatch_get_main_queue()) { web?.evaluateJavaScript(js, completionHandler = null) } }
    }
}

@Composable
actual fun PluginPage(window: PluginWindow, modifier: Modifier) {
    val door = remember(window) { Door(window) }
    InOwnPoints(modifier) {
        UIKitView(
            factory = {
                val set = WKWebViewConfiguration()
                set.userContentController.addScriptMessageHandler(door, name = "door")
                WKWebView(frame = CGRectZero.readValue(), configuration = set).apply {
                    door.web = this
                    setOpaque(false); setBackgroundColor(UIColor.clearColor)
                    scrollView.setBounces(false); scrollView.setScrollEnabled(false)
                    scrollView.setContentInsetAdjustmentBehavior(UIScrollViewContentInsetAdjustmentBehavior.UIScrollViewContentInsetAdjustmentNever)
                    // (pages speak to https://www.figma.com: this is who hears them)
                    loadHTMLString(window.shell().replaceFirst("<script>", "<script>window.__out=function(s){webkit.messageHandlers.door.postMessage(s)};"), baseURL = NSURL.URLWithString("https://www.figma.com/"))
                }
            },
            update = { it.evaluateJavaScript("window.__want&&__want(${window.width})", completionHandler = null) },
            onRelease = { window.gone(); door.web = null; it.configuration.userContentController.removeScriptMessageHandlerForName("door"); it.stopLoading() },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

actual fun warmPluginPages() {}
