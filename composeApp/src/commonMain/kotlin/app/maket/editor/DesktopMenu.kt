// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import app.maket.ui.components.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.maket.model.BoolOp
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.ZOrder
import app.maket.model.bounds
import app.maket.ui.tr

/**
 * The desktop right-click menu, laid out like Figma's: plain rows with their shortcuts, grouped by dividers,
 * and fold-out sections for the longer lists. [at] is where the click happened (screen space).
 */
@Composable
internal fun DesktopContextMenu(state: EditorState, at: Offset?, maxHeight: Dp, onDismiss: () -> Unit, onInsertImage: () -> Unit) {
    // While the menu fades out after an action it keeps showing what it was opened for
    val frozen = app.maket.ui.components.lingering(state.selectedNodes.takeIf { it.isNotEmpty() })
    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    var open by remember { mutableStateOf<String?>(null) }
    fun act(a: () -> Unit): () -> Unit = { onDismiss(); a() }
    Column(
        Modifier.width(280.dp).heightIn(max = maxHeight).verticalScroll(rememberScrollState()),
    ) {
        // Points of a vector are being edited: what can be done with them (Figma's vector mode)
        if (state.editingPathId != null) {
            val some = state.editingPoint != null || state.editingPoints.isNotEmpty()
            Item(tr("Corner point", "Угловая точка"), enabled = some, onClick = act { state.editingPoint?.let { state.setPointMode(it, 0) } })
            Item(tr("Smooth point", "Плавная точка"), enabled = some, onClick = act { state.editingPoint?.let { state.setPointMode(it, 1) } })
            Item(tr("Delete point", "Удалить точку"), "Delete", enabled = some, danger = true, onClick = act { state.deletePickedPoints() })
            Divider()
            Item(tr("Undo", "Отменить"), "Ctrl+Z", onClick = act { state.undo() })
            Item(tr("Done", "Готово"), "Esc", onClick = act { state.finishPen() })
            return@Column
        }
        if (frozen == null) {
            Item(tr("Paste here", "Вставить сюда"), "Ctrl+V", onClick = act { if (at != null) state.pasteAt(at) else state.paste() })
            Item(tr("Place image…", "Вставить картинку…"), "Ctrl+Shift+K", onClick = act { onInsertImage() })
            Item(tr("Place video…", "Вставить видео…"), onClick = act { state.pickVideo?.invoke(null) })
            Divider()
            Item(tr("Select all", "Выделить всё"), "Ctrl+A", onClick = act { state.selectAll() })
            if (state.nodes.any { !it.visible }) Item(tr("Show all hidden layers", "Показать скрытые слои"), onClick = act { state.showAllLayers() })
            if (state.nodes.any { it.locked }) Item(tr("Unlock all", "Разблокировать всё"), onClick = act { state.unlockAllLayers() })
            Divider()
            Item(if (state.prototypeMode) tr("Design", "Дизайн") else tr("Prototype", "Прототип"), if (state.prototypeMode) "Alt+8" else "Alt+9", onClick = act { state.setPrototypeMode(!state.prototypeMode) })
            Item(tr("Play", "Запустить"), "Ctrl+Alt+Enter", onClick = act { state.play() })
            Divider()
            Item(tr("Zoom to fit", "Показать всё"), "Shift+1", onClick = act { state.zoomToFit() })
            Item(tr("Zoom to 100%", "Масштаб 100%"), "Shift+0", onClick = act { state.zoomTo100() })
            Divider()
            Item(tr("Quick actions…", "Быстрые действия…"), "Ctrl+/", onClick = act { state.quickActionsOpen = true })
            Item(tr("Keyboard shortcuts", "Горячие клавиши"), "F1", onClick = act { state.shortcutsOpen = true })
            return@Column
        }
        val sel: List<Node> = frozen
        val single = sel.singleOrNull()
        val hidden = sel.all { !it.visible }
        val locked = sel.all { it.locked }
        val containers = sel.any { it.type == NodeType.GROUP || (it.type == NodeType.FRAME && state.nodes.any { c -> c.parentId == it.id }) }

        if (single?.video != null) {
            Item(if (state.videos?.isPlaying(single.id) == true) tr("Pause video", "Остановить видео") else tr("Play video here", "Включить видео на холсте"), onClick = act { state.previewVideo(single.id) })
            Item(tr("Replace video…", "Заменить видео…"), onClick = act { state.pickVideo?.invoke(single.id) })
            Divider()
        }
        // A layer made from a component: the way to it and back
        if (single?.mainId != null) {
            Item(tr("Go to main component", "К главному компоненту"), onClick = act { state.goToMain(single.id) })
            Item(tr("Detach instance", "Открепить экземпляр"), onClick = act { state.detachInstance(single.id) })
            Item(tr("Reset all changes", "Сбросить все правки"), onClick = act { state.resetInstance(single.id) })
            Divider()
        }
        Item(tr("Copy", "Копировать"), "Ctrl+C", onClick = act { state.copy() })
        Item(tr("Cut", "Вырезать"), "Ctrl+X", onClick = act { state.cut() })
        Item(tr("Paste here", "Вставить сюда"), "Ctrl+V", onClick = act { if (at != null) state.pasteAt(at) else state.paste() })
        Item(tr("Paste to replace", "Вставить с заменой"), "Ctrl+Shift+R", onClick = act { state.pasteReplace() })
        Item(tr("Duplicate", "Дублировать"), "Ctrl+D", onClick = act { state.duplicate() })
        Sub(tr("Copy / paste as", "Копировать / вставить как"), "copy", open) { open = if (open == it) null else it }
        Fold(open == "copy") {
            Item(tr("Copy as SVG", "Копировать как SVG"), indent = true, onClick = act {
                val svg = renderSvg(sel, state.document, state.nodes)?.decodeToString()
                if (svg != null) { clip.setText(androidx.compose.ui.text.AnnotatedString(svg)); state.toast(tr("SVG copied", "SVG скопирован")) }
            })
            if (single != null) Item(tr("Copy as CSS", "Копировать как CSS"), indent = true, onClick = act {
                clip.setText(androidx.compose.ui.text.AnnotatedString(single.cssSnippet()))
                state.toast(tr("CSS copied", "CSS скопирован"))
            })
            if (single != null) Item(tr("Copy as Jetpack Compose", "Копировать как Jetpack Compose"), indent = true, onClick = act {
                clip.setText(androidx.compose.ui.text.AnnotatedString(state.composeFor(single.id)))
                state.toast(tr("Compose code copied", "Код Compose скопирован"))
            })
            if (single != null) Item(tr("Copy as Android XML", "Копировать как Android XML"), indent = true, onClick = act {
                clip.setText(androidx.compose.ui.text.AnnotatedString(state.xmlLayoutFor(single.id)))
                state.toast(tr("XML layout copied", "XML-разметка скопирована"))
            })
            Item(tr("Copy properties", "Копировать свойства"), "Ctrl+Alt+C", indent = true, onClick = act { state.copyStyle() })
            Item(tr("Paste properties", "Вставить свойства"), "Ctrl+Alt+V", indent = true, enabled = state.styleSource != null, onClick = act { state.pasteStyle() })
            Item(tr("Paste in place", "Вставить на то же место"), "Ctrl+Shift+V", indent = true, onClick = act { state.pasteInPlace() })
        }
        // Every layer under the cursor, top first — Figma's "Select layer"
        val under = remember(at, state.nodes) {
            val w = at?.let { state.toWorld(it) }
            if (w == null) emptyList() else state.nodes.filter { it.visible && it.bounds().contains(w) }.reversed().take(12)
        }
        if (under.size > 1) {
            Sub(tr("Select layer", "Выбрать слой"), "layer", open) { open = if (open == it) null else it }
            Fold(open == "layer") {
                under.forEach { n -> Item(n.name, indent = true, onClick = act { state.selection = setOf(n.id) }) }
            }
        }
        val pages = state.document.pages
        if (pages.size > 1) {
            Sub(tr("Move to page", "Перенести на страницу"), "page", open) { open = if (open == it) null else it }
            Fold(open == "page") {
                pages.forEach { p -> if (p.id != state.pageId) Item(p.name, indent = true, onClick = act { state.moveToPage(p.id) }) }
            }
        }
        Divider()
        Item(tr("Bring to front", "На передний план"), "Ctrl+Shift+]", onClick = act { state.reorder(ZOrder.FRONT) })
        Item(tr("Bring forward", "Выше"), "Ctrl+]", onClick = act { state.reorder(ZOrder.FORWARD) })
        Item(tr("Send backward", "Ниже"), "Ctrl+[", onClick = act { state.reorder(ZOrder.BACKWARD) })
        Item(tr("Send to back", "На задний план"), "Ctrl+Shift+[", onClick = act { state.reorder(ZOrder.BACK) })
        Divider()
        Item(tr("Group selection", "Сгруппировать"), "Ctrl+G", onClick = act { state.group() })
        Item(tr("Frame selection", "Обернуть во фрейм"), "Ctrl+Alt+G", onClick = act { state.wrapInFrame() })
        if (containers) Item(tr("Ungroup", "Разгруппировать"), "Ctrl+Shift+G", onClick = act { state.ungroup() })
        Item(tr("Flatten", "Сделать вектором"), "Ctrl+E", onClick = act { state.flatten() })
        if (sel.any { n -> n.strokes.any { it.visible && it.width > 0f } }) Item(tr("Outline stroke", "Обводку в контур"), "Ctrl+Shift+O", onClick = act { state.outlineStroke() })
        Item(tr("Use as mask", "Использовать как маску"), "Ctrl+Alt+M", onClick = act { state.useAsMask() })
        if (sel.size >= 2) {
            Sub(tr("Boolean groups", "Булевы операции"), "bool", open) { open = if (open == it) null else it }
            Fold(open == "bool") {
                Item(tr("Union", "Объединение"), indent = true, onClick = act { state.booleanOp(BoolOp.UNION) })
                Item(tr("Subtract", "Вычитание"), indent = true, onClick = act { state.booleanOp(BoolOp.SUBTRACT) })
                Item(tr("Intersect", "Пересечение"), indent = true, onClick = act { state.booleanOp(BoolOp.INTERSECT) })
                Item(tr("Exclude", "Исключение"), indent = true, onClick = act { state.booleanOp(BoolOp.EXCLUDE) })
            }
        }
        Divider()
        if (sel.all { it.layout != null }) Item(tr("Remove auto layout", "Убрать автолэйаут"), onClick = act { state.setAutoLayout(false) })
        else Item(tr("Add auto layout", "Добавить автолэйаут"), "Shift+A", onClick = act { state.addAutoLayout() })
        Item(tr("Create component", "Создать компонент"), "Ctrl+Alt+K", onClick = act { state.createComponent() })
        Divider()
        Item(if (single != null) tr("Rename", "Переименовать") else tr("Rename all…", "Переименовать все…"), "Ctrl+R",
            onClick = act { if (single != null) state.renamingId = single.id else state.renamingMany = true })
        Item(if (hidden) tr("Show", "Показать") else tr("Hide", "Скрыть"), "Ctrl+Shift+H", onClick = act { state.toggleVisible() })
        Item(if (locked) tr("Unlock", "Открепить") else tr("Lock", "Закрепить"), "Ctrl+Shift+L", onClick = act { state.toggleLocked() })
        Divider()
        Item(tr("Flip horizontal", "Отразить по горизонтали"), "Shift+H", onClick = act { state.flip(true) })
        Item(tr("Flip vertical", "Отразить по вертикали"), "Shift+V", onClick = act { state.flip(false) })
        Divider()
        Item(tr("Select matching layers", "Выделить похожие"), onClick = act { state.selectMatching() })
        Sub(tr("More", "Ещё"), "more", open) { open = if (open == it) null else it }
        Fold(open == "more") {
            if (single != null && single.libKey == null && single.type in setOf(NodeType.PATH, NodeType.LINE, NodeType.RECT, NodeType.ELLIPSE, NodeType.POLYGON, NodeType.STAR)) {
                Item(tr("Edit points", "Редактировать точки"), "Enter", indent = true, onClick = act { state.startPointEditing(single.id) })
            }
            if (single != null && single.type == NodeType.PATH && single.segs.isNotEmpty() && single.segs.contours().size > 1) {
                Item(tr("Split contours", "Разделить контуры"), indent = true, onClick = act { state.splitContours() })
            }
            if (sel.any { it.type == NodeType.TEXT }) Item(tr("Text to vector", "Текст в вектор"), indent = true, onClick = act { state.textToVector() })
            Item(tr("Swap fill and stroke", "Заливка вместо обводки"), "Shift+X", indent = true, onClick = act { state.swapFillAndStroke() })
            if (single != null && state.canTakeImageFill(single)) Item(tr("Fill with photo…", "Заливка фото…"), indent = true, onClick = act { state.requestImageFill(single.id) })
            if (sel.all { it.parentId != null }) Item(if (sel.all { it.fixedSize }) tr("Let size follow the group", "Размер следует за группой") else tr("Fixed size in group", "Фикс. размер в группе"), indent = true, onClick = act { state.toggleFixedSize() })
            Item(tr("Zoom to selection", "Показать выделенное"), "Shift+2", indent = true, onClick = act { state.zoomToSelection() })
        }
        Divider()
        Item(tr("Export…", "Экспорт…"), "Ctrl+Shift+E", onClick = act { state.openDock(Section.EXPORT) })
        Item(tr("Delete", "Удалить"), "Delete", danger = true, onClick = act { state.deleteSelection() })
    }
}

@Composable
private fun Item(label: String, keys: String = "", indent: Boolean = false, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 6.dp).clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(start = if (indent) 26.dp else 12.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = when { !enabled -> colors.onSurface.copy(alpha = 0.38f); danger -> colors.error; else -> colors.onSurface },
            modifier = Modifier.weight(1f),
        )
        if (keys.isNotEmpty()) {
            Spacer(Modifier.width(12.dp))
            Text(keys, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f), maxLines = 1)
        }
    }
}

@Composable
private fun Sub(label: String, key: String, open: String?, onToggle: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val on = open == key
    Row(
        Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 6.dp).clip(RoundedCornerShape(10.dp))
            .background(if (on) colors.secondaryContainer else Color.Transparent)
            .clickable { onToggle(key) }
            .padding(start = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = if (on) colors.onSecondaryContainer else colors.onSurface, modifier = Modifier.weight(1f), maxLines = 1)
        Icon(if (on) Icons.Outlined.ExpandMore else Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
    }
}

@Composable
private fun Fold(visible: Boolean, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(visible, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Column(content = content)
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
}
