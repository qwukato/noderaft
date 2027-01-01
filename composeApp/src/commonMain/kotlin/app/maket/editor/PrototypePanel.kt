// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import app.maket.ui.components.sheetWindow
import app.maket.ui.components.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Mouse
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Movie
import app.maket.model.toVideo
import app.maket.model.timeOf
import app.maket.model.toMotion
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Warning
import app.maket.ui.components.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import app.maket.ui.theme.card
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.gestures.draggable
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.maket.model.Flow
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.OverlayPos
import app.maket.model.OverlaySettings
import app.maket.model.ProtoAction
import app.maket.model.ProtoAnim
import app.maket.model.ProtoDir
import app.maket.model.ProtoEasing
import app.maket.model.ProtoTrigger
import app.maket.model.Reaction
import app.maket.model.allInteractions
import app.maket.model.canonical
import app.maket.model.descendantIds
import app.maket.model.displayName
import app.maket.platform.isDesktopPlatform
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.components.DropdownMenu
import app.maket.ui.components.NumberField
import app.maket.ui.components.Tip
import app.maket.ui.pressScale
import app.maket.ui.tr
import kotlin.math.roundToInt

// The Prototype panel (Figma's Prototype tab): flows and play settings when nothing is selected; for a
// layer — its interactions (trigger → action → destination, animation with direction, easing curve or
// spring, duration, a live preview), overlay settings and scrolling.

// ------------------------------------------------------------------ names and icons

fun ProtoTrigger.title(): String = when (this) {
    ProtoTrigger.TAP -> tr("On tap", "При нажатии")
    ProtoTrigger.DRAG -> tr("On drag", "При перетаскивании")
    ProtoTrigger.HOVER -> tr("While hovering", "Пока наведён курсор")
    ProtoTrigger.PRESS -> tr("While pressing", "Пока нажато")
    ProtoTrigger.LONG_PRESS -> tr("Long press", "Долгое нажатие")
    ProtoTrigger.MOUSE_ENTER -> tr("Mouse enter", "Курсор наведён")
    ProtoTrigger.MOUSE_LEAVE -> tr("Mouse leave", "Курсор убран")
    ProtoTrigger.TOUCH_DOWN -> if (isDesktopPlatform) tr("Mouse down", "Кнопка мыши нажата") else tr("Touch down", "Касание")
    ProtoTrigger.TOUCH_UP -> if (isDesktopPlatform) tr("Mouse up", "Кнопка мыши отпущена") else tr("Touch up", "Отпускание")
    ProtoTrigger.AFTER_DELAY -> tr("After delay", "Через время")
    ProtoTrigger.KEY -> tr("Key / gamepad", "Клавиша / геймпад")
    ProtoTrigger.VIDEO_END -> tr("Video ends", "Конец видео")
    ProtoTrigger.MOTION_END -> tr("Animation ends", "Конец анимации")
}

fun ProtoTrigger.icon(): ImageVector = when (this) {
    ProtoTrigger.TAP -> Icons.Outlined.TouchApp
    ProtoTrigger.DRAG -> Icons.Outlined.Gesture
    ProtoTrigger.HOVER, ProtoTrigger.MOUSE_ENTER, ProtoTrigger.MOUSE_LEAVE -> Icons.Outlined.Mouse
    ProtoTrigger.PRESS -> Icons.Outlined.PanTool
    ProtoTrigger.LONG_PRESS -> Icons.Outlined.Timer
    ProtoTrigger.TOUCH_DOWN -> Icons.Outlined.ArrowDownward
    ProtoTrigger.TOUCH_UP -> Icons.Outlined.ArrowUpward
    ProtoTrigger.AFTER_DELAY -> Icons.Outlined.Schedule
    ProtoTrigger.KEY -> Icons.Outlined.Keyboard
    ProtoTrigger.VIDEO_END -> Icons.Outlined.Movie
    ProtoTrigger.MOTION_END -> Icons.Outlined.Animation
}

fun ProtoAction.title(): String = when (this) {
    ProtoAction.NAVIGATE -> tr("Navigate to", "Перейти к")
    ProtoAction.BACK -> tr("Back", "Назад")
    ProtoAction.SCROLL_TO -> tr("Scroll to", "Прокрутить к")
    ProtoAction.OPEN_URL -> tr("Open link", "Открыть ссылку")
    ProtoAction.OPEN_OVERLAY -> tr("Open overlay", "Открыть оверлей")
    ProtoAction.SWAP_OVERLAY -> tr("Swap overlay", "Заменить оверлей")
    ProtoAction.CLOSE_OVERLAY -> tr("Close overlay", "Закрыть оверлей")
    ProtoAction.TOGGLE_LAYER -> tr("Show / hide layer", "Показать / скрыть слой")
    ProtoAction.CHANGE_TO -> tr("Change to", "Сменить на")
    ProtoAction.VIDEO_TOGGLE -> tr("Play / pause video", "Видео: пуск / пауза")
    ProtoAction.VIDEO_PLAY -> tr("Play video", "Видео: включить")
    ProtoAction.VIDEO_PAUSE -> tr("Pause video", "Видео: остановить")
    ProtoAction.VIDEO_RESTART -> tr("Play video from the start", "Видео: с начала")
    ProtoAction.VIDEO_MUTE -> tr("Video sound on / off", "Видео: звук вкл / выкл")
    ProtoAction.MOTION_TOGGLE -> tr("Play / pause animation", "Анимация: пуск / пауза")
    ProtoAction.MOTION_PLAY -> tr("Play animation", "Анимация: запустить")
    ProtoAction.MOTION_PAUSE -> tr("Pause animation", "Анимация: остановить")
    ProtoAction.MOTION_RESTART -> tr("Play animation from the start", "Анимация: с начала")
    ProtoAction.MOTION_BACK -> tr("Play animation backwards", "Анимация: в обратную сторону")
}

fun ProtoAction.icon(): ImageVector = when (this) {
    ProtoAction.NAVIGATE -> Icons.AutoMirrored.Outlined.ArrowForward
    ProtoAction.BACK -> Icons.AutoMirrored.Outlined.ArrowBack
    ProtoAction.SCROLL_TO -> Icons.Outlined.SwapVert
    ProtoAction.OPEN_URL -> Icons.Outlined.Link
    ProtoAction.OPEN_OVERLAY -> Icons.Outlined.Layers
    ProtoAction.SWAP_OVERLAY -> Icons.Outlined.SwapHoriz
    ProtoAction.CLOSE_OVERLAY -> Icons.Outlined.Close
    ProtoAction.TOGGLE_LAYER -> Icons.Outlined.Visibility
    ProtoAction.CHANGE_TO -> Icons.Outlined.SwapHoriz
    ProtoAction.VIDEO_TOGGLE, ProtoAction.VIDEO_PLAY -> Icons.Outlined.PlayArrow
    ProtoAction.VIDEO_PAUSE -> Icons.Outlined.Pause
    ProtoAction.VIDEO_RESTART -> Icons.Outlined.Replay
    ProtoAction.VIDEO_MUTE -> Icons.Outlined.Movie
    ProtoAction.MOTION_TOGGLE, ProtoAction.MOTION_PLAY -> Icons.Outlined.Animation
    ProtoAction.MOTION_PAUSE -> Icons.Outlined.Pause
    ProtoAction.MOTION_RESTART -> Icons.Outlined.Replay
    ProtoAction.MOTION_BACK -> Icons.AutoMirrored.Outlined.ArrowBack
}

fun ProtoAnim.title(): String = when (this) {
    ProtoAnim.INSTANT -> tr("Instant", "Мгновенно")
    ProtoAnim.DISSOLVE -> tr("Dissolve", "Растворение")
    ProtoAnim.SMART -> tr("Smart animate", "Умная анимация")
    ProtoAnim.MOVE_IN -> tr("Move in", "Въезд поверх")
    ProtoAnim.MOVE_OUT -> tr("Move out", "Выезд")
    ProtoAnim.PUSH -> tr("Push", "Сдвиг")
    ProtoAnim.SLIDE_IN, ProtoAnim.SLIDE_LEFT, ProtoAnim.SLIDE_UP -> tr("Slide in", "Наплыв")
    ProtoAnim.SLIDE_OUT -> tr("Slide out", "Уплыв")
    ProtoAnim.SCALE -> tr("Zoom", "Масштаб")
}

fun ProtoEasing.title(): String = when (this) {
    ProtoEasing.LINEAR -> tr("Linear", "Линейно")
    ProtoEasing.EASE_IN -> tr("Ease in", "Разгон")
    ProtoEasing.EASE_OUT -> tr("Ease out", "Торможение")
    ProtoEasing.EASE_IN_OUT -> tr("Ease in and out", "Разгон и торможение")
    ProtoEasing.EASE_IN_BACK -> tr("Ease in back", "Разгон с замахом")
    ProtoEasing.EASE_OUT_BACK -> tr("Ease out back", "Торможение с перелётом")
    ProtoEasing.EASE_IN_OUT_BACK -> tr("Ease in and out back", "С замахом и перелётом")
    ProtoEasing.CUSTOM_BEZIER -> tr("Custom bezier", "Своя кривая")
    ProtoEasing.GENTLE -> tr("Gentle", "Мягкая пружина")
    ProtoEasing.QUICK -> tr("Quick", "Быстрая пружина")
    ProtoEasing.BOUNCY -> tr("Bouncy", "Упругая пружина")
    ProtoEasing.SLOW -> tr("Slow", "Медленная пружина")
    ProtoEasing.CUSTOM_SPRING -> tr("Custom spring", "Своя пружина")
}

fun ProtoDir.arrow(): ImageVector = when (this) {
    ProtoDir.LEFT -> Icons.AutoMirrored.Outlined.ArrowBack
    ProtoDir.RIGHT -> Icons.AutoMirrored.Outlined.ArrowForward
    ProtoDir.UP -> Icons.Outlined.ArrowUpward
    ProtoDir.DOWN -> Icons.Outlined.ArrowDownward
}

fun ProtoDir.title(): String = when (this) {
    ProtoDir.LEFT -> tr("Left", "Влево")
    ProtoDir.RIGHT -> tr("Right", "Вправо")
    ProtoDir.UP -> tr("Up", "Вверх")
    ProtoDir.DOWN -> tr("Down", "Вниз")
}

fun OverlayPos.title(): String = when (this) {
    OverlayPos.CENTER -> tr("Centered", "По центру")
    OverlayPos.TOP_LEFT -> tr("Top left", "Сверху слева")
    OverlayPos.TOP_CENTER -> tr("Top center", "Сверху по центру")
    OverlayPos.TOP_RIGHT -> tr("Top right", "Сверху справа")
    OverlayPos.BOTTOM_LEFT -> tr("Bottom left", "Снизу слева")
    OverlayPos.BOTTOM_CENTER -> tr("Bottom center", "Снизу по центру")
    OverlayPos.BOTTOM_RIGHT -> tr("Bottom right", "Снизу справа")
    OverlayPos.MANUAL -> tr("Manual", "Вручную")
}

/** "→ Profile", "Back", "Open link t.me/…" — what an interaction does, in a few words. */
fun EditorState.summaryOf(r: Reaction): String {
    val t = r.target?.let { nodeMap[it] }
    return when (r.action) {
        ProtoAction.NAVIGATE, ProtoAction.OPEN_OVERLAY, ProtoAction.SWAP_OVERLAY, ProtoAction.SCROLL_TO, ProtoAction.TOGGLE_LAYER,
        ProtoAction.VIDEO_TOGGLE, ProtoAction.VIDEO_PLAY, ProtoAction.VIDEO_PAUSE, ProtoAction.VIDEO_RESTART, ProtoAction.VIDEO_MUTE ->
            r.action.title() + " " + (t?.name ?: tr("—", "—"))
        ProtoAction.MOTION_TOGGLE, ProtoAction.MOTION_PLAY, ProtoAction.MOTION_PAUSE, ProtoAction.MOTION_RESTART, ProtoAction.MOTION_BACK -> r.action.title() + (t?.let { " · " + it.name } ?: "")
        ProtoAction.CHANGE_TO -> r.action.title() + " " + (r.target?.let { id -> document.allNodes().firstOrNull { it.id == id }?.name } ?: tr("—", "—"))
        ProtoAction.OPEN_URL -> r.action.title() + (if (r.url.isNotBlank()) " " + r.url else "")
        else -> r.action.title()
    }
}

private val TriggerGroups = listOf(
    listOf(ProtoTrigger.TAP, ProtoTrigger.DRAG, ProtoTrigger.PRESS, ProtoTrigger.LONG_PRESS),
    listOf(ProtoTrigger.HOVER, ProtoTrigger.MOUSE_ENTER, ProtoTrigger.MOUSE_LEAVE, ProtoTrigger.TOUCH_DOWN, ProtoTrigger.TOUCH_UP),
    listOf(ProtoTrigger.KEY, ProtoTrigger.AFTER_DELAY),
)

private val ActionGroups = listOf(
    listOf(ProtoAction.NAVIGATE, ProtoAction.BACK, ProtoAction.SCROLL_TO, ProtoAction.OPEN_URL),
    listOf(ProtoAction.OPEN_OVERLAY, ProtoAction.SWAP_OVERLAY, ProtoAction.CLOSE_OVERLAY),
    listOf(ProtoAction.TOGGLE_LAYER),
)

private val VideoActions = listOf(ProtoAction.VIDEO_TOGGLE, ProtoAction.VIDEO_PLAY, ProtoAction.VIDEO_PAUSE, ProtoAction.VIDEO_RESTART, ProtoAction.VIDEO_MUTE)

private val MotionActions = listOf(ProtoAction.MOTION_TOGGLE, ProtoAction.MOTION_PLAY, ProtoAction.MOTION_PAUSE, ProtoAction.MOTION_RESTART, ProtoAction.MOTION_BACK)

/** What on the screen around [id] has a timeline that moves something: the screen itself, and components on it. */
internal fun EditorState.timelinesAround(id: String): List<Node> {
    val top = topFrameOf(id) ?: return emptyList()
    val s = app.maket.motion.MotionScene(nodes)
    return nodes.filter { it.id in s.times && s.screenOf(it.id) == top.id }.sortedBy { it.id != top.id }
}

private val AnimOptions = listOf(
    ProtoAnim.INSTANT, ProtoAnim.DISSOLVE, ProtoAnim.SMART, ProtoAnim.MOVE_IN, ProtoAnim.MOVE_OUT,
    ProtoAnim.PUSH, ProtoAnim.SLIDE_IN, ProtoAnim.SLIDE_OUT,
)

private val EasingGroups = listOf(
    listOf(ProtoEasing.LINEAR, ProtoEasing.EASE_IN, ProtoEasing.EASE_OUT, ProtoEasing.EASE_IN_OUT, ProtoEasing.EASE_IN_BACK, ProtoEasing.EASE_OUT_BACK, ProtoEasing.EASE_IN_OUT_BACK, ProtoEasing.CUSTOM_BEZIER),
    listOf(ProtoEasing.GENTLE, ProtoEasing.QUICK, ProtoEasing.BOUNCY, ProtoEasing.SLOW, ProtoEasing.CUSTOM_SPRING),
)

// ------------------------------------------------------------------ building blocks

private val PH = 16.dp

/** A titled card, like the panel's other groups. */
@Composable
private fun ProtoGroup(
    title: String,
    compact: Boolean,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth().height(40.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.weight(1f))
            trailing?.invoke()
        }
        // Expressive: a tonal group card; Material 3: an outlined card (12 dp)
        Column(
            Modifier.fillMaxWidth()
                .card(RoundedCornerShape(20.dp), if (compact) colors.surfaceContainerHigh else colors.surfaceContainer)
                .animateContentSize(Motion.intSizeSmooth)
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content,
        )
    }
}

@Composable
private fun ProtoHint(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.padding(horizontal = PH, vertical = 4.dp))
}

/** A labelled pick-one field (tonal box with the value and a ▾) that opens a menu. */
@Composable
private fun <T> SelectField(
    label: String,
    value: T,
    groups: List<List<T>>,
    text: (T) -> String,
    icon: ((T) -> ImageVector?)? = null,
    preview: (@Composable (T) -> Unit)? = null,
    modifier: Modifier = Modifier,
    enabled: (T) -> Boolean = { true },
    onPick: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        // Expressive: a tonal box; Material 3: a filled (exposed dropdown) field with its indicator line
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .then(
                    if (app.maket.ui.theme.isExpressive) Modifier.clip(RoundedCornerShape(14.dp)).background(if (open) colors.secondaryContainer else colors.surfaceContainerHighest)
                    else app.maket.ui.components.fieldContainer(open)
                )
                .clickable { Haptics.play(Haptic.TICK); open = true }
                .padding(start = 12.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val ic = icon?.invoke(value)
            if (ic != null) {
                Icon(ic, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
            } else if (preview != null) {
                preview(value)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
                Text(text(value), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
        }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(20.dp), containerColor = colors.surfaceContainerHigh) {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                groups.forEachIndexed { gi, g ->
                    if (gi > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = colors.outlineVariant)
                    g.forEach { opt ->
                        val on = opt == value
                        DropdownMenuItem(
                            text = { Text(text(opt), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            enabled = enabled(opt),
                            leadingIcon = {
                                val oi = icon?.invoke(opt)
                                when {
                                    oi != null -> Icon(oi, null, Modifier.size(20.dp))
                                    preview != null -> preview(opt)
                                    else -> Spacer(Modifier.size(20.dp))
                                }
                            },
                            trailingIcon = { if (on) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = colors.primary) },
                            modifier = Modifier.widthIn(min = 240.dp)
                                .background(if (on) colors.secondaryContainer else Color.Transparent),
                            onClick = { open = false; Haptics.play(Haptic.TICK); onPick(opt) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProtoSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { app.maket.ui.components.toggleHaptic(!checked); onChange(!checked) }.padding(horizontal = PH, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        // Material 3 keeps the switch at its own size; Expressive tucks it in a little
        app.maket.ui.components.AppSwitch(checked, { onChange(it) })
    }
}

/** M3 Expressive connected toggle buttons (the selected one fully rounded). */
@Composable
private fun <T> Connected(options: List<T>, value: T?, icon: (T) -> ImageVector, label: (T) -> String, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    val colors = MaterialTheme.colorScheme
    if (!app.maket.ui.theme.isExpressive) {
        // Material 3: icon-only outlined segmented buttons
        app.maket.ui.components.ConnectedToggle(
            List(options.size) { "" }, options.indexOf(value), { onPick(options[it]) },
            modifier.padding(horizontal = 12.dp), icons = options.map(icon),
        )
        return
    }
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEachIndexed { i, o ->
            val on = o == value
            val outer = 20.dp
            val inner = if (on) 20.dp else 6.dp
            val start by animateDpAsState(if (i == 0) outer else inner, Motion.fastSpatial(), label = "cs")
            val end by animateDpAsState(if (i == options.lastIndex) outer else inner, Motion.fastSpatial(), label = "ce")
            val bg by animateColorAsState(if (on) colors.primary else colors.surfaceContainerHighest, label = "cb")
            val fg by animateColorAsState(if (on) colors.onPrimary else colors.onSurface, label = "cf")
            val interaction = remember { MutableInteractionSource() }
            Box(Modifier.weight(1f)) { Tip(label(o)) {
                Box(
                    Modifier.fillMaxWidth().height(44.dp).pressScale(interaction, 0.92f)
                        .clip(RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end))
                        .background(bg)
                        .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) { Haptics.play(Haptic.TICK); onPick(o) }
                        .semantics { contentDescription = label(o) },
                    contentAlignment = Alignment.Center,
                ) { Icon(icon(o), null, Modifier.size(20.dp), tint = fg) }
            } }
        }
    }
}

// ------------------------------------------------------------------ mode tabs (desktop panel)

/** Design | Prototype | Motion at the top of the properties panel (Figma's tabs; Alt+8 / Alt+9 / Alt+0). */
@Composable
fun ModeTabs(state: EditorState, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val at = if (state.prototypeMode) 1 else if (state.motion.on && state.motion.side) 2 else 0
    fun go(i: Int) { when (i) { 1 -> state.setPrototypeMode(true); 2 -> if (state.motion.on) state.motion.side = true else state.motion.enter(); else -> { state.setPrototypeMode(false); state.motion.side = false } } }
    val names = listOf(tr("Design", "Дизайн"), tr("Prototype", "Прототип"), tr("Motion", "Моушен"))
    if (!app.maket.ui.theme.isExpressive) {
        // Material 3: primary tabs, the indicator under the open one
        androidx.compose.material3.PrimaryTabRow(
            selectedTabIndex = at,
            modifier = modifier.fillMaxWidth(),
            containerColor = Color.Transparent,
            divider = { androidx.compose.material3.HorizontalDivider(color = colors.outlineVariant) },
        ) {
            names.forEachIndexed { i, name ->
                androidx.compose.material3.Tab(
                    selected = i == at, onClick = { if (i != at) { Haptics.play(Haptic.TICK); go(i) } }, text = { Text(name, maxLines = 1, softWrap = false) },
                    selectedContentColor = colors.primary, unselectedContentColor = colors.onSurfaceVariant,
                )
            }
        }
        return
    }
    // Material 3 Expressive: a connected button group (no sliding track)
    // Prototype and Motion are modes of their own: when one is on, the group shows it in the tertiary accent
    androidx.compose.runtime.CompositionLocalProvider(app.maket.ui.components.LocalSegmentAccent provides (at > 0)) {
        app.maket.ui.components.ConnectedToggle(
            names, at, ::go, modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
            icons = listOf(Icons.Outlined.Tune, Icons.Outlined.TouchApp, Icons.Outlined.Animation), height = 40.dp,
        )
    }
}

/** Switches between designing and prototyping. */
fun EditorState.setPrototypeMode(on: Boolean) {
    if (prototypeMode == on) return
    finishTextEditing()
    if (on) motion.leave()
    prototypeMode = on
    protoOpen = null
    protoDrag = null
    protoPick = null
    protoNoodle = null
    protoMenu = null
    dockOpen = false
    cursorVariants = false
    if (on) {
        tool = Tool.SELECT
        editingPathId = null
    }
}

// ------------------------------------------------------------------ the panel

/** Everything the Prototype tab shows for the current selection. */
@Composable
fun PrototypePanel(state: EditorState, compact: Boolean) {
    val sel = state.selectedNodes
    val n = sel.singleOrNull()
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        // Prototype settings, always at hand: play, device, background, share
        SettingsStrip(state)
        when {
            sel.size > 1 -> ProtoGroup(tr("Interactions", "Взаимодействия"), compact) {
                ProtoHint(tr("Pick one layer to give it interactions.", "Выберите один слой, чтобы настроить его взаимодействия."))
            }
            n == null -> {
                FlowsGroup(state, compact)
                if (app.maket.ui.Tips.enabled && state.settings.protoCoachDone) HowToGroup(compact)
            }
            else -> {
                if (!compact) LayerHeader(state, n)
                if (n.parentId == null && n.type == NodeType.FRAME && n.libKey == null) FlowStartGroup(state, n, compact)
                InteractionsGroup(state, n, compact)
                if ((n.type == NodeType.FRAME || n.type == NodeType.GROUP) && n.libKey == null) ScrollGroup(state, n, compact)
                val map = state.nodeMap
                var p = n.parentId?.let { map[it] }
                var scroller: Node? = null
                while (p != null) { if (p.overflow != 0 || p.parentId == null && p.type == NodeType.FRAME && state.page.protoDevice.isNotEmpty()) { scroller = p; break }; p = p.parentId?.let { map[it] } }
                if (scroller != null) PositionGroup(state, n, scroller, compact)
            }
        }
    }
}

/** One chip of the settings strip; with [menu] it opens a dropdown. */
@Composable
private fun StripChip(icon: ImageVector, label: String, accent: Boolean = false, onClick: (() -> Unit)? = null, menu: (@Composable ColumnScope.(dismiss: () -> Unit) -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val e = app.maket.ui.theme.isExpressive
    Box {
        // Material 3: Play is a filled button (40 dp, full round); the others are assist chips (32 dp, 8 dp, outlined)
        val chip = !e && !accent
        val chipShape = if (chip) RoundedCornerShape(8.dp) else CircleShape
        Row(
            Modifier.height(if (chip) 32.dp else 40.dp).pressScale(interaction, 0.94f).clip(chipShape)
                .background(if (accent) colors.primary else if (open) colors.secondaryContainer else if (e) colors.surfaceContainerHighest else Color.Transparent)
                .then(if (chip && !open) Modifier.border(1.dp, colors.outlineVariant, chipShape) else Modifier)
                .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) {
                    Haptics.play(Haptic.TICK)
                    if (menu != null) open = true else onClick?.invoke()
                }
                .padding(start = if (chip) 8.dp else if (!e && accent) 16.dp else 12.dp, end = if (menu != null) 8.dp else if (!e && accent) 24.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val fg = if (accent) colors.onPrimary else colors.onSurface
            Icon(icon, null, Modifier.size(18.dp), tint = if (chip) colors.primary else fg)
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
            if (menu != null) Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
        }
        if (menu != null) DropdownMenu(open, { open = false }, shape = RoundedCornerShape(20.dp), containerColor = colors.surfaceContainerHigh) {
            menu { open = false }
        }
    }
}

/** Play · device · background · web page: the prototype's settings in one row, whatever is selected. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SettingsStrip(state: EditorState) {
    val colors = MaterialTheme.colorScheme
    val dev = app.maket.model.PlayDevice.of(state.page.protoDevice)
    // Wraps onto a second line in a narrow panel, so nothing hides off the edge
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StripChip(Icons.Outlined.PlayArrow, tr("Play", "Запустить"), accent = true, onClick = { state.play() })
        run {
            val label = when {
                state.page.protoDevice == app.maket.model.PlayDevice.AUTO -> tr("Automatic device", "Устройство: авто")
                dev != null -> tr(dev.en, dev.ru)
                else -> tr("No device", "Без устройства")
            }
            StripChip(Icons.Outlined.TouchApp, label, menu = { dismiss ->
                Text(tr("Show the screens in", "Показывать экраны в"), style = MaterialTheme.typography.labelMedium, color = colors.primary, modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 4.dp))
                DeviceItems(state.page.protoDevice) { id -> dismiss(); state.updatePage("protoDevice") { it.copy(protoDevice = id) } }
            })
        }
        run {
            val c = state.page.protoBg
            StripChip(Icons.Outlined.Layers, tr("Background", "Фон"), menu = { dismiss ->
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayBackgrounds.forEach { b ->
                        val on = c == b
                        val shown = if (b == 0L) Color(0xFF121016) else Color(b)
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(shown)
                                .border(if (on) 3.dp else 1.dp, if (on) colors.primary else colors.outlineVariant, CircleShape)
                                .clickable { Haptics.play(Haptic.TICK); dismiss(); state.updatePage("protoBg") { it.copy(protoBg = b) } },
                            contentAlignment = Alignment.Center,
                        ) { if (on) Icon(Icons.Outlined.Check, null, Modifier.size(16.dp), tint = if (shown.red + shown.green + shown.blue > 1.5f) Color.Black else Color.White) }
                    }
                }
            })
        }
        StripChip(Icons.Outlined.Link, tr("Web page", "Веб-страница"), onClick = { state.saveHtmlPrototype() })
    }
}

/** The selected layer's name and kind, above its interactions. */
@Composable
private fun LayerHeader(state: EditorState, n: Node) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(n.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val count = n.allInteractions.size
            Text(
                n.type.displayName() + " · " + if (count == 0) tr("no interactions", "нет взаимодействий") else tr("$count interaction" + (if (count == 1) "" else "s"), "взаимодействий: $count"),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1,
            )
        }
    }
}

@Composable
private fun FlowsGroup(state: EditorState, compact: Boolean) {
    val flows = state.liveFlows()
    val colors = MaterialTheme.colorScheme
    ProtoGroup(tr("Flows", "Потоки"), compact) {
        if (flows.isEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = PH, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(colors.secondaryContainer), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Flag, null, Modifier.size(20.dp), tint = colors.onSecondaryContainer)
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    tr("A flow is where the prototype starts. Select a frame and add a flow starting point.",
                        "Поток — это откуда начинается прототип. Выберите фрейм и добавьте начало потока."),
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f),
                )
            }
            val first = state.topFrames().minWithOrNull(compareBy({ it.y }, { it.x }))
            if (first != null) Row(Modifier.padding(horizontal = 8.dp)) {
                androidx.compose.material3.TextButton(onClick = { state.addFlow(first.id); state.selection = setOf(first.id) }) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Start a flow at “${first.name}”", "Начать поток с «${first.name}»"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else flows.forEach { f -> FlowRow(state, f) }
    }
}

@Composable
private fun FlowRow(state: EditorState, f: Flow) {
    val colors = MaterialTheme.colorScheme
    val frame = state.nodeMap[f.frameId]
    Row(
        Modifier.fillMaxWidth().clickable { state.selection = setOf(f.frameId); state.zoomToSelection() }.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val interaction = remember { MutableInteractionSource() }
        Tip(tr("Play this flow", "Запустить поток")) {
            Box(
                Modifier.size(40.dp).pressScale(interaction, 0.88f).clip(CircleShape).background(colors.primary)
                    .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) { Haptics.play(Haptic.CLICK); state.playFlow(f) },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.PlayArrow, tr("Play", "Запустить"), Modifier.size(22.dp), tint = colors.onPrimary) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(f.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                (frame?.name ?: "—") + (if (f.description.isNotBlank()) " · " + f.description else ""),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        app.maket.ui.components.TipIconButton(Icons.Outlined.Remove, tr("Remove flow", "Убрать поток"), { state.removeFlow(f.id) })
    }
}

private val PlayBackgrounds = listOf(0L, 0xFF1E1E1EL, 0xFF000000L, 0xFFF3EDF7L, 0xFFFFFFFFL, 0xFF2B2930L)

@Composable
private fun HowToGroup(compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    ProtoGroup(tr("How to connect screens", "Как связать экраны"), compact) {
        listOf(
            Icons.Outlined.TouchApp to tr("Select a button, card or any layer", "Выберите кнопку, карточку или любой слой"),
            Icons.Outlined.Add to tr("Drag the ⊕ on its right edge onto a frame", "Перетащите ⊕ с его правого края на фрейм"),
            Icons.Outlined.Tune to tr("Set the trigger and animation here", "Здесь настройте триггер и анимацию"),
            Icons.Outlined.PlayArrow to tr("Press Play and try it", "Нажмите «Запустить» и попробуйте"),
        ).forEachIndexed { i, (ic, t) ->
            Row(Modifier.fillMaxWidth().padding(horizontal = PH, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(colors.secondaryContainer), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = colors.onSecondaryContainer)
                }
                Spacer(Modifier.width(12.dp))
                Icon(ic, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text(t, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FlowStartGroup(state: EditorState, frame: Node, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    val flow = state.flowOf(frame.id)
    ProtoGroup(
        tr("Flow starting point", "Начало потока"), compact,
        trailing = {
            if (flow == null) app.maket.ui.components.TipIconButton(Icons.Outlined.Add, tr("Add flow starting point", "Добавить начало потока"), { state.addFlow(frame.id) })
            else app.maket.ui.components.TipIconButton(Icons.Outlined.Remove, tr("Remove flow", "Убрать поток"), { state.removeFlow(flow.id) })
        },
    ) {
        if (flow == null) {
            ProtoHint(tr("Make this frame a place the prototype can start from.", "Сделайте этот фрейм точкой, с которой можно начать прототип."))
        } else {
            var name by remember(flow.id) { mutableStateOf(flow.name) }
            var desc by remember(flow.id) { mutableStateOf(flow.description) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    name, { name = it; state.updateFlow(flow.id, "name") { f -> f.copy(name = it) } },
                    singleLine = true, shape = app.maket.ui.theme.rounded(14.dp, 4.dp), label = { Text(tr("Name", "Название")) },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                val interaction = remember { MutableInteractionSource() }
                Tip(tr("Play this flow", "Запустить поток")) {
                    Box(
                        Modifier.size(48.dp).pressScale(interaction, 0.88f).clip(CircleShape).background(colors.primary)
                            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) { Haptics.play(Haptic.CLICK); state.playFlow(flow) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.PlayArrow, tr("Play", "Запустить"), tint = colors.onPrimary) }
                }
            }
            OutlinedTextField(
                desc, { desc = it; state.updateFlow(flow.id, "desc") { f -> f.copy(description = it) } },
                shape = app.maket.ui.theme.rounded(14.dp, 4.dp), label = { Text(tr("Description", "Описание")) }, maxLines = 3,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun InteractionsGroup(state: EditorState, n: Node, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    val list = n.allInteractions
    ProtoGroup(
        tr("Interactions", "Взаимодействия"), compact,
        trailing = { app.maket.ui.components.TipIconButton(Icons.Outlined.Add, tr("Add interaction", "Добавить взаимодействие"), { Haptics.play(Haptic.CLICK); state.addInteraction(n.id) }) },
    ) {
        if (list.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = PH, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (app.maket.ui.theme.isExpressive) {
                    // Expressive: a slowly turning, breathing cookie around the icon
                    app.maket.ui.components.BreathingShape(app.maket.ui.components.UiShapes.Cookie9, colors.secondaryContainer, Modifier.size(56.dp)) {
                        Icon(Icons.Outlined.TouchApp, null, tint = colors.onSecondaryContainer)
                    }
                } else Icon(Icons.Outlined.TouchApp, null, Modifier.size(32.dp), tint = colors.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text(
                    tr("Drag the ⊕ on the layer's edge onto a frame, or press + to add an interaction.",
                        "Перетащите ⊕ с края слоя на фрейм или нажмите +, чтобы добавить взаимодействие."),
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                if (n.libKey != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        tr("This component already works by itself in Play mode.", "Этот компонент и так работает в запуске."),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        }
        list.forEachIndexed { i, r ->
            val open = state.protoOpen == (n.id to i)
            InteractionItem(state, n, i, r, open, conflict = list.count { it.trigger == r.trigger && (r.trigger != ProtoTrigger.KEY || it.key == r.key) } > 1)
        }
    }
}

@Composable
private fun InteractionItem(state: EditorState, n: Node, i: Int, r: Reaction, open: Boolean, conflict: Boolean) {
    val colors = MaterialTheme.colorScheme
    val e = app.maket.ui.theme.isExpressive
    // Expressive: the open item fills with secondary container and rounds out (shape morph); Material 3: an
    // expandable list row — no container, a divider above, a chevron that turns
    val bg by animateColorAsState(if (open && e) colors.secondaryContainer else Color.Transparent, Motion.effects(), label = "ib")
    val r0 by androidx.compose.animation.core.animateDpAsState(if (open) 28.dp else 16.dp, Motion.spatial(), label = "ir")
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    if (!e && i > 0) HorizontalDivider(color = colors.outlineVariant)
    Column(Modifier.fillMaxWidth().then(if (e) Modifier.padding(horizontal = 6.dp).clip(RoundedCornerShape(r0)) else Modifier).background(bg)) {
        Row(
            Modifier.fillMaxWidth().clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) { Haptics.play(Haptic.TICK); state.protoOpen = if (open) null else n.id to i }
                .padding(start = if (e) 10.dp else 16.dp, end = 2.dp, top = if (e) 6.dp else 8.dp, bottom = if (e) 6.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (e) {
                val shapes = app.maket.ui.components.UiShapes.Avatars
                app.maket.ui.components.ShapeAvatar(shapes[i % shapes.size], if (open) colors.primary else colors.primaryContainer, pressed || open, size = 40.dp) {
                    Icon(r.trigger.icon(), null, Modifier.size(20.dp), tint = if (open) colors.onPrimary else colors.onPrimaryContainer)
                }
            } else Icon(r.trigger.icon(), null, Modifier.size(24.dp), tint = if (open) colors.primary else colors.onSurfaceVariant)
            Spacer(Modifier.width(if (e) 12.dp else 16.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        r.trigger.title() + when (r.trigger) {
                            ProtoTrigger.AFTER_DELAY -> " · ${r.delay} ms"
                            ProtoTrigger.KEY -> if (r.key.isNotEmpty()) " · ${r.key}" else ""
                            else -> ""
                        },
                        style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    if (conflict) Tip(tr("Another interaction has the same trigger: only the first one runs", "Другое взаимодействие с тем же триггером: сработает только первое")) {
                        Icon(Icons.Outlined.Warning, null, Modifier.padding(start = 6.dp).size(16.dp), tint = colors.error)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(r.action.icon(), null, Modifier.size(14.dp), tint = colors.onSurfaceVariant)
                    Spacer(Modifier.width(4.dp))
                    Text(state.summaryOf(r), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            app.maket.ui.components.TipIconButton(Icons.Outlined.Remove, tr("Remove interaction", "Удалить взаимодействие"), { Haptics.play(Haptic.CLICK); state.removeInteraction(n.id, i) })
            if (!e) {
                val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 180f else 0f, Motion.spatial(), label = "chev")
                Icon(Icons.Outlined.ExpandMore, null, Modifier.padding(end = 10.dp).graphicsLayer { rotationZ = turn }, tint = colors.onSurfaceVariant)
            }
        }
        AnimatedVisibility(
            open,
            enter = fadeIn(Motion.effects()) + expandVertically(Motion.intSizeSpatial, expandFrom = Alignment.Top),
            exit = fadeOut(Motion.fastEffects()) + shrinkVertically(Motion.intSizeSmooth, shrinkTowards = Alignment.Top),
        ) {
            InteractionDetails(state, n, i, r)
        }
    }
}

// ------------------------------------------------------------------ interaction details

@Composable
private fun InteractionDetails(state: EditorState, n: Node, i: Int, r0: Reaction) {
    val r = r0.canonical()
    val colors = MaterialTheme.colorScheme
    fun set(key: String? = null, f: (Reaction) -> Reaction) = state.updateInteraction(n.id, i, key) { f(it.canonical()) }
    val top = state.topFrameOf(n.id)
    Column(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val moving = remember(state.nodes, n.id) { state.timelinesAround(n.id) }
        // Trigger
        SelectField(
            tr("Trigger", "Триггер"), r.trigger, (TriggerGroups + listOf(listOfNotNull(ProtoTrigger.VIDEO_END.takeIf { n.video != null || it == r.trigger }, ProtoTrigger.MOTION_END.takeIf { moving.any { m -> m.id == n.id } || it == r.trigger })).filter { it.isNotEmpty() }).map { g -> g.filter { it != ProtoTrigger.AFTER_DELAY || n.parentId == null || it == r.trigger } },
            { it.title() }, icon = { it.icon() },
        ) { t -> set { it.copy(trigger = t) } }
        when (r.trigger) {
            ProtoTrigger.AFTER_DELAY -> Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Delay", "Задержка"), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 4.dp))
                NumberField("", r.delay.toFloat(), { v -> set("delay") { it.copy(delay = v.roundToInt()) } }, Modifier.width(120.dp), min = 0f, max = 60000f, step = 50f, suffix = "ms")
            }
            ProtoTrigger.KEY -> KeyCapture(r.key) { k -> set { it.copy(key = k) } }
            else -> {}
        }
        // Action
        val variantSet = state.variantSetAround(n.id)
        val screenIds = top?.let { state.nodes.descendantIds(it.id) } ?: emptySet()
        val screenVideos = state.nodes.filter { it.video != null && it.id in screenIds }
        val actions = (if (variantSet != null || r.action == ProtoAction.CHANGE_TO) ActionGroups + listOf(listOf(ProtoAction.CHANGE_TO)) else ActionGroups) +
            (if (screenVideos.isNotEmpty() || r.action.toVideo) listOf(VideoActions) else emptyList()) + (if (moving.isNotEmpty() || r.action.toMotion) listOf(MotionActions) else emptyList())
        SelectField(tr("Action", "Действие"), r.action, actions, { it.title() }, icon = { it.icon() }) { a ->
            set { old ->
                old.copy(
                    action = a,
                    target = when {
                        a.toFrame && old.action.toFrame -> old.target
                        // The video itself, or the only one on the screen, needs no picking
                        a.toVideo -> old.target?.takeIf { t -> screenVideos.any { it.id == t } } ?: n.id.takeIf { n.video != null } ?: screenVideos.singleOrNull()?.id
                        a.toLayer && old.action.toLayer && !old.action.toVideo -> old.target
                        a.toMotion -> if (old.action.toMotion) old.target else moving.singleOrNull()?.id?.takeIf { it != state.restMap.timeOf(n.id) }
                        else -> null
                    },
                    anim = if ((a.toLayer || a == ProtoAction.CHANGE_TO) && old.anim !in listOf(ProtoAnim.INSTANT, ProtoAnim.SMART, ProtoAnim.DISSOLVE)) ProtoAnim.SMART else old.anim,
                )
            }
        }
        // Destination
        when {
            r.action.toFrame -> {
                val frames = state.topFrames().filter { it.id != top?.id }.sortedWith(compareBy({ it.y }, { it.x }))
                if (frames.isEmpty()) ProtoHint(tr("Add another frame to go to.", "Добавьте ещё один фрейм, чтобы было куда перейти."))
                else SelectField<String?>(
                    tr("Destination", "Куда"), r.target?.takeIf { t -> frames.any { it.id == t } },
                    listOf(listOf<String?>(null) + frames.map { it.id }),
                    { id -> id?.let { state.nodeMap[it]?.name } ?: tr("None", "Не выбрано") },
                    icon = { id -> if (id == null) Icons.Outlined.Close else Icons.Outlined.Layers },
                ) { t -> set { it.copy(target = t) } }
            }
            r.action.toLayer -> {
                val root = top?.id
                val ids = if (root != null) state.nodes.descendantIds(root) else emptySet()
                val layers = if (r.action.toVideo) screenVideos else state.nodes.filter { it.id in ids && it.id != n.id }.take(120)
                SelectField<String?>(
                    tr("Layer", "Слой"), r.target?.takeIf { t -> layers.any { it.id == t } },
                    listOf(listOf<String?>(null) + layers.map { it.id }),
                    { id -> id?.let { state.nodeMap[it]?.name } ?: tr("None", "Не выбрано") },
                    icon = { id -> id?.let { state.nodeMap[it] }?.icon() ?: Icons.Outlined.Close },
                ) { t -> set { it.copy(target = t) } }
            }
            r.action == ProtoAction.CHANGE_TO -> {
                val variants = variantSet?.let { s -> state.nodes.variantsOf(s.id) }.orEmpty()
                val own = state.variantAround(n.id)?.id
                val options = variants.filter { it.id != own }
                if (options.isEmpty()) ProtoHint(tr("Add another variant to change to.", "Добавьте ещё один вариант, на который менять."))
                else SelectField<String?>(
                    tr("Variant", "Вариант"), r.target?.takeIf { t -> options.any { it.id == t } },
                    listOf(listOf<String?>(null) + options.map { it.id }),
                    { id -> id?.let { state.nodeMap[it]?.name } ?: tr("None", "Не выбрано") },
                    icon = { id -> if (id == null) Icons.Outlined.Close else Icons.Outlined.SwapHoriz },
                ) { t -> set { it.copy(target = t) } }
                ProtoHint(tr("Every instance of this component switches to that variant when played, keeping its own texts and colours.", "Каждый экземпляр этого компонента в просмотре переключается на этот вариант, сохраняя свои тексты и цвета."))
            }
            r.action == ProtoAction.OPEN_URL -> {
                var url by remember(n.id, i) { mutableStateOf(r.url) }
                OutlinedTextField(
                    url, { url = it; set("url") { old -> old.copy(url = it) } }, singleLine = true,
                    placeholder = { Text("https://t.me/noderaft") }, shape = app.maket.ui.theme.rounded(14.dp, 4.dp),
                    leadingIcon = { Icon(Icons.Outlined.Link, null) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                )
            }
            r.action.toMotion -> {
                if (moving.isEmpty()) ProtoHint(tr("Nothing moves on this screen yet: open Motion and animate a layer.", "На этом экране пока ничего не движется: откройте «Моушен» и анимируйте слой."))
                else {
                    // Nothing said: the one this layer is on, whatever screen it is copied to
                    val mine = state.restMap.timeOf(n.id)?.let { o -> if (moving.any { it.id == o }) o else top?.id }
                    SelectField<String?>(
                        tr("Whose animation", "Чья анимация"), r.target?.takeIf { t -> t != mine && moving.any { it.id == t } }, listOf(listOf<String?>(null) + moving.map { it.id }.filter { it != mine }),
                        { id -> state.restMap[id ?: mine]?.name ?: tr("None", "Не выбрано") }, icon = { id -> state.restMap[id ?: mine]?.icon() ?: Icons.Outlined.Animation },
                    ) { t -> set { it.copy(target = t) } }
                }
            }
            r.action == ProtoAction.BACK -> ProtoHint(tr("Goes to the previous screen, playing the way there backwards.", "Возвращает на предыдущий экран, проигрывая анимацию перехода в обратную сторону."))
            r.action == ProtoAction.CLOSE_OVERLAY -> ProtoHint(tr("Closes the overlay this layer is on (or the top one).", "Закрывает оверлей, на котором лежит этот слой (или верхний)."))
            else -> {}
        }
        // Overlay settings (kept on the overlay frame itself, like Figma)
        if ((r.action == ProtoAction.OPEN_OVERLAY || r.action == ProtoAction.SWAP_OVERLAY)) {
            r.target?.let { state.nodeMap[it] }?.let { OverlaySettingsBlock(state, it) }
        }
        // Animation
        val animated = r.action.toFrame || r.action.toLayer && !r.action.toVideo || r.action == ProtoAction.CHANGE_TO
        if (animated) {
            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 2.dp), color = colors.outlineVariant)
            val options = if (r.action.toLayer || r.action == ProtoAction.CHANGE_TO) listOf(ProtoAnim.INSTANT, ProtoAnim.SMART) else AnimOptions
            SelectField(
                tr("Animation", "Анимация"), r.anim, listOf(options),
                { if (r.action.toLayer && it == ProtoAnim.SMART) tr("Animate", "Плавно") else it.title() },
                icon = { Icons.Outlined.Timeline },
            ) { a -> set { it.copy(anim = a) } }
            if (r.anim.directional) {
                Connected(listOf(ProtoDir.LEFT, ProtoDir.RIGHT, ProtoDir.UP, ProtoDir.DOWN), r.dir, { it.arrow() }, { it.title() }) { d -> set { it.copy(dir = d) } }
                if (r.action.toFrame) ProtoSwitch(tr("Smart animate matching layers", "Умная анимация одинаковых слоёв"), r.smartMatch) { v -> set { it.copy(smartMatch = v) } }
            }
            if (r.anim != ProtoAnim.INSTANT) {
                AnimationPreview(r, Modifier.padding(horizontal = 12.dp))
                SelectField(
                    tr("Easing", "Плавность"), r.easing, EasingGroups, { it.title() },
                    preview = { e -> EasingGlyph(e, r.bezier, r.spring, Modifier.size(24.dp)) },
                ) { e ->
                    set { old ->
                        when (e) {
                            ProtoEasing.CUSTOM_BEZIER -> old.copy(easing = e, bezier = old.easing.bezierOf(old.bezier)?.toList() ?: listOf(0.42f, 0f, 0.58f, 1f))
                            ProtoEasing.CUSTOM_SPRING -> old.copy(easing = e, spring = old.easing.springOf(old.spring)?.toList() ?: listOf(100f, 15f, 1f))
                            else -> old.copy(easing = e)
                        }
                    }
                }
                if (r.easing == ProtoEasing.CUSTOM_BEZIER) BezierEditor(r.easing.bezierOf(r.bezier)!!) { b -> set("bezier") { it.copy(bezier = b.toList()) } }
                if (r.easing == ProtoEasing.CUSTOM_SPRING) SpringEditor(r.easing.springOf(r.spring)!!) { s -> set("spring") { it.copy(spring = s.toList()) } }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Duration", "Длительность"), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 4.dp))
                    if (r.easing.isSpring) {
                        Tip(tr("A spring takes as long as it needs to settle", "Пружина длится столько, сколько ей нужно, чтобы успокоиться")) {
                            Text("≈ ${r.motionMillis()} ms", style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, modifier = Modifier.padding(end = 12.dp))
                        }
                    } else NumberField("", r.duration.toFloat(), { v -> set("duration") { it.copy(duration = v.roundToInt().coerceIn(1, 10000)) } }, Modifier.width(120.dp), min = 1f, max = 10000f, step = 10f, suffix = "ms")
                }
            }
        }
    }
}

/** Waits for a key and shows its name (Key / gamepad trigger). */
@Composable
private fun KeyCapture(current: String, onKey: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val fr = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(52.dp)
            .then(
                if (app.maket.ui.theme.isExpressive) Modifier.clip(RoundedCornerShape(14.dp))
                    .background(if (focused) colors.secondaryContainer else colors.surfaceContainerHighest)
                    .border(if (focused) 2.dp else 0.dp, if (focused) colors.primary else Color.Transparent, RoundedCornerShape(14.dp))
                else app.maket.ui.components.fieldContainer(focused)
            )
            .focusRequester(fr).onFocusChanged { focused = it.isFocused }
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                val name = keyName(e.key)
                if (name != null) { onKey(name); Haptics.play(Haptic.TICK) }
                true
            }
            .focusable()
            .clickable { runCatching { fr.requestFocus() } }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Keyboard, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(tr("Key", "Клавиша"), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            Text(
                if (focused) tr("Press a key…", "Нажмите клавишу…") else current.ifEmpty { tr("Click and press a key", "Нажмите сюда и затем клавишу") },
                style = MaterialTheme.typography.bodyLarge, maxLines = 1,
            )
        }
        if (current.isNotEmpty()) Box(Modifier.clip(RoundedCornerShape(8.dp)).background(colors.surface).border(1.dp, colors.outlineVariant, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp)) {
            Text(current, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** A readable name of a key ("A", "Enter", "ArrowLeft", "Space"…), shared with Play mode. */
fun keyName(k: androidx.compose.ui.input.key.Key): String? {
    val K = androidx.compose.ui.input.key.Key
    return when (k) {
        K.Enter, K.NumPadEnter -> "Enter"
        K.Spacebar -> "Space"
        K.Escape -> null
        K.Tab -> "Tab"
        K.DirectionLeft -> "ArrowLeft"
        K.DirectionRight -> "ArrowRight"
        K.DirectionUp -> "ArrowUp"
        K.DirectionDown -> "ArrowDown"
        K.Backspace -> "Backspace"
        K.ButtonA -> "Gamepad A"
        K.ButtonB -> "Gamepad B"
        K.ButtonX -> "Gamepad X"
        K.ButtonY -> "Gamepad Y"
        else -> {
            val letters = listOf(K.A, K.B, K.C, K.D, K.E, K.F, K.G, K.H, K.I, K.J, K.K, K.L, K.M, K.N, K.O, K.P, K.Q, K.R, K.S, K.T, K.U, K.V, K.W, K.X, K.Y, K.Z)
            val li = letters.indexOf(k)
            if (li >= 0) return ('A' + li).toString()
            val digits = listOf(K.Zero, K.One, K.Two, K.Three, K.Four, K.Five, K.Six, K.Seven, K.Eight, K.Nine)
            val di = digits.indexOf(k)
            if (di >= 0) di.toString() else null
        }
    }
}

@Composable
private fun OverlaySettingsBlock(state: EditorState, target: Node) {
    val colors = MaterialTheme.colorScheme
    val o = target.overlay ?: OverlaySettings()
    fun set(key: String? = null, f: (OverlaySettings) -> OverlaySettings) = state.updateProto(target.id, key) { it.copy(overlay = f(it.overlay ?: OverlaySettings())) }
    Column(
        // Expressive: a tonal inset block; Material 3: an outlined card (12 dp)
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(app.maket.ui.theme.rounded(16.dp))
            .background(colors.surfaceContainerHighest)
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(tr("Overlay", "Оверлей") + " · " + target.name, style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.padding(horizontal = 14.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            OverlayPositionGrid(o.position) { p -> set { it.copy(position = p) } }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("Position", "Положение"), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                Text(o.position.title(), style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(4.dp))
                app.maket.ui.components.TonalChip(
                    selected = o.position == OverlayPos.MANUAL, onClick = { Haptics.play(Haptic.TICK); set { it.copy(position = OverlayPos.MANUAL) } },
                    label = { Text(OverlayPos.MANUAL.title()) },
                )
            }
        }
        if (o.position == OverlayPos.MANUAL) Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("X", o.x, { v -> set("ox") { it.copy(x = v) } }, Modifier.weight(1f))
            NumberField("Y", o.y, { v -> set("oy") { it.copy(y = v) } }, Modifier.weight(1f))
        }
        ProtoSwitch(tr("Close when clicking outside", "Закрывать нажатием снаружи"), o.closeOutside) { v -> set { it.copy(closeOutside = v) } }
        ProtoSwitch(tr("Background behind overlay", "Затемнять фон"), o.background != 0L) { v -> set { it.copy(background = if (v) 0x66000000L else 0L) } }
        if (o.background != 0L) Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0x40000000L, 0x66000000L, 0xA6000000L, 0x80FFFFFFL, 0x666750A4L).forEach { c ->
                val on = o.background == c
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(Color.White).background(Color(c))
                        .border(if (on) 3.dp else 1.dp, if (on) colors.primary else colors.outlineVariant, CircleShape)
                        .clickable { Haptics.play(Haptic.TICK); set { it.copy(background = c) } },
                )
            }
        }
    }
}

/** A little screen with the eight places an overlay can sit; tap one. */
@Composable
private fun OverlayPositionGrid(value: OverlayPos, onPick: (OverlayPos) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val cells = listOf(
        listOf(OverlayPos.TOP_LEFT, OverlayPos.TOP_CENTER, OverlayPos.TOP_RIGHT),
        listOf(null, OverlayPos.CENTER, null),
        listOf(OverlayPos.BOTTOM_LEFT, OverlayPos.BOTTOM_CENTER, OverlayPos.BOTTOM_RIGHT),
    )
    Column(
        Modifier.size(width = 72.dp, height = 96.dp).clip(RoundedCornerShape(12.dp)).background(colors.surface)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(12.dp)).padding(4.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        cells.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { p ->
                    if (p == null) Spacer(Modifier.size(20.dp)) else {
                        val on = p == value
                        Tip(p.title()) {
                            Box(Modifier.size(20.dp).clip(CircleShape).clickable { Haptics.play(Haptic.TICK); onPick(p) }, contentAlignment = Alignment.Center) {
                                Box(Modifier.size(if (on) 14.dp else 8.dp).clip(CircleShape).background(if (on) colors.primary else colors.outline))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScrollGroup(state: EditorState, n: Node, compact: Boolean) {
    ProtoGroup(tr("Scroll behavior", "Прокрутка"), compact) {
        val now = if (n.type == NodeType.FRAME) n.overflow else 0
        SelectField(
            tr("Overflow", "Переполнение"), now, listOf(listOf(0, 1, 2, 3)),
            { when (it) { 1 -> tr("Vertical", "Вертикальная"); 2 -> tr("Horizontal", "Горизонтальная"); 3 -> tr("Both directions", "В обе стороны"); else -> tr("No scrolling", "Без прокрутки") } },
            icon = { when (it) { 1 -> Icons.Outlined.SwapVert; 2 -> Icons.Outlined.SwapHoriz; 3 -> Icons.Outlined.Gesture; else -> Icons.Outlined.Close } },
        ) { v -> state.setScrolling(n.id, v) }
        if (now != 0) {
            // How much there is to scroll, or what to do so that there is something
            val r = remember(state.nodes, n) { scrollRange(state.nodes, n) }
            val far = maxOf(r.x, r.y)
            ProtoHint(
                if (far > 0.5f) tr("${far.toInt()} more fits past the edge: it scrolls in Play mode.", "За краем ещё ${far.toInt()} — это прокрутится в запуске.")
                else tr("Everything fits, so there is nothing to scroll. Make the frame smaller than what's in it: drag its edge.", "Всё помещается, прокручивать нечего. Сделайте фрейм меньше содержимого: потяните за его край.")
            )
            SelectField(
                tr("Past the end", "За краем"), runCatching { ScrollEdge.valueOf(state.page.protoEdge) }.getOrDefault(ScrollEdge.AUTO), listOf(ScrollEdge.entries.toList()),
                { when (it) {
                    ScrollEdge.AUTO -> tr("Automatic", "Автоматически")
                    ScrollEdge.IOS -> tr("Pulls and springs back (iOS)", "Оттягивается (iOS)")
                    ScrollEdge.ANDROID -> tr("Stretches (Android)", "Растягивается (Android)")
                    ScrollEdge.NONE -> tr("Just stops", "Просто останавливается")
                } },
                icon = { when (it) { ScrollEdge.NONE -> Icons.Outlined.Close; ScrollEdge.AUTO -> Icons.Outlined.TouchApp; else -> Icons.Outlined.SwapVert } },
            ) { v -> state.updatePage("protoEdge") { it.copy(protoEdge = if (v == ScrollEdge.AUTO) "" else v.name) } }
        } else ProtoHint(
            if (n.type == NodeType.GROUP) tr("The group becomes a window: what doesn't fit in it scrolls in Play mode.", "Группа станет окном: что не поместится, прокрутится в запуске.")
            else tr("Content outside the frame can scroll into view in Play mode.", "Содержимое за краем фрейма можно будет прокрутить в запуске.")
        )
    }
}

@Composable
private fun PositionGroup(state: EditorState, n: Node, scroller: Node, compact: Boolean) {
    ProtoGroup(tr("When scrolling", "При прокрутке"), compact) {
        val now = if (n.scrollFixed) 1 else if (n.scrollSticky) 2 else 0
        Connected(
            listOf(0, 2, 1), now,
            { when (it) { 1 -> Icons.Outlined.PanTool; 2 -> Icons.Outlined.Flag; else -> Icons.Outlined.SwapVert } },
            { when (it) { 1 -> tr("Fixed (stays in place)", "Закреплён на месте"); 2 -> tr("Sticks to the edge", "Прилипает к краю"); else -> tr("Scrolls with “${scroller.name}”", "Прокручивается с «${scroller.name}»") } },
        ) { v -> state.updateProto(n.id) { it.copy(scrollFixed = v == 1, scrollSticky = v == 2) } }
        ProtoHint(when (now) {
            1 -> tr("Stays in place — like a top bar or a button.", "Стоит на месте — как верхняя панель или кнопка.")
            2 -> tr("Moves with the content up to the edge, then stays there — like a section's title.", "Едет до края и остаётся там — как заголовок раздела.")
            else -> tr("Moves with the content.", "Двигается вместе с содержимым.")
        })
    }
}

// ------------------------------------------------------------------ easing pictures and editors

/** A tiny picture of an easing curve or a spring. */
@Composable
fun EasingGlyph(e: ProtoEasing, bezier: List<Float>, spring: List<Float>, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val r = Reaction(easing = e, bezier = bezier, spring = spring)
    Canvas(modifier) {
        val pad = size.minDimension * 0.12f
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        val p = Path()
        val steps = 32
        for (k in 0..steps) {
            val t = k / steps.toFloat()
            val y = r.ease(t)
            val x = pad + t * w
            val yy = pad + h - (y.coerceIn(-0.5f, 1.5f) * 0.7f + 0.15f) * h
            if (k == 0) p.moveTo(x, yy) else p.lineTo(x, yy)
        }
        drawPath(p, color, style = Stroke(size.minDimension * 0.08f, cap = StrokeCap.Round))
    }
}

/** Figma's custom bezier: drag the two handles; the curve and its numbers follow. */
@Composable
internal fun BezierEditor(b: FloatArray, shape: Modifier = Modifier.fillMaxWidth().aspectRatio(1.4f), live: Boolean = false, onChange: (FloatArray) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val change by androidx.compose.runtime.rememberUpdatedState(onChange)
    var cur by remember { mutableStateOf(b) }
    LaunchedEffect(b[0], b[1], b[2], b[3]) { cur = b }
    var sz by remember { mutableStateOf(Size.Zero) }
    // y range shown: -0.5 … 1.5
    fun toPx(x: Float, y: Float, s: Size): Offset {
        val pad = 14f * 3f
        val w = s.width - pad * 2
        val h = s.height - pad * 2
        return Offset(pad + x * w, pad + h - (y + 0.5f) / 2f * h)
    }
    fun fromPx(p: Offset, s: Size): Pair<Float, Float> {
        val pad = 14f * 3f
        val w = s.width - pad * 2
        val h = s.height - pad * 2
        return ((p.x - pad) / w).coerceIn(0f, 1f) to (((s.height - pad - p.y) / h) * 2f - 0.5f).coerceIn(-0.5f, 1.5f)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Box(
            shape.clip(app.maket.ui.theme.rounded(16.dp)).background(colors.surfaceContainerHighest)
                .onSizeChanged { sz = Size(it.width.toFloat(), it.height.toFloat()) }
                .pointerInput(Unit) {
                    var which = 0
                    detectDragGestures(
                        onDragStart = { p ->
                            val a = toPx(cur[0], cur[1], sz)
                            val c = toPx(cur[2], cur[3], sz)
                            which = if ((p - a).getDistance() <= (p - c).getDistance()) 0 else 1
                        },
                        onDragEnd = { change(cur) },
                    ) { ch, _ ->
                        val (x, y) = fromPx(ch.position, sz)
                        val n = cur.copyOf()
                        if (which == 0) { n[0] = (x * 100).roundToInt() / 100f; n[1] = (y * 100).roundToInt() / 100f }
                        else { n[2] = (x * 100).roundToInt() / 100f; n[3] = (y * 100).roundToInt() / 100f }
                        cur = n
                        if (live) change(n)
                        ch.consume()
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val s = size
                val p0 = toPx(0f, 0f, s)
                val p3 = toPx(1f, 1f, s)
                val p1 = toPx(cur[0], cur[1], s)
                val p2 = toPx(cur[2], cur[3], s)
                // Frame of 0…1
                drawRect(colors.outlineVariant, Offset(p0.x, p3.y), Size(p3.x - p0.x, p0.y - p3.y), style = Stroke(1.dp.toPx()))
                drawLine(colors.outline, p0, p1, 1.5.dp.toPx())
                drawLine(colors.outline, p3, p2, 1.5.dp.toPx())
                val path = Path()
                for (k in 0..64) {
                    val t = k / 64f
                    val u = 1 - t
                    val q = p0 * (u * u * u) + p1 * (3 * u * u * t) + p2 * (3 * u * t * t) + p3 * (t * t * t)
                    if (k == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y)
                }
                drawPath(path, colors.primary, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                listOf(p1, p2).forEach {
                    drawCircle(colors.surface, 9.dp.toPx(), it)
                    drawCircle(colors.primary, 9.dp.toPx(), it, style = Stroke(2.5.dp.toPx()))
                }
                drawCircle(colors.primary, 4.dp.toPx(), p0)
                drawCircle(colors.primary, 4.dp.toPx(), p3)
            }
        }
        Text(
            "cubic-bezier(${cur.joinToString(", ") { fmt(it) }})",
            style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 6.dp),
        )
    }
}

@Composable
internal fun SpringEditor(sp: FloatArray, onChange: (FloatArray) -> Unit) {
    val names = listOf(tr("Stiffness", "Жёсткость"), tr("Damping", "Затухание"), tr("Mass", "Масса"))
    val ranges = listOf(1f..1000f, 0f..100f, 0.1f..10f)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        names.forEachIndexed { k, name ->
            var v by remember(k) { mutableFloatStateOf(sp[k]) }
            LaunchedEffect(sp[k]) { v = sp[k] }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(fmt(v), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Slider(
                value = v.coerceIn(ranges[k].start, ranges[k].endInclusive), valueRange = ranges[k],
                onValueChange = { nv -> v = if (k == 2) (nv * 10f).roundToInt() / 10f else nv.roundToInt().toFloat() },
                onValueChangeFinished = { val n = sp.copyOf(); n[k] = v; onChange(n) },
            )
        }
    }
}

// ------------------------------------------------------------------ animation preview

/**
 * The chosen animation playing on two little screens, over and over (Figma's preview): what Move in,
 * Push or a bouncy spring will look like before pressing Play.
 */
@Composable
fun AnimationPreview(r: Reaction, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    var p by remember { mutableFloatStateOf(0f) }
    val rr = r.canonical()
    LaunchedEffect(rr.anim, rr.dir, rr.easing, rr.duration, rr.bezier, rr.spring, rr.action) {
        while (true) {
            p = 0f
            kotlinx.coroutines.delay(450)
            val ms = rr.motionMillis().coerceAtLeast(1)
            val t0 = withFrameNanos { it }
            var done = false
            while (!done) withFrameNanos { now ->
                val e = (now - t0) / 1_000_000f / ms
                p = e.coerceAtMost(1f)
                done = e >= 1f
            }
            kotlinx.coroutines.delay(800)
        }
    }
    val a = colors.surfaceContainerLowest
    val bColor = colors.primaryContainer
    val accent = colors.primary
    val line = colors.outlineVariant
    Box(modifier.fillMaxWidth().height(112.dp).clip(app.maket.ui.theme.rounded(16.dp)).background(colors.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(width = 54.dp, height = 96.dp)) {
            val w = size.width
            val h = size.height
            val t = rr.ease(p)
            val rad = CornerRadius(8.dp.toPx())
            fun DrawScope.screenA(alpha: Float) {
                drawRoundRect(a.copy(alpha = alpha), Offset.Zero, size, rad)
                drawCircle(accent.copy(alpha = alpha), w * 0.14f, Offset(w * 0.24f, h * 0.14f))
                drawRoundRect(line.copy(alpha = alpha), Offset(w * 0.12f, h * 0.3f), Size(w * 0.76f, h * 0.07f), CornerRadius(4f))
                drawRoundRect(line.copy(alpha = alpha), Offset(w * 0.12f, h * 0.42f), Size(w * 0.5f, h * 0.07f), CornerRadius(4f))
                drawRoundRect(line.copy(alpha = alpha), Offset(w * 0.12f, h * 0.6f), Size(w * 0.76f, h * 0.26f), CornerRadius(8f))
            }
            fun DrawScope.screenB(alpha: Float) {
                drawRoundRect(bColor.copy(alpha = alpha), Offset.Zero, size, rad)
                drawRoundRect(accent.copy(alpha = alpha), Offset(w * 0.12f, h * 0.1f), Size(w * 0.76f, h * 0.34f), CornerRadius(10f))
                drawRoundRect(accent.copy(alpha = 0.4f * alpha), Offset(w * 0.12f, h * 0.52f), Size(w * 0.6f, h * 0.07f), CornerRadius(4f))
                drawRoundRect(accent.copy(alpha = 0.4f * alpha), Offset(w * 0.12f, h * 0.64f), Size(w * 0.4f, h * 0.07f), CornerRadius(4f))
            }
            clipRect {
                when {
                    rr.action == ProtoAction.OPEN_OVERLAY || rr.action == ProtoAction.SWAP_OVERLAY -> {
                        screenA(1f)
                        drawRect(Color.Black.copy(alpha = 0.3f * t.coerceIn(0f, 1f)))
                        val ow = w * 0.8f
                        val oh = h * 0.4f
                        val poses = posesOf(if (rr.anim == ProtoAnim.MOVE_OUT || rr.anim == ProtoAnim.SLIDE_OUT) ProtoAnim.MOVE_IN else rr.anim, rr.dir, t, w, h)
                        val pz = poses.to
                        withTransform({ translate((w - ow) / 2f + pz.dx, (h - oh) / 2f + pz.dy) }) {
                            drawRoundRect(bColor.copy(alpha = pz.alpha * (if (rr.anim == ProtoAnim.SMART) t.coerceIn(0f, 1f) else 1f)), Offset.Zero, Size(ow, oh), CornerRadius(12f))
                            drawRoundRect(accent.copy(alpha = pz.alpha * 0.6f), Offset(ow * 0.1f, oh * 0.2f), Size(ow * 0.5f, oh * 0.16f), CornerRadius(4f))
                        }
                    }
                    rr.action.toLayer -> {
                        screenA(1f)
                        if (rr.action == ProtoAction.SCROLL_TO) {
                            drawRoundRect(accent, Offset(w * 0.12f, h * 0.6f - t * h * 0.4f), Size(w * 0.76f, h * 0.2f), CornerRadius(8f))
                        } else drawCircle(accent.copy(alpha = t.coerceIn(0f, 1f)), w * 0.18f * (0.6f + 0.4f * t), Offset(w * 0.5f, h * 0.72f))
                    }
                    rr.anim == ProtoAnim.SMART -> {
                        // Matching layers glide: the dot grows into the card, the screen tints
                        drawRoundRect(androidx.compose.ui.graphics.lerp(a, bColor, t.coerceIn(0f, 1f)), Offset.Zero, size, rad)
                        val x = w * (0.1f + (0.12f - 0.1f) * t)
                        val y = h * (0.0f + 0.1f * t)
                        val cw = w * (0.28f + (0.76f - 0.28f) * t)
                        val ch = h * (0.28f * (1f - t) * 0.5f + 0.34f * t)
                        drawRoundRect(accent, Offset(x + (1f - t) * w * 0.0f, y + (1f - t) * h * 0.05f), Size(cw, ch.coerceAtLeast(4f)), CornerRadius(10f + (1f - t) * 20f))
                        drawRoundRect(line.copy(alpha = 1f - t.coerceIn(0f, 1f)), Offset(w * 0.12f, h * 0.6f), Size(w * 0.76f, h * 0.26f), CornerRadius(8f))
                    }
                    else -> {
                        val ps = posesOf(rr.anim, rr.dir, t, w, h)
                        fun DrawScope.at(pose: app.maket.editor.Pose, draw: DrawScope.(Float) -> Unit) {
                            withTransform({ translate(pose.dx, pose.dy); scale(pose.scale, pose.scale, Offset(w / 2f, h / 2f)) }) { draw(pose.alpha.coerceIn(0f, 1f)) }
                        }
                        val from = ps.from
                        if (!ps.toOnTop) at(ps.to) { screenB(it) }
                        if (from != null) at(from) { screenA(it) }
                        if (ps.toOnTop) at(ps.to) { screenB(it) }
                    }
                }
            }
            drawRoundRect(line, Offset.Zero, size, rad, style = Stroke(1.dp.toPx()))
        }
    }
}

// ------------------------------------------------------------------ phone: bar and sheet

/** Phone: the bottom bar while prototyping — leave, open the interactions, play. */
@Composable
fun PrototypeBar(state: EditorState, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val n = state.selectedNodes.singleOrNull()
    if (!app.maket.ui.theme.isExpressive) {
        // Material 3: the same docked bottom app bar as the tools — leave, what is selected, interactions, Play FAB
        val count = n?.allInteractions?.size ?: 0
        // Material 3 docked toolbar, 64 dp, surface container
        Surface(color = colors.surfaceContainer, shadowElevation = 3.dp, modifier = modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().height(64.dp).padding(start = 4.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                app.maket.ui.components.TipIconButton(Icons.Outlined.Close, tr("Back to design", "Вернуться к дизайну"), { Haptics.play(Haptic.CLICK); state.setPrototypeMode(false) })
                Column(Modifier.weight(1f).padding(start = 4.dp, end = 8.dp)) {
                    Text(n?.name ?: tr("Prototype", "Прототип"), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when {
                            n == null -> tr("Select a layer to connect", "Выберите слой, чтобы связать")
                            count == 0 -> tr("Drag ⊕ onto a frame", "Тяните ⊕ на фрейм")
                            else -> tr("$count interaction" + (if (count == 1) "" else "s"), "Взаимодействий: $count")
                        },
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                val on = state.dockOpen
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(if (on) colors.secondaryContainer else Color.Transparent)
                        .clickable { Haptics.play(Haptic.CLICK); state.dockOpen = !on }
                        .semantics { contentDescription = tr("Interactions", "Взаимодействия") },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Tune, null, tint = if (on) colors.onSecondaryContainer else colors.onSurfaceVariant) }
                Spacer(Modifier.width(12.dp))
                androidx.compose.material3.FloatingActionButton(
                    onClick = { Haptics.play(Haptic.CLICK); state.play() },
                    containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer,
                    elevation = androidx.compose.material3.FloatingActionButtonDefaults.bottomAppBarFabElevation(),
                ) { Icon(Icons.Outlined.PlayArrow, tr("Play", "Запустить")) }
            }
        }
        return
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // Expressive: prototyping gets its own vibrant toolbar (tertiary container), so the mode reads at a glance
        Surface(shape = app.maket.ui.theme.floatingBarShape(), color = colors.tertiaryContainer, contentColor = colors.onTertiaryContainer, shadowElevation = 6.dp, modifier = Modifier.weight(1f, fill = false).height(64.dp)) {
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                app.maket.ui.components.TipIconButton(Icons.Outlined.Close, tr("Back to design", "Вернуться к дизайну"), { Haptics.play(Haptic.CLICK); state.setPrototypeMode(false) })
                Column(
                    Modifier.weight(1f, fill = false).widthIn(min = 120.dp).clip(RoundedCornerShape(20.dp))
                        .clickable { Haptics.play(Haptic.CLICK); state.dockOpen = !state.dockOpen }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        n?.name ?: tr("Prototype", "Прототип"),
                        style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val count = n?.allInteractions?.size ?: 0
                    Text(
                        when {
                            n == null -> tr("Select a layer to connect", "Выберите слой, чтобы связать")
                            count == 0 -> tr("Drag ⊕ onto a frame", "Тяните ⊕ на фрейм")
                            else -> tr("$count interaction" + (if (count == 1) "" else "s"), "Взаимодействий: $count")
                        },
                        style = MaterialTheme.typography.bodySmall, color = colors.onTertiaryContainer.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                val on = state.dockOpen
                Box(
                    // On a vibrant toolbar the chosen button is a surface-container circle
                    Modifier.size(48.dp).clip(CircleShape).background(if (on) colors.surfaceContainer else Color.Transparent)
                        .clickable { Haptics.play(Haptic.CLICK); state.dockOpen = !on }
                        .semantics { contentDescription = tr("Interactions", "Взаимодействия") },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Tune, null, tint = if (on) colors.onSurface else colors.onTertiaryContainer) }
            }
        }
        val fab = remember { MutableInteractionSource() }
        androidx.compose.material3.FloatingActionButton(
            onClick = { Haptics.play(Haptic.CLICK); state.play() },
            containerColor = colors.primary, contentColor = colors.onPrimary,
            interactionSource = fab, modifier = Modifier.pressScale(fab, 0.9f),
        ) { Icon(Icons.Outlined.PlayArrow, tr("Play", "Запустить")) }
    }
}

/**
 * Phone: the prototype panel as the same morphing sheet as the other panels — it opens as a floating card,
 * grows to the full screen when pulled (or scrolled) up, shrinks and closes when swiped down. It never
 * moves the canvas.
 */
@Composable
fun PrototypeDock(state: EditorState, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val n = state.selectedNodes.singleOrNull()
    val sheet = app.maket.ui.components.rememberMorphSheetState { state.dockOpen = false }
    val dens = androidx.compose.ui.platform.LocalDensity.current
    val top = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val maxH = with(dens) { state.canvasSize.height.toDp() }
    if (maxH <= 0.dp) return
    app.maket.ui.components.MorphSheetSurface(sheet, maxH, modifier, halfFraction = 0.5f, topGap = top + 8.dp) { drag ->
        Row(Modifier.fillMaxWidth().then(drag).padding(start = 16.dp, end = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(colors.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.TouchApp, null, Modifier.size(20.dp), tint = colors.onPrimaryContainer)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(n?.name ?: tr("Prototype", "Прототип"), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (n == null) tr("Flows and settings", "Потоки и настройки") else tr("Interactions", "Взаимодействия"),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                )
            }
            // The sheet has its handle: swipe it down to close (no extra cross)
        }
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxWidth().weight(1f).sheetWindow(scroll).verticalScroll(scroll).padding(bottom = 8.dp)) {
            PrototypePanel(state, compact = true)
        }
    }
}


// ------------------------------------------------------------------ quick connect and first steps

/**
 * A tap on ⊕: the other screens in a strip — tap one to connect the layer to it (or open it as an
 * overlay), no dragging across a zoomed-out canvas. Back and "more" are one tap away too.
 */
@Composable
fun ConnectPicker(state: EditorState, fromId: String?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val from = fromId?.let { state.nodeMap[it] } ?: return
    val own = state.topFrameOf(from.id)?.id
    val frames = state.topFrames().filter { it.id != own && it.rotation == 0f }.sortedWith(compareBy({ it.y }, { it.x }))
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(cacheSize = 64)
    var overlay by remember(from.id) { mutableStateOf(false) }
    fun done(text: String) {
        state.protoPick = null
        Haptics.play(Haptic.CONFIRM)
        state.toast(text)
    }
    Surface(shape = app.maket.ui.theme.rounded(28.dp, 16.dp), color = app.maket.ui.theme.chromeColor(), shadowElevation = 6.dp, modifier = modifier.widthIn(max = 640.dp).fillMaxWidth()) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(colors.primary), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(20.dp), tint = colors.onPrimary)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("Connect “${from.name}”", "Связать «${from.name}»"), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (overlay) tr("Tap a frame to open it over the screen", "Нажмите фрейм — он откроется поверх экрана") else tr("Tap the frame to go to", "Нажмите фрейм, куда перейти"),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                app.maket.ui.components.TipIconButton(Icons.Outlined.Close, tr("Close", "Закрыть"), { state.protoPick = null })
            }
            Spacer(Modifier.height(10.dp))
            if (frames.isEmpty()) ProtoHint(tr("Add another frame to go to.", "Добавьте ещё один фрейм, чтобы было куда перейти."))
            else app.maket.ui.components.LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(frames.size, key = { frames[it].id }) { i ->
                    val f = frames[i]
                    val interaction = remember { MutableInteractionSource() }
                    Column(
                        Modifier.width(92.dp).pressScale(interaction, 0.94f).clip(app.maket.ui.theme.rounded(16.dp))
                            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) {
                                state.addInteraction(from.id, f.id, forceAction = if (overlay) ProtoAction.OPEN_OVERLAY else ProtoAction.NAVIGATE)
                                done(tr("Connected to “${f.name}”", "Связано с «${f.name}»"))
                            }
                            .padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        FrameThumb(state, f, measurer, Modifier.fillMaxWidth().height(116.dp))
                        Spacer(Modifier.height(6.dp))
                        Text(f.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            app.maket.ui.components.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    app.maket.ui.components.TonalChip(
                        selected = overlay, onClick = { Haptics.play(Haptic.TICK); overlay = !overlay },
                        label = { Text(tr("As overlay", "Поверх экрана")) },
                        leadingIcon = { Icon(Icons.Outlined.Layers, null, Modifier.size(18.dp)) },
                    )
                }
                item {
                    app.maket.ui.components.TonalChip(
                        selected = false,
                        onClick = {
                            state.addInteraction(from.id, forceAction = ProtoAction.BACK)
                            done(tr("Goes back", "Возвращает назад"))
                        },
                        label = { Text(tr("Back", "Назад")) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, Modifier.size(18.dp)) },
                    )
                }
                item {
                    app.maket.ui.components.TonalChip(
                        selected = false,
                        onClick = {
                            state.protoPick = null
                            state.addInteraction(from.id)
                            state.dockOpen = true
                        },
                        label = { Text(tr("Other action…", "Другое действие…")) },
                        leadingIcon = { Icon(Icons.Outlined.Tune, null, Modifier.size(18.dp)) },
                    )
                }
            }
        }
    }
}

/** A frame drawn small, as it looks. */
@Composable
private fun FrameThumb(state: EditorState, f: Node, measurer: androidx.compose.ui.text.TextMeasurer, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerHighest).border(1.dp, colors.outlineVariant, RoundedCornerShape(12.dp))) {
        Canvas(Modifier.fillMaxSize().padding(6.dp)) {
            val k = minOf(size.width / f.w.coerceAtLeast(1f), size.height / f.h.coerceAtLeast(1f))
            val ox = (size.width - f.w * k) / 2f
            val oy = (size.height - f.h * k) / 2f
            val env = RenderEnv(measurer, state.document.images, state.imageCache, pages = state.document.pages)
            withTransform({ translate(ox, oy); scale(k, k, Offset.Zero); translate(-f.x, -f.y) }) {
                drawNode(f.copy(rotation = 0f), state.tree, env)
            }
        }
    }
}

/**
 * Prototype mode's first steps, on the canvas: the step you're on is highlighted and each one ticks off
 * by itself. Closed for good with "Got it", and not shown at all when tips are off in Settings.
 */
@Composable
fun ProtoCoach(state: EditorState, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val n = state.selectedNodes.singleOrNull()
    val connected = state.page.nodes.any { it.allInteractions.isNotEmpty() && it.libKey == null || it.interactions.isNotEmpty() }
    val steps = listOf(
        tr("Select a button, card or any layer", "Выберите кнопку, карточку или любой слой") to (n != null),
        tr("Drag its ⊕ onto a frame — or tap ⊕", "Тяните его ⊕ на фрейм — или нажмите ⊕") to (n != null && n.allInteractions.isNotEmpty()),
        tr("Press Play and try it", "Нажмите «Запустить» и попробуйте") to false,
    )
    val active = steps.indexOfFirst { !it.second }.let { if (it < 0) 2 else it }
    Surface(shape = app.maket.ui.theme.floatingCardShape(), color = app.maket.ui.theme.chromeColor(), shadowElevation = 3.dp, modifier = modifier.widthIn(max = 520.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.TouchApp, null, Modifier.size(20.dp), tint = colors.primary)
                Spacer(Modifier.width(10.dp))
                Text(tr("Connect screens into an app", "Свяжите экраны в приложение"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                androidx.compose.material3.TextButton(onClick = { Haptics.play(Haptic.CLICK); onDone() }) { Text(tr("Got it", "Понятно")) }
            }
            steps.forEachIndexed { i, (text, done) ->
                val on = i == active
                val bg by animateColorAsState(if (on) colors.secondaryContainer else Color.Transparent, label = "cs")
                Row(
                    Modifier.fillMaxWidth().padding(end = 8.dp, top = 2.dp).clip(app.maket.ui.theme.rounded(14.dp, 50.dp)).background(bg).padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(24.dp).clip(CircleShape).background(if (done) colors.primary else if (on) colors.primaryContainer else colors.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (done) Icon(Icons.Outlined.Check, null, Modifier.size(16.dp), tint = colors.onPrimary)
                        else Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = if (on) colors.onPrimaryContainer else colors.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text, style = MaterialTheme.typography.bodyMedium,
                        color = if (done) colors.onSurfaceVariant else colors.onSurface,
                        textDecoration = if (done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                    )
                }
            }
            if (connected && active == 2) Spacer(Modifier.height(2.dp))
        }
    }
}
