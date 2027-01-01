// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AlignHorizontalCenter
import androidx.compose.material.icons.outlined.AlignHorizontalLeft
import androidx.compose.material.icons.automirrored.outlined.AlignHorizontalRight
import androidx.compose.material.icons.outlined.AlignVerticalBottom
import androidx.compose.material.icons.outlined.AlignVerticalCenter
import androidx.compose.material.icons.outlined.AlignVerticalTop
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.maket.model.BoolOp
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.ZOrder
import app.maket.model.bounds
import app.maket.ui.components.MenuGroup
import app.maket.ui.components.verticalScroll
import app.maket.ui.tr

/** Which side list is open, and the word shown for the icon under the pointer. */
private class MenuFly { var open by mutableStateOf<String?>(null); var hint by mutableStateOf<String?>(null) }
private val LocalFly = compositionLocalOf<MenuFly?> { null }

/**
 * The desktop right-click menu. Short on purpose: the most used actions are a row of icons, what fits this kind of layer
 * comes first, and everything else is one step away in lists that open to the side when the pointer rests on them.
 * Material 3: a flat list with thin dividers. Expressive: cards with rounded rows and a joined row of icon buttons.
 * [at] is where the click happened (screen space).
 */
@Composable
internal fun DesktopContextMenu(state: EditorState, at: Offset?, onDismiss: () -> Unit, onInsertImage: () -> Unit) {
    // While the menu fades out after an action it keeps showing what it was opened for
    val frozen = app.maket.ui.components.lingering(state.selectedNodes.takeIf { it.isNotEmpty() })
    val fly = remember { MenuFly() }
    fun act(a: () -> Unit): () -> Unit = { onDismiss(); a() }
    androidx.compose.runtime.CompositionLocalProvider(LocalFly provides fly) {
        Column(Modifier.width(248.dp)) {
            when {
                state.editingPathId != null -> PointsMenu(state, ::act)
                frozen == null -> CanvasMenu(state, at, ::act, onInsertImage)
                else -> LayerMenu(state, frozen, at, ::act)
            }
        }
    }
}

/** Plugins used lately, and the way to all of them. */
@Composable
private fun PluginsSide(state: EditorState, act: (() -> Unit) -> () -> Unit) {
    val desk = state.plugins
    val l = remember { app.maket.plugins.PluginStore.ensure(); app.maket.plugins.PluginStore.all.sortedByDescending { maxOf(it.used, it.added) }.take(8).ifEmpty { app.maket.plugins.PluginSamples.ready.map(app.maket.plugins.PluginSamples::of) } }
    Side(tr("Plugins", "Плагины"), "plugins") {
        if (app.maket.plugins.PluginStore.last != null) { Item(tr("The last one again", "Последний ещё раз"), "Ctrl+Alt+P", onClick = act { desk.again() }); Divider(always = true) }
        l.forEach { p ->
            val c = desk.commandsOf(p)
            // (one with several commands is opened in the list, where they are)
            Item(p.name, onClick = act { if (c.size > 1) desk.show() else desk.start(p, c.firstOrNull()) })
        }
        Divider(always = true)
        Item(tr("All plugins…", "Все плагины…"), "Ctrl+Alt+Shift+P", onClick = act { desk.show() })
    }
}

/** Points of a vector are being edited: what can be done with them (Figma's vector mode). */
@Composable
private fun PointsMenu(state: EditorState, act: (() -> Unit) -> () -> Unit) {
    val some = state.editingPoint != null || state.editingPoints.isNotEmpty()
    MenuGroup(first = true, last = false) {
        Item(tr("Corner point", "Угловая точка"), enabled = some, onClick = act { state.editingPoint?.let { state.setPointMode(it, 0) } })
        Item(tr("Smooth point", "Плавная точка"), enabled = some, onClick = act { state.editingPoint?.let { state.setPointMode(it, 1) } })
        Item(tr("Delete point", "Удалить точку"), "Delete", enabled = some, danger = true, onClick = act { state.deletePickedPoints() })
    }
    Divider()
    MenuGroup(first = false, last = true) {
        Item(tr("Undo", "Отменить"), "Ctrl+Z", onClick = act { state.undo() })
        Item(tr("Done", "Готово"), "Esc", onClick = act { state.finishPen() })
    }
}

/** Empty canvas. */
@Composable
private fun CanvasMenu(state: EditorState, at: Offset?, act: (() -> Unit) -> () -> Unit, onInsertImage: () -> Unit) {
    MenuGroup(first = true, last = false) {
        Item(tr("Paste here", "Вставить сюда"), "Ctrl+V", onClick = act { if (at != null) state.pasteAt(at) else state.paste() })
        Side(tr("Insert", "Добавить"), "insert") {
            Item(tr("Image…", "Картинку…"), "Ctrl+Shift+K", onClick = act { onInsertImage() })
            Item(tr("Video…", "Видео…"), onClick = act { state.pickVideo?.invoke(null) })
        }
    }
    Divider()
    MenuGroup(first = false, last = false) {
        Item(tr("Find and replace…", "Найти и заменить…"), "Ctrl+F", onClick = act { state.findOpen = true })
        Item(tr("Actions…", "Действия…"), onClick = act { state.stepsOpen = true })
        Item(tr("Select all", "Выделить всё"), "Ctrl+A", onClick = act { state.selectAll() })
        if (state.nodes.any { !it.visible }) Item(tr("Show hidden layers", "Показать скрытые"), onClick = act { state.showAllLayers() })
        if (state.nodes.any { it.locked }) Item(tr("Unlock all", "Открепить всё"), onClick = act { state.unlockAllLayers() })
        Side(tr("Zoom", "Масштаб"), "zoom") {
            Item(tr("Fit everything", "Показать всё"), "Shift+1", onClick = act { state.zoomToFit() })
            Item("100%", "Shift+0", onClick = act { state.zoomTo100() })
            Item(tr("Zoom in", "Приблизить"), "+", onClick = act { state.zoomByAnimated(1.5f) })
            Item(tr("Zoom out", "Отдалить"), "−", onClick = act { state.zoomByAnimated(1 / 1.5f) })
        }
    }
    Divider()
    MenuGroup(first = false, last = true) {
        PluginsSide(state, act)
        Item(if (state.prototypeMode) tr("Design", "Дизайн") else tr("Prototype", "Прототип"), if (state.prototypeMode) "Alt+8" else "Alt+9", onClick = act { state.setPrototypeMode(!state.prototypeMode) })
        Item(if (state.motion.on) tr("Close the timeline", "Закрыть таймлайн") else tr("Motion", "Моушен"), "Alt+0", onClick = act { state.motion.toggle() })
        Item(tr("Play", "Запустить"), "Ctrl+Alt+Enter", onClick = act { state.play() })
        Item(tr("Quick actions…", "Быстрые действия…"), "Ctrl+/", onClick = act { state.quickActionsOpen = true })
        Item(tr("Shortcuts", "Горячие клавиши"), "F1", onClick = act { state.shortcutsOpen = true })
    }
}

@Composable
private fun LayerMenu(state: EditorState, sel: List<Node>, at: Offset?, act: (() -> Unit) -> () -> Unit) {
    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    val single = sel.singleOrNull()
    val containers = sel.any { it.type == NodeType.GROUP || (it.type == NodeType.FRAME && state.nodes.any { c -> c.parentId == it.id }) }
    val texts = sel.any { it.type == NodeType.TEXT }

    // The five actions everybody needs, always in the same place
    MenuGroup(first = true, last = false) {
        IconRow {
            Tool(Icons.Outlined.ContentCopy, tr("Copy", "Копировать"), "Ctrl+C", act { state.copy() })
            Tool(Icons.Outlined.ContentCut, tr("Cut", "Вырезать"), "Ctrl+X", act { state.cut() })
            Tool(Icons.Outlined.ContentPaste, tr("Paste here", "Вставить сюда"), "Ctrl+V", act { if (at != null) state.pasteAt(at) else state.paste() })
            Tool(Icons.Outlined.LibraryAdd, tr("Duplicate", "Дублировать"), "Ctrl+D", act { state.duplicate() })
            Tool(Icons.Outlined.DeleteOutline, tr("Delete", "Удалить"), "Del", act { state.deleteSelection() }, danger = true)
        }
        if (sel.size >= 2) IconRow {
            Tool(Icons.Outlined.AlignHorizontalLeft, tr("Align left", "По левому краю"), "Alt+A", { state.align(AlignOp.LEFT) })
            Tool(Icons.Outlined.AlignHorizontalCenter, tr("Centre horizontally", "По центру"), "Alt+H", { state.align(AlignOp.HCENTER) })
            Tool(Icons.AutoMirrored.Outlined.AlignHorizontalRight, tr("Align right", "По правому краю"), "Alt+D", { state.align(AlignOp.RIGHT) })
            Tool(Icons.Outlined.AlignVerticalTop, tr("Align top", "По верху"), "Alt+W", { state.align(AlignOp.TOP) })
            Tool(Icons.Outlined.AlignVerticalCenter, tr("Centre vertically", "По середине"), "Alt+V", { state.align(AlignOp.VCENTER) })
            Tool(Icons.Outlined.AlignVerticalBottom, tr("Align bottom", "По низу"), "Alt+S", { state.align(AlignOp.BOTTOM) })
        }
        Hint(sel)
    }

    // What fits this very layer
    val points = single != null && single.libKey == null && single.type in setOf(NodeType.PATH, NodeType.LINE, NodeType.RECT, NodeType.ELLIPSE, NodeType.POLYGON, NodeType.STAR)
    if (single?.video != null || single?.mainId != null || single?.type == NodeType.TEXT || single?.type == NodeType.IMAGE || points || containers) {
        Divider()
        MenuGroup(first = false, last = false) {
            if (single?.video != null) {
                Item(if (state.videos?.isPlaying(single.id) == true) tr("Pause video", "Остановить видео") else tr("Play video here", "Включить видео здесь"), onClick = act { state.previewVideo(single.id) })
                Item(tr("Replace video…", "Заменить видео…"), onClick = act { state.pickVideo?.invoke(single.id) })
            } else if (single?.type == NodeType.IMAGE) Item(tr("Replace image…", "Заменить картинку…"), onClick = act { state.imageReplaceTarget = single.id; state.pickImage?.invoke() })
            if (single?.mainId != null) {
                Item(tr("Go to main component", "К главному компоненту"), onClick = act { state.goToMain(single.id) })
                Item(tr("Detach instance", "Открепить экземпляр"), onClick = act { state.detachInstance(single.id) })
                Item(tr("Reset changes", "Сбросить правки"), onClick = act { state.resetInstance(single.id) })
            }
            if (single?.type == NodeType.TEXT) Item(tr("Edit text", "Изменить текст"), "Enter", onClick = act { state.startTextEditing(single.id) })
            if (points) Item(tr("Edit points", "Изменить точки"), "Enter", onClick = act { state.startPointEditing(single!!.id) })
            if (containers) Item(tr("Ungroup", "Разгруппировать"), "Ctrl+Shift+G", onClick = act { state.ungroup() })
        }
    }

    Divider()
    MenuGroup(first = false, last = false) {
        if (sel.all { it.layout != null }) Item(tr("Remove auto layout", "Убрать автолэйаут"), onClick = act { state.setAutoLayout(false) })
        else Item(tr("Auto layout", "Автолэйаут"), "Shift+A", onClick = act { state.addAutoLayout() })
        Item(tr("Create component", "Создать компонент"), "Ctrl+Alt+K", onClick = act { state.createComponent() })
        if (single != null) {
            if (single.liveOf.isNullOrEmpty()) Item(tr("Live copy", "Живая копия"), onClick = act { state.addLiveCopy() })
            else Item(tr("Go to the original", "Перейти к оригиналу"), onClick = act { state.showLiveSource(single) })
        }
        if (remember { state.canRepeat() }) Item(tr("Repeat last action", "Повторить действие"), "F4", onClick = act { state.repeatLast() })
        Side(tr("Combine", "Объединить"), "join") {
            Item(tr("Group", "Сгруппировать"), "Ctrl+G", onClick = act { state.group() })
            Item(tr("Put in a frame", "Обернуть во фрейм"), "Ctrl+Alt+G", onClick = act { state.wrapInFrame() })
            Item(tr("Make scrollable", "Сделать прокручиваемым"), onClick = act { state.makeScrollable() })
            Item(tr("Use as mask", "Сделать маской"), "Ctrl+Alt+M", onClick = act { state.useAsMask() })
            Item(tr("Flatten", "В один вектор"), "Ctrl+E", onClick = act { state.flatten() })
            if (sel.size >= 2) {
                Divider(always = true)
                Item(tr("Union", "Сложить"), onClick = act { state.booleanOp(BoolOp.UNION) })
                Item(tr("Subtract", "Вычесть"), onClick = act { state.booleanOp(BoolOp.SUBTRACT) })
                Item(tr("Intersect", "Пересечь"), onClick = act { state.booleanOp(BoolOp.INTERSECT) })
                Item(tr("Exclude", "Исключить"), onClick = act { state.booleanOp(BoolOp.EXCLUDE) })
            }
        }
        Side(tr("Order", "Порядок"), "order") {
            Item(tr("To front", "На передний план"), "Ctrl+Shift+]", onClick = act { state.reorder(ZOrder.FRONT) })
            Item(tr("Forward", "Выше"), "Ctrl+]", onClick = act { state.reorder(ZOrder.FORWARD) })
            Item(tr("Backward", "Ниже"), "Ctrl+[", onClick = act { state.reorder(ZOrder.BACKWARD) })
            Item(tr("To back", "На задний план"), "Ctrl+Shift+[", onClick = act { state.reorder(ZOrder.BACK) })
        }
        Side(tr("Transform", "Изменить"), "change") {
            Item(tr("Flip horizontally", "Отразить по ширине"), "Shift+H", onClick = act { state.flip(true) })
            Item(tr("Flip vertically", "Отразить по высоте"), "Shift+V", onClick = act { state.flip(false) })
            Item(tr("Swap fill and stroke", "Заливка ⇄ обводка"), "Shift+X", onClick = act { state.swapFillAndStroke() })
            if (sel.any { n -> n.strokes.any { it.visible && it.width > 0f } }) Item(tr("Outline stroke", "Обводку в контур"), "Ctrl+Shift+O", onClick = act { state.outlineStroke() })
            if (texts) Item(tr("Text to vector", "Текст в вектор"), onClick = act { state.textToVector() })
            if (single != null && single.type == NodeType.PATH && single.segs.isNotEmpty() && single.segs.contours().size > 1) Item(tr("Split contours", "Разделить контуры"), onClick = act { state.splitContours() })
            if (single != null && state.canTakeImageFill(single)) Item(tr("Fill with photo…", "Заливка фото…"), onClick = act { state.requestImageFill(single.id) })
            if (sel.all { it.parentId != null }) Item(if (sel.all { it.fixedSize }) tr("Size follows the group", "Размер следует за группой") else tr("Fixed size in group", "Фикс. размер в группе"), onClick = act { state.toggleFixedSize() })
        }
        Side(tr("Copy / paste as", "Копировать как"), "copy") {
            Item(tr("Copy style", "Копировать стиль"), "Ctrl+Alt+C", onClick = act { state.copyStyle() })
            Item(tr("Paste style", "Вставить стиль"), "Ctrl+Alt+V", enabled = state.styleSource != null, onClick = act { state.pasteStyle() })
            Item(tr("Paste to replace", "Вставить с заменой"), "Ctrl+Shift+R", onClick = act { state.pasteReplace() })
            Item(tr("Paste in place", "Вставить на то же место"), "Ctrl+Shift+V", onClick = act { state.pasteInPlace() })
            Divider(always = true)
            fun put(text: String?, said: String) { if (text != null) { clip.setText(androidx.compose.ui.text.AnnotatedString(text)); state.toast(said) } }
            Item("SVG", onClick = act { put(renderSvg(sel, state.document, state.nodes)?.decodeToString(), tr("SVG copied", "SVG скопирован")) })
            if (single != null) {
                Item("CSS", onClick = act { put(single.cssSnippet(), tr("CSS copied", "CSS скопирован")) })
                Item("Jetpack Compose", onClick = act { put(state.composeFor(single.id), tr("Compose code copied", "Код Compose скопирован")) })
                Item("Android XML", onClick = act { put(state.xmlLayoutFor(single.id), tr("XML layout copied", "XML-разметка скопирована")) })
            }
        }
        // Every layer under the cursor, top first — Figma's "Select layer"
        val under = remember(at, state.nodes) {
            val w = at?.let { state.toWorld(it) }
            if (w == null) emptyList() else state.nodes.filter { it.visible && it.bounds().contains(w) }.reversed().take(12)
        }
        Side(tr("Select", "Выделить"), "pick") {
            Item(tr("Similar layers", "Похожие слои"), onClick = act { state.selectMatching() })
            if (sel.any { it.parentId != null }) Item(tr("Parent", "Родителя"), "Shift+Enter", onClick = act { state.selectParent() })
            if (containers) Item(tr("What is inside", "Что внутри"), "Enter", onClick = act { state.selectChildren() })
            Item(tr("Zoom to it", "Показать крупно"), "Shift+2", onClick = act { state.zoomToSelection() })
            if (under.size > 1) {
                Divider(always = true)
                under.forEach { n -> Item(n.name, picked = n.id in state.selection, onClick = act { state.selection = setOf(n.id) }) }
            }
        }
        if (state.document.pages.size > 1) Side(tr("Move to page", "На другую страницу"), "page") {
            state.document.pages.forEach { p -> if (p.id != state.pageId) Item(p.name, onClick = act { state.moveToPage(p.id) }) }
        }
    }

    Divider()
    MenuGroup(first = false, last = true) {
        PluginsSide(state, act)
        Item(if (single != null) tr("Rename", "Переименовать") else tr("Rename all…", "Переименовать все…"), "Ctrl+R",
            onClick = act { if (single != null) state.renamingId = single.id else state.renamingMany = true })
        Item(if (sel.all { !it.visible }) tr("Show", "Показать") else tr("Hide", "Скрыть"), "Ctrl+Shift+H", onClick = act { state.toggleVisible() })
        Item(if (sel.all { it.locked }) tr("Unlock", "Открепить") else tr("Lock", "Закрепить"), "Ctrl+Shift+L", onClick = act { state.toggleLocked() })
        Item(tr("Export…", "Экспорт…"), "Ctrl+Shift+E", onClick = act { state.openDock(Section.EXPORT) })
    }
}

// ---------------------------------------------------------------- parts, in both looks

private val rowHeight: androidx.compose.ui.unit.Dp @Composable get() = if (app.maket.ui.theme.isExpressive) 34.dp else 32.dp

/** Rests on a row: opens its side list, or closes the one that is open. */
@Composable
private fun Rest(hovered: Boolean, key: String?) {
    val fly = LocalFly.current ?: return
    LaunchedEffect(hovered) {
        if (!hovered || fly.open == key) return@LaunchedEffect
        kotlinx.coroutines.delay(if (fly.open == null) 90 else 190)
        fly.open = key
    }
}

@Composable
private fun RowBase(enabled: Boolean, on: Boolean, source: MutableInteractionSource, onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val e = app.maket.ui.theme.isExpressive
    val mark = if (e) colors.secondaryContainer else colors.onSurface.copy(alpha = 0.08f)
    val lit by androidx.compose.animation.animateColorAsState(if (on) mark else mark.copy(alpha = 0f), app.maket.ui.Motion.fastEffects(), label = "row")
    Row(
        Modifier.fillMaxWidth()
            .then(if (e) Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(12.dp)) else Modifier)
            .background(lit)
            .clickable(source, androidx.compose.foundation.LocalIndication.current, enabled = enabled, onClick = onClick)
            .height(rowHeight).padding(horizontal = if (e) 10.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

@Composable
private fun Item(label: String, keys: String = "", enabled: Boolean = true, danger: Boolean = false, picked: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Rest(hovered, null)
    RowBase(enabled, picked, source, onClick) {
        Text(
            label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = when { !enabled -> colors.onSurface.copy(alpha = 0.38f); danger -> colors.error; else -> colors.onSurface },
            modifier = Modifier.weight(1f),
        )
        if (keys.isNotEmpty()) {
            Spacer(Modifier.width(12.dp))
            Text(keys, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant.copy(alpha = if (enabled) 0.8f else 0.38f), maxLines = 1)
        }
    }
}

/** A row whose list opens beside it, on hover or click. */
@Composable
private fun Side(label: String, key: String, content: @Composable ColumnScope.() -> Unit) {
    val fly = LocalFly.current ?: return
    val colors = MaterialTheme.colorScheme
    val e = app.maket.ui.theme.isExpressive
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Rest(hovered, key)
    val on = fly.open == key
    Box {
        RowBase(true, on, source, { fly.open = if (on) null else key }) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = if (on && e) colors.onSecondaryContainer else colors.onSurface, modifier = Modifier.weight(1f), maxLines = 1)
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
        }
        if (on) {
            val margin = with(LocalDensity.current) { 8.dp.roundToPx() }
            val lift = with(LocalDensity.current) { 8.dp.roundToPx() }
            val place = remember(margin) {
                object : PopupPositionProvider {
                    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                        val right = anchorBounds.right - margin / 4
                        val x = if (right + popupContentSize.width <= windowSize.width - margin) right else (anchorBounds.left - popupContentSize.width + margin / 4).coerceAtLeast(margin)
                        val y = (anchorBounds.top - lift).coerceAtMost(windowSize.height - popupContentSize.height - margin).coerceAtLeast(margin)
                        return IntOffset(x, y)
                    }
                }
            }
            Popup(place, properties = PopupProperties(focusable = false)) {
                val grow = remember { Animatable(0f) }
                LaunchedEffect(Unit) { grow.animateTo(1f, tween(130, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) }
                Surface(
                    shape = if (e) RoundedCornerShape(16.dp) else MaterialTheme.shapes.extraSmall,
                    color = if (e) colors.surfaceContainerLow else colors.surfaceContainer, contentColor = colors.onSurface, shadowElevation = 4.dp,
                    modifier = Modifier.padding(4.dp).graphicsLayer { alpha = grow.value; val k = 0.96f + 0.04f * grow.value; scaleX = k; scaleY = k; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f) },
                ) {
                    // (rows in here have no say in which list is open)
                    androidx.compose.runtime.CompositionLocalProvider(LocalFly provides null) {
                        Column(Modifier.width(248.dp).verticalScroll(rememberScrollState()).padding(vertical = 4.dp), content = content)
                    }
                }
            }
        }
    }
}

@Composable
private fun IconRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val e = app.maket.ui.theme.isExpressive
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (e) 6.dp else 8.dp, vertical = if (e) 2.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(if (e) 3.dp else 0.dp), content = content,
    )
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Tool(icon: ImageVector, label: String, keys: String, onClick: () -> Unit, danger: Boolean = false) {
    val fly = LocalFly.current
    val colors = MaterialTheme.colorScheme
    val e = app.maket.ui.theme.isExpressive
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Rest(hovered, null)
    val says = "$label · $keys"
    val corner by androidx.compose.animation.core.animateDpAsState(if (hovered) 18.dp else 10.dp, app.maket.ui.Motion.fastSpatial(), label = "corner")
    LaunchedEffect(hovered) { if (hovered) fly?.hint = says else if (fly?.hint == says) { kotlinx.coroutines.delay(60); if (fly.hint == says) fly.hint = null } }
    Box(
        Modifier.weight(1f).height(36.dp).clip(if (e) RoundedCornerShape(corner) else RoundedCornerShape(50))
            .background(if (!e) Color.Transparent else if (danger) colors.errorContainer.copy(alpha = 0.6f) else colors.surfaceContainerHighest)
            .clickable(source, androidx.compose.foundation.LocalIndication.current, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(20.dp), tint = if (danger) colors.error else colors.onSurfaceVariant) }
}

/** Under the icons: what the one under the pointer does; at rest, what is picked. */
@Composable
private fun Hint(sel: List<Node>) {
    val fly = LocalFly.current
    val rest = sel.singleOrNull()?.name ?: tr("Layers: ${sel.size}", "Слоёв: ${sel.size}")
    Text(
        fly?.hint ?: rest, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 3.dp, bottom = 3.dp),
    )
}

/** Between groups Expressive leaves a gap between its cards instead; [always] draws it anyway (inside one card). */
@Composable
private fun Divider(always: Boolean = false) {
    if (app.maket.ui.theme.isExpressive && !always) return
    HorizontalDivider(Modifier.padding(horizontal = if (always) 12.dp else 0.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
}
