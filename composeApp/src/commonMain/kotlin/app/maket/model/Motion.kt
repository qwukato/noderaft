// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.model

import kotlinx.serialization.Serializable

// Motion (Figma's): a frame has a timeline, its layers have keys on it and ready-made animations. Nothing of a layer changes for it:
// what a layer looks like at a moment is worked out from it as it was designed (see app.maket.motion).

/** How a value gets from one key to the next: a curve or a spring, or it stays and jumps at the end ([hold]). */
@Serializable
data class Ease(
    val kind: ProtoEasing = ProtoEasing.EASE_IN_OUT,
    /** Custom bezier: x1, y1, x2, y2. */
    val bezier: List<Float> = emptyList(),
    /** Custom spring: stiffness, damping, mass. */
    val spring: List<Float> = emptyList(),
    val hold: Boolean = false,
)

/** What a property is at a moment: its numbers, colours and words (see app.maket.motion.MProp). */
@Serializable
data class Val(val v: List<Float> = emptyList(), val c: List<Long> = emptyList(), val s: String? = null)

/** A moment at which a property is told. */
@Serializable
data class Key(
    /** Milliseconds from the start of the timeline. */
    val t: Float,
    val at: Val,
    /** How it comes here from the key before. */
    val ease: Ease = Ease(),
    /** A place: handles of the way it goes, to the key before (x, y) and to the next (x, y), from this place. Empty = straight on. */
    val bend: List<Float> = emptyList(),
)

/** One property over time; [keys] are in order. */
@Serializable
data class Track(val prop: String, val keys: List<Key>, val off: Boolean = false)

@Serializable
enum class ClipPhase { IN, LOOP, OUT }

/** What a ready-made animation goes over one by one: the whole layer, a text's letters, words or lines, or the layers inside. */
@Serializable
enum class ClipBy { LAYER, LETTER, WORD, LINE, CHILD }

@Serializable
enum class ClipOrder { FORWARD, BACKWARD, CENTER, RANDOM }

/** A ready-made animation of a layer (Figma's animation style): a stretch of the timeline with a look of its own. */
@Serializable
data class MotionClip(
    val id: String,
    /** Which one: a name of app.maket.motion.Looks. */
    val look: String,
    val phase: ClipPhase = ClipPhase.IN,
    val start: Float = 0f,
    val length: Float = 600f,
    val ease: Ease = Ease(ProtoEasing.EASE_OUT),
    /** The side it comes from or goes to, where there is one: 0 from below, 1 from above, 2 from the left, 3 from the right. */
    val dir: Int = 0,
    /** How strong: 1 = as made. */
    val amount: Float = 1f,
    val by: ClipBy = ClipBy.LAYER,
    val order: ClipOrder = ClipOrder.FORWARD,
    /** How much of the whole time each part takes, 0 (one after another, at once) to 1 (all together). */
    val overlap: Float = 0.5f,
    /** [ClipPhase.LOOP]: how many times within [length]. */
    val times: Int = 1,
    val off: Boolean = false,
)

/** How a layer moves on the timeline it is on. */
@Serializable
data class NodeMotion(
    val tracks: List<Track> = emptyList(),
    val clips: List<MotionClip> = emptyList(),
    /** The point it turns and grows around, in shares of its box (Figma's origin). */
    val ox: Float = 0.5f,
    val oy: Float = 0.5f,
    /** Turns to face the way it goes. */
    val along: Boolean = false,
    /** A layer with a timeline of its own: when that one starts on this. */
    val start: Float = 0f,
) {
    val isPlain: Boolean get() = tracks.isEmpty() && clips.isEmpty() && ox == 0.5f && oy == 0.5f && !along && start == 0f
}

@Serializable
enum class MotionLoop { ONCE, LOOP, PINGPONG }

/** When a timeline starts in Play mode: with its screen, by a tap on it, or only by an interaction. */
@Serializable
enum class MotionStart { SCREEN, TAP, ACTION }

/** A sound on a timeline. */
@Serializable
data class SoundClip(
    val id: String,
    /** The file's name in the app's own folder (see VideoStore), and what it was called. */
    val file: String,
    val name: String = "",
    /** The whole file's length, ms. */
    val length: Float = 0f,
    /** When it is heard first, and which part of it, ms. */
    val at: Float = 0f,
    val from: Float = 0f,
    val to: Float = 0f,
    val volume: Float = 1f,
    val fadeIn: Float = 0f,
    val fadeOut: Float = 0f,
    val off: Boolean = false,
) {
    val lasts: Float get() = (if (to > from) to - from else length - from).coerceAtLeast(0f)
}

/** The time of a frame (or a component): all keys of its layers are on it. */
@Serializable
data class Timeline(
    val length: Float = 2000f,
    val loop: MotionLoop = MotionLoop.ONCE,
    val start: MotionStart = MotionStart.SCREEN,
    /** What changes of the frame itself. */
    val own: List<Track> = emptyList(),
    /** Shown in frames of a film ([fps] a second) and not in milliseconds. */
    val inFrames: Boolean = false,
    val fps: Int = 60,
    /** Things stick to every so many ms; 0 = no grid. */
    val grid: Float = 50f,
    val sounds: List<SoundClip> = emptyList(),
)

/** Path trim (Figma): only the part of the lines from [start] to [end] is drawn, 0..1, moved on by [shift]. */
@Serializable
data class Trim(val start: Float = 0f, val end: Float = 1f, val shift: Float = 0f) {
    val isWhole: Boolean get() = start <= 0.0005f && end >= 0.9995f
}

/** A text of which every letter, word or line has a state of its own at a moment. */
data class TextPart(val clip: MotionClip, /** How far the clip is, 0..1. */ val p: Float)

/**
 * What a layer has on top of its design at one moment: made by the timeline for drawing only, never saved. Its moves and turns are
 * in its place already; what can't be told in a layer's own words is here.
 */
data class Pose(
    val sx: Float = 1f,
    val sy: Float = 1f,
    /** The point it grows around, in shares of its box. */
    val px: Float = 0.5f,
    val py: Float = 0.5f,
    val alpha: Float = 1f,
    val blur: Float = 0f,
    /** The part of its box that is seen: left, top, right, bottom in shares; null = all. */
    val seen: List<Float>? = null,
    val text: List<TextPart> = emptyList(),
    /** The part of its lines a ready-made animation has drawn so far. */
    val trim: Trim? = null,
) {
    val scales: Boolean get() = sx != 1f || sy != 1f
    val isPlain: Boolean get() = !scales && alpha >= 0.9995f && blur <= 0.05f && seen == null && text.isEmpty() && trim == null
}

/** Whether anything of this layer changes with time. */
val Node.moves: Boolean get() = motion?.let { m -> m.tracks.any { !it.off && it.keys.isNotEmpty() } || m.clips.any { !it.off } } == true

/** Whose time a layer is on: the nearest thing around it with a timeline — its screen, or the component it is in. A screen is on its own. */
fun Map<String, Node>.timeOf(id: String): String? {
    val n = this[id] ?: return null
    return if (n.parentId == null) n.id.takeIf { n.ownsTime() } else ownerFrom(n.parentId)
}

internal fun Map<String, Node>.ownerFrom(id: String): String? {
    var n = this[id] ?: return null
    var guard = 0
    while (guard++ < 400) { if (n.ownsTime()) return n.id; n = this[n.parentId ?: return null] ?: return null }
    return null
}

/** Where the timeline stands [t] ms after it was started: stays at its end, goes round, or there and back. */
fun Timeline.place(t: Float): Float {
    val l = length.coerceAtLeast(1f)
    if (t <= 0f) return 0f
    return when (loop) {
        MotionLoop.ONCE -> minOf(t, l)
        MotionLoop.LOOP -> t % l
        MotionLoop.PINGPONG -> (t % (l * 2f)).let { if (it <= l) it else l * 2f - it }
    }
}

/** Actions with a timeline: of the screen, or of a component on it. */
val ProtoAction.toMotion: Boolean
    get() = this == ProtoAction.MOTION_TOGGLE || this == ProtoAction.MOTION_PLAY || this == ProtoAction.MOTION_PAUSE || this == ProtoAction.MOTION_RESTART || this == ProtoAction.MOTION_BACK

/** A screen, a main component, or anything given a timeline. */
fun Node.ownsTime(): Boolean = type == NodeType.FRAME && (parentId == null || isComponent || timeline != null)
