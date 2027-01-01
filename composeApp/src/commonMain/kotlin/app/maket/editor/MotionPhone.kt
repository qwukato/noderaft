// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.FormatColorText
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.Padding
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Polyline
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.RoundedCorner
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.ZoomOutMap
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.maket.model.ClipPhase
import app.maket.model.EffectType
import app.maket.model.FillType
import app.maket.model.Key
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.Track
import app.maket.model.Val
import app.maket.motion.Looks
import app.maket.motion.MProps
import app.maket.motion.SAME
import app.maket.motion.track
import app.maket.motion.tracks
import app.maket.motion.valueAt
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.components.DropdownMenu
import app.maket.ui.components.DropdownMenuItem
import app.maket.ui.components.LazyRow
import app.maket.ui.components.MenuLine
import app.maket.ui.components.NumberField
import app.maket.ui.components.Tip
import app.maket.ui.components.TipIconButton
import app.maket.ui.components.TonalChip
import app.maket.ui.components.lingering
import app.maket.ui.components.sheetWindow
import app.maket.ui.components.verticalScroll
import app.maket.ui.theme.isExpressive
import app.maket.ui.theme.rounded
import app.maket.ui.tr
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Motion under a finger. A layer does things: each is added from one page with all there is, and set up by its beginning and its
// end. The keys on the timeline are made by that, and are there for those who want more.

// ------------------------------------------------------------------ what a property looks like

internal fun propIcon(id: String, n: Node?): ImageVector = when (id.substringBefore('/')) {
    MProps.MOVE, MProps.X, MProps.Y -> Icons.Outlined.OpenWith; MProps.SCALE -> Icons.Outlined.ZoomOutMap; MProps.ROTATE -> Icons.Outlined.RotateRight; MProps.TILT -> Icons.Outlined.ViewInAr
    MProps.OPACITY -> Icons.Outlined.Opacity; "visible" -> Icons.Outlined.Visibility; MProps.SIZE -> Icons.Outlined.AspectRatio; MProps.RADIUS -> Icons.Outlined.RoundedCorner
    MProps.TRIM -> Icons.Outlined.Gesture; "arc" -> Icons.Outlined.DonutLarge; "star" -> Icons.Outlined.StarOutline; "font" -> Icons.Outlined.FormatSize; "text" -> Icons.Outlined.TextFields
    "layout" -> Icons.Outlined.Padding; "shape" -> Icons.Outlined.Polyline; "photo" -> Icons.Outlined.Photo; "crop" -> Icons.Outlined.Crop; "solid" -> Icons.Outlined.ViewInAr
    "fill" -> if (n?.type == NodeType.TEXT) Icons.Outlined.FormatColorText else Icons.Outlined.FormatColorFill
    "stroke" -> Icons.Outlined.BorderColor
    "effect" -> n?.effects?.getOrNull(id.substringAfter('/').toIntOrNull() ?: 0)?.type.let { if (it == EffectType.GLASS) Icons.Outlined.WaterDrop else Icons.Outlined.BlurOn }
    else -> Icons.Outlined.Tune
}

private fun num(x: Float, d: Int = 0): String { val v = x.neat(d); return if (v == v.roundToInt().toFloat()) "${v.roundToInt()}" else if (tr("en", "ru") == "ru") "$v".replace('.', ',') else "$v" }

/** What a value is, said shortly; null when it is rather shown (a colour) or can't be said. */
private fun sayVal(id: String, v: Val, n: Node): String? = when (id.substringBefore('/')) {
    MProps.MOVE -> num(n.x + v.v[0]) + "; " + num(n.y + v.v[1])
    MProps.X -> num(n.x + v.v[0]); MProps.Y -> num(n.y + v.v[0])
    MProps.SCALE -> if (abs(v.v[0] - v.v[1]) < 0.005f) num(v.v[0] * 100f) + "%" else num(v.v[0] * 100f) + " × " + num(v.v[1] * 100f) + "%"
    MProps.ROTATE -> num(n.rotation + v.v[0]) + "°"; MProps.TILT -> num(v.v[0]) + "°; " + num(v.v[1]) + "°"
    MProps.OPACITY, "star" -> num(v.v[0] * 100f) + "%"; "visible" -> if (v.v[0] > 0.5f) tr("Seen", "Виден") else tr("Hidden", "Скрыт")
    MProps.SIZE -> num(v.v[0]) + " × " + num(v.v[1]); MProps.RADIUS -> num(v.v.average().toFloat()); MProps.TRIM -> num(v.v[0] * 100f) + "–" + num(v.v[1] * 100f) + "%"
    "arc" -> num(v.v[1]) + "°"; "font", "layout", "solid" -> num(v.v[0]); "effect" -> num(v.v[2]); "stroke" -> num(v.v[0], 1)
    "fill" -> if (v.v[0] < 0.995f || v.c.isEmpty()) num(v.v[0] * 100f) + "%" else null
    "text" -> v.s?.replace('\n', ' ')
    else -> null
}

/** The colours of a value, if it is about colours. */
private fun Val.paints(id: String): List<Long> = when (id.substringBefore('/')) { "fill" -> c; "stroke" -> c.take(1); else -> emptyList() }

/** What belongs together, in the order it is offered. */
private fun groups(ids: List<String>): List<Pair<String, List<String>>> {
    val move = setOf(MProps.MOVE, MProps.X, MProps.Y, MProps.SCALE, MProps.ROTATE, MProps.TILT); val look = setOf(MProps.OPACITY, "visible", "fill", "stroke", "effect", "photo"); val words = setOf("text", "font")
    fun of(s: Set<String>) = ids.filter { it.substringBefore('/') in s }
    return listOf(
        tr("Movement", "Движение") to of(move), tr("Text", "Текст") to of(words), tr("Shape and size", "Форма и размер") to ids.filter { it.substringBefore('/') !in move + look + words }.sortedBy { if (it == "star" || it == "arc") 0 else 1 }, tr("Look", "Вид") to of(look),
    ).filter { it.second.isNotEmpty() }
}

/** What every one of the picked layers can do. */
private fun canDo(to: List<Node>): List<String> {
    val n = to.firstOrNull() ?: return emptyList(); val self = n.parentId == null
    return MProps.idsFor(n, self).filter { id -> to.all { m -> m === n || id in MProps.idsFor(m, self) } }
}

private fun does(n: Node, id: String) = n.track(id)?.keys?.isNotEmpty() == true

// ------------------------------------------------------------------ small parts

/** The top of a page one has gone into: back, and what it is about. */
@Composable
internal fun PaneHead(title: String, icon: ImageVector? = null, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TipIconButton(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back", "Назад"), { Haptics.play(Haptic.CLICK); onBack() }, tint = colors.onSurfaceVariant)
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp), tint = colors.primary); Spacer(Modifier.width(8.dp)) }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}

/** The layers of the frame to choose from, when none is in hand: nothing has to be aimed at on the canvas. */
@Composable
internal fun LayerChips(state: EditorState, modifier: Modifier = Modifier) {
    val root = state.motion.rootId ?: return
    val list = state.restTree[root].orEmpty().filter { it.visible }.asReversed()
    if (list.isEmpty()) return
    LazyRow(modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list, key = { it.id }) { n ->
            TonalChip(n.id in state.selection, { Haptics.play(Haptic.TICK); state.select(n.id, false) }, { Text(n.name, Modifier.widthIn(max = 200.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) }, leadingIcon = { Icon(n.icon(), null, Modifier.size(18.dp)) })
        }
    }
}

/** The frame itself is in hand: it can do little, and mostly one of its layers is meant. */
@Composable
private fun InFrame(state: EditorState) {
    if (state.restTree[state.motion.rootId].isNullOrEmpty()) return
    GroupTitle(tr("Layers in the frame", "Слои во фрейме")); LayerChips(state)
}

@Composable
private fun GroupTitle(text: String) = Text(text, Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

/** Nothing moves yet: what to do about it. */
@Composable
internal fun PhoneEmpty(state: EditorState) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme
    val some = desk.targets().isNotEmpty()
    Column(Modifier.fillMaxSize().padding(vertical = 12.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (some) tr("Nothing moves here yet", "Здесь пока ничего не движется") else tr("Which layer will move?", "Какой слой будет двигаться?"),
            Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleMedium, color = colors.onSurface, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (some) tr("Choose what the layer does, then how it begins and how it ends", "Выберите, что слой будет делать, а потом — как это начнётся и чем закончится")
            else tr("Tap it on the canvas or choose it here", "Нажмите на него на холсте или выберите здесь"),
            Modifier.padding(horizontal = 32.dp), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        if (!some) LayerChips(state)
        else androidx.compose.material3.Button({ Haptics.play(Haptic.CLICK); desk.goInto(MotionPane.ADD) }, contentPadding = PaddingValues(start = 16.dp, end = 24.dp)) {
            Icon(Icons.Outlined.Add, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Add an action", "Добавить действие"))
        }
    }
}

// ------------------------------------------------------------------ all there is to add

/** Everything the picked layer can do, on one page: ready-made animations first, then each of its properties. */
@Composable
internal fun AddPane(state: EditorState) {
    val desk = state.motion
    val to = desk.actors(); val n = to.firstOrNull()
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        PaneHead(if (to.size == 1) n!!.name else if (to.isEmpty()) tr("Which layer?", "Какой слой?") else tr("${to.size} layers", "Слоёв: ${to.size}"), n?.icon(), { desk.goBack() }) {
            if (n != null) Text(tr("Choose an action", "Выберите действие"), Modifier.padding(start = 8.dp, end = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
        }
        if (n == null) { MotionHint(tr("Tap a layer on the canvas or choose it here", "Нажмите на слой на холсте или выберите здесь")); LayerChips(state); return@Column }
        Column(Modifier.weight(1f).sheetWindow(scroll).verticalScroll(scroll).padding(bottom = 16.dp)) {
            if (n.parentId == null) InFrame(state)
            else {
                GroupTitle(tr("Ready-made", "Готовые"))
                Tiles(ClipPhase.entries, { it }) { p, m ->
                    AddTile(p.title(), when (p) { ClipPhase.IN -> Icons.Outlined.AutoAwesome; ClipPhase.LOOP -> Icons.Outlined.Loop; ClipPhase.OUT -> Icons.Outlined.Logout }, n.motion?.clips.orEmpty().any { it.phase == p }, m) {
                        Haptics.play(Haptic.CLICK); desk.lookPhase = p; desk.keys = emptySet(); desk.clip = n.motion?.clips?.firstOrNull { it.phase == p }?.let { ClipRef(n.id, it.id) }; desk.goTo(MotionPane.LOOKS)
                    }
                }
            }
            groups(canDo(to)).forEach { (title, ids) ->
                GroupTitle(title)
                Tiles(ids, { it }) { id, m -> AddTile(propTitle(id, n), propIcon(id, n), does(n, id), m) { desk.openAct(id) } }
            }
        }
    }
}

/** Rows of equal tiles, as many in one as have room for their names. */
@Composable
private fun <T> Tiles(list: List<T>, key: (T) -> Any, tile: @Composable (T, Modifier) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
    val cols = ((maxWidth + 8.dp) / 96.dp).toInt().coerceIn(2, 6)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        list.chunked(cols).forEach { l ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { l.forEach { x -> androidx.compose.runtime.key(key(x)) { tile(x, Modifier.weight(1f)) } }; repeat(cols - l.size) { Spacer(Modifier.weight(1f)) } }
        }
    }
}

@Composable
private fun AddTile(title: String, icon: ImageVector, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.height(68.dp).clip(rounded(18.dp, 12.dp)).background(if (on) colors.secondaryContainer else colors.surfaceContainerHighest).clickable(onClick = onClick).semantics { selected = on }) {
        Column(Modifier.fillMaxSize().padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, null, Modifier.size(24.dp), tint = if (on) colors.onSecondaryContainer else colors.primary)
            Spacer(Modifier.height(4.dp))
            val ink = if (on) colors.onSecondaryContainer else colors.onSurface
            // (one long word is never broken in two: it gets a little smaller)
            if (' ' in title) Text(title, style = MaterialTheme.typography.labelMedium, color = ink, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 15.sp)
            else app.maket.ui.components.FitText(title, MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.1.sp), ink, minSize = 10.sp)
        }
        // Already done by the layer: it is opened, not made again
        if (on) Icon(Icons.Outlined.Check, tr("Added", "Добавлено"), Modifier.align(Alignment.TopEnd).padding(6.dp).size(16.dp), tint = colors.onSecondaryContainer)
    }
}

// ------------------------------------------------------------------ what a layer does

/** The layer's page: what it does already, and under it all else it could. One tap opens any of them with its beginning and its end. */
@Composable
internal fun PhoneProps(state: EditorState, onMore: () -> Unit) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme
    val to = desk.actors(); val n = to.firstOrNull()
    if (n == null) { Column(Modifier.padding(vertical = 8.dp)) { MotionHint(tr("Tap a layer on the canvas or choose it here", "Нажмите на слой на холсте или выберите здесь")); LayerChips(state) }; return }
    val can = canDo(to); val mine = can.filter { does(n, it) }; val clips = n.motion?.clips.orEmpty().sortedBy { it.start }
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        if (n.parentId == null) InFrame(state)
        if (mine.isNotEmpty() || clips.isNotEmpty()) {
            GroupTitle(tr("Animated", "Анимировано"))
            clips.forEach { c ->
                androidx.compose.runtime.key(c.id) {
                    PropItem(Looks.of(c.look)?.title?.invoke() ?: c.look, Icons.Outlined.AutoAwesome, c.phase.title() + " · " + during(state, c.start, c.start + c.length), true) { Haptics.play(Haptic.CLICK); desk.keys = emptySet(); desk.clip = ClipRef(n.id, c.id); desk.goTo(MotionPane.LOOKS) }
                }
            }
            mine.forEach { id ->
                androidx.compose.runtime.key(id) {
                    val ks = n.track(id)!!.keys
                    PropItem(propTitle(id, n), propIcon(id, n), during(state, ks.first().t, ks.last().t), true, way(id, ks, n)) { desk.openAct(id) }
                }
            }
        }
        groups(can - mine.toSet()).forEach { (title, ids) ->
            GroupTitle(title)
            ids.forEach { id -> androidx.compose.runtime.key(id) { PropItem(propTitle(id, n), propIcon(id, n), null, false, n.valueAt(id, desk.time)?.let { v -> { Value(id, v, n) } }) { desk.openAct(id) } } }
        }
        if (n.parentId != null && to.size == 1) { HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = colors.outlineVariant); OriginRow(state, n) }
        Row(
            Modifier.padding(horizontal = 8.dp).fillMaxWidth().heightIn(min = 56.dp).clip(rounded(16.dp, 8.dp)).clickable { Haptics.play(Haptic.CLICK); onMore() }.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { Icon(Icons.Outlined.Tune, null, Modifier.size(24.dp), tint = colors.primary); Spacer(Modifier.width(16.dp)); Text(tr("All properties of the layer", "Все свойства слоя"), style = MaterialTheme.typography.labelLarge, color = colors.primary) }
    }
}

private fun during(state: EditorState, a: Float, b: Float): String = state.motion.line.let { l -> if (b - a < 1f) l.say(a) else l.say(a, unit = false) + " – " + l.say(b) }

/** From what to what it goes. */
private fun way(id: String, ks: List<Key>, n: Node): @Composable () -> Unit = {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Value(id, ks.first().at, n)
        if (ks.size > 1) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant); Value(id, ks.last().at, n) }
    }
}

@Composable
private fun Value(id: String, v: Val, n: Node, ink: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val say = sayVal(id, v, n); val c = v.paints(id)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (c.isNotEmpty()) Dot(if (c.size > 1) FillType.LINEAR else FillType.SOLID, c, 18.dp)
        if (say != null) Text(say, Modifier.widthIn(max = 110.dp), style = MaterialTheme.typography.bodyMedium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** One thing a layer does (from what to what, and when), or could do (what it is now, and a plus). */
@Composable
private fun PropItem(title: String, icon: ImageVector, under: String?, on: Boolean, value: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (on) 60.dp else 52.dp).clickable(onClick = onClick).padding(start = 16.dp, end = 16.dp).semantics { selected = on },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (on) Box(Modifier.size(40.dp).clip(CircleShape).background(colors.secondaryContainer), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp), tint = colors.onSecondaryContainer) }
        else Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(22.dp), tint = colors.onSurfaceVariant) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            if (under != null) Text(under, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        value?.invoke()
        if (!on) { Spacer(Modifier.width(12.dp)); Icon(Icons.Outlined.Add, tr("Animate", "Анимировать"), Modifier.size(24.dp), tint = colors.primary) }
    }
}

// ------------------------------------------------------------------ one action

/** One thing a layer does: how it begins, how it ends, when, and how smoothly. What is changed goes to the step in hand. */
@Composable
internal fun ActionPane(state: EditorState) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme
    val id = lingering(desk.act) ?: return
    val to = lingering(desk.actors().ifEmpty { null }) ?: return
    val n = to.first()
    val ks = n.track(id)?.keys.orEmpty()
    // (undone, or deleted elsewhere: there is nothing to set up)
    LaunchedEffect(desk.act, ks.isEmpty()) { if (desk.act != null && ks.isEmpty()) desk.dropAct() }
    val at = ks.indexOfFirst { abs(it.t - desk.time) < SAME }
    var color by remember { mutableStateOf<ColorTarget?>(null) }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        PaneHead(propTitle(id, n), propIcon(id, n), { desk.goBack() }) { TipIconButton(Icons.Outlined.Delete, tr("Delete the action", "Удалить действие"), { desk.removeAct() }, tint = colors.error) }
        Column(Modifier.weight(1f).sheetWindow(scroll).verticalScroll(scroll).padding(bottom = 12.dp)) {
            if (ks.isEmpty()) return@Column
            Steps(state, id, ks, at, n)
            Spacer(Modifier.height(4.dp))
            val scale = scaleOf(id, n)
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (scale != null) {
                    val v = n.valueAt(id, desk.time)?.let { scale.get(it) } ?: 0f
                    val focus = androidx.compose.ui.platform.LocalFocusManager.current
                    Slider(
                        v.coerceIn(scale.range.start, scale.range.endInclusive), { x ->
                            if (app.maket.ui.components.Typing.on) focus.clearFocus()
                            // Round places hold the finger a little
                            val reach = (scale.range.endInclusive - scale.range.start) * 0.014f
                            val stop = scale.stops.firstOrNull { abs(x - it) < reach }; val nv = stop ?: x.roundToInt().toFloat()
                            if (nv != v) { if (stop != null) Haptics.play(Haptic.TICK); desk.set(to.map { it.id }, id, "motion-$id-slide") { scale.put(it, nv) } }
                        }, Modifier.weight(1f).semantics { contentDescription = propTitle(id, n) }, valueRange = scale.range,
                    )
                    Row(Modifier.width(if (id == MProps.SCALE) 136.dp else 92.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { PropFields(state, to, n, id, wide = true) { color = it } }
                } else PropFields(state, to, n, id, wide = true) { color = it }
            }
            val hint = if (at < 0) tr("Between two steps: a change here makes one more", "Между шагами: если здесь что-то изменить, появится ещё один") else when (id) {
                MProps.MOVE -> tr("Drag the layer on the canvas or type a place", "Перетащите слой на холсте или введите числа")
                MProps.ROTATE -> tr("Turn the layer on the canvas or move the slider", "Поверните слой на холсте или двигайте ползунок")
                MProps.SCALE, MProps.SIZE -> tr("Pull the layer’s corner on the canvas or set it here", "Потяните слой за угол на холсте или задайте здесь")
                "photo", "crop" -> tr("Change the photo in the layer’s properties", "Измените фото в свойствах слоя")
                else -> null
            }
            if (hint != null) Text(hint, Modifier.padding(horizontal = 16.dp, vertical = 2.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            val quick = if (ks.size == 2) quickWays(id, n, desk.root) else emptyList()
            if (quick.isNotEmpty()) LazyRow(Modifier.fillMaxWidth().padding(top = 6.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(quick, key = { it.name }) { q -> TonalChip(q.on(n, ks), { desk.setEnds { x -> q.ends(x) } }, { Text(q.name) }) }
            }
            if (ks.size > 2 && at >= 0) Row(Modifier.padding(start = 16.dp, top = 6.dp)) {
                TonalChip(false, { desk.keys = emptySet(); desk.pickStep(ks[at].t); desk.deleteKeys(); desk.actKeys.minByOrNull { abs(it.t - ks[at].t) }?.let { desk.pickStep(it.t) } }, { Text(tr("Remove this step", "Убрать этот шаг")) }, leadingIcon = { Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp)) })
            }
            Spacer(Modifier.height(4.dp))
            SetRow(tr("Time", "Время")) {
                val a = ks.first().t; val b = ks.last().t; val s = tr("s", "с")
                NumberField(tr("from", "от"), (a / 1000f).neat(2), { v -> desk.placeAct(v * 1000f, b + v * 1000f - a) }, Modifier.weight(1f), min = 0f, step = 0.1f, suffix = s)
                if (ks.size > 1) NumberField(tr("to", "до"), (b / 1000f).neat(2), { v -> desk.placeAct(a, v * 1000f) }, Modifier.weight(1f), min = a / 1000f + 0.05f, step = 0.1f, suffix = s)
            }
            if (ks.size > 1) SetRow(tr("Curve", "Плавность")) {
                val k = ks[if (at > 0) at else 1]
                EaseChip(k.ease) { desk.keys = to.mapNotNullTo(HashSet()) { x -> x.track(id)?.keys?.firstOrNull { abs(it.t - k.t) < SAME }?.let { KeyRef(x.id, id, it.t) } }; desk.goInto(MotionPane.EASE) }
            }
        }
    }
    ColorPickerFor(state, color, compact = true) { color = null }
}

/** The steps of an action side by side: the beginning, the end, and those between; the one in hand stands out. */
@Composable
private fun Steps(state: EditorState, id: String, ks: List<Key>, at: Int, n: Node) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme
    val list = rememberLazyListState()
    LaunchedEffect(at, ks.size) { if (at >= 0 && ks.size > 2) list.animateScrollToItem(max(0, at - 1)) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val arrow = 24.dp; val add = 48.dp
        val two = (maxWidth - 32.dp - add - 4.dp - arrow) / 2
        val w = if (ks.size <= 2) two else max(104f, ((maxWidth - 32.dp - add) / ks.size - arrow).value).dp
        LazyRow(Modifier.fillMaxWidth(), state = list, contentPadding = PaddingValues(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            itemsIndexed(ks, key = { i, _ -> i }) { i, k ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (i > 0) Box(Modifier.width(arrow), contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant) }
                    StepCell(if (i == 0) tr("Start", "Начало") else if (i == ks.lastIndex) tr("End", "Конец") else tr("Step ${i + 1}", "Шаг ${i + 1}"), i == at, Modifier.width(w), { Value(id, k.at, n, it) }) { Haptics.play(Haptic.TICK); desk.pickStep(k.t) }
                }
            }
            if (ks.size == 1) item(key = "end") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(arrow), contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant) }
                    StepCell(tr("End", "Конец"), false, Modifier.width(w), { Text(tr("Add", "Добавить"), style = MaterialTheme.typography.bodyMedium, color = colors.primary) }) { desk.addStep() }
                }
            } else item(key = "add") { Box(Modifier.padding(start = 4.dp)) { TipIconButton(Icons.Outlined.Add, tr("One more step", "Ещё один шаг"), { desk.addStep() }, tint = colors.primary) } }
        }
    }
}

@Composable
private fun StepCell(title: String, on: Boolean, modifier: Modifier, value: @Composable (androidx.compose.ui.graphics.Color) -> Unit, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme; val e = isExpressive
    val bg by animateColorAsState(if (on) colors.primary else colors.surfaceContainerHighest, Motion.effects(), label = "step")
    val fg by animateColorAsState(if (on) colors.onPrimary else colors.onSurface, Motion.effects(), label = "stepf")
    val r by androidx.compose.animation.core.animateDpAsState(if (!e) 12.dp else if (on) 28.dp else 16.dp, Motion.fastSpatial(), label = "stepr")
    Column(
        modifier.height(56.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(r)).background(bg).clickable(onClick = onClick).padding(horizontal = 8.dp).semantics { selected = on; contentDescription = title },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = fg, maxLines = 1, softWrap = false)
        value(if (on) colors.onPrimary else colors.onSurfaceVariant)
    }
}

// ------------------------------------------------------------------ numbers that go along a line

private class Scale(val range: ClosedFloatingPointRange<Float>, val stops: List<Float>, val get: (Val) -> Float, val put: (Val, Float) -> Val)

/** A property with one number that matters: where a slider for it ends. */
private fun scaleOf(id: String, n: Node): Scale? {
    fun first(range: ClosedFloatingPointRange<Float>, stops: List<Float>, k: Float = 1f, i: Int = 0) = Scale(range, stops, { it.v[i] * k }, { v, x -> v.copy(v = v.v.mapIndexed { j, a -> if (j == i) x / k else a }) })
    return when (id.substringBefore('/')) {
        MProps.ROTATE -> Scale(-360f..360f, (-4..4).map { it * 90f }, { n.rotation + it.v[0] }, { v, x -> v.copy(v = listOf(x - n.rotation)) })
        MProps.SCALE -> Scale(0f..300f, listOf(0f, 50f, 100f, 200f, 300f), { (it.v[0] + it.v[1]) * 50f }, { v, x ->
            // (a layer stretched one way stays as stretched)
            val now = (v.v[0] + v.v[1]) * 50f; if (now < 0.5f || abs(v.v[0] - v.v[1]) < 0.001f) v.copy(v = listOf(x / 100f, x / 100f)) else v.copy(v = v.v.map { it * x / now })
        })
        MProps.OPACITY -> first(0f..100f, listOf(0f, 50f, 100f), 100f); "star" -> first(1f..100f, listOf(50f), 100f)
        MProps.RADIUS -> Scale(0f..max(8f, min(n.w, n.h) / 2f), listOf(0f), { it.v.average().toFloat() }, { v, x -> v.copy(v = v.v.map { x }) })
        else -> null
    }
}

// ------------------------------------------------------------------ the usual ways, by one tap

private class Quick(val name: String, val ends: (Node) -> Pair<Val, Val>?) {
    fun on(n: Node, ks: List<Key>): Boolean = ends(n)?.let { (a, b) -> a.near(ks.first().at) && b.near(ks.last().at) } == true
    private fun Val.near(o: Val) = v.size == o.v.size && v.indices.all { abs(v[it] - o.v[it]) < 0.01f } && c == o.c && s == o.s
}

/** What is mostly wanted of a property; the other end is always the layer as it is designed. */
private fun quickWays(id: String, n: Node, root: Node?): List<Quick> {
    /** As designed, and the same with its [i]th number being [x]. */
    fun q(name: String, out: Boolean = false, other: (Node, Val) -> Val) = Quick(name) { m -> MProps.of(id)?.let { it.rest ?: it.get(m) }?.let { d -> if (out) d to other(m, d) else other(m, d) to d } }
    fun Val.at(i: Int, x: Float) = copy(v = v.mapIndexed { k, a -> if (k == i) x else a })
    return when (id.substringBefore('/')) {
        MProps.MOVE -> if (root == null) emptyList() else listOf(
            q(tr("From the left", "Слева")) { m, _ -> Val(listOf(root.x - m.x - m.w, 0f)) }, q(tr("From the right", "Справа")) { m, _ -> Val(listOf(root.x + root.w - m.x, 0f)) },
            q(tr("From above", "Сверху")) { m, _ -> Val(listOf(0f, root.y - m.y - m.h)) }, q(tr("From below", "Снизу")) { m, _ -> Val(listOf(0f, root.y + root.h - m.y)) },
        )
        MProps.ROTATE -> listOf(q(tr("Full turn", "Полный оборот"), true) { _, _ -> Val(listOf(360f)) }, q(tr("Half a turn", "Пол-оборота"), true) { _, _ -> Val(listOf(180f)) }, q(tr("The other way", "В другую сторону"), true) { _, _ -> Val(listOf(-360f)) })
        MProps.SCALE -> listOf(q(tr("From nothing", "Из точки")) { _, _ -> Val(listOf(0f, 0f)) }, q(tr("Grow", "Вырасти"), true) { _, _ -> Val(listOf(1.5f, 1.5f)) }, q(tr("To nothing", "В точку"), true) { _, _ -> Val(listOf(0f, 0f)) })
        MProps.TILT -> listOf(q(tr("Turn around", "Вокруг себя"), true) { _, d -> d.at(1, d.v[1] + 360f) }, q(tr("Somersault", "Кувырок"), true) { _, d -> d.at(0, d.v[0] + 360f) })
        MProps.OPACITY -> listOf(q(tr("Appear", "Появиться")) { _, d -> d.at(0, 0f) }, q(tr("Vanish", "Исчезнуть"), true) { _, d -> d.at(0, 0f) })
        "visible" -> listOf(q(tr("Show", "Показать")) { _, d -> d.at(0, 0f) }, q(tr("Hide", "Спрятать"), true) { _, d -> d.at(0, 0f) })
        MProps.SIZE -> listOf(q(tr("Open sideways", "Раскрыть вширь")) { _, d -> d.at(0, 0f) }, q(tr("Open down", "Раскрыть вниз")) { _, d -> d.at(1, 0f) }).let { if (n.type == NodeType.TEXT) emptyList() else it }
        MProps.RADIUS -> listOf(q(tr("Round off", "Скруглить"), true) { m, d -> d.copy(v = d.v.map { min(m.w, m.h) / 2f }) }, q(tr("Sharpen", "Сделать острым"), true) { _, d -> d.copy(v = d.v.map { 0f }) })
        MProps.TRIM -> listOf(q(tr("Draw", "Нарисовать")) { _, d -> d.at(1, d.v[0]) }, q(tr("Wipe", "Стереть"), true) { _, d -> d.at(0, d.v[1]) })
        "arc" -> listOf(q(tr("Fill up", "Заполнить")) { _, d -> d.at(1, 0f) }, q(tr("Run out", "Опустошить"), true) { _, d -> d.at(1, 0f) })
        "star" -> listOf(q(tr("Rays come out", "Выпустить лучи")) { _, d -> d.at(0, 1f) }, q(tr("Rays go in", "Спрятать лучи"), true) { _, d -> d.at(0, 1f) }, q(tr("Thinner", "Заострить"), true) { _, d -> d.at(0, d.v[0] * 0.35f) })
        "font" -> listOf(q(tr("Grow", "Вырасти"), true) { _, d -> d.at(0, d.v[0] * 1.5f) }, q(tr("Shrink", "Уменьшиться"), true) { _, d -> d.at(0, d.v[0] * 0.6f) })
        "stroke" -> listOf(q(tr("Appear", "Появиться")) { _, d -> d.at(0, 0f) }, q(tr("Vanish", "Исчезнуть"), true) { _, d -> d.at(0, 0f) })
        "effect" -> listOf(q(tr("Appear", "Появиться")) { _, d -> d.at(2, 0f) }, q(tr("Vanish", "Исчезнуть"), true) { _, d -> d.at(2, 0f) })
        "layout" -> listOf(q(tr("Move apart", "Раздвинуть")) { _, d -> d.at(0, 0f) })
        else -> emptyList()
    }
}

// ------------------------------------------------------------------ held on the timeline

/** A layer held on the timeline: all it does, at once. */
@Composable
internal fun LayerMenu(state: EditorState, id: String, open: Boolean, atPoint: Boolean, onClose: () -> Unit) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme
    DropdownMenu(open, onClose, atPoint = atPoint) {
        val n = lingering(state.restMap[id]) ?: return@DropdownMenu
        val moves = n.tracks.isNotEmpty() || !n.motion?.clips.isNullOrEmpty()
        fun ids() = if (id in state.selection) state.selection.toList() else listOf(id)
        @Composable fun row(icon: ImageVector, text: String, enabled: Boolean = true, red: Boolean = false, f: () -> Unit) = DropdownMenuItem(
            { Text(text, color = if (red && enabled) colors.error else androidx.compose.ui.graphics.Color.Unspecified) }, { onClose(); f() }, enabled = enabled,
            leadingIcon = { if (red && enabled) Icon(icon, null, tint = colors.error) else Icon(icon, null) },
        )
        Text(n.name, Modifier.widthIn(max = 260.dp).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp), style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        row(Icons.Outlined.Add, tr("Add an action", "Добавить действие")) { Haptics.play(Haptic.CLICK); desk.goInto(MotionPane.ADD) }
        MenuLine()
        row(Icons.Outlined.ContentCopy, tr("Copy the animation", "Копировать анимацию"), moves) { desk.copyAll() }
        row(Icons.Outlined.ContentPaste, tr("Paste the animation", "Вставить анимацию"), desk.canPaste && n.parentId != null) { desk.paste() }
        row(Icons.Outlined.SwapHoriz, tr("Play backwards", "Развернуть наоборот"), moves) { desk.reverse(ids()) }
        row(Icons.Outlined.Schedule, tr("Start at this moment", "Начать с этого момента"), moves) { desk.startHere(ids()) }
        MenuLine()
        row(Icons.Outlined.Delete, tr("Delete the animation", "Удалить анимацию"), moves, red = true) { desk.clear(ids()) }
    }
}

// ------------------------------------------------------------------ the first time

/** Here for the first time: three short steps, one after another, each done by hand. Over when the first animation has been played. */
@Composable
fun MotionCoach(state: EditorState, onDone: () -> Unit) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme; val density = LocalDensity.current
    val moves = desk.root != null && desk.rows().any { it.tracks.isNotEmpty() || !it.motion?.clips.isNullOrEmpty() }
    val step = if (moves) 2 else if (desk.targets().isNotEmpty()) 1 else 0
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(desk.playing, step) { if (desk.playing && !desk.isPeek && step == 2) done() }
    val ready = moves && desk.act == null && desk.rows().none { it.tracks.isNotEmpty() }
    Surface(shape = app.maket.ui.theme.floatingCardShape(), color = app.maket.ui.theme.chromeColor(), shadowElevation = 3.dp, modifier = Modifier.widthIn(max = 520.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            AnimatedContent(step, Modifier.weight(1f), transitionSpec = { paneMove(if (targetState >= initialState) 1 else -1, density) }, label = "coach") { i ->
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(colors.primaryContainer), contentAlignment = Alignment.Center) { Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = colors.onPrimaryContainer) }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        when (i) {
                            0 -> tr("Tap the layer that will move", "Нажмите на слой, который будет двигаться")
                            1 -> tr("Press + below and choose what it does", "Нажмите «+» внизу и выберите, что он будет делать")
                            else -> if (ready) tr("Now press play", "Теперь нажмите на воспроизведение") else tr("Set “Start” and “End”, then press play", "Настройте «Начало» и «Конец» и запустите")
                        }, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface,
                    )
                }
            }
            TipIconButton(Icons.Outlined.Close, tr("Got it", "Понятно"), { Haptics.play(Haptic.CLICK); onDone() }, tint = colors.onSurfaceVariant)
        }
    }
}

/**
 * From one page to the next beside it, as Material has it for tabs (shared axis X): the old one goes 30 dp away and is gone in the
 * first 90 ms, the new one comes from 30 dp the other side.
 */
internal fun paneMove(dir: Int, density: androidx.compose.ui.unit.Density): androidx.compose.animation.ContentTransform {
    val d = with(density) { 30.dp.roundToPx() }
    val inE = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f); val outE = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    return androidx.compose.animation.ContentTransform(
        slideInHorizontally(androidx.compose.animation.core.tween(300, easing = inE)) { d * dir } + fadeIn(androidx.compose.animation.core.tween(210, delayMillis = 90, easing = androidx.compose.animation.core.LinearOutSlowInEasing)),
        slideOutHorizontally(androidx.compose.animation.core.tween(300, easing = outE)) { -d * dir } + fadeOut(androidx.compose.animation.core.tween(90, easing = androidx.compose.animation.core.FastOutLinearInEasing)),
        sizeTransform = androidx.compose.animation.SizeTransform(clip = true) { _, _ -> Motion.intSizeSmooth },
    )
}
