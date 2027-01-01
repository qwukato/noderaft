// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.filled.Circle
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import app.maket.ui.components.sheetWindow
import app.maket.ui.components.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.maket.model.Fill
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.center
import app.maket.model.newId
import app.maket.model.scaled
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.components.ConnectedToggle
import app.maket.ui.components.onRightClick
import app.maket.ui.components.takesFocus
import app.maket.ui.tr
import kotlinx.coroutines.launch

/** An ImageVector as one path in its 24 × 24 box. */
fun ImageVector.toPath24(): Path {
    val path = Path()
    fun walk(g: VectorGroup) {
        g.forEach { c ->
            when (c) {
                is VectorPath -> path.addPath(androidx.compose.ui.graphics.vector.PathParser().addPathNodes(c.pathData).toPath())
                is VectorGroup -> walk(c)
            }
        }
    }
    walk(root)
    if (viewportWidth != 24f) path.transform(androidx.compose.ui.graphics.Matrix().apply { scale(24f / viewportWidth, 24f / viewportWidth) })
    return path
}

fun iconNode(path24: Path, name: String, size: Float, color: Long): Node {
    val k = size / 24f
    return Node(
        newId(), NodeType.PATH, "Icon / $name", null, 0f, 0f, size, size,
        segs = path24.toSegs(Offset.Zero).scaled(k, k), closed = true, evenOdd = path24.fillType == androidx.compose.ui.graphics.PathFillType.EvenOdd, fills = listOf(Fill(color)),
    )
}

internal fun String.isIconLayer() = startsWith("Icon / ")

/** The pack an icon layer came from, by its name: 0 Material, 1 iOS, 2 basic; the one in use first, since names repeat. */
internal fun iconPackOf(name: String, inUse: Int): Int? {
    val n = name.removePrefix("Icon / ")
    fun has(pack: Int) = when (pack) {
        1 -> IosSymbols.has(n.removeSuffix("_fill"))
        2 -> BasicIcons.has(n)
        MyIcons.PACK -> MyIcons.has(n)
        else -> BundledIcons.any { it.name == n || it.name.toSnake() == n } || n in MaterialSymbols.names
    }
    return (listOf(inUse) + listOf(0, 2, 1, MyIcons.PACK)).firstOrNull { has(it) }
}

/**
 * "The same icon": how it looks in the other styles of its pack. A tap changes the look and leaves the picture, its place,
 * size and colour alone.
 */
@Composable
internal fun SameIconRow(state: EditorState, name: String, pack: Int) {
    // (the user's own have one look)
    if (pack == MyIcons.PACK) return
    val n = name.removePrefix("Icon / ")
    val colors = MaterialTheme.colorScheme
    @Composable fun tile(label: String, path: Path?, onPick: (Path) -> Unit) {
        Column(
            Modifier.width(80.dp).clip(RoundedCornerShape(16.dp)).background(colors.surfaceContainerHighest).clickable(enabled = path != null) { path?.let(onPick) }.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val tint = colors.onSurface
            Canvas(Modifier.size(28.dp)) { val k = size.width / 24f; path?.let { p -> scale(k, k, Offset.Zero) { drawPath(p, tint) } } }
            Spacer(Modifier.height(4.dp))
            TileLabel(label)
        }
    }
    Text(tr("The same icon", "Та же иконка"), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 8.dp))
    app.maket.ui.components.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (pack == 0) {
            val snake = if (n.any { it.isUpperCase() }) n.toSnake() else n
            val looks = listOf(0, 1, 2).flatMap { f -> listOf(f to false, f to true) }
            items(looks.size) { i ->
                val (family, fill) = looks[i]
                val bundled = remember(n) { BundledIcons.firstOrNull { it.name == n || it.name.toSnake() == n } }
                // (Rounded and Sharp come with the app only filled; their outlines are Google's own drawings, from the net)
                var path by remember(snake, i) { mutableStateOf(bundled?.takeIf { fill || family == 0 }?.vector?.invoke(if (!fill) 0 else when (family) { 1 -> 2; 2 -> 3; else -> 1 })?.toPath24()) }
                LaunchedEffect(snake, i) { MaterialSymbols.path(snake, family, fill)?.let { path = it } }
                val label = when (family) { 0 -> tr("Outlined", "Контур"); 1 -> tr("Rounded", "Скругл."); else -> tr("Sharp", "Острые") }
                tile(if (!fill) label else if (family == 0) tr("Filled", "Заливка") else label + tr(" fill", " зал."), path) { p -> state.iconFamily = family; state.iconFill = fill; state.placeIcon(p, n) }
            }
        } else items(2) { i ->
            val fill = i == 1
            val v = if (pack == 1) IosSymbols.variant(n.removeSuffix("_fill"), fill) else n
            tile(if (fill) tr("Fill", "Заливка") else tr("Outline", "Контур"), if (pack == 1) v?.let { IosSymbols.path24(it) } else BasicIcons.path24(n, fill)) { p -> state.iconFill = fill; state.placeIcon(p, v ?: n) }
        }
    }
}

/** Box of a path's points (control points included; close enough for icons). */
private fun List<app.maket.model.Seg>.ctrlBounds(): Rect? {
    var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
    for (sg in this) sg.p.forEachIndexed { i, v -> if (i % 2 == 0) { l = minOf(l, v); r = maxOf(r, v) } else { t = minOf(t, v); b = maxOf(b, v) } }
    return if (l <= r && t <= b) Rect(l, t, r, b) else null
}

/** Inserts the icon, or swaps the selected icon layer for it (keeping size, colour and place). */
fun EditorState.placeIcon(path24: Path, name: String) = atRest {
    // An icon layer, or any vector picked with "Swap" (the inspector), takes the new icon
    val sel = iconSwapTarget?.let { nodeMap[it] }?.takeIf { it.type == NodeType.PATH }
        ?: selectedNodes.singleOrNull()?.takeIf { it.type == NodeType.PATH && (it.name.isIconLayer() || it.id == iconSwapTarget) }
    if (sel != null) {
        val fresh = iconNode(path24, name, kotlin.math.min(sel.w, sel.h).coerceAtLeast(4f), sel.fills.firstOrNull()?.color ?: M3.onSurface)
        val c = sel.center()
        // A line drawing (strokes, no fill) becomes a filled icon in its stroke's colour
        val filled = sel.fills.any { it.visible }
        val color = sel.fills.firstOrNull()?.color ?: sel.strokes.firstOrNull()?.color ?: M3.onSurface
        // Same size as the icon it replaces (Figma swaps inside the same icon frame): an icon in a 24-grid box takes
        // the box; a glyph cut tight to its shape (drawn or imported) gives the new glyph the same largest side
        val oldB = sel.segs.ctrlBounds()
        val tight = oldB != null && sel.w > 0f && sel.h > 0f && maxOf(oldB.width / sel.w, oldB.height / sel.h) > 0.95f
        val (segsN, wN, hN) = if (tight && oldB != null) {
            val nb = fresh.segs.ctrlBounds() ?: Rect(0f, 0f, fresh.w, fresh.h)
            val k = maxOf(oldB.width, oldB.height) / maxOf(nb.width, nb.height).coerceAtLeast(0.001f)
            val moved = fresh.segs.map { sg -> sg.copy(p = sg.p.mapIndexed { i, v -> if (i % 2 == 0) (v - nb.left) * k else (v - nb.top) * k }) }
            Triple(moved, nb.width * k, nb.height * k)
        } else Triple(fresh.segs, fresh.w, fresh.h)
        val nn = sel.copy(
            name = fresh.name, segs = segsN, points = emptyList(), evenOdd = fresh.evenOdd, w = wN, h = hN, x = c.x - wN / 2f, y = c.y - hN / 2f,
            fills = if (filled) sel.fills else listOf(app.maket.model.Fill(color)), strokes = if (filled) sel.strokes else emptyList(),
        )
        iconSwapTarget = null
        iconSheetFor = null
        commit(nodes.map { if (it.id == sel.id) nn else it })
        Haptics.play(Haptic.CONFIRM)
        toast(tr("Icon replaced", "Иконка заменена"))
        return
    }
    insertNodes(listOf(iconNode(path24, name, 48f, M3.onSurface)))
    toast(tr("$name added", "Добавлено: $name"))
}

@Composable
fun IconsTab(state: EditorState, query: String, compact: Boolean, pack: Int = state.iconKit ?: state.libraryKit, onClose: () -> Unit) {
    // The pack follows the style chosen at the top of the library
    when (pack) {
        1 -> IosIconsTab(state, query, compact, onClose); 2 -> BasicIconsTab(state, query, compact, onClose)
        MyIcons.PACK -> MyIconsTab(state, query, compact, onClose); else -> MaterialIconsTab(state, query, compact, onClose)
    }
}

/** The basic pack: plain icons that fit any design (and the One UI kit), outlined or filled, by category. */
@Composable
private fun BasicIconsTab(state: EditorState, query: String, compact: Boolean, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var fill by state::iconFill
    var cat by remember { mutableStateOf(BasicIconCategory.POPULAR) }
    val swapping = state.iconSwapTarget != null || state.selectedNodes.singleOrNull()?.let { it.type == NodeType.PATH && it.name.isIconLayer() } == true
    val searching = query.isNotBlank()
    val names = remember(query, cat) { if (searching) BasicIcons.search(query) else BasicIcons.byCategory(cat) }
    val tops = rememberIconTops(state, "b")
    fun place(name: String, p: Path) { state.placeIcon(p, name); tops.used(name); if (compact && !swapping) onClose() }
    Column {
        Box(Modifier.then(app.maket.ui.components.LocalSheetDragArea.current).padding(horizontal = 16.dp, vertical = 8.dp)) {
            ConnectedToggle(listOf(tr("Outline", "Контур"), tr("Fill", "Заливка")), if (fill) 1 else 0, { fill = it == 1 }, height = 40.dp)
        }
        if (!searching) app.maket.ui.components.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(BasicIconCategory.entries.size) { i ->
                val c = BasicIconCategory.entries[i]
                app.maket.ui.components.TonalChip(c == cat, { Haptics.play(Haptic.TICK); cat = c }, label = { Text(c.title, maxLines = 1, softWrap = false) })
            }
        }
        if (swapping) Text(
            tr("Tap an icon to replace the selected one", "Нажмите на иконку, чтобы заменить выбранную"),
            style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        val rows = rememberLazyGridState()
        LazyVerticalGrid(state = rows,
            columns = GridCells.Adaptive(64.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 8.dp).sheetWindow(rows),
        ) {
            // On top, while nothing is searched for: the starred ones and the last ones placed
            if (!searching && cat == BasicIconCategory.POPULAR) iconTops(tops, { BasicIcons.has(it) }) { name, hold ->
                BasicIcons.path24(name, fill)?.let { p -> PathTile(p, name.replace('-', ' '), tops, name, hold) { place(name, p) } }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { Header(if (searching) tr("Found · ${names.size}", "Найдено · ${names.size}") else cat.title + " · ${names.size}") }
            if (names.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text(tr("Nothing found", "Ничего не найдено"), color = colors.onSurfaceVariant, modifier = Modifier.padding(4.dp))
            }
            items(names.size, key = { "ph-" + names[it] + fill }) { i ->
                val p = BasicIcons.path24(names[i], fill) ?: return@items
                PathTile(p, names[i].replace('-', ' '), tops, names[i]) { place(names[i], p) }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    tr("Phosphor Icons (MIT): ${BasicIcons.count} icons, they work offline.", "Phosphor Icons (MIT): ${BasicIcons.count} иконок, работают без интернета."),
                    style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp, start = 4.dp),
                )
            }
        }
    }
}

/** iOS-style symbols: outline or filled, by category (like the SF Symbols app), searchable in plain words. */
@Composable
private fun IosIconsTab(state: EditorState, query: String, compact: Boolean, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var fill by state::iconFill
    var cat by remember { mutableStateOf(IosSymbolCategory.POPULAR) }
    val swapping = state.iconSwapTarget != null || state.selectedNodes.singleOrNull()?.let { it.type == NodeType.PATH && it.name.isIconLayer() } == true
    val searching = query.isNotBlank()
    val names = remember(query, cat) { if (searching) IosSymbols.search(query) else IosSymbols.byCategory[cat].orEmpty() }
    val tops = rememberIconTops(state, "i")
    fun place(base: String, v: String, p: Path) { state.placeIcon(p, v); tops.used(base); if (compact && !swapping) onClose() }
    Column {
        Row(Modifier.then(app.maket.ui.components.LocalSheetDragArea.current).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                ConnectedToggle(listOf(tr("Outline", "Контур"), tr("Fill", "Заливка")), if (fill) 1 else 0, { fill = it == 1 }, height = 40.dp)
            }
        }
        if (!searching) {
            app.maket.ui.components.LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(IosSymbolCategory.entries.size) { i ->
                    val c = IosSymbolCategory.entries[i]
                    app.maket.ui.components.TonalChip(c == cat, { Haptics.play(Haptic.TICK); cat = c }, label = { Text(c.title, maxLines = 1, softWrap = false) })
                }
            }
        }
        if (swapping) {
            Text(
                tr("Tap an icon to replace the selected one", "Нажмите на иконку, чтобы заменить выбранную"),
                style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        val rows = rememberLazyGridState()
        LazyVerticalGrid(state = rows,
            columns = GridCells.Adaptive(64.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 8.dp).sheetWindow(rows),
        ) {
            if (!searching && cat == IosSymbolCategory.POPULAR) iconTops(tops, { IosSymbols.variant(it, fill) != null }) { name, hold ->
                IosSymbols.variant(name, fill)?.let { v -> IosSymbols.path24(v)?.let { p -> PathTile(p, name, tops, name, hold) { place(name, v, p) } } }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Header(if (searching) tr("Found · ${names.size}", "Найдено · ${names.size}") else cat.title + " · ${names.size}")
            }
            if (names.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text(tr("Nothing found", "Ничего не найдено"), color = colors.onSurfaceVariant, modifier = Modifier.padding(4.dp))
            }
            items(names.size, key = { "ios-" + names[it] + fill }) { i ->
                val base = names[i]
                val v = IosSymbols.variant(base, fill) ?: return@items
                val p = IosSymbols.path24(v) ?: return@items
                PathTile(p, base, tops) { place(base, v, p) }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    tr("iOS-style symbols from Framework7 Icons (MIT), drawn after SF Symbols.", "Символы в стиле iOS — Framework7 Icons (MIT), нарисованы по образцу SF Symbols."),
                    style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp, start = 4.dp),
                )
            }
        }
    }
}

/** One icon in a list: the picture, its name, and (in the library) its star. Holding it does [onHold]; without one, it offers the star. */
@Composable
private fun IconCell(name: String, tops: IconTops?, key: String, onHold: (() -> Unit)?, enabled: Boolean = true, onClick: () -> Unit, picture: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme; val e = app.maket.ui.theme.isExpressive
    var menu by remember { mutableStateOf(false) }
    val hold = onHold ?: if (tops != null) ({ menu = true; Haptics.play(Haptic.LONG_PRESS) }) else null
    Box {
        Column(
            Modifier.fillMaxWidth().clip(if (e) RoundedCornerShape(16.dp) else MaterialTheme.shapes.medium).background(if (e) colors.surfaceContainer else androidx.compose.ui.graphics.Color.Transparent)
                .then(if (hold != null) Modifier.onRightClick { hold() } else Modifier)
                .combinedClickable(enabled = enabled || hold != null, onLongClick = hold) { if (enabled) { Haptics.play(Haptic.CLICK); onClick() } }.padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { picture() }
            Spacer(Modifier.height(4.dp))
            TileLabel(name)
        }
        if (tops != null) StarMark(key in tops, { tops.star(key) }, Modifier.align(Alignment.TopEnd), colors.primary, colors.onSurfaceVariant.copy(alpha = 0.35f), room = 26.dp, size = 15.dp)
        if (menu && tops != null) app.maket.ui.components.DropdownMenu(true, { menu = false }, shape = MaterialTheme.shapes.large) { StarItem(tops, key) { menu = false } }
    }
}

@Composable
private fun PathTile(p: Path, name: String, tops: IconTops? = null, key: String = name, onHold: (() -> Unit)? = null, onClick: () -> Unit) {
    val tint = MaterialTheme.colorScheme.onSurface
    IconCell(name.replace('_', '.'), tops, key, onHold, onClick = onClick) {
        Canvas(Modifier.size(30.dp)) {
            val k = size.width / 24f
            scale(k, k, Offset.Zero) { drawPath(p, tint) }
        }
    }
}

@Composable
private fun MaterialIconsTab(state: EditorState, query: String, compact: Boolean, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    // Like fonts.google.com/icons: a style (Outlined / Rounded / Sharp) and a separate Fill switch
    var family by state::iconFamily
    var fill by state::iconFill
    val scope = rememberCoroutineScope()
    val swapping = state.iconSwapTarget != null || state.selectedNodes.singleOrNull()?.let { it.type == NodeType.PATH && it.name.isIconLayer() } == true
    val q = query.trim().lowercase().replace(" ", "")
    val bundled = BundledIcons.filter { q.isEmpty() || q in it.name.lowercase() }
    val symbolStyle = family
    val symbolFill = fill
    // Bundled icons (Material Icons) have Rounded and Sharp only filled; unfilled = Outlined
    val bundledStyle = if (!fill) 0 else when (family) { 1 -> 2; 2 -> 3; else -> 1 }
    val bundledExact = fill || family == 0
    // Google's categories (like fonts.google.com/icons and the iOS tab): a chip row; searching looks through names
    // and Google's tags across every category
    var cat by remember { mutableStateOf(0) }
    val searching = query.isNotBlank()
    val online = if (MaterialSymbols.state == 2) {
        if (searching) MaterialSymbolIndex.search(query).take(400)
        else MaterialSymbolIndex.categories[cat].names
    } else emptyList()
    // Fetch the full Material Symbols list right away, so every style/fill combination is available
    LaunchedEffect(Unit) { if (MaterialSymbols.state == 0) MaterialSymbols.loadNames() }
    val tops = rememberIconTops(state, "m")
    fun place(name: String, p: Path) { state.placeIcon(p, name); tops.used(name.toSnake()); if (compact && !swapping) onClose() }
    Column {
        Row(Modifier.then(app.maket.ui.components.LocalSheetDragArea.current).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                ConnectedToggle(
                    listOf(tr("Outlined", "Контур"), tr("Rounded", "Скруглённые"), tr("Sharp", "Острые")),
                    family, { family = it }, height = 40.dp,
                )
            }
            Spacer(Modifier.width(8.dp))
            // Fill on/off — a filter chip (a check grows in when on), like the Fill switch on fonts.google.com/icons
            app.maket.ui.components.TonalChip(
                fill, { Haptics.play(Haptic.TICK); fill = !fill },
                label = { Text(tr("Fill", "Заливка"), maxLines = 1, softWrap = false) },
            )
        }
        if (!searching && MaterialSymbols.state == 2) {
            app.maket.ui.components.LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(MaterialSymbolIndex.categories.size) { i ->
                    app.maket.ui.components.TonalChip(i == cat, { Haptics.play(Haptic.TICK); cat = i }, label = { Text(MaterialSymbolIndex.categories[i].title, maxLines = 1, softWrap = false) })
                }
            }
        }
        if (swapping) {
            Text(
                tr("Tap an icon to replace the selected one", "Нажмите на иконку, чтобы заменить выбранную"),
                style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        val rows = rememberLazyGridState()
        LazyVerticalGrid(state = rows,
            columns = GridCells.Adaptive(64.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 8.dp).sheetWindow(rows),
        ) {
            if (!searching && (cat == 0 || MaterialSymbols.state != 2)) iconTops(tops, { true }) { name, hold ->
                SymbolTile(name, symbolStyle, symbolFill, tops, hold) { p -> place(name, p) }
            }
            // Offline icons only when they match the chosen style exactly (or nothing else is available)
            if (bundled.isNotEmpty() && MaterialSymbols.state != 2 && (bundledExact || MaterialSymbols.state == 3)) {
                item(span = { GridItemSpan(maxLineSpan) }) { Header(tr("On this device · ${bundled.size}", "На устройстве · ${bundled.size}")) }
                items(bundled.size, key = { "b-" + bundled[it].name }) { i ->
                    val ic = bundled[i]
                    val v = ic.vector(bundledStyle)
                    IconTile(v, ic.name, tops) { place(ic.name, v.toPath24()) }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(top = 12.dp)) {
                    Header(
                        if (MaterialSymbols.state != 2) tr("All Material Symbols", "Все Material Symbols")
                        else if (searching) tr("Found · ${online.size}", "Найдено · ${online.size}")
                        else MaterialSymbolIndex.categories[cat].title + " · ${online.size}",
                    )
                    when (MaterialSymbols.state) {
                        0, 3 -> {
                            Text(
                                if (MaterialSymbols.state == 3) tr("Couldn't load the list. Check your connection and try again.", "Не удалось загрузить список. Проверьте интернет и попробуйте снова.")
                                else tr("More than 3000 symbols from Google, downloaded as you need them.", "Более 3000 символов от Google — загружаются по мере надобности."),
                                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                            FilledTonalButton(onClick = { scope.launch { MaterialSymbols.state = 0; MaterialSymbols.loadNames() } }) {
                                Icon(Icons.Outlined.CloudDownload, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(tr("Load all symbols", "Загрузить все символы"))
                            }
                        }
                        1 -> Row(verticalAlignment = Alignment.CenterVertically) {
                            app.maket.ui.components.Busy(Modifier, 20.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(tr("Loading the list…", "Загружаю список…"), color = colors.onSurfaceVariant)
                        }
                        else -> if (online.isEmpty()) Text(tr("Nothing found", "Ничего не найдено"), color = colors.onSurfaceVariant)
                    }
                }
            }
            items(online.size, key = { "s-$symbolStyle-$symbolFill-" + online[it] }) { i ->
                val name = online[i]
                SymbolTile(name, symbolStyle, symbolFill, tops) { p -> place(name, p) }
            }
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp, start = 4.dp))
}

@Composable
private fun IconTile(v: ImageVector, name: String, tops: IconTops? = null, onHold: (() -> Unit)? = null, onClick: () -> Unit) {
    IconCell(name.replace(Regex("([a-z0-9])([A-Z])"), "$1 $2").lowercase(), tops, name.toSnake(), onHold, onClick = onClick) {
        Icon(v, name, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun SymbolTile(name: String, style: Int, fill: Boolean, tops: IconTops? = null, onHold: (() -> Unit)? = null, onPick: (Path) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var path by remember(name, style, fill) { mutableStateOf<Path?>(null) }
    var failed by remember(name, style, fill) { mutableStateOf(false) }
    LaunchedEffect(name, style, fill) {
        // (without the net, the app's own drawing of it, if there is one)
        val p = MaterialSymbols.path(name, style, fill) ?: BundledIcons.firstOrNull { it.name.toSnake() == name }?.vector?.invoke(if (!fill) 0 else when (style) { 1 -> 2; 2 -> 3; else -> 1 })?.toPath24()
        if (p == null) failed = true else path = p
    }
    IconCell(name.replace('_', ' '), tops, name, onHold, enabled = path != null, onClick = { path?.let(onPick) }) {
        val p = path
        if (p != null) Canvas(Modifier.fillMaxSize()) {
            val k = size.width / 24f
            scale(k, k, Offset.Zero) { drawPath(p, colors.onSurface) }
        } else if (!failed) {
            // Skeleton while the symbol downloads
            Box(with(app.maket.ui.components.ShimmerScope) { Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(colors.surfaceContainerHighest).shimmerHere() })
        }
    }
}

/**
 * Picks an icon for a component's setting: from the basic pack or the bundled Material ones ([basic] = opens on the basic
 * pack), in any of the pack's styles. [current] is the one it has now: another style changes it at once, the sheet stays.
 */
@Composable
fun IconPickerSheet(basic: Boolean = false, samsung: Boolean = false, current: String? = null, onLook: (String) -> Unit = {}, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    // 0 the basic pack, 1 Material, 2 Samsung's coloured Settings icons (the One UI kit)
    val packs = if (basic) listOf(2, 0, 1) else listOf(0, 1)
    val now = current?.let { iconAndLook(it) }
    var pack by remember {
        mutableStateOf(when {
            now?.first?.startsWith(OneIcons.PREFIX) == true && 2 in packs -> 2
            now?.first?.startsWith(BasicIcons.PREFIX) == true -> 0
            samsung -> 2
            basic && now?.second.let { it != 2 && it != 3 } -> 0
            else -> 1
        })
    }
    // 0 outlined, 1 filled, 2 rounded, 3 sharp; the basic pack has the first two
    var look by remember { mutableStateOf(now?.second ?: 0) }
    val colors = MaterialTheme.colorScheme
    /** The icon's name with its look; the plain name when nothing special is asked of it. */
    fun named(name: String) = if (look == 0 && now?.second == null) name else "$name@$look"
    app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss) {
        val colors = MaterialTheme.colorScheme // (those of the sheet)
        app.maket.ui.components.SheetTitle(tr("Choose an icon", "Выберите иконку"))
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(colors.surfaceContainerHighest).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text(tr("Search icons", "Поиск иконок"), color = colors.onSurfaceVariant)
                androidx.compose.foundation.text.BasicTextField(query, { query = it }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface), cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.primary), modifier = Modifier.fillMaxWidth().takesFocus(computerOnly = true))
            }
        }
        ConnectedToggle(packs.map { when (it) { 0 -> tr("Basic", "Базовые"); 1 -> "Material"; else -> "Samsung" } }, packs.indexOf(pack), { pack = packs[it]; Haptics.play(Haptic.TICK) }, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), height = 40.dp)
        if (pack != 2) {
            val looks = listOf(tr("Outline", "Контур"), tr("Fill", "Заливка")) + if (pack == 1) listOf(tr("Rounded", "Скругл."), tr("Sharp", "Острые")) else emptyList()
            ConnectedToggle(looks, look.coerceAtMost(looks.lastIndex), { l ->
                look = l; Haptics.play(Haptic.TICK)
                // The icon the component has takes the new look right away
                val base = now?.first
                if (base != null && !base.startsWith(OneIcons.PREFIX) && (base.startsWith(BasicIcons.PREFIX) == (pack == 0) || basic && pack == 0 && BasicIcons.forMaterial(base) != null)) onLook("$base@$l")
            }, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp), height = 40.dp)
        }
        if (pack == 2) {
            val q = query.trim().lowercase()
            val icons = OneIcons.all.filter { q.isEmpty() || it.matches(q) }
            val rows = rememberLazyGridState()
            LazyVerticalGrid(state = rows,
                columns = GridCells.Adaptive(76.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f).padding(top = 8.dp).sheetWindow(rows),
            ) {
                items(icons.size, key = { icons[it].key }) { i ->
                    Column(
                        Modifier.clip(RoundedCornerShape(16.dp)).clickable { Haptics.play(Haptic.CLICK); onPick(OneIcons.PREFIX + icons[i].key) }.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        OneIconArt(icons[i], Modifier.size(44.dp))
                        Spacer(Modifier.height(6.dp))
                        TileLabel(icons[i].title)
                    }
                }
            }
            return@FloatingSheet
        }
        if (pack == 0) {
            val names = remember(query) { if (query.isBlank()) (BasicIcons.byCategory(BasicIconCategory.POPULAR) + BasicIcons.all).distinct() else BasicIcons.search(query) }
            val rows = rememberLazyGridState()
            LazyVerticalGrid(state = rows,
                columns = GridCells.Adaptive(64.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f).padding(top = 8.dp).sheetWindow(rows),
            ) {
                items(names.size, key = { names[it] }) { i ->
                    val p = BasicIcons.path24(names[i], look == 1) ?: return@items
                    PathTile(p, names[i].replace('-', ' ')) { look = look.coerceAtMost(1); onPick(named(BasicIcons.PREFIX + names[i])) }
                }
            }
            return@FloatingSheet
        }
        val list = BundledIcons.filter { query.isBlank() || query.trim().lowercase() in it.name.lowercase() }
        val rows = rememberLazyGridState()
        LazyVerticalGrid(state = rows,
            columns = GridCells.Adaptive(56.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f).padding(top = 8.dp).sheetWindow(rows),
        ) {
            items(list.size, key = { list[it].name }) { i ->
                val ic = list[i]
                IconTile(ic.vector(look), ic.name) { onPick(named(ic.name)) }
            }
        }
    }
}


/**
 * An icon's name under its tile: up to two lines, broken only between words ("content copy", "person.crop.circle").
 * The size steps down until the longest word fits on a line, so a word is never split or cut.
 */
@Composable
internal fun TileLabel(text: String) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val base = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    val shown = text.replace(".", ".\u200B")
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 2.dp), contentAlignment = Alignment.TopCenter) {
        val avail = constraints.maxWidth
        val words = text.split(' ', '.')
        val size = remember(text, avail) {
            var fs = base.fontSize.value
            while (fs > 7f) {
                val st = base.copy(fontSize = fs.sp)
                val widest = words.maxOf { w -> measurer.measure(w, st).size.width }
                val lines = measurer.measure(shown, st, constraints = androidx.compose.ui.unit.Constraints(maxWidth = avail)).lineCount
                if (widest <= avail && lines <= 2) break
                fs -= 0.5f
            }
            fs
        }
        Text(shown, style = base.copy(fontSize = size.sp, lineHeight = (size * 1.25f).sp), maxLines = 2, minLines = 2, overflow = TextOverflow.Clip)
    }
}
