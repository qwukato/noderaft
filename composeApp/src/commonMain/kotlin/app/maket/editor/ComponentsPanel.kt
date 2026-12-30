// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import app.maket.ui.components.onRightClick
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import app.maket.ui.components.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import app.maket.ui.components.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import app.maket.ui.components.DropdownMenu
import app.maket.ui.components.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.maket.model.Node
import app.maket.model.normalized
import app.maket.model.unionBounds
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.components.RenameDialog
import app.maket.ui.icons.MaketIcons
import app.maket.ui.pressScale
import app.maket.ui.tr
import kotlinx.coroutines.launch
import kotlin.math.min

/** Light canvas the previews sit on — components are shown in their real (light) colours in any theme. */
private val PreviewBg = Color(0xFFF7F2FA)

/**
 * Component library: Material 3 components built from real layers (frames with auto layout, text, vectors),
 * plus components saved from this file. Tap a card to drop it in the middle of the view.
 */
@Composable
fun ComponentsPanel(state: EditorState, compact: Boolean, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<LibCategory?>(null) }
    val measurer = rememberTextMeasurer()

    // Phone: a floating card that becomes a full sheet as you pull it (or scroll it) up; one animation drives it
    val sheet = app.maket.ui.components.rememberMorphSheetState(onClose)
    val close: () -> Unit = if (compact) ({ sheet.close() }) else onClose
    val density = LocalDensity.current
    val top = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val maxH = with(density) { state.canvasSize.height.toDp() }
    @Composable
    fun ColumnScope.body(dragMod: Modifier) {
            // Header, search and tabs: buttons, but also a place to pull the sheet up or down from
            Column(Modifier.then(app.maket.ui.components.LocalSheetDragArea.current)) {
            // The header pulls the sheet, as its handle does
            Row(Modifier.fillMaxWidth().then(dragMod).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                // Expressive: the library's mark in a cookie; Material 3: the sheet's title stands alone
                if (app.maket.ui.theme.isExpressive) {
                    app.maket.ui.components.ShapeAvatar(app.maket.ui.components.UiShapes.FabCookie, colors.primaryContainer, false) {
                        Icon(MaketIcons.Components, null, Modifier.size(22.dp), tint = colors.onPrimaryContainer)
                    }
                    Spacer(Modifier.width(12.dp))
                } else Spacer(Modifier.width(8.dp))
                // The sheet's title; Expressive sets it in the emphasized (heavier, larger) style
                Text(
                    tr("Library", "Библиотека"),
                    style = if (app.maket.ui.theme.isExpressive) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                // The kit (Material 3 or iOS 26) for components and icons: one menu button in the header, not another row
                Box {
                    var kitMenu by remember { mutableStateOf(false) }
                    androidx.compose.material3.AssistChip(
                        onClick = { kitMenu = true },
                        label = { Text(kitNames[state.libraryKit]) },
                        trailingIcon = { Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(18.dp)) },
                        shape = if (app.maket.ui.theme.isExpressive) CircleShape else RoundedCornerShape(8.dp),
                        // Expressive: a filled tonal pill instead of an outlined chip
                        colors = if (app.maket.ui.theme.isExpressive) androidx.compose.material3.AssistChipDefaults.assistChipColors(
                            containerColor = colors.secondaryContainer, labelColor = colors.onSecondaryContainer, trailingIconContentColor = colors.onSecondaryContainer,
                        ) else androidx.compose.material3.AssistChipDefaults.assistChipColors(),
                        border = if (app.maket.ui.theme.isExpressive) null else androidx.compose.material3.AssistChipDefaults.assistChipBorder(enabled = true),
                    )
                    app.maket.ui.components.DropdownMenu(kitMenu, { kitMenu = false }) {
                        kitNames.forEachIndexed { kit, name ->
                            app.maket.ui.components.DropdownMenuItem(
                                text = { Text(name) },
                                leadingIcon = { if (state.libraryKit == kit) Icon(Icons.Outlined.Check, null) else Spacer(Modifier.size(24.dp)) },
                                onClick = { kitMenu = false; if (state.libraryKit != kit) { state.libraryKit = kit; state.iconKit = null; category = null; Haptics.play(Haptic.TICK) } },
                            )
                        }
                    }
                }
                // On the phone the sheet has its handle (swipe down closes); the cross is for the desktop panel only
                if (!compact) app.maket.ui.components.Tip(tr("Close", "Закрыть")) { IconButton(onClick = close) { Icon(Icons.Outlined.Close, tr("Close", "Закрыть")) } }
            }
            Spacer(Modifier.height(12.dp))
            // Search
            SearchPill(query, { query = it }, Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(12.dp))
            // Source: components · shapes · icons · this file
            val mine = state.document.components.size + state.mainComponents().size + MyIcons.list.size
            // M3: primary tabs with a gliding underline. Expressive: label pills on a tonal track
            app.maket.ui.components.SheetTabs(
                listOf(tr("Components", "Компоненты"), tr("Shapes", "Фигуры"), tr("Icons", "Иконки"), tr("Mine", "Мои")),
                state.libraryTab, { state.libraryTab = it }, badge = { if (it == 3) mine else 0 },
            )
            if (app.maket.ui.theme.isExpressive) Spacer(Modifier.height(4.dp))
            }
            AnimatedContent(
                targetState = state.libraryTab,
                // Material 3: fade through (out quickly, in with a slight grow). Expressive: the page slides toward
                // the chosen tab on the spatial spring as it fades
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    if (app.maket.ui.Motion.expressive)
                        (fadeIn(Motion.effects()) + androidx.compose.animation.slideInHorizontally(Motion.intOffsetSpatial) { it / 5 * dir })
                            .togetherWith(fadeOut(Motion.fastEffects()) + androidx.compose.animation.slideOutHorizontally(Motion.intOffsetSpatial) { -it / 5 * dir })
                    else (fadeIn(androidx.compose.animation.core.tween(210, delayMillis = 90)) + androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(210, delayMillis = 90), initialScale = 0.92f))
                        .togetherWith(fadeOut(androidx.compose.animation.core.tween(90)))
                },
                label = "lib-tab",
                modifier = Modifier.weight(1f),
            ) { t ->
                when (t) {
                    0 -> LibraryGrid(state, query, category, { category = it }, compact, onClose, measurer)
                    1 -> ShapesGrid(state, query, compact, onClose, measurer)
                    2 -> IconsTab(state, query, compact, onClose = onClose)
                    else -> Column {
                        // What is one's own: components of this file, icons of every file
                        androidx.compose.runtime.LaunchedEffect(Unit) { MyIcons.load() }
                        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                            app.maket.ui.components.ConnectedToggle(listOf(tr("Components", "Компоненты"), tr("Icons", "Иконки")), if (state.myIconsShown) 1 else 0, { state.myIconsShown = it == 1; Haptics.play(Haptic.TICK) }, height = 40.dp)
                        }
                        if (state.myIconsShown) MyIconsTab(state, query, compact, onClose) else SavedGrid(state, query, compact, onClose, measurer)
                    }
                }
            }
    }
    if (compact && maxH > 0.dp) {
        app.maket.ui.components.MorphSheetSurface(sheet, maxH, modifier, topGap = top + 8.dp) { drag -> body(drag) }
    } else {
        Surface(modifier = modifier, shape = app.maket.ui.theme.rounded(28.dp, 16.dp), color = colors.surfaceContainerLow, shadowElevation = if (app.maket.ui.theme.isExpressive) 8.dp else 3.dp) {
            Column {
                Spacer(Modifier.height(12.dp))
                body(Modifier)
            }
        }
    }
}

@Composable
private fun SearchPill(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val e = app.maket.ui.theme.isExpressive
    Row(
        // M3 search bar: a 56 dp full pill filled a tone above the sheet, 24 dp leading icon 16 dp in, 16 dp to the
        // text. Expressive: 48 dp on the highest tone
        modifier.fillMaxWidth().height(if (e) 48.dp else 56.dp).clip(CircleShape)
            .background(if (e) colors.surfaceContainerHighest else app.maket.ui.theme.fillColor()).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, null, Modifier.size(if (e) 20.dp else 24.dp), tint = colors.onSurfaceVariant)
        Spacer(Modifier.width(if (e) 12.dp else 16.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(tr("Search", "Поиск"), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) app.maket.ui.components.Tip(tr("Clear", "Очистить")) { IconButton(onClick = { onChange("") }) { Icon(Icons.Outlined.Close, tr("Clear", "Очистить"), Modifier.size(20.dp)) } }
    }
}

private fun matches(q: String, vararg texts: String): Boolean {
    if (q.isBlank()) return true
    val needle = q.trim().lowercase()
    return texts.any { it.lowercase().contains(needle) }
}

@Composable
private fun LibraryGrid(
    state: EditorState,
    query: String,
    category: LibCategory?,
    onCategory: (LibCategory?) -> Unit,
    compact: Boolean,
    onClose: () -> Unit,
    measurer: androidx.compose.ui.text.TextMeasurer,
) {
    val colors = MaterialTheme.colorScheme
    val kit = state.libraryKit
    val ios = kit == 1
    // iOS parts are set in SF Pro: make sure something close to it is here before they are placed
    androidx.compose.runtime.LaunchedEffect(ios) { if (ios) runCatching { IosFonts.ensure() } }
    var colorsSheet by remember { mutableStateOf(false) }
    if (colorsSheet) FileColorsSheet(state) { colorsSheet = false }
    Column {
        Spacer(Modifier.height(4.dp))
        // Category filter
        val listState = rememberLazyListState()
        val fs by androidx.compose.animation.core.animateFloatAsState(if (listState.canScrollBackward) 1f else 0f, Motion.effects(), label = "fs")
        val fe by androidx.compose.animation.core.animateFloatAsState(if (listState.canScrollForward) 1f else 0f, Motion.effects(), label = "fe")
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().then(app.maket.ui.components.LocalSheetDragArea.current).fadingEdges(fs, fe, 24.dp),
        ) {
            item {
                app.maket.ui.components.TonalChip(selected = category == null, onClick = { onCategory(null); Haptics.play(Haptic.TICK) }, label = { Text(tr("All", "Все")) })
            }
            val cats = LibCategory.entries.filter { it.kit == kit }
            items(cats.size) { i ->
                val c = cats[i]
                app.maket.ui.components.TonalChip(selected = category == c, onClick = { onCategory(if (category == c) null else c); Haptics.play(Haptic.TICK) }, label = { Text(c.title) })
            }
        }
        // Searching looks through every kit; browsing shows the chosen one
        val source = if (query.isNotBlank()) AllLibrary else when (kit) { 1 -> IosLibrary; 2 -> OneUiLibrary; else -> M3Library }
        val items = source.filter { (category == null || it.category == category) && matches(query, it.title(), it.note(), it.category.title) }
        if (items.isEmpty()) {
            EmptyNote(tr("Nothing found", "Ничего не найдено"), tr("Try another word or category.", "Попробуйте другое слово или категорию."))
            return@Column
        }
        val grouped = items.groupBy { it.category }.entries.sortedBy { it.key.ordinal }.associate { it.key to it.value }
        val gridState = rememberLazyGridState()
        val fav = state.settings.favorites
        fun star(key: String) {
            Haptics.play(Haptic.TICK)
            state.changeSettings { s -> s.copy(favorites = if (key in s.favorites) s.favorites - key else s.favorites + key) }
        }
        // (the recent row is as it was when the library opened: it doesn't move under the finger)
        var recent by remember(kit) { mutableStateOf(state.settings.recents) }
        fun forget(keys: Set<String>) {
            recent = recent.filter { it !in keys }
            state.changeSettings { s -> s.copy(recents = s.recents.filter { it !in keys }) }
        }
        val tops = remember(fav, recent, kit) {
            val here = source.associateBy { it.key }
            val stars = fav.mapNotNull { here[it] }
            listOf("fav" to stars, "recent" to recent.mapNotNull { here[it] }.filter { it !in stars }.take(4))
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(152.dp),
            state = gridState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            // The file's Material colours (its colors.xml): one row of schemes above the components
            if (kit == 0 && query.isBlank()) item(key = "scheme", span = { GridItemSpan(maxLineSpan) }) {
                FileColorsRow(state) { colorsSheet = true }
            }
            // On top, while nothing is searched for: the starred ones and the last ones placed
            if (category == null && query.isBlank()) for ((title, picked) in tops) if (picked.isNotEmpty()) {
                item(key = "h-$title", span = { GridItemSpan(maxLineSpan) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (title == "fav") tr("Favourites", "Избранное") else tr("Recent", "Недавние"), style = MaterialTheme.typography.titleSmall, color = colors.primary, modifier = Modifier.weight(1f).padding(top = 8.dp, start = 4.dp).animateItem())
                        // (all of this kit's, not only the four on view)
                        if (title == "recent") androidx.compose.material3.TextButton(onClick = { Haptics.play(Haptic.CONFIRM); forget(source.mapTo(HashSet()) { it.key }) }) { Text(tr("Clear", "Очистить")) }
                    }
                }
                items(picked.size, key = { title + picked[it].key }) { i ->
                    val entry = picked[i]
                    val nodes = remember(entry.key, DesignColors.roles) { prepare(entry.build(Offset.Zero).themed(), measurer) }
                    var menu by remember { mutableStateOf(false) }
                    Box(Modifier.animateItem()) {
                        ComponentTile(
                            entry.title(), entry.note(), nodes, measurer, star = entry.key in fav, onStar = { star(entry.key) },
                            onClick = { state.insertLibraryItem(entry); if (compact) onClose() },
                            onLongClick = { menu = true; Haptics.play(Haptic.LONG_PRESS) },
                        )
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = MaterialTheme.shapes.large) {
                            if (title == "fav") DropdownMenuItem(text = { Text(tr("Remove from favourites", "Убрать из избранного")) }, leadingIcon = { Icon(Icons.Outlined.StarBorder, null) }, onClick = { menu = false; star(entry.key) })
                            else {
                                DropdownMenuItem(text = { Text(tr("Add to favourites", "В избранное")) }, leadingIcon = { Icon(Icons.Outlined.StarBorder, null) }, onClick = { menu = false; star(entry.key) })
                                DropdownMenuItem(text = { Text(tr("Remove from recent", "Убрать из недавних")) }, leadingIcon = { Icon(Icons.Outlined.Close, null) }, onClick = { menu = false; Haptics.play(Haptic.TICK); forget(setOf(entry.key)) })
                            }
                        }
                    }
                }
            }
            grouped.forEach { (cat, list) ->
                if (category == null) {
                    item(key = "h-${cat.name}", span = { GridItemSpan(maxLineSpan) }) {
                        Text(cat.title, style = MaterialTheme.typography.titleSmall, color = colors.primary, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
                    }
                }
                items(list.size, key = { list[it].key }) { i ->
                    val entry = list[i]
                    val nodes = remember(entry.key, DesignColors.roles) { prepare(entry.build(Offset.Zero).themed(), measurer) }
                    ComponentTile(entry.title(), entry.note(), nodes, measurer, star = entry.key in fav, onStar = { star(entry.key) }, onClick = {
                        state.insertLibraryItem(entry)
                        if (compact) onClose()
                    })
                }
            }
        }
    }
}

@Composable
private fun SavedGrid(state: EditorState, query: String, compact: Boolean, onClose: () -> Unit, measurer: androidx.compose.ui.text.TextMeasurer) {
    // Live main components (Figma's local components) first, then selections saved as copies by older versions
    val mains = remember(state.document) { state.mainComponents() }.filter { matches(query, it.name) }
    val comps = state.document.components.filter { matches(query, it.name) }
    val nothingYet = state.document.components.isEmpty() && state.mainComponents().isEmpty()
    if (nothingYet) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(72.dp).clip(app.maket.ui.theme.rounded(24.dp, 16.dp)).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                Icon(MaketIcons.Components, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Text(tr("Make your own components", "Создавайте свои компоненты"), style = MaterialTheme.typography.titleMedium)
            Text(
                tr(
                    "Select layers and make a component: its instances follow every change to it. Add variants for states and make them interactive in Prototype.",
                    "Выделите слои и создайте компонент: его экземпляры следуют за всеми изменениями. Добавьте варианты для состояний и оживите их в «Прототипе».",
                ),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            FilledTonalButton(onClick = { state.createComponent() }, enabled = state.selection.isNotEmpty()) {
                Icon(MaketIcons.Components, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Create component", "Создать компонент"))
            }
        }
        return
    }
    Column {
        if (state.selection.isNotEmpty()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                FilledTonalButton(onClick = { state.createComponent() }, modifier = Modifier.fillMaxWidth()) {
                    Icon(MaketIcons.Components, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Create component from selection", "Создать компонент из выделения"))
                }
            }
        } else Spacer(Modifier.height(8.dp))
        if (comps.isEmpty() && mains.isEmpty()) {
            EmptyNote(tr("Nothing found", "Ничего не найдено"), tr("Try another word.", "Попробуйте другое слово."))
            return@Column
        }
        var renaming by remember { mutableStateOf<String?>(null) }
        LazyVerticalGrid(state = rememberLazyGridState(),
            columns = GridCells.Adaptive(152.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(mains.size, key = { "m" + mains[it].id }) { i ->
                val m = mains[i]
                val all = remember(state.document) { state.document.allNodes().toList() }
                val shown = if (m.isComponentSet) all.variantsOf(m.id).firstOrNull() ?: m else m
                val nodes = remember(shown, state.document) {
                    val sub = all.subtreeOf(shown.id)
                    prepare(sub.map { it.copy(x = it.x - shown.x, y = it.y - shown.y, parentId = if (it.id == shown.id) null else it.parentId, rotation = if (it.id == shown.id) 0f else it.rotation) }, measurer)
                }
                val note = if (m.isComponentSet) tr("Variants: ${all.variantsOf(m.id).size}", "Вариантов: ${all.variantsOf(m.id).size}") else "${m.w.toInt()} × ${m.h.toInt()}"
                ComponentTile(
                    m.name, note, nodes, measurer,
                    onClick = {
                        state.insertInstance(m.id)
                        state.toast(tr("${m.name} added", "Добавлено: ${m.name}"))
                        if (compact) onClose()
                    },
                    onLongClick = { Haptics.play(Haptic.LONG_PRESS) },
                )
            }
            items(comps.size, key = { comps[it].id }) { i ->
                val c = comps[i]
                val nodes = remember(c.id, c.nodes) { prepare(c.nodes, measurer) }
                var menu by remember { mutableStateOf(false) }
                Box {
                    ComponentTile(
                        c.name, "${c.w.toInt()} × ${c.h.toInt()}", nodes, measurer,
                        onClick = {
                            state.insertSavedComponent(c)
                            state.toast(tr("${c.name} added", "Добавлено: ${c.name}"))
                            if (compact) onClose()
                        },
                        onLongClick = { menu = true; Haptics.play(Haptic.LONG_PRESS) },
                    )
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = MaterialTheme.shapes.large) {
                        DropdownMenuItem(text = { Text(tr("Rename", "Переименовать")) }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { menu = false; renaming = c.id })
                        DropdownMenuItem(text = { Text(tr("Delete", "Удалить")) }, leadingIcon = { Icon(Icons.Outlined.Delete, null) }, onClick = { menu = false; state.deleteSavedComponent(c.id) })
                    }
                }
            }
        }
        renaming?.let { id ->
            val c = state.document.components.firstOrNull { it.id == id }
            if (c != null) {
                RenameDialog(
                    title = tr("Rename component", "Переименовать компонент"),
                    initial = c.name,
                    onDismiss = { renaming = null },
                    onConfirm = { state.renameSavedComponent(id, it); renaming = null },
                )
            } else renaming = null
        }
    }
}

@Composable
private fun EmptyNote(title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.Search, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun prepare(raw: List<Node>, measurer: androidx.compose.ui.text.TextMeasurer): List<Node> =
    fitTextNodes(raw, measurer).normalized()

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ComponentTile(
    title: String,
    note: String,
    nodes: List<Node>,
    measurer: androidx.compose.ui.text.TextMeasurer,
    star: Boolean = false,
    onStar: (() -> Unit)? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val cache = remember { ImageCache() }
    Column(
        Modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.96f)
            .then(libraryTile(interaction))
            .then(if (onLongClick != null) Modifier.then(Modifier.onRightClick { onLongClick() } ) else Modifier)
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(),
                onClick = { Haptics.play(Haptic.CLICK); onClick() },
                onLongClick = onLongClick,
            )
            .padding(6.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(if (app.maket.ui.theme.isExpressive) 14.dp else 8.dp)).background(PreviewBg)) {
            Canvas(Modifier.fillMaxSize()) {
                val roots = nodes.filter { r -> nodes.none { it.id == r.parentId } }
                val b = unionBounds(roots) ?: return@Canvas
                val pad = 14.dp.toPx()
                val s = min(min((size.width - pad * 2) / b.width.coerceAtLeast(1f), (size.height - pad * 2) / b.height.coerceAtLeast(1f)), 1.6f * density)
                val tree = buildTree(nodes)
                val env = RenderEnv(measurer, emptyMap(), cache, background = PreviewBg, pixelScale = s)
                translate((size.width - b.width * s) / 2f, (size.height - b.height * s) / 2f) {
                    scale(s, s, Offset.Zero) {
                        translate(-b.left, -b.top) {
                            drawNodes(roots, tree, env)
                        }
                    }
                }
            }
            // The star stays out of the way: a faint outline until it is given
            if (onStar != null) {
                val tint by androidx.compose.animation.animateColorAsState(if (star) Color(0xFF6750A4) else Color(0x5949454F), Motion.effects(), label = "star")
                val grow by androidx.compose.animation.core.animateFloatAsState(if (star) 1f else 0.86f, Motion.fastSpatial(), label = "starSize")
                Box(
                    Modifier.align(Alignment.TopEnd).size(40.dp).clip(CircleShape).combinedClickable(onClick = onStar, onLongClick = null),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (star) Icons.Filled.Star else Icons.Outlined.StarBorder, if (star) tr("Remove from favourites", "Убрать из избранного") else tr("Add to favourites", "В избранное"),
                        Modifier.size(20.dp).graphicsLayer { scaleX = grow; scaleY = grow }, tint = tint,
                    )
                }
            }
        }
        Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 6.dp)) {
            // Two lines each: long (Russian) names wrap instead of being cut
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(note, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ShapesGrid(state: EditorState, query: String, compact: Boolean, onClose: () -> Unit, measurer: androidx.compose.ui.text.TextMeasurer) {
    val kit = state.libraryKit
    // Browsing shows the chosen style's shapes; searching looks through all of them
    val list = (if (query.isBlank()) shapesOf(kit) else ExpressiveShapes + IosShapes + OneUiShapes).filter { matches(query, it.title(), it.key) }
    if (list.isEmpty()) {
        EmptyNote(tr("Nothing found", "Ничего не найдено"), tr("Try another word.", "Попробуйте другое слово."))
        return
    }
    LazyVerticalGrid(state = rememberLazyGridState(),
        columns = GridCells.Adaptive(100.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                when (kit) {
                    1 -> tr("What iOS is built of: continuous corners, capsules, the island, widgets, bubbles. Corners stay editable.", "Из чего собрана iOS: плавные углы, капсулы, остров, виджеты, сообщения. Углы можно менять.")
                    2 -> tr("One UI: the app icon, widget outlines and quick panel tiles. Corners stay editable.", "One UI: иконка приложения, формы виджетов и плитки шторки. Углы можно менять.")
                    else -> tr("The 35 Material 3 Expressive shapes, built from Google's own definitions. They land as vector paths you can edit point by point.", "35 фигур Material 3 Expressive по определениям Google. Вставляются как векторы — их можно править по точкам.")
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
        items(list.size, key = { list[it].key }) { i ->
            val sh = list[i]
            val nodes = remember(sh.key, DesignColors.roles) { listOf(sh.build(100f)).themed() }
            ShapeTile(sh.title(), nodes, measurer) {
                state.insertNodes(listOf(sh.build(160f)), sh.title())
                state.toast(tr("${sh.title()} added", "Добавлено: ${sh.title()}"))
                if (compact) onClose()
            }
        }
    }
}

@Composable
private fun ShapeTile(title: String, nodes: List<Node>, measurer: androidx.compose.ui.text.TextMeasurer, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val cache = remember { ImageCache() }
    Column(
        Modifier
            .pressScale(interaction, 0.94f)
            .then(libraryTile(interaction))
            .combinedClickable(interactionSource = interaction, indication = ripple(), onClick = { Haptics.play(Haptic.CLICK); onClick() })
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.fillMaxWidth().height(72.dp)) {
            val b = unionBounds(nodes) ?: return@Canvas
            val s = min(size.width / b.width, size.height / b.height) * 0.86f
            val tree = buildTree(nodes)
            val env = RenderEnv(measurer, emptyMap(), cache, pixelScale = s)
            translate((size.width - b.width * s) / 2f, (size.height - b.height * s) / 2f) {
                scale(s, s, Offset.Zero) {
                    translate(-b.left, -b.top) { nodes.forEach { drawNode(it, tree, env) } }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        // Two lines are always kept, so the tiles of a row are equally tall
        Box(Modifier.heightIn(min = 34.dp), contentAlignment = Alignment.Center) {
            Text(title, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, color = colors.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

/**
 * A library tile's container. Material 3: an outlined card (12 dp). Expressive: a tonal card that rounds out while
 * pressed (shape morph on the fast spatial spring).
 */
@Composable
private fun libraryTile(interaction: MutableInteractionSource): Modifier {
    val colors = MaterialTheme.colorScheme
    if (!app.maket.ui.theme.isExpressive) {
        // Material 3: a filled card
        return Modifier.clip(MaterialTheme.shapes.medium).background(app.maket.ui.theme.fillColor())
    }
    val pressed by interaction.collectIsPressedAsState()
    val r by androidx.compose.animation.core.animateDpAsState(if (pressed) 32.dp else 20.dp, Motion.fastSpatial(), label = "tile")
    return Modifier.clip(RoundedCornerShape(r)).background(colors.surfaceContainer)
}

/** Just the drawing of a component, fitted into its box (used by compact tiles). */
@Composable
internal fun ComponentPreview(nodes: List<Node>, measurer: androidx.compose.ui.text.TextMeasurer, modifier: Modifier = Modifier, maxScale: Float = 1.2f, room: androidx.compose.ui.unit.Dp = 10.dp, images: Map<String, String> = emptyMap()) {
    val cache = remember { ImageCache() }
    Canvas(modifier) {
        val roots = nodes.filter { r -> nodes.none { it.id == r.parentId } }
        val b = unionBounds(roots) ?: return@Canvas
        val pad = room.toPx()
        val s = min(min((size.width - pad * 2) / b.width.coerceAtLeast(1f), (size.height - pad * 2) / b.height.coerceAtLeast(1f)), maxScale * density)
        val tree = buildTree(nodes)
        val env = RenderEnv(measurer, images, cache, background = PreviewBg, pixelScale = s)
        translate((size.width - b.width * s) / 2f, (size.height - b.height * s) / 2f) {
            scale(s, s, Offset.Zero) { translate(-b.left, -b.top) { drawNodes(roots, tree, env) } }
        }
    }
}

/** The library's kits, in the order of [EditorState.libraryKit]. */
private val kitNames = listOf("Material 3", "iOS 26", "One UI")
