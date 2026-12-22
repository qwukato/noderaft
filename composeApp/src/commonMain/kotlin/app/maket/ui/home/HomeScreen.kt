// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.ui.home

import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoStories
import app.maket.model.seesBackdrop
import app.maket.ui.components.onRightClick
import app.maket.ui.components.wheelHorizontal
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.foundation.border
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.NavigationBarItem
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.indication
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Home
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.automirrored.outlined.MenuOpen
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import app.maket.ui.components.DropdownMenu
import app.maket.ui.components.DropdownMenuItem
import app.maket.ui.components.slideTarget
import app.maket.ui.components.slideToMenu
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.CropPortrait
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds
import kotlin.math.roundToInt
import app.maket.ui.theme.card
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.maket.data.Repository
import app.maket.editor.ImageCache
import app.maket.editor.RenderEnv
import app.maket.editor.buildTree
import app.maket.editor.drawNodes
import app.maket.editor.drawNode
import app.maket.editor.toColor
import app.maket.model.DocTemplate
import app.maket.model.DocTemplates
import app.maket.model.Document
import app.maket.model.DocumentMeta
import app.maket.model.TemplateKind
import app.maket.model.unionBounds
import app.maket.platform.PlatformBackHandler
import app.maket.platform.nowMillis
import app.maket.ui.Haptic
import app.maket.ui.Haptics
import app.maket.ui.Motion
import app.maket.ui.components.ConfirmDialog
import app.maket.ui.components.RenameDialog
import app.maket.ui.pressScale
import app.maket.ui.components.shimmer
import app.maket.ui.theme.MaketLogo
import app.maket.ui.theme.MaketMark
import app.maket.ui.tr
import kotlin.math.min

private enum class SortMode { RECENT, NAME }

@Composable
fun HomeScreen(
    docs: List<DocumentMeta>,
    loaded: Boolean,
    onOpen: (String) -> Unit,
    onCreate: (DocTemplate) -> Unit,
    onOpenExample: () -> Unit,
    onRename: (String, String) -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit,
    settings: app.maket.data.AppSettings,
    onSettingsChange: (app.maket.data.AppSettings) -> Unit,
    onFilesChanged: () -> Unit = {},
    /** The file being opened: its card shimmers (skeleton) until the editor is up. */
    opening: String? = null,
) {
    var trash by remember { mutableStateOf(false) }
    var nearby by remember { mutableStateOf("nearby" in app.maket.StartAt) }
    if (nearby) NearbySheet(onDismiss = { nearby = false }, onFilesChanged = onFilesChanged)
    app.maket.editor.FullScreenPage(trash, onBack = { trash = false }) { TrashScreen(onBack = { trash = false }, onChanged = onFilesChanged) }
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(if ("resources" in app.maket.StartAt) 1 else if ("settings" in app.maket.StartAt) 2 else 0) }
    app.maket.platform.PlatformBackHandler(tab != 0) { tab = 0 }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var creating by remember { mutableStateOf(false) }
    // M3 Expressive: the FAB opens a FAB menu of templates instead of the chooser sheet
    var fabMenu by remember { mutableStateOf(false) }
    app.maket.platform.PlatformBackHandler(fabMenu) { fabMenu = false }
    var searching by remember { mutableStateOf(false) }
    var sort by remember { mutableStateOf(SortMode.RECENT) }
    var renaming by remember { mutableStateOf<DocumentMeta?>(null) }
    var deleting by remember { mutableStateOf<DocumentMeta?>(null) }
    // Multi-select: long-press a file (or ⋮ → Select), then tap to add more
    var selecting by remember { mutableStateOf(false) }
    val picked = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var deletingMany by remember { mutableStateOf(false) }
    fun endSelect() { selecting = false; picked.clear() }
    app.maket.platform.PlatformBackHandler(selecting) { endSelect() }
    LaunchedEffect(docs) { picked.retainAll(docs.map { it.id }.toSet()) }
    val thumbs = remember { mutableStateMapOf<String, Document?>() }
    val grid = rememberLazyGridState()
    val sorted = when (sort) {
        SortMode.RECENT -> docs.sortedByDescending { it.updatedAt }
        SortMode.NAME -> docs.sortedBy { it.name.lowercase() }
    }

    // The FAB folds when you scroll down and opens when you scroll back up (or reach the top) —
    // by direction, so it never flickers at a threshold
    var fabExpanded by remember { mutableStateOf(true) }
    val fabScroll = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (available.y < -6f) fabExpanded = false
                else if (available.y > 6f) fabExpanded = true
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    LaunchedEffect(grid) {
        androidx.compose.runtime.snapshotFlow { grid.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset < 24 }
            .collect { if (it) fabExpanded = true }
    }
    // A new design (or a new tab) never starts with the bars hidden
    val expressiveNow = app.maket.ui.theme.isExpressive
    LaunchedEffect(expressiveNow) { fabExpanded = true }
    // Material 3: which home view — your files or templates (tabs under the search bar)
    var homeView by remember { mutableStateOf(0) }
    // Material 3: the search bar scrolls away with the content and comes back on the way up (enter-always)
    val searchScroll = TopAppBarDefaults.enterAlwaysScrollBehavior()
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    val wide = maxWidth >= 600.dp
    Row(Modifier.fillMaxSize()) {
    if (wide) HomeRail(tab, { tab = it }) { Haptics.play(Haptic.CLICK); creating = true }
    Scaffold(
        modifier = Modifier.weight(1f),
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        // Expressive: the navigation bar slides away while the list scrolls down and comes back on the way up
        // (M3 Expressive "hide on scroll"); Material 3 keeps it in place
        bottomBar = {
            if (!wide) androidx.compose.animation.AnimatedVisibility(
                fabExpanded || !app.maket.ui.theme.isExpressive,
                enter = androidx.compose.animation.expandVertically(Motion.intSizeSmooth, expandFrom = Alignment.Top) + fadeIn(Motion.effects()),
                exit = androidx.compose.animation.shrinkVertically(Motion.intSizeSmooth, shrinkTowards = Alignment.Top) + fadeOut(Motion.effects()),
            ) { HomeNavBar(tab) { tab = it } }
        },
        floatingActionButton = {
            val expressiveUi = app.maket.ui.theme.isExpressive
            HomeFab(
                tab == 0 && !wide && !selecting, fabExpanded && !(expressiveUi && docs.isEmpty()), menuOpen = false,
                onPick = { fabMenu = false; onCreate(it) },
                onMore = { fabMenu = false; creating = true },
            ) {
                // One tap opens the new-design sheet in both designs (the popup menu swallowed taps in M3 Expressive)
                Haptics.play(Haptic.CLICK); fabMenu = false; creating = true
            }
        },
    ) { outer ->
    androidx.compose.animation.AnimatedContent(
        targetState = tab,
        transitionSpec = {
            // M3 "fade through" between destinations
            // Pure fade: scaling made the big titles shimmer as text re-snapped to pixels
            // Expressive adds a small rise on the spatial spring as the new destination fades in
            if (Motion.expressive)
                (fadeIn(androidx.compose.animation.core.tween(220, delayMillis = 60)) + androidx.compose.animation.slideInVertically(Motion.intOffsetSpatial) { it / 24 })
                    .togetherWith(fadeOut(androidx.compose.animation.core.tween(90)))
            else fadeIn(androidx.compose.animation.core.tween(220, delayMillis = 80))
                .togetherWith(fadeOut(androidx.compose.animation.core.tween(90)))
        },
        label = "home-tabs",
        modifier = Modifier.fillMaxSize(),
    ) { t ->
    when (t) {
    1 -> ResourcesTab(bottom = outer.calculateBottomPadding(), onCreate = onCreate)
    2 -> app.maket.ui.settings.SettingsScreen(settings, onSettingsChange, onBack = null, bottomPadding = outer.calculateBottomPadding())
    else ->
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            // Expressive: the big title collapses; Material 3: the search bar hides on scroll (its own behaviour —
            // the collapsing-title one, with no bar to collapse, used to swallow the first scroll)
            modifier = Modifier.nestedScroll(fabScroll).nestedScroll(scroll.nestedScrollConnection),
            containerColor = app.maket.ui.theme.pageColor(),
            // Same Pixel header as Settings: the big title slides up into the bar as you scroll
            topBar = {
                // Material 3: a search app bar on top (the M3 search bar, 56 dp pill on surface container high,
                // as current Google apps open) with the overflow beside it; Expressive keeps the big collapsing title
                // Material 3: the same large collapsing app bar as Settings (title "Noderaft", actions), with the
                // Files / Templates tabs pinned under it; Expressive: the big title alone
                if (!app.maket.ui.theme.isExpressive) Column(Modifier.background(app.maket.ui.theme.pageColor())) {
                    var overflow by remember { mutableStateOf(false) }
                    app.maket.ui.components.PixelTopBar("Noderaft", null, scroll) {
                        app.maket.ui.components.Tip(tr("Search files", "Поиск файлов")) { IconButton(onClick = { searching = true }) { Icon(Icons.Outlined.Search, tr("Search files", "Поиск файлов")) } }
                        app.maket.ui.components.Tip(tr("Phone ⇄ Computer", "Телефон ⇄ Компьютер")) {
                            IconButton(onClick = { Haptics.play(Haptic.TICK); nearby = true }) { Icon(Icons.Outlined.Devices, tr("Phone ⇄ Computer", "Телефон ⇄ Компьютер")) }
                        }
                        Box {
                            IconButton(onClick = { overflow = true }) { Icon(Icons.Outlined.MoreVert, tr("More", "Ещё")) }
                            app.maket.ui.components.DropdownMenu(overflow, { overflow = false }) {
                                if (docs.isNotEmpty()) app.maket.ui.components.DropdownMenuItem(
                                    text = { Text(tr("Select files", "Выбрать файлы")) }, leadingIcon = { Icon(Icons.Outlined.Checklist, null) },
                                    onClick = { overflow = false; selecting = true },
                                )
                                app.maket.ui.components.DropdownMenuItem(
                                    text = { Text(tr("Trash", "Корзина")) }, leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                                    onClick = { overflow = false; trash = true },
                                )
                            }
                        }
                    }
                } else
                app.maket.ui.components.PixelTopBar("Noderaft", null, scroll) {
                    // The bar's actions as one connected group (the pressed one swells, its neighbours give way)
                    app.maket.ui.components.ConnectedIcons(
                        listOfNotNull(
                            app.maket.ui.components.ConnectedIcon(Icons.Outlined.Search, tr("Search files", "Поиск файлов"), onClick = { searching = true }),
                            app.maket.ui.components.ConnectedIcon(Icons.Outlined.Devices, tr("Phone ⇄ Computer", "Телефон ⇄ Компьютер"), onClick = { nearby = true }),
                            if (docs.isNotEmpty()) app.maket.ui.components.ConnectedIcon(Icons.Outlined.Checklist, tr("Select files", "Выбрать файлы"), onClick = { selecting = true }) else null,
                            app.maket.ui.components.ConnectedIcon(Icons.Outlined.Delete, tr("Trash", "Корзина"), onClick = { trash = true }),
                        ),
                        Modifier.padding(end = 8.dp), height = 44.dp, fill = false, itemWidth = 48.dp,
                    )
                }
            },
            contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        ) { padding ->
            // Expressive: the file you were in last comes first and across the whole row; the others keep their grid
            val heroFile = if (expressiveNow && sort == SortMode.RECENT) sorted.firstOrNull() else null
            val rest = if (heroFile == null) sorted else sorted.drop(1)
            val card: @Composable androidx.compose.foundation.lazy.grid.LazyGridItemScope.(DocumentMeta, Boolean) -> Unit = { meta, big ->
                LaunchedEffect(meta.id, meta.updatedAt) { thumbs[meta.id] = Repository.load(meta.id) }
                Box(Modifier.animateItem()) {
                    DocCard(
                        meta = meta,
                        doc = thumbs[meta.id],
                        loading = opening == meta.id,
                        hero = big,
                        onOpen = { Haptics.play(Haptic.CLICK); onOpen(meta.id) },
                        onRename = { renaming = meta },
                        onDuplicate = { onDuplicate(meta.id) },
                        onDelete = { deleting = meta },
                        selecting = selecting,
                        picked = meta.id in picked,
                        onToggle = { if (meta.id in picked) picked.remove(meta.id) else picked.add(meta.id) },
                        onStartSelect = { selecting = true; if (meta.id !in picked) picked.add(meta.id) },
                    )
                }
            }
            LazyVerticalGrid(
                state = grid,
                columns = GridCells.Adaptive(156.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp, bottom = outer.calculateBottomPadding() + 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "update") {
                    app.maket.ui.settings.UpdateBanner(
                        app.maket.data.Updates.available && settings.dismissedUpdate != app.maket.data.Updates.latest?.version,
                        onOpen = { tab = 2 },
                        onClose = { onSettingsChange(settings.copy(dismissedUpdate = app.maket.data.Updates.latest?.version ?: "")) },
                    )
                }
                val m3 = !expressiveNow
                if (false) {
                    // Templates view: every template as a card in the grid
                    items(DocTemplates.size, key = { "tpl$it" }) { i ->
                        val t = DocTemplates[i]
                        val colors = MaterialTheme.colorScheme
                        Column(
                            Modifier.animateItem().clip(MaterialTheme.shapes.medium).background(colors.surfaceContainer)
                                .clickable { Haptics.play(Haptic.CLICK); onCreate(t) },
                        ) {
                            Box(Modifier.fillMaxWidth().height(148.dp), contentAlignment = Alignment.Center) { TemplatePreview(t.kind) }
                            Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 14.dp)) {
                                Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
                if (heroFile != null) item(span = { GridItemSpan(maxLineSpan) }, key = heroFile.id) { card(heroFile, true) }
                item(span = { GridItemSpan(maxLineSpan) }, key = "createTitle") {
                    SectionTitle(tr("Start a new design", "Новый дизайн"))
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "templates") {
                    if (m3) M3TemplateRow { t -> Haptics.play(Haptic.CLICK); onCreate(t) }
                    else TemplateCarousel { t -> Haptics.play(Haptic.CLICK); onCreate(t) }
                }
                run {
                if (heroFile == null || rest.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }, key = "recentTitle") {
                    Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (heroFile != null) tr("Other files", "Остальные файлы") else tr("Your files", "Ваши файлы"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(start = 4.dp))
                        if (docs.size > 1) {
                            // Sorting as a small connected toggle
                            Box(Modifier.width(184.dp)) {
                                app.maket.ui.components.ConnectedToggle(
                                    listOf(tr("Recent", "Недавние"), tr("A–Z", "А–Я")),
                                    if (sort == SortMode.RECENT) 0 else 1,
                                    { sort = if (it == 0) SortMode.RECENT else SortMode.NAME },
                                    height = 36.dp,
                                )
                            }
                        }
                    }
                }
                if (loaded && docs.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "empty") { EmptyRecents(onExample = onOpenExample) }
                }
                items(rest.size, key = { rest[it].id }) { i -> card(rest[i], false) }
                }
            }
        }

        // Selection bar over the header
        androidx.compose.animation.AnimatedVisibility(
            selecting, Modifier.align(Alignment.TopCenter),
            enter = fadeIn(Motion.effects()) + androidx.compose.animation.slideInVertically(Motion.smooth()) { -it / 2 },
            exit = fadeOut(Motion.effects()) + androidx.compose.animation.slideOutVertically(Motion.smooth()) { -it / 2 },
        ) {
            androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    app.maket.ui.components.Tip(tr("Done", "Готово")) { IconButton(onClick = { endSelect() }) { Icon(Icons.Outlined.Close, tr("Done", "Готово")) } }
                    // The count rolls digit by digit as files are picked
                    if (picked.isEmpty()) Text(tr("Select files", "Выберите файлы"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 8.dp))
                    else Row(Modifier.padding(start = 8.dp)) {
                        Text(tr("Selected: ", "Выбрано: "), style = MaterialTheme.typography.titleLarge)
                        app.maket.ui.components.AnimatedCount("${picked.size}", MaterialTheme.typography.titleLarge, LocalContentColor.current)
                    }
                    Spacer(Modifier.weight(1f))
                    val all = picked.size == docs.size && docs.isNotEmpty()
                    androidx.compose.material3.TextButton(onClick = {
                        Haptics.play(Haptic.TICK)
                        if (all) picked.clear() else { picked.clear(); picked.addAll(sorted.map { it.id }) }
                    }) { Text(if (all) tr("Clear", "Снять всё") else tr("Select all", "Выбрать все")) }
                }
            }
        }
        // Actions for the selection, floating at the bottom
        androidx.compose.animation.AnimatedVisibility(
            selecting, Modifier.align(Alignment.BottomCenter).padding(bottom = outer.calculateBottomPadding() + 16.dp),
            enter = fadeIn(Motion.effects()) + androidx.compose.animation.slideInVertically(Motion.smooth()) { it },
            exit = fadeOut(Motion.effects()) + androidx.compose.animation.slideOutVertically(Motion.smooth()) { it },
        ) {
            androidx.compose.material3.Surface(
                shape = app.maket.ui.theme.rounded(28.dp, 16.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, shadowElevation = if (app.maket.ui.theme.isExpressive) 6.dp else 3.dp,
            ) {
                Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.FilledTonalButton(
                        onClick = { Haptics.play(Haptic.CONFIRM); picked.toList().forEach(onDuplicate); endSelect() },
                        enabled = picked.isNotEmpty(), modifier = Modifier.height(48.dp),
                    ) {
                        Icon(Icons.Outlined.ContentCopy, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Duplicate", "Дублировать"))
                    }
                    androidx.compose.material3.Button(
                        onClick = { Haptics.play(Haptic.CLICK); deletingMany = true },
                        enabled = picked.isNotEmpty(), modifier = Modifier.height(48.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    ) {
                        Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Delete", "Удалить"))
                    }
                }
            }
        }

        // M3 Expressive FAB menu open: a light scrim; a tap anywhere closes it
        androidx.compose.animation.AnimatedVisibility(false, Modifier.fillMaxSize(), enter = fadeIn(Motion.effects()), exit = fadeOut(Motion.effects())) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { fabMenu = false },
            )
        }
        // M3 full screen search view
        SearchOverlay(searching, docs, thumbs, outer.calculateBottomPadding(), onClose = { searching = false }, onOpen = { searching = false; onOpen(it) })
    }
    }
    }
    }
    }
    }

    if (creating) NewDesignChooser(onDismiss = { creating = false }, onExample = { creating = false; onOpenExample() }) { creating = false; onCreate(it) }
    renaming?.let { m ->
        RenameDialog(tr("Rename file", "Переименовать файл"), m.name, onConfirm = { onRename(m.id, it); renaming = null }, onDismiss = { renaming = null })
    }
    if (deletingMany) {
        val n = picked.size
        ConfirmDialog(
            tr("Delete $n files?", "Удалить файлы ($n)?"),
            tr("They’ll go to the trash for 30 days.", "Они попадут в корзину на 30 дней."),
            tr("Delete", "Удалить"),
            onConfirm = { picked.toList().forEach(onDelete); deletingMany = false; endSelect() },
            onDismiss = { deletingMany = false },
        )
    }
    deleting?.let { m ->
        ConfirmDialog(
            tr("Delete file?", "Удалить файл?"),
            tr("“${m.name}” will go to the trash for 30 days.", "«${m.name}» попадёт в корзину на 30 дней."),
            tr("Delete", "Удалить"),
            onConfirm = { onDelete(m.id) },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp))
}

// ------------------------------------------------------------------ templates (M3 carousel)

/**
 * Material 3: templates as a horizontally scrolling row of filled cards (12 dp corners, surface container), the
 * preview on top and its name and size below — the plain M3 card row, without the Expressive carousel masks.
 */
@Composable
private fun M3TemplateRow(onPick: (DocTemplate) -> Unit) {
    val colors = MaterialTheme.colorScheme
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        items(DocTemplates.size) { i ->
            val t = DocTemplates[i]
            Column(Modifier.width(160.dp).clip(MaterialTheme.shapes.medium).background(colors.surfaceContainer).clickable { onPick(t) }) {
                Box(Modifier.fillMaxWidth().height(148.dp), contentAlignment = Alignment.Center) { TemplatePreview(t.kind) }
                Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 14.dp)) {
                    Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun TemplateCarousel(onPick: (DocTemplate) -> Unit) {
    val state = rememberCarouselState { DocTemplates.size }
    HorizontalMultiBrowseCarousel(
        state = state,
        preferredItemWidth = 184.dp,
        itemSpacing = 8.dp,
        modifier = Modifier.fillMaxWidth().height(232.dp).wheelHorizontal(state),
    ) { i ->
        val t = DocTemplates[i]
        val colors = MaterialTheme.colorScheme
        Box(
            Modifier
                .fillMaxSize()
                // M3 carousel items: extra-large (28 dp) masks in both designs; on the plain M3 page a container tone
                .maskClip(MaterialTheme.shapes.extraLarge)
                .background(if (app.maket.ui.theme.isExpressive) colors.surfaceBright else colors.surfaceContainer)
                .clickable(onClick = { onPick(t) }),
        ) {
            Box(Modifier.fillMaxSize().padding(bottom = 56.dp), contentAlignment = Alignment.Center) {
                TemplatePreview(t.kind)
            }
            // M3 carousel pattern: the label follows the visible mask edge and fades out as the item shrinks
            val info = carouselItemInfo
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .graphicsLayer {
                        translationX = info.maskRect.left
                        val range = (info.maxSize - info.minSize).coerceAtLeast(1f)
                        alpha = ((info.size - info.minSize) / range * 1.6f - 0.6f).coerceIn(0f, 1f)
                    }
                    .padding(start = 16.dp, end = 12.dp, bottom = 14.dp),
            ) {
                Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Clip, softWrap = false)
                Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, softWrap = false)
            }
        }
    }
}

// ------------------------------------------------------------------ search view

/** Searches made in this session (Material 3 search view shows them as recent searches). */
private object SearchHistory { val items = androidx.compose.runtime.mutableStateListOf<String>() }

@Composable
private fun SearchView(docs: List<DocumentMeta>, thumbs: Map<String, Document?>, bottom: androidx.compose.ui.unit.Dp, onClose: () -> Unit, onOpen: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var byName by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    PlatformBackHandler(true, onClose)
    val colors = MaterialTheme.colorScheme
    val q = query.trim()
    val results = docs.filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
        .let { if (byName) it.sortedBy { d -> d.name.lowercase() } else it.sortedByDescending { d -> d.updatedAt } }
    val m3 = !app.maket.ui.theme.isExpressive
    // Material 3: the full-screen search view — a flat header in surface container high (no pill) with a divider
    // under it, then recent searches until something is typed. Expressive: the search pill on the page
    Surface(color = if (m3) colors.surfaceContainerHigh else app.maket.ui.theme.pageColor(), modifier = Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().imePadding()) {
            Row(
                if (m3) Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 4.dp)
                else Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).height(56.dp).clip(CircleShape).background(colors.surfaceContainerHigh),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                app.maket.ui.components.Tip(tr("Back", "Назад")) { IconButton(onClick = onClose, modifier = Modifier.padding(start = 4.dp)) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back", "Назад")) } }
                Box(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    if (query.isEmpty()) Text(tr("Search your files", "Поиск по файлам"), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                        cursorBrush = SolidColor(colors.primary),
                        modifier = Modifier.fillMaxWidth().focusRequester(fr),
                    )
                }
                AnimatedVisibility(query.isNotEmpty(), enter = fadeIn() + androidx.compose.animation.scaleIn(), exit = fadeOut() + androidx.compose.animation.scaleOut()) {
                    app.maket.ui.components.Tip(tr("Clear", "Очистить")) { IconButton(onClick = { query = "" }, modifier = Modifier.padding(end = 4.dp)) { Icon(Icons.Outlined.Close, tr("Clear", "Очистить")) } }
                }
            }
            if (m3) androidx.compose.material3.HorizontalDivider(color = colors.outline)
            // Recent searches (Material 3), until something is typed
            if (m3 && q.isEmpty() && SearchHistory.items.isNotEmpty()) {
                Text(tr("Recent searches", "Недавние запросы"), style = MaterialTheme.typography.titleSmall, color = colors.primary, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
                SearchHistory.items.take(5).forEach { h ->
                    Row(
                        Modifier.fillMaxWidth().height(56.dp).clickable { query = h }.padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.History, null, tint = colors.onSurfaceVariant)
                        Spacer(Modifier.width(16.dp))
                        Text(h, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        IconButton(onClick = { SearchHistory.items.remove(h) }) { Icon(Icons.Outlined.Close, tr("Remove", "Убрать"), tint = colors.onSurfaceVariant) }
                    }
                }
                androidx.compose.material3.HorizontalDivider(color = colors.outlineVariant, modifier = Modifier.padding(vertical = 8.dp))
            }
            // Count + sort, as a small segmented toggle
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        q.isEmpty() -> tr("All files · ${docs.size}", "Все файлы · ${docs.size}")
                        results.isEmpty() -> tr("Nothing found", "Ничего не найдено")
                        else -> tr("Found · ${results.size}", "Найдено · ${results.size}")
                    },
                    style = MaterialTheme.typography.titleSmall, color = colors.primary, modifier = Modifier.weight(1f),
                )
                Box(Modifier.width(168.dp)) {
                    app.maket.ui.components.ConnectedToggle(listOf(tr("Recent", "Недавние"), tr("A–Z", "А–Я")), if (byName) 1 else 0, { byName = it == 1 }, height = 36.dp)
                }
            }
            if (results.isEmpty() && q.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.Search, null, Modifier.size(48.dp), tint = colors.outline)
                    Spacer(Modifier.height(12.dp))
                    Text(tr("No files match “$q”", "Нет файлов по запросу «$q»"), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                }
            }
            // Results as one segmented list: big corners on the ends, small ones between
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottom + 24.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(results, key = { _, m -> m.id }) { i, m ->
                    val big = 24.dp
                    val small = 6.dp
                    val shape = RoundedCornerShape(
                        topStart = if (i == 0) big else small, topEnd = if (i == 0) big else small,
                        bottomStart = if (i == results.lastIndex) big else small, bottomEnd = if (i == results.lastIndex) big else small,
                    )
                    Row(
                        Modifier.animateItem().fillMaxWidth().then(if (app.maket.ui.theme.isExpressive) Modifier.clip(shape).background(colors.surfaceBright) else Modifier)
                            .clickable { Haptics.play(Haptic.CLICK); if (q.isNotEmpty()) { SearchHistory.items.remove(q); SearchHistory.items.add(0, q) }; onOpen(m.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(colors.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                            val d = thumbs[m.id]
                            if (d != null) Thumbnail(d, pad = 4.dp) else MaketMark(20.dp, colors.outlineVariant)
                        }
                        Column(Modifier.weight(1f).padding(start = 16.dp)) {
                            Text(highlight(m.name, q, colors.primary), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(ago(m.updatedAt), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        }
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** The name with the searched part in bold primary. */
private fun highlight(name: String, q: String, color: Color): androidx.compose.ui.text.AnnotatedString = androidx.compose.ui.text.buildAnnotatedString {
    append(name)
    if (q.isNotEmpty()) {
        var i = name.indexOf(q, ignoreCase = true)
        while (i >= 0) {
            addStyle(androidx.compose.ui.text.SpanStyle(color = color, fontWeight = FontWeight.Bold), i, i + q.length)
            i = name.indexOf(q, i + q.length, ignoreCase = true)
        }
    }
}

/** Small device illustrations drawn from the theme's tonal roles. */
@Composable
private fun TemplatePreview(kind: TemplateKind) {
    val c = MaterialTheme.colorScheme
    val expressiveUi = app.maket.ui.theme.isExpressive
    val surface = c.surfaceContainerLowest
    val outline = c.outlineVariant
    val primary = c.primary
    val pc = c.primaryContainer
    val sc = c.secondaryContainer
    val tc = c.tertiaryContainer
    Canvas(Modifier.fillMaxSize().padding(14.dp)) {
        fun device(w: Float, h: Float, r: Float): Offset {
            val s = min(size.width / w, size.height / h)
            val dw = w * s
            val dh = h * s
            val o = Offset((size.width - dw) / 2f, (size.height - dh) / 2f)
            drawRoundRect(surface, o, Size(dw, dh), CornerRadius(r * s, r * s))
            drawRoundRect(outline, o, Size(dw, dh), CornerRadius(r * s, r * s), style = Stroke(1.dp.toPx()))
            return o
        }
        fun block(o: Offset, s: Float, x: Float, y: Float, w: Float, h: Float, color: Color, r: Float = 3f) =
            drawRoundRect(color, Offset(o.x + x * s, o.y + y * s), Size(w * s, h * s), CornerRadius(r * s, r * s))
        when (kind) {
            TemplateKind.PHONE -> {
                val w = 46f; val h = 84f
                val s = min(size.width / w, size.height / h)
                val o = device(w, h, 8f)
                block(o, s, 5f, 8f, 22f, 4f, primary, 2f)
                block(o, s, 5f, 16f, 36f, 20f, pc, 5f)
                block(o, s, 5f, 40f, 36f, 8f, sc, 3f)
                block(o, s, 5f, 51f, 36f, 8f, sc, 3f)
                block(o, s, 30f, 62f, 11f, 11f, tc, 3.5f)
                block(o, s, 0f, 76f, 46f, 8f, sc.copy(alpha = 0.6f), 0f)
            }
            TemplateKind.TABLET -> {
                val w = 70f; val h = 92f
                val s = min(size.width / w, size.height / h)
                val o = device(w, h, 7f)
                block(o, s, 6f, 8f, 30f, 5f, primary, 2f)
                block(o, s, 6f, 18f, 58f, 26f, pc, 5f)
                block(o, s, 6f, 48f, 27f, 36f, sc, 4f)
                block(o, s, 37f, 48f, 27f, 36f, tc, 4f)
            }
            TemplateKind.DESKTOP -> {
                val w = 110f; val h = 72f
                val s = min(size.width / w, size.height / h)
                val o = device(w, h, 5f)
                block(o, s, 0f, 0f, 24f, 72f, sc.copy(alpha = 0.7f), 5f)
                block(o, s, 5f, 8f, 14f, 3f, primary, 1.5f)
                block(o, s, 30f, 8f, 40f, 5f, c.onSurfaceVariant.copy(alpha = 0.5f), 2f)
                block(o, s, 30f, 18f, 74f, 22f, pc, 4f)
                block(o, s, 30f, 44f, 23f, 20f, sc, 3f)
                block(o, s, 56f, 44f, 23f, 20f, tc, 3f)
                block(o, s, 82f, 44f, 22f, 20f, sc, 3f)
            }
            TemplateKind.SLIDES -> {
                val w = 112f; val h = 63f
                val s = min(size.width / w, size.height / h)
                val o = device(w, h, 4f)
                block(o, s, 10f, 14f, 50f, 8f, primary, 2f)
                block(o, s, 10f, 27f, 40f, 4f, c.onSurfaceVariant.copy(alpha = 0.4f), 2f)
                block(o, s, 10f, 34f, 34f, 4f, c.onSurfaceVariant.copy(alpha = 0.4f), 2f)
                drawCircle(pc, 15f * s, Offset(o.x + 84f * s, o.y + 32f * s))
            }
            TemplateKind.POST -> {
                val w = 80f; val h = 80f
                val s = min(size.width / w, size.height / h)
                val o = device(w, h, 6f)
                block(o, s, 0f, 0f, 80f, 52f, pc, 6f)
                drawCircle(tc, 14f * s, Offset(o.x + 40f * s, o.y + 26f * s))
                block(o, s, 8f, 58f, 44f, 6f, primary, 2f)
                block(o, s, 8f, 68f, 30f, 4f, c.onSurfaceVariant.copy(alpha = 0.4f), 2f)
            }
            TemplateKind.STORY -> {
                val w = 45f; val h = 80f
                val s = min(size.width / w, size.height / h)
                val o = device(w, h, 6f)
                block(o, s, 0f, 0f, 45f, 80f, tc, 6f)
                drawCircle(pc, 13f * s, Offset(o.x + 22.5f * s, o.y + 30f * s))
                block(o, s, 7f, 52f, 31f, 6f, primary, 2f)
                block(o, s, 11f, 62f, 23f, 4f, c.onSurfaceVariant.copy(alpha = 0.45f), 2f)
                block(o, s, 4f, 4f, 37f, 1.5f, surface.copy(alpha = 0.9f), 1f)
            }
            TemplateKind.POSTER -> {
                val w = 60f; val h = 85f
                val s = min(size.width / w, size.height / h)
                val o = device(w, h, 2f)
                // Big type over a shape: a classic poster layout
                drawCircle(pc, 20f * s, Offset(o.x + 38f * s, o.y + 30f * s))
                block(o, s, 6f, 8f, 30f, 9f, primary, 1.5f)
                block(o, s, 6f, 20f, 22f, 9f, primary, 1.5f)
                block(o, s, 6f, 60f, 48f, 3f, c.onSurfaceVariant.copy(alpha = 0.45f), 1.5f)
                block(o, s, 6f, 66f, 36f, 3f, c.onSurfaceVariant.copy(alpha = 0.45f), 1.5f)
                block(o, s, 6f, 75f, 14f, 4f, tc, 2f)
            }
            TemplateKind.COVER -> {
                val w = 112f; val h = 63f
                val s = min(size.width / w, size.height / h)
                val o = device(w, h, 4f)
                block(o, s, 0f, 0f, 56f, 63f, pc, 0f)
                drawCircle(tc, 18f * s, Offset(o.x + 30f * s, o.y + 34f * s))
                block(o, s, 62f, 16f, 42f, 10f, primary, 2f)
                block(o, s, 62f, 30f, 30f, 10f, primary, 2f)
                block(o, s, 62f, 46f, 20f, 6f, sc, 3f)
            }
            TemplateKind.BLANK -> {
                val step = 10.dp.toPx()
                var x = step / 2
                while (x < size.width) {
                    var y = step / 2
                    while (y < size.height) {
                        drawCircle(outline, 1.2.dp.toPx(), Offset(x, y))
                        y += step
                    }
                    x += step
                }
                if (expressiveUi) {
                    // Expressive: the add mark sits in a cookie from the M3 Expressive shape set
                    val d = 40.dp.toPx()
                    val o = app.maket.ui.components.PolarShape(app.maket.ui.components.UiShapes.Cookie9).createOutline(androidx.compose.ui.geometry.Size(d, d), layoutDirection, this)
                    translate(center.x - d / 2, center.y - d / 2) { drawOutline(o, pc) }
                } else drawCircle(pc, 18.dp.toPx(), center)
                val l = 7.dp.toPx()
                drawLine(c.onPrimaryContainer, Offset(center.x - l, center.y), Offset(center.x + l, center.y), 2.dp.toPx())
                drawLine(c.onPrimaryContainer, Offset(center.x, center.y - l), Offset(center.x, center.y + l), 2.dp.toPx())
            }
        }
    }
}

// ------------------------------------------------------------------ files

/** File card with concentric corners: outer 24dp, 8dp inset, inner 16dp. */
@Composable
private fun DocCard(
    meta: DocumentMeta, doc: Document?, onOpen: () -> Unit, onRename: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit,
    selecting: Boolean = false, picked: Boolean = false, onToggle: () -> Unit = {}, onStartSelect: () -> Unit = {},
    loading: Boolean = false,
    hero: Boolean = false,
) {
    var menu by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    // Picked: the preview shrinks a little inside a tinted card, like the system gallery
    val inset by androidx.compose.animation.core.animateDpAsState(if (picked) 10.dp else 0.dp, Motion.smooth(), label = "pick")
    if (hero && app.maket.ui.theme.isExpressive) {
        HeroDocCard(meta, doc, loading, selecting, picked, interaction, menu, { menu = it }, onOpen, onRename, onDuplicate, onDelete, onToggle, onStartSelect)
        return
    }
    val cardBg by androidx.compose.animation.animateColorAsState(if (picked) colors.secondaryContainer else if (hero) colors.primaryContainer else colors.surfaceBright, label = "pickbg")
    Column(
        Modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.97f)
            .card(RoundedCornerShape(24.dp), colors.surfaceBright, color = if (picked || hero) cardBg else null)
            .then(Modifier.shimmer(loading))
            .onRightClick { if (!selecting) menu = true }
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(),
                onClick = { if (selecting) { Haptics.play(Haptic.TICK); onToggle() } else onOpen() },
                onLongClick = { Haptics.play(Haptic.LONG_PRESS); if (selecting) onToggle() else onStartSelect() },
            )
            .padding(8.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.1f)) {
            Box(
                // Until its preview is ready the preview area is a skeleton
                Modifier.fillMaxSize().padding(inset).clip(app.maket.ui.theme.rounded(16.dp, 8.dp)).background(colors.surfaceContainerHighest)
                    .then(Modifier.shimmer(doc == null)),
                contentAlignment = Alignment.Center,
            ) {
                if (doc != null) Thumbnail(doc) else MaketMark(28.dp, colors.outlineVariant)
            }
            androidx.compose.animation.AnimatedVisibility(
                selecting, Modifier.align(Alignment.TopStart).padding(6.dp),
                enter = androidx.compose.animation.scaleIn(Motion.smooth()) + fadeIn(), exit = androidx.compose.animation.scaleOut(Motion.smooth()) + fadeOut(),
            ) {
                Box(
                    Modifier.size(26.dp).clip(CircleShape)
                        .background(if (picked) colors.primary else colors.surface.copy(alpha = 0.85f))
                        .then(if (picked) Modifier else Modifier.border(2.dp, colors.outline, CircleShape)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (picked) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = colors.onPrimary)
                }
            }
        }
        Row(Modifier.padding(start = 8.dp, top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(meta.name, style = MaterialTheme.typography.titleSmall, color = if (hero) colors.onPrimaryContainer else colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(ago(meta.updatedAt), style = MaterialTheme.typography.bodySmall, color = if (hero) colors.onPrimaryContainer.copy(alpha = 0.8f) else colors.onSurfaceVariant, maxLines = 1)
            }
            if (!selecting) Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.MoreVert, tr("File actions", "Действия с файлом"), Modifier.size(20.dp))
                }
                if (app.maket.ui.theme.isExpressive) DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, segmented = true) {
                    FileMenu({ menu = false }, onOpen, { shareDocFile(meta.id) }, onRename, onDuplicate, onStartSelect, onDelete)
                }
                else DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = MaterialTheme.shapes.large) {
                    // M3 menu in groups: open/edit, share, then the destructive action apart, in the error colour
                    @Composable fun item(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, danger: Boolean = false, go: () -> Unit) =
                        DropdownMenuItem(
                            text = { Text(label, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) },
                            leadingIcon = { Icon(icon, null, tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) },
                            onClick = { menu = false; go() },
                        )
                    item(Icons.Outlined.FileOpen, tr("Open", "Открыть"), go = onOpen)
                    item(Icons.Outlined.Edit, tr("Rename", "Переименовать"), go = onRename)
                    item(Icons.Outlined.ContentCopy, tr("Duplicate", "Дублировать"), go = onDuplicate)
                    androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    item(Icons.Outlined.Share, tr("Share file", "Поделиться файлом")) { shareDocFile(meta.id) }
                    item(Icons.Outlined.Checklist, tr("Select", "Выбрать"), go = onStartSelect)
                    androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    item(Icons.Outlined.Delete, tr("Delete", "Удалить"), danger = true, go = onDelete)
                }
            } else Spacer(Modifier.size(40.dp))
        }
    }
}

/** A file's actions as an Expressive menu: opening it is the hero, sharing beside it; then the rest, deleting apart. */
@Composable
private fun FileMenu(close: () -> Unit, onOpen: () -> Unit, onShare: () -> Unit, onRename: () -> Unit, onDuplicate: () -> Unit, onSelect: () -> Unit, onDelete: () -> Unit) {
    fun act(a: () -> Unit): () -> Unit = { Haptics.play(Haptic.CLICK); close(); a() }
    Column(Modifier.width(272.dp)) {
        app.maket.ui.components.MenuGroup(first = true, last = false) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                app.maket.ui.components.HeroButton(tr("Open", "Открыть"), Icons.Outlined.FileOpen, Modifier.weight(1f), height = 60.dp, onClick = act(onOpen))
                app.maket.ui.components.HeroTile(Icons.Outlined.Share, tr("Share file", "Поделиться файлом"), size = 60.dp, onClick = act(onShare))
            }
        }
        app.maket.ui.components.MenuGroup(first = false, last = false) {
            app.maket.ui.components.ShapedRow(Icons.Outlined.Edit, tr("Rename", "Переименовать"), avatar = 40.dp, minHeight = 52.dp, shape = app.maket.ui.components.UiShapes.Cookie9, tone = app.maket.ui.components.toneOf(1), onClick = act(onRename))
            app.maket.ui.components.ShapedRow(Icons.Outlined.ContentCopy, tr("Duplicate", "Дублировать"), avatar = 40.dp, minHeight = 52.dp, shape = app.maket.ui.components.UiShapes.Cookie4, tone = app.maket.ui.components.toneOf(0), onClick = act(onDuplicate))
            app.maket.ui.components.ShapedRow(Icons.Outlined.Checklist, tr("Select", "Выбрать"), avatar = 40.dp, minHeight = 52.dp, shape = app.maket.ui.components.UiShapes.Pentagon, tone = app.maket.ui.components.toneOf(2), onClick = act(onSelect))
        }
        app.maket.ui.components.MenuGroup(first = false, last = true) {
            app.maket.ui.components.ShapedRow(Icons.Outlined.Delete, tr("Delete", "Удалить"), avatar = 40.dp, minHeight = 52.dp, shape = app.maket.ui.components.UiShapes.Burst, danger = true, onClick = act(onDelete))
        }
    }
}

/** The file you were in last, across the whole row: its preview, its name in the headline style, and "Continue". */
@Composable
private fun HeroDocCard(
    meta: DocumentMeta, doc: Document?, loading: Boolean, selecting: Boolean, picked: Boolean, interaction: MutableInteractionSource,
    menu: Boolean, onMenu: (Boolean) -> Unit,
    onOpen: () -> Unit, onRename: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit, onToggle: () -> Unit, onStartSelect: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val bg by androidx.compose.animation.animateColorAsState(if (picked) colors.secondaryContainer else colors.primaryContainer, Motion.effects(), label = "heroBg")
    val inset by androidx.compose.animation.core.animateDpAsState(if (picked) 10.dp else 0.dp, Motion.smooth(), label = "heroPick")
    BoxWithConstraints(
        Modifier.fillMaxWidth().pressScale(interaction, 0.98f).clip(RoundedCornerShape(32.dp)).background(bg).then(Modifier.shimmer(loading))
            .onRightClick { if (!selecting) onMenu(true) }
            .combinedClickable(
                interactionSource = interaction, indication = ripple(),
                onClick = { if (selecting) { Haptics.play(Haptic.TICK); onToggle() } else onOpen() },
                onLongClick = { Haptics.play(Haptic.LONG_PRESS); if (selecting) onToggle() else onStartSelect() },
            ).padding(10.dp),
    ) {
        val wide = maxWidth > 560.dp
        val picture: @Composable (Modifier) -> Unit = { m ->
            Box(m.padding(inset).clip(RoundedCornerShape(24.dp)).background(colors.surfaceContainerHighest).then(Modifier.shimmer(doc == null)), contentAlignment = Alignment.Center) {
                if (doc != null) Thumbnail(doc) else MaketMark(32.dp, colors.outlineVariant)
            }
        }
        val words: @Composable (Modifier) -> Unit = { m ->
            Column(m) {
                Text(tr("Continue where you left off", "Продолжить с того же места"), style = MaterialTheme.typography.labelLarge, color = colors.primary)
                Text(meta.name, style = MaterialTheme.typography.headlineSmall, color = colors.onPrimaryContainer, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(ago(meta.updatedAt), style = MaterialTheme.typography.bodyMedium, color = colors.onPrimaryContainer.copy(alpha = 0.8f))
                Spacer(Modifier.height(14.dp))
                if (!selecting) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    app.maket.ui.components.HeroButton(tr("Continue", "Продолжить"), Icons.Filled.PlayArrow, Modifier.weight(1f, fill = !wide), height = 60.dp, onClick = onOpen)
                    Box {
                        app.maket.ui.components.HeroTile(Icons.Outlined.MoreVert, tr("File actions", "Действия с файлом"), size = 60.dp) { Haptics.play(Haptic.TICK); onMenu(true) }
                        DropdownMenu(expanded = menu, onDismissRequest = { onMenu(false) }, segmented = true) { FileMenu({ onMenu(false) }, onOpen, { shareDocFile(meta.id) }, onRename, onDuplicate, onStartSelect, onDelete) }
                    }
                }
            }
        }
        if (wide) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            picture(Modifier.weight(1.1f).height(220.dp))
            words(Modifier.weight(1f).padding(start = 24.dp, end = 14.dp))
        } else Column {
            picture(Modifier.fillMaxWidth().height(176.dp))
            words(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 14.dp, bottom = 8.dp))
        }
        androidx.compose.animation.AnimatedVisibility(
            selecting, Modifier.align(Alignment.TopStart).padding(8.dp),
            enter = androidx.compose.animation.scaleIn(Motion.smooth()) + fadeIn(), exit = androidx.compose.animation.scaleOut(Motion.smooth()) + fadeOut(),
        ) {
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(if (picked) colors.primary else colors.surface.copy(alpha = 0.85f)).then(if (picked) Modifier else Modifier.border(2.dp, colors.outline, CircleShape)),
                contentAlignment = Alignment.Center,
            ) { if (picked) Icon(Icons.Outlined.Check, null, Modifier.size(20.dp), tint = colors.onPrimary) }
        }
    }
}

@Composable
internal fun Thumbnail(doc: Document, pad: androidx.compose.ui.unit.Dp = 12.dp) {
    val page = doc.pages.firstOrNull() ?: return
    val measurer = rememberTextMeasurer(cacheSize = 8)
    val bounds = remember(page) { unionBounds(page.nodes.filter { it.parentId == null && it.visible }) }
    val bg = if (page.background != 0L) page.background.toColor() else MaterialTheme.colorScheme.surfaceContainerHighest
    if (bounds == null) {
        MaketMark(28.dp, MaterialTheme.colorScheme.outlineVariant)
        return
    }
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    Canvas(Modifier.fillMaxSize().background(bg)) {
        val w = size.width.toInt()
        val h = size.height.toInt()
        if (w <= 0 || h <= 0) return@Canvas
        // Painted once into a small picture of exactly this size, then reused: lists of designs scroll
        // and animate without redrawing whole documents, and full-size photos aren't kept decoded
        val key = ThumbKey(doc.id, doc.updatedAt, w, h, bg.value, pad.value)
        val bmp = ThumbCache.get(key) ?: run {
            val img = androidx.compose.ui.graphics.ImageBitmap(w, h)
            val canvas = androidx.compose.ui.graphics.Canvas(img)
            androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(this, layoutDirection, canvas, size) {
                val padPx = pad.toPx()
                val s = min((size.width - padPx * 2) / maxOf(bounds.width, 1f), (size.height - padPx * 2) / maxOf(bounds.height, 1f))
                val ox = (size.width - bounds.width * s) / 2f
                val oy = (size.height - bounds.height * s) / 2f
                val tree = buildTree(page.nodes)
                val env = RenderEnv(measurer, doc.images, ImageCache(), background = bg, pixelScale = s,
                    trackBackdrop = page.nodes.any { n -> n.effects.any { it.seesBackdrop() } })
                withTransform({
                    translate(ox, oy)
                    scale(s, s, Offset.Zero)
                    translate(-bounds.left, -bounds.top)
                }) {
                    drawNodes(tree[null].orEmpty(), tree, env)
                }
            }
            ThumbCache.put(key, img)
            img
        }
        drawImage(bmp)
    }
}

private data class ThumbKey(val id: String, val updated: Long, val w: Int, val h: Int, val bg: ULong, val pad: Float)

/** The last few dozen thumbnails, as small pictures. */
private object ThumbCache {
    private val map = LinkedHashMap<ThumbKey, androidx.compose.ui.graphics.ImageBitmap>()
    fun get(k: ThumbKey) = map.remove(k)?.also { map[k] = it }
    fun put(k: ThumbKey, v: androidx.compose.ui.graphics.ImageBitmap) {
        map.keys.filter { it.id == k.id && it != k }.forEach { map.remove(it) } // older versions of this design
        map[k] = v
        while (map.size > 48) map.remove(map.keys.first())
    }
}

private fun ago(t: Long): String {
    val d = (nowMillis() - t) / 1000
    return when {
        d < 60 -> tr("Edited just now", "Изменён только что")
        d < 3600 -> tr("Edited ${d / 60} min ago", "${d / 60} мин назад")
        d < 86400 -> tr("Edited ${d / 3600} h ago", "${d / 3600} ч назад")
        d < 86400 * 30 -> tr("Edited ${d / 86400} d ago", "${d / 86400} дн назад")
        else -> tr("Edited a while ago", "Давно")
    }
}


@Composable
private fun EmptyRecents(onExample: () -> Unit) {
    if (app.maket.ui.theme.isExpressive) {
        app.maket.ui.components.EmptyState(
            null, tr("No files yet", "Файлов пока нет"), tr("Pick a template above, or explore the example file.", "Выберите шаблон выше или откройте пример."),
            Modifier.clip(RoundedCornerShape(32.dp)).background(MaterialTheme.colorScheme.surfaceBright).padding(vertical = 28.dp),
            art = { MaketMark(56.dp) },
        ) { app.maket.ui.components.HeroButton(tr("Open example", "Открыть пример"), Icons.Outlined.AutoStories, height = 60.dp, onClick = onExample) }
        return
    }
    Column(
        Modifier.fillMaxWidth().card(RoundedCornerShape(24.dp), MaterialTheme.colorScheme.surfaceBright).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MaketMark(56.dp)
        Spacer(Modifier.height(16.dp))
        Text(tr("No files yet", "Файлов пока нет"), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            tr("Pick a template above, or explore the example file.", "Выберите шаблон выше или откройте пример."),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        FilledTonalButton(onClick = onExample) { Text(tr("Open example", "Открыть пример")) }
    }
}

// ------------------------------------------------------------------ chooser

@Composable
private fun ChooserContent(onPick: (DocTemplate) -> Unit, onExample: () -> Unit) {
    val e = app.maket.ui.theme.isExpressive
    Column(Modifier.padding(horizontal = 16.dp)) {
        // Expressive: an empty canvas is one big button on top, the example beside it; then the sizes
        if (e) Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            app.maket.ui.components.HeroButton(tr("Blank canvas", "Пустой холст"), Icons.Outlined.Gesture, Modifier.weight(1f), height = 72.dp, line = tr("Infinite", "Бесконечный")) { DocTemplates.firstOrNull { it.kind == TemplateKind.BLANK }?.let(onPick) }
            app.maket.ui.components.HeroTile(Icons.Outlined.AutoStories, tr("Open the example file", "Открыть файл-пример"), size = 72.dp, onClick = onExample)
        }
        (if (e) DocTemplates.filter { it.kind != TemplateKind.BLANK } else DocTemplates).chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                row.forEach { t ->
                    Box(Modifier.weight(1f)) { TemplateCardWide(t) { onPick(t) } }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (!e) TextButton(onClick = onExample) { Text(tr("Open the example file", "Открыть файл-пример")) }
    }
}

@Composable
private fun TemplateCardWide(t: DocTemplate, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        Modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.96f)
            .card(RoundedCornerShape(24.dp), MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(interactionSource = interaction, indication = ripple(), onClick = onClick)
            .padding(8.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(96.dp).clip(app.maket.ui.theme.rounded(16.dp, 8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            TemplatePreview(t.kind)
        }
        Spacer(Modifier.height(8.dp))
        Text(t.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 8.dp))
        Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 4.dp))
    }
}

@Composable
private fun NewDesignChooser(onDismiss: () -> Unit, onExample: () -> Unit, onPick: (DocTemplate) -> Unit) {
    BoxWithConstraints {
        if (maxWidth < 600.dp) {
            app.maket.ui.components.FloatingSheet(onDismissRequest = onDismiss) {
                app.maket.ui.components.SheetHeading(tr("New design", "Новый дизайн"), Icons.Outlined.Add, line = if (app.maket.ui.theme.isExpressive) tr("Any size can be changed later", "Любой размер можно поменять потом") else null, bottom = 16.dp)
                // Scrolls when the list is taller than the sheet
                androidx.compose.foundation.layout.Column(Modifier.weight(1f, fill = false).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    ChooserContent(onPick, onExample)
                    Spacer(Modifier.height(16.dp))
                }
            }
        } else {
            Dialog(onDismissRequest = onDismiss) {
                Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.widthIn(max = 480.dp)) {
                    Column(Modifier.padding(vertical = 24.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                        app.maket.ui.components.SheetHeading(tr("New design", "Новый дизайн"), Icons.Outlined.Add, bottom = 16.dp)
                        ChooserContent(onPick, onExample)
                    }
                }
            }
        }
    }
}


// ------------------------------------------------------------------ navigation

private data class HomeDest(val icon: androidx.compose.ui.graphics.vector.ImageVector, val selectedIcon: androidx.compose.ui.graphics.vector.ImageVector, val label: () -> String)

private val HomeDests = listOf(
    HomeDest(Icons.Outlined.Home, Icons.Filled.Home) { tr("Home", "Главная") },
    HomeDest(Icons.Outlined.Palette, Icons.Filled.Palette) { tr("Resources", "Ресурсы") },
    HomeDest(Icons.Outlined.Settings, Icons.Filled.Settings) { tr("Settings", "Настройки") },
)

/** M3 navigation bar: a flat container with a pill indicator behind the selected icon. */
@Composable
private fun HomeNavBar(selected: Int, onSelect: (Int) -> Unit) {
    if (app.maket.ui.theme.isExpressive) { ExpressiveNavBar(selected, onSelect); return }
    androidx.compose.material3.NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        HomeDests.forEachIndexed { i, d ->
            NavigationBarItem(
                selected = i == selected,
                onClick = { if (i != selected) { Haptics.play(Haptic.TICK); onSelect(i) } },
                icon = {
                    // A dot on Settings when an update is waiting there
                    androidx.compose.material3.BadgedBox(badge = { if (i == 2 && app.maket.data.Updates.available) androidx.compose.material3.Badge() }) {
                        Icon(if (i == selected) d.selectedIcon else d.icon, null)
                    }
                },
                label = { Text(d.label()) },
            )
        }
    }
}

/**
 * M3 Expressive (flexible) navigation bar: 64 dp, vertical items; the 56 × 32 dp active indicator opens from the
 * icon on the fast spatial spring, the label (label medium) turns secondary.
 */
@Composable
private fun ExpressiveNavBar(selected: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(color = colors.surfaceContainer) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            HomeDests.forEachIndexed { i, d ->
                val on = i == selected
                // The active indicator opens from the icon to its 56 dp width on the fast spatial spring
                val p by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, Motion.fastSpatial(), label = "nav")
                val interaction = remember { MutableInteractionSource() }
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(interactionSource = interaction, indication = null) { if (!on) { Haptics.play(Haptic.TICK); onSelect(i) } },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier.height(32.dp).width((24f + 32f * p).coerceAtLeast(24f).dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .background(colors.secondaryContainer.copy(alpha = p.coerceIn(0f, 1f)))
                            .indication(interaction, androidx.compose.material3.ripple(bounded = true)),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.BadgedBox(badge = { if (i == 2 && app.maket.data.Updates.available) androidx.compose.material3.Badge() }) {
                            androidx.compose.animation.Crossfade(on, animationSpec = Motion.fastEffects(), label = "navi") { o ->
                                Icon(if (o) d.selectedIcon else d.icon, null, tint = if (o) colors.onSecondaryContainer else colors.onSurfaceVariant)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        d.label(), style = MaterialTheme.typography.labelMedium,
                        color = if (on) colors.secondary else colors.onSurfaceVariant, maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * On large screens the destinations live in a rail with the create FAB at its top.
 * Material 3: the navigation rail. Expressive: the expandable navigation rail — a menu button opens it from the
 * 96 dp column of icons to a 220 dp panel with labels beside the icons and an extended FAB (fast spatial spring).
 */
@Composable
private fun HomeRail(selected: Int, onSelect: (Int) -> Unit, onCreate: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    if (!app.maket.ui.theme.isExpressive) {
        androidx.compose.material3.NavigationRail(
            containerColor = app.maket.ui.theme.pageColor(),
            header = {
                androidx.compose.material3.FloatingActionButton(
                    onClick = onCreate,
                    containerColor = colors.primaryContainer,
                    modifier = Modifier.padding(top = 12.dp, bottom = 12.dp),
                ) { Icon(Icons.Outlined.Add, tr("New design", "Новый дизайн")) }
            },
            modifier = Modifier.fillMaxHeight(),
        ) {
            HomeDests.forEachIndexed { i, d ->
                androidx.compose.material3.NavigationRailItem(
                    selected = i == selected,
                    onClick = { if (i != selected) { Haptics.play(Haptic.TICK); onSelect(i) } },
                    icon = { Icon(if (i == selected) d.selectedIcon else d.icon, null) },
                    label = { Text(d.label()) },
                )
            }
        }
        return
    }
    var open by remember { mutableStateOf(false) }
    val w by androidx.compose.animation.core.animateDpAsState(if (open) 220.dp else 96.dp, Motion.fastSpatial(), label = "railW")
    Column(
        Modifier.fillMaxHeight().width(w).background(app.maket.ui.theme.pageColor()).statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(onClick = { Haptics.play(Haptic.TICK); open = !open }) {
            Icon(if (open) Icons.AutoMirrored.Outlined.MenuOpen else Icons.Outlined.Menu, tr("Menu", "Меню"))
        }
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.ExtendedFloatingActionButton(
            onClick = onCreate, expanded = open,
            icon = { Icon(Icons.Outlined.Add, null) }, text = { Text(tr("New design", "Новый дизайн"), maxLines = 1) },
            containerColor = colors.primary, contentColor = colors.onPrimary,
        )
        Spacer(Modifier.height(20.dp))
        HomeDests.forEachIndexed { i, d ->
            val on = i == selected
            val bg by androidx.compose.animation.animateColorAsState(if (on) colors.secondaryContainer else Color.Transparent, Motion.fastEffects(), label = "rb")
            Row(
                Modifier.height(if (open) 56.dp else 32.dp).then(if (open) Modifier.fillMaxWidth() else Modifier.width(56.dp))
                    .clip(CircleShape).background(bg)
                    .clickable { if (!on) { Haptics.play(Haptic.TICK); onSelect(i) } }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (on) d.selectedIcon else d.icon, null, tint = if (on) colors.onSecondaryContainer else colors.onSurfaceVariant)
                if (open) {
                    Spacer(Modifier.width(12.dp))
                    Text(d.label(), style = MaterialTheme.typography.labelLarge, color = if (on) colors.onSecondaryContainer else colors.onSurfaceVariant, maxLines = 1)
                }
            }
            if (!open) Text(d.label(), style = MaterialTheme.typography.labelMedium, color = if (on) colors.secondary else colors.onSurfaceVariant,
                // (a word longer than the button hangs over both its sides, as on Google's own rail, instead of being cut)
                softWrap = false, modifier = Modifier.width(56.dp).padding(top = 4.dp, bottom = 8.dp).wrapContentWidth(Alignment.CenterHorizontally, unbounded = true), textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1)
        }
    }
}

/** Every template in one place, with a Pixel-style collapsing title. */
@Composable
private fun TemplatesTab(bottom: androidx.compose.ui.unit.Dp, onPick: (DocTemplate) -> Unit, onExample: () -> Unit) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        topBar = { app.maket.ui.components.PixelTopBar(tr("Templates", "Шаблоны"), null, scroll, container = MaterialTheme.colorScheme.surface) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            Text(
                tr("Start from a ready canvas — every size is a real frame you can change later.", "Начните с готового холста — размер любого фрейма потом можно поменять."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
            )
            ChooserContent(onPick, onExample)
            Spacer(Modifier.height(bottom + 16.dp))
        }
    }
}

@Composable
private fun HomeFab(
    visible: Boolean,
    expanded: Boolean,
    menuOpen: Boolean = false,
    onPick: (DocTemplate) -> Unit = {},
    onMore: () -> Unit = {},
    onClick: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = androidx.compose.animation.scaleIn(Motion.smooth()) + fadeIn(Motion.effects()),
        exit = androidx.compose.animation.scaleOut(Motion.smooth()) + fadeOut(Motion.effects()),
    ) {
        val colors = MaterialTheme.colorScheme
        val e = app.maket.ui.theme.isExpressive
        Box {
            if (e) FabMenu(menuOpen, onPick, onMore, onDismiss = onClick)
            // Own extended FAB: the label folds with one critically damped spring (no overshoot, no jump in height).
            // Expressive FAB menu: opening, it morphs into a round primary close button (shape, colour, icon turn)
            val open by androidx.compose.animation.core.animateFloatAsState(if (menuOpen) 1f else 0f, Motion.fastSpatial(), label = "fabm")
            val fold = androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntSize>(dampingRatio = 1f, stiffness = 500f)
            val bg by androidx.compose.animation.animateColorAsState(if (menuOpen || e) colors.primary else colors.primaryContainer, Motion.effects(), label = "fabbg")
            val fg by androidx.compose.animation.animateColorAsState(if (menuOpen || e) colors.onPrimary else colors.onPrimaryContainer, Motion.effects(), label = "fabfg")
            val interaction = remember { MutableInteractionSource() }
            androidx.compose.material3.Surface(
                onClick = onClick,
                shape = RoundedCornerShape(if (e) 32.dp else androidx.compose.ui.unit.lerp(16.dp, 28.dp, open.coerceIn(0f, 1f))),
                color = bg, contentColor = fg,
                shadowElevation = 6.dp,
                interactionSource = interaction,
                modifier = if (e) Modifier.pressScale(interaction, 0.92f) else Modifier,
            ) {
                Row(Modifier.height(if (e) 64.dp else 56.dp).padding(horizontal = if (e) 10.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Toggle FAB: "+" becomes × halfway, shrinking 24 → 20 dp. Expressive: the plus sits in a shape
                    val down by interaction.collectIsPressedAsState()
                    if (e) app.maket.ui.components.ShapeAvatar(app.maket.ui.components.UiShapes.Cookie9, colors.onPrimary, down, size = 44.dp) { Icon(Icons.Outlined.Add, tr("New design", "Новый дизайн"), Modifier.size(26.dp), tint = colors.primary) }
                    else Icon(
                        if (open > 0.5f) Icons.Outlined.Close else Icons.Outlined.Add, tr("New design", "Новый дизайн"),
                        Modifier.size(androidx.compose.ui.unit.lerp(24.dp, 20.dp, open.coerceIn(0f, 1f))),
                    )
                    AnimatedVisibility(
                        expanded && !menuOpen,
                        enter = androidx.compose.animation.expandHorizontally(fold, expandFrom = Alignment.Start) + fadeIn(androidx.compose.animation.core.tween(160, delayMillis = 60)),
                        exit = androidx.compose.animation.shrinkHorizontally(fold, shrinkTowards = Alignment.Start) + fadeOut(androidx.compose.animation.core.tween(90)),
                    ) {
                        Text(
                            tr("New design", "Новый дизайн"), style = if (e) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false,
                            modifier = Modifier.padding(start = 12.dp, end = if (e) 12.dp else 4.dp),
                        )
                    }
                }
            }
        }
    }
}

/** The M3 Expressive FAB menu of the home screen: quick starts and "All templates". */
@Composable
private fun FabMenu(open: Boolean, onPick: (DocTemplate) -> Unit, onMore: () -> Unit, onDismiss: () -> Unit) {
    fun kind(k: app.maket.model.TemplateKind) { DocTemplates.firstOrNull { it.kind == k }?.let(onPick) }
    app.maket.ui.components.FabMenu(
        open,
        listOf(
            app.maket.ui.components.FabMenuEntry(Icons.Outlined.GridView, tr("All templates", "Все шаблоны"), onMore),
            app.maket.ui.components.FabMenuEntry(Icons.Outlined.Slideshow, tr("Presentation", "Презентация")) { kind(app.maket.model.TemplateKind.SLIDES) },
            app.maket.ui.components.FabMenuEntry(Icons.Outlined.CropPortrait, tr("Story", "Сторис")) { kind(app.maket.model.TemplateKind.STORY) },
            app.maket.ui.components.FabMenuEntry(Icons.Outlined.CropSquare, tr("Social post", "Пост")) { kind(app.maket.model.TemplateKind.POST) },
            app.maket.ui.components.FabMenuEntry(Icons.Outlined.PhoneAndroid, tr("Phone", "Телефон")) { kind(app.maket.model.TemplateKind.PHONE) },
            app.maket.ui.components.FabMenuEntry(Icons.Outlined.Gesture, tr("Blank canvas", "Пустой холст")) { kind(app.maket.model.TemplateKind.BLANK) },
        ),
        onDismiss = onDismiss,
    )
}

@Composable
private fun SearchOverlay(visible: Boolean, docs: List<DocumentMeta>, thumbs: Map<String, Document?>, bottom: androidx.compose.ui.unit.Dp, onClose: () -> Unit, onOpen: (String) -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(Motion.effects()) + slideInVertically(Motion.intOffsetSmooth) { -it / 12 },
        exit = fadeOut(Motion.effects()) + slideOutVertically(Motion.intOffsetSmooth) { -it / 12 },
    ) {
        SearchView(docs, thumbs, bottom, onClose = onClose, onOpen = onOpen)
    }
}


/** Sends a design as a .noderaft file (share sheet on the phone; saved to the exports folder on a computer). */
private fun shareDocFile(id: String) {
    kotlinx.coroutines.MainScope().launch {
        val doc = app.maket.data.Repository.load(id) ?: return@launch
        val bytes = app.maket.data.Repository.json.encodeToString(Document.serializer(), doc).encodeToByteArray()
        val name = doc.name.replace(Regex("[^\\p{L}\\p{N} _.-]"), "").trim().ifEmpty { "design" } + ".noderaft"
        if (!app.maket.platform.shareFile(name, bytes, "application/octet-stream")) {
            app.maket.platform.exportFile(name, bytes, "application/octet-stream")
            app.maket.platform.openLastExport()
        }
    }
}
