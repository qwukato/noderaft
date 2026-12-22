// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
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
    /** How deep a press squishes: 0 none … 1 the guidelines … 2 twice as deep. */
    val depth: Float = 1f,
) {
    /** Timed (no spring): a plain emphasized curve of [durationMs]. */
    val timed get() = style == "tween"
    val durationMs: Int get() = when (speed) { "fast" -> 200; "slow" -> 500; else -> 300 }
    val none get() = style == "none"

    /** Spatial spring (damping, stiffness): MotionScheme.expressive() / standard() — fast, default and slow. */
    fun spatial(): Pair<Float, Float> = if (style == "oneui") when (speed) {
        // One UI: a quick start that settles softly, the knob or pill just touching its place (no visible bounce)
        "fast" -> 0.95f to 900f
        "slow" -> 1f to 170f
        else -> 0.92f to 420f
    } else if (style == "ios") when (speed) {
        // SwiftUI's springs: .snappy, .smooth (response 0.55, damping 0.825), and a slower .smooth
        "fast" -> 0.85f to 500f
        "slow" -> 0.9f to 130f
        else -> 0.83f to 260f
    } else if (style == "bouncy") when (speed) {
        "fast" -> 0.45f to 700f
        "slow" -> 0.5f to 180f
        else -> 0.5f to 350f
    } else if (style == "gentle") when (speed) {
        "fast" -> 1f to 900f
        "slow" -> 1f to 150f
        else -> 1f to 300f
    } else if (style == "standard") when (speed) {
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
    ownKit(key) -> "default"
    else -> "default"
}

fun motionOf(root: Node?): CompMotion {
    val p = root?.libProps.orEmpty()
    val speed = p["_speed"].takeIf { !it.isNullOrEmpty() && it != "auto" } ?: guidelineSpeed(root?.libKey)
    // Material 3 Expressive is the current guideline (MaterialExpressiveTheme's motion); Standard is a setting
    val ios = ownKit(root?.libKey)
    val own = if (isOneUi(root?.libKey)) "oneui" else if (ios) "ios" else "expressive"
    val style = p["_motion"]?.takeIf { it.isNotEmpty() && (!ios || it in motionStylesFor(root?.libKey).map { s -> s.key }) } ?: own
    return CompMotion(
        style = style,
        speed = speed,
        ripple = p["_ripple"] != "false",
        press = p["_press"] != "false",
        select = p["_select"] != "false",
        depth = when (p["_depth"]) { "none" -> 0f; "light" -> 0.5f; "deep" -> 2f; else -> 1f },
    )
}

/** Titles for the settings (Properties → Component → Animation). */
class MotionStyle(val key: String, val title: () -> String, val note: () -> String)

val MotionStyles: List<MotionStyle> = listOf(
    MotionStyle("expressive", { tr("Expressive", "Expressive") }, { tr("M3 Expressive springs, a light bounce", "Пружины M3 Expressive, лёгкий отскок") }),
    MotionStyle("standard", { tr("Standard", "Стандарт") }, { tr("M3 standard springs, calm", "Пружины M3, спокойно") }),
    MotionStyle("bouncy", { tr("Bouncy", "Упругая") }, { tr("Springy, playful", "Пружинит, игриво") }),
    MotionStyle("gentle", { tr("Smooth", "Плавная") }, { tr("Glides, no bounce", "Скользит без отскока") }),
    MotionStyle("tween", { tr("Timed", "По времени") }, { tr("Emphasized curve, fixed time", "Кривая Emphasized, точное время") }),
    MotionStyle("none", { tr("None", "Без анимации") }, { tr("Changes at once", "Сразу, без движения") }),
)

/** iOS components move like iOS: no Material names here. */
val IosMotionStyles: List<MotionStyle> = listOf(
    MotionStyle("ios", { tr("Like iOS", "Как в iOS") }, { tr("Apple's smooth spring", "Мягкая пружина Apple") }),
    MotionStyle("bouncy", { tr("Bouncy", "Упругая") }, { tr("Springy, playful", "Пружинит, игриво") }),
    MotionStyle("gentle", { tr("Smooth", "Плавная") }, { tr("Glides, no bounce", "Скользит без отскока") }),
    MotionStyle("tween", { tr("Timed", "По времени") }, { tr("Ease in-out, fixed time", "Плавный разгон, точное время") }),
    MotionStyle("none", { tr("None", "Без анимации") }, { tr("Changes at once", "Сразу, без движения") }),
)

/** One UI components move like One UI. */
val OneUiMotionStyles: List<MotionStyle> = listOf(
    MotionStyle("oneui", { "One UI" }, { tr("Quick start, soft landing", "Быстрый старт, мягкая остановка") }),
) + IosMotionStyles.drop(1)

/** The animation styles offered for a component of the kit [key] belongs to. */
fun motionStylesFor(key: String?): List<MotionStyle> = if (isOneUi(key)) OneUiMotionStyles else if (ownKit(key)) IosMotionStyles else MotionStyles

val PressDepths: List<Pair<String, () -> String>> = listOf(
    "none" to { tr("None", "Нет") }, "light" to { tr("Light", "Слабое") }, "normal" to { tr("Guidelines", "По гайдлайнам") }, "deep" to { tr("Deep", "Сильное") },
)

val MotionSpeeds: List<Pair<String, () -> String>> = listOf(
    "auto" to { tr("By guidelines", "По гайдлайнам") },
    "fast" to { tr("Fast", "Быстро") },
    "default" to { tr("Default", "Обычно") },
    "slow" to { tr("Slow", "Медленно") },
)
