// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import app.maket.ui.components.followHand
import app.maket.ui.components.onRightClick
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import app.maket.ui.components.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.heightIn
import app.maket.ui.components.verticalScroll
import app.maket.editor.toArgbLong
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import app.maket.ui.theme.openerRow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.maket.ui.components.ColorSwatch
import app.maket.ui.components.NumberField
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class Hsv(val h: Float, val s: Float, val v: Float, val a: Float)

fun Color.toHsv(): Hsv {
    val r = red
    val g = green
    val b = blue
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    val d = mx - mn
    var h = when {
        d == 0f -> 0f
        mx == r -> 60f * (((g - b) / d) % 6f)
        mx == g -> 60f * (((b - r) / d) + 2f)
        else -> 60f * (((r - g) / d) + 4f)
    }
    if (h < 0f) h += 360f
    val s = if (mx == 0f) 0f else d / mx
    return Hsv(h, s, mx, alpha)
}

fun Hsv.toColor(): Color = Color.hsv(h.coerceIn(0f, 359.99f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f), a.coerceIn(0f, 1f))

fun Color.toHex(): String {
    val l = toArgbLong()
    return listOf((l shr 16) and 0xFF, (l shr 8) and 0xFF, l and 0xFF).joinToString("") { it.toString(16).padStart(2, '0') }.uppercase()
}

fun parseHex(text: String, alpha: Float): Color? {
    var t = text.trim().removePrefix("#")
    if (t.length == 3) t = t.map { "$it$it" }.joinToString("")
    if (t.length != 6) return null
    val v = t.toLongOrNull(16) ?: return null
    return Color(((v shr 16) and 0xFF).toInt(), ((v shr 8) and 0xFF).toInt(), (v and 0xFF).toInt(), (alpha * 255).roundToInt())
}

val PaletteColors = listOf(
    0xFF000000, 0xFF1D1B20, 0xFF49454F, 0xFF79747E, 0xFFCAC4D0, 0xFFE6E0E9, 0xFFF5F5F5, 0xFFFFFFFF,
    0xFF6750A4, 0xFFD0BCFF, 0xFFEADDFF, 0xFF7D5260, 0xFFFFD8E4, 0xFF625B71, 0xFFE8DEF8, 0xFFB3261E,
    0xFFF44336, 0xFFFF9800, 0xFFFFC107, 0xFF4CAF50, 0xFF009688, 0xFF03A9F4, 0xFF3F51B5, 0xFFE91E63,
)

/** A named colour palette the user keeps across files. */
@kotlinx.serialization.Serializable
data class UserPalette(val name: String, val colors: List<Long>)

/** Persistent user palettes (app-wide, saved next to the settings). */
object PaletteStore {
    private val path get() = app.maket.platform.appDataDir() + "/palettes.json"
    private val ser = kotlinx.serialization.builtins.ListSerializer(UserPalette.serializer())
    private var loaded = false
    val palettes = androidx.compose.runtime.mutableStateListOf<UserPalette>()

    fun ensure() {
        if (loaded) return
        loaded = true
        val text = app.maket.platform.readTextFile(path)
        val list = text?.let { runCatching { app.maket.data.Repository.json.decodeFromString(ser, it) }.getOrNull() }
        palettes.clear()
        palettes.addAll(list ?: listOf(UserPalette(app.maket.ui.tr("My colors", "Мои цвета"), emptyList())))
    }

    private fun save() {
        runCatching { app.maket.platform.writeTextFile(path, app.maket.data.Repository.json.encodeToString(ser, palettes.toList())) }
    }

    fun add(index: Int, color: Long) {
        ensure()
        val p = palettes.getOrNull(index) ?: return
        if (color in p.colors) return
        palettes[index] = p.copy(colors = p.colors + color)
        save()
    }

    fun removeColor(index: Int, color: Long) {
        val p = palettes.getOrNull(index) ?: return
        palettes[index] = p.copy(colors = p.colors - color)
        save()
    }

    fun create(name: String) {
        ensure()
        palettes += UserPalette(name.ifBlank { app.maket.ui.tr("Palette", "Палитра") + " ${palettes.size + 1}" }, emptyList())
        save()
    }

    fun addPalette(p: UserPalette) {
        ensure()
        palettes += p
        save()
    }

    fun rename(index: Int, name: String) {
        val p = palettes.getOrNull(index) ?: return
        if (name.isBlank()) return
        palettes[index] = p.copy(name = name.trim())
        save()
    }

    fun delete(index: Int) {
        if (index in palettes.indices) palettes.removeAt(index)
        save()
    }
}

/** Ten tones of one hue, from deep to pale — like an M3 tonal palette. */
private fun tonesOf(c: Color): List<Long> {
    val hsv = c.toHsv()
    return listOf(0.15f, 0.25f, 0.35f, 0.45f, 0.55f, 0.65f, 0.75f, 0.85f, 0.92f, 0.97f).map { l ->
        // Walk lightness while keeping the hue; saturation eases off towards the light end
        val sat = (hsv.s * (1.1f - l * 0.6f)).coerceIn(0f, 1f)
        val v = if (l < 0.5f) l * 2f * 0.95f else 0.95f + (l - 0.5f) * 0.1f
        val s2 = if (l < 0.5f) sat else sat * (1f - (l - 0.5f) * 1.6f).coerceAtLeast(0.08f)
        Color.hsv(hsv.h.coerceIn(0f, 359.99f), s2.coerceIn(0f, 1f), v.coerceIn(0f, 1f)).toArgbLong()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPickerContent(
    initial: Color,
    onChange: (Color) -> Unit,
    documentColors: List<Long>,
    modifier: Modifier = Modifier,
    /** The open file: its scheme, variables and the eyedropper. */
    state: EditorState? = null,
    onVariable: ((String) -> Unit)? = null,
    onEyedropper: (() -> Unit)? = null,
) {
    // The colour as it is now, also when the owner of [initial] doesn't hand it back
    var now by remember { mutableStateOf(initial) }
    LaunchedEffect(initial) { now = initial }
    fun set(c: Color) { now = c; onChange(c) }
    Column(modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ColorTune(now, ::set, onEyedropper = onEyedropper)
        ColorChoices(now.toArgbLong(), { set(it.toColor()) }, documentColors, state = state, onVariable = onVariable)
    }
}

/** Tunes one colour: the pad, hue, opacity and its value in numbers. */
@Composable
fun ColorTune(
    initial: Color,
    onChange: (Color) -> Unit,
    modifier: Modifier = Modifier,
    onEyedropper: (() -> Unit)? = null,
    /** Inside a property panel: a lower pad, so the canvas and the rest of the panel stay near. */
    embedded: Boolean = false,
) {
    var hsv by remember { mutableStateOf(initial.toHsv()) }
    // Follows undo, the eyedropper and other layers, without losing the hue of greys
    LaunchedEffect(initial) { if (hsv.toColor().toArgbLong() != initial.toArgbLong()) hsv = initial.toHsv().let { if (it.s < 0.01f || it.v < 0.01f) it.copy(h = hsv.h) else it } }
    val onChangeLatest by rememberUpdatedState(onChange)
    fun update(n: Hsv) {
        hsv = n
        onChangeLatest(n.toColor())
    }
    val colors = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Saturation / value area
        val hueColor = Color.hsv(hsv.h.coerceIn(0f, 359.99f), 1f, 1f)
        val currentHsv by rememberUpdatedState(hsv)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(if (embedded) 120.dp else 152.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        fun setAt(p: Offset) {
                            val s = (p.x / size.width).coerceIn(0f, 1f)
                            val v = 1f - (p.y / size.height).coerceIn(0f, 1f)
                            update(currentHsv.copy(s = s, v = v))
                        }
                        setAt(down.position)
                        down.consume()
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            setAt(ch.position)
                            ch.consume()
                        }
                    }
                }
        ) {
            // The gradients have the rounded corners; the knob isn't clipped, so it stays whole at the edges
            val r = CornerRadius(20.dp.toPx())
            drawRoundRect(Brush.horizontalGradient(listOf(Color.White, hueColor)), cornerRadius = r)
            drawRoundRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)), cornerRadius = r)
            val p = Offset(hsv.s * size.width, (1f - hsv.v) * size.height)
            drawCircle(hsv.copy(a = 1f).toColor(), 8.dp.toPx(), p)
            drawCircle(Color.White, 10.dp.toPx(), p, style = Stroke(3.dp.toPx()))
            drawCircle(Color.Black.copy(alpha = 0.25f), 11.5f.dp.toPx(), p, style = Stroke(1.dp.toPx()))
        }
        // Hue
        GradientSlider(
            value = hsv.h / 360f,
            onValue = { update(currentHsv.copy(h = it * 360f)) },
            brush = Brush.horizontalGradient(listOf(0f, 60f, 120f, 180f, 240f, 300f, 359.9f).map { Color.hsv(it, 1f, 1f) }),
            checker = false,
        )
        // Alpha
        val opaque = hsv.copy(a = 1f).toColor()
        GradientSlider(
            value = hsv.a,
            onValue = { update(currentHsv.copy(a = it)) },
            brush = Brush.horizontalGradient(listOf(opaque.copy(alpha = 0f), opaque)),
            checker = true,
        )
        // Value entry in one line; its name switches HEX → RGB → HSB
        var mode by remember { mutableStateOf(ColorHub.mode) }
        val rest: @Composable androidx.compose.foundation.layout.RowScope.(Boolean) -> Unit = { narrow ->
            NumberField(
                label = "A",
                value = (hsv.a * 100f).roundToInt().toFloat(),
                onValue = { update(currentHsv.copy(a = it / 100f)) },
                min = 0f, max = 100f, suffix = "%",
                modifier = if (narrow) Modifier.weight(1f) else Modifier.width(if (mode == 0) 88.dp else 72.dp),
            )
            if (onEyedropper != null) app.maket.ui.components.Tip(app.maket.ui.tr("Take from the canvas", "Взять с холста")) {
                androidx.compose.material3.FilledIconButton(onClick = onEyedropper, modifier = Modifier.size(44.dp)) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Colorize, app.maket.ui.tr("Eyedropper", "Пипетка"), Modifier.size(20.dp))
                }
            }
        }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        // A narrow side panel gives the value its own line, so nothing in it is cut
        val narrow = maxWidth < 316.dp
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.height(44.dp).width(48.dp).clip(MaterialTheme.shapes.medium).background(colors.secondaryContainer)
                    .clickable { mode = (mode + 1) % 3; ColorHub.mode = mode; app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK) },
                contentAlignment = Alignment.Center,
            ) { Text(listOf("HEX", "RGB", "HSB")[mode], style = MaterialTheme.typography.labelMedium, color = colors.onSecondaryContainer, maxLines = 1, softWrap = false) }
            when (mode) {
                0 -> {
                    var hex by remember { mutableStateOf(hsv.toColor().toHex()) }
                    LaunchedEffect(hsv) {
                        val cur = hsv.toColor().toHex()
                        if (parseHex(hex, 1f)?.toHex() != cur) hex = cur
                    }
                    Surface(
                        color = colors.surfaceContainerHighest,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.weight(1f).height(44.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text("#", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                            BasicTextField(
                                value = hex,
                                onValueChange = { t ->
                                    hex = t.take(7)
                                    parseHex(t, currentHsv.a)?.let { c -> update(c.toHsv().copy(a = currentHsv.a)) }
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                                cursorBrush = SolidColor(colors.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = {}),
                                modifier = Modifier.padding(start = 4.dp).fillMaxWidth(),
                            )
                        }
                    }
                }
                1 -> {
                    val c = hsv.toColor()
                    fun set(r: Float = c.red * 255f, g: Float = c.green * 255f, b: Float = c.blue * 255f) {
                        update(Color(r.roundToInt().coerceIn(0, 255), g.roundToInt().coerceIn(0, 255), b.roundToInt().coerceIn(0, 255)).toHsv().copy(a = currentHsv.a))
                    }
                    NumberField("R", (c.red * 255f).roundToInt().toFloat(), { set(r = it) }, Modifier.weight(1f), min = 0f, max = 255f)
                    NumberField("G", (c.green * 255f).roundToInt().toFloat(), { set(g = it) }, Modifier.weight(1f), min = 0f, max = 255f)
                    NumberField("B", (c.blue * 255f).roundToInt().toFloat(), { set(b = it) }, Modifier.weight(1f), min = 0f, max = 255f)
                }
                else -> {
                    NumberField("H", hsv.h.roundToInt().toFloat(), { update(currentHsv.copy(h = it.coerceIn(0f, 359.99f))) }, Modifier.weight(1f), min = 0f, max = 360f)
                    NumberField("S", (hsv.s * 100f).roundToInt().toFloat(), { update(currentHsv.copy(s = it / 100f)) }, Modifier.weight(1f), min = 0f, max = 100f)
                    NumberField("B", (hsv.v * 100f).roundToInt().toFloat(), { update(currentHsv.copy(v = it / 100f)) }, Modifier.weight(1f), min = 0f, max = 100f)
                }
            }
            if (!narrow) rest(false)
        }
        if (narrow) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { rest(true) }
        }
        }
    }
}

/** Every colour there is to take, in three places: this file, ready-made sets, your own. */
@Composable
fun ColorChoices(
    now: Long,
    onPick: (Long) -> Unit,
    documentColors: List<Long>,
    modifier: Modifier = Modifier,
    state: EditorState? = null,
    onVariable: ((String) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    LaunchedEffect(Unit) { PaletteStore.ensure() }
    // An opaque colour keeps the opacity already set
    fun take(c: Long) = onPick(if ((c ushr 24) >= 0xFF && (now ushr 24) != 0L) (c and 0x00FFFFFF) or (now and 0xFF000000) else c)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        var tab by remember { mutableStateOf(ColorHub.tab) }
        app.maket.ui.components.ConnectedToggle(
            listOf(app.maket.ui.tr("This file", "В файле"), app.maket.ui.tr("Sets", "Наборы"), app.maket.ui.tr("Mine", "Мои")), tab, { tab = it; ColorHub.tab = it }, height = 40.dp,
        )
        if (tab == 0) {
            if (documentColors.isNotEmpty()) SwatchSection(app.maket.ui.tr("Used here", "Уже есть здесь")) {
                documentColors.take(24).forEach { c -> HubSwatch(c, now) { take(c) } }
            }
            if (state != null) {
                val vars = state.document.colorVars
                val first = state.document.varModes.firstOrNull()?.id
                if (vars.isNotEmpty()) SwatchSection(app.maket.ui.tr("Variables", "Переменные")) {
                    vars.forEach { v ->
                        val c = v.values[first] ?: v.values.values.firstOrNull() ?: 0xFF000000
                        app.maket.ui.components.TonalChip(false, { app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK); if (onVariable != null) onVariable(v.id) else take(c) },
                            label = { Text(v.name, maxLines = 1, softWrap = false) }, leadingIcon = { ColorSwatch(c.toColor(), size = 18.dp) })
                    }
                }
                var scheme by remember { mutableStateOf(false) }
                if (scheme) FileColorsSheet(state) { scheme = false }
                val roles = DesignColors.roles
                SwatchSection(app.maket.ui.tr("Colour scheme", "Цветовая схема")) {
                    listOf(M3.primary, M3.primaryContainer, M3.secondary, M3.secondaryContainer, M3.tertiaryContainer, M3.surface, M3.surfaceContainer, M3.surfaceHighest, M3.outlineVariant, M3.outline, M3.onSurfaceVariant, M3.onSurface, M3.error)
                        .map { roles[it] ?: it }.distinct().forEach { c -> HubSwatch(c, now) { take(c) } }
                }
                FileColorsRow(state) { scheme = true }
            }
        }
        if (tab == 1) {
            val wallpaper = app.maket.platform.dynamicColorScheme(false)?.let { l ->
                val d = app.maket.platform.dynamicColorScheme(true)
                listOfNotNull(l.primary, l.secondary, l.tertiary, l.primaryContainer, l.secondaryContainer, l.tertiaryContainer, l.surfaceContainerHigh, d?.primary, d?.secondary, d?.tertiary, d?.primaryContainer, d?.surfaceContainerHigh)
                    .map { it.toArgbLong() }.distinct()
            }.orEmpty()
            if (wallpaper.isNotEmpty()) SwatchSection(
                if (app.maket.platform.isDesktopPlatform) app.maket.ui.tr("${app.maket.platform.systemName} accent", "Акцент ${app.maket.platform.systemName}") else app.maket.ui.tr("From your wallpaper", "Цвета обоев"),
            ) { wallpaper.forEach { c -> HubSwatch(c, now) { take(c) } } }
            ColorLibraries(now, ::take)
        }
        if (tab == 2) {
        // User palettes
        var renaming by remember { mutableStateOf<Int?>(null) }
        var creating by remember { mutableStateOf(false) }
        PaletteStore.palettes.forEachIndexed { pi, pal ->
            var menu by remember { mutableStateOf(false) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(pal.name, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                    androidx.compose.foundation.layout.Box {
                        androidx.compose.material3.IconButton(onClick = { menu = true }, modifier = Modifier.size(32.dp)) {
                            androidx.compose.material3.Icon(Icons.Outlined.MoreVert, app.maket.ui.tr("Palette menu", "Меню палитры"), Modifier.size(18.dp))
                        }
                        app.maket.ui.components.DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.large) {
                            app.maket.ui.components.DropdownMenuItem(text = { Text(app.maket.ui.tr("Rename", "Переименовать")) }, onClick = { menu = false; renaming = pi })
                            app.maket.ui.components.DropdownMenuItem(text = { Text(app.maket.ui.tr("Delete palette", "Удалить палитру")) }, onClick = { menu = false; PaletteStore.delete(pi) })
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pal.colors.forEach { c ->
                        ColorSwatch(
                            c.toColor(), size = 30.dp,
                            modifier = Modifier.onRightClick { PaletteStore.removeColor(pi, c) } .pointerInput(c) {
                                detectTapGestures(
                                    onLongPress = { app.maket.ui.Haptics.play(app.maket.ui.Haptic.LONG_PRESS); PaletteStore.removeColor(pi, c) },
                                    onTap = { take(c) },
                                )
                            },
                        )
                    }
                    // Add the current colour
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(30.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .background(colors.surfaceContainerHighest)
                            .clickable { app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK); PaletteStore.add(pi, now) },
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.Icon(Icons.Outlined.Add, app.maket.ui.tr("Add current color", "Добавить текущий цвет"), Modifier.size(18.dp))
                    }
                }
                if (pal.colors.isEmpty() && app.maket.ui.Tips.enabled) {
                    Text(app.maket.ui.tr("Tap + to keep the current colour here. Long press a colour to remove it.", "Нажмите +, чтобы сохранить текущий цвет. Долгое нажатие — убрать цвет."), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
        TextButton(onClick = { creating = true }) {
            androidx.compose.material3.Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
            androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
            Text(app.maket.ui.tr("New palette", "Новая палитра"))
        }
        renaming?.let { i ->
            app.maket.ui.components.RenameDialog(
                app.maket.ui.tr("Rename palette", "Переименовать палитру"), PaletteStore.palettes.getOrNull(i)?.name ?: "",
                onConfirm = { PaletteStore.rename(i, it); renaming = null }, onDismiss = { renaming = null },
            )
        }
        if (creating) {
            app.maket.ui.components.RenameDialog(
                app.maket.ui.tr("New palette", "Новая палитра"), "",
                onConfirm = { PaletteStore.create(it); creating = false }, onDismiss = { creating = false },
            )
        }
        }
    }
}

/** What the colour sheet remembers between openings: the page of colours and how a value is written. */
private object ColorHub { var tab = 0; var mode = 0 }

/** A colour to take, ringed when it is the current one. */
@Composable
private fun HubSwatch(c: Long, current: Long, onClick: () -> Unit) {
    val on = (c and 0xFFFFFF) == (current and 0xFFFFFF)
    val ring by androidx.compose.animation.core.animateDpAsState(if (on) 3.dp else 0.dp, app.maket.ui.Motion.fastSpatial(), label = "hub")
    val accent = MaterialTheme.colorScheme.primary
    val line = MaterialTheme.colorScheme.outlineVariant
    // The chosen one draws in from its ring; every circle has a hairline, so white shows on white
    Canvas(
        Modifier.size(36.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .clickable { app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK); onClick() },
    ) {
        val r = size.minDimension / 2f
        val w = ring.coerceAtLeast(0.dp).toPx()
        val inner = r - w * 1.9f
        val fill = c.toColor()
        if (fill.alpha < 1f) { drawCircle(Color.White, inner); drawArc(Color(0xFFCFCFCF), 90f, 180f, true, androidx.compose.ui.geometry.Offset(r - inner, r - inner), androidx.compose.ui.geometry.Size(inner * 2f, inner * 2f)) }
        drawCircle(fill, inner)
        drawCircle(line, inner - 0.5.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        if (w > 0.1f) drawCircle(accent, r - w / 2f, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwatchSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
internal fun GradientSlider(value: Float, onValue: (Float) -> Unit, brush: Brush, checker: Boolean) {
    val onValueLatest by rememberUpdatedState(onValue)
    var widthPx by remember { mutableFloatStateOf(1f) }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    onValueLatest((down.position.x / size.width).coerceIn(0f, 1f))
                    down.consume()
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        onValueLatest((ch.position.x / size.width).coerceIn(0f, 1f))
                        ch.consume()
                    }
                }
            }
    ) {
        widthPx = size.width
        val r = size.height / 2f
        if (checker) {
            val cell = size.height / 2f
            var x = 0f
            var i = 0
            while (x < size.width) {
                drawRect(if (i % 2 == 0) Color(0xFFFFFFFF) else Color(0xFFDDDDDD), Offset(x, 0f), Size(cell, cell))
                drawRect(if (i % 2 == 1) Color(0xFFFFFFFF) else Color(0xFFDDDDDD), Offset(x, cell), Size(cell, cell))
                x += cell
                i++
            }
        }
        drawRoundRect(brush, cornerRadius = CornerRadius(r, r))
        val cx = (value.coerceIn(0f, 1f) * (size.width - 2 * r)) + r
        drawCircle(Color.White, r - 1.dp.toPx(), Offset(cx, r))
        drawCircle(Color.Black.copy(alpha = 0.25f), r - 1.dp.toPx(), Offset(cx, r), style = Stroke(1.dp.toPx()))
    }
}

/** Shows the picker as a bottom sheet on phones and as a dialog on large screens. */
@Composable
fun ColorPickerHost(
    title: String,
    initial: Color,
    compact: Boolean,
    documentColors: List<Long>,
    onChange: (Color) -> Unit,
    state: EditorState? = null,
    onVariable: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    // The eyedropper needs the canvas: the sheet steps aside and the picked colour goes to the same place
    val eyedropper: (() -> Unit)? = state?.let { s -> { app.maket.ui.Haptics.play(app.maket.ui.Haptic.CLICK); s.eyedropperRaw = false; s.eyedropper = { c -> onChange(c.toColor()) }; onDismiss() } }
    if (compact) {
        app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
            ColorPickerContent(initial, onChange, documentColors, Modifier.androidx_verticalScroll(), state, onVariable, eyedropper)
        }
    } else {
        app.maket.ui.components.ModalMark(onDismiss)
        Dialog(onDismissRequest = onDismiss) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.widthIn(max = 380.dp).followHand(),
            ) {
                Column {
                    Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 24.dp, top = 24.dp, end = 24.dp))
                    ColorPickerContent(initial, onChange, documentColors, Modifier.padding(horizontal = 8.dp).heightIn(max = 560.dp).androidx_verticalScroll(), state, onVariable, eyedropper)
                    Row(Modifier.fillMaxWidth().padding(end = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onDismiss) { Text(app.maket.ui.tr("Done", "Готово")) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Modifier.androidx_verticalScroll(): Modifier = this.verticalScroll(androidx.compose.foundation.rememberScrollState())


/**
 * Compact picker that lives right inside the Fill / Stroke section: saturation-brightness pad and hue,
 * so the colour can be tuned while the canvas stays in view.
 */
@Composable
fun InlineColorPicker(color: Long, onColor: (Long, String) -> Unit, keyPrefix: String) {
    val ext = color.toColor()
    var hsv by remember { mutableStateOf(ext.toHsv()) }
    // Follow outside changes (hex field, swatches, undo) without losing the hue of greys
    LaunchedEffect(color) { if (hsv.toColor().toArgbLong() != color) hsv = ext.toHsv().let { if (it.s < 0.01f || it.v < 0.01f) it.copy(h = hsv.h) else it } }
    val cur by rememberUpdatedState(hsv)
    val emit by rememberUpdatedState(onColor)
    fun update(n: Hsv, key: String) { hsv = n; emit(n.toColor().toArgbLong(), "$keyPrefix-$key") }
    val hueColor = Color.hsv(hsv.h.coerceIn(0f, 359.99f), 1f, 1f)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(
            Modifier.fillMaxWidth().height(128.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        fun setAt(p: Offset) = update(cur.copy(s = (p.x / size.width).coerceIn(0f, 1f), v = 1f - (p.y / size.height).coerceIn(0f, 1f)), "sv")
                        setAt(down.position); down.consume()
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            setAt(ch.position); ch.consume()
                        }
                    }
                }
        ) {
            // Gradients are clipped to the rounded pad; the knob is not, so it never gets cut at the edges
            val r = androidx.compose.ui.geometry.CornerRadius(20.dp.toPx())
            drawRoundRect(Brush.horizontalGradient(listOf(Color.White, hueColor)), cornerRadius = r)
            drawRoundRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)), cornerRadius = r)
            val p = Offset(hsv.s * size.width, (1f - hsv.v) * size.height)
            drawCircle(hsv.copy(a = 1f).toColor(), 9.dp.toPx(), p)
            drawCircle(Color.White, 11.dp.toPx(), p, style = Stroke(3.dp.toPx()))
            drawCircle(Color.Black.copy(alpha = 0.2f), 12.5f.dp.toPx(), p, style = Stroke(1.dp.toPx()))
        }
        GradientSlider(
            value = hsv.h / 360f,
            onValue = { update(cur.copy(h = it * 360f), "hue") },
            brush = Brush.horizontalGradient(listOf(0f, 60f, 120f, 180f, 240f, 300f, 359.9f).map { Color.hsv(it, 1f, 1f) }),
            checker = false,
        )
        val opaque = hsv.copy(a = 1f).toColor()
        GradientSlider(
            value = hsv.a,
            onValue = { update(cur.copy(a = it), "alpha") },
            brush = Brush.horizontalGradient(listOf(opaque.copy(alpha = 0f), opaque)),
            checker = true,
        )
    }
}


// ------------------------------------------------------------------ colour libraries

/** A named set of tonal ramps (dark → light). */
class ColorLibrary(val title: () -> String, val ramps: List<Pair<String, List<Long>>>)

private fun ramp(vararg hex: Long) = hex.toList()

/** Material 3 baseline tonal palettes (the lavender scheme), tones 10 … 99. */
private val M3Baseline = ColorLibrary({ app.maket.ui.tr("Material You", "Material You") }, listOf(
    "Primary" to ramp(0xFF21005D, 0xFF381E72, 0xFF4F378B, 0xFF6750A4, 0xFF7F67BE, 0xFF9A82DB, 0xFFB69DF8, 0xFFD0BCFF, 0xFFEADDFF, 0xFFF6EDFF, 0xFFFFFBFE),
    "Secondary" to ramp(0xFF1D192B, 0xFF332D41, 0xFF4A4458, 0xFF625B71, 0xFF7A7289, 0xFF958DA5, 0xFFB0A7C0, 0xFFCCC2DC, 0xFFE8DEF8, 0xFFF6EDFF, 0xFFFFFBFE),
    "Tertiary" to ramp(0xFF31111D, 0xFF492532, 0xFF633B48, 0xFF7D5260, 0xFF986977, 0xFFB58392, 0xFFD29DAC, 0xFFEFB8C8, 0xFFFFD8E4, 0xFFFFECF1, 0xFFFFFBFA),
    "Error" to ramp(0xFF410E0B, 0xFF601410, 0xFF8C1D18, 0xFFB3261E, 0xFFDC362E, 0xFFE46962, 0xFFEC928E, 0xFFF2B8B5, 0xFFF9DEDC, 0xFFFCEEEE, 0xFFFFFBF9),
    "Neutral" to ramp(0xFF1C1B1F, 0xFF313033, 0xFF484649, 0xFF605D62, 0xFF787579, 0xFF939094, 0xFFAEAAAE, 0xFFC9C5CA, 0xFFE6E1E5, 0xFFF4EFF4, 0xFFFFFBFE),
    "Neutral variant" to ramp(0xFF1D1A22, 0xFF322F37, 0xFF49454F, 0xFF605D66, 0xFF79747E, 0xFF938F99, 0xFFAEA9B4, 0xFFCAC4D0, 0xFFE7E0EC, 0xFFF5EEFA, 0xFFFFFBFE),
))

/** M3 accent hues as tonal ramps — lavender first, then the rest of the wheel. */
private val M3Accents = ColorLibrary({ app.maket.ui.tr("Accents", "Акценты") }, listOf(
    "Lavender" to 0xFF8E6FD8, "Violet" to 0xFF7B4FD6, "Indigo" to 0xFF4F5BD5, "Blue" to 0xFF2F6FE4, "Sky" to 0xFF2196D3,
    "Teal" to 0xFF1A9A8A, "Green" to 0xFF3A9A47, "Lime" to 0xFF8BAA1F, "Amber" to 0xFFE0A100, "Orange" to 0xFFE8711A,
    "Red" to 0xFFD93A32, "Pink" to 0xFFD8437F, "Rose" to 0xFFC2577A,
).map { (n, c) -> n to tonalRamp(c) })

/** Classic Material palette, shades 50 … 900. */
private val Material2 = ColorLibrary({ "Material" }, listOf(
    "Red" to ramp(0xFFFFEBEE, 0xFFFFCDD2, 0xFFEF9A9A, 0xFFE57373, 0xFFEF5350, 0xFFF44336, 0xFFE53935, 0xFFD32F2F, 0xFFC62828, 0xFFB71C1C).reversed(),
    "Purple" to ramp(0xFFF3E5F5, 0xFFE1BEE7, 0xFFCE93D8, 0xFFBA68C8, 0xFFAB47BC, 0xFF9C27B0, 0xFF8E24AA, 0xFF7B1FA2, 0xFF6A1B9A, 0xFF4A148C).reversed(),
    "Deep purple" to ramp(0xFFEDE7F6, 0xFFD1C4E9, 0xFFB39DDB, 0xFF9575CD, 0xFF7E57C2, 0xFF673AB7, 0xFF5E35B1, 0xFF512DA8, 0xFF4527A0, 0xFF311B92).reversed(),
    "Indigo" to ramp(0xFFE8EAF6, 0xFFC5CAE9, 0xFF9FA8DA, 0xFF7986CB, 0xFF5C6BC0, 0xFF3F51B5, 0xFF3949AB, 0xFF303F9F, 0xFF283593, 0xFF1A237E).reversed(),
    "Blue" to ramp(0xFFE3F2FD, 0xFFBBDEFB, 0xFF90CAF9, 0xFF64B5F6, 0xFF42A5F5, 0xFF2196F3, 0xFF1E88E5, 0xFF1976D2, 0xFF1565C0, 0xFF0D47A1).reversed(),
    "Teal" to ramp(0xFFE0F2F1, 0xFFB2DFDB, 0xFF80CBC4, 0xFF4DB6AC, 0xFF26A69A, 0xFF009688, 0xFF00897B, 0xFF00796B, 0xFF00695C, 0xFF004D40).reversed(),
    "Green" to ramp(0xFFE8F5E9, 0xFFC8E6C9, 0xFFA5D6A7, 0xFF81C784, 0xFF66BB6A, 0xFF4CAF50, 0xFF43A047, 0xFF388E3C, 0xFF2E7D32, 0xFF1B5E20).reversed(),
    "Amber" to ramp(0xFFFFF8E1, 0xFFFFECB3, 0xFFFFE082, 0xFFFFD54F, 0xFFFFCA28, 0xFFFFC107, 0xFFFFB300, 0xFFFFA000, 0xFFFF8F00, 0xFFFF6F00).reversed(),
    "Deep orange" to ramp(0xFFFBE9E7, 0xFFFFCCBC, 0xFFFFAB91, 0xFFFF8A65, 0xFFFF7043, 0xFFFF5722, 0xFFF4511E, 0xFFE64A19, 0xFFD84315, 0xFFBF360C).reversed(),
    "Blue grey" to ramp(0xFFECEFF1, 0xFFCFD8DC, 0xFFB0BEC5, 0xFF90A4AE, 0xFF78909C, 0xFF607D8B, 0xFF546E7A, 0xFF455A64, 0xFF37474F, 0xFF263238).reversed(),
))

/** Apple's iOS 26 system colours: each strip is light, then dark appearance; greys and backgrounds as iOS layers them. */
private val IosColors = ColorLibrary({ "iOS" }, listOf(
    "Red" to ramp(0xFFFF383C, 0xFFFF4245), "Orange" to ramp(0xFFFF8D28, 0xFFFF9230), "Yellow" to ramp(0xFFFFCC00, 0xFFFFD600),
    "Green" to ramp(0xFF34C759, 0xFF30D158), "Mint" to ramp(0xFF00C8B3, 0xFF00DAC3), "Teal" to ramp(0xFF00C3D0, 0xFF00D2E0),
    "Cyan" to ramp(0xFF00C0E8, 0xFF3CD3FE), "Blue" to ramp(0xFF0088FF, 0xFF0091FF), "Indigo" to ramp(0xFF6155F5, 0xFF6D7CFF),
    "Purple" to ramp(0xFFCB30E0, 0xFFDB34F2), "Pink" to ramp(0xFFFF2D55, 0xFFFF375F), "Brown" to ramp(0xFFAC7F5E, 0xFFB78A66),
    "Gray (light)" to ramp(0xFF8E8E93, 0xFFAEAEB2, 0xFFC7C7CC, 0xFFD1D1D6, 0xFFE5E5EA, 0xFFF2F2F7),
    "Gray (dark)" to ramp(0xFF8E8E93, 0xFF636366, 0xFF48484A, 0xFF3A3A3C, 0xFF2C2C2E, 0xFF1C1C1E),
    "Backgrounds" to ramp(0xFF000000, 0xFF1C1C1E, 0xFF2C2C2E, 0xFFF2F2F7, 0xFFFFFFFF),
    "Labels" to ramp(0xFF000000, 0x993C3C43, 0x4D3C3C43, 0x2E3C3C43, 0xFFFFFFFF, 0x99EBEBF5, 0x4DEBEBF5),
    "Fills" to ramp(0x33787880, 0x29787880, 0x1F767680, 0x14747480),
))

/** One UI: accent, its light and dark surfaces, text, states. */
private val OneUiColors = ColorLibrary({ "One UI" }, listOf(
    "Accent" to tonalRamp(0xFF387AFF),
    "Primary" to ramp(0xFF0072DE, 0xFF387AFF, 0xFF0381FE),
    "Light" to ramp(0xFF000000, 0xFF848487, 0xFFEAEAEA, 0xFFF1F1F3, 0xFFFCFCFF),
    "Dark" to ramp(0xFF010102, 0xFF17171A, 0xFF2E2E30, 0xFF5F5F61, 0xFF848487, 0xFFFFFFFF),
    "States" to ramp(0xFFD93E36, 0xFFFFCB0C, 0xFF3BCD61),
))

private val Greys = ColorLibrary({ app.maket.ui.tr("Greys", "Серые") }, listOf(
    "Grey" to (0..10).map { k -> val v = (k * 25.5f).toInt().coerceIn(0, 255).toLong(); 0xFF000000 or (v shl 16) or (v shl 8) or v },
    "Warm" to (0..10).map { k -> Color.hsv(30f, 0.06f, (k / 10f).coerceIn(0.04f, 1f)).toArgbLong() },
    "Cool" to (0..10).map { k -> Color.hsv(250f, 0.07f, (k / 10f).coerceIn(0.04f, 1f)).toArgbLong() },
))

private fun tonalRamp(c: Long): List<Long> {
    val hsv = c.toColor().toHsv()
    // 11 tones like M3: deep → pale, saturation eased at both ends
    return listOf(0.12f, 0.2f, 0.3f, 0.4f, 0.5f, 0.6f, 0.7f, 0.8f, 0.88f, 0.94f, 0.98f).map { l ->
        val v = if (l < 0.5f) 0.25f + l * 1.5f else 1f
        val sMul = if (l < 0.5f) 1f else (1f - (l - 0.5f) * 1.85f).coerceAtLeast(0.06f)
        Color.hsv(hsv.h.coerceIn(0f, 359.99f), (hsv.s * sMul).coerceIn(0f, 1f), v.coerceIn(0f, 1f)).toArgbLong()
    }
}

val ColorLibraries: List<ColorLibrary> = listOf(M3Baseline, M3Accents, IosColors, OneUiColors, Material2, Greys)

/**
 * Colour libraries: a chip row to switch, then compact tonal strips — each ramp is one connected bar,
 * the selected colour is marked with a ring.
 */
@Composable
fun ColorLibraries(current: Long, onPick: (Long) -> Unit) {
    var lib by remember { mutableStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ColorLibraries.forEachIndexed { i, l -> app.maket.ui.components.TonalChip(selected = i == lib, onClick = { lib = i }, label = { Text(l.title()) }) }
        }
        ColorLibraries[lib].ramps.forEach { (_, tones) -> TonalStrip(tones, current, onPick) }
    }
}

@Composable
private fun TonalStrip(tones: List<Long>, current: Long, onPick: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(14.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        tones.forEach { c ->
            val on = (c and 0xFFFFFF) == (current and 0xFFFFFF)
            Box(
                Modifier.weight(1f).fillMaxSize().background(c.toColor())
                    .clickable { app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK); onPick(c) },
                contentAlignment = Alignment.Center,
            ) {
                if (on) Box(Modifier.size(10.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (c.toColor().luminanceApprox() > 0.5f) Color.Black else Color.White))
            }
        }
    }
}
