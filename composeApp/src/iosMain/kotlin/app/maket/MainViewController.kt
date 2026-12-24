// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package app.maket

import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.window.ComposeUIViewController
import app.maket.data.AppLifecycle
import app.maket.platform.barsChanged
import app.maket.platform.darkBars
import app.maket.platform.ioDispatcher
import app.maket.platform.onMain
import app.maket.platform.readPicked
import app.maket.ui.home.IncomingFiles
import kotlinx.cinterop.ObjCObjectBase.OverrideInit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import platform.Foundation.NSCoder
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIBackgroundTaskInvalid
import platform.UIKit.UIColor
import platform.UIKit.UIStatusBarStyle
import platform.UIKit.UIStatusBarStyleDarkContent
import platform.UIKit.UIStatusBarStyleLightContent
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.UIKit.UIViewController
import platform.UIKit.addChildViewController
import platform.UIKit.didMoveToParentViewController
import platform.UIKit.systemBackgroundColor

private val background = CoroutineScope(SupervisorJob() + ioDispatcher)

/** Holds the Compose screen and tells the system which way the status bar reads best on it. */
private class NoderaftController : UIViewController {
    @OverrideInit
    constructor() : super(nibName = null, bundle = null)

    @OverrideInit
    constructor(coder: NSCoder) : super(coder)

    override fun viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor.systemBackgroundColor
        // The app moves its own sheets and fields above the keyboard (imePadding), like on Android
        // (parallelRendering stays off: a minute of a playing video under glass, and Skia's store of textures fell apart
        // on Compose's second thread, taking the app with it)
        val compose = ComposeUIViewController(configure = { onFocusBehavior = OnFocusBehavior.DoNothing }) { App() }
        addChildViewController(compose)
        compose.view.setFrame(view.bounds)
        compose.view.autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
        view.addSubview(compose.view)
        compose.didMoveToParentViewController(this)
        barsChanged = { onMain { setNeedsStatusBarAppearanceUpdate() } }
    }

    override fun preferredStatusBarStyle(): UIStatusBarStyle = if (darkBars) UIStatusBarStyleLightContent else UIStatusBarStyleDarkContent
}

/** The app's only screen, for the window that iosApp makes. */
fun MainViewController(): UIViewController {
    (NSProcessInfo.processInfo.environment["NODERAFT_START"] as? String)?.let { StartAt.words = it.split(' ', ',').filter(String::isNotEmpty).toSet() }
    return NoderaftController()
}

/** A .noderaft design opened from Files, Telegram, mail… */
fun openFile(url: NSURL) {
    background.launch {
        val bytes = readPicked(url) ?: return@launch
        val text = bytes.decodeToString()
        // Only take it if it really is a design
        if (!text.trimStart().startsWith("{") || !text.contains("\"nodes\"")) return@launch
        onMain { IncomingFiles.offer(bytes) }
    }
}

/** The app goes to the background: what hasn't been written yet is written now, before iOS puts it to sleep. */
fun saveNow() {
    app.maket.editor.VideoStage.playing?.background(true)
    val app = UIApplication.sharedApplication
    var task = UIBackgroundTaskInvalid
    task = app.beginBackgroundTaskWithExpirationHandler { app.endBackgroundTask(task) }
    background.launch {
        runCatching { AppLifecycle.flush() }
        onMain { app.endBackgroundTask(task) }
    }
}

/** Back on screen: videos go on. */
fun appIsBack() { app.maket.editor.VideoStage.playing?.background(false) }
