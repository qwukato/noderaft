// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import app.maket.platform.PlatformBackGesture
import app.maket.platform.PopupBackGesture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Material's easing of the gesture "back": it answers at once, then resists. */
private val BackEase = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)

/**
 * The gesture "back" while the finger is still down (Android 14 and later): what it would close gives way under the finger,
 * and springs back if the finger returns. Elsewhere [progress] stays 0 and "back" simply happens.
 */
@Stable
class BackPull internal constructor(private val scope: CoroutineScope) {
    /** 0: not pulled, 1: as far as it goes; eased already. */
    var progress by mutableFloatStateOf(0f)
        private set

    /** The edge the finger came from: -1 the left one, 1 the right one. */
    var side by mutableFloatStateOf(-1f)
        private set
    private var going: Job? = null

    internal fun move(p: Float, fromRight: Boolean) {
        going?.cancel()
        side = if (fromRight) 1f else -1f
        progress = BackEase.transform(p.coerceIn(0f, 1f))
    }

    internal fun release() {
        if (progress == 0f) return
        going?.cancel()
        going = scope.launch { animate(progress, 0f, animationSpec = spring(dampingRatio = 1f, stiffness = 500f, visibilityThreshold = 0.001f)) { v, _ -> progress = v } }
    }
}

/** Takes the system's "back" while [enabled]; what it returns moves the thing that is about to close. */
@Composable
fun rememberBackPull(enabled: Boolean, onBack: () -> Unit): BackPull {
    val scope = rememberCoroutineScope()
    val pull = remember { BackPull(scope) }
    // (closed by the gesture and opened again: it starts whole)
    LaunchedEffect(enabled) { if (enabled) pull.release() }
    PlatformBackGesture(enabled, pull::move, pull::release, onBack)
    return pull
}

/** The same for a popup, which is a window of its own to the system. */
@Composable
fun rememberPopupPull(enabled: Boolean, onBack: () -> Unit): BackPull {
    val scope = rememberCoroutineScope()
    val pull = remember { BackPull(scope) }
    LaunchedEffect(enabled) { if (enabled) pull.release() }
    PopupBackGesture(enabled, pull::move, pull::release, onBack)
    return pull
}

/** A bottom sheet under the gesture: it narrows by up to 48 dp, standing on its bottom edge (as Material's own sheets do). */
fun Modifier.backSheet(pull: BackPull): Modifier = graphicsLayer {
    val p = pull.progress
    if (p > 0f && size.width > 0f) {
        val s = 1f - p * 48.dp.toPx() / size.width
        scaleX = s; scaleY = s
        transformOrigin = TransformOrigin(0.5f, 1f)
    }
}

/** A panel standing at the left edge: it narrows towards that edge. */
fun Modifier.backPanel(pull: BackPull): Modifier = graphicsLayer {
    val p = pull.progress
    if (p > 0f && size.width > 0f) {
        val s = 1f - p * 32.dp.toPx() / size.width
        scaleX = s; scaleY = s
        transformOrigin = TransformOrigin(0f, 0.5f)
    }
}

/** A dialog or a menu: a tenth smaller, moved a little after the finger. */
fun Modifier.backCard(pull: BackPull, origin: () -> TransformOrigin = { TransformOrigin.Center }): Modifier = graphicsLayer {
    val p = pull.progress
    if (p > 0f) {
        val s = 1f - 0.1f * p
        scaleX = s; scaleY = s
        transformOrigin = origin()
        translationX = -pull.side * p * 8.dp.toPx()
    }
}

/** A page over the whole screen: it comes off the edges as a rounded card, and what is under it shows. */
fun Modifier.backPage(pull: BackPull): Modifier = graphicsLayer {
    val p = pull.progress
    if (p > 0f) {
        val s = 1f - 0.1f * p
        scaleX = s; scaleY = s
        translationX = -pull.side * p * (size.width * 0.05f - 8.dp.toPx()).coerceAtLeast(0f)
        shape = RoundedCornerShape(32.dp * (p * 3f).coerceAtMost(1f))
        clip = true
    }
}
