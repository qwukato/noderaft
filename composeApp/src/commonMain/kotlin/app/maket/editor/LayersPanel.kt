// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import kotlinx.coroutines.flow.first
import app.maket.ui.components.onRightClick
import androidx.compose.ui.input.pointer.isSecondaryPressed

import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import app.maket.ui.components.fadingEdges
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Search
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.FlipToFront
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ChangeHistory
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import app.maket.ui.components.DropdownMenu
import app.maket.ui.components.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.drawWithContent
import app.maket.model.LayoutDirection
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.topLevelOf
import app.maket.model.ancestors
import app.maket.platform.isDesktopPlatform
import app.maket.ui.components.ConfirmDialog
import app.maket.ui.components.HintText
import app.maket.ui.components.RenameDialog
import app.maket.ui.components.SectionHeader
import app.maket.ui.components.TipIconButton
import app.maket.ui.icons.MaketIcons
import app.maket.ui.tr
import kotlin.math.roundToInt

fun Node.icon(): ImageVector = if (isMask) MaketIcons.Mask else if (isComponent || isComponentSet || mainId != null) MaketIcons.Components else when (type) {
    NodeType.FRAME -> if (layout != null && layout.direction != LayoutDirection.NONE) MaketIcons.AutoLayout else MaketIcons.Frame
    NodeType.GROUP -> MaketIcons.Group
    NodeType.RECT -> MaketIcons.Rectangle
    NodeType.ELLIPSE -> MaketIcons.Ellipse
    NodeType.POLYGON -> MaketIcons.Polygon
    NodeType.STAR -> MaketIcons.Star
    NodeType.LINE -> if (arrowEnd) MaketIcons.Arrow else MaketIcons.Line
    NodeType.TEXT -> MaketIcons.Text
    NodeType.PATH -> MaketIcons.Vector
    NodeType.IMAGE -> MaketIcons.Image
}

private data class LayerRow(val node: Node, val depth: Int, val hasChildren: Boolean)

@Composable
fun LayersPanel(state: EditorState, modifier: Modifier = Modifier, onItemChosen: () -> Unit = {}) {
    // Which layers are open lives with the editor, so closing and reopening the panel keeps it
    val expanded = state.layersOpen
    var renaming by remember { mutableStateOf<Node?>(null) }
    var pageMenu by remember { mutableStateOf<String?>(null) }
    var renamingPage by remember { mutableStateOf<String?>(null) }
    var deletingPage by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }

    // Reveal the selection inside collapsed containers
    LaunchedEffect(state.selection) {
        val map = state.nodeMap
        state.selection.forEach { id -> map[id]?.let { n -> map.ancestors(n).forEach { expanded[it.id] = true } } }
    }

    val rows: List<LayerRow> = run {
        val tree = state.tree
        val out = mutableListOf<LayerRow>()
        fun walk(parent: String?, depth: Int) {
            tree[parent].orEmpty().asReversed().forEach { n ->
                val kids = tree[n.id].orEmpty().isNotEmpty()
                out += LayerRow(n, depth, kids)
                val open = expanded[n.id] ?: (depth == 0 && n.type == NodeType.FRAME)
                if (kids && open) walk(n.id, depth + 1)
            }
        }
        val q = query.trim()
        if (q.isEmpty()) walk(null, 0)
        else {
            // Search: every matching layer, flat, in z-order
            fun find(parent: String?) {
                tree[parent].orEmpty().asReversed().forEach { n ->
                    if (n.name.contains(q, ignoreCase = true)) out += LayerRow(n, 0, false)
                    find(n.id)
                }
            }
            find(null)
        }
        out
    }

    val colors = MaterialTheme.colorScheme
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Layers", "Слои"), style = if (app.maket.ui.theme.isExpressive) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            // Figma-like multi-select: a mode where every tap adds or removes a layer.
            // While it's on, Undo joins "Done" as one connected pair.
            val on = state.multiSelect
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.animation.AnimatedVisibility(
                    on,
                    enter = androidx.compose.animation.expandHorizontally(expandFrom = Alignment.End) + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.shrinkHorizontally(shrinkTowards = Alignment.End) + androidx.compose.animation.fadeOut(),
                ) {
                    val ex = app.maket.ui.theme.isExpressive
                    Box(
                        // Expressive: the left half of a connected pair; Material 3: a standard icon button
                        Modifier.height(if (ex) 36.dp else 40.dp).width(if (ex) 44.dp else 40.dp)
                            .clip(if (ex) RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp, topEnd = 6.dp, bottomEnd = 6.dp) else CircleShape)
                            .background(if (ex) colors.surfaceContainerHighest else Color.Transparent)
                            .clickable(enabled = state.canUndo) { app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK); state.undo() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.Undo, tr("Undo", "Отменить"), Modifier.size(18.dp),
                            tint = if (state.canUndo) colors.onSurface else colors.onSurface.copy(alpha = 0.38f),
                        )
                    }
                }
                val e = app.maket.ui.theme.isExpressive
                val bg by androidx.compose.animation.animateColorAsState(if (on) (if (e) colors.primary else colors.secondaryContainer) else if (e) colors.surfaceContainerHighest else Color.Transparent, label = "msel")
                val startR by androidx.compose.animation.core.animateDpAsState(if (on) 6.dp else 18.dp, label = "mselr")
                Row(
                    Modifier.height(if (e) 36.dp else 32.dp)
                        // Material 3: a filter chip with a leading icon
                        .clip(if (e) RoundedCornerShape(topStart = startR, bottomStart = startR, topEnd = 18.dp, bottomEnd = 18.dp) else RoundedCornerShape(8.dp)).background(bg)
                        .then(if (!e && !on) Modifier.border(1.dp, colors.outlineVariant, RoundedCornerShape(8.dp)) else Modifier)
                        .clickable { app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK); state.multiSelect = !on }
                        .padding(start = 10.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val onFg = if (e) colors.onPrimary else colors.onSecondaryContainer
                    Icon(if (on) Icons.Outlined.Check else MaketIcons.MultiSelect, null, Modifier.size(18.dp), tint = if (on) onFg else colors.onSurfaceVariant)
                    Spacer(Modifier.width(if (e) 6.dp else 8.dp))
                    Text(
                        if (on) tr("Done", "Готово") else tr("Select", "Выбрать"),
                        style = MaterialTheme.typography.labelLarge, color = if (on) onFg else colors.onSurface,
                    )
                }
            }
        }
        // Pages: one row of chips, long-press a chip for its actions
        app.maket.ui.components.LazyRow(
            modifier = Modifier.fadingEdges(horizontal = true, start = 12.dp, end = 24.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(state.document.pages.size, key = { state.document.pages[it].id }) { i ->
                val p = state.document.pages[i]
                val selected = p.id == state.pageId
                val e = app.maket.ui.theme.isExpressive
                val bg by androidx.compose.animation.animateColorAsState(if (selected) colors.secondaryContainer else if (e) colors.surfaceContainerHighest else Color.Transparent, label = "pg")
                Box(Modifier.animateItem()) {
                    // Material 3: a filter chip (32 dp, 8 dp corners, outlined until chosen)
                    Row(
                        Modifier.height(if (e) 36.dp else 32.dp).clip(RoundedCornerShape(if (e) 12.dp else 8.dp)).background(bg)
                            .then(if (!e && !selected) Modifier.border(1.dp, colors.outlineVariant, RoundedCornerShape(8.dp)) else Modifier)
                            .then(Modifier.onRightClick { pageMenu = p.id } )
                            .combinedClickable(
                                onClick = { app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK); state.selectPage(p.id) },
                                onDoubleClick = { renamingPage = p.id },
                                onLongClick = { app.maket.ui.Haptics.play(app.maket.ui.Haptic.LONG_PRESS); pageMenu = p.id },
                            )
                            .padding(horizontal = if (e) 14.dp else 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // A variation: a small mark before its name
                        if (p.variantOf != null) {
                            Icon(Icons.Outlined.Contrast, null, Modifier.size(14.dp), tint = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            p.name, style = MaterialTheme.typography.labelLarge,
                            color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant, maxLines = 1,
                        )
                    }
                    DropdownMenu(expanded = pageMenu == p.id, onDismissRequest = { pageMenu = null }, shape = RoundedCornerShape(20.dp), containerColor = colors.surfaceContainerHigh, segmented = true) {
                        if (app.maket.ui.theme.isExpressive) {
                            Column(Modifier.width(264.dp)) {
                                fun act(a: () -> Unit): () -> Unit = { app.maket.ui.Haptics.play(app.maket.ui.Haptic.CLICK); pageMenu = null; a() }
                                app.maket.ui.components.MenuGroup(first = true, last = state.document.pages.size <= 1) {
                                    app.maket.ui.components.ShapedRow(Icons.Outlined.Edit, tr("Rename", "Переименовать"), avatar = 40.dp, minHeight = 52.dp, tone = app.maket.ui.components.toneOf(1), onClick = act { renamingPage = p.id })
                                    app.maket.ui.components.ShapedRow(Icons.Outlined.ContentCopy, tr("Duplicate", "Дублировать"), avatar = 40.dp, minHeight = 52.dp, shape = app.maket.ui.components.UiShapes.Cookie4, tone = app.maket.ui.components.toneOf(0), onClick = act { state.duplicatePage(p.id) })
                                    app.maket.ui.components.ShapedRow(Icons.Outlined.Contrast, tr("Variations", "Вариации"), tr("Dark theme, other sizes", "Тёмная тема, размеры"), avatar = 40.dp, minHeight = 52.dp, shape = app.maket.ui.components.UiShapes.Flower, tone = app.maket.ui.components.toneOf(2), onClick = act { if (p.id != state.pageId) state.selectPage(p.id); state.variationsOpen = true })
                                }
                                if (state.document.pages.size > 1) app.maket.ui.components.MenuGroup(first = false, last = true) {
                                    app.maket.ui.components.ShapedRow(Icons.Outlined.Delete, tr("Delete", "Удалить"), avatar = 40.dp, minHeight = 52.dp, shape = app.maket.ui.components.UiShapes.Burst, danger = true, onClick = act { deletingPage = p.id })
                                }
                            }
                            return@DropdownMenu
                        }
                        MenuRow(Icons.Outlined.Edit, tr("Rename", "Переименовать"), onClick = { pageMenu = null; renamingPage = p.id })
                        MenuRow(Icons.Outlined.ContentCopy, tr("Duplicate", "Дублировать"), onClick = { pageMenu = null; state.duplicatePage(p.id) })
                        MenuRow(Icons.Outlined.Contrast, tr("Variations…", "Вариации…"), onClick = { pageMenu = null; if (p.id != state.pageId) state.selectPage(p.id); state.variationsOpen = true })
                        if (state.document.pages.size > 1) MenuRow(Icons.Outlined.Delete, tr("Delete", "Удалить"), onClick = { pageMenu = null; deletingPage = p.id })
                    }
                }
            }
            item {
                val e = app.maket.ui.theme.isExpressive
                Box(
                    Modifier.size(if (e) 36.dp else 40.dp).clip(if (e) RoundedCornerShape(12.dp) else CircleShape).background(if (e) colors.surfaceContainerHighest else Color.Transparent)
                        .clickable { app.maket.ui.Haptics.play(app.maket.ui.Haptic.CLICK); state.addPage() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Add, tr("New page", "Новая страница"), Modifier.size(20.dp)) }
            }
        }
        // Search
        Row(
            // M3 search bar: a full pill on surface container high (48 dp here, in a drawer), leading search icon
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth().height(if (app.maket.ui.theme.isExpressive) 44.dp else 48.dp).clip(CircleShape)
                .background(if (app.maket.ui.theme.isExpressive) colors.surfaceContainerHigh else app.maket.ui.theme.fillColor()).padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text(tr("Find a layer", "Найти слой"), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                androidx.compose.foundation.text.BasicTextField(
                    query, { query = it }, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.primary), modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) app.maket.ui.components.Tip(tr("Clear", "Очистить")) { IconButton(onClick = { query = "" }, modifier = Modifier.size(32.dp)) { Icon(Icons.Outlined.Close, tr("Clear", "Очистить"), Modifier.size(18.dp)) } }
        }
        if (rows.isEmpty() && app.maket.ui.theme.isExpressive) app.maket.ui.components.EmptyState(
            if (query.isNotBlank()) Icons.Outlined.Search else MaketIcons.Layers,
            if (query.isNotBlank()) tr("Nothing found", "Ничего не найдено") else tr("Empty page", "Пустая страница"),
            if (query.isNotBlank()) tr("No layers match “$query”.", "Нет слоёв с «$query».") else tr("Pick a tool and draw something.", "Выберите инструмент и нарисуйте что-нибудь."),
            Modifier.padding(top = 24.dp),
        )
        else if (rows.isEmpty()) {
            HintText(
                if (query.isNotBlank()) tr("No layers match “$query”.", "Нет слоёв с «$query».")
                else tr("This page is empty. Pick a tool and draw something.", "На странице пока пусто. Выберите инструмент внизу и нарисуйте что-нибудь."),
            )
        }
        Box(Modifier.weight(1f)) {
            LayersList(state, rows, expanded, onRename = { renaming = it }, onItemChosen = onItemChosen)
            // Actions for everything picked in "select several" mode, floating over the list
            androidx.compose.animation.AnimatedVisibility(
                visible = state.multiSelect && state.selection.isNotEmpty(),
                enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.slideOutVertically { it } + androidx.compose.animation.fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) { MultiSelectBar(state) }
        }
    }

    renaming?.let { n ->
        RenameDialog(tr("Rename layer", "Переименовать слой"), n.name, onConfirm = { state.rename(n.id, it); renaming = null }, onDismiss = { renaming = null })
    }
    renamingPage?.let { id ->
        val p = state.document.pages.firstOrNull { it.id == id }
        if (p != null) RenameDialog(tr("Rename page", "Переименовать страницу"), p.name, onConfirm = { state.renamePage(id, it); renamingPage = null }, onDismiss = { renamingPage = null })
    }
    deletingPage?.let { id ->
        val p = state.document.pages.firstOrNull { it.id == id }
        if (p != null) ConfirmDialog(
            tr("Delete page?", "Удалить страницу?"),
            tr("“${p.name}” and everything on it will be deleted. You can undo this.", "Страница «${p.name}» и всё её содержимое будут удалены. Действие можно отменить."),
            tr("Delete", "Удалить"),
            onConfirm = { state.deletePage(id) },
            onDismiss = { deletingPage = null },
        )
    }
}

private enum class DropZone { ABOVE, INSIDE, BELOW }

@Composable
private fun LayersList(
    state: EditorState,
    rows: List<LayerRow>,
    expanded: MutableMap<String, Boolean>,
    onRename: (Node) -> Unit,
    onItemChosen: () -> Unit,
) {
    val rowHeight = if (isDesktopPlatform) 34.dp else 42.dp
    val rowPx = with(LocalDensity.current) { rowHeight.toPx() }
    var dragId by remember { mutableStateOf<String?>(null) }
    // While a drag is on and just after the drop, rows jump straight to their slots:
    // animating them from the old order is what made the list twitch
    // After a drop the row glides from under the finger into its new place while the others slide aside
    var droppedId by remember { mutableStateOf<String?>(null) }
    var dropY by remember { mutableFloatStateOf(0f) }
    val dropProgress = remember { androidx.compose.animation.core.Animatable(0f) }
    val dropScope = rememberCoroutineScope()
    var dragDy by remember { mutableFloatStateOf(0f) }
    // How far the list has scrolled under a dragged row (it scrolls by itself near the edges)
    var dragScrolled by remember { mutableFloatStateOf(0f) }
    var dragGrabY by remember { mutableFloatStateOf(0f) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dropVisual by remember { mutableStateOf<Triple<String, DropZone, Int>?>(null) }
    val indentBasePx = with(LocalDensity.current) { 16.dp.toPx() }
    val indentStepPx = with(LocalDensity.current) { 24.dp.toPx() }
    var dragStartX by remember { mutableFloatStateOf(0f) }
    var dragStart by remember { mutableFloatStateOf(0f) }
    // The finger in the list's own coordinates (always tracked), and where it was when the row was picked up
    var listFingerY by remember { mutableFloatStateOf(0f) }
    var listFingerX by remember { mutableFloatStateOf(0f) }
    var dragFingerY by remember { mutableFloatStateOf(0f) }
    var dragMoved by remember { mutableStateOf(false) }
    var dragPin by remember { mutableStateOf<androidx.compose.ui.layout.PinnableContainer.PinnedHandle?>(null) }
    var dropTarget by remember { mutableStateOf<Pair<String, DropZone>?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var lastClickId by remember { mutableStateOf<String?>(null) }
    var lastClickAt by remember { mutableStateOf(0L) }
    var pressedId by remember { mutableStateOf<String?>(null) }
    var anchorId by remember { mutableStateOf<String?>(null) }
    // Figma's list selection: tap = this layer; Ctrl/⌘ or "select several" mode = add or remove; Shift = range
    val onTapLatest by androidx.compose.runtime.rememberUpdatedState { n: Node, toggle: Boolean, range: Boolean ->
        val anchor = anchorId
        when {
            range && anchor != null -> {
                val i0 = rows.indexOfFirst { it.node.id == anchor }
                val i1 = rows.indexOfFirst { it.node.id == n.id }
                if (i0 >= 0 && i1 >= 0) {
                    app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK)
                    state.selection = state.selection + rows.subList(minOf(i0, i1), maxOf(i0, i1) + 1).map { it.node.id }
                }
            }
            toggle || state.multiSelect -> { state.select(n.id, true); anchorId = n.id }
            else -> {
                state.select(n.id, false)
                anchorId = n.id
                onItemChosen()
            }
        }
    }
    val slopPx = with(LocalDensity.current) { 12.dp.toPx() }
    val listState = state.layersList
    // A row's gesture lives as long as the row: it must read today's rows, not the list it started with
    // (with the old list, a drag after any edit dropped layers in the wrong place or not at all)
    val rowsNow by androidx.compose.runtime.rememberUpdatedState(rows)
    val onRenameNow by androidx.compose.runtime.rememberUpdatedState(onRename)
    // Like Figma: the selected layer is shown in the list (its frames open, scrolled to it) — when the panel opens
    // and whenever something is picked on the canvas; picking in the list itself never moves it
    LaunchedEffect(state.selection) {
        val id = state.selection.firstOrNull() ?: return@LaunchedEffect
        if (dragId != null) return@LaunchedEffect
        // The rows have to include it first (its frames just opened)
        // Its frames open in the same frame as this runs, so wait (briefly) for the rows to include it
        val idx = kotlinx.coroutines.withTimeoutOrNull(600) {
            androidx.compose.runtime.snapshotFlow { rowsNow.indexOfFirst { it.node.id == id } }.first { it >= 0 }
        } ?: return@LaunchedEffect
        val info = listState.layoutInfo
        val vis = info.visibleItemsInfo.firstOrNull { it.index == idx }
        val fully = vis != null && vis.offset >= info.viewportStartOffset && vis.offset + vis.size <= info.viewportEndOffset - info.afterContentPadding
        if (!fully) listState.scrollToItem((idx - 2).coerceAtLeast(0))
    }
    fun updateTarget() {
        val rows = rowsNow
        val id = dragId ?: return
        val centerY = dragStart + dragDy + rowPx / 2f
        val items = listState.layoutInfo.visibleItemsInfo
        var forcedBelow = false
        var forcedSelf = false
        var hit = items.firstOrNull { centerY >= it.offset && centerY < it.offset + it.size }
        // Own row: treat as "below it", so pulling left lifts it out
        if (hit?.key == id) forcedSelf = true
        // Past the last row: drop after it (and, moving left, out of every frame)
        if (hit == null && items.isNotEmpty() && centerY >= items.last().offset + items.last().size) { hit = items.last(); forcedBelow = true }
        var visual: Triple<String, DropZone, Int>? = null
        // Over its own row only one move makes sense: out of its frame (finger moved left)
        val self = hit?.key == id
        val target = if (hit == null) null else {
            val rowIndex = rows.indexOfFirst { it.node.id == hit.key }
            val row = rows.getOrNull(rowIndex)
            if (row == null) null else {
                val r = (centerY - hit.offset) / hit.size
                // Just under an open frame the line sits at the top of its children: the layer goes into it,
                // on top (Figma), not behind the frame where it would jump past all of the frame's rows
                val openBelow = row.node.isContainer && (rows.getOrNull(rowIndex + 1)?.depth ?: -1) > row.depth
                val zone = when {
                    forcedBelow || forcedSelf -> DropZone.BELOW
                    row.node.isContainer && r > 0.25f && r < 0.75f -> DropZone.INSIDE
                    r < 0.5f -> DropZone.ABOVE
                    openBelow -> DropZone.INSIDE
                    else -> DropZone.BELOW
                }
                visual = Triple(row.node.id, zone, row.depth)
                // Like Figma: below the last row of a frame, moving the finger left lifts the layer out a level or more
                val nextDepth = rows.getOrNull(rowIndex + 1)?.depth ?: 0
                if (zone == DropZone.BELOW && row.depth > 0 && nextDepth < row.depth) {
                    // Every ~24 dp the finger travels left lifts it one level
                    val lift = ((dragStartX - dragX) / indentStepPx).toInt().coerceAtLeast(0)
                    val want = (row.depth - lift).coerceIn(nextDepth, row.depth)
                    if (want < row.depth) {
                        var anc = row.node
                        repeat(row.depth - want) { anc = state.nodeMap[anc.parentId ?: return@repeat] ?: anc }
                        visual = Triple(row.node.id, zone, want)
                        if (anc.id == id) null else anc.id to DropZone.BELOW
                    } else if (self) null else row.node.id to zone
                } else if (self) null else row.node.id to zone
            }
        }
        if (target != dropTarget || visual != dropVisual) {
            if (target != null && target != dropTarget) app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK)
            dropTarget = target
            dropVisual = if (target == null) null else visual
        }
    }
    // The drop of a picked-up row: move every selected layer there (or, if it never moved, open its menu)
    fun finishDrag() {
        val id = dragId ?: return
        if (dragMoved) {
            dropTarget?.let { t ->
                // Every selected layer goes (in its order), as in Figma — not just the one held
                val moving = if (id in state.selection) state.nodeMap.topLevelOf(state.selection).ifEmpty { listOf(id) } else listOf(id)
                when (t.second) {
                    DropZone.INSIDE -> state.moveIntoContainer(moving, t.first)
                    DropZone.ABOVE -> state.moveLayers(moving, t.first, above = true)
                    DropZone.BELOW -> state.moveLayers(moving, t.first, above = false)
                }
                app.maket.ui.Haptics.play(app.maket.ui.Haptic.CONFIRM)
            }
            dropY = dragStart + dragDy
            droppedId = id
            dropScope.launch {
                dropProgress.snapTo(1f)
                dropProgress.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 450f))
                if (droppedId == id) droppedId = null
            }
        } else menuFor = id
        dragId = null
        dragDy = 0f
        dragScrolled = 0f
        dragPin?.release()
        dragPin = null
        dropTarget = null
        dropVisual = null
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().pointerInput(Unit) {
            // Sees every finger move first; while a row is held, the list (not the row) moves it, so it keeps
            // following even when the row has scrolled out of view
            awaitPointerEventScope {
                while (true) {
                    val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull() ?: continue
                    listFingerY = ch.position.y
                    listFingerX = ch.position.x
                    if (dragId == null) continue
                    ev.changes.forEach { it.consume() }
                    if (ch.pressed) {
                        dragDy = ch.position.y - dragFingerY
                        dragX = ch.position.x
                        if (!dragMoved && kotlin.math.abs(dragDy) > slopPx) dragMoved = true
                        if (dragMoved) updateTarget()
                    } else finishDrag()
                }
            }
        },
        contentPadding = PaddingValues(bottom = if (state.multiSelect) 84.dp else 8.dp)) {
        itemsIndexed(rows, key = { _, r -> r.node.id }) { index, row ->
            val n = row.node
            // Keeps a picked-up row alive while the list scrolls it out of view
            val pinnable = androidx.compose.ui.layout.LocalPinnableContainer.current
            val selected = n.id in state.selection
            val dragging = dragId == n.id
            val colors = MaterialTheme.colorScheme
            val vis = dropVisual?.takeIf { it.first == n.id }
            val zone = vis?.second
            val indent = with(LocalDensity.current) { (16 + (vis?.third ?: row.depth) * 16).dp.toPx() }
            val lineColor = colors.primary
            val guide = colors.outlineVariant.copy(alpha = 0.6f)
            Row(
                Modifier
                    // Rows of an opened layer fade in while the ones below slide down, like any M3 expanding list
                    .animateItem(
                        fadeInSpec = androidx.compose.animation.core.tween(220, delayMillis = 40),
                        placementSpec = if (dragId != null || n.id == droppedId) null else androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 600f, visibilityThreshold = androidx.compose.ui.unit.IntOffset.VisibilityThreshold),
                        fadeOutSpec = androidx.compose.animation.core.tween(120),
                    )
                    .zIndex(if (dragging || n.id == droppedId) 1f else 0f)
                    .drawWithContent {
                        drawContent()
                        val stroke = 2.dp.toPx()
                        when (zone) {
                            DropZone.ABOVE -> {
                                drawLine(lineColor, androidx.compose.ui.geometry.Offset(indent, 1f), androidx.compose.ui.geometry.Offset(size.width - 8.dp.toPx(), 1f), stroke)
                                drawCircle(lineColor, 3.dp.toPx(), androidx.compose.ui.geometry.Offset(indent, 1f))
                            }
                            DropZone.BELOW -> {
                                val y = size.height - 1f
                                drawLine(lineColor, androidx.compose.ui.geometry.Offset(indent, y), androidx.compose.ui.geometry.Offset(size.width - 8.dp.toPx(), y), stroke)
                                drawCircle(lineColor, 3.dp.toPx(), androidx.compose.ui.geometry.Offset(indent, y))
                            }
                            DropZone.INSIDE -> drawRoundRect(
                                lineColor,
                                topLeft = androidx.compose.ui.geometry.Offset(8.dp.toPx(), 1f),
                                size = androidx.compose.ui.geometry.Size(size.width - 16.dp.toPx(), size.height - 2f),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
                            )
                            null -> {}
                        }
                    }
                    .graphicsLayer {
                        when {
                            dragging -> { translationY = dragDy + dragScrolled; shadowElevation = 8f }
                            n.id == droppedId -> {
                                // Read in the draw phase: the new slot is already laid out, so there's no jump
                                val slot = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == n.id }?.offset?.toFloat() ?: dropY
                                translationY = (dropY - slot) * dropProgress.value
                                shadowElevation = 8f * dropProgress.value
                            }
                            // The other picked layers go along: dimmed while the held one leads them
                            dragMoved && dragId != null && selected && dragId in state.selection -> { translationY = 0f; shadowElevation = 0f; alpha = 0.38f }
                            else -> { translationY = 0f; shadowElevation = 0f }
                        }
                    }
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .height(rowHeight)
                    // Indent guides: a hairline per nesting level, like a tree
                    .drawBehind {
                        for (d in 0 until row.depth) {
                            val x = (22 + d * 16).dp.toPx()
                            drawLine(guide, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), 1.dp.toPx())
                        }
                    }
                    // Material 3: the selected row is a full pill (navigation drawer indicator); Expressive: 12 dp, rounder when chosen
                    .clip(if (app.maket.ui.theme.isExpressive) RoundedCornerShape(if (selected) 20.dp else 12.dp) else RoundedCornerShape(50))
                    .background(
                        when {
                            dragging -> colors.surfaceContainerHighest
                            selected -> colors.secondaryContainer
                            pressedId == n.id || state.hoverId == n.id -> colors.surfaceContainerHigh
                            else -> colors.surfaceContainerLow.copy(alpha = 0f)
                        }
                    )
                    // One gesture for the row (a stock long-click swallowed the drag, so reordering never started):
                    // tap selects · hold shows the menu · hold and move drags the layer to a new place
                    .pointerInput(n.id) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            // Clicking a layer hands the keyboard back to the editor, like Figma
                            state.focusEditor?.invoke()
                            val mods = currentEvent.keyboardModifiers
                            val mouse = down.type == androidx.compose.ui.input.pointer.PointerType.Mouse
                            // Desktop: right click opens the layer menu at once
                            if (mouse && currentEvent.buttons.isSecondaryPressed) {
                                down.consume()
                                if (n.id !in state.selection) state.selection = setOf(n.id)
                                // Open on release: the release can't then close the fresh menu
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    ev.changes.forEach { it.consume() }
                                    if (ev.changes.none { it.pressed }) break
                                }
                                menuFor = n.id
                                return@awaitEachGesture
                            }
                            pressedId = n.id
                            val slop = viewConfiguration.touchSlop
                            var moved = false
                            var handled = false
                            var mouseDrag = false
                            val released = withTimeoutOrNull(if (mouse) Long.MAX_VALUE else viewConfiguration.longPressTimeoutMillis) {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                                    // A button inside the row (expand arrow, eye) already took this tap:
                                    // don't also select the layer and close the drawer
                                    if (!ch.pressed) { handled = ch.isConsumed; return@withTimeoutOrNull true }
                                    if (ch.isConsumed) { moved = true; return@withTimeoutOrNull true }
                                    if ((ch.position - down.position).getDistance() > slop) {
                                        // A mouse drags rows straight away (no hold needed); a finger is scrolling
                                        if (mouse) { mouseDrag = true; return@withTimeoutOrNull null }
                                        moved = true; return@withTimeoutOrNull true
                                    }
                                }
                                @Suppress("UNREACHABLE_CODE") true
                            }
                            pressedId = null
                            if (released != null) {
                                // Ended before the hold: a tap (or the list scrolled)
                                if (!moved && !handled) {
                                    // Double click renames (desktop); a separate tap detector swallowed every click
                                    val now = down.uptimeMillis
                                    if (mouse && lastClickId == n.id && now - lastClickAt < viewConfiguration.doubleTapTimeoutMillis) {
                                        lastClickId = null
                                        onRenameNow(state.nodeMap[n.id] ?: n)
                                    } else {
                                        lastClickId = n.id; lastClickAt = now
                                        onTapLatest(n, mods.isCtrlPressed || mods.isMetaPressed, mods.isShiftPressed)
                                    }
                                }
                                return@awaitEachGesture
                            }
                            // Held (or dragged with the mouse): pick the layer up
                            if (!mouseDrag) app.maket.ui.Haptics.play(app.maket.ui.Haptic.DRAG_START)
                            if (n.id !in state.selection) {
                                if (state.multiSelect) state.selection = state.selection + n.id else state.selection = setOf(n.id)
                            }
                            // From here the list itself follows the finger (see the list below): the row may
                            // scroll out of view, and then it would stop hearing the finger — that was the stall
                            dragStart = (listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == n.id }?.offset ?: 0).toFloat()
                            dragGrabY = down.position.y
                            dragFingerY = listFingerY
                            dragStartX = listFingerX
                            dragX = listFingerX
                            dragDy = 0f
                            dragScrolled = 0f
                            dragMoved = mouseDrag
                            dragPin = pinnable?.pin()
                            dragId = n.id
                            // Near the top or bottom edge the list scrolls on its own, faster the closer the
                            // finger is to the edge — the row stays under the finger, the drop line follows
                            val edgePx = rowPx * 1.5f
                            dropScope.launch {
                                var last = 0L
                                while (dragId == n.id) {
                                    androidx.compose.runtime.withFrameNanos { t ->
                                        val dt = if (last == 0L) 0.016f else ((t - last) / 1e9f).coerceIn(0f, 0.05f)
                                        last = t
                                        val info = listState.layoutInfo
                                        val top = info.viewportStartOffset.toFloat()
                                        val bottom = info.viewportEndOffset.toFloat() - info.afterContentPadding
                                        val y = dragFingerY + dragDy
                                        val k = when {
                                            y < top + edgePx -> -((top + edgePx - y) / edgePx).coerceIn(0f, 1.6f)
                                            y > bottom - edgePx -> ((y - (bottom - edgePx)) / edgePx).coerceIn(0f, 1.6f)
                                            else -> 0f
                                        }
                                        if (k != 0f && dragMoved) {
                                            val used = listState.dispatchRawDelta(k * k * kotlin.math.sign(k) * rowPx * 22f * dt)
                                            if (used != 0f) { dragScrolled += used; updateTarget() }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    .padding(start = (8 + row.depth * 16).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // "Select several": a round check in front of every layer
                androidx.compose.animation.AnimatedVisibility(
                    state.multiSelect,
                    enter = androidx.compose.animation.expandHorizontally() + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.shrinkHorizontally() + androidx.compose.animation.fadeOut(),
                ) { SelectCheck(selected) }
                if (row.hasChildren) {
                    val open = expanded[n.id] ?: (row.depth == 0 && n.type == NodeType.FRAME)
                    val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 90f else 0f, androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 500f), label = "chev")
                    IconButton(onClick = { app.maket.ui.Haptics.play(app.maket.ui.Haptic.TICK); expanded[n.id] = !open }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Outlined.ChevronRight, if (open) tr("Collapse", "Свернуть") else tr("Expand", "Развернуть"), Modifier.size(18.dp).graphicsLayer { rotationZ = turn })
                    }
                } else Spacer(Modifier.width(28.dp))
                val top = n.type == NodeType.FRAME && row.depth == 0
                // Components and instances in Figma's purple
                val comp = n.isComponent || n.isComponentSet || n.mainId != null
                val iconTint = if (comp) androidx.compose.ui.graphics.Color(COMPONENT_PURPLE) else if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant
                if (top && app.maket.ui.theme.isExpressive) {
                    // Screens stand out from what is in them: each in a shape of its own
                    val k = state.nodes.asSequence().filter { it.parentId == null }.indexOfFirst { it.id == n.id }.coerceAtLeast(0)
                    val tone = app.maket.ui.components.toneOf(k)
                    app.maket.ui.components.ShapeAvatar(app.maket.ui.components.shapeOf(k), if (selected) colors.primary else tone.box, dragging, size = 28.dp) {
                        Icon(n.icon(), null, Modifier.size(15.dp), tint = if (selected) colors.onPrimary else if (comp) iconTint else tone.ink)
                    }
                } else if (top) {
                    Box(Modifier.size(24.dp).clip(RoundedCornerShape(8.dp)).background(if (selected) colors.onSecondaryContainer.copy(alpha = 0.12f) else colors.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                        Icon(n.icon(), null, Modifier.size(16.dp), tint = iconTint)
                    }
                } else Icon(n.icon(), null, Modifier.size(18.dp), tint = iconTint)
                Spacer(Modifier.width(10.dp))
                Text(
                    n.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when {
                        !n.visible -> colors.onSurfaceVariant.copy(alpha = 0.6f)
                        selected -> colors.onSecondaryContainer
                        else -> colors.onSurface
                    },
                    fontWeight = if (n.type == NodeType.FRAME && row.depth == 0) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                // How many layers are being moved
                if (dragging && state.selection.size > 1) {
                    Box(Modifier.height(24.dp).clip(CircleShape).background(colors.primary).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                        Text("${state.selection.size}", style = MaterialTheme.typography.labelMedium, color = colors.onPrimary)
                    }
                }
                if (n.locked) {
                    IconButton(onClick = { state.toggleLocked(listOf(n.id)) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Lock, tr("Unlock", "Разблокировать"), Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                    }
                }
                // The eye only where it matters: hidden layers, the selection, and on desktop always
                if (!n.visible || selected || isDesktopPlatform || state.hoverId == n.id) IconButton(onClick = { state.toggleVisible(listOf(n.id)) }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (n.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                        if (n.visible) tr("Hide", "Скрыть") else tr("Show", "Показать"),
                        Modifier.size(16.dp),
                        tint = colors.onSurfaceVariant,
                    )
                }
                // Always composed: the menu can play its closing animation instead of vanishing
                LayerMenu(state, n, expanded = menuFor == n.id, onDismiss = { menuFor = null })
            }
        }
    }
}


@Composable
private fun MultiSelectBar(state: EditorState) {
    val colors = MaterialTheme.colorScheme
    val count = state.selection.size
    val hidden = state.selectedNodes.all { !it.visible }
    androidx.compose.material3.Surface(
        shape = app.maket.ui.theme.rounded(28.dp, 16.dp), color = colors.surfaceContainerHighest, shadowElevation = 4.dp,
        modifier = Modifier.padding(12.dp).fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("$count selected", "Выбрано: $count"), style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f), maxLines = 1,
            )
            app.maket.ui.components.ConnectedIcons(listOf(
                app.maket.ui.components.ConnectedIcon(MaketIcons.Group, tr("Group", "Сгруппировать"), enabled = count >= 1, onClick = { state.group() }),
                app.maket.ui.components.ConnectedIcon(MaketIcons.Frame, tr("Frame selection", "Объединить во фрейм"), enabled = count >= 1, onClick = { state.wrapInFrame() }),
                app.maket.ui.components.ConnectedIcon(
                    if (hidden) androidx.compose.material.icons.Icons.Outlined.Visibility else androidx.compose.material.icons.Icons.Outlined.VisibilityOff,
                    if (hidden) tr("Show", "Показать") else tr("Hide", "Скрыть"), onClick = { state.toggleVisible() },
                ),
                app.maket.ui.components.ConnectedIcon(androidx.compose.material.icons.Icons.Outlined.Delete, tr("Delete", "Удалить"), danger = true, onClick = { state.deleteSelection() }),
            ), height = 44.dp, fill = false, itemWidth = 46.dp, container = colors.surfaceContainerLow)
        }
    }
}

@Composable
private fun SelectCheck(on: Boolean) {
    val colors = MaterialTheme.colorScheme
    val bg by androidx.compose.animation.animateColorAsState(if (on) colors.primary else androidx.compose.ui.graphics.Color.Transparent, label = "chk")
    Box(Modifier.padding(end = 6.dp).size(20.dp).clip(androidx.compose.foundation.shape.CircleShape).background(bg)
        .then(if (on) Modifier else Modifier.border(1.5.dp, colors.outline, androidx.compose.foundation.shape.CircleShape)),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Icon(Icons.Outlined.Check, null, Modifier.size(14.dp), tint = colors.onPrimary)
    }
}

/** Long-press menu of a layer: one row of quick buttons and the few actions a layer needs. */
@Composable
private fun LayerMenu(state: EditorState, n: Node, expanded: Boolean, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    fun act(a: () -> Unit): () -> Unit = { onDismiss(); app.maket.ui.Haptics.play(app.maket.ui.Haptic.CLICK); a() }
    fun only(a: () -> Unit): () -> Unit = act { state.selection = setOf(n.id); a() }
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = colors.surfaceContainerHigh,
        segmented = !isDesktopPlatform,
        offset = androidx.compose.ui.unit.DpOffset(16.dp, 0.dp),
    ) {
        if (isDesktopPlatform) {
            // The same Figma-style menu as on the canvas
            DesktopContextMenu(state, null, 640.dp, onDismiss = onDismiss, onInsertImage = { state.pickImage?.invoke() })
            return@DropdownMenu
        }
        if (app.maket.ui.theme.isExpressive) {
            Column(Modifier.width(272.dp)) {
                val t0 = app.maket.ui.components.toneOf(0); val t1 = app.maket.ui.components.toneOf(1); val t2 = app.maket.ui.components.toneOf(2)
                app.maket.ui.components.MenuGroup(first = true, last = false) {
                    app.maket.ui.components.ActionTiles(listOf(
                        app.maket.ui.components.ActionTile(androidx.compose.material.icons.Icons.Outlined.Edit, tr("Rename", "Переименовать"), t1, onClick = act { state.renamingId = n.id }),
                        app.maket.ui.components.ActionTile(androidx.compose.material.icons.Icons.Outlined.ContentCopy, tr("Duplicate", "Дублировать"), t0, onClick = only { state.duplicate() }),
                        app.maket.ui.components.ActionTile(
                            if (n.visible) androidx.compose.material.icons.Icons.Outlined.VisibilityOff else androidx.compose.material.icons.Icons.Outlined.Visibility,
                            if (n.visible) tr("Hide", "Скрыть") else tr("Show", "Показать"), t2, onClick = act { state.toggleVisible(listOf(n.id)) },
                        ),
                        app.maket.ui.components.ActionTile(
                            if (n.locked) androidx.compose.material.icons.Icons.Outlined.LockOpen else androidx.compose.material.icons.Icons.Outlined.Lock,
                            if (n.locked) tr("Unlock", "Открепить") else tr("Lock", "Закрепить"), t1, onClick = act { state.toggleLocked(listOf(n.id)) },
                        ),
                        app.maket.ui.components.ActionTile(androidx.compose.material.icons.Icons.Outlined.Delete, tr("Delete", "Удалить"), app.maket.ui.components.Tone(colors.errorContainer, colors.onErrorContainer), onClick = only { state.deleteSelection() }),
                    ), Modifier.padding(horizontal = 8.dp, vertical = 4.dp), height = 48.dp)
                }
                app.maket.ui.components.MenuGroup(first = false, last = true) {
                    if (n.type == NodeType.GROUP) app.maket.ui.components.ShapedRow(androidx.compose.material.icons.Icons.Outlined.LayersClear, tr("Ungroup", "Разгруппировать"), avatar = 40.dp, minHeight = 52.dp, shape = app.maket.ui.components.UiShapes.Cookie4, tone = t1, onClick = only { state.ungroup() })
                    else app.maket.ui.components.ShapedRow(MaketIcons.Group, tr("Group", "Сгруппировать"), avatar = 40.dp, minHeight = 52.dp, shape = app.maket.ui.components.UiShapes.Cookie4, tone = t1, onClick = act { if (n.id !in state.selection) state.selection = setOf(n.id); state.group() })
                    app.maket.ui.components.ShapedRow(MaketIcons.Size, tr("Show on canvas", "Показать на холсте"), avatar = 40.dp, minHeight = 52.dp, shape = app.maket.ui.components.UiShapes.Cookie12, tone = t0, onClick = only { state.zoomToSelection() })
                }
            }
            return@DropdownMenu
        }
        Column(Modifier.width(248.dp)) {
            app.maket.ui.components.ConnectedIcons(listOf(
                app.maket.ui.components.ConnectedIcon(androidx.compose.material.icons.Icons.Outlined.Edit, tr("Rename", "Переименовать"), onClick = act { state.renamingId = n.id }),
                app.maket.ui.components.ConnectedIcon(androidx.compose.material.icons.Icons.Outlined.ContentCopy, tr("Duplicate", "Дублировать"), onClick = only { state.duplicate() }),
                app.maket.ui.components.ConnectedIcon(
                    if (n.visible) androidx.compose.material.icons.Icons.Outlined.VisibilityOff else androidx.compose.material.icons.Icons.Outlined.Visibility,
                    if (n.visible) tr("Hide", "Скрыть") else tr("Show", "Показать"), onClick = act { state.toggleVisible(listOf(n.id)) },
                ),
                app.maket.ui.components.ConnectedIcon(
                    if (n.locked) androidx.compose.material.icons.Icons.Outlined.LockOpen else androidx.compose.material.icons.Icons.Outlined.Lock,
                    if (n.locked) tr("Unlock", "Открепить") else tr("Lock", "Закрепить"), onClick = act { state.toggleLocked(listOf(n.id)) },
                ),
                app.maket.ui.components.ConnectedIcon(androidx.compose.material.icons.Icons.Outlined.Delete, tr("Delete", "Удалить"), danger = true, onClick = only { state.deleteSelection() }),
            ), Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), height = 48.dp)
            HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = colors.outlineVariant)
            if (n.type == NodeType.GROUP) MenuRow(androidx.compose.material.icons.Icons.Outlined.LayersClear, tr("Ungroup", "Разгруппировать"), onClick = only { state.ungroup() })
            else MenuRow(MaketIcons.Group, tr("Group", "Сгруппировать"), onClick = act { if (n.id !in state.selection) state.selection = setOf(n.id); state.group() })
            MenuRow(MaketIcons.Size, tr("Show on canvas", "Показать на холсте"), onClick = only { state.zoomToSelection() })
        }
    }
}
