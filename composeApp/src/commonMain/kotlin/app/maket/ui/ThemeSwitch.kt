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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.hypot
import kotlin.math.max

/**
 * Switching the interface design (Material 3 ↔ Material 3 Expressive) or light / dark: the new look spreads out
 * in a circle from where the finger touched, over a still picture of the old one — so nothing jumps; the whole
 * screen changes in one calm, continuous motion (emphasized decelerate, the M3 easing for things coming to rest).
 */
class ThemeSwitcher {
    internal var layer: GraphicsLayer? = null
    internal var snapshot by mutableStateOf<ImageBitmap?>(null)
    internal val progress = Animatable(0f)
    internal var origin = Offset.Unspecified
    val busy: Boolean get() = snapshot != null

    /** Keeps a picture of the screen as it is now; false if there is nothing to keep yet. */
    suspend fun capture(): Boolean {
        val l = layer ?: return false
        snapshot = runCatching { l.toImageBitmap() }.getOrNull()
        return snapshot != null
    }

    /** Uncovers the new look from the touch point, then lets the picture go. */
    suspend fun reveal() {
        try {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(650, easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)))
        } finally {
            snapshot = null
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
            // Remembers where the last touch landed (without taking it), to start the reveal there
            .pointerInput(switcher) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        e.changes.firstOrNull { it.changedToDown() }?.let { switcher.origin = it.position }
                    }
                }
            }
            .drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
                val snap = switcher.snapshot ?: return@drawWithContent
                val o = if (switcher.origin.isSpecified) switcher.origin else Offset(size.width / 2f, size.height / 2f)
                // Far enough to clear the farthest corner
                val far = max(max(hypot(o.x, o.y), hypot(size.width - o.x, o.y)), max(hypot(o.x, size.height - o.y), hypot(size.width - o.x, size.height - o.y)))
                val r = far * switcher.progress.value
                val hole = Path().apply { addOval(Rect(o, r)) }
                clipPath(hole, ClipOp.Difference) { drawImage(snap) }
            },
    ) { content() }
}
