// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.SyncAlt
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.maket.model.MotionLoop
import app.maket.motion.Looks
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.components.ConnectedToggle
import app.maket.ui.components.Tip
import app.maket.ui.components.TipIconButton
import app.maket.ui.components.coversBottom
import app.maket.ui.components.sheetWindow
import app.maket.ui.components.verticalScroll
import app.maket.ui.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// The Motion mode's own furniture: on the phone a panel at the bottom with the time and one page under it, on the computer the
// timeline under the canvas and the rest in the side panel.

/** Keeps the time going while it plays, and the open timeline that of the picked layer. */
@Composable
fun MotionClock(state: EditorState) {
    val desk = state.motion
    if (!desk.on) return
    val scope = rememberCoroutineScope()
    LaunchedEffect(desk.playing) {
        if (!desk.playing) return@LaunchedEffect
        val hand = SoundHand(scope)
        try {
            var last = withFrameNanos { it }
            while (desk.playing) withFrameNanos { now -> hand.keep(desk.line, desk.sofar, true); desk.tick(((now - last) / 1_000_000f).coerceAtMost(100f), hand.ear); last = now }
        } finally { hand.stop() }
    }
    // Videos in the frame stand where the time stands, and go when it goes
    val films = remember(state.page.nodes, desk.rootId) { desk.films().map { it.id to it.video } }
    DisposableEffect(Unit) { onDispose { state.syncVideos() } }
    if (films.isNotEmpty()) LaunchedEffect(films) {
        state.syncVideos()
        snapshotFlow { if (desk.playing) -1f else desk.time }.conflate().collect { t -> desk.showFilms(scope, if (t < 0f) desk.playTime else t, t < 0f); delay(if (t < 0f) 0L else 50L) }
    }
    LaunchedEffect(state.selection, state.pageId) { desk.follow() }
    // A change of the design stops what plays: what is changed is what is seen
    DisposableEffect(Unit) { onDispose { desk.stop() } }
}

// ------------------------------------------------------------------ buttons

/** Play and stop. Expressive: the button changes its shape with what it does; Material 3: a filled round one. */
@Composable
private fun PlayButton(desk: MotionDesk, w: Dp, h: Dp) {
    val colors = MaterialTheme.colorScheme; val e = app.maket.ui.theme.isExpressive
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val r by animateDpAsState(if (!e) h / 2 else if (pressed) 8.dp else if (desk.playing) 14.dp else h / 2, Motion.fastSpatial(), label = "pr")
    val name = if (desk.playing) tr("Stop", "Остановить") else tr("Play", "Воспроизвести")
    Tip(name) {
        Box(
            Modifier.size(w, h).clip(RoundedCornerShape(r)).background(colors.primary).clickable(interactionSource = interaction, indication = ripple()) { desk.playOrStop() }.semantics { contentDescription = name },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(desk.playing, transitionSpec = { fadeIn(Motion.fastEffects()).togetherWith(fadeOut(Motion.fastEffects())) }, label = "pp") { on ->
                Icon(if (on) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, Modifier.size(24.dp), tint = colors.onPrimary)
            }
        }
    }
}

/** Recording: what is changed on the canvas becomes keys. */
@Composable
private fun RecordButton(desk: MotionDesk, label: Boolean) {
    val colors = MaterialTheme.colorScheme
    val on = desk.recording
    val bg by animateColorAsState(if (on) colors.errorContainer else Color.Transparent, Motion.effects(), label = "rb")
    val fg by animateColorAsState(if (on) colors.onErrorContainer else colors.onSurfaceVariant, Motion.effects(), label = "rf")
    val tip = if (on) tr("Recording: changes become keys", "Запись: изменения становятся ключами") else tr("Not recording: changes go to the design", "Запись выключена: меняется сам дизайн")
    Tip(tip) {
        Row(
            Modifier.height(40.dp).then(if (label) Modifier else Modifier.width(40.dp)).clip(CircleShape).background(bg).then(if (on) Modifier else Modifier.border(1.dp, colors.outlineVariant, CircleShape))
                .clickable { desk.recording = !on; Haptics.play(if (on) Haptic.TOGGLE_OFF else Haptic.TOGGLE_ON) }.semantics { contentDescription = tr("Record", "Запись") }.padding(horizontal = if (label) 12.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Filled.FiberManualRecord, null, Modifier.size(18.dp), tint = if (on) colors.error else colors.onSurfaceVariant)
            if (label) { Spacer(Modifier.width(8.dp)); Text(tr("Record", "Запись"), style = MaterialTheme.typography.labelLarge, color = fg) }
        }
    }
}

/** What the time is, and how long it lasts. */
@Composable
private fun TimeSay(desk: MotionDesk, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme; val l = desk.line
    val num = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
    Column(modifier.clip(MaterialTheme.shapes.small).clickable { Haptics.play(Haptic.CLICK); onClick() }.padding(horizontal = 8.dp, vertical = 4.dp)) {
        Text(l.say(desk.head), style = MaterialTheme.typography.titleMedium.merge(num), color = colors.onSurface, maxLines = 1, softWrap = false)
        Text(tr("of ", "из ") + l.say(l.length), style = MaterialTheme.typography.labelSmall.merge(num), color = colors.onSurfaceVariant, maxLines = 1, softWrap = false)
    }
}

/** Puts a picked key's or animation's actions where the pages are chosen. */
@Composable
private fun PickedBar(state: EditorState, modifier: Modifier = Modifier, tight: Boolean = false, phone: Boolean = false, onPage: () -> Unit = {}) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme
    val n = desk.keys.size; val c = desk.clipOf(desk.clip); val heard = desk.soundClip
    // (while it fades away it says what it said)
    val title = app.maket.ui.components.lingering(if (heard != null) heard.name.ifEmpty { tr("Sound", "Звук") } else if (c != null) Looks.of(c.look)?.title?.invoke() else if (n > 0) (if (n == 1) propTitle(desk.keys.first().prop, state.restMap[desk.keys.first().node]) else tr("$n keys", "Ключей: $n")) else null) ?: return
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        TipIconButton(Icons.Outlined.Close, tr("Unpick", "Снять выбор"), { Haptics.play(Haptic.TICK); if (desk.sound != null && desk.pane == MotionPane.LAYER) desk.pane = MotionPane.TIME; desk.keys = emptySet(); desk.clip = null; desk.sound = null }, tint = colors.onSurfaceVariant)
        if (!tight) Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (heard != null) TipIconButton(Icons.Outlined.Tune, tr("Sound settings", "Настройки звука"), { desk.pane = MotionPane.LAYER }, tint = if (desk.pane == MotionPane.LAYER) colors.primary else colors.onSurfaceVariant)
        else {
            // (on the phone one key or one animation is opened whole: its curve is there with the rest)
            val whole = phone && (n == 1 || c != null)
            if (!whole) desk.pickedEase?.let { EaseChip(it) { desk.goInto(MotionPane.EASE); onPage() } }
            TipIconButton(Icons.Outlined.ContentCopy, tr("Copy", "Копировать"), { desk.copy() }, tint = colors.onSurfaceVariant)
            if (whole) androidx.compose.material3.FilledTonalButton(
                { if (c != null) { Haptics.play(Haptic.CLICK); desk.goTo(MotionPane.LOOKS) } else desk.keys.singleOrNull()?.let { desk.openAct(it.prop, it.t) }; onPage() },
                Modifier.height(40.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            ) { Text(tr("Set up", "Настроить")) }
        }
        TipIconButton(Icons.Outlined.Delete, tr("Delete", "Удалить"), { desk.deleteKeys() }, tint = colors.error)
    }
}

private class Page(val pane: MotionPane, val title: String, val icon: ImageVector)

private fun pages() = listOf(
    Page(MotionPane.TIME, tr("Timeline", "Таймлайн"), Icons.Outlined.Timeline),
    Page(MotionPane.LOOKS, tr("Animations", "Анимации"), Icons.Outlined.AutoAwesome),
    Page(MotionPane.LAYER, tr("Properties", "Свойства"), Icons.Outlined.Tune),
)

// ------------------------------------------------------------------ phone

@Composable
fun MotionDock(state: EditorState, modifier: Modifier = Modifier) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme
    val e = app.maket.ui.theme.isExpressive
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val most = (with(density) { state.canvasSize.height.toDp() } * 0.5f).coerceIn(160.dp, 420.dp)
    // (on a short screen the pages give way: some of the frame has to be seen over them)
    val high = remember(state.canvasSize.width) { floatArrayOf(0f) }; high[0] = max(high[0], state.canvasSize.height)
    val room = (high[0] / density.density - 440f).coerceIn(140f, most.value)
    val usual = min(208f, room)
    // How tall what is under the ruler is: pulled by the handle, from nothing to half of the screen
    val tall = remember { Animatable(usual) }
    // (what it was left at by hand; a page that needs more room takes it while it is open)
    var own by remember { mutableFloatStateOf(usual) }
    var fitted by remember { mutableStateOf(false) }
    val pull = rememberDraggableState { d -> scope.launch { tall.snapTo((tall.value - d / density.density).coerceIn(0f, most.value)) } }
    fun settle(to: Float) { own = to; scope.launch { tall.animateTo(to, Motion.smooth()) } }
    fun land(v: Float) { settle(listOf(0f, usual, most.value).let { l -> val x = tall.value - v / density.density * 0.12f; l.minBy { abs(it - x) } }); Haptics.play(Haptic.TICK) }
    fun show() { if (own < usual / 2f) settle(usual) }
    val need = when (desk.pane) { MotionPane.ADD -> 398f; MotionPane.ACTION -> min(276f, room); MotionPane.EASE -> 340f; MotionPane.LOOKS -> if (desk.clip != null) min(276f, room) else 0f; MotionPane.SETUP -> 276f; else -> 0f }
    LaunchedEffect(need, most) {
        if (own < usual / 2f) return@LaunchedEffect
        tall.animateTo(max(own, need).coerceAtMost(most.value), Motion.smooth())
        // The frame stays in sight over a taller panel, and is as large as before over a lower one
        val r = desk.root ?: return@LaunchedEffect
        withFrameNanos { }; withFrameNanos { }
        val top = state.toScreen(androidx.compose.ui.geometry.Offset(r.x, r.y)).y; val end = state.toScreen(androidx.compose.ui.geometry.Offset(r.x, r.y + r.h)).y
        val hid = desk.pane == MotionPane.ACTION && top > 0f && end > state.canvasSize.height - desk.height
        if (hid || fitted && need == 0f) { fitted = hid; state.zoomToRect(androidx.compose.ui.geometry.Rect(r.x, r.y, r.x + r.w, r.y + r.h), 4f) }
    }
    DisposableEffect(Unit) { onDispose { desk.height = 0f } }
    Surface(
        modifier = modifier.widthIn(max = 640.dp).fillMaxWidth().onSizeChanged { desk.height = it.height.toFloat() }.coversBottom(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = app.maket.ui.theme.sheetColor(), shadowElevation = 3.dp,
    ) { app.maket.ui.theme.SheetTheme {
        Column(Modifier.navigationBarsPadding()) {
            app.maket.ui.components.SheetHandle(Modifier.draggable(pull, Orientation.Vertical, onDragStopped = { land(it) }), strip = 24.dp) { settle(if (tall.value < usual / 2f) usual else 0f) }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val small = maxWidth < 372.dp
                Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TipIconButton(Icons.Outlined.Close, tr("Leave Motion", "Выйти из моушена"), { Haptics.play(Haptic.CLICK); desk.leave() }, tint = colors.onSurfaceVariant)
                    TimeSay(desk) { desk.goInto(MotionPane.SETUP); show() }
                    Spacer(Modifier.weight(1f))
                    if (!small) TipIconButton(Icons.Outlined.SkipPrevious, tr("Previous key", "Предыдущий ключ"), { desk.jump(-1) }, Modifier.size(44.dp), tint = colors.onSurfaceVariant)
                    PlayButton(desk, if (e) 64.dp else 44.dp, 44.dp)
                    if (!small) TipIconButton(Icons.Outlined.SkipNext, tr("Next key", "Следующий ключ"), { desk.jump(1) }, Modifier.size(44.dp), tint = colors.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    RecordButton(desk, label = false)
                    val set = desk.pane == MotionPane.SETUP
                    TipIconButton(Icons.Outlined.Settings, tr("Timeline settings", "Настройки таймлайна"), { Haptics.play(Haptic.CLICK); if (set) desk.goBack() else { desk.goInto(MotionPane.SETUP); show() } }, tint = if (set) colors.primary else colors.onSurfaceVariant)
                }
            }
            // The ruler stays where it is whatever page is under it
            MotionTimeline(state, compact = true, Modifier.height(36.dp), body = false)
            Box(Modifier.fillMaxWidth().height(tall.value.coerceAtLeast(0f).dp).clipToBounds()) {
                if (tall.value > 1f) AnimatedContent(
                    desk.pane, Modifier.fillMaxSize(), transitionSpec = { paneMove(if (targetState >= initialState) 1 else -1, density) }, label = "pane",
                ) { p ->
                    if (p == MotionPane.TIME) MotionTimeline(state, compact = true, Modifier.fillMaxSize(), ruler = false)
                    else if (p == MotionPane.ADD) AddPane(state)
                    else if (p == MotionPane.ACTION) ActionPane(state)
                    else {
                        val scroll = rememberScrollState()
                        Column(Modifier.fillMaxSize()) {
                            if (p == MotionPane.EASE) PaneHead(tr("How smoothly", "Плавность"), onBack = { desk.goBack() })
                            if (p == MotionPane.SETUP) PaneHead(tr("The whole timeline", "Весь таймлайн"), onBack = { desk.goBack() })
                            Column(Modifier.weight(1f).sheetWindow(scroll).verticalScroll(scroll)) {
                                when (p) {
                                    MotionPane.LAYER -> desk.soundClip?.let { SoundSettings(state, it, title = false) } ?: PhoneProps(state) { state.openDock() }
                                    MotionPane.LOOKS -> MotionLooks(state, compact = true)
                                    MotionPane.EASE -> MotionEase(state, compact = true)
                                    else -> { MotionSave(state); MotionSetup(state, compact = true) }
                                }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = if (e) 0f else 1f))
            // Below: the pages, or what can be done with what is picked
            val picked = desk.sound != null || desk.pane == MotionPane.TIME && (desk.keys.isNotEmpty() || desk.clip != null)
            AnimatedContent(picked, Modifier.fillMaxWidth().height(64.dp), transitionSpec = { fadeIn(Motion.effects()).togetherWith(fadeOut(Motion.fastEffects())) }, label = "low", contentAlignment = Alignment.Center) { on ->
                if (on) PickedBar(state, Modifier.fillMaxSize().padding(horizontal = 4.dp), phone = true, onPage = ::show)
                else PageBar(desk, ::show)
            }
        }
    } }
}

/** The pages of the panel, and beside them what one is here for: adding something a layer does. Expressive: a connected group; Material 3: a navigation bar's items. */
@Composable
private fun PageBar(desk: MotionDesk, onPick: () -> Unit) {
    val list = pages(); val colors = MaterialTheme.colorScheme; val e = app.maket.ui.theme.isExpressive
    val at = list.indexOfFirst { it.pane == desk.pane }
    fun go(i: Int) { desk.goTo(list[i].pane); onPick() }
    Row(Modifier.fillMaxSize().padding(start = if (e) 16.dp else 0.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (e) Box(Modifier.weight(1f)) { ConnectedToggle(list.map { it.title }, at, ::go, icons = list.map { it.icon }, height = 44.dp) }
        else list.forEachIndexed { i, p ->
            val on = i == at
            val k by animateFloatAsState(if (on) 1f else 0f, Motion.fastSpatial(), label = "nav")
            val fg by animateColorAsState(if (on) colors.onSecondaryContainer else colors.onSurfaceVariant, Motion.effects(), label = "navf")
            Column(
                Modifier.weight(1f).fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) { Haptics.play(Haptic.TICK); go(i) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.size(56.dp, 32.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxSize().graphicsLayer { scaleX = 0.4f + 0.6f * k; alpha = k.coerceIn(0f, 1f) }.background(colors.secondaryContainer, CircleShape))
                    Icon(p.icon, null, Modifier.size(24.dp), tint = fg)
                }
                Spacer(Modifier.height(2.dp))
                Text(p.title, style = MaterialTheme.typography.labelMedium, color = if (on) colors.secondary else colors.onSurfaceVariant, maxLines = 1, softWrap = false)
            }
        }
        Spacer(Modifier.width(if (e) 12.dp else 4.dp))
        AddButton(desk) { onPick() }
    }
}

/** What the phone's panel is for. It is a cross once its page is open. */
@Composable
private fun AddButton(desk: MotionDesk, onPick: () -> Unit) {
    val colors = MaterialTheme.colorScheme; val e = app.maket.ui.theme.isExpressive
    val on = desk.pane == MotionPane.ADD
    val interaction = remember { MutableInteractionSource() }; val pressed by interaction.collectIsPressedAsState()
    val r by animateDpAsState(if (!e) 16.dp else if (pressed) 10.dp else if (on) 22.dp else 16.dp, Motion.fastSpatial(), label = "ar")
    val turn by animateFloatAsState(if (on) 45f else 0f, Motion.fastSpatial(), label = "at")
    val name = if (on) tr("Close", "Закрыть") else tr("Add an action", "Добавить действие")
    Tip(name) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(r)).background(colors.primaryContainer).clickable(interactionSource = interaction, indication = ripple()) { Haptics.play(Haptic.CLICK); if (on) desk.goBack() else { if (desk.act != null) desk.goTo(MotionPane.LAYER); desk.goInto(MotionPane.ADD); onPick() } }.semantics { contentDescription = name },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Add, null, Modifier.size(24.dp).graphicsLayer { rotationZ = turn }, tint = colors.onPrimaryContainer) }
    }
}

// ------------------------------------------------------------------ computer

/** How tall the strip is until it is pulled. */
internal const val STRIP = 264f

/** The timeline under the canvas. */
@Composable
fun MotionStrip(state: EditorState, modifier: Modifier = Modifier, names: Dp = 208.dp, most: Dp = 2000.dp) {
    val desk = state.motion; val colors = MaterialTheme.colorScheme; val l = desk.line
    val density = LocalDensity.current
    var h by remember { mutableFloatStateOf(desk.stripHeight) }
    Surface(color = colors.surfaceContainerLow, modifier = modifier.fillMaxWidth().height(h.dp.coerceAtMost(most * 0.6f).coerceAtMost(if (h == STRIP) most * 0.38f else most))) {
        BoxWithConstraints { val room = maxWidth
        Column {
            // Its upper edge is pulled to make it taller
            val pull = rememberDraggableState { d -> h = (h - d / density.density).coerceIn(140f, max(160f, most.value * 0.6f)) }
            Box(
                Modifier.fillMaxWidth().height(8.dp).draggable(pull, Orientation.Vertical, onDragStopped = { desk.stripHeight = h })
                    .pointerHoverIcon(app.maket.platform.resizeVerticalPointer), contentAlignment = Alignment.Center,
            ) { HorizontalDivider(Modifier.align(Alignment.TopCenter), color = colors.outlineVariant); Box(Modifier.size(32.dp, 3.dp).background(colors.outlineVariant, CircleShape)) }
            Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                PlayButton(desk, if (app.maket.ui.theme.isExpressive) 52.dp else 40.dp, 40.dp)
                TipIconButton(Icons.Outlined.SkipPrevious, tr("Previous key", "Предыдущий ключ"), { desk.jump(-1) }, tint = colors.onSurfaceVariant)
                TipIconButton(Icons.Outlined.SkipNext, tr("Next key", "Следующий ключ"), { desk.jump(1) }, tint = colors.onSurfaceVariant)
                TimeSay(desk, Modifier.width(92.dp)) { desk.keys = emptySet(); desk.clip = null; desk.sound = null; state.clearSelection() }
                val some = desk.keys.isNotEmpty() || desk.clip != null || desk.sound != null
                // Little room: what can be done with the picked comes before the rest
                val tight = some && room < 980.dp
                RecordButton(desk, label = room > 620.dp && !tight)
                Spacer(Modifier.width(4.dp))
                val loop = l.loop
                TipIconButton(
                    if (loop == MotionLoop.PINGPONG) Icons.Outlined.SyncAlt else Icons.Outlined.Loop,
                    when (loop) { MotionLoop.ONCE -> tr("Plays once", "Играет один раз"); MotionLoop.LOOP -> tr("Plays in a loop", "Играет по кругу"); MotionLoop.PINGPONG -> tr("Plays there and back", "Играет туда-обратно") },
                    { Haptics.play(Haptic.TICK); desk.setLine { it.copy(loop = MotionLoop.entries[(it.loop.ordinal + 1) % 3]) } }, tint = if (loop == MotionLoop.ONCE) colors.onSurfaceVariant else colors.primary,
                )
                // What is picked, in the middle
                Box(Modifier.weight(1f).padding(horizontal = if (tight) 0.dp else 12.dp), contentAlignment = Alignment.CenterEnd) {
                    androidx.compose.animation.AnimatedVisibility(desk.keys.isNotEmpty() || desk.clip != null || desk.sound != null, enter = fadeIn(Motion.effects()), exit = fadeOut(Motion.fastEffects())) { PickedBar(state, Modifier.widthIn(max = 480.dp), tight) }
                }
                if (room > 560.dp && desk.canPaste && desk.targets().isNotEmpty()) TipIconButton(Icons.Outlined.ContentPaste, tr("Paste motion at the playhead", "Вставить анимацию на ползунок"), { desk.paste() }, tint = colors.onSurfaceVariant)
                if (room > 520.dp && !tight) {
                    TipIconButton(Icons.Outlined.ZoomOut, tr("Show more time", "Отдалить"), { desk.zoomStep(1f / 1.4f) }, tint = colors.onSurfaceVariant, enabled = desk.zoom > 0f)
                    TipIconButton(Icons.Outlined.ZoomIn, tr("Show less time", "Приблизить"), { desk.zoomStep(1.4f) }, tint = colors.onSurfaceVariant)
                }
                MotionSaveButton(state)
                TipIconButton(Icons.Outlined.Close, tr("Close the timeline", "Закрыть таймлайн"), { Haptics.play(Haptic.CLICK); desk.leave() }, tint = colors.onSurfaceVariant)
            }
            MotionTimeline(state, compact = false, Modifier.weight(1f).onSizeChanged { desk.stripWidth = it.width / density.density }, names = names)
        } }
    }
}

/** The side panel in Motion mode: what the picked layer does, or the timeline itself. */
@Composable
fun MotionSide(state: EditorState) {
    val desk = state.motion
    desk.soundClip?.let { SoundSettings(state, it, title = true); return }
    val some = desk.targets().isNotEmpty() || state.selection.singleOrNull() == desk.rootId
    val title = MaterialTheme.typography.titleMedium
    if (!some) {
        Text(desk.root?.name.orEmpty(), Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp), style = title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(tr("The whole timeline", "Весь таймлайн"), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MotionSetup(state, compact = false)
        MotionSave(state)
        return
    }
    val sel = state.selection
    Text(if (sel.size == 1) state.restMap[sel.first()]?.name.orEmpty() else tr("${sel.size} layers", "Слоёв: ${sel.size}"), Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp), style = title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    val list = listOf(MotionPane.LAYER to (tr("Properties", "Свойства") to Icons.Outlined.Tune), MotionPane.LOOKS to (tr("Animations", "Анимации") to Icons.Outlined.AutoAwesome), MotionPane.EASE to (tr("Curve", "Кривая") to Icons.Outlined.Timeline))
    val at = list.indexOfFirst { it.first == desk.pane }.coerceAtLeast(0)
    ConnectedToggle(list.map { it.second.first }, at, { desk.pane = list[it].first }, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), height = 40.dp)
    when (list[at].first) {
        MotionPane.LOOKS -> MotionLooks(state, compact = false)
        MotionPane.EASE -> MotionEase(state, compact = false)
        else -> MotionProps(state)
    }
}
