// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import app.maket.ui.components.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import app.maket.ui.components.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AlignHorizontalCenter
import androidx.compose.material.icons.outlined.AlignVerticalCenter
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.FlipToFront
import androidx.compose.material.icons.outlined.FormatPaint
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.maket.data.AppSettings
import app.maket.model.ZOrder
import app.maket.platform.isDesktopPlatform
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.icons.MaketIcons
import app.maket.ui.tr
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/*
 * The bottom bar is the user's: which buttons, in what order, as many as they like. Two sets — the tools (nothing is
 * selected) and the actions for a selected layer. Settings keep the ids; an empty list means the standard set.
 */

/** Things a bar button needs from the screen around it. */
class BarActions(val insertImage: () -> Unit, val openLayers: () -> Unit)

/** One button the bar can hold. Ids are stored in settings: never rename them. */
class BarButton(
    val id: String,
    val label: () -> String,
    val icon: (EditorState) -> ImageVector,
    val selected: (EditorState) -> Boolean = { false },
    val enabled: (EditorState) -> Boolean = { true },
    val run: (EditorState, BarActions) -> Unit,
)

private fun tool(id: String, t: Tool) = BarButton(id, { t.label }, { t.icon() }, { it.tool == t }) { s, _ ->
    if (t != Tool.PEN) s.finishPen()
    s.tool = t
    if (t in ShapeTools) s.lastShapeTool = t else if (t in DrawTools) s.lastDrawTool = t
}

private fun act(id: String, en: String, ru: String, icon: ImageVector, enabled: (EditorState) -> Boolean = { true }, run: (EditorState) -> Unit) =
    BarButton(id, { tr(en, ru) }, { icon }, enabled = enabled) { s, _ -> run(s) }

/** Special buttons drawn by the bar itself (they hold variants, a colour, a menu). */
internal const val BAR_CURSOR = "cursor"
internal const val BAR_SHAPES = "shapes"
internal const val BAR_DRAW = "draw"
internal const val BAR_COLOR = "color"
internal const val BAR_MORE = "more"

/** Buttons for the bar while nothing is selected. */
val ToolBarButtons: List<BarButton> by lazy {
    listOf(
        BarButton(BAR_CURSOR, { tr("Select", "Выбор") }, { it.selectMode.icon() }, { it.tool == Tool.SELECT }) { s, _ -> s.finishPen(); s.tool = Tool.SELECT },
        tool("frame", Tool.FRAME),
        BarButton(BAR_SHAPES, { tr("Shapes", "Фигуры") }, { (if (it.tool in ShapeTools) it.tool else it.lastShapeTool).icon() }, { it.tool in ShapeTools }) { s, _ -> s.finishPen(); s.tool = s.lastShapeTool },
        tool("text", Tool.TEXT),
        BarButton(BAR_DRAW, { tr("Pen & pencil", "Перо и карандаш") }, { (if (it.tool in DrawTools) it.tool else it.lastDrawTool).icon() }, { it.tool in DrawTools }) { s, _ -> s.tool = s.lastDrawTool },
        BarButton("image", { tr("Image", "Картинка") }, { MaketIcons.Image }) { _, a -> a.insertImage() },
        BarButton("components", { tr("Components", "Компоненты") }, { MaketIcons.Components }, { it.libraryOpen }) { s, _ -> s.libraryOpen = !s.libraryOpen; if (s.libraryOpen) s.dockOpen = false },
        BarButton("layers", { tr("Layers", "Слои") }, { MaketIcons.Layers }) { _, a -> a.openLayers() },
        act("play", "Play", "Запустить", Icons.Outlined.PlayArrow) { it.play() },
        act("undo", "Undo", "Отменить", Icons.AutoMirrored.Outlined.Undo, { it.canUndo }) { it.undo() },
        act("redo", "Redo", "Повторить", Icons.AutoMirrored.Outlined.Redo, { it.canRedo }) { it.redo() },
        tool("hand", Tool.HAND),
        tool("rect", Tool.RECT), tool("ellipse", Tool.ELLIPSE), tool("line", Tool.LINE), tool("arrow", Tool.ARROW),
        tool("polygon", Tool.POLYGON), tool("star", Tool.STAR), tool("pen", Tool.PEN), tool("pencil", Tool.PENCIL),
        act("paste", "Paste", "Вставить", Icons.Outlined.ContentPaste) { it.paste() },
        act("fit", "Fit all", "Показать всё", MaketIcons.Size) { it.zoomToFit() },
        BarButton("multi", { tr("Select several", "Выбрать несколько") }, { Icons.Outlined.SelectAll }, { it.multiSelect }) { s, _ -> s.multiSelect = !s.multiSelect },
        act("colors", "File colours", "Цвета файла", Icons.Outlined.Palette) { it.fileColorsOpen = true },
        act("prototype", "Prototype", "Прототип", Icons.Outlined.TouchApp) { it.setPrototypeMode(!it.prototypeMode) },
        act("find", "Find a command", "Найти команду", Icons.Outlined.Search) { it.quickActionsOpen = true },
        act("variations", "Variations", "Вариации", Icons.Outlined.Contrast) { it.variationsOpen = true },
        act("steps", "Actions", "Действия", Icons.Outlined.FormatListBulleted) { it.stepsOpen = true },
        act("replace", "Find & replace", "Найти и заменить", Icons.Outlined.FindReplace) { it.findOpen = true },
        act("versions", "Version history", "История версий", Icons.Outlined.History) { it.versionsOpen = true },
        BarButton("dev", { tr("Dev mode", "Разработчику") }, { Icons.Outlined.Code }, { it.devMode }) { s, _ -> s.devMode = !s.devMode; if (s.devMode) s.dockSection = Section.CODE },
    )
}

private fun dock(id: String, en: String, ru: String, icon: ImageVector, section: Section) =
    BarButton(id, { tr(en, ru) }, { icon }, { it.dockOpen && it.dockSection == section }, { s -> section in sectionsFor(s.selectedNodes) }) { s, _ -> s.openDock(section) }

/** Buttons for the bar while something is selected. */
val SelectionBarButtons: List<BarButton> by lazy {
    listOf(
        BarButton(BAR_COLOR, { tr("Colour", "Цвет") }, { MaketIcons.Fill }) { s, _ ->
            val n = s.selectedNodes.firstOrNull()
            s.openDock(if (n?.fills?.isNotEmpty() == true || n?.type == app.maket.model.NodeType.TEXT) Section.FILL else Section.STROKE)
        },
        act("props", "Properties", "Свойства", Icons.Outlined.Tune) { it.openDock() },
        act("prototype", "Prototype", "Прототип", Icons.Outlined.TouchApp) { it.setPrototypeMode(true); it.dockOpen = true },
        act("duplicate", "Duplicate", "Дублировать", Icons.Outlined.LibraryAdd) { it.duplicate() },
        act("delete", "Delete", "Удалить", Icons.Outlined.Delete) { it.deleteSelection() },
        BarButton("styles", { tr("Styles", "Стили") }, { Icons.Outlined.Palette }, { it.stylesOpen }) { s, _ -> s.stylesOpen = true },
        BarButton("multi", { tr("Select several", "Выбрать несколько") }, { Icons.Outlined.SelectAll }, { it.multiSelect }) { s, _ -> s.multiSelect = !s.multiSelect },
        dock("export", "Export", "Экспорт", Icons.Outlined.IosShare, Section.EXPORT),
        BarButton(BAR_MORE, { tr("More", "Ещё") }, { Icons.Outlined.MoreHoriz }) { _, _ -> },
        act("copy", "Copy", "Копировать", Icons.Outlined.ContentCopy) { it.copy() },
        act("cut", "Cut", "Вырезать", Icons.Outlined.ContentCut) { it.cut() },
        act("paste", "Paste", "Вставить", Icons.Outlined.ContentPaste) { it.paste() },
        act("undo", "Undo", "Отменить", Icons.AutoMirrored.Outlined.Undo, { it.canUndo }) { it.undo() },
        dock("fx", "Effects", "Эффекты", MaketIcons.Effects, Section.EFFECTS),
        dock("corners", "Corners", "Углы", MaketIcons.Corner, Section.CORNERS),
        dock("stroke", "Stroke", "Обводка", MaketIcons.Stroke, Section.STROKE),
        dock("opacity", "Opacity", "Непрозрачность", MaketIcons.Opacity, Section.OPACITY),
        dock("solid", "3D & skew", "3D и наклон", Icons.Outlined.Transform, Section.DISTORT),
        dock("size", "Size & place", "Размер и место", MaketIcons.Size, Section.LAYOUT),
        act("group", "Group", "Сгруппировать", MaketIcons.Group) { it.group() },
        act("ungroup", "Ungroup", "Разгруппировать", Icons.Outlined.LayersClear) { it.ungroup() },
        act("autolayout", "Auto layout", "Автолейаут", MaketIcons.AutoLayout) { it.addAutoLayout() },
        act("wrap", "Wrap in frame", "Во фрейм", Icons.Outlined.CropFree) { it.wrapInFrame() },
        act("component", "Create component", "Сделать компонентом", MaketIcons.Components) { it.createComponent() },
        act("forward", "Bring forward", "Выше", Icons.Outlined.ArrowUpward) { it.reorder(ZOrder.FORWARD) },
        act("backward", "Send backward", "Ниже", Icons.Outlined.ArrowDownward) { it.reorder(ZOrder.BACKWARD) },
        act("front", "Bring to front", "На передний план", Icons.Outlined.FlipToFront) { it.reorder(ZOrder.FRONT) },
        act("back", "Send to back", "На задний план", Icons.Outlined.FlipToBack) { it.reorder(ZOrder.BACK) },
        act("centerh", "Centre across", "Центр по ширине", Icons.Outlined.AlignHorizontalCenter) { it.align(AlignOp.HCENTER) },
        act("centerv", "Centre down", "Центр по высоте", Icons.Outlined.AlignVerticalCenter) { it.align(AlignOp.VCENTER) },
        act("rotate", "Rotate 90°", "Повернуть на 90°", Icons.Outlined.RotateRight) { s -> s.selectedNodes.singleOrNull()?.let { s.setRotation(it.rotation + 90f) } },
        act("flip", "Mirror", "Отразить", Icons.Outlined.Flip) { it.flip(true) },
        BarButton("hide", { tr("Hide", "Скрыть") }, { s -> if (s.selectedNodes.isNotEmpty() && s.selectedNodes.all { !it.visible }) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff }) { s, _ -> s.toggleVisible() },
        BarButton("lock", { tr("Lock", "Закрепить") }, { s -> if (s.selectedNodes.isNotEmpty() && s.selectedNodes.all { it.locked }) Icons.Outlined.LockOpen else Icons.Outlined.Lock }) { s, _ -> s.toggleLocked() },
        act("repeat", "Repeat action", "Повторить действие", Icons.Outlined.Replay) { it.repeatLast() },
        act("copystyle", "Copy style", "Копировать стиль", Icons.Outlined.FormatPaint) { it.copyStyle() },
        act("pastestyle", "Paste style", "Вставить стиль", Icons.Outlined.ContentPaste, { it.styleSource != null }) { it.pasteStyle() },
        act("mask", "Mask", "Маска", MaketIcons.Mask) { it.useAsMask() },
        act("flatten", "Flatten", "Сделать вектором", MaketIcons.Vector) { it.flatten() },
        act("rename", "Rename", "Переименовать", Icons.Outlined.Edit) { s -> if (s.selection.size == 1) s.renamingId = s.selection.first() else s.renamingMany = true },
        act("play", "Play", "Запустить", Icons.Outlined.PlayArrow) { it.play() },
    )
}

private val ToolDefaults = listOf(BAR_CURSOR, "frame", BAR_SHAPES, "text", BAR_DRAW)
private val ToolDefaultsWide = listOf(BAR_CURSOR, "hand", "frame", BAR_SHAPES, "text", BAR_DRAW, "image")
private val SelectionDefaults = listOf(BAR_COLOR, "props", "prototype", "duplicate", "delete", "styles", "multi", "export", BAR_MORE)

/** The user's tools in their order (the standard ones until they choose). */
fun AppSettings.toolButtons(wide: Boolean): List<BarButton> = pick(barTools, if (wide) ToolDefaultsWide else ToolDefaults, ToolBarButtons)
fun AppSettings.selectionButtons(): List<BarButton> = pick(barActions, SelectionDefaults, SelectionBarButtons)

private fun pick(ids: List<String>, defaults: List<String>, all: List<BarButton>): List<BarButton> {
    val by = all.associateBy { it.id }
    return ids.distinct().mapNotNull { by[it] }.ifEmpty { defaults.mapNotNull { by[it] } }
}

// ------------------------------------------------------------------------------------------------- the setup sheet

/**
 * Sets the bottom bar up: what is on it (hold and drag to reorder, tap to take off), a live strip of how it looks, and
 * everything that can be added with one tap. Changes apply at once.
 */
@Composable
fun BarSetupSheet(state: EditorState?, settings: AppSettings, onChange: (AppSettings) -> Unit, startWithSelection: Boolean = false, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val st = state ?: remember { EditorState(app.maket.model.Document("bar", "", listOf(app.maket.model.Page("p", "")))) }
    var set by remember { mutableStateOf(if (startWithSelection) 1 else 0) }
    val latest by rememberUpdatedState(settings)
    val all = if (set == 0) ToolBarButtons else SelectionBarButtons
    val on = if (set == 0) settings.toolButtons(isDesktopPlatform) else settings.selectionButtons()
    fun save(ids: List<String>) = onChange(if (set == 0) latest.copy(barTools = ids) else latest.copy(barActions = ids))
    // From the settings as they are at the tap, so quick taps never add the same button twice
    fun toggle(b: BarButton) {
        val now = (if (set == 0) latest.toolButtons(isDesktopPlatform) else latest.selectionButtons()).map { it.id }
        when {
            b.id !in now -> { Haptics.play(Haptic.CONFIRM); save(now + b.id) }
            now.size > 1 -> { Haptics.play(Haptic.CLICK); save(now.filter { it != b.id }) }
            else -> Haptics.play(Haptic.REJECT)
        }
    }
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceContainerLow, halfFraction = 0.7f) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Bottom bar", "Нижняя панель"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            // Puts both sets back at once, whichever is open
            val changed = settings.barTools.isNotEmpty() || settings.barActions.isNotEmpty()
            TextButton(onClick = { Haptics.play(Haptic.CONFIRM); onChange(latest.copy(barTools = emptyList(), barActions = emptyList())) }, enabled = changed) { Text(tr("Reset", "Сбросить")) }
        }
        app.maket.ui.components.ConnectedToggle(
            listOf(tr("Tools", "Инструменты"), tr("With a layer selected", "Когда выбран слой")), set, { set = it },
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), height = 44.dp,
        )
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            // The bar itself: its buttons in their order, moved by dragging, taken off by their minus
            SetupLabel(tr("The bar", "Панель"), if (isDesktopPlatform) tr("Click a button to take it off, drag it to move", "Нажмите на кнопку — уберётся, тяните — передвинется") else tr("Tap a button to take it off, hold and drag to move", "Нажмите на кнопку — уберётся, удержите и тяните — передвинется"))
            Surface(
                shape = RoundedCornerShape(if (app.maket.ui.theme.isExpressive) 28.dp else 16.dp),
                color = if (set == 1 && app.maket.ui.theme.isExpressive) colors.primaryContainer else colors.surfaceContainerHighest,
                modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
            ) {
                key(set) { ReorderGrid(on, st, onOrder = { save(it) }, onRemove = { b -> toggle(b) }) }
            }
            // Everything there is: a tap puts a button on the bar, another takes it off
            SetupLabel(tr("All buttons", "Все кнопки"), tr("Tap to add, tap again to take off", "Нажмите — добавится, ещё раз — уберётся"))
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                val cols = (maxWidth / 80.dp).toInt().coerceAtLeast(3)
                val w = maxWidth / cols
                Column {
                    all.chunked(cols).forEach { line ->
                        Row { line.forEach { b -> key(b.id) { SetupTile(b, st, on = on.any { it.id == b.id }, Modifier.width(w).clickableTile { toggle(b) }) } } }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun Modifier.clickableTile(onClick: () -> Unit) = clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)

@Composable
private fun SetupLabel(title: String, hint: String) {
    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val TileHeight: Dp = 88.dp
/** A button on the bar: its icon alone, as on the bar. */
private val BarTile: Dp = 56.dp

@Composable
private fun SetupTile(b: BarButton, state: EditorState, on: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (on) colors.primary else colors.surfaceContainerHighest, Motion.fastEffects(), label = "tile")
    val fg by animateColorAsState(if (on) colors.onPrimary else colors.onSurfaceVariant, Motion.fastEffects(), label = "tileInk")
    // Expressive: a chosen button rounds into a circle
    val r by androidx.compose.animation.core.animateDpAsState(if (on && app.maket.ui.theme.isExpressive) 24.dp else 14.dp, Motion.fastSpatial(), label = "tileShape")
    Column(modifier.height(TileHeight).padding(horizontal = 2.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(r)).background(bg), contentAlignment = Alignment.Center) {
            Icon(b.icon(state), null, Modifier.size(24.dp), tint = fg)
        }
        Text(b.label(), style = MaterialTheme.typography.labelSmall, color = if (on) colors.onSurface else colors.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(top = 2.dp))
    }
}

/** A button lying on the bar. The whole tile is the target, the minus only says what a tap does. */
@Composable
private fun BarItem(b: BarButton, state: EditorState, lifted: Boolean, expressiveInk: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (lifted) colors.primary else androidx.compose.ui.graphics.Color.Transparent, Motion.fastEffects(), label = "barItem")
    Box(modifier.height(BarTile), contentAlignment = Alignment.Center) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
            Icon(b.icon(state), b.label(), Modifier.size(24.dp), tint = if (lifted) colors.onPrimary else if (expressiveInk) colors.onPrimaryContainer else colors.onSurfaceVariant)
        }
        Box(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp).size(20.dp).clip(CircleShape).background(colors.error), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Remove, tr("Take off", "Убрать") + ": " + b.label(), Modifier.size(14.dp), tint = colors.onError)
        }
    }
}

/**
 * Tiles that change places under the finger: the held one follows it, the others glide out of its way, and the new
 * order is kept when it is let go.
 */
@Composable
private fun ReorderGrid(items: List<BarButton>, state: EditorState, onOrder: (List<String>) -> Unit, onRemove: (BarButton) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        val density = LocalDensity.current
        val cols = (maxWidth / 60.dp).toInt().coerceAtLeast(4)
        val cellW = maxWidth / cols
        val wPx = with(density) { cellW.toPx() }
        val hPx = with(density) { BarTile.toPx() }
        // The order while dragging; settings get it on release
        var order by remember { mutableStateOf(items.map { it.id }) }
        var held by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(items) { if (held == null) order = items.map { it.id } }
        val by = items.associateBy { it.id }
        val shown = order.mapNotNull { by[it] } + items.filter { it.id !in order }
        val latestOrder by rememberUpdatedState(onOrder)
        val rows = (shown.size + cols - 1) / cols
        val boxH by androidx.compose.animation.core.animateDpAsState(BarTile * rows.coerceAtLeast(1), Motion.smooth(), label = "grid")
        Box(Modifier.fillMaxWidth().height(boxH)) {
            shown.forEachIndexed { i, b ->
                key(b.id) {
                    val home = Offset((i % cols) * wPx, (i / cols) * hPx)
                    val at = remember { Animatable(home, Offset.VectorConverter) }
                    val scope = rememberCoroutineScope()
                    val index by rememberUpdatedState(i)
                    LaunchedEffect(home, held == b.id) { if (held != b.id) at.animateTo(home, Motion.smooth()) }
                    val lift by androidx.compose.animation.core.animateFloatAsState(if (held == b.id) 1.1f else 1f, Motion.fastSpatial(), label = "lift")
                    fun start() { held = b.id; Haptics.play(Haptic.LONG_PRESS) }
                    fun move(d: Offset) {
                        scope.launch { at.snapTo(at.value + d) }
                        val p = at.value + d
                        val c = ((p.x + wPx / 2f) / wPx).toInt().coerceIn(0, cols - 1)
                        val r = ((p.y + hPx / 2f) / hPx).toInt().coerceIn(0, (order.size - 1) / cols)
                        val to = (r * cols + c).coerceIn(0, order.size - 1)
                        if (to != index && held == b.id) {
                            order = order.toMutableList().also { it.remove(b.id); it.add(to.coerceAtMost(it.size), b.id) }
                            Haptics.play(Haptic.TICK)
                        }
                    }
                    fun drop() { held = null; Haptics.play(Haptic.CLICK); latestOrder(order) }
                    val remove by rememberUpdatedState { onRemove(b) }
                    BarItem(
                        b, state, lifted = held == b.id, expressiveInk = false,
                        modifier = Modifier.width(cellW).zIndex(if (held == b.id) 1f else 0f)
                            .offset { IntOffset(at.value.x.roundToInt(), at.value.y.roundToInt()) }
                            .graphicsLayer { scaleX = lift; scaleY = lift }
                            // One gesture decides: let go without moving (however long it was held) takes the button off,
                            // a drag moves it, an early vertical slide is left to the sheet
                            .pointerInput(b.id) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val slop = viewConfiguration.touchSlop
                                    var lifted = false
                                    var moved = Offset.Zero
                                    // null: the finger stayed until the long press; true: lifted off; false: slid away
                                    val early: Boolean? = withTimeoutOrNull(if (isDesktopPlatform) Long.MAX_VALUE / 2 else viewConfiguration.longPressTimeoutMillis) {
                                        var end: Boolean? = null
                                        while (end == null) {
                                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                            if (ch == null || ch.isConsumed) { end = false; break }
                                            moved += ch.position - ch.previousPosition
                                            if (!ch.pressed) { ch.consume(); end = true }
                                            else if (moved.getDistance() > slop) { if (isDesktopPlatform) lifted = true; end = false }
                                        }
                                        end
                                    }
                                    if (early == true) { remove(); return@awaitEachGesture }
                                    if (early == false && !lifted) return@awaitEachGesture
                                    // Held: it comes along with the finger
                                    start()
                                    var travel = 0f
                                    try {
                                        while (true) {
                                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                            val d = ch.position - ch.previousPosition
                                            travel += d.getDistance()
                                            ch.consume()
                                            if (!ch.pressed) break
                                            if (lifted || travel > slop) { lifted = true; move(d) }
                                        }
                                    } finally {
                                        if (lifted) drop() else held = null
                                    }
                                    if (!lifted) remove()
                                }
                            },
                    )
                }
            }
        }
    }
}
