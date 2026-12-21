// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * The noderaft mark as a solid 3D object: every tile is extruded, lit and drawn back to front.
 * Drag to turn it, flick to spin it, tap to make it twirl; it settles back with a gentle sway,
 * among twinkling sparkles.
 */

private class V3(val x: Float, val y: Float, val z: Float)

private const val DEPTH = 56f

/** One tile of the mark, centred on the origin. */
private fun piecePath(p: Piece) = Path().apply {
    addRoundRect(
        androidx.compose.ui.geometry.RoundRect(
            androidx.compose.ui.geometry.Rect(p.l - MW / 2f, p.t - MH / 2f, p.l + p.w - MW / 2f, p.t + p.h - MH / 2f),
            androidx.compose.ui.geometry.CornerRadius(p.tl), androidx.compose.ui.geometry.CornerRadius(p.tr),
            androidx.compose.ui.geometry.CornerRadius(p.br), androidx.compose.ui.geometry.CornerRadius(p.bl),
        ),
    )
}

/** The whole mark's silhouette (all tiles merged): one solid to extrude, so tiles never fight each other. */
private val SILHOUETTE: Path by lazy {
    var u = Path()
    PIECES.forEach { p -> u = Path().apply { op(u, piecePath(p), androidx.compose.ui.graphics.PathOperation.Union) } }
    u
}

/** The silhouette as closed polygons (curves flattened), for the extruded walls. */
private val CONTOURS: List<List<Offset>> by lazy {
    val out = ArrayList<List<Offset>>()
    var cur = ArrayList<Offset>()
    val it = SILHOUETTE.iterator(androidx.compose.ui.graphics.PathIterator.ConicEvaluation.AsQuadratics, 0.2f)
    fun flush() { if (cur.size > 2) out += cur; cur = ArrayList() }
    while (it.hasNext()) {
        val seg = it.next()
        val q = seg.points
        when (seg.type) {
            androidx.compose.ui.graphics.PathSegment.Type.Move -> { flush(); cur += Offset(q[0], q[1]) }
            androidx.compose.ui.graphics.PathSegment.Type.Line -> cur += Offset(q[2], q[3])
            androidx.compose.ui.graphics.PathSegment.Type.Quadratic -> for (k in 1..6) {
                val t = k / 6f; val u = 1 - t
                cur += Offset(u * u * q[0] + 2 * u * t * q[2] + t * t * q[4], u * u * q[1] + 2 * u * t * q[3] + t * t * q[5])
            }
            androidx.compose.ui.graphics.PathSegment.Type.Cubic -> for (k in 1..8) {
                val t = k / 8f; val u = 1 - t
                cur += Offset(
                    u * u * u * q[0] + 3 * u * u * t * q[2] + 3 * u * t * t * q[4] + t * t * t * q[6],
                    u * u * u * q[1] + 3 * u * u * t * q[3] + 3 * u * t * t * q[5] + t * t * t * q[7],
                )
            }
            androidx.compose.ui.graphics.PathSegment.Type.Close -> flush()
            else -> {}
        }
    }
    flush()
    out
}

private class Spark(var x: Float, var y: Float, var vy: Float, val size: Float, val phase: Float, val color: Color)

/**
 * Interactive 3D logo, Telegram-style: it follows the finger with weight, and a heavy spring always brings it
 * back to face you; a flick can spin it all the way round first.
 */
@Composable
fun MaketLogo3D(height: Dp = 220.dp, modifier: Modifier = Modifier) {
    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0f) }
    var vYaw by remember { mutableFloatStateOf(0f) }
    var vPitch by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableFloatStateOf(0f) }
    // Pressing (not dragging): the logo tips away on the side you press, like a real object
    var pressing by remember { mutableFloatStateOf(0f) }
    var pressYaw by remember { mutableFloatStateOf(0f) }
    var pressPitch by remember { mutableFloatStateOf(0f) }
    var squash by remember { mutableFloatStateOf(1f) }
    var time by remember { mutableFloatStateOf(0f) }
    var frame by remember { mutableLongStateOf(0L) }
    val light = androidx.compose.material3.MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val sparks = remember {
        val palette = listOf(Color(0xFFD0BCFF), Color(0xFFB69DF8), Color(0xFFEADDFF))
        List(22) { Spark(Random.nextFloat(), Random.nextFloat(), -0.0005f - Random.nextFloat() * 0.0005f, 2f + Random.nextFloat() * 4f, Random.nextFloat() * 6.28f, palette.random()) }
    }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 1f / 60f else ((now - last) / 1e9f).coerceIn(0.001f, 0.04f)
                last = now
                time += dt
                // Press: a quick, firm spring toward the pressed tilt and a slight squash
                squash += ((if (pressing > 0f) 0.955f else 1f) - squash) * (1f - 0.0001f.pow(dt))
                if (held != 0f && pressing > 0f) {
                    vYaw += ((pressYaw - yaw) * 160f - vYaw * 22f) * dt
                    vPitch += ((pressPitch - pitch) * 160f - vPitch * 22f) * dt
                    yaw += vYaw * dt
                    pitch += vPitch * dt
                }
                if (held == 0f) {
                    // Heavy spring home (yaw may come home a whole turn later), slightly underdamped
                    val home = (yaw / 360f).roundToInt() * 360f
                    val k = 38f
                    val c = 7.5f
                    var steps = 4
                    val h = dt / steps
                    while (steps-- > 0) {
                        vYaw += (-(yaw - home) * k - vYaw * c) * h
                        vPitch += (-pitch * k - vPitch * c) * h
                        yaw += vYaw * h
                        pitch += vPitch * h
                    }
                }
                sparks.forEach { s -> s.y += s.vy * dt * 60f; if (s.y < -0.05f) { s.y = 1.05f; s.x = Random.nextFloat() } }
                frame++
            }
        }
    }
    Canvas(
        modifier.fillMaxWidth().height(height).pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                var moved = false
                var lastT = down.uptimeMillis
                var startYaw = yaw
                var startPitch = pitch
                var anchor = down.position
                held = 1f
                // Tip away from the finger: press the right side → it goes back on the right
                val nx = ((down.position.x - size.width / 2f) / (size.height * 0.4f)).coerceIn(-1f, 1f)
                val ny = ((down.position.y - size.height / 2f) / (size.height * 0.4f)).coerceIn(-1f, 1f)
                pressYaw = (yaw / 360f).roundToInt() * 360f - nx * 16f
                pressPitch = ny * 14f
                pressing = 1f
                Haptics.play(Haptic.TICK)
                while (true) {
                    val ev = awaitPointerEvent()
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) break
                    if (!moved && (c.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                        moved = true
                        pressing = 0f
                        // Start the turn from where the press left it, without a jump
                        startYaw = yaw; startPitch = pitch; anchor = c.position
                    }
                    if (moved) {
                        val total = c.position - anchor
                        // Sideways turns easily and far (Telegram-like); up/down is stiffer
                        val nyaw = startYaw - 200f * kotlin.math.tanh(total.x / (size.width * 0.45f))
                        val np = (startPitch + 60f * kotlin.math.tanh(total.y / size.height)).coerceIn(-60f, 60f)
                        val dt = ((c.uptimeMillis - lastT).coerceAtLeast(1L)) / 1000f
                        vYaw = vYaw * 0.5f + ((nyaw - yaw) / dt) * 0.5f
                        vPitch = vPitch * 0.5f + ((np - pitch) / dt) * 0.5f
                        yaw = nyaw; pitch = np
                        c.consume()
                    }
                    lastT = c.uptimeMillis
                }
                pressing = 0f
                held = 0f
                if (moved) {
                    vYaw = vYaw.coerceIn(-2200f, 2200f)
                    vPitch = vPitch.coerceIn(-400f, 400f)
                }
            }
        },
    ) {
        frame
        drawSparks(sparks, time)
        drawMark3D(yaw, pitch, squash, light)
    }
}

private fun DrawScope.drawSparks(sparks: List<Spark>, time: Float) {
    for (s in sparks) {
        val tw = 0.3f + 0.7f * (0.5f + 0.5f * sin(time * 2f + s.phase))
        val c = Offset(s.x * size.width, s.y * size.height)
        val r = s.size * density * 0.5f * (0.6f + 0.4f * tw)
        val p = Path().apply {
            moveTo(c.x, c.y - r * 2f)
            quadraticTo(c.x, c.y, c.x + r * 2f, c.y)
            quadraticTo(c.x, c.y, c.x, c.y + r * 2f)
            quadraticTo(c.x, c.y, c.x - r * 2f, c.y)
            quadraticTo(c.x, c.y, c.x, c.y - r * 2f)
            close()
        }
        drawPath(p, s.color.copy(alpha = 0.6f * tw))
    }
}

private fun DrawScope.drawMark3D(yawDeg: Float, pitchDeg: Float, squash: Float = 1f, light: Boolean = false) {
    val yw = yawDeg * PI.toFloat() / 180f
    val pt = pitchDeg * PI.toFloat() / 180f
    val cy = cos(yw); val sy = sin(yw)
    val cp = cos(pt); val sp = sin(pt)
    // Orthographic: each flat plane maps affinely, so the caps are the exact flat logo
    fun rot(x: Float, y: Float, z: Float): V3 {
        val x1 = x * cy + z * sy
        val z1 = -x * sy + z * cy
        return V3(x1, y * cp - z1 * sp, y * sp + z1 * cp)
    }
    val scale = size.height * 0.7f / MH * squash
    val cx0 = size.width / 2f
    val cy0 = size.height / 2f
    fun scr(v: V3) = Offset(cx0 + v.x * scale, cy0 + v.y * scale)
    fun planeMatrix(z: Float): androidx.compose.ui.graphics.Matrix {
        val o = rot(0f, 0f, z); val ax = rot(1f, 0f, z); val ay = rot(0f, 1f, z)
        val m = androidx.compose.ui.graphics.Matrix()
        m.values[0] = (ax.x - o.x) * scale; m.values[1] = (ax.y - o.y) * scale
        m.values[4] = (ay.x - o.x) * scale; m.values[5] = (ay.y - o.y) * scale
        m.values[12] = cx0 + o.x * scale; m.values[13] = cy0 + o.y * scale
        return m
    }
    val lx = -0.4f; val ly = -0.55f; val lz = -0.73f
    val front = rot(0f, 0f, -1f)
    val frontVisible = front.z < 0f

    // Contact shadow on the floor: as wide as the object's footprint right now, softer and fainter as it
    // tilts up, drawn as stacked soft ellipses (a real penumbra rather than one flat oval)
    run {
        val footprint = (abs(cy) * MW + abs(sy) * DEPTH) * scale
        val lift = (sin(pt).coerceIn(-1f, 1f))
        val w = footprint * (0.55f + 0.1f * squash)
        val floorY = cy0 + MH * scale * 0.5f + size.height * 0.07f
        val shiftX = -sin(yw) * 10f * density
        for (k in 0 until 4) {
            val spread = 1f + k * 0.28f
            val a = (0.16f - k * 0.03f) * (1f - 0.45f * abs(lift)) * (if (squash < 1f) 1.25f else 1f)
            val rw = w * spread
            val rh = size.height * 0.035f * spread * (1f + 0.4f * lift.coerceAtLeast(0f))
            val c = Offset(cx0 + shiftX, floorY)
            // A round soft spot squashed flat: fades evenly to every edge
            drawContext.canvas.save()
            drawContext.canvas.translate(c.x, c.y)
            drawContext.canvas.scale(1f, rh / rw)
            drawCircle(
                androidx.compose.ui.graphics.Brush.radialGradient(
                    listOf(Color(0xFF1D1033).copy(alpha = a.coerceIn(0f, 0.3f)), Color.Transparent),
                    center = Offset.Zero, radius = rw,
                ),
                radius = rw, center = Offset.Zero,
            )
            drawContext.canvas.restore()
        }
    }

    // Walls of the merged silhouette, back to front. One even colour with smooth (per-vertex) shading,
    // so there are no seams between tiles or facets
    class Wall(val path: Path, val depth: Float, val c1: Color, val c2: Color, val s1: Offset, val s2: Offset, val front: Offset, val back: Offset)
    val walls = ArrayList<Wall>()
    val zf = -DEPTH / 2f; val zb = DEPTH / 2f
    val wallBase = if (light) Color(0xFFAE97EE) else Color(0xFF7C62C8)
    fun shadeOf(nx: Float, ny: Float): Color {
        val n = rot(nx, ny, 0f)
        val diffuse = max(0f, -(n.x * lx + n.y * ly + n.z * lz))
        val sh = (if (light) 0.62f else 0.45f) + 0.5f * diffuse
        return Color((wallBase.red * sh).coerceAtMost(1f), (wallBase.green * sh).coerceAtMost(1f), (wallBase.blue * sh).coerceAtMost(1f), 1f)
    }
    for (poly in CONTOURS) {
        var area = 0f
        for (i in poly.indices) { val a = poly[i]; val b = poly[(i + 1) % poly.size]; area += a.x * b.y - b.x * a.y }
        val sign = if (area > 0f) 1f else -1f
        // Edge normals, then vertex normals as their average
        val en = poly.indices.map { i ->
            val a = poly[i]; val b = poly[(i + 1) % poly.size]
            val ex = b.x - a.x; val ey = b.y - a.y
            val len = sqrt(ex * ex + ey * ey).coerceAtLeast(0.0001f)
            Offset(sign * ey / len, -sign * ex / len)
        }
        val vn = poly.indices.map { i ->
            val p = en[(i - 1 + poly.size) % poly.size] + en[i]
            val l = p.getDistance().coerceAtLeast(0.0001f)
            Offset(p.x / l, p.y / l)
        }
        for (i in poly.indices) {
            val j = (i + 1) % poly.size
            val a = poly[i]; val b = poly[j]
            if ((b - a).getDistance() < 0.01f) continue
            val n = rot(en[i].x, en[i].y, 0f)
            if (n.z > 0.3f) continue
            val p1 = rot(a.x, a.y, zf); val p2 = rot(b.x, b.y, zf); val p3 = rot(b.x, b.y, zb); val p4 = rot(a.x, a.y, zb)
            var s1 = scr(p1); var s2 = scr(p2); var s3 = scr(p3); var s4 = scr(p4)
            // Overlap neighbours by a hair so antialiasing leaves no hairline gaps
            val d = (s2 - s1).let { v -> val l = v.getDistance(); if (l > 0.001f) v / l else Offset.Zero } * 0.7f
            s1 -= d; s4 -= d; s2 += d; s3 += d
            val path = Path().apply { moveTo(s1.x, s1.y); lineTo(s2.x, s2.y); lineTo(s3.x, s3.y); lineTo(s4.x, s4.y); close() }
            walls += Wall(path, (p1.z + p2.z + p3.z + p4.z) / 4f, shadeOf(vn[i].x, vn[i].y), shadeOf(vn[j].x, vn[j].y), s1, s2, (s1 + s2) / 2f, (s3 + s4) / 2f)
        }
    }
    walls.sortByDescending { it.depth }
    for (w in walls) {
        val along = if ((w.s2 - w.s1).getDistance() > 0.5f)
            androidx.compose.ui.graphics.Brush.linearGradient(listOf(w.c1, w.c2), start = w.s1, end = w.s2)
        else androidx.compose.ui.graphics.SolidColor(w.c1)
        drawPath(w.path, along)
        // Slightly deeper toward the back edge
        if ((w.front - w.back).getDistance() > 0.5f) drawPath(
            w.path,
            androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Black.copy(alpha = if (light) 0.10f else 0.22f)), start = w.front, end = w.back),
        )
    }

    // The visible cap: the exact flat logo (back side darker), lit and with a moving gloss
    val capZ = if (frontVisible) zf else zb
    val nz = if (frontVisible) front else rot(0f, 0f, 1f)
    val diffuse = max(0f, -(nz.x * lx + nz.y * ly + nz.z * lz))
    drawContext.canvas.save()
    drawContext.canvas.concat(planeMatrix(capZ))
    for (p in PIECES) {
        val c = Color(p.color)
        drawPath(piecePath(p), when {
            !frontVisible -> lerp(c, Color(0xFF1D1033), if (light) 0.25f else 0.45f)
            light -> lerp(c, Color.White, 0.18f)
            else -> c
        })
    }
    // Light: darker when turned away, a soft sheen sliding across as it turns
    drawPath(SILHOUETTE, Color.Black.copy(alpha = ((if (light) 0.14f else 0.28f) * (1f - diffuse)).coerceIn(0f, 0.3f)))
    // Gloss band and hot spot follow the turn smoothly (sin, never a wrap-around jump)
    val gx = -sin(yw) * MW * 0.75f
    drawPath(
        SILHOUETTE,
        androidx.compose.ui.graphics.Brush.linearGradient(
            0f to Color.White.copy(alpha = 0f), 0.5f to Color.White.copy(alpha = 0.18f), 1f to Color.White.copy(alpha = 0f),
            start = Offset(gx - 110f, -MH / 2f), end = Offset(gx + 110f, MH / 2f),
        ),
    )
    val hot = Offset(-90f - sin(yw) * MW * 0.35f, -110f + sin(pt) * MH * 0.3f)
    drawPath(
        SILHOUETTE,
        androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0f)), center = hot, radius = 170f),
    )
    drawPath(
        SILHOUETTE,
        androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.White.copy(alpha = 0.08f), 1f to Color.Black.copy(alpha = 0.10f), startY = -MH / 2f, endY = MH / 2f),
    )
    drawContext.canvas.restore()
}
