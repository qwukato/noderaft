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

/**
 * The motion scheme as Compose springs. [expressive] picks the M3 Expressive scheme (bouncier spatial springs) or
 * the standard Material 3 one (critically damped, quicker); effects (colour, opacity) are the same in both.
 *   standard:   spatial fast 0.9 / 1400, default 0.9 / 700, slow 0.9 / 300
 *   expressive: spatial fast 0.6 / 800,  default 0.8 / 380, slow 0.8 / 200
 *   effects:    damping 1, fast 3800, default 1600, slow 800
 */
object Motion {
    /** Set by the theme from the interface design setting. */
    var expressive: Boolean = false

    /** Small components: buttons, chips, switches. */
    fun <T> fastSpatial() = if (expressive) spring<T>(dampingRatio = 0.6f, stiffness = 800f) else spring(dampingRatio = 0.9f, stiffness = 1400f)

    /** Default spatial movement. */
    fun <T> spatial() = if (expressive) spring<T>(dampingRatio = 0.8f, stiffness = 380f) else spring(dampingRatio = 0.9f, stiffness = 700f)

    /** Large surfaces: sheets, docks, panels — no overshoot in either scheme. */
    fun <T> smooth() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = if (expressive) 500f else 700f)

    /** Big moves (a full-screen change): slow spatial. */
    fun <T> slowSpatial() = if (expressive) spring<T>(dampingRatio = 0.8f, stiffness = 200f) else spring(dampingRatio = 0.9f, stiffness = 300f)

    /** Slow colour / opacity (staggers, large fades). */
    fun <T> slowEffects() = spring<T>(dampingRatio = 1f, stiffness = 800f)

    /** Color / opacity. */
    fun <T> effects() = spring<T>(dampingRatio = 1f, stiffness = 1600f)

    /** Quick colour / opacity changes (state layers, small toggles). */
    fun <T> fastEffects() = spring<T>(dampingRatio = 1f, stiffness = 3800f)

    val intOffsetSmooth get() = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = if (expressive) 500f else 700f, visibilityThreshold = IntOffset(1, 1))
    val intOffsetSpatial get() = if (expressive) spring(dampingRatio = 0.8f, stiffness = 380f, visibilityThreshold = IntOffset(1, 1)) else spring(dampingRatio = 0.9f, stiffness = 700f, visibilityThreshold = IntOffset(1, 1))
    val intSizeSmooth get() = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = if (expressive) 500f else 700f, visibilityThreshold = IntSize(1, 1))
    val intSizeSpatial get() = if (expressive) spring(dampingRatio = 0.8f, stiffness = 380f, visibilityThreshold = IntSize(1, 1)) else spring(dampingRatio = 0.9f, stiffness = 700f, visibilityThreshold = IntSize(1, 1))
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
