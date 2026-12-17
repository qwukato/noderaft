package app.maket.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/** M3 Expressive motion scheme as Compose springs. */
object Motion {
    /** Small components: buttons, chips, switches — a little bounce. */
    fun <T> fastSpatial() = spring<T>(dampingRatio = 0.6f, stiffness = 800f)

    /** Default spatial movement. */
    fun <T> spatial() = spring<T>(dampingRatio = 0.8f, stiffness = 380f)

    /** Large surfaces: sheets, docks, panels — no overshoot. */
    fun <T> smooth() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 500f)

    /** Color / opacity. */
    fun <T> effects() = spring<T>(dampingRatio = 1f, stiffness = 1600f)

    val intOffsetSmooth = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 500f, visibilityThreshold = IntOffset(1, 1))
    val intOffsetSpatial = spring(dampingRatio = 0.8f, stiffness = 380f, visibilityThreshold = IntOffset(1, 1))
    val intSizeSmooth = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 500f, visibilityThreshold = IntSize(1, 1))
    val intSizeSpatial = spring(dampingRatio = 0.85f, stiffness = 420f, visibilityThreshold = IntSize(1, 1))
}

/** Expressive press feedback: squish on press, spring back with a little overshoot on release. */
fun Modifier.pressScale(interaction: MutableInteractionSource, pressedScale: Float = 0.9f): Modifier = composed {
    // The squish on press is Expressive motion; Material 3 answers a press with its ripple / state layer only
    if (!app.maket.ui.theme.isExpressive) return@composed Modifier
    val pressed by interaction.collectIsPressedAsState()
    val s by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (pressed) tween(90) else spring(dampingRatio = 0.45f, stiffness = 700f),
        label = "press",
    )
    graphicsLayer {
        scaleX = s
        scaleY = s
    }
}
