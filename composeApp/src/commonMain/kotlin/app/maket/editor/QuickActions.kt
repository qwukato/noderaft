// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.VerticalAlignCenter
import androidx.compose.material.icons.outlined.FormatAlignCenter
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import app.maket.model.ZOrder
import app.maket.ui.components.AnimatedDialog
import app.maket.ui.tr
import app.maket.platform.isDesktopPlatform

/** One command of the quick actions list; [tags] are extra words it is found by (its name in both languages, synonyms). */
internal class QuickCommand(val title: String, val keys: String, val enabled: Boolean, val tags: String = "", val section: String = "", val run: () -> Unit)

/** A command found by its English and Russian name alike, whatever the app's language. */
private fun cmd(en: String, ru: String, keys: String, enabled: Boolean, run: () -> Unit) =
    QuickCommand(tr(en, ru), keys, enabled, "$en $ru", run = run)

/** How well [c] matches the words of [q]: 0 = no match; higher is better (whole-title start > word start > inside). */
private fun score(c: QuickCommand, q: String): Int {
    fun norm(x: String) = x.lowercase().replace('ё', 'е')
    val title = norm(c.title)
    val hay = title + " " + norm(c.tags) + " " + norm(c.section)
    val words = norm(q).split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return 1
    if (!words.all { hay.contains(it) }) return 0
    var s = 10
    if (title.startsWith(words.first())) s += 30
    if (words.all { w -> title.split(' ', '/', '(', '«').any { it.startsWith(w) } }) s += 15
    if (words.all { title.contains(it) }) s += 10
    return s
}

internal fun quickCommands(state: EditorState, insertImage: () -> Unit, showShortcuts: () -> Unit): List<QuickCommand> {
    val sel = state.selection.isNotEmpty()
    val one = state.selection.size == 1
    val many = state.selection.size > 1
    // Each flow can be played straight from here
    val flows = state.liveFlows().map { f -> cmd("Play flow “${f.name}”", "Запустить поток «${f.name}»", "", true) { state.playFlow(f) } }
    return flows + listOf(
        cmd("Undo", "Отменить", "Ctrl+Z", true) { state.undo() },
        cmd("Set up the bottom bar", "Настроить нижнюю панель", "", true) { state.barSetupOpen = true },
        cmd("Redo", "Повторить", "Ctrl+Shift+Z", true) { state.redo() },
        cmd("Copy", "Копировать", "Ctrl+C", sel) { state.copy() },
        cmd("Cut", "Вырезать", "Ctrl+X", sel) { state.cut() },
        cmd("Paste", "Вставить", "Ctrl+V", true) { state.paste() },
        cmd("Paste in place", "Вставить на то же место", "Ctrl+Shift+V", true) { state.pasteInPlace() },
        cmd("Duplicate", "Дублировать", "Ctrl+D", sel) { state.duplicate() },
        cmd("Delete", "Удалить", "Delete", sel) { state.deleteSelection() },
        cmd("Select all", "Выделить всё", "Ctrl+A", true) { state.selectAll() },
        cmd("Select matching layers", "Выделить похожие", "", one) { state.selectMatching() },
        cmd("Select parent", "Выбрать родителя", "Shift+Enter", sel) { state.selectParent() },
        cmd("Select children", "Выбрать вложенные", "Enter", sel) { state.selectChildren() },
        cmd("Rename", "Переименовать", "Ctrl+R", sel) { if (one) state.renamingId = state.selection.first() else state.renamingMany = true },
        cmd("Group", "Группировать", "Ctrl+G", sel) { state.group() },
        cmd("Ungroup", "Разгруппировать", "Ctrl+Shift+G", sel) { state.ungroup() },
        cmd("Frame selection", "Обернуть во фрейм", "Ctrl+Alt+G", sel) { state.wrapInFrame() },
        cmd("Add auto layout", "Добавить автолэйаут", "Shift+A", sel) { state.addAutoLayout() },
        cmd("Create component", "Создать компонент", "Ctrl+Alt+K", sel) { state.createComponent() },
        cmd("Use as mask", "Использовать как маску", "Ctrl+Alt+M", sel) { state.useAsMask() },
        cmd("Flatten", "Объединить в вектор", "Ctrl+E", sel) { state.flatten() },
        cmd("Outline stroke", "Обводку в контур", "Ctrl+Shift+O", sel) { state.outlineStroke() },
        cmd("Bring to front", "На передний план", "Ctrl+Shift+]", sel) { state.reorder(ZOrder.FRONT) },
        cmd("Bring forward", "Выше", "Ctrl+]", sel) { state.reorder(ZOrder.FORWARD) },
        cmd("Send backward", "Ниже", "Ctrl+[", sel) { state.reorder(ZOrder.BACKWARD) },
        cmd("Send to back", "На задний план", "Ctrl+Shift+[", sel) { state.reorder(ZOrder.BACK) },
        cmd("Align left", "Выровнять влево", "Alt+A", sel) { state.align(AlignOp.LEFT) },
        cmd("Align horizontal centers", "По центру горизонтально", "Alt+H", sel) { state.align(AlignOp.HCENTER) },
        cmd("Align right", "Выровнять вправо", "Alt+D", sel) { state.align(AlignOp.RIGHT) },
        cmd("Align top", "Выровнять вверх", "Alt+W", sel) { state.align(AlignOp.TOP) },
        cmd("Align vertical centers", "По центру вертикально", "Alt+V", sel) { state.align(AlignOp.VCENTER) },
        cmd("Align bottom", "Выровнять вниз", "Alt+S", sel) { state.align(AlignOp.BOTTOM) },
        cmd("Tidy up", "Упорядочить", "Ctrl+Alt+T", many) { state.tidyUp() },
        cmd("Flip horizontal", "Отразить по горизонтали", "Shift+H", sel) { state.flip(true) },
        cmd("Flip vertical", "Отразить по вертикали", "Shift+V", sel) { state.flip(false) },
        cmd("Show / hide", "Показать / скрыть", "Ctrl+Shift+H", sel) { state.toggleVisible() },
        cmd("Lock / unlock", "Закрепить / открепить", "Ctrl+Shift+L", sel) { state.toggleLocked() },
        cmd("Swap fill and stroke", "Заливка вместо обводки", "Shift+X", sel) { state.swapFillAndStroke() },
        cmd("Copy style", "Копировать стиль", "Ctrl+Alt+C", one) { state.copyStyle() },
        cmd("Paste style", "Вставить стиль", "Ctrl+Alt+V", sel) { state.pasteStyle() },
        cmd("Pick color from canvas", "Взять цвет пипеткой", "I", sel) {
            state.eyedropper = { c -> state.updateSelected("fill") { n -> n.copy(fills = listOf(app.maket.model.Fill(c))) } }
        },
        cmd("Place image", "Вставить картинку", "Ctrl+Shift+K", true) { insertImage() },
        cmd("Export", "Экспорт", "Ctrl+Shift+E", sel) { state.openDock(Section.EXPORT) },
        cmd("Version history", "История версий", "", true) { state.versionsOpen = true },
        cmd("Play prototype", "Запустить прототип", "Ctrl+Alt+Enter", true) { state.play() },
        QuickCommand(if (state.prototypeMode) tr("Design mode", "Режим дизайна") else tr("Prototype mode", "Режим прототипа"), if (state.prototypeMode) "Alt+8" else "Alt+9", true) {
            state.setPrototypeMode(!state.prototypeMode)
        },
        cmd("Connect to a frame…", "Связать с фреймом…", "", one) {
            val id = state.selection.first()
            state.setPrototypeMode(true)
            state.protoPick = id
        },
        cmd("Add interaction", "Добавить взаимодействие", "", one) {
            val id = state.selection.first()
            state.setPrototypeMode(true)
            state.addInteraction(id)
            state.dockOpen = true
        },
        cmd("Add flow starting point", "Добавить начало потока", "", one && state.selectedNodes.firstOrNull()?.let { it.parentId == null && it.type == app.maket.model.NodeType.FRAME } == true) {
            state.addFlow(state.selection.first())
        },
        cmd("Share prototype as a web page", "Поделиться прототипом веб-страницей", "", state.topFrames().isNotEmpty()) { state.saveHtmlPrototype() },
        cmd("Zoom to fit", "Показать всё", "Shift+1", true) { state.zoomToFit() },
        cmd("Zoom to selection", "К выделенному", "Shift+2", sel) { state.zoomToSelection() },
        cmd("Zoom to 100%", "Масштаб 100%", "Shift+0", true) { state.zoomTo100() },
        cmd("Next frame", "Следующий фрейм", "N", true) { state.jumpFrame(1) },
        cmd("Previous frame", "Предыдущий фрейм", "Shift+N", true) { state.jumpFrame(-1) },
        cmd("Move tool", "Выделение", "V", true) { state.tool = Tool.SELECT },
        cmd("Frame tool", "Фрейм", "F", true) { state.tool = Tool.FRAME },
        cmd("Rectangle", "Прямоугольник", "R", true) { state.tool = Tool.RECT; state.lastShapeTool = Tool.RECT },
        cmd("Ellipse", "Эллипс", "O", true) { state.tool = Tool.ELLIPSE; state.lastShapeTool = Tool.ELLIPSE },
        cmd("Line", "Линия", "L", true) { state.tool = Tool.LINE; state.lastShapeTool = Tool.LINE },
        cmd("Arrow", "Стрелка", "Shift+L", true) { state.tool = Tool.ARROW; state.lastShapeTool = Tool.ARROW },
        cmd("Text", "Текст", "T", true) { state.tool = Tool.TEXT },
        cmd("Pen", "Перо", "P", true) { state.tool = Tool.PEN; state.lastDrawTool = Tool.PEN },
        cmd("Pencil", "Карандаш", "Shift+P", true) { state.tool = Tool.PENCIL; state.lastDrawTool = Tool.PENCIL },
        cmd("Hand", "Рука", "H", true) { state.tool = Tool.HAND },
        cmd("Keyboard shortcuts", "Горячие клавиши", "F1", true) { showShortcuts() },
        // Panels
        cmd("Properties", "Свойства", "", sel) { state.openDock() },
        cmd("Layers and pages", "Слои и страницы", "", true) { state.layersRequest++ },
        cmd("Components library", "Компоненты, библиотека", "", true) { state.libraryOpen = true; state.dockOpen = false },
        cmd("Variations (dark theme, sizes)", "Вариации (тёмная тема, размеры)", "", true) { state.variationsOpen = true },
        cmd("File colours", "Цвета файла (схема, colors.xml)", "", true) { state.fileColorsOpen = true },
        cmd("Styles", "Стили", "", true) { state.stylesOpen = true },
        cmd("3D and skew", "3D и наклон", "", one) { state.openDock(Section.DISTORT) },
        cmd("Edit points", "Редактировать точки", "Enter", one) { state.selection.firstOrNull()?.let { state.startPointEditing(it) } },
        cmd("Move out of frame", "Вынести из фрейма", "", sel) { state.moveOutOfParent() },
        cmd("Select several (multi-select)", "Выбрать несколько", "", true) { state.multiSelect = !state.multiSelect },
        cmd("Developer mode (code)", "Режим разработчика (код)", "", true) { state.devMode = !state.devMode },
    ) + settingsCommands()
}

/** Canvas settings as commands, when the screen hands them over. */
internal var settingsCommands: () -> List<QuickCommand> = { emptyList() }

/** Commands that toggle the canvas settings (each says what it will do). */
internal fun canvasSettingCommands(settings: app.maket.data.AppSettings, change: (app.maket.data.AppSettings) -> Unit): List<QuickCommand> {
    fun t(on: Boolean, en: String, ru: String, f: (Boolean) -> app.maket.data.AppSettings) =
        QuickCommand((if (on) tr("Turn off: ", "Выключить: ") else tr("Turn on: ", "Включить: ")) + tr(en, ru), "", true, "$en $ru setting настройка", run = { change(f(!on)) })
    return listOf(
        t(settings.smartGuides, "magnet (snapping)", "магнит (привязка)") { settings.copy(smartGuides = it) },
        t(settings.snapToPixels, "snap to pixels", "привязку к пикселям") { settings.copy(snapToPixels = it) },
        t(settings.showFrameNames, "frame names", "названия фреймов") { settings.copy(showFrameNames = it) },
        t(settings.showHints, "tips", "подсказки") { settings.copy(showHints = it) },
    )
}

/** What a command looks like in the Expressive palette: found by the words of its English name. */
private fun QuickCommand.icon(): androidx.compose.ui.graphics.vector.ImageVector {
    val t = " " + tags.lowercase()
    fun has(vararg w: String) = w.any { t.contains(" $it") }
    return when {
        section.isNotEmpty() -> Icons.Outlined.Layers
        has("undo") -> Icons.AutoMirrored.Outlined.Undo
        has("redo") -> Icons.AutoMirrored.Outlined.Redo
        has("setting", "bottom bar", "set up") -> Icons.Outlined.Tune
        has("style", "colours", "swap fill") -> Icons.Outlined.Palette
        has("pick color") -> Icons.Outlined.Colorize
        has("copy") -> Icons.Outlined.ContentCopy
        has("cut") -> Icons.Outlined.ContentCut
        has("paste") -> Icons.Outlined.ContentPaste
        has("duplicate") -> Icons.Outlined.LibraryAdd
        has("delete") -> Icons.Outlined.Delete
        has("place image") -> Icons.Outlined.Image
        has("select") -> Icons.Outlined.SelectAll
        has("rename", "edit points") -> Icons.Outlined.Edit
        has("group", "ungroup") -> Icons.Outlined.Group
        has("auto layout") -> Icons.Outlined.ViewAgenda
        has("component", "components") -> Icons.Outlined.Widgets
        has("frame selection", "frame tool", "next frame", "previous frame", "move out") -> Icons.Outlined.CropFree
        has("export") -> Icons.Outlined.FileDownload
        has("version") -> Icons.Outlined.History
        has("play") -> Icons.Outlined.PlayArrow
        has("interaction", "prototype", "flow", "design mode") -> Icons.Outlined.TouchApp
        has("connect", "share") -> Icons.Outlined.Link
        has("zoom to") -> Icons.Outlined.CenterFocusStrong
        has("zoom") -> Icons.Outlined.ZoomIn
        has("keyboard") -> Icons.Outlined.Keyboard
        has("variations") -> Icons.Outlined.Contrast
        has("developer") -> Icons.Outlined.Code
        has("show", "hide") -> Icons.Outlined.Visibility
        has("lock") -> Icons.Outlined.Lock
        has("flip") -> Icons.Outlined.Flip
        has("align top", "align bottom", "align vertical") -> Icons.Outlined.VerticalAlignCenter
        has("align", "tidy") -> Icons.Outlined.FormatAlignCenter
        has("bring", "send", "layers") -> Icons.Outlined.Layers
        has("3d") -> Icons.Outlined.ViewInAr
        has("text") -> Icons.Outlined.TextFields
        has("pen", "pencil", "line", "arrow", "flatten", "outline") -> Icons.Outlined.Gesture
        has("hand") -> Icons.Outlined.PanTool
        has("rectangle", "ellipse", "use as mask", "move tool") -> Icons.Outlined.CropSquare
        has("properties") -> Icons.Outlined.Settings
        else -> Icons.Outlined.Bolt
    }
}

/** The last commands run from the palette (this session). */
internal object QuickRecents { var titles: List<String> = emptyList() }

/** Ctrl+/ — search every command by name and run it with Enter, like Figma's quick actions. */
@Composable
internal fun QuickActionsDialog(state: EditorState, insertImage: () -> Unit, showShortcuts: () -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var cursor by remember { mutableIntStateOf(0) }
    val all = remember(state.selection) { quickCommands(state, insertImage, showShortcuts) }
    val list = remember(query, all) {
        val q = query.trim()
        if (q.isEmpty()) {
            // Nothing typed: what you used last first, then everything that applies now
            val recent = QuickRecents.titles.mapNotNull { t -> all.firstOrNull { it.title == t && it.enabled } }
            recent + all.filter { it.enabled && it !in recent }
        } else {
            val found = all.filter { it.enabled }.map { it to score(it, q) }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
            // Layers by name too: picks one and brings it into view
            val ql = q.lowercase()
            val layers = state.nodes.filter { it.name.lowercase().contains(ql) }.take(8).map { n ->
                QuickCommand(n.name, "", true, section = tr("Layer", "Слой"), run = { state.selection = setOf(n.id); state.zoomToSelection() })
            }
            found + layers
        }
    }
    if (cursor >= list.size) cursor = (list.size - 1).coerceAtLeast(0)
    val focus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(cursor) { if (list.isNotEmpty()) listState.animateScrollToItem((cursor - 3).coerceAtLeast(0)) }
    fun run(c: QuickCommand) {
        onDismiss()
        if (c.section.isEmpty()) QuickRecents.titles = (listOf(c.title) + QuickRecents.titles.filter { it != c.title }).take(5)
        c.run()
    }
    AnimatedDialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 6.dp, modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
            Column {
                val e = app.maket.ui.theme.isExpressive
                // Expressive: the search is a field of its own, results lie under it as cards; Material 3: a search bar with a divider
                Row(
                    if (e) Modifier.padding(10.dp).fillMaxWidth().clip(androidx.compose.foundation.shape.CircleShape).background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(horizontal = 20.dp, vertical = 16.dp)
                    else Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text(tr("Command or layer", "Команда или слой"), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it; cursor = 0 },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus).onPreviewKeyEvent { e ->
                                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (e.key) {
                                    Key.DirectionDown -> { if (list.isNotEmpty()) cursor = (cursor + 1) % list.size; true }
                                    Key.DirectionUp -> { if (list.isNotEmpty()) cursor = (cursor - 1 + list.size) % list.size; true }
                                    Key.Enter, Key.NumPadEnter -> { list.getOrNull(cursor)?.let { run(it) }; true }
                                    Key.Escape -> { onDismiss(); true }
                                    else -> false
                                }
                            },
                        )
                    }
                }
                if (!e) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (list.isEmpty() && e) {
                    app.maket.ui.components.EmptyState(Icons.Outlined.Search, tr("Nothing found", "Ничего не найдено"), tr("Try another word, or a layer's name.", "Попробуйте другое слово или имя слоя."), Modifier.padding(top = 8.dp, bottom = 28.dp))
                } else if (e) {
                    val colors = MaterialTheme.colorScheme
                    val recent = if (query.isBlank()) QuickRecents.titles.count { t -> all.any { it.title == t && it.enabled } } else 0
                    LazyColumn(Modifier.heightIn(max = 460.dp).padding(horizontal = 10.dp), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        itemsIndexed(list) { i, c ->
                            val on = i == cursor
                            val top = i == 0 || i == recent; val end = i == list.lastIndex || i == recent - 1
                            val r by androidx.compose.animation.core.animateDpAsState(if (on) 28.dp else 6.dp, app.maket.ui.Motion.fastSpatial(), label = "qr")
                            val bg by androidx.compose.animation.animateColorAsState(if (on) colors.primaryContainer else colors.surfaceContainerLow, app.maket.ui.Motion.fastEffects(), label = "qa")
                            val a = maxOf(r, if (top) 24.dp else 0.dp); val b = maxOf(r, if (end) 24.dp else 0.dp)
                            val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            val pressed by source.collectIsPressedAsState()
                            Row(
                                Modifier.padding(top = if (i == recent && recent > 0) 8.dp else 0.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = a, topEnd = a, bottomStart = b, bottomEnd = b)).background(bg)
                                    .clickable(source, androidx.compose.material3.ripple()) { run(c) }.padding(start = 8.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val tone = app.maket.ui.components.toneOf(i)
                                app.maket.ui.components.ShapeAvatar(app.maket.ui.components.shapeOf(i), if (on) colors.primary else tone.box, pressed, size = 42.dp) {
                                    Icon(if (i < recent) Icons.Outlined.History else c.icon(), null, Modifier.size(21.dp), tint = if (on) colors.onPrimary else tone.ink)
                                }
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    if (c.section.isNotEmpty()) Text(c.section, style = MaterialTheme.typography.labelSmall, color = colors.primary)
                                    Text(c.title, style = MaterialTheme.typography.titleSmall, color = if (on) colors.onPrimaryContainer else colors.onSurface)
                                }
                                if (c.keys.isNotEmpty() && isDesktopPlatform) Text(
                                    c.keys, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(colors.surfaceContainerHighest).padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                } else if (list.isEmpty()) {
                    Text(tr("Nothing found", "Ничего не найдено"), Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    val colors = MaterialTheme.colorScheme
                    // Material 3: full-width list rows (the highlighted one tinted); Expressive: pills that
                    // round into place, with the shortcut on a small key cap
                    LazyColumn(Modifier.heightIn(max = 420.dp).padding(horizontal = if (e) 8.dp else 0.dp, vertical = 8.dp), state = listState) {
                        itemsIndexed(list) { i, c ->
                            val on = i == cursor
                            val bg by androidx.compose.animation.animateColorAsState(if (on) colors.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent, app.maket.ui.Motion.fastEffects(), label = "qa")
                            Row(
                                Modifier.fillMaxWidth().then(if (e) Modifier.clip(androidx.compose.foundation.shape.CircleShape) else Modifier)
                                    .background(bg)
                                    .clickable { run(c) }
                                    .padding(horizontal = if (e) 16.dp else 24.dp, vertical = if (e) 10.dp else 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    if (c.section.isNotEmpty()) Text(c.section, style = MaterialTheme.typography.labelSmall, color = colors.primary)
                                    Text(c.title, style = MaterialTheme.typography.bodyLarge, color = if (on) colors.onSecondaryContainer else colors.onSurface, maxLines = 2)
                                }
                                if (c.keys.isNotEmpty() && isDesktopPlatform) {
                                    if (e) Text(
                                        c.keys, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(colors.surfaceContainerHighest).padding(horizontal = 8.dp, vertical = 2.dp),
                                    ) else Text(c.keys, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
