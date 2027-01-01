// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.HorizontalDistribute
import androidx.compose.material.icons.outlined.LineWeight
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.Padding
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.RoundedCorner
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.maket.model.ClipBy
import app.maket.model.ClipOrder
import app.maket.model.ClipPhase
import app.maket.model.Ease
import app.maket.model.FillType
import app.maket.model.MotionClip
import app.maket.model.MotionLoop
import app.maket.model.MotionStart
import app.maket.model.Node
import app.maket.model.NodeMotion
import app.maket.model.NodeType
import app.maket.model.ProtoEasing
import app.maket.model.Val
import app.maket.motion.Fx
import app.maket.motion.Look
import app.maket.motion.Looks
import app.maket.motion.MProps
import app.maket.motion.Stage
import app.maket.motion.ofText
import app.maket.motion.partAt
import app.maket.motion.put
import app.maket.motion.track
import app.maket.motion.valueAt
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.components.AppSwitch
import app.maket.ui.components.ConnectedIcon
import app.maket.ui.components.ConnectedIcons
import app.maket.ui.components.ConnectedToggle
import app.maket.ui.components.LazyRow
import app.maket.ui.components.NumberField
import app.maket.ui.components.Tip
import app.maket.ui.components.TipIconButton
import app.maket.ui.components.TonalChip
import app.maket.ui.tr
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt

// What the motion panel shows beside the timeline: a layer's properties with their keys, ready-made animations, curves, and the
// timeline's own settings. The same on the phone (one at a time) and on the computer (in the side panel).

@Composable
internal fun MotionHint(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
)

// ------------------------------------------------------------------ properties

/** Every property of the picked layers that can move, what it is at the playhead, and its key. */
@Composable
fun MotionProps(state: EditorState, onMore: (() -> Unit)? = null) {
    val desk = state.motion
    val rest = state.restMap
    val self = desk.rootId?.takeIf { it in state.selection && rest[it]?.parentId == null }?.let { rest[it] }
    val to = if (self != null) listOf(self) else desk.targets()
    val n = to.firstOrNull()
    if (n == null) { MotionHint(tr("Pick a layer in the frame", "Выберите слой во фрейме")); return }
    var color by remember { mutableStateOf<ColorTarget?>(null) }
    val ids = to.map { it.id }
    val props = MProps.idsFor(n, self != null).filter { id -> to.all { m -> m === n || id in MProps.idsFor(m, self != null) } }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        props.forEach { id -> androidx.compose.runtime.key(id) { PropRow(state, to, n, id) { color = it } } }
        if (self == null && to.size == 1) OriginRow(state, n)
        if (onMore != null) Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp).fillMaxWidth().heightIn(min = 48.dp).clip(app.maket.ui.theme.rounded(16.dp, 8.dp)).clickable { Haptics.play(Haptic.CLICK); onMore() }.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Tune, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text(tr("All properties of the layer", "Все свойства слоя"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
    ColorPickerFor(state, color, state.canvasSize.width < 840f * state.density) { color = null }
}

internal fun Float.neat(d: Int = 1): Float { val k = if (d == 0) 1f else if (d == 1) 10f else 100f; return (this * k).roundToInt() / k }

@Composable
private fun PropRow(state: EditorState, to: List<Node>, n: Node, id: String, pick: (ColorTarget) -> Unit) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme
    if (n.valueAt(id, desk.time) == null) return
    val has = n.track(id)?.keys?.isNotEmpty() == true
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            propTitle(id, n), Modifier.width(100.dp).padding(end = 4.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 2,
            color = if (has) colors.primary else colors.onSurface, fontWeight = if (has) FontWeight.Medium else null,
        )
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { PropFields(state, to, n, id, pick = pick) }
        KeyMark(state, to, id)
    }
}

/** What a property is at the playhead, in fields: a change makes a key there. [wide]: the page is about this one alone. */
@Composable
internal fun RowScope.PropFields(state: EditorState, to: List<Node>, n: Node, id: String, wide: Boolean = false, pick: (ColorTarget) -> Unit) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme
    val ids = to.map { it.id }
    // (what it says while it plays is what it said when play was pressed: numbers don't flicker)
    val v = n.valueAt(id, desk.time) ?: return
    val seen = state.nodeMap[n.id] ?: n
    fun set(key: String, f: (Val) -> Val) = desk.set(ids, id, "motion-$id-$key", f)
    fun at(i: Int, x: Float) = set("$i") { o -> o.copy(v = o.v.mapIndexed { k, a -> if (k == i) x else a }) }
    when (id.substringBefore('/')) {
        MProps.MOVE -> {
            Field("X", (n.x + v.v[0]).neat()) { x -> val d = x - n.x - v.v[0]; set("x") { it.copy(v = listOf(it.v[0] + d, it.v[1])) } }
            Field("Y", (n.y + v.v[1]).neat()) { y -> val d = y - n.y - v.v[1]; set("y") { it.copy(v = listOf(it.v[0], it.v[1] + d)) } }
        }
        MProps.SCALE -> {
            var apart by remember(n.id) { mutableStateOf(abs(v.v[0] - v.v[1]) > 0.001f) }
            if (!apart) Field("", (v.v[0] * 100f).neat(), "%") { x -> set("both") { it.copy(v = listOf(x / 100f, x / 100f)) } }
            else {
                Field(tr("W", "Ш"), (v.v[0] * 100f).neat(), "%") { x -> at(0, x / 100f) }
                Field(tr("H", "В"), (v.v[1] * 100f).neat(), "%") { x -> at(1, x / 100f) }
            }
            Tip(tr("Width and height together", "Ширина и высота вместе")) {
                Box(Modifier.size(36.dp).clip(CircleShape).clickable { Haptics.play(Haptic.TICK); apart = !apart }, contentAlignment = Alignment.Center) {
                    Icon(if (apart) Icons.Outlined.LinkOff else Icons.Outlined.Link, tr("Width and height together", "Ширина и высота вместе"), Modifier.size(18.dp), tint = if (apart) colors.onSurfaceVariant else colors.primary)
                }
            }
        }
        MProps.ROTATE -> Field("", (n.rotation + v.v[0]).neat(), "°") { x -> val d = x - n.rotation - v.v[0]; set("r") { it.copy(v = listOf(it.v[0] + d)) } }
        MProps.TILT -> { Field("X", v.v[0].neat()) { at(0, it) }; Field("Y", v.v[1].neat()) { at(1, it) } }
        MProps.OPACITY -> Field("", (v.v[0] * 100f).neat(0), "%", 0f, 100f) { at(0, it / 100f) }
        "visible" -> { if (wide) Text(if (v.v[0] > 0.5f) tr("Seen", "Виден") else tr("Hidden", "Скрыт"), Modifier.padding(start = 4.dp), style = MaterialTheme.typography.bodyLarge); Spacer(Modifier.weight(1f)); AppSwitch(v.v[0] > 0.5f, { on -> at(0, if (on) 1f else 0f) }) }
        MProps.SIZE -> { Field(tr("W", "Ш"), v.v[0].neat(), min = 0f) { at(0, it) }; if (n.type != NodeType.TEXT) Field(tr("H", "В"), v.v[1].neat(), min = 0f) { at(1, it) } }
        MProps.RADIUS -> Field("", v.v.average().toFloat().neat(), min = 0f) { x -> set("r") { o -> o.copy(v = o.v.map { x }) } }
        MProps.TRIM -> { Field(tr("from", "от"), (v.v[0] * 100f).neat(0), min = 0f, max = 100f) { at(0, it / 100f) }; Field(tr("to", "до"), (v.v[1] * 100f).neat(0), min = 0f, max = 100f) { at(1, it / 100f) } }
        "arc" -> { Field("", v.v[0].neat(0), icon = Icons.Outlined.RotateRight) { at(0, it) }; Field("", v.v[1].neat(0), min = 0f, max = 360f, icon = Icons.Outlined.DonutLarge) { at(1, it) } }
        "star" -> Field("", (v.v[0] * 100f).neat(0), "%", 1f, 100f) { at(0, it / 100f) }
        "font" -> { Field("", v.v[0].neat(), min = 1f) { at(0, it) }; Field("", v.v[1].neat(), icon = Icons.Outlined.SettingsEthernet) { at(1, it) } }
        "layout" -> { Field("", v.v[0].neat(0), icon = Icons.Outlined.HorizontalDistribute) { x -> set("gap") { o -> o.copy(v = o.v.mapIndexed { k, a -> if (k == 0 || k == 5 && a == o.v[0]) x else a }) } }; Field("", v.v[1].neat(0), min = 0f, icon = Icons.Outlined.Padding) { x -> set("pad") { o -> o.copy(v = o.v.mapIndexed { k, a -> if (k in 1..4) x else a }) } } }
        "solid" -> { Field("", v.v[0].neat(0), min = 0f) { at(0, it) }; Field("", v.v[1].neat(0), min = 0f, icon = Icons.Outlined.RoundedCorner) { at(1, it) } }
        "text" -> MotionText(v.s.orEmpty()) { s -> set("text") { it.copy(s = s) } }
        "fill" -> {
            val i = id.substringAfter('/').toInt(); val f = seen.fills.getOrNull(i)
            if (f != null) {
                PaintDot(f.type, if (f.type == FillType.SOLID) listOf(f.color) else f.stops.map { it.color }, wide) { pick(if (f.type == FillType.SOLID) ColorTarget.FillAt(i) else ColorTarget.StopAt(i, 0)) }
                if (f.type != FillType.SOLID && f.type != FillType.IMAGE && f.stops.size > 1) PaintDot(FillType.SOLID, listOf(f.stops.last().color), wide) { pick(ColorTarget.StopAt(i, f.stops.lastIndex)) }
            }
            Field("", (v.v[0] * 100f).neat(0), "%", 0f, 100f, if (wide) Icons.Outlined.Opacity else null) { at(0, it / 100f) }
        }
        "stroke" -> {
            val i = id.substringAfter('/').toInt()
            seen.strokes.getOrNull(i)?.let { s -> PaintDot(FillType.SOLID, listOf(s.color), wide) { pick(ColorTarget.StrokeAt(i)) } }
            Field("", v.v[0].neat(), min = 0f, icon = if (wide) Icons.Outlined.LineWeight else null) { at(0, it) }
        }
        "effect" -> {
            val i = id.substringAfter('/').toInt()
            seen.effects.getOrNull(i)?.let { e -> if (e.color ushr 24 != 0L && (e.type == app.maket.model.EffectType.DROP_SHADOW || e.type == app.maket.model.EffectType.INNER_SHADOW)) PaintDot(FillType.SOLID, listOf(e.color), wide) { pick(ColorTarget.EffectColor(i)) } }
            Field("", v.v[2].neat(), min = 0f, icon = Icons.Outlined.BlurOn) { at(2, it) }
        }
        "shape" -> {
            Spacer(Modifier.weight(1f))
            Row(Modifier.height(40.dp).clip(CircleShape).background(colors.surfaceContainerHighest).clickable { Haptics.play(Haptic.CLICK); state.startPointEditing(n.id) }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Gesture, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant); Spacer(Modifier.width(8.dp))
                Text(tr("Edit points", "Править точки"), style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
            }
        }
        else -> Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun RowScope.Field(label: String, value: Float, suffix: String = "", min: Float = -100000f, max: Float = 100000f, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, set: (Float) -> Unit) =
    NumberField(label, value, set, Modifier.weight(1f), min = min, max = max, suffix = suffix, leading = icon?.let { i -> { Icon(i, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) } })

@Composable
private fun RowScope.MotionText(text: String, set: (String) -> Unit) {
    var now by remember { mutableStateOf(text) }
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(text) { if (!on) now = text }
    Box(Modifier.weight(1f).heightIn(min = 44.dp).then(app.maket.ui.components.fieldContainer(on)).padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
        androidx.compose.foundation.text.BasicTextField(
            now, { now = it; set(it) }, Modifier.fillMaxWidth().onFocusChanged { on = it.isFocused },
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface), cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary), maxLines = 3,
        )
    }
}

@Composable
private fun PaintDot(type: FillType, c: List<Long>, named: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    if (named) {
        Row(
            Modifier.height(44.dp).clip(CircleShape).background(colors.surfaceContainerHighest).clickable { Haptics.play(Haptic.CLICK); onClick() }.padding(start = 8.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) { Dot(type, c); Text(tr("Color", "Цвет"), style = MaterialTheme.typography.labelLarge, color = colors.onSurface) }
        return
    }
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable { Haptics.play(Haptic.CLICK); onClick() }.semantics { contentDescription = tr("Color", "Цвет") },
        contentAlignment = Alignment.Center,
    ) { Dot(type, c) }
}

/** A paint in a circle. */
@Composable
internal fun Dot(type: FillType, c: List<Long>, size: Dp = 28.dp) {
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.size(size).clip(CircleShape).border(1.dp, colors.outlineVariant, CircleShape)) {
        drawRect(Color.White); val q = this.size.width / 4f
        for (i in 0..3) for (j in 0..3) if ((i + j) % 2 == 1) drawRect(Color(0xFFD9D9D9), Offset(i * q, j * q), Size(q, q))
        if (type == FillType.SOLID || c.size < 2) drawRect(c.firstOrNull()?.toColor() ?: Color.Gray) else drawRect(androidx.compose.ui.graphics.Brush.linearGradient(c.map { it.toColor() }))
    }
}

/** Where the layer turns and grows from, and whether it faces the way it goes. */
@Composable
internal fun OriginRow(state: EditorState, n: Node) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme
    val m = n.motion ?: NodeMotion()
    fun set(f: (NodeMotion) -> NodeMotion) = desk.edit(listOf(n.id)) { x -> f(x.motion ?: NodeMotion()).let { o -> x.copy(motion = o.takeIf { !it.isPlain }) } }
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Turns and grows from", "Центр поворота и масштаба"), Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyMedium)
        Column(Modifier.clip(app.maket.ui.theme.rounded(14.dp, 8.dp)).background(colors.surfaceContainerHighest).padding(4.dp)) {
            for (y in 0..2) Row { for (x in 0..2) {
                val on = abs(m.ox - x / 2f) < 0.02f && abs(m.oy - y / 2f) < 0.02f
                val s by androidx.compose.animation.core.animateDpAsState(if (on) 12.dp else 5.dp, app.maket.ui.Motion.fastSpatial(), label = "o")
                Box(Modifier.size(width = 30.dp, height = 20.dp).clip(CircleShape).clickable { Haptics.play(Haptic.TICK); set { it.copy(ox = x / 2f, oy = y / 2f) } }, contentAlignment = Alignment.Center) { Box(Modifier.size(s).background(if (on) colors.primary else colors.outline, CircleShape)) }
            } }
        }
    }
    if (n.track(MProps.MOVE)?.keys.orEmpty().size > 1) Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { Haptics.play(Haptic.TICK); set { it.copy(along = !it.along) } }.padding(start = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Face the way it goes", "Поворачиваться по пути"), Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyMedium)
        AppSwitch(m.along, { v -> set { it.copy(along = v) } })
    }
}

// ------------------------------------------------------------------ ready-made animations

internal fun ClipPhase.title(): String = when (this) { ClipPhase.IN -> tr("In", "Появление"); ClipPhase.LOOP -> tr("Emphasis", "Акцент"); ClipPhase.OUT -> tr("Out", "Уход") }

@Composable
fun MotionLooks(state: EditorState, compact: Boolean) {
    val desk = state.motion
    val to = desk.targets()
    val picked = desk.clipOf(desk.clip)
    val phase = desk.lookPhase
    LaunchedEffect(Unit) { picked?.let { desk.lookPhase = it.phase } }
    LaunchedEffect(desk.clip) { desk.clipOf(desk.clip)?.let { desk.lookPhase = it.phase } }
    val n = to.firstOrNull()
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        ConnectedToggle(ClipPhase.entries.map { it.title() }, phase.ordinal, { desk.lookPhase = ClipPhase.entries[it]; if (desk.clipOf(desk.clip)?.phase != desk.lookPhase) desk.clip = null }, Modifier.padding(horizontal = 16.dp), height = 40.dp)
        Spacer(Modifier.height(10.dp))
        if (n == null) {
            MotionHint(tr("Pick a layer in the frame to give it a ready-made animation", "Выберите слой во фрейме, чтобы дать ему готовую анимацию"))
            if (compact) LayerChips(state)
            return@Column
        }
        val looks = Looks.forLayer(n, phase).sortedByDescending { it.words && n.type == NodeType.TEXT || it.lines }
        val m = rememberTextMeasurer(8)
        var clock by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) { val a = withFrameNanos { it }; while (true) withFrameNanos { clock = (it - a) / 1_000_000f } }
        val now = desk.clipOf(desk.clip)?.look
        if (compact) {
            val list = rememberLazyListState()
            LaunchedEffect(phase, n.id) { val i = looks.indexOfFirst { it.id == now }; list.scrollToItem(max(0, i - 1)) }
            LazyRow(state = list, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(looks, key = { it.id }) { k -> LookTile(k, phase, k.id == now, { clock }, m, Modifier.width(92.dp)) { 
                    desk.addClip(k, phase)
                    // A look at it at once; then the time stands where the layer is whole and in its place
                    desk.clipOf(desk.clip)?.let { desk.preview(it.start, it.start + minOf(it.length, 2000f) + 250f, if (phase == ClipPhase.IN) it.start + it.length else it.start) }
                } }
            }
        } else BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            val cols = (maxWidth / 92.dp).toInt().coerceIn(2, 6)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                looks.chunked(cols).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        line.forEach { k -> LookTile(k, phase, k.id == now, { clock }, m, Modifier.weight(1f)) { desk.addClip(k, phase) } }
                        repeat(cols - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        val c = desk.clipOf(desk.clip)
        if (c != null) { Spacer(Modifier.height(8.dp)); ClipSettings(state, c) }
        else {
            val mine = n.motion?.clips.orEmpty().filter { it.phase == phase }
            if (mine.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(mine, key = { it.id }) { k -> TonalChip(false, { Haptics.play(Haptic.TICK); desk.clip = ClipRef(n.id, k.id); desk.keys = emptySet() }, { Text((Looks.of(k.look)?.title?.invoke() ?: k.look) + " · " + desk.line.say(k.start)) }) }
                }
            }
        }
    }
}

@Composable
private fun LookTile(k: Look, phase: ClipPhase, on: Boolean, clock: () -> Float, m: TextMeasurer, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val e = app.maket.ui.theme.isExpressive
    val bg by animateColorAsState(if (on) colors.secondaryContainer else colors.surfaceContainerHighest, app.maket.ui.Motion.effects(), label = "l")
    val ink = if (on) colors.onSecondaryContainer else colors.primary
    val style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
    val c = remember(k, phase) { k.clip(phase, 0f, null).copy(by = k.by, length = k.length) }
    Column(modifier.clip(app.maket.ui.theme.rounded(18.dp, 12.dp)).background(bg).clickable(onClick = onClick).semantics { contentDescription = k.title() }, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().height(if (e) 56.dp else 52.dp)) {
            val whole = k.length + (if (phase == ClipPhase.LOOP) 250f else 700f)
            val p = ((clock() % whole) / k.length).coerceIn(0f, 1f)
            val frame = Rect(0f, 0f, size.width, size.height)
            clipRect {
                if (k.words) {
                    val bits = (if (k.by == ClipBy.WORD) listOf("Аа", "Бб") else if (k.by == ClipBy.LINE) listOf("———", "——") else listOf("А", "б", "в", "г")).map { m.measure(it, style) }
                    val gap = (if (k.by == ClipBy.LETTER) 1.dp else 6.dp).toPx()
                    val lines = k.by == ClipBy.LINE
                    var x = (size.width - (if (lines) bits.maxOf { it.size.width }.toFloat() else bits.sumOf { it.size.width } + gap * (bits.size - 1))) / 2f
                    bits.forEachIndexed { i, l ->
                        val top = if (lines) size.height / 2f - l.size.height * 0.75f + i * l.size.height * 0.55f else (size.height - l.size.height) / 2f
                        val box = Rect(x, top, x + l.size.width, top + l.size.height)
                        val q = c.partAt(p, i, bits.size); val f = Fx(); if (q >= 0f) c.put(q, f, Stage(box, frame, true))
                        act(f, box) { a -> if (lines) drawRoundRect(ink, Offset(box.left, box.center.y), Size(box.width, 6.dp.toPx()), CornerRadius(3.dp.toPx()), alpha = a) else drawText(l, ink, box.topLeft, alpha = a) }
                        if (!lines) x += l.size.width + gap
                    }
                } else if (k.lines) {
                    val w = size.width * 0.5f; val h = size.height * 0.36f; val o = Offset((size.width - w) / 2f, (size.height - h) / 2f)
                    val line = Path().apply { moveTo(o.x, o.y + h); cubicTo(o.x + w * 0.3f, o.y - h * 0.6f, o.x + w * 0.55f, o.y + h * 1.7f, o.x + w, o.y) }
                    val f = Fx(); c.put(p, f, Stage(Rect(o, Size(w, h)), frame))
                    drawPath(f.trim?.let { line.trimmed(app.maket.model.Trim(it.first, it.second)).path } ?: line, ink, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                } else {
                    val s = 22.dp.toPx(); val box = Rect((size.width - s) / 2f, (size.height - s) / 2f, (size.width + s) / 2f, (size.height + s) / 2f)
                    val f = Fx(); c.put(p, f, Stage(box, frame))
                    // (a small thing goes a small way)
                    if (k.id != "slide") { f.dx *= 0.45f; f.dy *= 0.45f }
                    act(f, box) { a -> drawRoundRect(ink, box.topLeft, box.size, CornerRadius(6.dp.toPx()), alpha = a) }
                }
            }
        }
        val words = k.title()
        Text(
            words, Modifier.fillMaxWidth().heightIn(min = 32.dp).padding(start = 4.dp, end = 4.dp, bottom = 8.dp), style = MaterialTheme.typography.labelMedium, color = if (on) colors.onSecondaryContainer else colors.onSurface,
            textAlign = TextAlign.Center, maxLines = 2, lineHeight = 15.sp,
        )
    }
}

/** Draws something in [box] as [f] has it. */
private fun DrawScope.act(f: Fx, box: Rect, draw: DrawScope.(Float) -> Unit) {
    val a = (f.alpha * (1f - f.blur / 40f)).coerceIn(0f, 1f)
    val at = if (f.px >= 0f) Offset(box.left + box.width * f.px, box.top + box.height * f.py) else box.center
    val sx = f.sx * cos(f.tiltY * PI.toFloat() / 180f); val sy = f.sy * cos(f.tiltX * PI.toFloat() / 180f)
    if (a <= 0.004f || abs(sx) < 0.01f || abs(sy) < 0.01f || f.r <= f.l || f.b <= f.t) return
    val g = 1f + f.blur / 60f
    withTransform({
        translate(f.dx, f.dy); rotate(f.turn, at); scale(sx * g, sy * g, at)
        if (f.l > 0f || f.t > 0f || f.r < 1f || f.b < 1f) clipRect(box.left + box.width * f.l, box.top + box.height * f.t, box.left + box.width * f.r, box.top + box.height * f.b)
    }) { draw(a) }
}

/** One ready-made animation: its time, side, strength, and what it goes over. */
@Composable
private fun ClipSettings(state: EditorState, c: MotionClip) {
    val desk = state.motion; val r = desk.clip ?: return
    val look = Looks.of(c.look) ?: return
    val n = state.restMap[r.node] ?: return
    fun set(key: String, f: (MotionClip) -> MotionClip) = desk.editClip(r, "motion-clip-$key", f)
    Column(Modifier.fillMaxWidth()) {
        SetRow(tr("Time", "Время")) {
            NumberField(tr("from", "от"), (c.start / 1000f).neat(2), { v -> set("start") { it.copy(start = max(0f, v * 1000f)) } }, Modifier.weight(1f), min = 0f, step = 0.05f, suffix = tr("s", "с"))
            NumberField(tr("to", "до"), ((c.start + c.length) / 1000f).neat(2), { v -> set("length") { it.copy(length = max(50f, v * 1000f - it.start)) } }, Modifier.weight(1f), min = (c.start / 1000f).neat(2) + 0.05f, step = 0.05f, suffix = tr("s", "с"))
        }
        if (c.phase == ClipPhase.LOOP) SetRow(tr("Times", "Повторов")) { NumberField("×", c.times.toFloat(), { v -> set("times") { it.copy(times = v.roundToInt().coerceIn(1, 200)) } }, Modifier.weight(1f), min = 1f, max = 200f) }
        if (look.sided) SetRow(if (c.phase == ClipPhase.OUT) tr("Goes", "Уходит") else tr("Comes from", "Откуда")) {
            val sides = listOf(2 to (Icons.AutoMirrored.Outlined.ArrowBack to tr("Left", "Слева")), 3 to (Icons.AutoMirrored.Outlined.ArrowForward to tr("Right", "Справа")), 1 to (Icons.Outlined.ArrowUpward to tr("Above", "Сверху")), 0 to (Icons.Outlined.ArrowDownward to tr("Below", "Снизу")))
            ConnectedIcons(sides.map { (d, x) -> ConnectedIcon(x.first, x.second, selected = c.dir == d, onClick = { set("dir") { it.copy(dir = d) } }) }, Modifier.weight(1f), height = 40.dp)
        }
        if (look.id !in PLAIN) SetRow(tr("Strength", "Сила")) { NumberField("", (c.amount * 100f).roundToInt().toFloat(), { v -> set("amount") { it.copy(amount = v / 100f) } }, Modifier.weight(1f), min = 5f, max = 400f, step = 5f, suffix = "%") }
        val ways = buildList {
            add(ClipBy.LAYER to tr("Whole", "Целиком"))
            if (n.type == NodeType.TEXT) { add(ClipBy.LETTER to tr("Letters", "Буквы")); add(ClipBy.WORD to tr("Words", "Слова")); add(ClipBy.LINE to tr("Lines", "Строки")) }
            else if (n.isContainer) add(ClipBy.CHILD to tr("Layers inside", "Слои внутри"))
        }
        if (ways.size > 1 && look.id != "draw") {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { ConnectedToggle(ways.map { it.second }, ways.indexOfFirst { it.first == c.by }.coerceAtLeast(0), { i -> set("by") { it.copy(by = ways[i].first) } }, height = 40.dp) }
            if (c.by != ClipBy.LAYER) {
                val orders = listOf(ClipOrder.FORWARD to tr("In order", "По порядку"), ClipOrder.BACKWARD to tr("Backward", "С конца"), ClipOrder.CENTER to tr("From the middle", "От центра"), ClipOrder.RANDOM to tr("At random", "Вразброс"))
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(orders, key = { it.first }) { (o, t) -> TonalChip(c.order == o, { Haptics.play(Haptic.TICK); set("order") { it.copy(order = o) } }, { Text(t) }) }
                }
                if (look.id != "type") SetRow(tr("Overlap", "Наложение")) { NumberField("", (c.overlap * 100f).roundToInt().toFloat(), { v -> set("overlap") { it.copy(overlap = v / 100f) } }, Modifier.weight(1f), min = 0f, max = 100f, step = 5f, suffix = "%") }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            EaseChip(c.ease, Modifier.weight(1f, fill = false)) { desk.goInto(MotionPane.EASE) }
            Spacer(Modifier.weight(0.01f))
            TipIconButton(Icons.Outlined.ContentCopy, tr("Copy", "Копировать"), { desk.copy() }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            TipIconButton(Icons.Outlined.Delete, tr("Delete", "Удалить"), { desk.removeClip(r) }, tint = MaterialTheme.colorScheme.error)
        }
    }
}

/** Looks with nothing to make stronger. */
private val PLAIN = setOf("fade", "wipe", "stretch", "draw", "type", "rotate", "turn3d")

@Composable
internal fun SetRow(title: String, content: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(title, Modifier.width(112.dp).padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium)
    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = content)
}

// ------------------------------------------------------------------ curves

/** Curves by short names: they stand on small buttons. */
internal fun Ease.title(): String = if (hold) tr("Hold", "Удержание") else when (kind) {
    ProtoEasing.LINEAR -> tr("Linear", "Линейно"); ProtoEasing.EASE_IN -> tr("Ease in", "Разгон"); ProtoEasing.EASE_OUT -> tr("Ease out", "Торможение"); ProtoEasing.EASE_IN_OUT -> tr("Smooth", "Плавно")
    ProtoEasing.EASE_IN_BACK -> tr("Wind-up", "С замахом"); ProtoEasing.EASE_OUT_BACK -> tr("Overshoot", "С перелётом"); ProtoEasing.EASE_IN_OUT_BACK -> tr("Both ways", "Замах и перелёт"); ProtoEasing.CUSTOM_BEZIER -> tr("Own curve", "Своя кривая")
    ProtoEasing.GENTLE -> tr("Soft spring", "Мягкая пружина"); ProtoEasing.QUICK -> tr("Quick spring", "Быстрая пружина"); ProtoEasing.BOUNCY -> tr("Bouncy spring", "Упругая пружина"); ProtoEasing.SLOW -> tr("Slow spring", "Медленная пружина"); ProtoEasing.CUSTOM_SPRING -> tr("Own spring", "Своя пружина")
}

/** The curve of what is picked, on a button. */
@Composable
internal fun EaseChip(ease: Ease, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.height(40.dp).clip(app.maket.ui.theme.rounded(20.dp, 20.dp)).background(colors.surfaceContainerHighest).clickable { Haptics.play(Haptic.CLICK); onClick() }.padding(start = 10.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        EaseGlyph(ease, Modifier.size(24.dp)); Spacer(Modifier.width(8.dp))
        Text(ease.title(), style = MaterialTheme.typography.labelLarge, color = colors.onSurface, maxLines = 1)
    }
}

@Composable
internal fun EaseGlyph(ease: Ease, modifier: Modifier) {
    if (!ease.hold) { EasingGlyph(ease.kind, ease.bezier, ease.spring, modifier); return }
    val c = MaterialTheme.colorScheme.primary
    Canvas(modifier) { val a = size.minDimension * 0.15f; val z = size.width - a; drawPath(Path().apply { moveTo(a, z); lineTo(z, z); lineTo(z, a) }, c, style = Stroke(size.minDimension * 0.08f, cap = StrokeCap.Round)) }
}

private val CURVES = listOf(ProtoEasing.EASE_IN_OUT, ProtoEasing.EASE_OUT, ProtoEasing.EASE_IN, ProtoEasing.LINEAR, ProtoEasing.EASE_OUT_BACK, ProtoEasing.EASE_IN_BACK, ProtoEasing.EASE_IN_OUT_BACK, ProtoEasing.GENTLE, ProtoEasing.QUICK, ProtoEasing.BOUNCY, ProtoEasing.SLOW, ProtoEasing.CUSTOM_SPRING).map { Ease(it) } + Ease(hold = true)

/** How a value comes to the picked key: curves, springs, or a jump at the end. */
@Composable
fun MotionEase(state: EditorState, compact: Boolean) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme
    val picked = desk.pickedEase
    val now = picked ?: desk.ease
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        if (picked == null) MotionHint(tr("Pick a key or an animation: this is how it will be come to. Now it is set for new keys", "Выберите ключ или анимацию — здесь настраивается переход к ним. Сейчас это для новых ключей"), Modifier.padding(bottom = 4.dp))
        fun same(c: Ease) = c.hold == now.hold && (c.hold || c.kind == now.kind)
        fun take(c: Ease) { Haptics.play(Haptic.TICK); desk.setEase(if (c.kind == ProtoEasing.CUSTOM_SPRING) c.copy(spring = now.kind.springOf(now.spring)?.toList() ?: listOf(100f, 15f, 1f)) else c) }
        if (compact) {
            val list = rememberLazyListState()
            LaunchedEffect(picked == null) { list.scrollToItem(max(0, CURVES.indexOfFirst(::same) - 1)) }
            LazyRow(state = list, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(CURVES.size) { i -> EaseTile(CURVES[i], same(CURVES[i]), Modifier.width(96.dp)) { take(CURVES[i]) } } }
        } else BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            val cols = (maxWidth / 92.dp).toInt().coerceIn(2, 6)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { CURVES.chunked(cols).forEach { l -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { l.forEach { c -> EaseTile(c, same(c), Modifier.weight(1f)) { take(c) } }; repeat(cols - l.size) { Spacer(Modifier.weight(1f)) } } } }
        }
        Spacer(Modifier.height(12.dp))
        val spring = now.kind.springOf(now.spring)
        if (now.hold) MotionHint(tr("Stays as it is and changes at once at the key", "Остаётся как есть и меняется сразу на ключе"))
        else if (spring != null) SpringEditor(spring) { s -> desk.setEase(Ease(ProtoEasing.CUSTOM_SPRING, spring = s.toList()), "motion-spring") }
        else BezierEditor(now.kind.bezierOf(now.bezier) ?: floatArrayOf(0f, 0f, 1f, 1f), Modifier.fillMaxWidth().height(if (compact) 180.dp else 200.dp), live = true) { b -> desk.setEase(Ease(ProtoEasing.CUSTOM_BEZIER, b.toList()), "motion-bezier") }
    }
}

@Composable
private fun EaseTile(c: Ease, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (on) colors.secondaryContainer else colors.surfaceContainerHighest, app.maket.ui.Motion.effects(), label = "e")
    Column(modifier.clip(app.maket.ui.theme.rounded(18.dp, 12.dp)).background(bg).clickable(onClick = onClick).padding(top = 8.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        EaseGlyph(c, Modifier.size(32.dp))
        Spacer(Modifier.height(4.dp))
        Text(c.title(), Modifier.fillMaxWidth().heightIn(min = 30.dp).padding(horizontal = 4.dp), style = MaterialTheme.typography.labelMedium, color = if (on) colors.onSecondaryContainer else colors.onSurface, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 15.sp)
    }
}

// ------------------------------------------------------------------ the timeline's settings

@Composable
fun MotionSetup(state: EditorState, compact: Boolean) {
    val desk = state.motion; val l = desk.line; val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        SetRow(tr("Lasts", "Длится")) {
            NumberField("", if (l.inFrames) (l.length * l.fps / 1000f).roundToInt().toFloat() else (l.length / 1000f).neat(2), { v -> desk.setLine("motion-length") { it.copy(length = (if (it.inFrames) v * 1000f / it.fps else v * 1000f).coerceIn(100f, MotionDesk.MAX)) } }, Modifier.weight(1f), min = 0.1f, max = 100000f, step = if (l.inFrames) 1f else 0.1f, suffix = if (l.inFrames) tr("f", "к") else tr("s", "с"))
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            val loops = listOf(MotionLoop.ONCE to tr("Once", "Один раз"), MotionLoop.LOOP to tr("Loop", "По кругу"), MotionLoop.PINGPONG to tr("There and back", "Туда-обратно"))
            ConnectedToggle(loops.map { it.second }, loops.indexOfFirst { it.first == l.loop }, { i -> desk.setLine { it.copy(loop = loops[i].first) } }, height = 40.dp)
        }
        Text(tr("In the prototype it starts", "В прототипе запускается"), Modifier.padding(start = 16.dp, top = 8.dp, bottom = 2.dp), style = MaterialTheme.typography.bodyMedium)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            val starts = listOf(MotionStart.SCREEN to tr("With the screen", "Сразу"), MotionStart.TAP to tr("By a tap", "По нажатию"), MotionStart.ACTION to tr("By an action", "Действием"))
            ConnectedToggle(starts.map { it.second }, starts.indexOfFirst { it.first == l.start }, { i -> desk.setLine { it.copy(start = starts[i].first) } }, height = 40.dp)
        }
        Text(
            when (l.start) {
                MotionStart.SCREEN -> tr("As soon as the screen or the component shows", "Как только экран или компонент появится")
                MotionStart.TAP -> tr("A tap anywhere on the frame starts it, another stops it", "Нажатие на фрейм запускает, ещё одно — останавливает")
                MotionStart.ACTION -> tr("Only by an interaction: “Play animation” in Prototype", "Только взаимодействием «Запустить анимацию» в «Прототипе»")
            }, Modifier.padding(horizontal = 16.dp, vertical = 2.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
        )
        SetRow(tr("Grid, ms", "Сетка, мс")) {
            val grids = listOf(0f, 10f, 50f, 100f)
            ConnectedToggle(grids.map { if (it == 0f) tr("Off", "Нет") else "${it.toInt()}" }, grids.indexOf(l.grid).coerceAtLeast(0), { i -> desk.setLine { it.copy(grid = grids[i]) } }, Modifier.weight(1f), height = 40.dp)
        }
        SetRow(tr("Time in", "Время в")) {
            ConnectedToggle(listOf(tr("seconds", "секундах"), tr("frames", "кадрах")), if (l.inFrames) 1 else 0, { i -> desk.setLine { it.copy(inFrames = i == 1) } }, Modifier.weight(1f), height = 40.dp)
        }
        if (l.inFrames) SetRow(tr("Frames a second", "Кадров в секунду")) {
            val rates = listOf(24, 30, 60)
            ConnectedToggle(rates.map { "$it" }, rates.indexOf(l.fps).coerceAtLeast(0), { i -> desk.setLine { it.copy(fps = rates[i]) } }, Modifier.weight(1f), height = 40.dp)
        }
    }
}
