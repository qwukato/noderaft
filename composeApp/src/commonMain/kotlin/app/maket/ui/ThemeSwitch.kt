// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer

/**
 * Switching the interface design (Material 3 ↔ Material 3 Expressive) or light / dark.
 *
 * A still picture of the old screen is laid over the app, the new look is built underneath while the picture
 * still covers it (the heavy first frames of the new theme never show), and only once the new screen draws at an
 * even pace does the picture fade away — one calm cross-fade on the M3 emphasized curve, nothing moving or jumping.
 * The screen is recorded only for that one picture, not on every frame.
 */
class ThemeSwitcher {
    internal var layer: GraphicsLayer? = null
    internal var recording by mutableStateOf(false)
    internal var snapshot by mutableStateOf<ImageBitmap?>(null)
    internal val fade = Animatable(1f)
    val busy: Boolean get() = snapshot != null || recording

    /** Keeps a picture of the screen as it is now; false if there is nothing to keep. */
    suspend fun capture(): Boolean {
        val l = layer ?: return false
        recording = true
        try {
            // Two frames: one to record the screen into the layer, one to be sure it's complete
            withFrameNanos { }
            withFrameNanos { }
            fade.snapTo(1f)
            snapshot = runCatching { l.toImageBitmap() }.getOrNull()
        } finally {
            recording = false
        }
        return snapshot != null
    }

    /** Waits for the new look to settle under the picture, then fades the picture out. */
    suspend fun reveal() {
        try {
            // Let the new theme compose and lay out under cover: wait until frames come at an even pace again
            // (or a quarter second at most), so the fade runs over a screen that is already still
            var last = withFrameNanos { it }
            var calm = 0
            var waited = 0L
            while (calm < 3 && waited < 250_000_000L) {
                val now = withFrameNanos { it }
                val dt = now - last
                waited += dt
                calm = if (dt < 20_000_000L) calm + 1 else 0
                last = now
            }
            fade.animateTo(0f, tween(380, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)))
        } finally {
            snapshot = null
            fade.snapTo(1f)
        }
    }
}

@Composable
fun rememberThemeSwitcher() = remember { ThemeSwitcher() }

@Composable
fun ThemeSwitchHost(switcher: ThemeSwitcher, content: @Composable () -> Unit) {
    val layer = rememberGraphicsLayer()
    switcher.layer = layer
    Box(
        Modifier
            .fillMaxSize()
            .drawWithContent {
                if (switcher.recording) {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                } else drawContent()
                val snap = switcher.snapshot ?: return@drawWithContent
                drawImage(snap, alpha = switcher.fade.value.coerceIn(0f, 1f))
            },
    ) { content() }
}
