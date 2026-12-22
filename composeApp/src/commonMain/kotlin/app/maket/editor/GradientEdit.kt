// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.geometry.Offset
import app.maket.model.FillType
import app.maket.model.Node
import app.maket.model.Pt
import app.maket.model.center
import app.maket.model.rotatePoint

/** A gradient being edited on the canvas: a fill, or a stroke's paint (while its section is open). */
data class GradientTarget(val node: Node, val stroke: Boolean, val index: Int) {
    val paint: app.maket.model.Fill get() = if (stroke) node.strokes[index].paint!! else node.fills[index]
    fun with(f: app.maket.model.Fill): Node =
        if (stroke) node.copy(strokes = node.strokes.mapIndexed { j, s -> if (j == index) s.copy(paint = f) else s })
        else node.copy(fills = node.fills.mapIndexed { j, ff -> if (j == index) f else ff })
}

private fun FillType.isGradient() = this != FillType.SOLID && this != FillType.IMAGE

/** Every gradient of the selected layer that can be placed on the canvas now (fills, or strokes in their section). */
fun EditorState.gradientTargets(): List<GradientTarget> {
    if (!dockOpen || editingPathId != null || prototypeMode) return emptyList()
    val n = selectedNodes.singleOrNull() ?: return emptyList()
    return when (dockSection) {
        Section.FILL -> n.fills.indices.filter { n.fills[it].visible && n.fills[it].type.isGradient() }.map { GradientTarget(n, false, it) }
        // Stroke gradients get the same two handles, so their direction can be set on the canvas too
        Section.STROKE -> n.strokes.indices.filter { i -> n.strokes[i].visible && n.strokes[i].paint?.type?.isGradient() == true }.map { GradientTarget(n, true, it) }
        else -> emptyList()
    }
}

/** The gradient whose handles are out: the one last touched in the panel or on the canvas, else the topmost. */
fun EditorState.gradientTarget(): GradientTarget? {
    val all = gradientTargets()
    return all.firstOrNull { it.index == gradientIndex } ?: all.lastOrNull()
}

/** Gradient handle positions on screen (start/centre, end/edge). */
fun EditorState.gradientHandlesOnScreen(t: GradientTarget? = gradientTarget()): List<Offset>? {
    if (t == null) return null
    val n = t.node
    val (a, b) = t.paint.handles(n)
    val c = n.center()
    val pts = if (t.paint.type == FillType.STAR) listOf(a, b) + starHandles(t.paint, a, b) else listOf(a, b)
    return pts.map { toScreen(rotatePoint(it, c, n.rotation)) }
}

/** A star gradient's two extra handles: the notch between two rays (their depth) and the next ray's tip (how many). */
private fun starHandles(f: app.maket.model.Fill, c: Offset, e: Offset): List<Offset> {
    val r = (e - c).getDistance()
    val rot = kotlin.math.atan2(e.y - c.y, e.x - c.x)
    val step = kotlin.math.PI.toFloat() / f.points.coerceIn(3, 24)
    fun at(a: Float, d: Float) = c + Offset(kotlin.math.cos(a) * d, kotlin.math.sin(a) * d)
    return listOf(at(rot + step, r * f.inner.coerceIn(0.05f, 1f)), at(rot + step * 2f, r))
}

fun EditorState.gradientHandleAt(screen: Offset): Int? {
    val active = gradientTarget() ?: return null
    handleOf(active, screen)?.let { return it }
    // Another gradient of the same layer: touching its handle makes it the one being edited
    for (t in gradientTargets().asReversed()) if (t.index != active.index) handleOf(t, screen)?.let { gradientIndex = t.index; return it }
    return null
}

private fun EditorState.handleOf(t: GradientTarget, screen: Offset): Int? {
    val hs = gradientHandlesOnScreen(t) ?: return null
    val r = 22f * density
    // The first two (centre and edge) win when handles sit on each other
    return hs.indices.minByOrNull { (hs[it] - screen).getDistance() + if (it > 1) 2f * density else 0f }?.takeIf { (hs[it] - screen).getDistance() < r }
}

fun EditorState.moveGradientHandle(which: Int, world: Offset) {
    val t = gradientTarget() ?: return
    val n = t.node
    val f = t.paint
    val (a, b) = f.handles(n)
    var l = rotatePoint(world, n.center(), -n.rotation)
    if (which >= 2) {
        val r = (b - a).getDistance().coerceAtLeast(1f)
        val nf = if (which == 2) f.copy(inner = ((l - a).getDistance() / r).coerceIn(0.05f, 1f)) else {
            // The angle from the first ray to the next one says how many fit in a turn
            val full = 2f * kotlin.math.PI.toFloat()
            val ang = ((kotlin.math.atan2(l.y - a.y, l.x - a.x) - kotlin.math.atan2(b.y - a.y, b.x - a.x)) % full + full) % full
            f.copy(points = if (ang > kotlin.math.PI.toFloat() * 1.5f) 24 else (full / ang.coerceAtLeast(0.05f)).let { kotlin.math.round(it).toInt() }.coerceIn(3, 24))
        }
        if (nf.points != f.points) app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK)
        if (nf != f) setNodes(nodes.map { if (it.id == n.id) t.with(nf) else it })
        return
    }
    fun norm(p: Offset) = Pt(if (n.w > 0f) (p.x - n.x) / n.w else 0f, if (n.h > 0f) (p.y - n.y) / n.h else 0f)
    var snapped = false
    if (settings.smartGuides) {
        // Magnet: edges, centre lines and corners of the layer…
        val th = 10f * density / scale
        val xs = listOf(n.x, n.x + n.w / 2f, n.x + n.w)
        val ys = listOf(n.y, n.y + n.h / 2f, n.y + n.h)
        xs.minByOrNull { kotlin.math.abs(it - l.x) }?.let { if (kotlin.math.abs(it - l.x) < th) { l = Offset(it, l.y); snapped = true } }
        ys.minByOrNull { kotlin.math.abs(it - l.y) }?.let { if (kotlin.math.abs(it - l.y) < th) { l = Offset(l.x, it); snapped = true } }
        // …and 45° steps around the other handle
        if (!snapped) {
            val other = if (which == 0) b else a
            val d = l - other
            val len = d.getDistance()
            if (len > th) {
                val ang = kotlin.math.atan2(d.y, d.x) * 180f / kotlin.math.PI.toFloat()
                val step = kotlin.math.round(ang / 45f) * 45f
                if (kotlin.math.abs(ang - step) < 4f) {
                    val rad = step * kotlin.math.PI.toFloat() / 180f
                    l = other + Offset(kotlin.math.cos(rad) * len, kotlin.math.sin(rad) * len)
                    snapped = true
                }
            }
        }
    }
    if (snapped != gradientSnapped) {
        gradientSnapped = snapped
        if (snapped) app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK)
    }
    val from = if (which == 0) norm(l) else norm(a)
    val to = if (which == 1) norm(l) else norm(b)
    val nf = f.copy(from = from, to = to).let {
        // The panel's Turn slider follows the handle
        if (it.type == FillType.STAR) it.copy(angle = ((kotlin.math.atan2(to.y - from.y, to.x - from.x) * 180f / kotlin.math.PI.toFloat()) + 360f) % 360f) else it
    }
    setNodes(nodes.map { if (it.id == n.id) t.with(nf) else it })
}

private var gradientSnapped = false
