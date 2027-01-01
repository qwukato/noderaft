// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.input.pointer.isShiftPressed
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyRow as FoundationLazyRow
import androidx.compose.foundation.horizontalScroll as foundationHorizontalScroll
import androidx.compose.ui.composed
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.maket.editor.fmt

/** Icon button with a plain M3 tooltip (shown on hover or long press). */
@Composable
fun TipIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
) {
    TipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        if (!app.maket.ui.theme.isExpressive) {
            IconButton(onClick = onClick, enabled = enabled, modifier = modifier) {
                Icon(icon, contentDescription = label, tint = tint ?: androidx.compose.material3.LocalContentColor.current)
            }
        } else {
            // Expressive icon button: the round state layer squares off while pressed (shape morph on the fast
            // spatial spring) and the icon gives a little squeeze
            val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val k by androidx.compose.animation.core.animateFloatAsState(if (pressed) 1f else 0f, app.maket.ui.Motion.fastSpatial(), label = "ibm")
            val c = tint ?: androidx.compose.material3.LocalContentColor.current
            Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(40.dp)
                        .clip(RoundedCornerShape(androidx.compose.ui.unit.lerp(20.dp, 10.dp, k.coerceIn(0f, 1.2f))))
                        .clickable(enabled = enabled, interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = onClick)
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, null, Modifier.graphicsLayer { val sc = 1f - 0.1f * k; scaleX = sc; scaleY = sc }, tint = if (enabled) c else c.copy(alpha = 0.38f))
                }
            }
        }
    }
}

/** Shows [label] in a plain M3 tooltip on long press (or hover) over [content]. */
@Composable
fun Tip(label: String, content: @Composable () -> Unit) {
    TipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
        content = content,
    )
}

/** Toggle icon button that shows its selected state with a secondary-container fill (M3 toggle). */
@Composable
fun TipToggleButton(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    TipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        IconToggleButton(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier.size(size),
            colors = IconButtonDefaults.iconToggleButtonColors(
                checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().height(40.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

/**
 * Compact numeric field used in the design panel.
 * Drag horizontally on the label to scrub the value (like Figma).
 */
@Composable
fun NumberField(
    label: String,
    value: Float,
    onValue: (Float) -> Unit,
    modifier: Modifier = Modifier,
    min: Float = -100000f,
    max: Float = 100000f,
    step: Float = 1f,
    suffix: String = "",
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    onFocus: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val expressiveUi = app.maket.ui.theme.isExpressive
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(TextFieldValue(fmt(value))) }
    var dirty by remember { mutableStateOf(false) }
    LaunchedEffect(value, focused) {
        if (!focused) text = TextFieldValue(fmt(value))
    }
    val current by rememberUpdatedState(value)
    val onValueLatest by rememberUpdatedState(onValue)
    fun commit() {
        // Only apply what the user actually typed — never re-apply a stale value on focus loss
        if (!dirty) {
            text = TextFieldValue(fmt(current))
            return
        }
        dirty = false
        val parsed = evalNumber(text.text)
        if (parsed != null) {
            val v = parsed.coerceIn(min, max)
            if (v != current) onValueLatest(v)
            text = TextFieldValue(fmt(v))
        } else text = TextFieldValue(fmt(current))
    }
    var scrubbing by remember { mutableStateOf(false) }
    Row(
        modifier
            .height(44.dp)
            // Press and slide sideways anywhere on the field to change the value (like Figma's scrubbing)
            .pointerInput(enabled, step, min, max) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    // A finger, the left button — or the wheel pressed, which works on a field being typed in too
                    var ev0 = awaitPointerEvent(PointerEventPass.Initial)
                    while (ev0.changes.none { it.changedToDownIgnoreConsumed() }) ev0 = awaitPointerEvent(PointerEventPass.Initial)
                    val down = ev0.changes.first { it.changedToDownIgnoreConsumed() }
                    val mouse = down.type == androidx.compose.ui.input.pointer.PointerType.Mouse
                    val middle = mouse && ev0.buttons.isTertiaryPressed
                    if (mouse && !middle && !ev0.buttons.isPrimaryPressed) return@awaitEachGesture
                    if (focused && !middle) return@awaitEachGesture
                    if (middle) down.consume()
                    val slop = if (mouse) 3.dp.toPx() else viewConfiguration.touchSlop
                    var start: Float? = null
                    var way = 0f
                    var drag: EndlessDrag? = null
                    var keys = ev0.keyboardModifiers
                    /** The mouse: evenly, a step every 2 dp. Shift — ten times faster, Alt — ten times finer. */
                    fun go(px: Float) {
                        val from = start ?: return
                        way += px / density / 2f * (if (keys.isShiftPressed) 10f else if (keys.isAltPressed) 0.1f else 1f)
                        // (at the end of what the value may be, the way back starts at once)
                        if (step != 0f) way = way.coerceIn(((if (step > 0) min else max) - from) / step, ((if (step > 0) max else min) - from) / step)
                        val whole = if (keys.isAltPressed) kotlin.math.round(way * 10f) / 10f else kotlin.math.round(way)
                        val v = (from + whole * step).coerceIn(min, max)
                        if (v != current) onValueLatest(v)
                    }
                    var acc = 0f
                    var lastSteps = 0
                    while (true) {
                        val ev = awaitDrag(drag, ::go)
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) {
                            if (start != null) ch.consume()
                            break
                        }
                        val d = ch.position - down.position
                        if (start == null) {
                            if (!middle && kotlin.math.abs(d.y) > slop && kotlin.math.abs(d.y) > kotlin.math.abs(d.x)) break // vertical: let the list scroll
                            if (kotlin.math.abs(d.x) > slop) {
                                start = current
                                scrubbing = true
                                focusManager.clearFocus()
                                if (mouse) drag = EndlessDrag(ch.position.x)
                            }
                        }
                        if (start != null && mouse) {
                            keys = ev.keyboardModifiers
                            drag?.let { go(it.by(ch.position.x)) }
                            ch.consume()
                        } else if (start != null) {
                            acc = (ch.position.x - down.position.x) / density
                            // Finer near the start, faster for long swipes
                            val px = acc
                            val steps = (kotlin.math.sign(px) * (kotlin.math.abs(px) / 4f + (kotlin.math.abs(px) / 60f).let { it * it })).toInt()
                            if (steps != lastSteps) {
                                lastSteps = steps
                                val v = (start + steps * step).coerceIn(min, max)
                                if (v != current) {
                                    onValueLatest(v)
                                    app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK)
                                }
                            }
                            ch.consume()
                        }
                    }
                    scrubbing = false
                }
            }
            .then(fieldContainer(focused || scrubbing, enabled)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .then(if (label.isEmpty() && leading == null) Modifier.width(12.dp) else Modifier.widthIn(min = 32.dp).padding(start = 12.dp, end = 6.dp))
                .fillMaxHeight()
                .pointerHoverIcon(if (app.maket.platform.isDesktopPlatform) app.maket.platform.resizeHorizontalPointer else PointerIcon.Hand),
            contentAlignment = Alignment.Center,
        ) {
            if (leading != null) leading()
            else Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
        }
        BasicTextField(
            value = text,
            onValueChange = {
                if (it.text != text.text) dirty = true
                text = it
            },
            enabled = enabled,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f)),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commit(); focusManager.clearFocus() }),
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
                .onFocusChanged {
                    if (focused && !it.isFocused) commit()
                    if (!focused && it.isFocused) {
                        text = text.copy(selection = TextRange(0, text.text.length))
                        onFocus?.invoke()
                    }
                    focused = it.isFocused
                }
                .onPreviewKeyEvent { e ->
                    // Nothing typed here yet: Ctrl+Z is about the design (say, a slider pulled while this field had the keyboard)
                    if ((!dirty || text.text == fmt(current)) && EditorUndo.take(e)) {
                        if (e.type == KeyEventType.KeyDown) { dirty = false; focusManager.clearFocus() }
                        return@onPreviewKeyEvent true
                    }
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (e.key) {
                        Key.Enter, Key.NumPadEnter -> { commit(); focusManager.clearFocus(); true }
                        Key.DirectionUp -> { onValueLatest((current + step * if (e.isShiftPressed) 10f else 1f).coerceIn(min, max)); true }
                        Key.DirectionDown -> { onValueLatest((current - step * if (e.isShiftPressed) 10f else 1f).coerceIn(min, max)); true }
                        Key.Escape -> { text = TextFieldValue(fmt(current)); focusManager.clearFocus(); true }
                        else -> false
                    }
                },
        )
        if (suffix.isNotEmpty()) {
            Text(suffix, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(end = 10.dp))
        }
    }
}

/**
 * The container of a compact input. Expressive: a tonal box with medium corners and a 2 dp primary outline while
 * active. Material 3: the filled text field — 4 dp top corners and an active indicator along the bottom
 * (1 dp on-surface-variant, 2 dp primary while focused).
 */
@Composable
fun fieldContainer(active: Boolean, enabled: Boolean = true): Modifier {
    val colors = MaterialTheme.colorScheme
    return if (app.maket.ui.theme.isExpressive) Modifier
        .clip(MaterialTheme.shapes.medium)
        .background(colors.surfaceContainerHighest)
        .border(
            width = if (active) 2.dp else 0.dp,
            color = if (active) colors.primary else Color.Transparent,
            shape = MaterialTheme.shapes.medium,
        )
    else Modifier
        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
        .background(colors.surfaceContainerHighest)
        .drawWithContent {
            drawContent()
            val t = (if (active) 2.dp else 1.dp).toPx()
            drawRect(
                if (!enabled) colors.onSurface.copy(alpha = 0.38f) else if (active) colors.primary else colors.outline,
                topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - t),
                size = androidx.compose.ui.geometry.Size(size.width, t),
            )
        }
}

/** Parses numbers and simple arithmetic like "100+20", "50*2", "1,5". */
fun evalNumber(raw: String): Float? {
    val s = raw.replace(',', '.').replace(" ", "").replace("%", "").replace("°", "")
    if (s.isEmpty()) return null
    s.toFloatOrNull()?.let { return it }
    val ops = listOf('+', '-', '*', '/')
    val idx = s.indexOfLast { it in ops }
    if (idx <= 0) return null
    val a = evalNumber(s.substring(0, idx)) ?: return null
    val b = s.substring(idx + 1).toFloatOrNull() ?: return null
    return when (s[idx]) {
        '+' -> a + b
        '-' -> a - b
        '*' -> a * b
        '/' -> if (b == 0f) null else a / b
        else -> null
    }
}

/** Color swatch with a checkerboard behind transparent colors. */
@Composable
fun ColorSwatch(color: Color, modifier: Modifier = Modifier, size: Dp = 24.dp, onClick: (() -> Unit)? = null) {
    val outline = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        modifier
            .size(size)
            .clip(MaterialTheme.shapes.extraSmall)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        if (color.alpha < 1f) {
            val cell = this.size.width / 4f
            for (i in 0 until 4) for (j in 0 until 4) {
                drawRect(
                    if ((i + j) % 2 == 0) Color(0xFFFFFFFF) else Color(0xFFDDDDDD),
                    Offset(i * cell, j * cell), Size(cell, cell),
                )
            }
        }
        drawRect(color)
        drawRect(outline, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
    }
}

@Composable
fun RenameDialog(title: String, initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val colors = MaterialTheme.colorScheme
    AnimatedDialog(onDismissRequest = onDismiss) {
        DialogCard(
            title, icon = androidx.compose.material.icons.Icons.Outlined.Edit,
            buttons = {
                TextButton(onClick = onDismiss) { Text(app.maket.ui.tr("Cancel", "Отмена")) }
                // Material 3 dialogs end with text buttons; Expressive keeps a filled confirm
                if (app.maket.ui.theme.isExpressive) androidx.compose.material3.Button(onClick = { onConfirm(value.text) }, enabled = value.text.isNotBlank()) { Text(app.maket.ui.tr("Save", "Сохранить")) }
                else TextButton(onClick = { onConfirm(value.text) }, enabled = value.text.isNotBlank()) { Text(app.maket.ui.tr("Save", "Сохранить")) }
            },
        ) {
            // Filled, borderless field: the M3 look Pixel uses in its own rename dialogs
            androidx.compose.material3.TextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                label = { Text(app.maket.ui.tr("Name", "Название")) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (value.text.isNotBlank()) onConfirm(value.text) }),
                // Expressive: a borderless rounded field; Material 3: the standard filled field (4 dp top, indicator)
                shape = if (app.maket.ui.theme.isExpressive) RoundedCornerShape(16.dp) else androidx.compose.material3.TextFieldDefaults.shape,
                colors = if (app.maket.ui.theme.isExpressive) androidx.compose.material3.TextFieldDefaults.colors(
                    focusedContainerColor = colors.surfaceContainerHighest,
                    unfocusedContainerColor = colors.surfaceContainerHighest,
                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                ) else androidx.compose.material3.TextFieldDefaults.colors(),
                trailingIcon = if (value.text.isNotEmpty()) ({
                    IconButton(onClick = { value = TextFieldValue("") }) { Icon(androidx.compose.material.icons.Icons.Outlined.Cancel, app.maket.ui.tr("Clear", "Очистить"), tint = colors.onSurfaceVariant) }
                }) else null,
                modifier = Modifier.fillMaxWidth().takesFocus(),
            )
        }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AnimatedDialog(onDismissRequest = onDismiss) {
        DialogCard(
            title, icon = androidx.compose.material.icons.Icons.Outlined.Delete, iconTint = colors.error,
            buttons = {
                TextButton(onClick = onDismiss) { Text(app.maket.ui.tr("Cancel", "Отмена")) }
                if (app.maket.ui.theme.isExpressive) androidx.compose.material3.Button(
                    onClick = { onConfirm(); onDismiss() },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError),
                ) { Text(confirm) }
                // Material 3: the destructive action is a text button in the error colour
                else TextButton(onClick = { onConfirm(); onDismiss() }, colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = colors.error)) { Text(confirm) }
            },
        ) {
            Text(text, textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = colors.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun LabeledRow(label: String, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        content()
    }
}

@Composable
fun HintText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
fun Dot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(8.dp).clip(CircleShape).background(color))
}

@Composable
fun SpacedColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

/**
 * M3 Expressive connected button group: joined segments with tight inner corners and fully
 * rounded outer ends. The pressed segment rounds its inner corners (shape morph).
 */
@Composable
fun ConnectedActions(
    items: List<Triple<ImageVector, String, () -> Unit>>,
    modifier: Modifier = Modifier,
    rotations: Map<Int, Float> = emptyMap(),
) {
    val colors = MaterialTheme.colorScheme
    if (!app.maket.ui.theme.isExpressive) {
        // Material 3: equal outlined buttons (12 dp corners), icon over label, 8 dp apart
        Row(modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEachIndexed { i, (icon, label, action) ->
                Column(
                    Modifier.weight(1f).height(72.dp).clip(MaterialTheme.shapes.medium)
                        .border(1.dp, colors.outlineVariant, MaterialTheme.shapes.medium)
                        .clickable { app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK); action() },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(icon, null, Modifier.size(24.dp).then(rotations[i]?.let { r -> Modifier.graphicsLayer { rotationZ = r } } ?: Modifier), tint = colors.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    // Never cut ("Backdr…"): a long word steps its size down to fit the button
                    val st = MaterialTheme.typography.labelMedium
                    androidx.compose.foundation.text.BasicText(
                        label, Modifier.padding(horizontal = 4.dp), style = st.copy(color = colors.onSurface), maxLines = 1, softWrap = false,
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = st.fontSize, stepSize = 0.5.sp),
                    )
                }
            }
        }
        return
    }
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        items.forEachIndexed { i, (icon, label, action) ->
            val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val inner by androidx.compose.animation.core.animateDpAsState(
                if (pressed) 20.dp else 6.dp,
                androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 800f),
                label = "inner",
            )
            val outer = 20.dp
            val first = i == 0
            val last = i == items.lastIndex
            val shape = androidx.compose.foundation.shape.RoundedCornerShape(
                topStart = if (first) outer else inner,
                bottomStart = if (first) outer else inner,
                topEnd = if (last) outer else inner,
                bottomEnd = if (last) outer else inner,
            )
            Column(
                Modifier
                    .weight(1f)
                    .height(68.dp)
                    .clip(shape)
                    .background(colors.surfaceContainerHighest)
                    .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) {
                        app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK)
                        action()
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    icon, null,
                    Modifier.size(22.dp).then(rotations[i]?.let { r -> Modifier.graphicsLayer { rotationZ = r } } ?: Modifier),
                    tint = colors.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun GroupLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        // In a property panel a subheader begins a group
        modifier = modifier.propStart().padding(start = 16.dp, end = 16.dp, top = 2.dp),
    )
}

/** One button of a [ConnectedIcons] group. */
data class ConnectedIcon(
    val icon: ImageVector,
    val label: String,
    val danger: Boolean = false,
    val selected: Boolean = false,
    val enabled: Boolean = true,
    /** Held (or clicked with the right button): something more than its name. */
    val onHold: (() -> Unit)? = null,
    val onClick: () -> Unit,
)

/**
 * M3 Expressive connected button group, icon only: outer ends fully rounded, inner joins nearly square,
 * 2 dp apart; the pressed button's corners swell round, the selected one is filled with primary.
 * [fill] = true stretches the group across the row, false keeps each button [itemWidth] wide.
 */
@Composable
fun ConnectedIcons(
    items: List<ConnectedIcon>,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    fill: Boolean = true,
    itemWidth: Dp = 44.dp,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
    val colors = MaterialTheme.colorScheme
    if (!app.maket.ui.theme.isExpressive) {
        // Material 3: standard icon buttons (40 dp round state layer, no container); a selected one is a
        // tonal toggle, a destructive one is tinted error
        Row(modifier, horizontalArrangement = if (fill) Arrangement.SpaceEvenly else Arrangement.spacedBy(0.dp), verticalAlignment = Alignment.CenterVertically) {
            items.forEach { it ->
                Box((if (fill) Modifier.weight(1f) else Modifier.width(itemWidth)).height(height), contentAlignment = Alignment.Center) {
                    TipBox(
                        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                        tooltip = { PlainTooltip { Text(it.label) } },
                        state = rememberTooltipState(),
                    ) {
                        val bg by androidx.compose.animation.animateColorAsState(if (it.selected) colors.secondaryContainer else Color.Transparent, label = "m3ib")
                        val fg = when { it.selected -> colors.onSecondaryContainer; it.danger -> colors.error; else -> colors.onSurfaceVariant }
                        var hold by remember { androidx.compose.runtime.mutableStateOf(false) }
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(bg)
                                .then(if (it.enabled) Modifier.slideTarget("ci:" + it.label, onPick = it.onClick) else Modifier)
                                .then(it.onHold?.let { h -> Modifier.onRightClick { h() } } ?: Modifier).holdClickable(it.enabled, null, it.onHold ?: { hold = true }) { app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK); it.onClick() }
                                .semantics { contentDescription = it.label },
                            contentAlignment = Alignment.Center,
                        ) {
                            HoldLabel(hold, it.label) { hold = false }
                            Icon(it.icon, null, Modifier.size(24.dp), tint = fg.copy(alpha = if (it.enabled) 1f else 0.38f))
                        }
                    }
                }
            }
        }
        return
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        items.forEachIndexed { i, it ->
            val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val outer = height / 2
            val inner by androidx.compose.animation.core.animateDpAsState(
                if (pressed || it.selected) outer else 6.dp,
                androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 800f), label = "ci",
            )
            val first = i == 0
            val last = i == items.lastIndex
            val shape = androidx.compose.foundation.shape.RoundedCornerShape(
                topStart = if (first) outer else inner, bottomStart = if (first) outer else inner,
                topEnd = if (last) outer else inner, bottomEnd = if (last) outer else inner,
            )
            val bg by androidx.compose.animation.animateColorAsState(
                when { it.selected -> colors.primary; it.danger -> colors.errorContainer; else -> container }, label = "cibg",
            )
            val fg = when { it.selected -> colors.onPrimary; it.danger -> colors.onErrorContainer; else -> colors.onSurface }
            // Long-press (or hover) shows what the button does
            // The sizing box is the Row's own child (a weight inside the tooltip wrapper would be lost)
            // Button group: the pressed button swells and its neighbours give way (M3 Expressive)
            val swell by androidx.compose.animation.core.animateFloatAsState(if (pressed) 1f else 0f, app.maket.ui.Motion.fastSpatial(), label = "swell")
            Box((if (fill) Modifier.weight(1f + 0.18f * swell) else Modifier.width(itemWidth + 8.dp * swell)).height(height)) {
            TipBox(
                positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                tooltip = { PlainTooltip { Text(it.label) } },
                state = rememberTooltipState(),
                modifier = Modifier.fillMaxSize(),
            ) {
            var hold by remember { androidx.compose.runtime.mutableStateOf(false) }
            Box(
                Modifier.fillMaxSize()
                    .clip(shape)
                    .background(bg)
                    // A finger sliding through an open popup menu can pick these too
                    .then(if (it.enabled) Modifier.slideTarget("ci:" + it.label, onPick = it.onClick) else Modifier)
                    .then(it.onHold?.let { h -> Modifier.onRightClick { h() } } ?: Modifier).holdClickable(it.enabled, interaction, it.onHold ?: { hold = true }) {
                        app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK)
                        it.onClick()
                    }
                    .semantics { contentDescription = it.label },
                contentAlignment = Alignment.Center,
            ) {
                HoldLabel(hold, it.label) { hold = false }
                Icon(it.icon, null, Modifier.size(if (height < 40.dp) 18.dp else 20.dp), tint = fg.copy(alpha = if (it.enabled) 1f else 0.38f))
            }
            }
            }
        }
    }
}


/** Click, and a long press that shows what the button does (also inside menus, where tooltips are off). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.holdClickable(
    enabled: Boolean,
    interaction: androidx.compose.foundation.interaction.MutableInteractionSource?,
    onHold: () -> Unit,
    onClick: () -> Unit,
): Modifier = composed {
    val src = interaction ?: remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    this.combinedClickable(
        interactionSource = src, indication = androidx.compose.material3.ripple(), enabled = enabled,
        onLongClick = { app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK); onHold() }, onClick = onClick,
    )
}

/** The label a long press shows: a plain tooltip just above the button, gone a moment after the finger lifts. */
@Composable
fun HoldLabel(show: Boolean, label: String, onGone: () -> Unit) {
    if (!show) return
    val latest = androidx.compose.runtime.rememberUpdatedState(onGone)
    androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(1500); latest.value() }
    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.roundToPx() }
    androidx.compose.ui.window.Popup(
        popupPositionProvider = object : androidx.compose.ui.window.PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: androidx.compose.ui.unit.IntSize,
                layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: androidx.compose.ui.unit.IntSize,
            ): androidx.compose.ui.unit.IntOffset {
                val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
                val above = anchorBounds.top - popupContentSize.height - gap
                val y = if (above >= 0) above else anchorBounds.bottom + gap
                return androidx.compose.ui.unit.IntOffset(x, y)
            }
        },
        onDismissRequest = { latest.value() },
    ) {
        Box(
            Modifier.clip(MaterialTheme.shapes.extraSmall).background(MaterialTheme.colorScheme.inverseSurface).padding(horizontal = 8.dp, vertical = 4.dp),
        ) { Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.inverseOnSurface, maxLines = 1) }
    }
}

/**
 * Keeps the last non-null [value] around after it becomes null, so whatever shows it (a menu, a popup)
 * can still play its exit animation instead of disappearing at once.
 */
@Composable
fun <T : Any> lingering(value: T?): T? {
    val box = androidx.compose.runtime.remember { arrayOfNulls<Any?>(1) }
    if (value != null) box[0] = value
    @Suppress("UNCHECKED_CAST")
    return box[0] as T?
}

/**
 * Right mouse button = the touch "hold" action (Figma-style context menus on desktop).
 * The press is consumed, so no click fires with it.
 */
fun Modifier.onRightClick(action: (androidx.compose.ui.geometry.Offset) -> Unit): Modifier = composed {
    val latest = androidx.compose.runtime.rememberUpdatedState(action)
    Modifier.rightClickInput { latest.value(it) }
}

/** The same on an empty place: only when nothing inside took the click. */
fun Modifier.onRightClickEmpty(action: (androidx.compose.ui.geometry.Offset) -> Unit): Modifier = composed {
    val latest = androidx.compose.runtime.rememberUpdatedState(action)
    Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull() ?: continue
                if (e.type != androidx.compose.ui.input.pointer.PointerEventType.Press || !e.buttons.isSecondaryPressed || c.isConsumed || c.type != androidx.compose.ui.input.pointer.PointerType.Mouse) continue
                c.consume()
                while (true) { val ev = awaitPointerEvent(); ev.changes.forEach { it.consume() }; if (ev.changes.none { it.pressed }) break }
                latest.value(c.position)
            }
        }
    }
}

private fun Modifier.rightClickInput(action: (androidx.compose.ui.geometry.Offset) -> Unit): Modifier = this.pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            if (e.type == androidx.compose.ui.input.pointer.PointerEventType.Press &&
                e.buttons.isSecondaryPressed && e.changes.firstOrNull()?.type == androidx.compose.ui.input.pointer.PointerType.Mouse
            ) {
                val p = e.changes.first().position
                e.changes.forEach { it.consume() }
                // Act on release, so the release can't close the menu that just opened
                while (true) {
                    val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    ev.changes.forEach { it.consume() }
                    if (ev.changes.none { it.pressed }) break
                }
                action(p)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Horizontal rows on a computer: Shift+wheel and a touchpad's sideways swipe scroll them (Compose
// does that itself). A plain wheel scrolls them too — but only when nothing around them scrolls
// vertically (a panel full of rows keeps scrolling down as you'd expect, as in any desktop app).

/** Turns vertical wheel steps over a horizontal list into a smooth horizontal glide when no list around it takes them. */
fun Modifier.wheelHorizontal(state: androidx.compose.foundation.gestures.ScrollableState): Modifier =
    if (!app.maket.platform.isDesktopPlatform) this else this.composed {
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        val glide = androidx.compose.runtime.remember(state) { WheelGlide(scope) { s -> kotlin.math.abs(s) < 0.01f || kotlin.math.abs(state.dispatchRawDelta(s)) > 0.001f } }
        val step = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.toPx() }
        this.pointerInput(state) {
            awaitPointerEventScope {
                while (true) {
                    // The row under the pointer is asked before the list around it. A wheel already turning that list
                    // keeps turning it (WheelTurn.free), so a panel full of rows still scrolls through
                    val e = awaitPointerEvent()
                    if (e.type != androidx.compose.ui.input.pointer.PointerEventType.Scroll) continue
                    if (e.keyboardModifiers.isShiftPressed || e.keyboardModifiers.isCtrlPressed) continue
                    val c = e.changes.firstOrNull() ?: continue
                    if (!WheelTurn.free(state, c.uptimeMillis)) continue
                    // (consumed, but by lists around that had nowhere to go: the wheel is still free)
                    if (c.isConsumed && (WheelTurn.at != c.uptimeMillis || WheelTurn.taken)) continue
                    val d = c.scrollDelta
                    // Touchpads already send x; a wheel sends y (with or without Shift)
                    val v = if (kotlin.math.abs(d.y) > kotlin.math.abs(d.x)) d.y else 0f
                    if (v == 0f) continue
                    val fine = v != kotlin.math.round(v)
                    val px = v * (if (fine) 40f else step)
                    if ((px > 0 && !state.canScrollForward) || (px < 0 && !state.canScrollBackward)) {
                        // At its end: the same turn of the wheel doesn't jump over to the list around
                        if (WheelTurn.owner === state && c.uptimeMillis - WheelTurn.ownerAt < 350L) { c.consume(); WheelTurn.at = c.uptimeMillis; WheelTurn.taken = true }
                        continue
                    }
                    c.consume()
                    WheelTurn.at = c.uptimeMillis; WheelTurn.take(state, c.uptimeMillis)
                    glide.add(px, fine)
                }
            }
        }
    }

/** Drop-in for foundation's horizontalScroll that also follows the mouse wheel on desktop. */
fun Modifier.horizontalScroll(
    state: androidx.compose.foundation.ScrollState,
    enabled: Boolean = true,
    reverseScrolling: Boolean = false,
): Modifier = this.wheelHorizontal(state).mouseDrag(state, vertical = false, reverse = reverseScrolling).foundationHorizontalScroll(state, enabled, reverseScrolling = reverseScrolling)

/** Drop-in for LazyRow that also follows the mouse wheel on desktop. */
@androidx.compose.runtime.Composable
fun LazyRow(
    modifier: Modifier = Modifier,
    state: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    contentPadding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(0.dp),
    reverseLayout: Boolean = false,
    horizontalArrangement: androidx.compose.foundation.layout.Arrangement.Horizontal =
        if (!reverseLayout) androidx.compose.foundation.layout.Arrangement.Start else androidx.compose.foundation.layout.Arrangement.End,
    verticalAlignment: androidx.compose.ui.Alignment.Vertical = androidx.compose.ui.Alignment.Top,
    userScrollEnabled: Boolean = true,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) = FoundationLazyRow(
    modifier = modifier.wheelHorizontal(state).mouseDrag(state, vertical = false, reverse = reverseLayout), state = state, contentPadding = contentPadding, reverseLayout = reverseLayout,
    horizontalArrangement = horizontalArrangement, verticalAlignment = verticalAlignment, userScrollEnabled = userScrollEnabled, content = content,
)

/**
 * One line of text that steps its size down (to [minSize]) before it would be cut, and only ends in … if even
 * that is too long. Unlike auto-size with an ellipsis, it really measures against the room it has.
 */
@androidx.compose.runtime.Composable
fun FitText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    color: androidx.compose.ui.graphics.Color,
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
    minSize: androidx.compose.ui.unit.TextUnit = 11.sp,
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val room = constraints.maxWidth
        val fitted = androidx.compose.runtime.remember(text, style, room) {
            var size = style.fontSize.value
            val min = minSize.value
            while (size > min && room != androidx.compose.ui.unit.Constraints.Infinity &&
                measurer.measure(text, style.copy(fontSize = size.sp), maxLines = 1, softWrap = false).size.width > room
            ) size -= 0.5f
            style.copy(fontSize = maxOf(size, min).sp)
        }
        androidx.compose.material3.Text(text, style = fitted, color = color, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}


/** True inside a menu: tooltips there would float off to the top of the screen, so they are left out. */
val LocalInMenu = androidx.compose.runtime.compositionLocalOf { false }

/** A plain tooltip on long press — except inside a menu, where the content shows on its own. */
@androidx.compose.runtime.Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun TipBox(
    positionProvider: androidx.compose.ui.window.PopupPositionProvider,
    tooltip: @androidx.compose.runtime.Composable androidx.compose.material3.TooltipScope.() -> Unit,
    state: androidx.compose.material3.TooltipState,
    modifier: Modifier = Modifier,
    content: @androidx.compose.runtime.Composable () -> Unit,
) {
    if (LocalInMenu.current) androidx.compose.foundation.layout.Box(modifier) { content() }
    else androidx.compose.material3.TooltipBox(positionProvider = positionProvider, tooltip = tooltip, state = state, modifier = modifier, content = content)
}

/**
 * A number that changes in place: only the digits that change roll — up when the value grows, down when it
 * shrinks — moving a quarter of the line, critically damped (no bounce), while they cross-fade on fast effects (M3
 * shared-axis Y in miniature). Characters keep their slots, so the text never jumps sideways.
 */
@androidx.compose.runtime.Composable
fun AnimatedCount(text: String, style: androidx.compose.ui.text.TextStyle, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    var last by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(text) }
    val up = (text.filter { it.isDigit() }.toLongOrNull() ?: 0L) >= (last.filter { it.isDigit() }.toLongOrNull() ?: 0L)
    androidx.compose.runtime.SideEffect { last = text }
    // A number that runs (a zoom under the fingers) is simply written: rolling digits for every frame of it would cost more than all the rest
    val clock = androidx.compose.runtime.remember { longArrayOf(0L, 0L) }
    val now = app.maket.platform.nowMillis()
    if (clock[1] == 0L || text != last) { val running = now - clock[1] < 180; clock[0] = if (running) now + 220 else 0; clock[1] = now }
    if (clock[0] > now) { androidx.compose.material3.Text(text, style = style, color = color, maxLines = 1, softWrap = false, modifier = modifier); return }
    androidx.compose.foundation.layout.Row(modifier) {
        // Align from the end so units digits stay put when the number gains a digit
        val padded = text.padStart(maxOf(text.length, last.length))
        padded.forEachIndexed { i, ch ->
            androidx.compose.animation.AnimatedContent(
                ch,
                transitionSpec = {
                    val d = if (up) 1 else -1
                    (androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 1400f, visibilityThreshold = androidx.compose.ui.unit.IntOffset(1, 1))) { h -> d * h / 4 } + androidx.compose.animation.fadeIn(app.maket.ui.Motion.fastEffects()))
                        .let { enter -> androidx.compose.animation.ContentTransform(enter, androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 1400f, visibilityThreshold = androidx.compose.ui.unit.IntOffset(1, 1))) { h -> -d * h / 4 } + androidx.compose.animation.fadeOut(app.maket.ui.Motion.fastEffects()), sizeTransform = androidx.compose.animation.SizeTransform(clip = false)) }
                },
                label = "digit$i",
            ) { c -> if (c != ' ') androidx.compose.material3.Text(c.toString(), style = style, color = color) }
        }
    }
}
