// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Material 3 Expressive shapes for the interface (not the canvas). Each is a radius around the centre for every angle
 * (1 = touching the box), so any two can be morphed into each other point by point.
 */
typealias Radius = (Float) -> Float

object UiShapes {
    val Circle: Radius = { 1f }

    /** A circle with [n] soft scallops (M3 "Cookie"); [depth] how far they dip. */
    fun cookie(n: Int, depth: Float): Radius = { t -> 1f - depth * (1f - cos(n * t)) / 2f }

    /**
     * A soft regular polygon: the same wave kept shallow enough that the outline stays convex
     * (depth < 1 / (1 + n² / 2)), so it reads as a rounded pentagon / hexagon rather than a cookie.
     */
    fun polygon(n: Int): Radius = cookie(n, 0.9f / (1f + n * n / 2f))

    /**
     * A cookie with round lobes and tighter valleys, like the M3 Expressive cookies (rounded stars) rather than a
     * plain sine wave: the dip is shaped by a power so the lobes stay full and the valleys read crisply.
     */
    fun softCookie(n: Int, depth: Float, sharpness: Float = 1.6f): Radius = { t ->
        val w = ((1f - cos(n * t)) / 2f).coerceIn(0f, 1f)
        1f - depth * w.pow(sharpness)
    }

    /** The Expressive FAB: an 8-lobed cookie. */
    val FabCookie = softCookie(8, 0.12f)

    val Cookie4 = cookie(4, 0.3f)      // clover
    /** A square of soft lobes, straight on (M3 "4-sided cookie"): has room for an icon where [Cookie4] has corners. */
    val Cushion: Radius = { t -> 1f - 0.17f * (1f + cos(4 * t)) / 2f }
    val Sunny = cookie(12, 0.11f)
    val Cookie6 = cookie(6, 0.18f)
    val Cookie9 = cookie(9, 0.12f)
    val Cookie12 = cookie(12, 0.08f)
    val Burst = cookie(10, 0.26f)      // soft burst
    val Flower = cookie(8, 0.22f)
    val Pentagon = polygon(5)
    val Hexagon = polygon(6)

    /** The shapes list items take in Expressive, one after another. */
    val Avatars: List<Radius> = listOf(Cookie9, Cookie4, Pentagon, Flower, Cookie12, Hexagon, Burst, Cookie6)

    /** The loading indicator's sequence (M3 Expressive loading indicator). */
    val Loading: List<Radius> = listOf(Burst, Cookie9, Pentagon, Cookie4, Flower, Hexagon, Cookie6)

    fun morph(a: Radius, b: Radius, t: Float): Radius = { x -> a(x) + (b(x) - a(x)) * t }
}

/** A [Shape] from a radius function, turned by [rotation] degrees. */
class PolarShape(private val radius: Radius, private val rotation: Float = 0f, private val samples: Int = 144) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        // Always round: in a box that isn't square the shape keeps its proportions (centred) instead of squashing
        val rr = minOf(cx, cy)
        val rot = (rotation * PI / 180.0).toFloat()
        val p = Path()
        for (i in 0 until samples) {
            val t = (2 * PI * i / samples).toFloat()
            val r = radius(t)
            val x = cx + rr * r * cos(t + rot)
            val y = cy + rr * r * sin(t + rot)
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        return Outline.Generic(p)
    }
}

/**
 * A tonal container in an expressive shape for a list item's icon. Pressed it morphs toward a circle and turns a little,
 * then springs back (M3 Expressive shape morph).
 */
@Composable
fun ShapeAvatar(shape: Radius, color: Color, pressed: Boolean, modifier: Modifier = Modifier, size: Dp = 40.dp, content: @Composable () -> Unit) {
    val k = remember { Animatable(0f) }
    LaunchedEffect(pressed) { k.animateTo(if (pressed) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 800f)) }
    val t = k.value
    Box(
        modifier.size(size).clip(PolarShape(UiShapes.morph(shape, UiShapes.Circle, t.coerceIn(0f, 1f)), rotation = 30f * t)).background(color),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * The M3 Expressive loading indicator: a shape that keeps morphing into the next one while it turns
 * (38 dp active indicator; optionally in a 48 dp round container).
 */
@Composable
fun ExpressiveLoadingIndicator(modifier: Modifier = Modifier, size: Dp = 38.dp, color: Color = MaterialTheme.colorScheme.primary, container: Color? = null) {
    var step by remember { mutableIntStateOf(0) }
    val morph = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            morph.snapTo(0f)
            morph.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 200f))
            step++
        }
    }
    val spin = rememberInfiniteTransition(label = "spin")
    val rot by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(4666, easing = LinearEasing), RepeatMode.Restart), label = "rot")
    val list = UiShapes.Loading
    val a = list[step % list.size]
    val b = list[(step + 1) % list.size]
    val shape = PolarShape(UiShapes.morph(a, b, morph.value.coerceIn(0f, 1.1f)), rotation = rot + 90f * (step + morph.value))
    val inner: @Composable () -> Unit = { Box(Modifier.size(size).clip(shape).background(color)) }
    if (container != null) {
        Box(modifier.size(size * 48f / 38f).clip(androidx.compose.foundation.shape.CircleShape).background(container), contentAlignment = Alignment.Center) { inner() }
    } else Box(modifier, contentAlignment = Alignment.Center) { inner() }
}

/** Spins and morphs gently forever — for a hero mark (empty states). */
@Composable
fun BreathingShape(shape: Radius, color: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit = {}) {
    val spin = rememberInfiniteTransition(label = "breath")
    val rot by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(20000, easing = LinearEasing)), label = "r")
    val k by spin.animateFloat(0f, 1f, infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "k")
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().graphicsLayer { rotationZ = rot }.clip(PolarShape(UiShapes.morph(shape, UiShapes.Circle, 0.35f * k))).background(color))
        content()
    }
}

@Suppress("unused")
private fun Float.near(o: Float) = abs(this - o) < 1e-4f

/**
 * "Working on it": the M3 Expressive loading indicator (a morphing shape) in Expressive, the M3 circular
 * progress indicator otherwise.
 */
@Composable
fun Busy(modifier: Modifier = Modifier, size: Dp = 20.dp) {
    // Material 3: the circular indicator. Expressive: its wavy form — the arc ripples as it turns (the M3 Expressive
    // circular wavy indicator); small sizes keep the plain arc, as the spec flattens the wave below 24 dp
    if (!app.maket.ui.theme.isExpressive || size < 24.dp) {
        androidx.compose.material3.CircularProgressIndicator(modifier.size(size), strokeWidth = if (size <= 18.dp) 1.5.dp else if (size <= 22.dp) 2.dp else 2.5.dp)
        return
    }
    val colors = MaterialTheme.colorScheme
    val t = rememberInfiniteTransition(label = "wavy")
    val turn by t.animateFloat(0f, 360f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "turn")
    val sweep by t.animateFloat(60f, 280f, infiniteRepeatable(tween(1000, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "sweep")
    val phase by t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(900, easing = LinearEasing)), label = "ph")
    androidx.compose.foundation.Canvas(modifier.size(size)) {
        val stroke = this.size.minDimension * 0.09f
        val amp = this.size.minDimension * 0.035f
        val r = this.size.minDimension / 2f - stroke - amp
        val c = this.center
        // Track: the full ring, faint
        drawCircle(colors.secondaryContainer, r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
        val path = Path()
        val start = (turn - 90f) * PI.toFloat() / 180f
        val steps = 90
        for (k in 0..steps) {
            val a = start + (sweep * PI.toFloat() / 180f) * k / steps
            val rr = r + amp * sin(a * 9f + phase)
            val x = c.x + rr * cos(a); val y = c.y + rr * sin(a)
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, colors.primary, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
    }
}

/**
 * The M3 Expressive icon container for list rows and tiles: a circle in a tonal colour that squares off a little
 * while pressed (shape change on interaction, fast spatial spring), then springs back round.
 */
@Composable
fun MorphAvatar(color: Color, pressed: Boolean, modifier: Modifier = Modifier, size: Dp = 40.dp, content: @Composable () -> Unit) {
    val k = remember { Animatable(0f) }
    LaunchedEffect(pressed) { k.animateTo(if (pressed) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 800f)) }
    val pct = (50f - 22f * k.value).coerceIn(20f, 50f)
    Box(
        modifier.size(size).clip(androidx.compose.foundation.shape.RoundedCornerShape(pct.toInt())).background(color),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * Determinate progress. Expressive: the M3 Expressive wavy linear indicator — the done part is a wave that keeps
 * travelling, a gap, then the flat track with its stop dot. Material 3: the standard linear indicator.
 */
@Composable
fun ProgressBar(progress: Float, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    if (!app.maket.ui.theme.isExpressive) {
        androidx.compose.material3.LinearProgressIndicator(progress = { progress }, modifier = modifier.height(4.dp))
        return
    }
    val wave = rememberInfiniteTransition(label = "wave")
    val phase by wave.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "phase")
    val p by androidx.compose.animation.core.animateFloatAsState(progress.coerceIn(0f, 1f), app.maket.ui.Motion.smooth(), label = "p")
    androidx.compose.foundation.Canvas(modifier.height(10.dp)) {
        val stroke = 4.dp.toPx()
        val amp = 3.dp.toPx()
        val wl = 40.dp.toPx()
        val gap = 4.dp.toPx()
        val cy = size.height / 2f
        val end = size.width * p
        // The done part: a wave, flattening out at the very start and end so it meets the track cleanly
        if (end > stroke) {
            val path = Path()
            var x = stroke / 2f
            path.moveTo(x, cy)
            while (x <= end - stroke / 2f) {
                val y = cy + amp * sin(x / wl * 2f * PI.toFloat() - phase)
                path.lineTo(x, y)
                x += 2f
            }
            drawPath(path, colors.primary, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
        // The rest of the track, and the stop indicator at its end
        val ts = (end + gap + stroke).coerceAtMost(size.width)
        if (ts < size.width - stroke / 2f) drawLine(colors.secondaryContainer, androidx.compose.ui.geometry.Offset(ts, cy), androidx.compose.ui.geometry.Offset(size.width - stroke / 2f, cy), stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawCircle(colors.primary, stroke / 2f, androidx.compose.ui.geometry.Offset(size.width - stroke / 2f, cy))
    }
}


/**
 * Skeleton loading: a soft highlight sweeps across the placeholder (surface container tones, 1.2 s, linear),
 * the way Material placeholders shimmer while their content loads.
 */
fun Modifier.shimmer(active: Boolean = true): Modifier = if (!active) this else this.composed(factory = {
    val c = MaterialTheme.colorScheme
    val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(-1f, 2f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "sx")
    drawWithContent {
        drawContent()
        val w = size.width
        drawRect(
            androidx.compose.ui.graphics.Brush.linearGradient(
                listOf(Color.Transparent, c.surface.copy(alpha = 0.55f), Color.Transparent),
                start = androidx.compose.ui.geometry.Offset(w * x - w * 0.5f, 0f),
                end = androidx.compose.ui.geometry.Offset(w * x, size.height),
            ),
        )
    }
})

/** Lets files call [shimmer] without an extra import. */
object ShimmerScope { fun Modifier.shimmerHere(): Modifier = this.shimmer() }
