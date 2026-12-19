package app.maket.editor

import app.maket.model.Node
import app.maket.ui.tr

/**
 * How a component moves in Play mode — Material 3's motion scheme (androidx.compose.material3 MotionScheme, motion
 * tokens 1.5): springs for space (position, size, shape) and stiffer, never-bouncing springs for effects (colour,
 * opacity). Each component starts with the speed the guidelines give its kind; Properties → Component can change it.
 *
 * Settings live in the component's props under keys that start with "_" (they never change how it is built):
 * `_motion` expressive | standard | none, `_speed` auto | fast | default | slow, `_ripple`, `_press`, `_select` (true / false).
 */
data class CompMotion(
    val style: String = "expressive",
    val speed: String = "default",
    /** State layer and ripple under the finger. */
    val ripple: Boolean = true,
    /** Pressed shape: the squish and M3 Expressive's shape morph (squarer corners, a switch thumb growing…). */
    val press: Boolean = true,
    /** A tap changes the component's state (selects a tab, flips a switch, opens a menu). */
    val select: Boolean = true,
) {
    val none get() = style == "none"

    /** Spatial spring (damping, stiffness): MotionScheme.expressive() / standard() — fast, default and slow. */
    fun spatial(): Pair<Float, Float> = if (style == "standard") when (speed) {
        "fast" -> 0.9f to 1400f
        "slow" -> 0.9f to 300f
        else -> 0.9f to 700f
    } else when (speed) {
        "fast" -> 0.6f to 800f
        "slow" -> 0.8f to 200f
        else -> 0.8f to 380f
    }

    /** Effects spring: critically damped, the same in both schemes. */
    fun effects(): Pair<Float, Float> = when (speed) {
        "fast" -> 1f to 3800f
        "slow" -> 1f to 800f
        else -> 1f to 1600f
    }
}

/** The guideline speed for each kind of component: small controls move fast, bars default, big surfaces slow. */
fun guidelineSpeed(key: String?): String = when {
    key == null -> "default"
    key in setOf("p-switch", "switch", "p-checkbox", "checkbox", "radio", "p-chip", "p-chip-filter", "chip-filter", "p-button", "p-icon-button",
        "icon-buttons", "p-fab", "badges", "p-slider", "segmented", "p-button-group", "connected") -> "fast"
    // Big moving surfaces (a carousel's items) take the slow spring; dialogs and sheets appear and go on the default one
    key in setOf("m3e-carousel") -> "slow"
    key.startsWith("ios-") -> "default"
    else -> "default"
}

fun motionOf(root: Node?): CompMotion {
    val p = root?.libProps.orEmpty()
    val speed = p["_speed"].takeIf { !it.isNullOrEmpty() && it != "auto" } ?: guidelineSpeed(root?.libKey)
    // Material 3 Expressive is the current guideline (MaterialExpressiveTheme's motion); Standard is a setting
    val style = p["_motion"]?.takeIf { it.isNotEmpty() } ?: "expressive"
    return CompMotion(
        style = style,
        speed = speed,
        ripple = p["_ripple"] != "false",
        press = p["_press"] != "false",
        select = p["_select"] != "false",
    )
}

/** Titles for the settings (Properties → Component → Animation). */
val MotionStyles: List<Pair<String, () -> String>> = listOf(
    "expressive" to { tr("Expressive", "Expressive") },
    "standard" to { tr("Standard", "Стандартная") },
    "none" to { tr("None", "Без анимации") },
)

val MotionSpeeds: List<Pair<String, () -> String>> = listOf(
    "auto" to { tr("By guidelines", "По гайдлайнам") },
    "fast" to { tr("Fast", "Быстро") },
    "default" to { tr("Default", "Обычно") },
    "slow" to { tr("Slow", "Медленно") },
)
