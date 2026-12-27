// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.viewinterop.AndroidView

actual val pluginWindowsApart: Boolean = false

@Composable
actual fun PluginApart(window: PluginWindow, canvas: Rect, onClose: () -> Unit, header: @Composable (drag: Modifier) -> Unit) {}

/** What the page speaks through (it is on a thread of the web view's own there). */
private class Door(private val got: (String) -> Unit) {
    @android.webkit.JavascriptInterface
    fun out(s: String) = got(s)
}

/** Where chosen files go: the web view waits for them. */
private class Chosen { var files: ValueCallback<Array<Uri>>? = null }

@android.annotation.SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun PluginPage(window: PluginWindow, modifier: Modifier) {
    val chosen = remember { Chosen() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val many = r.data?.clipData?.let { c -> Array(c.itemCount) { c.getItemAt(it).uri } }
        chosen.files?.onReceiveValue(if (r.resultCode != Activity.RESULT_OK) null else many ?: WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data)); chosen.files = null
    }
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                // (left at "as tall as its content", a web view gives a page that fills its height no height at all)
                layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.allowFileAccess = false
                settings.textZoom = 100
                overScrollMode = android.view.View.OVER_SCROLL_NEVER
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                webViewClient = object : WebViewClient() {
                    // The page itself may go where it likes inside its frame; the shell around it stays
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = request.isForMainFrame
                    override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean = true
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onShowFileChooser(view: WebView, files: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                        chosen.files?.onReceiveValue(null); chosen.files = files
                        val i = params.createIntent().putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.mode == FileChooserParams.MODE_OPEN_MULTIPLE)
                        return runCatching { pick.launch(i) }.onFailure { chosen.files = null }.isSuccess
                    }
                }
                val web = this
                addJavascriptInterface(Door { s -> window.fromPage(s) { js -> web.post { web.evaluateJavascript(js, null) } } }, "__door")
                // (pages speak to https://www.figma.com: this is who hears them)
                loadDataWithBaseURL("https://www.figma.com/", window.shell().replaceFirst("<script>", "<script>window.__out=function(s){__door.out(s)};"), "text/html", "utf-8", null)
            }
        },
        modifier = modifier,
        update = { it.evaluateJavascript("window.__want&&__want(${window.width})", null) },
        onRelease = { window.gone(); it.loadUrl("about:blank"); it.destroy() },
    )
}

actual fun warmPluginPages() {}
