// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.maket.model.ClipPhase
import app.maket.model.MotionClip
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Timeline
import app.maket.model.Track
import app.maket.model.ownsTime
import app.maket.motion.Looks
import app.maket.motion.MProps
import app.maket.motion.SAME
import app.maket.motion.keyAt
import app.maket.motion.tracks
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.components.Tip
import app.maket.ui.components.verticalScroll
import app.maket.ui.tr
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

// The timeline itself: a ruler with the playhead, and under it a row for every layer that does something (its ready-made animations
// as bars), and one for every property that has keys.

/** "1,25 с" or "75 к". */
internal fun Timeline.say(t: Float, unit: Boolean = true): String =
    if (inFrames) (t * fps / 1000f).roundToInt().toString() + (if (unit) tr(" f", " к") else "")
    else seconds(t) + (if (unit) tr(" s", " с") else "")

internal fun seconds(t: Float): String {
    val v = (t / 10f).roundToInt(); val a = v / 100; val b = v % 100
    val s = if (b == 0) "$a" else if (b % 10 == 0) "$a.${b / 10}" else "$a.${b.toString().padStart(2, '0')}"
    return if (tr("en", "ru") == "ru") s.replace('.', ',') else s
}

/** What a property is called. */
internal fun propTitle(id: String, n: Node? = null): String {
    val i = (id.substringAfter('/', "0").toIntOrNull() ?: 0) + 1
    fun some(a: String, b: String, count: Int) = if (count > 1) tr("$a $i", "$b $i") else tr(a, b)
    return when (id.substringBefore('/')) {
        MProps.MOVE -> tr("Position", "Положение"); MProps.X -> "X"; MProps.Y -> "Y"
        MProps.SCALE -> tr("Scale", "Масштаб"); MProps.ROTATE -> tr("Rotation", "Поворот"); MProps.TILT -> tr("3D turn", "Поворот 3D")
        MProps.OPACITY -> tr("Opacity", "Прозрачность"); "visible" -> tr("Visible", "Видимость"); MProps.SIZE -> tr("Size", "Размер")
        MProps.RADIUS -> tr("Corners", "Скругление"); MProps.TRIM -> tr("Line length", "Длина линии"); "arc" -> tr("Arc", "Дуга"); "star" -> tr("Rays", "Лучи")
        "font" -> tr("Font", "Шрифт"); "text" -> tr("Text", "Текст"); "layout" -> tr("Spacing", "Отступы"); "shape" -> tr("Shape", "Форма")
        "photo" -> tr("Photo", "Фото"); "crop" -> tr("Crop", "Кадр"); "solid" -> tr("Volume", "Объём")
        "fill" -> if (n?.type == NodeType.TEXT) tr("Color", "Цвет") else some("Fill", "Заливка", n?.fills?.size ?: 1)
        "stroke" -> some("Stroke", "Обводка", n?.strokes?.size ?: 1)
        "effect" -> n?.effects?.getOrNull(i - 1)?.type?.shortTitle() ?: some("Effect", "Эффект", 2)
        else -> id
    }
}

/** Where moments are on the screen. */
internal class Axis(val left: Float, val k: Float, val pad: Float) {
    fun x(t: Float) = pad + (t - left) * k
    fun t(x: Float) = left + (x - pad) / k
}

/** A row of the timeline: a layer, or one of its properties. */
internal class TimeRow(val node: Node, val track: Track?, val open: Boolean, val many: Boolean)

private sealed interface Hit {
    class AtKey(val refs: Set<KeyRef>, val t: Float) : Hit
    class AtClip(val ref: ClipRef, val clip: MotionClip, /** -1 its beginning, 1 its end, 0 the whole. */ val edge: Int) : Hit
    class Between(val ref: KeyRef) : Hit
    class AtSpan(val node: Node, val edge: Int) : Hit
    class Nothing(val node: Node?) : Hit
}

internal fun MotionDesk.timeRows(): List<TimeRow> {
    val out = ArrayList<TimeRow>()
    for (n in rows()) {
        val tr = n.tracks
        val wide = n.id in open && tr.isNotEmpty()
        out += TimeRow(n, null, wide, tr.isNotEmpty())
        if (wide) for (t in tr.sortedBy { t -> MProps.idsFor(n, n.parentId == null).indexOf(t.prop).let { if (it < 0) 99 else it } }) out += TimeRow(n, t, false, false)
    }
    return out
}

/** The sizes of the timeline: larger under a finger. */
private class Sizes(val gutter: Dp, val ruler: Dp, val layer: Dp, val prop: Dp, val key: Dp, val reach: Dp)

@Composable
fun MotionTimeline(state: EditorState, compact: Boolean, modifier: Modifier = Modifier, ruler: Boolean = true, body: Boolean = true, names: Dp = 208.dp) {
    val desk = state.motion
    val colors = MaterialTheme.colorScheme
    val e = app.maket.ui.theme.isExpressive
    val density = LocalDensity.current
    // (rows are whole pixels high: names and bars stay side by side however many there are)
    fun whole(d: Dp) = ((d.value * density.density).roundToInt() / density.density).dp
    val s = if (compact) Sizes(104.dp, 36.dp, whole(44.dp), whole(36.dp), 13.dp, 22.dp) else Sizes(names, 32.dp, whole(36.dp), whole(30.dp), 11.dp, 11.dp)
    val line = desk.line
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // (on the phone the ruler stands still while the pages change under it, and the rows keep to it)
        val gutter = s.gutter
        val wide = with(density) { (maxWidth - gutter).toPx() }
        val pad = with(density) { 14.dp.toPx() }
        val fit = (wide - pad * 2f).coerceAtLeast(10f) / line.length.coerceAtLeast(1f)
        val k = (if (desk.zoom <= 0f) fit else desk.zoom * density.density).coerceIn(fit, density.density * 4f)
        val visible = (wide - pad * 2f) / k
        val left = desk.left.coerceIn(0f, max(0f, line.length - visible))
        val axis = Axis(left, k, pad)
        val axisNow by rememberUpdatedState(axis)
        // Plays on beyond the edge: the view goes along, a page at a time
        if (ruler) LaunchedEffect(desk, visible) {
            snapshotFlow { if (desk.playing) desk.playTime else -1f }.collect { t ->
                if (t < 0f) return@collect
                val a = axisNow; val end = a.left + visible
                if (t > end || t < a.left) desk.left = (if (t < a.left) t else t - visible * 0.1f).coerceIn(0f, max(0f, desk.line.length - visible))
            }
        }
        /** Zooms so that the moment under [x] stays there. */
        fun zoomBy(f: Float, x: Float) {
            val a = axisNow; val at = a.t(x)
            val nk = (a.k * f).coerceIn(fit, density.density * 4f)
            desk.zoom = if (nk <= fit * 1.001f) 0f else nk / density.density
            desk.left = (at - (x - pad) / nk).coerceIn(0f, max(0f, line.length - (wide - pad * 2f) / nk))
        }
        val zoomNow by rememberUpdatedState<(Float, Float) -> Unit>(::zoomBy)
        val rows = desk.timeRows()
        // Nothing to show on it (on the phone: nothing that moves, whatever is picked)
        val still = line.sounds.isEmpty() && (if (compact) rows.none { it.many || !it.node.motion?.clips.isNullOrEmpty() || it.node.timeline != null && it.node.id != desk.rootId } else rows.isEmpty())
        val scroll = rememberScrollState()
        val gutterPx = with(density) { gutter.toPx() }
        // A layer picked on the canvas is brought into sight here
        LaunchedEffect(state.selection, body) {
            if (!body || state.selection.isEmpty()) return@LaunchedEffect
            androidx.compose.runtime.withFrameNanos { }
            val list = desk.timeRows(); val i = list.indexOfFirst { it.node.id in state.selection }
            if (i < 0) return@LaunchedEffect
            fun h(r: TimeRow) = with(density) { (if (r.track == null) s.layer else s.prop).toPx() }
            val top = list.take(i).sumOf { h(it).toDouble() }.toFloat(); val last = list.indexOfLast { it.node.id == list[i].node.id }
            val end = top + list.subList(i, last + 1).sumOf { h(it).toDouble() }.toFloat(); val room = scroll.viewportSize
            if (room <= 0) return@LaunchedEffect
            if (top < scroll.value || end - top > room) scroll.animateScrollTo(top.toInt(), Motion.smooth()) else if (end > scroll.value + room) scroll.animateScrollTo((end - room).toInt(), Motion.smooth())
        }
        Column(
            Modifier.fillMaxSize().pointerInput(Unit) {
                // The wheel: with Ctrl closer and further, with Shift (or sideways) along the time
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        if (ev.type != PointerEventType.Scroll) continue
                        val c = ev.changes.first(); val d = c.scrollDelta
                        if (ev.keyboardModifiers.isCtrlPressed || ev.keyboardModifiers.isMetaPressed) { zoomNow(1.15f.pow(-d.y), c.position.x - gutterPx); c.consume() }
                        else if (ev.keyboardModifiers.isShiftPressed || abs(d.x) > abs(d.y)) { val a = axisNow; desk.left = (a.left + (if (d.x != 0f) d.x else d.y) * 40f * density.density / a.k).coerceIn(0f, max(0f, desk.line.length - (wide - pad * 2f) / a.k)); c.consume() }
                    }
                }
            },
        ) {
            if (ruler) Row(Modifier.fillMaxWidth().height(s.ruler)) {
                if (gutter > 0.dp) TimeCorner(state, Modifier.width(gutter).fillMaxSize(), compact)
                Ruler(state, axis, { axisNow }, Modifier.weight(1f).fillMaxSize(), compact, zoomNow)
            }
            if (body) Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
                if (still) { if (compact) PhoneEmpty(state) else TimeEmpty(state) }
                else Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.width(gutter)) {
                            rows.forEach { r ->
                                androidx.compose.runtime.key(r.node.id, r.track?.prop) { RowHead(state, r, Modifier.fillMaxWidth().height(if (r.track == null) s.layer else s.prop), compact) }
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            // A layer held: what can be done with all it does
                            var held by remember { mutableStateOf<Pair<String, Offset>?>(null) }
                            Tracks(state, rows, axis, { axisNow }, s, compact, Modifier.fillMaxWidth().height((rows.sumOf { (if (it.track == null) s.layer else s.prop).value.toDouble() }).dp), zoomNow) { id, at -> held = id to at }
                            if (compact) app.maket.ui.components.lingering(held)?.let { (id, at) -> Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(at.x.roundToInt(), at.y.roundToInt()) }) { LayerMenu(state, id, held != null, atPoint = true) { held = null } } }
                        }
                    }
                    SoundRows(state, axis, { axisNow }, gutter, s.layer, compact)
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        // The playhead over everything
        val recording = desk.recording
        val head = if (recording) colors.error else colors.primary
        Canvas(Modifier.fillMaxSize().padding(start = gutter).clipToBounds()) {
            val x = axis.x(desk.head)
            if (x < -2f || x > size.width + 2f) return@Canvas
            val top = if (ruler) s.ruler.toPx() else 0f
            // (nothing to cross while there is nothing but words)
            if (body && !still) drawLine(head, Offset(x, top - 2.dp.toPx()), Offset(x, size.height), 2.dp.toPx())
            if (!ruler) return@Canvas
            val w = 12.dp.toPx(); val h = 14.dp.toPx(); val y = top - h - 1.dp.toPx()
            val p = Path().apply { moveTo(x - w / 2f, y + 3f); quadraticTo(x - w / 2f, y, x - w / 2f + 3f, y); lineTo(x + w / 2f - 3f, y); quadraticTo(x + w / 2f, y, x + w / 2f, y + 3f); lineTo(x + w / 2f, y + h * 0.55f); lineTo(x, y + h); lineTo(x - w / 2f, y + h * 0.55f); close() }
            drawPath(p, head)
        }
    }
}

/** What is left of the ruler: which timeline this is, and the way out of a component's. */
@Composable
private fun TimeCorner(state: EditorState, modifier: Modifier, compact: Boolean) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme
    val out = desk.outer
    Row(modifier.then(if (out != null) Modifier.clickable { Haptics.play(Haptic.CLICK); desk.openTimeline(out) } else Modifier).padding(start = if (compact) 12.dp else 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (out != null) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back to the screen", "Назад к экрану"), Modifier.size(16.dp), tint = colors.primary); Spacer(Modifier.width(4.dp)) }
        Text(desk.root?.name.orEmpty(), style = MaterialTheme.typography.labelMedium, color = if (out != null) colors.primary else colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TimeEmpty(state: EditorState) {
    val colors = MaterialTheme.colorScheme
    val some = state.motion.targets().isNotEmpty()
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (some) tr("Nothing moves here yet", "Здесь пока ничего не движется") else tr("Pick a layer to bring it to life", "Выберите слой, чтобы оживить его"),
            style = MaterialTheme.typography.titleSmall, color = colors.onSurface, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            tr("Move the playhead on and change the layer: keys appear by themselves. Or pick a ready-made animation on the right", "Передвиньте ползунок и измените слой — ключи появятся сами. Или выберите готовую анимацию справа"),
            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

// ------------------------------------------------------------------ ruler

private val STEPS = floatArrayOf(10f, 20f, 50f, 100f, 200f, 500f, 1000f, 2000f, 5000f, 10000f, 30000f, 60000f)

@Composable
private fun Ruler(state: EditorState, axis: Axis, axisNow: () -> Axis, modifier: Modifier, compact: Boolean, zoom: (Float, Float) -> Unit) {
    val desk = state.motion; val line = desk.line; val colors = MaterialTheme.colorScheme
    val m = rememberTextMeasurer(64)
    val style = MaterialTheme.typography.labelSmall
    val zoomNow by rememberUpdatedState(zoom)
    val lineNow by rememberUpdatedState(line)
    // The selected layer's keys show on the ruler too, so that they are in sight on every page of the panel
    Canvas(
        modifier.clipToBounds().semantics { contentDescription = tr("Timeline", "Шкала времени") }.pointerInput(Unit) {
            awaitEachGesture {
                val d = awaitFirstDown(requireUnconsumed = false)
                d.consume()
                val a0 = axisNow(); val reach = (if (d.type == PointerType.Mouse) 8.dp else 18.dp).toPx()
                // The end of the time can be pulled; the playhead standing there goes first when it is not at rest beyond it
                val atEnd = abs(d.position.x - a0.x(lineNow.length)) < reach && abs(a0.x(desk.head) - a0.x(lineNow.length)) > reach
                var moved = false
                val start = lineNow.length
                if (!atEnd) { desk.seek(desk.snapped(a0.t(d.position.x).coerceIn(0f, lineNow.length))); Haptics.play(Haptic.TICK) }
                var last = desk.time
                while (true) {
                    val ev = awaitPointerEvent()
                    val down = ev.changes.filter { it.pressed }
                    if (down.isEmpty()) break
                    if (down.size > 1) { pinch(ev, zoomNow); moved = true; continue }
                    val c = down[0]
                    val a = axisNow()
                    if (atEnd) {
                        if (!moved && abs(c.position.x - d.position.x) < viewConfiguration.touchSlop / 2f) continue
                        moved = true
                        // (how far a pixel goes is what it was when the end was taken: the scale itself follows it)
                        val t = desk.snapped(start + (c.position.x - d.position.x) / a0.k).coerceAtLeast(100f)
                        if (t != lineNow.length) { desk.setLine("motion-length") { it.copy(length = t) }; if (desk.time > t) desk.seek(t) }
                    } else {
                        val t = desk.snapped(a.t(c.position.x).coerceIn(0f, lineNow.length), free = ev.keyboardModifiers.isCtrlPressed)
                        if (t != last) { desk.seek(t); if (desk.stops().any { abs(it - t) < SAME }) Haptics.play(Haptic.TICK); last = t }
                    }
                    c.consume()
                }
            }
        },
    ) {
        val end = axis.x(line.length)
        val unit = if (line.inFrames) 1000f / line.fps else 1f
        // Marks no closer than a label needs
        val room = (if (compact) 56.dp else 64.dp).toPx()
        val step = if (line.inFrames) listOf(1, 2, 5, 10, 15, 30, 60, 120, 300, 600, 1800, 3600).map { it * unit }.firstOrNull { it * axis.k >= room } ?: (3600 * unit) else STEPS.firstOrNull { it * axis.k >= room } ?: 60000f
        val small = if (line.inFrames) max(unit, step / 5f) else step / 5f
        val from = floor(max(0f, axis.left - 20f / axis.k) / small).toInt()
        var i = from
        while (true) {
            val t = i * small
            val x = axis.x(t)
            if (x > size.width + 40f || t > line.length + 0.5f) break
            val big = i % 5 == 0 || small == step
            drawLine(colors.outlineVariant, Offset(x, size.height - (if (big) 8.dp else 4.dp).toPx()), Offset(x, size.height), 1.dp.toPx())
            if (big) {
                val l = m.measure(if (line.inFrames) (t / unit).roundToInt().toString() else seconds(t), style)
                // (the last label gives way to the end)
                if (x + l.size.width / 2f < size.width && x - l.size.width / 2f >= 0f) drawText(l, colors.onSurfaceVariant, Offset(x - l.size.width / 2f, 3.dp.toPx()))
            }
            i++
        }
        for (t in desk.stops()) { val x = axis.x(t); drawCircle(colors.primary, 2.dp.toPx(), Offset(x, size.height - 2.5.dp.toPx())) }
        // Where the time ends: a grip to pull
        if (end < size.width + 4f) {
            drawRect(colors.onSurface.copy(alpha = 0.06f), Offset(end, 0f), Size(max(0f, size.width - end), size.height))
            drawRoundRect(colors.outline, Offset(end - 1.5.dp.toPx(), size.height - 14.dp.toPx()), Size(3.dp.toPx(), 14.dp.toPx()), CornerRadius(1.5.dp.toPx()))
        }
    }
}

/** Two fingers: closer and further, around the place between them. */
private fun pinch(ev: androidx.compose.ui.input.pointer.PointerEvent, zoom: (Float, Float) -> Unit) {
    val p = ev.changes.filter { it.pressed }
    if (p.size < 2) return
    val a = abs(p[0].position.x - p[1].position.x); val b = abs(p[0].previousPosition.x - p[1].previousPosition.x)
    val c = (p[0].position.x + p[1].position.x) / 2f
    if (a > 8f && b > 8f) zoom(a / b, c)
    ev.changes.forEach { it.consume() }
}

// ------------------------------------------------------------------ names

@Composable
private fun RowHead(state: EditorState, r: TimeRow, modifier: Modifier, compact: Boolean) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme
    val n = r.node; val on = n.id in state.selection
    val e = app.maket.ui.theme.isExpressive
    if (r.track == null) {
        var held by remember { mutableStateOf(false) }
        if (compact) Box { LayerMenu(state, n.id, held, atPoint = false) { held = false } }
        fun press() {
            Haptics.play(Haptic.TICK)
            if (on && r.many) desk.open = if (r.open) desk.open - n.id else desk.open + n.id
            else { state.select(n.id, false); if (r.many) desk.open = desk.open + n.id }
        }
        val turn by androidx.compose.animation.core.animateFloatAsState(if (r.open) 0f else -90f, Motion.fastSpatial(), label = "open")
        Row(
            modifier.then(if (on) Modifier.background(colors.secondaryContainer.copy(alpha = if (e) 0.7f else 0.5f), RoundedCornerShape(topStart = 0.dp, bottomStart = 0.dp, topEnd = 0.dp, bottomEnd = 0.dp)) else Modifier)
                .then(if (compact) Modifier.combinedClickable(onLongClickLabel = tr("Actions", "Действия"), onLongClick = { Haptics.play(Haptic.LONG_PRESS); if (!on) state.select(n.id, false); held = true }, onClick = ::press) else Modifier.clickable(onClick = ::press))
                .padding(start = if (compact) 4.dp else 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                if (r.many) Icon(Icons.Outlined.KeyboardArrowDown, if (r.open) tr("Fold", "Свернуть") else tr("Unfold", "Развернуть"), Modifier.size(18.dp).graphicsLayer { rotationZ = turn }, tint = colors.onSurfaceVariant)
                else Icon(n.icon(), null, Modifier.size(15.dp), tint = colors.onSurfaceVariant)
            }
            Spacer(Modifier.width(4.dp))
            Text(
                n.name, Modifier.weight(1f), style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                color = if (on) colors.onSecondaryContainer else colors.onSurface, maxLines = if (compact) 2 else 1, overflow = TextOverflow.Ellipsis,
            )
            // A component with a time of its own
            if (!compact && n.timeline != null && n.ownsTime() && n.parentId != null) Tip(tr("Open the component’s timeline", "Открыть таймлайн компонента")) {
                Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(24.dp).clip(CircleShape).clickable { desk.openTimeline(n.id) }.padding(4.dp).graphicsLayer { rotationZ = -90f }, tint = colors.onSurfaceVariant)
            }
        }
    } else {
        val t = r.track
        Row(
            // (on the phone a property's name opens it: its beginning, its end, its time)
            modifier.then(if (compact) Modifier.clickable(onClickLabel = tr("Set up", "Настроить")) { if (!on) state.select(n.id, false); desk.openAct(t.prop, desk.time) } else Modifier)
                .padding(start = if (compact) 12.dp else 32.dp, end = if (compact) 2.dp else 4.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(propTitle(t.prop, n), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = if (t.off) colors.onSurface.copy(alpha = 0.38f) else colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (t.off) Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(14.dp), tint = colors.onSurfaceVariant)
            if (!compact) KeyMark(state, listOf(n), t.prop, 28.dp)
        }
    }
}

/** The diamond: whether a property has a key here, and putting or taking it away. */
@Composable
fun KeyMark(state: EditorState, nodes: List<Node>, prop: String, size: Dp = 40.dp) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme
    val rest = state.restMap
    val l = nodes.mapNotNull { rest[it.id] }
    val here = l.isNotEmpty() && l.all { desk.hasKey(it, prop) }
    val some = l.any { n -> n.tracks.any { it.prop == prop && it.keys.isNotEmpty() } }
    val full by androidx.compose.animation.core.animateFloatAsState(if (here) 1f else 0f, Motion.fastSpatial(), label = "key")
    Tip(if (here) tr("Remove the key", "Убрать ключ") else tr("Add a key", "Поставить ключ")) {
        Box(
            Modifier.size(size).clip(CircleShape).clickable { desk.toggleKey(l.map { it.id }, prop) }
                .semantics { contentDescription = (if (here) tr("Remove the key: ", "Убрать ключ: ") else tr("Add a key: ", "Поставить ключ: ")) + propTitle(prop, l.firstOrNull()) },
            contentAlignment = Alignment.Center,
        ) {
            val line = if (some) colors.primary else colors.outline
            Canvas(Modifier.size(16.dp)) {
                val r = this.size.minDimension / 2f * 0.72f
                rotate(45f) {
                    val a = Offset(center.x - r, center.y - r); val z = Size(r * 2f, r * 2f); val c = CornerRadius(2.dp.toPx())
                    if (full > 0.01f) { val q = r * full.coerceAtLeast(0f); drawRoundRect(colors.primary, Offset(center.x - q, center.y - q), Size(q * 2f, q * 2f), c) }
                    drawRoundRect(line, a, z, c, style = Stroke(1.5.dp.toPx()))
                }
            }
        }
    }
}

// ------------------------------------------------------------------ tracks

/** Keys no further apart than they can be told from one another are one on a layer's own row. */
private fun Node.keyTimes(): List<Float> = tracks.filter { !it.off }.flatMap { t -> t.keys.map { it.t } }.distinctBy { (it / SAME).roundToInt() }

@Composable
private fun Tracks(state: EditorState, rows: List<TimeRow>, axis: Axis, axisNow: () -> Axis, s: Sizes, compact: Boolean, modifier: Modifier, zoom: (Float, Float) -> Unit, onHold: (String, Offset) -> Unit) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme
    val e = app.maket.ui.theme.isExpressive
    val m = rememberTextMeasurer(64)
    val label = MaterialTheme.typography.labelSmall
    val rowsNow by rememberUpdatedState(rows)
    val zoomNow by rememberUpdatedState(zoom)
    var marquee by remember { mutableStateOf<Rect?>(null) }
    val density = LocalDensity.current
    fun height(r: TimeRow) = with(density) { (if (r.track == null) s.layer else s.prop).toPx() }

    fun hit(p: Offset, touch: Boolean): Hit {
        val a = axisNow(); val reach = with(density) { (if (touch) s.reach else 10.dp).toPx() }
        var y = 0f
        val list = rowsNow
        val i = list.indexOfFirst { r -> val h = height(r); (p.y < y + h).also { if (!it) y += h } }
        if (i < 0) return Hit.Nothing(null)
        val r = list[i]; val n = r.node
        if (r.track != null) {
            val k = r.track.keys.minByOrNull { abs(a.x(it.t) - p.x) }
            if (k != null && abs(a.x(k.t) - p.x) <= reach) return Hit.AtKey(setOf(KeyRef(n.id, r.track.prop, k.t)), k.t)
            val next = r.track.keys.firstOrNull { a.x(it.t) > p.x }
            if (next != null && next !== r.track.keys.first()) return Hit.Between(KeyRef(n.id, r.track.prop, next.t))
            return Hit.Nothing(n)
        }
        val picked = desk.clip
        // (the picked one first: another may lie over it)
        for (c in n.motion?.clips.orEmpty().sortedByDescending { it.id == picked?.clip }) {
            val x0 = a.x(c.start); val x1 = a.x(c.start + c.length)
            val edge = min(reach, max((x1 - x0) / 3f, 4f)); val out = if (touch && c.id == picked?.clip) reach else 4f
            if (p.x < x0 - out || p.x > x1 + out) continue
            val grab = !touch || c.id == picked?.clip
            return Hit.AtClip(ClipRef(n.id, c.id), c, if (grab && p.x < x0 + edge) -1 else if (grab && p.x > x1 - edge) 1 else 0)
        }
        if (!r.open) {
            val t = n.keyTimes().minByOrNull { abs(a.x(it) - p.x) }
            if (t != null && abs(a.x(t) - p.x) <= reach) return Hit.AtKey(n.tracks.filter { it.keyAt(t) != null }.mapTo(HashSet()) { tr -> KeyRef(n.id, tr.prop, tr.keyAt(t)!!.t) }, t)
        }
        val sp = n.span()
        if (sp != null && p.x >= a.x(sp.first) - reach / 2f && p.x <= a.x(sp.second) + reach / 2f) return Hit.AtSpan(n, if (abs(p.x - a.x(sp.first)) < reach / 2f) -1 else if (abs(p.x - a.x(sp.second)) < reach / 2f) 1 else 0)
        return Hit.Nothing(n)
    }

    /** To what is near: other keys and edges, the playhead, the ends; else the grid. */
    fun near(t: Float, not: Set<Float>, free: Boolean): Float {
        if (free) return desk.snapped(t, free = true)
        val a = axisNow(); val th = with(density) { 7.dp.toPx() } / a.k
        val at = (desk.line.sounds.flatMap { listOf(it.at, it.at + it.lasts) } + desk.rows().flatMap { n -> n.keyTimes() + n.motion?.clips.orEmpty().flatMap { listOf(it.start, it.start + it.length) } } + listOf(desk.time, 0f, desk.line.length)).filter { x -> not.none { abs(it - x) < SAME } }.minByOrNull { abs(it - t) }
        return if (at != null && abs(at - t) < th) at else desk.snapped(t)
    }

    Canvas(
        modifier.clipToBounds().pointerInput(Unit) {
            var lastTap = 0L; var lastAt = Offset.Zero
            awaitEachGesture {
                val d = awaitFirstDown(requireUnconsumed = false)
                val ev0 = currentEvent
                val touch = d.type != PointerType.Mouse
                if (!touch && !ev0.buttons.isPrimaryPressed) {
                    if (ev0.buttons.isSecondaryPressed) { val h = hit(d.position, false); if (h is Hit.AtKey && h.refs.none { it in desk.keys }) { desk.keys = h.refs; desk.clip = null; state.selection = h.refs.mapTo(HashSet()) { it.node } } }
                    return@awaitEachGesture
                }
                val add = ev0.keyboardModifiers.isShiftPressed || ev0.keyboardModifiers.isCtrlPressed
                val h = hit(d.position, touch)
                val a0 = axisNow()
                var going = false; var gone = false; var last = Float.NaN
                var boxFrom: Offset? = null; val had = desk.keys
                val t0 = d.uptimeMillis
                // The layer's own row, held by a finger: its menu
                val layer = if (touch && compact) { var y = 0f; rowsNow.firstOrNull { y += height(it); d.position.y < y }?.takeIf { it.track == null }?.node } else null
                fun take() {
                    going = true
                    when (h) {
                        is Hit.AtKey -> { if (h.refs.none { it in desk.keys }) { desk.keys = if (add) desk.keys + h.refs else h.refs; desk.clip = null; pick(state, h.refs.mapTo(HashSet()) { it.node }) }; desk.hold(desk.keys.map { it.node }) }
                        is Hit.AtClip -> { desk.clip = h.ref; desk.keys = emptySet(); pick(state, setOf(h.ref.node)); desk.hold(listOf(h.ref.node)) }
                        is Hit.AtSpan -> { if (h.node.id !in state.selection) pick(state, setOf(h.node.id)); desk.hold(if (h.edge != 0) listOf(h.node.id) else state.selection) }
                        else -> {}
                    }
                    Haptics.play(Haptic.TICK)
                }
                while (true) {
                    // Held still on an empty place, a finger draws a box as the mouse does at once
                    val ev = if (touch && !going && !gone && (h is Hit.Nothing || h is Hit.Between || layer != null)) withTimeoutOrNull(max(1L, viewConfiguration.longPressTimeoutMillis - (currentEvent.changes.first().uptimeMillis - t0))) { awaitPointerEvent() } else awaitPointerEvent()
                    if (ev == null && layer != null) { gone = true; Haptics.play(Haptic.LONG_PRESS); if (layer.id !in state.selection) state.select(layer.id, false); onHold(layer.id, d.position); continue }
                    if (ev == null) { going = true; boxFrom = d.position; Haptics.play(Haptic.CONFIRM); continue }
                    val down = ev.changes.filter { it.pressed }
                    if (down.isEmpty()) {
                        if (!going && !gone) {
                            val c = ev.changes.first(); c.consume()
                            val again = c.uptimeMillis - lastTap < 320 && hypot(c.position.x - lastAt.x, c.position.y - lastAt.y) < 24f * density.density
                            lastTap = c.uptimeMillis; lastAt = c.position
                            tap(state, h, a0.t(c.position.x), add, again, compact)
                        } else if (going) ev.changes.forEach { it.consume() }
                        break
                    }
                    if (down.size > 1 && (!going || boxFrom == null)) { if (!going) gone = true; pinch(ev, zoomNow); continue }
                    val c = down.firstOrNull { it.id == d.id } ?: down[0]
                    val dx = c.position.x - d.position.x; val dy = c.position.y - d.position.y
                    if (!going && !gone) {
                        val slop = if (touch) viewConfiguration.touchSlop else 3.dp.toPx()
                        if (abs(dx) < slop && abs(dy) < slop) continue
                        if (touch && abs(dy) > abs(dx)) { return@awaitEachGesture }
                        if (!touch && (h is Hit.Nothing || h is Hit.Between)) { going = true; boxFrom = d.position } else take()
                    }
                    if (gone) { c.consume(); continue }
                    val free = ev.keyboardModifiers.isCtrlPressed
                    val from = boxFrom
                    if (from != null) {
                        val r = Rect(min(from.x, c.position.x), min(from.y, c.position.y), max(from.x, c.position.x), max(from.y, c.position.y))
                        marquee = r
                        val a = axisNow(); val got = HashSet<KeyRef>(if (add) had else emptySet()); var y = 0f
                        for (row in rowsNow) {
                            val rh = height(row); val mid = y + rh / 2f; y += rh
                            if (mid < r.top || mid > r.bottom) continue
                            val ts = if (row.track != null) listOf(row.track) else if (!row.open) row.node.tracks else emptyList()
                            for (tr in ts) for (k in tr.keys) if (a.x(k.t) in r.left..r.right) got += KeyRef(row.node.id, tr.prop, k.t)
                        }
                        if (got != desk.keys) { desk.keys = got; desk.clip = null }
                        c.consume(); continue
                    }
                    val by = dx / a0.k
                    when (h) {
                        is Hit.AtKey -> { val t = near(h.t + by, setOf(h.t), free); if (t != last) { desk.moveKeys(t - h.t, copies = ev.keyboardModifiers.isAltPressed); tickAt(desk, t); last = t } }
                        is Hit.AtClip -> {
                            val c0 = h.clip; val end = c0.start + c0.length
                            val t = when (h.edge) {
                                -1 -> near(c0.start + by, setOf(c0.start, end), free).coerceIn(0f, end - 50f)
                                1 -> near(end + by, setOf(c0.start, end), free).coerceAtLeast(c0.start + 50f)
                                else -> { val p = near(c0.start + by, setOf(c0.start, end), free); val q = near(end + by, setOf(c0.start, end), free); (if (abs(p - c0.start - by) <= abs(q - end - by)) p else q - c0.length).coerceAtLeast(0f) }
                            }
                            if (t != last) {
                                desk.editClip(h.ref, "motion-clip") { when (h.edge) { -1 -> it.copy(start = t, length = end - t); 1 -> it.copy(length = t - c0.start); else -> it.copy(start = t) } }
                                tickAt(desk, t); last = t
                            }
                        }
                        is Hit.AtSpan -> {
                            val (x, y) = h.node.span() ?: (0f to 0f)
                            val t = when (h.edge) { -1 -> near(x + by, setOf(x, y), free).coerceIn(0f, y - 50f); 1 -> near(y + by, setOf(x, y), free).coerceAtLeast(x + 50f); else -> near(x + by, setOf(x, y), free) }
                            if (t != last) { when (h.edge) { -1 -> desk.stretchLayer(h.node.id, t, y); 1 -> desk.stretchLayer(h.node.id, x, t); else -> desk.moveLayer(state.selection, t - x) }; tickAt(desk, t); last = t }
                        }
                        // An empty place: closer in, the view goes along with the finger; else it is the time
                        else -> {
                            val a = axisNow(); val visible = (size.width - a.pad * 2f) / a.k
                            if (visible < desk.line.length - 1f) desk.left = (a0.left - dx / a0.k).coerceIn(0f, desk.line.length - visible)
                            else desk.seek(desk.snapped(a.t(c.position.x)))
                        }
                    }
                    c.consume()
                }
                marquee = null
            }
        }.pointerHoverIcon(PointerIcon.Default),
    ) {
        val end = axis.x(desk.line.length)
        var y = 0f
        rows.forEach { r ->
            val h = height(r)
            row(r, y, h, axis, desk, state.selection, colors, e, s, m, label)
            y += h
        }
        if (end < size.width) drawRect(colors.onSurface.copy(alpha = 0.06f), Offset(end, 0f), Size(size.width - end, size.height))
        marquee?.let { drawRect(colors.primary.copy(alpha = 0.12f), it.topLeft, it.size); drawRect(colors.primary, it.topLeft, it.size, style = Stroke(1.dp.toPx())) }
    }
}

private fun tickAt(desk: MotionDesk, t: Float) { if (abs(t - desk.time) < SAME || t % 500f < SAME) Haptics.play(Haptic.TICK) }

private fun pick(state: EditorState, ids: Set<String>) { if (!state.selection.containsAll(ids)) state.selection = ids }

private fun tap(state: EditorState, h: Hit, t: Float, add: Boolean, again: Boolean, compact: Boolean) {
    val desk = state.motion
    when (h) {
        is Hit.AtKey -> {
            pick(state, h.refs.mapTo(HashSet()) { it.node })
            desk.keys = if (add) { if (h.refs.all { it in desk.keys }) desk.keys - h.refs else desk.keys + h.refs } else h.refs
            desk.clip = null
            if (!add) desk.seek(h.t)
            if (again && compact) { h.refs.singleOrNull()?.let { desk.openAct(it.prop, it.t); return } }
            if (again) desk.goInto(MotionPane.EASE)
            Haptics.play(Haptic.TICK)
        }
        is Hit.Between -> { pick(state, setOf(h.ref.node)); desk.keys = if (add) desk.keys + h.ref else setOf(h.ref); desk.clip = null; if (again) desk.goInto(MotionPane.EASE); Haptics.play(Haptic.TICK) }
        is Hit.AtClip -> { pick(state, setOf(h.ref.node)); desk.clip = h.ref; desk.keys = emptySet(); if (again) desk.pane = MotionPane.LOOKS; Haptics.play(Haptic.TICK) }
        is Hit.AtSpan, is Hit.Nothing -> {
            val n = if (h is Hit.AtSpan) h.node else (h as Hit.Nothing).node
            if (desk.keys.isNotEmpty() || desk.clip != null || desk.sound != null) { desk.keys = emptySet(); desk.clip = null; desk.sound = null }
            else { if (n != null && n.id !in state.selection) state.selection = setOf(n.id); desk.seek(desk.snapped(t.coerceIn(0f, desk.line.length))) }
            Haptics.play(Haptic.TICK)
        }
    }
}

private fun DrawScope.diamond(c: Offset, size: Float, color: Color, ring: Color?) {
    val r = size / 2f * 0.72f
    rotate(45f, c) {
        if (ring != null) { val q = r + 2.5.dp.toPx(); drawRoundRect(ring, Offset(c.x - q, c.y - q), Size(q * 2f, q * 2f), CornerRadius(4.dp.toPx())) }
        drawRoundRect(color, Offset(c.x - r, c.y - r), Size(r * 2f, r * 2f), CornerRadius(2.dp.toPx()))
    }
}

private fun DrawScope.row(
    r: TimeRow, y: Float, h: Float, a: Axis, desk: MotionDesk, selection: Set<String>, colors: androidx.compose.material3.ColorScheme, e: Boolean, s: Sizes, m: TextMeasurer, label: androidx.compose.ui.text.TextStyle,
) {
    val n = r.node; val on = n.id in selection; val mid = y + h / 2f
    val key = s.key.toPx()
    fun mark(t: Float, picked: Boolean) {
        val x = a.x(t)
        if (x < -key || x > size.width + key) return
        diamond(Offset(x, mid), if (picked) key * 1.25f else key, if (picked) colors.primary else colors.onSurfaceVariant, if (picked) colors.primary.copy(alpha = 0.24f) else null)
    }
    if (r.track != null) {
        val t = r.track
        val ks = t.keys
        val alpha = if (t.off) 0.38f else 1f
        for (i in 1 until ks.size) {
            val x0 = a.x(ks[i - 1].t); val x1 = a.x(ks[i].t)
            if (x1 < 0f || x0 > size.width) continue
            val chosen = KeyRef(n.id, t.prop, ks[i].t) in desk.keys
            val still = ks[i - 1].at == ks[i].at
            val c = if (chosen) colors.primary else colors.outline
            drawLine(c.copy(alpha = (if (still) 0.45f else 1f) * alpha), Offset(x0, mid), Offset(x1, mid), 2.dp.toPx(), pathEffect = if (ks[i].ease.hold || still) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())) else null)
        }
        ks.forEach { k -> mark(k.t, KeyRef(n.id, t.prop, k.t) in desk.keys) }
        return
    }
    if (on) drawRect(colors.secondaryContainer.copy(alpha = if (e) 0.7f else 0.5f), Offset(0f, y), Size(size.width, h))
    // All it does, from the first to the last
    val sp = n.span()
    val bar = h - 14.dp.toPx(); val round = CornerRadius(if (e) bar / 2f else 4.dp.toPx())
    if (sp != null) {
        val x0 = a.x(sp.first); val x1 = a.x(sp.second)
        drawRoundRect(colors.surfaceContainerHighest, Offset(x0 - key / 2f, mid - bar / 2f), Size(max(x1 - x0, 1f) + key, bar), round)
    }
    for (c in n.motion?.clips.orEmpty()) {
        val x0 = a.x(c.start); val x1 = a.x(c.start + c.length)
        if (x1 < 0f || x0 > size.width) continue
        val (bg, fg) = when (c.phase) { ClipPhase.IN -> colors.primaryContainer to colors.onPrimaryContainer; ClipPhase.LOOP -> colors.secondaryContainer to colors.onSecondaryContainer; ClipPhase.OUT -> colors.tertiaryContainer to colors.onTertiaryContainer }
        val o = Offset(x0, mid - bar / 2f); val z = Size(max(x1 - x0, 6f), bar)
        drawRoundRect(if (c.off) bg.copy(alpha = 0.4f) else bg, o, z, round)
        val picked = desk.clip?.clip == c.id
        if (picked) {
            drawRoundRect(colors.primary, o, z, round, style = Stroke(2.dp.toPx()))
            if (z.width > 28.dp.toPx()) for (x in listOf(x0 + 6.dp.toPx(), x1 - 6.dp.toPx())) drawRoundRect(fg.copy(alpha = 0.6f), Offset(x - 1.dp.toPx(), mid - bar * 0.25f), Size(2.dp.toPx(), bar * 0.5f), CornerRadius(1.dp.toPx()))
        }
        // Its name where it fits whole
        val name = m.measure(Looks.of(c.look)?.title?.invoke() ?: c.look, label)
        val from = max(x0, 0f) + (if (picked) 14.dp else 10.dp).toPx()
        if (x1 - from > name.size.width + (if (picked) 14.dp else 6.dp).toPx()) clipRect(x0, y, x1, y + h) { drawText(name, fg, Offset(from, mid - name.size.height / 2f)) }
    }
    if (!r.open) n.keyTimes().forEach { t -> mark(t, n.tracks.any { tr -> tr.keyAt(t)?.let { KeyRef(n.id, tr.prop, it.t) in desk.keys } == true }) }
}
