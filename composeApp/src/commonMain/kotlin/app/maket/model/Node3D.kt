// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.model

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * One maths for the live 3D of a layer, shared by drawing, hit testing and the selection outline, so what you see
 * is exactly what you tap and what gets the handles.
 */
fun Node.has3d(): Boolean = tiltX != 0f || tiltY != 0f || depth > 0f || pose?.scales == true

/** Only larger or smaller than designed, by its timeline: flat all the same. */
fun Node.onlyScaled(): Boolean = tiltX == 0f && tiltY == 0f && depth <= 0f && pose?.scales == true

/** The point a layer is turned and grown around: its middle, unless its timeline says otherwise. */
fun Node.pivot(): Offset = pose?.takeIf { it.px != 0.5f || it.py != 0.5f }?.let { rotatePoint(Offset(x + w * it.px, y + h * it.py), center(), rotation) } ?: center()

/** The 3D view of a layer pushed back by [z], as a column-major 4 × 4 (move to centre · perspective · tilt X · tilt Y · back). */
fun Node.matrix3dValues(z: Float): FloatArray {
    val c = pivot(); val ps = pose
    fun mul(a: FloatArray, b: FloatArray): FloatArray {
        val r = FloatArray(16)
        for (col in 0 until 4) for (row in 0 until 4) {
            var v = 0f
            for (k in 0 until 4) v += a[k * 4 + row] * b[col * 4 + k]
            r[col * 4 + row] = v
        }
        return r
    }
    fun id() = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)
    fun tr(x: Float, y: Float, zz: Float) = id().also { it[12] = x; it[13] = y; it[14] = zz }
    val ax = tiltX * PI.toFloat() / 180f
    val ay = tiltY * PI.toFloat() / 180f
    val rx = id().also { it[5] = cos(ax); it[6] = sin(ax); it[9] = -sin(ax); it[10] = cos(ax) }
    val ry = id().also { it[0] = cos(ay); it[2] = -sin(ay); it[8] = sin(ay); it[10] = cos(ay) }
    val p = id().also { if (camera > 0f) it[11] = -1f / camera }
    var m = tr(c.x, c.y, 0f)
    m = mul(m, p)
    m = mul(m, rx)
    m = mul(m, ry)
    // (grown along its own sides, however it lies)
    if (ps?.scales == true) m = mul(m, id().also {
        val a = rotation * PI.toFloat() / 180f; val k = cos(a); val s = sin(a)
        it[0] = k * k * ps.sx + s * s * ps.sy; it[5] = s * s * ps.sx + k * k * ps.sy; it[1] = k * s * (ps.sx - ps.sy); it[4] = it[1]
    })
    m = mul(m, tr(-c.x, -c.y, z))
    return m
}

/** The plane z of the layer as a 3 × 3 homography (row-major). */
internal fun Node.plane(z: Float): FloatArray {
    val m = matrix3dValues(z)
    // (x, y, 0, 1) → the plane's z is already inside the matrix's translation
    return floatArrayOf(
        m[0], m[4], m[12],
        m[1], m[5], m[13],
        m[3], m[7], m[15],
    )
}

/** Where the flat point [p] of the layer shows on screen (world units) at depth [z]. */
fun Node.project3d(p: Offset, z: Float = 0f): Offset {
    if (!has3d()) return p
    val h = plane(z)
    val w = h[6] * p.x + h[7] * p.y + h[8]
    if (abs(w) < 1e-6f) return p
    return Offset((h[0] * p.x + h[1] * p.y + h[2]) / w, (h[3] * p.x + h[4] * p.y + h[5]) / w)
}

/** The flat point of the layer that shows at [p] on its plane at depth [z]; null when the plane is seen edge-on. */
fun Node.unproject3d(p: Offset, z: Float = 0f): Offset? {
    if (!has3d()) return p
    val h = plane(z)
    val a = h[0]; val b = h[1]; val c = h[2]
    val d = h[3]; val e = h[4]; val f = h[5]
    val g = h[6]; val hh = h[7]; val i = h[8]
    val det = a * (e * i - f * hh) - b * (d * i - f * g) + c * (d * hh - e * g)
    if (abs(det) < 1e-9f) return null
    val inv = floatArrayOf(
        (e * i - f * hh), -(b * i - c * hh), (b * f - c * e),
        -(d * i - f * g), (a * i - c * g), -(a * f - c * d),
        (d * hh - e * g), -(a * hh - b * g), (a * e - b * d),
    )
    val w = inv[6] * p.x + inv[7] * p.y + inv[8]
    if (abs(w) < 1e-9f) return null
    val x = (inv[0] * p.x + inv[1] * p.y + inv[2]) / w
    val y = (inv[3] * p.x + inv[4] * p.y + inv[5]) / w
    // Behind the camera: the plane's back side through the eye, not a real hit
    val back = h[6] * x + h[7] * y + h[8]
    if (back <= 0f) return null
    return Offset(x, y)
}

/** Depths at which the layer's slab is tested: the face, a few slices through its thickness, the back. */
fun Node.depthSlices(): List<Float> {
    if (depth <= 0f) return listOf(0f)
    val n = (depth / 6f).toInt().coerceIn(2, 12)
    return (0..n).map { -depth * it / n }
}

/** Where the flat point [p] of [node] shows on screen: its own 3D, then every 3D layer around it. */
fun Map<String, Node>.toView(node: Node, p: Offset, z: Float = 0f, self: Boolean = true): Offset {
    var q = if (self) node.project3d(p, z) else p
    for (a in ancestors(node)) if (a.has3d()) q = a.project3d(q)
    return q
}

/** The point inside [node]'s parents' flat space that shows at [p] (undoes the 3D of the layers around it). */
fun Map<String, Node>.fromViewAbove(node: Node, p: Offset): Offset? {
    var q = p
    for (a in ancestors(node).asReversed()) if (a.has3d()) q = a.unproject3d(q) ?: return null
    return q
}

/** What the layer looks like on screen: its face's corners (and the back's, when it has thickness). */
fun Map<String, Node>.viewOutline(node: Node): Pair<List<Offset>, List<Offset>?> {
    val c = node.corners()
    val front = c.map { toView(node, it) }
    val back = if (node.depth > 0f && node.has3d()) c.map { toView(node, it, -node.depth) } else null
    return front to back
}

/** True when [node] or a layer around it is turned in 3D. */
fun Map<String, Node>.in3d(node: Node): Boolean = node.has3d() || ancestors(node).any { it.has3d() }

/** The screen box of what the layer shows (3D included). */
fun Map<String, Node>.viewBounds(node: Node): Rect {
    val (f, b) = viewOutline(node)
    val pts = f + (b ?: emptyList())
    return Rect(pts.minOf { it.x }, pts.minOf { it.y }, pts.maxOf { it.x }, pts.maxOf { it.y })
}
