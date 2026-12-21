// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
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

/** One command of the quick actions list. */
internal class QuickCommand(val title: String, val keys: String, val enabled: Boolean, val run: () -> Unit)

internal fun quickCommands(state: EditorState, insertImage: () -> Unit, showShortcuts: () -> Unit): List<QuickCommand> {
    val sel = state.selection.isNotEmpty()
    val one = state.selection.size == 1
    val many = state.selection.size > 1
    // Each flow can be played straight from here
    val flows = state.liveFlows().map { f -> QuickCommand(tr("Play flow “${f.name}”", "Запустить поток «${f.name}»"), "", true) { state.playFlow(f) } }
    return flows + listOf(
        QuickCommand(tr("Undo", "Отменить"), "Ctrl+Z", true) { state.undo() },
        QuickCommand(tr("Redo", "Повторить"), "Ctrl+Shift+Z", true) { state.redo() },
        QuickCommand(tr("Copy", "Копировать"), "Ctrl+C", sel) { state.copy() },
        QuickCommand(tr("Cut", "Вырезать"), "Ctrl+X", sel) { state.cut() },
        QuickCommand(tr("Paste", "Вставить"), "Ctrl+V", true) { state.paste() },
        QuickCommand(tr("Paste in place", "Вставить на то же место"), "Ctrl+Shift+V", true) { state.pasteInPlace() },
        QuickCommand(tr("Duplicate", "Дублировать"), "Ctrl+D", sel) { state.duplicate() },
        QuickCommand(tr("Delete", "Удалить"), "Delete", sel) { state.deleteSelection() },
        QuickCommand(tr("Select all", "Выделить всё"), "Ctrl+A", true) { state.selectAll() },
        QuickCommand(tr("Select matching layers", "Выделить похожие"), "", one) { state.selectMatching() },
        QuickCommand(tr("Select parent", "Выбрать родителя"), "Shift+Enter", sel) { state.selectParent() },
        QuickCommand(tr("Select children", "Выбрать вложенные"), "Enter", sel) { state.selectChildren() },
        QuickCommand(tr("Rename", "Переименовать"), "Ctrl+R", sel) { if (one) state.renamingId = state.selection.first() else state.renamingMany = true },
        QuickCommand(tr("Group", "Группировать"), "Ctrl+G", sel) { state.group() },
        QuickCommand(tr("Ungroup", "Разгруппировать"), "Ctrl+Shift+G", sel) { state.ungroup() },
        QuickCommand(tr("Frame selection", "Обернуть во фрейм"), "Ctrl+Alt+G", sel) { state.wrapInFrame() },
        QuickCommand(tr("Add auto layout", "Добавить автолэйаут"), "Shift+A", sel) { state.addAutoLayout() },
        QuickCommand(tr("Create component", "Создать компонент"), "Ctrl+Alt+K", sel) { state.createComponent() },
        QuickCommand(tr("Use as mask", "Использовать как маску"), "Ctrl+Alt+M", sel) { state.useAsMask() },
        QuickCommand(tr("Flatten", "Объединить в вектор"), "Ctrl+E", sel) { state.flatten() },
        QuickCommand(tr("Outline stroke", "Обводку в контур"), "Ctrl+Shift+O", sel) { state.outlineStroke() },
        QuickCommand(tr("Bring to front", "На передний план"), "Ctrl+Shift+]", sel) { state.reorder(ZOrder.FRONT) },
        QuickCommand(tr("Bring forward", "Выше"), "Ctrl+]", sel) { state.reorder(ZOrder.FORWARD) },
        QuickCommand(tr("Send backward", "Ниже"), "Ctrl+[", sel) { state.reorder(ZOrder.BACKWARD) },
        QuickCommand(tr("Send to back", "На задний план"), "Ctrl+Shift+[", sel) { state.reorder(ZOrder.BACK) },
        QuickCommand(tr("Align left", "Выровнять влево"), "Alt+A", sel) { state.align(AlignOp.LEFT) },
        QuickCommand(tr("Align horizontal centers", "По центру горизонтально"), "Alt+H", sel) { state.align(AlignOp.HCENTER) },
        QuickCommand(tr("Align right", "Выровнять вправо"), "Alt+D", sel) { state.align(AlignOp.RIGHT) },
        QuickCommand(tr("Align top", "Выровнять вверх"), "Alt+W", sel) { state.align(AlignOp.TOP) },
        QuickCommand(tr("Align vertical centers", "По центру вертикально"), "Alt+V", sel) { state.align(AlignOp.VCENTER) },
        QuickCommand(tr("Align bottom", "Выровнять вниз"), "Alt+S", sel) { state.align(AlignOp.BOTTOM) },
        QuickCommand(tr("Tidy up", "Упорядочить"), "Ctrl+Alt+T", many) { state.tidyUp() },
        QuickCommand(tr("Flip horizontal", "Отразить по горизонтали"), "Shift+H", sel) { state.flip(true) },
        QuickCommand(tr("Flip vertical", "Отразить по вертикали"), "Shift+V", sel) { state.flip(false) },
        QuickCommand(tr("Show / hide", "Показать / скрыть"), "Ctrl+Shift+H", sel) { state.toggleVisible() },
        QuickCommand(tr("Lock / unlock", "Закрепить / открепить"), "Ctrl+Shift+L", sel) { state.toggleLocked() },
        QuickCommand(tr("Swap fill and stroke", "Заливку ↔ обводку"), "Shift+X", sel) { state.swapFillAndStroke() },
        QuickCommand(tr("Copy style", "Копировать стиль"), "Ctrl+Alt+C", one) { state.copyStyle() },
        QuickCommand(tr("Paste style", "Вставить стиль"), "Ctrl+Alt+V", sel) { state.pasteStyle() },
        QuickCommand(tr("Pick color from canvas", "Взять цвет пипеткой"), "I", sel) {
            state.eyedropper = { c -> state.updateSelected("fill") { n -> n.copy(fills = listOf(app.maket.model.Fill(c))) } }
        },
        QuickCommand(tr("Place image", "Вставить картинку"), "Ctrl+Shift+K", true) { insertImage() },
        QuickCommand(tr("Export", "Экспорт"), "Ctrl+Shift+E", sel) { state.openDock(Section.EXPORT) },
        QuickCommand(tr("Version history", "История версий"), "", true) { state.versionsOpen = true },
        QuickCommand(tr("Play prototype", "Запустить прототип"), "Ctrl+Alt+Enter", true) { state.play() },
        QuickCommand(if (state.prototypeMode) tr("Design mode", "Режим дизайна") else tr("Prototype mode", "Режим прототипа"), if (state.prototypeMode) "Alt+8" else "Alt+9", true) {
            state.setPrototypeMode(!state.prototypeMode)
        },
        QuickCommand(tr("Connect to a frame…", "Связать с фреймом…"), "", one) {
            val id = state.selection.first()
            state.setPrototypeMode(true)
            state.protoPick = id
        },
        QuickCommand(tr("Add interaction", "Добавить взаимодействие"), "", one) {
            val id = state.selection.first()
            state.setPrototypeMode(true)
            state.addInteraction(id)
            state.dockOpen = true
        },
        QuickCommand(tr("Add flow starting point", "Добавить начало потока"), "", one && state.selectedNodes.firstOrNull()?.let { it.parentId == null && it.type == app.maket.model.NodeType.FRAME } == true) {
            state.addFlow(state.selection.first())
        },
        QuickCommand(tr("Share prototype as a web page", "Поделиться прототипом веб-страницей"), "", state.topFrames().isNotEmpty()) { state.saveHtmlPrototype() },
        QuickCommand(tr("Zoom to fit", "Показать всё"), "Shift+1", true) { state.zoomToFit() },
        QuickCommand(tr("Zoom to selection", "К выделенному"), "Shift+2", sel) { state.zoomToSelection() },
        QuickCommand(tr("Zoom to 100%", "Масштаб 100%"), "Shift+0", true) { state.zoomTo100() },
        QuickCommand(tr("Next frame", "Следующий фрейм"), "N", true) { state.jumpFrame(1) },
        QuickCommand(tr("Previous frame", "Предыдущий фрейм"), "Shift+N", true) { state.jumpFrame(-1) },
        QuickCommand(tr("Move tool", "Выделение"), "V", true) { state.tool = Tool.SELECT },
        QuickCommand(tr("Frame tool", "Фрейм"), "F", true) { state.tool = Tool.FRAME },
        QuickCommand(tr("Rectangle", "Прямоугольник"), "R", true) { state.tool = Tool.RECT; state.lastShapeTool = Tool.RECT },
        QuickCommand(tr("Ellipse", "Эллипс"), "O", true) { state.tool = Tool.ELLIPSE; state.lastShapeTool = Tool.ELLIPSE },
        QuickCommand(tr("Line", "Линия"), "L", true) { state.tool = Tool.LINE; state.lastShapeTool = Tool.LINE },
        QuickCommand(tr("Arrow", "Стрелка"), "Shift+L", true) { state.tool = Tool.ARROW; state.lastShapeTool = Tool.ARROW },
        QuickCommand(tr("Text", "Текст"), "T", true) { state.tool = Tool.TEXT },
        QuickCommand(tr("Pen", "Перо"), "P", true) { state.tool = Tool.PEN; state.lastDrawTool = Tool.PEN },
        QuickCommand(tr("Pencil", "Карандаш"), "Shift+P", true) { state.tool = Tool.PENCIL; state.lastDrawTool = Tool.PENCIL },
        QuickCommand(tr("Hand", "Рука"), "H", true) { state.tool = Tool.HAND },
        QuickCommand(tr("Keyboard shortcuts", "Горячие клавиши"), "F1", true) { showShortcuts() },
    )
}

/** Ctrl+/ — search every command by name and run it with Enter, like Figma's quick actions. */
@Composable
internal fun QuickActionsDialog(state: EditorState, insertImage: () -> Unit, showShortcuts: () -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var cursor by remember { mutableIntStateOf(0) }
    val all = remember(state.selection) { quickCommands(state, insertImage, showShortcuts) }
    val list = remember(query, all) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) all.filter { it.enabled }
        else all.filter { it.enabled && (it.title.lowercase().contains(q) || q.split(' ').all { w -> it.title.lowercase().contains(w) }) }
            .sortedBy { if (it.title.lowercase().startsWith(q)) 0 else 1 }
    }
    if (cursor >= list.size) cursor = (list.size - 1).coerceAtLeast(0)
    val focus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(cursor) { if (list.isNotEmpty()) listState.animateScrollToItem((cursor - 3).coerceAtLeast(0)) }
    fun run(c: QuickCommand) { onDismiss(); c.run() }
    AnimatedDialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 6.dp, modifier = Modifier.width(520.dp)) {
            Column {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text(tr("Search actions…", "Найти действие…"), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (list.isEmpty()) {
                    Text(tr("Nothing found", "Ничего не найдено"), Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    val e = app.maket.ui.theme.isExpressive
                    val colors = MaterialTheme.colorScheme
                    // Material 3: full-width list rows (the highlighted one tinted); Expressive: pills that
                    // round into place, with the shortcut on a small key cap
                    LazyColumn(Modifier.heightIn(max = 380.dp).padding(horizontal = if (e) 8.dp else 0.dp, vertical = 8.dp), state = listState) {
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
                                Text(c.title, style = MaterialTheme.typography.bodyLarge, color = if (on) colors.onSecondaryContainer else colors.onSurface)
                                if (c.keys.isNotEmpty()) {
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
